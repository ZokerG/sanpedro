package com.festival.infrastructure.biometrico;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;

/** Peticiones ISAPI al lector con autenticación Digest (primero el 401 con el nonce, luego la petición firmada). */
public class ClienteIsapi {

    public record Respuesta(int estado, String cuerpo) {}

    private final String host;
    private final int puerto;
    private final String usuario;
    private final String clave;
    private final SecureRandom azar = new SecureRandom();
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public ClienteIsapi(String host, int puerto, String usuario, String clave) {
        this.host = host;
        this.puerto = puerto;
        this.usuario = usuario;
        this.clave = clave;
    }

    public Respuesta enviar(String metodo, String ruta, String cuerpo, String tipo, Duration espera) throws Exception {
        URI uri = URI.create("http://" + host + (puerto == 80 ? "" : ":" + puerto) + ruta);
        Duration esperaReto = espera.compareTo(Duration.ofSeconds(10)) < 0 ? espera : Duration.ofSeconds(10);
        HttpResponse<String> reto = http.send(peticion(uri, metodo, cuerpo, tipo, esperaReto, null),
                HttpResponse.BodyHandlers.ofString());
        if (reto.statusCode() != 401) return new Respuesta(reto.statusCode(), reto.body());
        String www = reto.headers().firstValue("WWW-Authenticate").orElse("");
        String firma = DigestHikvision.cabecera(www, metodo, ruta, usuario, clave, HexFormat.of().formatHex(azar.generateSeed(8)));
        HttpResponse<String> r = http.send(peticion(uri, metodo, cuerpo, tipo, espera, firma), HttpResponse.BodyHandlers.ofString());
        return new Respuesta(r.statusCode(), r.body());
    }

    private static HttpRequest peticion(URI uri, String metodo, String cuerpo, String tipo, Duration espera, String firma) {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(espera)
                .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(cuerpo));
        if (tipo != null) b.header("Content-Type", tipo);
        if (firma != null) b.header("Authorization", firma);
        return b.build();
    }
}
