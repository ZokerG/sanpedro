# Configuración de la empresa (parte 1) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Los pasos usan casillas (`- [ ]`).

**Goal:** página **Configuración** con las pestañas Empresa (identificación, representante y marca) y Cargos. La
marca (nombre, colores y logo) se aplica a todo el panel y al login.

**Architecture:** tabla de una sola fila `configuracion_empresa` con un servicio y un controlador en
`/api/configuracion`. La marca tiene una lectura pública, que incluye el logo servido por el backend con caché. En
la web, un proveedor de marca reemplaza las variables CSS y guarda los colores en `localStorage`. Los cargos usan
un servicio propio sobre la tabla `roles` que excluye los roles de sistema.

**Tech Stack:** Spring Boot 4 / Java 21 / JPA (`ddl-auto=update`), S3; Next.js 15 / React 19.

**Spec:** `docs/superpowers/specs/2026-12-16-configuracion-empresa-design.md`

## Global Constraints

- Editar: solo `SUPER_ADMIN`. Leer los datos completos: cualquier administrador. La marca es pública y nunca
  incluye NIT, dirección ni representante.
- Valores iniciales: nombre comercial "Alpha Digital", razón social "Alpha Digital", color principal `#C0392B` y
  barra `#2D1B0E` (café oscuro actual de la barra).
- Logo: PNG, JPG o WEBP de hasta 2 MB (**sin SVG**; ver la decisión en el registro). Se guarda en S3 bajo
  `empresa/logo-<timestamp>.<ext>`.
- Los logs nunca incluyen valores; solo quién y qué campos.
- No ejecutar `next build`; verificar con `npx tsc --noEmit -p .` y `./mvnw -q test`. Toda tabla va paginada.

## Review Focus

1. Un color con formato inválido o de 3 dígitos → 400 con un mensaje claro; nunca se guarda.
2. Lectura pública de la marca sin token → 200 y solo nombre, colores y versión del logo.
3. Un admin que no es Super Admin intenta PUT o POST → 403.
4. Desactivar un cargo con trabajadores asignados se permite; editar un rol de sistema → 400.
5. Una barra de color claro → el texto de la barra pasa a oscuro y sigue siendo legible.

---

### Task 1: Backend — empresa y marca

**Files:**
- Crear `entity/ConfiguracionEmpresa.java`, `persistence/repository/ConfiguracionEmpresaRepository.java`,
  `application/dto/configuracion/{EmpresaDTO,EmpresaRequestDTO,MarcaDTO}.java`,
  `application/service/configuracion/ConfiguracionEmpresaService.java`,
  `web/controller/ConfiguracionController.java`.
- Modificar `SecurityConfig.java`.
- Test: `ConfiguracionEmpresaServiceTest`.

**Interfaces:**
- `EmpresaDTO actual()`: crea la fila con los valores iniciales si no existe.
- `EmpresaDTO actualizar(EmpresaRequestDTO, Usuario)`.
- `EmpresaDTO subirLogo(MultipartFile, Usuario)`.
- `MarcaDTO marca()`, con `nombreComercial`, `colorPrimario`, `colorBarra`, `logoVersion` (Long o null).
- `Optional<Logo> logo()`, con bytes y tipo.
- Rutas:
  - `GET /api/configuracion/empresa`
  - `PUT /api/configuracion/empresa` (SUPER_ADMIN)
  - `POST /api/configuracion/empresa/logo` (SUPER_ADMIN)
  - `DELETE /api/configuracion/empresa/logo` (SUPER_ADMIN)
  - `GET /api/configuracion/marca` (público)
  - `GET /api/configuracion/marca/logo` (público, `Cache-Control: max-age=86400`, `X-Content-Type-Options: nosniff`)

- [ ] Tests:
  - `actual_sinFila_creaValoresIniciales` → nombre "Alpha Digital" y los colores iniciales.
  - `actualizar_colorInvalido_falla` ("rojo", "#FFF", "#GG0000") con el mensaje "El color principal debe tener
    el formato #RRGGBB.".
  - `actualizar_sinRazonSocialONit_falla`.
  - `actualizar_normalizaColoresAMayusculas`.
  - `subirLogo_svgOGrande_falla`.
  - `subirLogo_png_guardaEnS3_yCambiaVersion`.
  - `marca_noExponeDatosPrivados`, que verifica que los campos del record son exactamente los 4.
- [ ] Ver que fallan (RED); implementar; `./mvnw -q test` en verde.

### Task 2: Backend — cargos

**Files:**
- Crear `application/service/configuracion/CargoService.java` y `application/dto/configuracion/{CargoDTO,CargoRequestDTO}.java`.
- Rutas en `ConfiguracionController`.
- `PersonalRepository.countByCargo_Id(Long)`.
- Test: `CargoServiceTest`.

**Interfaces:**
- `List<CargoDTO> listar()`, donde `CargoDTO` tiene id, nombre, descripción, activo y número de trabajadores.
  Excluye los `ROLES_DE_SISTEMA`.
- `crear` / `actualizar(id, …)` / `cambiarActivo(id)`.
- Rutas: `GET /api/configuracion/cargos` (admins); `POST` y `PUT /{id}` y `PATCH /{id}/activo` (SUPER_ADMIN).

- [ ] Tests:
  - `listar_excluyeRolesDeSistema_yCuentaTrabajadores`.
  - `crear_nombreRepetido_sinImportarMayusculas_falla`.
  - `crear_nombreDeSistema_falla`.
  - `actualizar_rolDeSistema_falla`.
- [ ] RED; implementar; suite completa en verde.

### Task 3: Web — marca dinámica

**Files:**
- Crear `src/app/MarcaProvider.tsx`, con `useMarca()`, aplicación de variables CSS, `localStorage` y texto de
  contraste.
- Modificar `src/config/brand.ts` (por defecto "Alpha Digital", "AD"), `app/layout.tsx` (script inline que aplica
  los colores guardados antes de pintar), `app/page.tsx` (login) y `dashboard/layout.tsx` (logo, nombre, color de
  texto de la barra, ítem "Configuración" con el icono Settings).
- `lib/api.ts` agrega `fetchMarca` y `urlLogo(version)`.

- [ ] `npx tsc --noEmit -p .` OK.

### Task 4: Web — página Configuración

**Files:**
- Crear `src/app/dashboard/configuracion/page.tsx` con las pestañas `?tab=empresa|cargos`,
  `configuracion/Empresa.tsx` (formulario, vista previa de la barra y el botón, aviso de contraste por debajo de
  4,5:1, subir y quitar el logo, solo lectura si no es Super Admin) y `configuracion/Cargos.tsx` (tabla paginada y
  modal para crear y editar).
- `lib/api.ts`: tipos y llamadas.

- [ ] `npx tsc --noEmit -p .` OK. Registrar en el registro la decisión sobre SVG.
