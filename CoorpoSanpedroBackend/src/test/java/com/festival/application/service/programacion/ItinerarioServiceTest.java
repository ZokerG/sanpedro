package com.festival.application.service.programacion;

import com.festival.entity.*;
import com.festival.infrastructure.correo.CorreoBienvenidaTest;
import com.festival.infrastructure.correo.EnviadorCorreo;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

import static com.festival.application.service.programacion.ProgramacionServiceTest.planta;
import static com.festival.application.service.programacion.ProgramacionServiceTest.turno;
import static com.festival.application.service.programacion.SemanaProgramacionServiceTest.persona;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class ItinerarioServiceTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final LocalDate LUNES = LocalDate.of(2026, 12, 21);

    AsignacionRepository asignaciones;
    EnviadorCorreo enviador;
    ItinerarioService servicio;
    Planta palermo, funza;
    Turno mananaPalermo, tardeFunza;
    Personal ana, beto, carla;
    List<Asignacion> filas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        asignaciones = mock(AsignacionRepository.class);
        enviador = mock(EnviadorCorreo.class);
        Clock reloj = Clock.fixed(LUNES.atTime(10, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        ProgramacionService programacion = new ProgramacionService(asignaciones, mock(PersonalRepository.class),
                mock(PlantaRepository.class), mock(TurnoRepository.class), reloj);
        servicio = new ItinerarioService(new ItinerarioDatos(asignaciones, programacion), programacion, enviador);
        palermo = planta(1L, "Palermo");
        funza = planta(2L, "Funza");
        mananaPalermo = turno(10L, "Mañana", palermo, 6, 14);
        tardeFunza = turno(20L, "Tarde", funza, 14, 22);
        ana = persona(5L, "Ana", "Gómez", palermo, mananaPalermo);
        ana.setEmail("ana@x.com");
        beto = persona(6L, "Beto", "Ruiz", palermo, mananaPalermo);
        beto.setEmail("beto@x.com");
        carla = persona(7L, "Carla", "Ruiz", palermo, mananaPalermo);
        when(asignaciones.findByFechaBetween(LUNES, LUNES.plusDays(6))).thenReturn(filas);
        when(asignaciones.findAllById(any())).thenAnswer(i -> {
            List<Long> ids = new ArrayList<>();
            ((Iterable<Long>) i.getArgument(0)).forEach(ids::add);
            return filas.stream().filter(a -> ids.contains(a.getId())).toList();
        });
        when(enviador.disponible()).thenReturn(true);
        when(enviador.contexto()).thenReturn(new EnviadorCorreo.Contexto(CorreoBienvenidaTest.empresa(), false));
    }

    Asignacion asignar(Personal p, int dia) {
        Asignacion a = new Asignacion();
        a.setId((long) filas.size() + 1);
        a.setPersonal(p);
        a.setFecha(LUNES.plusDays(dia));
        a.setPlanta(funza);
        a.setTurno(tardeFunza);
        a.setActualizadaEn(LUNES.atTime(8, 0));
        filas.add(a);
        return a;
    }

    @Test
    void soloEnviaAQuienTieneCambiosPendientes() {
        asignar(ana, 1);
        asignar(beto, 1).setNotificadaEn(LUNES.atTime(9, 0));
        ItinerarioService.ResultadoEnvio r = servicio.enviarSemana(LUNES, "admin@x.com");
        assertThat(r.enviados()).isEqualTo(1);
        verify(enviador).enviar(eq("ana@x.com"), any());
        verify(enviador, never()).enviar(eq("beto@x.com"), any());
    }

    @Test
    void sinCorreo_seListaYNoSeMarca() {
        Asignacion a = asignar(carla, 2);
        ItinerarioService.ResultadoEnvio r = servicio.enviarSemana(LUNES, "admin@x.com");
        assertThat(r.sinCorreo()).containsExactly("Carla Ruiz");
        assertThat(r.enviados()).isZero();
        assertThat(a.getNotificadaEn()).isNull();
    }

    @Test
    void falloEnUno_noDetieneLosDemas() {
        Asignacion deAna = asignar(ana, 1);
        asignar(beto, 1);
        doThrow(new IllegalStateException("SMTP")).when(enviador).enviar(eq("ana@x.com"), any());
        ItinerarioService.ResultadoEnvio r = servicio.enviarSemana(LUNES, "admin@x.com");
        assertThat(r.fallidos()).containsExactly("Ana Gómez");
        assertThat(r.enviados()).isEqualTo(1);
        assertThat(deAna.getNotificadaEn()).isNull();
    }

    @Test
    void trasEnviar_marcaNotificadaYBorraQuitadas() {
        Asignacion vigente = asignar(ana, 1);
        Asignacion quitada = asignar(ana, 3);
        quitada.setNotificadaEn(LUNES.atTime(7, 0));
        quitada.setQuitada(true);
        servicio.enviarSemana(LUNES, "admin@x.com");
        assertThat(vigente.getNotificadaEn()).isEqualTo(LUNES.atTime(10, 0));
        verify(asignaciones).delete(quitada);
        verify(asignaciones, never()).delete(vigente);
    }

    @Test
    void sinCorreoConfigurado_rechaza() {
        when(enviador.disponible()).thenReturn(false);
        assertThatThrownBy(() -> servicio.enviarSemana(LUNES, "admin@x.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El envío de correos no está configurado en el servidor.");
    }

    @Test
    void elEnvioNoRetieneUnaTransaccion_cadaTrabajadorSeMarcaEnLaSuya() throws Exception {
        assertThat(ItinerarioService.class.getMethod("enviarSemana", LocalDate.class, String.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isFalse();
        var marcar = ItinerarioDatos.class.getMethod("marcarAvisados", List.class, java.time.LocalDateTime.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(marcar).isNotNull();
        assertThat(marcar.propagation()).isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
    }
}
