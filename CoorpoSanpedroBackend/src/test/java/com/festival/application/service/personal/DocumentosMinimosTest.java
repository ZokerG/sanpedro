package com.festival.application.service.personal;

import com.festival.entity.TipoDocumentoRequerido;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentosMinimosTest {

    @Test
    void activoExigeLos4ObligatoriosDeLaWeb_sinLaFotoDePerfil() {
        assertThat(PersonalServiceImpl.DOCUMENTOS_MINIMOS).containsExactlyInAnyOrder(
                TipoDocumentoRequerido.CEDULA, TipoDocumentoRequerido.RUT,
                TipoDocumentoRequerido.CERTIFICADO_BANCARIO, TipoDocumentoRequerido.CONTRATO_FIRMADO);
    }
}
