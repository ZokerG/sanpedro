package com.festival.infrastructure.web.controller;

import com.festival.application.dto.finanzas.*;
import com.festival.application.service.finanzas.CatalogoFinanzasService;
import com.festival.application.service.finanzas.CompraService;
import com.festival.entity.EstadoCompra;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Compras de la empresa (solo panel web). Aprobar, rechazar y cambiar el tope: solo el super administrador. */
@RestController
@RequestMapping("/api/finanzas")
@RequiredArgsConstructor
@Tag(name = "Finanzas", description = "Compras, pagos, proveedores y categorías")
public class FinanzasController {

    private final com.festival.application.service.finanzas.CobroService cobroService;
    private final com.festival.application.service.finanzas.BalanceService balanceService;
    private final CompraService compraService;
    private final com.festival.application.service.finanzas.ResumenGastosService resumenGastos;
    private final CatalogoFinanzasService catalogo;

    // ─── Compras ────────────────────────────────────────────────────────────

    @GetMapping("/compras")
    public ResponseEntity<List<CompraDTO>> listar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long plantaId,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) Long proveedorId,
            @RequestParam(required = false) EstadoCompra estado,
            @RequestParam(required = false) String estadoPago,
            @RequestParam(required = false) String q) {
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        return ResponseEntity.ok(compraService.listar(desde, hasta, plantaId, categoriaId, proveedorId, estado, estadoPago, q));
    }

    @GetMapping("/compras/por-aprobar")
    public ResponseEntity<List<CompraDTO>> porAprobar() {
        return ResponseEntity.ok(compraService.porAprobar());
    }

    @GetMapping("/compras/por-pagar")
    public ResponseEntity<List<CompraDTO>> porPagar() {
        return ResponseEntity.ok(compraService.porPagar());
    }

    @GetMapping("/compras/{id}")
    public ResponseEntity<CompraDetalleDTO> detalle(@PathVariable Long id) {
        return ResponseEntity.ok(compraService.detalle(id));
    }

    @PostMapping(value = "/compras", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar una compra (parte 'datos' en JSON y 'soportes' opcionales)")
    public ResponseEntity<CompraDTO> registrar(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestPart("datos") CompraRequestDTO datos,
            @RequestPart(value = "soportes", required = false) List<MultipartFile> soportes) {
        return ResponseEntity.status(HttpStatus.CREATED).body(compraService.registrar(datos, soportes, usuario));
    }

    @PutMapping("/compras/{id}")
    public ResponseEntity<CompraDTO> editar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                            @Valid @RequestBody CompraRequestDTO datos) {
        return ResponseEntity.ok(compraService.editar(id, datos, usuario));
    }

    @PutMapping("/compras/{id}/reenviar")
    public ResponseEntity<CompraDTO> reenviar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                              @Valid @RequestBody CompraRequestDTO datos) {
        return ResponseEntity.ok(compraService.reenviar(id, datos, usuario));
    }

    @PostMapping(value = "/compras/{id}/soportes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CompraDTO> agregarSoportes(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                     @RequestPart("soportes") List<MultipartFile> soportes) {
        return ResponseEntity.ok(compraService.agregarSoportes(id, soportes, usuario));
    }

    @PostMapping("/compras/{id}/aprobar")
    public ResponseEntity<CompraDTO> aprobar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(compraService.aprobar(id, usuario));
    }

    @PostMapping("/compras/{id}/rechazar")
    public ResponseEntity<CompraDTO> rechazar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                              @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(compraService.rechazar(id, body.get("motivo"), usuario));
    }

    @PostMapping("/compras/{id}/anular")
    public ResponseEntity<CompraDTO> anular(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(compraService.anular(id, body.get("motivo"), usuario));
    }

    // ─── Pagos ──────────────────────────────────────────────────────────────

    @PostMapping(value = "/compras/{id}/pagos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar un pago o abono (parte 'datos' en JSON y 'comprobante' opcional)")
    public ResponseEntity<CompraDTO> registrarPago(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
            @Valid @RequestPart("datos") PagoRequestDTO datos,
            @RequestPart(value = "comprobante", required = false) MultipartFile comprobante) {
        return ResponseEntity.ok(compraService.registrarPago(id, datos, comprobante, usuario));
    }

    @DeleteMapping("/pagos/{pagoId}")
    public ResponseEntity<CompraDTO> eliminarPago(@AuthenticationPrincipal Usuario usuario, @PathVariable Long pagoId) {
        return ResponseEntity.ok(compraService.eliminarPago(pagoId, usuario));
    }

    // ─── Balance y cobros a clientes ────────────────────────────────────────

    @GetMapping("/balance")
    @Operation(summary = "Balance general: cobros (ingresos) vs pagos (gastos) del rango, caja hoy y lo pendiente")
    public ResponseEntity<com.festival.application.dto.finanzas.BalanceDTO> balance(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(balanceService.balance(desde, hasta));
    }

    @PutMapping("/saldo-inicial")
    @Operation(summary = "Fija el saldo de caja en una fecha (solo super administrador)")
    public ResponseEntity<com.festival.application.dto.finanzas.BalanceDTO> saldoInicial(
            @AuthenticationPrincipal Usuario usuario, @Valid @RequestBody com.festival.application.dto.finanzas.SaldoInicialDTO dto) {
        return ResponseEntity.ok(balanceService.fijarSaldoInicial(dto, usuario));
    }

    @GetMapping("/por-cobrar")
    public ResponseEntity<List<com.festival.application.dto.finanzas.PorCobrarDTO>> porCobrar() {
        return ResponseEntity.ok(cobroService.porCobrar());
    }

    @GetMapping("/contratos/{id}/cobros")
    public ResponseEntity<List<com.festival.application.dto.finanzas.CobroDTO>> cobros(@PathVariable Long id) {
        return ResponseEntity.ok(cobroService.deContrato(id));
    }

    @PostMapping(value = "/contratos/{id}/cobros", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Registrar un cobro o abono de la factura (parte 'datos' en JSON y 'comprobante' opcional)")
    public ResponseEntity<com.festival.application.dto.finanzas.CobroDTO> registrarCobro(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
            @Valid @RequestPart("datos") com.festival.application.dto.finanzas.CobroRequestDTO datos,
            @RequestPart(value = "comprobante", required = false) MultipartFile comprobante) {
        return ResponseEntity.ok(cobroService.registrar(id, datos, comprobante, usuario));
    }

    @DeleteMapping("/cobros/{cobroId}")
    @Operation(summary = "Anula un cobro (deja de contar en ingresos y caja)")
    public ResponseEntity<com.festival.application.dto.finanzas.CobroDTO> anularCobro(
            @AuthenticationPrincipal Usuario usuario, @PathVariable Long cobroId) {
        return ResponseEntity.ok(cobroService.anular(cobroId, usuario));
    }

    // ─── Resumen ────────────────────────────────────────────────────────────

    @GetMapping("/resumen")
    public ResponseEntity<ResumenFinanzasDTO> resumen(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long plantaId) {
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        return ResponseEntity.ok(resumenGastos.resumen(desde, hasta, plantaId));
    }

    // ─── Catálogos y configuración ──────────────────────────────────────────

    @GetMapping("/proveedores")
    public ResponseEntity<List<ProveedorDTO>> proveedores() {
        return ResponseEntity.ok(catalogo.proveedores());
    }

    @PostMapping("/proveedores")
    public ResponseEntity<ProveedorDTO> crearProveedor(@Valid @RequestBody ProveedorDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogo.crearProveedor(dto));
    }

    @PutMapping("/proveedores/{id}")
    public ResponseEntity<ProveedorDTO> actualizarProveedor(@PathVariable Long id, @Valid @RequestBody ProveedorDTO dto) {
        return ResponseEntity.ok(catalogo.actualizarProveedor(id, dto));
    }

    @GetMapping("/categorias")
    public ResponseEntity<List<CategoriaGastoDTO>> categorias() {
        return ResponseEntity.ok(catalogo.categorias());
    }

    @PostMapping("/categorias")
    public ResponseEntity<CategoriaGastoDTO> crearCategoria(@Valid @RequestBody CategoriaGastoDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogo.crearCategoria(dto));
    }

    @PutMapping("/categorias/{id}")
    public ResponseEntity<CategoriaGastoDTO> actualizarCategoria(@PathVariable Long id, @Valid @RequestBody CategoriaGastoDTO dto) {
        return ResponseEntity.ok(catalogo.actualizarCategoria(id, dto));
    }

    @GetMapping("/config")
    public ResponseEntity<ConfigFinanzasDTO> config() {
        return ResponseEntity.ok(catalogo.config());
    }

    @PutMapping("/config")
    public ResponseEntity<ConfigFinanzasDTO> actualizarConfig(@AuthenticationPrincipal Usuario usuario,
                                                              @Valid @RequestBody ConfigFinanzasDTO dto) {
        return ResponseEntity.ok(catalogo.actualizarConfig(dto, usuario));
    }
}
