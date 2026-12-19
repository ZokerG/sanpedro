package com.festival.application.service.correo;

import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CorreoServiceTest {

    static final String BUZON = "contacto.alphasas@gmail.com";
    static final String REENVIO = "---------- Forwarded message ---------\nDe: Cristo Balaguera <cristobalaguera@italcol.com>\n" + "x".repeat(400);

    BuzonGmail buzon;
    ConexionCorreoRepository conexiones;
    AlertaCorreoRepository alertas;
    ContratoRepository contratos;
    EnriquecedorAlertas enriquecedor;
    CorreoService servicio;
    ConexionCorreo conexion;
    Cliente italcol;
    List<AlertaCorreo> guardadas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        buzon = mock(BuzonGmail.class);
        conexiones = mock(ConexionCorreoRepository.class);
        alertas = mock(AlertaCorreoRepository.class);
        contratos = mock(ContratoRepository.class);
        ClienteRepository clientes = mock(ClienteRepository.class);
        enriquecedor = mock(EnriquecedorAlertas.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new CorreoService(buzon, new ReglasCorreo(), conexiones, alertas, clientes, contratos, enriquecedor,
                mock(com.festival.application.usecase.contrato.ContratoUseCase.class), clock, "Solicitudes");

        conexion = new ConexionCorreo();
        conexion.setCorreo(BUZON);
        conexion.setHistoryId("100");
        conexion.setRefreshTokenCifrado("x");
        when(conexiones.findById(ConexionCorreo.ID)).thenReturn(Optional.of(conexion));

        italcol = new Cliente();
        italcol.setId(7L);
        italcol.setNombre("Italcol");
        italcol.setContactoEmail("compras@italcol.com");
        italcol.setPatronReferencia("SCN\\s*\\d+");
        when(clientes.findAllByOrderByNombreAsc()).thenReturn(List.of(italcol));
        when(alertas.save(any())).thenAnswer(i -> { AlertaCorreo a = i.getArgument(0); guardadas.add(a); return a; });
        when(contratos.findFirstByClienteIdAndReferenciaClienteIgnoreCase(any(), any())).thenReturn(Optional.empty());
    }

    private static CorreoEntrante correo(String id, String remitente, String asunto, String texto) {
        return new CorreoEntrante(id, "t-" + id, remitente, asunto, texto, Instant.parse("2026-12-15T20:20:00Z"), List.of("INBOX"), List.of());
    }

    private void llegan(CorreoEntrante... cs) {
        List<String> ids = new ArrayList<>();
        for (CorreoEntrante c : cs) {
            ids.add(c.gmailId());
            when(buzon.mensaje(c.gmailId())).thenReturn(c);
        }
        when(buzon.cambiosDesde("100")).thenReturn(new BuzonGmail.CambiosGmail(ids, "150"));
    }

    @Test
    void sinConexion_noLlamaAGmail() {
        when(conexiones.findById(ConexionCorreo.ID)).thenReturn(Optional.empty());
        assertThat(servicio.revisar().alertas()).isZero();
        verifyNoInteractions(buzon);
    }

    @Test
    void correoDeCliente_creaAlertaNueva() {
        llegan(correo("m1", BUZON, "Fwd: SCN 5667 CORRECCIÓN DE FUGAS", REENVIO));
        var r = servicio.revisar();
        assertThat(r.revisados()).isEqualTo(1);
        assertThat(r.alertas()).isEqualTo(1);
        AlertaCorreo a = guardadas.get(0);
        assertThat(a.getCliente()).isSameAs(italcol);
        assertThat(a.getReferencia()).isEqualTo("SCN 5667");
        assertThat(a.getEstado()).isEqualTo(EstadoAlertaCorreo.NUEVA);
        assertThat(a.getRemitente()).isEqualTo("cristobalaguera@italcol.com");
        assertThat(a.getExtracto()).hasSizeLessThanOrEqualTo(300);
        assertThat(a.getIntencion()).isNull();
        assertThat(conexion.getHistoryId()).isEqualTo("150");
        verify(enriquecedor).enriquecer(eq(a), any(), any());
    }

    @Test
    void correoSinCoincidencia_noCreaAlerta_peroAvanzaHistorial() {
        llegan(correo("m1", "boletin@tienda.com", "Ofertas", "hola"));
        assertThat(servicio.revisar().alertas()).isZero();
        verify(alertas, never()).save(any());
        assertThat(conexion.getHistoryId()).isEqualTo("150");
    }

    @Test
    void referenciaExistente_esSeguimiento() {
        Contrato c = new Contrato();
        c.setId(33L);
        when(contratos.findFirstByClienteIdAndReferenciaClienteIgnoreCase(7L, "SCN 5667")).thenReturn(Optional.of(c));
        llegan(correo("m1", "cristo@italcol.com", "RE: SCN 5667 cotización", "adjunto"));
        servicio.revisar();
        AlertaCorreo a = guardadas.get(0);
        assertThat(a.getContrato()).isSameAs(c);
        assertThat(a.getIntencion()).isEqualTo(IntencionCorreo.SEGUIMIENTO);
    }

    @Test
    void mensajeRepetido_unaSolaAlerta() {
        when(alertas.existsByGmailId("m1")).thenReturn(true);
        llegan(correo("m1", "cristo@italcol.com", "SCN 1", ""));
        servicio.revisar();
        verify(alertas, never()).save(any());
        verify(buzon, never()).mensaje("m1");
    }

    @Test
    void historialVencido_reiniciaDesdePerfil() {
        when(buzon.cambiosDesde("100")).thenThrow(new HistorialVencidoException());
        when(buzon.perfil()).thenReturn(new BuzonGmail.PerfilGmail(BUZON, "900"));
        assertThat(servicio.revisar().alertas()).isZero();
        assertThat(conexion.getHistoryId()).isEqualTo("900");
        verify(alertas, never()).save(any());
    }

    @Test
    void permisoRevocado_marcaRequiereReconectar() {
        when(buzon.cambiosDesde("100")).thenThrow(new PermisoRevocadoException());
        servicio.revisar();
        assertThat(conexion.getEstado()).isEqualTo(EstadoConexionCorreo.REQUIERE_RECONECTAR);
        assertThat(conexion.getUltimoError()).isEqualTo("Google revocó el permiso; vuelve a conectar el correo.");
        clearInvocations(buzon);
        servicio.revisar();
        verifyNoInteractions(buzon);
    }

    @Test
    void errorEnUnMensaje_noDetieneLosDemas() {
        CorreoEntrante bueno = correo("m2", "cristo@italcol.com", "SCN 2090 carros", "texto");
        when(buzon.cambiosDesde("100")).thenReturn(new BuzonGmail.CambiosGmail(List.of("m1", "m2"), "150"));
        when(buzon.mensaje("m1")).thenThrow(new IllegalStateException("boom"));
        when(buzon.mensaje("m2")).thenReturn(bueno);
        assertThat(servicio.revisar().alertas()).isEqualTo(1);
        assertThat(conexion.getHistoryId()).isEqualTo("150");
    }

    @Test
    void enriquecedorFalla_alertaIgualQueda() {
        doThrow(new RuntimeException("ia caída")).when(enriquecedor).enriquecer(any(), any(), any());
        llegan(correo("m1", "cristo@italcol.com", "SCN 3", "texto"));
        assertThat(servicio.revisar().alertas()).isEqualTo(1);
        assertThat(guardadas).isNotEmpty();
    }

    @Test
    void descartarAlertaConvertida_falla() {
        AlertaCorreo a = new AlertaCorreo();
        a.setId(5L);
        a.setEstado(EstadoAlertaCorreo.CONVERTIDA);
        when(alertas.findById(5L)).thenReturn(Optional.of(a));
        Usuario u = new Usuario();
        u.setEmail("admin@empresa.com");
        assertThatThrownBy(() -> servicio.descartar(5L, "no aplica", u))
                .isInstanceOf(IllegalStateException.class).hasMessage("La alerta ya fue atendida.");
    }

    @Test
    void extracto_quitaEncabezadosDeReenviosAnidados() {
        String texto = """
                ---------- Forwarded message ---------
                De: Persona <persona@gmail.com>
                Date: mar, 16 dic 2026 a las 13:40
                Subject: Fwd: SCN 5667 CORRECCIÓN DE FUGAS ÁREA CALDERA (SISTEMA DE
                DOSIFICACION)
                To: persona2@gmail.com <persona2@gmail.com>


                ---------- Forwarded message ---------
                De: Cristo <cristo@italcol.com>
                Date: lun, 15 dic 2026 a las 15:20
                Subject: SCN 5667 CORRECCIÓN DE FUGAS ÁREA CALDERA (SISTEMA DE
                DOSIFICACION)
                To: contacto <contacto@gmail.com>
                Cc: otro@italcol.com

                Buen día, solicitamos cotización para corrección de fugas.
                Gracias.
                """;
        String e = CorreoService.extracto(texto);
        assertThat(e).isEqualTo("Buen día, solicitamos cotización para corrección de fugas. Gracias.");
    }

    @Test
    void extracto_quitaEncabezadoEstiloOutlook() {
        String texto = """
                Por favor revisar.

                De: Cristo <cristo@italcol.com>
                Enviado: lunes, 15 de diciembre de 2026 3:20 p. m.
                Para: contacto <contacto@gmail.com>
                Asunto: SCN 5667 fugas

                Solicitamos cotización.
                """;
        assertThat(CorreoService.extracto(texto)).isEqualTo("Por favor revisar. Solicitamos cotización.");
    }
}
