package com.festival.infrastructure.ia;

import java.util.ArrayList;
import java.util.List;

/** Cadena de tipos de una excepción ("RestClientException ← SocketTimeoutException"), sin mensajes: no filtra contenido. */
final class Causas {

    private Causas() {}

    static String resumen(Throwable e) {
        List<String> tipos = new ArrayList<>();
        for (Throwable t = e; t != null && tipos.size() < 5; t = t.getCause() == t ? null : t.getCause()) {
            tipos.add(t.getClass().getSimpleName());
        }
        return String.join(" ← ", tipos);
    }
}
