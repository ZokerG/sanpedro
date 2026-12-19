package com.festival.application.service.nomina.calculo;

import com.festival.entity.FormaPagoNomina;

import java.math.BigDecimal;
import java.util.List;

/**
 * valorPago: salario mensual, tarifa por día o tarifa por hora según la forma de pago.
 * diasFalta: faltas sin justificar que se descuentan del salario (no aplica a pago por día u hora).
 */
public record EntradaLiquidacion(FormaPagoNomina forma, BigDecimal valorPago, BigDecimal valorHoraExtra, int diasPeriodo,
                                 List<DiaTrabajado> dias, BigDecimal bonificaciones, BigDecimal descuentos, int diasFalta) {

    public EntradaLiquidacion(FormaPagoNomina forma, BigDecimal valorPago, BigDecimal valorHoraExtra, int diasPeriodo,
                              List<DiaTrabajado> dias, BigDecimal bonificaciones, BigDecimal descuentos) {
        this(forma, valorPago, valorHoraExtra, diasPeriodo, dias, bonificaciones, descuentos, 0);
    }
}
