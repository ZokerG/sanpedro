package com.festival.application.dto.contrato;

public record ClienteDTO(
        Long id,
        String nombre,
        String nit,
        String contactoNombre,
        String contactoEmail,
        String contactoTelefono,
        String correoFacturacion,
        String dominiosCorreo,
        String patronReferencia,
        boolean activo,
        long contratosActivos
) {}
