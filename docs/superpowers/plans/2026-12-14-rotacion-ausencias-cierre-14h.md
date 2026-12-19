# Rotación, ausencias y salida automática a las 14 h — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mover trabajadores entre plantas desde el panel, registrar ausencias con motivo desde la app y cerrar solas las entradas abiertas a las 14 h.

**Architecture:**
- Backend:
  - un endpoint de traslado masivo en `PersonalController`;
  - una entidad `Ausencia` con su servicio (`AusenciaServiceImpl`), que usa `AccesoEncargada`;
  - `AsistenciaServiceImpl` consulta las ausencias del día para el estado de la app y la vista del día, y su regla de cierre pasa a 14 h.
- Web: modal "Mover a planta…" en Trabajadores; ausencias en la vista del día y en el reporte.
- App: botón "No vino" con una hoja de motivos, y el estado AUSENTE.

**Tech Stack:** Spring Boot 4 / Java 21 / JPA, Next.js (TS), Flutter 3.38.

**Spec:** `docs/superpowers/specs/2026-12-14-rotacion-ausencias-cierre-14h-design.md`

## Global Constraints

- **Comandos de verificación:**
  - Backend: `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw -q -o test`.
  - Web: solo `npx tsc --noEmit -p .`.
  - App: `flutter analyze lib test` y `flutter test`.
- **Sin commits.** No matar procesos en los puertos 8080 ni 3000; pruebas de arranque en el 8099.
- **Logs:** nunca el `detalle` de una ausencia. Solo el id del trabajador, la planta y el código del motivo.
- **Textos al usuario** (exactos):
  - mover con entrada abierta: `No se puede mover a {nombre}: tiene una entrada abierta en {planta}. Marca su salida primero.`;
  - ausencia con entrada: `{nombre} ya tiene entrada hoy.`;
  - entrada con ausencia: `{nombre} está registrado como ausente hoy. Quita la ausencia si llegó.`;
  - OTRO sin detalle: `Escribe el motivo de la ausencia.`;
  - detalle largo: `El motivo no puede tener más de 100 caracteres.`;
  - quitar una ausencia de otro día (encargada): `Solo puedes quitar ausencias de hoy.`.
- **Motivos y etiquetas:**

  | Código | Etiqueta |
  | --- | --- |
  | `INJUSTIFICADA` | Falta injustificada |
  | `INCAPACIDAD` | Incapacidad médica |
  | `PERMISO` | Permiso |
  | `VACACIONES` | Vacaciones |
  | `CALAMIDAD` | Calamidad doméstica |
  | `LICENCIA` | Licencia |
  | `OTRO` | Otro |

- **Cierre automático:** `HORAS_CIERRE_AUTOMATICO = 14`. La salida es el fin del turno si existe, es posterior a la entrada y anterior a entrada + 14 h; si no, entrada + 14 h.

## Review Focus

1. **Dos encargadas marcan la ausencia del mismo trabajador a la vez:** la restricción única `(personal_id, fecha)` responde 409 con un mensaje claro, no 500.
2. **Ausencia de ayer al abrir la app hoy:** no aparece. El estado es por la fecha de hoy en America/Bogota.
3. **Mover a un trabajador a la planta en la que ya está:** no falla; solo actualiza el área y el turno.
4. **Trabajador movido mientras tiene ausencia hoy:** la ausencia conserva la planta donde se registró.
5. **Entrada sin turno y sin salida a las 13 h 59 min:** no se cierra; a las 14 h sí, con salida entrada + 14 h.

---

### Task 1: Salida automática a las 14 h (backend)

**Files:**
- Modify: `CoorpoSanpedroBackend/src/main/java/com/festival/application/service/asistencia/AsistenciaServiceImpl.java`:
  - quitar `HORAS_GRACIA_CIERRE` y `HORAS_MAX_SIN_TURNO`, agregar `HORAS_CIERRE_AUTOMATICO = 14`;
  - `cerrarTurnosAbandonados` con la regla nueva;
  - extraer `static LocalDateTime salidaAutomatica(Asistencia a)` (package-private) para probarla.
- Test: `CoorpoSanpedroBackend/src/test/java/com/festival/application/service/asistencia/CierreAutomaticoTest.java`

- [ ] **Step 1: Escribir las pruebas** (entrada 06:00):
  - `conTurnoCorto_usaFinDelTurno`: fin a las 14:00 → 14:00.
  - `sinTurno_usaEntradaMas14`: → 20:00.
  - `turnoMasLargoQue14_usaEntradaMas14`: fin a las 22:00 → 20:00.
  - `finAntesDeEntrada_usaEntradaMas14`.
  - Con un `Clock` fijo y `asistenciaRepository` simulado:
    - `noCierraAntesDe14h`: a las 19:59 no guarda nada;
    - `cierraA14h`: a las 20:00 queda FINALIZADO, `cierreAutomatico = true` y salida a las 14:00 (con turno).
- [ ] **Step 2:** Correr → FAIL.
- [ ] **Step 3:** Implementar. Log por cada cierre: `Salida automática: asistencia={}, personal={}, entrada={}, salida={}`.
- [ ] **Step 4:** Toda la suite → PASS.

### Task 2: Mover trabajadores de planta (backend)

**Files:**
- Create: `.../application/dto/personal/MoverPlantaRequestDTO.java`: `record(@NotEmpty List<@NotNull Long> personalIds, @NotNull Long plantaId, Long areaId, Long turnoId)`.
- Modify: `PersonalUseCase` y `PersonalServiceImpl`: `int moverDePlanta(MoverPlantaRequestDTO dto, Usuario admin)`, `@Transactional`. Pasos:
  - la planta debe existir y estar activa;
  - el área y el turno, si llegan, deben ser de esa planta (si no, `IllegalArgumentException` "El área no pertenece a la planta." o "El turno no pertenece a la planta.");
  - por cada trabajador con entrada abierta (`asistenciaRepository.findByEstadoNot(FINALIZADO)` filtrado por personal, o una consulta `existsByPersonalIdAndEstadoNot`) → `IllegalStateException` con el texto exacto, y nada se guarda;
  - asigna planta, área y turno (null si no llegan).
- Modify: `PersonalController`: `PUT /api/personal/planta` → `{ "movidos": n }`.
- Test: `.../src/test/java/com/festival/application/service/personal/MoverPlantaTest.java`.

- [ ] **Step 1: Escribir las pruebas:**
  - `mueveVarios_yLimpiaAreaYTurno`;
  - `conEntradaAbierta_rechazaTodos_sinGuardar`;
  - `areaDeOtraPlanta_rechazado`;
  - `mismaPlanta_noFalla`.
- [ ] **Step 2:** FAIL.
- [ ] **Step 3:** Implementar. Log: `Personal movido de planta: ids={}, a planta={}, por usuario={}`.
- [ ] **Step 4:** Suite → PASS.

### Task 3: Ausencias (backend)

**Files:**
- Create: `.../entity/MotivoAusencia.java`: enum con los 7 códigos y el método `etiqueta()`.
- Create: `.../entity/Ausencia.java`: tabla `ausencias`, `@UniqueConstraint(columnNames = {"personal_id","fecha"})`. Campos:
  - `personal` y `planta` (ManyToOne LAZY);
  - `fecha` (LocalDate);
  - `motivo` (enum string, 20);
  - `detalle` (100);
  - `registradaPor` (150);
  - `registradaEn`.
- Create: `.../infrastructure/persistence/repository/AusenciaRepository.java`:
  - `Optional<Ausencia> findByPersonalIdAndFecha(Long, LocalDate)`;
  - `boolean existsByPersonalIdAndFecha(Long, LocalDate)`;
  - `List<Ausencia> findByFechaAndPersonalIdIn(LocalDate, Collection<Long>)`;
  - `@Query` de las ausencias de un día por planta opcional (join fetch personal y planta);
  - `@Query` de las ausencias en un rango por planta opcional.
- Create: `.../application/dto/asistencia/AusenciaRequestDTO.java`: `record(@NotNull Long plantaId, @NotNull MotivoAusencia motivo, @Size(max=100, message="El motivo no puede tener más de 100 caracteres.") String detalle)`.
- Create: `.../application/dto/asistencia/AusenciaDTO.java`: `record(Long id, Long personalId, String nombrePersonal, String documento, String plantaNombre, LocalDate fecha, MotivoAusencia motivo, String motivoEtiqueta, String detalle, String registradaPor, LocalDateTime registradaEn)`.
- Create: `.../application/usecase/asistencia/AusenciaUseCase.java` + `.../application/service/asistencia/AusenciaServiceImpl.java`:
  - `AusenciaDTO registrar(Usuario encargada, Long personalId, AusenciaRequestDTO dto)`;
  - `void quitarHoy(Usuario encargada, Long plantaId, Long personalId)`;
  - `void quitarComoAdmin(Long ausenciaId, Usuario admin)`.
- Modify: `AsistenciaServiceImpl`:
  - `marcarEntrada` rechaza si `ausenciaRepository.existsByPersonalIdAndFecha(personal, hoy)`, con el texto exacto, antes de validar la foto;
  - `obtenerPlantaEncargada` marca `AUSENTE` (con prioridad sobre SIN_MARCAR) y llena el motivo y el detalle;
  - `PlantaEncargadaDTO` gana `int ausentes` (después de `finalizados`);
  - `TrabajadorPlantaDTO` gana `String motivoAusencia, String detalleAusencia` al final;
  - `obtenerDia`: la lista calculada de ausentes excluye a quien tiene ausencia registrada, y `AsistenciaDiaDTO` gana `List<AusenciaDTO> ausenciasRegistradas` al final;
  - `obtenerReporte`: `ReporteAsistenciaDTO` gana `int ausencias, Map<MotivoAusencia,Integer> ausenciasPorMotivo` al final, e incluye a quien solo tiene ausencias en el rango.
- Modify: `EncargadoPlantaController`: `POST /trabajadores/{personalId}/ausencia` y `DELETE /trabajadores/{personalId}/ausencia?plantaId=`.
- Modify: `AsistenciaController`: `DELETE /ausencias/{id}`.
- Modify: `GlobalExceptionHandler`: `DataIntegrityViolationException` → 409 "El registro ya existe o entra en conflicto con otro." **Solo si no lo atrapa antes el controller.** El de marcaciones sí lo atrapa: debe seguir funcionando igual.
- Test: `.../src/test/java/com/festival/application/service/asistencia/AusenciaServiceImplTest.java`.

- [ ] **Step 1: Escribir las pruebas:**
  - `registra_conMotivo`;
  - `otroSinDetalle_rechazado`;
  - `conEntradaHoy_rechazado`;
  - `yaAusenteHoy_409`;
  - `quitarHoy_borra`;
  - `quitarDeOtroDia_rechazado` (la encargada no tiene endpoint para eso, pero `quitarHoy` busca por fecha de hoy: probar que con una ausencia de ayer responde 404 "No hay ausencia registrada hoy.");
  - `entradaConAusencia_rechazada` (en `AsistenciaUbicacionTest` o en una prueba nueva del servicio de asistencia).
- [ ] **Step 2:** FAIL.
- [ ] **Step 3:** Implementar. Log: `Ausencia registrada: personal={}, planta={}, fecha={}, motivo={}` (sin el detalle).
- [ ] **Step 4:** Suite → PASS.

### Task 4: Panel web

**Files:**
- Modify: `corposanpedro-web/src/lib/api.ts`:
  - tipos `MotivoAusencia` y `AusenciaDTO`, y `MOTIVOS_AUSENCIA` (código → etiqueta);
  - `AsistenciaDiaDTO.ausenciasRegistradas`;
  - `ReporteAsistenciaDTO.ausencias` y `ausenciasPorMotivo`;
  - `moverDePlanta(personalIds, plantaId, areaId?, turnoId?)`;
  - `quitarAusencia(id)`.
- Modify: `corposanpedro-web/src/app/dashboard/trabajadores/page.tsx`:
  - casilla por fila y "seleccionar todos" (de la lista filtrada);
  - barra "N seleccionados · Mover a planta…";
  - acción "Cambiar planta" en cada fila;
  - modal `MoverPlantaModal` con planta destino y área y turno opcionales, cargados con `fetchAreas` y `fetchTurnos` al elegir la planta;
  - el error 409 se muestra tal cual.
- Modify: `corposanpedro-web/src/app/dashboard/asistencia/page.tsx`:
  - en la vista del día, la sección "Ausencias registradas": trabajador, planta, motivo, detalle, quién la registró, y el botón "Quitar" con confirmación;
  - en el reporte, la columna "Ausencias", con el desglose en el `title`;
  - en el CSV, una columna por motivo.

- [ ] **Step 1:** Implementar.
- [ ] **Step 2:** `npx tsc --noEmit -p .` → sin errores.

### Task 5: App — "No vino"

**Files:**
- Modify: `logisticos_app/lib/models/planta_hoy.dart`:
  - `EstadoHoy.ausente`;
  - `TrabajadorPlanta.motivoAusencia` y `detalleAusencia`;
  - `PlantaHoy.ausentes`.
- Create: `logisticos_app/lib/models/motivo_ausencia.dart`: enum con `codigo` y `etiqueta` (los 7).
- Modify: `logisticos_app/lib/services/asistencia_service.dart`:
  - `registrarAusencia(int plantaId, int personalId, MotivoAusencia motivo, String? detalle)`;
  - `quitarAusencia(int plantaId, int personalId)`.
- Create: `logisticos_app/lib/features/planta/ausencia_sheet.dart`: `static Future<(MotivoAusencia, String?)?> show(BuildContext, String nombre)`.
  - Radio con los 7 motivos.
  - Con "Otro", un `TextField` con `maxLength: 100` y el botón "Registrar" deshabilitado mientras esté vacío.
  - Con los demás motivos, el campo "Observación (opcional)", también de 100.
- Modify: `logisticos_app/lib/features/planta/screens/planta_screen.dart`:
  - en la tarjeta SIN_MARCAR, el botón secundario "No vino" (`OutlinedButton`, `minimumSize: Size(0, 40)`);
  - en la tarjeta AUSENTE, la etiqueta "Ausente · {etiqueta}" y el menú o botón "Quitar ausencia" con confirmación;
  - el filtro y el contador "Ausentes";
  - errores de red → SnackBar `Sin conexión: intenta de nuevo`; ApiException → su mensaje.
- Test: `logisticos_app/test/planta_screen_test.dart`: agregar un trabajador `AUSENTE` con `motivoAusencia: 'INCAPACIDAD'` y esperar `find.textContaining('Incapacidad médica')`, y que el SIN_MARCAR muestre `No vino`.

- [ ] **Step 1:** Ampliar la prueba → FAIL.
- [ ] **Step 2:** Implementar.
- [ ] **Step 3:** `flutter analyze lib test` (sin errores ni warnings) y `flutter test test/planta_screen_test.dart test/mis_plantas_screen_test.dart` → PASS.

### Task 6: Verificación final

- [ ] Backend: suite completa PASS.
- [ ] Backend en el puerto 8099: arranca, crea la tabla `ausencias` sin errores, y `PUT /api/personal/planta` sin token → 401. Detenerlo.
- [ ] Web: tsc OK. App: analyze + tests OK.
- [ ] Self-review contra el spec y el Review Focus; registrar las decisiones.
