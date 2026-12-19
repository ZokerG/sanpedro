package com.festival.application.service.finanzas.balance;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dinero que entró o salió en una fecha. Lo entregan las fuentes (cobros, pagos de compras y, más adelante, nómina). */
public record Movimiento(LocalDate fecha, Tipo tipo, String origen, String descripcion, String tercero, String categoria,
                         BigDecimal valor) {
    public enum Tipo { INGRESO, GASTO }
}
