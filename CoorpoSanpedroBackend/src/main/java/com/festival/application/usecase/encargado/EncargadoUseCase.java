package com.festival.application.usecase.encargado;

import com.festival.application.dto.encargado.EncargadoDTO;
import com.festival.application.dto.encargado.EncargadoRequestDTO;

import java.util.List;

/** Encargadas de planta: usuarios de la app que registran la asistencia. */
public interface EncargadoUseCase {
    List<EncargadoDTO> obtenerTodos(Long plantaId);
    EncargadoDTO crear(EncargadoRequestDTO dto);
    EncargadoDTO actualizar(Long id, EncargadoRequestDTO dto);
    void toggleActivo(Long id);
    void asignarPassword(Long id, String password);
}
