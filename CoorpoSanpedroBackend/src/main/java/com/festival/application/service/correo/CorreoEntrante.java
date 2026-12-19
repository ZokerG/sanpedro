package com.festival.application.service.correo;

import java.time.Instant;
import java.util.List;

/** Un correo leído del buzón, ya reducido a lo que el sistema usa. */
public record CorreoEntrante(
        String gmailId,
        String threadId,
        /** Encabezado From tal cual (puede traer nombre: "Ana <ana@x.com>"). */
        String remitente,
        String asunto,
        /** Texto plano del cuerpo. */
        String texto,
        Instant fecha,
        /** Nombres de las etiquetas de Gmail del mensaje. */
        List<String> etiquetas,
        List<AdjuntoInfo> adjuntos
) {}
