# Plan 010 — Colores e ícono del consultorio

Estado: §1 a §13 aprobados e implementados (T1 a T12; falta la prueba manual de T13). **§14 (cambio de requisitos del
2026-12-28: editar el consultorio completo) en borrador**, con las tareas T14 a T22. Parte de la spec 010 aprobada (D1 a
D25), de los ajustes de redacción del 2026-12-23 y del cambio aprobado del 2026-12-28. Incluye lo que la spec dejó para
el plan (D18): rutas, ramas, archivos y número de migración.

**Respuestas del usuario a las dudas de la primera versión (2026-12-23):**
1. No hay barra superior. El ícono, el título y el subtítulo van en la cabecera de la barra lateral (pantallas anchas);
   en teléfonos, la barra inferior solo toma los colores. La spec se ajustó (RF-24 y relacionados).
2. El botón del login sigue diciendo «Iniciar sesión». La spec se corrigió.
3. La rama `feature/consultorio-estilo-api` de turnos la crea el usuario desde `origin/main` (`0b931f5`).
4. Las T5 y T8 de la primera versión (datos, y pantalla con selectores) se parten: quedan 13 tareas, en una sola entrega
   (§13).
5. `11.sqm` (de v11 a v12) está autorizada (**renumerada a `13.sqm`, de v13 a v14, el 2026-12-29: ver §4.1**), con una precondición: que el usuario confirme que el 11 está libre en todas
   las ramas (T5).

## 1. Resumen

- **Turnos (repo aparte, copia local):** cinco pedidos con sesión (guardar estilo, subir, quitar y pedir el ícono, más
  `config` y versión del ícono en los dos catálogos) y dos públicos para el login (consulta e ícono), con reglas puras y
  phpunit.
- **App:**
  - una migración local (`13.sqm`; reservada como `11.sqm`, ver §4.1) que suma las columnas del estilo y del ícono a `consultorio`;
  - reglas puras en `core/data`: color, contraste, imagen, consultorio del tema y parámetro del link;
  - un repositorio de estilos e íconos, con el ícono guardado en `ArchivoStore`;
  - el tema en `Salud360Theme`, y en `MainShell` la cabecera del consultorio en la barra lateral y los colores en las
    dos barras;
  - el editor en la pestaña «Consultorios» del panel;
  - el login tematizado, solo en la web.
- **Sin dependencias nuevas.** El selector de color se dibuja con Compose. La subida multipart usa
  `submitFormWithBinaryData`, que ya viene en `ktor-client-core`. La validación de la imagen lee la cabecera PNG o JPEG
  en Kotlin puro.

## 2. Dónde se trabaja

| Qué | Dónde | Rama |
|---|---|---|
| App | Worktree `/Users/rodrigobanegas/AndroidStudioProjects/salud360-consultorio` | `feature/consultorio-colores-icono` (desde `origin/main`) |
| Turnos | `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage` (base local `tobb`, MAMP) | `feature/consultorio-estilo-api` (desde `origin/main`, `0b931f5`; **la crea el usuario**) |

**Rama de turnos.** La crea el usuario desde `origin/main` (`0b931f5`). Ese commit es el mismo de `feature/api-publica` y
ya trae la 007 (`consultorios-admin`) y la API pública. El `main` local está atrasado (`1fa2364`) y no se usa. Las tareas
de turnos dan por hecho que la rama existe y está en uso; lo primero que hace T1 es comprobarlo (`git branch --show-current`
y `git log -1` en `0b931f5` o descendiente). Si no, para y avisa.
- En turnos, **pushear a `main` despliega a producción** (GitHub Actions): no se pushea nada.
- El hook `.githooks` exige `gh` activo en `rodri89` para commitear.

**Orden de despliegue** (producción, con aprobación aparte y fuera de este plan):
1. Turnos primero. Sus cambios son aditivos y una app vieja los ignora.
2. Después la app. Una app nueva contra un turnos viejo funciona por RF-43, RF-49, RF-50 y RF-51.

## 3. Cambios en turnos (fuera de este repo)

Todo bajo `/api/salud360/`, PHP 7.1 / Laravel 5.8, con el estilo de la 007: reglas puras en `app/Services/Salud360/`,
controladores en `app/Http/Controllers/Api/Salud360/` y respuestas `ok` / `error(mensaje, status, codigo)` de
`Salud360Controller`.

### 3.1 Reglas puras (con phpunit)

**`EstiloConsultorioReglas`**
- Las 6 claves que ya usa la web en `consultorios.config`: `color_primario`, `color_secundario`, `color_terciario`,
  `titulo_color`, `subtitulo_color` y `titulo_tipo_letra`.
- `normalizarColor`: acepta `^#?[0-9a-fA-F]{6}$` y lo devuelve como `#` y minúsculas; cualquier otra cosa da null.
- Los 7 tipos de letra son **exactamente los valores CSS del `<select>` de la web**: `Arial, sans-serif`,
  `Helvetica, sans-serif`, `'Times New Roman', serif`, `Georgia, serif`, `Verdana, sans-serif`,
  `'Trebuchet MS', sans-serif` y `'Segoe UI', sans-serif`.
- `validarCuerpo`:
  - `{estilo: {6 claves}}` o `{estilo: null}`;
  - si falta `estilo`, una clave o un valor es inválido → `datos_invalidos` con `campo`.
- `configParaRespuesta`:
  - `null` si la columna es null o vacía;
  - el objeto decodificado tal cual (las claves que tenga);
  - `{}` si el JSON está roto (para la app es un estilo a medias, nunca «sin estilo propio»).
- `versionDelIcono`: null si `foto` está vacía o es `consultorio_sin_foto.png`; si no, el nombre del archivo (D9).

**`IconoConsultorioReglas`**
- `tipoPorFirma`: PNG (`89 50 4E 47 0D 0A 1A 0A`), JPEG (`FF D8 FF`) u otro.
- Constantes: `MAXIMO_BYTES = 2097152` y `MAXIMO_LADO = 4096`.
- `motivo(tamaño, tipo, ancho, alto, errorDeSubida)`, que devuelve un código:
  - `imagen_grande` (también para `UPLOAD_ERR_INI_SIZE` o `UPLOAD_ERR_FORM_SIZE`);
  - `imagen_tipo`;
  - `imagen_danada` (sin dimensiones, o `UPLOAD_ERR_PARTIAL` / `NO_FILE`);
  - `imagen_dimensiones`.
- `nombreDeArchivo(id, segundos, azar)` → `c<id>_<segundos>_<azar>.<png|jpg>`. Cambia en cada subida.
- `nombreSeguro(foto)`: sin `..` ni `/`.

**`ConsultorioPublicadoReglas::publicado(activo, id, ocultosEnWeb, publicadosEnApi)`**
- Es `activo && (id ∉ ocultosEnWeb || id ∈ publicadosEnApi)`, con las listas de `config('publico.ocultar_en_web')` y
  `config('publico.consultorios')` (`ReservaPublicaReglas::parsearListaIds`).
- Es el mismo criterio que la web (`routes/web.php` lista los activos sin los ocultos) y que la API pública (D3).

**Tests nuevos:**
- `tests/Unit/Salud360EstiloConsultorioReglasTest.php`;
- `tests/Unit/Salud360IconoConsultorioReglasTest.php`;
- `tests/Unit/Salud360ConsultorioPublicadoReglasTest.php`.

### 3.2 Pedidos con sesión (middleware `salud360`)

| Pedido | Quién | Qué hace | Respuestas |
|---|---|---|---|
| `GET catalogos` (cambia) | todos | Cada consultorio suma `config` (siempre presente: `null` u objeto) y sigue mandando `foto` | — |
| `GET consultorios-admin` (cambia) | admin | Cada fila (`ConsultoriosReglas::fila`) suma `foto` y `config`; también en las respuestas de `POST consultorios` y `PUT consultorios/{id}/activo` | — |
| `PUT consultorios/{id}/estilo` (nuevo) | admin | `{estilo: {...6}}` o `{estilo: null}`. Escribe solo `config` y `updated_at`. Repetir null sobre null es ok | 200 `{consultorio: fila}` · 403 `sin_permiso` · 404 `consultorio_no_encontrado` · 409 `consultorio_inactivo` · 422 `datos_invalidos` + `campo` |
| `POST consultorios/{id}/icono` (nuevo) | admin | Multipart, campo `icono`. Valida (3.1) con `getimagesize` y lo procesa igual que la web: `Image::make()->resize(300, 300)->save('images/consultorios/<nombre>')`, con la misma ruta relativa que `ConsultorioController`. Escribe solo `foto`. No borra el archivo anterior (la web tampoco) | 200 `{consultorio: fila}` · 403 · 404 · 409 · 422 `imagen_tipo`, `imagen_grande`, `imagen_danada` o `imagen_dimensiones` |
| `DELETE consultorios/{id}/icono` (nuevo) | admin | `foto = 'consultorio_sin_foto.png'`. Idempotente | 200 `{consultorio: fila}` · 403 · 404 · 409 |
| `GET consultorios/{id}/icono` (nuevo) | cualquier usuario de la app (D21) | Devuelve los bytes con su `Content-Type` real (`finfo`) y `Cache-Control: private, max-age=86400`. Busca el archivo como `fotoMedico`: `public_path`, `DOCUMENT_ROOT`, `../public_html` y, por último, su URL | 200 bytes · 404 `consultorio_no_encontrado` · 404 `sin_icono` · 404 `icono_no_encontrado` |

- Un turnos viejo responde 404 **sin `codigo`** («ruta inexistente»); la app lo distingue así (RF-49, RF-51).
- Un `413` del servidor web (`post_max_size`) la app lo trata como `imagen_grande`.
- Controlador nuevo: `ConsultorioEstiloController` (`estilo`, `subirIcono`, `quitarIcono`, `icono`). Las rutas van en
  `routes/api.php`, junto a las de la 007, con `->where('id', '[0-9]+')`.

### 3.3 Pedidos públicos del login (sin sesión)

- `GET /api/salud360/publico/consultorios/{id}`:
  - 200 `{ok, consultorio: {id, nombre, estilo, icono_version}}`;
  - nada de dirección, teléfono ni médicos.
- `GET /api/salud360/publico/consultorios/{id}/icono`:
  - 200 bytes;
  - 404 `sin_icono` si es un consultorio publicado sin ícono;
  - 404 `icono_no_encontrado` si falta el archivo.
- Para inexistente, inactivo y no publicado, los dos responden lo mismo: 404
  `{ok: false, codigo: "consultorio_no_disponible", mensaje: "El consultorio no está disponible."}`, con el mismo cuerpo
  en los tres casos (D19).
- Van **fuera** del grupo `salud360` y dentro del prefijo `salud360`:
  - el `Salud360Cors` global ya responde `Access-Control-Allow-Origin: *` sin `Allow-Credentials`, así que cualquier
    origen puede llamarlas sin credenciales (D20), sin tocar CORS;
  - el límite es `throttle.publico:60,1,login_consultorio`, con el **mismo contador para las dos** (D20); al pasarse,
    429 `limite`.
- Ojo: el grupo `api` ya trae `throttle:60,1` por IP, compartido con todas las rutas de la API (eso ya es así hoy).
  Corre antes que `throttle.publico` y tiene el mismo tope, así que en la práctica corta ese, con el cuerpo genérico de
  Laravel. Por eso (decisión del usuario del 2026-12-23, al implementar T3) `app/Exceptions/Handler.php` responde
  `{ok: false, mensaje, codigo: "limite"}` a un `ThrottleRequestsException` **solo** en `api/salud360/publico/*`
  (`ConsultorioPublicadoReglas::esRutaDelLogin` y `cuerpoDeLimite`, con phpunit). El resto de la aplicación, incluida la
  API pública `api/publico/...`, sigue igual.
- Controlador nuevo: `ConsultorioPublicoController` (`consulta`, `icono`).
- La app agrega `?v=<versión>` a las URL de los íconos (con y sin sesión) para que ninguna caché le devuelva una versión
  vieja; turnos ignora ese parámetro.

### 3.4 Documentación y prueba en turnos

- Sección «Estilo e ícono del consultorio (spec 010 de Salud 360)» en `md/API_SALUD360.md`, con ejemplos que usan
  consultorios inventados.
- **Tests:** `PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit --testsuite Unit`, más `php -l` en
  cada archivo y `php artisan route:clear`.
- **Por HTTP:**
  - curl contra la copia local con tokens de prueba (`TokenService::crear` desde un script que haga bootstrap del
    Kernel; se borran al final);
  - **solo sobre un consultorio inventado** creado para la prueba con `POST consultorios` y después desactivado;
  - se anotan conteos y `CHECKSUM TABLE consultorios` antes y después;
  - la base local es una copia con datos reales: no se copia nada de ella a docs ni a tests.
- **Con el navegador:** la página del consultorio inventado en la web de turnos local (`modelo_plantilla`) se ve con los
  colores y el ícono cargados por la API.

## 4. Base local

### 4.1 Número de migración

**Cambio después de la aprobación (2026-12-29): `13.sqm` (v13 → v14).** `main` publicó la `12.sqm` de la spec 011
(esquema v13) y una base v13 nunca correría una `11.sqm`, así que el usuario autorizó renumerarla con el mismo contenido
(`git mv`). Los tests que fijan la versión pasan a 14 y las bases viejas simuladas quitan también las columnas de la 13
(`quitarColumnasDeLaV14`). Lo que sigue es la historia de la reserva original.

**`11.sqm` (v11 → v12), autorizada por el usuario el 2026-12-23.** En este worktree la última es `10.sqm` (esquema
v11).

**Precondición de T5:** que el usuario confirme que el 11 está libre en todas las ramas. Para comprobarlo:
`git fetch --all`, `git branch -a` y
`git ls-tree -r --name-only <rama> core/database/src/commonMain/sqldelight/com/salud360/core/database/migrations`
para `origin/main`, `hc_odontologia`/`origin/hc_odontologia`, `hc-general`, `improve-search-patient` y cualquier
`feature/*` o `hc-*`.

Sin esa confirmación, T5 no empieza. Si alguna rama ya tiene `11.sqm`, se para, se vuelve a preguntar y se corrige este
plan con el número que quede.

### 4.2 `13.sqm` (antes `11.sqm`) y `Turnos.sq`

Columnas nuevas **al final** de `consultorio`, una sentencia por columna, como en `10.sqm`:

```
ALTER TABLE consultorio ADD COLUMN color_terciario TEXT;
ALTER TABLE consultorio ADD COLUMN color_titulo TEXT;
ALTER TABLE consultorio ADD COLUMN color_subtitulo TEXT;
ALTER TABLE consultorio ADD COLUMN tipo_letra TEXT;
ALTER TABLE consultorio ADD COLUMN estilo_estado INTEGER NOT NULL DEFAULT 0;   -- 0 sin dato, 1 sin estilo propio, 2 con estilo
ALTER TABLE consultorio ADD COLUMN icono_version TEXT;
ALTER TABLE consultorio ADD COLUMN icono_estado INTEGER NOT NULL DEFAULT 0;    -- 0 desconocido, 1 sin ícono, 2 guardado, 3 no dibujable, 4 no se pudo descargar
ALTER TABLE consultorio ADD COLUMN icono_ruta TEXT;                           -- clave en ArchivoStore
```

- `color_primario` y `color_secundario` ya existen y se reusan. Hoy nadie los escribe desde turnos; con
  `estilo_estado = 0` no cuentan.
- `foto` queda como columna vieja, sin uso. La versión va en `icono_version` (ver decisión 2).
- El mismo `CREATE TABLE` en `Turnos.sq`, con las columnas al final.
- Consultas nuevas en `Turnos.sq`:
  - `guardarEstiloConsultorio`: un `UPDATE` de solo las columnas del estilo;
  - `guardarIconoConsultorio`: un `UPDATE` de `icono_version`, `icono_estado` e `icono_ruta`;
  - `rutasDeIconos`;
  - `borrarEstilosEIconos` (RF-52).
- **Ninguna marca `dirty`** (RF-46).

### 4.3 La trampa del `upsert` posicional

`upsertConsultorio` es `INSERT OR REPLACE ... VALUES ?`. Hoy arman un `Consultorio` desde turnos:
- `AgendaTurnosOnline.guardarDeTurnos`;
- el alta de desconocidos en `sincronizarAdministracion`;
- `TurnosImportador.importarConsultorio`;
- `server/TurnosBridge.kt`.

Si no copian los campos nuevos del `previo`, **cada catálogo borraría el estilo y el ícono**. Por eso:
- `Consultorio` suma los campos al final, con valores por omisión;
- hay una función `conEstiloEIconoDe(previo)` que los copia;
- cada uno de esos lugares la usa;
- un test por camino lo fija.

`TurnosBridge` (`:server`) sigue compilando porque los campos nuevos tienen valor por omisión.

### 4.4 Tests de migración

Los tests que simulan una base vieja (los que en la T80 de la 005 sumaron `DROP COLUMN remoto_id`) pasan a v14 (antes v12) y suman
el `DROP` de las columnas nuevas. Test nuevo `MigracionEstiloConsultorioTest`: una base v11 con un consultorio migra y
queda igual, con `estilo_estado = 0` e `icono_estado = 0`.

## 5. Lógica pura (`core/data`, commonMain, sin Compose ni red)

Paquete nuevo `com.salud360.core.data.consultorio`.

| Archivo | Funciones | RF |
|---|---|---|
| `EstiloReglas.kt` | `normalizarColor`; `TipoDeLetra` (los 7 nombres ↔ valor CSS); `estiloInformadoDe(obj: JsonObject)` → `SinDato` (no está la clave `config`) / `SinEstiloPropio` (`null`) / `ConEstilo(valores, camposInvalidos)`; `valoresDelFormulario` (defaults de la web + aviso «Turnos no tiene un valor válido para: …»); `cuerpoParaGuardar`; `contraste(a, b)` (WCAG 2.x); `avisosDeContraste` (los 4 pares y sus textos); `textoSobre(fondo)` → blanco o negro | RF-2, RF-3, RF-7, RF-8, RF-10, RF-11, RF-22, D8, D17 |
| `IconoReglas.kt` | `formatoPorFirma` (PNG, JPEG, HEIC, WebP, GIF u otro); `dimensiones` (IHDR del PNG, SOFn del JPEG); `validarIcono(bytes)` → ok o motivo con los textos de RF-17; `esSinIcono(version)`; `sePuedeDibujar` | RF-4b, RF-16, RF-17, RF-21, D10, D22 |
| `TemaReglas.kt` | `consultorioDelTema(rol, principal, activosDeLaSecretaria, ultimoAplicado)`; `temaDeLaApp(consultorio, nombreUsuario, rol)` → colores por rol (null = el de la app, RF-26), título (o null, RF-24), subtítulo «<Nombre> · Médico/Secretaria» e ícono | RF-22 a RF-29, RF-33, RF-35 |
| `LinkDelConsultorio.kt` | `leerParametroConsultorio(query)` → `Ninguno` / `Recordar(id)` / `Borrar` / `Ignorar`: decodifica `%xx`, aplica `^[1-9][0-9]{0,9}$` con tope 2147483647, ignora el parámetro repetido, y `0` o vacío borran | RF-36, RF-38, RF-39, D4 |

- El «hoy» no interviene en ninguna regla.
- El reloj solo aparece en `updated_at`, como en el resto del repo (`ahoraMillis`).

## 6. Datos (`core/data`)

### 6.1 Red

`network/TurnosOnlineClient.kt` suma tres funciones:
- `tobbBytes(ruta, params)` → `Bytes(bytes)` o `Fallo(status, codigo)`, con el token de la sesión;
- `tobbMultipart(ruta, campo, nombre, bytes)` con `submitFormWithBinaryData`;
- `publicoGet(ruta)` y `publicoBytes(ruta)`, que **nunca** mandan `Authorization` ni `X-Salud360-Token` (RF-40, sin
  credenciales).

En `TobbDtos.kt`:
- `TobbConsultorio` y `TobbConsultorioDelAdmin` suman `foto: String? = null`;
- `config` no va en el DTO: se lee del `JsonObject` crudo de cada elemento con `estiloInformadoDe`, porque
  kotlinx.serialization no distingue «clave ausente» de `null` con `coerceInputValues` (D8, RF-50).

### 6.2 `repos/EstiloDeConsultorios.kt` (nuevo)

Recibe `db`, `TurnosOnlineClient`, `ArchivoStore`, `AlmacenDeTexto`, el origen (el turnos actual) y un `CoroutineScope`
propio con `SupervisorJob`.

- `aplicarDelCatalogo(id, informado, versionInformada)`:
  - escribe solo las columnas del estilo y del ícono;
  - con `SinDato`, conserva lo guardado (RF-50);
  - si cambió la versión, deja el ícono pendiente de descargar.
- `traerIcono(id, version)`:
  - pide `GET consultorios/{n}/icono?v=` y aplica la tabla de RF-49;
  - con una versión nueva, guarda la imagen nueva y **borra la anterior** de `ArchivoStore` (RF-31, RF-53);
  - un formato que no se dibuja queda `icono_estado = 3` y no se vuelve a pedir hasta otra versión (RF-4b);
  - un fallo de red queda `4` y conserva la copia (RF-4).
- `guardarEstilo(id, estilo?)`, `subirIcono(id, nombre, bytes)` y `quitarIcono(id)`:
  - corren en el scope propio, así que salir de la pantalla no los cancela (RF-15b);
  - escriben la copia **solo con la respuesta de turnos** (RF-46);
  - después de subir, descargan el ícono procesado en 300 × 300 (RF-18);
  - mapean los códigos de turnos a los motivos de RF-12, RF-17 y RF-19;
  - un 404 sin `codigo` da el texto de RF-51;
  - publican el resultado en `avisos: SharedFlow<AvisoDeEstilo>`.
- `refrescarParaElTema(sesion)` (RF-30):
  - lee `GET catalogos`, un pedido que ya existe y que cualquier usuario puede hacer;
  - aplica el estilo y la versión de los consultorios que vienen (solo esas columnas: no cambia nombre, estado ni
    vigencia, regla de la 007);
  - después baja el ícono del consultorio del tema, si cambió;
  - sin conexión no hace nada.
- `refrescarIconosDelPanel(ids)`: RF-4c.
- `limpiarSiCambioElTurnos()` (RF-52): compara `estilo010.origen` en el almacén con el turnos actual (`mismoTurnos`); si
  cambió, ejecuta `borrarEstilosEIconos`, borra los archivos y guarda el origen nuevo.

**Ganchos en código que ya existe** (parámetro opcional `estilos: EstiloDeConsultorios? = null`, así los tests viejos no
cambian):
- `AgendaTurnosOnline.sincronizarAdministracion` y `traerConsultoriosAdmin` llaman a `aplicarDelCatalogo` con el objeto
  crudo de cada consultorio;
- `crearConsultorio` y `cambiarActivoConsultorio` hacen lo mismo con la fila que devuelven.

### 6.3 `repos/TemaDelConsultorio.kt` (nuevo)

- Combina `AuthRepository.sesion` y la fila del consultorio del tema (`consultorioPorId` como `Flow`) en
  `StateFlow<TemaDeLaApp?>`, usando `consultorioDelTema` y `temaDeLaApp`.
- Los consultorios activos de la secretaria son los `Secretaria.consultorioIds`, que el perfil de turnos ya trae solo
  activos (D7).
- **Último tema aplicado** (RF-33): se guarda en el almacén, en `tema010.ultimo.<usuarioId>`, por usuario. Así una
  sesión nunca ve el tema de otro usuario (RF-34).
- Expone los bytes del ícono, leídos de `ArchivoStore`.

### 6.4 `repos/LoginTematizado.kt` (nuevo, solo lo usa la web)

- Claves en el almacén (`Settings` = `localStorage` en la web): `login010.recordado` y `login010.datos` (JSON con
  nombre, estilo, versión y ruta del ícono). El ícono va en `ArchivoStore` (IndexedDB).
- `alAbrir(parametro)` aplica RF-36, RF-38 y RF-39.
- `cargar()`:
  - pide `GET publico/consultorios/{id}` y, si cambió la versión, el ícono público;
  - aplica RF-40 a RF-43b: `consultorio_no_disponible` borra; red caída, timeout o 429 usan lo guardado; un 404 sin
    `codigo` usa lo guardado y no borra;
  - expone `StateFlow<TemaDelLogin?>`.
- No depende de la sesión (RF-44): el login lo vuelve a mostrar al cerrar sesión.

### 6.5 Panel: `admin/PanelEstiloConsultorio.kt` (nuevo)

Sigue el patrón de `PanelConsultorios`: recibe el scope y lambdas, sin Compose. Maneja:
- el consultorio abierto y los valores en edición; la imagen elegida y su validación (RF-16, RF-17);
- `hayCambiosSinGuardar` (RF-15), comparando contra lo guardado;
- el conjunto `enCurso` (RF-14);
- las confirmaciones con los textos de RF-13, RF-15 y RF-20;
- `puedeEditar`: activo (RF-6), con conexión (RF-5) y sin un guardado en curso;
- los avisos de RF-11, RF-12, RF-18 y RF-19.

### 6.6 Koin

En `DataModule.kt` se agregan `single` para `EstiloDeConsultorios`, `TemaDelConsultorio` y `LoginTematizado`, y se pasa
`estilos` a `AgendaTurnosOnline`. Son líneas aditivas en un archivo compartido.

## 7. Interfaz

### 7.1 `core/ui`

- **`Salud360Theme(darkTheme, tema: TemaDeColores? = null)`:**
  - en modo claro con tema, `lightColorScheme` con `primary`/`onPrimary`, `secondary`/`onSecondary` y
    `tertiary`/`onTertiary`; los `on*` en blanco o negro con `textoSobre` (RF-22), y lo que falta, de `LightColors`
    (RF-26);
  - en modo oscuro, `DarkColors` siempre (RF-23).
- **`LocalMarca` (pincel):**
  - por omisión es `BrandGradient`; en modo claro con color primario es un `SolidColor(primario)`;
  - lo usan `PillButton`, la cabecera de `Cards` y la de `Tables`;
  - las secciones de HC que pintan `BrandGradient` directamente (pediatría y laboratorio) **no se tocan**, para no pisar
    a las ramas de HC.
- **`LocalCabeceraDelConsultorio`**: ícono, título, subtítulo y colores del título y del subtítulo (RF-24). Lo lee la
  barra lateral de `MainShell`; la barra inferior no lo usa.
- **`components/SelectorDeColor.kt`**: diálogo con tono, saturación y brillo hechos con `Slider`, muestras y campo de
  texto. Sin dependencias (RF-7).
- **`platform/SelectorDeImagen.kt`**:
  - `expect fun rememberSelectorDeImagen(onElegida: (nombre, bytes) -> Unit)` y `decodificarImagenUi`, con `actual` en
    android, ios, wasmJs y jvm;
  - es una copia chica de `rememberFilePicker` de `features/hc`, para no tocar archivos de HC (decisión 5);
  - en iOS es un gancho `IosSelectorDeImagen` que se registra desde `iosApp` en Swift (`PHPickerViewController`, que
    devuelve los bytes originales: un HEIC llega como HEIC y lo rechaza RF-17).

### 7.2 `composeApp`

- **`App.kt`:**
  - al arrancar, `estilos.limpiarSiCambioElTurnos()` antes de `auth.restaurar()` (RF-52);
  - `Salud360Theme(tema = if (sesion == null) temaDelLogin else temaDeLaApp)`; el administrador nunca tiene tema
    (RF-28);
  - `LaunchedEffect(sesion?.token, consultorioDelTemaId)` llama a `estilos.refrescarParaElTema(sesion)`: corre al
    iniciar sesión y en cada arranque con sesión guardada, no en `ON_RESUME` (RF-30);
  - el `appScope` junta los `avisos` de `EstiloDeConsultorios` para el snackbar del administrador (RF-15b).
- **`MainShell.kt`:**
  - **No se agrega barra superior** (decisión del usuario).
  - **`BarraLateral`** (pantallas anchas, ≥ 840 dp):
    - el fondo usa `LocalMarca` (el color primario en modo claro con estilo propio; si no, el degradado de siempre);
    - con consultorio del tema, la cabecera reemplaza el logo y «Salud 360» por el ícono del consultorio (o el logo,
      si no tiene o no se dibuja) y el nombre del consultorio en el color del título;
    - la línea del nombre del usuario se reemplaza por el subtítulo «<Nombre Apellido> · Médico/Secretaria», en el
      color del subtítulo;
    - la foto del médico se queda donde está;
    - los textos van en `labelSmall`, con máximo 2 líneas y elipsis: la barra mide 112 dp;
    - sin nombre conocido del consultorio, el título es «Salud 360» (RF-24);
    - las opciones, sus íconos y el botón «Cerrar sesión» van en el color del título; el indicador de la opción elegida
      también, con el ícono elegido en el color primario (RF-22, RF-24);
    - en modo oscuro o sin estilo propio, la cabecera mantiene el ícono, el título y el subtítulo con los colores de
      siempre: blanco sobre el degradado (RF-23, RF-25);
    - sin consultorio del tema, o con sesión de administrador, la barra queda exactamente como hoy (RF-27, RF-28).
  - **`NavigationBar`** (teléfonos): sin ícono ni textos del consultorio. En modo claro con estilo propio, la opción
    elegida (ícono y texto) va en el color primario y el indicador en el primario al 16 % de opacidad; el fondo sigue
    en `surface` (RF-22, RF-24).
  - `onNavegar` consulta `CambiosSinGuardar` (un `single` en memoria que pone el panel) antes de salir de
    «Administración» (RF-15).
- **`wasmJsMain/main.kt`**: lee `window.location.search` y llama a `LoginTematizado.alAbrir(...)` antes de montar `App`
  (RF-36 a RF-39). Android e iOS no lo hacen (RF-45).

### 7.3 `features/auth/LoginScreen.kt`

Con `TemaDelLogin`:
- cabecera de la tarjeta en el color primario, con el ícono (o el logo, RF-43b) y el nombre en el color del título;
- el botón «Iniciar sesión» (el texto no cambia) con `LocalMarca` y el texto en blanco o negro (RF-37);
- en modo oscuro, los colores oscuros con el ícono y el nombre.

### 7.4 `features/admin`

- `AdminScreens.ConsultoriosTab` suma la columna «Ícono» (miniatura, «Sin ícono» o «Cargando ícono…») y la acción
  «Estilo e ícono».
- Archivo nuevo `EstiloConsultorioScreen.kt`:
  - las 5 filas de color (muestra, código, selector) y el desplegable de tipo de letra;
  - la vista previa web (barra, cabecera, ícono y pie) y la de la app (una barra lateral en miniatura con la cabecera
    de RF-24, y botones principales, secundarios y acentos);
  - los avisos de contraste y la leyenda del tipo de letra;
  - la sección del ícono: «Elegir imagen», vista previa con el aviso de 300 × 300, «Subir ícono» y «Quitar ícono»;
  - las confirmaciones;
  - las leyendas de inactivo y sin conexión.
- Al cambiar de solapa o de consultorio, o al tocar «Actualizar», se pregunta antes de descartar (RF-15).
- `AdminViewModel` arma el `PanelEstiloConsultorio` y le pasa la conexión (`ObservadorDeConexion`).

## 8. Sin conexión y reconciliación

- El tema y el login se dibujan con la base o el navegador (RF-32, RF-42).
- El panel muestra lo guardado y deshabilita las acciones (RF-5).
- Nada queda pendiente: los cambios solo existen después de la respuesta de turnos (RF-46).
- La próxima lectura (arranque, login o «Actualizar») trae lo que haya en turnos, también lo cambiado desde la web.
- Si la app se cierra con un guardado en curso, manda lo que diga turnos en la próxima lectura (RF-15b).

## 9. Decisiones

1. **Rutas públicas en `/api/salud360/publico/...`.** Así heredan el CORS `*` de `Salud360Cors` (D20).
   - *Descartado:* ponerlas en `/api/publico/`. Su CORS solo deja entrar a los dominios de `PUBLICO_CORS_ORIGINS`;
     habría que tocar ese middleware y la web de Salud 360 corre en dominios que cambian según el entorno.
2. **Versión del ícono en una columna nueva (`icono_version`).**
   - *Descartado:* reusar `foto`. Puede tener restos de versiones viejas de la app y se confundiría con «ícono vigente».
3. **«No disponible» = 404 con `codigo: consultorio_no_disponible`.** Es el mismo patrón que la 007 (un `codigo` propio
   frente a la ruta inexistente sin `codigo`) y la app ya lo distingue con `TobbException.codigo`.
   - *Descartado:* 200 con `disponible: false`, porque mezcla un error con un éxito.
4. **`config` leído del JSON crudo.**
   - *Descartado:* un DTO con `JsonElement?`. Con `coerceInputValues`, «ausente» y `null` llegan iguales y se perdería
     la regla de RF-50.
5. **Selector de imagen propio en `core/ui`.**
   - *Descartado:* mover `rememberFilePicker` de `features/hc`, que obliga a tocar archivos que usan las ramas de HC
     (odontología); o hacer depender `features/admin` de `features/hc`.
6. **Las imágenes del ícono van en `ArchivoStore`, no en la base.**
   - *Descartado:* un BLOB en `consultorio`. Agranda la base web, que se copia entera a IndexedDB después de cada
     escritura.
7. **Pedidos del panel en un scope que no es el del `ViewModel`.** Así salir de la pantalla no los corta (RF-15b).
   - *Descartado:* `viewModelScope`.
8. **El tema del médico y de la secretaria se refresca con `GET catalogos`**, un pedido que ya existe, una vez por
   inicio de sesión o arranque.
   - *Descartado:* agregar el estilo al perfil (`auth/perfil`). La spec dice que el perfil no cambia (D7).
9. **El tipo de letra viaja como el valor CSS que guarda la web.** La app lo muestra con el nombre corto. Así el efecto
   en la web es idéntico.
   - *Descartado:* mandar el nombre corto y que turnos lo traduzca.
10. **No se borran los archivos de íconos viejos en turnos.** La web tampoco lo hace, y una página cacheada puede
    seguir pidiéndolos.

## 10. Tests y verificación

Comandos (en la Mac, `./gradlew`; en Windows, `.\gradlew`):
- `:core:data:jvmTest` (incluye commonTest) y `:core:ui:jvmTest`; uno solo con `--tests '*EstiloReglasTest*'`;
- compilación: `:features:admin:compileKotlinJvm`, `:features:auth:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs`
  y `:server:compileKotlin`;
- iOS: compilar `iosApp` con Xcode en la Mac.

| RF | Cómo se cubre |
|---|---|
| RF-1, RF-2, RF-3 | `EstiloReglasTest` (formulario, aviso de campos) + manual M2 |
| RF-4, RF-4b, RF-4c | `EstiloDeConsultoriosTest` (servidor falso: falla, GIF, versión igual o distinta) + M3 |
| RF-5, RF-6 | `PanelEstiloConsultorioTest` + M4 |
| RF-7, RF-8 | `EstiloReglasTest` (normalizar, inválidos) + M2 |
| RF-9 | manual M2 |
| RF-10 | `EstiloReglasTest` (contraste WCAG, 4 pares) + M2 |
| RF-11, RF-12, RF-13 | `EstiloDeConsultoriosTest` (cuerpo enviado, copia solo con la respuesta, códigos) + `PanelEstiloConsultorioTest` (textos) |
| RF-14, RF-15, RF-15b | `PanelEstiloConsultorioTest` (en curso, cambios sin guardar, aviso después de salir) + M5 |
| RF-16, RF-17 | `IconoReglasTest` (firma, 2 097 152 bytes, 4096 px, dañada, HEIC/WebP/GIF) |
| RF-18, RF-19, RF-20, RF-21 | `EstiloDeConsultoriosTest` + `PanelEstiloConsultorioTest` |
| RF-22, RF-23, RF-25, RF-26 | `TemaReglasTest` + `TemaMaterialTest` (core:ui: roles, `on*` en blanco o negro, oscuro, faltantes) |
| RF-24, RF-27, RF-28, RF-29 | `TemaReglasTest` (título, subtítulo, sin nombre, administrador, nada en la barra inferior) + M6 (barra lateral en ancho y barra inferior en angosto) |
| RF-30, RF-31, RF-32 | `TemaDelConsultorioTest` + `EstiloDeConsultoriosTest` (refresco en login y arranque, no en `ON_RESUME` por cableado; reemplaza y borra la copia) |
| RF-33, RF-34, RF-35 | `TemaReglasTest` (secretaria con 0, 1 y varios; médico con el principal inactivo) + `TemaDelConsultorioTest` (último por usuario) |
| RF-36, RF-38, RF-39 | `LinkDelConsultorioTest` (los valores raros de los casos límite) + `LoginTematizadoTest` |
| RF-37 | manual M7 |
| RF-40 a RF-43b | `LoginTematizadoTest` (servidor falso: ok, no disponible, red, 429, 404 sin código, ícono roto) + M7 |
| RF-44, RF-45 | `LoginTematizadoTest` (no depende de la sesión) + M7 |
| RF-46, RF-48 | `EstiloDeConsultoriosTest` (`dirty = 0`; el estilo no toca el ícono ni al revés) |
| RF-47 | `EstiloDeConsultoriosTest` + M3 |
| RF-49, RF-50, RF-51 | `EstiloDeConsultoriosTest` + `CatalogoConservaEstiloTest` (los cuatro caminos de `upsert`) |
| RF-52, RF-53 | `EstiloDeConsultoriosTest` (cambio de origen) + `LoginTematizadoTest` |
| Migración | `MigracionEstiloConsultorioTest` + los tests de base vieja pasados a v14 (antes v12) |

**Prueba manual** con `./gradlew devWeb` (http://localhost:8080) contra la copia local de turnos en la rama nueva; los
pasos M1 a M9 están en T13. Nunca contra producción.

## 11. Riesgos

- **Columnas borradas por un `upsert`** (4.3). Lo cubren los tests de los cuatro caminos.
- **Número de migración.** Otra rama puede reservar `11.sqm` (pasó: main publicó la `12.sqm` y la de esta spec es ahora la `13.sqm`, 2026-12-29); la confirmación del usuario es precondición de T5. La
  base web de :8080 queda en v12 y una rama v11 servida en el mismo puerto la descarta (usar otro puerto o perfil del
  navegador).
- **iOS.** El gancho del selector de archivos de `features/hc` **no está registrado en `iosApp`** (hoy no hay subida en
  iOS). El de esta spec necesita código Swift y solo se prueba con Xcode en la Mac.
- **Cabecera de la barra lateral angosta (112 dp).** Un nombre de consultorio largo se corta con elipsis en 2 líneas.
  En teléfonos no se ve ni el ícono ni el nombre (decisión del usuario). Las secciones de HC con `BrandGradient` fijo
  (pediatría y laboratorio) no cambian de color.
- **RF-15 en la web.** «Atrás» y «recargar» del navegador no se pueden frenar con seguridad: el aviso cubre las solapas,
  el cambio de consultorio, «Actualizar» y el menú de la app.
- **Rutas de imágenes en el hosting** (`public_html` contra `public`). Se resuelven como `fotoMedico`; producción se
  verifica aparte.
- **Límite compartido de la API.** El `throttle:60,1` del grupo `api` lo comparten todas las rutas por IP. Un consultorio
  con muchas computadoras detrás de una sola IP ya lo comparte hoy; esta spec no lo cambia.
- **Datos reales en la base local de turnos.** Se prueba solo con un consultorio inventado, con conteos antes y después.

## 12. Dudas que solo puede responder el usuario

Ninguna. Las cinco de la primera versión quedaron respondidas (ver el encabezado). Quedan dos condiciones a cargo del
usuario:
- crear la rama de turnos antes de T1;
- confirmar que `11.sqm` está libre antes de T5 (hecho; después renumerada a `13.sqm`, 2026-12-29).

## 13. Orden de las tareas (13, una sola entrega)

- **Turnos:** T1 → T2 → T3.
- **App:**
  - T4 → T5 → T6 → T7;
  - T7 → T8 (tema) y T7 → T9 (lógica del panel);
  - T10 (selectores) solo depende de T4;
  - T11 (pantalla del editor) necesita T9 y T10;
  - T12 (login web) necesita T6, T7 y T8.
- **Cierre:** T13 necesita todo, con T2 y T3 andando en la copia local de turnos.

T4 puede empezar en paralelo con T1: la app se prueba con servidor falso, así que no necesita turnos andando hasta T13.

## 14. Cambio del 2026-12-28: editar el consultorio completo (borrador)

Cubre RF-54 a RF-67, con RF-56b, RF-56c, RF-57b, RF-61b a RF-61g, RF-63b, RF-64b, RF-64c y RF-66b (spec, «Cambio
aprobado: editar el consultorio completo»).

### 14.1 Lo que hay hoy en el código

- **`AdminScreens.ConsultoriosTab`** (`features/admin`):
  - el alta es una `SectionCard` con nombre, dirección y teléfono, y llama a `PanelConsultorios.agregar`, que hace el
    control de duplicado local de la 007 y después `AgendaTurnosOnline.crearConsultorio`;
  - la tabla es un `DataTable` con 5 columnas (820 dp) y la columna de acciones de 360 dp (miniatura, «Estilo e ícono» y
    «Desactivar/Activar»);
  - el editor (`EstiloConsultorioScreen`) se dibuja debajo de la tabla.
- **`DataTable`** (`core/ui/components/Tables.kt`): toda la tabla, acciones incluidas, va dentro de un `horizontalScroll`
  sin barra visible. En la web el contenido mide como mucho 840 dp, así que las acciones quedan afuera. Es la causa de
  «no lo puedo ver».
- **`PanelEstiloConsultorio`** (`core/data/admin`): el estado del editor (`EstadoDelEditor`) solo tiene estilo e ícono.
  El punto de partida sale de `valoresDelFormulario` (`EstiloReglas.kt`, `VALORES_POR_DEFECTO_DEL_FORMULARIO`), que hoy
  son los de la web. `CambiosSinGuardar` tiene una sola guardia, la del editor.
- **`EstiloDeConsultorios`** (`core/data/repos`):
  - `guardarEstilo`, `subirIcono` y `quitarIcono` corren en su scope propio y publican `avisos`;
  - `refrescarParaElTema` lee `catalogos` y aplica solo el estilo y la versión del ícono.
- **`AgendaTurnosOnline`**:
  - `crearConsultorio` (`POST consultorios`) devuelve `AltaDeConsultorio(reactivado, consultorio)`;
  - `guardarDeTurnos(TobbConsultorioDelAdmin)` ya conserva el estilo y el ícono con `conEstiloEIconoDe`;
  - `sincronizarAdministracion` no cambia los datos de un consultorio conocido (007 RF-4).
- **`TemaDelConsultorio`** lee el nombre de la fila del consultorio: si la fila cambia, el tema cambia solo.
  **`LoginTematizado`** ya toma el nombre de la consulta pública. Ninguno de los dos necesita cambios.

### 14.2 Turnos (fuera de este repo)

En la copia local `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`, en la rama `feature/consultorio-editar-api`
desde `origin/main`, que **crea el usuario**. Sin push; producción con aprobación aparte (pushear a `main` despliega).

- **`PUT /api/salud360/consultorios/{id}`** (grupo `salud360`, `->where('id', '[0-9]+')`). No choca con
  `consultorios/{id}/activo`, `/estilo` ni `/icono`.
  - Cuerpo: `{nombre, direccion, telefono}`.
  - Respuestas:
    - 200 `{ok, consultorio: fila}`, con la misma fila que `consultorios-admin` (`ConsultoriosReglas::fila`, con `foto`
      y `config`);
    - 403 `sin_permiso`;
    - 404 `consultorio_no_encontrado`;
    - 409 `consultorio_inactivo`;
    - 409 `duplicado` con `consultorio` (el existente);
    - 422 `datos_invalidos` con `campo` (`nombre`, `direccion` o `telefono`).
  - Escribe solo `nombre`, `direccion`, `telefono` y `updated_at`, en una transacción con `lockForUpdate`, como el alta.
    Con los mismos datos no escribe y responde 200.
- **Reglas puras en `ConsultoriosReglas`:**
  - `validarEdicion($cuerpo, $maxNombre, $maxDireccion)`: como `validarAlta`, pero el teléfono vacío o ausente da
    `0`;
  - `decidirEdicion($id, $nombre, $existentes)`: duplicado solo contra **otro** consultorio **activo** con el mismo
    nombre normalizado (la misma normalización de `decidirAlta`).
  - Tests nuevos en `tests/Unit/Salud360ConsultoriosReglasTest.php`.
- **Controlador:** `ConsultoriosController@editar`.
- **Documentación:** `md/API_SALUD360.md`, en la sección de consultorios.
- **Prueba:**
  - phpunit `--testsuite Unit`, `php -l` y `route:clear`;
  - curl con tokens de prueba sobre un consultorio inventado, con `CHECKSUM TABLE consultorios` antes y después, como
    en T2.

### 14.3 Base local

**Sin migración.** Alcanzan las columnas de `consultorio` (`nombre`, `direccion`, `telefono` y las de la 010).
`Turnos.sq` suma solo una consulta, sin cambio de esquema:
`guardarDatosConsultorio: UPDATE consultorio SET nombre = ?, direccion = ?, telefono = ? WHERE id = ?`. La usa RF-61f. El
teléfono se guarda tal como lo informa turnos (`0` incluido); mostrarlo vacío es cosa de la interfaz.

### 14.4 Lógica pura (`core/data`, commonMain)

- **`consultorio/DatosDelConsultorio.kt`** (nuevo):
  - `DatosNormalizados`: recorta nombre y dirección; teléfono solo con dígitos, sin ceros a la izquierda, y vacío = `0`;
  - `mismosDatos(edicion, deTurnos)` (RF-57b);
  - `validarDatosAlEditar(nombre, direccion, telefono)`: teléfono opcional y hasta 15 dígitos. Reusa `limpiarTelefono`
    y los máximos del alta de la 007;
  - `telefonoParaMostrar("0") = ""` (definición «Sin teléfono»);
  - `leyendasDeDatos(edicion, deTurnos)`: los dos textos de RF-61b;
  - `avisoDeReactivacionPrevia(nombre, consultorios)`: RF-66b; un inactivo con el mismo `normalizarNombre`.
- **`consultorio/EstiloReglas.kt`** (cambia):
  - `COLORES_INICIALES_DE_LA_APP`;
  - `valoresDelFormulario` pasa a completar con esos valores (RF-61c, RF-61d), con la leyenda nueva de RF-61c;
  - `estiloTocado(valores)`: comparación normalizada (definición «Estilo tocado en el alta»);
  - `VALORES_POR_DEFECTO_DEL_FORMULARIO` queda sin uso y se borra.
  - Los tests de `EstiloReglasTest` y `PanelEstiloConsultorioTest` que fijaban el punto de partida de la web cambian a
    propósito; se anota cuáles en la tarea.

### 14.5 Datos (`core/data`)

- **`AgendaTurnosOnline.editarConsultorio(id, datos): Consultorio`:**
  - pide `PUT consultorios/{n}`;
  - con la respuesta, `guardarDeTurnos` (conserva estilo e ícono) y `estilos?.aplicarDelCatalogo(fila)`;
  - los errores se lanzan como `TobbException`; un 404 sin `codigo` es «ruta inexistente» (RF-60);
  - DTO `TobbConsultorioDatosRequest`.
- **`EstiloDeConsultorios.refrescarParaElTema`**: después de `aplicarCatalogo`, llama a `guardarDatosConsultorio` para
  cada consultorio del catálogo común **que ya está en el dispositivo** (RF-61f). No toca el estado ni la vigencia. El
  administrador no pasa por acá (RF-28), y su lista la sigue actualizando `consultorios-admin`.
- **`repos/EdicionDeConsultorios.kt`** (nuevo):
  - depende de `AgendaTurnosOnline` y de `EstiloDeConsultorios`; tiene su propio scope con `SupervisorJob`, así que salir
    de la pantalla no corta nada (RF-15b, RF-64b);
  - va en una clase aparte porque `AgendaTurnosOnline` ya depende de `EstiloDeConsultorios` y el revés sería circular;
  - `guardarDatos(id, datos): Deferred<AvisoDeEstilo>` (RF-57 a RF-60, con los textos de rechazo);
  - `agregar(alta: AltaCompleta): Deferred<ResultadoDelAlta>` (RF-64 a RF-67): paso 1 `crearConsultorio`; paso 2
    `guardarEstilo` solo si el estilo está tocado; paso 3 `subirIcono` si hay imagen; los avisos de reactivación y de
    reemplazo (RF-66), con el estado previo leído de la fila **antes** del paso 2;
  - `ResultadoDelAlta` dice qué falló, para que el panel abra el editor con eso (RF-65);
  - los avisos salen por el mismo `EstiloDeConsultorios.avisos` (método nuevo `publicar(aviso)` y `AccionDeEstilo`
    nuevas `GUARDAR_DATOS` y `ALTA`). Así `App` los muestra cuando el panel no está en pantalla, sin cambios;
  - `guardarEstilo` y `subirIcono` ganan un parámetro `publicar = true`, para que el alta junte un solo aviso.
- **Koin:** `single { EdicionDeConsultorios(get(), get()) }`, solo si hay `ArchivoStore` (como `EstiloDeConsultorios`).

### 14.6 Panel (`core/data/admin`)

- **`PanelEstiloConsultorio` pasa a ser el editor del consultorio completo.** Se conserva el nombre de la clase para no
  romper el cableado; el KDoc lo aclara.
  - `EstadoDelEditor` suma: los datos en edición y los de turnos, `puedeGuardarDatos`, `leyendasDeDatos`,
    `soloLectura`, el `titulo` («Editar «…»» o «Ver «…»», RF-56 y RF-56b) y `guardandoDatos`.
  - `hayCambiosSinGuardar` incluye los datos (RF-61).
  - Acciones nuevas:
    - `cambiarDatos`, `guardarDatos` y `restablecerColores` (RF-61e);
    - `abrirConPendiente(id, estilo?, imagen?)` (RF-65);
    - `antesDeCambiarActivo(id, seguir)` (RF-56c): pregunta si hay cambios sin guardar y no deja seguir con un guardado
      en curso.
  - Recibe `guardarDatos` como lambda, igual que hoy `guardarEstilo`.
- **`admin/FormularioDeAlta.kt`** (nuevo), sin Compose:
  - datos, valores del estilo (arrancan en `COLORES_INICIALES_DE_LA_APP`), imagen elegida y validada, errores de color
    (RF-63b) y avisos de contraste;
  - `estiloTocado`, `avisoDeReactivacionPrevia` (con la lista de la pestaña), `tieneAlgoCargado` (RF-64c), `agregando`
    y `puedeAgregar` (datos válidos del alta con teléfono obligatorio, colores válidos, sin otra alta en curso, con
    conexión);
  - `agregar()`: mantiene el duplicado local de la 007 (`duplicadoLocal` contra los activos vigentes, como hoy), llama a
    `EdicionDeConsultorios.agregar`, vacía el formulario cuando el paso 1 salió bien y le pasa a `PanelEstiloConsultorio`
    lo que falló (RF-65);
  - `enCurso` de la fila nueva, para el «Guardando…» (RF-64b).
- **`CambiosSinGuardar`**: pasa de una guardia a una lista (editor y alta). `antesDeSalir` pregunta por la primera que
  tenga algo; el texto del alta es el de RF-64c.
- **`AdminViewModel`**: arma `FormularioDeAlta`, le pasa `guardarDatos` al panel y deja de usar `PanelConsultorios.agregar`
  (`PanelConsultorios` sigue para activar y desactivar). `pedirCambio` pasa por `panelEstilo.antesDeCambiarActivo`.

### 14.7 Interfaz

- **`core/ui/components/Tables.kt` (`DataTable`)**, con parámetros nuevos con valor por omisión, así que las demás
  tablas no cambian:
  - `accionesFijas: Boolean = false`: la columna de acciones va fuera del `horizontalScroll`, pegada a la derecha, y
    siempre se ve;
  - `anchoCompacto: Dp? = null` y `columnasPrincipales: Int = 1`: por debajo de ese ancho, cada fila se dibuja en dos
    líneas, con las columnas principales y las acciones arriba y el resto abajo (RF-55, teléfono de 360 dp);
  - la decisión la toma una función pura `disposicionDeTabla(anchoDisponible, columnas, anchoAcciones, anchoCompacto)`
    → `Tabla` / `TablaConAccionesFijas` / `Compacta`, que se prueba en `:core:ui:jvmTest`.
- **`ConsultoriosTab`:**
  - columnas: Id (64 dp, `TobbIds.numero`), Consultorio, Dirección, Teléfono (con `telefonoParaMostrar`), Estado e Ícono
    (miniatura de 28 dp, sin texto largo);
  - acciones fijas: «Editar» o «Ver», y «Desactivar/Activar»; `anchoCompacto = 600.dp` y dos columnas principales (Id y
    Consultorio);
  - con 1024 px de ventana en la web, el contenido (840 dp) entra con las acciones fijas a la vista (RF-55);
  - la fila nueva muestra «Guardando…» mientras corren los pasos 2 y 3.
- **Editor en un diálogo de pantalla completa** (`Dialog` con `usePlatformDefaultWidth = false` y contenido con scroll):
  - el título «Editar «…»» o «Ver «…»» va arriba y fijo, así queda a la vista en los tres anchos (RF-56);
  - adentro van las tres partes: «Datos» (campos, leyendas de RF-61b, «Guardar datos»), «Estilo» (lo de hoy, con
    «Guardar estilo» y «Restablecer los colores de la app») e «Ícono»;
  - cerrar con cambios aplica RF-15;
  - `EstiloConsultorioScreen.kt` se parte en composables reutilizables (`EditorDeColores`, `SeccionDeIcono`,
    `VistasPrevias`) que también usa el alta.
- **Alta**: la `SectionCard` «Nuevo consultorio» suma una sección desplegable «Ícono y colores (opcional)» con esos
  composables, el aviso de RF-66b y «Restablecer los colores de la app».
- **Guardias:** el cambio de solapa en `AdminScreens` y `onNavegar` en `MainShell` usan `CambiosSinGuardar.antesDeSalir`,
  que ahora cubre el alta (RF-64c). «Actualizar» solo pregunta por el editor.

### 14.8 Decisiones de este cambio

1. **Acciones fijas y modo compacto en `DataTable`**, opcionales.
   - *Descartado:* achicar columnas hasta que entre todo en 840 dp. No sirve en el teléfono y se rompe con el próximo
     dato.
2. **Editor en un diálogo de pantalla completa.**
   - *Descartado:* desplazar la pantalla hasta el editor debajo de la tabla. La pestaña vive dentro de otros
     contenedores con scroll y no garantiza el título a la vista.
3. **`EdicionDeConsultorios` aparte.**
   - *Descartado:* meter el alta y los datos en `EstiloDeConsultorios` (necesitaría `AgendaTurnosOnline`, que ya depende
     de él) o en `AdminViewModel` (su scope se corta al salir, RF-64b).
4. **RF-61f solo en `refrescarParaElTema` y solo para consultorios ya conocidos.**
   - *Descartado:* cambiarlo en `sincronizarAdministracion`. El administrador ya tiene `consultorios-admin` y la regla
     de la 007 sigue intacta para él.
5. **El teléfono `0` se guarda tal cual y se muestra vacío.**
   - *Descartado:* guardar `""` en el dispositivo. Habría dos representaciones distintas del mismo dato de turnos.
6. **El duplicado al editar lo decide turnos** (RF-58). El alta mantiene el aviso local de la 007, sin cambios.

### 14.9 Tests y verificación

| RF | Cómo se cubre |
|---|---|
| RF-54, RF-55 | `DisposicionDeTablaTest` (core:ui: 840 dp con acciones fijas, 360 dp compacta, otras tablas sin cambios) + manual M10 |
| RF-56, RF-56b, RF-56c | `PanelEstiloConsultorioTest` (título, solo lectura, guardia al activar/desactivar) + M11 |
| RF-57, RF-57b, RF-58 a RF-61 | `DatosDelConsultorioTest`, `AgendaTurnosOnlineEditarConsultorioTest` (servidor falso: 200, 403, 404, 409 inactivo y duplicado, 422, 404 sin código, red), `EdicionDeConsultoriosTest` y `PanelEstiloConsultorioTest` + M12 |
| RF-61b | `DatosDelConsultorioTest` (leyendas) + M12 |
| RF-61c, RF-61d, RF-61e | `EstiloReglasTest` (colores iniciales; ningún par de RF-10 con aviso) + `PanelEstiloConsultorioTest` |
| RF-61f, RF-61g | `EstiloDeConsultoriosTest` (refresco del tema con datos nuevos; desconocidos no entran; el administrador no refresca) + M14 |
| RF-62, RF-63, RF-63b, RF-64c, RF-66b | `FormularioDeAltaTest` (tocado normalizado, color inválido, algo cargado, aviso de reactivación) |
| RF-64, RF-64b, RF-65, RF-66, RF-67 | `EdicionDeConsultoriosTest` (los tres pasos y el orden, sin estilo si no se tocó, falla del paso 2 o 3 con el editor abierto con lo pendiente, turnos viejo, reactivación con avisos de reemplazo, sin respuesta en el paso 1, sigue aunque se cancele quien llamó) + M13 |
| Turnos | phpunit `Salud360ConsultoriosReglasTest` (edición) + curl de T14 |

### 14.10 Riesgos

- **`DataTable` es compartido.** Los parámetros nuevos tienen valores por omisión que dejan igual a las demás tablas;
  `DisposicionDeTablaTest` lo fija. Hay que mirar en `devWeb` otra tabla (Especialidades) para confirmar que no cambió.
- **Diálogos anidados en la web.** El editor en diálogo abre el selector de color (otro diálogo) y el selector de
  archivos del navegador. Se prueba en T21 y en M11.
- **Producción de turnos no tiene `PUT consultorios/{id}`** hasta que se despliegue. Contra producción, «Guardar datos»
  muestra RF-60. Antes de publicar Salud 360 conviene desplegar turnos (con aprobación aparte), o publicar sabiendo que
  editar datos todavía no anda.
- **Teléfono `0`:** los recordatorios de turnos lo van a mostrar. La leyenda lo avisa; no se cambia turnos.
- **Renombrar** cambia lo que encuentra la página «consultorio=<texto>» de turnos y lo que dicen sus recordatorios.
  Está avisado (RF-61b).
- **Tests existentes que cambian a propósito:** el punto de partida del editor (RF-61c/d) cambia expectativas de
  `EstiloReglasTest` y `PanelEstiloConsultorioTest`. La tarea los lista.
- **Base local de turnos con datos reales:** solo un consultorio inventado, con conteos antes y después.

### 14.11 Orden de las tareas del cambio

- **Turnos:** T14, independiente de las demás.
- **App:**
  - T15 → T16 → T17;
  - T15 → T18 y T17 → T18;
  - T17 → T19;
  - T20 (`DataTable`) no depende de nada;
  - T21 necesita T18, T19 y T20.
- **Cierre:** T22 (prueba manual del cambio) necesita todo y a T14 andando en la copia local. T13 sigue abierta, con
  su propia lista; T13 y T22 se pueden hacer en la misma sesión, pero se marcan por separado.
