"use client";

import { ChevronLeft, ChevronRight, Loader2 } from "lucide-react";

/** Fecha local en formato ISO (YYYY-MM-DD), sin pasar por UTC. */
export function isoLocal(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

export function deIso(iso: string): Date {
  const [y, m, d] = iso.split("-").map(Number);
  return new Date(y, m - 1, d);
}

export function sumarDias(iso: string, n: number): string {
  const d = deIso(iso);
  d.setDate(d.getDate() + n);
  return isoLocal(d);
}

/** Lunes de la semana de una fecha. */
export function lunesDe(d: Date = new Date()): string {
  const x = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  x.setDate(x.getDate() - ((x.getDay() + 6) % 7));
  return isoLocal(x);
}

const DIAS = ["Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"];
const DIAS_LARGOS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];

export function diaCorto(iso: string): string {
  const d = deIso(iso);
  return `${DIAS[d.getDay()]} ${d.getDate()}`;
}

export function diaLargo(iso: string): string {
  const d = deIso(iso);
  return `${DIAS_LARGOS[d.getDay()]} ${d.getDate()}`;
}

export function rangoSemana(lunes: string): string {
  const f = (iso: string) => deIso(iso).toLocaleDateString("es-CO", { day: "numeric", month: "short" });
  return `${f(lunes)} – ${f(sumarDias(lunes, 6))}`;
}

export function err(e: unknown, defecto: string): string {
  return e instanceof Error && e.message ? e.message : defecto;
}

export function SelectorSemana({ lunes, onCambiar }: { lunes: string; onCambiar: (l: string) => void }) {
  const actual = lunesDe();
  return (
    <div style={{ display: "flex", alignItems: "center", gap: 6 }} role="group" aria-label="Semana">
      <button type="button" onClick={() => onCambiar(sumarDias(lunes, -7))} style={{ ...boton, padding: 8 }} aria-label="Semana anterior">
        <ChevronLeft size={16} aria-hidden />
      </button>
      <span style={{ minWidth: 150, textAlign: "center", fontWeight: 700, fontSize: 14, color: "var(--color-dark-brown)" }} aria-live="polite">
        {rangoSemana(lunes)}
      </span>
      <button type="button" onClick={() => onCambiar(sumarDias(lunes, 7))} style={{ ...boton, padding: 8 }} aria-label="Semana siguiente">
        <ChevronRight size={16} aria-hidden />
      </button>
      {lunes !== actual && <button type="button" onClick={() => onCambiar(actual)} style={boton}>Esta semana</button>}
    </div>
  );
}

export const card: React.CSSProperties = { background: "white", borderWidth: 1, borderStyle: "solid", borderColor: "var(--color-beige)", borderRadius: 16, padding: 16 };
export const aviso: React.CSSProperties = {
  display: "flex", gap: 10, alignItems: "flex-start", padding: "12px 14px", borderRadius: 12,
  borderWidth: 1, borderStyle: "solid", borderColor: "currentColor", fontSize: 13, lineHeight: 1.5, marginBottom: 16,
};
export const avisoError: React.CSSProperties = { ...aviso, borderColor: "#FCA5A5", background: "#FEF2F2", color: "#991B1B" };
export const avisoOk: React.CSSProperties = { ...aviso, borderColor: "#86EFAC", background: "#F0FDF4", color: "#166534" };
export const etiqueta: React.CSSProperties = { display: "block", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, marginBottom: 6 };
export const subTexto: React.CSSProperties = { fontSize: 13, color: "var(--color-gray)", marginTop: 2 };
export const control: React.CSSProperties = { padding: "8px 10px", borderRadius: 10, borderWidth: 1, borderStyle: "solid", borderColor: "var(--color-beige)", fontSize: 14, background: "white", color: "var(--color-dark-brown)" };
export const boton: React.CSSProperties = {
  display: "inline-flex", alignItems: "center", gap: 6, padding: "8px 12px", borderRadius: 10, fontSize: 13, fontWeight: 600,
  borderWidth: 1, borderStyle: "solid", borderColor: "var(--color-beige)", background: "white", color: "var(--color-dark-brown)", cursor: "pointer",
};
export const botonPrimario: React.CSSProperties = { ...boton, background: "var(--color-primary)", borderColor: "var(--color-primary)", color: "white" };
export const chip: React.CSSProperties = { display: "inline-block", padding: "2px 8px", borderRadius: 999, fontSize: 11, fontWeight: 700 };
export const th: React.CSSProperties = { padding: "10px 12px", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, textAlign: "left", whiteSpace: "nowrap" };
export const td: React.CSSProperties = { padding: "8px 12px", verticalAlign: "top", borderTop: "1px solid var(--color-beige)" };

/** Icono de carga para botones mientras corre una operación. */
export function Girando({ size = 14 }: { size?: number }) {
  return <Loader2 size={size} aria-hidden className="animate-spin" />;
}
