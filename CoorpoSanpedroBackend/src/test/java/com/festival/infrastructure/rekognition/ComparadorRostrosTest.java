package com.festival.infrastructure.rekognition;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComparadorRostrosTest {

    @Test
    void quitaComillasYEspaciosDelEnv() {
        assertEquals("ABC123", ComparadorRostros.limpiar("\"ABC123\""));
        assertEquals("ABC123", ComparadorRostros.limpiar("'ABC123'"));
        assertEquals("ABC123", ComparadorRostros.limpiar("  ABC123 "));
        assertEquals("a/b+c", ComparadorRostros.limpiar(" \"a/b+c\" "));
        assertEquals("", ComparadorRostros.limpiar(null));
        assertEquals("\"", ComparadorRostros.limpiar("\""));
    }
}
