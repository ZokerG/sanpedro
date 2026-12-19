package com.festival.application.dto.nomina;

import com.festival.entity.NovedadNomina;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record NovedadRequestDTO(@NotNull(message = "Elige si es bonificación o descuento.") NovedadNomina.Tipo tipo,
                                String concepto, BigDecimal valor) {}
