"use client";

import { useEffect, useState, useCallback } from "react";
import { usePermisos } from "./PermisosProvider";
import { useRouter } from "next/navigation";
import {
  fetchPersonal,
  fetchResumenFinanzas,
  fetchComprasPorAprobar,
  formatoPesos,
  fetchAsistenciaDia,
  setToken,
} from "@/lib/api";
import type { PersonalResponse, AsistenciaDiaDTO, ResumenFinanzasDTO, CompraDTO } from "@/lib/api";
import {
  Users, Banknote, Clock, Activity, RefreshCw, UserX,
} from "lucide-react";
import {
  BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, Cell,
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

const formatCOP = formatoPesos;
const PALETA = [C.purple, C.blue, C.gold, C.green, C.primary, C.amber, C.darkBrown, C.gray];

function fechaLocal(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}


export default function DashboardResumen() {
  const router = useRouter();
  const [personal,    setPersonal]    = useState<PersonalResponse[]>([]);
  const [finanzas,    setFinanzas]    = useState<ResumenFinanzasDTO | null>(null);
  const [porAprobar,  setPorAprobar]  = useState<CompraDTO[]>([]);
  const [asistencia,  setAsistencia]  = useState<AsistenciaDiaDTO | null>(null);
  const [loading,     setLoading]     = useState(true);
  const [lastUpdate,  setLastUpdate]  = useState<Date | null>(null);

  const permisos = usePermisos();
  const verTrabajadores = permisos.tiene("TRABAJADORES");
  const verFinanzas = permisos.tiene("FINANZAS");
  const verAsistencia = permisos.tiene("ASISTENCIA");

  // Solo pide lo de los módulos que la persona tiene; si una parte falla, el resto se muestra igual
  const loadAll = useCallback(async () => {
    if (!permisos.cargado) return;
    try {
      const hoy = new Date();
      const [p, f, pa, o] = await Promise.allSettled([
        verTrabajadores ? fetchPersonal() : Promise.resolve([]),
        verFinanzas ? fetchResumenFinanzas(fechaLocal(new Date(hoy.getFullYear(), hoy.getMonth(), 1)), fechaLocal(hoy)) : Promise.resolve(null),
        verFinanzas ? fetchComprasPorAprobar() : Promise.resolve([]),
        verAsistencia ? fetchAsistenciaDia() : Promise.resolve(null),
      ]);
      if (p.status === "fulfilled") setPersonal(p.value ?? []);
      if (f.status === "fulfilled") setFinanzas(f.value);
      if (pa.status === "fulfilled") setPorAprobar(pa.value ?? []);
      if (o.status === "fulfilled") setAsistencia(o.value);
      setLastUpdate(new Date());
    } finally {
      setLoading(false);
    }
  }, [permisos.cargado, verTrabajadores, verFinanzas, verAsistencia]);

  useEffect(() => {
    const stored = localStorage.getItem("token");
    if (!stored) { router.push("/"); return; }
    setToken(stored);
    loadAll();
  }, [router, loadAll]);

  // ── KPI derivados ──────────────────────────────────────────────────────────
  const docsIncompletos = personal.filter(p => !p.documentosCompletos).length;
  const pendientes = finanzas?.porAprobar ?? 0;
  const gastoMes   = finanzas?.gastado ?? 0;

  // ── Datos para gráficas ────────────────────────────────────────────────────
  const gastosPorCategoria = (finanzas?.porCategoria ?? []).map((g, i) => ({
    name: g.nombre, monto: g.total, color: PALETA[i % PALETA.length],
  }));

  // ── Personal por cargo (top 5) ─────────────────────────────────────────────
  const cargoCounts = personal.reduce<Record<string, number>>((acc, p) => {
    acc[p.cargoNombre] = (acc[p.cargoNombre] || 0) + 1;
    return acc;
  }, {});
  const topCargos  = Object.entries(cargoCounts).sort((a, b) => b[1] - a[1]).slice(0, 5);
  const maxCargo   = topCargos[0]?.[1] || 1;

  // ── Últimas filas ──────────────────────────────────────────────────────────
  const ultimasPorAprobar = porAprobar.slice(0, 5);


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
      <div className="grid grid-cols-2 lg:grid-cols-3 xl:grid-cols-5 gap-4">
        {verTrabajadores && <KpiCard icon={<Users size={20} />}    label="Total Personal"      value={personal.length.toString()}                       color={C.blue}   />}
        {verAsistencia && <KpiCard icon={<Activity size={20} />} label="Presentes Hoy"       value={(asistencia?.presentes ?? 0).toString()} color={C.green}  />}
        {verTrabajadores && <KpiCard icon={<UserX size={20} />}    label="Docs Incompletos"    value={docsIncompletos.toString()}                        color={docsIncompletos > 0 ? C.amber   : C.green} alert={docsIncompletos > 0} />}
        {verFinanzas && <KpiCard icon={<Clock size={20} />}    label="Compras por aprobar" value={pendientes.toString()}                             color={pendientes > 0      ? C.amber   : C.green} alert={pendientes > 0} />}
        {verFinanzas && <KpiCard icon={<Banknote size={20} />} label="Gasto del mes"       value={formatCOP(gastoMes)}                             color={C.primary} small />}
      </div>

      {/* ── Gráficas (Finanzas) ── */}
      {verFinanzas && <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Barras: gasto por categoría */}
        <div className="lg:col-span-2 bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Gasto del mes por categoría</h3>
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

        {/* Cuentas por pagar */}
        <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Cuentas por pagar</h3>
          <div className="space-y-4">
            {[
              { label: "Total por pagar", valor: finanzas?.porPagar ?? 0, color: C.darkBrown },
              { label: "Vence esta semana", valor: finanzas?.venceEstaSemana ?? 0, color: C.amber },
              { label: "Vencido", valor: finanzas?.vencido ?? 0, color: C.primary },
            ].map((x) => (
              <div key={x.label} className="flex items-center justify-between">
                <span className="text-xs" style={{ color: C.gray }}>{x.label}</span>
                <span className="text-sm font-bold" style={{ color: x.valor > 0 ? x.color : C.gray }}>{formatCOP(x.valor)}</span>
              </div>
            ))}
            <button
              onClick={() => router.push("/dashboard/finanzas?tab=porPagar")}
              className="w-full mt-2 py-2 rounded-xl text-xs font-semibold"
              style={{ backgroundColor: `${C.green}15`, color: C.green }}
            >
              Ver cuentas por pagar
            </button>
          </div>
        </div>
      </div>}

      {/* ── Tablas rápidas ── */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Personal por cargo */}
        {verTrabajadores && <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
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
        </div>}

        {/* Compras por aprobar */}
        {verFinanzas && <div className="bg-white rounded-2xl p-5 border" style={{ borderColor: C.beige }}>
          <h3 className="font-semibold text-sm mb-4" style={{ color: C.darkBrown }}>Compras por aprobar</h3>
          <div className="space-y-3">
            {ultimasPorAprobar.length === 0 ? (
              <p className="text-sm text-center py-4" style={{ color: C.gray }}>Nada por aprobar</p>
            ) : ultimasPorAprobar.map((c) => (
              <button key={c.id} onClick={() => router.push(`/dashboard/finanzas?compra=${c.id}`)} className="w-full flex items-center justify-between gap-3 text-left">
                <div className="min-w-0">
                  <p className="text-xs font-medium truncate" style={{ color: C.darkBrown }}>{c.proveedorNombre}</p>
                  <p className="text-xs truncate" style={{ color: C.gray }}>{c.descripcion}</p>
                </div>
                <p className="text-xs font-semibold shrink-0" style={{ color: C.amber }}>{formatCOP(c.total)}</p>
              </button>
            ))}
          </div>
        </div>}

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

