package com.festival.application.dto.configuracion;

/** Datos completos de la empresa (solo para usuarios autenticados del panel). */
public record EmpresaDTO(
        String razonSocial, String nit, String nombreComercial, String direccion, String ciudad, String telefono,
        String correo, String sitioWeb,
        String representanteNombre, String representanteTipoDocumento, String representanteDocumento, String representanteCargo,
        String colorPrimario, String colorBarra, Long logoVersion
) {}
