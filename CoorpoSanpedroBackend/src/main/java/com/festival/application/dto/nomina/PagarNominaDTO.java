package com.festival.application.dto.nomina;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record PagarNominaDTO(@NotNull(message = "Indica la fecha de pago.") LocalDate fechaPago) {}
