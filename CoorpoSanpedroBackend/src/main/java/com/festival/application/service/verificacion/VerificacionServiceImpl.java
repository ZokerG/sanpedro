package com.festival.application.service.verificacion;

import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.dto.verificacion.MarcacionRevisionDTO;
import com.festival.application.dto.verificacion.ResultadoVerificacion;
import com.festival.application.dto.verificacion.ResumenVerificacionDTO;
import com.festival.application.dto.verificacion.RevisionRequestDTO;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.FotoReferenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.rekognition.ComparadorRostros;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;

@Slf4j
@Service
public class VerificacionServiceImpl implements VerificacionUseCase {

    /** Estados faciales que una revisión manual puede resolver (o corregir). */
    private static final Set<EstadoVerificacion> REVISABLES = EnumSet.of(EstadoVerificacion.PENDIENTE,
            EstadoVerificacion.SIN_BIOMETRIA,
            EstadoVerificacion.REVISION, EstadoVerificacion.APROBADA, EstadoVerificacion.RECHAZADA);

    /** Marcaciones por ejecución del proceso (cada minuto). */
    private static final int LOTE = 20;
    /** Tras tantos errores temporales seguidos, la marcación pasa a revisión manual. */
    private static final int MAX_INTENTOS = 10;
    private static final int MAX_LISTADO = 200;

    private final MarcacionAsistenciaRepository marcacionRepository;
    private final FotoReferenciaRepository fotoRepository;
    private final BiometriaUseCase biometriaUseCase;
    private final ComparadorRostros comparador;
    private final S3StorageService s3StorageService;
    private final TransactionTemplate tx;
    private final Clock clock;

    public VerificacionServiceImpl(MarcacionAsistenciaRepository marcacionRepository,
                                   FotoReferenciaRepository fotoRepository,
                                   BiometriaUseCase biometriaUseCase,
                                   ComparadorRostros comparador,
                                   S3StorageService s3StorageService,
                                   PlatformTransactionManager transactionManager,
                                   Clock clock) {
        this.marcacionRepository = marcacionRepository;
        this.fotoRepository = fotoRepository;
        this.biometriaUseCase = biometriaUseCase;
        this.comparador = comparador;
        this.s3StorageService = s3StorageService;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    // ─── Al marcar ──────────────────────────────────────────────────────────

    @Override
    public ResultadoVerificacion verificarAlMarcar(Personal personal, byte[] foto) {
        if (!comparador.habilitado()) return ResultadoVerificacion.pendiente();
        Long personalId = personal.getId();
        EstadoBiometria biometria = biometriaUseCase.estados(List.of(personalId))
                .getOrDefault(personalId, EstadoBiometria.SIN_REGISTRO);
        List<FotoReferencia> referencias = fotoRepository.findByPersonalIdOrderByFechaAsc(personalId);
        if (!"REGISTRADO".equals(biometria.estado()) || referencias.isEmpty()) {
            return new ResultadoVerificacion(EstadoVerificacion.SIN_BIOMETRIA, null,
                    "El trabajador no tiene registro facial vigente.");
        }

        long inicio = System.currentTimeMillis();
        double similitud;
        try {
            similitud = redondear(comparador.similitudMaxima(foto, descargas(referencias)));
        } catch (ComparadorRostros.FotoNoComparable e) {
            log.warn("Marcación rechazada al verificar: personal={}, {}", personalId, e.getMessage());
            throw new IllegalArgumentException(e.getMessage() + " Toma la foto de nuevo.");
        } catch (ComparadorRostros.ConfiguracionInvalida e) {
            log.error("Verificación al marcar no disponible (personal={}): {} — queda pendiente", personalId, e.getMessage());
            return ResultadoVerificacion.pendiente();
        } catch (RuntimeException e) {
            log.warn("Verificación al marcar falló (personal={}, {}): {} — queda pendiente", personalId,
                    e.getClass().getSimpleName(), e.getMessage());
            return ResultadoVerificacion.pendiente();
        }

        long ms = System.currentTimeMillis() - inicio;
        if (similitud >= comparador.umbral()) {
            log.info("Rostro verificado al marcar: personal={}, similitud {}% en {} ms", personalId, similitud, ms);
            return new ResultadoVerificacion(EstadoVerificacion.VERIFICADA, similitud, null);
        }
        log.warn("Marcación rechazada: el rostro no coincide (personal={}, similitud {}%, mínimo {}%) en {} ms",
                personalId, similitud, comparador.umbral(), ms);
        throw new IllegalArgumentException("El rostro no coincide con el registro facial de "
                + personal.getNombreCompleto() + ". Verifica que sea la persona correcta y toma la foto de nuevo.");
    }

    // ─── Proceso automático ─────────────────────────────────────────────────

    @Override
    public int procesarPendientes() {
        if (!comparador.habilitado()) return 0;
        List<Long> ids = marcacionRepository.idsPorEstado(EstadoVerificacion.PENDIENTE, PageRequest.of(0, LOTE));
        if (ids.isEmpty()) {
            log.trace("Sin marcaciones pendientes de verificar");
            return 0;
        }
        log.debug("Verificando {} marcación(es) pendiente(s): {}", ids.size(), ids);
        int resueltas = 0;
        for (Long id : ids) {
            try {
                // Cada marcación en su propia transacción: un fallo no deshace las demás
                tx.executeWithoutResult(s -> verificar(id));
                resueltas++;
            } catch (ComparadorRostros.ConfiguracionInvalida e) {
                // No se toca la marcación: queda pendiente hasta que se corrija la configuración
                log.error("Verificación facial detenida: {}", e.getMessage());
                break;
            } catch (Exception e) {
                // Error temporal (sin conexión, AWS caído, límite de solicitudes): se reintenta el próximo minuto
                log.warn("No se pudo verificar la marcación {} ({}): {} — se reintentará", id,
                        e.getClass().getSimpleName(), e.getMessage());
                tx.executeWithoutResult(s -> registrarFallo(id));
                break;
            }
        }
        if (resueltas > 0) log.info("Lote de verificación: {} de {} resuelta(s)", resueltas, ids.size());
        return resueltas;
    }

    private void verificar(Long id) {
        MarcacionAsistencia m = marcacionRepository.findById(id).orElse(null);
        if (m == null || m.getEstadoVerificacion() != EstadoVerificacion.PENDIENTE) return;
        LocalDateTime ahora = LocalDateTime.now(clock);
        Long personalId = m.getAsistencia().getPersonal().getId();

        // Solo se compara si hay autorización vigente (Ley 1581): pudo revocarse después de la marcación
        EstadoBiometria biometria = biometriaUseCase.estados(List.of(personalId))
                .getOrDefault(personalId, EstadoBiometria.SIN_REGISTRO);
        List<FotoReferencia> referencias = fotoRepository.findByPersonalIdOrderByFechaAsc(personalId);
        if (!"REGISTRADO".equals(biometria.estado()) || referencias.isEmpty()) {
            resolver(m, EstadoVerificacion.SIN_BIOMETRIA, null, "El trabajador no tiene registro facial vigente.", ahora);
            return;
        }
        if (m.getFotoRuta() == null) {
            resolver(m, EstadoVerificacion.REVISION, null, "La marcación no tiene foto.", ahora);
            return;
        }

        long inicio = System.currentTimeMillis();
        byte[] captura = s3StorageService.downloadFile(m.getFotoRuta());
        log.debug("Marcación {}: foto descargada ({}) en {} ms, {} referencia(s)", id,
                Trazas.tamano(captura.length), System.currentTimeMillis() - inicio, referencias.size());
        try {
            double similitud = redondear(comparador.similitudMaxima(captura, descargas(referencias)));
            if (similitud >= comparador.umbral()) {
                resolver(m, EstadoVerificacion.VERIFICADA, similitud, null, ahora);
            } else {
                String motivo = similitud < 1
                        ? "El rostro no coincide con el registro facial."
                        : String.format(Locale.ROOT, "Similitud %.0f%%; el mínimo es %.0f%%.", similitud, comparador.umbral());
                resolver(m, EstadoVerificacion.REVISION, similitud, motivo, ahora);
            }
        } catch (ComparadorRostros.FotoNoComparable e) {
            resolver(m, EstadoVerificacion.REVISION, null, e.getMessage(), ahora);
        }
    }

    private void resolver(MarcacionAsistencia m, EstadoVerificacion estado, Double similitud, String motivo,
                          LocalDateTime ahora) {
        String linea = String.format("Marcación %d (%s, personal=%d): %s%s%s", m.getId(), m.getTipo(),
                m.getAsistencia().getPersonal().getId(), estado,
                similitud != null ? String.format(Locale.ROOT, ", similitud %.1f%%", similitud) : "",
                motivo != null ? " — " + motivo : "");
        if (estado == EstadoVerificacion.REVISION) log.warn(linea);
        else log.info(linea);
        m.setEstadoVerificacion(estado);
        m.setSimilitud(similitud);
        m.setMotivoVerificacion(motivo);
        m.setVerificadoEn(ahora);
        marcacionRepository.save(m);
    }

    private void registrarFallo(Long id) {
        marcacionRepository.findById(id).ifPresent(m -> {
            int intentos = (m.getIntentosVerificacion() != null ? m.getIntentosVerificacion() : 0) + 1;
            m.setIntentosVerificacion(intentos);
            log.debug("Marcación {}: intento fallido {} de {}", id, intentos, MAX_INTENTOS);
            if (intentos >= MAX_INTENTOS) {
                log.warn("Marcación {} pasa a revisión manual tras {} intentos fallidos", id, intentos);
                m.setEstadoVerificacion(EstadoVerificacion.REVISION);
                m.setMotivoVerificacion("No se pudo verificar automáticamente (falla del servicio de reconocimiento).");
                m.setVerificadoEn(LocalDateTime.now(clock));
            }
            marcacionRepository.save(m);
        });
    }

    // ─── Administración ─────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public ResumenVerificacionDTO resumen() {
        return new ResumenVerificacionDTO(
                comparador.habilitado(),
                comparador.umbral(),
                marcacionRepository.countByEstadoVerificacion(EstadoVerificacion.PENDIENTE),
                marcacionRepository.countByEstadoVerificacion(EstadoVerificacion.REVISION),
                marcacionRepository.countByEstadoVerificacion(EstadoVerificacion.SIN_BIOMETRIA),
                marcacionRepository.countByEstadoUbicacionAndRevisadoEnIsNull(EstadoUbicacion.NO_VERIFICADA));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarcacionRevisionDTO> listar(EstadoVerificacion estado, Long plantaId) {
        List<MarcacionAsistencia> marcaciones = marcacionRepository.buscarPorEstado(
                estado != null ? estado : EstadoVerificacion.REVISION, plantaId, PageRequest.of(0, MAX_LISTADO));
        return conReferencias(marcaciones);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarcacionRevisionDTO> listarUbicacionNoVerificada(Long plantaId) {
        return conReferencias(marcacionRepository.buscarUbicacionNoVerificada(plantaId, PageRequest.of(0, MAX_LISTADO)));
    }

    private List<MarcacionRevisionDTO> conReferencias(List<MarcacionAsistencia> marcaciones) {
        Map<Long, List<String>> referencias = new HashMap<>();
        return marcaciones.stream()
                .map(m -> toDTO(m, referencias.computeIfAbsent(m.getAsistencia().getPersonal().getId(), this::urlsReferencia)))
                .toList();
    }

    @Override
    @Transactional
    public MarcacionRevisionDTO revisar(Long marcacionId, RevisionRequestDTO dto, Usuario administrador) {
        MarcacionAsistencia m = marcacionRepository.findById(marcacionId)
                .orElseThrow(() -> new ResourceNotFoundException("Marcación no encontrada con ID: " + marcacionId));
        boolean novedadFacial = m.getEstadoVerificacion() != null && REVISABLES.contains(m.getEstadoVerificacion());
        boolean novedadUbicacion = m.getEstadoUbicacion() == EstadoUbicacion.NO_VERIFICADA;
        if (!novedadFacial && !novedadUbicacion) {
            throw new IllegalStateException("Esta marcación no tiene novedades por revisar.");
        }
        String nota = dto.nota() != null && !dto.nota().isBlank() ? dto.nota().trim() : null;
        if (!dto.aprobar() && nota == null) {
            throw new IllegalArgumentException("Escribe el motivo del rechazo.");
        }
        EstadoVerificacion anterior = m.getEstadoVerificacion();
        // Si el rostro ya estaba bien (o no aplica), la revisión es solo de la ubicación: el estado facial no cambia
        if (novedadFacial) {
            m.setEstadoVerificacion(dto.aprobar() ? EstadoVerificacion.APROBADA : EstadoVerificacion.RECHAZADA);
        }
        m.setRevisionAprobada(dto.aprobar());
        m.setRevisadoPor(administrador.getEmail());
        m.setRevisadoEn(LocalDateTime.now(clock));
        m.setNotaRevision(nota);
        marcacionRepository.save(m);
        log.info("Marcación {} {} manualmente por usuario={} (rostro antes {}, ubicación {})", marcacionId,
                dto.aprobar() ? "APROBADA" : "RECHAZADA", administrador.getId(), anterior, m.getEstadoUbicacion());
        return toDTO(m, urlsReferencia(m.getAsistencia().getPersonal().getId()));
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    /** Descargas perezosas: cada foto de referencia se baja solo si se necesita comparar con ella. */
    private List<Supplier<byte[]>> descargas(List<FotoReferencia> referencias) {
        return referencias.stream()
                .map(f -> (Supplier<byte[]>) () -> s3StorageService.downloadFile(f.getFotoRuta()))
                .toList();
    }

    private static double redondear(double similitud) {
        return Math.round(similitud * 10) / 10.0;
    }

    private List<String> urlsReferencia(Long personalId) {
        return fotoRepository.findByPersonalIdOrderByFechaAsc(personalId).stream()
                .map(f -> s3StorageService.getPresignedUrl(f.getFotoRuta()))
                .toList();
    }

    private MarcacionRevisionDTO toDTO(MarcacionAsistencia m, List<String> referencias) {
        Asistencia a = m.getAsistencia();
        Personal p = a.getPersonal();
        return new MarcacionRevisionDTO(
                m.getId(), a.getId(), p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                a.getPlanta().getNombre(), m.getTipo(), m.getFechaHora(), m.getRegistradoPor(),
                s3StorageService.getPresignedUrl(m.getFotoRuta()), referencias,
                m.getEstadoVerificacion(), m.getSimilitud(), m.getMotivoVerificacion(),
                m.getRevisadoPor(), m.getRevisadoEn(), m.getNotaRevision(), m.getRevisionAprobada(),
                m.getEstadoUbicacion(), m.getDistanciaMetros(), m.getPrecisionMetros(), m.getMotivoUbicacion(),
                m.getLatitud(), m.getLongitud());
    }
}
