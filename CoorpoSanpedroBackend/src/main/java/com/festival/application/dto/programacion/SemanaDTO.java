package com.festival.application.dto.programacion;

import java.time.LocalDate;
import java.util.List;

/** Semana de programación: una fila por trabajador con sus 7 días (lunes a domingo). */
public record SemanaDTO(LocalDate lunes, List<Fila> filas) {

    public record Fila(Long personalId, String nombre, String documento, String cargo, String area,
                       Long plantaFijaId, String plantaFija, boolean pendienteDeAviso, boolean tieneCorreo,
                       List<Celda> dias) {}

    /** {@code asignada=false}: el trabajador está en su planta fija ese día. */
    public record Celda(LocalDate fecha, Long asignacionId, Long plantaId, String planta, Long turnoId, String turno,
                        String horario, String nota, boolean asignada, boolean quitada, boolean ausencia,
                        boolean editable) {}

    /** Vista por planta: quién está un día en una planta. */
    public record PlantaDia(LocalDate fecha, List<Persona> personas) {}

    public record Persona(Long personalId, String nombre, String turno, String horario, boolean asignada) {}
}
