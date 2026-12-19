package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.BalanceDTO;
import com.festival.application.dto.finanzas.PorCobrarDTO;
import com.festival.application.dto.finanzas.ResumenFinanzasDTO;
import com.festival.application.service.finanzas.balance.FuenteMovimientos;
import com.festival.application.service.finanzas.balance.Movimiento;
import com.festival.entity.ConfigFinanzas;
import com.festival.infrastructure.persistence.repository.ConfigFinanzasRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class BalanceServiceTest {

    static Movimiento ingreso(String fecha, String valor, String cliente) {
        return new Movimiento(LocalDate.parse(fecha), Movimiento.Tipo.INGRESO, "Cobro de contrato", "Factura OC-1", cliente, null, new BigDecimal(valor));
    }

    static Movimiento gasto(String fecha, String valor, String categoria) {
        return new Movimiento(LocalDate.parse(fecha), Movimiento.Tipo.GASTO, "Pago de compra", "Compra", "Proveedor", categoria, new BigDecimal(valor));
    }

    /** Fuente de prueba: devuelve los movimientos dentro del rango pedido. */
    static FuenteMovimientos fuente(Movimiento... ms) {
        return (desde, hasta) -> Arrays.stream(ms)
                .filter(m -> (desde == null || !m.fecha().isBefore(desde)) && !m.fecha().isAfter(hasta)).toList();
    }

    ConfigFinanzasRepository config;
    CobroService cobros;
    CompraService compras;
    BalanceService servicio;
    ConfigFinanzas cfg = new ConfigFinanzas();

    @BeforeEach
    void setUp() {
        config = mock(ConfigFinanzasRepository.class);
        when(config.findById(ConfigFinanzas.ID)).thenReturn(Optional.of(cfg));
        when(config.save(any())).thenAnswer(i -> i.getArgument(0));
        cobros = mock(CobroService.class);
        when(cobros.porCobrar()).thenReturn(List.of(
                new PorCobrarDTO(5L, "OC-5", "Fugas", "Italcol", new BigDecimal("1000"), BigDecimal.ZERO, new BigDecimal("1000"), LocalDate.of(2026, 12, 1), true),
                new PorCobrarDTO(6L, "OC-6", "Pintura", "Alpha", new BigDecimal("500"), BigDecimal.ZERO, new BigDecimal("500"), null, false)));
        compras = mock(CompraService.class);
        when(compras.resumen(any(), any(), isNull())).thenReturn(new ResumenFinanzasDTO(null, null, BigDecimal.ZERO, 0, 0,
                BigDecimal.ZERO, new BigDecimal("700"), new BigDecimal("200"), BigDecimal.ZERO, List.of(), List.of(), List.of(), List.of(),
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        List<FuenteMovimientos> fuentes = List.of(
                fuente(ingreso("2026-10-05", "3000", "Italcol"), ingreso("2026-12-03", "2000", "Italcol"), ingreso("2026-12-10", "1000", "Alpha")),
                fuente(gasto("2026-11-20", "400", "Repuestos"), gasto("2026-12-05", "900", "Repuestos"), gasto("2026-12-12", "100", "Transporte")));
        servicio = new BalanceService(fuentes, config, cobros, compras, clock);
    }

    @Test
    void totalesDelRango_yResultado() {
        BalanceDTO b = servicio.balance(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(b.ingresos()).isEqualByComparingTo("3000");
        assertThat(b.gastos()).isEqualByComparingTo("1000");
        assertThat(b.resultado()).isEqualByComparingTo("2000");
        assertThat(b.porCobrar()).isEqualByComparingTo("1500");
        assertThat(b.cobrarVencido()).isEqualByComparingTo("1000");
        assertThat(b.porPagar()).isEqualByComparingTo("700");
        assertThat(b.pagarVencido()).isEqualByComparingTo("200");
        assertThat(b.ingresosPorCliente()).extracting(BalanceDTO.Grupo::nombre).containsExactly("Italcol", "Alpha");
        assertThat(b.gastosPorCategoria().get(0).nombre()).isEqualTo("Repuestos");
        assertThat(b.movimientos()).hasSize(4);
        assertThat(b.movimientos().get(0).fecha()).isEqualTo(LocalDate.of(2026, 12, 12)); // más reciente primero
    }

    @Test
    void caja_sinSaldoInicial_cuentaTodo() {
        BalanceDTO b = servicio.balance(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        // 6000 de ingresos − 1400 de gastos, desde siempre hasta hoy
        assertThat(b.caja()).isEqualByComparingTo("4600");
    }

    @Test
    void caja_conSaldoInicial_ignoraLoAnterior() {
        cfg.setSaldoInicial(new BigDecimal("10000"));
        cfg.setFechaSaldoInicial(LocalDate.of(2026, 12, 1));
        BalanceDTO b = servicio.balance(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        // 10000 + (3000 de diciembre) − (1000 de diciembre)
        assertThat(b.caja()).isEqualByComparingTo("12000");
    }

    @Test
    void serieDeSeisMeses() {
        BalanceDTO b = servicio.balance(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(b.meses()).hasSize(6);
        assertThat(b.meses().get(5).mes()).isEqualTo("2026-12");
        assertThat(b.meses().get(5).ingresos()).isEqualByComparingTo("3000");
        assertThat(b.meses().get(4).gastos()).isEqualByComparingTo("400");
        assertThat(b.meses().get(3).ingresos()).isEqualByComparingTo("3000");
    }
}
