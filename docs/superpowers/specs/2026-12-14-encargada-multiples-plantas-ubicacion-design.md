# Encargada con varias plantas y validación de ubicación — Diseño

Fecha: 2026-12-14 · Proyecto: Orbytek Operativo (Alpha Oil)

## Intención

Una encargada de planta puede tener a cargo varias plantas. Al entrar a la app elige en cuál está, y solo puede
marcar entradas y salidas si está físicamente en esa planta. Así se evita marcar a distancia.

## Objetivos

- Una encargada puede tener varias plantas asignadas desde el panel web.
- La app muestra una pantalla "Mis plantas" después del login; la encargada elige una y trabaja sobre ella.
- Cada marcación lleva la ubicación del celular al momento de la foto, y se valida en la app y en el servidor.
- Fuera del radio de la planta: **no se deja marcar**.
- Ubicación dudosa (precisión mala, permiso negado, GPS sin respuesta): **se deja marcar** y la marcación queda con la
  novedad "ubicación no verificada" para que un administrativo la revise.

## No objetivos

- Rastrear a la encargada de forma continua ni guardar su recorrido.
- Validar la ubicación de los trabajadores (solo la del celular de la encargada).
- Mapas en la app.

## Anti-objetivos

- Que la regla se pueda saltar modificando la app: el servidor es quien decide.
- Que la falta de GPS deje a la planta sin poder marcar: en ese caso se marca con novedad, no se bloquea.

## Enfoques considerados

| Enfoque | A favor | En contra |
| --- | --- | --- |
| **A. Ubicación en cada marcación, validada en app y servidor (elegido)** | Cada marcación tiene su prueba; no se salta modificando la app; sirve para marcaciones sin señal | 1–3 s más por marcación leyendo el GPS |
| B. Validar solo al elegir la planta, válido por unas horas | Marcar es más rápido | Puede validar al llegar y luego marcar desde otro lugar |
| C. Como A pero validando solo en la app | Más simple | El servidor confía en el celular; un GPS falso o una app modificada lo salta |

La encargada eligió **A**.

## Reglas de ubicación (decisión de la encargada + cifras propuestas)

Datos de la planta que ya existen: `latitud`, `longitud`, `radioMetros` (150 por defecto).

Datos que envía la app en cada marcación: `latitud`, `longitud`, `precisionMetros`, `simulada` (Android informa si la
ubicación viene de una app de GPS falso).

| Caso | Resultado |
| --- | --- |
| Precisión ≤ 100 m y distancia ≤ radio + precisión | Se registra, ubicación **VERIFICADA** |
| Precisión ≤ 100 m y distancia > radio + precisión | **Rechazada**: "Estás a X m de la planta. Debes estar en la planta para marcar." |
| `simulada = true` | **Rechazada**: "La ubicación del celular parece simulada." |
| Sin ubicación, permiso negado o precisión > 100 m | Se registra con ubicación **NO_VERIFICADA** y motivo |
| La planta no tiene coordenadas configuradas | Se registra con ubicación **NO_VERIFICADA**, motivo "planta sin ubicación configurada" |

- *Mi propuesta:* umbral de precisión de 100 m y sumar la precisión al radio como tolerancia. Así un GPS normal
  (10–30 m) en el borde de la planta no se rechaza por error.
- *Mi propuesta:* GPS simulado se rechaza, no se marca como novedad.
- Las marcaciones guardadas sin señal llevan la ubicación tomada al momento de la foto y se validan igual al llegar.

## Cómo se construye

### Backend (Spring Boot)

- **Relación encargada ↔ plantas.**
  - `Usuario.planta` (una) pasa a `Usuario.plantas` (varias), con la tabla `usuario_plantas`.
  - Al arrancar, una migración idempotente copia el `planta_id` actual de cada encargada a la tabla nueva.
  - La columna vieja se deja sin uso; se borra en un cambio posterior.
- **Acceso.** `plantaDe(encargada)` se reemplaza por `plantaAsignada(encargada, plantaId)`: verifica que la planta
  esté asignada a ella y activa, y si no, responde 403. `trabajadorDePlanta` no cambia.
- **Endpoints de la encargada.**
  - `GET /encargado/plantas`: sus plantas, con nombre, dirección, coordenadas, radio y conteos del día.
  - `GET /encargado/plantas/{plantaId}`: reemplaza `GET /encargado/planta`, con el mismo contenido para esa planta.
  - Marcar entrada y salida, registro facial y "no autoriza" reciben `plantaId`.
  - Las marcaciones reciben además `latitud`, `longitud`, `precisionMetros` y `simulada`, todos opcionales.
- **Validación.**
  - Un componente `ValidadorUbicacion` calcula la distancia (haversine) y aplica la tabla de reglas.
  - Se ejecuta antes de la verificación facial, para no gastar una llamada a AWS en algo que se va a rechazar.
  - El rechazo es `IllegalArgumentException` → 400 con el mensaje.
- **Marcación.** `MarcacionAsistencia` gana:
  - `estado_ubicacion` (VERIFICADA / NO_VERIFICADA), `latitud`, `longitud`, `precision_metros`, `distancia_metros`,
    `motivo_ubicacion`;
  - `AsistenciaDTO` expone `ubicacionEntrada` y `ubicacionSalida`.
- **Revisión.** La cola de revisión existente (`/asistencia/verificacion`) incluye también las marcaciones con
  ubicación NO_VERIFICADA no revisadas. La misma acción de revisar (aprobar o rechazar con nota) cubre las dos
  novedades de la marcación.
- **Encargadas (admin).** El DTO de crear o editar pasa de `plantaId` a `plantaIds` (al menos una). La lista
  de encargadas de una planta filtra por la relación nueva.
- **Logs:** distancia, precisión y resultado por marcación. Nunca se escriben las coordenadas completas, solo la
  distancia.

### Panel web (Next.js)

- **Plantas → Encargadas.**
  - El formulario permite elegir varias plantas.
  - Una encargada que ya existe se puede asignar a otra planta sin crearla de nuevo, buscándola por correo.
- **Asistencia → Verificación facial** pasa a llamarse "Revisión de marcaciones".
  - Agrega el filtro "Ubicación no verificada".
  - Cada tarjeta muestra la distancia, la precisión y el motivo, y un enlace "Ver en mapa" a Google Maps con las
    coordenadas.
- **Asistencia, vista del día.** Las fotos con ubicación no verificada llevan un indicador, igual que la verificación
  facial.

### App (Flutter)

- **Dependencia:** `geolocator`, con permisos de ubicación "mientras se usa" en Android e iOS y un texto de permiso en
  español.
- **Pantalla "Mis plantas"** después del login:
  - Una tarjeta por planta con nombre, dirección y la distancia actual ("Estás en la planta" o "Estás a 2,3 km"),
    solo como guía.
  - Al tocar una, se abre la pantalla de planta actual con esa planta.
  - *Mi propuesta:* si tiene una sola planta, entra directo, con un botón "Cambiar planta" en la barra.
  - La última planta elegida se recuerda.
- **Al marcar:**
  1. Lee el GPS (hasta 10 s, alta precisión).
  2. Si con precisión ≤ 100 m está claramente fuera del radio, muestra el modal "Estás a X m de la planta" sin
     abrir la cámara.
  3. Si no, abre la cámara.
  4. Envía la foto y la ubicación. El servidor tiene la última palabra.
- **Modales de resultado** (los recién hechos):
  - Los rechazos por ubicación usan el modal "No se registró" con el motivo, sin "Tomar foto de nuevo".
  - Si quedó con novedad, el modal de éxito agrega "Ubicación no verificada: un administrativo la revisará".
- **Cola sin señal:** cada pendiente guarda `plantaId` y la ubicación tomada en la foto. Las pendientes que ya están en
  el celular de la versión anterior se envían con la planta guardada.

## Lo que queda a criterio de quien construye

- Nombres exactos de clases y columnas, y si `ValidadorUbicacion` es un servicio o una clase estática.
- Diseño visual exacto de la pantalla "Mis plantas", siguiendo el estilo de la app.
- Las pruebas: el validador con casos borde (radio, precisión, simulada, sin coordenadas), el acceso a una planta
  no asignada y una prueba de la pantalla "Mis plantas".

## Restricciones

- No guardar ni registrar en logs secretos; las coordenadas solo se guardan en la marcación.
- `application.properties` tiene secretos y no se sube con ellos.
- Ley 1581: la ubicación de la encargada es dato personal. Se usa solo para validar la marcación, no para rastreo.
