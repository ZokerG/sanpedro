"use client";

import { useEffect, useState } from "react";
import { Fingerprint, Check, Trash2 } from "lucide-react";
import { fetchHuellas, registrarHuella, quitarDelLector, type HuellasDTO } from "@/lib/api";
import s from "../_componentes/ui.module.css";
import { cx, mensaje } from "../_componentes/ui";

type Dedo = HuellasDTO["dedos"][number];

function fecha(iso: string | null) {
  return iso ? new Date(iso).toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" }) : "";
}

/**
 * Huellas del trabajador en el lector: se elige el dedo, se da "Registrar" y la persona pone ese dedo en el lector
 * cuando la pantalla lo pide (unos 10 s). La huella queda solo en el lector.
 */
export function HuellasTrabajador({ personalId }: { personalId: number }) {
  const [info, setInfo] = useState<HuellasDTO | null>(null);
  const [elegido, setElegido] = useState<Dedo | null>(null);
  const [capturando, setCapturando] = useState(false);
  const [quitando, setQuitando] = useState(false);
  const [confirmarQuitar, setConfirmarQuitar] = useState(false);
  const [error, setError] = useState("");
  const [ok, setOk] = useState("");

  useEffect(() => {
    setInfo(null);
    setElegido(null);
    setError("");
    setOk("");
    fetchHuellas(personalId).then(setInfo).catch((e) => setError(mensaje(e, "No se pudieron cargar las huellas.")));
  }, [personalId]);

  async function registrar() {
    if (!elegido) return;
    setError("");
    setOk("");
    setCapturando(true);
    try {
      setInfo(await registrarHuella(personalId, elegido.dedo));
      setOk(`${elegido.nombre} registrado.`);
      setElegido(null);
    } catch (e) {
      setError(mensaje(e, "No se pudo registrar la huella."));
    } finally {
      setCapturando(false);
    }
  }

  async function quitar() {
    setError("");
    setOk("");
    setQuitando(true);
    try {
      setInfo(await quitarDelLector(personalId));
      setOk("Se quitó del lector con todas sus huellas.");
      setConfirmarQuitar(false);
    } catch (e) {
      setError(mensaje(e, "No se pudo quitar del lector."));
    } finally {
      setQuitando(false);
    }
  }

  const registrados = info?.dedos.filter((d) => d.registrado) ?? [];
  const manos: [string, Dedo[]][] = info ? [["Mano derecha", info.dedos.slice(0, 5)], ["Mano izquierda", info.dedos.slice(5)]] : [];

  return (
    <section>
      <h3 style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 12, fontWeight: 700, color: "var(--muted)", textTransform: "uppercase", letterSpacing: 0.5, marginBottom: 10 }}>
        <Fingerprint size={14} aria-hidden /> Huellas {info?.lector ? <span style={{ fontWeight: 400, textTransform: "none" }}>· {info.lector}</span> : null}
      </h3>

      {error && <div role="alert" style={{ fontSize: 13, color: "var(--danger-fg)", background: "var(--danger-bg)", padding: "8px 10px", borderRadius: 8, marginBottom: 10 }}>{error}</div>}
      {ok && <div role="status" style={{ fontSize: 13, color: "var(--ok-fg, #1A6B3C)", background: "var(--ok-bg, #ECFDF3)", padding: "8px 10px", borderRadius: 8, marginBottom: 10 }}>{ok}</div>}

      {info === null ? <p className={s.listSub}>{error ? "" : "Cargando…"}</p> : (
        <>
          {!info.disponible && info.motivo && (
            <div style={{ fontSize: 13, color: "var(--warn-fg, #92400E)", background: "var(--warn-bg, #FFFBEB)", padding: "8px 10px", borderRadius: 8, marginBottom: 10 }}>
              {info.motivo}
            </div>
          )}

          {manos.map(([titulo, dedos]) => (
            <div key={titulo} style={{ marginBottom: 10 }}>
              <div style={{ fontSize: 12, color: "var(--muted)", marginBottom: 6 }}>{titulo}</div>
              <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }} role="radiogroup" aria-label={titulo}>
                {dedos.map((d) => {
                  const activo = elegido?.dedo === d.dedo;
                  return (
                    <button key={d.dedo} type="button" role="radio" aria-checked={activo}
                      disabled={!info.disponible || capturando}
                      onClick={() => { setElegido(activo ? null : d); setOk(""); setError(""); }}
                      title={d.registrado ? `Registrado el ${fecha(d.fecha)} · calidad ${d.calidad}` : "Sin registrar"}
                      className={cx(s.btn, s.btnSm)}
                      style={{
                        borderColor: activo ? "var(--color-primary)" : d.registrado ? "#86EFAC" : undefined,
                        background: activo ? "var(--color-primary)" : d.registrado ? "#F0FDF4" : undefined,
                        color: activo ? "white" : undefined,
                      }}>
                      {d.registrado && <Check size={13} aria-hidden />} {d.nombre.replace(/ (derecho|izquierdo)$/, "")}
                    </button>
                  );
                })}
              </div>
            </div>
          ))}

          {elegido && (
            <div style={{ border: "1px solid var(--color-beige)", borderRadius: 10, padding: 12, marginBottom: 10 }}>
              {capturando ? (
                <div role="status" aria-live="polite" style={{ display: "flex", gap: 10, alignItems: "center" }}>
                  <Fingerprint size={28} aria-hidden style={{ color: "var(--color-primary)" }} />
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>Pon el {elegido.nombre.toLowerCase()} en el lector</div>
                    <div className={s.listSub}>Apenas la pantalla lo pida: hay unos 10 segundos. Déjalo quieto hasta que termine.</div>
                  </div>
                </div>
              ) : (
                <div style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                  <div style={{ flex: "1 1 200px", fontSize: 14 }}>
                    {elegido.registrado ? <>Volver a registrar el <b>{elegido.nombre.toLowerCase()}</b> (reemplaza la huella anterior).</> : <>Registrar el <b>{elegido.nombre.toLowerCase()}</b>.</>}
                    <div className={s.listSub}>La persona debe estar frente al lector.</div>
                  </div>
                  <button type="button" className={cx(s.btn, s.btnSm)} onClick={() => setElegido(null)}>Cancelar</button>
                  <button type="button" className={cx(s.btn, s.btnSm, s.btnPrimary)} onClick={registrar}>
                    <Fingerprint size={14} aria-hidden /> Registrar
                  </button>
                </div>
              )}
            </div>
          )}

          <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
            <p className={s.listSub} style={{ flex: "1 1 200px", margin: 0 }}>
              {registrados.length ? `${registrados.length} dedo${registrados.length === 1 ? "" : "s"} registrado${registrados.length === 1 ? "" : "s"}. ` : "Sin huellas registradas. "}
              Conviene registrar al menos dos dedos, uno de cada mano. La huella queda solo en el lector.
            </p>
            {registrados.length > 0 && (confirmarQuitar ? (
              <span style={{ display: "inline-flex", gap: 6, alignItems: "center" }}>
                <span style={{ fontSize: 13 }}>¿Quitarlo del lector con todas sus huellas?</span>
                <button type="button" className={cx(s.btn, s.btnSm, s.btnDanger)} disabled={quitando} onClick={quitar}>{quitando ? "Quitando…" : "Sí, quitar"}</button>
                <button type="button" className={cx(s.btn, s.btnSm)} disabled={quitando} onClick={() => setConfirmarQuitar(false)}>Cancelar</button>
              </span>
            ) : (
              <button type="button" className={cx(s.btn, s.btnSm)} disabled={capturando} onClick={() => setConfirmarQuitar(true)}>
                <Trash2 size={14} aria-hidden /> Quitar del lector
              </button>
            ))}
          </div>
        </>
      )}
    </section>
  );
}
