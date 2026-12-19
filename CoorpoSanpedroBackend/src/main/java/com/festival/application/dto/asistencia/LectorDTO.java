package com.festival.application.dto.asistencia;

import java.time.LocalDateTime;

public record LectorDTO(Long id, String nombre, String host, Long plantaId, String plantaNombre, boolean activo,
                        LocalDateTime ultimoEvento, Long ultimoSerial) {}
