package com.festival.infrastructure.ia;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.correo.ClasificacionCorreo;
import com.festival.entity.IntencionCorreo;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Lee la respuesta de la Decisions API. Sin una intención válida no hay clasificación. */
public final class JevRespuesta {

    private static final ObjectMapper JSON = new ObjectMapper();

    private JevRespuesta() {}

    public static Optional<ClasificacionCorreo> parse(String json) {
        JsonNode raiz;
        try {
            raiz = JSON.readTree(json);
        } catch (Exception e) {
            return Optional.empty();
        }
        if (raiz == null) return Optional.empty();
        JsonNode respuestas = raiz.path("answers");
        JsonNode in = respuestas.path("intencion");
        if (!"choice".equals(in.path("type").asText())) return Optional.empty();
        IntencionCorreo intencion;
        try {
            intencion = IntencionCorreo.valueOf(in.path("choice").asText("").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        double confianza = in.hasNonNull("confidence") ? in.get("confidence").asDouble() : maxProbabilidad(in.path("probabilities"));

        JsonNode t = respuestas.path("es_trabajo_de_cliente");
        Double esTrabajo = "noul".equals(t.path("type").asText()) && t.hasNonNull("noul") ? t.get("noul").asDouble() : null;
        JsonNode u = respuestas.path("urgencia");
        Double urgencia = "score".equals(u.path("type").asText()) && u.hasNonNull("score") ? u.get("score").asDouble() : null;

        return Optional.of(new ClasificacionCorreo(intencion, confianza, esTrabajo, urgencia, respuestas.toString()));
    }

    private static double maxProbabilidad(JsonNode probs) {
        double max = 0;
        for (Iterator<Map.Entry<String, JsonNode>> it = probs.fields(); it.hasNext(); ) {
            max = Math.max(max, it.next().getValue().asDouble());
        }
        return max;
    }
}
