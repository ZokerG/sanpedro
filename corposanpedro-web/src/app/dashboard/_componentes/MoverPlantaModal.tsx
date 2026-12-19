"use client";

import { useState, useEffect, FormEvent } from "react";
import { X } from "lucide-react";
import {
  fetchAreas,
  fetchTurnos,
  moverDePlanta,
  type AreaDTO,
  type PersonalResponse,
  type PlantaDTO,
  type TurnoDTO,
} from "@/lib/api";

/** Mueve uno o varios trabajadores a otra planta (área obligatoria, turno opcional). */
export function MoverPlantaModal({ trabajadores, plantas, onClose, onMovidos }: {
  trabajadores: PersonalResponse[];
  plantas: PlantaDTO[];
  onClose: () => void;
  onMovidos: () => void;
}) {
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [areaId, setAreaId] = useState<number | "">("");
  const [turnoId, setTurnoId] = useState<number | "">("");
  const [areas, setAreas] = useState<AreaDTO[]>([]);
  const [turnos, setTurnos] = useState<TurnoDTO[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setAreaId("");
    setTurnoId("");
    if (!plantaId) {
      setAreas([]);
      setTurnos([]);
      return;
    }
    Promise.all([fetchAreas(plantaId), fetchTurnos(plantaId)])
      .then(([a, t]) => {
        setAreas(a.filter((x) => x.activa));
        setTurnos(t.filter((x) => x.activo));
      })
      .catch(() => setError("No se pudieron cargar las áreas y turnos de la planta."));
  }, [plantaId]);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!plantaId || !areaId) return;
    setGuardando(true);
    setError(null);
    try {
      await moverDePlanta({ personalIds: trabajadores.map((t) => t.id), plantaId, areaId, turnoId: turnoId || null });
      onMovidos();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "No se pudo mover");
    } finally {
      setGuardando(false);
    }
  }

  const campo = { width: "100%", padding: "10px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, backgroundColor: "#FFF" } as const;
  const etiqueta = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-dark-brown)", marginBottom: 6 } as const;
  const titulo = trabajadores.length === 1 ? `Cambiar de planta a ${trabajadores[0].nombreCompleto}` : `Mover ${trabajadores.length} trabajadores de planta`;

  return (
    <div
      style={{ position: "fixed", inset: 0, zIndex: 50, display: "flex", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.5)" }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <form onSubmit={guardar} style={{ backgroundColor: "#FFF", borderRadius: 20, width: "100%", maxWidth: 460, boxShadow: "0 20px 60px rgba(0,0,0,0.15)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "18px 22px", borderBottom: "1px solid var(--color-beige)" }}>
          <h2 style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>{titulo}</h2>
          <button type="button" onClick={onClose} style={{ border: "none", background: "none", cursor: "pointer" }}><X size={18} /></button>
        </div>
        <div style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
          {trabajadores.length > 1 && (
            <div style={{ fontSize: 12, color: "var(--color-gray)", maxHeight: 90, overflow: "auto" }}>
              {trabajadores.map((t) => `${t.nombreCompleto} (${t.plantaNombre ?? "sin planta"})`).join(" · ")}
            </div>
          )}
          {trabajadores.length === 1 && (
            <div style={{ fontSize: 12, color: "var(--color-gray)" }}>Planta actual: {trabajadores[0].plantaNombre ?? "—"}</div>
          )}
          <div>
            <label style={etiqueta}>Planta nueva *</label>
            <select required value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={campo}>
              <option value="">Elige la planta</option>
              {plantas.map((pl) => <option key={pl.id} value={pl.id}>{pl.nombre}</option>)}
            </select>
          </div>
          <div>
            <label style={etiqueta}>Área en la planta nueva *</label>
            <select required disabled={!plantaId} value={areaId} onChange={(e) => setAreaId(e.target.value ? Number(e.target.value) : "")} style={campo}>
              <option value="">{plantaId && areas.length === 0 ? "La planta no tiene áreas" : "Elige el área"}</option>
              {areas.map((a) => <option key={a.id} value={a.id}>{a.nombre}</option>)}
            </select>
          </div>
          <div>
            <label style={etiqueta}>Turno (opcional)</label>
            <select disabled={!plantaId} value={turnoId} onChange={(e) => setTurnoId(e.target.value ? Number(e.target.value) : "")} style={campo}>
              <option value="">Sin turno</option>
              {turnos.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
            </select>
          </div>
          <p style={{ fontSize: 12, color: "var(--color-gray)" }}>
            Desde ahora la encargada de la planta nueva los verá en la app. Las asistencias anteriores quedan en la planta donde se marcaron.
          </p>
          {error && <div style={{ padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13 }}>{error}</div>}
        </div>
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10, padding: "0 22px 22px" }}>
          <button type="button" onClick={onClose} style={{ padding: "10px 18px", borderRadius: 12, border: "1px solid var(--color-beige)", background: "#FFF", cursor: "pointer", fontSize: 13 }}>Cancelar</button>
          <button type="submit" disabled={guardando || !plantaId || !areaId} style={{ padding: "10px 18px", borderRadius: 12, border: "none", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF", opacity: guardando || !plantaId || !areaId ? 0.6 : 1 }}>
            {guardando ? "Moviendo..." : "Mover"}
          </button>
        </div>
      </form>
    </div>
  );
}
