package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.HuellasDTO;
import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.entity.HuellaTrabajador;
import com.festival.entity.LectorBiometrico;
import com.festival.entity.Personal;
import com.festival.entity.Usuario;
import com.festival.infrastructure.biometrico.ComandosLector;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.HuellaTrabajadorRepository;
import com.festival.infrastructure.persistence.repository.LectorBiometricoRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Registro de huellas desde la web: el trabajador queda en el lector con su cédula como ID y cada dedo se captura
 * en el lector mientras la persona está frente a él. Usa la autorización biométrica que ya firma el trabajador
 * (no se registra a quien no autoriza o revocó).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HuellaService {

    static final List<String> DEDOS = List.of("Pulgar derecho", "Índice derecho", "Medio derecho", "Anular derecho", "Meñique derecho",
            "Pulgar izquierdo", "Índice izquierdo", "Medio izquierdo", "Anular izquierdo", "Meñique izquierdo");
    /** Por debajo de esto la lectura suele fallar al marcar: se pide repetir. */
    static final int CALIDAD_MINIMA = 50;

    private final PersonalRepository personalRepository;
    private final LectorBiometricoRepository lectores;
    private final HuellaTrabajadorRepository huellas;
    private final BiometriaUseCase biometria;
    private final ComandosLector comandos;
    /** El lector solo captura una huella a la vez. */
    private final ReentrantLock ocupado = new ReentrantLock();

    @Transactional(readOnly = true)
    public HuellasDTO estado(Long personalId) {
        Personal p = trabajador(personalId);
        return dto(p, lector().orElse(null));
    }

    @Transactional
    public HuellasDTO registrar(Long personalId, int dedo, Usuario usuario) {
        if (dedo < 1 || dedo > 10) throw new IllegalArgumentException("Dedo no válido.");
        Personal p = trabajador(personalId);
        LectorBiometrico lector = exigirDisponible(p);
        if (!ocupado.tryLock()) throw new IllegalStateException("El lector está registrando otra huella. Espera un momento.");
        try {
            String id = p.getNumeroDocumento().trim();
            comandos.guardarUsuario(id, p.getNombreCompleto().trim());
            ComandosLector.Captura c = comandos.capturar(dedo);
            if (c.calidad() < CALIDAD_MINIMA) {
                throw new IllegalStateException("La huella salió con calidad " + c.calidad()
                        + " de 100. Repite poniendo el dedo plano y centrado.");
            }
            comandos.guardarHuella(id, dedo, c.datos());

            HuellaTrabajador h = huellas.findByPersonalIdAndLectorId(p.getId(), lector.getId()).stream()
                    .filter(x -> x.getDedo() == dedo).findFirst().orElseGet(HuellaTrabajador::new);
            h.setPersonal(p);
            h.setLector(lector);
            h.setDedo(dedo);
            h.setCalidad(c.calidad());
            h.setRegistradaPor(usuario.getEmail());
            huellas.save(h);
            log.info("Huella registrada: personal={}, dedo={}, calidad={}, por={}", p.getId(), dedo, c.calidad(),
                    Trazas.correo(usuario.getEmail()));
        } finally {
            ocupado.unlock();
        }
        return dto(p, lector);
    }

    /** Saca al trabajador del lector con todas sus huellas (p. ej. cuando sale de la empresa). */
    @Transactional
    public HuellasDTO quitar(Long personalId, Usuario usuario) {
        Personal p = trabajador(personalId);
        LectorBiometrico lector = lector().orElseThrow(() -> new IllegalStateException(SIN_LECTOR));
        if (p.getNumeroDocumento() == null || p.getNumeroDocumento().isBlank()) throw new IllegalStateException(SIN_DOCUMENTO);
        comandos.borrarUsuario(p.getNumeroDocumento().trim());
        huellas.deleteAll(huellas.findByPersonalIdAndLectorId(p.getId(), lector.getId()));
        log.info("Trabajador quitado del lector: personal={}, por={}", p.getId(), Trazas.correo(usuario.getEmail()));
        return dto(p, lector);
    }

    private static final String SIN_LECTOR = "No hay un lector activo registrado con la IP del servidor. Regístralo en Configuración → Lector de huella.";
    private static final String SIN_DOCUMENTO = "El trabajador no tiene número de documento: es su ID en el lector.";

    private LectorBiometrico exigirDisponible(Personal p) {
        String motivo = motivo(p, autorizacion(p));
        if (motivo != null) throw new IllegalStateException(motivo);
        return lector().orElseThrow(() -> new IllegalStateException(SIN_LECTOR));
    }

    private String motivo(Personal p, String autorizacion) {
        if ("NO_AUTORIZA".equals(autorizacion) || "REVOCADO".equals(autorizacion)) {
            return p.getNombreCompleto() + " no autoriza el uso de sus datos biométricos: no se le pueden registrar huellas.";
        }
        if (p.getNumeroDocumento() == null || p.getNumeroDocumento().isBlank()) return SIN_DOCUMENTO;
        if (!comandos.configurado()) return "El lector no está configurado en el servidor (HIK_HOST / HIK_PASS).";
        if (lector().isEmpty()) return SIN_LECTOR;
        return null;
    }

    private Optional<LectorBiometrico> lector() {
        if (!comandos.configurado()) return Optional.empty();
        return lectores.findByHost(comandos.host()).filter(LectorBiometrico::isActivo);
    }

    private String autorizacion(Personal p) {
        EstadoBiometria e = biometria.estados(List.of(p.getId())).get(p.getId());
        return e != null ? e.estado() : "SIN_REGISTRO";
    }

    private Personal trabajador(Long id) {
        return personalRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
    }

    private HuellasDTO dto(Personal p, LectorBiometrico lector) {
        String autorizacion = autorizacion(p);
        String motivo = motivo(p, autorizacion);
        Map<Integer, HuellaTrabajador> suyas = lector == null ? Map.of()
                : huellas.findByPersonalIdAndLectorId(p.getId(), lector.getId()).stream()
                .collect(Collectors.toMap(HuellaTrabajador::getDedo, Function.identity(), (a, b) -> b));
        List<HuellasDTO.Dedo> dedos = new ArrayList<>();
        for (int d = 1; d <= 10; d++) {
            HuellaTrabajador h = suyas.get(d);
            dedos.add(new HuellasDTO.Dedo(d, DEDOS.get(d - 1), h != null, h != null ? h.getCalidad() : null,
                    h != null ? Optional.ofNullable(h.getUpdatedAt()).orElse(h.getCreatedAt()) : null));
        }
        return new HuellasDTO(motivo == null, motivo, lector != null ? lector.getNombre() : null, autorizacion, dedos);
    }
}
