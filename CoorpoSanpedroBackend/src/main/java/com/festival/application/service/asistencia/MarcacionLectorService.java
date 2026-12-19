package com.festival.application.service.asistencia;

import com.festival.application.service.programacion.ProgramacionService;

import com.festival.entity.*;
import com.festival.infrastructure.biometrico.EventoLector;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Convierte cada huella del lector en entrada o salida (regla A): sin entrada abierta es entrada; con entrada
 * abierta es salida. Sin foto, ubicación ni rostro: la huella es la verificación. Toda huella queda guardada
 * con su resultado, aunque no cambie la asistencia.
 */
@Slf4j
@Service
public class MarcacionLectorService {


    private final LectorBiometricoRepository lectores;
    private final MarcacionLectorRepository marcaciones;
    private final PersonalRepository personalRepository;
    private final AsistenciaRepository asistencias;
    private final AusenciaRepository ausencias;
    private final Clock clock;
    private final ProgramacionService programacion;
    /** Huellas del mismo trabajador más seguidas que esto se toman como repetidas (HIK_MINUTOS_ENTRE_MARCACIONES). */
    private final Duration minimoEntreMarcaciones;

    public MarcacionLectorService(LectorBiometricoRepository lectores, MarcacionLectorRepository marcaciones,
                                  PersonalRepository personalRepository, AsistenciaRepository asistencias,
                                  AusenciaRepository ausencias, Clock clock, ProgramacionService programacion,
                                  @Value("${app.hikvision.minutos-entre-marcaciones:5}") int minutosEntreMarcaciones) {
        this.lectores = lectores;
        this.marcaciones = marcaciones;
        this.personalRepository = personalRepository;
        this.asistencias = asistencias;
        this.ausencias = ausencias;
        this.clock = clock;
        this.programacion = programacion;
        if (minutosEntreMarcaciones < 1) {
            log.warn("Lector: HIK_MINUTOS_ENTRE_MARCACIONES={} no es válido, se usa 1 minuto", minutosEntreMarcaciones);
        }
        this.minimoEntreMarcaciones = Duration.ofMinutes(Math.max(1, minutosEntreMarcaciones));
    }

    public int minutosEntreMarcaciones() {
        return (int) minimoEntreMarcaciones.toMinutes();
    }

    @Transactional
    public MarcacionLector registrar(String host, EventoLector evento) {
        if (evento.serial() != null) {
            Optional<MarcacionLector> previa = marcaciones.findByHostAndSerialEvento(host, evento.serial());
            if (previa.isPresent()) {
                log.debug("Lector: evento repetido host={} serial={}, se ignora", host, evento.serial());
                return previa.get();
            }
        }
        LocalDateTime cuando = evento.fechaHora().atZoneSameInstant(clock.getZone()).toLocalDateTime();

        MarcacionLector m = new MarcacionLector();
        m.setHost(host);
        m.setSerialEvento(evento.serial());
        m.setCedula(evento.cedula());
        m.setFechaHora(cuando);
        m.setMetodo(evento.metodo());

        LectorBiometrico lector = lectores.findByHost(host).filter(LectorBiometrico::isActivo).orElse(null);
        if (lector == null) {
            m.setResultado(ResultadoMarcacionLector.LECTOR_NO_REGISTRADO);
            log.warn("Lector: huella de un lector no registrado o inactivo host={} serial={}", host, evento.serial());
            return marcaciones.save(m);
        }
        m.setLector(lector);
        if (evento.serial() != null && (lector.getUltimoSerial() == null || evento.serial() > lector.getUltimoSerial())) {
            lector.setUltimoSerial(evento.serial());
            lector.setUltimoEvento(cuando);
        }

        Personal p = personalRepository.findByNumeroDocumento(evento.cedula()).orElse(null);
        if (p == null) {
            m.setResultado(ResultadoMarcacionLector.NO_RECONOCIDA);
            log.warn("Lector: cédula no reconocida {} serial={}", Trazas.documento(evento.cedula()), evento.serial());
            return marcaciones.save(m);
        }
        m.setPersonal(p);
        aplicar(m, lector, p, cuando);
        log.info("Lector: {} personal={} hora={} serial={} asistencia={}", m.getResultado(), p.getId(), cuando,
                evento.serial(), m.getAsistencia() != null ? m.getAsistencia().getId() : "-");
        return marcaciones.save(m);
    }

    private void aplicar(MarcacionLector m, LectorBiometrico lector, Personal p, LocalDateTime cuando) {
        Asistencia ultima = asistencias.findFirstByPersonalIdOrderByHoraEntradaDesc(p.getId()).orElse(null);
        boolean abierta = ultima != null && ultima.getEstado() != EstadoAsistencia.FINALIZADO;
        // Última hora conocida del trabajador: su entrada si sigue abierta, o su salida
        LocalDateTime referencia = ultima == null ? null : abierta ? ultima.getHoraEntrada() : ultima.getHoraSalida();

        if (referencia != null && cuando.isBefore(referencia)) {
            m.setResultado(ResultadoMarcacionLector.FUERA_DE_ORDEN);
            m.setAsistencia(ultima);
            m.setNota("Llegó con hora anterior a la última marcación del trabajador");
            return;
        }
        if (referencia != null && Duration.between(referencia, cuando).compareTo(minimoEntreMarcaciones) < 0) {
            m.setResultado(ResultadoMarcacionLector.REPETIDA);
            m.setAsistencia(ultima);
            return;
        }
        if (abierta) {
            salida(ultima, lector, cuando);
            m.setResultado(ResultadoMarcacionLector.SALIDA);
            m.setAsistencia(ultima);
        } else {
            Asistencia a = entrada(lector, p, cuando);
            m.setResultado(ResultadoMarcacionLector.ENTRADA);
            m.setAsistencia(a);
            List<String> notas = new ArrayList<>();
            if (ausencias.existsByPersonalIdAndFecha(p.getId(), a.getFecha())) {
                notas.add("Tenía una ausencia registrada ese día: revisar");
            }
            // Programado en otra planta ese día: la asistencia queda en la sede del lector, con nota para revisar
            ProgramacionService.PlantaDelDia delDia = programacion.plantaDeLaMarca(p, a.getHoraEntrada());
            if (delDia.asignada() && delDia.planta() != null && lector.getPlanta() != null
                    && !delDia.planta().getId().equals(lector.getPlanta().getId())) {
                notas.add("Asignado a " + delDia.planta().getNombre() + " ese día");
            }
            if (!notas.isEmpty()) m.setNota(String.join(" · ", notas));
        }
    }

    private Asistencia entrada(LectorBiometrico lector, Personal p, LocalDateTime cuando) {
        Asistencia a = new Asistencia();
        a.setPersonal(p);
        a.setPlanta(lector.getPlanta());
        a.setEstado(EstadoAsistencia.EN_TURNO);
        a.setHoraEntrada(cuando);
        a.setEntradaRegistradaPor(lector.getNombre());
        // Si ese día está programado en la sede del lector, manda el turno asignado
        ProgramacionService.PlantaDelDia delDia = programacion.plantaDeLaMarca(p, cuando);
        boolean asignadoAqui = delDia.asignada() && delDia.planta() != null && lector.getPlanta() != null
                && delDia.planta().getId().equals(lector.getPlanta().getId());
        Turno turno = asignadoAqui ? delDia.turno() : p.getTurno();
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
        return asistencias.save(a);
    }

    private void salida(Asistencia a, LectorBiometrico lector, LocalDateTime cuando) {
        if (a.getInicioDescanso() != null) {
            // Salió estando en descanso: el descanso termina con la salida
            a.setMinutosDescanso(a.getMinutosDescanso() + (int) Duration.between(a.getInicioDescanso(), cuando).toMinutes());
            a.setInicioDescanso(null);
        }
        a.setHoraSalida(cuando);
        a.setEstado(EstadoAsistencia.FINALIZADO);
        a.setSalidaRegistradaPor(lector.getNombre());
        AsistenciaServiceImpl.recalcularMinutos(a);
        asistencias.save(a);
    }
}
