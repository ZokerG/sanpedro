package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.TramoIvaDTO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MontosCompraTest {

    private static BigDecimal n(String v) { return new BigDecimal(v); }

    @Test
    void tarifaUnica_valorSinIva() {
        var m = MontosCompra.calcular(n("1000000"), false, n("19"), List.of(), null);
        assertThat(m.subtotal()).isEqualByComparingTo("1000000");
        assertThat(m.iva()).isEqualByComparingTo("190000");
        assertThat(m.total()).isEqualByComparingTo("1190000");
        assertThat(m.ivaPorcentaje()).isEqualByComparingTo("19");
        assertThat(m.retencion()).isEqualByComparingTo("0");
        assertThat(m.totalAPagar()).isEqualByComparingTo("1190000");
    }

    @Test
    void tarifaUnica_valorConIvaIncluido_respetaElTotalDeLaFactura() {
        var exacto = MontosCompra.calcular(n("1190000"), true, n("19"), null, null);
        assertThat(exacto.subtotal()).isEqualByComparingTo("1000000");
        assertThat(exacto.iva()).isEqualByComparingTo("190000");

        var redondeo = MontosCompra.calcular(n("100000"), true, n("19"), null, null);
        assertThat(redondeo.subtotal()).isEqualByComparingTo("84034");
        assertThat(redondeo.iva()).isEqualByComparingTo("15966");
        assertThat(redondeo.total()).isEqualByComparingTo("100000");
    }

    @Test
    void mediosPorcentajes_seRedondeanAlPeso() {
        var m = MontosCompra.calcular(n("333333"), false, n("2.5"), null, n("0.5"));
        assertThat(m.iva()).isEqualByComparingTo("8333");      // 8333,325
        assertThat(m.retencion()).isEqualByComparingTo("1667"); // 1666,665
    }

    @Test
    void variasTarifas_sumaLosTramos() {
        var m = MontosCompra.calcular(null, false, null,
                List.of(new TramoIvaDTO(n("1000000"), n("19")), new TramoIvaDTO(n("200000"), n("0"))), null);
        assertThat(m.subtotal()).isEqualByComparingTo("1200000");
        assertThat(m.iva()).isEqualByComparingTo("190000");
        assertThat(m.total()).isEqualByComparingTo("1390000");
        assertThat(m.ivaPorcentaje()).isNull();
        assertThat(m.tramos()).hasSize(2);
    }

    @Test
    void retencion_sobreLaBaseSinIva_yRestaDelNetoAPagar() {
        var m = MontosCompra.calcular(n("1000000"), false, n("19"), null, n("2.5"));
        assertThat(m.retencion()).isEqualByComparingTo("25000");
        assertThat(m.retencionPorcentaje()).isEqualByComparingTo("2.5");
        assertThat(m.total()).isEqualByComparingTo("1190000");
        assertThat(m.totalAPagar()).isEqualByComparingTo("1165000");
    }

    @Test
    void porcentajesFueraDeRango_seRechazan() {
        assertThatThrownBy(() -> MontosCompra.calcular(n("1000"), false, n("101"), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El IVA debe estar entre 0 % y 100 %.");
        assertThatThrownBy(() -> MontosCompra.calcular(n("1000"), false, n("19"), null, n("-1")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("La retención debe estar entre 0 % y 100 %.");
    }

    @Test
    void totalEnCero_seRechaza() {
        assertThatThrownBy(() -> MontosCompra.calcular(n("0"), false, n("19"), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El total debe ser mayor que cero.");
        assertThatThrownBy(() -> MontosCompra.calcular(null, false, n("19"), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Escribe el valor de la compra.");
    }
}
