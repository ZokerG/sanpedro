package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.LectorRequestDTO;
import com.festival.application.dto.asistencia.MarcacionLectorDTO;
import com.festival.entity.*;
import com.festival.infrastructure.biometrico.EscuchaLectorHikvision;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LectorBiometricoServiceTest {

    LectorBiometricoRepository lectores;
    MarcacionLectorRepository marcaciones;
    PlantaRepository plantas;
    LectorBiometricoService servicio;
    Planta oficina;

    private EscuchaLectorHikvision escucha;

    @BeforeEach
    void preparar() {
        lectores = mock(LectorBiometricoRepository.class);
        marcaciones = mock(MarcacionLectorRepository.class);
        plantas = mock(PlantaRepository.class);
        escucha = mock(EscuchaLectorHikvision.class);
        when(escucha.estado()).thenReturn(new EscuchaLectorHikvision.Estado(true, "192.168.1.200", "CONECTADO", LocalDateTime.of(2026, 12, 18, 13, 3)));
        MarcacionLectorService reglas = mock(MarcacionLectorService.class);
        when(reglas.minutosEntreMarcaciones()).thenReturn(5);
        servicio = new LectorBiometricoService(lectores, marcaciones, plantas, escucha, reglas);
        oficina = new Planta();
        oficina.setId(9L);
        oficina.setNombre("Oficina");
        when(plantas.findById(9L)).thenReturn(Optional.of(oficina));
        when(lectores.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void crear_guardaConSedeYHostLimpio() {
        var dto = servicio.crear(new LectorRequestDTO("  Lector oficina ", " 192.168.1.200 ", 9L, true));
        assertThat(dto.nombre()).isEqualTo("Lector oficina");
        assertThat(dto.host()).isEqualTo("192.168.1.200");
        assertThat(dto.plantaNombre()).isEqualTo("Oficina");
        assertThat(dto.activo()).isTrue();
    }

    @Test
    void crear_rechazaHostRepetido() {
        when(lectores.existsByHost("192.168.1.200")).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new LectorRequestDTO("Otro", "192.168.1.200", 9L, true)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("192.168.1.200");
    }

    @Test
    void listar_traeElEstadoDeLaConexion() {
        when(lectores.findAllByOrderByNombreAsc()).thenReturn(List.of());
        var r = servicio.listar();
        assertThat(r.escucha().estado()).isEqualTo("CONECTADO");
        assertThat(r.escucha().host()).isEqualTo("192.168.1.200");
        assertThat(r.minutosEntreMarcaciones()).isEqualTo(5);
    }

    @Test
    void marcaciones_incluyenNombreDelTrabajadorYResultado() {
        Personal p = new Personal();
        p.setId(5L);
        p.setPrimerNombre("Ana");
        p.setPrimerApellido("Ruiz");
        MarcacionLector m = new MarcacionLector();
        m.setId(1L);
        m.setFechaHora(LocalDateTime.of(2026, 12, 18, 8, 0));
        m.setCedula("1003829392");
        m.setPersonal(p);
        m.setMetodo("HUELLA");
        m.setResultado(ResultadoMarcacionLector.ENTRADA);
        when(marcaciones.findByFechaHoraBetweenOrderByFechaHoraDesc(any(), any())).thenReturn(List.of(m));

        List<MarcacionLectorDTO> l = servicio.marcaciones(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 18));
        assertThat(l).singleElement().satisfies(x -> {
            assertThat(x.trabajador()).isEqualTo("Ana Ruiz");
            assertThat(x.resultado()).isEqualTo(ResultadoMarcacionLector.ENTRADA);
            assertThat(x.cedula()).isEqualTo("1003829392");
        });
        verify(marcaciones).findByFechaHoraBetweenOrderByFechaHoraDesc(LocalDateTime.of(2026, 12, 18, 0, 0), LocalDateTime.of(2026, 12, 18, 23, 59, 59, 999_999_999));
    }

    @Test
    void reconectar_pideALaEscuchaQueReconecteYDevuelveElEstado() {
        when(escucha.reconectar()).thenReturn(true);
        assertThat(servicio.reconectar().host()).isEqualTo("192.168.1.200");
        org.mockito.Mockito.verify(escucha).reconectar();
    }

    @Test
    void reconectar_sinEscuchaActiva_rechazaConMensajeClaro() {
        when(escucha.reconectar()).thenReturn(false);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> servicio.reconectar())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no está activa");
    }
}
