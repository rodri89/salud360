# Plan 105 — Consultas de ortodoncia y secciones Historia médica, Examen clínico, Examen intrabucal y Plan de pagos

Spec: [spec.md](spec.md) (aprobada 2026-12-10). Depende de la **106** y la **107** (va última). Cierra con el despliegue
conjunto 105 + 106 + 107.

## 1. Resumen y tamaño

- **Fuera de este repo (copia A, rama `salud360-api`, sin push ni producción):** lectura (bloque de ortodoncia y
  consultas tipo 1) y escritura (consulta tipo 1 como referencia). El `.gitignore` de volcados ya lo dejó la 106 T1
  (RNF-7): **verificarlo antes del primer commit de esta spec**.
- **En este repo:** DTOs y lectura, listado de consultas con los dos tipos, reglas y pantallas de las cuatro secciones
  nuevas, escritura desde una consulta de ortodoncia, Deudores, E2E local.
- **Tamaño:** 10 tareas (3 de servidor marcadas **[A]** + 7 de la app). Entra en el máximo de 10, así que **no se divide**;
  las tareas de servidor están separadas y van primero, como pide «Notas para el plan». Si al implementar alguna tarea se
  parte, se separa en una 105b la app (T4–T10) sin tocar las de servidor.
- **Sin migración local** (todo en `registro_clinico`, `consulta` y `paciente_extra`, como la 102) y sin dependencias nuevas.

## 2. Cambios fuera de este repo — Laravel de odontología (copia A)

Tests: `/Applications/MAMP/bin/php/php7.4.33/bin/php vendor/phpunit/phpunit/phpunit --testsuite Unit` en la copia A; curl
contra la copia local con la foto de la base antes/después (método de la 104 T3) y datos de prueba inventados limpiados
por id. Nada se pushea.

### 2.1 Lectura (T1) — RF-1 a RF-6
- `ConsultasReglas`: la lista de la historia suma las consultas **tipo 1** del médico (cerradas y en curso) con su tipo;
  `TIPO_ODONTOLOGIA_GENERAL` sigue siendo el que crea la escritura (RF-8).
- `HistoriaReglas` + `PacienteController@historia`: bloque `ortodoncia` con `historia_medica`, `examen_clinico`,
  `examen_intrabucal` (cada uno objeto o `{"sin_cargar": true}`) y `plan_pagos` (lista; vacía = sin cuotas); fila de
  **menor id** (RF-5); montos con sus decimales y `pagado` booleano; `tratamiento_medico` tal cual (la app decide RF-32b).
  Un servidor viejo no trae `ortodoncia` («sin bloque»).
- No escribe nada (salvo lo de la 106 RF-43, que ya existe).

### 2.2 Escritura (T2) — RF-7, RF-8
- La validación de «consulta listada del médico y el paciente» de la 104 (`EscrituraReglas` / `EnviosService`) acepta
  también tipo 1, para alerta, odontograma, radiografías, plan y trabajo realizado, sin condición de perfil. Alta de
  consulta sin cambios (tipo 5).

### 2.3 Documentación (T3) — RF-9
- `md/API_SALUD360_ODONTOLOGIA.md`: bloque `ortodoncia`, consultas tipo 1, referencia tipo 1. Pasada de punta a punta por
  curl. Lista de archivos para el despliegue conjunto (junto con los de la 106).

## 3. Cambios en este repo

### 3.1 `core/data` (T4 a T7)
- `network/hc/OdontologiaDtos.kt`: `ConsultaWebDto.tipo`, `OrtodonciaWebDto` (las tres secciones con `sin_cargar` y la lista
  de cuotas); campos opcionales (servidor viejo = `null` = «sin bloque»).
- `repos/OdontologiaBackend.kt` / `odontologia/LecturaOdontologia.kt`:
  - consultas tipo 1 guardadas como las de tipo 5 (`odw-c…`, `tipo` = el de la app, `consulta`) más la marca
    `odo_ortodoncia_<consultaId>` en `paciente_extra` (dirty 0, como `odo_ausente_*`);
  - secciones nuevas en `registro_clinico` con ids `odw-` por sección (`odo_historia_medica`, `odo_examen_clinico`,
    `odo_examen_intrabucal`; cuotas en `odo_plan_pagos` una fila por cuota), `remoto_id`, dirty 0;
  - «sin bloque» no marca ni borra (RF-38c); «sin cargar» con datos previos → marca «Ya no figura en la web» de la tarjeta
    (RF-38b); cuota o consulta que falta → marca (RF-38).
- `odontologia/SeccionesOrtodoncia.kt` (nuevo, puro): `respuestaTratamiento(valor)` (`si`/`no` exactos, RF-32b), grupos y
  opciones con los textos de la web (RF-33), `cuotasOrdenadas` (sin fecha primero, después fecha e id; RF-34),
  `valorDeCuota` (dos decimales, coma, signo; reusa `montoParaMostrar`, RF-35), `estadoDeLaTarjeta` (datos / sin cargar /
  la web no envía —solo si el bloque nunca llegó para el paciente— / ya no figura, RF-36, RF-36b, RF-38b).
- `listaDeConsultasDeOdontologia`: los dos tipos por fecha, marca «Ortodoncia» y «En curso» (RF-20).
- `DeudoresRepository.abrir`: última consulta entre las listadas de los dos tipos (RF-41); sin consultas, como la 103
  (RF-42).
- Escritura: comprobar que `OdontologiaRepository`/`OdontologiaEnvio` no filtran por tipo la consulta de referencia;
  si lo hacen, aceptar la de ortodoncia (RF-23). Rechazo del servidor sin T2 desplegado → rechazo de la 104 (RF-9).

### 3.2 `especialidades/odontologia` (T8)
- Cuatro renderers nuevos (`HistoriaMedicaSeccion`, `ExamenClinicoSeccion`, `ExamenIntrabucalSeccion`,
  `PlanPagosSeccion`) en solo lectura con «Solo lectura» (RF-22), registrados en la contribución y en el catálogo de la 107
  (dejan de ser «desconocidas»). Cabecera de la consulta de ortodoncia con «Ortodoncia» y la de la 107 (RF-21, RF-24).

## 4. Sin conexión
Como la 102: lo último traído se muestra con la configuración guardada (107); nada `dirty`; lo editado desde ortodoncia
entra en la cola de la 104.

## 5. Decisiones (con la alternativa descartada)
- **D1. La consulta tipo 1 se guarda con el tipo `consulta` de la app y la marca `odo_ortodoncia_<id>`.** Descartado: un
  tipo `ortodoncia` en la definición (tocaría `tiposNuevos`, reabrir y el armado de la 107).
- **D2. Plan de pagos una fila de `registro_clinico` por cuota** (como el plan y el trabajo de la 102). Descartado: un JSON
  en un campo (rompe «Ya no figura» por cuota).
- **D3. `sin_cargar` explícito en la API.** Descartado: `null` (confunde «sin bloque» con «sin cargar», RF-3).
- **D4. Las 3 tareas de servidor primero y separadas, sin dividir la spec** (10 tareas). Descartado: 105a/105b ahora.

## 6. Tests y RF
| Parte | Test | RF |
|---|---|---|
| [A] lectura | `Salud360HistoriaReglasTest` (ampliado), `Salud360ConsultasReglasTest` | RF-1 a RF-6 |
| [A] escritura | test Unit de la validación de referencia + curl | RF-7, RF-8 |
| DTOs y lectura | `:core:data` `LecturaOrtodonciaTest`, `OdontologiaBackendTest` (ampliado) | RF-1, RF-3, RF-20, RF-30, RF-38 a RF-40 |
| Reglas de pantalla | `:core:data` `SeccionesOrtodonciaTest` | RF-32, RF-32b, RF-33 a RF-36b |
| Lista y Deudores | `:core:data` `LecturaOdontologiaTest` (ampliado), `DeudoresRepositoryTest` (ampliado) | RF-20, RF-41, RF-42 |
| Escritura | `:core:data` `OdontologiaRepositoryEscrituraTest`, `OdontologiaEnvioTest` (ampliados) | RF-7, RF-9, RF-23 |
| Pantallas | `:especialidades:odontologia:jvmTest` + compilación web/Android/iOS | RF-21, RF-22, RF-24 |
| E2E local | `HcOdontologiaE2ETest` / `HcOdontologiaEscrituraE2ETest` ampliados (se saltean sin propiedades) | RF-1 a RF-9, RF-23 |

## 7. Prueba manual (`./gradlew devWeb`, copia local con 106 + 107 + 105)
1. Médico con consultas de los dos tipos: lista por fecha con «Ortodoncia»; abrir una de cada tipo: mismas secciones (las
   del perfil).
2. Perfil «Ortodoncia»: Historia médica, exámenes y Plan de pagos iguales a la web (comparar a mano), en solo lectura;
   «tratamiento médico» con un valor «Si» en la base de prueba: sin marcar.
3. Editar odontograma, plan, trabajo y radiografía desde una consulta de ortodoncia: llegan a la web con esa consulta.
4. Regenerar el plan de pagos en la web con menos cuotas: «Ya no figura en la web» en las que faltan.
5. Deudores: tap a un deudor con filas solo en ortodoncia → su consulta de ortodoncia.
6. Sin conexión: lo último traído.

## 8. Despliegue conjunto (T10, no se ejecuta sin aprobación aparte)
Lista única para producción de **105 + 106 + 107**: sincronizar A con producción, `.gitignore` verificado, migración de la
106 sola con `--path`, archivos de la API (106 y 105) con MD5, `route:clear`, `config:cache`, prueba de humo, y recién
después la app (web) con su línea `release` de odontología. **Ningún push ni subida en esta spec.**

**Archivos de la API (anotado en T3, 2026-12-11; A en `4002549`, base `14e1f81` = antes de la 106).** Solo código: tests y `md/`
no se suben. Antes de pisar un archivo `M`, comparar el MD5 de producción con el de `14e1f81`; si no coincide, PARAR (producción
tiene otro cambio en ese archivo). Después de subir, el MD5 en producción tiene que ser el de `4002549`.

| | Archivo | MD5 `4002549` | MD5 `14e1f81` |
|---|---|---|---|
| A | `database/migrations/2026_12_10_000000_create_salud360_perfiles_tables.php` (106; `migrate --path` de este solo) | `76239fb3d2174993ea9ba22af25d8a97` | — |
| A | `app/Services/Salud360/Reglas/PerfilesReglas.php` (106) | `b251c7cc6ba87659165059109eff3b81` | — |
| A | `app/Services/Salud360/Reglas/PerfilesAdminReglas.php` (106) | `fcb8aa0ba5f58831f211b4877fd600d6` | — |
| A | `app/Services/Salud360/PerfilesService.php` (106) | `c4ba262d0c4fafaec925bb4b84501451` | — |
| A | `app/Services/Salud360/PerfilesAutomaticosService.php` (106) | `8f43f36e7d25a9e30c4f446474d2f8f7` | — |
| A | `app/Http/Controllers/Api/Salud360/PerfilesController.php` (106) | `2bfd4b33a1a0383fc881d027e18340c7` | — |
| M | `app/Http/Middleware/Salud360Api.php` (106) | `1212a39307b7867088f8e4247227adb5` | `8b26c4faf30f94f95a4cc66bd37afe02` |
| M | `routes/api.php` (106) | `344cd58fcce33b6d893e1f28cc474780` | `6452d895f2b480a56f5ca09f4ea8a687` |
| M | `app/Services/Salud360/Reglas/ConsultasReglas.php` (105) | `a12a85ffc60eb3ad93a2e4c9dfed952a` | `2c00cd79d17f84af68fbfb6fbfa842d6` |
| M | `app/Services/Salud360/Reglas/HistoriaReglas.php` (105) | `775b2a1712e0b58374e5c64f9c4f00ce` | `004b1bcd48d6a416b96e714258ad4e14` |
| M | `app/Services/Salud360/Reglas/EscrituraReglas.php` (105) | `cfef2e5dd25c42de5abece68f54ccde4` | `a06883c156814ae35d16d3347e746174` |
| M | `app/Http/Controllers/Api/Salud360/PacienteController.php` (105) | `0275ff6936e7fa6fafeef6bd20b20f4a` | `689d53f778011bd8c5942f9a992e938b` |
| M | `app/Http/Controllers/Api/Salud360/EscrituraController.php` (105) | `431ef15d4968e081c4bfb5334ae9bf64` | `f791e99525dc24a755fb89ab8a988de8` |

Requisito: producción ya tiene la API de `salud360-api` hasta `14e1f81` (listas de la 102, 103, 104 y 008). Si no, primero esas.
Orden: respaldo de los 13 archivos y de la base → migración sola → los 6 nuevos → los 7 modificados → `route:clear`,
`config:cache` → humo (`GET auth/perfil` sin token 401; con token del médico `GET config` y `GET pacientes/{id}/historia` con
`ortodoncia` y `tipo`) → recién después la app. Rollback: volver los 7 archivos `M` del respaldo y sacar los 6 nuevos (las tablas
de perfiles pueden quedar: la API vieja no las lee). T10 revisa la lista; nada se ejecuta sin aprobación aparte.

**Revisión de T10 (2026-12-11, no ejecutada).** Los 13 MD5 de la tabla coinciden con `cedae9a` (HEAD de A; `cedae9a` solo
agrega el md) y con el árbol de trabajo de A, limpio. Lo que se suma a la lista:

1. **El orden API → app es obligatorio, no prolijidad.** `main` ya tiene `salud360.entorno.release.hc.odontologia`
   (`05828cd`): la web publicada ya habla con la API de odontología de producción. Una app con la 107 contra una API sin la
   106 recibe 404 en `GET config`; `ConfigHcRepository.estado` lo toma como fallo y, sin copia guardada, el médico de
   odontología ve «la primera vez hace falta conexión» **sin ninguna sección** y «Nueva consulta» no crea nada. Por lo mismo,
   **el rollback de la API solo vale antes de publicar la app**; con la app ya publicada, primero volver la app.
2. **Antes de publicar la app, mirar las asignaciones.** Tras el humo, como administrador (`GET config/asignaciones` o el
   panel de una app local `-Pentorno=release`, sin publicar): la carga inicial corrió (dos perfiles) y cada médico de
   odontología vinculado tiene perfil. Los no vinculados o duplicados quedan sin perfil y verían «Falta que el administrador
   te asigne un perfil»: asignarlos antes de publicar.
3. **Humo ampliado:** además de lo de arriba, con el token de un médico, `GET pacientes/{id}/historia` de un paciente con
   ortodoncia trae `tipo: 1` y el bloque; uno sin ortodoncia, las cuatro con `sin_cargar: true` y `plan_pagos: []`. Un `PUT`
   de escritura de la 104 con una consulta tipo 1 de referencia **no** se prueba en producción (escribe en la HC real).
4. **La app:** se publica con un push a `main` de la rama `hc_odontologia` (unión con lo que haya en `main`), que el deploy de
   GitHub Actions sube solo: confirmación aparte del usuario, como siempre. Antes, en la rama: batería de T10 en verde y la
   prueba manual conjunta (tasks.md, T10) pasada.
5. **Sin migración local en la app** (las tres specs): no hay versión de base nueva, una vuelta atrás de la app no descarta
   tablas en la web.

## 9. Riesgos del plan
- El médico de prueba de la copia local (perfil 1) cambia de comportamiento (106 R-2): asignarle el perfil que haga falta
  antes de cada prueba.
- La validación de referencia de la 104 puede estar en más de un lugar del servidor (alta de fila y edición): T2 los
  busca todos con grep y los cubre con tests.
