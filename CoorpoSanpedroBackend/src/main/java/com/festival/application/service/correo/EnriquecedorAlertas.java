package com.festival.application.service.correo;

import com.festival.entity.AlertaCorreo;

/** Agrega clasificación y datos extraídos por IA a una alerta recién creada. Nunca debe impedir la alerta. */
public interface EnriquecedorAlertas {
    void enriquecer(AlertaCorreo alerta, CorreoEntrante correo, Coincidencia coincidencia);
}
