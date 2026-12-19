package com.festival.application.service.ubicacion;

import com.festival.application.dto.ubicacion.ResultadoUbicacion;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.entity.EstadoUbicacion;
import com.festival.entity.Planta;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorUbicacionTest {

    private static final double LAT = 4.0, LON = -75.0;
    /** Grados de latitud por metro (aprox.). */
    private static final double GRADO_POR_METRO = 1.0 / 111_195.0;

    private Planta planta(Integer radio) {
        Planta p = new Planta("Planta 1");
        p.setLatitud(LAT);
        p.setLongitud(LON);
        p.setRadioMetros(radio);
        return p;
    }

    private UbicacionCelular aMetros(double metros, double precision) {
        return new UbicacionCelular(LAT + metros * GRADO_POR_METRO, LON, precision, false);
    }

    @Test
    void dentroDelRadio_verificada() {
        ResultadoUbicacion r = ValidadorUbicacion.validar(planta(150), aMetros(100, 20));
        assertThat(r.estado()).isEqualTo(EstadoUbicacion.VERIFICADA);
        assertThat(r.distanciaMetros()).isBetween(95, 105);
        assertThat(r.motivo()).isNull();
    }

    @Test
    void bordeExacto_aceptado() {
        ResultadoUbicacion r = ValidadorUbicacion.validar(planta(150), aMetros(169.5, 20));
        assertThat(r.estado()).isEqualTo(EstadoUbicacion.VERIFICADA);
    }

    @Test
    void unMetroFueraDelBorde_rechazado() {
        assertThatThrownBy(() -> ValidadorUbicacion.validar(planta(150), aMetros(171.5, 20)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fueraDelRadio_rechazada() {
        assertThatThrownBy(() -> ValidadorUbicacion.validar(planta(150), aMetros(1000, 20)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Estás a ")
                .hasMessageContaining("m de la planta. Debes estar en la planta para marcar.");
    }

    @Test
    void simulada_rechazada() {
        UbicacionCelular u = new UbicacionCelular(LAT, LON, 5.0, true);
        assertThatThrownBy(() -> ValidadorUbicacion.validar(planta(150), u))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La ubicación del celular parece simulada. Desactiva las apps de ubicación falsa e intenta de nuevo.");
    }

    @Test
    void sinUbicacion_noVerificada() {
        for (UbicacionCelular u : new UbicacionCelular[]{null, new UbicacionCelular(null, LON, 10.0, false),
                new UbicacionCelular(LAT, null, 10.0, null)}) {
            ResultadoUbicacion r = ValidadorUbicacion.validar(planta(150), u);
            assertThat(r.estado()).isEqualTo(EstadoUbicacion.NO_VERIFICADA);
            assertThat(r.motivo()).isEqualTo("Sin ubicación del celular");
        }
    }

    @Test
    void precisionMala_noVerificada() {
        ResultadoUbicacion r = ValidadorUbicacion.validar(planta(150), aMetros(5000, 250));
        assertThat(r.estado()).isEqualTo(EstadoUbicacion.NO_VERIFICADA);
        assertThat(r.motivo()).isEqualTo("Precisión del GPS insuficiente (250 m)");
    }

    @Test
    void plantaSinCoordenadas_noVerificada() {
        Planta p = new Planta("Sin coordenadas");
        ResultadoUbicacion r = ValidadorUbicacion.validar(p, aMetros(10, 5));
        assertThat(r.estado()).isEqualTo(EstadoUbicacion.NO_VERIFICADA);
        assertThat(r.motivo()).isEqualTo("Planta sin ubicación configurada");
    }

    @Test
    void radioNulo_usa150() {
        assertThat(ValidadorUbicacion.validar(planta(null), aMetros(140, 0)).estado())
                .isEqualTo(EstadoUbicacion.VERIFICADA);
        assertThatThrownBy(() -> ValidadorUbicacion.validar(planta(null), aMetros(200, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
