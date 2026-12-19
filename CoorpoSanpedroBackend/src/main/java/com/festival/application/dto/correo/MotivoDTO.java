package com.festival.application.dto.correo;

import jakarta.validation.constraints.Size;

public record MotivoDTO(@Size(max = 300, message = "El motivo admite máximo 300 caracteres") String motivo) {}
