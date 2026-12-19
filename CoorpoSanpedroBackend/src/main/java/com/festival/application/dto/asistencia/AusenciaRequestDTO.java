package com.festival.application.dto.asistencia;

import com.festival.entity.MotivoAusencia;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** La encargada registra que un trabajador no vino. Con OTRO, el detalle es obligatorio. */
public record AusenciaRequestDTO(
        @NotNull(message = "Falta la planta.")
        Long plantaId,
        @NotNull(message = "Elige el motivo de la ausencia.")
        MotivoAusencia motivo,
        @Size(max = 100, message = "El motivo no puede tener más de 100 caracteres.")
        String detalle
) {}
