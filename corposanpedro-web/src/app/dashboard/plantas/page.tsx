"use client";

import { usePermisos } from "../PermisosProvider";
import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from "react";
import {
  AlertTriangle, Factory, LayoutDashboard, MapPin, Pencil, Plus, Power, Search, UserCog, Users, Clock, UserX, HardHat,
} from "lucide-react";
import {
  fetchAsistenciaDia, fetchEncargados, fetchPersonal, fetchPlantas, togglePlanta,
  type AsistenciaDiaDTO, type EncargadoDTO, type PersonalResponse, type PlantaDTO,
} from "@/lib/api";
import s from "../_componentes/ui.module.css";
import { Confirmar, ErrorBox, Esqueleto, Vacio, cx, mensaje, plural, useToast, type Seccion } from "../_componentes/ui";
import { PlantaDrawer } from "./_secciones/PlantaDrawer";
import { Resumen } from "./_secciones/Resumen";
import { Trabajadores } from "./_secciones/Trabajadores";
import { TurnosAreas } from "./_secciones/TurnosAreas";
import { Encargadas } from "./_secciones/Encargadas";
import { Ubicacion } from "./_secciones/Ubicacion";

const SECCIONES: { id: Seccion; label: string; icon: typeof Users }[] = [
  { id: "resumen", label: "Resumen", icon: LayoutDashboard },
  { id: "trabajadores", label: "Trabajadores", icon: Users },
  { id: "turnos", label: "Turnos y áreas", icon: Clock },
  { id: "encargadas", label: "Encargadas", icon: UserCog },
  { id: "ubicacion", label: "Ubicación", icon: MapPin },
];

function leerUrl(): { planta: number | null; seccion: Seccion } {
  const q = new URLSearchParams(window.location.search);
  const planta = Number(q.get("planta"));
  const seccion = q.get("seccion") as Seccion | null;
  return {
    planta: Number.isFinite(planta) && planta > 0 ? planta : null,
    seccion: SECCIONES.some((x) => x.id === seccion) ? (seccion as Seccion) : "resumen",
  };
}

function escribirUrl(planta: number | null, seccion: Seccion) {
  const u = new URL(window.location.href);
  if (planta) u.searchParams.set("planta", String(planta)); else u.searchParams.delete("planta");
  if (seccion !== "resumen") u.searchParams.set("seccion", seccion); else u.searchParams.delete("seccion");
  window.history.replaceState(window.history.state, "", u);
}

export default function PlantasPage() {
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [personal, setPersonal] = useState<PersonalResponse[]>([]);
  const [encargadas, setEncargadas] = useState<EncargadoDTO[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [seleccionada, setSeleccionada] = useState<number | null>(null);
  const [seccion, setSeccion] = useState<Seccion>("resumen");
  const [busqueda, setBusqueda] = useState("");
  const [verInactivas, setVerInactivas] = useState(false);

  const [dia, setDia] = useState<AsistenciaDiaDTO | null>(null);
  const [diaError, setDiaError] = useState(false);

  const [editando, setEditando] = useState<PlantaDTO | "nueva" | null>(null);
  const [cambiarEstado, setCambiarEstado] = useState<PlantaDTO | null>(null);
  const toast = useToast();

  // ─── Carga ──────────────────────────────────────────────────────────────

  const cargarPlantas = useCallback(async () => {
    const data = await fetchPlantas();
    setPlantas(data);
    return data;
  }, []);

  // Trabajadores y asistencia son de otros módulos: solo se piden si el perfil los incluye (si no, se ve "—")
  const permisos = usePermisos();
  const verTrabajadores = permisos.tiene("TRABAJADORES");
  const verAsistencia = permisos.tiene("ASISTENCIA");

  const cargarPersonal = useCallback(async () => {
    if (!verTrabajadores) return;
    try { setPersonal(await fetchPersonal()); } catch { /* el resto del módulo sigue funcionando */ }
  }, [verTrabajadores]);

  const cargarEncargadas = useCallback(async () => {
    try { setEncargadas(await fetchEncargados()); } catch { /* idem */ }
  }, []);

  useEffect(() => {
    const url = leerUrl();
    setSeccion(url.seccion);
    (async () => {
      try {
        const [lista] = await Promise.all([cargarPlantas(), cargarPersonal(), cargarEncargadas()]);
        const inicial = lista.find((p) => p.id === url.planta) ?? lista.find((p) => p.activa) ?? lista[0];
        setSeleccionada(inicial?.id ?? null);
        if (inicial && !inicial.activa) setVerInactivas(true);
      } catch (e) {
        setError(mensaje(e, "No se pudieron cargar las plantas."));
      } finally {
        setCargando(false);
      }
    })();
  }, [cargarPlantas, cargarPersonal, cargarEncargadas]);

  useEffect(() => {
    if (!cargando) escribirUrl(seleccionada, seccion);
  }, [seleccionada, seccion, cargando]);

  const cargarDia = useCallback(async (plantaId: number) => {
    if (!verAsistencia) { setDiaError(true); return; }
    setDiaError(false);
    try { setDia(await fetchAsistenciaDia(undefined, plantaId)); } catch { setDiaError(true); }
  }, [verAsistencia]);

  useEffect(() => {
    setDia(null);
    if (seleccionada) cargarDia(seleccionada);
  }, [seleccionada, cargarDia]);

  // ─── Derivados ──────────────────────────────────────────────────────────

  const personalPorPlanta = useMemo(() => {
    const m = new Map<number, PersonalResponse[]>();
    for (const p of personal) {
      if (!p.activo || p.plantaId == null) continue;
      m.set(p.plantaId, [...(m.get(p.plantaId) ?? []), p]);
    }
    return m;
  }, [personal]);

  const encargadasPorPlanta = useMemo(() => {
    const m = new Map<number, EncargadoDTO[]>();
    for (const u of encargadas) {
      if (!u.activo) continue;
      for (const pl of u.plantas) m.set(pl.id, [...(m.get(pl.id) ?? []), u]);
    }
    return m;
  }, [encargadas]);

  const pendientesDe = useCallback((p: PlantaDTO) => {
    const r: string[] = [];
    if (p.latitud == null) r.push("Sin ubicación");
    if (!(encargadasPorPlanta.get(p.id)?.length)) r.push("Sin encargada");
    return r;
  }, [encargadasPorPlanta]);

  const hayInactivas = plantas.some((p) => !p.activa);
  const visibles = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return [...plantas]
      .filter((p) => verInactivas || p.activa || p.id === seleccionada)
      .filter((p) => !q || p.nombre.toLowerCase().includes(q) || (p.direccion ?? "").toLowerCase().includes(q))
      .sort((a, b) => Number(b.activa) - Number(a.activa) || a.nombre.localeCompare(b.nombre, "es"));
  }, [plantas, busqueda, verInactivas, seleccionada]);

  const planta = plantas.find((p) => p.id === seleccionada) ?? null;
  const trabajadores = planta ? personalPorPlanta.get(planta.id) ?? [] : [];
  const encargadasPlanta = planta ? encargadas.filter((u) => u.plantas.some((x) => x.id === planta.id)) : [];
  const encargadasActivas = encargadasPlanta.filter((u) => u.activo).length;

  const enPlanta = dia?.registros.filter((r) => r.estado !== "FINALIZADO").length ?? 0;
  const sinMarcar = dia?.listaAusentes.length ?? 0;
  const ausencias = dia?.ausenciasRegistradas.length ?? 0;

  // ─── Acciones ───────────────────────────────────────────────────────────

  function irA(sec: Seccion) {
    setSeccion(sec);
  }

  function elegirPlanta(id: number) {
    setSeleccionada(id);
  }

  async function plantaGuardada(p: PlantaDTO, nueva: boolean) {
    setEditando(null);
    await cargarPlantas();
    setSeleccionada(p.id);
    if (nueva) {
      setSeccion("ubicacion");
      toast.mostrar("Planta creada. Ahora marca su ubicación en el mapa.");
    } else {
      toast.mostrar("Cambios guardados");
    }
  }

  async function confirmarEstado(p: PlantaDTO) {
    await togglePlanta(p.id);
    setCambiarEstado(null);
    await cargarPlantas();
    if (p.activa) setVerInactivas(true);
    toast.mostrar(p.activa ? "Planta desactivada" : "Planta activada");
  }

  function teclasTabs(e: KeyboardEvent<HTMLDivElement>) {
    if (e.key !== "ArrowRight" && e.key !== "ArrowLeft") return;
    const i = SECCIONES.findIndex((x) => x.id === seccion);
    const j = (i + (e.key === "ArrowRight" ? 1 : -1) + SECCIONES.length) % SECCIONES.length;
    setSeccion(SECCIONES[j].id);
    document.getElementById(`tab-${SECCIONES[j].id}`)?.focus();
    e.preventDefault();
  }

  // ─── Vista ──────────────────────────────────────────────────────────────

  return (
    <div className={s.root}>
      <header className={s.pageHeader}>
        <div>
          <h1 className={s.pageTitle}>Plantas</h1>
          <p className={s.pageSubtitle}>
            {cargando ? "Cargando…" : `${plural(plantas.filter((p) => p.activa).length, "planta activa", "plantas activas")} · ${plural(personal.filter((p) => p.activo && p.plantaId != null).length, "trabajador asignado", "trabajadores asignados")}`}
          </p>
        </div>
        <button className={cx(s.btn, s.btnPrimary)} onClick={() => setEditando("nueva")}>
          <Plus size={18} aria-hidden /> Nueva planta
        </button>
      </header>

      {error && <ErrorBox>{error}</ErrorBox>}

      {cargando ? (
        <div className={s.layout}>
          <div className={s.sidebar}><Esqueleto filas={4} alto={56} /></div>
          <div className={cx(s.card, s.hero)}><Esqueleto filas={3} alto={64} /></div>
        </div>
      ) : plantas.length === 0 && !error ? (
        <div className={s.card}>
          <Vacio
            icono={<Factory size={22} />}
            titulo="Aún no hay plantas"
            texto="Crea la primera planta. Luego marcas su ubicación, defines turnos y áreas, y le asignas una encargada."
            accion={<button className={cx(s.btn, s.btnPrimary)} onClick={() => setEditando("nueva")}><Plus size={18} aria-hidden /> Nueva planta</button>}
          />
        </div>
      ) : (
        <div className={s.layout}>
          {/* ─── Lista de plantas ─── */}
          <nav className={s.sidebar} aria-label="Plantas">
            <div className={s.search}>
              <Search size={16} className={s.searchIcon} aria-hidden />
              <input
                className={cx(s.input, s.searchInput)}
                placeholder="Buscar planta"
                aria-label="Buscar planta"
                value={busqueda}
                onChange={(e) => setBusqueda(e.target.value)}
              />
            </div>
            <div className={s.plantList}>
              {visibles.length === 0 && <p className={s.plantMeta} style={{ padding: 10 }}>Ninguna planta coincide con “{busqueda}”.</p>}
              {visibles.map((p) => {
                const n = personalPorPlanta.get(p.id)?.length ?? 0;
                const pend = p.activa ? pendientesDe(p) : [];
                return (
                  <button
                    key={p.id}
                    className={cx(s.plantItem, !p.activa && s.plantItemInactive)}
                    aria-current={p.id === seleccionada}
                    onClick={() => elegirPlanta(p.id)}
                  >
                    <span className={s.plantIcon} aria-hidden><Factory size={17} /></span>
                    <span style={{ minWidth: 0, flex: 1 }}>
                      <span className={s.plantName} style={{ display: "flex", gap: 6, alignItems: "center", justifyContent: "space-between" }}>
                        {p.nombre}
                        {!p.activa && <span className={cx(s.badge, s.badgeMuted)}>Inactiva</span>}
                      </span>
                      <span className={s.plantMeta} style={{ display: "block" }}>{plural(n, "trabajador", "trabajadores")}</span>
                      {pend.length > 0 && (
                        <span className={s.plantWarn}>
                          <AlertTriangle size={12} aria-hidden /> {pend.join(" · ")}
                        </span>
                      )}
                    </span>
                  </button>
                );
              })}
            </div>
            {hayInactivas && (
              <label className={s.sidebarFooter} style={{ cursor: "pointer" }}>
                <input type="checkbox" checked={verInactivas} onChange={(e) => setVerInactivas(e.target.checked)} style={{ accentColor: "var(--color-primary)" }} />
                Mostrar plantas inactivas
              </label>
            )}
          </nav>

          {/* ─── Detalle ─── */}
          {planta && (
            <section className={s.detail} aria-labelledby="planta-titulo">
              <div className={cx(s.card, s.hero)}>
                <div className={s.heroTop}>
                  <div style={{ minWidth: 0 }}>
                    <h2 className={s.heroTitle} id="planta-titulo">
                      {planta.nombre}
                      <span className={cx(s.badge, planta.activa ? s.badgeOk : s.badgeMuted)}>{planta.activa ? "Activa" : "Inactiva"}</span>
                    </h2>
                    <p className={s.heroAddress}>
                      <MapPin size={14} aria-hidden /> {planta.direccion || "Sin dirección registrada"}
                    </p>
                  </div>
                  <div className={s.heroActions}>
                    <button className={cx(s.btn, s.btnSm)} onClick={() => setEditando(planta)}>
                      <Pencil size={15} aria-hidden /> Editar datos
                    </button>
                    <button className={cx(s.btn, s.btnSm, planta.activa && s.btnDanger)} onClick={() => setCambiarEstado(planta)}>
                      <Power size={15} aria-hidden /> {planta.activa ? "Desactivar" : "Activar"}
                    </button>
                  </div>
                </div>

                <div className={s.kpis}>
                  <Kpi icono={<HardHat size={14} aria-hidden />} valor={trabajadores.length} etiqueta="Trabajadores" />
                  <Kpi icono={<Users size={14} aria-hidden />} valor={dia ? enPlanta : null} etiqueta="En planta ahora" error={diaError} />
                  <Kpi
                    icono={<UserX size={14} aria-hidden />}
                    valor={dia ? sinMarcar + ausencias : null}
                    etiqueta="Ausentes hoy"
                    pista={dia && sinMarcar + ausencias > 0 ? `${sinMarcar} sin marcar · ${ausencias} con motivo` : undefined}
                    error={diaError}
                  />
                  <Kpi icono={<UserCog size={14} aria-hidden />} valor={encargadasActivas} etiqueta={encargadasActivas === 1 ? "Encargada" : "Encargadas"} />
                </div>

                <div className={s.tabs} role="tablist" aria-label="Secciones de la planta" onKeyDown={teclasTabs}>
                  {SECCIONES.map(({ id, label, icon: Icono }) => {
                    const activo = id === seccion;
                    const contador = id === "trabajadores" ? trabajadores.length : id === "encargadas" ? encargadasActivas : null;
                    const aviso = (id === "ubicacion" && planta.latitud == null) || (id === "encargadas" && encargadasActivas === 0);
                    return (
                      <button
                        key={id}
                        id={`tab-${id}`}
                        role="tab"
                        aria-selected={activo}
                        aria-controls="panel-seccion"
                        tabIndex={activo ? 0 : -1}
                        className={s.tab}
                        onClick={() => irA(id)}
                      >
                        <Icono size={16} aria-hidden /> {label}
                        {contador != null && <span className={s.tabCount}>{contador}</span>}
                        {aviso && <span className={s.tabWarn} aria-label="Falta configurar" role="img" />}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div id="panel-seccion" role="tabpanel" aria-labelledby={`tab-${seccion}`} className={s.panel} key={`${planta.id}-${seccion}`}>
                {seccion === "resumen" && (
                  <Resumen
                    planta={planta}
                    trabajadores={trabajadores}
                    encargadasActivas={encargadasActivas}
                    dia={dia}
                    diaError={diaError}
                    onReintentarDia={() => cargarDia(planta.id)}
                    irA={irA}
                  />
                )}
                {seccion === "trabajadores" && (
                  <Trabajadores
                    planta={planta}
                    trabajadores={trabajadores}
                    plantas={plantas.filter((p) => p.activa)}
                    dia={dia}
                    onMovidos={async (n) => {
                      await cargarPersonal();
                      toast.mostrar(n === 1 ? "Trabajador movido de planta" : `${n} trabajadores movidos de planta`);
                    }}
                  />
                )}
                {seccion === "turnos" && <TurnosAreas planta={planta} trabajadores={trabajadores} avisar={toast.mostrar} />}
                {seccion === "encargadas" && (
                  <Encargadas
                    planta={planta}
                    plantas={plantas}
                    encargadas={encargadasPlanta}
                    onCambio={async (msg) => { await cargarEncargadas(); toast.mostrar(msg); }}
                  />
                )}
                {seccion === "ubicacion" && (
                  <Ubicacion
                    planta={planta}
                    onGuardada={async () => { await cargarPlantas(); toast.mostrar("Ubicación guardada"); }}
                  />
                )}
              </div>
            </section>
          )}
        </div>
      )}

      {editando && (
        <PlantaDrawer
          planta={editando === "nueva" ? null : editando}
          onClose={() => setEditando(null)}
          onGuardada={plantaGuardada}
        />
      )}
      {cambiarEstado && (
        <Confirmar
          titulo={cambiarEstado.activa ? `¿Desactivar ${cambiarEstado.nombre}?` : `¿Activar ${cambiarEstado.nombre}?`}
          texto={
            cambiarEstado.activa
              ? "Quedará marcada como inactiva. Sus trabajadores, turnos, áreas e historial de asistencia se conservan, y puedes activarla de nuevo cuando quieras."
              : "La planta volverá a quedar activa."
          }
          etiqueta={cambiarEstado.activa ? "Desactivar planta" : "Activar planta"}
          peligro={cambiarEstado.activa}
          onConfirmar={() => confirmarEstado(cambiarEstado)}
          onCancelar={() => setCambiarEstado(null)}
        />
      )}
      {toast.nodo}
    </div>
  );
}

function Kpi({ icono, valor, etiqueta, pista, error }: {
  icono: React.ReactNode;
  valor: number | null;
  etiqueta: string;
  pista?: string;
  error?: boolean;
}) {
  return (
    <div className={s.kpi}>
      <div className={s.kpiValue}>
        {error ? "—" : valor == null ? <span className={s.skeleton} style={{ display: "inline-block", width: 36, height: 24 }} /> : valor}
      </div>
      <div className={s.kpiLabel}>{icono} {etiqueta}</div>
      {pista && <div className={s.kpiHint}>{pista}</div>}
    </div>
  );
}
