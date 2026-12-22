"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, Search } from "lucide-react";
import type { CargoDTO } from "@/lib/api";

/** Elemento de un catálogo configurable (cargos, tipos de personal…). */
export type ElementoCatalogo = CargoDTO;

export interface TextosCatalogo {
  /** "cargo", "tipo de personal" */
  singular: string;
  /** "cargos", "tipos de personal" */
  plural: string;
  /** Encabezado de la primera columna: "Cargo", "Tipo" */
  columna: string;
  /** "Nuevo cargo", "Nuevo tipo" */
  nuevo: string;
  ayuda: string;
  ejemplo: string;
}

export interface ApiCatalogo {
  listar: () => Promise<ElementoCatalogo[]>;
  crear: (d: { nombre: string; descripcion?: string }) => Promise<ElementoCatalogo>;
  actualizar: (id: number, d: { nombre: string; descripcion?: string }) => Promise<ElementoCatalogo>;
  alternar: (id: number) => Promise<ElementoCatalogo>;
}
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { Modal, card, errorBox, inputStyle, labelStyle, primaryButton, secondaryButton, subText, tdStyle, thStyle } from "../contratos/comun";

/** Tabla paginada con buscador, alta, edición y activar/desactivar. */
export function Catalogo({ editable, textos: t, api }: { editable: boolean; textos: TextosCatalogo; api: ApiCatalogo }) {
  const [cargos, setCargos] = useState<ElementoCatalogo[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [busqueda, setBusqueda] = useState("");
  const [editando, setEditando] = useState<ElementoCatalogo | "nuevo" | null>(null);

  const cargar = useCallback(() => {
    api.listar().then(setCargos).catch((e) => setError(e instanceof Error ? e.message : `No se pudieron cargar los ${t.plural}`))
      .finally(() => setCargando(false));
  }, [api, t.plural]);
  useEffect(() => { cargar(); }, [cargar]);

  const filas = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return q ? cargos.filter((c) => c.nombre.toLowerCase().includes(q) || (c.descripcion ?? "").toLowerCase().includes(q)) : cargos;
  }, [cargos, busqueda]);
  const pag = usePaginacion(filas, busqueda);

  async function alternar(c: ElementoCatalogo) {
    setError(null);
    try {
      const n = await api.alternar(c.id);
      setCargos((l) => l.map((x) => (x.id === n.id ? n : x)));
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo cambiar el estado");
    }
  }

  return (
    <div>
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "center", marginBottom: 14 }}>
        <div style={{ position: "relative", flex: "1 1 260px", maxWidth: 380 }}>
          <Search size={15} aria-hidden style={{ position: "absolute", left: 12, top: "50%", transform: "translateY(-50%)", color: "var(--color-gray)" }} />
          <input aria-label={`Buscar ${t.singular}`} value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder={`Buscar ${t.singular}…`} style={{ ...inputStyle, paddingLeft: 34 }} />
        </div>
        <span style={{ ...subText, fontSize: 12 }}>{t.ayuda}</span>
        {editable && (
          <button onClick={() => setEditando("nuevo")} style={{ ...primaryButton, marginLeft: "auto" }}><Plus size={16} aria-hidden /> {t.nuevo}</button>
        )}
      </div>

      {error && <div role="alert" style={{ ...errorBox, marginBottom: 12 }}>{error}</div>}

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {[t.columna, "Descripción", "Trabajadores", "Estado", ""].map((h) => (
                <th key={h || "acciones"} style={h === "Trabajadores" ? { ...thStyle, textAlign: "right" } : thStyle}>{h}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((c) => (
              <tr key={c.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)", opacity: c.activo ? 1 : 0.6 }}>
                <td style={{ ...tdStyle, fontWeight: 600 }}>{c.nombre}</td>
                <td style={tdStyle}>{c.descripcion ?? <span style={{ color: "var(--color-gray)" }}>—</span>}</td>
                <td style={{ ...tdStyle, textAlign: "right", fontVariantNumeric: "tabular-nums" }}>{c.trabajadores}</td>
                <td style={tdStyle}>
                  <span style={{ fontSize: 11, fontWeight: 700, padding: "3px 8px", borderRadius: 999,
                    backgroundColor: c.activo ? "rgba(26,107,60,0.1)" : "rgba(176,160,144,0.18)", color: c.activo ? "var(--color-green)" : "var(--color-gray)" }}>
                    {c.activo ? "Activo" : "Inactivo"}
                  </span>
                </td>
                <td style={{ ...tdStyle, whiteSpace: "nowrap", textAlign: "right" }}>
                  {editable && (
                    <div style={{ display: "inline-flex", gap: 6 }}>
                      <button onClick={() => setEditando(c)} aria-label={`Editar ${c.nombre}`} title="Editar" style={botonIcono}><Pencil size={15} /></button>
                      <button onClick={() => alternar(c)} aria-label={`${c.activo ? "Desactivar" : "Activar"} ${c.nombre}`}
                        title={c.activo ? "Desactivar" : "Activar"} style={{ ...botonIcono, color: c.activo ? "var(--color-primary)" : "var(--color-green)" }}>
                        <Power size={15} />
                      </button>
                    </div>
                  )}
                </td>
              </tr>
            ))}
            {filas.length === 0 && (
              <tr><td colSpan={5} style={{ padding: 36, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
                {cargando ? "Cargando…" : busqueda ? "Nada coincide con la búsqueda." : `Aún no hay ${t.plural} registrados.`}
              </td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta={t.plural} />
      </div>

      {editando && (
        <CatalogoModal
          textos={t}
          api={api}
          cargo={editando === "nuevo" ? null : editando}
          onClose={() => setEditando(null)}
          onGuardado={(n) => {
            setCargos((l) => (l.some((x) => x.id === n.id) ? l.map((x) => (x.id === n.id ? n : x)) : [...l, n].sort((a, b) => a.nombre.localeCompare(b.nombre, "es"))));
            setEditando(null);
          }}
        />
      )}
    </div>
  );
}

const botonIcono: React.CSSProperties = {
  width: 32, height: 32, display: "flex", alignItems: "center", justifyContent: "center", borderRadius: 8,
  border: "1px solid var(--color-beige)", background: "#FFF", cursor: "pointer", color: "var(--color-dark-brown)",
};

function CatalogoModal({ textos: t, api, cargo, onClose, onGuardado }: {
  textos: TextosCatalogo; api: ApiCatalogo; cargo: ElementoCatalogo | null; onClose: () => void; onGuardado: (c: ElementoCatalogo) => void;
}) {
  const [nombre, setNombre] = useState(cargo?.nombre ?? "");
  const [descripcion, setDescripcion] = useState(cargo?.descripcion ?? "");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!nombre.trim()) return setError(`El nombre del ${t.singular} es obligatorio.`);
    setGuardando(true);
    setError(null);
    try {
      const datos = { nombre: nombre.trim(), descripcion: descripcion.trim() || undefined };
      onGuardado(cargo ? await api.actualizar(cargo.id, datos) : await api.crear(datos));
    } catch (err) {
      setError(err instanceof Error ? err.message : `No se pudo guardar el ${t.singular}`);
      setGuardando(false);
    }
  }

  return (
    <Modal title={cargo ? `Editar ${t.singular}` : t.nuevo} subtitle={cargo ? `${cargo.trabajadores} trabajador(es) con este ${t.singular}` : undefined} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div>
          <label htmlFor="cargo-nombre" style={labelStyle}>Nombre *</label>
          <input id="cargo-nombre" autoFocus value={nombre} onChange={(e) => setNombre(e.target.value)} maxLength={100} required placeholder={t.ejemplo} style={inputStyle} />
        </div>
        <div>
          <label htmlFor="cargo-desc" style={labelStyle}>Descripción</label>
          <textarea id="cargo-desc" value={descripcion} onChange={(e) => setDescripcion(e.target.value)} maxLength={255} rows={3} placeholder="Opcional" style={{ ...inputStyle, resize: "vertical" }} />
        </div>
        {error && <div role="alert" style={errorBox}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...primaryButton, opacity: guardando ? 0.6 : 1 }}>{guardando ? "Guardando…" : "Guardar"}</button>
        </div>
      </form>
    </Modal>
  );
}
