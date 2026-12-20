package com.festival.application.service.correo;

import com.festival.entity.Cliente;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReglasCorreoTest {

    private static final String BUZON = "contacto.alphasas@gmail.com";
    private final ReglasCorreo reglas = new ReglasCorreo();

    private static Cliente italcol() {
        Cliente c = new Cliente();
        c.setId(7L);
        c.setNombre("Italcol");
        c.setContactoEmail("compras@italcol.com");
        c.setPatronReferencia("SCN\\s*\\d+");
        return c;
    }

    private static CorreoEntrante correo(String remitente, String asunto, String texto, List<String> etiquetas) {
        return new CorreoEntrante("m1", "t1", remitente, asunto, texto, Instant.parse("2026-12-15T20:20:00Z"), etiquetas, List.of());
    }

    private static final String REENVIO = "---------- Forwarded message ---------\nDe: Cristo Balaguera <cristobalaguera@italcol.com>\n";

    @Test
    void reenvioDeItalcol_coincidePorDominio_yExtraeReferencia() {
        var c = correo(BUZON, "Fwd: SCN 5667 CORRECCIÓN DE FUGAS ÁREA CALDERA", REENVIO, List.of());
        var m = reglas.evaluar(c, List.of(italcol()), BUZON, "Solicitudes").orElseThrow();
        assertThat(m.cliente().getId()).isEqualTo(7L);
        assertThat(m.referencia()).isEqualTo("SCN 5667");
        assertThat(m.motivo()).isEqualTo("DOMINIO");
        assertThat(m.remitenteEfectivo()).isEqualTo("cristobalaguera@italcol.com");
    }

    @Test
    void clienteSinPatron_tomaLaReferenciaDelInicioDelAsunto() {
        Cliente sinPatron = italcol();
        sinPatron.setPatronReferencia(null);
        var c = correo("cristo@italcol.com", "RV: SCN 2090 CARROS PARA TRANSPORTE DE MICROS", "", List.of());
        assertThat(reglas.evaluar(c, List.of(sinPatron), BUZON, "Solicitudes").orElseThrow().referencia()).isEqualTo("SCN 2090");
    }

    @Test
    void clienteSinPatron_sinCodigoAlInicio_noInventaReferencia() {
        Cliente sinPatron = italcol();
        sinPatron.setPatronReferencia(null);
        for (String asunto : new String[]{"Cotización de 300 bultos", "Reunión SCN 2090 mañana", "Fwd: pedido urgente"}) {
            var c = correo("cristo@italcol.com", asunto, "", List.of());
            assertThat(reglas.evaluar(c, List.of(sinPatron), BUZON, "Solicitudes").orElseThrow().referencia()).as(asunto).isNull();
        }
    }

    @Test
    void referenciaSinEspacio_seNormaliza() {
        var c = correo("cristo@italcol.com", "Re: scn5667 fugas", "", List.of());
        assertThat(reglas.evaluar(c, List.of(italcol()), BUZON, "Solicitudes").orElseThrow().referencia()).isEqualTo("SCN5667");
    }

    @Test
    void dominioExtra_coincide() {
        Cliente cli = italcol();
        cli.setDominiosCorreo("italcol.com.co,otro.com");
        var c = correo("Ana <ana@italcol.com.co>", "Cotizar bombas", "", List.of());
        var m = reglas.evaluar(c, List.of(cli), BUZON, "Solicitudes").orElseThrow();
        assertThat(m.cliente().getNombre()).isEqualTo("Italcol");
        assertThat(m.referencia()).isNull();
    }

    @Test
    void remitenteGmailPublico_sinEtiqueta_seIgnora() {
        Cliente cli = italcol();
        cli.setCorreoFacturacion("facturas.italcol@gmail.com");
        var c = correo("alguien@gmail.com", "Hola", "", List.of("INBOX"));
        assertThat(reglas.evaluar(c, List.of(cli), BUZON, "Solicitudes")).isEmpty();
    }

    @Test
    void remitentePublico_conEtiqueta_coincidePorEtiqueta() {
        var c = correo("nuevo.cliente@hotmail.com", "Necesito cotización", "", List.of("INBOX", "Solicitudes"));
        var m = reglas.evaluar(c, List.of(italcol()), BUZON, "Solicitudes").orElseThrow();
        assertThat(m.cliente()).isNull();
        assertThat(m.motivo()).isEqualTo("ETIQUETA");
    }

    @Test
    void buzonPropio_sinReenvio_seIgnora() {
        var c = correo(BUZON, "Cotización #843", "Adjunto cotización", List.of("SENT"));
        assertThat(reglas.evaluar(c, List.of(italcol()), BUZON, "Solicitudes")).isEmpty();
    }

    @Test
    void clienteInactivo_noCuenta() {
        var c = correo("cristo@italcol.com", "SCN 1", "", List.of());
        assertThat(reglas.evaluar(c, List.of(), BUZON, "Solicitudes")).isEmpty();
    }

    @Test
    void reenvioDesdeOtraCuentaGmail_usaRemitenteOriginal() {
        var c = correo("Alpha <contacto.alphasas@gmail.com>", "Fwd: SCN 5667 fugas", REENVIO, List.of());
        var m = reglas.evaluar(c, List.of(italcol()), "prueba.personal@gmail.com", "Solicitudes").orElseThrow();
        assertThat(m.cliente().getId()).isEqualTo(7L);
        assertThat(m.remitenteEfectivo()).isEqualTo("cristobalaguera@italcol.com");
    }

    @Test
    void reenvioDoble_saltaElReenvioIntermedio() {
        String doble = "---------- Forwarded message ---------\nDe: Alpha <contacto.alphasas@gmail.com>\nAsunto: Fwd: SCN 5667\n\n"
                + REENVIO + "Asunto: SCN 5667\n";
        var c = correo("prueba.personal@gmail.com", "Fwd: Fwd: SCN 5667 fugas", doble, List.of());
        var m = reglas.evaluar(c, List.of(italcol()), "prueba.personal@gmail.com", "Solicitudes").orElseThrow();
        assertThat(m.remitenteEfectivo()).isEqualTo("cristobalaguera@italcol.com");
        assertThat(m.referencia()).isEqualTo("SCN 5667");
    }

    @Test
    void reenvioDeCorreoPublico_sinCorporativo_seIgnora() {
        String texto = "---------- Forwarded message ---------\nDe: Pepe <pepe@hotmail.com>\n";
        var c = correo("Alpha <contacto.alphasas@gmail.com>", "Fwd: hola", texto, List.of());
        assertThat(reglas.evaluar(c, List.of(italcol()), "prueba.personal@gmail.com", "Solicitudes")).isEmpty();
    }
}
