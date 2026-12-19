package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.service.configuracion.ConfiguracionEmpresaService;
import com.festival.infrastructure.logging.Trazas;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Envía avisos HTML al trabajador con el logo de la empresa incrustado y el Reply-To de la empresa. */
@Slf4j
@Component
public class EnviadorCorreo {

    static final String NO_CONFIGURADO = "El envío de correos no está configurado en el servidor.";

    /** Empresa y si hay logo compatible: lo que necesitan las plantillas antes de armar el mensaje. */
    public record Contexto(EmpresaDTO empresa, boolean hayLogo) {}

    private final ConfiguracionEmpresaService empresa;
    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;
    private final String remitenteNombre;

    public EnviadorCorreo(ConfiguracionEmpresaService empresa, ObjectProvider<JavaMailSender> correo,
                          @Value("${app.correo.remitente:}") String remitente,
                          @Value("${app.correo.remitente-nombre:}") String remitenteNombre) {
        this.empresa = empresa;
        this.correo = correo;
        this.remitente = remitente == null ? "" : remitente.strip();
        this.remitenteNombre = remitenteNombre == null ? "" : remitenteNombre.strip();
    }

    public boolean disponible() {
        return correo.getIfAvailable() != null && !remitente.isBlank();
    }

    public Contexto contexto() {
        return new Contexto(empresa.actual(), logo().isPresent());
    }

    public void enviar(String destino, CorreoDesprendible.Mensaje m) {
        JavaMailSender sender = correo.getIfAvailable();
        if (sender == null || remitente.isBlank()) throw new IllegalStateException(NO_CONFIGURADO);
        EmpresaDTO e = empresa.actual();
        Optional<ConfiguracionEmpresaService.Logo> logo = logo();
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(mime, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            h.setFrom(remitente, remitenteNombre.isEmpty() ? CorreoDesprendible.nombreEmpresa(e) : remitenteNombre);
            if (e.correo() != null && !e.correo().isBlank()) h.setReplyTo(e.correo().strip());
            h.setTo(destino);
            h.setSubject(m.asunto());
            h.setText(m.texto(), m.html());
            if (logo.isPresent()) {
                h.addInline(CorreoDesprendible.CID_LOGO, new ByteArrayResource(logo.get().datos()), logo.get().tipo());
            }
            sender.send(mime);
        } catch (Exception ex) {
            log.warn("No se pudo enviar un aviso a {}: {}", Trazas.correo(destino), ex.getClass().getSimpleName());
            throw new IllegalStateException("No se pudo enviar el correo. Revisa la configuración SMTP o intenta de nuevo más tarde.");
        }
        log.info("Aviso enviado a {}", Trazas.correo(destino));
    }

    private Optional<ConfiguracionEmpresaService.Logo> logo() {
        return empresa.logo().filter(x -> CorreoDesprendible.logoCompatible(x.tipo()));
    }
}
