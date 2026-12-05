# Tareas — Spec 104: HC de odontología, escritura hacia la web

Estado: aprobadas (2026-11-22). T23b y T23c (cambio del 2026-11-30, ficha del paciente nuevo) aprobadas el 2026-11-30, con
Q4 a Q6 resueltas (plan §8). Plan: [plan.md](plan.md).

30 tareas en seis etapas (T23d, T23e y T23f, cambios del 2026-12-01), ejecutadas **todo seguido** (Q3): E1 a E6 sin parada intermedia entre servidor y app.
Servidor: copia A (`/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`), rama `salud360-api`,
commits locales sin push; tests con `php vendor/phpunit/phpunit/phpunit --testsuite Unit`. App: rama `hc_odontologia`,
`./gradlew`. Nada en producción.

## E1 — Servidor: preparación y reglas

- [x] **T1. Sincronización, estado de migraciones y límites.** RF-26, RF-61 — hecha 2026-11-22 (ver memoria/odontologia.md, «Spec 104»); **la medición en producción queda aparte** (decisión del usuario: nada en producción en T1)
  - Hecho cuando: hay en `main` de A un commit local «sincronizar con producción» con el código de B (sin `.env`, `vendor`,
    `storage` ni `public/radiografias`) y `salud360-api` está rebasada encima con sus tests en verde (Q1); `migrate:status`
    anotado; medidos `upload_max_filesize`, `post_max_size`, `max_execution_time` y `memory_limit` en MAMP y en producción
    (la ruta de diagnóstico borrada); si no dejan 50 MB, se avisó al usuario para pedir el cambio al hosting (Q2).
- [x] **T2. Reglas de saldos y montos.** RF-23, RF-24, RF-24b, RF-63 — hecha 2026-11-22 (commit local `7a35f5f` en A)
  - Hecho cuando: `Salud360SaldosReglasTest` y `Salud360MontosReglasTest` (rojo y después verde) cubren fechas
    desordenadas, misma fecha, decimales, negativos de la web, baja intermedia y monto «sin tocar».
- [x] **T3. Registro de envíos.** RF-33 — hecha 2026-11-22 (commit local `59dc0a6` en A)
  - Hecho cuando: existe la migración `salud360_envios` (único `(user_id, clave)`) y se corrió sola con `--path` en la base
    local; `Salud360EnviosReglasTest` y `EnviosService` devuelven la misma respuesta ante una clave repetida; commit local.
- [x] **T4. Secciones habilitadas, perfil y versión.** RF-3, RF-5, RF-40 — hecha 2026-11-22 (commit local `e516bc9` en A)
  - Hecho cuando: `config/salud360.php` lee `SALUD360_SECCIONES_ESCRITURA`; `auth/perfil` informa `secciones_escritura`;
    `historia` suma `version` de alerta y odontograma; `Salud360EscrituraReglasTest` cubre secciones y versión; con
    licencia vencida o sección apagada se responde el código de la spec.

## E2 — Servidor: pedidos de escritura

- [x] **T5. Alta de consultas.** RF-10, RF-10b, RF-60 — hecha 2026-11-22 (commit local `519a8cf` en A)
  - Hecho cuando: `POST consultas` crea tipo 5, `activo` 1, `es_foto` 0, edad 0, con la clave; la misma clave no crea otra;
    `medico_infos` queda igual (CHECKSUM).
- [x] **T6. Alerta y odontograma.** RF-20, RF-21, RF-40 — hecha 2026-11-22 (commit local `7b75ead` en A)
  - Hecho cuando: `PUT alerta` y `PUT odontograma` escriben como B (consulta de referencia: la actual en la alerta, la de la
    creación en el odontograma), reemplazan el odontograma entero y responden `409 conflicto` con la versión actual si
    cambió desde la versión enviada; probado con curl.
- [x] **T7. Plan de tratamiento.** RF-22, RF-27, RF-41 — hecha 2026-11-22 (commit local `f280ae5` en A)
  - Hecho cuando: alta con la fecha enviada, cambio de un solo campo (fecha, completado o texto) y borrado físico; `404` si la
    fila no existe; probado con curl.
- [x] **T8. Trabajo realizado con saldos.** RF-23, RF-24, RF-24b, RF-25, RF-27, RF-41 — hecha 2026-11-22 (commit local `08e2d15` en A)
  - Hecho cuando: alta, edición de los cuatro campos (consulta de referencia a la actual) y borrado físico recalculan y
    guardan el saldo de todas las filas por fecha e id y lo devuelven; montos inválidos dan `422`; probado con curl
    (agregar con fecha anterior y comparar todos los saldos).
- [x] **T9. Radiografías.** RF-26, RF-27 — hecha 2026-11-22 (commit local `ec33545` en A)
  - Hecho cuando: `POST radiografias` (multipart) valida con el orden y los textos de B, guarda en `public/radiografias` como
    B y acepta ZIP/RAR hasta 50 MB (si el hosting lo deja); `DELETE` borra fila y archivo; probado con una JPG, un ZIP y un
    archivo inválido.
- [x] **T10. Documentación y prueba con limpieza.** RF-1 a RF-41, RF-60 — hecha 2026-11-22 (commit local `71d0e06` en A)
  - Hecho cuando: `md/API_SALUD360_ODONTOLOGIA.md` documenta la escritura; la corrida de curl de todos los pedidos (con la
    misma clave dos veces, conflicto, sección apagada y licencia vencida) se limpia por id y por clave y deja iguales
    conteos y `CHECKSUM TABLE` de las tablas del plan §6; commits locales.

## E3 — Web del navegador (B)

- [x] **T11. Saldos y Deudores por fecha e id en la web.** RF-63 — hecha 2026-11-22 (commit local `eb67a7f` en la rama `saldos-por-fecha` de A; probada con un script sobre los métodos, sin sesión en el navegador)
  - Hecho cuando: en la rama `saldos-por-fecha` de A (sobre el commit «sincronizar con producción»), `guardarPlanTratamientoPago`, `actualizarPlanTratamientoPago`,
    `eliminarPlanTratamientoPago` y `listarDeudores` usan la regla por fecha e id; un test Unit de la regla en verde; en el
    navegador contra la copia local, agregar con fecha anterior, editar y borrar dejan los mismos saldos que la API y
    Deudores lista el saldo de la última fila por fecha; commit local.

## E4 — App: datos

- [x] **T12. Reglas puras de la escritura.** RF-3, RF-16, RF-24, RF-24b, RF-26, RF-30, RF-31, RF-34, RF-35, RF-38, RF-40 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `EscrituraOdontologiaTest` cubre secciones (intersección y orden), claves, plan de envío por paciente,
    clasificación de errores, montos, estados visibles, «se deja pisar» y validación de radiografías de B; verde.
- [x] **T13. Cola persistida.** RF-32, RF-36 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `ColaOdontologiaTest` guarda, lee, actualiza y quita envíos en `paciente_extra` con `dirty = 0`, sobrevive a
    reabrir la base y no toca nada de la 101; verde.
- [x] **T14. Cliente de escritura.** RF-10, RF-20 a RF-27 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `OdontologiaEscrituraApiTest` (servidor falso) cubre cada pedido con la clave en el encabezado, multipart y
    cada código de error; verde.
- [x] **T15. Motor de envío.** RF-10b, RF-16, RF-30 a RF-37, RF-40, RF-41 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `OdontologiaEnvioTest` (servidor falso) comprueba la espera de ~4 s, el orden (consulta antes que sus
    cambios), una clave por envío, reintentos, corte en la primera falla, confirmación en transacción (`odp-` → `odw-`),
    conflicto, rechazo y descartar; verde.
- [x] **T16. Backend: escritura encendida y lectura que no pisa.** RF-13, RF-38, RF-40, RF-50, RNF-6 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `OdontologiaBackend` declara `soloLectura = false` y `envioPropio = true` (`HcBackendsSoloLecturaTest`
    actualizado); `OdontologiaBackendTest` comprueba que la lectura no reemplaza un dato con envío pendiente y guarda la
    versión; `OdontologiaSinEnvioTest` ampliado comprueba que `HcApiSync` y `SyncEngine` no mandan las cabeceras ni lo
    `dirty` de la 101; verdes.
- [x] **T17. Repositorio que escribe.** RF-1, RF-2, RF-22, RF-24, RF-25, RF-27, RF-50 — hecha 2026-11-22 (sin commit)
  - Hecho cuando: `OdontologiaRepositoryTest` cubre altas optimistas `odp-`, cambios y bajas de lo de la web con su envío en
    la cola, montos con 2 decimales y que lo de la 101 sigue oculto; `OdontologiaEnvio` registrado en `DataModule`; todo
    `:core:data:jvmTest` en verde.

## E5 — App: interfaz

- [x] **T18. Secciones editables por sección y estados.** RF-1, RF-3, RF-30, RF-34, RF-51 — código y tests hechos 2026-11-22 (sin commit); la prueba en `devWeb` queda para la lista de prueba manual
  - Hecho cuando: con solo `alerta` habilitada, en `devWeb` contra la copia local, la alerta se edita y muestra su estado y
    las demás siguen en solo lectura; la cabecera cuenta los pendientes del paciente y no dice «Solo lectura»; tests de
    estado del módulo en verde.
- [x] **T19. «Nueva consulta» y consultas.** RF-10 a RF-16 — código y tests hechos 2026-11-22 (sin commit); la prueba en `devWeb` queda para la lista de prueba manual
  - Hecho cuando: con alguna sección habilitada, «Nueva consulta» crea una consulta (también sin señal, que sale al volver)
    y la abre, un doble toque crea una sola y no hay «Guardar y cerrar», «Anular» ni «continuar en curso»; sin secciones,
    la vista de la 102; compilan web, Android e iOS.
- [x] **T20. Plan y trabajo realizado.** RF-22, RF-23, RF-24, RF-24b, RF-25, RF-27, RF-42 — código y tests hechos 2026-11-22 (sin commit); la prueba en `devWeb` queda para la lista de prueba manual
  - Hecho cuando: en `devWeb`, el plan cambia cada campo por separado; el trabajo realizado edita los cuatro campos con
    montos de hasta 2 decimales y conserva un monto viejo no tocado; los saldos que devuelve la web se ven en la tabla.
- [x] **T21. Odontograma y radiografías.** RF-21, RF-26, RF-27 — código y tests hechos 2026-11-22 (sin commit); la prueba en `devWeb` queda para la lista de prueba manual
  - Hecho cuando: en `devWeb` se guarda el odontograma completo; se sube una JPG y un ZIP con los textos de B en el orden de
    la spec y se borra una radiografía.
- [x] **T22. Rechazos y conflictos.** RF-34, RF-38, RF-40, RF-41 — código y tests hechos 2026-11-22 (sin commit); la prueba en `devWeb` queda para la lista de prueba manual
  - Hecho cuando: en `devWeb` con dos pestañas, un conflicto del odontograma muestra «La web tiene cambios más nuevos» con
    «Ver lo de la web» (descarta y muestra lo de la web) y «Enviar igual»; un rechazo ofrece «Reintentar» y «Descartar»;
    una fila borrada en la web muestra su aviso.

## E6 — Punta a punta y cierre

- [x] **T23. `HcOdontologiaEscrituraE2ETest`.** RF-1 a RF-41 — hecho 2026-11-22 (sin commit): verde contra la copia local, base y disco iguales antes y después
  - Hecho cuando: se saltea sin propiedades; con ellas recorre cada sección contra la copia local, repite una clave sin
    duplicar y limpia por id y por clave, con conteos iguales antes y después; verde con `--rerun`.
- [x] **T23b. Servidor: ficha del paciente nuevo.** RF-70 a RF-77, RF-73b, RF-60 (cambio del 2026-11-30; plan §2b) — hecho 2026-11-30: commit local `eed4626` en `salud360-api` (sin push); Unit 427/677; curl 22/22 contra la copia local, base igual antes y después
  - Hecho cuando: `SHOW CREATE TABLE pacientes` y `medico_pacientes` de la base local anotados en la memoria;
    `Salud360FichaPacienteReglasTest` (rojo y después verde) cubre crear, ya en la cartera (sin cambios), ficha de otro
    médico (se asigna y se completan solo los vacíos: `NULL`, texto vacío, `1000-01-01`/`0000-00-00`, `0` numérico; nunca
    DNI ni lo cargado), más de una ficha, DNI inválido y 99999, y el formato de la fila como `altaPaciente` de B;
    `POST pacientes` con la clave probado con curl (crear, misma clave dos veces, existente, otro médico con vacíos —la
    clave repetida no vuelve a escribir—, ambiguo, inválido, sin secciones), limpio por id
    y por clave con conteos y `CHECKSUM TABLE` de `pacientes`, `medico_pacientes`, `medico_infos` y `consultas` iguales
    antes y después; doc al día; toda la suite Unit en verde; commit local en `salud360-api`.
- [x] **T23c. App: «Nueva consulta» crea la ficha.** RF-70 a RF-79 (cambio del 2026-11-30; plan §4b) — hecho 2026-11-30 (sin commit): tests y E2E en verde contra la copia local, base igual antes y después; la prueba en `devWeb` va a T24
  - Hecho cuando: `EscrituraOdontologiaTest`, `ColaOdontologiaTest`, `OdontologiaEnvioTest` y `OdontologiaRepositoryTest`
    cubren qué hace «Nueva consulta» según el motivo sin vínculo, la ficha primero en la cola (una por paciente), la consulta
    y sus cambios en espera, rechazo y descarte con sus dependientes, el vínculo guardado al confirmar y la misma clave al
    repetir; «Nueva consulta» sin diálogo de confirmación (Q5) y el aviso de RF-79 en la HC; `HcOdontologiaEscrituraE2ETest` suma el caso con un DNI
    inventado y limpia `pacientes` y `medico_pacientes`; `:core:data:jvmTest`, `:especialidades:odontologia:jvmTest` en
    verde y compilan web, Android e iOS.
- [x] **T23d. Completar la ficha que ya está en la cartera.** RF-75, RF-75b (cambio del 2026-12-01; plan §2b y §4b) — hecho 2026-12-01: servidor commit local `4155fed` en `salud360-api` (sin push), curl 6/6; app con tests y E2E en verde contra la copia local, base igual antes y después
  - Hecho cuando: en el servidor (`salud360-api`), `POST pacientes` con la ficha ya en la cartera completa solo los vacíos,
    sin `UPDATE` si no hay ninguno, y devuelve `completados`; test Unit y curl (con vacíos, sin vacíos, clave repetida) en
    verde, base limpia y `CHECKSUM TABLE` igual antes y después; commit local. En la app, `completar_ficha` sale una vez por
    paciente vinculado antes de su primera consulta creada desde la app, sin frenarla, con la marca en `paciente_extra`
    (`dirty = 0`) al confirmar, descartar o crear la ficha; tests de `:core:data:jvmTest` en verde y el E2E suma el caso.
- [x] **T23e. Sin el aviso «sin ficha».** RF-79, RF-79b (cambio del 2026-12-01) — hecho 2026-12-01: `core:data` 3234 / 0 y odontología 159 / 0; `core:data` compila para web, Android e iOS (composeApp no se compiló para no tocar el devWeb contra producción)
  - Hecho cuando: el motivo `SIN_FICHA` no produce ningún texto en la HC, en la lista de pacientes ni en otro lugar (con o
    sin secciones habilitadas); la HC muestra la lista vacía de un paciente sin consultas; tampoco se muestra «La ficha de
    odontología se crea en la web…»; DNI inválido, varias fichas, ya no vinculado, sin conexión y licencia siguen con su
    texto; tests del módulo y de `:core:data:jvmTest` en verde (un test por motivo: se muestra / no se muestra) y compilan
    web, Android e iOS.
- [x] **T23f. Sin habilitación por sección.** RF-3, RF-3b, RF-35, RNF-8 (cambio del 2026-12-01; plan §2, §4 y §8) — hecho 2026-12-01: servidor commit local `adfe3e7` en `salud360-api` (Unit 419 / 671, curl 13/13 con el `.env` sin la variable); app con `core:data` 3235 / 0 y odontología 159 / 0, `core:data` y odontología compilan para web, Android e iOS; los scripts de `/tmp/salud360-104-prueba/` ya no existían (los borró un reinicio): rehacerlos para T24 sin `secciones.sh`
  - Hecho cuando: en el servidor (`salud360-api`), `config/salud360.php` ya no tiene `secciones_escritura` ni ninguna
    escritura responde `403 seccion_no_habilitada`; `auth/perfil` devuelve las cinco secciones siempre (constante en
    `EscrituraReglas`); `Salud360EscrituraReglasTest` actualizado, suite Unit en verde y curl de cada sección con el `.env`
    **sin** `SALUD360_SECCIONES_ESCRITURA` (base limpia y `CHECKSUM TABLE` igual antes y después); doc al día; commit
    local. En la app, se quitan `SECCIONES_ESCRITURA_APP`, `seccionesQueEscriben` y el motivo «sección no habilitada»:
    todas las secciones escriben y «Nueva consulta» siempre crea; un `404`/`405` sin `codigo` de la API queda «En espera: la
    web todavía no acepta cambios desde la app» (y un `404 no_encontrado` sigue siendo RF-41); los scripts de prueba de
    `/tmp/salud360-104-prueba/` dejan de usar `./secciones.sh` (se anota en su `LEEME.txt`); `:core:data:jvmTest` y
    `:especialidades:odontologia:jvmTest` en verde y compilan web, Android e iOS.
- [x] **C3. Corrección: editar o borrar una fila recién agregada decía «EL TRABAJO YA NO EXISTE».** RF-69c, RF-69e, 104 C
  (bug del usuario probando contra producción, 2026-12-05) — hecho 2026-12-05 (commit local en `hc_odontologia`).
  - Causa: al confirmar un alta, el motor (`OdontologiaEnvio.reemplazar`) borra la fila `odp-` (deleted = 1) y escribe la `odw-`;
    la pantalla sigue con el id `odp-` y `OdontologiaRepository.filaActiva` (`registroPorId`, que filtra `deleted = 0`) no la
    encontraba → `YA_NO_EXISTE`, y la sacaba de la tabla. Igual en el plan, las bajas y las radiografías; y lo cargado en una
    consulta nueva ya confirmada iba con la `odp-c…` y quedaba «la consulta no se creó». Además, marcar completado un plan cuya alta
    no había salido se juntaba con el alta, que no lleva «completado», y se perdía.
  - Arreglo: al confirmar, el motor anota `odo_reemplazo_<odp>` → id de la web en `paciente_extra` (dirty 0, sin migración);
    `filaActiva` y `encolar` (consulta) resuelven por ahí; las ediciones encolan con el id vigente; solo texto/fecha del plan y la
    fila del trabajo se juntan con un alta que no salió (el completado sale después, en orden).
  - Tests: 5 nuevos en `OdontologiaEnvioTest` (rojo → verde). `core:data` 3240 / 0, odontología 159 / 0.
- [ ] **T24. Prueba manual.** RF-1 a RF-79b, RNF-1
  - Hecho cuando: el usuario (o el reviewer) pasó en `devWeb` y en un teléfono: todas las secciones escribiendo, sin
    conexión y vuelta, conflicto con dos pestañas, ZIP, saldos iguales en la app, la web y Deudores, y que nada de la 101
    aparece ni sale.
  - **Pendiente del usuario.** Lista única con todo lo que quedó para probar a mano de T18 a T22 (y lo de la web de T11).
    Solo contra las copias locales; datos inventados; sin credenciales (los usuarios de prueba que ya usás: en turnos local
    la médica `medicos.id` 43; en la web de odontología local el usuario médico `users.id` 3).

    **Preparación**
    1. MAMP prendido (Apache :8888, MySQL :8889) con turnos local (`TurnosOnlineBB/TurnosImage`) y la API de odontología
       local (`HCPediatria/public_html/odontologia/odontologia`, rama `salud360-api`, sin cambios; su `.env` con
       `SALUD360_TOBB_URL` al turnos local). En turnos local, la médica 43 con `odontologia` habilitada y «Paciente Prueba»
       (DNI 99000999, `pacientes.id` 24728) en su lista.
    2. Scripts **fuera del repo** en `/tmp/salud360-104-prueba/` (ver `LEEME.txt`; no se corrieron; `/tmp` se borra al
       reiniciar la Mac). `./preparar.sh` saca la foto de antes, guarda una copia del `.env` y deja el escenario de la 102
       (usuario 3 vinculado con el 43, licencia vigente, «Paciente Prueba» con datos en las cinco secciones: alerta SI,
       odontograma, 2 filas de plan, 3 de trabajo realizado 1500,50 / 1000,00 / 751,00 con saldo final −250,50, una PNG y un
       ZIP, una consulta cerrada y una «en curso»). Desde T23f (2026-12-01) **todas las secciones escriben siempre** y
       `./secciones.sh` ya no se usa; `escenarios-extra.sql` trae los bloques
       de conflicto, fila borrada, licencia vencida y fuera de cartera; `./web-saldos.sh poner|sacar` pone la web con los
       saldos por fecha e id sin cambiar de rama. Al final, `./restaurar.sh` (tiene que decir «igual que antes» en base,
       disco, `.env` y git).
    3. App: `./gradlew devWeb` (http://localhost:8080). Teléfonos: `./gradlew devAndroid -PdevHost=<ip de la Mac>` y el
       iPhone desde Xcode (`iosApp`) contra la misma IP. Si la sesión venía de otro entorno, cerrar sesión.

    **1. Sin habilitación por sección (T23f)**
    - [ ] Con el `.env` local **sin** `SALUD360_SECCIONES_ESCRITURA`: las cinco secciones se editan y ninguna tarjeta dice
          «Solo lectura»; la cabecera dice «N cambios sin enviar» o «Todo enviado a la web»; «Nueva consulta» crea.
    - [ ] Con la API apagada en una rama sin la escritura (o una ruta renombrada a mano y vuelta atrás): lo cargado queda «En
          espera: la web todavía no acepta cambios desde la app» y sale al volver la API; nada se toma como «ya no existe».
    - Sin URL de odontología (la 101 como siempre): cubierto por tests (`OdontologiaSinEnvioTest`,
      `HcBackendsSoloLecturaTest`); no se prueba a mano (no usar `-Pentorno=release`: apunta a producción).

    **2. Cada sección**
    - [ ] Alerta: SI/NO y descripción; al rato (unos 4 s) «Falta enviar» → «Enviando» → nada; la web (y la base) la tienen.
    - [ ] Plan: alta (con la fecha de hoy del dispositivo), cambiar la fecha, marcar completado y editar el texto: cada
          cambio sale por separado y la web cambia solo ese campo; la baja (con confirmación) la borra en la web.
    - [ ] Trabajo realizado: alta con «1500,5» en debe (acepta 2 decimales, no 3, con coma y teclado decimal), alta con fecha
          anterior a las demás: los saldos de la tabla se reordenan y coinciden con los que devuelve la web; editar los
          cuatro campos (un monto no tocado queda exacto, también el −250,50 de la web); la baja recalcula los saldos.
    - [ ] Odontograma: cambiar caras, cruces, letras, tilde, tiempo y plan: la web recibe el odontograma completo.
    - [ ] Radiografías (web): el selector de archivos acepta JPG/PNG y también ZIP y RAR (`salud360-prueba-estudio.zip` y
          `.rar`); cada una muestra su estado hasta quedar en la web; los avisos son los de la web en su orden (sin archivo
          «Debe seleccionar un archivo»; una .txt «El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: txt»;
          el ZIP de 51 MB del LEEME «El archivo no puede ser mayor a 50MB. Tamaño actual: …MB»; un .zip que no es ZIP
          «El archivo ZIP o RAR no es válido»); borrar una (con confirmación) la borra en la web con su archivo.
    - [ ] Radiografías en Android y en iPhone: el selector de archivos ofrece ZIP y RAR (en iPhone el RAR por extensión);
          galería y cámara siguen solo con imágenes; un ZIP subido desde el teléfono llega a la web.
    - [ ] Todo junto: el contador de la cabecera cuenta los envíos de **toda** la HC del paciente
          (igual en cualquier consulta de él).

    **3. «Nueva consulta»**
    - [ ] Crea una consulta y la abre; en la lista aparece primero con «Falta enviar» hasta que la web la confirma; doble
          toque rápido crea **una sola** (mirar la lista y `salud360_envios`, bloque 5); no hay «continuar en curso»,
          «Guardar y cerrar consulta» ni «Anular».
    - [ ] Sin señal: la crea igual en el dispositivo y sale al volver la señal (lo que se cargó en ella espera «En espera: falta
          crear la consulta en la web» y sale después).

    **4. Sin señal y reintento**
    - [ ] Con la red cortada (DevTools «Offline» o Apache apagado): los cambios quedan «En espera: sin conexión»; al volver
          salen solos (esperas crecientes) y en el orden en que se hicieron; nada se duplica (bloque 5). Cerrar y reabrir la
          app con envíos pendientes: siguen y salen.

    **5. Rechazo: «Reintentar» y «Descartar»** — bloque 4 (fuera de cartera) con un cambio sin enviar
    - [ ] Sale «No se pudo enviar: el paciente ya no está en tu cartera» con «Reintentar» y «Descartar». Con «Volver» del
          bloque, «Reintentar» lo manda; repetido, «Descartar» lo deja de mostrar y vuelve lo de la web (la web no cambia).

    **6. Conflicto: «Ver lo de la web» y «Enviar igual»** — bloque 1, o una segunda pestaña o navegador con otra sesión
    - [ ] Con la HC abierta, correr el bloque 1 (o guardar el odontograma desde otro navegador) y después guardar el
          odontograma en la app: «La web tiene cambios más nuevos» con «Ver lo de la web» y «Enviar igual»; hasta elegir, se
          ve lo del dispositivo. «Ver lo de la web» descarta el envío y muestra lo de la web; repetido, «Enviar igual» pisa la
          web. Lo mismo con la alerta.

    **7. Fila borrada en la web** — bloque 2
    - [ ] Editar en la app la fila borrada: «No se pudo enviar: Ese trabajo ya no existe en la web»; al descartar (o al
          «Actualizar» la HC) la fila deja de verse, sin «Ya no figura en la web», y no queda nada sin enviar (RF-41).

    **8. Licencia vencida en espera** (la «sección apagada» ya no existe, T23f)
    - [ ] Bloque 3 (licencia vencida) con un cambio pendiente: «En espera: licencia de odontología vencida»; con «Volver» y al
          volver a abrir la HC o iniciar sesión, sale.

    **9. La web de odontología y Deudores** — `./web-saldos.sh poner`
    - [ ] En la web local (usuario 3), el trabajo realizado de «Paciente Prueba» muestra los mismos saldos que la app (también
          después de un alta con fecha anterior hecha desde la app o desde la web, al recargar); la pantalla Deudores muestra
          para el paciente el saldo de la última fila por fecha e id, igual al último saldo de la app. `./web-saldos.sh sacar`
          al terminar (`./restaurar.sh` también lo saca).

    **10. Lo de la 101**
    - [ ] Lo cargado con la 101 en el dispositivo sigue oculto con todas las secciones escribiendo y nunca aparece en la web
          (bloque 5 y la historia de la web).

    **11. Paciente nuevo sin ficha (T23c)** — DNI inventados que no estén en la base local
    - [ ] (T23e) Crear un paciente en la app: la HC **no** dice «No hay una ficha de odontología…» ni ningún aviso sobre la
          ficha (tampoco en la lista de pacientes); se ve vacía como un paciente sin
          consultas. Con un DNI inválido sigue el aviso de la 102.
    - [ ] «Nueva consulta» no pide confirmación: la ficha aparece en la cartera del usuario 3 de la
          web, después la consulta y lo cargado; la sección queda editable y la próxima cartera no duplica al paciente.
    - [ ] Lo mismo sin señal: al volver, sale ficha → consulta → cambios; doble toque = una ficha y una consulta.
    - [ ] DNI inválido (por ejemplo `123`): no se ofrece crear; aviso de la 102.
    - [ ] Dos fichas con el mismo DNI en la base (bloque nuevo de `escenarios-extra.sql`): «No se pudo enviar: hay más de una
          ficha…», con la consulta y lo cargado «la ficha no se creó en la web».
    - [ ] Ficha de otro médico con ese DNI, con teléfono vacío y fecha de nacimiento `1000-01-01` (y un mail cargado distinto
          del de la app): se asigna al usuario 3; teléfono y fecha quedan con los de la app y el mail **no cambia**.
    - [ ] (T23d) «Paciente Prueba» ya vinculado, con el teléfono vaciado en la web y el mail cargado: la primera «Nueva
          consulta» desde la app completa solo el teléfono (el mail no cambia) y la consulta sale igual; una segunda «Nueva
          consulta» no vuelve a mandar el completado (mirar `salud360_envios`).
    - [ ] `medico_infos` sin cambios; limpiar `pacientes` y `medico_pacientes` de las fichas de prueba (lo hace
          `./restaurar.sh` si se le suma).

    **Al terminar:** `./restaurar.sh` (todo «igual que antes»). Anotar acá lo que falle, con plataforma y pasos.
- [ ] **T25. Cierre y lista de producción.** RNF-4
  - Hecho cuando: queda escrita (no ejecutada) la lista de producción del plan §7, la doc al día y propuestas las líneas para
    `AGENTS.md` y la memoria de odontología.
  - **Parcial: falta T24.** Lista de producción escrita en `plan.md` §9 (no ejecutada), 2026-11-22. Memoria de odontología y
    `MEMORY.md` al día. Líneas propuestas para `AGENTS.md` (no escritas): ver «Spec 104 — propuesta para AGENTS.md» en
    `memoria/odontologia.md`.
