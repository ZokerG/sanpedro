package com.festival.infrastructure.biometrico;

import java.util.ArrayList;
import java.util.List;

/**
 * Separa el stream multipart del alertStream de Hikvision ("--boundary" + cabeceras + JSON) en bloques JSON.
 * Los trozos llegan partidos por la red: la última parte se guarda hasta que llegue el siguiente separador.
 */
public class ParserAlertStream {

    static final String SEPARADOR = "--boundary";
    /** Tope por si el lector manda algo sin separadores (no crecer sin límite). */
    private static final int MAX_PENDIENTE = 1 << 20;

    private final StringBuilder pendiente = new StringBuilder();

    /** Agrega lo recibido y devuelve los JSON completos que ya se pueden leer. */
    public List<String> agregar(String trozo) {
        pendiente.append(trozo);
        List<String> json = new ArrayList<>();
        int i;
        while ((i = pendiente.indexOf(SEPARADOR)) >= 0) {
            String parte = pendiente.substring(0, i);
            pendiente.delete(0, i + SEPARADOR.length());
            int inicio = parte.indexOf('{'), fin = parte.lastIndexOf('}');
            if (inicio >= 0 && fin > inicio) json.add(parte.substring(inicio, fin + 1));
        }
        if (pendiente.length() > MAX_PENDIENTE) pendiente.setLength(0);
        return json;
    }
}
