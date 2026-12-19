package com.festival.application.usecase.asistencia;

import com.festival.application.dto.asistencia.AusenciaDTO;
import com.festival.application.dto.asistencia.AusenciaRequestDTO;
import com.festival.entity.Usuario;

public interface AusenciaUseCase {

    /** La encargada registra que el trabajador no vino hoy. */
    AusenciaDTO registrar(Usuario encargada, Long personalId, AusenciaRequestDTO dto);

    /** La encargada quita la ausencia de hoy (se equivocó o el trabajador llegó). */
    void quitarHoy(Usuario encargada, Long plantaId, Long personalId);

    /** Un administrador quita cualquier ausencia. */
    void quitarComoAdmin(Long ausenciaId, Usuario admin);
}
