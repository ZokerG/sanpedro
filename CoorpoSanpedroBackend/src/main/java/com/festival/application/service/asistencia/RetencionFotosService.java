package com.festival.application.service.asistencia;

import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.s3.S3StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Las fotos de las marcaciones se guardan 3 días para no llenar el bucket (y no guardar datos biométricos
 * más de lo necesario). Las pendientes de revisión se conservan hasta que un administrador las revise.
 * Las fotos de referencia del registro facial (biometria/) no se tocan.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RetencionFotosService {

    static final int DIAS_RETENCION = 3;
    static final Set<EstadoVerificacion> PENDIENTES_REVISION =
            EnumSet.of(EstadoVerificacion.PENDIENTE, EstadoVerificacion.REVISION, EstadoVerificacion.SIN_BIOMETRIA);
    private static final int LOTE = 200;

    private final MarcacionAsistenciaRepository marcacionRepository;
    private final S3StorageService s3StorageService;
    private final Clock clock;

    /** Devuelve cuántas fotos se borraron. Si el bucket falla, la ruta se conserva y se reintenta mañana. */
    @Transactional
    public int eliminarFotosVencidas() {
        LocalDateTime ahora = LocalDateTime.now(clock);
        LocalDateTime limite = ahora.minusDays(DIAS_RETENCION);
        int borradas = 0;
        int fallidas = 0;
        while (true) {
            List<MarcacionAsistencia> lote = marcacionRepository.fotosVencidas(
                    limite, PENDIENTES_REVISION, EstadoUbicacion.NO_VERIFICADA, PageRequest.of(0, LOTE));
            int enLote = 0;
            for (MarcacionAsistencia m : lote) {
                if (eliminar(m, ahora)) enLote++;
                else fallidas++;
            }
            borradas += enLote;
            // Las borradas salen de la consulta; si nada se pudo borrar, se para para no repetir el mismo lote
            if (lote.size() < LOTE || enLote == 0) break;
        }
        if (borradas > 0 || fallidas > 0) {
            log.info("Fotos de marcaciones eliminadas (más de {} días): {}, fallidas: {}", DIAS_RETENCION, borradas, fallidas);
        }
        return borradas;
    }

    private boolean eliminar(MarcacionAsistencia m, LocalDateTime ahora) {
        String ruta = m.getFotoRuta();
        try {
            s3StorageService.deleteFile(ruta);
        } catch (Exception e) {
            log.warn("No se pudo borrar la foto de la marcación {}: {}", m.getId(), e.getMessage());
            return false;
        }
        m.setFotoRuta(null);
        m.setFotoEliminadaEn(ahora);
        Asistencia a = m.getAsistencia();
        if (a != null) {
            if (Objects.equals(a.getFotoEntradaRuta(), ruta)) a.setFotoEntradaRuta(null);
            if (Objects.equals(a.getFotoSalidaRuta(), ruta)) a.setFotoSalidaRuta(null);
        }
        return true;
    }
}
