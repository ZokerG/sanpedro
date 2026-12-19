"use client";

import { useEffect, useState, type FormEvent } from "react";
import { AlertTriangle, ImageUp, Trash2 } from "lucide-react";
import { fetchEmpresa, guardarEmpresa, quitarLogoEmpresa, subirLogoEmpresa, type EmpresaDTO, type EmpresaRequest } from "@/lib/api";
import { contraste, esHex, oscurecer, textoBarra, type Marca } from "@/lib/marca";
import { useMarca } from "../../MarcaProvider";
import { LogoMarca } from "../_componentes/LogoMarca";
import { card, errorBox, inputStyle, labelStyle, primaryButton, secondaryButton, subText } from "../contratos/comun";

const VACIO: EmpresaRequest = {
  razonSocial: "", nit: "", nombreComercial: "", direccion: "", ciudad: "", telefono: "", correo: "", sitioWeb: "",
  representanteNombre: "", representanteTipoDocumento: "CC", representanteDocumento: "", representanteCargo: "",
  colorPrimario: "#C0392B", colorBarra: "#2D1B0E",
};

const TIPOS_DOC = [["CC", "Cédula de ciudadanía"], ["CE", "Cédula de extranjería"], ["PA", "Pasaporte"], ["PPT", "PPT"]];

function formulario(e: EmpresaDTO): EmpresaRequest {
  const f = { ...VACIO };
  for (const k of Object.keys(VACIO) as (keyof EmpresaRequest)[]) {
    const v = e[k];
    if (v != null) (f[k] as string) = String(v);
  }
  return f;
}

export function Empresa({ editable }: { editable: boolean }) {
  const { actualizar: aplicarMarca } = useMarca();
  const [datos, setDatos] = useState<EmpresaDTO | null>(null);
  const [f, setF] = useState<EmpresaRequest>(VACIO);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);
  const [subiendo, setSubiendo] = useState(false);

  useEffect(() => {
    fetchEmpresa().then((e) => { setDatos(e); setF(formulario(e)); }).catch((e) => setError(e instanceof Error ? e.message : "No se pudo cargar la configuración"));
  }, []);

  function publicar(e: EmpresaDTO) {
    setDatos(e);
    setF(formulario(e));
    aplicarMarca({ nombreComercial: e.nombreComercial, colorPrimario: e.colorPrimario, colorBarra: e.colorBarra, logoVersion: e.logoVersion });
  }

  const set = (k: keyof EmpresaRequest) => (ev: { target: { value: string } }) => { setF({ ...f, [k]: ev.target.value }); setOk(null); };

  async function guardar(ev: FormEvent) {
    ev.preventDefault();
    if (!f.razonSocial.trim()) return setError("La razón social es obligatoria.");
    if (!f.nit?.trim()) return setError("El NIT es obligatorio.");
    if (!esHex(f.colorPrimario) || !esHex(f.colorBarra)) return setError("Los colores deben tener el formato #RRGGBB.");
    setGuardando(true);
    setError(null);
    try {
      publicar(await guardarEmpresa(f));
      setOk("Cambios guardados. La marca ya se aplicó en el panel.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo guardar");
    } finally {
      setGuardando(false);
    }
  }

  async function logo(archivo: File | null) {
    if (!archivo) return;
    setSubiendo(true);
    setError(null);
    try {
      publicar(await subirLogoEmpresa(archivo));
      setOk("Logo actualizado.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo subir el logo");
    } finally {
      setSubiendo(false);
    }
  }

  async function quitarLogo() {
    setSubiendo(true);
    try {
      publicar(await quitarLogoEmpresa());
      setOk("Logo quitado; se muestran las iniciales.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo quitar el logo");
    } finally {
      setSubiendo(false);
    }
  }

  if (!datos) {
    return <div style={{ ...card, padding: 24, color: "var(--color-gray)", fontSize: 13 }}>{error ?? "Cargando…"}</div>;
  }

  const vista: Marca = {
    nombreComercial: f.nombreComercial.trim() || f.razonSocial.trim() || "Empresa",
    colorPrimario: esHex(f.colorPrimario) ? f.colorPrimario : datos.colorPrimario,
    colorBarra: esHex(f.colorBarra) ? f.colorBarra : datos.colorBarra,
    logoVersion: datos.logoVersion,
  };
  const contrastePrimario = contraste(vista.colorPrimario, "#FFFFFF");
  const fg = textoBarra(vista.colorBarra);
  const contrasteBarra = contraste(vista.colorBarra, fg === "255,255,255" ? "#FFFFFF" : "#1A0F06");
  const campo = (k: keyof EmpresaRequest, etiqueta: string, extra: React.InputHTMLAttributes<HTMLInputElement> = {}) => (
    <div style={{ minWidth: 0 }}>
      <label htmlFor={`emp-${k}`} style={labelStyle}>{etiqueta}</label>
      <input id={`emp-${k}`} value={(f[k] as string) ?? ""} onChange={set(k)} disabled={!editable} style={inputStyle} {...extra} />
    </div>
  );
  const rejilla: React.CSSProperties = { display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: 14 };
  const seccion: React.CSSProperties = { ...card, padding: 20, display: "flex", flexDirection: "column", gap: 14 };
  const titulo: React.CSSProperties = { fontSize: 13, fontWeight: 700, color: "var(--color-dark-brown)", textTransform: "uppercase", letterSpacing: 0.5 };

  return (
    <form onSubmit={guardar} style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <fieldset disabled={!editable} style={{ border: "none", padding: 0, margin: 0, display: "flex", flexDirection: "column", gap: 16 }}>
        <section style={seccion} aria-labelledby="sec-empresa">
          <h2 id="sec-empresa" style={titulo}>Empresa</h2>
          <div style={rejilla}>
            {campo("razonSocial", "Razón social *", { required: true, maxLength: 200 })}
            {campo("nit", "NIT * (con dígito de verificación)", { required: true, maxLength: 30, placeholder: "900589418-8" })}
            {campo("nombreComercial", "Nombre comercial (se muestra en el panel)", { maxLength: 100, placeholder: "Si se deja vacío, la razón social" })}
          </div>
          <div style={rejilla}>
            {campo("direccion", "Dirección", { maxLength: 200 })}
            {campo("ciudad", "Ciudad", { maxLength: 100 })}
            {campo("telefono", "Teléfono", { maxLength: 50, inputMode: "tel" })}
          </div>
          <div style={rejilla}>
            {campo("correo", "Correo", { maxLength: 150, type: "email" })}
            {campo("sitioWeb", "Sitio web", { maxLength: 200, placeholder: "https://" })}
          </div>
        </section>

        <section style={seccion} aria-labelledby="sec-rep">
          <h2 id="sec-rep" style={titulo}>Representante legal</h2>
          <div style={rejilla}>
            {campo("representanteNombre", "Nombre completo", { maxLength: 150 })}
            <div>
              <label htmlFor="emp-tipodoc" style={labelStyle}>Tipo de documento</label>
              <select id="emp-tipodoc" value={f.representanteTipoDocumento ?? "CC"} onChange={set("representanteTipoDocumento")} style={inputStyle}>
                {TIPOS_DOC.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
              </select>
            </div>
            {campo("representanteDocumento", "Número de documento", { maxLength: 30, inputMode: "numeric" })}
            {campo("representanteCargo", "Cargo", { maxLength: 100, placeholder: "Representante legal" })}
          </div>
        </section>

        <section style={seccion} aria-labelledby="sec-marca">
          <h2 id="sec-marca" style={titulo}>Marca</h2>
          <div style={{ display: "flex", gap: 20, flexWrap: "wrap", alignItems: "flex-start" }}>
            <div style={{ flex: "1 1 300px", display: "flex", flexDirection: "column", gap: 14, minWidth: 0 }}>
              <div>
                <span style={labelStyle}>Logo</span>
                <div style={{ display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
                  <LogoMarca marca={vista} tamano={64} radio={14} />
                  {editable && (
                    <>
                      <label style={{ ...secondaryButton, cursor: subiendo ? "wait" : "pointer", position: "relative" }}>
                        <ImageUp size={15} aria-hidden /> {subiendo ? "Subiendo…" : datos.logoVersion ? "Cambiar logo" : "Subir logo"}
                        <input type="file" accept=".png,.jpg,.jpeg,.webp" disabled={subiendo}
                          onChange={(e) => { logo(e.target.files?.[0] ?? null); e.target.value = ""; }}
                          style={{ position: "absolute", inset: 0, opacity: 0, cursor: "pointer" }} />
                      </label>
                      {datos.logoVersion && (
                        <button type="button" onClick={quitarLogo} disabled={subiendo} style={{ ...secondaryButton, color: "var(--color-primary)" }}>
                          <Trash2 size={15} aria-hidden /> Quitar
                        </button>
                      )}
                    </>
                  )}
                </div>
                <p style={{ ...subText, marginTop: 6 }}>PNG, JPG o WEBP · máx. 2 MB · idealmente cuadrado y con fondo transparente o blanco.</p>
              </div>

              {([["colorPrimario", "Color principal (botones y acentos)"], ["colorBarra", "Color de la barra lateral"]] as const).map(([k, etiqueta]) => (
                <div key={k}>
                  <label htmlFor={`emp-${k}`} style={labelStyle}>{etiqueta}</label>
                  <div style={{ display: "flex", gap: 10, alignItems: "center" }}>
                    <input type="color" aria-label={`${etiqueta}: selector`} value={esHex(f[k]) ? f[k] : "#000000"}
                      onChange={(e) => setF({ ...f, [k]: e.target.value.toUpperCase() })}
                      style={{ width: 48, height: 44, padding: 2, border: "1px solid var(--color-beige)", borderRadius: 10, background: "#FFF", cursor: "pointer" }} />
                    <input id={`emp-${k}`} value={f[k]} maxLength={7} onChange={set(k)} spellCheck={false}
                      style={{ ...inputStyle, maxWidth: 140, fontFamily: "ui-monospace, monospace", textTransform: "uppercase" }} />
                  </div>
                </div>
              ))}

              {(contrastePrimario < 4.5 || contrasteBarra < 4.5) && (
                <div role="status" style={{ display: "flex", gap: 8, padding: 10, borderRadius: 10, backgroundColor: "rgba(183,121,31,0.1)", color: "#8A5A12", fontSize: 12, lineHeight: 1.5 }}>
                  <AlertTriangle size={16} aria-hidden style={{ flexShrink: 0, marginTop: 1 }} />
                  <span>
                    {contrastePrimario < 4.5 && <>El color principal tiene poco contraste con el blanco ({contrastePrimario.toFixed(1)}:1); el texto de los botones puede leerse mal. </>}
                    {contrasteBarra < 4.5 && <>El texto de la barra tendrá poco contraste ({contrasteBarra.toFixed(1)}:1). </>}
                    Se recomienda al menos 4,5:1.
                  </span>
                </div>
              )}
            </div>

            {/* Vista previa en vivo */}
            <div style={{ flex: "0 1 300px", minWidth: 240 }} aria-label="Vista previa de la marca">
              <span style={labelStyle}>Vista previa</span>
              <div style={{ borderRadius: 14, overflow: "hidden", border: "1px solid var(--color-beige)", display: "flex", height: 190 }}>
                <div style={{
                  width: 150, padding: 12, display: "flex", flexDirection: "column", gap: 10,
                  background: `linear-gradient(180deg, ${vista.colorBarra} 0%, ${oscurecer(vista.colorBarra, 0.42)} 100%)`,
                }}>
                  <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
                    <LogoMarca marca={vista} tamano={28} radio={8} />
                    <span style={{ color: `rgb(${fg})`, fontSize: 12, fontWeight: 700, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{vista.nombreComercial}</span>
                  </div>
                  {["Resumen", "Contratos", "Finanzas"].map((t, i) => (
                    <div key={t} style={{ fontSize: 11, padding: "6px 8px", borderRadius: 8, color: i === 1 ? `rgb(${fg})` : `rgba(${fg},0.65)`, backgroundColor: i === 1 ? `rgba(${fg},0.12)` : "transparent", fontWeight: i === 1 ? 700 : 500 }}>{t}</div>
                  ))}
                </div>
                <div style={{ flex: 1, backgroundColor: "#F8F7F4", padding: 12, display: "flex", flexDirection: "column", gap: 10, justifyContent: "center", alignItems: "flex-start" }}>
                  <span style={{ fontSize: 12, fontWeight: 700, color: "var(--color-dark-brown)" }}>Contratos</span>
                  <span style={{ padding: "6px 12px", borderRadius: 10, backgroundColor: vista.colorPrimario, color: "#FFF", fontSize: 11, fontWeight: 700 }}>Botón</span>
                  <span style={{ fontSize: 11, color: vista.colorPrimario, fontWeight: 600 }}>Enlace o pestaña</span>
                </div>
              </div>
            </div>
          </div>
        </section>
      </fieldset>

      {error && <div role="alert" style={errorBox}>{error}</div>}
      {ok && <div role="status" style={{ padding: 12, borderRadius: 12, fontSize: 13, backgroundColor: "rgba(26,107,60,0.08)", color: "var(--color-green)" }}>{ok}</div>}
      {editable && (
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10 }}>
          <button type="button" onClick={() => { setF(formulario(datos)); setError(null); setOk(null); }} style={secondaryButton}>Descartar cambios</button>
          <button type="submit" disabled={guardando} style={{ ...primaryButton, opacity: guardando ? 0.6 : 1 }}>{guardando ? "Guardando…" : "Guardar cambios"}</button>
        </div>
      )}
    </form>
  );
}
