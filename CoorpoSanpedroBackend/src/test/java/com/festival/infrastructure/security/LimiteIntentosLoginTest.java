package com.festival.infrastructure.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Límite de intentos fallidos del login del panel: 5 por correo y 20 por IP cada 15 minutos. */
class LimiteIntentosLoginTest {

    AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-12-19T15:00:00Z"));
    Clock reloj = new Clock() {
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return ahora.get(); }
    };
    LimiteIntentosLogin limite = new LimiteIntentosLogin(reloj);

    @Test
    void cincoFallosDelMismoCorreo_bloqueanElSiguiente_sinImportarMayusculas() {
        for (int i = 0; i < 5; i++) {
            limite.verificar("ana@x.com", "1.1.1." + i);
            limite.fallo("ana@x.com", "1.1.1." + i);
        }
        assertThatThrownBy(() -> limite.verificar("ANA@x.com", "9.9.9.9")).isInstanceOf(DemasiadosIntentosException.class);
        limite.verificar("otro@x.com", "9.9.9.9");
    }

    @Test
    void unLoginCorrecto_limpiaLosFallosDelCorreo() {
        for (int i = 0; i < 4; i++) limite.fallo("ana@x.com", "1.1.1.1");
        limite.exito("ana@x.com");
        for (int i = 0; i < 4; i++) limite.fallo("ana@x.com", "1.1.1.1");
        limite.verificar("ana@x.com", "1.1.1.1");
    }

    @Test
    void veinteFallosDesdeLaMismaIp_bloqueanEsaIp() {
        for (int i = 0; i < 20; i++) limite.fallo("u" + i + "@x.com", "5.5.5.5");
        assertThatThrownBy(() -> limite.verificar("nuevo@x.com", "5.5.5.5")).isInstanceOf(DemasiadosIntentosException.class);
        limite.verificar("nuevo@x.com", "6.6.6.6");
    }

    @Test
    void pasadaLaVentana_seVuelvePermitir() {
        for (int i = 0; i < 5; i++) limite.fallo("ana@x.com", "1.1.1.1");
        ahora.set(ahora.get().plus(Duration.ofMinutes(16)));
        limite.verificar("ana@x.com", "1.1.1.1");
    }
}
