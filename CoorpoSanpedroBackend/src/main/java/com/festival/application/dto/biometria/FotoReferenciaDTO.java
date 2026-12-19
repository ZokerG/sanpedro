package com.festival.application.dto.biometria;

import java.time.LocalDateTime;

public record FotoReferenciaDTO(Long id, String url, LocalDateTime fecha, String registradaPor) {}
