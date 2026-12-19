package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.ServicioDTO;
import com.festival.application.dto.programacion.ServicioDTO.EstadoServicio;
import com.festival.entity.Asignacion;
import com.festival.entity.Asistencia;
import com.festival.infrastructure.persistence.repository.AsignacionRepository;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Registro de servicios: por cada asignación, si el trabajador cumplió en esa planta. */
@Service
@Transactional(readOnly = true)
public class ServiciosService {

    static final int MAX_DIAS = 92;

    private final AsignacionRepository asignaciones;
    private final AsistenciaRepository asistencias;
    private final ProgramacionService programacion;

    public ServiciosService(AsignacionRepository asignaciones, AsistenciaRepository asistencias, ProgramacionService programacion) {
        this.asignaciones = asignaciones;
        this.asistencias = asistencias;
        this.programacion = programacion;
    }

    public List<ServicioDTO> servicios(LocalDate desde, LocalDate hasta, Long plantaId) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) throw new IllegalArgumentException("Rango de fechas inválido.");
        if (ChronoUnit.DAYS.between(desde, hasta) > MAX_DIAS) throw new IllegalArgumentException("El rango máximo es de 92 días.");
        Map<String, List<Asistencia>> marcadas = new HashMap<>();
        for (Asistencia a : asistencias.findByFechaBetween(desde, hasta)) {
            marcadas.computeIfAbsent(a.getPersonal().getId() + "|" + a.getFecha(), k -> new ArrayList<>()).add(a);
        }
        LocalDate hoy = programacion.hoy();
        List<ServicioDTO> r = new ArrayList<>();
        for (Asignacion a : asignaciones.findByFechaBetween(desde, hasta)) {
            if (a.isQuitada()) continue;
            if (plantaId != null && !a.getPlanta().getId().equals(plantaId)) continue;
            List<Asistencia> suyas = marcadas.getOrDefault(a.getPersonal().getId() + "|" + a.getFecha(), List.of());
            List<Asistencia> aqui = suyas.stream()
                    .filter(x -> x.getPlanta() != null && x.getPlanta().getId().equals(a.getPlanta().getId())).toList();
            EstadoServicio estado;
            String plantaMarcada = null;
            int minutos = 0;
            if (!aqui.isEmpty()) {
                estado = EstadoServicio.CUMPLIDO;
                plantaMarcada = a.getPlanta().getNombre();
                minutos = aqui.stream().mapToInt(Asistencia::getMinutosTrabajados).sum();
            } else if (!suyas.isEmpty()) {
                estado = EstadoServicio.OTRA_PLANTA;
                plantaMarcada = suyas.get(0).getPlanta() != null ? suyas.get(0).getPlanta().getNombre() : null;
                minutos = suyas.stream().mapToInt(Asistencia::getMinutosTrabajados).sum();
            } else {
                estado = a.getFecha().isBefore(hoy) ? EstadoServicio.NO_ASISTIO : EstadoServicio.PENDIENTE;
            }
            r.add(new ServicioDTO(a.getFecha(), a.getPersonal().getId(), a.getPersonal().getNombreCompleto(),
                    a.getPlanta().getNombre(), a.getTurno() != null ? a.getTurno().getNombre() : null,
                    estado, plantaMarcada, minutos));
        }
        r.sort(Comparator.comparing(ServicioDTO::fecha).reversed().thenComparing(ServicioDTO::trabajador));
        return r;
    }
}
