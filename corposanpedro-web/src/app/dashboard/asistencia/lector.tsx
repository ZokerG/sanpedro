"use client";

import { useState, useEffect, useCallback, useMemo } from "react";
import Link from "next/link";
import { Fingerprint, RefreshCw, Wifi, WifiOff, AlertTriangle, Settings } from "lucide-react";
import {
  fetchLectores,
  fetchMarcacionesLector,
  type LectoresDTO,
  type MarcacionLectorDTO,
  type ResultadoMarcacionLector,
  type EstadoEscuchaLector,
} from "@/lib/api";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";

const RESULTADOS: Record<ResultadoMarcacionLector, { label: string; color: string; descripcion: string }> = {
  ENTRADA: { label: "Entrada", color: "#1A6B3C", descripcion: "Abrió la asistencia del día" },
  SALIDA: { label: "Salida", color: "#2563EB", descripcion: "Cerró la asistencia abierta" },
  REPETIDA: { label: "Repetida", color: "#64748B", descripcion: "Otra huella muy seguida de la anterior: no cambia nada" },
  FUERA_DE_ORDEN: { label: "Fuera de orden", color: "#B45309", descripcion: "Hora anterior a su última marcación: revisar" },
  NO_RECONOCIDA: { label: "No reconocida", color: "#C0392B", descripcion: "La cédula no corresponde a ningún trabajador" },
  LECTOR_NO_REGISTRADO: { label: "Lector no registrado", color: "#7F1D1D", descripcion: "Llegó de un lector sin registrar o inactivo" },
};

export const ESCUCHA: Record<EstadoEscuchaLector, { label: string; color: string; ayuda: string }> = {
  CONECTADO: { label: "Conectado", color: "#1A6B3C", ayuda: "Recibiendo huellas en vivo." },
  CONECTANDO: { label: "Conectando", color: "#B7791F", ayuda: "Intentando conectar con el lector." },
  RECONECTANDO: { label: "Reconectando", color: "#B7791F", ayuda: "Se cortó la conexión anterior y se está conectando de nuevo." },
  DESCONECTADO: { label: "Desconectado", color: "#C0392B", ayuda: "Se perdió la conexión; el servidor reintenta solo (cada vez más espaciado, hasta cada 30 s). Revisa que el lector esté encendido y en la red, o usa Reconectar en Configuración." },
  CLAVE_RECHAZADA: { label: "Clave rechazada", color: "#C0392B", ayuda: "El lector rechazó usuario o clave. Revisa HIK_USER y HIK_PASS en el servidor." },
  SIN_CONFIGURAR: { label: "Sin configurar", color: "#64748B", ayuda: "Faltan HIK_HOST o HIK_PASS en el servidor." },
  DESACTIVADA: { label: "Desactivada", color: "#64748B", ayuda: "La escucha está apagada (HIK_HABILITADO=false en el servidor)." },
};

function fechaLocal(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

function fechaHora(iso: string | null): string {
  if (!iso) return "—";
  return new Date(iso).toLocaleString("es-CO", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
}

function err(e: unknown, defecto: string) {
  return e instanceof Error && e.message ? e.message : defecto;
}

export function LectorHuella() {
  const [info, setInfo] = useState<LectoresDTO | null>(null);
  const [desde, setDesde] = useState(fechaLocal());
  const [hasta, setHasta] = useState(fechaLocal());
  const [filtro, setFiltro] = useState<ResultadoMarcacionLector | "TODOS">("TODOS");
  const [buscar, setBuscar] = useState("");
  const [marcaciones, setMarcaciones] = useState<MarcacionLectorDTO[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [cargando, setCargando] = useState(false);

  const cargar = useCallback(async () => {
    setCargando(true);
    try {
      const [l, m] = await Promise.all([fetchLectores(), fetchMarcacionesLector(desde, hasta)]);
      setInfo(l);
      setMarcaciones(m);
      setError(null);
    } catch (e) {
      setError(err(e, "No se pudo cargar la información del lector"));
    } finally {
      setCargando(false);
    }
  }, [desde, hasta]);

  useEffect(() => { cargar(); }, [cargar]);
  // Huellas en vivo: refresca cada 30 s mientras la pestaña está abierta
  useEffect(() => {
    const t = setInterval(cargar, 30_000);
    return () => clearInterval(t);
  }, [cargar]);

  const conteo = useMemo(() => {
    const c: Partial<Record<ResultadoMarcacionLector, number>> = {};
    marcaciones.forEach((m) => { c[m.resultado] = (c[m.resultado] ?? 0) + 1; });
    return c;
  }, [marcaciones]);

  const filtradas = useMemo(() => {
    const q = buscar.trim().toLowerCase();
    return marcaciones.filter((m) => (filtro === "TODOS" || m.resultado === filtro)
      && (!q || m.cedula.includes(q) || (m.trabajador ?? "").toLowerCase().includes(q)));
  }, [marcaciones, filtro, buscar]);
  const p = usePaginacion(filtradas, [filtro, buscar, desde, hasta]);

  const escucha = info?.escucha;
  const estado = escucha ? ESCUCHA[escucha.estado] : null;

  return (
    <div>
      {error && <div style={{ ...aviso, borderColor: "#FCA5A5", background: "#FEF2F2", color: "#991B1B" }}><AlertTriangle size={16} />{error}</div>}

      <div style={{ ...card, display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap", padding: "12px 16px", marginBottom: 16 }}>
        {estado && escucha ? (
          <>
            <span style={{ display: "inline-flex", alignItems: "center", gap: 6, fontWeight: 700, color: estado.color }}>
              {escucha.estado === "CONECTADO" ? <Wifi size={16} aria-hidden /> : <WifiOff size={16} aria-hidden />} {estado.label}
            </span>
            <span style={{ ...subTexto, marginTop: 0, flex: "1 1 240px" }}>
              {info && info.lectores.length > 0
                ? info.lectores.filter((l) => l.activo).map((l) => `${l.nombre} (${l.plantaNombre})`).join(" · ") || "Ningún lector activo"
                : "No hay lector registrado: sus huellas quedan como “Lector no registrado”."}
              {escucha.estado !== "CONECTADO" ? ` ${estado.ayuda}` : ""}
            </span>
            <Link href="/dashboard/configuracion?tab=lector" style={{ ...boton, textDecoration: "none" }}><Settings size={14} aria-hidden /> Configurar lector</Link>
          </>
        ) : <span style={subTexto}>Cargando…</span>}
      </div>

      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 12 }}>
        <div><label style={etiqueta} htmlFor="lector-desde">Desde</label><input id="lector-desde" type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={control} /></div>
        <div><label style={etiqueta} htmlFor="lector-hasta">Hasta</label><input id="lector-hasta" type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} style={control} /></div>
        <input placeholder="Buscar trabajador o cédula" aria-label="Buscar trabajador o cédula" value={buscar} onChange={(e) => setBuscar(e.target.value)} style={{ ...control, minWidth: 220 }} />
        <button onClick={cargar} disabled={cargando} style={boton}><RefreshCw size={14} aria-hidden /> {cargando ? "Actualizando…" : "Actualizar"}</button>
      </div>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 12 }}>
        {(["TODOS", ...Object.keys(RESULTADOS)] as (ResultadoMarcacionLector | "TODOS")[]).map((k) => {
          const activo = filtro === k;
          const color = k === "TODOS" ? "var(--color-dark-brown)" : RESULTADOS[k].color;
          const n = k === "TODOS" ? marcaciones.length : conteo[k] ?? 0;
          return (
            <button key={k} onClick={() => setFiltro(k)} aria-pressed={activo} title={k === "TODOS" ? undefined : RESULTADOS[k].descripcion}
              style={{ ...boton, borderColor: activo ? color : "var(--color-beige)", color: activo ? color : "var(--color-gray)", fontWeight: activo ? 700 : 600 }}>
              {k === "TODOS" ? "Todas" : RESULTADOS[k].label} ({n})
            </button>
          );
        })}
      </div>

      <div style={{ ...card, padding: 0, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 13 }}>
          <thead>
            <tr style={{ background: "#FAF7F2", textAlign: "left" }}>
              {["Hora", "Trabajador", "Cédula", "Lector", "Resultado", "Nota"].map((h) => <th key={h} style={th}>{h}</th>)}
            </tr>
          </thead>
          <tbody>
            {p.visibles.map((m) => {
              const r = RESULTADOS[m.resultado];
              return (
                <tr key={m.id} style={{ borderTop: "1px solid var(--color-beige)" }}>
                  <td style={td}>{fechaHora(m.fechaHora)}</td>
                  <td style={{ ...td, fontWeight: 600, color: "var(--color-dark-brown)" }}>{m.trabajador ?? <span style={{ color: "var(--color-gray)" }}>Sin trabajador</span>}</td>
                  <td style={td}>{m.cedula}</td>
                  <td style={td}>{m.lector}</td>
                  <td style={td}><span style={{ ...chip, background: `${r.color}18`, color: r.color }} title={r.descripcion}>{r.label}</span></td>
                  <td style={{ ...td, color: "var(--color-gray)" }}>{m.nota ?? "—"}</td>
                </tr>
              );
            })}
            {filtradas.length === 0 && (
              <tr><td colSpan={6} style={{ ...td, textAlign: "center", color: "var(--color-gray)", padding: 28 }}>
                <Fingerprint size={22} aria-hidden style={{ display: "block", margin: "0 auto 6px" }} />
                No hay huellas en este rango{filtro !== "TODOS" ? " con ese resultado" : ""}.
              </td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={p} etiqueta="huellas" estilo={{ padding: "10px 14px" }} />
      </div>
      <p style={{ ...subTexto, marginTop: 10 }}>
        Las huellas que crean entradas y salidas aparecen también en “Asistencia del día” y cuentan para la nómina.
        La primera huella abre la asistencia y la siguiente, con {info?.minutosEntreMarcaciones ?? 5} minutos o más de diferencia, la cierra.
        Las huellas más seguidas quedan como “Repetida” y no cambian nada.
      </p>

    </div>
  );
}

const card: React.CSSProperties = { background: "white", border: "1px solid var(--color-beige)", borderRadius: 16, padding: 16 };
const aviso: React.CSSProperties = {
  display: "flex", gap: 10, alignItems: "flex-start", padding: "12px 14px", borderRadius: 12,
  border: "1px solid", fontSize: 13, lineHeight: 1.5, marginBottom: 16,
};
const etiqueta: React.CSSProperties = { display: "block", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, marginBottom: 6 };
const subTexto: React.CSSProperties = { fontSize: 13, color: "var(--color-gray)", marginTop: 2 };
const control: React.CSSProperties = { padding: "8px 10px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 14, background: "white", color: "var(--color-dark-brown)" };
const boton: React.CSSProperties = {
  display: "inline-flex", alignItems: "center", gap: 6, padding: "8px 12px", borderRadius: 10, fontSize: 13, fontWeight: 600,
  border: "1px solid var(--color-beige)", background: "white", color: "var(--color-dark-brown)", cursor: "pointer",
};
const chip: React.CSSProperties = { display: "inline-block", padding: "2px 8px", borderRadius: 999, fontSize: 12, fontWeight: 700, marginLeft: 6 };
const th: React.CSSProperties = { padding: "10px 14px", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4 };
const td: React.CSSProperties = { padding: "10px 14px", verticalAlign: "top" };
