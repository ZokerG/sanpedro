package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.HuellasDTO;
import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.biometrico.ComandosLector;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HuellaServiceTest {

    PersonalRepository personal;
    LectorBiometricoRepository lectores;
    HuellaTrabajadorRepository huellas;
    BiometriaUseCase biometria;
    ComandosLector comandos;
    HuellaService servicio;
    Personal ana;
    LectorBiometrico lector;
    Usuario admin;
    List<HuellaTrabajador> guardadas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        personal = mock(PersonalRepository.class);
        lectores = mock(LectorBiometricoRepository.class);
        huellas = mock(HuellaTrabajadorRepository.class);
        biometria = mock(BiometriaUseCase.class);
        comandos = mock(ComandosLector.class);
        servicio = new HuellaService(personal, lectores, huellas, biometria, comandos);

        ana = new Personal();
        ana.setId(5L);
        ana.setPrimerNombre("Ana");
        ana.setPrimerApellido("Ruiz");
        ana.setNumeroDocumento("1003829392");
        Planta oficina = new Planta();
        oficina.setId(9L);
        oficina.setNombre("Oficina");
        lector = new LectorBiometrico();
        lector.setId(1L);
        lector.setNombre("Lector oficina");
        lector.setHost("192.168.1.200");
        lector.setPlanta(oficina);
        lector.setActivo(true);
        admin = new Usuario();
        admin.setEmail("admin@empresa.com");

        when(personal.findById(5L)).thenReturn(Optional.of(ana));
        when(comandos.configurado()).thenReturn(true);
        when(comandos.host()).thenReturn("192.168.1.200");
        when(lectores.findByHost("192.168.1.200")).thenReturn(Optional.of(lector));
        when(biometria.estados(any())).thenReturn(Map.of(5L, new EstadoBiometria("SIN_REGISTRO", 0)));
        when(comandos.capturar(anyInt())).thenReturn(new ComandosLector.Captura("QUJD", 88));
        when(huellas.findByPersonalIdAndLectorId(5L, 1L)).thenAnswer(i -> List.copyOf(guardadas));
        when(huellas.save(any())).thenAnswer(i -> {
            HuellaTrabajador h = i.getArgument(0);
            if (!guardadas.contains(h)) guardadas.add(h);
            return h;
        });
    }

    @Test
    void registrar_creaUsuarioEnElLector_capturaYGuardaLaHuella() {
        HuellasDTO r = servicio.registrar(5L, 2, admin);

        InOrder orden = inOrder(comandos);
        orden.verify(comandos).guardarUsuario("1003829392", "Ana Ruiz");
        orden.verify(comandos).capturar(2);
        orden.verify(comandos).guardarHuella("1003829392", 2, "QUJD");
        assertThat(guardadas).singleElement().satisfies(h -> {
            assertThat(h.getDedo()).isEqualTo(2);
            assertThat(h.getCalidad()).isEqualTo(88);
            assertThat(h.getRegistradaPor()).isEqualTo("admin@empresa.com");
            assertThat(h.getLector()).isSameAs(lector);
        });
        assertThat(r.dedos()).hasSize(10);
        assertThat(r.dedos()).filteredOn(HuellasDTO.Dedo::registrado).extracting(HuellasDTO.Dedo::dedo).containsExactly(2);
        assertThat(r.dedos().get(1).nombre()).isEqualTo("Índice derecho");
    }

    @Test
    void registrarOtraVezElMismoDedo_actualizaSinDuplicar() {
        servicio.registrar(5L, 2, admin);
        when(comandos.capturar(2)).thenReturn(new ComandosLector.Captura("REVG", 91));
        servicio.registrar(5L, 2, admin);

        assertThat(guardadas).singleElement().satisfies(h -> assertThat(h.getCalidad()).isEqualTo(91));
    }

    @Test
    void quienNoAutorizaLaBiometria_noSeLeRegistranHuellas() {
        when(biometria.estados(any())).thenReturn(Map.of(5L, new EstadoBiometria("NO_AUTORIZA", 0)));
        assertThatThrownBy(() -> servicio.registrar(5L, 2, admin)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no autoriza");
        verifyNoInteractions(comandos);
    }

    @Test
    void autorizacionRevocada_tampoco() {
        when(biometria.estados(any())).thenReturn(Map.of(5L, new EstadoBiometria("REVOCADO", 0)));
        assertThatThrownBy(() -> servicio.registrar(5L, 2, admin)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sinLectorRegistrado_avisaDondeRegistrarlo() {
        when(lectores.findByHost("192.168.1.200")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.registrar(5L, 2, admin)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Lector de huella");
        assertThat(servicio.estado(5L).disponible()).isFalse();
    }

    @Test
    void calidadBaja_seRechazaSinGuardar() {
        when(comandos.capturar(2)).thenReturn(new ComandosLector.Captura("QUJD", 30));
        assertThatThrownBy(() -> servicio.registrar(5L, 2, admin)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("calidad");
        verify(comandos, never()).guardarHuella(anyString(), anyInt(), anyString());
        assertThat(guardadas).isEmpty();
    }

    @Test
    void dedoFueraDeRango_oSinDocumento_seRechaza() {
        assertThatThrownBy(() -> servicio.registrar(5L, 11, admin)).isInstanceOf(IllegalArgumentException.class);
        ana.setNumeroDocumento(" ");
        assertThatThrownBy(() -> servicio.registrar(5L, 1, admin)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("documento");
    }

    @Test
    void quitarDelLector_borraAlUsuarioYSusRegistros() {
        servicio.registrar(5L, 2, admin);
        HuellasDTO r = servicio.quitar(5L, admin);

        verify(comandos).borrarUsuario("1003829392");
        verify(huellas).deleteAll(anyList());
        assertThat(r).isNotNull();
    }

    @Test
    void estado_listaLos10DedosEnOrden() {
        HuellasDTO r = servicio.estado(5L);
        assertThat(r.disponible()).isTrue();
        assertThat(r.lector()).isEqualTo("Lector oficina");
        assertThat(r.dedos()).extracting(HuellasDTO.Dedo::nombre).containsExactly(
                "Pulgar derecho", "Índice derecho", "Medio derecho", "Anular derecho", "Meñique derecho",
                "Pulgar izquierdo", "Índice izquierdo", "Medio izquierdo", "Anular izquierdo", "Meñique izquierdo");
    }
}
