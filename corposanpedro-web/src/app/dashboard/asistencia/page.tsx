"use client";

import { useState, useEffect, useCallback, FormEvent } from "react";
import {
  Users, CheckCircle2, AlarmClock, UserX, AlertTriangle, RefreshCw, Pencil, X, Download, FileBarChart, CalendarDays, ScanFace, MapPinOff, Trash2, Fingerprint,
} from "lucide-react";
import {
  fetchAsistenciaDia,
  fetchReporteAsistencia,
  fetchPlantas,
  corregirAsistencia,
  quitarAusencia,
  MOTIVOS_AUSENCIA,
  type MotivoAusencia,
  type AusenciaDTO,
  type AsistenciaDiaDTO,
  type AsistenciaDTO,
  type ReporteAsistenciaDTO,
  type PlantaDTO,
  type EstadoVerificacion,
  type EstadoUbicacion,
} from "@/lib/api";
import { VerificacionFacial, ESTADOS_VERIFICACION } from "./verificacion";
import { LectorHuella } from "./lector";
import { Paginacion, usePaginacion } from "../_componentes/Paginacion";

// ─── Formatos ───────────────────────────────────────────────────────────────

/** Fecha local "YYYY-MM-DD" (no UTC). */
function fechaLocal(d = new Date()): string {
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

function hora(iso: string | null): string {
  if (!iso) return "—";
  return new Date(iso).toLocaleTimeString("es-CO", { hour: "numeric", minute: "2-digit" });
}

function duracion(min: number): string {
  const h = Math.floor(min / 60);
  const m = min % 60;
  if (h === 0) return `${m} min`;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}

function fechaLarga(iso: string): string {
  return new Date(`${iso}T00:00:00`).toLocaleDateString("es-CO", { weekday: "long", day: "numeric", month: "long" });
}

/** Valor para <input type="datetime-local">: "YYYY-MM-DDTHH:mm". */
function aInputFechaHora(iso: string | null): string {
  if (!iso) return "";
  return iso.slice(0, 16);
}

/** Minutos trabajados en vivo para turnos abiertos. */
function minutosAlMomento(a: AsistenciaDTO): number {
  if (a.estado === "FINALIZADO") return a.minutosTrabajados;
  return Math.max(0, Math.floor((Date.now() - new Date(a.horaEntrada).getTime()) / 60000) - a.minutosDescanso);
}

// ─── Página ─────────────────────────────────────────────────────────────────

export default function AsistenciaPage() {
  const [tab, setTab] = useState<"hoy" | "reporte" | "verificacion" | "lector">("hoy");
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);

  useEffect(() => {
    fetchPlantas().then(setPlantas).catch(() => setPlantas([]));
  }, []);

  return (
    <div>
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Asistencia</h1>
        <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
          Entradas y salidas registradas con foto por la encargada de cada planta
        </p>
      </div>

      <div style={{ display: "flex", gap: 6, marginBottom: 20, borderBottom: "1px solid var(--color-beige)" }}>
        <TabButton activo={tab === "hoy"} onClick={() => setTab("hoy")} icon={<CalendarDays size={15} />} label="Asistencia del día" />
        <TabButton activo={tab === "reporte"} onClick={() => setTab("reporte")} icon={<FileBarChart size={15} />} label="Reporte" />
        <TabButton activo={tab === "verificacion"} onClick={() => setTab("verificacion")} icon={<ScanFace size={15} />} label="Revisión" />
        <TabButton activo={tab === "lector"} onClick={() => setTab("lector")} icon={<Fingerprint size={15} />} label="Lector de huella" />
      </div>

      {tab === "hoy" && <AsistenciaDia plantas={plantas} />}
      {tab === "reporte" && <ReporteAsistencia plantas={plantas} />}
      {tab === "verificacion" && <VerificacionFacial plantas={plantas} />}
      {tab === "lector" && <LectorHuella />}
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

// ─── Asistencia del día ─────────────────────────────────────────────────────

type Filtro = "TODOS" | "REVISION" | "TARDE";

function AsistenciaDia({ plantas }: { plantas: PlantaDTO[] }) {
  const [fecha, setFecha] = useState(fechaLocal());
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [data, setData] = useState<AsistenciaDiaDTO | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actualizado, setActualizado] = useState<Date | null>(null);
  const [filtro, setFiltro] = useState<Filtro>("TODOS");
  const [corrigiendo, setCorrigiendo] = useState<AsistenciaDTO | null>(null);
  const [fotoAbierta, setFotoAbierta] = useState<{ url: string; titulo: string } | null>(null);
  const esHoy = fecha === fechaLocal();
  const [quitando, setQuitando] = useState<number | null>(null);

  async function quitar(a: AusenciaDTO) {
    if (!confirm(`¿Quitar la ausencia de ${a.nombrePersonal} (${a.motivoEtiqueta})?`)) return;
    setQuitando(a.id);
    try {
      await quitarAusencia(a.id);
      cargar();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "No se pudo quitar la ausencia");
    } finally {
      setQuitando(null);
    }
  }

  const cargar = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await fetchAsistenciaDia(fecha, plantaId || null));
      setActualizado(new Date());
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cargar la asistencia");
    } finally {
      setLoading(false);
    }
  }, [fecha, plantaId]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  // Hoy se actualiza solo cada minuto
  useEffect(() => {
    if (!esHoy) return;
    const id = setInterval(cargar, 60_000);
    return () => clearInterval(id);
  }, [esHoy, cargar]);

  const registros = (data?.registros ?? []).filter((r) =>
    filtro === "REVISION" ? r.cierreAutomatico && !r.corregida :
    filtro === "TARDE" ? r.minutosTarde > 0 : true,
  );

  const pag = usePaginacion(registros, [fecha, plantaId, filtro]);
  return (
    <div>
      {/* Controles */}
      <div style={{ display: "flex", gap: 10, alignItems: "center", marginBottom: 18, flexWrap: "wrap" }}>
        <input type="date" value={fecha} max={fechaLocal()} onChange={(e) => e.target.value && setFecha(e.target.value)} style={controlStyle} />
        {plantas.length > 1 && (
          <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={controlStyle}>
            <option value="">Todas las plantas</option>
            {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </select>
        )}
        <button onClick={cargar} style={{ ...secondaryButton, padding: "9px 12px" }} title="Actualizar">
          <RefreshCw size={15} className={loading ? "animate-spin" : ""} />
        </button>
        <span style={{ fontSize: 12, color: "var(--color-gray)", textTransform: "capitalize" }}>
          {fechaLarga(fecha)}
          {esHoy && actualizado && ` · actualizado ${actualizado.toLocaleTimeString("es-CO", { hour: "numeric", minute: "2-digit" })}`}
        </span>
      </div>

      {error && <div style={errorBox}>{error}</div>}

      {/* Indicadores */}
      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(150px, 1fr))", gap: 12, marginBottom: 20 }}>
        <Kpi icon={<Users size={18} />} label={esHoy ? "Presentes ahora" : "En turno"} valor={data?.presentes} color="#1A6B3C" />
        <Kpi icon={<CheckCircle2 size={18} />} label="Finalizaron" valor={data?.finalizados} color="#5C3D1E" />
        <Kpi icon={<AlarmClock size={18} />} label="Llegaron tarde" valor={data?.llegaronTarde} color="#C0392B" />
        <Kpi icon={<UserX size={18} />} label="Ausentes" valor={data?.ausentes} color="#7C7368" />
        <Kpi icon={<AlertTriangle size={18} />} label="Sin salida (revisar)" valor={data?.pendientesRevision} color="#B7791F" />
      </div>

      {/* Registros */}
      <div style={{ ...card, marginBottom: 20 }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "14px 16px", gap: 10, flexWrap: "wrap" }}>
          <h3 style={{ fontSize: 15, fontWeight: 700, color: "var(--color-dark-brown)" }}>
            Marcaciones ({data?.registros.length ?? 0})
          </h3>
          <div style={{ display: "flex", gap: 6 }}>
            <Chip activo={filtro === "TODOS"} onClick={() => setFiltro("TODOS")} label="Todos" />
            <Chip activo={filtro === "TARDE"} onClick={() => setFiltro("TARDE")} label={`Tarde (${data?.llegaronTarde ?? 0})`} />
            <Chip activo={filtro === "REVISION"} onClick={() => setFiltro("REVISION")} label={`Por revisar (${data?.pendientesRevision ?? 0})`} />
          </div>
        </div>
        <div style={{ overflowX: "auto" }}>
          <table style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr style={{ borderTop: "1px solid var(--color-beige)", borderBottom: "1px solid var(--color-beige)" }}>
                {["Trabajador", "Área / Turno", "Entrada", "Salida", "Trabajado", "Fotos", "Estado", ""].map((h) => (
                  <th key={h} style={thStyle}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {pag.visibles.map((r) => (
                <tr key={r.id} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                  <td style={tdStyle}>
                    <div style={{ fontWeight: 600, color: "var(--color-dark-brown)" }}>{r.nombrePersonal}</div>
                    <div style={subText}>{r.documento}</div>
                  </td>
                  <td style={tdStyle}>
                    <div>{r.areaNombre ?? "—"}</div>
                    <div style={subText}>{r.turnoNombre ?? "Sin turno"}</div>
                  </td>
                  <td style={tdStyle}>
                    <div>{hora(r.horaEntrada)}</div>
                    {r.minutosTarde > 0
                      ? <Badge color="#C0392B">Tarde {duracion(r.minutosTarde)}</Badge>
                      : r.inicioProgramado && <div style={subText}>Programada {hora(r.inicioProgramado)}</div>}
                  </td>
                  <td style={tdStyle}>
                    <div>{hora(r.horaSalida)}</div>
                    {r.finProgramado && <div style={subText}>Programada {hora(r.finProgramado)}</div>}
                  </td>
                  <td style={tdStyle}>
                    <div style={{ fontWeight: 600 }}>{duracion(minutosAlMomento(r))}</div>
                    {r.minutosExtra > 0 && <Badge color="#1A6B3C">Extra {duracion(r.minutosExtra)}</Badge>}
                  </td>
                  <td style={tdStyle}>
                    <div style={{ display: "flex", gap: 6 }}>
                      <Foto url={r.fotoEntradaUrl} etiqueta="Entrada" registro={r.entradaRegistradaPor} verificacion={r.verificacionEntrada} ubicacion={r.ubicacionEntrada} onVer={setFotoAbierta} />
                      <Foto url={r.fotoSalidaUrl} etiqueta="Salida" registro={r.salidaRegistradaPor} verificacion={r.verificacionSalida} ubicacion={r.ubicacionSalida} onVer={setFotoAbierta} />
                    </div>
                  </td>
                  <td style={tdStyle}>
                    <EstadoBadge r={r} />
                    {r.corregida && (
                      <div style={{ ...subText, marginTop: 4 }} title={r.notaCorreccion ?? ""}>
                        Corregido: {r.notaCorreccion}
                      </div>
                    )}
                  </td>
                  <td style={tdStyle}>
                    <button
                      onClick={() => setCorrigiendo(r)}
                      title="Corregir marcación"
                      style={{ padding: 6, borderRadius: 8, border: "none", cursor: "pointer", backgroundColor: "rgba(240,237,232,0.6)", display: "flex" }}
                    >
                      <Pencil size={14} style={{ color: "var(--color-dark-brown)" }} />
                    </button>
                  </td>
                </tr>
              ))}
              {registros.length === 0 && (
                <tr>
                  <td colSpan={8} style={{ padding: 32, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
                    {loading ? "Cargando..." : filtro === "TODOS" ? "Nadie ha marcado este día." : "No hay registros con este filtro."}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
          <Paginacion p={pag} etiqueta="registros" />
        </div>
      </div>

      {/* Ausencias registradas por la encargada */}
      <div style={{ ...card, marginBottom: 16 }}>
        <div style={{ padding: "14px 16px" }}>
          <h3 style={{ fontSize: 15, fontWeight: 700, color: "var(--color-dark-brown)" }}>
            Ausencias registradas ({data?.ausenciasRegistradas.length ?? 0})
          </h3>
          <p style={{ ...subText, marginTop: 2 }}>La encargada marcó que no vinieron, con el motivo.</p>
        </div>
        {(data?.ausenciasRegistradas.length ?? 0) === 0 ? (
          <p style={{ padding: "0 16px 16px", fontSize: 13, color: "var(--color-gray)" }}>Ninguna.</p>
        ) : (
          <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(260px, 1fr))", gap: 10, padding: "0 16px 16px" }}>
            {data!.ausenciasRegistradas.map((a) => (
              <div key={a.id} style={{ padding: 12, borderRadius: 12, border: "1px solid var(--color-beige)", display: "flex", gap: 8, justifyContent: "space-between" }}>
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontWeight: 600, fontSize: 13, color: "var(--color-dark-brown)" }}>{a.nombrePersonal}</div>
                  <div style={{ marginTop: 4 }}><Badge color={a.motivo === "INJUSTIFICADA" ? "var(--color-primary)" : "#6B5E55"}>{a.motivoEtiqueta}</Badge></div>
                  {a.detalle && <div style={{ fontSize: 12, color: "var(--color-dark-brown)", marginTop: 6, wordBreak: "break-word" }}>{a.detalle}</div>}
                  <div style={{ ...subText, marginTop: 4 }}>
                    {[a.plantaNombre, a.registradaPor && `por ${a.registradaPor}`, hora(a.registradaEn)].filter(Boolean).join(" · ")}
                  </div>
                </div>
                <button
                  onClick={() => quitar(a)}
                  disabled={quitando === a.id}
                  title="Quitar ausencia"
                  style={{ alignSelf: "flex-start", padding: 6, borderRadius: 8, border: "none", cursor: "pointer", backgroundColor: "rgba(192,57,43,0.08)" }}
                >
                  <Trash2 size={14} style={{ color: "var(--color-primary)" }} />
                </button>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Ausentes */}
      <div style={card}>
        <div style={{ padding: "14px 16px" }}>
          <h3 style={{ fontSize: 15, fontWeight: 700, color: "var(--color-dark-brown)" }}>
            Sin marcar y sin motivo ({data?.listaAusentes.length ?? 0})
          </h3>
          <p style={{ ...subText, marginTop: 2 }}>
            Tenían turno ese día, ya pasó su hora de inicio y no marcaron entrada.
          </p>
        </div>
        {(data?.listaAusentes.length ?? 0) === 0 ? (
          <p style={{ padding: "0 16px 16px", fontSize: 13, color: "var(--color-gray)" }}>Sin ausencias.</p>
        ) : (
          <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(240px, 1fr))", gap: 10, padding: "0 16px 16px" }}>
            {data!.listaAusentes.map((a) => (
              <div key={a.personalId} style={{ padding: 12, borderRadius: 12, border: "1px solid var(--color-beige)" }}>
                <div style={{ fontWeight: 600, fontSize: 13, color: "var(--color-dark-brown)" }}>{a.nombrePersonal}</div>
                <div style={subText}>
                  {[a.areaNombre, `${a.turnoNombre} (${a.turnoHoraInicio.slice(0, 5)})`].filter(Boolean).join(" · ")}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {fotoAbierta && (
        <div
          onClick={() => setFotoAbierta(null)}
          style={{ position: "fixed", inset: 0, zIndex: 60, display: "flex", flexDirection: "column", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.8)", cursor: "zoom-out" }}
        >
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={fotoAbierta.url} alt={fotoAbierta.titulo} style={{ maxWidth: "100%", maxHeight: "85vh", borderRadius: 12 }} />
          <p style={{ color: "#FFF", fontSize: 13, marginTop: 10 }}>{fotoAbierta.titulo}</p>
        </div>
      )}

      {corrigiendo && (
        <CorreccionModal
          registro={corrigiendo}
          onClose={() => setCorrigiendo(null)}
          onGuardado={() => { setCorrigiendo(null); cargar(); }}
        />
      )}
    </div>
  );
}

/** Miniatura de la foto de entrada o salida; clic para verla en grande. */
function Foto({
  url, etiqueta, registro, verificacion, ubicacion, onVer,
}: {
  url: string | null; etiqueta: string; registro: string | null; verificacion: EstadoVerificacion | null;
  ubicacion: EstadoUbicacion | null;
  onVer: (f: { url: string; titulo: string }) => void;
}) {
  if (!url) {
    return (
      <div title={registro ? `Foto de ${etiqueta.toLowerCase()} eliminada (se guardan 3 días)` : `Sin foto de ${etiqueta.toLowerCase()}`} style={{ width: 40, height: 40, borderRadius: 8, border: "1px dashed var(--color-beige)", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 10, color: "var(--color-gray)" }}>
        —
      </div>
    );
  }
  const v = verificacion ? ESTADOS_VERIFICACION[verificacion] : null;
  const sinUbicacion = ubicacion === "NO_VERIFICADA";
  const titulo = `${etiqueta}${registro ? ` · registró ${registro}` : ""}${v ? ` · ${v.label}` : ""}${sinUbicacion ? " · ubicación no verificada" : ""}`;
  return (
    <button onClick={() => onVer({ url, titulo })} title={titulo} style={{ position: "relative", padding: 0, border: "none", background: "none", cursor: "zoom-in" }}>
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={url} alt={etiqueta} style={{ width: 40, height: 40, borderRadius: 8, objectFit: "cover", display: "block", border: `2px solid ${v ? v.color : "var(--color-beige)"}` }} />
      {v && (
        <span style={{ position: "absolute", right: -3, bottom: -3, width: 12, height: 12, borderRadius: "50%", background: v.color, border: "2px solid white" }} />
      )}
      {sinUbicacion && (
        <span style={{ position: "absolute", left: -4, top: -4, width: 16, height: 16, borderRadius: "50%", background: "#B45309", border: "2px solid white", display: "flex", alignItems: "center", justifyContent: "center" }}>
          <MapPinOff size={9} color="white" />
        </span>
      )}
    </button>
  );
}

function EstadoBadge({ r }: { r: AsistenciaDTO }) {
  if (r.cierreAutomatico && !r.corregida) return <Badge color="#B7791F">Sin salida · revisar</Badge>;
  if (r.estado === "EN_TURNO") return <Badge color="#1A6B3C">En turno</Badge>;
  if (r.estado === "EN_DESCANSO") return <Badge color="#F0A500">En descanso</Badge>;
  return <Badge color="#5C3D1E">Finalizado</Badge>;
}

// ─── Corrección manual ──────────────────────────────────────────────────────

function CorreccionModal({ registro, onClose, onGuardado }: { registro: AsistenciaDTO; onClose: () => void; onGuardado: () => void }) {
  const salidaSugerida = registro.horaSalida ?? registro.finProgramado ?? null;
  const [entrada, setEntrada] = useState(aInputFechaHora(registro.horaEntrada));
  const [salida, setSalida] = useState(aInputFechaHora(salidaSugerida));
  const [descanso, setDescanso] = useState(String(registro.minutosDescanso));
  const [nota, setNota] = useState("");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!salida || salida <= entrada) {
      setError("La hora de salida debe ser posterior a la de entrada.");
      return;
    }
    setGuardando(true);
    setError(null);
    try {
      await corregirAsistencia(registro.id, {
        horaEntrada: entrada,
        horaSalida: salida,
        minutosDescanso: Number(descanso) || 0,
        nota: nota.trim(),
      });
      onGuardado();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al guardar la corrección");
    } finally {
      setGuardando(false);
    }
  }

  return (
    <div
      style={{ position: "fixed", inset: 0, zIndex: 50, display: "flex", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.5)" }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div style={{ backgroundColor: "#FFF", borderRadius: 20, width: "100%", maxWidth: 480, boxShadow: "0 20px 60px rgba(0,0,0,0.15)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "18px 22px", borderBottom: "1px solid var(--color-beige)" }}>
          <div>
            <h2 style={{ fontSize: 17, fontWeight: 700, color: "var(--color-dark-brown)" }}>Corregir marcación</h2>
            <p style={subText}>{registro.nombrePersonal} · <span style={{ textTransform: "capitalize" }}>{fechaLarga(registro.fecha)}</span></p>
          </div>
          <button onClick={onClose} style={{ padding: 8, borderRadius: 10, border: "none", cursor: "pointer", backgroundColor: "transparent" }}>
            <X size={20} style={{ color: "var(--color-gray)" }} />
          </button>
        </div>
        <form onSubmit={guardar} style={{ padding: 22, display: "flex", flexDirection: "column", gap: 14 }}>
          {registro.estado !== "FINALIZADO" && (
            <div style={{ padding: 10, borderRadius: 10, fontSize: 12, backgroundColor: "rgba(240,165,0,0.12)", color: "var(--color-dark-brown)" }}>
              Este turno sigue abierto. Al guardar, quedará cerrado con la hora de salida indicada.
            </div>
          )}
          <div style={{ display: "flex", gap: 12 }}>
            <div style={{ flex: 1 }}>
              <label style={labelStyle}>Entrada *</label>
              <input type="datetime-local" value={entrada} onChange={(e) => setEntrada(e.target.value)} required style={inputStyle} />
            </div>
            <div style={{ flex: 1 }}>
              <label style={labelStyle}>Salida *</label>
              <input type="datetime-local" value={salida} onChange={(e) => setSalida(e.target.value)} required style={inputStyle} />
            </div>
          </div>
          <div>
            <label style={labelStyle}>Descanso (minutos)</label>
            <input type="number" min={0} value={descanso} onChange={(e) => setDescanso(e.target.value)} style={{ ...inputStyle, maxWidth: 160 }} />
          </div>
          <div>
            <label style={labelStyle}>Motivo de la corrección *</label>
            <textarea
              value={nota}
              onChange={(e) => setNota(e.target.value)}
              required
              maxLength={500}
              rows={3}
              placeholder="Ej: Olvidó marcar salida; confirmado con el supervisor."
              style={{ ...inputStyle, resize: "vertical" }}
            />
            <p style={{ ...subText, marginTop: 4 }}>Queda registrado quién hizo la corrección y por qué.</p>
          </div>
          {error && <div style={errorBox}>{error}</div>}
          <div style={{ display: "flex", gap: 10, justifyContent: "flex-end" }}>
            <button type="button" onClick={onClose} style={secondaryButton}>Cancelar</button>
            <button type="submit" disabled={guardando} style={{ ...primaryButton, backgroundColor: guardando ? "var(--color-gray)" : "var(--color-primary)" }}>
              {guardando ? "Guardando..." : "Guardar corrección"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

// ─── Reporte ────────────────────────────────────────────────────────────────

function ReporteAsistencia({ plantas }: { plantas: PlantaDTO[] }) {
  const hoy = new Date();
  const [desde, setDesde] = useState(fechaLocal(new Date(hoy.getFullYear(), hoy.getMonth(), 1)));
  const [hasta, setHasta] = useState(fechaLocal(hoy));
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [filas, setFilas] = useState<ReporteAsistenciaDTO[] | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const generar = useCallback(async () => {
    if (hasta < desde) {
      setError("La fecha final no puede ser anterior a la inicial.");
      return;
    }
    setLoading(true);
    setError(null);
    try {
      setFilas(await fetchReporteAsistencia(desde, hasta, plantaId || null));
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al generar el reporte");
    } finally {
      setLoading(false);
    }
  }, [desde, hasta, plantaId]);

  useEffect(() => {
    generar();
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const totales = (filas ?? []).reduce(
    (t, f) => ({
      dias: t.dias + f.dias,
      trabajados: t.trabajados + f.minutosTrabajados,
      extra: t.extra + f.minutosExtra,
      retardos: t.retardos + f.retardos,
      pendientes: t.pendientes + f.pendientesRevision,
      ausencias: t.ausencias + f.ausencias,
    }),
    { dias: 0, trabajados: 0, extra: 0, retardos: 0, pendientes: 0, ausencias: 0 },
  );

  function exportar() {
    if (!filas) return;
    const horas = (min: number) => (min / 60).toFixed(2).replace(".", ",");
    const celda = (v: string | number | null) => `"${String(v ?? "").replace(/"/g, '""')}"`;
    const motivos = Object.keys(MOTIVOS_AUSENCIA) as MotivoAusencia[];
    const encabezado = ["Documento", "Nombre", "Planta", "Área", "Días trabajados", "Horas trabajadas", "Horas extra", "Retardos", "Minutos tarde", "Turnos sin salida (revisar)",
      "Ausencias", ...motivos.map((m) => `Ausencias: ${MOTIVOS_AUSENCIA[m]}`)];
    const lineas = filas.map((f) => [
      f.documento, f.nombrePersonal, f.plantaNombre, f.areaNombre, f.dias,
      horas(f.minutosTrabajados), horas(f.minutosExtra), f.retardos, f.minutosTarde, f.pendientesRevision,
      f.ausencias, ...motivos.map((m) => f.ausenciasPorMotivo?.[m] ?? 0),
    ].map(celda).join(";"));
    // BOM + ";" para que Excel en español abra las columnas y tildes correctamente
    const csv = "﻿" + [encabezado.map(celda).join(";"), ...lineas].join("\r\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
    const a = document.createElement("a");
    a.href = url;
    a.download = `asistencia_${desde}_a_${hasta}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  }

  const pag = usePaginacion(filas ?? [], [desde, hasta, plantaId]);
  return (
    <div>
      <div style={{ display: "flex", gap: 10, alignItems: "flex-end", marginBottom: 18, flexWrap: "wrap" }}>
        <div>
          <label style={labelStyle}>Desde</label>
          <input type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} style={controlStyle} />
        </div>
        <div>
          <label style={labelStyle}>Hasta</label>
          <input type="date" value={hasta} min={desde} max={fechaLocal()} onChange={(e) => setHasta(e.target.value)} style={controlStyle} />
        </div>
        {plantas.length > 1 && (
          <div>
            <label style={labelStyle}>Planta</label>
            <select value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={controlStyle}>
              <option value="">Todas las plantas</option>
              {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
            </select>
          </div>
        )}
        <button onClick={generar} disabled={loading} style={primaryButton}>
          <FileBarChart size={16} /> {loading ? "Generando..." : "Generar"}
        </button>
        <button onClick={exportar} disabled={!filas || filas.length === 0} style={{ ...secondaryButton, opacity: filas && filas.length > 0 ? 1 : 0.5 }}>
          <Download size={16} /> Exportar a Excel
        </button>
      </div>

      {error && <div style={errorBox}>{error}</div>}

      {totales.pendientes > 0 && (
        <div style={{ padding: 12, borderRadius: 12, marginBottom: 14, fontSize: 13, backgroundColor: "rgba(240,165,0,0.12)", color: "var(--color-dark-brown)", display: "flex", gap: 8, alignItems: "center" }}>
          <AlertTriangle size={16} style={{ color: "#B7791F" }} />
          Hay {totales.pendientes} turno(s) cerrados sin salida en este rango. Corrígelos en “Asistencia del día” antes de liquidar la nómina.
        </div>
      )}

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              {["Trabajador", "Planta / Área", "Días", "Trabajado", "Horas extra", "Retardos", "Ausencias", "Por revisar"].map((h) => (
                <th key={h} style={thStyle}>{h}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((f) => (
              <tr key={f.personalId} style={{ borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                <td style={tdStyle}>
                  <div style={{ fontWeight: 600, color: "var(--color-dark-brown)" }}>{f.nombrePersonal}</div>
                  <div style={subText}>{f.documento}</div>
                </td>
                <td style={tdStyle}>
                  <div>{f.plantaNombre ?? "—"}</div>
                  <div style={subText}>{f.areaNombre ?? ""}</div>
                </td>
                <td style={tdStyle}>{f.dias}</td>
                <td style={{ ...tdStyle, fontWeight: 600 }}>{duracion(f.minutosTrabajados)}</td>
                <td style={tdStyle}>{f.minutosExtra > 0 ? duracion(f.minutosExtra) : "—"}</td>
                <td style={tdStyle}>
                  {f.retardos > 0 ? <span>{f.retardos} <span style={subText}>({duracion(f.minutosTarde)})</span></span> : "—"}
                </td>
                <td style={tdStyle} title={detalleAusencias(f.ausenciasPorMotivo)}>
                  {f.ausencias > 0 ? <span style={{ cursor: "help" }}>{f.ausencias} <span style={subText}>({detalleAusencias(f.ausenciasPorMotivo)})</span></span> : "—"}
                </td>
                <td style={tdStyle}>{f.pendientesRevision > 0 ? <Badge color="#B7791F">{f.pendientesRevision}</Badge> : "—"}</td>
              </tr>
            ))}
            {filas && filas.length > 0 && (
              <tr style={{ backgroundColor: "rgba(240,237,232,0.4)" }}>
                <td style={{ ...tdStyle, fontWeight: 700 }} colSpan={2}>Total ({filas.length} trabajadores)</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{totales.dias}</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{duracion(totales.trabajados)}</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{duracion(totales.extra)}</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{totales.retardos}</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{totales.ausencias}</td>
                <td style={{ ...tdStyle, fontWeight: 700 }}>{totales.pendientes}</td>
              </tr>
            )}
            {filas && filas.length === 0 && (
              <tr>
                <td colSpan={8} style={{ padding: 32, textAlign: "center", color: "var(--color-gray)", fontSize: 13 }}>
                  No hay marcaciones ni ausencias en este rango.
                </td>
              </tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="trabajadores" />
      </div>
    </div>
  );
}

/** "2 Incapacidad médica, 1 Permiso" */
function detalleAusencias(porMotivo: Partial<Record<MotivoAusencia, number>> | undefined): string {
  return Object.entries(porMotivo ?? {})
    .map(([m, n]) => `${n} ${MOTIVOS_AUSENCIA[m as MotivoAusencia] ?? m}`)
    .join(", ");
}

// ─── Componentes y estilos ──────────────────────────────────────────────────

function Kpi({ icon, label, valor, color }: { icon: React.ReactNode; label: string; valor: number | undefined; color: string }) {
  return (
    <div style={{ ...card, padding: 14 }}>
      <div style={{ display: "flex", alignItems: "center", gap: 8, color, marginBottom: 6 }}>
        {icon}
        <span style={{ fontSize: 12, fontWeight: 600, color: "var(--color-gray)" }}>{label}</span>
      </div>
      <div style={{ fontSize: 26, fontWeight: 800, color: "var(--color-dark-brown)" }}>{valor ?? "–"}</div>
    </div>
  );
}

function Badge({ color, children }: { color: string; children: React.ReactNode }) {
  return (
    <span style={{
      display: "inline-block", marginTop: 3, padding: "2px 8px", borderRadius: 20, fontSize: 11, fontWeight: 600,
      color, backgroundColor: `${color}1A`,
    }}>
      {children}
    </span>
  );
}

function Chip({ activo, onClick, label }: { activo: boolean; onClick: () => void; label: string }) {
  return (
    <button
      onClick={onClick}
      style={{
        padding: "5px 10px", borderRadius: 20, fontSize: 12, fontWeight: 600, cursor: "pointer",
        border: activo ? "none" : "1px solid var(--color-beige)",
        backgroundColor: activo ? "var(--color-dark-brown)" : "#FFF",
        color: activo ? "#FFF" : "var(--color-gray)",
      }}
    >
      {label}
    </button>
  );
}

const card: React.CSSProperties = { backgroundColor: "#FFF", borderRadius: 16, border: "1px solid var(--color-beige)" };

const controlStyle: React.CSSProperties = {
  padding: "9px 12px", borderRadius: 12, border: "1px solid var(--color-beige)", fontSize: 13,
  outline: "none", backgroundColor: "#FFF", color: "var(--color-dark-brown)",
};

const thStyle: React.CSSProperties = {
  padding: "10px 16px", textAlign: "left", fontSize: 11, fontWeight: 700, color: "var(--color-gray)",
  textTransform: "uppercase", letterSpacing: 0.5, whiteSpace: "nowrap",
};

const tdStyle: React.CSSProperties = { padding: "10px 16px", fontSize: 13, color: "var(--color-dark-brown)", verticalAlign: "top" };

const subText: React.CSSProperties = { fontSize: 11, color: "var(--color-gray)" };

const labelStyle: React.CSSProperties = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-gray)", marginBottom: 5 };

const inputStyle: React.CSSProperties = {
  width: "100%", padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13,
  outline: "none", color: "var(--color-dark-brown)", backgroundColor: "#FDFAF5", boxSizing: "border-box",
};

const primaryButton: React.CSSProperties = {
  display: "flex", alignItems: "center", gap: 6, padding: "9px 16px", borderRadius: 12, border: "none",
  cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF",
};

const secondaryButton: React.CSSProperties = {
  display: "flex", alignItems: "center", gap: 6, padding: "9px 14px", borderRadius: 12,
  border: "1px solid var(--color-beige)", cursor: "pointer", fontWeight: 600, fontSize: 13,
  backgroundColor: "#FFF", color: "var(--color-dark-brown)",
};

const errorBox: React.CSSProperties = {
  padding: 12, borderRadius: 10, marginBottom: 14, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13,
};
