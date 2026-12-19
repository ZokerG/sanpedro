"use client";

import { useEffect, useMemo, useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";

const TAMANOS = [10, 25, 50, 100];

/**
 * Paginación en el cliente. Vuelve a la página 1 cuando cambia `reinicio`
 * (por ejemplo, la búsqueda o los filtros).
 */
export function usePaginacion<T>(items: T[], reinicio: unknown = null, porPaginaInicial = 25) {
  const [pagina, setPagina] = useState(1);
  const [porPagina, setPorPagina] = useState(porPaginaInicial);
  const paginas = Math.max(1, Math.ceil(items.length / porPagina));
  const clave = JSON.stringify(reinicio);

  useEffect(() => { setPagina(1); }, [clave, porPagina]);
  // Si se borran elementos y la página queda vacía, retrocede.
  useEffect(() => { if (pagina > paginas) setPagina(paginas); }, [pagina, paginas]);

  const visibles = useMemo(
    () => items.slice((pagina - 1) * porPagina, pagina * porPagina),
    [items, pagina, porPagina],
  );

  return { visibles, pagina, setPagina, porPagina, setPorPagina, paginas, total: items.length };
}

type Estado = ReturnType<typeof usePaginacion<unknown>>;

/** Barra inferior: "1–25 de 230", tamaño de página y botones. Siempre visible si hay registros. */
export function Paginacion({ p, etiqueta = "registros", estilo }: {
  p: Pick<Estado, "pagina" | "setPagina" | "porPagina" | "setPorPagina" | "paginas" | "total">;
  etiqueta?: string;
  estilo?: React.CSSProperties;
}) {
  if (p.total === 0) return null;
  const desde = (p.pagina - 1) * p.porPagina + 1;
  const hasta = Math.min(p.pagina * p.porPagina, p.total);
  const boton = (habilitado: boolean): React.CSSProperties => ({
    width: 34, height: 34, display: "inline-flex", alignItems: "center", justifyContent: "center",
    borderRadius: 8, border: "1px solid #E2DCD2", backgroundColor: "#FFF",
    color: "var(--color-dark-brown)", cursor: habilitado ? "pointer" : "not-allowed", opacity: habilitado ? 1 : 0.4,
  });

  // Números visibles: primera, última y las vecinas de la actual.
  const numeros: (number | "…")[] = [];
  for (let i = 1; i <= p.paginas; i++) {
    if (i === 1 || i === p.paginas || Math.abs(i - p.pagina) <= 1) numeros.push(i);
    else if (numeros[numeros.length - 1] !== "…") numeros.push("…");
  }

  return (
    <nav
      aria-label="Paginación"
      style={{
        display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12, flexWrap: "wrap",
        padding: "12px 16px", borderTop: "1px solid var(--color-beige)", fontSize: 13, color: "#7A6650", ...estilo,
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
        <span style={{ fontVariantNumeric: "tabular-nums" }}>
          {desde.toLocaleString("es-CO")}–{hasta.toLocaleString("es-CO")} de {p.total.toLocaleString("es-CO")} {etiqueta}
        </span>
        <select
          aria-label="Filas por página"
          value={p.porPagina}
          onChange={(e) => p.setPorPagina(Number(e.target.value))}
          style={{ height: 32, padding: "0 6px", borderRadius: 8, border: "1px solid #E2DCD2", fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)", cursor: "pointer" }}
        >
          {TAMANOS.map((n) => <option key={n} value={n}>{n} por página</option>)}
        </select>
      </div>
      {p.paginas > 1 && (
        <div style={{ display: "flex", alignItems: "center", gap: 4 }}>
          <button type="button" style={boton(p.pagina > 1)} disabled={p.pagina <= 1} onClick={() => p.setPagina(p.pagina - 1)} aria-label="Página anterior">
            <ChevronLeft size={16} aria-hidden />
          </button>
          {numeros.map((n, i) => n === "…" ? (
            <span key={`e${i}`} style={{ width: 24, textAlign: "center" }} aria-hidden>…</span>
          ) : (
            <button
              key={n}
              type="button"
              onClick={() => p.setPagina(n)}
              aria-label={`Página ${n}`}
              aria-current={n === p.pagina ? "page" : undefined}
              style={{
                ...boton(true), width: "auto", minWidth: 34, padding: "0 8px", fontWeight: 600, fontVariantNumeric: "tabular-nums",
                ...(n === p.pagina ? { backgroundColor: "var(--color-primary)", borderColor: "var(--color-primary)", color: "#FFF" } : {}),
              }}
            >
              {n}
            </button>
          ))}
          <button type="button" style={boton(p.pagina < p.paginas)} disabled={p.pagina >= p.paginas} onClick={() => p.setPagina(p.pagina + 1)} aria-label="Página siguiente">
            <ChevronRight size={16} aria-hidden />
          </button>
        </div>
      )}
    </nav>
  );
}
