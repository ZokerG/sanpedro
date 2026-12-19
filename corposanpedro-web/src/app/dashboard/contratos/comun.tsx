import { X } from "lucide-react";
import type { EtapaContrato, TipoDocumentoContrato } from "@/lib/api";

/** Etapas del flujo normal, en orden (sin Cancelado). */
export const FLUJO: EtapaContrato[] = ["SOLICITUD", "COTIZACION", "EN_EJECUCION", "FINALIZADO", "FACTURADO"];

export const ETAPA: Record<EtapaContrato, { label: string; color: string }> = {
  SOLICITUD: { label: "Solicitud", color: "#64748B" },
  COTIZACION: { label: "Cotización", color: "#B7791F" },
  EN_EJECUCION: { label: "En ejecución", color: "#1E6FD9" },
  FINALIZADO: { label: "Finalizado", color: "#1A6B3C" },
  FACTURADO: { label: "Facturado", color: "#5C3D1E" },
  CANCELADO: { label: "Cancelado", color: "#C0392B" },
};

export const DOCUMENTO: Record<TipoDocumentoContrato, string> = {
  SOLICITUD: "Solicitud del servicio",
  COTIZACION: "Cotización",
  ORDEN_COMPRA: "Orden de compra",
  ACTA_FINALIZACION: "Acta de finalización",
  FACTURA: "Factura",
  OTRO: "Otro documento",
};

/** Ayuda para cada documento al avanzar de etapa. */
export const AYUDA_AVANCE: Partial<Record<TipoDocumentoContrato, string>> = {
  COTIZACION: "La cotización enviada al cliente.",
  ORDEN_COMPRA: "La orden de compra con la que el cliente acepta la cotización. Su número identificará el servicio y debe citarse en remisiones y facturas.",
  ACTA_FINALIZACION: "El documento que certifica que el servicio terminó.",
  FACTURA: "La factura del servicio. Indica su número.",
};

export function EtapaBadge({ etapa }: { etapa: EtapaContrato }) {
  const { label, color } = ETAPA[etapa];
  return (
    <span style={{
      display: "inline-block", padding: "3px 10px", borderRadius: 20, fontSize: 11, fontWeight: 700,
      color, backgroundColor: `${color}1A`, whiteSpace: "nowrap",
    }}>
      {label}
    </span>
  );
}

export function fechaCorta(iso: string | null): string {
  if (!iso) return "—";
  const d = iso.length === 10 ? new Date(`${iso}T00:00:00`) : new Date(iso);
  return d.toLocaleDateString("es-CO", { day: "numeric", month: "short", year: "numeric" });
}

export function fechaHora(iso: string): string {
  return new Date(iso).toLocaleString("es-CO", {
    day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit",
  });
}

export function tamano(bytes: number | null): string {
  if (!bytes) return "";
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

export const ACEPTA_ARCHIVOS = ".pdf,.jpg,.jpeg,.png,.webp,.doc,.docx,.xls,.xlsx";
export const MAX_BYTES = 10 * 1024 * 1024;

/** Valida tamaño antes de subir; devuelve el mensaje de error o null. */
export function validarArchivo(archivo: File | null): string | null {
  if (!archivo) return "Adjunta el documento.";
  if (archivo.size > MAX_BYTES) return "El archivo supera 10 MB.";
  return null;
}

export function Modal({
  title, subtitle, onClose, children, maxWidth = 520,
}: { title: string; subtitle?: string; onClose: () => void; children: React.ReactNode; maxWidth?: number }) {
  return (
    <div
      style={{ position: "fixed", inset: 0, zIndex: 50, display: "flex", alignItems: "center", justifyContent: "center", padding: 16, backgroundColor: "rgba(0,0,0,0.5)" }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div style={{ backgroundColor: "#FFF", borderRadius: 20, width: "100%", maxWidth, maxHeight: "90vh", overflow: "auto", boxShadow: "0 20px 60px rgba(0,0,0,0.15)" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "18px 22px", borderBottom: "1px solid var(--color-beige)", position: "sticky", top: 0, backgroundColor: "#FFF" }}>
          <div>
            <h2 style={{ fontSize: 17, fontWeight: 700, color: "var(--color-dark-brown)" }}>{title}</h2>
            {subtitle && <p style={{ fontSize: 12, color: "var(--color-gray)" }}>{subtitle}</p>}
          </div>
          <button onClick={onClose} style={{ padding: 8, borderRadius: 10, border: "none", cursor: "pointer", backgroundColor: "transparent" }}>
            <X size={20} style={{ color: "var(--color-gray)" }} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export const card: React.CSSProperties = { backgroundColor: "#FFF", borderRadius: 16, border: "1px solid var(--color-beige)" };

export const labelStyle: React.CSSProperties = { display: "block", fontSize: 12, fontWeight: 600, color: "var(--color-gray)", marginBottom: 5 };

export const inputStyle: React.CSSProperties = {
  width: "100%", padding: "9px 12px", borderRadius: 10, border: "1px solid var(--color-beige)", fontSize: 13,
  outline: "none", color: "var(--color-dark-brown)", backgroundColor: "#FDFAF5", boxSizing: "border-box",
};

export const primaryButton: React.CSSProperties = {
  display: "flex", alignItems: "center", gap: 6, padding: "9px 16px", borderRadius: 12, border: "none",
  cursor: "pointer", fontWeight: 600, fontSize: 13, backgroundColor: "var(--color-primary)", color: "#FFF",
};

export const secondaryButton: React.CSSProperties = {
  display: "flex", alignItems: "center", gap: 6, padding: "9px 14px", borderRadius: 12,
  border: "1px solid var(--color-beige)", cursor: "pointer", fontWeight: 600, fontSize: 13,
  backgroundColor: "#FFF", color: "var(--color-dark-brown)",
};

export const errorBox: React.CSSProperties = {
  padding: 12, borderRadius: 10, marginBottom: 12, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13,
};

export const thStyle: React.CSSProperties = {
  padding: "10px 16px", textAlign: "left", fontSize: 11, fontWeight: 700, color: "var(--color-gray)",
  textTransform: "uppercase", letterSpacing: 0.5, whiteSpace: "nowrap",
};

export const tdStyle: React.CSSProperties = { padding: "11px 16px", fontSize: 13, color: "var(--color-dark-brown)", verticalAlign: "top" };

export const subText: React.CSSProperties = { fontSize: 11, color: "var(--color-gray)" };
