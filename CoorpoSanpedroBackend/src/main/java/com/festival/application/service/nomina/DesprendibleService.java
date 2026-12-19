package com.festival.application.service.nomina;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.service.configuracion.ConfiguracionEmpresaService;
import com.festival.entity.LiquidacionNomina;
import com.festival.entity.Nomina;
import com.festival.entity.Usuario;
import com.festival.infrastructure.correo.CorreoDesprendible;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.pdf.DesprendibleNominaPdf;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/** Desprendible de pago en PDF y su envío por correo al trabajador. */
@Slf4j
@Service
public class DesprendibleService {

    private final NominaService nomina;
    private final ConfiguracionEmpresaService empresa;
    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;
    private final String remitenteNombre;
    private final Clock clock;

    public DesprendibleService(NominaService nomina, ConfiguracionEmpresaService empresa, ObjectProvider<JavaMailSender> correo,
                               @Value("${app.correo.remitente:}") String remitente,
                               @Value("${app.correo.remitente-nombre:}") String remitenteNombre, Clock clock) {
        this.nomina = nomina;
        this.empresa = empresa;
        this.correo = correo;
        this.remitente = remitente == null ? "" : remitente.strip();
        this.remitenteNombre = remitenteNombre == null ? "" : remitenteNombre.strip();
        this.clock = clock;
    }

    public record Archivo(String nombre, byte[] pdf) {}

    public Archivo pdf(Long liquidacionId) {
        LiquidacionNomina l = nomina.liquidacion(liquidacionId);
        Nomina n = l.getNomina();
        EmpresaDTO e = empresa.actual();
        byte[] logo = empresa.logo().map(ConfiguracionEmpresaService.Logo::datos).orElse(null);
        byte[] pdf = DesprendibleNominaPdf.generar(new DesprendibleNominaPdf.Datos(e, logo, NominaService.dto(l), n.getId(),
                n.getDesde(), n.getHasta(), n.getPlanta() != null ? n.getPlanta().getNombre() : null, n.getFechaPago(),
                n.getEstado().name(), LocalDateTime.now(clock)));
        String quien = l.getPersonal().getNombreCompleto().replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("(^-|-$)", "");
        return new Archivo("desprendible-" + n.getDesde() + "-" + quien + ".pdf", pdf);
    }

    /** Envía el desprendible al correo del trabajador. Solo de nóminas aprobadas o pagadas. */
    public void enviar(Long liquidacionId, Usuario usuario) {
        LiquidacionNomina l = nomina.liquidacion(liquidacionId);
        Nomina n = l.getNomina();
        if (n.getEstado() == com.festival.entity.EstadoNomina.BORRADOR) {
            throw new IllegalStateException("Aprueba la nómina antes de enviar los desprendibles.");
        }
        String destino = l.getPersonal().getEmail();
        if (destino == null || destino.isBlank()) throw new IllegalArgumentException("El trabajador no tiene correo registrado.");
        JavaMailSender sender = correo.getIfAvailable();
        if (sender == null || remitente.isBlank()) throw new IllegalStateException("El envío de correos no está configurado en el servidor.");
        Archivo a = pdf(liquidacionId);
        EmpresaDTO e = empresa.actual();
        Optional<ConfiguracionEmpresaService.Logo> logo = empresa.logo().filter(x -> CorreoDesprendible.logoCompatible(x.tipo()));
        CorreoDesprendible.Mensaje msg = CorreoDesprendible.construir(new CorreoDesprendible.Datos(e, logo.isPresent(),
                NominaService.dto(l), l.getPersonal().getPrimerNombre(), n.getDesde(), n.getHasta(),
                n.getPlanta() != null ? n.getPlanta().getNombre() : null, n.getFechaPago(), n.getEstado().name()));
        try {
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            h.setFrom(remitente, remitenteNombre.isEmpty() ? CorreoDesprendible.nombreEmpresa(e) : remitenteNombre);
            if (e.correo() != null && !e.correo().isBlank()) h.setReplyTo(e.correo().strip());
            h.setTo(destino);
            h.setSubject(msg.asunto());
            h.setText(msg.texto(), msg.html());
            if (logo.isPresent()) {
                h.addInline(CorreoDesprendible.CID_LOGO, new ByteArrayResource(logo.get().datos()), logo.get().tipo());
            }
            h.addAttachment(a.nombre(), new ByteArrayResource(a.pdf()), "application/pdf");
            sender.send(m);
        } catch (Exception ex) {
            log.error("No se pudo enviar el desprendible de la liquidación {} a {}: {}", liquidacionId, Trazas.correo(destino), ex.getClass().getSimpleName());
            throw new IllegalStateException("No se pudo enviar el correo. Revisa la configuración SMTP o intenta de nuevo más tarde.");
        }
        nomina.marcarEnviado(liquidacionId);
        log.info("Desprendible de la liquidación {} enviado a {} por usuario={}", liquidacionId, Trazas.correo(destino), usuario.getId());
    }
}
