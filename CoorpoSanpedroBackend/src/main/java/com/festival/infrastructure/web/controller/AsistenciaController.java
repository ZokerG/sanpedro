package com.festival.infrastructure.web.controller;

import com.festival.application.dto.asistencia.*;
import com.festival.application.usecase.asistencia.AsistenciaUseCase;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/asistencia")
@RequiredArgsConstructor
@Tag(name = "Asistencia", description = "Consulta, corrección y reportes de asistencia (administración)")
public class AsistenciaController {

    private final AsistenciaUseCase asistenciaUseCase;
    private final com.festival.application.usecase.asistencia.AusenciaUseCase ausenciaUseCase;

    @DeleteMapping("/ausencias/{id}")
    @Operation(summary = "Quitar una ausencia registrada (de cualquier fecha)")
    public ResponseEntity<Void> quitarAusencia(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        ausenciaUseCase.quitarComoAdmin(id, usuario);
        return ResponseEntity.noContent().build();
    }

    // ─── Administración (ver SecurityConfig) ────────────────────────────────

    @GetMapping("/dia")
    @Operation(summary = "Asistencia de un día: presentes, descanso, tarde y ausentes")
    public ResponseEntity<AsistenciaDiaDTO> obtenerDia(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long plantaId) {
        return ResponseEntity.ok(asistenciaUseCase.obtenerDia(fecha, plantaId));
    }

    @GetMapping("/reporte")
    @Operation(summary = "Totales por trabajador en un rango de fechas (horas, extras, retardos)")
    public ResponseEntity<List<ReporteAsistenciaDTO>> obtenerReporte(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long plantaId) {
        return ResponseEntity.ok(asistenciaUseCase.obtenerReporte(desde, hasta, plantaId));
    }

    @PutMapping("/{id}/correccion")
    @Operation(summary = "Corregir manualmente un turno (queda registrado quién y por qué)")
    public ResponseEntity<AsistenciaDTO> corregir(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @Valid @RequestBody CorreccionAsistenciaDTO dto) {
        return ResponseEntity.ok(asistenciaUseCase.corregir(id, dto, usuario));
    }
}
