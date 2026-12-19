package com.festival.application.service.biometria;

import com.festival.application.dto.biometria.*;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.AutorizacionBiometricaRepository;
import com.festival.infrastructure.persistence.repository.FotoReferenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BiometriaServiceImpl implements BiometriaUseCase {

    private static final int MIN_FOTOS = 3;
    private static final int MAX_FOTOS = 3;

    /**
     * Texto de autorización (Ley 1581 de 2012, datos sensibles). Si se modifica, se debe
     * subir la versión: cada autorización guarda la versión exacta que aceptó el trabajador.
     * Recomendado: revisión del área legal antes de usarlo en producción.
     */
    static final String VERSION_TEXTO = "v1";
    private static final String TEXTO_AUTORIZACION = """
            AUTORIZACIÓN PARA EL TRATAMIENTO DE DATOS BIOMÉTRICOS

            Yo, %s, identificado(a) con documento %s, autorizo de manera previa, expresa e informada a %s, como responsable del tratamiento, para tomar fotografías de mi rostro y obtener de ellas mis datos biométricos, con la única finalidad de verificar mi identidad cuando se registre mi entrada y salida en la planta.

            Declaro que fui informado(a) de que:
            • Los datos biométricos son datos sensibles y no estoy obligado(a) a autorizar su tratamiento. Si no lo autorizo, mi asistencia se registrará sin verificación facial.
            • Mis fotografías se guardarán de forma segura y solo las podrán consultar las personas autorizadas de la empresa.
            • Como titular, puedo conocer, actualizar y rectificar mis datos, solicitar su supresión y revocar esta autorización en cualquier momento, informándolo a la empresa.

            Fecha: %s""";

    private final PersonalRepository personalRepository;
    private final AutorizacionBiometricaRepository autorizacionRepository;
    private final FotoReferenciaRepository fotoRepository;
    private final S3StorageService s3StorageService;
    private final AccesoEncargada acceso;
    private final Clock clock;

    @Value("${app.biometria.responsable:la empresa empleadora}")
    private String responsable;

    // ─── Encargada de planta ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public AutorizacionTextoDTO textoAutorizacion(Usuario encargada, Long plantaId, Long personalId) {
        Personal p = acceso.trabajadorDeEncargada(encargada, plantaId, personalId);
        return new AutorizacionTextoDTO(VERSION_TEXTO, texto(p));
    }

    @Override
    @Transactional
    public EstadoBiometria registrar(Usuario encargada, Long plantaId, Long personalId, MultipartFile firma, List<MultipartFile> fotos) {
        Personal p = acceso.trabajadorDeEncargada(encargada, plantaId, personalId);
        if (firma == null || firma.isEmpty()) {
            throw new IllegalArgumentException("Falta la firma del trabajador.");
        }
        List<MultipartFile> validas = fotos == null ? List.of() : fotos.stream().filter(f -> !f.isEmpty()).toList();
        if (validas.size() < MIN_FOTOS || validas.size() > MAX_FOTOS) {
            throw new IllegalArgumentException(MIN_FOTOS == MAX_FOTOS
                    ? "Toma las " + MIN_FOTOS + " fotos del rostro."
                    : "Toma entre " + MIN_FOTOS + " y " + MAX_FOTOS + " fotos del rostro.");
        }

        // Un registro nuevo reemplaza al anterior: se borran las fotos viejas
        borrarFotos(p.getId());

        LocalDateTime ahora = LocalDateTime.now(clock);
        AutorizacionBiometrica a = new AutorizacionBiometrica();
        a.setPersonal(p);
        a.setEstado(EstadoAutorizacion.AUTORIZADA);
        a.setTextoVersion(VERSION_TEXTO);
        a.setRegistradaPor(encargada.getEmail());
        a.setFecha(ahora);
        a.setFirmaRuta(subir(String.format("biometria/%d/firma_%s.png", p.getId(), UUID.randomUUID()), firma));
        autorizacionRepository.save(a);

        for (MultipartFile foto : validas) {
            FotoReferencia f = new FotoReferencia();
            f.setPersonal(p);
            f.setAutorizacion(a);
            f.setFotoRuta(subir(String.format("biometria/%d/ref_%s.jpg", p.getId(), UUID.randomUUID()), foto));
            f.setRegistradaPor(encargada.getEmail());
            f.setFecha(ahora);
            fotoRepository.save(f);
        }
        log.info("Registro facial guardado: personal={}, fotos={}, encargada={}, texto={}",
                p.getId(), validas.size(), encargada.getId(), VERSION_TEXTO);
        return new EstadoBiometria("REGISTRADO", validas.size());
    }

    @Override
    @Transactional
    public EstadoBiometria registrarNoAutoriza(Usuario encargada, Long plantaId, Long personalId, String observacion) {
        Personal p = acceso.trabajadorDeEncargada(encargada, plantaId, personalId);
        borrarFotos(p.getId());
        AutorizacionBiometrica a = new AutorizacionBiometrica();
        a.setPersonal(p);
        a.setEstado(EstadoAutorizacion.NO_AUTORIZADA);
        a.setTextoVersion(VERSION_TEXTO);
        a.setObservacion(observacion == null || observacion.isBlank() ? null : observacion.trim());
        a.setRegistradaPor(encargada.getEmail());
        a.setFecha(LocalDateTime.now(clock));
        autorizacionRepository.save(a);
        log.info("Trabajador no autorizó biometría: personal={}, encargada={}", p.getId(), encargada.getId());
        return new EstadoBiometria("NO_AUTORIZA", 0);
    }

    // ─── Administración ─────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public BiometriaDetalleDTO detalle(Long personalId) {
        Personal p = personalRepository.findById(personalId)
                .orElseThrow(() -> new ResourceNotFoundException("Trabajador no encontrado."));
        Optional<AutorizacionBiometrica> actual = autorizacionRepository.findFirstByPersonalIdOrderByFechaDesc(personalId);
        List<FotoReferenciaDTO> fotos = fotoRepository.findByPersonalIdOrderByFechaAsc(personalId).stream()
                .map(f -> new FotoReferenciaDTO(f.getId(), s3StorageService.getPresignedUrl(f.getFotoRuta()),
                        f.getFecha(), f.getRegistradaPor()))
                .toList();
        AutorizacionBiometrica a = actual.orElse(null);
        return new BiometriaDetalleDTO(p.getId(), p.getNombreCompleto(), estado(a, fotos.size()).estado(),
                a != null ? a.getFecha() : null,
                a != null ? a.getRegistradaPor() : null,
                a != null ? a.getTextoVersion() : null,
                a != null ? s3StorageService.getPresignedUrl(a.getFirmaRuta()) : null,
                a != null ? a.getObservacion() : null,
                a != null ? a.getRevocadaPor() : null,
                a != null ? a.getFechaRevocacion() : null,
                fotos);
    }

    @Override
    @Transactional
    public BiometriaDetalleDTO revocar(Long personalId, String motivo, Usuario administrador) {
        AutorizacionBiometrica a = autorizacionRepository.findFirstByPersonalIdOrderByFechaDesc(personalId)
                .filter(x -> x.getEstado() == EstadoAutorizacion.AUTORIZADA)
                .orElseThrow(() -> new IllegalStateException("El trabajador no tiene un registro facial vigente."));
        borrarFotos(personalId);
        a.setEstado(EstadoAutorizacion.REVOCADA);
        a.setRevocadaPor(administrador.getEmail());
        a.setFechaRevocacion(LocalDateTime.now(clock));
        if (motivo != null && !motivo.isBlank()) {
            a.setObservacion(motivo.trim().length() > 500 ? motivo.trim().substring(0, 500) : motivo.trim());
        }
        autorizacionRepository.save(a);
        log.info("Datos biométricos eliminados: personal={}, por usuario={}", personalId, administrador.getId());
        return detalle(personalId);
    }

    // ─── Consultas internas ─────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Map<Long, EstadoBiometria> estados(Collection<Long> personalIds) {
        if (personalIds.isEmpty()) return Map.of();
        Map<Long, AutorizacionBiometrica> ultima = new HashMap<>();
        for (AutorizacionBiometrica a : autorizacionRepository.findByPersonalIdInOrderByFechaDesc(personalIds)) {
            ultima.putIfAbsent(a.getPersonal().getId(), a); // la primera es la más reciente
        }
        Map<Long, Long> fotos = fotoRepository.findByPersonalIdIn(personalIds).stream()
                .collect(Collectors.groupingBy(f -> f.getPersonal().getId(), Collectors.counting()));
        Map<Long, EstadoBiometria> resultado = new HashMap<>();
        for (Long id : personalIds) {
            resultado.put(id, estado(ultima.get(id), fotos.getOrDefault(id, 0L).intValue()));
        }
        return resultado;
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    private static EstadoBiometria estado(AutorizacionBiometrica a, int fotos) {
        if (a == null) return EstadoBiometria.SIN_REGISTRO;
        return switch (a.getEstado()) {
            case AUTORIZADA -> new EstadoBiometria("REGISTRADO", fotos);
            case NO_AUTORIZADA -> new EstadoBiometria("NO_AUTORIZA", 0);
            case REVOCADA -> new EstadoBiometria("REVOCADO", 0);
        };
    }

    private String texto(Personal p) {
        return String.format(TEXTO_AUTORIZACION, p.getNombreCompleto(), p.getNumeroDocumento(), responsable,
                LocalDate.now(clock).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private void borrarFotos(Long personalId) {
        List<FotoReferencia> anteriores = fotoRepository.findByPersonalIdOrderByFechaAsc(personalId);
        for (FotoReferencia f : anteriores) {
            try {
                s3StorageService.deleteFile(f.getFotoRuta());
            } catch (Exception e) {
                log.warn("No se pudo borrar la foto de referencia {}: {}", f.getFotoRuta(), e.getMessage());
            }
        }
        fotoRepository.deleteAll(anteriores);
    }

    private String subir(String key, MultipartFile archivo) {
        try {
            return s3StorageService.uploadFile(key, archivo);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el archivo. Intenta de nuevo.", e);
        }
    }
}
