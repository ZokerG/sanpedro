# Rediseño de la app de la encargada — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Renovar `logisticos_app` con la marca del panel, marcación en un toque con captura automática, login fácil, modales `wolt_modal_sheet` y animaciones `flutter_animate`/`animations`.

**Architecture:** Un `Marca` cargado del servidor (y guardado en el teléfono) alimenta un `ThemeData` construido sobre tokens propios. Los componentes compartidos (botón, campo, hoja, confirmación, ruta animada) viven en `lib/core/widgets`. La lógica nueva y comprobable va en clases puras (`EvaluadorRostro`, `MarcacionesEnCurso`, `MarcaService`) y las pantallas solo la dibujan.

**Tech Stack:** Flutter 3.38.9 / Dart 3.10.8, `wolt_modal_sheet`, `flutter_animate`, `animations`, `google_fonts`, `google_mlkit_face_detection`, `camera`, `shared_preferences`, `http` (`package:http/testing.dart` para pruebas).

**Spec:** `docs/superpowers/specs/2026-12-21-app-encargada-rediseno-design.md`

## Global Constraints

- No actualizar Flutter. Agregar las librerías con `flutter pub add wolt_modal_sheet flutter_animate animations`, que elige las últimas versiones compatibles con Flutter 3.38.9 (las más nuevas, `wolt_modal_sheet` 0.12 y `animations` 3.0, piden 3.44).
- No cambia la lógica de negocio (reglas de marcación, `ColaMarcaciones`, validación del servidor, ubicación, registro facial autorización → firma → fotos) ni el backend.
- Marca: `GET /api/configuracion/marca` → `{"nombreComercial","colorPrimario":"#RRGGBB","colorBarra","logoVersion"}`; logo en `GET /api/configuracion/marca/logo`. Ambos públicos.
- El color de marca es solo acento: botón principal, elemento activo, foco e indicadores. Fondo casi blanco, superficies blancas, texto azul marino casi negro.
- Colores de estado fijos: verde = dentro/verificado, ámbar = ausencia/pendiente, rojo = error.
- Tipografía: Barlow Condensed (títulos y números grandes) e Inter (resto), por `google_fonts`.
- Duraciones 150–350 ms; la confirmación de marcación dura ~1 s. Con `MediaQuery.disableAnimations` activo, sin animaciones decorativas.
- Español claro, tuteo, como la app actual.
- Sin commits: el usuario los hace. Los pasos de "Checkpoint" solo verifican.
- Línea base: 6 pruebas, 5 pasan; `test/widget_test.dart` ya falla porque la app arranca en el splash y no en el login (se corrige en la Tarea 4).

## Review Focus

1. Primera instalación sin señal, sin marca guardada → la app arranca con la marca por defecto y se puede usar (prueba en la Tarea 2).
2. Dos rostros en cuadro, o un rostro de perfil o pequeño → la captura automática no dispara (pruebas en la Tarea 6).
3. Tocar dos veces seguidas al mismo trabajador mientras su marcación se envía → no se crea una segunda marcación (prueba en la Tarea 7).
4. Salir de la pantalla de la planta mientras una marcación sigue enviándose → no hay error por `setState` tras `dispose`, y el resultado se ve al volver (prueba en la Tarea 7).
5. "Reducir movimiento" activo en el teléfono → las listas y tarjetas aparecen sin animación (prueba en la Tarea 3).

---

### Task 1: Librerías, tokens y tema construido sobre la marca

**Files:**
- Modify: `pubspec.yaml` (las tres librerías)
- Create: `lib/core/theme/tokens.dart`
- Modify: `lib/core/theme/app_colors.dart`, `lib/core/theme/app_theme.dart`, `lib/core/theme/app_text_styles.dart`
- Test: `test/theme_test.dart`

**Interfaces:**
- Produces:
  - `class AppColors` con `fondo` `#FAFAF8`, `superficie` blanco, `borde` `#E7E5E0`, `textoSecundario` `#6B7280`, `marino` `#0B1640`, `dentro` `#15803D`, `pendiente` `#B45309`, `error` `#B91C1C`. Elimina los colores rojo/beige de la marca vieja, o los deja `@Deprecated` hasta la Tarea 9.
  - `class AppTokens`: radios `r8`, `r12`, `r20`; espacios `s4`…`s32`; duraciones `rapida` 150 ms, `media` 250 ms, `lenta` 350 ms, `confirmacion` 1000 ms.
  - `AppTheme.build(Color acento) → ThemeData`: `colorScheme.primary == acento`, `scaffoldBackgroundColor == AppColors.fondo`, títulos en Barlow Condensed, cuerpo en Inter, botón elevado de alto mínimo 52.
  - `AppTextStyles`: `titulo`, `subtitulo`, `cuerpo`, `etiqueta`, `numero` (Barlow Condensed, tabular).

- [ ] **Step 1: Agregar las librerías**

Run: `flutter pub add wolt_modal_sheet flutter_animate animations`
Expected: `Changed N dependencies!` sin errores de resolución.

- [ ] **Step 2: Escribir la prueba que falla**

```dart
test('el tema usa el color de la marca como primario', () {
  final t = AppTheme.build(const Color(0xFF1623D4));
  expect(t.colorScheme.primary, const Color(0xFF1623D4));
  expect(t.scaffoldBackgroundColor, AppColors.fondo);
});
test('el botón principal mide al menos 52 de alto', () {
  final t = AppTheme.build(const Color(0xFF1623D4));
  final min = t.elevatedButtonTheme.style!.minimumSize!.resolve({})!;
  expect(min.height, greaterThanOrEqualTo(52));
});
```

Desactivar las descargas de fuentes en las pruebas con `GoogleFonts.config.allowRuntimeFetching = false` en `setUpAll`, si hace falta.

- [ ] **Step 3: Verificar que falla**

Run: `flutter test test/theme_test.dart`
Expected: FAIL (`AppTheme.build` no existe).

- [ ] **Step 4: Implementar tokens, colores, estilos y `AppTheme.build`**

`ColorScheme.fromSeed(seedColor: acento)` y luego `.copyWith(primary: acento, surface: AppColors.superficie)`, para que el primario sea exactamente el de la marca. El AppBar queda claro (superficie blanca, texto marino), sin fondo de color.

- [ ] **Step 5: Verificar que pasa**

Run: `flutter test test/theme_test.dart`
Expected: PASS.

- [ ] **Step 6: Checkpoint** — `flutter analyze` sin errores nuevos.

---

### Task 2: Marca dinámica (modelo, servicio y estado)

**Files:**
- Create: `lib/models/marca.dart`, `lib/services/marca_service.dart`
- Modify: `lib/services/api_client.dart` (agregar `getBytes`), `lib/state/app_state.dart`, `lib/main.dart`, `lib/core/config/brand_config.dart`, `lib/core/widgets/brand_logo.dart`
- Test: `test/marca_test.dart`

**Interfaces:**
- Consumes: `AppTheme.build(Color)` (Tarea 1).
- Produces:
  - `class Marca { String nombreComercial; Color colorPrimario; int? logoVersion; String? logoRuta; }` con `Marca.defecto` (`'Alpha Digital'`, `0xFF1623D4`), `factory Marca.fromJson(Map)`, `Map toJson()`. Un hexadecimal inválido usa `Marca.defecto.colorPrimario`.
  - `ApiClient.getBytes(String path) → Future<Uint8List>`.
  - `MarcaService(ApiClient api, {SharedPreferences? prefs, Directory? carpeta})`: `Future<Marca> guardada()` (lee el teléfono o devuelve `Marca.defecto`) y `Future<Marca?> actualizar(Marca actual)`, que consulta el servidor, guarda y devuelve la nueva marca, o `null` si no cambió o no hay red. Nunca lanza errores. Descarga el logo a `carpeta/logo_marca` solo si cambió `logoVersion`.
  - `AppStateController.marca` (getter) y `Future<void> cargarMarca()`: aplica `guardada()` y lanza `actualizar()` sin esperarlo. Notifica a los oyentes al cambiar.
  - `BrandLogo({double alto})`: dibuja `File(marca.logoRuta)` si existe; si no, el asset local.

- [ ] **Step 1: Escribir las pruebas que fallan**

```dart
test('lee el color hexadecimal del servidor', () {
  final m = Marca.fromJson({'nombreComercial': 'Alpha Digital', 'colorPrimario': '#1623D4', 'logoVersion': 7});
  expect(m.colorPrimario, const Color(0xFF1623D4));
  expect(m.logoVersion, 7);
});
test('un color inválido usa el de por defecto', () {
  expect(Marca.fromJson({'nombreComercial': 'X', 'colorPrimario': 'azul'}).colorPrimario, Marca.defecto.colorPrimario);
});
test('sin red y sin marca guardada arranca con la de por defecto', () async {
  final api = ApiClient(client: MockClient((_) async => throw const SocketException('sin red')));
  final s = MarcaService(api, prefs: await _prefsVacias(), carpeta: Directory.systemTemp.createTempSync());
  final g = await s.guardada();
  expect(g.nombreComercial, 'Alpha Digital');
  expect(await s.actualizar(g), isNull);
});
test('no vuelve a descargar el logo si logoVersion no cambió', () async {
  var pedidosLogo = 0;
  final api = ApiClient(client: MockClient((r) async {
    if (r.url.path.endsWith('/logo')) { pedidosLogo++; return http.Response.bytes([1, 2, 3], 200); }
    return http.Response('{"nombreComercial":"Alpha Digital","colorPrimario":"#1623D4","logoVersion":5}', 200);
  }));
  final s = MarcaService(api, prefs: await _prefsVacias(), carpeta: Directory.systemTemp.createTempSync());
  final m1 = await s.actualizar(await s.guardada());
  await s.actualizar(m1!);
  expect(pedidosLogo, 1);
});
```

`_prefsVacias()` usa `SharedPreferences.setMockInitialValues({})`.

- [ ] **Step 2: Verificar que fallan**

Run: `flutter test test/marca_test.dart`
Expected: FAIL (`Marca` no existe).

- [ ] **Step 3: Implementar el modelo, `getBytes`, `MarcaService` y `cargarMarca`**

En `main.dart`, `MaterialApp.theme` pasa a `AppTheme.build(controller.marca.colorPrimario)` y `title` a `controller.marca.nombreComercial`. `ListenableBuilder` o el propio `InheritedNotifier` reconstruyen el tema cuando llega una marca nueva. `cargarMarca()` se llama en `initState` de `_LogisticosAppState`. `BrandConfig` conserva solo la ruta del asset de respaldo; los textos con "Orbytek" salen de `marca.nombreComercial`.

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test test/marca_test.dart test/theme_test.dart`
Expected: PASS.

- [ ] **Step 5: Checkpoint** — `grep -rn "Orbytek" lib` solo devuelve comentarios o nada.

---

### Task 3: Componentes compartidos (hojas, confirmación, botón, campo, rutas y movimiento)

**Files:**
- Create: `lib/core/widgets/hoja.dart`, `lib/core/widgets/boton_principal.dart`, `lib/core/widgets/campo_texto.dart`, `lib/core/widgets/ruta_app.dart`, `lib/core/widgets/movimiento.dart`
- Test: `test/componentes_test.dart`

**Interfaces:**
- Consumes: `AppTokens`, `AppColors`, `AppTextStyles` (Tarea 1).
- Produces:
  - `Future<T?> mostrarHoja<T>(BuildContext, {required String titulo, required WidgetBuilder cuerpo, List<Widget> acciones = const []})`: una página de `WoltModalSheet` con encabezado, cuerpo desplazable y acciones fijas abajo.
  - `Future<T?> mostrarHojaPaginas<T>(BuildContext, {required List<WoltModalSheetPage> Function(BuildContext, ValueNotifier<int> pagina) paginas})`: varias páginas que avanzan cambiando `pagina.value`.
  - `Future<bool> confirmar(BuildContext, {required String titulo, required String mensaje, required String accion, bool destructiva = false})`: devuelve `false` al cancelar o cerrar.
  - `BotonPrincipal({required String texto, VoidCallback? alPresionar, bool cargando = false, IconData? icono})`: muestra un indicador y queda deshabilitado mientras `cargando`.
  - `CampoTexto({...})`: envoltura de `TextFormField` con etiqueta arriba y error debajo.
  - `Route<T> rutaApp<T>(Widget pantalla)`: `SharedAxisTransition` horizontal de `animations`, en `AppTokens.lenta`.
  - `bool animacionesActivas(BuildContext)` → `!MediaQuery.of(context).disableAnimations`.
  - `extension EntradaEscalonada on Widget { Widget entrada(BuildContext c, {int indice = 0}) }`: `flutter_animate` con fade + slideY, 30 ms × índice. Devuelve el widget sin animar si `!animacionesActivas(c)`.

- [ ] **Step 1: Escribir las pruebas que fallan**

```dart
testWidgets('confirmar devuelve true al aceptar y false al cancelar', (t) async {
  late BuildContext ctx;
  await t.pumpWidget(MaterialApp(theme: AppTheme.build(const Color(0xFF1623D4)),
      home: Builder(builder: (c) { ctx = c; return const SizedBox(); })));
  final f1 = confirmar(ctx, titulo: 'Quitar', mensaje: '¿Seguro?', accion: 'Quitar', destructiva: true);
  await t.pumpAndSettle();
  await t.tap(find.text('Quitar').last);
  await t.pumpAndSettle();
  expect(await f1, isTrue);
  final f2 = confirmar(ctx, titulo: 'Quitar', mensaje: '¿Seguro?', accion: 'Quitar');
  await t.pumpAndSettle();
  await t.tap(find.text('Cancelar'));
  await t.pumpAndSettle();
  expect(await f2, isFalse);
});
testWidgets('BotonPrincipal cargando no responde al toque', (t) async {
  var toques = 0;
  await t.pumpWidget(MaterialApp(home: Scaffold(body: BotonPrincipal(texto: 'Ingresar', cargando: true, alPresionar: () => toques++))));
  await t.tap(find.byType(BotonPrincipal));
  expect(toques, 0);
  expect(find.byType(CircularProgressIndicator), findsOneWidget);
});
testWidgets('con reducir movimiento la entrada no anima', (t) async {
  await t.pumpWidget(MaterialApp(home: MediaQuery(data: const MediaQueryData(disableAnimations: true),
      child: Builder(builder: (c) => const Text('Ana').entrada(c)))));
  expect(find.byType(Animate), findsNothing);
});
```

- [ ] **Step 2: Verificar que fallan**

Run: `flutter test test/componentes_test.dart`
Expected: FAIL (los símbolos no existen).

- [ ] **Step 3: Implementar los cinco archivos**

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test test/componentes_test.dart`
Expected: PASS.

- [ ] **Step 5: Checkpoint** — `flutter analyze` sin errores nuevos.

---

### Task 4: Login fácil

**Files:**
- Modify: `lib/features/auth/screens/login_screen.dart`, `lib/services/auth_service.dart`
- Modify: `test/widget_test.dart` (corregir la prueba de humo que ya fallaba)
- Test: `test/login_screen_test.dart`

**Interfaces:**
- Consumes: `CampoTexto`, `BotonPrincipal`, `BrandLogo`, `AppStateController.marca` (Tareas 2–3).
- Produces: `AuthService.ultimoCorreo() → Future<String?>`; el login exitoso guarda el correo con la clave `ultimo_correo`.

- [ ] **Step 1: Escribir las pruebas que fallan**

```dart
testWidgets('recuerda el último correo y pone el foco en la contraseña', (t) async {
  SharedPreferences.setMockInitialValues({'ultimo_correo': 'ana@alpha.com'});
  await t.pumpWidget(_app(const LoginScreen()));
  await t.pumpAndSettle();
  expect(find.text('ana@alpha.com'), findsOneWidget);
  final clave = t.widget<EditableText>(find.descendant(of: find.byKey(const Key('campo-clave')), matching: find.byType(EditableText)));
  expect(clave.focusNode.hasFocus, isTrue);
});
testWidgets('sin datos muestra el error junto al campo, sin ventana', (t) async {
  SharedPreferences.setMockInitialValues({});
  await t.pumpWidget(_app(const LoginScreen()));
  await t.tap(find.text('Ingresar'));
  await t.pumpAndSettle();
  expect(find.text('Escribe tu correo'), findsOneWidget);
  expect(find.byType(Dialog), findsNothing);
});
testWidgets('el ojo muestra y oculta la contraseña', (t) async {
  SharedPreferences.setMockInitialValues({});
  await t.pumpWidget(_app(const LoginScreen()));
  EditableText clave() => t.widget(find.descendant(of: find.byKey(const Key('campo-clave')), matching: find.byType(EditableText)));
  expect(clave().obscureText, isTrue);
  await t.tap(find.byKey(const Key('ver-clave')));
  await t.pump();
  expect(clave().obscureText, isFalse);
});
```

`_app(w)` envuelve en `AppState(controller: AppStateController(), child: MaterialApp(home: w))`.

En `widget_test.dart`, cambiar la verificación a `expect(find.byType(LoginScreen), findsOneWidget)` después de `pumpAndSettle`, sin sesión guardada (`SharedPreferences.setMockInitialValues({})`). Si Firebase impide montar `LogisticosApp`, montar `SplashScreen` dentro de `AppState`.

- [ ] **Step 2: Verificar que fallan**

Run: `flutter test test/login_screen_test.dart test/widget_test.dart`
Expected: FAIL.

- [ ] **Step 3: Rehacer `LoginScreen`**

Estructura: `BrandLogo` y `marca.nombreComercial` arriba (entrada escalonada), un `AutofillGroup` con correo (`Key('campo-correo')`, `TextInputType.emailAddress`, `TextInputAction.next`, `autofillHints: [AutofillHints.email]`) y clave (`Key('campo-clave')`, `TextInputAction.done`, `autofillHints: [AutofillHints.password]`, sufijo `Key('ver-clave')`) y `BotonPrincipal('Ingresar', cargando:)`. Validaciones: "Escribe tu correo", "Escribe tu contraseña". El error del servidor va bajo el campo de la clave, no en `SnackBar` ni diálogo. `TextInput.finishAutofillContext()` al entrar. La navegación usa `rutaApp`.

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test test/login_screen_test.dart test/widget_test.dart`
Expected: PASS.

- [ ] **Step 5: Checkpoint** — `flutter test` completo: todo en verde.

---

### Task 5: Arranque y "Mis plantas"

**Files:**
- Modify: `lib/features/splash/splash_screen.dart`, `lib/features/plantas/mis_plantas_screen.dart`
- Test: `test/mis_plantas_screen_test.dart` (ajustar textos si cambian)

**Interfaces:**
- Consumes: `BrandLogo`, `entrada()`, `rutaApp`, `AppTextStyles` (Tareas 1–3).

- [ ] **Step 1: Ajustar las pruebas a los textos nuevos** (si cambian) y agregar:

```dart
testWidgets('cada planta muestra trabajadores y en turno', (tester) async {
  await _montar(tester, [_planta('Planta Norte', trabajadores: 8, enTurno: 3)]);
  expect(find.textContaining('8'), findsWidgets);
  expect(find.textContaining('3 en turno'), findsOneWidget);
});
```

- [ ] **Step 2: Verificar que falla o pasa por la razón correcta**

Run: `flutter test test/mis_plantas_screen_test.dart`

- [ ] **Step 3: Rediseñar**

- **Splash:** fondo blanco, `BrandLogo` con fade y escala (0.96 → 1) y pase al login o a las plantas con `rutaApp`.
- **Mis plantas:** saludo en Barlow Condensed y tarjetas blancas con borde fino y radio `r12`. El nombre de la planta, los trabajadores, las personas en turno y la distancia van en filas limpias, con entrada escalonada. El cerrar sesión y el cambio de contraseña usan `confirmar` y `mostrarHoja`. Se conserva toda la lógica de ubicación y la entrada directa con una sola planta.

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test test/mis_plantas_screen_test.dart`
Expected: PASS.

- [ ] **Step 5: Checkpoint** — `flutter test` completo en verde.

---

### Task 6: Captura automática del rostro

**Files:**
- Create: `lib/features/captura/evaluador_rostro.dart`
- Modify: `lib/features/captura/captura_rostro_screen.dart`
- Test: `test/evaluador_rostro_test.dart`

**Interfaces:**
- Produces:
  - `class RostroDetectado { Rect caja; double? yaw; double? roll; }`
  - `enum EstadoEncuadre { sinRostro, variosRostros, lejos, descentrado, deLado, estable, listo }`
  - `class EvaluadorRostro { EvaluadorRostro({Duration estabilidad = const Duration(milliseconds: 600)}); EstadoEncuadre evaluar(List<RostroDetectado> rostros, Size cuadro, Duration marca); double get progreso; void reiniciar(); }`
    - Reglas: exactamente 1 rostro; ancho de la caja ≥ 35 % del ancho del cuadro; centro de la caja a ≤ 15 % del centro del cuadro (en cada eje, relativo al tamaño); `|yaw| ≤ 12` y `|roll| ≤ 12` (null cuenta como válido). Si todo se cumple sin interrupción durante `estabilidad` → `listo`; mientras tanto → `estable`, con `progreso` de 0 a 1. Cualquier falla reinicia el tiempo.
    - `String mensaje(EstadoEncuadre)`: "Mira a la cámara", "Solo una persona en cuadro", "Acércate", "Centra el rostro", "Mira de frente", "No te muevas…", "¡Listo!".
  - `CapturaRostroScreen({required String titulo, required String nombre, Future<String?>? rechazoUbicacion})`: devuelve la ruta de la foto comprimida, o `null`. Si `rechazoUbicacion` resuelve con un mensaje no nulo, lo muestra sobre la cámara, no captura y ofrece "Volver".

- [ ] **Step 1: Escribir las pruebas que fallan**

```dart
const cuadro = Size(480, 640);
RostroDetectado r({double x = 240, double y = 320, double ancho = 200, double? yaw = 0}) =>
    RostroDetectado(caja: Rect.fromCenter(center: Offset(x, y), width: ancho, height: ancho * 1.2), yaw: yaw, roll: 0);

test('un rostro centrado y quieto 600 ms queda listo', () {
  final e = EvaluadorRostro();
  expect(e.evaluar([r()], cuadro, Duration.zero), EstadoEncuadre.estable);
  expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 300)), EstadoEncuadre.estable);
  expect(e.progreso, closeTo(0.5, 0.05));
  expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 600)), EstadoEncuadre.listo);
});
test('dos rostros nunca disparan', () {
  final e = EvaluadorRostro();
  for (var ms = 0; ms <= 2000; ms += 100) {
    expect(e.evaluar([r(), r(x: 100)], cuadro, Duration(milliseconds: ms)), EstadoEncuadre.variosRostros);
  }
});
test('lejos, descentrado o de lado no disparan', () {
  final e = EvaluadorRostro();
  expect(e.evaluar([r(ancho: 120)], cuadro, Duration.zero), EstadoEncuadre.lejos);
  expect(e.evaluar([r(x: 380)], cuadro, Duration.zero), EstadoEncuadre.descentrado);
  expect(e.evaluar([r(yaw: 25)], cuadro, Duration.zero), EstadoEncuadre.deLado);
});
test('moverse reinicia la cuenta', () {
  final e = EvaluadorRostro();
  e.evaluar([r()], cuadro, Duration.zero);
  e.evaluar([r()], cuadro, const Duration(milliseconds: 500));
  e.evaluar([r(yaw: 30)], cuadro, const Duration(milliseconds: 550));
  expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 700)), EstadoEncuadre.estable);
  expect(e.progreso, lessThan(0.5));
});
test('sin rostro', () {
  expect(EvaluadorRostro().evaluar([], cuadro, Duration.zero), EstadoEncuadre.sinRostro);
});
```

- [ ] **Step 2: Verificar que fallan**

Run: `flutter test test/evaluador_rostro_test.dart`
Expected: FAIL.

- [ ] **Step 3: Implementar `EvaluadorRostro`**

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test test/evaluador_rostro_test.dart`
Expected: PASS.

- [ ] **Step 5: Rehacer `CapturaRostroScreen` con el análisis en vivo**

- `camera.startImageStream`: analizar 1 de cada 3 cuadros, sin solapar análisis (bandera `_analizando`). Convertir `CameraImage` a `InputImage` con la rotación del sensor (NV21 en Android, BGRA8888 en iOS), según la guía de `google_mlkit_face_detection`. Mapear `Face` a `RostroDetectado`.
- Al llegar a `listo`: `stopImageStream`, `takePicture` y luego los mismos `_validarRostro` + `_comprimir` de hoy. Si la validación falla, mostrar el motivo, `reiniciar()` y reanudar el análisis.
- Si la foto es válida: confirmación animada (check con escala y el nombre) durante `AppTokens.confirmacion` y `Navigator.pop(ruta)`.
- Visual: vista previa a pantalla completa, máscara oscura con un óvalo recortado, borde del óvalo que se llena con `progreso` en el color de marca y mensaje de `mensaje(estado)` abajo. Botón manual de respaldo (captura con el flujo actual) y botón para cambiar de cámara. Se elimina la pantalla "Repetir / Registrar".

- [ ] **Step 6: Checkpoint** — `flutter test` completo en verde; `flutter analyze` sin errores nuevos. Prueba manual en un teléfono: la foto se toma sola con un rostro de frente y no se toma con dos personas en cuadro.

---

### Task 7: Marcación en un toque y estado en la tarjeta

**Files:**
- Create: `lib/features/planta/marcaciones_en_curso.dart`, `lib/features/planta/widgets/tarjeta_trabajador.dart`, `lib/features/planta/widgets/contadores.dart`
- Modify: `lib/features/planta/screens/planta_screen.dart` (sacar `_TarjetaTrabajador`, `_Contador`, `_BotonMarcar`, `_EstadoBiometria` a `widgets/` y cambiar el flujo de `_marcar`)
- Modify: `lib/state/app_state.dart` (una instancia de `MarcacionesEnCurso` que viva más que la pantalla)
- Test: `test/marcaciones_en_curso_test.dart`, `test/planta_screen_test.dart`

**Interfaces:**
- Consumes: `ColaMarcaciones.registrar(...) → Future<RespuestaMarcacion>` (existente), `CapturaRostroScreen` (Tarea 6), `entrada()`, `confirmar`, `mostrarHoja` (Tarea 3).
- Produces:
  - `sealed class EstadoEnvio` con `Enviando()`, `Registrada({String? verificacion, String? ubicacion})`, `Pendiente()`, `Rechazada(String mensaje, {bool puedeRepetir})`.
  - `class MarcacionesEnCurso extends ChangeNotifier { EstadoEnvio? de(int personalId); bool enCurso(int personalId); Future<RespuestaMarcacion?> enviar(int personalId, Future<RespuestaMarcacion> Function() envio); void descartar(int personalId); }`. `enviar` devuelve `null` sin llamar a `envio` si ya hay una en curso para ese trabajador. `Registrada` se limpia sola a los 8 s; `Rechazada` queda hasta `descartar`. Vive en `AppStateController.marcaciones`.

- [ ] **Step 1: Escribir las pruebas que fallan**

```dart
test('no permite dos envíos a la vez del mismo trabajador', () async {
  final m = MarcacionesEnCurso();
  final c = Completer<RespuestaMarcacion>();
  var llamadas = 0;
  final f1 = m.enviar(7, () { llamadas++; return c.future; });
  final f2 = m.enviar(7, () { llamadas++; return c.future; });
  expect(m.de(7), isA<Enviando>());
  expect(await f2, isNull);
  c.complete(const RespuestaMarcacion(ResultadoMarcacion.enviada, verificacion: 'VERIFICADA'));
  await f1;
  expect(llamadas, 1);
  expect(m.de(7), isA<Registrada>());
});
test('rechazo queda visible hasta descartarlo', () async {
  final m = MarcacionesEnCurso();
  await m.enviar(7, () async => const RespuestaMarcacion(ResultadoMarcacion.rechazada, mensaje: 'El rostro no coincide'));
  expect((m.de(7) as Rechazada).mensaje, 'El rostro no coincide');
  m.descartar(7);
  expect(m.de(7), isNull);
});
test('sin señal queda pendiente', () async {
  final m = MarcacionesEnCurso();
  await m.enviar(7, () async => const RespuestaMarcacion(ResultadoMarcacion.pendiente));
  expect(m.de(7), isA<Pendiente>());
});
```

En `planta_screen_test.dart` agregar (Review Focus 4):

```dart
testWidgets('salir de la planta con un envío en curso no rompe, y el estado se ve al volver', (tester) async {
  // montar PlantaScreen con un AppStateController cuyo marcaciones.enviar(1, ...) queda en un Completer;
  // hacer pop de la pantalla, completar el Completer, volver a montar PlantaScreen y
  // esperar find.text('Verificada') (o el texto de Registrada) en la tarjeta del trabajador 1, sin excepciones.
});
```

- [ ] **Step 2: Verificar que fallan**

Run: `flutter test test/marcaciones_en_curso_test.dart test/planta_screen_test.dart`
Expected: FAIL.

- [ ] **Step 3: Implementar `MarcacionesEnCurso` y el nuevo `_marcar`**

Flujo: si `marcaciones.enCurso(id)`, no hace nada. Se lanza `ubicacionService.leer()` sin esperar. El `rechazoUbicacion` que recibe la cámara es esa lectura convertida con la regla actual de `_distanciaFuera` (mensaje "Estás a X de la planta…" o `null`). Se abre `CapturaRostroScreen` con `rutaApp`; con la ruta de la foto, `marcaciones.enviar(id, () => cola.registrar(..., ubicacion: await lectura, ...))` sin bloquear, y se recarga la lista cuando termina. Se eliminan `_conProgreso`, `_mostrarRegistrada` y la ventana de "Verificando identidad…". Los textos de resultado de `_mostrarRegistrada` y `_mostrarRechazo` pasan a la tarjeta.

- [ ] **Step 4: Rehacer la tarjeta y los contadores**

- **Tarjeta:** nombre, área/turno y hora en una fila limpia; a la derecha, el estado (`AnimatedSwitcher` en `AppTokens.media`): "Entrada ▸" en el color de marca, "Enviando…" con un indicador fino, "Verificada ✓" en verde, "Pendiente de envío" en ámbar, rechazo en rojo con "Reintentar" (vuelve a `_marcar`) y "Descartar". La tarjeta no se puede tocar mientras está `Enviando`.
- **Contadores:** "Dentro", "Faltan", "Ausentes" y "Salieron", con números en Barlow Condensed que cuentan hasta el valor nuevo (`TweenAnimationBuilder<int>`).
- **Lista:** entrada escalonada. Las ventanas de ausencia, quitar y cerrar sesión pasan a `confirmar` y `mostrarHoja`.

- [ ] **Step 5: Verificar que pasan**

Run: `flutter test`
Expected: todo en verde (ajustar en `planta_screen_test.dart` solo los textos que el rediseño cambió).

- [ ] **Step 6: Checkpoint** — `flutter analyze` sin errores nuevos.

---

### Task 8: Registro facial, ausencia y cambio de contraseña como hojas

**Files:**
- Modify: `lib/features/registro/registro_facial_screen.dart` (pasa a `Future<bool?> mostrarRegistroFacial(BuildContext, {required int plantaId, required TrabajadorPlanta trabajador})` con `mostrarHojaPaginas`)
- Modify: `lib/features/planta/ausencia_sheet.dart`, `lib/features/cuenta/cambiar_password_sheet.dart`, y las llamadas en `planta_screen.dart`
- Test: `test/registro_facial_test.dart`

**Interfaces:**
- Consumes: `mostrarHoja`, `mostrarHojaPaginas`, `confirmar`, `BotonPrincipal` (Tarea 3); `BiometriaService` (sin cambios).
- Produces: `mostrarRegistroFacial(...)`, que devuelve `true` si quedó registrado o marcado como "no autoriza".

- [ ] **Step 1: Escribir la prueba que falla**

```dart
testWidgets('el registro facial avanza de autorización a firma sin cambiar de pantalla', (tester) async {
  // AppStateController con biometriaService falso: textoAutorizacion devuelve ('v1', 'Yo, Ana Pérez, autorizo…')
  // abrir mostrarRegistroFacial; esperar find.textContaining('autorizo');
  // tocar 'Autoriza y firma'; pumpAndSettle;
  // expect(find.textContaining('firme con el dedo'), findsOneWidget);
  // expect(find.byType(Signature), findsOneWidget);
});
```

`BiometriaService` se vuelve inyectable en `AppStateController` igual que `ubicacionService` (campo no `final`) para poder pasar el falso.

- [ ] **Step 2: Verificar que falla**

Run: `flutter test test/registro_facial_test.dart`
Expected: FAIL.

- [ ] **Step 3: Migrar los tres modales**

- **Registro facial:** tres páginas (autorización → firma → fotos) con la misma lógica y los mismos textos legales del servidor. "Atrás" vuelve una página. "El trabajador no autoriza" usa `confirmar`.
- **Ausencia y cambio de contraseña:** `mostrarHoja` con `CampoTexto` y `BotonPrincipal`.

- [ ] **Step 4: Verificar que pasan**

Run: `flutter test`
Expected: todo en verde.

- [ ] **Step 5: Checkpoint** — `grep -rn "showDialog\|showModalBottomSheet\|AlertDialog" lib` no devuelve nada fuera de `lib/core/widgets/hoja.dart`.

---

### Task 9: Ícono de la app y limpieza final

**Files:**
- Create: `assets/images/alpha_icono.png` (1024×1024) y `assets/images/alpha_icono_frente.png` (llama blanca sobre transparente, para el ícono adaptativo), recortados del logo de `~/Downloads/WhatsApp Image 2026-12-16 at 16.41.38.jpeg` (solo el cuadro con la llama, sin el texto).
- Create: `assets/images/logo.png` actualizado con el logo completo de Alpha, como respaldo de `BrandLogo` sin red.
- Modify: `pubspec.yaml` (`flutter_launcher_icons`: `image_path`, `adaptive_icon_foreground` y `adaptive_icon_background: "#1623D4"`), `lib/core/theme/app_colors.dart` (quitar los colores `@Deprecated`) y `lib/main.dart` (`ErrorWidget` con los colores nuevos).

- [ ] **Step 1: Recortar los íconos** con Python y Pillow (`python3 -I`, en el scratchpad, con el JPEG como argumento). El cuadro azul se recorta al tamaño del cuadro, se escala a 1024 y, para el frente adaptativo, la llama blanca se separa sobre transparente con un umbral de brillo. Revisar visualmente los PNG generados.

- [ ] **Step 2: Generar los íconos**

Run: `dart run flutter_launcher_icons`
Expected: `✓ Successfully generated launcher icons`.

- [ ] **Step 3: Quitar los restos de la marca vieja**

Run: `grep -rnE "C0392B|0xFFC0392B|Orbytek|AppColors\.(primary|beige|darkBrown|gold|grayBrown|backgroundWarm)" lib`
Expected: sin resultados.

- [ ] **Step 4: Verificación final**

Run: `flutter analyze && flutter test`
Expected: sin errores; todas las pruebas en verde.

- [ ] **Step 5: Checkpoint** — Prueba manual en un teléfono, desde el login hasta marcar la entrada y la salida, registro facial, ausencia y modo sin señal. Informar al usuario el resultado.
