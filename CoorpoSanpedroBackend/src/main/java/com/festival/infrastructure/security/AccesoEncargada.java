package com.festival.infrastructure.security;

import com.festival.application.service.programacion.ProgramacionService;
import com.festival.entity.Asistencia;
import com.festival.entity.EstadoAsistencia;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import java.time.LocalDateTime;
import java.util.Optional;

import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;

/** Reglas de acceso de la encargada de planta: solo opera sobre sus plantas y su gente. */
@Component
@RequiredArgsConstructor
public class AccesoEncargada {

    private final PlantaRepository plantaRepository;
    private final PersonalRepository personalRepository;
    private final ProgramacionService programacion;
    private final AsistenciaRepository asistenciaRepository;

    /**
     * Planta elegida por la encargada: debe estar asignada a ella y activa.
     * Se consulta en la base (el usuario de la sesión viene del filtro JWT, sin sus plantas cargadas).
     */
    public Planta plantaAsignada(Usuario encargada, Long plantaId) {
        exigirEncargada(encargada);
        if (plantaId == null) {
            throw new IllegalArgumentException("Falta la planta.");
        }
        return plantaRepository.findAsignada(encargada.getId(), plantaId)
                .filter(Planta::isActiva)
                .orElseThrow(() -> new AccessDeniedException("No tienes acceso a esta planta."));
    }

    /** Plantas activas a cargo de la encargada, por nombre. */
    public List<Planta> plantasDe(Usuario encargada) {
        exigirEncargada(encargada);
        return plantaRepository.findAsignadasActivas(encargada.getId());
    }

    private static void exigirEncargada(Usuario usuario) {
        if (usuario.getRol() == null || !Roles.ENCARGADO_PLANTA.equals(usuario.getRol().getNombre())) {
            throw new AccessDeniedException("Solo las encargadas de planta pueden hacer esta operación.");
        }
    }

    /**
     * Trabajador sobre el que opera la encargada. Con {@code plantaId} se exige que sea de esa planta;
     * sin él (marcaciones guardadas por la versión anterior de la app) se usa la planta del trabajador,
     * que igual debe estar asignada a la encargada.
     */
    public Personal trabajadorDeEncargada(Usuario encargada, Long plantaId, Long personalId) {
        return trabajadorDeEncargada(encargada, plantaId, personalId, programacion.ahora());
    }

    /** Igual, pero con la programación vigente a la hora de la marcación (capturas sin señal, turnos nocturnos). */
    public Personal trabajadorDeEncargada(Usuario encargada, Long plantaId, Long personalId, LocalDateTime cuando) {
        if (plantaId != null) {
            return trabajadorDePlanta(plantaAsignada(encargada, plantaId), personalId, cuando);
        }
        exigirEncargada(encargada);
        Personal p = personalRepository.findById(personalId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado."));
        Planta dondeEsta = asistenciaAbierta(p).map(Asistencia::getPlanta)
                .orElseGet(() -> programacion.plantaDeLaMarca(p, cuando).planta());
        if (dondeEsta == null) {
            throw new AccessDeniedException("Este trabajador no tiene planta asignada.");
        }
        plantaAsignada(encargada, dondeEsta.getId());
        return p;
    }

    /**
     * El trabajador debe estar programado hoy en la planta (asignación del día o, sin ella, su planta fija), o tener
     * una entrada abierta en ella (turnos que cruzan la medianoche se cierran donde empezaron).
     */
    public Personal trabajadorDePlanta(Planta planta, Long personalId) {
        return trabajadorDePlanta(planta, personalId, programacion.ahora());
    }

    public Personal trabajadorDePlanta(Planta planta, Long personalId, LocalDateTime cuando) {
        Personal p = personalRepository.findById(personalId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado."));
        Planta hoy = programacion.plantaDeLaMarca(p, cuando).planta();
        boolean programado = hoy != null && hoy.getId().equals(planta.getId());
        boolean abierta = asistenciaAbierta(p)
                .map(a -> a.getPlanta() != null && a.getPlanta().getId().equals(planta.getId())).orElse(false);
        if (!programado && !abierta) {
            throw new AccessDeniedException("Este trabajador no está programado hoy en esta planta.");
        }
        return p;
    }

    private Optional<Asistencia> asistenciaAbierta(Personal p) {
        return asistenciaRepository.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(p.getId(), EstadoAsistencia.FINALIZADO);
    }
}
