"use client";

import { useState, useEffect, useCallback, FormEvent } from "react";
import { Plus, Pencil, X, Wifi, WifiOff, AlertTriangle, RefreshCw, PlugZap, Loader2 } from "lucide-react";
import { fetchLectoresConfig, guardarLector, reconectarLector, fetchPlantas, type LectoresDTO, type LectorDTO, type PlantaDTO } from "@/lib/api";
import { ESCUCHA } from "../asistencia/lector";
import { operacion } from "@/lib/operaciones";

function fechaHora(iso: string | null): string {
  if (!iso) return "—";
  return new Date(iso).toLocaleString("es-CO", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
}

function err(e: unknown, defecto: string) {
  return e instanceof Error && e.message ? e.message : defecto;
}

/** Lector de huella: a qué IP escucha el servidor, en qué sede queda y si está conectado. */
export function Lectores({ editable }: { editable: boolean }) {
  const [info, setInfo] = useState<LectoresDTO | null>(null);
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [editando, setEditando] = useState<LectorDTO | "nuevo" | null>(null);

  const cargar = useCallback(() => {
    fetchLectoresConfig().then((x) => { setInfo(x); setError(null); }).catch((e) => setError(err(e, "No se pudo cargar el lector")));
  }, []);
  useEffect(() => { cargar(); fetchPlantas(true).then(setPlantas).catch(() => setPlantas([])); }, [cargar]);

  const [reconectando, setReconectando] = useState(false);

  async function reconectar() {
    setReconectando(true);
    try {
      const e = await operacion(() => reconectarLector(), { cargando: "Reconectando con el lector…", exito: "Reconexión iniciada" });
      setInfo((x) => (x ? { ...x, escucha: e } : x));
      // El estado cambia en segundos: se consulta de nuevo hasta ver el resultado
      for (const ms of [1500, 3500, 7000]) setTimeout(cargar, ms);
    } catch { /* el aviso ya mostró el error */ } finally {
      setTimeout(() => setReconectando(false), 1500);
    }
  }

  const escucha = info?.escucha;
  const estado = escucha ? ESCUCHA[escucha.estado] : null;

  return (
    <div style={{ maxWidth: 760 }}>
      {error && <div style={{ ...aviso, borderColor: "#FCA5A5", background: "#FEF2F2", color: "#991B1B" }}><AlertTriangle size={16} aria-hidden />{error}</div>}

      <div style={{ ...card, marginBottom: 14 }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
          <div style={etiqueta}>Conexión en vivo</div>
          <div style={{ display: "flex", gap: 8 }}>
            {editable && escucha?.habilitada && (
              <button onClick={reconectar} disabled={reconectando} aria-busy={reconectando} style={boton}
                title="Corta la conexión con el lector y vuelve a conectar (útil tras un corte de energía o de red)">
                {reconectando ? <Loader2 size={14} aria-hidden className="animate-spin" /> : <PlugZap size={14} aria-hidden />} Reconectar
              </button>
            )}
            <button onClick={cargar} style={boton}><RefreshCw size={14} aria-hidden /> Actualizar</button>
          </div>
        </div>
        {estado && escucha ? (
          <>
            <div style={{ display: "flex", alignItems: "center", gap: 8, fontSize: 16, fontWeight: 700, color: estado.color }}>
              {escucha.estado === "CONECTADO" ? <Wifi size={18} aria-hidden /> : <WifiOff size={18} aria-hidden />} {estado.label}
            </div>
            <div style={subTexto}>{estado.ayuda}</div>
            <div style={subTexto}>{escucha.host ? `El servidor escucha el lector en ${escucha.host}` : "Sin IP configurada en el servidor"}{escucha.desde ? ` · desde ${fechaHora(escucha.desde)}` : ""}</div>
            <div style={subTexto}>Huellas con menos de {info?.minutosEntreMarcaciones} minutos de diferencia se toman como repetidas.</div>
            <div style={subTexto}>Si el lector se apaga o pierde la red, el servidor lo detecta en alrededor de un minuto y se reconecta solo cuando vuelve.</div>
          </>
        ) : <div style={subTexto}>Cargando…</div>}
      </div>

      <div style={card}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 8 }}>
          <div style={etiqueta}>Lectores registrados</div>
          {editable && <button onClick={() => setEditando("nuevo")} style={boton}><Plus size={14} aria-hidden /> Registrar</button>}
        </div>
        {info && info.lectores.length === 0 && (
          <div style={subTexto}>
            No hay lectores registrados. Registra el de {escucha?.host ?? "la oficina"} con su sede: mientras tanto sus huellas quedan como “Lector no registrado” y no se pueden registrar huellas desde la ficha.
          </div>
        )}
        {info?.lectores.map((l) => (
          <div key={l.id} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 10, padding: "10px 0", borderTop: "1px solid var(--color-beige)" }}>
            <div>
              <div style={{ fontWeight: 700, color: "var(--color-dark-brown)" }}>
                {l.nombre} {!l.activo && <span style={{ ...chip, background: "#F1F5F9", color: "#64748B" }}>Inactivo</span>}
                {escucha?.host && l.host !== escucha.host && <span style={{ ...chip, background: "#FFFBEB", color: "#92400E" }}>No es la IP del servidor</span>}
              </div>
              <div style={subTexto}>{l.host} · {l.plantaNombre} · última huella {fechaHora(l.ultimoEvento)}</div>
            </div>
            {editable && <button onClick={() => setEditando(l)} style={boton} aria-label={`Editar ${l.nombre}`}><Pencil size={14} aria-hidden /></button>}
          </div>
        ))}
        {!editable && <div style={{ ...subTexto, marginTop: 8 }}>Solo el super administrador puede registrar o editar lectores.</div>}
      </div>

      {editando && (
        <EditarLector lector={editando === "nuevo" ? null : editando} plantas={plantas} hostSugerido={escucha?.host ?? ""}
          onCerrar={() => setEditando(null)} onGuardado={() => { setEditando(null); cargar(); }} />
      )}
    </div>
  );
}

function EditarLector({ lector, plantas, hostSugerido, onCerrar, onGuardado }: {
  lector: LectorDTO | null; plantas: PlantaDTO[]; hostSugerido: string; onCerrar: () => void; onGuardado: () => void;
}) {
  const [nombre, setNombre] = useState(lector?.nombre ?? "Lector oficina");
  const [host, setHost] = useState(lector?.host ?? hostSugerido);
  const [plantaId, setPlantaId] = useState<number | "">(lector?.plantaId ?? "");
  const [activo, setActivo] = useState(lector?.activo ?? true);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!plantaId) { setError("Elige la sede donde está el lector."); return; }
    setGuardando(true);
    try {
      await guardarLector(lector?.id ?? null, { nombre, host, plantaId: Number(plantaId), activo });
      onGuardado();
    } catch (ex) {
      setError(err(ex, "No se pudo guardar el lector"));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <div role="dialog" aria-modal="true" aria-labelledby="titulo-lector" style={{ position: "fixed", inset: 0, background: "rgba(0,0,0,0.4)", display: "flex", alignItems: "center", justifyContent: "center", zIndex: 1000, padding: 16 }}>
      <form onSubmit={guardar} style={{ ...card, width: "100%", maxWidth: 440 }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 14 }}>
          <h3 id="titulo-lector" style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>{lector ? "Editar lector" : "Registrar lector"}</h3>
          <button type="button" onClick={onCerrar} style={{ ...boton, padding: 6 }} aria-label="Cerrar"><X size={16} aria-hidden /></button>
        </div>
        <label style={etiqueta} htmlFor="lector-nombre">Nombre</label>
        <input id="lector-nombre" required maxLength={100} value={nombre} onChange={(e) => setNombre(e.target.value)} style={{ ...control, width: "100%", marginBottom: 12 }} />
        <label style={etiqueta} htmlFor="lector-host">IP del lector en la red</label>
        <input id="lector-host" required maxLength={100} value={host} onChange={(e) => setHost(e.target.value)} placeholder="192.168.1.200" style={{ ...control, width: "100%", marginBottom: 4 }} />
        <div style={{ ...subTexto, marginBottom: 12 }}>Debe ser la misma IP configurada en el servidor (HIK_HOST).</div>
        <label style={etiqueta} htmlFor="lector-sede">Sede</label>
        <select id="lector-sede" required value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={{ ...control, width: "100%", marginBottom: 4 }}>
          <option value="">Elige la sede…</option>
          {plantas.map((pl) => <option key={pl.id} value={pl.id}>{pl.nombre}</option>)}
        </select>
        <div style={{ ...subTexto, marginBottom: 12 }}>Las entradas y salidas de este lector se registran en esta sede.</div>
        <label style={{ display: "flex", alignItems: "center", gap: 8, fontSize: 14, marginBottom: 14, cursor: "pointer" }}>
          <input type="checkbox" checked={activo} onChange={(e) => setActivo(e.target.checked)} /> Activo
        </label>
        {error && <div style={{ ...aviso, borderColor: "#FCA5A5", background: "#FEF2F2", color: "#991B1B" }}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
          <button type="button" onClick={onCerrar} style={boton}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...boton, background: "var(--color-primary)", borderColor: "var(--color-primary)", color: "white" }}>
            {guardando ? "Guardando…" : "Guardar"}
          </button>
        </div>
      </form>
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
