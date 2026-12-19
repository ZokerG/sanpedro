"use client";

import { useState, useEffect } from "react";
import { fetchPlantas, fetchPlantaSemana, type PlantaDTO, type PlantaDiaDTO } from "@/lib/api";
import { SelectorSemana, lunesDe, diaLargo, err, card, control, etiqueta, subTexto, avisoError, chip } from "./comun";

/** Vista por planta: quién está cada día de la semana en una planta (fijos + asignados). */
export function PorPlanta() {
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [lunes, setLunes] = useState(lunesDe());
  const [dias, setDias] = useState<PlantaDiaDTO[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchPlantas(true).then((p) => { setPlantas(p); if (p.length) setPlantaId((x) => x || p[0].id); }).catch(() => setPlantas([]));
  }, []);
  useEffect(() => {
    if (!plantaId) return;
    setDias(null);
    fetchPlantaSemana(plantaId, lunes).then((d) => { setDias(d); setError(null); })
      .catch((e) => setError(err(e, "No se pudo cargar la planta")));
  }, [plantaId, lunes]);

  const total = dias?.reduce((n, d) => n + d.personas.length, 0) ?? 0;

  return (
    <div>
      <div style={{ display: "flex", gap: 12, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 14 }}>
        <div>
          <label style={etiqueta} htmlFor="pp-planta">Planta</label>
          <select id="pp-planta" value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={control}>
            {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </select>
        </div>
        <SelectorSemana lunes={lunes} onCambiar={setLunes} />
      </div>
      {error && <div role="alert" style={avisoError}>{error}</div>}
      {dias && total === 0 && <div style={{ ...card, color: "var(--color-gray)", marginBottom: 12 }}>Nadie programado en esta planta esta semana.</div>}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(170px, 1fr))", gap: 10 }}>
        {(dias ?? []).map((d) => (
          <section key={d.fecha} style={{ ...card, padding: 12 }} aria-label={diaLargo(d.fecha)}>
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline", marginBottom: 8 }}>
              <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", textTransform: "capitalize" }}>{diaLargo(d.fecha)}</h3>
              <span style={subTexto}>{d.personas.length}</span>
            </div>
            {d.personas.length === 0 && <div style={subTexto}>Sin personal</div>}
            <ul style={{ listStyle: "none", padding: 0, margin: 0, display: "grid", gap: 6 }}>
              {d.personas.map((p) => (
                <li key={p.personalId} style={{ fontSize: 13, lineHeight: 1.35 }}>
                  <div style={{ fontWeight: 600, color: "var(--color-dark-brown)" }}>
                    {p.nombre} {p.asignada && <span style={{ ...chip, background: "#E0F2F1", color: "#0F766E" }}>Asignado</span>}
                  </div>
                  <div style={subTexto}>{p.turno ? `${p.turno}${p.horario ? ` · ${p.horario}` : ""}` : "Sin turno"}</div>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </div>
  );
}
