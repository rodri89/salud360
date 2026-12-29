# Plan 108 — Escritura de Historia médica, Examen clínico, Examen intrabucal y Plan de pagos

Spec: [spec.md](spec.md) (aprobada 2026-12-12). Dos tandas: **S (servidor, copia A)** y después **A (app)**, como fijan
las «Notas para el plan». La tanda S se cierra antes de empezar la A.

## 1. Resumen

- **Fuera de este repo — tanda S** (copia A del Laravel de odontología,
  `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`, rama `salud360-api`, **base `cedae9a`**;
  commits locales, **sin push ni producción**; el `.gitignore` de volcados ya está desde la 106 T1): reglas puras y siete
  pedidos de escritura nuevos.
- **En este repo — tanda A**: reglas puras, acciones nuevas en la cola de la 104, motor y repositorio, pantallas editables,
  lista del contador, E2E y cierre.
- **Sin migración local ni del servidor, sin dependencias nuevas.** Lo nuevo se guarda donde ya está lo de la 105
  (`registro_clinico` con tipos `odo_historia_medica`, `odo_examen_clinico`, `odo_examen_intrabucal`, `odo_plan_pagos`), la
  cola en `paciente_extra` (`odo_envio_*`, 104) y el borrador de la historia médica también en `paciente_extra` (dirty 0).
  El registro de envíos del servidor (`salud360_envios`) ya existe.

## 2. Tanda S — Laravel de odontología (copia A)

Tests: `cd <copia A> && /Applications/MAMP/bin/php/php7.4.33/bin/php vendor/phpunit/phpunit/phpunit --testsuite Unit`.
Prueba por HTTP con `curl` contra la copia local
(`http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php/api/salud360/...`) con token de prueba del
turnos local (scripts y tokens en `/tmp`, nunca en un repo), foto de la base antes y después (`CHECKSUM TABLE` + hash de
`odontogramas` + `AUTO_INCREMENT`, método de la 104 T3), datos inventados y limpieza por id y por clave de envío. Licencia y
vínculo del médico de prueba se ajustan y se restauran exactos (memoria de odontología).

### 2.1 Reglas puras (S1) — `app/Services/Salud360/Reglas/OrtodonciaEscrituraReglas.php` (nuevo)
- Historia médica: `tratamiento_medico` obligatorio y solo `si`/`no` exactos; ocho casillas a 0/1; medicación texto o vacío.
- Exámenes: lista de casillas de cada tabla (las columnas de la migración), todas a 0/1, independientes.
- Cuota: `cuota` obligatoria ≤ 191 caracteres (largo real: `defaultStringLength(191)`), `descripcion`/`extra` ≤ 65.535
  bytes, `fecha` válida, `valor` con `MontosReglas::validar` (≥ 0, 2 decimales, 8 enteros), `pagado` 0/1; cambio con
  **solo los campos enviados**; textos de error de la spec (RF-21).
- Generar: lista de 1 a 240 cuotas válidas (120 + 120), todas o ninguna.

### 2.2 Secciones de una fila (S2) — RF-10 a RF-14, RF-40, RF-42, RF-43
- `PUT pacientes/{id}/historia-medica`, `PUT pacientes/{id}/examen-clinico`, `PUT pacientes/{id}/examen-intrabucal` en
  `EscrituraController` (y rutas en `routes/api.php`): cartera, consulta de referencia listada (cualquier tipo, 105 RF-7),
  clave en `X-Salud360-Clave`, `EnviosService::aplicar` (tipos de envío `historia_medica`, `examen_clinico`,
  `examen_intrabucal`); escribe la fila de **menor id** o la crea; `consulta_id` pasa a la de referencia; **sin versión ni
  409** (DW-108-1); respuesta con la sección formateada por `HistoriaReglas` (la misma forma que la lectura).

### 2.3 Plan de pagos (S3) — RF-20 a RF-28, RF-41
- `POST pacientes/{id}/plan-pagos` (una cuota o `cuotas: [...]` para generar; todas o ninguna; tipos `cuota_alta`,
  `cuotas_generar`), `PUT plan-pagos/{id}` (campos enviados, incluido `pagado`; `consulta_id` pasa a la de referencia;
  tipo `cuota_editar`), `DELETE plan-pagos/{id}` (borrado físico; tipo `cuota_baja`). Cuota inexistente o de otro paciente:
  `404 no_encontrado` «Esa cuota ya no existe en la web», salvo el reintento de un envío ya aplicado (repite su respuesta,
  como la 104). No toca saldos ni `plan_tratamiento_pagos` (RF-29b).

### 2.4 Documentación y cierre del servidor (S4) — RF-44
- `md/API_SALUD360_ODONTOLOGIA.md`: los siete pedidos, códigos, «gana lo último», orden de despliegue (API antes que la app).
- Pasada de punta a punta por curl. Lista de archivos de la API para producción con `git diff --name-status cedae9a
  salud360-api` (sin `tests/` ni `md/`) y, por archivo, MD5 en `cedae9a` (`git show cedae9a:<archivo> | md5`) y MD5 nuevo
  (`md5 <archivo>`), para verificar producción antes de subir (producción tiene hoy lo de `cedae9a`, subido por el usuario).

## 3. Tanda A — esta app

### 3.1 `core/data`
- **A1** `odontologia/EscrituraOrtodoncia.kt` (nuevo, puro): `validarCuota` (RF-21, RF-21b con «sin tocar»),
  `validarGenerar` y `cuotasGeneradas(iniciales, valorI, mensuales, valorM, hoy)` (RF-22, RF-22b; «hoy» como parámetro,
  DW-108-5), `camposCambiados(cuota, editada)` (RF-25), `historiaParaEnviar(form)` → envío o borrador (RF-11),
  `formularioVacio(seccion)` (RF-17). Reusa `aceptarMontoConDecimales`/`montoParaEnviar` de la 104 y `CASILLAS_*` de
  `SeccionesOrtodoncia` (105).
- **A2** `odontologia/EscrituraOdontologia.kt`: `AccionOdontologia` suma `HISTORIA_MEDICA`, `EXAMEN_CLINICO`,
  `EXAMEN_INTRABUCAL`, `CUOTA_ALTA`, `CUOTAS_GENERAR`, `CUOTA_EDITAR`, `CUOTA_BAJA` (códigos = tipos de envío del servidor,
  con su sección); `sumarALaCola`: una sección de una fila reemplaza a la que no salió (RF-15); los cambios de una cuota se
  juntan con su alta sin salir, la baja de una cuota `odp-` sin salir saca todo sin mandar (como el plan); `planDeEnvio`
  sin cambios de criterio. `network/hc/OdontologiaEscrituraApi.kt`: los siete pedidos y sus DTOs; `clasificarErrorOdontologia`
  con 404 → `Rechazado(yaNoExiste = true)`.
- **A3** `sync/OdontologiaEnvio.kt`: confirmación de las secciones de una fila (id fijo `odw-<sección>-<ficha>`, crea o
  reemplaza la fila con lo devuelto) y de las cuotas (`odp-q…` → `odw-…`, varias en un generar; `PREFIJO_REEMPLAZO` para los
  ids que tenga la pantalla, trampa C3); baja confirmada → la fila sale sin marca (RF-28b); `yaNoExiste` → inactiva sin
  marca al descartar o releer (RF-28).
- **A4** `repos/OdontologiaRepository.kt`: escritura de las secciones de una fila (sobre la fila visible, menor id) y del
  borrador de la historia médica (`odo_borrador_historia_<paciente>` en `paciente_extra`, dirty 0, que **no** bloquea la
  lectura: RF-11b); cuotas: alta, generar, editar (solo campos cambiados), pagado y baja, siempre por `filaActiva`/`idVigente`;
  `OdontologiaBackend.aplicar`: lo pendiente o rechazado no se pisa (104 RF-38), el borrador no cuenta; cuota borrada en la
  web sin envío → marca de la 105 (RF-28c).
- **A4b** (cambio del 2026-12-12) lectura del bloque `ortodoncia`: una fila completa y válida reemplaza también los textos
  vacíos, salvo lo pendiente o rechazado (RF-16b; excepción a 105 RF-39 / 102 RF-57). Test: el que hoy fija «un vacío no
  pisa» en las secciones nuevas se reemplaza (`OdontologiaBackendTest`).
- **A7** `odontologia/EnviosQueNoSeVen.kt`: `descripcionDelEnvio` para las acciones nuevas (RF-33).

### 3.2 `especialidades/odontologia`
- **A5** `SeccionesOrtodonciaUi.kt` + estados nuevos (patrón `EstadoAlerta`/`Autoguardado` de la 101, falseables): las tres
  secciones de una fila editables en una consulta listada (autoguardado 600 ms, nunca envía desde ahí), «Cargar» en una sin
  cargar (RF-17), aviso y «Descartar» del borrador (RF-11b), estado de envío y acciones de la 104; en la vista sin consulta,
  solo lectura (RF-2). La etiqueta «Solo lectura» queda solo en la vista sin consulta (y en clínica nada cambia).
- **A10** (cambio del 2026-12-14): sin «Cargar»; una sección sin cargar muestra directamente el formulario vacío con el aviso
  «Sin datos cargados en la web» (RF-17); la fila se crea solo con el primer cambio, nunca al abrir ni con el «Guardar» de la
  consulta sin cambios (RF-17b); sin bloque o en la vista sin consulta, solo lectura (RF-17c). La regla de cuándo hay algo
  que guardar va como función pura en `core/data` (`EscrituraOrtodoncia.kt`) y el estado de la tarjeta en
  `SeccionesOrtodonciaUi.kt` / su estado falseable.
- **A6** Plan de pagos: «+» agregar, diálogo «Generar cuotas» (validación RF-22b), edición con lápiz y diálogo (como el
  trabajo realizado de la 101/104, con montos sin tocar exactos), casilla «Pagado» (un envío), borrar con confirmación
  (RF-27), estado por cuota, orden de la 105.
- **A7** `ListaDelContador.kt`: usa las descripciones nuevas; sin cambios de criterio.

### 3.3 Sin conexión
Todo pasa por la cola de la 104: guardado en el dispositivo, envío ~4 s después, reintentos, «En espera» sin API (RF-44).
El borrador de la historia médica no es un envío.

## 4. Decisiones (con la alternativa descartada)
- **D1. Rutas por sección (`PUT pacientes/{id}/historia-medica`…)** como la alerta de la 104. Descartado: un solo pedido
  «ortodoncia» con las tres (un cambio de casilla pisaría las otras dos secciones).
- **D2. Generar = un pedido con todas las cuotas (todo o nada).** Descartado: un pedido por cuota (planes a medias si se
  corta la señal).
- **D3. Borrador de la historia médica en `paciente_extra` aparte de la cola.** Descartado: un envío «en espera» (sumaría al
  contador y taparía la lectura, contra RF-11b).
- **D4. Reglas de validación del servidor en una clase nueva** (`OrtodonciaEscrituraReglas`), sin tocar `EscrituraReglas` más
  que para enrutar. Descartado: agrandar `EscrituraReglas` (más difícil de verificar contra producción).

## 5. Tests y RF
| Parte | Test | RF |
|---|---|---|
| S1 | `tests/Unit/Salud360OrtodonciaEscrituraReglasTest.php` (nuevo) | RF-11, RF-21, RF-22b, RF-25, RF-40, RF-41 |
| S2, S3 | tests Unit del controlador/servicio + curl | RF-10, RF-12 a RF-14, RF-20, RF-23 a RF-28, RF-40 a RF-43 |
| A1 | `:core:data` `EscrituraOrtodonciaTest` | RF-11, RF-17, RF-21, RF-21b, RF-22, RF-22b, RF-23, RF-25 |
| A2 | `:core:data` `EscrituraOdontologiaTest`, `OdontologiaEscrituraApiTest` (ampliados) | RF-3, RF-15, RF-20, RF-40 a RF-43 |
| A3 | `:core:data` `OdontologiaEnvioTest` (ampliado) | RF-16, RF-26, RF-28, RF-28b, RF-30 |
| A4 | `:core:data` `OdontologiaRepositoryEscrituraTest`, `OdontologiaBackendTest` (ampliados) | RF-1, RF-11b, RF-13, RF-24, RF-28c, RF-29b, RF-30 |
| A5, A6 | `:especialidades:odontologia` (estados falseables) + compilación web/Android/iOS | RF-2, RF-17, RF-11b, RF-20, RF-27, RF-29 |
| A7 | `:core:data` `EnviosQueNoSeVenTest`, `:especialidades:odontologia` `ListaDelContadorTest` | RF-32, RF-33 |
| A8 | `HcOdontologiaEscrituraE2ETest` (ampliado; se saltea sin propiedades) | RF-10 a RF-28, RF-44 |
| Clínica igual | `:especialidades:clinica:jvmTest` y los tests de clínica de `core:data` | — |

Comandos: `./gradlew :core:data:jvmTest --rerun` (uno: `--tests '*EscrituraOrtodoncia*'`),
`./gradlew :especialidades:odontologia:jvmTest --rerun`, `./gradlew -Pentorno=dev :composeApp:compileKotlinWasmJs --rerun`
(y `compileAndroidMain`, `compileKotlinIosSimulatorArm64`). En Gradle 9, `--rerun` después de **cada** tarea.

## 6. Prueba manual (`./gradlew devWeb` contra la copia local con la tanda S; nunca producción)
1. Consulta de ortodoncia y de odontología general: editar Historia médica (sin SI/NO → aviso y «Descartar»; con SI →
   llega `si`), Examen clínico e intrabucal; comparar en la web y ver la consulta de referencia cambiada.
2. Paciente sin examen (cambio del 2026-12-14): el formulario vacío aparece directamente con «Sin datos cargados en la
   web», sin «Cargar»; abrir y «Guardar» sin tocar nada → no se crea fila; marcar una casilla → fila con esa en «sí» y el
   resto en «no»; en la vista sin consulta y con la API sin bloque, solo lectura sin formulario.
3. Plan de pagos: agregar, generar (con validaciones: 0+0, 121, 10,555), editar una pagada, marcar pagado, borrar con
   confirmación; en la web, las existentes intactas al generar.
4. Cuota con valor negativo cargada por SQL: cambiar solo la descripción.
5. Borrar una cuota en la web: «Ya no figura»; borrar en la web una cuota con un cambio pendiente en la app: «Esa cuota ya
   no existe en la web».
6. Sin señal: cargar y ver que sale al volver, una sola vez; la vista sin consulta, solo lectura.
7. Perfil sin una sección con un envío rechazado: resolverlo desde el contador con la descripción nueva.
8. Saldos y Deudores sin cambios al pagar cuotas.

## 7. Cierre y despliegue (A9; nada se ejecuta en producción)
- Batería completa y E2E local.
- Lista de producción: (1) verificar en producción el MD5 de cada archivo de la lista de S4 contra su MD5 en `cedae9a`
  (si no coincide, PARAR); (2) respaldo; (3) subir los archivos de la API con su MD5 nuevo; `route:clear` (sin `migrate`,
  sin `.env`); (4) prueba de humo: `auth/perfil` 200, `historia` igual, un `PUT historia-medica` y un `POST plan-pagos` con
  un paciente de prueba y su limpieza; (5) recién después, la app (push a `main` con confirmación del usuario).
- Prueba manual del plan §6 lista para el usuario; `memoria/odontologia.md` al día.

### 7.1 Lista de la API para producción (S4, 2026-12-12; escrita, **no ejecutada**)
A en `6b1c512` (S4, solo md; el código es el de `a71dfe7`), base `cedae9a` (= lo que tiene producción hoy: 106 + 105,
subido por el usuario). `git diff --name-status cedae9a salud360-api` sin `tests/` ni `md/`: **3 archivos**, sin
migración, sin `.env`, sin `config/`.

| | Archivo | MD5 en `cedae9a` (producción hoy) | MD5 nuevo |
|---|---|---|---|
| A | `app/Services/Salud360/Reglas/OrtodonciaEscrituraReglas.php` | — (no existe) | `abbff25b61568b9f6890fa2d35eb4b78` |
| M | `app/Http/Controllers/Api/Salud360/EscrituraController.php` | `431ef15d4968e081c4bfb5334ae9bf64` | `4dbefd3b666231725eb74ee56c09af5f` |
| M | `routes/api.php` | `344cd58fcce33b6d893e1f28cc474780` | `0cfb0a741433b7ee14a98c7b1077d83f` |

Los MD5 de `cedae9a` coinciden con los «nuevos» de la lista de la 105 (§8 de su plan, columna `4002549`): si producción
tiene la 105 subida, tiene que dar eso. Usa de `cedae9a`, sin cambiarlos: `HistoriaReglas` (`historiaMedica`,
`examenClinico`, `examenIntrabucal`, `cuota`, listas de casillas), `EscrituraReglas` (`fecha`, `completado`,
`consultaDeReferencia`), `MontosReglas::validar`, `EnviosService` y la tabla `salud360_envios` (104).

**Orden (requiere aprobación aparte del usuario):**
1. **Verificar** en producción `md5` de `EscrituraController.php` y `routes/api.php` contra la columna `cedae9a`, y que
   `OrtodonciaEscrituraReglas.php` no exista. Si algo no coincide, **PARAR** (producción tiene otro cambio; no pisar).
2. **Respaldo** de los dos archivos `M` (copia con fecha fuera de `public`); la base no cambia de esquema, pero conviene
   el respaldo habitual del hosting.
3. **Subir** primero `OrtodonciaEscrituraReglas.php` (nuevo, nadie lo usa todavía), después `EscrituraController.php` y
   al final `routes/api.php` (las rutas recién apuntan a métodos que ya existen). Verificar el MD5 nuevo de los tres.
4. `php artisan route:clear` (y `config:cache` solo si producción ya lo usa; sin `migrate`, sin tocar el `.env`).
5. **Humo** (sin escribir en la HC real salvo el paso d, con un paciente de prueba):
   a. `GET api/salud360/auth/perfil` sin token → 401 `sin_token`.
   b. Con token de un médico de odontología: `GET auth/perfil` 200 y `GET pacientes/{id}/historia` igual que antes (con
      `ortodoncia`).
   c. `PUT plan-pagos/999999999` con clave `odo:humo108:<fecha>:x:cuota_editar` y `{"pagado":true,"consulta_id":<una
      consulta del médico>}` → `404 no_encontrado` «Esa cuota ya no existe en la web» (ruta viva, no escribe ni registra).
   d. Solo si el usuario lo autoriza y con un **paciente de prueba** de la cartera y una consulta suya: un `PUT
      historia-medica` (sin fila antes) y un `POST plan-pagos`; ver la respuesta y la web; limpiar después por id (la fila
      de `medical_histories`, la cuota) y los envíos por clave (`DELETE FROM salud360_envios WHERE clave LIKE 'odo:humo108:%'`).
      Nunca sobre un paciente real: la historia médica se pisa entera y no se recupera.
6. **Recién después, la app** (tanda A, push a `main` con confirmación del usuario). Si la app llegara antes, sus envíos
   quedan «En espera: la web todavía no acepta cambios desde la app» (404 sin `codigo`) y salen solos con la API (RF-44).

**Revisión de A9 (2026-12-14, no ejecutada):** A en `salud360-api` = `6b1c512`, árbol limpio. `md5` de los tres archivos
del árbol y `git show cedae9a:<archivo> | md5` coinciden con la tabla (el de `OrtodonciaEscrituraReglas.php` en `cedae9a`
da el MD5 vacío: no existe). `git diff --name-status cedae9a salud360-api` sin `tests/` ni `md/` sigue dando los mismos 3
archivos. Unit de A 612 / 1244 en verde. Recordatorios: la lista de la 105 (plan §8 de la 105) tiene que estar subida
antes (la columna `cedae9a` lo supone; si producción no la tiene, PARAR en el paso 1); `main` ya tiene la URL `release` de
odontología, así que la app (105 + 106 + 107 + 108) se publica **después** de la API. Pendiente conocido que viaja con la
app (sin corregir, ver tasks.md A9): heredado de la 104, el cambio de una fila cuya alta quedó rechazada queda «En espera».
La marca invisible de RF-28 se resolvió en la vuelta 1 de la validación (2026-12-14).

**Vuelta atrás:** volver `routes/api.php` y `EscrituraController.php` del respaldo (MD5 de `cedae9a`), `route:clear`, y
sacar `OrtodonciaEscrituraReglas.php` (o dejarlo: nadie lo usa sin las rutas). Sin migración que deshacer. Con la app de la
108 ya publicada, sus envíos nuevos vuelven a quedar «En espera» (no se pierden); lo que la API ya escribió queda en la web
como si lo hubiera guardado la web.

## 8. Riesgos del plan
- La copia A puede volver a divergir de producción después de `cedae9a`: S4 deja la verificación por MD5 antes de subir.
- `OdontologiaEnvio` ya tiene la trampa de los ids `odp-` (C3): toda operación de cuota pasa por `filaActiva`/`idVigente`.
- La web puede volver a guardar el plan por posición y pisar cuotas que escribió la app (fuera de alcance; anotado).
- Cuotas generadas con muchos elementos: un solo pedido grande; el tope de 240 lo acota.
