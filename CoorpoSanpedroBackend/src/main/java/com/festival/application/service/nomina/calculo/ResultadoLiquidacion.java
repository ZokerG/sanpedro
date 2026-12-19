package com.festival.application.service.nomina.calculo;

import java.math.BigDecimal;
import java.util.List;

public record ResultadoLiquidacion(BigDecimal valorHora, int diasTrabajados, Minutos minutos, List<DetalleDia> detalle,
                                   BigDecimal basico, BigDecimal recargos, BigDecimal extras, BigDecimal auxilio,
                                   BigDecimal bonificaciones, BigDecimal descuentos, BigDecimal salud, BigDecimal pension,
                                   BigDecimal devengado, BigDecimal deducciones, BigDecimal neto,
                                   int diasPagados, List<java.time.LocalDate> registrosCortos) {}
