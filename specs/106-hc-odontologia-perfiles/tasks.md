# Tareas 106 — Perfiles HC de odontología: servidor y panel

Plan: [plan.md](plan.md). **[A]** = fuera de este repo (copia A del Laravel de odontología, rama `salud360-api`, commit
local, **sin push ni producción**). Una tarea por vez, tests primero, todo en verde al cerrarla.

- [x] **T1. [A] `.gitignore` de volcados antes de cualquier commit en A.** RNF-6
  - Hecho cuando: `database/*.sql` está en el `.gitignore` de A, `git check-ignore -v` lo confirma para el volcado sin
    seguir, `git status` no lo muestra y el commit local solo tiene el `.gitignore` (contenido del volcado sin abrir).
  - Hecha (2026-12-10): A en `salud360-api`, regla `/database/*.sql` (línea 21); `git check-ignore -v` la confirma para el
    único volcado sin seguir, `git status` limpio; commit local `14e1f81` (solo `.gitignore`, autor rodri89, sin push).
    Ningún `.sql` de `database/` estaba seguido. `:core:data:jvmTest --rerun` en verde (3315, 0 fallos).
- [x] **T2. [A] Migración de las tablas de perfiles y reglas puras `PerfilesReglas`.** RF-1, RF-10, RF-11, RF-16, RF-41, RF-43 a RF-47
  - Hecho cuando: `Salud360PerfilesReglasTest` pasa de rojo a verde y la suite Unit de A está en verde; la migración se
    probó en una base descartable (migrar, `migrate:status`, rollback, borrar) y corrió sola con `--path` en
    `hc_odontologia`; foto de las demás tablas igual antes y después.
  - Hecha (2026-12-10): commit local `f1c2cd5` en A (sin push). `Salud360PerfilesReglasTest` 36 (rojo: 36 errores sin la
    clase → verde); Unit 480 / 799. Migración `2026_12_10_000000_create_salud360_perfiles_tables.php` probada en
    `salud360_106_descartable` (migrar, status, `ON DUPLICATE KEY` = una fila, `unique(nombre)` rechaza «ORTODÓNCIA» ante
    «Ortodoncia», rollback, borrada) y aplicada sola con `--path` en `hc_odontologia` (batch 18; tablas vacías). Foto
    igual salvo la fila nueva de `migrations`. `:core:data:jvmTest --rerun` 3315 / 0.
- [x] **T3. [A] Rutas de configuración del administrador (catálogo, perfiles, asignaciones) y `GET config` del médico.** RF-1, RF-10 a RF-19, RF-25, RF-27, RF-28
  - Hecho cuando: tests Unit nuevos en verde y curl contra la copia local de cada caso (alta, cambio, copia, borrar con
    médicos 409, validación 422, no administrador 403, médico pide `config`); datos de prueba limpiados por id y base igual
    a la foto salvo las tablas nuevas.
  - Hecha (2026-12-10): commit local `c1cf808` en A (sin push). `PerfilesAdminReglas` (resúmenes por nombre con médicos,
    asignaciones vinculado/no vinculado con `perfil_web` y `motivo` `medico_duplicado`, cuerpo del PUT, número de médico,
    `config` del médico), `PerfilesService` (reemplazo entero con `lockForUpdate`, `unique(nombre)` en carrera → 422,
    borrar con sus secciones, asignar con `ON DUPLICATE KEY` y origen `admin`; quitar deja la fila sin perfil),
    `PerfilesController` y 9 rutas (8 de `salud360:admin`, `GET config` en `salud360`). `Salud360PerfilesRutasTest` 29
    (rojo: 29 errores sin la clase → verde); Unit 509 / 852. Curl contra la copia local: 46/46 (401, 403 médico en rutas del
    admin y admin en `config`, catálogo, alta, 422 de cada regla y cuerpo no objeto, cambio, 404, copia, asignar a no
    vinculado, 409 con médicos, 422/404 del PUT de asignación, vinculado con perfil de la web, `config` con perfil / null,
    licencia vencida 403, borrar, CORS). Limpieza por id (perfiles 1 y 2, fila del 43), AUTO_INCREMENT de las tablas nuevas
    en 1, user 3 y licencia 1 restaurados exactos, tokens de turnos borrados (AI 52), caché de sesiones de la prueba
    borrada; foto igual (solo el `CHECKSUM` inestable de `odontogramas`; su hash igual). `:core:data:jvmTest --rerun` 3315 / 0.
- [x] **T4. [A] Carga inicial y asignación automática; documentación.** RF-40 a RF-48
  - Hecho cuando: tests Unit en verde (carga idempotente, perfil web 1/2/otro, inicial borrado/renombrado, quitado por el
    admin, vinculado dos veces, solo pedidos autorizados: 403 `licencia_vencida` no escribe); curl con el médico de
    prueba; `md/API_SALUD360_ODONTOLOGIA.md` con «Perfiles HC» y la excepción a 102 RF-7; restauración exacta.
  - Hecha (2026-12-10): commit local `87ffa12` en A (sin push). `PerfilesAutomaticosService` (`cargaInicial`: marca
    `perfiles_iniciales` escrita primero con `insertOrIgnore` en la misma transacción, iniciales con `nombreLibre`,
    asignación por `asignacionesDeCarga` con origen `carga`; `asignarAutomatica`: solo sin fila, iniciales con
    `sharedLock`, `debeAsignar`, `insertOrIgnore` con origen `automatica`; `alAutorizar`: carga y, si hay médico,
    asignación; un error de la base va al log y no corta el pedido, y sin carga no se asigna). El middleware `salud360`
    lo llama solo tras `validar` = true (médico y administrador: la carga corre también en el primer pedido del admin).
    `Salud360PerfilesAutomaticosTest` 22 (SQLite en memoria con la migración de la 106 y `TobbAuthService` simulado;
    rojo: 22 errores sin la clase → verde); Unit 531 / 929. Curl contra la copia local 27/27 (401 sin token y token
    inválido, 403 no vinculado, licencia vencida y vinculado dos veces sin escribir nada; perfil web 3 → carga sin fila;
    1 → Ortodoncia `automatica`; quitado por el admin sigue sin perfil; carga no repetida; inicial renombrado se asigna;
    borrado → sin perfil con marca, no se recrea; 2 → Odontología general; licencia vencida sin fila) + fase 2 (primer
    pedido del admin hace la carga y asigna con origen `carga`). Restauración: las 4 tablas nuevas vacías con
    AUTO_INCREMENT 1 (incluida la marca de la carga, para que la prueba manual del §6 la vea correr), users 2 y 3 y
    licencia 1 exactos, tokens borrados (AI 52), los 8 archivos de caché de la prueba borrados; foto igual (solo el
    `CHECKSUM` inestable de `odontogramas`, hash igual). `md/API_SALUD360_ODONTOLOGIA.md`: sección «Perfiles HC» y
    excepción a 102 RF-7. `:core:data:jvmTest --rerun` 3315 / 0.
- [x] **T5. Repositorio de perfiles por HC y envoltorio `PerfilesHcRepos` (core:data, DataModule).** RF-20, RF-25, RF-28
  - Hecho cuando: `PerfilesHcReposTest` (rojo → verde) y `./gradlew :core:data:jvmTest --rerun` en verde, con los tests de
    clínica del plan §5 sin cambios.
  - Hecha (2026-12-10, sin commit): `PerfilesHcRepository(cliente, codigoHc = clinica, nombreHc = "historia clínica general")`
    (el nombre solo cambia el mensaje sin URL; clínica igual) y `PerfilesHcRepos(porHc)` con `get(codigo)` en el mismo archivo.
    `DataModule`: `single { PerfilesHcRepos }` con clínica = la misma instancia del `single { PerfilesHcRepository }` de siempre
    (mismo aviso de asignaciones) y odontología con su cliente, cada una solo con URL en el entorno. `PerfilesHcReposTest` 6
    (rojo: no compilaba sin la clase → verde; `dataModule` real con dos `HttpServer` locales). `:core:data:jvmTest --rerun`
    3321 / 0 (los 8 de clínica del plan §5 en verde: 14, 20, 9, 7, 44, 7, 14, 5); `:especialidades:clinica:jvmTest --rerun`
    38 / 0; `:features:admin:compileKotlinJvm` y `:core:data:compileKotlinWasmJs` ok.
- [x] **T6. Reglas puras del panel: validación de odontología, asignables y perfil web por HC, aviso de alta.** RF-10, RF-11, RF-13, RF-20, RF-26, RF-26b
  - Hecho cuando: `PerfilOdontologiaValidacionTest` y `PanelPerfilesTest` (rojo → verde) y `./gradlew :core:data:jvmTest
    --rerun` en verde (clínica igual).
  - Hecha (2026-12-10, sin commit): `validarPerfil(..., reglas = ReglasPerfilClinica)` y `ReglasPerfil` (sealed:
    `ReglasPerfilClinica`, `ReglasPerfilOdontologia`) en `PerfilValidacion.kt`: `pestaniaUnica`, `tipos`, `editaPestanias`,
    `eligeTipos` (para el editor de T7) y `perfilVacio()` (clínica: «Pestaña 1» como hoy; odontología: «Consulta»).
    Odontología: más de una pestaña corta con el error de la web, el nombre de la pestaña no se valida, sección solo en
    Consulta (con Telemedicina o sin tipo, error en `pestanias.0.secciones.N`), textos de repetida/sin secciones como la
    web. `medicosParaAsignar(..., codigoHc = clinica)`. `hcgeneral/PanelPerfiles.kt`: `historiasDelPanel`,
    `etiquetaDeHcDelPanel`, `reglasDePerfil`, `textoPerfilWeb` («Perfil en la web: …»; clínica 2 → Hepatología, 1/5/9 →
    Clínica general, spec 001 RF-32), `AsignacionDelAlta`, `AvisoDeAlta`, `avisoDeAlta` (solo clínica: textos de siempre).
    KDoc de `AsignacionPerfil.perfilWeb`. Tests: `PerfilOdontologiaValidacionTest` 13 y `PanelPerfilesTest` 14 (rojo: no
    compilaban → verde). `:core:data:jvmTest --rerun` 3348 / 0 (1.ª corrida: 1 falla de `OdontologiaEnvioTest`
    `UncaughtExceptionsBeforeTest`, la inestable ya anotada; verde al repetir); los 8 de clínica del §5 en verde (14, 20, 9,
    7, 44, 7, 14, 5); `:especialidades:clinica:jvmTest --rerun` 38 / 0; `:features:admin:compileKotlinJvm` y
    `:core:data:compileKotlinWasmJs` ok.
- [x] **T7. Panel por historia clínica (`features/admin`, `AppDi.kt`): selector de HC, editor sin pestañas/tipos para
  odontología, alta y ficha con un perfil por HC, envoltorio `CatalogosHc`.** RF-3, RF-12, RF-13, RF-17 a RF-20, RF-26, RF-26b
  - Hecho cuando: compilan `:features:admin:compileKotlinJvm` y `-Pentorno=dev :composeApp:compileKotlinWasmJs`,
    `compileAndroidMain` y `compileKotlinIosSimulatorArm64`; `:core:data:jvmTest --rerun` en verde.
  - Hecha (2026-12-10, sin commit): `CatalogosHc(porHc)` (core/model, junto a `CatalogoHc`) registrado en `AppDi.kt` con clínica y
    `catalogoHcOdontologia` (nuevo en `Odontologia.kt`: las 5 secciones que la app sabe mostrar; las 4 de la 105 salen «Requiere
    actualizar la app», RF-3), sin tocar el `single<CatalogoHc>`. `PerfilesHcViewModel(PerfilesHcRepos, CatalogosHc, AdminRepository)`:
    estado `PerfilesDeHc` por HC (catálogo, perfiles, asignaciones, mensaje y sin conexión propios), `historias`/`hc`/`elegirHc`,
    `medicosDe(codigo)`, `asignar(codigo, …)`, editor con `codigoHc` y sus `ReglasPerfil` (pestañas y tipos ignorados en
    odontología), recarga por HC al cambiar asignaciones. Pantalla: selector «Historia clínica» (solo con más de una), textos
    con el nombre de la HC (clínica, idénticos), editor de odontología con una tarjeta «Secciones» sin nombre de pestaña, flechas,
    «Agregar pestaña», tipos ni «Mover a otra pestaña»; lista de médicos con `textoNoVinculado` y el perfil de la web (solo
    odontología). Alta y ficha: un selector por HC con perfiles del médico (`PerfilDeHc`); `crearUsuario(..., perfiles)` asigna
    cada uno y avisa con `avisoDeAlta` (RF-26b). Motivo `medico_duplicado`: la spec lo pide en el panel (caso límite de RF-47),
    así que `AsignacionPerfil.motivo` y `HcAsignacionDto.motivo` (al final, null por defecto) y `MedicoAsignable.perfilWeb/motivo`.
    Puras nuevas en `PanelPerfiles.kt`: `historiasConPerfiles`, `historiasDelSelector` (sin ninguna configurada, clínica como hoy),
    `historiasConPerfilDelMedico`, `nombreDeHcEnMensajes`, `textoNoVinculado`, `perfilWebEnElPanel`; `PerfilesHcRepos.deHc` (sin URL,
    uno sin cliente que dice «Este entorno no tiene configurada la …», RF-18). Tests (rojo: no compilaban → verde): `PanelPerfilesTest`
    21 (+7), `PerfilesHcReposTest` 8 (+2), `CatalogoOdontologiaTest` 2 (nuevo, odontología); `AsignacionesMedicosTest` con
    `perfilWeb = 2` en la expectativa (compara el `data class` entero). `:core:data:jvmTest --rerun` 3357 / 0 (los 8 de clínica del
    §5 en verde: 14, 20, 9, 7, 44, 7, 14, 5); `:especialidades:clinica:jvmTest --rerun` 38 / 0; `:especialidades:odontologia:jvmTest
    --rerun` 169 / 0; compilan `:features:admin:compileKotlinJvm` y `-Pentorno=dev :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64`. Prueba manual: plan §6 (va en T8).
- [x] **T8. Cierre: batería, prueba manual y memoria.** Todos
  - Hecho cuando: `:core:data:jvmTest`, `:especialidades:clinica:jvmTest`, `:especialidades:odontologia:jvmTest`,
    `:core:ui:jvmTest` (cada uno con `--rerun`) y la suite Unit de A en verde; lista de prueba manual del plan §6 lista
    para el usuario; `memoria/odontologia.md` al día. Sin push en ningún repo.
  - Hecha (2026-12-10, sin commit): `:core:data:jvmTest --rerun` 3357 / 0 (1.ª corrida: 1 falla de
    `HcClinicaEnvioAdjuntosTest.un_5xx_deja_en_espera_y_sale_solo_al_volver_el_servidor`, el reintento no llegó a salir;
    5/5 verde sola y la suite entera verde al repetir: el usuario la tomó como inestable, anotada en la memoria);
    `:especialidades:clinica:jvmTest --rerun` 38 / 0; `:especialidades:odontologia:jvmTest --rerun` 169 / 0;
    `:core:ui:jvmTest --rerun` 18 / 0; Unit de A (PHP 7.4 de MAMP) 531 tests / 929 aserciones. Ojo: en Gradle 9 `--rerun`
    solo afecta a la tarea que lo precede; con varias tareas, ponerlo después de cada una. Sin push en ningún repo (A:
    commits locales `14e1f81`, `f1c2cd5`, `c1cf808`, `87ffa12`; salud360 sin commit).
  - **(2026-12-11) Reemplazada por la prueba manual conjunta 106 + 107 + 105 en [105 tasks.md](../105-hc-odontologia-ortodoncia/tasks.md), T10** (ya con la 105: las secciones nuevas no dicen «Requiere actualizar la app»). Queda como referencia.
  - **Lista de prueba manual (usuario)** — `./gradlew devWeb` contra la copia local (MAMP: turnos y la API de odontología
    de A en `salud360-api`), entrando como administrador salvo donde se dice. La copia local quedó **sin** la carga inicial
    (T4): la hace el primer pedido autorizado, así que el paso 1 la dispara.
    1. **Perfiles HC de odontología.** Config → «Perfiles HC»: aparece el selector «Historia clínica» (clínica y odontología).
       Elegir Odontología:
       - a. Se ven los dos iniciales, «Odontología general» (Alerta médica, Radiografías, Odontograma, Plan de tratamiento,
         Trabajo realizado) y «Ortodoncia» (Historia médica, Examen clínico, Examen intrabucal, Odontograma, …); las cuatro
         secciones nuevas se ven como «Requiere actualizar la app» (RF-3; se arregla con la 105).
       - b. Crear un perfil con tres secciones: el editor muestra una sola tarjeta «Secciones», sin nombre de pestaña,
         flechas de pestaña, «Agregar pestaña», tipos (Consulta/Telemedicina) ni «Mover a otra pestaña». Guardar.
       - c. Reordenar sus secciones, renombrar una y el perfil, guardar y reabrir: queda igual.
       - d. Errores: sin secciones o con una repetida → el texto de la web; nombre repetido (también con otra mayúscula o
         acento) → error del servidor en el formulario.
       - e. Duplicar: sale «Copia de X» con las mismas secciones.
       - f. Borrar uno con médicos asignados → aviso (409) y no se borra; borrar uno sin médicos → desaparece.
       - g. Lista de médicos: cada uno con su perfil, «Perfil en la web: …» y, si corresponde, el texto de no vinculado o de
         médico duplicado.
    2. **Clínica igual que antes.** En el selector, Clínica: pestañas, «Agregar pestaña», Consulta/Telemedicina, mover de
       pestaña y textos idénticos a los de antes de la 106.
    3. **Ficha de un médico con clínica y odontología.** Usuarios → un médico con las dos HC: dos selectores de perfil (uno
       por HC). Cambiar el de odontología, salir y volver: cambió solo ese; el de clínica sigue igual (verificar también
       en «Perfiles HC» → Clínica).
    4. **Alta con la API de odontología apagada (RF-26b).** Apagar la API de odontología de A (o apuntar la URL dev de
       odontología a una que no responda con `-P`), dar de alta un médico con clínica y odontología y un perfil en cada una:
       el usuario se crea, clínica queda asignada y sale el aviso de que la asignación de odontología no se pudo hacer
       (asignarla luego desde la ficha). Volver a prender la API.
    5. **Sin conexión (RF-18).** Con «Perfiles HC» → Odontología abierto, cortar la red (DevTools → Offline) o apagar la API:
       el panel avisa y no deja crear, editar, borrar ni asignar; al volver, recarga. Clínica conserva su propio estado.
    6. **Asignación automática (RF-40 a RF-48).** Entrar como el médico de prueba (perfil 1 en la web) y abrir algo de
       odontología: en el panel del admin ese médico aparece con «Ortodoncia» (origen automática/carga). **Después
       reasignarle «Odontología general»** (R-2), si no las pruebas pendientes de la 103/104 con ese médico no ven la Alerta
       médica. Quitarle el perfil y volver a entrar como él: sigue sin perfil (no se pisa al administrador).
    - Al terminar: dejar la base local como se quiera usar en la 107 (los perfiles creados quedan; no hay limpieza automática).
