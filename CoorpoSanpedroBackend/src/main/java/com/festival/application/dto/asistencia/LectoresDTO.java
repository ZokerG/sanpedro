package com.festival.application.dto.asistencia;

import java.time.LocalDateTime;
import java.util.List;

/** Lectores registrados y el estado de la conexión en vivo del backend con el lector configurado. */
/** minutosEntreMarcaciones: huellas más seguidas que esto se toman como repetidas. */
public record LectoresDTO(Escucha escucha, List<LectorDTO> lectores, int minutosEntreMarcaciones) {
    /** estado: DESACTIVADA, SIN_CONFIGURAR, CONECTANDO, CONECTADO, DESCONECTADO, CLAVE_RECHAZADA. */
    public record Escucha(boolean habilitada, String host, String estado, LocalDateTime desde) {}
}
