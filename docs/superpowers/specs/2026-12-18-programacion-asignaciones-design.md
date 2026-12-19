# Programación de asignaciones por planta (itinerarios) y correos al trabajador

Fecha: 18 de diciembre de 2026 · Estado: borrador para aprobación

## 1. Qué es y por qué

La empresa organiza a su personal enviándolo a distintas plantas según el día ("el trabajador 1 va el lunes a Palermo y el jueves a Funza"). Hoy cada trabajador tiene **una sola planta fija** y "Mover de planta" la cambia para siempre, así que no hay forma de programar ese ir y venir, ni de avisarle al trabajador, ni de dejar registro de qué servicio prestó cada quien en cada planta.

Se quiere:
1. Un módulo de **Programación** con calendario para ir armando y cambiando el itinerario de la empresa.
2. Que **el itinerario mande**: si el martes está asignado a Funza, ese día marca asistencia en Funza, con la encargada de Funza, y sus horas cuentan para Funza.
3. Que el trabajador **reciba su itinerario por correo** (y los cambios), y un **correo de bienvenida** cuando ingresa a la empresa.
4. Un **registro de servicios**: lo asignado frente a lo que efectivamente marcó.

**Éxito:** la administración programa la semana en minutos, cada trabajador sabe a dónde ir, cada encargada ve en su app a quien le toca ese día, y las horas quedan en la planta correcta para reportes y nómina.

**Antiobjetivos:** que programar sea obligatorio para los trabajadores fijos; que un trabajador asignado no pueda marcar porque la app lo busca en su planta fija; perder el registro de lo programado cuando se edita.

## 2. Decisiones tomadas con el usuario

- Módulo con calendario **semana por trabajadores** como vista principal, más una **vista por planta** con los mismos datos.
- La asignación del día **determina dónde marca asistencia** y a qué planta van sus horas.
- Correo de **ingreso** = bienvenida al darlo de alta en Orbytek.
- Se reutiliza el SMTP (Brevo) y el estilo de plantilla con logo del desprendible.

## 3. Enfoques considerados

| Enfoque | Ventaja | Costo | Decisión |
|---|---|---|---|
| A. Semana por trabajadores (filas = trabajadores, columnas = días) | La mejor para organizar a muchos y ver quién está libre | Menos claro para ver la cobertura de una planta | **Elegido** como vista principal |
| B. Mes por planta | Ver cobertura ("¿hay gente suficiente el jueves en Funza?") | Incómodo para programar | Se incluye como **vista por planta** de los mismos datos |
| C. Calendario en la ficha de cada trabajador | Ver su itinerario | Obliga a ir persona por persona | Solo como lista "Próximas asignaciones" en la ficha |

## 4. Diseño

### 4.1 Modelo
**Asignación** (`asignaciones`): trabajador, fecha, planta, turno (de esa planta), nota opcional, creada/actualizada por, `notificadaEn` (última vez que se le envió por correo).
- Única por **(trabajador, fecha)**: una planta por día. *(Mi decisión: simplifica la asistencia y la nómina; si algún día se necesitan dos plantas el mismo día, se amplía.)*
- El turno debe pertenecer a la planta. Al asignar se sugiere: su turno si va a su planta fija; si no, el primer turno activo de la planta destino. Editable.

**Regla base:** los días **sin asignación** el trabajador trabaja en su **planta fija y turno** como hoy. Programar solo es necesario para quien rota.

**Planta efectiva del día** = la de la asignación de esa fecha, o la planta fija. Un único servicio (`ProgramacionService.plantaDelDia(personal, fecha)` → planta + turno) la resuelve y lo usan todos los puntos de abajo.

### 4.2 Conexión con lo existente
- **App de la encargada:** la lista de una planta para el día = sus trabajadores fijos **sin asignación a otra planta ese día** + los **asignados a esa planta ese día**. El control de acceso (`AccesoEncargada`) permite marcar a quien tenga esa planta como planta efectiva del día.
- **Marcar entrada (app):** la planta de la asistencia, la validación de ubicación y el turno (inicio/fin programado, tardanza) salen de la planta efectiva del día.
- **Lector de huella:** la asistencia se registra en la sede del lector (como hoy). Si el trabajador estaba asignado a otra planta ese día, la marcación queda con nota "Asignado a X ese día" para revisión. *(Mi decisión.)*
- **Ausentes del día y faltas de nómina:** un día asignado sin asistencia es falta; los días no asignados siguen la regla actual (días laborales del turno fijo o lunes a sábado).
- **Reportes y nómina por planta:** ya usan la planta guardada en cada asistencia, así que funcionan sin cambios.
- **Ausencia registrada** en un día asignado: se permite guardar la asignación con advertencia visible.

### 4.3 Pantalla "Programación" (módulo nuevo `PROGRAMACION` en permisos)
- **Semana por trabajadores:** selector de semana (lunes a domingo), filtros por planta fija, área, cargo y búsqueda. Cada celda muestra planta + turno corto, o "Fija · Planta X" en gris si no hay asignación. Clic en la celda: elegir planta y turno, o "quitar asignación". Selección de varias celdas de un trabajador para asignar en bloque.
- **Copiar semana anterior** (solo celdas vacías de la semana actual; no pisa lo ya programado).
- **Vista por planta:** elegir planta y semana; por día, la lista de quién está (fijos + asignados) con su turno.
- **Enviar itinerarios:** botón que envía el correo a cada trabajador con cambios desde el último envío (ver 4.4). Indicador por trabajador: "pendiente de avisar".
- Días pasados: solo lectura (son registro). Hoy y en adelante: editables.
- Tablas paginadas (regla del panel).

### 4.4 Correos
- **Itinerario:** se envía al pulsar **"Enviar itinerarios"** de la semana, no en cada clic. *(Mi decisión: evita decenas de correos mientras se organiza la semana.)* Contiene los días de esa semana con planta, dirección, turno y nota; marca qué cambió desde el último envío. Solo a quien tiene correo; quien no tiene queda listado como "sin correo".
- **Bienvenida:** al crear el trabajador (si tiene correo): saludo, cargo, planta fija, turno, contacto de la empresa. Se envía después de guardar; si falla el envío, el alta no se revierte y queda en el log.
- Ambos con la plantilla HTML con logo (misma línea gráfica del desprendible), texto alterno plano y Reply-To de la empresa. Logs sin contenido del correo, con el destinatario enmascarado.

### 4.5 Registro de servicios
En la vista por planta y en un reporte por rango: por trabajador y día, **asignado** (planta/turno) frente a **cumplido** (asistencia marcada en esa planta, horas). Estados: cumplido, no asistió, marcó en otra planta.

## 5. Fuera de alcance (por ahora)
- Notificaciones push a la app del trabajador.
- Asignar dos plantas el mismo día.
- Plantillas de rotación automática (p. ej. "cada 2 semanas").
- Confirmación de lectura del itinerario por el trabajador.

## 6. Lo que queda al implementador
- Orden de las tareas (sugerido: modelo + `plantaDelDia` → asistencia/encargada → pantalla → correos → registro de servicios).
- Diseño visual fino de la grilla, respetando el estilo del panel.
- Índices y consultas para la semana (por fecha y por planta).
