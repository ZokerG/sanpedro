package com.festival.application.dto.contrato;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Texto obligatorio: motivo de cancelación o comentario. */
public record MotivoRequestDTO(
        @NotBlank(message = "El texto es obligatorio")
        @Size(max = 1000, message = "Máximo 1000 caracteres")
        String texto
) {}
