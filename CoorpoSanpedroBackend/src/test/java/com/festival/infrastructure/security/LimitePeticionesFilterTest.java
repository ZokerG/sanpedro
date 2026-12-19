package com.festival.infrastructure.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Límite general de peticiones por IP (protección básica contra inundaciones HTTP). */
class LimitePeticionesFilterTest {

    AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-12-19T15:00:00Z"));
    Clock reloj = new Clock() {
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return ahora.get(); }
    };
    AtomicInteger pasaron = new AtomicInteger();
    FilterChain cadena = (req, res) -> pasaron.incrementAndGet();

    private MockHttpServletResponse pedir(LimitePeticionesFilter f, String metodo, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(metodo, "/api/personal");
        req.addHeader("X-Forwarded-For", ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, cadena);
        return res;
    }

    @Test
    void dentroDelLimite_pasanTodas() throws Exception {
        LimitePeticionesFilter f = new LimitePeticionesFilter(5, reloj);
        for (int i = 0; i < 5; i++) assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(pasaron.get()).isEqualTo(5);
    }

    @Test
    void alSuperarlo_responde429ConRetryAfter_ySoloAEsaIp() throws Exception {
        LimitePeticionesFilter f = new LimitePeticionesFilter(3, reloj);
        for (int i = 0; i < 3; i++) pedir(f, "GET", "1.1.1.1");
        MockHttpServletResponse bloqueada = pedir(f, "POST", "1.1.1.1");
        assertThat(bloqueada.getStatus()).isEqualTo(429);
        assertThat(bloqueada.getHeader("Retry-After")).isNotBlank();
        assertThat(bloqueada.getContentAsString()).contains("Demasiadas peticiones");
        assertThat(pasaron.get()).isEqualTo(3);
        assertThat(pedir(f, "GET", "2.2.2.2").getStatus()).isEqualTo(200);
    }

    @Test
    void conElTiempo_seRecuperaCapacidad() throws Exception {
        LimitePeticionesFilter f = new LimitePeticionesFilter(60, reloj);
        for (int i = 0; i < 60; i++) pedir(f, "GET", "1.1.1.1");
        assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(429);
        ahora.set(ahora.get().plus(Duration.ofSeconds(10)));   // 60/min → 10 nuevas en 10 s
        for (int i = 0; i < 10; i++) assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(429);
    }

    @Test
    void lasOptionsDelNavegador_noCuentan() throws Exception {
        LimitePeticionesFilter f = new LimitePeticionesFilter(2, reloj);
        for (int i = 0; i < 10; i++) pedir(f, "OPTIONS", "1.1.1.1");
        assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    void conLimiteCero_estaDesactivado() throws Exception {
        LimitePeticionesFilter f = new LimitePeticionesFilter(0, reloj);
        for (int i = 0; i < 100; i++) assertThat(pedir(f, "GET", "1.1.1.1").getStatus()).isEqualTo(200);
    }
}
