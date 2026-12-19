package com.festival.application.dto.nomina;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** plantaId null = todas las plantas. */
public record NuevaNominaDTO(@NotNull(message = "Indica la fecha inicial.") LocalDate desde,
                             @NotNull(message = "Indica la fecha final.") LocalDate hasta, Long plantaId) {}
