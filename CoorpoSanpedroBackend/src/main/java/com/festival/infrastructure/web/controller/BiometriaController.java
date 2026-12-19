package com.festival.infrastructure.web.controller;

import com.festival.application.dto.biometria.BiometriaDetalleDTO;
import com.festival.application.dto.contrato.MotivoRequestDTO;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Registro facial de los trabajadores (solo administradores, ver SecurityConfig). */
@RestController
@RequestMapping("/api/personal/{personalId}/biometria")
@RequiredArgsConstructor
@Tag(name = "Biometría", description = "Autorización y fotos de referencia del rostro")
public class BiometriaController {

    private final BiometriaUseCase biometriaUseCase;

    @GetMapping
    @Operation(summary = "Autorización firmada y fotos de referencia del trabajador")
    public ResponseEntity<BiometriaDetalleDTO> detalle(@PathVariable Long personalId) {
        return ResponseEntity.ok(biometriaUseCase.detalle(personalId));
    }

    @PostMapping("/revocar")
    @Operation(summary = "El trabajador revoca su autorización: se eliminan sus fotos de referencia")
    public ResponseEntity<BiometriaDetalleDTO> revocar(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long personalId,
            @Valid @RequestBody MotivoRequestDTO dto) {
        return ResponseEntity.ok(biometriaUseCase.revocar(personalId, dto.texto(), usuario));
    }
}
