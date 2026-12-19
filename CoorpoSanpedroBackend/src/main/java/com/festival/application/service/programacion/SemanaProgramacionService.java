package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.SemanaDTO;
import com.festival.entity.Asignacion;
import com.festival.entity.Ausencia;
import com.festival.entity.Personal;
import com.festival.entity.Turno;
import com.festival.infrastructure.persistence.repository.AsignacionRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Lecturas de la pantalla de Programación: semana por trabajadores, vista por planta y próximos días. */
@Service
@Transactional(readOnly = true)
public class SemanaProgramacionService {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final ProgramacionService programacion;
    private final AsignacionRepository asignaciones;
    private final PersonalRepository personal;
    private final AusenciaRepository ausencias;

    public SemanaProgramacionService(ProgramacionService programacion, AsignacionRepository asignaciones,
                                     PersonalRepository personal, AusenciaRepository ausencias) {
        this.programacion = programacion;
        this.asignaciones = asignaciones;
        this.personal = personal;
        this.ausencias = ausencias;
    }

    public SemanaDTO semana(LocalDate lunes, Long plantaId, Long areaId, Long cargoId, String q) {
        exigirLunes(lunes);
        LocalDate domingo = lunes.plusDays(6);
        LocalDate hoy = programacion.hoy();
        String texto = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Personal> lista = activos().stream()
                .filter(p -> plantaId == null || (p.getPlanta() != null && p.getPlanta().getId().equals(plantaId)))
                .filter(p -> areaId == null || (p.getArea() != null && p.getArea().getId().equals(areaId)))
                .filter(p -> cargoId == null || (p.getCargo() != null && p.getCargo().getId().equals(cargoId)))
                .filter(p -> texto.isEmpty() || p.getNombreCompleto().toLowerCase(Locale.ROOT).contains(texto)
                        || (p.getNumeroDocumento() != null && p.getNumeroDocumento().contains(texto)))
                .sorted(Comparator.comparing(Personal::getNombreCompleto))
                .toList();

        Map<Long, Map<LocalDate, Asignacion>> porPersona = new HashMap<>();
        for (Asignacion a : asignaciones.findByFechaBetween(lunes, domingo)) {
            porPersona.computeIfAbsent(a.getPersonal().getId(), k -> new HashMap<>()).put(a.getFecha(), a);
        }
        Set<String> conAusencia = ausencias.buscarEnRango(lunes, domingo, null).stream()
                .map(au -> clave(au.getPersonal().getId(), au.getFecha()))
                .collect(Collectors.toSet());

        List<SemanaDTO.Fila> filas = new ArrayList<>();
        for (Personal p : lista) {
            Map<LocalDate, Asignacion> suyas = porPersona.getOrDefault(p.getId(), Map.of());
            List<SemanaDTO.Celda> dias = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                LocalDate f = lunes.plusDays(i);
                dias.add(celda(p, f, suyas.get(f), conAusencia.contains(clave(p.getId(), f)), !f.isBefore(hoy)));
            }
            boolean pendiente = suyas.values().stream().anyMatch(programacion::pendienteDeAviso);
            filas.add(new SemanaDTO.Fila(p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                    p.getCargo() != null ? p.getCargo().getNombre() : null,
                    p.getArea() != null ? p.getArea().getNombre() : null,
                    p.getPlanta() != null ? p.getPlanta().getId() : null,
                    p.getPlanta() != null ? p.getPlanta().getNombre() : null,
                    pendiente, p.getEmail() != null && !p.getEmail().isBlank(), dias));
        }
        return new SemanaDTO(lunes, filas);
    }

    public List<SemanaDTO.PlantaDia> vistaPlanta(Long plantaId, LocalDate lunes) {
        exigirLunes(lunes);
        List<Personal> lista = activos();
        List<SemanaDTO.PlantaDia> r = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate f = lunes.plusDays(i);
            Map<Long, ProgramacionService.PlantaDelDia> delDia = programacion.plantasDelDia(lista, f);
            List<SemanaDTO.Persona> personas = lista.stream()
                    .filter(p -> {
                        ProgramacionService.PlantaDelDia d = delDia.get(p.getId());
                        return d.planta() != null && d.planta().getId().equals(plantaId);
                    })
                    .sorted(Comparator.comparing(Personal::getNombreCompleto))
                    .map(p -> {
                        ProgramacionService.PlantaDelDia d = delDia.get(p.getId());
                        return new SemanaDTO.Persona(p.getId(), p.getNombreCompleto(),
                                d.turno() != null ? d.turno().getNombre() : null, horario(d.turno()), d.asignada());
                    })
                    .toList();
            r.add(new SemanaDTO.PlantaDia(f, personas));
        }
        return r;
    }

    /** Días asignados (no quitados) de un trabajador entre hoy y los próximos 13 días. */
    public List<SemanaDTO.Celda> proximas(Long personalId) {
        LocalDate hoy = programacion.hoy();
        return asignaciones.findByPersonalIdAndFechaBetween(personalId, hoy, hoy.plusDays(13)).stream()
                .filter(a -> !a.isQuitada())
                .sorted(Comparator.comparing(Asignacion::getFecha))
                .map(a -> celda(a.getPersonal(), a.getFecha(), a, false, true))
                .toList();
    }

    private SemanaDTO.Celda celda(Personal p, LocalDate f, Asignacion a, boolean ausencia, boolean editable) {
        if (a != null && !a.isQuitada()) {
            ProgramacionService.PlantaDelDia d = ProgramacionService.deAsignacion(a);
            return new SemanaDTO.Celda(f, a.getId(), d.planta().getId(), d.planta().getNombre(),
                    d.turno() != null ? d.turno().getId() : null, d.turno() != null ? d.turno().getNombre() : null,
                    horario(d.turno()), a.getNota(), true, false, ausencia, editable);
        }
        ProgramacionService.PlantaDelDia d = ProgramacionService.fija(p);
        Turno t = d.turno() != null && d.turno().seTrabaja(f.getDayOfWeek()) ? d.turno() : null;
        return new SemanaDTO.Celda(f, a != null ? a.getId() : null,
                d.planta() != null ? d.planta().getId() : null, d.planta() != null ? d.planta().getNombre() : null,
                t != null ? t.getId() : null, t != null ? t.getNombre() : null, horario(t),
                null, false, a != null, ausencia, editable);
    }

    public static String horario(Turno t) {
        if (t == null || t.getHoraInicio() == null || t.getHoraFin() == null) return null;
        return t.getHoraInicio().format(HH_MM) + "–" + t.getHoraFin().format(HH_MM);
    }

    private List<Personal> activos() {
        return personal.findAll().stream().filter(p -> p.getUsuario() == null || p.getUsuario().isActivo()).toList();
    }

    private static String clave(Long personalId, LocalDate f) {
        return personalId + "|" + f;
    }

    private static void exigirLunes(LocalDate lunes) {
        if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("La semana debe empezar en lunes.");
        }
    }
}
