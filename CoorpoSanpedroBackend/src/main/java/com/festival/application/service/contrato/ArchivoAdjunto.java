package com.festival.application.service.contrato;

/** Un archivo en memoria (p. ej. descargado de Gmail) para guardar como documento del contrato. */
public record ArchivoAdjunto(String nombre, String tipo, byte[] datos) {}
