package com.festival.application.dto.verificacion;

import com.festival.entity.EstadoUbicacion;
import com.festival.entity.EstadoVerificacion;
import com.festival.entity.TipoMarcacion;

import java.time.LocalDateTime;
import java.util.List;

/** Una marcación con su foto y las fotos de referencia del trabajador, para revisarla. */
public record MarcacionRevisionDTO(
        Long id,
        Long asistenciaId,
        Long personalId,
        String nombrePersonal,
        String documento,
        String plantaNombre,
        TipoMarcacion tipo,
        LocalDateTime fechaHora,
        String registradoPor,
        /** Enlaces temporales (60 min). */
        String fotoUrl,
        List<String> fotosReferenciaUrls,
        EstadoVerificacion estado,
        Double similitud,
        String motivo,
        String revisadoPor,
        LocalDateTime revisadoEn,
        String notaRevision,
        Boolean revisionAprobada,
        /** Ubicación del celular al marcar; null si la marcación es anterior a la validación. */
        EstadoUbicacion estadoUbicacion,
        Integer distanciaMetros,
        Double precisionMetros,
        String motivoUbicacion,
        Double latitud,
        Double longitud
) {}
