package com.festival.application.service.correo;

import com.festival.application.service.contrato.ArchivoAdjunto;

import java.util.List;
import java.util.Optional;

/** Saca los datos de la solicitud del texto del correo, sus PDF y sus imágenes (modelo económico vía OpenRouter). */
public interface Extractor {
    boolean configurado();

    /** plantas: las plantas activas; el modelo solo puede elegir una de ellas (o ninguna). */
    Optional<Prellenado> extraer(CorreoEntrante correo, List<ArchivoAdjunto> archivos, List<PlantaRef> plantas);
}
