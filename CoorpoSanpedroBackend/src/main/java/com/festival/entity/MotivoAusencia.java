package com.festival.entity;

/** Por qué un trabajador no vino. Con OTRO, el detalle es obligatorio. */
public enum MotivoAusencia {
    INJUSTIFICADA("Falta injustificada"),
    INCAPACIDAD("Incapacidad médica"),
    PERMISO("Permiso"),
    VACACIONES("Vacaciones"),
    CALAMIDAD("Calamidad doméstica"),
    LICENCIA("Licencia"),
    OTRO("Otro");

    private final String etiqueta;

    MotivoAusencia(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }
}
