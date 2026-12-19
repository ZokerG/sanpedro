"use client";

import { use, useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft, RefreshCw, CheckCircle2, Undo2, Banknote, Trash2, FileText, Send, Search, AlertTriangle, Plus, X, Eye,
} from "lucide-react";
import {
  fetchNomina, recalcularNomina, aprobarNomina, devolverNomina, pagarNomina, eliminarNomina,
  agregarNovedadNomina, eliminarNovedadNomina, justificarFaltasNomina, enviarDesprendible, abrirDesprendible, esSuperAdmin, formatoPesos,
  type NominaDetalleDTO, type LiquidacionNominaDTO, type TipoNovedad,
} from "@/lib/api";
import { CampoPesos } from "../../finanzas/montos";
import { Paginacion, usePaginacion } from "../../_componentes/Paginacion";
import { Modal } from "../../contratos/comun";
import {
  card, control, etiqueta, th, thDer, td, tdNum, sub, btnPrimario, btnSecundario, btnPeligro, cajaError, cajaAviso, filaBorde,
  ESTADO_NOMINA, FORMA_CORTA, Badge, fechaLocal, fechaCorta, fechaHora, diaSemana, horaCorta, periodo, horas, err,
  ordinarios, extra, nocturnos, dominicales,
} from "../comun";

type Confirmar = "aprobar" | "devolver" | "eliminar" | "pagar" | "enviarTodos" | null;

export default function NominaDetallePage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const superAdmin = useMemo(() => esSuperAdmin(), []);
  const [n, setN] = useState<NominaDetalleDTO | null>(null);
  const [error, setError] = useState("");
  const [aviso, setAviso] = useState("");
  const [ocupado, setOcupado] = useState(false);
  const [confirmar, setConfirmar] = useState<Confirmar>(null);
  const [verId, setVerId] = useState<number | null>(null);
  const [busqueda, setBusqueda] = useState("");

  useEffect(() => {
    fetchNomina(Number(id)).then(setN).catch((e) => setError(err(e, "No se pudo cargar la nómina.")));
  }, [id]);

  const filas = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return (n?.liquidaciones ?? []).filter((l) => !q || [l.nombre, l.documento, l.cargo].some((x) => (x ?? "").toLowerCase().includes(q)));
  }, [n, busqueda]);
  const pag = usePaginacion(filas, busqueda);

  const accion = useCallback(async (f: () => Promise<NominaDetalleDTO | void>, ok?: string) => {
    setError("");
    setAviso("");
    setOcupado(true);
    try {
      const r = await f();
      if (r) setN(r);
      if (ok) setAviso(ok);
      setConfirmar(null);
    } catch (e) {
      setError(err(e, "No se pudo completar la acción."));
    } finally {
      setOcupado(false);
    }
  }, []);

  if (!n) {
    return (
      <div>
        <Link href="/dashboard/nomina" style={{ ...sub, fontSize: 13, display: "inline-flex", alignItems: "center", gap: 4 }}><ArrowLeft size={14} aria-hidden /> Nómina</Link>
        {error ? <div style={{ ...cajaError, marginTop: 16 }}>{error}</div> : <p style={{ ...sub, marginTop: 16 }}>Cargando…</p>}
      </div>
    );
  }

  const borrador = n.estado === "BORRADOR";
  const ver = n.liquidaciones.find((l) => l.id === verId) ?? null;
  const conCorreo = n.liquidaciones.filter((l) => l.correo).length;

  async function enviarTodos() {
    if (!n) return;
    setError("");
    setAviso("");
    setOcupado(true);
    let enviados = 0;
    const fallidos: string[] = [];
    for (const l of n.liquidaciones.filter((x) => x.correo)) {
      try {
        await enviarDesprendible(l.id);
        enviados++;
      } catch {
        fallidos.push(l.nombre);
      }
    }
    setN(await fetchNomina(n.id));
    setOcupado(false);
    setConfirmar(null);
    setAviso(`Desprendibles enviados: ${enviados}.`);
    if (fallidos.length) setError(`No se pudo enviar a: ${fallidos.join(", ")}.`);
  }

  return (
    <div>
      <Link href="/dashboard/nomina" style={{ ...sub, fontSize: 13, display: "inline-flex", alignItems: "center", gap: 4 }}><ArrowLeft size={14} aria-hidden /> Nómina</Link>

      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 16, flexWrap: "wrap", margin: "10px 0 18px" }}>
        <div>
          <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap" }}>
            <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Nómina {periodo(n.desde, n.hasta)}</h1>
            <Badge color={ESTADO_NOMINA[n.estado].color}>{ESTADO_NOMINA[n.estado].label}</Badge>
          </div>
          <p style={{ fontSize: 13, color: "var(--color-gray)", marginTop: 4 }}>
            {n.plantaNombre} · Creada por {n.creadaPor ?? "—"} el {fechaHora(n.creadaEn)}
            {n.aprobadaPor && <> · Aprobada por {n.aprobadaPor}</>}
            {n.fechaPago && <> · Pagada el {fechaCorta(n.fechaPago)}</>}
          </p>
        </div>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          {borrador && (
            <>
              <button style={btnPeligro} disabled={ocupado} onClick={() => setConfirmar("eliminar")}><Trash2 size={15} aria-hidden /> Eliminar</button>
              <button style={btnSecundario} disabled={ocupado} onClick={() => accion(() => recalcularNomina(n.id), "Nómina recalculada con la asistencia y los salarios actuales.")}>
                <RefreshCw size={15} aria-hidden /> Recalcular
              </button>
              {superAdmin
                ? <button style={btnPrimario} disabled={ocupado} onClick={() => setConfirmar("aprobar")}><CheckCircle2 size={15} aria-hidden /> Aprobar</button>
                : <span style={{ ...sub, alignSelf: "center", fontSize: 12 }}>La aprueba el super administrador</span>}
            </>
          )}
          {n.estado === "APROBADA" && (
            <>
              {superAdmin && <button style={btnSecundario} disabled={ocupado} onClick={() => setConfirmar("devolver")}><Undo2 size={15} aria-hidden /> Devolver a borrador</button>}
              <button style={btnSecundario} disabled={ocupado || conCorreo === 0} onClick={() => setConfirmar("enviarTodos")}><Send size={15} aria-hidden /> Enviar desprendibles</button>
              <button style={btnPrimario} disabled={ocupado} onClick={() => setConfirmar("pagar")}><Banknote size={15} aria-hidden /> Marcar como pagada</button>
            </>
          )}
          {n.estado === "PAGADA" && (
            <button style={btnSecundario} disabled={ocupado || conCorreo === 0} onClick={() => setConfirmar("enviarTodos")}><Send size={15} aria-hidden /> Enviar desprendibles</button>
          )}
        </div>
      </div>

      {error && <div role="alert" style={cajaError}>{error}</div>}
      {aviso && <div role="status" style={{ ...cajaAviso, backgroundColor: "rgba(26,107,60,0.08)", color: "#1A6B3C" }}>{aviso}</div>}
      {n.omitidos.length > 0 && (
        <div style={{ ...cajaAviso, display: "flex", gap: 8 }}>
          <AlertTriangle size={16} aria-hidden style={{ flexShrink: 0, marginTop: 1 }} />
          <span>
            {n.omitidos.length === 1 ? "1 trabajador quedó" : `${n.omitidos.length} trabajadores quedaron`} por fuera por no tener forma de pago: {n.omitidos.join(", ")}.
            {borrador && <> Asígnala en <Link href="/dashboard/nomina?tab=salarios" style={{ fontWeight: 700, color: "inherit", textDecoration: "underline" }}>Salarios</Link> y recalcula.</>}
          </span>
        </div>
      )}

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(170px, 1fr))", gap: 12, marginBottom: 16 }}>
        <Total titulo="Personas" valor={String(n.liquidaciones.length)} />
        <Total titulo="Devengado" valor={formatoPesos(n.totalDevengado)} />
        <Total titulo="Deducciones" valor={formatoPesos(n.totalDeducciones)} />
        <Total titulo="Neto a pagar" valor={formatoPesos(n.totalNeto)} fuerte />
      </div>

      <div style={{ position: "relative", maxWidth: 360, marginBottom: 12 }}>
        <Search size={15} aria-hidden style={{ position: "absolute", left: 11, top: 11, color: "var(--color-gray)" }} />
        <input value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Buscar trabajador" aria-label="Buscar trabajador"
          style={{ ...control, width: "100%", paddingLeft: 32 }} />
      </div>

      <div style={{ ...card, overflowX: "auto" }}>
        <table style={{ width: "100%", borderCollapse: "collapse" }}>
          <thead>
            <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
              <th style={th}>Trabajador</th><th style={thDer}>Días</th><th style={thDer}>Horas</th><th style={thDer}>Extra</th>
              <th style={thDer}>Devengado</th><th style={thDer}>Deducciones</th><th style={thDer}>Neto</th><th style={th}></th>
            </tr>
          </thead>
          <tbody>
            {pag.visibles.map((l) => (
              <tr key={l.id} style={filaBorde}>
                <td style={td}>
                  <button onClick={() => setVerId(l.id)} style={{ border: "none", background: "none", padding: 0, cursor: "pointer", fontWeight: 600, fontSize: 13, color: "var(--color-dark-brown)", textAlign: "left" }}>{l.nombre}</button>
                  <div style={sub}>
                    {FORMA_CORTA[l.formaPago]} {formatoPesos(l.valorPago)}{l.formaPago === "SALARIO" ? "/mes" : l.formaPago === "DIA" ? "/día" : "/h"}
                    {l.novedades.length > 0 && ` · ${l.novedades.length} novedad${l.novedades.length === 1 ? "" : "es"}`}
                    {l.faltas.some((f) => !f.justificada) && <span style={{ color: "#B7791F" }}> · {l.faltas.filter((f) => !f.justificada).length} falta{l.faltas.filter((f) => !f.justificada).length === 1 ? "" : "s"}</span>}
                    {l.sinTurno && <span style={{ color: "#B7791F" }}> · sin turno</span>}
                    {l.inicioLabores && ` · empezó el ${diaSemana(l.inicioLabores)}`}
                  </div>
                </td>
                <td style={tdNum}>
                  {l.formaPago === "SALARIO" ? <>{l.diasPagados}<span style={sub}> / {l.diasPeriodo}</span><div style={sub}>trabajó {l.diasTrabajados}</div></> : l.diasTrabajados}
                </td>
                <td style={tdNum}>{horas(ordinarios(l.minutos))}</td>
                <td style={tdNum}>{extra(l.minutos) ? horas(extra(l.minutos)) : "—"}</td>
                <td style={tdNum}>{formatoPesos(l.devengado)}</td>
                <td style={tdNum}>{l.deducciones ? formatoPesos(l.deducciones) : "—"}</td>
                <td style={{ ...tdNum, fontWeight: 700 }}>{formatoPesos(l.neto)}</td>
                <td style={{ ...td, textAlign: "right", whiteSpace: "nowrap" }}>
                  <button style={{ ...btnSecundario, padding: "6px 10px", fontSize: 12 }} onClick={() => setVerId(l.id)}><Eye size={14} aria-hidden /> Detalle</button>
                </td>
              </tr>
            ))}
            {filas.length === 0 && (
              <tr><td colSpan={8} style={{ padding: 30, textAlign: "center", ...sub, fontSize: 13 }}>
                {n.liquidaciones.length === 0 ? "Nadie tiene jornadas ni salario en este periodo." : "No hay trabajadores con esa búsqueda."}
              </td></tr>
            )}
          </tbody>
        </table>
        <Paginacion p={pag} etiqueta="trabajadores" />
      </div>

      {ver && <DetalleLiquidacion l={ver} nomina={n} onClose={() => setVerId(null)} onCambio={setN} />}

      {confirmar === "aprobar" && (
        <Confirmacion titulo="Aprobar nómina" texto={`Se aprueba el pago de ${formatoPesos(n.totalNeto)} a ${n.liquidaciones.length} personas. Después ya no se puede recalcular ni agregar novedades (salvo que la devuelvas a borrador).`}
          boton="Aprobar" ocupado={ocupado} onClose={() => setConfirmar(null)} onOk={() => accion(() => aprobarNomina(n.id), "Nómina aprobada. Ya puedes enviar los desprendibles.")} />
      )}
      {confirmar === "devolver" && (
        <Confirmacion titulo="Devolver a borrador" texto="La nómina vuelve a borrador para corregirla. Tendrás que aprobarla de nuevo."
          boton="Devolver" ocupado={ocupado} onClose={() => setConfirmar(null)} onOk={() => accion(() => devolverNomina(n.id), "La nómina volvió a borrador.")} />
      )}
      {confirmar === "eliminar" && (
        <Confirmacion titulo="Eliminar nómina" texto="Se borra este borrador con sus novedades. La asistencia no se toca; puedes volver a calcularla." peligro
          boton="Eliminar" ocupado={ocupado} onClose={() => setConfirmar(null)} onOk={() => accion(async () => { await eliminarNomina(n.id); router.push("/dashboard/nomina"); })} />
      )}
      {confirmar === "pagar" && <PagarModal total={n.totalNeto} ocupado={ocupado} onClose={() => setConfirmar(null)}
        onOk={(f) => accion(() => pagarNomina(n.id, f), "Nómina pagada. Su neto ya aparece en el balance como gasto.")} />}
      {confirmar === "enviarTodos" && (
        <Confirmacion titulo="Enviar desprendibles" texto={`Se envía el desprendible en PDF al correo de ${conCorreo} de ${n.liquidaciones.length} trabajadores${conCorreo < n.liquidaciones.length ? " (los demás no tienen correo registrado)" : ""}.`}
          boton="Enviar" ocupado={ocupado} onClose={() => setConfirmar(null)} onOk={enviarTodos} />
      )}
    </div>
  );
}

function Total({ titulo, valor, fuerte }: { titulo: string; valor: string; fuerte?: boolean }) {
  return (
    <div style={{ ...card, padding: 16, ...(fuerte ? { borderColor: "rgba(192,57,43,0.35)" } : {}) }}>
      <div style={{ fontSize: 12, fontWeight: 600, color: "var(--color-gray)" }}>{titulo}</div>
      <div style={{ fontSize: 20, fontWeight: 700, marginTop: 4, fontVariantNumeric: "tabular-nums", color: fuerte ? "var(--color-primary)" : "var(--color-dark-brown)" }}>{valor}</div>
    </div>
  );
}

function Confirmacion({ titulo, texto, boton, peligro, ocupado, onClose, onOk }: {
  titulo: string; texto: string; boton: string; peligro?: boolean; ocupado: boolean; onClose: () => void; onOk: () => void;
}) {
  return (
    <Modal title={titulo} onClose={onClose} maxWidth={440}>
      <div style={{ padding: 22 }}>
        <p style={{ fontSize: 14, color: "var(--color-dark-brown)", lineHeight: 1.5 }}>{texto}</p>
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8, marginTop: 20 }}>
          <button style={btnSecundario} onClick={onClose}>Cancelar</button>
          <button style={{ ...(peligro ? { ...btnPrimario, backgroundColor: "#B91C1C" } : btnPrimario), opacity: ocupado ? 0.6 : 1 }} disabled={ocupado} onClick={onOk}>
            {ocupado ? "Un momento…" : boton}
          </button>
        </div>
      </div>
    </Modal>
  );
}

function PagarModal({ total, ocupado, onClose, onOk }: { total: number; ocupado: boolean; onClose: () => void; onOk: (fecha: string) => void }) {
  const [fecha, setFecha] = useState(fechaLocal());
  return (
    <Modal title="Marcar como pagada" subtitle={`Neto: ${formatoPesos(total)}`} onClose={onClose} maxWidth={420}>
      <form onSubmit={(e) => { e.preventDefault(); onOk(fecha); }} style={{ padding: 22 }}>
        <label style={etiqueta} htmlFor="pago-fecha">Fecha de pago</label>
        <input id="pago-fecha" type="date" value={fecha} max={fechaLocal()} onChange={(e) => setFecha(e.target.value)} required style={{ ...control, width: "100%" }} />
        <p style={{ ...sub, fontSize: 12, marginTop: 10 }}>El total entra al balance como gasto de “Nómina” en esta fecha.</p>
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8, marginTop: 20 }}>
          <button type="button" style={btnSecundario} onClick={onClose}>Cancelar</button>
          <button type="submit" style={{ ...btnPrimario, opacity: ocupado ? 0.6 : 1 }} disabled={ocupado}>{ocupado ? "Guardando…" : "Confirmar pago"}</button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Detalle de una persona ─────────────────────────────────────────────────

function DetalleLiquidacion({ l, nomina, onClose, onCambio }: {
  l: LiquidacionNominaDTO; nomina: NominaDetalleDTO; onClose: () => void; onCambio: (n: NominaDetalleDTO) => void;
}) {
  const borrador = nomina.estado === "BORRADOR";
  const [error, setError] = useState("");
  const [aviso, setAviso] = useState("");
  const [ocupado, setOcupado] = useState(false);
  const [tipo, setTipo] = useState<TipoNovedad>("BONIFICACION");
  const [concepto, setConcepto] = useState("");
  const [valor, setValor] = useState<number | null>(null);
  const pagDias = usePaginacion(l.dias, l.id, 25);
  const m = l.minutos;

  async function correr(f: () => Promise<unknown>, ok?: string) {
    setError("");
    setAviso("");
    setOcupado(true);
    try {
      const r = await f();
      if (r && typeof r === "object" && "liquidaciones" in r) onCambio(r as NominaDetalleDTO);
      if (ok) setAviso(ok);
      return true;
    } catch (e) {
      setError(err(e, "No se pudo completar la acción."));
      return false;
    } finally {
      setOcupado(false);
    }
  }

  async function agregar(e: FormEvent) {
    e.preventDefault();
    if (!valor) return;
    if (await correr(() => agregarNovedadNomina(l.id, tipo, concepto, valor))) {
      setConcepto("");
      setValor(null);
    }
  }

  const filasDev: [string, string, number][] = [
    [l.formaPago === "SALARIO" ? "Salario básico" : l.formaPago === "DIA" ? "Jornales" : "Horas ordinarias",
      l.formaPago === "HORA" ? `${horas(ordinarios(m))} h` : `${l.diasPagados} días`, l.basico],
    ["Recargos nocturnos y dominicales", `${horas(m.ordNoc + m.ordDomDiu + m.ordDomNoc)} h`, l.recargos],
    ["Horas extra", `${horas(extra(m))} h`, l.extras],
    ["Auxilio de transporte", "", l.auxilio],
    ["Bonificaciones", "", l.bonificaciones],
  ].filter(([, , v], i) => i === 0 || (v as number) !== 0) as [string, string, number][];
  const filasDed: [string, number][] = ([["Salud", l.salud], ["Pensión", l.pension], ["Descuentos", l.descuentos]] as [string, number][]).filter(([, v]) => v !== 0);

  return (
    <Modal title={l.nombre} subtitle={[l.documento, l.cargo, `${FORMA_CORTA[l.formaPago]} ${formatoPesos(l.valorPago)}`].filter(Boolean).join(" · ")} onClose={onClose} maxWidth={760}>
      <div style={{ padding: 22, display: "grid", gap: 18 }}>
        {error && <div role="alert" style={{ ...cajaError, marginBottom: 0 }}>{error}</div>}
        {aviso && <div role="status" style={{ ...cajaAviso, marginBottom: 0, backgroundColor: "rgba(26,107,60,0.08)", color: "#1A6B3C" }}>{aviso}</div>}

        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button style={btnSecundario} disabled={ocupado} onClick={() => correr(() => abrirDesprendible(l.id))}><FileText size={15} aria-hidden /> Ver desprendible (PDF)</button>
          {!borrador && (
            <button style={btnSecundario} disabled={ocupado || !l.correo} onClick={() => correr(async () => { await enviarDesprendible(l.id); return fetchNomina(nomina.id); }, `Desprendible enviado a ${l.correo}.`)}
              title={l.correo ? undefined : "El trabajador no tiene correo registrado"}>
              <Send size={15} aria-hidden /> {l.enviadoEn ? "Reenviar por correo" : "Enviar por correo"}
            </button>
          )}
          <span style={{ ...sub, alignSelf: "center" }}>
            {l.enviadoEn ? `Enviado el ${fechaHora(l.enviadoEn)}` : borrador ? "El correo se habilita al aprobar la nómina" : l.correo ? `Correo: ${l.correo}` : "Sin correo registrado"}
          </span>
        </div>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(280px, 1fr))", gap: 14 }}>
          <div style={{ ...card, padding: 14 }}>
            <h3 style={{ fontSize: 12, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", marginBottom: 8 }}>Devengado</h3>
            {filasDev.map(([c, cant, v]) => (
              <div key={c} style={{ display: "flex", justifyContent: "space-between", gap: 8, fontSize: 13, padding: "5px 0", borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                <span>{c} {cant && <span style={sub}>· {cant}</span>}</span><span style={{ fontVariantNumeric: "tabular-nums" }}>{formatoPesos(v)}</span>
              </div>
            ))}
            <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13, fontWeight: 700, paddingTop: 8 }}><span>Total</span><span>{formatoPesos(l.devengado)}</span></div>
          </div>
          <div style={{ ...card, padding: 14 }}>
            <h3 style={{ fontSize: 12, fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", marginBottom: 8 }}>Deducciones</h3>
            {filasDed.length === 0 && <p style={sub}>Sin deducciones</p>}
            {filasDed.map(([c, v]) => (
              <div key={c} style={{ display: "flex", justifyContent: "space-between", fontSize: 13, padding: "5px 0", borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
                <span>{c}</span><span style={{ fontVariantNumeric: "tabular-nums" }}>{formatoPesos(v)}</span>
              </div>
            ))}
            <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13, fontWeight: 700, paddingTop: 8 }}><span>Total</span><span>{formatoPesos(l.deducciones)}</span></div>
            <div style={{ display: "flex", justifyContent: "space-between", fontSize: 16, fontWeight: 700, marginTop: 12, color: "var(--color-primary)" }}><span>Neto</span><span>{formatoPesos(l.neto)}</span></div>
          </div>
        </div>

        {(l.faltas.length > 0 || l.sinTurno || l.inicioLabores) && (
          <Faltas l={l} borrador={borrador} ocupado={ocupado} onGuardar={(fechas) => correr(() => justificarFaltasNomina(l.id, fechas))} />
        )}

        <section>
          <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 8 }}>Bonificaciones y descuentos</h3>
          {l.novedades.length === 0 && <p style={{ ...sub, marginBottom: 8 }}>Sin novedades.</p>}
          {l.novedades.map((v) => (
            <div key={v.id} style={{ display: "flex", alignItems: "center", gap: 10, fontSize: 13, padding: "6px 0", borderBottom: "1px solid rgba(240,237,232,0.7)" }}>
              <Badge color={v.tipo === "BONIFICACION" ? "#1A6B3C" : "#C0392B"}>{v.tipo === "BONIFICACION" ? "Bonificación" : "Descuento"}</Badge>
              <span style={{ flex: 1 }}>{v.concepto}</span>
              <span style={{ fontVariantNumeric: "tabular-nums", fontWeight: 600 }}>{v.tipo === "DESCUENTO" ? "−" : ""}{formatoPesos(v.valor)}</span>
              {borrador && (
                <button aria-label={`Quitar ${v.concepto}`} disabled={ocupado} onClick={() => correr(() => eliminarNovedadNomina(v.id))}
                  style={{ border: "none", background: "none", cursor: "pointer", padding: 4, color: "var(--color-gray)" }}><X size={15} aria-hidden /></button>
              )}
            </div>
          ))}
          {borrador && (
            <form onSubmit={agregar} style={{ display: "flex", gap: 8, flexWrap: "wrap", marginTop: 10, alignItems: "flex-end" }}>
              <div>
                <label style={etiqueta} htmlFor="nov-tipo">Tipo</label>
                <select id="nov-tipo" value={tipo} onChange={(e) => setTipo(e.target.value as TipoNovedad)} style={control}>
                  <option value="BONIFICACION">Bonificación</option>
                  <option value="DESCUENTO">Descuento</option>
                </select>
              </div>
              <div style={{ flex: "1 1 200px" }}>
                <label style={etiqueta} htmlFor="nov-concepto">Concepto</label>
                <input id="nov-concepto" value={concepto} onChange={(e) => setConcepto(e.target.value)} required maxLength={150}
                  placeholder={tipo === "BONIFICACION" ? "Ej.: bono por cumplimiento" : "Ej.: anticipo del 5 de diciembre"} style={{ ...control, width: "100%" }} />
              </div>
              <div>
                <label style={etiqueta} htmlFor="nov-valor">Valor</label>
                <CampoPesos id="nov-valor" valor={valor} onChange={setValor} required style={{ width: 150 }} />
              </div>
              <button type="submit" style={{ ...btnPrimario, opacity: ocupado ? 0.6 : 1 }} disabled={ocupado || !valor}><Plus size={15} aria-hidden /> Agregar</button>
            </form>
          )}
          {borrador && <p style={{ ...sub, marginTop: 6 }}>Las bonificaciones se pagan sin aportes (no salariales).</p>}
        </section>

        <section>
          <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 4 }}>Jornadas</h3>
          <p style={{ ...sub, marginBottom: 8 }}>
            {horas(ordinarios(m))} h ordinarias · {horas(extra(m))} h extra · {horas(nocturnos(m))} h nocturnas · {horas(dominicales(m))} h en domingo o festivo
            {l.registrosCortos.length > 0 && (
              <span style={{ color: "#B7791F" }}> · No cuentan (registro de menos de 15 min): {l.registrosCortos.map(diaSemana).join(", ")}</span>
            )}
          </p>
          <div style={{ ...card, overflowX: "auto" }}>
            <table style={{ width: "100%", borderCollapse: "collapse" }}>
              <thead>
                <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
                  <th style={th}>Día</th><th style={th}>Entrada</th><th style={th}>Salida</th><th style={thDer}>Horas</th>
                  <th style={thDer}>Nocturnas</th><th style={thDer}>Dom./fest.</th><th style={thDer}>Extra</th>
                </tr>
              </thead>
              <tbody>
                {pagDias.visibles.map((d) => {
                  const t = ordinarios(d.minutos) + extra(d.minutos);
                  return (
                    <tr key={d.entrada} style={filaBorde}>
                      <td style={td}>{diaSemana(d.fecha)}</td>
                      <td style={td}>{horaCorta(d.entrada)}</td>
                      <td style={td}>{horaCorta(d.salida)}{d.salida.slice(0, 10) !== d.fecha && <span style={sub}> (+1)</span>}</td>
                      <td style={{ ...tdNum, fontWeight: 600 }}>{horas(t)}</td>
                      <td style={tdNum}>{nocturnos(d.minutos) ? horas(nocturnos(d.minutos)) : "—"}</td>
                      <td style={tdNum}>{dominicales(d.minutos) ? horas(dominicales(d.minutos)) : "—"}</td>
                      <td style={tdNum}>{extra(d.minutos) ? horas(extra(d.minutos)) : "—"}</td>
                    </tr>
                  );
                })}
                {l.dias.length === 0 && <tr><td colSpan={7} style={{ padding: 20, textAlign: "center", ...sub }}>Sin jornadas cerradas en el periodo.</td></tr>}
              </tbody>
            </table>
            <Paginacion p={pagDias} etiqueta="jornadas" />
          </div>
        </section>
      </div>
    </Modal>
  );
}

/** Faltas del periodo: por defecto se descuentan del salario; las justificadas (incapacidad, permiso, vacaciones) se pagan. */
function Faltas({ l, borrador, ocupado, onGuardar }: {
  l: LiquidacionNominaDTO; borrador: boolean; ocupado: boolean; onGuardar: (justificadas: string[]) => void;
}) {
  const original = useMemo(() => l.faltas.filter((f) => f.justificada).map((f) => f.fecha).sort().join(","), [l.faltas]);
  const [marcadas, setMarcadas] = useState<Set<string>>(() => new Set(l.faltas.filter((f) => f.justificada).map((f) => f.fecha)));
  useEffect(() => { setMarcadas(new Set(original ? original.split(",") : [])); }, [original]);
  const cambiado = [...marcadas].sort().join(",") !== original;
  const salario = l.formaPago === "SALARIO";
  const descontadas = l.faltas.length - marcadas.size;

  return (
    <section>
      <h3 style={{ fontSize: 14, fontWeight: 700, color: "var(--color-dark-brown)", marginBottom: 4 }}>
        Faltas {l.faltas.length > 0 && <span style={{ ...sub, fontWeight: 400 }}>· {l.faltas.length} día{l.faltas.length === 1 ? "" : "s"} laboral{l.faltas.length === 1 ? "" : "es"} sin jornada</span>}
      </h3>
      {l.inicioLabores && (
        <p style={{ ...sub, marginBottom: 8 }}>Empezó a trabajar el {diaSemana(l.inicioLabores)}: se cuenta desde ese día ({l.diasPeriodo} días del periodo).</p>
      )}
      {l.sinTurno && (
        <div style={{ ...cajaAviso, marginBottom: 8, display: "flex", gap: 8 }}>
          <AlertTriangle size={16} aria-hidden style={{ flexShrink: 0, marginTop: 1 }} />
          <span>Sin turno asignado: se tomó lunes a sábado como días laborales y 7 h diarias para las horas extra. Asígnale su turno en Trabajadores → Editar y recalcula.</span>
        </div>
      )}
      {l.faltas.length === 0 ? <p style={sub}>No faltó ningún día laboral del periodo.</p> : (
        <>
          <p style={{ ...sub, marginBottom: 8 }}>
            {salario
              ? "Las faltas se descuentan del salario. Marca las justificadas (incapacidad, permiso remunerado, vacaciones) para pagarlas."
              : "Informativo: por día u hora solo se paga lo trabajado."}
          </p>
          <div style={{ display: "flex", flexWrap: "wrap", gap: 6 }}>
            {l.faltas.map((f) => {
              const j = marcadas.has(f.fecha);
              return (
                <label key={f.fecha} style={{
                  display: "inline-flex", alignItems: "center", gap: 6, padding: "6px 10px", borderRadius: 20, fontSize: 12, fontWeight: 600,
                  cursor: borrador && salario ? "pointer" : "default",
                  border: `1px solid ${j ? "rgba(26,107,60,0.35)" : "rgba(183,121,31,0.35)"}`,
                  backgroundColor: j ? "rgba(26,107,60,0.06)" : "rgba(183,121,31,0.06)", color: j ? "#1A6B3C" : "#92400E",
                }}>
                  {borrador && salario && (
                    <input type="checkbox" checked={j} disabled={ocupado} aria-label={`Justificar falta del ${diaSemana(f.fecha)}`}
                      onChange={() => setMarcadas((xs) => { const n = new Set(xs); if (n.has(f.fecha)) n.delete(f.fecha); else n.add(f.fecha); return n; })} />
                  )}
                  {diaSemana(f.fecha)} · {j ? "justificada" : "descontada"}
                </label>
              );
            })}
          </div>
          {salario && (
            <div style={{ display: "flex", alignItems: "center", gap: 10, marginTop: 10, flexWrap: "wrap" }}>
              <span style={sub}>{descontadas} descontada{descontadas === 1 ? "" : "s"} · se pagan {l.diasPagados} de {l.diasPeriodo} días</span>
              {borrador && cambiado && (
                <button style={{ ...btnPrimario, padding: "7px 12px", opacity: ocupado ? 0.6 : 1 }} disabled={ocupado} onClick={() => onGuardar([...marcadas])}>
                  Guardar y recalcular
                </button>
              )}
              {!borrador && <span style={sub}>Para cambiarlas, devuelve la nómina a borrador.</span>}
            </div>
          )}
        </>
      )}
    </section>
  );
}
