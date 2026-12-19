package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.*;
import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.usecase.asistencia.AsistenciaUseCase;
import com.festival.application.dto.verificacion.ResultadoVerificacion;
import com.festival.application.dto.ubicacion.ResultadoUbicacion;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.application.service.ubicacion.ValidadorUbicacion;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.festival.application.service.programacion.ProgramacionService;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsistenciaServiceImpl implements AsistenciaUseCase {

    /** Una entrada sin salida se cierra sola a las 14 horas. */
    static final long HORAS_CIERRE_AUTOMATICO = 14;
    /** Antigüedad máxima aceptada para la hora de captura (marcaciones guardadas sin señal). */
    private static final long HORAS_MAX_CAPTURA_PENDIENTE = 24;
    private static final Set<String> EXTENSIONES_FOTO = Set.of("jpg", "jpeg", "png", "webp", "heic");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", new Locale("es", "CO"));

    private final AsistenciaRepository asistenciaRepository;
    private final MarcacionAsistenciaRepository marcacionRepository;
    private final PersonalRepository personalRepository;
    private final AccesoEncargada acceso;
    private final BiometriaUseCase biometriaUseCase;
    private final VerificacionUseCase verificacionUseCase;
    private final S3StorageService s3StorageService;
    private final AusenciaRepository ausenciaRepository;
    private final Clock clock;
    private final ProgramacionService programacion;

    // ─── Encargada de planta ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<PlantaEncargadaResumenDTO> misPlantas(Usuario encargada) {
        LocalDate hoy = LocalDate.now(clock);
        return acceso.plantasDe(encargada).stream()
                .map(planta -> {
                    List<Personal> personal = personalDeHoy(planta, hoy);
                    long enTurno = personal.stream().filter(p -> turnoAbierto(p).isPresent()).count();
                    return new PlantaEncargadaResumenDTO(planta.getId(), planta.getNombre(), planta.getDireccion(),
                            planta.getLatitud(), planta.getLongitud(), planta.getRadioMetros(),
                            personal.size(), enTurno);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PlantaEncargadaDTO obtenerPlantaEncargada(Usuario encargada, Long plantaId) {
        Planta planta = acceso.plantaAsignada(encargada, plantaId);
        LocalDate hoy = LocalDate.now(clock);

        List<Personal> personal = personalDeHoy(planta, hoy).stream()
                .sorted(Comparator.comparing(Personal::getNombreCompleto))
                .toList();
        Map<Long, ProgramacionService.PlantaDelDia> delDia = programacion.plantasDelDia(personal, hoy);
        Map<Long, EstadoBiometria> biometria = biometriaUseCase.estados(personal.stream().map(Personal::getId).toList());
        Map<Long, Ausencia> ausenciasHoy = personal.isEmpty() ? Map.of()
                : ausenciaRepository.findByFechaAndPersonalIdIn(hoy, personal.stream().map(Personal::getId).toList())
                        .stream().collect(Collectors.toMap(x -> x.getPersonal().getId(), x -> x, (x, y) -> x));

        List<TrabajadorPlantaDTO> trabajadores = personal.stream()
                .map(p -> {
                    Asistencia a = turnoAbierto(p)
                            .or(() -> asistenciaRepository.findFirstByPersonalIdAndFechaOrderByHoraEntradaDesc(p.getId(), hoy))
                            .orElse(null);
                    ProgramacionService.PlantaDelDia d = delDia.get(p.getId());
                    Turno t = d != null && d.planta() != null && d.planta().getId().equals(planta.getId()) ? d.turno() : null;
                    Ausencia ausencia = a == null ? ausenciasHoy.get(p.getId()) : null;
                    String estado = a == null ? (ausencia != null ? "AUSENTE" : "SIN_MARCAR")
                            : a.getEstado() == EstadoAsistencia.FINALIZADO ? "FINALIZADO" : "EN_TURNO";
                    return new TrabajadorPlantaDTO(p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                            p.getArea() != null ? p.getArea().getNombre() : null,
                            t != null ? t.getNombre() : null, t != null ? t.getHoraInicio() : null,
                            t != null ? t.getHoraFin() : null, estado,
                            a != null ? a.getId() : null, a != null ? a.getHoraEntrada() : null,
                            a != null ? a.getHoraSalida() : null, a != null ? a.getMinutosTarde() : 0,
                            biometria.getOrDefault(p.getId(), EstadoBiometria.SIN_REGISTRO).estado(),
                            biometria.getOrDefault(p.getId(), EstadoBiometria.SIN_REGISTRO).fotosReferencia(),
                            ausencia != null ? ausencia.getMotivo().name() : null,
                            ausencia != null ? ausencia.getDetalle() : null);
                })
                .toList();

        return new PlantaEncargadaDTO(planta.getId(), planta.getNombre(), hoy, trabajadores.size(),
                (int) trabajadores.stream().filter(t -> t.estadoHoy().equals("SIN_MARCAR")).count(),
                (int) trabajadores.stream().filter(t -> t.estadoHoy().equals("EN_TURNO")).count(),
                (int) trabajadores.stream().filter(t -> t.estadoHoy().equals("FINALIZADO")).count(),
                (int) trabajadores.stream().filter(t -> t.estadoHoy().equals("AUSENTE")).count(),
                trabajadores);
    }

    @Override
    @Transactional
    public AsistenciaDTO marcarEntrada(Usuario encargada, Long plantaId, UbicacionCelular ubicacion,
                                       Long personalId, MultipartFile foto,
                                       String claveIdempotencia, LocalDateTime capturadoEn) {
        Optional<AsistenciaDTO> repetida = yaRegistrada(claveIdempotencia);
        if (repetida.isPresent()) return repetida.get();

        LocalDateTime cuando = horaCaptura(capturadoEn);
        // Acceso y planta según la programación vigente a la hora capturada (sin señal, turnos nocturnos)
        Personal personal = acceso.trabajadorDeEncargada(encargada, plantaId, personalId, cuando);
        ProgramacionService.PlantaDelDia delDia = programacion.plantaDeLaMarca(personal, cuando);
        Planta planta = delDia.planta();
        turnoAbierto(personal).ifPresent(a -> {
            throw new IllegalStateException(personal.getNombreCompleto() + " ya tiene entrada registrada a las "
                    + a.getHoraEntrada().format(HORA) + ".");
        });
        if (ausenciaRepository.existsByPersonalIdAndFecha(personal.getId(), LocalDate.now(clock))) {
            throw new IllegalStateException(personal.getNombreCompleto()
                    + " está registrado como ausente hoy. Quita la ausencia si llegó.");
        }
        exigirRegistroFacial(personal);
        validarFoto(foto);
        // La ubicación va antes que el rostro: si está fuera de la planta no se gasta la verificación facial
        ResultadoUbicacion enPlanta = validarUbicacion(planta, personal, ubicacion);
        // Antes de guardar nada: si el rostro no coincide, se rechaza y la encargada repite la foto
        ResultadoVerificacion verificacion = verificacionUseCase.verificarAlMarcar(personal, bytes(foto));

        Asistencia a = new Asistencia();
        a.setPersonal(personal);
        a.setPlanta(planta);
        a.setEstado(EstadoAsistencia.EN_TURNO);
        a.setHoraEntrada(cuando);
        a.setEntradaRegistradaPor(encargada.getEmail());

        Turno turno = delDia.turno();
        LocalDateTime inicio = turno != null && turno.isActivo() ? HorarioTurno.inicioProgramado(turno, cuando) : null;
        if (inicio != null && turno.seTrabaja(inicio.getDayOfWeek())) {
            a.setTurno(turno);
            a.setInicioProgramado(inicio);
            a.setFinProgramado(HorarioTurno.finProgramado(turno, inicio));
            a.setMinutosTarde(HorarioTurno.minutosTarde(inicio, turno.getToleranciaMinutos(), cuando));
            a.setFecha(inicio.toLocalDate());
        } else {
            a.setFecha(cuando.toLocalDate());
        }
        asistenciaRepository.save(a);

        String ruta = subirFoto(a, TipoMarcacion.ENTRADA, foto);
        a.setFotoEntradaRuta(ruta);
        MarcacionAsistencia m = registrarMarcacion(a, TipoMarcacion.ENTRADA, cuando, ruta, encargada, claveIdempotencia,
                verificacion, ubicacion, enPlanta);
        AsistenciaDTO dto = toDTO(asistenciaRepository.save(a));
        log.info("Entrada registrada: asistencia={}, personal={}, planta={}, hora={}, tarde={} min, turno={}, verificación={}{}",
                a.getId(), personal.getId(), planta.getId(), cuando, a.getMinutosTarde(),
                a.getTurno() != null ? a.getTurno().getId() : "sin turno", m.getEstadoVerificacion(), retraso(cuando));
        return dto;
    }

    @Override
    @Transactional
    public AsistenciaDTO marcarSalida(Usuario encargada, Long plantaId, UbicacionCelular ubicacion,
                                      Long personalId, MultipartFile foto,
                                      String claveIdempotencia, LocalDateTime capturadoEn) {
        Optional<AsistenciaDTO> repetida = yaRegistrada(claveIdempotencia);
        if (repetida.isPresent()) return repetida.get();

        Personal personal = acceso.trabajadorDeEncargada(encargada, plantaId, personalId);
        Asistencia a = turnoAbierto(personal).orElseThrow(() -> new IllegalStateException(
                personal.getNombreCompleto() + " no tiene una entrada abierta para registrar la salida."));
        // La salida se valida contra la planta donde marcó la entrada (turnos que cruzan la medianoche)
        Planta planta = a.getPlanta() != null ? a.getPlanta() : personal.getPlanta();
        validarFoto(foto);
        ResultadoUbicacion enPlanta = validarUbicacion(planta, personal, ubicacion);
        ResultadoVerificacion verificacion = verificacionUseCase.verificarAlMarcar(personal, bytes(foto));
        LocalDateTime cuando = horaCaptura(capturadoEn);
        if (!cuando.isAfter(a.getHoraEntrada())) {
            throw new IllegalArgumentException("La hora de salida debe ser posterior a la entrada ("
                    + a.getHoraEntrada().format(HORA) + ").");
        }

        a.setHoraSalida(cuando);
        a.setEstado(EstadoAsistencia.FINALIZADO);
        a.setSalidaRegistradaPor(encargada.getEmail());
        recalcularMinutos(a);

        String ruta = subirFoto(a, TipoMarcacion.SALIDA, foto);
        a.setFotoSalidaRuta(ruta);
        MarcacionAsistencia m = registrarMarcacion(a, TipoMarcacion.SALIDA, cuando, ruta, encargada, claveIdempotencia,
                verificacion, ubicacion, enPlanta);
        AsistenciaDTO dto = toDTO(asistenciaRepository.save(a));
        log.info("Salida registrada: asistencia={}, personal={}, planta={}, hora={}, trabajado={} min, extra={} min, verificación={}{}",
                a.getId(), personal.getId(), planta.getId(), cuando, a.getMinutosTrabajados(), a.getMinutosExtra(),
                m.getEstadoVerificacion(), retraso(cuando));
        return dto;
    }

    // ─── Administración ─────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public AsistenciaDiaDTO obtenerDia(LocalDate fecha, Long plantaId) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now(clock);
        List<Asistencia> registros = plantaId != null
                ? asistenciaRepository.findByFechaAndPlantaIdOrderByHoraEntradaAsc(dia, plantaId)
                : asistenciaRepository.findByFechaOrderByHoraEntradaAsc(dia);

        // Ausentes: tienen turno, ya pasó su hora de inicio (más tolerancia) y no marcaron ese día
        Set<Long> conRegistro = registros.stream().map(a -> a.getPersonal().getId()).collect(Collectors.toCollection(HashSet::new));
        // Los que tienen ausencia registrada (con motivo) no se repiten en la lista calculada
        List<Ausencia> registradas = ausenciaRepository.buscarEnRango(dia, dia, plantaId);
        registradas.forEach(x -> conRegistro.add(x.getPersonal().getId()));
        LocalDateTime ahora = LocalDateTime.now(clock);
        List<Personal> candidatos = personalRepository.findAll().stream()
                .filter(p -> p.getUsuario() == null || p.getUsuario().isActivo())
                .filter(p -> !conRegistro.contains(p.getId()))
                .toList();
        // Planta y turno de ese día según la programación (asignación o planta fija)
        Map<Long, ProgramacionService.PlantaDelDia> delDia = programacion.plantasDelDia(candidatos, dia);
        List<AusenteDTO> ausentes = candidatos.stream()
                .filter(p -> {
                    ProgramacionService.PlantaDelDia d = delDia.get(p.getId());
                    Turno t = d.turno();
                    return t != null && d.planta() != null
                            && (plantaId == null || d.planta().getId().equals(plantaId))
                            && (d.asignada() || t.seTrabaja(dia.getDayOfWeek()))
                            && dia.atTime(t.getHoraInicio()).plusMinutes(t.getToleranciaMinutos()).isBefore(ahora);
                })
                .sorted(Comparator.comparing(Personal::getNombreCompleto))
                .map(p -> {
                    ProgramacionService.PlantaDelDia d = delDia.get(p.getId());
                    return new AusenteDTO(p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                            d.planta().getNombre(), p.getArea() != null ? p.getArea().getNombre() : null,
                            d.turno().getNombre(), d.turno().getHoraInicio());
                })
                .toList();

        int enTurno = (int) registros.stream().filter(a -> a.getEstado() != EstadoAsistencia.FINALIZADO).count();
        return new AsistenciaDiaDTO(
                dia,
                enTurno,
                0,
                (int) registros.stream().filter(a -> a.getEstado() == EstadoAsistencia.FINALIZADO).count(),
                (int) registros.stream().filter(a -> a.getMinutosTarde() > 0).count(),
                ausentes.size() + registradas.size(),
                (int) registros.stream().filter(this::pendienteRevision).count(),
                toDTOs(registros),
                ausentes,
                registradas.stream().map(AusenciaDTO::de).toList()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReporteAsistenciaDTO> obtenerReporte(LocalDate desde, LocalDate hasta, Long plantaId) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Indica el rango de fechas del reporte.");
        }
        if (hasta.isBefore(desde)) {
            throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        }
        List<Asistencia> registros = plantaId != null
                ? asistenciaRepository.findByFechaBetweenAndPlantaId(desde, hasta, plantaId)
                : asistenciaRepository.findByFechaBetween(desde, hasta);

        Map<Long, List<Ausencia>> ausencias = ausenciaRepository.buscarEnRango(desde, hasta, plantaId).stream()
                .collect(Collectors.groupingBy(x -> x.getPersonal().getId()));
        Map<Long, List<Asistencia>> porPersona = registros.stream()
                .collect(Collectors.groupingBy(a -> a.getPersonal().getId(), LinkedHashMap::new, Collectors.toList()));
        // Quien solo tuvo ausencias en el rango también aparece en el reporte
        Set<Long> ids = new LinkedHashSet<>(porPersona.keySet());
        ids.addAll(ausencias.keySet());

        return ids.stream()
                .map(id -> {
                    List<Asistencia> lista = porPersona.getOrDefault(id, List.of());
                    List<Ausencia> faltas = ausencias.getOrDefault(id, List.of());
                    Personal p = !lista.isEmpty() ? lista.get(0).getPersonal() : faltas.get(0).getPersonal();
                    Map<MotivoAusencia, Integer> porMotivo = new EnumMap<>(MotivoAusencia.class);
                    faltas.forEach(x -> porMotivo.merge(x.getMotivo(), 1, Integer::sum));
                    List<Asistencia> cerradas = lista.stream()
                            .filter(a -> a.getEstado() == EstadoAsistencia.FINALIZADO).toList();
                    return new ReporteAsistenciaDTO(
                            p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                            p.getPlanta() != null ? p.getPlanta().getNombre() : null,
                            p.getArea() != null ? p.getArea().getNombre() : null,
                            (int) lista.stream().map(Asistencia::getFecha).distinct().count(),
                            cerradas.stream().mapToInt(Asistencia::getMinutosTrabajados).sum(),
                            cerradas.stream().mapToInt(Asistencia::getMinutosExtra).sum(),
                            (int) lista.stream().filter(a -> a.getMinutosTarde() > 0).count(),
                            lista.stream().mapToInt(Asistencia::getMinutosTarde).sum(),
                            (int) lista.stream().filter(this::pendienteRevision).count(),
                            faltas.size(),
                            porMotivo);
                })
                .sorted(Comparator.comparing(ReporteAsistenciaDTO::nombrePersonal))
                .toList();
    }

    @Override
    @Transactional
    public AsistenciaDTO corregir(Long asistenciaId, CorreccionAsistenciaDTO dto, Usuario administrador) {
        Asistencia a = asistenciaRepository.findById(asistenciaId)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de asistencia no encontrado con ID: " + asistenciaId));
        if (!dto.horaSalida().isAfter(dto.horaEntrada())) {
            throw new IllegalArgumentException("La hora de salida debe ser posterior a la de entrada.");
        }
        int descanso = dto.minutosDescanso() != null ? dto.minutosDescanso() : a.getMinutosDescanso();
        if (descanso >= Duration.between(dto.horaEntrada(), dto.horaSalida()).toMinutes()) {
            throw new IllegalArgumentException("El descanso no puede ser igual o mayor que el tiempo del turno.");
        }

        a.setHoraEntrada(dto.horaEntrada());
        a.setHoraSalida(dto.horaSalida());
        a.setMinutosDescanso(descanso);
        a.setInicioDescanso(null);
        a.setEstado(EstadoAsistencia.FINALIZADO);
        LocalDateTime inicio = a.getTurno() != null
                ? HorarioTurno.inicioProgramado(a.getTurno(), dto.horaEntrada())
                : null;
        if (inicio != null && a.getTurno().seTrabaja(inicio.getDayOfWeek())) {
            a.setInicioProgramado(inicio);
            a.setFinProgramado(HorarioTurno.finProgramado(a.getTurno(), inicio));
            a.setMinutosTarde(HorarioTurno.minutosTarde(inicio, a.getTurno().getToleranciaMinutos(), dto.horaEntrada()));
            a.setFecha(inicio.toLocalDate());
        } else {
            // Sin turno o en un día no laboral: solo cuentan las horas
            a.setInicioProgramado(null);
            a.setFinProgramado(null);
            a.setMinutosTarde(0);
            a.setFecha(dto.horaEntrada().toLocalDate());
        }
        recalcularMinutos(a);
        a.setCorregida(true);
        a.setNotaCorreccion(dto.nota().trim());
        a.setCorregidoPor(administrador.getEmail());
        log.info("Asistencia corregida manualmente: asistencia={}, personal={}, por usuario={}",
                a.getId(), a.getPersonal().getId(), administrador.getId());
        return toDTO(asistenciaRepository.save(a));
    }

    @Override
    @Transactional
    public int cerrarTurnosAbandonados() {
        LocalDateTime ahora = LocalDateTime.now(clock);
        int cerrados = 0;
        for (Asistencia a : asistenciaRepository.findByEstadoNot(EstadoAsistencia.FINALIZADO)) {
            if (ahora.isBefore(a.getHoraEntrada().plusHours(HORAS_CIERRE_AUTOMATICO))) continue;

            LocalDateTime salida = salidaAutomatica(a);
            log.info("Salida automática: asistencia={}, personal={}, entrada={}, salida={}",
                    a.getId(), a.getPersonal().getId(), a.getHoraEntrada(), salida);
            a.setInicioDescanso(null);
            a.setHoraSalida(salida);
            a.setEstado(EstadoAsistencia.FINALIZADO);
            a.setCierreAutomatico(true);
            recalcularMinutos(a);
            asistenciaRepository.save(a);
            cerrados++;
        }
        if (cerrados > 0) log.info("Turnos cerrados automáticamente por falta de salida: {}", cerrados);
        return cerrados;
    }

    /**
     * Hora de salida que se registra al cerrar sola una entrada: el fin del turno si cae dentro de las 14 horas
     * (no se inflan horas trabajadas); si no hay turno o es más largo, la entrada más 14 horas.
     */
    static LocalDateTime salidaAutomatica(Asistencia a) {
        LocalDateTime tope = a.getHoraEntrada().plusHours(HORAS_CIERRE_AUTOMATICO);
        LocalDateTime fin = a.getFinProgramado();
        return fin != null && fin.isAfter(a.getHoraEntrada()) && fin.isBefore(tope) ? fin : tope;
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    /**
     * Personal de una planta hoy: el programado (fijos no asignados a otra planta + asignados a ella) y quien tenga
     * una entrada abierta en ella. Sin usuarios inactivos.
     */
    private List<Personal> personalDeHoy(Planta planta, LocalDate hoy) {
        Map<Long, Personal> r = new LinkedHashMap<>();
        programacion.trabajadoresDelDia(planta.getId(), hoy).forEach(p -> r.put(p.getId(), p));
        asistenciaRepository.findByEstadoNot(EstadoAsistencia.FINALIZADO).stream()
                .filter(x -> x.getPlanta() != null && x.getPlanta().getId().equals(planta.getId()))
                .forEach(x -> r.putIfAbsent(x.getPersonal().getId(), x.getPersonal()));
        return r.values().stream().filter(p -> p.getUsuario() == null || p.getUsuario().isActivo()).toList();
    }

    private Optional<Asistencia> turnoAbierto(Personal personal) {
        return asistenciaRepository.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(
                personal.getId(), EstadoAsistencia.FINALIZADO);
    }

    /**
     * Para marcar la entrada el trabajador debe tener registro facial, o haber declarado que no
     * autoriza la biometría (Ley 1581: no se le puede obligar; sus fotos quedan solo como evidencia).
     * La salida no se bloquea, para no dejar turnos abiertos.
     */
    private void exigirRegistroFacial(Personal personal) {
        String estado = biometriaUseCase.estados(List.of(personal.getId()))
                .getOrDefault(personal.getId(), EstadoBiometria.SIN_REGISTRO).estado();
        if (!"REGISTRADO".equals(estado) && !"NO_AUTORIZA".equals(estado)) {
            log.warn("Entrada rechazada: personal={} sin registro facial (estado {})", personal.getId(), estado);
            throw new IllegalStateException(personal.getNombreCompleto()
                    + " no tiene registro facial. Regístralo antes de marcar la entrada.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AsistenciaDTO> buscarPorClave(String claveIdempotencia) {
        if (claveIdempotencia == null || claveIdempotencia.isBlank()) return Optional.empty();
        return marcacionRepository.findByClaveIdempotencia(claveIdempotencia.trim())
                .map(m -> toDTO(m.getAsistencia()));
    }

    /** Si el celular reintenta un envío que ya llegó, se devuelve el registro existente. */
    private Optional<AsistenciaDTO> yaRegistrada(String claveIdempotencia) {
        if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
            throw new IllegalArgumentException("Falta el identificador de la marcación.");
        }
        return marcacionRepository.findByClaveIdempotencia(claveIdempotencia.trim())
                .map(m -> {
                    log.info("Marcación repetida (reenvío del celular) ignorada: marcación={}, asistencia={}",
                            m.getId(), m.getAsistencia().getId());
                    return toDTO(m.getAsistencia());
                });
    }

    /**
     * Hora en que se tomó la foto. Se acepta la del celular (puede llegar tarde si no había señal),
     * salvo que esté en el futuro o sea demasiado vieja; en ese caso se usa la del servidor.
     */
    private LocalDateTime horaCaptura(LocalDateTime capturadoEn) {
        LocalDateTime ahora = LocalDateTime.now(clock);
        if (capturadoEn == null
                || capturadoEn.isAfter(ahora.plusMinutes(5))
                || capturadoEn.isBefore(ahora.minusHours(HORAS_MAX_CAPTURA_PENDIENTE))) {
            if (capturadoEn != null) {
                log.warn("Hora de captura fuera de rango ({}), se usa la del servidor ({})", capturadoEn, ahora);
            }
            return ahora;
        }
        return capturadoEn;
    }

    private void validarFoto(MultipartFile foto) {
        if (foto == null || foto.isEmpty()) {
            throw new IllegalArgumentException("La foto es obligatoria para registrar la asistencia.");
        }
        String nombre = foto.getOriginalFilename() != null ? foto.getOriginalFilename() : "";
        int punto = nombre.lastIndexOf('.');
        String ext = punto >= 0 ? nombre.substring(punto + 1).toLowerCase() : "";
        boolean esImagen = foto.getContentType() != null && foto.getContentType().startsWith("image/");
        if (!esImagen && !EXTENSIONES_FOTO.contains(ext)) {
            throw new IllegalArgumentException("El archivo debe ser una foto.");
        }
    }

    private String subirFoto(Asistencia a, TipoMarcacion tipo, MultipartFile foto) {
        String key = String.format("asistencia/%s/%d/%d_%s_%s.jpg",
                a.getFecha(), a.getPlanta().getId(), a.getPersonal().getId(), tipo.name(), UUID.randomUUID());
        try {
            long inicio = System.currentTimeMillis();
            String ruta = s3StorageService.uploadFile(key, foto);
            log.debug("Foto de {} subida: {} en {} ms", tipo, Trazas.tamano(foto.getSize()), System.currentTimeMillis() - inicio);
            return ruta;
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la foto. Intenta de nuevo.", e);
        }
    }

    /** Minutos trabajados (sin descansos) y extra (lo que supere la duración del turno). */
    static void recalcularMinutos(Asistencia a) {
        long total = Duration.between(a.getHoraEntrada(), a.getHoraSalida()).toMinutes();
        int trabajados = (int) Math.max(0, total - a.getMinutosDescanso());
        a.setMinutosTrabajados(trabajados);
        if (a.getInicioProgramado() != null && a.getFinProgramado() != null) {
            long programados = Duration.between(a.getInicioProgramado(), a.getFinProgramado()).toMinutes();
            a.setMinutosExtra((int) Math.max(0, trabajados - programados));
        } else {
            a.setMinutosExtra(0);
        }
    }

    private MarcacionAsistencia registrarMarcacion(Asistencia a, TipoMarcacion tipo, LocalDateTime cuando, String fotoRuta,
                                                   Usuario encargada, String claveIdempotencia,
                                                   ResultadoVerificacion verificacion,
                                                   UbicacionCelular ubicacion, ResultadoUbicacion enPlanta) {
        MarcacionAsistencia m = new MarcacionAsistencia();
        m.setAsistencia(a);
        m.setTipo(tipo);
        m.setFechaHora(cuando);
        m.setRegistradoEn(LocalDateTime.now(clock));
        m.setFotoRuta(fotoRuta);
        m.setRegistradoPor(encargada.getEmail());
        m.setClaveIdempotencia(claveIdempotencia.trim());
        m.setEstadoVerificacion(verificacion.estado());
        m.setSimilitud(verificacion.similitud());
        m.setMotivoVerificacion(verificacion.motivo());
        if (verificacion.estado() != EstadoVerificacion.PENDIENTE) {
            m.setVerificadoEn(LocalDateTime.now(clock));
        } else if (!tieneRegistroFacial(a.getPersonal())) {
            // Con la verificación apagada: los que no autorizaron no quedan pendientes de comparar
            m.setEstadoVerificacion(EstadoVerificacion.SIN_BIOMETRIA);
            m.setMotivoVerificacion("El trabajador no tiene registro facial vigente.");
        }
        m.setEstadoUbicacion(enPlanta.estado());
        m.setDistanciaMetros(enPlanta.distanciaMetros());
        m.setMotivoUbicacion(enPlanta.motivo());
        if (ubicacion != null) {
            m.setLatitud(ubicacion.latitud());
            m.setLongitud(ubicacion.longitud());
            m.setPrecisionMetros(ubicacion.precisionMetros());
        }
        return marcacionRepository.save(m);
    }

    /** Rechaza si está fuera de la planta; si la ubicación es dudosa, la deja pasar con novedad. */
    private ResultadoUbicacion validarUbicacion(Planta planta, Personal personal, UbicacionCelular ubicacion) {
        try {
            ResultadoUbicacion r = ValidadorUbicacion.validar(planta, ubicacion);
            log.info("Ubicación de la marcación: personal={}, planta={}, distancia={} m, precisión={} m, estado={}{}",
                    personal.getId(), planta.getId(), r.distanciaMetros(),
                    ubicacion != null ? ubicacion.precisionMetros() : null, r.estado(),
                    r.motivo() != null ? " (" + r.motivo() + ")" : "");
            return r;
        } catch (IllegalArgumentException e) {
            log.warn("Marcación rechazada por ubicación: personal={}, planta={}, precisión={} m: {}",
                    personal.getId(), planta.getId(), ubicacion != null ? ubicacion.precisionMetros() : null,
                    e.getMessage());
            throw e;
        }
    }

    private boolean tieneRegistroFacial(Personal personal) {
        EstadoBiometria b = biometriaUseCase.estados(List.of(personal.getId()))
                .getOrDefault(personal.getId(), EstadoBiometria.SIN_REGISTRO);
        return "REGISTRADO".equals(b.estado()) && b.fotosReferencia() > 0;
    }

    private static byte[] bytes(MultipartFile foto) {
        try {
            return foto.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer la foto. Intenta de nuevo.");
        }
    }

    /** Si la marcación llegó tarde (se guardó sin señal en el celular), cuánto tardó. */
    private String retraso(LocalDateTime capturadoEn) {
        long min = Duration.between(capturadoEn, LocalDateTime.now(clock)).toMinutes();
        return min >= 2 ? ", llegó " + min + " min después (sin señal)" : "";
    }

    private boolean pendienteRevision(Asistencia a) {
        return a.isCierreAutomatico() && !a.isCorregida();
    }

    private AsistenciaDTO toDTO(Asistencia a) {
        return toDTOs(List.of(a)).get(0);
    }

    /** Convierte varios registros consultando la verificación de sus marcaciones de una sola vez. */
    private List<AsistenciaDTO> toDTOs(List<Asistencia> registros) {
        if (registros.isEmpty()) return List.of();
        Map<Long, Map<TipoMarcacion, MarcacionAsistencia>> marcaciones = new HashMap<>();
        for (MarcacionAsistencia m : marcacionRepository.findByAsistenciaIdIn(
                registros.stream().map(Asistencia::getId).toList())) {
            marcaciones.computeIfAbsent(m.getAsistencia().getId(), k -> new EnumMap<>(TipoMarcacion.class))
                    .put(m.getTipo(), m);
        }
        return registros.stream()
                .map(a -> toDTO(a, marcaciones.getOrDefault(a.getId(), Map.of())))
                .toList();
    }

    private AsistenciaDTO toDTO(Asistencia a, Map<TipoMarcacion, MarcacionAsistencia> marcaciones) {
        MarcacionAsistencia entrada = marcaciones.get(TipoMarcacion.ENTRADA);
        MarcacionAsistencia salida = marcaciones.get(TipoMarcacion.SALIDA);
        Personal p = a.getPersonal();
        return new AsistenciaDTO(
                a.getId(), p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                a.getPlanta().getNombre(),
                p.getArea() != null ? p.getArea().getNombre() : null,
                a.getTurno() != null ? a.getTurno().getNombre() : null,
                a.getFecha(), a.getEstado(), a.getHoraEntrada(), a.getHoraSalida(),
                a.getInicioProgramado(), a.getFinProgramado(),
                a.getMinutosDescanso(), a.getMinutosTarde(), a.getMinutosTrabajados(), a.getMinutosExtra(),
                s3StorageService.getPresignedUrl(a.getFotoEntradaRuta()),
                s3StorageService.getPresignedUrl(a.getFotoSalidaRuta()),
                a.getEntradaRegistradaPor(), a.getSalidaRegistradaPor(),
                a.isCierreAutomatico(), a.isCorregida(), a.getNotaCorreccion(),
                entrada != null ? entrada.getEstadoVerificacion() : null,
                salida != null ? salida.getEstadoVerificacion() : null,
                entrada != null ? entrada.getEstadoUbicacion() : null,
                salida != null ? salida.getEstadoUbicacion() : null);
    }
}
