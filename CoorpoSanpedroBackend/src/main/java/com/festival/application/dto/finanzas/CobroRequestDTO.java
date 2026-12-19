package com.festival.application.dto.finanzas;

import com.festival.entity.FormaPago;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CobroRequestDTO(
        @NotNull(message = "Indica la fecha del cobro.") LocalDate fecha,
        @NotNull(message = "Indica el valor recibido.") @Positive(message = "El valor recibido debe ser mayor que cero.") BigDecimal valor,
        @NotNull(message = "Elige la forma de pago.") FormaPago formaPago,
        @Size(max = 80) String referencia
) {}
