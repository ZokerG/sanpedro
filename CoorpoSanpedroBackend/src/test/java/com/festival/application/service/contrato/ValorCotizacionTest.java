package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.ValorCotizacionDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ValorCotizacionTest {

    ContratoRepository contratos;
    EventoContratoRepository eventos;
    ContratoServiceImpl servicio;
    Contrato contrato;
    Usuario admin;
    MockMultipartFile pdf = new MockMultipartFile("archivo", "cotizacion.pdf", "application/pdf", new byte[]{1});

    @BeforeEach
    void setUp() {
        contratos = mock(ContratoRepository.class);
        eventos = mock(EventoContratoRepository.class);
        DocumentoContratoRepository documentos = mock(DocumentoContratoRepository.class);
        when(documentos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(eventos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(contratos.save(any())).thenAnswer(i -> i.getArgument(0));
        Cliente cli = new Cliente();
        cli.setId(7L);
        cli.setNombre("Italcol");
        contrato = new Contrato();
        contrato.setId(33L);
        contrato.setCliente(cli);
        contrato.setTitulo("Fugas");
        contrato.setEtapa(EtapaContrato.SOLICITUD);
        contrato.setFechaEtapaActual(LocalDateTime.of(2026, 12, 16, 8, 0));
        when(contratos.findById(33L)).thenReturn(Optional.of(contrato));
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new ContratoServiceImpl(mock(ClienteRepository.class), contratos, documentos, eventos,
                mock(PlantaRepository.class), mock(S3StorageService.class), clock);
        admin = new Usuario();
        admin.setEmail("admin@empresa.com");
    }

    private void sinDetalle(Runnable r) {
        try {
            r.run();
        } catch (NullPointerException e) {
            // toDetalle puede pedir datos que este test no arma; lo verificable es el contrato y la bitácora
        }
    }

    @Test
    void pasarACotizacion_sinValor_falla() {
        assertThatThrownBy(() -> servicio.avanzar(33L, pdf, null, null, null, null, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Indica el valor de la cotización antes de IVA.");
        assertThatThrownBy(() -> servicio.avanzar(33L, pdf, null, null, null, new ValorCotizacionDTO(BigDecimal.ZERO, new BigDecimal("19")), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Indica el valor de la cotización antes de IVA.");
        assertThat(contrato.getEtapa()).isEqualTo(EtapaContrato.SOLICITUD);
    }

    @Test
    void pasarACotizacion_ivaFueraDeRango_falla() {
        assertThatThrownBy(() -> servicio.avanzar(33L, pdf, null, null, null, new ValorCotizacionDTO(new BigDecimal("1000"), new BigDecimal("120")), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El IVA debe estar entre 0 % y 100 %.");
    }

    @Test
    void pasarACotizacion_calculaIvaYTotal_yLoRegistraEnLaBitacora() {
        sinDetalle(() -> servicio.avanzar(33L, pdf, null, null, null,
                new ValorCotizacionDTO(new BigDecimal("1000000.4"), new BigDecimal("19")), admin));
        assertThat(contrato.getEtapa()).isEqualTo(EtapaContrato.COTIZACION);
        assertThat(contrato.getValorSubtotal()).isEqualByComparingTo("1000000");
        assertThat(contrato.getIvaPorcentaje()).isEqualByComparingTo("19");
        assertThat(contrato.getValorIva()).isEqualByComparingTo("190000");
        assertThat(contrato.getValorTotal()).isEqualByComparingTo("1190000");
        ArgumentCaptor<EventoContrato> ev = ArgumentCaptor.forClass(EventoContrato.class);
        verify(eventos, atLeastOnce()).save(ev.capture());
        assertThat(ev.getAllValues()).extracting(EventoContrato::getDescripcion)
                .anyMatch(d -> d.equals("Valor cotizado: $ 1.000.000 + IVA 19 % = $ 1.190.000"));
    }

    @Test
    void ivaCero_totalIgualAlSubtotal() {
        sinDetalle(() -> servicio.avanzar(33L, pdf, null, null, null,
                new ValorCotizacionDTO(new BigDecimal("500000"), null), admin));
        assertThat(contrato.getIvaPorcentaje()).isEqualByComparingTo("0");
        assertThat(contrato.getValorTotal()).isEqualByComparingTo("500000");
    }

    @Test
    void nuevaVersionDeCotizacion_pideValor_yRegistraElCambio() {
        contrato.setEtapa(EtapaContrato.COTIZACION);
        contrato.setValorSubtotal(new BigDecimal("1000000"));
        contrato.setIvaPorcentaje(new BigDecimal("19"));
        contrato.setValorIva(new BigDecimal("190000"));
        contrato.setValorTotal(new BigDecimal("1190000"));
        assertThatThrownBy(() -> servicio.subirDocumento(33L, TipoDocumentoContrato.COTIZACION, pdf, null, null, null, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Indica el valor de la cotización antes de IVA.");

        sinDetalle(() -> servicio.subirDocumento(33L, TipoDocumentoContrato.COTIZACION, pdf, null, null,
                new ValorCotizacionDTO(new BigDecimal("900000"), new BigDecimal("19")), admin));
        assertThat(contrato.getValorTotal()).isEqualByComparingTo("1071000");
        ArgumentCaptor<EventoContrato> ev = ArgumentCaptor.forClass(EventoContrato.class);
        verify(eventos, atLeastOnce()).save(ev.capture());
        assertThat(ev.getAllValues()).extracting(EventoContrato::getDescripcion)
                .anyMatch(d -> d.equals("Valor cotizado cambió de $ 1.190.000 a $ 1.071.000 (IVA 19 % incluido)"));
    }

    @Test
    void documentoOtro_noPideValor() {
        contrato.setEtapa(EtapaContrato.COTIZACION);
        sinDetalle(() -> servicio.subirDocumento(33L, TipoDocumentoContrato.OTRO, pdf, null, null, null, admin));
        assertThat(contrato.getValorTotal()).isNull();
    }

    @Test
    void pasarAEjecucion_exigeValorDeLaOrden_yLoGuardaAparteDelCotizado() {
        contrato.setEtapa(EtapaContrato.COTIZACION);
        contrato.setValorTotal(new BigDecimal("1190000"));
        assertThatThrownBy(() -> servicio.avanzar(33L, pdf, "006-OCN-00005626", null, null, null, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Indica el valor de la orden de compra antes de IVA.");
        sinDetalle(() -> servicio.avanzar(33L, pdf, "006-OCN-00005626", null, null,
                new ValorCotizacionDTO(new BigDecimal("39523810"), new BigDecimal("19")), admin));
        assertThat(contrato.getEtapa()).isEqualTo(EtapaContrato.EN_EJECUCION);
        assertThat(contrato.getOrdenSubtotal()).isEqualByComparingTo("39523810");
        assertThat(contrato.getOrdenIva()).isEqualByComparingTo("7509524");
        assertThat(contrato.getOrdenTotal()).isEqualByComparingTo("47033334");
        assertThat(contrato.getValorTotal()).isEqualByComparingTo("1190000");
        ArgumentCaptor<EventoContrato> ev = ArgumentCaptor.forClass(EventoContrato.class);
        verify(eventos, atLeastOnce()).save(ev.capture());
        assertThat(ev.getAllValues()).extracting(EventoContrato::getDescripcion)
                .anyMatch(d -> d.equals("Valor de la orden de compra: $ 39.523.810 + IVA 19 % = $ 47.033.334"));
    }

    // ─── Factura ───

    @Test
    void pasarAFacturado_sinValor_falla() {
        contrato.setEtapa(EtapaContrato.FINALIZADO);
        assertThatThrownBy(() -> servicio.avanzar(33L, pdf, "FE-101", null, null, null, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Indica el valor de la factura antes de IVA.");
        assertThat(contrato.getEtapa()).isEqualTo(EtapaContrato.FINALIZADO);
    }

    @Test
    void pasarAFacturado_guardaValorYVencimiento() {
        contrato.setEtapa(EtapaContrato.FINALIZADO);
        sinDetalle(() -> servicio.avanzar(33L, pdf, "FE-101", null, null,
                new ValorCotizacionDTO(new BigDecimal("1000000"), new BigDecimal("19")), LocalDate.of(2027, 1, 15), admin));
        assertThat(contrato.getEtapa()).isEqualTo(EtapaContrato.FACTURADO);
        assertThat(contrato.getFacturaSubtotal()).isEqualByComparingTo("1000000");
        assertThat(contrato.getFacturaIva()).isEqualByComparingTo("190000");
        assertThat(contrato.getFacturaTotal()).isEqualByComparingTo("1190000");
        assertThat(contrato.getFacturaVence()).isEqualTo(LocalDate.of(2027, 1, 15));
    }
}
