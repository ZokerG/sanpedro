package com.festival.application.dto.configuracion;

/** Cargo del personal (no incluye los roles de acceso al sistema). */
public record CargoDTO(Long id, String nombre, String descripcion, boolean activo, long trabajadores) {}
