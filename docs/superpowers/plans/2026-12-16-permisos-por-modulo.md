# Permisos por módulo (parte 2) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Los pasos usan casillas (`- [ ]`).

**Goal:** perfiles de acceso con módulos (sí/no) asignados a personas. El backend exige el módulo en sus rutas y la
barra lateral muestra solo esos módulos.

**Architecture:**
- `PerfilAcceso` tiene un conjunto de `ModuloPanel` y se asigna con `Usuario.perfilAcceso`.
- `Usuario.getAuthorities()` agrega `PANEL` y `MOD_<MODULO>`; el Super Admin las tiene todas.
- `SecurityConfig` exige `MOD_x` en las rutas de cada módulo y `PANEL` en los catálogos. Lo demás queda para
  SUPER_ADMIN.
- La web lee `GET /api/cuenta/permisos`.

**Tech Stack:** Spring Boot 4 / JPA / Spring Security; Next.js 15.

**Spec:** `docs/superpowers/specs/2026-12-16-permisos-por-modulo-design.md`

## Global Constraints

- Módulos: ASISTENCIA, TRABAJADORES, PLANTAS, CONTRATOS, FINANZAS, CONFIGURACION. Resumen es para todo el panel.
- `/api/configuracion/permisos/**` es solo SUPER_ADMIN. Las reglas que ya eran de SUPER_ADMIN se mantienen.
- Catálogos para `PANEL` (solo GET):
  - `/api/plantas`, `/api/plantas/*/areas`, `/api/plantas/*/turnos`;
  - `/api/bancos/**`, `/api/tipos-cuenta-bancaria/**`, `/api/roles/**`;
  - `/api/personal/opciones`, con solo id, nombre y cargo.
- Entra al panel: SUPER_ADMIN, o un usuario activo con un perfil activo.
- Logs con ids, sin datos personales. Toda tabla va paginada. Sin `next build`.

## Review Focus

1. Un perfil inactivo o quitado → 403 en la siguiente petición y el login se rechaza.
2. Una ruta nueva no clasificada → solo SUPER_ADMIN.
3. Un usuario con CONTRATOS pide `GET /api/personal` → 403; `GET /api/personal/opciones` → 200 sin datos bancarios.
4. Nadie que no sea SUPER_ADMIN puede tocar `/api/configuracion/permisos/**`.
5. Al Super Admin no se le asigna perfil desde Permisos.

---

### Task 1: Backend — modelo, autoridades y servicio

- Crear:
  - `entity/ModuloPanel.java` y `entity/PerfilAcceso.java` (`perfiles_acceso` + `perfil_modulos`);
  - `PerfilAccesoRepository`;
  - DTO `configuracion/{PerfilAccesoDTO, PerfilAccesoRequestDTO, PersonaAccesoDTO, AsignarPerfilDTO, PermisosCuentaDTO}`;
  - `service/configuracion/PermisosService.java`.
- Modificar:
  - `Usuario` (`perfilAcceso` EAGER, `getAuthorities`, `tieneAccesoPanel()`, `modulos()`);
  - `Roles` (`PANEL`, `autoridadModulo`);
  - `AuthServiceImpl` (login con `tieneAccesoPanel()`);
  - `DataInitializer` (migración de ADMIN_* al perfil "Administración").
- Tests:
  - `UsuarioPermisosTest`: Super Admin → todas; perfil activo → sus módulos + PANEL; perfil inactivo o
    TRABAJADOR sin perfil → ninguna.
  - `PermisosServiceTest`:
    - nombre repetido;
    - sin módulos → "Elige al menos un módulo.";
    - asignar a un personal sin usuario;
    - asignar al Super Admin → "El super administrador ya tiene acceso a todo.";
    - quitar (null);
    - contar personas por perfil.

### Task 2: Backend — rutas y seguridad

- `ConfiguracionController`:
  - `/permisos/perfiles` con GET, POST, PUT `/{id}` y PATCH `/{id}/activo`;
  - `/permisos/personas` con GET y PUT `/{personalId}`.
- `CuentaController`: `GET /permisos`.
- `PersonalController`: `GET /opciones?tipo=`.
- `SecurityConfig`, en este orden: reglas existentes de SUPER_ADMIN, públicas, permisos, catálogos, módulos y
  `anyRequest` SUPER_ADMIN.
- Verificar: suite en verde, arranque en el puerto 8099, `/api/cuenta/permisos` sin token → 401.

### Task 3: Web

- `lib/api.ts`: llamadas de permisos y `fetchPersonalOpciones`. `SelectorResponsable` usa la lista de opciones.
- `PermisosProvider` (contexto) en `dashboard/layout.tsx`:
  - la barra filtra por módulo;
  - una ruta de un módulo sin permiso → `router.replace("/dashboard")`.
- Resumen: carga solo lo de los módulos que la persona tiene (`allSettled`) y oculta las tarjetas del resto.
- `configuracion/page.tsx`: pestaña **Permisos** (solo Super Admin) con `Permisos.tsx`, que tiene perfiles con
  casillas y personas con su perfil asignado, ambas tablas paginadas.
- Verificar: `npx tsc --noEmit -p .`.
