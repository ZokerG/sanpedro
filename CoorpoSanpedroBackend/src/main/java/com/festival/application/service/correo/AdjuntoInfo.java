package com.festival.application.service.correo;

/** Datos de un adjunto de Gmail (sin el contenido). */
public record AdjuntoInfo(String attachmentId, String nombre, String tipo, long tamano) {}
