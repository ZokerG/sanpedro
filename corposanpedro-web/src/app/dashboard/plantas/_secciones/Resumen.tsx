"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { ArrowRight, Check, ClipboardList, Clock, Layers, MapPin, RefreshCw, UserCog, Users, Sun } from "lucide-react";
import { fetchAreas, fetchTurnos, type AreaDTO, type AsistenciaDiaDTO, type PersonalResponse, type PlantaDTO, type TurnoDTO } from "@/lib/api";
import s from "../../_componentes/ui.module.css";
import { Esqueleto, cx, hora, iniciales, plural, type Seccion } from "../../_componentes/ui";

export function Resumen({ planta, trabajadores, encargadasActivas, dia, diaError, onReintentarDia, irA }: {
  planta: PlantaDTO;
  trabajadores: PersonalResponse[];
  encargadasActivas: number;
  dia: AsistenciaDiaDTO | null;
  diaError: boolean;
  onReintentarDia: () => void;
  irA: (s: Seccion) => void;
}) {
  const [areas, setAreas] = useState<AreaDTO[] | null>(null);
  const [turnos, setTurnos] = useState<TurnoDTO[] | null>(null);

  useEffect(() => {
    fetchAreas(planta.id).then(setAreas).catch(() => setAreas([]));
    fetchTurnos(planta.id).then(setTurnos).catch(() => setTurnos([]));
  }, [planta.id]);

  const sinArea = trabajadores.filter((t) => t.areaId == null).length;
  const areasActivas = areas?.filter((a) => a.activa).length ?? 0;
  const turnosActivos = turnos?.filter((t) => t.activo).length ?? 0;

  const pasos: { listo: boolean; titulo: string; detalle: string; accion: string; ir: Seccion; icono: ReactNode }[] = [
    {
      listo: planta.latitud != null,
      titulo: "Ubicación",
      detalle: planta.latitud != null ? `Radio de ${planta.radioMetros} m para marcar asistencia` : "Sin ubicación, la app no puede validar dónde se marca la asistencia",
      accion: "Marcar en el mapa", ir: "ubicacion", icono: <MapPin size={15} />,
    },
    {
      listo: areasActivas > 0,
      titulo: "Áreas",
      detalle: areasActivas > 0 ? plural(areasActivas, "área activa", "áreas activas") : "Cada trabajador debe pertenecer a un área",
      accion: "Crear áreas", ir: "turnos", icono: <Layers size={15} />,
    },
    {
      listo: turnosActivos > 0,
      titulo: "Turnos",
      detalle: turnosActivos > 0 ? plural(turnosActivos, "turno activo", "turnos activos") : "Opcional: con turnos se calculan llegadas tarde y horas extra",
      accion: "Crear turno", ir: "turnos", icono: <Clock size={15} />,
    },
    {
      listo: encargadasActivas > 0,
      titulo: "Encargada",
      detalle: encargadasActivas > 0 ? plural(encargadasActivas, "encargada activa", "encargadas activas") : "Nadie puede registrar la asistencia de esta planta en la app",
      accion: "Asignar encargada", ir: "encargadas", icono: <UserCog size={15} />,
    },
    {
      listo: trabajadores.length > 0 && sinArea === 0,
      titulo: "Trabajadores",
      detalle: trabajadores.length === 0 ? "Aún no hay trabajadores asignados a esta planta" : sinArea > 0 ? `${plural(sinArea, "trabajador", "trabajadores")} sin área` : `${plural(trabajadores.length, "trabajador", "trabajadores")}, todos con área`,
      accion: "Ver trabajadores", ir: "trabajadores", icono: <Users size={15} />,
    },
  ];
  const listos = pasos.filter((p) => p.listo).length;
  const cargandoConfig = areas === null || turnos === null;

  const enPlanta = dia?.registros.filter((r) => r.estado !== "FINALIZADO") ?? [];
  const tarde = dia?.registros.filter((r) => r.minutosTarde > 0).length ?? 0;
  const finalizados = dia?.registros.filter((r) => r.estado === "FINALIZADO").length ?? 0;

  return (
    <div className={s.grid2}>
      {/* ─── Configuración ─── */}
      <div className={s.card}>
        <div className={s.cardHeader}>
          <div>
            <div className={s.cardTitle}><span className={s.cardTitleIcon}><ClipboardList size={17} aria-hidden /></span> Configuración</div>
            <div className={s.cardSubtitle}>{cargandoConfig ? "Revisando…" : listos === pasos.length ? "Todo listo para operar" : `${listos} de ${pasos.length} listos`}</div>
          </div>
          {!cargandoConfig && <Progreso valor={listos} total={pasos.length} />}
        </div>
        <div className={s.cardBody} style={{ paddingTop: 4, paddingBottom: 4 }}>
          {cargandoConfig ? <div style={{ padding: "12px 0" }}><Esqueleto filas={5} alto={40} /></div> : pasos.map((p) => (
            <div key={p.titulo} className={s.checkItem}>
              <span className={cx(s.checkIcon, p.listo ? s.checkDone : s.checkTodo)} aria-hidden>
                {p.listo ? <Check size={15} /> : p.icono}
              </span>
              <div className={s.listMain}>
                <div className={s.listTitle}>
                  {p.titulo}
                  <span className="sr-only">{p.listo ? " (listo)" : " (pendiente)"}</span>
                </div>
                <div className={s.listSub}>{p.detalle}</div>
              </div>
              {!p.listo && (
                <button className={s.btnLink} onClick={() => irA(p.ir)}>
                  {p.accion} <ArrowRight size={14} aria-hidden />
                </button>
              )}
            </div>
          ))}
        </div>
      </div>

      {/* ─── Hoy ─── */}
      <div className={s.card}>
        <div className={s.cardHeader}>
          <div>
            <div className={s.cardTitle}><span className={s.cardTitleIcon}><Sun size={17} aria-hidden /></span> Hoy en la planta</div>
            <div className={s.cardSubtitle}>
              {dia ? `${enPlanta.length} en planta · ${finalizados} terminaron · ${tarde} llegaron tarde` : diaError ? "No se pudo cargar" : "Cargando…"}
            </div>
          </div>
          <Link href="/dashboard/asistencia" className={s.btnLink}>Ver asistencia <ArrowRight size={14} aria-hidden /></Link>
        </div>
        <div className={s.cardBody} style={{ paddingTop: 4 }}>
          {diaError ? (
            <div style={{ padding: "16px 0", display: "flex", flexDirection: "column", gap: 10, alignItems: "flex-start" }}>
              <p className={s.listSub}>No se pudo cargar la asistencia de hoy.</p>
              <button className={cx(s.btn, s.btnSm)} onClick={onReintentarDia}><RefreshCw size={14} aria-hidden /> Reintentar</button>
            </div>
          ) : !dia ? (
            <div style={{ padding: "12px 0" }}><Esqueleto filas={4} alto={40} /></div>
          ) : (
            <>
              <Grupo titulo="En planta" vacio="Nadie ha marcado entrada todavía." n={enPlanta.length}>
                {enPlanta.slice(0, 6).map((r) => (
                  <Persona key={r.id} nombre={r.nombrePersonal} sub={`${r.areaNombre ?? "Sin área"} · entró ${hora(r.horaEntrada)}`}>
                    {r.estado === "EN_DESCANSO" && <span className={cx(s.badge, s.badgeInfo)}>En descanso</span>}
                    {r.minutosTarde > 0 && <span className={cx(s.badge, s.badgeWarn)}>{r.minutosTarde} min tarde</span>}
                  </Persona>
                ))}
                {enPlanta.length > 6 && <Mas n={enPlanta.length - 6} onClick={() => irA("trabajadores")} />}
              </Grupo>
              {dia.listaAusentes.length > 0 && (
                <Grupo titulo="Sin marcar" n={dia.listaAusentes.length}>
                  {dia.listaAusentes.slice(0, 4).map((a) => (
                    <Persona key={a.personalId} nombre={a.nombrePersonal} sub={`${a.turnoNombre} · desde ${hhmmCorto(a.turnoHoraInicio)}`}>
                      <span className={cx(s.badge, s.badgeDanger)}>Sin marcar</span>
                    </Persona>
                  ))}
                  {dia.listaAusentes.length > 4 && <Mas n={dia.listaAusentes.length - 4} onClick={() => irA("trabajadores")} />}
                </Grupo>
              )}
              {dia.ausenciasRegistradas.length > 0 && (
                <Grupo titulo="Ausentes con motivo" n={dia.ausenciasRegistradas.length}>
                  {dia.ausenciasRegistradas.slice(0, 4).map((a) => (
                    <Persona key={a.id} nombre={a.nombrePersonal} sub={a.motivoEtiqueta}>
                      <span className={cx(s.badge, s.badgeMuted)}>Ausente</span>
                    </Persona>
                  ))}
                  {dia.ausenciasRegistradas.length > 4 && <Mas n={dia.ausenciasRegistradas.length - 4} onClick={() => irA("trabajadores")} />}
                </Grupo>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
}

const hhmmCorto = (t: string) => t.slice(0, 5);

function Progreso({ valor, total }: { valor: number; total: number }) {
  const r = 16;
  const c = 2 * Math.PI * r;
  return (
    <svg width="40" height="40" viewBox="0 0 40 40" role="img" aria-label={`${valor} de ${total} pasos listos`}>
      <circle cx="20" cy="20" r={r} fill="none" stroke="var(--color-beige)" strokeWidth="4" />
      <circle
        cx="20" cy="20" r={r} fill="none"
        stroke={valor === total ? "var(--color-green)" : "var(--color-primary)"}
        strokeWidth="4" strokeLinecap="round"
        strokeDasharray={`${(valor / total) * c} ${c}`}
        transform="rotate(-90 20 20)"
      />
      <text x="20" y="24" textAnchor="middle" fontSize="11" fontWeight="700" fill="var(--color-dark-brown)">{valor}/{total}</text>
    </svg>
  );
}

function Grupo({ titulo, n, vacio, children }: { titulo: string; n: number; vacio?: string; children: ReactNode }) {
  return (
    <div style={{ marginTop: 12 }}>
      <div style={{ fontSize: 12, fontWeight: 700, color: "var(--muted)", textTransform: "uppercase", letterSpacing: 0.4, display: "flex", gap: 6 }}>
        {titulo} <span style={{ fontVariantNumeric: "tabular-nums" }}>({n})</span>
      </div>
      {n === 0 && vacio ? <p className={s.listSub} style={{ padding: "10px 0" }}>{vacio}</p> : <div className={s.list}>{children}</div>}
    </div>
  );
}

function Persona({ nombre, sub, children }: { nombre: string; sub: string; children?: ReactNode }) {
  return (
    <div className={s.listItem} style={{ padding: "8px 0" }}>
      <span className={s.avatar} style={{ width: 30, height: 30, fontSize: 11 }} aria-hidden>{iniciales(nombre)}</span>
      <div className={s.listMain}>
        <div className={s.listTitle} style={{ fontWeight: 500 }}>{nombre}</div>
        <div className={s.listSub} style={{ fontSize: 12 }}>{sub}</div>
      </div>
      <div style={{ display: "flex", gap: 6, flexWrap: "wrap", justifyContent: "flex-end" }}>{children}</div>
    </div>
  );
}

function Mas({ n, onClick }: { n: number; onClick: () => void }) {
  return (
    <button className={s.btnLink} style={{ padding: "8px 0" }} onClick={onClick}>
      y {n} más <ArrowRight size={14} aria-hidden />
    </button>
  );
}
