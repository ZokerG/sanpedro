# Encargada con varias plantas y validación de ubicación — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Una encargada puede tener varias plantas, elige en cuál está desde la app y solo puede marcar si su ubicación está dentro del radio de esa planta. La validación se hace en la app y en el servidor.

**Architecture:**
- Backend: `Usuario.plantas` pasa a ser `@ManyToMany`. Cada endpoint de la encargada recibe `plantaId`, y `AccesoEncargada` verifica la asignación.
- Un `ValidadorUbicacion` puro decide VERIFICADA, NO_VERIFICADA o rechazo, antes de la verificación facial.
- La cola de revisión existente incluye las novedades de ubicación.
- App: agrega una pantalla "Mis plantas" y lee el GPS con `geolocator` antes de cada marcación.

**Tech Stack:** Spring Boot 4 / Java 21 / JPA (`ddl-auto=update`), Next.js (TypeScript), Flutter 3.38 + `geolocator`.

**Spec:** `docs/superpowers/specs/2026-12-14-encargada-multiples-plantas-ubicacion-design.md`

## Global Constraints

- **Compilación y pruebas:**
  - Backend: `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw -q -o test` desde `CoorpoSanpedroBackend`.
  - Web: solo `npx tsc --noEmit -p .`. **Nunca** `next build`.
  - App: `~/development/flutter/bin/flutter analyze lib test` y `flutter test`.
- **Commits:** no se hacen commits. La persona los pide aparte, y `application.properties` (con secretos) nunca se sube.
- **Logs:** nunca escribir coordenadas completas, fotos, tokens ni llaves; de la ubicación solo la distancia y la precisión.
- **Procesos:** no matar procesos en los puertos 8080 ni 3000. Si hace falta levantar el backend, usar el puerto 8099 con un jar copiado al scratchpad.
- **Umbrales:**
  - precisión máxima confiable `100` m;
  - tolerancia = `radioMetros + precisionMetros`;
  - radio por defecto `150`;
  - timeout del GPS en la app `10` s.
- **Textos al usuario** (español, exactos):
  - fuera del radio: `Estás a {d} m de la planta. Debes estar en la planta para marcar.`;
  - GPS simulado: `La ubicación del celular parece simulada. Desactiva las apps de ubicación falsa e intenta de nuevo.`;
  - motivos de novedad:
    - `Sin ubicación del celular`;
    - `Precisión del GPS insuficiente ({p} m)`;
    - `Planta sin ubicación configurada`.

## Review Focus

1. **Encargada vieja sin filas en `usuario_plantas`**: después de la migración ve su planta de siempre. Si no tiene ninguna, el login responde con lista vacía y la app muestra "No tienes plantas asignadas", sin pantalla en blanco.
2. **Marcación offline guardada por la versión anterior de la app** (sin `plantaId` ni ubicación): debe enviarse con la planta del trabajador y quedar NO_VERIFICADA con `Sin ubicación del celular`, no rechazada.
3. **Permiso de ubicación negado o GPS apagado**: deja marcar con novedad. El permiso se pide una vez y nunca se bloquea la cámara por eso.
4. **`plantaId` de una planta no asignada o desactivada**: responde 403, nunca deja marcar a un trabajador de otra planta.
5. **Coordenadas en el borde**: a una distancia igual a `radio + precisión` se acepta, y 1 m más allá se rechaza.

---

### Task 1: Validador de ubicación (backend)

**Files:**
- Create: `CoorpoSanpedroBackend/src/main/java/com/festival/application/service/ubicacion/ValidadorUbicacion.java`
- Create: `CoorpoSanpedroBackend/src/main/java/com/festival/entity/EstadoUbicacion.java` (`VERIFICADA`, `NO_VERIFICADA`)
- Create: `CoorpoSanpedroBackend/src/main/java/com/festival/application/dto/ubicacion/UbicacionCelular.java`: `record UbicacionCelular(Double latitud, Double longitud, Double precisionMetros, Boolean simulada)`
- Create: `CoorpoSanpedroBackend/src/main/java/com/festival/application/dto/ubicacion/ResultadoUbicacion.java`: `record ResultadoUbicacion(EstadoUbicacion estado, Integer distanciaMetros, String motivo)`
- Test: `CoorpoSanpedroBackend/src/test/java/com/festival/application/service/ubicacion/ValidadorUbicacionTest.java`

**Interfaces:**
- Produces:
  - `static ResultadoUbicacion ValidadorUbicacion.validar(Planta planta, UbicacionCelular u)`: lanza `IllegalArgumentException` con los textos exactos si está fuera del radio o la ubicación es simulada.
  - `static int ValidadorUbicacion.distanciaMetros(double lat1, double lon1, double lat2, double lon2)`: haversine con radio terrestre 6 371 000 m, redondeado.

- [ ] **Step 1: Escribir las pruebas.** Planta en (4.000000, -75.000000), radio 150.
  - `dentroDelRadio_verificada`: punto a ~100 m, precisión 20 → `VERIFICADA`, `distanciaMetros` entre 95 y 105.
  - `bordeExacto_aceptado`: distancia = radio + precisión → `VERIFICADA`.
  - `fueraDelRadio_rechazada`: punto a ~1 000 m, precisión 20 → `IllegalArgumentException` cuyo mensaje empieza con `Estás a ` y contiene `m de la planta`.
  - `simulada_rechazada`: `simulada=true` → excepción con el texto de GPS simulado, aunque esté dentro.
  - `sinUbicacion_noVerificada`: lat o lon `null`, o el objeto `null` → `NO_VERIFICADA`, motivo `Sin ubicación del celular`.
  - `precisionMala_noVerificada`: precisión 250 → `NO_VERIFICADA`, motivo `Precisión del GPS insuficiente (250 m)`, sin rechazo aunque esté lejos.
  - `plantaSinCoordenadas_noVerificada` → motivo `Planta sin ubicación configurada`.
  - `radioNulo_usa150`.
- [ ] **Step 2:** `./mvnw -q -o test -Dtest=ValidadorUbicacionTest` → FAIL (no compila).
- [ ] **Step 3:** Implementar los records, el enum y `ValidadorUbicacion`. El orden de chequeo es: simulada → planta sin coordenadas → sin ubicación → precisión > 100 → distancia.
- [ ] **Step 4:** Correr la prueba → PASS.

### Task 2: Encargada con varias plantas (backend)

**Files:**
- Modify: `.../entity/Usuario.java`. Agregar `@ManyToMany @JoinTable(name="usuario_plantas", joinColumns=usuario_id, inverseJoinColumns=planta_id) Set<Planta> plantas = new HashSet<>()`. Mantener el campo `planta` marcado `@Deprecated`, solo para la migración.
- Create: `.../infrastructure/config/MigracionPlantasEncargadas.java`: `ApplicationRunner` `@Order(10)`, `@Transactional`. Para cada usuario con `planta != null` y `plantas` vacío, agrega esa planta y registra en log cuántas migró. Es idempotente.
- Modify: `.../infrastructure/security/AccesoEncargada.java`:
  - reemplazar `Planta plantaDe(Usuario)` por `Planta plantaAsignada(Usuario encargada, Long plantaId)`;
  - agregar `List<Planta> plantasDe(Usuario encargada)` (solo activas, por nombre).
- Modify: `.../application/dto/encargado/EncargadoRequestDTO.java`: `plantaId` → `@NotEmpty List<Long> plantaIds`.
- Modify: `.../application/dto/encargado/EncargadoDTO.java`: `plantaId`/`plantaNombre` → `List<PlantaResumenDTO> plantas` (crear `record PlantaResumenDTO(Long id, String nombre)` en `dto/encargado`).
- Modify: `.../application/service/encargado/EncargadoServiceImpl.java`:
  - el filtro `obtenerTodos(plantaId)` busca por la relación nueva;
  - al crear o editar, asigna `plantas`;
  - crear con un correo de encargada que ya existe → `IllegalStateException` "Ya existe una encargada con ese correo; edítala para sumarle esta planta.".
- Modify: `.../application/service/auth/AppAuthServiceImpl.java:50` y `AppLoginResponseDTO`: la respuesta lleva `List<PlantaResumenDTO> plantas` en vez de una planta. La lista vacía se permite.
- Test: `.../src/test/java/com/festival/infrastructure/security/AccesoEncargadaTest.java`

**Interfaces:**
- Produces:
  - `AccesoEncargada.plantaAsignada(Usuario, Long): Planta`. Errores:
    - no es encargada → `AccessDeniedException`;
    - `plantaId` null → `IllegalArgumentException` "Falta la planta.";
    - planta no asignada o inactiva → `AccessDeniedException` "No tienes acceso a esta planta.".
  - `AccesoEncargada.plantasDe(Usuario): List<Planta>`.
  - `PlantaResumenDTO(Long id, String nombre)`.

- [ ] **Step 1: Escribir las pruebas** (Mockito con `PlantaRepository`):
  - `plantaAsignada_devuelveLaPlanta`;
  - `plantaNoAsignada_403`;
  - `plantaInactiva_403`;
  - `noEsEncargada_403`;
  - `plantasDe_soloActivasOrdenadas`.
- [ ] **Step 2:** Correr → FAIL.
- [ ] **Step 3:** Implementar `Usuario.plantas`, `AccesoEncargada`, la migración, los DTOs, el servicio de encargadas y el login. Las llamadas viejas a `plantaDe` se arreglan en la Task 3; por ahora `BiometriaServiceImpl` y `AsistenciaServiceImpl` pueden quedar sin compilar solo dentro de esta tarea.
- [ ] **Step 4:** Correr `AccesoEncargadaTest` → PASS (después de la Task 3 corre toda la suite).

### Task 3: Endpoints con planta y ubicación en la marcación (backend)

**Files:**
- Modify: `.../entity/MarcacionAsistencia.java`. Columnas nullable:
  - `estado_ubicacion` (enum string);
  - `latitud`, `longitud`, `precision_metros` (Double);
  - `distancia_metros` (Integer);
  - `motivo_ubicacion` (varchar 200).
- Modify: `.../application/dto/asistencia/AsistenciaDTO.java`: agregar `EstadoUbicacion ubicacionEntrada, EstadoUbicacion ubicacionSalida` al final.
- Modify: `.../application/usecase/asistencia/AsistenciaUseCase.java` y `AsistenciaServiceImpl`:
  - `marcarEntrada` y `marcarSalida` reciben `Long plantaId, UbicacionCelular ubicacion` después de `encargada`;
  - `obtenerPlanta(encargada)` → `obtenerPlanta(encargada, plantaId)`;
  - nuevo `List<PlantaEncargadaResumenDTO> misPlantas(Usuario encargada)`.
- Create: `.../application/dto/asistencia/PlantaEncargadaResumenDTO.java`: `record(Long id, String nombre, String direccion, Double latitud, Double longitud, Integer radioMetros, long trabajadores, long enTurno)`.
- Modify: `.../application/service/biometria/BiometriaServiceImpl.java` y su use case: cada método de la encargada recibe `Long plantaId` y usa `plantaAsignada`.
- Modify: `.../infrastructure/web/controller/EncargadoPlantaController.java`:
  - `GET /plantas` → `misPlantas`;
  - `GET /plantas/{plantaId}` → `obtenerPlanta`;
  - se quita `GET /planta`;
  - autorización y registro facial: `@RequestParam Long plantaId`;
  - entrada y salida: `@RequestParam(required=false) Long plantaId` + `latitud`, `longitud`, `precisionMetros`, `simulada` opcionales.
- Test: ampliar `.../src/test/java/com/festival/application/service/...` con `AsistenciaUbicacionTest.java` (Mockito, mismo estilo que `VerificacionServiceImplTest`).

**Interfaces:**
- Consumes: Task 1 (`ValidadorUbicacion.validar`, `UbicacionCelular`, `ResultadoUbicacion`); Task 2 (`plantaAsignada`, `plantasDe`).
- Produces (las usa la Task 6):
  - `GET /api/encargado/plantas` → `PlantaEncargadaResumenDTO[]`;
  - `GET /api/encargado/plantas/{id}` → el mismo JSON que antes devolvía `/encargado/planta`;
  - POST `/api/encargado/asistencia/{entrada|salida}`: multipart con `personalId`, `clave`, `capturadoEn`, `foto`, `plantaId?`, `latitud?`, `longitud?`, `precisionMetros?`, `simulada?`;
  - registro facial y autorización: `?plantaId=`.

- [ ] **Step 1: Escribir las pruebas:**
  - `fueraDelRadio_noLlamaAVerificacionFacial_niGuarda`: verifica que `verificacionUseCase` nunca se llama y que `marcacionRepository.save` nunca se llama.
  - `ubicacionDudosa_guardaConNovedad`: la marcación guardada tiene `NO_VERIFICADA` y su motivo.
  - `sinPlantaId_usaPlantaDelTrabajadorSiEstaAsignada` (compatibilidad con la cola vieja): con `plantaId` null se usa `personal.getPlanta()`, siempre que esté asignada a la encargada; si no lo está → 403.
  - `trabajadorDeOtraPlanta_rechazado`.
- [ ] **Step 2:** Correr → FAIL.
- [ ] **Step 3:** Implementar. La validación de ubicación va después de `validarFoto` y **antes** de `verificarAlMarcar`. El resultado se guarda en `registrarMarcacion`. Log: `Ubicación de la marcación: personal={}, distancia={} m, precisión={} m, estado={}`.
- [ ] **Step 4:** Toda la suite → PASS: `./mvnw -q -o test`.

### Task 4: Revisión de novedades de ubicación (backend)

**Files:**
- Modify: `.../MarcacionAsistenciaRepository.java`: agregar `@Query buscarUbicacionNoVerificada(Long plantaId, Pageable)` (no revisadas: `revisadoEn is null`, mismo join fetch y orden que `buscarPorEstado`) y `countByEstadoUbicacionAndRevisadoEnIsNull`.
- Modify: `.../application/dto/verificacion/MarcacionRevisionDTO.java`: agregar `estadoUbicacion, distanciaMetros, precisionMetros, motivoUbicacion, latitud, longitud`.
- Modify: `.../application/dto/verificacion/ResumenVerificacionDTO.java`: agregar `long ubicacionNoVerificada`.
- Modify: `VerificacionServiceImpl.listar`: el filtro `estado=UBICACION` (string especial en el controller) usa la consulta nueva.
- Modify: `revisar`: si la marcación no tiene novedad facial pendiente (o su estado facial es VERIFICADA o SIN_BIOMETRIA), el estado facial no cambia; solo se llenan `revisadoPor`, `revisadoEn` y `notaRevision`.
- Test: ampliar `VerificacionServiceImplTest`:
  - `revisarSoloUbicacion_noCambiaEstadoFacial`;
  - `resumen_cuentaUbicacionNoVerificada`.

- [ ] **Step 1:** Escribir las 2 pruebas → FAIL.
- [ ] **Step 2:** Implementar.
- [ ] **Step 3:** `./mvnw -q -o test` → PASS.

### Task 5: Panel web

**Files:**
- Modify: `corposanpedro-web/src/lib/api.ts`:
  - `EncargadoDTO.plantas: {id:number; nombre:string}[]` y `EncargadoRequest.plantaIds: number[]`;
  - `AsistenciaDTO.ubicacionEntrada/ubicacionSalida: "VERIFICADA"|"NO_VERIFICADA"|null`;
  - `MarcacionRevisionDTO` y `ResumenVerificacionDTO` con los campos de la Task 4;
  - `fetchMarcacionesVerificacion` acepta `estado: EstadoVerificacion | "UBICACION"`.
- Modify: `corposanpedro-web/src/app/dashboard/plantas/page.tsx` (`EncargadasPanel` y su formulario): selector múltiple de plantas (checkboxes) con la planta actual marcada por defecto al crear. La lista muestra las plantas de cada encargada.
- Modify: `corposanpedro-web/src/app/dashboard/asistencia/verificacion.tsx`:
  - el título pasa a "Revisión de marcaciones";
  - chip "Ubicación no verificada" con su conteo;
  - en la tarjeta: distancia, precisión y motivo, y el enlace `Ver en mapa` → `https://www.google.com/maps?q={lat},{lng}` (`target="_blank" rel="noopener noreferrer"`).
- Modify: `corposanpedro-web/src/app/dashboard/asistencia/page.tsx`: la pestaña se llama "Revisión". `Foto` muestra el icono `MapPinOff` cuando la ubicación es `NO_VERIFICADA`.

- [ ] **Step 1:** Implementar los cambios.
- [ ] **Step 2:** `npx tsc --noEmit -p .` en `corposanpedro-web` → sin errores.

### Task 6: App — Mis plantas y ubicación

**Files:**
- Modify: `logisticos_app/pubspec.yaml`: agregar `geolocator` (última versión compatible con Flutter 3.38).
- Modify: `logisticos_app/android/app/src/main/AndroidManifest.xml`: `ACCESS_FINE_LOCATION` y `ACCESS_COARSE_LOCATION`.
- Modify: `logisticos_app/ios/Runner/Info.plist`: `NSLocationWhenInUseUsageDescription` = `Orbytek usa tu ubicación para confirmar que estás en la planta al registrar entradas y salidas.`
- Create: `logisticos_app/lib/services/ubicacion_service.dart`:
  - `class UbicacionCelular {double? latitud, longitud, precisionMetros; bool simulada;}` con `Map<String,String> toFields()`; los campos null se omiten.
  - `Future<UbicacionCelular?> UbicacionService.leer()`: pide el permiso si hace falta, timeout de 10 s, devuelve `null` si se niega el permiso, el GPS está apagado o se agota el tiempo; nunca lanza.
  - `static int distanciaMetros(...)`: la misma fórmula que el backend.
- Modify: `logisticos_app/lib/models/encargada.dart`: `plantaId/plantaNombre` → `List<PlantaResumen> plantas` (`id`, `nombre`). `fromJson` tolera la sesión vieja guardada (con `plantaId`) y la convierte en una lista de 1.
- Create: `logisticos_app/lib/models/mi_planta.dart`: `MiPlanta` con los campos de `PlantaEncargadaResumenDTO`.
- Create: `logisticos_app/lib/features/plantas/mis_plantas_screen.dart`:
  - tarjetas con nombre, dirección, `Estás en la planta` (verde) o `Estás a {X,X km | N m}` (dorado), según `UbicacionService`;
  - si la planta no tiene coordenadas, la tarjeta no muestra distancia;
  - si la lista está vacía: `No tienes plantas asignadas. Contacta al administrador.`;
  - con 1 sola planta entra directo (`pushReplacement`);
  - la última planta elegida se guarda en `SharedPreferences` (`ultima_planta_id`) y queda primera en la lista.
- Modify: `logisticos_app/lib/features/planta/screens/planta_screen.dart`:
  - `PlantaScreen({required MiPlanta planta, required bool varias})`;
  - si `varias`, la AppBar lleva la acción "Cambiar planta" → `MisPlantasScreen`;
  - en `_marcar`, antes de la cámara: `UbicacionService.leer()`. Si precisión ≤ 100 y distancia > radio + precisión, muestra el modal de rechazo con el texto exacto, sin "Tomar foto de nuevo", y no abre la cámara;
  - si el resultado tiene la ubicación NO_VERIFICADA, el modal de éxito agrega `Ubicación no verificada: un administrativo la revisará.`
- Modify: `logisticos_app/lib/services/asistencia_service.dart`:
  - `obtenerPlanta(int plantaId)` → `/encargado/plantas/$plantaId`;
  - `misPlantas()` → `/encargado/plantas`;
  - `enviarMarcacion` recibe `int? plantaId` y `UbicacionCelular? ubicacion`, y devuelve `({String? verificacion, String? ubicacion})`.
- Modify: `logisticos_app/lib/services/biometria_service.dart`: cada método recibe `int plantaId` y lo envía como query `?plantaId=`.
- Modify: `logisticos_app/lib/services/cola_marcaciones.dart`:
  - `MarcacionPendiente` gana `int? plantaId`, `double? latitud, longitud, precision` y `bool simulada` (nullables en `fromJson` para la cola vieja);
  - `registrar` los recibe y la ubicación se lee **una vez**, en `_marcar`.
  - `RespuestaMarcacion` gana `String? ubicacion`.
- Modify: `splash_screen.dart`, `login_screen.dart:50` y `state/app_state.dart:73`: navegan a `MisPlantasScreen` en vez de `PlantaScreen`.
- Modify: `logisticos_app/registro_facial_screen.dart` y quienes lo llaman: pasar `plantaId`.
- Test:
  - `logisticos_app/test/mis_plantas_screen_test.dart`: `MockClient` con 2 plantas → muestra ambas; con 0 → el texto de "No tienes plantas asignadas"; con 1 → navega directo a `PlantaScreen`. `UbicacionService` se inyecta con un falso que devuelve `null`.
  - Actualizar `test/planta_screen_test.dart` al nuevo constructor.

- [ ] **Step 1:** Escribir `mis_plantas_screen_test.dart` → FAIL.
- [ ] **Step 2:** `flutter pub add geolocator` y agregar los permisos.
- [ ] **Step 3:** Implementar los servicios, los modelos, las pantallas y la navegación.
- [ ] **Step 4:** `flutter analyze lib test` (sin errores ni warnings) y `flutter test test/mis_plantas_screen_test.dart test/planta_screen_test.dart` → PASS.

### Task 7: Verificación final

- [ ] Backend: `./mvnw -q -o test` → PASS.
- [ ] Backend: levantar el jar en el puerto 8099.
  - Confirmar que arranca sin errores de esquema y que sale el log de la migración ("encargadas migradas: N").
  - `GET /api/encargado/plantas` sin token → 401.
  - Detener solo ese proceso.
- [ ] Web: `npx tsc --noEmit -p .` → sin errores.
- [ ] App: `flutter analyze lib test` + `flutter test test/mis_plantas_screen_test.dart test/planta_screen_test.dart` → PASS.
- [ ] Dar a la persona los pasos de prueba manual:
  1. Asignarle 2 plantas a la encargada.
  2. Ver "Mis plantas".
  3. Marcar dentro del radio.
  4. Marcar con un radio pequeño y la encargada lejos → rechazo.
  5. Marcar con el permiso negado → novedad en el panel.
