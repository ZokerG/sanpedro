package com.festival.infrastructure.biometrico;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.infrastructure.logging.Trazas;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LectorHikvisionTest {

    static final ObjectMapper JSON = new ObjectMapper();

    static final String HUELLA = """
            {"ipAddress":"192.168.1.200","dateTime":"2026-12-18T12:37:26-05:00","eventType":"AccessControllerEvent",
             "AccessControllerEvent":{"deviceName":"DS-K1T804AMF","majorEventType":5,"subEventType":38,
             "employeeNoString":"1234567890","serialNo":31,"attendanceStatus":"undefined"}}""";

    @Test
    void parser_separaBloquesAunqueLleguenPartidos_yGuardaElIncompleto() {
        ParserAlertStream p = new ParserAlertStream();
        List<String> salida = new ArrayList<>();
        String stream = "--boundary\r\nContent-Type: application/json\r\nContent-Length: 10\r\n\r\n" + HUELLA
                + "\r\n--boundary\r\nContent-Type: application/json\r\n\r\n{\"eventType\":\"heartBeat\"}\r\n--boundary\r\n"
                + "Content-Type: application/json\r\n\r\n{\"eventType\":\"incompl";
        int corte = 37;
        salida.addAll(p.agregar(stream.substring(0, corte)));
        salida.addAll(p.agregar(stream.substring(corte, 200)));
        salida.addAll(p.agregar(stream.substring(200)));

        assertThat(salida).hasSize(2);
        assertThat(salida.get(0)).contains("\"serialNo\":31");
        assertThat(salida.get(1)).isEqualTo("{\"eventType\":\"heartBeat\"}");
        assertThat(p.agregar("eto\"}\r\n--boundary")).containsExactly("{\"eventType\":\"incompleto\"}");
    }

    @Test
    void parser_ignoraPartesSinJson() {
        assertThat(new ParserAlertStream().agregar("--boundary\r\n<?xml version=\"1.0\"?>\r\n--boundary")).isEmpty();
    }

    @Test
    void digest_coincideConElEjemploDelRfc2617() {
        String www = "Digest realm=\"testrealm@host.com\", qop=\"auth,auth-int\", "
                + "nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\", opaque=\"5ccc069c403ebaf9f0171e9517f40e41\"";
        String h = DigestHikvision.cabecera(www, "GET", "/dir/index.html", "Mufasa", "Circle Of Life", "0a4f113b");
        assertThat(h).startsWith("Digest username=\"Mufasa\"")
                .contains("realm=\"testrealm@host.com\"", "uri=\"/dir/index.html\"", "qop=auth", "nc=00000001",
                        "cnonce=\"0a4f113b\"", "response=\"6629fae49393a05397450978507c4ef1\"",
                        "opaque=\"5ccc069c403ebaf9f0171e9517f40e41\"");
    }

    @Test
    void evento_enVivo_huellaEsMarcacion() throws Exception {
        EventoLector e = EventoLector.desdeAlertStream(JSON.readTree(HUELLA)).orElseThrow();
        assertThat(e.major()).isEqualTo(5);
        assertThat(e.sub()).isEqualTo(38);
        assertThat(e.serial()).isEqualTo(31L);
        assertThat(e.cedula()).isEqualTo("1234567890");
        assertThat(e.fechaHora()).isEqualTo(OffsetDateTime.parse("2026-12-18T12:37:26-05:00"));
        assertThat(e.dispositivo()).isEqualTo("DS-K1T804AMF");
        assertThat(e.esMarcacion()).isTrue();
        assertThat(e.metodo()).isEqualTo("HUELLA");
    }

    @Test
    void evento_deBusqueda_usaMajorMinorYTime() throws Exception {
        EventoLector e = EventoLector.desdeAcsEvent(JSON.readTree("""
                {"major":5,"minor":1,"time":"2026-12-19T01:10:47+08:00","employeeNoString":"99","serialNo":11}""")).orElseThrow();
        assertThat(e.sub()).isEqualTo(1);
        assertThat(e.metodo()).isEqualTo("TARJETA");
        assertThat(e.fechaHora()).isEqualTo(OffsetDateTime.parse("2026-12-19T01:10:47+08:00"));
        assertThat(e.esMarcacion()).isTrue();
    }

    @Test
    void evento_puertaLatidoOSinCedula_noEsMarcacion() throws Exception {
        assertThat(EventoLector.desdeAlertStream(JSON.readTree("{\"eventType\":\"heartBeat\"}"))).isEmpty();
        EventoLector puerta = EventoLector.desdeAlertStream(JSON.readTree(HUELLA.replace("\"subEventType\":38", "\"subEventType\":21"))).orElseThrow();
        assertThat(puerta.esMarcacion()).isFalse();
        EventoLector sinCedula = EventoLector.desdeAlertStream(JSON.readTree(HUELLA.replace("1234567890", ""))).orElseThrow();
        assertThat(sinCedula.esMarcacion()).isFalse();
    }

    @Test
    void trazas_enmascaraDocumento() {
        assertThat(Trazas.documento("1234567890")).isEqualTo("******7890");
        assertThat(Trazas.documento("99")).isEqualTo("**");
        assertThat(Trazas.documento(null)).isEqualTo("-");
    }
}
