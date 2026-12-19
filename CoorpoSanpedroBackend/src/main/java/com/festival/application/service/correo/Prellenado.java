package com.festival.application.service.correo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Datos sacados del correo para prellenar la solicitud. Todos opcionales; la persona los revisa. */
public record Prellenado(String titulo, String descripcion, String sitio, LocalDate fechaRequerida, LocalDate plazoCotizar,
                         String contacto, String referencia, BigDecimal valor, LocalDate validez,
                         /** Planta elegida de la lista de plantas activas (nombre e id), o null. */
                         String planta, Long plantaId) {

    /** Mapa listo para JSON (fechas como YYYY-MM-DD), sin los campos vacíos. */
    public Map<String, Object> comoMapa() {
        Map<String, Object> m = new LinkedHashMap<>();
        poner(m, "titulo", titulo);
        poner(m, "descripcion", descripcion);
        poner(m, "sitio", sitio);
        poner(m, "fechaRequerida", fechaRequerida);
        poner(m, "plazoCotizar", plazoCotizar);
        poner(m, "contacto", contacto);
        poner(m, "referencia", referencia);
        poner(m, "valor", valor);
        poner(m, "validez", validez);
        poner(m, "planta", planta);
        poner(m, "plantaId", plantaId);
        return m;
    }

    private static void poner(Map<String, Object> m, String k, Object v) {
        if (v == null) return;
        m.put(k, v instanceof LocalDate f ? f.toString() : v);
    }
}
