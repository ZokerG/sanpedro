package com.festival.infrastructure.web.controller;

import com.festival.application.dto.configuracion.*;
import com.festival.application.service.configuracion.CargoService;
import com.festival.application.service.configuracion.ConfiguracionEmpresaService;
import com.festival.entity.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

/** Configuración de la empresa (identificación y marca) y cargos del personal. Editar: solo SUPER_ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/configuracion")
@RequiredArgsConstructor
@Tag(name = "Configuración", description = "Empresa, marca y cargos")
public class ConfiguracionController {

    private final ConfiguracionEmpresaService empresa;
    private final CargoService cargos;
    private final com.festival.application.service.configuracion.TipoPersonalService tiposPersonal;
    private final com.festival.application.service.configuracion.PermisosService permisos;

    // ─── Marca (pública: la usa el login) ───

    @GetMapping("/marca")
    @Operation(summary = "Nombre comercial, colores y versión del logo (público)")
    public ResponseEntity<MarcaDTO> marca() {
        return ResponseEntity.ok(empresa.marca());
    }

    @GetMapping("/marca/logo")
    @Operation(summary = "Imagen del logo (público). Usar ?v=<logoVersion> para refrescar la caché")
    public ResponseEntity<byte[]> logo() {
        return empresa.logo()
                .<ResponseEntity<byte[]>>map(l -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(l.tipo()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Content-Security-Policy", "default-src 'none'; sandbox")
                        .body(l.datos()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ─── Empresa ───

    @GetMapping("/empresa")
    public ResponseEntity<EmpresaDTO> empresa() {
        return ResponseEntity.ok(empresa.actual());
    }

    @PutMapping("/empresa")
    public ResponseEntity<EmpresaDTO> actualizar(@AuthenticationPrincipal Usuario usuario, @RequestBody EmpresaRequestDTO dto) {
        return ResponseEntity.ok(empresa.actualizar(dto, usuario));
    }

    @PostMapping(value = "/empresa/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Sube el logo (PNG, JPG o WEBP, máx. 2 MB)")
    public ResponseEntity<EmpresaDTO> subirLogo(@AuthenticationPrincipal Usuario usuario, @RequestPart("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(empresa.subirLogo(archivo, usuario));
    }

    @DeleteMapping("/empresa/logo")
    public ResponseEntity<EmpresaDTO> quitarLogo(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(empresa.quitarLogo(usuario));
    }

    // ─── Cargos ───

    @GetMapping("/cargos")
    public ResponseEntity<List<CargoDTO>> cargos() {
        return ResponseEntity.ok(cargos.listar());
    }

    @PostMapping("/cargos")
    public ResponseEntity<CargoDTO> crearCargo(@AuthenticationPrincipal Usuario usuario, @RequestBody CargoRequestDTO dto) {
        return ResponseEntity.ok(cargos.crear(dto, usuario));
    }

    @PutMapping("/cargos/{id}")
    public ResponseEntity<CargoDTO> actualizarCargo(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                    @RequestBody CargoRequestDTO dto) {
        return ResponseEntity.ok(cargos.actualizar(id, dto, usuario));
    }

    @PatchMapping("/cargos/{id}/activo")
    @Operation(summary = "Activa o desactiva el cargo (no se quita a quienes ya lo tienen)")
    public ResponseEntity<CargoDTO> cambiarActivo(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(cargos.cambiarActivo(id, usuario));
    }

    // ─── Tipos de personal ───

    @GetMapping("/tipos-personal")
    @Operation(summary = "Tipos de personal (lectura para cualquier usuario del panel: lo usa el formulario de trabajadores)")
    public ResponseEntity<List<TipoPersonalDTO>> tiposPersonal() {
        return ResponseEntity.ok(tiposPersonal.listar());
    }

    @PostMapping("/tipos-personal")
    public ResponseEntity<TipoPersonalDTO> crearTipoPersonal(@AuthenticationPrincipal Usuario usuario,
                                                             @RequestBody TipoPersonalRequestDTO dto) {
        return ResponseEntity.ok(tiposPersonal.crear(dto, usuario));
    }

    @PutMapping("/tipos-personal/{id}")
    public ResponseEntity<TipoPersonalDTO> actualizarTipoPersonal(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                                  @RequestBody TipoPersonalRequestDTO dto) {
        return ResponseEntity.ok(tiposPersonal.actualizar(id, dto, usuario));
    }

    @PatchMapping("/tipos-personal/{id}/activo")
    @Operation(summary = "Activa o desactiva el tipo de personal (no se quita a quienes ya lo tienen)")
    public ResponseEntity<TipoPersonalDTO> cambiarActivoTipoPersonal(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(tiposPersonal.cambiarActivo(id, usuario));
    }

    // ─── Permisos (solo super administrador: SecurityConfig) ───

    @GetMapping("/permisos/perfiles")
    public ResponseEntity<List<PerfilAccesoDTO>> perfiles() {
        return ResponseEntity.ok(permisos.perfiles());
    }

    @PostMapping("/permisos/perfiles")
    public ResponseEntity<PerfilAccesoDTO> crearPerfil(@AuthenticationPrincipal Usuario usuario, @RequestBody PerfilAccesoRequestDTO dto) {
        return ResponseEntity.ok(permisos.crear(dto, usuario));
    }

    @PutMapping("/permisos/perfiles/{id}")
    public ResponseEntity<PerfilAccesoDTO> actualizarPerfil(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
                                                            @RequestBody PerfilAccesoRequestDTO dto) {
        return ResponseEntity.ok(permisos.actualizar(id, dto, usuario));
    }

    @PatchMapping("/permisos/perfiles/{id}/activo")
    @Operation(summary = "Activa o desactiva el perfil (desactivar corta el acceso de quienes lo tienen)")
    public ResponseEntity<PerfilAccesoDTO> cambiarActivoPerfil(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return ResponseEntity.ok(permisos.cambiarActivo(id, usuario));
    }

    @GetMapping("/permisos/personas")
    public ResponseEntity<List<PersonaAccesoDTO>> personas() {
        return ResponseEntity.ok(permisos.personas());
    }

    @PutMapping("/permisos/personas/{personalId}")
    @Operation(summary = "Asigna (o quita con perfilId null) el perfil de acceso al panel de un trabajador")
    public ResponseEntity<PersonaAccesoDTO> asignarPerfil(@AuthenticationPrincipal Usuario usuario, @PathVariable Long personalId,
                                                         @RequestBody AsignarPerfilDTO dto) {
        return ResponseEntity.ok(permisos.asignar(personalId, dto.perfilId(), usuario));
    }
}
