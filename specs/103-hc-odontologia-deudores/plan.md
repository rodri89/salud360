# Plan — Spec 103: HC de odontología, Deudores

Estado: aprobado (2026-12-05); ejecución de todas las tareas seguidas, sin parada intermedia (decisión del usuario)
Spec: [spec.md](spec.md), aprobada el 2026-12-05 (28 RF). App: rama `hc_odontologia`. Servidor: copia A, rama
`salud360-api`.

## 1. Resumen y decisiones clave

- **Servidor (A)**: un pedido nuevo de solo lectura `GET deudores` en el grupo `salud360` de la 102 (mismos controles:
  token de turnos, médico vinculado, HC habilitada, licencia, límites) y un dato **aditivo** `del_medico` en cada fila del
  trabajo realizado de `GET pacientes/{id}/historia`. Reglas puras nuevas (`DeudoresReglas`) que **reusan
  `SaldosReglas`** sobre las filas del médico. **Sin migración ni índices.**
- **App**: cliente y DTOs; reglas puras de Deudores (orden, total en centavos, búsqueda, «N de M», marca de pendientes,
  «De tus trabajos»); el listado guardado en **`Settings`** con clave por servidor y médico (**sin migración local**; la
  última sigue siendo `10.sqm`); un repositorio de Deudores; la entrada de menú en `MainShell`; la pantalla en
  `especialidades/odontologia`; «De tus trabajos» en `TrabajoRealizadoSeccion`.
- La marca «la fila es del médico» se guarda en los `campos` del registro de la fila (`RegistroClinico`), **con el médico
  al que corresponde**: sin columnas nuevas.
- 15 tareas en 4 etapas; se pueden hacer todo seguido.

## 2. Servidor de odontología (fuera de este repo)

Carpeta: `/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia` (A), rama `salud360-api`, commits
locales sin push. Base local `hc_odontologia` (MAMP `127.0.0.1:8889`).

Lo que hay hoy (leído): `PacienteController::historia` arma las cinco secciones con `HistoriaReglas` (el trabajo
realizado ordenado por fecha e id); `Salud360Controller` da `medico()` y `cartera($medicoUserId)` (pacientes activos con
asignación activa en `medico_pacientes`); `SaldosReglas` (`recalcular`, `saldoFinal`, en centavos enteros, PHP 7.2);
`consultas.medico_id` es el `users.id` del médico; `plan_tratamiento_pagos.consulta_id` es nullable con `ON DELETE SET
NULL` (una consulta borrada deja la fila sin consulta).

| Archivo | Responsabilidad | RF |
|---|---|---|
| `app/Services/Salud360/Reglas/DeudoresReglas.php` (nuevo, puro) | `filasDelMedico(filas, consultasDelMedico)`: las filas con `consulta_id` no nulo que está en el conjunto de consultas del médico (cualquier tipo). `deudaDelPaciente(filas)`: `SaldosReglas::saldoFinal` sobre esas filas y la fecha de la última por fecha e id. `esDeudor(saldo)`: redondeado a 2 decimales > 0. `ordenar(lista)`: saldo desc, apellido, nombre. `cortar(lista, 1000)`: los 1000 de mayor deuda + `cantidad`, `total` (suma exacta en centavos) e `incompleta` | RF-10, RF-11, RF-14, RF-15, RF-17 |
| `app/Http/Controllers/Api/Salud360/DeudoresController.php` (nuevo) | `GET deudores`: (1) ids de la cartera del médico (`cartera()`); (2) ids de consultas del médico (`consultas.medico_id`); (3) filas de `plan_tratamiento_pagos` de esos pacientes con `consulta_id` en esas consultas (una consulta con `whereIn`, orden por paciente, fecha e id); (4) reglas; (5) datos de la ficha (apellido, nombre, DNI, teléfono). Respuesta: `deudores[]` (`paciente_id`, `apellido`, `nombre`, `dni`, `telefono`, `saldo` texto con 2 decimales, `fecha_ultimo_trabajo`), `cantidad`, `total`, `incompleta`. Solo lectura | RF-2, RF-10 a RF-17 |
| `app/Services/Salud360/Reglas/HistoriaReglas.php` y `PacienteController::historia` (aditivo) | Cada fila de `trabajo_realizado` suma `del_medico` (`true` si su `consulta_id` es de una consulta del médico que pide; `false` si no o si es nulo). Las apps de la 102/104 ya publicadas lo ignoran (el cliente usa `ignoreUnknownKeys`) | RF-36 |
| `routes/api.php` | `Route::get('deudores', 'DeudoresController@index')` en el grupo de lectura de la 102 | — |
| `tests/Unit/Salud360DeudoresReglasTest.php` | Filas del médico (otro médico, sin consulta, consulta borrada, ortodoncia), saldo por fecha e id, 0,004 no es deudor, a favor no, orden y desempate, tope 1000 con total y cantidad de todos, total exacto (0,005 × 3) | RF-10, RF-11, RF-14, RF-15, RF-17 |
| `tests/Unit/Salud360HistoriaReglasTest.php` (ampliado) | `del_medico` verdadero, falso y con consulta nula | RF-36 |
| `md/API_SALUD360_ODONTOLOGIA.md` | `GET deudores` y el campo `del_medico` | — |

**Índices (RNF-5):** antes de escribir la consulta, `SHOW INDEX` de `consultas`, `plan_tratamiento_pagos` y
`medico_pacientes` en la base local; la consulta se arma con los índices que haya (claves foráneas de `consulta_id`,
`paciente_id`) y **no se crean índices**. Si una cartera grande tarda (medido con curl en la copia local con los datos de
prueba), se anota y se pregunta, sin agregar índices por su cuenta.

**Prueba por HTTP** (T3, T4): con datos inventados (dos médicos, filas de los dos, una sin consulta, una consulta
borrada, a favor, 0,004, una en ortodoncia), `GET deudores` y `GET historia`; conteos y `CHECKSUM TABLE` de
`plan_tratamiento_pagos`, `consultas`, `pacientes`, `medico_pacientes` y `medico_infos` iguales antes y después (los datos
de prueba se borran por id). Códigos de error iguales a los de la 102 (sin token, licencia vencida, médico no vinculado,
429).

## 3. App (este repo)

### `core/data` — red y DTOs

| Archivo | Cambio | RF |
|---|---|---|
| `network/hc/OdontologiaDtos.kt` | `DeudoresDto` (`deudores`, `cantidad`, `total`, `incompleta`), `DeudorDto`; `TrabajoWebDto` suma `@SerialName("del_medico") val delMedico: Boolean? = null` (`null` = web vieja) | RF-12, RF-15, RF-17, RF-36 |
| `network/hc/OdontologiaApi.kt` | `suspend fun deudores(): DeudoresDto` en `OdontologiaApi` y `OdontologiaApiRemota` (`GET deudores`) | RF-2 |

### `core/data` — reglas puras (`odontologia/DeudoresOdontologia.kt`, nuevo)

| Regla | RF |
|---|---|
| `ordenarDeudores` (saldo desc, apellido, nombre; montos en centavos) | RF-14 |
| `totalAMostrar(total)`: el total exacto que manda la web, redondeado solo al mostrar; textos con 2 decimales y coma (reusa el formato de la 102, RF-44b) | RF-13, RF-15 |
| `filtrar(lista, texto)`: nombre/apellido sin mayúsculas ni tildes; DNI sin puntos ni espacios; `textoNdeM(n, m)` | RF-20, RF-21 |
| `marcaDePendientes(envíos del paciente, filas del médico)`: sí si hay un envío pendiente, rechazado o en conflicto de una fila del médico (la misma regla que «De tus trabajos»); descartados no | RF-34 |
| `filaEsDelMedico(fila, medicoId, consultasDelMedicoEnLaApp)`: la marca guardada de la web si es de **ese** médico; una fila `odp-` (sin confirmar) es del médico si su consulta de referencia es una consulta suya (listada o creada desde la app) | RF-34, RF-36 |
| `deTusTrabajos(filas, ...)`: `conSaldos` sobre las filas del médico → saldo final; `null` si no hay ninguna o si alguna fila de la web no trae la marca (web vieja) | RF-36 |
| `debeRepetirAlVolver(ultimoPedido, ahora, confirmadosDelPacienteDesde)` y `puedePedir(ultimoPedido, ahora, forzado)` (un minuto) | RF-33, RF-43 |
| `ultimaConsulta(consultas)`: la más reciente por fecha de creación de las listadas del médico (incluidas las `odp-c` esperando alta); `null` → HC | RF-30, RF-31 |

### `core/data` — datos

| Archivo | Cambio | RF |
|---|---|---|
| `odontologia/DeudoresGuardados.kt` (nuevo) | Sobre `AlmacenDeTexto` (`Settings`, como `VigenciaDelCatalogo` de la 007): clave `odo_deudores_<hash de la URL del servidor de odontología>_<medicoId>`; guarda JSON (lista, total, cantidad, incompleta, fecha y hora); lee solo la de ese servidor y médico; solo se escribe con una respuesta completa y correcta. Nada `dirty`, nada en la base | RF-41, RF-41b, RF-42, RF-45 |
| `repos/OdontologiaBackend.kt` (`filaDeTrabajoWeb`) | Guarda en `campos` la marca `del_medico` con el `medicoId` de la sesión (`del_medico_de`); sin marca si la web no la manda | RF-36 |
| `repos/DeudoresRepository.kt` (nuevo) | `estado(): Flow` (guardado + error), `traer(forzado)` (un minuto, RF-43; errores con `motivoDeOdontologia`, los textos de la 102), `alVolverDe(pacienteId)` (RF-33, mirando la cola de la 104 por confirmados desde que se abrió), `marcas` (cola de la 104, RF-34), `abrir(deudor)`: paciente de la app vinculado con esa ficha, o lo agrega/vincula por DNI con las reglas de la cartera de la 102 (`emparejarFicha`, RF-27/RF-29) y devuelve la última consulta (`ultimaConsulta`) o la HC | RF-2, RF-3, RF-30 a RF-34, RF-40 a RF-44 |
| `repos/OdontologiaRepository.kt` | `deTusTrabajos(pacienteId, medicoId): Flow<Long?>` para la sección | RF-36 |
| `DataModule.kt` (compartido) | `single { DeudoresRepository(...) }` y `DeudoresGuardados` con `Settings` | — |

### Interfaz

| Archivo | Cambio | RF |
|---|---|---|
| `composeApp/.../MainShell.kt` (compartido) | `Rutas.DEUDORES`; en `Rol.MEDICO`, `ItemNav(Rutas.DEUDORES, "Deudores", …)` después de «Pacientes» solo si `odontologia` está en `c.especialidades` **y** hay backend de odontología para el entorno (la misma condición con la que `AppDi` lo registra); secretaria y admin no; la ruta queda bajo el aviso de rutas no permitidas como las demás | RF-1 |
| `especialidades/odontologia/DeudoresScreen.kt` (nuevo) | Total y cantidad arriba («De tus trabajos realizados»), buscador, «N de M», filas (apellido y nombre, DNI, teléfono, saldo, fecha, marca), «Actualizar», vacío («No hay pacientes con saldo pendiente.»), sin coincidencias, aviso de tope, «Actualizado el …» y motivo | RF-11b, RF-12 a RF-17, RF-20, RF-21, RF-40, RF-41 |
| `especialidades/odontologia/TrabajoRealizadoSeccion.kt` y `EstadoOdontologia.kt` | «De tus trabajos: <saldo>» junto al saldo total, con «Hay cambios sin enviar»; oculto si es `null` | RF-35, RF-36 |
| `composeApp/.../AppDi.kt` (compartido, si hace falta) | Registro de la pantalla | — |

### Lo que se reusa

De la 102: `motivoDeOdontologia` y los textos de error, el formato de montos (RF-44b), `emparejarFicha` y la cartera,
`conSaldos`. De la 104: la cola (`ColaOdontologia`) para pendientes y confirmados, las consultas `odp-c`. De la 007:
`AlmacenDeTexto`/`Settings`.

## 4. Decisiones (con la alternativa descartada)

| # | Decisión | Descartada y por qué |
|---|---|---|
| D1 | Listado guardado en `Settings` con clave por servidor y médico | Tabla local nueva (migración 11) o `paciente_extra` (es por paciente, y el listado es del médico) |
| D2 | La API calcula todo (filas del médico, saldo, total, tope) | Calcular en la app con la historia de cada paciente: un pedido por paciente (RF-2, RNF-2) |
| D3 | `del_medico` como campo aditivo de la historia | Pedido aparte por paciente; o que la app deduzca el médico de las consultas, que no conoce las de ortodoncia |
| D4 | Marca guardada con el médico (`del_medico_de`) | Solo un booleano: con otro médico en el mismo dispositivo mostraría «De tus trabajos» ajeno hasta releer |
| D5 | Total exacto calculado por la web | Sumar en la app los saldos redondeados: difiere del total real cuando hay más de 1000 o saldos con más decimales |
| D6 | Pantalla en `especialidades/odontologia` | `features/*`: no tiene tests y Deudores es solo de odontología |

## 5. Tests

Servidor: `php vendor/phpunit/phpunit/phpunit --testsuite Unit` (+ curl de §2).

App (`./gradlew :core:data:jvmTest`, `:especialidades:odontologia:jvmTest`):

| Test | RF |
|---|---|
| `DeudoresOdontologiaTest` (commonTest): orden, total, filtro con tildes y DNI con puntos, «N de M», marca de pendientes, fila del médico (web, `odp-`, otro médico, sin marca), «De tus trabajos» (`null` sin filas o web vieja), un minuto y volver, última consulta | RF-13 a RF-15, RF-20, RF-21, RF-30, RF-31, RF-33, RF-34, RF-36, RF-43 |
| `OdontologiaDtosTest` (ampliado): `deudores` y `del_medico` presente y ausente | RF-12, RF-17, RF-36 |
| `DeudoresGuardadosTest`: por servidor y médico, otro médico/entorno no lo ve, respuesta con error no lo pisa | RF-41, RF-41b, RF-42 |
| `DeudoresRepositoryTest` (servidor falso): un pedido, errores con su motivo (sin conexión, licencia, 429 sin reintento), guardado y fecha, abrir (vinculado, agrega por DNI, dos fichas con el mismo DNI, sin consulta → HC), volver con y sin confirmados | RF-2, RF-3, RF-30 a RF-34, RF-40 a RF-45 |
| `OdontologiaBackendTest` (ampliado): `del_medico_de` guardado; otro médico no lo hereda | RF-36 |
| Módulo: estado de la pantalla y de «De tus trabajos» | RF-11b, RF-16, RF-35, RF-36 |
| `HcOdontologiaDeudoresE2ETest` (se saltea sin `salud360.test.hc.odontologia`): contra la copia local con datos inventados de dos médicos, compara con la regla y limpia por id | RF-2, RF-10 a RF-17, RF-36 |

A mano (`./gradlew devWeb` contra la copia local y un teléfono): lista en T14.

## 6. Orden de despliegue

1. Servidor local: T1 a T4.
2. App contra la copia local: T5 a T13 → prueba manual (T14).
3. **Producción, con aprobación aparte** (lista escrita en T15, no ejecutada):
   0. **Verificación previa (solo lectura)**: bajar por FTP el `MedicoController.php` de producción y comparar su MD5 con
      el de `saldos-por-fecha` (`eb67a7f`) y el de `main` de A; anotar el resultado (no cambia nada de la 103: DW-103-3 y
      DW-103-6). Respaldo de la base de producción de odontología.
   1. Subir por FTP `DeudoresController.php`, `DeudoresReglas.php`, `HistoriaReglas.php`, `PacienteController.php` y
      `routes/api.php` (comparar MD5 con la rama); `php artisan route:clear` (o `route:cache` si producción lo usa).
      Sin `.env` ni base. Probar `GET deudores` y `GET historia` con el médico de prueba. La app publicada (104) sigue
      igual porque ignora `del_medico`. Rollback: los archivos anteriores + `route:clear`.
   2. Publicar la app (web por push a `main` con confirmación; Android e iOS).

### 6.4 Lista de producción (T15, escrita el 2026-12-05, **no ejecutada**)

Se ejecuta solo con aprobación del usuario. A = `public_html/odontologia/odontologia`, rama `salud360-api` (commits de la
103: `7a81b80`, `3dc176c`, `8afe712`). Sin migración, sin índices, sin `.env`, sin `composer`.

0. **Verificación previa, solo lectura** (no cambia nada de la 103):
   - Bajar por FTP `app/Http/Controllers/MedicoController.php` de producción y sacar su MD5. Referencias:
     `saldos-por-fecha` (`eb67a7f`) = `fd6a49f0304c15639b07625e670001b6`; `main` y `salud360-api` =
     `b2a9ad3403a55cfda14b302c1bd5cf14`. Anotar cuál coincide (DW-103-3, DW-103-6: el Deudores de la web es aparte;
     la 103 no lo toca). Si no coincide con ninguno, anotarlo y seguir igual (no se sube).
   - Bajar los tres archivos que la 103 modifica y comparar con la versión de la 104 que ya debería estar
     (`adfe3e7`): `PacienteController.php` = `8508d3e02aa9c1952e867bdc62bd2c18`, `HistoriaReglas.php` =
     `c029295ef714c75c19024e9fecbb3de6`, `routes/api.php` = `24a97dd4e3bc0e20d1c706b4dfc0555a`. **Si alguno no
     coincide, PARAR**: producción no tiene la 104 completa y subir estos archivos llevaría cambios de la 104 sin
     revisar.
   - Respaldo de la base de producción de odontología (dump completo) y copia de los tres archivos bajados (rollback).
1. **Subir por FTP** (5 archivos) y comprobar el MD5 de cada uno ya subido:
   - `A app/Http/Controllers/Api/Salud360/DeudoresController.php` = `2249c00bf27c829bf248a6cb28dd621c`
   - `A app/Services/Salud360/Reglas/DeudoresReglas.php` = `7c521c5b92c27f6381fb366ad58515a7`
   - `M app/Http/Controllers/Api/Salud360/PacienteController.php` = `689d53f778011bd8c5942f9a992e938b`
   - `M app/Services/Salud360/Reglas/HistoriaReglas.php` = `004b1bcd48d6a416b96e714258ad4e14`
   - `M routes/api.php` = `6452d895f2b480a56f5ca09f4ea8a687`
   - No se suben: `tests/Unit/*` ni `md/API_SALUD360_ODONTOLOGIA.md` (doc, opcional).
2. `php artisan route:clear` (o `route:cache` si producción tiene las rutas cacheadas: mirar si existe
   `bootstrap/cache/routes*.php` antes).
3. **Probar con el médico de prueba** (solo lectura): `GET .../api/salud360/deudores` → 200 con `deudores`, `cantidad`,
   `total`, `incompleta`; sin token → 401; `GET pacientes/{id}/historia` de un paciente suyo → cada fila de
   `trabajo_realizado` con `del_medico`. La app publicada (104) sigue igual: ignora `del_medico` y no pide `deudores`.
4. **Rollback**: borrar los dos archivos nuevos, volver a subir los tres respaldados y `route:clear`. La base no cambió.
5. Recién después, la app (paso 2 de arriba): web por push a `main` (con confirmación), Android e iOS. Al revés, el menú
   «Deudores» mostraría el error de la web y «De tus trabajos» quedaría oculto.

## 7. Preguntas

Ninguna. Migración local: **no** (D1). Migración, índices o cambios de esquema en el servidor: **no**. Dependencias
nuevas: ninguna.
