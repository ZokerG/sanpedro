package com.festival.infrastructure.web.controller;

import com.festival.application.dto.auth.AuthRequestDTO;
import com.festival.application.dto.auth.AuthResponseDTO;
import com.festival.application.usecase.auth.AuthUseCase;
import com.festival.infrastructure.security.LimiteIntentosLogin;
import com.festival.infrastructure.security.VerificadorCaptcha;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Login del panel: primero el límite de intentos, luego el captcha y solo entonces la contraseña. */
class LoginPanelTest {

    AuthUseCase auth = mock(AuthUseCase.class);
    VerificadorCaptcha captcha = mock(VerificadorCaptcha.class);
    LimiteIntentosLogin limite = mock(LimiteIntentosLogin.class);
    HttpServletRequest req = mock(HttpServletRequest.class);
    AuthController controller = new AuthController(auth, captcha, limite);

    @BeforeEach
    void preparar() {
        when(req.getRemoteAddr()).thenReturn("10.0.0.1");
        when(req.getHeader("X-Forwarded-For")).thenReturn("200.1.2.3, 10.0.0.9");
    }

    @Test
    void captchaInvalido_noRevisaLaContrasena_yCuentaComoFallo() {
        when(captcha.valido("malo")).thenReturn(false);
        assertThatThrownBy(() -> controller.login(new AuthRequestDTO("a@x.com", "clave", "malo"), req))
                .isInstanceOf(IllegalArgumentException.class);
        verify(auth, never()).authenticate(any());
        verify(limite).fallo("a@x.com", "200.1.2.3");
    }

    @Test
    void contrasenaIncorrecta_registraElFallo_conLaIpDelCliente() {
        when(captcha.valido("ok")).thenReturn(true);
        when(auth.authenticate(any())).thenThrow(new BadCredentialsException("x"));
        assertThatThrownBy(() -> controller.login(new AuthRequestDTO("a@x.com", "mala", "ok"), req))
                .isInstanceOf(BadCredentialsException.class);
        verify(limite).verificar("a@x.com", "200.1.2.3");
        verify(limite).fallo("a@x.com", "200.1.2.3");
    }

    @Test
    void loginCorrecto_limpiaLosFallos() {
        when(captcha.valido("ok")).thenReturn(true);
        when(auth.authenticate(any())).thenReturn(new AuthResponseDTO("jwt", "a@x.com", "SUPER_ADMIN"));
        controller.login(new AuthRequestDTO("a@x.com", "buena", "ok"), req);
        verify(limite).exito("a@x.com");
        verify(limite, never()).fallo(any(), any());
    }

    @Test
    void sinProxyDelante_usaLaIpDeLaConexion() {
        when(req.getHeader("X-Forwarded-For")).thenReturn(null);
        when(captcha.valido(any())).thenReturn(true);
        when(auth.authenticate(any())).thenThrow(new BadCredentialsException("x"));
        assertThatThrownBy(() -> controller.login(new AuthRequestDTO("a@x.com", "mala", null), req));
        verify(limite).fallo("a@x.com", "10.0.0.1");
    }
}
