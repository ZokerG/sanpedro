package com.festival.infrastructure.biometrico;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Evento de control de acceso del lector, con los nombres normalizados: el alertStream trae
 * majorEventType/subEventType/dateTime y la búsqueda AcsEvent trae major/minor/time.
 */
public record EventoLector(int major, int sub, Long serial, String cedula, OffsetDateTime fechaHora, String dispositivo) {

    static final int ACCESO = 5;
    static final int HUELLA = 38;
    static final int TARJETA = 1;

    /** Solo huella o tarjeta reconocida, con cédula y hora: lo demás (puerta, sistema, no registrados) no es marcación. */
    public boolean esMarcacion() {
        return major == ACCESO && (sub == HUELLA || sub == TARJETA) && cedula != null && !cedula.isBlank() && fechaHora != null;
    }

    public String metodo() {
        return sub == HUELLA ? "HUELLA" : sub == TARJETA ? "TARJETA" : "OTRO";
    }

    /** Vacío si no es un evento de control de acceso (latidos y otros). */
    public static Optional<EventoLector> desdeAlertStream(JsonNode ev) {
        if (!"AccessControllerEvent".equals(ev.path("eventType").asText())) return Optional.empty();
        JsonNode a = ev.path("AccessControllerEvent");
        return Optional.of(new EventoLector(a.path("majorEventType").asInt(-1), a.path("subEventType").asInt(-1),
                serial(a), texto(a, "employeeNoString"), fecha(ev.path("dateTime").asText(null)), texto(a, "deviceName")));
    }

    public static Optional<EventoLector> desdeAcsEvent(JsonNode ev) {
        if (!ev.has("major")) return Optional.empty();
        return Optional.of(new EventoLector(ev.path("major").asInt(-1), ev.path("minor").asInt(-1), serial(ev),
                texto(ev, "employeeNoString"), fecha(ev.path("time").asText(null)), null));
    }

    private static Long serial(JsonNode n) {
        return n.hasNonNull("serialNo") ? n.get("serialNo").asLong() : null;
    }

    private static String texto(JsonNode n, String campo) {
        String v = n.path(campo).asText(null);
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static OffsetDateTime fecha(String v) {
        if (v == null || v.isBlank()) return null;
        try {
            return OffsetDateTime.parse(v);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
