# Plan — Spec 104: HC de odontología, escritura hacia la web

Estado: aprobado (2026-11-22; Q1 a Q3 resueltas, ver §8). Cambio del 2026-11-30 (ficha del paciente nuevo, spec
RF-70 a RF-79 y RF-73b): §2b, §4b, D8 y D9, tests, T23b y T23c, §9; **aprobado el 2026-11-30**, Q4 a Q6 resueltas (§8).
Spec: [spec.md](spec.md), aprobada el 2026-11-22 (42 RF). App: rama `hc_odontologia`.

## 1. Resumen y decisiones clave

- **Servidor (copia A, rama `salud360-api`)**: pedidos de escritura nuevos de la API Salud 360, en archivos propios
  (servicios, reglas puras, controladores), sobre el esquema real de `hc_odontologia`, con el comportamiento de B. Una
  **migración nueva** (aprobada en la spec): tabla `salud360_envios`. La lectura de la 102 suma la «versión» de alerta y
  odontograma (para RF-40) y las secciones en `auth/perfil` (desde el 2026-12-01, las cinco siempre; sin habilitación
  por sección, T23f).
- **Web del navegador (B)**: la regla de saldo por fecha e id en los cuatro métodos de `MedicoController` (RF-63). Dónde y
  cómo se versiona: **pregunta Q1**.
- **App**: una **cola de envío propia de odontología** (`OdontologiaEnvio`, como `HcClinicaEnvio`), con el backend de
  odontología declarado `envioPropio = true` y `soloLectura = false`; la cola, los estados por dato y «lo enviado» se
  guardan en `paciente_extra` con `dirty = 0` (como la HC general): **sin migración local** (la última sigue siendo
  `10.sqm`, v11).
- Lo de la 101 (ids sin prefijo) y sus cabeceras de consulta `dirty` **no salen nunca**: `HcApiSync` ignora a odontología
  por `envioPropio` y la cola propia solo toma envíos que ella misma armó (RNF-6, con test).
- Ejecución **todo seguido** (Q3, decisión del usuario): E1 a E6 sin parada intermedia entre servidor y app; son 25 tareas.

## 2. Servidor de odontología (fuera de este repo)

Carpeta: `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia` (A), rama `salud360-api`, commits
locales sin push. Base local `hc_odontologia` (MAMP `127.0.0.1:8889`). Producción ya tiene la API de la 102.

### Antes de empezar (T1)

- `php artisan migrate:status` contra la base local: ver qué migraciones figuran como corridas (la base vino de producción,
  B, y A no tiene los archivos de 2025-10). La migración nueva se corre **sola**, con `--path`, nunca un `migrate` general.
- Medir los límites de subida (`upload_max_filesize`, `post_max_size`, `max_execution_time`, `memory_limit`) en el MAMP y en
  el hosting de producción (con un `phpinfo` temporal o `ini_get` desde una ruta de diagnóstico que se borra): si alguno no
  deja 50 MB, se avisa al usuario (cambio de hosting/`.htaccess`, fuera de este plan).

### Archivos

| Archivo | Responsabilidad | RF |
|---|---|---|
| `database/migrations/2026_11_22_000000_create_salud360_envios_table.php` (nuevo) | `salud360_envios`: `id`, `user_id`, `clave` (string 120), `tipo` (string 40), `paciente_id`, `respuesta` (text, JSON de lo que se devolvió), `created_at`, `updated_at`; **único `(user_id, clave)`**; índice por `paciente_id` | RF-33 |
| `app/Services/Salud360/Reglas/EnviosReglas.php` | Formato de la clave (`odo:<dispositivo>:<id local>:<acción>`, hasta 120), qué hacer ante una clave repetida (devolver la respuesta guardada) | RF-33 |
| `app/Services/Salud360/Reglas/SaldosReglas.php` | Recalcular el saldo de todas las filas del paciente ordenadas por fecha e id, desde 0, en decimal exacto (`bcadd` o centavos enteros) | RF-23, RF-63 |
| `app/Services/Salud360/Reglas/MontosReglas.php` | Monto nuevo ≥ 0 con hasta 2 decimales y hasta 8 enteros; un monto marcado «sin tocar» se acepta tal cual | RF-24, RF-24b |
| `app/Services/Salud360/Reglas/EscrituraReglas.php` | Secciones habilitadas (config), orden y textos de validación de radiografías de B, formato del odontograma, `alerta` `si`/`no`, comparación de versión (RF-40) | RF-3, RF-20, RF-21, RF-26, RF-40 |
| `app/Services/Salud360/EnviosService.php` | Envuelve cada escritura en una transacción con el registro de la clave: si ya existe, devuelve su respuesta; si no, aplica, guarda la respuesta y la devuelve | RF-33 |
| `app/Services/Salud360/EscrituraService.php` | La escritura de cada sección replicando B sin usar su código: alerta (consulta de referencia a la actual), odontograma (reemplazo entero; consulta de la creación), plan (alta con la fecha enviada, cambios de un campo, borrado físico), trabajo realizado (alta, edición de los cuatro campos con consulta actual, borrado físico, y **recálculo de todos los saldos**), radiografías (mover el archivo a `public/radiografias` buscando el directorio público como B; borrado de fila y archivo), consultas (tipo 5, `activo` 1, `es_foto` 0, edad 0; **sin `medico_infos`**) | RF-10, RF-20 a RF-27, RF-60 |
| `app/Http/Controllers/Api/Salud360/EscrituraController.php` (nuevo) | Pedidos (todos con la clave en `X-Salud360-Clave`): `POST consultas`; `PUT pacientes/{id}/alerta`; `PUT pacientes/{id}/odontograma`; `POST pacientes/{id}/plan`, `PUT plan/{id}` (un campo), `DELETE plan/{id}`; `POST pacientes/{id}/trabajos`, `PUT trabajos/{id}`, `DELETE trabajos/{id}` (devuelven los saldos de todas las filas); `POST pacientes/{id}/radiografias` (multipart), `DELETE radiografias/{id}`. Respuestas: `403 seccion_no_habilitada` (se quita en T23f), `403 licencia_vencida`, `403 no_corresponde`, `404 no_encontrado`, `409 conflicto` (con la versión actual), `422 validacion` (texto de B) | RF-1, RF-3 a RF-5, RF-10, RF-20 a RF-27, RF-34, RF-35, RF-40, RF-41 |
| `PacienteController.php` (lectura de la 102, aditivo) | `historia` suma `version` (marca de `updated_at`) de alerta y odontograma | RF-40 |
| `AuthController.php` (aditivo) | `auth/perfil` suma `secciones_escritura`: **desde el 2026-12-01 (T23f), las cinco siempre**, de una constante de `EscrituraReglas` | RF-3, RF-3b |
| `config/salud360.php` | ~~`secciones_escritura` desde `.env`~~: **se quita en T23f** (2026-12-01); ninguna escritura consulta la config para decidir si una sección escribe y desaparece `403 seccion_no_habilitada` | RF-3 |
| `routes/api.php` | Rutas de escritura en el grupo `salud360` (con el límite por médico de la 102) | — |
| `tests/Unit/Salud360{Envios,Saldos,Montos,Escritura}ReglasTest.php` | Un test por clase | ver §6 |
| `md/API_SALUD360_ODONTOLOGIA.md` | Sección «Escritura» (pedidos, clave, códigos, qué escribe en cada tabla y qué no) | — |

## 2b. Servidor: ficha del paciente nuevo (cambio del 2026-11-30; T23b)

Referencia de comportamiento: `PacienteController::altaPacienteMedicoSecretaria` de B (busca con `getPacienteDNI` una ficha
activa por DNI —`first()`—; si no hay, `altaPaciente`; después agrega la asignación en `medico_pacientes` con `activo = 1`
si el médico no la tiene activa). Modelo de código: `PacienteVinculoService` de la API de pediatría (transacción, alta con
todas las columnas NOT NULL, `asegurarVinculoMedico` que reactiva en vez de duplicar). Diferencias con pediatría: sin
columna `paciente_id_tobb` (la 102 vincula solo por DNI) y sin desempate por apellido/fecha (más de una ficha → rechazo,
DW-104-2).

**Antes de escribir código:** `SHOW CREATE TABLE pacientes` y `SHOW CREATE TABLE medico_pacientes` en la base local (vino de
producción; las migraciones de A pueden no coincidir). Según la migración de A, `pacientes` tiene NOT NULL `nombre`,
`apellido`, `dni` (int), `telefono`, `domicilio`, `mail`, `fecha_nacimiento`, `obra_social`, `numero_afiliado`,
`obra_social_plan`, `obra_social_foto`, `sexo`, `nombre_familiar`, `telefono_familiar`, `cantidad_hermanos`, `localidad`,
`activo`; `medico_pacientes`: `medico_user_id`, `paciente_id`, `activo`. Anotar en la memoria cualquier diferencia.

| Archivo | Responsabilidad | RF |
|---|---|---|
| `app/Services/Salud360/Reglas/FichaPacienteReglas.php` (nuevo) | `decidir(enCartera, enBase)`: en la cartera → usar y completar vacíos (RF-75, cambio del 2026-12-01); 1 en la base fuera de la cartera → asignar (Q4) y completar vacíos; >1 → `paciente_ambiguo` (RF-74); 0 → crear. `filaNueva(datos)`: formato de `altaPaciente` de B (mayúsculas en nombre, apellido, mail, afiliado, plan, domicilio, localidad; vacíos `''`, `fecha_nacimiento` `1000-01-01 00:00:00`, `cantidad_hermanos` 0, `obra_social_foto` `''`, `activo` 1). `esVacio(columna, valor)`: `NULL`, texto vacío o de solo espacios, fecha que empieza con `1000-01-01` o `0000-00-00`, `0` en columnas numéricas. `camposACompletar(fila, datos)`: solo nombre, apellido, `fecha_nacimiento`, sexo, teléfono, mail, domicilio, localidad, obra social, afiliado y plan que estén vacíos en la fila **y** no vacíos en la app, con el formato de `filaNueva`; nunca `dni`, `activo`, `obra_social_foto` ni lo que la app no tiene (`nombre_familiar`, `telefono_familiar`, `cantidad_hermanos`). DNI con `DniReglas::normalizar` (RF-72) | RF-71 a RF-75, RF-73b |
| `app/Services/Salud360/FichaPacienteService.php` (nuevo) | En una transacción, con `GET_LOCK('s360_odo_dni_<dni>')` para que dos pedidos con el mismo DNI no creen dos fichas: busca en la cartera, después en la base (`activo = 1`), decide, crea o asigna (reactiva la asignación desactivada en vez de duplicarla); al asignar, con la fila bloqueada (`lockForUpdate`), aplica `camposACompletar` (Q6) en la **misma transacción** y la misma pasada de `EnviosService` (una clave repetida devuelve la respuesta guardada sin volver a escribir); **cambio del 2026-12-01 (T23d):** una ficha que ya estaba en la cartera también pasa por `camposACompletar` con la fila bloqueada; si la lista sale vacía no hay `UPDATE` (no cambia `updated_at`); la respuesta suma `completados` (los nombres de las columnas escritas). Nunca `medico_infos`, `consultas` ni secciones | RF-71 a RF-76, RF-73b, RF-60 |
| `EscrituraController.php` (aditivo) | `POST pacientes` con `X-Salud360-Clave` (por `EnviosService`, tipo `ficha`; RF-76): `201` creada / `200` asignada o existente, con la ficha en el formato de la cartera (`CarteraReglas::ficha`) y `resultado` (`creada`/`asignada`/`existente`); `422 dni_invalido`, `409 paciente_ambiguo`, y los de la escritura (licencia, médico no vinculado; el `403 seccion_no_habilitada` se quita en T23f) | RF-70 a RF-77 |
| `routes/api.php` | La ruta en el grupo de escritura | — |
| `tests/Unit/Salud360FichaPacienteReglasTest.php` | Los cuatro casos de `decidir`, `filaNueva`, `esVacio` (cada forma de vacío y lo que no lo es, como `'1'` o una fecha real), `camposACompletar` (no pisa, no toca DNI ni lo que la app no tiene), DNI inválido y 99999 | RF-71 a RF-75, RF-73b |
| `md/API_SALUD360_ODONTOLOGIA.md` | `POST pacientes`: qué escribe (`pacientes`, `medico_pacientes`) y qué no | — |

Prueba por HTTP contra la copia local (DNI inventados): crear, repetir la clave, ficha ya en la cartera (sin cambios),
ficha de otro médico con campos vacíos (se asigna y se completan solo esos; repetir la clave no vuelve a escribir), dos
fichas con el mismo DNI, DNI inválido; limpieza por id y por clave; conteos y `CHECKSUM TABLE` de `pacientes`,
`medico_pacientes`, `medico_infos` y `consultas` iguales antes y después.

## 3. Web del navegador (B, fuera de este repo)

Cambio en `MedicoController` de **B** (A no tiene `actualizarPlanTratamientoPago` ni `listarDeudores`):

- `guardarPlanTratamientoPago`, `actualizarPlanTratamientoPago`, `eliminarPlanTratamientoPago`: después de escribir,
  recalcular y guardar el saldo de **todas** las filas del paciente por fecha e id con la misma regla que `SaldosReglas`
  (se copia la regla en un helper del controlador o se usa la clase de reglas si ya está sincronizado con A).
- `listarDeudores`: saldo de la **última fila por fecha e id** de cada paciente (en vez de `MAX(id)`), > 0.
- Prueba: en el navegador contra la copia local (agregar con fecha anterior, editar, borrar, Deudores) y un test Unit de la
  regla.

Dónde se versiona (Q1, resuelta): commit «sincronizar con producción» en `main` de A con el código de B, `salud360-api`
rebasada encima y el cambio de la web en la rama aparte `saldos-por-fecha`; a producción sube solo `MedicoController.php`.

## 4. App (este repo)

### `core/data` — lógica pura (commonMain)

`odontologia/EscrituraOdontologia.kt` (nuevo):

| Regla | RF |
|---|---|
| ~~`seccionesQueEscriben(app, servidor)`~~: **se quita en T23f** (2026-12-01): todas las secciones escriben siempre; no se lee `secciones_escritura` del perfil ni hay `SECCIONES_ESCRITURA_APP`. `clasificarErrorDeEnvio` pasa un `404`/`405` **sin** el `codigo` de la API (ruta que el servidor no conoce) a «En espera: la web todavía no acepta cambios desde la app» y deja de tener «sección no habilitada» | RF-3, RF-35 |
| `claveDeEnvio(dispositivo, idLocal, accion)` | RF-33 |
| `planDeEnvio(pendientes)`: por paciente, en el orden en que se hicieron; la consulta antes que lo que cuelga de ella (RF-16) | RF-16, RF-31 |
| `clasificarErrorDeEnvio(error)`: confirmado / en espera (sin conexión, turnos caído, 429, 5xx, sección no habilitada, licencia, sesión, vínculo, HC) / rechazado (422, 404, no corresponde) / conflicto (409) | RF-34, RF-35, RF-40, RF-41 |
| `montoParaEnviar(nuevo, original, tocado)` y validación ≥ 0 con 2 decimales | RF-24, RF-24b |
| `estadoVisible(dato, envios)` y `pendientesDelPaciente(...)` | RF-30, RF-37 |
| `seDejaPisar(dato, envios)`: la lectura no reemplaza un dato con envío pendiente, rechazado o en conflicto | RF-38 |
| Validación previa de radiografías con el orden y los textos de B (reemplaza `Radiografias.kt` de la 101 para la escritura) | RF-26 |

### `core/data` — datos y red

| Archivo | Cambio | RF |
|---|---|---|
| `network/hc/OdontologiaEscrituraApi.kt` (nuevo) | Cliente de los pedidos de §2 sobre `HcApiClient`, con la clave en el encabezado; radiografías multipart | RF-10, RF-20 a RF-27 |
| `odontologia/ColaOdontologia.kt` (nuevo) | Envíos pendientes guardados en `paciente_extra` del paciente (`odo_envio_<clave>`: acción, datos, estado, intentos), `dirty = 0`; sobreviven a cerrar la app. Los bytes de una radiografía quedan en `ArchivoStore` (persistente en web desde la 101) | RF-32, RF-36 |
| `sync/OdontologiaEnvio.kt` (nuevo) | Motor de la cola: el autoguardado solo marca; envía unos 4 s después del último cambio; uno por paciente a la vez; reintentos 15 s, 1 min, 5 min y después cada 5 min para las transitorias; las de permiso, al abrir la HC o iniciar sesión; corta en el primer paso que falla; al confirmar, en una transacción: reemplaza la fila local por la de la web (`odp-…` → `odw-…` con `remoto_id`), saldos devueltos, quita el envío | RF-30 a RF-37 |
| `repos/OdontologiaBackend.kt` (compartido de la 102) | `soloLectura = false`, `envioPropio = true` (así `HcApiSync` no lo toca); la lectura respeta `seDejaPisar` (RF-38) y guarda la `version` de alerta y odontograma | RF-38, RF-40, RNF-6 |
| `repos/OdontologiaRepository.kt` | Escribir en las secciones habilitadas: alta optimista con ids `odp-<uuid>` (visibles, distintos de los de la 101 y de los `odw-`), cambio y baja de lo de la web, y en cada caso el envío en la cola; lo de la 101 sigue oculto | RF-1, RF-2, RF-50 |
| `odontologia/LecturaOdontologia.kt` | `visibleEnLectura` acepta `odw-` y `odp-` | RF-50 |
| `odontologia/MontosOdontologia.kt` y `ListasOdontologia.kt` | Montos de entrada con hasta 2 decimales (`aceptarMonto`), sin negativos | RF-24 |
| `DataModule.kt` (compartido) | `single { OdontologiaEnvio(...) }` y su arranque con la sesión (como `HcClinicaEnvio`) | — |

### `especialidades/odontologia` y `features/hc`

| Archivo | Cambio | RF |
|---|---|---|
| Las cinco secciones y `EstadoOdontologia` | Editables solo si su sección escribe; estado de envío por dato; «Reintentar», «Descartar», «Ver lo de la web», «Enviar igual»; trabajo realizado con los cuatro campos y montos con 2 decimales; radiografías con ZIP/RAR | RF-1, RF-24, RF-24b, RF-26, RF-30, RF-34, RF-40, RF-51 |
| `Odontologia.kt` y `VistaSoloLecturaOdontologia.kt` | Si escribe alguna sección, «Nueva consulta» crea la consulta (local `odp-c…` + envío) y la abre; si no, la vista de la 102 | RF-10 a RF-12 |
| `features/hc/EspecialidadRegistry.kt` y `HistoriaClinicaScreen.kt` (compartidos, aditivos) | El aporte de la especialidad decide en el momento qué hace «Nueva consulta» y si hay «continuar en curso» | RF-10, RF-11, RF-14 |
| `features/hc/ConsultaScreen.kt` (compartido, aditivo) | Para odontología: sin «Guardar y cerrar» ni «Anular»; cabecera con el contador de pendientes del paciente y sin «Solo lectura» si escribe alguna sección | RF-11, RF-30, RF-51 |

### 4b. Ficha del paciente nuevo (cambio del 2026-11-30; T23c)

| Archivo | Cambio | RF |
|---|---|---|
| `odontologia/EscrituraOdontologia.kt` | `queHaceNuevaConsulta(motivoSinVinculo, secciones)`: vinculado → consulta; `SIN_FICHA` con secciones → ficha + consulta, sin confirmación (Q5); `DOCUMENTO_INVALIDO`, `VARIAS_FICHAS` o sin secciones → la 102. `fichaParaEnviar(paciente)` (DNI como número y los datos de RF-71). `planDeEnvio`: la ficha va primera y la consulta depende de ella. `clasificarErrorDeEnvio`: `dni_invalido` y `paciente_ambiguo` → rechazado | RF-70 a RF-74, RF-77 |
| `odontologia/ColaOdontologia.kt` | Acción `crear_ficha` (una por paciente de la app; si ya hay una pendiente, no se agrega otra) | RF-76, RF-77 |
| Cambio del 2026-12-01 (T23d): `EscrituraOdontologia.kt`, `ColaOdontologia.kt`, `OdontologiaEnvio.kt`, `OdontologiaRepository.kt` | Acción `completar_ficha` (el mismo `crearFicha` de la API, con su propia clave): `queHaceNuevaConsulta` para un paciente vinculado agrega `completar_ficha` antes de la consulta si el paciente no tiene la marca `odo_ficha_completada` en `paciente_extra` (`dirty = 0`) ni otro `completar_ficha` pendiente. La consulta **no depende** de él en `planDeEnvio` (si falla, la consulta y sus cambios salen igual). La marca se pone al confirmarse o descartarse el envío, y también al confirmarse un `crear_ficha` (RF-70 a RF-73b). Al confirmar no se cambia nada del paciente en la app | RF-75, RF-75b |
| `network/hc/OdontologiaEscrituraApi.kt` | `crearFicha(datos, clave)` | RF-71 |
| `sync/OdontologiaEnvio.kt` | Ficha antes que la consulta; la consulta y sus cambios «En espera: falta crear la ficha en la web»; rechazo o descarte → dependientes «No se pudo enviar: la ficha no se creó en la web»; al confirmar, en la misma transacción, guarda el vínculo (el mismo de la 102, RF-21) y la consulta toma el id de la ficha al enviarse. Los datos se leen del paciente al enviar (RF-71) | RF-76 a RF-78 |
| `repos/OdontologiaRepository.kt` / `OdontologiaBackend.kt` | «Nueva consulta» de un paciente `SIN_FICHA`: encola ficha + consulta; la lectura no pide nada hasta que haya vínculo (102, RF-26) | RF-70, RF-78 |
| `especialidades/odontologia` (`Odontologia.kt`, aviso de la HC) y `features/hc/HistoriaClinicaScreen.kt` (aditivo) | Aviso de RF-79; «Nueva consulta» habilitada en `SIN_FICHA`, sin diálogo (RF-70) | RF-70, RF-79 |

Sin migración local: el vínculo se guarda como en la 102 y la cola, en `paciente_extra`.

### Lo que se reusa

De la 101: pantallas, reglas del odontograma, listas, confirmaciones, `ArchivoStore`. De la 102: el backend, la lectura, la
vinculación, los ids `odw-`, las marcas «Ya no figura en la web», la licencia. De la HC general: el patrón de la cola
(`HcClinicaEnvio`), `paciente_extra` para estados, `clasificarErrorDeEnvio` como modelo.

## 5. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Cola propia `OdontologiaEnvio` con `envioPropio = true` | `HcApiSync`: trabaja por consulta y por filas `dirty`; empujaría las cabeceras y lo `dirty` de la 101 (RNF-6) y no tiene estado por dato ni claves |
| D2 | Cola y estados en `paciente_extra` (`dirty = 0`), sin migración local | Tabla nueva `envio_odontologia`: migración 11 (el usuario prefiere evitarla) |
| D3 | Ids `odp-` para lo creado y no confirmado; al confirmar, `odw-<id>` | Usar el mismo id local con `remoto_id`: la lectura de la 102 identifica lo de la web por `odw-` y duplicaría la fila |
| D4 | Versión (`updated_at`) de alerta y odontograma en la lectura y en el envío | Comparar contenidos: más pesado y no detecta un cambio y vuelta |
| D5 | Registro de envíos con único `(user_id, clave)` y la respuesta guardada | Caché de Laravel: se borra y duplicaría un reintento tardío (spec RF-33) |
| D6 | Escritura reimplementada en servicios propios de la API | Llamar a `MedicoController` de A: le falta código de B y escribe `medico_infos` |
| D7 | Saldos en decimal exacto en el servidor | Flotantes: errores de redondeo y Deudores con saldos de 0,0000001 |
| D8 | La ficha es un envío propio (`POST pacientes`, clave propia), primero en la cola | Crearla dentro de `POST consultas`: mezcla dos altas en un pedido, el rechazo de la ficha no se distingue del de la consulta y la clave de la consulta no protegería la ficha |
| D9 | Sin columna del id de turnos en `pacientes` (vínculo por DNI, como la 102) y `GET_LOCK` por DNI contra duplicados | Columna `paciente_id_tobb` como pediatría: migración del servidor nueva y contradice la decisión de la 102 |

## 6. Tests

Servidor (A): `php vendor/phpunit/phpunit/phpunit --testsuite Unit`.

| Test | RF |
|---|---|
| `Salud360EnviosReglasTest` | RF-33 |
| `Salud360SaldosReglasTest` (fechas desordenadas, misma fecha, decimales, negativos de la web, baja intermedia) | RF-23, RF-63 |
| `Salud360MontosReglasTest` | RF-24, RF-24b |
| `Salud360EscrituraReglasTest` (secciones, versión, textos y orden de radiografías, alerta, odontograma) | RF-3, RF-20, RF-21, RF-26, RF-40 |
| Curl contra la copia local, con limpieza por id y por clave y conteos + `CHECKSUM TABLE` de `consultas`, `alerta_medica`, `odontogramas`, `plan_tratamiento`, `plan_tratamiento_pagos`, `radiografias`, `medico_infos` antes y después: cada pedido, la misma clave dos veces, conflicto, sección apagada, licencia vencida, ZIP de 50 MB | RF-1 a RF-41, RF-60 |

App (`./gradlew :core:data:jvmTest`, `:especialidades:odontologia:jvmTest`):

| Test | RF |
|---|---|
| `EscrituraOdontologiaTest` (commonTest) | RF-3, RF-16, RF-24, RF-24b, RF-26, RF-30, RF-31, RF-34, RF-35, RF-38, RF-40 |
| `ColaOdontologiaTest` | RF-32, RF-36 |
| `OdontologiaEnvioTest` (servidor falso `HttpServer`): 4 s, orden, una clave por envío, reintentos, corte, confirmación en transacción, conflicto, rechazo, descartar | RF-10, RF-10b, RF-16, RF-30 a RF-37, RF-40, RF-41 |
| `OdontologiaSinEnvioTest` (ampliado): con la escritura encendida, `HcApiSync.empujarTodo()` y `SyncEngine` no mandan las cabeceras ni lo `dirty` de la 101; nada de la 101 entra en la cola | RF-13, RF-50, RNF-6 |
| `OdontologiaBackendTest` (+ la lectura no pisa lo pendiente y guarda la versión) | RF-38, RF-40 |
| `OdontologiaRepositoryTest` (+ alta optimista, ids `odp-`, cambio y baja de lo de la web) | RF-1, RF-2, RF-22, RF-25, RF-27 |
| Módulo: estado de cada sección editable/no editable, «Nueva consulta», sin cerrar ni anular | RF-10 a RF-12, RF-51 |
| `HcOdontologiaEscrituraE2ETest` (se saltea sin `salud360.test.hc.odontologia`): cada sección contra la copia local, limpieza por id y por clave | RF-1 a RF-41 |
| Ficha (T23c): `EscrituraOdontologiaTest` (`queHaceNuevaConsulta`, `fichaParaEnviar`, orden, errores), `OdontologiaEnvioTest` (ficha → consulta → cambios, rechazo y descarte con dependientes, vínculo guardado al confirmar, misma clave), `OdontologiaRepositoryTest` («Nueva consulta» en `SIN_FICHA`) y el E2E con un DNI inventado (crea, repite, limpia `pacientes` y `medico_pacientes`) | RF-70 a RF-79 |
| Servidor (T23b): `Salud360FichaPacienteReglasTest` + curl de §2b | RF-70 a RF-77 |
| Sin habilitación por sección (T23f): servidor, `Salud360EscrituraReglasTest` (perfil con las cinco siempre, ninguna escritura rechaza por sección) y curl con el `.env` sin la variable; app, `EscrituraOdontologiaTest` (todas escriben, `404` sin código → en espera, `404 no_encontrado` → RF-41) | RF-3, RF-3b, RF-35 |
| Completado de la ficha ya en la cartera (T23d): `Salud360FichaPacienteReglasTest` (`decidir` en la cartera → completar) y curl (con vacíos, sin vacíos sin `UPDATE`, clave repetida); app: `EscrituraOdontologiaTest`/`OdontologiaEnvioTest` (una vez por paciente, antes de la consulta y sin frenarla, marca al confirmar/descartar/crear, rechazo que no frena) | RF-75, RF-75b |

A mano (`./gradlew devWeb` contra la copia local): sin conexión y vuelta, dos pestañas en conflicto, radiografía ZIP,
saldos iguales en la app, la web y Deudores, todas las secciones escribiendo; lista en T24.

## 7. Orden de despliegue

1. Servidor local: T1 (sincronizar según Q1, `migrate:status`, límites) → T2 a T10.
2. Web local (cambio de B en el árbol sincronizado): T11.
3. App contra el servidor local: T12 a T22 → E2E (T23) → ficha del paciente nuevo: servidor (T23b) y app (T23c) →
   prueba manual (T24).
4. **Producción, con aprobación aparte, en este orden** (§9; cambio del 2026-12-01): respaldo → tabla `salud360_envios`
   por SQL manual → archivos de la API y del cambio de la web (por FTP, `route:clear` + `config:cache`) → límites de subida
   → app publicada → prueba con datos de prueba. Sin `.env` que tocar ni secciones que encender: todas escriben (RF-3).

## 8. Preguntas resueltas (usuario, 2026-11-22; plan y tareas aprobados)

- Q1. **Dónde se versiona el cambio de la web (B):** en `main` de A, un commit «sincronizar con producción» con el código
  de B (sin `.env`, `vendor`, `storage` ni `public/radiografias`); `salud360-api` se rebasa encima; el cambio de saldos y
  Deudores va en una rama aparte `saldos-por-fecha`; a producción se sube solo `MedicoController.php`, con aprobación.
  Descartado: parche directo sobre B sin git (no deja historia).
- Q2. **Límites de subida:** se miden en T1; si el hosting no deja 50 MB, **se le pide el cambio al hosting** (no se baja el
  tope de ZIP/RAR).
- Q3. **Ejecución todo seguido**: E1 a E6 sin parada intermedia entre servidor y app.
- Cambio del 2026-11-30, resueltas por el usuario el 2026-11-30:
  - Q4: ficha de otro médico → **se asigna** (RF-73).
  - Q5: **sin confirmación**; la ficha se crea al tocar «Nueva consulta» (RF-70).
  - Q6: al asignar una ficha existente, **se completan solo sus campos vacíos** con los datos de la app, en la misma
    transacción e idempotente por clave (RF-73b).
  - 2026-12-01: la ficha que ya está en la cartera también se completa (RF-75); para el paciente ya vinculado, una vez por
    paciente y dispositivo con la primera «Nueva consulta» desde la app (RF-75b, T23d).
- 2026-12-01, sin habilitación por sección (spec RF-3, RF-3b; T23f): se quitan `SALUD360_SECCIONES_ESCRITURA` y la
  lista `SECCIONES_ESCRITURA_APP` como candado. `auth/perfil` sigue informando `secciones_escritura` con **las cinco
  siempre** (fijas en el código, no en la config): una app que lea el dato ve todo habilitado; la app nueva no lo usa.
  Descartado: quitar el campo del perfil (rompería a quien lo lea) o dejar la variable con «todas» por defecto (seguiría
  existiendo un interruptor en el `.env`).
- Migración local: **no hace falta** (D2). Migración del servidor: `salud360_envios` (aprobada en la spec). Dependencias
  nuevas: ninguna.

## 9. Lista de producción (T25; escrita, **no ejecutada**)

Cada paso con aprobación del usuario, en este orden, y solo después de T24. «A» es la copia local de odontología
(`HCPediatria/public_html/odontologia/odontologia`); los hashes son MD5 de los archivos de git (`git show <rama>:<archivo> | md5`).

0. **Antes de tocar nada.** Respaldo de la base de producción de odontología y de `<carpeta pública>/radiografias/`. La 102
   tiene que estar ya en producción (su plan §8.1): si no, primero la 102. Bajar por FTP los archivos de producción que se van a
   reemplazar y comparar sus MD5 con los de `283b115` (última de la 102 en `salud360-api` después del rebase de T1):
   `Handler.php` fa0b6697… (igual a `main`: la 102 no lo tocó), `AuthController.php` e2336d54…, `PacienteController.php`
   307e23a2…, `RadiografiaController.php` 0e561e88…, `Salud360Controller.php` d3846c4d…, `Salud360Cors.php` d9c67eca…,
   `HistoriaReglas.php` 811d7bb7…, `config/salud360.php` 508c6250…, `routes/api.php` 2ba3e34d…. Y `MedicoController.php`
   de producción = `main` de A (b2a9ad34…). Si alguno difiere, parar: producción cambió y hay que sincronizar antes (Q1).
   `main` y `origin/main` de A siguen divergiendo y `main` versiona dos PNG en `public/radiografias/` que no están en la
   tabla local: resolverlo aparte (no se suben).
1. **Tabla `salud360_envios` por SQL manual** (aprobada en la spec, RNF-5; cambio del 2026-12-01: sin `artisan migrate`).
   Sacar el `CREATE TABLE` de la base local (`SHOW CREATE TABLE salud360_envios`, el que dejó la migración de T3) y
   correrlo en producción (phpMyAdmin); después `INSERT INTO migrations (migration, batch)` con
   `2026_11_22_000000_create_salud360_envios_table` y el siguiente `batch`, para que un `migrate` futuro no la intente de
   nuevo. Verificar con `SHOW CREATE TABLE` (único `(user_id, clave)`, índice por `paciente_id`). Rollback: `DROP TABLE
   salud360_envios` y borrar esa fila de `migrations` (solo con la tabla vacía).
2. **Archivos de la API de escritura** (`git diff --name-status 283b115 salud360-api`, sin la migración ya subida), por FTP:
   - Código (se suben):
     - `M app/Exceptions/Handler.php` (413 `archivo_muy_grande` solo en `api/salud360/*`)
     - `M app/Http/Controllers/Api/Salud360/AuthController.php`
     - `A app/Http/Controllers/Api/Salud360/EscrituraController.php`
     - `M app/Http/Controllers/Api/Salud360/PacienteController.php`
     - `M app/Http/Controllers/Api/Salud360/RadiografiaController.php`
     - `M app/Http/Controllers/Api/Salud360/Salud360Controller.php`
     - `M app/Http/Middleware/Salud360Cors.php`
     - `A app/Services/Salud360/EnviosService.php`
     - `A app/Services/Salud360/FichaPacienteService.php` (T23b, ficha del paciente nuevo)
     - `A app/Services/Salud360/Reglas/EnviosReglas.php`
     - `A app/Services/Salud360/Reglas/EscrituraReglas.php`
     - `A app/Services/Salud360/Reglas/FichaPacienteReglas.php` (T23b)
     - `M app/Services/Salud360/Reglas/HistoriaReglas.php`
     - `A app/Services/Salud360/Reglas/MontosReglas.php`
     - `A app/Services/Salud360/Reglas/RadiografiaSubidaReglas.php`
     - `A app/Services/Salud360/Reglas/SaldosReglas.php`
     - `M config/salud360.php`
     - `M routes/api.php`
   - Ficha del paciente nuevo (T23b, cambio del 2026-11-30): `A app/Services/Salud360/FichaPacienteService.php`,
     `A app/Services/Salud360/Reglas/FichaPacienteReglas.php`; `EscrituraController.php` y `routes/api.php` ya están en la
     lista (subir la versión con T23b). Test `Salud360FichaPacienteReglasTest.php`: no se sube. Antes, `SHOW CREATE TABLE
     pacientes` y `medico_pacientes` en producción: tienen que coincidir con la local (si no, parar). Los MD5 de este paso
     se toman del último commit de `salud360-api` después de T23b.
   - Migración: `A database/migrations/2026_11_22_000000_create_salud360_envios_table.php` (se sube para que quede igual a
     git; la tabla ya la creó el paso 1).
   - Después de subir: `php artisan route:clear` y `php artisan config:cache` (rutas y configuración nuevas; si producción
     usaba `route:cache`, `route:cache` en lugar de `route:clear`). Verificar que `SALUD360_TOBB_URL` sigue en el `.env`; el
     `.env` **no** se toca (RF-3: sin `SALUD360_SECCIONES_ESCRITURA`). Desde la app de un médico de prueba, `auth/perfil`
     trae las cinco secciones (RF-3b). Rollback de los pasos 2 y 3: volver a subir los archivos bajados en el paso 0 y
     repetir `route:clear` + `config:cache`; la app nueva deja lo cargado «En espera» (RF-35) sin perderlo.
   - Tests (no se suben a producción; quedan en git): `A tests/Unit/Salud360AlertaOdontogramaReglasTest.php`,
     `Salud360EnviosReglasTest.php`, `Salud360EscrituraReglasTest.php`, `Salud360FichaPacienteReglasTest.php`, `Salud360MontosReglasTest.php`,
     `Salud360PlanReglasTest.php`, `Salud360RadiografiaSubidaReglasTest.php`, `Salud360SaldosReglasTest.php`,
     `Salud360TrabajoReglasTest.php`.
   - Documentación (opcional en producción): `M md/API_SALUD360_ODONTOLOGIA.md`.
   Comparar el MD5 de cada archivo subido con el de `salud360-api`.
3. **Web (B): `app/Http/Controllers/MedicoController.php` de la rama `saldos-por-fecha`** (commit `eb67a7f`, MD5
   fd6a49f0…), solo si el paso 0 dio que el de producción es igual a `main` de A. Su test `tests/Unit/SaldosPorFechaWebTest.php`
   no se sube. Desde este paso la web guarda los saldos por fecha e id al agregar, editar o borrar un trabajo realizado y
   Deudores toma la última fila por fecha e id. Rollback: el `MedicoController.php` bajado en el paso 0.
4. **Límites de subida en producción (Q2), antes de usar radiografías**, con aprobación: un `phpinfo` temporal (o `php -i`
   por SSH) para `upload_max_filesize`, `post_max_size` (≥ 50 MB con margen para el formulario), `memory_limit`,
   `max_execution_time`, `max_input_time`, `max_file_uploads`; borrar el archivo temporal. Si no deja 50 MB, **pedírselo al
   hosting** (no se baja el tope de ZIP/RAR); hasta entonces, un archivo más grande que el límite queda «No se pudo enviar: el
   servidor no acepta archivos de ese tamaño» (no hay candado que apagar).
5. **App** (después de los pasos 1 a 3: si sale antes, lo cargado queda «En espera» hasta que el servidor esté, RF-35).
   Agregar la línea release de odontología en `gradle.properties`: `salud360.entorno.release.hc.odontologia=<URL de la API
   de odontología de producción>` (hoy solo existe la de `dev`; sin ella la app release sigue como la 101). `./gradlew
   releaseWeb` y probar el build; publicar web (push a `main` = publicar, con confirmación), Android e iOS. Sin lista de
   secciones que tocar (T23f).
6. **Prueba en producción** con un médico y un paciente **de prueba** (DNI inventado), todas las secciones: cargar algo en
   cada una y mirar `salud360_envios`; un paciente creado en la app → «Nueva consulta» crea su ficha en la cartera del médico
   de prueba y la consulta; mirar `pacientes`, `medico_pacientes` y `salud360_envios` (tipo `ficha`) y que `medico_infos` no
   cambió; después darlo de baja como indique el usuario.
7. **Pendientes conocidos:** la regla de saldos queda duplicada en `MedicoController` (`saldos-por-fecha`) y en
   `SaldosReglas` (`salud360-api`): unificar al juntar las ramas. Las cabeceras de consulta `dirty` que dejó la 101 en los
   dispositivos siguen ocultas y no se envían (RF-50, RNF-6).
