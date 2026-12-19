package com.festival.application.dto.finanzas;

import com.festival.entity.CategoriaGasto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoriaGastoDTO(
        Long id,
        @NotBlank(message = "Escribe el nombre de la categoría.") @Size(max = 80) String nombre,
        Boolean activa
) {
    public static CategoriaGastoDTO de(CategoriaGasto c) {
        return new CategoriaGastoDTO(c.getId(), c.getNombre(), c.isActiva());
    }
}
