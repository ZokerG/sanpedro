package com.festival.infrastructure.correo;

import com.fasterxml.jackson.databind.JsonNode;
import com.festival.application.service.correo.AdjuntoInfo;
import com.festival.application.service.correo.CorreoEntrante;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** Convierte un mensaje de la Gmail API (format=full) en {@link CorreoEntrante}. */
public final class GmailMensajeParser {

    private GmailMensajeParser() {}

    public static CorreoEntrante parse(JsonNode m, Map<String, String> nombresEtiquetas) {
        JsonNode payload = m.path("payload");
        String remitente = "", asunto = "";
        for (JsonNode h : payload.path("headers")) {
            String n = h.path("name").asText();
            if (n.equalsIgnoreCase("From")) remitente = h.path("value").asText();
            else if (n.equalsIgnoreCase("Subject")) asunto = h.path("value").asText();
        }
        StringBuilder plano = new StringBuilder(), html = new StringBuilder();
        List<AdjuntoInfo> adjuntos = new ArrayList<>();
        recorrer(payload, plano, html, adjuntos);
        String texto = plano.length() > 0 ? plano.toString() : sinHtml(html.toString());

        List<String> etiquetas = new ArrayList<>();
        for (JsonNode l : m.path("labelIds")) {
            etiquetas.add(nombresEtiquetas.getOrDefault(l.asText(), l.asText()));
        }
        return new CorreoEntrante(m.path("id").asText(), m.path("threadId").asText(null), remitente, asunto,
                texto.strip(), Instant.ofEpochMilli(m.path("internalDate").asLong(0)), etiquetas, adjuntos);
    }

    private static void recorrer(JsonNode parte, StringBuilder plano, StringBuilder html, List<AdjuntoInfo> adjuntos) {
        String tipo = parte.path("mimeType").asText("");
        String nombre = parte.path("filename").asText("");
        JsonNode body = parte.path("body");
        if (!nombre.isBlank() && body.hasNonNull("attachmentId")) {
            adjuntos.add(new AdjuntoInfo(body.path("attachmentId").asText(), nombre, tipo, body.path("size").asLong(0)));
        } else if (tipo.equalsIgnoreCase("text/plain") && body.hasNonNull("data")) {
            plano.append(decodificar(body.path("data").asText())).append('\n');
        } else if (tipo.equalsIgnoreCase("text/html") && body.hasNonNull("data")) {
            html.append(decodificar(body.path("data").asText())).append('\n');
        }
        for (JsonNode hija : parte.path("parts")) recorrer(hija, plano, html, adjuntos);
    }

    static String decodificar(String base64Url) {
        return new String(Base64.getUrlDecoder().decode(base64Url.replace("=", "")), StandardCharsets.UTF_8);
    }

    static String sinHtml(String html) {
        return html.replaceAll("(?is)<(style|script)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?i)<br\\s*/?>|</p>|</div>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll(" *\\n *", "\n")
                .strip();
    }
}
