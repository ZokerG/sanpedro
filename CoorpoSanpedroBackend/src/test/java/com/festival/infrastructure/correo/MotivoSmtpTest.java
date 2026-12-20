package com.festival.infrastructure.correo;

import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Motivo de un fallo de envío para el log: el código y la respuesta del servidor SMTP, sin direcciones de correo. */
class MotivoSmtpTest {

    @Test
    void rechazoDelServidor_muestraCodigoYRespuesta_sinCorreos() {
        var smtp = new SMTPSendFailedException("DATA", 550, "550 5.7.1 Sender cq89012@gmail.com is not valid for this account\n", null, null, null, null);
        var ex = new MailSendException(Map.of("msg", smtp));
        String motivo = EnviadorCorreo.motivo(ex);
        assertThat(motivo).contains("550").contains("is not valid for this account");
        assertThat(motivo).doesNotContain("cq89012@gmail.com").contains("<correo>");
    }

    @Test
    void falloDeAutenticacion_loIndica() {
        assertThat(EnviadorCorreo.motivo(new MailAuthenticationException("535 Authentication failed")))
                .contains("MailAuthenticationException").contains("535");
    }

    @Test
    void mensajeLargo_seRecorta() {
        String motivo = EnviadorCorreo.motivo(new IllegalStateException("x".repeat(1000)));
        assertThat(motivo.length()).isLessThan(300);
    }

    @Test
    void remitente_conLlaveDeMas_noEsValido() {
        assertThat(EnviadorCorreo.remitenteValido("cq89012@gmail.com")).isTrue();
        assertThat(EnviadorCorreo.remitenteValido("cq89012@gmail.com}")).isFalse();
        assertThat(EnviadorCorreo.remitenteValido("")).isFalse();
    }
}
