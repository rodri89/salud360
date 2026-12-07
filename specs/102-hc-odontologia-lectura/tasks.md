# Tareas — Spec 102: HC de odontología, lectura desde la web

Estado: aprobadas por el usuario (2026-11-20). Plan: [plan.md](plan.md) (Q1 a Q4 resueltas).

Son 22 tareas en seis etapas (E1 a E6), en este mismo archivo, sin dividir la spec: servidor de turnos → servidor de
odontología → datos de la app → interfaz → E2E local → cierre. Una tarea por vez, tests primero. Todo contra las
copias locales; nada en producción y **ningún push** (ni de turnos ni de odontología). Comandos de la app en Mac:
`./gradlew`. Servidores, con el PHP de MAMP: en turnos `vendor/bin/phpunit --testsuite Unit`; en la copia A de
odontología `php vendor/phpunit/phpunit/phpunit --testsuite Unit`.

Copias del Laravel de odontología (plan §3): **A** =
`/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia` (repo `rodri89/hc_odontologia`, rama
`salud360-api`, donde se trabaja tal como está); **B** = `/Applications/MAMP/htdocs/Odontologia/Odontologia`
(= producción, referencia del comportamiento, no se toca). La API no depende del código web que le falta a A y lee el
esquema real de la base `hc_odontologia`.

## E1 — Servidor de turnos (TurnosOnlineBB/TurnosImage, rama `salud360-odontologia`, sin push)

- [x] **T1. `odontologia` en el catálogo de historias clínicas.** Dependencia (catálogo)
  - Hecho cuando: el cambio está en un commit local de la rama `salud360-odontologia` (sin push);
    `Salud360HistoriasClinicasReglasTest` tiene el caso de odontología (rojo y después verde, con toda la suite Unit en
    verde); en el turnos local, guardar las HC de la médica de prueba con `odontologia` la conserva (antes
    se borraba) y la pantalla del administrador la ofrece.
  - Hecha (2026-11-20): commit local `4fdfa71` en `salud360-odontologia` (creada desde `main`, sin push):
    `'odontologia' => 'Odontología'` al final de `CATALOGO`, `testOdontologiaEsValidaYSeConservaAlGuardar` (contra el
    catálogo real) y la lista de códigos de `md/API_SALUD360.md`. Suite Unit (PHP 7.4 de MAMP): rojo 273 tests / 1
    falla, verde 273 tests / 622 aserciones. En la base local `tobb`, dentro de una transacción con `rollBack` (tabla
    `salud360_medico_hc` idéntica antes y después, 12 filas): `estadoPara(1)` ofrece `odontologia` y `guardar(1,
    [pediatria, odontologia])` la conserva. No se probó por HTTP ni en la pantalla web del admin (sin credenciales acá).
    Los 4 archivos modificados que ya había en `main` de turnos (controladores y vistas, ajenos) siguen sin commitear.

## E2 — Servidor de odontología (copia A, rama `salud360-api` de `rodri89/hc_odontologia`, sin push)

- [x] **T2. Configuración, autenticación y CORS.** RF-1, RF-2, RF-3, RF-4, RF-4b, RF-6, RF-14, RF-20
  - Hecho cuando: está creada la rama `salud360-api` en A; el `.env` local de A apunta a la base `hc_odontologia`
    (`127.0.0.1:8889`) y sigue fuera del repo (`.gitignore`); quedó **verificada y anotada en el plan la URL local**
    (probable `http://{host}:8888/HCPediatria/public_html/odontologia/public/index.php`); existen `config/salud360.php`, `TobbAuthService` (caché en `Cache`, sin tablas), `Salud360Api` y
    `Salud360Cors` registrados; `Salud360VinculoMedicoReglasTest` (0, uno, varios) en verde; por curl contra la copia
    local: sin token 401 `sin_token`, token falso 401 `token`, médico sin HC 403 `hc_no_habilitada`, sin número 403
    `medico_no_vinculado`, número repetido 403 `medico_duplicado`, secretaria 403 `sin_permiso`; ninguna tabla nueva en
    `hc_odontologia`; solo archivos nuevos más el registro de middleware en `Kernel.php` y las rutas de
    `routes/api.php` (nada del código web de A cambia); commit local.
  - Hecha (2026-11-20): commit local `690d2ca` en `salud360-api` (creada desde `main`, árbol limpio; ojo: el `main` local
    de A y `origin/main` divergen, 1 commit cada uno; no se tocó). URL local verificada y anotada en el plan (§3).
    `.env` de A: DB_* a `hc_odontologia` (root, 8889) y **una línea nueva** `SALUD360_TOBB_URL` al turnos local (sin
    ella el valor por defecto es producción); copia del original en `/tmp/odontologia-A.env.original`. A tenía un
    `bootstrap/cache/config.php` de producción (rutas del hosting de producción, ignorado por git) que daba 500 y hacía
    ignorar el `.env`: se movió a `/tmp/odontologia-A.bootstrap-cache-config.php.bak`. Archivos: `config/salud360.php`,
    `Services/Salud360/TobbAuthService.php`, `Services/Salud360/Reglas/{PerfilTobbReglas,VinculoMedicoReglas}.php`,
    middleware `Salud360Api` (`salud360` y `salud360:admin`) y `Salud360Cors`, `Controllers/Api/Salud360/{Salud360Controller,
    AuthController}.php` (`GET auth/perfil` mínimo; la licencia va en T3), `Kernel.php` y `routes/api.php`. Tests Unit
    (PHP 7.4 de MAMP): rojo 36 tests / 35 errores; verde 36 tests / 45 aserciones (`Salud360VinculoMedicoReglasTest` 14,
    `Salud360PerfilTobbReglasTest` 21, `ExampleTest` 1). Curl (tokens de prueba creados en el turnos local y borrados al
    final): sin token 401 `sin_token`; token falso 401 `token`; médico 1 (solo pediatría) 403 `hc_no_habilitada`;
    médico 43 con número 0 en odontología 403 `medico_no_vinculado`; 43 en dos usuarios activos 403 `medico_duplicado`;
    único con 43 inactivo 403 `medico_no_vinculado`; vinculado 200; secretaria y admin 403 `sin_permiso`; turnos caído
    sin sesión 503 `tobb_caido`; token revocado en turnos sigue aceptado por la caché (200); preflight 204 con CORS y CORS
    también en los 401; la web de A sin CORS. Para vincular se cambió a mano `users.medico_id_tobb`/`usuario_tipo`/`activo`
    de los dos usuarios de prueba y se restauró. Base `hc_odontologia`: 23 tablas y sus `AUTO_INCREMENT` iguales antes y
    después, sin tablas nuevas; `CHECKSUM TABLE` igual en todas salvo `odontogramas`, cuyo checksum **cambia entre
    corridas seguidas sin escrituras** (columnas `json` en MySQL 5.7): su `updated_at` no cambió y la API no la toca.
    `salud360_tokens` del turnos local volvió a 31 filas. Sin probar: `salud360:admin` con una ruta (llega en T6) y la
    ventana de gracia con una sesión vieja.
- [x] **T3. Perfil y licencia.** RF-5, RF-8, RF-30b, RF-33
  - Hecho cuando: `Salud360LicenciaReglasTest` cubre primera fila con varias, vencida por fecha (hoy de Argentina),
    inactiva, por vencer y sin fila; `GET auth/perfil` devuelve la licencia (`vence`, `aviso_desde`, `por_vencer`); con
    vencida responde 403 `licencia_vencida` con la licencia (o `null` sin fila) y la deja inactiva como la web; `POST
    auth/salir` olvida la sesión.
  - Hecha (2026-11-20): commit local `5cffc75` en `salud360-api` (sin push). `Reglas/LicenciaReglas.php` (primera fila =
    menor id, hoy de Argentina, orden de la web: ventana de aviso → vencida/inactiva → vigente; sin fila = `null`),
    licencia en `TobbAuthService` para cada ruta del médico (marca inactiva con `updated_at` en hora de Argentina, como la
    web), `licencia_vencida` en el middleware, `licencia` en `auth/perfil` (misma forma que lee la app para pediatría,
    `HcLicenciaPropia`) y `POST auth/salir` fuera del middleware. Unit: rojo 57 tests / 21 errores; verde 57 tests / 84
    aserciones (`Salud360LicenciaReglasTest` 21). Curl contra la copia local (tokens de prueba del turnos local, borrados;
    `salud360_tokens` volvió a 31): vencida por fecha 403 con `vence` y la fila pasa a `activo` 0 (la segunda vez no
    escribe); por vencer 200 `por_vencer: true`; inactiva dentro de la ventana 200 (como la web); vigente 200 `por_vencer:
    false`; inactiva fuera de la ventana 403; sin fila 403 `licencia: null`; `auth/salir` 200 y después 401 `token` (con
    el token ya revocado en turnos); sin token 401 `sin_token`. «Varias filas» solo en el test Unit (probarlo por HTTP
    exigía insertar filas). `medico_licencias` y `users` restaurados; base `hc_odontologia` igual antes y después (22
    `CHECKSUM TABLE` + hash de `odontogramas` + `AUTO_INCREMENT`).
- [x] **T4. Cartera y búsqueda por DNI.** RF-6, RF-9, RF-22
  - Hecho cuando: `Salud360DniReglasTest` en verde; `GET pacientes?desde&limite` pagina la cartera activa del médico con
    los campos de RF-9 (incluido el sexo) y `?dni=` devuelve las fichas activas de la cartera con ese DNI (comparado como
    número, con puntos o espacios); un paciente fuera de la cartera no aparece.
  - Hecha (2026-11-20): commit local `8104c11` en `salud360-api` (sin push). `Reglas/DniReglas.php` (regla de
    `documentoParaHc` de la app), `Reglas/CarteraReglas.php` (página: `limite` por defecto 300, máximo 500; `hay_mas`
    0/1; ficha con los campos de RF-9 y la forma de `HcPacienteFicha`, fecha vacía o en ceros → `null`, sexo vacío →
    `null`), `Api/Salud360/PacienteController@index` y la ruta `GET pacientes`. Respuesta `{ok, pacientes, total, desde,
    hay_mas}` (la de `HcCarteraPagina`); con `?dni=` lo mismo con `desde` 0 y `hay_mas` 0; DNI que no sirve → 422
    `dni_invalido`. Cartera = la de la web (paciente activo + asignación activa en `medico_pacientes`). Unit: rojo 109
    tests / 52 errores; verde 109 tests / 154 aserciones (`Salud360DniReglasTest` 30, `Salud360CarteraReglasTest` 22).
    Curl contra la copia local (solo conteos e ids): cartera 3 (`hay_mas` 0); `limite=2` → 2 y `hay_mas` 1; `desde=2` → 1;
    `desde=10` → 0; DNI (inventado, puesto a mano en el paciente 1) exacto, con puntos, con espacios y con ceros → [1];
    asignación inactiva, asignado a otro médico o paciente inactivo → 0; dos fichas con el mismo DNI → [1,2]; DNI con
    letras, 99999 o vacío → 422; secretaria 403 `sin_permiso`; sin token 401. Licencia, vínculo del médico y DNI de
    prueba restaurados; base `hc_odontologia` igual antes y después; tokens de prueba borrados (`salud360_tokens` 31).
    Ojo: los tres pacientes de prueba de la base local tienen DNI de una cifra (no válidos): para buscar por DNI hay que
    ponerles uno válido a mano y restaurarlo.
- [x] **T5. Historia del paciente.** RF-6, RF-10, RF-12, RF-41
  - Hecho cuando: `Salud360ConsultasReglasTest` en verde; `GET pacientes/{id}/historia` devuelve en un pedido alerta,
    odontograma (JSON tal cual), plan, trabajo realizado (montos y saldo con dos decimales como texto), radiografías sin
    bytes (con `es_imagen`) y solo las consultas tipo 5 del médico con `activo` 1 o 2 con su fecha de creación en hora de
    Argentina; las consultas de referencia vacías llegan como `null`; un paciente fuera de la cartera da 403
    `no_corresponde`.
  - Hecha (2026-11-20): commit local `ee4257e` en `salud360-api` (sin push). `Reglas/ConsultasReglas.php` (tipo 5, médico,
    `activo` 1/2, orden `created_at` desc + id desc, `fecha`/`creada` de UTC a Argentina), `Reglas/HistoriaReglas.php`
    (referencia vacía → `null`, montos texto «1500.50» exactos, `es_imagen` como la web, odontograma tal cual si es objeto
    JSON) y `PacienteController@historia` (`GET pacientes/{id}/historia`, `{id}` numérico). Respuesta: `{ok, paciente_id,
    alerta|null, odontograma|null, plan_tratamiento[], trabajo_realizado[], radiografias[], consultas[]}` con los nombres
    de columna de la web, `consulta_id`, `created_at`/`updated_at` tal como los guarda la base (UTC); consultas `{id,
    estado: cerrada|en_curso, activo, fecha, creada}`. Orden: plan fecha desc + id; trabajo fecha + id; radiografías
    `created_at` desc + id desc. Unit: rojo 165 tests / 56 errores; verde 165 tests / 225 aserciones
    (`Salud360ConsultasReglasTest` 15, `Salud360HistoriaReglasTest` 41). Curl contra la copia local (solo conteos, ids y
    tipos): paciente 1 → alerta, odontograma actual (caras y `center` objeto), plan 1, trabajo 2 con montos «100.00»…,
    13 consultas tipo 5 cerradas ordenadas (las 5 de ortodoncia no salen); paciente 3 → odontograma viejo tal cual
    (cuadrados booleanos, `center` entero); con cambios temporales: consulta 42 en curso → `en_curso`, 41 de otro médico →
    no sale, alerta con `consulta_id` 0 → `null`, montos «1500.50»/«-250.50», dos radiografías inventadas (png → imagen,
    zip → archivo, referencia vacía → `null`); fuera de la cartera o inexistente 403 `no_corresponde`; id no numérico
    404; sin token 401. Todo restaurado (filas, licencia, vínculo, `AUTO_INCREMENT` de `radiografias`); base igual antes y
    después; tokens de prueba borrados (`salud360_tokens` 31).
- [x] **T6. Archivos de radiografías y licencias del administrador.** RF-11, RF-35, RF-36, RF-37, RF-38
  - Hecho cuando: `GET radiografias/{id}/archivo` devuelve los bytes con su tipo (imagen y ZIP) solo de la cartera;
    `GET licencias` (administrador) lista una licencia por médico vinculado con la cantidad de filas; `PUT
    licencias/{medicoIdTobb}` edita la fila de la regla o crea una si no hay (nunca una segunda); un médico no responde
    las licencias (403).
  - Hecha (2026-11-20): commit local `d247c5a` en `salud360-api` (sin push). `Reglas/RadiografiaArchivoReglas.php` (ruta
    segura, carpetas públicas en el orden de la web, tipo y nombre de descarga), `Reglas/LicenciaAdminReglas.php`
    (listado, validación del cuerpo, fila a editar), `RadiografiaController@archivo` y `LicenciaController@index/guardar`
    (grupo `salud360:admin`). `GET licencias` → `{ok, licencias: [{medico_id_tobb, vence, aviso_desde, importe, activo,
    vencida, por_vencer, filas}], medicos_sin_licencia: [n], medicos_duplicados: [n]}` (forma de `HcLicenciaRemota` +
    `filas`; leer no escribe). `PUT` con `{vence, aviso_desde, importe, activo}` → `{ok, licencia}`; 422
    `datos_invalidos`, 404 `medico_no_vinculado`, 409 `medico_duplicado`; edita la fila de menor id o crea una, dentro de
    una transacción con las filas del médico bloqueadas. Archivo: imagen `inline`, ZIP/RAR `attachment` con el nombre
    original; falta en disco o ruta insegura → 404 `archivo_no_encontrado`; fuera de la cartera o inexistente → 403
    `no_corresponde`. Unit: rojo 218 tests / 53 errores; verde 218 tests / 333 aserciones
    (`Salud360LicenciaAdminReglasTest` 30, `Salud360RadiografiaArchivoReglasTest` 23). Curl contra la copia local:
    png, zip y png en la carpeta de respaldo con los mismos bytes, su tipo y CORS; archivo que falta y ruta `../` 404;
    inexistente y fuera de la cartera 403; admin en esa ruta 403 `sin_permiso`; médico en licencias 403 `sin_permiso`;
    listado con la vencida sin escribirla; guardar edita la fila 1; datos inválidos 422; número sin médico 404;
    repetido → `medicos_duplicados` y 409; sin fila → alta (fila 2) y el segundo guardado la edita (sigue 1); con dos
    filas edita la de menor id. Archivos de prueba inventados (borrados): `odontologia/public/radiografias/
    salud360_t6_prueba.png`, `…/salud360_t6_prueba.zip` y `odontologia/odontologia/public/radiografias/
    salud360_t6_respaldo.png`; filas 9001–9005 de `radiografias` borradas y su `AUTO_INCREMENT` a 1; `medico_licencias`
    restaurada a la foto (fila 1 con valores, `created_at`, `updated_at`; fila 2 borrada; `AUTO_INCREMENT` 2). Base
    igual antes y después; las 23 radiografías del disco con los mismos MD5; `salud360_tokens` 31.
- [x] **T7. Límite de pedidos, documentación y verificación sin escrituras.** RF-7, RF-13, RF-71
  - Hecho cuando: `routes/api.php` tiene el `throttle` por médico (300/min, `429 demasiados_pedidos`); está
    `md/API_SALUD360_ODONTOLOGIA.md`; una corrida de curl de todos los endpoints de lectura deja iguales los conteos y
    `CHECKSUM TABLE` de las tablas clínicas, `pacientes`, `medico_pacientes` y `medico_infos` (anotados antes y
    después, sin datos reales en el repo); la web de odontología (A) sigue andando igual en el navegador; el md anota la
    regla de A frente a B y el pendiente de sincronizar el repo con producción antes de desplegar; commits locales de
    T2 a T7 en `salud360-api`, sin push.
  - Hecha (2026-11-20): commit local `be27167` en `salud360-api` (sin push; commits de T2 a T7: `690d2ca`, `5cffc75`,
    `8104c11`, `ee4257e`, `d247c5a`, `be27167`). Límite: middleware nuevo `salud360.limite` (`Salud360Limite`, después de
    autenticar, clave por usuario del médico o usuario de turnos del administrador; 429 `demasiados_pedidos` con
    `Retry-After` y `reintentar_en`), puesto en los dos grupos de `routes/api.php`; para sacar `api/salud360` del
    `throttle:60,1` por IP del grupo `api`, el grupo usa `ThrottleApiSalvoSalud360` (mismo throttle salvo esas rutas;
    cambio de una línea en `Kernel.php`). `Reglas/LimiteReglas.php` + `Salud360LimiteReglasTest` (16). Unit: rojo 234 /
    16 errores; verde 234 tests / 358 aserciones. Curl: 300 pedidos del mismo médico desde la misma IP en 32 s → 300×200
    (el límite por IP ya no aplica); el 301 → 429 con `Retry-After` y CORS; otro token del mismo médico → 429 (contador
    por médico); el administrador desde la misma IP → 200; `api/user` sigue con 60/min por IP (60×401 y el 61 → 429).
    Corrida de lectura (perfil, cartera, páginas, DNI, historia de los 3 pacientes y uno inexistente, archivo,
    licencias admin y médico): conteos y `CHECKSUM TABLE` de 15 tablas + MD5 de `odontogramas` iguales antes y después
    de la corrida. Grep del código de la API: sin DDL, SQL crudo, migraciones ni escrituras a disco; las únicas
    escrituras en la base son `medico_licencias` (marcar vencida en `TobbAuthService` y `PUT licencias` en
    `LicenciaController`); lo demás es caché. Web A: raíz 200, `/login` 200 con su formulario, `medico_home` sin sesión
    302 al inicio, sin encabezados CORS (comprobado con curl, no con un ingreso en el navegador). Licencia y vínculo
    restaurados; base igual antes y después (46 líneas) y disco igual; `salud360_tokens` 31. `md/API_SALUD360_ODONTOLOGIA.md`
    con endpoints, códigos, mapeo, escrituras, configuración, pruebas, regla A/B y el pendiente de sincronizar con
    producción. **E2 completa.**
- [x] **T7b. Límite por IP de los pedidos sin sesión validada.** RF-13b (decisión del usuario, 2026-11-21)
  - Hecho cuando: los pedidos de `api/salud360` sin token o con un token sin sesión vigente en caché tienen un máximo de 30
    por minuto por IP (configurable); el 31 responde 429 `demasiados_pedidos` con `Retry-After` y CORS sin consultar a
    turnos; un token ya validado no cuenta; `auth/salir` queda bajo el límite; Unit en verde; probado por HTTP contra la
    copia local con todo restaurado.
  - Hecha (2026-11-21): commit local `51c0f68` en `salud360-api` (sin push). `Reglas/LimiteReglas` (`cuentaPorIp`,
    `sesionVigente`, `claveIp`, `maximoIp`, `MAXIMO_IP_POR_DEFECTO` 30), `TobbAuthService::sesionEnCache` (solo lee el
    caché), middleware nuevo `Salud360LimiteIp` (alias `salud360.ip` en `Kernel.php`) delante de `salud360` y
    `salud360:admin` y en el grupo de `auth/salir` (`routes/api.php`), `limite_ip_por_minuto` en `config/salud360.php`
    (`SALUD360_LIMITE_IP_POR_MINUTO`, 30) y `md/API_SALUD360_ODONTOLOGIA.md` (incluido `TrustProxies` detrás de un proxy).
    Unit: `Salud360LimiteIpReglasTest` 15; rojo 249 tests / 14 errores; verde 249 tests / 384 aserciones. HTTP contra la
    copia local, con un contador de pedidos a turnos (un proxy local de prueba puesto en `SALUD360_TOBB_URL` del `.env`,
    restaurado byte a byte): 30 sin token → 30×401 `sin_token`, el 31 → 429 con `Retry-After` y
    `Access-Control-Allow-Origin`, 0 pedidos a turnos; `auth/salir` y `licencias` sin token → 429; preflight 204. Token
    inventado: 30×401 `token` con 30 pedidos a turnos, el 31 y 5 más → 429 sin ningún pedido nuevo a turnos. Token
    válido de prueba: 1 validación (1 pedido a turnos), luego 29 sin token → 401 y el siguiente 429; 10 con el válido en
    caché → 10×200 y la cartera 200, sin pedidos nuevos a turnos. Restaurado: `.env`, licencia y número de médico,
    token de prueba borrado (`salud360_tokens` 31), caché de Laravel de A limpia; base y disco iguales (método de T3).

## E3 — App: datos (`core/data`)

- [x] **T8. Entorno, DTOs y cliente.** RF-8 a RF-12
  - Hecho cuando: `gradle.properties` tiene solo la línea dev de odontología con la URL verificada en T2 (la de release
    **no** se agrega: va en el paso de producción, Q3); `OdontologiaApiTest` (servidor
    falso) cubre perfil, cartera, búsqueda por DNI, historia (montos como texto), archivo, licencias y cada código de
    error; verde con `./gradlew :core:data:jvmTest --tests '*OdontologiaApi*'`.
  - Hecha (2026-11-21, sin commit): `gradle.properties` con solo `salud360.entorno.dev.hc.odontologia=http://{host}:8888/
    HCPediatria/public_html/odontologia/public/index.php` (el `Entornos.kt` de dev la trae; el de release no).
    `network/hc/OdontologiaDtos.kt` (perfil, historia con sus cinco secciones y consultas, licencias del panel con
    `filas`, `medicos_sin_licencia` y `medicos_duplicados`; montos como `String`, odontograma como `JsonObject` tal cual;
    las cuatro listas de la historia obligatorias) y `network/hc/OdontologiaApi.kt` (`OdontologiaApi`: perfil, pagina,
    buscarPorDni, historia, archivo, solo `GET`; `LicenciasOdontologiaApi` aparte: licencias y guardar). Reusa
    `HcCarteraPagina`, `HcPacienteFicha`, `HcLicenciaPropia` y `HcLicenciaRequest`; nada compartido cambió.
    `OdontologiaApiTest` 34 tests (rojo: no compilaba; verde). `./gradlew :core:data:jvmTest --rerun`: 2828 tests, 0
    fallas. `:composeApp:compileKotlinWasmJs -Pentorno=dev --rerun` compila. Con la línea dev, `DataModule` ya arma un
    `HcApiClient` de odontología (recibe el token al ingresar y su `auth/salir` al cerrar sesión), pero no registra
    backend ni cartera todavía (eso es T11/T12).
- [x] **T9. Reglas puras de la lectura.** RF-41, RF-43, RF-44, RF-44b, RF-50, RF-52, RF-53, RF-55
  - Hecho cuando: `LecturaOdontologiaTest` (ids `odw-`, estados y fechas, `visibleEnLectura`), `MontosOdontologiaTest`
    (centavos exactos, negativos, saldo, formato «1500,00» y «-250,50») y `OdontogramaWebTest` (formato actual y viejos,
    desconocidos en blanco) en verde.
  - Hecha (2026-11-21, sin commit): en `core/data/.../odontologia/`, `LecturaOdontologia.kt` (`IdsOdontologiaWeb`:
    `odw-c/p/t/r<id>`, `odw-f<id>` para el `archivo` de una radiografía, `odw-alerta-<ficha>`, `odw-odontograma-<ficha>`;
    `remotoIdDeLaWeb`, `esDeLaWebOdontologia`, `LECTURA_ACTIVA`, `visibleEnLectura`; `estadoDeConsultaWeb` (manda
    `activo`: 2 → `ABIERTA` «En curso», 1 → `CERRADA`), `fechaDeConsultaWeb`/`creadaDeConsultaWeb` (ya vienen en
    Argentina), `ConsultaWebLeida` + `ordenarConsultasWeb` (creada desc, id desc, sin fecha al final) y `utcAArgentina`
    para los `created_at` de las filas, p. ej. la hora de carga de una radiografía), `MontosOdontologia.kt`
    (`centavosDeLaWeb`, `montoParaMostrar`, `trabajoRealizadoDeLaWeb` con alta = id de la web; el saldo es `conSaldos` de
    la 101 sobre centavos) y `OdontogramaWeb.kt` (`odontogramaDeLaWeb`). Tests: `LecturaOdontologiaTest` 17,
    `MontosOdontologiaTest` 11, `OdontogramaWebTest` 18 (rojo: 126 errores de compilación; verde). `./gradlew
    :core:data:jvmTest --rerun`: 2874 tests, 0 fallas, 0 errores. `:core:data:compileKotlinWasmJs --rerun` compila.
    Nada compartido cambió.
- [x] **T10. Vínculo y cartera por DNI.** RF-21 a RF-29c
  - Hecho cuando: `VinculoOdontologiaTest` cubre DNI inválido, ninguna, una y varias fichas, emparejar la cartera (uno,
    ninguno, varios pacientes de la app) y descartar el vínculo (ficha que no vuelve, DNI cambiado, «no corresponde» sin
    confirmar); `PacientesHcRepository` tiene la estrategia `PorDni` y su test guarda pacientes, asignaciones y vínculos
    con `dirty = 0` y sin pisar datos cargados; verdes.
  - Hecha (2026-11-21, sin commit): `odontologia/VinculoOdontologia.kt` (textos de RF-23/24/25/29c,
    `decidirVinculoPorDni`, `indicePorDni` sin los propios `hc-odontologia-p…`, `emparejarFicha`, `completarConFicha`,
    `vinculoSigueValiendo`, `alNoCorresponderElContenido` que no descarta). Compartidos, aditivos: `PacientesHcApi`
    con `buscarPorDni` por defecto (lanza `sin_busqueda_por_dni`); `PacientesHcRepository` con `EstrategiaCartera`
    (`DE_SIEMPRE` por defecto, `POR_DNI`), parámetro `estrategias` al final, `vinculoPorDni` y la cartera por DNI (al final
    de una cartera completa descarta los vínculos de los pacientes del médico que ya no valen, con la marca
    `hc_vinculo_descartado`); `vinculo()` con `POR_DNI` no llama a `resolver` y mapea a los `ResultadoVinculo` existentes
    (`NoSePudo` con `sin_ficha`/`varias_fichas`/`ya_no_vinculado`). Nuevo `PacientesOdontologiaApi` en `OdontologiaApi.kt`.
    Sin registrar en `DataModule` (T11). Tests: `VinculoOdontologiaTest` 21, `PacientesHcRepositoryPorDniTest` 19 (rojo: 110
    errores de compilación). `./gradlew :core:data:jvmTest --rerun`: 2914 tests, 0 fallas (`PacientesHcRepositoryTest` 26,
    `HcPediatriaVinculoTest` 9, `VinculoPacientesTest` 15 sin cambios); `:core:data:compileKotlinWasmJs` compila.
- [x] **T11. `OdontologiaBackend` y registro.** RF-10, RF-21, RF-40, RF-45, RF-46, RF-55 a RF-59, RF-61, RF-64
  - Hecho cuando: `OdontologiaBackendTest` (servidor falso + base en memoria) comprueba que la historia queda guardada con
    ids `odw-`, `remoto_id` y `dirty = 0`; traer dos veces no duplica; vacíos y errores no pisan nada; lo que deja de
    venir queda marcado (con `MarcasDeLaWeb` por especialidad); «Actualizar» salta el minuto; el archivo se baja aparte;
    el backend está en `DataModule` y `HcBackendsSoloLecturaTest` decide `soloLectura = true`, `envioPropio = false`,
    `administraLicencia = false`.
  - Hecha (2026-11-21, sin commit): `repos/OdontologiaBackend.kt` (`HcBackend` + `Refrescable`; vínculo por DNI antes de
    pedir, sin vínculo lanza `TobbException` con `documento_invalido`/`sin_ficha`/`varias_fichas`/`ya_no_vinculado`;
    `no_corresponde` sale con el texto de RF-29c sin descartar; historia de otra ficha → `respuesta`, no se aplica; todo en
    una transacción). Filas: consultas `odw-c<id>` (tipo `consulta`, `ABIERTA` en curso / `CERRADA`, médico de la sesión);
    `registro_clinico` `odw-alerta-<ficha>`, `odw-odontograma-<ficha>` (campos de la 101), `odw-p<id>` (trabajo,
    completado, alta = id), `odw-t<id>` (`debe_c`/`haber_c` en centavos, `debe_web`/`haber_web`/`saldo_web`, sin `debe`/
    `haber` de la 101), `odw-r<id>` (título, descripción, `nombre_original`, `es_imagen`, `creada` en Argentina, alta =
    `created_at`) + `archivo` `odw-f<id>` (mime zip/rar propios, sin `ruta_local`; la ya bajada se conserva); todas con
    `ficha`, `remoto_id` y `dirty = 0`. Un vacío no pisa (también el odontograma `{}`), un distinto sí; filas sin fecha o
    con montos ilegibles no se guardan. Marcas «Ya no figura» propias (`odo_ausente_<id>` en `paciente_extra`,
    especialidad `odontologia`, `dirty = 0`), solo de filas `odw-` de esa ficha y consultas del médico: **no** se reusó
    `MarcasDeLaWeb` (está atada a la HC general). Una lectura por minuto por paciente y médico; `forzar` la salta.
    `traerConsulta` no pide nada; `traerPacientes` = cartera por DNI; `bajarArchivo` solo radiografías `odw-` (404 → `null`);
    envíos → `UnsupportedOperationException`. `DataModule`: backend, `PacientesOdontologiaApi` y `estrategias` POR_DNI.
    `OdontologiaRepository`: `CAMPO_*` de `private` a `internal`. `HcBackendsSoloLecturaTest` con odontología (true,
    false, false; rojo antes del registro). Tests: `OdontologiaBackendTest` 21 (rojo: 59 errores de compilación).
    `./gradlew :core:data:jvmTest --rerun`: 2935 tests, 0 fallas; `:core:data:compileKotlinWasmJs` y
    `:composeApp:compileKotlinWasmJs -Pentorno=dev --rerun` compilan. Licencia (`licenciaDelServidor`, aviso) queda para T12.
- [x] **T12. Licencia en el ingreso y nada sale.** RF-29b, RF-30, RF-31, RF-32, RF-34, RF-64
  - Hecho cuando: un test de `AuthRepository` cubre odontología con vigente, vencida (combinada con pediatría), sin fila y
    sin respuesta; `OdontologiaSinEnvioTest` con el backend registrado: después de leer, `SyncAdapters.todos(db)` no
    devuelve cambios, no hay filas `dirty` de odontología y `HcApiSync.empujarTodo()` no llama a ningún método de envío;
    todo `:core:data:jvmTest` en verde.
  - Hecha (2026-11-21, sin commit): `HcBackend.licenciaSinCopiaLocal` (nuevo, por defecto `false`); `OdontologiaBackend` lo
    pone en `true` y lee la licencia por `auth/perfil` (`licenciaDelServidor`: vigente / `licencia_vencida` con fecha →
    vencida / con `licencia: null` → sin fila / lo demás → sin dato; `avisoDeLicencia` con `por_vencer`).
    `AuthRepository.decidirLicencia`: sin HC «sin copia» el camino es **el de antes** (mismo resultado, misma copia,
    misma memoria); con odontología, la copia local (`licencia`) se escribe solo con lo de las HC con copia (pediatría) y
    la app se frena solo si **todas** frenan (D25: pediatría por su regla de siempre, odontología solo con *vencida*); la
    memoria de 60 s guarda el estado de cada HC. Tests: `AuthRepositoryLicenciaServidorTest` +10 (76): odontología sola
    vigente / vencida / sin fila / sin dato con copia vencida; con pediatría vigente + odontología vencida (entra),
    las dos vencidas (no), pediatría vencida + odontología vigente/sin fila/sin dato (entra, la copia sigue a pediatría),
    pediatría sin dato con copia vencida + odontología vigente (entra, copia intacta) o vencida (no), memoria de 60 s.
    `OdontologiaBackendTest` +5 (26). `OdontologiaSinEnvioTest` +3 (6): con el backend de odontología leyendo (cartera +
    historia), `SyncAdapters.todos` vacío y nada `dirty` (registros, archivos, consultas `odw-`, `paciente_extra`,
    `paciente`, `medico_paciente`); lo cargado con la 101 idéntico fila por fila (con `updated_at`); `HcApiSync.empujarTodo()`
    con el backend de odontología y uno de pediatría que falla si lo llaman: ningún pedido nuevo a odontología ni llamada a
    pediatría. `HcBackendsSoloLecturaTest` también comprueba `licenciaSinCopiaLocal`. Rojo: 2 errores de compilación (las
    propiedades nuevas). `./gradlew :core:data:jvmTest --rerun`: 2953 tests, 0 fallas (`DataModuleLicenciaTest` 7,
    `HcPediatriaLicenciaServidorTest` 33, `LicenciaDelServidorTest` 18, `AdminRepositoryLicenciasTest` 12, sin cambios);
    `:core:data:compileKotlinWasmJs` y `:composeApp:compileKotlinWasmJs -Pentorno=dev --rerun` compilan.
- [x] **T13. Licencias de odontología en el repositorio del panel.** RF-35, RF-36, RF-37
  - Hecho cuando: `AdminRepositoryLicenciasTest` cubre leer y guardar las de odontología en memoria (la tabla `licencia`
    y la licencia de pediatría del mismo médico quedan iguales), el aviso de varias filas, el médico sin vínculo y el
    error al guardar; verde.
  - Hecha (2026-11-21, sin commit): `odontologia/LicenciasOdontologia.kt` (`LicenciaOdontologiaDelPanel`: `ConLicencia`
    con `vencida`, `porVencer`, `filas` y `aviso` «Tiene <n> licencias en la web; se usa la primera»; `SinLicencia` (alta);
    `NoVinculado` con motivo —sin vínculo o duplicado—; `panelDeLicenciasOdontologia`, `licenciaDelPanel`,
    `pedidoDeLicencia`, `TextosLicenciaOdontologia`). `OdontologiaBackend`: `licenciasDelPanel()` y
    `guardarLicenciaDelPanel(n, …)` sobre `LicenciasOdontologiaApi` (parámetro nuevo del constructor interno; el público la
    arma con el mismo cliente). `AdminRepository` (aditivo): `licenciasDeOdontologia(): Result<List<…>>` (una por médico
    local con `odontologia` habilitada; sin backend, vacía) y `guardarLicenciaDeOdontologia(l): Result<ConLicencia>`
    (devuelve lo que quedó en la web; sin backend o médico que no es de turnos, falla sin pedir nada); ninguno escribe la
    tabla `licencia`. `guardarLicencia`/`sincronizarLicencias` de siempre no cambian (odontología no es destino).
    `AdminRepositoryLicenciasTest` +8 (20; rojo: 54 errores de compilación): leer (con licencia, vencida con dos filas y
    aviso, sin fila, duplicado, sin vínculo, solo médicos con odontología; tabla `licencia` y la de pediatría del mismo
    médico iguales, pediatría sin llamadas), guardar (cuerpo exacto, lo que quedó, tabla igual), alta, errores al guardar
    (red, 404, 409, 422, 403) y al leer, médico que no es de turnos, sin backend, pediatría igual con odontología
    registrada. `./gradlew :core:data:jvmTest --rerun`: 2961 tests, 0 fallas; `:core:data:compileKotlinWasmJs` y
    `:composeApp:compileKotlinWasmJs -Pentorno=dev --rerun` compilan. **E3 completa.**

## E4 — App: interfaz

- [x] **T14. Solo lo de la web, lo del dispositivo oculto.** RF-51, RF-52, RF-53
  - Hecho cuando: `OdontologiaRepositoryTest` comprueba que con datos de la 101 y de la web solo se leen los de la web y
    que la base del dispositivo queda igual (filas, archivos y consultas de la 101 sin cambios); `HistoriaClinicaScreen`
    oculta las consultas de odontología que no son de la web (solo para la especialidad que aporta `vistaSinConsulta`);
    verdes.
  - Hecha (2026-11-21, sin commit): `OdontologiaRepository(…, lecturaDeLaWeb)` (nuevo, por defecto `false` = la 101 tal
    cual): con la lectura, alerta y odontograma salen de `odw-alerta-<ficha>`/`odw-odontograma-<ficha>` de la ficha
    vinculada y las listas solo de filas `odw-` con esa `ficha` (sin vínculo, nada; otra ficha, oculto); los flujos siguen
    al vínculo; el trabajo de la web se lee en centavos (`debe_c`/`haber_c`, lo formatea T16). `DataModule` lo activa solo si
    hay backend de odontología (con URL). Consultas: **desvío aprobable** — en lugar de colgar el filtro de `vistaSinConsulta`
    (llega en T17 y existiría también sin URL), lo decide el backend: `HcBackend.consultaVisible` (nuevo, por defecto `true`),
    `OdontologiaBackend` = `visibleEnLectura(id)`, y `HcRepository.observarConsultas`/`observarConsultasTodas` filtran con
    eso; `HistoriaClinicaScreen` y la ficha del paciente usan esos flujos, así que no se tocó `features/hc`. Sin backend
    (release) se ve todo como antes. `OdontologiaRepositoryTest` +7 (47; rojo: 1 error de compilación): solo lo de la web
    (lecturas y flujos), base de la 101 idéntica fila por fila tras leer, sin vínculo nada, otra ficha oculta, sin lectura la
    101 se ve y se edita, `dataModule` sin URL → 101 y con URL → web, consultas ocultas con backend y visibles sin él
    (pediatría intacta). `:core:data:jvmTest --rerun` 2968, `:especialidades:odontologia:jvmTest --rerun` 126,
    `:especialidades:clinica:jvmTest` 38, en verde; `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`,
    `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`.
- [x] **T15. Las cinco secciones en solo lectura y la cabecera.** RF-42, RF-50, RF-50b, RF-58
  - Hecho cuando: los tests de estado del módulo comprueban que ninguna sección ofrece carga, edición, baja, marca,
    subida ni autoguardado y que se ven las marcas «Ya no figura en la web»; `OdontologiaDefinicionTest` refleja
    `seccionesEditablesEnLectura = false`; la cabecera dice «Solo lectura» con el candado también en una consulta
    cerrada (`etiquetaDeEstadoEnLectura` con `siempreSoloLectura`); pediatría y la HC general se ven igual.
  - Hecha (2026-11-21, sin commit). **Desvío:** `seccionesEditablesEnLectura` queda en `true` (sin URL la 101 tiene que
    seguir con C1); en su lugar, `EspecialidadDefinition.avisoSoloLecturaConLaWeb` (nuevo, al final, nulo por defecto;
    odontología = «La historia clínica de odontología se puede consultar; la carga se hace en la web por ahora») marca que
    la HC pasa entera a solo lectura **cuando se lee de la web** (`ConsultaUi.leeDeLaWeb` + `soloLecturaConLaWeb`).
    Core: `etiquetaDeEstadoEnLectura(…, siempreSoloLectura = false)` y `cabeceraDeConsulta(…)` (`CabeceraDeConsulta`:
    candado o indicador; con lectura total, siempre candado); `OdontologiaRepository` rechaza toda escritura con la
    lectura (`IllegalStateException`, la radiografía con `Result.failure`) sin tocar la base, y da `ausencias` /
    `observarAusencias` (`AusenciasOdontologia`). `features/hc`: `SeccionContext.soloLecturaDeLaWeb` (por defecto `false`),
    `ConsultaUi.leeDeLaWeb`, y `ConsultaScreen` con `cabeceraDeConsulta`, la etiqueta con `siempreSoloLectura` y el aviso
    debajo de la cabecera solo con la lectura total. Módulo: los cinco `Estado…` reciben `soloLectura` (por defecto
    `false`) y no cambian, guardan ni autoguardan nada; `EstadoAusencias` + `MarcaDeLaWeb`; las secciones ocultan alta,
    lápiz, baja, subida y calendario y dejan campos de solo lectura, con las marcas «Ya no figura en la web» en alerta,
    odontograma y filas. Tests: `SoloLecturaDeLaWebTest` +4 (29) y `OdontologiaRepositoryTest` +2 (49) (rojo: 29 errores de
    compilación); `SoloLecturaOdontologiaTest` 8 nuevos (rojo de comportamiento: 5 de 8 fallaban con las guardas apagadas)
    y `OdontologiaDefinicionTest` +1 (8). `:core:data:jvmTest --rerun` 2974, `:especialidades:odontologia:jvmTest --rerun`
    135, `:especialidades:clinica:jvmTest` 38, en verde; con `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`,
    `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`.
- [x] **T16. Montos con decimales y radiografías de la web.** RF-44, RF-44b, RF-45, RF-46, RF-47, RF-47b, RF-47c
  - Hecho cuando: el trabajo realizado de la web muestra montos y saldos con dos decimales y signo; las imágenes se bajan
    al mostrarse y quedan guardadas; los ZIP/RAR se listan con ícono y se descargan y abren con el visor (en la web, se
    descargan); los avisos de archivo que no llega, sin espacio y sin app para abrir salen con sus textos; tests de
    estado en verde.
  - Hecha (2026-11-21, sin commit). Core: `Radiografia` gana `esImagen` (por defecto `true`) y `fechaHora` (la de carga en
    Argentina, de `creada`; nula en la 101); `ArchivoTraido` (`Listo(bytes, guardado)`, `NoSePudo`, `NoEsta`) y
    `OdontologiaRepository.archivoDeRadiografia` (del dispositivo si está; si es de la web, la baja con `bajarDeLaWeb` —el
    `bajarArchivo` del backend, cableado en `DataModule`—, la guarda con `ArchivoStore` y anota `ruta_local` y tamaño con
    `dirty = 0`; sin espacio, `guardado = false` y se vuelve a pedir; una de la 101 sin archivo, `NoEsta` sin aviso); textos de
    RF-47, RF-47b y RF-47c. Módulo: `DatosRadiografias.traer` (por defecto, lo de la 101), `EstadoRadiografias` con
    `fallidas`, `reintentar`, `intentos`, `abrir` y `abriendo`; `ResultadoDeAbrir`; `fechaHoraDeRadiografia`; `textoDeMonto`
    (web: «1500,50», «-250,50»; 101: entero); `rememberAbrirArchivo` por plataforma **sin dependencias**: Android
    `ACTION_VIEW` con el `FileProvider` existente (`ActivityNotFoundException` → sin app), iOS
    `UIDocumentInteractionController.presentOpenInMenuFromRect` (`false` → sin app), web la descarga de siempre, JVM
    `Desktop.open`. `RadiografiasSeccion`: miniatura pedida al mostrarse (y con «Reintentar»), ZIP/RAR con ícono y nombre
    original que se abren con el visor, «No se pudo traer el archivo» + «Reintentar», fecha y hora de carga.
    `TrabajoRealizadoSeccion`: montos, saldos y «Saldo» con `textoDeMonto` (con la lectura, de la web). Tests:
    `OdontologiaRepositoryTest` +5 (54; rojo: 38 errores de compilación) y `RadiografiasDeLaWebTest` 11 nuevos (rojo: 33).
    `:core:data:jvmTest --rerun` 2979, `:especialidades:odontologia:jvmTest --rerun` 146, `:especialidades:clinica:jvmTest`
    38, en verde; con `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`,
    `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`. Falta a mano (T21): abrir un ZIP/RAR
    en Android e iPhone (con y sin app) y la descarga en la web.
- [x] **T17. «Nueva consulta» como vista de solo lectura.** RF-54, RF-54b
  - Hecho cuando: `EspecialidadContribution.vistaSinConsulta` existe (nulo por defecto) y odontología la aporta;
    `VistaSoloLecturaTest` comprueba la cabecera y que al salir no hay consulta nueva ni en curso en la base;
    `HistoriaClinicaScreen` abre la vista en lugar de crear una consulta solo para odontología; compilan web, Android e
    iOS.
  - Hecha (2026-11-21, sin commit). Core: `AlLlegarConNuevaConsulta.ABRIR_VISTA` y el parámetro `conVistaSinConsulta`
    (por defecto `false`) de `alLlegarConNuevaConsulta`; `nuevaConsultaAbreVista(tieneVista, leeDeLaWeb,
    soloLecturaConLaWeb)`; `HcRepository.consultaVisible` (antes privada) y `TEXTO_CONSULTA_OCULTA` (RF-53); textos
    `TITULO_VISTA_SIN_CONSULTA` y `SOLO_LECTURA`. `features/hc` (aditivo): `VistaSinConsulta`,
    `EspecialidadContribution.vistaSinConsulta` (null) y `EspecialidadRegistry.vistaSinConsulta(codigo)`;
    `HistoriaClinicaViewModel.vistaSinConsulta` (solo con la lectura de la web y `avisoSoloLecturaConLaWeb`);
    `HistoriaClinicaScreen` abre la vista con «Nueva consulta» y con la señal de la ficha (debajo del paciente y del
    motivo si la lectura falló, RF-54b); `ConsultaScreen` no abre una consulta oculta (aviso + «Volver») y
    `ConsultaViewModel` no la trae ni envía nada. Módulo: `EntornoDeSeccion` (las cinco secciones ya no dependen de
    `ConsultaViewModel`; `rememberEntorno(ctx)` y `entornoDeLaVista`), `VistaSoloLecturaOdontologia` (cabecera, aviso,
    cinco secciones, «Volver»), `cabeceraDeLaVista`. Tests: `VistaSoloLecturaTest` 3 (rojo: 12 errores),
    `NuevaConsultaDirectaTest` +2 y `OdontologiaRepositoryTest` +2 (rojo: 14 errores). `:core:data:jvmTest --rerun`
    2983, `:especialidades:odontologia:jvmTest --rerun` 149, `:especialidades:clinica:jvmTest` 38, en verde; con
    `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`,
    `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`. A mano (T21): «Nueva consulta» en la
    web con URL (vista, salir y ver que no hay consulta) y sin URL (la 101 crea la consulta).
- [x] **T18. Lista, motivos y «Actualizar».** RF-26, RF-28, RF-41, RF-41b, RF-60, RF-61, RF-63
  - Hecho cuando: la lista muestra solo las consultas de la web del médico con «En curso» y fecha dd/mm/aaaa; abrir una
    muestra «De la web» y «Solo lectura»; cada motivo de RF-60 sale con su texto en la HC y arriba de la lista de
    pacientes; «Actualizar» trae de nuevo y «demasiados pedidos» no reintenta solo; tests de los textos en verde.
  - Hecha (2026-11-21, sin commit). Core: `odontologia/MotivosOdontologia.kt` (`motivoDeOdontologia`: los del paciente con
    su texto de RF-23 a RF-25 y RF-29c, médico no vinculado / vinculado más de una vez, turnos no disponible propios, el
    resto el de siempre; `motivoDeLaCartera`; `listaDeConsultasDeOdontologia`, `textoSinConsultas`,
    `marcasDeConsultaDeOdontologia`, `TEXTO_BAJO_EL_MOTIVO`); `HcBackend.motivoDeLaLectura` (por defecto el de siempre) que
    odontología sobreescribe y `HcRepository.motivoDeLaLectura`; `PacientesHcRepository` usa `motivoDeLaCartera`.
    `features/hc`: `HistoriaClinicaViewModel.soloLecturaConLaWeb` y `consultasDeLaWeb`; `HistoriaClinicaScreen` muestra
    `ConsultasDeLaWebEnLectura` (nuevo en `HistoriaDeLaWeb.kt`) en lugar de los grupos de la HC general, sin sus avisos, y
    el texto bajo el motivo; `ConsultaScreen` pone «De la web»/«En curso» en la cabecera y no muestra los avisos de la HC
    general. «Actualizar» y «sin reintento» ya estaban (`Refrescable`); quedan cubiertos desde `HcRepository`. Tests:
    `MotivosOdontologiaTest` 9 y `OdontologiaBackendTest` +3 (rojo: 30 errores). `:core:data:jvmTest --rerun` 2995,
    `:especialidades:odontologia:jvmTest --rerun` 149, `:especialidades:clinica:jvmTest` 38, en verde; con
    `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`,
    `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`. A mano (T21): lista y motivos en
    `devWeb` (sin vínculo, sin red, licencia vencida), «Actualizar» y la cabecera de una consulta en curso.
- [x] **T19. Panel de licencias con odontología.** RF-35, RF-36, RF-37
  - Hecho cuando: en `devWeb`, como administrador, la pestaña de licencias muestra la sección «Odontología» con lo leído
    de la web local, el aviso de varias filas y los médicos sin vínculo; guardar una licencia la deja en la web (se
    verifica en la base local) y un error se avisa; la licencia de pediatría no cambia.
  - Hecha en código y tests (2026-11-21, sin commit); **falta la comprobación a mano en `devWeb`** (pasos en T21). Core:
    `odontologia/PanelLicenciasOdontologia.kt` (`EstadoLicenciasOdontologia`: oculta sin URL, leyendo, leídas, no se
    pudo leer con el motivo de RF-60; `PanelLicenciasOdontologia`: `cargar`, `guardar` —muestra lo que devolvió la web,
    error con aviso y sin cambio, sin vínculo no pide nada, un pedido por médico a la vez y el último cambio sale
    después—, `nueva` solo sin fila, `renovar`, `guardarImporte` al dejar de tipear); textos nuevos en
    `TextosLicenciaOdontologia`; `AdminRepository.conLicenciasDeOdontologia`. `features/admin` (aditivo):
    `AdminViewModel.licenciasOdontologia` (se carga después de traer los médicos de turnos) y la sección «Odontología»
    al final de la pestaña Licencias. Tests: `PanelLicenciasOdontologiaTest` 10 (rojo: 31 errores) y
    `AdminRepositoryLicenciasTest` ampliado. `:core:data:jvmTest --rerun` 3005, odontología 149, clínica 38, en verde;
    con `-Pentorno=dev --rerun` compilan `:features:hc:compileKotlinJvm`, `:features:admin:compileKotlinJvm`,
    `:composeApp:compileKotlinWasmJs`, `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`.

## E5 — Punta a punta contra las copias locales

- [x] **T20. `HcOdontologiaE2ETest`.** RF-1 a RF-14, RF-22, RF-35, RF-36
  - Hecho cuando: el test se saltea sin propiedades y, con `-Psalud360.test.hc.odontologia=<url local>
    -Psalud360.test.hc.odontologia.token=<token médico> -Psalud360.test.hc.odontologia.token.admin=<token admin>
    -Psalud360.test.hc.odontologia.dni=<DNI de prueba>`, recorre perfil, cartera, vínculo por DNI, historia, un archivo y
    leer/guardar una licencia (devolviéndola a su valor), en verde con `--rerun`; los conteos de la base quedan iguales
    salvo la licencia restaurada; sin tokens ni datos reales en el repo.
  - Hecha (2026-11-21, sin commit). `core/data/src/jvmTest/.../repos/HcOdontologiaE2ETest.kt` (perfil con número de
    turnos y licencia, cartera, `vinculoPorDni`, `OdontologiaBackend.traerConsultas` sin `dirty`, `archivoDeRadiografia`
    bajado y guardado, y con el token de administrador `AdminRepository.licenciasDeOdontologia`/
    `guardarLicenciaDeOdontologia` cambiando el importe y restaurándolo, sin tocar la tabla `licencia`); 4 propiedades
    nuevas en `core/data/build.gradle.kts`. Sin propiedades se saltea (1 test, verde, «no se corre»). Una corrida contra
    las copias locales: verde (1 test, 0 fallas, ~2,8 s), con tokens de prueba del turnos local (borrados:
    `salud360_tokens` volvió a 31) y, en `hc_odontologia`, médico de prueba con número 43, licencia vigente, DNI inventado
    en el paciente 1 y una radiografía insertada apuntando a un archivo existente; todo restaurado (incluidos
    `updated_at` de la licencia y `AUTO_INCREMENT` de `radiografias`): base y disco iguales antes/después con el método de
    T3. `:core:data:jvmTest --rerun` 3006, 0 fallas.
- [ ] **T21. Prueba manual.** RF-2, RF-26, RF-28, RF-41b, RF-42, RF-45 a RF-47c, RF-50b, RF-54, RF-54b, RF-60, RF-61, RNF-1, RNF-2
  - Hecho cuando: el usuario (o el reviewer) pasó, con `devWeb` y un teléfono contra las copias locales, la lista: la
    secretaria no ve odontología; médico vinculado con un paciente de prueba ve las cinco secciones de la web en solo
    lectura; lo cargado con la 101 no se ve y sigue en la base; consultas «En curso»; «Nueva consulta» abre la vista y al
    salir no queda nada; montos con decimales; radiografía imagen y ZIP; paciente sin ficha, con dos fichas y fuera de
    la cartera; licencia vencida y sin fila; sin conexión; panel de licencias; la web de odontología sigue igual.
  - **Pendiente del usuario.** Lista única con todo lo que quedó para probar a mano de T14 a T20 (incluida la parte a mano
    de T19). Solo contra las copias locales; datos inventados; sin credenciales (usar los usuarios de prueba del turnos
    local: la médica de prueba `medicos.id` 43, una secretaria y un administrador).

    **Preparación**
    1. MAMP prendido (Apache :8888, MySQL :8889) con turnos local (`TurnosOnlineBB/TurnosImage`, rama
       `salud360-odontologia`) y la API de odontología local (`HCPediatria/public_html/odontologia/odontologia`, rama
       `salud360-api`; su `.env` con `SALUD360_TOBB_URL` al turnos local). API:
       `http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php/api/salud360/...`.
    2. En turnos local: la médica 43 con `odontologia` habilitada y «Paciente Prueba» (DNI 99000999, `pacientes.id` 24728)
       en su lista de pacientes de la app. Tener a mano otro paciente suyo con un DNI válido que **no** tenga ficha en
       odontología (para «sin ficha»).
    3. Escenario de `hc_odontologia`: scripts **fuera del repo** en `/tmp/salud360-odontologia-prueba/` (ver su
       `LEEME.txt`). `./preparar.sh` saca la foto de antes, copia una PNG y un ZIP inventados a
       `<odontologia>/public/radiografias/` y deja: el usuario médico de prueba de la web (`users.id` 3) con
       `medico_id_tobb` 43, su licencia vigente, una ficha activa «Paciente Prueba» DNI 99000999 asignada a él, y datos
       inventados en las cinco secciones (alerta SI, odontograma, 2 filas de plan, 3 de trabajo realizado con decimales y
       saldo final -250,50, radiografía PNG y ZIP, una consulta cerrada y una en curso). `escenarios-extra.sql` trae los
       bloques de error, cada uno con su «Volver». Al final, `./restaurar.sh` deshace todo y compara base y disco con la
       foto de antes (tiene que decir «igual que antes» en los dos). `/tmp` se borra al reiniciar la Mac.
    4. App: `./gradlew devWeb` (http://localhost:8080) y, para el teléfono, `./gradlew devAndroid -PdevHost=<ip de la Mac>`
       y el iPhone desde Xcode (`iosApp`) contra la misma IP. Si la sesión venía de otro entorno, cerrar sesión.

    **1. Ingreso y roles**
    - [ ] Entrar como la médica 43: entra sin aviso (licencia vigente). Con el bloque 4 de `escenarios-extra.sql` (por
          vencer) entra con el aviso de licencia por vencer; con el bloque 3 (vencida) o el 5 (sin fila), lo que piden
          RF-30 a RF-32 (motivo de licencia, sin datos de odontología).
    - [ ] Entrar como secretaria: no ve odontología en ningún lado.

    **2. Lista de pacientes (médica 43)**
    - [ ] Aparecen los pacientes de su cartera de odontología (sumados a los de turnos), entre ellos «Paciente Prueba».
    - [ ] Con la API de odontología apagada (o el bloque 6, médico no vinculado): arriba de la lista sale el motivo
          nombrando «Odontología» y la lista sigue con los pacientes que ya estaban (RF-28).

    **3. HC de odontología del paciente**
    - [ ] «Paciente Prueba»: lista «Consultas (2)» solo con las de la web de la médica, de la más nueva a la más vieja,
          fecha dd/mm/aaaa en hora de Argentina (20/11/2026 «En curso» y 14/10/2026), cada una con «Ver» (RF-41).
    - [ ] No aparece ningún aviso de la HC general (p. ej. «Este paciente todavía no está vinculado…»).
    - [ ] Lo cargado con la 101 en el dispositivo (si había) no se ve, no se ofrece para continuar y sigue en la base
          (RF-51 a RF-53); una consulta de la 101 abierta por una ruta guardada muestra «Esta consulta no está disponible
          mientras la historia clínica se consulta desde la web» y «Volver».
    - [ ] «Actualizar» vuelve a traer aunque no haya pasado el minuto; abrir y cerrar la HC dentro del minuto no pide de
          nuevo (RF-61).
    - [ ] Sin conexión (red cortada o MAMP apagado): se sigue viendo lo ya traído y arriba «Historia clínica de
          Odontología: sin conexión…» con «Reintentar» y «Lo ya traído de la web se sigue viendo.»; nunca «Todavía no hay
          consultas…» cuando hubo error (RF-60). Turnos local apagado con odontología prendida: «turnosonlinebb no está
          disponible…».
    - [ ] Paciente sin ficha (el otro paciente del paso 2 de preparación): «No hay una ficha de odontología con el DNI …
          en tu cartera de la web», sin datos de odontología (RF-24, RF-26).
    - [ ] Dos fichas con el mismo DNI (bloque 1, con el dispositivo sin vínculo guardado): «Hay más de una ficha…»
          (RF-25).
    - [ ] Fuera de la cartera (bloque 2) y «Actualizar»: «Este paciente ya no está vinculado con una ficha de tu cartera
          de odontología de la web» y dejan de verse sus datos (RF-29c).
    - [ ] La web de odontología (A) se ve igual que antes para ese paciente (solo mirar, no editar).

    **4. Consulta de la web abierta («Ver»)**
    - [ ] Cabecera: la fecha, «De la web», «En curso» (solo la del 20/11), el candado con «Solo lectura» y debajo «La
          historia clínica de odontología se puede consultar; la carga se hace en la web por ahora» (RF-41b, RF-50b). Sin
          «Guardar y cerrar consulta» ni «Anular».
    - [ ] Las cinco secciones (empiezan cerradas): alerta SI con su descripción; odontograma con tilde y «rr» en 16, «d»
          en 21, caras y cruces en 16, 36 y 46, «6 meses» y el plan; plan con «Limpieza (prueba)» pendiente y «Extracción
          48 (prueba)» completada; trabajo realizado con 1500,50 / 1000,00 / 751,00 y saldos 1500,50 · 500,50 · -250,50 y el campo
          «Saldo» -250,50 (RF-42, RF-44b). Nada se puede cargar, editar, marcar, borrar ni subir (RF-50).
    - [ ] Radiografías: la PNG aparece con su miniatura recién al mostrarse, «Panorámica (prueba)», su descripción y la
          fecha y hora de carga en Argentina (14/10/2026 10:00); tocarla la abre grande (RF-45, RNF-2). El ZIP aparece con
          ícono, su nombre original «estudio-prueba.zip», título y fecha (20/11/2026 10:15) (RF-46).
    - [ ] Abrir el ZIP: en la web se descarga al equipo; en Android se abre con el visor del sistema (y sin una app que
          abra ZIP sale «No hay una aplicación para abrir este archivo en el dispositivo»); en iPhone aparece el menú «Abrir
          en…» (o el mismo aviso si no hay app) (RF-46, RF-47c).
    - [ ] Volver a abrir la consulta sin red: la PNG ya bajada se sigue viendo. Moviendo a mano la PNG fuera de la carpeta
          (bloque 7) en una instalación que todavía no la bajó: «No se pudo traer el archivo» con «Reintentar», que la trae
          al volver a ponerla (RF-47). Sin espacio (RF-47b): solo cubierto por tests.

    **5. «Nueva consulta»**
    - [ ] En la HC de «Paciente Prueba» (y también desde «Nueva consulta» de la ficha del paciente) abre la vista de
          solo lectura: «Historia clínica de odontología», la fecha de hoy, «Solo lectura» sin «De la web» ni «En curso»,
          el aviso y las cinco secciones (RF-54).
    - [ ] «Volver»: la lista de consultas sigue con 2, no hay «Consulta en curso» y nada nuevo en la base del dispositivo
          ni en `consultas` de `hc_odontologia` (RF-54).
    - [ ] Con el paciente sin ficha o sin conexión: la vista muestra arriba el motivo y las secciones con lo ya traído o
          vacías (RF-54b).

    **6. Panel de licencias (administrador, parte a mano de T19)**
    - [ ] Pestaña «Licencias»: al final, la sección «Odontología» con la médica 43, «Vigente», Vence 31/12/2027, Aviso
          desde 01/11/2027 e importe 100 (RF-35).
    - [ ] Cambiar «Vence» y «Activa»: aviso «Licencia de odontología guardada» y en `hc_odontologia.medico_licencias` quedó
          el cambio (RF-36). Con la API de odontología apagada: «No se pudo guardar la licencia de odontología: …» y la
          tarjeta no cambia. La licencia de pediatría de la misma médica (si tiene) no cambia.
    - [ ] Con el bloque 6 (no vinculada o vinculada dos veces): la médica aparece «Sin vínculo» con el motivo y sin
          controles (RF-37). Con dos filas de licencia (agregar a mano una segunda fila para el usuario 3; la borra
          `restaurar.sh`): «Tiene 2 licencias en la web; se usa la primera».

    **7. Cierre**
    - [ ] `./restaurar.sh` dice «igual que antes» para la base y para el disco.

## E6 — Cierre

- [ ] **T22. Documentación y pasos de producción.** —
  - Hecho cuando: `md/API_SALUD360_ODONTOLOGIA.md` y el plan reflejan lo implementado; queda escrita (no ejecutada) la
    lista de producción en el orden del plan §8 (incluidos sincronizar el repo de odontología con producción antes de
    subir la API, confirmar la ruta exacta en `https://odontologia.hclinicadigital.com/` y recién ahí agregar
    `salud360.entorno.release.hc.odontologia`); se proponen al usuario las líneas para `AGENTS.md` y
    `docs/trabajo-por-historia-clinica.md` (odontología con API de solo lectura) y se actualiza `memoria/odontologia.md`.
  - **Parcial: falta T21** (2026-11-21, sin commit). Hecho: `plan.md` §8.1 (pasos de producción en orden, no ejecutados,
    con riesgos) y §8.2 (cómo quedó implementado: desvíos aprobados de T12 a T20); `memoria/odontologia.md` y una línea
    transversal en `MEMORY.md`; propuestas (sin editar) para `AGENTS.md` (`:especialidades:odontologia:jvmTest` en la lista
    de tests) y `docs/trabajo-por-historia-clinica.md` (odontología como HC con API de solo lectura).
    `md/API_SALUD360_ODONTOLOGIA.md` vive en el repo de odontología (A) y ya refleja la API (T7); no se tocó.
    Batería final con `--rerun` en verde (ver memoria).
