package com.festival.infrastructure.web.controller;

import com.festival.application.dto.contrato.ClienteDTO;
import com.festival.application.dto.contrato.ClienteRequestDTO;
import com.festival.application.usecase.contrato.ContratoUseCase;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Empresas cliente (solo administradores, ver SecurityConfig). */
@RestController
@RequestMapping("/api/clientes")
@RequiredArgsConstructor
@Tag(name = "Clientes", description = "Empresas que solicitan servicios")
public class ClienteController {

    private final ContratoUseCase contratoUseCase;

    @GetMapping
    public ResponseEntity<List<ClienteDTO>> obtenerTodos() {
        return ResponseEntity.ok(contratoUseCase.obtenerClientes());
    }

    @PostMapping
    public ResponseEntity<ClienteDTO> crear(@Valid @RequestBody ClienteRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contratoUseCase.crearCliente(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ClienteDTO> actualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequestDTO dto) {
        return ResponseEntity.ok(contratoUseCase.actualizarCliente(id, dto));
    }

    @PatchMapping("/{id}/toggle-activo")
    public ResponseEntity<Void> toggleActivo(@PathVariable Long id) {
        contratoUseCase.toggleActivoCliente(id);
        return ResponseEntity.noContent().build();
    }
}
