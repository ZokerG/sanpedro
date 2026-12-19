package com.festival.infrastructure.biometrico;

import com.festival.application.service.asistencia.MarcacionLectorService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * El lector simulado acepta la escucha y se queda callado (como uno que se apagó sin cerrar la conexión).
 * La sonda /ISAPI/System/deviceInfo responde o no según {@code lectorVivo}.
 */
class ReconexionLectorTest {

    private HttpServer servidor;
    private EscuchaLectorHikvision escucha;
    private final AtomicInteger conexiones = new AtomicInteger();
    private final AtomicBoolean lectorVivo = new AtomicBoolean(true);

    private EscuchaLectorHikvision.Tiempos rapidos() {
        return new EscuchaLectorHikvision.Tiempos(Duration.ofMillis(100), Duration.ofMillis(400),
                Duration.ofMillis(100), Duration.ofMillis(300));
    }

    private void arrancarLector() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.createContext(EscuchaLectorHikvision.RUTA, ex -> {
            if (ex.getRequestHeaders().getFirst("Authorization") == null) {
                ex.getResponseHeaders().add("WWW-Authenticate", "Digest realm=\"lector\", nonce=\"abc\", qop=\"auth\"");
                ex.sendResponseHeaders(401, -1);
                ex.close();
                return;
            }
            conexiones.incrementAndGet();
            ex.sendResponseHeaders(200, 0);
            ex.getResponseBody().flush();
            try { Thread.sleep(60_000); } catch (InterruptedException ignored) { /* fin de la prueba */ }
            ex.close();
        });
        servidor.createContext("/ISAPI/System/deviceInfo", ex -> {
            if (!lectorVivo.get()) {
                try { Thread.sleep(5_000); } catch (InterruptedException ignored) { /* sin respuesta */ }
            }
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        servidor.start();
        escucha = new EscuchaLectorHikvision(true, "127.0.0.1", servidor.getAddress().getPort(), "admin", "clave",
                mock(MarcacionLectorService.class), rapidos());
        escucha.iniciar();
        esperarHasta(() -> conexiones.get() == 1 && "CONECTADO".equals(escucha.estado().estado()), 5_000);
    }

    @AfterEach
    void apagar() {
        if (escucha != null) escucha.detener();
        if (servidor != null) servidor.stop(0);
    }

    @Test
    void reconectarDesdeElPanel_cortaLaConexionYVuelveAConectar() throws Exception {
        arrancarLector();
        assertThat(escucha.reconectar()).isTrue();
        esperarHasta(() -> conexiones.get() >= 2, 3_000);
        esperarHasta(() -> "CONECTADO".equals(escucha.estado().estado()), 3_000);
    }

    @Test
    void lectorCalladoQueNoResponde_seReconectaSolo() throws Exception {
        arrancarLector();
        lectorVivo.set(false);
        esperarHasta(() -> conexiones.get() >= 2, 5_000);
    }

    @Test
    void lectorCalladoQueSiResponde_noSeReconecta() throws Exception {
        arrancarLector();
        Thread.sleep(1_500);
        assertThat(conexiones.get()).isEqualTo(1);
        assertThat(escucha.estado().estado()).isEqualTo("CONECTADO");
    }

    @Test
    void sinEscuchaHabilitada_reconectarNoHaceNada() {
        EscuchaLectorHikvision apagada = new EscuchaLectorHikvision(false, "", 80, "admin", "",
                mock(MarcacionLectorService.class), rapidos());
        assertThat(apagada.reconectar()).isFalse();
    }

    @Test
    void losReintentosSeEspacianHastaTreintaSegundos() {
        Duration base = Duration.ofSeconds(5);
        assertThat(EscuchaLectorHikvision.esperaTrasFallo(base, 1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(EscuchaLectorHikvision.esperaTrasFallo(base, 2)).isEqualTo(Duration.ofSeconds(10));
        assertThat(EscuchaLectorHikvision.esperaTrasFallo(base, 3)).isEqualTo(Duration.ofSeconds(20));
        assertThat(EscuchaLectorHikvision.esperaTrasFallo(base, 4)).isEqualTo(Duration.ofSeconds(30));
        assertThat(EscuchaLectorHikvision.esperaTrasFallo(base, 50)).isEqualTo(Duration.ofSeconds(30));
    }

    private static void esperarHasta(BooleanSupplier cond, long ms) throws InterruptedException {
        long fin = System.currentTimeMillis() + ms;
        while (!cond.getAsBoolean()) {
            if (System.currentTimeMillis() > fin) {
                Thread.getAllStackTraces().forEach((t, st) -> { if (t.getName().startsWith("lector-hikvision")) {
                    System.out.println("DIAG " + t.getName() + " " + t.getState());
                    for (int i = 0; i < Math.min(14, st.length); i++) System.out.println("DIAG   " + st[i]); } });
                throw new AssertionError("No se cumplió la condición en " + ms + " ms");
            }
            Thread.sleep(50);
        }
    }
}
