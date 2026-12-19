package com.festival.infrastructure.security;

import java.util.Set;

/** Nombres de los roles de acceso al sistema. */
public final class Roles {

    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    public static final String ADMIN_LOGISTICA = "ADMIN_LOGISTICA";
    public static final String ADMIN_PRENSA = "ADMIN_PRENSA";
    public static final String ADMIN_ADMINISTRATIVO = "ADMIN_ADMINISTRATIVO";

    /** Trabajador de planta: no usa la app; su asistencia la registra la encargada. */
    public static final String TRABAJADOR = "TRABAJADOR";

    /** Encargada de una planta: usa la app para registrar entrada y salida con foto. */
    public static final String ENCARGADO_PLANTA = "ENCARGADO_PLANTA";

    /** Autoridad de quien entra al panel (super administrador o perfil de acceso activo). */
    public static final String PANEL = "PANEL";

    /** Autoridad que exige SecurityConfig para las rutas de un módulo. */
    public static String modulo(com.festival.entity.ModuloPanel m) {
        return "MOD_" + m.name();
    }

    /** Roles de administrador del esquema anterior (se migran al perfil "Administración"). */
    public static final String[] ADMINS = {SUPER_ADMIN, ADMIN_LOGISTICA, ADMIN_PRENSA, ADMIN_ADMINISTRATIVO};

    public static boolean esAdmin(String rol) {
        return rol != null && Set.of(ADMINS).contains(rol);
    }

    private Roles() {}
}
