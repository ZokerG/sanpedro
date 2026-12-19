package com.festival.infrastructure.web.controller;

import com.festival.application.dto.programacion.AsignarRequestDTO;
import com.festival.application.dto.programacion.SemanaDTO;
import com.festival.application.dto.programacion.ServicioDTO;
import com.festival.application.service.programacion.ItinerarioService;
import com.festival.application.service.programacion.ServiciosService;
import com.festival.application.service.programacion.ProgramacionService;
import com.festival.application.service.programacion.SemanaProgramacionService;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Programación de asignaciones por planta. Requiere el módulo Programación (SecurityConfig). */
@RestController
@RequestMapping("/api/programacion")
@Tag(name = "Programación", description = "Itinerarios: a qué planta y turno va cada trabajador cada día")
public class ProgramacionController {

    private final ProgramacionService programacion;
    private final SemanaProgramacionService semanas;
    private final ItinerarioService itinerarios;
    private final ServiciosService servicios;

    public ProgramacionController(ProgramacionService programacion, SemanaProgramacionService semanas,
                                  ItinerarioService itinerarios, ServiciosService servicios) {
        this.programacion = programacion;
        this.semanas = semanas;
        this.itinerarios = itinerarios;
        this.servicios = servicios;
    }

    @GetMapping("/servicios")
    @Operation(summary = "Registro de servicios: asignado frente a cumplido (máximo 92 días)")
    public ResponseEntity<List<ServicioDTO>> servicios(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                                       @RequestParam(required = false) Long plantaId) {
        return ResponseEntity.ok(servicios.servicios(desde, hasta, plantaId));
    }

    @GetMapping("/semana")
    @Operation(summary = "Semana por trabajadores (filtros sobre la planta fija)")
    public ResponseEntity<SemanaDTO> semana(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lunes,
                                            @RequestParam(required = false) Long plantaId,
                                            @RequestParam(required = false) Long areaId,
                                            @RequestParam(required = false) Long cargoId,
                                            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(semanas.semana(lunes, plantaId, areaId, cargoId, q));
    }

    @GetMapping("/planta/{plantaId}")
    @Operation(summary = "Quién está cada día de la semana en una planta")
    public ResponseEntity<List<SemanaDTO.PlantaDia>> planta(@PathVariable Long plantaId,
                                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lunes) {
        return ResponseEntity.ok(semanas.vistaPlanta(plantaId, lunes));
    }

    @GetMapping("/trabajador/{personalId}")
    @Operation(summary = "Próximas asignaciones de un trabajador (14 días)")
    public ResponseEntity<List<SemanaDTO.Celda>> trabajador(@PathVariable Long personalId) {
        return ResponseEntity.ok(semanas.proximas(personalId));
    }

    @PostMapping("/asignaciones")
    @Operation(summary = "Asignar planta y turno en una o varias fechas")
    public ResponseEntity<SemanaDTO.Fila> asignar(@AuthenticationPrincipal Usuario usuario,
                                                  @Valid @RequestBody AsignarRequestDTO dto) {
        programacion.asignar(dto, usuario.getEmail());
        return ResponseEntity.ok(filaDe(dto.personalId(), dto.fechas().stream().min(LocalDate::compareTo).orElseThrow()));
    }

    @DeleteMapping("/asignaciones")
    @Operation(summary = "Quitar asignaciones (vuelve a su planta fija)")
    public ResponseEntity<Void> quitar(@AuthenticationPrincipal Usuario usuario, @RequestParam Long personalId,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) List<LocalDate> fechas) {
        programacion.quitar(personalId, fechas, usuario.getEmail());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/semana/copiar-anterior")
    @Operation(summary = "Copiar la semana anterior en las celdas vacías")
    public ResponseEntity<Map<String, Integer>> copiar(@AuthenticationPrincipal Usuario usuario,
                                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lunes) {
        if (lunes.getDayOfWeek() != DayOfWeek.MONDAY) throw new IllegalArgumentException("La semana debe empezar en lunes.");
        return ResponseEntity.ok(Map.of("creadas", programacion.copiarSemanaAnterior(lunes, usuario.getEmail())));
    }

    @PostMapping("/semana/enviar")
    @Operation(summary = "Enviar por correo el itinerario a quienes tienen cambios sin avisar")
    public ResponseEntity<ItinerarioService.ResultadoEnvio> enviar(@AuthenticationPrincipal Usuario usuario,
                                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lunes) {
        if (lunes.getDayOfWeek() != DayOfWeek.MONDAY) throw new IllegalArgumentException("La semana debe empezar en lunes.");
        return ResponseEntity.ok(itinerarios.enviarSemana(lunes, usuario.getEmail()));
    }

    @GetMapping("/turnos-sugerido")
    @Operation(summary = "Turno sugerido al llevar a un trabajador a una planta")
    public ResponseEntity<Map<String, Long>> turnoSugerido(@RequestParam Long personalId, @RequestParam Long plantaId) {
        Map<String, Long> r = new HashMap<>();
        r.put("turnoId", programacion.turnoSugeridoId(personalId, plantaId));
        return ResponseEntity.ok(r);
    }

    private SemanaDTO.Fila filaDe(Long personalId, LocalDate fecha) {
        LocalDate lunes = fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return semanas.semana(lunes, null, null, null, null).filas().stream()
                .filter(f -> f.personalId().equals(personalId)).findFirst().orElse(null);
    }
}
