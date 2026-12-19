"use client";

import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { CLAVE_MARCA, MARCA_INICIAL, aplicarMarca, type Marca } from "@/lib/marca";

const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api";

const Contexto = createContext<{ marca: Marca; actualizar: (m: Marca) => void }>({
  marca: MARCA_INICIAL,
  actualizar: () => {},
});

function guardada(): Marca | null {
  try {
    const m = JSON.parse(localStorage.getItem(CLAVE_MARCA) ?? "null");
    return m && typeof m.nombreComercial === "string" ? m : null;
  } catch {
    return null;
  }
}

/** Carga la marca pública, la aplica como variables CSS y la recuerda en el navegador para el próximo arranque. */
export function MarcaProvider({ children }: { children: React.ReactNode }) {
  const [marca, setMarca] = useState<Marca>(MARCA_INICIAL);

  const actualizar = useCallback((m: Marca) => {
    setMarca(m);
    aplicarMarca(m);
    document.title = `${m.nombreComercial} - Panel de gestión`;
    try { localStorage.setItem(CLAVE_MARCA, JSON.stringify(m)); } catch { /* modo privado */ }
  }, []);

  useEffect(() => {
    const previa = guardada();
    if (previa) { setMarca(previa); document.title = `${previa.nombreComercial} - Panel de gestión`; }
    fetch(`${API_BASE}/configuracion/marca`)
      .then((r) => (r.ok ? r.json() : null))
      .then((m: Marca | null) => { if (m) actualizar(m); })
      .catch(() => {});
  }, [actualizar]);

  return <Contexto.Provider value={{ marca, actualizar }}>{children}</Contexto.Provider>;
}

export function useMarca() {
  return useContext(Contexto);
}
