package com.festival.infrastructure.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Los dominios que pueden llamar al backend vienen de CORS_ORIGENES (separados por coma). */
class OrigenesCorsTest {

    @Test
    void separaPorComaYQuitaEspaciosYVacios() {
        assertThat(SecurityConfig.origenes(" https://main.d1abc.amplifyapp.com , https://panel.empresa.com,, "))
                .containsExactly("https://main.d1abc.amplifyapp.com", "https://panel.empresa.com");
    }

    @Test
    void sinConfigurar_soloLocal() {
        assertThat(SecurityConfig.origenes("")).containsExactly("http://localhost:*");
        assertThat(SecurityConfig.origenes(null)).containsExactly("http://localhost:*");
    }
}
