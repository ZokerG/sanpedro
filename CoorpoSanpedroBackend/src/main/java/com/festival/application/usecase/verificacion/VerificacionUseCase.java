package com.festival.application.usecase.verificacion;

import com.festival.application.dto.verificacion.MarcacionRevisionDTO;
import com.festival.application.dto.verificacion.ResultadoVerificacion;
import com.festival.application.dto.verificacion.ResumenVerificacionDTO;
import com.festival.application.dto.verificacion.RevisionRequestDTO;
import com.festival.entity.EstadoVerificacion;
import com.festival.entity.Personal;
import com.festival.entity.Usuario;

import java.util.List;

public interface VerificacionUseCase {
    /**
     * Compara la foto en el momento de marcar.
     * Si el rostro no coincide lanza IllegalArgumentException (la marcación se rechaza y se repite la foto).
     * Si AWS no responde o está mal configurado devuelve PENDIENTE: se reintenta en segundo plano.
     */
    ResultadoVerificacion verificarAlMarcar(Personal personal, byte[] foto);

    /** Compara un lote de marcaciones pendientes. Devuelve cuántas se resolvieron. */
    int procesarPendientes();

    ResumenVerificacionDTO resumen();

    /** Marcaciones con la ubicación sin verificar que nadie ha revisado. */

    List<MarcacionRevisionDTO> listarUbicacionNoVerificada(Long plantaId);


    List<MarcacionRevisionDTO> listar(EstadoVerificacion estado, Long plantaId);

    MarcacionRevisionDTO revisar(Long marcacionId, RevisionRequestDTO dto, Usuario administrador);
}
