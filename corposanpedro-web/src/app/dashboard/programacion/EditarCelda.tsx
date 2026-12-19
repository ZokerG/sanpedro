"use client";

import { useState, useEffect, FormEvent } from "react";
import { X, AlertTriangle } from "lucide-react";
import { asignar, quitarAsignaciones, fetchTurnos, fetchTurnoSugerido, type CeldaSemana, type PlantaDTO, type TurnoDTO } from "@/lib/api";
import { operacion } from "@/lib/operaciones";
import { Girando, card, boton, botonPrimario, control, etiqueta, subTexto, avisoError, aviso, diaLargo, err } from "./comun";

/** Asignar planta y turno a uno o varios días de un trabajador, o quitar la asignación. */
export function EditarCelda({ personalId, nombre, celdas, plantas, onCerrar, onGuardado }: {
  personalId: number;
  nombre: string;
  celdas: CeldaSemana[];
  plantas: PlantaDTO[];
  onCerrar: () => void;
  onGuardado: () => void;
}) {
  const primera = celdas[0];
  const [plantaId, setPlantaId] = useState<number | "">(primera.plantaId ?? "");
  const [turnoId, setTurnoId] = useState<number | "">(primera.turnoId ?? "");
  const [nota, setNota] = useState(primera.asignada ? primera.nota ?? "" : "");
  const [turnos, setTurnos] = useState<TurnoDTO[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [guardando, setGuardando] = useState<"asignar" | "quitar" | null>(null);
  const hayAsignadas = celdas.some((c) => c.asignada);
  const hayAusencia = celdas.some((c) => c.ausencia);

  useEffect(() => {
    if (!plantaId) { setTurnos([]); return; }
    fetchTurnos(plantaId).then((t) => setTurnos(t.filter((x) => x.activo))).catch(() => setTurnos([]));
  }, [plantaId]);

  useEffect(() => {
    const h = (e: KeyboardEvent) => { if (e.key === "Escape") onCerrar(); };
    window.addEventListener("keydown", h);
    return () => window.removeEventListener("keydown", h);
  }, [onCerrar]);

  async function cambiarPlanta(valor: string) {
    const id = valor ? Number(valor) : "";
    setPlantaId(id);
    setTurnoId("");
    if (id) {
      try { const sugerido = await fetchTurnoSugerido(personalId, id); setTurnoId(sugerido ?? ""); } catch { /* queda sin turno */ }
    }
  }

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!plantaId) { setError("Elige la planta."); return; }
    setGuardando("asignar");
    setError(null);
    try {
      const n = celdas.length;
      await operacion(() => asignar({ personalId, fechas: celdas.map((c) => c.fecha), plantaId: Number(plantaId), turnoId: turnoId ? Number(turnoId) : null, nota: nota.trim() || null }), {
        cargando: "Guardando asignación…", exito: n === 1 ? "Día asignado" : `${n} días asignados`,
      });
      onGuardado();
    } catch (ex) {
      setError(err(ex, "No se pudo guardar la asignación"));
    } finally {
      setGuardando(null);
    }
  }

  async function quitar() {
    setGuardando("quitar");
    setError(null);
    try {
      await operacion(() => quitarAsignaciones(personalId, celdas.filter((c) => c.asignada).map((c) => c.fecha)), {
        cargando: "Quitando asignación…", exito: "Asignación quitada",
      });
      onGuardado();
    } catch (ex) {
      setError(err(ex, "No se pudo quitar la asignación"));
    } finally {
      setGuardando(null);
    }
  }

  const dias = celdas.map((c) => diaLargo(c.fecha)).join(", ");

  return (
    <div role="dialog" aria-modal="true" aria-labelledby="titulo-asignacion" style={{ position: "fixed", inset: 0, background: "rgba(0,0,0,0.4)", display: "flex", alignItems: "center", justifyContent: "center", zIndex: 1000, padding: 16 }}>
      <form onSubmit={guardar} style={{ ...card, width: "100%", maxWidth: 460 }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginBottom: 14, gap: 10 }}>
          <div>
            <h3 id="titulo-asignacion" style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>{nombre}</h3>
            <div style={subTexto}>{celdas.length === 1 ? "Día" : `${celdas.length} días`}: {dias}</div>
          </div>
          <button type="button" onClick={onCerrar} style={{ ...boton, padding: 6 }} aria-label="Cerrar"><X size={16} aria-hidden /></button>
        </div>
        {hayAusencia && (
          <div style={{ ...aviso, borderColor: "#FCD34D", background: "#FFFBEB", color: "#92400E" }}>
            <AlertTriangle size={16} aria-hidden /> Tiene una ausencia registrada en alguno de estos días. Puedes asignarlo igual.
          </div>
        )}
        <label style={etiqueta} htmlFor="asig-planta">Planta</label>
        <select id="asig-planta" required autoFocus value={plantaId} onChange={(e) => cambiarPlanta(e.target.value)} style={{ ...control, width: "100%", marginBottom: 12 }}>
          <option value="">Elige la planta…</option>
          {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
        </select>
        <label style={etiqueta} htmlFor="asig-turno">Turno</label>
        <select id="asig-turno" value={turnoId} onChange={(e) => setTurnoId(e.target.value ? Number(e.target.value) : "")} style={{ ...control, width: "100%", marginBottom: 4 }} disabled={!plantaId}>
          <option value="">Sin turno</option>
          {turnos.map((t) => <option key={t.id} value={t.id}>{t.nombre} · {t.horaInicio.slice(0, 5)}–{t.horaFin.slice(0, 5)}</option>)}
        </select>
        <div style={{ ...subTexto, marginBottom: 12 }}>La llegada tarde y las horas extra de ese día se calculan con este turno.</div>
        <label style={etiqueta} htmlFor="asig-nota">Nota para el trabajador (opcional)</label>
        <input id="asig-nota" maxLength={300} value={nota} onChange={(e) => setNota(e.target.value)} placeholder="Ej.: llevar EPP, preguntar por el supervisor" style={{ ...control, width: "100%", marginBottom: 14 }} />
        {error && <div role="alert" style={avisoError}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
          {hayAsignadas
            ? <button type="button" onClick={quitar} disabled={!!guardando} aria-busy={guardando === "quitar"} style={{ ...boton, color: "#B91C1C" }}>{guardando === "quitar" && <Girando />} Quitar asignación</button>
            : <span />}
          <div style={{ display: "flex", gap: 8 }}>
            <button type="button" onClick={onCerrar} style={boton}>Cancelar</button>
            <button type="submit" disabled={!!guardando} aria-busy={guardando === "asignar"} style={botonPrimario}>{guardando === "asignar" ? <><Girando /> Guardando…</> : "Asignar"}</button>
          </div>
        </div>
      </form>
    </div>
  );
}
