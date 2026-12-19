package com.festival.infrastructure.config;

import com.festival.entity.Area;
import com.festival.entity.Banco;
import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.entity.Rol;
import com.festival.entity.TipoCuentaBancaria;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.AreaRepository;
import com.festival.infrastructure.persistence.repository.BancoRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import com.festival.infrastructure.persistence.repository.RolRepository;
import com.festival.infrastructure.persistence.repository.TipoCuentaBancariaRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import com.festival.infrastructure.security.Roles;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final RolRepository rolRepository;
    private final PersonalRepository personalRepository;
    private final PlantaRepository plantaRepository;
    private final AreaRepository areaRepository;
    private final JdbcTemplate jdbcTemplate;
    private final BancoRepository bancoRepository;
    private final TipoCuentaBancariaRepository tipoCuentaBancariaRepository;
    private final com.festival.infrastructure.persistence.repository.PerfilAccesoRepository perfilAccesoRepository;

    @Override
    @Transactional
    public void run(String... args) throws Exception {

        // Debe ir primero: convierte datos viejos antes de que JPA cargue entidades Personal
        migrarTiposPersonal();
        migrarContratos();

        // ─── Bancos ─────────────────────────────────────────
        inicializarBancos(List.of(
                "BANCOLOMBIA", "DAVIVIENDA", "BANCO_DE_BOGOTA", "BBVA",
                "BANCO_DE_OCCIDENTE", "AV_VILLAS", "BANCO_POPULAR",
                "NEQUI", "DAVIPLATA", "BANCO_AGRARIO", "COOPERATIVA"
        ));

        // ─── Tipos de Cuenta ────────────────────────────────
        inicializarTiposCuenta(List.of(
                "AHORROS", "CORRIENTE", "DEPOSITO_BAJO_MONTO"
        ));

        // ─── Roles de cargos organizacionales (para Personal) ──
        insertarRolSiNoExiste("DIRECTOR");
        insertarRolSiNoExiste("COORDINADOR");
        insertarRolSiNoExiste("EJECUTOR");
        insertarRolSiNoExiste("AUDITOR");
        insertarRolSiNoExiste("ASISTENTE");
        insertarRolSiNoExiste("LIDER_CAMPO");

        // ─── Roles de acceso al sistema (para Usuarios) ────────
        insertarRolSiNoExiste("SUPER_ADMIN");
        insertarRolSiNoExiste("ADMIN_LOGISTICA");
        insertarRolSiNoExiste("ADMIN_PRENSA");
        insertarRolSiNoExiste("ADMIN_ADMINISTRATIVO");
        insertarRolSiNoExiste(Roles.ENCARGADO_PLANTA);
        if (rolRepository.findByNombre(Roles.TRABAJADOR).isEmpty()) {
            Rol trabajador = rolRepository.save(new Rol(Roles.TRABAJADOR));
            migrarTrabajadores(trabajador);
        }

        // ─── Planta inicial ────────────────────────────────────
        inicializarPlantaPrincipal();
        migrarAdminsAPerfil();
        permitirDocumentosNuevos();
        permitirModulosNuevos();

        // ─── Usuario administrador inicial ─────────────────────
        if (usuarioRepository.count() == 0) {
            Rol adminRol = rolRepository.findByNombre("SUPER_ADMIN").orElseThrow();
            Usuario initialAdmin = Usuario.builder()
                    .nombre("Administrador")
                    .apellido("Sistema")
                    .email("admin@mifestival.com")
                    .password(passwordEncoder.encode("admin1234"))
                    .rol(adminRol)
                    .activo(true)
                    .build();
            usuarioRepository.save(initialAdmin);
        }
    }

    /**
     * Migración única (se ejecuta solo cuando se crea el rol TRABAJADOR): antes, a cada
     * trabajador se le asignaba un rol ADMIN_* según su tipo, lo que le daba permisos de
     * administrador. Todo usuario vinculado a un registro de personal pasa a TRABAJADOR.
     */
    private void migrarTrabajadores(Rol trabajador) {
        personalRepository.findAll().stream()
                .map(Personal::getUsuario)
                .filter(u -> u != null && u.getRol() != null
                        && !Roles.SUPER_ADMIN.equals(u.getRol().getNombre()))
                .forEach(u -> {
                    u.setRol(trabajador);
                    usuarioRepository.save(u);
                });
    }

    /**
     * Migración de la operación de festival a operación de planta (idempotente):
     * - LOGISTICO → OPERARIO y PRENSA → ADMINISTRATIVO.
     * - Elimina la restricción CHECK con los valores viejos del enum (la crea Hibernate).
     * - Elimina la columna numero_camiseta (reemplazada por las tallas de dotación).
     */
    private void migrarTiposPersonal() {
        Boolean existeTabla = jdbcTemplate.queryForObject(
                "SELECT to_regclass('public.personal') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(existeTabla)) return;

        jdbcTemplate.queryForList(
                "SELECT conname FROM pg_constraint WHERE conrelid = 'personal'::regclass AND contype = 'c' "
                        + "AND pg_get_constraintdef(oid) LIKE '%tipo_personal%'", String.class)
                .forEach(c -> jdbcTemplate.execute("ALTER TABLE personal DROP CONSTRAINT \"" + c + "\""));

        int operarios = jdbcTemplate.update(
                "UPDATE personal SET tipo_personal = 'OPERARIO' WHERE tipo_personal = 'LOGISTICO'");
        int administrativos = jdbcTemplate.update(
                "UPDATE personal SET tipo_personal = 'ADMINISTRATIVO' WHERE tipo_personal = 'PRENSA'");
        if (operarios + administrativos > 0) {
            log.info("Tipos de personal migrados: {} a OPERARIO, {} a ADMINISTRATIVO", operarios, administrativos);
        }

        jdbcTemplate.execute("ALTER TABLE personal DROP COLUMN IF EXISTS numero_camiseta");
    }

    /**
     * Ajustes del módulo de contratos (idempotente):
     * - El identificador pasó a ser el número de la orden de compra del cliente: los valores de la
     *   antigua columna "consecutivo" se copian a "numero_orden_compra" y la columna se elimina.
     * - El tipo de documento ORDEN_EJECUCION se llama ahora ORDEN_COMPRA.
     * - La tabla de secuencias ya no se usa.
     */
    private void migrarContratos() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS secuencias_contrato");
        if (existeColumna("contratos", "consecutivo")) {
            if (existeColumna("contratos", "numero_orden_compra")) {
                jdbcTemplate.update("UPDATE contratos SET numero_orden_compra = consecutivo "
                        + "WHERE numero_orden_compra IS NULL AND etapa NOT IN ('SOLICITUD', 'COTIZACION')");
            }
            jdbcTemplate.execute("ALTER TABLE contratos DROP COLUMN consecutivo");
            log.info("Contratos: columna 'consecutivo' migrada a 'numero_orden_compra'");
        }
        if (existeColumna("documentos_contrato", "tipo")) {
            eliminarChecks("documentos_contrato", "tipo");
            jdbcTemplate.update("UPDATE documentos_contrato SET tipo = 'ORDEN_COMPRA' WHERE tipo = 'ORDEN_EJECUCION'");
        }
    }

    private boolean existeColumna(String tabla, String columna) {
        Integer n = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public' "
                        + "AND table_name = ? AND column_name = ?", Integer.class, tabla, columna);
        return n != null && n > 0;
    }

    /** Los tipos de documento opcionales (afiliaciones, exámenes...) no estaban en el CHECK que creó Hibernate. */
    private void permitirDocumentosNuevos() {
        Boolean existe = jdbcTemplate.queryForObject("SELECT to_regclass('public.documentos_personal') IS NOT NULL", Boolean.class);
        if (Boolean.TRUE.equals(existe)) eliminarChecks("documentos_personal", "tipo_documento_requerido");
    }

    /** Los módulos nuevos del panel (p. ej. PROGRAMACION) no estaban en el CHECK que creó Hibernate sobre perfil_modulos. */
    private void permitirModulosNuevos() {
        Boolean existe = jdbcTemplate.queryForObject("SELECT to_regclass('public.perfil_modulos') IS NOT NULL", Boolean.class);
        if (Boolean.TRUE.equals(existe)) eliminarChecks("perfil_modulos", "modulo");
    }

    /** Elimina restricciones CHECK de Hibernate sobre una columna enum (tienen los valores viejos). */
    private void eliminarChecks(String tabla, String columna) {
        jdbcTemplate.queryForList(
                "SELECT conname FROM pg_constraint WHERE conrelid = ?::regclass AND contype = 'c' "
                        + "AND pg_get_constraintdef(oid) LIKE ?", String.class, tabla, "%" + columna + "%")
                .forEach(c -> jdbcTemplate.execute("ALTER TABLE " + tabla + " DROP CONSTRAINT \"" + c + "\""));
    }

    /**
     * Si aún no hay plantas, crea "Planta principal" con el área "General" y
     * asigna allí a todo el personal existente. Luego se gestiona desde la web.
     */
    /**
     * Migración idempotente a perfiles de acceso: los usuarios con los roles de administrador anteriores
     * (ADMIN_LOGISTICA, ADMIN_PRENSA, ADMIN_ADMINISTRATIVO) y sin perfil reciben el perfil "Administración",
     * con todos los módulos menos Configuración, para que no pierdan el acceso que tenían.
     */
    private void migrarAdminsAPerfil() {
        java.util.Set<String> viejos = java.util.Set.of(Roles.ADMIN_LOGISTICA, Roles.ADMIN_PRENSA, Roles.ADMIN_ADMINISTRATIVO);
        List<Usuario> pendientes = usuarioRepository.findAll().stream()
                .filter(u -> u.getRol() != null && viejos.contains(u.getRol().getNombre()) && u.getPerfilAcceso() == null)
                .toList();
        if (pendientes.isEmpty()) return;
        com.festival.entity.PerfilAcceso perfil = perfilAccesoRepository.findAll().stream()
                .filter(p -> "Administración".equalsIgnoreCase(p.getNombre())).findFirst()
                .orElseGet(() -> {
                    com.festival.entity.PerfilAcceso p = new com.festival.entity.PerfilAcceso();
                    p.setNombre("Administración");
                    p.setDescripcion("Creado al migrar los roles de administrador anteriores");
                    p.setActivo(true);
                    p.getModulos().addAll(java.util.EnumSet.complementOf(
                            java.util.EnumSet.of(com.festival.entity.ModuloPanel.CONFIGURACION)));
                    return perfilAccesoRepository.save(p);
                });
        pendientes.forEach(u -> {
            u.setPerfilAcceso(perfil);
            usuarioRepository.save(u);
        });
        log.info("Migración a perfiles de acceso: {} usuario(s) con el perfil Administración", pendientes.size());
    }

    private void inicializarPlantaPrincipal() {
        if (plantaRepository.count() > 0) return;

        Planta planta = plantaRepository.save(new Planta("Planta principal"));
        Area area = areaRepository.save(new Area("General", planta));

        List<Personal> sinPlanta = personalRepository.findAll().stream()
                .filter(p -> p.getPlanta() == null)
                .toList();
        sinPlanta.forEach(p -> {
            p.setPlanta(planta);
            p.setArea(area);
        });
        personalRepository.saveAll(sinPlanta);
        log.info("Creada 'Planta principal' y asignados {} trabajadores", sinPlanta.size());
    }

    private void insertarRolSiNoExiste(String nombre) {
        if (rolRepository.findByNombre(nombre).isEmpty()) {
            rolRepository.save(new Rol(nombre));
        }
    }

    private void inicializarBancos(List<String> nombres) {
        for (String nombre : nombres) {
            if (bancoRepository.findByNombre(nombre).isEmpty()) {
                bancoRepository.save(new Banco(nombre));
            }
        }
    }

    private void inicializarTiposCuenta(List<String> nombres) {
        for (String nombre : nombres) {
            if (tipoCuentaBancariaRepository.findByNombre(nombre).isEmpty()) {
                tipoCuentaBancariaRepository.save(new TipoCuentaBancaria(nombre));
            }
        }
    }
}
