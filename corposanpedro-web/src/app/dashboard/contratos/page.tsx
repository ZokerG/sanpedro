"use client";

import { useState, useEffect, useCallback, FormEvent } from "react";
import { useRouter } from "next/navigation";
import { Plus, Search, AlertTriangle, Building2, FileText, Pencil, Power, ChevronRight, Mail } from "lucide-react";
import {
  fetchContratos,
  fetchClientes,
  fetchResumenAlertas,
  crearCliente,
  actualizarCliente,
  toggleCliente,
  type ContratosTableroDTO,
  type ClienteDTO,
  type EtapaContrato,
} from "@/lib/api";
import {
  FLUJO, ETAPA, EtapaBadge, Modal, fechaCorta,
  card, labelStyle, inputStyle, primaryButton, secondaryButton, errorBox, thStyle, tdStyle, subText,
} from "./comun";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { Correos } from "./Correos";
import { NuevaSolicitudModal } from "./NuevaSolicitud";
import { pesos } from "./ValorCotizacion";

type Tab = "contratos" | "correos" | "clientes";

export default function ContratosPage() {
  const [tab, setTabState] = useState<Tab>("contratos");
  const [clientes, setClientes] = useState<ClienteDTO[]>([]);
  const [nuevasCorreo, setNuevasCorreo] = useState(0);
  const [avisoConexion, setAvisoConexion] = useState<"conectado" | "error" | null>(null);

  function setTab(t: Tab) {
    setTabState(t);
    const url = new URL(window.location.href);
    url.searchParams.set("tab", t);
    url.searchParams.delete("correo");
    window.history.replaceState(null, "", url.toString());
  }

  useEffect(() => {
    const p = new URLSearchParams(window.location.search);
    const t = p.get("tab");
    if (t === "correos" || t === "clientes" || t === "contratos") setTabState(t);
    const c = p.get("correo");
    if (c === "conectado" || c === "error") setAvisoConexion(c);
  }, []);

  const cargarNuevas = useCallback(() => {
    fetchResumenAlertas().then((r) => setNuevasCorreo(r.nuevas)).catch(() => {});
  }, []);
  useEffect(() => { cargarNuevas(); }, [cargarNuevas, tab]);

  const cargarClientes = useCallback(() => {
    fetchClientes().then(setClientes).catch(() => setClientes([]));
  }, []);

  useEffect(() => {
    cargarClientes();
  }, [cargarClientes]);

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Contratos</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Trazabilidad de cada servicio: solicitud, cotización, ejecución, finalización y facturación
        </p>
      </div>

      <div style={{ display: "flex", gap: 6, marginBottom: 20, borderBottom: "1px solid var(--color-beige)" }}>
        <TabButton activo={tab === "contratos"} onClick={() => setTab("contratos")} icon={<FileText size={15} />} label="Contratos" />
        <TabButton activo={tab === "correos"} onClick={() => setTab("correos")} icon={<Mail size={15} />} label={nuevasCorreo > 0 ? `Correos (${nuevasCorreo} nuevos)` : "Correos"} />
        <TabButton activo={tab === "clientes"} onClick={() => setTab("clientes")} icon={<Building2 size={15} />} label={`Clientes (${clientes.length})`} />
      </div>

      {tab === "contratos" && <Tablero clientes={clientes} onIrAClientes={() => setTab("clientes")} />}
      {tab === "correos" && (
        <Correos clientes={clientes} onIrAClientes={() => setTab("clientes")} onCambio={cargarNuevas}
          aviso={avisoConexion} onCerrarAviso={() => setAvisoConexion(null)} />
      )}
      {tab === "clientes" && <Clientes clientes={clientes} onCambio={cargarClientes} />}
    </div>
  );
}

function TabButton({ activo, onClick, icon, label }: { activo: boolean; onClick: () => void; icon: React.ReactNode; label: string }) {
  return (
    <button
      onClick={onClick}
      style={{
        display: "flex", alignItems: "center", gap: 6, padding: "10px 14px", border: "none", cursor: "pointer",
        background: "transparent", fontSize: 13, fontWeight: 600, marginBottom: -1,
        color: activo ? "var(--color-primary)" : "var(--color-gray)",
        borderBottom: activo ? "2px solid var(--color-primary)" : "2px solid transparent",
      }}
    >
      {icon} {label}
    </button>
  );
}

// ─── Tablero ────────────────────────────────────────────────────────────────

function Tablero({ clientes, onIrAClientes }: { clientes: ClienteDTO[]; onIrAClientes: () => void }) {
  const router = useRouter();
  const [data, setData] = useState<ContratosTableroDTO | null>(null);
  const [etapa, setEtapa] = useState<EtapaContrato | null>(null);
  const [clienteId, setClienteId] = useState<number | "">("");
  const [busqueda, setBusqueda] = useState("");
  const [soloAlertas, setSoloAlertas] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [nuevo, setNuevo] = useState(false);

  const cargar = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await fetchContratos({ etapa, clienteId: clienteId || null, q: busqueda.trim() || undefined }));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cargar los contratos");
    } finally {
      setLoading(false);
    }
  }, [etapa, clienteId, busqueda]);

  // Pequeña espera al escribir en el buscador
  useEffect(() => {
    const t = setTimeout(cargar, 300);
    return () => clearTimeout(t);
  }, [cargar]);

  const filas = (data?.contratos ?? []).filter((c) => !soloAlertas || c.alerta);
  const activos = data ? FLUJO.filter((e) => e !== "FACTURADO").reduce((s, e) => s + data.porEtapa[e], 0) : 0;

  const pag = usePaginacion(filas, [etapa, clienteId, busqueda, soloAlertas]);
  return (
    <div>
      {/* Indicadores por etapa (clic para filtrar) */}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(140px, 1fr))", gap: 10, marginBottom: 14 }}>
        {[...FLUJO, "CANCELADO" as EtapaContrato].map((e) => {
          const activo = etapa === e;
          return (
            <button
              key={e}
              onClick={() => setEtapa(activo ? null : e)}
              style={{
                ...card, padding: 12, textAlign: "left", cursor: "pointer",
                borderColor: activo ? ETAPA[e].color : "var(--color-beige)",
                boxShadow: activo ? `0 0 0 3px ${ETAPA[e].color}22` : "none",
              }}
            >
              <div style={{ fontSize: 12, fontWeight: 600, color: ETAPA[e].color }}>{ETAPA[e].label}</div>
              <div style={{ fontSize: 24, fontWeight: 800, color: "var(--color-dark-brown)" }}>{data?.porEtapa[e] ?? "–"}</div>
            </button>
          );
        })}
      </div>
      <p style={{ ...subText, marginBottom: 16 }}>
        {activos} en curso · {data?.finalizadosEsteMes ?? 0} finalizados este mes
      </p>

      {(data?.conAlerta ?? 0) > 0 && (
        <button
          onClick={() => setSoloAlertas(!soloAlertas)}
          style={{
            display: "flex", alignItems: "center", gap: 8, width: "100%", padding: 12, borderRadius: 12, marginBottom: 14,
            border: soloAlertas ? "1px solid #B7791F" : "1px solid transparent", cursor: "pointer", textAlign: "left",
            backgroundColor: "rgba(240,165,0,0.12)", color: "var(--color-dark-brown)", fontSize: 13,
          }}
        >
          <AlertTriangle size={16} style={{ color: "#B7791F" }} />
          {data!.conAlerta} contrato(s) requieren atención (cotizaciones sin respuesta, ejecuciones vencidas o sin facturar).
          <span style={{ marginLeft: "auto", fontWeight: 600 }}>{soloAlertas ? "Ver todos" : "Ver solo estos"}</span>
        </button>
      )}

      {/* Filtros */}
      <div style={{ display: "flex", gap: 10, marginBottom: 16, flexWrap: "wrap" }}>
        <div style={{ position: "relative", flex: 1, minWidth: 220, maxWidth: 380 }}>
          <Search size={16} style={{ position: "absolute", left: 12, top: 11, color: "var(--color-gray)" }} />
          <input
            placeholder="Buscar por orden de compra, solicitud, servicio o cliente..."
            value={busqueda}
            onChange={(e) => setBusqueda(e.target.value)}
            style={{ ...inputStyle, paddingLeft: 36, backgroundColor: "#FFF" }}
          />
        </div>
        <select value={clienteId} onChange={(e) => setClienteId(e.target.value ? Number(e.target.value) : "")} style={{ ...inputStyle, width: "auto", backgroundColor: "#FFF" }}>
          <option value="">Todos los clientes</option>
          {clientes.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
        </select>
        <button onClick={() => setNuevo(true)} style={{ ...primaryButton, marginLeft: "auto" }}>
          <Plus size={16} /> Nueva solicitud
        </button>
      </div>

      {error && <div style={errorBox}>{error}</div>}

      {/* Tabla */}
      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Orden / Solicitud", "Servicio", "Cliente", "Etapa", "Valor", "Solicitado", "Entrega", ""].map((h) => (
                <th key={h} style={h === "Valor" ? { ...thStyle, textAlign: "right" } : thStyle}>{h}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((c) => (
              <tr
                key={c.id}
                onClick={() => router.push(`/dashboard/contratos/${c.id}`)}
                style={{ borderBottom: "1px solid rgba(240,237,232,0.7)", cursor: "pointer" }}
                onMouseEnter={(e) => (e.currentTarget.style.background = "rgba(240,237,232,0.3)")}
                onMouseLeave={(e) => (e.currentTarget.style.background = "")}
              >
                <td style={{ ...tdStyle, whiteSpace: "nowrap" }}>
                  <div style={{ fontWeight: 700 }}>{c.identificador}</div>
                  {c.numeroOrdenCompra && c.referenciaCliente && <div style={subText}>Solicitud {c.referenciaCliente}</div>}
                  {!c.numeroOrdenCompra && <div style={subText}>Sin orden de compra</div>}
                </td>
                <td style={tdStyle}>
                  <div style={{ fontWeight: 600 }}>{c.titulo}</div>
                  {c.plantaNombre && <div style={subText}>{c.plantaNombre}</div>}
                  {c.alerta && (
                    <div style={{ display: "flex", alignItems: "center", gap: 4, fontSize: 11, fontWeight: 600, color: "#B7791F", marginTop: 3 }}>
                      <AlertTriangle size={12} /> {c.alerta}
                    </div>
                  )}
                </td>
                <td style={tdStyle}>{c.clienteNombre}</td>
                <td style={tdStyle}>
                  <EtapaBadge etapa={c.etapa} />
                  <div style={{ ...subText, marginTop: 3 }}>hace {c.diasEnEtapa} día{c.diasEnEtapa === 1 ? "" : "s"}</div>
                </td>
                <td style={{ ...tdStyle, whiteSpace: "nowrap", textAlign: "right", fontVariantNumeric: "tabular-nums" }}
                  title={c.facturaTotal != null ? "Valor facturado, IVA incluido" : c.ordenTotal != null ? "Valor de la orden de compra, IVA incluido"
                    : c.valorTotal != null ? "Último valor cotizado, IVA incluido" : "Aún sin cotizar"}>
                  {c.facturaTotal != null || c.ordenTotal != null || c.valorTotal != null
                    ? <>
                        {pesos(c.facturaTotal ?? c.ordenTotal ?? c.valorTotal)}
                        <div style={{ ...subText, textAlign: "right" }}>{c.facturaTotal != null ? "Facturado" : c.ordenTotal != null ? "Orden de compra" : "Cotizado"}</div>
                      </>
                    : <span style={{ color: "var(--color-gray)" }}>—</span>}
                </td>
                <td style={{ ...tdStyle, whiteSpace: "nowrap" }}>{fechaCorta(c.fechaSolicitud)}</td>
                <td style={{ ...tdStyle, whiteSpace: "nowrap" }}>{fechaCorta(c.fechaFinEstimada)}</td>
                <td style={tdStyle}><ChevronRight size={16} style={{ color: "var(--color-gray)" }} /></td>
              </tr>
            ))}
            {filas.length === 0 && (
              <tr>
                <td colSpan={8} style={{ padding: 36, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
                  {loading ? "Cargando..." : "No hay contratos con estos filtros."}
                </td>
              </tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="contratos" />
      </div>

      {nuevo && (
        <NuevaSolicitudModal
          clientes={clientes.filter((c) => c.activo)}
          onClose={() => setNuevo(false)}
          onIrAClientes={() => { setNuevo(false); onIrAClientes(); }}
          onCreado={(id) => router.push(`/dashboard/contratos/${id}`)}
        />
      )}
    </div>
  );
}

// ─── Clientes ───────────────────────────────────────────────────────────────

function Clientes({ clientes, onCambio }: { clientes: ClienteDTO[]; onCambio: () => void }) {
  const [editando, setEditando] = useState<ClienteDTO | "nuevo" | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function alternar(c: ClienteDTO) {
    setError(null);
    try {
      await toggleCliente(c.id);
      onCambio();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cambiar el estado");
    }
  }

  const pag = usePaginacion(clientes, null);
  return (
    <div>
      <div style={{ display: "flex", justifyContent: "flex-end", marginBottom: 14 }}>
        <button onClick={() => setEditando("nuevo")} style={primaryButton}><Plus size={16} /> Nuevo cliente</button>
      </div>
      {error && <div style={errorBox}>{error}</div>}
      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Empresa", "Contacto", "Contratos en curso", "Estado", ""].map((h) => <th key={h} style={thStyle}>{h}</th>)}
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((c) => (
              <tr key={c.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)", opacity: c.activo ? 1 : 0.6 }}>
                <td style={tdStyle}>
                  <div style={{ fontWeight: 600 }}>{c.nombre}</div>
                  {c.nit && <div style={subText}>NIT {c.nit}</div>}
                </td>
                <td style={tdStyle}>
                  <div>{c.contactoNombre ?? "—"}</div>
                  <div style={subText}>{[c.contactoEmail, c.contactoTelefono].filter(Boolean).join(" · ")}</div>
                  {c.correoFacturacion && <div style={subText}>Facturas: {c.correoFacturacion}</div>}
                </td>
                <td style={tdStyle}>{c.contratosActivos}</td>
                <td style={tdStyle}>
                  <span style={{ fontSize: 12, fontWeight: 600, color: c.activo ? "var(--color-green)" : "var(--color-gray)" }}>
                    {c.activo ? "Activo" : "Inactivo"}
                  </span>
                </td>
                <td style={tdStyle}>
                  <div style={{ display: "flex", gap: 6 }}>
                    <button title="Editar" onClick={() => setEditando(c)} style={iconButton}><Pencil size={14} /></button>
                    <button title={c.activo ? "Desactivar" : "Activar"} onClick={() => alternar(c)} style={{ ...iconButton, color: c.activo ? "var(--color-primary)" : "var(--color-green)" }}>
                      <Power size={14} />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
            {clientes.length === 0 && (
              <tr><td colSpan={5} style={{ padding: 36, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>Aún no hay clientes.</td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="clientes" />
      </div>

      {editando && (
        <ClienteModal
          cliente={editando === "nuevo" ? null : editando}
          onClose={() => setEditando(null)}
          onGuardado={() => { setEditando(null); onCambio(); }}
        />
      )}
    </div>
  );
}

function ClienteModal({ cliente, onClose, onGuardado }: { cliente: ClienteDTO | null; onClose: () => void; onGuardado: () => void }) {
  const [nombre, setNombre] = useState(cliente?.nombre ?? "");
  const [nit, setNit] = useState(cliente?.nit ?? "");
  const [contacto, setContacto] = useState(cliente?.contactoNombre ?? "");
  const [email, setEmail] = useState(cliente?.contactoEmail ?? "");
  const [telefono, setTelefono] = useState(cliente?.contactoTelefono ?? "");
  const [correoFacturacion, setCorreoFacturacion] = useState(cliente?.correoFacturacion ?? "");
  const [dominios, setDominios] = useState(cliente?.dominiosCorreo ?? "");
  const [patron, setPatron] = useState(cliente?.patronReferencia ?? "");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    const data = {
      nombre: nombre.trim(),
      nit: nit.trim() || undefined,
      contactoNombre: contacto.trim() || undefined,
      contactoEmail: email.trim() || undefined,
      contactoTelefono: telefono.trim() || undefined,
      correoFacturacion: correoFacturacion.trim() || undefined,
      dominiosCorreo: dominios.trim() || undefined,
      patronReferencia: patron.trim() || undefined,
    };
    try {
      if (cliente) await actualizarCliente(cliente.id, data);
      else await crearCliente(data);
      onGuardado();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al guardar el cliente");
      setGuardando(false);
    }
  }

  return (
    <Modal title={cliente ? "Editar cliente" : "Nuevo cliente"} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <div style={{ flex: 2, minWidth: 200 }}>
            <label style={labelStyle}>Empresa *</label>
            <input value={nombre} onChange={(e) => setNombre(e.target.value)} required maxLength={150} style={inputStyle} />
          </div>
          <div style={{ flex: 1, minWidth: 140 }}>
            <label style={labelStyle}>NIT</label>
            <input value={nit} onChange={(e) => setNit(e.target.value)} maxLength={30} style={inputStyle} />
          </div>
        </div>
        <div>
          <label style={labelStyle}>Nombre del contacto</label>
          <input value={contacto} onChange={(e) => setContacto(e.target.value)} maxLength={150} style={inputStyle} />
        </div>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <div style={{ flex: 1, minWidth: 180 }}>
            <label style={labelStyle}>Correo</label>
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} maxLength={150} style={inputStyle} />
          </div>
          <div style={{ flex: 1, minWidth: 140 }}>
            <label style={labelStyle}>Teléfono</label>
            <input value={telefono} onChange={(e) => setTelefono(e.target.value)} maxLength={30} style={inputStyle} />
          </div>
        </div>
        <div>
          <label style={labelStyle}>Correo de radicación de facturas</label>
          <input type="email" value={correoFacturacion} onChange={(e) => setCorreoFacturacion(e.target.value)} maxLength={150} placeholder="Ej: recepcionfacturas@cliente.com" style={inputStyle} />
          <p style={{ ...subText, marginTop: 4 }}>Se mostrará como recordatorio al registrar cada factura.</p>
        </div>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <div style={{ flex: 1, minWidth: 200 }}>
            <label style={labelStyle} htmlFor="cli-dominios">Dominios de correo</label>
            <input id="cli-dominios" value={dominios} onChange={(e) => setDominios(e.target.value)} maxLength={500} placeholder="Ej: italcol.com, italcol.com.co" style={inputStyle} />
            <p style={{ ...subText, marginTop: 4 }}>Separados por coma. Los del correo de contacto y de facturación se reconocen solos.</p>
          </div>
          <div style={{ flex: 1, minWidth: 200 }}>
            <label style={labelStyle} htmlFor="cli-patron">Patrón de la referencia en el asunto</label>
            <input id="cli-patron" value={patron} onChange={(e) => setPatron(e.target.value)} maxLength={200} placeholder="Ej: SCN\s*\d+" style={{ ...inputStyle, fontFamily: "ui-monospace, monospace" }} />
            <p style={{ ...subText, marginTop: 4 }}>Opcional. Con él, el sistema toma el número de solicitud del asunto (p. ej. «SCN 5667»).</p>
          </div>
        </div>
        {error && <div style={errorBox}>{error}</div>}
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
            {guardando ? "Guardando..." : cliente ? "Guardar cambios" : "Crear cliente"}
          </button>
        </div>
      </form>
    </Modal>
  );
}

const iconButton: React.CSSProperties = {
  padding: 6, borderRadius: 8, border: "none", cursor: "pointer", display: "flex",
  backgroundColor: "rgba(240,237,232,0.6)", color: "var(--color-dark-brown)",
};
