# Plan — Spec 102: HC de odontología, lectura desde la web

Estado: aprobado por el usuario (2026-11-20), con Q1 a Q4 resueltas (sección 9)
Spec: [spec.md](spec.md), aprobada el 2026-11-20 (68 RF). Rama de la app: `hc_odontologia`.

## 1. Resumen

Tres frentes, en este orden de despliegue (todo primero en las copias locales; producción con aprobación aparte):

1. **Turnos** (Laravel `TurnosOnlineBB`): `odontologia` en el catálogo de historias clínicas. Un cambio de una línea con
   su test.
2. **Odontología** (Laravel de odontología, = producción): API `api/salud360/...` de **solo lectura** (más las licencias
   del administrador), copiando el patrón de pediatría (`TobbAuthService`, `Salud360Api`, `Salud360Cors`,
   `config/salud360.php`), **sin migraciones y sin tablas nuevas**: la caché de sesiones va al caché de Laravel.
3. **App**: un backend de odontología **de solo lectura** registrado en `HcBackends` (así lo toman la licencia del
   ingreso, el candado de envío y la lista de consultas), la lectura guardada en las tablas genéricas con ids propios
   `odw-…` y `dirty = 0`, **sin migración local**; las cinco secciones de la 101 en solo lectura mostrando solo lo de
   la web; «Nueva consulta» como vista de solo lectura; y el panel de licencias con odontología, en memoria.

Hallazgos del código que pesan en las decisiones:
- Las copias locales (Q1 y Q2 resueltas): `TurnosOnlineBB/TurnosImage` **es un repo git** (`origin` =
  `github.com/rodri89/turnosonlinebb`, rama `main`): el cambio va en la rama `salud360-odontologia`, sin push. Hay dos
  copias del Laravel de odontología:
  - **A** = `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`: repo git (`origin` =
    `rodri89/hc_odontologia`, `main`, un solo commit «Initial commit»). **Acá se hace la API**, en una rama nueva
    `salud360-api`, con commits locales y **sin push**. Es más vieja que producción.
  - **B** = `/Applications/MAMP/htdocs/Odontologia/Odontologia`: sin git, **= producción**. Sigue siendo la referencia
    del comportamiento (spec 102). No se toca.
- El catálogo de turnos (`HistoriaClinicaService::CATALOGO`) filtra lo que se guarda: si el administrador guarda las HC
  de un médico desde la app, **hoy se le borra `odontologia`** (no está en el catálogo). Por eso turnos va primero.
- La tabla local `licencia` tiene **una fila por médico** (es la copia de pediatría). Si odontología escribiera ahí,
  pisaría la copia de pediatría. Por eso el panel guarda las licencias de odontología **solo en memoria** (D5).
- `paciente_extra` sí pasa por `SyncEngine`, pero solo las filas `dirty`; el vínculo y los pacientes de la cartera se
  escriben con `dirty = 0` (como ya hace `PacientesHcRepository`), así que no salen (RF-29b).
- `esIdDeLaWeb` (`hcc-…`) es solo de la HC general: odontología usa su propio prefijo `odw-` y el criterio de backend
  de solo lectura de `Consulta.esSoloLecturaWeb` (tiene `remoto_id` y el backend es de solo lectura).
- El Laravel de odontología es 5.8 con PHP 7.2 y phpunit 7.5 (como pediatría y turnos): los tests del servidor son de
  `tests/Unit` sobre clases de reglas puras, como `Salud360HistoriasClinicasReglasTest` de turnos.

## 2. Servidor de turnos (fuera de este repo)

| Archivo (TurnosOnlineBB/TurnosImage) | Cambio | RF |
|---|---|---|
| `app/Services/Salud360/HistoriaClinicaService.php` | `'odontologia' => 'Odontología'` al final de `CATALOGO` | Dependencia de la spec (catálogo) |
| `tests/Unit/Salud360HistoriasClinicasReglasTest.php` | Un caso: `odontologia` es válido y se conserva al guardar | ídem |

Commit local en la rama `salud360-odontologia` del repo de turnos, **sin push** (Q2); se une a `main` con la
aprobación de producción. Producción: subir ese archivo por FTP y `config:cache` si corresponde, con aprobación aparte.

## 3. Servidor de odontología (fuera de este repo)

Dónde se trabaja (Q1): la copia **A**, `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`
(Laravel 5.8, PHP 7.2), rama `salud360-api` del repo `rodri89/hc_odontologia`, commits locales sin push. Su entrada
pública es `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/public/index.php` (carga `../odontologia`);
URL local `http://{host}:8888/HCPediatria/public_html/odontologia/public/index.php` (Apache de MAMP en 8888),
**verificada en T2** (2026-11-20: la web responde 200 y la API queda en `<URL>/api/salud360/...`). Base local: `hc_odontologia` en el MySQL de MAMP (`127.0.0.1:8889`). El `.env` de A hoy apunta
a otra base y otro puerto: se cambia **solo el `.env` local** (está en `.gitignore` de A, verificado; no se versiona).
El `APP_URL` de A no coincide con la URL local: afecta las URLs de imágenes que arma el controlador web, **no** a la API
(la API devuelve los archivos por su propio endpoint). Tests: `php vendor/phpunit/phpunit/phpunit --testsuite Unit`
(en A está `vendor/phpunit`, pero no `vendor/bin/phpunit`).

**Regla y riesgo (A es más vieja que producción).** A A le faltan, respecto de B (= producción): en `MedicoController`,
`actualizarTrabajoPlanTratamiento`, `actualizarPlanTratamientoPago`, `deudores`, `listarDeudores` y ZIP/RAR en
`guardarRadiografia`; en `routes/web.php`, esas rutas y `paciente_desactivar`; `desactivarPaciente` en
`PacienteController`; `deudores.blade.php`; y las 5 migraciones de 2025-10 (colores y cruz del odontograma a números,
`alerta_medica`, `saldo` en `plan_tratamiento_pagos`, `radiografias`). Los modelos `AlertaMedica` y `Radiografia` sí
están. Decisión del usuario: **se trabaja sobre A tal como está, sin copiar B**. Por eso:
- la API vive solo en **archivos nuevos** (servicios, middleware, controladores y rutas `api/salud360`) más el registro
  de los middleware en `Kernel.php`, y **no depende del código web de A que falta**;
- lee el **esquema real** de la base `hc_odontologia` (que ya tiene esas tablas y columnas), no las migraciones de A, y
  no corre `migrate`;
- el comportamiento de referencia sigue siendo **B/producción** (spec 102): ante una diferencia entre A y B, manda B;
- **pendiente de producción** (decisión del usuario, más adelante): sincronizar el repo con el código de producción
  antes de desplegar la API, para no subir el código web viejo de A.

### Archivos nuevos

| Archivo | Responsabilidad | RF |
|---|---|---|
| `config/salud360.php` | URL de turnos, espera, minutos de caché (10), horas de gracia (24), `hc_codigo = odontologia`, límite por médico | RF-1, RF-13, RF-14 |
| `app/Services/Salud360/TobbAuthService.php` | Copia de pediatría adaptada: token por `Authorization: Bearer` o `X-Salud360-Token`; valida con `GET {tobb}/api/salud360/auth/perfil`; **caché en `Cache` de Laravel** (archivo) y no en una tabla; HC habilitada; médico por `users.medico_id_tobb` (0 no vincula, repetido → rechazo); administrador de Salud 360 reconocido por el perfil de turnos | RF-1 a RF-4b, RF-14, RF-38 |
| `app/Services/Salud360/Reglas/*.php` (puras, sin base) | `VinculoMedicoReglas` (0, uno, varios), `LicenciaReglas` (primera fila, vencida con hoy de Argentina, inactiva, por vencer), `DniReglas` (normalizar y comparar), `OdontogramaReglas` (pasa el JSON tal cual, solo valida que sea objeto), `ConsultasReglas` (tipo 5, `activo` 1/2, fecha de creación en Argentina) | RF-4, RF-4b, RF-30b, RF-22, RF-41 |
| `app/Http/Middleware/Salud360Api.php` | Autenticación (alias `salud360`), códigos `sin_token`, `token`, `hc_no_habilitada`, `medico_no_vinculado`, `medico_duplicado`, `licencia_vencida` (con `licencia` o `null`), `sin_permiso`, `tobb_caido` | RF-2 a RF-6 |
| `app/Http/Middleware/Salud360Cors.php` | CORS y preflight para la app web | RNF-1 |
| `app/Http/Controllers/Api/Salud360/AuthController.php` | `GET auth/perfil` (usuario, rol, licencia con `vence`, `aviso_desde`, `por_vencer`); `POST auth/salir` (olvida la sesión en caché) | RF-8, RF-30, RF-33 |
| `app/Http/Controllers/Api/Salud360/PacienteController.php` | `GET pacientes?desde&limite[&dni]` (cartera paginada, filtro por DNI) y `GET pacientes/{id}/historia` (cinco secciones + consultas listadas, un pedido) | RF-6, RF-9, RF-10, RF-12, RF-22 |
| `app/Http/Controllers/Api/Salud360/RadiografiaController.php` | `GET radiografias/{id}/archivo` (bytes con su tipo, solo de la cartera) | RF-11 |
| `app/Http/Controllers/Api/Salud360/LicenciaController.php` | `GET licencias` y `PUT licencias/{medicoIdTobb}` (solo administrador): edita la fila de `LicenciaReglas` o crea una si no hay; nunca una segunda; informa la cantidad de filas | RF-35 a RF-38 |
| `routes/api.php` | Grupo `api/salud360` con `salud360` y un `throttle` con clave por médico (300 pedidos por minuto, D9) | RF-13 |
| `app/Http/Kernel.php` | Registrar los dos middleware (CORS global) | — |
| `tests/Unit/Salud360*ReglasTest.php` | Un test por clase de reglas | ver §7 |
| `md/API_SALUD360_ODONTOLOGIA.md` | Documentación (endpoints, códigos, mapeo de tablas, qué escribe y qué no) | — |

Mapeo de lectura (`pacientes/{id}/historia`): `alerta_medica` (una por paciente), `odontogramas` (una por paciente:
`cuadrados`, `circulos`, `tiempo_estimado`, `plan_tratamiento`), `plan_tratamiento` (orden de la web: fecha desc, id),
`plan_tratamiento_pagos` (fecha asc, id; `debe`, `haber`, `saldo` como texto con dos decimales para no perder
precisión), `radiografias` (sin bytes; `es_imagen` por extensión), `consultas` (`medico_id` = usuario, `tipo_consulta`
5, `activo` 1 o 2; `created_at` convertido a hora de Argentina). La API **no toca** `medico_infos` ni ninguna tabla
clínica (RF-7); la única escritura es `medico_licencias` (marcar inactiva una vencida, como la web, y lo que guarda el
administrador).

Producción (**con aprobación aparte**): primero sincronizar el repo con el código de producción (B) y llevar la rama
`salud360-api` encima; después subir los archivos nuevos y los modificados por FTP, `php artisan config:cache`,
`APP_DEBUG=false` y verificar `auth/perfil` sin token (401). Sin `migrate`.

## 4. App (este repo)

### `core/data` — lógica pura (commonMain, con «hoy» como parámetro)

Archivos nuevos en `core/data/src/commonMain/kotlin/com/salud360/core/data/odontologia/`:

| Archivo | Responsabilidad | RF |
|---|---|---|
| `LecturaOdontologia.kt` | Prefijo `odw-` e ids estables (`odw-c<id>`, `odw-p<id>`, `odw-t<id>`, `odw-r<id>`, `odw-alerta-<ficha>`, `odw-odontograma-<ficha>`); `esDeLaWebOdontologia(id)`; `LECTURA_ACTIVA = true` (RF-50: vale hasta la escritura); `visibleEnLectura(id)` (solo `odw-`, RF-52/RF-53); estado de la consulta (`activo` 2 → «En curso»/abierta, 1 → cerrada) y fecha | RF-41, RF-50, RF-52, RF-53, RF-55 |
| `MontosOdontologia.kt` | Montos de la web a **centavos** exactos (`"1500.50"` → 150050, negativos con signo); saldo con la regla de la 101 sobre centavos; formato `«1500,00»` / `«-250,50»` | RF-44, RF-44b |
| `OdontogramaWeb.kt` | Del JSON de la web al modelo de la 101: formato actual (0/1/2; centro con color y cruz) y viejos (`true` = azul, `false` = blanco; cruz `'true'` = roja, `'negra'` = negra, otro = sin cruz); lo demás en blanco | RF-43 |
| `VinculoOdontologia.kt` | DNI válido (regla de la 002), comparar como número, decidir el vínculo (una ficha / ninguna / varias, con sus textos), emparejar la cartera con los pacientes de la app (RF-27) y cuándo se descarta un vínculo (RF-29c) | RF-22 a RF-29c |
| `MotivosOdontologia.kt` | Textos de los motivos (RF-23 a RF-25, RF-29c, RF-60, RF-47 a RF-47c) a partir del código del error | RF-60 |

### `core/data` — red y datos

| Archivo | Cambio | RF |
|---|---|---|
| `network/hc/OdontologiaDtos.kt` (nuevo) | DTOs de `auth/perfil`, `pacientes`, `historia`, `licencias` | RF-8 a RF-12 |
| `network/hc/OdontologiaApi.kt` (nuevo) | Cliente sobre `HcApiClient`: perfil, cartera paginada, buscar por DNI, historia, archivo, licencias (leer/guardar), salir | RF-8 a RF-11, RF-35, RF-36 |
| `repos/OdontologiaBackend.kt` (nuevo) | `HcBackend` con `soloLectura = true`, `envioPropio = false`, `administraLicencia = false` (D5) y `Refrescable` (para «Actualizar»): `licenciaDelServidor()` y `avisoDeLicencia()` por `auth/perfil`; `traerPacientes` (cartera, RF-27); `traerConsultas` = vínculo (RF-22) + `historia` (un pedido) guardada con `dirty = 0` sin pisar con vacíos y marcando «Ya no figura en la web» (RF-57, RF-58, con `MarcasDeLaWeb`); `traerConsulta` no pide nada (el contenido es del paciente y ya llegó, RF-61); `bajarArchivo` por `radiografias/{id}/archivo`; los métodos de envío lanzan «no envía» como el backend de solo lectura de clínica | RF-10, RF-21, RF-22, RF-27 a RF-30, RF-40, RF-45, RF-46, RF-55 a RF-59, RF-61, RF-64 |
| `repos/PacientesHcRepository.kt` (compartido, aditivo) | Una estrategia de cartera por HC: la de siempre y `PorDni` para odontología (usa `VinculoOdontologia`); el vínculo sigue en `paciente_extra` con `dirty = 0` | RF-27, RF-29, RF-29b |
| `repos/OdontologiaRepository.kt` (de la 101) | Lee solo lo `visibleEnLectura` mientras `LECTURA_ACTIVA` (lo del dispositivo queda en la base, oculto); el trabajo realizado de la web con centavos; radiografías de la web sin `ruta_local` (se bajan al mostrarlas y se guardan con `ArchivoStore`; sin espacio → aviso y se vuelve a pedir); **ninguna escritura** mientras `LECTURA_ACTIVA` | RF-44, RF-45, RF-47b, RF-50 a RF-53 |
| `repos/AdminRepository.kt` (compartido, aditivo) | `licenciasDeOdontologia()` y `guardarLicenciaDeOdontologia(…)`: leen y escriben contra el backend **sin tocar la tabla local** (D5); la lista de pediatría no cambia | RF-35 a RF-37 |
| `hcgeneral/SoloLecturaDeLaWeb.kt` (compartido, aditivo) | `etiquetaDeEstadoEnLectura` acepta `siempreSoloLectura` (por defecto `false`) para que odontología diga «Solo lectura» también en una consulta cerrada | RF-50b |
| `DataModule.kt` (compartido, una entrada por lugar) | `"odontologia" -> OdontologiaBackend(…)` en `HcBackends`; su `PacientesHcApis` con la estrategia `PorDni` | — |
| `build.gradle.kts` de `core/data` (compartido) | Propiedades `salud360.test.hc.odontologia`, `.odontologia.token`, `.odontologia.token.admin`, `.odontologia.dni` | E2E |

### `especialidades/odontologia` y `features/*`

| Archivo | Cambio | RF |
|---|---|---|
| `Odontologia.kt` | `seccionesEditablesEnLectura = false` (vuelve el candado, RF-50b) y el aviso de solo lectura en la definición | RF-50, RF-50b |
| Las cinco secciones y `EstadoOdontologia` | Modo lectura: sin campos de carga, botones, gestos, diálogos ni autoguardado; marcas «Ya no figura en la web»; motivos | RF-42, RF-50, RF-58, RF-60 |
| `TrabajoRealizadoSeccion.kt` | Montos y saldos de la web con dos decimales (`MontosOdontologia`) | RF-44, RF-44b |
| `RadiografiasSeccion.kt` | ZIP/RAR con ícono, descargar y abrir con el visor; web = descarga; avisos de RF-47 a RF-47c | RF-45 a RF-47c |
| `VistaSoloLecturaOdontologia.kt` (nuevo) | La vista de «Nueva consulta»: cabecera «Historia clínica de odontología», fecha de hoy, «Solo lectura», las cinco secciones con un contexto de solo lectura **sin consulta** (no crea ni guarda nada) | RF-54, RF-54b |
| `features/hc/EspecialidadRegistry.kt` (compartido, aditivo) | `EspecialidadContribution.vistaSinConsulta: (@Composable (pacienteId, alVolver) -> Unit)?` (por defecto `null`) | RF-54 |
| `features/hc/HistoriaClinicaScreen.kt` (compartido, aditivo) | Si la contribución trae `vistaSinConsulta`: «Nueva consulta» la abre en lugar de crear una consulta, y la lista oculta las consultas que no son `visibleEnLectura` (RF-53); sin contribución, nada cambia | RF-41, RF-53, RF-54 |
| `features/admin` (`AdminViewModel` y la pestaña de licencias) | Sección «Odontología» con las licencias leídas al abrir (en memoria), aviso «Tiene <n> licencias…», guardar con aviso de éxito o error, médicos sin vínculo con su motivo | RF-35 a RF-37 |

### Entorno

- `gradle.properties`: en T8, solo la línea **dev**
  `salud360.entorno.dev.hc.odontologia=http://{host}:8888/HCPediatria/public_html/odontologia/public/index.php` (la URL
  verificada en T2). La de **release** se agrega **recién en el paso de producción** (Q3): producción es
  `https://odontologia.hclinicadigital.com/`, y la ruta exacta (con `public/index.php` o no, según cómo esté publicado)
  hay que confirmarla allá. Así ninguna compilación release le pega a una API que todavía no existe en producción;
  sin esa línea, el release no registra el backend y odontología queda como en la 101.

### Lo que no se toca

`core/database` (sin migración: se usan `consulta`, `registro_clinico`, `archivo` y `paciente_extra`, con `remoto_id` ya
existente; la última migración de esta rama es `10.sqm` y no se agrega ninguna), `SyncEngine`, `SyncAdapters`,
`HcApiSync` (no le manda nada a un backend de solo lectura), `HcClinicaEnvio`.

## 5. Datos en el dispositivo

- Consultas de la web: `consulta` con id `odw-c<id>`, `remoto_id` = id, especialidad `odontologia`, tipo `consulta`,
  estado `ABIERTA` («En curso») o `CERRADA`, fecha = fecha de creación en Argentina, `dirty = 0`.
- Alerta y odontograma: un `registro_clinico` por paciente (`odw-alerta-<ficha>`, `odw-odontograma-<ficha>`) con los
  mismos campos que la 101 (para reutilizar sus pantallas).
- Plan, trabajo realizado y radiografías: `registro_clinico` (`odw-p…`, `odw-t…`, `odw-r…`) con `remoto_id`; el trabajo
  guarda los montos en centavos en campos propios (`debe_c`, `haber_c`) y el texto que mandó la web; la radiografía,
  un `archivo` con `remoto_id`, sin `ruta_local` hasta que se baja.
- Todo con `dirty = 0`. Lo de la 101 (ids sin `odw-`) queda donde está: no se lee, no se borra (RF-51 a RF-53).
- «Ya no figura en la web»: las marcas de `MarcasDeLaWeb` (por paciente, `paciente_extra` con `dirty = 0`), como la
  HC general. Hoy `MarcasDeLaWeb` usa fijo el código de la HC general: se le agrega el código de la HC como parámetro
  (cambio compartido, aditivo, con el de la HC general por defecto).

## 6. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Backend de odontología **registrado en `HcBackends` con `soloLectura = true`** | Un repositorio aparte: habría que repetir la licencia del ingreso, el candado de `HcApiSync`, `traerConsultas` y «Actualizar» |
| D2 | Ids `odw-…` y `remoto_id` en las tablas genéricas, `dirty = 0`; **sin migración local** | Columna de origen web/dispositivo (migración 11): no hace falta, el prefijo alcanza y es lo que ya hace la HC general |
| D3 | Un pedido `pacientes/{id}/historia` con todo el contenido del paciente | Un pedido por sección o por consulta: más pedidos al hosting y más formas de quedar a medias |
| D4 | Caché de sesiones del servidor en `Cache` de Laravel | Tablas `salud360_*` creadas solas (pediatría): el usuario pidió **sin migraciones** en el servidor |
| D5 | Licencias de odontología en el panel **solo en memoria** (`administraLicencia = false`, métodos aparte) | Guardarlas en la tabla `licencia`: tiene una fila por médico y pisaría la copia de pediatría; agregar la columna de HC sería migración |
| D6 | Vínculo del paciente por DNI con `pacientes?dni=` (filtrado en el servidor) | Bajar toda la cartera para vincular uno: muchos pedidos en carteras grandes |
| D7 | Montos en centavos (`Long`) en la lógica | `Double`: errores de redondeo en el saldo y en «saldo > 0» de Deudores |
| D8 | «Nueva consulta» = vista aparte aportada por la especialidad (`vistaSinConsulta`) | Crear una consulta y borrarla al salir: escribe en la base y deja rastros si la app se cierra en el medio |
| D9 | Límite de pedidos por médico (300/min) en el servidor | 60/min por IP (pediatría): un consultorio con varios dispositivos y una historia con muchas miniaturas lo agota (RF-13) |
| D10 | Lo de la 101 se oculta con `visibleEnLectura` en la lectura | Moverlo o marcarlo: cambiaría filas del dispositivo (RF-51) |

## 7. Tests

Servidor (desde cada carpeta, con el PHP de MAMP): `vendor/bin/phpunit --testsuite Unit` en turnos y
`php vendor/phpunit/phpunit/phpunit --testsuite Unit` en la copia A de odontología.

| Test | RF |
|---|---|
| Turnos: `Salud360HistoriasClinicasReglasTest` (+ odontología) | catálogo |
| Odontología: `Salud360VinculoMedicoReglasTest` | RF-4, RF-4b, RF-20 |
| `Salud360LicenciaReglasTest` (varias filas, vencida/inactiva/por vencer con fecha de Argentina) | RF-5, RF-30b, RF-33 |
| `Salud360DniReglasTest` | RF-22 a RF-25 |
| `Salud360ConsultasReglasTest` (tipo 5, activo 1/2, fecha de Argentina) | RF-41 |
| Pruebas por HTTP contra la copia local (curl, documentadas en el md): cada código de error, cartera, historia, archivo, licencias; conteos y `CHECKSUM TABLE` de las tablas clínicas, `pacientes`, `medico_pacientes` y `medico_infos` antes y después | RF-1 a RF-14, RF-7 |

App (`./gradlew :core:data:jvmTest`, `:especialidades:odontologia:jvmTest`):

| Test | RF |
|---|---|
| `LecturaOdontologiaTest`, `MontosOdontologiaTest`, `OdontogramaWebTest`, `VinculoOdontologiaTest` (commonTest) | RF-22 a RF-29c, RF-41, RF-43, RF-44, RF-44b, RF-52, RF-53, RF-55 |
| `OdontologiaApiTest` (jvmTest, servidor falso `HttpServer` como los de clínica) | RF-8 a RF-12, códigos de error |
| `OdontologiaBackendTest` (jvmTest, servidor falso + base en memoria) | RF-21, RF-27 a RF-29c, RF-40, RF-55 a RF-59, RF-61 |
| `AuthRepository…` (caso odontología en la combinación de licencias) | RF-30, RF-31, RF-32 |
| `AdminRepositoryLicenciasTest` (+ odontología en memoria, no toca `licencia`) | RF-35 a RF-37 |
| `OdontologiaSinEnvioTest` (+ backend registrado: nada sale, nada `dirty`) y `HcBackendsSoloLecturaTest` (decisión del nuevo backend) | RF-29b, RF-64 |
| `OdontologiaRepositoryTest` (+ lo de la 101 oculto y sin cambios) | RF-51 a RF-53 |
| Módulo: `OdontologiaDefinicionTest`, tests de estado de cada sección en lectura, `VistaSoloLecturaTest` | RF-50, RF-50b, RF-54 |
| `HcOdontologiaE2ETest` (jvmTest, se saltea sin `salud360.test.hc.odontologia`): cartera, vínculo por DNI, historia, archivo, perfil y licencias contra la copia local | RF-1 a RF-14, RF-22, RF-35, RF-36 |

A mano (`./gradlew devWeb` y un teléfono): RF-2, RF-26, RF-28, RF-41b, RF-42, RF-45 a RF-47c, RF-50b, RF-54, RF-54b,
RF-60, RF-61, RNF-1, RNF-2; lista en T21.

## 8. Orden de despliegue (local primero)

1. Turnos local (T1) → probar que el administrador habilita `odontologia` y no se borra al guardar.
2. Odontología local (T2 a T7) → pruebas por HTTP y conteos.
3. App contra las dos copias locales (T8 a T19) → E2E (T20) → prueba manual (T21).
4. **Producción, con aprobación aparte y en este orden:** turnos (unir `salud360-odontologia` a `main` y subir el
   catálogo) → odontología (sincronizar el repo con producción, B; subir la API; `config:cache`; `APP_DEBUG=false`) →
   confirmar la ruta exacta de la API en `https://odontologia.hclinicadigital.com/` y agregar
   `salud360.entorno.release.hc.odontologia` → publicar la app (push a `main`).

### 8.1 Pasos de producción (T22: escritos, **no ejecutados**; cada uno con aprobación del usuario)

Requisito previo: T21 (prueba manual del usuario) pasada.

1. **Turnos** (`rodri89/turnosonlinebb`): unir la rama `salud360-odontologia` a `main` (commit `4fdfa71`: `odontologia` en
   el catálogo de historias clínicas, con su test) y desplegar como siempre. Sin migraciones. Verificar en producción que el
   administrador habilita `odontologia` a un médico y que no se borra al volver a guardar sus HC.
2. **Odontología, sincronizar antes de subir**: la copia A (`salud360-api`, sin push) es **más vieja** que producción (B).
   Traer el código de producción a una rama de A (o a B) y rebasar/unir `salud360-api` encima, resolviendo conflictos;
   correr los tests Unit (`php7.4 vendor/phpunit/phpunit/phpunit --testsuite Unit`) sobre el resultado.
3. **Odontología, subir la API**: desplegar ese resultado en `https://odontologia.hclinicadigital.com/` con: `.env` con
   `SALUD360_TOBB_URL` de turnos de producción (por defecto ya es producción; no dejar la local), `APP_DEBUG=false`, y
   `php artisan config:cache` (y `route:cache` si se usa allá). **Sin `migrate`**: la API no crea ni cambia tablas (D2).
4. **Confirmar la ruta exacta**: con un token de prueba de producción, `GET <base>/api/salud360/auth/perfil` responde
   JSON de la API (401 `sin_token` sin token). Anotar la base exacta (con o sin `/public/index.php`).
5. **Recién ahí**, en la app: `salud360.entorno.release.hc.odontologia=<base confirmada>` en `gradle.properties` (la de dev
   ya existe) y compilar `./gradlew releaseWeb` / `releaseAndroid` para revisar que arma el backend de odontología.
6. **Publicar la app**: unir `hc_odontologia` a `main` y push (publica la web por GitHub Actions); Android/iOS por sus
   tiendas.

Riesgos anotados:
- ~~Token falso o vencido sin límite~~ **resuelto (T7b, 2026-11-21, decisión del usuario):** `salud360.ip`
  (`Salud360LimiteIp`, antes de `salud360`) acepta 30 pedidos por minuto por IP (`SALUD360_LIMITE_IP_POR_MINUTO`) de los
  que vienen sin token o con un token sin sesión vigente en caché; pasado el límite, `429 demasiados_pedidos` con
  `Retry-After` y CORS sin consultar a turnos. Un token ya validado no cuenta (sigue el de 300/min por médico); `auth/salir`
  también queda bajo el límite. En producción: si el hosting está detrás de un proxy, configurar `TrustProxies` para que
  `$request->ip()` sea la del cliente (si no, todos comparten el contador de 30).
- **La línea dev de `gradle.properties`** (`salud360.entorno.dev.hc.odontologia`) ya hace que **en dev** odontología sea de
  solo lectura desde la web (la 101 queda oculta en ese entorno). Sin la línea release, release sigue con la 101 editable;
  con ella, release pasa a solo lectura: es el cambio visible para los médicos.
- La web de odontología escribe `updated_at` en UTC al guardar una licencia desde el panel (igual que el panel web).
- La rama de A tiene `bootstrap/cache/config.php` de producción movido fuera (ver memoria): no copiarlo de vuelta.

### 8.2 Cómo quedó implementado (desvíos aprobados respecto de la sección 4)

- Consultas de la 101 ocultas por backend: `HcBackend.consultaVisible` (por defecto `true`; odontología =
  `visibleEnLectura`), filtrado en `HcRepository.observarConsultas`/`observarConsultasTodas`; `consultaVisible` público
  también impide abrirlas por id (`ConsultaScreen`, texto `TEXTO_CONSULTA_OCULTA`) (T14, T17).
- `seccionesEditablesEnLectura` sigue en `true` (la 101 sin URL conserva C1); la lectura total la marca
  `EspecialidadDefinition.avisoSoloLecturaConLaWeb` cuando la HC se lee de la web (T15).
- Licencia: `HcBackend.licenciaSinCopiaLocal` (odontología `true`) y la regla D25 solo con odontología en
  `AuthRepository.decidirLicencia` (T12). Panel: `AdminRepository.licenciasDeOdontologia`/`guardarLicenciaDeOdontologia` y
  `PanelLicenciasOdontologia` (core, en memoria) en `features/admin` (T13, T19).
- Radiografías: `OdontologiaRepository.archivoDeRadiografia` (baja y guarda con `ArchivoStore`); abrir ZIP/RAR con
  `rememberAbrirArchivo` propio del módulo (Android `FileProvider`, iOS `UIDocumentInteractionController`, web descarga) (T16).
- «Nueva consulta»: `EspecialidadContribution.vistaSinConsulta` / `EspecialidadRegistry.vistaSinConsulta`, solo cuando
  `nuevaConsultaAbreVista` (vista + lectura de la web + `avisoSoloLecturaConLaWeb`); las secciones reciben un
  `EntornoDeSeccion` en vez de depender de `ConsultaViewModel` (T17).
- Lista y motivos: `listaDeConsultasDeOdontologia` y `motivoDeOdontologia` (`HcBackend.motivoDeLaLectura`, cartera con
  `motivoDeLaCartera`); la pantalla elige por `soloLecturaConLaWeb` (T18).
- Cartera por DNI: `PacientesHcApi.buscarPorDni` y la estrategia `EstrategiaCartera.POR_DNI` en `PacientesHcRepository`.
- E2E: `HcOdontologiaE2ETest` (T20), solo contra las copias locales; pasos en `memoria/odontologia.md`.

## 9. Preguntas resueltas (usuario, 2026-11-20)

- Q1. El servidor de odontología se trabaja en la copia **A**
  (`/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`, repo `rodri89/hc_odontologia`), rama
  nueva `salud360-api`, commits locales **sin push**, **tal como está** (sin copiar B). La sincronización con el código
  de producción queda para después, antes de desplegar (sección 3: regla, riesgo y pendiente).
- Q2. Turnos: rama `salud360-odontologia` del repo `rodri89/turnosonlinebb`, sin push; se une a `main` con la aprobación
  de producción.
- Q3. Producción de odontología: `https://odontologia.hclinicadigital.com/`. La línea
  `salud360.entorno.release.hc.odontologia` se agrega recién en el paso de producción, con la ruta exacta a confirmar
  allá; la línea dev, en T8.
- Q4. Límite de 300 pedidos por minuto por médico (D9): aprobado.
- Migraciones locales: **no hacen falta** (D2). Dependencias nuevas: ninguna.
