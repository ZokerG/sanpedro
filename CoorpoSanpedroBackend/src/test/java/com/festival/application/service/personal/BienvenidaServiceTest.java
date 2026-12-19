package com.festival.application.service.personal;

import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.infrastructure.correo.CorreoBienvenidaTest;
import com.festival.infrastructure.correo.CorreoDesprendible;
import com.festival.infrastructure.correo.EnviadorCorreo;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class BienvenidaServiceTest {

    PersonalRepository personal;
    EnviadorCorreo enviador;
    BienvenidaService servicio;
    Personal ana;

    @BeforeEach
    void preparar() {
        personal = mock(PersonalRepository.class);
        enviador = mock(EnviadorCorreo.class);
        servicio = new BienvenidaService(personal, enviador);
        ana = new Personal();
        ana.setId(5L);
        ana.setPrimerNombre("Ana");
        ana.setEmail("ana@x.com");
        Planta palermo = new Planta("Palermo");
        palermo.setId(1L);
        ana.setPlanta(palermo);
        when(personal.findById(5L)).thenReturn(Optional.of(ana));
        when(enviador.disponible()).thenReturn(true);
        when(enviador.contexto()).thenReturn(new EnviadorCorreo.Contexto(CorreoBienvenidaTest.empresa(), false));
    }

    @Test
    void enviaLaBienvenidaAlCorreoDelTrabajador() {
        servicio.enviarA(5L);
        verify(enviador).enviar(eq("ana@x.com"), any(CorreoDesprendible.Mensaje.class));
    }

    @Test
    void falloDelCorreo_noLanzaYNoAfectaElAlta() {
        doThrow(new IllegalStateException("SMTP caído")).when(enviador).enviar(any(), any());
        assertThatCode(() -> servicio.enviarA(5L)).doesNotThrowAnyException();
    }

    @Test
    void sinCorreo_noIntentaEnviar() {
        ana.setEmail(" ");
        servicio.enviarA(5L);
        verify(enviador, never()).enviar(any(), any());
    }
}
