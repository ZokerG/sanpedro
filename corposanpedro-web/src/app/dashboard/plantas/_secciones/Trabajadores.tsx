"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { ArrowRightLeft, ExternalLink, Search, Users, X } from "lucide-react";
import type { AsistenciaDiaDTO, PersonalResponse, PlantaDTO } from "@/lib/api";
import { MoverPlantaModal } from "../../_componentes/MoverPlantaModal";
import s from "../../_componentes/ui.module.css";
import { Vacio, cx, hora, iniciales, plural } from "../../_componentes/ui";
import { Paginacion, usePaginacion } from "../../_componentes/Paginacion";

type EstadoHoy = { texto: string; clase: string; detalle?: string } | null;

export function Trabajadores({ planta, trabajadores, plantas, dia, onMovidos }: {
  planta: PlantaDTO;
  trabajadores: PersonalResponse[];
  plantas: PlantaDTO[];
  dia: AsistenciaDiaDTO | null;
  onMovidos: (n: number) => Promise<void>;
}) {
  const [q, setQ] = useState("");
  const [area, setArea] = useState<string>("");
  const [elegidos, setElegidos] = useState<Set<number>>(new Set());
  const [mover, setMover] = useState<PersonalResponse[] | null>(null);

  const areas = useMemo(
    () => [...new Set(trabajadores.map((t) => t.areaNombre ?? ""))].sort((a, b) => a.localeCompare(b, "es")),
    [trabajadores],
  );

  const estadoHoy = useMemo(() => {
    const m = new Map<number, EstadoHoy>();
    if (!dia) return m;
    for (const a of dia.listaAusentes) m.set(a.personalId, { texto: "Sin marcar", clase: s.badgeDanger, detalle: `Turno desde ${a.turnoHoraInicio.slice(0, 5)}` });
    for (const a of dia.ausenciasRegistradas) m.set(a.personalId, { texto: "Ausente", clase: s.badgeMuted, detalle: a.motivoEtiqueta });
    for (const r of dia.registros) {
      const tarde = r.minutosTarde > 0 ? ` · ${r.minutosTarde} min tarde` : "";
      if (r.estado === "EN_TURNO") m.set(r.personalId, { texto: "En turno", clase: s.badgeOk, detalle: `Entró ${hora(r.horaEntrada)}${tarde}` });
      else if (r.estado === "EN_DESCANSO") m.set(r.personalId, { texto: "En descanso", clase: s.badgeInfo, detalle: `Entró ${hora(r.horaEntrada)}${tarde}` });
      else m.set(r.personalId, { texto: "Terminó", clase: s.badgeMuted, detalle: `${hora(r.horaEntrada)} – ${hora(r.horaSalida)}` });
    }
    return m;
  }, [dia]);

  const filtrados = useMemo(() => {
    const t = q.trim().toLowerCase();
    return trabajadores
      .filter((p) => !area || (p.areaNombre ?? "") === area)
      .filter((p) => !t || p.nombreCompleto.toLowerCase().includes(t) || p.numeroDocumento.includes(t) || (p.cargoNombre ?? "").toLowerCase().includes(t))
      .sort((a, b) => a.nombreCompleto.localeCompare(b.nombreCompleto, "es"));
  }, [trabajadores, q, area]);

  const todosMarcados = filtrados.length > 0 && filtrados.every((p) => elegidos.has(p.id));

  function alternar(id: number) {
    setElegidos((prev) => {
      const n = new Set(prev);
      if (n.has(id)) n.delete(id); else n.add(id);
      return n;
    });
  }

  function alternarTodos() {
    setElegidos((prev) => {
      const n = new Set(prev);
      if (todosMarcados) filtrados.forEach((p) => n.delete(p.id));
      else filtrados.forEach((p) => n.add(p.id));
      return n;
    });
  }

  if (trabajadores.length === 0) {
    return (
      <div className={s.card}>
        <Vacio
          icono={<Users size={22} />}
          titulo="Aún no hay trabajadores en esta planta"
          texto="Asigna trabajadores desde su ficha, o muévelos desde otra planta."
          accion={<Link href="/dashboard/trabajadores" className={s.btn}>Ir a Trabajadores <ExternalLink size={15} aria-hidden /></Link>}
        />
      </div>
    );
  }

  const seleccion = trabajadores.filter((t) => elegidos.has(t.id));

  const pag = usePaginacion(filtrados, [q, area, planta.id]);
  return (
    <div className={s.card}>
      <div className={s.cardHeader}>
        <div>
          <div className={s.cardTitle}><span className={s.cardTitleIcon}><Users size={17} aria-hidden /></span> Trabajadores</div>
          <div className={s.cardSubtitle}>{plural(trabajadores.length, "trabajador activo", "trabajadores activos")} en {planta.nombre}</div>
        </div>
        <Link href="/dashboard/trabajadores" className={cx(s.btn, s.btnSm)}>
          Gestionar fichas <ExternalLink size={14} aria-hidden />
        </Link>
      </div>

      <div className={s.toolbar}>
        <div className={s.search} style={{ flex: "1 1 220px" }}>
          <Search size={16} className={s.searchIcon} aria-hidden />
          <input className={cx(s.input, s.searchInput)} placeholder="Buscar por nombre, documento o cargo" aria-label="Buscar trabajador" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <select className={s.input} style={{ width: "auto", minWidth: 170 }} value={area} onChange={(e) => setArea(e.target.value)} aria-label="Filtrar por área">
          <option value="">Todas las áreas</option>
          {areas.map((a) => <option key={a || "_"} value={a}>{a || "Sin área"}</option>)}
        </select>
      </div>

      {seleccion.length > 0 && (
        <div className={s.selectionBar} role="region" aria-label="Acciones de selección">
          <span>{plural(seleccion.length, "seleccionado", "seleccionados")}</span>
          <div style={{ display: "flex", gap: 8 }}>
            <button className={cx(s.btn, s.btnSm)} onClick={() => setElegidos(new Set())}><X size={14} aria-hidden /> Quitar selección</button>
            <button className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={() => setMover(seleccion)}>
              <ArrowRightLeft size={14} aria-hidden /> Mover a otra planta
            </button>
          </div>
        </div>
      )}

      <div className={s.tableWrap}>
        <table className={s.table}>
          <thead>
            <tr>
              <th style={{ width: 40 }}>
                <input type="checkbox" checked={todosMarcados} onChange={alternarTodos} aria-label="Seleccionar todos los visibles" />
              </th>
              <th>Trabajador</th>
              <th>Cargo</th>
              <th>Área</th>
              <th>Turno</th>
              <th>Hoy</th>
              <th style={{ width: 48 }}><span className="sr-only">Acciones</span></th>
            </tr>
          </thead>
          <tbody>
            {filtrados.length === 0 && (
              <tr><td colSpan={7} style={{ textAlign: "center", padding: 28, color: "var(--muted)" }}>Ningún trabajador coincide con la búsqueda.</td></tr>
            )}
            {pag.visibles.map((p) => {
              const e = estadoHoy.get(p.id) ?? null;
              return (
                <tr key={p.id}>
                  <td>
                    <input type="checkbox" checked={elegidos.has(p.id)} onChange={() => alternar(p.id)} aria-label={`Seleccionar a ${p.nombreCompleto}`} />
                  </td>
                  <td>
                    <div style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 200 }}>
                      <span className={s.avatar} aria-hidden>{iniciales(p.nombreCompleto)}</span>
                      <div style={{ minWidth: 0 }}>
                        <div className={s.listTitle}>{p.nombreCompleto}</div>
                        <div className={s.listSub} style={{ fontSize: 12 }}>{p.numeroDocumento}</div>
                      </div>
                    </div>
                  </td>
                  <td>{p.cargoNombre || "—"}</td>
                  <td>{p.areaNombre ?? <span className={cx(s.badge, s.badgeWarn)}>Sin área</span>}</td>
                  <td>{p.turnoNombre ?? <span style={{ color: "var(--muted)" }}>Sin turno</span>}</td>
                  <td>
                    {!dia ? <span style={{ color: "var(--muted)" }}>…</span> : e ? (
                      <div>
                        <span className={cx(s.badge, e.clase)}>{e.texto}</span>
                        {e.detalle && <div className={s.listSub} style={{ fontSize: 12 }}>{e.detalle}</div>}
                      </div>
                    ) : <span style={{ color: "var(--muted)" }}>—</span>}
                  </td>
                  <td>
                    <button className={s.iconBtn} onClick={() => setMover([p])} aria-label={`Mover a ${p.nombreCompleto} a otra planta`} title="Mover a otra planta">
                      <ArrowRightLeft size={15} aria-hidden />
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="trabajadores" />
      </div>

      {mover && (
        <MoverPlantaModal
          trabajadores={mover}
          plantas={plantas.filter((p) => p.id !== planta.id)}
          onClose={() => setMover(null)}
          onMovidos={async () => {
            const n = mover.length;
            setMover(null);
            setElegidos(new Set());
            await onMovidos(n);
          }}
        />
      )}
    </div>
  );
}
