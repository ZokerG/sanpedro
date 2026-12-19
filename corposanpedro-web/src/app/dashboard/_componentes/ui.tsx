"use client";

import { confirmar } from "@/lib/operaciones";
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { AlertCircle, Eye, EyeOff, X } from "lucide-react";
import type { DiaSemana } from "@/lib/api";
import s from "./ui.module.css";

// ─── Utilidades ─────────────────────────────────────────────────────────────

export type Seccion = "resumen" | "trabajadores" | "turnos" | "encargadas" | "ubicacion";

export const cx = (...c: (string | false | null | undefined)[]) => c.filter(Boolean).join(" ");

export const mensaje = (e: unknown, porDefecto: string) => (e instanceof Error && e.message ? e.message : porDefecto);

export const hhmm = (t: string) => t.slice(0, 5);

/** "6:05 a. m." a partir de una fecha-hora ISO. */
export const hora = (iso: string | null) =>
  iso ? new Date(iso).toLocaleTimeString("es-CO", { hour: "numeric", minute: "2-digit" }) : "—";

export const DIAS: { value: DiaSemana; corto: string; largo: string }[] = [
  { value: "MONDAY", corto: "L", largo: "Lunes" },
  { value: "TUESDAY", corto: "M", largo: "Martes" },
  { value: "WEDNESDAY", corto: "X", largo: "Miércoles" },
  { value: "THURSDAY", corto: "J", largo: "Jueves" },
  { value: "FRIDAY", corto: "V", largo: "Viernes" },
  { value: "SATURDAY", corto: "S", largo: "Sábado" },
  { value: "SUNDAY", corto: "D", largo: "Domingo" },
];
export const LUN_A_SAB: DiaSemana[] = DIAS.slice(0, 6).map((d) => d.value);

/** "Lun – Sáb", "Todos los días" o la lista: "Lun, Mié, Vie". */
export function resumenDias(dias: DiaSemana[]): string {
  if (dias.length === 7) return "Todos los días";
  const idx = DIAS.map((d, i) => (dias.includes(d.value) ? i : -1)).filter((i) => i >= 0);
  const corto = (i: number) => DIAS[i].largo.slice(0, 3);
  const seguidos = idx.length > 2 && idx.every((v, i) => i === 0 || v === idx[i - 1] + 1);
  if (seguidos) return `${corto(idx[0])} – ${corto(idx[idx.length - 1])}`;
  return idx.map(corto).join(", ");
}

/** Iniciales para el avatar: "Ana María Pérez" → "AP". */
export function iniciales(nombre: string): string {
  const p = nombre.trim().split(/\s+/);
  return ((p[0]?.[0] ?? "") + (p.length > 1 ? p[p.length - 1][0] : "")).toUpperCase();
}

export function plural(n: number, uno: string, varios: string) {
  return `${n} ${n === 1 ? uno : varios}`;
}

// ─── Panel lateral (formularios) ────────────────────────────────────────────

export function Drawer({
  titulo, subtitulo, onClose, onSubmit, children, acciones, ancho, cabecera,
}: {
  titulo: string;
  subtitulo?: string;
  /** Ancho máximo en px (por defecto 480). */
  ancho?: number;
  /** Contenido extra bajo el título (insignias, etc.). */
  cabecera?: ReactNode;
  onClose: () => void;
  onSubmit?: (e: FormEvent) => void;
  children: ReactNode;
  acciones?: ReactNode;
}) {
  const ref = useRef<HTMLDivElement>(null);
  useEscape(onClose);
  useEffect(() => {
    // Lleva el foco al primer campo para poder escribir de inmediato.
    const primero = ref.current?.querySelector<HTMLElement>("input:not([type=hidden]), select, textarea");
    primero?.focus();
  }, []);

  const contenido = (
    <>
      <div className={s.drawerHeader}>
        <div>
          <h2 className={s.drawerTitle} id="drawer-titulo">{titulo}</h2>
          {subtitulo && <p className={s.drawerSubtitle}>{subtitulo}</p>}
          {cabecera}
        </div>
        <button type="button" className={s.iconBtn} onClick={onClose} aria-label="Cerrar">
          <X size={18} aria-hidden />
        </button>
      </div>
      <div className={s.drawerBody}>{children}</div>
      {acciones && <div className={s.drawerFooter}>{acciones}</div>}
    </>
  );

  return (
    <>
      <div className={s.backdrop} onClick={onClose} aria-hidden />
      <div ref={ref} className={s.drawer} style={ancho ? { width: `min(${ancho}px, 100vw)` } : undefined} role="dialog" aria-modal="true" aria-labelledby="drawer-titulo">
        {onSubmit ? (
          <form onSubmit={onSubmit} style={{ display: "contents" }} noValidate={false}>
            {contenido}
          </form>
        ) : contenido}
      </div>
    </>
  );
}

/** Pie estándar de un formulario en panel lateral. */
export function AccionesForm({ onCancel, guardando, etiqueta, deshabilitado }: {
  onCancel: () => void;
  guardando: boolean;
  etiqueta: string;
  deshabilitado?: boolean;
}) {
  return (
    <>
      <button type="button" className={s.btn} onClick={onCancel}>Cancelar</button>
      <button type="submit" className={cx(s.btn, s.btnPrimary)} disabled={guardando || deshabilitado} aria-busy={guardando}>
        {guardando ? "Guardando…" : etiqueta}
      </button>
    </>
  );
}

// ─── Confirmación ───────────────────────────────────────────────────────────

export function Confirmar({
  titulo, texto, etiqueta, peligro, onConfirmar, onCancelar,
}: {
  titulo: string;
  texto: string;
  etiqueta: string;
  peligro?: boolean;
  onConfirmar: () => Promise<void> | void;
  onCancelar: () => void;
}) {
  const [trabajando, setTrabajando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const boton = useRef<HTMLButtonElement>(null);
  useEscape(onCancelar);
  useEffect(() => boton.current?.focus(), []);

  async function confirmar() {
    setTrabajando(true);
    setError(null);
    try {
      await onConfirmar();
    } catch (e) {
      setError(mensaje(e, "No se pudo completar la acción."));
      setTrabajando(false);
    }
  }

  return (
    <>
      <div className={s.backdrop} onClick={onCancelar} aria-hidden />
      <div className={s.dialogWrap}>
        <div className={s.dialog} role="alertdialog" aria-modal="true" aria-labelledby="confirmar-titulo" aria-describedby="confirmar-texto">
          <h2 className={s.dialogTitle} id="confirmar-titulo">{titulo}</h2>
          <p className={s.dialogText} id="confirmar-texto">{texto}</p>
          {error && <div className={cx(s.alert, s.alertError)} style={{ marginTop: 12 }} role="alert">{error}</div>}
          <div className={s.dialogActions}>
            <button type="button" className={s.btn} onClick={onCancelar}>Cancelar</button>
            <button
              ref={boton}
              type="button"
              className={cx(s.btn, peligro ? s.btnDanger : s.btnPrimary)}
              onClick={confirmar}
              disabled={trabajando}
            >
              {trabajando ? "Un momento…" : etiqueta}
            </button>
          </div>
        </div>
      </div>
    </>
  );
}

// ─── Aviso breve ────────────────────────────────────────────────────────────

/**
 * Confirmación breve: reemplaza el aviso animado de la última operación por este texto (`mostrar("Planta creada")`).
 * `nodo` se mantiene por compatibilidad; los avisos los pinta el <Toaster> del panel.
 */
export function useToast() {
  return { mostrar: (texto: string | null) => { if (texto) confirmar(texto); }, nodo: null as ReactNode };
}

// ─── Piezas pequeñas ────────────────────────────────────────────────────────

export function ErrorBox({ children }: { children: ReactNode }) {
  return (
    <div className={cx(s.alert, s.alertError)} role="alert">
      <AlertCircle size={16} aria-hidden style={{ flexShrink: 0, marginTop: 1 }} />
      <span>{children}</span>
    </div>
  );
}

export function Vacio({ icono, titulo, texto, accion }: { icono: ReactNode; titulo: string; texto?: string; accion?: ReactNode }) {
  return (
    <div className={s.empty}>
      <div className={s.emptyIcon} aria-hidden>{icono}</div>
      <div className={s.emptyTitle}>{titulo}</div>
      {texto && <p style={{ maxWidth: 380, lineHeight: 1.5 }}>{texto}</p>}
      {accion && <div style={{ marginTop: 6 }}>{accion}</div>}
    </div>
  );
}

export function Esqueleto({ filas = 3, alto = 44 }: { filas?: number; alto?: number }) {
  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 10 }} aria-busy="true" aria-label="Cargando">
      {Array.from({ length: filas }).map((_, i) => (
        <div key={i} className={s.skeleton} style={{ height: alto }} />
      ))}
    </div>
  );
}

export function Campo({ label, requerido, ayuda, children, htmlFor }: {
  label: string;
  requerido?: boolean;
  ayuda?: ReactNode;
  children: ReactNode;
  htmlFor?: string;
}) {
  return (
    <div>
      <label className={s.label} htmlFor={htmlFor}>
        {label}
        {requerido && <span className={s.req} aria-hidden>*</span>}
      </label>
      {children}
      {ayuda && <p className={s.help}>{ayuda}</p>}
    </div>
  );
}

function useEscape(fn: () => void) {
  const ref = useRef(fn);
  ref.current = fn;
  useEffect(() => {
    const h = (e: KeyboardEvent) => { if (e.key === "Escape") ref.current(); };
    window.addEventListener("keydown", h);
    return () => window.removeEventListener("keydown", h);
  }, []);
}

/** Contraseña con botón para mostrarla u ocultarla. */
export function CampoClave({ id, label, valor, onChange, ayuda, requerido = true }: {
  id: string;
  label: string;
  valor: string;
  onChange: (v: string) => void;
  ayuda?: string;
  requerido?: boolean;
}) {
  const [ver, setVer] = useState(false);
  return (
    <Campo label={label} requerido={requerido} htmlFor={id} ayuda={ayuda}>
      <div style={{ position: "relative" }}>
        <input
          id={id}
          className={s.input}
          type={ver ? "text" : "password"}
          value={valor}
          onChange={(e) => onChange(e.target.value)}
          required={requerido}
          minLength={8}
          autoComplete="new-password"
          style={{ paddingRight: 44 }}
        />
        <button
          type="button"
          className={s.iconBtn}
          style={{ position: "absolute", right: 3, top: 3 }}
          onClick={() => setVer((v) => !v)}
          aria-label={ver ? "Ocultar contraseña" : "Mostrar contraseña"}
          aria-pressed={ver}
        >
          {ver ? <EyeOff size={16} aria-hidden /> : <Eye size={16} aria-hidden />}
        </button>
      </div>
    </Campo>
  );
}
