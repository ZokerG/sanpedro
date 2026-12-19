package com.festival.infrastructure.web.controller;

import com.festival.application.dto.auth.AsignarPasswordRequestDTO;
import com.festival.application.dto.encargado.EncargadoDTO;
import com.festival.application.dto.encargado.EncargadoRequestDTO;
import com.festival.application.usecase.encargado.EncargadoUseCase;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Gestión de encargadas de planta (solo administradores, ver SecurityConfig). */
@RestController
@RequestMapping("/api/encargados")
@RequiredArgsConstructor
@Tag(name = "Encargadas de planta", description = "Usuarias de la app que registran la asistencia")
public class EncargadoController {

    private final EncargadoUseCase encargadoUseCase;

    @GetMapping
    public ResponseEntity<List<EncargadoDTO>> obtenerTodos(@RequestParam(required = false) Long plantaId) {
        return ResponseEntity.ok(encargadoUseCase.obtenerTodos(plantaId));
    }

    @PostMapping
    public ResponseEntity<EncargadoDTO> crear(@Valid @RequestBody EncargadoRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(encargadoUseCase.crear(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EncargadoDTO> actualizar(@PathVariable Long id, @Valid @RequestBody EncargadoRequestDTO dto) {
        return ResponseEntity.ok(encargadoUseCase.actualizar(id, dto));
    }

    @PatchMapping("/{id}/toggle-activo")
    public ResponseEntity<Void> toggleActivo(@PathVariable Long id) {
        encargadoUseCase.toggleActivo(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/password")
    public ResponseEntity<Void> asignarPassword(@PathVariable Long id, @Valid @RequestBody AsignarPasswordRequestDTO dto) {
        encargadoUseCase.asignarPassword(id, dto.password());
        return ResponseEntity.noContent().build();
    }
}
