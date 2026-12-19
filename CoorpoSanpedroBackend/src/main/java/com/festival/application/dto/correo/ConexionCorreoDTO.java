package com.festival.application.dto.correo;

import java.time.LocalDateTime;

/** Estado de la conexión con Gmail para el panel. */
public record ConexionCorreoDTO(
        /** El servidor tiene credenciales de Google y llave de cifrado. */
        boolean configurado,
        boolean conectado,
        String correo,
        /** CONECTADO o REQUIERE_RECONECTAR (null si no hay conexión). */
        String estado,
        LocalDateTime ultimaRevision,
        String ultimoError,
        /** Hay llave de OpenRouter para clasificar con Jev. */
        boolean iaClasificacion,
        /** Hay llave de OpenRouter para extraer datos (prellenado). */
        boolean iaExtraccion
) {}
