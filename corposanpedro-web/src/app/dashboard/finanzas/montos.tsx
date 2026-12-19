"use client";

import { useEffect, useId, useState } from "react";
import type { TramoIva } from "@/lib/api";

// ─── Cálculo (vista previa; el servidor recalcula y manda) ─────────────────
// Mismo criterio que MontosCompra.java: redondeo al peso, mitad hacia arriba.

export interface Montos {
  subtotal: number;
  iva: number;
  total: number;
  retencion: number;
  totalAPagar: number;
}

const peso = (v: number) => Math.round(v);

export function calcularMontos(
  valor: number, ivaIncluido: boolean, ivaPct: number, tramos: TramoIva[] | null, retencionPct: number,
): Montos {
  let subtotal: number;
  let iva: number;
  if (tramos && tramos.length > 0) {
    subtotal = tramos.reduce((a, t) => a + peso(t.base), 0);
    iva = tramos.reduce((a, t) => a + peso((peso(t.base) * t.porcentaje) / 100), 0);
  } else if (ivaIncluido) {
    const v = peso(valor);
    subtotal = peso((v * 100) / (100 + ivaPct));
    iva = v - subtotal;
  } else {
    subtotal = peso(valor);
    iva = peso((subtotal * ivaPct) / 100);
  }
  const total = subtotal + iva;
  const retencion = peso((subtotal * retencionPct) / 100);
  return { subtotal, iva, total, retencion, totalAPagar: total - retencion };
}

/** "19 %", "2,5 %". */
export const pct = (p: number) => `${p.toLocaleString("es-CO", { maximumFractionDigits: 2 })} %`;

// ─── Campo de pesos con separador de miles ─────────────────────────────────

const miles = (n: number) => n.toLocaleString("es-CO", { maximumFractionDigits: 0 });

export function CampoPesos({ valor, onChange, id, required, autoFocus, ariaLabel, style }: {
  valor: number | null;
  onChange: (v: number | null) => void;
  id?: string;
  required?: boolean;
  autoFocus?: boolean;
  ariaLabel?: string;
  style?: React.CSSProperties;
}) {
  const [texto, setTexto] = useState(valor != null ? miles(valor) : "");
  // Si el valor cambia desde fuera (p. ej. al editar), refleja el nuevo número.
  useEffect(() => {
    const actual = Number(texto.replace(/\D/g, "")) || null;
    if (actual !== valor) setTexto(valor != null ? miles(valor) : "");
  }, [valor]); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <div style={{ position: "relative", ...style }}>
      <span style={{ position: "absolute", left: 12, top: "50%", transform: "translateY(-50%)", fontSize: 14, color: "#7A6650", pointerEvents: "none" }}>$</span>
      <input
        id={id}
        inputMode="numeric"
        autoComplete="off"
        required={required}
        autoFocus={autoFocus}
        aria-label={ariaLabel}
        value={texto}
        placeholder="0"
        onChange={(e) => {
          const digitos = e.target.value.replace(/\D/g, "").slice(0, 13);
          const n = digitos ? Number(digitos) : null;
          setTexto(n != null ? miles(n) : "");
          onChange(n);
        }}
        style={{
          width: "100%", height: 42, padding: "0 12px 0 26px", borderRadius: 10, border: "1px solid #E2DCD2",
          fontSize: 16, fontWeight: 600, fontVariantNumeric: "tabular-nums", color: "var(--color-dark-brown)",
          backgroundColor: "#FFF", outline: "none", boxSizing: "border-box",
        }}
      />
    </div>
  );
}

// ─── Selector de porcentaje: comunes, de 0,5 en 0,5, u "Otro %" ────────────

const pasos = (max: number) => Array.from({ length: max * 2 }, (_, i) => (i + 1) / 2);

export const OPCIONES_IVA = { comunes: [19, 5, 0], max: 19, etiquetaCero: "Exento / 0 %" };
export const OPCIONES_RETENCION = { comunes: [0, 1, 2.5, 3.5, 4, 6, 10, 11], max: 11, etiquetaCero: "Sin retención" };

export function SelectorPorcentaje({ valor, onChange, opciones, id, ariaLabel }: {
  valor: number;
  onChange: (v: number) => void;
  opciones: { comunes: number[]; max: number; etiquetaCero: string };
  id?: string;
  ariaLabel?: string;
}) {
  const todos = pasos(opciones.max);
  const enLista = valor === 0 || todos.includes(valor);
  const [otro, setOtro] = useState(!enLista);
  const [textoOtro, setTextoOtro] = useState(!enLista ? String(valor).replace(".", ",") : "");
  const idOtro = useId();
  const etiqueta = (p: number) => (p === 0 ? opciones.etiquetaCero : pct(p));

  return (
    <div style={{ display: "flex", gap: 6 }}>
      <select
        id={id}
        aria-label={ariaLabel}
        value={otro ? "otro" : String(valor)}
        onChange={(e) => {
          if (e.target.value === "otro") { setOtro(true); setTextoOtro(""); return; }
          setOtro(false);
          onChange(Number(e.target.value));
        }}
        style={{
          flex: 1, minWidth: 0, height: 42, padding: "0 10px", borderRadius: 10, border: "1px solid #E2DCD2",
          fontSize: 14, backgroundColor: "#FFF", color: "var(--color-dark-brown)", cursor: "pointer",
        }}
      >
        <optgroup label="Más usados">
          {opciones.comunes.map((p) => <option key={`c${p}`} value={p}>{etiqueta(p)}</option>)}
        </optgroup>
        <optgroup label="Todos">
          {todos.filter((p) => !opciones.comunes.includes(p)).map((p) => <option key={p} value={p}>{pct(p)}</option>)}
        </optgroup>
        <option value="otro">Otro %…</option>
      </select>
      {otro && (
        <div style={{ position: "relative", width: 96, flexShrink: 0 }}>
          <input
            id={idOtro}
            aria-label="Porcentaje"
            autoFocus
            inputMode="decimal"
            value={textoOtro}
            placeholder="0"
            onChange={(e) => {
              const t = e.target.value.replace(/[^\d.,]/g, "").slice(0, 6);
              setTextoOtro(t);
              const n = Number(t.replace(",", "."));
              if (!Number.isNaN(n) && n >= 0 && n <= 100) onChange(Math.round(n * 100) / 100);
            }}
            style={{
              width: "100%", height: 42, padding: "0 26px 0 10px", borderRadius: 10, border: "1px solid #E2DCD2",
              fontSize: 14, color: "var(--color-dark-brown)", boxSizing: "border-box", outline: "none",
            }}
          />
          <span style={{ position: "absolute", right: 10, top: "50%", transform: "translateY(-50%)", fontSize: 14, color: "#7A6650" }}>%</span>
        </div>
      )}
    </div>
  );
}
