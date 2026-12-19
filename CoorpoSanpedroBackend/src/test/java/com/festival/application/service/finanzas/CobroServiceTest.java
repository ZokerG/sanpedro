package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.CobroRequestDTO;
import com.festival.application.dto.finanzas.PorCobrarDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.CobroContratoRepository;
import com.festival.infrastructure.persistence.repository.ContratoRepository;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CobroServiceTest {

    CobroContratoRepository cobros;
    ContratoRepository contratos;
    CobroService servicio;
    List<CobroContrato> tabla = new ArrayList<>();
    Contrato facturado;
    Usuario admin = new Usuario();

    static Contrato contrato(long id, EtapaContrato etapa, String total, LocalDate vence) {
        Cliente cli = new Cliente();
        cli.setId(1L);
        cli.setNombre("Italcol");
        Contrato c = new Contrato();
        c.setId(id);
        c.setCliente(cli);
        c.setTitulo("Mantenimiento " + id);
        c.setEtapa(etapa);
        c.setNumeroOrdenCompra("OC-" + id);
        c.setFacturaTotal(total == null ? null : new BigDecimal(total));
        c.setFacturaVence(vence);
        return c;
    }

    @BeforeEach
    void setUp() {
        cobros = mock(CobroContratoRepository.class);
        contratos = mock(ContratoRepository.class);
        when(cobros.save(any())).thenAnswer(i -> {
            CobroContrato c = i.getArgument(0);
            if (c.getId() == null) { c.setId((long) tabla.size() + 1); tabla.add(c); }
            return c;
        });
        when(cobros.findByEliminadoFalse()).thenAnswer(i -> tabla.stream().filter(c -> !c.isEliminado()).toList());
        when(cobros.findById(any())).thenAnswer(i -> tabla.stream().filter(c -> c.getId().equals(i.getArgument(0))).findFirst());
        facturado = contrato(5L, EtapaContrato.FACTURADO, "1190000", LocalDate.of(2026, 12, 10));
        when(contratos.findById(5L)).thenReturn(Optional.of(facturado));
        when(contratos.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(
                facturado,
                contrato(6L, EtapaContrato.FACTURADO, null, null),           // sin valor de factura: no cuenta
                contrato(7L, EtapaContrato.EN_EJECUCION, "500000", null),    // aún no facturado
                contrato(8L, EtapaContrato.CANCELADO, "300000", null)));
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new CobroService(cobros, contratos, mock(S3StorageService.class), clock);
        admin.setId(1L);
        admin.setEmail("admin@empresa.com");
    }

    CobroRequestDTO cobro(String valor) {
        return new CobroRequestDTO(LocalDate.of(2026, 12, 15), new BigDecimal(valor), FormaPago.TRANSFERENCIA, "TRX-1");
    }

    @Test
    void porCobrar_soloFacturadosConValorYSaldo() {
        List<PorCobrarDTO> l = servicio.porCobrar();
        assertThat(l).hasSize(1);
        assertThat(l.get(0).contratoId()).isEqualTo(5L);
        assertThat(l.get(0).saldo()).isEqualByComparingTo("1190000");
        assertThat(l.get(0).vencido()).isTrue();
    }

    @Test
    void abonos_reducenElSaldo_yAlPagarTodoSaleDeLaLista() {
        servicio.registrar(5L, cobro("190000"), null, admin);
        assertThat(servicio.porCobrar().get(0).saldo()).isEqualByComparingTo("1000000");
        servicio.registrar(5L, cobro("1000000"), null, admin);
        assertThat(servicio.porCobrar()).isEmpty();
    }

    @Test
    void cobroMayorAlSaldo_oContratoNoFacturado_falla() {
        assertThatThrownBy(() -> servicio.registrar(5L, cobro("1190001"), null, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El cobro supera el saldo pendiente (1.190.000).");
        Contrato ejecucion = contrato(7L, EtapaContrato.EN_EJECUCION, "500000", null);
        when(contratos.findById(7L)).thenReturn(Optional.of(ejecucion));
        assertThatThrownBy(() -> servicio.registrar(7L, cobro("1000"), null, admin))
                .isInstanceOf(IllegalStateException.class).hasMessage("El contrato debe estar facturado y con el valor de la factura para registrar cobros.");
    }

    @Test
    void anularCobro_devuelveElSaldo() {
        servicio.registrar(5L, cobro("190000"), null, admin);
        servicio.anular(1L, admin);
        assertThat(servicio.porCobrar().get(0).saldo()).isEqualByComparingTo("1190000");
        assertThatThrownBy(() -> servicio.anular(1L, admin)).isInstanceOf(IllegalStateException.class);
    }
}
