package com.festival.application.dto.configuracion;

/** Trabajador con usuario y su perfil de acceso al panel. */
public record PersonaAccesoDTO(Long personalId, String nombre, String cargo, String correo, boolean superAdmin,
                               Long perfilId, String perfilNombre, boolean usuarioActivo) {}
