# Balance general (ingresos de contratos vs gastos) — diseño

Aprobado por el usuario el 2026-12-16 ("si"). Primera parte; la nómina va después y entra como otra fuente de gastos.

## Intención
Ver en un solo lugar lo que la empresa tiene: lo que entró por contratos, lo que salió en compras (y luego nómina),
el resultado y el saldo en caja, más lo que está por cobrar y por pagar.

## Decisiones
- El balance cuenta el dinero **cuando se mueve**: ingreso = cobro recibido de un cliente; gasto = pago hecho.
  Lo facturado sin cobrar se muestra aparte como "por cobrar".
- Al pasar un contrato a **Facturado** se exige el **valor de la factura** (subtotal + IVA, igual que cotización y
  orden; la web lo prellena con la orden) y una fecha de vencimiento opcional (la web propone +30 días). Una nueva
  versión de la factura puede corregir el valor.
- **Cobros**: fecha, valor, forma de pago, referencia y comprobante opcionales; abonos permitidos; no superan el
  saldo; se anulan (borrado lógico), como los pagos de compras.
- **Caja** = saldo inicial + cobros − pagos, contados desde la fecha del saldo inicial. El saldo inicial lo fija solo
  el super administrador en Finanzas → Configuración.
- **Extensible a nómina**: el balance se arma con "movimientos" (ingreso o gasto) que entregan fuentes
  independientes (cobros de contratos, pagos de compras). La nómina será otra fuente.
- Fuera de alcance: utilidad por contrato (las compras no están ligadas a contratos), gastos directos y nómina.

## Pantalla: Finanzas → Balance (pestaña nueva, primera)
Rango de fechas (por defecto el mes actual). Tarjetas: Ingresos, Gastos, Resultado, Caja hoy. Por cobrar (vencido)
y por pagar (vencido). Gráfica ingresos vs gastos de 6 meses. Ingresos por cliente y gastos por categoría.
Tabla paginada "Por cobrar" (contratos facturados con saldo, botón Registrar cobro) y tabla paginada de movimientos.
El detalle del contrato muestra facturado, cobrado y saldo con sus cobros.

## Permisos
Todo vive bajo `/api/finanzas/**` (módulo Finanzas). Saldo inicial: solo super administrador.
