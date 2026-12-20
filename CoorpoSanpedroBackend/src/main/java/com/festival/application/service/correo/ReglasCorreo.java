package com.festival.application.service.correo;

import com.festival.entity.Cliente;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Decide, sin IA, si un correo viene de un cliente y qué referencia trae en el asunto. */
@Component
public class ReglasCorreo {

    static final Set<String> DOMINIOS_PUBLICOS = Set.of(
            "gmail.com", "googlemail.com", "hotmail.com", "outlook.com", "live.com", "yahoo.com", "yahoo.es", "icloud.com");

    public Optional<Coincidencia> evaluar(CorreoEntrante c, List<Cliente> clientesActivos, String buzonPropio, String etiqueta) {
        String remitente = ReenvioParser.correoDe(c.remitente()).orElse(null);
        if (remitente == null) return Optional.empty();
        String propio = buzonPropio == null ? null : buzonPropio.toLowerCase(Locale.ROOT);
        boolean esPropio = remitente.equals(propio);
        if (esPropio || DOMINIOS_PUBLICOS.contains(dominio(remitente))) {
            // Reenvío (desde el buzón conectado u otra cuenta personal): manda el primer remitente corporativo
            List<String> reenviados = ReenvioParser.remitentesReenviados(c.texto()).stream()
                    .filter(r -> !r.equals(propio)).toList();
            Optional<String> original = reenviados.stream().filter(r -> !DOMINIOS_PUBLICOS.contains(dominio(r))).findFirst()
                    .or(() -> esPropio ? reenviados.stream().findFirst() : Optional.empty());
            if (original.isPresent()) remitente = original.get();
            else if (esPropio) return Optional.empty();
        }
        String dominio = dominio(remitente);

        if (!DOMINIOS_PUBLICOS.contains(dominio)) {
            for (Cliente cli : clientesActivos) {
                if (dominiosDe(cli).contains(dominio)) {
                    return Optional.of(new Coincidencia(cli, remitente, referencia(cli, c.asunto()), "DOMINIO"));
                }
            }
        }
        boolean etiquetado = etiqueta != null && c.etiquetas() != null
                && c.etiquetas().stream().anyMatch(e -> e.equalsIgnoreCase(etiqueta));
        return etiquetado ? Optional.of(new Coincidencia(null, remitente, null, "ETIQUETA")) : Optional.empty();
    }

    static Set<String> dominiosDe(Cliente cli) {
        Set<String> r = new HashSet<>();
        for (String correo : new String[]{cli.getContactoEmail(), cli.getCorreoFacturacion()}) {
            ReenvioParser.correoDe(correo).map(x -> x.substring(x.indexOf('@') + 1))
                    .filter(d -> !DOMINIOS_PUBLICOS.contains(d)).ifPresent(r::add);
        }
        if (cli.getDominiosCorreo() != null) {
            for (String d : cli.getDominiosCorreo().split(",")) {
                if (!d.isBlank()) r.add(d.trim().toLowerCase(Locale.ROOT));
            }
        }
        return r;
    }

    /** Sin patrón del cliente: un código al inicio del asunto (tras RV:/Fwd:), como «SCN 2090» u «OC-4512». */
    private static final Pattern CODIGO_INICIAL = Pattern.compile(
            "^(?:\\s*(?:fwd?|re|rv|reenviar|respuesta)\\s*:\\s*)*([A-Z]{2,5}[ -]?\\d{3,8})\\b", Pattern.CASE_INSENSITIVE);

    static String referencia(Cliente cli, String asunto) {
        if (asunto == null) return null;
        if (cli.getPatronReferencia() == null || cli.getPatronReferencia().isBlank()) {
            Matcher m = CODIGO_INICIAL.matcher(asunto.strip());
            return m.find() ? m.group(1).replaceAll("\\s+", " ").toUpperCase(Locale.ROOT) : null;
        }
        try {
            Matcher m = Pattern.compile(cli.getPatronReferencia(), Pattern.CASE_INSENSITIVE).matcher(asunto);
            if (!m.find()) return null;
            String r = m.group().trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
            return r.length() > 100 ? r.substring(0, 100) : r;
        } catch (PatternSyntaxException e) {
            return null;
        }
    }

    private static String dominio(String correo) {
        return correo.substring(correo.indexOf('@') + 1);
    }
}
