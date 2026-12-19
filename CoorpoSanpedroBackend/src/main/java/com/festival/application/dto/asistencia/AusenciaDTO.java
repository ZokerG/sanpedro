package com.festival.application.dto.asistencia;

import com.festival.entity.Ausencia;
import com.festival.entity.MotivoAusencia;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AusenciaDTO(
        Long id,
        Long personalId,
        String nombrePersonal,
        String documento,
        String plantaNombre,
        LocalDate fecha,
        MotivoAusencia motivo,
        String motivoEtiqueta,
        String detalle,
        String registradaPor,
        LocalDateTime registradaEn
) {
    public static AusenciaDTO de(Ausencia a) {
        return new AusenciaDTO(a.getId(), a.getPersonal().getId(), a.getPersonal().getNombreCompleto(),
                a.getPersonal().getNumeroDocumento(), a.getPlanta().getNombre(), a.getFecha(), a.getMotivo(),
                a.getMotivo().etiqueta(), a.getDetalle(), a.getRegistradaPor(), a.getRegistradaEn());
    }
}
