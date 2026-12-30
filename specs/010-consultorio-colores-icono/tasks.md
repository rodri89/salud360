# Tareas 010 — Colores e ícono del consultorio

Estado: segunda versión (2026-12-23): 13 tareas en una sola entrega. Plan en `plan.md`; dependencias en §13.
**Avance (2026-12-23): T1 a T12 hechas en código (sin commit); T13 a medias: tests, phpunit, build web de desarrollo y la
parte de M1 a M3, M6 y M7 que no necesita pantalla, verificadas contra la copia local de turnos; falta la prueba manual
(navegador, Xcode, Android) y la validación del reviewer.**
**2026-12-29 (cambio después de la aprobación, autorizado por el usuario):** commit local del trabajo (`d76f855`), merge de
`origin/main` publicado (`6295251`) y renumeración de la migración local de `11.sqm` (v11 → v12) a `13.sqm` (v13 → v14), con
el mismo contenido, porque `main` publicó la `12.sqm` de la spec 011 (esquema v13). Donde estas tareas dicen `11.sqm` o v12,
hoy es `13.sqm` o v14. Detalle en T5. Después del merge y la renumeración: `./gradlew :core:data:jvmTest
:core:crecimiento:jvmTest :core:ui:jvmTest :especialidades:clinica:jvmTest :especialidades:pediatria:jvmTest
:especialidades:odontologia:jvmTest --rerun --continue` → `BUILD SUCCESSFUL` (core:data 4134, crecimiento 6, ui 30, clinica 39,
pediatria 11, odontologia 247; 0 fallas) y `:composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain
:composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev` → `BUILD SUCCESSFUL`. T14 todavía no empezó.

Las tareas van en orden. Cada una se termina con los tests en verde y se marca acá con su resultado.

**Dependencias:**
- **Turnos:** T1 → T2 → T3.
- **App:**
  - T4 → T5 → T6 → T7;
  - T7 → T8 (tema) y T7 → T9 (lógica del panel);
  - T10 (selectores) solo depende de T4;
  - T11 (pantalla del editor) necesita T9 y T10;
  - T12 (login web) necesita T6, T7 y T8.
- **Cierre:** T13 necesita todo, con T2 y T3 andando en la copia local de turnos.

T4 puede empezar en paralelo con T1.

**Cambio del 2026-12-28 (editar el consultorio completo; plan §14), tareas T14 a T22, en borrador:**
- **Turnos:** T14, independiente de las demás.
- **App:**
  - T15 → T16 → T17;
  - T15 y T17 → T18;
  - T17 → T19;
  - T20 no depende de nada;
  - T21 necesita T18, T19 y T20.
- **Cierre:** T22 necesita todo y a T14 andando en la copia local.
- T13 sigue abierta con su lista. Si se prueba después de T21, donde T13 dice «Estilo e ícono» va «Editar». T13 y T22 se
  pueden hacer en la misma sesión, pero se marcan por separado.
- **Sin migración.** Sin dependencias nuevas.

**Convenciones:**
- Tests de la app: `./gradlew :core:data:jvmTest` (en Windows `.\gradlew`); uno solo con `--tests '*Nombre*'`.
- Tests de turnos, en `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`:
  `PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit --testsuite Unit`.
- En turnos no se pushea nada: pushear a `main` despliega producción.

## Turnos (repo aparte, copia local)

- [x] **T1. [turnos] Reglas puras del estilo, del ícono y de «publicado».** RF-7, RF-8, RF-17, RF-41 (servidor), D3,
      D10, D17
  - **Resultado (2026-12-23):** rama `feature/consultorio-estilo-api` en `0b931f5`, comprobada antes de tocar nada.
    Los tres tests estuvieron en rojo (137 errores por clase inexistente) y quedaron en verde. phpunit `--testsuite Unit`:
    `OK (504 tests, 1086 assertions)` (antes 360; los existentes no cambiaron). `php -l` limpio en los seis archivos.
    **Sin commit:** el coordinador pidió no commitear en esta corrida; los archivos quedan sin seguimiento en turnos.
  - Decisiones chicas (no estaban en el plan): `validarCuerpo` ignora las claves de más y devuelve las seis en el orden
    de la web; `configParaRespuesta` acepta también el array del accesor de `App\Consultorio`, y el texto JSON `null`
    cuenta como sin estilo propio (el `[]` que guarda la web con el formulario vacío da `{}`);
    `nombreDeArchivo(id, segundos, azar, tipo)` lleva el tipo como cuarto parámetro (de ahí sale `.png` o `.jpg`) y del
    azar solo quedan letras y números; `tipoPorFirma` devuelve las constantes `PNG`, `JPEG` u `OTRO`; `motivo` da
    `imagen_danada` a un archivo vacío y a cualquier error de subida que no sea de tamaño; `nombreSeguro` devuelve el
    nombre o null (también rechaza `\` y el byte nulo); `publicado` acepta listas o la configuración cruda.
  - **Precondición:** el usuario ya creó `feature/consultorio-estilo-api` desde `origin/main` (`0b931f5`). Antes de
    tocar nada, se comprueba con `git branch --show-current` y `git log -1 --format=%H` (`0b931f5` o un descendiente).
    Si no, se para y se avisa.
  - `app/Services/Salud360/EstiloConsultorioReglas.php`, `IconoConsultorioReglas.php` y `ConsultorioPublicadoReglas.php`
    (plan §3.1).
  - Sus tres tests en `tests/Unit/`, primero en rojo.
  - Hecho cuando:
    - phpunit `--testsuite Unit` queda en verde, con los tres tests nuevos (que primero estuvieron en rojo) y sin cambios
      en los existentes;
    - `php -l` pasa limpio en cada archivo;
    - hay un commit local, sin push.

- [x] **T2. [turnos] Pedidos con sesión: estilo, subir/quitar/pedir el ícono y `config` + `foto` en los catálogos.**
      RF-1, RF-2, RF-11 a RF-13, RF-18 a RF-21, RF-46, RF-48, RF-49, RF-51 (servidor)
  - **Resultado (2026-12-23):** tests primero (rojo: 20 errores y 3 fallas), después en verde. `vendor/bin/phpunit` (las
    dos suites): `OK (527 tests, 1125 assertions)` (Unit 526, Feature 1). `php -l` limpio; `route:list` muestra las 4
    rutas. curl contra la copia local sobre un consultorio inventado (`Prueba Spec010 Inventado`, el siguiente id libre),
    todo como pide el «Hecho cuando»: estilo 200/403/404/409/422 con `campo` (color, letra, sin `estilo`) y 401 sin token;
    PNG y JPEG 200, el archivo guardado mide 300 × 300 (`sips`) y `foto` cambia; GIF → `imagen_tipo`, 3 MB →
    `imagen_grande`, 5000 px → `imagen_dimensiones`, firma con ceros / PNG y JPEG truncados → `imagen_danada`, sin
    `icono` → `imagen_danada`; quitar → `consultorio_sin_foto.png` (idempotente, sin tocar `updated_at` la 2.ª vez);
    `GET icono` 200 (mismos bytes, `image/jpeg`, `private, max-age=86400`; también con el consultorio inactivo) /
    `sin_icono` / `icono_no_encontrado` / `consultorio_no_encontrado`; el estilo no cambió `foto`, ni al revés;
    `catalogos` y `consultorios-admin` traen `config` en todas las filas. La página web del consultorio inventado
    (`consultorio=Spec010`) trae en el HTML los colores, `Georgia, serif` y el ícono subido; **la vista en el navegador
    no se pudo hacer** (sin navegador en la sesión): queda para el usuario. Tokens borrados; consultorio de prueba
    desactivado; `CHECKSUM TABLE` de `consultorios` sin la fila de prueba = el de antes. Doc en `md/API_SALUD360.md`.
    **Sin commit** (lo decide el usuario).
  - **Queda en la copia local, para limpiar cuando ya no haga falta** (T3 puede usarla como «inactivo»): la fila del
    consultorio inventado (`DELETE FROM consultorios WHERE id = <id> AND nombre = 'Prueba Spec010 Inventado'` y volver
    el `AUTO_INCREMENT`) y su archivo `public/images/consultorios/c<id>_*.png`, que aparece sin seguimiento en
    `git status` de turnos: **no commitearlo**.
  - Decisiones chicas: helpers puros nuevos con test (`ConsultoriosReglas::delCatalogo`,
    `EstiloConsultorioReglas::paraLaColumna`, `IconoConsultorioReglas::motivoSinArchivo`, `mensaje`, `codigoAlPedir`,
    `rutaRelativa`, `rutasCandidatas`, `esImagen`); el test viejo de `fila` se amplió con `foto` y `config`. Orden de
    los chequeos: permiso → existe → activo → cuerpo o imagen. Si Intervention no puede abrir la imagen (pasó
    `getimagesize` pero está rota) → `imagen_danada` sin guardar nada. Unos bytes al azar detrás de una firma PNG pueden
    dar `imagen_dimensiones` (`getimagesize` lee un IHDR inventado): se acepta, el orden de `motivo` es el del plan.
    `GET icono` solo sirve lo que `finfo` reconoce como `image/*`. `leerIcono` queda `public static` en el controlador
    para que lo use el ícono público de T3.
  - `ConsultorioEstiloController` y las 4 rutas en `routes/api.php`.
  - `config` en `CatalogoController@index`; `foto` y `config` en `ConsultoriosReglas::fila`.
  - Sección en `md/API_SALUD360.md` (plan §3.2).
  - Hecho cuando:
    - phpunit `Unit` está en verde y `php artisan route:clear` y `route:list` muestran las rutas nuevas;
    - con tokens de prueba de admin y de médico, sobre un **consultorio inventado** creado para la prueba, curl da:
      - estilo 200 / 403 / 404 / 409 (inactivo) / 422 con `campo`;
      - ícono PNG y JPEG 200 (el archivo guardado mide 300 × 300 y `foto` cambia), GIF → `imagen_tipo`, 3 MB →
        `imagen_grande`, 5000 px → `imagen_dimensiones`, bytes rotos → `imagen_danada`;
      - quitar → `consultorio_sin_foto.png`;
      - `GET icono` 200 / `sin_icono` / `icono_no_encontrado` / `consultorio_no_encontrado`;
      - el estilo no cambia `foto`, ni al revés;
    - la página del consultorio inventado en la web de turnos local se ve con esos colores y ese ícono;
    - quedan desactivado el consultorio de prueba y borrados los tokens;
    - `CHECKSUM TABLE consultorios` y los conteos quedan como estaban, salvo la fila de prueba;
    - hay un commit local.

- [x] **T3. [turnos] Consulta pública e ícono público del login.** RF-40, RF-41, RF-43, RF-43b (servidor), D19, D20,
      datos sensibles
  - `ConsultorioPublicoController` en `/api/salud360/publico/consultorios/{id}` y `.../icono`, fuera del grupo
    `salud360`, con `throttle.publico:60,1,login_consultorio`.
  - El 429 `limite` de estas dos rutas lo arma `app/Exceptions/Handler.php`, solo para `api/salud360/publico/*`
    (opción 2, elegida por el usuario el 2026-12-23; ver el estado más abajo).
  - Documentación en `md/API_SALUD360.md` (plan §3.3).
  - Hecho cuando:
    - phpunit `Unit` está en verde;
    - curl **sin token** y con `Origin: http://localhost:8080` da:
      - 200 con solo `id`, `nombre`, `estilo` e `icono_version` para uno publicado, y `Access-Control-Allow-Origin: *`
        sin `Allow-Credentials`;
      - el **mismo cuerpo** 404 `consultorio_no_disponible` para inexistente, inactivo y activo oculto no publicado
        (comparados con `diff`);
      - el pedido 61 en un minuto, alternando consulta e ícono, responde 429 `limite`;
      - una ruta inexistente da 404 sin `codigo`;
    - hay un commit local.
  - **Resultado final (2026-12-23): hecha.** El usuario eligió la opción 2 de abajo.
    - `app/Exceptions/Handler.php`: si es un `ThrottleRequestsException` y
      `ConsultorioPublicadoReglas::esRutaDelLogin($request->path())`, responde `429` con `cuerpoDeLimite()`
      (`{ok: false, mensaje, codigo: "limite"}`, el formato de `Salud360Controller::error`) y los encabezados del límite.
      Si no, sigue como antes (`parent::render`).
    - Tests primero (rojo: 15 errores; rutas del login, el resto de la aplicación, entre ellas `api/publico/...`,
      `api/salud360/publico` a secas y un prefijo parecido, y el cuerpo). phpunit completo: `OK (551 tests, 1151 assertions)`.
    - curl sin token, en un mismo minuto y sobre el 16 inactivo (sin tocar la base):
      - pedidos 1 a 60 alternando consulta e ícono → 404 `consultorio_no_disponible` (también cuentan);
      - pedido 61 → `429 {"ok":false,"mensaje":"Hiciste demasiados intentos seguidos. …","codigo":"limite"}`, con
        `Retry-After`, `X-RateLimit-*` y `Access-Control-Allow-Origin: *`;
      - enseguida, `api/publico/consultorios/18` (Espacio Moreno), `api/salud360/catalogos` y
        `api/salud360/medicos/1/foto` → el 429 genérico de Laravel, sin `codigo`, con las mismas primeras líneas que el
        429 de antes del cambio; sin `Accept: application/json`, sigue el 429 en HTML;
      - ruta inexistente del login → 404 sin `codigo`.
    - Base (`CHECKSUM TABLE consultorios` y los tokens) y `.env` iguales a antes. Sin commit (lo decide el usuario).
  - **Estado anterior (2026-12-23), conservado como historial: implementada, SIN marcar porque fallaba un punto del
    «Hecho cuando»; faltaba una decisión del usuario.**
    - Hecho: `ConsultorioPublicoController` y sus 2 rutas; `ConsultorioPublicadoReglas::disponible`, `noDisponible` y
      `paraLaConsulta` con tests (primero en rojo: 9 errores); doc en `md/API_SALUD360.md`. phpunit completo:
      `OK (536 tests, 1136 assertions)`.
    - curl sin token, con `Origin: http://localhost:8080`, sobre el consultorio inventado (id 16):
      - publicado → 200 con solo `id`, `nombre`, `estilo` e `icono_version`;
      - `Access-Control-Allow-Origin: *` sin `Allow-Credentials`, también en el preflight;
      - ícono 200, mismos bytes, `image/png`;
      - `sin_icono` e `icono_no_encontrado`;
      - inexistente, inactivo y activo oculto no publicado (consulta e ícono, 6 cuerpos) idénticos con `diff`;
      - ruta inexistente → 404 sin `codigo`;
      - pedidos 1 a 60 → 200.
    - **Lo que falla:** el pedido 61 da 429, pero con el cuerpo genérico de Laravel (`Too Many Attempts.`, sin
      `codigo: limite`). Lo corta el `throttle:60,1` del grupo `api` (todas las rutas de `routes/api.php`): corre antes
      que `throttle.publico` y tiene el mismo tope de 60, así que siempre llega primero. El plan §3.3 da por hecho que
      «ya lo arma `PublicoThrottle`», y eso no pasa. A la API pública actual (`lectura`, 60) le pasa lo mismo.
    - **Opciones** (no implementé ninguna):
      1. aceptar el 429 sin `codigo` y corregir el «Hecho cuando» y el plan: la app (T12) igual trata cualquier 429
         como RF-42;
      2. que `app/Exceptions/Handler.php` responda `{"ok":false,"codigo":"limite",…}` a un
         `ThrottleRequestsException` solo en `api/salud360/publico/*`. Son unas líneas, pero toca un archivo global que
         no está en el plan.

## Salud 360 (este repo)

- [x] **T4. Reglas puras: color, contraste, imagen, consultorio del tema y parámetro del link.** RF-2, RF-3, RF-7,
      RF-8, RF-10, RF-16, RF-17, RF-22, RF-24, RF-26 a RF-29, RF-33, RF-35, RF-36, RF-38, RF-39, D8, D17
  - **Resultado (2026-12-23):** paquete `com.salud360.core.data.consultorio` (commonMain) con los cuatro archivos y sus
    cuatro tests en commonTest. Tests primero (rojo por compilación: referencias sin resolver), después en verde:
    `EstiloReglasTest` 26, `IconoReglasTest` 13, `TemaReglasTest` 14, `LinkDelConsultorioTest` 5.
    `./gradlew :core:data:jvmTest :core:data:compileKotlinWasmJs`: `BUILD SUCCESSFUL`, 3586 tests sin fallas.
    Sin dependencias nuevas, sin tocar código existente. Sin commit.
  - Decisiones chicas (no estaban en el plan):
    - `estiloInformadoDe(obj, clave = "config")`: la consulta pública del login trae el estilo en `estilo` (T12 pasa
      `clave = "estilo"`). Un `config` que no es objeto ni null cuenta como estilo a medias (como el `{}` de turnos), nunca
      como «sin estilo propio»; un valor que no es texto (p. ej. un número) es inválido, como `is_string` en turnos.
    - `normalizarColor` no recorta espacios (igual que turnos); si el editor quiere recortar, lo hace la pantalla.
    - `valoresDelFormulario(SinDato)` da los valores por defecto sin leyenda ni aviso (la spec no tiene texto para eso).
    - Los textos de RF-17 son los de `IconoConsultorioReglas::mensaje` (con punto final y la sugerencia en el de tipo);
      `MotivoDeIcono.porCodigo` traduce los códigos de turnos (para T7/T9, RF-19).
    - `contraste` y `textoSobre` devuelven null con un color inválido; `avisosDeContraste` saltea los pares con un color
      inválido (ese campo ya muestra RF-8). `textoSobre` elige blanco si empatan. Luminancia WCAG 2.x (umbral 0,03928).
    - `temaDeLaApp` recibe `ConsultorioParaElTema(id, nombre, estilo: EstiloInformado, icono)` (el `Consultorio` todavía
      no tiene los campos: T5) y devuelve `TemaDeLaApp(colores: ColoresDelTema, cabecera: CabeceraDeLaBarraLateral)`;
      `null` en un color = el de la app. Subtítulo sin nombre de usuario = solo el rol. `consultorioDelTema` descarta
      ids `0` o vacíos y repetidos.
    - `leerParametroConsultorio` decodifica como formulario (`+` = espacio); `?consultorio` sin `=` cuenta como vacío
      (borra); un `%` mal formado o UTF-8 roto es inválido; el nombre del parámetro distingue mayúsculas.
  - `core/data/.../consultorio/EstiloReglas.kt`, `IconoReglas.kt`, `TemaReglas.kt` y `LinkDelConsultorio.kt`
    (plan §5).
  - `temaDeLaApp` distingue lo que va en la cabecera de la barra lateral (ícono, título, subtítulo) de los colores que
    también toma la barra inferior.
  - Tests en commonTest, primero en rojo:
    - `EstiloReglasTest`;
    - `IconoReglasTest`: PNG y JPEG chicos armados en el test, HEIC, WebP, GIF, 2 097 153 bytes, 4097 px, cabecera rota;
    - `TemaReglasTest`;
    - `LinkDelConsultorioTest`: `007`, `+5`, `5.0`, ` 5`, `abc`, `99999999999`, repetido, `0`, vacío.
  - Hecho cuando:
    - `./gradlew :core:data:jvmTest` está en verde con los cuatro tests nuevos;
    - compila `:core:data:compileKotlinWasmJs`.

- [x] **T5. Migración `11.sqm` y modelo: el consultorio guarda el estilo y el ícono, y ningún catálogo los borra.**
      RF-32, RF-46, RF-50
  - **Renumerada (2026-12-29):** la migración es ahora `13.sqm` (v13 → v14), mismo contenido (`git mv`); los tests que fijan la
    versión pasan a 14, `quitarColumnasDeLaV12` pasa a `quitarColumnasDeLaV14` (y `COLUMNAS_DE_LA_V12` a `COLUMNAS_DE_LA_V14`)
    y `MigracionEstiloConsultorioTest` arma una base v13 (con las tablas de la 011) que migra a v14. El test de la 011
    (`MigracionFichasAntecedentesTest`) quita también las columnas de la 13 en sus bases v11 y v12.
  - **Resultado (2026-12-23):** precondición cumplida (el usuario confirmó con `git ls-tree` que `11.sqm` no existía en
    ninguna rama). `11.sqm` (v11 → v12, 8 columnas al final de `consultorio`, una sentencia por columna) y el mismo
    `CREATE TABLE` en `Turnos.sq`; consultas `guardarEstiloConsultorio`, `guardarIconoConsultorio`, `rutasDeIconos` y
    `borrarEstilosEIconos` (ninguna toca `dirty` ni `updated_at`). `Consultorio` suma los 8 campos al final con valores
    por omisión, las constantes de estado (`ESTILO_*`, `ICONO_*`) y `conEstiloEIconoDe(previo)`; `Mappers.kt` al día.
    Los cuatro caminos la usan: `AgendaTurnosOnline.guardarDeTurnos` (catálogo del administrador, alta y
    activar/desactivar), el alta de desconocidos de `sincronizarAdministracion`, `TurnosImportador.importarConsultorio` y
    `server/TurnosBridge.kt`. Tests primero (rojo por compilación), después en verde: `MigracionEstiloConsultorioTest` 7 y
    `CatalogoConservaEstiloTest` 8. Los 6 tests de base vieja suman `quitarColumnasDeLaV12` (ayudante nuevo
    `repos/BaseVieja.kt`) y sus aserciones de versión pasan a 12; también las dos que fijaban la versión
    (`AdjuntosPropiosTest`, `LimpiezaCatalogo007Test`). `./gradlew :core:database:allTests :core:data:jvmTest`:
    `BUILD SUCCESSFUL`, `core:data` 3601 tests sin fallas (`core:database` no tiene tests). Compilan
    `:core:data:compileKotlinWasmJs`, `:server:compileKotlin`, `:features:admin:compileKotlinJvm`,
    `:composeApp:compileKotlinWasmJs` y `:composeApp:compileAndroidMain` (`-Pentorno=dev`). Sin commit.
  - Decisiones chicas: `conEstiloEIconoDe` vive en `core/model` (como método de `Consultorio`) para que la use `:server`;
    copia también la `foto` vieja (como hacían esos caminos). `:server` no tiene tests: su camino queda cubierto por el
    test de `conEstiloEIconoDe` y la compilación. `SyncAdapters.completos` (solo lo usa `:server`) aplica el modelo
    serializado entero, así que no pierde campos; el `SyncEngine` de la app no toca consultorios. `rutasDeIconos` y
    `borrarEstilosEIconos` incluyen las filas borradas (los archivos hay que borrarlos igual). Ojo para T10/T12: en este
    repo la compilación Android de `composeApp` es `:composeApp:compileAndroidMain` (no existe `compileDebugKotlinAndroid`)
    y `composeApp` no tiene target jvm.
  - **Ojo:** una base v12 del navegador no vuelve atrás: una app v11 servida en :8080 la descarta y la recrea vacía.
  - **Precondición:** el usuario confirmó que `11.sqm` está libre en todas las ramas (plan §4.1). Sin esa confirmación
    no se empieza. Si el número está ocupado, se para y se pregunta.
  - `11.sqm` (8 columnas al final) y el `CREATE TABLE` de `Turnos.sq` con las columnas nuevas.
  - Consultas nuevas: `guardarEstiloConsultorio`, `guardarIconoConsultorio`, `rutasDeIconos` y `borrarEstilosEIconos`.
  - `Consultorio` con los campos al final, con valores por omisión, y `Mappers.kt`.
  - `conEstiloEIconoDe(previo)` en `AgendaTurnosOnline.guardarDeTurnos`, en el alta de desconocidos de
    `sincronizarAdministracion`, en `TurnosImportador.importarConsultorio` y en `server/TurnosBridge.kt` (plan §4.3).
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `MigracionEstiloConsultorioTest` (una base v11 migra a v12 sin perder
      datos, con `estilo_estado = 0` e `icono_estado = 0`), los tests de base vieja pasados a v12 y
      `CatalogoConservaEstiloTest` (cada uno de los cuatro caminos deja intactos los colores, el tipo de letra y el
      ícono guardados);
    - compilan `:server:compileKotlin` y `:composeApp:compileKotlinWasmJs`.

- [x] **T6. Red: bytes, multipart y pedidos públicos sin credenciales en `TurnosOnlineClient`, y `foto` en los DTO.**
      RF-4, RF-18, RF-40, RF-43, RF-49, RF-51 (transporte)
  - **Resultado (2026-12-23):** `TurnosOnlineClient` suma `tobbBytes`, `tobbMultipart`, `publicoGet` y `publicoBytes`;
    `tobb` se partió en `pedir` (con o sin credenciales; normaliza la red a `TobbException(0, "red")`) y `leerJson` (el
    manejo de errores de siempre, sin cambios de comportamiento). Tipo nuevo `RespuestaDeBytes` (`Bytes(bytes, tipo)` /
    `Fallo(status, codigo, mensaje)`). `foto: String? = null` en `TobbConsultorio` y `TobbConsultorioDelAdmin`. Test primero
    (rojo por compilación), después `TurnosOnlineClientBinarioTest` 9 en verde. `./gradlew :core:data:jvmTest
    :core:data:compileKotlinWasmJs :server:compileKotlin :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain
    -Pentorno=dev`: `BUILD SUCCESSFUL`, `core:data` 3610 tests sin fallas. Sin commit.
  - Decisiones chicas: `tobbBytes`/`publicoBytes` no lanzan (devuelven `Fallo`, también con la red caída y si se corta la
    descarga); `tobbMultipart`/`publicoGet` lanzan `TobbException` como `tobb`. El `413` llega como `TobbException(413,
    null)`: traducirlo a `imagen_grande` queda para T7 (plan §3.2), igual que leer el `codigo` de los 404. El multipart
    manda la parte como `application/octet-stream` y reemplaza comillas, barras y saltos de línea del nombre (turnos no
    lo usa). `config` no va en los DTO (decisión 4 del plan): se lee del JSON crudo.
  - `tobbBytes` (→ `Bytes` o `Fallo(status, codigo)`), `tobbMultipart` (`submitFormWithBinaryData`), y `publicoGet` y
    `publicoBytes`, que nunca mandan `Authorization` ni `X-Salud360-Token`.
  - `foto: String? = null` en `TobbConsultorio` y `TobbConsultorioDelAdmin`.
  - Hecho cuando `:core:data:jvmTest` está en verde con `TurnosOnlineClientBinarioTest` (servidor HTTP falso local):
    - 200 con bytes;
    - 404 con `codigo` y 404 sin `codigo` se distinguen;
    - 413 y la falla de red se informan;
    - el multipart llega con el campo `icono` y los bytes intactos;
    - los pedidos públicos no llevan ninguno de los dos encabezados aunque haya un token cargado.

- [x] **T7. `EstiloDeConsultorios`: aplicar el catálogo, guardar el estilo, subir/quitar/traer el ícono, refresco del
      tema y cambio de entorno.** RF-4, RF-4b, RF-4c, RF-11 a RF-13, RF-18 a RF-21, RF-30, RF-31, RF-46 a RF-53
  - **Resultado (2026-12-23):** `repos/EstiloDeConsultorios.kt` (nuevo): `aplicarCatalogo`/`aplicarDelCatalogo` (solo las
    columnas del estilo y del ícono, solo de consultorios que ya están; sin `config` o sin `foto` conserva),
    `refrescarIconosDelPanel`, `bytesDelIcono`, `guardarEstilo`/`subirIcono`/`quitarIcono` (en su scope con
    `SupervisorJob`, devuelven `Deferred<AvisoDeEstilo>` y publican en `avisos`), `refrescarParaElTema(sesion,
    ultimoAplicado)` y `limpiarSiCambioElTurnos()` (clave `estilo010.origen`). Tipos `VersionInformada`, `AvisoDeEstilo`,
    `AccionDeEstilo` y `Consultorio.estiloGuardado()`. Ganchos opcionales en `AgendaTurnosOnline` (`estilos = null` por
    omisión): `sincronizarAdministracion`, `traerConsultoriosAdmin`, `crearConsultorio` y `cambiarActivoConsultorio`.
    Registro en `DataModule` (con `getOrNull<ArchivoStore>()`, como las colas). `camposInvalidosDe` (T4) pasó a público.
    Test primero (rojo por compilación), después `EstiloDeConsultoriosTest` 20 en verde. `./gradlew :core:data:jvmTest
    :core:data:compileKotlinWasmJs :server:compileKotlin :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain -Pentorno=dev`: `BUILD SUCCESSFUL`, `core:data` 3630 tests sin fallas (los
    `AgendaTurnosOnline*` sin cambios). Sin commit.
  - Decisiones chicas (no estaban en el plan):
    - Estados del ícono: versión nueva → `0` (pendiente) conservando la ruta de la copia anterior hasta que llegue la nueva
      (RF-4); bajado → `2` y se borra el archivo anterior; GIF/WebP/otro → `3` sin ruta (la copia anterior es de otra
      versión, RF-53); `sin_icono` → `1` y se borra; `icono_no_encontrado`, ruta inexistente, sin red, `500` o no se pudo
      guardar → `4` conservando la copia (se reintenta en el próximo refresco); `consultorio_no_encontrado` → `4` y no se
      vuelve a pedir en esta sesión de la app (en memoria). Se pide si está en `0`/`4`, o en `2` sin el archivo (RF-4c).
    - Guardar el estilo aplica solo el `config` de la respuesta y subir o quitar solo la `foto` (RF-48), aunque la fila
      traiga lo otro. Subir valida antes con `validarIcono` (RF-17: una imagen inválida no se manda) y después baja el
      procesado (RF-18).
    - Textos de los avisos (la spec no los fija todos): ok «Estilo de «X» guardado en turnos.» (también al volver al estilo
      por defecto), «Ícono de «X» guardado en turnos.» y «Ícono de «X» quitado en turnos.» (este último no está en la
      spec); rechazos: «Solo el administrador puede cambiar el estilo o el ícono», «El consultorio «X» ya no existe en
      turnos», ««X» está inactivo: activalo para cambiar el estilo o el ícono», «Turnos no aceptó el valor de <campo>», «Sin
      conexión con turnos: no se cambió nada», «Turnos no pudo guardar el cambio: <mensaje>», los de RF-17 (el `413` →
      `imagen_grande`) y RF-51 para el 404 sin `codigo`.
    - `refrescarParaElTema` recibe `ultimoAplicado` (lo guarda T8 en `TemaDelConsultorio`), no hace nada con el
      administrador y aplica el catálogo a todos los consultorios que vienen, pero baja solo el ícono del consultorio del
      tema.
    - `limpiarSiCambioElTurnos` también limpia cuando no hay origen anotado (primer arranque con esta versión).
  - `repos/EstiloDeConsultorios.kt` (plan §6.2), con su scope propio y `avisos`.
  - Ganchos opcionales en `AgendaTurnosOnline`: los dos catálogos, el alta y activar/desactivar. Registro en
    `DataModule`.
  - Hecho cuando `:core:data:jvmTest` está en verde con `EstiloDeConsultoriosTest` (servidor falso):
    - `config` ausente conserva y `null` = sin estilo propio;
    - la tabla de RF-49;
    - una versión nueva reemplaza la copia en `ArchivoStore` y borra la anterior, y la misma versión no se vuelve a
      pedir;
    - un GIF queda no dibujable y no se vuelve a pedir;
    - guardar, subir o quitar cambian la copia solo con la respuesta, y el estilo no toca el ícono ni al revés;
    - `dirty = 0` siempre;
    - un 404 sin `codigo` da el texto de RF-51;
    - con otro turnos, todo se borra;
    - el pedido sigue y avisa aunque se cancele el scope de quien lo pidió.
  - Los tests viejos de `AgendaTurnosOnline*` siguen en verde sin cambios.

- [x] **T8. Tema de la app: `TemaDelConsultorio`, `Salud360Theme` con los colores del consultorio, cabecera de la barra
      lateral y colores de la barra inferior.** RF-22 a RF-35
  - **Resultado (2026-12-23), código y tests; falta la prueba rápida en `devWeb` (no se pudo hacer en esta sesión: sin
    navegador ni usuario de prueba).**
  - **Movido a T13 (corrección del reviewer, 2026-12-23):** el punto «en `devWeb`, con un médico de prueba, la barra lateral
    muestra la cabecera del consultorio en una ventana ancha y, en una angosta, la barra inferior solo cambia de color» del
    «Hecho cuando» no se hizo y pasa a la prueba manual de T13 (P1). La marca de T8 cubre solo el código y los tests.
    - `core/data`: `repos/TemaDelConsultorio.kt` (`tema` y `consultorioDelTemaId` como `StateFlow` desde la sesión de
      `AuthRepository`, `temaDe(sesion)`, `ultimoAplicado(usuarioId)`; clave `tema010.ultimo.<usuarioId>`, vacío = el estilo
      por defecto). Registro en `DataModule`.
    - `core/ui`: `theme/TemaDeColores.kt` (`TemaDeColores`, `CabeceraDelConsultorio`, `LocalMarca`, `LocalTemaDeColores`,
      `LocalCabeceraDelConsultorio`, `colorDeHex`, `esquemaDeColores`, `marcaDe`, `temaVisible`, `colorSobreMarca`);
      `Salud360Theme(darkTheme, tema)`; `LightColors`/`DarkColors` pasan a `internal` (para el test). `PillButton`,
      `BrandPanel` (cabecera de `Cards`) y la cabecera de `Tables` usan `LocalMarca` y el texto en blanco o negro.
    - `composeApp`: `App.kt` (tema y cabecera desde `TemaDelConsultorio`, ícono leído de `ArchivoStore` con
      `decodificarImagen`; `limpiarSiCambioElTurnos` antes de `restaurar`; `refrescarParaElTema` en
      `LaunchedEffect(sesion?.token, consultorioDelTema)`, no en `ON_RESUME`). `MainShell.kt`: cabecera de `BarraLateral`
      (ícono o logo, nombre o «Salud 360», foto, «nombre · rol», 2 líneas con elipsis; opciones, indicador y «Cerrar
      sesión» en el color del título, ícono elegido en el primario) y colores de `NavigationBar` (elegida en el primario,
      indicador al 16 %). Sin tema, la barra queda exactamente como antes.
    - Tests primero (rojo por compilación): `TemaDelConsultorioTest` 6 y `TemaMaterialTest` 7, en verde.
      `./gradlew :core:data:jvmTest :core:ui:jvmTest :core:data:compileKotlinWasmJs :server:compileKotlin
      :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=dev`:
      `BUILD SUCCESSFUL`, `core:data` 3636 y `core:ui` 25 sin fallas; también `:androidApp:compileDebugKotlin`. Sin commit.
  - Decisiones chicas: la secretaria anota el último aplicado cada vez que tiene al menos un consultorio activo (también
    «ninguno» si tiene varios), y lo usa solo cuando no le queda ninguno (RF-33). Sin la fila del consultorio del tema hay
    cabecera con «Salud 360» y «nombre · rol» y los colores de la app (RF-24). El texto sobre `LocalMarca` sale de
    `colorSobreMarca()` (el `onPrimary` con tema; blanco sin él); `BrandPanel` lo da como `LocalContentColor`, así que los
    textos con color fijo de quien lo usa no cambian. La línea del médico elegido por la secretaria sigue debajo del
    subtítulo. Las secciones de HC con `BrandGradient` fijo no se tocaron (plan §7.1).
  - `repos/TemaDelConsultorio.kt` (último tema por usuario).
  - `Salud360Theme(tema)`, `LocalMarca` (`PillButton`, `Cards`, `Tables`) y `LocalCabeceraDelConsultorio` en `core/ui`.
  - En `MainShell`: la cabecera de `BarraLateral` (ícono, título, subtítulo, opciones en el color del título) y los
    colores de `NavigationBar` sin textos del consultorio (plan §7.2). No se agrega barra superior.
  - En `App.kt`: `limpiarSiCambioElTurnos` al arrancar y `refrescarParaElTema` en `LaunchedEffect(sesion?.token, …)`, no
    en `ON_RESUME`.
  - Hecho cuando:
    - están en verde `:core:data:jvmTest` (`TemaDelConsultorioTest`: médico con el principal inactivo conserva;
      secretaria con 1, varios o ninguno; otro usuario no ve el tema anterior; administrador sin tema) y
      `:core:ui:jvmTest` (`TemaMaterialTest`: roles, `on*` en blanco o negro, faltantes con el color de la app, oscuro
      sin colores del consultorio);
    - compila `:composeApp:compileKotlinWasmJs`;
    - en `devWeb`, con un médico de prueba, la barra lateral muestra la cabecera del consultorio en una ventana ancha y,
      en una angosta, la barra inferior solo cambia de color (prueba rápida; la completa es M6 de T13).

- [x] **T9. Lógica del panel: `PanelEstiloConsultorio`, `CambiosSinGuardar` y cableado en `AdminViewModel`.** RF-5, RF-6,
      RF-11 a RF-15b, RF-16, RF-17, RF-19 a RF-21, RF-47
  - **Resultado (2026-12-23):** `core/data/.../admin/PanelEstiloConsultorio.kt` (nuevo): `PanelEstiloConsultorio` (`estado:
    StateFlow<EstadoDelEditor?>`, `pregunta`, `enCurso`; `abrir`, `cerrar`, `antesDe`, `cambiarColor`, `cambiarTipoDeLetra`,
    `elegirImagen`, `descartarImagen`, `guardar`, `pedirVolverAlDefecto`, `subirIcono`, `pedirQuitarIcono`, `confirmar`,
    `cancelar`, `soltar`), `CambiosSinGuardar` (un guardián, `antesDeSalir`), `EstadoDelIcono`/`estadoDelIcono`,
    `ImagenElegida`, `PreguntaDelEstilo` y los textos fijos (RF-5, RF-6, RF-14, RF-16, RF-9, «copia guardada»).
    `CambiosSinGuardar` como `single` en `DataModule`. `AdminViewModel`: `panelEstilo` (null sin `EstiloDeConsultorios`),
    `conexionConTurnos`, «Actualizar» con la pregunta de RF-15 (`antesDe`), y tras cada catálogo de consultorios
    `refrescarIconosDelPanel` (RF-4c, RF-47); `onCleared` suelta el guardián. `AdminModule` le pasa `estilos` y
    `cambiosSinGuardar` con `getOrNull`. Test primero (rojo por compilación): `PanelEstiloConsultorioTest` 17 en verde
    (corregí una expectativa de contraste del propio test). `./gradlew :core:data:jvmTest :core:ui:jvmTest
    :core:data:compileKotlinWasmJs :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain :androidApp:compileDebugKotlin -Pentorno=dev`: `BUILD SUCCESSFUL`, `core:data` 3653 y
    `core:ui` 25 sin fallas. Sin commit.
  - **Desvío del plan:** `conexion` no sale de `ObservadorDeConexion`: ese observador tiene un solo aviso (`iniciar`
    reemplaza al anterior) y lo usa la cola de la HC general desde `App`; engancharlo acá se lo robaría. `AdminViewModel`
    la deduce de turnos: `false` si la lectura del catálogo de consultorios falla por red (o un pedido del editor responde
    «Sin conexión…»), `true` cuando una lectura vuelve a llegar («Actualizar»).
  - Decisiones chicas: los avisos de `EstiloDeConsultorios` se muestran en el snackbar del panel mientras viva
    `AdminViewModel` (también con el editor cerrado o en otro consultorio); el aviso global en `App` cuando se sale de
    «Administración» queda para T11 (plan §7.2), sin duplicar. Con un guardado en curso no hay «cambios sin guardar» (no se
    pregunta al salir, RF-15b); un rechazo conserva lo elegido (RF-12, RF-19). Una imagen inválida no cuenta como cambio.
    Inactivo: ni editar ni elegir imagen; sin conexión se puede escribir pero no guardar, volver, subir ni quitar.
    «Quitar ícono» no se ofrece sin ícono. Con el ok, el editor vuelve a lo guardado solo si no se tocó otra cosa mientras
    se guardaba. RF-4c se dispara al abrir el panel de administración (init del `ViewModel`), no al tocar la solapa: el
    `ViewModel` no sabe qué solapa está abierta.
  - `core/data/.../admin/PanelEstiloConsultorio.kt` (plan §6.5) y `CambiosSinGuardar` (`single` en memoria).
  - `AdminViewModel` lo arma con `ObservadorDeConexion` y con los `avisos` de `EstiloDeConsultorios`; «Actualizar» suma
    `refrescarIconosDelPanel` (RF-4c, RF-47).
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `PanelEstiloConsultorioTest`:
      - inactivo y sin conexión no editan;
      - hay pregunta de cambios sin guardar al cambiar de consultorio, actualizar o salir;
      - un consultorio con un guardado en curso no acepta otro;
      - una imagen inválida no habilita «Subir ícono»;
      - el aviso de resultado llega aunque el panel ya no esté abierto;
      - textos exactos de RF-13, RF-15 y RF-20;
    - compila `:features:admin:compileKotlinJvm`.

- [x] **T10. Selectores multiplataforma en `core/ui`: color e imagen (con el gancho de iOS en Swift).** RF-7, RF-16
      (entrada)
  - **Resultado (2026-12-23), código y tests; falta compilar `iosApp` en Xcode y probar en el simulador (no hay XcodeGen
    en esta Mac ni se pudo usar la interfaz).**
  - **Movido a T13 (corrección del reviewer, 2026-12-23):** los puntos «compila `iosApp` en Xcode» y «en iOS (simulador),
    elegir una foto devuelve sus bytes (se ve el tamaño en el log)» del «Hecho cuando» no se hicieron y pasan a la prueba
    manual de T13 (P2). La marca de T10 cubre el código, los tests, la compilación Kotlin (también iOS) y el `swiftc
    -typecheck` del Swift.
    - `core/ui/components/SelectorDeColor.kt`: `Hsv`, `hsvDeHex`, `hexDeHsv`, `MUESTRAS_DE_COLOR` (puras) y el diálogo
      `SelectorDeColor` (muestras, tono, saturación y brillo con `Slider`, campo «Código»; «Aceptar» solo con un código
      válido, devuelve `#` y minúsculas).
    - `core/ui/platform/SelectorDeImagen.kt`: `expect rememberSelectorDeImagen(onElegida)` y `decodificarImagenUi`, con
      `actual` en android (`OpenDocument`), ios (gancho `IosSelectorDeImagen`), wasmJs (`<input type=file>`, bytes en
      base64) y jvm (AWT). Todos ofrecen `image/*` y devuelven los bytes originales.
    - `composeApp/iosMain/SelectorDeImagenIos.kt`: `registrarSelectorDeImagen(abrir)` (Swift → Kotlin, `NSData` →
      `ByteArray`, con el tamaño en el log). `iosApp/iosApp/SelectorDeImagen.swift` (nuevo, `PHPickerViewController`,
      `preferredAssetRepresentationMode = .current`, primer tipo de imagen registrado = formato original) y
      `iOSApp.swift` lo registra en `init()`.
    - Test primero (rojo por compilación): `SelectorDeColorTest` 5 en verde (ida y vuelta de los 5 por defecto, negro,
      blanco, los 256 grises y una grilla RGB). `./gradlew :core:ui:jvmTest :core:ui:compileKotlinIosArm64
      :core:ui:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinIosArm64 :composeApp:compileKotlinWasmJs
      :composeApp:compileAndroidMain :androidApp:compileDebugKotlin -Pentorno=dev`: `BUILD SUCCESSFUL`, `core:ui` 30 sin
      fallas. También `:core:ui:compileKotlinJvm`, `:core:ui:compileKotlinWasmJs`, `:core:ui:compileAndroidMain`,
      `:composeApp:compileKotlinIosSimulatorArm64` y `:composeApp:linkDebugFrameworkIosSimulatorArm64`.
    - Swift: `xcrun swiftc -typecheck` (SDK del simulador 26.4, `arm64-apple-ios16.0-simulator`, contra el
      `ComposeApp.framework` recién armado) de los tres `.swift` de `iosApp`: limpio. La primera pasada detectó que Swift
      ve el `NSData` como `Data` y se corrigió. **No** se armó el proyecto con XcodeGen, ni se compiló/enlazó la app, ni
      se corrió en el simulador. Sin commit.
  - Decisiones chicas: `core/ui` suma `androidx.activity.compose` en `androidMain` (la misma biblioteca que ya usa
    `features/hc`; no es nueva en el proyecto). En la web los bytes cruzan en base64 para no sumar `kotlinx-browser` a
    `core/ui`. Solo se conectó el selector del ícono: el `IosPlatformHooks.filePicker` de las HC sigue sin registrar (fuera
    de esta spec).
  - `components/SelectorDeColor.kt`: tono, saturación y brillo con `Slider`, muestras y campo de texto. La conversión
    HSV ↔ `#rrggbb` es una función pura en `core/ui` commonMain.
  - `platform/SelectorDeImagen.kt`: `expect` y `actual` en android, ios, wasmJs y jvm, más `decodificarImagenUi`.
  - Registro de `IosSelectorDeImagen` en `iosApp` (Swift, `PHPickerViewController`, bytes originales).
  - Hecho cuando:
    - `:core:ui:jvmTest` está en verde con `SelectorDeColorTest` (ida y vuelta HSV ↔ hex de los 5 colores por defecto,
      negro y blanco);
    - compilan `:core:ui:compileKotlinJvm`, `:core:ui:compileKotlinWasmJs`, Android (`:composeApp:compileDebugKotlinAndroid`)
      e `iosApp` en Xcode;
    - en iOS (simulador), elegir una foto devuelve sus bytes (se ve el tamaño en el log).

- [x] **T11. Pantalla del editor en la pestaña «Consultorios».** RF-1 a RF-10, RF-15, RF-16, RF-18, RF-20 (interfaz)
  - **Resultado (2026-12-23), código y tests; falta la prueba rápida en `devWeb` (sin navegador ni usuario de prueba en
    esta sesión).**
  - **Movido a T13 (corrección del reviewer, 2026-12-23):** el punto «en `devWeb`, con servidor real o falso, el editor abre
    un consultorio, la vista previa cambia con cada color, aparece el aviso de contraste y cambiar de solapa con cambios
    pregunta» del «Hecho cuando» no se hizo y pasa a la prueba manual de T13 (P3). La marca de T11 cubre solo el código y
    los tests.
    - `features/admin/EstiloConsultorioScreen.kt` (nuevo): editor (leyendas de inactivo, sin conexión, «Guardando…», RF-2 y
      RF-3; 5 colores con muestra, código y «Elegir» → `SelectorDeColor`; tipo de letra con la aclaración; avisos de
      contraste; «Guardar en turnos» y «Volver al estilo por defecto»), vista previa web (barra, cabecera con ícono,
      título y subtítulo, pie, y el nombre del tipo de letra sin dibujarlo) y de la app (barra lateral en miniatura con la
      cabecera de RF-24, botones principal/secundario y acento con texto en blanco o negro), sección del ícono (vigente o
      su estado, «copia guardada», imagen elegida en 300 × 300 sin proporción con su aviso, «Elegir imagen» →
      `rememberSelectorDeImagen`, «Subir ícono», «Descartar imagen», «Quitar ícono») y las confirmaciones (`ConfirmDialog`
      con los textos de `PreguntaDelEstilo`).
    - `AdminScreens.kt`: en «Consultorios», columna «Ícono» (texto del estado) y en las acciones la miniatura y «Estilo e
      ícono»; el editor debajo de la tabla; `refrescarIconosDelPanel` al abrir la solapa (RF-4c). Cambiar de solapa pasa
      por `antesDe` y cierra el editor. `AdminScreen` marca `panelEnPantalla` mientras se dibuja.
    - `AdminViewModel`: `panelEnPantalla(visible)`, `refrescarIconosDelPanel()`, `bytesDelIcono(c)`.
    - `CambiosSinGuardar` suma `panelEnPantalla` y `avisoParaLaApp(aviso)`; el panel muestra el aviso solo con el panel en
      pantalla y `App.kt` (snackbar propio) solo sin él: no sale dos veces.
    - `MainShell.kt`: la barra lateral, la inferior y «Salir» pasan por `CambiosSinGuardar.antesDeSalir` al salir de
      «Administración».
    - `core/ui` `DataTable`: parámetro `trailingWidth` (por omisión 120 dp, como antes).
    - Tests primero (rojo por compilación): `PanelEstiloConsultorioTest` +2 (19), en verde; el fixture de T9 marca el panel
      en pantalla. `./gradlew :core:data:jvmTest :core:ui:jvmTest :features:admin:compileKotlinJvm
      :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain :androidApp:compileDebugKotlin
      :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev`: `BUILD SUCCESSFUL`, `core:data` 3655 y `core:ui` 30 sin
      fallas. Sin commit.
  - Decisiones chicas: la miniatura va en la columna de acciones porque las celdas de `DataTable` son texto (la columna
    «Ícono» muestra el estado). El aviso de la `App` depende de una marca compartida (`panelEnPantalla`): si cambia justo
    entre que el panel y la `App` reciben el mismo aviso, en teoría podría salir dos veces o ninguna (ventana de
    milisegundos). Las confirmaciones usan el botón principal como título del diálogo.
  - Columna «Ícono» y acción «Estilo e ícono» en `ConsultoriosTab`.
  - `EstiloConsultorioScreen.kt` (plan §7.4): colores con `SelectorDeColor`, tipo de letra, las dos vistas previas
    (web y barra lateral en miniatura), avisos de contraste, ícono con `SelectorDeImagen`, confirmaciones y leyendas de
    inactivo y sin conexión.
  - Guardia de `CambiosSinGuardar` al cambiar de solapa y en `onNavegar` de `MainShell`.
  - Hecho cuando:
    - compilan `:features:admin:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs`;
    - `:core:data:jvmTest` y `:core:ui:jvmTest` siguen en verde;
    - en `devWeb`, con servidor real o falso, el editor abre un consultorio, la vista previa cambia con cada color,
      aparece el aviso de contraste y cambiar de solapa con cambios pregunta (prueba rápida; la completa es M2 a M5 de
      T13).

- [x] **T12. Login web tematizado.** RF-36 a RF-45, RF-52 (navegador)
  - **Resultado (2026-12-23), código y tests; falta probarlo en el navegador (M7 de T13).**
    - `core/data/repos/LoginTematizado.kt` (nuevo): `alAbrir(query)` (RF-36, RF-38, RF-39 con `leerParametroConsultorio`;
      revisa el turnos guardado, RF-52), `cargar()` (consulta e ícono públicos sin credenciales; `consultorio_no_disponible`
      borra; red, `429`, `404` sin `codigo` u otro error dejan lo guardado; ícono que no se dibuja o no baja → el logo),
      `tema: StateFlow<TemaDelLogin?>`, `recordado()` y `bytesDelIcono(ruta)`. Claves `login010.recordado`, `login010.datos`
      (la última respuesta y el ícono bajado) y `login010.origen`; el ícono en `ArchivoStore`.
    - `consultorio/TemaReglas.kt`: `coloresDelTema(estilo)` sale de `temaDeLaApp` (sin cambiar lo que hace) y lo usa el login.
    - `wasmJsMain/main.kt`: registra `LoginTematizado` solo en la web y llama a `alAbrir(window.location.search)` antes de
      montar la app. Android e iOS no lo registran (RF-45).
    - `App.kt`: sin sesión, el tema es el del login (con sesión, la regla por rol: RF-44); `cargar()` al mostrar el login
      (al abrir sin sesión y al cerrar sesión).
    - `features/auth/LoginScreen.kt`: parámetro `consultorio` (cabecera con ícono o logo y nombre en el color del título
      sobre el pincel de marca; en oscuro, blanco sobre el degradado); el fondo usa `LocalMarca`; el botón sigue diciendo
      «Iniciar sesión» (`PillButton` con el primario y el texto en blanco o negro).
    - Test primero (rojo por compilación): `LoginTematizadoTest` 10 en verde. `./gradlew :core:data:jvmTest
      :core:ui:jvmTest :features:auth:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain
      :androidApp:compileDebugKotlin :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev`: `BUILD SUCCESSFUL`,
      `core:data` 3665 y `core:ui` 30 sin fallas. Sin commit.
  - Decisiones chicas: el login se registra en el módulo de la web (no en `DataModule`) para que Android e iOS no lo tengan
    ni por error. Un ícono nuevo que no se pudo bajar muestra el logo (RF-43b) y se reintenta la próxima vez; el anterior no
    se muestra porque es de otra versión. Cambiar a otro consultorio por link borra lo guardado del anterior. Con la sesión
    abierta, `alAbrir` solo recuerda y `cargar()` corre recién cuando se muestra el login. El fondo de toda la pantalla de
    login también toma el pincel de marca (la spec habla de la cabecera; sin tema queda el degradado de siempre).
  - `repos/LoginTematizado.kt` y su registro.
  - `wasmJsMain/main.kt` lee `window.location.search` y llama a `alAbrir`.
  - `LoginScreen`: cabecera, ícono, nombre y botón «Iniciar sesión» (el texto no cambia) en el color primario; en modo
    oscuro, ícono y nombre.
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `LoginTematizadoTest` (servidor falso):
      - ok;
      - «no disponible» borra;
      - red o 429 usan lo guardado;
      - un 404 sin `codigo` no borra;
      - un ícono roto da el logo;
      - `0` borra y un valor raro se ignora;
      - con otro turnos, se borra;
    - compilan `:features:auth:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs`;
    - Android compila sin leer links (`:composeApp:compileDebugKotlinAndroid`).

- [ ] **T13. Prueba de punta a punta contra la copia local de turnos y cierre.** Criterios de finalización
  - **Resultado parcial (2026-12-23). Queda sin marcar: los pasos con navegador, Xcode o teléfono no se pudieron hacer.**
    - **Suites:** `./gradlew :core:data:jvmTest :core:crecimiento:jvmTest :core:ui:jvmTest :especialidades:clinica:jvmTest
      :especialidades:pediatria:jvmTest --rerun --continue` → `BUILD SUCCESSFUL in 6m 57s`: core:data 3666, core:crecimiento
      6, core:ui 30, especialidades:clinica 38, especialidades:pediatria 4; 0 fallas, 0 errores. Turnos:
      `vendor/bin/phpunit` (las dos suites) → `OK (551 tests, 1151 assertions)`. Web de desarrollo:
      `./gradlew :composeApp:wasmJsBrowserDevelopmentExecutableDistribution -Pentorno=dev` → `BUILD SUCCESSFUL`
      (`composeApp/build/dist/wasmJs/developmentExecutable`). No se corrió `releaseWeb` (apunta a producción).
    - **E2E nuevo `EstiloConsultorioE2ETest`** (core:data jvmTest; se saltea sin propiedades; propiedades
      `salud360.test.turnos.estilo`, `.token` y `.consultorio`, sumadas a `core/data/build.gradle.kts`): la capa de datos de la
      app contra la copia local (rama `feature/consultorio-estilo-api`), solo sobre el consultorio inventado 16, con un token
      de prueba del administrador creado con `TokenService::crear` y borrado al final. Corrió en 7 s, en verde.
    - **Verificado (sin pantalla):**
      - **M1 (datos):** `consultorios-admin` trae estilo e ícono; el ícono se baja (RF-4c); con el consultorio inactivo,
        guardar responde «… está inactivo: activalo…» (RF-6).
      - **M2 (datos + web):** guardar el estilo normalizado (RF-11), no toca `foto` (RF-48), un color inválido no se manda
        (RF-8), volver al estilo por defecto deja `config: null` (RF-13). La página `consultorio=Spec010` de la web de
        turnos local (con el 16 activado un momento) trae los colores, `Georgia, serif` y el ícono que subió la app.
      - **M3 (datos):** PNG cuadrado y JPEG 400 × 200 → turnos los guarda en 300 × 300 y cada subida cambia la versión
        (RF-18, RF-31); GIF: la app no lo manda y turnos lo rechaza con `imagen_tipo` (RF-17); quitar → `sin_icono` (RF-20);
        el ícono no toca el estilo (RF-48).
      - **M6 (datos):** el refresco del tema de un médico con el 16 de principal aplica el estilo de `catalogos` y baja el
        ícono (RF-30); `TemaDelConsultorio` da título, «Ana Inventada · Médico» y el primario.
      - **M7 (datos):** login con `?consultorio=16` activo → nombre, colores, color del título e ícono por la consulta
        pública sin credenciales; `007` se ignora; con el 16 inactivo → «no disponible» borra lo recordado (RF-41); un id
        inexistente, igual.
      - **M8:** no se probó contra un turnos sin la rama (la copia local tiene cambios sin commitear que no se tocan): lo
        cubren los tests con servidor falso (`EstiloDeConsultoriosTest`, `CatalogoConservaEstiloTest`, `LoginTematizadoTest`).
    - **Limpieza hecha:** el 16 quedó inactivo; su `foto` y `updated_at` se volvieron por SQL a los de antes (la API no
      puede volver a un archivo viejo); se borraron los tres íconos subidos (`c16_1798047467_aef6f07a.png`,
      `c16_1798047467_64eb4a9a.jpg`, `c16_1798047468_55ec74ce.png`) y el token de prueba. `CHECKSUM TABLE consultorios`
      (3641656497) y `salud360_tokens` (1465342821), los conteos (16 y 31), el `AUTO_INCREMENT` (17) y la fila 16 quedaron
      idénticos a la foto de antes; `git status` de turnos, igual.
    - **Pendiente de prueba manual que viene de otras tareas** (sus «Hecho cuando» quedaron sin hacer; corrección del reviewer,
      2026-12-23):
      - **P1 (de T8):** `./gradlew devWeb` contra el turnos local, con un médico de prueba de un consultorio con estilo e ícono:
        en una ventana de 840 dp o más, la barra lateral en el color primario con el ícono, el nombre del consultorio y
        «Nombre Apellido · Médico»; en una ventana angosta, la barra inferior solo cambia de color (sin ícono ni textos).
      - **P2 (de T10):** en `iosApp`, `brew install xcodegen && xcodegen`, abrir el proyecto en Xcode y compilar para el
        simulador (la fase previa corre `:composeApp:embedAndSignAppleFrameworkForXcode`); en el simulador, en el editor de
        T11, «Elegir imagen» abre el selector de fotos y, al elegir una, la consola de Xcode muestra «Salud 360 · imagen
        elegida: <nombre>, <N> bytes» (Swift) y la línea de Kotlin con el mismo tamaño; una HEIC muestra «Solo PNG o JPEG. Si
        es HEIC, WebP o GIF, exportala como JPEG.».
      - **P3 (de T11):** `./gradlew devWeb`, como administrador, pestaña «Consultorios»: «Estilo e ícono» abre el editor; la
        vista previa web y la de la app cambian con cada color; un título oscuro sobre un primario oscuro muestra el aviso
        de contraste; con cambios, tocar otra solapa pregunta «Hay cambios sin guardar en «X». ¿Descartarlos?».
    - **Pendiente de prueba manual** (pasos exactos en la respuesta del implementador del 2026-12-23 y en las notas de T8,
      T10, T11 y T12): M1 a M5 en `devWeb` (pantalla del editor, vistas previas, avisos, sin conexión, cambios sin guardar,
      aviso al salir con un guardado en curso), M6 (barra lateral y barra inferior, claro/oscuro, offline), M7 en el
      navegador (login tematizado, «Iniciar sesión», cerrar sesión, `?consultorio=0`), M8 contra un turnos sin la rama
      (opcional) y M9 (Android; iOS con XcodeGen + Xcode, HEIC rechazado).
    - **Sigue en la copia local** (de T2, como estaba): el consultorio inventado 16 «Prueba Spec010 Inventado» (inactivo) y su
      ícono `public/images/consultorios/c16_1798034689_dc6a15d2.png` (sin seguimiento: no commitearlo). Limpieza: `DELETE FROM
      consultorios WHERE id = 16 AND nombre = 'Prueba Spec010 Inventado';`, `ALTER TABLE consultorios AUTO_INCREMENT = 16;` y
      borrar `public/images/consultorios/c16_*`.
  - Con la rama de turnos de T3 servida en el MAMP y `./gradlew devWeb` (http://localhost:8080), sobre un consultorio
    inventado:
    - **M1.** El administrador abre «Consultorios»: se ven el ícono y el estilo de cada consultorio y los inactivos en
      solo lectura (RF-1, RF-6, RF-4c).
    - **M2.** Edita los colores y el tipo de letra: vista previa, aviso de contraste, color inválido; guarda y vuelve al
      estilo por defecto. La página del consultorio en la web de turnos local cambia (RF-2, RF-7 a RF-13).
    - **M3.** Sube un PNG cuadrado, un JPEG no cuadrado y un GIF (rechazado), y quita el ícono. Un GIF subido desde la web
      de turnos muestra el aviso de RF-4b. «Actualizar» trae lo cambiado desde la web (RF-16 a RF-21, RF-47).
    - **M4.** Sin red (DevTools offline): lo guardado se ve con el aviso y las acciones quedan deshabilitadas (RF-5).
    - **M5.** Cambios sin guardar y cambio de solapa o de sección del menú: se pregunta antes de descartar. Salir durante
      una subida: el aviso llega igual (RF-15, RF-15b).
    - **M6.** Un médico y una secretaria de ese consultorio, en modo claro:
      - ventana ancha: barra lateral en el color primario, con el ícono, el nombre del consultorio y «nombre · rol»;
      - ventana angosta: barra inferior solo con los colores;
      - modo oscuro: el ícono y los textos con los colores oscuros;
      - offline: igual;
      - el administrador ve todo como hoy (RF-22 a RF-35).
    - **M7.** `?consultorio=<id>` de uno publicado: login tematizado con el botón «Iniciar sesión», que sigue después de
      cerrar sesión; `?consultorio=0` lo borra; `?consultorio=007` se ignora; uno no publicado se borra; con turnos
      apagado, lo guardado (RF-36 a RF-44).
    - **M8.** Contra un turnos sin la rama nueva (`origin/main`), la app no pierde lo guardado y el panel muestra el texto
      de RF-51 (RF-43, RF-49 a RF-51).
    - **M9.** Android: tema y subida del ícono. iOS (Xcode): tema y subida; un HEIC se rechaza con la sugerencia.
  - Hecho cuando:
    - M1 a M9 están marcados acá con su resultado (o los deja anotados el usuario como pendientes);
    - todos los `jvmTest` del repo están en verde;
    - el consultorio inventado y los tokens se limpiaron de la base local de turnos;
    - `specs/README.md` y `MEMORY.md` están actualizados, con el número de migración que quedó;
    - nada se probó contra producción ni se pusheó.

## Cambio del 2026-12-28: editar el consultorio completo (borrador)

RF-54 a RF-67 de la spec («Cambio aprobado: editar el consultorio completo»). Plan §14.

### Turnos (repo aparte, copia local)

- [x] **T14. [turnos] `PUT consultorios/{id}`: editar nombre, dirección y teléfono.** RF-57 a RF-60 (servidor), RF-61
      (inactivo), turnos 7
  - **Resultado (2026-12-29):** rama `feature/consultorio-editar-api` comprobada (limpia, sobre `0f6518b`).
    `ConsultoriosReglas::validarEdicion` (teléfono vacío, nulo o ausente → `0`; con valor, solo dígitos y hasta 15, devuelto
    como lo guarda la columna `bigint`, sin ceros adelante; error con `campo`), `::decidirEdicion` (duplicado solo contra
    **otro** consultorio **activo**, misma normalización del alta), `::mismosDatos` y `MENSAJE_INACTIVO_AL_EDITAR`;
    `ConsultoriosController@editar` (permiso → existe → activo → datos → duplicado; tabla bloqueada como el alta; con los
    mismos datos no escribe) y `Route::put('consultorios/{id}', …)->where('id', '[0-9]+')`; sección nueva en
    `md/API_SALUD360.md`. Tests primero: 24 casos nuevos en `Salud360ConsultoriosReglasTest` (rojo: 24 errores; verde:
    `OK (64 tests, 133 assertions)`, los 40 existentes sin cambios). phpunit completo `OK (576 tests, 1213 assertions)`;
    `php -l` limpio en los 4 archivos; `route:list` muestra `PUT api/salud360/consultorios/{id}`.
  - curl con tokens de prueba de administrador y de médico, sobre el consultorio inventado 16 (activado un momento) y otro
    inventado creado con `POST consultorios` (id 17) para el duplicado: 409 `consultorio_inactivo` (16 inactivo), 403
    `sin_permiso` (médico), 404 `consultorio_no_encontrado` (999999) y 404 sin `codigo` (ruta inexistente); 200 con
    nombre y dirección recortados y `0291-455 0000` → `2914550000`; 200 sin escribir con los mismos datos (`updated_at`
    igual); teléfono vacío o ausente → `"0"`; 422 `datos_invalidos` con `campo` `nombre`, `direccion` (200 caracteres) y
    `telefono` (`291-ABC`); 409 `duplicado` con el 17 activo y 200 con el 17 inactivo; `foto` y `config` del 16 sin
    cambios.
  - Limpieza: el 17 borrado y `AUTO_INCREMENT` vuelto a 17; la fila 16 vuelta a sus valores (inactivo, nombre, dirección,
    teléfono y `updated_at` originales); tokens borrados. `CHECKSUM TABLE consultorios` (3641656497) y `salud360_tokens`
    (1465342821), los conteos (16 y 31), el `AUTO_INCREMENT` (17) y la fila 16 quedaron idénticos a la foto de antes.
  - **Desvío:** sin commit en turnos (el usuario pidió no commitear en esta corrida); el «Hecho cuando» pedía un commit
    local. Los cambios quedan sin commitear en `feature/consultorio-editar-api`.
  - **Precondición:** el usuario ya creó `feature/consultorio-editar-api` desde `origin/main` en
    `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`. Antes de tocar nada, se comprueba con
    `git branch --show-current` y `git status` (sin cambios ajenos mezclados). Si no está, se para y se avisa.
  - `ConsultoriosReglas::validarEdicion` (teléfono vacío o ausente → `0`; con valor, solo dígitos y hasta 15) y
    `::decidirEdicion` (duplicado solo contra **otro** consultorio **activo** con el mismo nombre normalizado). Tests en
    `tests/Unit/Salud360ConsultoriosReglasTest.php`, primero en rojo.
  - `ConsultoriosController@editar`, la ruta `Route::put('consultorios/{id}', …)->where('id', '[0-9]+')` y la documentación
    en `md/API_SALUD360.md` (plan §14.2).
  - Hecho cuando:
    - phpunit `--testsuite Unit` queda en verde, con los casos nuevos (que primero estuvieron en rojo) y sin cambios en
      los existentes;
    - `php -l` pasa limpio y `php artisan route:list` muestra la ruta nueva;
    - curl con un token de prueba de administrador y otro de médico, sobre un **consultorio inventado** creado con
      `POST consultorios`, da:
      - 200 con la fila (nombre y dirección recortados; teléfono `0291-455 0000` → `2914550000`; vacío → `0`);
      - 200 sin escribir con los mismos datos (`updated_at` no cambia);
      - 403 `sin_permiso` (médico);
      - 404 `consultorio_no_encontrado`;
      - 409 `consultorio_inactivo` (con el consultorio desactivado);
      - 409 `duplicado` contra otro consultorio activo inventado, y 200 si el otro está inactivo;
      - 422 `datos_invalidos` con `campo` (nombre vacío, dirección larga, teléfono con letras);
      - `foto` y `config` no cambian;
    - se limpian los consultorios inventados y los tokens; `CHECKSUM TABLE consultorios`, los conteos y el
      `AUTO_INCREMENT` quedan como antes;
    - hay un commit local en la rama, sin push.

### Salud 360 (este repo)

- [x] **T15. Reglas puras: datos normalizados del consultorio, colores iniciales de la app y estilo tocado.** RF-57b,
      RF-61b, RF-61c, RF-61d, RF-63, RF-63b, RF-66b, definiciones nuevas
  - **Resultado (2026-12-29, sin commit):** `consultorio/DatosDelConsultorio.kt` (nuevo): `DatosNormalizados`,
    `normalizarDatos`, `telefonoNormalizado`, `mismosDatos(edicion, deTurnos)`, `validarDatosAlEditar` (con `CampoDeDatos` y
    `DatosAlEditar`), `telefonoParaMostrar` / `telefonoDelListado` («Sin teléfono»), `leyendasDeDatos` (RF-61b) y
    `avisoDeReactivacionPrevia` (RF-66b), con sus textos. `EstiloReglas.kt`: `COLORES_INICIALES_DE_LA_APP`, `estiloTocado`,
    `valoresDelFormulario` completa con los colores iniciales y `LEYENDA_SIN_ESTILO_PROPIO` pasa al texto de RF-61c; se borró
    `VALORES_POR_DEFECTO_DEL_FORMULARIO`. Tests primero (rojo por compilación): `DatosDelConsultorioTest` 8 y
    `EstiloReglasTest` 30, en verde. `./gradlew :core:data:jvmTest :core:data:compileKotlinWasmJs
    :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs -Pentorno=dev` → `BUILD SUCCESSFUL`, core:data 4146
    sin fallas.
  - **Tests que fijaban el punto de partida de la web, cambiados a propósito:**
    - `EstiloReglasTest`: `valores_por_defecto_del_formulario_son_los_de_la_web` pasa a `los_colores_iniciales_de_la_app`;
      `sin_estilo_propio_muestra_los_valores_por_defecto_con_la_leyenda` pasa a
      `sin_estilo_propio_arranca_con_los_colores_de_la_app_y_la_leyenda_nueva`; `estilo_a_medias_…` completa el terciario
      con `#009688` (antes `#85c1e9`); `sin_dato_…` arranca con los colores iniciales; `un_color_invalido_no_arma_cuerpo` usa
      los colores iniciales; `los_valores_por_defecto_de_la_web_no_avisan…` arma los valores de la web en el propio test.
    - `PanelEstiloConsultorioTest.sin_estilo_propio_y_a_medias`: colores iniciales, la leyenda de RF-61c y abrirlo no es un
      cambio; `cambiar_de_consultorio_con_cambios_pregunta` espera los colores iniciales al volver.
    - `EstiloDeConsultoriosTest`: usaba los valores de la web solo como valores válidos; pasa a los colores iniciales.
  - Decisiones chicas: como `limpiar` de turnos (T14), los datos normalizados también juntan los espacios de más del medio
    (la definición habla de los extremos); el tope de nombre y dirección es el de la 007 (255) y turnos aplica además el largo
    real de sus columnas; los textos de los errores de nombre y dirección son de la app (la spec no los fija);
    `avisoDeReactivacionPrevia` no avisa si además hay un activo con ese nombre (turnos respondería duplicado).
  - `core/data/.../consultorio/DatosDelConsultorio.kt` (nuevo, plan §14.4).
  - En `EstiloReglas.kt`: `COLORES_INICIALES_DE_LA_APP`, `estiloTocado`, `valoresDelFormulario` con los colores
    iniciales y la leyenda de RF-61c. Se borra `VALORES_POR_DEFECTO_DEL_FORMULARIO`.
  - Tests primero en rojo:
    - `DatosDelConsultorioTest`: recorte; teléfono `0291 455-0000` = `2914550000`; vacío = `0`; edición con teléfono
      vacío válida y alta no; leyendas de RF-61b; aviso de reactivación previa solo contra inactivos;
    - `EstiloReglasTest`: los seis colores iniciales; ninguno de los 4 pares de RF-10 da aviso; tocado con `#2C7B90` y
      `2c7b90` = no tocado; cambiado y vuelto = no tocado; un campo faltante se completa con el color inicial.
  - Los tests que fijaban el punto de partida de la web se actualizan a propósito, y se anotan acá cuáles.
  - Hecho cuando `./gradlew :core:data:jvmTest` está en verde y compila `:core:data:compileKotlinWasmJs`.

- [x] **T16. Datos: `editarConsultorio` en `AgendaTurnosOnline` y nombre, dirección y teléfono en el refresco del tema.**
      RF-57 a RF-60, RF-61f, RF-61g
  - **Resultado (2026-12-29, sin commit):** `AgendaTurnosOnline.editarConsultorio(id, DatosNormalizados)` (`PUT
    consultorios/{n}` con el DTO nuevo `TobbConsultorioDatosRequest`; con la respuesta, `guardarDeTurnos` +
    `aplicarEstiloDe`; los rechazos y la falta de red se lanzan como `TobbException` sin cambiar nada). Consulta nueva
    `guardarDatosConsultorio` en `Turnos.sq`, sin cambio de esquema. `EstiloDeConsultorios.refrescarParaElTema` suma
    `aplicarDatosDelCatalogo`: nombre, dirección y teléfono de los consultorios del catálogo común que ya están en el
    dispositivo, sin crear desconocidos, sin tocar `activo` y sin pisar con vacíos. `admin/CatalogoDeTurnos.kt` suma
    `motivoAlEditarDatos` (texto y campo de cada rechazo) y `AVISO_TURNOS_SIN_EL_PEDIDO_DATOS` (RF-60).
  - Tests primero (rojo por compilación): `AgendaTurnosOnlineEditarConsultorioTest` 5 (200 cambia la copia y conserva
    estilo, ícono y estado; 403, 404, 409 inactivo, 409 duplicado, 422 con `campo`, 404 sin `codigo`, 500 y sin red lanzan
    sin cambiar nada, cada uno con su texto; un consultorio que no es de turnos no se pide; `dirty = 0`) y
    `EstiloDeConsultoriosTest` +2 (el refresco del tema de un médico actualiza los conocidos, no crea el desconocido, no
    cambia `activo`, no pisa con vacíos y `TemaDelConsultorio` da el título nuevo; el administrador no refresca).
    `./gradlew :core:data:jvmTest :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain -Pentorno=dev` → `BUILD SUCCESSFUL`, core:data 4153 sin fallas.
  - Decisiones chicas: el traductor de textos (`motivoAlEditarDatos`) queda en T16 por pedido del coordinador (el plan lo
    ubicaba en `EdicionDeConsultorios`, T17, que lo va a reusar). Textos que la spec no fija: «Solo el administrador puede
    editar consultorios», «Turnos no aceptó el nombre|la dirección|el teléfono|los datos: <mensaje de turnos>» y «Turnos
    no pudo guardar los datos: <mensaje>»; inactivo usa el texto de RF-61 y duplicado el de RF-58 con el nombre que manda
    turnos. El refresco no cambia `updated_at` de la fila.
  - `AgendaTurnosOnline.editarConsultorio(id, datos)` (`PUT consultorios/{n}`, DTO nuevo, `guardarDeTurnos` +
    `estilos?.aplicarDelCatalogo`).
  - Consulta `guardarDatosConsultorio` en `Turnos.sq`, **sin cambio de esquema**.
  - En `EstiloDeConsultorios.refrescarParaElTema`, los tres datos de los consultorios ya conocidos (plan §14.5).
  - Hecho cuando `:core:data:jvmTest` está en verde con:
    - `AgendaTurnosOnlineEditarConsultorioTest` (servidor falso): 200 cambia la copia y conserva estilo e ícono; 403,
      404, 409 inactivo, 409 duplicado, 422 con `campo`, 404 sin `codigo` y red lanzan `TobbException` sin cambiar nada;
      `dirty = 0`;
    - `EstiloDeConsultoriosTest` (casos nuevos): el refresco del tema de un médico actualiza nombre, dirección y teléfono
      de los conocidos, no crea desconocidos, no cambia `activo`, y el administrador no refresca. `TemaDelConsultorio` da
      el título nuevo.

- [x] **T17. `EdicionDeConsultorios`: guardar los datos y el alta en tres pasos, en un scope propio.** RF-57 a RF-60,
      RF-64, RF-64b, RF-65, RF-66, RF-67
  - **Resultado (2026-12-29, sin commit):** `repos/EdicionDeConsultorios.kt` (nuevo): `guardarDatos(id, DatosNormalizados)`
    (`editarConsultorio` + `motivoAlEditarDatos`; aviso «Datos de «<nombre>» guardados en turnos.» con el nombre que
    devolvió turnos, o el motivo con `campoDeDatos`), `agregar(AltaCompleta): Deferred<ResultadoDelAlta>?` (null con un alta
    en curso), `agregando` y `enCurso`, en un scope propio con `SupervisorJob`. Tipos `AltaCompleta`, `ImagenDelAlta` y
    `ResultadoDelAlta` (consultorio, reactivado, estilo e imagen pendientes, texto, ok). En `EstiloDeConsultorios`:
    `publicar(aviso)`, `AccionDeEstilo.GUARDAR_DATOS` y `ALTA`, `AvisoDeEstilo.campoDeDatos` y el parámetro `publicar` en
    `guardarEstilo` y `subirIcono`. El `when` de `PanelEstiloConsultorio.alRecibir` suma las dos acciones nuevas (sin
    efecto hasta T18). Registro en `DataModule`.
  - Tests: `EdicionDeConsultoriosTest` 14 (servidor falso que anota llegadas y respuestas): los tres pasos en orden, cada
    uno después de la respuesta del anterior, con un solo aviso `ALTA`; sin estilo tocado (también `2C7B90`) no hay `PUT
    …/estilo` y sin imagen no hay subida; falla del estilo → igual el ícono y el estilo pendiente; falla del ícono → la imagen
    pendiente; turnos sin el pedido del estilo (no se intenta el ícono) o del ícono → texto de RF-51 sin nada pendiente; falla
    del paso 1 (duplicado) y sin red → no hay pasos 2 ni 3; reactivado → aviso de RF-66 y reemplazo solo de lo que tenía, y
    sin tocar nada conserva lo que tenía; el segundo toque no hace nada y el alta termina y avisa aunque se cancele el scope
    de quien llamó; la fila nueva queda en `enCurso` hasta terminar los pasos 2 y 3; guardar los datos y sus rechazos (campo,
    RF-60). El rojo se comprobó después de escribir la clase, sacándola un momento: no compila sin ella. `./gradlew
    :core:data:jvmTest :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain
    -Pentorno=dev` → `BUILD SUCCESSFUL`, core:data 4167 sin fallas; los tests viejos de `EstiloDeConsultoriosTest` (22) y
    `PanelEstiloConsultorioTest` (21) siguen en verde.
  - Decisiones chicas: textos armados en una línea con frases separadas por espacio. Con éxito: «Consultorio «X» agregado en
    turnos.» (o la reactivación de RF-66) más los avisos de estilo e ícono de RF-11/RF-18 (en una reactivación, «Se reemplazó…»
    si ya tenía). Con fallas: las frases de RF-65 primero (con la de reactivación delante si la hubo) y después lo que sí
    salió. El RF-51 de un turnos viejo se detecta por el texto del aviso. No hizo falta tiempo virtual: los tests coordinan
    con el servidor falso (`CountDownLatch`).
  - `repos/EdicionDeConsultorios.kt` (plan §14.5): `guardarDatos` y `agregar(AltaCompleta)` → `ResultadoDelAlta`.
  - `EstiloDeConsultorios.publicar(aviso)`, `AccionDeEstilo.GUARDAR_DATOS` y `ALTA`, y el parámetro `publicar` en
    `guardarEstilo` y `subirIcono`.
  - Registro en `DataModule`.
  - Hecho cuando `:core:data:jvmTest` está en verde con `EdicionDeConsultoriosTest` (servidor falso):
    - los tres pasos en orden, cada uno después de la respuesta del anterior;
    - sin estilo tocado no hay `PUT …/estilo`; sin imagen no hay subida;
    - falla del paso 2: igual se intenta el 3, y el resultado trae el estilo pendiente;
    - falla del paso 3: el resultado trae la imagen;
    - turnos sin el pedido del estilo o del ícono: texto de RF-51 y nada pendiente para reintentar;
    - falla o sin respuesta en el paso 1: no hay pasos 2 ni 3;
    - reactivado: el aviso de reactivación, más los de reemplazo solo si tenía estilo o ícono;
    - el pedido termina y avisa aunque se cancele el scope de quien llamó;
    - los textos de los avisos de RF-57, RF-64, RF-65 y RF-66 son exactos.
  - Los tests viejos de `EstiloDeConsultoriosTest` siguen en verde.

- [x] **T18. Editor del consultorio completo en `PanelEstiloConsultorio`.** RF-56, RF-56b, RF-56c, RF-57b, RF-59, RF-61,
      RF-61b a RF-61e, RF-65 (reintento)
  - **Resultado (2026-12-29, sin commit):** `PanelEstiloConsultorio` suma la parte de datos: `EstadoDelEditor` con `titulo`,
    `soloLectura`, `nombre`/`direccion`/`telefono` (lo escrito o lo de turnos, el `0` vacío), `erroresDeDatos` (los locales y
    el campo que marcó turnos al rechazar, hasta que se cambia), `leyendasDeDatos`, `puedeEditarDatos`, `puedeGuardarDatos` y
    `guardandoDatos`; `hayCambiosSinGuardar` incluye los datos. Acciones `cambiarDatos`, `guardarDatos`, `restablecerColores`,
    `abrirConPendiente(id, estilo?, ImagenDelAlta?)` y `antesDeCambiarActivo(id, seguir): Boolean`. Recibe `guardarDatos` y
    `enCursoExterno` (`EdicionDeConsultorios.enCurso`: los pasos 2 y 3 del alta también son «Guardando…» y bloquean);
    `enCurso` pasa a ser la unión. `TEXTO_INACTIVO_ESTILO` con el texto de RF-61. `AdminViewModel` recibe `edicion`
    (`AdminModule`, solo con `ArchivoStore`), le pasa `guardarDatos` y `enCurso` al panel y suma `pedirCambioConsultorio`
    (pasa por `antesDeCambiarActivo`; bloqueado → `avisoEsperarElGuardado`). En `ConsultoriosTab` el botón
    «Desactivar»/«Activar» llama a `pedirCambioConsultorio` y queda deshabilitado con un guardado del editor en curso; el
    resto de la pantalla es T21.
  - Tests: `PanelEstiloConsultorioTest` 31 (21 + 10 nuevos, tiempo virtual): «Editar»/«Ver» y el paso a «Ver» con la
    respuesta de desactivar; inactivo todo en solo lectura; sin conexión datos en solo lectura; «Guardar datos» deshabilitado
    sin cambios y con solo espacios o separadores de más; teléfono vacío permitido (manda `0`, leyenda «Sin teléfono»); dato
    inválido marcado en su campo; los datos cuentan para cambios sin guardar y para «guardando» (un guardado por vez); rechazo
    con el campo de turnos y lo escrito conservado; «Restablecer los colores de la app» no pide nada (sin estilo propio no es
    cambio); `abrirConPendiente` con estilo e imagen o solo imagen; activar/desactivar pregunta con cambios, sigue solo con
    «Descartar» y no deja con un guardado en curso (también del alta). Actualizado a propósito: el texto de inactivo. El caso
    «sin estilo propio abre con los colores iniciales y sin cambios» ya lo cubría `sin_estilo_propio_y_a_medias`. Rojo visto
    antes de implementar (no compilaba). `./gradlew :core:data:jvmTest :features:admin:compileKotlinJvm
    :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=dev` → `BUILD SUCCESSFUL`, core:data 4177 sin
    fallas.
  - Decisiones chicas: los errores locales de los datos se muestran recién cuando se escribe algo (un consultorio de turnos
    sin dirección no abre marcado); las leyendas de RF-61b solo en un activo con conexión; el texto de «esperá a que termine»
    (`avisoEsperarElGuardado`) no está en la spec.
  - Datos en `EstadoDelEditor`, `titulo`, `soloLectura`, `puedeGuardarDatos`, `guardarDatos`, `restablecerColores`,
    `abrirConPendiente` y `antesDeCambiarActivo` (plan §14.6).
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `PanelEstiloConsultorioTest` (casos nuevos y los actualizados):
      - «Editar «X»» o «Ver «X»» según esté activo o no;
      - inactivo: todo en solo lectura;
      - sin conexión: datos en solo lectura;
      - «Guardar datos» deshabilitado sin cambios y con solo espacios de más;
      - teléfono vacío permitido;
      - los datos cuentan para cambios sin guardar y para «guardando»;
      - un consultorio sin estilo propio abre con los colores iniciales y sin cambios sin guardar;
      - «Restablecer los colores de la app» no pide nada;
      - `abrirConPendiente` deja el estilo o la imagen como cambio sin guardar;
      - desactivar con cambios pregunta primero, y con un guardado en curso no deja;
    - compila `:features:admin:compileKotlinJvm`.

- [x] **T19. Formulario del alta con ícono y colores, guardia de salida y cableado en `AdminViewModel`.** RF-62, RF-63,
      RF-63b, RF-64b, RF-64c, RF-65, RF-66b
  - **Resultado (2026-12-29, sin commit):** `admin/FormularioDeAlta.kt` (nuevo): `EstadoDelAlta` (datos, aviso del teléfono,
    `avisoDeReactivacionPrevia`, valores desde `COLORES_INICIALES_DE_LA_APP`, errores de color, contraste, `estiloTocado`,
    imagen con su validación, `tieneAlgoCargado`, `agregando` —el propio o el de `EdicionDeConsultorios`— y `puedeAgregar`),
    `cambiarDato`, `cambiarColor`, `cambiarTipoDeLetra`, `restablecerColores`, `elegirImagen(…, sePudoAbrir)`,
    `descartarImagen`, `agregar()` (duplicado local de la 007, después `EdicionDeConsultorios.agregar`; vacía con el paso 1
    hecho y, con estilo o imagen pendiente, llama a `abrirConPendiente`), y la pregunta de RF-64c (`antesDeSalir`,
    `confirmar`, `cancelar`, `soltar`). `CambiosSinGuardar` pasa a un guardián por tipo (`EDITOR`, `ALTA`; uno nuevo del
    mismo tipo reemplaza al viejo) y pregunta en ese orden por cada uno que tenga algo. La validación de la imagen pasó a
    `imagenElegida(nombre, bytes, sePudoAbrir)`, compartida con el editor. `AdminViewModel.formularioDeAlta` (con editor y
    `edicion`). En `ConsultoriosTab`, «Nuevo consultorio» usa el formulario (nombre, dirección, teléfono, aviso de
    reactivación, «Agregando…» y la pregunta); los campos de ícono y colores van en T21. Sin editor sigue el alta de la 007.
  - Tests: `FormularioDeAltaTest` 15 (tiempo virtual): arranca con los colores iniciales y sin contraste; color inválido no
    deja agregar hasta corregir o restablecer; teléfono obligatorio; sin conexión no agrega; aviso de reactivación previa
    (y no con un activo del mismo nombre); `tieneAlgoCargado` con un dato, el estilo tocado (no `2C7B90`) o una imagen;
    imagen inválida o que no se pudo abrir no se manda; «Agregando…», segundo toque sin efecto y alta en curso en otro
    lado; se vacía solo con el paso 1 hecho; con lo pendiente abre el editor; duplicado local de la 007; «Actualizar» no
    vacía; salir con el alta cargada pregunta con el texto de RF-64c; editor y alta preguntan cada uno, en orden, y un
    guardián nuevo reemplaza al viejo. Rojo visto antes de implementar (no compilaba). `./gradlew :core:data:jvmTest
    :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=dev` →
    `BUILD SUCCESSFUL`, core:data 4192 sin fallas (`PanelEstiloConsultorioTest` 31 sigue en verde).
  - Decisiones chicas: con cambios en el editor y en el alta, `antesDeSalir` pregunta por los dos (en orden) en vez de solo
    por el primero, para no descartar el alta sin preguntar; el «Guardando…» de la fila nueva sale de
    `PanelEstiloConsultorio.enCurso` (T18), así que el formulario no expone su propio `enCurso`; un duplicado que informa
    turnos en el paso 1 ya no dispara «Actualizar» (la 007 lo hacía): `ResultadoDelAlta` no distingue el motivo.
  - `core/data/.../admin/FormularioDeAlta.kt` (nuevo).
  - `CambiosSinGuardar` con dos guardias (editor y alta).
  - `AdminViewModel` arma el formulario, conecta `guardarDatos` y `agregar` de `EdicionDeConsultorios`, y pasa
    `pedirCambio` por `antesDeCambiarActivo` (plan §14.6).
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `FormularioDeAltaTest`:
      - arranca con los colores iniciales y sin aviso de contraste;
      - un color inválido no deja agregar;
      - el teléfono es obligatorio;
      - aviso de reactivación previa con un inactivo del mismo nombre;
      - `tieneAlgoCargado` con un dato, el estilo tocado o una imagen;
      - «Agregando…» y un segundo toque que no hace nada;
      - se vacía solo si el paso 1 salió bien;
      - con falla del paso 2 o 3, `PanelEstiloConsultorio` abre ese consultorio con lo pendiente;
      - el duplicado local de la 007 sigue avisando;
    - los casos de `CambiosSinGuardar` (salir con el alta cargada pregunta con el texto de RF-64c) están en verde;
    - compila `:features:admin:compileKotlinJvm`.

- [x] **T20. `DataTable` con acciones fijas y modo compacto (`core/ui`).** RF-54, RF-55
  - **Resultado (2026-12-29, sin commit):** en `core/ui/.../components/Tables.kt`, `DataTable` suma `accionesFijas = false`,
    `anchoCompacto: Dp? = null` y `columnasPrincipales = 1`. Sin ellos llama a `TablaDeSiempre`, que es el cuerpo de antes
    sin ninguna línea cambiada (el diff no borra nada) y sin `BoxWithConstraints`. Con ellos, `BoxWithConstraints` y la
    función pura `disposicionDeTabla(anchoDisponible, columnas, anchoAcciones, accionesFijas, anchoCompacto)` →
    `Tabla` / `TablaConAccionesFijas(desplazaColumnas)` / `Compacta`: con acciones fijas, las columnas se desplazan juntas
    (un `ScrollState` compartido entre cabecera y filas) y las acciones quedan pegadas a la derecha; en la compacta, arriba
    las principales y las acciones, abajo «Título: valor · …» (`partirColumnas`, `segundaLinea`). `anchoDeLaTabla` suma
    columnas, 16 dp de márgenes de la fila y acciones.
  - Tests: `DisposicionDeTablaTest` 5: sin los parámetros nuevos, `Tabla` para cualquier ancho (0 a 4000 dp); 840 dp con
    acciones fijas → acciones a la vista y sin desplazar (836 dp con las columnas del plan); poco ancho con acciones fijas →
    se desplazan solo las columnas; 360 dp con `anchoCompacto = 600` → compacta (y 600 ya no); partir columnas y segunda
    línea sin celdas vacías. Rojo visto antes de implementar (no compilaba). `./gradlew :core:ui:jvmTest
    :core:ui:compileKotlinWasmJs :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev` → `BUILD SUCCESSFUL`, core:ui
    35 sin fallas.
  - Decisiones chicas: `disposicionDeTabla` recibe también `accionesFijas` (sin él no se puede decidir el caso «igual que
    hoy»); la compacta gana a las acciones fijas por debajo de `anchoCompacto`. Que las columnas reales de «Consultorios»
    entren en 800 dp (RF-55, tablet, con la barra lateral) depende de los anchos que elija T21.
  - Parámetros nuevos `accionesFijas`, `anchoCompacto` y `columnasPrincipales`, con valores por omisión que no cambian
    las demás tablas. Función pura `disposicionDeTabla` (plan §14.7).
  - Hecho cuando:
    - `:core:ui:jvmTest` está en verde con `DisposicionDeTablaTest`:
      - 840 dp con acciones fijas → acciones a la vista;
      - 360 dp con `anchoCompacto = 600` → compacta;
      - sin los parámetros nuevos → igual que hoy, para cualquier ancho;
    - compilan `:core:ui:compileKotlinJvm` y `:core:ui:compileKotlinWasmJs`.

- [x] **T21. Interfaz: listado con Id y acciones visibles, editor en diálogo con las tres partes, y alta con ícono y
      colores.** RF-54 a RF-56c, RF-57, RF-61b, RF-61c, RF-61e, RF-62 a RF-64c, RF-66b (pantalla)
  - En `ConsultoriosTab`: las columnas Id, Consultorio, Dirección, Teléfono, Estado e Ícono; acciones fijas
    «Editar»/«Ver» y «Desactivar/Activar»; `anchoCompacto = 600.dp`; «Guardando…» en la fila nueva.
  - Editor en un `Dialog` de pantalla completa, con el título fijo y las partes «Datos», «Estilo» e «Ícono».
    `EstiloConsultorioScreen.kt` se parte en `EditorDeColores`, `SeccionDeIcono` y `VistasPrevias`, que se reusan en el
    alta («Ícono y colores (opcional)»).
  - Guardias al cambiar de solapa y en `onNavegar` de `MainShell` con `CambiosSinGuardar`.
  - Hecho cuando:
    - compilan `:features:admin:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs` y
      `:composeApp:compileDebugKotlinAndroid`;
    - `:core:data:jvmTest` y `:core:ui:jvmTest` siguen en verde;
    - en `devWeb` con una ventana de 1024 px: se ven el Id y las acciones sin desplazar; «Editar» abre el diálogo con el
      título a la vista; el selector de color y «Elegir imagen» abren desde el diálogo; la pestaña «Especialidades» se ve
      igual que antes (prueba rápida; la completa es T22).
  - **Resultado (2026-12-29, sin commit; código y compilación — la prueba en `devWeb` queda para hacer a mano):**
    - `ConsultoriosTab`: columnas Id (48, `TobbIds.numero`), Consultorio (130), Dirección (120), Teléfono (96,
      `telefonoDelListado`), Estado (88; «Guardando…» mientras la fila tiene un guardado o los pasos 2 y 3 del alta) e Ícono
      (72, miniatura de 28 dp o texto corto `textoCortoDelIcono`); acciones fijas «Editar»/«Ver» y «Desactivar/Activar»
      (184 dp; 112 en la compacta, una debajo de la otra); `anchoCompacto = 600.dp`, dos columnas principales. Total 754 dp:
      entra sin desplazar en la web con 1024 px (880 útiles con la barra lateral) y en una tablet de 800 dp (768 útiles; la
      barra lateral aparece recién desde 840). En 360 dp: Id, nombre y acciones arriba (306 de 328 útiles), el resto abajo.
      «Estilo e ícono» ya no existe.
    - `EstiloConsultorioScreen.kt`: `EditorDeConsultorioDialog` (`Dialog` con `usePlatformDefaultWidth = false`, título fijo
      arriba con «Cerrar», partes «Datos», «Estilo» —«Guardar estilo», «Restablecer los colores de la app», «Volver al estilo
      por defecto», vista previa— e «Ícono» con scroll; cerrar pregunta por RF-15; el snackbar del panel también adentro).
      Piezas reusables `EditorDeColores`, `VistasPrevias` y `SeccionDeIcono` (la vista previa web pasó de 320 a 280 dp para
      entrar en un teléfono).
    - Alta: «Ícono y colores (opcional)» desplegable con `SeccionDeIcono`, `EditorDeColores`, contraste, «Restablecer los
      colores de la app» y vista previa; aviso de RF-66b.
    - Guardias: al salir de la solapa «Consultorios», `AdminViewModel.antesDeSalirDeConsultorios` (→
      `CambiosSinGuardar.antesDeSalir`: editor y alta); `onNavegar` de `MainShell` ya usaba `antesDeSalir`, que desde T19
      incluye el alta. `SnackbarDelPanel` (interno) se reusa en el diálogo.
    - `DataTable` (core/ui) suma `celdasPropias` (opcional, solo en los modos de T20) para la miniatura; la tabla de siempre
      no cambia.
    - `./gradlew :core:data:jvmTest :core:ui:jvmTest :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
      :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev` → `BUILD SUCCESSFUL`;
      core:ui 35 sin fallas; core:data `UP-TO-DATE` (4192 en verde desde T19, sin cambios que lo afecten).

- [ ] **T22. Prueba manual del cambio contra la copia local de turnos (rama de T14) y cierre.** Criterios de finalización
      del cambio
  - **Resultado parcial (2026-12-29). Queda sin marcar: M10 a M16 necesitan navegador, emulador, Xcode o teléfono y no se
    hicieron. La spec no está validada.**
    - **Suites:** `./gradlew :core:data:jvmTest :core:crecimiento:jvmTest :core:ui:jvmTest :especialidades:clinica:jvmTest
      :especialidades:pediatria:jvmTest :especialidades:odontologia:jvmTest :features:admin:compileKotlinJvm
      :composeApp:compileKotlinWasmJs :composeApp:compileProductionExecutableKotlinWasmJs :composeApp:compileAndroidMain
      :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=dev --rerun-tasks --continue` → `BUILD SUCCESSFUL in 10m 15s`:
      core:data 4193, core:crecimiento 6, core:ui 35, clinica 39, pediatria 11, odontologia 247; 0 fallas, 0 errores (las
      E2E sin propiedades terminan enseguida y cuentan como pasadas). Web de release, solo compilada (no `releaseWeb`):
      `./gradlew :composeApp:compileKotlinWasmJs :composeApp:compileProductionExecutableKotlinWasmJs -Pentorno=release` →
      `BUILD SUCCESSFUL in 48s`. Turnos (`feature/consultorio-editar-api`, sin commit): `vendor/bin/phpunit` →
      `OK (576 tests, 1213 assertions)`. Un Gradle por vez.
    - **E2E `EstiloConsultorioE2ETest` ampliada** con `editar_datos_y_alta_en_tres_pasos_contra_la_copia_local` (mismas
      propiedades; exige el consultorio inventado inactivo). Contra la copia local (`http://localhost:8888/…/public/index.php`,
      consultorio 16, token de prueba del administrador creado con `TokenService::crear`): los dos casos en verde,
      **corridos por separado y con un minuto entre uno y otro**, porque juntos pasan el límite de 60 pedidos por minuto
      del grupo `api` de turnos (`Too Many Attempts`). Verificó, sin pantalla:
      - RF-59: con el 16 inactivo, «Guardar datos» → ««Prueba Spec010 Inventado» está inactivo: activalo para cambiar sus
        datos, el estilo o el ícono» y nada cambia en turnos;
      - RF-66 y RF-64: el alta con el mismo nombre en mayúsculas reactiva el 16 con su dirección y su teléfono de antes, le
        aplica el estilo y el ícono elegidos y avisa «Se reactivó … Se reemplazó el estilo que tenía. Se reemplazó el ícono
        que tenía.»;
      - RF-57: nombre, dirección y teléfono vacío (`0`) guardados en turnos y en la copia, con «Datos de «…» guardados en
        turnos.»; no tocan `foto` ni el estilo (RF-56);
      - RF-58: el nombre de otro activo (en minúsculas) → «Ya existe el consultorio «…» en turnos», sin cambios; RF-59: un
        teléfono inválido → el campo `TELEFONO`;
      - RF-61f: el refresco del tema de un médico trae el nombre y la dirección nuevos del catálogo común; RF-61g: el login
        con `?consultorio=16` muestra el nombre nuevo;
      - RF-64: un alta sin tocar los colores (`2C7B90`) ni ícono → solo el paso 1, `config: null`; un alta con colores e
        ícono → los tres pasos, estilo propio e ícono 300 × 300 en turnos, con el aviso de los tres; nada `dirty` (RF-46);
      - el caso viejo (M1 a M3, M6, M7 de T13) sigue en verde.
      Un primer intento falló por la prueba, no por la app: el primer consultorio activo de la base local tiene el nombre
      vacío y se usó como «duplicado»; ahora se elige un activo con nombre.
    - **Limpieza hecha:** se borraron los consultorios creados (17 y 18) y se volvió el `AUTO_INCREMENT` a 17; el 16 volvió a
      su `foto` (`c16_1798034689_dc6a15d2.png`, intacta: mismo SHA-1), `updated_at` y `activo = 0` por SQL (nombre, dirección,
      teléfono y estilo ya los había vuelto la prueba); se borraron los 12 íconos subidos en las corridas (`c16_17985…`,
      `c18_17985…`; la carpeta quedó con la misma lista que antes) y el token de prueba (id 40). `CHECKSUM TABLE
      consultorios` 3641656497 y `salud360_tokens` 1465342821, conteos 16 y 31 y `AUTO_INCREMENT` 17: idénticos a la foto de
      antes. Los logs de Gradle con el token se borraron.
    - **Pendiente de prueba manual** (pasos en la respuesta del implementador del 2026-12-29): M10 a M16 de abajo y lo que
      quedó de T13 (P1, P2, P3 —ahora con «Editar» en lugar de «Estilo e ícono»—, M1 a M9 en pantalla).
    - **Sigue en la copia local** (de T2, como estaba): el consultorio inventado 16 y su ícono (ver T13).

- [x] **Correcciones del reviewer, vuelta 1 del cambio (2026-12-29, sin commit).** CAMBIOS NECESARIOS por dos problemas del alta:
  1. **007 RF-37 / RF-64, duplicado de turnos en el paso 1:** `ResultadoDelAlta.duplicado` (nuevo, por omisión false) dice
     que turnos respondió `duplicado`; `FormularioDeAlta` recibe `actualizar` y, con un duplicado, vuelve a traer el
     catálogo (`AdminViewModel` le pasa `traerCatalogosDelAdministrador`, lo mismo que usaba `PanelConsultorios`). Otros
     motivos no actualizan.
  2. **RF-64, vaciar con el paso 1:** `EdicionDeConsultorios.agregar(alta, alCrear)` llama a `alCrear(consultorio)` en
     cuanto el paso 1 sale bien, antes de los pasos 2 y 3 (un error de quien llama no corta los pasos); el formulario se
     vacía ahí. Mientras `agregando`, el formulario no se puede tocar (datos, colores, tipo de letra, restablecer, imagen)
     y `antesDeSalir` sigue sin preguntar ni descartar. Lo pendiente sigue abriendo el editor al terminar. En pantalla, los
     campos, el editor de colores, «Elegir imagen» y «Restablecer…» quedan en solo lectura mientras se agrega.
  - De paso: el comentario de la primera línea de `13.sqm` dice «v13 -> v14» (solo comentario; la suite con las bases
    viejas sigue en verde) y la spec anota en «Cambios después de la aprobación» que, con el editor en un diálogo,
    «Desactivar» queda tapado y RF-56c se cumple solo por la lógica.
  - Tests primero (rojo: no compilaban): `EdicionDeConsultoriosTest` 15 (nuevo: `alCrear` llega antes de que llegue el
    `PUT …/estilo`; `duplicado` true con el 409 y false sin red, sin `alCrear`), `FormularioDeAltaTest` 17 (nuevos: se vacía
    con el paso 1 y queda bloqueado sin preguntar al salir, también antes del paso 1; un duplicado de turnos actualiza y
    otro motivo no). `./gradlew :core:data:jvmTest :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain -Pentorno=dev --rerun` → `BUILD SUCCESSFUL in 8m 9s`, core:data 4196 sin fallas.

- [x] **Corrección: título y subtítulo legibles sobre el primario (2026-12-30, decisión del usuario tras probar contra
      producción; sin commit).** RF-22, RF-24, RF-37, D25
  - Regla pura `colorLegibleSobre(color, fondo)` en `consultorio/EstiloReglas.kt`, con `contraste`, `CONTRASTE_MINIMO` y
    `textoSobre` de siempre (sin fórmula nueva): con 4,5:1 o más, el color del consultorio; si no (o si es inválido), blanco
    o negro, el de más contraste con el fondo; sin color, null; sin fondo válido, el color tal cual.
  - Se aplica en `temaDeLaApp` (`CabeceraDeLaBarraLateral.colorTitulo`/`colorSubtitulo` contra el primario; de ahí salen la
    cabecera, el nombre del médico elegido, las opciones, el indicador —su ícono va en el primario, legible porque el par ya
    cumple 4,5:1— y «Cerrar sesión» de `MainShell`, sin tocar `MainShell`), en `LoginTematizado` (`colorTitulo` de la
    cabecera del login) y en `VistaPreviaApp` del editor. La vista previa web, el aviso de RF-10 y el modo oscuro no cambian.
  - Tests primero (rojo: no compilaba): `EstiloReglasTest` +3 (el consultorio 10 `#635252` sobre `#635252` → blanco; claro
    sobre claro → negro; 4,48:1 → se reemplaza; `#ffffff` sobre `#2c7b90` y 4,54:1 se mantienen; sin color o sin fondo),
    `TemaReglasTest` +1 (cabecera del consultorio 10 en blanco; una legible se mantiene), `LoginTematizadoTest` +1 (título del
    login del consultorio 10 en blanco). `./gradlew :core:data:jvmTest :core:ui:jvmTest :features:admin:compileKotlinJvm
    :features:auth:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=release` →
    `BUILD SUCCESSFUL in 8m 48s`; core:data 4201 y core:ui 35 sin fallas. Con `-Pentorno=release` porque hay un `devWeb`
    corriendo en el worktree contra producción (no se tocó; el 8080 siguió escuchando).
  - Para ver: reabrir la web (el `devWeb` en curso no recompila solo) con un médico del consultorio 10: título, opciones e
    íconos de la barra lateral en blanco sobre `#635252`.

- [x] **Corrección: el secundario como texto, legible sobre el fondo (2026-12-30, decisión del usuario tras probar contra
      producción; sin commit).** RF-22
  - `core/ui/.../theme/TemaDeColores.kt`: regla pura `acentoDeTextoDe(oscuro, tema)` con el `contraste` de `ColoresCelda.kt`
    (sin fórmula nueva): en claro con tema, el secundario si llega a 4,5:1 contra `background` y `surface`; si no, el primario
    del consultorio si llega; si no, `LightColors.secondary`. En oscuro o sin tema, el secundario del esquema. `Salud360Theme`
    la provee en `LocalAcentoDeTexto`, y `colorDeTextoAcento()` la lee (fuera del tema, el secundario de Material).
  - Usos cubiertos (todos los de `secondary`/`tertiary` como texto o ícono en modo claro): `LinkButton` (color por
    omisión, `Buttons.kt`), el valor con link y su flecha (`Misc.kt`), «Guardando…» del editor (`EstiloConsultorioScreen.kt`).
    Sin cambio, solo en oscuro (el esquema oscuro es siempre `DarkColors`): `Cards.kt` (dos usos), `AgendaScreens.kt:740`,
    `HistoriaDeLaWeb.kt:198`. Ningún componente de Material que usa la app toma `secondary`/`tertiary` como color de contenido
    sobre la superficie (usan `primary` o los `*Container`, que no se tocan).
  - Tests primero (rojo: no compilaba): `AcentoDeTextoTest` 5 (consultorio 10 → `#635252`; ni secundario ni primario → el
    índigo de la app; secundario legible se conserva; oscuro y sin tema, como siempre; contraste WCAG). `./gradlew
    :core:data:jvmTest :core:ui:jvmTest :features:admin:compileKotlinJvm :features:turnos:compileKotlinJvm
    :features:hc:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=release` →
    `BUILD SUCCESSFUL in 33s`; core:ui 40 sin fallas; core:data `UP-TO-DATE` (4203 en verde, no depende de core:ui).
  - Con `./gradlew devWeb` (http://localhost:8080) y la rama `feature/consultorio-editar-api` servida en el MAMP, sobre
    consultorios inventados:
    - **M10.** Listado en ventanas de 1024 px y de 1280 px, en una tablet o un emulador de 800 dp y en un teléfono o
      emulador de 360 dp: Id, nombre y acciones a la vista sin desplazar (RF-54, RF-55).
    - **M11.** «Editar» abre el editor con el título a la vista; «Ver» en un inactivo, todo en solo lectura;
      desactivar/activar con cambios pregunta antes (RF-56, RF-56b, RF-56c).
    - **M12.** Cambiar nombre, dirección y teléfono:
      - leyenda al cambiar nombre o dirección, y la de teléfono vacío;
      - «Guardar datos» deshabilitado sin cambios;
      - duplicado contra un activo;
      - la web de turnos local muestra los datos nuevos (RF-57 a RF-61b).
    - **M13.** Altas:
      - sin tocar colores → sin estilo propio;
      - con colores e ícono → con los dos;
      - con un color inválido → no deja agregar;
      - salir con el alta a medio cargar pregunta;
      - reactivar un inactivo con lo elegido muestra los avisos;
      - si se puede provocar que falle el paso 3 (por ejemplo, cortando el MAMP justo después de crear), se abre el
        editor para reintentar; si no se puede provocar, lo cubre `EdicionDeConsultoriosTest` y se anota así (RF-62 a
        RF-67).
    - **M14.** Un médico de un consultorio renombrado ve el nombre nuevo en la barra lateral al volver a abrir la app; el
      login con `?consultorio=<id>` muestra el nombre nuevo (RF-61f, RF-61g).
    - **M15.** Un consultorio sin estilo propio abre el editor con los colores de la app, sin aviso de contraste;
      «Restablecer los colores de la app» no pide nada a turnos (RF-61c, RF-61e).
    - **M16.** Contra un turnos sin el pedido nuevo (la rama de T3 o `origin/main`), «Guardar datos» muestra el texto de
      RF-60 y el estilo y el ícono se guardan igual.
  - Hecho cuando:
    - M10 a M16 están marcados acá con su resultado (o los deja anotados el usuario como pendientes);
    - todos los `jvmTest` del repo y el phpunit de turnos están en verde;
    - los consultorios inventados y los tokens se limpiaron de la base local de turnos;
    - `specs/README.md` y `MEMORY.md` están actualizados;
    - nada se probó contra producción ni se pusheó.
