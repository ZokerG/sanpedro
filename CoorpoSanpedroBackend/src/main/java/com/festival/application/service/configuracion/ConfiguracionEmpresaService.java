package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.dto.configuracion.EmpresaRequestDTO;
import com.festival.application.dto.configuracion.MarcaDTO;
import com.festival.entity.ConfiguracionEmpresa;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.ConfiguracionEmpresaRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.logging.Trazas;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.util.*;
import java.util.regex.Pattern;

@Slf4j
@Service
public class ConfiguracionEmpresaService {

    static final long MAX_BYTES_LOGO = 2L * 1024 * 1024;
    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    /** Sin SVG: servido desde la API podría ejecutar scripts. */
    private static final Map<String, String> TIPOS_LOGO = Map.of("png", "image/png", "jpg", "image/jpeg",
            "jpeg", "image/jpeg", "webp", "image/webp");

    public record Logo(byte[] datos, String tipo) {}

    private final ConfiguracionEmpresaRepository repo;
    private final S3StorageService s3;
    private final Clock clock;

    public ConfiguracionEmpresaService(ConfiguracionEmpresaRepository repo, S3StorageService s3, Clock clock) {
        this.repo = repo;
        this.s3 = s3;
        this.clock = clock;
    }

    @Transactional
    public EmpresaDTO actual() {
        return dto(fila());
    }

    @Transactional
    public MarcaDTO marca() {
        ConfiguracionEmpresa e = fila();
        return new MarcaDTO(e.getNombreComercial(), e.getColorPrimario(), e.getColorBarra(), e.getLogoVersion());
    }

    @Transactional
    public EmpresaDTO actualizar(EmpresaRequestDTO r, Usuario usuario) {
        String razonSocial = obligatorio(r.razonSocial(), 200, "La razón social es obligatoria.");
        String nit = obligatorio(r.nit(), 30, "El NIT es obligatorio.");
        String primario = color(r.colorPrimario(), "El color principal debe tener el formato #RRGGBB.");
        String barra = color(r.colorBarra(), "El color de la barra debe tener el formato #RRGGBB.");

        ConfiguracionEmpresa e = fila();
        Map<String, Object> antes = new LinkedHashMap<>(campos(e));
        e.setRazonSocial(razonSocial);
        e.setNit(nit);
        String comercial = opcional(r.nombreComercial(), 100);
        e.setNombreComercial(comercial != null ? comercial : recortar(razonSocial, 100));
        e.setDireccion(opcional(r.direccion(), 200));
        e.setCiudad(opcional(r.ciudad(), 100));
        e.setTelefono(opcional(r.telefono(), 50));
        e.setCorreo(opcional(r.correo(), 150));
        e.setSitioWeb(opcional(r.sitioWeb(), 200));
        e.setRepresentanteNombre(opcional(r.representanteNombre(), 150));
        e.setRepresentanteTipoDocumento(opcional(r.representanteTipoDocumento(), 10));
        e.setRepresentanteDocumento(opcional(r.representanteDocumento(), 30));
        String cargo = opcional(r.representanteCargo(), 100);
        e.setRepresentanteCargo(cargo != null ? cargo : ConfiguracionEmpresa.CARGO_REPRESENTANTE_INICIAL);
        e.setColorPrimario(primario);
        e.setColorBarra(barra);
        repo.save(e);

        Map<String, Object> despues = campos(e);
        List<String> cambiados = despues.keySet().stream().filter(k -> !Objects.equals(antes.get(k), despues.get(k))).toList();
        log.info("Configuración de la empresa actualizada por {}: campos={}", Trazas.correo(usuario.getEmail()), cambiados);
        return dto(e);
    }

    @Transactional
    public EmpresaDTO subirLogo(MultipartFile archivo, Usuario usuario) {
        if (archivo == null || archivo.isEmpty()) throw new IllegalArgumentException("Selecciona la imagen del logo.");
        String nombre = archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename().toLowerCase(Locale.ROOT);
        String ext = nombre.contains(".") ? nombre.substring(nombre.lastIndexOf('.') + 1) : "";
        String tipo = TIPOS_LOGO.get(ext);
        if (tipo == null) throw new IllegalArgumentException("El logo debe ser PNG, JPG o WEBP.");
        if (archivo.getSize() > MAX_BYTES_LOGO) throw new IllegalArgumentException("El logo pesa más de 2 MB.");
        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo leer la imagen del logo.");
        }
        long version = clock.millis();
        String ruta = "empresa/logo-" + version + "." + ("jpeg".equals(ext) ? "jpg" : ext);
        s3.uploadBytes(ruta, datos, tipo);

        ConfiguracionEmpresa e = fila();
        String anterior = e.getLogoRuta();
        e.setLogoRuta(ruta);
        e.setLogoTipo(tipo);
        e.setLogoVersion(version);
        repo.save(e);
        borrarSilencioso(anterior);
        log.info("Logo de la empresa actualizado por {} ({} KB)", Trazas.correo(usuario.getEmail()), datos.length / 1024);
        return dto(e);
    }

    @Transactional
    public EmpresaDTO quitarLogo(Usuario usuario) {
        ConfiguracionEmpresa e = fila();
        String anterior = e.getLogoRuta();
        e.setLogoRuta(null);
        e.setLogoTipo(null);
        e.setLogoVersion(null);
        repo.save(e);
        borrarSilencioso(anterior);
        log.info("Logo de la empresa quitado por {}", Trazas.correo(usuario.getEmail()));
        return dto(e);
    }

    @Transactional(readOnly = true)
    public Optional<Logo> logo() {
        return repo.findById(ConfiguracionEmpresa.ID).filter(e -> e.getLogoRuta() != null).map(e -> {
            try {
                return new Logo(s3.downloadFile(e.getLogoRuta()), e.getLogoTipo());
            } catch (Exception ex) {
                log.warn("No se pudo descargar el logo de la empresa: {}", ex.getClass().getSimpleName());
                return null;
            }
        });
    }

    // ─── Apoyo ───

    private ConfiguracionEmpresa fila() {
        return repo.findById(ConfiguracionEmpresa.ID).orElseGet(() -> repo.save(new ConfiguracionEmpresa()));
    }

    private void borrarSilencioso(String ruta) {
        if (ruta == null) return;
        try {
            s3.deleteFile(ruta);
        } catch (Exception ex) {
            log.warn("No se pudo borrar el logo anterior: {}", ex.getClass().getSimpleName());
        }
    }

    private static EmpresaDTO dto(ConfiguracionEmpresa e) {
        return new EmpresaDTO(e.getRazonSocial(), e.getNit(), e.getNombreComercial(), e.getDireccion(), e.getCiudad(),
                e.getTelefono(), e.getCorreo(), e.getSitioWeb(), e.getRepresentanteNombre(), e.getRepresentanteTipoDocumento(),
                e.getRepresentanteDocumento(), e.getRepresentanteCargo(), e.getColorPrimario(), e.getColorBarra(), e.getLogoVersion());
    }

    /** Solo para saber qué campos cambiaron (el log nunca lleva los valores). */
    private static Map<String, Object> campos(ConfiguracionEmpresa e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("razonSocial", e.getRazonSocial());
        m.put("nit", e.getNit());
        m.put("nombreComercial", e.getNombreComercial());
        m.put("direccion", e.getDireccion());
        m.put("ciudad", e.getCiudad());
        m.put("telefono", e.getTelefono());
        m.put("correo", e.getCorreo());
        m.put("sitioWeb", e.getSitioWeb());
        m.put("representanteNombre", e.getRepresentanteNombre());
        m.put("representanteTipoDocumento", e.getRepresentanteTipoDocumento());
        m.put("representanteDocumento", e.getRepresentanteDocumento());
        m.put("representanteCargo", e.getRepresentanteCargo());
        m.put("colorPrimario", e.getColorPrimario());
        m.put("colorBarra", e.getColorBarra());
        return m;
    }

    private static String color(String v, String mensaje) {
        if (v == null || !HEX.matcher(v.strip()).matches()) throw new IllegalArgumentException(mensaje);
        return v.strip().toUpperCase(Locale.ROOT);
    }

    private static String obligatorio(String v, int max, String mensaje) {
        String s = opcional(v, max);
        if (s == null) throw new IllegalArgumentException(mensaje);
        return s;
    }

    private static String opcional(String v, int max) {
        if (v == null || v.isBlank()) return null;
        return recortar(v.strip(), max);
    }

    private static String recortar(String v, int max) {
        return v.length() > max ? v.substring(0, max) : v;
    }
}
