package com.festival.application.service.nomina.calculo;

import com.festival.entity.FormaPagoNomina;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CalculadoraNominaTest {

    static final ParametrosNomina P = new ParametrosNomina(42, new BigDecimal("1750905"), new BigDecimal("249095"),
            new BigDecimal("35"), new BigDecimal("25"), new BigDecimal("75"), new BigDecimal("90"),
            new BigDecimal("4"), new BigDecimal("4"), LocalTime.of(19, 0), LocalTime.of(6, 0));

    static DiaTrabajado dia(String entrada, String salida, int extra) {
        LocalDateTime e = LocalDateTime.parse(entrada), s = LocalDateTime.parse(salida);
        return new DiaTrabajado(e.toLocalDate(), e, s, null, 0, extra);
    }

    @Test
    void clasifica_tardeQueEntraEnLaNoche_conExtraAlFinal() {
        Minutos m = CalculadoraNomina.clasificar(dia("2026-12-16T14:00", "2026-12-16T23:00", 60), P);
        assertThat(m.ordDiu()).isEqualTo(300);
        assertThat(m.ordNoc()).isEqualTo(180);
        assertThat(m.extNoc()).isEqualTo(60);
        assertThat(m.total()).isEqualTo(540);
    }

    @Test
    void clasifica_turnoQueCruzaMedianocheHaciaDomingo() {
        Minutos m = CalculadoraNomina.clasificar(dia("2026-12-19T22:00", "2026-12-20T06:00", 0), P);
        assertThat(m.ordNoc()).isEqualTo(120);     // sábado 22–24
        assertThat(m.ordDomNoc()).isEqualTo(360);  // domingo 00–06
    }

    @Test
    void clasifica_festivo_yDescuentaElDescanso() {
        assertThat(CalculadoraNomina.clasificar(dia("2026-12-08T08:00", "2026-12-08T12:00", 0), P).ordDomDiu()).isEqualTo(240);
        LocalDateTime e = LocalDateTime.parse("2026-12-16T08:00");
        Minutos m = CalculadoraNomina.clasificar(new DiaTrabajado(e.toLocalDate(), e, e.withHour(17),
                e.withHour(12), 60, 0), P);
        assertThat(m.ordDiu()).isEqualTo(480);
    }

    @Test
    void diasPeriodo_quincenaComercial_yLibre() {
        assertThat(CalculadoraNomina.diasPeriodo(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 31))).isEqualTo(15);
        assertThat(CalculadoraNomina.diasPeriodo(LocalDate.of(2027, 2, 16), LocalDate.of(2027, 2, 28))).isEqualTo(15);
        assertThat(CalculadoraNomina.diasPeriodo(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15))).isEqualTo(15);
        assertThat(CalculadoraNomina.diasPeriodo(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13))).isEqualTo(7);
    }

    @Test
    void salario_quincenaSinExtras_conAuxilioYDescuentosDeLey() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.SALARIO,
                new BigDecimal("2100000"), null, 15, List.of(), BigDecimal.ZERO, BigDecimal.ZERO), P);
        assertThat(r.valorHora()).isEqualByComparingTo("10000");
        assertThat(r.basico()).isEqualByComparingTo("1050000");
        assertThat(r.auxilio()).isEqualByComparingTo("124548");
        assertThat(r.salud()).isEqualByComparingTo("42000");
        assertThat(r.pension()).isEqualByComparingTo("42000");
        assertThat(r.neto()).isEqualByComparingTo("1090548");
    }

    @Test
    void salario_recargosYExtras() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.SALARIO,
                new BigDecimal("2100000"), null, 15, List.of(
                        dia("2026-12-16T14:00", "2026-12-16T23:00", 60),     // 3 h ord noc + 1 h extra noc
                        dia("2026-12-19T22:00", "2026-12-20T06:00", 0)),     // 2 h ord noc + 6 h dom noc
                BigDecimal.ZERO, BigDecimal.ZERO), P);
        // nocturno: 5 h × 10.000 × 35 % = 17.500; dominical nocturno: 6 h × 10.000 × 125 % = 75.000
        assertThat(r.recargos()).isEqualByComparingTo("92500");
        // extra nocturna: 1 h × 10.000 × 1,75
        assertThat(r.extras()).isEqualByComparingTo("17500");
        assertThat(r.diasTrabajados()).isEqualTo(2);
        assertThat(r.detalle()).hasSize(2);
    }

    @Test
    void salarioAlto_sinAuxilio() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.SALARIO,
                new BigDecimal("4000000"), null, 15, List.of(), BigDecimal.ZERO, BigDecimal.ZERO), P);
        assertThat(r.auxilio()).isEqualByComparingTo("0");
    }

    @Test
    void porDia_conValorExtraPropio_sinDescuentosDeLey_yNovedades() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.DIA,
                new BigDecimal("80000"), new BigDecimal("15000"), 15, List.of(
                        dia("2026-12-14T08:00", "2026-12-14T18:00", 120),
                        dia("2026-12-15T08:00", "2026-12-15T16:00", 0)),
                new BigDecimal("50000"), new BigDecimal("20000")), P);
        assertThat(r.basico()).isEqualByComparingTo("160000");
        assertThat(r.extras()).isEqualByComparingTo("30000");
        assertThat(r.salud()).isEqualByComparingTo("0");
        assertThat(r.auxilio()).isEqualByComparingTo("0");
        assertThat(r.devengado()).isEqualByComparingTo("240000");
        assertThat(r.neto()).isEqualByComparingTo("220000");
    }

    @Test
    void porHora_pagaHorasOrdinarias() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.HORA,
                new BigDecimal("10000"), null, 15, List.of(dia("2026-12-16T08:00", "2026-12-16T16:00", 0)),
                BigDecimal.ZERO, BigDecimal.ZERO), P);
        assertThat(r.basico()).isEqualByComparingTo("80000");
        assertThat(r.neto()).isEqualByComparingTo("80000");
    }

    @Test
    void salario_conFaltas_pagaSoloLosDiasDebidos_yAuxilioYAportesProporcionales() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.SALARIO,
                new BigDecimal("2100000"), null, 15, List.of(), BigDecimal.ZERO, BigDecimal.ZERO, 5), P);
        assertThat(r.diasPagados()).isEqualTo(10);
        assertThat(r.basico()).isEqualByComparingTo("700000");     // 2.100.000 × 10 / 30
        assertThat(r.auxilio()).isEqualByComparingTo("83032");     // 249.095 × 10 / 30
        assertThat(r.salud()).isEqualByComparingTo("28000");
        assertThat(r.neto()).isEqualByComparingTo("727032");
    }

    @Test
    void salario_masFaltasQueDias_noPagaNegativo() {
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.SALARIO,
                new BigDecimal("2100000"), null, 15, List.of(), BigDecimal.ZERO, BigDecimal.ZERO, 20), P);
        assertThat(r.diasPagados()).isZero();
        assertThat(r.basico()).isEqualByComparingTo("0");
        assertThat(r.auxilio()).isEqualByComparingTo("0");
    }

    @Test
    void registroDeMenosDe15Minutos_noCuentaComoDiaTrabajado_yQuedaSenalado() {
        LocalDateTime e = LocalDateTime.parse("2026-12-14T20:32:10");
        DiaTrabajado corto = new DiaTrabajado(e.toLocalDate(), e, e.plusSeconds(40), null, 0, 0);
        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(FormaPagoNomina.DIA,
                new BigDecimal("80000"), null, 15, List.of(corto, dia("2026-12-15T08:00", "2026-12-15T16:00", 0)),
                BigDecimal.ZERO, BigDecimal.ZERO), P);
        assertThat(r.diasTrabajados()).isEqualTo(1);
        assertThat(r.registrosCortos()).containsExactly(LocalDate.of(2026, 12, 14));
        assertThat(r.basico()).isEqualByComparingTo("80000");
    }
}
