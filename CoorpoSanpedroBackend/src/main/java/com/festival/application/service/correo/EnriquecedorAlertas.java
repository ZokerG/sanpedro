package com.festival.application.service.correo;

import com.festival.entity.AlertaCorreo;

/** Agrega clasificación y datos extraídos por IA a una alerta recién creada. Nunca debe impedir la alerta. */
public interface EnriquecedorAlertas {
    void enriquecer(AlertaCorreo alerta, CorreoEntrante correo, Coincidencia coincidencia);

    /** Prellena la solicitud aunque la clasificación no lo haya pedido (al abrir «Crear solicitud»). true si quedó prellenada. */
    default boolean prellenarAhora(AlertaCorreo alerta, CorreoEntrante correo) {
        return false;
    }
}
