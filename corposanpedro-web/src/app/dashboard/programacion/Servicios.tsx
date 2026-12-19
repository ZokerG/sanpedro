"use client";

import { useState, useEffect, useMemo } from "react";
import { fetchServicios, fetchPlantas, type ServicioDTO, type EstadoServicio, type PlantaDTO } from "@/lib/api";
import { usePaginacion, Paginacion } from "../_componentes/Paginacion";
import { lunesDe, sumarDias, deIso, err, card, control, etiqueta, avisoError, chip, th, td, boton } from "./comun";

const ESTADOS: Record<EstadoServicio, { texto: string; fondo: string; color: string }> = {
  CUMPLIDO: { texto: "Cumplió", fondo: "#DCFCE7", color: "#166534" },
  NO_ASISTIO: { texto: "No asistió", fondo: "#FEE2E2", color: "#991B1B" },
  OTRA_PLANTA: { texto: "Marcó en otra planta", fondo: "#FEF3C7", color: "#92400E" },
  PENDIENTE: { texto: "Pendiente", fondo: "#F1F5F9", color: "#475569" },
};

function horas(min: number) {
  if (!min) return "—";
  return `${Math.floor(min / 60)} h${min % 60 ? ` ${min % 60} min` : ""}`;
}

/** Registro de servicios: lo asignado frente a lo que cada trabajador marcó. */
export function Servicios() {
  const [desde, setDesde] = useState(lunesDe());
  const [hasta, setHasta] = useState(sumarDias(lunesDe(), 6));
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [estado, setEstado] = useState<EstadoServicio | "">("");
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [datos, setDatos] = useState<ServicioDTO[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => { fetchPlantas().then(setPlantas).catch(() => setPlantas([])); }, []);
  useEffect(() => {
    if (!desde || !hasta) return;
    setDatos(null);
    fetchServicios(desde, hasta, plantaId || null).then((d) => { setDatos(d); setError(null); })
      .catch((e) => { setDatos([]); setError(err(e, "No se pudo cargar el registro")); });
  }, [desde, hasta, plantaId]);

  const filtrados = useMemo(() => (datos ?? []).filter((s) => !estado || s.estado === estado), [datos, estado]);
  const pag = usePaginacion(filtrados, [desde, hasta, plantaId, estado]);
  const conteo = (e: EstadoServicio) => (datos ?? []).filter((s) => s.estado === e).length;

  return (
    <div>
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 12 }}>
        <div>
          <label style={etiqueta} htmlFor="s-desde">Desde</label>
          <input id="s-desde" type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={control} />
        </div>
        <div>
          <label style={etiqueta} htmlFor="s-hasta">Hasta</label>
          <input id="s-hasta" type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} style={control} />
        </div>
        <div>
          <label style={etiqueta} htmlFor="s-planta">Planta asignada</label>
          <select id="s-planta" value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={control}>
            <option value="">Todas</option>
            {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </select>
        </div>
      </div>
      <div role="group" aria-label="Filtrar por estado" style={{ display: "flex", gap: 6, flexWrap: "wrap", marginBottom: 12 }}>
        <button type="button" aria-pressed={estado === ""} onClick={() => setEstado("")} style={{ ...boton, ...(estado === "" ? { borderColor: "var(--color-primary)", color: "var(--color-primary)" } : {}) }}>
          Todos ({datos?.length ?? 0})
        </button>
        {(Object.keys(ESTADOS) as EstadoServicio[]).map((e) => (
          <button key={e} type="button" aria-pressed={estado === e} onClick={() => setEstado(e)}
            style={{ ...boton, ...(estado === e ? { borderColor: "var(--color-primary)", color: "var(--color-primary)" } : {}) }}>
            {ESTADOS[e].texto} ({conteo(e)})
          </button>
        ))}
      </div>
      {error && <div role="alert" style={avisoError}>{error}</div>}
      <div style={{ ...card, padding: 0, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 13, minWidth: 760 }}>
          <thead>
            <tr>
              {["Fecha", "Trabajador", "Planta asignada", "Turno", "Estado", "Planta marcada", "Horas"].map((h) => <th key={h} scope="col" style={th}>{h}</th>)}
            </tr>
          </thead>
          <tbody>
            {datos === null && <tr><td colSpan={7} style={{ ...td, padding: 24, color: "var(--color-gray)" }}>Cargando…</td></tr>}
            {datos && filtrados.length === 0 && <tr><td colSpan={7} style={{ ...td, padding: 24, textAlign: "center", color: "var(--color-gray)" }}>Sin asignaciones en este rango.</td></tr>}
            {pag.visibles.map((s) => (
              <tr key={`${s.personalId}-${s.fecha}`}>
                <td style={{ ...td, whiteSpace: "nowrap" }}>{deIso(s.fecha).toLocaleDateString("es-CO", { weekday: "short", day: "numeric", month: "short" })}</td>
                <td style={td}>{s.trabajador}</td>
                <td style={td}>{s.plantaAsignada}</td>
                <td style={td}>{s.turno ?? "—"}</td>
                <td style={td}><span style={{ ...chip, background: ESTADOS[s.estado].fondo, color: ESTADOS[s.estado].color }}>{ESTADOS[s.estado].texto}</span></td>
                <td style={td}>{s.plantaMarcada ?? "—"}</td>
                <td style={{ ...td, whiteSpace: "nowrap" }}>{horas(s.minutosTrabajados)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="servicios" estilo={{ padding: "10px 12px" }} />
      </div>
    </div>
  );
}
