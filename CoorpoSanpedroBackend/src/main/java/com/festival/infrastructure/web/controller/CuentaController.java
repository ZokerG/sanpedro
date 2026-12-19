package com.festival.infrastructure.web.controller;

import com.festival.application.dto.auth.CambiarPasswordRequestDTO;
import com.festival.application.usecase.auth.AppAuthUseCase;
import com.festival.entity.Usuario;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Operaciones del usuario autenticado sobre su propia cuenta. */
@RestController
@RequestMapping("/api/cuenta")
@RequiredArgsConstructor
public class CuentaController {

    private final AppAuthUseCase appAuthUseCase;

    /** Módulos del panel que puede usar quien inició sesión (la web arma la barra lateral con esto). */
    @org.springframework.web.bind.annotation.GetMapping("/permisos")
    public ResponseEntity<com.festival.application.dto.configuracion.PermisosCuentaDTO> permisos(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(new com.festival.application.dto.configuracion.PermisosCuentaDTO(usuario.esSuperAdmin(),
                usuario.getPerfilAcceso() != null && usuario.tieneAccesoPanel() && !usuario.esSuperAdmin()
                        ? usuario.getPerfilAcceso().getNombre() : null,
                java.util.Arrays.stream(com.festival.entity.ModuloPanel.values()).filter(usuario.modulos()::contains).toList()));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> cambiarPassword(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody CambiarPasswordRequestDTO request) {
        appAuthUseCase.cambiarPassword(usuario, request);
        return ResponseEntity.noContent().build();
    }
}
