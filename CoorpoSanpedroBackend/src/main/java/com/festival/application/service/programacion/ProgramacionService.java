package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.AsignarRequestDTO;
import com.festival.entity.Asignacion;
import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.entity.Turno;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import com.festival.infrastructure.persistence.repository.AsignacionRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import com.festival.infrastructure.persistence.repository.TurnoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Programación de asignaciones por planta. {@link #plantaDelDia} es la única fuente de verdad de dónde trabaja
 * alguien una fecha: la asignación de ese día o, sin ella, su planta y turno fijos.
 */
@Slf4j
@Service
public class ProgramacionService {

    static final String DIA_PASADO = "No se puede cambiar la programación de días pasados.";

    /** Planta y turno efectivos de un día. {@code turno} puede ser null (sin turno o turno desactivado). */
    public record PlantaDelDia(Planta planta, Turno turno, boolean asignada) {}

    private final AsignacionRepository asignaciones;
    private final PersonalRepository personal;
    private final PlantaRepository plantas;
    private final TurnoRepository turnos;
    private final Clock clock;

    public ProgramacionService(AsignacionRepository asignaciones, PersonalRepository personal, PlantaRepository plantas,
                               TurnoRepository turnos, Clock clock) {
        this.asignaciones = asignaciones;
        this.personal = personal;
        this.plantas = plantas;
        this.turnos = turnos;
        this.clock = clock;
    }

    public LocalDate hoy() {
        return LocalDate.now(clock);
    }

    public LocalDateTime ahora() {
        return LocalDateTime.now(clock);
    }

    @Transactional(readOnly = true)
    public PlantaDelDia plantaDelDia(Personal p, LocalDate fecha) {
        return asignaciones.findByPersonalIdAndFecha(p.getId(), fecha)
                .filter(a -> !a.isQuitada())
                .map(ProgramacionService::deAsignacion)
                .orElseGet(() -> fija(p));
    }

    /**
     * Planta y turno que aplican a una marcación a esa hora: la programación del día o, poco después de medianoche, la
     * de ayer si su turno asignado cruza la medianoche y aún no ha terminado (entradas tarde de turnos nocturnos).
     */
    @Transactional(readOnly = true)
    public PlantaDelDia plantaDeLaMarca(Personal p, LocalDateTime cuando) {
        PlantaDelDia ayer = plantaDelDia(p, cuando.toLocalDate().minusDays(1));
        Turno t = ayer.turno();
        if (ayer.asignada() && t != null && t.getHoraInicio() != null && t.getHoraFin() != null
                && !t.getHoraFin().isAfter(t.getHoraInicio()) && cuando.toLocalTime().isBefore(t.getHoraFin())) {
            return ayer;
        }
        return plantaDelDia(p, cuando.toLocalDate());
    }

    /** Lo mismo que {@link #plantaDelDia} para varios trabajadores con una sola consulta. */
    @Transactional(readOnly = true)
    public Map<Long, PlantaDelDia> plantasDelDia(List<Personal> lista, LocalDate fecha) {
        Map<Long, Asignacion> delDia = new HashMap<>();
        for (Asignacion a : asignaciones.findByFechaBetween(fecha, fecha)) {
            if (!a.isQuitada()) delDia.put(a.getPersonal().getId(), a);
        }
        Map<Long, PlantaDelDia> r = new HashMap<>();
        for (Personal p : lista) {
            Asignacion a = delDia.get(p.getId());
            r.put(p.getId(), a != null ? deAsignacion(a) : fija(p));
        }
        return r;
    }

    /**
     * Quiénes trabajan en una planta una fecha: sus fijos que ese día no están asignados a otra planta, más los
     * asignados a ella. Sin repetidos.
     */
    @Transactional(readOnly = true)
    public List<Personal> trabajadoresDelDia(Long plantaId, LocalDate fecha) {
        Map<Long, Asignacion> delDia = new HashMap<>();
        for (Asignacion a : asignaciones.findByFechaBetween(fecha, fecha)) {
            if (!a.isQuitada()) delDia.put(a.getPersonal().getId(), a);
        }
        Map<Long, Personal> r = new LinkedHashMap<>();
        for (Personal p : personal.findByPlantaId(plantaId)) {
            Asignacion a = delDia.get(p.getId());
            if (a == null || a.getPlanta().getId().equals(plantaId)) r.put(p.getId(), p);
        }
        for (Asignacion a : delDia.values()) {
            if (a.getPlanta().getId().equals(plantaId)) r.putIfAbsent(a.getPersonal().getId(), a.getPersonal());
        }
        return new ArrayList<>(r.values());
    }

    static PlantaDelDia deAsignacion(Asignacion a) {
        Turno t = a.getTurno() != null && a.getTurno().isActivo() ? a.getTurno() : null;
        return new PlantaDelDia(a.getPlanta(), t, true);
    }

    static PlantaDelDia fija(Personal p) {
        Turno t = p.getTurno() != null && p.getTurno().isActivo() ? p.getTurno() : null;
        return new PlantaDelDia(p.getPlanta(), t, false);
    }

    /** El turno fijo si va a su misma planta; si no, el primer turno activo de la planta destino. */
    public Turno turnoSugerido(Personal p, Planta destino) {
        if (p.getPlanta() != null && p.getPlanta().getId().equals(destino.getId())
                && p.getTurno() != null && p.getTurno().isActivo()) {
            return p.getTurno();
        }
        return turnos.findByPlantaIdOrderByHoraInicioAsc(destino.getId()).stream()
                .filter(Turno::isActivo).findFirst().orElse(null);
    }

    /** Id del turno sugerido para llevar a un trabajador a una planta (null si la planta no tiene turnos activos). */
    @Transactional(readOnly = true)
    public Long turnoSugeridoId(Long personalId, Long plantaId) {
        Personal p = personal.findById(personalId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado."));
        Planta planta = plantas.findById(plantaId)
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada."));
        Turno t = turnoSugerido(p, planta);
        return t != null ? t.getId() : null;
    }

    @Transactional
    public List<Asignacion> asignar(AsignarRequestDTO dto, String usuario) {
        exigirFuturas(dto.fechas());
        Personal p = personal.findById(dto.personalId())
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado."));
        Planta planta = plantas.findById(dto.plantaId())
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada."));
        Turno turno;
        if (dto.turnoId() != null) {
            turno = turnos.findById(dto.turnoId()).orElseThrow(() -> new ResourceNotFoundException("Turno no encontrado."));
            if (turno.getPlanta() == null || !turno.getPlanta().getId().equals(planta.getId())) {
                throw new IllegalArgumentException("El turno " + turno.getNombre() + " no pertenece a " + planta.getNombre() + ".");
            }
        } else {
            turno = turnoSugerido(p, planta);
        }
        String nota = dto.nota() == null || dto.nota().isBlank() ? null : dto.nota().trim();
        LocalDateTime ahora = LocalDateTime.now(clock);
        List<Asignacion> r = new ArrayList<>();
        for (LocalDate fecha : new TreeSet<>(dto.fechas())) {
            Asignacion a = asignaciones.findByPersonalIdAndFecha(p.getId(), fecha).orElseGet(() -> {
                Asignacion n = new Asignacion();
                n.setPersonal(p);
                n.setFecha(fecha);
                return n;
            });
            a.setPlanta(planta);
            a.setTurno(turno);
            a.setNota(nota);
            a.setQuitada(false);
            a.setActualizadaPor(usuario);
            a.setActualizadaEn(ahora);
            r.add(asignaciones.save(a));
        }
        log.info("Programación: trabajador {} asignado a planta {} en {} fecha(s)", p.getId(), planta.getId(), r.size());
        return r;
    }

    @Transactional
    public void quitar(Long personalId, List<LocalDate> fechas, String usuario) {
        exigirFuturas(fechas);
        LocalDateTime ahora = LocalDateTime.now(clock);
        int n = 0;
        for (LocalDate fecha : fechas) {
            Optional<Asignacion> a = asignaciones.findByPersonalIdAndFecha(personalId, fecha);
            if (a.isEmpty() || a.get().isQuitada()) continue;
            Asignacion x = a.get();
            if (x.getNotificadaEn() == null) {
                asignaciones.delete(x);
            } else {
                x.setQuitada(true);
                x.setActualizadaPor(usuario);
                x.setActualizadaEn(ahora);
                asignaciones.save(x);
            }
            n++;
        }
        log.info("Programación: trabajador {} sin asignación en {} fecha(s)", personalId, n);
    }

    /** Copia la semana anterior a la del {@code lunes}, solo en celdas vacías y no pasadas. */
    @Transactional
    public int copiarSemanaAnterior(LocalDate lunes, String usuario) {
        LocalDate hoy = hoy();
        LocalDateTime ahora = LocalDateTime.now(clock);
        int creadas = 0;
        for (Asignacion origen : asignaciones.findByFechaBetween(lunes.minusDays(7), lunes.minusDays(1))) {
            if (origen.isQuitada()) continue;
            LocalDate destino = origen.getFecha().plusDays(7);
            if (destino.isBefore(hoy)) continue;
            Optional<Asignacion> ya = asignaciones.findByPersonalIdAndFecha(origen.getPersonal().getId(), destino);
            if (ya.isPresent() && !ya.get().isQuitada()) continue;
            Asignacion a = ya.orElseGet(Asignacion::new);
            a.setPersonal(origen.getPersonal());
            a.setFecha(destino);
            a.setPlanta(origen.getPlanta());
            a.setTurno(origen.getTurno());
            a.setNota(origen.getNota());
            a.setQuitada(false);
            a.setActualizadaPor(usuario);
            a.setActualizadaEn(ahora);
            asignaciones.save(a);
            creadas++;
        }
        log.info("Programación: semana del {} copiada de la anterior, {} asignación(es) creadas", lunes, creadas);
        return creadas;
    }

    public boolean pendienteDeAviso(Asignacion a) {
        return a.getNotificadaEn() == null || a.getActualizadaEn().isAfter(a.getNotificadaEn());
    }

    private void exigirFuturas(Collection<LocalDate> fechas) {
        LocalDate hoy = hoy();
        if (fechas.stream().anyMatch(f -> f.isBefore(hoy))) throw new IllegalArgumentException(DIA_PASADO);
    }
}
