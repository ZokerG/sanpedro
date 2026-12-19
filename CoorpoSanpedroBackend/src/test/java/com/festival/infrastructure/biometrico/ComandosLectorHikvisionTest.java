package com.festival.infrastructure.biometrico;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ComandosLectorHikvisionTest {

    @Test
    void leeLaCapturaDelXml() {
        var c = ComandosLectorHikvision.leerCaptura("<?xml version=\"1.0\"?><CaptureFingerPrint><fingerData>QUJD\n</fingerData>"
                + "<fingerNo>2</fingerNo><fingerPrintQuality>88</fingerPrintQuality></CaptureFingerPrint>");
        assertThat(c.datos()).isEqualTo("QUJD");
        assertThat(c.calidad()).isEqualTo(88);
    }

    @Test
    void capturaSinDatos_esNula() {
        assertThat(ComandosLectorHikvision.leerCaptura("<ResponseStatus><statusCode>3</statusCode></ResponseStatus>")).isNull();
    }

    @Test
    void progresoDeLaHuella() {
        assertThat(ComandosLectorHikvision.estadoHuella("{ \"FingerPrintStatus\": { \"StatusList\": [{ \"id\": 1, \"cardReaderRecvStatus\": 1 }], \"totalStatus\": 1 } }"))
                .isEqualTo(1);
        assertThat(ComandosLectorHikvision.estadoHuella("{ \"FingerPrintStatus\": { \"StatusList\": [{ \"id\": 1, \"cardReaderRecvStatus\": 4 }], \"totalStatus\": 1 } }"))
                .isEqualTo(4);
        assertThat(ComandosLectorHikvision.estadoHuella("{ \"FingerPrintStatus\": { \"totalStatus\": 0 } }")).isNull();
    }
}
