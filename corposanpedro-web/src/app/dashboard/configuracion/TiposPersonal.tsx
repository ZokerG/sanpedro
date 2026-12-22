"use client";

import { actualizarTipoPersonal, cambiarActivoTipoPersonal, crearTipoPersonal, fetchTiposPersonal } from "@/lib/api";
import { Catalogo, type ApiCatalogo, type TextosCatalogo } from "./Catalogo";

const textos: TextosCatalogo = {
  singular: "tipo de personal",
  plural: "tipos de personal",
  columna: "Tipo",
  nuevo: "Nuevo tipo",
  ayuda: "Clasifican a los trabajadores (p. ej. Operario, Administrativo). Desactivar uno no se lo quita a quien ya lo tiene.",
  ejemplo: "Ej: Operario, Contratista, Aprendiz",
};

const api: ApiCatalogo = {
  listar: fetchTiposPersonal,
  crear: crearTipoPersonal,
  actualizar: actualizarTipoPersonal,
  alternar: cambiarActivoTipoPersonal,
};

export function TiposPersonal({ editable }: { editable: boolean }) {
  return <Catalogo editable={editable} textos={textos} api={api} />;
}
