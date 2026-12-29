# Tareas 108 — Escritura de Historia médica, Examen clínico, Examen intrabucal y Plan de pagos

Plan: [plan.md](plan.md). Dos tandas: **S** (servidor, todas **[A]** = copia A del Laravel de odontología, rama
`salud360-api`, base `cedae9a`, commit local, **sin push ni producción**) y **A** (app). La tanda S se cierra antes de
empezar la A. Una tarea por vez, tests primero, todo en verde al cerrarla.

## Tanda S — servidor (copia A)

- [x] **S1. [A] Reglas puras `OrtodonciaEscrituraReglas` (historia médica, exámenes, cuota, generar).** RF-11, RF-21, RF-22b, RF-25, RF-40, RF-41
  - Hecho cuando: `Salud360OrtodonciaEscrituraReglasTest` pasa de rojo a verde y la suite Unit de A está en verde.
  - Hecha (2026-12-12): commit local `c93302c` en `salud360-api` (sin push). Test nuevo 39 / 89 (rojo: 39 errores, clase
    inexistente → verde); Unit 595 / 1122. API: `historiaMedica`, `examenClinico`, `examenIntrabucal` (devuelven los campos
    a guardar), `cuotaNueva`, `cambioDeCuota` (solo los enviados, en el orden de la tabla), `generar` (lista 0..n-1, 1 a 240;
    error «Cuota N: …»); todo `['error' => …]` si no vale. Decisiones fuera del plan: valor de la cuota **obligatorio** (la web
    lo exige; `MontosReglas` solo deja vacío = 0) y todos los errores de monto con el texto único de RF-21; casillas ausentes o
    null = 0, otro valor que no sea sí/no → 422 nombrando la casilla; medicación vacía = null (como la web con
    `ConvertEmptyStringsToNull`) y ≤ 65.535 bytes; cuota ≤ 191 **caracteres** (`mb_strlen`), descripción/extra en bytes.
- [x] **S2. [A] `PUT pacientes/{id}/historia-medica`, `/examen-clinico`, `/examen-intrabucal`.** RF-10, RF-12 a RF-14, RF-40, RF-42, RF-43
  - Hecho cuando: tests Unit en verde; curl contra la copia local (crea sin fila, pisa la de menor id, `consulta_id` pasa a
    la de referencia también tipo 1, sin SI/NO 422, misma clave = misma respuesta, licencia vencida 403, fuera de cartera
    403); limpieza por id y por clave; foto igual salvo lo creado y borrado.
  - Hecha (2026-12-12): commit local `61963de` en `salud360-api` (sin push). `EscrituraController::guardarHistoriaMedica`,
    `guardarExamenClinico`, `guardarExamenIntrabucal` (tipos de envío `historia_medica`, `examen_clinico`, `examen_intrabucal`;
    regla de S1 → referencia → `guardarSeccion`, que pisa la fila de menor id bloqueada o la crea) + `OrtodonciaEscrituraReglas::
    TABLAS` y `filaDeSeccion` (puro) + 3 rutas. Respuesta `{ok, <sección>}` con `HistoriaReglas` (igual a la lectura). Tests:
    `Salud360OrtodonciaSeccionesEscrituraTest` nuevo (7 / 49; rojo: 3 errores y 4 fallas → verde) y `CON_REFERENCIA` de
    `Salud360EscrituraReferenciaTest` con las tres (rojo → verde); Unit 602 / 1180. Curl 24/24 contra la copia local (datos
    inventados 99xxxx, claves `odo:prueba108s2:%`; la 1.ª pasada dio 23/24 por un control mal escrito —la lectura muestra la
    medicación null como `""`— y se repitió entera tras limpiar). Base igual antes y después (`CHECKSUM` + esquema +
    `AUTO_INCREMENT` + hash de `odontogramas`; solo cambia el `CHECKSUM` inestable de `odontogramas`), `.env`, caché y tokens
    iguales. Fuera del plan: ninguna (la medicación vacía viaja como `""` en la respuesta, como en la lectura).
- [x] **S3. [A] `POST pacientes/{id}/plan-pagos` (una o varias), `PUT plan-pagos/{id}`, `DELETE plan-pagos/{id}`.** RF-20, RF-23 a RF-28, RF-41 a RF-43
  - Hecho cuando: tests Unit en verde; curl (alta, generar todo o nada, cambio parcial con y sin `pagado`, referencia solo
    en la cuota tocada, borrado, 404 «Esa cuota ya no existe en la web», reintento de un envío aplicado); `plan_tratamiento_pagos`
    y saldos sin cambios; limpieza y foto igual.
  - Hecha (2026-12-12): commit local `a71dfe7` en `salud360-api` (sin push). `EscrituraController::agregarCuotas` (tipo
    `cuota_alta` o, con `cuotas`, `cuotas_generar`; regla de S1 → referencia → inserta; 201 `{ok, cuota}` o `{ok, cuotas}` en
    el orden recibido), `cambiarCuota` (`cuota_editar`, `envioDeLaFila` sobre `plan_pagos`, solo los campos enviados +
    `consulta_id` de la referencia; 200 `{ok, cuota}`), `borrarCuota` (`cuota_baja`, borrado físico; 200 `{ok, eliminado}`);
    `CUOTA_NO_EXISTE` = «Esa cuota ya no existe en la web» (404 `no_encontrado` por `envioDeLaFila`, con el reintento de la
    104) + `OrtodonciaEscrituraReglas::tipoDeAltaDeCuotas` y `filaDeCuota` (puras) + 3 rutas. Respuesta de cada cuota con
    `HistoriaReglas::cuota` (igual a la lectura). Tests: `Salud360OrtodonciaPlanPagosEscrituraTest` nuevo (10) y
    `CON_REFERENCIA` con `agregarCuotas` y `cambiarCuota` (rojo: 14 tests, 3 errores y 8 fallas → verde 14 / 104); Unit
    612 / 1244. Curl 43/43 contra la copia local (datos inventados 99xxxx, claves `odo:prueba108s3:%`; saldo de un trabajo
    puesto mal a propósito para ver que nada lo recalcula). Base igual antes y después (`CHECKSUM` + esquema + `AUTO_INCREMENT`
    + hash de `odontogramas`; solo cambia el `CHECKSUM` inestable de `odontogramas`), `.env`, caché y tokens iguales; los
    perfiles que creó la asignación automática al entrar (106) se vaciaron como estaban. Fuera del plan: ninguna (el valor
    viaja con punto: la coma la convierte la app con `montoParaEnviar`; `pagado` acepta `true/false/1/0/"1"/"0"/"true"/"false"`).
- [x] **S4. [A] Documentación, pasada de punta a punta y lista de archivos con MD5 (`cedae9a` y nuevo).** RF-44
  - Hecho cuando: `md/API_SALUD360_ODONTOLOGIA.md` actualizado; pasada por curl de los siete pedidos en verde con la base
    igual al final; lista `git diff --name-status cedae9a salud360-api` (sin tests ni md) con MD5 base y nuevo escrita en el
    plan §7.
  - Hecha (2026-12-12): commit local `6b1c512` en `salud360-api` (solo `md/API_SALUD360_ODONTOLOGIA.md`, sin push). Doc:
    sección «Escritura de ortodoncia (spec 108)» (siete pedidos, tipos de envío, reglas y textos de error, gana lo último sin
    409, forma de las respuestas, cuota que ya no existe, servidor sin la 108 = 404 sin `codigo`), pendiente de despliegue
    con orden API → app, códigos de error, «Qué escribe y qué no», ejemplos curl y la pasada. Curl de punta a punta 32/32 al
    primer intento contra la copia local (`/tmp/odo-108-s4`, se pierde; datos inventados 99xxxx, claves `odo:prueba108s4:%`):
    401 sin token, preflight CORS, los siete pedidos, lectura posterior, registro por tipo, saldos y demás tablas iguales,
    licencia vencida 403. Base igual antes y después (solo cambia el `CHECKSUM` inestable de `odontogramas`, con su MD5
    igual), `.env`, caché y tokens iguales; perfiles vaciados como estaban. Unit 612 / 1244 (PHP 7.4 de MAMP). Lista de
    producción en el plan §7.1: 3 archivos (1 nuevo, 2 modificados) con MD5 en `cedae9a` y nuevo, orden, humo y vuelta atrás,
    **no ejecutada**. Fuera del plan: ninguna (el humo propuesto prueba la ruta viva con un `PUT plan-pagos` sobre un id
    inexistente, que no escribe; el humo que escribe queda sujeto a autorización y a un paciente de prueba).
  - **Tanda S cerrada.** Sigue A1.

## Tanda A — app

- [x] **A1. Reglas puras de escritura (`EscrituraOrtodoncia.kt`).** RF-11, RF-17, RF-21, RF-21b, RF-22, RF-22b, RF-23, RF-25
  - Hecho cuando: `EscrituraOrtodonciaTest` (rojo → verde) en `./gradlew :core:data:jvmTest --rerun`.
  - Hecha (2026-12-12, sin commit): `core/data/.../odontologia/EscrituraOrtodoncia.kt` (nuevo, puro) y
    `EscrituraOrtodonciaTest` (nuevo, 28; rojo: no compilaba → verde). `:core:data:jvmTest --rerun` 3518 / 0 fallas;
    `:especialidades:clinica:jvmTest --rerun` 38 / 0. API: `SeccionDeUnaFila`, `FormularioDeUnaFila`, `formularioVacio`,
    `formularioDeLaFila`, `historiaParaEnviar` (`Envio`/`Borrador`), `examenParaEnviar`; `CuotaEnPantalla`, `DatosDeCuota`,
    `datosDeCuota`, `formularioDeCuota`, `cuotaAdicional(hoy)`, `validarCuota(editada, original?)`, `camposDeCuotaNueva`,
    `camposCambiados`, `validarGenerar`, `cuotasGeneradas(…, hoy)`. Fuera del plan: (1) textos que la spec no fija, de la
    API («Cuota: no puede estar vacía») o de la 101 (fecha: `TextosOdontologia.INGRESE_FECHA`); (2) valor de la cuota
    obligatorio (vacío = aviso de valor, como la API); (3) al editar se validan solo los campos cambiados (no solo el valor
    de RF-21b), porque son los únicos que viajan (RF-25) y la API valida solo esos; (4) cantidad vacía en «Generar» = 0;
    (5) el tope de la medicación (65.535 bytes) no se valida en la app (la spec no lo pide; la API lo rechaza con RF-31).
  - Verificación pedida (`secciones_escritura`): la app no la usa para decidir; `OdontologiaBackend.seccionesQueEscriben`
    es `SECCIONES_ESCRITURA` (las cinco de la 104) fijo cuando hay API de escritura (cambio del 2026-12-01). No hace falta
    cambiar el servidor; las cuatro nuevas se habilitan en la app (A2 los códigos de sección de las acciones + la lista que
    consulta `escribe()`, A4 `noEnLectura`/`escribeEnLaWeb`, A5 la etiqueta «Solo lectura»).
- [x] **A2. Acciones nuevas en la cola de la 104 y API de escritura de la app.** RF-3, RF-15, RF-20, RF-40 a RF-43
  - Hecho cuando: `EscrituraOdontologiaTest` y `OdontologiaEscrituraApiTest` ampliados (rojo → verde) en
    `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-12, sin commit): `EscrituraOdontologia.kt` (siete acciones al final del enum con códigos = tipos de envío
    y su sección; `SECCIONES_ESCRITURA_ORTODONCIA` y `SECCIONES_QUE_ESCRIBEN`; `IdsOdontologiaPropios.cuota`/`generacion`;
    `sumarALaCola`: secciones de una fila reemplazables, cambio de cuota junto a su alta sin salir, baja de cuota `odp-` sin
    salir sin mandar, cambio/baja dentro de un generar sin salir; `datosDeGenerar`, `cuotasDelEnvio`, `cubre`), `estadoVisible` y
    `clavesDeLaAccion` con `cubre`; `OdontologiaEscrituraApi` + remota (`guardarSeccionDeUnaFila`, `agregarCuota`,
    `generarCuotas`, `cambiarCuota`, `borrarCuota`); `OdontologiaBackend.escribe` con `SECCIONES_QUE_ESCRIBEN`;
    `OdontologiaRepository.nuevaConsulta` con la misma lista. Tests: `EscrituraOdontologiaTest` 37 (7 nuevos + códigos),
    `OdontologiaEscrituraApiTest` 18 (5 nuevos), `OdontologiaBackendTest` 49 (asserts de `escribe`); rojo: no compilaban → verde.
    `:core:data:jvmTest --rerun` 3531 / 0 fallas; `:especialidades:clinica:jvmTest --rerun` 38 / 0;
    `:especialidades:odontologia:jvmTest --rerun` 186 / 0; `-Pentorno=dev :composeApp:compileKotlinWasmJs --rerun` y
    `:features:hc`/`:especialidades:odontologia:compileKotlinJvm` OK. Fuera del plan: (1) `seccionesQueEscriben` (lo que mira la
    pantalla para «Solo lectura») sigue con las cinco; solo `escribe()` suma las cuatro, para no cambiar pantallas ni los
    asserts «las cinco» antes de la A5; (2) generar = un envío con id `odp-g…` y las cuotas (id `odp-q…` + campos) en JSON en
    `datos["cuotas"]`; `cubre` extiende `estadoVisible`/`seDejaPisar`/`clavesDeLaAccion` a sus cuotas (RF-29); (3) varios
    cambios de una misma cuota ya salida o de la web no se juntan (cada uno lleva solo sus campos, RF-20); (4) para compilar,
    ramas provisorias: `OdontologiaEnvio.mandar` falla con las siete (A3), `descripcionDelEnvio` da el nombre de la sección y
    `datoDelEnvio` null (A7), `seccionDelEnvio` ya con su sección `odo_*`; (5) los dobles de la API en tests
    (`EscrituraOdontologiaQueNoSeLlama`, `ApiFalsa` de `OdontologiaEnvioTest`) suman los cinco métodos sin uso.
- [x] **A3. Motor de envío: confirmación de secciones de una fila y de cuotas, baja confirmada, cuota que ya no existe.** RF-16, RF-26, RF-28, RF-28b, RF-30
  - Hecho cuando: `OdontologiaEnvioTest` ampliado (rojo → verde) en `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-12, sin commit): `sync/OdontologiaEnvio.kt` (`mandar` con las siete: sección entera, alta, generar con las
    cuotas de `cuotasDelEnvio`, cambio con solo sus campos, baja; todas con su consulta de referencia salvo la baja;
    `Respuesta.DeSeccion`/`DeCuotas`; confirmación: la sección pasa a `odw-<sección>-<ficha>` con lo devuelto, cada cuota de
    `odp-q…` a `odw-q…` —en generar, por orden— con `PREFIJO_REEMPLAZO` y la cola repuntada; baja → fila borrada sin marca;
    `descartar` de un alta de cuotas oculta cada cuota y descarta sus cambios) y `repos/OdontologiaBackend.kt` (`filaDeSeccionWeb`
    y `filaDeCuotaWeb`, compartidas con la lectura de la 105, que pasa a usarlas sin cambio de criterio). Tests:
    `OdontologiaEnvioTest` 44 (9 nuevos; rojo: 9 fallas → verde). `:core:data:jvmTest --rerun` 3540 / 0 fallas;
    `:especialidades:clinica:jvmTest --rerun` 38 / 0; `:especialidades:odontologia:jvmTest --rerun` 186 / 0;
    `-Pentorno=dev :composeApp:compileKotlinWasmJs --rerun`, `:features:hc`/`:especialidades:odontologia:compileKotlinJvm` OK.
    Fuera del plan: (1) RF-30 al confirmar: si quedan otros envíos vigentes del mismo dato (uno ya salido y otro cargado
    después), la fila confirmada lleva lo del dispositivo encima de lo de la web hasta que se confirme el último (solo en las
    acciones de la 108; la 104 sigue igual); (2) la confirmación de una sección o cuota quita su «Ya no figura en la web» (RF-14:
    la web la vuelve a crear); (3) descartar el alta de cuotas (una o un «Generar») descarta también los cambios de esas cuotas
    que quedaban en la cola: si no, saldrían contra un id `odp-` que la web nunca tuvo; (4) una respuesta de sección que no se
    entiende no se guarda (queda la del dispositivo hasta la próxima lectura) y el envío sale de la cola: reintentarlo daría lo
    mismo.
- [x] **A4. Repositorio y lectura: escritura de las cuatro secciones, borrador de la historia médica, cuotas por
  `filaActiva`/`idVigente`, lo pendiente no se pisa, marca de la 105 sin envío.** RF-1, RF-11b, RF-13, RF-24, RF-28c, RF-29b, RF-30
  - Hecho cuando: `OdontologiaRepositoryEscrituraTest` y `OdontologiaBackendTest` ampliados (rojo → verde) en
    `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-12, sin commit): `repos/OdontologiaRepository.kt` (`guardarHistoriaMedica` → `HistoriaParaEnviar`: con SI/NO
    la sección entera a la cola y el borrador se borra, sin SI/NO el borrador en `paciente_extra` `odo_borrador_historia_<paciente>`
    `dirty = 0`; `borradorHistoriaMedica`, `descartarBorradorHistoriaMedica`; `guardarExamen`; las tres en la fila visible
    `odw-<sección>-<ficha>` —o `odp-<sección>-<paciente>` mientras se crea la ficha— con la referencia en la consulta desde la que se
    guarda; sin cambios respecto de lo que figura en la web no escribe ni manda; `agregarCuota`, `generarCuotas` (un envío, ids
    `odp-q…`, `alta` = reloj + i para ordenar después de las de la web de su fecha), `editarCuota` (solo `camposCambiados`, referencia
    a esa consulta), `marcarCuotaPagada`, `eliminarCuota`, todas por `filaActiva`/`idVigente`; `observarOrtodoncia` suma
    `borradorHistoria`), `odontologia/EscrituraOrtodoncia.kt` (borrador: `claveDelBorradorDeHistoria`, `valorDelBorradorDeHistoria`,
    `borradorDeHistoria`), `SeccionesOrtodoncia.kt` (`OrtodonciaDelPaciente.borradorHistoria`), `FichaOdontologia.kt`
    (`IdsFichaPendiente.seccion`) y `repos/OdontologiaBackend.kt` (`marcar`: la fila que la web rechazó por inexistente pierde la
    marca «Ya no figura» que le hubiera puesto una lectura anterior, RF-28). Tests: `OdontologiaRepositoryEscrituraTest` 30 (11
    nuevos), `OdontologiaBackendTest` 53 (4 nuevos); rojo: no compilaban → verde. `:core:data:jvmTest --rerun` 3555 / 0 fallas;
    `:especialidades:clinica:jvmTest --rerun` 38 / 0; `:especialidades:odontologia:jvmTest --rerun` 186 / 0;
    `-Pentorno=dev :composeApp:compileKotlinWasmJs --rerun`, `:features:hc`/`:especialidades:odontologia:compileKotlinJvm` OK.
    Fuera del plan: (1) secciones con la ficha en camino (`IdsFichaPendiente.seccion`; el motor ya las pasa al id de la ficha al
    confirmar); (2) una sección marcada «Ya no figura en la web» se manda aunque no cambie (la web la vuelve a crear, RF-14); (3) lo
    inválido falla con `IllegalArgumentException` y el aviso de la A1 sin tocar nada; (4) quitar la marca en RF-28 vale también para
    las filas de la 104 (RF-41 dice lo mismo). **Sin resolver (decisión del usuario):** un texto que la web vacía (medicación,
    descripción/extra de una cuota) no se borra en la app al releer: lo pide la 105 RF-39 (= 102 RF-57) y lo fija su test
    `un_valor_distinto_reemplaza_y_un_vacio_no_pisa_en_las_secciones_nuevas`; con la escritura, guardar la historia médica entera
    reenvía la medicación vieja. Opciones en `memoria/odontologia.md` (108 A4).
- [x] **A4b. «La web manda» en la lectura de las cuatro secciones de ortodoncia (cambio de requisitos del 2026-12-12).** RF-16b, RF-30
  - Qué: en la lectura del bloque `ortodoncia` (`OdontologiaBackend` / `LecturaOrtodoncia`), una fila completa y válida
    reemplaza todos sus valores, también los textos vacíos, salvo que el dato tenga un envío pendiente o rechazado; con
    error, fila mal formada, sin bloque o clave ausente, no se vacía nada.
  - Hecho cuando: el test `un_valor_distinto_reemplaza_y_un_vacio_no_pisa_en_las_secciones_nuevas` se reemplaza por tests que
    fijan: medicación y descripción/extra vaciados en la web se vacían en la app; con un envío pendiente no; clave ausente o
    fila mal formada no vacía; y un guardado de la historia médica después de la relectura no manda la medicación vieja (rojo →
    verde); `./gradlew :core:data:jvmTest --rerun` en verde.
- [x] **A5. Pantallas editables de Historia médica, Examen clínico y Examen intrabucal («Cargar», borrador, estados; solo
  lectura en la vista sin consulta).** RF-1, RF-2, RF-11, RF-11b, RF-17, RF-30, RF-31
  - Hecho cuando: tests de estados en `./gradlew :especialidades:odontologia:jvmTest --rerun` en verde y compilan
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`, `compileAndroidMain`, `compileKotlinIosSimulatorArm64`.
  - Hecha (2026-12-14, sin commit): `especialidades/odontologia`: `EstadoOrtodoncia.kt` (nuevo: `EstadoSeccionDeUnaFila`, falseable
    como `EstadoAlerta`; `codigoDeSeccion`, `accionDeSeccion`, `etiquetaDeOrtodoncia`), `SeccionesOrtodonciaUi.kt` (las tres de
    una fila con `SeccionDeUnaFilaTarjeta`: `rememberEntorno` con el código del servidor, autoguardado 600 ms en el `viewModelScope`
    → `guardarHistoriaMedica`/`guardarExamen` con la consulta abierta como referencia, `LocalGuardandoConsulta`, marca «Ya no
    figura», estado de envío y Reintentar/Descartar de la 104 (`EnvioDelDato` + `datoDeLaAccion`), aviso del borrador con
    «Descartar», «Sin datos cargados en la web» con «Cargar»; el plan de pagos sigue en solo lectura con su chip hasta la A6),
    `VistaSoloLecturaOdontologia.kt` (las tres con `enLaVistaSinConsulta = true`: solo lectura y chip «Solo lectura»),
    `EstadoOdontologia.kt` (`Autoguardado.descartarPendiente`). `core/data`: `OdontologiaBackend.seccionesQueEscriben` =
    `SECCIONES_QUE_ESCRIBEN` (las cinco + las cuatro, la misma lista de `escribe()`); asserts «las cinco» de `OdontologiaBackendTest`
    y del E2E `HcOdontologiaEscrituraE2ETest` (3) pasan a esa lista. Tests: `SeccionesDeUnaFilaTest` nuevo (21; rojo: no compilaba →
    verde) y el de `OdontologiaBackendTest` (rojo: 1 falla → verde). `:core:data:jvmTest --rerun` 3560 / 0 (la primera corrida dio
    1 falla en el inestable conocido `OdontologiaEnvioTest.el_trabajo_recien_agregado…`; solo y en la segunda corrida completa,
    verde); `:especialidades:odontologia:jvmTest --rerun` 207 / 0; `:especialidades:clinica:jvmTest --rerun` 38 / 0;
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`, `compileAndroidMain`, `compileKotlinIosSimulatorArm64` (cada uno `--rerun`) OK.
    Fuera del plan: (1) `seccionesQueEscriben` suma también `plan_pagos` ya (no cambia nada visible: su tarjeta sigue con su chip
    fijo hasta la A6; así la pantalla y la cola usan una sola lista); (2) «Cargar» solo con el bloque de la web («Sin datos cargados
    en la web»): sin el bloque («La web de odontología todavía no envía esta sección») no se sabe qué hay en la web y el envío
    entero lo pisaría; (3) «Cargar» abre el formulario sin guardar: se guarda con el primer cambio o con el «Guardar» de la consulta
    (así «guardar sin marcar nada» crea la fila con todo en «no», RF-17); si mientras tanto llega una fila de la web, se muestra
    esa y el vacío no se guarda; (4) en la vista sin consulta el borrador no se muestra (se ve lo de la web, RF-11b); (5) «Descartar»
    el borrador corta también lo que esperaba el autoguardado (`descartarPendiente`); (6) sin aviso breve al guardar (la spec no
    lo pide; la cabecera dice «Guardado»/«Error al guardar»); (7) en una consulta sin API de escritura (la 102) las tres quedan
    en solo lectura sin chip (lo dice la cabecera), como las de la 104.
- [x] **A6. Pantalla editable del Plan de pagos (agregar, generar, editar, pagado, borrar con confirmación).** RF-20 a RF-27, RF-29
  - Hecho cuando: tests de estados en `:especialidades:odontologia:jvmTest --rerun` en verde y las tres compilaciones de A5.
  - Hecha (2026-12-14, sin commit): `especialidades/odontologia`: `EstadoOrtodoncia.kt` (`EstadoPlanDePagos`, falseable con
    `DatosPlanDePagos` / `DatosPlanDePagosDelRepositorio` —cada cambio con la consulta abierta como referencia—, `EdicionCuota`,
    `GenerarCuotas`, `TextosPlanDePagos`), `SeccionesOrtodonciaUi.kt` (`PlanPagosSeccion` con `rememberEntorno(ctx, "plan_pagos")`:
    «Agregar cuota» y «Generar cuotas» en diálogos, tabla con estado de envío por cuota y Reintentar/Descartar de la 104
    (`EnvioDelDato`, también para las cuotas de un «Generar» por `cubre`), «Pagado» desde la fila, lápiz → diálogo «Editar cuota»
    y borrar con `ConfirmDialog` «¿Borrar la cuota <texto> del <fecha>?»; se va `TarjetaSoloLectura`), `VistaSoloLecturaOdontologia.kt`
    (el plan con `enLaVistaSinConsulta = true`: solo lectura y chip). Tests: `PlanDePagosPantallaTest` nuevo (33; rojo: no
    compilaba → verde). `:especialidades:odontologia:jvmTest --rerun` 240 / 0; `:especialidades:clinica:jvmTest --rerun` 38 / 0;
    `:core:data:jvmTest --rerun` 3560 / 0 (sin cambios en `core/data`); `-Pentorno=dev :composeApp:compileKotlinWasmJs`,
    `compileAndroidMain`, `compileKotlinIosSimulatorArm64` (cada uno `--rerun`) OK. Fuera del plan: (1) «Agregar cuota» abre un
    diálogo con la «Cuota adicional» de hoy en vez de crear la fila al toque como la web: el valor es obligatorio (A1/API) y así
    no queda una cuota inválida en la cola; (2) «Agregar»/«Generar» solo con el bloque de la web o con cuotas ya traídas (como
    «Cargar» de la A5); (3) el diálogo de edición no tiene «Pagado» (se cambia desde la fila, un envío aparte, RF-20); (4) una
    cuota sin valor en centavos no muestra el lápiz (se puede pagar y borrar); (5) textos que la spec no fija: «Agregar cuota»,
    «Generar cuotas», «Editar cuota», «Cuotas iniciales»/«Valor de cada inicial», «Cuotas mensuales»/«Valor de cada mensual»,
    avisos breves «Cuota agregada», «Cuotas generadas», «Cuota actualizada», «Cuota borrada», «No se pudo guardar en el
    dispositivo», y en la confirmación sin fecha, sin «del»; (6) la cantidad de «Generar» se escribe solo con dígitos (hasta 3; lo
    demás lo avisa `validarGenerar`) y los valores con la regla de la 104 (`aceptarMontoConDecimales`: lo que no cumple no entra,
    así «10,555» no se puede escribir); (7) un aviso de validación del repositorio (`IllegalArgumentException`) se muestra tal cual;
    (8) «Esa cuota ya no existe en la web» como aviso breve si al editar/pagar/borrar la cuota ya no está en el dispositivo; el del
    envío rechazado es el de la 104 («No se pudo enviar: Esa cuota ya no existe en la web» con Reintentar/Descartar).
- [x] **A7. Contador: descripción de los envíos nuevos.** RF-32, RF-33
  - Hecho cuando: `EnviosQueNoSeVenTest` y `ListaDelContadorTest` ampliados (rojo → verde) en `:core:data:jvmTest --rerun`
    y `:especialidades:odontologia:jvmTest --rerun`.
  - Hecha (2026-12-14, sin commit): `odontologia/EnviosQueNoSeVen.kt` (`DatoDelEnvio.Cuota(fecha?, texto, valor?)`;
    `descripcionDelEnvio`: historia médica y exámenes por su nombre; alta/cambio/baja de cuota «dd/mm/aaaa · <texto> · Valor
    <monto>» con la fila del dispositivo o, sin ella, con los datos del envío —el cambio lleva solo sus campos; la baja, nada →
    «Plan de pagos»—; «Generar» «N cuotas · del <primera> al <última>» —una fecha si son iguales, «1 cuota» en singular, datos que
    no se entienden → «Plan de pagos»—) y en `especialidades/odontologia`: `ListaDelContador.kt` (`FilasDelPaciente.cuotas`,
    `datoDelEnvio` busca la cuota por id en su sección; generar y secciones de una fila sin buscar) y `EscrituraOdontologiaUi.kt`
    (`observarEnviosQueNoSeVen` suma `observarOrtodoncia(...).cuotas`). Reintentar/Descartar de un «Generar» desde la lista ya
    funcionaban: el elemento lleva el id `odp-g…` y `clavesDeLaAccion` (con `cubre`) da el envío del generar, igual que desde
    cada cuota; queda fijado en un test. Tests: `EnviosQueNoSeVenTest` 31 (7 nuevos; catálogo del test con las cuatro secciones
    de ortodoncia), `ListaDelContadorTest` 7 (2 nuevos); rojo: no compilaban → verde. `:core:data:jvmTest --rerun` 3567 / 0;
    `:especialidades:odontologia:jvmTest --rerun` 242 / 0; `:especialidades:clinica:jvmTest --rerun` 38 / 0;
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`, `:especialidades:odontologia:compileAndroidMain` y
    `compileKotlinIosSimulatorArm64` (cada uno `--rerun`) OK. Fuera del plan: (1) orden «fecha · texto · Valor» como el plan y el
    trabajo de la 107 (la spec enumera texto, fecha y valor sin fijar orden); (2) la etiqueta «Valor» antes del monto (como «Debe»/
    «Haber»); (3) el «Generar» se describe con sus fechas (mínima y máxima) además de la cantidad, para identificarlo (107 RF-22);
    (4) la cuota se describe con lo que muestra la fila (ya con el cambio aplicado), como las filas de la 107.
- [x] **A8. E2E contra la copia local (se saltea sin propiedades).** RF-10 a RF-28, RF-44
  - Hecho cuando: `HcOdontologiaEscrituraE2ETest` ampliado corre una vez en verde con `--rerun` contra la copia local; base,
    disco, `.env` y tokens iguales antes y después.
  - Hecha (2026-12-14, sin commit): `HcOdontologiaEscrituraE2ETest.escribeLasSeccionesDeOrtodonciaComoLaApp` (propiedad nueva
    `salud360.test.hc.odontologia.dni.ortodoncia.escritura` en `core/data/build.gradle.kts`; pide además `.escritura=si`; escenario y
    SQL de preparación y limpieza en su KDoc: paciente 990801, consultas 990811 tipo 1 en curso / 990812 tipo 5, historias
    990821/990822, intrabucal 990831, cuotas 990840–990844, trabajo 990851 con saldo mal a propósito; claves `odo:e2e108%`).
    Recorre por repositorio → cola → motor real → API → lectura: historia sin SI/NO = borrador sin envío y «Descartar»; con SI
    pisa la de menor id (990822 intacta, comprobado por SQL) con la referencia; otro dispositivo la vacía y la app la vacía al
    releer y no la reescribe (RF-16b); sin cambios no manda (RF-15); examen clínico sin cargar creado todo en «no» y el intrabucal
    pisado entero; cuota agregada («1500,5» → 1500.50), «Generar» 2 + 3 sin tocar las demás, cambio de solo la descripción de la
    negativa (valor intacto, referencia a la general), edición de la pagada, «Pagado», misma clave dos veces = una cuota, cuota
    borrada en la web con un cambio («Esa cuota ya no existe en la web»; descartando y releyendo), sin cambio («Ya no figura»),
    bajas desde la app sin marca, saldos intactos y ninguna consulta nueva. Corrida contra la copia local (`/tmp/odo-108-a8`, se
    pierde): 1.ª cortó antes de escribir (la consulta «en curso» es `activo = 2`, el escenario tenía 1), 2.ª falló en RF-28 (ver
    abajo; se restauró), 3.ª falló por el test (`single()` con el envío descartado en la cola; se restauró), 4.ª **verde**
    (16 envíos registrados, 16 claves distintas). Base igual antes y después de cada corrida (solo cambia el `CHECKSUM` inestable
    de `odontogramas`, con su hash igual), disco, `.env`, caché, git de A y tokens (token creado con PHP 7.4 y borrado, `AUTO_INCREMENT`
    52) iguales; perfiles de la 106 vaciados como estaban. Sin propiedades se saltea (los cinco tests del archivo). Batería:
    `:core:data:jvmTest --rerun` 3568 / 0; `:especialidades:odontologia:jvmTest --rerun` 242 / 0; `:especialidades:clinica:jvmTest
    --rerun` 38 / 0. RF-44 (API sin la 108) y licencia vencida no van en el E2E (la copia tiene la 108): quedan en
    `OdontologiaEnvioTest` y en el curl de S4. Fuera del plan: (1) **hallazgo, sin corregir (no es de la A8):** cuota con
    «Esa cuota ya no existe en la web» **descartada primero y releída después** queda inactiva (no se ve) pero con la marca
    «Ya no figura» guardada en `paciente_extra`: `OdontologiaBackend.marcar` solo la evita si el envío sigue rechazado al releer
    (camino «releer sin descartar», que sí queda sin marca). Igual que el trabajo de la 104 (RF-41). No se ve en pantalla (la fila
    inactiva no se dibuja), pero no cumple la letra de RF-28; el test fija lo visible en ese camino y la ausencia de marca en el
    otro. Decide el usuario si se corrige (`/sdd-change` o tarea aparte) — **resuelto después** (vuelta 1 de la validación,
    2026-12-14; ver A9, pendiente 1); (2) RF-14 (fila borrada en la web antes del envío) no
    se prueba acá: la API no borra secciones de una fila; quedó en el curl de S2.
- [x] **A9. Cierre: batería, lista de producción (MD5, orden API → app, humo) y prueba manual.** Todos
  - Hecho cuando: `:core:data`, `:core:ui`, `:especialidades:clinica`, `:especialidades:odontologia` con `jvmTest --rerun` y
    la suite Unit de A en verde; plan §6 y §7 listos para el usuario y **no ejecutados en producción**;
    `memoria/odontologia.md` al día. Sin push en ningún repo.
  - Hecha (2026-12-14, sin commit en salud360, sin push en ningún repo). Batería: `./gradlew :core:data:jvmTest --rerun
    :core:ui:jvmTest --rerun :especialidades:clinica:jvmTest --rerun :especialidades:odontologia:jvmTest --rerun --continue`,
    una corrida, sin fallas (tampoco los dos inestables): `core:data` 3568 / 0, `core:ui` 18 / 0, clínica 38 / 0, odontología
    242 / 0 (contados en los XML de resultados). Unit de A (PHP 7.4 de MAMP, `6b1c512`, árbol limpio) 612 tests / 1244
    aserciones. Compilan `-Pentorno=dev :composeApp:compileKotlinWasmJs --rerun :composeApp:compileAndroidMain --rerun
    :composeApp:compileKotlinIosSimulatorArm64 --rerun`. Lista de producción del plan §7.1 revisada («Revisión de A9»): los MD5
    del árbol de A y de `cedae9a` coinciden con la tabla y `git diff --name-status cedae9a salud360-api` (sin tests ni md) sigue
    con los 3 archivos. **No se ejecutó nada en producción.** **Spec 108 implementada; falta la prueba manual del usuario**
    (abajo) y el despliegue con aprobación aparte (API antes que la app).
  - **Pendientes conocidos:**
    1. ~~RF-28 (hallazgo de la A8): cuota rechazada «Esa cuota ya no existe en la web», descartada y después releída → inactiva
       con la marca «Ya no figura».~~ **Resuelto (2026-12-14, corrección vuelta 1 de la validación, sin commit):**
       `OdontologiaBackend.marcar` no marca (y le quita la marca de una lectura anterior) a la fila de la web que no vino, está
       inactiva y tiene un envío `Descartado`: el descarte solo oculta una fila `odw-` cuando la web respondió que ya no existe
       (`ocultaAlDescartar`), así que no hace falta recordar nada (sin migración ni datos nuevos). RF-28c (borrada en la web sin
       envío, o con un envío descartado que no la ocultó) y RF-28b siguen igual. Vale también para el trabajo de la 104 (RF-41).
       Tests: `OdontologiaBackendTest` 4 nuevos (cuota descartada y releída; marcada antes, descartada y releída; trabajo de la
       104; guardia RF-28c con descarte que no oculta), rojo 3 fallas → verde; E2E de la A8 con el assert de la marca también en
       el camino «descartar → releer» (no corrido). `:core:data:jvmTest --rerun` 3572 / 0; `:especialidades:odontologia:jvmTest
       --rerun` 242 / 0; `:especialidades:clinica:jvmTest --rerun` 38 / 0; `-Pentorno=release :composeApp:compileKotlinWasmJs` OK.
    2. Heredado de la 104 (anotado en la A3): si el **alta** de una fila nueva (`odp-`) queda rechazada, un cambio posterior de
       esa fila sale igual, falla al buscar la fila y queda «En espera» para siempre (con reintentos). Vale para cuotas y para
       las filas de la 104.
  - **Prueba manual (usuario).** Reúne la del plan §6 y lo que quedó a mano de la A5, la A6 y la A7. `./gradlew devWeb` contra la
    copia local de la Mac (MAMP `:8888`: turnos y la API de odontología de A en `salud360-api`, `6b1c512`); **nunca producción**.
    Anotar ✅/❌ por paso; un ❌ va a `/sdd-change` o a una tarea de corrección. Antes, la prueba conjunta de la 105 (T10) si no
    se pasó.
    - **Preparación.** Médico de prueba con perfil «Ortodoncia» (las cuatro secciones) y licencia vigente; un paciente de su
      cartera con una consulta tipo 1 en curso, una tipo 5 y filas inventadas en `medical_histories`, examen clínico, examen
      intrabucal y `plan_pagos` (sirve el SQL del KDoc de `HcOdontologiaEscrituraE2ETest.escribeLasSeccionesDeOrtodonciaComoLaApp`,
      paciente 990801, con su limpieza), una cuota con valor negativo cargada por SQL y un trabajo realizado con saldo conocido;
      otro paciente sin examen clínico ni intrabucal pero con el bloque `ortodoncia`. Foto de la base antes (método de la A8).
    - **1. Historia médica** (consulta de ortodoncia y otra de odontología general): las casillas y la medicación se editan;
      sin SI/NO → aviso «Falta elegir SI o NO en tratamiento médico», sin estado de envío ni suma en el contador, botón
      «Descartar» que vuelve a lo de la web; elegir SI → «Falta enviar» → ~4 s → confirmado; en la base `tratamiento_medico` =
      `si`, la fila de **menor id** pisada y su `consulta_id` = la consulta abierta. Un «Si» con mayúscula de la web se abre sin
      opción. Vaciar la medicación en la web, reabrir: vacía en la app; guardar una casilla: la medicación sigue vacía en la web
      (RF-16b).
    - **2. Exámenes:** Examen clínico e intrabucal, casillas independientes; en la web, todas las casillas y la referencia
      cambiada. Abrir y no tocar: no sale nada (RF-15). Varios cambios seguidos: un solo envío.
    - **3. «Cargar» (RF-17):** paciente sin examen → «Sin datos cargados en la web» y «Cargar»; abrir y «Guardar» de la consulta
      sin marcar nada → fila con todo en «no». Con la API sin el bloque (`git switch --detach 87ffa12` en A con el árbol limpio y
      después `git switch salud360-api`), en un navegador limpio: «La web de odontología todavía no envía esta sección», sin
      «Cargar».
    - **4. Plan de pagos:** «Agregar cuota» abre el diálogo con «Cuota adicional» y la fecha de hoy; sin valor → aviso de valor;
      «1500,5» → en la web 1500.50. «Generar cuotas»: 0 + 0 → «Generá al menos una cuota»; 121 → «Cantidad: un número entero de 0
      a 120»; «10,555» no se puede escribir; 2 iniciales + 3 mensuales → «Cuota inicial 1…2», «Cuota mensual 1…3» al final, con
      fecha de hoy y sin pagar; en la web las existentes intactas (también las pagadas). Lápiz → «Editar cuota» de una pagada
      (cambia); «Pagado» desde la fila (un envío aparte); borrar → «¿Borrar la cuota <texto> del <fecha>?» y desaparece en la web
      (borrado físico). Cada cuota con su estado de envío y el orden de la 105.
    - **5. Cuota negativa:** cambiar solo la descripción → sale sin aviso de valor; en la web el valor negativo intacto.
    - **6. Cuotas que la web ya no tiene:** borrar una en la web y reabrir → sigue con «Ya no figura en la web». Borrar en la web
      otra con un cambio pendiente en la app (p. ej. sin señal) → al enviar, «No se pudo enviar: Esa cuota ya no existe en la
      web» con «Descartar»; descartar → desaparece y no se recrea; reabrir: sin marca `odo_ausente_<id>` en `paciente_extra`.
    - **7. Sin señal** (DevTools → Offline): cargar historia, examen y una cuota → «En espera»; al volver salen una sola vez (una
      fila por clave en `salud360_envios`). Vista sin consulta («Nueva consulta» sin crear o sin ficha): las cuatro en solo
      lectura con chip «Solo lectura», sin borrador ni «Cargar».
    - **8. Contador (A7):** con un envío rechazado de una cuota (p. ej. el del paso 6) o de una sección, quitar la sección del
      perfil u ocultarla → el chip abre «Envíos de secciones que no se ven» con «Historia médica» / «Examen clínico» / «Examen
      intrabucal», la cuota como «dd/mm/aaaa · <texto> · Valor <monto>» y un «Generar» como «N cuotas · del … al …»;
      Reintentar/Descartar desde ahí (el de un «Generar» descarta todas sus cuotas). Reponer la sección.
    - **9. Saldos:** agregar, pagar y borrar cuotas no cambia el saldo del Trabajo realizado, «De tus trabajos» ni Deudores.
    - **10. Otras HC:** clínica y pediatría, una consulta cada una: cabecera y secciones como antes.
    - **Al terminar:** limpiar con el SQL del KDoc (por paciente, id y clave `odo:%`), devolver el perfil del médico de prueba,
      restaurar A si se movió y comparar la foto de la base.
    - **Nota (2026-12-14):** el paso 3 («Cargar») queda reemplazado por el de la A10.

## Cambio de requisitos del 2026-12-14

- [x] **A10. Formulario directo en las secciones de una fila sin cargar (sin «Cargar»); la fila se crea solo con el primer
  cambio.** RF-17, RF-17b, RF-17c, RF-11, RF-11b, RF-15
  - Qué: quitar «Cargar»; en una consulta listada, una sección sin fila (bloque presente) muestra el formulario vacío con el
    aviso «Sin datos cargados en la web»; la Historia médica sin SI/NO elegido; el «Guardar» de la consulta y abrir la tarjeta
    no crean nada si no hubo cambios; el primer cambio crea la fila (Historia médica: además con SI/NO, si no, borrador); sin
    bloque y en la vista sin consulta, solo lectura con el texto de la 105. Plan de pagos sin cambios.
  - Hecho cuando: tests nuevos (rojo → verde) de la regla pura de «hay algo que guardar» en `:core:data:jvmTest --rerun`
    (formulario vacío sin cambios → nada; un cambio → la sección entera con lo no marcado en «no»; historia sin SI/NO →
    borrador) y del estado de la tarjeta en `:especialidades:odontologia:jvmTest --rerun` (sin «Cargar»: formulario con aviso
    con bloque; solo lectura sin bloque y en la vista sin consulta; «Guardar» de la consulta sin cambios no encola nada); los
    tests de la A5 que fijaban «Cargar» se reemplazan; compilan `-Pentorno=dev :composeApp:compileKotlinWasmJs`,
    `compileAndroidMain` y `compileKotlinIosSimulatorArm64`; paso 2 de la prueba manual del plan §6 listo para el usuario.
  - **Hecho (2026-12-15, sin commit):** regla pura `queGuardarDeUnaFila(seccion, base, form)` → `GuardadoDeUnaFila`
    (`Nada` / `Envio` con la sección entera / `Borrador`) en `odontologia/EscrituraOrtodoncia.kt` (+4 en
    `EscrituraOrtodonciaTest`). `EstadoSeccionDeUnaFila` sin `cargar`/`puedeCargar`: con el bloque, sin fila y editable, el
    formulario vacío directo con el aviso «Sin datos cargados en la web» hasta que exista la fila; un cambio que vuelve a lo que
    se ve sin cambios corta el autoguardado pendiente (no crea nada); `volcarYa` solo guarda lo pendiente. Sin el bloque y en la
    vista sin consulta, sin formulario. `SeccionesDeUnaFilaTest`: los tres de «Cargar» reemplazados, +7 nuevos (21 → 25, dos
    renombrados a RF-17c). Repositorio sin cambios (ya no escribía si nada cambiaba frente a la fila). Tests `--rerun`:
    `core:data` 3576, odontología 246, clínica 38, todo verde. Compilan `-Pentorno=release` (no `dev`, para no cambiar el
    entorno generado del `devWeb` del usuario) `:composeApp:compileKotlinWasmJs`, `compileAndroidMain` y
    `compileKotlinIosSimulatorArm64`.
  - **Corrección (vuelta 1 de la validación, 2026-12-15; decisión del usuario: corregir el código). Límite de RF-15 resuelto.**
    Cada envío de una sección de una fila lleva la foto de la fila de antes (`EnvioOdontologia.anterior`, `FilaAnterior`/`FotoDeFila`,
    JSON con valor por defecto, sin migración). `guardarExamen`/`guardarHistoriaMedica` primero prueban `deshacerSiVuelve`: si el
    formulario vuelve a como estaba antes de un envío pendiente o en espera (no enviándose ni resuelto), saca ese envío y los
    siguientes de la cola y deja la fila como estaba (con fila: la de la web con su referencia; sin cargar: la provisoria con
    `deleted = 1`, `dirty = 0`); si ya salió, se manda el nuevo estado como antes. Historia médica: un borrador igual a lo que se ve
    sin él no se guarda (y se borra). La pantalla compara contra lo guardado en el dispositivo (`enElDispositivo`), no contra la
    lectura, para que la vuelta llegue al repositorio aunque la lectura nueva no haya llegado. Tests: `OdontologiaRepositoryEscrituraTest`
    +7, `SeccionesDeUnaFilaTest` +1; `core:data` 3583, odontología 247, clínica 38, verde; wasmJs (release), Android e iOS compilan.
    Queda una ventana mínima: si el motor leyó el envío y todavía no lo marcó «Enviando» cuando se deshace, sale igual (como antes
    de la corrección; la próxima lectura muestra lo de la web).
  - **Prueba manual (reemplaza el paso 3 de la A9):** `./gradlew devWeb` contra la copia local (nunca producción), paciente sin
    examen clínico en la web: (a) abrir la consulta y desplegar «Examen clínico»: el formulario vacío aparece solo, sin
    «Cargar», con «Sin datos cargados en la web» arriba; la Historia médica sin cargar, sin SI ni NO. (b) Tocar «Guardar» de la
    consulta sin tocar nada → en la base no aparece fila nueva ni envío en `salud360_envios`. (c) Marcar una casilla y
    desmarcarla enseguida (menos de medio segundo) → nada; marcarla, esperar «Falta enviar» y desmarcarla antes de los ~4 s → sin
    envío ni fila (con DevTools → Offline es más fácil: «En espera» y desmarcar); en una con fila, la referencia no cambia. (d) Marcar una casilla → «Falta enviar» → ~4 s → en la web la fila
    con esa en «sí» y las demás en «no»; el aviso desaparece. (e) Historia médica sin cargar: marcar una casilla sin SI/NO →
    «Falta elegir SI o NO…» y «Descartar» (borrador, sin envío); elegir SI → se crea. (f) Vista sin consulta y API sin el
    bloque (como el paso 3 de la A9): solo el aviso, sin formulario. Plan de pagos, igual que antes.
