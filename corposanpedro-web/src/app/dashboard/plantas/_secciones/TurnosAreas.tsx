"use client";

import { useEffect, useState, type FormEvent } from "react";
import { Check, Clock, Layers, Moon, Pencil, Plus, Power, X } from "lucide-react";
import {
  actualizarArea, actualizarTurno, crearArea, crearTurno, fetchAreas, fetchTurnos, toggleArea, toggleTurno,
  type AreaDTO, type DiaSemana, type PersonalResponse, type PlantaDTO, type TurnoDTO,
} from "@/lib/api";
import s from "../../_componentes/ui.module.css";
import {
  AccionesForm, Campo, Confirmar, DIAS, Drawer, ErrorBox, Esqueleto, LUN_A_SAB, Vacio, cx, hhmm, mensaje, plural, resumenDias,
} from "../../_componentes/ui";

export function TurnosAreas({ planta, trabajadores, avisar }: {
  planta: PlantaDTO;
  trabajadores: PersonalResponse[];
  avisar: (m: string) => void;
}) {
  return (
    <div className={s.stack}>
      <Turnos planta={planta} trabajadores={trabajadores} avisar={avisar} />
      <Areas planta={planta} trabajadores={trabajadores} avisar={avisar} />
    </div>
  );
}

// ─── Turnos ─────────────────────────────────────────────────────────────────

const minutos = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3, 5));

function duracion(inicio: string, fin: string): string {
  let d = minutos(fin) - minutos(inicio);
  if (d <= 0) d += 24 * 60;
  const h = Math.floor(d / 60);
  const m = d % 60;
  return m ? `${h} h ${m} min` : `${h} h`;
}

function Linea({ inicio, fin }: { inicio: string; fin: string }) {
  const a = (minutos(inicio) / 1440) * 100;
  const b = (minutos(fin) / 1440) * 100;
  const nocturno = b <= a;
  const tramo = (izq: number, der: number) => (
    <span className={cx(s.timelineFill, nocturno && s.timelineNight)} style={{ left: `${izq}%`, width: `${Math.max(der - izq, 0.8)}%` }} />
  );
  return (
    <div aria-hidden>
      <div className={s.timeline}>
        {nocturno ? <>{tramo(a, 100)}{tramo(0, b)}</> : tramo(a, b)}
      </div>
      <div className={s.timelineTicks}><span>0h</span><span>6h</span><span>12h</span><span>18h</span><span>24h</span></div>
    </div>
  );
}

function Turnos({ planta, trabajadores, avisar }: { planta: PlantaDTO; trabajadores: PersonalResponse[]; avisar: (m: string) => void }) {
  const [turnos, setTurnos] = useState<TurnoDTO[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editando, setEditando] = useState<TurnoDTO | "nuevo" | null>(null);
  const [desactivar, setDesactivar] = useState<TurnoDTO | null>(null);

  async function cargar() {
    try { setTurnos(await fetchTurnos(planta.id)); } catch (e) { setError(mensaje(e, "No se pudieron cargar los turnos.")); setTurnos([]); }
  }
  useEffect(() => { cargar(); }, [planta.id]); // eslint-disable-line react-hooks/exhaustive-deps

  const asignados = (id: number) => trabajadores.filter((t) => t.turnoId === id).length;

  async function alternar(t: TurnoDTO) {
    if (t.activo) return setDesactivar(t);
    setError(null);
    try { await toggleTurno(t.id); await cargar(); avisar("Turno activado"); } catch (e) { setError(mensaje(e, "No se pudo activar el turno.")); }
  }

  const ordenados = [...(turnos ?? [])].sort((a, b) => Number(b.activo) - Number(a.activo) || a.horaInicio.localeCompare(b.horaInicio));

  return (
    <div className={s.card}>
      <div className={s.cardHeader}>
        <div>
          <div className={s.cardTitle}><span className={s.cardTitleIcon}><Clock size={17} aria-hidden /></span> Turnos</div>
          <div className={s.cardSubtitle}>Opcionales. Con turno se calculan llegadas tarde y horas extra; sin turno solo se registran las horas.</div>
        </div>
        <button className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={() => setEditando("nuevo")}><Plus size={15} aria-hidden /> Nuevo turno</button>
      </div>
      <div className={s.cardBody}>
        {error && <div style={{ marginBottom: 12 }}><ErrorBox>{error}</ErrorBox></div>}
        {turnos === null ? <Esqueleto filas={2} alto={120} /> : turnos.length === 0 ? (
          <Vacio icono={<Clock size={22} />} titulo="Sin turnos" texto="Crea un turno si quieres controlar puntualidad y horas extra en esta planta." />
        ) : (
          <div className={s.shiftGrid}>
            {ordenados.map((t) => (
              <article key={t.id} className={cx(s.shiftCard, !t.activo && s.shiftCardInactive)} aria-label={`Turno ${t.nombre}`}>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 8 }}>
                  <div style={{ minWidth: 0 }}>
                    <div className={s.listTitle} style={{ display: "flex", alignItems: "center", gap: 6, flexWrap: "wrap" }}>
                      {t.nombre}
                      {t.nocturno && <span className={cx(s.badge, s.badgeInfo)}><Moon size={12} aria-hidden /> Nocturno</span>}
                      {!t.activo && <span className={cx(s.badge, s.badgeMuted)}>Inactivo</span>}
                    </div>
                    <div className={s.shiftHours} style={{ marginTop: 4, opacity: t.activo ? 1 : 0.6 }}>
                      {hhmm(t.horaInicio)} – {hhmm(t.horaFin)}
                    </div>
                  </div>
                  <div style={{ display: "flex", gap: 2 }}>
                    <button className={s.iconBtn} onClick={() => setEditando(t)} aria-label={`Editar turno ${t.nombre}`} title="Editar"><Pencil size={15} aria-hidden /></button>
                    <button className={cx(s.iconBtn, t.activo && s.iconBtnDanger)} onClick={() => alternar(t)} aria-label={`${t.activo ? "Desactivar" : "Activar"} turno ${t.nombre}`} title={t.activo ? "Desactivar" : "Activar"}>
                      <Power size={15} aria-hidden />
                    </button>
                  </div>
                </div>
                <Linea inicio={t.horaInicio} fin={t.horaFin} />
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
                  <div className={s.days} aria-label={`Días: ${resumenDias(t.diasLaborales)}`} role="img">
                    {DIAS.map((d) => (
                      <span key={d.value} className={cx(s.day, t.diasLaborales.includes(d.value) && s.dayOn)} title={d.largo}>{d.corto}</span>
                    ))}
                  </div>
                </div>
                <div className={s.listSub} style={{ fontSize: 12 }}>
                  {duracion(t.horaInicio, t.horaFin)} · tolerancia {t.toleranciaMinutos} min · {plural(asignados(t.id), "trabajador", "trabajadores")}
                </div>
              </article>
            ))}
          </div>
        )}
      </div>

      {editando && (
        <TurnoDrawer
          plantaId={planta.id}
          turno={editando === "nuevo" ? null : editando}
          onClose={() => setEditando(null)}
          onGuardado={async (nuevo) => { setEditando(null); await cargar(); avisar(nuevo ? "Turno creado" : "Turno actualizado"); }}
        />
      )}
      {desactivar && (
        <Confirmar
          titulo={`¿Desactivar el turno ${desactivar.nombre}?`}
          texto={
            asignados(desactivar.id) > 0
              ? `${plural(asignados(desactivar.id), "trabajador lo tiene", "trabajadores lo tienen")} asignado. Mientras esté inactivo se les registran las horas, pero sin calcular llegadas tarde, horas extra ni ausencias.`
              : "Puedes activarlo de nuevo cuando quieras."
          }
          etiqueta="Desactivar turno"
          peligro
          onConfirmar={async () => { await toggleTurno(desactivar.id); setDesactivar(null); await cargar(); avisar("Turno desactivado"); }}
          onCancelar={() => setDesactivar(null)}
        />
      )}
    </div>
  );
}

function TurnoDrawer({ plantaId, turno, onClose, onGuardado }: {
  plantaId: number;
  turno: TurnoDTO | null;
  onClose: () => void;
  onGuardado: (nuevo: boolean) => void;
}) {
  const [nombre, setNombre] = useState(turno?.nombre ?? "");
  const [inicio, setInicio] = useState(turno ? hhmm(turno.horaInicio) : "06:00");
  const [fin, setFin] = useState(turno ? hhmm(turno.horaFin) : "14:00");
  const [tolerancia, setTolerancia] = useState(String(turno?.toleranciaMinutos ?? 10));
  const [dias, setDias] = useState<DiaSemana[]>(turno?.diasLaborales ?? LUN_A_SAB);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const valido = /^\d{2}:\d{2}$/.test(inicio) && /^\d{2}:\d{2}$/.test(fin);
  const nocturno = valido && minutos(fin) < minutos(inicio);
  const presets: { label: string; dias: DiaSemana[] }[] = [
    { label: "Lun – Vie", dias: DIAS.slice(0, 5).map((d) => d.value) },
    { label: "Lun – Sáb", dias: LUN_A_SAB },
    { label: "Todos", dias: DIAS.map((d) => d.value) },
  ];

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!nombre.trim()) return setError("Escribe el nombre del turno.");
    if (inicio === fin) return setError("La hora de inicio y la de fin no pueden ser iguales.");
    if (dias.length === 0) return setError("Elige al menos un día laboral.");
    setGuardando(true);
    setError(null);
    try {
      const datos = {
        nombre: nombre.trim(),
        horaInicio: inicio,
        horaFin: fin,
        toleranciaMinutos: Math.max(0, Number(tolerancia) || 0),
        plantaId,
        diasLaborales: DIAS.map((d) => d.value).filter((d) => dias.includes(d)),
      };
      if (turno) await actualizarTurno(turno.id, datos); else await crearTurno(datos);
      onGuardado(!turno);
    } catch (err) {
      setError(mensaje(err, "No se pudo guardar el turno."));
      setGuardando(false);
    }
  }

  return (
    <Drawer
      titulo={turno ? "Editar turno" : "Nuevo turno"}
      subtitulo={turno?.nombre}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta={turno ? "Guardar cambios" : "Crear turno"} />}
    >
      <Campo label="Nombre" requerido htmlFor="tu-nombre">
        <input id="tu-nombre" className={s.input} value={nombre} onChange={(e) => setNombre(e.target.value)} required maxLength={100} placeholder="Ej: Turno mañana" />
      </Campo>
      <div className={s.row}>
        <Campo label="Empieza" requerido htmlFor="tu-ini">
          <input id="tu-ini" className={s.input} type="time" value={inicio} onChange={(e) => setInicio(e.target.value)} required />
        </Campo>
        <Campo label="Termina" requerido htmlFor="tu-fin">
          <input id="tu-fin" className={s.input} type="time" value={fin} onChange={(e) => setFin(e.target.value)} required />
        </Campo>
      </div>
      {valido && inicio !== fin && (
        <div className={s.kpi} style={{ display: "flex", flexDirection: "column", gap: 8 }}>
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13 }}>
            <strong>{duracion(inicio, fin)}</strong>
            {nocturno && <span className={cx(s.badge, s.badgeInfo)}><Moon size={12} aria-hidden /> Termina al día siguiente</span>}
          </div>
          <Linea inicio={inicio} fin={fin} />
        </div>
      )}
      <Campo
        label="Tolerancia (minutos)"
        htmlFor="tu-tol"
        ayuda="Minutos después de la hora de inicio antes de contar la llegada como tarde."
      >
        <input id="tu-tol" className={s.input} type="number" min={0} max={120} value={tolerancia} onChange={(e) => setTolerancia(e.target.value)} style={{ maxWidth: 140 }} />
      </Campo>
      <fieldset style={{ border: "none", padding: 0, margin: 0 }}>
        <legend className={s.label}>Días laborales<span className={s.req} aria-hidden>*</span></legend>
        <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
          {DIAS.map((d) => {
            const on = dias.includes(d.value);
            return (
              <button
                key={d.value}
                type="button"
                className={s.dayToggle}
                aria-pressed={on}
                aria-label={d.largo}
                title={d.largo}
                onClick={() => setDias((x) => (on ? x.filter((v) => v !== d.value) : [...x, d.value]))}
              >
                {d.corto}
              </button>
            );
          })}
        </div>
        <div style={{ display: "flex", gap: 12, marginTop: 8 }}>
          {presets.map((p) => (
            <button key={p.label} type="button" className={s.btnLink} onClick={() => setDias(p.dias)}>{p.label}</button>
          ))}
        </div>
        <p className={s.help}>
          Los días no marcados no esperan marcaciones ni cuentan ausencias.
          {nocturno && " En turnos nocturnos cuenta el día en que empieza el turno."}
        </p>
      </fieldset>
      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}

// ─── Áreas ──────────────────────────────────────────────────────────────────

function Areas({ planta, trabajadores, avisar }: { planta: PlantaDTO; trabajadores: PersonalResponse[]; avisar: (m: string) => void }) {
  const [areas, setAreas] = useState<AreaDTO[] | null>(null);
  const [nueva, setNueva] = useState("");
  const [editId, setEditId] = useState<number | null>(null);
  const [editNombre, setEditNombre] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);
  const [desactivar, setDesactivar] = useState<AreaDTO | null>(null);

  async function cargar() {
    try { setAreas(await fetchAreas(planta.id)); } catch (e) { setError(mensaje(e, "No se pudieron cargar las áreas.")); setAreas([]); }
  }
  useEffect(() => { setEditId(null); setNueva(""); cargar(); }, [planta.id]); // eslint-disable-line react-hooks/exhaustive-deps

  const asignados = (id: number) => trabajadores.filter((t) => t.areaId === id).length;

  async function agregar(e: FormEvent) {
    e.preventDefault();
    if (!nueva.trim()) return;
    setGuardando(true);
    setError(null);
    try {
      await crearArea(nueva.trim(), planta.id);
      setNueva("");
      await cargar();
      avisar("Área creada");
    } catch (err) {
      setError(mensaje(err, "No se pudo crear el área."));
    } finally {
      setGuardando(false);
    }
  }

  async function renombrar(a: AreaDTO) {
    const n = editNombre.trim();
    if (!n || n === a.nombre) return setEditId(null);
    setError(null);
    try {
      await actualizarArea(a.id, n, planta.id);
      setEditId(null);
      await cargar();
      avisar("Área renombrada");
    } catch (err) {
      setError(mensaje(err, "No se pudo renombrar el área."));
    }
  }

  async function alternar(a: AreaDTO) {
    if (a.activa) return setDesactivar(a);
    setError(null);
    try { await toggleArea(a.id); await cargar(); avisar("Área activada"); } catch (err) { setError(mensaje(err, "No se pudo activar el área.")); }
  }

  const activas = (areas ?? []).filter((a) => a.activa).sort((a, b) => a.nombre.localeCompare(b.nombre, "es"));
  const inactivas = (areas ?? []).filter((a) => !a.activa);

  const chip = (a: AreaDTO) => (
    <div key={a.id} className={cx(s.chip, !a.activa && s.chipInactive)}>
      {editId === a.id ? (
        <>
          <input
            className={s.chipInput}
            value={editNombre}
            onChange={(e) => setEditNombre(e.target.value)}
            aria-label={`Nuevo nombre para ${a.nombre}`}
            autoFocus
            maxLength={100}
            onKeyDown={(e) => {
              if (e.key === "Enter") { e.preventDefault(); renombrar(a); }
              if (e.key === "Escape") { e.stopPropagation(); setEditId(null); }
            }}
          />
          <button className={s.iconBtn} style={{ width: 28, height: 28 }} onClick={() => renombrar(a)} aria-label="Guardar nombre"><Check size={14} aria-hidden /></button>
          <button className={s.iconBtn} style={{ width: 28, height: 28 }} onClick={() => setEditId(null)} aria-label="Cancelar"><X size={14} aria-hidden /></button>
        </>
      ) : (
        <>
          <span>{a.nombre}</span>
          <span className={s.chipCount} title="Trabajadores en el área">{asignados(a.id)}</span>
          <button className={s.iconBtn} style={{ width: 28, height: 28 }} onClick={() => { setEditId(a.id); setEditNombre(a.nombre); }} aria-label={`Renombrar ${a.nombre}`} title="Renombrar">
            <Pencil size={13} aria-hidden />
          </button>
          <button className={cx(s.iconBtn, a.activa && s.iconBtnDanger)} style={{ width: 28, height: 28 }} onClick={() => alternar(a)} aria-label={`${a.activa ? "Desactivar" : "Activar"} ${a.nombre}`} title={a.activa ? "Desactivar" : "Activar"}>
            <Power size={13} aria-hidden />
          </button>
        </>
      )}
    </div>
  );

  return (
    <div className={s.card}>
      <div className={s.cardHeader}>
        <div>
          <div className={s.cardTitle}><span className={s.cardTitleIcon}><Layers size={17} aria-hidden /></span> Áreas</div>
          <div className={s.cardSubtitle}>Cada trabajador pertenece a un área de la planta. El número indica cuántos hay en cada una.</div>
        </div>
      </div>
      <div className={s.cardBody} style={{ display: "flex", flexDirection: "column", gap: 14 }}>
        <form onSubmit={agregar} style={{ display: "flex", gap: 8, maxWidth: 520 }}>
          <input
            className={s.input}
            value={nueva}
            onChange={(e) => setNueva(e.target.value)}
            placeholder="Nueva área, ej: Producción, Empaque, Mantenimiento"
            aria-label="Nombre de la nueva área"
            maxLength={100}
          />
          <button type="submit" className={cx(s.btn, s.btnPrimary)} disabled={guardando || !nueva.trim()}>
            <Plus size={16} aria-hidden /> Agregar
          </button>
        </form>
        {error && <ErrorBox>{error}</ErrorBox>}
        {areas === null ? <Esqueleto filas={1} alto={36} /> : activas.length === 0 && inactivas.length === 0 ? (
          <p className={s.listSub}>Esta planta aún no tiene áreas. Escribe la primera arriba.</p>
        ) : (
          <>
            {activas.length > 0 && <div className={s.chips}>{activas.map(chip)}</div>}
            {inactivas.length > 0 && (
              <div>
                <div className={s.listSub} style={{ marginBottom: 8, fontSize: 12 }}>Inactivas</div>
                <div className={s.chips}>{inactivas.map(chip)}</div>
              </div>
            )}
          </>
        )}
      </div>

      {desactivar && (
        <Confirmar
          titulo={`¿Desactivar el área ${desactivar.nombre}?`}
          texto={
            asignados(desactivar.id) > 0
              ? `${plural(asignados(desactivar.id), "trabajador está", "trabajadores están")} en esta área y la conservan en su ficha. Puedes activarla de nuevo cuando quieras.`
              : "Puedes activarla de nuevo cuando quieras."
          }
          etiqueta="Desactivar área"
          peligro
          onConfirmar={async () => { await toggleArea(desactivar.id); setDesactivar(null); await cargar(); avisar("Área desactivada"); }}
          onCancelar={() => setDesactivar(null)}
        />
      )}
    </div>
  );
}
