package com.festival.application.service.nomina.calculo;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Una jornada cerrada de la asistencia. */
public record DiaTrabajado(LocalDate fecha, LocalDateTime entrada, LocalDateTime salida, LocalDateTime inicioDescanso,
                           int minutosDescanso, int minutosExtra) {}
