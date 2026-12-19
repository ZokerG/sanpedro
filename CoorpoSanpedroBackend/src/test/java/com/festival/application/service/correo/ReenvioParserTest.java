package com.festival.application.service.correo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReenvioParserTest {

    @Test
    void reenvioEnEspanol() {
        String texto = """
                Buenos días

                ---------- Forwarded message ---------
                De: Cristo Balaguera <cristobalaguera@italcol.com>
                Date: mar, 15 dic 2026 a las 15:20
                Subject: SCN 2090 CARROS PARA TRANSPORTE DE MICROS
                """;
        assertThat(ReenvioParser.remitenteOriginal(texto)).contains("cristobalaguera@italcol.com");
    }

    @Test
    void reenvioMensajeReenviado_mayusculas() {
        String texto = "---------- Mensaje reenviado ---------\nDe: <Compras@Cliente.COM>\n";
        assertThat(ReenvioParser.remitenteOriginal(texto)).contains("compras@cliente.com");
    }

    @Test
    void reenvioIngles() {
        String texto = "---------- Forwarded message ---------\nFrom: A <a@b.com>\nDate: Tue";
        assertThat(ReenvioParser.remitenteOriginal(texto)).contains("a@b.com");
    }

    @Test
    void sinReenvio() {
        assertThat(ReenvioParser.remitenteOriginal("De: alguien <x@y.com> dijo hola")).isEmpty();
        assertThat(ReenvioParser.remitenteOriginal(null)).isEmpty();
    }
}
