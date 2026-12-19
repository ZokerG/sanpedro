package com.festival.application.service.programacion;

import com.festival.entity.Asignacion;
import com.festival.entity.Personal;
import com.festival.entity.Turno;
import com.festival.infrastructure.correo.CorreoItinerario;
import com.festival.infrastructure.persistence.repository.AsignacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Acceso a datos del envío de itinerarios en transacciones cortas: se lee todo antes de enviar y cada trabajador se
 * marca como avisado en su propia transacción, así los correos (lentos) no retienen la base de datos.
 */
@Service
public class ItinerarioDatos {

    /** Lo necesario para avisar a un trabajador, ya leído de la base. */
    public record Aviso(Long personalId, String nombre, String email, String primerNombre,
                        List<CorreoItinerario.Dia> dias, List<Long> asignaciones) {}

    private final AsignacionRepository asignaciones;
    private final ProgramacionService programacion;

    public ItinerarioDatos(AsignacionRepository asignaciones, ProgramacionService programacion) {
        this.asignaciones = asignaciones;
        this.programacion = programacion;
    }

    /** Trabajadores con cambios sin avisar en la semana (usuarios inactivos excluidos). */
    @Transactional(readOnly = true)
    public List<Aviso> pendientes(LocalDate lunes) {
        Map<Long, List<Asignacion>> porPersona = new LinkedHashMap<>();
        for (Asignacion a : asignaciones.findByFechaBetween(lunes, lunes.plusDays(6))) {
            porPersona.computeIfAbsent(a.getPersonal().getId(), k -> new ArrayList<>()).add(a);
        }
        List<Aviso> r = new ArrayList<>();
        for (List<Asignacion> suyas : porPersona.values()) {
            if (suyas.stream().noneMatch(programacion::pendienteDeAviso)) continue;
            Personal p = suyas.get(0).getPersonal();
            if (p.getUsuario() != null && !p.getUsuario().isActivo()) continue;
            String email = p.getEmail() == null || p.getEmail().isBlank() ? null : p.getEmail().strip();
            r.add(new Aviso(p.getId(), p.getNombreCompleto(), email, p.getPrimerNombre(), dias(p, lunes, suyas),
                    suyas.stream().map(Asignacion::getId).toList()));
        }
        return r;
    }

    /** Marca como avisadas las asignaciones de un trabajador y borra las quitadas que ya se le avisaron. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void marcarAvisados(List<Long> ids, LocalDateTime ahora) {
        for (Asignacion a : asignaciones.findAllById(ids)) {
            if (a.isQuitada()) {
                asignaciones.delete(a);
            } else {
                a.setNotificadaEn(ahora);
                asignaciones.save(a);
            }
        }
    }

    private List<CorreoItinerario.Dia> dias(Personal p, LocalDate lunes, List<Asignacion> suyas) {
        Map<LocalDate, Asignacion> porFecha = new HashMap<>();
        suyas.forEach(a -> porFecha.put(a.getFecha(), a));
        ProgramacionService.PlantaDelDia fija = ProgramacionService.fija(p);
        String plantaFija = fija.planta() != null ? fija.planta().getNombre() : null;
        List<CorreoItinerario.Dia> r = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate f = lunes.plusDays(i);
            Asignacion a = porFecha.get(f);
            if (a != null && !a.isQuitada()) {
                ProgramacionService.PlantaDelDia d = ProgramacionService.deAsignacion(a);
                r.add(new CorreoItinerario.Dia(f, d.planta().getNombre(), d.planta().getDireccion(),
                        d.turno() != null ? d.turno().getNombre() : null, SemanaProgramacionService.horario(d.turno()),
                        a.getNota(), true, programacion.pendienteDeAviso(a), false, plantaFija));
            } else {
                Turno t = fija.turno() != null && fija.turno().seTrabaja(f.getDayOfWeek()) ? fija.turno() : null;
                boolean quitada = a != null;
                r.add(new CorreoItinerario.Dia(f, quitada ? a.getPlanta().getNombre() : plantaFija, null,
                        t != null ? t.getNombre() : null, SemanaProgramacionService.horario(t), null,
                        false, quitada, quitada, plantaFija));
            }
        }
        return r;
    }
}
