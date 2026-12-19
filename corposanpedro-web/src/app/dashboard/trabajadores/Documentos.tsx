"use client";

import { useEffect, useRef, useState } from "react";
import { Check, ExternalLink, FileText, Upload, X } from "lucide-react";
import {
  fetchDocumentosPersonal, subirDocumentoPersonal, revisarDocumentoPersonal, TIPOS_DOCUMENTO_PERSONAL,
  type DocumentoPersonalDTO, type TipoDocumentoPersonal,
} from "@/lib/api";
import s from "../_componentes/ui.module.css";
import { cx, mensaje } from "../_componentes/ui";

const ESTADO: Record<DocumentoPersonalDTO["estado"], { texto: string; clase: string }> = {
  PENDIENTE: { texto: "Por revisar", clase: s.badgeWarn },
  VERIFICADO: { texto: "Verificado", clase: s.badgeOk },
  RECHAZADO: { texto: "Rechazado", clase: s.badgeDanger },
};

const ACEPTA = ".pdf,.jpg,.jpeg,.png,.webp";
const MAX_MB = 10;

/** Documentos del trabajador: obligatorios (cuentan para "documentos completos") y de soporte (EPS, ARL, exámenes…). */
export function DocumentosTrabajador({ personalId }: { personalId: number }) {
  const [docs, setDocs] = useState<DocumentoPersonalDTO[] | null>(null);
  const [error, setError] = useState("");
  const [ocupado, setOcupado] = useState<TipoDocumentoPersonal | null>(null);
  const [rechazando, setRechazando] = useState<number | null>(null);
  const [nota, setNota] = useState("");
  const entrada = useRef<HTMLInputElement>(null);
  const tipoSubida = useRef<TipoDocumentoPersonal | null>(null);

  useEffect(() => {
    setDocs(null);
    fetchDocumentosPersonal(personalId).then(setDocs).catch((e) => { setDocs([]); setError(mensaje(e, "No se pudieron cargar los documentos.")); });
  }, [personalId]);

  const reemplazar = (d: DocumentoPersonalDTO) => setDocs((xs) => [...(xs ?? []).filter((x) => x.tipoDocumentoRequerido !== d.tipoDocumentoRequerido), d]);

  function elegir(tipo: TipoDocumentoPersonal) {
    tipoSubida.current = tipo;
    entrada.current?.click();
  }

  async function subir(archivo: File | undefined) {
    const tipo = tipoSubida.current;
    if (entrada.current) entrada.current.value = "";
    if (!archivo || !tipo) return;
    if (archivo.size > MAX_MB * 1024 * 1024) { setError(`El archivo supera ${MAX_MB} MB.`); return; }
    setError("");
    setOcupado(tipo);
    try {
      reemplazar(await subirDocumentoPersonal(personalId, tipo, archivo));
    } catch (e) {
      setError(mensaje(e, "No se pudo subir el documento."));
    } finally {
      setOcupado(null);
    }
  }

  async function revisar(d: DocumentoPersonalDTO, estado: "VERIFICADO" | "RECHAZADO") {
    setError("");
    setOcupado(d.tipoDocumentoRequerido);
    try {
      reemplazar(await revisarDocumentoPersonal(d.id, estado, estado === "RECHAZADO" ? nota.trim() || undefined : undefined));
      setRechazando(null);
      setNota("");
    } catch (e) {
      setError(mensaje(e, "No se pudo actualizar el documento."));
    } finally {
      setOcupado(null);
    }
  }

  const porTipo = new Map((docs ?? []).map((d) => [d.tipoDocumentoRequerido, d]));
  const grupos: [string, typeof TIPOS_DOCUMENTO_PERSONAL][] = [
    ["Obligatorios", TIPOS_DOCUMENTO_PERSONAL.filter((t) => t.obligatorio)],
    ["Soporte", TIPOS_DOCUMENTO_PERSONAL.filter((t) => !t.obligatorio)],
  ];

  return (
    <section>
      <h3 style={{ display: "flex", alignItems: "center", gap: 6, fontSize: 12, fontWeight: 700, color: "var(--muted)", textTransform: "uppercase", letterSpacing: 0.5, marginBottom: 10 }}>
        <FileText size={14} aria-hidden /> Documentos
      </h3>
      <input ref={entrada} type="file" accept={ACEPTA} hidden onChange={(e) => subir(e.target.files?.[0])} />
      {error && <div role="alert" style={{ fontSize: 13, color: "var(--danger-fg)", background: "var(--danger-bg)", padding: "8px 10px", borderRadius: 8, marginBottom: 10 }}>{error}</div>}
      {docs === null ? <p className={s.listSub}>Cargando…</p> : grupos.map(([titulo, tipos]) => (
        <div key={titulo} style={{ marginBottom: 12 }}>
          <div style={{ fontSize: 12, color: "var(--muted)", marginBottom: 4 }}>{titulo}</div>
          {tipos.map((t) => {
            const d = porTipo.get(t.valor);
            const trabajando = ocupado === t.valor;
            return (
              <div key={t.valor} style={{ padding: "8px 0", borderBottom: "1px solid var(--color-beige)" }}>
                <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
                  <div style={{ flex: "1 1 160px", minWidth: 0 }}>
                    <div style={{ fontSize: 14 }}>{t.texto}</div>
                    {d ? (
                      d.presignedUrl
                        ? <a className={s.btnLink} href={d.presignedUrl} target="_blank" rel="noopener noreferrer" style={{ fontWeight: 400, maxWidth: "100%" }}>
                            <span style={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{d.nombreOriginalArchivo ?? "Ver archivo"}</span>
                            <ExternalLink size={12} aria-hidden />
                          </a>
                        : <div className={s.listSub}>{d.nombreOriginalArchivo}</div>
                    ) : <div className={s.listSub}>Sin cargar</div>}
                    {d?.estado === "RECHAZADO" && d.notaRevision && <div className={s.listSub} style={{ color: "var(--danger-fg)" }}>{d.notaRevision}</div>}
                  </div>
                  {d && <span className={cx(s.badge, ESTADO[d.estado].clase)}>{ESTADO[d.estado].texto}</span>}
                  <div style={{ display: "flex", gap: 4 }}>
                    {d && d.estado !== "VERIFICADO" && (
                      <button type="button" className={s.iconBtn} disabled={trabajando} onClick={() => revisar(d, "VERIFICADO")} aria-label={`Verificar ${t.texto}`} title="Verificar">
                        <Check size={15} aria-hidden />
                      </button>
                    )}
                    {d && d.estado !== "RECHAZADO" && (
                      <button type="button" className={cx(s.iconBtn, s.iconBtnDanger)} disabled={trabajando} onClick={() => { setRechazando(d.id); setNota(""); }} aria-label={`Rechazar ${t.texto}`} title="Rechazar">
                        <X size={15} aria-hidden />
                      </button>
                    )}
                    <button type="button" className={cx(s.btn, s.btnSm)} disabled={trabajando} onClick={() => elegir(t.valor)}>
                      <Upload size={14} aria-hidden /> {trabajando ? "Subiendo…" : d ? "Reemplazar" : "Subir"}
                    </button>
                  </div>
                </div>
                {d && rechazando === d.id && (
                  <form onSubmit={(e) => { e.preventDefault(); revisar(d, "RECHAZADO"); }} style={{ display: "flex", gap: 6, marginTop: 8 }}>
                    <input autoFocus value={nota} onChange={(e) => setNota(e.target.value)} placeholder="Motivo (ej.: ilegible, vencido)" aria-label={`Motivo del rechazo de ${t.texto}`}
                      maxLength={250} style={{ flex: 1, height: 34, padding: "0 10px", borderRadius: 8, border: "1px solid var(--color-beige)", fontSize: 13 }} />
                    <button type="submit" className={cx(s.btn, s.btnSm, s.btnDanger)} disabled={trabajando}>Rechazar</button>
                    <button type="button" className={cx(s.btn, s.btnSm)} onClick={() => setRechazando(null)}>Cancelar</button>
                  </form>
                )}
              </div>
            );
          })}
        </div>
      ))}
      <p className={s.listSub}>PDF o imagen de hasta {MAX_MB} MB. Subir de nuevo reemplaza el archivo anterior.</p>
    </section>
  );
}
