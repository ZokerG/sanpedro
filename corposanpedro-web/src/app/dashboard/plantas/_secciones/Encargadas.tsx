"use client";

import { useEffect, useState, type FormEvent } from "react";
import { KeyRound, LogOut, Mail, Pencil, Plus, Power, UserCog, UserPlus } from "lucide-react";
import {
  actualizarEncargado, asignarPasswordEncargado, crearEncargado, fetchEncargados, toggleEncargado,
  type EncargadoDTO, type PlantaDTO,
} from "@/lib/api";
import s from "../../_componentes/ui.module.css";
import { AccionesForm, Campo, CampoClave, Confirmar, Drawer, ErrorBox, Esqueleto, Vacio, cx, iniciales, mensaje } from "../../_componentes/ui";

export function Encargadas({ planta, plantas, encargadas, onCambio }: {
  planta: PlantaDTO;
  plantas: PlantaDTO[];
  /** Encargadas de esta planta, activas e inactivas. */
  encargadas: EncargadoDTO[];
  onCambio: (mensaje: string) => Promise<void>;
}) {
  const [editando, setEditando] = useState<EncargadoDTO | "nueva" | null>(null);
  const [clave, setClave] = useState<EncargadoDTO | null>(null);
  const [asignando, setAsignando] = useState(false);
  const [desactivar, setDesactivar] = useState<EncargadoDTO | null>(null);
  const [quitar, setQuitar] = useState<EncargadoDTO | null>(null);
  const [error, setError] = useState<string | null>(null);

  const ordenadas = [...encargadas].sort((a, b) => Number(b.activo) - Number(a.activo) || a.nombre.localeCompare(b.nombre, "es"));

  async function activar(u: EncargadoDTO) {
    setError(null);
    try { await toggleEncargado(u.id); await onCambio("Encargada activada"); } catch (e) { setError(mensaje(e, "No se pudo activar.")); }
  }

  const acciones = (
    <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
      <button className={cx(s.btn, s.btnSm)} onClick={() => setAsignando(true)}><UserPlus size={15} aria-hidden /> Asignar existente</button>
      <button className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={() => setEditando("nueva")}><Plus size={15} aria-hidden /> Nueva encargada</button>
    </div>
  );

  return (
    <div className={s.card}>
      <div className={s.cardHeader}>
        <div>
          <div className={s.cardTitle}><span className={s.cardTitleIcon}><UserCog size={17} aria-hidden /></span> Encargadas</div>
          <div className={s.cardSubtitle}>Ingresan a la app con su correo y contraseña, y registran con foto la entrada y salida del personal de la planta.</div>
        </div>
        {encargadas.length > 0 && acciones}
      </div>
      <div className={s.cardBody} style={{ paddingTop: 4, paddingBottom: 4 }}>
        {error && <div style={{ margin: "12px 0" }}><ErrorBox>{error}</ErrorBox></div>}
        {encargadas.length === 0 ? (
          <Vacio
            icono={<UserCog size={22} />}
            titulo="Esta planta no tiene encargada"
            texto="Sin encargada nadie puede registrar la asistencia de esta planta en la app. Crea una cuenta nueva o asigna una encargada de otra planta."
            accion={acciones}
          />
        ) : (
          <div className={s.list}>
            {ordenadas.map((u) => {
              const otras = u.plantas.filter((p) => p.id !== planta.id);
              return (
                <div key={u.id} className={s.listItem} style={{ opacity: u.activo ? 1 : 0.7 }}>
                  <span className={s.avatar} aria-hidden>{iniciales(`${u.nombre} ${u.apellido}`)}</span>
                  <div className={s.listMain}>
                    <div className={s.listTitle} style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                      {u.nombre} {u.apellido}
                      <span className={cx(s.badge, u.activo ? s.badgeOk : s.badgeMuted)}>{u.activo ? "Activa" : "Inactiva"}</span>
                    </div>
                    <div className={s.listSub} style={{ display: "flex", alignItems: "center", gap: 6 }}><Mail size={13} aria-hidden /> {u.email}</div>
                    {otras.length > 0 && (
                      <div style={{ display: "flex", gap: 6, flexWrap: "wrap", marginTop: 6, alignItems: "center" }}>
                        <span className={s.listSub} style={{ fontSize: 12, marginTop: 0 }}>También en:</span>
                        {otras.map((p) => <span key={p.id} className={cx(s.badge, s.badgeMuted)}>{p.nombre}</span>)}
                      </div>
                    )}
                  </div>
                  <div style={{ display: "flex", gap: 2, flexShrink: 0 }}>
                    <button className={s.iconBtn} onClick={() => setEditando(u)} aria-label={`Editar a ${u.nombre}`} title="Editar"><Pencil size={15} aria-hidden /></button>
                    <button className={s.iconBtn} onClick={() => setClave(u)} aria-label={`Cambiar la contraseña de ${u.nombre}`} title="Cambiar contraseña"><KeyRound size={15} aria-hidden /></button>
                    {otras.length > 0 && (
                      <button className={s.iconBtn} onClick={() => setQuitar(u)} aria-label={`Quitar a ${u.nombre} de ${planta.nombre}`} title="Quitar de esta planta"><LogOut size={15} aria-hidden /></button>
                    )}
                    <button
                      className={cx(s.iconBtn, u.activo && s.iconBtnDanger)}
                      onClick={() => (u.activo ? setDesactivar(u) : activar(u))}
                      aria-label={`${u.activo ? "Desactivar" : "Activar"} a ${u.nombre}`}
                      title={u.activo ? "Desactivar" : "Activar"}
                    >
                      <Power size={15} aria-hidden />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {editando && (
        <EncargadaDrawer
          encargada={editando === "nueva" ? null : editando}
          planta={planta}
          plantas={plantas}
          onClose={() => setEditando(null)}
          onGuardada={async (nueva) => { setEditando(null); await onCambio(nueva ? "Encargada creada" : "Cambios guardados"); }}
        />
      )}
      {clave && <ClaveDrawer encargada={clave} onClose={() => setClave(null)} />}
      {asignando && (
        <AsignarDrawer
          planta={planta}
          onClose={() => setAsignando(false)}
          onAsignada={async () => { setAsignando(false); await onCambio("Encargada asignada a la planta"); }}
        />
      )}
      {desactivar && (
        <Confirmar
          titulo={`¿Desactivar a ${desactivar.nombre} ${desactivar.apellido}?`}
          texto="No podrá ingresar a la app mientras esté inactiva, en ninguna de sus plantas. Puedes activarla de nuevo cuando quieras."
          etiqueta="Desactivar"
          peligro
          onConfirmar={async () => { await toggleEncargado(desactivar.id); setDesactivar(null); await onCambio("Encargada desactivada"); }}
          onCancelar={() => setDesactivar(null)}
        />
      )}
      {quitar && (
        <Confirmar
          titulo={`¿Quitar a ${quitar.nombre} de ${planta.nombre}?`}
          texto={`Seguirá a cargo de ${quitar.plantas.filter((p) => p.id !== planta.id).map((p) => p.nombre).join(", ")}.`}
          etiqueta="Quitar de esta planta"
          onConfirmar={async () => {
            await actualizarEncargado(quitar.id, {
              nombre: quitar.nombre, apellido: quitar.apellido, email: quitar.email,
              plantaIds: quitar.plantas.map((p) => p.id).filter((id) => id !== planta.id),
            });
            setQuitar(null);
            await onCambio("Encargada quitada de la planta");
          }}
          onCancelar={() => setQuitar(null)}
        />
      )}
    </div>
  );
}

// ─── Formularios ────────────────────────────────────────────────────────────

function EncargadaDrawer({ encargada, planta, plantas, onClose, onGuardada }: {
  encargada: EncargadoDTO | null;
  planta: PlantaDTO;
  plantas: PlantaDTO[];
  onClose: () => void;
  onGuardada: (nueva: boolean) => void;
}) {
  const [nombre, setNombre] = useState(encargada?.nombre ?? "");
  const [apellido, setApellido] = useState(encargada?.apellido ?? "");
  const [email, setEmail] = useState(encargada?.email ?? "");
  const [plantaIds, setPlantaIds] = useState<number[]>(encargada ? encargada.plantas.map((p) => p.id) : [planta.id]);
  const [password, setPassword] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (plantaIds.length === 0) return setError("Asígnale al menos una planta.");
    if (!encargada && password.length < 8) return setError("La contraseña debe tener al menos 8 caracteres.");
    setGuardando(true);
    setError(null);
    const datos = { nombre: nombre.trim(), apellido: apellido.trim(), email: email.trim(), plantaIds };
    try {
      if (encargada) await actualizarEncargado(encargada.id, datos);
      else await crearEncargado({ ...datos, password });
      onGuardada(!encargada);
    } catch (err) {
      setError(mensaje(err, "No se pudo guardar."));
      setGuardando(false);
    }
  }

  const elegibles = plantas.filter((p) => p.activa || plantaIds.includes(p.id));

  return (
    <Drawer
      titulo={encargada ? "Editar encargada" : "Nueva encargada"}
      subtitulo={encargada ? `${encargada.nombre} ${encargada.apellido}` : `Tendrá a cargo ${planta.nombre}`}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta={encargada ? "Guardar cambios" : "Crear encargada"} />}
    >
      <div className={s.row}>
        <Campo label="Nombre" requerido htmlFor="en-nombre">
          <input id="en-nombre" className={s.input} value={nombre} onChange={(e) => setNombre(e.target.value)} required maxLength={100} autoComplete="off" />
        </Campo>
        <Campo label="Apellido" requerido htmlFor="en-apellido">
          <input id="en-apellido" className={s.input} value={apellido} onChange={(e) => setApellido(e.target.value)} required maxLength={100} autoComplete="off" />
        </Campo>
      </div>
      <Campo label="Correo" requerido htmlFor="en-email" ayuda="Lo usa para ingresar a la app.">
        <input id="en-email" className={s.input} type="email" value={email} onChange={(e) => setEmail(e.target.value)} required maxLength={150} autoComplete="off" />
      </Campo>
      {!encargada && (
        <CampoClave id="en-clave" label="Contraseña" valor={password} onChange={setPassword} ayuda="Mínimo 8 caracteres. Compártela con ella por un medio seguro." />
      )}
      <fieldset style={{ border: "none", padding: 0, margin: 0 }}>
        <legend className={s.label}>Plantas a cargo<span className={s.req} aria-hidden>*</span></legend>
        <div style={{ border: "1px solid var(--line)", borderRadius: 10, padding: 4, maxHeight: 220, overflowY: "auto" }}>
          {elegibles.map((p) => (
            <label key={p.id} className={s.checkRow}>
              <input
                type="checkbox"
                checked={plantaIds.includes(p.id)}
                onChange={(e) => setPlantaIds((ids) => (e.target.checked ? [...ids, p.id] : ids.filter((id) => id !== p.id)))}
              />
              {p.nombre}
              {!p.activa && <span className={cx(s.badge, s.badgeMuted)}>Inactiva</span>}
            </label>
          ))}
        </div>
        <p className={s.help}>Si tiene varias, en la app elige en cuál está trabajando.</p>
      </fieldset>
      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}

function ClaveDrawer({ encargada, onClose }: { encargada: EncargadoDTO; onClose: () => void }) {
  const [password, setPassword] = useState("");
  const [confirmar, setConfirmar] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [listo, setListo] = useState(false);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (password.length < 8) return setError("La contraseña debe tener al menos 8 caracteres.");
    if (password !== confirmar) return setError("Las contraseñas no coinciden.");
    setGuardando(true);
    setError(null);
    try {
      await asignarPasswordEncargado(encargada.id, password);
      setListo(true);
    } catch (err) {
      setError(mensaje(err, "No se pudo cambiar la contraseña."));
    } finally {
      setGuardando(false);
    }
  }

  const nombre = `${encargada.nombre} ${encargada.apellido}`;

  if (listo) {
    return (
      <Drawer
        titulo="Contraseña actualizada"
        subtitulo={nombre}
        onClose={onClose}
        acciones={<button type="button" className={cx(s.btn, s.btnPrimary)} onClick={onClose}>Listo</button>}
      >
        <div className={cx(s.alert, s.alertOk)}>
          La nueva contraseña ya funciona en la app. Compártela con {encargada.nombre} por un medio seguro.
        </div>
      </Drawer>
    );
  }

  return (
    <Drawer
      titulo="Cambiar contraseña"
      subtitulo={`${nombre} · ${encargada.email}`}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta="Guardar contraseña" />}
    >
      <CampoClave id="cl-nueva" label="Nueva contraseña" valor={password} onChange={setPassword} ayuda="Mínimo 8 caracteres." />
      <CampoClave id="cl-conf" label="Confirmar contraseña" valor={confirmar} onChange={setConfirmar} />
      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}

/** Suma a esta planta una encargada que ya existe (sin crear otra cuenta). */
function AsignarDrawer({ planta, onClose, onAsignada }: { planta: PlantaDTO; onClose: () => void; onAsignada: () => void }) {
  const [candidatas, setCandidatas] = useState<EncargadoDTO[] | null>(null);
  const [elegida, setElegida] = useState<number | "">("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchEncargados()
      .then((todas) => setCandidatas(todas.filter((u) => u.activo && !u.plantas.some((p) => p.id === planta.id))))
      .catch((e) => { setError(mensaje(e, "No se pudieron cargar las encargadas.")); setCandidatas([]); });
  }, [planta.id]);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    const u = candidatas?.find((c) => c.id === elegida);
    if (!u) return setError("Elige una encargada.");
    setGuardando(true);
    setError(null);
    try {
      await actualizarEncargado(u.id, {
        nombre: u.nombre, apellido: u.apellido, email: u.email,
        plantaIds: [...u.plantas.map((p) => p.id), planta.id],
      });
      onAsignada();
    } catch (err) {
      setError(mensaje(err, "No se pudo asignar."));
      setGuardando(false);
    }
  }

  const u = candidatas?.find((c) => c.id === elegida);

  return (
    <Drawer
      titulo="Asignar encargada existente"
      subtitulo={`A ${planta.nombre}`}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta="Asignar" deshabilitado={!elegida} />}
    >
      {candidatas === null ? <Esqueleto filas={1} alto={40} /> : candidatas.length === 0 ? (
        <div className={cx(s.alert, s.alertInfo)}>No hay otras encargadas activas para asignar. Crea una nueva desde “Nueva encargada”.</div>
      ) : (
        <Campo label="Encargada" requerido htmlFor="as-enc" ayuda="Conserva sus otras plantas; en la app elegirá en cuál está trabajando.">
          <select id="as-enc" className={s.input} value={elegida} onChange={(e) => setElegida(e.target.value ? Number(e.target.value) : "")} required>
            <option value="">Elige una encargada</option>
            {candidatas.map((c) => <option key={c.id} value={c.id}>{c.nombre} {c.apellido} · {c.email}</option>)}
          </select>
        </Campo>
      )}
      {u && u.plantas.length > 0 && (
        <p className={s.help} style={{ marginTop: 0 }}>Actualmente a cargo de: {u.plantas.map((p) => p.nombre).join(", ")}.</p>
      )}
      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}
