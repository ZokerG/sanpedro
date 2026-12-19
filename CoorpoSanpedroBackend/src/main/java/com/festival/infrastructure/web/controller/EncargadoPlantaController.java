package com.festival.infrastructure.web.controller;

import com.festival.application.dto.asistencia.AsistenciaDTO;
import com.festival.application.dto.asistencia.AusenciaDTO;
import com.festival.application.dto.asistencia.AusenciaRequestDTO;
import com.festival.application.usecase.asistencia.AusenciaUseCase;
import com.festival.application.dto.asistencia.PlantaEncargadaDTO;
import com.festival.application.dto.asistencia.PlantaEncargadaResumenDTO;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.application.dto.biometria.AutorizacionTextoDTO;
import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.dto.biometria.NoAutorizaRequestDTO;
import com.festival.application.usecase.asistencia.AsistenciaUseCase;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import jakarta.validation.Valid;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

/** App de la encargada de planta: registra entrada y salida de su gente con foto. */
@RestController
@RequestMapping("/api/encargado")
@Slf4j
@RequiredArgsConstructor
@Tag(name = "Encargada de planta", description = "Registro de asistencia con foto desde la app")
public class EncargadoPlantaController {

    private final AsistenciaUseCase asistenciaUseCase;
    private final BiometriaUseCase biometriaUseCase;
    private final AusenciaUseCase ausenciaUseCase;

    @PostMapping("/trabajadores/{personalId}/ausencia")
    @Operation(summary = "Registrar que el trabajador no vino hoy, con el motivo")
    public ResponseEntity<AusenciaDTO> registrarAusencia(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long personalId,
            @Valid @RequestBody AusenciaRequestDTO dto) {
        try {
            return ResponseEntity.ok(ausenciaUseCase.registrar(usuario, personalId, dto));
        } catch (DataIntegrityViolationException e) {
            // Otra encargada lo registró al mismo tiempo (restricción única personal + fecha)
            throw new IllegalStateException("Este trabajador ya está registrado como ausente hoy.");
        }
    }

    @DeleteMapping("/trabajadores/{personalId}/ausencia")
    @Operation(summary = "Quitar la ausencia de hoy (se equivocó o el trabajador llegó)")
    public ResponseEntity<Void> quitarAusencia(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long personalId,
            @RequestParam(required = false) Long plantaId) {
        ausenciaUseCase.quitarHoy(usuario, plantaId, personalId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/plantas")
    @Operation(summary = "Plantas a cargo de la encargada, con ubicación y conteos de hoy")
    public ResponseEntity<List<PlantaEncargadaResumenDTO>> plantas(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(asistenciaUseCase.misPlantas(usuario));
    }

    @GetMapping("/plantas/{plantaId}")
    @Operation(summary = "Una de sus plantas y la lista de trabajadores con su estado de hoy")
    public ResponseEntity<PlantaEncargadaDTO> planta(@AuthenticationPrincipal Usuario usuario, @PathVariable Long plantaId) {
        return ResponseEntity.ok(asistenciaUseCase.obtenerPlantaEncargada(usuario, plantaId));
    }

    // ─── Registro facial ────────────────────────────────────────────────────

    @GetMapping("/trabajadores/{personalId}/autorizacion")
    @Operation(summary = "Texto de autorización de datos biométricos para mostrarle al trabajador")
    public ResponseEntity<AutorizacionTextoDTO> autorizacion(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long personalId,
            @RequestParam(required = false) Long plantaId) {
        return ResponseEntity.ok(biometriaUseCase.textoAutorizacion(usuario, plantaId, personalId));
    }

    @PostMapping(value = "/trabajadores/{personalId}/registro-facial", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar la autorización firmada y 2-3 fotos de referencia del rostro")
    public ResponseEntity<EstadoBiometria> registroFacial(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long personalId,
            @RequestParam(required = false) Long plantaId,
            @RequestPart("firma") MultipartFile firma,
            @RequestPart("fotos") List<MultipartFile> fotos) {
        return ResponseEntity.ok(biometriaUseCase.registrar(usuario, plantaId, personalId, firma, fotos));
    }

    @PostMapping("/trabajadores/{personalId}/no-autoriza")
    @Operation(summary = "Registrar que el trabajador no autorizó el tratamiento de sus datos biométricos")
    public ResponseEntity<EstadoBiometria> noAutoriza(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long personalId,
            @RequestParam(required = false) Long plantaId,
            @Valid @RequestBody NoAutorizaRequestDTO dto) {
        return ResponseEntity.ok(biometriaUseCase.registrarNoAutoriza(usuario, plantaId, personalId, dto.observacion()));
    }

    // ─── Asistencia ─────────────────────────────────────────────────────────

    @PostMapping(value = "/asistencia/entrada", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar la entrada de un trabajador con su foto")
    public ResponseEntity<AsistenciaDTO> entrada(
            @AuthenticationPrincipal Usuario usuario,
            @RequestParam Long personalId,
            @RequestParam String clave,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime capturadoEn,
            @RequestParam(required = false) Long plantaId,
            @RequestParam(required = false) Double latitud,
            @RequestParam(required = false) Double longitud,
            @RequestParam(required = false) Double precisionMetros,
            @RequestParam(required = false) Boolean simulada,
            @RequestPart("foto") MultipartFile foto) {
        UbicacionCelular ubicacion = new UbicacionCelular(latitud, longitud, precisionMetros, simulada);
        try {
            return ResponseEntity.ok(asistenciaUseCase.marcarEntrada(usuario, plantaId, ubicacion, personalId, foto, clave, capturadoEn));
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.ok(envioSimultaneo(clave, e));
        }
    }

    @PostMapping(value = "/asistencia/salida", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar la salida de un trabajador con su foto")
    public ResponseEntity<AsistenciaDTO> salida(
            @AuthenticationPrincipal Usuario usuario,
            @RequestParam Long personalId,
            @RequestParam String clave,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime capturadoEn,
            @RequestParam(required = false) Long plantaId,
            @RequestParam(required = false) Double latitud,
            @RequestParam(required = false) Double longitud,
            @RequestParam(required = false) Double precisionMetros,
            @RequestParam(required = false) Boolean simulada,
            @RequestPart("foto") MultipartFile foto) {
        UbicacionCelular ubicacion = new UbicacionCelular(latitud, longitud, precisionMetros, simulada);
        try {
            return ResponseEntity.ok(asistenciaUseCase.marcarSalida(usuario, plantaId, ubicacion, personalId, foto, clave, capturadoEn));
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.ok(envioSimultaneo(clave, e));
        }
    }

    /**
     * Dos envíos de la misma marcación llegaron a la vez: el primero ya la guardó y este chocó con la
     * clave única. Se responde con el registro guardado en vez de un error 500.
     */
    private AsistenciaDTO envioSimultaneo(String clave, DataIntegrityViolationException e) {
        return asistenciaUseCase.buscarPorClave(clave)
                .map(dto -> {
                    log.info("Envío simultáneo de la misma marcación: se devuelve el registro ya guardado (asistencia={})", dto.id());
                    return dto;
                })
                .orElseThrow(() -> e);
    }
}
