"use client";

import { useEffect, useMemo, useState } from "react";
import { Building2, BriefcaseBusiness, KeyRound, Fingerprint, Users } from "lucide-react";
import { esSuperAdmin } from "@/lib/api";
import { Empresa } from "./Empresa";
import { Cargos } from "./Cargos";
import { TiposPersonal } from "./TiposPersonal";
import { Permisos } from "./Permisos";
import { Lectores } from "./Lectores";

type Tab = "empresa" | "cargos" | "tipos" | "lector" | "permisos";

export default function ConfiguracionPage() {
  const [tab, setTabState] = useState<Tab>("empresa");
  const editable = useMemo(() => esSuperAdmin(), []);

  useEffect(() => {
    const t = new URLSearchParams(window.location.search).get("tab");
    if (t === "empresa" || t === "cargos" || t === "tipos" || t === "lector" || (t === "permisos" && editable)) setTabState(t);
  }, [editable]);

  function setTab(t: Tab) {
    setTabState(t);
    const url = new URL(window.location.href);
    url.searchParams.set("tab", t);
    window.history.replaceState(null, "", url.toString());
  }

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Configuración</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Identificación y marca de la empresa, cargos y tipos de personal, lector de huella{editable && " y permisos de acceso al panel"}
          {!editable && " · Solo el super administrador puede hacer cambios"}
        </p>
      </div>

      <div role="tablist" style={{ display: "flex", gap: 6, marginBottom: 20, borderBottom: "1px solid var(--color-beige)" }}>
        {([
          ["empresa", "Empresa", <Building2 key="e" size={15} aria-hidden />],
          ["cargos", "Cargos", <BriefcaseBusiness key="c" size={15} aria-hidden />],
          ["tipos", "Tipos de personal", <Users key="t" size={15} aria-hidden />],
          ["lector", "Lector de huella", <Fingerprint key="l" size={15} aria-hidden />],
          ...(editable ? [["permisos", "Permisos", <KeyRound key="p" size={15} aria-hidden />] as const] : []),
        ] as const)
          .map(([valor, texto, icono]) => (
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

      {tab === "empresa" ? <Empresa editable={editable} /> : tab === "cargos" ? <Cargos editable={editable} />
        : tab === "tipos" ? <TiposPersonal editable={editable} />
        : tab === "lector" ? <Lectores editable={editable} /> : editable ? <Permisos /> : null}
    </div>
  );
}
