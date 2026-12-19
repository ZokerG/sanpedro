"use client";

import { useState, useEffect, useCallback, useMemo } from "react";
import { Copy, Send, Search, AlertTriangle, MailWarning, X } from "lucide-react";
import {
  fetchSemana, fetchPlantas, fetchAreas, fetchCargos, copiarSemanaAnterior, enviarItinerarios,
  type SemanaDTO, type PlantaDTO, type AreaDTO, type CargoDTO, type CeldaSemana, type FilaSemana, type ResultadoEnvio,
} from "@/lib/api";
import { usePaginacion, Paginacion } from "../_componentes/Paginacion";
import { operacion } from "@/lib/operaciones";
import { EditarCelda } from "./EditarCelda";
import {
  SelectorSemana, Girando, lunesDe, sumarDias, diaCorto, diaLargo, err, card, boton, botonPrimario, control, etiqueta, subTexto,
  avisoError, avisoOk, aviso, chip, th, td,
} from "./comun";

interface Seleccion { fila: FilaSemana; fechas: string[] }

/** Semana por trabajadores: quién va a qué planta cada día. */
export function Semana() {
  const [lunes, setLunes] = useState(lunesDe());
  const [plantaId, setPlantaId] = useState<number | "">("");
  const [areaId, setAreaId] = useState<number | "">("");
  const [cargoId, setCargoId] = useState<number | "">("");
  const [q, setQ] = useState("");
  const [datos, setDatos] = useState<SemanaDTO | null>(null);
  const [plantas, setPlantas] = useState<PlantaDTO[]>([]);
  const [areas, setAreas] = useState<AreaDTO[]>([]);
  const [cargos, setCargos] = useState<CargoDTO[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [mensaje, setMensaje] = useState<string | null>(null);
  const [envio, setEnvio] = useState<ResultadoEnvio | null>(null);
  const [ocupado, setOcupado] = useState<"copiar" | "enviar" | null>(null);
  const [seleccion, setSeleccion] = useState<Seleccion | null>(null);
  const [editando, setEditando] = useState<Seleccion | null>(null);

  const cargar = useCallback(() => {
    fetchSemana(lunes, { plantaId: plantaId || null, areaId: areaId || null, cargoId: cargoId || null, q })
      .then((d) => { setDatos(d); setError(null); })
      .catch((e) => setError(err(e, "No se pudo cargar la programación")));
  }, [lunes, plantaId, areaId, cargoId, q]);

  useEffect(() => { const t = setTimeout(cargar, q ? 300 : 0); return () => clearTimeout(t); }, [cargar, q]);
  useEffect(() => {
    fetchPlantas(true).then(setPlantas).catch(() => setPlantas([]));
    fetchCargos().then((c) => setCargos(c.filter((x) => x.activo))).catch(() => setCargos([]));
  }, []);
  useEffect(() => {
    setAreaId("");
    if (!plantaId) { setAreas([]); return; }
    fetchAreas(plantaId).then((a) => setAreas(a.filter((x) => x.activa))).catch(() => setAreas([]));
  }, [plantaId]);
  useEffect(() => { setSeleccion(null); setMensaje(null); setEnvio(null); }, [lunes]);

  const filas = useMemo(() => datos?.filas ?? [], [datos]);
  const pag = usePaginacion(filas, [lunes, plantaId, areaId, cargoId, q]);
  const pendientes = filas.filter((f) => f.pendienteDeAviso).length;

  function clicCelda(fila: FilaSemana, c: CeldaSemana, conShift: boolean) {
    if (!c.editable) return;
    if (conShift) {
      setSeleccion((s) => {
        if (!s || s.fila.personalId !== fila.personalId) return { fila, fechas: [c.fecha] };
        const fechas = s.fechas.includes(c.fecha) ? s.fechas.filter((f) => f !== c.fecha) : [...s.fechas, c.fecha].sort();
        return fechas.length ? { fila, fechas } : null;
      });
      return;
    }
    setSeleccion(null);
    setEditando({ fila, fechas: [c.fecha] });
  }

  async function copiar() {
    setOcupado("copiar"); setMensaje(null); setEnvio(null);
    try {
      await operacion(() => copiarSemanaAnterior(lunes), {
        cargando: "Copiando la semana anterior…",
        exito: (r) => r.creadas === 0 ? "No había nada para copiar en celdas vacías" : `Se copiaron ${r.creadas} asignaciones`,
      });
      cargar();
    } catch { /* el aviso ya mostró el error */ } finally { setOcupado(null); }
  }

  async function enviar() {
    setOcupado("enviar"); setMensaje(null); setEnvio(null);
    try {
      const r = await operacion(() => enviarItinerarios(lunes), {
        cargando: "Enviando itinerarios…",
        exito: (r) => r.enviados === 1 ? "Se envió 1 itinerario" : `Se enviaron ${r.enviados} itinerarios`,
      });
      if (r.sinCorreo.length || r.fallidos.length) setEnvio(r);
      cargar();
    } catch { /* el aviso ya mostró el error */ } finally { setOcupado(null); }
  }

  const celdasEditando = editando ? editando.fila.dias.filter((d) => editando.fechas.includes(d.fecha)) : [];
  const fechasSemana = Array.from({ length: 7 }, (_, i) => sumarDias(lunes, i));

  return (
    <div>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap", marginBottom: 14 }}>
        <SelectorSemana lunes={lunes} onCambiar={setLunes} />
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button type="button" onClick={copiar} disabled={!!ocupado} aria-busy={ocupado === "copiar"} style={boton} title="Llena solo las celdas vacías; no cambia lo ya programado">
            {ocupado === "copiar" ? <Girando /> : <Copy size={14} aria-hidden />} Copiar semana anterior
          </button>
          <button type="button" onClick={enviar} disabled={!!ocupado || pendientes === 0} aria-busy={ocupado === "enviar"} style={pendientes ? botonPrimario : boton}>
            {ocupado === "enviar" ? <><Girando /> Enviando…</> : <><Send size={14} aria-hidden /> Enviar itinerarios{pendientes ? ` (${pendientes})` : ""}</>}
          </button>
        </div>
      </div>

      <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "flex-end", marginBottom: 14 }}>
        <div>
          <label style={etiqueta} htmlFor="f-planta">Planta fija</label>
          <select id="f-planta" value={plantaId} onChange={(e) => setPlantaId(e.target.value ? Number(e.target.value) : "")} style={control}>
            <option value="">Todas</option>
            {plantas.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </select>
        </div>
        <div>
          <label style={etiqueta} htmlFor="f-area">Área</label>
          <select id="f-area" value={areaId} onChange={(e) => setAreaId(e.target.value ? Number(e.target.value) : "")} style={control} disabled={!plantaId}>
            <option value="">{plantaId ? "Todas" : "Elige planta"}</option>
            {areas.map((a) => <option key={a.id} value={a.id}>{a.nombre}</option>)}
          </select>
        </div>
        {cargos.length > 0 && (
          <div>
            <label style={etiqueta} htmlFor="f-cargo">Cargo</label>
            <select id="f-cargo" value={cargoId} onChange={(e) => setCargoId(e.target.value ? Number(e.target.value) : "")} style={control}>
              <option value="">Todos</option>
              {cargos.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </div>
        )}
        <div style={{ flex: "1 1 220px" }}>
          <label style={etiqueta} htmlFor="f-buscar">Buscar</label>
          <div style={{ position: "relative" }}>
            <Search size={14} aria-hidden style={{ position: "absolute", left: 10, top: 11, color: "var(--color-gray)" }} />
            <input id="f-buscar" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Nombre o cédula" style={{ ...control, width: "100%", paddingLeft: 30 }} />
          </div>
        </div>
      </div>

      {error && <div role="alert" style={avisoError}><AlertTriangle size={16} aria-hidden />{error}</div>}
      {mensaje && <div role="status" style={avisoOk}>{mensaje}</div>}
      {envio && (
        <div role="status" style={envio.fallidos.length || envio.sinCorreo.length ? { ...aviso, borderColor: "#FCD34D", background: "#FFFBEB", color: "#92400E" } : avisoOk}>
          <div>
            <strong>{envio.enviados === 1 ? "Se envió 1 itinerario." : `Se enviaron ${envio.enviados} itinerarios.`} Revisa estos casos:</strong>
            {envio.sinCorreo.length > 0 && <div>Sin correo registrado: {envio.sinCorreo.join(", ")}.</div>}
            {envio.fallidos.length > 0 && <div>No se pudo enviar a: {envio.fallidos.join(", ")}. Intenta de nuevo.</div>}
          </div>
        </div>
      )}

      {seleccion && (
        <div style={{ ...card, display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginBottom: 12, padding: "10px 14px", borderColor: "var(--color-primary)" }}>
          <span style={{ fontSize: 14 }}><strong>{seleccion.fila.nombre}</strong> · {seleccion.fechas.length} día(s) seleccionados</span>
          <button type="button" onClick={() => { setEditando(seleccion); setSeleccion(null); }} style={botonPrimario}>Asignar estos días</button>
          <button type="button" onClick={() => setSeleccion(null)} style={{ ...boton, padding: 6 }} aria-label="Cancelar selección"><X size={14} aria-hidden /></button>
        </div>
      )}

      <div style={{ ...card, padding: 0, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 13, minWidth: 980 }}>
          <caption style={{ textAlign: "left", padding: "10px 12px", ...subTexto }}>
            Clic en un día para asignarlo. Con Shift + clic seleccionas varios días del mismo trabajador.
          </caption>
          <thead>
            <tr>
              <th scope="col" style={{ ...th, minWidth: 200 }}>Trabajador</th>
              {fechasSemana.map((f) => <th key={f} scope="col" style={th}>{diaCorto(f)}</th>)}
            </tr>
          </thead>
          <tbody>
            {datos && filas.length === 0 && (
              <tr><td colSpan={8} style={{ ...td, textAlign: "center", padding: 24, color: "var(--color-gray)" }}>No hay trabajadores con estos filtros.</td></tr>
            )}
            {!datos && !error && <tr><td colSpan={8} style={{ ...td, padding: 24, color: "var(--color-gray)" }}>Cargando…</td></tr>}
            {pag.visibles.map((fila) => (
              <tr key={fila.personalId}>
                <th scope="row" style={{ ...td, textAlign: "left", fontWeight: 400 }}>
                  <div style={{ fontWeight: 700, color: "var(--color-dark-brown)" }}>{fila.nombre}</div>
                  <div style={subTexto}>{fila.plantaFija ?? "Sin planta fija"}{fila.cargo ? ` · ${fila.cargo}` : ""}</div>
                  <div style={{ display: "flex", gap: 4, marginTop: 4, flexWrap: "wrap" }}>
                    {fila.pendienteDeAviso && <span style={{ ...chip, background: "#FEF3C7", color: "#92400E" }}>Pendiente de avisar</span>}
                    {!fila.tieneCorreo && <span style={{ ...chip, background: "#F1F5F9", color: "#475569" }}><MailWarning size={11} aria-hidden style={{ verticalAlign: -1 }} /> Sin correo</span>}
                  </div>
                </th>
                {fila.dias.map((c) => (
                  <td key={c.fecha} style={{ ...td, padding: 4 }}>
                    <CeldaBoton fila={fila} celda={c} seleccionada={!!seleccion && seleccion.fila.personalId === fila.personalId && seleccion.fechas.includes(c.fecha)}
                      onClic={(shift) => clicCelda(fila, c, shift)} />
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="trabajadores" estilo={{ padding: "10px 12px" }} />
      </div>

      {editando && (
        <EditarCelda personalId={editando.fila.personalId} nombre={editando.fila.nombre} celdas={celdasEditando} plantas={plantas}
          onCerrar={() => setEditando(null)} onGuardado={() => { setEditando(null); cargar(); }} />
      )}
    </div>
  );
}

function CeldaBoton({ fila, celda: c, seleccionada, onClic }: {
  fila: FilaSemana; celda: CeldaSemana; seleccionada: boolean; onClic: (shift: boolean) => void;
}) {
  const texto = c.asignada
    ? `${c.planta}${c.turno ? `, ${c.turno}` : ""}${c.horario ? ` ${c.horario}` : ""}`
    : `planta fija ${c.planta ?? "sin planta"}`;
  const fondo = seleccionada ? "#FDE68A" : c.asignada ? "#E0F2F1" : "transparent";
  return (
    <button type="button" onClick={(e) => onClic(e.shiftKey)} disabled={!c.editable} aria-pressed={seleccionada}
      aria-label={`${fila.nombre}, ${diaLargo(c.fecha)}: ${texto}${c.quitada ? ", asignación quitada" : ""}${c.ausencia ? ", tiene ausencia registrada" : ""}${c.editable ? "" : ", solo lectura"}`}
      title={c.nota ?? undefined}
      style={{
        width: "100%", minHeight: 52, textAlign: "left", padding: "6px 8px", borderRadius: 10, fontSize: 12, lineHeight: 1.35,
        border: c.asignada ? "1px solid #99D5CF" : "1px dashed var(--color-beige)", background: fondo,
        cursor: c.editable ? "pointer" : "default", opacity: c.editable ? 1 : 0.6, color: "var(--color-dark-brown)",
      }}>
      {c.asignada ? (
        <>
          <div style={{ fontWeight: 700 }}>{c.planta}</div>
          {c.turno && <div style={{ color: "#0F766E" }}>{c.turno}{c.horario ? ` · ${c.horario}` : ""}</div>}
        </>
      ) : (
        <div style={{ color: "var(--color-gray)" }}>
          {c.quitada && <div style={{ textDecoration: "line-through" }}>Quitada</div>}
          Fija · {c.planta ?? "—"}
        </div>
      )}
      {c.ausencia && <div style={{ color: "#B45309", display: "flex", alignItems: "center", gap: 3 }}><AlertTriangle size={11} aria-hidden /> Ausencia</div>}
    </button>
  );
}
