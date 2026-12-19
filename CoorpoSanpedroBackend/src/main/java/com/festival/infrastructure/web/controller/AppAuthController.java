package com.festival.infrastructure.web.controller;

import com.festival.application.dto.auth.AppLoginRequestDTO;
import com.festival.application.dto.auth.AppLoginResponseDTO;
import com.festival.application.usecase.auth.AppAuthUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/app")
@RequiredArgsConstructor
public class AppAuthController {

    private final AppAuthUseCase appAuthUseCase;

    /**
     * Valida correo de contacto + contraseña y retorna JWT + datos del personal.
     */
    @PostMapping("/login")
    public ResponseEntity<AppLoginResponseDTO> login(
            @Valid @RequestBody AppLoginRequestDTO request) {
        return ResponseEntity.ok(appAuthUseCase.login(request));
    }
}
