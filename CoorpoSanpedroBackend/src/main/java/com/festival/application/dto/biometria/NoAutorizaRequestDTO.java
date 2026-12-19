package com.festival.application.dto.biometria;

import jakarta.validation.constraints.Size;

public record NoAutorizaRequestDTO(
        @Size(max = 500, message = "Máximo 500 caracteres")
        String observacion
) {}
