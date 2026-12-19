package com.festival.application.dto.programacion;

import java.time.LocalDate;

/** Registro de servicios: lo asignado a un trabajador un día frente a lo que marcó. */
public record ServicioDTO(LocalDate fecha, Long personalId, String trabajador, String plantaAsignada, String turno,
                          EstadoServicio estado, String plantaMarcada, int minutosTrabajados) {

    public enum EstadoServicio { CUMPLIDO, NO_ASISTIO, OTRA_PLANTA, PENDIENTE }
}
