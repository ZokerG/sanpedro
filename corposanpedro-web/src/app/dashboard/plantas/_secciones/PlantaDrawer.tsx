"use client";

import { useState, type FormEvent } from "react";
import { actualizarPlanta, crearPlanta, type PlantaDTO } from "@/lib/api";
import s from "../../_componentes/ui.module.css";
import { AccionesForm, Campo, Drawer, ErrorBox, cx, mensaje } from "../../_componentes/ui";

/** Crear o editar los datos básicos de una planta. La ubicación se configura en su propia sección, con el mapa. */
export function PlantaDrawer({ planta, onClose, onGuardada }: {
  planta: PlantaDTO | null;
  onClose: () => void;
  onGuardada: (p: PlantaDTO, nueva: boolean) => void;
}) {
  const [nombre, setNombre] = useState(planta?.nombre ?? "");
  const [direccion, setDireccion] = useState(planta?.direccion ?? "");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function guardar(e: FormEvent) {
    e.preventDefault();
    if (!nombre.trim()) return setError("Escribe el nombre de la planta.");
    setGuardando(true);
    setError(null);
    try {
      const datos = {
        nombre: nombre.trim(),
        direccion: direccion.trim() || undefined,
        latitud: planta?.latitud ?? null,
        longitud: planta?.longitud ?? null,
        radioMetros: planta?.radioMetros ?? 150,
      };
      const guardada = planta ? await actualizarPlanta(planta.id, datos) : await crearPlanta(datos);
      onGuardada(guardada, !planta);
    } catch (err) {
      setError(mensaje(err, "No se pudo guardar la planta."));
      setGuardando(false);
    }
  }

  return (
    <Drawer
      titulo={planta ? "Editar planta" : "Nueva planta"}
      subtitulo={planta?.nombre}
      onClose={onClose}
      onSubmit={guardar}
      acciones={<AccionesForm onCancel={onClose} guardando={guardando} etiqueta={planta ? "Guardar cambios" : "Crear planta"} />}
    >
      <Campo label="Nombre" requerido htmlFor="pl-nombre">
        <input id="pl-nombre" className={s.input} value={nombre} onChange={(e) => setNombre(e.target.value)} required maxLength={100} placeholder="Ej: Planta Norte" />
      </Campo>
      <Campo label="Dirección" htmlFor="pl-dir" ayuda="Como la conoce la gente: sirve de referencia, no se usa para validar la asistencia.">
        <input id="pl-dir" className={s.input} value={direccion} onChange={(e) => setDireccion(e.target.value)} maxLength={255} placeholder="Ej: Km 5 vía Neiva" />
      </Campo>
      {error && <ErrorBox>{error}</ErrorBox>}
      {!planta && (
        <div className={cx(s.alert, s.alertInfo)}>
          Siguiente paso: marcar la ubicación, para que la app valide que la asistencia se registra en la planta.
        </div>
      )}
    </Drawer>
  );
}
