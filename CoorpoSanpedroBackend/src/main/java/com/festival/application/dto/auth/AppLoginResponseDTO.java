package com.festival.application.dto.auth;

import com.festival.application.dto.encargado.PlantaResumenDTO;

import java.util.List;

/** Sesión de la app: la usa la encargada de planta. */
public record AppLoginResponseDTO(
        String token,
        Long usuarioId,
        String nombre,
        String correo,
        String rol,
        List<PlantaResumenDTO> plantas
) {}
