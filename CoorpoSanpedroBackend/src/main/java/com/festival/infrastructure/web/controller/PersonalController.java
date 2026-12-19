package com.festival.infrastructure.web.controller;

import com.festival.application.dto.personal.MoverPlantaRequestDTO;
import com.festival.application.service.personal.MovimientoPlantaService;

import com.festival.entity.Usuario;
import com.festival.infrastructure.security.AccesoService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.festival.application.dto.auth.AsignarPasswordRequestDTO;
import com.festival.application.dto.personal.PerfilResponseDTO;
import com.festival.application.dto.personal.PersonalRequestDTO;
import com.festival.application.dto.personal.PersonalResponseDTO;
import com.festival.application.usecase.personal.PersonalUseCase;
import com.festival.entity.TipoPersonal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/personal")
@RequiredArgsConstructor
public class PersonalController {

    private final PersonalUseCase personalUseCase;
    private final AccesoService accesoService;
    private final MovimientoPlantaService movimientoPlantaService;

    @PutMapping("/planta")
    public ResponseEntity<java.util.Map<String, Integer>> moverDePlanta(
            @AuthenticationPrincipal Usuario usuario, @Valid @RequestBody MoverPlantaRequestDTO dto) {
        return ResponseEntity.ok(java.util.Map.of("movidos", movimientoPlantaService.moverDePlanta(dto, usuario)));
    }

    @GetMapping
    public ResponseEntity<List<PersonalResponseDTO>> obtenerTodos(
            @RequestParam(required = false) TipoPersonal tipo) {
        if (tipo != null) {
            return ResponseEntity.ok(personalUseCase.obtenerPorTipo(tipo));
        }
        return ResponseEntity.ok(personalUseCase.obtenerTodos());
    }

    @GetMapping("/opciones")
    @io.swagger.v3.oas.annotations.Operation(summary = "Personal activo para listas de selección (solo id, nombre y cargo). "
            + "Disponible para cualquier usuario del panel")
    public ResponseEntity<List<com.festival.application.dto.personal.OpcionPersonalDTO>> opciones(
            @RequestParam(required = false) TipoPersonal tipo) {
        List<PersonalResponseDTO> lista = tipo != null ? personalUseCase.obtenerPorTipo(tipo) : personalUseCase.obtenerTodos();
        // (PersonalResponseDTO.activo indica documentos completos, no si la persona sigue en la empresa: no se filtra)
        return ResponseEntity.ok(lista.stream()
                .map(p -> new com.festival.application.dto.personal.OpcionPersonalDTO(p.getId(),
                        String.join(" ", java.util.stream.Stream.of(p.getPrimerNombre(), p.getSegundoNombre(),
                                p.getPrimerApellido(), p.getSegundoApellido()).filter(x -> x != null && !x.isBlank()).toList()),
                        p.getCargoNombre()))
                .toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PersonalResponseDTO> obtenerPorId(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        accesoService.verificarPersonal(usuario, id);
        return ResponseEntity.ok(personalUseCase.obtenerPersonal(id));
    }

    @GetMapping("/{id}/perfil")
    public ResponseEntity<PerfilResponseDTO> obtenerPerfil(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        accesoService.verificarPersonal(usuario, id);
        return ResponseEntity.ok(personalUseCase.obtenerPerfil(id));
    }

    @PostMapping
    public ResponseEntity<PersonalResponseDTO> crear(@Valid @RequestBody PersonalRequestDTO requestDTO) {
        return ResponseEntity.status(HttpStatus.CREATED).body(personalUseCase.crearPersonal(requestDTO));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PersonalResponseDTO> actualizar(
            @PathVariable Long id, @Valid @RequestBody PersonalRequestDTO requestDTO) {
        return ResponseEntity.ok(personalUseCase.actualizarPersonal(id, requestDTO));
    }

    @PatchMapping("/{id}/desactivar")
    public ResponseEntity<Void> desactivar(@PathVariable Long id) {
        personalUseCase.desactivarPersonal(id);
        return ResponseEntity.noContent().build();
    }

    /** Solo SUPER_ADMIN (ver SecurityConfig). */
    @PutMapping("/{id}/password")
    public ResponseEntity<Void> asignarPassword(
            @PathVariable Long id, @Valid @RequestBody AsignarPasswordRequestDTO requestDTO) {
        personalUseCase.asignarPassword(id, requestDTO.password());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        personalUseCase.eliminarPersonal(id);
        return ResponseEntity.noContent().build();
    }
}
