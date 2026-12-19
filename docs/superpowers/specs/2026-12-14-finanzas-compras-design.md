# Finanzas: compras con aprobación por monto — Diseño

**Fecha:** 2026-12-14 · **Estado:** pendiente de aprobación

## Intención

Finanzas deja de ser el lugar donde los trabajadores piden plata y pasa a llevar **todas las compras de la empresa**. Se registran solo desde la web, se controlan ahí y se pagan ahí. La aprobación debe proteger el dinero **sin frenar el trabajo**: lo pequeño pasa directo y solo lo grande espera al super administrador.

## Metas

- Eliminar las solicitudes de compra hechas por trabajadores (web y backend).
- Registrar cada compra con proveedor, planta, categoría, valores con IVA, factura y soportes.
- **Aprobación por monto:**
  - total por debajo de **$1.000.000** → aprobada al registrarse;
  - desde $1.000.000 → "Por aprobar", y solo el **super administrador** la aprueba o rechaza.
- Controlar los pagos: qué se debe, qué vence y qué ya se pagó, con comprobantes.
- Un tablero con el gasto por mes, planta, categoría y proveedor, exportable a Excel.

## No metas

- **Contratos.** Siguen en su módulo; las compras no se ligan a contratos.
- **Presupuestos por planta.** Mejora futura, para cuando quieran usarlos.
- Inventario, contabilidad formal (PUC) y facturación electrónica.
- Compras desde la app del celular.

## Anti-metas

- **Aprobaciones que frenen el día a día:**
  - nada de formularios para aprobar;
  - aprobar o rechazar es un clic desde la lista;
  - rechazar solo pide el motivo.
- Que una compra aprobada cambie después de valor sin que nadie se entere.

## Enfoques considerados

- **A. Aprobación por monto** (elegido): lo menor al tope se aprueba solo; lo mayor lo aprueba el super administrador.
- B. Registrar todo y revisar después: es lo más rápido, pero el control llega cuando la plata ya salió.
- C. Presupuesto mensual por planta: es el control más fino, pero exige mantener presupuestos. Queda como mejora futura.

## Cómo funciona

### Proveedores

- Es un catálogo simple: nombre, NIT, teléfono, correo, banco y número de cuenta, y si está activo.
- Al registrar una compra se elige de la lista o se crea en el momento ("+ Nuevo proveedor").
- No se pueden repetir NIT.

### Categorías

Son configurables desde la web: nombre y si está activa. Arrancan con estas: Insumos, Transporte, Alimentación, Herramientas y equipos, Mantenimiento, Servicios, Dotación y EPP, Otros.

### La compra

Campos:
- fecha de compra;
- proveedor;
- planta (opcional: hay gastos generales de oficina);
- categoría;
- descripción (hasta 300 caracteres);
- n.° de factura (opcional);
- subtotal, IVA y total (total = subtotal + IVA; el IVA puede ser 0);
- fecha de vencimiento del pago (opcional; vacía = de contado);
- forma de pago: transferencia, efectivo, tarjeta o crédito con el proveedor;
- soportes: factura o cotización, en PDF o imagen, uno o varios;
- quién la registró y cuándo.

**Estado de aprobación:**

| Estado | Cuándo |
|---|---|
| `APROBADA` | Total < tope al registrarse, o la registró el super administrador, o el super administrador la aprobó. |
| `POR_APROBAR` | Total ≥ tope y la registró alguien que no es super administrador. |
| `RECHAZADA` | El super administrador la rechazó; queda con el motivo. |
| `ANULADA` | Se canceló (error de registro, compra que no se hizo). Solo si no tiene pagos. |

**Reglas de aprobación:**
- El tope se compara contra el **total con IVA**. Vale **$1.000.000** por defecto y el super administrador lo cambia desde la web (Configuración de finanzas).
- Solo el super administrador aprueba y rechaza.
- **Editar una compra aprobada:**
  - si el total nuevo supera el tope y quien edita no es super administrador, vuelve a `POR_APROBAR`;
  - el cambio de valor queda en el historial.
- **Corregir una compra rechazada:** quien la registró puede corregirla y reenviarla; vuelve a evaluarse con el tope.
- Una compra `POR_APROBAR` o `RECHAZADA` **no se puede pagar**.

**Estado de pago:**
- Se calcula a partir de los pagos registrados: `PENDIENTE` (sin pagos), `ABONADA` (pagos menores al total) o `PAGADA` (pagos = total).
- **Vencida** cuando tiene vencimiento, ya pasó la fecha y no está pagada.

### Pagos

- Cada pago guarda fecha, valor, forma de pago, referencia (n.° de transferencia) y comprobante (archivo).
- Una compra puede tener varios pagos (abonos), pero la suma no puede superar el total.
- Un pago mal registrado se puede eliminar, y queda en el historial.

### Historial

Cada compra muestra quién hizo qué y cuándo:
- registró;
- aprobó o rechazó, con el motivo;
- editó, con el valor anterior y el nuevo;
- pagó;
- anuló.

### Avisos

- En el menú, "Finanzas" muestra un número con las compras **por aprobar** (solo para el super administrador).
- En el inicio del panel, la tarjeta de finanzas muestra:
  - las compras por aprobar;
  - lo que vence esta semana;
  - el gasto del mes.

  Esto reemplaza las cifras de solicitudes que hay hoy.
- Sin correos ni notificaciones al celular en esta versión.

## Pantallas (web, Finanzas)

1. **Compras** (pestaña principal):
   - Lista con filtros por mes o rango, planta, categoría, proveedor, estado de aprobación y estado de pago, y una búsqueda por descripción o n.° de factura.
   - Cada fila muestra fecha, proveedor, descripción, planta, total, aprobación, pago y acciones.
   - Para el super administrador, cada fila `POR_APROBAR` tiene **✓ Aprobar** y **✕ Rechazar** a la vista. Rechazar abre un campo de motivo de una línea.
   - Botón "Nueva compra".
2. **Detalle de compra** (panel lateral): datos, soportes, pagos con "Registrar pago" e historial.
3. **Por pagar:**
   - Compras aprobadas no pagadas, ordenadas por vencimiento.
   - Vencidas en rojo, y las que vencen en los próximos 7 días resaltadas.
   - Total adeudado y total por proveedor.
4. **Resumen:**
   - KPIs del mes: gasto total, por aprobar, por pagar y vencido.
   - Gasto por mes en los últimos 6 meses (barras).
   - Gasto por planta, por categoría y por proveedor (top 10).
   - "Exportar a Excel" de las compras filtradas, con sus pagos.
5. **Configuración** (solo el super administrador): el tope de aprobación, las categorías y los proveedores.

## Quitar las solicitudes de trabajadores

- **Se eliminan:**
  - backend: `SolicitudCompra`, `EstadoSolicitudCompra`, `CategoriaCompra`, sus DTO, servicio y `SolicitudCompraController`;
  - web: sus funciones en `api.ts` y la página actual de Finanzas, que se reemplaza.
- La tabla `solicitudes_compra` **no se borra de la base** (con `ddl-auto=update` queda huérfana). Borrarla es un paso manual aparte, después de confirmar que no hay datos que conservar.

## Datos y seguridad

- **Tablas nuevas:** `proveedores`, `categorias_gasto`, `compras`, `compras_soportes`, `compras_pagos`, `compras_eventos` y `config_finanzas` (una fila con el tope).
- Los valores en `BigDecimal` (pesos sin decimales al mostrarlos).
- Los archivos van al bucket bajo `finanzas/compras/{id}/…` y **no** entran en la retención de 3 días de las fotos de asistencia.
- **Permisos:**
  - todo `/api/finanzas/**` es para administradores;
  - aprobar o rechazar, cambiar el tope y anular compras aprobadas es solo para el super administrador.
- **Logs:**
  - se registra quién aprobó, rechazó o pagó, con el id de la compra y el valor;
  - no se registran datos bancarios del proveedor ni nombres de archivos.

## Lo que queda a criterio de quien implemente

- La forma exacta de los endpoints y DTO.
- Si el resumen se calcula en SQL o en memoria (el volumen es bajo).
- La librería de gráficas del resumen: usar lo que ya tenga la web; si no hay, barras simples con CSS.
