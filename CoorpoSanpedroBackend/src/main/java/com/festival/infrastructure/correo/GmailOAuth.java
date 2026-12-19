package com.festival.infrastructure.correo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.correo.PermisoRevocadoException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Flujo OAuth de Google para leer el buzón (solo lectura). */
@Component
public class GmailOAuth {

    public static final String SCOPE = "https://www.googleapis.com/auth/gmail.readonly";
    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    private static final Duration VIGENCIA_STATE = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ObjectMapper JSON = new ObjectMapper();

    private record StatePendiente(String usuario, Instant vence) {}
    private record AccessToken(String valor, Instant vence) {}

    private final GmailProperties props;
    private final Clock clock;
    private final RestClient http = RestClient.create();
    private final Map<String, StatePendiente> states = new ConcurrentHashMap<>();
    private final Map<String, AccessToken> accessTokens = new ConcurrentHashMap<>();

    public GmailOAuth(GmailProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    public String nuevoState(String usuario) {
        Instant ahora = clock.instant();
        states.values().removeIf(s -> s.vence().isBefore(ahora));
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        states.put(state, new StatePendiente(usuario, ahora.plus(VIGENCIA_STATE)));
        return state;
    }

    /** Devuelve quién inició la conexión si el state es válido; un state sirve una sola vez. */
    public Optional<String> consumirState(String state) {
        if (state == null) return Optional.empty();
        StatePendiente s = states.remove(state);
        if (s == null || s.vence().isBefore(clock.instant())) return Optional.empty();
        return Optional.of(s.usuario());
    }

    public String urlAutorizacion(String state) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("client_id", props.clientId());
        q.put("redirect_uri", props.redirectUri());
        q.put("response_type", "code");
        q.put("scope", SCOPE);
        q.put("access_type", "offline");
        q.put("prompt", "consent");
        q.put("include_granted_scopes", "false");
        q.put("state", state);
        StringJoiner j = new StringJoiner("&", AUTH_URL + "?", "");
        q.forEach((k, v) -> j.add(k + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
        return j.toString();
    }

    /** Cambia el código de autorización por un refresh token. */
    public String intercambiarCodigo(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", props.clientId());
        form.add("client_secret", props.clientSecret());
        form.add("redirect_uri", props.redirectUri());
        form.add("grant_type", "authorization_code");
        JsonNode r = postToken(form);
        String refresh = r.path("refresh_token").asText(null);
        if (refresh == null) {
            throw new IllegalStateException("Google no entregó un permiso permanente; vuelve a intentar la conexión.");
        }
        if (!r.path("scope").asText("").contains(SCOPE)) {
            throw new IllegalStateException("No se concedió el permiso de lectura del correo.");
        }
        return refresh;
    }

    /** Access token vigente para el refresh token (en caché hasta 60 s antes de vencer). */
    public String accessToken(String refreshToken) {
        AccessToken t = accessTokens.get(refreshToken);
        if (t != null && t.vence().isAfter(clock.instant().plusSeconds(60))) return t.valor();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", refreshToken);
        form.add("client_id", props.clientId());
        form.add("client_secret", props.clientSecret());
        form.add("grant_type", "refresh_token");
        JsonNode r = postToken(form);
        AccessToken nuevo = new AccessToken(r.path("access_token").asText(),
                clock.instant().plusSeconds(r.path("expires_in").asLong(3600)));
        accessTokens.clear();
        accessTokens.put(refreshToken, nuevo);
        return nuevo.valor();
    }

    public void olvidarAccessToken() {
        accessTokens.clear();
    }

    /** Revoca el permiso en Google (si falla, no importa: el token se borra igual). */
    public void revocar(String token) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("token", token);
            http.post().uri(REVOKE_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toBodilessEntity();
        } catch (Exception ignorado) {
            // El permiso puede estar ya revocado.
        } finally {
            accessTokens.clear();
        }
    }

    private JsonNode postToken(MultiValueMap<String, String> form) {
        try {
            String body = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(String.class);
            return JSON.readTree(body == null ? "{}" : body);
        } catch (HttpClientErrorException e) {
            if (e.getResponseBodyAsString().contains("invalid_grant")) throw new PermisoRevocadoException();
            throw new IllegalStateException("Google rechazó la solicitud de acceso (" + e.getStatusCode().value() + ").");
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Respuesta inesperada de Google.");
        }
    }
}
