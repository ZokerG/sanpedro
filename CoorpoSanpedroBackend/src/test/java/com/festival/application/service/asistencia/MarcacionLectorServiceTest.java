package com.festival.application.service.asistencia;

import com.festival.entity.*;
import com.festival.infrastructure.biometrico.EventoLector;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class MarcacionLectorServiceTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final String HOST = "192.168.1.200";

    LectorBiometricoRepository lectores;
    MarcacionLectorRepository marcaciones;
    PersonalRepository personal;
    AsistenciaRepository asistencias;
    AusenciaRepository ausencias;
    AsignacionRepository asignaciones;
    MarcacionLectorService servicio;
    LectorBiometrico lector;
    Personal ana;
    Planta oficina;

    @BeforeEach
    void preparar() {
        lectores = mock(LectorBiometricoRepository.class);
        marcaciones = mock(MarcacionLectorRepository.class);
        personal = mock(PersonalRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        ausencias = mock(AusenciaRepository.class);
        asignaciones = mock(AsignacionRepository.class);
        servicio = servicioCon(5);

        oficina = new Planta();
        oficina.setId(9L);
        oficina.setNombre("Oficina");
        lector = new LectorBiometrico();
        lector.setId(1L);
        lector.setNombre("Lector oficina");
        lector.setHost(HOST);
        lector.setPlanta(oficina);
        lector.setActivo(true);
        ana = new Personal();
        ana.setId(5L);
        ana.setNumeroDocumento("1003829392");

        when(lectores.findByHost(HOST)).thenReturn(Optional.of(lector));
        when(personal.findByNumeroDocumento("1003829392")).thenReturn(Optional.of(ana));
        when(marcaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(asistencias.save(any())).thenAnswer(i -> i.getArgument(0));
        when(asistencias.findFirstByPersonalIdOrderByHoraEntradaDesc(anyLong())).thenReturn(Optional.empty());
    }

    MarcacionLectorService servicioCon(int minutos) {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-18T23:00:00Z"), BOGOTA);
        return new MarcacionLectorService(lectores, marcaciones, personal, asistencias, ausencias, reloj,
                new com.festival.application.service.programacion.ProgramacionService(asignaciones, personal,
                        mock(PlantaRepository.class), mock(TurnoRepository.class), reloj), minutos);
    }

    static EventoLector huella(long serial, String cedula, String hora) {
        return new EventoLector(5, 38, serial, cedula, OffsetDateTime.parse("2026-12-18T" + hora + ":00-05:00"), "DS-K1T804AMF");
    }

    Asistencia abierta(String entrada) {
        Asistencia a = new Asistencia();
        a.setId(70L);
        a.setPersonal(ana);
        a.setPlanta(oficina);
        a.setEstado(EstadoAsistencia.EN_TURNO);
        a.setHoraEntrada(LocalDateTime.parse("2026-12-18T" + entrada));
        a.setFecha(LocalDate.of(2026, 12, 18));
        when(asistencias.findFirstByPersonalIdOrderByHoraEntradaDesc(5L)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void huellaEnOficina_trabajadorAsignadoAOtraPlanta_entraConNota() {
        Planta funza = new Planta();
        funza.setId(2L);
        funza.setNombre("Funza");
        Asignacion asig = new Asignacion();
        asig.setPersonal(ana);
        asig.setFecha(LocalDate.of(2026, 12, 18));
        asig.setPlanta(funza);
        when(asignaciones.findByPersonalIdAndFecha(5L, LocalDate.of(2026, 12, 18))).thenReturn(Optional.of(asig));

        MarcacionLector m = servicio.registrar(HOST, huella(36, "1003829392", "08:02"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.ENTRADA);
        assertThat(m.getAsistencia().getPlanta()).isSameAs(oficina);
        assertThat(m.getNota()).isEqualTo("Asignado a Funza ese día");
    }

    @Test
    void asignadoALaSedeDelLector_entraConElTurnoAsignado() {
        Turno oficinaManana = new Turno();
        oficinaManana.setId(30L);
        oficinaManana.setNombre("Oficina mañana");
        oficinaManana.setPlanta(oficina);
        oficinaManana.setHoraInicio(java.time.LocalTime.of(8, 0));
        oficinaManana.setHoraFin(java.time.LocalTime.of(16, 0));
        oficinaManana.setToleranciaMinutos(10);
        oficinaManana.setActivo(true);
        Asignacion asig = new Asignacion();
        asig.setPersonal(ana);
        asig.setFecha(LocalDate.of(2026, 12, 18));
        asig.setPlanta(oficina);
        asig.setTurno(oficinaManana);
        when(asignaciones.findByPersonalIdAndFecha(5L, LocalDate.of(2026, 12, 18))).thenReturn(Optional.of(asig));

        MarcacionLector m = servicio.registrar(HOST, huella(36, "1003829392", "08:02"));

        assertThat(m.getAsistencia().getTurno()).isSameAs(oficinaManana);
        assertThat(m.getAsistencia().getInicioProgramado()).isEqualTo(LocalDateTime.parse("2026-12-18T08:00"));
        assertThat(m.getNota()).isNull();
    }

    @Test
    void huellaTrasMedianoche_turnoNocturnoAsignadoAyerALaSede_usaEseTurno() {
        Turno noche = new Turno();
        noche.setId(31L);
        noche.setNombre("Noche oficina");
        noche.setPlanta(oficina);
        noche.setHoraInicio(java.time.LocalTime.of(22, 0));
        noche.setHoraFin(java.time.LocalTime.of(6, 0));
        noche.setToleranciaMinutos(10);
        noche.setActivo(true);
        Asignacion ayer = new Asignacion();
        ayer.setPersonal(ana);
        ayer.setFecha(LocalDate.of(2026, 12, 17));
        ayer.setPlanta(oficina);
        ayer.setTurno(noche);
        when(asignaciones.findByPersonalIdAndFecha(5L, LocalDate.of(2026, 12, 17))).thenReturn(Optional.of(ayer));

        MarcacionLector m = servicio.registrar(HOST, huella(36, "1003829392", "00:15"));

        assertThat(m.getAsistencia().getTurno()).isSameAs(noche);
        assertThat(m.getNota()).isNull();
    }

    @Test
    void sinEntradaAbierta_registraEntradaEnLaSedeDelLector() {
        MarcacionLector m = servicio.registrar(HOST, huella(36, "1003829392", "08:02"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.ENTRADA);
        Asistencia a = m.getAsistencia();
        assertThat(a.getEstado()).isEqualTo(EstadoAsistencia.EN_TURNO);
        assertThat(a.getPlanta()).isSameAs(oficina);
        assertThat(a.getHoraEntrada()).isEqualTo(LocalDateTime.parse("2026-12-18T08:02"));
        assertThat(a.getFecha()).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(a.getEntradaRegistradaPor()).isEqualTo("Lector oficina");
        assertThat(m.getPersonal()).isSameAs(ana);
        assertThat(m.getSerialEvento()).isEqualTo(36L);
        assertThat(m.getMetodo()).isEqualTo("HUELLA");
        assertThat(lector.getUltimoSerial()).isEqualTo(36L);
        assertThat(lector.getUltimoEvento()).isEqualTo(LocalDateTime.parse("2026-12-18T08:02"));
    }

    @Test
    void conEntradaAbierta_registraSalidaYMinutos() {
        Asistencia a = abierta("08:00");
        MarcacionLector m = servicio.registrar(HOST, huella(40, "1003829392", "16:00"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.SALIDA);
        assertThat(a.getEstado()).isEqualTo(EstadoAsistencia.FINALIZADO);
        assertThat(a.getHoraSalida()).isEqualTo(LocalDateTime.parse("2026-12-18T16:00"));
        assertThat(a.getMinutosTrabajados()).isEqualTo(480);
        assertThat(a.getSalidaRegistradaPor()).isEqualTo("Lector oficina");
        assertThat(m.getAsistencia()).isSameAs(a);
    }

    @Test
    void dosHuellasEnMenosDe5Minutos_laSegundaEsRepetida() {
        Asistencia a = abierta("08:00");
        MarcacionLector m = servicio.registrar(HOST, huella(41, "1003829392", "08:03"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.REPETIDA);
        assertThat(a.getEstado()).isEqualTo(EstadoAsistencia.EN_TURNO);
        assertThat(a.getHoraSalida()).isNull();
    }

    @Test
    void huellaJustoDespuesDeLaSalida_esRepetidaYNoAbreOtraEntrada() {
        Asistencia a = abierta("08:00");
        a.setEstado(EstadoAsistencia.FINALIZADO);
        a.setHoraSalida(LocalDateTime.parse("2026-12-18T16:00"));
        MarcacionLector m = servicio.registrar(HOST, huella(42, "1003829392", "16:02"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.REPETIDA);
        verify(asistencias, never()).save(any());
    }

    @Test
    void huellaAnteriorALaUltimaMarcacion_quedaFueraDeOrden() {
        abierta("08:00");
        MarcacionLector m = servicio.registrar(HOST, huella(43, "1003829392", "07:50"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.FUERA_DE_ORDEN);
        verify(asistencias, never()).save(any());
    }

    @Test
    void cedulaQueNoExiste_quedaNoReconocida() {
        MarcacionLector m = servicio.registrar(HOST, huella(44, "777", "08:00"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.NO_RECONOCIDA);
        assertThat(m.getCedula()).isEqualTo("777");
        assertThat(m.getPersonal()).isNull();
        verify(asistencias, never()).save(any());
    }

    @Test
    void lectorNoRegistrado_seGuardaSinTocarAsistencia() {
        MarcacionLector m = servicio.registrar("10.0.0.9", huella(45, "1003829392", "08:00"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.LECTOR_NO_REGISTRADO);
        assertThat(m.getLector()).isNull();
        verify(asistencias, never()).save(any());
    }

    @Test
    void lectorInactivo_seTrataComoNoRegistrado() {
        lector.setActivo(false);
        assertThat(servicio.registrar(HOST, huella(46, "1003829392", "08:00")).getResultado())
                .isEqualTo(ResultadoMarcacionLector.LECTOR_NO_REGISTRADO);
    }

    @Test
    void eventoYaRecibido_noSeDuplica() {
        MarcacionLector previa = new MarcacionLector();
        previa.setResultado(ResultadoMarcacionLector.ENTRADA);
        when(marcaciones.findByHostAndSerialEvento(HOST, 36L)).thenReturn(Optional.of(previa));

        assertThat(servicio.registrar(HOST, huella(36, "1003829392", "08:02"))).isSameAs(previa);
        verify(marcaciones, never()).save(any());
        verify(asistencias, never()).save(any());
    }

    @Test
    void conAusenciaRegistrada_igualRegistraLaEntradaYDejaNota() {
        when(ausencias.existsByPersonalIdAndFecha(5L, LocalDate.of(2026, 12, 18))).thenReturn(true);
        MarcacionLector m = servicio.registrar(HOST, huella(47, "1003829392", "08:00"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.ENTRADA);
        assertThat(m.getNota()).contains("ausencia");
    }

    @Test
    void horaDelLectorEnOtraZona_seConvierteABogota() {
        EventoLector china = new EventoLector(5, 38, 48L, "1003829392", OffsetDateTime.parse("2026-12-18T21:00:00+08:00"), null);
        assertThat(servicio.registrar(HOST, china).getFechaHora()).isEqualTo(LocalDateTime.parse("2026-12-18T08:00"));
    }

    @Test
    void margenConfigurable_con2Minutos_unaHuellaA3MinutosYaEsSalida() {
        Asistencia a = abierta("08:00");
        MarcacionLector m = servicioCon(2).registrar(HOST, huella(49, "1003829392", "08:03"));

        assertThat(m.getResultado()).isEqualTo(ResultadoMarcacionLector.SALIDA);
        assertThat(a.getMinutosTrabajados()).isEqualTo(3);
    }

    @Test
    void margenMenorA1_seTomaComo1() {
        assertThat(servicioCon(0).minutosEntreMarcaciones()).isEqualTo(1);
        assertThat(servicioCon(-3).minutosEntreMarcaciones()).isEqualTo(1);
    }
}
