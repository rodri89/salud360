# Tareas 009 — Un paciente, una sola vez

Estado: **aprobadas por el usuario el 2026-12-07**, junto con el plan. Decisiones cerradas: **PD1 = sin migración**
(`paciente_extra` + consultas `.sq`) y **PD2 = queda el de menor `updated_at`, desempate por id menor**.

Reglas para cada tarea: tests primero (en rojo), después el código, tests en verde, marcar la tarea y parar. Sin datos
reales (DNI ficticios `99000xxx`, nombres «PRUEBA»). En Windows usar `.\gradlew`; si falta `JAVA_HOME`, el JBR de Android
Studio.

- [x] **T1. Reglas puras de identidad y plan de unión (`UnionDePacientes.kt`).** RF-1 a RF-7, RF-10b, RF-13, RF-15, RF-19, RF-30
  - **Hecha (2026-12-07).** `repos/UnionDePacientes.kt` (`dniNormalizado` = `documentoParaHc`, `fechaParaUnir`,
    `sexoParaUnir`, `fechasCompatibles`, `sexosCompatibles`, `gruposPorDni`, `prioridadDeUnion`, `RegistroParaUnir`,
    `planDeUnion` → `Absorber`/`Satelite`) y `UnionDePacientesTest` (49 tests; rojo sin el código, verde con
    `./gradlew :core:data:jvmTest --tests '*UnionDePacientesTest*'`). Decisiones chicas que el plan no fijaba: (a) entre
    registros con número de turnos gana el propio `tobb-p<N>` sobre un alta con el número anotado (como hace hoy
    `reemplazarPorRemoto`); (b) los registros bloqueados (RF-10b) u ocupados (RF-30) **cuentan** para decidir si el grupo es
    unible (RF-4/RF-5, lado seguro) pero no se tocan; el resto del grupo se une y ellos se suman en otra pasada; si el
    bloqueado es parte de un grupo ya unido, ese grupo entero espera; (c) un registro que comparte una ficha con un
    satélite se absorbe en ese satélite (así una ficha no queda en dos registros); los satélites que ya eran del principal
    no generan acciones; un satélite nunca pasa a principal; (d) fecha: se leen los primeros 10 caracteres; sexo «X»/«otro»
    cuenta como vacío (la spec solo reconoce masculino y femenino); (e) `RegistroParaUnir` lleva `nombre`/`apellido` solo
    para leer los tests (D1: no se comparan).
  - Tests primero: `core/data/src/commonTest/.../repos/UnionDePacientesTest.kt` — DNI normalizado y válido; fecha
    (`1000-01-01`, `0000-00-00`, con hora) y sexo (M/F, palabras, código desconocido) vacíos y compatibles; grupos por DNI
    (un registro unido cuenta solo con su DNI, T9); RF-4 (dos números de turnos), RF-5 (madre/hijo, A/B/C), RF-6 (número de
    turnos une aunque difieran fecha/sexo/DNI), RF-7, RF-10b (paciente `dirty`, datos `dirty` sin ficha → registro entero
    fuera), RF-30 (ocupados fuera); prioridad (turnos > menor `updated_at` > id, PD2); absorber vs satélite (fichas distintas
    de la misma HC); mismo plan con los registros en cualquier orden; una unión hecha no se deshace (RF-13).
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*UnionDePacientesTest*'` en verde.

- [x] **T2. Reglas puras de fusión, búsqueda, privacidad y fichas gemelas.** RF-8, RF-8b, RF-16, RF-18, RF-18b, RF-22, RF-23, RF-23b, RF-24, RF-25 a RF-28, RF-26b
  - **Hecha (2026-12-07).** `FusionDePacientes.kt` ampliado (`unirFichas`; `fusionarVinculos` con bloqueado si alguno lo
    está, D9), `BusquedaDePacientes.kt` (`FiltroDeBusqueda`/`filtroDeBusqueda`, `unirResultados`), `PrivacidadDeLaFicha.kt`
    (`consultasVisibles`, `motivosVisibles`, `datosPersonalesVisibles`, `conservarDatosOcultos`) y `FichasGemelas.kt`
    (`OpcionDeFicha`, `opcionesDeFicha`, `FichaAAbrir`/`fichaAAbrir`, `avisoDeFichasGemelas`, `cartelDeFichaElegida`,
    `TEXTO_CAMBIAR_FICHA`, `claveDeFichaElegida`). Tests: `FusionDePacientesTest` 22 (9 nuevos), `BusquedaDePacientesTest`
    13, `PrivacidadDeLaFichaTest` 13, `FichasGemelasTest` 14; rojo sin el código (no compilaba), verde con el comando de
    abajo; `./gradlew :core:data:jvmTest` completo en verde (3413 tests, 0 fallas). `numeroDeTurnosDelId` de
    `UnionDePacientes.kt` pasó de `private` a `internal` (lo usa `unirResultados`). Decisiones chicas que el plan no
    fijaba: (a) `qDni` vacío = no se busca por DNI (T3 lo tiene que filtrar en SQL: `LIKE '' || '%'` traería a todos);
    «0» no es búsqueda vacía (busca «0» en nombre/apellido como hoy, pero a nadie por DNI); a turnos va el texto sin
    puntos ni espacios **con** sus ceros; (b) `unirResultados` deja el de turnos ante un repetido (dueño de la identidad)
    y no junta por DNI (eso es del unificador); (c) `consultasVisibles(…, registroPorHc)`: HC ausente del mapa = todas sus
    consultas; HC → `null` = ninguna (gemelas sin elegir, RF-16); (d) RF-26b oculta solo padre, madre, sus teléfonos y
    hermanos (lo que nombra D8); familiar de contacto, nacionalidad y la segunda obra social siguen comunes; se agregó
    `conservarDatosOcultos` para que T7 guarde el formulario sin pisar lo oculto (principio 3); (e) `unirFichas` completa
    también DNI/nombre/apellido vacíos del que queda y no toca `activo` ni `afiliadoObligatorio`; las notas se comparan sin
    espacios alrededor; (f) la tarjeta de la ficha gemela muestra «nombre apellido», nacimiento `dd/MM/aaaa` (vacía = no se
    muestra, como `FichaCandidata`) y el número de ficha; opciones ordenadas por número de ficha; la elección guardada es el
    id del registro dueño; (g) `fichaAAbrir` sin fichas devuelve `SinFicha` (se abre como hoy) y en todos los casos avisa si
    hay que olvidar la elegida. Ojo para T4: el cambio de D9 en `fusionarVinculos` ya rige para `reemplazarPorRemoto`.
  - Tests primero (`commonTest`): `FusionDePacientesTest` ampliado (`unirFichas`: completa vacíos, nunca pisa, notas
    distintas una debajo de otra sin repetir; `fusionarVinculos`: **bloqueado si alguno lo está**, D9, y activo si alguno
    lo está); `BusquedaDePacientesTest` («12.345», « 12345 », «0», «00», «. .», «perez 123»; `unirResultados` sin repetir
    por número de turnos); `PrivacidadDeLaFichaTest` (consultas solo de HC habilitadas, hepatología = clínica, ninguna HC →
    nada; motivos solo de habilitadas; **RF-26b**: padre, madre, sus teléfonos y hermanos solo con pediatría, comunes
    siempre); `FichasGemelasTest` (una opción → esa sin aviso; varias sin elegida → preguntar; elegida por médico; elegida
    que ya no está → olvidar; textos del aviso y del cartel).
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*FusionDePacientesTest*' --tests '*BusquedaDePacientesTest*'
    --tests '*PrivacidadDeLaFichaTest*' --tests '*FichasGemelasTest*'` en verde.

- [x] **T3. Consultas de la base sin cambio de esquema y repositorio de pacientes.** RF-22, RF-23, RF-23b
  - **Hecha (2026-12-07).** `Pacientes.sq` (solo consultas: `buscarPacientes`, `buscarPacientesDeMedico`, `pacientesPagina`,
    `contarPacientes`, `pacientesDeMedicoPagina`, `contarPacientesDeMedico` con `NOT EXISTS gemela_de` y `:q`/`:qDni`/`:qDoc`;
    nueva `pacientesVisiblesDeMedico`), `PacientesRepository` (`observarPagina`/`observarTotal`/`buscar`/`observarDeMedico` con
    `filtroDeBusqueda`), `AgendaViewModel.buscarPacientes` (remotos con `paraTurnos` + locales con `unirResultados`) y las
    constantes `EXTRA_UNION`/`EXTRA_UNIDO_A`/`EXTRA_GEMELA_DE` en `UnionDePacientes.kt`. `PacientesRepositoryTest` +7 (20):
    3 en rojo sin el código (satélites, puntos, ceros), los otros 4 cuidan lo que ya andaba (marca dada de baja, «0» en el
    nombre, letras, conteo = filas); verde con el comando de abajo, `:features:turnos:compileKotlinJvm` en verde y
    `./gradlew :core:data:jvmTest` completo en verde (3420, 0 fallas); `git status` sin `.sqm` nuevos. Decisiones chicas que
    el plan no fijaba: (a) `qDni` vacío corta la condición de DNI en el SQL (`:qDni <> '' AND …`); (b) se conserva el prefijo
    del documento tal cual (`:qDoc`) solo si el texto no es de dígitos/puntos/espacios, para que un documento con letras se
    siga encontrando como hoy («perez 123», «AB99…»); con dígitos nunca (así «0» no trae a nadie, RF-23b); (c)
    `pacientesDeMedico` **no** se cambia (la usa `PacientesHcRepository.descartarVinculosQueNoValen`, 102 RF-29c, y un
    satélite tiene su propia ficha que revisar; también `HcCarteraE2ETest`): la lista visible usa la nueva
    `pacientesVisiblesDeMedico`; (d) las «consultas de apoyo» (extras por clave, datos de HC `dirty` por especialidad,
    repuntar extras sin pisar el vínculo) quedan para T4/T5, que son quienes las usan y las prueban; (e) en la agenda remota
    ahora se suman los locales a los de turnos (antes, con respuesta de turnos, solo los remotos): un registro solo local
    (sin número de turnos) aparece en el selector de turno; revisarlo en M7.
  - Tests primero: `PacientesRepositoryTest` (`jvmTest`) ampliado: lista, conteo y `buscar` del médico y del administrador
    sin satélites ni absorbidos; DNI guardado «12.345.678» encontrado con «12345» y al revés; «0» no trae a nadie por DNI;
    conteo = filas.
  - Código: `Pacientes.sq` (solo consultas: DNI normalizado con `:qDni`, `NOT EXISTS gemela_de`, consultas de apoyo);
    `PacientesRepository.observarPagina/observarTotal/buscar` con `filtroDeBusqueda`; `AgendaViewModel` con
    `unirResultados`. No se toca ningún `CREATE TABLE` ni se agrega `N.sqm`.
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*PacientesRepositoryTest*'` y
    `./gradlew :features:turnos:compileKotlinJvm` en verde, y `git diff` no muestra migraciones nuevas.

- [x] **T4. Absorber y marcar satélite en la base (`PacientesRepository.absorber`).** RF-7, RF-8, RF-8b, RF-9, RF-11, RF-14, RF-24
  - **Hecha (2026-12-07).** `PacientesRepository.absorber(origen, destino)` (+ sobrecarga `internal` con `aMitad` para
    inyectar la falla de RF-14) y `reemplazarPorRemoto` reescrito sobre el mismo `pasarRegistro`; `FichasDistintasAlUnir`.
    `Pacientes.sq` (solo consultas): nuevas `extrasDePacienteTodas`, `extraPorClave`, `repuntarReferenciasDeUnion`; se
    quitaron `repuntarExtrasDePaciente` y `borrarExtrasDePaciente` (solo las usaba `reemplazarPorRemoto`). Tests:
    `PacientesRepositoryTest` +12 (32): 9 de `absorber` y 3 de `reemplazarPorRemoto`; rojo sin el código (no compilaba),
    verde con el comando de abajo; `./gradlew :core:data:jvmTest` completo en verde (3432, 0 fallas); sin `.sqm` nuevos.
    D9 en `reemplazarPorRemoto` comprobado con un test (ya regía desde T2, como avisaba su nota). Decisiones chicas que el
    plan no fijaba: (a) `absorber` **se niega** (lanza `FichasDistintasAlUnir`, sin tocar nada) si los dos tienen vínculos
    vigentes con fichas distintas de una misma HC: es satélite, no absorción (red de seguridad si la base cambió entre el
    plan y la ejecución); `reemplazarPorRemoto` no puede esperar y conserva su regla (queda la ficha del id de turnos); (b)
    `paciente_extra` fila por fila: sin fila en el destino (o dada de baja allí) pasa con su valor, baja, `updated_at` y
    `dirty`; igual valor (o la del origen dada de baja) → la del origen sobra y, si estaba pendiente, la del destino queda
    pendiente; **valor distinto → queda la del destino y la del origen se conserva con el absorbido** (antes se borraba:
    «nada se borra»); las marcas `unido_a`/`gemela_de` propias del absorbido no se pasan; (c) se repuntan las marcas de
    otros registros que nombran al absorbido por valor (`unido_a`, `gemela_de` y `ficha_elegida:*`), nunca dejando a un
    registro unido o satélite de sí mismo; (d) el registro que queda conserva su `updated_at` (PD2 estable) y su `dirty`; el
    absorbido queda `deleted = 1`, `dirty = 0` (también en `reemplazarPorRemoto`, que antes lo dejaba `dirty`), con
    `unido_a` (`dirty = 0`) solo si estaba vigente; (e) vínculos con médicos: `absorber` conserva el `dirty` si alguno de
    los dos lo tenía; `reemplazarPorRemoto` los sigue dejando sin `dirty`; (f) si el origen ya no está, `absorber` solo
    repunta los restos (sirve para el barrido de T5); si el destino no está, lanza `IllegalArgumentException`. La consulta
    de apoyo «datos de HC `dirty` por especialidad» (RF-10b) queda para T5, que es quien la usa.
  - Tests primero: `PacientesRepositoryTest` ampliado: absorber repunta todas las tablas (conteos por tabla antes/después
    iguales en total), conserva el vínculo con cada ficha, la elegida por médico y la marca de la 104 RF-75b, deja
    `unido_a` y el absorbido `deleted = 1`; nada nuevo queda `dirty`; lo `dirty` previo del que queda sigue `dirty`; una
    excepción a mitad deja todo como estaba (RF-14); `reemplazarPorRemoto` (alta, RF-7) sigue pasando sus tests y ahora
    respeta D9.
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*PacientesRepositoryTest*' --tests '*FusionDePacientesTest*'`
    en verde.

- [x] **T5. Unificador y pacientes en uso.** RF-3, RF-9, RF-10, RF-12, RF-20, RF-21, RF-30
  - **Hecha (2026-12-07).** `repos/UnificadorDePacientes.kt` (`unificar()` con `Mutex` → `ResultadoDeUnificacion`; `destinoDe`),
    `repos/PacientesEnUso.kt` (en memoria, con cuenta de usos: `marcar`/`desmarcar` no suspenden, `durante`), registro en
    `DataModule.kt` (`especialidadesConApi` = las de `HcBackends`), y `HcApiSync`, `HcClinicaEnvio` y `OdontologiaEnvio` con
    `enUso` opcional (por omisión null: los tests viejos no cambian) que solo marca al paciente mientras envía. `Pacientes.sq`
    (solo consultas): `extrasParaUnir`, `datosDeHcSucios`, `absorbidosConRestos`, `satelites`. `UnificadorDePacientesTest`
    (`jvmTest`, 17 tests): rojo sin el código (no compilaba), verde con el comando de abajo; `./gradlew :core:data:jvmTest`
    completo en verde (3449, 0 fallas); sin `.sqm` nuevos. Decisiones chicas que el plan no fijaba: (a) una pasada = 1.
    barrido de restos (absorbidos con `unido_a` vigente que todavía tienen filas a su nombre, o que «revivieron»: se pasan con
    `absorber(origen, destinoDe(origen))`); sus `paciente_extra` cuentan como resto solo si son posteriores a la marca
    `unido_a` (los que la unión dejó a propósito con el absorbido son anteriores), y después del barrido la marca se renueva;
    2. a los médicos que tienen un satélite y no al principal se les agrega el vínculo con el principal tal cual (sin esto
    el médico que solo tenía la ficha gemela perdía al paciente de su lista, RF-24); 3. plan y acciones, cada una en su
    transacción, re-mirando `PacientesEnUso` justo antes; lo que falla se saltea y queda para la pasada siguiente (RF-14);
    (b) al marcar un satélite, sus vínculos se suman al principal con `fusionarVinculos` (D9); en pasadas siguientes solo se
    agregan los que faltan (si no, un desbloqueo del médico en el principal volvería a bloquearse); el satélite no completa
    los datos personales del principal (el plan dice «con sus propios datos»); (c) RF-10b «datos de una HC sin ficha»: filas
    `dirty` de `consulta`, `seccion_valor`, `examen_fisico`, `antecedente`, `registro_clinico`, `laboratorio`, `archivo`,
    `pendiente`, `vacuna_aplicada` y `paciente_extra`, más la cola de odontología (`odo_envio_*`, que es `dirty = 0`), de
    una HC con API (código normalizado: hepatología = clínica) sin `hc_paciente_id` de esa HC; un adjunto, pendiente o vacuna
    sin consulta (no se sabe de qué HC es) frena si falta la ficha de **alguna** HC con API (lado seguro); lo `dirty` de una
    HC sin API no frena; (d) «alta o edición sin confirmar por turnos» = `paciente.dirty = 1`, como dice el plan (ver la duda
    de abajo); (e) `PacientesEnUso` no usa candado: entre la última mirada y la transacción queda un instante en que una
    pantalla puede marcar; lo que escriba con el id absorbido lo repunta el barrido (riesgo ya anotado en el plan §10).
    **Duda abierta para el usuario:** hoy `paciente.dirty` casi nunca vuelve a 0 (solo lo limpia `SyncEngine`, que pega a
    rutas que no existen en turnos): un alta hecha en la app que turnos confirmó con `ANOTAR_ID_REMOTO` (queda el UUID con
    `turnos/tobb_id`) sigue `dirty` para siempre, así que RF-10b la frena y **no se une** con su `tobb-p<N>` (RF-7/RF-20 no
    se cumplen para ese caso; lado seguro, nada se pierde). Arreglarlo es tocar `AgendaTurnosOnline` (limpiar el `dirty` del
    paciente cuando turnos confirma el alta o el `PUT`), fuera de esta tarea. **Resuelta (2026-12-07, cambio de plan
    aprobado por el usuario): se arregla en T5b.**
  - Tests primero: `UnificadorDePacientesTest` (`jvmTest`, base en memoria, sin cliente de red): turnos + cartera de
    pediatría + alta confirmada → un registro; fichas gemelas → principal + satélite, y lo pendiente de cada ficha sigue en
    su registro (lo que arma `HcApiSync` para cada uno no cambia); registro con paciente `dirty` o datos `dirty` sin ficha →
    no se une; registro en `PacientesEnUso` → no se une y sí en la pasada siguiente; dos pasadas seguidas = misma base
    (idempotente); restos con id absorbido → repuntados; `destinoDe` sigue la cadena.
  - Código: `UnificadorDePacientes.kt`, `PacientesEnUso.kt`, registro en `DataModule.kt`; `HcApiSync`, `HcClinicaEnvio` y
    `OdontologiaEnvio` solo marcan «enviando».
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*UnificadorDePacientesTest*'` y `./gradlew :core:data:jvmTest`
    (completo) en verde.

- [x] **T5b. Turnos confirma el alta o la edición: el paciente deja de quedar `dirty`.** RF-7, RF-10b, RF-20 (cambio de plan
  aprobado por el usuario el 2026-12-07; la spec no cambia)
  - **Hecha (2026-12-07).** `Pacientes.sq` (solo consulta: `limpiarPacienteSinCambios`) y `AgendaTurnosOnline`
    (`marcaDeLaFicha` antes de enviar, `confirmadaPorTurnos` después de `ANOTAR_ID_REMOTO` y del `PUT` exitoso).
    `TurnosFalsoDeAgenda` suma el gancho `alRecibir` (corre antes de contestar: simula la edición mientras viaja el pedido).
    Tests: `AgendaTurnosOnlinePacientesTest` +6 (13) y `UnificadorDePacientesTest` +1 (18); en rojo sin el código los 3 que
    piden el cambio (alta, `PUT`, unión), los demás cuidan lo que no tiene que cambiar; verde con el comando de abajo;
    `./gradlew :core:data:jvmTest --rerun` completo en verde (3456, 0 fallas); sin `.sqm` nuevos. Decisiones chicas que el
    plan no fijaba: (a) el `updated_at` se toma al empezar (antes de leer la ficha que se manda), así cualquier edición
    posterior gana; (b) solo se limpia el `dirty` del paciente: el extra `turnos/tobb_id` sigue `dirty = 1` como hoy (no
    frena la unión: `turnos` no es una HC con API); (c) `pacienteTobbId` (alta implícita al dar un turno, sin fusión) no se
    tocó: el plan nombra solo `guardarPacienteRemoto`/`altaPacienteConFusion`, y ahí turnos puede contestar con la ficha que
    ya tenía (no confirma lo local). Ojo: en una corrida completa `OdontologiaEnvioTest.el_trabajo_recien_agregado_…` falló
    una vez con `UncaughtExceptionsBeforeTest` (excepción suelta de otro test de la misma JVM); solo y con `--rerun` completo
    pasa. No se encontró el origen; esta tarea no lanza corrutinas ni toca odontología, pero no está demostrado.
  - Por qué: `paciente.dirty` solo lo limpia `SyncEngine`, que pega a rutas que no existen en turnos; un alta confirmada con
    `ANOTAR_ID_REMOTO` (UUID + `turnos/tobb_id`) o una edición confirmada por el `PUT pacientes/{id}` quedan `dirty` para
    siempre, RF-10b las frena y nunca se unen con su `tobb-p<N>`. El dueño del dato es turnos: confirmado, no queda `dirty`.
  - Tests primero: `AgendaTurnosOnlinePacientesTest` (`jvmTest`, servidor falso) ampliado: (1) alta con `creado = true` →
    el UUID queda con `tobb_id` y `dirty = 0`; (2) `PUT` exitoso → `dirty = 0`; (3) el médico edita la ficha mientras viaja el
    pedido (cambia `updated_at` antes de la respuesta) → sigue `dirty = 1` y con lo editado; (4) `PUT` o alta que fallan →
    sigue `dirty = 1`; (5) `REEMPLAZAR_LOCAL` / `ACTUALIZAR_LOCAL` siguen como hoy (ya quedan sin `dirty`); (6) limpiar el
    `dirty` **no cambia `updated_at`** (PD2 estable). Y en `UnificadorDePacientesTest`: alta confirmada con
    `ANOTAR_ID_REMOTO` + su `tobb-p<N>` en el dispositivo → se unen en la pasada siguiente (RF-7, RF-20).
  - Código: en `AgendaTurnosOnline.guardarPacienteRemoto` / `altaPacienteConFusion` se toma el `updated_at` de la fila antes
    de enviar y, con la respuesta exitosa (`ANOTAR_ID_REMOTO` y `PUT`), se limpia el `dirty` solo si la fila no cambió
    (consulta nueva en `Pacientes.sq`, sin cambio de esquema: `limpiarPacienteSinCambios: UPDATE paciente SET dirty = 0
    WHERE id = ? AND updated_at = ?`). No toca `SyncEngine` ni la red: ningún pedido nuevo.
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*AgendaTurnosOnlinePacientesTest*' --tests
    '*UnificadorDePacientesTest*'` y `./gradlew :core:data:jvmTest` (completo) en verde, sin `.sqm` nuevos.

- [x] **T6. Carteras, odontología y Deudores con la unión.** RF-12, RF-15, RF-19, RF-22 (Deudores); 102 RF-25 y RF-27 modificadas
  - **Hecha (2026-12-07).** `PacientesHcRepository` (la cartera de siempre manda la ficha de un registro absorbido al que
    quedó con `destinoDeUnion`; la cartera por DNI se trae entera antes de guardar y empareja con `emparejarConLaUnion`; lo
    mismo `pacienteDeFichaPorDni`), `VinculoOdontologia.kt` (`indicePorDni(…, satelites)`, `dnisRepetidos`,
    `emparejarFicha(…, dnisRepetidos)`), `UnificadorDePacientes.kt` (`destinoDeUnion` top-level `internal`, lo usan el
    unificador y las carteras), `DeudoresOdontologia.kt` (`agruparDeudores`) y `DeudoresRepository` (muestra el listado
    agrupado, también el guardado al volver aunque no se pida de nuevo; guarda lo que mandó la web; la marca de RF-34 de un
    satélite se ve en la fila del principal). Tests: `VinculoOdontologiaTest` +3, `DeudoresOdontologiaTest` +3,
    `PacientesHcRepositoryTest` +2, `PacientesHcRepositoryPorDniTest` +5, `DeudoresRepositoryTest` +4; los 6 de `commonTest`
    en rojo sin el código (no compilaba) y los 11 de `jvmTest` en rojo con el código de repositorio de antes; verde con el
    comando de abajo y `./gradlew :core:data:jvmTest --rerun` completo en verde (3473, 0 fallas; esta vez sin el flaky de
    `OdontologiaEnvioTest`); `:especialidades:odontologia:compileKotlinJvm` en verde; sin `.sqm` nuevos. Decisiones chicas
    que el plan no fijaba: (a) **cartera por DNI**: una ficha va 1. con el registro que ya está vinculado con ella (no
    borrado); 2. si no, con el único paciente de la app con su DNI (sin satélites ni copias propias), salvo que el DNI tenga
    varias fichas en esa cartera o que ese paciente ya tenga **otra** ficha de odontología; 3. si no, con su copia propia o,
    si esa se absorbió, con el registro que quedó. Con varias fichas del mismo DNI cada una queda con su copia propia y el
    unificador decide: unibles → una se absorbe en el paciente y las demás quedan satélites (sin el aviso de «varias
    fichas»); no unibles → nadie se vincula y `vinculoPorDni` muestra el aviso de la 102 como hoy (RF-19). Antes la primera
    ficha se pegaba al paciente de la app y las demás se perdían; (b) para saber qué DNI se repiten, la cartera por DNI se
    guarda **recién con todas las páginas** (antes, página por página): si falla a mitad no guarda nada nuevo (sigue lo que
    había, 102 RF-28); (c) `vinculoPorDni` (sin vínculo guardado, búsqueda en la web) **no cambió**: si la cartera y el
    unificador todavía no corrieron, dos fichas unibles siguen dando el aviso de «varias fichas» hasta la próxima lista
    (T7 corre los dos al abrirla); el test `ninguna_o_varias_fichas_no_vinculan` sigue igual. Ver duda abajo; (d) Deudores
    guarda fichas, no pacientes (`DeudoresGuardados` no tiene ids de registro): no hay nada que repuntar; lo que sí se
    comprueba es que abrir un deudor cuya copia propia se absorbió lleva al registro que quedó sin revivirla. La fila
    agrupada es la de la ficha del principal (o, si no está, la de mayor deuda), con el saldo sumado, el último trabajo de
    cualquiera, la cantidad = filas y el total de la web sin cambios; abrirla abre el registro de esa ficha. **Duda abierta
    para el usuario:** ¿hace falta que `vinculoPorDni`, sin cartera previa, ofrezca ya la elección entre fichas gemelas en
    vez del aviso? Exigiría crear las copias propias y unir desde la HC abierta (que está en `PacientesEnUso`, RF-30): se
    propone dejarlo para T8 o como está.
  - Tests primero: `PacientesHcRepositoryTest` (traer dos veces la cartera después de unir no recrea el registro; la ficha
    de un absorbido se guarda en el destino), `PacientesHcRepositoryPorDniTest` / `OdontologiaRepositoryTest` (dos fichas de
    odontología unibles con el mismo DNI → principal + satélite, sin el aviso de «varias fichas»; no unibles → aviso de la
    102 como hoy; `indicePorDni` ignora satélites), `DeudoresGuardadosTest` / `DeudoresRepositoryTest` (ids repuntados;
    principal y satélite en una fila con el total sumado).
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*PacientesHcRepository*' --tests '*OdontologiaRepository*'
    --tests '*Deudores*'` en verde.

- [x] **T7. Lista y ficha del paciente.** RF-9b, RF-20, RF-25 a RF-28, RF-26b
  - **Hecha (2026-12-07).** `PacientesListViewModel` recibe `UnificadorDePacientes` y corre una pasada al abrir (cualquier
    rol, también el administrador sin médico) y otra después de traer turnos y carteras (si falla, solo queda en el log);
    `PacienteDetalleViewModel` filtra `paciente` con `datosPersonalesVisibles`, `consultas` con `consultasVisibles` y los
    motivos con `motivosVisibles`; `PacienteFormViewModel` recibe las HC visibles, muestra la ficha con
    `datosPersonalesVisibles` y al guardar completa lo oculto con `conservarDatosOcultos` contra la ficha **recién leída** de
    la base (no la que se abrió); `PacientesScreens` oculta en el formulario y en «Datos» madre, padre, sus teléfonos y
    hermanos sin pediatría; `MainShell` (`ConRegistroQueQuedo`) lleva `pacientes/{id}` **y** `pacientes/{id}/editar` de un
    absorbido al destino (`destinoDe`), reemplazando la entrada. Nueva función pura `muestraDatosDePediatria` en
    `PrivacidadDeLaFicha.kt` (antes `private veDatosDePediatria`) con su test en `PrivacidadDeLaFichaTest` (14; rojo sin el
    código: no compilaba). Verde: `./gradlew :core:data:jvmTest --tests '*PrivacidadDeLaFichaTest*'
    :features:pacientes:compileKotlinJvm :composeApp:compileKotlinWasmJs` y `./gradlew :core:data:jvmTest --rerun`
    completo (3474, 0 fallas). Sin `.sqm` nuevos. Decisiones chicas que el plan no fijaba: (a) la ficha pasa
    `registroPorHc` vacío: con fichas gemelas muestra las consultas del registro principal (las del satélite no están a su
    nombre); ocultarlas hasta elegir y mostrar las de la elegida necesita leer el grupo y la elegida, que arma T8 para
    `MainShell`: **T8 tiene que pasarle ese mapa a `PacienteDetalleViewModel`**; (b) el redireccionamiento también en
    `pacientes/{id}/editar` (sin él, guardar el formulario de un absorbido escribía sobre el id dado de baja); la ruta
    `hc/{pacienteId}/{esp}` queda para T8; (c) RF-28: la secretaria y el administrador ya no reciben consultas en la ficha
    (antes la tarjeta igual no se mostraba sin HC), ni padre/madre/hermanos en «Datos» ni en el formulario.
  - Lógica ya probada en T2 y T5; acá se conecta: `PacientesListViewModel` llama al unificador al abrir y después de traer
    turnos y carteras (cualquier rol); `PacienteDetalleViewModel` usa `consultasVisibles` y `motivosVisibles`;
    `PacientesScreens` muestra los datos personales con `datosPersonalesVisibles` y el formulario conserva los ocultos al
    guardar; `MainShell`: `pacientes/{id}` de un absorbido lleva al destino.
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*PrivacidadDeLaFichaTest*'`,
    `./gradlew :features:pacientes:compileKotlinJvm :composeApp:compileKotlinWasmJs` en verde.

- [x] **T8. Fichas gemelas en la HC.** RF-16, RF-17, RF-18, RF-18b, RF-30
  - **Hecha (2026-12-07).** `repos/EleccionDeFicha.kt` (nuevo: `abrir` → `Resolucion(principal, decision, opciones)`, olvida la
    elegida que ya no está; `elegir`; `paraLaFicha`/`observarParaLaFicha` → `RegistrosDeLaFicha`), registrado en `DataModule`;
    `Pacientes.sq` (solo consulta: `satelitesDe`); `features/hc`: `ElegirFichaScreen.kt` (selector, `FichaEnPantalla` y el
    cartel), `HistoriaClinicaScreen(fichaGemela)`, `HistoriaClinicaViewModel` y `ConsultaViewModel` con `PacientesEnUso`;
    `MainShell`: `hc/{pacienteId}/{esp}` con `ConRegistroQueQuedo` (RF-9b) y `ConFichaDeLaHc`; `PacienteDetalleViewModel` con
    `EleccionDeFicha` (pendiente de T7). Tests: `EleccionDeFichaTest` (`jvmTest`, 14): rojo sin el código (no compilaba), verde
    con `./gradlew :core:data:jvmTest --tests '*EleccionDeFichaTest*' --tests '*FichasGemelasTest*'`; `./gradlew
    :core:data:jvmTest --rerun` completo en verde (3488, 0 fallas); `:features:hc:compileKotlinJvm
    :features:pacientes:compileKotlinJvm :composeApp:compileKotlinWasmJs :especialidades:odontologia:compileKotlinJvm
    :features:turnos:compileKotlinJvm` en verde; sin `.sqm` nuevos. Decisiones chicas que el plan no fijaba: (a) la lectura
    y la escritura de la elección van en una clase de `core/data` (`EleccionDeFicha`), no en `MainShell`, para poder probarla
    con base; la elección se guarda con la HC normalizada (hepatología = clínica); (b) «olvidar» la elegida (RF-18b) es darla
    de baja (`deleted = 1`, `dirty = 0`), no un `DELETE`; se olvida al abrir la HC (la ficha del paciente solo lee, no
    escribe); (c) la ruta sigue con el id del principal y la HC se abre con el registro dueño de la ficha
    (`HistoriaClinicaScreen(registroId)`): consultas, lectura y envío van a esa ficha sin tocar `HcApiSync` (RF-17); abrir
    por un satélite o un absorbido lleva al grupo del principal; (d) «Cambiar» muestra el selector en el lugar, con «Volver»
    a la ficha que estaba; en el selector inicial «Volver» sale de la HC y apaga la señal de «nueva consulta» (que, si había,
    espera a que se elija la ficha); al redirigir un absorbido la señal sigue al registro que quedó; (e) una HC que solo
    tiene ficha en un satélite abre el satélite sin aviso (una sola opción); sin ninguna ficha se abre el principal como hoy;
    (f) la ficha del paciente lee las consultas de todo el grupo y las filtra con `registroPorHc` (sin satélites, mapa vacío:
    igual que antes); al abrirla, cada HC se trae de la web desde el registro dueño de su ficha y la que falta elegir no se
    trae; (g) `ConsultaViewModel` marca al paciente de la consulta cuando la lee y lo desmarca recién después del último
    volcado de `onCleared`; `HistoriaClinicaViewModel` marca el registro que abre (no el principal). **Limitación (duda de
    T6, no resuelta acá):** `vinculoPorDni` (odontología sin ficha guardada, HC abierta antes de que corran cartera y
    unificador, p. ej. desde la agenda) sigue mostrando el aviso de «varias fichas» con dos fichas unibles hasta que se abra
    la lista de pacientes. Resolverlo exigiría crear las copias y unir con la HC abierta (RF-30) o pedir la cartera a la web
    al navegar (fuera del plan); queda como está, lado seguro (no vincula ninguna).
  - Lógica ya probada en T2 (`FichasGemelasTest`); acá: `ElegirFichaScreen` y cartel «Este paciente tiene otras fichas en la
    web de <HC>: estás viendo la ficha N de M · Cambiar»; `MainShell` resuelve `hc/{pacienteId}/{esp}` con `fichaAAbrir` y
    guarda la elegida por médico (`dirty = 0`); `HistoriaClinicaViewModel` y `ConsultaViewModel` marcan y desmarcan
    `PacientesEnUso`.
  - Hecho cuando: `./gradlew :core:data:jvmTest --tests '*FichasGemelasTest*'`,
    `./gradlew :features:hc:compileKotlinJvm :composeApp:compileKotlinWasmJs` en verde.

- [x] **T9. Rendimiento, batería completa y lista de prueba manual.** RNF; todos los RF
  - **Hecha (2026-12-07).** `UnificadorRendimientoTest` (`jvmTest`, 1 test): base SQLite en archivo con 5000 registros
    generados (1000 grupos de dos unibles con el DNI con puntos en la cartera, 300 de tres con un alta y su consulta enviada,
    200 pares de fichas gemelas, 100 madre/hijo, 100 grupos frenados por RF-10b mitad paciente pendiente y mitad consulta sin
    ficha, 1300 sueltos, en 3 médicos); comprueba 1600 absorbidos, 200 satélites, 0 omitidos, 3200 filas en la lista del
    administrador y una segunda pasada sin cambios. Medido en la Mac (JVM 17): **primera pasada 3,4 s** (RNF < 60 s),
    **segunda 0,27 s**; 8 búsquedas (DNI con y sin puntos, prefijo «99», apellido, página y total de la lista del médico y
    del administrador) entre **1 y 22 ms** antes de unir y **1 y 4 ms** después (RNF < 1 s). El test **no pasó por rojo** por
    rendimiento (el código de T1–T8 ya cumple; el único rojo fue un error del propio test al elegir el médico de la búsqueda).
    Batería: `./gradlew :core:data:jvmTest :core:crecimiento:jvmTest :core:ui:jvmTest :especialidades:clinica:jvmTest
    --rerun` en verde (3489 + 6 + 18 + 38, 0 fallas; sin el flaky de `OdontologiaEnvioTest`) y `./gradlew
    :features:pacientes:compileKotlinJvm :features:hc:compileKotlinJvm :features:turnos:compileKotlinJvm
    :especialidades:odontologia:compileKotlinJvm :composeApp:compileKotlinWasmJs` en verde; sin `.sqm` nuevos. Decisiones
    chicas que el plan no fijaba: (a) DNI generados `99NNNNNN` (99000000 a 99004xxx), porque `99000xxx` no alcanza para 5000;
    siguen fuera del rango emitido; (b) en JVM no se mide la búsqueda **mientras** corre la limpieza (el driver JDBC en
    archivo no admite lectura concurrente con una transacción abierta sin espera configurada, y en la web las consultas van
    en fila al Web Worker): se mide antes y después, y lo concurrente queda en M8; (c) la lista de prueba manual de abajo
    queda con «Resultado: pendiente» en cada paso: la corre el usuario.
  - Tests primero: `UnificadorRendimientoTest` (`jvmTest`): 5000 registros generados (con grupos, gemelas y bloqueados);
    pasada completa < 60 s y búsqueda por DNI < 1 s.
  - Batería: `./gradlew :core:data:jvmTest :core:crecimiento:jvmTest :core:ui:jvmTest :especialidades:clinica:jvmTest` y
    `./gradlew :composeApp:compileKotlinWasmJs` en verde.
  - Escribir en este archivo la lista de prueba manual (abajo) con el resultado de cada paso.
  - Hecho cuando: todo en verde y la lista de prueba manual entregada al usuario.

- [x] **T10. Cierre: notas en otras specs y memoria.** —
  - **Hecha (2026-12-07).** Solo texto: `specs/002-hc-clinica/spec.md` (RF-37 con su texto vigente, caso límite de las dos
    carteras y P9), `specs/102-hc-odontologia-lectura/spec.md` (RF-25 y RF-27 con su texto vigente, caso límite «Dos fichas
    en la cartera con el mismo DNI»), fila de la 009 en `specs/README.md`, tabla de rangos de
    `docs/trabajo-por-historia-clinica.md` («siguiente libre: 010», estaba desactualizada en 006) y `MEMORY.md` (no existe
    `memoria/pediatria.md`). `./gradlew :core:data:jvmTest` en verde. Decisión chica: junto a cada RF modificado se copió
    el texto vigente de la 009 (la nota sola obligaba a ir a buscarlo); el caso límite de la 102 «Paciente de la cartera con
    el mismo DNI que dos pacientes de la app» (que deriva de RF-27) no lleva nota porque la tarea no lo nombra.
  - Agregar en `specs/002-hc-clinica/spec.md` la nota «[modificado por la 009: se une por DNI válido cuando es seguro]» junto
    a RF-37, su caso límite de las dos carteras y P9; en `specs/102-hc-odontologia-lectura/spec.md`, «[modificado por la
    009]» junto a RF-25, RF-27 y el caso límite «Dos fichas en la cartera con el mismo DNI» (textos en la sección «Relación
    con otras specs» de la 009). Fila de la 009 en `specs/README.md` al día. `MEMORY.md` (y `memoria/pediatria.md` si
    existe): qué quedó, satélites y `unido_a`, pendientes (sin señal, separar uniones, otra pestaña).
  - Hecho cuando: las notas están en la 002 y la 102, la fila y la memoria al día, y `git diff` solo muestra texto en esos
    archivos para esta tarea.

## Validación: correcciones pedidas por el reviewer (2026-12-07)

- [x] **C1. Pestaña «Datos» de la consulta sin padre, madre ni hermanos fuera de pediatría.** RF-26, RF-26b (D8)
  - `DatosPacienteSeccion` (la usan todas las HC por `SeccionesComunes.DATOS_PACIENTE`) mostraba madre, padre, sus
    teléfonos y hermanos sin filtrar; tras unir, `unirFichas` los completa desde la cartera de pediatría y los veía un
    médico sin pediatría. Ahora recibe las HC de la sesión (`ConsultaScreen(historiasClinicas)`, que `MainShell` pasa desde
    `contexto.especialidades`, ya filtradas por `historiasClinicasVisibles`) y muestra la ficha con
    `datosPersonalesVisibles` y los rótulos Madre/Padre/Hermanos solo con `muestraDatosDePediatria`. Es de solo lectura (los
    campos de la especialidad que se editan ahí son `paciente_extra`, no se tocan). No hay lógica nueva: la regla ya estaba
    probada en `PrivacidadDeLaFichaTest` (T2/T7). Revisado `features/*`, `especialidades/*` y `composeApp`: no hay otro lugar
    que muestre esos campos (los de desarrollo infantil y pediatría son campos propios de su HC, no los de la ficha).
- [x] **C2. La cola de odontología de un registro absorbido sale a nombre del que queda.** RF-9, RF-10
  - Al absorber, las filas `odo_envio_*` pasaban a `paciente_id = destino` con el JSON a nombre del absorbido; el motor
    reescribía, quitaba y confirmaba con ese id (envío duplicado, consulta confirmada a nombre del dado de baja, ficha que
    fallaba). Arreglo doble: `PacientesRepository.pasarExtras` reescribe `pacienteId` dentro del JSON de cada envío
    (`valorDeLaColaPara`, en `ColaOdontologia.kt`) y `enviosDeExtras` toma el paciente de la columna de la fila, no del JSON
    (cubre filas ya pasadas por la versión anterior o por el barrido). Tests: `ColaOdontologiaTest` +1 y
    `OdontologiaEnvioTest` +1 (absorber con consulta y alerta en la cola → `envios(destino)` con `pacienteId == destino`, el
    JSON también; el envío con API falsa manda una vez cada uno, la consulta confirmada queda en el destino y nada queda a
    nombre del absorbido; un segundo envío no repite pedidos); los dos en rojo antes del código.
- [x] **C3. Dar un turno a un paciente con el DNI guardado con puntos.** RF-23 (DNI normalizado)
  - `AgendaTurnosOnline.pacienteConDni` cortaba con 422 un DNI con puntos o espacios. Ahora, si no es solo dígitos, manda
    `dniNormalizado` (= `documentoParaHc`); el DNI del dispositivo no cambia. Un DNI que ya era solo dígitos se manda como
    antes (sin quitar ceros a la izquierda). Como la función es compartida, también rige para el alta y el `PUT` de la ficha
    (`guardarPacienteRemoto`), que tenían el mismo 422. Tests: `AgendaTurnosOnlinePacientesTest` +2 (con puntos → `POST`
    con «99000103» y el guardado sigue « 99.000.103 », en rojo antes del código; con letras → 422 sin pedido, cuida lo que
    no cambia).
- No se tocó el filtro del selector de turnos por médico (decisión pendiente del usuario).
- Verde: `./gradlew :core:data:jvmTest --rerun` completo (3493, 0 fallas) y `:features:pacientes:compileKotlinJvm
  :features:hc:compileKotlinJvm :features:turnos:compileKotlinJvm :especialidades:odontologia:compileKotlinJvm
  :especialidades:clinica:jvmTest :composeApp:compileKotlinWasmJs`; sin `.sqm` nuevos.

## Prueba manual (la hace el usuario; `devWeb` contra las copias locales, nunca producción)

Con pacientes de prueba ficticios creados para esto en turnos local y en las copias de pediatría, clínica y odontología, y
borrados al terminar (conteos antes/después):

Arranque: `./gradlew devWeb` (Mac; en Windows `.\gradlew devWeb`) → http://localhost:8080, con las URLs de
`local.properties`/`gradle.properties` apuntando a las copias locales. DNI ficticios `99000xxx`, nombres «PRUEBA». Antes de
empezar, anotar los conteos de `paciente` en turnos local y en cada copia de HC; al terminar, borrar lo creado y comparar.
Entre pruebas con usuarios distintos, cerrar sesión. Resultado de cada paso: lo completa el usuario (OK / falla + qué vio).

- M1. Un paciente de prueba en turnos + ficha de pediatría sin vínculo (mismo DNI, una sola fecha cargada) + alta en la app
  con ese DNI: abrir Pacientes; aparece una vez y abre siempre la misma HC (RF-3, RF-22). Incluye el alta hecha en la app que
  turnos confirma (T5b): tras volver a abrir la lista queda unida con su ficha de turnos (RF-7, RF-20).
  Resultado: pendiente.
- M2. Búsqueda «99.000.101» y «99000101» encuentran al mismo; «0» no trae nada por DNI; «. .» muestra la lista; un documento
  con letras se sigue encontrando como antes (RF-23, RF-23b). Resultado: pendiente.
- M3. Dos fichas gemelas de prueba en pediatría (y en odontología): una fila; al abrir la HC, el selector; después el
  cartel «Este paciente tiene otras fichas en la web de <HC>: estás viendo la ficha N de M · Cambiar»; consulta nueva en
  la ficha elegida, verificada en la web (RF-16 a RF-18, D3). Con «Nueva consulta» desde la agenda: espera a que se elija la
  ficha. Resultado: pendiente.
- M4. Dar de baja en la web la ficha elegida: vuelve a preguntar; con una sola, abre sin aviso (RF-18b). Resultado: pendiente.
- M5. Médico de clínica y pediatra en el mismo navegador: cada uno ve solo las consultas de su HC y su propia ficha
  elegida; el de clínica no ve padre/madre/hermanos ni en «Datos» ni en el formulario, y al guardar el formulario no se
  pierden (verificar con el pediatra) (RF-25, RF-26, RF-26b, D7, D8). También en la pestaña «Datos» **de una consulta**
  (HC general y odontología) de un paciente unido con la cartera de pediatría: el médico sin pediatría no ve Madre, Padre
  ni Hermanos; el pediatra, en una consulta de pediatría, sí (C1). Secretaria y administrador: sin consultas en la ficha
  (RF-28). Resultado: pendiente.
- M6. Abrir por una URL vieja de un registro absorbido `pacientes/{id}`, `pacientes/{id}/editar` y `hc/{id}/{esp}`: lleva al
  que quedó (RF-9b). Resultado: pendiente.
- M7. Selector de paciente al dar turno y Deudores sin repetidos (RF-22); un paciente solo local (sin número de turnos)
  aparece en el selector (T3 e). Deudores: principal y satélite en una fila con el saldo sumado. Resultado: pendiente.
- M8. Tiempo de la limpieza en la web con la base local de prueba (RNF < 60 s; referencia JVM con 5000 registros: 3,4 s) y,
  mientras corre, la lista responde a una búsqueda en menos de 1 s; ningún pendiente perdido ni duplicado (contar en la web
  de cada HC lo enviado antes/después). Resultado: pendiente.
- M9. Limitación conocida (T6/T8, no es falla): odontología sin ficha guardada abierta desde la agenda **antes** de abrir la
  lista de pacientes, con dos fichas unibles del mismo DNI, muestra el aviso de «varias fichas»; después de abrir la lista,
  el selector. Confirmar que se ve así y decidir si alcanza. Resultado: pendiente.
