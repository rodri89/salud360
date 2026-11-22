# Plan — Spec 007: especialidades y consultorios del administrador

Estado: aprobado por el usuario (2026-11-21), con Q2 = rama de turnos `salud360-especialidades` desde
`salud360-odontologia`, incluido el agregado de consultorios (sección 9).
Spec: [spec.md](spec.md), aprobada el 2026-11-21 (33 RF). App: rama `hc_odontologia` (cambio compartido).

## 1. Resumen

- **Turnos** (lo hacemos nosotros, copia local): tres pedidos nuevos de la API Salud 360, solo administrador:
  `GET especialidades` (catálogo del administrador: activas e inactivas, con médicos activos), `POST especialidades`
  (alta o reactivación) y `PUT especialidades/{id}/activo`. Reglas puras con su test phpunit y doc en
  `md/API_SALUD360.md`.
- **App**: la vigencia y «de qué turnos vino» se guardan **en `Settings`** (el almacén clave-valor que la app ya usa
  para el id del dispositivo), **sin migración local**; el estado activo/inactivo sigue en la columna `activo` de
  `especialidad` con su significado de siempre («activa en turnos»). Los selectores eligen por identidad, solo lo
  elegible; la pestaña «Especialidades» crea, reactiva, activa y desactiva **en turnos**; nada de especialidades ni
  consultorios queda pendiente de envío y `SyncEngine` deja de empujarlos.

Lo que se vio en el código y decide el plan:
- `AdminRepository.guardarEspecialidad` y `AdminViewModel.nuevaEspecialidad` escriben `especialidad` con `dirty = 1` e
  id propio (`newId()`), y `TobbIds.numero` de ese id da `null`: el alta del médico llega a turnos sin especialidad
  (la causa del caso).
- `SyncAdapters.todos` **incluye** `ESPECIALIDADES` y `CONSULTORIOS` (solo excluye las tablas clínicas): lo `dirty`
  sale en el `sync/push` a turnos (404). El «Desactivar» local y el «Agregar» de consultorios dejan filas `dirty`.
- `AgendaTurnosOnline.sincronizarAdministracion` hace `upsert` de lo que trae `catalogos` (solo activas) y nunca quita;
  `TurnosImportador.importarEspecialidad` escribe `activo = true` al iniciar sesión.
- Los selectores de `AdminScreens` (alta y tarjeta del médico) buscan por nombre con `firstOrNull`.
- La pestaña «Consultorios» también crea y activa/desactiva **solo en el dispositivo** (`nuevoConsultorio`,
  `guardarConsultorio`): choca con RF-31. **Pregunta Q1.**
- Migraciones: esta rama llega a `10.sqm` (esquema v11, igual que la HC general); **no se agrega ninguna**.

## 2. Turnos (fuera de este repo)

Carpeta: `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage` (repo `rodri89/turnosonlinebb`). Hoy está en la rama
`salud360-odontologia` (el catálogo de HC de la 102). **Rama nueva `salud360-especialidades` desde
`salud360-odontologia`** (Q2): así el turnos local que sirve MAMP sigue ofreciendo `odontologia` mientras se prueba la
102, y las dos ramas van a producción en orden (primero la de odontología). Commits locales, **sin push**. En ese árbol
hay **4 archivos ajenos sin commitear**: no se tocan ni se agregan a ningún commit (se agrega cada archivo por su nombre,
nunca `git add -A`).

| Archivo | Cambio | RF |
|---|---|---|
| `app/Services/Salud360/EspecialidadesReglas.php` (nuevo, puro) | `normalizarNombre` (trim, espacios, minúsculas, sin tildes ni diéresis; compatible con PHP 7.1); `validarNombre` (vacío, > 255); `decidirAlta(nombre, existentes)` → `crear` / `reactivar(id)` / `duplicado(nombre)` | RF-16 a RF-18, dependencia 1 |
| `app/Http/Controllers/Api/Salud360/EspecialidadesController.php` (nuevo) | `GET especialidades`: todas con `id`, `nombre`, `activo`, `medicos_activos` (médicos con `activo = 1` de esa especialidad); `POST especialidades {nombre}`: crea activa con `foto = ''` y sin color, o reactiva, o `409 duplicado`; `PUT especialidades/{id}/activo {activo}`: cambia solo `activo` y `updated_at`, devuelve el estado que quedó o `404 especialidad_no_encontrada`. Todo con `esAdmin` → `403 sin_permiso` | RF-24, RF-28, RF-33, dependencias 1 a 3 |
| `routes/api.php` | Tres rutas dentro del grupo `salud360` autenticado | — |
| `tests/Unit/Salud360EspecialidadesReglasTest.php` (nuevo) | Normalización (tildes, mayúsculas, espacios), validación, crear / reactivar / duplicado | ídem |
| `md/API_SALUD360.md` | Sección «Especialidades (administrador)» con los tres pedidos y sus códigos | — |

Un turnos sin estos pedidos responde el 404 de Laravel **sin** `codigo` (la app lo lee como «ruta no encontrada», RF-20);
`especialidad_no_encontrada` siempre viaja con su código (RF-28). El catálogo común (`GET catalogos`) no cambia.

## 3. App (este repo)

### `core/data` — lógica pura (commonMain)

`core/data/src/commonMain/kotlin/com/salud360/core/data/admin/CatalogoDeTurnos.kt` (nuevo):

| Función | RF |
|---|---|
| `normalizarNombre` (misma regla que turnos) | RF-16 a RF-18 |
| `elegibles(filas, vigencia, turnosActual)`: especialidades vigentes y activas, o consultorios vigentes, solo si `vigencia.origen == turnosActual`; ordenadas por nombre | RF-1, RF-9 |
| `filasDeLaPestania(filas, vigencia, turnosActual)`: vigentes activas e inactivas con su estado | RF-2 |
| `etiquetasDistinguibles(lista)`: «Odontología (1)», «Odontología (2)» en el orden de turnos | RF-10 |
| `validarElegido(id, elegibles)` y `avisoNoElegible(...)` | RF-11 |
| `avisoSinElegibles(rol, …)`: solo frena el rol médico | RF-12 |
| `textoConfirmacionDesactivar(nombre, cantidadTurnos?, cantidadLocal)`: «…(N, según turnos | según este dispositivo)…» | RF-25 |
| `motivoDeTurnos(error)`: sin conexión, sesión vencida, sin permiso, `duplicado`, `especialidad_no_encontrada`, 404 sin código = «Este turnos todavía no permite cambiar especialidades desde la app», otro con el mensaje de turnos | RF-6, RF-19, RF-20, RF-27, RF-28 |
| `fusionarDelInicioDeSesion(previa, informada)`: no cambia nombre vigente ni `activo` de lo conocido; lo desconocido entra para mostrar el nombre | RF-5 |

### `core/data` — datos

| Archivo | Cambio | RF |
|---|---|---|
| `admin/VigenciaDelCatalogo.kt` (nuevo) | Guarda en `Settings` (clave-valor persistente en web, Android e iOS) el **origen** (URL del turnos) y los **ids vigentes** de especialidades y de consultorios; expone un `StateFlow` para combinar con la base | RF-3, RF-4, RF-9 |
| `repos/AgendaTurnosOnline.kt` (compartido) | `traerEspecialidadesAdmin()` (catálogo del administrador: upsert con nombre y `activo` de turnos, `dirty = 0`, y vigencia + origen), `crearEspecialidad(nombre)`, `cambiarActivoEspecialidad(id, activo)` (la copia cambia con la respuesta, con el estado devuelto); en `sincronizarAdministracion`, los consultorios del catálogo común fijan su vigencia y origen, y las especialidades del catálogo común **solo** entran si son desconocidas (sin tocar `activo` ni vigencia) | RF-3 a RF-6, RF-14, RF-17, RF-18, RF-24, RF-28 |
| `repos/TurnosImportador.kt` (compartido) | `importarEspecialidad` e `importarConsultorio` usan `fusionarDelInicioDeSesion`: conservan `activo` y nombre de lo conocido | RF-5 |
| `repos/AdminRepository.kt` (compartido) | `observarEspecialidadesElegibles()`, `observarEspecialidadesDeLaPestania()`, `observarConsultoriosElegibles()` (base + vigencia); se quita `guardarEspecialidad` | RF-1, RF-2, RF-7, RF-31 |
| `sync/SyncAdapters.kt` (compartido) | `ESPECIALIDADES` y `CONSULTORIOS` pasan a la lista de tablas que `SyncEngine` no maneja (su dueño es turnos) | RF-31 |
| `Auth.sq` y `Turnos.sq` (compartidos) | Consultas nuevas, **sin cambio de esquema**: `limpiarEspecialidadesDirty` y `limpiarConsultoriosDirty` (`UPDATE … SET dirty = 0`) | RF-32 |
| `repos/LimpiezaCatalogo007.kt` (nuevo) | Una sola vez por dispositivo (marca en `Settings`): limpia el `dirty` de especialidades y consultorios y borra la vigencia guardada (nada elegible hasta el primer catálogo del administrador, RF-32) | RF-32 |
| `network/tobb/TobbDtos.kt` (compartido) | DTOs de los tres pedidos | — |
| `DataModule.kt` (compartido) | `single { VigenciaDelCatalogo(get(), config.turnosUrl) }` y la limpieza al arrancar | — |

### `features/admin` (compartido)

| Archivo | Cambio | RF |
|---|---|---|
| `AdminViewModel.kt` | Listas elegibles y de la pestaña; `crearEspecialidad`, `cambiarActivo` con estado «en curso» por fila y por formulario, avisos, `actualizar()` (los dos catálogos); `crearUsuario` valida lo elegido antes de mandar (RF-11, RF-12); se quita `nuevaEspecialidad` local | RF-8, RF-11, RF-12, RF-14 a RF-21, RF-24 a RF-30 |
| `AdminScreens.kt` | Selectores del alta y de la tarjeta por identidad con `etiquetasDistinguibles`; avisos de RF-9, RF-11 y RF-12; pestaña «Especialidades»: «Actualizar», «Nueva especialidad» (solo «Nombre» y «Agregar en turnos»), tabla «Especialidad / Estado / acción» sin columna de HC, confirmación de «Desactivar» | RF-1, RF-2, RF-9 a RF-30 |

## 4. Sin conexión

Todo lo que cambia algo en turnos pide conexión y, sin ella, no cambia nada (RF-19, RF-27). Las listas se ven con la
última vigencia guardada si es del turnos actual; si no, nada es elegible (RF-9).

## 5. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Vigencia y origen en **`Settings`** (clave-valor existente), sin migración | Columnas nuevas `vigente`/`origen` en `especialidad` y `consultorio`: migración 11 (el usuario prefiere evitarla). Reusar `deleted`: las consultas que muestran el nombre en la tarjeta del médico filtran `deleted = 0` y se perdería (RF-7) |
| D2 | `activo` de `especialidad` sigue siendo «activa en turnos» y solo lo escribe el catálogo del administrador o una respuesta de turnos | Que lo escriba el inicio de sesión (hoy): reactivaba en el dispositivo lo inactivo (B2) |
| D3 | Sacar `ESPECIALIDADES` y `CONSULTORIOS` de `SyncAdapters.todos` | Solo limpiar el `dirty`: cualquier escritura local futura volvería a salir |
| D4 | Pedidos REST propios de especialidades en turnos | Extender `catalogos` con inactivas para el admin: mezcla el catálogo común con uno de administración y lo cambia para todos los clientes |
| D5 | Rama de turnos desde `salud360-odontologia` | Desde `main`: el MAMP dejaría de ofrecer `odontologia` mientras se prueba la 102 |
| D6 | Limpieza única con marca en `Settings` | Limpiar en cada arranque: tapa errores futuros y gasta escrituras |

## 6. Tests

Turnos: `vendor/bin/phpunit --testsuite Unit` (`Salud360EspecialidadesReglasTest` y la suite completa en verde). Prueba
por HTTP contra el turnos local (curl, documentada en el md): sin token, no admin (`403`), los tres pedidos, duplicado,
reactivación, `especialidad_no_encontrada`; con **restauración**: anotar `COUNT(*)` y `CHECKSUM TABLE especialidads,
medicos` antes, crear «PRUEBA SALUD360 ESPECIALIDAD», desactivarla, reactivarla, borrarla por id y comparar después
(sin datos reales en el repo).

App (`./gradlew :core:data:jvmTest`):

| Test | RF |
|---|---|
| `CatalogoDeTurnosTest` (commonTest) | RF-1, RF-2, RF-5, RF-9 a RF-12, RF-16, RF-20, RF-25, RF-28 |
| `VigenciaDelCatalogoTest` (commonTest, `Settings` en memoria) | RF-3, RF-4, RF-9 |
| `AgendaTurnosOnlineEspecialidadesTest` (jvmTest, turnos falso como `TurnosFalsoDeAgenda`) | RF-3, RF-4, RF-6, RF-14, RF-17 a RF-20, RF-24, RF-27, RF-28 (la copia cambia solo con la respuesta) |
| `TurnosImportadorEspecialidadTest` | RF-5 |
| `AdminRepositoryEspecialidadesTest` | RF-1, RF-2, RF-7 |
| `SyncAdaptersTest` (+ especialidades y consultorios fuera) y `LimpiezaCatalogo007Test` | RF-31, RF-32 |
| `EspecialidadDeTurnosTest` (existente, sigue verde: el código de HC se conserva) | RF-22 |

A mano con `./gradlew devWeb` contra el turnos local: selectores, pestaña, confirmación, avisos, cambio de entorno
(RF-9), doble toque (RF-21, RF-29) y lista pública de turnos (RF-23, RF-26, RF-30); lista en T10.

## 7. Orden de despliegue

1. Turnos local (T1 a T3, T3b) → curl con restauración.
2. App contra el turnos local (T4 a T9b) → prueba manual (T10). La app tolera un turnos sin los pedidos (RF-20).
3. **Producción, con aprobación aparte**: turnos (`salud360-odontologia` y después `salud360-especialidades` a `main`,
   subir por FTP, `config:cache`) → publicar la app (push a `main`).

### 7.1 Pasos de producción (T10: escritos, **no ejecutados**; cada uno con aprobación del usuario)

Requisito previo: T10 (prueba manual del usuario) pasada. Turnos (`rodri89/turnosonlinebb`):

1. Unir **primero** `salud360-odontologia` (commit `4fdfa71`, de la spec 102) a `main` y **después** `salud360-especialidades`
   (commits `83965ad`, `2b16c38`, `b452cce`, `631271e`), que sale de la primera. En `main` local hay 4 archivos ajenos sin
   commitear (`PacienteController.php`, `TurnoController.php` y dos vistas): no se agregan ni se pisan.
2. Correr los tests Unit sobre `main` unido (`PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit
   --testsuite Unit`).
3. Subir a producción (FTP, como siempre) solo estos archivos (`git diff --name-status main..salud360-especialidades`,
   verificado el 2026-11-22; «ya existía» = está en `main`):
   - Código: `app/Http/Controllers/Api/Salud360/ConsultoriosController.php` (nuevo),
     `app/Http/Controllers/Api/Salud360/EspecialidadesController.php` (nuevo), `app/Services/Salud360/ConsultoriosReglas.php`
     (nuevo), `app/Services/Salud360/EspecialidadesReglas.php` (nuevo), `app/Services/Salud360/HistoriaClinicaService.php`
     (ya existía; trae `odontologia` en el catálogo, de la 102), `routes/api.php` (ya existía; seis rutas nuevas).
   - Tests (no hacen falta en el servidor): `tests/Unit/Salud360ConsultoriosReglasTest.php` (nuevo),
     `tests/Unit/Salud360EspecialidadesReglasTest.php` (nuevo), `tests/Unit/Salud360HistoriasClinicasReglasTest.php` (ya
     existía).
   - Docs: `md/API_SALUD360.md` (ya existía).
4. **Sin migraciones** (no hay tablas ni columnas nuevas). Después de subir `routes/api.php`: `php artisan route:clear` (o
   `route:cache` si producción las cachea) y `config:cache` como siempre.
5. Comprobar en producción con un token de administrador de prueba: `GET api/salud360/especialidades` y `GET
   api/salud360/consultorios-admin` responden la lista; sin token, 401.
6. Recién ahí **publicar la app** (unir `hc_odontologia` a `main` y push: publica la web; Android e iOS por sus tiendas). Una
   app vieja contra este turnos sigue andando (los pedidos son nuevos y el catálogo común no cambió); esta app contra un
   turnos sin los pedidos avisa «Este turnos todavía no permite cambiar especialidades desde la app» (RF-20).
7. La «Odontología» (u otra especialidad o consultorio) que quedó creada solo en la copia del navegador del administrador:
   no hay que hacer nada a mano. Al abrir la versión nueva, la limpieza única (`LimpiezaCatalogo007`) la deja sin pendiente
   de envío y no vigente: no se ofrece en ningún selector ni en la pestaña, y no sale en el `sync/push`. Si hace falta en
   turnos, se agrega desde la pestaña «Especialidades» (en producción, «Odontología» está inactiva: «Agregar en turnos» la
   reactiva, RF-17).

## 8. Preguntas resueltas (usuario, 2026-11-21)

- Q1. La pestaña «Consultorios» **también crea y activa/desactiva en turnos**, con las mismas reglas que las
  especialidades: cambio de requisitos (RF-34 a RF-44, RF-4 y RF-8 ajustados), planificado en la sección 9.
- Q2. Rama de turnos `salud360-especialidades` desde `salud360-odontologia` (D5): aprobada.
- Migración local: **no hace falta** (D1). Dependencias nuevas: ninguna.

## 9. Agregado: consultorios en turnos (cambio del 2026-11-21, aprobado)

Decisiones del usuario (2026-11-21): un consultorio con turnos por delante no se desactiva (`409 con_turnos` con la
cantidad, RF-41); al reactivar se usan los datos que tenía en turnos, no los del formulario (RF-38).

Spec: RF-4 y RF-8 ajustados, RF-34 a RF-44, dependencias 4 a 6. Mismo patrón que las especialidades; nada cambia en lo
ya aprobado salvo que la vigencia de los consultorios pasa a decidirla el catálogo de consultorios del administrador
(antes, el común).

### Turnos (misma rama `salud360-especialidades`)

| Archivo | Cambio | RF |
|---|---|---|
| `app/Services/Salud360/ConsultoriosReglas.php` (nuevo, puro) | `validarAlta` (nombre y dirección ≤ 255, teléfono: quitar espacios, guiones y paréntesis; solo dígitos, hasta 15); `decidirAlta` con la misma `normalizarNombre` de `EspecialidadesReglas` (crear / reactivar / duplicado); `puedeDesactivar(turnosPorDelante)` | RF-35, RF-37, RF-38, RF-41 |
| `app/Http/Controllers/Api/Salud360/ConsultoriosController.php` (nuevo) | `GET consultorios-admin` (todos con nombre, dirección, teléfono, activo, `medicos_activos`, `secretarias_activas` —vínculo activo con secretaria activa—, `turnos_por_delante` —turnos registrados activos con fecha ≥ hoy—); `POST consultorios` (crea activo con foto «consultorio_sin_foto.png» y `config` nulo, reactiva sin cambiar datos o `409 duplicado`); `PUT consultorios/{id}/activo` (`409 con_turnos` con la cantidad si tiene turnos por delante; `404 consultorio_no_encontrado`). Solo admin | RF-36 a RF-43, dependencias 4 a 6 |
| `routes/api.php` | Tres rutas más en el grupo `salud360` | — |
| `tests/Unit/Salud360ConsultoriosReglasTest.php` (nuevo) | Teléfono, validación, crear / reactivar / duplicado, `puedeDesactivar` | ídem |
| `md/API_SALUD360.md` | Sección «Consultorios (administrador)» | — |

La ruta de lectura se llama `consultorios-admin` para no chocar con rutas existentes de consultorios (a verificar en
T3b; si no hay choque, `GET consultorios`). La consulta de «turnos por delante» se fija en T3b mirando las columnas
reales de `turno_registrados` (fecha y estado).

### App

| Archivo | Cambio | RF |
|---|---|---|
| `admin/CatalogoDeTurnos.kt` | Validación y limpieza del teléfono; `textoConfirmacionDesactivarConsultorio` (secretarias, médicos y origen de las cantidades); motivos `con_turnos` y `consultorio_no_encontrado` | RF-35, RF-40, RF-41, RF-43 |
| `repos/AgendaTurnosOnline.kt` | `traerConsultoriosAdmin()` (upsert con datos y `activo` de turnos, `dirty = 0`, vigencia y origen), `crearConsultorio(nombre, direccion, telefono)`, `cambiarActivoConsultorio(id, activo)`; el catálogo común ya no fija la vigencia de los consultorios (RF-4) | RF-4, RF-36 a RF-43 |
| `repos/AdminRepository.kt` | `observarConsultoriosDeLaPestania()` | RF-34 |
| `features/admin` (`AdminViewModel`, `AdminScreens`) | Pestaña «Consultorios»: «Actualizar», «Nuevo consultorio» (Nombre, Dirección, Teléfono, «Agregar en turnos»), tabla con estado, «Desactivar/Activar» con confirmación y avisos; se quitan `nuevoConsultorio` y `guardarConsultorio` locales | RF-34 a RF-44 |

### Tests

| Test | RF |
|---|---|
| Turnos: `Salud360ConsultoriosReglasTest`; curl con restauración (crear, desactivar sin turnos, intento con turnos por delante, reactivar; conteos y `CHECKSUM TABLE consultorios, medicos, secretaria_consultorios`) | RF-35 a RF-42 |
| `CatalogoDeTurnosTest` (+ teléfono, confirmación de consultorio, motivos) | RF-35, RF-40, RF-41, RF-43 |
| `AgendaTurnosOnlineConsultoriosTest` (turnos falso) | RF-4, RF-36 a RF-39, RF-41, RF-43 |
| `AdminRepositoryEspecialidadesTest` (+ consultorios de la pestaña) | RF-34 |

A mano (T10): alta de un consultorio, elegirlo en el alta de un médico, desactivar uno sin turnos por delante (sale de
la lista pública y de la secretaria vinculada), intentar con uno con turnos y reactivar.

## 10. Desvíos aprobados durante la implementación (para que el planner los pase a la spec)

- **Largo real de las columnas (T2, T3b; decisiones del usuario del 2026-11-21 y 2026-11-22):** la spec dice «hasta 255» para
  el nombre de una especialidad y para el nombre y la dirección de un consultorio, pero turnos valida contra el largo real de
  la columna, leído de `information_schema` (con un valor conocido si no se puede leer; nunca más de 255): hoy
  `especialidads.nombre` `varchar(191)`, `consultorios.nombre` `varchar(150)` y `consultorios.direccion` `varchar(191)`. Más
  largo → `422 datos_invalidos` con el máximo en el mensaje, nunca un 500. La app sigue controlando 255 y muestra el
  mensaje de turnos. El teléfono es `bigint`: un 0 adelante se pierde (como en la web).
- Ruta del catálogo de consultorios: `GET consultorios-admin` (sin choque; `GET consultorios` también estaba libre).
- El panel trae los dos catálogos del administrador al abrir (RF-8, adelantado a T8) y «Actualizar» trae los dos.

