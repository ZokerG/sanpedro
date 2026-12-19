package com.festival.application.dto.nomina;

import com.festival.entity.EstadoNomina;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record NominaDetalleDTO(Long id, LocalDate desde, LocalDate hasta, Long plantaId, String plantaNombre,
                               EstadoNomina estado, BigDecimal totalDevengado, BigDecimal totalDeducciones,
                               BigDecimal totalNeto, String creadaPor, LocalDateTime creadaEn, String aprobadaPor,
                               LocalDateTime aprobadaEn, LocalDate fechaPago, String pagadaPor, List<String> omitidos,
                               List<LiquidacionDTO> liquidaciones) {}
