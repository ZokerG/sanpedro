"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, Search } from "lucide-react";
import { actualizarCargo, cambiarActivoCargo, crearCargo, fetchCargos, type CargoDTO } from "@/lib/api";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { Modal, card, errorBox, inputStyle, labelStyle, primaryButton, secondaryButton, subText, tdStyle, thStyle } from "../contratos/comun";

export function Cargos({ editable }: { editable: boolean }) {
  const [cargos, setCargos] = useState<CargoDTO[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [busqueda, setBusqueda] = useState("");
  const [editando, setEditando] = useState<CargoDTO | "nuevo" | null>(null);

  const cargar = useCallback(() => {
    fetchCargos().then(setCargos).catch((e) => setError(e instanceof Error ? e.message : "No se pudieron cargar los cargos"))
      .finally(() => setCargando(false));
  }, []);
  useEffect(() => { cargar(); }, [cargar]);

  const filas = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return q ? cargos.filter((c) => c.nombre.toLowerCase().includes(q) || (c.descripcion ?? "").toLowerCase().includes(q)) : cargos;
  }, [cargos, busqueda]);
  const pag = usePaginacion(filas, busqueda);

  async function alternar(c: CargoDTO) {
    setError(null);
    try {
      const n = await cambiarActivoCargo(c.id);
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
          <input aria-label="Buscar cargo" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Buscar cargo…" style={{ ...inputStyle, paddingLeft: 34 }} />
        </div>
        <span style={{ ...subText, fontSize: 12 }}>Los cargos se asignan a los trabajadores. Desactivar uno no se lo quita a quien ya lo tiene.</span>
        {editable && (
          <button onClick={() => setEditando("nuevo")} style={{ ...primaryButton, marginLeft: "auto" }}><Plus size={16} aria-hidden /> Nuevo cargo</button>
        )}
      </div>

      {error && <div role="alert" style={{ ...errorBox, marginBottom: 12 }}>{error}</div>}

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Cargo", "Descripción", "Trabajadores", "Estado", ""].map((h) => (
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
                {cargando ? "Cargando…" : busqueda ? "Ningún cargo coincide con la búsqueda." : "Aún no hay cargos registrados."}
              </td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="cargos" />
      </div>

      {editando && (
        <CargoModal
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

function CargoModal({ cargo, onClose, onGuardado }: { cargo: CargoDTO | null; onClose: () => void; onGuardado: (c: CargoDTO) => void }) {
  const [nombre, setNombre] = useState(cargo?.nombre ?? "");
  const [descripcion, setDescripcion] = useState(cargo?.descripcion ?? "");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!nombre.trim()) return setError("El nombre del cargo es obligatorio.");
    setGuardando(true);
    setError(null);
    try {
      const datos = { nombre: nombre.trim(), descripcion: descripcion.trim() || undefined };
      onGuardado(cargo ? await actualizarCargo(cargo.id, datos) : await crearCargo(datos));
    } catch (err) {
      setError(err instanceof Error ? err.message : "No se pudo guardar el cargo");
      setGuardando(false);
    }
  }

  return (
    <Modal title={cargo ? "Editar cargo" : "Nuevo cargo"} subtitle={cargo ? `${cargo.trabajadores} trabajador(es) con este cargo` : undefined} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div>
          <label htmlFor="cargo-nombre" style={labelStyle}>Nombre *</label>
          <input id="cargo-nombre" autoFocus value={nombre} onChange={(e) => setNombre(e.target.value)} maxLength={100} required placeholder="Ej: Soldador, Coordinadora comercial" style={inputStyle} />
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
