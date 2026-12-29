# Plan 106 — Perfiles HC de odontología: servidor y panel del administrador

Spec: [spec.md](spec.md) (aprobada 2026-12-10). Orden de las tres: **106 → 107 → 105**. Esta va primero.

## 1. Resumen

- **Fuera de este repo (copia A del Laravel de odontología, rama `salud360-api`, commits locales, sin push ni
  producción):** `.gitignore` de volcados, migración de las tablas de perfiles, reglas puras, rutas de configuración,
  carga inicial y asignación automática.
- **En este repo:** repositorio de perfiles por historia clínica (`core/data`), reglas puras del perfil de odontología y
  del panel (`core/data`), panel del administrador por historia clínica (`features/admin`) y registro en Koin sin
  genéricos. Clínica no cambia.
- **Sin migración de la base local** y sin dependencias nuevas.

## 2. Cambios fuera de este repo — Laravel de odontología (copia A)

Ruta: `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`, rama `salud360-api`. **Nada se
pushea** ni se sube a producción (paso aparte, con aprobación, en el despliegue conjunto de la 105, T10).

Tests: `cd <copia A> && /Applications/MAMP/bin/php/php7.4.33/bin/php vendor/phpunit/phpunit/phpunit --testsuite Unit`
(PHP 7.4 del MAMP). Prueba por HTTP con `curl` contra la copia local servida por MAMP
(`http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php/api/salud360/...`) con tokens de prueba del
turnos local, como en la 102/104 (scripts en `/tmp`, nunca en el repo); foto de la base antes y después
(`CHECKSUM TABLE` + hash de `odontogramas` + `AUTO_INCREMENT`, método de la 104 T3) y limpieza por id.

### 2.1 `.gitignore` (T1, antes de cualquier commit en A) — RNF-6
- Agregar `database/*.sql` al `.gitignore` de A; comprobar con `git check-ignore -v` que el volcado sin seguir queda
  ignorado y con `git status` que no aparece. No abrir ni copiar su contenido.

### 2.2 Migración (T2) — RF-10 a RF-16, RF-25, RF-40 a RF-47
Una migración nueva `…_create_salud360_perfiles_tables.php` (sin tocar tablas de la web), como las de clínica (001 plan §3):

| Tabla | Columnas | Índices |
|---|---|---|
| `salud360_perfiles` | `id`, `nombre` varchar(60), `inicial` varchar(20) null (`odontologia_general` / `ortodoncia` para los de la carga inicial, RF-45), timestamps | unique(`nombre`) |
| `salud360_perfil_secciones` | `id`, `perfil_id`, `seccion` varchar(60) (id del catálogo), `nombre` varchar(60), `orden` | unique(`perfil_id`,`seccion`), index(`perfil_id`) |
| `salud360_perfil_medicos` | `id`, `medico_id_tobb` unsigned int, `perfil_id` null (sin perfil), `origen` varchar(20) (`carga`/`automatica`/`admin`) = **marca de asignación**, timestamps | unique(`medico_id_tobb`) |
| `salud360_cargas` | `id`, `nombre` varchar(60), `corrida_en` | unique(`nombre`) |

- Sin pestañas ni tipos en la base: la API los informa fijos (una pestaña «Consulta», tipo `control`) para reutilizar el
  DTO de clínica (§4.2).
- Se prueba en una base descartable (migrar, `migrate:status`, rollback, borrar) y después **sola con `--path`** en
  `hc_odontologia` (precedente 104 T3). Nunca `migrate` a secas.

### 2.3 Reglas puras (T2) — `app/Services/Salud360/Reglas/PerfilesReglas.php`
- Catálogo fijo de 9 ids con nombre por defecto y descripción (orden de la spec). Ids: `odo_alerta_medica`,
  `odo_historia_medica`, `odo_examen_clinico`, `odo_examen_intrabucal`, `odo_odontograma`, `odo_radiografias`,
  `odo_plan_pagos`, `odo_plan_tratamiento`, `odo_trabajo_realizado` (los cinco actuales sin cambio; los cuatro nuevos,
  fijados acá y usados por la 105).
- Validación RF-11 (vacíos, > 60, sin secciones, repetida, nombre usado), nombre de copia RF-16 («Copia de X», «Copia de X
  2»…), perfil inicial por perfil de la web (1 → ortodoncia, 2 → odontología general, otro → null), decisión de la
  asignación automática (`debeAsignar(marca, vinculosDelNumero, perfilWeb, inicialExiste)` → asignar / sin perfil con
  marca / no hacer nada).

### 2.4 Rutas (T3, T4) — `routes/api.php`, grupo `salud360`
| Ruta | Quién | RF |
|---|---|---|
| `GET config/catalogo` | admin | RF-1 |
| `GET/POST config/perfiles`, `GET/PUT/DELETE config/perfiles/{id}` | admin | RF-10 a RF-19 (`409 perfil_con_medicos`, `422 validacion` con errores por campo) |
| `GET config/asignaciones` (con `perfil_web` y vinculado/no vinculado), `PUT config/asignaciones/{medicoIdTobb}` | admin | RF-25, RF-27 (origen `admin`) |
| `GET config` | médico | RF-28: su perfil con una pestaña «Consulta» o `perfil: null` |

Mismas formas JSON que las de clínica (`HcPerfilDto`, `HcResumenPerfilDto`, `HcAsignacionDto`), para reutilizar los DTOs
de la app. Administrador = el de Salud 360 (como licencias, 102 RF-38).

### 2.5 Carga inicial y asignación automática (T4) — RF-40 a RF-47
- **Carga inicial:** servicio idempotente con la marca `perfiles_iniciales` en `salud360_cargas` (una vez por base);
  corre en el primer pedido autenticado a la API después de migrar (no en la migración, para que el rollback sea limpio).
  Crea los dos perfiles con `inicial` y asigna por `users.perfil` (origen `carga`); nombre ya usado → sufijo numérico.
- **Asignación automática:** en el middleware que ya resuelve al médico (`salud360`), **después** de validar token, HC,
  vínculo único y licencia (RF-43: solo pedidos autorizados; con 401/403 no escribe), si no hay fila en
  `salud360_perfil_medicos` para su número: aplica `debeAsignar` en una transacción con `INSERT … ON DUPLICATE KEY` sobre
  el único (dos pedidos simultáneos = una fila, RF caso límite).
- Excepción documentada a 102 RF-7 en `md/API_SALUD360_ODONTOLOGIA.md` (sección «Perfiles HC»).

## 3. Cambios en este repo

### 3.1 `core/data` — datos y reglas (T5, T6)
- `repos/PerfilesHcRepository.kt`: recibe además el **código de HC** y el nombre para los mensajes; sin otro cambio de
  comportamiento (clínica igual). Nuevo envoltorio **`PerfilesHcRepos(porHc: Map<String, PerfilesHcRepository>)`**
  (clase propia: Koin borra genéricos, trabajo-por-historia-clinica.md §5) en `DataModule`: clínica con el cliente de
  `clinica`, odontología con el de `odontologia` (cada uno solo si el entorno tiene su URL). Se mantiene también el
  `single { PerfilesHcRepository(...) }` de clínica para no tocar a quien lo pide hoy.
- `hcgeneral/PerfilValidacion.kt`: `validarPerfil` gana un parámetro `reglas` (por defecto las de clínica) y
  `ReglasPerfilOdontologia`: una pestaña «Consulta», tipo `CONSULTA`, sin telemedicina (RF-10, RF-11, RF-13).
- `hcgeneral/` (nuevo `PanelPerfiles.kt` o junto a `medicosParaAsignar`): `medicosParaAsignar(medicos, asignaciones,
  codigoHc)` (los que tienen esa HC en turnos), `textoPerfilWeb(codigoHc, perfilWeb)` («Hepatología»/… en clínica como
  hoy; «Ortodoncia»/«Odontología general»/«Otro» en odontología), `avisoDeAlta(email, resultados por HC)` (RF-26b).
- `core/model/.../PerfilHc.kt`: solo el KDoc de `AsignacionPerfil.perfilWeb` («según la historia clínica»), sin cambiar la
  forma.

### 3.2 `features/admin` — panel (T7)
- `PerfilesHcViewModel`: recibe `PerfilesHcRepos` y un envoltorio de catálogos **`CatalogosHc(porHc)`** (hoy hay un solo
  `single<CatalogoHc>` en `AppDi.kt`: se suma el envoltorio sin quitar el de clínica); estado con la HC elegida; catálogo,
  perfiles, asignaciones y médicos por HC.
- `AdminScreens.kt`: selector de historia clínica en «Perfiles HC» (solo las configuradas, RF-20); el editor no muestra
  pestañas ni tipos para odontología (RF-13); alta y ficha del médico con un selector de perfil por HC habilitada (RF-26).
- `AdminViewModel.crearUsuario`: recibe un mapa `perfiles: Map<codigoHc, Long?>` (el parámetro actual queda como el de
  clínica para no romper llamadas) y avisa con `avisoDeAlta` (RF-26b).
- `AdminModule.kt` / `AppDi.kt`: registro del envoltorio de catálogos y de `PerfilesHcRepos`. El catálogo de odontología
  sale de `especialidades/odontologia` (lo arma la 107 T2; acá se usa un catálogo mínimo con los 9 ids si la 107 todavía
  no está: decisión del implementador, siempre dentro de `especialidades/odontologia`).

### 3.3 Sin conexión
Sin cambios de criterio: el panel no edita sin conexión (RF-18), nada queda `dirty`, nada pasa por `SyncEngine`/`HcApiSync`.

## 4. Decisiones (con la alternativa descartada)

- **D1. Marca de asignación = la fila de `salud360_perfil_medicos` (con `perfil_id` null para «sin perfil»).** Descartado:
  una columna aparte en `users` (tocaría una tabla de la web).
- **D2. Perfil inicial identificado por `inicial`, no por nombre** (RF-45). Descartado: buscar por nombre (se rompe al
  renombrar).
- **D3. Sin tablas de pestañas ni tipos**; la API los informa fijos y la app reutiliza los DTOs de clínica. Descartado:
  copiar las cinco tablas de clínica (columnas sin uso).
- **D4. Carga inicial en el primer pedido, no en la migración.** Descartado: semilla en la migración (rollback deja datos).
- **D5. Envoltorios `PerfilesHcRepos` y `CatalogosHc` en Koin.** Descartado: `named("odontologia")` en cada `get()` (más
  lugares tocados en clínica) o `Map<String, …>` directo (Koin borra genéricos).

## 5. Tests y RF

| Parte | Test | RF |
|---|---|---|
| A: reglas | `tests/Unit/Salud360PerfilesReglasTest.php` (nuevo) | RF-1, RF-11, RF-16, RF-41, RF-43 a RF-47 |
| A: rutas y servicio | `tests/Unit/Salud360PerfilesRutasTest.php` + curl contra la copia local | RF-10 a RF-19, RF-25, RF-27, RF-28, RF-40 a RF-47 |
| core:data | `PerfilOdontologiaValidacionTest`, `PanelPerfilesTest` (asignables por HC, perfil web por HC, aviso de alta) | RF-10, RF-11, RF-13, RF-20, RF-26, RF-26b |
| core:data | `PerfilesHcReposTest` (dos repos, cada uno con su cliente; Koin resuelve el envoltorio) | RF-20, RF-25 |
| Clínica igual | `PerfilValidacionTest`, `EditorPerfilTest`, `PerfilCopiaTest`, `PerfilesDtoTest`, `DefinicionHcGeneralTest`, `EstadoConfigTest`, `ConfigHcRepositoryTest`, `PreguntaSeccionesTest` | RNF-3 |

Comandos de la app: `./gradlew :core:data:jvmTest --rerun` (uno: `--tests '*PerfilOdontologia*'`),
`./gradlew :features:admin:compileKotlinJvm`, `./gradlew -Pentorno=dev :composeApp:compileKotlinWasmJs` (y
`compileAndroidMain`, `compileKotlinIosSimulatorArm64`). No hay tests en `features/*`: la lógica va en `core/data`.

## 6. Prueba manual (`./gradlew devWeb`, administrador, contra la copia local)
1. «Perfiles HC»: elegir Odontología, ver los dos perfiles iniciales; crear uno con tres secciones, reordenar, renombrar,
   duplicar, intentar borrar uno con médicos (aviso).
2. Elegir Clínica: todo como antes (pestañas, Consulta/Telemedicina).
3. Ficha de un médico con clínica y odontología: dos selectores; cambiar el de odontología no toca el de clínica.
4. Alta de un médico con las dos HC con la API de odontología apagada: usuario creado y aviso de RF-26b.
5. Sin conexión: el panel no deja editar.
6. Médico de prueba (perfil 1 en la web): recibe «Ortodoncia» en su primer pedido (R-2: reasignarle «Odontología general»
   antes de las pruebas de la 103/104).

## 7. Riesgos del plan
- La copia A diverge de producción (`main` local y `origin/main` divergen): la migración y las rutas se suman sobre
  `salud360-api` como hasta ahora; sincronizar antes del despliegue conjunto (105 T10).
- Tocar el panel compartido puede romper clínica: los tests de clínica nombrados corren en cada tarea de la app.
