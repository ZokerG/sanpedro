package com.festival.infrastructure.correo;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** Sin tiempos máximos, JavaMail espera para siempre a un SMTP colgado (altas y envíos quedarían bloqueados). */
class ConfiguracionSmtpTest {

    @Test
    void smtpTieneTiemposMaximos() throws Exception {
        Properties p = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/application.properties")) {
            p.load(in);
        }
        for (String k : new String[]{"connectiontimeout", "timeout", "writetimeout"}) {
            assertThat(p.getProperty("spring.mail.properties.mail.smtp." + k)).as(k).isNotBlank();
        }
    }
}
