package com.festival.infrastructure.web.controller;

import com.festival.application.dto.auth.AuthRequestDTO;
import com.festival.application.dto.auth.AuthResponseDTO;
import com.festival.application.usecase.auth.AuthUseCase;
import com.festival.infrastructure.security.LimiteIntentosLogin;
import com.festival.infrastructure.security.VerificadorCaptcha;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthUseCase authUseCase;
    private final VerificadorCaptcha captcha;
    private final LimiteIntentosLogin limite;

    /** Login del panel web: límite de intentos → captcha (Turnstile) → contraseña. La app usa /app/login. */
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody AuthRequestDTO request, HttpServletRequest http) {
        String ip = ipCliente(http);
        limite.verificar(request.correo(), ip);
        if (!captcha.valido(request.captcha())) {
            limite.fallo(request.correo(), ip);
            throw new IllegalArgumentException("No pudimos verificar que no eres un robot. Recarga la página e inténtalo de nuevo.");
        }
        try {
            AuthResponseDTO response = authUseCase.authenticate(request);
            limite.exito(request.correo());
            return ResponseEntity.ok(response);
        } catch (AuthenticationException e) {
            limite.fallo(request.correo(), ip);
            throw e;
        }
    }

    /** En producción Caddy pone la IP real del cliente en X-Forwarded-For (descarta la que envíe el cliente). */
    static String ipCliente(HttpServletRequest http) {
        String reenviada = http.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) return reenviada.split(",")[0].trim();
        return http.getRemoteAddr();
    }

    @PostMapping("/renovar")
    public ResponseEntity<AuthResponseDTO> renovar(@org.springframework.security.core.annotation.AuthenticationPrincipal
                                                   com.festival.entity.Usuario usuario) {
        return ResponseEntity.ok(authUseCase.renovar(usuario));
    }
}
