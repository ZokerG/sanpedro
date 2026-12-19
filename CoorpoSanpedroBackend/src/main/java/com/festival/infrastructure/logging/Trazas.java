package com.festival.infrastructure.logging;

/**
 * Utilidades para escribir trazas sin exponer datos sensibles.
 * Nunca se registran contraseñas, tokens, llaves, fotos ni enlaces firmados.
 */
public final class Trazas {

    /** Atributo de la petición con el id del usuario autenticado (lo pone el filtro JWT). */
    public static final String ATRIBUTO_USUARIO = "traza.usuarioId";
    /** Clave del MDC con el identificador corto de la petición. */
    public static final String MDC_PETICION = "req";

    private Trazas() {}

    /** "carlos.quintero@gmail.com" → "ca***@gmail.com". */
    public static String correo(String correo) {
        if (correo == null || correo.isBlank()) return "(vacío)";
        String c = correo.trim();
        int arroba = c.indexOf('@');
        if (arroba <= 0) return "***";
        String usuario = c.substring(0, arroba);
        return usuario.substring(0, Math.min(2, usuario.length())) + "***" + c.substring(arroba);
    }

    /** "1234567890" → "******7890": deja ver los últimos 4 dígitos solo si el documento tiene más de 4. */
    public static String documento(String documento) {
        if (documento == null || documento.isBlank()) return "-";
        String d = documento.trim();
        if (d.length() <= 4) return "*".repeat(d.length());
        return "*".repeat(d.length() - 4) + d.substring(d.length() - 4);
    }

    /** Tamaño legible de un archivo. */
    public static String tamano(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.0f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024));
    }
}
