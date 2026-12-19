# Programación de asignaciones por planta — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Programar por calendario a qué planta y turno va cada trabajador cada día, hacer que la asistencia, el lector y la nómina obedezcan esa programación, y avisar al trabajador por correo (itinerario y bienvenida).

**Architecture:** Una entidad `Asignacion` (trabajador + fecha + planta + turno) y un único resolvedor `ProgramacionService.plantaDelDia(personal, fecha)` que devuelve la planta y el turno efectivos del día (asignación o planta fija). Todos los puntos que hoy leen `personal.getPlanta()` / `personal.getTurno()` para un día concreto pasan a usar ese resolvedor. Los correos reutilizan el SMTP (Brevo) y la línea gráfica del desprendible mediante un enviador común.

**Tech Stack:** Spring Boot 4 (Java 17 release, JPA `ddl-auto=update`, JUnit 5 + Mockito + AssertJ), Next.js 15 / React 19 con estilos inline.

**Spec:** `docs/superpowers/specs/2026-12-18-programacion-asignaciones-design.md`

## Global Constraints

- Backend en `CoorpoSanpedroBackend`, paquete `com.festival`; Java 17 (sin `Thread.ofPlatform`, sin `Thread.sleep(Duration)`, sin APIs > 17).
- Zona horaria de negocio: el `Clock` inyectado (Bogotá). Nunca `LocalDate.now()` sin clock.
- Una asignación por **(trabajador, fecha)**; el turno debe pertenecer a la planta.
- Días sin asignación = planta fija y turno fijo, como hoy.
- Días pasados (`fecha < hoy`) son solo lectura: crear, cambiar o quitar devuelve 400 con `"No se puede cambiar la programación de días pasados."`.
- "Copiar semana anterior" solo llena celdas vacías; nunca pisa.
- El itinerario se envía solo al pulsar "Enviar itinerarios", no en cada cambio.
- Si falla el correo de bienvenida, el alta no se revierte (solo log).
- Logs sin contenido de correos, sin salarios; destinatario con `Trazas.correo(...)`, documentos con `Trazas.documento(...)`.
- Toda tabla del panel va paginada (`usePaginacion` + `Paginacion` de `app/dashboard/_componentes/Paginacion.tsx`).
- Web: verificar con `npx tsc --noEmit -p .`; nunca `next build`.
- **No hacer commits** salvo que el usuario lo pida (los pasos de commit de este plan se omiten).
- No commitear `application.properties` con secretos.
- Nuevo módulo de permisos `PROGRAMACION` (texto en panel: "Programación").

## Review Focus

1. **Turno nocturno que cruza medianoche:** la salida cierra la asistencia abierta en la planta donde se marcó la entrada, aunque al día siguiente esté asignado a otra planta (test en Task 3).
2. **Turno de una asignación desactivado después de programar:** `plantaDelDia` devuelve la planta asignada con turno `null` (sin turno), sin error (test en Task 1).
3. **Encargada de la planta fija el día que el trabajador está asignado a otra planta:** no lo ve en su lista y marcarlo devuelve 403 (test en Task 3).
4. **Envío de itinerarios con trabajadores sin correo o con fallo SMTP en uno:** los demás se envían; el resultado lista `sinCorreo` y `fallidos` (test en Task 6).
5. **Asignar en fecha pasada o con turno de otra planta:** 400 con mensaje claro, nada guardado (test en Task 1).

---

### Task 1: Modelo de asignación y resolvedor de planta del día

**Files:**
- Create: `src/main/java/com/festival/entity/Asignacion.java`
- Create: `src/main/java/com/festival/infrastructure/persistence/repository/AsignacionRepository.java`
- Create: `src/main/java/com/festival/application/service/programacion/ProgramacionService.java`
- Create: `src/main/java/com/festival/application/dto/programacion/AsignarRequestDTO.java`
- Test: `src/test/java/com/festival/application/service/programacion/ProgramacionServiceTest.java`

**Interfaces:**
- Produces:
  - Entidad `Asignacion` (tabla `asignaciones`, extiende `BaseEntity`): `personal` (ManyToOne, requerido), `fecha` (LocalDate), `planta` (requerida), `turno` (nullable), `nota` (≤300), `quitada` (boolean, default false), `actualizadaPor` (String), `actualizadaEn` (LocalDateTime), `notificadaEn` (LocalDateTime, nullable). Unique `uk_asignacion_personal_fecha(personal_id, fecha)`; índice `idx_asignacion_fecha(fecha)`.
  - `AsignacionRepository`: `Optional<Asignacion> findByPersonalIdAndFecha(Long, LocalDate)`; `List<Asignacion> findByFechaBetween(LocalDate, LocalDate)` y `findByPersonalIdAndFechaBetween(Long, LocalDate, LocalDate)` con `@EntityGraph({"planta","turno","personal"})`; `List<Asignacion> findByFechaAndPlantaIdAndQuitadaFalse(LocalDate, Long)`.
  - `record PlantaDelDia(Planta planta, Turno turno, boolean asignada)` (anidado en `ProgramacionService`).
  - `PlantaDelDia plantaDelDia(Personal p, LocalDate fecha)` — ignora filas `quitada`; turno de la asignación solo si `isActivo()`, si no `null`; sin asignación → `(p.getPlanta(), turno fijo activo o null, false)`.
  - `Map<Long, PlantaDelDia> plantasDelDia(List<Personal>, LocalDate)` — una sola consulta para listas.
  - `record AsignarRequestDTO(@NotNull Long personalId, @NotEmpty List<LocalDate> fechas, @NotNull Long plantaId, Long turnoId, @Size(max=300) String nota)`.
  - `List<Asignacion> asignar(AsignarRequestDTO dto, String usuario)` — crea o actualiza una fila por fecha; si `turnoId` es null usa `turnoSugerido`; reactivar una fila `quitada` la pone `quitada=false`.
  - `Turno turnoSugerido(Personal p, Planta destino)` — turno fijo si la planta destino es su planta fija y está activo; si no, el primer turno activo de `TurnoRepository.findByPlantaIdOrderByHoraInicioAsc`; si no hay, `null`.
  - `void quitar(Long personalId, List<LocalDate> fechas, String usuario)` — fila nunca notificada → se borra; notificada → `quitada=true` y `actualizadaEn=ahora` (para avisar "ya no vas").
  - `int copiarSemanaAnterior(LocalDate lunes, String usuario)` — copia cada asignación no quitada de `lunes-7..lunes-1` a +7 días solo si el destino no tiene fila (activa) ni es pasado; devuelve cuántas creó.
  - `boolean pendienteDeAviso(Asignacion a)` = `a.notificadaEn == null || a.actualizadaEn.isAfter(a.notificadaEn)`.

- [ ] **Step 1: Write the failing tests** (Mockito sobre repos, `Clock.fixed` en 2026-12-21 10:00 America/Bogota; plantas `palermo`(1) y `funza`(2), turnos `mananaPalermo`, `tardeFunza`)

```java
@Test void sinAsignacion_devuelvePlantaYTurnoFijos()                // asignada=false, planta palermo, turno mananaPalermo
@Test void conAsignacion_devuelvePlantaYTurnoAsignados()            // funza, tardeFunza, asignada=true
@Test void asignacionQuitada_seIgnora()                             // vuelve a la fija
@Test void turnoAsignadoDesactivado_plantaAsignadaSinTurno()        // planta funza, turno null, sin excepción
@Test void asignar_fechaPasada_rechaza()                            // fecha 2026-12-20 → IllegalArgumentException "No se puede cambiar la programación de días pasados."; verify(repo, never()).save(any())
@Test void asignar_turnoDeOtraPlanta_rechaza()                      // turno mananaPalermo con planta funza → IllegalArgumentException containing "no pertenece"
@Test void asignar_sinTurno_sugiereElFijoSiEsSuPlanta()             // destino palermo → turno mananaPalermo
@Test void asignar_sinTurno_sugiereElPrimeroDeLaPlantaDestino()     // destino funza → tardeFunza
@Test void asignar_mismaFecha_actualizaNoDuplica()                  // fila existente → se modifica, save 1 vez, sin insert nuevo
@Test void quitar_noNotificada_borra_notificada_marcaQuitada()
@Test void copiarSemanaAnterior_soloLlenaVacias()                   // lun anterior funza; lun actual ya palermo → no se pisa; mar vacío → se crea; devuelve 1
@Test void pendienteDeAviso_trasCambioPosteriorAlEnvio()
```

- [ ] **Step 2: Run to verify they fail**

Run (en `CoorpoSanpedroBackend`): `./mvnw -q test -Dtest=ProgramacionServiceTest`
Expected: FAIL de compilación (`ProgramacionService` no existe).

- [ ] **Step 3: Implement** la entidad, el repositorio, el DTO y `ProgramacionService` (`@Service`, constructor con `AsignacionRepository`, `PersonalRepository`, `PlantaRepository`, `TurnoRepository`, `Clock`) con las firmas de arriba. Errores de validación como `IllegalArgumentException` (el manejador global ya las vuelve 400). Log `info` por operación con ids y cantidad de fechas, sin nombres.

- [ ] **Step 4: Run to verify they pass**

Run: `./mvnw -q test -Dtest=ProgramacionServiceTest`
Expected: 12 tests, 0 fallos.

---

### Task 2: API de programación y módulo de permisos

**Files:**
- Modify: `src/main/java/com/festival/entity/ModuloPanel.java` (agregar `PROGRAMACION` después de `PLANTAS`)
- Modify: `src/main/java/com/festival/infrastructure/security/SecurityConfig.java` (regla `/api/programacion/**` → `Roles.modulo(ModuloPanel.PROGRAMACION)`, junto a las otras reglas por módulo)
- Create: `src/main/java/com/festival/application/dto/programacion/SemanaDTO.java`
- Create: `src/main/java/com/festival/application/service/programacion/SemanaProgramacionService.java`
- Create: `src/main/java/com/festival/infrastructure/web/controller/ProgramacionController.java`
- Test: `src/test/java/com/festival/application/service/programacion/SemanaProgramacionServiceTest.java`

**Interfaces:**
- Consumes: `ProgramacionService` (Task 1).
- Produces (DTOs en `SemanaDTO.java` como records anidados):
  - `SemanaDTO(LocalDate lunes, List<Fila> filas)`; `Fila(Long personalId, String nombre, String documento, String cargo, String area, Long plantaFijaId, String plantaFija, boolean pendienteDeAviso, boolean tieneCorreo, List<Celda> dias)` (7 celdas lun..dom); `Celda(LocalDate fecha, Long asignacionId, Long plantaId, String planta, Long turnoId, String turno, String horario /*"06:00–14:00" o null*/, String nota, boolean asignada, boolean quitada, boolean ausencia, boolean editable)`.
  - `PlantaDiaDTO(LocalDate fecha, List<Persona> personas)`; `Persona(Long personalId, String nombre, String turno, String horario, boolean asignada)`.
- Endpoints (`/api/programacion`):
  - `GET /semana?lunes=YYYY-MM-DD&plantaId&areaId&cargoId&q` → `SemanaDTO` (`lunes` que no sea lunes → 400). Filtros sobre la **planta fija**; `q` busca en nombre y documento. Excluye trabajadores con usuario inactivo.
  - `GET /planta/{plantaId}?lunes=` → `List<PlantaDiaDTO>` (7 días; fijos sin asignación a otra planta + asignados a esa planta, ordenados por nombre).
  - `POST /asignaciones` (body `AsignarRequestDTO`) → 200 `SemanaDTO.Fila` del trabajador para la semana de la primera fecha.
  - `DELETE /asignaciones?personalId=&fechas=2026-12-22,2026-12-23` → 204.
  - `POST /semana/copiar-anterior?lunes=` → `{ "creadas": n }`.
  - `GET /turnos-sugerido?personalId=&plantaId=` → `{ "turnoId": n|null }`.
  - `GET /trabajador/{personalId}` → `List<SemanaDTO.Celda>` con solo los días **asignados** (no quitados) de hoy a hoy+13, para la ficha del trabajador.
  - Usuario para auditoría: email del `Usuario` autenticado (mismo patrón que los demás controllers).

- [ ] **Step 1: Write the failing tests**

```java
@Test void semana_celdaSinAsignacionMuestraPlantaFija()          // asignada=false, planta "Palermo", editable=true para hoy
@Test void semana_diasPasadosNoEditables()                        // lunes 2026-12-21 con hoy=miércoles 23 → celdas lun y mar editable=false
@Test void semana_marcaAusenciaRegistrada()                       // Ausencia que cubre el martes → celda.ausencia=true
@Test void semana_pendienteDeAvisoSiAlgunaFilaCambio()
@Test void semana_lunesInvalido_rechaza()                         // 2026-12-22 → IllegalArgumentException
@Test void vistaPlanta_incluyeAsignadosYExcluyeFijosQueSeFueron() // ana fija Palermo asignada a Funza el martes: no aparece en Palermo martes, sí en Funza martes
@Test void proximas_soloDiasAsignadosDesdeHoy()                    // asignación de ayer y de hoy+20 no aparecen; quitada no aparece
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest=SemanaProgramacionServiceTest`
Expected: FAIL de compilación.

- [ ] **Step 3: Implement** `SemanaProgramacionService` (usa `AusenciaRepository.buscarEnRango(desde, hasta, null)` para la marca de ausencia y `plantasDelDia` para resolver), el controller con `@Tag(name = "Programación")`, el valor de enum y la regla de seguridad.

- [ ] **Step 4: Run to verify they pass**

Run: `./mvnw -q test -Dtest='SemanaProgramacionServiceTest,ProgramacionServiceTest'`
Expected: 19 tests, 0 fallos.

---

### Task 3: La asistencia y la app de la encargada obedecen la programación

**Files:**
- Modify: `src/main/java/com/festival/infrastructure/security/AccesoEncargada.java:54-77` (`trabajadorDeEncargada`, `trabajadorDePlanta`)
- Modify: `src/main/java/com/festival/application/service/asistencia/AsistenciaServiceImpl.java` — `misPlantas` (~l.62), `obtenerPlantaEncargada` (~l.79), `marcarEntrada` (~l.130-160), `marcarSalida` (~l.187-192), ausentes de `obtenerDia` (~l.232-245)
- Test: `src/test/java/com/festival/application/service/asistencia/AsistenciaProgramacionTest.java`

**Interfaces:**
- Consumes: `ProgramacionService.plantaDelDia`, `plantasDelDia` (Task 1); `AsignacionRepository.findByFechaAndPlantaIdAndQuitadaFalse` (Task 1).
- Produces: `List<Personal> trabajadoresDelDia(Long plantaId, LocalDate fecha)` en `ProgramacionService` = `findByPlantaId(plantaId)` filtrados a los que no tienen asignación activa a otra planta esa fecha + personal de `findByFechaAndPlantaIdAndQuitadaFalse`; sin duplicados. Lo usan `misPlantas`, `obtenerPlantaEncargada` y `trabajadorDePlanta`.

Reglas:
- `trabajadorDePlanta(planta, personalId)`: permitido si la planta efectiva de **hoy** es esa planta **o** el trabajador tiene una asistencia abierta en esa planta (para cerrar turnos que cruzan medianoche). Si no: `AccessDeniedException("Este trabajador no está programado hoy en esta planta.")`.
- `trabajadorDeEncargada` sin `plantaId`: usa la planta efectiva de hoy en vez de `p.getPlanta()`.
- `marcarEntrada`: `planta` y `turno` = `plantaDelDia(personal, cuando.toLocalDate())`; la validación de ubicación usa esa planta.
- `marcarSalida`: la planta para validar ubicación = `a.getPlanta()` (la de la asistencia abierta), no la fija.
- Ausentes del día: por trabajador, planta/turno = `plantaDelDia(p, dia)`; el filtro `plantaId` compara contra la planta efectiva; se muestra el nombre de la planta efectiva.

- [ ] **Step 1: Write the failing tests** (Mockito; hoy = martes 2026-12-22; ana fija Palermo con turno 06–14, asignada martes a Funza turno 14–22)

```java
@Test void listaDeFunza_elMartes_incluyeAAna()
@Test void listaDePalermo_elMartes_noIncluyeAAna()
@Test void encargadaDePalermo_marcaAAnaElMartes_403()           // AccessDeniedException "no está programado hoy en esta planta"
@Test void entradaEnFunza_guardaPlantaYTurnoAsignados()          // a.getPlanta()==funza, a.getTurno()==tardeFunza, inicioProgramado 14:00
@Test void salida_turnoNocturnoCruzaMedianoche_cierraEnLaPlantaDeLaEntrada() // entrada lunes 22:00 en Palermo, martes asignada a Funza; encargada de Palermo marca salida martes 06:00 → OK, ubicación validada contra Palermo
@Test void ausentes_usanPlantaYTurnoProgramados()               // ana no marcó el martes 14:30 → aparece en ausentes de Funza con turno "Tarde", no en Palermo
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest=AsistenciaProgramacionTest`
Expected: FAIL (ana sigue apareciendo en Palermo / compila error de `trabajadoresDelDia`).

- [ ] **Step 3: Implement** las reglas de arriba. `AccesoEncargada` recibe `ProgramacionService` y `AsistenciaRepository` por constructor.

- [ ] **Step 4: Run the whole backend suite**

Run: `./mvnw -q test` y luego `grep -h "Tests run" target/surefire-reports/*.txt | awk -F'[:,]' '{t+=$2; f+=$4; e+=$6} END {print t,f,e}'`
Expected: `0` fallos y `0` errores (los tests existentes de asistencia siguen pasando; si un test existente arma mocks sin `ProgramacionService`, se agrega el mock devolviendo la planta fija).

---

### Task 4: Lector de huella y faltas de nómina

**Files:**
- Modify: `src/main/java/com/festival/application/service/asistencia/MarcacionLectorService.java` (~l.133, al crear la ENTRADA)
- Modify: `src/main/java/com/festival/application/service/nomina/NominaService.java:340,399` (`faltas`)
- Test: `src/test/java/com/festival/application/service/asistencia/MarcacionLectorServiceTest.java` (agregar)
- Test: `src/test/java/com/festival/application/service/nomina/NominaServiceTest.java` (agregar)

**Interfaces:**
- Consumes: `ProgramacionService.plantaDelDia` (Task 1); `AsignacionRepository.findByPersonalIdAndFechaBetween` (Task 1).
- Lector: la asistencia sigue en la planta del lector (sin cambio). Si `plantaDelDia(p, fecha).asignada()` y su planta ≠ planta del lector: nota de la marcación = `"Asignado a <planta> ese día"` (concatenada con " · " a una nota existente, p. ej. la de ausencia). El turno de la entrada: el de `plantaDelDia` solo si su planta es la del lector; si no, el que use hoy la lógica.
- Nómina: `faltas(...)` recibe además `Set<LocalDate> asignadas` (fechas con asignación no quitada en el período, a partir de `inicioLabores`); un día cuenta como laborable si está en los días laborales actuales **o** en `asignadas`. Se mantiene: domingos de descanso salvo que estén asignados; días con ausencia registrada no son falta.

- [ ] **Step 1: Write the failing tests**

```java
// MarcacionLectorServiceTest
@Test void huellaEnOficina_trabajadorAsignadoAOtraPlanta_entraConNota() // resultado ENTRADA, planta = la del lector, nota "Asignado a Funza ese día"
// NominaServiceTest
@Test void diaAsignadoSinAsistencia_esFalta()                     // domingo asignado sin jornada → aparece en faltas
@Test void diaAsignadoConAsistencia_noEsFalta()
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest='MarcacionLectorServiceTest,NominaServiceTest'`
Expected: los 3 tests nuevos FALLAN; los existentes pasan.

- [ ] **Step 3: Implement** según las reglas de arriba (`MarcacionLectorService` y `NominaService` reciben `ProgramacionService` / `AsignacionRepository` por constructor; ajustar los `servicioCon(...)`/setup de sus tests).

- [ ] **Step 4: Run to verify they pass**

Run: `./mvnw -q test -Dtest='MarcacionLectorServiceTest,NominaServiceTest'`
Expected: 0 fallos.

---

### Task 5: Enviador de correos común y correo de bienvenida

**Files:**
- Create: `src/main/java/com/festival/infrastructure/correo/EnviadorCorreo.java`
- Create: `src/main/java/com/festival/infrastructure/correo/CorreoBienvenida.java`
- Create: `src/main/resources/correo/bienvenida.html`
- Modify: `src/main/java/com/festival/application/service/personal/PersonalServiceImpl.java:57-85` (`crearPersonal`)
- Test: `src/test/java/com/festival/infrastructure/correo/CorreoBienvenidaTest.java`
- Test: `src/test/java/com/festival/application/service/personal/BienvenidaAltaTest.java`

**Interfaces:**
- Consumes: `CorreoDesprendible.Mensaje(asunto, html, texto)`, `CorreoDesprendible.CID_LOGO`, `CorreoDesprendible.logoCompatible`, `CorreoDesprendible.nombreEmpresa(EmpresaDTO)`; `ConfiguracionEmpresaService.actual()` y `.logo()`; `ObjectProvider<JavaMailSender>`; `@Value("${spring.mail.username:}")`/remitente con el mismo origen que usa `DesprendibleService`.
- Produces:
  - `EnviadorCorreo` (`@Component`): `boolean disponible()`; `void enviar(String destino, CorreoDesprendible.Mensaje m)` — arma `MimeMessage` multipart related UTF-8, adjunta el logo inline con `CID_LOGO` si existe y es compatible, Reply-To de la empresa si tiene correo; lanza `IllegalStateException("El envío de correos no está configurado en el servidor.")` si no hay sender/remitente. Log `info` con `Trazas.correo(destino)` y el asunto **no** (solo tipo).
  - `CorreoBienvenida.construir(Datos d)` → `Mensaje`; `record Datos(EmpresaDTO empresa, boolean hayLogo, String primerNombre, String cargo, String planta, String direccionPlanta, String turno /*"Mañana · 06:00–14:00" o null*/)`. Asunto exacto: `"Bienvenido(a) a " + nombreEmpresa`. Texto plano con los mismos datos. Valores nulos se omiten (sin "null" en el HTML). Todo valor se escapa como HTML.
  - En `crearPersonal`: tras guardar, si el email no está vacío, enviar la bienvenida **después del commit** (`TransactionSynchronizationManager.registerSynchronization(... afterCommit ...)` o `@TransactionalEventListener(phase = AFTER_COMMIT)` con un evento `TrabajadorCreado(Long personalId)`); cualquier excepción del envío se registra con `log.warn` y no se propaga.

- [ ] **Step 1: Write the failing tests**

```java
// CorreoBienvenidaTest
@Test void incluyeNombreCargoPlantaYTurno()     // html contiene "Ana", "Operaria", "Palermo", "06:00–14:00"; asunto "Bienvenido(a) a Alpha Digital"
@Test void omiteDatosNulos()                     // turno null → html no contiene "null"
@Test void escapaHtml()                          // primerNombre "<b>x</b>" → html contiene "&lt;b&gt;"
// BienvenidaAltaTest
@Test void falloDelCorreo_noRevierteElAlta()     // EnviadorCorreo.enviar lanza → crearPersonal devuelve el DTO y personalRepository.save fue llamado
@Test void sinCorreo_noIntentaEnviar()
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest='CorreoBienvenidaTest,BienvenidaAltaTest'`
Expected: FAIL de compilación.

- [ ] **Step 3: Implement** `EnviadorCorreo`, `CorreoBienvenida` (plantilla `bienvenida.html` con la misma estructura y colores que `desprendible.html`), y el envío tras el alta. `DesprendibleService` no se toca en este plan.

- [ ] **Step 4: Run to verify they pass**

Run: `./mvnw -q test -Dtest='CorreoBienvenidaTest,BienvenidaAltaTest'`
Expected: 5 tests, 0 fallos.

---

### Task 6: Correo de itinerario y "Enviar itinerarios"

**Files:**
- Create: `src/main/java/com/festival/infrastructure/correo/CorreoItinerario.java`
- Create: `src/main/resources/correo/itinerario.html`
- Create: `src/main/java/com/festival/application/service/programacion/ItinerarioService.java`
- Modify: `src/main/java/com/festival/infrastructure/web/controller/ProgramacionController.java` (endpoint nuevo)
- Test: `src/test/java/com/festival/infrastructure/correo/CorreoItinerarioTest.java`
- Test: `src/test/java/com/festival/application/service/programacion/ItinerarioServiceTest.java`

**Interfaces:**
- Consumes: `EnviadorCorreo` (Task 5); `ProgramacionService.pendienteDeAviso`, `AsignacionRepository.findByFechaBetween` (Task 1).
- Produces:
  - `CorreoItinerario.construir(Datos d)` → `Mensaje`; `record Datos(EmpresaDTO empresa, boolean hayLogo, String primerNombre, LocalDate lunes, List<Dia> dias)`; `record Dia(LocalDate fecha, String planta, String direccion, String turno, String horario, String nota, boolean asignada, boolean cambio, boolean quitada)`. Asunto exacto: `"Tu itinerario de la semana del " + d/M` (p. ej. `"Tu itinerario de la semana del 21/12"`). Días sin asignación: "Tu planta de siempre: <planta>". Días `cambio`: etiqueta "Cambió". Días `quitada`: "Ya no vas a <planta>" y lo que aplica ahora.
  - `record ResultadoEnvio(int enviados, List<String> sinCorreo, List<String> fallidos)` (nombres de trabajadores).
  - `ResultadoEnvio enviarSemana(LocalDate lunes, String usuario)` — toma los trabajadores con al menos una asignación `pendienteDeAviso` en la semana; por cada uno: sin email → `sinCorreo`; envío falla → `fallidos` (log `warn` sin contenido) y no marca; envío OK → `notificadaEn = ahora` en todas sus filas de la semana y borra físicamente sus filas `quitada`.
  - Endpoint: `POST /api/programacion/semana/enviar?lunes=` → `ResultadoEnvio`. Si `!enviador.disponible()` → 400 con el mensaje de `EnviadorCorreo`.

- [ ] **Step 1: Write the failing tests**

```java
// CorreoItinerarioTest
@Test void listaLosSieteDiasConPlantaYHorario()   // "Funza", "14:00–22:00", "Tu planta de siempre: Palermo"
@Test void marcaCambiosYQuitadas()               // "Cambió", "Ya no vas a Funza"
// ItinerarioServiceTest
@Test void soloEnviaAQuienTieneCambiosPendientes() // ana pendiente, beto ya notificado → enviar() 1 vez
@Test void sinCorreo_seListaYNoSeMarca()           // resultado.sinCorreo == ["Carla Ruiz"]; notificadaEn sigue null
@Test void falloEnUno_noDetieneLosDemas()          // enviar lanza para ana → fallidos ["Ana Gómez"], beto enviado=1; ana sigue pendiente
@Test void trasEnviar_marcaNotificadaYBorraQuitadas()
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest='CorreoItinerarioTest,ItinerarioServiceTest'`
Expected: FAIL de compilación.

- [ ] **Step 3: Implement** según las interfaces (plantilla `itinerario.html` con la línea gráfica del desprendible; una fila por día).

- [ ] **Step 4: Run to verify they pass**

Run: `./mvnw -q test -Dtest='CorreoItinerarioTest,ItinerarioServiceTest'`
Expected: 6 tests, 0 fallos.

---

### Task 7: Registro de servicios (asignado frente a cumplido)

**Files:**
- Create: `src/main/java/com/festival/application/dto/programacion/ServicioDTO.java`
- Create: `src/main/java/com/festival/application/service/programacion/ServiciosService.java`
- Modify: `ProgramacionController.java` (endpoint nuevo)
- Test: `src/test/java/com/festival/application/service/programacion/ServiciosServiceTest.java`

**Interfaces:**
- Consumes: `AsignacionRepository.findByFechaBetween` (Task 1); `AsistenciaRepository.findByFechaBetween(desde, hasta)`.
- Produces:
  - `enum EstadoServicio { CUMPLIDO, NO_ASISTIO, OTRA_PLANTA, PENDIENTE }`.
  - `record ServicioDTO(LocalDate fecha, Long personalId, String trabajador, String plantaAsignada, String turno, EstadoServicio estado, String plantaMarcada, int minutosTrabajados)`.
  - `List<ServicioDTO> servicios(LocalDate desde, LocalDate hasta, Long plantaId)` — una fila por asignación no quitada (filtra por planta asignada si `plantaId`); estado: asistencia válida ese día en la planta asignada → CUMPLIDO (suma minutos); asistencia solo en otra planta → OTRA_PLANTA (con `plantaMarcada`); sin asistencia y fecha < hoy → NO_ASISTIO; sin asistencia y fecha ≥ hoy → PENDIENTE. Orden: fecha desc, trabajador asc. Rango > 92 días → 400 `"El rango máximo es de 92 días."`.
  - Endpoint: `GET /api/programacion/servicios?desde&hasta&plantaId` → `List<ServicioDTO>`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void asistenciaEnLaPlantaAsignada_cumplidoConMinutos()   // 480 min
@Test void asistenciaEnOtraPlanta_otraPlanta()                  // plantaMarcada "Oficina"
@Test void sinAsistenciaPasado_noAsistio_futuro_pendiente()
@Test void rangoMayorA92Dias_rechaza()
```

- [ ] **Step 2: Run to verify they fail**

Run: `./mvnw -q test -Dtest=ServiciosServiceTest`
Expected: FAIL de compilación.

- [ ] **Step 3: Implement** `ServiciosService` y el endpoint.

- [ ] **Step 4: Run the whole backend suite**

Run: `./mvnw -q test` + el `awk` de Task 3.
Expected: 0 fallos, 0 errores.

---

### Task 8: Pantalla "Programación" en el panel web

**Files:**
- Modify: `corposanpedro-web/src/lib/api.ts` (tipos y funciones; `ModuloPanel` y `MODULOS_PANEL` con `{ valor: "PROGRAMACION", texto: "Programación" }`)
- Modify: `corposanpedro-web/src/app/dashboard/layout.tsx:~20` (entrada de menú `{ href: "/dashboard/programacion", label: "Programación", icon: CalendarRange, modulo: "PROGRAMACION" }`, después de Plantas)
- Modify: `corposanpedro-web/src/app/dashboard/PermisosProvider.tsx:31` (`["/dashboard/programacion", "PROGRAMACION"]`)
- Create: `corposanpedro-web/src/app/dashboard/programacion/page.tsx` (pestañas: Semana · Por planta · Servicios, con `?tab=` como Configuración)
- Create: `corposanpedro-web/src/app/dashboard/programacion/Semana.tsx`
- Create: `corposanpedro-web/src/app/dashboard/programacion/PorPlanta.tsx`
- Create: `corposanpedro-web/src/app/dashboard/programacion/Servicios.tsx`
- Create: `corposanpedro-web/src/app/dashboard/programacion/EditarCelda.tsx` (modal)
- Create: `corposanpedro-web/src/app/dashboard/trabajadores/ProximasAsignaciones.tsx` y render en `trabajadores/page.tsx` después de `<HuellasTrabajador …/>`

**Interfaces:**
- Consumes: endpoints de Tasks 2, 6, 7.
- Produces en `api.ts`: tipos `SemanaDTO`, `FilaSemana`, `CeldaSemana`, `PlantaDiaDTO`, `AsignarRequest`, `ResultadoEnvio`, `ServicioDTO`, `EstadoServicio`; funciones `fetchSemana(lunes, filtros)`, `fetchPlantaSemana(plantaId, lunes)`, `asignar(req)`, `quitarAsignaciones(personalId, fechas)`, `copiarSemanaAnterior(lunes)`, `enviarItinerarios(lunes)`, `fetchTurnoSugerido(personalId, plantaId)`, `fetchServicios(desde, hasta, plantaId?)`, `fetchProximasAsignaciones(personalId)` (→ `GET /api/programacion/trabajador/{personalId}` de Task 2). La ficha oculta el bloque "Próximas asignaciones" si la respuesta es 403 (usuario sin módulo Programación) y muestra "Sin asignaciones en los próximos 14 días" si viene vacía.

Comportamiento de la pantalla (lo que la spec fija):
- **Semana:** selector ‹ semana › (lunes a domingo, arranca en la semana actual), filtros planta fija / área / cargo / búsqueda; tabla paginada (25 por página) con columna trabajador + 7 días. Celda asignada: planta + turno corto con fondo de color suave; sin asignación: `Fija · <planta>` en gris; quitada: tachada; ausencia: icono de alerta con título "Tiene ausencia registrada"; no editable: sin cursor. Clic en celda editable → `EditarCelda` (planta, turno precargado con `fetchTurnoSugerido` al cambiar planta, nota, botón "Quitar asignación"). Clic con Shift en otras celdas editables de la misma fila las agrega a la selección y el modal aplica a todas las fechas. Badge "Pendiente de avisar" por fila. Botones: "Copiar semana anterior" (muestra "Se copiaron N asignaciones") y "Enviar itinerarios" (muestra enviados, y lista sin correo / fallidos).
- **Por planta:** selector de planta + semana; 7 columnas (o tarjetas en pantallas angostas) con la lista de personas y su turno; los asignados con etiqueta "Asignado".
- **Servicios:** rango de fechas (por defecto la semana actual), planta opcional, filtro por estado; tabla paginada Fecha · Trabajador · Planta asignada · Turno · Estado · Planta marcada · Horas.
- Estados vacíos con texto ("Nadie programado en esta planta esta semana.").

- [ ] **Step 1: Implement** `api.ts`, menú, permisos y los componentes descritos.

- [ ] **Step 2: Type-check**

Run (en `corposanpedro-web`): `npx tsc --noEmit -p .`
Expected: sin salida.

- [ ] **Step 3: Arranque de humo del backend en 8099**

Run (en `CoorpoSanpedroBackend`): empaquetar con `./mvnw -q -DskipTests package`, arrancar el jar en el puerto 8099 con `.env` cargado en subshell y `HIK_HABILITADO=false`, luego `curl -s -o /dev/null -w "%{http_code}" http://localhost:8099/api/programacion/semana?lunes=2026-12-21` y detener solo ese PID.
Expected: arranca ("Started … in"), la tabla `asignaciones` existe y la ruta responde `401` sin token.
