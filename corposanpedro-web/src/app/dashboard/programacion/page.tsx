"use client";

import { useState, useEffect } from "react";
import { CalendarDays, Factory, ClipboardList } from "lucide-react";
import { Semana } from "./Semana";
import { PorPlanta } from "./PorPlanta";
import { Servicios } from "./Servicios";

type Tab = "semana" | "planta" | "servicios";

export default function ProgramacionPage() {
  const [tab, setTabState] = useState<Tab>("semana");

  useEffect(() => {
    const t = new URLSearchParams(window.location.search).get("tab");
    if (t === "semana" || t === "planta" || t === "servicios") setTabState(t);
  }, []);

  function setTab(t: Tab) {
    setTabState(t);
    const url = new URL(window.location.href);
    url.searchParams.set("tab", t);
    window.history.replaceState(null, "", url.toString());
  }

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Programación</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Itinerario de la empresa: a qué planta y turno va cada trabajador cada día. Sin asignación, trabaja en su planta fija.
        </p>
      </div>

      <div role="tablist" style={{ display: "flex", gap: 6, marginBottom: 20, borderBottom: "1px solid var(--color-beige)", flexWrap: "wrap" }}>
        {([
          ["semana", "Semana", <CalendarDays key="s" size={15} aria-hidden />],
          ["planta", "Por planta", <Factory key="p" size={15} aria-hidden />],
          ["servicios", "Servicios", <ClipboardList key="v" size={15} aria-hidden />],
        ] as const).map(([valor, texto, icono]) => (
          <button key={valor} role="tab" aria-selected={tab === valor} onClick={() => setTab(valor)} style={{
            display: "flex", alignItems: "center", gap: 6, padding: "10px 14px", border: "none", cursor: "pointer",
            background: "transparent", fontSize: 13, fontWeight: 600, marginBottom: -1,
            color: tab === valor ? "var(--color-primary)" : "var(--color-gray)",
            borderBottom: tab === valor ? "2px solid var(--color-primary)" : "2px solid transparent",
          }}>
            {icono} {texto}
          </button>
        ))}
      </div>

      {tab === "semana" ? <Semana /> : tab === "planta" ? <PorPlanta /> : <Servicios />}
    </div>
  );
}
