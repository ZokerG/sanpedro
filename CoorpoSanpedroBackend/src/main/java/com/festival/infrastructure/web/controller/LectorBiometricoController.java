package com.festival.infrastructure.web.controller;

import com.festival.application.dto.asistencia.*;
import com.festival.application.service.asistencia.LectorBiometricoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Bajo /api/asistencia/**: requiere el módulo de Asistencia (ver SecurityConfig). Solo consulta: los lectores se
 * registran y editan en Configuración ({@link ConfiguracionLectorController}).
 */
@RestController
@RequestMapping("/api/asistencia/lectores")
@RequiredArgsConstructor
@Tag(name = "Lectores de huella", description = "Lectores biométricos y las huellas que reciben")
public class LectorBiometricoController {

    private final LectorBiometricoService servicio;

    @GetMapping
    @Operation(summary = "Estado de la conexión en vivo y lectores registrados (solo lectura)")
    public ResponseEntity<LectoresDTO> listar() {
        return ResponseEntity.ok(servicio.listar());
    }

    @GetMapping("/marcaciones")
    @Operation(summary = "Huellas recibidas en un rango de fechas y qué se hizo con cada una")
    public ResponseEntity<List<MarcacionLectorDTO>> marcaciones(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(servicio.marcaciones(desde, hasta));
    }
}
