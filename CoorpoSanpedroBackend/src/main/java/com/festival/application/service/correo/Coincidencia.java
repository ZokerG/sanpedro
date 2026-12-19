package com.festival.application.service.correo;

import com.festival.entity.Cliente;

/** Resultado de las reglas: por qué el correo merece una alerta. */
public record Coincidencia(
        /** Cliente identificado (null si solo coincidió por etiqueta). */
        Cliente cliente,
        /** Correo de quien realmente escribió (el original si fue un reenvío). */
        String remitenteEfectivo,
        /** Referencia del cliente tomada del asunto (p. ej. "SCN 5667"), o null. */
        String referencia,
        /** "DOMINIO" o "ETIQUETA". */
        String motivo
) {}
