package com.festival.application.service.correo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.dto.contrato.ContratoDetalleDTO;
import com.festival.application.dto.contrato.ContratoRequestDTO;
import com.festival.application.dto.correo.AlertaCorreoDTO;
import com.festival.application.service.contrato.ArchivoAdjunto;
import com.festival.application.usecase.contrato.ContratoUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Revisa el buzón, crea alertas de correos de clientes y las gestiona. */
@Slf4j
@Service
public class CorreoService {

    static final int MAX_EXTRACTO = 300;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BuzonGmail buzon;
    private final ReglasCorreo reglas;
    private final ConexionCorreoRepository conexiones;
    private final AlertaCorreoRepository alertas;
    private final ClienteRepository clientes;
    private final ContratoRepository contratos;
    private final EnriquecedorAlertas enriquecedor;
    private final ContratoUseCase contratoUseCase;
    private final Clock clock;
    private final String etiqueta;

    public CorreoService(BuzonGmail buzon, ReglasCorreo reglas, ConexionCorreoRepository conexiones,
                         AlertaCorreoRepository alertas, ClienteRepository clientes, ContratoRepository contratos,
                         EnriquecedorAlertas enriquecedor, ContratoUseCase contratoUseCase, Clock clock,
                         @Value("${app.correo.etiqueta:Solicitudes}") String etiqueta) {
        this.buzon = buzon;
        this.reglas = reglas;
        this.conexiones = conexiones;
        this.alertas = alertas;
        this.clientes = clientes;
        this.contratos = contratos;
        this.enriquecedor = enriquecedor;
        this.contratoUseCase = contratoUseCase;
        this.clock = clock;
        this.etiqueta = etiqueta;
    }

    // ─── Revisión del buzón ─────────────────────────────────────────────────

    /** Trae los correos nuevos desde la última revisión y crea las alertas. */
    public synchronized ResultadoRevision revisar() {
        ConexionCorreo conexion = conexiones.findById(ConexionCorreo.ID).orElse(null);
        if (conexion == null || conexion.getEstado() == EstadoConexionCorreo.REQUIERE_RECONECTAR) {
            return new ResultadoRevision(0, 0);
        }
        int revisados = 0, creadas = 0;
        try {
            if (conexion.getHistoryId() == null) {
                conexion.setHistoryId(buzon.perfil().historyId());
            } else {
                BuzonGmail.CambiosGmail cambios;
                try {
                    cambios = buzon.cambiosDesde(conexion.getHistoryId());
                } catch (HistorialVencidoException e) {
                    log.warn("Historial de Gmail vencido; se reinicia desde ahora");
                    cambios = new BuzonGmail.CambiosGmail(List.of(), buzon.perfil().historyId());
                }
                List<Cliente> activos = clientes.findAllByOrderByNombreAsc().stream().filter(Cliente::isActivo).toList();
                for (String id : cambios.mensajesNuevos()) {
                    if (alertas.existsByGmailId(id)) continue;
                    revisados++;
                    try {
                        if (procesar(buzon.mensaje(id), activos, conexion.getCorreo())) creadas++;
                    } catch (PermisoRevocadoException e) {
                        throw e;
                    } catch (Exception e) {
                        log.warn("No se pudo procesar un correo ({}): {}", revisados, e.getClass().getSimpleName());
                    }
                }
                conexion.setHistoryId(cambios.historyId());
            }
            conexion.setUltimoError(null);
        } catch (PermisoRevocadoException e) {
            conexion.setEstado(EstadoConexionCorreo.REQUIERE_RECONECTAR);
            conexion.setUltimoError("Google revocó el permiso; vuelve a conectar el correo.");
            log.warn("Permiso de Gmail revocado; la conexión queda pendiente de reconectar");
        } catch (Exception e) {
            conexion.setUltimoError("No se pudo revisar el correo; se reintentará.");
            log.warn("Error revisando el correo: {}", e.getClass().getSimpleName());
        }
        conexion.setUltimaRevision(LocalDateTime.now(clock));
        conexiones.save(conexion);
        if (revisados > 0) log.info("Correo revisado: nuevos={} alertas={}", revisados, creadas);
        return new ResultadoRevision(revisados, creadas);
    }

    private boolean procesar(CorreoEntrante c, List<Cliente> activos, String buzonPropio) {
        var coincidencia = reglas.evaluar(c, activos, buzonPropio, etiqueta);
        if (coincidencia.isEmpty()) {
            // Diagnóstico sin contenido: correos enmascarados, solo dominios y conteos
            var reenviados = ReenvioParser.remitentesReenviados(c.texto()).stream().map(Trazas::correo).toList();
            long conDominios = activos.stream().filter(k -> k.getDominiosCorreo() != null && !k.getDominiosCorreo().isBlank()).count();
            log.info("Correo sin coincidencia: remitente={} reenviadoDe={} texto={} car. clientesActivosConDominio={}",
                    Trazas.correo(ReenvioParser.correoDe(c.remitente()).orElse(null)), reenviados,
                    c.texto() == null ? 0 : c.texto().length(), conDominios);
            return false;
        }
        Coincidencia m = coincidencia.get();

        AlertaCorreo a = new AlertaCorreo();
        a.setGmailId(c.gmailId());
        a.setThreadId(c.threadId());
        a.setCliente(m.cliente());
        a.setRemitente(recortar(m.remitenteEfectivo(), 150));
        a.setAsunto(recortar(c.asunto(), 500));
        a.setFecha(c.fecha());
        a.setExtracto(extracto(c.texto()));
        a.setAdjuntos(json(c.adjuntos()));
        a.setReferencia(m.referencia());
        a.setMotivo(m.motivo());
        if (m.cliente() != null && m.referencia() != null) {
            contratos.findFirstByClienteIdAndReferenciaClienteIgnoreCase(m.cliente().getId(), m.referencia())
                    .ifPresent(ct -> {
                        a.setContrato(ct);
                        a.setIntencion(IntencionCorreo.SEGUIMIENTO);
                    });
        }
        alertas.save(a);
        log.info("Alerta de correo creada: id={} remitente={} motivo={}", a.getId(), Trazas.correo(a.getRemitente()), m.motivo());
        try {
            enriquecedor.enriquecer(a, c, m);
            alertas.save(a);
        } catch (Exception e) {
            log.warn("No se pudo enriquecer la alerta {}: {}", a.getId(), e.getClass().getSimpleName());
        }
        return true;
    }

    /** Encabezado de reenvío de Gmail/Apple: desde la marca hasta la primera línea en blanco. */
    private static final java.util.regex.Pattern BLOQUE_REENVIO = java.util.regex.Pattern.compile(
            "-{5,}[ \\t]*(Forwarded message|Mensaje reenviado|Mensaje original|Original Message)[ \\t]*-{5,}.*?(\\n[ \\t]*\\n|\\z)",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
    /** Encabezado estilo Outlook: "De:" seguido de Enviado/Para/Asunto…, hasta la primera línea en blanco. */
    private static final java.util.regex.Pattern BLOQUE_OUTLOOK = java.util.regex.Pattern.compile(
            "(?m)^[ \\t]*(De|From)[ \\t]*:[^\\n]*\\n[ \\t]*(Enviado|Sent|Date|Fecha|Para|To|Asunto|Subject)[ \\t]*:(?s:.*?)(\\n[ \\t]*\\n|\\z)",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Texto plano sin los encabezados de los reenvíos, en una sola línea, máximo 300 caracteres. */
    static String extracto(String texto) {
        if (texto == null) return null;
        String t = texto.replace("\r\n", "\n");
        t = BLOQUE_REENVIO.matcher(t).replaceAll("\n");
        t = BLOQUE_OUTLOOK.matcher(t).replaceAll("\n");
        t = t.replaceAll("\\s+", " ").strip();
        return recortar(t, MAX_EXTRACTO);
    }

    static String recortar(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String json(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            return "[]";
        }
    }

    // ─── Bandeja ────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AlertaCorreoDTO> alertas(EstadoAlertaCorreo estado) {
        var lista = estado == null ? alertas.findAllByOrderByFechaDesc() : alertas.findByEstadoOrderByFechaDesc(estado);
        return lista.stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public long nuevas() {
        return alertas.countByEstado(EstadoAlertaCorreo.NUEVA);
    }

    @Transactional
    public AlertaCorreoDTO descartar(Long id, String motivo, Usuario u) {
        AlertaCorreo a = nueva(id);
        a.setEstado(EstadoAlertaCorreo.DESCARTADA);
        a.setMotivoDescarte(motivo == null || motivo.isBlank() ? null : recortar(motivo.strip(), 300));
        cerrar(a, u);
        return toDTO(alertas.save(a));
    }

    /** Prellena con IA una alerta que no se prellenó al llegar (p. ej. Jev la tomó por seguimiento). Si falla, la devuelve igual. */
    @Transactional
    public AlertaCorreoDTO prellenar(Long id) {
        AlertaCorreo a = nueva(id);
        if (a.getPrellenado() != null) return toDTO(a);
        CorreoEntrante c;
        try {
            c = buzon.mensaje(a.getGmailId());
        } catch (Exception e) {
            log.warn("No se pudo leer el correo de la alerta {} para prellenarla: {}", id, e.getClass().getSimpleName());
            return toDTO(a);
        }
        if (enriquecedor.prellenarAhora(a, c)) return toDTO(alertas.save(a));
        return toDTO(a);
    }

    @Transactional
    public AlertaCorreoDTO marcarAtendida(Long id, Usuario u) {
        AlertaCorreo a = nueva(id);
        a.setEstado(EstadoAlertaCorreo.ATENDIDA);
        cerrar(a, u);
        return toDTO(alertas.save(a));
    }

    /** Crea la solicitud en Contratos con los adjuntos del correo (el correo en sí no se guarda) y cierra la alerta. */
    @Transactional
    public AlertaCorreoDTO convertir(Long id, ContratoRequestDTO dto, Usuario u) {
        AlertaCorreo a = nueva(id);
        LocalDate fecha = LocalDate.ofInstant(a.getFecha(), clock.getZone());
        List<ArchivoAdjunto> adjuntos = new ArrayList<>();
        for (AdjuntoInfo info : leer(a.getAdjuntos(), new TypeReference<List<AdjuntoInfo>>() {}, List.<AdjuntoInfo>of())) {
            if (esPng(info)) continue; // logos de firma: no se guardan como documentos
            adjuntos.add(new ArchivoAdjunto(info.nombre(), info.tipo(), buzon.adjunto(a.getGmailId(), info.attachmentId())));
        }
        ContratoDetalleDTO creado = contratoUseCase.crearDesdeCorreo(dto, a.getGmailId(), adjuntos, fecha, u);
        a.setContrato(contratos.findById(creado.id()).orElse(null));
        a.setEstado(EstadoAlertaCorreo.CONVERTIDA);
        cerrar(a, u);
        log.info("Alerta {} convertida en el contrato {} ({} adjuntos)", a.getId(), creado.id(), adjuntos.size());
        return toDTO(alertas.save(a));
    }

    static boolean esPng(AdjuntoInfo info) {
        return "image/png".equalsIgnoreCase(info.tipo())
                || (info.nombre() != null && info.nombre().toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
    }

    AlertaCorreo nueva(Long id) {
        AlertaCorreo a = alertas.findById(id).orElseThrow(() -> new IllegalArgumentException("La alerta no existe."));
        if (a.getEstado() != EstadoAlertaCorreo.NUEVA) throw new IllegalStateException("La alerta ya fue atendida.");
        return a;
    }

    void cerrar(AlertaCorreo a, Usuario u) {
        a.setAtendidaPor(u.getEmail());
        a.setAtendidaEn(LocalDateTime.now(clock));
    }

    AlertaCorreoDTO toDTO(AlertaCorreo a) {
        List<AdjuntoInfo> adjuntos = leer(a.getAdjuntos(), new TypeReference<List<AdjuntoInfo>>() {}, List.of());
        Map<String, Object> prellenado = leer(a.getPrellenado(), new TypeReference<Map<String, Object>>() {}, null);
        return new AlertaCorreoDTO(a.getId(),
                a.getCliente() != null ? a.getCliente().getId() : null,
                a.getCliente() != null ? a.getCliente().getNombre() : null,
                a.getRemitente(), a.getAsunto(), a.getFecha(), a.getExtracto(), adjuntos, a.getReferencia(), a.getMotivo(),
                a.getContrato() != null ? a.getContrato().getId() : null,
                a.getContrato() != null ? a.getContrato().getIdentificador() : null,
                a.getEstado().name(), a.getIntencion() != null ? a.getIntencion().name() : null,
                a.getConfianza(), a.getUrgencia(), a.isRequiereRevision(), prellenado,
                "https://mail.google.com/mail/u/0/#all/" + a.getGmailId());
    }

    private static <T> T leer(String json, TypeReference<T> tipo, T porDefecto) {
        if (json == null || json.isBlank()) return porDefecto;
        try {
            return JSON.readValue(json, tipo);
        } catch (Exception e) {
            return porDefecto;
        }
    }
}
