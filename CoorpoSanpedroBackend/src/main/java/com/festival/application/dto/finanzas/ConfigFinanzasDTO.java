package com.festival.application.dto.finanzas;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record ConfigFinanzasDTO(
        @NotNull(message = "Indica el tope de aprobación.") @Positive(message = "El tope debe ser mayor que cero.") BigDecimal topeAprobacion
) {}
