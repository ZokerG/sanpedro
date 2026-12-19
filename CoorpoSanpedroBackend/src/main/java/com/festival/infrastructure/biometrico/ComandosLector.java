package com.festival.infrastructure.biometrico;

/** Órdenes al lector de huella (alta de usuarios y captura). Los errores llegan como IllegalStateException con un mensaje para el usuario. */
public interface ComandosLector {

    record Captura(String datos, int calidad) {}

    /** ¿Hay host y clave configurados? */
    boolean configurado();

    /** IP del lector con el que se habla. */
    String host();

    /** Crea el usuario en el lector o, si ya existe, le actualiza el nombre. */
    void guardarUsuario(String id, String nombre);

    /** Pone el lector a pedir el dedo y espera la lectura (unos 10 s). */
    Captura capturar(int dedo);

    /** Asigna la huella capturada al usuario y espera la confirmación del lector. */
    void guardarHuella(String id, int dedo, String datos);

    /** Saca al usuario del lector con todas sus huellas. */
    void borrarUsuario(String id);
}
