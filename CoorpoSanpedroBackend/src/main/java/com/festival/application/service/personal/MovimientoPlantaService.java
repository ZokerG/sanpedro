package com.festival.application.service.personal;

import com.festival.application.dto.personal.MoverPlantaRequestDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Rotación del personal: un trabajador está en una sola planta a la vez y se puede mover a otra.
 * Los registros de asistencia guardan su propia planta, así que el historial no cambia.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MovimientoPlantaService {

    private final PersonalRepository personalRepository;
    private final PlantaRepository plantaRepository;
    private final AreaRepository areaRepository;
    private final TurnoRepository turnoRepository;
    private final AsistenciaRepository asistenciaRepository;

    /** Mueve todos o ninguno: si alguno tiene una entrada abierta, no se mueve nadie. */
    @Transactional
    public int moverDePlanta(MoverPlantaRequestDTO dto, Usuario admin) {
        Planta planta = plantaRepository.findById(dto.plantaId())
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada con ID: " + dto.plantaId()));
        if (!planta.isActiva()) {
            throw new IllegalArgumentException("La planta " + planta.getNombre() + " está inactiva.");
        }
        Area area = areaRepository.findById(dto.areaId())
                .orElseThrow(() -> new ResourceNotFoundException("Área no encontrada con ID: " + dto.areaId()));
        if (area.getPlanta() == null || !area.getPlanta().getId().equals(planta.getId())) {
            throw new IllegalArgumentException("El área no pertenece a la planta.");
        }
        Turno turno = null;
        if (dto.turnoId() != null) {
            turno = turnoRepository.findById(dto.turnoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado con ID: " + dto.turnoId()));
            if (turno.getPlanta() == null || !turno.getPlanta().getId().equals(planta.getId())) {
                throw new IllegalArgumentException("El turno no pertenece a la planta.");
            }
        }

        List<Long> ids = dto.personalIds().stream().distinct().toList();
        List<Personal> personal = personalRepository.findAllById(ids);
        if (personal.size() != ids.size()) {
            throw new ResourceNotFoundException("Alguno de los trabajadores no existe.");
        }
        for (Personal p : personal) {
            asistenciaRepository.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(p.getId(), EstadoAsistencia.FINALIZADO)
                    .ifPresent(a -> {
                        throw new IllegalStateException("No se puede mover a " + p.getNombreCompleto()
                                + ": tiene una entrada abierta en " + a.getPlanta().getNombre()
                                + ". Marca su salida primero.");
                    });
        }
        for (Personal p : personal) {
            p.setPlanta(planta);
            p.setArea(area);
            p.setTurno(turno);
        }
        personalRepository.saveAll(personal);
        log.info("Personal movido de planta: ids={}, a planta={}, área={}, turno={}, por usuario={}",
                ids, planta.getId(), area.getId(), turno != null ? turno.getId() : null, admin.getId());
        return personal.size();
    }
}
