package com.festival.application.dto.configuracion;

/** Tipo de personal con cuántos trabajadores lo tienen. */
public record TipoPersonalDTO(Long id, String nombre, String descripcion, boolean activo, long trabajadores) {}
