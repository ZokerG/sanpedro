package com.festival.application.dto.finanzas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Tablero de finanzas para un rango de fechas. "Gastado" solo cuenta compras aprobadas. */
public record ResumenFinanzasDTO(
        LocalDate desde,
        LocalDate hasta,
        BigDecimal gastado,
        int comprasAprobadas,
        int porAprobar,
        BigDecimal montoPorAprobar,
        /** Saldo de todas las compras aprobadas sin pagar (sin importar el rango). */
        BigDecimal porPagar,
        BigDecimal vencido,
        BigDecimal venceEstaSemana,
        List<Grupo> ultimosMeses,
        List<Grupo> porPlanta,
        List<Grupo> porCategoria,
        List<Grupo> porProveedor,
        /** gastado = gastoCompras + gastoNomina (nómina pagada en el rango, uno por trabajador). */
        BigDecimal gastoCompras,
        BigDecimal gastoNomina,
        int pagosNomina,
        /** Promedio de gasto por mes en los últimos 6 meses (compras + nómina). */
        BigDecimal promedioMensual
) {
    public record Grupo(String nombre, BigDecimal total, int compras) {}
}
