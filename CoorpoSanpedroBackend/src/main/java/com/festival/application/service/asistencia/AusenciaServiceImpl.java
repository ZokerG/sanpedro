package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.AusenciaDTO;
import com.festival.application.dto.asistencia.AusenciaRequestDTO;
import com.festival.application.usecase.asistencia.AusenciaUseCase;
import com.festival.entity.Ausencia;
import com.festival.entity.MotivoAusencia;
import com.festival.entity.Personal;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Ausencias registradas por la encargada. El detalle no va a los logs: puede ser un dato de salud. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AusenciaServiceImpl implements AusenciaUseCase {

    private static final int MAX_DETALLE = 100;

    private final AusenciaRepository ausenciaRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final AccesoEncargada acceso;
    private final Clock clock;

    @Override
    @Transactional
    public AusenciaDTO registrar(Usuario encargada, Long personalId, AusenciaRequestDTO dto) {
        Personal personal = acceso.trabajadorDeEncargada(encargada, dto.plantaId(), personalId);
        String detalle = dto.detalle() != null && !dto.detalle().isBlank() ? dto.detalle().trim() : null;
        if (dto.motivo() == MotivoAusencia.OTRO && detalle == null) {
            throw new IllegalArgumentException("Escribe el motivo de la ausencia.");
        }
        if (detalle != null && detalle.length() > MAX_DETALLE) {
            throw new IllegalArgumentException("El motivo no puede tener más de 100 caracteres.");
        }
        LocalDate hoy = LocalDate.now(clock);
        if (asistenciaRepository.findFirstByPersonalIdAndFechaOrderByHoraEntradaDesc(personal.getId(), hoy).isPresent()) {
            throw new IllegalStateException(personal.getNombreCompleto() + " ya tiene entrada hoy.");
        }
        if (ausenciaRepository.existsByPersonalIdAndFecha(personal.getId(), hoy)) {
            throw new IllegalStateException(personal.getNombreCompleto() + " ya está registrado como ausente hoy.");
        }

        Ausencia a = new Ausencia();
        a.setPersonal(personal);
        a.setPlanta(personal.getPlanta());
        a.setFecha(hoy);
        a.setMotivo(dto.motivo());
        a.setDetalle(detalle);
        a.setRegistradaPor(encargada.getEmail());
        a.setRegistradaEn(LocalDateTime.now(clock));
        Ausencia guardada = ausenciaRepository.save(a);
        log.info("Ausencia registrada: personal={}, planta={}, fecha={}, motivo={}",
                personal.getId(), personal.getPlanta().getId(), hoy, dto.motivo());
        return AusenciaDTO.de(guardada);
    }

    @Override
    @Transactional
    public void quitarHoy(Usuario encargada, Long plantaId, Long personalId) {
        Personal personal = acceso.trabajadorDeEncargada(encargada, plantaId, personalId);
        LocalDate hoy = LocalDate.now(clock);
        Ausencia a = ausenciaRepository.findByPersonalIdAndFecha(personal.getId(), hoy)
                .orElseThrow(() -> new ResourceNotFoundException("No hay ausencia registrada hoy."));
        ausenciaRepository.delete(a);
        log.info("Ausencia quitada por la encargada: personal={}, fecha={}, usuario={}", personal.getId(), hoy, encargada.getId());
    }

    @Override
    @Transactional
    public void quitarComoAdmin(Long ausenciaId, Usuario admin) {
        Ausencia a = ausenciaRepository.findById(ausenciaId)
                .orElseThrow(() -> new ResourceNotFoundException("Ausencia no encontrada con ID: " + ausenciaId));
        ausenciaRepository.delete(a);
        log.info("Ausencia quitada por un administrador: ausencia={}, personal={}, fecha={}, usuario={}",
                ausenciaId, a.getPersonal().getId(), a.getFecha(), admin.getId());
    }
}
