package com.festival.application.dto.configuracion;

import com.festival.entity.ModuloPanel;

import java.util.List;

public record PerfilAccesoDTO(Long id, String nombre, String descripcion, boolean activo, List<ModuloPanel> modulos, long personas) {}
