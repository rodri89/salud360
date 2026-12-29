# Plan — Spec 011: antecedentes de pediatría como en la web

Estado: borrador

Cambios: 2026-12-28 (T1/T2) — §1.8 corregida: las columnas de texto son `text` utf8mb4 en la copia local y en
producción, el tope es 16383 caracteres (bytes / 4) y no 191, y la API valida el largo siempre porque producción no
tiene modo estricto. Ajustados el ejemplo de `topes` de §1.3 y P4.

Parte de la spec aprobada el 2026-12-28 (60 RF, D1 a D19). Código revisado: app en este worktree (`fix/scroll-hc-web`,
desde `origin/main`) y API de pediatría en `/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`,
rama `salud360-api`. El arreglo de la barra de desplazamiento que está sin commitear en este worktree no se toca.

## 0. Lo que el código dice hoy (base del plan)

- **API.** `SeccionesService::FORMULARIOS` lee y escribe `antecedentes_personales` y `antecedentes_familiares`
  «por consulta» (`filaFormulario` busca por consulta y paciente con `activo IN (1,2)`); el alta rellena con
  `ColumnasLegacy::vacias` (opciones en 2, enteros en 0: por eso `numero = 0`). `familiares` no mapea `nota`. Las
  casillas `check` ignoran el detalle vacío. `RegistrosService` cuelga cada internación de
  `asegurarFila('antecedentes_personales')` (crea un ítem vacío si la consulta no tiene) y la numera por paciente.
  `ConsultaController::show` devuelve `secciones`, `examen_fisico` y `registros`. Estados de consulta:
  `0` borrada, `1` cerrada, `2` abierta.
- **Web.** `antPersonalesNuevo`: número = ítems `activo = 1` con consulta `activo = 1` (cerradas) + 1.
  `cargarAntecedentesFamiliares`: `activo = 1`, `orderBy id desc`, sin mirar la consulta. `guardarInternaciones`:
  cuelga del `antecedentes_personales_id` del ítem a la vista, numera dentro del ítem y pone `internaciones = 1`.
- **Tests de la API.** El repo de pediatría **no tiene tests propios** (`tests/Unit/ExampleTest.php` y
  `tests/Feature/ExampleTest.php`); `phpunit.xml` existe. Se prueba como en hclinica: reglas puras en clases sin base
  de datos con `vendor/bin/phpunit --testsuite Unit`, y servicios por HTTP contra la copia local con un paciente
  sintético (documento libre) y una **base descartable** con el esquema sin datos (`mysqldump --no-data`) más filas
  sintéticas, limpiando por id y comparando conteos y `CHECKSUM TABLE` antes y después. Nunca datos reales en tests.
- **App.** `HcPediatriaBackend.traerConsulta` vuelca `antecedentes_*` en la tabla `antecedente` (un valor por
  paciente, categoría y clave). `HcApiSync.drenar` manda **todos** los antecedentes sucios del paciente con
  cualquier consulta que drene, como sección `antecedentes_<categoria>` con `"<0|1>|<detalle>"`; el orden es
  secciones → registros → adjuntos → examen → estado (el cierre ya va último y una excepción lo frena).
  `AntecedentesSeccion` (features/hc) es compartida por todas las HC. Pediatría declara la internación como
  `RegistroDef(... porPaciente = true)` y la muestra como subsección de personales; la fila local queda con
  `consultaId = null`. `EspecialidadContribution` ya permite renderizadores propios (`desarrollo_madurativo`). La
  última migración del worktree es `10.sqm`.

## 1. Cambios en la API de pediatría (fuera de este repo; aprobados en la spec)

Todo en la copia local, rama `salud360-api`. Compatible con PHP 7.1 / Laravel 5.8. Nunca escribe `medico_infos`.

### 1.1 Formato nuevo de escritura (D19, A3, A8) — **cambia el formato**
Endpoint nuevo, que la app instalada hoy nunca llama (así el formato viejo conserva su significado por construcción):

```
PUT consultas/{id}/antecedentes
{
  "personales": {                       // opcional: el ítem de ESTA consulta
    "ref": "<id local del ítem>",
    "campos": {
      "alergias":       {"estado": "si" | "no" | "sin_cargar", "detalle": "texto"},
      "internaciones":  {"estado": "si" | "no" | "sin_cargar"},
      "enfermedad_actual": {"texto": "texto"}
    }
  },
  "familiares": {                       // opcional: la ficha de ESTA consulta
    "campos": { "hta": {"estado": "...", "detalle": "..."} },
    "nota": {"texto": "texto"}
  }
}
```
Reglas: una clave presente = el médico la tocó; ausente = no se toca. `detalle`/`texto` presente con `""` = vaciado
explícito. `estado` `no` o `sin_cargar` vacía el detalle de esa casilla (RF-3). `sin_cargar` se escribe como `2`.
Respuesta `200`:
```
{ "ok": true, "version_antecedentes": 2,
  "personales": {"ref": "...", "id": "123", "numero": 9},
  "familiares": {"id": "456", "vigente": true},
  "no_guardados": ["familiares.nota", ...] }
```
`vigente: false` = la ficha de esa consulta existe y no es la vigente: se escribió igual ahí (RF-13). Errores con el
contrato de siempre (`403 consulta_ajena`, `404`, `422 datos`) y `503 antecedentes_no_disponibles` si falta la marca
(§1.4): en ese caso no escribe nada.

### 1.2 Escritura (A2, A3)
- `AntecedentesService` (nuevo, `app/Services/Salud360/`), todo dentro de `DB::transaction` y con un **bloqueo con
  nombre por paciente** (`GET_LOCK('salud360_ant_<paciente>', 10)` / `RELEASE_LOCK`), que sirve aunque las tablas
  viejas sean MyISAM (se verifica en T1).
- **Ítem de personales:** si la consulta ya tiene fila (`activo IN (1,2)`), se actualiza (si tenía `numero = 0`, se le
  pone el número nuevo); si no, se inserta con `numero` = ítems `activo = 1` con consulta `activo = 1` + 1 (la cuenta
  de la web, D10), `activo = 1` y lo no recibido en 2 / vacío. RF-27, RF-29, RF-31, RF-32.
- **Ficha de familiares:** sin fila propia → copia de la vigente (`activo = 1`, mayor id, sin mirar la consulta) más lo
  recibido; con fila propia vigente → solo lo recibido; con fila propia no vigente → solo lo recibido y
  `vigente: false`. Sin vigente → lo recibido y el resto en 2 / vacío. RF-10 a RF-15.
- `no_guardados` lista lo que no se pudo aplicar (clave desconocida, texto sobre el tope de la columna): A5, RF-42.

### 1.3 Lectura (A4)
`GET consultas/{id}` suma un bloque `antecedentes` (solo si la marca existe, §1.4):
```
"antecedentes": {
  "version": 2,
  "personales": [ {"id": "123", "numero": 3, "consulta_id": "88", "fecha": "2026-05-02",
                   "de_esta_consulta": false, "campos": {...mismo formato que la escritura...}} ],
  "familiares": {"vigente": {"id": "456", "consulta_id": "90", "campos": {...}, "nota": {"texto": "..."}},
                 "propia": null | {"id": "...", ...}},
  "topes": {"personales.enfermedad_actual": 16383, "personales.alergias.detalle": 16383, "familiares.nota": 16383,
            "internacion.motivo": 16383, ...}
}
```
Ítems = `activo = 1` con consulta `activo = 1`, más el de la consulta pedida (el mismo conjunto que la web). Orden:
`numero`, luego `id`. Los `topes` salen de `information_schema` con `AntecedentesReglas::topeEnCaracteres`
(`varchar`/`char`: `CHARACTER_MAXIMUM_LENGTH`; `*text`: `CHARACTER_OCTET_LENGTH / 4`, ver §1.8; se amplía
`ColumnasLegacy` para devolver tipo y largos). `registros` de tipo `internacion` suma `item_id`
(`antecedentes_personales_id`). Las secciones viejas `antecedentes_personales`/`_familiares` siguen saliendo en
`secciones` para la app instalada hoy.

### 1.4 Marca de versión y orden de subida (A4, RF-55, D7)
- Vive en **un único archivo nuevo**: `app/Services/Salud360/VersionAntecedentes.php` con `const VERSION = 2` y
  `disponible()`, que devuelve la versión solo si existen las clases y métodos de los que depende
  (`AntecedentesService`, el bloque de lectura y la ruta). No va en `config/` (la configuración cacheada no ve archivos
  nuevos: trampa conocida).
- `ConsultaController` agrega `version_antecedentes` a `show`, `guardarSecciones` y al endpoint nuevo **solo si**
  `class_exists(VersionAntecedentes::class)`. Sin ese archivo: no hay marca, no hay bloque `antecedentes` y el
  endpoint responde `503 antecedentes_no_disponibles`. Así el controlador y los servicios se pueden subir antes.
- **Orden por FTP** (después de pushear `salud360-api` y de comparar cada archivo con el del servidor):
  1. `ColumnasLegacy.php`, `AntecedentesReglas.php`, `AntecedentesService.php`, `SeccionesService.php`,
     `RegistrosService.php`;
  2. `ConsultaController.php`, `routes/api.php` (y `php artisan route:clear` si las rutas están cacheadas; revisar
     dueños de `bootstrap/cache` después, trampa conocida);
  3. los comandos de los scripts (§1.6);
  4. **último:** `VersionAntecedentes.php`.
  Hasta el paso 4 la app nueva trata al servidor como viejo (RF-56); la app instalada hoy ya recibe la compatibilidad
  de §1.5 desde el paso 1.

### 1.5 Compatibilidad con la app instalada hoy (RF-5, caso «app vieja contra servidor nuevo»)
- `secciones.antecedentes_*` sigue con su significado: `"1|"` no borra el detalle, `"0|..."` sigue siendo «No».
- Se agrega `nota` a `antecedentes_familiares` en formato viejo (`"1|texto"`): se escribe solo si no está vacía
  (vaciar la nota solo con el formato nuevo). RF-6, A1.
- Cuando el formato viejo crea la fila, delega en `AntecedentesService` (copia de la vigente y número de la web).
- Internación sin `item_id` (app vieja): se cuelga del ítem de esa consulta; si no hay, se crea con número (nunca 0).

### 1.6 Internaciones (A6, RF-35 a RF-39, D13)
`RegistrosService` acepta `item_id` (id de la web del ítem) en las internaciones: la cuelga de ese ítem si es de esa
consulta y paciente (si no, `no_guardados`/desconocido), la numera dentro del ítem (internaciones `activo = 1` de ese
ítem + 1) y pone `internaciones = 1` en el ítem. La casilla `internaciones` deja de estar en `opciones_sin_mapear` y se
mapea en el formato nuevo.

### 1.7 Scripts (A7, A9; RF-16, RF-38; D6, D9, D16)
Dos comandos `artisan` en `app/Console/Commands/`, documentados en `md/API_SALUD360_PEDIATRIA.md` y en una sección
nueva de `md/` con: qué tocan, cómo se corren, cómo se verifican y cómo se vuelven atrás.
- `salud360:reparar-numeracion-antecedentes [--aplicar] [--paciente=]`: por defecto **simula**. Toma los pacientes con
  algún ítem (mismo conjunto que la web) en 0, repetido o con huecos; conserva los números válidos cuando se puede y
  asigna los libres de 1 a N por orden de id; marca `internaciones = 1` en ítems con internaciones activas. Usa el mismo
  bloqueo por paciente. Imprime por pantalla las sentencias de reversión (no escribe archivos en `storage/`, por la
  trampa de los dueños de archivos).
- `salud360:completar-familiares-parciales --hasta=AAAA-MM-DD [--aplicar]`: fichas con al menos una casilla en 2 creadas
  antes de `--hasta` (fecha del despliegue); completa esas casillas (con su detalle) y la nota vacía desde la ficha
  activa anterior del paciente, sin pisar nada. Simula por defecto e imprime la reversión.
- Se corren primero en la base descartable y en la copia local (conteos y `CHECKSUM` antes y después); en producción
  **solo con aprobación**, fuera del horario de atención o con aviso a los médicos, por SSH (el usuario tiene acceso),
  revisando dueños de archivos después. No hay versión SQL de los scripts (decisión del usuario).

### 1.8 Tope real de las columnas
**Corregido el 2026-12-28 (T1 y T2).** Las migraciones de 2020 dicen `string` (191), pero la base no es así: en la
copia local (MySQL 5.7.39) y en producción (MariaDB 12.3.4, la base de producción, consulta de solo lectura
que corrió el usuario) `antecedentes_personales.enfermedad_actual` y los cinco `*_detalle`,
`antecedentes_familiares.*_detalle` y `nota`, e `internaciones.motivo|lugar|duracion|indicacion_alta` son
**`text NOT NULL` utf8mb4** (`CHARACTER_MAXIMUM_LENGTH` 65535). Las cinco tablas son InnoDB `utf8mb4_unicode_ci` en
las dos.
- El tope de un `text` es de 65535 **bytes**; con utf8mb4 (hasta 4 bytes por carácter) el tope seguro en caracteres es
  **16383** (`CHARACTER_OCTET_LENGTH / 4`). `CHARACTER_MAXIMUM_LENGTH` no sirve tal cual en los `text`. La regla es
  `AntecedentesReglas::topeEnCaracteres` (T2); en `varchar`/`char` vale el largo informado.
- La lectura informa esos `topes` (§1.3). La app usa los informados y, sin ellos, **16383** (no 191).
- **La validación de largo en la API es obligatoria:** producción corre **sin modo estricto** (`sql_mode` =
  `NO_AUTO_CREATE_USER,NO_ENGINE_SUBSTITUTION`), así que un texto que no entra se **recortaría sin error**; la copia
  local sí es estricta y daría error. La API nunca escribe un texto sobre el tope: no lo escribe y lo informa en
  `no_guardados` (§1.2); nunca recorta.
- El tope es en caracteres; la API cuenta con `mb_strlen(..., 'UTF-8')` y la app cuenta caracteres Unicode (code
  points), no bytes.

La spec (RF-8 y D8) todavía dice «191 en la copia local»; el ajuste se propuso al usuario, sin tocar la spec.

## 2. Cambios en la app

### 2.1 Base local — migración `12.sqm` (esquema v13)
**Precondición de T9 (implementación):** el usuario confirma que `12.sqm` está libre en todas las ramas
(`git branch -a` y
`git ls-tree -r --name-only <rama> core/database/src/commonMain/sqldelight/com/salud360/core/database/migrations/`).
**Precondición de la publicación (no de la implementación):** `11.sqm` es de `feature/consultorio-colores-icono`
(spec 010), que se publica primero; antes de publicar esta rama, la 010 tiene que estar en `main` o `main` mergeado
acá, porque los números son globales (ver riesgos). Mientras tanto se implementa y se prueba con `12.sqm` sobre la v11
de este worktree; los tests de migración simulan la base anterior a la 12.

Tablas nuevas (no se toca `antecedente`, que siguen usando las demás HC):
```
CREATE TABLE ficha_antecedente (
  id TEXT NOT NULL PRIMARY KEY,
  paciente_id TEXT NOT NULL,        -- paciente local (la ficha de pediatría que se abre, spec 009)
  especialidad TEXT NOT NULL,
  categoria TEXT NOT NULL,          -- 'personales' (ítem) | 'familiares' (ficha)
  consulta_id TEXT,                 -- consulta local, si está en el dispositivo
  consulta_remota TEXT NOT NULL DEFAULT '',
  remoto_id TEXT NOT NULL DEFAULT '',
  numero INTEGER NOT NULL DEFAULT 0,
  provisorio INTEGER NOT NULL DEFAULT 0,
  fecha TEXT,
  origen TEXT NOT NULL,             -- 'web' | 'app'
  rol TEXT NOT NULL DEFAULT '',     -- familiares: 'vigente' | 'propia' | ''
  campos_json TEXT NOT NULL DEFAULT '{}',   -- mismo formato que la API (§1.1)
  tocados_json TEXT NOT NULL DEFAULT '[]',  -- claves cambiadas sin enviar
  updated_at INTEGER NOT NULL,
  deleted INTEGER NOT NULL DEFAULT 0,
  dirty INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE aviso_para_copiar (
  id TEXT NOT NULL PRIMARY KEY,
  paciente_id TEXT NOT NULL,
  especialidad TEXT NOT NULL,
  origen TEXT NOT NULL,             -- 'nota_no_llegada' | 'pendiente_anterior' | 'detalle_de_no'
  texto TEXT NOT NULL,
  comparar_con_vigente INTEGER NOT NULL DEFAULT 0,
  creado_en INTEGER NOT NULL
);
```
La migración además copia a `aviso_para_copiar` (con `comparar_con_vigente = 1`) las notas de familiares de pediatría
no vacías de `antecedente` (RF-44): se muestran recién al leer con el servidor actualizado y si difieren de la
vigente. Consultas nuevas en un `.sq` (`FichasAntecedentes.sq`). Test de migración como `MigracionLaboratorioTest`
(base v12 simulada → v13), y los tests que simulan bases viejas suman el `DROP` de las tablas nuevas.

**Decisión:** tablas nuevas. *Descartado:* guardar ítems como filas de `registro_clinico` (sin migración): el motor
genérico de listas las mandaría por `consultas/{id}/registros`, la ficha del paciente, la unión de la spec 009 y
`SeccionesSoloLectura` las contarían como listas, y el número y lo tocado irían escondidos en `campos_json`.
*Descartado:* reutilizar `antecedente` con varios valores por clave: sus consultas y `guardarAntecedente` asumen uno por
clave en todas las HC (riesgo para RF-60).

La internación local sigue en `registro_clinico`; su ítem se anota en `campos["_item"]` (id local del ítem) y, al
leer, desde `item_id`. *Descartado:* una columna nueva en `registro_clinico` (cambia el modelo y el upsert de todas las
HC por un dato de una sola).

### 2.2 Reglas puras (`core/data/.../pediatria/`, commonMain, sin Compose ni red)
`AntecedentesPediatria.kt` y `VersionDelServidorPediatria.kt`:
- Tres estados y cambios: `EstadoCasilla { SI, NO, SIN_CARGAR }`, `aplicarCambio(campos, clave, nuevo)` (RF-2, RF-3,
  RF-4), `cuerpoAEnviar(ficha)` → formato de §1.1 solo con `tocados` (RF-5, RF-7).
- Lista: `ordenar(items)` (RF-21, D4), `itemInicial(items, consultaAbierta)` (RF-19), `posicion(...)` («3/8», RF-18,
  D14), `muestraNuevoItem(...)` (RF-25), `puedeEditarItem(item, consulta)` (RF-23, RF-28, D11), `numeroProvisorio`
  (RF-26, D3), `fichaFamiliaresAMostrar(vigente, propia)` y `familiaresSoloLectura` (RF-9, RF-12, D12).
- Copia local: `reemplazoAlLeer(locales, leidas)` (RF-48 a RF-50, RF-34, RF-59), `descartarItemVacio(...)` (RF-33,
  RF-34, D2), `transicionPendientesViejos(antecedentesSucios, consultas, versión)` (RF-51 a RF-54, D15),
  `notasNoLlegadasAMostrar(avisos, vigente)` (RF-44, D5).
- `topeDe(campo, topes)` y `quedanCaracteres(texto, tope)` con aviso desde el 80 % (RF-8, D8).
- Versión: `VersionServidor { ACTUALIZADO, VIEJO, DESCONOCIDA }`, `desdeRespuesta(json)` (RF-55) y
  `hayQueAveriguar(versión, verificadaEnSesión)` (RF-57, RF-58, D17).
Sin reloj: lo que necesita tiempo recibe `ahora` por parámetro.

### 2.3 Datos (`core/data`)
- **DTOs** (`network/hc/HcAntecedentesDtos.kt`): bloque de lectura, pedido y respuesta de §1.1.
- **`HcPediatriaBackend`**:
  - `traerConsulta`: lee `version_antecedentes` y guarda la versión (RF-55); con la marca, aplica el bloque
    `antecedentes` a `ficha_antecedente` con `reemplazoAlLeer` y deja de volcar `antecedentes_*` en `antecedente`; sin
    la marca, guarda solo lo de esa consulta para mostrarlo (RF-56) sin tocar la copia. Internaciones: `_item` desde
    `item_id`. Error en el bloque → estado de error de la sección (RF-43).
  - `enviarAntecedentes(remotoId, fichas)`: `PUT consultas/{id}/antecedentes`; con la respuesta: número definitivo
    (RF-29, RF-30), `remoto_id`, `vigente` (RF-13), `no_guardados` quedan sucios con aviso (RF-42).
  - `enviarRegistros`: suma `item_id` a las internaciones (remoto del ítem en `_item`).
- **`HcApiSync.drenar`** (orden nuevo): secciones (sin `antecedentes_*` de pediatría) → **antecedentes de esa consulta**
  (solo las fichas con `consulta_id` = la que drena; arregla el envío de antecedentes de otras consultas) →
  registros → adjuntos → examen → estado. Antes de antecedentes, si la versión es desconocida o no se verificó en la
  sesión, `traerConsulta` (RF-57, RF-58). Con versión actualizada (o desconocida que no se pudo averiguar): **el estado
  no sale** mientras haya antecedentes de esa consulta pendientes (RF-46, D18). Con versión vieja: no manda
  antecedentes ni internaciones ligadas a ítems, quedan pendientes con aviso (RF-56), y **el estado sale igual**
  (RF-46, D18, cambiado después de la aprobación). `consultasDeAntecedentesPendientes` y `recontar` cuentan también `ficha_antecedente`.
- **Versión y vista**: en `AlmacenDeTexto` (Settings): `pediatria.antecedentes.version.<url>` y
  `hc.antecedentes.vista` (D1). «Verificada en la sesión» en memoria.
- **`HcRepository`**: `observarFichas(paciente, especialidad)`, `crearItem(consulta)` idempotente (RF-27),
  `guardarCampoFicha(...)` (marca `tocados` y `dirty`, nunca llama a la red: RF-45), `descartarItemsVaciosAlCerrar`,
  `avisosParaCopiar` / `yaLoCopie(id)` (RF-44, RF-53), y la lectura de la nota de personales vieja (RF-41).

### 2.4 Interfaz
- `ConsultaScreen.RenderSeccionSola`: `TipoSeccion.ANTECEDENTES` usa el renderizador de `s.renderKey` si existe; si
  no, `AntecedentesSeccion` como hoy (RF-60: las demás HC no cambian).
- `especialidades/pediatria`: las dos secciones de antecedentes llevan `renderKey` y se registran en
  `pediatriaContribution`:
  - `AntecedentesPersonalesPediatria`: interruptor «Uno por vez» / «Todos» (RF-18, RF-20), «Nuevo ítem» (RF-25 a RF-27),
    casillas de tres estados con detalle y enfermedad actual con tope (RF-1 a RF-4, RF-8), número provisorio
    (RF-26, RF-30), internaciones dentro del ítem y «Otras internaciones» (RF-35, RF-36, RF-39), nota de personales vieja
    solo para leer (RF-40, RF-41), «Sin antecedentes personales cargados» (RF-24).
  - `AntecedentesFamiliaresPediatria`: tres estados, nota con tope (RF-6 a RF-8), aviso de ficha no vigente y solo
    lectura (RF-12, RF-13).
  - En las dos: aviso de servidor viejo y solo lectura (RF-56), error de lectura (RF-43), avisos para copiar con
    «Copiar» y «Ya lo copié» (RF-44, RF-51, RF-53), aviso «Tocá “Nuevo ítem”…» (RF-52), sin señal (RF-47).
  - Se quita la subsección `internaciones` de `seccionPersonalesPediatria`; el `RegistroDef("internacion")` sigue
    (datos y envío).
- `ConsultaViewModel`: expone lo del repositorio; el autoguardado sigue en 600 ms y solo escribe en el dispositivo.

### 2.5 Sin conexión y reconciliación
Todo se escribe primero en `ficha_antecedente` con `dirty = 1`; el envío diferido (~4 s) manda. Lo leído entra con
`dirty = 0` (RF-49) y nunca pisa lo sucio ni el ítem vacío de la consulta abierta (RF-48, RF-34). Número provisorio
hasta la respuesta (RF-26). Versión desconocida → se carga igual y se averigua antes de mandar (RF-57).

## 3. Decisiones de este plan (con la alternativa descartada)

- P1. Endpoint nuevo `PUT consultas/{id}/antecedentes` para el formato nuevo. *Descartado:* valores nuevos dentro de
  `secciones` (por ejemplo `"S|"`): mezclaría los dos formatos en el mismo campo y una app vieja con un valor raro
  podría caer en el significado nuevo.
- P2. Marca en un archivo de clase propio que se sube último y protege al endpoint. *Descartado:* `config/salud360.php`
  (cacheada; un `config:clear` olvidado ya costó un `503 tobb_caido`) o una constante dentro del controlador (se
  subiría antes que los servicios).
- P3. Bloqueo con nombre por paciente. *Descartado:* `lockForUpdate` (depende de InnoDB en tablas de 2020 no
  verificadas).
- P4. Topes informados por la API desde `information_schema` (`text`: bytes / 4; con las columnas de hoy, 16383).
  *Descartado:* un tope fijo en la app (producción podría tener otro largo; ya pasó: el plan suponía 191 y son `text`).
- P5. Tablas locales nuevas (§2.1).
- P6. Renderizadores propios de pediatría elegidos por `renderKey` dentro de `TipoSeccion.ANTECEDENTES`.
  *Descartado:* cambiar `AntecedentesSeccion` (compartida) o pasar las secciones a `CUSTOM` (cambiaría la lógica de
  solo lectura, privacidad y la ficha del paciente que mira el tipo).
- P7. Scripts como comandos `artisan` que simulan por defecto e imprimen la reversión. *Descartado:* SQL suelto (la
  renumeración con huecos y repetidos es frágil en SQL de MySQL 5.x).

## 4. Despliegue
1. API en la copia local (T1 a T8) y prueba por HTTP.
2. App con servidor falso y contra la copia local (T9 a T16).
3. Prueba manual del usuario contra la copia local.
4. **Producción (aprobación aparte):** push de `salud360-api`, comparar con el servidor, subir por FTP en el orden de
   §1.4 (la marca al final), verificar sin credenciales que `GET consultas/1` contesta `401` y no `500`, correr los
   scripts por SSH con aprobación (simular, revisar, aplicar). Recién después, push de la app a `main` (publica la
   web). **Precondición de esta publicación:** la spec 010 (con su `11.sqm`) ya está en `main`, o `main` se mergeó en
   esta rama.

## 5. Estrategia de tests

| Qué | Dónde | RF |
|---|---|---|
| `AntecedentesReglas` (formato nuevo, tres estados, vaciado, copia de ficha, número como la web, planes de los scripts) | API, `tests/Unit`, `vendor/bin/phpunit --testsuite Unit` | RF-2 a RF-5, RF-10 a RF-16, RF-29, RF-38 |
| Endpoint, lectura, compatibilidad vieja, internaciones, marca | API, HTTP contra la copia local + base descartable, paciente sintético, conteos y `CHECKSUM` | RF-6, RF-9 a RF-15, RF-27 a RF-32, RF-35 a RF-39, RF-42, RF-55 |
| Scripts | base descartable y copia local, simular y aplicar | RF-16, RF-38 |
| Reglas puras de la app | `core/data` `commonTest`, `.\gradlew :core:data:jvmTest --tests '*AntecedentesPediatria*'` | RF-1 a RF-4, RF-8, RF-12, RF-18 a RF-28, RF-33, RF-34, RF-44, RF-48 a RF-54, RF-57 |
| Migración `12.sqm` | `core/data` `jvmTest` (`MigracionFichasAntecedentesTest`) | RF-44 |
| Backend y envío con servidor falso (`HttpServer` local, como `HcPediatriaLicenciaServidorTest`) | `core/data` `jvmTest` | RF-5, RF-13, RF-29, RF-30, RF-37, RF-42, RF-43, RF-45 a RF-47, RF-55 a RF-58 |
| Otras HC sin cambios | `core/data` `jvmTest` (`AntecedentesOtrasHcSinCambiosTest`) y los existentes de `:especialidades:clinica:jvmTest` | RF-60 |
| E2E opcional contra la copia local (se saltea sin propiedades) | `HcPediatriaE2ETest` ampliado | RF-6, RF-10, RF-29, RF-37 |
| Interfaz | a mano con `devWeb` (lista M en `tasks.md`) | RF-1, RF-12, RF-18 a RF-26, RF-35, RF-36, RF-40, RF-41, RF-43, RF-44, RF-47, RF-52, RF-56 |

Compilación: `.\gradlew :features:hc:compileKotlinJvm :especialidades:pediatria:compileKotlinJvm` y
`:composeApp:compileKotlinWasmJs -Pentorno=dev` cuando se toca interfaz. Módulos: `:core:data:jvmTest`,
`:especialidades:pediatria:jvmTest`, `:especialidades:clinica:jvmTest`, `:core:ui:jvmTest`.

## 6. Riesgos
- **Numeración global de migraciones:** si esta rama publica `12.sqm` antes de que `11.sqm` (spec 010) llegue a `main`,
  los dispositivos saltean la 11 para siempre. Mitigación: la 010 se publica primero (precondición de la publicación,
  no de la implementación) y `12.sqm` se confirma libre antes de T9.
- **Duplicados de número** con dos consultas abiertas a la vez (aceptado, D10): los corrige el script.
- **Tablas MyISAM** sin transacciones: el bloqueo con nombre cubre la carrera, no el rollback; T1 lo verifica.
- **Producción distinta de la copia local** (se sube por FTP y ya pasó que tuviera código sin commitear): comparar
  cada archivo antes de subir.
- **`route:clear` / `config:clear` y dueños de archivos** al usar artisan por SSH (trampas conocidas).
- **Cierre con el servidor viejo** (RF-46, D18): el cierre sale y los antecedentes quedan pendientes; si el servidor
  tarda en actualizarse, esos antecedentes llegan a una consulta ya cerrada. La API escribe antecedentes de la consulta
  propia sin mirar si está cerrada (`consultaPropia` no lo exige), así que se envían igual al actualizarse; T4 lo
  prueba con una consulta cerrada.
- **Volumen de trabajo:** 16 tareas, más de las 10 que sugiere la skill; el usuario decidió una spec con dos tandas.

## 7. Cobertura de RF por parte
- §1.1–1.2: RF-2 a RF-5, RF-7, RF-10 a RF-15, RF-27, RF-29, RF-31, RF-32, RF-42.
- §1.3: RF-6, RF-8, RF-9, RF-17, RF-22, RF-35.
- §1.4: RF-55, RF-56.
- §1.5: RF-5 (app vieja), RF-6.
- §1.6: RF-36, RF-37, RF-39.
- §1.7: RF-16, RF-38.
- §2.1: RF-44 (candidatos), base de todo lo local.
- §2.2: RF-1 a RF-4, RF-8, RF-12, RF-18 a RF-28, RF-33, RF-34, RF-44, RF-48 a RF-54, RF-57, RF-58.
- §2.3: RF-13, RF-29, RF-30, RF-42, RF-43, RF-45, RF-46, RF-47, RF-55 a RF-58.
- §2.4: RF-1, RF-12, RF-18 a RF-26, RF-35, RF-36, RF-39 a RF-41, RF-43, RF-44, RF-47, RF-52, RF-56, RF-59, RF-60.
