package com.festival.infrastructure.web.controller;

import com.festival.application.dto.asistencia.LectorDTO;
import com.festival.application.dto.asistencia.LectorRequestDTO;
import com.festival.application.dto.asistencia.LectoresDTO;
import com.festival.application.service.asistencia.LectorBiometricoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Configuración de los lectores de huella. Ver: módulo Configuración; crear y editar: super administrador (SecurityConfig). */
@RestController
@RequestMapping("/api/configuracion/lectores")
@RequiredArgsConstructor
@Tag(name = "Configuración · Lectores de huella", description = "Registro de los lectores biométricos y su sede")
public class ConfiguracionLectorController {

    private final LectorBiometricoService servicio;

    @GetMapping
    @Operation(summary = "Lectores registrados y estado de la conexión en vivo")
    public ResponseEntity<LectoresDTO> listar() {
        return ResponseEntity.ok(servicio.listar());
    }

    @PostMapping
    @Operation(summary = "Registrar un lector en una sede")
    public ResponseEntity<LectorDTO> crear(@Valid @RequestBody LectorRequestDTO dto) {
        return ResponseEntity.ok(servicio.crear(dto));
    }

    @PostMapping("/reconectar")
    @Operation(summary = "Reconectar con el lector (tras un corte de energía o de red)")
    public ResponseEntity<LectoresDTO.Escucha> reconectar() {
        return ResponseEntity.ok(servicio.reconectar());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar un lector (nombre, IP, sede, activo)")
    public ResponseEntity<LectorDTO> actualizar(@PathVariable Long id, @Valid @RequestBody LectorRequestDTO dto) {
        return ResponseEntity.ok(servicio.actualizar(id, dto));
    }
}
