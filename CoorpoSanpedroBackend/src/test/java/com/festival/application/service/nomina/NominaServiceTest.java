package com.festival.application.service.nomina;

import com.festival.application.dto.nomina.*;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NominaServiceTest {

    NominaRepository nominas;
    PersonalRepository personal;
    AsistenciaRepository asistencias;
    ConfigNominaRepository config;
    NominaService servicio;
    List<Nomina> tabla = new ArrayList<>();
    Usuario superAdmin = usuario(1L, "SUPER_ADMIN");
    Usuario contador = usuario(2L, "TRABAJADOR");
    Personal ana, beto, carla;

    static Usuario usuario(long id, String rol) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail("u" + id + "@empresa.com");
        u.setRol(new Rol(rol));
        u.setActivo(true);
        return u;
    }

    static Personal persona(long id, String nombre, FormaPagoNomina forma, String valor) {
        Personal p = new Personal();
        p.setId(id);
        p.setPrimerNombre(nombre);
        p.setPrimerApellido("Pérez");
        p.setFormaPagoNomina(forma);
        p.setValorPago(valor == null ? null : new BigDecimal(valor));
        return p;
    }

    static Asistencia jornada(Personal p, String entrada, String salida, int extra) {
        Asistencia a = new Asistencia();
        a.setPersonal(p);
        a.setHoraEntrada(LocalDateTime.parse(entrada));
        a.setHoraSalida(salida == null ? null : LocalDateTime.parse(salida));
        a.setFecha(a.getHoraEntrada().toLocalDate());
        a.setMinutosExtra(extra);
        return a;
    }

    com.festival.infrastructure.persistence.repository.AsignacionRepository asignaciones;

    /** Ana trabajó lun 10, mar 11, mié 12, vie 14 y sáb 15 (el 13 es domingo). */
    void anaDesdeElDiez() {
        List<Asistencia> suyas = new ArrayList<>();
        for (int d : new int[]{10, 11, 12, 14, 15}) {
            Asistencia a = jornada(ana, "2026-12-%02dT08:00".formatted(d), "2026-12-%02dT15:00".formatted(d), 0);
            a.setMinutosTrabajados(420);
            suyas.add(a);
        }
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(suyas);
        when(asistencias.primeraJornada(10L)).thenReturn(LocalDate.of(2026, 12, 10));
        when(personal.findAll()).thenReturn(List.of(ana));
    }

    void asignadaEl(int dia) {
        Asignacion x = new Asignacion();
        x.setPersonal(ana);
        x.setFecha(LocalDate.of(2026, 12, dia));
        when(asignaciones.findByPersonalIdAndFechaBetween(eq(10L), any(), any())).thenReturn(List.of(x));
    }

    @Test
    void diaAsignadoSinAsistencia_esFalta() {
        anaDesdeElDiez();
        asignadaEl(13);                                            // domingo asignado, no fue
        LiquidacionDTO a = crear().liquidaciones().get(0);
        assertThat(a.faltas()).extracting(LiquidacionDTO.Falta::fecha).containsExactly(LocalDate.of(2026, 12, 13));
    }

    @Test
    void diaAsignadoConAsistencia_noEsFalta() {
        anaDesdeElDiez();
        asignadaEl(12);
        assertThat(crear().liquidaciones().get(0).faltas()).isEmpty();
    }

    @BeforeEach
    void setUp() {
        nominas = mock(NominaRepository.class);
        asignaciones = mock(com.festival.infrastructure.persistence.repository.AsignacionRepository.class);
        personal = mock(PersonalRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        config = mock(ConfigNominaRepository.class);
        when(config.findById(ConfigNomina.ID)).thenReturn(Optional.of(new ConfigNomina()));
        when(nominas.findAll()).thenReturn(tabla);
        when(nominas.save(any())).thenAnswer(i -> {
            Nomina n = i.getArgument(0);
            if (n.getId() == null) { n.setId((long) tabla.size() + 1); tabla.add(n); }
            long k = 1;
            for (LiquidacionNomina l : n.getLiquidaciones()) if (l.getId() == null) l.setId(n.getId() * 100 + k++);
            return n;
        });
        when(nominas.findById(any())).thenAnswer(i -> tabla.stream().filter(n -> n.getId().equals(i.getArgument(0))).findFirst());
        ana = persona(10L, "Ana", FormaPagoNomina.SALARIO, "2100000");
        beto = persona(11L, "Beto", FormaPagoNomina.DIA, "80000");
        carla = persona(12L, "Carla", null, null);
        when(personal.findAll()).thenReturn(List.of(ana, beto, carla));
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(List.of(
                jornada(ana, "2026-12-02T08:00", "2026-12-02T15:00", 0),
                jornada(beto, "2026-12-14T08:00", "2026-12-14T16:00", 0),
                jornada(beto, "2026-12-15T08:00", null, 0)));   // abierta: no cuenta
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        LiquidacionNominaRepository liqs = mock(LiquidacionNominaRepository.class);
        when(liqs.findById(any())).thenAnswer(i -> tabla.stream().flatMap(n -> n.getLiquidaciones().stream())
                .filter(l -> l.getId().equals(i.getArgument(0))).findFirst());
        servicio = new NominaService(nominas, liqs, mock(NovedadNominaRepository.class),
                personal, asistencias, config, mock(PlantaRepository.class), clock, asignaciones);
    }

    NominaDetalleDTO crear() {
        return servicio.crear(new NuevaNominaDTO(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), null), contador);
    }

    @Test
    void crear_liquidaALosQueTienenFormaDePago_yAvisaLosOmitidos() {
        NominaDetalleDTO d = crear();
        assertThat(d.liquidaciones()).extracting(LiquidacionDTO::nombre).containsExactly("Ana Pérez", "Beto Pérez");
        assertThat(d.omitidos()).containsExactly("Carla Pérez");
        LiquidacionDTO b = d.liquidaciones().get(1);
        assertThat(b.diasTrabajados()).isEqualTo(1);           // la jornada abierta no cuenta
        assertThat(b.neto()).isEqualByComparingTo("80000");
        assertThat(d.totalNeto()).isEqualByComparingTo(d.liquidaciones().get(0).neto().add(new BigDecimal("80000")));
        assertThat(d.estado()).isEqualTo(EstadoNomina.BORRADOR);
    }

    @Test
    void periodoQueSeCruza_seRechaza() {
        crear();
        assertThatThrownBy(() -> servicio.crear(new NuevaNominaDTO(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20), null), contador))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("Ya existe una nómina que cubre esas fechas");
    }

    @Test
    void novedades_cambianElNeto() {
        NominaDetalleDTO d = crear();
        LiquidacionDTO b = d.liquidaciones().get(1);
        d = servicio.agregarNovedad(b.id(), new NovedadRequestDTO(NovedadNomina.Tipo.BONIFICACION, "Bono", new BigDecimal("20000")), contador);
        d = servicio.agregarNovedad(b.id(), new NovedadRequestDTO(NovedadNomina.Tipo.DESCUENTO, "Anticipo", new BigDecimal("5000")), contador);
        assertThat(d.liquidaciones().get(1).neto()).isEqualByComparingTo("95000");
    }

    @Test
    void flujo_aprobarSoloSuperAdmin_pagarSoloAprobada_yPagadaNoSeToca() {
        long id = crear().id();
        assertThatThrownBy(() -> servicio.pagar(id, LocalDate.of(2026, 12, 16), contador))
                .isInstanceOf(IllegalStateException.class).hasMessage("La nómina debe estar aprobada para marcarla como pagada.");
        assertThatThrownBy(() -> servicio.aprobar(id, contador)).isInstanceOf(AccessDeniedException.class);
        servicio.aprobar(id, superAdmin);
        assertThatThrownBy(() -> servicio.recalcular(id, contador))
                .isInstanceOf(IllegalStateException.class).hasMessage("Solo se puede cambiar una nómina en borrador.");
        NominaDetalleDTO d = servicio.pagar(id, LocalDate.of(2026, 12, 16), contador);
        assertThat(d.estado()).isEqualTo(EstadoNomina.PAGADA);
        assertThatThrownBy(() -> servicio.eliminar(id, superAdmin)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void salarioSinTurno_descuentaFaltas_extraSobreJornadaDiaria_yJustificarLasPaga() {
        Asistencia larga = jornada(ana, "2026-12-15T22:21", "2026-12-16T12:21", 0);
        larga.setMinutosTrabajados(840);                       // 14 h, sin turno programado
        Asistencia error = jornada(ana, "2026-12-14T20:32:10", "2026-12-14T20:32:50", 0);
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(List.of(larga, error));
        when(personal.findAll()).thenReturn(List.of(ana));

        LiquidacionDTO a = crear().liquidaciones().get(0);
        // Lunes a sábado del 1 al 15 sin el festivo del 8 = 12 días laborales; trabajó solo el 15
        assertThat(a.sinTurno()).isTrue();
        assertThat(a.faltas()).hasSize(11).noneMatch(LiquidacionDTO.Falta::justificada);
        assertThat(a.registrosCortos()).containsExactly(LocalDate.of(2026, 12, 14));
        assertThat(a.diasTrabajados()).isEqualTo(1);
        assertThat(a.diasPagados()).isEqualTo(4);              // 15 − 11 faltas
        assertThat(a.basico()).isEqualByComparingTo("280000"); // 2.100.000 × 4 / 30
        assertThat(a.minutos().extra()).isEqualTo(420);        // 14 h − 7 h de jornada diaria

        NominaDetalleDTO d = servicio.justificarFaltas(a.id(), List.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2)), contador);
        LiquidacionDTO b = d.liquidaciones().get(0);
        assertThat(b.diasPagados()).isEqualTo(6);
        assertThat(b.faltas()).filteredOn(LiquidacionDTO.Falta::justificada).hasSize(2);
        assertThatThrownBy(() -> servicio.justificarFaltas(a.id(), List.of(LocalDate.of(2026, 12, 15)), contador))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ingresoAMitadDeQuincena_seCuentaDesdeSuPrimeraJornada_sinFaltasAntes() {
        List<Asistencia> suyas = new ArrayList<>();
        for (int d : new int[]{10, 11, 12, 14, 15}) {             // lun a sáb desde el 10 (el 13 es domingo)
            Asistencia a = jornada(ana, "2026-12-%02dT08:00".formatted(d), "2026-12-%02dT15:00".formatted(d), 0);
            a.setMinutosTrabajados(420);
            suyas.add(a);
        }
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(suyas);
        when(asistencias.primeraJornada(10L)).thenReturn(LocalDate.of(2026, 12, 10));
        when(personal.findAll()).thenReturn(List.of(ana));

        LiquidacionDTO a = crear().liquidaciones().get(0);
        assertThat(a.inicioLabores()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(a.faltas()).isEmpty();
        assertThat(a.diasPeriodo()).isEqualTo(6);                 // del 10 al 15
        assertThat(a.diasPagados()).isEqualTo(6);
        assertThat(a.basico()).isEqualByComparingTo("420000");   // 2.100.000 × 6 / 30
    }

    @Test
    void salarioSinNingunaJornadaEnElPeriodo_noEntraALaNomina() {
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(List.of(
                jornada(beto, "2026-12-14T08:00", "2026-12-14T16:00", 0)));
        assertThat(crear().liquidaciones()).extracting(LiquidacionDTO::nombre).containsExactly("Beto Pérez");
    }

    @Test
    void sinTurno_variasJornadasElMismoDia_lasExtrasSeCalculanSobreElTotalDelDia() {
        Asistencia manana = jornada(ana, "2026-12-02T07:00", "2026-12-02T12:00", 0);
        manana.setMinutosTrabajados(300);
        Asistencia tarde = jornada(ana, "2026-12-02T13:00", "2026-12-02T18:00", 0);
        tarde.setMinutosTrabajados(300);
        Asistencia otroDia = jornada(ana, "2026-12-03T08:00", "2026-12-03T12:00", 0);
        otroDia.setMinutosTrabajados(240);
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(List.of(tarde, manana, otroDia));
        when(personal.findAll()).thenReturn(List.of(ana));

        LiquidacionDTO a = crear().liquidaciones().get(0);
        assertThat(a.diasTrabajados()).isEqualTo(2);
        assertThat(a.minutos().extra()).isEqualTo(180);        // 10 h el día 2 − 7 h de jornada; el día 3 no llega
    }
}
