"use client";

import { actualizarCargo, cambiarActivoCargo, crearCargo, fetchCargos } from "@/lib/api";
import { Catalogo, type ApiCatalogo, type TextosCatalogo } from "./Catalogo";

const textos: TextosCatalogo = {
  singular: "cargo",
  plural: "cargos",
  columna: "Cargo",
  nuevo: "Nuevo cargo",
  ayuda: "Los cargos se asignan a los trabajadores. Desactivar uno no se lo quita a quien ya lo tiene.",
  ejemplo: "Ej: Soldador, Coordinadora comercial",
};

const api: ApiCatalogo = { listar: fetchCargos, crear: crearCargo, actualizar: actualizarCargo, alternar: cambiarActivoCargo };

export function Cargos({ editable }: { editable: boolean }) {
  return <Catalogo editable={editable} textos={textos} api={api} />;
}
