"use client";

import { useState, useEffect, useId } from "react";
import { useRouter, usePathname } from "next/navigation";
import { setToken, esSuperAdmin, fetchComprasPorAprobar, fetchResumenAlertas, fetchPermisosCuenta, EVENTO_CONTADORES, type ModuloPanel } from "@/lib/api";
import { PermisosContexto, SIN_PERMISOS, permisosDesde, moduloDeRuta, type Permisos } from "./PermisosProvider";
import {
  LogOut, Banknote, WalletCards, Menu, X, ChevronLeft, Users, LayoutDashboard, Factory, ClipboardCheck, FileSignature, Settings, CalendarRange,
} from "lucide-react";
import { useMarca } from "../MarcaProvider";
import { Toaster } from "sonner";
import { LogoMarca } from "./_componentes/LogoMarca";

const navItems = [
  { href: "/dashboard",           label: "Resumen",      icon: LayoutDashboard, color: "#C0392B", modulo: null as ModuloPanel | null },
  { href: "/dashboard/asistencia", label: "Asistencia",  icon: ClipboardCheck,  color: "#3B82F6", modulo: "ASISTENCIA" as ModuloPanel | null },
  { href: "/dashboard/trabajadores", label: "Trabajadores", icon: Users,        color: "#8B5CF6", modulo: "TRABAJADORES" as ModuloPanel | null },
  { href: "/dashboard/plantas",   label: "Plantas",      icon: Factory,         color: "#64748B", modulo: "PLANTAS" as ModuloPanel | null },
  { href: "/dashboard/programacion", label: "Programación", icon: CalendarRange, color: "#0F766E", modulo: "PROGRAMACION" as ModuloPanel | null },
  { href: "/dashboard/contratos", label: "Contratos",   icon: FileSignature,   color: "#0EA5E9", modulo: "CONTRATOS" as ModuloPanel | null },
  { href: "/dashboard/finanzas",  label: "Finanzas",     icon: Banknote,        color: "#10B981", modulo: "FINANZAS" as ModuloPanel | null },
  { href: "/dashboard/nomina",    label: "Nómina",       icon: WalletCards,     color: "#D97706", modulo: "NOMINA" as ModuloPanel | null },
  { href: "/dashboard/configuracion", label: "Configuración", icon: Settings,   color: "#F0A500", modulo: "CONFIGURACION" as ModuloPanel | null },
];

export default function DashboardLayout({ children }: { children: React.ReactNode }) {
  const { marca } = useMarca();
  const router = useRouter();
  const pathname = usePathname();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const sidebarWidth = collapsed ? 72 : 260;
  const wrapperId = useId();
  // Compras por aprobar: solo las ve quien puede aprobarlas (super administrador)
  const [porAprobar, setPorAprobar] = useState(0);
  const [correosNuevos, setCorreosNuevos] = useState(0);
  // Módulos del perfil de acceso: la barra muestra solo esos (Resumen siempre)
  const [permisos, setPermisos] = useState<Permisos>(SIN_PERMISOS);
  const visibles = navItems.filter((i) => i.modulo === null || permisos.tiene(i.modulo));

  // Permisos: al entrar, al volver a la pestaña tras un rato y cada 5 min (no en cada navegación)
  useEffect(() => {
    let ultima = 0;
    const cargar = () => {
      if (!localStorage.getItem("token")) return;
      ultima = Date.now();
      fetchPermisosCuenta().then((p) => setPermisos(permisosDesde(p))).catch(() => {});
    };
    const alVolver = () => { if (document.visibilityState === "visible" && Date.now() - ultima > 60_000) cargar(); };
    cargar();
    const i = setInterval(cargar, 5 * 60_000);
    document.addEventListener("visibilitychange", alVolver);
    return () => { clearInterval(i); document.removeEventListener("visibilitychange", alVolver); };
  }, []);

  // Entrar por URL a un módulo que no tiene: vuelve a Resumen
  useEffect(() => {
    if (!permisos.cargado) return;
    const m = moduloDeRuta(pathname);
    if (m && !permisos.tiene(m)) router.replace("/dashboard");
  }, [permisos, pathname, router]);

  // Compras por aprobar: solo el super administrador. Al entrar, cada minuto y cuando una acción lo avisa
  useEffect(() => {
    if (!esSuperAdmin()) return;
    const cargar = () => fetchComprasPorAprobar().then((l) => setPorAprobar(l.length)).catch(() => {});
    const alAviso = (e: Event) => { if ((e as CustomEvent).detail === "compras") cargar(); };
    const t = setTimeout(cargar, 500);
    const i = setInterval(cargar, 60_000);
    window.addEventListener(EVENTO_CONTADORES, alAviso);
    return () => { clearTimeout(t); clearInterval(i); window.removeEventListener(EVENTO_CONTADORES, alAviso); };
  }, []);

  // Correos de clientes por atender (alertas del buzón de la empresa)
  const veContratos = permisos.tiene("CONTRATOS");
  useEffect(() => {
    if (!veContratos) return;
    const cargar = () => fetchResumenAlertas().then((r) => setCorreosNuevos(r.nuevas)).catch(() => {});
    const alAviso = (e: Event) => { if ((e as CustomEvent).detail === "correos") cargar(); };
    const t = setTimeout(cargar, 700);
    const i = setInterval(cargar, 120_000);
    window.addEventListener(EVENTO_CONTADORES, alAviso);
    return () => { clearTimeout(t); clearInterval(i); window.removeEventListener(EVENTO_CONTADORES, alAviso); };
  }, [veContratos]);

  useEffect(() => {
    const stored = localStorage.getItem("token");
    if (stored) setToken(stored);
    else router.push("/");
  }, [router]);

  function logout() {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
    setToken(null);
    router.push("/");
  }

  return (
    <div className="flex min-h-screen" style={{ backgroundColor: "#F8F7F4" }}>
      <Toaster position="top-right" richColors closeButton duration={3500} visibleToasts={4}
        toastOptions={{ style: { fontFamily: "inherit", fontSize: 14, borderRadius: 12 } }} />
      {/* Inline responsive sidebar-width style for desktop */}
      <style dangerouslySetInnerHTML={{
        __html: `
          [data-sidebar-spacer="${wrapperId}"] {
            margin-left: 0;
          }
          @media (min-width: 1024px) {
            [data-sidebar-spacer="${wrapperId}"] {
              margin-left: ${sidebarWidth}px;
            }
          }
        `
      }} />

      {/* Mobile overlay */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/50 lg:hidden"
          onClick={() => setMobileOpen(false)}
        />
      )}

      {/* Desktop sidebar */}
      <aside
        className="fixed top-0 left-0 z-50 h-full transition-all duration-300 hidden lg:flex flex-col"
        style={{
          width: sidebarWidth,
          background: "linear-gradient(180deg, var(--color-sidebar) 0%, var(--color-sidebar-fin) 100%)",
        }}
      >
        <button
          onClick={() => setCollapsed(!collapsed)}
          className="absolute -right-3 top-8 w-6 h-6 rounded-full flex items-center justify-center shadow-lg hover:scale-110 transition-transform"
          style={{ backgroundColor: "var(--color-dark-brown)" }}
        >
          <ChevronLeft
            size={14}
            color="rgb(var(--sidebar-fg))"
            style={{
              transform: collapsed ? "rotate(180deg)" : "rotate(0deg)",
              transition: "transform 0.3s",
            }}
          />
        </button>

        <div className="flex flex-col h-full">
          {/* Logo */}
          <div className="flex items-center gap-3 px-4 py-5 border-b"
               style={{ borderColor: "rgba(var(--sidebar-fg),0.08)" }}>
            <LogoMarca marca={marca} tamano={40} />
            {!collapsed && (
              <div className="min-w-0">
                <h1 className="font-bold truncate" style={{ color: "rgb(var(--sidebar-fg))" }}>{marca.nombreComercial}</h1>
                <p className="text-xs" style={{ color: "rgba(var(--sidebar-fg),0.4)" }}>Panel de Gestión</p>
              </div>
            )}
          </div>

          {/* Nav */}
          <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
            {visibles.map((item) => {
              const active = pathname === item.href || (item.href !== "/dashboard" && pathname.startsWith(`${item.href}/`));
              const Icon = item.icon;
              return (
                <button
                  key={item.href}
                  onClick={() => { router.push(item.href); setMobileOpen(false); }}
                  className="w-full flex items-center gap-3 rounded-xl transition-all duration-200 group"
                  style={{
                    padding: collapsed ? "10px" : "10px 14px",
                    backgroundColor: active ? "rgba(var(--sidebar-fg),0.12)" : "transparent",
                  }}
                  title={collapsed ? item.label : undefined}
                >
                  <div className="shrink-0 p-1.5 rounded-lg transition-colors"
                       style={{ backgroundColor: active ? `${item.color}30` : "transparent" }}>
                    <Icon size={20} style={{ color: active ? item.color : "rgba(var(--sidebar-fg),0.45)" }} />
                  </div>
                  {!collapsed && (
                    <>
                      <span className="flex-1 text-left text-sm font-medium truncate"
                            style={{ color: active ? "rgb(var(--sidebar-fg))" : "rgba(var(--sidebar-fg),0.65)" }}>
                        {item.label}
                      </span>
                      {item.href === "/dashboard/contratos" && correosNuevos > 0 && (
                        <span className="text-xs font-bold rounded-full px-2 py-0.5" style={{ backgroundColor: "#F0A500", color: "#1A0F06" }} title="Correos de clientes por atender">{correosNuevos}</span>
                      )}
                      {item.href === "/dashboard/contratos" && correosNuevos > 0 && (
                    <span className="text-xs font-bold rounded-full px-2 py-0.5" style={{ backgroundColor: "#F0A500", color: "#1A0F06" }}>{correosNuevos}</span>
                  )}
                  {item.href === "/dashboard/finanzas" && porAprobar > 0 && (
                        <span className="text-xs font-bold rounded-full px-2 py-0.5" style={{ backgroundColor: "#F0A500", color: "#1A0F06" }} title="Compras por aprobar">{porAprobar}</span>
                      )}
                      {active && (
                        <div className="w-1.5 h-1.5 rounded-full" style={{ backgroundColor: item.color }} />
                      )}
                    </>
                  )}
                </button>
              );
            })}
          </nav>

          {/* Footer */}
          <div className="border-t px-3 py-4"
               style={{ borderColor: "rgba(var(--sidebar-fg),0.08)" }}>
            <button
              onClick={logout}
              className="w-full flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm transition-colors hover:bg-white/5"
              style={{ color: "rgba(var(--sidebar-fg),0.55)" }}
              title={collapsed ? "Salir" : undefined}
            >
              <LogOut size={18} />
              {!collapsed && <span>Salir</span>}
            </button>
          </div>
        </div>
      </aside>

      {/* Mobile sidebar */}
      <aside
        className="fixed top-0 left-0 z-50 h-full w-[260px] transition-transform duration-300 lg:hidden flex flex-col"
        style={{
          background: "linear-gradient(180deg, var(--color-sidebar) 0%, var(--color-sidebar-fin) 100%)",
          transform: mobileOpen ? "translateX(0)" : "translateX(-100%)",
        }}
      >
        <button
          onClick={() => setMobileOpen(false)}
          className="absolute top-4 right-4 p-1.5 rounded-lg hover:bg-[rgba(var(--sidebar-fg),0.1)] transition-colors"
        >
          <X size={20} color="rgba(var(--sidebar-fg),0.55)" />
        </button>

        <div className="flex flex-col h-full">
          <div className="flex items-center gap-3 px-4 py-5 border-b"
               style={{ borderColor: "rgba(var(--sidebar-fg),0.08)" }}>
            <LogoMarca marca={marca} tamano={40} />
            <div className="min-w-0">
              <h1 className="font-bold truncate" style={{ color: "rgb(var(--sidebar-fg))" }}>{marca.nombreComercial}</h1>
              <p className="text-xs" style={{ color: "rgba(var(--sidebar-fg),0.4)" }}>Panel de Gestión</p>
            </div>
          </div>

          <nav className="flex-1 px-3 py-4 space-y-1">
            {visibles.map((item) => {
              const active = pathname === item.href || (item.href !== "/dashboard" && pathname.startsWith(`${item.href}/`));
              const Icon = item.icon;
              return (
                <button
                  key={item.href}
                  onClick={() => { router.push(item.href); setMobileOpen(false); }}
                  className="w-full flex items-center gap-3 rounded-xl px-[14px] py-2.5 transition-all duration-200"
                  style={{ backgroundColor: active ? "rgba(var(--sidebar-fg),0.12)" : "transparent" }}
                >
                  <div className="shrink-0 p-1.5 rounded-lg"
                       style={{ backgroundColor: active ? `${item.color}30` : "transparent" }}>
                    <Icon size={20} style={{ color: active ? item.color : "rgba(var(--sidebar-fg),0.45)" }} />
                  </div>
                  <span className="flex-1 text-left text-sm font-medium truncate"
                        style={{ color: active ? "rgb(var(--sidebar-fg))" : "rgba(var(--sidebar-fg),0.65)" }}>
                    {item.label}
                  </span>
                  {item.href === "/dashboard/contratos" && correosNuevos > 0 && (
                    <span className="text-xs font-bold rounded-full px-2 py-0.5" style={{ backgroundColor: "#F0A500", color: "#1A0F06" }}>{correosNuevos}</span>
                  )}
                  {item.href === "/dashboard/finanzas" && porAprobar > 0 && (
                    <span className="text-xs font-bold rounded-full px-2 py-0.5" style={{ backgroundColor: "#F0A500", color: "#1A0F06" }}>{porAprobar}</span>
                  )}
                  {active && (
                    <div className="w-1.5 h-1.5 rounded-full" style={{ backgroundColor: item.color }} />
                  )}
                </button>
              );
            })}
          </nav>

          <div className="border-t px-3 py-4"
               style={{ borderColor: "rgba(var(--sidebar-fg),0.08)" }}>
            <button
              onClick={logout}
              className="w-full flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm transition-colors hover:bg-white/5"
              style={{ color: "rgba(var(--sidebar-fg),0.55)" }}
            >
              <LogOut size={18} />
              <span>Salir</span>
            </button>
          </div>
        </div>
      </aside>

      {/* Main content */}
      <div data-sidebar-spacer={wrapperId} className="flex-1 flex flex-col transition-[margin-left] duration-300">
        {/* Mobile top bar */}
        <div className="lg:hidden flex items-center justify-between px-4 py-3"
             style={{ background: "linear-gradient(135deg, var(--color-sidebar), var(--color-sidebar-fin))" }}>
          <button
            onClick={() => setMobileOpen(true)}
            className="p-2 rounded-lg hover:bg-[rgba(var(--sidebar-fg),0.1)] transition-colors"
          >
            <Menu size={22} color="rgb(var(--sidebar-fg))" />
          </button>
          <div className="flex items-center gap-2">
            <LogoMarca marca={marca} tamano={32} radio={8} />
            <span className="font-semibold text-sm" style={{ color: "rgb(var(--sidebar-fg))" }}>{marca.nombreComercial}</span>
          </div>
          <button onClick={logout} className="p-2 rounded-lg hover:bg-[rgba(var(--sidebar-fg),0.1)] transition-colors">
            <LogOut size={20} color="rgba(var(--sidebar-fg),0.55)" />
          </button>
        </div>

        <main className="flex-1">
          <div className="p-4 lg:p-6 max-w-7xl mx-auto">
            <PermisosContexto.Provider value={permisos}>
              {moduloDeRuta(pathname) && (!permisos.cargado || !permisos.tiene(moduloDeRuta(pathname)!)) ? null : children}
            </PermisosContexto.Provider>
          </div>
        </main>
      </div>
    </div>
  );
}
