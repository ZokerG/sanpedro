"use client";

import { useId, useRef, useState } from "react";
import { leerDocumentoContrato, type LecturaDocumento } from "@/lib/api";
import { EtiquetaIA } from "./NuevaSolicitud";

/** 1190000 → "$ 1.190.000" */
export function pesos(v: number | null | undefined) {
  if (v == null) return "—";
  return "$ " + Math.round(v).toLocaleString("es-CO", { maximumFractionDigits: 0 });
}

export type ValorCotizacionForm = { subtotal: string; iva: string };
export const VALOR_VACIO: ValorCotizacionForm = { subtotal: "", iva: "19" };

/** "1.250.000" → 1250000 (solo dígitos; el valor se maneja en pesos enteros). */
export function subtotalNumero(v: ValorCotizacionForm) {
  const n = Number(v.subtotal.replace(/\D/g, ""));
  return Number.isFinite(n) ? n : 0;
}

export function calcular(v: ValorCotizacionForm) {
  const subtotal = subtotalNumero(v);
  const pct = Number(v.iva) || 0;
  const iva = Math.round((subtotal * pct) / 100);
  return { subtotal, pct, iva, total: subtotal + iva };
}

export function errorValor(v: ValorCotizacionForm) {
  return subtotalNumero(v) > 0 ? null : "Indica el valor de la cotización antes de IVA.";
}

const IVAS = [
  { valor: "19", texto: "IVA 19 %" },
  { valor: "5", texto: "IVA 5 %" },
  { valor: "0", texto: "Exento / sin IVA" },
];

/** Precio de la cotización: subtotal (antes de IVA) + % de IVA, con el IVA y el total calculados en vivo. */
export function CamposValorCotizacion({
  valor, onChange, anterior, labelStyle, inputStyle, titulo = "Valor de la cotización", ia = false, totalDocumento,
}: {
  valor: ValorCotizacionForm;
  onChange: (v: ValorCotizacionForm) => void;
  /** Último valor registrado, para mostrar el cambio al subir una nueva versión. */
  anterior?: number | null;
  titulo?: string;
  /** El valor se leyó del PDF. */
  ia?: boolean;
  /** Total con IVA que trae el PDF, para avisar si no cuadra con el calculado (p. ej. ítems con IVA distinto). */
  totalDocumento?: number | null;
  labelStyle: React.CSSProperties;
  inputStyle: React.CSSProperties;
}) {
  const id = useId();
  const { iva, total, subtotal } = calcular(valor);

  return (
    <fieldset style={{ border: "1px solid var(--color-beige)", borderRadius: 14, padding: 14, margin: 0, display: "flex", flexDirection: "column", gap: 12 }}>
      <legend style={{ fontSize: 12, fontWeight: 700, color: "var(--color-dark-brown)", textTransform: "uppercase", letterSpacing: 0.5, padding: "0 4px" }}>
        {titulo} {ia && <EtiquetaIA titulo="Leído del PDF; revísalo" />}
      </legend>
      <div style={{ display: "grid", gridTemplateColumns: "minmax(0, 3fr) minmax(0, 2fr)", gap: 12 }}>
        <div>
          <label htmlFor={`${id}-sub`} style={labelStyle}>Valor antes de IVA *</label>
          <div style={{ position: "relative" }}>
            <span aria-hidden style={{ position: "absolute", left: 14, top: "50%", transform: "translateY(-50%)", color: "var(--color-gray)", fontSize: 14 }}>$</span>
            <input
              id={`${id}-sub`}
              inputMode="numeric"
              autoComplete="off"
              required
              value={valor.subtotal}
              onChange={(e) => {
                const digitos = e.target.value.replace(/\D/g, "").slice(0, 13);
                onChange({ ...valor, subtotal: digitos ? Number(digitos).toLocaleString("es-CO") : "" });
              }}
              placeholder="0"
              style={{ ...inputStyle, paddingLeft: 28, fontVariantNumeric: "tabular-nums" }}
            />
          </div>
        </div>
        <div>
          <label htmlFor={`${id}-iva`} style={labelStyle}>IVA</label>
          <select id={`${id}-iva`} value={valor.iva} onChange={(e) => onChange({ ...valor, iva: e.target.value })} style={inputStyle}>
            {IVAS.map((o) => <option key={o.valor} value={o.valor}>{o.texto}</option>)}
            {!IVAS.some((o) => o.valor === valor.iva) && <option value={valor.iva}>IVA {valor.iva.replace(".", ",")} %</option>}
          </select>
        </div>
      </div>

      <div aria-live="polite" style={{ display: "flex", flexWrap: "wrap", gap: "4px 18px", alignItems: "baseline", fontSize: 13, color: "var(--color-gray)", fontVariantNumeric: "tabular-nums" }}>
        <span>IVA: <strong style={{ color: "var(--color-dark-brown)" }}>{pesos(iva)}</strong></span>
        <span>Total: <strong style={{ color: "var(--color-dark-brown)", fontSize: 15 }}>{pesos(total)}</strong></span>
        {anterior != null && subtotal > 0 && total !== anterior && (
          <span>Antes: {pesos(anterior)}</span>
        )}
      </div>
      {totalDocumento != null && subtotal > 0 && Math.abs(totalDocumento - total) > 1 && (
        <p role="status" style={{ margin: 0, fontSize: 12, color: "#B7791F" }}>
          El documento dice {pesos(totalDocumento)} en total; revisa el subtotal y el IVA.
        </p>
      )}
    </fieldset>
  );
}

/** Valor del formulario a partir de lo leído del PDF (null si no trae subtotal). */
export function valorDesdeLectura(l: LecturaDocumento): ValorCotizacionForm | null {
  if (l.subtotal == null) return null;
  return { subtotal: Math.round(l.subtotal).toLocaleString("es-CO"), iva: String(l.ivaPorcentaje ?? 0) };
}

/**
 * Lee la cotización u orden de compra al anexarla. Solo PDF; si el usuario cambia de archivo mientras se lee,
 * la lectura anterior se descarta.
 */
export function useLecturaDocumento() {
  const [leyendo, setLeyendo] = useState(false);
  const [aviso, setAviso] = useState<string | null>(null);
  const turno = useRef(0);

  async function leer(tipo: "COTIZACION" | "ORDEN_COMPRA", archivo: File | null): Promise<LecturaDocumento | null> {
    const mio = ++turno.current;
    setAviso(null);
    if (!archivo || !archivo.name.toLowerCase().endsWith(".pdf")) {
      setLeyendo(false);
      return null;
    }
    setLeyendo(true);
    try {
      const l = await leerDocumentoContrato(tipo, archivo);
      if (mio !== turno.current) return null;
      setAviso(l.leido ? "Datos leídos del PDF. Revísalos antes de guardar." : "No se pudieron leer los datos del PDF; llénalos a mano.");
      return l.leido ? l : null;
    } catch {
      if (mio === turno.current) setAviso("No se pudieron leer los datos del PDF; llénalos a mano.");
      return null;
    } finally {
      if (mio === turno.current) setLeyendo(false);
    }
  }

  return { leyendo, aviso, leer };
}

/** Franja de estado de la lectura, bajo el selector de archivo. */
export function EstadoLectura({ leyendo, aviso }: { leyendo: boolean; aviso: string | null }) {
  if (!leyendo && !aviso) return null;
  const ok = aviso?.startsWith("Datos leídos");
  return (
    <p role="status" aria-live="polite" style={{
      margin: "6px 0 0", fontSize: 12, padding: "6px 10px", borderRadius: 8,
      backgroundColor: leyendo ? "rgba(124,58,237,0.08)" : ok ? "rgba(124,58,237,0.08)" : "rgba(183,121,31,0.1)",
      color: leyendo || ok ? "#6D28D9" : "#8A5A12",
    }}>
      {leyendo ? "Leyendo el documento…" : aviso}
    </p>
  );
}
