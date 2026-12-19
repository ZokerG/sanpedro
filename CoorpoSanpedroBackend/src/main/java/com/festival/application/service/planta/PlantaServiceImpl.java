package com.festival.application.service.planta;

import com.festival.application.dto.planta.*;
import com.festival.application.usecase.planta.PlantaUseCase;
import com.festival.entity.Area;
import com.festival.entity.Planta;
import com.festival.entity.Turno;
import com.festival.infrastructure.persistence.repository.AreaRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import com.festival.infrastructure.persistence.repository.TurnoRepository;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PlantaServiceImpl implements PlantaUseCase {

    private final PlantaRepository plantaRepository;
    private final AreaRepository areaRepository;
    private final TurnoRepository turnoRepository;

    // ─── Plantas ────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<PlantaDTO> obtenerPlantas(boolean soloActivas) {
        List<Planta> plantas = soloActivas
                ? plantaRepository.findByActivaTrueOrderByNombreAsc()
                : plantaRepository.findAllByOrderByNombreAsc();
        return plantas.stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PlantaDTO obtenerPlanta(Long id) {
        return toDTO(buscarPlanta(id));
    }

    @Override
    @Transactional
    public PlantaDTO crearPlanta(PlantaRequestDTO dto) {
        String nombre = dto.nombre().trim();
        if (plantaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("Ya existe una planta con el nombre: " + nombre);
        }
        Planta planta = new Planta(nombre);
        aplicar(dto, planta);
        return toDTO(plantaRepository.save(planta));
    }

    @Override
    @Transactional
    public PlantaDTO actualizarPlanta(Long id, PlantaRequestDTO dto) {
        Planta planta = buscarPlanta(id);
        String nombre = dto.nombre().trim();
        if (!planta.getNombre().equalsIgnoreCase(nombre) && plantaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("Ya existe una planta con el nombre: " + nombre);
        }
        planta.setNombre(nombre);
        aplicar(dto, planta);
        return toDTO(plantaRepository.save(planta));
    }

    @Override
    @Transactional
    public void toggleActivaPlanta(Long id) {
        Planta planta = buscarPlanta(id);
        planta.setActiva(!planta.isActiva());
        plantaRepository.save(planta);
    }

    private void aplicar(PlantaRequestDTO dto, Planta planta) {
        if ((dto.latitud() == null) != (dto.longitud() == null)) {
            throw new IllegalArgumentException("Latitud y longitud deben indicarse juntas.");
        }
        planta.setDireccion(dto.direccion());
        planta.setLatitud(dto.latitud());
        planta.setLongitud(dto.longitud());
        if (dto.radioMetros() != null) planta.setRadioMetros(dto.radioMetros());
    }

    // ─── Áreas ──────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<AreaDTO> obtenerAreas(Long plantaId) {
        return areaRepository.findByPlantaIdOrderByNombreAsc(plantaId).stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional
    public AreaDTO crearArea(AreaRequestDTO dto) {
        Planta planta = buscarPlanta(dto.plantaId());
        String nombre = dto.nombre().trim();
        if (areaRepository.existsByPlantaIdAndNombreIgnoreCase(planta.getId(), nombre)) {
            throw new IllegalArgumentException("La planta ya tiene un área llamada: " + nombre);
        }
        return toDTO(areaRepository.save(new Area(nombre, planta)));
    }

    @Override
    @Transactional
    public AreaDTO actualizarArea(Long id, AreaRequestDTO dto) {
        Area area = areaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Área no encontrada con ID: " + id));
        Planta planta = buscarPlanta(dto.plantaId());
        String nombre = dto.nombre().trim();
        boolean cambia = !area.getNombre().equalsIgnoreCase(nombre) || !area.getPlanta().getId().equals(planta.getId());
        if (cambia && areaRepository.existsByPlantaIdAndNombreIgnoreCase(planta.getId(), nombre)) {
            throw new IllegalArgumentException("La planta ya tiene un área llamada: " + nombre);
        }
        area.setNombre(nombre);
        area.setPlanta(planta);
        return toDTO(areaRepository.save(area));
    }

    @Override
    @Transactional
    public void toggleActivaArea(Long id) {
        Area area = areaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Área no encontrada con ID: " + id));
        area.setActiva(!area.isActiva());
        areaRepository.save(area);
    }

    // ─── Turnos ─────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<TurnoDTO> obtenerTurnos(Long plantaId) {
        return turnoRepository.findByPlantaIdOrderByHoraInicioAsc(plantaId).stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional
    public TurnoDTO crearTurno(TurnoRequestDTO dto) {
        Planta planta = buscarPlanta(dto.plantaId());
        String nombre = dto.nombre().trim();
        if (turnoRepository.existsByPlantaIdAndNombreIgnoreCase(planta.getId(), nombre)) {
            throw new IllegalArgumentException("La planta ya tiene un turno llamado: " + nombre);
        }
        Turno turno = new Turno();
        aplicar(dto, turno, planta, nombre);
        return toDTO(turnoRepository.save(turno));
    }

    @Override
    @Transactional
    public TurnoDTO actualizarTurno(Long id, TurnoRequestDTO dto) {
        Turno turno = turnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado con ID: " + id));
        Planta planta = buscarPlanta(dto.plantaId());
        String nombre = dto.nombre().trim();
        boolean cambia = !turno.getNombre().equalsIgnoreCase(nombre) || !turno.getPlanta().getId().equals(planta.getId());
        if (cambia && turnoRepository.existsByPlantaIdAndNombreIgnoreCase(planta.getId(), nombre)) {
            throw new IllegalArgumentException("La planta ya tiene un turno llamado: " + nombre);
        }
        aplicar(dto, turno, planta, nombre);
        return toDTO(turnoRepository.save(turno));
    }

    @Override
    @Transactional
    public void toggleActivoTurno(Long id) {
        Turno turno = turnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado con ID: " + id));
        turno.setActivo(!turno.isActivo());
        turnoRepository.save(turno);
    }

    private void aplicar(TurnoRequestDTO dto, Turno turno, Planta planta, String nombre) {
        if (dto.horaInicio().equals(dto.horaFin())) {
            throw new IllegalArgumentException("La hora de inicio y la de fin no pueden ser iguales.");
        }
        turno.setNombre(nombre);
        turno.setHoraInicio(dto.horaInicio());
        turno.setHoraFin(dto.horaFin());
        if (dto.toleranciaMinutos() != null) turno.setToleranciaMinutos(dto.toleranciaMinutos());
        turno.setDiasLaborales(EnumSet.copyOf(dto.diasLaborales()));
        turno.setPlanta(planta);
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    private Planta buscarPlanta(Long id) {
        return plantaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada con ID: " + id));
    }

    private PlantaDTO toDTO(Planta p) {
        return new PlantaDTO(p.getId(), p.getNombre(), p.getDireccion(), p.getLatitud(), p.getLongitud(),
                p.getRadioMetros(), p.isActiva());
    }

    private AreaDTO toDTO(Area a) {
        return new AreaDTO(a.getId(), a.getNombre(), a.getPlanta().getId(), a.getPlanta().getNombre(), a.isActiva());
    }

    private TurnoDTO toDTO(Turno t) {
        return new TurnoDTO(t.getId(), t.getNombre(), t.getHoraInicio(), t.getHoraFin(), t.getToleranciaMinutos(),
                t.esNocturno(), t.getDiasLaborales().stream().sorted().toList(),
                t.getPlanta().getId(), t.getPlanta().getNombre(), t.isActivo());
    }
}
