package com.festival.application.dto.finanzas;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SaldoInicialDTO(@NotNull(message = "Indica el saldo inicial.") BigDecimal saldo,
                              @NotNull(message = "Indica la fecha del saldo inicial.") LocalDate fecha) {}
