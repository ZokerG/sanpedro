package com.festival.application.dto.finanzas;

import com.festival.entity.FormaPago;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record CobroDTO(Long id, Long contratoId, LocalDate fecha, BigDecimal valor, FormaPago formaPago, String referencia,
                       String comprobanteUrl, String registradoPor, LocalDateTime registradoEn, boolean eliminado) {}
