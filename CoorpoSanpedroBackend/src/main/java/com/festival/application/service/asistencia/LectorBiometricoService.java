package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.*;
import com.festival.entity.LectorBiometrico;
import com.festival.entity.MarcacionLector;
import com.festival.entity.Planta;
import com.festival.infrastructure.biometrico.EscuchaLectorHikvision;
import com.festival.infrastructure.persistence.repository.LectorBiometricoRepository;
import com.festival.infrastructure.persistence.repository.MarcacionLectorRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Administración de los lectores de huella y consulta de lo que han marcado. */
@Slf4j
@Service
@RequiredArgsConstructor
public class LectorBiometricoService {

    private final LectorBiometricoRepository lectores;
    private final MarcacionLectorRepository marcaciones;
    private final PlantaRepository plantas;
    private final EscuchaLectorHikvision escucha;
    private final MarcacionLectorService reglas;

    @Transactional(readOnly = true)
    public LectoresDTO listar() {
        EscuchaLectorHikvision.Estado e = escucha.estado();
        return new LectoresDTO(new LectoresDTO.Escucha(e.habilitada(), e.host(), e.estado(), e.desde()),
                lectores.findAllByOrderByNombreAsc().stream().map(LectorBiometricoService::dto).toList(),
                reglas.minutosEntreMarcaciones());
    }

    /** Corta la conexión con el lector y vuelve a conectar (p. ej. tras un corte de energía). */
    public LectoresDTO.Escucha reconectar() {
        if (!escucha.reconectar()) {
            throw new IllegalArgumentException("La escucha del lector no está activa en este servidor (revisa HIK_HABILITADO, HIK_HOST y HIK_PASS).");
        }
        EscuchaLectorHikvision.Estado e = escucha.estado();
        return new LectoresDTO.Escucha(e.habilitada(), e.host(), e.estado(), e.desde());
    }

    @Transactional
    public LectorDTO crear(LectorRequestDTO r) {
        String host = r.host().trim();
        if (lectores.existsByHost(host)) throw new IllegalArgumentException("Ya hay un lector registrado con la IP " + host + ".");
        LectorBiometrico l = new LectorBiometrico();
        aplicar(l, r, host);
        LectorDTO dto = dto(lectores.save(l));
        log.info("Lector registrado: id={}, host={}, planta={}", dto.id(), host, dto.plantaId());
        return dto;
    }

    @Transactional
    public LectorDTO actualizar(Long id, LectorRequestDTO r) {
        LectorBiometrico l = lectores.findById(id).orElseThrow(() -> new IllegalArgumentException("Lector no encontrado."));
        String host = r.host().trim();
        if (lectores.existsByHostAndIdNot(host, id)) throw new IllegalArgumentException("Ya hay un lector registrado con la IP " + host + ".");
        aplicar(l, r, host);
        log.info("Lector actualizado: id={}, host={}, planta={}, activo={}", id, host, r.plantaId(), r.activo());
        return dto(lectores.save(l));
    }

    @Transactional(readOnly = true)
    public List<MarcacionLectorDTO> marcaciones(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha final debe ser igual o posterior a la inicial.");
        return marcaciones.findByFechaHoraBetweenOrderByFechaHoraDesc(desde.atStartOfDay(), hasta.atTime(LocalTime.MAX)).stream()
                .map(LectorBiometricoService::dto).toList();
    }

    private void aplicar(LectorBiometrico l, LectorRequestDTO r, String host) {
        Planta planta = plantas.findById(r.plantaId()).orElseThrow(() -> new IllegalArgumentException("Sede no encontrada."));
        l.setNombre(r.nombre().trim());
        l.setHost(host);
        l.setPlanta(planta);
        l.setActivo(r.activo());
    }

    static LectorDTO dto(LectorBiometrico l) {
        return new LectorDTO(l.getId(), l.getNombre(), l.getHost(), l.getPlanta().getId(), l.getPlanta().getNombre(),
                l.isActivo(), l.getUltimoEvento(), l.getUltimoSerial());
    }

    static MarcacionLectorDTO dto(MarcacionLector m) {
        return new MarcacionLectorDTO(m.getId(), m.getFechaHora(), m.getLector() != null ? m.getLector().getNombre() : m.getHost(),
                m.getCedula(), m.getPersonal() != null ? m.getPersonal().getId() : null,
                m.getPersonal() != null ? m.getPersonal().getNombreCompleto() : null, m.getMetodo(), m.getResultado(), m.getNota(),
                m.getAsistencia() != null ? m.getAsistencia().getId() : null);
    }
}
