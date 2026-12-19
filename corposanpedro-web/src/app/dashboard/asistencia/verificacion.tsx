"use client";

import { useState, useEffect, useCallback } from "react";
import { ShieldCheck, ShieldAlert, RefreshCw, Check, X, AlertTriangle, MapPinOff, ExternalLink } from "lucide-react";
import {
  fetchResumenVerificacion,
  fetchMarcacionesVerificacion,
  revisarMarcacion,
  type EstadoVerificacion,
  type FiltroRevision,
  type MarcacionRevisionDTO,
  type ResumenVerificacionDTO,
  type PlantaDTO,
} from "@/lib/api";

export const ESTADOS_VERIFICACION: Record<EstadoVerificacion, { label: string; color: string; descripcion: string }> = {
  REVISION: { label: "Por revisar", color: "#C0392B", descripcion: "No coincidió o no se pudo comparar" },
  PENDIENTE: { label: "Pendiente", color: "#B7791F", descripcion: "Aún no se ha comparado" },
  SIN_BIOMETRIA: { label: "Sin registro facial", color: "#64748B", descripcion: "El trabajador no autorizó o no tiene fotos de referencia" },
  VERIFICADA: { label: "Verificada", color: "#1A6B3C", descripcion: "Coincidió con el registro facial" },
  APROBADA: { label: "Aprobada", color: "#2563EB", descripcion: "Aprobada por un administrador" },
  RECHAZADA: { label: "Rechazada", color: "#7F1D1D", descripcion: "Un administrador indicó que no es la persona" },
};

/** Estados en los que un administrador puede aprobar o rechazar. */
const REVISABLES: EstadoVerificacion[] = ["REVISION", "PENDIENTE", "SIN_BIOMETRIA"];

/** Filtro extra de la cola: marcaciones cuya ubicación no se pudo verificar. */
const FILTRO_UBICACION = { label: "Ubicación no verificada", color: "#B45309", descripcion: "Sin GPS confiable o planta sin coordenadas" };

const etiquetaFiltro = (f: FiltroRevision) => (f === "UBICACION" ? FILTRO_UBICACION.label : ESTADOS_VERIFICACION[f].label);

function fechaHora(iso: string | null): string {
  if (!iso) return "—";
  return new Date(iso).toLocaleString("es-CO", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
}

export function VerificacionFacial({ plantas }: { plantas: PlantaDTO[] }) {
  const [estado, setEstado] = useState<FiltroRevision>("REVISION");
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [resumen, setResumen] = useState<ResumenVerificacionDTO | null>(null);
  const [marcaciones, setMarcaciones] = useState<MarcacionRevisionDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [fotoAbierta, setFotoAbierta] = useState<{ url: string; titulo: string } | null>(null);

  const cargar = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [r, lista] = await Promise.all([
        fetchResumenVerificacion(),
        fetchMarcacionesVerificacion(estado, plantaId || null),
      ]);
      setResumen(r);
      setMarcaciones(lista);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cargar las verificaciones");
    } finally {
      setLoading(false);
    }
  }, [estado, plantaId]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const contador = (e: EstadoVerificacion) =>
    e === "REVISION" ? resumen?.enRevision : e === "PENDIENTE" ? resumen?.pendientes : e === "SIN_BIOMETRIA" ? resumen?.sinBiometria : undefined;

  return (
    <div>
      {resumen && !resumen.habilitada && (
        <div style={{ ...aviso, background: "#FFF8E6", borderColor: "#F0D48A", color: "#7A5A00" }}>
          <AlertTriangle size={18} style={{ flexShrink: 0 }} />
          <div>
            <strong>La verificación automática está apagada.</strong> Las marcaciones quedan como &quot;Pendiente&quot; y se
            compararán solas cuando se configure AWS Rekognition. Mientras tanto puedes revisarlas manualmente.
          </div>
        </div>
      )}
      {resumen?.habilitada && (
        <div style={{ ...aviso, background: "#EDF7F0", borderColor: "#B7DEC4", color: "#1A6B3C" }}>
          <ShieldCheck size={18} style={{ flexShrink: 0 }} />
          <div>
            Verificación automática activa: se aprueban solas las fotos con similitud de <strong>{resumen.umbral}%</strong> o más.
            Las demás llegan aquí para revisión.
          </div>
        </div>
      )}

      <div style={{ display: "flex", flexWrap: "wrap", gap: 8, alignItems: "center", marginBottom: 16 }}>
        {(Object.keys(ESTADOS_VERIFICACION) as EstadoVerificacion[]).map((e) => {
          const activo = e === estado;
          const n = contador(e);
          return (
            <button
              key={e}
              onClick={() => setEstado(e)}
              title={ESTADOS_VERIFICACION[e].descripcion}
              style={{
                padding: "7px 12px", borderRadius: 999, fontSize: 13, fontWeight: 600, cursor: "pointer",
                border: `1px solid ${activo ? ESTADOS_VERIFICACION[e].color : "var(--color-beige)"}`,
                background: activo ? ESTADOS_VERIFICACION[e].color : "white",
                color: activo ? "white" : "var(--color-dark-brown)",
              }}
            >
              {ESTADOS_VERIFICACION[e].label}{n !== undefined ? ` (${n})` : ""}
            </button>
          );
        })}
        <button
          onClick={() => setEstado("UBICACION")}
          title={FILTRO_UBICACION.descripcion}
          style={{
            padding: "7px 12px", borderRadius: 999, fontSize: 13, fontWeight: 600, cursor: "pointer",
            border: `1px solid ${estado === "UBICACION" ? FILTRO_UBICACION.color : "var(--color-beige)"}`,
            background: estado === "UBICACION" ? FILTRO_UBICACION.color : "white",
            color: estado === "UBICACION" ? "white" : "var(--color-dark-brown)",
            display: "flex", alignItems: "center", gap: 6,
          }}
        >
          <MapPinOff size={14} /> {FILTRO_UBICACION.label}{resumen ? ` (${resumen.ubicacionNoVerificada})` : ""}
        </button>
        <div style={{ flex: 1 }} />
        <select
          value={plantaId}
          onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")}
          style={{ padding: "8px 10px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, background: "white" }}
        >
          <option value="">Todas las plantas</option>
          {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
        </select>
        <button onClick={cargar} title="Actualizar" style={{ padding: 8, borderRadius: 10, border: "1px solid var(--color-beige)", background: "white", cursor: "pointer", display: "flex" }}>
          <RefreshCw size={16} />
        </button>
      </div>

      {error && <div style={{ ...aviso, background: "#FDECEA", borderColor: "#F5C6C0", color: "#C0392B" }}>{error}</div>}

      {loading ? (
        <p style={{ color: "var(--color-gray)", fontSize: 14 }}>Cargando…</p>
      ) : marcaciones.length === 0 ? (
        <div style={{ padding: 40, textAlign: "center", color: "var(--color-gray)", background: "white", borderRadius: 16, border: "1px solid var(--color-beige)" }}>
          <ShieldCheck size={32} style={{ marginBottom: 8, opacity: 0.6 }} />
          <div style={{ fontSize: 14 }}>No hay marcaciones en &quot;{etiquetaFiltro(estado)}&quot;.</div>
        </div>
      ) : (
        <div style={{ display: "grid", gap: 12 }}>
          {marcaciones.map((m) => (
            <TarjetaMarcacion key={m.id} m={m} onVer={setFotoAbierta} onRevisada={cargar} />
          ))}
          {marcaciones.length >= 200 && (
            <p style={{ fontSize: 12, color: "var(--color-gray)" }}>Se muestran las 200 más recientes.</p>
          )}
        </div>
      )}

      {fotoAbierta && (
        <div
          onClick={() => setFotoAbierta(null)}
          style={{ position: "fixed", inset: 0, background: "rgba(0,0,0,0.8)", zIndex: 100, display: "flex", flexDirection: "column", alignItems: "center", justifyContent: "center", padding: 24, cursor: "zoom-out" }}
        >
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={fotoAbierta.url} alt={fotoAbierta.titulo} style={{ maxWidth: "90vw", maxHeight: "80vh", borderRadius: 12 }} />
          <div style={{ color: "white", marginTop: 12, fontSize: 14 }}>{fotoAbierta.titulo}</div>
        </div>
      )}
    </div>
  );
}

function TarjetaMarcacion({
  m, onVer, onRevisada,
}: { m: MarcacionRevisionDTO; onVer: (f: { url: string; titulo: string }) => void; onRevisada: () => void }) {
  const [rechazando, setRechazando] = useState(false);
  const [nota, setNota] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const info = ESTADOS_VERIFICACION[m.estado];
  const tipo = m.tipo === "ENTRADA" ? "Entrada" : "Salida";
  const revisaUbicacion = m.estadoUbicacion === "NO_VERIFICADA" && !m.revisadoEn;
  const puedeRevisar = REVISABLES.includes(m.estado) || revisaUbicacion;

  const revisar = async (aprobar: boolean) => {
    if (!aprobar && !nota.trim()) {
      setError("Escribe el motivo del rechazo.");
      return;
    }
    setGuardando(true);
    setError(null);
    try {
      await revisarMarcacion(m.id, aprobar, aprobar ? undefined : nota.trim());
      onRevisada();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "No se pudo guardar la revisión");
      setGuardando(false);
    }
  };

  return (
    <div style={{ background: "white", borderRadius: 16, border: "1px solid var(--color-beige)", padding: 16, display: "flex", flexWrap: "wrap", gap: 20 }}>
      <div style={{ display: "flex", gap: 16, flexWrap: "wrap" }}>
        <div>
          <div style={etiqueta}>Foto de la {tipo.toLowerCase()}</div>
          <Imagen url={m.fotoUrl} tamano={150} titulo={`${tipo} · ${m.nombrePersonal}`} onVer={onVer} />
        </div>
        <div>
          <div style={etiqueta}>Registro facial</div>
          {m.fotosReferenciaUrls.length === 0 ? (
            <div style={{ width: 150, height: 150, borderRadius: 12, border: "1px dashed var(--color-beige)", display: "flex", alignItems: "center", justifyContent: "center", textAlign: "center", fontSize: 12, color: "var(--color-gray)", padding: 12 }}>
              Sin fotos de referencia
            </div>
          ) : (
            <div style={{ display: "grid", gridTemplateColumns: "repeat(2, 72px)", gap: 6 }}>
              {m.fotosReferenciaUrls.map((u, i) => (
                <Imagen key={i} url={u} tamano={72} titulo={`Referencia ${i + 1} · ${m.nombrePersonal}`} onVer={onVer} />
              ))}
            </div>
          )}
        </div>
      </div>

      <div style={{ flex: 1, minWidth: 240 }}>
        <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
          <span style={{ fontSize: 16, fontWeight: 700, color: "var(--color-dark-brown)" }}>{m.nombrePersonal}</span>
          <span style={{ fontSize: 11, fontWeight: 700, color: "white", background: info.color, padding: "3px 8px", borderRadius: 999 }}>
            {info.label}
          </span>
        </div>
        <div style={subTexto}>CC {m.documento} · {m.plantaNombre}</div>
        <div style={{ ...subTexto, marginTop: 8 }}>
          <strong>{tipo}</strong> · {fechaHora(m.fechaHora)}
          {m.registradoPor && <> · registró {m.registradoPor}</>}
        </div>
        {m.similitud !== null && (
          <div style={{ fontSize: 13, marginTop: 8 }}>
            Similitud: <strong>{m.similitud}%</strong>
          </div>
        )}
        {m.motivo && (
          <div style={{ fontSize: 13, marginTop: 6, color: "#8A4B00", display: "flex", gap: 6, alignItems: "flex-start" }}>
            <ShieldAlert size={15} style={{ flexShrink: 0, marginTop: 1 }} /> {m.motivo}
          </div>
        )}
        {m.estadoUbicacion === "NO_VERIFICADA" && (
          <div style={{ fontSize: 13, marginTop: 8, color: "#B45309", display: "flex", gap: 6, alignItems: "flex-start" }}>
            <MapPinOff size={15} style={{ flexShrink: 0, marginTop: 1 }} />
            <div>
              Ubicación no verificada{m.motivoUbicacion ? `: ${m.motivoUbicacion}` : ""}
              {m.distanciaMetros !== null && <> · a {m.distanciaMetros} m de la planta</>}
              {m.precisionMetros !== null && <> · precisión {Math.round(m.precisionMetros)} m</>}
              {m.latitud !== null && m.longitud !== null && (
                <div style={{ marginTop: 4 }}>
                  <a
                    href={`https://www.google.com/maps?q=${m.latitud},${m.longitud}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    style={{ color: "#B45309", fontWeight: 600, display: "inline-flex", alignItems: "center", gap: 4 }}
                  >
                    Ver en mapa <ExternalLink size={12} />
                  </a>
                </div>
              )}
            </div>
          </div>
        )}
        {m.estadoUbicacion === "VERIFICADA" && m.distanciaMetros !== null && (
          <div style={{ ...subTexto, marginTop: 6 }}>Ubicación verificada · a {m.distanciaMetros} m de la planta</div>
        )}
        {m.revisadoPor && (
          <div style={{ ...subTexto, marginTop: 8 }}>
            Revisó {m.revisadoPor} · {fechaHora(m.revisadoEn)}
            {m.notaRevision && <div style={{ marginTop: 2 }}>&quot;{m.notaRevision}&quot;</div>}
          </div>
        )}

        {puedeRevisar && (
          <div style={{ marginTop: 14 }}>
            {rechazando ? (
              <div style={{ display: "grid", gap: 8 }}>
                <textarea
                  value={nota}
                  onChange={(e) => setNota(e.target.value)}
                  maxLength={500}
                  rows={2}
                  autoFocus
                  placeholder={REVISABLES.includes(m.estado)
                    ? "¿Por qué no corresponde? (p. ej. es otra persona, la foto no muestra el rostro)"
                    : "¿Por qué se rechaza? (p. ej. la encargada no estaba en la planta)"}
                  style={{ padding: 10, borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13, resize: "vertical", fontFamily: "inherit" }}
                />
                <div style={{ display: "flex", gap: 8 }}>
                  <button disabled={guardando} onClick={() => revisar(false)} style={{ ...boton, background: "#7F1D1D", color: "white", borderColor: "#7F1D1D" }}>
                    <X size={15} /> Confirmar rechazo
                  </button>
                  <button disabled={guardando} onClick={() => { setRechazando(false); setError(null); }} style={boton}>
                    Cancelar
                  </button>
                </div>
              </div>
            ) : (
              <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                <button disabled={guardando} onClick={() => revisar(true)} style={{ ...boton, background: "#1A6B3C", color: "white", borderColor: "#1A6B3C" }}>
                  <Check size={15} /> {REVISABLES.includes(m.estado) ? "Es la misma persona" : "Aprobar marcación"}
                </button>
                <button disabled={guardando} onClick={() => setRechazando(true)} style={boton}>
                  <X size={15} /> {REVISABLES.includes(m.estado) ? "No es la persona" : "Rechazar"}
                </button>
              </div>
            )}
            {error && <div style={{ color: "#C0392B", fontSize: 12, marginTop: 6 }}>{error}</div>}
          </div>
        )}
      </div>
    </div>
  );
}

function Imagen({
  url, tamano, titulo, onVer,
}: { url: string | null; tamano: number; titulo: string; onVer: (f: { url: string; titulo: string }) => void }) {
  if (!url) {
    return (
      <div style={{ width: tamano, height: tamano, borderRadius: 12, border: "1px dashed var(--color-beige)", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 12, color: "var(--color-gray)" }}>
        Sin foto
      </div>
    );
  }
  return (
    <button onClick={() => onVer({ url, titulo })} title={titulo} style={{ padding: 0, border: "none", background: "none", cursor: "zoom-in", display: "block" }}>
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={url} alt={titulo} style={{ width: tamano, height: tamano, borderRadius: 12, objectFit: "cover", display: "block", border: "1px solid var(--color-beige)" }} />
    </button>
  );
}

const aviso: React.CSSProperties = {
  display: "flex", gap: 10, alignItems: "flex-start", padding: "12px 14px", borderRadius: 12,
  border: "1px solid", fontSize: 13, lineHeight: 1.5, marginBottom: 16,
};
const etiqueta: React.CSSProperties = { fontSize: 11, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.4, marginBottom: 6 };
const subTexto: React.CSSProperties = { fontSize: 13, color: "var(--color-gray)", marginTop: 2 };
const boton: React.CSSProperties = {
  display: "inline-flex", alignItems: "center", gap: 6, padding: "8px 12px", borderRadius: 10, fontSize: 13, fontWeight: 600,
  border: "1px solid var(--color-beige)", background: "white", color: "var(--color-dark-brown)", cursor: "pointer",
};
