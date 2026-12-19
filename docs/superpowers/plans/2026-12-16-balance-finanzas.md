# Balance general — plan

**Spec:** `docs/superpowers/specs/2026-12-16-balance-finanzas-design.md`

## Global Constraints
- Pesos enteros, HALF_UP. Logs con ids y valores, sin datos personales. Tablas paginadas. Sin `next build`.

## Review Focus
1. Cobro mayor al saldo → rechazado. 2. Cobro anulado deja de contar en ingresos, caja y saldo.
3. Pago de compra eliminado no cuenta. 4. Movimientos antes de la fecha del saldo inicial no tocan la caja.
5. Contrato cancelado o sin valor de factura no aparece por cobrar.

### Task 1 — Backend contrato: valor de la factura
Contrato: `factura_subtotal, factura_iva_porcentaje, factura_iva, factura_total, factura_vence`. Avanzar a FACTURADO
exige `valor` ("Indica el valor de la factura antes de IVA."), acepta `facturaVence`; nueva versión de FACTURA lo
puede corregir. DTO detalle/resumen exponen los campos. Test en `ValorCotizacionTest`.

### Task 2 — Backend cobros, saldo inicial y balance
`CobroContrato` + repo; `CobroService` (registrar, anular, porCobrar, deContrato); `ConfigFinanzas.saldoInicial,
fechaSaldoInicial`; `FuenteMovimientos` con `CobrosFuente` y `PagosCompraFuente`; `BalanceService.balance(desde, hasta)`.
Endpoints `/api/finanzas/balance`, `/por-cobrar`, `/contratos/{id}/cobros` (GET/POST multipart), `DELETE /cobros/{id}`,
`PUT /saldo-inicial`. Tests `CobroServiceTest`, `BalanceServiceTest`.

### Task 3 — Web
`api.ts`; pestaña Balance (`finanzas/Balance.tsx`); modal Registrar cobro; saldo inicial en Configuración de
finanzas; avanzar a Facturado con valor de factura y vencimiento; detalle de contrato con facturado/cobrado/saldo.
