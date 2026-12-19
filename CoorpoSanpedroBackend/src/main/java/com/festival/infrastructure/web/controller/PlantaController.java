package com.festival.infrastructure.web.controller;

import com.festival.application.dto.planta.*;
import com.festival.application.usecase.planta.PlantaUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Catálogos de operación (solo administradores, ver SecurityConfig). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Plantas", description = "Plantas, áreas y turnos")
public class PlantaController {

    private final PlantaUseCase plantaUseCase;

    // ─── Plantas ────────────────────────────────────────────────────────────

    @GetMapping("/plantas")
    @Operation(summary = "Listar plantas", description = "Si ?activa=true solo retorna activas")
    public ResponseEntity<List<PlantaDTO>> obtenerPlantas(
            @RequestParam(required = false, defaultValue = "false") boolean activa) {
        return ResponseEntity.ok(plantaUseCase.obtenerPlantas(activa));
    }

    @GetMapping("/plantas/{id}")
    public ResponseEntity<PlantaDTO> obtenerPlanta(@PathVariable Long id) {
        return ResponseEntity.ok(plantaUseCase.obtenerPlanta(id));
    }

    @PostMapping("/plantas")
    public ResponseEntity<PlantaDTO> crearPlanta(@Valid @RequestBody PlantaRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plantaUseCase.crearPlanta(dto));
    }

    @PutMapping("/plantas/{id}")
    public ResponseEntity<PlantaDTO> actualizarPlanta(@PathVariable Long id, @Valid @RequestBody PlantaRequestDTO dto) {
        return ResponseEntity.ok(plantaUseCase.actualizarPlanta(id, dto));
    }

    @PatchMapping("/plantas/{id}/toggle-activa")
    public ResponseEntity<Void> toggleActivaPlanta(@PathVariable Long id) {
        plantaUseCase.toggleActivaPlanta(id);
        return ResponseEntity.noContent().build();
    }

    // ─── Áreas ──────────────────────────────────────────────────────────────

    @GetMapping("/plantas/{plantaId}/areas")
    public ResponseEntity<List<AreaDTO>> obtenerAreas(@PathVariable Long plantaId) {
        return ResponseEntity.ok(plantaUseCase.obtenerAreas(plantaId));
    }

    @PostMapping("/areas")
    public ResponseEntity<AreaDTO> crearArea(@Valid @RequestBody AreaRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plantaUseCase.crearArea(dto));
    }

    @PutMapping("/areas/{id}")
    public ResponseEntity<AreaDTO> actualizarArea(@PathVariable Long id, @Valid @RequestBody AreaRequestDTO dto) {
        return ResponseEntity.ok(plantaUseCase.actualizarArea(id, dto));
    }

    @PatchMapping("/areas/{id}/toggle-activa")
    public ResponseEntity<Void> toggleActivaArea(@PathVariable Long id) {
        plantaUseCase.toggleActivaArea(id);
        return ResponseEntity.noContent().build();
    }

    // ─── Turnos ─────────────────────────────────────────────────────────────

    @GetMapping("/plantas/{plantaId}/turnos")
    public ResponseEntity<List<TurnoDTO>> obtenerTurnos(@PathVariable Long plantaId) {
        return ResponseEntity.ok(plantaUseCase.obtenerTurnos(plantaId));
    }

    @PostMapping("/turnos")
    public ResponseEntity<TurnoDTO> crearTurno(@Valid @RequestBody TurnoRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(plantaUseCase.crearTurno(dto));
    }

    @PutMapping("/turnos/{id}")
    public ResponseEntity<TurnoDTO> actualizarTurno(@PathVariable Long id, @Valid @RequestBody TurnoRequestDTO dto) {
        return ResponseEntity.ok(plantaUseCase.actualizarTurno(id, dto));
    }

    @PatchMapping("/turnos/{id}/toggle-activo")
    public ResponseEntity<Void> toggleActivoTurno(@PathVariable Long id) {
        plantaUseCase.toggleActivoTurno(id);
        return ResponseEntity.noContent().build();
    }
}
