package com.festival.infrastructure.security;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Turnstile de Cloudflare en el login del panel: sin secreto configurado no se exige; con secreto, falla cerrado. */
class VerificadorCaptchaTest {

    List<String> enviados = new ArrayList<>();

    private VerificadorCaptcha con(String secreto, String respuestaCloudflare) {
        return new VerificadorCaptcha(secreto, cuerpo -> { enviados.add(cuerpo); return respuestaCloudflare; });
    }

    @Test
    void sinSecreto_estaDesactivado_yAceptaSinToken() {
        VerificadorCaptcha v = con("", "{}");
        assertThat(v.activo()).isFalse();
        assertThat(v.valido(null)).isTrue();
        assertThat(enviados).isEmpty();
    }

    @Test
    void conSecreto_sinToken_rechazaSinLlamarACloudflare() {
        VerificadorCaptcha v = con("secreto", "{\"success\":true}");
        assertThat(v.valido(null)).isFalse();
        assertThat(v.valido("  ")).isFalse();
        assertThat(enviados).isEmpty();
    }

    @Test
    void conSecreto_cloudflareConfirma_acepta_yEnviaSecretoYToken() {
        VerificadorCaptcha v = con("mi-secreto", "{\"success\": true, \"hostname\":\"alphaoilsas.com\"}");
        assertThat(v.valido("token-del-widget")).isTrue();
        assertThat(enviados).singleElement().satisfies(c -> {
            assertThat(c).contains("secret=mi-secreto");
            assertThat(c).contains("response=token-del-widget");
        });
    }

    @Test
    void conSecreto_cloudflareRechaza_rechaza() {
        assertThat(con("s", "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}").valido("t")).isFalse();
    }

    @Test
    void conSecreto_errorDeRed_fallaCerrado() {
        VerificadorCaptcha v = new VerificadorCaptcha("s", cuerpo -> { throw new UncheckedIOException(new IOException("sin red")); });
        assertThat(v.valido("t")).isFalse();
    }
}
