"use client";

import { FacturaCobros } from "../FacturaCobros";
import { useState, useEffect, useCallback, FormEvent } from "react";
import { useParams, useRouter } from "next/navigation";
import {
  ArrowLeft, ArrowRight, Upload, Pencil, Ban, Check, FileText, ExternalLink, MessageSquare,
  Flag, Paperclip, Edit3, XCircle, Send,
  Mail,
} from "lucide-react";
import {
  fetchContrato,
  fetchPlantas,
  avanzarContrato,
  subirDocumentoContrato,
  comentarContrato,
  cancelarContrato,
  actualizarContrato,
  type ContratoDetalleDTO,
  type DocumentoContratoDTO,
  type EventoContratoDTO,
  type EtapaContrato,
  type TipoDocumentoContrato,
  type PlantaDTO,
} from "@/lib/api";
import {
  FLUJO, ETAPA, DOCUMENTO, AYUDA_AVANCE, EtapaBadge, Modal, fechaCorta, fechaHora, tamano, validarArchivo,
  ACEPTA_ARCHIVOS, card, labelStyle, inputStyle, primaryButton, secondaryButton, errorBox, subText,
} from "../comun";
import { SelectorArchivos } from "../../_componentes/SelectorArchivos";
import {
  CamposValorCotizacion, EstadoLectura, VALOR_VACIO, calcular, errorValor, pesos, useLecturaDocumento, valorDesdeLectura,
  type ValorCotizacionForm,
} from "../ValorCotizacion";
import { EtiquetaIA } from "../NuevaSolicitud";
import { SelectorResponsable } from "../SelectorResponsable";

/** Documento propio de cada etapa (el que se puede volver a cargar como nueva versión). */
const DOC_DE_ETAPA: Partial<Record<EtapaContrato, TipoDocumentoContrato>> = {
  SOLICITUD: "SOLICITUD",
  COTIZACION: "COTIZACION",
  EN_EJECUCION: "ORDEN_COMPRA",
  FINALIZADO: "ACTA_FINALIZACION",
  FACTURADO: "FACTURA",
};

const ORDEN_DOCUMENTOS: TipoDocumentoContrato[] = [
  "SOLICITUD", "COTIZACION", "ORDEN_COMPRA", "ACTA_FINALIZACION", "FACTURA", "OTRO",
];

type Accion = "avanzar" | "documento" | "editar" | "cancelar" | null;

export default function ContratoDetallePage() {
  const params = useParams<{ id: string }>();
  const router = useRouter();
  const id = Number(params.id);
  const [c, setC] = useState<ContratoDetalleDTO | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [accion, setAccion] = useState<Accion>(null);

  const cargar = useCallback(async () => {
    try {
      setC(await fetchContrato(id));
      setError(null);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cargar el contrato");
    }
  }, [id]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  function actualizado(nuevo: ContratoDetalleDTO) {
    setC(nuevo);
    setAccion(null);
  }

  if (error && !c) {
    return (
      <div>
        <BotonVolver onClick={() => router.push("/dashboard/contratos")} />
        <div style={errorBox}>{error}</div>
      </div>
    );
  }
  if (!c) return <div style={{ padding: 40, color: "var(--color-gray)" }}>Cargando...</div>;

  const cerrado = c.etapa === "FACTURADO" || c.etapa === "CANCELADO";

  return (
    <div>
      <BotonVolver onClick={() => router.push("/dashboard/contratos")} />

      {/* Encabezado */}
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 16, flexWrap: "wrap", marginBottom: 18 }}>
        <div>
          <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap" }}>
            <span style={{ fontSize: 13, fontWeight: 800, color: "var(--color-primary)" }}>
              {c.numeroOrdenCompra ? `OC ${c.numeroOrdenCompra}` : c.identificador}
            </span>
            <EtapaBadge etapa={c.etapa} />
          </div>
          <h1 style={{ fontSize: 22, fontWeight: 700, color: "var(--color-dark-brown)", marginTop: 4 }}>{c.titulo}</h1>
          <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 2 }}>
            {c.cliente.nombre}{c.numeroOrdenCompra && c.referenciaCliente ? ` · Solicitud ${c.referenciaCliente}` : ""}
          </p>
        </div>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          {!cerrado && c.siguienteEtapa && (
            <button onClick={() => setAccion("avanzar")} style={primaryButton}>
              Pasar a {ETAPA[c.siguienteEtapa].label} <ArrowRight size={16} />
            </button>
          )}
          {c.etapa !== "CANCELADO" && (
            <button onClick={() => setAccion("documento")} style={secondaryButton}><Upload size={15} /> Agregar documento</button>
          )}
          {c.enlaceCorreo && (
            <a href={c.enlaceCorreo} target="_blank" rel="noopener noreferrer" style={{ ...secondaryButton, textDecoration: "none" }}
              title="Abre el correo original en Gmail (con la cuenta conectada)">
              <Mail size={15} aria-hidden /> Ver correo
            </a>
          )}
          <button onClick={() => setAccion("editar")} style={secondaryButton}><Pencil size={15} /> Editar</button>
          {!cerrado && (
            <button onClick={() => setAccion("cancelar")} style={{ ...secondaryButton, color: "var(--color-primary)" }}><Ban size={15} /> Cancelar</button>
          )}
        </div>
      </div>

      <Stepper etapa={c.etapa} />

      {c.etapa === "CANCELADO" && c.motivoCancelacion && (
        <div style={{ ...errorBox, marginTop: 14 }}><strong>Motivo de cancelación:</strong> {c.motivoCancelacion}</div>
      )}

      <div style={{ display: "flex", gap: 18, alignItems: "flex-start", flexWrap: "wrap", marginTop: 18 }}>
        {/* Columna izquierda: datos y documentos */}
        <div style={{ flex: "3 1 420px", display: "flex", flexDirection: "column", gap: 16, minWidth: 0 }}>
          <div style={{ ...card, padding: 18 }}>
            <h3 style={tituloSeccion}>Datos del servicio</h3>
            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(170px, 1fr))", gap: 12, marginTop: 12 }}>
              <Dato label="N.° de solicitud del cliente" valor={c.referenciaCliente ?? "—"} />
              <Dato label="Fecha de solicitud" valor={fechaCorta(c.fechaSolicitud)} />
              <Dato label="Entrega pactada" valor={fechaCorta(c.fechaFinEstimada)} />
              <Dato label="Planta" valor={c.plantaNombre ?? "—"} />
              <Dato label="Valor cotizado" valor={c.valorTotal != null ? pesos(c.valorTotal) : "—"}
                detalle={c.valorTotal != null ? `${pesos(c.valorSubtotal)} + IVA ${c.ivaPorcentaje ?? 0} %` : undefined} />
              <Dato label="Responsable" valor={c.responsable ?? "—"} />
              <Dato label="En esta etapa desde" valor={fechaCorta(c.fechaEtapaActual)} />
              <Dato label="Contacto del cliente" valor={c.cliente.contactoNombre ?? "—"} detalle={[c.cliente.contactoEmail, c.cliente.contactoTelefono].filter(Boolean).join(" · ")} />
              <Dato label="Registrado por" valor={c.creadoPor ?? "—"} />
            </div>
            {c.descripcion && (
              <p style={{ fontSize: 13, color: "var(--color-dark-brown)", marginTop: 14, whiteSpace: "pre-wrap", lineHeight: 1.5 }}>{c.descripcion}</p>
            )}
          </div>

          {c.numeroOrdenCompra && (
            <div style={{ ...card, padding: 18, borderColor: `${ETAPA.EN_EJECUCION.color}55` }}>
              <h3 style={tituloSeccion}>Orden de compra</h3>
              <p style={{ ...subText, marginTop: 2 }}>Este número debe figurar en remisiones, actas y facturas.</p>
              <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(170px, 1fr))", gap: 12, marginTop: 12 }}>
                <Dato label="Número" valor={c.numeroOrdenCompra} />
                <Dato label="Fecha de la orden" valor={fechaCorta(c.fechaOrden)} />
                <Dato label="Sitio de entrega" valor={c.sitioEntrega ?? "—"} />
                <Dato label="Solicitado por" valor={c.solicitadoPor ?? "—"} />
                <Dato label="Comprador" valor={c.comprador ?? "—"} />
                <Dato label="Centro de costo" valor={c.centroCosto ?? "—"} />
                <Dato label="Valor de la orden" valor={c.ordenTotal != null ? pesos(c.ordenTotal) : "—"}
                  detalle={c.ordenTotal != null ? `${pesos(c.ordenSubtotal)} + IVA ${c.ordenIvaPorcentaje ?? 0} %` : undefined} />
                <Dato label="Radicación de facturas" valor={c.cliente.correoFacturacion ?? "—"} />
              </div>
            </div>
          )}

          {c.facturaTotal != null && <FacturaCobros contrato={c} />}

          <div style={{ ...card, padding: 18 }}>
            <h3 style={tituloSeccion}>Documentos ({c.documentos.length})</h3>
            <div style={{ display: "flex", flexDirection: "column", gap: 14, marginTop: 12 }}>
              {ORDEN_DOCUMENTOS.map((tipo) => {
                const docs = c.documentos.filter((d) => d.tipo === tipo);
                if (docs.length === 0) return null;
                return (
                  <div key={tipo}>
                    <div style={{ fontSize: 12, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.5, marginBottom: 6 }}>
                      {DOCUMENTO[tipo]}
                    </div>
                    {[...docs].reverse().map((d, i) => <FilaDocumento key={d.id} d={d} vigente={i === 0 && tipo !== "FACTURA" && tipo !== "OTRO"} />)}
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        {/* Columna derecha: bitácora */}
        <div style={{ flex: "2 1 320px", minWidth: 0 }}>
          <Bitacora contrato={c} onActualizado={setC} />
        </div>
      </div>

      {accion === "avanzar" && c.siguienteEtapa && c.documentoParaAvanzar && (
        <AvanzarModal contrato={c} onClose={() => setAccion(null)} onHecho={actualizado} />
      )}
      {accion === "documento" && <DocumentoModal contrato={c} onClose={() => setAccion(null)} onHecho={actualizado} />}
      {accion === "editar" && <EditarModal contrato={c} onClose={() => setAccion(null)} onHecho={actualizado} />}
      {accion === "cancelar" && <CancelarModal contrato={c} onClose={() => setAccion(null)} onHecho={actualizado} />}
    </div>
  );
}

// ─── Piezas de la página ────────────────────────────────────────────────────

function BotonVolver({ onClick }: { onClick: () => void }) {
  return (
    <button onClick={onClick} style={{ display: "flex", alignItems: "center", gap: 6, border: "none", background: "none", cursor: "pointer", color: "var(--color-gray)", fontSize: 13, fontWeight: 600, marginBottom: 14, padding: 0 }}>
      <ArrowLeft size={16} /> Contratos
    </button>
  );
}

function Stepper({ etapa }: { etapa: EtapaContrato }) {
  const cancelado = etapa === "CANCELADO";
  const indiceActual = FLUJO.indexOf(etapa);
  return (
    <div style={{ ...card, padding: "16px 18px", display: "flex", alignItems: "center", gap: 6, overflowX: "auto" }}>
      {FLUJO.map((e, i) => {
        const hecho = !cancelado && i < indiceActual;
        const actual = !cancelado && i === indiceActual;
        const color = hecho || actual ? ETAPA[e].color : "#CBC3B8";
        return (
          <div key={e} style={{ display: "flex", alignItems: "center", gap: 6, flex: i < FLUJO.length - 1 ? 1 : "none", minWidth: 0 }}>
            <div style={{ display: "flex", alignItems: "center", gap: 8, whiteSpace: "nowrap" }}>
              <div style={{
                width: 26, height: 26, borderRadius: "50%", display: "flex", alignItems: "center", justifyContent: "center",
                fontSize: 12, fontWeight: 700, flexShrink: 0,
                backgroundColor: hecho ? color : actual ? `${color}22` : "#F3F0EB",
                color: hecho ? "#FFF" : color, border: actual ? `2px solid ${color}` : "none",
              }}>
                {hecho ? <Check size={14} /> : i + 1}
              </div>
              <span style={{ fontSize: 12, fontWeight: actual ? 700 : 600, color: hecho || actual ? "var(--color-dark-brown)" : "var(--color-gray)" }}>
                {ETAPA[e].label}
              </span>
            </div>
            {i < FLUJO.length - 1 && <div style={{ flex: 1, height: 2, minWidth: 16, backgroundColor: hecho ? color : "#E8E2D9" }} />}
          </div>
        );
      })}
    </div>
  );
}

function Dato({ label, valor, detalle }: { label: string; valor: string; detalle?: string }) {
  return (
    <div>
      <div style={subText}>{label}</div>
      <div style={{ fontSize: 13, fontWeight: 600, color: "var(--color-dark-brown)", wordBreak: "break-word" }}>{valor}</div>
      {detalle && <div style={subText}>{detalle}</div>}
    </div>
  );
}

function FilaDocumento({ d, vigente }: { d: DocumentoContratoDTO; vigente: boolean }) {
  return (
    <div style={{ display: "flex", alignItems: "flex-start", gap: 10, padding: "10px 12px", borderRadius: 12, border: "1px solid var(--color-beige)", marginBottom: 6 }}>
      <FileText size={18} style={{ color: "var(--color-primary)", flexShrink: 0, marginTop: 2 }} />
      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ fontSize: 13, fontWeight: 600, color: "var(--color-dark-brown)", wordBreak: "break-all" }}>
          {d.nombreArchivo}
          {d.version > 1 && <span style={{ ...subText, marginLeft: 6 }}>v{d.version}</span>}
          {vigente && d.version > 1 && <span style={{ fontSize: 10, fontWeight: 700, color: "var(--color-green)", marginLeft: 6 }}>VIGENTE</span>}
        </div>
        <div style={subText}>
          {d.numero && <>N.° {d.numero} · </>}
          {fechaHora(d.subidoEn)} · {d.subidoPor}{d.tamanoBytes ? ` · ${tamano(d.tamanoBytes)}` : ""}
        </div>
        {d.nota && <div style={{ fontSize: 12, color: "var(--color-dark-brown)", marginTop: 3 }}>{d.nota}</div>}
      </div>
      {d.url && (
        <a href={d.url} target="_blank" rel="noopener noreferrer" style={{ display: "flex", alignItems: "center", gap: 4, fontSize: 12, fontWeight: 600, color: "var(--color-primary)", flexShrink: 0 }}>
          Ver <ExternalLink size={12} />
        </a>
      )}
    </div>
  );
}

const ICONO_EVENTO: Record<EventoContratoDTO["tipo"], React.ReactNode> = {
  CREADO: <Flag size={13} />,
  CAMBIO_ETAPA: <ArrowRight size={13} />,
  DOCUMENTO: <Paperclip size={13} />,
  COMENTARIO: <MessageSquare size={13} />,
  EDITADO: <Edit3 size={13} />,
  CANCELADO: <XCircle size={13} />,
};

function Bitacora({ contrato, onActualizado }: { contrato: ContratoDetalleDTO; onActualizado: (c: ContratoDetalleDTO) => void }) {
  const [texto, setTexto] = useState("");
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function comentar(e: FormEvent) {
    e.preventDefault();
    if (!texto.trim()) return;
    setEnviando(true);
    setError(null);
    try {
      onActualizado(await comentarContrato(contrato.id, texto.trim()));
      setTexto("");
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al guardar el comentario");
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div style={{ ...card, padding: 18 }}>
      <h3 style={tituloSeccion}>Bitácora</h3>
      <p style={{ ...subText, marginTop: 2 }}>Registro permanente de todo lo que pasa con el contrato.</p>

      <form onSubmit={comentar} style={{ display: "flex", gap: 8, marginTop: 12 }}>
        <input value={texto} onChange={(e) => setTexto(e.target.value)} maxLength={1000} placeholder="Agregar un comentario..." style={{ ...inputStyle, flex: 1 }} />
        <button type="submit" disabled={enviando || !texto.trim()} title="Comentar" style={{ ...primaryButton, padding: "9px 12px", opacity: texto.trim() ? 1 : 0.5 }}>
          <Send size={15} />
        </button>
      </form>
      {error && <div style={{ ...errorBox, marginTop: 10 }}>{error}</div>}

      <div style={{ marginTop: 16 }}>
        {contrato.eventos.map((e, i) => {
          const color = e.etapaNueva ? ETAPA[e.etapaNueva].color : e.tipo === "COMENTARIO" ? "#7C7368" : "#B0A090";
          return (
            <div key={e.id} style={{ display: "flex", gap: 10 }}>
              <div style={{ display: "flex", flexDirection: "column", alignItems: "center" }}>
                <div style={{ width: 26, height: 26, borderRadius: "50%", display: "flex", alignItems: "center", justifyContent: "center", color, backgroundColor: `${color}1F`, flexShrink: 0 }}>
                  {ICONO_EVENTO[e.tipo]}
                </div>
                {i < contrato.eventos.length - 1 && <div style={{ width: 2, flex: 1, backgroundColor: "var(--color-beige)", minHeight: 14 }} />}
              </div>
              <div style={{ paddingBottom: 14, minWidth: 0 }}>
                <div style={{ fontSize: 13, color: "var(--color-dark-brown)", fontWeight: e.tipo === "CAMBIO_ETAPA" ? 700 : 500, wordBreak: "break-word" }}>
                  {e.descripcion}
                </div>
                <div style={subText}>{fechaHora(e.fecha)} · {e.usuarioNombre || e.usuarioEmail}</div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

// ─── Acciones ───────────────────────────────────────────────────────────────

interface AccionProps {
  contrato: ContratoDetalleDTO;
  onClose: () => void;
  onHecho: (c: ContratoDetalleDTO) => void;
}

function AvanzarModal({ contrato, onClose, onHecho }: AccionProps) {
  const tipo = contrato.documentoParaAvanzar!;
  const destino = contrato.siguienteEtapa!;
  const esFactura = tipo === "FACTURA";
  const esOrden = tipo === "ORDEN_COMPRA";
  const esCotizacion = tipo === "COTIZACION";
  const pideValor = esCotizacion || esOrden || esFactura;
  // La factura parte del valor de la orden de compra (o de la cotización); se ajusta si la factura difiere
  const [valor, setValor] = useState<ValorCotizacionForm>(() => {
    const sub = esFactura ? contrato.ordenSubtotal ?? contrato.valorSubtotal : null;
    const iva = esFactura ? contrato.ordenIvaPorcentaje ?? contrato.ivaPorcentaje : null;
    return sub != null ? { subtotal: Math.round(sub).toLocaleString("es-CO"), iva: String(iva ?? 19) } : VALOR_VACIO;
  });
  const [vence, setVence] = useState(() => {
    const d = new Date(); d.setDate(d.getDate() + 30);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  });
  const lectura = useLecturaDocumento();
  const [ia, setIa] = useState<Set<string>>(new Set());
  const [totalDocumento, setTotalDocumento] = useState<number | null>(null);
  const IA = (campo: string) => ia.has(campo) && <EtiquetaIA titulo="Leído del PDF; revísalo" />;

  async function elegirArchivo(f: File | null) {
    setArchivo(f);
    if (!esCotizacion && !esOrden) return;
    setIa(new Set());
    setTotalDocumento(null);
    const l = await lectura.leer(esOrden ? "ORDEN_COMPRA" : "COTIZACION", f);
    if (!l) return;
    const marcados = new Set<string>();
    const poner = (campo: string, v: string | null, set: (v: string) => void) => { if (v) { set(v); marcados.add(campo); } };
    poner("numero", l.numero, setNumero);
    if (esOrden) {
      poner("fechaOrden", l.fecha, setFechaOrden);
      poner("fechaEntrega", l.fechaEntrega, setFechaEntrega);
      poner("sitio", l.sitioEntrega, setSitio);
      poner("solicitadoPor", l.solicitadoPor, setSolicitadoPor);
      poner("comprador", l.comprador, setComprador);
      poner("centroCosto", l.centroCosto, setCentroCosto);
      if (l.plantaId) { setPlantaId(l.plantaId); marcados.add("plantaId"); }
    }
    const v = valorDesdeLectura(l);
    if (v) { setValor(v); marcados.add("valor"); setTotalDocumento(l.total); }
    setIa(marcados);
  }
  const [archivo, setArchivo] = useState<File | null>(null);
  const [numero, setNumero] = useState("");
  const [nota, setNota] = useState("");
  // Datos de la orden de compra
  const [fechaOrden, setFechaOrden] = useState("");
  const [fechaEntrega, setFechaEntrega] = useState(contrato.fechaFinEstimada ?? "");
  const [sitio, setSitio] = useState(contrato.sitioEntrega ?? "");
  const [plantaId, setPlantaId] = useState<number | "">(contrato.plantaId ?? "");
  const [solicitadoPor, setSolicitadoPor] = useState(contrato.solicitadoPor ?? "");
  const [comprador, setComprador] = useState(contrato.comprador ?? "");
  const [centroCosto, setCentroCosto] = useState(contrato.centroCosto ?? "");
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (esOrden) fetchPlantas(true).then(setPlantas).catch(() => setPlantas([]));
  }, [esOrden]);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    const err = validarArchivo(archivo)
      ?? (esFactura && !numero.trim() ? "Indica el número de la factura." : null)
      ?? (esOrden && !numero.trim() ? "Indica el número de la orden de compra." : null)
      ?? (pideValor ? errorValor(valor) : null);
    if (err) return setError(err);
    setGuardando(true);
    setError(null);
    try {
      const orden = esOrden ? {
        fechaOrden: fechaOrden || undefined,
        fechaEntrega: fechaEntrega || undefined,
        sitioEntrega: sitio.trim() || undefined,
        plantaId: plantaId || null,
        solicitadoPor: solicitadoPor.trim() || undefined,
        comprador: comprador.trim() || undefined,
        centroCosto: centroCosto.trim() || undefined,
      } : undefined;
      const v = pideValor ? calcular(valor) : null;
      onHecho(await avanzarContrato(contrato.id, archivo!, numero.trim() || undefined, nota.trim() || undefined, orden,
        v ? { subtotal: v.subtotal, ivaPorcentaje: v.pct } : undefined, esFactura && vence ? vence : undefined));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al avanzar el contrato");
      setGuardando(false);
    }
  }

  return (
    <Modal title={`Pasar a ${ETAPA[destino].label}`} subtitle={`${contrato.identificador} · ${contrato.titulo}`} onClose={onClose} maxWidth={esOrden ? 620 : 520}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div style={{ padding: 12, borderRadius: 12, fontSize: 13, backgroundColor: `${ETAPA[destino].color}14`, color: "var(--color-dark-brown)" }}>
          Para continuar, adjunta <strong>{DOCUMENTO[tipo].toLowerCase()}</strong>. {AYUDA_AVANCE[tipo]}
        </div>

        {esFactura && (
          <div style={{ padding: 12, borderRadius: 12, fontSize: 13, border: "1px solid var(--color-beige)", color: "var(--color-dark-brown)", lineHeight: 1.5 }}>
            {contrato.numeroOrdenCompra
              ? <>La factura debe citar la orden de compra <strong>{contrato.numeroOrdenCompra}</strong>.</>
              : <>Este contrato no tiene orden de compra registrada.</>}
            {contrato.cliente.correoFacturacion && (
              <> Envíala a <strong>{contrato.cliente.correoFacturacion}</strong>.</>
            )}
          </div>
        )}

        <div>
          <label style={labelStyle}>{DOCUMENTO[tipo]} *</label>
          <SelectorArchivos accept={ACEPTA_ARCHIVOS} required archivos={archivo ? [archivo] : []}
            onChange={(l) => elegirArchivo(l[0] ?? null)}
            ayuda={esCotizacion || esOrden ? "Si es PDF, sus datos se llenan solos · máx. 10 MB" : "PDF, imagen, Word o Excel · máx. 10 MB"} />
          <EstadoLectura leyendo={lectura.leyendo} aviso={lectura.aviso} />
        </div>
        {pideValor && (
          <CamposValorCotizacion valor={valor} onChange={(v) => { setValor(v); setTotalDocumento(null); }}
            titulo={esFactura ? "Valor de la factura" : esOrden ? "Valor de la orden de compra" : "Valor de la cotización"}
            anterior={esFactura ? contrato.ordenTotal ?? contrato.valorTotal : esOrden ? contrato.valorTotal : undefined}
            ia={ia.has("valor")} totalDocumento={totalDocumento} labelStyle={labelStyle} inputStyle={inputStyle} />
        )}
        {esFactura && (
          <div>
            <label htmlFor="factura-vence" style={labelStyle}>Vence el</label>
            <input id="factura-vence" type="date" value={vence} onChange={(e) => setVence(e.target.value)} style={inputStyle} />
            <p style={{ fontSize: 12, color: "var(--color-gray)", marginTop: 4 }}>Queda en Finanzas → Balance como cuenta por cobrar hasta que registres el pago del cliente.</p>
          </div>
        )}
        <div>
          <label style={labelStyle}>{esFactura ? "Número de factura *" : esOrden ? "Número de la orden de compra *" : "Número del documento"} {IA("numero")}</label>
          <input
            value={numero}
            onChange={(e) => setNumero(e.target.value)}
            required={esFactura || esOrden}
            maxLength={esOrden ? 50 : 60}
            placeholder={esFactura ? "Ej: FE-1024" : esOrden ? "Ej: 006-OCN-00005626" : "Opcional"}
            style={inputStyle}
          />
        </div>

        {esOrden && (
          <div style={{ border: "1px solid var(--color-beige)", borderRadius: 14, padding: 14, display: "flex", flexDirection: "column", gap: 12 }}>
            <span style={{ fontSize: 12, fontWeight: 700, color: "var(--color-dark-brown)", textTransform: "uppercase", letterSpacing: 0.5 }}>
              Datos de la orden
            </span>
            <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
              <div style={{ flex: 1, minWidth: 150 }}>
                <label style={labelStyle}>Fecha de la orden {IA("fechaOrden")}</label>
                <input type="date" value={fechaOrden} onChange={(e) => setFechaOrden(e.target.value)} style={inputStyle} />
              </div>
              <div style={{ flex: 1, minWidth: 150 }}>
                <label style={labelStyle}>Fecha de entrega {IA("fechaEntrega")}</label>
                <input type="date" value={fechaEntrega} onChange={(e) => setFechaEntrega(e.target.value)} style={inputStyle} />
              </div>
            </div>
            <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
              <div style={{ flex: 1, minWidth: 180 }}>
                <label style={labelStyle}>Sitio de entrega {IA("sitio")}</label>
                <input value={sitio} onChange={(e) => setSitio(e.target.value)} maxLength={200} placeholder="Ej: Planta Palermo, puesto 104" style={inputStyle} />
              </div>
              {plantas.length > 0 && (
                <div style={{ flex: 1, minWidth: 160 }}>
                  <label style={labelStyle}>Planta {IA("plantaId")}</label>
                  <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={inputStyle}>
                    <option value="">Sin definir</option>
                    {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
                  </select>
                </div>
              )}
            </div>
            <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
              <div style={{ flex: 1, minWidth: 150 }}>
                <label style={labelStyle}>Solicitado por {IA("solicitadoPor")}</label>
                <input value={solicitadoPor} onChange={(e) => setSolicitadoPor(e.target.value)} maxLength={150} style={inputStyle} />
              </div>
              <div style={{ flex: 1, minWidth: 150 }}>
                <label style={labelStyle}>Comprador {IA("comprador")}</label>
                <input value={comprador} onChange={(e) => setComprador(e.target.value)} maxLength={150} style={inputStyle} />
              </div>
              <div style={{ flex: 1, minWidth: 120 }}>
                <label style={labelStyle}>Centro de costo {IA("centroCosto")}</label>
                <input value={centroCosto} onChange={(e) => setCentroCosto(e.target.value)} maxLength={100} placeholder="Ej: CC 0104" style={inputStyle} />
              </div>
            </div>
          </div>
        )}

        <div>
          <label style={labelStyle}>Nota</label>
          <textarea value={nota} onChange={(e) => setNota(e.target.value)} maxLength={500} rows={2} placeholder="Opcional" style={{ ...inputStyle, resize: "vertical" }} />
        </div>
        {error && <div style={errorBox}>{error}</div>}
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando || lectura.leyendo} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
            {guardando ? "Guardando..." : `Pasar a ${ETAPA[destino].label}`}
          </button>
        </div>
      </form>
    </Modal>
  );
}

function DocumentoModal({ contrato, onClose, onHecho }: AccionProps) {
  const propio = DOC_DE_ETAPA[contrato.etapa];
  const opciones: TipoDocumentoContrato[] = propio ? [propio, "OTRO"] : ["OTRO"];
  const [tipo, setTipo] = useState<TipoDocumentoContrato>(opciones[0]);
  const [archivo, setArchivo] = useState<File | null>(null);
  const [numero, setNumero] = useState("");
  const [nota, setNota] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const esFactura = tipo === "FACTURA";
  const esOrden = tipo === "ORDEN_COMPRA";
  const esCotizacion = tipo === "COTIZACION";
  const [valor, setValor] = useState<ValorCotizacionForm>(() => contrato.valorSubtotal != null
    ? { subtotal: contrato.valorSubtotal.toLocaleString("es-CO"), iva: String(contrato.ivaPorcentaje ?? 19) }
    : VALOR_VACIO);
  const lectura = useLecturaDocumento();
  const [ia, setIa] = useState<Set<string>>(new Set());
  const [totalDocumento, setTotalDocumento] = useState<number | null>(null);
  const [valorOrden, setValorOrden] = useState<ValorCotizacionForm>(() => contrato.ordenSubtotal != null
    ? { subtotal: contrato.ordenSubtotal.toLocaleString("es-CO"), iva: String(contrato.ordenIvaPorcentaje ?? 19) }
    : VALOR_VACIO);

  async function elegirArchivo(f: File | null) {
    setArchivo(f);
    setIa(new Set());
    setTotalDocumento(null);
    if (!esCotizacion && !esOrden) return;
    const l = await lectura.leer(esOrden ? "ORDEN_COMPRA" : "COTIZACION", f);
    if (!l) return;
    const marcados = new Set<string>();
    if (l.numero) { setNumero(l.numero); marcados.add("numero"); }
    const v = valorDesdeLectura(l);
    if (v) { (esOrden ? setValorOrden : setValor)(v); marcados.add("valor"); setTotalDocumento(l.total); }
    setIa(marcados);
  }

  // Nueva versión de la orden: por defecto conserva su número
  useEffect(() => {
    setNumero(esOrden ? contrato.numeroOrdenCompra ?? "" : "");
  }, [esOrden, contrato.numeroOrdenCompra]);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    const err = validarArchivo(archivo) ?? (esFactura && !numero.trim() ? "Indica el número de la factura." : null)
      ?? (esCotizacion ? errorValor(valor) : null);
    if (err) return setError(err);
    setGuardando(true);
    setError(null);
    try {
      const v = esCotizacion ? calcular(valor) : esOrden && errorValor(valorOrden) === null ? calcular(valorOrden) : null;
      onHecho(await subirDocumentoContrato(contrato.id, tipo, archivo!, numero.trim() || undefined, nota.trim() || undefined,
        v ? { subtotal: v.subtotal, ivaPorcentaje: v.pct } : undefined));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al subir el documento");
      setGuardando(false);
    }
  }

  return (
    <Modal title="Agregar documento" subtitle={`${contrato.identificador} · se mantiene en ${ETAPA[contrato.etapa].label}`} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div>
          <label style={labelStyle}>Tipo de documento *</label>
          <select value={tipo} onChange={(e) => setTipo(e.target.value as TipoDocumentoContrato)} style={inputStyle}>
            {opciones.map((t) => (
              <option key={t} value={t}>
                {t === "OTRO" ? "Otro (anexo, correo, acta, etc.)" : t === "FACTURA" ? "Otra factura" : `${DOCUMENTO[t]} (nueva versión)`}
              </option>
            ))}
          </select>
          <p style={{ ...subText, marginTop: 4 }}>Las versiones anteriores se conservan en el historial.</p>
        </div>
        <div>
          <label style={labelStyle}>Archivo *</label>
          <SelectorArchivos accept={ACEPTA_ARCHIVOS} required archivos={archivo ? [archivo] : []}
            onChange={(l) => elegirArchivo(l[0] ?? null)}
            ayuda={esCotizacion || esOrden ? "Si es PDF, sus datos se llenan solos · máx. 10 MB" : "PDF, imagen, Word o Excel · máx. 10 MB"} />
          <EstadoLectura leyendo={lectura.leyendo} aviso={lectura.aviso} />
        </div>
        <div>
          <label style={labelStyle}>{esFactura ? "Número de factura *" : esOrden ? "Número de la orden de compra" : "Número del documento"} {ia.has("numero") && <EtiquetaIA titulo="Leído del PDF; revísalo" />}</label>
          <input value={numero} onChange={(e) => setNumero(e.target.value)} required={esFactura} maxLength={60} placeholder={esFactura ? "Ej: FE-1025" : "Opcional"} style={inputStyle} />
          {esOrden && <p style={{ ...subText, marginTop: 4 }}>Si la nueva versión trae otro número, el contrato quedará con ese número y el cambio se registrará.</p>}
          {esFactura && contrato.numeroOrdenCompra && (
            <p style={{ ...subText, marginTop: 4 }}>
              Debe citar la orden {contrato.numeroOrdenCompra}{contrato.cliente.correoFacturacion ? ` · Enviar a ${contrato.cliente.correoFacturacion}` : ""}
            </p>
          )}
        </div>
        {esCotizacion && (
          <CamposValorCotizacion valor={valor} onChange={(v) => { setValor(v); setTotalDocumento(null); }} anterior={contrato.valorTotal}
            ia={ia.has("valor")} totalDocumento={totalDocumento} labelStyle={labelStyle} inputStyle={inputStyle} />
        )}
        {esOrden && (
          <CamposValorCotizacion valor={valorOrden} onChange={(v) => { setValorOrden(v); setTotalDocumento(null); }}
            titulo="Valor de la orden de compra" anterior={contrato.ordenTotal}
            ia={ia.has("valor")} totalDocumento={totalDocumento} labelStyle={labelStyle} inputStyle={inputStyle} />
        )}
        <div>
          <label style={labelStyle}>Nota</label>
          <textarea value={nota} onChange={(e) => setNota(e.target.value)} maxLength={500} rows={2} placeholder="Ej: Ajuste de alcance solicitado por el cliente" style={{ ...inputStyle, resize: "vertical" }} />
        </div>
        {error && <div style={errorBox}>{error}</div>}
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando || lectura.leyendo} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
            {guardando ? "Subiendo..." : "Subir documento"}
          </button>
        </div>
      </form>
    </Modal>
  );
}

function EditarModal({ contrato, onClose, onHecho }: AccionProps) {
  const [referencia, setReferencia] = useState(contrato.referenciaCliente ?? "");
  const [titulo, setTitulo] = useState(contrato.titulo);
  const [descripcion, setDescripcion] = useState(contrato.descripcion ?? "");
  const [responsable, setResponsable] = useState(contrato.responsable ?? "");
  const [fechaSolicitud, setFechaSolicitud] = useState(contrato.fechaSolicitud);
  const [fechaFin, setFechaFin] = useState(contrato.fechaFinEstimada ?? "");
  const [plantaId, setPlantaId] = useState<number | "">(contrato.plantaId ?? "");
  const [numeroOrden, setNumeroOrden] = useState(contrato.numeroOrdenCompra ?? "");
  const [fechaOrden, setFechaOrden] = useState(contrato.fechaOrden ?? "");
  const [sitio, setSitio] = useState(contrato.sitioEntrega ?? "");
  const [solicitadoPor, setSolicitadoPor] = useState(contrato.solicitadoPor ?? "");
  const [comprador, setComprador] = useState(contrato.comprador ?? "");
  const [centroCosto, setCentroCosto] = useState(contrato.centroCosto ?? "");
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Desde la ejecución el contrato se identifica por su orden de compra
  const ordenObligatoria = ["EN_EJECUCION", "FINALIZADO", "FACTURADO"].includes(contrato.etapa);

  useEffect(() => {
    fetchPlantas().then(setPlantas).catch(() => setPlantas([]));
  }, []);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    try {
      onHecho(await actualizarContrato(contrato.id, {
        clienteId: contrato.cliente.id,
        referenciaCliente: referencia.trim() || undefined,
        titulo: titulo.trim(),
        descripcion: descripcion.trim() || undefined,
        responsable: responsable.trim() || undefined,
        fechaSolicitud: fechaSolicitud || undefined,
        fechaFinEstimada: fechaFin || null,
        plantaId: plantaId || null,
        numeroOrdenCompra: numeroOrden.trim() || undefined,
        fechaOrden: fechaOrden || null,
        sitioEntrega: sitio.trim() || undefined,
        solicitadoPor: solicitadoPor.trim() || undefined,
        comprador: comprador.trim() || undefined,
        centroCosto: centroCosto.trim() || undefined,
      }));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al guardar");
      setGuardando(false);
    }
  }

  return (
    <Modal title="Editar datos del contrato" subtitle={`${contrato.identificador} · ${contrato.cliente.nombre}`} onClose={onClose} maxWidth={640}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <div>
          <label style={labelStyle}>Servicio *</label>
          <input value={titulo} onChange={(e) => setTitulo(e.target.value)} required maxLength={200} style={inputStyle} />
        </div>
        <div>
          <label style={labelStyle}>Descripción</label>
          <textarea value={descripcion} onChange={(e) => setDescripcion(e.target.value)} rows={3} style={{ ...inputStyle, resize: "vertical" }} />
        </div>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <div style={{ flex: 1, minWidth: 170 }}>
            <label style={labelStyle}>N.° de solicitud del cliente</label>
            <input value={referencia} onChange={(e) => setReferencia(e.target.value)} maxLength={100} style={inputStyle} />
          </div>
          <div style={{ flex: 1, minWidth: 170 }}>
            <label style={labelStyle}>Responsable</label>
            <SelectorResponsable value={responsable} onChange={setResponsable} style={inputStyle} />
          </div>
        </div>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <div style={{ flex: 1, minWidth: 150 }}>
            <label style={labelStyle}>Fecha de la solicitud</label>
            <input type="date" value={fechaSolicitud} onChange={(e) => setFechaSolicitud(e.target.value)} style={inputStyle} />
          </div>
          <div style={{ flex: 1, minWidth: 150 }}>
            <label style={labelStyle}>Entrega pactada</label>
            <input type="date" value={fechaFin} onChange={(e) => setFechaFin(e.target.value)} style={inputStyle} />
          </div>
          {plantas.length > 0 && (
            <div style={{ flex: 1, minWidth: 150 }}>
              <label style={labelStyle}>Planta</label>
              <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={inputStyle}>
                <option value="">Sin definir</option>
                {plantas.filter((p) => p.activa || p.id === plantaId).map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
              </select>
            </div>
          )}
        </div>

        <div style={{ border: "1px solid var(--color-beige)", borderRadius: 14, padding: 14, display: "flex", flexDirection: "column", gap: 12 }}>
          <span style={{ fontSize: 12, fontWeight: 700, color: "var(--color-dark-brown)", textTransform: "uppercase", letterSpacing: 0.5 }}>
            Orden de compra
          </span>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <div style={{ flex: 2, minWidth: 190 }}>
              <label style={labelStyle}>Número{ordenObligatoria ? " *" : ""}</label>
              <input value={numeroOrden} onChange={(e) => setNumeroOrden(e.target.value)} required={ordenObligatoria} maxLength={50} placeholder="Ej: 006-OCN-00005626" style={inputStyle} />
            </div>
            <div style={{ flex: 1, minWidth: 150 }}>
              <label style={labelStyle}>Fecha de la orden</label>
              <input type="date" value={fechaOrden} onChange={(e) => setFechaOrden(e.target.value)} style={inputStyle} />
            </div>
          </div>
          <div>
            <label style={labelStyle}>Sitio de entrega</label>
            <input value={sitio} onChange={(e) => setSitio(e.target.value)} maxLength={200} style={inputStyle} />
          </div>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <div style={{ flex: 1, minWidth: 150 }}>
              <label style={labelStyle}>Solicitado por</label>
              <input value={solicitadoPor} onChange={(e) => setSolicitadoPor(e.target.value)} maxLength={150} style={inputStyle} />
            </div>
            <div style={{ flex: 1, minWidth: 150 }}>
              <label style={labelStyle}>Comprador</label>
              <input value={comprador} onChange={(e) => setComprador(e.target.value)} maxLength={150} style={inputStyle} />
            </div>
            <div style={{ flex: 1, minWidth: 120 }}>
              <label style={labelStyle}>Centro de costo</label>
              <input value={centroCosto} onChange={(e) => setCentroCosto(e.target.value)} maxLength={100} style={inputStyle} />
            </div>
          </div>
        </div>

        <p style={subText}>El cliente no se puede cambiar. Los cambios, incluido el número de orden de compra, quedan registrados en la bitácora.</p>
        {error && <div style={errorBox}>{error}</div>}
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
          <button type="submit" disabled={guardando} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
            {guardando ? "Guardando..." : "Guardar cambios"}
          </button>
        </div>
      </form>
    </Modal>
  );
}

function CancelarModal({ contrato, onClose, onHecho }: AccionProps) {
  const [motivo, setMotivo] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    setGuardando(true);
    setError(null);
    try {
      onHecho(await cancelarContrato(contrato.id, motivo.trim()));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cancelar");
      setGuardando(false);
    }
  }

  return (
    <Modal title="Cancelar contrato" subtitle={`${contrato.identificador} · ${contrato.titulo}`} onClose={onClose}>
      <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
        <p style={{ fontSize: 13, color: "var(--color-dark-brown)" }}>
          Úsalo también cuando el cliente rechace la cotización. El contrato quedará cerrado y no podrá avanzar.
        </p>
        <div>
          <label style={labelStyle}>Motivo *</label>
          <textarea value={motivo} onChange={(e) => setMotivo(e.target.value)} required maxLength={1000} rows={3} placeholder="Ej: El cliente rechazó la cotización por presupuesto" style={{ ...inputStyle, resize: "vertical" }} />
        </div>
        {error && <div style={errorBox}>{error}</div>}
        <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
          <button type="button" onClick={onClose} style={secondaryButton}>Volver</button>
          <button type="submit" disabled={guardando || !motivo.trim()} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
            {guardando ? "Cancelando..." : "Cancelar contrato"}
          </button>
        </div>
      </form>
    </Modal>
  );
}

const tituloSeccion: React.CSSProperties = { fontSize: 15, fontWeight: 700, color: "var(--color-dark-brown)" };
