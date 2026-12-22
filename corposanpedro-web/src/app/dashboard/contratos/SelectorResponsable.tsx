"use client";

import { useEffect, useState, type CSSProperties } from "react";
import { fetchPersonalOpciones, fetchTiposPersonal, type OpcionPersonal } from "@/lib/api";

/**
 * Responsable del contrato: personal de oficina (tipo Administrativo); la lista solo trae nombre y cargo. Guarda el nombre, como antes;
 * si el contrato ya tenía un responsable que no está en la lista (texto anterior o persona inactiva), se conserva.
 * El tipo sale del catálogo de Configuración → Tipos de personal, buscado por su nombre.
 */
const TIPO_RESPONSABLE = "administrativo";

export function SelectorResponsable({
  value, onChange, style, id,
}: {
  value: string;
  onChange: (nombre: string) => void;
  style: CSSProperties;
  id?: string;
}) {
  const [personas, setPersonas] = useState<OpcionPersonal[] | null>(null);

  useEffect(() => {
    fetchTiposPersonal()
      .then((tipos) => {
        const tipo = tipos.find((t) => t.nombre.trim().toLowerCase() === TIPO_RESPONSABLE);
        return tipo ? fetchPersonalOpciones(tipo.id) : [];
      })
      .then((l) => setPersonas([...l].sort((a, b) => a.nombre.localeCompare(b.nombre, "es"))))
      .catch(() => setPersonas([]));
  }, []);

  const nombres = (personas ?? []).map((p) => p.nombre);
  const actualFuera = value.trim() !== "" && !nombres.some((n) => n.toLowerCase() === value.trim().toLowerCase());

  return (
    <>
      <select id={id} value={value} onChange={(e) => onChange(e.target.value)} style={style} disabled={personas === null}>
        <option value="">{personas === null ? "Cargando…" : "Sin asignar"}</option>
        {actualFuera && <option value={value}>{value} (actual)</option>}
        {(personas ?? []).map((p) => {
          return <option key={p.id} value={p.nombre}>{p.nombre}{p.cargo ? ` · ${p.cargo}` : ""}</option>;
        })}
      </select>
      {personas !== null && personas.length === 0 && (
        <p style={{ fontSize: 12, color: "var(--color-gray)", marginTop: 4 }}>
          No hay personal de tipo Administrativo activo. Créalo o cámbiale el tipo en Trabajadores para asignarlo aquí.
        </p>
      )}
    </>
  );
}
