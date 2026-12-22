"use client";

import { useEffect, useMemo, useState, FormEvent, type ReactNode } from "react";
import Link from "next/link";
import {
  AlertTriangle, ArrowRightLeft, Ban, CreditCard, Eye, EyeOff, Factory, FileWarning, HardHat, KeyRound,
  Mail, MapPin, Pencil, Phone, Plus, ScanFace, Search, Shield, Shirt, UserRound, Users, X, Clock,
} from "lucide-react";
import {
  fetchPersonal,
  crearPersonal,
  actualizarPersonal,
  desactivarPersonal,
  asignarPasswordPersonal,
  fetchBiometria,
  revocarBiometria,
  type BiometriaDetalleDTO,
  type EstadoBiometria,
  fetchBancos,
  fetchTiposCuenta,
  fetchRoles,
  fetchTiposPersonal,
  type TipoPersonalDTO,
  fetchPlantas,
  fetchAreas,
  fetchTurnos,
  type PersonalResponse,
  type PlantaDTO,
  type AreaDTO,
  type TurnoDTO,
  type PersonalRequest,
  type BancoDTO,
  type TipoCuentaDTO,
  type RolDTO,
} from "@/lib/api";
import { MoverPlantaModal } from "../_componentes/MoverPlantaModal";
import { DocumentosTrabajador } from "./Documentos";
import { HuellasTrabajador } from "./Huellas";
import { ProximasAsignaciones } from "./ProximasAsignaciones";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import s from "../_componentes/ui.module.css";
import {
  AccionesForm, Campo, CampoClave, Confirmar, Drawer, ErrorBox, Esqueleto, Vacio, cx, iniciales, mensaje, plural, useToast,
} from "../_componentes/ui";

const TIPO_DOCUMENTO = {
  CEDULA_CIUDADANIA: "Cédula de Ciudadanía",
  CEDULA_EXTRANJERIA: "Cédula de Extranjería",
  PASAPORTE: "Pasaporte",
  TARJETA_IDENTIDAD: "Tarjeta de Identidad",
  NIT: "NIT",
} as const;

const ROLES_DE_SISTEMA = ["SUPER_ADMIN", "ADMIN_LOGISTICA", "ADMIN_PRENSA", "ADMIN_ADMINISTRATIVO", "TRABAJADOR", "ENCARGADO_PLANTA"];

const TALLAS_CAMISA = ["XS", "S", "M", "L", "XL", "XXL", "XXXL"];
const TALLAS_PANTALON = ["26", "28", "30", "32", "34", "36", "38", "40", "42", "44"];
const TALLAS_CALZADO = ["34", "35", "36", "37", "38", "39", "40", "41", "42", "43", "44", "45"];

type Situacion = "TODAS" | "SIN_ROSTRO" | "SIN_TURNO" | "DOCUMENTOS";
type EstadoFiltro = "ACTIVOS" | "INACTIVOS" | "TODOS";

const nombreBonito = (t: string) => t.replace(/_/g, " ").toLowerCase().replace(/^\w/, (c) => c.toUpperCase());

function edad(fecha: string | null): string | null {
  if (!fecha) return null;
  const n = new Date(fecha + "T00:00:00");
  const h = new Date();
  let a = h.getFullYear() - n.getFullYear();
  if (h.getMonth() < n.getMonth() || (h.getMonth() === n.getMonth() && h.getDate() < n.getDate())) a--;
  return `${a} años`;
}

// ─── Página ─────────────────────────────────────────────────────────────────

export default function TrabajadoresPage() {
  const [personal, setPersonal] = useState<PersonalResponse[]>([]);
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [bancos, setBancos] = useState<BancoDTO[]>([]);
  const [tiposCuenta, setTiposCuenta] = useState<TipoCuentaDTO[]>([]);
  const [roles, setRoles] = useState<RolDTO[]>([]);
  const [tiposPersonal, setTiposPersonal] = useState<TipoPersonalDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [q, setQ] = useState("");
  const [estado, setEstado] = useState<EstadoFiltro>("ACTIVOS");
  const [tipo, setTipo] = useState("");
  const [plantaFiltro, setPlantaFiltro] = useState("");
  const [situacion, setSituacion] = useState<Situacion>("TODAS");

  const [seleccion, setSeleccion] = useState<Set<number>>(new Set());
  const [ficha, setFicha] = useState<number | null>(null);
  const [formulario, setFormulario] = useState<PersonalResponse | "nuevo" | null>(null);
  const [clave, setClave] = useState<PersonalResponse | null>(null);
  const [desactivar, setDesactivar] = useState<PersonalResponse | null>(null);
  const [moverIds, setMoverIds] = useState<number[] | null>(null);
  const [biometriaDe, setBiometriaDe] = useState<number | null>(null);
  const toast = useToast();

  async function loadData() {
    setLoading(true);
    setError(null);
    try {
      const [p, b, t, r, pl, tp] = await Promise.all([fetchPersonal(), fetchBancos(), fetchTiposCuenta(), fetchRoles(), fetchPlantas(), fetchTiposPersonal()]);
      setPersonal(p);
      setBancos(b.filter((x) => x.activo));
      setTiposCuenta(t.filter((x) => x.activo));
      setRoles(r);
      setPlantas(pl);
      setTiposPersonal(tp);
    } catch (e) {
      setError(mensaje(e, "No se pudieron cargar los trabajadores."));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { loadData(); }, []);

  const activos = personal.filter((p) => p.activo);
  const conteo = {
    activos: activos.length,
    inactivos: personal.length - activos.length,
    sinRostro: activos.filter((p) => p.biometria !== "REGISTRADO").length,
    sinTurno: activos.filter((p) => p.turnoId == null).length,
    documentos: activos.filter((p) => !p.documentosCompletos).length,
  };

  const filtrados = useMemo(() => {
    const t = q.trim().toLowerCase();
    return personal
      .filter((p) => estado === "TODOS" || (estado === "ACTIVOS" ? p.activo : !p.activo))
      .filter((p) => !tipo || String(p.tipoPersonalId) === tipo)
      .filter((p) => !plantaFiltro || (plantaFiltro === "SIN" ? p.plantaId == null : String(p.plantaId) === plantaFiltro))
      .filter((p) =>
        situacion === "TODAS" ||
        (situacion === "SIN_ROSTRO" && p.biometria !== "REGISTRADO") ||
        (situacion === "SIN_TURNO" && p.turnoId == null) ||
        (situacion === "DOCUMENTOS" && !p.documentosCompletos))
      .filter((p) => !t
        || p.nombreCompleto.toLowerCase().includes(t)
        || p.numeroDocumento.includes(t)
        || (p.email ?? "").toLowerCase().includes(t)
        || (p.cargoNombre ?? "").toLowerCase().includes(t))
      .sort((a, b) => a.nombreCompleto.localeCompare(b.nombreCompleto, "es"));
  }, [personal, q, estado, tipo, plantaFiltro, situacion]);

  const pag = usePaginacion(filtrados, [q, estado, tipo, plantaFiltro, situacion]);
  const hayFiltros = !!(q || tipo || plantaFiltro || situacion !== "TODAS" || estado !== "ACTIVOS");

  const seleccionados = personal.filter((p) => seleccion.has(p.id));
  const paginaMarcada = pag.visibles.length > 0 && pag.visibles.every((p) => seleccion.has(p.id));

  function alternar(id: number) {
    setSeleccion((x) => { const n = new Set(x); if (n.has(id)) n.delete(id); else n.add(id); return n; });
  }
  function alternarPagina() {
    setSeleccion((x) => {
      const n = new Set(x);
      pag.visibles.forEach((p) => (paginaMarcada ? n.delete(p.id) : n.add(p.id)));
      return n;
    });
  }
  function limpiarFiltros() {
    setQ(""); setTipo(""); setPlantaFiltro(""); setSituacion("TODAS"); setEstado("ACTIVOS");
  }
  function atajo(sit: Situacion) {
    setEstado("ACTIVOS");
    setSituacion((actual) => (actual === sit ? "TODAS" : sit));
  }

  const trabajadorFicha = ficha != null ? personal.find((p) => p.id === ficha) ?? null : null;

  return (
    <div className={s.root}>
      <header className={s.pageHeader}>
        <div>
          <h1 className={s.pageTitle}>Trabajadores</h1>
          <p className={s.pageSubtitle}>
            {loading ? "Cargando…" : `${plural(conteo.activos, "activo", "activos")} · ${plural(conteo.inactivos, "inactivo", "inactivos")}`}
          </p>
        </div>
        <button className={cx(s.btn, s.btnPrimary)} onClick={() => setFormulario("nuevo")}>
          <Plus size={18} aria-hidden /> Nuevo trabajador
        </button>
      </header>

      {/* Atajos: cifras que también filtran */}
      <div className={s.kpis} style={{ marginTop: 0, marginBottom: 16 }}>
        <Atajo icono={<Users size={14} aria-hidden />} valor={conteo.activos} etiqueta="Activos" activo={estado === "ACTIVOS" && situacion === "TODAS" && !hayFiltrosExtra()} onClick={limpiarFiltros} />
        <Atajo icono={<ScanFace size={14} aria-hidden />} valor={conteo.sinRostro} etiqueta="Sin registro facial" aviso={conteo.sinRostro > 0} activo={situacion === "SIN_ROSTRO"} onClick={() => atajo("SIN_ROSTRO")} />
        <Atajo icono={<Clock size={14} aria-hidden />} valor={conteo.sinTurno} etiqueta="Sin turno" activo={situacion === "SIN_TURNO"} onClick={() => atajo("SIN_TURNO")} />
        <Atajo icono={<FileWarning size={14} aria-hidden />} valor={conteo.documentos} etiqueta="Documentos pendientes" aviso={conteo.documentos > 0} activo={situacion === "DOCUMENTOS"} onClick={() => atajo("DOCUMENTOS")} />
      </div>

      {error && (
        <div style={{ marginBottom: 16 }}>
          <ErrorBox>{error} <button className={s.btnLink} onClick={loadData}>Reintentar</button></ErrorBox>
        </div>
      )}

      <div className={s.card}>
        {/* Filtros */}
        <div className={s.toolbar}>
          <div className={s.search} style={{ flex: "1 1 260px" }}>
            <Search size={16} className={s.searchIcon} aria-hidden />
            <input className={cx(s.input, s.searchInput)} placeholder="Buscar por nombre, documento, correo o cargo" aria-label="Buscar trabajador" value={q} onChange={(e) => setQ(e.target.value)} />
          </div>
          <div role="radiogroup" aria-label="Estado" style={{ display: "flex", border: "1px solid var(--line)", borderRadius: 10, overflow: "hidden" }}>
            {([["ACTIVOS", "Activos"], ["INACTIVOS", "Inactivos"], ["TODOS", "Todos"]] as [EstadoFiltro, string][]).map(([k, l]) => (
              <button key={k} type="button" role="radio" aria-checked={estado === k} onClick={() => setEstado(k)}
                style={{ height: 38, padding: "0 12px", border: "none", fontSize: 13, fontWeight: 600, cursor: "pointer",
                  backgroundColor: estado === k ? "var(--color-dark-brown)" : "#FFF", color: estado === k ? "#FFF" : "var(--color-dark-brown)" }}>
                {l}
              </button>
            ))}
          </div>
          <select className={s.input} style={{ width: "auto", minWidth: 150 }} value={tipo} onChange={(e) => setTipo(e.target.value)} aria-label="Filtrar por tipo">
            <option value="">Todos los tipos</option>
            {tiposPersonal.map((tp) => <option key={tp.id} value={tp.id}>{tp.nombre}</option>)}
          </select>
          <select className={s.input} style={{ width: "auto", minWidth: 160 }} value={plantaFiltro} onChange={(e) => setPlantaFiltro(e.target.value)} aria-label="Filtrar por planta">
            <option value="">Todas las plantas</option>
            {plantas.map((pl) => <option key={pl.id} value={pl.id}>{pl.nombre}{pl.activa ? "" : " (inactiva)"}</option>)}
            <option value="SIN">Sin planta</option>
          </select>
          {hayFiltros && <button className={s.btnLink} onClick={limpiarFiltros}><X size={14} aria-hidden /> Limpiar filtros</button>}
        </div>

        {seleccionados.length > 0 && (
          <div className={s.selectionBar} role="region" aria-label="Acciones de selección">
            <span>
              {plural(seleccionados.length, "seleccionado", "seleccionados")}
              {seleccionados.length < filtrados.length && (
                <button className={s.btnLink} style={{ marginLeft: 12 }} onClick={() => setSeleccion(new Set(filtrados.map((p) => p.id)))}>
                  Seleccionar los {filtrados.length} filtrados
                </button>
              )}
            </span>
            <div style={{ display: "flex", gap: 8 }}>
              <button className={cx(s.btn, s.btnSm)} onClick={() => setSeleccion(new Set())}><X size={14} aria-hidden /> Quitar selección</button>
              <button className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={() => setMoverIds(seleccionados.map((p) => p.id))}>
                <ArrowRightLeft size={14} aria-hidden /> Mover a otra planta
              </button>
            </div>
          </div>
        )}

        {loading ? (
          <div style={{ padding: 20 }}><Esqueleto filas={6} alto={48} /></div>
        ) : personal.length === 0 && !error ? (
          <Vacio
            icono={<HardHat size={22} />}
            titulo="Aún no hay trabajadores"
            texto="Registra el primero con sus datos, planta y área. Luego podrá marcar asistencia con la encargada de su planta."
            accion={<button className={cx(s.btn, s.btnPrimary)} onClick={() => setFormulario("nuevo")}><Plus size={18} aria-hidden /> Nuevo trabajador</button>}
          />
        ) : (
          <>
            <div className={s.tableWrap}>
              <table className={s.table}>
                <thead>
                  <tr>
                    <th style={{ width: 40 }}><input type="checkbox" checked={paginaMarcada} onChange={alternarPagina} aria-label="Seleccionar los de esta página" /></th>
                    <th>Trabajador</th>
                    <th>Documento</th>
                    <th>Planta</th>
                    <th>Registro facial</th>
                    <th>Estado</th>
                    <th style={{ width: 84 }}><span className="sr-only">Acciones</span></th>
                  </tr>
                </thead>
                <tbody>
                  {filtrados.length === 0 && (
                    <tr><td colSpan={7} style={{ textAlign: "center", padding: 32, color: "var(--muted)" }}>
                      Ningún trabajador coincide con los filtros. <button className={s.btnLink} onClick={limpiarFiltros}>Limpiar filtros</button>
                    </td></tr>
                  )}
                  {pag.visibles.map((p) => (
                    <tr key={p.id} onClick={() => setFicha(p.id)} style={{ cursor: "pointer" }}>
                      <td onClick={(e) => e.stopPropagation()}>
                        <input type="checkbox" checked={seleccion.has(p.id)} onChange={() => alternar(p.id)} aria-label={`Seleccionar a ${p.nombreCompleto}`} />
                      </td>
                      <td>
                        <div style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 220 }}>
                          <span className={s.avatar} aria-hidden>{iniciales(p.nombreCompleto)}</span>
                          <div style={{ minWidth: 0 }}>
                            <button className={s.listTitle} onClick={(e) => { e.stopPropagation(); setFicha(p.id); }}
                              style={{ border: "none", background: "none", padding: 0, cursor: "pointer", color: "inherit", textAlign: "left", font: "inherit", fontWeight: 600 }}>
                              {p.nombreCompleto}
                            </button>
                            <div className={s.listSub} style={{ fontSize: 12 }}>
                              {p.cargoNombre ? nombreBonito(p.cargoNombre) : "Sin cargo"} · {p.tipoPersonalNombre ?? "Sin tipo"}
                            </div>
                          </div>
                        </div>
                      </td>
                      <td>
                        <div style={{ fontVariantNumeric: "tabular-nums" }}>{p.numeroDocumento}</div>
                        <div className={s.listSub} style={{ fontSize: 12 }}>{TIPO_DOCUMENTO[p.tipoDocumento as keyof typeof TIPO_DOCUMENTO] ?? p.tipoDocumento}</div>
                      </td>
                      <td>
                        {p.plantaNombre ? (
                          <>
                            <div>{p.plantaNombre}</div>
                            <div className={s.listSub} style={{ fontSize: 12 }}>{p.areaNombre ?? "Sin área"} · {p.turnoNombre ?? "sin turno"}</div>
                          </>
                        ) : <span className={cx(s.badge, s.badgeWarn)}>Sin planta</span>}
                      </td>
                      <td onClick={(e) => e.stopPropagation()}>
                        <BiometriaBadge estado={p.biometria} onClick={() => setBiometriaDe(p.id)} />
                      </td>
                      <td>
                        <span className={cx(s.badge, p.activo ? s.badgeOk : s.badgeMuted)}>{p.activo ? "Activo" : "Inactivo"}</span>
                        {p.activo && !p.documentosCompletos && <div style={{ marginTop: 4 }}><span className={cx(s.badge, s.badgeWarn)}>Documentos</span></div>}
                      </td>
                      <td onClick={(e) => e.stopPropagation()}>
                        <div style={{ display: "flex", gap: 2 }}>
                          <button className={s.iconBtn} onClick={() => setFormulario(p)} aria-label={`Editar a ${p.nombreCompleto}`} title="Editar"><Pencil size={15} aria-hidden /></button>
                          <button className={s.iconBtn} onClick={() => setMoverIds([p.id])} aria-label={`Mover a ${p.nombreCompleto} a otra planta`} title="Mover a otra planta"><ArrowRightLeft size={15} aria-hidden /></button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Paginacion p={pag} etiqueta="trabajadores" />
          </>
        )}
      </div>

      {trabajadorFicha && (
        <Ficha
          p={trabajadorFicha}
          onClose={() => setFicha(null)}
          onEditar={() => { setFormulario(trabajadorFicha); setFicha(null); }}
          onMover={() => setMoverIds([trabajadorFicha.id])}
          onClave={() => setClave(trabajadorFicha)}
          onBiometria={() => setBiometriaDe(trabajadorFicha.id)}
          onDesactivar={() => setDesactivar(trabajadorFicha)}
        />
      )}

      {formulario && (
        <FormularioTrabajador
          trabajador={formulario === "nuevo" ? null : formulario}
          plantas={plantas}
          bancos={bancos}
          tiposCuenta={tiposCuenta}
          roles={roles}
          tiposPersonal={tiposPersonal}
          onClose={() => setFormulario(null)}
          onGuardado={async (nuevo) => {
            setFormulario(null);
            await loadData();
            toast.mostrar(nuevo ? "Trabajador creado" : "Cambios guardados");
          }}
        />
      )}

      {clave && <ClaveDrawer trabajador={clave} onClose={() => setClave(null)} />}

      {desactivar && (
        <Confirmar
          titulo={`¿Desactivar a ${desactivar.nombreCompleto}?`}
          texto="Dejará de aparecer en la app de la encargada y no podrá marcar asistencia. Su historial se conserva."
          etiqueta="Desactivar"
          peligro
          onConfirmar={async () => {
            await desactivarPersonal(desactivar.id);
            setDesactivar(null);
            setFicha(null);
            await loadData();
            toast.mostrar("Trabajador desactivado");
          }}
          onCancelar={() => setDesactivar(null)}
        />
      )}

      {moverIds && (
        <MoverPlantaModal
          trabajadores={personal.filter((p) => moverIds.includes(p.id))}
          plantas={plantas.filter((pl) => pl.activa)}
          onClose={() => setMoverIds(null)}
          onMovidos={async () => {
            const n = moverIds.length;
            setMoverIds(null);
            setSeleccion(new Set());
            await loadData();
            toast.mostrar(n === 1 ? "Trabajador movido de planta" : `${n} trabajadores movidos de planta`);
          }}
        />
      )}

      {biometriaDe !== null && (
        <BiometriaModal personalId={biometriaDe} onClose={() => setBiometriaDe(null)} onCambio={loadData} />
      )}

      {toast.nodo}
    </div>
  );

  function hayFiltrosExtra() {
    return !!(q || tipo || plantaFiltro);
  }
}

function Atajo({ icono, valor, etiqueta, activo, aviso, onClick }: {
  icono: ReactNode; valor: number; etiqueta: string; activo: boolean; aviso?: boolean; onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={activo}
      className={s.kpi}
      style={{
        textAlign: "left", cursor: "pointer", font: "inherit", color: "inherit",
        backgroundColor: activo ? "rgba(192,57,43,0.06)" : "#FFF",
        borderColor: activo ? "rgba(192,57,43,0.35)" : undefined,
      }}
    >
      <div className={s.kpiValue} style={{ color: aviso ? "var(--warn-fg)" : undefined }}>{valor}</div>
      <div className={s.kpiLabel}>{icono} {etiqueta}</div>
    </button>
  );
}

// ─── Ficha del trabajador ───────────────────────────────────────────────────

function Dato({ etiqueta, children }: { etiqueta: string; children: ReactNode }) {
  return (
    <div>
      <div style={{ fontSize: 12, color: "var(--muted)" }}>{etiqueta}</div>
      <div style={{ fontSize: 14, marginTop: 2, overflowWrap: "anywhere" }}>{children || "—"}</div>
    </div>
  );
}

function Bloque({ icono, titulo, children }: { icono: ReactNode; titulo: string; children: ReactNode }) {
  return (
    <section>
      <h3 style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 12, fontWeight: 700, color: "var(--muted)", textTransform: "uppercase", letterSpacing: 0.5, marginBottom: 10 }}>
        <span aria-hidden style={{ display: "flex" }}>{icono}</span> {titulo}
      </h3>
      <div style={{ display: "grid", gridTemplateColumns: "repeat(2, minmax(0, 1fr))", gap: "12px 16px" }}>{children}</div>
    </section>
  );
}

function Ficha({ p, onClose, onEditar, onMover, onClave, onBiometria, onDesactivar }: {
  p: PersonalResponse;
  onClose: () => void;
  onEditar: () => void;
  onMover: () => void;
  onClave: () => void;
  onBiometria: () => void;
  onDesactivar: () => void;
}) {
  const [verCuenta, setVerCuenta] = useState(false);
  const cuenta = p.numeroCuenta ?? "";
  const tallas = [p.tallaCamisa && `Camisa ${p.tallaCamisa}`, p.tallaPantalon && `Pantalón ${p.tallaPantalon}`, p.tallaCalzado && `Calzado ${p.tallaCalzado}`].filter(Boolean);

  return (
    <Drawer
      titulo={p.nombreCompleto}
      subtitulo={`${p.cargoNombre ? nombreBonito(p.cargoNombre) : "Sin cargo"} · ${p.tipoPersonalNombre ?? "Sin tipo"}`}
      ancho={560}
      onClose={onClose}
      cabecera={
        <div style={{ display: "flex", gap: 6, flexWrap: "wrap", marginTop: 8 }}>
          <span className={cx(s.badge, p.activo ? s.badgeOk : s.badgeMuted)}>{p.activo ? "Activo" : "Inactivo"}</span>
          <span className={cx(s.badge, p.biometria === "REGISTRADO" ? s.badgeOk : s.badgeWarn)}>{BIOMETRIA[p.biometria].label}</span>
          {!p.documentosCompletos && <span className={cx(s.badge, s.badgeWarn)}><AlertTriangle size={12} aria-hidden /> Documentos pendientes</span>}
        </div>
      }
      acciones={
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap", justifyContent: "space-between", width: "100%" }}>
          {p.activo ? (
            <button type="button" className={cx(s.btn, s.btnSm, s.btnDanger)} onClick={onDesactivar}><Ban size={15} aria-hidden /> Desactivar</button>
          ) : <span />}
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
            <button type="button" className={cx(s.btn, s.btnSm)} onClick={onClave}><KeyRound size={15} aria-hidden /> Contraseña</button>
            <button type="button" className={cx(s.btn, s.btnSm)} onClick={onMover}><ArrowRightLeft size={15} aria-hidden /> Mover</button>
            <button type="button" className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={onEditar}><Pencil size={15} aria-hidden /> Editar</button>
          </div>
        </div>
      }
    >
      <Bloque icono={<Factory size={14} />} titulo="Trabajo">
        <Dato etiqueta="Planta">
          {p.plantaId ? <Link className={s.btnLink} href={`/dashboard/plantas?planta=${p.plantaId}`}>{p.plantaNombre}</Link> : "Sin planta"}
        </Dato>
        <Dato etiqueta="Área">{p.areaNombre}</Dato>
        <Dato etiqueta="Turno">{p.turnoNombre ?? "Sin turno"}</Dato>
        <Dato etiqueta="ARL">{p.arl}</Dato>
        <Dato etiqueta="Acceso al panel">{p.perfilAccesoNombre ?? "Sin acceso"}</Dato>
      </Bloque>

      <Bloque icono={<Mail size={14} />} titulo="Contacto">
        <Dato etiqueta="Correo">{p.email && <a className={s.btnLink} href={`mailto:${p.email}`}>{p.email}</a>}</Dato>
        <Dato etiqueta="Teléfono">{p.telefono && <a className={s.btnLink} href={`tel:${p.telefono}`}><Phone size={13} aria-hidden /> {p.telefono}</a>}</Dato>
        <Dato etiqueta="Dirección"><span style={{ display: "inline-flex", gap: 4, alignItems: "center" }}>{p.direccion && <MapPin size={13} aria-hidden />} {p.direccion}</span></Dato>
        <Dato etiqueta="Nacimiento">{p.fechaNacimiento ? `${new Date(p.fechaNacimiento + "T00:00:00").toLocaleDateString("es-CO", { dateStyle: "medium" })} · ${edad(p.fechaNacimiento)}` : null}</Dato>
      </Bloque>

      <Bloque icono={<Shield size={14} />} titulo="Identidad">
        <Dato etiqueta="Documento">{TIPO_DOCUMENTO[p.tipoDocumento as keyof typeof TIPO_DOCUMENTO] ?? p.tipoDocumento}</Dato>
        <Dato etiqueta="Número"><span style={{ fontVariantNumeric: "tabular-nums" }}>{p.numeroDocumento}</span></Dato>
      </Bloque>

      <Bloque icono={<CreditCard size={14} />} titulo="Pago de nómina">
        <Dato etiqueta="Banco">{p.bancoNombre && nombreBonito(p.bancoNombre)}</Dato>
        <Dato etiqueta="Tipo de cuenta">{p.tipoCuentaBancariaNombre && nombreBonito(p.tipoCuentaBancariaNombre)}</Dato>
        <Dato etiqueta="Número de cuenta">
          {cuenta && (
            <span style={{ display: "inline-flex", alignItems: "center", gap: 6, fontVariantNumeric: "tabular-nums" }}>
              {verCuenta ? cuenta : `•••• ${cuenta.slice(-4)}`}
              <button type="button" className={s.iconBtn} style={{ width: 28, height: 28 }} onClick={() => setVerCuenta((v) => !v)} aria-label={verCuenta ? "Ocultar número de cuenta" : "Mostrar número de cuenta"}>
                {verCuenta ? <EyeOff size={14} aria-hidden /> : <Eye size={14} aria-hidden />}
              </button>
            </span>
          )}
        </Dato>
      </Bloque>

      <DocumentosTrabajador personalId={p.id} />

      <HuellasTrabajador personalId={p.id} />
      <ProximasAsignaciones personalId={p.id} />

      <Bloque icono={<Shirt size={14} />} titulo="Dotación">
        <div style={{ gridColumn: "1 / -1", display: "flex", gap: 6, flexWrap: "wrap" }}>
          {tallas.length ? tallas.map((t) => <span key={t as string} className={cx(s.badge, s.badgeMuted)}>{t}</span>) : <span className={s.listSub}>Sin tallas registradas</span>}
        </div>
      </Bloque>

      <Bloque icono={<ScanFace size={14} />} titulo="App y registro facial">
        <Dato etiqueta="Usuario de la app">{p.usuarioEmail ?? "Sin usuario"}</Dato>
        <Dato etiqueta="Registro facial">
          <button type="button" className={s.btnLink} onClick={onBiometria}>{BIOMETRIA[p.biometria].label} · ver</button>
        </Dato>
      </Bloque>
    </Drawer>
  );
}

// ─── Crear / editar ─────────────────────────────────────────────────────────

function FormularioTrabajador({ trabajador, plantas, bancos, tiposCuenta, roles, tiposPersonal, onClose, onGuardado }: {
  trabajador: PersonalResponse | null;
  plantas: PlantaDTO[];
  bancos: BancoDTO[];
  tiposCuenta: TipoCuentaDTO[];
  roles: RolDTO[];
  tiposPersonal: TipoPersonalDTO[];
  onClose: () => void;
  onGuardado: (nuevo: boolean) => void;
}) {
  const t = trabajador;
  const activas = plantas.filter((pl) => pl.activa);
  const [f, setF] = useState({
    primerNombre: t?.primerNombre ?? "", segundoNombre: t?.segundoNombre ?? "",
    primerApellido: t?.primerApellido ?? "", segundoApellido: t?.segundoApellido ?? "",
    tipoDocumento: t?.tipoDocumento ?? "CEDULA_CIUDADANIA", numeroDocumento: t?.numeroDocumento ?? "",
    email: t?.email ?? "", telefono: t?.telefono ?? "", fechaNacimiento: t?.fechaNacimiento ?? "",
    direccion: t?.direccion ?? "", arl: t?.arl ?? "",
    numeroCuenta: t?.numeroCuenta ?? "",
    tallaCamisa: t?.tallaCamisa ?? "", tallaPantalon: t?.tallaPantalon ?? "", tallaCalzado: t?.tallaCalzado ?? "",
    password: "",
  });
  const [bancoId, setBancoId] = useState<number | "">(t?.bancoId ?? "");
  const [tipoCuentaId, setTipoCuentaId] = useState<number | "">(t?.tipoCuentaBancariaId ?? "");
  const [cargoId, setCargoId] = useState<number | "">(t?.cargoId ?? "");
  const [tipoPersonalId, setTipoPersonalId] = useState<number | "">(t?.tipoPersonalId ?? "");
  const [plantaId, setPlantaId] = useState<number | "">(t?.plantaId ?? (activas.length === 1 ? activas[0].id : ""));
  const [areaId, setAreaId] = useState<number | "">(t?.areaId ?? "");
  const [turnoId, setTurnoId] = useState<number | "">(t?.turnoId ?? "");
  const [areas, setAreas] = useState<AreaDTO[]>([]);
  const [turnos, setTurnos] = useState<TurnoDTO[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const set = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setF((x) => ({ ...x, [k]: e.target.value }));

  useEffect(() => {
    if (!plantaId) { setAreas([]); setTurnos([]); return; }
    Promise.all([fetchAreas(plantaId), fetchTurnos(plantaId)])
      .then(([a, tu]) => {
        setAreas(a);
        setTurnos(tu);
        // Si la planta tiene una sola área activa, se elige sola.
        const activasArea = a.filter((x) => x.activa);
        setAreaId((actual) => actual || (activasArea.length === 1 ? activasArea[0].id : ""));
      })
      .catch(() => { setAreas([]); setTurnos([]); });
  }, [plantaId]);

  function cambiarPlanta(v: string) {
    setPlantaId(v ? Number(v) : "");
    setAreaId("");
    setTurnoId("");
  }

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!t && f.password.length < 8) return setError("La contraseña debe tener al menos 8 caracteres.");
    setGuardando(true);
    const data: PersonalRequest = {
      primerNombre: f.primerNombre.trim(), primerApellido: f.primerApellido.trim(),
      tipoDocumento: f.tipoDocumento, numeroDocumento: f.numeroDocumento.trim(),
      email: f.email.trim(), telefono: f.telefono.trim(), fechaNacimiento: f.fechaNacimiento,
      direccion: f.direccion.trim(), arl: f.arl.trim(),
      bancoId: bancoId as number, tipoCuentaBancariaId: tipoCuentaId as number, numeroCuenta: f.numeroCuenta.trim(),
      tipoPersonalId: tipoPersonalId as number, cargoId: cargoId as number, plantaId: plantaId as number, areaId: areaId as number,
    };
    if (f.segundoNombre.trim()) data.segundoNombre = f.segundoNombre.trim();
    if (f.segundoApellido.trim()) data.segundoApellido = f.segundoApellido.trim();
    if (turnoId) data.turnoId = turnoId;
    if (f.tallaCamisa) data.tallaCamisa = f.tallaCamisa;
    if (f.tallaPantalon) data.tallaPantalon = f.tallaPantalon;
    if (f.tallaCalzado) data.tallaCalzado = f.tallaCalzado;
    if (!t) data.password = f.password;
    try {
      if (t) await actualizarPersonal(t.id, data); else await crearPersonal(data);
      onGuardado(!t);
    } catch (er) {
      setError(mensaje(er, "No se pudo guardar el trabajador."));
      setGuardando(false);
    }
  }

  const fila: React.CSSProperties = { display: "grid", gridTemplateColumns: "repeat(2, minmax(0, 1fr))", gap: 12 };
  const seccion = (icono: ReactNode, titulo: string) => (
    <h3 style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 12, fontWeight: 700, color: "var(--muted)", textTransform: "uppercase", letterSpacing: 0.5, paddingTop: 4 }}>
      <span aria-hidden style={{ display: "flex" }}>{icono}</span> {titulo}
    </h3>
  );
  const cargos = roles.filter((r) => !ROLES_DE_SISTEMA.includes(r.nombre));
  // Solo los activos, más el que ya tenga el trabajador aunque se haya desactivado
  const tiposDisponibles = tiposPersonal.filter((tp) => tp.activo || tp.id === t?.tipoPersonalId);

  return (
    <Drawer
      titulo={t ? "Editar trabajador" : "Nuevo trabajador"}
      subtitulo={t ? t.nombreCompleto : "Los campos con * son obligatorios."}
      ancho={640}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta={t ? "Guardar cambios" : "Crear trabajador"} />}
    >
      {seccion(<UserRound size={14} />, "Datos personales")}
      <div style={fila}>
        <Campo label="Primer nombre" requerido htmlFor="tr-n1"><input id="tr-n1" className={s.input} value={f.primerNombre} onChange={set("primerNombre")} required maxLength={60} /></Campo>
        <Campo label="Segundo nombre" htmlFor="tr-n2"><input id="tr-n2" className={s.input} value={f.segundoNombre} onChange={set("segundoNombre")} maxLength={60} /></Campo>
        <Campo label="Primer apellido" requerido htmlFor="tr-a1"><input id="tr-a1" className={s.input} value={f.primerApellido} onChange={set("primerApellido")} required maxLength={60} /></Campo>
        <Campo label="Segundo apellido" htmlFor="tr-a2"><input id="tr-a2" className={s.input} value={f.segundoApellido} onChange={set("segundoApellido")} maxLength={60} /></Campo>
        <Campo label="Tipo de documento" requerido htmlFor="tr-td">
          <select id="tr-td" className={s.input} value={f.tipoDocumento} onChange={set("tipoDocumento")}>
            {Object.entries(TIPO_DOCUMENTO).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </Campo>
        <Campo label="Número de documento" requerido htmlFor="tr-doc">
          <input id="tr-doc" className={s.input} value={f.numeroDocumento} onChange={set("numeroDocumento")} required maxLength={20} inputMode={f.tipoDocumento === "PASAPORTE" ? "text" : "numeric"} />
        </Campo>
        <Campo label="Fecha de nacimiento" requerido htmlFor="tr-fn" ayuda={edad(f.fechaNacimiento) ?? undefined}>
          <input id="tr-fn" className={s.input} type="date" value={f.fechaNacimiento} onChange={set("fechaNacimiento")} required max={new Date().toISOString().slice(0, 10)} />
        </Campo>
      </div>

      {seccion(<Phone size={14} />, "Contacto")}
      <div style={fila}>
        <Campo label="Correo" requerido htmlFor="tr-em"><input id="tr-em" className={s.input} type="email" value={f.email} onChange={set("email")} required maxLength={150} autoComplete="off" /></Campo>
        <Campo label="Teléfono" requerido htmlFor="tr-tel"><input id="tr-tel" className={s.input} type="tel" inputMode="tel" value={f.telefono} onChange={set("telefono")} required maxLength={20} placeholder="300 123 4567" /></Campo>
        <div style={{ gridColumn: "1 / -1" }}>
          <Campo label="Dirección" requerido htmlFor="tr-dir"><input id="tr-dir" className={s.input} value={f.direccion} onChange={set("direccion")} required maxLength={200} /></Campo>
        </div>
      </div>

      {seccion(<Factory size={14} />, "Planta y cargo")}
      <div style={fila}>
        <Campo label="Planta" requerido htmlFor="tr-pl">
          <select id="tr-pl" className={s.input} value={plantaId} onChange={(e) => cambiarPlanta(e.target.value)} required>
            <option value="">Elige la planta</option>
            {plantas.filter((pl) => pl.activa || pl.id === plantaId).map((pl) => <option key={pl.id} value={pl.id}>{pl.nombre}</option>)}
          </select>
        </Campo>
        <Campo label="Área" requerido htmlFor="tr-ar">
          <select id="tr-ar" className={s.input} value={areaId} onChange={(e) => setAreaId(e.target.value ? Number(e.target.value) : "")} required disabled={!plantaId}>
            <option value="">{!plantaId ? "Primero elige la planta" : areas.some((a) => a.activa) ? "Elige el área" : "La planta no tiene áreas"}</option>
            {areas.filter((a) => a.activa || a.id === areaId).map((a) => <option key={a.id} value={a.id}>{a.nombre}</option>)}
          </select>
        </Campo>
        <Campo label="Turno" htmlFor="tr-tu" ayuda="Opcional. Con turno se calculan llegadas tarde y horas extra.">
          <select id="tr-tu" className={s.input} value={turnoId} onChange={(e) => setTurnoId(e.target.value ? Number(e.target.value) : "")} disabled={!plantaId}>
            <option value="">Sin turno fijo</option>
            {turnos.filter((x) => x.activo || x.id === turnoId).map((x) => <option key={x.id} value={x.id}>{x.nombre} ({x.horaInicio.slice(0, 5)} – {x.horaFin.slice(0, 5)})</option>)}
          </select>
        </Campo>
        <Campo label="ARL" requerido htmlFor="tr-arl">
          <input id="tr-arl" className={s.input} value={f.arl} onChange={set("arl")} required maxLength={100} list="arls" placeholder="Ej: SURA" />
          <datalist id="arls">{["SURA", "Positiva", "Colmena", "Bolívar", "Axa Colpatria", "Liberty", "Equidad", "Alfa"].map((a) => <option key={a} value={a} />)}</datalist>
        </Campo>
        <Campo label="Tipo de personal" requerido htmlFor="tr-tp">
          <select id="tr-tp" className={s.input} value={tipoPersonalId} onChange={(e) => setTipoPersonalId(e.target.value ? Number(e.target.value) : "")} required>
            <option value="">Elige el tipo</option>
            {tiposDisponibles.map((tp) => <option key={tp.id} value={tp.id}>{tp.nombre}{tp.activo ? "" : " (inactivo)"}</option>)}
          </select>
        </Campo>
        <Campo label="Cargo" requerido htmlFor="tr-cg">
          <select id="tr-cg" className={s.input} value={cargoId} onChange={(e) => setCargoId(e.target.value ? Number(e.target.value) : "")} required>
            <option value="">Elige el cargo</option>
            {cargos.map((r) => <option key={r.id} value={r.id}>{nombreBonito(r.nombre)}</option>)}
          </select>
        </Campo>
      </div>

      {seccion(<CreditCard size={14} />, "Pago de nómina")}
      <div style={fila}>
        <Campo label="Banco" requerido htmlFor="tr-bc">
          <select id="tr-bc" className={s.input} value={bancoId} onChange={(e) => setBancoId(e.target.value ? Number(e.target.value) : "")} required>
            <option value="">Elige el banco</option>
            {bancos.map((b) => <option key={b.id} value={b.id}>{nombreBonito(b.nombre)}</option>)}
          </select>
        </Campo>
        <Campo label="Tipo de cuenta" requerido htmlFor="tr-tc">
          <select id="tr-tc" className={s.input} value={tipoCuentaId} onChange={(e) => setTipoCuentaId(e.target.value ? Number(e.target.value) : "")} required>
            <option value="">Elige el tipo</option>
            {tiposCuenta.map((x) => <option key={x.id} value={x.id}>{nombreBonito(x.nombre)}</option>)}
          </select>
        </Campo>
        <div style={{ gridColumn: "1 / -1" }}>
          <Campo label="Número de cuenta" requerido htmlFor="tr-nc">
            <input id="tr-nc" className={s.input} value={f.numeroCuenta} onChange={set("numeroCuenta")} required maxLength={30} inputMode="numeric" autoComplete="off" />
          </Campo>
        </div>
      </div>

      {seccion(<Shirt size={14} />, "Tallas de dotación")}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(3, minmax(0, 1fr))", gap: 12 }}>
        <Campo label="Camisa" htmlFor="tr-tcm">
          <select id="tr-tcm" className={s.input} value={f.tallaCamisa} onChange={set("tallaCamisa")}>
            <option value="">—</option>
            {[...new Set([...TALLAS_CAMISA, f.tallaCamisa].filter(Boolean))].map((x) => <option key={x} value={x}>{x}</option>)}
          </select>
        </Campo>
        <Campo label="Pantalón" htmlFor="tr-tpn">
          <select id="tr-tpn" className={s.input} value={f.tallaPantalon} onChange={set("tallaPantalon")}>
            <option value="">—</option>
            {[...new Set([...TALLAS_PANTALON, f.tallaPantalon].filter(Boolean))].map((x) => <option key={x} value={x}>{x}</option>)}
          </select>
        </Campo>
        <Campo label="Calzado" htmlFor="tr-tcz">
          <select id="tr-tcz" className={s.input} value={f.tallaCalzado} onChange={set("tallaCalzado")}>
            <option value="">—</option>
            {[...new Set([...TALLAS_CALZADO, f.tallaCalzado].filter(Boolean))].map((x) => <option key={x} value={x}>{x}</option>)}
          </select>
        </Campo>
      </div>

      {!t && (
        <>
          {seccion(<KeyRound size={14} />, "Acceso a la app")}
          <CampoClave id="tr-pw" label="Contraseña" valor={f.password} onChange={(v) => setF((x) => ({ ...x, password: v }))}
            ayuda="Mínimo 8 caracteres. Ingresa a la app con su correo y esta contraseña; puede cambiarla desde su perfil." />
        </>
      )}

      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}

function ClaveDrawer({ trabajador, onClose }: { trabajador: PersonalResponse; onClose: () => void }) {
  const [nueva, setNueva] = useState("");
  const [confirmar, setConfirmar] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [listo, setListo] = useState(false);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (nueva.length < 8) return setError("La contraseña debe tener al menos 8 caracteres.");
    if (nueva !== confirmar) return setError("Las contraseñas no coinciden.");
    setGuardando(true);
    setError(null);
    try {
      await asignarPasswordPersonal(trabajador.id, nueva);
      setListo(true);
    } catch (er) {
      setError(mensaje(er, "No se pudo cambiar la contraseña."));
    } finally {
      setGuardando(false);
    }
  }

  if (listo) {
    return (
      <Drawer titulo="Contraseña actualizada" subtitulo={trabajador.nombreCompleto} onClose={onClose}
        acciones={<button type="button" className={cx(s.btn, s.btnPrimary)} onClick={onClose}>Listo</button>}>
        <div className={cx(s.alert, s.alertOk)}>Ya puede ingresar a la app con la nueva contraseña. Compártela por un medio seguro.</div>
      </Drawer>
    );
  }
  return (
    <Drawer titulo="Cambiar contraseña" subtitulo={trabajador.nombreCompleto} onClose={onClose} onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta="Guardar contraseña" />}>
      <CampoClave id="tc-nueva" label="Nueva contraseña" valor={nueva} onChange={setNueva} ayuda="Mínimo 8 caracteres." />
      <CampoClave id="tc-conf" label="Confirmar contraseña" valor={confirmar} onChange={setConfirmar} />
      {error && <ErrorBox>{error}</ErrorBox>}
    </Drawer>
  );
}

// ─── Registro facial ────────────────────────────────────────────────────────

const BIOMETRIA: Record<EstadoBiometria, { label: string; color: string }> = {
  REGISTRADO: { label: "Rostro registrado", color: "#1A6B3C" },
  SIN_REGISTRO: { label: "Sin registro facial", color: "#B0A090" },
  NO_AUTORIZA: { label: "No autorizó", color: "#7C7368" },
  REVOCADO: { label: "Datos eliminados", color: "#C0392B" },
};

function BiometriaBadge({ estado, onClick }: { estado: EstadoBiometria; onClick: () => void }) {
  const { label, color } = BIOMETRIA[estado] ?? BIOMETRIA.SIN_REGISTRO;
  return (
    <button
      onClick={onClick}
      title="Ver registro facial"
      style={{
        display: "inline-flex", alignItems: "center", gap: 4, padding: "2px 8px", borderRadius: 20, border: "none",
        cursor: "pointer", fontSize: 10, fontWeight: 600, color, backgroundColor: `${color}1A`, whiteSpace: "nowrap",
      }}
    >
      <ScanFace size={11} /> {label}
    </button>
  );
}

function BiometriaModal({ personalId, onClose, onCambio }: { personalId: number; onClose: () => void; onCambio: () => void }) {
  const [data, setData] = useState<BiometriaDetalleDTO | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [eliminando, setEliminando] = useState(false);
  const [motivo, setMotivo] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [ampliada, setAmpliada] = useState<string | null>(null);

  useEffect(() => {
    fetchBiometria(personalId).then(setData).catch((e) => setError(e instanceof Error ? e.message : "Error al cargar"));
  }, [personalId]);

  async function eliminar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    try {
      setData(await revocarBiometria(personalId, motivo.trim()));
      setEliminando(false);
      onCambio();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al eliminar los datos");
    } finally {
      setGuardando(false);
    }
  }

  const fecha = (iso: string | null) => iso ? new Date(iso).toLocaleString("es-CO", { dateStyle: "medium", timeStyle: "short" }) : "—";

  return (
    <div
      style={{ position: "fixed", inset: 0, zIndex: 50, display: "flex", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.5)" }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div style={{ backgroundColor: "#FFF", borderRadius: 20, width: "100%", maxWidth: 560, maxHeight: "90vh", overflow: "auto", boxShadow: "0 20px 60px rgba(0,0,0,0.15)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "18px 22px", borderBottom: "1px solid var(--color-beige)" }}>
          <div>
            <h2 style={{ fontSize: 17, fontWeight: 700, color: "var(--color-dark-brown)" }}>Registro facial</h2>
            <p style={{ fontSize: 12, color: "var(--color-gray)" }}>{data?.nombrePersonal ?? "Cargando..."}</p>
          </div>
          <button onClick={onClose} style={{ padding: 8, borderRadius: 10, border: "none", cursor: "pointer", backgroundColor: "transparent" }}>
            <X size={20} style={{ color: "var(--color-gray)" }} />
          </button>
        </div>

        <div style={{ padding: 22, display: "flex", flexDirection: "column", gap: 16 }}>
          {error && <div style={{ padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13 }}>{error}</div>}
          {data && (
            <>
              <div><BiometriaBadge estado={data.estado} onClick={() => {}} /></div>

              {data.estado === "SIN_REGISTRO" && (
                <p style={{ fontSize: 13, color: "var(--color-dark-brown)" }}>
                  La encargada de la planta debe registrar el rostro desde la app, con la autorización firmada del trabajador.
                </p>
              )}

              {data.fechaAutorizacion && (
                <div style={{ fontSize: 13, color: "var(--color-dark-brown)", lineHeight: 1.7 }}>
                  <div><strong>{data.estado === "NO_AUTORIZA" ? "Negativa registrada" : "Autorizó"}:</strong> {fecha(data.fechaAutorizacion)}</div>
                  <div><strong>Registrado por:</strong> {data.registradaPor}</div>
                  <div><strong>Versión del texto:</strong> {data.textoVersion}</div>
                  {data.observacion && <div><strong>Observación:</strong> {data.observacion}</div>}
                  {data.estado === "REVOCADO" && (
                    <div style={{ color: "var(--color-primary)" }}>
                      <strong>Datos eliminados:</strong> {fecha(data.fechaRevocacion)} por {data.revocadaPor}
                    </div>
                  )}
                </div>
              )}

              {data.firmaUrl && (
                <div>
                  <div style={{ fontSize: 12, fontWeight: 600, color: "var(--color-gray)", marginBottom: 6 }}>Firma de la autorización</div>
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img src={data.firmaUrl} alt="Firma" style={{ maxWidth: "100%", maxHeight: 140, border: "1px solid var(--color-beige)", borderRadius: 10 }} />
                </div>
              )}

              {data.fotos.length > 0 && (
                <div>
                  <div style={{ fontSize: 12, fontWeight: 600, color: "var(--color-gray)", marginBottom: 6 }}>Fotos de referencia</div>
                  <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
                    {data.fotos.map((f) => (
                      <button key={f.id} onClick={() => setAmpliada(f.url)} style={{ padding: 0, border: "none", background: "none", cursor: "zoom-in" }}>
                        {/* eslint-disable-next-line @next/next/no-img-element */}
                        <img src={f.url} alt="Referencia" style={{ width: 110, height: 140, objectFit: "cover", borderRadius: 10, border: "1px solid var(--color-beige)" }} />
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {data.estado === "REGISTRADO" && !eliminando && (
                <button
                  onClick={() => setEliminando(true)}
                  style={{ alignSelf: "flex-start", padding: "9px 14px", borderRadius: 12, border: "1px solid var(--color-beige)", backgroundColor: "#FFF", color: "var(--color-primary)", cursor: "pointer", fontSize: 13, fontWeight: 600 }}
                >
                  Eliminar datos biométricos
                </button>
              )}

              {eliminando && (
                <form onSubmit={eliminar} style={{ display: "flex", flexDirection: "column", gap: 10, padding: 14, borderRadius: 12, border: "1px solid rgba(192,57,43,0.3)" }}>
                  <p style={{ fontSize: 13, color: "var(--color-dark-brown)" }}>
                    Úsalo cuando el trabajador revoque su autorización o pida suprimir sus datos. Se borran las fotos de referencia;
                    la autorización firmada se conserva como constancia.
                  </p>
                  <textarea
                    value={motivo}
                    onChange={(e) => setMotivo(e.target.value)}
                    required
                    maxLength={500}
                    rows={2}
                    placeholder="Motivo (ej: el trabajador revocó la autorización por escrito el 10/12/2026)"
                    style={{ width: "100%", padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, boxSizing: "border-box", resize: "vertical" }}
                  />
                  <div style={{ display: "flex", gap: 8, justifyContent: "flex-end" }}>
                    <button type="button" onClick={() => setEliminando(false)} style={{ padding: "8px 14px", borderRadius: 10, border: "1px solid var(--color-beige)", backgroundColor: "#FFF", cursor: "pointer", fontSize: 13 }}>Cancelar</button>
                    <button type="submit" disabled={guardando || !motivo.trim()} style={{ padding: "8px 14px", borderRadius: 10, border: "none", backgroundColor: "var(--color-primary)", color: "#FFF", cursor: "pointer", fontSize: 13, fontWeight: 600 }}>
                      {guardando ? "Eliminando..." : "Eliminar datos"}
                    </button>
                  </div>
                </form>
              )}
            </>
          )}
        </div>
      </div>

      {ampliada && (
        <div onClick={() => setAmpliada(null)} style={{ position: "fixed", inset: 0, zIndex: 60, display: "flex", alignItems: "center", justifyContent: "center", backgroundColor: "rgba(0,0,0,0.8)", cursor: "zoom-out" }}>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={ampliada} alt="Foto de referencia" style={{ maxWidth: "92%", maxHeight: "88vh", borderRadius: 12 }} />
        </div>
      )}
    </div>
  );
}
