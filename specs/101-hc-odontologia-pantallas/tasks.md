# Tareas — Spec 101: HC de odontología, pantallas

Estado: aprobadas por el usuario (2026-11-19). Plan: [plan.md](plan.md) (Q1 a Q4 resueltas).

Cambio de requisitos del 2026-11-19 (spec RF-22, RF-8c y RF-62c nuevo): se agrega T12b y se ajusta T13.

Cambio de requisitos del 2026-11-20 (editar filas del plan y del trabajo realizado: RF-56 a RF-56d, RF-66, RF-69,
RF-69c a RF-69f, RF-76 a RF-78, DW-13): se agrega la etapa E5b (T18 y T19), antes del cierre T17, y se suman pasos a la
lista manual de T17.

Son 20 tareas, más de 10: se agrupan en siete etapas (E1 a E5, E5b y E6) en este mismo archivo, sin dividir la spec.
Orden: lógica → datos → persistencia web → interfaz → iOS y cámara → edición de filas → validación. Una tarea por vez, tests primero.
Comandos en Mac: `./gradlew` (en Windows, `.\gradlew`).

## E1 — Lógica pura (`core/data/.../odontologia`, commonTest)

- [x] **T1. Odontograma: piezas, disposición y gestos.** RF-31, RF-33, RF-34, RF-35, RF-36, RF-37, RF-39
  - Hecho cuando: `OdontogramaTest` cubre las 52 piezas y su orden por fila y mitad, el ciclo de colores, la pulsación
    larga (solo sin cruz, pone roja, no cambia el color), el toque en la cruz (roja→negra→sin), el centro tapado con
    cruz, el tilde, el casillero (2 primeros caracteres, tal cual) y el odontograma vacío en blanco; verde con
    `./gradlew :core:data:jvmTest --tests '*OdontogramaTest*'`.
  - Hecha (2026-11-19): `odontologia/Odontograma.kt` + `OdontogramaTest` (23 tests). Rojo primero (no compilaba: faltaban
    los símbolos); después 23/23 en verde y `:core:data:jvmTest` completo en verde (2683 tests, 0 fallas).
- [x] **T2. Odontograma: guardar y leer.** RF-30, RF-38, RF-39
  - Hecho cuando: el mismo test comprueba ida y vuelta a los campos del registro (piezas, tiempo estimado, plan), que
    solo se guardan las piezas con algo marcado y que un JSON vacío o ilegible se lee como odontograma en blanco; verde.
  - Hecha (2026-11-19): `aCampos()` / `odontogramaDesdeCampos()` en `Odontograma.kt` + 9 tests nuevos en `OdontogramaTest`.
    Rojo primero (no compilaba: faltaban los símbolos); después `OdontogramaTest` 32/32 y `:core:data:jvmTest` completo
    en verde (2692 tests, 0 fallas).
- [x] **T3. Listas: orden, saldos, montos y validaciones.** RF-51, RF-53, RF-54, RF-54b, RF-61, RF-62, RF-62b, RF-64, RF-66, RF-67
  - Hecho cuando: `ListasOdontologiaTest` cubre el orden del plan (fecha desc, a igual fecha más viejo primero), los
    saldos por fecha y orden de carga (fila con fecha anterior, 0/0, negativo, baja intermedia), saldo actual y saldo
    mientras se escribe (vacío = 0, todo borrado = 0), montos (decimales, negativos, 9 dígitos, texto pegado → queda el
    anterior), texto vacío o con espacios y fechas vacías; verde.
  - Hecha (2026-11-19): `odontologia/ListasOdontologia.kt` + `ListasOdontologiaTest` (21 tests). Rojo primero (no
    compilaba: faltaban los símbolos); después 21/21 y `:core:data:jvmTest` completo en verde (2713 tests, 0 fallas).
- [x] **T4. Radiografías, aviso de guardado y fechas.** RF-8b, RF-8c, RF-20, RF-21, RF-22, RF-22b, RF-75
  - Hecho cuando: `RadiografiasTest` cubre los tres mensajes exactos y su orden (extensión + tamaño → solo extensión),
    10 485 760 bytes aceptado y uno más rechazado con «Tamaño actual» con 2 decimales, HEIC rechazado, contenido falso
    rechazado, máximos 255/1000 y sin imagen; `AvisoDeGuardadoTest` (reloj falso) cubre un aviso por tanda, cambios a
    menos de 2 s, sin aviso sin cambios y sin aviso tras una falla; `TextosOdontologiaTest` cubre dd/mm/aaaa y
    dd/mm/aaaa hh:mm; verdes.
  - Hecha (2026-11-19): `odontologia/Radiografias.kt`, `AvisoDeGuardado.kt` y `TextosOdontologia.kt` + `RadiografiasTest`
    (14), `AvisoDeGuardadoTest` (9) y `TextosOdontologiaTest` (3). Rojo primero (no compilaba: faltaban los símbolos);
    después 26/26 y `:core:data:jvmTest` completo en verde (2739 tests, 0 fallas).

## E2 — Datos (`core/data`, jvmTest)

- [x] **T5. `OdontologiaRepository`: alerta y odontograma.** RF-6, RF-7, RF-12, RF-13, RF-38
  - Hecho cuando: `OdontologiaRepositoryTest` comprueba una sola fila por paciente para cada uno, la consulta de
    referencia (alerta: la última; odontograma: la primera), «sin elegir» no guarda un «NO», el texto de la descripción
    se conserva con «NO», último gana, lo ve otro médico del mismo paciente, nada `dirty`; y el repositorio queda
    registrado en `DataModule` (una línea); verde.
  - Hecha (2026-11-19): `repos/OdontologiaRepository.kt` (+ `AlertaMedica`) y `single { OdontologiaRepository(get(), get()) }`
    en `DataModule` (más su import). `OdontologiaRepositoryTest` (15, base SQLite real). Rojo primero (no compilaba);
    después 15/15, `:core:data:jvmTest` completo en verde (2754 tests, 0 fallas) y compilan `:core:data:compileKotlinWasmJs`
    y `:composeApp:compileKotlinWasmJs`.
- [x] **T6. `OdontologiaRepository`: plan, trabajo realizado y radiografías.** RF-23, RF-23b, RF-27, RF-52, RF-54, RF-55, RF-57, RF-63, RF-68, RF-71
  - Hecho cuando: el test cubre alta, cambio de fecha, completado y baja del plan; alta y baja del trabajo realizado
    (saldos recalculados al leer); alta de radiografía (registro + archivo enlazado, consulta de referencia) y su baja;
    un `ArchivoStore` que falla deja todo como estaba y devuelve el error; anular la consulta no borra nada; nada
    `dirty`; verde.
  - Hecha (2026-11-19): plan, trabajo realizado y radiografías (+ `Radiografia`) en `OdontologiaRepository`; 18 tests
    nuevos en `OdontologiaRepositoryTest` (33 en total; el store que falla es el de JVM con la carpeta apuntando a un
    archivo). Rojo primero (no compilaba); después 33/33, `:core:data:jvmTest` completo en verde (2772 tests, 0 fallas) y
    compila `:core:data:compileKotlinWasmJs`.
- [x] **T7. Prueba de que nada sale (RNF-2).** RNF-2
  - Hecho cuando: `OdontologiaSinEnvioTest` carga de todo en las cinco secciones y comprueba que `SyncAdapters.todos(db)`
    no devuelve cambios, que no hay filas `dirty` de odontología en `paciente_extra`, `registro_clinico` ni `archivo`, y
    que `HcApiSync.empujarTodo()` con un backend falso de pediatría que falla si lo llaman no envía nada; verde junto con
    todo `./gradlew :core:data:jvmTest`.
  - Hecha (2026-11-19): `OdontologiaSinEnvioTest` (3 tests, solo prueba; sin código nuevo). Sin rojo natural (verifica lo
    de T5/T6): se comprobó con una mutación temporal (`dirty = true` en el repositorio), que hizo fallar 2 de 3, y se
    restauró. Verde 3/3 y `:core:data:jvmTest` completo en verde (2775 tests, 0 fallas). E2 completa.

## E3 — Persistencia de imágenes en la web (Q1 aprobada: en esta rama)

- [x] **T8. `ArchivoStore` web en IndexedDB.** RF-7, RF-23b
  - Hecho cuando: en `./gradlew devWeb` una radiografía
    sigue en la galería tras recargar la pestaña, un adjunto de pediatría también, y una escritura rechazada por el
    navegador llega como excepción; `:composeApp:compileKotlinWasmJs` y `:core:data:jvmTest` en verde.
  - Hecha (2026-11-19), código y compilación: `ArchivoStore.wasmJs.kt` pasa de memoria a IndexedDB (base
    `salud360-adjuntos`, almacén `archivos`, claves `idb:<id>.<ext>`; `js()` + Base64 de la stdlib, sin dependencias);
    las rutas `mem:` viejas se leen como inexistentes (sin migración). Compilan `:core:data:compileKotlinWasmJs` y
    `:composeApp:compileKotlinWasmJs -Pentorno=dev`; `:core:data:jvmTest` en verde (2775, 0 fallas). El JS de las cuatro
    funciones, extraído tal cual del archivo, se probó en Chrome sin ventana con perfil temporal: ida y vuelta (256 B,
    3 MB y vacío), existe, borrar, leer lo inexistente = null, sigue después de cerrar y reabrir el navegador, y un
    `QuotaExceededError` simulado rechaza la promesa sin dejar nada. Falta la prueba a mano con la app (T17).
    La radiografía se prueba en T14 (todavía no hay pantalla).
  - Prueba a mano: en la lista única de T17, secciones 4 (cuota) y 9 (recarga y adjuntos de las otras HC).

## E4 — Módulo e interfaz (`especialidades/odontologia`)

- [x] **T9. Módulo, definición y alta.** RF-1, RF-2, RF-3, RF-5, RF-9, RF-70, RF-71, RF-72
  - Hecho cuando: existe el módulo con su definición y los cinco renderers (vacíos con el título), una línea en
    `settings.gradle.kts`, `composeApp/build.gradle.kts` y `AppDi.kt`, `avisarGuardadoLocal()` en `ConsultaViewModel`;
    `OdontologiaDefinicionTest` en verde con `./gradlew :especialidades:odontologia:jvmTest`, compila
    `:composeApp:compileKotlinWasmJs`, y en `devWeb` un médico con `odontologia` habilitada crea una consulta y ve la
    pestaña «Datos» y las cinco tarjetas cerradas en orden.
  - Hecha (2026-11-19), código y compilación: módulo `especialidades/odontologia` (`Odontologia.kt` con la definición y
    `odontologiaContribution`; cinco `*Seccion.kt` que dibujan solo la tarjeta cerrada con su título), una línea en
    `settings.gradle.kts`, `composeApp/build.gradle.kts` y `AppDi.kt` (más su import), y `avisarGuardadoLocal()` en
    `ConsultaViewModel`. `OdontologiaDefinicionTest` (6): rojo primero (no compilaba), después 6/6. Compilan
    `:composeApp:compileKotlinWasmJs` y `:composeApp:compileAndroidMain` con `-Pentorno=dev`; `:core:data:jvmTest`
    (`--rerun`) 2775 en verde y `:especialidades:clinica:jvmTest` 38 en verde.
  - Prueba a mano: en la lista única de T17, sección 1.
- [x] **T10. Estado de pantalla y «Alerta Médica».** RF-6b, RF-8, RF-8b, RF-8c, RF-10, RF-11, RF-12, RF-13, RF-14
  - Hecho cuando: en `devWeb` la alerta se autoguarda (chip «Guardado»), sale una sola vez «ALERTA MÉDICA GUARDADA» por
    tanda, el ícono rojo aparece con «SI» aun con la tarjeta cerrada, «NO» oculta sin borrar, y todo se edita igual
    desde una consulta cerrada; compila y `:core:data:jvmTest` sigue verde.
  - Hecha (2026-11-19), código y tests: `EstadoOdontologia.kt` (`Autoguardado` a 600 ms con `AvisoDeGuardado`,
    `AvisosBreves` de 3 s, `EstadoAlerta`, `AvisoBreveVista`) y `AlertaMedicaSeccion.kt` (radios SI/NO, descripción solo
    con SI, ícono rojo en el título visible con la tarjeta cerrada, aviso breve debajo de la tarjeta; guarda en el
    `viewModelScope` de la consulta). `EstadoOdontologiaTest` (16, tiempo virtual): rojo primero (no compilaba), después
    16/16; `:especialidades:odontologia:jvmTest` 22 en verde. Compilan `:composeApp:compileKotlinWasmJs` y
    `:composeApp:compileAndroidMain` con `-Pentorno=dev`. `core` no se tocó (`:core:data:jvmTest` sigue en 2775 verde).
  - Pendiente de decisión del usuario (RF-8c): el indicador de la cabecera solo tiene «Guardado» / «En edición»; ante una
    falla no pasa a «Guardado» y sale «ALERTA MÉDICA FALLO», pero no muestra un estado de error. Mostrarlo exige tocar
    `ConsultaScreen` (compartida); no se hizo sin aprobación.
  - Prueba a mano: en la lista única de T17, secciones 3 y 8.
- [x] **T11. «Odontograma».** RF-30, RF-31, RF-32, RF-33, RF-34, RF-35, RF-36, RF-37, RF-38, RF-39, RF-40, RF-41
  - Hecho cuando: en `devWeb` y en Android se ven las dos grillas con la disposición de la spec, cada gesto hace lo de
    T1 sobre la pieza tocada, el texto del casillero se ve tal cual, sale «Odontograma guardado correctamente» una vez
    por tanda, lo marcado sigue tras recargar y desde otra consulta, hay desplazamiento horizontal en un teléfono y no
    hay leyenda.
  - Hecha (2026-11-19), código y tests: `DiagramaPieza.kt` (geometría de la spec y qué zona se tocó: triángulos, centro
    de 3/10, trazos de 1/5 a 4/5 con 1/5 de grosor; qué hace un toque y una pulsación larga), `EstadoOdontograma` (en
    `EstadoOdontologia.kt`) y `OdontogramaSeccion.kt` (campos de arriba, dos grillas con desplazamiento horizontal,
    piezas de 44 dp, diagrama en `Canvas`, pulsación de 800 ms, casillero de 2 caracteres con tilde). 
    `OdontogramaPantallaTest` (16): rojo primero (no compilaba), después 16/16; `:especialidades:odontologia:jvmTest`
    38 en verde. Compilan (forzadas con `--rerun`) `:especialidades:odontologia` y `:composeApp` para wasmJs y Android con
    `-Pentorno=dev`. `core` no se tocó.
  - Ante una falla del guardado no hay aviso breve (la spec lo pide solo para la alerta) y la cabecera no pasa a
    «Guardado»: depende de la decisión pendiente de RF-8c.
  - Prueba a mano: en la lista única de T17, sección 5.
- [x] **T12. «Plan de Tratamiento».** RF-50, RF-51, RF-52, RF-53, RF-54, RF-54b, RF-55, RF-56, RF-57, RF-58, RF-75
  - Hecho cuando: en `devWeb` se agrega (con el aviso y la validación), la tabla respeta el orden también con la fila
    nueva, la fecha se cambia y reubica con «FECHA ACTUALIZADA», no se puede dejar vacía, la casilla avisa
    COMPLETADO/PENDIENTE, el texto no se edita, la baja pide confirmación y las fechas se ven dd/mm/aaaa.
  - Hecha (2026-11-19), código y tests: `EstadoPlan` + `DatosPlan`/`DatosPlanDelRepositorio` (en `EstadoOdontologia.kt`)
    y `PlanTratamientoSeccion.kt` (campo y «Agregar», tabla con desplazamiento horizontal, fecha con el calendario de la
    app, casilla, baja con `ConfirmDialog`). Los fallos usan los avisos de la web de RF-58 (la spec los define: no
    depende de la decisión de RF-8c). `PlanTratamientoTest` (13): rojo primero (no compilaba), después 13/13;
    `:especialidades:odontologia:jvmTest` 51 en verde. Compilan (forzadas con `--rerun`) `:especialidades:odontologia` y
    `:composeApp` para wasmJs y Android con `-Pentorno=dev`. `core` no se tocó.
  - Prueba a mano: en la lista única de T17, sección 6.
- [x] **T12b. Cambio del 2026-11-19: tamaño como la web y «Error al guardar».** RF-22, RF-8c
  - Sobre lo hecho en T4, T10 y T11. Toca archivos compartidos (`features/hc`: `ConsultaViewModel.kt` y
    `ConsultaScreen.kt`); se avisa en el PR.
  - Hecho cuando: `RadiografiasTest` comprueba «Tamaño actual: 10MB» con 10 485 761 bytes, «10.5MB» con 11 010 048 y
    «11.44MB» con 11 995 709 (sin ceros de relleno) y sigue en verde con `./gradlew :core:data:jvmTest`;
    `ConsultaViewModel` tiene `avisarFalloLocal()` (y `avisarGuardadoLocal()` apaga la falla), la cabecera muestra «Error
    al guardar» mientras dure; las secciones de alerta y odontograma lo llaman cuando falla su guardado; compilan
    `:especialidades:odontologia:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs`; y en `devWeb` una consulta de
    pediatría o de la HC general muestra la cabecera igual que antes.
  - Hecha (2026-11-19), código y tests: `megasConDosDecimales` pasa a `megasComoLaWeb` (redondeo a 2 decimales, la mitad
    hacia arriba, sin ceros de relleno ni punto sobrante). `ConsultaViewModel`: `falloLocal` + `avisarFalloLocal()`;
    `avisarGuardadoLocal()` lo apaga. `ConsultaScreen`: el chip dice «Error al guardar» mientras `falloLocal` esté
    prendido (solo donde ya estaba el chip; en una consulta en lectura sigue el candado: en odontología cambió con la corrección C1). `EstadoAlerta` y
    `EstadoOdontograma` reciben `alFallar` y las secciones le pasan `ctx.vm::avisarFalloLocal`.
    Rojo: `RadiografiasTest` 3 de 15 fallaron con el formato viejo («10.00MB», «15.00MB»); los tests de estado no
    compilaban sin `alFallar`. Verde: `RadiografiasTest` 15/15, `:core:data:jvmTest` 2776 (0 fallas),
    `:especialidades:odontologia:jvmTest` 53 (0 fallas). Compilan (forzadas con `--rerun`) `:features:hc:compileKotlinJvm`,
    `:especialidades:odontologia:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs` y `:composeApp:compileAndroidMain`
    con `-Pentorno=dev`.
  - Prueba a mano: en la lista única de T17, sección 1 (cabecera).
- [x] **T13. «Trabajo Realizado».** RF-60, RF-61, RF-62, RF-62b, RF-62c, RF-63, RF-64, RF-65, RF-66, RF-67, RF-68, RF-69, RF-69b, RF-75
  - Hecho cuando: `ListasOdontologiaTest` comprueba que con texto y fecha vacíos los avisos salen en el orden de RF-62c
    (primero el del texto, después el de la fecha) y sigue en verde; en `devWeb` el alta valida texto y fecha en ese
    orden, los montos rechazan lo inválido, «Saldo» muestra el saldo
    actual al abrir/agregar/eliminar y debe − haber mientras se escribe, una fila con fecha anterior recalcula las
    siguientes, la baja pide confirmación y recalcula, y los montos se ven enteros sin separador.
  - Hecha (2026-11-19), código y tests: `avisosAlAgregarTrabajo(texto, fecha)` en `ListasOdontologia.kt` (core);
    `AvisosBreves.mostrarEnOrden` (los dos avisos de RF-62c, uno después del otro), `DatosTrabajos` /
    `DatosTrabajosDelRepositorio` y `EstadoTrabajos` (en `EstadoOdontologia.kt`; la captura de errores pasó a una función
    común con `EstadoPlan`) y `TrabajoRealizadoSeccion.kt`. Rojo primero (no compilaban `ListasOdontologiaTest` ni
    `TrabajoRealizadoTest`); después `ListasOdontologiaTest` 24/24 (+3), `TrabajoRealizadoTest` 15/15,
    `:especialidades:odontologia:jvmTest` 68 y `:core:data:jvmTest` 2779 en verde. Compilan (con `--rerun`)
    `:especialidades:odontologia` (JVM y wasmJs) y `:composeApp` para wasmJs y Android con `-Pentorno=dev`.
  - Prueba a mano: en la lista única de T17, sección 7.
- [x] **T14. «Radiografías» en web y Android.** RF-20, RF-21, RF-22, RF-23, RF-23b, RF-24, RF-25, RF-26, RF-27, RF-28
  - Hecho cuando: en `devWeb` y Android se sube una JPG/PNG (archivos; en Android también galería) con título y
    descripción, se rechazan HEIC, PDF renombrado y una de más de 10 MB con el mensaje exacto, la galería va de la más
    nueva a la más vieja con fecha y hora, se ve en grande, la baja pide confirmación, y el estado vacío muestra su
    texto.
  - Hecha (2026-11-19), código y tests: `DatosRadiografias` / `DatosRadiografiasDelRepositorio`, `EstadoRadiografias` y
    `tituloParaVer` (en `EstadoOdontologia.kt`); `SelectorDeImagen.kt` (`expect` + `nombreConExtension`) con `actual`
    web (el `<input type=file>` de `features/hc`, solo JPG/PNG), Android (`OpenDocument` y `PickVisualMedia`; la
    `activity-compose` ya estaba en el classpath del módulo, sin dependencias nuevas), iOS (sin selector hasta T15) y JVM
    (sin selector); `RadiografiasSeccion.kt`. Guarda solo con `OdontologiaRepository` (sin `agregarArchivo` ni
    sincronización: RNF-2). `RadiografiasPantallaTest` (15) y `SelectorDeImagenTest` (3): rojo primero (no compilaban),
    después en verde; `:especialidades:odontologia:jvmTest` 86. Compilan (con `--rerun`) `:especialidades:odontologia`
    para wasmJs, Android e iOS (simulador arm64) y `:composeApp` para wasmJs y Android con `-Pentorno=dev`. `core` no se tocó.
  - Prueba a mano: en la lista única de T17, secciones 4, 9 y 10.

## E5 — iOS y cámara

- [x] **T15. Selector de imágenes en iOS.** RF-22b, RF-28
  - Hecho cuando: en el simulador de iOS (Mac) se elige una imagen desde Archivos y desde Fotos; una foto HEIC de Fotos
    llega como JPG y se acepta; `:composeApp` compila para iOS.
  - Hecha (2026-11-19), código y compilación: `SelectorDeImagen.ios.kt` con `UIDocumentPickerViewController`
    (`forOpeningContentTypes` JPEG/PNG, como copia) y `PHPickerViewController` (imágenes, una; `loadFileRepresentation`
    de `public.jpeg`, que entrega la HEIC convertida), presentados sobre el controlador de arriba (`LocalUIViewController`);
    frameworks del sistema desde Kotlin/Native (UIKit, PhotosUI, UniformTypeIdentifiers), sin dependencias nuevas.
    `nombreDeFotoComoJpeg` (común) da el nombre `.jpg` de la foto. `SelectorDeImagenTest` +2 (5): rojo primero (no
    compilaba), después verde; `:especialidades:odontologia:jvmTest` 88. Compilan con `--rerun`
    `:especialidades:odontologia:compileKotlinIosSimulatorArm64`, `:composeApp:compileKotlinIosSimulatorArm64` y web y
    Android de los dos módulos; enlaza `:composeApp:linkDebugFrameworkIosSimulatorArm64`.
  - Prueba a mano: en la lista única de T17, sección 4 (iOS).
- [x] **T16. Cámara en Android e iOS.** RF-29
  - Hecho cuando: `NSCameraUsageDescription` está en el `Info.plist` de iOS, en un teléfono Android y en un iPhone se
    saca una foto desde «Radiografías» y queda en la galería, y sin cámara (web, JVM o simulador) la opción no aparece.
  - Hecha (2026-11-19), código y compilación: `NSCameraUsageDescription` **ya estaba** en `iosApp/iosApp/Info.plist` y en
    `iosApp/project.yml` («Salud 360 toma fotos de estudios para la historia clínica.»): no se tocó. `OrigenImagen.CAMARA`
    y `nombreDeFotoDeCamara` (común, `foto_aaaammdd_hhmmss.jpg`). Android: `TakePicture` con la app de cámara del sistema,
    sobre el `FileProvider` que ya existía (`cache/compartidos/`, el temporal se borra al leerlo); sin permiso `CAMERA` ni
    cambios en `androidApp` (manifest y `file_paths.xml` igual); sin cámara (`FEATURE_CAMERA_ANY`) no aparece. iOS:
    `UIImagePickerController` (cámara, JPEG 0,9); en el simulador no aparece. Web y JVM: sin cámara. «Radiografías»
    muestra «Cámara» solo si hay (botones en `FlowRow`). Sin dependencias nuevas. `SelectorDeImagenTest` +1 (6): rojo
    primero (no compilaba), después verde; `:especialidades:odontologia:jvmTest` 89. Compilan con `--rerun` los dos
    módulos para JVM, wasmJs, Android e iOS (simulador arm64); enlaza `:composeApp:linkDebugFrameworkIosSimulatorArm64`.
  - Prueba a mano: en la lista única de T17, sección 4 (cámara).

## E5b — Edición de filas (cambio del 2026-11-20)

- [x] **T18. Edición: lógica pura y repositorio (`core/data`).** RF-56b, RF-56c, RF-56d, RF-69d, RF-69e, RF-69f, RF-76, RF-77, RF-78, RNF-2
  - Hecho cuando: primero en rojo y después en verde con
    `./gradlew :core:data:jvmTest --tests '*Odontolog*' --tests '*Odontograma*' --tests '*Radiografias*' --tests '*AvisoDeGuardado*'`:
    - `ListasOdontologiaTest`: avisos de edición (texto vacío o con espacios; texto y fecha vacíos en el orden de
      RF-62c), «sin cambios» (incluidos montos «0»/vacío y «007»/«7»), la fila editada conserva orden de carga, consulta y
      completado, y una fecha nueva la reubica con los saldos recalculados (fila del medio, fecha anterior, misma fecha).
    - `OdontologiaRepositoryTest`: `editarTextoPlan` no toca fecha, completado ni consulta; `editarTrabajoRealizado`
      guarda fecha, texto, debe y haber y conserva consulta y orden de carga; sin cambios no escribe; una fila borrada da
      «ya no existe» y no se recrea; una fecha o un completado escritos por otra pestaña entre medio se respetan; una
      falla de escritura deja la fila igual.
    - `OdontologiaSinEnvioTest`: con ediciones, sigue sin filas `dirty` ni cambios en `SyncAdapters.todos(db)`.
    - Los textos nuevos están en `TextosOdontologia`; todo `:core:data:jvmTest` sigue en verde.
  - Hecha (2026-11-20): en `ListasOdontologia.kt`, `ResultadoEdicion` (ACTUALIZADO / SIN_CAMBIOS / YA_NO_EXISTE; una falla
    de escritura llega como excepción), `avisosAlEditarPlan`, `avisosAlEditarTrabajo` (= la regla del alta), `planSinCambios`,
    `trabajoSinCambios` (montos como números) y `aplicarEdicionPlan` / `aplicarEdicionTrabajo`; los 8 textos nuevos en
    `TextosOdontologia`; en `OdontologiaRepository`, `editarTextoPlan(id, texto)` y
    `editarTrabajoRealizado(id, fecha, texto, debe, haber)`, que releen la fila activa y escriben solo los campos editados
    (D13), con `dirty = 0`. Tests: `ListasOdontologiaTest` +7 (31), `TextosOdontologiaTest` +1 (4),
    `OdontologiaRepositoryTest` +7 (40; la falla de escritura se simula con un trigger de SQLite que aborta la escritura de
    esa fila) y `OdontologiaSinEnvioTest` con ediciones en la carga (sigue en 3, con una comprobación de que se editó).
    Rojo primero: `compileTestKotlinJvm` no compilaba (63 errores). Verde: el filtro de la tarea, 7 clases y 134 tests, 0
    fallas; `:core:data:jvmTest --rerun` 2794 (0 fallas, 0 errores, 0 salteados); compila
    `:core:data:compileKotlinWasmJs`. Dos mutaciones temporales (el plan escribe sin cambios; el trabajo recrea una fila
    dada de baja) hicieron fallar 1 test cada una, y se restauró.
- [x] **T19. Edición: pantallas (`especialidades/odontologia`).** RF-56, RF-56b, RF-56c, RF-56d, RF-66, RF-69c, RF-69d, RF-69e, RF-69f, RF-76, RF-77, RF-78
  - Hecho cuando: `PlanTratamientoTest` y `TrabajoRealizadoTest` (primero en rojo) cubren abrir el diálogo con los
    valores actuales, cancelar sin cambios, cada resultado de «Guardar» (actualizado, sin cambios, ya no existe, error)
    con su aviso y el diálogo abierto o cerrado según la spec, la relectura con el diálogo abierto que no lo pisa y el
    «Saldo» tras editar; verdes con `./gradlew :especialidades:odontologia:jvmTest`; compilan
    `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`;
    y en `devWeb` el lápiz aparece junto al tacho de cada fila en las dos tablas y la edición se comporta como en los
    pasos nuevos 6.7 a 6.9 y 7.7 a 7.10 de la lista de T17.
  - Hecha en código (2026-11-20): `DatosPlan.editarTexto` y `DatosTrabajos.editar` (con sus adaptadores al repositorio);
    `EstadoPlan` y `EstadoTrabajos` con `edicion` (`EdicionPlan` / `EdicionTrabajo`: la fila al abrir y lo que se escribe),
    `guardandoEdicion`, `abrirEdicion`, `escribir…Edicion`, `cancelarEdicion` y `guardarEdicion` (validación de T18; los
    cuatro resultados: actualizado → cierra, aplica y avisa «TRABAJO ACTUALIZADO»; sin cambios → cierra sin aviso; ya no
    existe → cierra, quita la fila y avisa «EL TRABAJO YA NO EXISTE»; error → deja el diálogo abierto con lo escrito y avisa
    «ERROR AL ACTUALIZAR TRABAJO»); en el trabajo realizado, «Saldo» pasa al saldo actual salvo que se escriban montos en el
    alta. `Acciones.empezarEdicion` / `terminarEdicion`: el diálogo abierto cuenta como acción en curso, así la relectura
    al desplegar no se aplica mientras está abierto (RF-78, C2). En pantalla: lápiz («Editar») junto al tacho en las dos
    tablas (columna «Acción» de 112 dp) y diálogos `AlertDialog` con «Guardar» (deshabilitado mientras guarda) y
    «Cancelar»; el aviso breve se ve también dentro del diálogo. `PlanTratamientoTest` +8 (24) y `TrabajoRealizadoTest` +9
    (27): rojo primero (`compileTestKotlinJvm`, 87 errores), después `:especialidades:odontologia:jvmTest --rerun` 126 en
    verde (0 fallas, 0 errores, 0 salteados). Una mutación temporal (el diálogo abierto no cuenta como acción en curso) hizo
    fallar los 2 tests de relectura, y se restauró. Compilan con `-Pentorno=dev --rerun` `:composeApp:compileKotlinWasmJs`,
    `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`. Falta la prueba a mano en `devWeb`
    (pasos 6.7 a 6.9 y 7.7 a 7.10 de la lista de T17).

## E6 — Validación

- [ ] **T17. Prueba manual y cierre (parcial: falta prueba manual del usuario; se cierra después de T18 y T19).** RF-2, RF-4, RF-6, RF-6b, RF-9, RF-70, RF-71, RF-72, RNF-1, RNF-2, RNF-6 (y, a mano, la edición de E5b)
  - Estado: **parcial: falta prueba manual del usuario** (2026-11-19). Hecho: batería automática y la lista única de abajo.
  - **Corrección C1 (2026-11-20, validación del reviewer; RF-6b, RF-8, RF-8c): cabecera en consultas en lectura.** Antes, en
    una consulta anterior o cerrada la cabecera mostraba el candado, así que en odontología (que se edita y autoguarda igual
    desde ahí) no se veían «Guardado» ni «Error al guardar», y una falla del odontograma quedaba invisible. Ahora
    `EspecialidadDefinition` (`core/model`) tiene `seccionesEditablesEnLectura` (al final, `false` por defecto); solo
    odontología lo pone en `true`, y `ConsultaScreen` muestra el candado solo si la consulta está en lectura **y** la definición
    no lo declara. Las demás HC no cambian. `OdontologiaDefinicionTest` +1: rojo primero (no compilaba), después verde.
  - **Corrección C2 (2026-11-20, validación del reviewer; RF-6, casos límite «dos pestañas»): releer al desplegar.** Antes cada
    sección leía la base una sola vez. Ahora cada tarjeta vuelve a leer **cada vez que se despliega** (`LaunchedEffect` dentro
    del contenido de la tarjeta; la alerta lee además al abrir, por el ícono del título). Lo leído reemplaza lo mostrado salvo
    que haya algo pendiente: en alerta y odontograma, cambios sin guardar (desde el cambio hasta que se guarda ese último valor;
    tras una falla siguen pendientes; `Autoguardado.hayCambiosSinGuardar`); en las listas, un alta, cambio o baja en curso o una
    baja esperando confirmación. Los campos a medio escribir (texto del plan; fecha, texto y montos del trabajo realizado;
    título, descripción e imagen de la radiografía) nunca se tocan; en «Trabajo Realizado», «Saldo» pasa al saldo actual solo
    si no se están escribiendo montos. Una lectura que empezó antes de un cambio, un guardado o una acción se descarta
    (generación), para no traer lo viejo. 19 tests nuevos (`EstadoOdontologiaTest` +9: 3 del autoguardado y 6 de la alerta;
    `OdontogramaPantallaTest` +2, `PlanTratamientoTest` +3, `TrabajoRealizadoTest` +3, `RadiografiasPantallaTest` +2; con el de
    C1, el módulo pasa de 89 a 109): rojo primero (no compilaba), después verde; dos mutaciones temporales (sin generación en la alerta; listas sin
    control de acciones en curso) hicieron fallar 1 y 3 tests, y se restauró.
  - **Decisiones cerradas por el usuario (2026-11-20):** color del tilde #2E7D32 y textos «Galería» y «Cámara» quedan así.
  - Verificación de C1/C2 (todo con `--rerun`; compilaciones con `-Pentorno=dev`): `:especialidades:odontologia:jvmTest` 109,
    `:core:data:jvmTest` 2779, `:especialidades:clinica:jvmTest` 38 (0 fallas, 0 errores, 0 salteados); compilan
    `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y
    `:composeApp:compileKotlinIosSimulatorArm64`.
  - Hecho cuando: el usuario (o el reviewer, con `devWeb` y un teléfono) pasó M1 a M12 y quedó anotado el resultado:
    - M1: la secretaria no ve la HC de odontología; M2: un médico sin licencia de odontología la usa igual.
    - M3: «Datos» muestra DNI, nombre, apellido, nacimiento, edad, mail, localidad, domicilio, teléfono, obra social,
      afiliado y plan (si falta algo, se para y se pregunta).
    - M4: nueva consulta / continuar la en curso; M5: cerrar y anular (anular no borra datos); M6: una consulta cerrada
      muestra el estado actual de las cinco secciones y las deja editar.
    - M7: dos médicos con odontología ven los mismos datos del paciente; M8: dos pestañas, gana lo último al reabrir.
    - M9: todo sigue tras cerrar y reabrir la app y tras recargar la web, sin conexión.
    - M10: con las herramientas de red del navegador, ningún pedido lleva datos de odontología durante la carga y los
      2 minutos siguientes (RNF-2).
    - M11: web, Android e iOS se ven y se comportan igual (RNF-1); M12: textos en español con el estilo de la app.
    - `./gradlew :core:data:jvmTest` y `:especialidades:odontologia:jvmTest` en verde.
  - Batería automática (2026-11-19, todo con `--rerun`, `-Pentorno=dev` en las compilaciones), en verde:
    `:core:data:jvmTest` 2779, `:core:ui:jvmTest` 17, `:core:crecimiento:jvmTest` 6, `:especialidades:clinica:jvmTest` 38,
    `:especialidades:odontologia:jvmTest` 89 (0 fallas, 0 errores, 0 salteados en todos); compilan
    `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain`, `:composeApp:compileKotlinIosSimulatorArm64` y
    `:composeApp:compileKotlinIosArm64` (y `:composeApp:linkDebugFrameworkIosSimulatorArm64` enlazó en T16).

### Lista única de prueba manual (para el usuario)

Reúne M1–M12, todo lo que quedó a mano en T8–T16 y la edición de filas de T19 (pasos 6.7 a 6.9 y 7.7 a 7.10). Cada paso dice de dónde viene (M#/T#); anotar ✅/❌ y, si falla, qué se vio.

**Preparación** (nunca contra producción; nada de esto va al repo)
- `./gradlew devWeb` con el MAMP local (`:8888`) → http://localhost:8080. Para Android, `./gradlew devAndroid` (teléfono
  físico: `-PdevHost=<ip de la Mac>`). Para iOS hace falta `xcodegen` (`brew install xcodegen`, `cd iosApp && xcodegen`),
  abrir `iosApp` en Xcode y correr en el simulador y, para la cámara, en un iPhone.
- Datos de prueba inventados en el entorno local: un **Médico A** y un **Médico B** con `odontologia` entre sus historias
  clínicas en turnos (habilitarla como administrador si hace falta), un **Médico C** con `odontologia` y sin licencia de
  odontología, una **secretaria** de prueba, y un **paciente de prueba** (p. ej. «Paciente Prueba», DNI 99000999) con
  todos los datos de la ficha cargados. Además, un paciente de prueba con una consulta de **pediatría** o de la **HC
  general** abierta (sección 9 y cabecera).
- Imágenes de prueba: una JPG y una PNG chicas; una JPG de más de 10 MB; una foto HEIC (`.heic`); un PDF renombrado a
  `.jpg`; una de ~2 MB para la cuota.

**1. Acceso, consulta y cabecera**
1. [M1] Entrar como la secretaria y abrir el paciente de prueba: no aparece la HC de odontología.
2. [M2] Entrar como el Médico C (sin licencia de odontología): abre y usa la HC igual.
3. [M4, T9] Médico A → paciente de prueba → Odontología → «Nueva consulta»: un solo tipo «Consulta», pestaña «Datos» y
   debajo «Alerta Médica», «Radiografías», «Odontograma», «Plan de Tratamiento» y «Trabajo Realizado», en ese orden y
   **cerradas**; se abren y cierran tocando el título. Volver a entrar: ofrece continuar la consulta en curso.
4. [T12b] La cabecera dice «En edición» y pasa a «Guardado» al guardar la alerta o el odontograma. En una consulta en curso
   de pediatría o de la HC general la cabecera se ve igual que antes («En edición» → «Guardado», nunca «Error al
   guardar»). (El «Error al guardar» de odontología lo cubren los tests: forzar una falla real a mano no es práctico.)
5. [M5] Cerrar la consulta; abrir otra y anularla: lo cargado en las cinco secciones sigue (anular no borra nada).

**2. Datos del paciente**
1. [M3] La pestaña «Datos» muestra DNI, nombre, apellido, fecha de nacimiento, edad, mail, localidad, domicilio,
   teléfono, obra social, número de afiliado y plan. Si falta alguno: **parar y avisar** (tocaría una pantalla compartida).

**3. Alerta Médica**
1. [T10] Cerrada al abrir y sin nada elegido en «Alerta:» (SI / NO).
2. [T10] Elegir «SI»: aparece «Descripción de la alerta» (ayuda «Ingrese los detalles de la alerta médica...») y un ícono
   rojo junto al título; cerrar la tarjeta: el ícono sigue a la vista.
3. [T10] Escribir varias palabras seguidas: «Guardado» en la cabecera y, 2 s después de dejar de escribir, **una sola vez**
   «ALERTA MÉDICA GUARDADA» debajo de la tarjeta, que desaparece sola.
4. [T10] Elegir «NO»: se ocultan la descripción y el ícono; volver a «SI»: el texto sigue. Abrir y cerrar la tarjeta sin
   tocar nada no da aviso.
5. [RF-14] La alerta no aparece en el encabezado del paciente ni en la lista de pacientes.

**4. Radiografías**
1. [T14] Cerrada al abrir; «Subir Nueva Radiografía» con «Título (opcional)» (ayuda «Ej: Radiografía Panorámica»),
   «Descripción (opcional)» (ayuda «Descripción de la radiografía»), «Seleccionar Imagen», «Formatos permitidos: JPG,
   JPEG, PNG. Tamaño máximo: 10MB» y «Subir Radiografía». Sin radiografías: «No hay radiografías cargadas para este
   paciente.».
2. [T14] «Subir Radiografía» sin imagen: «Por favor seleccione una imagen».
3. [T14] Rechazos (en la web, para elegirlas, «Todos los archivos» en el diálogo): la HEIC → «Error: El archivo debe ser
   JPG, JPEG o PNG. Extensión recibida: heic»; el PDF renombrado → «Error: El archivo no es una imagen válida»; la de más
   de 10 MB → «Error: La imagen no puede ser mayor a 10MB. Tamaño actual: …MB» (como la web: «10.5MB», «11MB», sin ceros
   de relleno).
4. [T14] Subir la JPG con título y descripción: «Radiografía subida correctamente», se vacían los campos y la imagen, y
   aparece **arriba** con miniatura, título, descripción y fecha y hora dd/mm/aaaa hh:mm. Subir la PNG sin título.
5. [T14] Tocar una miniatura: se ve en grande con su título (o «Radiografía» si no tiene) y su descripción; «Cerrar».
6. [T14] Eliminar: «¿Está seguro de eliminar esta radiografía?»; Cancelar no cambia nada; Aceptar la quita con
   «Radiografía eliminada».
7. [T8, T14] Web, cuota llena: DevTools → Application → Storage → «Simulate custom storage quota» en 1 MB; subir la de
   ~2 MB: «Error: No se pudo guardar la radiografía en el dispositivo», no se agrega y quedan título, descripción e
   imagen. Quitar la cuota simulada.
8. [T14] Android: también aparece «Galería»; elegir una foto desde ahí y subirla.
9. [T15] iOS (simulador o iPhone): aparecen «Seleccionar Imagen» (Archivos, solo JPG/PNG) y «Galería» (Fotos); una foto
   HEIC desde «Galería» llega como `….jpg`, se acepta y se sube; cancelar cualquiera de los dos no cambia nada.
10. [T16] Teléfono Android y iPhone: aparece «Cámara»; sacar una foto → queda elegida como `foto_….jpg` y se sube; la
    primera vez el iPhone pide permiso con «Salud 360 toma fotos de estudios para la historia clínica.». Cancelar la
    cámara no cambia nada. En la web y en el simulador de iOS **no** aparece «Cámara».

**5. Odontograma**
1. [T11] Cerrado al abrir; arriba «Tiempo estimado» (ayuda «12 meses») y «Plan Tratamiento» (ayuda «Describa el plan de
   tratamiento»); sin leyenda de colores.
2. [T11] Adultos: arriba 18…11 | 21…28 y abajo 48…41 | 31…38; niños: 55…51 | 61…65 y 85…81 | 71…75, con espacio entre
   mitades. Arriba casillero, número y diagrama; abajo, diagrama, número y casillero.
3. [T11] Tocar cada triángulo y el centro: blanco → azul → rojo → blanco, solo esa cara y esa pieza.
4. [T11] Mantener el centro ~1 s sin cruz: cruz roja y el centro no cambia de color; un toque corto en el centro sí lo
   cambia.
5. [T11] Con cruz: tocar sobre los trazos → negra → sin cruz; los triángulos fuera de los trazos siguen cambiando; el
   centro no responde.
6. [T11] Tocar el número: tilde verde en su casillero (otra vez lo apaga). Escribir «aBc» en un casillero: queda «aB».
7. [T11] Al dejar de tocar: «Guardado» y, 2 s después, una sola vez «Odontograma guardado correctamente».
8. [T11] En un teléfono el odontograma se desplaza a lo ancho sin superponer piezas, y desplazarlo no marca caras.

**6. Plan de Tratamiento**
1. [T12] Cerrado al abrir; «Trabajo a realizar» (ayuda «Describa el trabajo a realizar») y «Agregar»; tabla con «Fecha»,
   «Trabajo a realizar», «Completado» y «Acción».
2. [T12] «Agregar» vacío o con espacios: «Debe ingresar el trabajo a realizar» y no agrega.
3. [T12] Agregar uno: fila con la fecha de hoy (dd/mm/aaaa) sin completar, campo vacío, «TRABAJO AGREGADO». Con una fila de
   fecha futura, la nueva queda debajo de ella (no al final).
4. [T12] Tocar la fecha de una fila → calendario → otra fecha: se reubica y sale «FECHA ACTUALIZADA». Borrar la fecha en el
   calendario: queda la anterior, sin aviso.
5. [T12] Casilla: «TRABAJO MARCADO COMO COMPLETADO» / «TRABAJO MARCADO COMO PENDIENTE». El texto no se edita en la
   fila (se edita con el lápiz, pasos 7 a 9).
6. [T12] Eliminar: «¿Está seguro de eliminar este trabajo?»; Cancelar no cambia nada; Aceptar la quita con «TRABAJO
   ELIMINADO».
7. [T19, RF-56] Junto al tacho de cada fila hay un lápiz («Editar»); tocarlo abre «Editar trabajo a realizar» con el texto
   actual, «Guardar» y «Cancelar». Cambiar el texto y «Cancelar»: la fila no cambia. Cambiar el texto y «Guardar»: el
   texto nuevo aparece, la fecha, «Completado» y el lugar de la fila no cambian, y sale «TRABAJO ACTUALIZADO».
8. [T19, RF-56b, RF-76] En el diálogo, borrar el texto (o dejar solo espacios) y «Guardar»: «Debe ingresar el trabajo a
   realizar» y el diálogo sigue abierto. Abrir el diálogo y «Guardar» sin cambiar nada: se cierra sin aviso.
9. [T19, RF-77, RF-78] Con dos pestañas: en B abrir el diálogo de un trabajo; en A eliminarlo; en B «Guardar»: «EL TRABAJO
   YA NO EXISTE», se cierra el diálogo y la fila desaparece. Con el diálogo abierto en B, cambiar en A la fecha o la
   casilla de esa fila y guardar en B: queda el texto de B con la fecha y la casilla de A. Plegar y desplegar la sección
   con el diálogo abierto no cambia lo escrito.

**7. Trabajo Realizado**
1. [T13] Cerrado al abrir; «Fecha» con hoy, «Trabajo Realizado» (ayuda «Describa el trabajo realizado»), «Debe»,
   «Haber», «Saldo» (no editable; saldo actual o 0) y «Agregar»; tabla con Fecha, Trabajo Realizado, Debe, Haber, Saldo y
   Acción.
2. [T13] Borrar la fecha y «Agregar» sin texto: «Debe ingresar el trabajo realizado» y después «Debe ingresar la fecha»;
   no agrega. Con texto y sin fecha: solo «Debe ingresar la fecha».
3. [T13] En «Debe»/«Haber», escribir o pegar «12.5», «-3», «123456789» o «abc»: el campo no cambia. «Saldo» muestra
   debe − haber mientras se escribe; si se borran los dos, 0.
4. [T13] Agregar: «TRABAJO AGREGADO», se vacían texto, debe y haber (la fecha queda) y «Saldo» muestra el saldo actual.
   Agregar otra con una fecha anterior: se ubica por fecha y los saldos siguientes cambian. Con debe y haber vacíos
   también se agrega (repite el saldo anterior). Un haber grande deja saldo negativo con «-».
5. [T13] Eliminar: «¿Está seguro de eliminar este trabajo?»; Cancelar no cambia nada; Aceptar la quita, recalcula los
   saldos, «Saldo» muestra el actual y sale «TRABAJO ELIMINADO». (Las filas se editan con el lápiz: pasos 7 a 10.)
6. [T13] Montos enteros sin separador de miles (p. ej. 12500); fechas dd/mm/aaaa.
7. [T19, RF-69c, RF-69e] Junto al tacho de cada fila hay un lápiz; tocarlo abre «Editar trabajo realizado» con «Fecha»,
   «Trabajo Realizado», «Debe» y «Haber» con los valores de la fila. «Cancelar» no cambia nada. Cambiar el haber de una
   fila del medio y «Guardar»: «TRABAJO ACTUALIZADO», cambian su saldo y los de las filas siguientes, y «Saldo» muestra el
   saldo actual.
8. [T19, RF-69e] Cambiar la fecha de una fila a una anterior a otras y «Guardar»: la fila se mueve a su lugar por fecha y
   los saldos se recalculan desde ahí.
9. [T19, RF-69d, RF-76] En el diálogo: borrar texto y fecha y «Guardar» → «Debe ingresar el trabajo realizado» y después
   «Debe ingresar la fecha», el diálogo sigue abierto; en «Debe»/«Haber», «12.5», «-3», «123456789» o «abc» no cambian el
   campo. Abrir y «Guardar» sin cambios (o cambiar un «0» por vacío): se cierra sin aviso.
10. [T19, RF-77, RF-78] Con dos pestañas: en B abrir el diálogo de una fila; en A eliminarla; en B «Guardar»: «EL TRABAJO
    YA NO EXISTE», se cierra el diálogo, la fila desaparece y los saldos se recalculan. Plegar y desplegar la sección con
    el diálogo abierto no cambia lo escrito.

**8. Consultas anteriores, otros médicos y pestañas**
1. [M6, T10, C1] Abrir la consulta cerrada del paso 1.5 desde las consultas anteriores: las cinco secciones muestran el
   estado actual del paciente y se editan igual, y la cabecera **no** muestra el candado sino el indicador («En edición» →
   «Guardado» al guardar la alerta o el odontograma; «Error al guardar» si fallara). En una consulta cerrada de pediatría o
   de la HC general la cabecera sigue con el candado y su estado, como antes.
2. [M7, T10–T14] Entrar como el Médico B y abrir el paciente de prueba: ve la misma alerta, odontograma, plan, trabajos y
   radiografías, y puede editarlos.
3. [M8, C2] Abrir el mismo paciente en dos pestañas (A y B). En A, cambiar la alerta y agregar un trabajo al plan; esperar
   el «Guardado». En B, plegar y volver a desplegar «Alerta Médica» y «Plan de Tratamiento»: aparece lo de A (sin recargar
   la página). Repetir con el odontograma, el trabajo realizado y una radiografía.
4. [M8, C2] En B, empezar a escribir (la descripción de la alerta, o el texto del plan sin tocar «Agregar») y, sin esperar,
   cambiar lo mismo en A; en B, plegar y desplegar: lo que se estaba escribiendo en B **no** se borra. Después de que B
   guarda, queda lo último guardado, sin mezclar.

**9. Sin conexión, recarga y adjuntos de las otras HC**
1. [M9, T8, T10–T14] Con todo cargado, recargar la pestaña (web) y cerrar y reabrir la app (Android/iOS): todo sigue,
   incluidas las imágenes de las radiografías. Repetir sin conexión (modo avión / «Offline» en DevTools).
2. [T8] Web, adjuntos de las otras HC: en la consulta de pediatría o de la HC general, agregar una imagen en una sección
   con adjuntos; DevTools → Application → IndexedDB → `salud360-adjuntos` → `archivos` tiene una clave `idb:<id>.jpg`;
   recargar: la imagen sigue (antes desaparecía). Un adjunto cargado antes de este cambio (ruta `mem:`) no se ve tras
   recargar, igual que antes: no es una regresión.
3. [T8] Web, cuota con otra HC: con la cuota simulada de 1 MB, agregar una imagen de ~2 MB en pediatría o en la HC
   general: no se guarda, la consola muestra `QuotaExceededError` y la app sigue funcionando.

**10. Nada sale del dispositivo**
1. [M10, T14] DevTools → Network abierto, cargar de todo en las cinco secciones (incluida una radiografía) y esperar 2
   minutos: ningún pedido lleva datos de odontología. (Puede verse el `sync/push`/`sync/pull` de siempre a turnos con
   404: no debe llevar filas de odontología.)

**11. Plataformas y textos**
1. [M11] Web, Android e iOS se ven y se comportan igual en las cinco secciones.
2. [M12] Todos los textos en español y con el estilo de la app.
3. Decisiones cerradas por el usuario (2026-11-20), solo para confirmar que se ven así: el tilde del odontograma es verde
   #2E7D32 y los botones de «Radiografías» dicen «Galería» y «Cámara».
