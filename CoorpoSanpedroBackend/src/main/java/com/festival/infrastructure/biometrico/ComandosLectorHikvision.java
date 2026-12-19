package com.festival.infrastructure.biometrico;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.festival.infrastructure.logging.Trazas;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Comandos ISAPI probados en el DS-K1T804AMF (firmware V1.4.21):
 * alta en UserInfo/Record (o Modify si ya existe), captura en CaptureFingerPrint (XML, ~10 s para poner el dedo),
 * huella en FingerPrintDownload + FingerPrintProgress, y baja en UserInfoDetail/Delete + DeleteProcess.
 * Nunca se escriben en el log la clave ni la huella.
 */
@Slf4j
@Component
public class ComandosLectorHikvision implements ComandosLector {

    private static final Pattern DATOS = Pattern.compile("<fingerData>\\s*([^<]+?)\\s*</fingerData>");
    private static final Pattern CALIDAD = Pattern.compile("<fingerPrintQuality>\\s*(\\d+)\\s*</fingerPrintQuality>");
    private static final Duration NORMAL = Duration.ofSeconds(15);
    /** El lector da unos 10 s para poner el dedo. */
    private static final Duration CAPTURA = Duration.ofSeconds(40);

    private final String host;
    private final String clave;
    private final ClienteIsapi cliente;
    private final ObjectMapper json = new ObjectMapper();

    public ComandosLectorHikvision(@Value("${app.hikvision.host:}") String host,
                                   @Value("${app.hikvision.puerto:80}") int puerto,
                                   @Value("${app.hikvision.usuario:admin}") String usuario,
                                   @Value("${app.hikvision.clave:}") String clave) {
        this.host = host;
        this.clave = clave;
        this.cliente = new ClienteIsapi(host, puerto, usuario, clave);
    }

    @Override
    public boolean configurado() {
        return !host.isBlank() && !clave.isBlank();
    }

    @Override
    public String host() {
        return host;
    }

    @Override
    public void guardarUsuario(String id, String nombre) {
        ObjectNode u = json.createObjectNode();
        ObjectNode info = u.putObject("UserInfo");
        info.put("employeeNo", id);
        info.put("name", nombre.length() > 128 ? nombre.substring(0, 128) : nombre);
        info.put("userType", "normal");
        ObjectNode valido = info.putObject("Valid");
        valido.put("enable", true);
        valido.put("beginTime", "2020-01-01T00:00:00");
        valido.put("endTime", "2037-12-31T23:59:59");
        valido.put("timeType", "local");
        info.put("doorRight", "1");
        info.putArray("RightPlan").addObject().put("doorNo", 1).put("planTemplateNo", "1");
        info.put("userVerifyMode", "fpOrCard");
        String cuerpo = u.toString();

        ClienteIsapi.Respuesta r = enviar("POST", "/ISAPI/AccessControl/UserInfo/Record?format=json", cuerpo, NORMAL);
        if (r.estado() == 200) {
            log.info("Lector: usuario creado {}", Trazas.documento(id));
            return;
        }
        if (r.cuerpo().contains("deviceUserAlreadyExist")) {
            ClienteIsapi.Respuesta m = enviar("PUT", "/ISAPI/AccessControl/UserInfo/Modify?format=json", cuerpo, NORMAL);
            if (m.estado() == 200) {
                log.info("Lector: usuario actualizado {}", Trazas.documento(id));
                return;
            }
            r = m;
        }
        log.warn("Lector: no se pudo guardar el usuario {} (HTTP {}, {})", Trazas.documento(id), r.estado(), subestado(r.cuerpo()));
        throw new IllegalStateException("El lector no aceptó al trabajador (" + subestado(r.cuerpo()) + ").");
    }

    @Override
    public Captura capturar(int dedo) {
        String cuerpo = "<CaptureFingerPrintCond version=\"2.0\" xmlns=\"http://www.isapi.org/ver20/XMLSchema\"><fingerNo>"
                + dedo + "</fingerNo></CaptureFingerPrintCond>";
        ClienteIsapi.Respuesta r = enviar("POST", "/ISAPI/AccessControl/CaptureFingerPrint", cuerpo, "application/xml", CAPTURA);
        Captura c = r.estado() == 200 ? leerCaptura(r.cuerpo()) : null;
        if (c == null) {
            log.info("Lector: captura sin huella (HTTP {}, {})", r.estado(), subestado(r.cuerpo()));
            throw new IllegalStateException("El lector no recibió el dedo a tiempo. Intenta de nuevo y pon el dedo apenas la pantalla lo pida.");
        }
        log.info("Lector: huella capturada dedo={} calidad={}", dedo, c.calidad());
        return c;
    }

    @Override
    public void guardarHuella(String id, int dedo, String datos) {
        ObjectNode n = json.createObjectNode();
        ObjectNode cfg = n.putObject("FingerPrintCfg");
        cfg.put("employeeNo", id);
        cfg.putArray("enableCardReader").add(1);
        cfg.put("fingerPrintID", dedo);
        cfg.put("fingerType", "normalFP");
        cfg.put("fingerData", datos);
        ClienteIsapi.Respuesta r = enviar("POST", "/ISAPI/AccessControl/FingerPrintDownload?format=json", n.toString(), NORMAL);
        if (r.estado() != 200) {
            log.warn("Lector: no aceptó la huella de {} (HTTP {}, {})", Trazas.documento(id), r.estado(), subestado(r.cuerpo()));
            throw new IllegalStateException("El lector no aceptó la huella (" + subestado(r.cuerpo()) + ").");
        }
        for (int i = 0; i < 10; i++) {
            esperar(500);
            Integer estado = estadoHuella(enviar("GET", "/ISAPI/AccessControl/FingerPrintProgress?format=json", null, NORMAL).cuerpo());
            if (estado == null) continue;
            if (estado == 1) {
                log.info("Lector: huella guardada {} dedo={}", Trazas.documento(id), dedo);
                return;
            }
            log.warn("Lector: la huella de {} quedó con estado {}", Trazas.documento(id), estado);
            throw new IllegalStateException("El lector no pudo guardar la huella (código " + estado + "). Intenta de nuevo.");
        }
        throw new IllegalStateException("El lector no confirmó que guardó la huella. Revisa poniendo el dedo y, si no lo reconoce, regístralo otra vez.");
    }

    @Override
    public void borrarUsuario(String id) {
        String cuerpo = "{\"UserInfoDetail\":{\"mode\":\"byEmployeeNo\",\"EmployeeNoList\":[{\"employeeNo\":\"" + id + "\"}]}}";
        ClienteIsapi.Respuesta r = enviar("PUT", "/ISAPI/AccessControl/UserInfoDetail/Delete?format=json", cuerpo, NORMAL);
        if (r.estado() != 200) {
            log.warn("Lector: no se pudo borrar {} (HTTP {}, {})", Trazas.documento(id), r.estado(), subestado(r.cuerpo()));
            throw new IllegalStateException("El lector no permitió quitar al trabajador (" + subestado(r.cuerpo()) + ").");
        }
        for (int i = 0; i < 10; i++) {
            esperar(500);
            String p = enviar("GET", "/ISAPI/AccessControl/UserInfoDetail/DeleteProcess?format=json", null, NORMAL).cuerpo();
            if (p.contains("success")) {
                log.info("Lector: usuario borrado {}", Trazas.documento(id));
                return;
            }
            if (p.contains("failed")) break;
        }
        throw new IllegalStateException("El lector no confirmó que quitó al trabajador. Intenta de nuevo.");
    }

    /** null si la respuesta no trae la huella. */
    static Captura leerCaptura(String xml) {
        Matcher d = DATOS.matcher(xml);
        if (!d.find()) return null;
        Matcher c = CALIDAD.matcher(xml);
        return new Captura(d.group(1).trim(), c.find() ? Integer.parseInt(c.group(1)) : 0);
    }

    /** cardReaderRecvStatus del progreso (1 = guardada); null si aún no hay resultado. */
    static Integer estadoHuella(String cuerpo) {
        try {
            JsonNode l = new ObjectMapper().readTree(cuerpo).path("FingerPrintStatus").path("StatusList");
            return l.isArray() && !l.isEmpty() && l.get(0).has("cardReaderRecvStatus") ? l.get(0).get("cardReaderRecvStatus").asInt() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private ClienteIsapi.Respuesta enviar(String metodo, String ruta, String cuerpo, Duration espera) {
        return enviar(metodo, ruta, cuerpo, cuerpo == null ? null : "application/json", espera);
    }

    private ClienteIsapi.Respuesta enviar(String metodo, String ruta, String cuerpo, String tipo, Duration espera) {
        if (!configurado()) throw new IllegalStateException("El lector no está configurado en el servidor (HIK_HOST / HIK_PASS).");
        try {
            ClienteIsapi.Respuesta r = cliente.enviar(metodo, ruta, cuerpo, tipo, espera);
            if (r.estado() == 401) throw new IllegalStateException("El lector rechazó usuario o clave. Revisa HIK_USER / HIK_PASS.");
            return r;
        } catch (IllegalStateException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la comunicación con el lector.");
        } catch (Exception e) {
            log.warn("Lector: sin comunicación con {} ({})", host, e.getClass().getSimpleName());
            throw new IllegalStateException("No hay comunicación con el lector. Revisa que esté encendido y en la red.");
        }
    }

    private static String subestado(String cuerpo) {
        Matcher m = Pattern.compile("\"?subStatusCode\"?\\s*[:>]\\s*\"?([A-Za-z]+)").matcher(cuerpo == null ? "" : cuerpo);
        return m.find() ? m.group(1) : "sin detalle";
    }

    private static void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la comunicación con el lector.");
        }
    }
}
