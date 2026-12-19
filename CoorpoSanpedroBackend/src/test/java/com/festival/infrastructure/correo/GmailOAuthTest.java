package com.festival.infrastructure.correo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class GmailOAuthTest {

    private MutableClock clock;
    private GmailOAuth oauth;

    static class MutableClock extends Clock {
        Instant ahora = Instant.parse("2026-12-16T15:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        GmailProperties p = new GmailProperties("cliente-123.apps.googleusercontent.com", "secreto",
                "https://api.example.com/api/correo/oauth/callback", null, "https://panel.example.com");
        oauth = new GmailOAuth(p, clock);
    }

    @Test
    void urlAutorizacion_contieneScopeSoloLecturaYOffline() {
        String state = oauth.nuevoState("admin@empresa.com");
        String url = oauth.urlAutorizacion(state);
        assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .contains("gmail.readonly")
                .doesNotContain("gmail.modify").doesNotContain("gmail.send")
                .contains("access_type=offline")
                .contains("prompt=consent")
                .contains("state=" + state)
                .contains("client_id=cliente-123.apps.googleusercontent.com")
                .contains("redirect_uri=https%3A%2F%2Fapi.example.com%2Fapi%2Fcorreo%2Foauth%2Fcallback");
    }

    @Test
    void state_esDeUnSoloUso() {
        String state = oauth.nuevoState("admin@empresa.com");
        assertThat(oauth.consumirState(state)).contains("admin@empresa.com");
        assertThat(oauth.consumirState(state)).isEmpty();
    }

    @Test
    void state_vencido_rechaza() {
        String state = oauth.nuevoState("admin@empresa.com");
        clock.ahora = clock.ahora.plus(Duration.ofMinutes(11));
        assertThat(oauth.consumirState(state)).isEmpty();
    }

    @Test
    void stateDesconocido_rechaza() {
        assertThat(oauth.consumirState("inventado")).isEmpty();
        assertThat(oauth.consumirState(null)).isEmpty();
    }
}
