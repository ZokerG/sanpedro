package com.festival.application.dto.finanzas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Balance general: lo que entró (cobros) y salió (pagos) en el rango, la caja hoy y lo pendiente. */
public record BalanceDTO(
        LocalDate desde, LocalDate hasta,
        BigDecimal ingresos, BigDecimal gastos, BigDecimal resultado,
        /** Saldo inicial + ingresos − gastos desde la fecha del saldo inicial hasta hoy. */
        BigDecimal caja, BigDecimal saldoInicial, LocalDate fechaSaldoInicial,
        BigDecimal porCobrar, BigDecimal cobrarVencido, BigDecimal porPagar, BigDecimal pagarVencido,
        List<Mes> meses, List<Grupo> ingresosPorCliente, List<Grupo> gastosPorCategoria, List<MovimientoDTO> movimientos
) {
    public record Mes(String mes, BigDecimal ingresos, BigDecimal gastos) {}
    public record Grupo(String nombre, BigDecimal valor) {}
    public record MovimientoDTO(LocalDate fecha, String tipo, String origen, String descripcion, String tercero,
                                String categoria, BigDecimal valor) {}
}
