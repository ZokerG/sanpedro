package com.festival.infrastructure.web.controller;

import com.festival.application.dto.contrato.ValorCotizacionDTO;
import com.festival.application.dto.contrato.*;
import com.festival.application.usecase.contrato.ContratoUseCase;
import com.festival.entity.EtapaContrato;
import com.festival.entity.TipoDocumentoContrato;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Seguimiento de contratos/servicios (solo administradores, ver SecurityConfig). */
@RestController
@RequestMapping("/api/contratos")
@RequiredArgsConstructor
@Tag(name = "Contratos", description = "Trazabilidad de solicitudes, cotizaciones, ejecución, finalización y facturas")
public class ContratoController {

    private final ContratoUseCase contratoUseCase;
    private final com.festival.application.service.contrato.LecturaDocumentoService lecturaDocumento;

    @GetMapping
    @Operation(summary = "Tablero: conteo por etapa, alertas y lista filtrable")
    public ResponseEntity<ContratosTableroDTO> tablero(
            @RequestParam(required = false) EtapaContrato etapa,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(contratoUseCase.obtenerTablero(etapa, clienteId, q));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalle con documentos (enlaces temporales) y bitácora")
    public ResponseEntity<ContratoDetalleDTO> detalle(@PathVariable Long id) {
        return ResponseEntity.ok(contratoUseCase.obtenerDetalle(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar una solicitud nueva del cliente")
    public ResponseEntity<ContratoDetalleDTO> crear(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestPart("contrato") ContratoRequestDTO contrato,
            @RequestPart("archivo") MultipartFile archivo,
            @RequestParam(required = false) String numero) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contratoUseCase.crear(contrato, archivo, numero, usuario));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar datos del contrato")
    public ResponseEntity<ContratoDetalleDTO> actualizar(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id, @Valid @RequestBody ContratoRequestDTO dto) {
        return ResponseEntity.ok(contratoUseCase.actualizar(id, dto, usuario));
    }

    @PostMapping(value = "/{id}/avanzar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Pasar a la siguiente etapa con el documento que la respalda. "
            + "Al pasar a cotización, ejecución o facturado se exige el valor (subtotal, ivaPorcentaje; en facturado también facturaVence opcional). "
            + "Al pasar a ejecución, 'numero' es la orden de compra y se aceptan sus datos (fechaOrden, fechaEntrega, ...)")
    public ResponseEntity<ContratoDetalleDTO> avanzar(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @RequestPart("archivo") MultipartFile archivo,
            @RequestParam(required = false) String numero,
            @RequestParam(required = false) String nota,
            @ModelAttribute DatosOrdenCompraDTO orden,
            @ModelAttribute ValorCotizacionDTO valor,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate facturaVence) {
        return ResponseEntity.ok(contratoUseCase.avanzar(id, archivo, numero, nota, orden, valor, facturaVence, usuario));
    }

    @PostMapping(value = "/leer-documento", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Lee una cotización u orden de compra en PDF y devuelve sus datos para prellenar el formulario. "
            + "No guarda nada; leido=false si no se pudo leer.")
    public ResponseEntity<LecturaDocumentoDTO> leerDocumento(
            @RequestParam TipoDocumentoContrato tipo, @RequestPart("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(lecturaDocumento.leer(tipo, archivo));
    }

    @PostMapping(value = "/{id}/documentos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Agregar documento sin cambiar de etapa (nueva versión, otra factura, anexo)")
    public ResponseEntity<ContratoDetalleDTO> subirDocumento(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @RequestParam TipoDocumentoContrato tipo,
            @RequestPart("archivo") MultipartFile archivo,
            @RequestParam(required = false) String numero,
            @RequestParam(required = false) String nota,
            @ModelAttribute ValorCotizacionDTO valor) {
        return ResponseEntity.ok(contratoUseCase.subirDocumento(id, tipo, archivo, numero, nota, valor, usuario));
    }

    @PostMapping("/{id}/comentarios")
    public ResponseEntity<ContratoDetalleDTO> comentar(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id, @Valid @RequestBody MotivoRequestDTO dto) {
        return ResponseEntity.ok(contratoUseCase.comentar(id, dto.texto(), usuario));
    }

    @PostMapping("/{id}/cancelar")
    @Operation(summary = "Cancelar o marcar como rechazado (motivo obligatorio)")
    public ResponseEntity<ContratoDetalleDTO> cancelar(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id, @Valid @RequestBody MotivoRequestDTO dto) {
        return ResponseEntity.ok(contratoUseCase.cancelar(id, dto.texto(), usuario));
    }
}
