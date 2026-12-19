package com.festival.application.service.nomina.calculo;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Valores de ley usados en el cálculo (porcentajes como 35 = 35 %). */
public record ParametrosNomina(int jornadaSemanal, BigDecimal salarioMinimo, BigDecimal auxilioTransporte,
                               BigDecimal recargoNocturno, BigDecimal extraDiurna, BigDecimal extraNocturna,
                               BigDecimal recargoDominical, BigDecimal salud, BigDecimal pension,
                               LocalTime inicioNoche, LocalTime finNoche) {}
