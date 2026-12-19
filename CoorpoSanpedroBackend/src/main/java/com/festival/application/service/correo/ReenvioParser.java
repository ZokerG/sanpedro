package com.festival.application.service.correo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Encuentra el remitente original dentro de un correo reenviado. */
public final class ReenvioParser {

    private static final Pattern BLOQUE = Pattern.compile(
            "-{5,}\\s*(Forwarded message|Mensaje reenviado|Mensaje original|Original Message)\\s*-{5,}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LINEA_DE = Pattern.compile("^\\s*(De|From)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    private ReenvioParser() {}

    public static Optional<String> remitenteOriginal(String texto) {
        if (texto == null) return Optional.empty();
        Matcher b = BLOQUE.matcher(texto);
        if (!b.find()) return Optional.empty();
        Matcher de = LINEA_DE.matcher(texto);
        if (!de.find(b.end())) return Optional.empty();
        return correoDe(de.group(2));
    }

    /** Todos los remitentes de los bloques reenviados, del más externo al más interno (reenvíos de reenvíos). */
    public static List<String> remitentesReenviados(String texto) {
        List<String> out = new ArrayList<>();
        if (texto == null) return out;
        Matcher b = BLOQUE.matcher(texto);
        if (!b.find()) return out;
        Matcher de = LINEA_DE.matcher(texto);
        int desde = b.end();
        while (de.find(desde)) {
            correoDe(de.group(2)).filter(c -> !out.contains(c)).ifPresent(out::add);
            desde = de.end();
        }
        return out;
    }

    /** "Ana <ana@x.com>" → "ana@x.com"; "ana@x.com" → "ana@x.com". */
    public static Optional<String> correoDe(String encabezado) {
        if (encabezado == null) return Optional.empty();
        Matcher m = Pattern.compile("[A-Za-z0-9._%+'-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").matcher(encabezado);
        return m.find() ? Optional.of(m.group().toLowerCase(Locale.ROOT)) : Optional.empty();
    }
}
