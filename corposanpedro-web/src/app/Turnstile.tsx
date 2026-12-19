"use client";

import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

// Cloudflare Turnstile (captcha) del login. Solo se muestra si hay NEXT_PUBLIC_TURNSTILE_SITE_KEY.
export const TURNSTILE_SITE_KEY = process.env.NEXT_PUBLIC_TURNSTILE_SITE_KEY || "";

const SCRIPT = "https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit";

interface TurnstileApi {
  render: (el: HTMLElement, opciones: Record<string, unknown>) => string;
  reset: (id?: string) => void;
  remove: (id?: string) => void;
}
declare global {
  interface Window { turnstile?: TurnstileApi }
}

let cargando: Promise<void> | null = null;
function cargarScript(): Promise<void> {
  if (window.turnstile) return Promise.resolve();
  if (!cargando) {
    cargando = new Promise((ok, falla) => {
      const s = document.createElement("script");
      s.src = SCRIPT;
      s.async = true;
      s.onload = () => ok();
      s.onerror = () => { cargando = null; falla(new Error("No se pudo cargar la verificación de seguridad")); };
      document.head.appendChild(s);
    });
  }
  return cargando;
}

export interface TurnstileRef { reiniciar: () => void }

/** Widget de Turnstile. Entrega el token con onToken (null cuando vence o falla). Los tokens son de un solo uso. */
export const Turnstile = forwardRef<TurnstileRef, { onToken: (token: string | null) => void }>(
  function Turnstile({ onToken }, ref) {
    const contenedor = useRef<HTMLDivElement>(null);
    const widget = useRef<string | null>(null);
    const avisar = useRef(onToken);
    avisar.current = onToken;

    useImperativeHandle(ref, () => ({
      reiniciar: () => {
        avisar.current(null);
        if (widget.current && window.turnstile) window.turnstile.reset(widget.current);
      },
    }));

    useEffect(() => {
      if (!TURNSTILE_SITE_KEY) return;
      let vivo = true;
      cargarScript()
        .then(() => {
          if (!vivo || !contenedor.current || !window.turnstile) return;
          widget.current = window.turnstile.render(contenedor.current, {
            sitekey: TURNSTILE_SITE_KEY,
            language: "es",
            theme: "light",
            callback: (t: string) => avisar.current(t),
            "expired-callback": () => avisar.current(null),
            "error-callback": () => avisar.current(null),
          });
        })
        .catch(() => avisar.current(null));
      return () => {
        vivo = false;
        if (widget.current && window.turnstile) window.turnstile.remove(widget.current);
        widget.current = null;
      };
    }, []);

    if (!TURNSTILE_SITE_KEY) return null;
    return <div ref={contenedor} style={{ display: "flex", justifyContent: "center", minHeight: 65, marginBottom: 16 }} />;
  },
);
