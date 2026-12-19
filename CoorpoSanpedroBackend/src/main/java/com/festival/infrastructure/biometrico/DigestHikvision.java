package com.festival.infrastructure.biometrico;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Autenticación HTTP Digest (MD5, qop=auth) que exige la API ISAPI del lector. */
public final class DigestHikvision {

    private static final Pattern PARAM = Pattern.compile("(\\w+)=(?:\"([^\"]*)\"|([^,\\s]+))");

    private DigestHikvision() {}

    /** Cabecera Authorization a partir del WWW-Authenticate del 401. */
    public static String cabecera(String wwwAuthenticate, String metodo, String uri, String usuario, String clave, String cnonce) {
        Map<String, String> p = new HashMap<>();
        Matcher m = PARAM.matcher(wwwAuthenticate);
        while (m.find()) p.put(m.group(1), m.group(2) != null ? m.group(2) : m.group(3));
        String nc = "00000001";
        String ha1 = md5(usuario + ":" + p.get("realm") + ":" + clave);
        String ha2 = md5(metodo + ":" + uri);
        String respuesta = md5(ha1 + ":" + p.get("nonce") + ":" + nc + ":" + cnonce + ":auth:" + ha2);
        return "Digest username=\"" + usuario + "\", realm=\"" + p.get("realm") + "\", nonce=\"" + p.get("nonce")
                + "\", uri=\"" + uri + "\", qop=auth, nc=" + nc + ", cnonce=\"" + cnonce + "\", response=\"" + respuesta + "\""
                + (p.containsKey("opaque") ? ", opaque=\"" + p.get("opaque") + "\"" : "");
    }

    private static String md5(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
