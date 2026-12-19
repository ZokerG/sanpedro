package com.festival.application.dto.configuracion;

import com.festival.entity.ModuloPanel;

import java.util.Set;

public record PerfilAccesoRequestDTO(String nombre, String descripcion, Set<ModuloPanel> modulos) {}
