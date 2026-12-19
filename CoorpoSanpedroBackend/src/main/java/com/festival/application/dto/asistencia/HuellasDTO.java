package com.festival.application.dto.asistencia;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Huellas de un trabajador en el lector. disponible=false trae en motivo por qué no se puede registrar
 * (sin autorización, sin lector, sin documento…).
 */
public record HuellasDTO(boolean disponible, String motivo, String lector, String autorizacion, List<Dedo> dedos) {
    public record Dedo(int dedo, String nombre, boolean registrado, Integer calidad, LocalDateTime fecha) {}
}
