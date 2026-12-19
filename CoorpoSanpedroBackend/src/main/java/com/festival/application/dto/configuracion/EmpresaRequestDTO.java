package com.festival.application.dto.configuracion;

public record EmpresaRequestDTO(
        String razonSocial, String nit, String nombreComercial, String direccion, String ciudad, String telefono,
        String correo, String sitioWeb,
        String representanteNombre, String representanteTipoDocumento, String representanteDocumento, String representanteCargo,
        String colorPrimario, String colorBarra
) {}
