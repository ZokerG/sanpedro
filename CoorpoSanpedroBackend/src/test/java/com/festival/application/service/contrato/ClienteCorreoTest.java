package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.ClienteRequestDTO;
import com.festival.entity.Cliente;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ClienteCorreoTest {

    private ClienteRepository clientes;
    private ContratoServiceImpl servicio;

    @BeforeEach
    void setUp() {
        clientes = mock(ClienteRepository.class);
        when(clientes.save(any())).thenAnswer(i -> i.getArgument(0));
        servicio = new ContratoServiceImpl(clientes, mock(ContratoRepository.class), mock(DocumentoContratoRepository.class),
                mock(EventoContratoRepository.class), mock(PlantaRepository.class), mock(S3StorageService.class),
                Clock.systemDefaultZone());
    }

    private static ClienteRequestDTO dto(String dominios, String patron) {
        return new ClienteRequestDTO("Italcol", null, null, null, null, null, dominios, patron);
    }

    private Cliente guardado() {
        ArgumentCaptor<Cliente> c = ArgumentCaptor.forClass(Cliente.class);
        verify(clientes).save(c.capture());
        return c.getValue();
    }

    @Test
    void crearCliente_normalizaDominios() {
        servicio.crearCliente(dto(" @Italcol.com, italcol.com.co ,", null));
        assertThat(guardado().getDominiosCorreo()).isEqualTo("italcol.com,italcol.com.co");
    }

    @Test
    void crearCliente_patronInvalido_rechaza() {
        assertThatThrownBy(() -> servicio.crearCliente(dto(null, "SCN (\\d+")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El patrón de referencia no es válido.");
    }

    @Test
    void crearCliente_patronVacio_quedaNull() {
        servicio.crearCliente(dto("", "   "));
        Cliente c = guardado();
        assertThat(c.getPatronReferencia()).isNull();
        assertThat(c.getDominiosCorreo()).isNull();
    }

    @Test
    void crearCliente_patronValido_seGuarda() {
        servicio.crearCliente(dto(null, " SCN\\s*\\d+ "));
        assertThat(guardado().getPatronReferencia()).isEqualTo("SCN\\s*\\d+");
    }
}
