package com.festival.application.dto.nomina;

import java.math.BigDecimal;
import java.time.LocalTime;

public record ConfigNominaDTO(Integer jornadaSemanal, BigDecimal salarioMinimo, BigDecimal auxilioTransporte,
                              BigDecimal recargoNocturno, BigDecimal extraDiurna, BigDecimal extraNocturna,
                              BigDecimal recargoDominical, BigDecimal salud, BigDecimal pension,
                              LocalTime inicioNoche, LocalTime finNoche) {}
