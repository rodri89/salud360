# Tareas 107 — Lo que ve el médico según su perfil

Plan: [plan.md](plan.md). Todo en este repo (ninguna tarea fuera). Requiere la 106 terminada. Una tarea por vez, tests
primero, todo en verde al cerrarla.

- [x] **T1. Configuración por HC: `ConfigHcRepository` con código y envoltorio `ConfigsHc` (core:data, DataModule).** RF-1 a RF-3
  - Hecho cuando: `ConfigHcRepositoryOdontologiaTest` (rojo → verde) y `./gradlew :core:data:jvmTest --rerun` en verde con
    `ConfigHcRepositoryTest` y `EstadoConfigTest` de clínica sin cambios.
  - Hecha (2026-12-10, sin commit): `ConfigHcRepository(db, api, codigoHc = clinica, nombreHc)` guarda/lee la fila de su
    código y nombra la HC en «Sin conexión con la …» / «Este entorno no tiene configurada la …» (clínica, mismos textos).
    `ConfigsHc(db, porHc)` (mismo archivo; `get`, `deHc` sin URL = sin conexión nombrando la HC) en `DataModule`: clínica
    siempre (la misma instancia del `single`), odontología con `ConfigHcApiRemota` sobre su cliente solo con URL.
    `ConfigHcRepositoryOdontologiaTest` 9 (rojo: no compilaba). `core:data` 3366 / 0 (`ConfigHcRepositoryTest` 14 y
    `EstadoConfigTest` 7 sin cambios), clínica 38 / 0; compilan `:core:data:compileKotlinWasmJs` y `:features:hc:compileKotlinJvm`.
- [x] **T2. `armarDefinicionOdontologia` y catálogo de odontología (puro).** RF-4, RF-10, RF-11, RF-30, RF-31
  - Hecho cuando: `DefinicionOdontologiaTest` (rojo → verde) en `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-10, sin commit): `odontologia/DefinicionOdontologia.kt`. `armarDefinicionOdontologia(catalogo, perfil)` →
    `DefinicionArmada` (la de clínica): los tipos de la base (hoy `consulta`, con la pestaña de datos del paciente, **sin
    grupos**: la pantalla de siempre) con las secciones del perfil de tipo `control` de todas las pestañas, en orden, una vez
    (la primera, con ese nombre), solo las que el catálogo conoce; las demás en `desconocidas`. La definición tiene **solo**
    esas secciones, con el nombre del perfil (RF-11); sin perfil, ninguna. `resolverDefinicionOdontologia(catalogo, estado)` →
    `DefinicionResuelta` (`porPerfil = true`, `sinPerfil`, `primeraVezSinConexion`, `desconocidas`); la primera vez sin
    configuración, también sin secciones. El catálogo es el `catalogoHcOdontologia` de la 106 (sin cambios);
    `CatalogoOdontologiaTest` +1 lo arma con él. `DefinicionOdontologiaTest` 9 (rojo: no compilaba). `core:data` 3375 / 0,
    clínica 38 / 0, odontología 170 / 0.
  - Para T3/T4/T5: sin grupos, `DefinicionResuelta.tiposNuevos` da vacío con `porPerfil = true` y `seccionesDelPerfil(def)`
    también (miran `grupos`): usar `tipo.secciones` (o ajustar ahí) para «Nueva consulta» y Configuración.
- [x] **T3. `DefinicionesHc` por código, `CatalogoHc.muestraFueraDelPerfil`, contribución de odontología con su catálogo y
  `ConsultaViewModel` sin lo de afuera.** RF-5, RF-10, RF-11, RF-12, RF-31
  - Hecho cuando: `:core:data:jvmTest --rerun` y `:especialidades:odontologia:jvmTest --rerun` en verde,
    `DefinicionHcGeneralTest` igual, compilan `:features:hc:compileKotlinJvm` y `-Pentorno=dev :composeApp:compileKotlinWasmJs`.
  - Hecha (2026-12-11, sin commit): `CatalogoHc.muestraFueraDelPerfil` (al final, `true` por defecto; odontología `false`).
    `EspecialidadContribution.armador` / `EspecialidadRegistry.armador` (`ArmadorDeDefinicion`, al final, por defecto null =
    `resolverDefinicion` de clínica); `HcModule` los registra. `DefinicionesHc(registry, ConfigsHc)`: `catalogo(codigo)`,
    `estatica`, `resolver` por código con su armador y `configs.deHc(codigo)` (clínica: la misma instancia de siempre).
    `odontologiaContribution` con `catalogo = catalogoHcOdontologia` y `armador = ::resolverDefinicionOdontologia`.
    `ConsultaViewModel` no lee lo de afuera si `muestraFueraDelPerfil` es false. Para no perder «Nueva consulta» ni
    Configuración → Secciones (aviso de la T2): `DefinicionResuelta.tiposSinGrupos` (al final, `false` por defecto; lo pone
    `resolverDefinicionOdontologia`: con perfil se ofrece `consulta` aunque no tenga grupos, RF-13) y `seccionesDelPerfil` sin
    ningún grupo usa las secciones de los tipos (en clínica da lo mismo: sus tipos sin grupos no tienen secciones).
    **Decisión fuera del plan:** odontología sin URL en el entorno (release hoy no la tiene) queda con la definición fija de
    siempre (la 101), no con «la primera vez hace falta conexión» y sin secciones; clínica sin URL, como hoy.
    Tests: `DefinicionesHcOdontologiaTest` 7 (nuevo, `especialidades/odontologia/src/jvmTest`; rojo: no compilaba),
    `DefinicionOdontologiaTest` +2 (rojo: 2 fallas), `OdontologiaDefinicionTest` actualizado (ahora hay catálogo).
    `core:data` 3377 / 0 (`DefinicionHcGeneralTest` sin cambios), clínica 38 / 0, odontología 177 / 0; compilan
    `:features:hc:compileKotlinJvm`, `:features:hc:compileKotlinWasmJs`, `:especialidades:odontologia:compileKotlinWasmJs` y
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`. Sin cambios en `AppDi.kt` (`ConfigsHc` ya estaba en `DataModule`).
  - Pendiente para T4/T5 (no es de la T3): el aviso sin perfil sigue con el texto de clínica («no podés cargar consultas
    nuevas…», RF-30); `VistaSoloLecturaOdontologia` (vista sin consulta de la 102) sigue mostrando las cinco secciones: el plan
    no la nombra y RF-10/RF-11 la incluyen.
- [x] **T4. «Nueva consulta» y médico sin perfil (reglas puras + `EscrituraDeLaHcOdontologia`).** RF-13, RF-30, RF-31, RF-32
  - Hecho cuando: `PerfilEnLaConsultaTest` (rojo → verde) en `:core:data:jvmTest --rerun` y
    `:especialidades:odontologia:jvmTest --rerun` en verde.
  - Sumado a la T4 (pedido del coordinador, 2026-12-11): la vista sin consulta de la 102 (`VistaSoloLecturaOdontologia`), que el
    plan no asignaba y RF-10/RF-11/RF-31 incluyen: solo las secciones del perfil; sin perfil, ninguna y el aviso.
  - Hecha (2026-12-11, sin commit): `odontologia/PerfilEnLaConsulta.kt` (puro): `queHaceNuevaConsultaPorPerfil(resuelta)` →
    `CREAR` (con perfil aunque no tenga secciones editables ni que la app sepa mostrar, RF-13; definición fija, como hoy), `AVISO`
    (odontología sin perfil o sin la configuración la primera vez: el botón está, no crea nada y abre la vista sin consulta con el
    aviso, RF-32) o `NO_SE_OFRECE` (clínica sin perfil, como hoy); `textoSinPerfil(resuelta, LugarDelAviso, soloLectura)` (RF-30:
    en odontología «…se ven sin secciones»; clínica con sus textos de siempre) con `TITULO_SIN_PERFIL`;
    `seccionesDeLaVistaSinConsulta(resuelta)`. `DefinicionResuelta.muestraFueraDelPerfil` (al final, `true` por defecto;
    `resolverDefinicionOdontologia` copia el del catálogo). `HistoriaClinicaViewModel.nuevaConsultaPropia` corta antes de la
    escritura si no es `CREAR` (también al llegar con «nueva consulta» desde la agenda); `HistoriaClinicaScreen` muestra el botón
    con `AVISO` y usa `textoSinPerfil`; `ConsultaScreen` también. `VistaSinConsulta` (features/hc) recibe la `DefinicionResuelta`
    y `VistaSoloLecturaOdontologia` dibuja esas secciones (con su nombre) y los avisos de sin perfil y de primera vez.
    Tests: `PerfilEnLaConsultaTest` 14 (rojo: no compilaba), `DefinicionesHcOdontologiaTest` +3. `core:data` 3391 / 0, clínica
    38 / 0, odontología 180 / 0; compilan `:features:hc` jvm/wasmJs, `:especialidades:odontologia` jvm/wasmJs y
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`.
  - Decisiones fuera del plan: (1) la regla se aplica en `HistoriaClinicaViewModel` con la definición ya resuelta, no dentro de
    `EscrituraDeLaHcOdontologia` (que no conoce la configuración; no se le agregó para no volver a pedirla); `EscrituraDeLaHc` sin
    cambios. (2) La primera vez sin configuración también es `AVISO` (no hay perfil con qué armar la consulta; aviso de RF-3).
    (3) Las ocultas del médico todavía no se aplican en la vista sin consulta: van con la T5.
- [x] **T5. Ocultar secciones por perfil en Configuración y en el modal de la primera consulta.** RF-40 a RF-44
  - Hecho cuando: casos nuevos de ocultas en `PerfilEnLaConsultaTest` en verde, `PreguntaSeccionesTest` igual,
    `:core:data:jvmTest --rerun` en verde y compila `:features:hc:compileKotlinJvm`.
  - Hecha (2026-12-11, sin commit): `odontologia/PerfilEnLaConsulta.kt` suma `seccionesParaElegir(resuelta)` (las del perfil, en
    su orden y con sus nombres; sin perfil, sin la configuración o sin definición por perfil, ninguna: aviso en Configuración y sin
    modal, RF-43) y `seccionesVisiblesDelPerfil(resuelta, ocultas)` (las del perfil menos las ocultas; lo de afuera nunca aparece ni
    se poda, RF-42; ids `odo_*` sin traducir, RF-44). `seccionesDeLaVistaSinConsulta(resuelta, ocultas = ∅)`: con perfil aplica las
    ocultas; con la definición fija, las cinco como hoy. Pantallas: `ConfigSeccionesHcViewModel.secciones` usa
    `seccionesParaElegir` con perfil (en clínica da lo mismo que antes); `ConsultaScreen` elige el modal con `seccionesParaElegir`
    solo si la HC no muestra lo de afuera (odontología; clínica y las demás con `seccionesConfigurables` como siempre); «Mostrar
    todas» y los avisos de sin perfil y primera vez ya los daba la rama `porPerfil` (T3). La consulta ya aplicaba las ocultas
    (`ConsultaViewModel.seccionesVisibles` sin grupos filtra los tipos, que con perfil son las del perfil). Vista sin consulta:
    `VistaSinConsulta` suma `ocultas` (cambio de firma, solo la usa odontología) y `HistoriaClinicaViewModel.seccionesOcultas`
    (la preferencia `secciones_ocultas_<código>`).
    Tests: `PerfilEnLaConsultaTest` +11 (25; rojo: no compilaba). `core:data` 3402 / 0 (`PreguntaSeccionesTest` 5,
    `DefinicionHcGeneralTest` 44, `EstadoConfigTest` 7, `ConfigHcRepositoryTest` 14 sin cambios), clínica 38 / 0, odontología
    180 / 0; compilan `-Pentorno=dev` `:features:hc` jvm/wasmJs, `:especialidades:odontologia` jvm/wasmJs y `:composeApp:compileKotlinWasmJs`.
  - Decisión fuera del plan: la vista sin consulta con la definición fija (sin URL de odontología; hoy no se abre en ese caso)
    no aplica las ocultas, como hoy.
- [x] **T6. Envíos de secciones que no se ven: reglas puras del contador.** RF-20 a RF-25, RF-33
  - Hecho cuando: `EnviosQueNoSeVenTest` (rojo → verde) en `:core:data:jvmTest --rerun`.
  - Hecha (2026-12-11, sin commit): `odontologia/EnviosQueNoSeVen.kt` (puro). `seccionDelEnvio(accion)` → id `odo_*` del catálogo
    (el completado de la ficha, con la alerta como en la 104; alta de consulta y de ficha, ninguna). `enviosParaElContador(envios,
    visibles)`: solo rechazados o en conflicto que no se resuelven desde una sección a la vista, **uno por dato** (el de estado más
    importante, en el orden de su primer envío); lo pendiente, enviándose, en espera o descartado solo se cuenta (RF-20, RF-24).
    `DatoDelEnvio` (fila del plan, del trabajo, radiografía, consulta) y `descripcionDelEnvio(envio, fila)` (RF-22: «Alerta médica»,
    «Odontograma», título o nombre del archivo, «dd/mm/aaaa · texto», trabajo con «Debe …» y «Haber …» en `montoParaMostrar`,
    «Consulta del <fecha>», «Ficha del paciente»; sin la fila, con los datos del envío). `listaDelContador(envios, resuelta, ocultas,
    catalogo, enVistaSinConsulta, datoDe)` → `EnvioQueNoSeVe` (nombre por defecto del catálogo, dato, motivo = `textoDelEstado`,
    acciones = `accionesDeEnvio`); vacía en la vista sin consulta (RF-25) y con la definición fija; sin perfil o primera vez, todo
    entra (RF-33). `abreLaListaDelContador(lista)` (RF-24: vacía = como hoy, y se cierra al vaciarse). Las acciones las hace T7 con
    `clavesDeLaAccion` del dato, como desde la fila. Caso límite del paciente sin consultas listadas: nada sale ni se borra
    (lo rechazado no está en `planDeEnvio`; test).
    Tests: `EnviosQueNoSeVenTest` 24 (rojo: no compilaba). `core:data` 3426 / 0, clínica 38 / 0, odontología 180 / 0; compilan
    `:core:data:compileKotlinWasmJs` y `-Pentorno=dev :composeApp:compileKotlinWasmJs`.
  - Decisiones fuera del plan: (1) un elemento por dato, no por envío (las acciones de la 104 van por dato). (2) El alta de una
    consulta entra si nada de lo que cuelga de ella se ve; la de la ficha, si nada de sus consultas se ve (si no, se resuelven
    desde esa fila, RF-16/RF-77 de la 104). (3) El completado de la ficha cuenta como de la alerta (donde lo muestra la 104).
    (4) Sin datos para describir: «Consulta», «Radiografía», «Plan de Tratamiento» o «Trabajo Realizado».
- [x] **T7. Lista del contador en la cabecera (`EscrituraDeLaHc` con método por defecto, `ConsultaScreen`, composable de
  odontología).** RF-21, RF-23, RF-24, RF-25, RF-33
  - Hecho cuando: `:especialidades:odontologia:jvmTest --rerun` en verde y compilan `:features:hc:compileKotlinJvm`,
    `-Pentorno=dev :composeApp:compileKotlinWasmJs`, `compileAndroidMain`, `compileKotlinIosSimulatorArm64`.
  - Hecha (2026-12-11, sin commit): `EscrituraDeLaHc` suma `observarEnviosQueNoSeVen(pacienteId, resuelta, ocultas)` (por defecto
    `flowOf(emptyList())`) y `@Composable ListaDelContador(pacienteId, medicoId, lista, alCerrar)` (por defecto, nada): las demás HC
    igual. `ConsultaScreen` observa la lista con la `resuelta` y las ocultas del médico (`seccionesOcultasDe`), hace clicable el chip
    de envíos solo si `abreLaListaDelContador` (RF-24) y la cierra al vaciarse; la vista sin consulta no tiene contador ni lista
    (RF-25: no pasa por `ConsultaScreen`). Odontología, `ListaDelContador.kt`: `FilasDelPaciente` y `datoDelEnvio` (la fila del plan,
    del trabajo, la radiografía o la consulta en el dispositivo; baja, alerta, odontograma o ficha → null y describe lo que lleva el
    envío), `enviosQueNoSeVenDelPaciente` (`listaDelContador` con el catálogo de la app) y el diálogo `ListaDelContadorOdontologia`
    (sección, dato, motivo y botones, un toque a la vez). `EscrituraDeLaHcOdontologia` los implementa (sin backend o sin definición
    por perfil, vacía) con `hc: HcRepository` nuevo (consultas del paciente, `Odontologia.kt` lo pasa) y hace las acciones con
    `AccionesDeEnvioOdontologia.hacer(accion, pacienteId, medicoId, datoId, envios)` (nuevo; el de la fila delega ahí):
    `clavesDeLaAccion(item.datoId, …)` como desde la fila; «Ver lo de la web» descarta y relee sin mostrar nada (RF-23).
    Tests: `ListaDelContadorTest` 5 (rojo: no compilaba). odontología 185 / 0, `core:data` 3426 / 0, clínica 38 / 0; compilan
    `-Pentorno=dev` `:features:hc` jvm/wasmJs, `:especialidades:odontologia:compileKotlinWasmJs`, `:composeApp:compileKotlinWasmJs`,
    `:composeApp:compileAndroidMain` y `:composeApp:compileKotlinIosSimulatorArm64`.
  - Decisiones fuera del plan: (1) el médico de la relectura es el de la consulta (como `rememberEntorno`). (2) Título y ayuda del
    diálogo («Envíos de secciones que no se ven», «Estos datos son de secciones que no están en tu perfil o que ocultaste.
    Resolvelos desde acá.») y botón «Cerrar»: la spec no los fija. (3) El chip solo es clicable con la lista no vacía (sin
    lista, como hoy).
- [x] **T8. Cierre: batería, prueba manual y memoria.** Todos
  - Hecho cuando: `:core:data`, `:especialidades:clinica`, `:especialidades:odontologia`, `:core:ui` con `jvmTest --rerun`
    en verde; lista de prueba manual del plan §6 lista para el usuario; `memoria/odontologia.md` al día.
  - Hecha (2026-12-11, sin commit): `./gradlew :core:data:jvmTest --rerun :especialidades:clinica:jvmTest --rerun
    :especialidades:odontologia:jvmTest --rerun :core:ui:jvmTest --rerun --continue`, una sola corrida, sin fallas (tampoco
    los dos inestables conocidos): `core:data` 3426 / 0, clínica 38 / 0, odontología 185 / 0, `core:ui` 18 / 0. La 107 no
    toca la copia A (la tarea no pide su suite Unit; no se corrió). Sin cambios de código desde la T7 (sus compilaciones
    web/Android/iOS siguen valiendo). **Spec 107 implementada; falta la prueba manual del usuario** (lista de abajo).
  - **(2026-12-11) Reemplazada por la prueba manual conjunta 106 + 107 + 105 en [105 tasks.md](../105-hc-odontologia-ortodoncia/tasks.md), T10** (ya con la 105: las secciones nuevas no dicen «Requiere actualizar la app»). Queda como referencia.
  - **Lista de prueba manual (usuario)** — `./gradlew devWeb` contra la copia local (MAMP: turnos y la API de odontología de A
    en `salud360-api`, con la 106), como el médico de prueba de odontología (vinculado, licencia vigente; ver la memoria) salvo
    donde se dice. Los perfiles se arman como administrador en Config → «Perfiles HC» → Odontología (106). Anotar ✅/❌.
    1. **Perfil reordenado y renombrado (RF-1, RF-10, RF-11, RF-5).** Asignarle un perfil con tres secciones de las cinco de la
       101, en otro orden y con una renombrada. Como el médico, abrir una consulta: cabecera y datos del paciente como hoy y
       debajo solo esas tres, en ese orden y con esos nombres; la vista sin consulta (sin ficha o «Nueva consulta» sin crear)
       muestra las mismas.
       - a. Sin conexión (DevTools → Offline o API de A apagada) y recargar: sigue igual (lo último recibido, RF-2).
       - b. Navegador limpio (otra ventana privada) y sin conexión: aviso de que la primera vez hace falta conexión, con el
         motivo, sin secciones (RF-3); «Nueva consulta» no crea nada y muestra el aviso.
       - c. Perfil con una de las cuatro nuevas (p. ej. «Ortodoncia»): se omite y sale una vez por sesión el aviso de
         actualizar la app (RF-4; se arregla con la 105).
    2. **Lo de afuera no se ve (RF-11).** Paciente con datos en una sección que no está en el perfil (p. ej. alerta médica
       cargada en la web): no aparece en la consulta, en la vista sin consulta ni al final «solo lectura» (como clínica).
       Sumarla al perfil en el panel y volver a abrir la consulta: aparece con lo último traído.
    3. **Configuración → «Secciones de la historia clínica» (RF-40 a RF-44).** Odontología lista las secciones del perfil
       (nombres y orden del perfil). Ocultar una: desaparece de la consulta y de la vista sin consulta. «Mostrar todas»: vuelve.
       Ocultar una, quitarla del perfil y reponerla: vuelve oculta. Con una preferencia de ocultas de antes (ids `odo_*`), se
       respeta. Navegador limpio con perfil: la primera consulta muestra el modal con las secciones del perfil.
    4. **Contador con envíos de secciones que no se ven (RF-20 a RF-25).** Dejar un envío rechazado o en conflicto (como en la
       104, lista de T24 pasos 5 y 6: paciente fuera de cartera, o odontograma cambiado en la web desde otra pestaña) en una
       sección; después quitarla del perfil (o ocultarla). En una consulta del paciente, tocar el chip de envíos de la
       cabecera: se abre «Envíos de secciones que no se ven» con el nombre por defecto de la sección, el dato (RF-22: «Alerta
       médica», «Odontograma», título o archivo de la radiografía, fecha y texto del plan, fecha/texto/«Debe»/«Haber» del
       trabajo) y el motivo. Probar las cuatro acciones: «Reintentar» y «Descartar» en un rechazo; «Ver lo de la web» (descarta,
       relee y no muestra el dato) y «Enviar igual» en un conflicto. Al vaciarse, la lista se cierra. Sin envíos así, tocar el
       chip no hace nada distinto de hoy (los pendientes solo se cuentan). En la vista sin consulta no hay contador ni lista.
       Reponer la sección: el envío se resuelve desde su fila y ya no está en la lista.
    5. **Perfil sin secciones editables (RF-13).** Perfil solo con secciones nuevas (p. ej. Historia médica): «Nueva consulta»
       crea la consulta (sin secciones que mostrar hasta la 105).
    6. **Médico sin perfil (RF-30 a RF-33).** Quitarle el perfil en el panel. Como el médico: «Falta que el administrador te
       asigne un perfil» arriba de la HC y en cada consulta; las consultas se abren sin ninguna sección; «Nueva consulta» está,
       no crea nada (ni consulta ni ficha: verificarlo en la web de A y en la lista de consultas) y muestra el aviso; en
       Configuración, el aviso en lugar de la lista y sin modal. Con un envío rechazado, el chip abre la lista con todo (RF-33).
    7. **Sin URL de odontología (decisión del usuario, 2026-12-11).** Comentar a mano, solo para esta prueba, la línea
       `salud360.entorno.dev.hc.odontologia` de `gradle.properties` (un `-P` vacío no la pisa) y `devWeb`: la HC de odontología
       como hoy (definición fija de la 101, cinco secciones, sin avisos de perfil ni de primera vez). Restaurar la línea.
    8. **Clínica igual (RNF-2).** Médico de clínica: Configuración → Secciones, el modal de la primera consulta y una consulta
       (con lo de fuera del perfil al final en solo lectura y el aviso sin perfil de siempre), iguales que antes.
    - Al terminar: reasignar al médico de prueba «Odontología general» (R-2 de la 106) y restaurar lo que se haya tocado en A
      para forzar rechazos/conflictos (como en la 104).
