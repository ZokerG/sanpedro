"use client";

import { useEffect, useRef, useState } from "react";
import "leaflet/dist/leaflet.css";
import type { Circle, Map as LMap, Marker } from "leaflet";
import { Crosshair, ExternalLink, MapPin, RotateCcw, Save } from "lucide-react";
import { actualizarPlanta, type PlantaDTO } from "@/lib/api";
import s from "../../_componentes/ui.module.css";
import { ErrorBox, cx, mensaje } from "../../_componentes/ui";

type Punto = [number, number];

/** Centro por defecto (Huila) cuando la planta aún no tiene ubicación. */
const CENTRO_INICIAL: Punto = [2.9273, -75.2819];

/** Acepta "2.9273, -75.2819" (como lo copia Google Maps) o separado por espacio o punto y coma. */
function leerCoordenadas(texto: string): Punto | null {
  const m = texto.trim().match(/^\(?\s*(-?\d{1,2}(?:\.\d+)?)\s*[,;\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*\)?$/);
  if (!m) return null;
  const lat = Number(m[1]);
  const lng = Number(m[2]);
  if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
  return [lat, lng];
}

const redondear = (p: Punto): Punto => [Number(p[0].toFixed(6)), Number(p[1].toFixed(6))];

export function Ubicacion({ planta, onGuardada }: { planta: PlantaDTO; onGuardada: () => Promise<void> }) {
  const guardado: Punto | null = planta.latitud != null && planta.longitud != null ? [planta.latitud, planta.longitud] : null;
  const [punto, setPunto] = useState<Punto | null>(guardado);
  const [radio, setRadio] = useState(planta.radioMetros || 150);
  const [centrar, setCentrar] = useState(0);
  const [pegado, setPegado] = useState("");
  const [pegadoError, setPegadoError] = useState<string | null>(null);
  const [geo, setGeo] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const cambiado =
    radio !== planta.radioMetros ||
    (punto == null) !== (guardado == null) ||
    (punto != null && guardado != null && (punto[0] !== guardado[0] || punto[1] !== guardado[1]));

  function moverA(p: Punto, recentrar: boolean) {
    setPunto(redondear(p));
    setError(null);
    if (recentrar) setCentrar((v) => v + 1);
  }

  function usarMiUbicacion() {
    if (!navigator.geolocation) return setError("Tu navegador no permite obtener la ubicación.");
    setGeo(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => { moverA([pos.coords.latitude, pos.coords.longitude], true); setGeo(false); },
      () => { setError("No se pudo obtener tu ubicación. Revisa los permisos del navegador."); setGeo(false); },
      { enableHighAccuracy: true, timeout: 15000 },
    );
  }

  function aplicarPegado() {
    const p = leerCoordenadas(pegado);
    if (!p) return setPegadoError("Escribe latitud y longitud separadas por coma, ej: 2.927300, -75.281900");
    setPegadoError(null);
    setPegado("");
    moverA(p, true);
  }

  function descartar() {
    setPunto(guardado);
    setRadio(planta.radioMetros || 150);
    setError(null);
    setCentrar((v) => v + 1);
  }

  async function guardar() {
    if (!punto) return;
    setGuardando(true);
    setError(null);
    try {
      await actualizarPlanta(planta.id, {
        nombre: planta.nombre,
        direccion: planta.direccion ?? undefined,
        latitud: punto[0],
        longitud: punto[1],
        radioMetros: radio,
      });
      await onGuardada();
    } catch (e) {
      setError(mensaje(e, "No se pudo guardar la ubicación."));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <div className={s.card}>
      <div className={s.cardHeader}>
        <div>
          <div className={s.cardTitle}><span className={s.cardTitleIcon}><MapPin size={17} aria-hidden /></span> Ubicación para marcar asistencia</div>
          <div className={s.cardSubtitle}>La app solo acepta marcaciones hechas dentro del círculo.</div>
        </div>
        {cambiado ? (
          <span className={cx(s.badge, s.badgeWarn)}>Cambios sin guardar</span>
        ) : guardado ? (
          <span className={cx(s.badge, s.badgeOk)}>Guardada</span>
        ) : (
          <span className={cx(s.badge, s.badgeWarn)}>Sin ubicación</span>
        )}
      </div>
      <div className={s.cardBody}>
        <div className={s.mapLayout}>
          <div>
            <Mapa punto={punto} radio={radio} centrar={centrar} onPunto={(p) => moverA(p, false)} />
            <p className={s.help}>
              {punto ? "Arrastra el marcador o haz clic en otro lugar del mapa para corregirlo." : "Haz clic sobre la planta en el mapa para marcarla."}
            </p>
          </div>

          <div style={{ display: "flex", flexDirection: "column", gap: 18 }}>
            {!punto && (
              <div className={cx(s.alert, s.alertWarn)}>
                Sin ubicación la app no puede validar que la asistencia se registre en la planta.
              </div>
            )}

            <div>
              <div className={s.label}>Punto de la planta</div>
              {punto ? (
                <div className={s.coords}>{punto[0].toFixed(6)}, {punto[1].toFixed(6)}</div>
              ) : (
                <div className={s.listSub}>Aún no se ha marcado.</div>
              )}
              <div style={{ display: "flex", flexDirection: "column", gap: 8, marginTop: 10 }}>
                <button type="button" className={cx(s.btn, s.btnSm)} onClick={usarMiUbicacion} disabled={geo}>
                  <Crosshair size={15} aria-hidden /> {geo ? "Obteniendo…" : "Usar mi ubicación actual"}
                </button>
                {punto && (
                  <a className={s.btnLink} href={`https://www.google.com/maps?q=${punto[0]},${punto[1]}`} target="_blank" rel="noopener noreferrer">
                    Ver en Google Maps <ExternalLink size={13} aria-hidden />
                  </a>
                )}
              </div>
            </div>

            <div>
              <label className={s.label} htmlFor="ub-pegar">Pegar coordenadas</label>
              <div style={{ display: "flex", gap: 6 }}>
                <input
                  id="ub-pegar"
                  className={s.input}
                  value={pegado}
                  onChange={(e) => { setPegado(e.target.value); setPegadoError(null); }}
                  onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); aplicarPegado(); } }}
                  placeholder="2.927300, -75.281900"
                  inputMode="decimal"
                  aria-describedby="ub-pegar-ayuda"
                  aria-invalid={!!pegadoError}
                />
                <button type="button" className={cx(s.btn, s.btnSm)} style={{ height: 40 }} onClick={aplicarPegado} disabled={!pegado.trim()}>Ir</button>
              </div>
              <p className={s.help} id="ub-pegar-ayuda" style={pegadoError ? { color: "var(--danger-fg)" } : undefined} role={pegadoError ? "alert" : undefined}>
                {pegadoError ?? "En Google Maps: clic derecho sobre la planta y copia las coordenadas."}
              </p>
            </div>

            <div>
              <label className={s.label} htmlFor="ub-radio">Radio permitido</label>
              <div style={{ display: "flex", gap: 10, alignItems: "center" }}>
                <input
                  className={s.range}
                  type="range"
                  min={20}
                  max={1000}
                  step={10}
                  value={Math.min(radio, 1000)}
                  onChange={(e) => setRadio(Number(e.target.value))}
                  aria-label="Radio permitido en metros"
                />
                <div style={{ position: "relative", width: 96, flexShrink: 0 }}>
                  <input
                    id="ub-radio"
                    className={s.input}
                    type="number"
                    min={20}
                    max={5000}
                    value={radio}
                    onChange={(e) => setRadio(Math.max(0, Number(e.target.value) || 0))}
                    onBlur={() => setRadio((r) => Math.min(5000, Math.max(20, r)))}
                    style={{ paddingRight: 26 }}
                  />
                  <span style={{ position: "absolute", right: 10, top: "50%", transform: "translateY(-50%)", fontSize: 13, color: "var(--muted)" }}>m</span>
                </div>
              </div>
              <p className={s.help}>Distancia máxima desde el punto. En naves con techo metálico el GPS pierde precisión: conviene 150–300 m.</p>
            </div>

            {error && <ErrorBox>{error}</ErrorBox>}

            <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
              <button type="button" className={cx(s.btn, s.btnPrimary)} onClick={guardar} disabled={!cambiado || !punto || guardando || radio < 20 || radio > 5000}>
                <Save size={16} aria-hidden /> {guardando ? "Guardando…" : "Guardar ubicación"}
              </button>
              {cambiado && (
                <button type="button" className={s.btn} onClick={descartar} disabled={guardando}>
                  <RotateCcw size={15} aria-hidden /> Descartar
                </button>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

// ─── Mapa (Leaflet + OpenStreetMap) ─────────────────────────────────────────

const PIN = `<svg xmlns="http://www.w3.org/2000/svg" width="32" height="42" viewBox="0 0 32 42" aria-hidden="true">
  <path d="M16 1C7.7 1 1 7.6 1 15.8 1 27 16 41 16 41s15-14 15-25.2C31 7.6 24.3 1 16 1z" fill="#C0392B" stroke="#fff" stroke-width="2"/>
  <circle cx="16" cy="15.5" r="5.5" fill="#fff"/>
</svg>`;

function Mapa({ punto, radio, centrar, onPunto }: { punto: Punto | null; radio: number; centrar: number; onPunto: (p: Punto) => void }) {
  const div = useRef<HTMLDivElement>(null);
  const mapa = useRef<LMap | null>(null);
  const marcador = useRef<Marker | null>(null);
  const circulo = useRef<Circle | null>(null);
  const lib = useRef<typeof import("leaflet") | null>(null);
  const onPuntoRef = useRef(onPunto);
  onPuntoRef.current = onPunto;
  const [listo, setListo] = useState(false);
  const [fallo, setFallo] = useState(false);

  // Crear el mapa una sola vez (Leaflet necesita el navegador: se importa aquí).
  useEffect(() => {
    let cancelado = false;
    import("leaflet")
      .then((mod) => {
        const L = (mod.default ?? mod) as typeof import("leaflet");
        if (cancelado || !div.current) return;
        lib.current = L;
        const m = L.map(div.current, { zoomControl: true, attributionControl: true })
          .setView(punto ?? CENTRO_INICIAL, punto ? 17 : 13);
        L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
          maxZoom: 19,
          attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">OpenStreetMap</a>',
        }).addTo(m);
        m.on("click", (e) => onPuntoRef.current([e.latlng.lat, e.latlng.lng]));
        mapa.current = m;
        setListo(true);
      })
      .catch(() => setFallo(true));
    return () => {
      cancelado = true;
      mapa.current?.remove();
      mapa.current = null;
      marcador.current = null;
      circulo.current = null;
    };
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // Marcador y círculo siguen al punto y al radio.
  useEffect(() => {
    const L = lib.current;
    const m = mapa.current;
    if (!listo || !L || !m) return;
    if (!punto) {
      marcador.current?.remove(); marcador.current = null;
      circulo.current?.remove(); circulo.current = null;
      return;
    }
    if (!marcador.current) {
      marcador.current = L.marker(punto, {
        draggable: true,
        keyboard: true,
        title: "Ubicación de la planta",
        alt: "Ubicación de la planta",
        icon: L.divIcon({ html: PIN, className: "", iconSize: [32, 42], iconAnchor: [16, 41] }),
      }).addTo(m);
      marcador.current.on("dragend", () => {
        const ll = marcador.current!.getLatLng();
        onPuntoRef.current([ll.lat, ll.lng]);
      });
    } else {
      marcador.current.setLatLng(punto);
    }
    if (!circulo.current) {
      circulo.current = L.circle(punto, { radius: radio, color: "#C0392B", weight: 2, fillColor: "#C0392B", fillOpacity: 0.12, interactive: false }).addTo(m);
    } else {
      circulo.current.setLatLng(punto);
      circulo.current.setRadius(radio);
    }
  }, [punto, radio, listo]);

  // Recentrar cuando el punto viene de fuera del mapa (mi ubicación, coordenadas pegadas, descartar).
  useEffect(() => {
    const m = mapa.current;
    if (!listo || !m || centrar === 0) return;
    if (circulo.current) m.fitBounds(circulo.current.getBounds(), { padding: [40, 40], maxZoom: 18 });
    else if (punto) m.setView(punto, 17);
  }, [centrar, listo]); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <div className={s.map} style={{ position: "relative" }}>
      <div ref={div} style={{ position: "absolute", inset: 0 }} role="application" aria-label="Mapa para marcar la ubicación de la planta" />
      {fallo && (
        <div className={cx(s.alert, s.alertError)} style={{ position: "absolute", inset: 16, height: "fit-content" }}>
          No se pudo cargar el mapa. Puedes pegar las coordenadas o usar tu ubicación actual.
        </div>
      )}
    </div>
  );
}
