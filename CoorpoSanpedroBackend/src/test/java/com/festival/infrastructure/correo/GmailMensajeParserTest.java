package com.festival.infrastructure.correo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.correo.CorreoEntrante;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GmailMensajeParserTest {

    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parseaEncabezadosTextoEtiquetasYAdjuntos() throws Exception {
        String json = """
            {"id":"m1","threadId":"t1","internalDate":"1765830000000","labelIds":["INBOX","Label_9"],
             "payload":{"mimeType":"multipart/mixed","headers":[
                {"name":"From","value":"Alpha Oil <contacto.alphasas@gmail.com>"},
                {"name":"Subject","value":"Fwd: SCN 5667 CORRECCIÓN"}],
              "parts":[
                {"mimeType":"multipart/alternative","parts":[
                   {"mimeType":"text/plain","body":{"data":"%s"}},
                   {"mimeType":"text/html","body":{"data":"%s"}}]},
                {"mimeType":"application/pdf","filename":"Cotizacion 843.pdf","body":{"attachmentId":"att-1","size":2048}}]}}
            """.formatted(b64("Hola ñandú\n---------- Forwarded message ---------"), b64("<p>ignorar</p>"));
        CorreoEntrante c = GmailMensajeParser.parse(new ObjectMapper().readTree(json), Map.of("Label_9", "Solicitudes", "INBOX", "INBOX"));
        assertThat(c.gmailId()).isEqualTo("m1");
        assertThat(c.remitente()).isEqualTo("Alpha Oil <contacto.alphasas@gmail.com>");
        assertThat(c.asunto()).isEqualTo("Fwd: SCN 5667 CORRECCIÓN");
        assertThat(c.texto()).startsWith("Hola ñandú");
        assertThat(c.fecha()).isEqualTo(Instant.ofEpochMilli(1765830000000L));
        assertThat(c.etiquetas()).containsExactly("INBOX", "Solicitudes");
        assertThat(c.adjuntos()).singleElement().satisfies(a -> {
            assertThat(a.attachmentId()).isEqualTo("att-1");
            assertThat(a.nombre()).isEqualTo("Cotizacion 843.pdf");
            assertThat(a.tamano()).isEqualTo(2048);
        });
    }

    @Test
    void soloHtml_quitaEtiquetas() throws Exception {
        String json = """
            {"id":"m2","internalDate":"0","payload":{"mimeType":"text/html","headers":[],"body":{"data":"%s"}}}
            """.formatted(b64("<div>Necesito <b>cotizar</b>&nbsp;bombas</div><style>x{}</style>"));
        CorreoEntrante c = GmailMensajeParser.parse(new ObjectMapper().readTree(json), Map.of());
        assertThat(c.texto()).isEqualTo("Necesito cotizar bombas");
        assertThat(c.asunto()).isEmpty();
    }
}
