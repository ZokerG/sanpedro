package com.festival.application.dto.verificacion;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RevisionRequestDTO(
        @NotNull(message = "Indica si la marcación se aprueba o se rechaza")
        Boolean aprobar,
        @Size(max = 500, message = "La nota no puede superar 500 caracteres")
        String nota
) {}
