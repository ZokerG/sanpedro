package com.festival.application.dto.personal;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Mover uno o varios trabajadores a otra planta, con el área (obligatoria) y el turno (opcional) de esa planta. */
public record MoverPlantaRequestDTO(
        @NotEmpty(message = "Elige al menos un trabajador")
        List<@NotNull Long> personalIds,
        @NotNull(message = "Elige la planta")
        Long plantaId,
        @NotNull(message = "Elige el área en la planta nueva")
        Long areaId,
        Long turnoId
) {}
