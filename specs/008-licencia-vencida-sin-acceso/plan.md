# Plan — Spec 008: Licencia vencida, sin acceso en las webs ni en la app

Estado: aprobado (2026-12-05); en dos tandas (decisión del usuario): la primera, T1 a T14, ahora y todo seguido; la
segunda, T15 a T25, cuando el usuario pase el código de producción de pediatría y clínica
Spec: [spec.md](spec.md), aprobada el 2026-12-05 (30 RF; RF-15 confirmado por el usuario: inactiva bloquea siempre, también
en la regla de lectura de las API). App: rama `hc_odontologia`.

## 1. Resumen y decisiones clave

- **Tres webs, el mismo cambio** (RF-1 a RF-17): una **regla pura de licencia** nueva por web (`LicenciaWebReglas`: fila
  de menor id, sin fila = vencida, inactiva = vencida siempre, «por vencer», hoy en Argentina con zona explícita), usada por
  el ingreso y por el middleware del médico, que pasa a revisar **cada pedido** y cerrar la sesión; la página «licencia
  expirada» sin sesión; un manejo global del `403`/`401` en la plantilla del médico; las cuatro rutas de licencia con un
  middleware nuevo **por clase** (sin tocar `Kernel.php` ni el grupo `usuarioAdmin`, donde vive `Auth::routes()`); y
  `updateExpLicencia` que reactiva con fecha futura.
- **API Salud 360** (RF-15, RF-30): `LicenciaReglas` (inactiva = vencida siempre) y la regla del guardado del panel
  (renovar a futuro activa) en las tres.
- **App**: «sin fila = vencida» en la decisión de licencia (RF-28); una **revisión de licencia** disparada por el `403
  licencia_vencida` de cualquier HC, al volver al frente y cada 30 min en primer plano (RF-20 a RF-24); lo pendiente solo
  con la sesión de su médico en las colas de odontología y pediatría (la de la HC general ya lo hace) (RF-29). **Sin
  migración local** y **sin dependencias nuevas** (`lifecycle-runtime-compose` ya está en el catálogo).
- **Orden**: odontología (web y API) y la app primero; **pediatría y clínica quedan BLOQUEADAS** hasta que el usuario pase el
  código de producción de cada una (E5, E6). Se recomienda ejecutar en **dos tandas**: E1 a E4 ahora; E5 a E7 al llegar el
  código.

## 2. Lo que hay hoy (leído)

- Las tres webs comparten el esquema y el código de licencia: `LoginController::redirectPath` (`'1'` admin, `'2'` médico,
  `'3'` secretaria) y `validarLicencia($user_id)` (`users` JOIN `medico_licencias` `->first()` sin orden,
  `date_default_timezone_set('America/Argentina/Buenos_Aires')`, «por vencer» antes que `activo`, sin fila → `$medico`
  nulo → 500), lo mismo en `RedirectIfAuthenticated`. `App\Http\Middleware\usuarioMedico` solo mira `usuario_tipo != 2` y
  hace `logout`. `usuarioAdmin` y `usuarioSecretaria` vacíos. `routes/web.php`: `licencia_expirada` y
  `aviso_licencia_expirada` fuera de grupos; `Auth::routes()` y las cuatro rutas de licencia
  (`update_exp_licencia`, `update_aviso_licencia`, `update_importe`, `update_activo` → `AdminController`, `MedicoLicencia::find`)
  dentro de `usuarioAdmin`. `auth/licencia_expirada.blade.php` usa `Auth::user()->id/name/foto` y `modal.modal_licencia`.
- **Odontología A** (`/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`): `main` = producción B
  sincronizada (104, T1); `salud360-api` (API de la 102/103/104, con `LicenciaReglas`, `LicenciaAdminReglas`,
  `Salud360Api`, `routes/api.php`, `Handler.php`) y `saldos-por-fecha` (`MedicoController.php`) encima de `main`.
  `LicenciaReglas::decidir` ya usa menor id y `hoyEnArgentina()` con `DateTimeZone` explícita (sin tocar la global), y mira
  «por vencer» antes que `activo`.
- **Pediatría** (`/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`, repo `rodri89/hc_pediatria`) y
  **clínica** (`/Applications/MAMP/htdocs/HClinica/HClinica`, repo `rodri89/hclinica`): las copias locales tienen el mismo
  `LoginController`/`AdminController`; **no se encontró en ellas dónde la API Salud 360 decide la licencia** (la app sí la
  recibe de producción: 004 y 005), lo que confirma que lo local está atrasado: se trabaja recién con el código de
  producción. La copia sin git `HCPediatria/public_html/clinica/HClinica` no se usa.
- **App**: `AuthRepository.decidirLicencia` (memoria de 60 s; D25 en la línea «`sinCopia.all { == Vencida }`»),
  `LicenciaDelServidor.kt` (`licenciaBloqueadaSegun`: `SinLicencia -> false`; `combinarEstadosDeLicencia`),
  `refrescarPerfil()` cierra la sesión si queda bloqueada; `HcApiClient.interpretar` arma `TobbException(status, codigo)`.
  Colas: `HcClinicaEnvio` ya envía solo lo del médico de la sesión (`medicoDeLaSesion`, 005 RF-50); `OdontologiaEnvio` y
  `HcApiSync` (pediatría) no miran el médico. `EnvioOdontologia` (JSON en `paciente_extra`) no guarda el médico; su
  `consultaId` sí lleva a una consulta local con `medicoId`.

## 3. Webs (fuera de este repo) — mismo diseño en las tres

| Archivo | Cambio | RF |
|---|---|---|
| `app/Services/Licencia/LicenciaWebReglas.php` (nuevo, puro, PHP 7.2) | `hoyEnArgentina($ts)` con `DateTimeZone` (nunca `date_default_timezone_set`); `decidir(filas, hoy)`: menor id; sin fila → `vencida` (`sin_fila`); `activo` = 0 → `vencida` **antes** que «por vencer»; vence < hoy → `vencida` + `marcar_inactiva`; aviso ≤ hoy ≤ vence → `por_vencer`; si no, `vigente`. En odontología es la misma tabla de casos que `LicenciaReglas` de la API (T7) | RF-6, RF-14, RF-15, RF-16 |
| `app/Services/Licencia/LicenciaDelMedico.php` (nuevo) | Lee las filas del médico (`orderBy('id')`), decide con la regla y escribe `activo = 0` en la fila que manda si corresponde | RF-2, RF-14 |
| `app/Http/Middleware/usuarioMedico.php` | Además de `usuario_tipo == 2`: `LicenciaDelMedico`; si vencida → `Auth::logout()`, `session()->invalidate()`, `regenerateToken()` (olvida el «recordarme») y `redirect('/licencia_expirada')`, o `403 {codigo: licencia_vencida}` si `expectsJson()`/AJAX. Por vencer y vigente pasan | RF-1 a RF-4 |
| `Auth/LoginController.php` (`redirectPath`/`validarLicencia`) y `Middleware/RedirectIfAuthenticated.php` | Usan `LicenciaDelMedico`; vencida (o sin fila) → cierran la sesión antes de ir a `/licencia_expirada`; por vencer → `aviso_licencia_expirada` como hoy; sin `date_default_timezone_set` | RF-5, RF-6, RF-16 |
| `Auth/ResetPasswordController.php` | Después del cambio de contraseña pasa por el mismo `redirectPath` (verificar en T3; si no, ajustarlo) | RF-5 |
| `resources/views/auth/licencia_expirada.blade.php` | Sin `Auth::user()` ni el modal de licencia ni «Cerrar sesión»: texto de siempre + enlace «Iniciar sesión» | RF-7 |
| `resources/views/plantillas/plantilla_medico.blade.php` | Un `$(document).ajaxError` global: `403` con `codigo: licencia_vencida` → `location.href = '/licencia_expirada'`; `401` → `/login`; sin `alert` | RF-3 |
| `app/Http/Middleware/SoloAdministrador.php` (nuevo, **sin alias en `Kernel.php`**) | Sin sesión → `/login` (o `401` JSON); `usuario_tipo != 1` → `403`; se aplica **por clase** solo a las cuatro rutas de licencia en `routes/web.php` (`->middleware(\App\Http\Middleware\SoloAdministrador::class)`); el grupo `usuarioAdmin` y `Auth::routes()` no cambian | RF-11 a RF-13 |
| `app/Http/Controllers/AdminController.php` (`updateExpLicencia`) | Si la fecha nueva es posterior a hoy (Argentina), también `activo = 1` en el mismo guardado | RF-17 |
| `tests/Unit/LicenciaWebReglasTest.php` | Tabla de casos: sin fila, varias filas (menor id), inactiva dentro de la ventana, por vencer, vencida (marca), vigente; hoy a las 23:59/00:00 de Argentina con `date_default_timezone_set('UTC')` y la zona global igual después | RF-6, RF-14 a RF-16, RNF-5 |
| `tests/Feature/LicenciaWebTest.php` (si la web tiene base de pruebas; si no, la prueba por HTTP de T6) | Middleware, ingreso, admin, renovar | RF-1 a RF-17 |

**Prueba por HTTP con sesión** (curl con cookie jar y CSRF, contra la copia local): médico vigente, por vencer, vencido,
inactivo en la ventana, sin fila, con dos filas; secretaria del vencido; administrador (panel y las cuatro rutas); las
cuatro rutas sin sesión y con sesión de médico; «recordarme»; «olvidé mi contraseña» y salir sin sesión. Usuarios y filas
de prueba inventados; foto antes (`CHECKSUM TABLE users, medico_licencias, password_resets` + conteos) y **restauración
exacta** después (SQL por id).

**Ramas por web:**
- **Odontología (A):** rama `licencia-vencida` desde `main` (web). Los cambios de la API (T7) van en `salud360-api`.
  `LicenciaWebReglas` (web) y `LicenciaReglas` (API) quedan con la misma tabla de casos y se unifican al juntar las ramas
  (como los saldos de la 104). Archivos tocados por más de una rama: ninguno de la web de la 008 lo toca `salud360-api` ni
  `saldos-por-fecha` (sin `Kernel.php`, `Handler.php`, `routes/api.php` ni `MedicoController.php`); se verifica con `git
  diff --name-only` en T1 y en T23.
- **Pediatría y clínica:** commit «sincronizar con producción» en `main` del repo de cada una con el código que pase el
  usuario (sin `.env`, `vendor`, `storage` ni archivos subidos), y rama `licencia-vencida` encima. Si su API Salud 360 está
  en otra rama, se ubica en T15/T19 y se decide ahí dónde va RF-15/RF-30.

## 4. API Salud 360 (fuera de este repo)

| Dónde | Cambio | RF |
|---|---|---|
| Odontología `salud360-api`: `Reglas/LicenciaReglas.php` | `activo = 0` → `vencida` antes que «por vencer»; `marcar_inactiva` igual; doc del encabezado | RF-15 |
| Odontología `salud360-api`: `Reglas/LicenciaAdminReglas.php` (guardado de `PUT licencias/{medico}`) | Vence nuevo posterior a hoy y distinto del anterior → `activo = 1`, salvo que el pedido traiga `activo` = 0 **explícito** (manda lo explícito) | RF-30 |
| Tests `Salud360LicenciaReglasTest`, `Salud360LicenciaAdminReglasTest` | Los casos nuevos | RF-15, RF-30 |
| `md/API_SALUD360_ODONTOLOGIA.md` | La regla nueva | — |
| Pediatría y clínica (BLOQUEADAS) | Lo mismo en su regla de licencia y en el guardado del panel, donde estén en el código de producción | RF-15, RF-30 |

## 5. App (este repo)

| Archivo | Cambio | RF |
|---|---|---|
| `core/data/.../repos/LicenciaDelServidor.kt` | `licenciaBloqueadaSegun(SinLicencia) = true`; `combinarEstadosDeLicencia` trata `SinLicencia` como vencida | RF-28 |
| `core/data/.../repos/AuthRepository.kt` | D25: `sinCopia.all { it == Vencida || it == SinLicencia }`; `revisarLicencia()` = `refrescarPerfil` **sin la memoria de 60 s** (pedido nuevo), que cierra la sesión si quedan todas vencidas y no hace nada con «sin dato»; publica «licencia vigente de nuevo» por HC para destrabar | RF-20, RF-22 a RF-24, RF-28 |
| `core/data/.../network/hc/HcApiClient.kt` | Un aviso opcional `alRechazarLicencia: () -> Unit` cuando `interpretar` arma un `403` con `codigo = licencia_vencida` (lectura, envío, subida o descarga) | RF-20 |
| `core/data/.../sync/RevisionDeLicencia.kt` (nuevo) | Recibe los avisos del cliente (con anti-rebote: uno a la vez, como mucho uno por minuto), el «volvió al frente» y un temporizador de 30 min que corre **solo en primer plano**; llama a `revisarLicencia()`; con una HC que vuelve a estar vigente, pide a las colas reintentar lo «En espera: licencia» | RF-20, RF-21, RF-23, RF-24 |
| `core/data/.../odontologia/EscrituraOdontologia.kt` (`EnvioOdontologia`) | Campo `medicoId: Id? = null` (JSON con valor por defecto: **sin migración**); se llena al encolar | RF-29 |
| `core/data/.../sync/OdontologiaEnvio.kt` y `odontologia/ColaOdontologia.kt` | Envía solo los envíos del médico de la sesión (`medicoDeLaSesion`, como `HcClinicaEnvio`): `medicoId` del envío, o, en los viejos sin él, el médico de su consulta local (y la ficha, el de la consulta que la sigue); sin médico identificable → no sale y queda «En espera: falta el médico que lo cargó» | RF-29 |
| `core/data/.../sync/HcApiSync.kt` | `drenar`/`empujarTodo` solo para consultas con `medicoId` = médico de la sesión | RF-29 |
| `HcClinicaEnvio` | Sin cambios (ya cumple, 005 RF-50); test de verificación | RF-29 |
| `core/data/.../DataModule.kt` (compartido) | `RevisionDeLicencia`, el aviso del cliente y `medicoDeLaSesion` para odontología y pediatría | — |
| `composeApp/.../App.kt` (compartido) | Con la sesión de un médico: `LifecycleEventObserver` (`lifecycle-runtime-compose`, ya en el catálogo) → `ON_RESUME` = «volvió al frente», `ON_PAUSE` = detener el temporizador (en la web el ciclo de vida sigue la visibilidad de la pestaña; verificar en T13); al cerrarse por licencia, la pantalla de ingreso con el texto de licencia vencida de siempre | RF-21, RF-22, RF-26 |
| Panel de licencias (odontología, `PanelLicenciasOdontologia`) | Sin lógica nueva: muestra lo que devuelve la web tras guardar (102 RF-36); test de que una fecha futura sobre una vencida queda «activa» con la respuesta del servidor | RF-30 |

**Migración local:** no (el médico del envío va en el JSON de `paciente_extra`; consultas y licencias ya tienen sus
columnas). **Dependencias nuevas:** ninguna.

## 6. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Revisar la licencia dentro de `usuarioMedico` | Un middleware nuevo en `Kernel.php`: `Kernel.php` está tocado por `salud360-api` y daría un conflicto al subir |
| D2 | `SoloAdministrador` aplicado por clase solo a las 4 rutas | Llenar `usuarioAdmin`: protegería también `Auth::routes()` y rompería el ingreso (RF-12) |
| D3 | Regla pura nueva en la web y la misma tabla de casos que la API | Hacer depender la web de `LicenciaReglas` de `salud360-api`: obligaría a crear la rama web desde la API (el usuario pidió desde `main`) |
| D4 | Hoy con `DateTimeZone` explícita | `date_default_timezone_set` en cada pedido: cambia las horas de todo lo que la web guarda (RNF-5) |
| D5 | `medicoId` opcional en el JSON del envío; los viejos por su consulta | Columna nueva o tabla: migración local |
| D6 | Revisión con aviso del cliente + ciclo de vida + temporizador en primer plano | Revisar en cada pedido de la app: más pedidos a hostings con pocas conexiones |
| D7 | Manejo global con `ajaxError` en la plantilla | Tocar cada AJAX del médico: cientos de llamadas en `MedicoController`/vistas |

## 7. Tests por RF

Webs (`php vendor/phpunit/phpunit/phpunit`): `LicenciaWebReglasTest` (RF-6, RF-14 a RF-16, RNF-5); prueba por HTTP con
sesión (RF-1 a RF-13, RF-17). API: `Salud360LicenciaReglasTest`, `Salud360LicenciaAdminReglasTest` (RF-15, RF-30).

App (`./gradlew :core:data:jvmTest`):

| Test | RF |
|---|---|
| `LicenciaDelServidorTest` y `AuthRepositoryLicenciaTest` (actualizados: los casos de la 004/102 «sin fila → entra» pasan a «no entra» si no hay otra vigente) | RF-28 |
| `RevisionDeLicenciaTest` (reloj y eventos falsos): 403 dispara una revisión, anti-rebote, 30 min solo en primer plano, sin dato no cierra, todas vencidas cierra, una vigente no cierra y destraba | RF-20 a RF-24 |
| `HcApiClientTest` (ampliado): el aviso solo con `403 licencia_vencida` | RF-20 |
| `OdontologiaEnvioTest`, `HcApiSyncTest`, `HcClinicaEnvioTest` (ampliados): con la sesión de B no sale nada de A; vuelve A y sale; envío viejo sin `medicoId` por su consulta | RF-25, RF-29 |
| E2E existentes de licencia (`HcLicenciasE2ETest`) con la copia local de odontología | RF-15, RF-30 |

A mano: lista en T24.

## 8. Orden de despliegue

1. Odontología local: T1 a T7. App: T8 a T14 (contra la copia local de odontología).
2. Pediatría y clínica, **al llegar el código**: T15 a T22.
3. Integración y prueba manual: T23, T24.
4. **Producción, con aprobación aparte, por web** (lista escrita en T25, no ejecutada):
   0. **Solo lectura, antes de todo**: en cada base de producción, cuántos médicos quedarían afuera por «sin fila»,
      «inactiva dentro de la ventana» o con más de una fila (`SELECT`), y avisar al usuario; respaldo de la base; bajar
      por FTP los archivos a reemplazar y comparar MD5 con `main` del repo (si difieren, parar).
   1. **Web** de cada HC (archivos de su rama `licencia-vencida`; en odontología, de una rama de integración que junta
      `main` + `salud360-api` + `saldos-por-fecha` + `licencia-vencida`, armada y probada en T23), `php artisan
      route:clear` y `view:clear`. Rollback: los archivos bajados en el paso 0.
   2. **API** de cada HC (RF-15, RF-30) con sus MD5.
   3. **App** (web por push a `main` con confirmación; Android e iOS), después de los pasos 1 y 2 de las HC que use.

## 9. Preguntas

Ninguna. Migración local: no. Migración del servidor: no. Dependencias nuevas: no.
