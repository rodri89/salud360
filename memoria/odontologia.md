# Memoria — Odontología (odontologia)
Rama: hc_odontologia · Specs: 1xx · Última actualización: 2026-12-15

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

## Spec 104 (escritura de la HC de odontología hacia la web)
- Spec, plan y 25 tareas aprobados el 2026-11-22 (Q1 sincronizar A con B, Q2 pedir al hosting si no deja 50 MB, Q3 todo
  seguido). `_tail_unused.txt` borrado (estaba vacío).
- T1 hecha (2026-11-22, sin push):
  - `main` de A: commit local `1b7c5b4` «sincronizar con producción» (sobre `fb6bdbb`), 16 archivos de B: `MedicoController`,
    `PacienteController`, `AppServiceProvider`, las 5 migraciones de 2025-10, 9 vistas (`deudores` nueva) y `routes/web.php`.
    Las otras ~40 vistas de B solo difieren por CRLF y no cambian (`text=auto`). Afuera: `.env`, `vendor`, `storage`,
    `bootstrap/cache`, **todo `public/`** (en A la carpeta pública está fuera del repo, en `odontologia/public`: los assets
    de B, 68 MB de `img` y `vendor`, no se versionan) y el `.gitignore` de B (más viejo; queda el de A). `config/` es igual.
  - `salud360-api` rebasada encima, **sin conflictos** (ningún archivo de la API se cruza con la sincronización);
    `config/salud360.php`, `Kernel.php` y `routes/api.php` idénticos a antes. Hashes nuevos de la 102: `d3430ec` (auth),
    `29d4a32` (licencia), `39e3a44` (cartera), `b3d40a8` (historia), `ab57678` (radiografías/licencias admin), `7651d4a`
    (límite por médico), `283b115` (límite por IP); los viejos (`690d2ca` … `51c0f68`) quedan en la rama local
    `respaldo/salud360-api-antes-104`. Unit 249 tests / 384 aserciones OK.
  - `main` local y `origin/main` de A siguen divergiendo (ahora 2 y 1): **no se resolvió**.
  - Curl local: perfil sin token 401 `sin_token`; con token de prueba (user 73) sin vínculo 403 `medico_no_vinculado`;
    con vínculo temporal (user 3 `medico_id_tobb` 43 → 0) 403 `licencia_vencida` (la licencia local del user 3 vence
    2026-09-30 y está `activo` 0: para un perfil 200 hay que renovarla en la prueba). Token borrado, `AUTO_INCREMENT` de
    `salud360_tokens` vuelto a 52, `CHECKSUM` de `users` igual. Web de A 200 (`/login`).
  - `migrate:status` (solo lectura): las 26 migraciones corridas, ninguna pendiente; la base no tiene migraciones sin archivo.
  - Límites del PHP que sirve A (MAMP, PHP 7.4.33, `conf/php.ini`): `upload_max_filesize` 128M, `post_max_size` 128M,
    `memory_limit` 128M, `max_execution_time` 30, `max_input_time` 60, `max_file_uploads` 20 (medido con un archivo temporal
    en `odontologia/public`, borrado). Dejan 50 MB. **Producción: se mide aparte** (con aprobación; si no deja 50 MB, Q2).
  - Ojo: `main` (local y `origin/main`) ya versiona dos imágenes en `public/radiografias/` (`1764693076_…png`,
    `1764693918_…png`); no están en la tabla `radiografias` local. Revisar si son datos reales (decide el usuario).
- T2 hecha (2026-11-22): commit local `7a35f5f` en `salud360-api`. `SaldosReglas` (`recalcular` → `id => saldo` por fecha
  y después id, desde 0, en centavos enteros sin bcmath; `cambios` = solo lo distinto de lo guardado; `saldoFinal` para
  Deudores) y `MontosReglas::validar($valor, $sinTocar)` (nuevo: ≥ 0, ≤ 2 decimales, ≤ 8 enteros, vacío = 0, sale con 2
  decimales; sin tocar: exacto como vino, solo número y ≤ 8 enteros). Los montos se leen con `HistoriaReglas::monto`.
  Unit 280 tests / 424 aserciones OK (antes 249/384).
- T3 hecha (2026-11-22): commit local `59dc0a6` en `salud360-api`. Migración
  `2026_11_22_000000_create_salud360_envios_table.php` (`id`, `user_id`, `clave` 120, `tipo` 40, `paciente_id`,
  `respuesta` text JSON `{status, cuerpo}`, timestamps; único `(user_id, clave)`, índice `paciente_id`; utf8mb4).
  `EnviosReglas` (clave `odo:<dispositivo>:<id local>:<acción>` ≤ 120, acción en minúsculas; `decidir`: aplicar / repetir
  la respuesta guardada / rechazar si la clave es de otro tipo o paciente; solo se guarda un 2xx) y `EnviosService::aplicar`
  (escritura + registro en una transacción con `lockForUpdate`; si otro pedido con la misma clave gana, 23000 → se deshace
  y se devuelve la del ganador; clave de otro envío → 422 `validacion`). Unit 301 tests / 454 aserciones OK.
  - Probada en una base descartable (`hc_odontologia_t3_descartable`: migrar, `migrate:status`, rollback, borrada) y
    corrida **sola con `--path`** en `hc_odontologia` (batch 17; `migrate:status` sin pendientes). Servicio probado con un
    script contra la base local (repetida = misma respuesta sin reescribir; otro tipo = 422; otro médico = otro envío;
    rechazo y excepción no quedan); filas borradas y `AUTO_INCREMENT` de `salud360_envios` en 1.
  - Ojo para las fotos de la base: `CHECKSUM TABLE odontogramas` **no es estable** en MySQL 5.7 (columnas JSON; da otro
    valor en cada lectura sin cambios). Usar `MD5(GROUP_CONCAT(CONCAT_WS('|', …, CAST(cuadrados AS CHAR), CAST(circulos AS
    CHAR), …) ORDER BY id))` (hoy 2 filas, `3e78831b…`). Las otras 21 tablas dieron igual antes y después; `migrations`
    cambia solo por la fila nueva.
- T4 hecha (2026-11-22): commit local `e516bc9`. `config('salud360.secciones_escritura')` = `SALUD360_SECCIONES_ESCRITURA`
  (texto; sin configurar, ninguna); `EscrituraReglas::secciones` la lee en el orden de RF-3 (alerta, plan_tratamiento,
  trabajo_realizado, odontograma, radiografias; desconocidas y repetidas afuera). `auth/perfil` suma
  `perfil.secciones_escritura`; `historia` suma `version` a `alerta` y `odontograma` (`updated_at`, o `created_at`; null sin
  marcas). `versionVigente` compara para RF-40. Texto de `403 seccion_no_habilitada` con el nombre de la sección
  (`mensajeNoHabilitada`). Campos agregados: la app ignora lo desconocido (`ignoreUnknownKeys`). Licencia vencida: la sigue
  frenando el middleware (403 `licencia_vencida`, probado).
- T5 hecha (2026-11-22): commit local `519a8cf`. `POST api/salud360/consultas` (`EscrituraController::crearConsulta`,
  cuerpo `paciente_id`, clave en `X-Salud360-Clave`, tipo de envío `consulta_alta`): 422 `validacion` sin clave o sin
  paciente; 403 `seccion_no_habilitada` sin ninguna sección; 403 `no_corresponde` fuera de la cartera; 201
  `{ok, consulta}` (como `ConsultasReglas::paraLaApp`). Fila tipo 5, `activo` 1, `es_foto` 0, edad 0, `edad_mostrar` ''; no
  retoma una en curso ni escribe `medico_infos`. La cartera pasó a `Salud360Controller` (con `FUERA_DE_CARTERA`); CORS acepta
  `X-Salud360-Clave`. Unit 333 tests / 493 aserciones.
- Prueba HTTP de T4 y T5 (2026-11-22), contra la copia local: token de prueba (user 73, nombre «Salud360 104 T4T5 prueba»),
  user 3 con `medico_id_tobb` 43 y licencia id 1 vigente (2027-12-31, `activo` 1), secciones por una línea temporal en el
  `.env` de A (copia 600 y `cmp` al restaurar). Resultados: perfil `[]` sin configurar y `[alerta, odontograma]` con
  « odontograma,Alerta,deudores »; versión en la historia (p1 alerta y odontograma, p3 solo odontograma); alta 201, misma
  clave = misma respuesta sin otra fila, JSON y formulario; licencia vencida y sin vínculo, 403 sin filas;
  `CHECKSUM medico_infos` igual. Limpieza: consultas por el id de la respuesta guardada y envíos por clave
  (`odo:pruebaT5:%`), `AUTO_INCREMENT` de `consultas` 45 y `salud360_envios` 1, token borrado y `AUTO_INCREMENT` de
  `salud360_tokens` 52, user 3 y licencia restaurados exactos (`updated_at` incluido). Foto de la base (método de T3 +
  `AUTO_INCREMENT` de todas las tablas + tokens de turnos) igual antes y después.
- Ojo: la licencia local del user 3 hoy está vencida (`activo` 0, vence 2026-09-30, `updated_at` 2026-11-22 13:21:40):
  para probar hay que ponerla vigente y restaurarla.
- T6 hecha (2026-11-22): commit local `7b75ead`. `PUT pacientes/{id}/alerta` (`alerta` si/no, `alerta_descripcion` → null
  si vacía, `consulta_id` pasa a ser la de referencia) y `PUT pacientes/{id}/odontograma` (`cuadrados`/`circulos` objeto o
  texto JSON, reemplazo entero con `json_encode` como el cast de la web; `tiempo_estimado`/`plan_tratamiento` vacíos = '';
  `consulta_id` solo en la creación). Ambos con `version` (la leída; null si no había) y `forzar` («Enviar igual»):
  `409 conflicto` con `version` y el dato actual. Toda escritura exige `consulta_id` de una consulta listada del médico y
  el paciente (422 si no). Formateadores `HistoriaReglas::alerta/odontograma` (la historia sale idéntica, comparada por
  `cmp` contra la de antes). Ojo: un objeto vacío `{}` se guarda como `[]` (como la web) y la historia lo devuelve null.
- T7 hecha (2026-11-22): commit local `f280ae5`. `POST pacientes/{id}/plan` (fecha de la app, sin completar), `PUT plan/{id}`
  con un solo campo (`fecha`/`completado`/`trabajo_realizar`; tipos de envío `plan_fecha`/`plan_completado`/`plan_texto`),
  `DELETE plan/{id}` físico. Fila inexistente: `404 no_encontrado` «Ese trabajo ya no existe en la web», salvo el reintento
  de un envío aplicado (`EnviosService::pacienteDelEnvio`), que repite su respuesta. `HistoriaReglas::plan`.
- T8 hecha (2026-11-22): commit local `08e2d15`. `POST pacientes/{id}/trabajos`, `PUT trabajos/{id}` (cuatro campos +
  `consulta_id` que pasa a la de la edición + `debe_sin_tocar`/`haber_sin_tocar`), `DELETE trabajos/{id}`; tras cada uno
  `SaldosReglas::cambios` se guarda (con `updated_at`, como el `save` de la web) y la respuesta trae `saldos: [{id, saldo}]`
  de todas las filas por fecha e id. Montos inválidos: 422 «Debe: …» / «Haber: …». `HistoriaReglas::trabajo`. Unit 386 /
  583.
- Prueba HTTP de T6–T8 (2026-11-22): pacientes sin datos reales en cada sección (p2 sin alerta ni odontograma para T6; p3 sin
  plan ni trabajos para T7–T8; no se tocó ninguna fila real). Mismo método que T4/T5 (token «Salud360 104 T6T8 prueba»,
  user 3 y licencia restaurados exactos, `.env` por copia y `cmp`, `AUTO_INCREMENT` de todas las tablas guardados antes y
  vueltos a poner); filas por paciente/id, envíos por clave, la consulta auxiliar de T8 por id. Foto (CHECKSUM + hash de
  `odontogramas` + `AUTO_INCREMENT` + tokens) igual antes y después en las tres; `medico_infos` igual; historia de p1–p3
  idéntica a la de antes de los cambios. T8: alta con fecha anterior reordenó los saldos (C 500.25, A 1500.25, B 1200.25),
  edición movió A al final, haber −250.50 sin tocar aceptado exacto, borrado recalculó; saldos de la respuesta = los de la base.
- Trampas de zsh en los scripts de prueba: `${k:+-H "…"}` pasa un solo argumento (usar arrays); `$K:a…` aplica el
  modificador `:a` (usar `${K}`).
- T9 hecha (2026-11-22): commit local `ec33545`. `POST pacientes/{id}/radiografias` (multipart `imagen`, `titulo`,
  `descripcion`, `consulta_id`) con `RadiografiaSubidaReglas`: orden y textos de B (título/descripción con el Validator de
  Laravel, mensajes en inglés como B; «Debe seleccionar un archivo»; extensión; 10 MB / 50 MB con `round(MB, 2)`; contenido
  por **firma** JPEG/PNG o ZIP/RAR, con «MIME type: …» como B). Guarda como B: `<primera carpeta pública>/radiografias/
  <time>_<uniqid>.<ext original>` (en la copia local, `odontologia/public/radiografias`). `DELETE radiografias/{id}` borra
  fila y archivo (el archivo después de la transacción). Si la escritura no queda, el archivo se borra. Límite del PHP:
  `UPLOAD_ERR_INI_SIZE` y `PostTooLargeException` (en `app/Exceptions/Handler.php`, solo `api/salud360/*`) → `413
  archivo_muy_grande` «El servidor no acepta archivos de ese tamaño». 404 propio «Esa radiografía ya no existe en la web».
  `ubicar()` pasó a `Salud360Controller`. Probado con JPG, PNG, ZIP de 45 MB, imagen de 11 MB, ZIP de 51,5 MB, txt, jpg y
  zip falsos, título de 256 y 140 MB (413); MD5 del archivo subido = el original; base y carpeta (MD5 de cada archivo)
  iguales antes y después.
- T10 hecha (2026-11-22): commit local `71d0e06`: `md/API_SALUD360_ODONTOLOGIA.md` con la sección «Escritura del médico»,
  códigos nuevos, qué escribe y qué no, la migración con `--path` y `SALUD360_SECCIONES_ESCRITURA`. Pasada de punta a punta
  (consulta, alerta con conflicto y versión vigente, odontograma forzado, plan, trabajos con fecha anterior, monto inválido,
  radiografía JPG/ZIP inválido/borrado, sección apagada, licencia vencida, mismas claves dos veces): 29/29; conteos, CHECKSUM,
  hash de `odontogramas`, `AUTO_INCREMENT`, tokens y archivos iguales antes y después. Grep del código de la API: `medico_infos`
  solo en comentarios; DDL solo en la migración aprobada; borrados solo de `plan_tratamiento`, `plan_tratamiento_pagos` y
  `radiografias` (+ los archivos).
- T11 hecha (2026-11-22): commit local `eb67a7f` en la rama **`saldos-por-fecha`** de A (sobre `1b7c5b4`, «sincronizar con
  producción»). `MedicoController`: guardar/actualizar/eliminar `PlanTratamientoPago` recalculan y guardan todos los saldos
  del paciente por fecha e id (en transacción; solo se guardan las filas que cambian) y `listarDeudores` toma la última fila
  por fecha e id. **La regla está copiada** en el controlador (`saldosPorFechaEId`, `ultimaFilaPorPaciente` y ayudantes de
  montos, iguales a `SaldosReglas` + `HistoriaReglas::monto`) para no depender de `salud360-api` y subir un solo archivo;
  al unir las ramas queda duplicada (aceptado). Test `SaldosPorFechaWebTest` (3). Probado con un script que llama a los
  métodos como el user 3 (no hay sesión de navegador: la contraseña es de producción), deshecho por id y `AUTO_INCREMENT`;
  los saldos dieron **idénticos** a la API con el mismo caso (C 500.25, A 1500.25, B 1200.25 → … → B −300.00, A 500.00) y
  Deudores pasó de la fila de id más alto a la última por fecha (1200.25 en vez de 500.25). Base igual antes y después.
  **A producción se sube solo `app/Http/Controllers/MedicoController.php` de la rama `saldos-por-fecha`** (hoy el de B es
  igual al de `main` de A: verificarlo de nuevo antes de subir), con aprobación aparte. La pantalla carga el trabajo
  realizado ordenado por fecha e id (`cargarPlanTratamientoPago`, ya era así); tras agregar con fecha anterior, la tabla
  muestra los saldos nuevos de las otras filas recién al recargar (como hoy).
- Estado de A: `salud360-api` (T2–T10, sin push), `saldos-por-fecha` (T11), `main` con «sincronizar con producción»;
  rama local `respaldo/salud360-api-antes-104`. Con T11 cierra la parte del servidor y la web de la 104.
- T12 hecha (2026-11-22, sin commit): `odontologia/EscrituraOdontologia.kt` (puro). `SECCIONES_ESCRITURA` y
  `seccionesQueEscriben(app, servidor)`; `AccionOdontologia` (códigos = tipos de envío del servidor, con su sección); ids
  `odp-c/p/t/r` (`IdsOdontologiaPropios`, `esPropioOdontologia`); `claveDeEnvio(dispositivo, idLocal, accion, secuencia?)`
  → `odo:<disp>:<id>[.<n>]:<acción>` ≤ 120 (acorta el dispositivo); `EnvioOdontologia` y `EstadoEnvioOdontologia`
  (Pendiente, Enviando, EnEspera(motivo, porPermiso), Rechazado, Conflicto(version), Descartado; serializables) — propio, no
  el `EstadoEnvio` compartido de la HC general (no tiene «Enviando» ni conflicto); `clasificarErrorOdontologia`; textos
  `MOTIVO_*` de la spec; `estadoVisible`, `pendientesDelPaciente`, `seDejaPisar`; `sumarALaCola` (junta solo lo que nunca
  salió: reemplaza alerta/odontograma/campo del plan/fila del trabajo, suma cambios a un alta `odp-` sin salir, la baja de un
  `odp-` sin salir saca todo sin mandar nada); `planDeEnvio(envios, conPermisos)` (orden de carga, el alta de la consulta
  antes que lo que cuelga de ella, bloqueados «falta crear la consulta» / «la consulta no se creó en la web»);
  `datosDeAlerta`; `odontogramaParaLaWeb` (las 52 piezas, inversa de `odontogramaDeLaWeb`); montos
  `aceptarMontoConDecimales` (8 enteros, 2 decimales, coma o punto), `centavosDeEntrada`, `montoParaLaWeb`,
  `montoParaEnviar` (sin tocar = el original exacto); `validarRadiografiaParaEnviar` (orden y textos de B, ZIP/RAR 50 MB,
  firmas). `EscrituraOdontologiaTest` 28 (rojo: 369 errores sin la implementación; un test esperaba que saliera un alta en
  espera de permiso y se corrigió: sale solo con `conPermisos`).
- T13 hecha (2026-11-22, sin commit): `odontologia/ColaOdontologia.kt`: un envío por fila de `paciente_extra`
  (`odontologia`, clave `odo_envio_<clave>`, JSON), `dirty = 0`; `envios`/`observar`/`envio`/`guardar`/`actualizar`/
  `quitar`/`pacientesConEnvios`/`sumar` (en transacción con `sumarALaCola`); una fila ilegible se saltea. Dos consultas nuevas
  en `Pacientes.sq` (compartido, aditivo, **sin cambio de esquema**): `extrasConPrefijo` y `borrarPacienteExtra`. Revisado que
  ningún lector de `paciente_extra` confunde las filas nuevas (todos buscan claves o prefijos propios). `ColaOdontologiaTest` 6
  (rojo: 26 errores), incluido reabrir la base y que lo de la 101 (`registro_clinico`, sigue `dirty`) y la ficha de la 102 no
  cambian.
- T14 hecha (2026-11-22, sin commit): `network/hc/OdontologiaEscrituraApi.kt` (interfaz + `OdontologiaEscrituraApiRemota`):
  los 11 pedidos de T5–T9 con `X-Salud360-Clave`, `CambioDelPlan`, `TrabajoEscritoDto`/`BajaConSaldosDto`/`SaldoWebDto`,
  `tipoDeRadiografia`; radiografía multipart con el campo `imagen`. Cambio compartido mínimo en `HcApiClient` (aditivo, con
  valores por defecto: pediatría y HC general igual): `encabezados` en `pedir`/`post`/`put`/`delete` y `subir`, y
  `campoArchivo` en `subir` (por defecto `archivo`). `version` agregado a `AlertaWebDto` y `OdontogramaWebDto` (102,
  aditivo). `OdontologiaEscrituraApiTest` 12 (rojo: 38 errores; servidor `HttpServer` local): cada pedido, clave, cuerpo JSON,
  multipart, y 409/413 (también en HTML)/422/403/404/red mapeados con `clasificarErrorOdontologia`.
- Batería tras T12–T14: `./gradlew :core:data:jvmTest --rerun` 3155 tests, 0 fallas; `:core:data:compileKotlinWasmJs
  --rerun` ok. Nada de esto está conectado todavía (ni `DataModule` ni la pantalla): eso es T15–T17.
- T15 hecha (2026-11-22, sin commit): `sync/OdontologiaEnvio.kt`. `avisarCambio(paciente)` solo programa (4 s después del
  último cambio, cada cambio vuelve a contar); `enviar(paciente, conPermisos)` con candado (uno a la vez), en el orden de
  `planDeEnvio`, releyendo cada envío (pudo repuntarse), corta en la primera falla; transitorias → reintento 15 s / 1 min /
  5 min / cada 5 min (misma clave); permiso → solo con `alAbrirLaHc` / `alAbrirOIniciar`; `reintentar`, `enviarIgual`
  (`forzar`), `descartar`. Confirmación en **una transacción** con `cola.quitar`: consulta `odp-c` → `odw-c` (la vieja
  `deleted = 1`) y repunta registros, archivos y la cola; plan/trabajo/radiografía `odp-` → `odw-` (y los envíos siguientes de
  ese dato); alerta/odontograma con su versión, y la versión nueva pasa a lo que sigue en la cola del mismo dato; saldos de
  todas las filas que devolvió la web; bajas como `deleted = 1` (la radiografía borra la copia del archivo). Sin API no
  manda; sin ficha, «En espera» (permiso). Los armadores de filas de la web (`filaDeAlertaWeb`, `filaDeOdontogramaWeb`,
  `filaDePlanWeb`, `filaDeTrabajoWeb`, `filaDeRadiografiaWeb`, internos en `OdontologiaBackend.kt`) salieron de `aplicar` y
  los usan la lectura y el motor (misma salida). `OdontologiaEnvioTest` 15 con `runTest` (reloj virtual, sin dormir).
- T16 hecha (2026-11-22, sin commit): `OdontologiaBackend` con `escritura` (API de escritura), `cola` y `seccionesDeLaApp`
  (`SECCIONES_ESCRITURA_APP`, hoy las cinco: **antes de publicar dejar solo las probadas**, plan §7). `seccionesQueEscriben`
  (StateFlow) = perfil (`secciones_escritura`, campo nuevo de `PerfilOdontologiaDto`) ∩ app, actualizado en cada
  `licenciaDelServidor` (un perfil que falla no lo cambia; sin API de escritura, ninguna); `escribe(seccion)`; `soloLectura`
  = ninguna sección escribe (dinámico; el booleano compartido es uno solo, por sección decide `escribe`); `envioPropio =
  true`. La lectura (`aplicar`) no pisa un dato con envío pendiente, enviando, en espera, rechazado o en conflicto
  (`seDejaPisar`), sí lo descartado; guarda `version` (`CAMPO_VERSION`). `DataModule`: `lecturaDeLaWeb = backend != null` (ya no
  `soloLectura`), `ColaOdontologia` registrada. Tests: `OdontologiaBackendTest` +4 (33), `HcBackendsSoloLecturaTest` (odontología
  `true/true/false`), `OdontologiaSinEnvioTest` +1 (7: con las cinco secciones encendidas, `HcApiSync.empujarTodo` no escribe ni
  toca las cabeceras dirty de la 101 y nada de la 101 entra en la cola).
- T17 hecha (2026-11-22, sin commit): `OdontologiaRepository(escritura = EscrituraDelRepositorio(cola, escribe, dispositivo,
  avisar, secuencia))`. En las secciones que escriben (con la lectura de la web): alerta (sin elegir no se manda; versión
  leída) y odontograma (entero, consulta de la creación) sobre `odw-alerta-/odontograma-<ficha>`; plan y trabajo con altas
  `odp-p/odp-t` (con `CAMPO_FICHA`), cambios y bajas de lo de la web (solo lo visible); **trabajo realizado en centavos** en
  esas secciones (debe/haber `Long` = centavos; la pantalla de T18+ tiene que pasarlos así); edición con `consultaId` opcional
  (RF-25) y montos sin tocar exactos (comparando con `debe_web`/`haber_web`); radiografías `odp-r` + archivo `odp-f` validadas
  con las reglas de B (ZIP/RAR); `nuevaConsulta(paciente, medico, fecha)` → `odp-c` cerrada + `CONSULTA_ALTA` (sin ninguna
  sección que escriba, falla). Cada cambio: `cola.sumar` + `avisar`. Las que no escriben siguen como la 102 (falla); sin URL,
  como la 101. `visibleEnLectura` acepta `odp-`. `DataModule` registra `OdontologiaEnvio` (con `fichaConocida` y
  `ArchivoStore`) y arma la escritura del repositorio solo con backend; `App.kt` llama a `alAbrirOIniciar()` con la sesión
  (compartido, una línea). `OdontologiaRepositoryEscrituraTest` 10.
- Batería tras T15–T17: `:core:data:jvmTest --rerun` 3185 / 0 fallas (incluye pediatría y HC general);
  `:especialidades:odontologia:jvmTest --rerun` 149; `:especialidades:clinica:jvmTest --rerun` 38;
  `:core:data:compileKotlinWasmJs --rerun` y `-Pentorno=dev :composeApp:compileKotlinWasmJs --rerun` ok.
- T18 hecha (2026-11-22, sin commit; prueba en devWeb pendiente): reglas puras en `odontologia/EscrituraEnPantalla.kt`
  (`EstadoDeEscrituraHc`, `estadoDeEscrituraHc`, `textoDePendientes` «Todo enviado a la web» / «N cambios sin enviar»,
  `seccionEnSoloLectura`, `etiquetaDeSeccion` «Solo lectura» por tarjeta cuando otra escribe, `estadoDeLaAccion`) y en
  `hcgeneral/SoloLecturaDeLaWeb.kt` (`CabeceraDeConsulta.PENDIENTES_DE_ENVIO` con `escribeAlguna`; `edicionConLaWeb`: odontología
  con la web nunca cierra, reabre ni anula, RF-11). `features/hc` (compartido, aditivo): interfaz `EscrituraDeLaHc` (observar,
  nuevaConsulta, alAbrir) en `EspecialidadRegistry` + `EspecialidadContribution.escritura: Scope.() -> EscrituraDeLaHc`
  (`HcModule` la arma); `ConsultaViewModel` recibe el registry (último parámetro, opcional) y `ConsultaUi.escritura`;
  `ConsultaScreen`: la cabecera muestra los envíos que faltan en lugar del candado y no muestra el aviso de solo lectura si
  escribe alguna sección. Módulo: `EscrituraDeLaHcOdontologia`, `rememberSeccionesQueEscriben`, `rememberEnvios`,
  `EstadoDeEnvioVista`; `rememberEntorno(ctx, seccion)` decide por sección y pone la etiqueta; los estados se rearman si cambia
  qué escribe; la alerta y el odontograma muestran el estado de su envío. Sin secciones: la 102 igual (test); sin URL: la 101.
- T19 hecha (2026-11-22, sin commit; prueba en devWeb pendiente): `AlLlegarConNuevaConsulta.CREAR_PROPIA` (`creaPropia`),
  `UnaALaVez` (doble toque = una), `listaDeConsultasDeOdontologia` lista la `odp-c` del médico primero con «Falta enviar»
  (RF-14). `HistoriaClinicaViewModel`: `estadoDeEscritura`, `creandoConsulta`, `nuevaConsultaPropia`, `escribeAlgunaAhora` y
  `alAbrir` al abrir la HC; `HistoriaClinicaScreen`: con alguna sección que escribe, «Nueva consulta» crea (botón quieto mientras
  crea), si no, la vista de la 102. Sin «continuar» (la `odp-c` es cerrada) ni cerrar/anular (`edicionConLaWeb`).
- T20 hecha (2026-11-22, sin commit; prueba en devWeb pendiente): montos de pantalla en `EscrituraEnPantalla.kt`
  (`aceptarMontoDeEntrada`, `valorDeEntrada`, `saldoDeEntrada`, `textoInicialDeMonto`, `valorDeEdicion`: sin tocar = el original
  exacto, también negativo). `EstadoTrabajos(conDecimales)` (= la HC se lee de la web, `EntornoDeSeccion.conLaWeb`): 2 decimales
  con coma, centavos al repositorio, edición con la consulta desde la que se edita (RF-25), teclado decimal; sin la web, enteros
  (la 101). Plan y trabajo muestran el estado de envío de cada fila; el plan ya cambiaba cada campo por separado.
- Batería tras T18–T20: `:core:data:jvmTest --rerun` 3197 / 0; `:especialidades:odontologia:jvmTest --rerun` 153 / 0;
  `:especialidades:clinica:jvmTest --rerun` 38 / 0; `-Pentorno=dev` `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`,
  `compileAndroidMain`, `compileKotlinIosSimulatorArm64` (cada uno `--rerun`) ok.
- T21 hecha (2026-11-22, sin commit; prueba en devWeb pendiente): `EstadoRadiografias(conLaWeb)` valida con
  `validarRadiografiaParaEnviar` (textos y orden de B, ZIP/RAR hasta 50 MB) y muestra el texto del rechazo de validación del
  repositorio; si no entra en el dispositivo, el aviso de la 101 (RF-23b). `rememberSelectorDeImagen(..., conComprimidos)`:
  `tiposDeRadiografia` (+ `.zip`/`.rar` en web, + `application/octet-stream` en Android, `UTTypeZIP` + rar por extensión en
  iOS); galería y cámara siguen con imágenes. Cada radiografía muestra su estado. El odontograma ya escribía (T16/T17).
- T22 hecha (2026-11-22, sin commit; prueba en devWeb pendiente): `AccionDeEnvio`, `accionesDeEnvio` (rechazo → Reintentar /
  Descartar; conflicto → Ver lo de la web / Enviar igual), `clavesDeLaAccion` (Reintentar lo bloqueado por una consulta no creada
  reintenta también su alta, RF-16), `ocultaAlDescartar` en `EscrituraEnPantalla.kt`; `OdontologiaEnvio.descartar` deja inactiva
  (sin dirty) la fila `odp-` cuya alta se descarta. Módulo: `EnvioDeDato`/`EnvioDelDato` (estado + botones) en las cinco
  secciones; Descartar y Ver lo de la web descartan y releen la web (`traerConsultas(forzar = true)`, con el médico de la
  consulta en `EntornoDeSeccion.medicoId`) y recargan la sección. Sin confirmación al descartar (la spec no la pide). RF-41: el
  404 llega como rechazo con el texto de la web («Ese trabajo ya no existe en la web») y Reintentar/Descartar; la fila queda con
  la marca «Ya no figura en la web» de la 102 (no se borra).
- Batería tras T21–T22: `:core:data:jvmTest --rerun` 3202 / 0; `:especialidades:odontologia:jvmTest --rerun` 159 / 0;
  `:especialidades:clinica:jvmTest --rerun` 38 / 0; `-Pentorno=dev` `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`,
  `compileAndroidMain`, `compileKotlinIosSimulatorArm64` (cada uno `--rerun`) ok.
- RF-41 corregido (2026-11-22, a pedido del usuario): `Rechazado(motivo, yaNoExiste)` (404 / `no_encontrado`). Al
  descartarlo (`ocultaAlDescartar` → `OdontologiaEnvio.descartar`) o al releer sin la fila (`OdontologiaBackend.marcar`) la fila
  queda inactiva (sin borrarse, sin dirty), sin la marca «Ya no figura en la web», y su envío pasa a descartado.
- T23 hecha (2026-11-22, sin commit): `HcOdontologiaEscrituraE2ETest` (repos, jvmTest; se saltea sin propiedades). Recorre
  con el motor real: consulta (y la misma clave dos veces = una), alerta, plan (alta, completado, fecha, texto, baja), trabajos
  (fecha anterior con saldos 500.25/1500.25, respuesta perdida reintentada con la misma clave sin duplicar, edición, bajas),
  odontograma con conflicto y «Enviar igual», radiografías PNG y ZIP inventadas (bytes iguales al bajar) y sus bajas, sección
  `radiografias` apagada en el `.env` → «En espera: sección no habilitada» hasta reintentar con permisos.
- Cómo correr `HcOdontologiaEscrituraE2ETest` (solo copia local, nunca producción; scripts en `/tmp/odo-t23/`, se pierden):
  1. Fotos antes: `/tmp/odo_snap.sh`, `/tmp/odo_disco.sh`, conteo + `CHECKSUM` de `tobb.salud360_tokens` (`AUTO_INCREMENT` 52).
  2. Copia 600 del `.env` de A (`odontologia/odontologia/.env`). `preparar.sql`: respaldo en la base aparte
     `salud360_t23_respaldo` (user 3, licencia, DNI del paciente 3, su odontograma, `AUTO_INCREMENT` de todas las tablas);
     user 3 `medico_id_tobb` 43, licencia vigente, paciente 3 (sin alerta, plan ni trabajos) con un DNI inventado. Después,
     **aparte** (el `my()` con `grep -v` devuelve 1 y corta un `&&`): agregar al `.env` la línea
     `SALUD360_SECCIONES_ESCRITURA=` con las cinco y comprobarla con `auth/perfil`.
  3. Token del médico (user 73) con `/tmp/s360_tokens.php` en un archivo 600.
  4. `./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaEscrituraE2ETest*'` con `.odontologia`,
     `.token` (`$(cat archivo)`), `.dni`, `.escritura=si` y `.env=<ruta del .env de A>` (propiedades nuevas en
     `core/data/build.gradle.kts`).
  5. `restaurar.sh`: borra lo creado por id ≥ `AUTO_INCREMENT` guardado (y envíos por clave `odo:e2e104%`), vuelve el
     odontograma, user 3, licencia y DNI (con `updated_at`) y los `AUTO_INCREMENT`; `.env` desde la copia + `cmp`; borrar la base
     de respaldo, los tokens por `nombre` (+ `AUTO_INCREMENT` 52) y el archivo del token. 6. Fotos después y `diff`.
- Corrida del 2026-11-22: el 1.º intento cortó en la precondición (faltaba la línea del `.env` por el `&&`; no escribió nada);
  el 2.º falló en el paso del odontograma (clave inventada con formato inválido, 422) después de escribir: se restauró y
  la base quedó igual a la foto; el 3.º, verde (20 envíos registrados, ninguno duplicado). Al final: base (CHECKSUM + hash de
  `odontogramas` + `AUTO_INCREMENT`), disco, `.env` y tokens iguales a los de antes.
- Batería: `:core:data:jvmTest --rerun` 3205 / 0; `:especialidades:odontologia:jvmTest --rerun` 159 / 0.
- T24 preparada (2026-11-22): lista única en `specs/104-hc-odontologia-escritura/tasks.md` (T24, **pendiente del
  usuario**). Scripts fuera del repo en `/tmp/salud360-104-prueba/` (**no se corrieron**; se pierden al reiniciar): `preparar.sh`
  (escenario de la 102 con «Paciente Prueba» DNI 99000999, respaldo en la base `salud360_104_respaldo`, copia 600 del `.env`
  en `env.original`, ninguna sección), `secciones.sh <lista>` (línea `SALUD360_SECCIONES_ESCRITURA` desde la copia; la app la
  lee al iniciar sesión), `web-saldos.sh poner|sacar` (el `MedicoController` de `saldos-por-fecha` sin cambiar de rama),
  `escenarios-extra.sql` (conflicto desde la web, fila borrada, licencia vencida, fuera de cartera, envíos), `restaurar.sh`
  (filas nuevas por id, `salud360_envios`, archivos subidos desde la app, `.env`, `MedicoController`, y compara base, disco,
  `.env` y git), PNG, ZIP y RAR inventados, `LEEME.txt`.
- T25 parcial (falta T24): lista de producción en `plan.md` §9 (no ejecutada): verificar MD5 de producción contra `283b115`
  (y `MedicoController` = `main` de A, b2a9ad34…) → migración `salud360_envios` sola con `--path` → 16 archivos de código de
  `git diff --name-status 283b115 salud360-api` (tests y `md/` no) → `MedicoController.php` de `saldos-por-fecha` (fd6a49f0…)
  → `SALUD360_SECCIONES_ESCRITURA=alerta` + `config:cache` → medir límites de subida (Q2) → app con
  `SECCIONES_ESCRITURA_APP = listOf("alerta")` y la línea `salud360.entorno.release.hc.odontologia` (hoy no existe) → sumar
  secciones de a una (RF-3).
- Spec 104 — propuesta para AGENTS.md (no escrita, decide el usuario): «Odontología escribe en la web por sección (spec 104):
  cola propia `ColaOdontologia` en `paciente_extra` (`odo_envio_*`, dirty 0) y motor `OdontologiaEnvio` (no `HcApiSync` ni
  `SyncEngine`); qué escribe = `SECCIONES_ESCRITURA_APP` ∩ `secciones_escritura` del perfil; `features/hc` lo ve por
  `EscrituraDeLaHc` (`EspecialidadContribution.escritura`). Nunca enviar desde el autoguardado.»
- 2026-11-30: verificado por el usuario que la API de la 104 **no está en producción** (las rutas de escritura dan 404).
- T23b hecha (2026-11-30): commit local `eed4626` en `salud360-api` (sin push). Esquema REAL local: `pacientes` (int unsigned
  `id`; NOT NULL sin default: `nombre`, `apellido`, `dni` int, `telefono`, `domicilio`, `mail`, `fecha_nacimiento` **date**,
  `obra_social`, `numero_afiliado`, `obra_social_plan`, `obra_social_foto`, `sexo`, `nombre_familiar`, `telefono_familiar`,
  `cantidad_hermanos` int, `localidad`, `activo` int; `created_at`/`updated_at` NULL) y `medico_pacientes` (bigint `id`;
  `medico_user_id`, `paciente_id`, `activo` int NOT NULL sin default; timestamps NULL); coinciden con la migración de A. Sin
  índice único por DNI; `sql_mode` estricto (`NO_ZERO_DATE`). En la base, `sexo` es `M`/`F`. B (`altaPaciente`) usa
  `strtoupper` (no pasa a mayúscula letras con tilde: «MARíA») y no pone en mayúsculas `obra_social` ni `telefono`.
  - `FichaPacienteReglas` (`datos`, `problema`, `decidir`, `filaNueva`, `esVacio`, `camposACompletar`, `decidirEnvio`,
    `mensajeAmbigua`) + `FichaPacienteService` (`GET_LOCK('s360_odo_dni_<dni>')`, transacción de `EnviosService`, tipo `ficha`;
    la clave se decide por DNI y se registra la ficha resultante: `EnviosService::aplicar` suma `$decidir` opcional y
    `paciente_id` en el resultado) + `POST pacientes` (`EscrituraController::crearFicha`) + doc. Respuesta `201 creada` /
    `200 asignada` (con `completados`) / `200 existente`, ficha como `CarteraReglas::ficha`; `409 paciente_ambiguo`,
    `422 dni_invalido`/`validacion`, `403 seccion_no_habilitada`, `503 ocupado`. Una asignación desactivada se reactiva.
  - Tests: `Salud360FichaPacienteReglasTest` 32 (rojo: 32 errores sin la clase; verde); suite Unit 427 / 677.
  - Curl (scripts en `/tmp/odo-t23b/`, se pierden): 22/22 — crear (fila con el formato de B), misma clave = misma respuesta
    y una ficha/asignación, misma clave con otro DNI 422, existente sin tocarla, de otro médico con vacíos (completa solo
    vacíos; no pisa nombre/domicilio/afiliado ni DNI; misma clave no reescribe), asignación desactivada reactivada, dos fichas
    409 sin escribir, DNI 99999/letras/corto 422, sin apellido 422, clave inválida 422, sin secciones 403. Restaurado: filas
    por id (≥ `AUTO_INCREMENT`) y envíos por clave (`odo:t23b%`), `AUTO_INCREMENT`, user 3 y licencia con `updated_at`,
    `.env` (`cmp`), token borrado (+ `AUTO_INCREMENT` 52). Conteos y `CHECKSUM` de `pacientes`, `medico_pacientes`,
    `medico_infos`, `consultas` iguales; foto completa (método de T3) y disco iguales.
  - Los scripts `/tmp/odo_snap.sh`, `/tmp/odo_disco.sh` y `/tmp/s360_tokens.php` se habían borrado (reinicio): rehechos
    iguales. La primera preparación corrió sin foto previa: se restauró exacto (user 3 y licencia vueltos a sus valores y
    `updated_at`) y se preparó de nuevo con la foto.
  - Producción (plan §9) suma `FichaPacienteService.php` y `FichaPacienteReglas.php` (y el test, que no se sube).
- Fecha `1000-01-01` de la cartera (decisión 2026-11-30, lo mínimo): **solo en la app**. `fechaDeLaFicha` (`FichaOdontologia.kt`)
  trata `1000-01-01`/`0000-00-00` como vacía y `completarConFicha` ya no la pone como fecha del paciente (nunca pisaba la de
  turnos). `CarteraReglas::ficha` de A no se tocó (sin commit en A).
- T23c hecha (2026-11-30, sin commit): `FichaOdontologia.kt` (puro: `QueHaceNuevaConsulta`/`queHaceNuevaConsulta` —vinculado →
  consulta; `SIN_FICHA`, `YA_NO_VINCULADO` o sin poder preguntar → ficha + consulta; DNI inválido, varias fichas o sin secciones
  → la vista de la 102—, `fichaParaEnviar`, `DATO_FICHA`, `IdsFichaPendiente` `odp-alerta-<p>`/`odp-odontograma-<p>`,
  `fichaVigente`, `avisoDeLaFicha`, `TEXTO_FICHA_PENDIENTE`, `CODIGO_FICHA_PENDIENTE`, motivos «falta crear la ficha» / «la ficha no
  se creó»). `AccionOdontologia.FICHA` (`ficha`); `planDeEnvio`: la consulta con `DATO_FICHA` espera su ficha (que sale antes) y lo
  que cuelga de ella hereda el motivo; `clavesDeLaAccion`: Reintentar va a ficha + alta + dato, Descartar a toda la cadena;
  `paciente_ambiguo` = rechazo. `ColaOdontologia`: `filaDeEnvio`/`enviosDeExtras` (top-level). API `crearFicha` (`POST pacientes`).
  Motor: la ficha primera (los datos del paciente al enviar); al confirmar, en la transacción: vínculo (`hc_paciente_id`, dirty 0,
  borra el descartado), alerta/odontograma provisorios → ids de la ficha y `ficha` en las filas `odp-` vacías. Repositorio:
  `nuevaConsulta(crearFicha)` (una ficha por paciente), lectura y escritura con la ficha en camino (filas `odp-` sin número). Backend:
  sin ficha y con la ficha en camino, `ficha_pendiente` con el aviso de RF-79 (o «No se pudo crear la ficha…: <motivo>»). Lista de
  consultas: también con la ficha en camino. Módulo: `EscrituraDeLaHcOdontologia.nuevaConsulta` decide con `vinculoPorDni` (recibe
  `PacientesHcRepository`); `features/hc` (aditivo): `nuevaConsultaPropia(onAbierta, onSinCrear)` abre la vista de la 102 si no se crea.
  - Tests: `FichaOdontologiaTest` 11, `OdontologiaEnvioTest` +4, `OdontologiaRepositoryEscrituraTest` +2, `OdontologiaBackendTest` +1,
    `OdontologiaEscrituraApiTest` +1; `EscrituraOdontologiaTest` suma `ficha` a la lista de códigos.
  - E2E `creaLaFichaDelPacienteNuevoConNuevaConsulta` (propiedad nueva `salud360.test.hc.odontologia.dni.nuevo`, DNI inventado sin
    ficha), corrido UNA vez, verde: ficha 1 sola con dos «Nueva consulta», aviso de RF-79, ficha creada (PRUEBA / FICHA NUEVA E2E,
    1990-05-10, asignada al user 3), vínculo guardado dirty 0, 2 consultas y la alerta, misma clave = misma ficha. Restaurado como en
    T23b (`/tmp/odo-t23c/`, borra también `consultas` y `alerta_medica` ≥ AUTO_INCREMENT): base (foto de T3), disco, `.env`, tokens
    iguales.
  - Batería: `:core:data:jvmTest --rerun` 3225 / 0; odontología 159 / 0; clínica 38 / 0; `-Pentorno=dev` `:features:hc:compileKotlinJvm`,
    `:composeApp:compileKotlinWasmJs`, `compileAndroidMain`, `compileKotlinIosSimulatorArm64` ok. El `devWeb` contra producción
    (PID 72351, :8080) siguió andando (200); ojo: el `Entornos.kt` generado quedó con `dev` por la compilación (el bundle servido no
    cambió; al reiniciar ese `devWeb` se regenera con release).
- T23d hecha (2026-12-01; RF-75 cambia: la ficha ya en la cartera también se completa solo en lo vacío; RF-75b nuevo):
  - Servidor: commit local `4155fed` en `salud360-api` (sin push): `FichaPacienteReglas::completaVacios` (asignar y existente),
    `FichaPacienteService::completar` (sin `UPDATE` si no hay vacíos), `existente` devuelve `completados`; doc. Unit 428 / 681.
    Curl 6/6 (`/tmp/odo-t23d/`): en la cartera con vacíos completa solo esos y no agrega asignación, misma clave no reescribe, ficha
    completa sin `UPDATE` (`updated_at` igual). Restaurado: base (foto de T3), `CHECKSUM` de pacientes/medico_pacientes/medico_infos/
    consultas, disco, `.env`, tokens iguales.
  - App (sin commit hasta el commit de la spec): `AccionOdontologia.COMPLETAR_FICHA` (`completar_ficha`, el mismo `POST pacientes`),
    `EXTRA_FICHA_COMPLETADA` (`odo_ficha_completada`, `paciente_extra`, dirty 0) y `completarFichaAntes` en `FichaOdontologia.kt`.
    `nuevaConsulta` de un paciente vinculado sin la marca ni otro completado en la cola lo encola antes de la consulta, que no lo
    espera. Motor: lo manda con los datos del paciente; un rechazo no corta lo demás; al confirmar o descartar (y al confirmar una
    ficha creada) deja la marca; no cambia nada del paciente. UI: si se rechaza, «Ficha del paciente en la web» con Reintentar /
    Descartar en la tarjeta de la alerta (`CompletadoDeLaFicha`; decisión propia: no es de ninguna sección).
  - Tests: `FichaOdontologiaTest` +2, `OdontologiaEnvioTest` +3, `OdontologiaRepositoryEscrituraTest` +2 (y una existente con la marca),
    `EscrituraOdontologiaTest` (código `completar_ficha`). E2E `completaLaFichaDelPacienteVinculadoUnaVez` (propiedad
    `salud360.test.hc.odontologia.dni.completar`; ficha de prueba DNI 99000402 preparada por SQL) + la ficha nueva verifica la marca;
    corrido una vez (3 tests, verde; `/tmp/odo-t23d-e2e/`): telefono y fecha completados, nombre sin tocar, 8 envíos sin duplicar.
    Restauración igual (base, disco, `.env`, tokens).
  - Batería: `:core:data:jvmTest --rerun` 3233 / 0; odontología 159; clínica 38; Unit de A 428 / 681; `-Pentorno=dev`
    `:composeApp:compileKotlinWasmJs`, `compileAndroidMain`, `compileKotlinIosSimulatorArm64` ok.
- T23e hecha (2026-12-01, RF-79b): `OdontologiaBackend.traerConsultas` con `SIN_FICHA` (o con la ficha del paciente nuevo en
  camino) devuelve ninguna consulta sin motivo: la HC se ve vacía («Todavía no hay consultas de odontología en la web»).
  `avisoDeLaFicha` solo da texto si la web rechazó la ficha. DNI inválido, varias fichas, ya no vinculado y los de la lectura
  siguen igual. `core:data` 3234 / 0, odontología 159 / 0; composeApp sin compilar (el devWeb contra producción sigue en :8080).
- T23f hecha (2026-12-01, RF-3/RF-3b/RNF-8: sin habilitación por sección):
  - Servidor: commit local `adfe3e7` en `salud360-api` (sin push). Fuera `secciones_escritura` de `config/salud360.php`,
    `EscrituraReglas::secciones/habilitada/algunaHabilitada/mensajeNoHabilitada` y todo `403 seccion_no_habilitada`;
    `auth/perfil` devuelve `EscrituraReglas::seccionesQueEscriben()` (las cinco, en código); `envioDelPaciente`/`envioDeLaFila` sin
    el parámetro de sección; doc. Unit 419 / 671. Curl 13/13 (`/tmp/odo-t23f/`) con el `.env` **sin** la variable: perfil con las
    cinco, consulta, alerta, odontograma, plan (alta, cambio, baja), trabajo (alta, baja), radiografía (alta, baja) y ficha.
    Restaurado: base (foto de T3 + `CHECKSUM` de 9 tablas), disco, `.env` (no se tocó), tokens iguales.
  - App: fuera `SECCIONES_ESCRITURA_APP`, `seccionesQueEscriben(app, servidor)` y `MOTIVO_SECCION_NO_HABILITADA`.
    `OdontologiaBackend.seccionesQueEscriben` = las cinco con API de escritura (el perfil no decide), `soloLectura` = sin API.
    `clasificarErrorOdontologia`: `404`/`405` sin código y `403 seccion_no_habilitada` (servidor viejo) → «En espera: la web
    todavía no acepta cambios desde la app» (permiso); `404 no_encontrado` sigue siendo RF-41. E2E sin el escenario de sección
    apagada ni la propiedad `.env`. `core:data` 3235 / 0, odontología 159 / 0; `core:data` y odontología compilan web/Android/iOS.
  - Los scripts de `/tmp/salud360-104-prueba/` ya no existen (reinicio): para T24 hay que rehacerlos sin `secciones.sh`.
- C3 (2026-12-05, bug del usuario contra producción: «al editar un trabajo recién agregado dice que ya no existe»): la pantalla se
  queda con el id `odp-` y el motor lo borra al confirmar. Arreglo: `PREFIJO_REEMPLAZO` (`odo_reemplazo_<odp>` → `odw-…`,
  `paciente_extra`, dirty 0) que anota `OdontologiaEnvio` al confirmar filas y consultas; `OdontologiaRepository.filaActiva`/`idVigente`
  y `encolar` lo usan; `sumarALaCola` junta con un alta sin salir solo PLAN_TEXTO, PLAN_FECHA y TRABAJO_EDITAR. 5 tests en
  `OdontologiaEnvioTest`; `core:data` 3240 / 0, odontología 159 / 0. Ojo para el futuro: cualquier operación nueva sobre un id que
  venga de la pantalla tiene que pasar por `filaActiva`/`idVigente`.
- Siguiente: T24 (prueba manual del usuario; sumar el paciente sin ficha y el completado) y T25.

## Spec 103 (Deudores de odontología)
- Spec (28 RF), plan y 15 tareas aprobados el 2026-12-05; todas seguidas. Servidor en A, rama `salud360-api` (commits locales, sin push).
- T1 (2026-12-05, sin cambios en A). Índices de la base local: `consultas` solo PRIMARY y `paciente_id` (**sin índice en
  `medico_id`**); `plan_tratamiento_pagos` PRIMARY, `paciente_id`, `consulta_id` (FK `ON DELETE SET NULL`); `medico_pacientes`
  solo PRIMARY (la cartera ya hacía un recorrido completo desde la 102). Sin índices nuevos: el pedido usa filas por
  `paciente_id` y consultas por PRIMARY. Foto de partida: `plan_tratamiento_pagos` 6, `consultas` 27, `pacientes` 3,
  `medico_pacientes` 3, `medico_infos` 1; `salud360_tokens` 31 (AUTO_INCREMENT 52). Unit 419 / 671.
  - Datos inventados (`/tmp/odo-103/preparar.sql`, se pierde al reiniciar): 8 fichas 99000601–608 del user 3 (una con la
    asignación inactiva, una inactiva), consultas del médico (tipo 5 y tipo 1 «ortodoncia»), del «otro médico» (`medico_id`
    999998, no existe), una consulta borrada (fila queda sin consulta), fila sin consulta, a favor, saldada, empate. Limpieza
    por id ≥ AUTO_INCREMENT respaldado (base `salud360_103_respaldo`) + user 3 y licencia con `updated_at`.
  - Ojo: `debe`/`haber`/`saldo` son `decimal(10,2)`: un saldo 0,004 o 0,005 no existe en la base; esos casos solo en el test puro
    (con centavos, el total siempre es exacto).
- T2 (commit `7a81b80`): `DeudoresReglas` (`filasDelMedico`, `deudaDelPaciente`, `esDeudor`, `ordenar`, `cortar`, `listado`;
  `TOPE` 1000; reusa `SaldosReglas::saldoFinal`). `Salud360DeudoresReglasTest` 14 (rojo → verde).
- T3 (commit `3dc176c`): `DeudoresController::index` + `Route::get('deudores')` en el grupo de lectura. Un JOIN con filtro por
  `consultas.medico_id` hacía que MySQL recorriera toda `consultas` (EXPLAIN): se cambió a dos consultas con índices
  existentes. Curl: P2 1300.50 (2026-10-05), empate A 700.00, B 700.00, y el paciente 1 que ya estaba (40.00); cantidad 4, total
  2740.50. `deudores` no escribió nada (CHECKSUM de 7 tablas igual entre pedidos); 401 `sin_token`, 403 `licencia_vencida`, 403
  `medico_no_vinculado`, 429 `demasiados_pedidos`.
- T4 (commit `8afe712`): `HistoriaReglas::trabajo($fila, $consultasDelMedico = null)` suma `del_medico` solo si recibe el
  conjunto (historia); las respuestas de escritura de la 104 no lo traen (la app tiene que tratar como del médico lo que ella
  misma confirmó: anotarlo en T5/T6). `historia` de 3 pacientes idéntica a la del código anterior salvo `del_medico`. Doc md.
  Unit 435 / 701.
- Restauración tras T3/T4: base (foto de T3 de la 104 + CHECKSUM de 5 tablas), disco, `.env` (`cmp`), tokens iguales.
- Producción (103, A): código `A app/Http/Controllers/Api/Salud360/DeudoresController.php`, `A app/Services/Salud360/Reglas/
  DeudoresReglas.php`, `M app/Http/Controllers/Api/Salud360/PacienteController.php`, `M app/Services/Salud360/Reglas/HistoriaReglas.php`,
  `M routes/api.php`; tests (no se suben) `Salud360DeudoresReglasTest`, `Salud360HistoriaReglasTest`; doc `md/API_SALUD360_ODONTOLOGIA.md`.
  Sin migración. Ojo: `PacienteController`, `HistoriaReglas` y `routes/api.php` también los cambió la 104: subir la versión final.
- T5–T9 (app, sin commit todavía): `DeudoresDto`/`DeudorDto`, `TrabajoWebDto.delMedico`, `OdontologiaApi.deudores()` (por
  omisión lanza 404, así las falsas de los tests compilan; la guarda «solo lecturas» suma `deudores`). Reglas puras en
  `odontologia/DeudoresOdontologia.kt` (reusa `normalizarNombre` y `montoParaMostrar`). `DeudoresGuardados` (Settings, clave
  `odo_deudores_<hash URL>_<medicoId>`, guarda también servidor y médico). Marca en `campos`: `del_medico` «1»/«0» +
  `del_medico_de` (médico de la sesión); lo que confirma `OdontologiaEnvio` se marca del médico de su consulta.
  `OdontologiaRepository.observarDeTusTrabajos` (incluye bajas pendientes en «Hay cambios sin enviar»). `DeudoresRepository`
  (`estado`, `traer`, `alVolver`, `abrir`, `observarMarcas`), registrado en `DataModule` solo con URL de odontología.
  Agregado aditivo `PacientesHcRepository.pacienteDeFichaPorDni` (vinculado con esa ficha → ese; si no, `emparejarFicha`; un
  paciente de la app ya vinculado con **otra** ficha del mismo DNI no se toma: copia propia). `abrir` sin consultas locales lee
  una vez las de la web (`backend.traerConsultas`) y si no hay, la HC. Tests: core:data 3283, odontologia 160, clinica 38, en
  verde; core:data compila wasmJs/Android/iOS.
- T10–T13 (app, sin commit): `puedeVerDeudores` (core/data, médico + `odontologia` visible + `DeudoresRepository` registrado);
  `MainShell`: `Rutas.DEUDORES` + ítem «Deudores» (ícono Payments) después de «Pacientes», ruta cerrada para otros roles.
  Módulo: `EstadoDeudores.kt` (`vistaDeDeudores` pura, `PantallaDeudores`, `DatosDeudores`) y `DeudoresScreen.kt`; al entrar
  siempre llama `alVolver` (sin paciente abierto = `traer` con el minuto), así la vuelta de consulta/HC aplica RF-33. Tap →
  `consulta/{id}` o `hc/{p}/odontologia`. «Actualizado el …» solo junto a un motivo. `TrabajoRealizadoSeccion`: línea «De tus
  trabajos» (`lineaDeTusTrabajos`) solo con la web y `ctx.medicoId` (la vista sin consulta no la muestra). Tests: core:data 3284,
  odontologia 167, clinica 38; módulos compilan JVM/wasm/Android/iOS; devWeb reiniciado contra producción (200, 4 URLs prod).
- T14 (parcial): `HcOdontologiaDeudoresE2ETest` (solo lectura; compara `GET deudores` con la regla sobre la `historia` de cada
  deudor, abre el primero y compara «De tus trabajos»; propiedades `salud360.test.hc.odontologia.deudores` y `.deudores.no`)
  en verde una vez contra la copia local con `/tmp/odo-103/preparar.sql`; token 52 creado y borrado (AUTO_INCREMENT 52);
  `restaurar.sh`; foto, disco, tokens y `.env` iguales (`/tmp/odo-103/t14/`). Falta la prueba manual del usuario: lista en
  `specs/103-hc-odontologia-deudores/tasks.md`, bajo T14 (contra producción, después de subir la API).
- T15: lista de producción en `plan.md` §6.4 (no ejecutada): verificación del `MedicoController` (MD5 de `eb67a7f` y de
  `main`), MD5 de los tres archivos de la 104 que la 103 pisa (si no coinciden, PARAR), respaldo, 5 archivos con su MD5,
  `route:clear`, prueba y rollback; la app recién después. Sin migración ni `.env`.
- Siguiente: el usuario sube la API (§6.4) y hace la prueba manual; después, publicar la app con confirmación.


## Spec 008 (licencia vencida sin acceso, transversal; webs + app)

- A, rama `licencia-vencida` desde `main` (Laravel 5.8.38). Ningún archivo de la 008 está en `main..salud360-api` ni en
  `main..saldos-por-fecha`. Commits: `e4cea90` (T2 `App\Services\Licencia\LicenciaWebReglas` + `LicenciaWebReglasTest`, 8
  tests, rojo → verde), `33d9e62` (T3 `LicenciaDelMedico`, `usuarioMedico` revisa cada pedido, `LoginController::authenticated`/
  `redirectPath`, `RedirectIfAuthenticated` y `ResetPasswordController::redirectPath`), `5323907` (T4 `licencia_expirada` sin
  `Auth::user()`, con «Iniciar sesión»; en `plantilla_medico` un vigía sobre `XMLHttpRequest` (no `ajaxError`: la plantilla carga
  varias copias de jQuery) → 403 `licencia_vencida` a `/licencia_expirada`, 401 a `/login`, con `url()` por la subcarpeta local),
  `0dbf55d` (T5 `SoloAdministrador` por clase en las 4 rutas, sin tocar `Kernel.php` ni `usuarioAdmin`; `updateExpLicencia` con fecha
  posterior a hoy → `activo = 1`). Unit 9/40. `RegisterController` sigue con `date_default_timezone_set` (fuera del alcance).
- T6: `/tmp/lv008/http.sh` (curl con cookie jar, contraseña temporal solo en /tmp, ya borrada): 50/50. Datos `preparar.sql`
  (usuarios lv008-*@ejemplo.test), `reset.sh`, `restaurar.sh` (por AUTO_INCREMENT respaldado). Foto, disco y `.env` iguales.
  Ojo: el GC de sesiones de Laravel (lottery 2/100) borró las sesiones vencidas de `storage/framework/sessions` durante la prueba.
- A quedó en `salud360-api` (la API local sirve desde el árbol de trabajo).
- T7 (A `salud360-api`, `a13298b`): `LicenciaReglas` inactiva = vencida siempre; `LicenciaAdminReglas::aGuardar` (vence > hoy y
  distinto del anterior reactiva una inactiva; si estaba activa y llega `activo` 0, manda lo explícito), usado en
  `LicenciaController::guardar`; doc. Unit 441/710. Curl local (médico 3 / token 73, admin de turnos user 2): inactiva en la
  ventana → 403; PUT a futuro → activa; restauración exacta (foto, disco, tokens AI 52, `.env`).
- T8–T12 (app, sin commit): `SinLicencia` bloquea y en `combinarEstadosDeLicencia` va antes que la vigente; D25 cuenta
  `SinLicencia` como vencida. Tests de la 004/102 invertidos (en `LicenciaDelServidorTest` y `AuthRepositoryLicenciaServidorTest`:
  sin_licencia_*, restaurar_/login_/refrescarPerfil_ sin licencia, odontologia_sin_fila_*, con_dos_hc_*; el de «refresco de
  restaurar usa la decisión del servidor» pasó a odontología vigente). `HcApiClient.alRechazarLicencia`,
  `AuthRepository.revisarLicencia()` (sin memoria; cierra solo con respuesta concluyente), `sync/RevisionDeLicencia` (anti-rebote
  1 min, 30 min solo en primer plano, destraba la cola de la HC que vuelve a estar vigente); registrada en `DataModule` (T13 la
  conecta al ciclo de vida en `App.kt`). `EnvioOdontologia.medicoId` (JSON con default, sin migración) + filtro en
  `OdontologiaEnvio` (viejos por su consulta; ficha por lo que la sigue; sin médico → «En espera: falta el médico que lo cargó»);
  `HcApiSync(medicoDeLaSesion)` para pediatría; HC general ya cubierta por `SesionYEnvioTest`. Panel: test de renovar vencida.
  core:data 3311, odontologia 167, clinica 38; compilan JVM/wasm/Android/iOS.
- T13: `AuthRepository.cerradaPorLicencia` (login, restaurar o revisión; lo borran un ingreso bueno, salir a mano y tocar los
  campos) → `LoginViewModel` muestra «licencia vencida». `RevisionDeLicencia.alIniciarSesion()` (temporizador sin pedir ya).
  `App.kt`: `LifecycleEventEffect` ON_RESUME/ON_PAUSE (en web Compose escucha `visibilitychange`).
- T14 (parcial): `HcOdontologiaLicenciaVencidaE2ETest` (propiedad nueva `salud360.test.hc.odontologia.licencia=si` + token
  admin) verde una vez contra la copia local con `/tmp/odo-103/preparar.sql` y DNI 99000602; tokens 52/53 creados y borrados; la
  alerta (`alerta_medica`) y `salud360_envios` limpiados por AUTO_INCREMENT; foto, disco, tokens y `.env` iguales
  (`/tmp/lv008/t14/`). Un segundo devWeb en otro puerto pisaría el de :8080 (mismo `composeApp/build`). Prueba manual en tasks.md.
- Producción odontología (008), **sin archivos en común** con `salud360-api` ni `saldos-por-fecha` respecto de `main`:
  web (`licencia-vencida`): `AdminController`, `Auth/LoginController`, `Auth/ResetPasswordController`,
  `Middleware/RedirectIfAuthenticated`, `Middleware/usuarioMedico`, nuevos `Middleware/SoloAdministrador`,
  `Services/Licencia/LicenciaDelMedico`, `Services/Licencia/LicenciaWebReglas`, vistas `auth/licencia_expirada` y
  `plantillas/plantilla_medico`, `routes/web.php`; API (`salud360-api`, `a13298b`): `Reglas/LicenciaReglas`,
  `Reglas/LicenciaAdminReglas`, `Api/Salud360/LicenciaController`. Tests y md no se suben. Ojo: la producción real sale de la
  rama de integración (plan §8), y `routes/web.php` de la web 008 vs `routes/api.php` de la API son archivos distintos.
- Pediatría (T15–T18, 2026-12-05): base `salud360-api` @ `acc49d7` sin traer origin (que tiene 10 commits más, incl. `7e9cb27`
  con licencia en la API). `c256fca` `.gitignore` `/database/aux/` (el stash «migracion eli» tiene volcados con datos de pacientes:
  no aplicarlo sin ese ignore). Rama `licencia-vencida`: `39c4a0f`, `ed5d30b`, `98116dc`, `ea28c54` (web, igual que odontología).
  API sin cambios (no hay regla ni PUT de licencia en acc49d7). HTTP 50/50 contra `hc_pediatrica` con usuarios lv008-*;
  restauración exacta (el GC de sesiones borró una vieja: se restauró desde copia en /tmp, nunca se borra una sesión previa).
  Copia de pediatría queda en `salud360-api` (sirve la API local: 401 sin token). Producción: `/tmp/pediatria-prod-008/`.
- Clínica (T19–T22, 2026-12-05): `/Applications/MAMP/htdocs/HClinica/HClinica`, base `main` @ `3ad56cc` (origin +2, no tocan la
  008); autor local del repo es otro mail: los commits van con `git -c user.name=rodri89 -c user.email=<el de rodri89>`.
  Rama `licencia-vencida`: `0dbb1d6`, `5a0354a`, `677f647`, `f5254ce`. Sin API Salud 360 en la copia local (T21 sin cambios).
  Las vistas están con CRLF en el árbol y LF en el repo (`* text=auto`): no pisar la plantilla del médico (es distinta), solo
  aplicar el parche. HTTP 50/50 contra `hc_clinica`; restauración exacta. Producción: `/tmp/clinica-prod-008/`. Copia vuelta a
  `main`. `hc_clinica.sql` (volcado) está trackeado en ese repo.
- Siguiente: T23 (integración), prueba manual de T14, API de pediatría (unir con origin) y API de clínica (falta su código).

## Specs 106 → 107 → 105 (perfiles HC de odontología y secciones nuevas)
- Spec, plan y tareas de las tres aprobados por el usuario el 2026-12-10. Orden: 106 → 107 → 105.
- 106 T1 hecha (2026-12-10): copia A (`salud360-api`) ignora `/database/*.sql` (commit local `14e1f81`, solo `.gitignore`,
  sin push); el volcado de `database/` queda sin seguir y sin abrir. No borrarlo ni moverlo.
- 106 T2 hecha (2026-12-10): commit local `f1c2cd5` en `salud360-api` (sin push). Migración
  `2026_12_10_000000_create_salud360_perfiles_tables.php` (4 tablas, sin FK; aplicada sola con `--path` en `hc_odontologia`,
  batch 18, vacías; para producción va también sola con `--path`). `PerfilesReglas`: `catalogo` (9 ids `odo_*`; nuevos
  `odo_historia_medica`, `odo_examen_clinico`, `odo_examen_intrabucal`, `odo_plan_pagos`), `iniciales`/`seccionesDelInicial`,
  `inicialDelPerfilWeb`, `validar` (campos del 422 de clínica, `pestanias.0.secciones.N.*`; más de una pestaña = error),
  `seccionesAGuardar`, `perfilParaLaApi` (una pestaña «Consulta», `consulta` true), `nombreCopia` «Copia de X (2)» (como la
  app, no «X 2» del plan), `nombreLibre`, `debeAsignar` (NADA/ASIGNAR/SIN_PERFIL), `asignacionesDeCarga` (null = marca sin
  perfil), `vinculosDelNumero`, `clave`. Test 36; Unit 480 / 799. Foto con `/tmp/odo-106-t2/foto.sh` (se pierde).
  Ojo: `OdontologiaEnvioTest.el_trabajo_recien_agregado…` falló una vez con `UncaughtExceptionsBeforeTest` (excepción de otro
  test con `runTest`), verde al repetir: posible test inestable.
- 106 T3 hecha (2026-12-10): commit local `c1cf808` en `salud360-api` (sin push). `PerfilesController` + `PerfilesService` +
  `PerfilesAdminReglas` (test `Salud360PerfilesRutasTest` 29; Unit 509 / 852). Rutas admin: `config/catalogo`,
  `config/perfiles` (GET/POST), `config/perfiles/{id}` (GET/PUT/DELETE), `config/asignaciones` (GET),
  `config/asignaciones/{n}` (PUT); médico: `GET config` (`{perfil}` o null; todavía sin asignación automática: T4).
  Diferencias con clínica: `PUT asignaciones` con null **no borra la fila** (queda sin perfil, origen `admin` = marca, RF-46);
  números duplicados salen no vinculados con `motivo: medico_duplicado`; 404 `no_encontrado`; número inválido 422 campo
  `medico_id_tobb`. Curl 46/46 con `/tmp/odo-106-t3/{tokens.php,http.sh,restaurar.sh}` (se pierden al reiniciar).
  Ojo: las sesiones de los tokens quedan en `storage/framework/cache/data` (CACHE_DRIVER=file): borrar las de la prueba.
- 106 T4 hecha (2026-12-10): commit local `87ffa12` en `salud360-api` (sin push). `PerfilesAutomaticosService`
  (carga inicial una vez por base + asignación automática solo sin fila, ambas con `insertOrIgnore`) llamado por el
  middleware `salud360` solo con el pedido ya autorizado, también en rutas del admin (la carga corre en el primer pedido
  de cualquiera). Error de base → log, el pedido sigue; sin carga no se asigna. Test `Salud360PerfilesAutomaticosTest` 22
  con SQLite en memoria (primer test de A con base; no toca MySQL); Unit 531 / 929. Curl 27/27 + fase 2 con
  `/tmp/odo-106-t4/{http.sh,http2.sh,restaurar.sh,foto.sh,my.cnf}` (se pierden). La copia local quedó **sin** la carga
  (marca borrada): la hace el primer pedido autorizado de la prueba manual. `md/API_SALUD360_ODONTOLOGIA.md` con
  «Perfiles HC». Ojo: los archivos de caché quedan en directorios de dos niveles; quedaron directorios vacíos (no se
  sabe cuáles eran previos, inofensivos).
- 106 T5 hecha (2026-12-10, sin commit): `PerfilesHcRepository` gana `codigoHc` y `nombreHc` (con valores por defecto de
  clínica: nada cambia para ella) y el envoltorio `PerfilesHcRepos(porHc)` (mismo archivo), registrado en `DataModule`
  solo con las HC con URL; el de clínica es la misma instancia del `single { PerfilesHcRepository }` (lo siguen pidiendo
  `AdminViewModel` y `PerfilesHcViewModel`). `PerfilesHcReposTest` 6; `core:data` 3321 / 0; clínica 38 / 0.
- 106 T6 hecha (2026-12-10, sin commit): `validarPerfil(..., reglas)` con `ReglasPerfilClinica` (por defecto) y
  `ReglasPerfilOdontologia` (una pestaña «Consulta» que no se valida ni edita, secciones solo en Consulta, textos de la web;
  `editaPestanias`, `eligeTipos`, `perfilVacio()` para el editor). `medicosParaAsignar(..., codigoHc)`. `hcgeneral/PanelPerfiles.kt`:
  `historiasDelPanel`, `etiquetaDeHcDelPanel`, `reglasDePerfil`, `textoPerfilWeb`, `avisoDeAlta` (`AsignacionDelAlta`,
  `AvisoDeAlta`; solo clínica = textos de siempre; el VM pasa «turnos no devolvió su número de médico» como `Fallida`).
  Tests 13 + 14; `core:data` 3348 / 0 (la inestable de `OdontologiaEnvioTest` falló otra vez una vez y pasó al repetir);
  clínica 38 / 0. Pendiente para T7: el motivo `medico_duplicado` de `config/asignaciones` no está en `AsignacionPerfil`.
- 106 T7 hecha (2026-12-10, sin commit): panel por HC. `CatalogosHc` (core/model) en `AppDi.kt` con `catalogoHcOdontologia`
  (5 secciones de la 101; las 4 de la 105 = «Requiere actualizar la app» hasta que se programen: la 105/107 las suman ahí).
  `PerfilesHcViewModel` con `PerfilesDeHc` por HC (mensaje y sin conexión por HC), selector solo con más de una HC
  configurada; sin ninguna, clínica sola como hoy. Alta y ficha: un selector por HC con perfiles del médico; sin URL de esa HC,
  `PerfilesHcRepos.deHc` da uno sin cliente que lo dice. `AsignacionPerfil.motivo` (`medico_duplicado`) mostrado con el texto de la
  102. `core:data` 3357 / 0, clínica 38 / 0, odontología 169 / 0; compilan jvm, wasmJs (dev), Android e iOS simulador.
- 106 T8 hecha (2026-12-10, sin commit): **spec 106 implementada**. Batería `--rerun`: `core:data` 3357 / 0, clínica 38 / 0,
  odontología 169 / 0, `core:ui` 18 / 0; Unit de A 531 / 929. Falta la prueba manual del usuario: lista en
  `specs/106-hc-odontologia-perfiles/tasks.md`, T8, «Lista de prueba manual» (pasos 1 a 6; el 6 deja al médico de prueba con
  «Ortodoncia»: reasignarle «Odontología general», R-2). Sin push (A: `14e1f81` a `87ffa12`, locales).
- **Tests inestables conocidos** (fallan alguna vez en la suite completa, pasan al repetir; el usuario decidió no
  bloquear por ellos): `OdontologiaEnvioTest.el_trabajo_recien_agregado…` (`UncaughtExceptionsBeforeTest`, excepción de
  otro test con `runTest`) y `HcClinicaEnvioAdjuntosTest.un_5xx_deja_en_espera_y_sale_solo_al_volver_el_servidor` (servidor
  HTTP real; el reintento a veces no sale a tiempo: llega un `adjunto` en vez de dos). Cualquier otro rojo, investigar.
- Gradle 9: `--rerun` solo afecta a la tarea que lo precede. Con varias: `./gradlew :core:data:jvmTest --rerun
  :especialidades:clinica:jvmTest --rerun …` (si no, las demás salen `UP-TO-DATE` sin correr).
- 107 T1 hecha (2026-12-10, sin commit): `ConfigHcRepository` recibe `codigoHc` (por defecto clínica) y `nombreHc`
  (`nombreDeHcEnMensajes`); la de odontología es la fila `odontologia` de `hc_config` (sin migración). Envoltorio
  `ConfigsHc(db, porHc)` en `ConfigHcRepository.kt`, registrado en `DataModule`: clínica siempre (misma instancia del
  `single`), odontología solo con URL; `deHc` sin URL = sin conexión nombrando la HC. Todavía nadie lo usa (T3:
  `DefinicionesHc`). `ConfigHcRepositoryOdontologiaTest` 9; `core:data` 3366 / 0, clínica 38 / 0.
- 107 T2 hecha (2026-12-10, sin commit): `odontologia/DefinicionOdontologia.kt` (puro): `armarDefinicionOdontologia(catalogo,
  perfil)` → `DefinicionArmada` (tipo `consulta` de la base sin grupos, secciones del perfil tipo `control` en orden, sin
  repetidas ni desconocidas; la definición solo con esas, RF-11) y `resolverDefinicionOdontologia(catalogo, estado)` →
  `DefinicionResuelta` (`porPerfil = true`; sin perfil y primera vez, sin secciones). Ojo T3–T5: sin grupos, `tiposNuevos` y
  `seccionesDelPerfil` dan vacío. `DefinicionOdontologiaTest` 9, `CatalogoOdontologiaTest` +1; `core:data` 3375 / 0, clínica
  38 / 0, odontología 170 / 0.
- 107 T3 hecha (2026-12-11, sin commit): `DefinicionesHc(registry, ConfigsHc)` resuelve por código con el armador de la
  contribución (`EspecialidadContribution.armador`, por defecto el de clínica); odontología aporta `catalogoHcOdontologia`
  (`muestraFueraDelPerfil = false`: `ConsultaViewModel` no lee lo de afuera) y `resolverDefinicionOdontologia`. **Sin URL de
  odontología: la definición fija (la 101)**, decisión propia (el plan no lo decía; release hoy no tiene la URL).
  `DefinicionResuelta.tiposSinGrupos` (odontología: «Nueva consulta» con perfil aunque no tenga grupos) y `seccionesDelPerfil` sin
  grupos = secciones de los tipos. `DefinicionesHcOdontologiaTest` 7 (primer `jvmTest` del módulo), `DefinicionOdontologiaTest` +2.
  `core:data` 3377 / 0, clínica 38 / 0, odontología 177 / 0; compilan features:hc jvm/wasm y composeApp wasm (dev). Para T4/T5:
  aviso sin perfil con texto de clínica y la vista sin consulta de la 102 con las cinco secciones.
- **Decisión del usuario (2026-12-11):** sin la URL de la HC de odontología en el entorno, la app sigue como hoy (definición fija
  de la 101, las cinco secciones, sin perfiles). Confirma lo que la T3 había decidido por su cuenta.
- 107 T4 hecha (2026-12-11, sin commit): `odontologia/PerfilEnLaConsulta.kt` (puro): `queHaceNuevaConsultaPorPerfil(resuelta)`
  → `CREAR` (con perfil, aunque no tenga secciones editables ni conocidas, RF-13; o la definición fija) / `AVISO` (odontología sin
  perfil o primera vez sin configuración: el botón está y no crea nada, RF-32) / `NO_SE_OFRECE` (clínica sin perfil, como hoy);
  `textoSinPerfil(resuelta, LugarDelAviso, soloLectura)` (odontología dice «sin secciones»; clínica, textos de siempre) y
  `seccionesDeLaVistaSinConsulta(resuelta)`. `DefinicionResuelta.muestraFueraDelPerfil` (al final, `true` por defecto; odontología
  copia el del catálogo). `HistoriaClinicaViewModel.nuevaConsultaPropia` no llama a la escritura si no es `CREAR` (también al
  llegar desde la agenda): abre la vista sin consulta. `VistaSinConsulta` recibe la `DefinicionResuelta` (cambio de firma, solo la
  usa odontología): `VistaSoloLecturaOdontologia` muestra solo las secciones del perfil y, sin perfil o primera vez, el aviso.
  Las ocultas por el médico todavía no se aplican en la vista (T5). `PerfilEnLaConsultaTest` 14, `DefinicionesHcOdontologiaTest` +3.
  `core:data` 3391 / 0, clínica 38 / 0, odontología 180 / 0; compilan features:hc jvm/wasm, odontología jvm/wasm, composeApp wasm (dev).
- 107 T5 hecha (2026-12-11, sin commit): ocultas dentro del perfil (RF-40 a RF-44). `PerfilEnLaConsulta.kt`: `seccionesParaElegir`
  (Configuración y modal; vacío sin perfil/primera vez → aviso y sin modal) y `seccionesVisiblesDelPerfil`; la vista sin consulta
  aplica las ocultas (`VistaSinConsulta` suma `ocultas`, `HistoriaClinicaViewModel.seccionesOcultas`; con la definición fija, como
  hoy). `ConsultaScreen` elige el modal con `seccionesParaElegir` solo en odontología; `ConfigSeccionesHcViewModel.secciones` la usa
  con perfil (clínica igual). `PerfilEnLaConsultaTest` 25. `core:data` 3402 / 0, clínica 38 / 0, odontología 180 / 0; compilan
  features:hc y odontología jvm/wasm y composeApp wasm (dev).
- 107 T6 hecha (2026-12-11, sin commit): `odontologia/EnviosQueNoSeVen.kt` (puro): `seccionDelEnvio` (acción → id `odo_*`;
  completado de la ficha = alerta; alta de consulta/ficha, ninguna), `enviosParaElContador(envios, visibles)` (rechazados o en
  conflicto que no se ven, uno por dato; alta de consulta/ficha si nada de lo que cuelga se ve), `descripcionDelEnvio` con
  `DatoDelEnvio` (RF-22), `listaDelContador(...)` → `EnvioQueNoSeVe` (vacía en la vista sin consulta y con la definición fija;
  sin perfil todo entra) y `abreLaListaDelContador`. `EnviosQueNoSeVenTest` 24. `core:data` 3426 / 0, clínica 38 / 0,
  odontología 180 / 0. Para T7: `datoDe` busca la fila en el dispositivo; acciones con `clavesDeLaAccion(item.datoId, …)`.
- 107 T7 hecha (2026-12-11, sin commit): lista del contador. Transversal (aditivo, las demás HC igual): `EscrituraDeLaHc` suma
  `observarEnviosQueNoSeVen(pacienteId, resuelta, ocultas)` (por defecto vacía) y `@Composable ListaDelContador(...)` (por defecto
  nada); `ConsultaScreen` hace clicable el chip de envíos solo si la lista tiene algo y la cierra al vaciarse. Odontología:
  `ListaDelContador.kt` (`FilasDelPaciente`, `datoDelEnvio` busca la fila en plan/trabajos/radiografías/consultas del dispositivo,
  `enviosQueNoSeVenDelPaciente`, diálogo `ListaDelContadorOdontologia`); `EscrituraDeLaHcOdontologia` recibe `hc: HcRepository`
  (consultas) y hace las acciones con `AccionesDeEnvioOdontologia.hacer(accion, pacienteId, medicoId, datoId, envios)` (nuevo, el de
  la fila delega ahí). `ListaDelContadorTest` 5. odontología 185 / 0, `core:data` 3426 / 0, clínica 38 / 0; compilan
  `:features:hc` jvm/wasm, `:composeApp` wasm, `compileAndroidMain` y `compileKotlinIosSimulatorArm64` (dev).
- 107 T8 hecha (2026-12-11, sin commit): **spec 107 implementada**. Batería `--rerun` (una corrida, sin fallas, tampoco los
  inestables): `core:data` 3426 / 0, clínica 38 / 0, odontología 185 / 0, `core:ui` 18 / 0 (la 107 no toca A). Falta la prueba
  manual del usuario: lista en `specs/107-hc-odontologia-perfil-del-medico/tasks.md`, T8 (pasos 1 a 8; el 7 pide comentar a mano
  la línea dev de odontología en `gradle.properties` y restaurarla; al terminar, reasignar «Odontología general»).
- 105 T1 hecha (2026-12-11): commit local `ce8e6b5` en `salud360-api` (sin push). `GET pacientes/{id}/historia` lista las
  consultas tipo 1 y 5 del médico con `tipo` (número de la web) y trae `ortodoncia`: `historia_medica`, `examen_clinico`,
  `examen_intrabucal` (columnas de la web tal cual: `check1`…`check8`, `tratamiento_medico` crudo, `comentario_historia_medica`
  = medicación; las de los exámenes en `HistoriaReglas::EXAMEN_CLINICO`/`EXAMEN_INTRABUCAL`, 24 y 29; `sin_cargar` true/false)
  y `plan_pagos` (lista; `valor` texto con dos decimales, `pagado` booleano). Para T4: servidor viejo = sin la clave
  `ortodoncia` y consultas sin `tipo`. **Ojo T2:** `ConsultasReglas::seLista` sigue siendo la referencia de la escritura de la 104
  (solo tipo 5); la historia usa `seListaEnLaHistoria`. Unit 553 / 999; curl 14/14 (`/tmp/odo-105-t1`, se pierde); base igual.
- 105 T2 hecha (2026-12-11): commit local `4002549` en `salud360-api` (sin push). La referencia de la escritura se valida en un
  solo lugar (`EscrituraController::consultaDeReferencia` → `EscrituraReglas::consultaDeReferencia`), usado por las seis
  escrituras con `consulta_id`; ahora con `ConsultasReglas::seListaEnLaHistoria` (tipo 5 o 1, sin perfil). `seLista` se quitó.
  `Salud360EscrituraReferenciaTest` revisa el código del controlador (si se agrega una escritura con `consulta_id`, sumarla a
  `CON_REFERENCIA`). Alta de consulta sigue tipo 5. Unit 556 / 1033; curl 26/26 (`/tmp/odo-105-t2`, se pierde); base igual.
- 105 T3 hecha (2026-12-11): commit local `cedae9a` en `salud360-api` (solo `md/API_SALUD360_ODONTOLOGIA.md`, sin push): bloque
  `ortodoncia`, `tipo` de las consultas, referencia tipo 1, pendiente de despliegue. Pasada curl 106 + 105 44/44
  (`/tmp/odo-105-t3`, se pierde; tokens de turnos con PHP 7.4 de MAMP, el 8.1 falla con TurnosImage); base igual. Lista de
  despliegue: 13 archivos de `git diff 14e1f81 4002549 -- app routes database` con MD5 en `specs/105-…/plan.md` §8 (requisito:
  producción con `salud360-api` hasta `14e1f81`). Unit 556 / 1033.
- 105 T4 hecha (2026-12-11, sin commit, sin migración): `odontologia/LecturaOrtodoncia.kt` (puro) + DTOs (`tipo`, `ortodoncia`
  con `OrtodonciaWebDto`/`CuotaWebDto`; las tres secciones de una fila como `JsonObject`) + `OdontologiaBackend.aplicar`. Guardado:
  consulta tipo 1 con tipo `consulta` y marca `odo_ortodoncia_<odw-c…>` en `paciente_extra`; secciones en `registro_clinico` con
  tipo = id del catálogo e ids `odw-historia_medica-<ficha>`, `odw-examen_clinico-<ficha>`, `odw-examen_intrabucal-<ficha>`,
  `odw-q<id>` por cuota (campos `valor_c`, `valor_web`, `pagado`, `cuota`, `descripcion`, `extra`, `alta`); `odo_bloque_ortodoncia`
  = ficha cuando llegó el bloque. Para T5/T8: estado de la tarjeta con `llegoElBloqueDeOrtodoncia` (RF-36 vs RF-36b) + fila +
  `AusenciasOdontologia.fila(id)` (RF-38b); `tratamiento_medico` guardado crudo (RF-32b es de T5). Para T6: «Ortodoncia» con
  `consultasDeOrtodoncia(extras)`. Sin bloque: `marcar(noTocar)` deja lo de ortodoncia como estaba. `core:data` 3451 / 0.
- 105 T5 hecha (2026-12-11, sin commit): `odontologia/SeccionesOrtodoncia.kt` (puro). `respuestaTratamiento` (`si`/`no`
  exactos), `AFECCIONES_HISTORIA_MEDICA`, `GRUPOS_EXAMEN_CLINICO` (9) y `GRUPOS_EXAMEN_INTRABUCAL` (10: laterales con
  `subtitulo` Canina/Molar), `historiaMedicaParaMostrar`/`examenParaMostrar` (casilla marcada solo con «1»), `cuotasOrdenadas`
  (fecha asc, sin fecha primero como la API, después id), `valorDeCuota` (`montoParaMostrar`), `planDePagosParaMostrar` (marca
  por cuota), `estadoDeLaTarjeta(fila, llegoElBloque, ausencias)` / `estadoDelPlanDePagos` / `avisoDeLaTarjeta`; textos en
  `TextosOrtodoncia` (los de la spec, no los de la blade: la web dice «Medicacion actual», «Enfermedades Sanguíneas»…).
  La T8 tiene que pasarles solo las filas de la ficha vinculada (como `deLaFicha` del repositorio). `core:data` 3467 / 0.
- 105 T6 hecha (2026-12-11, sin commit): `ETIQUETA_ORTODONCIA` («Ortodoncia») en `listaDeConsultasDeOdontologia`
  (`MotivosOdontologia.kt`) con `consultasDeOrtodoncia(extras)`; orden de etiquetas: «Falta enviar», «Ortodoncia», «En curso»,
  «Ya no figura en la web»; la lista de `HistoriaDeLaWeb` ya pinta las etiquetas. La lista nunca filtró por tipo ni por perfil: con
  la T4 las tipo 1 ya entraban; Deudores (`ultimaConsultaDelDeudor`) usa esa lista, así que ya incluía las de ortodoncia (sus
  tests nuevos nacieron verdes y fijan el cambio de la 103). Deudores no mira el perfil; la consulta abierta muestra las secciones
  del perfil (107), sin Trabajo realizado si no está. `core:data` 3474 / 0.
- 105 T7 hecha (2026-12-11, sin commit, sin cambios de código): la escritura de la 104 no filtra por tipo la consulta de
  referencia (la de ortodoncia es `odw-c…` con tipo `consulta`), así que las cinco secciones salen con ella y se confirman como
  siempre. Servidor sin la T2: 422 `validacion` «La consulta de referencia no es una consulta de odontología de este paciente.»
  → «Rechazado» con ese motivo (Reintentar/Descartar de la 104). Tests nuevos nacieron verdes: `OdontologiaRepositoryEscrituraTest`
  +2 (la web falsa trae una consulta tipo 1, `odw-c50`), `OdontologiaEnvioTest` +2 (`ApiFalsa.referencias`). El odontograma manda
  52 casilleros. `core:data` 3478 / 0.
- 105 T8 hecha (2026-12-11, sin commit, sin migración): `OdontologiaRepository.observarOrtodoncia` (solo lee, solo la ficha
  vinculada vía `deLaFicha`; sin la lectura de la web, vacío) + reglas puras `tarjetaHistoriaMedica`/`tarjetaExamenClinico`/
  `tarjetaExamenIntrabucal`/`tarjetaPlanDePagos` (`SeccionesOrtodoncia.kt`) + `SeccionesOrtodonciaUi.kt` (cuatro tarjetas, cerradas,
  «Solo lectura» siempre). Las cuatro van en `catalogoHcOdontologia` y en los renderers, **no** en la definición fija `odontologia`
  (sin URL, la 101 con sus cinco); el panel de la 106 ya no marca ninguna «Requiere actualizar la app». Cabecera: transversal aditivo
  `ConsultaUi.deOrtodoncia` (de los extras que el VM ya leía) → `marcasDeConsultaDeOdontologia(consulta, deOrtodoncia)`. Ojo: la marca
  `odo_bloque_ortodoncia` no se borra con un servidor viejo, así que tras haber llegado una vez el bloque una sección sin fila dice
  «Sin datos cargados en la web». `core:data` 3488 / 0, odontología 186 / 0.
- 105 T9 hecha (2026-12-11, sin commit): `HcOdontologiaE2ETest.leeLaOrtodonciaComoLaApp` y
  `HcOdontologiaEscrituraE2ETest.escribeDesdeUnaConsultaDeOrtodoncia` (propiedades nuevas `.dni.ortodoncia`, `.dni.sin.ortodoncia`;
  el de escritura pide además `.escritura=si`). Escenario y SQL de limpieza en el KDoc del de lectura (pacientes 990901/990902,
  consultas 990911–990917, filas de ortodoncia 9909xx; claves `odo:e2e105%`). Cómo se corrió: foto (`foto.sh` de la 105 T3, disco,
  md5 del `.env`, lista del caché) → `datos.sql` → token del user 73 con PHP 7.4 de MAMP en un archivo 600 → gradle con
  `-P…token="$(cat archivo)"` → `restaurar.sh` (por paciente/id/clave, `AUTO_INCREMENT`, users 2/3 y licencia 1 desde un
  `mysqldump --replace`, perfiles vaciados como estaban, token por nombre y sesiones nuevas del caché) → foto y `diff`. 2 / 2 en
  verde al primer intento; todo igual salvo el `CHECKSUM` inestable de `odontogramas`. Scripts en `/tmp/odo-105-t9` (se pierden).
- 105 T10 hecha (2026-12-11, sin commit en salud360, sin push): **specs 105, 106 y 107 implementadas**. Batería `--rerun`, una
  corrida sin fallas: `core:data` 3490 / 0, `core:ui` 18 / 0, clínica 38 / 0, odontología 186 / 0; Unit de A 556 / 1033 (`cedae9a`,
  árbol limpio); compilan web/Android/iOS (dev, al día desde la T9). Prueba manual conjunta (A panel 106, B médico 107, C ortodoncia
  105) en `specs/105-…/tasks.md`, T10: reemplaza las listas de T8 de la 106 y la 107. Despliegue revisado en el plan §8 («Revisión
  de T10»), sin ejecutar: MD5 iguales a `cedae9a`. **Trampa de despliegue:** `main` ya tiene la URL `release` de odontología
  (`05828cd`), así que la API (106 + 105) va antes que la app sí o sí: con la 107 y una API sin `GET config` (404) el médico
  de odontología, sin copia guardada, queda sin secciones y sin «Nueva consulta»; el rollback de la API solo vale antes de
  publicar la app. Antes de publicar, revisar que todos los médicos de odontología tengan perfil (carga inicial + automática).
- Siguiente: el usuario pasa la prueba manual conjunta (105 tasks.md, T10) y anota ✅/❌; con todo ✅, decide commit en salud360 y,
  con aprobación aparte, el despliegue del plan §8 de la 105 (API de A primero, después push de la app a `main`).
- 108 (escritura de Historia médica, Examen clínico, Examen intrabucal y Plan de pagos): spec, plan y tareas aprobados el
  2026-12-12; tanda S (copia A, sobre `cedae9a`) antes que la tanda A (app).
- 108 S1 hecha (2026-12-12): commit local `c93302c` en `salud360-api` (sin push): `app/Services/Salud360/Reglas/
  OrtodonciaEscrituraReglas.php` (puro) + `tests/Unit/Salud360OrtodonciaEscrituraReglasTest.php` (39 / 89). `historiaMedica`
  (`si`/`no` exactos, casillas ausentes = 0, medicación vacía = null), `examenClinico`/`examenIntrabucal` (columnas de
  `HistoriaReglas`), `cuotaNueva`, `cambioDeCuota` (solo los enviados), `generar` (1 a 240, todo o nada, «Cuota N: …»). Fuera
  del plan: valor de la cuota obligatorio (como la web) y un solo texto de error de monto (RF-21). Unit 595 / 1122. Siguiente:
  S2 (rutas `PUT historia-medica`/`examen-clinico`/`examen-intrabucal`, usando estas reglas).
- 108 S2 hecha (2026-12-12): commit local `61963de` en `salud360-api` (sin push). Tres `PUT pacientes/{id}/…` en
  `EscrituraController` (tipos de envío = sección; regla de S1 antes que la referencia; `guardarSeccion` pisa la fila de menor id
  con `lockForUpdate` o la crea; sin versión ni 409) + `OrtodonciaEscrituraReglas::TABLAS`/`filaDeSeccion`. Respuesta
  `{ok, historia_medica|examen_clinico|examen_intrabucal}` con la forma de la lectura (medicación null → `""`). Para A2/A3: los
  códigos de error son los de la 104 (422 `validacion` con el texto de la regla, 403 `no_corresponde`/`licencia_vencida`).
  Unit 602 / 1180; curl 24/24 (`/tmp/odo-108-s2`: `foto.sh`, `datos.sql`, `http.sh`, `restaurar.sh`, se pierden; tokens con PHP
  7.4; `filas.sql` = `mysqldump --replace` de users 2/3 y licencia 1); base, `.env`, caché y tokens iguales. Siguiente: S3.
- 108 S3 hecha (2026-12-12): commit local `a71dfe7` en `salud360-api` (sin push). `POST pacientes/{id}/plan-pagos`
  (`agregarCuotas`: una cuota → `cuota_alta`, 201 `{ok, cuota}`; con `cuotas: [...]` → `cuotas_generar`, todo o nada, 201
  `{ok, cuotas}` en el orden recibido), `PUT plan-pagos/{id}` (`cambiarCuota`, `cuota_editar`, solo los campos enviados y la
  referencia de esa cuota; 200 `{ok, cuota}`), `DELETE plan-pagos/{id}` (`borrarCuota`, `cuota_baja`, 200 `{ok, eliminado}`).
  Cuota inexistente: 404 `no_encontrado` «Esa cuota ya no existe en la web» (salvo reintento de una clave aplicada). Para A2/A3:
  el valor va con punto; `pagado` booleano o `1/0`. Unit 612 / 1244; curl 43/43 (`/tmp/odo-108-s3`, se pierde). Ojo al
  restaurar: la asignación automática (106) crea perfiles/carga al entrar el médico; vaciarlos si antes estaban vacíos.
  Base, `.env`, caché y tokens iguales. Siguiente: S4.
- 108 S4 hecha (2026-12-12): commit local `6b1c512` en `salud360-api` (solo md, sin push). **Tanda S cerrada** (A: `c93302c`,
  `61963de`, `a71dfe7`, `6b1c512`). Doc: sección «Escritura de ortodoncia (spec 108)» del md de la API. Curl de punta a punta
  32/32 (`/tmp/odo-108-s4`: `foto.sh`, `datos.sql`, `http.sh`, `restaurar.sh`, `filas.sql`; se pierden); base, `.env`, caché y
  tokens iguales. Unit 612 / 1244. Despliegue de la API en `specs/108-…/plan.md` §7.1 (no ejecutado): 3 archivos
  (`OrtodonciaEscrituraReglas.php` nuevo, `EscrituraController.php` y `routes/api.php`) con MD5 en `cedae9a` = los «nuevos» de la
  lista de la 105; sin migración; API antes que la app. Para A2/A3: un servidor sin la 108 da 404 **sin** `codigo` (ya lo toma
  `clasificarErrorOdontologia` como «en espera»); `404 no_encontrado` = cuota que ya no existe. Siguiente: A1.
- 108 A1 hecha (2026-12-12, sin commit): `core/data/.../odontologia/EscrituraOrtodoncia.kt` (puro) + `EscrituraOrtodonciaTest`
  (28; rojo por no compilar → verde). `SeccionDeUnaFila` (tipo + casillas), `FormularioDeUnaFila`, `formularioVacio`,
  `formularioDeLaFila` («Si» se abre sin opción), `historiaParaEnviar` → `Envio(datos)`/`Borrador(aviso)`, `examenParaEnviar`
  (todas las casillas, orden de la web); cuotas: `CuotaEnPantalla` (valor como texto), `DatosDeCuota` (centavos) /
  `datosDeCuota(fila)` / `formularioDeCuota`, `cuotaAdicional(hoy)`, `validarCuota(editada, original?)` (textos de la API;
  al editar valida solo lo cambiado), `camposDeCuotaNueva` y `camposCambiados` (claves de la API, valor con punto, fecha ISO,
  pagado «1»/«0»), `validarGenerar`/`cuotasGeneradas(…, hoy)`. `:core:data` 3518, clínica 38. **Para A2/A4/A5:** la app no
  mira `secciones_escritura` del perfil (desde el 2026-12-01 `OdontologiaBackend.seccionesQueEscriben` = `SECCIONES_ESCRITURA`
  fijo con API de escritura): las cuatro nuevas hay que sumarlas del lado de la app (no hace falta tocar el servidor).
- 108 A2 hecha (2026-12-12, sin commit): `AccionOdontologia` suma al final `HISTORIA_MEDICA`, `EXAMEN_CLINICO`,
  `EXAMEN_INTRABUCAL` (reemplazables, RF-15), `CUOTA_ALTA`, `CUOTAS_GENERAR` (esAlta), `CUOTA_EDITAR` (se junta con su alta
  sin salir; si no, aparte: lleva solo sus campos), `CUOTA_BAJA` (esBaja); secciones `historia_medica`, `examen_clinico`,
  `examen_intrabucal`, `plan_pagos` = `SECCIONES_ESCRITURA_ORTODONCIA`; `SECCIONES_QUE_ESCRIBEN` = las cinco + las cuatro.
  `OdontologiaBackend.escribe()` mira `SECCIONES_QUE_ESCRIBEN`; **`seccionesQueEscriben` (flujo de la pantalla, «Solo
  lectura») sigue con las cinco**: la A5 lo cambia junto con la etiqueta (y los asserts del E2E/BackendTest contra las cinco).
  Generar = un envío con id `odp-g…` (`IdsOdontologiaPropios.generacion`) y `datos["cuotas"]` JSON de `CuotaDelEnvio(id
  odp-q…, campos)` (`datosDeGenerar`/`cuotasDelEnvio`); `EnvioOdontologia.cubre(datoId)` hace que `estadoVisible`/`seDejaPisar`/
  `clavesDeLaAccion` traten cada cuota generada como suya; el cambio/baja de una cuota generada sin salir se hace dentro del
  generar (la última baja lo saca). API: `guardarSeccionDeUnaFila(clave, SeccionDeUnaFila, …)` → `JsonObject` (forma de la
  lectura), `agregarCuota`, `generarCuotas`, `cambiarCuota` → `CuotaWebDto`, `borrarCuota` → id; cuerpo = campos de la A1 +
  `consulta_id`. **Pendiente de A3:** `OdontologiaEnvio.mandar` tira `IllegalStateException` con las siete (nadie las encola
  hasta la A4) y `ocultaAlDescartar` de un generar (sus cuotas). **A7:** `descripcionDelEnvio`/`datoDelEnvio` de las nuevas
  son provisorios (nombre de la sección / null). `:core:data` 3531, clínica 38, odontología 186; wasmJs compila.
- 108 A3 hecha (2026-12-12, sin commit): motor (`OdontologiaEnvio`) con las siete acciones: sección entera → `odw-<sección>-<ficha>`
  con lo devuelto (`filaDeSeccionWeb`); cuota alta/generar → `odw-q…` por orden, `PREFIJO_REEMPLAZO` por cuota y cola repuntada
  (`reemplazar(…, vieja)`); cambio = solo sus campos; baja confirmada = fila borrada sin marca. `filaDeCuotaWeb`/`filaDeSeccionWeb`
  en `OdontologiaBackend.kt`, compartidas con la lectura. Fuera del plan: con otro envío vigente del mismo dato, la fila confirmada
  lleva lo del dispositivo encima (RF-30); confirmar quita «Ya no figura»; descartar un alta de cuotas (o un «Generar») oculta sus
  cuotas y descarta sus cambios. `:core:data` 3540, clínica 38, odontología 186; wasmJs compila. **Para A4:** la lectura
  (`guardar` con RF-57) conserva un texto anterior si la web manda vacío: una medicación borrada en la web no se borraría en la
  app (revisar al escribir la lectura de la historia médica). **Latente (104 y 108):** un cambio de una fila `odp-` cuya alta
  quedó rechazada sale igual y falla en `fila()` → «En espera: la web no responde» con reintentos. Siguiente: A4.
- 108 A4 hecha (2026-12-12, sin commit): `OdontologiaRepository` escribe las cuatro (`guardarHistoriaMedica` → `HistoriaParaEnviar`,
  `guardarExamen`, `agregarCuota`, `generarCuotas`, `editarCuota`, `marcarCuotaPagada`, `eliminarCuota`; lo inválido →
  `IllegalArgumentException` con el aviso de la A1). Borrador de la historia médica: `odo_borrador_historia_<paciente>` en
  `paciente_extra` (`dirty = 0`, JSON de casillas + medicación), `borradorHistoriaMedica`/`descartarBorradorHistoriaMedica` y
  `OrtodonciaDelPaciente.borradorHistoria` (para la A5). Sección sin cambios respecto de lo que figura → no escribe ni manda (marcada
  «Ya no figura» sí manda). Con la ficha en camino: `IdsFichaPendiente.seccion` (`odp-<sección>-<paciente>`). Lectura: la fila que la
  web rechazó por inexistente pierde la marca «Ya no figura» (RF-28; también filas de la 104). `:core:data` 3555, clínica 38,
  odontología 186; wasmJs compila. **Para la A5/A6:** la pantalla tiene que pasar la consulta abierta como referencia; las tres
  secciones por `seccionesQueEscriben` (sigue con las cinco) y la etiqueta.
  **Decisión pendiente del usuario (vacíos de la web):** la lectura no borra un texto que la web vació (medicación de la historia
  médica, descripción/extra de una cuota) porque la 105 RF-39 lo pide (= 102 RF-57, constitución #3) y lo fija
  `OdontologiaBackendTest.un_valor_distinto_reemplaza_y_un_vacio_no_pisa_en_las_secciones_nuevas`; la 108 no la reemplaza (tabla F)
  pero dice «gana lo último» y «lo que la web cambie después se ve en la próxima lectura» (RF-16). Efecto: la app sigue mostrando la
  medicación vieja y, como la historia médica sale entera, la vuelve a escribir en la web si el médico guarda (en cuotas solo se ve
  vieja: viajan solo los campos cambiados). Lo que la app vacía sí queda (la confirmación escribe la fila entera). Opciones: (A)
  dejar todo como está y anotar el riesgo; (B, recomendada) `/sdd-change` de 105 RF-39 + 108: en las secciones de una fila y las
  cuotas, una fila **completa y correcta** del bloque reemplaza los textos aunque vengan vacíos (RF-57 sigue para error, fila que no
  se entiende, servidor sin bloque y claves que no vinieron); (C) solo en la historia médica (la única que se reenvía entera).
  Siguiente: decisión del usuario sobre lo anterior y A5.
- 108 A4b hecha (2026-12-14, sin commit; resuelve la «decisión pendiente» de arriba: el usuario eligió B, RF-16b): `OdontologiaBackend.guardar`
  con `laWebManda = true` en las tres secciones de una fila y las cuotas del bloque `ortodoncia`: los campos que vinieron reemplazan
  todo, también `""`; solo quedan las claves que no vinieron (y fecha/referencia que no vinieron). Lo pendiente o rechazado sigue
  sin pisarse (`seDejaPisar`, RF-30). Alerta, odontograma, plan, trabajo, radiografías y clínica siguen con RF-57. Fuera del plan:
  `CuotaWebDto.descripcion`/`extra` pasan a `String? = null` (null = la clave no vino) y `cuotaDeLaWeb` no pone el campo si es null;
  en las secciones, un texto JSON `null` también cuenta como «no vino» (antes daba `""`; la web nunca manda null: `HistoriaReglas::texto`).
  Tests: `OdontologiaBackendTest` reemplaza `un_valor_distinto_reemplaza_y_un_vacio_no_pisa_en_las_secciones_nuevas` por tres
  (vacíos que vacían, con envío no, clave ausente/fila mal formada no) y ajusta el de JSON (`descripcion: null` → null);
  `OdontologiaRepositoryEscrituraTest.guardar_despues_de_releer_no_manda_un_texto_que_la_web_vacio`; dos puros en
  `LecturaOrtodonciaTest`. `:core:data` 3560, clínica 38, odontología 186; wasmJs compila. Siguiente: A5.
- 108 A5 hecha (2026-12-14, sin commit): pantallas editables de Historia médica, Examen clínico y Examen intrabucal
  (`EstadoSeccionDeUnaFila` en `especialidades/odontologia/EstadoOrtodoncia.kt`; `SeccionDeUnaFilaTarjeta` en `SeccionesOrtodonciaUi.kt`).
  `OdontologiaBackend.seccionesQueEscriben` = `SECCIONES_QUE_ESCRIBEN` (también `plan_pagos`, sin efecto visible hasta la A6: su tarjeta
  sigue con el chip fijo). «Cargar» solo con el bloque de la web y sin guardar hasta el primer cambio o el «Guardar» de la consulta;
  borrador oculto en la vista sin consulta; `Autoguardado.descartarPendiente`. `:core:data` 3560, odontología 207, clínica 38;
  web/Android/iOS compilan (dev). **Para la A6:** reemplazar `TarjetaSoloLectura` del plan de pagos por la editable con
  `rememberEntorno(ctx, "plan_pagos")` y `etiquetaDeOrtodoncia` (chip solo en la vista sin consulta). Siguiente: A6.
- 108 A6 hecha (2026-12-14, sin commit): plan de pagos editable (`EstadoPlanDePagos` + `DatosPlanDePagos` en `EstadoOrtodoncia.kt`;
  `PlanPagosSeccion(s, EntornoDeSeccion, enLaVistaSinConsulta)` en `SeccionesOrtodonciaUi.kt`). Lo que se ve sale del flujo
  `observarOrtodoncia` (no hay lista local que actualizar tras cada acción). «Agregar cuota» = diálogo con la «Cuota adicional»
  de hoy (valor obligatorio); «Generar cuotas» = diálogo (cantidades solo dígitos); «Pagado» en la fila; lápiz sin «Pagado»;
  borrar con `ConfirmDialog`. Agregar/generar solo con el bloque o cuotas traídas. `PlanDePagosPantallaTest` 33. Odontología 240,
  clínica 38, `core:data` 3560; web/Android/iOS compilan (dev). Siguiente: A7 (descripción de los envíos nuevos en el contador).

- 108 A7 hecha (2026-12-14, sin commit): lista del contador con los envíos de ortodoncia (RF-33). `DatoDelEnvio.Cuota`;
  `descripcionDelEnvio`: secciones de una fila por su nombre, cuota «dd/mm/aaaa · texto · Valor monto» (fila del dispositivo o datos
  del envío; baja sin fila → «Plan de pagos»), «Generar» «N cuotas · del … al …». `FilasDelPaciente.cuotas` sale de
  `observarOrtodoncia`. Reintentar/Descartar de un «Generar» desde la lista: id `odp-g…` + `clavesDeLaAccion` (ya andaba; fijado en
  test). `:core:data` 3567, odontología 242, clínica 38; web/Android/iOS compilan (dev). Siguiente: A8 (E2E contra la copia local).
- 108 A8 hecha (2026-12-14, sin commit): `HcOdontologiaEscrituraE2ETest.escribeLasSeccionesDeOrtodonciaComoLaApp` (propiedad nueva
  `.dni.ortodoncia.escritura` + `.escritura=si`; escenario y SQL en su KDoc: paciente 990801, claves `odo:e2e108%`). Verde una vez
  contra la copia local (4.ª corrida; las anteriores: escenario con la consulta en `activo = 1` —«en curso» es `activo = 2`—, el
  hallazgo de abajo y un `single()` del test; todas restauradas). Cómo se corrió (`/tmp/odo-108-a8`, se pierde): `foto.sh` (de la
  105 T9) + disco + md5 del `.env` + caché → `mysqldump --replace` de users 2/3 y `medico_licencias` 1 → `datos.sql` → token del
  user 73 con PHP 7.4 de MAMP en un archivo 600 → gradle con `-P…token="$(cat archivo)"` → `restaurar.sh` (por paciente/id/clave,
  `AUTO_INCREMENT`, users/licencia, perfiles vaciados, token por nombre, sesiones nuevas del caché) → foto y `diff`: todo igual salvo
  el `CHECKSUM` inestable de `odontogramas`. `:core:data` 3568, odontología 242, clínica 38.
  **Hallazgo sin corregir (decide el usuario):** una cuota con «Esa cuota ya no existe en la web» descartada y **después** releída
  queda inactiva pero con la marca «Ya no figura» en `paciente_extra` (`OdontologiaBackend.marcar` solo la evita si el envío sigue
  rechazado al releer). No se ve (la fila inactiva no se dibuja), pero no cumple la letra de RF-28; lo mismo pasa con el trabajo de
  la 104 (RF-41). Siguiente: A9 (cierre).
- 108 A9 hecha (2026-12-14, sin commit en salud360, sin push): **spec 108 implementada**. Batería `--rerun`, una corrida sin
  fallas (tampoco los inestables): `core:data` 3568 / 0, `core:ui` 18 / 0, clínica 38 / 0, odontología 242 / 0; Unit de A
  612 / 1244 (`6b1c512`, árbol limpio); compilan web/Android/iOS (dev). Lista de producción del plan §7.1 revisada («Revisión
  de A9»): MD5 iguales a la tabla, mismos 3 archivos; **no ejecutada**. Prueba manual (plan §6 + A5–A7) en `specs/108-…/tasks.md`,
  A9. **Pendientes conocidos, sin corregir (decide el usuario):** (1) RF-28: cuota rechazada «Esa cuota ya no existe en la web»
  descartada y después releída → inactiva con la marca «Ya no figura» en `paciente_extra` (invisible; también el trabajo de la
  104); (2) heredado de la 104: el cambio de una fila `odp-` cuya alta quedó rechazada queda «En espera» para siempre.
  Siguiente: el usuario pasa la prueba manual de la 105 (T10) y la de la 108 (A9); decide sobre los dos pendientes; commit en
  salud360 y, con aprobación aparte, despliegue: API (105 §8, después 108 §7.1) → app (push a `main`).
- 108 corrección (vuelta 1 de la validación, 2026-12-14, sin commit; decisión del usuario: corregir el código): **pendiente (1)
  resuelto.** `OdontologiaBackend.marcar` trata la fila `odw-` que no vino, inactiva y con un envío `Descartado` como «descartada
  por inexistente»: no la marca y le quita la marca de una lectura anterior. Se puede deducir sin guardar nada porque el descarte
  solo oculta una fila de la web cuando la web respondió que ya no existe (`ocultaAlDescartar`); una fila con un envío
  descartado que sigue activa se marca como siempre (RF-28c). Vale para cuotas (RF-28) y para el trabajo de la 104 (RF-41).
  `OdontologiaBackendTest` +4; E2E de la A8 con el assert de la marca también en «descartar → releer» (no corrido).
  `:core:data` 3572, odontología 242, clínica 38; wasmJs (release) compila. Queda solo el pendiente (2) (heredado de la 104).
- 108 A10 hecha (2026-12-15, sin commit; cambio de requisitos del usuario: «no quiero que aparezca cargar»): sin «Cargar». Una
  sección de una fila sin cargar (bloque presente, consulta que escribe) muestra directamente el formulario vacío con «Sin datos
  cargados en la web» arriba (RF-17); la fila se crea solo con el primer cambio (RF-17b): regla pura `queGuardarDeUnaFila` →
  `GuardadoDeUnaFila` en `EscrituraOrtodoncia.kt`; `EstadoSeccionDeUnaFila` corta el autoguardado si el cambio vuelve a lo que se
  ve sin cambios y `volcarYa` ya no guarda el vacío. Sin bloque y vista sin consulta, sin formulario (RF-17c). Repositorio y plan
  de pagos sin cambios. `:core:data` 3576, odontología 246, clínica 38; wasmJs (release), Android e iOS compilan. **Límite
  anotado en tasks.md (A10):** deshacer un cambio ya guardado en el dispositivo pero no enviado (~4 s) manda un segundo envío
  (en una sin cargar, crea la fila en «no»). Prueba manual en tasks.md, A10 (reemplaza el paso 3 de la A9).
- 108 A10 corrección (vuelta 1, 2026-12-15, sin commit; el usuario eligió corregir): **límite resuelto.** Los envíos de las secciones
  de una fila llevan la foto de la fila de antes (`EnvioOdontologia.anterior`, en el JSON con valor por defecto); volver a eso con el
  envío pendiente o en espera lo saca de la cola y restaura la fila (sin cargar: la provisoria queda `deleted`); enviándose o ya
  resuelto, se manda como antes. Borrador de la historia igual a lo que se ve sin él: no se guarda. La pantalla compara contra lo
  guardado (`enElDispositivo`). `core:data` 3583, odontología 247, clínica 38; wasmJs/Android/iOS compilan.
