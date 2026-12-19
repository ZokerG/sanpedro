"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { fetchCobrosContrato, FORMAS_PAGO, type CobroDTO, type ContratoDetalleDTO } from "@/lib/api";
import { usePermisos } from "../PermisosProvider";
import { card, subText } from "./comun";
import { pesos } from "./ValorCotizacion";

const fecha = (iso: string | null) => iso ? new Date(iso + "T00:00:00").toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" }) : "—";

/** Factura del contrato: valor, vencimiento y, para quien tiene Finanzas, lo cobrado y el saldo. */
export function FacturaCobros({ contrato: c }: { contrato: ContratoDetalleDTO }) {
  const verFinanzas = usePermisos().tiene("FINANZAS");
  const [cobros, setCobros] = useState<CobroDTO[] | null>(null);

  useEffect(() => {
    if (!verFinanzas) return;
    fetchCobrosContrato(c.id).then(setCobros).catch(() => setCobros([]));
  }, [c.id, verFinanzas]);

  const vigentes = (cobros ?? []).filter((k) => !k.eliminado);
  const cobrado = vigentes.reduce((a, k) => a + k.valor, 0);
  const saldo = Math.max(0, (c.facturaTotal ?? 0) - cobrado);
  const hoy = new Date().toISOString().slice(0, 10);
  const vencida = saldo > 0 && c.facturaVence != null && c.facturaVence < hoy;

  return (
    <div style={{ ...card, padding: 18 }}>
      <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)" }}>Factura y cobro</h3>
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(150px, 1fr))", gap: 12, marginTop: 12 }}>
        <Dato label="Valor facturado" valor={pesos(c.facturaTotal)} detalle={`${pesos(c.facturaSubtotal)} + IVA ${c.facturaIvaPorcentaje ?? 0} %`} />
        <Dato label="Vence" valor={fecha(c.facturaVence)} alerta={vencida} />
        {verFinanzas && cobros && <Dato label="Cobrado" valor={pesos(cobrado)} />}
        {verFinanzas && cobros && <Dato label="Saldo" valor={saldo === 0 ? "Pagada" : pesos(saldo)} alerta={vencida} />}
      </div>
      {verFinanzas && vigentes.length > 0 && (
        <ul style={{ listStyle: "none", padding: 0, margin: "12px 0 0", display: "flex", flexDirection: "column", gap: 6 }}>
          {vigentes.map((k) => (
            <li key={k.id} style={{ display: "flex", justifyContent: "space-between", gap: 10, fontSize: 13, color: "var(--color-dark-brown)" }}>
              <span>{fecha(k.fecha)} · {FORMAS_PAGO[k.formaPago]}{k.referencia ? ` · ${k.referencia}` : ""}
                {k.comprobanteUrl && <> · <a href={k.comprobanteUrl} target="_blank" rel="noreferrer" style={{ color: "var(--color-primary)" }}>comprobante</a></>}
              </span>
              <strong style={{ fontVariantNumeric: "tabular-nums" }}>{pesos(k.valor)}</strong>
            </li>
          ))}
        </ul>
      )}
      {verFinanzas && saldo > 0 && (
        <p style={{ ...subText, fontSize: 12, marginTop: 10 }}>
          Los pagos del cliente se registran en <Link href="/dashboard/finanzas?tab=balance" style={{ color: "var(--color-primary)", fontWeight: 600 }}>Finanzas → Balance</Link>.
        </p>
      )}
    </div>
  );
}

function Dato({ label, valor, detalle, alerta }: { label: string; valor: string; detalle?: string; alerta?: boolean }) {
  return (
    <div>
      <div style={{ fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4 }}>{label}</div>
      <div style={{ fontSize: 14, fontWeight: 600, marginTop: 2, color: alerta ? "var(--color-primary)" : "var(--color-dark-brown)" }}>{valor}{alerta ? " · vencida" : ""}</div>
      {detalle && <div style={{ ...subText, marginTop: 2 }}>{detalle}</div>}
    </div>
  );
}
