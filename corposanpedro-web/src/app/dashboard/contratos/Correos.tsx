"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  AlertTriangle, CheckCircle2, ExternalLink, Mail, Paperclip, Plug, RefreshCw, Sparkles, Unplug, X,
} from "lucide-react";
import {
  autorizarCorreo, desconectarCorreo, descartarAlerta, esSuperAdmin, fetchAlertasCorreo, fetchConexionCorreo,
  marcarAlertaAtendida,
  prellenarAlerta, revisarCorreo,
  type AlertaCorreoDTO, type ClienteDTO, type ConexionCorreoDTO, type ContratoRequest, type IntencionCorreo,
} from "@/lib/api";
import { Modal, card, errorBox, inputStyle, labelStyle, primaryButton, secondaryButton, subText, tdStyle, thStyle } from "./comun";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";
import { NuevaSolicitudModal, type InicialSolicitud } from "./NuevaSolicitud";

const INTENCION: Record<IntencionCorreo, string> = {
  SOLICITUD_NUEVA: "Solicitud nueva",
  SEGUIMIENTO: "Seguimiento",
  ORDEN_COMPRA: "Orden de compra",
  APROBACION_COTIZACION: "Aprueba cotización",
  FACTURA_PAGO: "Factura o pago",
  NINGUNA: "No es un trabajo",
};

const URGENCIA = ["Baja", "Media", "Alta"];

const mensaje = (e: unknown, d: string) => (e instanceof Error && e.message ? e.message : d);

function fechaHoraCorta(iso: string) {
  return new Date(iso).toLocaleString("es-CO", { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });
}

/** Quita "Fwd:", "RE:", "RV:"… del asunto. */
function asuntoLimpio(asunto: string | null) {
  return (asunto ?? "").replace(/^(\s*(fwd?|re|rv|reenviar|respuesta)\s*:\s*)+/i, "").trim();
}

/** El extracto como respaldo de la descripción: sin los asteriscos de negrita del correo ni espacios de más. */
function extractoLimpio(extracto: string | null) {
  return (extracto ?? "").replace(/\*+/g, " ").replace(/\s+/g, " ").trim();
}

function fechaLocal(iso: string) {
  const d = new Date(iso);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

/** Arma los datos iniciales del formulario a partir de la alerta y lo que haya sugerido la IA. */
function inicialDesde(a: AlertaCorreoDTO): InicialSolicitud {
  const p = a.prellenado ?? {};
  const ia: string[] = [];
  const titulo = p.titulo ? (ia.push("titulo"), p.titulo) : asuntoLimpio(a.asunto).slice(0, 200);
  const extras = [
    p.sitio && `Sitio: ${p.sitio}`,
    p.contacto && `Contacto: ${p.contacto}`,
    p.plazoCotizar && `Plazo para cotizar: ${p.plazoCotizar}`,
    p.valor != null && `Valor cotizado: $ ${Number(p.valor).toLocaleString("es-CO")}`,
    p.validez && `Validez de la cotización: ${p.validez}`,
  ].filter(Boolean) as string[];
  const base = p.descripcion ?? extractoLimpio(a.extracto);
  if (p.descripcion || extras.length) ia.push("descripcion");
  const referencia = a.referencia ?? p.referencia ?? undefined;
  if (!a.referencia && p.referencia) ia.push("referenciaCliente");
  if (p.fechaRequerida) ia.push("fechaFinEstimada");
  if (p.plantaId) ia.push("plantaId");
  const datos: Partial<ContratoRequest> = {
    clienteId: a.clienteId ?? undefined,
    titulo,
    descripcion: [base, ...extras].filter(Boolean).join("\n"),
    referenciaCliente: referencia,
    fechaSolicitud: fechaLocal(a.fecha),
    fechaFinEstimada: p.fechaRequerida ?? null,
    plantaId: p.plantaId ?? null,
  };
  // Mismo criterio que el backend: PDF, imágenes JPG/WEBP, Word y Excel; los PNG (logos de firma) no se guardan
  const guardables = a.adjuntos.filter((x) => /\.(pdf|jpe?g|webp|docx?|xlsx?)$/i.test(x.nombre)).length;
  return { datos, alertaId: a.id, camposIA: ia, adjuntos: guardables };
}

export function Correos({ clientes, onIrAClientes, onCambio, aviso, onCerrarAviso }: {
  clientes: ClienteDTO[];
  onIrAClientes: () => void;
  onCambio: () => void;
  aviso: "conectado" | "error" | null;
  onCerrarAviso: () => void;
}) {
  const router = useRouter();
  const superAdmin = esSuperAdmin();
  const [conexion, setConexion] = useState<ConexionCorreoDTO | null>(null);
  const [alertas, setAlertas] = useState<AlertaCorreoDTO[] | null>(null);
  const [soloNuevas, setSoloNuevas] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState<string | null>(null);
  const [convertir, setConvertir] = useState<AlertaCorreoDTO | null>(null);
  const [descartar, setDescartar] = useState<AlertaCorreoDTO | null>(null);
  const [motivo, setMotivo] = useState("");
  const [confirmarDesconexion, setConfirmarDesconexion] = useState(false);
  const [resultado, setResultado] = useState<string | null>(null);

  // Si la IA no prellenó la alerta al llegar (p. ej. la tomó por seguimiento), se prellena al abrir el formulario
  async function abrirSolicitud(a: AlertaCorreoDTO) {
    if (a.prellenado || !conexion?.iaExtraccion) { setConvertir(a); return; }
    setOcupado(`pre-${a.id}`);
    try {
      const actual = await prellenarAlerta(a.id);
      setAlertas((l) => l?.map((x) => (x.id === actual.id ? actual : x)) ?? l);
      setConvertir(actual);
    } catch {
      setConvertir(a);
    } finally {
      setOcupado(null);
    }
  }

  const cargar = useCallback(async () => {
    setError(null);
    const [c, a] = await Promise.allSettled([fetchConexionCorreo(), fetchAlertasCorreo(soloNuevas ? "NUEVA" : null)]);
    if (c.status === "fulfilled") setConexion(c.value);
    if (a.status === "fulfilled") setAlertas(a.value);
    else {
      setError(mensaje(a.reason, "No se pudieron cargar los correos."));
      setAlertas((prev) => prev ?? []);
    }
  }, [soloNuevas]);

  useEffect(() => {
    cargar();
    const i = setInterval(cargar, 120_000);
    return () => clearInterval(i);
  }, [cargar]);

  const pag = usePaginacion(alertas ?? [], [soloNuevas]);

  async function accion(nombre: string, fn: () => Promise<unknown>) {
    setOcupado(nombre);
    setError(null);
    try {
      await fn();
      await cargar();
      onCambio();
    } catch (e) {
      setError(mensaje(e, "No se pudo completar la acción."));
    } finally {
      setOcupado(null);
    }
  }

  async function conectar() {
    setOcupado("conectar");
    try {
      const { url } = await autorizarCorreo();
      window.location.href = url;
    } catch (e) {
      setError(mensaje(e, "No se pudo iniciar la conexión."));
      setOcupado(null);
    }
  }

  const requiereReconectar = conexion?.estado === "REQUIERE_RECONECTAR";

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {aviso && (
        <div role="status" style={{
          display: "flex", alignItems: "center", gap: 10, padding: 12, borderRadius: 12, fontSize: 13,
          backgroundColor: aviso === "conectado" ? "rgba(26,107,60,0.1)" : "rgba(192,57,43,0.08)",
          color: aviso === "conectado" ? "var(--color-green)" : "var(--color-primary)",
        }}>
          {aviso === "conectado" ? <CheckCircle2 size={16} aria-hidden /> : <AlertTriangle size={16} aria-hidden />}
          <span style={{ flex: 1 }}>
            {aviso === "conectado"
              ? "Correo conectado. Desde ahora se revisa cada 2 minutos; los correos anteriores no se importan."
              : "No se pudo conectar el correo. Intenta de nuevo y acepta el permiso de lectura en la pantalla de Google."}
          </span>
          <button onClick={onCerrarAviso} aria-label="Cerrar aviso" style={{ border: "none", background: "none", cursor: "pointer", color: "inherit" }}><X size={16} /></button>
        </div>
      )}

      {/* Conexión */}
      <div style={{ ...card, padding: 18, display: "flex", alignItems: "center", gap: 16, flexWrap: "wrap" }}>
        <div style={{
          width: 42, height: 42, borderRadius: 12, display: "flex", alignItems: "center", justifyContent: "center",
          backgroundColor: requiereReconectar ? "rgba(240,165,0,0.15)" : conexion?.conectado ? "rgba(26,107,60,0.1)" : "rgba(176,160,144,0.15)",
          color: requiereReconectar ? "#7F5300" : conexion?.conectado ? "var(--color-green)" : "#7A6650",
        }}>
          <Mail size={20} aria-hidden />
        </div>
        <div style={{ flex: 1, minWidth: 220 }}>
          {!conexion ? (
            <div style={subText}>Cargando…</div>
          ) : conexion.conectado ? (
            <>
              <div style={{ fontWeight: 700, color: "var(--color-dark-brown)" }}>{conexion.correo}</div>
              <div style={{ ...subText, marginTop: 2 }}>
                {requiereReconectar
                  ? <span style={{ color: "#7F5300", fontWeight: 600 }}>{conexion.ultimoError ?? "Hay que volver a conectar el correo."}</span>
                  : <>Solo lectura · revisado {conexion.ultimaRevision ? fechaHoraCorta(conexion.ultimaRevision) : "pronto"}
                    {conexion.ultimoError && <> · <span style={{ color: "#7F5300" }}>{conexion.ultimoError}</span></>}</>}
              </div>
              <div style={{ ...subText, marginTop: 4, display: "flex", gap: 10, flexWrap: "wrap" }}>
                <span><Sparkles size={12} aria-hidden /> Clasificación con IA: {conexion.iaClasificacion ? "activa" : "sin configurar"}</span>
                <span>Prellenado con IA: {conexion.iaExtraccion ? "activo" : "sin configurar"}</span>
              </div>
            </>
          ) : (
            <>
              <div style={{ fontWeight: 700, color: "var(--color-dark-brown)" }}>Correo de la empresa sin conectar</div>
              <div style={{ ...subText, marginTop: 2 }}>
                {conexion.configurado
                  ? "Conéctalo para recibir aquí los correos de los clientes. El permiso es de solo lectura."
                  : "Falta configurar las credenciales de Google en el servidor (ver docs/guia-conexion-correo.md)."}
              </div>
            </>
          )}
        </div>
        {superAdmin && conexion && (
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
            {conexion.conectado && !requiereReconectar && (
              <button style={secondaryButton} disabled={!!ocupado}
                onClick={() => accion("revisar", async () => {
                  const r = await revisarCorreo();
                  setResultado(r.revisados === 0 ? "No hay correos nuevos." : `${r.revisados} correo(s) nuevo(s), ${r.alertas} alerta(s).`);
                })}>
                <RefreshCw size={15} aria-hidden /> {ocupado === "revisar" ? "Revisando…" : "Revisar ahora"}
              </button>
            )}
            {(!conexion.conectado || requiereReconectar) && conexion.configurado && (
              <button style={primaryButton} disabled={!!ocupado} onClick={conectar}>
                <Plug size={15} aria-hidden /> {requiereReconectar ? "Volver a conectar" : "Conectar Gmail"}
              </button>
            )}
            {conexion.conectado && (
              <button style={{ ...secondaryButton, color: "var(--color-primary)" }} disabled={!!ocupado} onClick={() => setConfirmarDesconexion(true)}>
                <Unplug size={15} aria-hidden /> Desconectar
              </button>
            )}
          </div>
        )}
      </div>
      {resultado && <div role="status" style={{ ...subText, marginTop: -8 }}>{resultado}</div>}

      {error && <div style={errorBox}>{error}</div>}

      {/* Bandeja */}
      <div style={card}>
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12, padding: "14px 16px", borderBottom: "1px solid var(--color-beige)", flexWrap: "wrap" }}>
          <div style={{ fontWeight: 700, color: "var(--color-dark-brown)" }}>Correos de clientes</div>
          <div role="radiogroup" aria-label="Mostrar" style={{ display: "flex", border: "1px solid var(--color-beige)", borderRadius: 10, overflow: "hidden" }}>
            {([[true, "Por atender"], [false, "Todos"]] as [boolean, string][]).map(([v, l]) => (
              <button key={l} role="radio" aria-checked={soloNuevas === v} onClick={() => setSoloNuevas(v)}
                style={{ padding: "7px 12px", border: "none", fontSize: 12, fontWeight: 600, cursor: "pointer",
                  backgroundColor: soloNuevas === v ? "var(--color-dark-brown)" : "#FFF", color: soloNuevas === v ? "#FFF" : "var(--color-dark-brown)" }}>
                {l}
              </button>
            ))}
          </div>
        </div>
        <div style={{ overflowX: "auto" }}>
          <table style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
                {["Recibido", "Cliente / asunto", "Tipo", "Adjuntos", ""].map((h) => <th key={h} style={thStyle}>{h}</th>)}
              </tr>
            </thead>
            <tbody>
              {alertas === null && <tr><td colSpan={5} style={{ ...tdStyle, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>Cargando…</td></tr>}
              {alertas?.length === 0 && (
                <tr><td colSpan={5} style={{ ...tdStyle, textAlign: "center", padding: 30, color: "var(--color-gray)" }}>
                  {soloNuevas ? "No hay correos por atender." : "Aún no han llegado correos de clientes."}
                </td></tr>
              )}
              {pag.visibles.map((a) => (
                <tr key={a.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                  <td style={{ ...tdStyle, whiteSpace: "nowrap" }}>{fechaHoraCorta(a.fecha)}</td>
                  <td style={{ ...tdStyle, maxWidth: 460 }}>
                    <div style={{ fontWeight: 700 }}>
                      {a.clienteNombre ?? <span style={{ color: "#7F5300" }}>Cliente sin identificar</span>}
                      {a.referencia && <span style={{ ...subText, marginLeft: 8 }}>{a.referencia}</span>}
                    </div>
                    <div style={{ marginTop: 2 }}>{asuntoLimpio(a.asunto) || "(sin asunto)"}</div>
                    <div style={{ ...subText, marginTop: 2 }}>{a.remitente}</div>
                    {a.extracto && <div style={{ ...subText, marginTop: 4, overflow: "hidden", textOverflow: "ellipsis", display: "-webkit-box", WebkitLineClamp: 2, WebkitBoxOrient: "vertical" }}>{a.extracto}</div>}
                  </td>
                  <td style={tdStyle}>
                    {a.intencion ? (
                      <div style={{ fontWeight: 600 }}>{INTENCION[a.intencion]}</div>
                    ) : <div style={subText}>Sin clasificar</div>}
                    {a.confianza != null && <div style={subText}>Confianza {Math.round(a.confianza * 100)} %</div>}
                    {a.urgencia != null && <div style={subText}>Urgencia {URGENCIA[Math.max(0, Math.min(2, Math.round(a.urgencia)))]}</div>}
                    {a.requiereRevision && a.estado === "NUEVA" && (
                      <span style={{ display: "inline-block", marginTop: 4, padding: "2px 8px", borderRadius: 10, fontSize: 11, fontWeight: 700, backgroundColor: "rgba(240,165,0,0.15)", color: "#7F5300" }}>Revisar</span>
                    )}
                    {a.contratoId && (
                      <button onClick={() => router.push(`/dashboard/contratos/${a.contratoId}`)} style={{ display: "block", marginTop: 4, border: "none", background: "none", padding: 0, cursor: "pointer", color: "var(--color-primary)", fontSize: 12, fontWeight: 600 }}>
                        {a.contratoIdentificador ?? "Ver contrato"} →
                      </button>
                    )}
                  </td>
                  <td style={tdStyle}>
                    {a.adjuntos.length ? (
                      <span title={a.adjuntos.map((x) => x.nombre).join("\n")} style={{ display: "inline-flex", alignItems: "center", gap: 4 }}>
                        <Paperclip size={13} aria-hidden /> {a.adjuntos.length}
                      </span>
                    ) : <span style={subText}>—</span>}
                  </td>
                  <td style={{ ...tdStyle, whiteSpace: "nowrap" }}>
                    <div style={{ display: "flex", gap: 6, justifyContent: "flex-end", flexWrap: "wrap" }}>
                      {a.estado === "NUEVA" ? (
                        <>
                          {a.intencion === "SEGUIMIENTO" && a.contratoId ? (
                            <button style={{ ...primaryButton, padding: "7px 12px" }} disabled={!!ocupado}
                              onClick={() => accion(`at-${a.id}`, () => marcarAlertaAtendida(a.id))}>
                              <CheckCircle2 size={14} aria-hidden /> Atendida
                            </button>
                          ) : (
                            <button style={{ ...primaryButton, padding: "7px 12px" }} disabled={!!ocupado} onClick={() => abrirSolicitud(a)}>
                              {ocupado === `pre-${a.id}` ? "Prellenando con IA…" : "Crear solicitud"}
                            </button>
                          )}
                          <button style={{ ...secondaryButton, padding: "7px 12px" }} disabled={!!ocupado} onClick={() => { setDescartar(a); setMotivo(""); }}>
                            Descartar
                          </button>
                        </>
                      ) : (
                        <span style={subText}>{a.estado === "CONVERTIDA" ? "Convertida" : a.estado === "DESCARTADA" ? "Descartada" : "Atendida"}</span>
                      )}
                      <a href={a.enlaceGmail} target="_blank" rel="noopener noreferrer" aria-label="Abrir en Gmail" title="Abrir en Gmail"
                        style={{ ...secondaryButton, padding: "7px 10px", textDecoration: "none" }}>
                        <ExternalLink size={14} aria-hidden />
                      </a>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Paginacion p={pag} etiqueta="correos" />
        </div>
      </div>

      {convertir && (
        <NuevaSolicitudModal
          clientes={clientes.filter((c) => c.activo)}
          inicial={inicialDesde(convertir)}
          onClose={() => setConvertir(null)}
          onIrAClientes={() => { setConvertir(null); onIrAClientes(); }}
          onCreado={(id) => { setConvertir(null); onCambio(); router.push(`/dashboard/contratos/${id}`); }}
        />
      )}

      {descartar && (
        <Modal title="Descartar correo" onClose={() => setDescartar(null)} maxWidth={440}>
          <form style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}
            onSubmit={(e) => { e.preventDefault(); const a = descartar; setDescartar(null); accion(`d-${a.id}`, () => descartarAlerta(a.id, motivo.trim())); }}>
            <p style={{ margin: 0, fontSize: 13, color: "var(--color-dark-brown)" }}>
              «{asuntoLimpio(descartar.asunto) || "(sin asunto)"}» saldrá de la lista de pendientes. El correo sigue en Gmail.
            </p>
            <div>
              <label style={labelStyle} htmlFor="motivo-descarte">Motivo (opcional)</label>
              <input id="motivo-descarte" value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={300} placeholder="Ej: no es una solicitud de trabajo" style={inputStyle} />
            </div>
            <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
              <button type="button" style={secondaryButton} onClick={() => setDescartar(null)}>Cancelar</button>
              <button type="submit" style={primaryButton}>Descartar</button>
            </div>
          </form>
        </Modal>
      )}

      {confirmarDesconexion && (
        <Modal title="¿Desconectar el correo?" onClose={() => setConfirmarDesconexion(false)} maxWidth={440}>
          <div style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
            <p style={{ margin: 0, fontSize: 13, color: "var(--color-dark-brown)" }}>
              Se revoca el permiso de lectura en Google y dejan de llegar alertas. Las alertas que ya existen se conservan.
            </p>
            <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
              <button style={secondaryButton} onClick={() => setConfirmarDesconexion(false)}>Cancelar</button>
              <button style={{ ...primaryButton }} onClick={() => { setConfirmarDesconexion(false); accion("desconectar", desconectarCorreo); }}>
                Desconectar
              </button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
