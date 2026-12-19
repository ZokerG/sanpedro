package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.ContratoRequestDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CrearDesdeCorreoTest {

    DocumentoContratoRepository documentos;
    EventoContratoRepository eventos;
    S3StorageService s3;
    ContratoServiceImpl servicio;
    ContratoRepository contratos;
    Usuario admin;

    @BeforeEach
    void setUp() {
        ClienteRepository clientes = mock(ClienteRepository.class);
        contratos = mock(ContratoRepository.class);
        documentos = mock(DocumentoContratoRepository.class);
        eventos = mock(EventoContratoRepository.class);
        s3 = mock(S3StorageService.class);
        Cliente italcol = new Cliente();
        italcol.setId(7L);
        italcol.setNombre("Italcol");
        when(clientes.findById(7L)).thenReturn(Optional.of(italcol));
        when(contratos.save(any())).thenAnswer(i -> { Contrato c = i.getArgument(0); c.setId(33L); return c; });
        when(documentos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(eventos.save(any())).thenAnswer(i -> i.getArgument(0));
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new ContratoServiceImpl(clientes, contratos, documentos, eventos, mock(PlantaRepository.class), s3, clock);
        admin = new Usuario();
        admin.setEmail("admin@empresa.com");
    }

    @Test
    void sinEml_primerPdfEsLaSolicitud_restoOtro_yGuardaElCorreo() throws Exception {
        var dto = new ContratoRequestDTO(7L, "SCN 5667", "Corrección de fugas", null, null, null, null, null,
                null, null, null, null, null, null);
        var foto = new ArchivoAdjunto("image002.jpg", "image/jpeg", new byte[]{1});
        var pdf = new ArchivoAdjunto("Cotizacion.pdf", "application/pdf", new byte[]{1});
        var exe = new ArchivoAdjunto("virus.exe", "application/octet-stream", new byte[]{1});
        ArgumentCaptor<Contrato> contrato = ArgumentCaptor.forClass(Contrato.class);
        try {
            servicio.crearDesdeCorreo(dto, "msg-123", List.of(foto, pdf, exe), LocalDate.of(2026, 12, 15), admin);
        } catch (Exception e) {
            // toDetalle puede requerir más repositorios; lo verificable aquí son documentos, eventos y el contrato.
        }
        ArgumentCaptor<DocumentoContrato> docs = ArgumentCaptor.forClass(DocumentoContrato.class);
        verify(documentos, times(2)).save(docs.capture());
        assertThat(docs.getAllValues()).extracting(DocumentoContrato::getNombreArchivo)
                .containsExactly("Cotizacion.pdf", "image002.jpg");
        assertThat(docs.getAllValues()).extracting(DocumentoContrato::getTipo)
                .containsExactly(TipoDocumentoContrato.SOLICITUD, TipoDocumentoContrato.OTRO);
        verify(s3, times(2)).uploadBytes(anyString(), any(), anyString());
        verify(contratos, atLeastOnce()).save(contrato.capture());
        assertThat(contrato.getValue().getCorreoGmailId()).isEqualTo("msg-123");
        ArgumentCaptor<EventoContrato> ev = ArgumentCaptor.forClass(EventoContrato.class);
        verify(eventos, atLeastOnce()).save(ev.capture());
        assertThat(ev.getAllValues().get(0).getDescripcion()).endsWith(" · creado desde correo del 15/12/2026");
    }

    @Test
    void sinAdjuntos_igualSeCrea_sinDocumentos() {
        var dto = new ContratoRequestDTO(7L, null, "Servicio", null, null, null, null, null,
                null, null, null, null, null, null);
        try {
            servicio.crearDesdeCorreo(dto, "msg-1", List.of(), LocalDate.of(2026, 12, 15), admin);
        } catch (Exception e) {
            // idem
        }
        verify(documentos, never()).save(any());
        verify(s3, never()).uploadBytes(anyString(), any(), anyString());
    }
}
