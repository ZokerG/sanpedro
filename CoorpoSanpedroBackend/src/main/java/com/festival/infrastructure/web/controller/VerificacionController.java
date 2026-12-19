package com.festival.infrastructure.web.controller;

import com.festival.application.dto.verificacion.MarcacionRevisionDTO;
import com.festival.application.dto.verificacion.ResumenVerificacionDTO;
import com.festival.application.dto.verificacion.RevisionRequestDTO;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.EstadoVerificacion;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Solo administradores (ver SecurityConfig). */
@RestController
@RequestMapping("/api/asistencia/verificacion")
@RequiredArgsConstructor
@Tag(name = "Verificación facial", description = "Resultado de comparar las fotos de las marcaciones y revisión manual")
public class VerificacionController {

    private final VerificacionUseCase verificacionUseCase;

    @GetMapping("/resumen")
    @Operation(summary = "Si la verificación está activa y cuántas marcaciones hay pendientes o en revisión")
    public ResponseEntity<ResumenVerificacionDTO> resumen() {
        return ResponseEntity.ok(verificacionUseCase.resumen());
    }

    @GetMapping
    @Operation(summary = "Marcaciones en un estado de verificación (por defecto, las que esperan revisión). "
            + "Con estado=UBICACION, las de ubicación no verificada sin revisar.")
    public ResponseEntity<List<MarcacionRevisionDTO>> listar(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long plantaId) {
        if ("UBICACION".equalsIgnoreCase(estado)) {
            return ResponseEntity.ok(verificacionUseCase.listarUbicacionNoVerificada(plantaId));
        }
        EstadoVerificacion filtro;
        try {
            filtro = estado == null || estado.isBlank() ? null : EstadoVerificacion.valueOf(estado.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Estado de verificación no válido: " + estado);
        }
        return ResponseEntity.ok(verificacionUseCase.listar(filtro, plantaId));
    }

    @PostMapping("/{id}/revision")
    @Operation(summary = "Aprobar o rechazar una marcación (queda registrado quién y por qué)")
    public ResponseEntity<MarcacionRevisionDTO> revisar(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @Valid @RequestBody RevisionRequestDTO dto) {
        return ResponseEntity.ok(verificacionUseCase.revisar(id, dto, usuario));
    }
}
