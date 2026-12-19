package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.ResumenFinanzasDTO;
import com.festival.application.service.finanzas.balance.PagosNomina;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ResumenGastosServiceTest {

    static ResumenFinanzasDTO.Grupo g(String n, String t, int c) { return new ResumenFinanzasDTO.Grupo(n, new BigDecimal(t), c); }

    @Test
    void sumaLaNominaPagadaAComprasPorMesPlantaYCategoria_yPromedia() {
        LocalDate desde = LocalDate.of(2026, 12, 1), hasta = LocalDate.of(2026, 12, 31);
        CompraService compras = mock(CompraService.class);
        PagosNomina pagos = mock(PagosNomina.class);
        List<ResumenFinanzasDTO.Grupo> meses = List.of(g("2026-07", "0", 0), g("2026-08", "0", 0), g("2026-09", "0", 0),
                g("2026-10", "0", 0), g("2026-11", "600000", 2), g("2026-12", "1000000", 3));
        when(compras.resumen(desde, hasta, null)).thenReturn(new ResumenFinanzasDTO(desde, hasta, new BigDecimal("1000000"), 3,
                0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, meses,
                List.of(g("Planta principal", "1000000", 3)), List.of(g("Insumos", "1000000", 3)), List.of(g("Proveedor X", "1000000", 3)),
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(pagos.entre(any(), any())).thenReturn(List.of(
                new PagosNomina.Pago(LocalDate.of(2026, 12, 16), 7L, "1 – 15 dic 2026", 1L, "Planta principal", "Ana", new BigDecimal("700000")),
                new PagosNomina.Pago(LocalDate.of(2026, 12, 16), 7L, "1 – 15 dic 2026", 2L, "Planta Funza", "Beto", new BigDecimal("500000")),
                new PagosNomina.Pago(LocalDate.of(2026, 11, 30), 6L, "16 – 30 nov 2026", 2L, "Planta Funza", "Beto", new BigDecimal("400000"))));

        ResumenFinanzasDTO r = new ResumenGastosService(compras, pagos).resumen(desde, hasta, null);

        assertThat(r.gastoCompras()).isEqualByComparingTo("1000000");
        assertThat(r.gastoNomina()).isEqualByComparingTo("1200000");     // solo lo pagado en diciembre
        assertThat(r.pagosNomina()).isEqualTo(2);
        assertThat(r.gastado()).isEqualByComparingTo("2200000");
        assertThat(r.ultimosMeses()).filteredOn(m -> m.nombre().equals("2026-12")).first()
                .satisfies(m -> assertThat(m.total()).isEqualByComparingTo("2200000"));
        assertThat(r.ultimosMeses()).filteredOn(m -> m.nombre().equals("2026-11")).first()
                .satisfies(m -> assertThat(m.total()).isEqualByComparingTo("1000000"));
        assertThat(r.porCategoria()).extracting(ResumenFinanzasDTO.Grupo::nombre).containsExactly("Nómina", "Insumos");
        assertThat(r.porPlanta()).filteredOn(p -> p.nombre().equals("Planta principal")).first()
                .satisfies(p -> assertThat(p.total()).isEqualByComparingTo("1700000"));
        assertThat(r.promedioMensual()).isEqualByComparingTo("533333");  // (1.000.000 + 2.200.000) / 6
    }

    @Test
    void filtroDePlanta_soloCuentaLaNominaDeEsaPlanta() {
        LocalDate desde = LocalDate.of(2026, 12, 1), hasta = LocalDate.of(2026, 12, 31);
        CompraService compras = mock(CompraService.class);
        PagosNomina pagos = mock(PagosNomina.class);
        when(compras.resumen(desde, hasta, 2L)).thenReturn(new ResumenFinanzasDTO(desde, hasta, BigDecimal.ZERO, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of(g("2026-12", "0", 0)),
                List.of(), List.of(), List.of(), BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(pagos.entre(any(), any())).thenReturn(List.of(
                new PagosNomina.Pago(LocalDate.of(2026, 12, 16), 7L, "p", 1L, "Planta principal", "Ana", new BigDecimal("700000")),
                new PagosNomina.Pago(LocalDate.of(2026, 12, 16), 7L, "p", 2L, "Planta Funza", "Beto", new BigDecimal("500000"))));
        assertThat(new ResumenGastosService(compras, pagos).resumen(desde, hasta, 2L).gastoNomina()).isEqualByComparingTo("500000");
    }
}
