import { toast } from "sonner";

/**
 * Avisos animados para toda operación que cambia datos (POST/PUT/PATCH/DELETE): "Procesando…" si tarda,
 * y luego éxito o error en el mismo aviso. Las pantallas pueden dar un texto propio con {@link operacion}.
 */

const MOSTRAR_CARGANDO_TRAS_MS = 300;
const SIN_AVISO = [/^\/auth\//];

let silencio = 0;
let ultimoId: string | number | null = null;
let contador = 0;

function exitoPorDefecto(metodo: string) {
  return metodo === "DELETE" ? "Eliminado" : "Cambios guardados";
}

/** Envuelve una petición del cliente API. Solo actúa en métodos que cambian datos. */
export function seguir<T>(metodo: string, path: string, peticion: Promise<T>): Promise<T> {
  const m = metodo.toUpperCase();
  if (m === "GET" || silencio > 0 || typeof window === "undefined" || SIN_AVISO.some((r) => r.test(path))) return peticion;
  const id = `op-${++contador}`;
  ultimoId = id;
  let mostrado = false;
  const t = setTimeout(() => { mostrado = true; toast.loading("Procesando…", { id }); }, MOSTRAR_CARGANDO_TRAS_MS);
  peticion.then(
    () => { clearTimeout(t); toast.success(exitoPorDefecto(m), { id }); },
    (e) => {
      clearTimeout(t);
      const msg = e instanceof Error && e.message ? e.message : "No se pudo completar la operación";
      if (msg === "Sesión expirada") { if (mostrado) toast.dismiss(id); return; }
      toast.error(msg, { id });
    },
  );
  return peticion;
}

/**
 * Operación con textos propios: `operacion(() => enviarItinerarios(lunes), { cargando: "Enviando…", exito: (r) => ... })`.
 * Las peticiones que haga por dentro no muestran el aviso genérico.
 */
export function operacion<T>(
  hacer: () => Promise<T>,
  textos: { cargando: string; exito: string | ((r: T) => string); error?: string },
): Promise<T> {
  silencio++;
  let p: Promise<T>;
  try { p = hacer(); } finally { silencio--; }
  const id = `op-${++contador}`;
  ultimoId = id;
  toast.loading(textos.cargando, { id });
  p.then(
    (r) => toast.success(typeof textos.exito === "function" ? textos.exito(r) : textos.exito, { id }),
    (e) => toast.error(e instanceof Error && e.message ? e.message : textos.error ?? "No se pudo completar la operación", { id }),
  );
  return p;
}

/** Reemplaza el aviso genérico de la última operación por un texto más claro ("Planta creada"). */
export function confirmar(texto: string) {
  toast.success(texto, ultimoId ? { id: ultimoId } : undefined);
}
