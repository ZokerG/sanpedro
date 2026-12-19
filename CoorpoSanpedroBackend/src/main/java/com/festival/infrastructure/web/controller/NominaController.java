package com.festival.infrastructure.web.controller;

import com.festival.application.dto.nomina.*;
import com.festival.application.service.nomina.DesprendibleService;
import com.festival.application.service.nomina.NominaService;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Nómina (módulo NOMINA en SecurityConfig). */
@RestController
@RequestMapping("/api/nomina")
@RequiredArgsConstructor
@Tag(name = "Nómina", description = "Nómina calculada desde la asistencia, salarios y configuración de ley")
public class NominaController {

    private final NominaService nomina;
    private final DesprendibleService desprendibles;

    @GetMapping("/config")
    public ResponseEntity<ConfigNominaDTO> config() {
        return ResponseEntity.ok(nomina.config());
    }

    @PutMapping("/config")
    @Operation(summary = "Valores de ley de la nómina (solo super administrador)")
    public ResponseEntity<ConfigNominaDTO> actualizarConfig(@AuthenticationPrincipal Usuario usuario, @RequestBody ConfigNominaDTO dto) {
        return ResponseEntity.ok(nomina.actualizarConfig(dto, usuario));
    }

    @GetMapping("/trabajadores")
    @Operation(summary = "Forma de pago y salario o tarifa de cada trabajador")
    public ResponseEntity<List<PagoTrabajadorDTO>> trabajadores() {
        return ResponseEntity.ok(nomina.trabajadores());
    }

    @PutMapping("/trabajadores/{personalId}")
    public ResponseEntity<PagoTrabajadorDTO> actualizarPago(@AuthenticationPrincipal Usuario usuario, @PathVariable Long personalId,
                                                            @RequestBody PagoTrabajadorRequestDTO dto) {
        return ResponseEntity.ok(nomina.actualizarPago(personalId, dto, usuario));
    }

    @GetMapping
    public ResponseEntity<List<NominaResumenDTO>> listar() {
        return ResponseEntity.ok(nomina.listar());
    }

    @PostMapping
    @Operation(summary = "Crea y calcula la nómina del periodo desde la asistencia")
    public ResponseEntity<NominaDetalleDTO> crear(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody NuevaNominaDTO dto) {
        return ResponseEntity.ok(nomina.crear(dto, usuario));
    }

    @GetMapping("/{id}")
    public ResponseEntity<NominaDetalleDTO> detalle(@PathVariable Long id) {
        return ResponseEntity.ok(nomina.detalle(id));
    }

    @PostMapping("/{id}/recalcular")
    public ResponseEntity<NominaDetalleDTO> recalcular(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(nomina.recalcular(id, usuario));
    }

    @PostMapping("/liquidaciones/{id}/novedades")
    public ResponseEntity<NominaDetalleDTO> agregarNovedad(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                           @Valid @RequestBody NovedadRequestDTO dto) {
        return ResponseEntity.ok(nomina.agregarNovedad(id, dto, usuario));
    }

    @PutMapping("/liquidaciones/{id}/faltas")
    @Operation(summary = "Indica qué faltas están justificadas (se pagan); las demás se descuentan del salario")
    public ResponseEntity<NominaDetalleDTO> justificarFaltas(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                             @RequestBody FaltasJustificadasDTO dto) {
        return ResponseEntity.ok(nomina.justificarFaltas(id, dto.justificadas(), usuario));
    }

    @DeleteMapping("/novedades/{id}")
    public ResponseEntity<NominaDetalleDTO> eliminarNovedad(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(nomina.eliminarNovedad(id, usuario));
    }

    @PostMapping("/{id}/aprobar")
    @Operation(summary = "Aprueba la nómina (solo super administrador)")
    public ResponseEntity<NominaDetalleDTO> aprobar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(nomina.aprobar(id, usuario));
    }

    @PostMapping("/{id}/devolver")
    @Operation(summary = "Devuelve una nómina aprobada a borrador (solo super administrador)")
    public ResponseEntity<NominaDetalleDTO> devolver(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(nomina.devolver(id, usuario));
    }

    @PostMapping("/{id}/pagar")
    @Operation(summary = "Marca la nómina como pagada; su neto entra al balance como gasto")
    public ResponseEntity<NominaDetalleDTO> pagar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                  @Valid @RequestBody PagarNominaDTO dto) {
        return ResponseEntity.ok(nomina.pagar(id, dto.fechaPago(), usuario));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        nomina.eliminar(id, usuario);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/liquidaciones/{id}/desprendible")
    @Operation(summary = "Desprendible de pago en PDF")
    public ResponseEntity<byte[]> desprendible(@PathVariable Long id) {
        DesprendibleService.Archivo a = desprendibles.pdf(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(a.nombre()).build().toString())
                .body(a.pdf());
    }

    @PostMapping("/liquidaciones/{id}/enviar")
    @Operation(summary = "Envía el desprendible al correo del trabajador")
    public ResponseEntity<Void> enviar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        desprendibles.enviar(id, usuario);
        return ResponseEntity.noContent().build();
    }
}
