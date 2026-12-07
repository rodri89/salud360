# Plan — Spec 101: HC de odontología, pantallas (guardado en el dispositivo)

Estado: aprobado por el usuario (2026-11-19), con Q1 a Q4 resueltas (sección 10)
Spec: [spec.md](spec.md), aprobada el 2026-11-19. Rama: `hc_odontologia`.

## 1. Resumen

- Módulo nuevo `especialidades/odontologia` con una definición de un solo tipo de consulta («Consulta», pestaña «Datos»)
  y cinco secciones `CUSTOM` hechas a medida en Compose, como `DesarrolloMadurativoSeccion` (pediatría) y
  `ChildPughSeccion` (clínica).
- Las reglas (odontograma, orden, saldos, validaciones de imagen y de montos, regla del aviso de 2 s, formato de fechas)
  van como funciones puras en `core/data/.../odontologia/` (commonMain), sin Compose ni red y con «hoy»/«ahora» como
  parámetro, con tests en `core/data` (`commonTest`/`jvmTest`).
- Persistencia: **solo `registro_clinico` y `archivo`**, especialidad `odontologia`, por paciente, escritas con
  `dirty = 0`. **Sin migración** (RNF-3). Un repositorio propio, `OdontologiaRepository`, en `core/data`.
- RNF-2 se garantiza por construcción (tablas que `SyncEngine` no maneja + `dirty = 0` + sin backend de odontología)
  y con un test que lo comprueba (sección 6).
- Hallazgos del código que cambian el alcance técnico (no la spec):
  1. En la web, `ArchivoStore` guarda los adjuntos **en memoria de la pestaña**: una radiografía se pierde al recargar,
     y eso rompe RF-7. Hace falta un `ArchivoStore` web persistente (IndexedDB). Es un cambio compartido, aprobado en esta
     rama (Q1).
  2. En iOS el selector de archivos de `features/hc` está sin conectar (`IosPlatformHooks.filePicker` nunca se
     registra). Odontología trae su propio selector de imágenes, escrito en Kotlin/Native con UIKit/PhotosUI, sin
     dependencias nuevas.
  3. `paciente_extra` **sí** pasa por `SyncEngine` (no está en `TABLAS_CLINICAS_DE_CONTENIDO`): cada minuto sus filas
     `dirty` salen en un `POST <turnos>/api/salud360/sync/push` (que da 404, pero el pedido lleva los datos). Por eso
     odontología no usa `paciente_extra` (D1).

## 2. Módulos y archivos

### `core/data` (lógica y datos; sin Compose)

Archivos nuevos en `core/data/src/commonMain/kotlin/com/salud360/core/data/odontologia/`:

| Archivo | Responsabilidad | RF |
|---|---|---|
| `Odontograma.kt` | Piezas FDI y su disposición (adultos/niños, arriba/abajo, mitades); `Cara` (superior, inferior, izquierda, derecha, centro); `ColorCara` y ciclo blanco→azul→rojo; `Cruz` y ciclo; `EstadoPieza` (caras, cruz, letras, tilde); operaciones puras `tocarCara` (ignorada si la cruz la tapa: el centro siempre, con cruz), `pulsacionLargaCentro` (solo sin cruz → roja; no cambia el color), `tocarCruz`, `tocarNumero`, `escribirCasillero` (2 primeros caracteres, tal cual); `OdontogramaPaciente` (piezas + tiempo estimado + plan) y su (de)serialización a los campos del registro, tolerante: lo que falta o no se entiende se lee en blanco | RF-31 a RF-39 |
| `ListasOdontologia.kt` | `TrabajoPlan` y `TrabajoRealizado` (fecha, texto, completado / debe, haber, orden de carga); `ordenarPlan` (fecha desc; a igual fecha, más viejo primero); `conSaldos` (fecha asc + orden de carga, desde 0); `saldoActual`; `saldoMientrasSeEscribe(debe, haber)` (vacío = 0); validaciones `validarTextoObligatorio`, `fechaDeFilaOAnterior` (RF-54b), `validarFechaParaAgregar` (RF-62b) y `avisosAlAgregarTrabajo(texto, fecha)`, que devuelve la lista ordenada de avisos (primero el del texto, después el de la fecha; RF-62c, cambio del 2026-11-19); `aceptarMonto(nuevo, anterior)` (solo dígitos, ≤ 8, vacío = 0; si no, queda el anterior) | RF-51, RF-53, RF-54, RF-54b, RF-61, RF-62, RF-62b, RF-64, RF-66, RF-67 |
| `Radiografias.kt` | `validarRadiografia(nombre, bytes)`: la primera condición que falla en el orden de la web, con los textos exactos de RF-22 (extensión, sin distinguir mayúsculas; tamaño ≤ 10 485 760 bytes con «Tamaño actual» escrito como `round(…, 2)` de PHP —sin ceros de relleno ni punto
sobrante: «10MB», «10.5MB», «11.44MB»— (cambio del 2026-11-19); contenido JPEG `FF D8 FF` o PNG `89 50 4E 47`); `recortarTitulo` (255) y `recortarDescripcion` (1000); textos de avisos de la sección | RF-20, RF-21, RF-22, RF-22b |
| `AvisoDeGuardado.kt` | Máquina de estados pura del aviso de RF-8b: `alCambiar(ahoraMs)`, `alConfirmarGuardado(ahoraMs)`, `alFallar()`, `avisoEn(ahoraMs): Boolean` (true una sola vez, cuando hay un guardado confirmado posterior al último cambio y pasaron 2000 ms sin cambios) | RF-8b, RF-8c |
| `TextosOdontologia.kt` | Títulos, etiquetas, ayudas y avisos de la spec (una sola fuente para pantalla y tests) y `fechaParaMostrar` / `fechaHoraParaMostrar` (dd/mm/aaaa y dd/mm/aaaa hh:mm 24 h) | RF-3, RF-75 y textos de todos los RF |

Archivo nuevo en `core/data/src/commonMain/kotlin/com/salud360/core/data/repos/`:

| Archivo | Responsabilidad | RF |
|---|---|---|
| `OdontologiaRepository.kt` | Lee y escribe lo de odontología del paciente sobre `registro_clinico` y `archivo` (sección 3), **siempre con `dirty = 0`**. Alerta (una fila; la consulta de referencia pasa a ser la que guarda), odontograma (una fila; la consulta de referencia queda la primera), plan (alta, fecha, completado, texto —cambio del 2026-11-20—, baja), trabajo realizado (alta, edición —cambio del 2026-11-20—, baja), radiografías (alta con imagen guardada en `ArchivoStore`; si `guardar` falla, no escribe nada y devuelve el error; baja). Flujos por paciente para la pantalla. No llama a `HcApiSync`, `SyncEngine` ni a ningún backend | RF-6, RF-7, RF-12, RF-13, RF-23, RF-23b, RF-27, RF-38, RF-52, RF-54, RF-55, RF-57, RF-58, RF-63, RF-68, RF-69b |

Cambio aditivo (archivo compartido, una línea): `DataModule.kt` → `single { OdontologiaRepository(get(), get()) }`.
**No** se agrega nada a `HcBackends` ni a `HcApiClients`: odontología no tiene backend en esta entrega.

Por Q1 (aprobada, en esta rama): `core/data/src/wasmJsMain/.../files/ArchivoStore.wasmJs.kt` pasa de memoria a IndexedDB (interop
JS propio, como el worker de sql.js; sin paquetes npm). Mantiene la API `expect`; `guardar` lanza una excepción si el
navegador rechaza la escritura (cuota), que es lo que dispara RF-23b. Afecta a todas las HC en la web (los adjuntos
pasan a sobrevivir a la recarga).

### `features/hc` (compartido; cambio mínimo y aditivo)

- `ConsultaViewModel.kt`: un método nuevo `avisarGuardadoLocal()` que solo actualiza `guardadoEn` (el chip
  «Guardado» de la cabecera), **sin** `marcarSucia()` ni `sync.sincronizar()`. Lo usan las secciones de odontología
  para RF-8.
- **Cambio del 2026-11-19 (RF-8c), también compartido:** `ConsultaViewModel.kt` suma un estado de falla local (p. ej.
  `falloLocal: StateFlow<Boolean>`) y el método `avisarFalloLocal()`; `avisarGuardadoLocal()` lo apaga. `ConsultaScreen.kt`
  muestra en el chip de la cabecera «Error al guardar» mientras ese estado esté prendido, antes de «Guardado» / «En
  edición». Solo odontología llama a `avisarFalloLocal()`: en las demás HC el estado queda siempre apagado y la
  cabecera se ve como hoy. Se avisa en el PR como cambio en archivos compartidos.

### `especialidades/odontologia` (módulo nuevo)

`build.gradle.kts` copiado de `especialidades/clinica` (`salud360.kmp.compose`; `api(:core:model)`,
`api(:features:hc)`). Archivos en `src/commonMain/kotlin/com/salud360/especialidades/odontologia/`:

| Archivo | Responsabilidad | RF |
|---|---|---|
| `Odontologia.kt` | `EspecialidadDefinition(codigo = "odontologia", nombre = "Odontología", nombreLegacy = "hc_odontologia")`, un `TipoConsultaDef("consulta", "Consulta", pestanias = [DATOS_PACIENTE], secciones = las 5 en orden)`, las cinco `SeccionDef` `CUSTOM` con sus títulos de la web e `inicialmenteExpandida = false`, `apiBaseUrl = null`, y `odontologiaContribution` con los cinco renderers | RF-1, RF-3, RF-5, RF-9 |
| `EstadoOdontologia.kt` | Estado de pantalla por paciente (no `ViewModel` de Koin; se crea con `remember` y `koinInject<OdontologiaRepository>()`): en memoria + autoguardado a 600 ms para alerta y odontograma, `AvisoDeGuardado` con un reloj, avisos breves, llamada a `ctx.vm.avisarGuardadoLocal()` y, si el guardado de alerta u odontograma falla, a `ctx.vm.avisarFalloLocal()` (RF-8c, cambio del 2026-11-19). Usa `ctx.consultaId` como consulta de referencia. **Ignora `ctx.soloLectura`** (DW-6): odontología no tiene consultas de la web | RF-6b, RF-8, RF-8b, RF-8c |
| `AlertaMedicaSeccion.kt` | Tarjeta plegable con ícono rojo en el título si «SI»; radios SI/NO; descripción | RF-10 a RF-14 |
| `RadiografiasSeccion.kt` | Bloque de subida, galería, imagen completa, confirmaciones y avisos | RF-20 a RF-27 |
| `OdontogramaSeccion.kt` | Campos de texto, dos grillas con desplazamiento horizontal, diagrama dibujado en `Canvas` con detección de toque por zona (triángulos, centro, trazos de la cruz) y pulsación larga de 800 ms | RF-30 a RF-41 |
| `PlanTratamientoSeccion.kt` | Alta, tabla ordenada, selector de fecha, casilla, confirmación de baja, avisos | RF-50 a RF-58, RF-75 |
| `TrabajoRealizadoSeccion.kt` | Alta, montos, saldo, tabla, confirmación de baja, avisos; desde el 2026-11-20 también la edición (ver sección 11) | RF-60 a RF-69f, RF-75, RF-76 a RF-78 |
| `SelectorDeImagen.kt` (`expect`) + `androidMain`/`iosMain`/`wasmJsMain`/`jvmMain` | `rememberSelectorDeImagen(origen: Archivos/Galeria/Camara)`. Web: `<input type=file accept=image/jpeg,image/png>`. Android: `OpenDocument` (archivos), `PickVisualMedia` (galería), `TakePicture` con el `FileProvider` que ya existe (cámara). iOS (Kotlin/Native): `UIDocumentPickerViewController` (archivos, JPEG/PNG), `PHPickerViewController` pidiendo la representación `public.jpeg` (convierte HEIC, RF-22b), `UIImagePickerController` (cámara). JVM: sin selector. `camaraDisponible()` por plataforma | RF-28, RF-29, RF-22b |

Test en `especialidades/odontologia/src/commonTest/`: `OdontologiaDefinicionTest` (código, un tipo, pestaña Datos, las 5
secciones en orden con sus títulos, todas `CUSTOM`, cerradas al empezar, `renderKey` registrado, sin `apiBaseUrl`).
El plugin `salud360.kmp.compose` ya da `jvmTest` (como en `especialidades/clinica`); se corre con
`./gradlew :especialidades:odontologia:jvmTest`.

### Alta del módulo (archivos compartidos; una línea cada uno, sin reordenar)

- `settings.gradle.kts`: `include(":especialidades:odontologia")`.
- `composeApp/build.gradle.kts`: `api(project(":especialidades:odontologia"))`.
- `composeApp/.../AppDi.kt`: un `import` y `odontologiaContribution` al final de la lista `especialidades`.
- `iosApp/.../Info.plist` (Q3 aprobada): `NSCameraUsageDescription`.
- `gradle.properties`: **sin cambios** (no hay URL de HC en esta entrega).

### Lo que no se toca

`core/database` (ni `.sq` ni migraciones), `HcRepository`, `HcApiSync`, `SyncEngine`, `SyncAdapters`, `HcBackends`,
`core/ui` (el color de odontología usa el de la rama por defecto de `Salud360Colors.especialidad`).

## 3. Persistencia (sin migración)

Todo con `especialidad = "odontologia"`, `paciente_id` del paciente y `dirty = 0`:

| Dato | Tabla y `tipo` | Filas | `consulta_id` | `fecha` | `campos_json` |
|---|---|---|---|---|---|
| Alerta médica | `registro_clinico`, `odo_alerta` | una por paciente (id estable `odo_alerta:<paciente>`) | la última consulta que guardó | — | `alerta` (`si`/`no`/vacío = sin elegir), `descripcion` |
| Odontograma | `registro_clinico`, `odo_odontograma` | una por paciente (`odo_odontograma:<paciente>`) | la primera que guardó (no cambia) | — | `tiempo_estimado`, `plan_tratamiento`, `piezas` (JSON compacto: solo las piezas con algo marcado) |
| Plan de tratamiento | `registro_clinico`, `odo_plan` | una por trabajo | la de alta | la del trabajo | `trabajo`, `completado` (`1`/`0`), `alta` (ms) |
| Trabajo realizado | `registro_clinico`, `odo_trabajo` | una por trabajo | la de alta | la del trabajo | `trabajo`, `debe`, `haber` (enteros), `alta` (ms) |
| Radiografía | `registro_clinico`, `odo_radiografia` + `archivo` (sección `odo_radiografias`, `registro_id` = la fila) | una + un adjunto | la de alta | hoy | registro: `titulo`, `descripcion`, `alta` (ms). Archivo: nombre, mime, tamaño, `ruta_local` |

- Bajas: `activo = 0` (registro y archivo), `dirty = 0`; el archivo local se borra de `ArchivoStore` después de la baja.
- El saldo **no se guarda**: se calcula siempre (RF-64). La 102 decide qué hacer con el `saldo` de la web (pendiente en
  la spec).
- «Último gana» (dos pestañas, RF-6, casos límite): cada guardado reescribe la fila completa; no hay mezcla.
- Datos por paciente compartidos entre médicos (RF-6): las lecturas filtran por paciente y especialidad, no por médico.

## 4. Consulta y pantallas

- Ciclo de la consulta (RF-70 a RF-72): el de siempre de la app (`HistoriaClinicaScreen`: nueva consulta o
  continuar la en curso, cerrar, anular). Anular solo cambia el estado de la consulta: no toca `registro_clinico` ni `archivo` (verificado en
  `HcRepository.anularConsulta`). Las consultas anteriores se listan como en las demás HC.
- `RenderSeccionSola` fuerza `inicialmenteExpandida = true` en consultas en lectura: las secciones de odontología
  ignoran ese valor y siempre empiezan cerradas (RF-5), y siempre son editables (RF-6b, DW-6).
- Datos del paciente (RF-4): la pestaña «Datos» común. Se verifica a mano que muestre los campos de RF-4; si faltara
  alguno, se para y se pregunta (tocaría una pantalla compartida).
- Licencia (RF-9): la licencia del servidor se consulta solo contra backends registrados; odontología no tiene, así
  que no se bloquea. Se verifica a mano (M2).

## 5. Sin conexión

Todo es local: no hay reconciliación en esta entrega. Lo cargado queda en la base del dispositivo (y, con Q1, las
imágenes web en IndexedDB) y no sale (sección 6). Qué se hace con esto cuando llegue la API es tema de la 102 y de la spec de escritura.

## 6. RNF-2: que nada salga del dispositivo

Análisis del código actual:

- `SyncEngine` (cada minuto tras el login) solo empuja las tablas de `SyncAdapters.todos`, que **excluye**
  `registro_clinico`, `archivo`, `consulta`, `seccion_valor`, etc. (`TABLAS_CLINICAS_DE_CONTENIDO`), pero **incluye
  `paciente_extra`** → odontología no usa `paciente_extra`.
- `HcApiSync` solo envía si hay backend para la especialidad; odontología no tiene (y además las filas van con
  `dirty = 0`, así que tampoco saldrían el día que exista un backend: RNF-2 «nada puede salir por su cuenta»).
- `archivosPendientesDeSubir` no tiene llamadores; `ConsultaViewModel.agregarArchivo` llama a `sync.sincronizar()` y
  `marcarSucia()`: odontología **no** lo usa (sube por `OdontologiaRepository`).
- Riesgo residual: la **cabecera de la consulta** de odontología la escribe `HcRepository` con `dirty = 1` (como en
  todas las HC). Hoy no sale (tabla excluida y sin backend), pero el día que la spec de escritura registre un backend, `HcApiSync`
  crearía esas consultas en la web. No es dato de las cinco secciones; por decisión del usuario (Q4) lo resuelve la
  spec de escritura (antes «la 103»; la 103 pasó a ser Deudores) y queda anotado en «Fuera de alcance» de la spec.

Cómo se prueba: test `OdontologiaSinEnvioTest` (jvmTest, `core/data`) y la prueba manual M10 (tráfico de red en
`devWeb` durante la carga y 2 minutos después).

## 7. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Alerta y odontograma como **una fila de `registro_clinico` por paciente** | `paciente_extra` (lo natural para «del paciente»): pasa por `SyncEngine` y saldría en `sync/push` (RNF-2). `seccion_valor`: es por consulta |
| D2 | Escribir todo con **`dirty = 0`** | `dirty = 1` confiando en que no hay backend: el día que la spec de escritura lo agregue saldría todo de golpe (lo que RNF-2 prohíbe y AGENTS.md advierte) |
| D3 | Reglas en `core/data/odontologia` con tests en `core/data` | En el módulo de la especialidad: la constitución pide la lógica en `core/*` y ahí ya están los tests configurados |
| D4 | `OdontologiaRepository` propio | Reusar `HcRepository`/`ConsultaViewModel` (`guardarRegistro`, `agregarArchivo`): escriben `dirty = 1`, llaman a `marcarSucia`/`sincronizar` y son archivos compartidos con lógica de la HC general |
| D5 | Radiografía = registro (título, descripción, alta) + archivo enlazado por `registro_id` | Columnas nuevas en `archivo`: migración (RNF-3) |
| D6 | `ArchivoStore` web en IndexedDB (Q1, en esta rama) | Guardar la imagen en base64 dentro de SQLite: la base web se copia entera a IndexedDB en cada escritura (10 MB por radiografía en cada autoguardado). Dejarlo en memoria: rompe RF-7 |
| D7 | Selector de imagen propio del módulo (expect/actual), iOS en Kotlin/Native | Cambiar `rememberFilePicker` de `features/hc` (compartido, sin galería ni cámara) o conectar `IosPlatformHooks` desde Swift (hoy no está conectado; más piezas) |
| D8 | Indicador con `avisarGuardadoLocal()` aditivo en `ConsultaViewModel` | Indicador propio en cada sección: RF-8 pide el de la app |
| D9 | Secciones `CUSTOM` que ignoran `soloLectura` y `inicialmenteExpandida` forzado | Cambiar `RenderSeccionSola` para todas las HC: compartido y afecta a otras |
| D10 | Odontograma dibujado en `Canvas` con zonas geométricas (proporciones de la spec) | Botones superpuestos: no reproducen triángulos ni la cruz encima |
| D11 | Estado de pantalla con `remember` + `koinInject` | `ViewModel` de Koin propio: exige registrar un módulo Koin más en `AppDi` |
| D12 (2026-11-19) | «Error al guardar» con un estado y un método nuevos en `ConsultaViewModel`, que solo llama odontología | Indicador de error propio dentro de cada sección: RF-8c pide el de la cabecera. Cambiar el autoguardado común para todas las HC: fuera del alcance de esta spec |
| D13 (2026-11-20) | Edición: el repositorio relee la fila y escribe **solo los campos que edita el diálogo** sobre lo que hay en la base (plan: texto; trabajo realizado: fecha, texto, debe, haber), conservando `consulta_id`, `alta`, `completado` y `activo` | Reescribir la fila entera con lo que tenía la pantalla al abrir el diálogo: pisaría la fecha o «Completado» que cambió otra pestaña (RF-78) y podría recrear una fila borrada (RF-77) |
| D14 (2026-11-20) | El orden de carga (`alta`) no cambia al editar; la fecha nueva reubica la fila y los saldos se recalculan con la misma `conSaldos` de siempre | Tratar la edición como baja + alta: cambiaría el orden de carga (y el lugar entre filas de la misma fecha) y la consulta de referencia |

## 8. Tests

Comandos (Mac: `./gradlew`; Windows: `.\gradlew`): `./gradlew :core:data:jvmTest --tests '*Odontolog*' --tests '*Odontograma*' --tests '*Radiografias*' --tests '*AvisoDeGuardado*'`
(las 7 clases de odontología de `core:data`: `OdontogramaTest`, `ListasOdontologiaTest`, `RadiografiasTest`,
`AvisoDeGuardadoTest`, `TextosOdontologiaTest`, `OdontologiaRepositoryTest` y `OdontologiaSinEnvioTest`; 119 tests al
2026-11-20) y `./gradlew :especialidades:odontologia:jvmTest`. Ojo: `'*Odontologia*'` u `'*Odontolog*'` solos **no** toman
`OdontogramaTest` («Odonto**g**rama» no contiene «Odonto**log**»); hace falta `'*Odontograma*'`. Compilación:
`:especialidades:odontologia:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs`.

| Test (módulo, source set) | RF |
|---|---|
| `OdontogramaTest` (core/data, commonTest) | RF-31, RF-33, RF-34, RF-35, RF-36, RF-37, RF-38 (serialización), RF-39 |
| `ListasOdontologiaTest` (core/data, commonTest) | RF-51, RF-53, RF-54, RF-54b, RF-61, RF-62, RF-62b, RF-62c, RF-64, RF-66, RF-67 |
| `RadiografiasTest` (core/data, commonTest) | RF-20 (máximos), RF-21, RF-22 (con «10MB», «10.5MB», «11.44MB»), RF-22b |
| `AvisoDeGuardadoTest` (core/data, commonTest; reloj falso) | RF-8b, RF-8c |
| `TextosOdontologiaTest` (core/data, commonTest) | RF-75 |
| `OdontologiaRepositoryTest` (core/data, jvmTest; base en memoria como `HcRepositoryTest`) | RF-6, RF-7, RF-12, RF-13, RF-23, RF-23b (store que falla), RF-27, RF-38, RF-52, RF-54, RF-55, RF-57, RF-63, RF-68, RF-71 (anular no borra) |
| `OdontologiaSinEnvioTest` (core/data, jvmTest) | RNF-2: tras cargar de todo, `SyncAdapters.todos(db)` no devuelve cambios, `paciente_extra`/`registro_clinico`/`archivo` sin filas `dirty`, y `HcApiSync.empujarTodo()` con un backend falso de pediatría que falla si lo llaman no envía nada de odontología |
| `OdontologiaDefinicionTest` (especialidades/odontologia, commonTest) | RF-1, RF-3, RF-5 |
| Edición, 2026-11-20 (ver sección 11): `ListasOdontologiaTest`, `OdontologiaRepositoryTest`, `OdontologiaSinEnvioTest` (core/data) y `PlanTratamientoTest`, `TrabajoRealizadoTest` (especialidades/odontologia) | RF-56 a RF-56d, RF-66, RF-69c a RF-69f, RF-76 a RF-78 |

A mano con `./gradlew devWeb` (y en un teléfono Android; iOS en la Mac): ver la lista M1 a M12 de la tarea T17. Cubren
RF-2, RF-4, RF-6b, RF-8, RF-8c (cabecera), RF-9, RF-10 a RF-14 (pantalla), RF-24 a RF-29, RF-30, RF-32, RF-40, RF-41, RF-50, RF-56,
RF-58, RF-60, RF-65, RF-69, RF-69b, RF-70 a RF-72, RNF-1, RNF-2 (tráfico) y RNF-6.

## 9. Cambios fuera de este repo

**Ninguno.** No se toca el Laravel de odontología ni turnos (turnos ya permite habilitar `odontologia`).

## 10. Preguntas resueltas (usuario, 2026-11-19)

- Q1. `ArchivoStore` web persistente (IndexedDB) para que las radiografías sobrevivan a la recarga (RF-7): **sí, dentro
  de esta rama (`hc_odontologia`)**, no en un PR aparte. Se avisa en el PR que es un cambio compartido (afecta a los
  adjuntos de todas las HC en la web).
- Q2. El modal de la primera consulta («qué secciones querés ver») **se deja como está** para odontología.
- Q3. **Sí** a `NSCameraUsageDescription` en el `Info.plist` de iOS para la cámara (RF-29).
- Q4. Las cabeceras de consulta de odontología que quedan `dirty` **se resuelven en la spec de escritura** (antes decía «la 103», que pasó a ser Deudores; anotado en «Fuera de
  alcance» de la spec y en la sección 6).

## 11. Cambio del 2026-11-20: editar filas del plan y del trabajo realizado

Spec: RF-56 a RF-56d, RF-66 y RF-69 ajustados, RF-69c a RF-69f, RF-76 a RF-78, DW-13. **Nada compartido**: no cambian
`core/database` (sin migración: se reescribe la misma fila de `registro_clinico`), `features/hc`, `core/model`,
`composeApp` ni los archivos de alta. Sigue todo con `dirty = 0` (RNF-2).

### `core/data` (lógica pura y repositorio)

| Archivo | Qué cambia | RF |
|---|---|---|
| `odontologia/ListasOdontologia.kt` | `avisosAlEditarPlan(texto)` (aviso de RF-56b o ninguno); `avisosAlEditarTrabajo(texto, fecha)` = misma regla y orden que `avisosAlAgregarTrabajo` (RF-62c); `planSinCambios(fila, texto)` y `trabajoSinCambios(fila, fecha, texto, debe, haber)` (montos comparados como números: vacío = 0); `aplicarEdicion…` puras que devuelven la fila con los campos nuevos y `alta`, `consulta` y `completado` intactos. El orden y los saldos siguen saliendo de `ordenarPlan` y `conSaldos` | RF-56b, RF-56c, RF-69d, RF-69e, RF-76 |
| `odontologia/TextosOdontologia.kt` | «Editar», «Editar trabajo a realizar», «Editar trabajo realizado», «Guardar», «Cancelar», «TRABAJO ACTUALIZADO», «ERROR AL ACTUALIZAR TRABAJO», «EL TRABAJO YA NO EXISTE» | RF-56, RF-56c, RF-56d, RF-69c, RF-69e, RF-69f, RF-77 |
| `repos/OdontologiaRepository.kt` | `editarTextoPlan(id, texto)` y `editarTrabajoRealizado(id, fecha, texto, debe, haber)`: releen la fila; si no existe o está dada de baja devuelven «ya no existe» sin escribir; si no hay cambios, «sin cambios» sin escribir; si no, reescriben la fila solo con los campos editados (D13), `dirty = 0`; una falla de escritura llega como error y la fila queda como estaba | RF-56c, RF-56d, RF-69e, RF-69f, RF-76, RF-77, RF-78 |

### `especialidades/odontologia`

| Archivo | Qué cambia | RF |
|---|---|---|
| `PlanTratamientoSeccion.kt` (y su estado de pantalla) | Botón lápiz junto al tacho; diálogo con el texto; «Guardar» valida, llama al repositorio y según el resultado cierra con «TRABAJO ACTUALIZADO», cierra sin aviso (sin cambios), cierra con «EL TRABAJO YA NO EXISTE» y relee, o queda abierto con «ERROR AL ACTUALIZAR TRABAJO». El diálogo abierto cuenta como acción en curso para la relectura de C2: no se pisa lo escrito | RF-56 a RF-56d, RF-76 a RF-78 |
| `TrabajoRealizadoSeccion.kt` (y su estado de pantalla) | Lo mismo con «Fecha», «Trabajo Realizado», «Debe» y «Haber» (montos con `aceptarMonto`, avisos en el orden de RF-62c); al guardar, la tabla se reordena, se recalculan los saldos y «Saldo» pasa al saldo actual si no se están escribiendo montos en el alta | RF-66, RF-69c a RF-69f, RF-76 a RF-78 |

### Tests (primero en rojo)

| Test | RF |
|---|---|
| `ListasOdontologiaTest` (core/data, commonTest) | Avisos de edición (vacío, espacios, texto y fecha vacíos en el orden de RF-62c); «sin cambios» con montos «0»/vacío y «007»/«7»; la fila editada conserva `alta`, consulta y completado; fecha nueva → lugar nuevo y saldos recalculados (fila del medio, fecha anterior, misma fecha que otra) — RF-56b, RF-56c, RF-69d, RF-69e, RF-76 |
| `OdontologiaRepositoryTest` (core/data, jvmTest) | Editar texto del plan no toca fecha/completado/consulta; editar trabajo realizado guarda los cuatro campos y conserva consulta y `alta`; sin cambios no escribe (mismo `updated_at`); fila borrada → «ya no existe» y no se recrea; otra escritura de fecha/completado entre la lectura y la edición se respeta; falla de escritura deja la fila igual — RF-56c, RF-56d, RF-69e, RF-69f, RF-76, RF-77, RF-78 |
| `OdontologiaSinEnvioTest` (core/data, jvmTest) | Suma ediciones a la carga: sigue sin nada `dirty` ni cambios en `SyncAdapters.todos` — RNF-2 |
| `PlanTratamientoTest`, `TrabajoRealizadoTest` (especialidades/odontologia, jvmTest) | Estado de pantalla: abrir con los valores actuales; cancelar no cambia nada; cada resultado (guardado, sin cambios, ya no existe, error) da el aviso y el estado del diálogo de la spec; relectura con el diálogo abierto no lo pisa; «Saldo» tras editar — RF-56 a RF-56d, RF-66, RF-69c a RF-69f, RF-76 a RF-78 |

A mano: pasos nuevos en la lista única de T17 (secciones 6 y 7).
