"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { Plus, Search, Save, Users, Wallet, CalendarRange } from "lucide-react";
import {
  fetchNominas, crearNomina, fetchPagosTrabajadores, guardarPagoTrabajador, fetchConfigNomina, guardarConfigNomina,
  fetchPlantas, esSuperAdmin, formatoPesos, FORMAS_PAGO_NOMINA,
  type NominaResumenDTO, type PagoTrabajadorDTO, type ConfigNominaDTO, type PlantaDTO, type FormaPagoNomina,
} from "@/lib/api";
import { CampoPesos } from "../finanzas/montos";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { Modal } from "../contratos/comun";
import {
  card, control, etiqueta, th, thDer, td, tdNum, sub, btnPrimario, btnSecundario, cajaError, cajaAviso, filaBorde,
  ESTADO_NOMINA, Badge, fechaLocal, fechaCorta, periodo, err,
} from "./comun";

type Tab = "nominas" | "salarios" | "config";

export default function NominaPage() {
  const [tab, setTab] = useState<Tab>("nominas");
  const superAdmin = useMemo(() => esSuperAdmin(), []);

  useEffect(() => {
    const t = new URLSearchParams(window.location.search).get("tab");
    if (t === "salarios" || t === "config" || t === "nominas") setTab(t);
  }, []);

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Nómina</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Se calcula con la asistencia: días, horas extra, recargos nocturnos y dominicales. Al pagarla, entra al balance como gasto.
        </p>
      </div>

      <div style={{ display: "flex", gap: 6, marginBottom: 18, borderBottom: "1px solid var(--color-beige)", flexWrap: "wrap" }}>
        {([["nominas", "Nóminas"], ["salarios", "Salarios"], ["config", "Configuración"]] as [Tab, string][]).map(([k, l]) => (
          <button key={k} onClick={() => setTab(k)} style={{
            padding: "10px 16px", border: "none", background: "none", cursor: "pointer", fontSize: 14, fontWeight: 600,
            color: tab === k ? "var(--color-primary)" : "var(--color-gray)",
            borderBottom: tab === k ? "2px solid var(--color-primary)" : "2px solid transparent", marginBottom: -1,
          }}>{l}</button>
        ))}
      </div>

      {tab === "nominas" && <NominasTab irASalarios={() => setTab("salarios")} />}
      {tab === "salarios" && <SalariosTab />}
      {tab === "config" && <ConfigTab superAdmin={superAdmin} />}
    </div>
  );
}

// ─── Nóminas ────────────────────────────────────────────────────────────────

function NominasTab({ irASalarios }: { irASalarios: () => void }) {
  const router = useRouter();
  const [nominas, setNominas] = useState<NominaResumenDTO[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState("");
  const [nueva, setNueva] = useState(false);
  const pag = usePaginacion(nominas, "");

  useEffect(() => {
    fetchNominas().then(setNominas).catch((e) => setError(err(e, "No se pudieron cargar las nóminas."))).finally(() => setCargando(false));
  }, []);

  const pendiente = nominas.filter((n) => n.estado !== "PAGADA").reduce((a, n) => a + n.totalNeto, 0);
  const pagadoAnio = nominas.filter((n) => n.estado === "PAGADA" && n.fechaPago?.slice(0, 4) === String(new Date().getFullYear()))
    .reduce((a, n) => a + n.totalNeto, 0);

  return (
    <div>
      {error && <div style={cajaError}>{error}</div>}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(200px, 1fr))", gap: 12, marginBottom: 16 }}>
        <Kpi icono={<Wallet size={18} />} titulo="Por pagar" valor={formatoPesos(pendiente)} nota="Nóminas en borrador o aprobadas" />
        <Kpi icono={<CalendarRange size={18} />} titulo={`Pagado en ${new Date().getFullYear()}`} valor={formatoPesos(pagadoAnio)} nota="Neto entregado a los trabajadores" />
        <div style={{ ...card, padding: 16, display: "flex", flexDirection: "column", justifyContent: "center", gap: 8 }}>
          <button style={btnPrimario} onClick={() => setNueva(true)}><Plus size={16} aria-hidden /> Nueva nómina</button>
          <button style={{ ...btnSecundario, justifyContent: "center" }} onClick={irASalarios}><Users size={15} aria-hidden /> Salarios y tarifas</button>
        </div>
      </div>

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              <th style={th}>Periodo</th><th style={th}>Planta</th><th style={th}>Estado</th><th style={thDer}>Personas</th>
              <th style={thDer}>Devengado</th><th style={thDer}>Neto</th><th style={th}>Pago</th>
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((n) => (
              <tr key={n.id} style={{ ...filaBorde, cursor: "pointer" }} onClick={() => router.push(`/dashboard/nomina/${n.id}`)}>
                <td style={td}>
                  <button onClick={(e) => { e.stopPropagation(); router.push(`/dashboard/nomina/${n.id}`); }}
                    style={{ border: "none", background: "none", padding: 0, cursor: "pointer", fontWeight: 600, fontSize: 13, color: "var(--color-dark-brown)", textAlign: "left" }}>
                    {periodo(n.desde, n.hasta)}
                  </button>
                  <div style={sub}>Creada por {n.creadaPor ?? "—"}</div>
                </td>
                <td style={td}>{n.plantaNombre}</td>
                <td style={td}><Badge color={ESTADO_NOMINA[n.estado].color}>{ESTADO_NOMINA[n.estado].label}</Badge></td>
                <td style={tdNum}>{n.personas}</td>
                <td style={tdNum}>{formatoPesos(n.totalDevengado)}</td>
                <td style={{ ...tdNum, fontWeight: 700 }}>{formatoPesos(n.totalNeto)}</td>
                <td style={td}>{n.fechaPago ? fechaCorta(n.fechaPago) : "—"}</td>
              </tr>
            ))}
            {!cargando && nominas.length === 0 && (
              <tr><td colSpan={7} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>
                Aún no hay nóminas. Antes de crear la primera, asigna el salario o la tarifa de cada trabajador en <b>Salarios</b>.
              </td></tr>
            )}
            {cargando && <tr><td colSpan={7} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>Cargando…</td></tr>}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="nóminas" />
      </div>

      {nueva && <NuevaNominaModal onClose={() => setNueva(false)} onCreada={(id) => router.push(`/dashboard/nomina/${id}`)} />}
    </div>
  );
}

function Kpi({ icono, titulo, valor, nota }: { icono: React.ReactNode; titulo: string; valor: string; nota: string }) {
  return (
    <div style={{ ...card, padding: 16 }}>
      <div style={{ display: "flex", alignItems: "center", gap: 8, color: "var(--color-gray)", fontSize: 12, fontWeight: 600 }}>
        <span aria-hidden style={{ display: "flex" }}>{icono}</span>{titulo}
      </div>
      <div style={{ fontSize: 22, fontWeight: 700, color: "var(--color-dark-brown)", marginTop: 6, fontVariantNumeric: "tabular-nums" }}>{valor}</div>
      <div style={sub}>{nota}</div>
    </div>
  );
}

/** Quincena (1–15 o 16–fin de mes) o un periodo libre; de una planta o de todas. */
function NuevaNominaModal({ onClose, onCreada }: { onClose: () => void; onCreada: (id: number) => void }) {
  const hoy = new Date();
  const [tipo, setTipo] = useState<"QUINCENA" | "LIBRE">("QUINCENA");
  const [mes, setMes] = useState(fechaLocal(hoy).slice(0, 7));
  const [mitad, setMitad] = useState<1 | 2>(hoy.getDate() <= 15 ? 1 : 2);
  const [desde, setDesde] = useState(fechaLocal(new Date(hoy.getFullYear(), hoy.getMonth(), 1)));
  const [hasta, setHasta] = useState(fechaLocal(hoy));
  const [plantaId, setPlantaId] = useState<number | null>(null);
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [error, setError] = useState("");
  const [guardando, setGuardando] = useState(false);

  useEffect(() => { fetchPlantas(true).then(setPlantas).catch(() => setPlantas([])); }, []);

  const rango = useMemo((): [string, string] => {
    if (tipo === "LIBRE") return [desde, hasta];
    const [a, m] = mes.split("-").map(Number);
    const fin = new Date(a, m, 0).getDate();
    return mitad === 1 ? [`${mes}-01`, `${mes}-15`] : [`${mes}-16`, `${mes}-${String(fin).padStart(2, "0")}`];
  }, [tipo, mes, mitad, desde, hasta]);

  async function crear(e: FormEvent) {
    e.preventDefault();
    setError("");
    setGuardando(true);
    try {
      const n = await crearNomina(rango[0], rango[1], plantaId);
      onCreada(n.id);
    } catch (ex) {
      setError(err(ex, "No se pudo crear la nómina."));
      setGuardando(false);
    }
  }

  return (
    <Modal title="Nueva nómina" subtitle="Se calcula con las jornadas cerradas del periodo" onClose={onClose}>
      <form onSubmit={crear} style={{ padding: 22, display: "grid", gap: 14 }}>
        {error && <div style={{ ...cajaError, marginBottom: 0 }}>{error}</div>}
        <div style={{ display: "flex", gap: 8 }}>
          {([["QUINCENA", "Quincena"], ["LIBRE", "Periodo libre"]] as const).map(([k, l]) => (
            <button type="button" key={k} onClick={() => setTipo(k)} aria-pressed={tipo === k}
              style={{ ...btnSecundario, flex: 1, justifyContent: "center", ...(tipo === k ? { borderColor: "var(--color-primary)", color: "var(--color-primary)", backgroundColor: "rgba(192,57,43,0.05)" } : {}) }}>
              {l}
            </button>
          ))}
        </div>
        {tipo === "QUINCENA" ? (
          <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
            <div>
              <label style={etiqueta} htmlFor="nom-mes">Mes</label>
              <input id="nom-mes" type="month" value={mes} onChange={(e) => setMes(e.target.value)} required style={{ ...control, width: "100%" }} />
            </div>
            <div>
              <label style={etiqueta} htmlFor="nom-mitad">Quincena</label>
              <select id="nom-mitad" value={mitad} onChange={(e) => setMitad(Number(e.target.value) as 1 | 2)} style={{ ...control, width: "100%" }}>
                <option value={1}>Primera (1 al 15)</option>
                <option value={2}>Segunda (16 a fin de mes)</option>
              </select>
            </div>
          </div>
        ) : (
          <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
            <div>
              <label style={etiqueta} htmlFor="nom-desde">Desde</label>
              <input id="nom-desde" type="date" value={desde} onChange={(e) => setDesde(e.target.value)} required style={{ ...control, width: "100%" }} />
            </div>
            <div>
              <label style={etiqueta} htmlFor="nom-hasta">Hasta</label>
              <input id="nom-hasta" type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} required style={{ ...control, width: "100%" }} />
            </div>
          </div>
        )}
        <div>
          <label style={etiqueta} htmlFor="nom-planta">Planta</label>
          <select id="nom-planta" value={plantaId ?? ""} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : null)} style={{ ...control, width: "100%" }}>
            <option value="">Todas las plantas</option>
            {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </select>
        </div>
        <p style={{ ...sub, fontSize: 12 }}>Periodo: <b>{periodo(rango[0], rango[1])}</b>. Queda en borrador para revisarla, agregar bonificaciones o descuentos y aprobarla.</p>
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
          <button type="button" style={btnSecundario} onClick={onClose}>Cancelar</button>
          <button type="submit" style={{ ...btnPrimario, opacity: guardando ? 0.6 : 1 }} disabled={guardando}>{guardando ? "Calculando…" : "Calcular nómina"}</button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Salarios y tarifas ─────────────────────────────────────────────────────

function SalariosTab() {
  const [filas, setFilas] = useState<PagoTrabajadorDTO[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState("");
  const [busqueda, setBusqueda] = useState("");
  const [filtro, setFiltro] = useState<"" | "SIN" | FormaPagoNomina>("");

  useEffect(() => {
    fetchPagosTrabajadores().then(setFilas).catch((e) => setError(err(e, "No se pudieron cargar los trabajadores."))).finally(() => setCargando(false));
  }, []);

  const visibles = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return filas
      .filter((f) => !filtro || (filtro === "SIN" ? f.formaPago === null : f.formaPago === filtro))
      .filter((f) => !q || [f.nombre, f.documento, f.cargo, f.planta].some((x) => (x ?? "").toLowerCase().includes(q)));
  }, [filas, busqueda, filtro]);
  const pag = usePaginacion(visibles, `${busqueda}|${filtro}`);
  const sinForma = filas.filter((f) => f.formaPago === null).length;

  const actualizar = (p: PagoTrabajadorDTO) => setFilas((xs) => xs.map((x) => (x.personalId === p.personalId ? p : x)));

  return (
    <div>
      {error && <div style={cajaError}>{error}</div>}
      {sinForma > 0 && (
        <div style={cajaAviso}>
          {sinForma === 1 ? "1 trabajador no tiene" : `${sinForma} trabajadores no tienen`} forma de pago y no entra{sinForma === 1 ? "" : "n"} a la nómina.
        </div>
      )}
      <div style={{ display: "flex", gap: 10, marginBottom: 12, flexWrap: "wrap" }}>
        <div style={{ position: "relative", flex: "1 1 260px" }}>
          <Search size={15} aria-hidden style={{ position: "absolute", left: 11, top: 11, color: "var(--color-gray)" }} />
          <input value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Buscar por nombre, documento, cargo o planta"
            aria-label="Buscar trabajador" style={{ ...control, width: "100%", paddingLeft: 32 }} />
        </div>
        <select value={filtro} onChange={(e) => setFiltro(e.target.value as typeof filtro)} aria-label="Filtrar por forma de pago" style={control}>
          <option value="">Todas las formas de pago</option>
          <option value="SIN">Sin forma de pago</option>
          {FORMAS_PAGO_NOMINA.map((f) => <option key={f.valor} value={f.valor}>{f.texto}</option>)}
        </select>
      </div>
      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              <th style={th}>Trabajador</th><th style={th}>Forma de pago</th><th style={th}>Valor</th><th style={th}>Hora extra propia</th><th style={th}></th>
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((f) => <FilaSalario key={f.personalId} fila={f} onGuardado={actualizar} />)}
            {!cargando && visibles.length === 0 && (
              <tr><td colSpan={5} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>No hay trabajadores con ese filtro.</td></tr>
            )}
            {cargando && <tr><td colSpan={5} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>Cargando…</td></tr>}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="trabajadores" />
      </div>
      <p style={{ ...sub, marginTop: 10, fontSize: 12 }}>
        Salario mensual: se paga el periodo completo, con auxilio de transporte (hasta 2 salarios mínimos) y aportes de salud y pensión.
        Por día u hora: se pagan los días u horas trabajados. La hora extra propia reemplaza el cálculo con recargo de ley.
      </p>
    </div>
  );
}

function FilaSalario({ fila, onGuardado }: { fila: PagoTrabajadorDTO; onGuardado: (p: PagoTrabajadorDTO) => void }) {
  const [forma, setForma] = useState<FormaPagoNomina | null>(fila.formaPago);
  const [valor, setValor] = useState<number | null>(fila.valorPago);
  const [extraPropia, setExtraPropia] = useState<number | null>(fila.valorHoraExtra);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState("");
  const [ok, setOk] = useState(false);

  const cambiado = forma !== fila.formaPago || (forma !== null && (valor !== fila.valorPago || (forma !== "SALARIO" && extraPropia !== fila.valorHoraExtra)));
  const textoValor = FORMAS_PAGO_NOMINA.find((f) => f.valor === forma)?.valorTexto ?? "Valor";

  const guardar = useCallback(async () => {
    setError("");
    setGuardando(true);
    try {
      const p = await guardarPagoTrabajador(fila.personalId, forma, forma ? valor : null, forma && forma !== "SALARIO" ? extraPropia : null);
      onGuardado(p);
      setOk(true);
      setTimeout(() => setOk(false), 2000);
    } catch (e) {
      setError(err(e, "No se pudo guardar."));
    } finally {
      setGuardando(false);
    }
  }, [fila.personalId, forma, valor, extraPropia, onGuardado]);

  return (
    <tr style={filaBorde}>
      <td style={td}>
        <div style={{ fontWeight: 600 }}>{fila.nombre}</div>
        <div style={sub}>{[fila.documento, fila.cargo, fila.planta].filter(Boolean).join(" · ")}</div>
      </td>
      <td style={td}>
        <select value={forma ?? ""} onChange={(e) => setForma((e.target.value || null) as FormaPagoNomina | null)}
          aria-label={`Forma de pago de ${fila.nombre}`} style={{ ...control, minWidth: 150 }}>
          <option value="">Sin forma de pago</option>
          {FORMAS_PAGO_NOMINA.map((f) => <option key={f.valor} value={f.valor}>{f.texto}</option>)}
        </select>
      </td>
      <td style={td}>
        {forma ? <CampoPesos valor={valor} onChange={setValor} ariaLabel={`${textoValor} de ${fila.nombre}`} style={{ minWidth: 140 }} /> : <span style={sub}>—</span>}
      </td>
      <td style={td}>
        {forma && forma !== "SALARIO"
          ? <CampoPesos valor={extraPropia} onChange={setExtraPropia} ariaLabel={`Valor propio de la hora extra de ${fila.nombre}`} style={{ minWidth: 130 }} />
          : <span style={sub}>{forma === "SALARIO" ? "Con recargo de ley" : "—"}</span>}
      </td>
      <td style={{ ...td, textAlign: "right", whiteSpace: "nowrap" }}>
        {cambiado && (
          <button style={{ ...btnPrimario, padding: "7px 12px", opacity: guardando ? 0.6 : 1 }} disabled={guardando} onClick={guardar}>
            <Save size={14} aria-hidden /> {guardando ? "Guardando…" : "Guardar"}
          </button>
        )}
        {ok && !cambiado && <span role="status" style={{ fontSize: 12, color: "#1A6B3C", fontWeight: 600 }}>Guardado</span>}
        {error && <div role="alert" style={{ fontSize: 11, color: "var(--color-primary)", marginTop: 4, maxWidth: 200, whiteSpace: "normal" }}>{error}</div>}
      </td>
    </tr>
  );
}

// ─── Configuración (valores de ley) ─────────────────────────────────────────

const CAMPOS_PCT: [keyof ConfigNominaDTO, string, string][] = [
  ["recargoNocturno", "Recargo nocturno", "Sobre la hora ordinaria, entre la hora de inicio y fin de la noche"],
  ["recargoDominical", "Recargo dominical y festivo", "Ley 2466: 80 % (2025), 90 % (jul. 2026), 100 % (jul. 2027)"],
  ["extraDiurna", "Hora extra diurna", "Recargo sobre la hora ordinaria"],
  ["extraNocturna", "Hora extra nocturna", "Recargo sobre la hora ordinaria"],
  ["salud", "Salud (trabajador)", "Se descuenta del devengado de quien gana salario"],
  ["pension", "Pensión (trabajador)", "Se descuenta del devengado de quien gana salario"],
];

function ConfigTab({ superAdmin }: { superAdmin: boolean }) {
  const [c, setC] = useState<ConfigNominaDTO | null>(null);
  const [error, setError] = useState("");
  const [ok, setOk] = useState(false);
  const [guardando, setGuardando] = useState(false);

  useEffect(() => { fetchConfigNomina().then(setC).catch((e) => setError(err(e, "No se pudo cargar la configuración."))); }, []);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!c) return;
    setError("");
    setOk(false);
    setGuardando(true);
    try {
      setC(await guardarConfigNomina(c));
      setOk(true);
    } catch (ex) {
      setError(err(ex, "No se pudo guardar."));
    } finally {
      setGuardando(false);
    }
  }

  if (!c) return error ? <div style={cajaError}>{error}</div> : <p style={sub}>Cargando…</p>;
  const set = <K extends keyof ConfigNominaDTO>(k: K, v: ConfigNominaDTO[K]) => { setOk(false); setC({ ...c, [k]: v }); };
  const soloLectura = !superAdmin;

  return (
    <form onSubmit={guardar} style={{ ...card, padding: 22, maxWidth: 820 }}>
      {error && <div style={cajaError}>{error}</div>}
      {soloLectura && <div style={cajaAviso}>Solo el super administrador cambia estos valores.</div>}
      <p style={{ ...sub, fontSize: 12, marginBottom: 16 }}>
        Revisa el salario mínimo y el auxilio de transporte cada enero. Los cambios aplican a las nóminas que se calculen o recalculen después.
      </p>
      <fieldset disabled={soloLectura} style={{ border: "none", padding: 0, margin: 0, display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(230px, 1fr))", gap: 16 }}>
        <div>
          <label style={etiqueta} htmlFor="cfg-smmlv">Salario mínimo mensual</label>
          <CampoPesos id="cfg-smmlv" valor={c.salarioMinimo} onChange={(v) => set("salarioMinimo", v ?? 0)} required style={{ width: "100%" }} />
        </div>
        <div>
          <label style={etiqueta} htmlFor="cfg-aux">Auxilio de transporte</label>
          <CampoPesos id="cfg-aux" valor={c.auxilioTransporte} onChange={(v) => set("auxilioTransporte", v ?? 0)} required style={{ width: "100%" }} />
        </div>
        <div>
          <label style={etiqueta} htmlFor="cfg-jornada">Jornada semanal (horas)</label>
          <input id="cfg-jornada" type="number" min={1} max={60} value={c.jornadaSemanal} onChange={(e) => set("jornadaSemanal", Number(e.target.value))} required style={{ ...control, width: "100%" }} />
          <div style={sub}>Ley 2101: 42 h desde julio de 2026</div>
        </div>
        <div>
          <label style={etiqueta} htmlFor="cfg-noche">Horario nocturno</label>
          <div style={{ display: "flex", gap: 8, alignItems: "center" }}>
            <input id="cfg-noche" type="time" value={c.inicioNoche.slice(0, 5)} onChange={(e) => set("inicioNoche", e.target.value)} required aria-label="Inicio de la noche" style={{ ...control, flex: 1 }} />
            <span style={sub}>a</span>
            <input type="time" value={c.finNoche.slice(0, 5)} onChange={(e) => set("finNoche", e.target.value)} required aria-label="Fin de la noche" style={{ ...control, flex: 1 }} />
          </div>
          <div style={sub}>Ley 2466: 7:00 p. m. a 6:00 a. m.</div>
        </div>
        {CAMPOS_PCT.map(([k, l, ayuda]) => (
          <div key={k}>
            <label style={etiqueta} htmlFor={`cfg-${k}`}>{l} (%)</label>
            <input id={`cfg-${k}`} type="number" min={0} max={300} step={0.01} value={c[k] as number}
              onChange={(e) => set(k, Number(e.target.value) as never)} required style={{ ...control, width: "100%" }} />
            <div style={sub}>{ayuda}</div>
          </div>
        ))}
      </fieldset>
      {!soloLectura && (
        <div style={{ display: "flex", justifyContent: "flex-end", alignItems: "center", gap: 12, marginTop: 20 }}>
          {ok && <span role="status" style={{ fontSize: 13, color: "#1A6B3C", fontWeight: 600 }}>Guardado</span>}
          <button type="submit" style={{ ...btnPrimario, opacity: guardando ? 0.6 : 1 }} disabled={guardando}>{guardando ? "Guardando…" : "Guardar cambios"}</button>
        </div>
      )}
    </form>
  );
}
