"use client";

import type { EstadoNomina, FormaPagoNomina, MinutosNomina } from "@/lib/api";

// ─── Estilos (mismo lenguaje visual que Finanzas) ───────────────────────────

export const card: React.CSSProperties = { backgroundColor: "#FFF", borderRadius: 16, border: "1px solid var(--color-beige)" };
export const control: React.CSSProperties = { padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)", outline: "none" };
export const etiqueta: React.CSSProperties = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-dark-brown)", marginBottom: 5 };
export const th: React.CSSProperties = { padding: "11px 14px", textAlign: "left", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, whiteSpace: "nowrap" };
export const thDer: React.CSSProperties = { ...th, textAlign: "right" };
export const td: React.CSSProperties = { padding: "11px 14px", fontSize: 13, color: "var(--color-dark-brown)", verticalAlign: "top" };
export const tdNum: React.CSSProperties = { ...td, textAlign: "right", fontVariantNumeric: "tabular-nums", whiteSpace: "nowrap" };
export const sub: React.CSSProperties = { fontSize: 11, color: "var(--color-gray)" };
export const btnPrimario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 16px", borderRadius: 10, border: "none", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF" };
export const btnSecundario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 14px", borderRadius: 10, border: "1px solid var(--color-beige)", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)" };
export const btnPeligro: React.CSSProperties = { ...btnSecundario, color: "var(--color-primary)", borderColor: "rgba(192,57,43,0.35)" };
export const cajaError: React.CSSProperties = { padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13, marginBottom: 12 };
export const cajaAviso: React.CSSProperties = { padding: 12, borderRadius: 10, backgroundColor: "rgba(217,119,6,0.08)", color: "#92400E", fontSize: 13, marginBottom: 12 };
export const filaBorde: React.CSSProperties = { borderBottom: "1px solid rgba(240,237,232,0.7)" };

export const ESTADO_NOMINA: Record<EstadoNomina, { label: string; color: string }> = {
  BORRADOR: { label: "Borrador", color: "#6B7280" },
  APROBADA: { label: "Aprobada", color: "#B7791F" },
  PAGADA: { label: "Pagada", color: "#1A6B3C" },
};

export const FORMA_CORTA: Record<FormaPagoNomina, string> = { SALARIO: "Salario", DIA: "Por día", HORA: "Por hora" };

export function Badge({ color, children }: { color: string; children: React.ReactNode }) {
  return <span style={{ display: "inline-block", padding: "2px 9px", borderRadius: 20, fontSize: 11, fontWeight: 600, backgroundColor: `${color}18`, color, whiteSpace: "nowrap" }}>{children}</span>;
}

// ─── Utilidades ─────────────────────────────────────────────────────────────

export function fechaLocal(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
export const fechaCorta = (iso: string | null) =>
  iso ? new Date(iso.length === 10 ? iso + "T00:00:00" : iso).toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" }) : "—";
export const fechaHora = (iso: string | null) => iso ? new Date(iso).toLocaleString("es-CO", { dateStyle: "medium", timeStyle: "short" }) : "—";
export const diaSemana = (iso: string) => {
  const t = new Date(iso + "T00:00:00").toLocaleDateString("es-CO", { weekday: "short", day: "numeric", month: "short" }).replace(/\./g, "");
  return t.charAt(0).toUpperCase() + t.slice(1);
};
export const horaCorta = (iso: string) => iso.slice(11, 16);
export const err = (e: unknown, def: string) => (e instanceof Error && e.message ? e.message : def);

/** "1 – 15 dic 2026". */
export function periodo(desde: string, hasta: string): string {
  const a = new Date(desde + "T00:00:00"), b = new Date(hasta + "T00:00:00");
  const mes = (d: Date) => d.toLocaleDateString("es-CO", { month: "short" }).replace(".", "");
  if (a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth()) return `${a.getDate()} – ${b.getDate()} ${mes(b)} ${b.getFullYear()}`;
  return `${a.getDate()} ${mes(a)} – ${b.getDate()} ${mes(b)} ${b.getFullYear()}`;
}

/** Minutos a horas con una cifra decimal: "7,5". */
export const horas = (min: number) => {
  const h = Math.round((min / 60) * 10) / 10;
  return h.toLocaleString("es-CO", { maximumFractionDigits: 1 });
};

export const ordinarios = (m: MinutosNomina) => m.ordDiu + m.ordNoc + m.ordDomDiu + m.ordDomNoc;
export const extra = (m: MinutosNomina) => m.extDiu + m.extNoc + m.extDomDiu + m.extDomNoc;
export const nocturnos = (m: MinutosNomina) => m.ordNoc + m.ordDomNoc + m.extNoc + m.extDomNoc;
export const dominicales = (m: MinutosNomina) => m.ordDomDiu + m.ordDomNoc + m.extDomDiu + m.extDomNoc;
