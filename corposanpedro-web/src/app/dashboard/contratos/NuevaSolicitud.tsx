"use client";

import { useState, useEffect, FormEvent } from "react";
import { Building2 } from "lucide-react";
import { crearContrato, convertirAlerta, fetchPlantas, type ClienteDTO, type ContratoRequest, type PlantaDTO } from "@/lib/api";
import { Modal, validarArchivo, ACEPTA_ARCHIVOS, labelStyle, inputStyle, primaryButton, secondaryButton, errorBox, subText } from "./comun";
import { SelectorResponsable } from "./SelectorResponsable";
import { SelectorArchivos } from "../_componentes/SelectorArchivos";

/** Datos con los que se abre el formulario (p. ej. desde un correo) y qué campos vienen de la IA. */
export interface InicialSolicitud {
  datos: Partial<ContratoRequest>;
  alertaId: number;
  camposIA?: string[];
  adjuntos?: number;
}

export function NuevaSolicitudModal({
  clientes, onClose, onIrAClientes, onCreado, inicial,
}: {
  clientes: ClienteDTO[];
  onClose: () => void;
  onIrAClientes: () => void;
  onCreado: (id: number) => void;
  inicial?: InicialSolicitud;
}) {
  const d = inicial?.datos ?? {};
  const desdeCorreo = !!inicial;
  const ia = new Set(inicial?.camposIA ?? []);
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [plantaId, setPlantaId] = useState<number | "">(d.plantaId ?? "");
  const [clienteId, setClienteId] = useState<number | "">(d.clienteId ?? (clientes.length === 1 ? clientes[0].id : ""));
  const [titulo, setTitulo] = useState(d.titulo ?? "");
  const [descripcion, setDescripcion] = useState(d.descripcion ?? "");
  const [referencia, setReferencia] = useState(d.referenciaCliente ?? "");
  const [responsable, setResponsable] = useState(d.responsable ?? "");
  const [fechaSolicitud, setFechaSolicitud] = useState(d.fechaSolicitud ?? "");
  const [fechaFin, setFechaFin] = useState(d.fechaFinEstimada ?? "");
  const [archivo, setArchivo] = useState<File | null>(null);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchPlantas(true).then(setPlantas).catch(() => setPlantas([]));
  }, []);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!desdeCorreo) {
      const errArchivo = validarArchivo(archivo);
      if (errArchivo) return setError(errArchivo);
    }
    setGuardando(true);
    setError(null);
    const datos: ContratoRequest = {
      clienteId: clienteId as number,
      titulo: titulo.trim(),
      descripcion: descripcion.trim() || undefined,
      referenciaCliente: referencia.trim() || undefined,
      responsable: responsable.trim() || undefined,
      fechaSolicitud: fechaSolicitud || undefined,
      fechaFinEstimada: fechaFin || null,
      plantaId: plantaId || null,
    };
    try {
      if (inicial) {
        const alerta = await convertirAlerta(inicial.alertaId, datos);
        onCreado(alerta.contratoId as number);
      } else {
        const creado = await crearContrato(datos, archivo!);
        onCreado(creado.id);
      }
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al registrar la solicitud");
      setGuardando(false);
    }
  }

  return (
    <Modal title={desdeCorreo ? "Crear solicitud desde el correo" : "Nueva solicitud de servicio"} onClose={onClose} maxWidth={600}>
      {clientes.length === 0 ? (
        <div style={{ padding: 24, fontSize: 14, color: "var(--color-dark-brown)" }}>
          Primero registra la empresa cliente.
          <button onClick={onIrAClientes} style={{ ...primaryButton, marginTop: 14 }}>
            <Building2 size={16} /> Ir a Clientes
          </button>
        </div>
      ) : (
        <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
          <div style={{ padding: 10, borderRadius: 10, fontSize: 12, backgroundColor: "rgba(30,111,217,0.07)", color: "var(--color-dark-brown)" }}>
            {desdeCorreo
              ? <>Revisa los datos antes de guardar. {ia.size > 0 && <>Los campos marcados con <EtiquetaIA /> los sugirió la IA.</>}</>
              : <>El número de <strong>orden de compra</strong> se registra después, cuando el cliente acepte la cotización.</>}
          </div>
          <div>
            <label style={labelStyle}>Cliente *</label>
            <select value={clienteId} onChange={(e) => setClienteId(e.target.value ? Number(e.target.value) : "")} required style={inputStyle}>
              <option value="">Seleccionar...</option>
              {clientes.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </div>
          <div>
            <label style={labelStyle}>Servicio solicitado * {ia.has("titulo") && <EtiquetaIA />}</label>
            <input value={titulo} onChange={(e) => setTitulo(e.target.value)} required maxLength={200} placeholder="Ej: Mantenimiento preventivo de calderas" style={inputStyle} />
          </div>
          <div>
            <label style={labelStyle}>Descripción {ia.has("descripcion") && <EtiquetaIA />}</label>
            <textarea value={descripcion} onChange={(e) => setDescripcion(e.target.value)} rows={3} style={{ ...inputStyle, resize: "vertical" }} />
          </div>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <div style={{ flex: 1, minWidth: 180 }}>
              <label style={labelStyle}>N.° de solicitud del cliente {ia.has("referenciaCliente") && <EtiquetaIA />}</label>
              <input value={referencia} onChange={(e) => setReferencia(e.target.value)} maxLength={100} placeholder="Ej: SCN 5540" style={inputStyle} autoFocus />
            </div>
            <div style={{ flex: 1, minWidth: 180 }}>
              <label style={labelStyle}>Responsable</label>
              <SelectorResponsable value={responsable} onChange={setResponsable} style={inputStyle} />
            </div>
          </div>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <div style={{ flex: 1, minWidth: 160 }}>
              <label style={labelStyle}>Fecha de la solicitud</label>
              <input type="date" value={fechaSolicitud} onChange={(e) => setFechaSolicitud(e.target.value)} style={inputStyle} />
              <p style={{ ...subText, marginTop: 4 }}>Vacía = hoy</p>
            </div>
            <div style={{ flex: 1, minWidth: 160 }}>
              <label style={labelStyle}>Entrega estimada {ia.has("fechaFinEstimada") && <EtiquetaIA />}</label>
              <input type="date" value={fechaFin} onChange={(e) => setFechaFin(e.target.value)} style={inputStyle} />
            </div>
          </div>
          {plantas.length > 0 && (
            <div>
              <label style={labelStyle}>Planta donde se ejecuta {ia.has("plantaId") && <EtiquetaIA />}</label>
              <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={inputStyle}>
                <option value="">Sin definir</option>
                {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
              </select>
            </div>
          )}
          {desdeCorreo ? (
            <p style={{ ...subText, margin: 0 }}>
              {inicial?.adjuntos
                ? `Se guardan ${inicial.adjuntos} adjunto${inicial.adjuntos === 1 ? "" : "s"} del correo (el primer PDF como documento de solicitud). `
                : "El correo no trae adjuntos para guardar. "}
              El correo original se abre desde el contrato con «Ver correo».
            </p>
          ) : (
            <div>
              <label style={labelStyle}>Documento de solicitud *</label>
              <SelectorArchivos accept={ACEPTA_ARCHIVOS} required archivos={archivo ? [archivo] : []}
                onChange={(l) => setArchivo(l[0] ?? null)} ayuda="PDF, imagen, Word o Excel · máx. 10 MB" />
            </div>
          )}
          {error && <div style={errorBox}>{error}</div>}
          <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
            <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
            <button type="submit" disabled={guardando} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
              {guardando ? "Registrando..." : "Registrar solicitud"}
            </button>
          </div>
        </form>
      )}
    </Modal>
  );
}

export function EtiquetaIA({ titulo = "Sugerido por la IA a partir del correo; revísalo" }: { titulo?: string }) {
  return (
    <span title={titulo} style={{ marginLeft: 4, padding: "1px 6px", borderRadius: 6, fontSize: 10, fontWeight: 700, backgroundColor: "rgba(124,58,237,0.12)", color: "#6D28D9", verticalAlign: "middle" }}>
      IA
    </span>
  );
}
