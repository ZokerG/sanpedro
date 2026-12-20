package com.festival.infrastructure.web.controller;

import com.festival.application.dto.contrato.ContratoRequestDTO;
import com.festival.application.dto.correo.*;
import com.festival.application.service.correo.ConexionCorreoService;
import com.festival.application.service.correo.CorreoService;
import com.festival.application.service.correo.ResultadoRevision;
import com.festival.entity.EstadoAlertaCorreo;
import jakarta.validation.Valid;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

/** Conexión con el correo de la empresa y alertas de solicitudes de clientes. */
@RestController
@RequestMapping("/api/correo")
@RequiredArgsConstructor
@Tag(name = "Correo", description = "Lectura del buzón de la empresa para detectar solicitudes de clientes")
public class CorreoController {

    private final ConexionCorreoService conexionService;
    private final CorreoService correoService;

    @GetMapping("/conexion")
    @Operation(summary = "Estado de la conexión con Gmail")
    public ResponseEntity<ConexionCorreoDTO> conexion() {
        return ResponseEntity.ok(conexionService.estado());
    }

    @GetMapping("/conexion/autorizar")
    @Operation(summary = "URL de Google para conectar el buzón (solo super administrador)")
    public ResponseEntity<AutorizarDTO> autorizar(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(conexionService.autorizar(usuario));
    }

    @GetMapping("/oauth/callback")
    @Operation(summary = "Retorno de Google tras conceder el permiso (redirige al panel)")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state) {
        boolean ok = conexionService.completar(code, state);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(conexionService.urlPanel(ok)).toString()).build();
    }

    @DeleteMapping("/conexion")
    @Operation(summary = "Desconectar el buzón y revocar el permiso (solo super administrador)")
    public ResponseEntity<Void> desconectar() {
        conexionService.desconectar();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/revisar")
    @Operation(summary = "Revisar el buzón ahora (solo super administrador)")
    public ResponseEntity<ResultadoRevision> revisar() {
        return ResponseEntity.ok(correoService.revisar());
    }

    // ─── Alertas ────────────────────────────────────────────────────────────

    @GetMapping("/alertas")
    @Operation(summary = "Bandeja de correos de clientes (filtrable por estado)")
    public ResponseEntity<List<AlertaCorreoDTO>> alertas(@RequestParam(required = false) EstadoAlertaCorreo estado) {
        return ResponseEntity.ok(correoService.alertas(estado));
    }

    @GetMapping("/alertas/resumen")
    @Operation(summary = "Número de alertas nuevas (para la campana)")
    public ResponseEntity<ResumenAlertasDTO> resumen() {
        return ResponseEntity.ok(new ResumenAlertasDTO(correoService.nuevas()));
    }

    @PostMapping("/alertas/{id}/convertir")
    @Operation(summary = "Crear la solicitud en Contratos a partir del correo (con el .eml y sus adjuntos)")
    public ResponseEntity<AlertaCorreoDTO> convertir(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                     @Valid @RequestBody ContratoRequestDTO dto) {
        return ResponseEntity.ok(correoService.convertir(id, dto, usuario));
    }

    @PostMapping("/alertas/{id}/prellenar")
    @Operation(summary = "Prellenar con IA los datos de la solicitud si la alerta aún no los tiene")
    public ResponseEntity<AlertaCorreoDTO> prellenar(@PathVariable Long id) {
        return ResponseEntity.ok(correoService.prellenar(id));
    }

    @PostMapping("/alertas/{id}/descartar")
    @Operation(summary = "Descartar una alerta")
    public ResponseEntity<AlertaCorreoDTO> descartar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                     @Valid @RequestBody(required = false) MotivoDTO dto) {
        return ResponseEntity.ok(correoService.descartar(id, dto != null ? dto.motivo() : null, usuario));
    }

    @PostMapping("/alertas/{id}/atendida")
    @Operation(summary = "Marcar una alerta como atendida (p. ej. un seguimiento ya revisado)")
    public ResponseEntity<AlertaCorreoDTO> atendida(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(correoService.marcarAtendida(id, usuario));
    }
}
