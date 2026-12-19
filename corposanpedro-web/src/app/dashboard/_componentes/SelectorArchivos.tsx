"use client";

import { useId, useState, type DragEvent } from "react";
import { FileText, Image as ImageIcon, Upload, X } from "lucide-react";

function tamanoLegible(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

/** ¿El archivo cumple el "accept" (".pdf,image/*,.docx")? Sin accept, todo vale. */
function aceptado(f: File, accept?: string) {
  if (!accept) return true;
  const nombre = f.name.toLowerCase();
  const tipo = (f.type || "").toLowerCase();
  return accept.split(",").map((a) => a.trim().toLowerCase()).some((a) =>
    a.startsWith(".") ? nombre.endsWith(a) : a.endsWith("/*") ? tipo.startsWith(a.slice(0, -1)) : tipo === a);
}

/**
 * Selector de archivos con el estilo del panel: zona punteada (clic o arrastrar) y lista de archivos elegidos.
 * Controlado: el padre guarda los File[]; con multiple=false se guarda como lista de 0 o 1 elemento.
 */
export function SelectorArchivos({
  archivos, onChange, accept, multiple = false, required = false, ayuda, id,
}: {
  archivos: File[];
  onChange: (archivos: File[]) => void;
  accept?: string;
  multiple?: boolean;
  required?: boolean;
  /** Texto pequeño bajo el botón, p. ej. "PDF o imagen · máx. 10 MB". */
  ayuda?: string;
  /** Para enlazar un <label htmlFor> externo. */
  id?: string;
}) {
  const propio = useId();
  const inputId = id ?? propio;
  const [arrastrando, setArrastrando] = useState(false);
  const [enfocado, setEnfocado] = useState(false);
  const [rechazados, setRechazados] = useState(0);

  function agregar(nuevos: File[]) {
    const validos = nuevos.filter((f) => aceptado(f, accept));
    setRechazados(nuevos.length - validos.length);
    if (validos.length === 0) return;
    if (!multiple) return onChange([validos[0]]);
    const clave = (f: File) => `${f.name}|${f.size}`;
    const ya = new Set(archivos.map(clave));
    onChange([...archivos, ...validos.filter((f) => !ya.has(clave(f)))]);
  }

  function soltar(e: DragEvent) {
    e.preventDefault();
    setArrastrando(false);
    agregar(Array.from(e.dataTransfer.files ?? []));
  }

  const activo = arrastrando || enfocado;
  const vacio = archivos.length === 0;

  return (
    <div>
      <label
        htmlFor={inputId}
        onDragOver={(e) => { e.preventDefault(); setArrastrando(true); }}
        onDragLeave={() => setArrastrando(false)}
        onDrop={soltar}
        style={{
          position: "relative", display: "flex", alignItems: "center", gap: 12, padding: "12px 14px",
          borderRadius: 12, cursor: "pointer", transition: "border-color 150ms, background-color 150ms",
          border: `1.5px dashed ${activo ? "var(--color-primary)" : "var(--color-beige)"}`,
          backgroundColor: activo ? "rgba(192,57,43,0.04)" : "#FBFAF7",
          outline: enfocado ? "2px solid rgba(192,57,43,0.35)" : "none", outlineOffset: 2,
        }}
      >
        <span aria-hidden style={{
          width: 36, height: 36, flexShrink: 0, borderRadius: 10, display: "flex", alignItems: "center", justifyContent: "center",
          backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)",
        }}>
          <Upload size={17} />
        </span>
        <span style={{ minWidth: 0 }}>
          <span style={{ display: "block", fontSize: 14, fontWeight: 600, color: "var(--color-dark-brown)" }}>
            {vacio ? (multiple ? "Elegir archivos" : "Elegir archivo") : multiple ? "Agregar más archivos" : "Cambiar archivo"}
            <span style={{ fontWeight: 400, color: "var(--color-gray)" }}> o arrástralos aquí</span>
          </span>
          {ayuda && <span style={{ display: "block", fontSize: 12, color: "var(--color-gray)", marginTop: 2 }}>{ayuda}</span>}
        </span>
        {/* Oculto a la vista pero enfocable y con validación nativa de "obligatorio" */}
        <input
          id={inputId}
          type="file"
          accept={accept}
          multiple={multiple}
          required={required && vacio}
          onFocus={() => setEnfocado(true)}
          onBlur={() => setEnfocado(false)}
          onChange={(e) => { agregar(Array.from(e.target.files ?? [])); e.target.value = ""; }}
          style={{ position: "absolute", inset: 0, width: "100%", height: "100%", opacity: 0, cursor: "pointer" }}
        />
      </label>

      {rechazados > 0 && (
        <p role="status" style={{ fontSize: 12, color: "var(--color-primary)", marginTop: 6 }}>
          {rechazados === 1 ? "Un archivo no tiene un formato permitido." : `${rechazados} archivos no tienen un formato permitido.`}
        </p>
      )}

      {!vacio && (
        <ul style={{ listStyle: "none", margin: "8px 0 0", padding: 0, display: "flex", flexDirection: "column", gap: 6 }}>
          {archivos.map((f, i) => {
            const Icono = f.type.startsWith("image/") ? ImageIcon : FileText;
            return (
              <li key={`${f.name}-${f.size}-${i}`} style={{
                display: "flex", alignItems: "center", gap: 10, padding: "8px 10px", borderRadius: 10,
                border: "1px solid var(--color-beige)", backgroundColor: "#FFF",
              }}>
                <Icono size={16} aria-hidden color="var(--color-gray)" style={{ flexShrink: 0 }} />
                <span title={f.name} style={{ flex: 1, minWidth: 0, fontSize: 13, color: "var(--color-dark-brown)", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
                  {f.name}
                </span>
                <span style={{ fontSize: 12, color: "var(--color-gray)", flexShrink: 0 }}>{tamanoLegible(f.size)}</span>
                <button
                  type="button"
                  onClick={() => onChange(archivos.filter((_, j) => j !== i))}
                  aria-label={`Quitar ${f.name}`}
                  title="Quitar"
                  style={{ width: 28, height: 28, flexShrink: 0, display: "flex", alignItems: "center", justifyContent: "center", border: "none", borderRadius: 8, background: "transparent", cursor: "pointer", color: "var(--color-gray)" }}
                >
                  <X size={15} />
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
