"use client";

import { createContext, useContext } from "react";
import type { ModuloPanel, PermisosCuenta } from "@/lib/api";

export interface Permisos {
  cargado: boolean;
  superAdmin: boolean;
  perfil: string | null;
  tiene: (m: ModuloPanel) => boolean;
}

export const SIN_PERMISOS: Permisos = { cargado: false, superAdmin: false, perfil: null, tiene: () => false };

export function permisosDesde(p: PermisosCuenta): Permisos {
  const set = new Set(p.modulos);
  return { cargado: true, superAdmin: p.superAdmin, perfil: p.perfil, tiene: (m) => p.superAdmin || set.has(m) };
}

export const PermisosContexto = createContext<Permisos>(SIN_PERMISOS);

/** Módulos que puede usar quien inició sesión (los da el layout del panel). */
export function usePermisos() {
  return useContext(PermisosContexto);
}

/** Módulo al que pertenece una ruta del panel (null = Resumen, para todos). */
export function moduloDeRuta(ruta: string): ModuloPanel | null {
  const tabla: [string, ModuloPanel][] = [
    ["/dashboard/asistencia", "ASISTENCIA"], ["/dashboard/trabajadores", "TRABAJADORES"], ["/dashboard/plantas", "PLANTAS"], ["/dashboard/programacion", "PROGRAMACION"],
    ["/dashboard/contratos", "CONTRATOS"], ["/dashboard/finanzas", "FINANZAS"], ["/dashboard/nomina", "NOMINA"], ["/dashboard/configuracion", "CONFIGURACION"],
  ];
  return tabla.find(([p]) => ruta === p || ruta.startsWith(`${p}/`))?.[1] ?? null;
}
