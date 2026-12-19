"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, Search, ShieldCheck } from "lucide-react";
import {
  MODULOS, actualizarPerfilAcceso, asignarPerfilAcceso, cambiarActivoPerfilAcceso, crearPerfilAcceso,
  fetchPerfilesAcceso, fetchPersonasAcceso, type ModuloPanel, type PerfilAccesoDTO, type PersonaAccesoDTO,
} from "@/lib/api";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { Modal, card, errorBox, inputStyle, labelStyle, primaryButton, secondaryButton, subText, tdStyle, thStyle } from "../contratos/comun";

const textoModulo = (m: ModuloPanel) => MODULOS.find((x) => x.valor === m)?.texto ?? m;

/** Perfiles de acceso (qué módulos ve cada uno) y a quién se asignan. Solo el super administrador entra aquí. */
export function Permisos() {
  const [perfiles, setPerfiles] = useState<PerfilAccesoDTO[]>([]);
  const [personas, setPersonas] = useState<PersonaAccesoDTO[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [editando, setEditando] = useState<PerfilAccesoDTO | "nuevo" | null>(null);

  const cargar = useCallback(() => {
    Promise.all([fetchPerfilesAcceso(), fetchPersonasAcceso()])
      .then(([pf, ps]) => { setPerfiles(pf); setPersonas(ps); })
      .catch((e) => setError(e instanceof Error ? e.message : "No se pudieron cargar los permisos"))
      .finally(() => setCargando(false));
  }, []);
  useEffect(() => { cargar(); }, [cargar]);

  async function alternar(p: PerfilAccesoDTO) {
    setError(null);
    try {
      const n = await cambiarActivoPerfilAcceso(p.id);
      setPerfiles((l) => l.map((x) => (x.id === n.id ? n : x)));
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo cambiar el estado");
    }
  }

  async function asignar(persona: PersonaAccesoDTO, perfilId: number | null) {
    setError(null);
    try {
      const n = await asignarPerfilAcceso(persona.personalId, perfilId);
      setPersonas((l) => l.map((x) => (x.personalId === n.personalId ? n : x)));
      setPerfiles(await fetchPerfilesAcceso()); // actualiza el conteo de personas por perfil
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo asignar el perfil");
    }
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 28 }}>
      {error && <div role="alert" style={errorBox}>{error}</div>}

      <section aria-labelledby="titulo-perfiles">
        <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginBottom: 12 }}>
          <div>
            <h2 id="titulo-perfiles" style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>Perfiles de acceso</h2>
            <p style={{ ...subText, fontSize: 12 }}>Cada perfil define qué módulos aparecen en la barra lateral. Resumen lo ven todos.</p>
          </div>
          <button onClick={() => setEditando("nuevo")} style={{ ...primaryButton, marginLeft: "auto" }}><Plus size={16} aria-hidden /> Nuevo perfil</button>
        </div>
        <TablaPerfiles perfiles={perfiles} cargando={cargando} onEditar={setEditando} onAlternar={alternar} />
      </section>

      <section aria-labelledby="titulo-personas">
        <div style={{ marginBottom: 12 }}>
          <h2 id="titulo-personas" style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>Personas con acceso al panel</h2>
          <p style={{ ...subText, fontSize: 12 }}>Asigna un perfil a quien deba entrar al panel. Sin perfil, la persona no puede iniciar sesión en el panel. Los cambios aplican de inmediato.</p>
        </div>
        <TablaPersonas personas={personas} perfiles={perfiles} cargando={cargando} onAsignar={asignar} />
      </section>

      {editando && (
        <PerfilModal
          perfil={editando === "nuevo" ? null : editando}
          onClose={() => setEditando(null)}
          onGuardado={(n) => {
            setPerfiles((l) => (l.some((x) => x.id === n.id) ? l.map((x) => (x.id === n.id ? n : x)) : [...l, n].sort((a, b) => a.nombre.localeCompare(b.nombre, "es"))));
            setPersonas((l) => l.map((x) => (x.perfilId === n.id ? { ...x, perfilNombre: n.nombre } : x)));
            setEditando(null);
          }}
        />
      )}
    </div>
  );
}

function TablaPerfiles({ perfiles, cargando, onEditar, onAlternar }: {
  perfiles: PerfilAccesoDTO[]; cargando: boolean; onEditar: (p: PerfilAccesoDTO) => void; onAlternar: (p: PerfilAccesoDTO) => void;
}) {
  const pag = usePaginacion(perfiles, "");
  return (
    <div style={{ ...card, overflowX: "auto" }}>
      <table style={{ width: "100%", borderCollapse: "collapse" }}>
        <thead>
          <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
            {["Perfil", "Módulos", "Personas", "Estado", ""].map((h) => (
              <th key={h || "acciones"} style={h === "Personas" ? { ...thStyle, textAlign: "right" } : thStyle}>{h}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {pag.visibles.map((p) => (
            <tr key={p.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)", opacity: p.activo ? 1 : 0.6 }}>
              <td style={tdStyle}>
                <div style={{ fontWeight: 600 }}>{p.nombre}</div>
                {p.descripcion && <div style={{ ...subText, fontSize: 12 }}>{p.descripcion}</div>}
              </td>
              <td style={tdStyle}>
                <div style={{ display: "flex", flexWrap: "wrap", gap: 4 }}>
                  {p.modulos.map((m) => (
                    <span key={m} style={{ fontSize: 11, fontWeight: 600, padding: "2px 8px", borderRadius: 999, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-dark-brown)" }}>
                      {textoModulo(m)}
                    </span>
                  ))}
                </div>
              </td>
              <td style={{ ...tdStyle, textAlign: "right", fontVariantNumeric: "tabular-nums" }}>{p.personas}</td>
              <td style={tdStyle}>
                <span style={{ fontSize: 11, fontWeight: 700, padding: "3px 8px", borderRadius: 999,
                  backgroundColor: p.activo ? "rgba(26,107,60,0.1)" : "rgba(176,160,144,0.18)", color: p.activo ? "var(--color-green)" : "var(--color-gray)" }}>
                  {p.activo ? "Activo" : "Inactivo"}
                </span>
              </td>
              <td style={{ ...tdStyle, whiteSpace: "nowrap", textAlign: "right" }}>
                <div style={{ display: "inline-flex", gap: 6 }}>
                  <button onClick={() => onEditar(p)} aria-label={`Editar ${p.nombre}`} title="Editar" style={botonIcono}><Pencil size={15} /></button>
                  <button onClick={() => onAlternar(p)} aria-label={`${p.activo ? "Desactivar" : "Activar"} ${p.nombre}`}
                    title={p.activo ? "Desactivar (quienes lo tienen pierden el acceso al panel)" : "Activar"}
                    style={{ ...botonIcono, color: p.activo ? "var(--color-primary)" : "var(--color-green)" }}>
                    <Power size={15} />
                  </button>
                </div>
              </td>
            </tr>
          ))}
          {perfiles.length === 0 && (
            <tr><td colSpan={5} style={{ padding: 36, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
              {cargando ? "Cargando…" : "Aún no hay perfiles. Crea uno, por ejemplo \"Gerente\" con Finanzas, Asistencia y Trabajadores."}
            </td></tr>
          )}
        </tbody>
      </table>
      <Paginacion p={pag} etiqueta="perfiles" />
    </div>
  );
}

function TablaPersonas({ personas, perfiles, cargando, onAsignar }: {
  personas: PersonaAccesoDTO[]; perfiles: PerfilAccesoDTO[]; cargando: boolean;
  onAsignar: (p: PersonaAccesoDTO, perfilId: number | null) => void;
}) {
  const [busqueda, setBusqueda] = useState("");
  const [soloConAcceso, setSoloConAcceso] = useState(false);
  const filas = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return personas
      .filter((p) => !soloConAcceso || p.superAdmin || p.perfilId !== null)
      .filter((p) => !q || p.nombre.toLowerCase().includes(q) || (p.cargo ?? "").toLowerCase().includes(q) || (p.perfilNombre ?? "").toLowerCase().includes(q));
  }, [personas, busqueda, soloConAcceso]);
  const pag = usePaginacion(filas, `${busqueda}|${soloConAcceso}`);
  const activos = perfiles.filter((p) => p.activo);

  return (
    <div>
      <div style={{ display: "flex", gap: 12, flexWrap: "wrap", alignItems: "center", marginBottom: 12 }}>
        <div style={{ position: "relative", flex: "1 1 260px", maxWidth: 380 }}>
          <Search size={15} aria-hidden style={{ position: "absolute", left: 12, top: "50%", transform: "translateY(-50%)", color: "var(--color-gray)" }} />
          <input aria-label="Buscar persona" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Buscar por nombre, cargo o perfil…" style={{ ...inputStyle, paddingLeft: 34 }} />
        </div>
        <label style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 13, color: "var(--color-dark-brown)", cursor: "pointer" }}>
          <input type="checkbox" checked={soloConAcceso} onChange={(e) => setSoloConAcceso(e.target.checked)} /> Solo quienes tienen acceso
        </label>
      </div>
      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Persona", "Cargo", "Perfil de acceso"].map((h) => <th key={h} style={thStyle}>{h}</th>)}
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((p) => {
              const perfilInactivo = p.perfilId !== null && !activos.some((x) => x.id === p.perfilId);
              return (
                <tr key={p.personalId} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                  <td style={tdStyle}>
                    <div style={{ fontWeight: 600 }}>{p.nombre}</div>
                    {!p.usuarioActivo && <div style={{ fontSize: 12, color: "var(--color-primary)" }}>Usuario desactivado</div>}
                  </td>
                  <td style={tdStyle}>{p.cargo ?? <span style={{ color: "var(--color-gray)" }}>—</span>}</td>
                  <td style={{ ...tdStyle, minWidth: 220 }}>
                    {p.superAdmin ? (
                      <span style={{ display: "inline-flex", alignItems: "center", gap: 6, fontSize: 13, fontWeight: 600, color: "var(--color-green)" }}>
                        <ShieldCheck size={15} aria-hidden /> Super administrador (todo)
                      </span>
                    ) : (
                      <select
                        aria-label={`Perfil de acceso de ${p.nombre}`}
                        value={p.perfilId ?? ""}
                        onChange={(e) => onAsignar(p, e.target.value ? Number(e.target.value) : null)}
                        style={{ ...inputStyle, padding: "6px 10px" }}
                      >
                        <option value="">Sin acceso al panel</option>
                        {perfilInactivo && <option value={p.perfilId!}>{p.perfilNombre} (inactivo)</option>}
                        {activos.map((x) => <option key={x.id} value={x.id}>{x.nombre}</option>)}
                      </select>
                    )}
                  </td>
                </tr>
              );
            })}
            {filas.length === 0 && (
              <tr><td colSpan={3} style={{ padding: 36, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
                {cargando ? "Cargando…" : busqueda || soloConAcceso ? "Nadie coincide con el filtro." : "No hay trabajadores con usuario."}
              </td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="personas" />
      </div>
    </div>
  );
}

const botonIcono: React.CSSProperties = {
  width: 32, height: 32, display: "flex", alignItems: "center", justifyContent: "center", borderRadius: 8,
  border: "1px solid var(--color-beige)", background: "#FFF", cursor: "pointer", color: "var(--color-dark-brown)",
};

function PerfilModal({ perfil, onClose, onGuardado }: { perfil: PerfilAccesoDTO | null; onClose: () => void; onGuardado: (p: PerfilAccesoDTO) => void }) {
  const [nombre, setNombre] = useState(perfil?.nombre ?? "");
  const [descripcion, setDescripcion] = useState(perfil?.descripcion ?? "");
  const [modulos, setModulos] = useState<Set<ModuloPanel>>(new Set(perfil?.modulos ?? []));
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function alternar(m: ModuloPanel) {
    setModulos((s) => { const n = new Set(s); if (n.has(m)) n.delete(m); else n.add(m); return n; });
  }

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!nombre.trim()) return setError("El nombre del perfil es obligatorio.");
    if (modulos.size === 0) return setError("Elige al menos un módulo.");
    setGuardando(true);
    setError(null);
    try {
      const datos = { nombre: nombre.trim(), descripcion: descripcion.trim() || undefined, modulos: MODULOS.map((m) => m.valor).filter((m) => modulos.has(m)) };
      onGuardado(perfil ? await actualizarPerfilAcceso(perfil.id, datos) : await crearPerfilAcceso(datos));
    } catch (err) {
      setError(err instanceof Error ? err.message : "No se pudo guardar el perfil");
      setGuardando(false);
    }
  }

  return (
    <Modal title={perfil ? "Editar perfil" : "Nuevo perfil"} subtitle={perfil ? `${perfil.personas} persona(s) con este perfil` : undefined} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div>
          <label htmlFor="perfil-nombre" style={labelStyle}>Nombre *</label>
          <input id="perfil-nombre" autoFocus value={nombre} onChange={(e) => setNombre(e.target.value)} maxLength={100} required placeholder="Ej: Gerente, Contabilidad" style={inputStyle} />
        </div>
        <div>
          <label htmlFor="perfil-desc" style={labelStyle}>Descripción</label>
          <input id="perfil-desc" value={descripcion} onChange={(e) => setDescripcion(e.target.value)} maxLength={255} placeholder="Opcional" style={inputStyle} />
        </div>
        <fieldset style={{ border: "none", padding: 0, margin: 0 }}>
          <legend style={labelStyle}>Módulos que ve *</legend>
          <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(170px, 1fr))", gap: 8 }}>
            {MODULOS.map((m) => {
              const marcado = modulos.has(m.valor);
              return (
                <label key={m.valor} style={{
                  display: "flex", alignItems: "center", gap: 8, padding: "10px 12px", borderRadius: 10, cursor: "pointer", fontSize: 13,
                  border: `1px solid ${marcado ? "var(--color-primary)" : "var(--color-beige)"}`,
                  backgroundColor: marcado ? "rgba(192,57,43,0.06)" : "#FFF", color: "var(--color-dark-brown)", fontWeight: marcado ? 600 : 400,
                }}>
                  <input type="checkbox" checked={marcado} onChange={() => alternar(m.valor)} /> {m.texto}
                </label>
              );
            })}
          </div>
          <p style={{ ...subText, fontSize: 12, marginTop: 8 }}>
            Quien tenga el perfil ve estos módulos en la barra lateral y los usa completos. Configuración → Permisos es solo del super administrador.
          </p>
        </fieldset>
        {error && <div role="alert" style={errorBox}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...primaryButton, opacity: guardando ? 0.6 : 1 }}>{guardando ? "Guardando…" : "Guardar"}</button>
        </div>
      </form>
    </Modal>
  );
}
