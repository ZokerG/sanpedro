package com.festival.application.usecase.planta;

import com.festival.application.dto.planta.*;

import java.util.List;

/** Catálogos de operación: plantas, sus áreas y sus turnos. */
public interface PlantaUseCase {
    List<PlantaDTO> obtenerPlantas(boolean soloActivas);
    PlantaDTO obtenerPlanta(Long id);
    PlantaDTO crearPlanta(PlantaRequestDTO dto);
    PlantaDTO actualizarPlanta(Long id, PlantaRequestDTO dto);
    void toggleActivaPlanta(Long id);

    List<AreaDTO> obtenerAreas(Long plantaId);
    AreaDTO crearArea(AreaRequestDTO dto);
    AreaDTO actualizarArea(Long id, AreaRequestDTO dto);
    void toggleActivaArea(Long id);

    List<TurnoDTO> obtenerTurnos(Long plantaId);
    TurnoDTO crearTurno(TurnoRequestDTO dto);
    TurnoDTO actualizarTurno(Long id, TurnoRequestDTO dto);
    void toggleActivoTurno(Long id);
}
