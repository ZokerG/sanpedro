"use client";

import { useState, useEffect } from "react";
import Link from "next/link";
import { CalendarRange } from "lucide-react";
import { fetchProximasAsignaciones, type CeldaSemana } from "@/lib/api";
import { usePermisos } from "../PermisosProvider";
import { diaLargo } from "../programacion/comun";

/** Próximas asignaciones del trabajador (14 días). Solo para quien tiene el módulo Programación. */
export function ProximasAsignaciones({ personalId }: { personalId: number }) {
  const permisos = usePermisos();
  const puede = permisos.tiene("PROGRAMACION");
  const [dias, setDias] = useState<CeldaSemana[] | null>(null);

  useEffect(() => {
    if (!puede) return;
    setDias(null);
    fetchProximasAsignaciones(personalId).then(setDias).catch(() => setDias([]));
  }, [personalId, puede]);

  if (!puede) return null;

  return (
    <section style={{ background: "white", border: "1px solid var(--color-beige)", borderRadius: 16, padding: 16, marginTop: 16 }} aria-labelledby={`prox-${personalId}`}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 8 }}>
        <h3 id={`prox-${personalId}`} style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)" }}>
          <CalendarRange size={16} aria-hidden /> Próximas asignaciones
        </h3>
        <Link href="/dashboard/programacion" style={{ fontSize: 13, fontWeight: 600, color: "var(--color-primary)" }}>Programar</Link>
      </div>
      {dias === null && <div style={{ fontSize: 13, color: "var(--color-gray)" }}>Cargando…</div>}
      {dias && dias.length === 0 && <div style={{ fontSize: 13, color: "var(--color-gray)" }}>Sin asignaciones en los próximos 14 días: trabaja en su planta fija.</div>}
      {dias && dias.length > 0 && (
        <ul style={{ listStyle: "none", padding: 0, margin: 0, display: "grid", gap: 6 }}>
          {dias.map((d) => (
            <li key={d.fecha} style={{ display: "flex", gap: 10, fontSize: 13 }}>
              <span style={{ minWidth: 110, color: "var(--color-gray)", textTransform: "capitalize" }}>{diaLargo(d.fecha)}</span>
              <span><strong>{d.planta}</strong>{d.turno ? ` · ${d.turno}` : ""}{d.horario ? ` ${d.horario}` : ""}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
