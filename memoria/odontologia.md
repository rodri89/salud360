# Memoria — Odontología (odontologia)
Rama: hc_odontologia · Specs: 1xx · Última actualización: 2026-11-19

## Estado
- Spec 101 (pantallas, guardado local) aprobada el 2026-11-19; plan y tareas (T1–T17, etapas E1–E6) aprobados el mismo día.
- T1 hecha (2026-11-19): `core/data/.../odontologia/Odontograma.kt` (piezas, disposición y gestos) con `OdontogramaTest` (23 tests);
  `:core:data:jvmTest` en verde.
- T2 hecha (2026-11-19): el odontograma va y vuelve de los campos del registro (`tiempo_estimado`, `plan_tratamiento`,
  `piezas` = JSON compacto con solo las piezas marcadas; lectura tolerante). `OdontogramaTest` 32 tests; `:core:data:jvmTest` en verde.
- T3 hecha (2026-11-19): `ListasOdontologia.kt` (orden del plan, saldos por fecha + orden de carga, montos, validaciones de
  alta); `ListasOdontologiaTest` 21 tests; `:core:data:jvmTest` en verde.
- T4 hecha (2026-11-19): validación de radiografías (orden y textos de `MedicoController::guardarRadiografia` de la web),
  `AvisoDeGuardado` (aviso una vez por tanda) y `TextosOdontologia` (todos los textos de la spec + fechas dd/mm/aaaa [hh:mm]);
  26 tests nuevos; `:core:data:jvmTest` en verde. E1 (lógica pura) completa.
- T5 hecha (2026-11-19): `OdontologiaRepository` con alerta (`odo_alerta:<paciente>`, campos `alerta` si/no/vacío y
  `descripcion`) y odontograma (`odo_odontograma:<paciente>`), siempre `dirty = 0`; registrado en `DataModule`.
  `OdontologiaRepositoryTest` 15 tests; `:core:data:jvmTest` en verde.
- T6 hecha (2026-11-19): plan (`odo_plan`), trabajo realizado (`odo_trabajo`, saldo calculado al leer) y radiografías
  (`odo_radiografia` + `archivo` sección `odo_radiografias`; primero la imagen y después la base; si algo falla no queda nada
  y devuelve `Result.failure`). Bajas lógicas, nada `dirty`. `OdontologiaRepositoryTest` 33 tests; `:core:data:jvmTest` en verde.
- T7 hecha (2026-11-19): `OdontologiaSinEnvioTest` (RNF-2): tras cargar de todo, ni `SyncAdapters.todos` ni `HcApiSync`
  mandan nada; solo la cabecera de la consulta queda `dirty` (Q4, spec 103). `:core:data:jvmTest` en verde (2775). E2 completa.
- T8 hecha en código (2026-11-19): `ArchivoStore` web en IndexedDB (`salud360-adjuntos`/`archivos`, claves `idb:`), sin
  dependencias. JS probado en Chrome sin ventana; falta la prueba a mano en devWeb (pasos en tasks.md, T8). E3 completa.
- T9 hecha en código (2026-11-19): módulo `especialidades/odontologia` (definición, cinco tarjetas vacías cerradas, ids y
  renderKey `odo_*`), alta en la app y `ConsultaViewModel.avisarGuardadoLocal()`. `:especialidades:odontologia:jvmTest` 6
  en verde. Falta la prueba a mano en devWeb (pasos en tasks.md, T9).
- T10 hecha en código (2026-11-19): `EstadoOdontologia.kt` (`Autoguardado` 600 ms + aviso por tanda, `AvisosBreves`,
  `EstadoAlerta`) y «Alerta Médica» completa. `EstadoOdontologiaTest` 16 (tiempo virtual); módulo 22 en verde.
- T11 hecha en código (2026-11-19): «Odontograma» (`DiagramaPieza.kt` con la geometría y el toque, `EstadoOdontograma`,
  `OdontogramaSeccion.kt` con `Canvas` y pulsación de 800 ms). `OdontogramaPantallaTest` 16; módulo 38 en verde.
- T12 hecha en código (2026-11-19): «Plan de Tratamiento» (`EstadoPlan` con `DatosPlan` falseable, tabla, calendario de la
  app, `ConfirmDialog`; fallos con los avisos de RF-58). `PlanTratamientoTest` 13; módulo 51 en verde.
- Cambio de requisitos del 2026-11-19 (usuario; spec, plan y tareas actualizados por el planner): tamaño como la web
  (RF-22), «Error al guardar» en la cabecera (RF-8c) y orden de avisos de Trabajo Realizado (RF-62c, para T13).
- T12b hecha en código (2026-11-19): `megasComoLaWeb` («10MB», «10.5MB», «11.44MB»); `ConsultaViewModel.falloLocal` +
  `avisarFalloLocal()` (lo apaga `avisarGuardadoLocal()`); chip «Error al guardar» en `ConsultaScreen`; alerta y
  odontograma lo llaman al fallar. `:core:data:jvmTest` 2776 y módulo 53 en verde.
- T13 hecha en código (2026-11-19): «Trabajo Realizado» (`avisosAlAgregarTrabajo` en core con el orden de RF-62c,
  `AvisosBreves.mostrarEnOrden`, `EstadoTrabajos` con `DatosTrabajos` falseable, saldo mostrado según RF-66/RF-67, tabla
  y baja con confirmación). `:core:data:jvmTest` 2779 y módulo 68 en verde.
- T14 hecha en código (2026-11-19): «Radiografías» (`EstadoRadiografias` con `DatosRadiografias` falseable, galería con
  miniaturas y vista completa, baja con confirmación) y `SelectorDeImagen` (web: el `<input>` de `features/hc`; Android:
  `OpenDocument` + `PickVisualMedia`; iOS y JVM sin selector por ahora). Nada pasa por `agregarArchivo` (RNF-2).
  Módulo 86 en verde. E4 completa.
- T15 hecha en código (2026-11-19): selector iOS (`UIDocumentPickerViewController` JPEG/PNG y `PHPickerViewController`
  pidiendo `public.jpeg`, que convierte la HEIC), sin dependencias; `nombreDeFotoComoJpeg`. Módulo 88 en verde; compila
  y enlaza el framework iOS del simulador. Falta probarlo en simulador/iPhone (no hay `xcodegen` en esta Mac).
- T16 hecha en código (2026-11-19): cámara (`OrigenImagen.CAMARA`): Android con `TakePicture` sobre el `FileProvider` que ya
  existía, iOS con `UIImagePickerController`; no aparece sin cámara (web, JVM, simulador). `NSCameraUsageDescription` ya
  estaba en el `Info.plist`. Sin dependencias ni cambios compartidos. Módulo 89 en verde. E5 completa.
- T17 parcial (2026-11-19): batería con `--rerun` en verde (`core:data` 2779, `core:ui` 17, `core:crecimiento` 6,
  `especialidades:clinica` 38, `especialidades:odontologia` 89; `composeApp` compila para wasmJs, Android, iOS simulador
  y iOS arm64). Falta la prueba manual del usuario: lista única en `specs/101-hc-odontologia-pantallas/tasks.md`, T17
  («Lista única de prueba manual», secciones 1 a 11); las listas de T8–T16 se reemplazaron por referencias a esa.

- Correcciones de la validación (2026-11-20, reviewer: CAMBIOS NECESARIOS; vuelta 1 de 2): C1, cabecera con «Guardado» /
  «Error al guardar» también en consultas en lectura de odontología (`EspecialidadDefinition.seccionesEditablesEnLectura`);
  C2, cada tarjeta vuelve a leer la base al desplegarse sin pisar lo pendiente (`Autoguardado.hayCambiosSinGuardar` y
  generación; en las listas, `Acciones` cuenta lo que está en curso). Módulo 109, `core:data` 2779 y clínica 38 en verde.
  Detalle en tasks.md, bajo T17.

- Cambio de requisitos del 2026-11-20 (usuario): editar filas del plan (solo texto) y del trabajo realizado (fecha, texto,
  debe, haber) con lápiz y diálogo (RF-56 a RF-56d, RF-69c a RF-69f, RF-76 a RF-78, DW-13; etapa E5b: T18 y T19).
- T18 hecha (2026-11-20): `ResultadoEdicion`, avisos, «sin cambios» y `aplicarEdicion…` en `ListasOdontologia.kt`; textos
  nuevos; `editarTextoPlan` y `editarTrabajoRealizado` en el repositorio (releen la fila y escriben solo lo editado, D13;
  `dirty = 0`). `core:data` 2794 en verde.
- T19 hecha en código (2026-11-20): lápiz y diálogos de edición en el plan y el trabajo realizado (`EstadoPlan` /
  `EstadoTrabajos` con `edicion` y `guardarEdicion` y sus cuatro resultados); el diálogo abierto cuenta como acción en
  curso en `Acciones` (la relectura no lo pisa). Módulo 126 en verde; `composeApp` compila para web, Android e iOS.
  E5b completa.

## Siguiente paso
- Reviewer: segunda vuelta de validación (C1, C2, la documentación y E5b).
- Usuario: pasar la lista única de T17, incluidos los pasos de edición 6.7 a 6.9 y 7.7 a 7.10 (MAMP, médicos y paciente de prueba; `xcodegen` para iOS) y anotar ✅/❌.
  Con todo ✅: marcar T17 y la spec 101 como implementada (specs/README.md) y seguir con la spec 102 (lectura).
  Si algo falla: `/sdd-change` o una tarea de corrección sobre la 101.

## Pruebas a mano pendientes (del usuario)
- Todas reunidas en la lista única de T17 (tasks.md, secciones 1 a 11): M1–M12 más lo que quedó a mano de T8 (adjuntos
  web en IndexedDB), T9 (la HC con sus cinco tarjetas), T10 (Alerta Médica), T11 (Odontograma, también en un teléfono),
  T12 (Plan), T12b (cabecera de las otras HC igual), T13 (Trabajo Realizado), T14 (Radiografías, también en Android),
  T15 (selector en iOS; hace falta `xcodegen`), T16 (cámara en un teléfono Android y un iPhone) y T19 (edición de filas:
  pasos 6.7 a 6.9 y 7.7 a 7.10).

## Decisiones pendientes del usuario
- Ninguna (las de estilo se cerraron el 2026-11-20; ver «Decisiones»).

## Para el PR (cambios compartidos)
- `core/data/src/wasmJsMain/.../files/ArchivoStore.wasmJs.kt` (Q1): en la web los adjuntos de TODAS las HC pasan de memoria
  de la pestaña a IndexedDB y sobreviven a la recarga. `guardar` ahora puede lanzar (cuota llena), como ya pasaba en
  Android/JVM con el disco; quienes llaman (`ConsultaViewModel.agregarArchivo`, `HcRepository.bytesDeArchivo`, `SyncEngine`)
  no se tocaron. Rutas `mem:` viejas: inexistentes, sin migración. También cambió el KDoc del `expect` (`ArchivoStore.kt`).
- `core/data/.../DataModule.kt`: una línea (`OdontologiaRepository`), T5.
- Alta del módulo (T9), una línea cada uno sin reordenar: `settings.gradle.kts` (`include`), `composeApp/build.gradle.kts`
  (`api(project(":especialidades:odontologia"))`), `composeApp/.../AppDi.kt` (import + `odontologiaContribution` al final).
- `features/hc/.../ConsultaViewModel.kt` (T9): método nuevo `avisarGuardadoLocal()` (solo enciende «Guardado»; no marca
  sucia ni sincroniza). T12b: estado `falloLocal` + método `avisarFalloLocal()`; `avisarGuardadoLocal()` lo apaga. Solo los
  llama odontología.
- `core/model/.../EspecialidadDefinition.kt` (C1, 2026-11-20): campo nuevo `seccionesEditablesEnLectura: Boolean = false`, al
  final (ninguna definición pasa más de cinco argumentos por posición). Solo odontología lo pone en `true`.
- `features/hc/.../ConsultaScreen.kt` (C1): el candado de la cabecera sale solo si la consulta está en lectura **y** la
  definición no declara `seccionesEditablesEnLectura`; si lo declara, se ve el indicador («En edición» / «Guardado» / «Error
  al guardar»). Para las demás HC la condición es la de antes (`soloLectura`), así que su cabecera no cambia.
- `features/hc/.../ConsultaScreen.kt` (T12b, RF-8c): el chip de la cabecera dice «Error al guardar» mientras `falloLocal`
  esté prendido (una línea para leerlo y la condición en el `StatusChip`). En las demás HC queda siempre apagado: la cabecera
  se ve igual que antes.
- Comando de tests nuevo: `./gradlew :especialidades:odontologia:jvmTest` (proponer sumarlo a la lista de AGENTS.md).
- Riesgo conocido, sin arreglar (reviewer, 2026-11-20): con IndexedDB, `ConsultaViewModel.agregarArchivo` (pediatría, HC
  general y demás) no captura la falla de cuota llena de `ArchivoStore.guardar`: el adjunto no se guarda y la pantalla no
  avisa nada (queda solo en la consola). Odontología no usa ese camino. Arreglarlo es un cambio aparte.

## Pendientes
- Specs 102 (lectura), 103 (escritura; incluye resolver las cabeceras de consulta dirty, Q4) y Deudores (cuando llegue el código de producción).

## Decisiones (y por qué)
- Todo en registro_clinico/archivo con dirty=0, sin paciente_extra (SyncEngine lo empuja) y sin migración (RNF-2, RNF-3).
- Lógica pura en core/data/odontologia; módulo especialidades/odontologia con secciones a medida.
- Q1: ArchivoStore web en IndexedDB dentro de esta rama. Q2: modal de secciones se deja. Q3: NSCameraUsageDescription en iOS aprobado.
- 2026-11-20 (usuario): color del tilde #2E7D32 y textos «Galería» y «Cámara» de «Radiografías» quedan así. C1: en
  odontología la cabecera muestra el indicador también en consultas en lectura (las otras HC, el candado). C2: releer al
  desplegar cada tarjeta, sin pisar lo pendiente.
- 2026-11-19 (usuario): «Tamaño actual» igual que la web (round de PHP sin ceros); RF-8c con «Error al guardar» en la
  cabecera (D12, cambio compartido mínimo); RF-62c: con texto y fecha vacíos, primero el aviso del texto.

## Entorno de esta PC
- Mac: ./gradlew devWeb → http://localhost:8080 (MAMP :8888). Sin credenciales acá.

## Trampas encontradas
- ArchivoStore web guardaba en memoria de la pestaña (se perdía al recargar); resuelto en T8 con IndexedDB.
- En core:data no está kotlinx-browser: la interop web va con `js()` (+ `@file:OptIn(ExperimentalWasmJsInterop::class)`).
- `--virtual-time-budget` de Chrome headless no espera IndexedDB: para probar JS suelto, leer el resultado por CDP (node, sin paquetes).
- `ConsultaScreen` no tiene «snackbar»: los avisos breves de odontología se dibujan debajo de la tarjeta de cada sección.
  Con un diálogo abierto (edición de filas) el aviso se dibuja también dentro del diálogo, que si no lo taparía.
- En una consulta cerrada la cabecera mostraba el candado, no el chip «Guardado» (RF-8 vs RF-6b); corregido en C1: con
  `seccionesEditablesEnLectura` la cabecera de odontología muestra el indicador también en lectura.
- El contenido de `SectionCard` solo está en la composición mientras la tarjeta está abierta: un `LaunchedEffect` adentro corre
  cada vez que se despliega (así se relee en C2).
- Filtro de tests de odontología en `core:data`: `'*Odontolog*'` no toma `OdontogramaTest`; usar
  `--tests '*Odontolog*' --tests '*Odontograma*' --tests '*Radiografias*' --tests '*AvisoDeGuardado*'` (7 clases, 119 tests).
- Para simular en un test una falla de escritura de la base sin tocar el código: un trigger de SQLite
  `BEFORE INSERT ON registro_clinico WHEN NEW.id = '<id>' BEGIN SELECT RAISE(ABORT, '…'); END` (el upsert es
  `INSERT OR REPLACE`), creado con `driver.execute(...).await()`.
- Para que Gradle recompile de verdad un módulo, `touch` no alcanza (mira el contenido): usar la tarea con `--rerun`.
- El selector de archivos de iOS de `features/hc` (IosPlatformHooks) nunca se conectó; odontología usa el suyo (T15).
- En Compose iOS, el controlador para presentar selectores sale de `LocalUIViewController` (subir por `presentedViewController`).
  Los delegados de UIKit son débiles: retenerlos (acá, en un objeto `remember`). El archivo de `loadFileRepresentation` es
  temporal: leerlo dentro del bloque y volver al hilo principal con `dispatch_async(dispatch_get_main_queue())`.
- `compileKotlinIos*` no prueba el enlace con los frameworks del sistema: correr `:composeApp:linkDebugFrameworkIosSimulatorArm64`
  (~5 min).
- paciente_extra sí pasa por SyncEngine (sync/push a turnos, 404 pero con datos).
- La web arma «Tamaño actual» con round($size/1024/1024, 2) de PHP, que no rellena con ceros («10MB», «10.5MB»): desde
  el 2026-11-19 la spec (RF-22) pide lo mismo (`megasComoLaWeb`).
- Los tests con `kotlinx-coroutines-test` (`advanceTimeBy`, `runCurrent`) dan warnings de opt-in (`ExperimentalCoroutinesApi`).
- `androidx.activity:activity-compose` llega transitivamente al classpath Android de `especialidades/odontologia`: los
  selectores de Android (`OpenDocument`, `PickVisualMedia`) no necesitan dependencia nueva.
- La cámara de Android con `TakePicture` no necesita el permiso `CAMERA` mientras la app no lo declare (si alguien lo
  agrega al manifest, pasa a exigirlo en tiempo de ejecución). `NSCameraUsageDescription` ya estaba en el `Info.plist`.
- En Kotlin, una lambda `{ … }` sola en la línea siguiente a una llamada se pega como argumento final: declararla en una variable.
