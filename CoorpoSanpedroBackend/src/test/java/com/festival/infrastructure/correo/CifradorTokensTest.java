package com.festival.infrastructure.correo;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CifradorTokensTest {

    private static String llave(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    private final CifradorTokens cifrador = new CifradorTokens(llave(32));

    @Test
    void idaYVuelta() {
        assertThat(cifrador.descifrar(cifrador.cifrar("1//token-de-prueba"))).isEqualTo("1//token-de-prueba");
    }

    @Test
    void mismoTexto_cifradosDistintos() {
        assertThat(cifrador.cifrar("abc")).isNotEqualTo(cifrador.cifrar("abc"));
    }

    @Test
    void alterado_falla() {
        byte[] b = Base64.getDecoder().decode(cifrador.cifrar("abc"));
        b[b.length - 1] ^= 1;
        String alterado = Base64.getEncoder().encodeToString(b);
        assertThatThrownBy(() -> cifrador.descifrar(alterado))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo descifrar el token.");
    }

    @Test
    void llaveCorta_invalida() {
        assertThat(CifradorTokens.llaveValida(llave(16))).isFalse();
        assertThat(CifradorTokens.llaveValida(llave(32))).isTrue();
        assertThat(CifradorTokens.llaveValida(null)).isFalse();
        assertThat(CifradorTokens.llaveValida("no-es-base64!")).isFalse();
    }
}
