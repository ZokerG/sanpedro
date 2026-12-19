package com.festival.application.dto.configuracion;

import com.festival.entity.ModuloPanel;

import java.util.List;

/** Lo que puede usar en el panel quien inició sesión. */
public record PermisosCuentaDTO(boolean superAdmin, String perfil, List<ModuloPanel> modulos) {}
