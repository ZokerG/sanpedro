package com.festival.application.dto.finanzas;

import com.festival.entity.FormaPago;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PagoRequestDTO(
        @NotNull(message = "Indica la fecha del pago.") LocalDate fecha,
        @NotNull(message = "Indica el valor del pago.") @Positive(message = "El valor del pago debe ser mayor que cero.") BigDecimal valor,
        @NotNull(message = "Elige la forma de pago.") FormaPago formaPago,
        @Size(max = 80) String referencia
) {}
