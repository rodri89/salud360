# Tareas 105 — Consultas de ortodoncia y secciones nuevas

Plan: [plan.md](plan.md). Requiere la 106 y la 107 terminadas. **[A]** = fuera de este repo (copia A del Laravel de
odontología, rama `salud360-api`, commit local, **sin push ni producción**; antes del primer commit, verificar el
`.gitignore` de volcados de la 106 T1). Una tarea por vez, tests primero, todo en verde al cerrarla.

- [x] **T1. [A] Lectura: consultas tipo 1 y bloque `ortodoncia` en la historia.** RF-1 a RF-6
  - Hecho cuando: tests Unit ampliados (rojo → verde) y la suite de A en verde; curl contra la copia local con datos
    inventados (con y sin filas, dos filas del mismo paciente → menor id, cuotas con igual fecha); la historia de los
    pacientes sin datos de ortodoncia igual a la de antes salvo el bloque; base igual antes y después.
  - Hecha (2026-12-11), commit local `ce8e6b5` en `salud360-api` (sin push). `ConsultasReglas`: `TIPO_ORTODONCIA`,
    `TIPOS_EN_LA_HISTORIA`, `seListaEnLaHistoria` (la usa `listar`) y `tipo` en `paraLaApp` (también en la respuesta del
    alta de consulta de la 104, aditivo); `seLista` sigue siendo la referencia de la escritura de la 104 (solo tipo 5) hasta
    la T2. `HistoriaReglas::ortodoncia` (menor id, cuotas por fecha e id), `historiaMedica`, `examenClinico`,
    `examenIntrabucal` (columnas de la web tal cual, booleanas; sin fila `{"sin_cargar": true}`; con fila `sin_cargar: false`)
    y `cuota` (`valor` con `monto`, `pagado` booleano, vacíos como `""`). `PacienteController@historia` suma el bloque.
    Unit 553 / 999 en verde (antes 531). Curl 14/14 con `/tmp/odo-105-t1/{datos.sql,http.sh,restaurar.sh,foto.sh}` (se
    pierden), comparando con la respuesta del código anterior (`git stash` de `app/`): sin datos de ortodoncia, igual salvo
    el bloque y `tipo`; la lectura no escribe (foto igual entre dos pasadas); base igual a la foto de antes tras limpiar por
    id (salvo el `CHECKSUM` inestable de `odontogramas`, con su hash de filas igual), tokens y caché de sesiones igual.
    `:core:data:jvmTest --rerun` 3426 / 0 (sin cambios en la app).
- [x] **T2. [A] Escritura: consulta tipo 1 como referencia de las cinco secciones de la 104.** RF-7, RF-8
  - Hecho cuando: tests Unit en verde (tipo 1 aceptada en alta y edición de cada sección, alta de consulta sigue tipo 5);
    curl de cada sección con una consulta tipo 1 de prueba; limpieza por id y por clave; foto igual.
  - Hecha (2026-12-11), commit local `4002549` en `salud360-api` (sin push). Grep: la referencia se valida en un solo lugar,
    `EscrituraController::consultaDeReferencia` (privado) → `EscrituraReglas::consultaDeReferencia`, y lo usan las seis
    escrituras con `consulta_id` (alerta, odontograma, alta de plan, alta y edición de trabajo, radiografía; editar/borrar plan
    y los borrados no llevan consulta). `consultaDeReferencia` pasó a `ConsultasReglas::seListaEnLaHistoria` (tipo 5 o 1, del
    médico, cerrada o en curso, sin perfil) y se quitó `seLista` (solo la usaba la escritura). Alta de consulta sin cambios
    (tipo 5). Tests: `Salud360AlertaOdontogramaReglasTest` (+ortodoncia aceptada/rechazada), `Salud360ConsultasReglasTest`
    (pasado a la regla única) y `Salud360EscrituraReferenciaTest` nuevo (revisa el controlador: las seis escrituras usan la
    regla común, el controlador no mira `tipo_consulta`, el alta sigue tipo 5). Unit rojo 2 → verde 556 / 1033. Curl 26/26
    (`/tmp/odo-105-t2/{datos.sql,http.sh,restaurar.sh,foto.sh}`, se pierden): cada sección con tipo 1 en curso y cerrada,
    edición de alerta y trabajo cambia la referencia, tipo 5 sigue, tipo 1 de otro médico/anulada, tipo 2 e inexistente 422 sin
    escribir ni registrar envío, misma clave = misma respuesta, radiografía subida y borrada (archivo igual y quitado), alta de
    consulta tipo 5. Limpieza por paciente/id/clave y `AUTO_INCREMENT`: foto igual (salvo el `CHECKSUM` inestable de
    `odontogramas`, hash de filas igual), disco, `.env`, caché y tokens iguales. `:core:data:jvmTest --rerun` sin cambios en la app.
- [x] **T3. [A] Documentación y pasada de punta a punta del servidor (106 + 105).** RF-9
  - Hecho cuando: `md/API_SALUD360_ODONTOLOGIA.md` actualizado; pasada por curl de perfiles + lectura + escritura en
    verde; lista de archivos para el despliegue conjunto anotada en el plan §8.
  - Hecha (2026-12-11), commit local `cedae9a` en `salud360-api` (solo el md, sin push; `.gitignore` de volcados verificado).
    El md suma: `tipo` de las consultas y los dos tipos en la lista, «Bloque `ortodoncia`» (tablas, campos, `sin_cargar`, menor
    id, cuotas por fecha e id, servidor viejo sin la clave, la API nunca escribe esas tablas), la referencia tipo 1 de la
    escritura con su regla única y el alta de consulta tipo 5, «Qué escribe», el pendiente de despliegue 106 + 105 y ejemplos.
    Pasada 44/44 (`/tmp/odo-105-t3/{datos.sql,http.sh,restaurar.sh,foto.sh}`, se pierden): perfiles de la 106 (401/403 sin
    escribir, carga inicial, Ortodoncia por perfil web 1, alta, 422, asignar, 409, borrar, 404), lectura de la 105 (dos tipos,
    bloque con y sin filas, menor id, cuotas), escritura desde tipo 1 en las cinco secciones (radiografía con su archivo), 422
    con tipo 2 y con ortodoncia de otro médico, alta tipo 5, misma clave, `deudores`, y la escritura no toca las tablas de
    ortodoncia. Limpieza por id/clave y `AUTO_INCREMENT`: foto igual (salvo el `CHECKSUM` inestable de `odontogramas`, hash de
    filas igual), disco, `.env`, caché y tokens de turnos iguales; perfiles otra vez vacíos (la copia sigue sin la carga). Lista
    de los 13 archivos con MD5 (`4002549` y `14e1f81`), requisito, orden y rollback en el plan §8. Unit 556 / 1033;
    `:core:data:jvmTest --rerun` 3426 / 0 (sin cambios en la app).
- [x] **T4. DTOs y lectura: consultas tipo 1 con su marca, secciones nuevas en `registro_clinico`, «sin bloque» / «sin
  cargar» / «ya no figura».** RF-1, RF-3, RF-20, RF-30, RF-38 a RF-40
  - Hecho cuando: `LecturaOrtodonciaTest` y `OdontologiaBackendTest` ampliado (rojo → verde) y `./gradlew :core:data:jvmTest --rerun` en verde.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias). DTOs: `ConsultaOdontologiaWebDto.tipo` (null = servidor viejo),
    `HistoriaOdontologiaDto.ortodoncia` (`OrtodonciaWebDto`: las tres secciones de una fila como `JsonObject`, obligatorias, y
    `plan_pagos` con `CuotaWebDto`). Puro, `odontologia/LecturaOrtodoncia.kt`: tipos de fila = ids del catálogo
    (`odo_historia_medica`, `odo_examen_clinico`, `odo_examen_intrabucal`, `odo_plan_pagos`), columnas de la web
    (`CASILLAS_*`, 8/24/29), `SeccionDeOrtodoncia` (`SinCargar` / `ConFila` con casillas «1»/«0» y textos tal cual; una casilla
    que no vino no se inventa / `NoSeEntiende`), `cuotaDeLaWeb` (valor en centavos `valor_c` y tal cual `valor_web`, `pagado`,
    `alta` = id; sin fecha se guarda, valor raro no), marcas `odo_ortodoncia_<odw-c…>` y `odo_bloque_ortodoncia` (= ficha) con
    `consultasDeOrtodoncia(extras)` y `llegoElBloqueDeOrtodoncia(extras)`. Ids: `odw-historia_medica-<ficha>`,
    `odw-examen_clinico-<ficha>`, `odw-examen_intrabucal-<ficha>`, `odw-q<id>` (la `q` sumada a `remotoIdDeLaWeb`).
    `OdontologiaBackend.aplicar`: consulta tipo 1 guardada con el tipo `consulta` y su marca (tipo ≠ 1 la quita, sin tipo no se
    toca); bloque → `registro_clinico` (`dirty` 0, `remoto_id`, ficha); «sin cargar» no guarda y, si había datos, la marca de
    RF-58 de la 102 queda en la tarjeta (RF-38b); cuota o consulta de ortodoncia que falta, marcada (RF-38); sin bloque, lo de
    ortodoncia ya traído (secciones nuevas y consultas marcadas) no se marca ni desmarca (`marcar(noTocar)`, RF-38c).
    Lectores para T5–T8: `OdontologiaBackend.consultasDeOrtodoncia(pacienteId)` y `llegoElBloqueDeOrtodoncia(pacienteId)`;
    la marca «Ya no figura» de una sección es la de siempre (`AusenciasOdontologia.fila(id)`).
    Rojo (no compilaba) → verde: `LecturaOrtodonciaTest` 14, `OdontologiaBackendTest` 38 → 49. Batería `--rerun`: `core:data`
    3451 / 0, clínica 38 / 0, odontología 185 / 0, `core:ui` 18 / 0; compilan `-Pentorno=dev` `:core:data` jvm/wasmJs y
    `:composeApp:compileKotlinWasmJs`.
- [x] **T5. Reglas puras de las secciones nuevas.** RF-32, RF-32b, RF-33 a RF-36b
  - Hecho cuando: `SeccionesOrtodonciaTest` (rojo → verde) en `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias). Puro, `odontologia/SeccionesOrtodoncia.kt`:
    `respuestaTratamiento` (RF-32b: SI/NO solo con `si`/`no` exactos, si no `NINGUNA`); `AFECCIONES_HISTORIA_MEDICA`,
    `GRUPOS_EXAMEN_CLINICO` (9 grupos) y `GRUPOS_EXAMEN_INTRABUCAL` (10: los laterales en dos grupos cada uno, con `subtitulo`
    Canina/Molar), con los textos de la spec y cubriendo `CASILLAS_*` en su orden; `historiaMedicaParaMostrar` y
    `examenParaMostrar` (marcada solo con «1»; contradictorias o todas sin marcar, tal cual); `cuotasOrdenadas` (fecha, id),
    `valorDeCuota` (`montoParaMostrar`) y `planDePagosParaMostrar` (fecha dd/mm/aaaa, `pagado`, marca «Ya no figura» por cuota);
    `estadoDeLaTarjeta(fila, llegoElBloque, ausencias)` (datos con o sin la marca de RF-38b / «Sin datos cargados en la web» /
    «La web de odontología todavía no envía esta sección»), `estadoDelPlanDePagos` y `avisoDeLaTarjeta`; textos en
    `TextosOrtodoncia`. Decisiones: textos de la spec (Contexto y objetivo) y no los de la blade (que dice «Medicacion actual»,
    «Enfermedades Sanguíneas», «Higiene Oral»…); cuotas sin fecha primero, como las ordena la API. Rojo (no compilaba) → verde:
    `SeccionesOrtodonciaTest` 16. Batería `--rerun`: `core:data` 3467 / 0, clínica 38 / 0, odontología 185 / 0, `core:ui` 18 / 0;
    compilan `-Pentorno=dev :core:data:compileKotlinJvm` y `compileKotlinWasmJs`.
- [x] **T6. Lista de consultas con los dos tipos y Deudores.** RF-20, RF-41, RF-42
  - Hecho cuando: `LecturaOdontologiaTest` y `DeudoresRepositoryTest` ampliados (rojo → verde) en `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias). `MotivosOdontologia.kt`: `ETIQUETA_ORTODONCIA` («Ortodoncia»)
    y `listaDeConsultasDeOdontologia` la pone a las consultas marcadas (`consultasDeOrtodoncia(extras)`, solo extras de
    odontología); orden de etiquetas «Falta enviar», «Ortodoncia», «En curso», «Ya no figura en la web» (como la cabecera de
    RF-21). La lista no filtraba por tipo ni por perfil: con la T4 las tipo 1 ya se guardaban como `odw-c…`, así que el orden por
    fecha (y a igual fecha, la creada después; la `odp-c` primero), «solo del médico» y «sin anuladas» valen para los dos tipos.
    Deudores (`DeudoresRepository.abrir` → `ultimaConsultaDelDeudor`) usa esa misma lista: incluye las de ortodoncia (RF-41),
    sin ninguna del médico de ningún tipo abre la HC sin crear nada (RF-42); no depende del perfil (`puedeVerDeudores` no lo
    recibe) y la consulta abierta muestra las secciones del perfil de la 107 (sin Trabajo realizado si no está). Tests:
    `LecturaOdontologiaTest` +4 (dos tipos por fecha con «Ortodoncia» y «En curso», otro médico / anulada, «Ya no figura» y
    marca de otra HC, la `odp-c` nunca de ortodoncia): rojo (no compilaba) → verde 21. `DeudoresRepositoryTest` +3 (la más
    reciente aunque sea de ortodoncia y no la de otro médico, solo de ortodoncia traídas → esa consulta y no la HC, sin
    ninguna del médico → la HC): **nacieron verdes** (el comportamiento ya venía de la T4; fijan el cambio de la 103). Batería
    `--rerun`: `core:data` 3474 / 0, clínica 38 / 0, odontología 185 / 0, `core:ui` 18 / 0; compilan `-Pentorno=dev`
    `:core:data` jvm/wasmJs, `:features:hc:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs`.
- [x] **T7. Escritura desde una consulta de ortodoncia y rechazo sin servidor actualizado.** RF-7, RF-9, RF-23, RF-25
  - Hecho cuando: `OdontologiaRepositoryEscrituraTest` y `OdontologiaEnvioTest` ampliados (rojo → verde) en
    `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias, **sin cambios de código de la app**). Revisado (plan §3.1):
    ni `OdontologiaRepository` ni `OdontologiaEnvio` ni `planDeEnvio` filtran por tipo la consulta de referencia; la de ortodoncia
    es una `odw-c…` con tipo `consulta` (D1), así que `encolar` la lleva tal cual, `remotoIdDeLaWeb` la manda como `consulta_id`
    y la confirmación (referencia, saldos, «del médico» de su consulta) es la de la 104. El rechazo de un servidor sin la T2 es el
    422 `validacion` de la 104 («La consulta de referencia no es una consulta de odontología de este paciente.») → «Rechazado» con
    ese motivo, sin reintento solo, Reintentar/Descartar de siempre. Tests: `OdontologiaRepositoryEscrituraTest` +2 (la web falsa
    suma una consulta tipo 1 en curso; las cinco secciones encoladas con esa consulta, la alerta y la edición del trabajo pasan a
    ella, saldos; «De tus trabajos» cuenta lo cargado en ella) → 19; `OdontologiaEnvioTest` +2 (la `ApiFalsa` anota la referencia
    de cada pedido: las cinco salen con 50 y se confirman como siempre, también la edición del trabajo; RF-9: cinco 422 quedan
    «Rechazado» con el motivo de la web, nada se pierde ni queda `dirty`, Descartar oculta el alta del plan y Reintentar manda el
    resto con 50) → 35. **Nacieron verdes** (salvo un número mal supuesto en el test: el odontograma manda 52 casilleros, no 32):
    el comportamiento ya venía de la 104 + T4; fijan RF-7/RF-9/RF-23 del lado de la app. RF-25 sin cambios (la «Nueva consulta»
    sigue creando tipo 5; sus tests de la 104/107 siguen en verde). Batería `--rerun` por tarea: `core:data` 3478 / 0, clínica
    38 / 0, odontología 185 / 0, `core:ui` 18 / 0; compilan `-Pentorno=dev :core:data` jvm/wasmJs y `:composeApp:compileKotlinWasmJs`.
- [x] **T8. Pantallas de las cuatro secciones nuevas y cabecera «Ortodoncia».** RF-21, RF-22, RF-24, RF-31 a RF-37
  - Hecho cuando: `./gradlew :especialidades:odontologia:jvmTest --rerun` en verde y compilan `-Pentorno=dev
    :composeApp:compileKotlinWasmJs`, `compileAndroidMain` y `compileKotlinIosSimulatorArm64`.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias). `core/data`: `OdontologiaRepository.observarOrtodoncia` (solo
    lee; las tres filas, las cuotas, «llegó el bloque» y las marcas, **solo de la ficha vinculada** con el mismo `deLaFicha` de
    lo demás; sin la lectura de la web, nada); reglas puras de cada tarjeta en `SeccionesOrtodoncia.kt` (`OrtodonciaDelPaciente`,
    `TarjetaDeOrtodoncia`, `tarjetaHistoriaMedica`, `tarjetaExamenClinico`, `tarjetaExamenIntrabucal`, `tarjetaPlanDePagos`:
    aviso + datos, sin casillas cuando no hay nada traído) y los nombres por defecto en `TextosOrtodoncia`; cabecera:
    `marcasDeConsultaDeOdontologia(consulta, deOrtodoncia)` («De la web», «Ortodoncia», «En curso») y
    `esConsultaAbiertaDeOrtodoncia`. `features/hc` (transversal, aditivo): `ConsultaUi.deOrtodoncia` (por defecto `false`; sale
    de los extras que el VM ya leía, solo con marca de odontología) y la cabecera lo pasa. `especialidades/odontologia`:
    `SeccionesOrtodonciaUi.kt` con las cuatro tarjetas (cerradas al empezar, «Solo lectura» siempre en la tarjeta, casillas y SI/NO
    deshabilitados, medicación completa, plan de pagos en tabla desplazable con la marca por cuota); las cuatro suman al
    `catalogoHcOdontologia` (no a la definición fija: sin URL, la 101 con sus cinco) y a los renderers; la vista sin consulta las
    dibuja. Tests (rojo → verde): `SeccionesOrtodonciaTest` +3 → 19, `MotivosOdontologiaTest` +2 → 12,
    `OdontologiaRepositoryTest` +5 → 61 (con bloque, sin bloque, lo que deja de venir con su marca y después un servidor viejo,
    otra ficha, sin la lectura); `CatalogoOdontologiaTest` (9 secciones, ninguna sin soporte, perfil «Ortodoncia» con sus ocho en
    orden y renderer), `OdontologiaDefinicionTest` y `DefinicionesHcOdontologiaTest` ajustados (el plan de pagos ya no es
    desconocido; vista sin consulta con las de ortodoncia y las ocultas): rojo 6 → verde. Batería `--rerun`: `core:data` 3488 / 0,
    clínica 38 / 0, odontología 186 / 0, `core:ui` 18 / 0; compilan `-Pentorno=dev` `:features:hc` jvm/wasmJs,
    `:especialidades:odontologia:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`, `compileAndroidMain` y
    `compileKotlinIosSimulatorArm64`.
  - Prueba a mano (`./gradlew devWeb`, copia local con 106 + 107 + 105; queda para la lista de T10): (1) médico con perfil
    «Ortodoncia» y un paciente con consulta tipo 1: en la lista y en la cabecera, «Ortodoncia» (y «De la web», «En curso» si
    corresponde); (2) las cuatro tarjetas en el orden y con los nombres del perfil, cerradas, con «Solo lectura», iguales a la web
    (casillas, SI/NO, medicación con saltos, cuotas por fecha con valor `15000,50` / `-250,50` (sin separador de miles) y pagado); (3) paciente sin filas de
    ortodoncia: «Sin datos cargados en la web» en cada una; (4) con un servidor sin la T1 (o sin el bloque), en un paciente cuyo
    bloque nunca llegó (navegador limpio): «La web de odontología todavía no envía esta sección»; si el bloque ya había llegado,
    cada tarjeta sigue con lo último traído (RF-36b, cambio del 2026-12-11); (5) borrar en la web la historia médica o una cuota y reabrir: los últimos datos con «Ya no
    figura en la web»; (6) «Nueva consulta» / vista sin consulta: las mismas tarjetas; ocultar una en Configuración la saca;
    (7) perfil «Odontología general»: no aparecen; (8) panel del administrador: las cuatro ya no dicen «Requiere actualizar la app».
- [x] **T9. E2E contra la copia local (se saltean sin propiedades).** RF-1 a RF-9, RF-23
  - Hecho cuando: `HcOdontologiaE2ETest` y `HcOdontologiaEscrituraE2ETest` ampliados corren una vez en verde contra la
    copia local con `--rerun`; base, disco, `.env` y tokens iguales antes y después.
  - Hecha (2026-12-11, sin commit, sin migración ni dependencias; solo tests y `core/data/build.gradle.kts`). Propiedades nuevas
    `salud360.test.hc.odontologia.dni.ortodoncia` y `.dni.sin.ortodoncia`. `HcOdontologiaE2ETest.leeLaOrtodonciaComoLaApp`
    (solo lee; RF-1 a RF-6, RF-20, RF-30 a RF-36): vínculo por DNI → historia → base local → tarjetas, comparado con la API:
    consultas tipo 1 y 5 (de ortodoncia en curso y cerrada), todas guardadas y las tipo 1 marcadas, lista con «Ortodoncia» y
    «En curso» y orden por fecha, «llegó el bloque», historia médica / examen clínico con las casillas, SI/NO y medicación de la
    web, examen intrabucal sin cargar → «Sin datos cargados en la web», cuotas en el orden de la web con valor con coma y signo y
    pagado; la historia igual tras leer y nada `dirty`; otro paciente sin ortodoncia → las cuatro tarjetas «Sin datos cargados en
    la web». `HcOdontologiaEscrituraE2ETest.escribeDesdeUnaConsultaDeOrtodoncia` (RF-7, RF-8, RF-23, RF-6): desde la consulta de
    ortodoncia en curso, con el motor real, alerta, plan, trabajo (saldo 800.50, edición → 500.50, sigue con esa referencia),
    odontograma y radiografía PNG inventada (mismos bytes) llegan con esa consulta de referencia; bajas; «Nueva consulta» crea una
    tipo 5 sin marca; el bloque `ortodoncia` igual antes y después; nada `dirty`. RF-9 (servidor sin la T2) no se prueba de punta
    a punta: queda en `OdontologiaEnvioTest` (T7). El escenario (SQL de preparación y de limpieza por paciente/id/clave) está en
    el KDoc de `leeLaOrtodonciaComoLaApp`.
    Corrida una vez contra la copia local (`/tmp/odo-105-t9/{datos.sql,restaurar.sh,foto.sh,disco.sh,tokens.php}`, se pierden;
    pacientes 990901/990902 con DNI inventados, token del médico de prueba creado en el turnos local y borrado): **2 / 2 en verde
    al primer intento**; en la base, alerta y odontograma con la consulta 990912 (tipo 1), consulta nueva tipo 5, 11 envíos
    `odo:e2e105…`, tablas de ortodoncia sin tocar. Restaurado: base igual a la foto (salvo el `CHECKSUM` inestable de
    `odontogramas`, hash de filas igual), disco, `.env`, caché de Laravel y tokens de turnos (`AUTO_INCREMENT` 52) iguales.
    Sin propiedades se saltean (verificado). Batería `--rerun`: `core:data` 3490 / 0 (la primera corrida dio el inestable
    conocido `OdontologiaEnvioTest.el_trabajo_recien_agregado…`, `UncaughtExceptionsBeforeTest`; verde al repetir), clínica
    38 / 0, odontología 186 / 0, `core:ui` 18 / 0.
- [x] **T10. Cierre conjunto 105 + 106 + 107: batería, prueba manual, lista de despliegue y memoria.** Todos
  - Hecho cuando: `:core:data`, `:core:ui`, `:especialidades:clinica`, `:especialidades:odontologia` con `jvmTest --rerun`
    y la suite Unit de A en verde; listas de prueba manual de las tres specs reunidas para el usuario; lista de
    despliegue conjunto (plan §8) escrita y **no ejecutada**; `memoria/odontologia.md` al día. Sin push ni producción.
  - Hecha (2026-12-11, sin commit en salud360, sin push en ningún repo). Batería: `./gradlew :core:data:jvmTest --rerun
    :core:ui:jvmTest --rerun :especialidades:clinica:jvmTest --rerun :especialidades:odontologia:jvmTest --rerun --continue`,
    una corrida, sin fallas (tampoco los dos inestables): `core:data` 3490 / 0, `core:ui` 18 / 0, clínica 38 / 0, odontología
    186 / 0. Unit de A (PHP 7.4 de MAMP, `cedae9a`, árbol limpio) 556 tests / 1033 aserciones. Compilan `-Pentorno=dev
    :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64` (al día desde la
    T9: sin cambios de código desde entonces). Lista de despliegue conjunto revisada en el plan §8 («Revisión de T10»): MD5
    verificados contra `cedae9a` y el árbol de A; suma el orden API → app como obligatorio (la línea `release` de odontología ya
    está en `main`: una app con la 107 contra una API sin la 106 deja al médico sin secciones), rollback de la API solo antes de
    publicar la app, revisar asignaciones antes de publicar y el humo de la lectura de ortodoncia. **No se ejecutó nada.**
    **Specs 105, 106 y 107 implementadas; falta la prueba manual conjunta del usuario** (abajo).
  - **Prueba manual conjunta 106 + 107 + 105 (usuario).** Reemplaza las listas sueltas de la 106 (T8), la 107 (T8) y la 105
    (plan §7 y T8): donde la 106/107 decían «Requiere actualizar la app» o «se arregla con la 105», ya vale lo de la 105.
    `./gradlew devWeb` contra la copia local de la Mac (MAMP `:8888`: turnos y la API de odontología de A en `salud360-api`,
    `cedae9a`). Anotar ✅/❌ por paso; un ❌ va a `/sdd-change` o a una tarea de corrección de la spec que corresponda.
    - **Preparación.** La copia local está **sin** la carga inicial de perfiles: la dispara el primer pedido autorizado (paso
      A1). Para los pasos de ortodoncia hace falta un paciente del médico de prueba con una consulta tipo 1 (en curso y otra
      cerrada) y filas en `historia_medica`, `examen_clinico`, `examen_intrabucal` y `plan_pagos` con datos inventados (sirve el
      SQL del KDoc de `HcOdontologiaE2ETest.leeLaOrtodonciaComoLaApp`, pacientes 990901/990902, y su limpieza al final), y otro
      paciente sin nada de ortodoncia. Uno de los valores de `tratamiento_medico` en «Si» (con mayúscula).
    - **A. Panel del administrador (106).** Como administrador:
      1. Config → «Perfiles HC»: selector «Historia clínica» (clínica y odontología). Odontología: los dos iniciales
         «Odontología general» (Alerta médica, Radiografías, Odontograma, Plan de tratamiento, Trabajo realizado) y «Ortodoncia»
         (Historia médica, Examen clínico, Examen intrabucal, Odontograma, …); **ninguna** sección dice «Requiere actualizar la
         app» (105).
      2. Crear un perfil con tres secciones: una sola tarjeta «Secciones», sin nombre ni flechas de pestaña, «Agregar pestaña»,
         tipos ni «Mover a otra pestaña». Reordenar, renombrar una sección y el perfil, guardar y reabrir: igual.
      3. Errores: sin secciones o con una repetida → texto de la web; nombre repetido (otra mayúscula o acento) → error del
         servidor en el formulario. Duplicar → «Copia de X» con las mismas secciones. Borrar uno con médicos → aviso (409); sin
         médicos → desaparece.
      4. Lista de médicos: perfil de cada uno, «Perfil en la web: …» y, si corresponde, no vinculado o médico duplicado.
      5. Clínica en el selector: pestañas, «Agregar pestaña», Consulta/Telemedicina, mover de pestaña y textos como antes.
      6. Usuarios → médico con clínica y odontología: dos selectores de perfil. Cambiar el de odontología, salir y volver:
         cambió solo ese (verificar también en «Perfiles HC» → Clínica).
      7. Alta con la API de odontología apagada (RF-26b de la 106): el usuario se crea, clínica queda asignada y sale el aviso de
         que la de odontología no se pudo hacer. Volver a prender la API.
      8. Sin conexión con «Perfiles HC» → Odontología abierto (DevTools → Offline o API apagada): avisa y no deja crear, editar,
         borrar ni asignar; al volver, recarga. Clínica conserva su estado.
      9. Asignación automática: entrar como el médico de prueba (perfil 1 en la web) y abrir algo de odontología → en el panel
         aparece con «Ortodoncia» (automática/carga). Quitarle el perfil y volver a entrar como él: sigue sin perfil.
    - **B. Lo que ve el médico según su perfil (107).** Como el médico de prueba:
      1. Perfil con tres de las cinco secciones de la 101, en otro orden y una renombrada: la consulta muestra solo esas, en ese
         orden y con esos nombres; la vista sin consulta (sin ficha o «Nueva consulta» sin crear), las mismas. Sin conexión y
         recargar: igual. Navegador limpio y sin conexión: aviso de que la primera vez hace falta conexión, sin secciones;
         «Nueva consulta» no crea nada.
      2. Lo de afuera no se ve: alerta médica cargada en la web y fuera del perfil → no aparece (consulta, vista sin consulta, ni
         al final). Sumarla al perfil y reabrir: aparece con lo último traído.
      3. Configuración → «Secciones de la historia clínica»: lista las del perfil (nombres y orden del perfil). Ocultar una:
         desaparece de la consulta y la vista sin consulta; «Mostrar todas» la vuelve. Ocultar, quitar del perfil y reponer:
         vuelve oculta. Preferencia vieja con ids `odo_*`: se respeta. Navegador limpio con perfil: el modal de la primera
         consulta con las del perfil.
      4. Contador: un envío rechazado o en conflicto (como la 104, T24 pasos 5 y 6) de una sección que después se quita del perfil
         u oculta → el chip de envíos abre «Envíos de secciones que no se ven» con nombre, dato y motivo. «Reintentar» y
         «Descartar» en un rechazo; «Ver lo de la web» y «Enviar igual» en un conflicto; al vaciarse se cierra. Sin envíos así el
         chip no hace nada nuevo; en la vista sin consulta no hay contador. Reponer la sección: se resuelve desde su fila.
      5. Perfil solo con secciones nuevas (p. ej. Historia médica): «Nueva consulta» crea la consulta y muestra esa sección en
         solo lectura (con la 105 ya no queda vacía).
      6. Médico sin perfil: «Falta que el administrador te asigne un perfil» arriba de la HC y en cada consulta, consultas sin
         secciones, «Nueva consulta» no crea nada (verificar en la web de A), Configuración con el aviso y sin modal; con un envío
         rechazado, el chip abre la lista con todo.
      7. Sin URL de odontología: comentar a mano, solo para esta prueba, `salud360.entorno.dev.hc.odontologia` en
         `gradle.properties` y `devWeb`: la HC de odontología de la 101 (cinco secciones, sin avisos de perfil, sin las de
         ortodoncia). **Restaurar la línea.**
      8. Clínica igual: Configuración → Secciones, modal de la primera consulta y una consulta (lo de fuera del perfil al final
         en solo lectura, aviso sin perfil de siempre).
    - **C. Consultas de ortodoncia y secciones nuevas (105).** Como el médico, con perfil «Ortodoncia»:
      1. Lista de consultas del paciente con ortodoncia: los dos tipos por fecha, las tipo 1 con «Ortodoncia» (y «En curso» si
         corresponde); la cabecera de la consulta abierta, «De la web», «Ortodoncia», «En curso». Abrir una de cada tipo: las
         mismas secciones (las del perfil).
      2. Historia médica, Examen clínico, Examen intrabucal y Plan de pagos en el orden y con los nombres del perfil, cerradas,
         con «Solo lectura»; comparar con la web a mano (casillas, SI/NO, medicación con saltos de línea, cuotas por fecha con
         valor `15000,50` / `-250,50` sin separador de miles, y pagado). El «Si» con mayúscula de `tratamiento_medico`: ni SI ni NO.
      3. Paciente sin ortodoncia: «Sin datos cargados en la web» en las cuatro. Con la API sin la 105 (en A, `git switch --detach 87ffa12`
         con el árbol limpio, y al terminar `git switch salud360-api`): «La web de odontología todavía no envía esta sección» en un navegador limpio; en el navegador donde el bloque ya había
         llegado, cada tarjeta sigue con lo último traído (RF-36b, cambio del 2026-12-11).
      4. Borrar en la web (o en la base de prueba) la historia médica o una cuota y reabrir: los últimos datos con «Ya no figura
         en la web» (en la cuota, por cuota).
      5. Desde una consulta de ortodoncia en curso: alerta, odontograma, plan, trabajo y radiografía → llegan a la web con esa
         consulta de referencia (mirar `consulta_id` en la base). «Nueva consulta» crea una tipo 5 sin «Ortodoncia».
      6. Deudores: un deudor cuya última consulta del médico es de ortodoncia → abre esa consulta.
      7. «Nueva consulta» / vista sin consulta: las mismas tarjetas; ocultar una en Configuración la saca. Perfil «Odontología
         general»: no aparecen.
      8. Sin conexión: lo último traído, sin cambios.
    - **Al terminar:** reasignar al médico de prueba «Odontología general» (R-2 de la 106), borrar los perfiles de prueba si no se
      quieren, limpiar los datos de ortodoncia inventados con el SQL de limpieza del KDoc y restaurar lo que se haya tocado en A
      para forzar rechazos/conflictos.
