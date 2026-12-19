# Rotación de personal, ausencias y salida automática a las 14 h — Diseño

Fecha: 2026-12-14 · Proyecto: Orbytek Operativo (Alpha Oil)

## Intención

El personal rota entre plantas. Desde el panel web se asigna cada trabajador a una planta, y en la app la encargada
solo ve y marca a los trabajadores de la planta abierta. Además puede registrar que un trabajador no vino, con el
motivo. Para que ninguna entrada quede abierta indefinidamente, el sistema marca la salida sola 14 horas después de
la entrada.

## Objetivos

1. **Rotación.**
   - Un trabajador está en **una sola planta a la vez**.
   - El panel permite cambiarlo de planta rápido, uno por uno o varios a la vez.
   - La app solo muestra a los trabajadores asignados a la planta abierta. Esto ya funciona así.
2. **Ausencias.**
   - La encargada marca "No vino" y elige el motivo.
   - "Otro" lleva un texto de máximo 100 caracteres.
3. **Salida automática.** 14 horas después de la entrada, si no hay salida, se cierra sola.

## No objetivos

- Programar rotaciones a futuro (cambiar de planta "a partir del lunes"): el cambio es inmediato.
- Ausencias de varios días en un solo registro (vacaciones de una semana): se registra cada día.
- Adjuntar soportes (foto de la incapacidad).

## Anti-objetivos

- Que mover un trabajador altere los registros de días anteriores.
- Que una ausencia cuente como un turno de 0 horas en horas trabajadas, retrasos o extras.
- Que un trabajador quede con entrada y ausencia el mismo día.

## Enfoques considerados (ausencias)

| Enfoque | A favor | En contra |
| --- | --- | --- |
| **A. Tabla aparte de ausencias (elegido)** | No toca los cálculos de horas; los reportes muestran el motivo; reglas claras | Una tabla y una consulta más |
| B. Estado "Ausente" en el registro de asistencia | Todo en un lugar | Hay que hacer opcional la hora de entrada y revisar cada cálculo y reporte |

La persona eligió **A**.

## Cómo se construye

### 1. Rotación de personal

- **Modelo:** no cambia. `Personal.planta` (una), y `Asistencia.planta` guarda la planta donde se marcó, así que el
  historial no se altera al mover a alguien.
- **Nuevo endpoint:** `PUT /api/personal/planta` con `{ personalIds: [..], plantaId, areaId?, turnoId? }`.
  - El área y el turno, si llegan, deben ser de la planta destino. Si no llegan, quedan vacíos, porque los de la
    planta anterior no aplican.
  - Si algún trabajador tiene una **entrada abierta**, la operación se rechaza entera con 409:
    "No se puede mover a X: tiene una entrada abierta en Planta A. Marca su salida primero."
  - Log: `Personal movido de planta: ids=[..], de=[..] a=Y, por usuario=Z`.
- **Panel web (Trabajadores):**
  - acción "Cambiar planta" en cada fila;
  - casillas para seleccionar varios y un botón "Mover a planta…";
  - un modal con planta destino y área y turno opcionales de esa planta.
- Si un trabajador cambia de planta mientras la app de la encargada está abierta, al refrescar ya no aparece.
  Si ella intenta marcarlo, el servidor responde "Este trabajador no pertenece a esta planta." (ya existe).

### 2. Ausencias

- **Entidad `Ausencia`**, tabla `ausencias`. Campos:
  - `personal` y `planta`;
  - `fecha` (LocalDate, en America/Bogota);
  - `motivo` (enum);
  - `detalle` (varchar 100, obligatorio solo con OTRO);
  - `registradaPor` (correo) y `registradaEn`.
  - Restricción única (`personal_id`, `fecha`).
- **Motivos** (`MotivoAusencia`), con su texto en pantalla:

  | Código | Texto en pantalla |
  | --- | --- |
  | `INJUSTIFICADA` | Falta injustificada |
  | `INCAPACIDAD` | Incapacidad médica |
  | `PERMISO` | Permiso |
  | `VACACIONES` | Vacaciones |
  | `CALAMIDAD` | Calamidad doméstica |
  | `LICENCIA` | Licencia |
  | `OTRO` | Otro |

- **Reglas:**
  - No se registra ausencia si el trabajador ya tiene entrada ese día ("X ya tiene entrada hoy.").
  - No se marca entrada si tiene ausencia ese día ("X está registrado como ausente hoy. Quita la ausencia si llegó.").
  - La encargada puede **quitar** una ausencia **del mismo día**; las de días anteriores solo un administrador.
  - Con OTRO, `detalle` es obligatorio (1–100 caracteres); con los demás motivos es opcional, máximo 100.
- **Endpoints de la encargada** (con `plantaId`, validados con `AccesoEncargada`):
  - `POST /api/encargado/trabajadores/{personalId}/ausencia` con `{ plantaId, motivo, detalle? }`;
  - `DELETE /api/encargado/trabajadores/{personalId}/ausencia?plantaId=` (la de hoy).
- **Estado del día en la app:**
  - `TrabajadorPlantaDTO.estadoHoy` gana el valor `AUSENTE`;
  - nuevos campos `motivoAusencia` y `detalleAusencia`;
  - los conteos de la planta suman `ausentes`.
- **Admin:**
  - `GET /api/asistencia/dia`: la lista de ausentes calculada excluye a quien tiene ausencia registrada. Se agrega
    `ausenciasRegistradas` (trabajador, planta, motivo, detalle, quién).
  - El reporte por rango suma, por trabajador, los días de ausencia por motivo.
  - `DELETE /api/asistencia/ausencias/{id}` permite a un administrador quitar cualquiera.
- **App:**
  - En la tarjeta de un trabajador SIN_MARCAR, además de "Entrada", hay un botón "No vino".
  - Ese botón abre una hoja con los 7 motivos (radio) y, con "Otro", un campo de texto con contador `0/100`.
  - Un trabajador AUSENTE muestra "Ausente · Incapacidad médica" y la opción "Quitar ausencia" con confirmación.
  - El filtro de estados suma "Ausentes".
  - *Mi propuesta:* la ausencia **requiere conexión**. Si no hay señal, se muestra "Sin conexión: intenta de nuevo"
    y no pasa por la cola. Es una acción sin foto y se puede repetir.
  - No se exige ubicación para marcar ausencias.
- **Panel web (Asistencia, vista del día):** una sección "Ausencias registradas" con motivo y detalle, y el botón
  "Quitar". En el reporte, una columna "Ausencias" con el desglose por motivo al pasar el mouse, y en la exportación
  CSV una columna por motivo.

### 3. Salida automática a las 14 horas

- Reemplaza la regla actual (4 h después del fin del turno, o 16 h sin turno). **Nueva regla:** una asistencia
  abierta se cierra cuando `ahora ≥ horaEntrada + 14 h`.
- **Hora de salida registrada** (*mi propuesta*, sin objeción de la persona):
  - si tiene turno y su fin programado es anterior a entrada + 14 h, se usa el **fin del turno**;
  - si no, **entrada + 14 h**.
- Igual que hoy, queda con `cierreAutomatico = true` ("Sin salida · revisar" en el panel), para que alguien la corrija.
- El job sigue corriendo cada 15 minutos. Log: `Salida automática: asistencia=.., personal=.., entrada=.., salida=..`.
- Constante: `HORAS_CIERRE_AUTOMATICO = 14`.

## Lo que queda a criterio de quien construye

- Nombres de clases y DTOs, y el diseño visual exacto de la hoja de motivos y del modal "Mover a planta…",
  siguiendo el estilo actual.
- Las pruebas:
  - reglas de ausencia (entrada + ausencia, OTRO sin detalle, detalle > 100, quitar otro día);
  - mover con entrada abierta;
  - área de otra planta;
  - el cálculo de la hora de cierre (con turno corto, con turno largo, sin turno);
  - el estado AUSENTE en la pantalla de la app.

## Restricciones

- Igual que en los cambios anteriores: no se hacen commits sin pedirlo, `application.properties` no se sube, los logs
  no llevan datos sensibles (el `detalle` de una ausencia puede ser de salud: no va a los logs).
- Ley 1581: el motivo "Incapacidad médica" y su detalle son datos sensibles de salud. Solo los ven la encargada de la
  planta y los administradores.
