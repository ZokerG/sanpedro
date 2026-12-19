package com.festival.application.service.asistencia;

import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.application.dto.verificacion.ResultadoVerificacion;
import com.festival.application.service.programacion.ProgramacionService;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** La app de la encargada y la asistencia obedecen la programación del día. Hoy: martes 22/12, 2:30 p. m. */
class AsistenciaProgramacionTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final LocalDate MARTES = LocalDate.of(2026, 12, 22);

    PlantaRepository plantas;
    PersonalRepository personal;
    AsistenciaRepository asistencias;
    MarcacionAsistenciaRepository marcaciones;
    AsignacionRepository asignacionesRepo;
    AusenciaRepository ausencias;
    AsistenciaServiceImpl servicio;
    Planta palermo, funza;
    Turno mananaPalermo, tardeFunza;
    Personal ana, beto;
    Usuario encargada;
    final MockMultipartFile foto = new MockMultipartFile("foto", "f.jpg", "image/jpeg", new byte[]{1, 2, 3});

    @BeforeEach
    void preparar() throws Exception {
        plantas = mock(PlantaRepository.class);
        personal = mock(PersonalRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        marcaciones = mock(MarcacionAsistenciaRepository.class);
        asignacionesRepo = mock(AsignacionRepository.class);
        ausencias = mock(AusenciaRepository.class);
        BiometriaUseCase biometria = mock(BiometriaUseCase.class);
        VerificacionUseCase verificacion = mock(VerificacionUseCase.class);
        S3StorageService s3 = mock(S3StorageService.class);
        Clock clock = Clock.fixed(MARTES.atTime(14, 30).atZone(BOGOTA).toInstant(), BOGOTA);
        ProgramacionService programacion = new ProgramacionService(asignacionesRepo, personal, plantas,
                mock(TurnoRepository.class), clock);
        AccesoEncargada acceso = new AccesoEncargada(plantas, personal, programacion, asistencias);
        servicio = new AsistenciaServiceImpl(asistencias, marcaciones, personal, acceso, biometria, verificacion, s3,
                ausencias, clock, programacion);

        palermo = planta(1L, "Palermo", 4.0, -75.0);
        funza = planta(2L, "Funza", 5.0, -74.0);
        mananaPalermo = turno(10L, "Mañana", palermo, 6, 14);
        tardeFunza = turno(20L, "Tarde", funza, 14, 22);
        ana = persona(5L, "Ana");
        beto = persona(6L, "Beto");
        encargada = new Usuario();
        encargada.setId(9L);
        encargada.setEmail("encargada@x.com");
        Rol rol = new Rol();
        rol.setNombre(Roles.ENCARGADO_PLANTA);
        encargada.setRol(rol);

        Asignacion asig = new Asignacion();
        asig.setPersonal(ana);
        asig.setFecha(MARTES);
        asig.setPlanta(funza);
        asig.setTurno(tardeFunza);
        asig.setActualizadaEn(MARTES.atTime(8, 0));

        when(plantas.findAsignada(9L, 1L)).thenReturn(Optional.of(palermo));
        when(plantas.findAsignada(9L, 2L)).thenReturn(Optional.of(funza));
        when(personal.findById(5L)).thenReturn(Optional.of(ana));
        when(personal.findById(6L)).thenReturn(Optional.of(beto));
        when(personal.findByPlantaId(1L)).thenReturn(List.of(ana, beto));
        when(personal.findByPlantaId(2L)).thenReturn(List.of());
        when(personal.findAll()).thenReturn(List.of(ana, beto));
        when(asignacionesRepo.findByPersonalIdAndFecha(5L, MARTES)).thenReturn(Optional.of(asig));
        when(asignacionesRepo.findByFechaBetween(MARTES, MARTES)).thenReturn(List.of(asig));
        when(biometria.estados(any())).thenReturn(Map.of(5L, new EstadoBiometria("REGISTRADO", 3),
                6L, new EstadoBiometria("REGISTRADO", 3)));
        when(verificacion.verificarAlMarcar(any(), any()))
                .thenReturn(new ResultadoVerificacion(EstadoVerificacion.VERIFICADA, 99.0, null));
        when(s3.uploadFile(anyString(), any())).thenReturn("ruta.jpg");
        when(asistencias.save(any())).thenAnswer(i -> {
            Asistencia a = i.getArgument(0);
            if (a.getId() == null) a.setId(100L);
            return a;
        });
        when(marcaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(marcaciones.findByAsistenciaIdIn(any())).thenReturn(List.of());
    }

    static Planta planta(Long id, String nombre, double lat, double lon) {
        Planta p = new Planta(nombre);
        p.setId(id);
        p.setActiva(true);
        p.setLatitud(lat);
        p.setLongitud(lon);
        p.setRadioMetros(150);
        return p;
    }

    static Turno turno(Long id, String nombre, Planta p, int desde, int hasta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setPlanta(p);
        t.setHoraInicio(LocalTime.of(desde, 0));
        t.setHoraFin(LocalTime.of(hasta, 0));
        t.setToleranciaMinutos(10);
        t.setActivo(true);
        return t;
    }

    Personal persona(Long id, String nombre) {
        Personal p = new Personal();
        p.setId(id);
        p.setPrimerNombre(nombre);
        p.setPrimerApellido("Prueba");
        p.setPlanta(palermo);
        p.setTurno(mananaPalermo);
        return p;
    }

    static UbicacionCelular cerca(Planta p) {
        return new UbicacionCelular(p.getLatitud() + 0.0003, p.getLongitud(), 10.0, false);
    }

    @Test
    void listaDeFunza_elMartes_incluyeAAna() {
        var t = servicio.obtenerPlantaEncargada(encargada, 2L).trabajadores();
        assertThat(t).singleElement().satisfies(x -> {
            assertThat(x.personalId()).isEqualTo(5L);
            assertThat(x.turnoNombre()).isEqualTo("Tarde");
        });
        assertThat(servicio.misPlantas(encargada)).isNotNull();
    }

    @Test
    void listaDePalermo_elMartes_noIncluyeAAna() {
        var t = servicio.obtenerPlantaEncargada(encargada, 1L).trabajadores();
        assertThat(t).extracting(x -> x.personalId()).containsExactly(6L);
    }

    @Test
    void encargadaDePalermo_marcaAAnaElMartes_403() {
        assertThatThrownBy(() -> servicio.marcarEntrada(encargada, 1L, cerca(palermo), 5L, foto, "c1", null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("no está programado hoy en esta planta");
        verify(asistencias, never()).save(any());
    }

    @Test
    void entradaEnFunza_guardaPlantaYTurnoAsignados() {
        servicio.marcarEntrada(encargada, 2L, cerca(funza), 5L, foto, "c2", null);
        ArgumentCaptor<Asistencia> a = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistencias, atLeastOnce()).save(a.capture());
        Asistencia guardada = a.getValue();
        assertThat(guardada.getPlanta()).isSameAs(funza);
        assertThat(guardada.getTurno()).isSameAs(tardeFunza);
        assertThat(guardada.getInicioProgramado()).isEqualTo(MARTES.atTime(14, 0));
        ArgumentCaptor<MarcacionAsistencia> m = ArgumentCaptor.forClass(MarcacionAsistencia.class);
        verify(marcaciones).save(m.capture());
        assertThat(m.getValue().getEstadoUbicacion()).isEqualTo(EstadoUbicacion.VERIFICADA);
    }

    @Test
    void salida_turnoNocturnoCruzaMedianoche_cierraEnLaPlantaDeLaEntrada() {
        Asistencia abierta = new Asistencia();
        abierta.setId(50L);
        abierta.setPersonal(ana);
        abierta.setPlanta(palermo);
        abierta.setFecha(MARTES.minusDays(1));
        abierta.setHoraEntrada(MARTES.minusDays(1).atTime(22, 0));
        abierta.setEstado(EstadoAsistencia.EN_TURNO);
        when(asistencias.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(5L, EstadoAsistencia.FINALIZADO))
                .thenReturn(Optional.of(abierta));

        servicio.marcarSalida(encargada, 1L, cerca(palermo), 5L, foto, "c3", null);

        assertThat(abierta.getEstado()).isEqualTo(EstadoAsistencia.FINALIZADO);
        ArgumentCaptor<MarcacionAsistencia> m = ArgumentCaptor.forClass(MarcacionAsistencia.class);
        verify(marcaciones).save(m.capture());
        assertThat(m.getValue().getEstadoUbicacion()).isEqualTo(EstadoUbicacion.VERIFICADA);
    }

    @Test
    void ausentes_usanPlantaYTurnoProgramados() {
        when(ausencias.buscarEnRango(any(), any(), any())).thenReturn(List.of());
        var enFunza = servicio.obtenerDia(MARTES, 2L).listaAusentes();
        var enPalermo = servicio.obtenerDia(MARTES, 1L).listaAusentes();
        assertThat(enFunza).singleElement().satisfies(x -> {
            assertThat(x.personalId()).isEqualTo(5L);
            assertThat(x.turnoNombre()).isEqualTo("Tarde");
            assertThat(x.plantaNombre()).isEqualTo("Funza");
        });
        assertThat(enPalermo).extracting(x -> x.personalId()).containsExactly(6L);
    }

    /** Lunes: Ana asignada a Funza en turno noche 22:00–06:00. Martes: sin asignación (su planta fija es Palermo). */
    Turno nocheLunesEnFunza() {
        Turno noche = turno(30L, "Noche", funza, 22, 6);
        Asignacion lunes = new Asignacion();
        lunes.setPersonal(ana);
        lunes.setFecha(MARTES.minusDays(1));
        lunes.setPlanta(funza);
        lunes.setTurno(noche);
        lunes.setActualizadaEn(MARTES.minusDays(1).atTime(8, 0));
        when(asignacionesRepo.findByPersonalIdAndFecha(5L, MARTES)).thenReturn(Optional.empty());
        when(asignacionesRepo.findByFechaBetween(MARTES, MARTES)).thenReturn(List.of());
        when(asignacionesRepo.findByPersonalIdAndFecha(5L, MARTES.minusDays(1))).thenReturn(Optional.of(lunes));
        return noche;
    }

    @Test
    void entradaTardeDeTurnoNocturno_trasMedianoche_usaLaAsignacionDeAyer() {
        Turno noche = nocheLunesEnFunza();
        servicio.marcarEntrada(encargada, 2L, cerca(funza), 5L, foto, "c10", MARTES.atTime(0, 15));
        ArgumentCaptor<Asistencia> a = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistencias, atLeastOnce()).save(a.capture());
        assertThat(a.getValue().getPlanta()).isSameAs(funza);
        assertThat(a.getValue().getTurno()).isSameAs(noche);
        assertThat(a.getValue().getInicioProgramado()).isEqualTo(MARTES.minusDays(1).atTime(22, 0));
    }

    @Test
    void marcacionSinSenal_deAnoche_sincronizadaHoy_seAceptaEnLaPlantaDeAnoche() {
        Turno noche = nocheLunesEnFunza();
        servicio.marcarEntrada(encargada, 2L, cerca(funza), 5L, foto, "c11", MARTES.minusDays(1).atTime(21, 55));
        ArgumentCaptor<Asistencia> a = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistencias, atLeastOnce()).save(a.capture());
        assertThat(a.getValue().getPlanta()).isSameAs(funza);
        assertThat(a.getValue().getTurno()).isSameAs(noche);
    }

    @Test
    void encargadaDePalermo_noVeNiMarcaAAnaAsignadaAFunzaHoy() {
        assertThatThrownBy(() -> servicio.marcarSalida(encargada, 1L, cerca(palermo), 5L, foto, "c12", null))
                .isInstanceOf(AccessDeniedException.class);
    }
}
