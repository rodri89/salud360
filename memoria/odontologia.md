# Memoria — Odontología (odontologia)
Rama: hc_odontologia · Specs: 1xx · Última actualización: 2026-11-20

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
- Spec 101 implementada y validada por el reviewer en el commit `f5d6a98`; solo falta T17 (prueba manual del usuario).
- Spec 102 (lectura desde la web): spec aprobada el 2026-11-20 (68 RF); plan y tareas (T1–T22, E1–E6) aprobados el mismo
  día, con Q1–Q4 resueltas en plan.md.
- 102 T1 hecha (2026-11-20): turnos local, rama `salud360-odontologia` (desde `main`), commit local `4fdfa71` sin push:
  `odontologia` al final de `HistoriaClinicaService::CATALOGO`, caso nuevo en `Salud360HistoriasClinicasReglasTest` y
  códigos en `md/API_SALUD360.md`. Suite Unit: 273 tests en verde (rojo antes: 1 falla). Verificado en la base `tobb`
  dentro de una transacción con rollBack (sin cambios). Falta probarlo por HTTP/pantalla del admin.
- 102 T2 hecha (2026-11-20): copia A, rama `salud360-api` (desde `main`), commit local `690d2ca` sin push: config,
  `TobbAuthService` (sesión en `Cache`, sin tablas), reglas puras `PerfilTobbReglas` y `VinculoMedicoReglas`, middleware
  `salud360`/`salud360:admin`, CORS y `GET api/salud360/auth/perfil` mínimo. Unit 36 en verde; todos los códigos por curl
  contra la copia local con tokens de prueba del turnos local (borrados). Base `hc_odontologia` sin cambios.
- 102 T3 hecha (2026-11-20): commit local `5cffc75` en `salud360-api`: `LicenciaReglas` (regla de la web), licencia en
  cada ruta del médico (`403 licencia_vencida` con `vence` o `null`), `licencia` en `auth/perfil` y `POST auth/salir`.
  Unit 57 en verde; curl de todos los casos; base `hc_odontologia` igual antes y después.
- 102 T4 hecha (2026-11-20): commit local `8104c11` en `salud360-api`: `GET pacientes` (cartera paginada, 300 por
  defecto, máx. 500) y `?dni=` (fichas activas de la cartera con ese DNI; inválido → 422 `dni_invalido`), con
  `DniReglas` y `CarteraReglas`. Unit 109 en verde; curl de todos los casos; base sin cambios.
- 102 T5 hecha (2026-11-20): commit local `ee4257e` en `salud360-api`: `GET pacientes/{id}/historia` (cinco secciones +
  consultas tipo 5 del médico, cerradas y en curso, con fecha de Argentina), con `ConsultasReglas` e `HistoriaReglas`.
  Unit 165 en verde; curl de todos los casos; base sin cambios.
- 102 T6 hecha (2026-11-20): commit local `d247c5a` en `salud360-api`: `GET radiografias/{id}/archivo` y licencias del
  administrador (`GET licencias`, `PUT licencias/{n}`: edita la primera fila o crea una, nunca una segunda). Unit 218 en
  verde; curl de todos los casos; base y disco sin cambios.
- 102 T7 hecha (2026-11-20): commit local `be27167` en `salud360-api`: límite 300/min por médico (`salud360.limite`,
  429 `demasiados_pedidos`), `api/salud360` fuera del 60/min por IP (`ThrottleApiSalvoSalud360` en el grupo `api`),
  `md/API_SALUD360_ODONTOLOGIA.md` (contrato completo de la API: leerlo para T8). Unit 234 en verde; lectura sin
  escrituras verificada; base y disco sin cambios. **E2 (servidor de odontología) completa:** commits `690d2ca` a
  `be27167`, sin push.
- 102 T8 hecha (2026-11-21, sin commit): línea dev `salud360.entorno.dev.hc.odontologia` en `gradle.properties` (release
  no), `OdontologiaDtos.kt` y `OdontologiaApi.kt` (`OdontologiaApi` solo GET; `LicenciasOdontologiaApi` aparte).
  `OdontologiaApiTest` 34; `core:data` 2828 en verde; composeApp compila para wasmJs (dev).
- 102 T9 hecha (2026-11-21, sin commit): `LecturaOdontologia.kt` (ids `odw-`, visibilidad, estado y fechas de consultas,
  `utcAArgentina`), `MontosOdontologia.kt` (centavos exactos, «1500,00»/«-250,50») y `OdontogramaWeb.kt` (formato actual y
  viejos). 46 tests nuevos; `core:data` 2874 en verde; compila para wasmJs.
- 102 T10 hecha (2026-11-21, sin commit): `VinculoOdontologia.kt` y estrategia `POR_DNI` en `PacientesHcRepository`
  (`vinculoPorDni`, cartera emparejada por DNI, descarte de vínculos con la cartera completa), todo `dirty = 0`. 40 tests
  nuevos; `core:data` 2914 en verde; compila para wasmJs. Falta registrarlo en `DataModule` (T11).
- 102 T11 hecha (2026-11-21, sin commit): `OdontologiaBackend` (solo lectura, `Refrescable`) registrado en `DataModule`
  con su cartera por DNI. Historia en tablas genéricas con ids `odw-`, `remoto_id`, campo `ficha` y `dirty = 0`; marcas
  `odo_ausente_<id>` propias. `OdontologiaBackendTest` 21; `core:data` 2935 en verde; composeApp compila para wasmJs (dev).
- 102 T12 hecha (2026-11-21, sin commit): licencia de odontología en el ingreso (`licenciaSinCopiaLocal`, regla D25 por
  HC en `AuthRepository.decidirLicencia`, sin copia local) y `OdontologiaSinEnvioTest` con el backend leyendo. `core:data`
  2953 en verde. E3 (datos) completa salvo el panel (T13).
- 102 T13 hecha (2026-11-21, sin commit): licencias de odontología del panel en `AdminRepository`
  (`licenciasDeOdontologia`, `guardarLicenciaDeOdontologia`, en memoria, sin tabla `licencia`) y `LicenciasOdontologia.kt`.
  `core:data` 2961 en verde. **E3 (datos de la app) completa.**
- Spec 103 (Deudores, deudor = saldo positivo) y spec de escritura: después de la 102.

- 102 T14 hecha (2026-11-21, sin commit): `OdontologiaRepository(lecturaDeLaWeb)` lee solo lo de la web de la ficha
  vinculada; las consultas de la 101 se ocultan con `HcBackend.consultaVisible` (filtro en `HcRepository`). Sin URL, la 101
  igual. `core:data` 2968, módulo 126, clínica 38 en verde; compilan web, Android e iOS.

- 102 T15 hecha (2026-11-21, sin commit): con la lectura de la web las cinco secciones quedan en solo lectura (estados
  con `soloLectura`, repositorio que rechaza escrituras), con marcas «Ya no figura en la web», y la cabecera con candado,
  «Solo lectura» y el aviso (`avisoSoloLecturaConLaWeb`). Sin URL, la 101 igual (C1). `core:data` 2974, módulo 135,
  clínica 38 en verde; compilan web, Android e iOS.

- 102 T16 hecha (2026-11-21, sin commit): montos de la web con dos decimales y signo; radiografías de la web bajadas al
  mostrarse y guardadas (`archivoDeRadiografia`), ZIP/RAR con ícono que se abren con el visor (`rememberAbrirArchivo`, sin
  dependencias) y avisos de RF-47, RF-47b y RF-47c. `core:data` 2979, módulo 146, clínica 38 en verde; compilan web,
  Android e iOS. A mano en T21: abrir ZIP/RAR en Android e iPhone y la descarga en la web.

- 102 T17 hecha (2026-11-21, sin commit): «Nueva consulta» con la lectura abre `VistaSoloLecturaOdontologia` (no crea
  consulta); las consultas ocultas de la 101 no se abren (`HcRepository.consultaVisible`). Las secciones reciben un
  `EntornoDeSeccion` en vez del `SeccionContext`. Compartidos tocados: `EspecialidadRegistry`/`HcModule`
  (`vistaSinConsulta`), `HistoriaClinicaScreen`, `ConsultaScreen`, `ConsultaViewModel` (ambos VM), `NuevaConsultaDirecta.kt`,
  `HcRepository`, `SoloLecturaDeLaWeb.kt`. `core:data` 2983, módulo 149, clínica 38 en verde; compilan web, Android e iOS.

- 102 T18 hecha (2026-11-21, sin commit): lista propia de consultas de la web (`listaDeConsultasDeOdontologia`, sin vínculo
  vacía), motivos de RF-60 (`motivoDeOdontologia`, vía `HcBackend.motivoDeLaLectura` y `motivoDeLaCartera`), marcas «De la
  web»/«En curso» en la cabecera. La pantalla decide por `soloLecturaConLaWeb` (HC con `avisoSoloLecturaConLaWeb` y lectura
  de la web). `core:data` 2995, módulo 149, clínica 38 en verde; compilan web, Android e iOS.

- 102 T19 hecha en código (2026-11-21, sin commit): sección «Odontología» en Licencias con `PanelLicenciasOdontologia`
  (core, en memoria, testeado); `AdminViewModel.licenciasOdontologia` se carga tras `sincronizarAdministracion`. Sin URL,
  oculta. Falta probarla a mano en `devWeb` como administrador (lectura, varias filas, sin vínculo, guardar y error).
  `core:data` 3005 en verde; compilan web, Android e iOS.

- 102 T20 hecha (2026-11-21, sin commit): `HcOdontologiaE2ETest` (se saltea sin propiedades). Corrido una vez contra las
  copias locales en verde; base `hc_odontologia` y disco iguales antes/después. `core:data` 3006 en verde.
- Cómo correr `HcOdontologiaE2ETest` (solo copias locales, nunca producción):
  1. Foto antes: `/tmp/odo_snap.sh` y `/tmp/odo_disco.sh` (ver «Comparar `hc_odontologia`» y «Radiografías en disco»).
  2. En `hc_odontologia`, con `updated_at=updated_at`: user 3 `medico_id_tobb` 43; licencia 1 vigente (fechas futuras,
     `activo` 1); paciente 1 con un DNI inventado válido (guardar el original en un archivo 600, sin mostrarlo); una
     radiografía del paciente 1 con `ruta_imagen` `radiografias/<un archivo de odontologia/odontologia/public/radiografias>`.
  3. Tokens en el turnos local con `TokenService::crear` (user 73 médico 43, user 2 admin) desde un script que haga
     bootstrap del Kernel, escritos a archivos 600 en `/tmp`.
  4. `./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaE2ETest*'` con
     `-Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php`,
     `.token`, `.token.admin` y `.dni` (los tokens con `$(cat archivo)`, nunca escritos en la consola ni en el repo).
  5. Restaurar: borrar la radiografía + `ALTER TABLE radiografias AUTO_INCREMENT=1`, DNI original, `medico_id_tobb` 0,
     licencia `2026-07-30`/`2026-09-30`/importe 100/`activo` 1/`updated_at` `2025-10-13 17:46:37` (el guardado del test
     la escribe en UTC); borrar los tokens por `nombre` (`salud360_tokens` 31) y los archivos de `/tmp`.
  6. Foto después y `diff` con la de antes.
  Quedan cambiados (no se comparan): el caché de Laravel de odontología (límite y tokens validados) y el `AUTO_INCREMENT`
  de `salud360_tokens` en turnos.

- 102 T21 preparada (2026-11-21): lista única para el usuario en `specs/102-hc-odontologia-lectura/tasks.md` (T21,
  pendiente del usuario). Scripts fuera del repo en `/tmp/salud360-odontologia-prueba/` (`preparar.sh`/`.sql`,
  `restaurar.sh`/`.sql`, `escenarios-extra.sql`, fotos, PNG y ZIP inventados; se pierden al reiniciar): escenario con la
  médica 43 (users.id 3 de la web con `medico_id_tobb` 43), licencia vigente y ficha «Paciente Prueba» DNI 99000999 con
  datos en las cinco secciones. El respaldo va a la base aparte `salud360_prueba_respaldo`; la restauración borra las filas
  con id >= AUTO_INCREMENT respaldado y compara base y disco. **No se ejecutaron.**
- 102 T22 parcial (falta T21): `plan.md` §8.1 (pasos de producción, no ejecutados, con riesgos) y §8.2 (cómo quedó).
  `md/API_SALUD360_ODONTOLOGIA.md` está en el repo A (no se tocó). Propuestos (sin editar) `AGENTS.md` y
  `docs/trabajo-por-historia-clinica.md`.

- Batería final 102 (2026-11-21, cada tarea con su propio `--rerun`): `core:data` 3006, `core:ui` 17, `core:crecimiento` 6,
  `especialidades:clinica` 38, `especialidades:odontologia` 149, 0 fallas; `-Pentorno=dev` compilan `composeApp` web,
  Android e iOS simulador.
- Trampa: `--rerun` es una opción de **la tarea que lo precede**, no de toda la corrida. `./gradlew :a:jvmTest :b:jvmTest
  --rerun` solo vuelve a correr `:b` (`:a` puede salir del caché en segundos). Poner `--rerun` después de cada tarea.

## Siguiente paso
- Spec 102: el usuario pasa T21 con los scripts de `/tmp/salud360-odontologia-prueba/`; después cerrar T22 y, con
  aprobación aparte, los pasos de producción de `plan.md` §8.1.
- Ojo: desde T11, en **dev** (hay URL de odontología) la HC de odontología ya tiene un backend de solo lectura: la app la
  trata como «se lee de la web» antes de que lleguen las pantallas (T13+). La prueba manual T17 de la 101 hay que hacerla
  comentando a mano, solo para esa prueba, la línea `salud360.entorno.dev.hc.odontologia` de `gradle.properties` (un `-P`
  vacío no la pisa: `valorEntorno` ignora los vacíos; `-Pentorno=release` apunta a producción, no sirve).
- Usuario: pasar la lista única de T17 de la 101 (incluidos 6.7 a 6.9 y 7.7 a 7.10) y anotar ✅/❌; con todo ✅, marcar
  T17 y la 101 como implementada en specs/README.md. Si algo falla: `/sdd-change` o una tarea de corrección sobre la 101.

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
- Spec 102 T10: `network/hc/PacientesHcApi.kt` gana `buscarPorDni` con implementación por defecto (lanza); y
  `repos/PacientesHcRepository.kt` gana `EstrategiaCartera`, el parámetro `estrategias` (al final, por defecto vacío =
  como siempre), `vinculoPorDni` y el camino por DNI. Pediatría y la HC general no cambian (sus tests, iguales y verdes).
- Spec 102 T11: `DataModule.kt` (backend de odontología en `HcBackends`, su `PacientesHcApis` y las `estrategias` de
  `PacientesHcRepository`), `HcBackendsSoloLecturaTest` (terna de odontología) y `OdontologiaRepository` (`CAMPO_*`
  internal). No se tocó `MarcasDeLaWeb`.
- Spec 102 T12: `repos/HcBackend.kt` gana `licenciaSinCopiaLocal` (por defecto `false`); `repos/AuthRepository.kt`
  (`decidirLicencia`): si ningún backend del médico lo declara, el camino es el de antes; con odontología, regla D25 por HC
  y la copia local solo con pediatría. La memoria de 60 s pasó a guardar un estado por HC. Tests de licencia de pediatría
  (spec 004) y de la HC general, iguales y verdes.
- Spec 102 T13: `repos/AdminRepository.kt` gana `licenciasDeOdontologia()` y `guardarLicenciaDeOdontologia()` (aditivos;
  `guardarLicencia`, `sincronizarLicencias` y `destinosDeLicencia` sin cambios).
- Spec 102 T14: `repos/HcBackend.kt` gana `consultaVisible(consulta)` (por defecto `true`); `repos/HcRepository.kt`
  filtra con eso `observarConsultas` y `observarConsultasTodas` (sin backend o con las otras HC, igual que antes);
  `DataModule` pasa `lecturaDeLaWeb` a `OdontologiaRepository`. `features/hc` no se tocó.
- Spec 102 T15: `EspecialidadDefinition.avisoSoloLecturaConLaWeb` (al final, nulo por defecto); `hcgeneral/SoloLecturaDeLaWeb.kt`
  (`etiquetaDeEstadoEnLectura` con `siempreSoloLectura = false` por defecto, `CabeceraDeConsulta` y `cabeceraDeConsulta`);
  `features/hc`: `SeccionContext.soloLecturaDeLaWeb` (por defecto `false`), `ConsultaUi.leeDeLaWeb`/`soloLecturaConLaWeb`,
  `ConsultaScreen` (cabecera por `cabeceraDeConsulta` y el aviso). Pediatría y la HC general: misma cabecera (test).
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
- Spec 102 (lectura, T2–T22), 103 (Deudores) y la spec de escritura (incluye resolver las cabeceras de consulta dirty, Q4 de la 101).

## Decisiones (y por qué)
- Todo en registro_clinico/archivo con dirty=0, sin paciente_extra (SyncEngine lo empuja) y sin migración (RNF-2, RNF-3).
- Lógica pura en core/data/odontologia; módulo especialidades/odontologia con secciones a medida.
- Q1: ArchivoStore web en IndexedDB dentro de esta rama. Q2: modal de secciones se deja. Q3: NSCameraUsageDescription en iOS aprobado.
- 2026-11-20 (usuario): color del tilde #2E7D32 y textos «Galería» y «Cámara» de «Radiografías» quedan así. C1: en
  odontología la cabecera muestra el indicador también en consultas en lectura (las otras HC, el candado). C2: releer al
  desplegar cada tarjeta, sin pisar lo pendiente.
- 2026-11-19 (usuario): «Tamaño actual» igual que la web (round de PHP sin ceros); RF-8c con «Error al guardar» en la
  cabecera (D12, cambio compartido mínimo); RF-62c: con texto y fecha vacíos, primero el aviso del texto.

- Spec 102: lectura en solo lectura; lo de la 101 oculto sin borrar; «Nueva consulta» = vista sin consulta; backend de
  odontología soloLectura en HcBackends; ids odw-…, dirty = 0; sin migración local; servidor sin migraciones (caché de
  sesiones en Cache de Laravel); licencias de odontología en el panel solo en memoria.

## Entorno de esta PC
- Mac: ./gradlew devWeb → http://localhost:8080 (MAMP :8888). Sin credenciales acá.
- Servidor de odontología: /Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia (repo
  rodri89/hc_odontologia, rama salud360-api, sin push; MÁS VIEJA que producción = /Applications/MAMP/htdocs/Odontologia/Odontologia;
  decisión del usuario: trabajar sobre ella tal como está), base hc_odontologia (MAMP 8889). URL local verificada:
  `http://{host}:8888/HCPediatria/public_html/odontologia/public/index.php` (API en `/api/salud360/...`). Tests:
  `/Applications/MAMP/bin/php/php7.4.33/bin/php vendor/phpunit/phpunit/phpunit --testsuite Unit` (no hay PHP 7.2 en MAMP).
  `.env` de A: DB_* a hc_odontologia y `SALUD360_TOBB_URL` al turnos local; original en `/tmp/odontologia-A.env.original`
  (se pierde al reiniciar la Mac). Sin hook de cuenta `gh` en A (autor rodri89 por config del repo). El `main` local de A
  y `origin/main` divergen (1 y 1). La copia B también apunta a `hc_odontologia`.
- Tokens de prueba para curl: en el turnos local, `TokenService::crear(<user_id>, 'Salud360 T2 prueba', 1)` desde un script
  que hace bootstrap del Kernel; borrarlos al final por `nombre`. Médico de turnos 43 (user 73) tiene `odontologia`
  habilitada; médico 1 (user 4) solo pediatría; secretaria user 7; admin user 2. En hc_odontologia el médico de prueba es
  el user 3 (`medico_id_tobb` 0; ponerle 43 para vincular y volverlo a 0).
- Turnos local: /Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage, rama salud360-odontologia (base `tobb`). Tests:
  `PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit --testsuite Unit` (`vendor/bin/phpunit` es un
  script de shell: no pasarlo a `php`). No hay `artisan tinker`: para probar el servicio, un script que haga bootstrap del
  Kernel de consola. Commit: el hook `.githooks` exige `gh` activo en `rodri89` (`gh auth switch --user rodri89` y
  después volver a `rbanegas-ctrl`). En `main` de turnos hay 4 archivos modificados ajenos (controladores y vistas): no tocarlos.

## Trampas encontradas
- Si el admin guarda las HC de un médico desde la app, turnos borraba `odontologia` mientras no estuviera en CATALOGO
  (arreglado en la rama local de turnos por T1 de la 102; hasta que llegue a producción, sigue pasando allá).
- La copia A traía `bootstrap/cache/config.php` de producción (ignorado por git): daba 500 e ignoraba el `.env`. Se movió a
  `/tmp/odontologia-A.bootstrap-cache-config.php.bak`. No correr `config:cache` en A.
- `CHECKSUM TABLE odontogramas` cambia entre corridas sin escrituras (columnas `json`, MySQL 5.7). Para comparar usar
  `MD5(GROUP_CONCAT(CONCAT_WS('|', id, paciente_id, consulta_id, CAST(cuadrados AS CHAR), CAST(circulos AS CHAR),
  tiempo_estimado, plan_tratamiento, created_at, updated_at) ORDER BY id SEPARATOR '#'))`.
- En A, el grupo `api` trae `throttle:60,1` por IP (corre antes de `salud360`): el límite por médico de RF-13 es de T7.
- La licencia del médico de prueba (user 3) en `hc_odontologia` está vencida (2026-09-30, `activo` 1): cualquier pedido
  del médico la marca inactiva y responde `licencia_vencida`. Para probar, cambiarla y restaurarla
  (`2026-07-30`/`2026-09-30`/`activo` 1/`updated_at` `2025-10-13 17:46:37`), o renovarla con aprobación del usuario.
- El usuario NO aprobó renovar esa licencia: en cada prueba por HTTP se modifica y se restaura exactamente (valores y
  `updated_at`), comparando la base antes/después.
- Los tres pacientes de prueba de `hc_odontologia` (ids 1–3, todos en la cartera del user 3) tienen DNI de una cifra, que
  no es válido: para probar la búsqueda por DNI (o el vínculo en la app, T20) hay que ponerles uno inventado válido a mano
  y restaurarlo (`UPDATE` sin tocar `updated_at`).
- Datos de prueba de `hc_odontologia` (para T8+): paciente 1 con alerta, odontograma en formato actual, 1 plan, 2
  trabajos y 13 consultas tipo 5 (más 5 de ortodoncia); paciente 2 con 1 plan y 4 trabajos; paciente 3 con odontograma
  en formato viejo; ninguna radiografía ni consulta en curso (para probarlas, insertarlas/cambiarlas y restaurar, incluido
  `ALTER TABLE radiografias AUTO_INCREMENT=1`).
- Fechas de `historia`: `created_at`/`updated_at` de las filas viajan como los guarda la base (UTC, zona de Laravel);
  solo las consultas traen además `fecha`/`creada` en Argentina. La hora de carga de una radiografía (RF-45) hay que
  pasarla a Argentina en la app (T9/T14).
- Radiografías en disco: la web las deja en la primera que exista de `<padre>/public`, `<padre>/public_html`,
  `<base>/public`, `<base>/public_html` (+ `/radiografias/`). En la copia local: `odontologia/public/radiografias` (21
  archivos, fuera del repo) y `odontologia/odontologia/public/radiografias` (2, versionados); ninguna fila de
  `radiografias` en la base apunta a ellos. Para comparar el disco: MD5 de esas carpetas (`/tmp/odo_disco.sh`).
- Admin de turnos local para tokens: user 2 (`rol` admin). Guardar licencias escribe `updated_at` en UTC (como el panel
  web), no en hora de Argentina (eso solo al marcar vencida al ingresar).
- El límite de la API cuenta también los 4xx autenticados y vive en el caché de Laravel (archivo): tras una prueba de
  carga, esperar 60 s antes de seguir probando con el mismo médico. `POST auth/salir` no tiene límite.
- Para el despliegue de producción de odontología (con aprobación): primero sincronizar el repo con B (producción) y
  rebasar `salud360-api`; `config:cache`, `APP_DEBUG=false`, `SALUD360_TOBB_URL` de producción; sin `migrate`.
- Límite por IP (T7b, 2026-11-21, commit `51c0f68` en A): `salud360.ip` (30/min por IP, `SALUD360_LIMITE_IP_POR_MINUTO`)
  para pedidos sin token o con token sin sesión en caché; un token validado no cuenta. Resolvió el riesgo de tokens falsos
  sin límite. En producción detrás de un proxy: `TrustProxies`. Para contar pedidos a turnos en una prueba local sirve un
  proxy de prueba en `SALUD360_TOBB_URL` del `.env` de A (restaurarlo después); MAMP no tiene log de accesos.
- Desde T8, en dev la app ya arma un `HcApiClient` de odontología (por la línea de `gradle.properties`): le copia el token
  al ingresar y le pide `auth/salir` al cerrar sesión, aunque todavía no hay backend registrado. `codigosHc` de
  `composeApp/build.gradle.kts` filtra por el prefijo del entorno elegido, así que una línea solo dev no rompe release.
- Hora de Argentina en la app: `utcAArgentina` resta 3 h fijas (Argentina no tiene horario de verano desde 2009) para no
  depender de la base de zonas de kotlinx-datetime en la web. Si Argentina vuelve a tener horario de verano, revisarlo.
- Odontograma de la web: la web solo carga los `cuadrados` que son objetos; un cuadrado viejo booleano (paciente 3 de la
  base local) queda en blanco, igual que en la web. El centro viejo como número o booleano es su color, sin cruz.
- Vínculo por DNI: un paciente de la app con cambios sin enviar (`dirty = 1`) se vincula pero no se completa con la
  ficha (si no, sus datos de odontología saldrían a turnos con lo demás). Un propio `hc-odontologia-p<id>` que ya existe
  queda aunque después aparezca un paciente de turnos con el mismo DNI (los dos quedan vinculados a la misma ficha).
- `combinarEstadosDeLicencia` (spec 004) sigue con «una vencida bloquea»: la regla D25 («solo si todas») está escrita en la
  004 enmendada pero el código solo la aplica cuando hay una HC sin copia (odontología). Pediatría + otra HC «con copia»
  sigue como antes (lo prueba `con_dos_hc_con_licencia_se_consultan_las_dos_y_una_vencida_bloquea`).
- `HcRepository.avisosDeLicencia` llama a `avisoDeLicencia` de todos los backends: desde T12, odontología hace un
  `GET auth/perfil` cada vez.
- Abrir archivos de odontología: `rememberAbrirArchivo` (módulo de odontología, no `features/hc`): Android con el
  `FileProvider` de `androidApp` (`cache/compartidos`), iOS con `UIDocumentInteractionController` retenido en un `remember`
  y presentado sobre `arribaDe(LocalUIViewController)` (ahora `internal` en `SelectorDeImagen.ios.kt`). El `abrirArchivo` de
  `features/hc` en iOS usa `openURL` con un archivo local, que no abre nada: por eso odontología tiene el suyo.
- La web mira la ventana de aviso antes que `activo`: una licencia inactiva dentro de la ventana entra con aviso (la API
  hace lo mismo, RF-30b «como la web»).
- Comparar `hc_odontologia`: `CHECKSUM TABLE` de todas menos `odontogramas` + el MD5 de `odontogramas` + `AUTO_INCREMENT`
  (script usado en T3: `/tmp/odo_snap.sh`, se pierde al reiniciar).
- `SALUD360_TOBB_URL` por defecto es producción: en una copia local hay que ponerla en el `.env` o se valida contra prod.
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

## Spec 007 (especialidades y consultorios de turnos, transversal, en esta rama)
- Spec, plan y 13 tareas aprobados (2026-11-21). Turnos local en la rama `salud360-especialidades` (desde
  `salud360-odontologia`; MAMP sirve esa rama ahora, que sigue teniendo `odontologia` en el catálogo).
- T1 hecha (2026-11-21): commit local `83965ad` (`EspecialidadesReglas` + test, Unit 297 en verde). El usuario decidió
  dejar el máximo en 255 aunque `especialidads.nombre` es `varchar(191)` (MySQL estricto): T2 debe evitar el 500.
- Commit en turnos: el hook pide `gh` activo en `rodri89` (`gh auth switch --user rodri89`, commit, volver a
  `rbanegas-ctrl`).
- T2 hecha (2026-11-21): commit local `2b16c38` (`GET`/`POST especialidades`, solo admin). Desvío para el planner: el
  máximo del nombre es el largo real de la columna (191 en local, leído del esquema), no 255; sin 500.
- Foto de la prueba: `CHECKSUM TABLE especialidads, medicos` + conteos + `AUTO_INCREMENT` de `especialidads`, `medicos`
  y `salud360_tokens`; al borrar lo de prueba, volver los `AUTO_INCREMENT` (los tokens también lo suben).
- T3 hecha (2026-11-21): commit local `b452cce` (`PUT especialidades/{id}/activo` + doc de los tres pedidos).
- T3b hecha (2026-11-21): commit local `631271e` (`GET consultorios-admin`, `POST consultorios`, `PUT
  consultorios/{id}/activo` con `409 con_turnos`). Largos reales: `consultorios.nombre` 150, `direccion` 191 (leídos del
  esquema); teléfono `bigint`: el 0 adelante se pierde (como en la web). Turnos por delante con hoy de Argentina.
- Para un turno de prueba en `turno_registrados` hay que pasar también `google_calendar_event_id` y `especialidad`
  (NOT NULL sin valor por defecto). La secretaria de prueba es user 7 (secretaria 1).
- E1 (turnos) completa.
- T4 hecha (2026-11-21, sin commit): `core/data/.../admin/CatalogoDeTurnos.kt` (puro) + `CatalogoDeTurnosTest` 20;
  `core:data` 3026 en verde. `Vigencia(origen, ids)` es una por catálogo (T5 la guarda en `Settings`). En common,
  `@JvmName` necesita `import kotlin.jvm.JvmName` (si no, la web no compila).
- T5 hecha (2026-11-21, sin commit): `VigenciaDelCatalogo` (Settings, claves `catalogo007.*`), `LimpiezaCatalogo007`
  (marca `spec007.limpieza_hecha`, corre en `App.kt` al arrancar), `SyncAdapters.todos` sin especialidades ni consultorios
  (cambio compartido: el resto igual y en el mismo orden). `core:data` 3035 en verde.
- `multiplatform-settings` no trae `MapSettings` en el artefacto que usamos: para probar, `AlmacenDeTexto` (interfaz propia).
- T6 y T6b hechas (2026-11-22, sin commit): `AgendaTurnosOnline` trae los catálogos del administrador (especialidades y
  consultorios), alta/reactivación y activar/desactivar; fija la vigencia con cada catálogo. El catálogo común y el inicio
  de sesión (`TurnosImportador` con `fusionarDelInicioDeSesion`) ya no reactivan ni cambian lo conocido. `core:data` 3066.
- Cambio compartido: `TurnosOnlineClient` ahora pone el JSON del error en `TobbException.cuerpo` (para `con_turnos`).
- T7 hecha (2026-11-22, sin commit): `AdminRepository` expone elegibles y pestaña (especialidades y consultorios) y las
  altas/cambios en turnos; se quitaron `guardarEspecialidad` y `TurnosRepository.guardarConsultorio`. `core:data` 3074.
- Pendiente para T8/T9: `AdminViewModel` tiene un ajuste mínimo (mismas funciones, ahora contra turnos, sin «en curso» ni
  confirmación); las pantallas siguen mostrando `observarEspecialidades`/`observarConsultorios` (todo, no lo elegible), el
  selector de HC del alta de especialidad (ya no se usa) y vacían el formulario antes de la respuesta.
- T8 hecha en código (2026-11-22, sin commit): selectores del alta y de la tarjeta del médico por identidad, solo
  elegibles (`opcionesDelSelector`, `valorDelSelector`), avisos RF-9/RF-11/RF-12 (`avisoAntesDeCrear`). El panel trae los
  dos catálogos del administrador al abrir. `core:data` 3078; compilan web, Android e iOS. Falta verlo en `devWeb` (T10).
- Ojo: el especialidad/consultorio de la tarjeta del médico sigue guardándose solo en el dispositivo (`guardarMedico`, como
  antes; turnos no tiene el pedido): T8 solo valida lo elegido.
- T9 y T9b hechas en código (2026-11-22, sin commit): pestañas «Especialidades» y «Consultorios» contra turnos con
  `PanelEspecialidades` / `PanelConsultorios` (`admin/PanelCatalogo.kt`, testeados); «Actualizar» = catálogo común + los
  dos del administrador. Ya no queda ningún alta ni cambio local de especialidades o consultorios. `core:data` 3103;
  compilan web, Android e iOS. Falta la prueba a mano (T10).
- T10 preparada (2026-11-22): lista única para el usuario en `specs/007-especialidades-de-turnos/tasks.md` (T10, pendiente
  del usuario). Scripts fuera del repo en `/tmp/salud360-007-prueba/` (`preparar.sh`, `restaurar.sh`, `foto.sh`,
  `turno-de-prueba.sql`; respaldo en la base aparte `salud360_007_respaldo`; **no se corrieron**). Ojo: `especialidads` y
  `consultorios` tienen claves foráneas (médicos, horarios): la restauración actualiza las filas que existían y borra solo
  las nuevas; no cargar horarios a un consultorio de prueba. Para ver «La lista es de otro turnos» sin tocar producción:
  `devWeb` con `-Psalud360.entorno.dev.turnos=http://127.0.0.1:8888/...` y MySQL del MAMP apagado.
- Pasos de producción de la 007 en `plan.md` §7.1 (no ejecutados); desvío de largos reales en `plan.md` §10 y `tasks.md`.
- Batería final 007 (2026-11-22, un `--rerun` por tarea): `core:data` 3103, `core:ui` 17, `core:crecimiento` 6,
  `especialidades:clinica` 38, `especialidades:odontologia` 149, 0 fallas; `-Pentorno=dev` compilan `composeApp` web, Android
  e iOS simulador; Unit de turnos 336 tests / 755 aserciones en verde.
- Siguiente: el usuario pasa T10 de la 007 (y T21 de la 102); después, con aprobación, los pasos de producción.

## Ficha del paciente: lectura de las HC al abrirla (2026-11-22, cambio chico sin spec)
- Reporte: «la primera vez que selecciono un paciente no me muestra las consultas previas; si lo vuelvo a seleccionar, sí»
  (odontología contra producción y antes pediatría). Diagnóstico: la base, `HcRepository` y el `PacienteDetalleViewModel`
  re-emiten solos (probado en JVM); el defecto encontrado es que la ficha leía **todas** las HC con API **en serie**
  (orden alfabético: clínica, odontología, pediatría) **sin mirar las habilitadas** y con `runCatching` que tapaba los
  errores. Es la causa **probable, no demostrada** (no se pudo medir contra producción).
- Arreglo: `repos/LecturaDeLaFicha.kt` (`historiasALeerEnLaFicha`, `leerHistoriasDeLaFicha` en paralelo, `LecturaDeLaFicha`,
  `motivosDeLaFicha`, `textoSinConsultasEnLaFicha`) y `HcRepository.traerConsultasDeLaFicha`; la ficha recibe las HC
  visibles (`historiasClinicasVisibles`: secretaria y administrador, ninguna → no se lee nada) y muestra los motivos.
  Tests: `LecturaDeLaFichaTest` 6.
- Probar a mano (`./gradlew devWeb`, médico con odontología y pediatría, o una sola): elegir un paciente que nunca se abrió
  en este navegador y **quedarse en la ficha**: las consultas previas tienen que aparecer solas, sin volver a elegirlo. En
  la pestaña Red (`api/salud360`) tienen que salir solo los pedidos de las HC habilitadas del médico, a la vez. Con una HC
  caída (p. ej. la API de odontología local apagada) se ve «Historia clínica de Odontología: …» en la tarjeta en lugar de
  «Sin consultas registradas», y las de la otra HC aparecen igual. Si con esto el problema sigue, la causa es otra: anotar
  plataforma, tiempos y los pedidos de la pestaña Red.

