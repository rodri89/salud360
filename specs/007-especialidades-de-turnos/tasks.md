# Tareas — Spec 007: especialidades y consultorios del administrador

Estado: aprobadas por el usuario (2026-11-21), incluidas T3b, T6b y T9b (consultorios en turnos). Plan: [plan.md](plan.md) (sección 9 para el agregado).

Trece tareas en cuatro etapas: turnos → datos de la app → interfaz → verificación. Una por vez, tests primero. Turnos
local en `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`, rama `salud360-especialidades` (Q2), commits locales
sin push y **sin tocar los 4 archivos ajenos sin commitear** (agregar cada archivo por nombre). App en `hc_odontologia`.

> **Desvío aprobado (T2, T3b):** los máximos de nombre y dirección son el largo real de las columnas de turnos (191 para
> `especialidads.nombre`; 150 para `consultorios.nombre` y 191 para `consultorios.direccion`), no 255. Detalle en plan §10,
> para que el planner lo pase a la spec.

## E1 — Turnos

- [x] **T1. Reglas de especialidades.** RF-16, RF-17, RF-18
  - Hecho cuando: existe la rama `salud360-especialidades` desde `salud360-odontologia`; `Salud360EspecialidadesReglasTest`
    (rojo y después verde) cubre normalización (tildes, mayúsculas, espacios), nombre vacío y de más de 255, y
    crear / reactivar / duplicado; la suite Unit completa en verde; commit local solo con los archivos nuevos.
  - Hecha (2026-11-21): rama `salud360-especialidades` desde `salud360-odontologia` (los 4 archivos ajenos sin tocar),
    commit local `83965ad` sin push, solo con `app/Services/Salud360/EspecialidadesReglas.php` y
    `tests/Unit/Salud360EspecialidadesReglasTest.php`. Reglas: `normalizarNombre` (espacios, `mb_strtolower`, sin tildes
    ni diéresis; la ñ queda), `validarNombre` (vacío o no texto → `datos_invalidos`; más de `MAXIMO_NOMBRE` = 255
    caracteres, contados como caracteres → `datos_invalidos`; devuelve el nombre sin espacios de más, con sus tildes) y
    `decidirAlta` (`duplicado` si hay una activa, `reactivar` la inactiva de menor id, `crear`; filas como arrays u
    objetos). Unit: rojo 297 tests / 24 errores; verde 297 tests / 663 aserciones (`Salud360EspecialidadesReglasTest` 24).
    **Ojo (decisión del usuario: se queda 255):** `especialidads.nombre` es `varchar(191)` y MySQL está en modo
    estricto: un nombre de 192 a 255 caracteres pasa la validación y el INSERT de T2 fallaría; T2 tiene que tenerlo en
    cuenta (lo mismo en T3b: `consultorios.nombre` `varchar(150)`, `direccion` `varchar(191)`, `telefono` `bigint`).
- [x] **T2. Catálogo del administrador y alta.** RF-14, RF-17, RF-18, RF-33
  - Hecho cuando: `GET especialidades` (admin) devuelve todas con estado y médicos activos; `POST especialidades` crea
    activa con foto vacía, reactiva una inactiva o responde `409 duplicado`; un no administrador recibe `403
    sin_permiso`; probado con curl contra el turnos local; commit local.
  - Hecha (2026-11-21): commit local `2b16c38` en `salud360-especialidades` (sin push): `EspecialidadesController`
    (`GET especialidades` → `{especialidades: [{id, nombre, activo, medicos_activos}]}` por id; `POST especialidades
    {nombre}` → `201 resultado: creada` con foto y color vacíos, `200 resultado: reactivada` (solo `activo` y
    `updated_at`), `409 duplicado` con la existente, `422 datos_invalidos`; todo con `especialidad: {id, nombre, activo,
    medicos_activos}` y en una transacción con la tabla bloqueada; no admin `403 sin_permiso`), dos rutas en el grupo
    `salud360`, y en las reglas `maximoEfectivo` + `LARGO_COLUMNA_CONOCIDO` (191) y `fila`. **Desvío para el planner:** el
    máximo del nombre deja de ser 255 y pasa a ser el largo real de `especialidads.nombre` (leído de `information_schema`;
    191 si no se puede leer; nunca más de 255): un nombre de 192 a 255 da `422 datos_invalidos` «puede tener hasta 191
    caracteres» en lugar de un 500. Unit: rojo 300 tests / 3 errores; verde 300 tests / 678 aserciones. Curl contra el
    turnos local (tokens de prueba de un admin y de un médico, borrados): sin token 401; médico GET y POST 403
    `sin_permiso`; admin GET 200 con 19 (15 activas, 4 inactivas, médicos activos sumados = 40 = los de la base); alta
    «PRUEBA SALUD360 ESPECIALIDAD» con espacios de más 201; otra forma del nombre 409; el nombre de una real en
    mayúsculas 409 con su nombre; desactivada a mano y vuelta a pedir 200 `reactivada`; vacío y sin nombre 422; 191
    caracteres 201 (guardada con 191); 192 y 256 → 422 con el máximo. Restaurado: especialidades de prueba borradas,
    `AUTO_INCREMENT` de `especialidads` (23) y `salud360_tokens` (52) devueltos; `CHECKSUM TABLE especialidads, medicos`,
    conteos y `AUTO_INCREMENT` iguales antes y después. La documentación en `md/API_SALUD360.md` queda para T3.
- [x] **T3. Activar/desactivar, documentación y prueba con restauración.** RF-24, RF-26, RF-28, RF-33
  - Hecho cuando: `PUT especialidades/{id}/activo` cambia solo `activo` y devuelve el estado (o `404
    especialidad_no_encontrada`); una ruta inexistente da 404 sin `codigo`; `md/API_SALUD360.md` documenta los tres
    pedidos; la corrida de curl crea, desactiva, reactiva y borra «PRUEBA SALUD360 ESPECIALIDAD» y deja iguales los
    conteos y `CHECKSUM TABLE` de `especialidads` y `medicos`; los médicos de una especialidad desactivada siguen en la
    web de turnos y ella sale de la lista pública; commit local.
  - Hecha (2026-11-21): commit local `b452cce` (sin push). `PUT especialidades/{id}/activo` (`EspecialidadesController
    @cambiarActivo`, ruta con `{id}` numérico): cuerpo `{"activo": true|false}` booleano (`validarActivo`, la regla de
    `PUT medicos/{id}/activo`), cambia solo `activo` y `updated_at` si cambia, responde `{especialidad, mensaje}` con el
    estado leído de la base (`avisoDeEstado`), `404 especialidad_no_encontrada`, `403 sin_permiso`. `md/API_SALUD360.md`:
    sección «Especialidades (administrador, spec 007)» con los tres pedidos, códigos, largo real y ejemplo. Unit: rojo
    302 tests / 2 errores; verde 302 tests / 694 aserciones. Curl (tokens de prueba de admin y médico, borrados): alta
    de «PRUEBA SALUD360 ESPECIALIDAD» 201 y en la lista pública; médico PUT 403; `activo` 0 → 422; desactivar 200 y sale
    de la lista pública; repetir no cambia `updated_at`; reactivar 200 y vuelve; id 99999 → 404
    `especialidad_no_encontrada`; id no numérico y ruta inexistente → 404 sin `codigo`. Una real con un médico activo
    (id 20) desactivada: sale de la lista pública, `CHECKSUM TABLE medicos` igual, el médico sigue activo con esa
    especialidad y sigue en `catalogos`; reactivada y su `updated_at` devuelto. Restaurado: especialidad de prueba
    borrada, `AUTO_INCREMENT` de `especialidads` (23) y `salud360_tokens` (52); `CHECKSUM TABLE especialidads, medicos`,
    conteos y `AUTO_INCREMENT` iguales antes y después.

- [x] **T3b. Consultorios en turnos.** RF-35, RF-37, RF-38, RF-40, RF-41, RF-42, RF-43
  - Hecho cuando: `Salud360ConsultoriosReglasTest` (rojo y después verde) cubre teléfono (limpieza, solo dígitos, hasta
    15), validación, crear / reactivar sin cambiar datos / duplicado y `puedeDesactivar`; existen `GET
    consultorios-admin` (con médicos activos, secretarias activas y turnos por delante), `POST consultorios` (foto
    «consultorio_sin_foto.png») y `PUT consultorios/{id}/activo` (`409 con_turnos`, `404 consultorio_no_encontrado`), solo
    admin; la ruta de lectura no choca con otra existente; `md/API_SALUD360.md` documentado; curl con restauración deja
    iguales los conteos y `CHECKSUM TABLE` de `consultorios`, `medicos` y `secretaria_consultorios`; una secretaria
    vinculada deja de ver el consultorio desactivado y lo vuelve a ver al reactivarlo; commit local.
  - Hecha (2026-11-21): commit local `631271e` (sin push). `ConsultoriosReglas` (`limpiarTelefono`: quita espacios,
    guiones y paréntesis, solo dígitos hasta 15, entra en `bigint`; `validarAlta` con el largo real de cada columna;
    `maximoEfectivo` con `LARGO_NOMBRE_CONOCIDO` 150 y `LARGO_DIRECCION_CONOCIDO` 191; `decidirAlta` con la regla de las
    especialidades, sin contar los consultorios sin nombre; `puedeDesactivar`; `mensajeConTurnos`; `validarActivo`;
    `avisoDeEstado`; `fila`), `ConsultoriosController` (`GET consultorios-admin`, `POST consultorios`, `PUT
    consultorios/{id}/activo`; turnos por delante = `activo` 1 o 2 con fecha ≥ hoy de Argentina por `AgendaService::hoy`;
    médicos activos = su consultorio o un horario activo ahí; secretarias = vínculo activo con ficha y usuario), tres
    rutas y la sección «Consultorios (administrador, spec 007)» de `md/API_SALUD360.md`. Ruta: `route:list` muestra un
    solo `GET api/salud360/consultorios-admin`, sin choque (`GET consultorios` también estaba libre). Unit
    (`Salud360ConsultoriosReglasTest` 34): rojo 336 tests / 34 errores; verde 336 tests / 755 aserciones. Curl (tokens de
    prueba de admin, médico y secretaria, borrados): sin token 401; médico GET/POST/PUT 403; GET 15 con médicos (40) y
    secretarias; teléfono con letras o de 16 dígitos, dirección vacía y nombre de 151 → 422 con su texto; alta 201 con
    foto «consultorio_sin_foto.png», `config` nulo y teléfono «(0291) 455-0000» guardado 2914550000; otra forma del
    nombre y uno real repetido (un nombre con dos consultorios activos en la base local) → 409 con el de menor id; con una secretaria vinculada de prueba: la
    ve en su perfil y en la lista pública, desactivado no la ve ni está en la lista pública y el vínculo sigue en 1,
    reactivado por `POST` con otros datos → 200 `reactivado` con la dirección y el teléfono de antes y la vuelve a ver;
    turnos de prueba (mañana activo 1, hoy activo 2, ayer, cancelado) → `turnos_por_delante` 2 (la prueba corrió con
    hoy 21 en Argentina y 22 en UTC: el de hoy contó) y desactivar → 409 `con_turnos` con 2 sin cambiar nada; sin
    turnos → 200; activar con turnos por delante no se frena; `activo` 1 → 422; id 99999 → 404
    `consultorio_no_encontrado`; ruta inexistente → 404 sin `codigo`. Restaurado: turnos, vínculo, consultorio y tokens
    de prueba borrados, `AUTO_INCREMENT` de `consultorios` (16), `turno_registrados` (110), `secretaria_consultorios`
    (20) y `salud360_tokens` (52); `CHECKSUM TABLE consultorios, medicos, secretaria_consultorios, turno_registrados,
    especialidads`, conteos y `AUTO_INCREMENT` iguales antes y después.

## E2 — App: datos (`core/data`)

- [x] **T4. Reglas puras del catálogo.** RF-1, RF-2, RF-5, RF-9, RF-10, RF-11, RF-12, RF-16, RF-19, RF-20, RF-25, RF-27, RF-28
  - Hecho cuando: `CatalogoDeTurnosTest` cubre elegibles (activas vigentes del turnos actual; origen distinto → nada),
    filas de la pestaña, etiquetas distinguibles, aviso de no elegible, aviso sin elegibles solo para el rol médico,
    texto de confirmación «según turnos / según este dispositivo», motivos (incluidos 404 sin código y
    `especialidad_no_encontrada`) y la fusión del inicio de sesión; verde con `./gradlew :core:data:jvmTest --tests
    '*CatalogoDeTurnos*'`.
  - Hecha (2026-11-21, sin commit): `core/data/src/commonMain/kotlin/com/salud360/core/data/admin/CatalogoDeTurnos.kt`
    (nuevo): `Vigencia(origen, ids)` (una por catálogo), `normalizarNombre` (la regla de turnos, ñ conservada),
    `mismoTurnos` (sin espacios ni barra final), `elegibles` (especialidades y consultorios vigentes y activos del turnos
    actual, por nombre), `filasDeLaPestania` (`FilaDelCatalogo` con «Activa»/«Inactiva»), `avisoDeOtroTurnos`,
    `etiquetasDistinguibles` («Nombre (1)», «(2)» por número de turnos), `esElegible`, `avisoEspecialidadNoElegible`,
    `avisoConsultorioNoElegible`, `avisoSinElegibles` (solo el rol médico), `duplicadoLocal` + `avisoDuplicadoLocal`
    (RF-16), `textoConfirmacionDesactivar` («según turnos» / «según este dispositivo»), `motivoDeTurnos` con
    `AccionDeCatalogo` (`TRAER_CATALOGO`, `CREAR`, `CAMBIAR_ESTADO`) y `esRutaNoEncontrada` (404 sin código), y
    `fusionarDelInicioDeSesion` (especialidad y consultorio). `CatalogoDeTurnosTest` 20 (rojo: 100 errores de
    compilación). `./gradlew :core:data:jvmTest --tests '*CatalogoDeTurnos*'` verde; `:core:data:jvmTest --rerun` 3026, 0
    fallas; `:core:data:compileKotlinWasmJs --rerun` compila.
- [x] **T5. Vigencia en `Settings`, limpieza y fuera de la sincronización.** RF-3, RF-4, RF-9, RF-31, RF-32
  - Hecho cuando: `VigenciaDelCatalogoTest` guarda y lee origen e ids vigentes; `LimpiezaCatalogo007Test` comprueba que
    una vez deja sin `dirty` especialidades y consultorios, borra la vigencia y no vuelve a correr; `SyncAdapters.todos`
    ya no incluye especialidades ni consultorios (test); las consultas nuevas no cambian el esquema (sin `.sqm`); verdes.
  - Hecha (2026-11-21, sin commit). `admin/VigenciaDelCatalogo.kt` (nuevo): `AlmacenDeTexto` + `Settings.comoAlmacenDeTexto()`,
    `VigenciaDelCatalogo` con `Catalogo.ESPECIALIDADES` / `CONSULTORIOS` (claves `catalogo007.*`, JSON con origen e ids),
    `vigencia`, `observar` (`StateFlow`), `fijar`, `borrarTodo`. `admin/LimpiezaCatalogo007.kt` (nuevo):
    `correrSiHaceFalta()` (marca `spec007.limpieza_hecha`; en una transacción `limpiarEspecialidadesDirty` y
    `limpiarConsultoriosDirty`, sin borrar ni cambiar estado; borra la vigencia). Consultas nuevas en `Auth.sq` y
    `Turnos.sq`, sin `.sqm` (esquema 11). `SyncAdapters`: `TABLAS_DE_TURNOS_DEL_ADMINISTRADOR` y `todos` las deja afuera
    (`completos`, el del `:server`, sin cambios). `DataModule`: `VigenciaDelCatalogo` y `LimpiezaCatalogo007`; `App.kt`
    corre la limpieza al arrancar, antes de `auth.restaurar()`. Tests: `VigenciaDelCatalogoTest` 5,
    `LimpiezaCatalogo007Test` 4 (limpia una vez, no vuelve a correr, `SyncEngine` sin esas dos tablas y lo demás igual y
    en el mismo orden, esquema 11) (rojo: 48 errores de compilación) y el test existente de `HcApiSyncBaseMigradaTest`
    ajustado a la lista nueva. `:core:data:jvmTest --rerun` 3035, 0 fallas (incluidos los 287 de `sync/`,
    `HcApiSyncBaseMigradaTest` 11 y `OdontologiaSinEnvioTest` 6); `:core:data:compileKotlinWasmJs --rerun`,
    `-Pentorno=dev :composeApp:compileKotlinWasmJs` y `:composeApp:compileAndroidMain`, y `:server:compileKotlin` compilan.
- [x] **T6. Pedidos de turnos y catálogos.** RF-3, RF-4, RF-5, RF-6, RF-14, RF-17, RF-18, RF-19, RF-20, RF-24, RF-27, RF-28
  - Hecho cuando: `AgendaTurnosOnlineEspecialidadesTest` (turnos falso) comprueba que el catálogo del administrador fija
    nombre, estado, vigencia y origen; el catálogo común no cambia estado ni vigencia de especialidades y sí la de
    consultorios; un catálogo con error no cambia nada; alta, reactivación, duplicado y activar/desactivar cambian la
    copia solo con la respuesta y con el estado devuelto; `TurnosImportadorEspecialidadTest` comprueba que el inicio de
    sesión no reactiva nada; nada queda `dirty`; verdes.
  - Hecha (2026-11-21, sin commit). `TobbDtos` (aditivo): `TobbEspecialidadDelAdmin`, `TobbEspecialidadesDelAdminResponse`
    (lista obligatoria), `TobbNombreRequest`, `TobbAltaEspecialidadResponse`, `TobbActivoRequest`,
    `TobbEspecialidadActivoResponse`. `AgendaTurnosOnline` (parámetros nuevos con valor por defecto `vigencia` y `origen`):
    `traerEspecialidadesAdmin()` (upsert con nombre y estado de turnos, HC y color de la copia, `dirty = 0`; vigencia
    exacta con este turnos como origen; si falla o viene incompleto, `TobbException` sin cambiar nada),
    `crearEspecialidad(nombre)` → `AltaDeEspecialidad(reactivada, especialidad)`, `cambiarActivoEspecialidad(id, activo)`
    (la copia toma el estado devuelto), `medicosActivosPorEspecialidad` (en memoria, para RF-25); lo creado o cambiado se suma
    a la vigencia solo si es de este turnos. `sincronizarAdministracion`: las especialidades conocidas no cambian (las
    desconocidas entran) y los consultorios fijan su vigencia (hasta T6b). `TurnosImportador(db, vigencia, turnosActual)`:
    especialidad y consultorio con `fusionarDelInicioDeSesion` (no reactiva; vigente, tampoco renombra; el código de HC
    como siempre); `AuthRepository` y `DataModule` le pasan la vigencia y `config.turnosUrl`. `esRutaNoEncontrada` también
    reconoce el `sin_ruta` con que `AgendaTurnosOnline` envuelve el 404. `TurnosFalsoDeAgenda` (test): especialidades y
    consultorios del catálogo configurables. Tests: `AgendaTurnosOnlineEspecialidadesTest` 13 (12 desde T6b: el de la vigencia
    de consultorios por el catálogo común se quitó) y
    `TurnosImportadorEspecialidadTest` 4 (rojo: 38 errores de compilación), `CatalogoDeTurnosTest` +2 aserciones.
    `:core:data:jvmTest --rerun` 3052, 0 fallas; `:core:data:compileKotlinWasmJs --rerun` compila.
- [x] **T6b. Consultorios: reglas y pedidos.** RF-4, RF-34 a RF-43
  - Hecho cuando: `CatalogoDeTurnosTest` suma teléfono, texto de confirmación de consultorio y motivos `con_turnos` y
    `consultorio_no_encontrado`; `AgendaTurnosOnlineConsultoriosTest` (turnos falso) comprueba que el catálogo de
    consultorios del administrador fija datos, estado, vigencia y origen, que el catálogo común ya no cambia la vigencia
    de consultorios, y que alta, reactivación, duplicado, `con_turnos` y activar/desactivar cambian la copia solo con la
    respuesta; nada queda `dirty`; verdes.
  - Hecha (2026-11-22, sin commit). `CatalogoDeTurnos.kt` (aditivo): `limpiarTelefono`, `avisoDelTelefono` (`AVISO_TELEFONO`),
    `DatosDeConsultorio` + `datosDeConsultorio`, `duplicadoLocal` de consultorios + `avisoConsultorioDuplicadoLocal`,
    `avisoConsultorioAgregado`, `avisoConsultorioReactivado`, `textoConfirmacionDesactivarConsultorio` (secretarias,
    médicos y «según turnos / según este dispositivo»), `motivoDeTurnosConsultorio` (`con_turnos` con la cantidad del
    cuerpo, `consultorio_no_encontrado`, duplicado, sin conexión, ruta inexistente). `TobbDtos`: `TobbConsultorioDelAdmin`,
    `TobbConsultoriosDelAdminResponse`, `TobbConsultorioRequest`, `TobbAltaConsultorioResponse`,
    `TobbConsultorioActivoResponse`. `AgendaTurnosOnline`: `traerConsultoriosAdmin()`, `crearConsultorio(nombre,
    direccion, telefono)` → `AltaDeConsultorio` (con datos inválidos no pide nada), `cambiarActivoConsultorio(id, activo)`,
    `cantidadesPorConsultorio` (en memoria); el catálogo común ya no cambia datos, estado ni vigencia de los consultorios
    conocidos (se quitó la vigencia provisoria de T6). `TurnosOnlineClient` adjunta el cuerpo JSON del error a
    `TobbException.cuerpo` (aditivo; antes iba vacío). Tests: `AgendaTurnosOnlineConsultoriosTest` 9 y
    `CatalogoDeTurnosTest` +6 (26) (rojo: 65 errores de compilación). `:core:data:jvmTest --rerun` 3066, 0 fallas;
    `:core:data:compileKotlinWasmJs --rerun` compila.

- [x] **T7. Repositorio del panel.** RF-1, RF-2, RF-7, RF-31
  - Hecho cuando: `AdminRepositoryEspecialidadesTest` comprueba listas elegibles y de la pestaña (con vigencia y origen),
    que lo no vigente sigue dando el nombre en la tarjeta del médico y que no queda forma de crear una especialidad solo
    en el dispositivo; todo `:core:data:jvmTest` en verde.
  - Hecha (2026-11-22, sin commit). `AdminRepository` (parámetros nuevos con valor por defecto `agenda`, `vigencia`,
    `turnosActual`; `DataModule` los pasa): `observarEspecialidadesElegibles`, `observarEspecialidadesDeLaPestania`,
    `observarConsultoriosElegibles`, `observarConsultoriosDeLaPestania` (base + vigencia), `observarAvisoDeOtroTurnos`,
    `medicosActivosPorEspecialidad`, `cantidadesPorConsultorio`, y `traerEspecialidades`, `traerConsultorios`,
    `crearEspecialidad`, `cambiarActivoEspecialidad`, `crearConsultorio`, `cambiarActivoConsultorio` (delegan en
    `AgendaTurnosOnline`; sin él, `TobbException sin_turnos` sin tocar nada). `observarEspecialidades` queda solo para el
    nombre en la tarjeta del médico (RF-7). Se quitaron `AdminRepository.guardarEspecialidad` y
    `TurnosRepository.guardarConsultorio` (escribían con `dirty`). `CatalogoDeTurnos`: `consultoriosDeLaPestania`.
    `AdminViewModel` (ajuste mínimo, provisorio para T8/T9): `nuevaEspecialidad`, `guardarEspecialidad`, `nuevoConsultorio`
    y `guardarConsultorio` mantienen su firma pero van a turnos con aviso de éxito o el motivo (`codigoHc` ya no se usa);
    las pantallas no cambiaron. Tests: `AdminRepositoryEspecialidadesTest` 7 (rojo: 60 errores de compilación),
    `CatalogoDeTurnosTest` +1 (27); `AdminRepositoryLicenciasTest` 20 sin cambios. `:core:data:jvmTest --rerun` 3074, 0
    fallas; `:core:data:compileKotlinWasmJs --rerun`, `-Pentorno=dev :features:admin:compileKotlinJvm --rerun` y
    `-Pentorno=dev :composeApp:compileKotlinWasmJs` compilan.

## E3 — App: interfaz (`features/admin`)

- [x] **T8. Selectores por identidad y avisos del alta.** RF-1, RF-9, RF-10, RF-11, RF-12
  - Hecho cuando: en `devWeb`, el alta y la tarjeta del médico ofrecen solo especialidades y consultorios elegibles, con
    nombres repetidos distinguibles; elegir uno no elegible (forzado con otro entorno) no manda nada y avisa; sin
    elegibles, el alta de un médico se frena con su aviso y la de una secretaria no; compila `:composeApp:compileKotlinWasmJs`.
  - Hecha en código y tests (2026-11-22, sin commit); **falta verla a mano en `devWeb`** (va a la lista de T10).
    `CatalogoDeTurnos.kt`: `OpcionDelSelector`, `opcionesDelSelector` (etiquetas distinguibles, orden de los elegibles),
    `idDeEtiqueta`, `valorDelSelector` (lo no elegible del médico se ve como «<nombre> (no disponible en turnos)»),
    `avisoAntesDeCrear` (RF-12 primero, después RF-11; secretaria y administrador nunca), `avisoAlCambiarEspecialidad` y
    `avisoAlCambiarConsultorio`. `AdminViewModel`: `especialidadesElegibles`, `consultoriosElegibles`, `avisoDeOtroTurnos`;
    al abrir el panel trae los dos catálogos del administrador después de `sincronizarAdministracion` (RF-8; sin ellos no
    hay nada elegible); `crearUsuario` valida antes de mandar nada y recibe `alCrear` (el formulario se vacía solo si el
    alta salió); `cambiarEspecialidadDelMedico` / `cambiarConsultorioDelMedico` validan antes de guardar. `AdminScreens`:
    selectores del alta y de la tarjeta por identidad, solo con lo elegible, avisos de RF-9 y RF-12, «Crear usuario» quieto
    para un médico sin elegibles. Tests: `CatalogoDeTurnosTest` +4 (31; rojo: 30 errores de compilación).
    `:core:data:jvmTest --rerun` 3078, 0 fallas; con `-Pentorno=dev`, cada una con `--rerun`, compilan
    `:features:admin:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y
    `:composeApp:compileKotlinIosSimulatorArm64`.
- [x] **T9. Pestaña «Especialidades».** RF-2, RF-6, RF-8, RF-13 a RF-30
  - Hecho cuando: en `devWeb` contra el turnos local, la pestaña muestra activas e inactivas con su estado y sin columna
    de HC; «Actualizar» trae los dos catálogos; «Agregar en turnos» crea, reactiva o avisa duplicado y no se dispara dos
    veces; «Desactivar» pide la confirmación con la cantidad y su origen; activar y desactivar muestran el estado que
    devuelve turnos; sin conexión y con un turnos sin los pedidos se ven los avisos de RF-19, RF-20 y RF-27.
  - Hecha en código y tests (2026-11-22, sin commit); **falta la prueba a mano en `devWeb`** (lista de T10).
    `admin/PanelCatalogo.kt` (nuevo): `PanelDeCatalogo` (un alta a la vez `agregando`, una fila a la vez `enCurso`,
    `confirmacion`, `confirmar`, `cancelar`), `Confirmacion`, `nombreDelCuerpo` y `PanelEspecialidades` (`puedeAgregar`,
    `agregar` con duplicado local antes de pedir, avisos de agregada/reactivada, duplicado de turnos con el nombre del
    cuerpo y actualizar la lista, otros errores con su motivo y el nombre escrito; `pedirCambio`: «Desactivar» con la
    confirmación de RF-25, «Activar» directo; el aviso sale del estado que devolvió turnos; `especialidad_no_encontrada`
    actualiza la lista). `AdminViewModel`: `especialidadesDeLaPestania`, `actualizarCatalogos` (catálogo común + los dos
    del administrador, `actualizandoCatalogos`), `panelEspecialidades` (médicos del dispositivo como respaldo de la
    cantidad); se quitaron `nuevaEspecialidad` y `guardarEspecialidad`. `AdminScreens`: «Actualizar», «Nueva especialidad»
    con solo «Nombre» y «Agregar en turnos» (el campo se vacía solo si salió), tabla «Especialidad / Estado» sin columna
    de HC, acción quieta mientras está en curso, `ConfirmDialog`. Tests: `PanelEspecialidadesTest` 14 (rojo: 20 errores
    de compilación). `:core:data:jvmTest --rerun` 3092; con `-Pentorno=dev` y un `--rerun` por tarea compilan
    `:features:admin:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y
    `:composeApp:compileKotlinIosSimulatorArm64`.

- [x] **T9b. Pestaña «Consultorios».** RF-34 a RF-44
  - Hecho cuando: en `devWeb` contra el turnos local, la pestaña muestra activos e inactivos con dirección, teléfono y
    estado; «Nuevo consultorio» (Nombre, Dirección, Teléfono) agrega en turnos, reactiva o avisa duplicado, y no deja
    agregar con campos vacíos o un teléfono con letras; «Desactivar» pide la confirmación con secretarias, médicos y
    origen de las cantidades; uno con turnos por delante muestra el aviso de RF-41; ya no hay alta ni interruptor
    locales (`AdminRepositoryEspecialidadesTest` con los consultorios de la pestaña en verde).
  - Hecha en código y tests (2026-11-22, sin commit); **falta la prueba a mano en `devWeb`** (lista de T10).
    `PanelConsultorios` (en `PanelCatalogo.kt`): `puedeAgregar` (los tres campos y teléfono válido, sin alta en curso),
    `avisoDelTelefono`, `agregar` (duplicado local, avisos de agregado y de reactivado con los datos de antes, duplicado de
    turnos con actualizar), `pedirCambio` con la confirmación de RF-40 (secretarias y médicos de turnos o, si no los
    informa, los del dispositivo: secretarias vinculadas y médicos activos con ese consultorio), `con_turnos` con la
    cantidad, `consultorio_no_encontrado` con actualizar. `AdminViewModel`: `consultoriosDeLaPestania`,
    `panelConsultorios`; se quitaron `nuevoConsultorio` y `guardarConsultorio` (ya no hay alta ni interruptor locales).
    `AdminScreens`: «Actualizar», «Nuevo consultorio» (Nombre, Dirección, Teléfono con su aviso, «Agregar en turnos»; se
    vacía solo si salió), tabla «Consultorio / Dirección / Teléfono / Estado» con «Desactivar/Activar» y
    `ConfirmDialog`. Tests: `PanelConsultoriosTest` 11 (rojo: 17 errores de compilación); `AdminRepositoryEspecialidadesTest`
    7 (con los consultorios de la pestaña). `:core:data:jvmTest --rerun` 3103, 0 fallas; mismas cuatro compilaciones con
    `-Pentorno=dev`, cada una con su `--rerun`.

## E4 — Verificación

- [ ] **T10. Prueba manual y cierre.** RF-1 a RF-44 (con los pasos de consultorios del plan §9)
  - Hecho cuando: el usuario (o el reviewer) pasó con `devWeb` contra el turnos local: alta de una especialidad desde la
    app y alta de un médico con ella aceptada por turnos; desactivarla (sale de la lista pública de turnos, los médicos no
    cambian) y reactivarla; mismo nombre con otras tildes; cambio de entorno en el mismo navegador (nada elegible hasta
    actualizar); una especialidad creada antes solo en el dispositivo ya no aparece y nada sale en el `sync/push`; queda
    escrita la lista de producción del plan §7 (no ejecutada).
  - **Pendiente del usuario.** Lista única con lo que quedó a mano de T8, T9 y T9b. Solo contra el turnos local; datos
    inventados; sin credenciales (entrar con el administrador de prueba del turnos local que ya usás).

    **Preparación**
    1. MAMP prendido (Apache :8888, MySQL :8889); turnos local en la rama `salud360-especialidades` (ya está así).
    2. Scripts **fuera del repo** en `/tmp/salud360-007-prueba/` (ver `LEEME.txt`; se pierden al reiniciar la Mac):
       `./preparar.sh` respalda `especialidads` y `consultorios` enteras y los `AUTO_INCREMENT` de las tablas que toca la
       prueba (en la base aparte `salud360_007_respaldo`) y saca la foto. Al final `./restaurar.sh` borra lo creado
       (especialidades, consultorios, usuarios, médicos, secretarias, HC habilitadas, vínculos y turnos de prueba), devuelve
       estado y `updated_at` de lo que ya existía, vuelve los contadores y tiene que decir «Base tobb: igual que antes».
       No cargar horarios a un consultorio de prueba (tienen clave foránea y la restauración no los borra).
    3. App: `./gradlew devWeb` (http://localhost:8080) como administrador. Si la sesión venía de otro entorno, cerrar sesión.

    **1. Al abrir el panel**
    - [ ] Sin tocar nada, el panel trae los catálogos del administrador: la pestaña «Especialidades» muestra activas e
          inactivas con «Activa»/«Inactiva» y sin columna de historia clínica; «Consultorios» muestra activos e inactivos con
          dirección, teléfono y estado.
    - [ ] Una especialidad creada antes solo en el dispositivo (si había) ya no aparece en ningún lado, y en la consola del
          navegador el `sync/push` no lleva especialidades ni consultorios.

    **2. Pestaña «Especialidades»**
    - [ ] «Agregar en turnos» quieto con el nombre vacío; con «PRUEBA SALUD360 ESPECIALIDAD»: «Especialidad «…» agregada en
          turnos», el campo se vacía, aparece activa y en la lista pública de turnos (`/seleccionar_especialidad`).
    - [ ] El mismo nombre con otras mayúsculas y tildes («prueba salud360 especialidád»): «Ya existe la especialidad «…»» sin
          pedir nada (no hay pedido nuevo en la pestaña Red).
    - [ ] «Desactivar» una con médicos activos (p. ej. la de la médica de prueba): la confirmación dice «(N, según turnos)»;
          «Cancelar» no cambia nada; «Desactivar» → «… desactivada en turnos», sale de la lista pública y los médicos siguen
          igual en «Médicos». Mientras espera, su botón no se puede tocar. Volver a «Activar» → «… activada en turnos».
    - [ ] Desactivar la de prueba y volver a agregarla por nombre: «Se reactivó la especialidad «…» en turnos».
    - [ ] Sin conexión (MAMP apagado o red cortada): agregar → «Sin conexión: la especialidad no se creó» y el nombre queda
          escrito; desactivar → «Sin conexión: no se cambió la especialidad»; «Actualizar» avisa «No se pudo actualizar la
          lista de turnos: …».

    **3. Pestaña «Consultorios»**
    - [ ] «Agregar en turnos» quieto con un campo vacío; un teléfono con letras muestra «El teléfono tiene que tener solo
          números». Con «PRUEBA SALUD360 CONSULTORIO», una dirección inventada y «(0291) 455-0000»: «Consultorio «…»
          agregado en turnos», se vacían los campos y aparece con el teléfono 2914550000.
    - [ ] «Desactivar» el de prueba: la confirmación dice secretarias y médicos y «(según turnos)»; desactivado → «…
          desactivado en turnos». Volver a agregarlo con otra dirección: «Se reactivó el consultorio «…» en turnos, con la
          dirección y el teléfono que tenía» y quedan los de antes.
    - [ ] Con un turno por delante (`turno-de-prueba.sql`, reemplazando `<ID>` por el número del consultorio de prueba y
          `<MAÑANA>`): «Desactivar» → ««…» tiene 1 turnos por delante: no se puede desactivar…» y sigue activo.
    - [ ] Ya no hay interruptor ni alta solo locales.

    **4. Alta de un médico y su tarjeta (Usuarios / Médicos)**
    - [ ] En «Nuevo usuario» con rol Médico, los selectores ofrecen solo lo elegible; dos consultorios con el mismo nombre se ven
          como «<nombre> (1)» y «(2)». La especialidad recién agregada está y queda elegible enseguida.
    - [ ] Crear un médico de prueba (datos y mail inventados) con esa especialidad y el consultorio de prueba: turnos lo acepta
          (aviso «Usuario … creado») y el formulario se vacía; si falla, lo escrito queda.
    - [ ] En su tarjeta, cambiar especialidad y consultorio solo ofrece lo elegible; desactivar su especialidad en la pestaña y
          volver a la tarjeta: se ve «<nombre> (no disponible en turnos)».
    - [ ] Desactivar todas las especialidades elegibles no hace falta: alcanza con el caso de otro turnos (paso 5) para ver que
          el alta de un **médico** se frena («No hay especialidades activas en turnos…») y la de una **secretaria** no.

    **5. Cambio de entorno en el mismo navegador**
    - [ ] Cerrar `devWeb` y volver a abrirlo apuntando al mismo turnos local con otra URL (sin tocar producción):
          `./gradlew devWeb "-Psalud360.entorno.dev.turnos=http://127.0.0.1:8888/TurnosOnlineBB/TurnosImage/public/index.php"`;
          cerrar sesión y volver a entrar como administrador. Después **apagar MySQL del MAMP** (Apache sigue) y abrir
          Administración: como el catálogo guardado es de la otra URL y el nuevo no se puede traer, se ve «La lista es de otro
          turnos: tocá Actualizar (hace falta conexión)» en Usuarios, Médicos, Especialidades y Consultorios, no hay nada
          elegible y el alta de un médico se frena (la de una secretaria no). Prender MySQL y tocar «Actualizar»: el aviso se
          va y vuelve lo elegible. Al final, volver a `./gradlew devWeb` a secas y cerrar sesión.

    **6. Cierre**
    - [ ] `./restaurar.sh` dice «Base tobb: igual que antes».
