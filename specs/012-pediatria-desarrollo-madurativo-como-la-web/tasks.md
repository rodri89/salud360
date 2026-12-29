# Tareas — Spec 012: desarrollo madurativo de pediatría como en la web

Estado: borrador

Dos tandas. **[API]** = repo de pediatría, rama `salud360-desarrollo`, solo en la copia local: reglas puras con
`vendor/bin/phpunit --testsuite Unit` y HTTP contra la base descartable `hc_pediatrica_t011` (scripts en
`database/salud360_t011/`), con conteos y `CHECKSUM TABLE` de `hc_pediatrica` iguales antes y después. **[App]** = este
repo, tests de Gradle. Una tarea por vez, tests primero. Nada se sube por FTP; los push a `main` (pediatría y Salud 360)
son publicación, con aprobación aparte y fuera de estas tareas.

Orden: T1 → T2 → T3 (API) y T4 → T5 → T6 → T7 → T8 → T9 (app). T4 a T8 usan el contrato de T3 con servidor falso (no
necesitan la API corriendo); la prueba manual de T9 necesita T1 a T3 en la copia local.

## Tanda 1 — API de pediatría

- [x] **T1. [API] Catálogo y datos de prueba en la descartable.** RF-1, RF-11
  - Script `database/salud360_t011/catalogo_t012.sh` que copia a `hc_pediatrica_t011` **solo** la tabla de catálogo
    `desarrollo_madurativos` (estructura y filas) desde la base local; `cargar_t012.sql` con un paciente inventado y
    consultas cerradas, abierta de otro médico y dada de baja, hitos logrados/no logrados, dos consultas del mismo día,
    una fila `checked = 2`, una con `consulta_id = 0` y la observación; su limpieza en `limpiar.sql`. Verificar que los
    `mes` del catálogo son exactamente 0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18 y 24.
  - Hecho cuando: catálogo copiado (176 hitos + observación), carga y limpieza dejan los conteos de la descartable
    iguales, `conteos.sql` de `hc_pediatrica` igual antes y después, y la verificación de `mes` queda anotada.
  - Hecha (2026-12-29, sin commit, rama `salud360-desarrollo` de pediatría): `catalogo_t012.sh` copia la tabla entera
    (178 filas: 176 hitos activos, la observación y un hito inactivo; `CHECKSUM` igual al de la base local);
    `verificar_t012.sh` confirma meses **exactamente** 0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18 y 24, la lista `tramos` de
    `HitosDesarrolloCatalogo` igual y los 176 hitos con el mismo id, mes y área (probado también que falla si se cambia un
    `mes`). `cargar_t012.sql`: pacientes 900020 y 900021, consultas 900801–900812, filas 900830–900844, con el
    resultado esperado del bloque anotado en su encabezado (verificado con SQL). Las filas con `consulta_id = 0` y de una
    consulta inexistente se cargan con las claves foráneas apagadas (la base local tiene FK a `consultas`). Limpieza en
    `limpiar.sql` (y `limpiar.sh`, que ya la cubría): descartable con los mismos conteos en sus 55 tablas antes y
    después; `conteos.sql` (ahora con las dos tablas de desarrollo) y `CHECKSUM` de las 55 tablas de `hc_pediatrica`
    iguales antes y después.

- [x] **T2. [API] Reglas puras `DesarrolloReglas`.** RF-1, RF-11
  - `valoresDelPaciente` y `tramosPorConsulta` (plan §1.1).
  - Hecho cuando: `tests/Unit/DesarrolloReglasTest.php` (en rojo primero) da verde: consulta más reciente por día e id,
    excluye dadas de baja, inexistentes, `consulta_id = 0`, `checked` ≠ 0/1 y observación; incluye abiertas de otro
    médico; tramo por la fila de menor id contando «no logrado». Toda la suite Unit en verde.
  - Hecha (2026-12-29, sin commit, rama `salud360-desarrollo` de pediatría): `app/Services/Salud360/DesarrolloReglas.php`
    con `valoresDelPaciente($filas, $idObservacion)` → `['dm_<hito>' => ['valor','consulta_id','fecha']]` y
    `tramosPorConsulta($filas, $mesDeHito, $idObservacion = null)` → `['<consulta>' => mes]`. Cada fila trae `id`, `hito`,
    `checked`, `activo` (de la fila), `consulta_id`, `consulta_existe`, `consulta_activo` y `consulta_fecha`; acepta
    valores como texto. `tests/Unit/DesarrolloReglasTest.php`: 12 tests con las filas y los esperados de
    `cargar_t012.sql`; rojo (12 errores, sin la clase) y después verde (12 tests, 15 aserciones); 4 mutaciones
    detectadas. Suite Unit: 103 tests, 294 aserciones, en verde. Desvío: `tramosPorConsulta` suma `$idObservacion`
    (opcional) y las dos reglas también descartan la fila con `activo` ≠ 1.

- [x] **T3. [API] Bloque `desarrollo_paciente` en `GET consultas/{id}` y documentación.** RF-1, RF-11, RF-12
  - `SeccionesService::leerDesarrolloPaciente` (una sola consulta a la base) y `ConsultaController::show`; documentar el
    bloque en `md/API_SALUD360_PEDIATRIA.md`.
  - Hecho cuando: `probar_t012.php` por HTTP contra la descartable confirma valores, consultas, fechas y `tramos`
    esperados, que el resto de la respuesta no cambió y que `edad_meses` sigue en `consulta`; conteos de `hc_pediatrica`
    iguales; phpunit Unit verde.
  - Hecha (2026-12-29, sin commit, rama `salud360-desarrollo` de pediatría): `DesarrolloReglas::bloque` (objetos aunque
    estén vacíos), `SeccionesService::leerDesarrolloPaciente` (una consulta SQL con LEFT JOIN a `consultas` y al
    catálogo, más la del id de la observación, en caché; con 150 consultas: 2 consultas SQL, 11 ms) y
    `ConsultaController::show`, que suma el bloque siempre (no depende de la marca de la 011) y lo omite si su lectura
    falla. Doc en `md/API_SALUD360_PEDIATRIA.md` («Desarrollo madurativo del paciente», con despliegue y verificación
    en producción). Unit: 3 tests nuevos (rojo 3 errores → verde); suite 106 tests, 300 aserciones; `php -l` 344
    archivos sin errores. `probar_t012.php`: 14 casos OK (bloque exacto desde cinco consultas, abierta de otro médico,
    `edad_meses` en `consulta`, objetos vacíos en el JSON crudo, 404 y 403 sin bloque, 22 respuestas idénticas a las de
    antes sin el bloque, leer no escribe). Regresión: T4 21/21, T5 19/19, T6 16/16, T7 3/3, T8 9/9, cartera 15/15.
    `hc_pediatrica`: `CHECKSUM` de 55 tablas y `conteos.sql` iguales; descartable limpia (solo el catálogo).

**Tanda 1 (API) cerrada (2026-12-29), sin commit ni push:** catálogo y datos de prueba (T1), reglas puras (T2) y bloque
`desarrollo_paciente` (T3) en la rama `salud360-desarrollo` de pediatría. Para publicar: commit y push a `main` de
pediatría (despliega a producción) **antes** que la app, con aprobación aparte; verificación en la doc de la API.

## Tanda 2 — App

- [x] **T4. [App] `DesarrolloGuardado` y DTOs.** RF-16, RF-17, RF-20
  - Registro en `Settings` por servidor y ficha (plan §2.1), índice con tope de 200, `borrarTodo`,
    `borrarDeOtrosServidores`, reemplazo por número de pedido; `HcConsulta.edadMeses` y `HcDesarrolloPaciente`;
    `alCerrarSesion` en `DataModule` llama también a `borrarTodo`.
  - Hecho cuando: `DesarrolloGuardadoTest` (almacén en mapa: guardar, reemplazar, lectura vieja que no pisa, tope,
    borrar todo, otro servidor) y los tests de DTOs dan verde; `:core:data:jvmTest` completo verde.
  - Hecha (2026-12-29, sin commit): `core/data/.../pediatria/DesarrolloGuardado.kt` (`RegistroDesarrollo` con
    `conBloque`, `pedidoEn`, `valores`, `tramos`, `edades`, `tramoPrimerToque`; clave
    `pediatria.desarrollo.<servidor sin la barra final>.<ficha>`; índice con tope de 200; `numeroDePedido` crece con el
    reloj y se recuerda entre sesiones; lo que escribe va con un `Mutex`, por eso es `suspend`); DTOs
    `HcConsulta.edadMeses`, `HcDesarrolloPaciente` y `HcValorDesarrollo`; `DataModule` registra `DesarrolloGuardado` con
    el servidor de pediatría y `alCerrarSesion` llama también a `borrarTodo`. Tests: `DesarrolloGuardadoTest` (9),
    `HcDesarrolloPacienteDtoTest` (5) y `DataModuleLicenciaTest` +1 (cerrar sesión borra los bloques; sin el gancho
    falla); rojo (no compilaba) y después verde. `:core:data:jvmTest` 3951 en verde; compilan wasmJs y Android (dev).

- [x] **T5. [App] Reglas puras `DesarrolloDelPaciente`.** RF-2, RF-3, RF-4, RF-5, RF-6, RF-9, RF-10, RF-11, RF-12, RF-13, RF-15, RF-21
  - Plan §2.2.
  - Hecho cuando: `DesarrolloDelPacienteTest` (commonTest, en rojo primero) da verde con
    `.\gradlew :core:data:jvmTest --tests '*DesarrolloDelPaciente*'`, incluidos: propio gana; pendiente contra bloque
    por día, id y consulta sin id; «no logrado» heredado que tapa un logrado; primer toque sobre heredado = `1`; edad `0`,
    `-2`, `30`; tramo del primer toque; sin bloque con marca.
  - Hecha (2026-12-29, sin commit): `core/data/.../pediatria/DesarrolloDelPaciente.kt` con `valoresDelPaciente(propios,
    bloque?, pendientesDeOtras, previosSinBloque, consulta)`, `ValorDeHito(valor, heredadoDe, sinFecha)`,
    `marcaVisible`, `leyenda`, `alTocar`, `edadGuardadaValida`, `tramoDe`, `tramoInicial`, `tramoVisible` (RF-13),
    `hayHitoCargado` y `omitirEnSoloLectura`. Orden de «más reciente» como `DesarrolloReglas.php`: por día; a igual día, sin
    id en la web gana y entre ids el mayor. `DesarrolloDelPacienteTest` (20): rojo (no compilaba) y después verde; 4
    mutaciones detectadas. `:core:data:jvmTest --rerun` 3971 en verde.

- [x] **T6. [App] Lectura en `HcPediatriaBackend` y consultas nuevas.** RF-16, RF-17, RF-18, RF-19, RF-21, RF-22
  - Edades desde `traerConsultas`; bloque desde `traerConsulta` con número de pedido; bajas de `desarrollo`; error del
    bloque; consultas nuevas en `HistoriaClinica.sq` (sin cambio de esquema).
  - Hecho cuando: `HcPediatriaDesarrolloLecturaTest` (jvmTest, servidor falso con respuestas inventadas: con bloque, sin
    bloque, bloque roto, baja de un hito, hito pendiente que no se borra, dos lecturas cruzadas) da verde y
    `:core:data:jvmTest` completo sigue verde.
  - Hecha (2026-12-29, sin commit): `HcPediatriaBackend` recibe `desarrollo: DesarrolloGuardado?` (lo pasa `DataModule`) e
    implementa `LecturaDeDesarrollo.errorDeDesarrollo` (en memoria). `traerConsultas` guarda las edades; `traerConsulta`
    toma el número de pedido antes del GET, guarda la edad de la consulta y el bloque; bloque roto → error, no toca lo
    guardado ni da de baja; sin bloque → como hoy (ni bajas). Bajas de `desarrollo` (hitos y observación) solo con el
    bloque leído bien y nunca sobre lo pendiente (filtro en Kotlin y `AND dirty = 0` en el SQL). `DesarrolloGuardado.tramoWebDe`
    (el tramo de la consulta por su id remoto). `HistoriaClinica.sq` sin cambio de esquema: `pendientesDeSeccionDePaciente`
    (del más nuevo al más viejo: día, sin id de la web primero, id mayor), `ultimosValoresDeSeccionConFecha`,
    `camposDeSeccionDeConsulta` y `borrarSeccionValorSinPendiente`. `HcPediatriaDesarrolloLecturaTest` (9): rojo y después
    verde; mutaciones detectadas. `:core:data:jvmTest --rerun` 3980 y `:especialidades:pediatria:jvmTest` 5 en verde;
    compilan wasmJs y Android (dev).

- [x] **T7. [App] Repositorio y `ConsultaViewModel`.** RF-2, RF-4, RF-9, RF-10, RF-11, RF-20, RF-21, RF-23
  - `observarDesarrolloDelPaciente`, `guardarTramoPrimerToque`, `desarrolloDelPaciente` y `tocarHito`.
  - Hecho cuando: `HcRepositoryDesarrolloTest` (jvmTest, base en memoria: con y sin registro guardado, pendientes de
    otra consulta, primer toque) da verde; compila `:features:hc:compileKotlinJvm`.
  - Hecha (2026-12-29, sin commit): regla pura `pediatria/DesarrolloDeLaConsulta.kt` (`EntradaDesarrollo`,
    `armarDesarrolloDeLaConsulta`: valores con o sin bloque, `tramoWeb` del bloque por el id remoto, primer toque, edad
    guardada de la consulta o por nacimiento, observación, error; `esPrimerHito`). `HcRepository` (recibe
    `desarrollo`): `observarEntradaDesarrollo` (registro de la ficha solo si la HC implementa `LecturaDeDesarrollo`, para no
    mezclar con la ficha de la HC general; pendientes del más nuevo al más viejo; previos con fecha),
    `guardarTramoPrimerToque` y `errorDeDesarrollo`. `ConsultaViewModel`: `desarrolloDelPaciente(seccion, tramos)` (lo propio
    sale de los valores en memoria, así el toque se ve al instante) y `tocarHito(seccion, clave, actual, tramoAVista)` con
    `alTocar` y `setValor` (autoguardado y envío diferido; nunca la API). Reusa `refrescoAntecedentes` para volver a leer el
    error después de cada lectura. Tests: `DesarrolloDeLaConsultaTest` (6) y `HcRepositoryDesarrolloTest` (5), rojo y
    después verde. `:core:data:jvmTest --rerun` 3991 y `:especialidades:pediatria:jvmTest` 5 en verde; compilan
    `:features:hc`, wasmJs y Android (dev).

- [x] **T8. [App] Pantalla `DesarrolloMadurativoSeccion`.** RF-6, RF-7, RF-8, RF-13, RF-14, RF-15, RF-22
  - Marca y leyenda, tabla completa en solo lectura, tramo inicial que no mueve una elección a mano, aviso de error.
  - Hecho cuando: compilan `:especialidades:pediatria:compileKotlinJvm` y `:composeApp:compileKotlinWasmJs -Pentorno=dev`,
    `:especialidades:pediatria:jvmTest` verde y la lista M queda lista.
  - Hecha (2026-12-29, sin commit): `especialidades/pediatria/TablaDesarrollo.kt` (pura: `celdasDelTramo` con todos los
    hitos del tramo, tildado, atenuado y leyenda solo en logrados heredados; `filasDeLaTabla`) y
    `DesarrolloMadurativoSeccion` reescrita con `desarrolloDelPaciente(s.id, HitosDesarrollo.tramos)` y `tocarHito`: tramo
    `tramoVisible(elegido, tramoInicial)` (el elegido con los chips manda, RF-13), tabla completa en solo lectura con las
    casillas deshabilitadas, se omite con `omitirEnSoloLectura`, aviso de error de lectura arriba; la observación sigue
    igual. Solo desplazamiento horizontal dentro de la tabla (la barra web sigue midiendo la consulta). `TablaDesarrolloTest`
    (6): rojo y después verde. `:core:data` 3991 (un `OdontologiaEnvioTest` inestable falló una vez; solo 45/45 y la suite de
    nuevo en verde), `:core:ui` 18, `:especialidades:pediatria` 11; compilan `:features:hc`, wasmJs, Android e iOS (dev).

- [x] **T9. [App] Regresión, prueba manual y cierre.** RF-23, RF-24
  - Correr `:core:data:jvmTest`, `:especialidades:pediatria:jvmTest`, `:especialidades:clinica:jvmTest`, `:core:ui:jvmTest`;
    actualizar `docs/hc-pediatria-estado-y-plan.md` y `MEMORY.md`.
  - Hecho cuando: todo verde y documentación al día; la prueba manual M queda para el usuario.
  - Hecha (2026-12-29, sin commit): `core:data` 3991, `core:crecimiento` 6, `core:ui` 18, `especialidades:clinica` 39,
    `especialidades:pediatria` 11, `especialidades:odontologia` 247 (todo `--rerun`, en verde); Unit de la API de pediatría
    106 en verde; compilan web (dev y release), Android e iOS. E2E opcional `HcPediatriaE2ETest.elDesarrolloDelPacienteLlegaComoEnLaWeb`
    (guardia `salud360.test.hc.pediatria.t012=1` y URL local) verde contra la copia local apuntada a `hc_pediatrica_t011`;
    descartable limpia (solo el catálogo) y `hc_pediatrica` con `CHECKSUM` de 55 tablas y `conteos.sql` iguales. Docs:
    `docs/hc-pediatria-estado-y-plan.md`. **Falta:** la prueba manual M1–M9 y la validación del reviewer.

## Correcciones de la validación (2026-12-29)

- [x] **C1.** Un logrado heredado con una fecha que no se entiende (`sinFecha`) se ve atenuado y sin leyenda: `marcaVisible`
  cubre todo logrado heredado y la leyenda sale de `leyendaDe` (solo con fecha); `celdasDelTramo` usa las dos.
- [x] **C2.** Al cerrar sesión, `cerrarSesionDeDatos` (en `DataModule`) borra los bloques del desarrollo con `try/finally`
  aunque falle lo de enfermedades; la falla sigue hacia quien cierra la sesión (`CerrarSesionDeDatosTest`, 2).
- [x] **C3.** El KDoc de `valoresPrevios` volvió a su función en `ConsultaViewModel`.
- Tests primero (rojo y después verde): `DesarrolloDelPacienteTest` y `TablaDesarrolloTest` ajustados, `CerrarSesionDeDatosTest`
  nuevo. `:core:data:jvmTest --rerun` 3994 y `:especialidades:pediatria:jvmTest` 11 en verde; compilan wasmJs y Android (dev).

## Prueba manual (contra la copia local, `devWeb`)
- M1. Paciente con hitos en varias consultas nunca abiertas en el dispositivo: la consulta nueva muestra los heredados
  atenuados con «de la consulta del dd/mm/aaaa».
- M2. Tocar un heredado: queda propio; tocar otra vez: «no logrado».
- M3. Consulta cerrada: tabla completa del tramo; abre en el tramo de su primer hito.
- M4. Consulta sin hitos: tramo por la edad guardada; paciente sin fecha de nacimiento.
- M5. Dar de baja un hito en la web: deja de verse al volver a leer.
- M6. Sin señal: se ve lo último leído; cerrar sesión y volver a entrar: el bloque se borró hasta la próxima lectura.
- M7. Elegir otro tramo con los chips antes de que termine la lectura: la tabla no vuelve sola al tramo inicial.
- M8. Con la API parada después de una lectura buena: al reabrir la consulta, aviso de error arriba y los valores de la
  lectura anterior (no «sin datos»).
- M9. En la web, con la sección desplegada y la consulta larga: la barra de desplazamiento llega al final y la tabla se
  desplaza en horizontal sin mover la página.

## Publicación (fuera de estas tareas; aprobación aparte)
1. Push de `salud360-desarrollo` a `main` del repo de pediatría (despliega por rsync); verificar `GET consultas/1` → `401`.
2. Después, push de la app a `main` de Salud 360 (publica la web).
