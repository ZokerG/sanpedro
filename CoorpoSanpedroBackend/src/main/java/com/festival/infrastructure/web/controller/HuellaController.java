package com.festival.infrastructure.web.controller;

import com.festival.application.dto.asistencia.HuellasDTO;
import com.festival.application.service.asistencia.HuellaService;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Bajo /api/personal/**: requiere el módulo de Trabajadores (ver SecurityConfig). */
@RestController
@RequestMapping("/api/personal/{personalId}/huellas")
@RequiredArgsConstructor
@Tag(name = "Huellas", description = "Registro de huellas del trabajador en el lector")
public class HuellaController {

    private final HuellaService servicio;

    @GetMapping
    @Operation(summary = "Dedos registrados del trabajador y si se puede registrar")
    public ResponseEntity<HuellasDTO> estado(@PathVariable Long personalId) {
        return ResponseEntity.ok(servicio.estado(personalId));
    }

    @PostMapping("/{dedo}")
    @Operation(summary = "Registrar un dedo (1–10): el lector pide el dedo y hay unos 10 s para ponerlo")
    public ResponseEntity<HuellasDTO> registrar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long personalId,
                                                @PathVariable int dedo) {
        return ResponseEntity.ok(servicio.registrar(personalId, dedo, usuario));
    }

    @DeleteMapping
    @Operation(summary = "Sacar al trabajador del lector con todas sus huellas")
    public ResponseEntity<HuellasDTO> quitar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long personalId) {
        return ResponseEntity.ok(servicio.quitar(personalId, usuario));
    }
}
