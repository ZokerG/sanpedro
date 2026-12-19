/** Marca de la empresa (pública): nombre, colores y logo. Se aplica como variables CSS en todo el panel. */
export interface Marca {
  nombreComercial: string;
  colorPrimario: string;
  colorBarra: string;
  logoVersion: number | null;
}

export const MARCA_INICIAL: Marca = {
  nombreComercial: "Alpha Digital",
  colorPrimario: "#C0392B",
  colorBarra: "#2D1B0E",
  logoVersion: null,
};

export const CLAVE_MARCA = "marca";
const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api";

export function urlLogo(version: number | null | undefined) {
  return version ? `${API_BASE}/configuracion/marca/logo?v=${version}` : null;
}

export function esHex(v: string) {
  return /^#[0-9A-Fa-f]{6}$/.test(v);
}

function rgb(hex: string): [number, number, number] {
  const n = parseInt(hex.slice(1), 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

/** Luminancia relativa (WCAG). */
export function luminancia(hex: string) {
  const [r, g, b] = rgb(hex).map((c) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** Contraste WCAG entre dos colores (1 a 21). */
export function contraste(a: string, b: string) {
  const [x, y] = [luminancia(a), luminancia(b)].sort((m, n) => n - m);
  return (x + 0.05) / (y + 0.05);
}

/** Mezcla el color hacia negro (factor 0..1). */
export function oscurecer(hex: string, factor: number) {
  return "#" + rgb(hex).map((c) => Math.round(c * (1 - factor)).toString(16).padStart(2, "0")).join("");
}

/** Texto de la barra: blanco u oscuro, el que más contraste tenga con el fondo. "r,g,b" para usar en rgba(). */
export function textoBarra(colorBarra: string) {
  return contraste(colorBarra, "#FFFFFF") >= contraste(colorBarra, "#1A0F06") ? "255,255,255" : "26,15,6";
}

export function iniciales(nombre: string) {
  const p = nombre.trim().split(/\s+/).filter(Boolean);
  return ((p[0]?.[0] ?? "") + (p[1]?.[0] ?? p[0]?.[1] ?? "")).toUpperCase() || "AD";
}

/** Variables CSS que dependen de la marca. */
export function variables(m: Marca): Record<string, string> {
  const barra = esHex(m.colorBarra) ? m.colorBarra : MARCA_INICIAL.colorBarra;
  return {
    "--color-primary": esHex(m.colorPrimario) ? m.colorPrimario : MARCA_INICIAL.colorPrimario,
    "--color-sidebar": barra,
    "--color-sidebar-fin": oscurecer(barra, 0.42),
    "--sidebar-fg": textoBarra(barra),
  };
}

export function aplicarMarca(m: Marca) {
  const raiz = document.documentElement;
  for (const [k, v] of Object.entries(variables(m))) raiz.style.setProperty(k, v);
}

/**
 * Script que corre antes de pintar (en <head>): aplica los colores guardados para que no parpadeen los anteriores.
 * Autocontenido: no puede importar nada.
 */
export const SCRIPT_MARCA_TEMPRANA = `(function(){try{var m=JSON.parse(localStorage.getItem("${CLAVE_MARCA}")||"null");if(!m)return;
var h=/^#[0-9A-Fa-f]{6}$/,r=document.documentElement.style;
function l(x){var n=parseInt(x.slice(1),16);return[(n>>16)&255,(n>>8)&255,n&255].map(function(c){c/=255;return c<=.03928?c/12.92:Math.pow((c+.055)/1.055,2.4)})}
function L(x){var c=l(x);return .2126*c[0]+.7152*c[1]+.0722*c[2]}
function k(a,b){var x=L(a),y=L(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05)}
if(h.test(m.colorPrimario))r.setProperty("--color-primary",m.colorPrimario);
if(h.test(m.colorBarra)){var n=parseInt(m.colorBarra.slice(1),16),f=.58;
r.setProperty("--color-sidebar",m.colorBarra);
r.setProperty("--color-sidebar-fin","#"+[(n>>16)&255,(n>>8)&255,n&255].map(function(c){return Math.round(c*f).toString(16).padStart(2,"0")}).join(""));
r.setProperty("--sidebar-fg",k(m.colorBarra,"#FFFFFF")>=k(m.colorBarra,"#1A0F06")?"255,255,255":"26,15,6");}
}catch(e){}})();`;
