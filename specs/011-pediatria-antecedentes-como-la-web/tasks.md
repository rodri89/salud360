# Tareas — Spec 011: antecedentes de pediatría como en la web

Estado: borrador

**Una sola spec, dos tandas** (decisión del usuario, 2026-12-28): la **tanda 1, API de pediatría (T1 a T8)**, y la
**tanda 2, app (T9 a T16)**. **[API]** = repo de pediatría (`/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`,
rama `salud360-api`), solo en la copia local; se prueba con `vendor/bin/phpunit --testsuite Unit` (reglas puras) y
por HTTP contra la copia local o la base descartable con pacientes sintéticos, limpiando por id y comparando conteos y
`CHECKSUM TABLE` antes y después. **[App]** = este repo; tests de Gradle en verde. Una tarea por vez, tests primero.
No tocar el arreglo sin commitear de la barra de desplazamiento. Producción: nunca en estas tareas.

Orden: T1 → T2 → T3 → T4 → T5 → T6 → T7 → T8 (API); T9 (precondición: número de migración confirmado) → T10 → T11 →
T12 → T13 → T14 → T15 → T16. T11 y T12 necesitan el contrato de T4, T5 y T7 (con servidor falso no necesitan la API
corriendo); T15 (E2E) necesita T1 a T7 en la copia local.

## Tanda 1 — API de pediatría

- [x] **T1. [API] Verificaciones y entorno de prueba.** RF-8, RF-29
  - Hecho el 2026-12-28 (sin commit; detalle en `md/SALUD360_011_VERIFICACIONES.md` del repo de pediatría). Todas las
    tablas son InnoDB. **Desvío del plan §1.8:** en la copia local las columnas de texto de los antecedentes y de
    internaciones son `text` (65535 bytes, `utf8mb4`), no `varchar(191)`; `CHARACTER_MAXIMUM_LENGTH` da 65535 en bytes y
    no sirve como tope en caracteres (el seguro es 16383). `sql_mode` estricto: lo que no entra da error. Falta que el
    usuario corra la consulta de solo lectura en producción (§2 de esa nota) antes de fijar los `topes` en T2/T4.
    Base descartable: `database/salud360_t011/` (`armar.sh`, `cargar.sql` con ids 900000–900999, `limpiar.sql`,
    `conteos.sql`); cargada y limpiada con conteos y checksum iguales (0). phpunit Unit verde con
    `php vendor/phpunit/phpunit/phpunit --testsuite Unit` (`vendor/bin/phpunit` no es ejecutable).
  - Confirmar en la copia local, por `information_schema`: motor de `antecedentes_personales`, `antecedentes_familiares`
    e `internaciones` (InnoDB o MyISAM) y largo de las columnas de §1.8 del plan; dejar escrita la consulta de solo
    lectura para que el usuario la corra en producción. Crear la base descartable `hc_pediatrica_t011` con el esquema
    sin datos y un script de carga de pacientes, consultas e ítems sintéticos (documentos libres). Comprobar que
    `vendor/bin/phpunit --testsuite Unit` corre.
  - Hecho cuando: los resultados quedan anotados en `md/` del repo de pediatría, la base descartable se carga y se
    limpia con conteos iguales, y phpunit Unit da verde con el test de ejemplo.

- [x] **T2. [API] Reglas puras del formato nuevo y de la ficha.** RF-2, RF-3, RF-4, RF-5, RF-10, RF-11, RF-12, RF-14, RF-15
  - Hecho el 2026-12-28 (sin commit): `app/Services/Salud360/AntecedentesReglas.php` (`validar`, `traducir`,
    `filaDePartida`, `aplicar`, `modoFamiliares`, `topeEnCaracteres`, `claveDeTope`) y
    `tests/Unit/AntecedentesReglasTest.php` (24 tests; rojo con la clase ausente, verde: `OK (24 tests, 87 assertions)`).
    Producción (consulta del usuario): MariaDB 12.3.4, sin modo estricto, mismas columnas `text`: tope 16383 (bytes / 4)
    y validación de largo obligatoria (plan §1.8 corregida). PHP 7.1 no está instalado acá: lint con 7.3.
  - `AntecedentesReglas` (sin base de datos): validar el cuerpo de §1.1, traducir cada campo a columnas (tres estados,
    `sin_cargar` = 2, vaciado explícito, `no`/`sin_cargar` vacía el detalle), mezclar con la ficha de partida (copia de
    la vigente sin pisar lo no tocado), armar `no_guardados` (clave desconocida, texto sobre el tope).
  - Hecho cuando: `tests/Unit/AntecedentesReglasTest.php` (escrito primero, en rojo) da verde con phpunit Unit.

- [x] **T3. [API] Reglas puras de numeración y de los scripts.** RF-16, RF-29, RF-38
  - Hecho el 2026-12-28 (sin commit): en `AntecedentesReglas`, `cantidadQueCuentaLaWeb`, `numeroNuevo`,
    `planRenumeracion`, `reversionRenumeracion`, `esFichaParcial`, `completarDesdeAnterior`, `planFamiliaresParciales`,
    `reversionFamiliaresParciales` y `literalSql`. Tests `AntecedentesNumeracionTest` (14) y `FamiliaresParcialesTest`
    (14): rojo con 28 errores por métodos inexistentes; verde la suite Unit entera, `OK (52 tests, 152 assertions)`.
    Criterios fijados (ítems de consultas abiertas fuera del script, internaciones solo en pacientes que se reparan,
    encadenado de parciales): `md/SALUD360_011_VERIFICACIONES.md` §4.
  - En `AntecedentesReglas`: número de ítem nuevo como la web; plan de renumeración de un paciente (0, repetidos,
    huecos; conserva los válidos; orden por id) y de `internaciones = 1`; detección de ficha de familiares parcial
    (casilla en 2, creada antes de la fecha) y qué se completa desde la anterior.
  - Hecho cuando: `tests/Unit/AntecedentesNumeracionTest.php` y `FamiliaresParcialesTest.php` (en rojo primero) dan
    verde.

- [x] **T4. [API] `PUT consultas/{id}/antecedentes` (escritura nueva).** RF-5, RF-7, RF-10, RF-11, RF-13, RF-14, RF-15, RF-27, RF-29, RF-31, RF-32, RF-42
  - Hecho el 2026-12-28 (sin commit): `AntecedentesService`, `ConsultaController::guardarAntecedentes`, ruta,
    `ColumnasLegacy::topes` y `numeroNuevo($items, $excluirId)` (test nuevo; suite Unit `OK (53 tests, 156 assertions)`).
    HTTP contra `hc_pediatrica_t011` con `probar_t4.php`: 503 sin marca y 21 casos en verde; concurrencia real con
    `concurrencia_t4.php` (5 rondas, un solo ítem). Base real: 55 checksums y conteos iguales. Desvíos: cuerpo crudo
    (Laravel convertía `""` en `null` y recortaba la nota), `503 antecedentes_ocupados` si no se obtiene el bloqueo en
    10 s, `ColumnasLegacy::topes` adelantado de T5. Detalle en `md/SALUD360_011_VERIFICACIONES.md` §5.
  - `AntecedentesService` con transacción y `GET_LOCK` por paciente; ítem de la consulta (crear con número / actualizar
    / numerar si estaba en 0); ficha de familiares (copia de la vigente / actualizar / `vigente: false`); ruta y método
    en `ConsultaController`; `503 antecedentes_no_disponibles` sin `VersionAntecedentes` (que todavía no existe: para
    probar se usa un archivo temporal solo en la base descartable o se prueba primero el 503).
  - Hecho cuando: por HTTP contra la copia local con un paciente sintético pasan: alta de ítem con número = cuenta de
    la web + 1, reenvío sin duplicar, ítem en 0 numerado, ficha copiada sin pisar, ficha propia no vigente, vaciado
    explícito, `no_guardados`, escritura en una consulta propia ya cerrada (caso de RF-46 con el servidor viejo),
    403/404/422; la base queda igual a la foto inicial salvo lo limpiado por id.

- [x] **T5. [API] Lectura: bloque `antecedentes` en `GET consultas/{id}`.** RF-6, RF-8, RF-9, RF-17, RF-22, RF-35
  - Hecho el 2026-12-28 (sin commit): `AntecedentesService::leer`, `itemsALeer`/`camposDeFila`/`topesDeLectura`
    (`AntecedentesLecturaTest`, rojo con 8 errores y verde: suite Unit `OK (61 tests, 188 assertions)`),
    `RegistrosService::leer(..., $conItem)` y `show`. HTTP con `probar_t5.php`: sin marca 9/9 (respuestas idénticas byte a
    byte a las de antes), con marca 19/19; T4 sigue 21/21. Base real igual. Desvío: `item_id` sale solo con la marca (el
    plan lo daba siempre). Detalle en `md/SALUD360_011_VERIFICACIONES.md` §6.
  - Lista de ítems (mismo conjunto que la web, orden número e id, `de_esta_consulta`), ficha vigente y propia con nota,
    `topes` desde `information_schema` (`ColumnasLegacy` devuelve el largo), `item_id` en las internaciones de
    `registros`. Las secciones viejas siguen saliendo.
  - Hecho cuando: por HTTP, con datos sintéticos de varios ítems (uno en 0, uno de una consulta borrada, el de una
    consulta abierta) y dos fichas de familiares, la respuesta trae exactamente el conjunto y el orden esperados.

- [x] **T6. [API] Compatibilidad con la app instalada hoy e internaciones.** RF-5, RF-6, RF-36, RF-37, RF-39
  - Hecho el 2026-12-28 (sin commit): `convertirFormatoViejo`, `filtrarPorTope`, `numeroDeInternacion`,
    `itemSirveParaInternacion`, `textosQueNoEntran` (`FormatoViejoYInternacionesTest`, rojo y verde: suite Unit
    `OK (74 tests, 216 assertions)`); `SeccionesService` escribe los antecedentes viejos con `AntecedentesService`
    (`escribirColumnas`) y lee la nota de familiares; `RegistrosService` cuelga las internaciones del ítem (`item_id`,
    número dentro del ítem, marca, nunca ítems en 0). HTTP: `probar_t6.php` 16/16; regresión T4 21/21 y T5 19/19 + 9/9.
    Base real igual. Desvíos: la enfermedad actual vacía ya no se borra con el formato viejo; internaciones con un texto
    sobre el tope no se guardan; `no_guardados` y `503 antecedentes_ocupados` también en secciones y registros;
    `limpiar.sh` nuevo. Detalle en `md/SALUD360_011_VERIFICACIONES.md` §7.
  - Formato viejo: nota en `"1|texto"` (solo si no está vacía), `"1|"` no borra detalle, alta delegada en
    `AntecedentesService`. `RegistrosService`: `item_id`, número dentro del ítem, `internaciones = 1`, compatibilidad
    sin `item_id` (ítem de la consulta o uno numerado, nunca 0). Mapear la casilla `internaciones`.
  - Hecho cuando: por HTTP, un cuerpo viejo grabado con la forma exacta que manda hoy la app no borra detalles y escribe
    la nota; una internación con `item_id` cuelga del ítem, se numera dentro y lo marca «Sí»; una sin `item_id` no crea
    ítems en 0.

- [x] **T7. [API] Marca de versión y documentación del contrato.** RF-55, RF-56
  - Hecho el 2026-12-28 (sin commit): `VersionAntecedentes.php` en el repo (`disponible()`/`faltantes()`, mira
    servicios, controlador y ruta; `VersionAntecedentesTest`, rojo con 4 errores y verde: suite Unit
    `OK (78 tests, 228 assertions)`); `version_antecedentes` en `show`, `guardarSecciones` y el endpoint nuevo;
    contrato, compatibilidad, orden por FTP con la lista de archivos de T1–T8 y verificación de solo lectura en
    `md/API_SALUD360_PEDIATRIA.md`. HTTP `probar_t7.php`: con marca 3/3, sin marca 3/3 (503), marca sin ruta 3/3 (404);
    regresión T4, T5 y T6 en verde con y sin marca. Base real igual. La copia local queda «actualizada» (la app
    instalada ignora las claves nuevas). Detalle en `md/SALUD360_011_VERIFICACIONES.md` §8.
  - `VersionAntecedentes.php` con `disponible()`; `version_antecedentes` en `show`, `guardarSecciones` y el endpoint
    nuevo solo si existe; documentar en `md/API_SALUD360_PEDIATRIA.md` el contrato (§1.1, §1.3), la compatibilidad y el
    orden de subida por FTP (§1.4).
  - Hecho cuando: por HTTP, sin el archivo la lectura no trae marca ni bloque y el endpoint da 503 sin escribir; con el
    archivo, las tres respuestas traen `version_antecedentes: 2`; phpunit Unit sigue verde.

- [x] **T8. [API] Scripts de reparación documentados.** RF-16, RF-38
  - Hecho el 2026-12-28 (sin commit): `app/Console/Commands/RepararNumeracionAntecedentes.php` y
    `CompletarFamiliaresParciales.php` (reglas de T3, `AntecedentesService::enBloqueo`), datos `cargar_t8.sql`, prueba
    `probar_t8.php` 9/9 contra `hc_pediatrica_t011` (simulación sin escribir, aplicación esperada, segunda corrida sin
    cambios, reversión impresa → CHECKSUM inicial, bloqueo tomado → salteado). Sin reglas nuevas (suite Unit
    `OK (78 tests, 228 assertions)`). Base real igual. Procedimiento de producción y lista final de la subida en
    `md/API_SALUD360_PEDIATRIA.md`. **Fin de la tanda 1 (API).**
  - Comandos `salud360:reparar-numeracion-antecedentes` y `salud360:completar-familiares-parciales` (simulan por
    defecto, `--aplicar`, imprimen la reversión, mismo bloqueo por paciente) y su documentación (qué tocan, cómo se
    corren, cómo se verifican, cómo se vuelven atrás, fuera de horario o con aviso, producción por SSH y solo con
    aprobación). Sin versión SQL.
  - Hecho cuando: en la base descartable con casos sintéticos (0, repetidos, huecos, internaciones sin marca, fichas
    parciales y una «sin cargar» posterior a la fecha) la simulación lista lo esperado, la aplicación lo deja bien, la
    reversión impresa vuelve a la foto inicial (`CHECKSUM` igual) y una segunda corrida no cambia nada.

## Tanda 2 — App

- [x] **T9. [App] Migración `12.sqm` y consultas.** RF-44
  - Hecho el 2026-12-29 (sin commit): `12.sqm` (tablas `ficha_antecedente` y `aviso_para_copiar` y copia de las notas de
    familiares de pediatría con texto a avisos), `FichasAntecedentes.sq`, modelo `FichaAntecedente`/`CampoFicha`/
    `AvisoParaCopiar` (core/model) y mapeos. `MigracionFichasAntecedentesTest` (7; rojo sin la migración, verde) y los 8
    tests que simulan bases viejas con el `DROP` de las tablas nuevas y la versión 13: `:core:data:jvmTest` 3535 en verde;
    compilan wasmJs y Android. **Sin `11.sqm` acá:** SQLDelight 2.3.2 genera una migración por archivo (versión = mayor
    número + 1) y no exige números seguidos; el código generado tiene la 10 y la 12 y la versión 13. Al mergear la 010 corren
    11 y 12 en orden. Ver los avisos de «Publicación» sobre dispositivos de prueba y conflictos.
  - Precondición: el usuario confirma `12.sqm` libre en todas las ramas (`git branch -a`, `git ls-tree`). La 010 no
    hace falta para implementar: solo para publicar (ver «Publicación»). Tablas
    `ficha_antecedente` y `aviso_para_copiar` (plan §2.1), candidatos de notas no llegadas, `FichasAntecedentes.sq`,
    mapeos al modelo; los tests que simulan bases viejas suman el `DROP` de las tablas nuevas.
  - Hecho cuando: `MigracionFichasAntecedentesTest` (v12 simulada → v13, con notas de pediatría y de otra HC) y todo
    `.\gradlew :core:data:jvmTest` dan verde; compila `:composeApp:compileKotlinWasmJs -Pentorno=dev`.

- [x] **T10. [App] Reglas puras de ítems, fichas y vistas.** RF-1, RF-2, RF-3, RF-4, RF-8, RF-12, RF-18, RF-19, RF-21, RF-23, RF-25, RF-26, RF-27, RF-28, RF-33, RF-34
  - Hecho el 2026-12-29 (sin commit): `core/data/.../pediatria/AntecedentesPediatria.kt` (`EstadoCasilla`, `CamposPediatria`,
    `aplicarEstado`/`aplicarDetalle`/`aplicarTexto`, `ordenar`/`ordenTodos`, `itemInicial`, `posicion`, `etiquetaDeItem`,
    `numeroProvisorio`, `muestraNuevoItem`, `nuevoItem`, `puedeEditarItem`, `estaVacio`, `descartarItemVacio`,
    `fichaFamiliaresAMostrar`/`familiaresSoloLectura`, `claveDeTope`, `topeDe`, `caracteres`, `quedanCaracteres`,
    `aceptarTexto`). `AntecedentesPediatriaTest` 28 (rojo sin compilar, verde); `:core:data:jvmTest` 3563 en verde.
    Claves, estados, orden y topes iguales al contrato de `md/API_SALUD360_PEDIATRIA.md`.
  - `core/data/.../pediatria/AntecedentesPediatria.kt`: tres estados y cambios, orden, ítem inicial, posición,
    «Nuevo ítem», editable, número provisorio, ficha a mostrar y solo lectura de familiares, descarte del ítem vacío,
    topes con aviso desde el 80 %.
  - Hecho cuando: `AntecedentesPediatriaTest` (commonTest, en rojo primero) da verde con
    `.\gradlew :core:data:jvmTest --tests '*AntecedentesPediatria*'`.

- [x] **T11. [App] Reglas puras de envío, reemplazo, transición y versión.** RF-5, RF-7, RF-44, RF-48, RF-49, RF-50, RF-51, RF-52, RF-53, RF-54, RF-55, RF-57, RF-58, RF-59
  - Hecho el 2026-12-29 (sin commit): `pediatria/EnvioAntecedentesPediatria.kt` (`cuerpoAEnviar`, `reemplazoAlLeer`,
    `transicionPendientesViejos`, `avisosAMostrar`) y `pediatria/VersionDelServidorPediatria.kt` (`VersionServidor`,
    `versionDesdeRespuesta`, `claveDeVersion`, `versionDesdeTexto`, `hayQueAveriguar`, `sePuedeCargar`, `decisionDeEnvio`).
    `EnvioAntecedentesPediatriaTest` 15 y `VersionDelServidorPediatriaTest` 8 (rojo sin compilar, verde);
    `:core:data:jvmTest` 3586 en verde a la primera. «Pendiente» en el dispositivo = ficha con `tocados`. RF-54 no lleva
    regla propia (es del envío de internaciones, T13).
  - Cuerpo del formato nuevo solo con lo tocado; `reemplazoAlLeer` por ficha de pediatría; transición de pendientes de
    la versión anterior («no» → «sin cargar», detalle al aviso, esperar «Nuevo ítem», aviso si la consulta ya no se
    envía); notas no llegadas a mostrar; versión del servidor y cuándo averiguarla.
  - Hecho cuando: `EnvioAntecedentesPediatriaTest` y `VersionDelServidorPediatriaTest` (en rojo primero) dan verde.

- [x] **T12. [App] Lectura en `HcPediatriaBackend`.** RF-9, RF-13, RF-17, RF-22, RF-35, RF-43, RF-48, RF-49, RF-50, RF-55, RF-56, RF-59
  - Hecho el 2026-12-29 (sin commit): DTOs `HcAntecedentesDtos.kt` (+ `item_id` en `HcRegistroRemoto`); `traerConsulta` anota
    la versión (también `enviarSecciones`), con la marca aplica el bloque con `reemplazoAlLeer` y la transición de lo pendiente
    viejo, sin la marca guarda lo de esa consulta aparte (`ROL_LEIDA_SERVIDOR_VIEJO`) sin tocar la copia ni `antecedente`;
    ya no vuelca `antecedentes_*` en `antecedente`; internaciones con `_item`/`_item_remoto`; versión y topes en
    `AlmacenDeTexto` (`HcApiClient.servidor`); error del bloque en `errorDeAntecedentes`. Reglas nuevas
    `camposDesdeFormatoViejo` y `etiquetaDeCampo`. `HcPediatriaAntecedentesLecturaTest` 12 y `AntecedentesPediatriaTest` 30;
    `:core:data:jvmTest` 3600 y `:especialidades:pediatria:jvmTest` en verde; compilan wasmJs y Android.
  - DTOs; `traerConsulta` con y sin marca; aplica el bloque a `ficha_antecedente`; internaciones con `_item`; error del
    bloque como error de sección; deja de volcar `antecedentes_*` de pediatría en `antecedente` con el servidor
    actualizado; guarda la versión en `AlmacenDeTexto`.
  - Hecho cuando: `HcPediatriaAntecedentesLecturaTest` (jvmTest, servidor falso en 127.0.0.1 con respuestas
    inventadas: con marca, sin marca, bloque roto, ítem sucio local, ítem vacío local) da verde y `:core:data:jvmTest`
    completo sigue verde.

- [x] **T13. [App] Envío en `HcApiSync` y `HcPediatriaBackend`.** RF-5, RF-29, RF-30, RF-37, RF-42, RF-45, RF-46, RF-47, RF-51, RF-52, RF-53, RF-56, RF-57, RF-58
  - Hecho el 2026-12-29 (sin commit): interfaz `EnvioDeFichasAntecedentes` (la implementa `HcPediatriaBackend`; las demás HC
    siguen con el envío de siempre); `drenar`: secciones (sin antecedentes viejos) → versión (averiguada si hace falta;
    la respuesta de secciones también la dice) → transición local de lo viejo → `PUT consultas/{id}/antecedentes` →
    registros (internaciones con `item_id`, solo con el servidor actualizado, rechazadas siguen pendientes) → adjuntos →
    examen → estado (el cierre espera con actualizado/desconocida y sale con viejo). Confirmación con
    `tocadosDespuesDeConfirmar` (regla nueva); `vigente: false` deja la propia con origen web (aviso de RF-12); 404 sin código
    y `503 antecedentes_no_disponibles` → servidor viejo; los 503 se reintentan. `HcApiSync.avisosDeAntecedentes`.
    Transición con `medicoDeLaSesion`. `HcPediatriaAntecedentesEnvioTest` 14, reglas 18; `:core:data:jvmTest` 3617 y
    `:especialidades:pediatria:jvmTest` en verde; compilan wasmJs y Android.
  - Orden nuevo de `drenar` (antecedentes de esa consulta antes de registros y del estado); `enviarAntecedentes`;
    número definitivo; `no_guardados` sucios con aviso; `item_id` en internaciones; averiguar versión antes de mandar;
    servidor actualizado → el estado espera a los antecedentes; servidor viejo → antecedentes pendientes con aviso y el
    estado sale igual (RF-46, D18); transición de pendientes viejos; conteo de pendientes.
  - Hecho cuando: `HcPediatriaAntecedentesEnvioTest` (jvmTest, servidor falso: alta con número, número distinto del
    provisorio, `no_guardados`, 404/503 de servidor viejo, versión desconocida, cierre con antecedentes pendientes con
    servidor actualizado —el cierre no sale— y con servidor viejo —el cierre sale y los antecedentes siguen
    pendientes—, internación con ítem, pendientes viejos) da verde y `:core:data:jvmTest` completo sigue verde.

- [x] **T14. [App] Repositorio y `ConsultaViewModel`.** RF-20, RF-26, RF-27, RF-28, RF-34, RF-41, RF-44, RF-45, RF-47, RF-53
  - `HcRepository`: observar fichas, `crearItem` idempotente, `guardarCampoFicha` (solo local, marca tocados),
    descartar ítems vacíos al cerrar, avisos para copiar y «Ya lo copié», nota de personales vieja; preferencia de vista
    en `AlmacenDeTexto`; `ConsultaViewModel` lo expone y avisa al envío diferido.
  - Hecho cuando: `HcRepositoryFichasAntecedentesTest` (jvmTest con base en memoria) da verde; compila
    `:features:hc:compileKotlinJvm`.

- [x] **T15. [App] Pantallas de pediatría.** RF-1, RF-6, RF-8, RF-12, RF-18, RF-19, RF-20, RF-24, RF-25, RF-26, RF-35, RF-36, RF-39, RF-40, RF-41, RF-43, RF-44, RF-47, RF-52, RF-56, RF-59, RF-60
  - `RenderSeccionSola` usa el `renderKey` de una sección de antecedentes si existe; `AntecedentesPersonalesPediatria`
    y `AntecedentesFamiliaresPediatria` en `especialidades/pediatria`, registrados en `pediatriaContribution`; se quita
    la subsección `internaciones` de personales.
  - Hecho cuando: compilan `:especialidades:pediatria:compileKotlinJvm`, `:features:hc:compileKotlinJvm` y
    `:composeApp:compileKotlinWasmJs -Pentorno=dev`; `:especialidades:pediatria:jvmTest` verde (el test de la definición
    comprueba los `renderKey` y que no está la subsección); la lista M de abajo queda lista para el usuario.

- [x] **T16. [App] Otras HC sin cambios, E2E opcional y cierre.** RF-60, RF-6, RF-10, RF-29, RF-37
  - `AntecedentesOtrasHcSinCambiosTest` (HC general con nota común y nota del perfil 4, y una HC declarativa: mismas
    casillas, notas y envío que antes); ampliar `HcPediatriaE2ETest` (se saltea sin propiedades) con ítem, ficha con
    nota e internación contra la copia local; actualizar `docs/hc-pediatria-estado-y-plan.md` y `MEMORY.md`.
  - Hecho cuando: `:core:data:jvmTest`, `:especialidades:clinica:jvmTest`, `:especialidades:pediatria:jvmTest` y
    `:core:ui:jvmTest` en verde; el E2E corre verde contra la copia local con `--rerun` y las propiedades, y la base
    queda limpia (conteos iguales); docs actualizados.
  - Hecha (2026-12-29): `AntecedentesOtrasHcSinCambiosTest` (core:data, 2: HC general con casillas, nota común y nota del perfil 4;
    HC declarativa con API que manda `antecedentes_<categoria>` como siempre) y `AntecedentesSinPantallaPropiaTest` (clinica, 1:
    ninguna sección de antecedentes de la HC general tiene `renderKey`). `HcPediatriaE2ETest.losAntecedentesLleganComoEnLaWeb`
    corrió verde (3,4 s) contra la copia local apuntada a `hc_pediatrica_t011` con los datos sintéticos (paciente 900002); el
    E2E viejo dejó de cargar antecedentes por secciones. Descartable vacía al final (55 tablas en 0 filas) y la base real
    `hc_pediatrica` con `CHECKSUM` de sus 55 tablas y conteos idénticos. Suites: `core:data` 3648, `core:crecimiento` 6, `core:ui`
    18, `especialidades:clinica` 39, `especialidades:pediatria` 5, Unit de la API 78, todo en verde; compilan web, Android e iOS.
    Docs: `docs/hc-pediatria-estado-y-plan.md`. **Falta:** la prueba manual M1–M10 y la validación del reviewer.

## Correcciones de la validación (vuelta 1, 2026-12-29)

- [x] **C1. Internaciones por consulta (bloqueante; RF-37, RF-52, RF-53, RF-54).** Regla pura `pediatria/InternacionesPediatria.kt`:
  una internación sale solo con la consulta de su ítem y cuando el ítem ya tiene id en la web (siempre con `item_id`); las ya
  enviadas van como actualización (RF-54); las de la versión anterior sin ítem esperan el «Nuevo ítem» de una consulta que se
  envía (cuentan para el aviso de RF-52) y se cuelgan de él, o van al aviso para copiar si ninguna se envía (RF-53). `HcApiSync`
  elige con esa regla y programa cada internación con la consulta de su ítem. La API no cambió.
- [x] **C2. Unión de pacientes (RF-44, RF-48, RF-59).** `pasarRegistro` pasa `ficha_antecedente` y `aviso_para_copiar` al que queda y
  deja una sola copia de la misma ficha de la web (gana la pendiente); cuentan en `datosDeHcSucios` (fichas pendientes) y en
  `absorbidosConRestos` (fichas y avisos). Sin migración (solo consultas).
- [x] **C3. Cierre (RF-46).** Espera solo lo de esa consulta: su ítem, su ficha y las internaciones de su ítem.
- [x] **C4. «Nuevo ítem»** despierta al envío diferido (`marcarSucia`) cuando crea el ítem.
- [x] **C5. Ítem vacío (RF-34).** También se descarta al leer si su consulta ya no se envía desde la sesión (cerrada, anulada o de
  otro médico); el aviso «Tocá “Nuevo ítem”» sale solo en una consulta que se envía.
- [x] **C6.** Sin el nombre de la base de producción en `plan.md` y en `md/SALUD360_011_VERIFICACIONES.md` de pediatría.
- Tests: `InternacionesPediatriaTest` (9), +5 en `HcPediatriaAntecedentesEnvioTest` (incluye dos consultas con la internación en el
  ítem nuevo de la segunda drenando primero la otra), `UnionFichasAntecedentesTest` (3), +1 en `HcPediatriaAntecedentesLecturaTest`,
  +1 en `AntecedentesPediatriaVistaTest` y el conteo de RF-52 en `HcRepositoryFichasAntecedentesTest`. `core:data` 3666 y
  `especialidades:pediatria` 5 en verde; compilan web y Android.

## Correcciones de la validación (vuelta 2, 2026-12-29)

- [x] **C7. Internación vieja colgada de un ítem (RF-52, RF-39).** Al colgarla, la transición pone el ítem en «Internaciones: Sí»
  y tocado (como la pantalla): deja de estar vacío, no se descarta al cerrar, se envía, obtiene su id y la internación sale
  con ese `item_id` (ampliado `la_internacion_vieja_sin_item_espera_al_nuevo_item_y_se_cuelga_de_el`).
- [x] **C8. Unión con dos copias pendientes de la misma ficha.** Se juntan los tocados campo por campo; en el mismo campo gana la del
  paciente que queda (`UnionFichasAntecedentesTest`, +1).
- [x] **C9. «Otras internaciones».** La internación vieja que pasó al aviso para copiar queda marcada (`_no_enviada`, campo interno que
  no viaja) y se ve con «No se envió a la web» (+1 en `InternacionesPediatriaTest` y aserción en el test del aviso).
- `core:data` 3668 y `especialidades:pediatria` 5 en verde; compilan web y Android.

## Prueba manual del usuario (contra la copia local, `devWeb`)
- M1. Paciente con varios ítems: «Uno por vez» abre en el último con «N/total»; «Todos» del más nuevo al más viejo;
  la vista se recuerda.
- M2. Consulta pasada: abre en el ítem de esa consulta, todo para leer.
- M3. Consulta nueva: «Nuevo ítem» una sola vez, casillas «sin cargar», cargar, ver el número definitivo y el ítem en
  la web con «<»/«>».
- M4. Internación en el ítem nuevo: aparece en la web en ese ítem con «Internaciones: Sí».
- M5. Familiares: cambiar una casilla en una consulta nueva y ver en la web la ficha completa con la nota.
- M6. Nota de familiares: escribir, vaciar a propósito, tope al pegar texto largo.
- M7. Sin señal: crear ítem y cargar; al volver, se envía antes del cierre.
- M8. Quitar `VersionAntecedentes.php` en la copia local: aviso de servidor viejo y solo lectura; cerrar una consulta
  con antecedentes pendientes: el cierre llega a la web y los antecedentes quedan pendientes con aviso; volver a
  poner el archivo y ver que se envían.
- M9. Nota vieja no llegada: aviso con «Copiar» y «Ya lo copié».
- M10. HC general y otra HC: antecedentes iguales que antes.

## Publicación (fuera de estas tareas; aprobación aparte)
- Precondición de la **publicación** (no de la implementación): la spec 010 (con su `11.sqm`) ya está en `main`, o
  `main` se mergeó en esta rama, y los tests siguen verdes después del merge.
- Producción de pediatría primero (plan §1.4 y §4: FTP en orden, la marca al final; scripts por SSH, simular,
  revisar y aplicar con aprobación) y recién después el push de la app a `main`.
- Al mergear la 010 (T9, 2026-12-29):
  - la versión sigue en 13 (mayor número 12 + 1); una base v11 corre 11 y 12, una v12 (con la 010) solo la 12;
  - conflictos esperables en los tests que simulan bases viejas (`Migracion*Test`, `ConfigHcRepositoryTest`,
    `CopiaEnfermedadesTest`, `HcApiSyncBaseMigradaTest`, `AdjuntosPropiosTest`, `LimpiezaCatalogo007Test`): queda la
    versión 13 y van **los dos** arreglos de la simulación (quitar las columnas de `consultorio` de la 010 y el `DROP` de
    las tablas de la 12);
  - **dispositivos y navegadores de prueba** que corrieron esta rama antes del merge quedaron en v13 sin las columnas de
    la 010: con la versión igual no se migra nada y falla `consultorio`. Hay que borrar los datos de la app (o del sitio)
    en esos dispositivos. Nunca pasa en producción si esta rama se publica después de la 010.
