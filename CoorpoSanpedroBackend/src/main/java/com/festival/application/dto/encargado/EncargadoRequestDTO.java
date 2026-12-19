package com.festival.application.dto.encargado;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Datos de una encargada de planta. La contraseña solo se envía al crearla. */
public record EncargadoRequestDTO(
        @NotBlank(message = "El nombre es obligatorio")
        String nombre,
        @NotBlank(message = "El apellido es obligatorio")
        String apellido,
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        String email,
        @NotEmpty(message = "Asigna al menos una planta")
        List<@NotNull Long> plantaIds,
        String password
) {}
