package com.festival.application.dto.asistencia;

import com.festival.entity.ResultadoMarcacionLector;

import java.time.LocalDateTime;

public record MarcacionLectorDTO(Long id, LocalDateTime fechaHora, String lector, String cedula, Long personalId,
                                 String trabajador, String metodo, ResultadoMarcacionLector resultado, String nota,
                                 Long asistenciaId) {}
