"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import Link from "next/link";
import { ArrowDownLeft, ArrowUpRight, HandCoins, Pencil, Wallet, Scale, Search } from "lucide-react";
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, Legend } from "recharts";
import {
  fetchBalance, fetchPorCobrar, registrarCobro, fijarSaldoInicial, formatoPesos, FORMAS_PAGO,
  type BalanceDTO, type PorCobrarDTO, type FormaPago,
} from "@/lib/api";
import { CampoPesos } from "./montos";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { SelectorArchivos } from "../_componentes/SelectorArchivos";
import { Modal } from "../contratos/comun";

function fechaLocal(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
const inicioMes = () => { const d = new Date(); return fechaLocal(new Date(d.getFullYear(), d.getMonth(), 1)); };
const fechaCorta = (iso: string | null) => iso ? new Date(iso + "T00:00:00").toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" }) : "—";
const MESES = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
const nombreMes = (ym: string) => `${MESES[Number(ym.slice(5, 7)) - 1]} ${ym.slice(2, 4)}`;
const err = (e: unknown, def: string) => (e instanceof Error ? e.message : def);

const card: React.CSSProperties = { backgroundColor: "#FFF", borderRadius: 16, border: "1px solid var(--color-beige)" };
const control: React.CSSProperties = { padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)", outline: "none" };
const etiqueta: React.CSSProperties = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-dark-brown)", marginBottom: 5 };
const th: React.CSSProperties = { padding: "11px 14px", textAlign: "left", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, whiteSpace: "nowrap" };
const td: React.CSSProperties = { padding: "11px 14px", fontSize: 13, color: "var(--color-dark-brown)", verticalAlign: "top" };
const sub: React.CSSProperties = { fontSize: 11, color: "var(--color-gray)" };
const btnPrimario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 16px", borderRadius: 10, border: "none", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF" };
const btnSecundario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 14px", borderRadius: 10, border: "1px solid var(--color-beige)", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)" };
const cajaError: React.CSSProperties = { padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13, marginBottom: 12 };
const VERDE = "#1A6B3C";
const ROJO = "#C0392B";

/** Balance general: lo que entró por contratos frente a lo que salió en compras, la caja y lo pendiente. */
export function BalanceTab({ superAdmin, version, cambio }: { superAdmin: boolean; version: number; cambio: () => void }) {
  const [desde, setDesde] = useState(inicioMes());
  const [hasta, setHasta] = useState(fechaLocal());
  const [b, setB] = useState<BalanceDTO | null>(null);
  const [porCobrar, setPorCobrar] = useState<PorCobrarDTO[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [cobrando, setCobrando] = useState<PorCobrarDTO | null>(null);
  const [editandoSaldo, setEditandoSaldo] = useState(false);

  const cargar = useCallback(async () => {
    setError(null);
    try {
      const [bal, pc] = await Promise.all([fetchBalance(desde, hasta), fetchPorCobrar()]);
      setB(bal);
      setPorCobrar(pc);
    } catch (e) {
      setError(err(e, "No se pudo cargar el balance"));
    }
  }, [desde, hasta]);
  useEffect(() => { cargar(); }, [cargar, version]);

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "end" }}>
        <div><label htmlFor="bal-desde" style={etiqueta}>Desde</label><input id="bal-desde" type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={control} /></div>
        <div><label htmlFor="bal-hasta" style={etiqueta}>Hasta</label><input id="bal-hasta" type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} style={control} /></div>
        <p style={{ ...sub, flex: "1 1 280px", fontSize: 12 }}>
          Ingresos = cobros recibidos de clientes. Gastos = pagos hechos a proveedores. Lo facturado o comprado sin pagar aparece como pendiente.
        </p>
      </div>

      {error && <div role="alert" style={cajaError}>{error}</div>}

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(200px, 1fr))", gap: 12 }}>
        <Tarjeta icono={<ArrowDownLeft size={18} aria-hidden />} color={VERDE} titulo="Ingresos" valor={b?.ingresos} pie="Cobrado en el periodo" />
        <Tarjeta icono={<ArrowUpRight size={18} aria-hidden />} color={ROJO} titulo="Gastos" valor={b?.gastos} pie="Pagado en el periodo" />
        <Tarjeta icono={<Scale size={18} aria-hidden />} color={b && b.resultado < 0 ? ROJO : VERDE} titulo="Resultado" valor={b?.resultado} pie="Ingresos − gastos" />
        <Tarjeta icono={<Wallet size={18} aria-hidden />} color="#3B82F6" titulo="Caja hoy" valor={b?.caja}
          pie={b?.fechaSaldoInicial ? `Desde saldo inicial de ${formatoPesos(b.saldoInicial)} (${fechaCorta(b.fechaSaldoInicial)})` : "Sin saldo inicial: suma todo lo registrado"}
          accion={superAdmin ? <button onClick={() => setEditandoSaldo(true)} style={{ border: "none", background: "none", cursor: "pointer", color: "var(--color-gray)" }} title="Fijar saldo inicial" aria-label="Fijar saldo inicial"><Pencil size={14} /></button> : undefined} />
      </div>

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", gap: 12 }}>
        <Pendiente titulo="Por cobrar a clientes" valor={b?.porCobrar} vencido={b?.cobrarVencido} />
        <Pendiente titulo="Por pagar a proveedores" valor={b?.porPagar} vencido={b?.pagarVencido} />
      </div>

      <div style={{ ...card, padding: 18 }}>
        <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 12 }}>Ingresos vs gastos (últimos 6 meses)</h3>
        {b && b.meses.some((m) => m.ingresos > 0 || m.gastos > 0) ? (
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={b.meses.map((m) => ({ ...m, nombre: nombreMes(m.mes) }))} barGap={4} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
              <XAxis dataKey="nombre" tick={{ fontSize: 12, fill: "#8B7B6B" }} axisLine={false} tickLine={false} />
              <YAxis tickFormatter={(v) => `$${(Number(v) / 1_000_000).toFixed(1)}M`} tick={{ fontSize: 11, fill: "#8B7B6B" }} axisLine={false} tickLine={false} width={56} />
              <Tooltip formatter={(v, n) => [formatoPesos(Number(v ?? 0)), n === "ingresos" ? "Ingresos" : "Gastos"]} contentStyle={{ borderRadius: 12, fontSize: 12 }} />
              <Legend formatter={(v) => (v === "ingresos" ? "Ingresos" : "Gastos")} wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="ingresos" fill={VERDE} radius={[6, 6, 0, 0]} />
              <Bar dataKey="gastos" fill={ROJO} radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        ) : <p style={{ ...sub, fontSize: 13, textAlign: "center", padding: "50px 0" }}>{b ? "Aún no hay cobros ni pagos registrados." : "Cargando…"}</p>}
      </div>

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(300px, 1fr))", gap: 12 }}>
        <Distribucion titulo="Ingresos por cliente" grupos={b?.ingresosPorCliente ?? []} color={VERDE} vacio="Sin cobros en el periodo" />
        <Distribucion titulo="Gastos por categoría" grupos={b?.gastosPorCategoria ?? []} color={ROJO} vacio="Sin pagos en el periodo" />
      </div>

      <TablaPorCobrar filas={porCobrar} onCobrar={setCobrando} />
      <TablaMovimientos movimientos={b?.movimientos ?? []} cargando={!b} />

      {cobrando && (
        <CobroModal pendiente={cobrando} onClose={() => setCobrando(null)} onGuardado={() => { setCobrando(null); cambio(); cargar(); }} />
      )}
      {editandoSaldo && b && (
        <SaldoInicialModal actual={b} onClose={() => setEditandoSaldo(false)} onGuardado={() => { setEditandoSaldo(false); cargar(); }} />
      )}
    </div>
  );
}

function Tarjeta({ icono, color, titulo, valor, pie, accion }: {
  icono: React.ReactNode; color: string; titulo: string; valor: number | undefined; pie: string; accion?: React.ReactNode;
}) {
  return (
    <div style={{ ...card, padding: 16 }}>
      <div style={{ display: "flex", alignItems: "center", gap: 8, marginBottom: 8 }}>
        <span style={{ padding: 7, borderRadius: 10, backgroundColor: `${color}18`, color, display: "flex" }}>{icono}</span>
        <span style={{ fontSize: 13, fontWeight: 600, color: "var(--color-gray)", flex: 1 }}>{titulo}</span>
        {accion}
      </div>
      <div style={{ fontSize: 22, fontWeight: 700, color: valor !== undefined && valor < 0 ? ROJO : "var(--color-dark-brown)", fontVariantNumeric: "tabular-nums" }}>
        {valor === undefined ? "…" : formatoPesos(valor)}
      </div>
      <div style={{ ...sub, marginTop: 4 }}>{pie}</div>
    </div>
  );
}

function Pendiente({ titulo, valor, vencido }: { titulo: string; valor: number | undefined; vencido: number | undefined }) {
  return (
    <div style={{ ...card, padding: 16, display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12 }}>
      <div>
        <div style={{ fontSize: 13, fontWeight: 600, color: "var(--color-gray)" }}>{titulo}</div>
        <div style={{ fontSize: 18, fontWeight: 700, color: "var(--color-dark-brown)", fontVariantNumeric: "tabular-nums" }}>{valor === undefined ? "…" : formatoPesos(valor)}</div>
      </div>
      {!!vencido && vencido > 0 && (
        <span style={{ fontSize: 12, fontWeight: 700, padding: "4px 10px", borderRadius: 999, backgroundColor: "rgba(192,57,43,0.1)", color: ROJO }}>
          Vencido {formatoPesos(vencido)}
        </span>
      )}
    </div>
  );
}

function Distribucion({ titulo, grupos, color, vacio }: { titulo: string; grupos: { nombre: string; valor: number }[]; color: string; vacio: string }) {
  const max = Math.max(1, ...grupos.map((g) => g.valor));
  const visibles = grupos.slice(0, 8);
  return (
    <div style={{ ...card, padding: 18 }}>
      <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 12 }}>{titulo}</h3>
      {visibles.length === 0 ? <p style={{ ...sub, fontSize: 13, textAlign: "center", padding: "20px 0" }}>{vacio}</p> : (
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          {visibles.map((g) => (
            <div key={g.nombre}>
              <div style={{ display: "flex", justifyContent: "space-between", fontSize: 12, marginBottom: 4 }}>
                <span style={{ fontWeight: 600, color: "var(--color-dark-brown)" }}>{g.nombre}</span>
                <span style={{ color: "var(--color-gray)", fontVariantNumeric: "tabular-nums" }}>{formatoPesos(g.valor)}</span>
              </div>
              <div style={{ height: 6, borderRadius: 999, backgroundColor: "var(--color-beige)" }}>
                <div style={{ height: 6, borderRadius: 999, width: `${(g.valor / max) * 100}%`, backgroundColor: color }} />
              </div>
            </div>
          ))}
          {grupos.length > visibles.length && <p style={sub}>y {grupos.length - visibles.length} más</p>}
        </div>
      )}
    </div>
  );
}

function TablaPorCobrar({ filas, onCobrar }: { filas: PorCobrarDTO[]; onCobrar: (p: PorCobrarDTO) => void }) {
  const pag = usePaginacion(filas, "");
  return (
    <div style={{ ...card, overflowX: "auto" }}>
      <div style={{ padding: "14px 16px 4px" }}>
        <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)" }}>Por cobrar</h3>
        <p style={sub}>Contratos facturados con saldo. Registra cada pago del cliente para que entre a caja.</p>
      </div>
      <table style={{ width: "100%", borderCollapse: "collapse" }}>
        <thead>
          <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
            {["Contrato", "Cliente", "Facturado", "Cobrado", "Saldo", "Vence", ""].map((h) => (
              <th key={h || "acc"} style={["Facturado", "Cobrado", "Saldo"].includes(h) ? { ...th, textAlign: "right" } : th}>{h}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {pag.visibles.map((p) => (
            <tr key={p.contratoId} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
              <td style={td}>
                <Link href={`/dashboard/contratos/${p.contratoId}`} style={{ fontWeight: 600, color: "var(--color-dark-brown)" }}>{p.numeroOrden ?? `#${p.contratoId}`}</Link>
                <div style={sub}>{p.titulo}</div>
              </td>
              <td style={td}>{p.cliente ?? "—"}</td>
              <td style={{ ...td, textAlign: "right", fontVariantNumeric: "tabular-nums" }}>{formatoPesos(p.facturado)}</td>
              <td style={{ ...td, textAlign: "right", fontVariantNumeric: "tabular-nums" }}>{formatoPesos(p.cobrado)}</td>
              <td style={{ ...td, textAlign: "right", fontWeight: 700, fontVariantNumeric: "tabular-nums" }}>{formatoPesos(p.saldo)}</td>
              <td style={{ ...td, color: p.vencido ? ROJO : td.color, fontWeight: p.vencido ? 700 : 400, whiteSpace: "nowrap" }}>
                {fechaCorta(p.vence)}{p.vencido && " · vencido"}
              </td>
              <td style={{ ...td, textAlign: "right" }}>
                <button onClick={() => onCobrar(p)} style={{ ...btnSecundario, padding: "6px 10px", fontSize: 12 }}><HandCoins size={14} aria-hidden /> Registrar cobro</button>
              </td>
            </tr>
          ))}
          {filas.length === 0 && (
            <tr><td colSpan={7} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>No hay facturas pendientes de cobro.</td></tr>
          )}
        </tbody>
      </table>
      <Paginacion p={pag} etiqueta="facturas" />
    </div>
  );
}

function TablaMovimientos({ movimientos, cargando }: { movimientos: BalanceDTO["movimientos"]; cargando: boolean }) {
  const [busqueda, setBusqueda] = useState("");
  const [tipo, setTipo] = useState<"" | "INGRESO" | "GASTO">("");
  const filas = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return movimientos
      .filter((m) => !tipo || m.tipo === tipo)
      .filter((m) => !q || [m.descripcion, m.tercero, m.categoria, m.origen].some((x) => (x ?? "").toLowerCase().includes(q)));
  }, [movimientos, busqueda, tipo]);
  const pag = usePaginacion(filas, `${busqueda}|${tipo}`);

  return (
    <div style={{ ...card, overflowX: "auto" }}>
      <div style={{ padding: "14px 16px 8px", display: "flex", gap: 10, flexWrap: "wrap", alignItems: "center" }}>
        <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginRight: "auto" }}>Movimientos del periodo</h3>
        <div style={{ position: "relative" }}>
          <Search size={14} aria-hidden style={{ position: "absolute", left: 10, top: "50%", transform: "translateY(-50%)", color: "var(--color-gray)" }} />
          <input aria-label="Buscar movimiento" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Buscar…" style={{ ...control, paddingLeft: 30, width: 200 }} />
        </div>
        <select aria-label="Tipo de movimiento" value={tipo} onChange={(e) => setTipo(e.target.value as typeof tipo)} style={control}>
          <option value="">Todos</option>
          <option value="INGRESO">Ingresos</option>
          <option value="GASTO">Gastos</option>
        </select>
      </div>
      <table style={{ width: "100%", borderCollapse: "collapse" }}>
        <thead>
          <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
            {["Fecha", "Concepto", "Cliente / proveedor", "Categoría", "Valor"].map((h) => (
              <th key={h} style={h === "Valor" ? { ...th, textAlign: "right" } : th}>{h}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {pag.visibles.map((m, i) => (
            <tr key={`${m.fecha}-${i}-${m.valor}`} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
              <td style={{ ...td, whiteSpace: "nowrap" }}>{fechaCorta(m.fecha)}</td>
              <td style={td}><div style={{ fontWeight: 600 }}>{m.origen}</div><div style={sub}>{m.descripcion ?? ""}</div></td>
              <td style={td}>{m.tercero ?? "—"}</td>
              <td style={td}>{m.categoria ?? "—"}</td>
              <td style={{ ...td, textAlign: "right", fontWeight: 700, fontVariantNumeric: "tabular-nums", color: m.tipo === "INGRESO" ? VERDE : ROJO, whiteSpace: "nowrap" }}>
                {m.tipo === "INGRESO" ? "+" : "−"} {formatoPesos(m.valor)}
              </td>
            </tr>
          ))}
          {filas.length === 0 && (
            <tr><td colSpan={5} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>
              {cargando ? "Cargando…" : busqueda || tipo ? "Ningún movimiento coincide." : "No hubo cobros ni pagos en este periodo."}
            </td></tr>
          )}
        </tbody>
      </table>
      <Paginacion p={pag} etiqueta="movimientos" />
    </div>
  );
}

function CobroModal({ pendiente, onClose, onGuardado }: { pendiente: PorCobrarDTO; onClose: () => void; onGuardado: () => void }) {
  const [fecha, setFecha] = useState(fechaLocal());
  const [valor, setValor] = useState<number | null>(pendiente.saldo);
  const [formaPago, setFormaPago] = useState<FormaPago>("TRANSFERENCIA");
  const [referencia, setReferencia] = useState("");
  const [comprobante, setComprobante] = useState<File[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!valor || valor <= 0) return setError("Indica el valor recibido.");
    if (valor > pendiente.saldo) return setError(`El cobro supera el saldo pendiente (${formatoPesos(pendiente.saldo)}).`);
    setGuardando(true);
    setError(null);
    try {
      await registrarCobro(pendiente.contratoId, { fecha, valor, formaPago, referencia: referencia.trim() || null }, comprobante[0] ?? null);
      onGuardado();
    } catch (er) {
      setError(err(er, "No se pudo registrar el cobro"));
      setGuardando(false);
    }
  }

  return (
    <Modal title="Registrar cobro" subtitle={`${pendiente.numeroOrden ?? `#${pendiente.contratoId}`} · ${pendiente.cliente ?? ""} · saldo ${formatoPesos(pendiente.saldo)}`} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
          <div><label htmlFor="cobro-fecha" style={etiqueta}>Fecha *</label><input id="cobro-fecha" type="date" value={fecha} max={fechaLocal()} onChange={(e) => setFecha(e.target.value)} required style={{ ...control, width: "100%" }} /></div>
          <div><label htmlFor="cobro-valor" style={etiqueta}>Valor recibido *</label><CampoPesos id="cobro-valor" valor={valor} onChange={setValor} required /></div>
        </div>
        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
          <div>
            <label htmlFor="cobro-forma" style={etiqueta}>Forma de pago *</label>
            <select id="cobro-forma" value={formaPago} onChange={(e) => setFormaPago(e.target.value as FormaPago)} style={{ ...control, width: "100%" }}>
              {(Object.keys(FORMAS_PAGO) as FormaPago[]).map((f) => <option key={f} value={f}>{FORMAS_PAGO[f]}</option>)}
            </select>
          </div>
          <div><label htmlFor="cobro-ref" style={etiqueta}>Referencia</label><input id="cobro-ref" value={referencia} onChange={(e) => setReferencia(e.target.value)} maxLength={80} placeholder="Nº de transferencia" style={{ ...control, width: "100%" }} /></div>
        </div>
        <div>
          <span style={etiqueta}>Comprobante</span>
          <SelectorArchivos archivos={comprobante} onChange={setComprobante} accept=".pdf,.jpg,.jpeg,.png,.webp,.heic" ayuda="Soporte del pago (opcional) · PDF o imagen" />
        </div>
        {error && <div role="alert" style={{ ...cajaError, marginBottom: 0 }}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={btnSecundario}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...btnPrimario, opacity: guardando ? 0.6 : 1 }}>{guardando ? "Guardando…" : "Registrar cobro"}</button>
        </div>
      </form>
    </Modal>
  );
}

function SaldoInicialModal({ actual, onClose, onGuardado }: { actual: BalanceDTO; onClose: () => void; onGuardado: () => void }) {
  const [saldo, setSaldo] = useState<number | null>(actual.saldoInicial ?? null);
  const [fecha, setFecha] = useState(actual.fechaSaldoInicial ?? inicioMes());
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (saldo === null) return setError("Indica el saldo inicial.");
    setGuardando(true);
    setError(null);
    try {
      await fijarSaldoInicial(saldo, fecha);
      onGuardado();
    } catch (er) {
      setError(err(er, "No se pudo guardar el saldo inicial"));
      setGuardando(false);
    }
  }

  return (
    <Modal title="Saldo inicial de caja" subtitle="Lo que había en caja y bancos en una fecha. Desde ahí se suman cobros y se restan pagos." onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
          <div><label htmlFor="saldo-valor" style={etiqueta}>Saldo *</label><CampoPesos id="saldo-valor" valor={saldo} onChange={setSaldo} required autoFocus /></div>
          <div><label htmlFor="saldo-fecha" style={etiqueta}>A la fecha *</label><input id="saldo-fecha" type="date" value={fecha} max={fechaLocal()} onChange={(e) => setFecha(e.target.value)} required style={{ ...control, width: "100%" }} /></div>
        </div>
        <p style={sub}>Los cobros y pagos anteriores a esta fecha no cambian la caja (ya están dentro del saldo).</p>
        {error && <div role="alert" style={{ ...cajaError, marginBottom: 0 }}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={btnSecundario}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...btnPrimario, opacity: guardando ? 0.6 : 1 }}>{guardando ? "Guardando…" : "Guardar"}</button>
        </div>
      </form>
    </Modal>
  );
}
