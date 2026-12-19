package com.festival.application.dto.finanzas;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Parte de una factura con varias tarifas de IVA: base sin IVA y su porcentaje. */
public record TramoIvaDTO(
        @NotNull(message = "Indica la base de cada tarifa.") @PositiveOrZero(message = "La base no puede ser negativa.") BigDecimal base,
        @NotNull(message = "Indica el IVA de cada tarifa.")
        @DecimalMin(value = "0", message = "El IVA debe estar entre 0 % y 100 %.")
        @DecimalMax(value = "100", message = "El IVA debe estar entre 0 % y 100 %.")
        @Digits(integer = 3, fraction = 2, message = "El IVA admite hasta 2 decimales.") BigDecimal porcentaje
) {}
