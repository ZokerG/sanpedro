package com.festival.application.service.nomina.calculo;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record DetalleDia(LocalDate fecha, LocalDateTime entrada, LocalDateTime salida, Minutos minutos) {}
