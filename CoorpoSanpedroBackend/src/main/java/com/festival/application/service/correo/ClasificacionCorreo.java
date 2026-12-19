package com.festival.application.service.correo;

import com.festival.entity.IntencionCorreo;

/** Lo que Jev respondió sobre un correo. esTrabajo y urgencia pueden faltar. */
public record ClasificacionCorreo(IntencionCorreo intencion, double confianza, Double esTrabajo, Double urgencia, String crudo) {}
