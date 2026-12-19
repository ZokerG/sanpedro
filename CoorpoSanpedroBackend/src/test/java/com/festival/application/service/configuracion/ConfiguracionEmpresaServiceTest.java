package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.dto.configuracion.EmpresaRequestDTO;
import com.festival.application.dto.configuracion.MarcaDTO;
import com.festival.entity.ConfiguracionEmpresa;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.ConfiguracionEmpresaRepository;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.time.*;
import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConfiguracionEmpresaServiceTest {

    ConfiguracionEmpresaRepository repo;
    S3StorageService s3;
    ConfiguracionEmpresaService servicio;
    ConfiguracionEmpresa guardada;
    Usuario admin = new Usuario();

    @BeforeEach
    void setUp() {
        repo = mock(ConfiguracionEmpresaRepository.class);
        s3 = mock(S3StorageService.class);
        when(repo.findById(ConfiguracionEmpresa.ID)).thenAnswer(i -> Optional.ofNullable(guardada));
        when(repo.save(any())).thenAnswer(i -> guardada = i.getArgument(0));
        servicio = new ConfiguracionEmpresaService(repo, s3,
                Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota")));
        admin.setEmail("admin@empresa.com");
    }

    static EmpresaRequestDTO solicitud(String primario, String barra) {
        return new EmpresaRequestDTO("Alpha Oil Company S.A.S.", "900589418-8", "Alpha Digital", "CR 8 C 26 30", "Neiva",
                "3123085036", "contacto@alpha.com", "https://alpha.com",
                "Boris Bautista", "CC", "1075000000", "Gerente", primario, barra);
    }

    @Test
    void actual_sinFila_creaValoresIniciales() {
        EmpresaDTO e = servicio.actual();
        assertThat(e.nombreComercial()).isEqualTo("Alpha Digital");
        assertThat(e.razonSocial()).isEqualTo("Alpha Digital");
        assertThat(e.colorPrimario()).isEqualTo("#C0392B");
        assertThat(e.colorBarra()).isEqualTo("#2D1B0E");
        assertThat(e.representanteCargo()).isEqualTo("Representante legal");
        assertThat(e.logoVersion()).isNull();
    }

    @Test
    void actualizar_colorInvalido_falla() {
        for (String malo : new String[]{"rojo", "#FFF", "#GG0000", ""}) {
            assertThatThrownBy(() -> servicio.actualizar(solicitud(malo, "#112233"), admin))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("El color principal debe tener el formato #RRGGBB.");
        }
        assertThatThrownBy(() -> servicio.actualizar(solicitud("#112233", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El color de la barra debe tener el formato #RRGGBB.");
    }

    @Test
    void actualizar_sinRazonSocialONit_falla() {
        EmpresaRequestDTO s = solicitud("#112233", "#445566");
        assertThatThrownBy(() -> servicio.actualizar(new EmpresaRequestDTO(" ", s.nit(), s.nombreComercial(), null, null, null, null,
                null, null, null, null, null, s.colorPrimario(), s.colorBarra()), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("La razón social es obligatoria.");
        assertThatThrownBy(() -> servicio.actualizar(new EmpresaRequestDTO("X", "", s.nombreComercial(), null, null, null, null,
                null, null, null, null, null, s.colorPrimario(), s.colorBarra()), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El NIT es obligatorio.");
    }

    @Test
    void actualizar_normalizaColoresAMayusculas_yGuarda() {
        EmpresaDTO e = servicio.actualizar(solicitud("#1a2b3c", "#0f0f0f"), admin);
        assertThat(e.colorPrimario()).isEqualTo("#1A2B3C");
        assertThat(e.colorBarra()).isEqualTo("#0F0F0F");
        assertThat(e.razonSocial()).isEqualTo("Alpha Oil Company S.A.S.");
        assertThat(e.representanteCargo()).isEqualTo("Gerente");
    }

    @Test
    void actualizar_sinNombreComercial_usaRazonSocial() {
        EmpresaRequestDTO s = solicitud("#112233", "#445566");
        EmpresaDTO e = servicio.actualizar(new EmpresaRequestDTO(s.razonSocial(), s.nit(), "  ", null, null, null, null,
                null, null, null, null, null, s.colorPrimario(), s.colorBarra()), admin);
        assertThat(e.nombreComercial()).isEqualTo("Alpha Oil Company S.A.S.");
        assertThat(e.representanteCargo()).isEqualTo("Representante legal");
    }

    @Test
    void subirLogo_svgOGrande_falla() {
        assertThatThrownBy(() -> servicio.subirLogo(new MockMultipartFile("archivo", "logo.svg", "image/svg+xml", new byte[]{1}), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El logo debe ser PNG, JPG o WEBP.");
        assertThatThrownBy(() -> servicio.subirLogo(new MockMultipartFile("archivo", "logo.png", "image/png", new byte[2 * 1024 * 1024 + 1]), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El logo pesa más de 2 MB.");
        verifyNoInteractions(s3);
    }

    @Test
    void subirLogo_png_guardaEnS3_yCambiaVersion() {
        EmpresaDTO e = servicio.subirLogo(new MockMultipartFile("archivo", "Logo Final.PNG", "image/png", new byte[]{1, 2, 3}), admin);
        verify(s3).uploadBytes(startsWith("empresa/logo-"), any(), eq("image/png"));
        assertThat(guardada.getLogoRuta()).startsWith("empresa/logo-").endsWith(".png");
        assertThat(e.logoVersion()).isNotNull();
    }

    @Test
    void marca_noExponeDatosPrivados() {
        assertThat(Arrays.stream(MarcaDTO.class.getRecordComponents()).map(c -> c.getName()).toList())
                .containsExactly("nombreComercial", "colorPrimario", "colorBarra", "logoVersion");
        MarcaDTO m = servicio.marca();
        assertThat(m.nombreComercial()).isEqualTo("Alpha Digital");
    }
}
