"use client";

import { useEffect, useState, useCallback } from "react";
import { useRouter } from "next/navigation";
import {
  fetchPersonal,
  fetchSolicitudesCompra,
  fetchDashboardOperativo,
  fetchNoticias,
  setToken,
} from "@/lib/api";
import type { PersonalResponse, SolicitudCompraResponse, NoticiaResponse } from "@/lib/api";
import {
  Users, Banknote, Clock, Newspaper, Activity, RefreshCw, UserX,
} from "lucide-react";
import {
  BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer,
  PieChart, Pie, Cell, Legend,
} from "recharts";

const C = {
  primary:   "#C0392B",
  green:     "#1A6B3C",
  gold:      "#F0A500",
  darkBrown: "#5C3D1E",
  blue:      "#3B82F6",
  purple:    "#8B5CF6",
  amber:     "#F59E0B",
  gray:      "#6B7280",
  beige:     "#E8E4DD",
};

const CATEGORIA_META: Record<string, { label: string; color: string }> = {
  TRANSPORTE:   { label: "Transporte",   color: C.blue   },
  INSUMOS:      { label: "Insumos",      color: C.purple },
  ALIMENTACION: { label: "Alimentación", color: C.gold   },
  OTROS:        { label: "Otros",        color: C.gray   },
};

const ESTADO_META: Record<string, { label: string; bg: string; color: string }> = {
  PENDIENTE: { label: "Pendiente", bg: "#FFF8E1", color: C.amber   },
  APROBADA:  { label: "Aprobada",  bg: "#E8F5EE", color: C.green   },
  RECHAZADA: { label: "Rechazada", bg: "#FDECEA", color: C.primary },
};

function formatCOP(value: number) {
  return new Intl.NumberFormat("es-CO", {
    style: "currency", currency: "COP", maximumFractionDigits: 0,
  }).format(value);
}

interface OperativoData {
  totalActivos: number;
  totalEnRuta: number;
  totalEnPausa: number;
  totalJornadasActivas: number;
}

export default function DashboardResumen() {
  const router = useRouter();
  const [personal,    setPersonal]    = useState<PersonalResponse[]>([]);
  const [solicitudes, setSolicitudes] = useState<SolicitudCompraResponse[]>([]);
  const [operativo,   setOperativo]   = useState<OperativoData | null>(null);
  const [noticias,    setNoticias]    = useState<NoticiaResponse[]>([]);
  const [loading,     setLoading]     = useState(true);
  const [lastUpdate,  setLastUpdate]  = useState<Date | null>(null);

  const loadAll = useCallback(async () => {
    try {
      const [p, s, o, n] = await Promise.all([
        fetchPersonal(),
        fetchSolicitudesCompra(),
        fetchDashboardOperativo(),
        fetchNoticias(),
      ]);
      setPersonal(p ?? []);
      setSolicitudes(s ?? []);
      setOperativo(o);
      setNoticias(n ?? []);
      setLastUpdate(new Date());
    } catch (err) {
      if (err instanceof Error && err.message === "Sesión expirada") return;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const stored = localStorage.getItem("token");
    if (!stored) { router.push("/"); return; }
    setToken(stored);
    loadAll();
  }, [router, loadAll]);

  // ── KPI derivados ──────────────────────────────────────────────────────────
  const docsIncompletos = personal.filter(p => !p.documentosCompletos).length;
  const pendientes      = solicitudes.filter(s => s.estado === "PENDIENTE").length;
  const aprobadas       = solicitudes.filter(s => s.estado === "APROBADA").length;
  const rechazadas      = solicitudes.filter(s => s.estado === "RECHAZADA").length;
  const montoTotal      = solicitudes
    .filter(s => s.estado !== "RECHAZADA")
    .reduce((sum, s) => sum + s.monto, 0);

  // ── Datos para gráficas ────────────────────────────────────────────────────
  const gastosPorCategoria = Object.entries(CATEGORIA_META).map(([key, meta]) => ({
    name:  meta.label,
    monto: solicitudes
      .filter(s => s.categoria === key && s.estado !== "RECHAZADA")
      .reduce((sum, s) => sum + s.monto, 0),
    color: meta.color,
  })).filter(d => d.monto > 0);

  const estadosPie = [
    { name: "Pendientes", value: pendientes, color: C.amber   },
    { name: "Aprobadas",  value: aprobadas,  color: C.green   },
    { name: "Rechazadas", value: rechazadas,  color: C.primary },
  ].filter(d => d.value > 0);

  // ── Personal por cargo (top 5) ─────────────────────────────────────────────
  const cargoCounts = personal.reduce<Record<string, number>>((acc, p) => {
    acc[p.cargoNombre] = (acc[p.cargoNombre] || 0) + 1;
    return acc;
  }, {});
  const topCargos  = Object.entries(cargoCounts).sort((a, b) => b[1] - a[1]).slice(0, 5);
  const maxCargo   = topCargos[0]?.[1] || 1;

  // ── Últimas filas ──────────────────────────────────────────────────────────
  const ultimasSolicitudes = [...solicitudes]
    .sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime())
    .slice(0, 5);

  const ultimasNoticias = [...noticias]
    .sort((a, b) => new Date(b.fechaPublicacion).getTime() - new Date(a.fechaPublicacion).getTime())
    .slice(0, 3);

  if (loading) {
    return (
      <div className="flex items-center justify-center h-64">
        <div className="animate-spin rounded-full h-8 w-8 border-2"
             style={{ borderColor: C.primary, borderTopColor: "transparent" }} />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* ── Cabecera ── */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="font-semibold text-xl" style={{ color: C.darkBrown }}>Panel General</h2>
          <p className="text-xs mt-1" style={{ color: C.gray }}>
            {lastUpdate
              ? `Actualizado a las ${lastUpdate.toLocaleTimeString("es-CO", { hour: "2-digit", minute: "2-digit" })}`
              : "Cargando…"}
          </p>
        </div>
        <button
          onClick={loadAll}
          className="p-2 rounded-lg hover:bg-gray-50 transition-colors"
          style={{ color: C.gray }}
        >
          <RefreshCw size={18} />
        </button>
      </div>

      {/* ── KPIs ── */}
      <div className="grid grid-cols-2 lg:grid-cols-3 xl:grid-cols-6 gap-4">
        <KpiCard icon={<Users size={20} />}    label="Total Personal"      value={personal.length.toString()}                       color={C.blue}   />
        <KpiCard icon={<Activity size={20} />} label="En Campo Hoy"        value={(operativo?.totalJornadasActivas ?? 0).toString()} color={C.green}  />
        <KpiCard icon={<UserX size={20} />}    label="Docs Incompletos"    value={docsIncompletos.toString()}                        color={docsIncompletos > 0 ? C.amber   : C.green} alert={docsIncompletos > 0} />
        <KpiCard icon={<Clock size={20} />}    label="Solicitudes Pend."   value={pendientes.toString()}                             color={pendientes > 0      ? C.amber   : C.green} alert={pendientes > 0} />
        <KpiCard icon={<Banknote size={20} />} label="Monto Ejecutado"     value={formatCOP(montoTotal)}                             color={C.primary} small />
        <KpiCard icon={<Newspaper size={20} />} label="Noticias"           value={noticias.length.toString()}                        color={C.purple} />
      </div>

      {/* ── Gráficas ── */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Barras: gasto por categoría */}
        <div className="lg:col-span-2 bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Gasto por Categoría</h3>
          {gastosPorCategoria.length === 0 ? (
            <p className="text-sm text-center py-16" style={{ color: C.gray }}>Sin datos de gasto</p>
          ) : (
            <ResponsiveContainer width="100%" height={220}>
              <BarChart data={gastosPorCategoria} barSize={44} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
                <XAxis dataKey="name" tick={{ fontSize: 12, fill: C.gray }} axisLine={false} tickLine={false} />
                <YAxis
                  tickFormatter={(v) => `$${(v / 1000).toFixed(0)}k`}
                  tick={{ fontSize: 11, fill: C.gray }}
                  axisLine={false}
                  tickLine={false}
                  width={52}
                />
                <Tooltip
                  formatter={(value) => [formatCOP(Number(value ?? 0)), "Monto"]}
                  contentStyle={{ borderRadius: 12, border: `1px solid ${C.beige}`, fontSize: 12, boxShadow: "0 4px 12px rgba(0,0,0,0.06)" }}
                  cursor={{ fill: `${C.beige}60` }}
                />
                <Bar dataKey="monto" radius={[8, 8, 0, 0]}>
                  {gastosPorCategoria.map((entry, i) => (
                    <Cell key={i} fill={entry.color} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          )}
        </div>

        {/* Dona: estados de solicitudes */}
        <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Estado Solicitudes</h3>
          {estadosPie.length === 0 ? (
            <p className="text-sm text-center py-16" style={{ color: C.gray }}>Sin solicitudes</p>
          ) : (
            <ResponsiveContainer width="100%" height={220}>
              <PieChart>
                <Pie
                  data={estadosPie}
                  cx="50%" cy="45%"
                  innerRadius={55} outerRadius={82}
                  dataKey="value"
                  paddingAngle={3}
                  strokeWidth={0}
                >
                  {estadosPie.map((entry, i) => (
                    <Cell key={i} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip
                  formatter={(value, name) => [Number(value ?? 0), String(name)]}
                  contentStyle={{ borderRadius: 12, border: `1px solid ${C.beige}`, fontSize: 12, boxShadow: "0 4px 12px rgba(0,0,0,0.06)" }}
                />
                <Legend iconType="circle" iconSize={8} wrapperStyle={{ fontSize: 12, paddingTop: 8 }} />
              </PieChart>
            </ResponsiveContainer>
          )}
        </div>
      </div>

      {/* ── Tablas rápidas ── */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Personal por cargo */}
        <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Personal por Cargo</h3>
          <div className="space-y-3">
            {topCargos.length === 0 ? (
              <p className="text-sm text-center py-4" style={{ color: C.gray }}>Sin datos</p>
            ) : topCargos.map(([cargo, count]) => (
              <div key={cargo}>
                <div className="flex justify-between items-center text-xs mb-1.5">
                  <span className="truncate font-medium pr-2" style={{ color: C.darkBrown }}>{cargo}</span>
                  <span className="shrink-0 font-semibold" style={{ color: C.gray }}>{count}</span>
                </div>
                <div className="h-1.5 rounded-full" style={{ backgroundColor: C.beige }}>
                  <div
                    className="h-1.5 rounded-full transition-all duration-500"
                    style={{ width: `${(count / maxCargo) * 100}%`, backgroundColor: C.primary }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Últimas solicitudes */}
        <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Últimas Solicitudes</h3>
          <div className="space-y-3">
            {ultimasSolicitudes.length === 0 ? (
              <p className="text-sm text-center py-4" style={{ color: C.gray }}>Sin solicitudes</p>
            ) : ultimasSolicitudes.map((s) => (
              <div key={s.id} className="flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-xs font-medium truncate" style={{ color: C.darkBrown }}>{s.personalNombre}</p>
                  <p className="text-xs truncate" style={{ color: C.gray }}>{CATEGORIA_META[s.categoria]?.label ?? s.categoria}</p>
                </div>
                <div className="text-right shrink-0">
                  <p className="text-xs font-semibold mb-0.5" style={{ color: C.darkBrown }}>{formatCOP(s.monto)}</p>
                  <EstadoBadge estado={s.estado} />
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Últimas noticias */}
        <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Últimas Noticias</h3>
          <div className="space-y-3">
            {ultimasNoticias.length === 0 ? (
              <p className="text-sm text-center py-4" style={{ color: C.gray }}>Sin noticias</p>
            ) : ultimasNoticias.map((n) => (
              <div
                key={n.id}
                className="pb-3 border-b last:border-0 last:pb-0"
                style={{ borderColor: C.beige }}
              >
                {n.destacada && (
                  <span
                    className="inline-block px-1.5 py-0.5 rounded text-xs font-semibold mb-1"
                    style={{ backgroundColor: `${C.gold}20`, color: C.gold }}
                  >
                    Destacada
                  </span>
                )}
                <p className="text-xs font-medium line-clamp-2" style={{ color: C.darkBrown }}>{n.titulo}</p>
                <p className="text-xs mt-1" style={{ color: C.gray }}>
                  {new Date(n.fechaPublicacion).toLocaleDateString("es-CO", { day: "numeric", month: "short" })}
                </p>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

function KpiCard({
  icon, label, value, color, alert = false, small = false,
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
  color: string;
  alert?: boolean;
  small?: boolean;
}) {
  return (
    <div
      className="bg-white rounded-2xl p-4 border relative overflow-hidden"
      style={{ borderColor: alert ? `${color}50` : C.beige }}
    >
      {alert && (
        <div className="absolute top-0 left-0 right-0 h-0.5" style={{ backgroundColor: color }} />
      )}
      <div className="flex items-start gap-3">
        <div className="p-2 rounded-xl shrink-0" style={{ backgroundColor: `${color}18`, color }}>
          {icon}
        </div>
        <div className="min-w-0">
          <p
            className={`font-bold truncate leading-tight ${small ? "text-sm" : "text-2xl"}`}
            style={{ color: C.darkBrown }}
          >
            {value}
          </p>
          <p className="text-xs mt-0.5" style={{ color: C.gray }}>{label}</p>
        </div>
      </div>
    </div>
  );
}

function EstadoBadge({ estado }: { estado: string }) {
  const s = ESTADO_META[estado] ?? { bg: "#F5F5F0", color: C.gray, label: estado };
  return (
    <span
      className="inline-block px-2 py-0.5 rounded-full text-xs font-medium"
      style={{ backgroundColor: s.bg, color: s.color }}
    >
      {s.label}
    </span>
  );
}
