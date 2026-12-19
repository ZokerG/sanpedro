package com.festival.application.service.correo;

import java.util.Optional;

/** Clasifica la intención de un correo de cliente (Jev vía OpenRouter). */
public interface Clasificador {
    boolean configurado();

    Optional<ClasificacionCorreo> clasificar(CorreoEntrante correo, Coincidencia coincidencia);
}
