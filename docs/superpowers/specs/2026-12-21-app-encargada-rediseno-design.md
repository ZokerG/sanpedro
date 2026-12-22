# Rediseño de la app de la encargada (logisticos_app)

Fecha: 2026-12-21 · Estado: borrador para aprobación

## Intención

La app con la que la encargada de planta registra la asistencia de los trabajadores se ve anticuada: los modales son los
de Material sin personalizar, casi no hay animaciones y la marca está desactualizada (rojo y "Orbytek Operativo" fijos,
mientras el panel ya es "Alpha Digital" en azul). Se quiere una app **minimalista, muy profesional e innovadora**, que se
sienta parte del mismo producto que el panel web.

Donde más se debe notar la innovación es en **la marcación con la cámara: rápida y moderna**. El **login** debe ser
**fácil**.

## Objetivos

1. La app toma la **marca del panel**: nombre comercial, logo y color principal de `GET /api/configuracion/marca` (y
   `/marca/logo`), igual que la web. Se guarda en el teléfono para arrancar ya con ella y funcionar sin señal.
2. **Marcación en un toque**, con captura automática del rostro y sin ventanas de espera (detalle abajo).
3. **Login fácil**: recordar el último correo, ver u ocultar la contraseña, avance con el teclado, autocompletado del
   teléfono y errores claros junto al campo.
4. **Modales nuevos** con `wolt_modal_sheet` y **animaciones** con `flutter_animate` en todo el recorrido: arranque →
   login → mis plantas → planta → marcación y registro facial → ausencia → cambio de contraseña.
5. Un solo **sistema visual** (colores, tipografía, espaciado, radios, sombras y movimiento) aplicado a todas las pantallas.

## No objetivos

- No cambia la lógica de negocio: reglas de marcación, cola sin señal, validación del servidor, ubicación y registro
  facial (autorización → firma → fotos) siguen igual.
- No cambia el backend: el endpoint de marca ya existe y es público.
- No se agregan funciones nuevas (huella del teléfono para entrar, modo oscuro, nuevas pantallas).
- No se actualiza Flutter (3.38.9 instalado).

## Anti-objetivos (sería un fracaso aunque funcione)

- Que marcar tome más toques o más tiempo que hoy.
- Que la captura automática tome fotos malas: borrosas, de perfil o sin rostro. Debe ser al menos tan confiable como la
  validación actual con ML Kit.
- Que la app se vea como una plantilla o como otra marca: pintada toda de azul, con efectos recargados o con animaciones
  que hagan esperar.
- Que con mala señal la app se trabe esperando la marca o el logo.

## Restricciones

- Flutter 3.38.9 / Dart 3.10.8. Las últimas versiones de `wolt_modal_sheet` (0.12) y `animations` (3.0) piden Flutter
  3.44: se fijan las versiones anteriores compatibles que resuelva `flutter pub`.
- Teléfonos Android de gama media en planta, a veces con mala señal y mucha luz.
- El **ícono del teléfono** no puede venir del servidor: se cambia una vez, al compilar, con el logo de Alpha (llama en
  el cuadro azul).
- Los estados (verde = dentro/verificado, ámbar = ausencia/pendiente, rojo = error) son fijos para que se entiendan con
  cualquier color de marca.
- Deben seguir pasando las pruebas existentes (`test/planta_screen_test.dart`, `mis_plantas_screen_test.dart`), con los
  ajustes de textos que exija el rediseño.

## Enfoques considerados

- **A. Solo Flutter, sin librerías:** cero dependencias, pero más código propio y contradice el pedido de usar librerías.
- **B. Pocas librerías con estilo propio (elegido):** `wolt_modal_sheet` (modales de varias páginas), `flutter_animate`
  (animaciones) y `animations` (transiciones entre pantallas), con colores, tipografía y componentes nuestros encima.
  Rápido, profesional y la app se ve como Alpha, no como un kit.
- **C. Kit completo de componentes (`shadcn_ui`/`forui`):** consistente de entrada, pero obliga a migrar todo y la app se
  ve como el kit.

Se eligió **B** porque cumple lo de las librerías y deja el aspecto bajo control propio.

## Decisiones de diseño

### Sistema visual

- **Base neutra y clara**: fondo casi blanco, superficies blancas, grises cálidos para bordes y texto secundario.
- **Acento = color principal de la marca** (hoy `#1623D4`), solo en el botón principal, el elemento activo, el foco y
  los indicadores de progreso.
- **Texto y títulos en azul marino casi negro**, el del texto del logo.
- **Tipografía**: una condensada tipo **Barlow Condensed** para títulos y números grandes (contadores, horas) e
  **Inter** para el resto. Ambas por `google_fonts`, que ya está en el proyecto.
- El logo va sobre superficies blancas, porque viene en JPG con fondo blanco. Si llega un PNG transparente o un SVG, se
  usa ese.
- El nombre fijo "Orbytek Operativo" se reemplaza por el nombre comercial que llega del servidor (con un valor por
  defecto si aún no hay marca guardada).

### Marca dinámica

- Al arrancar se usa la marca guardada en el teléfono (nombre, color y logo en caché). En segundo plano se consulta el
  servidor; si cambió, se actualiza y se guarda. Nunca se bloquea el arranque esperando la red.
- El logo se descarga y se guarda en disco; se vuelve a pedir solo si cambia `logoVersion`.

### Login

- Logo con la llama, el nombre comercial y dos campos.
- Recuerda el último correo; si existe, el foco va directo a la contraseña.
- Botón para ver u ocultar la contraseña; teclado de correo; acción "Siguiente" → "Ingresar"; `AutofillGroup` con
  pistas de correo y contraseña.
- Errores bajo el campo correspondiente, no en ventanas; el botón muestra carga mientras se envía.

### Marcación con la cámara

1. **Un toque**: al tocar al trabajador se abre la cámara de inmediato. La ubicación se lee **en paralelo**; si sale
   claramente lejos (misma regla de hoy, `_distanciaFuera`), se avisa sobre la cámara y no se toma la foto.
2. **Captura automática**: la detección de rostro de ML Kit corre en vivo sobre la vista previa. Con un solo rostro
   centrado, de frente y estable durante un instante, una guía ovalada completa su borde en menos de un segundo y se
   toma la foto. Se valida igual que hoy (`_validarRostro`) y, si no pasa, se indica por qué y se sigue intentando. El
   botón manual queda como respaldo.
3. **Sin pantalla de revisión** "Repetir / Registrar".
4. **Regreso inmediato**: confirmación animada de ~1 s sobre la cámara y vuelta sola a la lista. La marcación sale por
   la cola existente y la **tarjeta del trabajador** muestra el estado: "Verificando…" → "Verificado ✓", "Pendiente de
   envío" (sin señal) o el error con "Reintentar".
5. Los rechazos del servidor (rostro no coincide, fuera de la planta) se muestran en la tarjeta o sobre la cámara, con
   reintento donde aplique, igual que las reglas actuales de `_mostrarRechazo`.

### Modales (`wolt_modal_sheet`)

Todos los diálogos y hojas inferiores actuales pasan a un mismo estilo de hoja, con encabezado, cuerpo y acciones fijas
abajo:

- **Registro facial**: un solo modal de tres páginas (autorización → firma → fotos) con transición entre páginas, en vez
  de la pantalla con pasos actual.
- Ausencia, cambio de contraseña, "el trabajador no autoriza", quitar o cerrar sesión y confirmaciones.
- La espera de ubicación y la de "Verificando identidad…" desaparecen por el nuevo flujo.

### Animaciones (`flutter_animate` y `animations`)

- Lista de trabajadores y de plantas: entrada escalonada corta.
- Cambios de estado de una tarjeta: transición de color e ícono, sin saltos de diseño.
- Contadores ("dentro", "faltan") que cuentan hasta el valor nuevo.
- Transiciones entre pantallas: un solo estilo (deslizar con desvanecimiento) en toda la app.
- Duraciones cortas (150–350 ms, ~1 s para la confirmación de marcación). Se respeta "reducir movimiento" del sistema.

### Ícono y arranque

- Ícono del teléfono con la llama de Alpha (`flutter_launcher_icons`, ya configurado), fondo adaptativo en el azul de la
  marca.
- Pantalla de arranque con el logo guardado y una entrada suave.

## Lo que queda a criterio de quien implemente

- Versiones exactas compatibles de las tres librerías.
- Valores finos de la captura automática (tamaño mínimo del rostro, ángulo máximo, tiempo de estabilidad, cada cuántos
  cuadros se analiza), siempre que no empeore la calidad de las fotos frente a la validación actual.
- Organización de los componentes compartidos (botón, tarjeta, campo, encabezado de hoja) y de los tokens de diseño.
- Textos de ayuda y microcopias, en el tono actual de la app (español claro, tuteo).
