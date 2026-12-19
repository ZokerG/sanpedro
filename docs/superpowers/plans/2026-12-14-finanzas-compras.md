# Finanzas: compras con aprobación por monto — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reemplazar las solicitudes de trabajadores por un módulo de compras de la empresa con estas piezas:
- aprobación por monto (≥ tope → super administrador);
- pagos y abonos;
- proveedores y categorías;
- un resumen.

**Architecture:**
- Backend, paquete `com.festival`:
  - entidades nuevas;
  - un `CompraService` con las reglas (aprobación, edición, pagos, historial);
  - catálogos simples (proveedores, categorías, configuración);
  - `FinanzasController` bajo `/api/finanzas`.
- Web: la página `dashboard/finanzas` se reescribe con 4 pestañas (Compras, Por pagar, Resumen, Configuración).

**Tech Stack:** Spring Boot 4 / Java 21 / JPA; Next.js + TypeScript.

**Spec:** `docs/superpowers/specs/2026-12-14-finanzas-compras-design.md`

## Global Constraints

- **Comandos de verificación:**
  - Backend: `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw -q -o test`.
  - Web: `npx tsc --noEmit -p .` (nunca `next build`).
- **Sin commits.** Pruebas de arranque en el puerto 8099, matando solo ese proceso.
- **Tope de aprobación:** por defecto `1000000` y se compara contra el total con IVA. `total >= tope` → `POR_APROBAR` (salvo que la registre el SUPER_ADMIN).
- **Solo SUPER_ADMIN:** aprobar, rechazar, cambiar el tope y anular una compra aprobada.
- **Logs:** id, valor y usuario. Nunca datos bancarios ni nombres de archivo.
- **Archivos:** en el bucket bajo `finanzas/compras/{id}/…`.
- **Textos al usuario:**
  - `Solo el super administrador puede aprobar compras.`
  - `Esta compra no está por aprobar.`
  - `La compra debe estar aprobada para registrar pagos.`
  - `El pago supera el saldo pendiente ({saldo}).`
  - `No se puede anular una compra con pagos registrados.`
  - `Ya existe un proveedor con ese NIT.`
  - `El total debe ser mayor que cero.`
  - `Escribe el motivo del rechazo.`

## Review Focus

1. **Edición por un no super administrador que sube el total por encima del tope:** vuelve a `POR_APROBAR`.
2. **Compra con pagos:** no se puede bajar el total por debajo de lo ya pagado.
3. **Pago exacto del saldo:** queda `PAGADA`; un centavo más se rechaza.
4. **Cambio del tope:** no re-evalúa las compras ya registradas; solo afecta a las nuevas y a las ediciones.
5. **Proveedor inactivo:** no aparece al registrar, pero sus compras viejas siguen mostrándolo.

---

### Task 1: Quitar las solicitudes de trabajadores

- [ ] Borrar del backend `SolicitudCompra`, `EstadoSolicitudCompra`, `CategoriaCompra`, `dto/solicitudcompra/*`, su use case, el servicio, el repositorio y `SolicitudCompraController`, y las referencias que queden (grep).
- [ ] Web: quitar de `api.ts` las funciones y tipos de solicitudes. El inicio del panel (`dashboard/page.tsx`) deja de pedirlas; la tarjeta se reemplaza en la Task 5.
- [ ] La suite del backend compila y pasa.

### Task 2: Modelo y catálogos (backend)

- **Entidades:**
  - `Proveedor`: nombre, nit (único, nullable), telefono, email, banco, numeroCuenta, activo.
  - `CategoriaGasto`: nombre (único), activa.
  - `ConfigFinanzas`: id fijo 1, `topeAprobacion` BigDecimal.
  - `Compra`:
    - fechaCompra, proveedor, planta?, categoria, descripcion(300), numeroFactura?;
    - subtotal, iva, total;
    - fechaVencimiento?, formaPago enum;
    - estado enum `EstadoCompra {APROBADA, POR_APROBAR, RECHAZADA, ANULADA}`, motivoRechazo;
    - registradaPor (Usuario), aprobadaPor?, aprobadaEn?.
  - `CompraSoporte`: compra, ruta, nombreOriginal, tipoContenido, subidoEn.
  - `PagoCompra`: compra, fecha, valor, formaPago, referencia?, comprobanteRuta?, registradoPor, eliminado (soft).
  - `EventoCompra`: compra, tipo enum `{REGISTRADA, APROBADA, RECHAZADA, EDITADA, REENVIADA, PAGO, PAGO_ELIMINADO, ANULADA}`, detalle(300), usuario, fecha.
- `FormaPago {TRANSFERENCIA, EFECTIVO, TARJETA, CREDITO}`.
- **Semilla** idempotente (`ApplicationRunner`): las 8 categorías y la configuración con un tope de 1.000.000 si no existe.
- **Endpoints de catálogos** (`/api/finanzas`):
  - `GET/POST/PUT proveedores`;
  - `GET/POST/PUT categorias`;
  - `GET/PUT config` (PUT solo SUPER_ADMIN).
- Test: `ProveedorServiceTest` → nit duplicado rechazado.

### Task 3: Reglas de compra (backend, TDD)

`CompraService`:
- `registrar(dto, archivos, usuario)`;
- `editar(id, dto, usuario)`;
- `aprobar(id, usuario)`;
- `rechazar(id, motivo, usuario)`;
- `reenviar(id, dto, usuario)` (la edición de una rechazada);
- `anular(id, motivo, usuario)`;
- `agregarSoportes`;
- `detalle(id)`;
- `listar(filtros)`.

Tests en `CompraServiceTest`:
- `bajoTope_quedaAprobada`
- `enTope_quedaPorAprobar`
- `superAdminRegistraGrande_quedaAprobada`
- `aprobar_soloSuperAdmin`
- `aprobarNoPorAprobar_409`
- `rechazarSinMotivo_400`
- `editarAprobadaSubiendoSobreTope_vuelvePorAprobar`
- `editarBajoLoPagado_rechazado`
- `anularConPagos_rechazado`
- `totalCero_rechazado`
- `cadaAccion_dejaEvento`

### Task 4: Pagos, por pagar y resumen (backend, TDD)

- `registrarPago(compraId, dto, comprobante, usuario)` y `eliminarPago(pagoId, usuario)`.
- El estado de pago (`PENDIENTE`/`ABONADA`/`PAGADA`) y `vencida` se calculan en el DTO.
- `porPagar()`: compras aprobadas con saldo > 0, ordenadas por vencimiento (nulos al final).
- `resumen(desde, hasta, plantaId?)`:
  - totales: gastado (aprobadas), por aprobar, por pagar, vencido;
  - serie de los últimos 6 meses;
  - agrupado por planta, categoría y proveedor (top 10).
- Endpoint de soportes y comprobantes: devuelve una URL prefirmada.
- Tests:
  - `pagoExactoSaldo_pagada`
  - `pagoSobreSaldo_rechazado`
  - `pagoACompraNoAprobada_rechazado`
  - `abono_quedaAbonada`
  - `eliminarPago_recalcula`
  - `resumen_soloCuentaAprobadas`

### Task 5: Web

- `lib/api.ts`: tipos y funciones de finanzas.
- `dashboard/finanzas/page.tsx` con 4 pestañas:
  - **Compras:**
    - filtros, lista y "Nueva compra" (modal con proveedor y "+ Nuevo", planta, categoría, valores con el total automático, vencimiento, forma de pago y soportes);
    - ✓/✕ en las filas por aprobar (SUPER_ADMIN);
    - detalle en panel lateral con soportes, pagos ("Registrar pago") e historial.
  - **Por pagar:** lista por vencimiento con vencidas y próximas resaltadas, el total adeudado y el total por proveedor.
  - **Resumen:** KPIs, barras de 6 meses y gasto por planta, categoría y proveedor, con exportación CSV de las compras filtradas.
  - **Configuración:** el tope (solo SUPER_ADMIN), las categorías y los proveedores.
- Inicio del panel: la tarjeta de finanzas con por aprobar, lo que vence esta semana y el gasto del mes.
- Menú: un número con las compras por aprobar para SUPER_ADMIN.
- `tsc` sin errores.

### Task 6: Verificación

- [ ] Suite del backend completa.
- [ ] Arranque en el 8099: se crean las tablas y la semilla, y `/api/finanzas/compras` sin token → 401.
- [ ] Web: tsc.
- [ ] Self-review contra el spec y el Review Focus.
