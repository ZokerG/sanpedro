package com.festival.infrastructure.biometrico;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.asistencia.MarcacionLectorService;
import com.festival.infrastructure.logging.Trazas;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * Escucha en vivo el lector biométrico (ISAPI alertStream): el backend abre la conexión hacia el lector
 * (misma red local) y la deja abierta recibiendo cada evento. Cada huella se entrega a {@link MarcacionLectorService}.
 * Se activa con HIK_HABILITADO=true y HIK_HOST / HIK_USER / HIK_PASS. La clave nunca se escribe en el log.
 */
@Slf4j
@Component
public class EscuchaLectorHikvision {

    static final String RUTA = "/ISAPI/Event/notification/alertStream";
    static final String RUTA_SONDA = "/ISAPI/System/deviceInfo";
    /** Si el lector corta de inmediato suele tener los cupos de escucha ocupados: esperar a que los libere. */
    private static final Duration CUPOS_OCUPADOS = Duration.ofSeconds(60);
    private static final Duration ESPERA_MAXIMA = Duration.ofSeconds(30);

    /**
     * Tiempos de la escucha. Un lector que se apaga de golpe (sin luz, cable) no cierra la conexión: el backend se
     * quedaría esperando para siempre. Por eso, tras {@code silencioMaximo} sin datos se pregunta al lector si sigue
     * vivo (sonda ISAPI); si no responde en {@code esperaSonda} se corta la conexión muerta y se reconecta.
     */
    record Tiempos(Duration reintento, Duration silencioMaximo, Duration cadaCuantoVigilar, Duration esperaSonda) {
        static final Tiempos PRODUCCION = new Tiempos(Duration.ofSeconds(5), Duration.ofSeconds(60),
                Duration.ofSeconds(15), Duration.ofSeconds(8));
    }

    private final boolean habilitado;
    private final String host;
    private final int puerto;
    private final String usuario;
    private final String clave;
    private final MarcacionLectorService marcaciones;
    private final Tiempos tiempos;
    private final ClienteIsapi sonda;
    private final ObjectMapper json = new ObjectMapper();
    private final SecureRandom azar = new SecureRandom();
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private volatile boolean activo = true;
    private volatile InputStream abierto;
    private Thread hilo;
    private Thread vigia;
    private volatile long ultimoDato = System.currentTimeMillis();
    private volatile boolean reconexionPedida;
    private int fallosSeguidos;
    private volatile String estado = "DESACTIVADA";
    private volatile LocalDateTime estadoDesde = LocalDateTime.now();

    /** Estado de la conexión para el panel. */
    public record Estado(boolean habilitada, String host, String estado, LocalDateTime desde) {}

    public Estado estado() {
        return new Estado(habilitado, host.isBlank() ? null : host, estado, estadoDesde);
    }

    private void estado(String nuevo) {
        if (!nuevo.equals(estado)) {
            estado = nuevo;
            estadoDesde = LocalDateTime.now();
        }
    }

    @Autowired
    public EscuchaLectorHikvision(@Value("${app.hikvision.habilitado:false}") boolean habilitado,
                                  @Value("${app.hikvision.host:}") String host,
                                  @Value("${app.hikvision.puerto:80}") int puerto,
                                  @Value("${app.hikvision.usuario:admin}") String usuario,
                                  @Value("${app.hikvision.clave:}") String clave,
                                  MarcacionLectorService marcaciones) {
        this(habilitado, host, puerto, usuario, clave, marcaciones, Tiempos.PRODUCCION);
    }

    EscuchaLectorHikvision(boolean habilitado, String host, int puerto, String usuario, String clave,
                           MarcacionLectorService marcaciones, Tiempos tiempos) {
        this.tiempos = tiempos;
        this.sonda = new ClienteIsapi(host, puerto, usuario, clave);
        this.habilitado = habilitado;
        this.host = host;
        this.puerto = puerto;
        this.usuario = usuario;
        this.clave = clave;
        this.marcaciones = marcaciones;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void iniciar() {
        if (!habilitado) {
            log.info("Lector biométrico: escucha desactivada (HIK_HABILITADO=false)");
            return;
        }
        if (host.isBlank() || clave.isBlank()) {
            estado("SIN_CONFIGURAR");
            log.warn("Lector biométrico: falta HIK_HOST o HIK_PASS, no se inicia la escucha");
            return;
        }
        hilo = new Thread(this::bucle, "lector-hikvision");
        hilo.setDaemon(true);
        hilo.start();
        vigia = new Thread(this::vigilar, "lector-hikvision-vigia");
        vigia.setDaemon(true);
        vigia.start();
    }

    /**
     * Corta la conexión actual y vuelve a conectar de inmediato (botón "Reconectar" del panel).
     * @return false si la escucha no está habilitada o configurada en este servidor
     */
    public boolean reconectar() {
        if (!habilitado || hilo == null) return false;
        log.info("Lector biométrico: reconexión pedida desde el panel");
        cortar();
        return true;
    }

    /** Hace que el hilo de escucha suelte la conexión (aunque esté bloqueado leyendo) y reintente sin esperar. */
    private void cortar() {
        reconexionPedida = true;
        fallosSeguidos = 0;
        estado("RECONECTANDO");
        cerrarSilencioso();
        hilo.interrupt();
    }

    /** Vigía: si el lector lleva mucho rato callado, comprueba que siga vivo; si no responde, corta la conexión muerta. */
    private void vigilar() {
        while (activo) {
            try {
                Thread.sleep(tiempos.cadaCuantoVigilar().toMillis());
            } catch (InterruptedException e) {
                return;
            }
            if (!"CONECTADO".equals(estado)) continue;
            long callado = System.currentTimeMillis() - ultimoDato;
            if (callado < tiempos.silencioMaximo().toMillis()) continue;
            if (responde()) {
                ultimoDato = System.currentTimeMillis();
                log.debug("Lector biométrico: {} s sin eventos, pero el lector responde", callado / 1000);
            } else if (activo && "CONECTADO".equals(estado)) {
                log.warn("Lector biométrico: {} s sin datos y el lector no responde (¿sin energía o sin red?); se reconecta",
                        callado / 1000);
                cortar();
            }
        }
    }

    private boolean responde() {
        try {
            sonda.enviar("GET", RUTA_SONDA, null, null, tiempos.esperaSonda());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Espera antes de reintentar tras {@code fallos} fallos seguidos: 5 s, 10 s, 20 s y luego cada 30 s. */
    static Duration esperaTrasFallo(Duration base, int fallos) {
        long ms = base.toMillis() << Math.min(Math.max(fallos - 1, 0), 10);
        return Duration.ofMillis(Math.min(ms, Math.max(ESPERA_MAXIMA.toMillis(), base.toMillis())));
    }

    @PreDestroy
    public void detener() {
        activo = false;
        cerrarSilencioso();
        if (hilo != null) hilo.interrupt();
        if (vigia != null) vigia.interrupt();
    }

    private void bucle() {
        URI uri = URI.create("http://" + host + (puerto == 80 ? "" : ":" + puerto) + RUTA);
        while (activo) {
            Thread.interrupted(); // una interrupción vieja (reconexión ya atendida) no debe tumbar el siguiente intento
            long inicio = System.currentTimeMillis();
            boolean conecto = false;
            try {
                conecto = escuchar(uri);
                if (!pedidaYLimpia()) {
                    estado("DESCONECTADO");
                    log.warn("Lector biométrico: el lector cerró la conexión tras {} s", (System.currentTimeMillis() - inicio) / 1000);
                }
            } catch (InterruptedException e) {
                // Solo se apaga cuando activo=false; cualquier otra interrupción es una reconexión pedida
                if (!activo) return;
            } catch (CredencialesRechazadas e) {
                estado("CLAVE_RECHAZADA");
                log.error("Lector biométrico: el lector rechazó usuario o clave (HTTP 401). Revisa HIK_USER / HIK_PASS");
                if (!esperar(CUPOS_OCUPADOS)) return;
                continue;
            } catch (Exception e) {
                if (!activo) return;
                if (!pedidaYLimpia()) {
                    estado("DESCONECTADO");
                    fallosSeguidos++;
                    if (fallosSeguidos == 1 || fallosSeguidos % 20 == 0) {
                        log.warn("Lector biométrico: sin conexión con {} ({}), intento {}", host, e.getClass().getSimpleName(), fallosSeguidos);
                    } else {
                        log.debug("Lector biométrico: sin conexión con {} ({}), intento {}", host, e.getClass().getSimpleName(), fallosSeguidos);
                    }
                }
            }
            if (conecto) fallosSeguidos = 0;
            if (reconexionPedida) {
                // Reconexión pedida (panel o vigía): se reintenta de una vez
                pedidaYLimpia();
                continue;
            }
            boolean inmediato = conecto && System.currentTimeMillis() - inicio < 3000;
            if (inmediato) log.warn("Lector biométrico: cierre inmediato, posibles cupos de escucha ocupados; reintento en 60 s");
            if (!esperar(inmediato ? CUPOS_OCUPADOS : esperaTrasFallo(tiempos.reintento(), Math.max(fallosSeguidos, 1)))) return;
        }
    }

    /** Si hubo una reconexión pedida, la marca como atendida y limpia la interrupción del hilo. */
    private boolean pedidaYLimpia() {
        if (!reconexionPedida) return false;
        reconexionPedida = false;
        Thread.interrupted();
        return true;
    }

    /** @return true si llegó a conectarse (aunque luego se cortara). */
    private boolean escuchar(URI uri) throws Exception {
        if (!"DESCONECTADO".equals(estado) && !"CLAVE_RECHAZADA".equals(estado) && !"RECONECTANDO".equals(estado)) estado("CONECTANDO");
        log.info("Lector biométrico: conectando a {}:{}", host, puerto);
        HttpResponse<Void> reto = http.send(HttpRequest.newBuilder(uri).GET().timeout(Duration.ofSeconds(15)).build(),
                HttpResponse.BodyHandlers.discarding());
        if (reto.statusCode() != 401) throw new IllegalStateException("Se esperaba 401 y llegó " + reto.statusCode());
        String www = reto.headers().firstValue("WWW-Authenticate").orElseThrow(() -> new IllegalStateException("401 sin WWW-Authenticate"));

        String cnonce = HexFormat.of().formatHex(azar.generateSeed(8));
        HttpRequest firmada = HttpRequest.newBuilder(uri).GET()
                .header("Authorization", DigestHikvision.cabecera(www, "GET", RUTA, usuario, clave, cnonce))
                .build();
        HttpResponse<InputStream> res = http.send(firmada, HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() == 401) {
            res.body().close();
            throw new CredencialesRechazadas();
        }
        if (res.statusCode() != 200) {
            res.body().close();
            throw new IllegalStateException("HTTP " + res.statusCode());
        }
        estado("CONECTADO");
        ultimoDato = System.currentTimeMillis();
        fallosSeguidos = 0;
        log.info("Lector biométrico: conectado, esperando eventos");

        abierto = res.body();
        ParserAlertStream parser = new ParserAlertStream();
        long bytes = 0;
        try (Reader r = new InputStreamReader(abierto, StandardCharsets.UTF_8)) {
            char[] buf = new char[4096];
            int n;
            while (activo && (n = r.read(buf)) != -1) {
                bytes += n;
                ultimoDato = System.currentTimeMillis();
                for (String bloque : parser.agregar(new String(buf, 0, n))) procesar(bloque);
            }
        } finally {
            abierto = null;
            log.debug("Lector biométrico: {} caracteres recibidos en la conexión", bytes);
        }
        return true;
    }

    /** Las huellas van al servicio de asistencia; lo demás (puerta, sistema, latidos) solo queda en debug. */
    void procesar(String bloque) {
        JsonNode ev;
        try {
            ev = json.readTree(bloque);
        } catch (Exception e) {
            log.debug("Lector biométrico: bloque que no es JSON ({} caracteres)", bloque.length());
            return;
        }
        EventoLector e = EventoLector.desdeAlertStream(ev).orElse(null);
        if (e == null || !e.esMarcacion()) {
            log.debug("Lector biométrico: evento ignorado tipo={} major={} sub={}", ev.path("eventType").asText("?"),
                    e != null ? e.major() : "-", e != null ? e.sub() : "-");
            return;
        }
        try {
            marcaciones.registrar(host, e);
        } catch (Exception ex) {
            // No se corta la escucha por una huella: queda en el log para revisar
            log.error("Lector biométrico: no se pudo registrar la huella serial={} cédula={} ({})",
                    e.serial(), Trazas.documento(e.cedula()), ex.getClass().getSimpleName(), ex);
        }
    }

    private boolean esperar(Duration d) {
        try {
            Thread.sleep(d.toMillis());
            return activo;
        } catch (InterruptedException e) {
            // Despertado por "Reconectar" (o por el apagado, y entonces activo=false)
            pedidaYLimpia();
            return activo;
        }
    }

    private void cerrarSilencioso() {
        InputStream in = abierto;
        if (in == null) return;
        try {
            in.close();
        } catch (Exception ignorada) {
            // se está apagando
        }
    }

    private static final class CredencialesRechazadas extends RuntimeException {
        CredencialesRechazadas() {
            super(null, null, false, false);
        }
    }
}
