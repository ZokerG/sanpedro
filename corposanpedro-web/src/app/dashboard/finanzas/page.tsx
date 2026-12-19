"use client";

import { useCallback, useEffect, useMemo, useState, FormEvent } from "react";
import {
  Plus, Check, X, Download, RefreshCw, FileText, Paperclip, Trash2, AlertTriangle, Pencil, Ban, Receipt, Search,
} from "lucide-react";
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from "recharts";
import {
  fetchCompras, fetchComprasPorPagar, fetchCompraDetalle, registrarCompra, editarCompra, reenviarCompra,
  agregarSoportesCompra, aprobarCompra, rechazarCompra, anularCompra, registrarPagoCompra, eliminarPagoCompra,
  fetchResumenFinanzas, fetchProveedores, guardarProveedor, fetchCategoriasGasto, guardarCategoriaGasto,
  fetchConfigFinanzas, guardarConfigFinanzas, fetchPlantas, esSuperAdmin, formatoPesos, FORMAS_PAGO,
  type CompraDTO, type CompraDetalleDTO, type CompraRequest, type EstadoCompra, type EstadoPago, type FormaPago,
  type ProveedorDTO, type CategoriaGastoDTO, type PlantaDTO, type ResumenFinanzasDTO,
} from "@/lib/api";
import { CampoPesos, OPCIONES_IVA, OPCIONES_RETENCION, SelectorPorcentaje, calcularMontos, pct } from "./montos";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { SelectorArchivos } from "../_componentes/SelectorArchivos";
import { BalanceTab } from "./Balance";

// ─── Utilidades y estilos ───────────────────────────────────────────────────

type Tab = "balance" | "compras" | "porPagar" | "resumen" | "config";

function fechaLocal(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
const inicioMes = () => { const d = new Date(); return fechaLocal(new Date(d.getFullYear(), d.getMonth(), 1)); };
const fechaCorta = (iso: string | null) => iso ? new Date(iso.length === 10 ? iso + "T00:00:00" : iso).toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" }) : "—";
const fechaHora = (iso: string | null) => iso ? new Date(iso).toLocaleString("es-CO", { dateStyle: "medium", timeStyle: "short" }) : "—";
const err = (e: unknown, def: string) => (e instanceof Error ? e.message : def);

const ESTADO_COMPRA: Record<EstadoCompra, { label: string; color: string }> = {
  APROBADA: { label: "Aprobada", color: "#1A6B3C" },
  POR_APROBAR: { label: "Por aprobar", color: "#B7791F" },
  RECHAZADA: { label: "Rechazada", color: "#C0392B" },
  ANULADA: { label: "Anulada", color: "#6B7280" },
};
const ESTADO_PAGO: Record<EstadoPago, { label: string; color: string }> = {
  PENDIENTE: { label: "Sin pagar", color: "#6B7280" },
  ABONADA: { label: "Abonada", color: "#3B82F6" },
  PAGADA: { label: "Pagada", color: "#1A6B3C" },
};
const EVENTOS: Record<string, string> = {
  REGISTRADA: "Registró", APROBADA: "Aprobó", RECHAZADA: "Rechazó", EDITADA: "Editó", REENVIADA: "Corrigió y reenvió",
  PAGO: "Registró un pago", PAGO_ELIMINADO: "Eliminó un pago", ANULADA: "Anuló", SOPORTE: "Agregó soportes",
};

const card: React.CSSProperties = { backgroundColor: "#FFF", borderRadius: 16, border: "1px solid var(--color-beige)" };
const control: React.CSSProperties = { padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)", outline: "none" };
const etiqueta: React.CSSProperties = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-dark-brown)", marginBottom: 5 };
const th: React.CSSProperties = { padding: "11px 14px", textAlign: "left", fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, whiteSpace: "nowrap" };
const td: React.CSSProperties = { padding: "11px 14px", fontSize: 13, color: "var(--color-dark-brown)", verticalAlign: "top" };
const sub: React.CSSProperties = { fontSize: 11, color: "var(--color-gray)" };
const btnPrimario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 16px", borderRadius: 10, border: "none", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF" };
const btnSecundario: React.CSSProperties = { display: "inline-flex", alignItems: "center", gap: 6, padding: "9px 14px", borderRadius: 10, border: "1px solid var(--color-beige)", cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "#FFF", color: "var(--color-dark-brown)" };
const cajaError: React.CSSProperties = { padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13, marginBottom: 12 };

function Badge({ color, children }: { color: string; children: React.ReactNode }) {
  return <span style={{ display: "inline-block", padding: "2px 9px", borderRadius: 20, fontSize: 11, fontWeight: 600, backgroundColor: `${color}18`, color, whiteSpace: "nowrap" }}>{children}</span>;
}

function Modal({ titulo, onClose, children, ancho = 520 }: { titulo: string; onClose: () => void; children: React.ReactNode; ancho?: number }) {
  return (
    <div style={{ position: "fixed", inset: 0, zIndex: 60, display: "flex", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.5)" }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div style={{ backgroundColor: "#FFF", borderRadius: 18, width: "100%", maxWidth: ancho, maxHeight: "92vh", overflow: "auto", boxShadow: "0 20px 60px rgba(0,0,0,0.15)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "16px 20px", borderBottom: "1px solid var(--color-beige)" }}>
          <h2 style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>{titulo}</h2>
          <button onClick={onClose} style={{ border: "none", background: "none", cursor: "pointer" }}><X size={18} /></button>
        </div>
        <div style={{ padding: 20 }}>{children}</div>
      </div>
    </div>
  );
}

// ─── Página ─────────────────────────────────────────────────────────────────

export default function FinanzasPage() {
  const [tab, setTab] = useState<Tab>("balance");
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [categorias, setCategorias] = useState<CategoriaGastoDTO[]>([]);
  const [proveedores, setProveedores] = useState<ProveedorDTO[]>([]);
  const [tope, setTope] = useState<number>(1000000);
  const [detalleId, setDetalleId] = useState<number | null>(null);
  const [version, setVersion] = useState(0); // fuerza recarga de las pestañas tras un cambio
  const superAdmin = useMemo(() => esSuperAdmin(), []);

  const cargarCatalogos = useCallback(async () => {
    try {
      const [pl, ca, pr, cf] = await Promise.all([fetchPlantas(), fetchCategoriasGasto(), fetchProveedores(), fetchConfigFinanzas()]);
      setPlantas(pl);
      setCategorias(ca);
      setProveedores(pr);
      setTope(cf.topeAprobacion);
    } catch {
      /* cada pestaña muestra su propio error */
    }
  }, []);

  useEffect(() => {
    cargarCatalogos();
    // Enlaces desde el inicio: ?tab=porPagar o ?compra=ID
    const q = new URLSearchParams(window.location.search);
    const t = q.get("tab");
    if (t === "balance" || t === "porPagar" || t === "resumen" || t === "config" || t === "compras") setTab(t);
    const c = Number(q.get("compra"));
    if (c) setDetalleId(c);
  }, [cargarCatalogos]);

  const cambio = () => setVersion((v) => v + 1);
  const ctx = { plantas, categorias, proveedores, tope, superAdmin, version, abrir: setDetalleId, cambio, recargarCatalogos: cargarCatalogos };

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Finanzas</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Balance de la empresa: lo cobrado a clientes frente a lo pagado en compras. Desde {formatoPesos(tope)} (con IVA) las compras las aprueba el super administrador.
        </p>
      </div>

      <div style={{ display: "flex", gap: 6, marginBottom: 18, borderBottom: "1px solid var(--color-beige)", flexWrap: "wrap" }}>
        {([["balance", "Balance"], ["compras", "Compras"], ["porPagar", "Por pagar"], ["resumen", "Gastos"], ["config", "Configuración"]] as [Tab, string][]).map(([k, l]) => (
          <button key={k} onClick={() => setTab(k)} style={{
            padding: "10px 16px", border: "none", background: "none", cursor: "pointer", fontSize: 14, fontWeight: 600,
            color: tab === k ? "var(--color-primary)" : "var(--color-gray)",
            borderBottom: tab === k ? "2px solid var(--color-primary)" : "2px solid transparent", marginBottom: -1,
          }}>{l}</button>
        ))}
      </div>

      {tab === "balance" && <BalanceTab superAdmin={superAdmin} version={version} cambio={cambio} />}
      {tab === "compras" && <ComprasTab {...ctx} />}
      {tab === "porPagar" && <PorPagarTab {...ctx} />}
      {tab === "resumen" && <ResumenTab {...ctx} />}
      {tab === "config" && <ConfigTab {...ctx} />}

      {detalleId !== null && (
        <DetalleCompra id={detalleId} {...ctx} onClose={() => setDetalleId(null)} />
      )}
    </div>
  );
}

interface Ctx {
  plantas: PlantaDTO[];
  categorias: CategoriaGastoDTO[];
  proveedores: ProveedorDTO[];
  tope: number;
  superAdmin: boolean;
  version: number;
  abrir: (id: number) => void;
  cambio: () => void;
  recargarCatalogos: () => Promise<void>;
}

// ─── Compras ────────────────────────────────────────────────────────────────

function ComprasTab(ctx: Ctx) {
  const [desde, setDesde] = useState(inicioMes());
  const [hasta, setHasta] = useState(fechaLocal());
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [categoriaId, setCategoriaId] = useState<number | "">("");
  const [proveedorId, setProveedorId] = useState<number | "">("");
  const [estado, setEstado] = useState<EstadoCompra | "">("");
  const [estadoPago, setEstadoPago] = useState<EstadoPago | "">("");
  const [q, setQ] = useState("");
  const [filas, setFilas] = useState<CompraDTO[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [nueva, setNueva] = useState(false);
  const [rechazando, setRechazando] = useState<number | null>(null);
  const [motivo, setMotivo] = useState("");
  const [ocupado, setOcupado] = useState<number | null>(null);

  const cargar = useCallback(async () => {
    setError(null);
    try {
      setFilas(await fetchCompras({
        desde, hasta, plantaId: plantaId || null, categoriaId: categoriaId || null, proveedorId: proveedorId || null,
        estado: estado || null, estadoPago: estadoPago || null, q: q.trim() || null,
      }));
    } catch (e) {
      setError(err(e, "No se pudieron cargar las compras"));
    }
  }, [desde, hasta, plantaId, categoriaId, proveedorId, estado, estadoPago, q]);

  useEffect(() => {
    const t = setTimeout(cargar, 250); // la búsqueda no consulta en cada tecla
    return () => clearTimeout(t);
  }, [cargar, ctx.version]);

  async function aprobar(c: CompraDTO) {
    setOcupado(c.id);
    try { await aprobarCompra(c.id); ctx.cambio(); } catch (e) { setError(err(e, "No se pudo aprobar")); } finally { setOcupado(null); }
  }

  async function rechazar(e: FormEvent, c: CompraDTO) {
    e.preventDefault();
    if (!motivo.trim()) return;
    setOcupado(c.id);
    try { await rechazarCompra(c.id, motivo.trim()); setRechazando(null); setMotivo(""); ctx.cambio(); }
    catch (er) { setError(err(er, "No se pudo rechazar")); } finally { setOcupado(null); }
  }

  const total = (filas ?? []).filter((f) => f.estado === "APROBADA").reduce((s, f) => s + f.total, 0);

  const pag = usePaginacion(filas ?? [], [desde, hasta, plantaId, categoriaId, proveedorId, estado, estadoPago, q]);
  return (
    <div>
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 14 }}>
        <div><label style={etiqueta}>Desde</label><input type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={control} /></div>
        <div><label style={etiqueta}>Hasta</label><input type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} style={control} /></div>
        <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={control}>
          <option value="">Todas las plantas</option>
          {ctx.plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
        </select>
        <select value={categoriaId} onChange={(e) => setCategoriaId(e.target.value ? Number(e.target.value) : "")} style={control}>
          <option value="">Todas las categorías</option>
          {ctx.categorias.map((c) => <option key={c.id!} value={c.id!}>{c.nombre}</option>)}
        </select>
        <select value={proveedorId} onChange={(e) => setProveedorId(e.target.value ? Number(e.target.value) : "")} style={control}>
          <option value="">Todos los proveedores</option>
          {ctx.proveedores.map((p) => <option key={p.id!} value={p.id!}>{p.nombre}</option>)}
        </select>
        <select value={estado} onChange={(e) => setEstado(e.target.value as EstadoCompra | "")} style={control}>
          <option value="">Toda aprobación</option>
          {Object.entries(ESTADO_COMPRA).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
        </select>
        <select value={estadoPago} onChange={(e) => setEstadoPago(e.target.value as EstadoPago | "")} style={control}>
          <option value="">Todo pago</option>
          {Object.entries(ESTADO_PAGO).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
        </select>
        <div style={{ position: "relative" }}>
          <Search size={14} style={{ position: "absolute", left: 10, top: 12, color: "var(--color-gray)" }} />
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Descripción, factura o proveedor" style={{ ...control, paddingLeft: 30, width: 240 }} />
        </div>
        <div style={{ flex: 1 }} />
        <button onClick={() => setNueva(true)} style={btnPrimario}><Plus size={16} /> Nueva compra</button>
      </div>

      {error && <div style={cajaError}>{error}</div>}

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Fecha", "Proveedor / descripción", "Planta · categoría", "Total", "Aprobación", "Pago", ""].map((h) => <th key={h} style={th}>{h}</th>)}
            </tr>
          </thead>
          <tbody>
            {filas === null && <tr><td colSpan={7} style={{ ...td, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>Cargando...</td></tr>}
            {filas?.length === 0 && <tr><td colSpan={7} style={{ ...td, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>No hay compras con esos filtros.</td></tr>}
            {pag.visibles.map((c) => (
              <tr key={c.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)", cursor: "pointer" }} onClick={() => ctx.abrir(c.id)}>
                <td style={td}>
                  <div>{fechaCorta(c.fechaCompra)}</div>
                  {c.numeroFactura && <div style={sub}>Fact. {c.numeroFactura}</div>}
                </td>
                <td style={{ ...td, maxWidth: 320 }}>
                  <div style={{ fontWeight: 600 }}>{c.proveedorNombre}</div>
                  <div style={{ ...sub, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{c.descripcion}</div>
                </td>
                <td style={td}>
                  <div>{c.plantaNombre ?? "Gastos generales"}</div>
                  <div style={sub}>{c.categoriaNombre}</div>
                </td>
                <td style={{ ...td, fontWeight: 700, whiteSpace: "nowrap" }}>{formatoPesos(c.total)}</td>
                <td style={td}><Badge color={ESTADO_COMPRA[c.estado].color}>{ESTADO_COMPRA[c.estado].label}</Badge></td>
                <td style={td}>
                  {c.estado === "APROBADA" ? (
                    <>
                      <Badge color={c.vencida ? "#C0392B" : ESTADO_PAGO[c.estadoPago].color}>{c.vencida ? "Vencida" : ESTADO_PAGO[c.estadoPago].label}</Badge>
                      {c.estadoPago === "ABONADA" && <div style={{ ...sub, marginTop: 3 }}>Debe {formatoPesos(c.saldo)}</div>}
                    </>
                  ) : <span style={sub}>—</span>}
                </td>
                <td style={td} onClick={(e) => e.stopPropagation()}>
                  {ctx.superAdmin && c.estado === "POR_APROBAR" && (
                    rechazando === c.id ? (
                      <form onSubmit={(e) => rechazar(e, c)} style={{ display: "flex", gap: 6 }}>
                        <input autoFocus value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={300} placeholder="Motivo del rechazo" style={{ ...control, padding: "6px 10px", width: 180 }} />
                        <button type="submit" disabled={!motivo.trim() || ocupado === c.id} style={{ ...btnPrimario, padding: "6px 10px" }}>Rechazar</button>
                        <button type="button" onClick={() => { setRechazando(null); setMotivo(""); }} style={{ ...btnSecundario, padding: "6px 8px" }}><X size={14} /></button>
                      </form>
                    ) : (
                      <div style={{ display: "flex", gap: 6 }}>
                        <button title="Aprobar" disabled={ocupado === c.id} onClick={() => aprobar(c)} style={{ ...btnSecundario, padding: "6px 10px", color: "#1A6B3C", borderColor: "#1A6B3C55" }}><Check size={15} /> Aprobar</button>
                        <button title="Rechazar" onClick={() => setRechazando(c.id)} style={{ ...btnSecundario, padding: "6px 8px", color: "var(--color-primary)" }}><X size={15} /></button>
                      </div>
                    )
                  )}
                </td>
              </tr>
            ))}
            {filas && filas.length > 0 && (
              <tr style={{ backgroundColor: "rgba(240,237,232,0.4)" }}>
                <td style={{ ...td, fontWeight: 700 }} colSpan={3}>{filas.length} compra(s) · aprobado en el período</td>
                <td style={{ ...td, fontWeight: 700 }} colSpan={4}>{formatoPesos(total)}</td>
              </tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="compras" />
      </div>

      {nueva && <CompraModal {...ctx} onClose={() => setNueva(false)} onGuardada={(c) => { setNueva(false); ctx.cambio(); ctx.abrir(c.id); }} />}
    </div>
  );
}

// ─── Formulario de compra (nueva, editar o corregir y reenviar) ─────────────

function sumarDias(fecha: string, dias: number): string {
  const d = new Date(fecha + "T00:00:00");
  d.setDate(d.getDate() + dias);
  return fechaLocal(d);
}

const PLAZOS: { label: string; dias: number | null }[] = [
  { label: "De contado", dias: 0 }, { label: "15 días", dias: 15 }, { label: "30 días", dias: 30 },
  { label: "60 días", dias: 60 }, { label: "Otra fecha", dias: null },
];

function CompraModal({ compra, modo = "nueva", onClose, onGuardada, ...ctx }: Ctx & {
  compra?: CompraDTO; modo?: "nueva" | "editar" | "reenviar"; onClose: () => void; onGuardada: (c: CompraDTO) => void;
}) {
  const [fechaCompra, setFechaCompra] = useState(compra?.fechaCompra ?? fechaLocal());
  const [proveedorId, setProveedorId] = useState<number | "">(compra?.proveedorId ?? "");
  const [plantaId, setPlantaId] = useState<number | "">(compra?.plantaId ?? "");
  const [categoriaId, setCategoriaId] = useState<number | "">(compra?.categoriaId ?? "");
  const [descripcion, setDescripcion] = useState(compra?.descripcion ?? "");
  const [numeroFactura, setNumeroFactura] = useState(compra?.numeroFactura ?? "");

  // Montos: al editar se parte de la base guardada (valor sin IVA) para no alterar el cálculo.
  const tramosIniciales = compra?.tramosIva?.length ? compra.tramosIva : null;
  const [varias, setVarias] = useState(!!tramosIniciales);
  const [valor, setValor] = useState<number | null>(compra ? compra.subtotal : null);
  const [ivaIncluido, setIvaIncluido] = useState(!compra);
  const [ivaPct, setIvaPct] = useState<number>(compra ? compra.ivaPorcentaje ?? (compra.subtotal > 0 ? Math.round((compra.iva / compra.subtotal) * 10000) / 100 : 0) : 19);
  const [tramos, setTramos] = useState<{ base: number | null; porcentaje: number }[]>(
    tramosIniciales ?? [{ base: null, porcentaje: 19 }, { base: null, porcentaje: 0 }],
  );
  const [retPct, setRetPct] = useState<number>(compra?.retencionPorcentaje ?? 0);

  const [plazo, setPlazo] = useState<number | null>(() => {
    if (!compra?.fechaVencimiento) return 0;
    const dias = Math.round((new Date(compra.fechaVencimiento).getTime() - new Date(compra.fechaCompra).getTime()) / 86400000);
    return [15, 30, 60].includes(dias) ? dias : null;
  });
  const [fechaVencimiento, setFechaVencimiento] = useState(compra?.fechaVencimiento ?? "");
  const [formaPago, setFormaPago] = useState<FormaPago>(compra?.formaPago ?? "TRANSFERENCIA");
  const [soportes, setSoportes] = useState<File[]>([]);
  const [nuevoProveedor, setNuevoProveedor] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const tramosValidos = tramos.filter((t) => t.base != null && t.base > 0).map((t) => ({ base: t.base!, porcentaje: t.porcentaje }));
  const m = calcularMontos(valor ?? 0, ivaIncluido, ivaPct, varias ? tramosValidos : null, retPct);
  const totalCambia = !compra || m.total !== compra.total;
  const iraAprobacion = !ctx.superAdmin && m.total >= ctx.tope && (modo !== "editar" || totalCambia);
  const vence = plazo === null ? fechaVencimiento : plazo === 0 ? null : sumarDias(fechaCompra, plazo);

  // Inactivos no se eligen, salvo el que ya tenía la compra
  const proveedores = ctx.proveedores.filter((p) => p.activo || p.id === compra?.proveedorId);
  const categorias = ctx.categorias.filter((c) => c.activa || c.id === compra?.categoriaId);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!proveedorId || !categoriaId) return;
    if (m.total <= 0) return setError(varias ? "Escribe la base de al menos una tarifa." : "Escribe el valor de la compra.");
    if (plazo === null && !fechaVencimiento) return setError("Elige la fecha de vencimiento.");
    setGuardando(true);
    setError(null);
    const datos: CompraRequest = {
      fechaCompra, proveedorId, plantaId: plantaId || null, categoriaId, descripcion: descripcion.trim(),
      numeroFactura: numeroFactura.trim() || null,
      valor: varias ? null : valor ?? 0,
      ivaIncluido: !varias && ivaIncluido,
      ivaPorcentaje: varias ? null : ivaPct,
      tramosIva: varias ? tramosValidos : null,
      retencionPorcentaje: retPct,
      fechaVencimiento: vence, formaPago,
    };
    try {
      const c = modo === "nueva" ? await registrarCompra(datos, soportes)
        : modo === "editar" ? await editarCompra(compra!.id, datos)
        : await reenviarCompra(compra!.id, datos);
      onGuardada(c);
    } catch (er) {
      setError(err(er, "No se pudo guardar la compra"));
    } finally {
      setGuardando(false);
    }
  }

  const titulo = modo === "nueva" ? "Nueva compra" : modo === "editar" ? "Editar compra" : "Corregir y reenviar";
  const grupo: React.CSSProperties = { gridColumn: "1 / -1", border: "1px solid var(--color-beige)", borderRadius: 14, padding: 16, display: "grid", gridTemplateColumns: "1fr 1fr", gap: 14 };
  const tituloGrupo: React.CSSProperties = { gridColumn: "1 / -1", fontSize: 12, fontWeight: 700, color: "#7A6650", textTransform: "uppercase", letterSpacing: 0.5 };
  const chip = (activo: boolean): React.CSSProperties => ({
    padding: "8px 12px", borderRadius: 999, fontSize: 13, fontWeight: 600, cursor: "pointer",
    border: activo ? "1px solid var(--color-primary)" : "1px solid #E2DCD2",
    backgroundColor: activo ? "rgba(192,57,43,0.08)" : "#FFF", color: activo ? "var(--color-primary)" : "var(--color-dark-brown)",
  });
  const fila = (label: string, v: string, fuerte = false, color?: string) => (
    <div style={{ display: "flex", justifyContent: "space-between", fontSize: fuerte ? 15 : 13, fontWeight: fuerte ? 700 : 400, color: color ?? "var(--color-dark-brown)", padding: "3px 0" }}>
      <span>{label}</span><span style={{ fontVariantNumeric: "tabular-nums" }}>{v}</span>
    </div>
  );

  return (
    <Modal titulo={titulo} onClose={onClose} ancho={680}>
      <form onSubmit={guardar} style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 14 }}>
        {modo === "reenviar" && compra?.motivoRechazo && (
          <div style={{ gridColumn: "1 / -1", ...cajaError, marginBottom: 0 }}>Motivo del rechazo: {compra.motivoRechazo}</div>
        )}

        {/* ─── Qué y a quién ─── */}
        <div style={grupo}>
          <div style={tituloGrupo}>Compra</div>
          <div>
            <label style={etiqueta} htmlFor="cp-prov">Proveedor * <button type="button" onClick={() => setNuevoProveedor(true)} style={{ border: "none", background: "none", color: "var(--color-primary)", cursor: "pointer", fontSize: 12, fontWeight: 600 }}>+ Nuevo</button></label>
            <select id="cp-prov" required value={proveedorId} onChange={(e) => setProveedorId(e.target.value ? Number(e.target.value) : "")} style={{ ...control, width: "100%", height: 42 }}>
              <option value="">Elige el proveedor</option>
              {proveedores.map((p) => <option key={p.id!} value={p.id!}>{p.nombre}{p.nit ? ` · ${p.nit}` : ""}</option>)}
            </select>
          </div>
          <div>
            <label style={etiqueta} htmlFor="cp-fecha">Fecha de la factura *</label>
            <input id="cp-fecha" type="date" required value={fechaCompra} max={fechaLocal()} onChange={(e) => setFechaCompra(e.target.value)} style={{ ...control, width: "100%", height: 42 }} />
          </div>
          <div style={{ gridColumn: "1 / -1" }}>
            <label style={etiqueta} htmlFor="cp-desc">Qué se compró *</label>
            <input id="cp-desc" required maxLength={300} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} placeholder="Ej: 20 bultos de cemento" style={{ ...control, width: "100%", height: 42 }} />
          </div>
          <div>
            <label style={etiqueta} htmlFor="cp-cat">Categoría *</label>
            <select id="cp-cat" required value={categoriaId} onChange={(e) => setCategoriaId(e.target.value ? Number(e.target.value) : "")} style={{ ...control, width: "100%", height: 42 }}>
              <option value="">Elige la categoría</option>
              {categorias.map((c) => <option key={c.id!} value={c.id!}>{c.nombre}</option>)}
            </select>
          </div>
          <div>
            <label style={etiqueta} htmlFor="cp-planta">Planta</label>
            <select id="cp-planta" value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={{ ...control, width: "100%", height: 42 }}>
              <option value="">Gastos generales (sin planta)</option>
              {ctx.plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
            </select>
          </div>
          <div>
            <label style={etiqueta} htmlFor="cp-fact">N.° de factura</label>
            <input id="cp-fact" maxLength={60} value={numeroFactura} onChange={(e) => setNumeroFactura(e.target.value)} placeholder="Opcional" style={{ ...control, width: "100%", height: 42 }} />
          </div>
        </div>

        {/* ─── Valor ─── */}
        <div style={grupo}>
          <div style={{ ...tituloGrupo, display: "flex", justifyContent: "space-between", textTransform: "none", letterSpacing: 0 }}>
            <span style={{ textTransform: "uppercase", letterSpacing: 0.5 }}>Valor</span>
            <button type="button" onClick={() => setVarias((v) => !v)} style={{ border: "none", background: "none", color: "var(--color-primary)", cursor: "pointer", fontSize: 13, fontWeight: 600 }}>
              {varias ? "Usar una sola tarifa" : "Factura con varias tarifas de IVA"}
            </button>
          </div>

          {!varias ? (
            <>
              <div style={{ gridColumn: "1 / -1" }}>
                <label style={etiqueta} htmlFor="cp-valor">{ivaIncluido ? "Valor total de la factura *" : "Valor antes de IVA *"}</label>
                <CampoPesos id="cp-valor" valor={valor} onChange={setValor} required autoFocus={modo === "nueva"} />
                <div style={{ display: "flex", gap: 6, marginTop: 8 }} role="radiogroup" aria-label="El valor">
                  <button type="button" role="radio" aria-checked={ivaIncluido} style={chip(ivaIncluido)} onClick={() => setIvaIncluido(true)}>Ya incluye IVA</button>
                  <button type="button" role="radio" aria-checked={!ivaIncluido} style={chip(!ivaIncluido)} onClick={() => setIvaIncluido(false)}>Es antes de IVA</button>
                </div>
              </div>
              <div>
                <label style={etiqueta} htmlFor="cp-iva">IVA</label>
                <SelectorPorcentaje id="cp-iva" valor={ivaPct} onChange={setIvaPct} opciones={OPCIONES_IVA} />
              </div>
            </>
          ) : (
            <div style={{ gridColumn: "1 / -1", display: "flex", flexDirection: "column", gap: 8 }}>
              <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr 34px", gap: 8, fontSize: 12, fontWeight: 600, color: "#7A6650" }}>
                <span>Base (antes de IVA)</span><span>IVA</span><span />
              </div>
              {tramos.map((t, i) => (
                <div key={i} style={{ display: "grid", gridTemplateColumns: "1fr 1fr 34px", gap: 8, alignItems: "center" }}>
                  <CampoPesos valor={t.base} ariaLabel={`Base de la tarifa ${i + 1}`} onChange={(v) => setTramos((x) => x.map((y, j) => (j === i ? { ...y, base: v } : y)))} />
                  <SelectorPorcentaje valor={t.porcentaje} ariaLabel={`IVA de la tarifa ${i + 1}`} opciones={OPCIONES_IVA} onChange={(v) => setTramos((x) => x.map((y, j) => (j === i ? { ...y, porcentaje: v } : y)))} />
                  <button type="button" aria-label={`Quitar tarifa ${i + 1}`} disabled={tramos.length <= 1} onClick={() => setTramos((x) => x.filter((_, j) => j !== i))}
                    style={{ width: 34, height: 34, border: "none", borderRadius: 8, background: "none", cursor: tramos.length > 1 ? "pointer" : "not-allowed", color: "#7A6650", opacity: tramos.length > 1 ? 1 : 0.3 }}>
                    <Trash2 size={15} />
                  </button>
                </div>
              ))}
              {tramos.length < 10 && (
                <button type="button" onClick={() => setTramos((x) => [...x, { base: null, porcentaje: 19 }])} style={{ alignSelf: "flex-start", border: "none", background: "none", color: "var(--color-primary)", cursor: "pointer", fontSize: 13, fontWeight: 600, padding: 0 }}>
                  + Agregar tarifa
                </button>
              )}
            </div>
          )}

          <div style={varias ? { gridColumn: "1 / -1" } : undefined}>
            <label style={etiqueta} htmlFor="cp-ret">Retención</label>
            <SelectorPorcentaje id="cp-ret" valor={retPct} onChange={setRetPct} opciones={OPCIONES_RETENCION} />
          </div>

          {/* Desglose en vivo */}
          <div style={{ gridColumn: "1 / -1", borderRadius: 12, padding: "12px 14px", backgroundColor: iraAprobacion ? "rgba(240,165,0,0.12)" : "#FBF8F3" }} aria-live="polite">
            {fila("Base", formatoPesos(m.subtotal))}
            {fila(varias ? "IVA" : `IVA ${pct(ivaPct)}`, formatoPesos(m.iva))}
            {fila("Total factura", formatoPesos(m.total), true)}
            {m.retencion > 0 && (
              <>
                {fila(`Retención ${pct(retPct)}`, `− ${formatoPesos(m.retencion)}`, false, "#7A6650")}
                {fila("A pagar al proveedor", formatoPesos(m.totalAPagar), true, "var(--color-green)")}
              </>
            )}
            {iraAprobacion && (
              <div style={{ marginTop: 8, fontSize: 13, color: "#7F5300", display: "flex", gap: 6, alignItems: "center" }}>
                <AlertTriangle size={14} /> Llega al tope de {formatoPesos(ctx.tope)}: quedará por aprobar.
              </div>
            )}
          </div>
        </div>

        {/* ─── Pago ─── */}
        <div style={grupo}>
          <div style={tituloGrupo}>Pago</div>
          <div style={{ gridColumn: "1 / -1" }}>
            <span style={etiqueta}>Plazo</span>
            <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }} role="radiogroup" aria-label="Plazo de pago">
              {PLAZOS.map((p) => (
                <button key={p.label} type="button" role="radio" aria-checked={plazo === p.dias} style={chip(plazo === p.dias)}
                  onClick={() => { setPlazo(p.dias); if (p.dias === null && !fechaVencimiento) setFechaVencimiento(sumarDias(fechaCompra, 30)); }}>
                  {p.label}
                </button>
              ))}
            </div>
            {plazo === null ? (
              <input type="date" aria-label="Fecha de vencimiento" value={fechaVencimiento} min={fechaCompra} onChange={(e) => setFechaVencimiento(e.target.value)} style={{ ...control, height: 42, marginTop: 8 }} />
            ) : vence ? (
              <p style={{ ...sub, fontSize: 12, marginTop: 8, color: "#7A6650" }}>Vence el {fechaCorta(vence)}</p>
            ) : null}
          </div>
          <div>
            <label style={etiqueta} htmlFor="cp-forma">Forma de pago *</label>
            <select id="cp-forma" value={formaPago} onChange={(e) => setFormaPago(e.target.value as FormaPago)} style={{ ...control, width: "100%", height: 42 }}>
              {Object.entries(FORMAS_PAGO).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
            </select>
          </div>
          {modo === "nueva" && (
            <div>
              <label style={etiqueta} htmlFor="cp-sop">Soportes (factura, cotización)</label>
              <SelectorArchivos id="cp-sop" multiple accept=".pdf,image/*" archivos={soportes} onChange={setSoportes} ayuda="PDF o imagen" />
            </div>
          )}
        </div>

        {error && <div style={{ gridColumn: "1 / -1", ...cajaError, marginBottom: 0 }} role="alert">{error}</div>}
        <div style={{ gridColumn: "1 / -1", display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={btnSecundario}>Cancelar</button>
          <button type="submit" disabled={guardando || m.total <= 0} style={{ ...btnPrimario, opacity: guardando || m.total <= 0 ? 0.6 : 1 }}>
            {guardando ? "Guardando..." : modo === "reenviar" ? "Reenviar" : `Guardar · ${formatoPesos(m.total)}`}
          </button>
        </div>
      </form>
      {nuevoProveedor && (
        <ProveedorModal onClose={() => setNuevoProveedor(false)} onGuardado={async (p) => {
          setNuevoProveedor(false);
          await ctx.recargarCatalogos();
          setProveedorId(p.id!);
        }} />
      )}
    </Modal>
  );
}

// ─── Detalle de compra (panel lateral) ──────────────────────────────────────

function DetalleCompra({ id, onClose, ...ctx }: Ctx & { id: number; onClose: () => void }) {
  const [d, setD] = useState<CompraDetalleDTO | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editar, setEditar] = useState<"editar" | "reenviar" | null>(null);
  const [pagando, setPagando] = useState(false);
  const [anulando, setAnulando] = useState(false);
  const [motivo, setMotivo] = useState("");
  const [ocupado, setOcupado] = useState(false);

  const cargar = useCallback(async () => {
    try { setD(await fetchCompraDetalle(id)); setError(null); } catch (e) { setError(err(e, "No se pudo cargar la compra")); }
  }, [id]);
  useEffect(() => { cargar(); }, [cargar]);

  async function accion(f: () => Promise<unknown>) {
    setOcupado(true);
    setError(null);
    try { await f(); await cargar(); ctx.cambio(); } catch (e) { setError(err(e, "No se pudo completar la acción")); } finally { setOcupado(false); }
  }

  const c = d?.compra;
  return (
    <div style={{ position: "fixed", inset: 0, zIndex: 55, backgroundColor: "rgba(0,0,0,0.35)" }} onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <aside style={{ position: "absolute", right: 0, top: 0, bottom: 0, width: "100%", maxWidth: 560, backgroundColor: "#FFF", overflow: "auto", boxShadow: "-10px 0 40px rgba(0,0,0,0.12)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "16px 20px", borderBottom: "1px solid var(--color-beige)", position: "sticky", top: 0, backgroundColor: "#FFF", zIndex: 1 }}>
          <h2 style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>Compra #{id}</h2>
          <button onClick={onClose} style={{ border: "none", background: "none", cursor: "pointer" }}><X size={18} /></button>
        </div>
        <div style={{ padding: 20 }}>
          {error && <div style={cajaError}>{error}</div>}
          {!c ? <p style={sub}>Cargando...</p> : (
            <>
              <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 10 }}>
                <Badge color={ESTADO_COMPRA[c.estado].color}>{ESTADO_COMPRA[c.estado].label}</Badge>
                {c.estado === "APROBADA" && <Badge color={c.vencida ? "#C0392B" : ESTADO_PAGO[c.estadoPago].color}>{c.vencida ? "Vencida" : ESTADO_PAGO[c.estadoPago].label}</Badge>}
              </div>
              <div style={{ fontSize: 17, fontWeight: 700, color: "var(--color-dark-brown)" }}>{c.proveedorNombre}</div>
              <div style={{ fontSize: 13, color: "var(--color-dark-brown)", marginTop: 4 }}>{c.descripcion}</div>
              {c.estado === "RECHAZADA" && c.motivoRechazo && <div style={{ ...cajaError, marginTop: 10 }}>Rechazada: {c.motivoRechazo}</div>}

              <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10, marginTop: 14, fontSize: 13 }}>
                {[
                  ["Fecha", fechaCorta(c.fechaCompra)], ["Factura", c.numeroFactura ?? "—"],
                  ["Planta", c.plantaNombre ?? "Gastos generales"], ["Categoría", c.categoriaNombre],
                  ["Base", formatoPesos(c.subtotal)],
                  [c.tramosIva.length ? "IVA (varias tarifas)" : c.ivaPorcentaje != null ? `IVA ${pct(c.ivaPorcentaje)}` : "IVA", formatoPesos(c.iva)],
                  ["Total", formatoPesos(c.total)],
                  [c.retencion > 0 ? `Retención ${pct(c.retencionPorcentaje)}` : "Retención", c.retencion > 0 ? `− ${formatoPesos(c.retencion)}` : "—"],
                  ["A pagar", formatoPesos(c.totalAPagar)], ["Saldo", formatoPesos(c.saldo)],
                  ...(c.tramosIva.length ? c.tramosIva.map((t, i) => [`Tarifa ${i + 1}`, `${formatoPesos(t.base)} al ${pct(t.porcentaje)}`]) : []),
                  ["Forma de pago", FORMAS_PAGO[c.formaPago]], ["Vence", c.fechaVencimiento ? fechaCorta(c.fechaVencimiento) : "De contado"],
                  ["Registró", c.registradaPor ?? "—"], ["Aprobó", c.aprobadaPor ?? (c.estado === "APROBADA" ? "Automática (bajo el tope)" : "—")],
                ].map(([k, v]) => (
                  <div key={k}><div style={sub}>{k}</div><div style={{ fontWeight: k === "Total" || k === "A pagar" ? 700 : 500 }}>{v}</div></div>
                ))}
              </div>

              <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginTop: 18 }}>
                {ctx.superAdmin && c.estado === "POR_APROBAR" && (
                  <button disabled={ocupado} onClick={() => accion(() => aprobarCompra(c.id))} style={{ ...btnPrimario, backgroundColor: "#1A6B3C" }}><Check size={15} /> Aprobar</button>
                )}
                {c.estado === "APROBADA" && c.saldo > 0 && (
                  <button onClick={() => setPagando(true)} style={btnPrimario}><Receipt size={15} /> Registrar pago</button>
                )}
                {(c.estado === "APROBADA" || c.estado === "POR_APROBAR") && (
                  <button onClick={() => setEditar("editar")} style={btnSecundario}><Pencil size={14} /> Editar</button>
                )}
                {c.estado === "RECHAZADA" && (
                  <button onClick={() => setEditar("reenviar")} style={btnSecundario}><Pencil size={14} /> Corregir y reenviar</button>
                )}
                {c.estado !== "ANULADA" && c.pagado === 0 && (c.estado !== "APROBADA" || ctx.superAdmin) && (
                  <button onClick={() => setAnulando(true)} style={{ ...btnSecundario, color: "var(--color-primary)" }}><Ban size={14} /> Anular</button>
                )}
              </div>

              {ctx.superAdmin && c.estado === "POR_APROBAR" && (
                <form onSubmit={(e) => { e.preventDefault(); if (motivo.trim()) accion(() => rechazarCompra(c.id, motivo.trim())).then(() => setMotivo("")); }} style={{ display: "flex", gap: 8, marginTop: 10 }}>
                  <input value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={300} placeholder="Motivo para rechazar" style={{ ...control, flex: 1 }} />
                  <button type="submit" disabled={!motivo.trim() || ocupado} style={{ ...btnSecundario, color: "var(--color-primary)" }}>Rechazar</button>
                </form>
              )}

              {anulando && (
                <form onSubmit={(e) => { e.preventDefault(); if (motivo.trim()) accion(() => anularCompra(c.id, motivo.trim())).then(() => { setAnulando(false); setMotivo(""); }); }} style={{ display: "flex", gap: 8, marginTop: 10 }}>
                  <input autoFocus value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={300} placeholder="Motivo de la anulación" style={{ ...control, flex: 1 }} />
                  <button type="submit" disabled={!motivo.trim() || ocupado} style={{ ...btnPrimario }}>Anular</button>
                  <button type="button" onClick={() => setAnulando(false)} style={btnSecundario}><X size={14} /></button>
                </form>
              )}

              <Seccion titulo={`Soportes (${d!.soportes.length})`}>
                {d!.soportes.map((s) => (
                  <a key={s.id} href={s.url ?? "#"} target="_blank" rel="noreferrer" style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 13, color: "var(--color-dark-brown)", padding: "6px 0" }}>
                    <FileText size={15} /> {s.nombre ?? "Soporte"} <span style={sub}>· {fechaCorta(s.subidoEn)}</span>
                  </a>
                ))}
                {c.estado !== "ANULADA" && (
                  <label style={{ ...btnSecundario, marginTop: 6, padding: "6px 12px", fontSize: 12 }}>
                    <Paperclip size={14} /> Agregar soportes
                    <input type="file" multiple accept=".pdf,image/*" style={{ display: "none" }} onChange={(e) => {
                      const files = Array.from(e.target.files ?? []);
                      if (files.length) accion(() => agregarSoportesCompra(c.id, files));
                      e.target.value = "";
                    }} />
                  </label>
                )}
              </Seccion>

              <Seccion titulo={`Pagos (${formatoPesos(c.pagado)} de ${formatoPesos(c.total)})`}>
                {d!.pagos.length === 0 && <p style={sub}>Sin pagos.</p>}
                {d!.pagos.map((p) => (
                  <div key={p.id} style={{ display: "flex", justifyContent: "space-between", gap: 8, padding: "8px 0", borderBottom: "1px solid rgba(240,237,232,0.7)", opacity: p.eliminado ? 0.45 : 1 }}>
                    <div style={{ fontSize: 13 }}>
                      <strong style={{ textDecoration: p.eliminado ? "line-through" : "none" }}>{formatoPesos(p.valor)}</strong> · {FORMAS_PAGO[p.formaPago]}
                      <div style={sub}>{fechaCorta(p.fecha)}{p.referencia ? ` · Ref. ${p.referencia}` : ""} · {p.registradoPor}{p.eliminado ? " · eliminado" : ""}</div>
                    </div>
                    <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
                      {p.comprobanteUrl && <a href={p.comprobanteUrl} target="_blank" rel="noreferrer" title="Ver comprobante"><FileText size={15} color="var(--color-dark-brown)" /></a>}
                      {!p.eliminado && (
                        <button title="Eliminar pago" disabled={ocupado} onClick={() => { if (confirm(`¿Eliminar el pago de ${formatoPesos(p.valor)}?`)) accion(() => eliminarPagoCompra(p.id)); }} style={{ border: "none", background: "none", cursor: "pointer" }}>
                          <Trash2 size={15} color="var(--color-primary)" />
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </Seccion>

              <Seccion titulo="Historial">
                {d!.eventos.map((e, i) => (
                  <div key={i} style={{ fontSize: 12, padding: "5px 0", color: "var(--color-dark-brown)" }}>
                    <strong>{EVENTOS[e.tipo] ?? e.tipo}</strong>{e.detalle ? ` · ${e.detalle}` : ""}
                    <div style={sub}>{e.usuario} · {fechaHora(e.fecha)}</div>
                  </div>
                ))}
              </Seccion>
            </>
          )}
        </div>
      </aside>

      {editar && c && (
        <CompraModal {...ctx} compra={c} modo={editar} onClose={() => setEditar(null)}
          onGuardada={() => { setEditar(null); cargar(); ctx.cambio(); }} />
      )}
      {pagando && c && (
        <PagoModal compra={c} onClose={() => setPagando(false)} onGuardado={() => { setPagando(false); cargar(); ctx.cambio(); }} />
      )}
    </div>
  );
}

function Seccion({ titulo, children }: { titulo: string; children: React.ReactNode }) {
  return (
    <div style={{ marginTop: 22 }}>
      <h3 style={{ fontSize: 13, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 6, textTransform: "uppercase", letterSpacing: 0.4 }}>{titulo}</h3>
      {children}
    </div>
  );
}

function PagoModal({ compra, onClose, onGuardado }: { compra: CompraDTO; onClose: () => void; onGuardado: () => void }) {
  const [fecha, setFecha] = useState(fechaLocal());
  const [valor, setValor] = useState<number | null>(compra.saldo);
  const [formaPago, setFormaPago] = useState<FormaPago>(compra.formaPago === "CREDITO" ? "TRANSFERENCIA" : compra.formaPago);
  const [referencia, setReferencia] = useState("");
  const [comprobante, setComprobante] = useState<File | null>(null);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    try {
      await registrarPagoCompra(compra.id, { fecha, valor: valor ?? 0, formaPago, referencia: referencia.trim() || null }, comprobante);
      onGuardado();
    } catch (er) {
      setError(err(er, "No se pudo registrar el pago"));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal titulo={`Registrar pago · saldo ${formatoPesos(compra.saldo)}`} onClose={onClose} ancho={440}>
      <form onSubmit={guardar} style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        <div><label style={etiqueta}>Fecha *</label><input type="date" required value={fecha} max={fechaLocal()} onChange={(e) => setFecha(e.target.value)} style={{ ...control, width: "100%" }} /></div>
        <div>
          <label style={etiqueta} htmlFor="pg-valor">Valor *</label>
          <CampoPesos id="pg-valor" valor={valor} onChange={setValor} required />
          <div style={{ display: "flex", gap: 10, marginTop: 6, fontSize: 12 }}>
            <button type="button" onClick={() => setValor(compra.saldo)} style={{ border: "none", background: "none", padding: 0, color: "var(--color-primary)", fontWeight: 600, cursor: "pointer" }}>Todo el saldo ({formatoPesos(compra.saldo)})</button>
            <button type="button" onClick={() => setValor(Math.round(compra.saldo / 2))} style={{ border: "none", background: "none", padding: 0, color: "var(--color-primary)", fontWeight: 600, cursor: "pointer" }}>La mitad</button>
          </div>
          {valor != null && valor > compra.saldo && <p style={{ fontSize: 12, color: "var(--color-primary)", marginTop: 4 }}>Supera el saldo pendiente.</p>}
        </div>
        <div>
          <label style={etiqueta}>Forma de pago *</label>
          <select value={formaPago} onChange={(e) => setFormaPago(e.target.value as FormaPago)} style={{ ...control, width: "100%" }}>
            {Object.entries(FORMAS_PAGO).filter(([k]) => k !== "CREDITO").map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </div>
        <div><label style={etiqueta}>Referencia (n.° de transferencia)</label><input maxLength={80} value={referencia} onChange={(e) => setReferencia(e.target.value)} style={{ ...control, width: "100%" }} /></div>
        <div>
          <label style={etiqueta} htmlFor="pago-comprobante">Comprobante</label>
          <SelectorArchivos id="pago-comprobante" accept=".pdf,image/*" archivos={comprobante ? [comprobante] : []}
            onChange={(l) => setComprobante(l[0] ?? null)} ayuda="PDF o imagen" />
        </div>
        {error && <div style={{ ...cajaError, marginBottom: 0 }}>{error}</div>}
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={btnSecundario}>Cancelar</button>
          <button type="submit" disabled={guardando} style={btnPrimario}>{guardando ? "Guardando..." : "Registrar pago"}</button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Por pagar ──────────────────────────────────────────────────────────────

function PorPagarTab(ctx: Ctx) {
  const [filas, setFilas] = useState<CompraDTO[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchComprasPorPagar().then(setFilas).catch((e) => setError(err(e, "No se pudo cargar")));
  }, [ctx.version]);

  const hoy = fechaLocal();
  const enSemana = (f: CompraDTO) => {
    if (!f.fechaVencimiento || f.vencida) return false;
    const limite = new Date(); limite.setDate(limite.getDate() + 7);
    return f.fechaVencimiento >= hoy && f.fechaVencimiento <= fechaLocal(limite);
  };
  const total = (filas ?? []).reduce((s, f) => s + f.saldo, 0);
  const vencido = (filas ?? []).filter((f) => f.vencida).reduce((s, f) => s + f.saldo, 0);
  const porProveedor = Object.entries((filas ?? []).reduce<Record<string, number>>((acc, f) => {
    acc[f.proveedorNombre] = (acc[f.proveedorNombre] ?? 0) + f.saldo; return acc;
  }, {})).sort((a, b) => b[1] - a[1]);

  const pag = usePaginacion(filas ?? [], null);
  return (
    <div style={{ display: "grid", gridTemplateColumns: "minmax(0, 2fr) minmax(240px, 1fr)", gap: 16 }}>
      <div>
        {error && <div style={cajaError}>{error}</div>}
        <div style={{ ...card, overflowX: "auto" }}>
          <table style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead><tr style={{ borderBottom: "1px solid var(--color-beige)" }}>{["Vence", "Proveedor / descripción", "A pagar", "Saldo"].map((h) => <th key={h} style={th}>{h}</th>)}</tr></thead>
            <tbody>
              {filas === null && <tr><td colSpan={4} style={{ ...td, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>Cargando...</td></tr>}
              {filas?.length === 0 && <tr><td colSpan={4} style={{ ...td, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>No hay cuentas por pagar.</td></tr>}
              {pag.visibles.map((f) => (
                <tr key={f.id} onClick={() => ctx.abrir(f.id)} style={{ cursor: "pointer", borderBottom: "1px solid rgba(240,237,232,0.7)", backgroundColor: f.vencida ? "rgba(192,57,43,0.05)" : enSemana(f) ? "rgba(240,165,0,0.08)" : undefined }}>
                  <td style={td}>
                    {f.fechaVencimiento ? fechaCorta(f.fechaVencimiento) : <span style={sub}>De contado</span>}
                    {f.vencida && <div><Badge color="#C0392B">Vencida</Badge></div>}
                    {enSemana(f) && <div><Badge color="#B7791F">Esta semana</Badge></div>}
                  </td>
                  <td style={td}><div style={{ fontWeight: 600 }}>{f.proveedorNombre}</div><div style={sub}>{f.descripcion}</div></td>
                  <td style={td}>{formatoPesos(f.totalAPagar)}{f.retencion > 0 && <div style={sub}>retención {formatoPesos(f.retencion)}</div>}</td>
                  <td style={{ ...td, fontWeight: 700 }}>{formatoPesos(f.saldo)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Paginacion p={pag} etiqueta="cuentas" />
        </div>
      </div>
      <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        <div style={{ ...card, padding: 16 }}>
          <div style={sub}>Total por pagar</div>
          <div style={{ fontSize: 22, fontWeight: 800, color: "var(--color-dark-brown)" }}>{formatoPesos(total)}</div>
          {vencido > 0 && <div style={{ fontSize: 13, color: "var(--color-primary)", marginTop: 4 }}>Vencido: {formatoPesos(vencido)}</div>}
        </div>
        <div style={{ ...card, padding: 16 }}>
          <div style={{ fontSize: 13, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 8 }}>Por proveedor</div>
          {porProveedor.length === 0 && <p style={sub}>—</p>}
          {porProveedor.map(([n, v]) => (
            <div key={n} style={{ display: "flex", justifyContent: "space-between", fontSize: 13, padding: "4px 0" }}><span>{n}</span><strong>{formatoPesos(v)}</strong></div>
          ))}
        </div>
      </div>
    </div>
  );
}

// ─── Resumen ────────────────────────────────────────────────────────────────

const MESES = ["Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"];

function ResumenTab(ctx: Ctx) {
  const [desde, setDesde] = useState(inicioMes());
  const [hasta, setHasta] = useState(fechaLocal());
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [r, setR] = useState<ResumenFinanzasDTO | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [exportando, setExportando] = useState(false);

  const cargar = useCallback(() => {
    fetchResumenFinanzas(desde, hasta, plantaId || null).then((x) => { setR(x); setError(null); })
      .catch((e) => setError(err(e, "No se pudo cargar el resumen")));
  }, [desde, hasta, plantaId]);
  useEffect(() => { cargar(); }, [cargar, ctx.version]);

  async function exportar() {
    setExportando(true);
    try {
      const filas = await fetchCompras({ desde, hasta, plantaId: plantaId || null });
      const celda = (v: string | number | null) => `"${String(v ?? "").replace(/"/g, '""')}"`;
      const num = (v: number) => String(Math.round(v));
      const encabezado = ["Fecha", "Proveedor", "Descripción", "N.° factura", "Planta", "Categoría", "Base", "IVA %", "IVA", "Total",
        "Retención %", "Retención", "A pagar", "Pagado", "Saldo", "Vence", "Forma de pago", "Aprobación", "Pago", "Registró", "Aprobó"];
      const lineas = filas.map((c) => [c.fechaCompra, c.proveedorNombre, c.descripcion, c.numeroFactura, c.plantaNombre ?? "Gastos generales",
        c.categoriaNombre, num(c.subtotal), c.tramosIva.length ? "Varias" : c.ivaPorcentaje != null ? String(c.ivaPorcentaje).replace(".", ",") : "", num(c.iva), num(c.total),
        String(c.retencionPorcentaje).replace(".", ","), num(c.retencion), num(c.totalAPagar), num(c.pagado), num(c.saldo), c.fechaVencimiento,
        FORMAS_PAGO[c.formaPago], ESTADO_COMPRA[c.estado].label, c.estado === "APROBADA" ? ESTADO_PAGO[c.estadoPago].label : "",
        c.registradaPor, c.aprobadaPor].map(celda).join(";"));
      // BOM + ";" para que Excel en español abra columnas y tildes bien
      const csv = "﻿" + [encabezado.map(celda).join(";"), ...lineas].join("\r\n");
      const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
      const a = document.createElement("a");
      a.href = url;
      a.download = `compras_${desde}_a_${hasta}.csv`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(err(e, "No se pudo exportar"));
    } finally {
      setExportando(false);
    }
  }

  const serie = (r?.ultimosMeses ?? []).map((m) => ({ mes: `${MESES[Number(m.nombre.slice(5, 7)) - 1]} ${m.nombre.slice(2, 4)}`, total: m.total }));

  return (
    <div>
      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 16 }}>
        <div><label style={etiqueta}>Desde</label><input type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={control} /></div>
        <div><label style={etiqueta}>Hasta</label><input type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} style={control} /></div>
        <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={control}>
          <option value="">Todas las plantas</option>
          {ctx.plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
        </select>
        <button onClick={cargar} style={btnSecundario}><RefreshCw size={14} /> Actualizar</button>
        <button onClick={exportar} disabled={exportando} style={btnSecundario}><Download size={14} /> {exportando ? "Exportando..." : "Exportar a Excel"}</button>
      </div>
      {error && <div style={cajaError}>{error}</div>}

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(190px, 1fr))", gap: 12, marginBottom: 16 }}>
        <Kpi label="Gastado en el periodo" valor={r?.gastado} color="var(--color-dark-brown)"
          detalle={r ? `Compras ${formatoPesos(r.gastoCompras)} (${r.comprasAprobadas}) · Nómina ${formatoPesos(r.gastoNomina)} (${r.pagosNomina} pagos)` : undefined} />
        <Kpi label="Promedio mensual (últimos 6 meses)" valor={r?.promedioMensual} color="#10B981" />
        <Kpi label={`Por aprobar (${r?.porAprobar ?? 0})`} valor={r?.montoPorAprobar} color="#B7791F" />
        <Kpi label="Por pagar" valor={r?.porPagar} color="#3B82F6" />
        <Kpi label="Vence esta semana" valor={r?.venceEstaSemana} color="#B7791F" />
        <Kpi label="Vencido" valor={r?.vencido} color="var(--color-primary)" />
      </div>

      <div style={{ ...card, padding: 18, marginBottom: 16 }}>
        <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 12 }}>Gasto de los últimos 6 meses <span style={{ ...sub, fontWeight: 400 }}>· compras y nómina</span></h3>
        <ResponsiveContainer width="100%" height={220}>
          <BarChart data={serie} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
            <XAxis dataKey="mes" tick={{ fontSize: 12, fill: "#6B7280" }} axisLine={false} tickLine={false} />
            <YAxis tickFormatter={(v) => `$${(Number(v) / 1_000_000).toFixed(1)}M`} tick={{ fontSize: 11, fill: "#6B7280" }} axisLine={false} tickLine={false} width={56} />
            <Tooltip formatter={(v) => [formatoPesos(Number(v ?? 0)), "Gasto"]} contentStyle={{ borderRadius: 12, fontSize: 12 }} />
            <Bar dataKey="total" fill="#10B981" radius={[8, 8, 0, 0]} barSize={40} />
          </BarChart>
        </ResponsiveContainer>
      </div>

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", gap: 16 }}>
        <Ranking titulo="Por planta" grupos={r?.porPlanta ?? []} color="#64748B" />
        <Ranking titulo="Por categoría" grupos={r?.porCategoria ?? []} color="#8B5CF6" />
        <Ranking titulo="Proveedores (top 10)" grupos={r?.porProveedor ?? []} color="#0EA5E9" />
      </div>
    </div>
  );
}

function Kpi({ label, valor, color, detalle }: { label: string; valor: number | undefined; color: string; detalle?: string }) {
  return (
    <div style={{ ...card, padding: 14 }}>
      <div style={{ fontSize: 20, fontWeight: 800, color }}>{formatoPesos(valor ?? 0)}</div>
      <div style={sub}>{label}</div>
      {detalle && <div style={{ ...sub, marginTop: 4 }}>{detalle}</div>}
    </div>
  );
}

function Ranking({ titulo, grupos, color }: { titulo: string; grupos: { nombre: string; total: number; compras: number }[]; color: string }) {
  const max = grupos[0]?.total || 1;
  return (
    <div style={{ ...card, padding: 16 }}>
      <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 10 }}>{titulo}</h3>
      {grupos.length === 0 && <p style={sub}>Sin gastos en el período.</p>}
      {grupos.map((g) => (
        <div key={g.nombre} style={{ marginBottom: 10 }}>
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: 12, marginBottom: 4 }}>
            <span style={{ color: "var(--color-dark-brown)", fontWeight: 600 }}>{g.nombre} <span style={sub}>({g.compras})</span></span>
            <span style={{ fontWeight: 700 }}>{formatoPesos(g.total)}</span>
          </div>
          <div style={{ height: 6, borderRadius: 4, backgroundColor: "var(--color-beige)" }}>
            <div style={{ height: 6, borderRadius: 4, width: `${(g.total / max) * 100}%`, backgroundColor: color }} />
          </div>
        </div>
      ))}
    </div>
  );
}

// ─── Configuración ──────────────────────────────────────────────────────────

function ConfigTab(ctx: Ctx) {
  const [tope, setTope] = useState(String(ctx.tope));
  const [mensaje, setMensaje] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [nuevaCategoria, setNuevaCategoria] = useState("");
  const [proveedor, setProveedor] = useState<ProveedorDTO | null | "nuevo">(null);

  useEffect(() => { setTope(String(ctx.tope)); }, [ctx.tope]);

  async function ejecutar(f: () => Promise<unknown>, ok?: string) {
    setError(null);
    setMensaje(null);
    try { await f(); await ctx.recargarCatalogos(); if (ok) setMensaje(ok); } catch (e) { setError(err(e, "No se pudo guardar")); }
  }

  return (
    <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(320px, 1fr))", gap: 16, alignItems: "start" }}>
      <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
        <div style={{ ...card, padding: 18 }}>
          <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)" }}>Tope de aprobación</h3>
          <p style={{ ...sub, margin: "4px 0 12px" }}>Las compras con total (IVA incluido) desde este valor las aprueba el super administrador. El cambio aplica a compras nuevas y ediciones.</p>
          {ctx.superAdmin ? (
            <form onSubmit={(e) => { e.preventDefault(); ejecutar(() => guardarConfigFinanzas(Number(tope)), "Tope actualizado."); }} style={{ display: "flex", gap: 8 }}>
              <input type="number" min={1} step="1" value={tope} onChange={(e) => setTope(e.target.value)} style={{ ...control, flex: 1 }} />
              <button type="submit" style={btnPrimario}>Guardar</button>
            </form>
          ) : <div style={{ fontSize: 18, fontWeight: 700 }}>{formatoPesos(ctx.tope)}</div>}
        </div>

        <div style={{ ...card, padding: 18 }}>
          <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 10 }}>Categorías</h3>
          {ctx.categorias.map((c) => (
            <div key={c.id!} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "6px 0", borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
              <span style={{ fontSize: 13, color: c.activa ? "var(--color-dark-brown)" : "var(--color-gray)", textDecoration: c.activa ? "none" : "line-through" }}>{c.nombre}</span>
              <div style={{ display: "flex", gap: 6 }}>
                <button onClick={() => { const n = window.prompt("Nuevo nombre de la categoría", c.nombre); if (n && n.trim()) ejecutar(() => guardarCategoriaGasto({ ...c, nombre: n.trim() })); }} style={{ border: "none", background: "none", cursor: "pointer" }} title="Renombrar"><Pencil size={14} /></button>
                <button onClick={() => ejecutar(() => guardarCategoriaGasto({ ...c, activa: !c.activa }))} style={{ border: "none", background: "none", cursor: "pointer", fontSize: 12, color: "var(--color-gray)" }}>{c.activa ? "Desactivar" : "Activar"}</button>
              </div>
            </div>
          ))}
          <form onSubmit={(e) => { e.preventDefault(); if (nuevaCategoria.trim()) ejecutar(() => guardarCategoriaGasto({ id: null, nombre: nuevaCategoria.trim(), activa: true })).then(() => setNuevaCategoria("")); }} style={{ display: "flex", gap: 8, marginTop: 10 }}>
            <input value={nuevaCategoria} maxLength={80} onChange={(e) => setNuevaCategoria(e.target.value)} placeholder="Nueva categoría" style={{ ...control, flex: 1 }} />
            <button type="submit" style={btnSecundario}><Plus size={14} /> Agregar</button>
          </form>
        </div>
        {mensaje && <div style={{ padding: 12, borderRadius: 10, backgroundColor: "rgba(26,107,60,0.08)", color: "#1A6B3C", fontSize: 13 }}>{mensaje}</div>}
        {error && <div style={cajaError}>{error}</div>}
      </div>

      <div style={{ ...card, padding: 18 }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 10 }}>
          <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)" }}>Proveedores ({ctx.proveedores.length})</h3>
          <button onClick={() => setProveedor("nuevo")} style={btnSecundario}><Plus size={14} /> Nuevo</button>
        </div>
        {ctx.proveedores.length === 0 && <p style={sub}>Aún no hay proveedores.</p>}
        {ctx.proveedores.map((p) => (
          <div key={p.id!} onClick={() => setProveedor(p)} style={{ display: "flex", justifyContent: "space-between", padding: "8px 0", borderBottom: "1px solid rgba(240,237,232,0.7)", cursor: "pointer", opacity: p.activo ? 1 : 0.5 }}>
            <div>
              <div style={{ fontSize: 13, fontWeight: 600, color: "var(--color-dark-brown)" }}>{p.nombre}</div>
              <div style={sub}>{[p.nit && `NIT ${p.nit}`, p.telefono, p.email].filter(Boolean).join(" · ") || "Sin datos de contacto"}</div>
            </div>
            {!p.activo && <Badge color="#6B7280">Inactivo</Badge>}
          </div>
        ))}
      </div>

      {proveedor && (
        <ProveedorModal proveedor={proveedor === "nuevo" ? undefined : proveedor} onClose={() => setProveedor(null)}
          onGuardado={async () => { setProveedor(null); await ctx.recargarCatalogos(); }} />
      )}
    </div>
  );
}

function ProveedorModal({ proveedor, onClose, onGuardado }: { proveedor?: ProveedorDTO; onClose: () => void; onGuardado: (p: ProveedorDTO) => void }) {
  const [p, setP] = useState<ProveedorDTO>(proveedor ?? { id: null, nombre: "", nit: null, telefono: null, email: null, banco: null, numeroCuenta: null, activo: true });
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const campo = (k: keyof ProveedorDTO, label: string, max: number, tipo = "text") => (
    <div>
      <label style={etiqueta}>{label}</label>
      <input type={tipo} maxLength={max} value={(p[k] as string | null) ?? ""} required={k === "nombre"}
        onChange={(e) => setP({ ...p, [k]: e.target.value || null })} style={{ ...control, width: "100%" }} />
    </div>
  );

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    try { onGuardado(await guardarProveedor({ ...p, nombre: (p.nombre ?? "").trim() })); }
    catch (er) { setError(err(er, "No se pudo guardar el proveedor")); }
    finally { setGuardando(false); }
  }

  return (
    <Modal titulo={proveedor ? "Editar proveedor" : "Nuevo proveedor"} onClose={onClose} ancho={520}>
      <form onSubmit={guardar} style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
        <div style={{ gridColumn: "1 / -1" }}>{campo("nombre", "Nombre *", 150)}</div>
        {campo("nit", "NIT", 30)}
        {campo("telefono", "Teléfono", 30)}
        <div style={{ gridColumn: "1 / -1" }}>{campo("email", "Correo", 150, "email")}</div>
        {campo("banco", "Banco", 100)}
        {campo("numeroCuenta", "N.° de cuenta", 40)}
        {proveedor && (
          <label style={{ gridColumn: "1 / -1", display: "flex", gap: 8, alignItems: "center", fontSize: 13 }}>
            <input type="checkbox" checked={!!p.activo} onChange={(e) => setP({ ...p, activo: e.target.checked })} /> Activo (los inactivos no aparecen al registrar compras)
          </label>
        )}
        {error && <div style={{ gridColumn: "1 / -1", ...cajaError, marginBottom: 0 }}>{error}</div>}
        <div style={{ gridColumn: "1 / -1", display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={onClose} style={btnSecundario}>Cancelar</button>
          <button type="submit" disabled={guardando} style={btnPrimario}>{guardando ? "Guardando..." : "Guardar"}</button>
        </div>
      </form>
    </Modal>
  );
}
