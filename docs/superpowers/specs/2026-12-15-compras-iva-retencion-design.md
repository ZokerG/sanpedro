# Compras: IVA por porcentaje y retención — diseño corto

**Fecha:** 2026-12-15 · **Pedido por:** Carlos ("digitar IVA manual no va")

## Intención
Registrar una compra escribiendo el valor una sola vez, como viene en la factura, y elegir porcentajes: nada de calcular el IVA a mano.

## Decidido con Carlos
- Una sola tarifa de IVA por compra, con opción "varias tarifas" para facturas mixtas.
- Retención aparte del IVA.
- Dos selectores: IVA y retención, con porcentajes de 0,5 en 0,5 (0 % … 19 % para IVA; 0 % … 11 % para retención) o "Otro %" para escribir el porcentaje.

## Decisiones mías (corregibles)
- El valor se escribe una vez; un interruptor dice si **ya incluye IVA**. Con IVA incluido: base = redondeo(valor / (1 + p)), IVA = valor − base, para que el total sea exactamente el de la factura.
- **Varias tarifas:** tramos `{base, %}`; subtotal = Σ bases, IVA = Σ redondeo(base × %). En ese modo `ivaPorcentaje` queda vacío.
- **Retención** = redondeo(subtotal × %), sobre la base sin IVA (como la retención en la fuente). Neto a pagar = total − retención.
- **Saldo y pagos** se miden contra el neto a pagar. **Tope de aprobación y reportes de gasto** siguen con el total con IVA.
- Redondeo al peso, mitad hacia arriba. Porcentajes entre 0 y 100, hasta 2 decimales.
- **El servidor calcula todos los montos**; la web solo muestra la vista previa. El request deja de recibir `subtotal` e `iva`.
- Compras ya registradas: retención vacía cuenta como 0; tarifa vacía se muestra como "—".
- Web: campo de pesos con separador de miles, plazo en un toque (Contado / 15 / 30 / 60 días / fecha), panel lateral.

## No incluido
ReteIVA y ReteICA como campos separados (una sola retención por ahora); detalle por ítems.
