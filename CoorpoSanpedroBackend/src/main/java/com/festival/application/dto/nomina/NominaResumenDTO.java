package com.festival.application.dto.nomina;

import com.festival.entity.EstadoNomina;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record NominaResumenDTO(Long id, LocalDate desde, LocalDate hasta, String plantaNombre, EstadoNomina estado,
                               int personas, BigDecimal totalDevengado, BigDecimal totalDeducciones, BigDecimal totalNeto,
                               LocalDate fechaPago, String creadaPor, LocalDateTime creadaEn) {}
