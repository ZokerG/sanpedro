package com.festival.application.dto.personal;

/** Persona para listas de selección (ej. responsable de un contrato): sin datos personales ni bancarios. */
public record OpcionPersonalDTO(Long id, String nombre, String cargo) {}
