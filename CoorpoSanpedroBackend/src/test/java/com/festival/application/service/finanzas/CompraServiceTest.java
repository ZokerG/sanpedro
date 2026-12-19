package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.*;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.Roles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CompraServiceTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 14);

    private CompraRepository compras;
    private PagoCompraRepository pagos;
    private EventoCompraRepository eventos;
    private CompraService servicio;
    private Usuario admin, superAdmin;
    private Proveedor proveedor;
    private CategoriaGasto categoria;

    private static Usuario usuario(long id, String rol) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail("u" + id + "@example.com");
        Rol r = new Rol();
        r.setNombre(rol);
        u.setRol(r);
        return u;
    }

    @BeforeEach
    void setUp() {
        compras = mock(CompraRepository.class);
        pagos = mock(PagoCompraRepository.class);
        eventos = mock(EventoCompraRepository.class);
        ProveedorRepository proveedores = mock(ProveedorRepository.class);
        CategoriaGastoRepository categorias = mock(CategoriaGastoRepository.class);
        ConfigFinanzasRepository config = mock(ConfigFinanzasRepository.class);
        Clock clock = Clock.fixed(HOY.atTime(10, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        servicio = new CompraService(compras, pagos, eventos, mock(CompraSoporteRepository.class), proveedores,
                categorias, mock(PlantaRepository.class), config, mock(S3StorageService.class), clock);

        admin = usuario(1, Roles.ADMIN_ADMINISTRATIVO);
        superAdmin = usuario(2, Roles.SUPER_ADMIN);
        proveedor = new Proveedor();
        proveedor.setId(5L);
        proveedor.setNombre("Ferretería");
        categoria = new CategoriaGasto("Insumos");
        categoria.setId(6L);
        ConfigFinanzas c = new ConfigFinanzas();
        c.setTopeAprobacion(new BigDecimal("1000000"));
        when(config.findById(ConfigFinanzas.ID)).thenReturn(Optional.of(c));
        when(proveedores.findById(5L)).thenReturn(Optional.of(proveedor));
        when(categorias.findById(6L)).thenReturn(Optional.of(categoria));
        when(compras.save(any())).thenAnswer(i -> {
            Compra x = i.getArgument(0);
            if (x.getId() == null) x.setId(99L);
            return x;
        });
        when(pagos.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    /** Valor sin IVA y tarifa 0 %. */
    private static CompraRequestDTO dto(String valor) {
        return dto(valor, false, "0", null);
    }

    private static CompraRequestDTO dto(String valor, boolean ivaIncluido, String ivaPct, String retencionPct) {
        return new CompraRequestDTO(HOY, 5L, null, 6L, "Tornillería", null,
                new BigDecimal(valor), ivaIncluido, new BigDecimal(ivaPct), null,
                retencionPct != null ? new BigDecimal(retencionPct) : null, null, FormaPago.TRANSFERENCIA);
    }

    private Compra existente(EstadoCompra estado, String total) {
        Compra c = new Compra();
        c.setId(10L);
        c.setEstado(estado);
        c.setProveedor(proveedor);
        c.setCategoria(categoria);
        c.setDescripcion("x");
        c.setFechaCompra(HOY);
        c.setFormaPago(FormaPago.TRANSFERENCIA);
        c.setSubtotal(new BigDecimal(total));
        c.setIva(BigDecimal.ZERO);
        c.setTotal(new BigDecimal(total));
        c.setRegistradaPor(admin);
        when(compras.findById(10L)).thenReturn(Optional.of(c));
        return c;
    }

    // ─── Aprobación ─────────────────────────────────────────────────────────

    @Test
    void bajoTope_quedaAprobada() {
        assertThat(servicio.registrar(dto("990000"), List.of(), admin).estado()).isEqualTo(EstadoCompra.APROBADA);
    }

    @Test
    void enTope_quedaPorAprobar() {
        assertThat(servicio.registrar(dto("1000000"), List.of(), admin).estado()).isEqualTo(EstadoCompra.POR_APROBAR);
    }

    @Test
    void superAdminRegistraGrande_quedaAprobada() {
        CompraDTO c = servicio.registrar(dto("5000000"), List.of(), superAdmin);
        assertThat(c.estado()).isEqualTo(EstadoCompra.APROBADA);
        assertThat(c.aprobadaPor()).isEqualTo("u2@example.com");
    }

    @Test
    void ivaDesdePorcentaje_loCalculaElServidor() {
        CompraDTO c = servicio.registrar(dto("800000", false, "19", null), List.of(), admin);
        assertThat(c.subtotal()).isEqualByComparingTo("800000");
        assertThat(c.iva()).isEqualByComparingTo("152000");
        assertThat(c.total()).isEqualByComparingTo("952000");
        assertThat(c.ivaPorcentaje()).isEqualByComparingTo("19");
        assertThat(c.estado()).isEqualTo(EstadoCompra.APROBADA);
    }

    @Test
    void ivaIncluido_elTopeSeMideConElTotalDeLaFactura() {
        CompraDTO c = servicio.registrar(dto("1000000", true, "19", null), List.of(), admin);
        assertThat(c.total()).isEqualByComparingTo("1000000");
        assertThat(c.subtotal()).isEqualByComparingTo("840336");
        assertThat(c.estado()).isEqualTo(EstadoCompra.POR_APROBAR);
    }

    @Test
    void retencion_reduceElSaldoPeroNoElTotal() {
        CompraDTO c = servicio.registrar(dto("500000", false, "0", "2.5"), List.of(), admin);
        assertThat(c.total()).isEqualByComparingTo("500000");
        assertThat(c.retencion()).isEqualByComparingTo("12500");
        assertThat(c.totalAPagar()).isEqualByComparingTo("487500");
        assertThat(c.saldo()).isEqualByComparingTo("487500");
    }

    @Test
    void pagoSobreNetoConRetencion_rechazado() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setRetencionPorcentaje(new BigDecimal("2.5"));
        c.setRetencion(new BigDecimal("12500"));
        assertThatThrownBy(() -> servicio.registrarPago(10L, pago("500000"), null, admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El pago supera el saldo pendiente ($ 487.500).");
        assertThat(servicio.registrarPago(10L, pago("487500"), null, admin).estadoPago()).isEqualTo("PAGADA");
    }

    @Test
    void compraAntiguaSinRetencion_cuentaComoCero() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setRetencion(null);
        CompraDTO d = servicio.toDTO(c);
        assertThat(d.retencion()).isEqualByComparingTo("0");
        assertThat(d.saldo()).isEqualByComparingTo("500000");
    }

    @Test
    void totalCero_rechazado() {
        assertThatThrownBy(() -> servicio.registrar(dto("0"), List.of(), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El total debe ser mayor que cero.");
    }

    @Test
    void aprobar_soloSuperAdmin() {
        existente(EstadoCompra.POR_APROBAR, "2000000");
        assertThatThrownBy(() -> servicio.aprobar(10L, admin))
                .isInstanceOf(AccessDeniedException.class).hasMessage("Solo el super administrador puede aprobar compras.");
        assertThat(servicio.aprobar(10L, superAdmin).estado()).isEqualTo(EstadoCompra.APROBADA);
    }

    @Test
    void aprobarNoPorAprobar_409() {
        existente(EstadoCompra.APROBADA, "2000000");
        assertThatThrownBy(() -> servicio.aprobar(10L, superAdmin))
                .isInstanceOf(IllegalStateException.class).hasMessage("Esta compra no está por aprobar.");
    }

    @Test
    void rechazarSinMotivo_400() {
        existente(EstadoCompra.POR_APROBAR, "2000000");
        assertThatThrownBy(() -> servicio.rechazar(10L, " ", superAdmin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Escribe el motivo del rechazo.");
        assertThat(servicio.rechazar(10L, "Muy caro", superAdmin).estado()).isEqualTo(EstadoCompra.RECHAZADA);
    }

    @Test
    void editarAprobadaSubiendoSobreTope_vuelvePorAprobar() {
        existente(EstadoCompra.APROBADA, "500000");
        assertThat(servicio.editar(10L, dto("1200000"), admin).estado()).isEqualTo(EstadoCompra.POR_APROBAR);
    }

    @Test
    void editarSinCambiarTotal_conservaAprobacion() {
        existente(EstadoCompra.APROBADA, "3000000"); // la aprobó el super admin
        assertThat(servicio.editar(10L, dto("3000000"), admin).estado()).isEqualTo(EstadoCompra.APROBADA);
    }

    @Test
    void editarBajoLoPagado_rechazado() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setPagado(new BigDecimal("400000"));
        assertThatThrownBy(() -> servicio.editar(10L, dto("300000"), admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("El total no puede ser menor que lo ya pagado");
    }

    @Test
    void reenviarRechazada_seEvaluaDeNuevo() {
        existente(EstadoCompra.RECHAZADA, "2000000");
        assertThat(servicio.reenviar(10L, dto("900000"), admin).estado()).isEqualTo(EstadoCompra.APROBADA);
    }

    @Test
    void anularConPagos_rechazado() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setPagado(new BigDecimal("1"));
        assertThatThrownBy(() -> servicio.anular(10L, "error", superAdmin))
                .isInstanceOf(IllegalStateException.class).hasMessage("No se puede anular una compra con pagos registrados.");
    }

    @Test
    void anularAprobada_soloSuperAdmin() {
        existente(EstadoCompra.APROBADA, "500000");
        assertThatThrownBy(() -> servicio.anular(10L, "error", admin)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cadaAccion_dejaEvento() {
        existente(EstadoCompra.POR_APROBAR, "2000000");
        servicio.aprobar(10L, superAdmin);
        ArgumentCaptor<EventoCompra> ev = ArgumentCaptor.forClass(EventoCompra.class);
        verify(eventos).save(ev.capture());
        assertThat(ev.getValue().getTipo()).isEqualTo(TipoEventoCompra.APROBADA);
        assertThat(ev.getValue().getUsuario()).isEqualTo("u2@example.com");
    }

    // ─── Pagos ──────────────────────────────────────────────────────────────

    private static PagoRequestDTO pago(String valor) {
        return new PagoRequestDTO(HOY, new BigDecimal(valor), FormaPago.TRANSFERENCIA, "TRX-1");
    }

    @Test
    void abono_quedaAbonada() {
        existente(EstadoCompra.APROBADA, "500000");
        assertThat(servicio.registrarPago(10L, pago("200000"), null, admin).estadoPago()).isEqualTo("ABONADA");
    }

    @Test
    void pagoExactoSaldo_pagada() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setPagado(new BigDecimal("200000"));
        CompraDTO r = servicio.registrarPago(10L, pago("300000"), null, admin);
        assertThat(r.estadoPago()).isEqualTo("PAGADA");
        assertThat(r.saldo()).isEqualByComparingTo("0");
    }

    @Test
    void pagoSobreSaldo_rechazado() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setPagado(new BigDecimal("200000"));
        assertThatThrownBy(() -> servicio.registrarPago(10L, pago("300000.01"), null, admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El pago supera el saldo pendiente ($ 300.000).");
    }

    @Test
    void pagoACompraNoAprobada_rechazado() {
        existente(EstadoCompra.POR_APROBAR, "2000000");
        assertThatThrownBy(() -> servicio.registrarPago(10L, pago("1000"), null, admin))
                .isInstanceOf(IllegalStateException.class).hasMessage("La compra debe estar aprobada para registrar pagos.");
    }

    @Test
    void eliminarPago_recalcula() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setPagado(new BigDecimal("500000"));
        PagoCompra p = new PagoCompra();
        p.setId(3L);
        p.setCompra(c);
        p.setValor(new BigDecimal("500000"));
        when(pagos.findById(3L)).thenReturn(Optional.of(p));
        CompraDTO r = servicio.eliminarPago(3L, admin);
        assertThat(p.isEliminado()).isTrue();
        assertThat(r.estadoPago()).isEqualTo("PENDIENTE");
    }

    @Test
    void vencida_siPasoLaFechaYNoEstaPagada() {
        Compra c = existente(EstadoCompra.APROBADA, "500000");
        c.setFechaVencimiento(HOY.minusDays(1));
        assertThat(servicio.toDTO(c).vencida()).isTrue();
    }

    // ─── Resumen ────────────────────────────────────────────────────────────

    @Test
    void resumen_soloCuentaAprobadasComoGasto() {
        Compra aprobada = existente(EstadoCompra.APROBADA, "500000");
        Compra porAprobar = existente(EstadoCompra.POR_APROBAR, "2000000");
        Compra anulada = existente(EstadoCompra.ANULADA, "700000");
        when(compras.buscarEnRango(any(), any())).thenReturn(List.of(aprobada, porAprobar, anulada));
        when(compras.buscarPorEstado(EstadoCompra.APROBADA)).thenReturn(List.of(aprobada));
        when(compras.buscarPorEstado(EstadoCompra.POR_APROBAR)).thenReturn(List.of(porAprobar));
        ResumenFinanzasDTO r = servicio.resumen(HOY.withDayOfMonth(1), HOY, null);
        assertThat(r.gastado()).isEqualByComparingTo("500000");
        assertThat(r.montoPorAprobar()).isEqualByComparingTo("2000000");
        assertThat(r.porPagar()).isEqualByComparingTo("500000");
    }
}
