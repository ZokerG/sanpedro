package com.festival.infrastructure.correo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Configuración de la conexión con Gmail (todo por variables de entorno; vacío = no configurado). */
@Component
public class GmailProperties {

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String llaveCifrado;
    private final String appWebUrl;
    private CifradorTokens cifrador;

    public GmailProperties(@Value("${app.correo.gmail.client-id:}") String clientId,
                           @Value("${app.correo.gmail.client-secret:}") String clientSecret,
                           @Value("${app.correo.gmail.redirect-uri:}") String redirectUri,
                           @Value("${app.correo.llave-cifrado:}") String llaveCifrado,
                           @Value("${app.web-url:http://localhost:3000}") String appWebUrl) {
        this.clientId = vacioANull(clientId);
        this.clientSecret = vacioANull(clientSecret);
        this.redirectUri = vacioANull(redirectUri);
        this.llaveCifrado = vacioANull(llaveCifrado);
        this.appWebUrl = appWebUrl == null || appWebUrl.isBlank() ? "http://localhost:3000" : appWebUrl.replaceAll("/+$", "");
    }

    private static String vacioANull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    /** Hay credenciales OAuth y una llave de cifrado válida. */
    public boolean configurado() {
        return clientId != null && clientSecret != null && redirectUri != null && CifradorTokens.llaveValida(llaveCifrado);
    }

    public synchronized Optional<CifradorTokens> cifrador() {
        if (cifrador == null && CifradorTokens.llaveValida(llaveCifrado)) {
            cifrador = new CifradorTokens(llaveCifrado);
        }
        return Optional.ofNullable(cifrador);
    }

    public String clientId() { return clientId; }
    public String clientSecret() { return clientSecret; }
    public String redirectUri() { return redirectUri; }
    public String appWebUrl() { return appWebUrl; }
}
