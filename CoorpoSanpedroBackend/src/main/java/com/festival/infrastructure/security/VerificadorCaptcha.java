package com.festival.infrastructure.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Verifica el token de Cloudflare Turnstile del login del panel.
 * Sin TURNSTILE_SECRET queda desactivado (desarrollo). Con secreto, falla cerrado: sin token, con rechazo
 * de Cloudflare o sin poder consultarlo, no se deja pasar. Nunca se registran el secreto ni el token.
 */
@Slf4j
@Component
public class VerificadorCaptcha {

    static final String URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
    private static final Pattern EXITO = Pattern.compile("\"success\"\\s*:\\s*true");

    private final String secreto;
    private final Function<String, String> enviar;

    @Autowired
    public VerificadorCaptcha(@Value("${app.turnstile.secreto:}") String secreto) {
        this(secreto, VerificadorCaptcha::consultarCloudflare);
    }

    VerificadorCaptcha(String secreto, Function<String, String> enviar) {
        this.secreto = secreto == null ? "" : secreto.trim();
        this.enviar = enviar;
        if (!activo()) log.warn("Captcha del login desactivado: falta TURNSTILE_SECRET");
    }

    public boolean activo() {
        return !secreto.isEmpty();
    }

    public boolean valido(String token) {
        if (!activo()) return true;
        if (token == null || token.isBlank()) return false;
        try {
            String cuerpo = "secret=" + URLEncoder.encode(secreto, StandardCharsets.UTF_8)
                    + "&response=" + URLEncoder.encode(token.trim(), StandardCharsets.UTF_8);
            boolean ok = EXITO.matcher(enviar.apply(cuerpo)).find();
            if (!ok) log.warn("Captcha del login rechazado por Cloudflare");
            return ok;
        } catch (RuntimeException e) {
            log.error("No se pudo verificar el captcha con Cloudflare: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private static final HttpClient CLIENTE = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static String consultarCloudflare(String cuerpo) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(URL))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        try {
            return CLIENTE.send(req, HttpResponse.BodyHandlers.ofString()).body();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
