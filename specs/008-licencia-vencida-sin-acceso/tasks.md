# Tareas — Spec 008: Licencia vencida, sin acceso en las webs ni en la app

Estado: aprobadas (2026-12-05). Plan: [plan.md](plan.md).

25 tareas en 7 etapas, en **dos tandas** (decisión del usuario, 2026-12-05): **primera tanda, T1 a T14 (E1 a E4), ahora y
todo seguido**; **segunda tanda, T15 a T25 (E5 a E7), cuando el usuario pase el código de producción de pediatría y de
clínica**. Las tareas marcadas **BLOQUEADA** no se
empiezan sin ese código. Webs: commits locales sin push; tests con `php vendor/phpunit/phpunit/phpunit`. App: rama
`hc_odontologia`, `./gradlew`. Nada en producción.

## E1 — Web de odontología (A, rama `licencia-vencida` desde `main`)

- [x] **T1. Preparación.** RNF-3
  - Hecho cuando: rama creada; versión de Laravel y `git diff --name-only main salud360-api` / `main saldos-por-fecha`
    anotados (ningún archivo del plan §3 en común); usuarios y licencias de prueba inventados (vigente, por vencer, vencida,
    inactiva en la ventana, sin fila, dos filas, secretaria, admin) con su SQL de restauración; foto de partida
    (`CHECKSUM TABLE` y conteos).
- [x] **T2. Regla pura.** RF-6, RF-14, RF-15, RF-16, RNF-5
  - Hecho cuando: `LicenciaWebReglas` y `LicenciaWebReglasTest` (rojo y después verde) con la tabla de casos y el test de
    zona horaria (UTC global, 23:59/00:00 de Argentina, zona global sin cambios); commit local.
- [x] **T3. Middleware del médico e ingreso.** RF-1 a RF-6, RF-14
  - Hecho cuando: `usuarioMedico` revisa en cada pedido y cierra sesión (redirige o `403 licencia_vencida` en JSON); el
    ingreso, `RedirectIfAuthenticated`, «recordarme» y el cambio de contraseña no dejan sesión abierta con licencia vencida;
    sin `date_default_timezone_set`; commit local.
- [x] **T4. Vistas y manejo global.** RF-3, RF-7
  - Hecho cuando: `licencia_expirada` se ve sin sesión; `plantilla_medico` maneja `403 licencia_vencida` y `401` en todo
    AJAX; probado en el navegador; commit local.
- [x] **T5. Rutas de licencia del administrador y renovación.** RF-11 a RF-13, RF-17
  - Hecho cuando: `SoloAdministrador` aplicado por clase a las 4 rutas (sin tocar `Kernel.php` ni el grupo); el ingreso de
    los tres tipos de usuario y el panel siguen andando; `updateExpLicencia` con fecha futura activa; commit local.
- [x] **T6. Prueba por HTTP con sesión.** RF-1 a RF-17
  - Hecho cuando: corrida de curl con cookie jar de todos los casos del plan §3 en verde y restauración exacta (conteos y
    `CHECKSUM TABLE` iguales a la foto de T1).

## E2 — API de odontología (`salud360-api`)

- [x] **T7. Inactiva = vencida y renovar activa.** RF-15, RF-30
  - Hecho cuando: `LicenciaReglas` y `LicenciaAdminReglas` cambiados con sus tests en verde (suite Unit completa); curl de
    `auth/perfil` (inactiva en la ventana → `403 licencia_vencida`) y de `PUT licencias` (fecha futura → activa; con
    `activo` 0 explícito → inactiva); restauración exacta; doc al día; commit local.

## E3 — App: datos

- [x] **T8. Sin fila = vencida.** RF-28
  - Hecho cuando: `LicenciaDelServidor` y `AuthRepository` (D25) cambiados; tests de la 004/102 actualizados a la regla
    nueva y en verde.
- [x] **T9. Revisión de licencia.** RF-20, RF-22 a RF-24
  - Hecho cuando: aviso de `HcApiClient` ante `403 licencia_vencida`, `AuthRepository.revisarLicencia()` sin memoria y
    `RevisionDeLicencia` (anti-rebote, temporizador en primer plano, destrabar colas); `RevisionDeLicenciaTest` y
    `HcApiClientTest` en verde.
- [x] **T10. Odontología: pendientes solo del médico.** RF-25, RF-29
  - Hecho cuando: `EnvioOdontologia.medicoId` (con valor por defecto), `OdontologiaEnvio` filtra por el médico de la sesión
    (los viejos por su consulta); `OdontologiaEnvioTest` ampliado (A/B, viejo sin médico) en verde.
- [x] **T11. Pediatría y HC general: pendientes solo del médico.** RF-25, RF-29
  - Hecho cuando: `HcApiSync` filtra por el médico de la sesión; `HcApiSyncTest` y un test de verificación en
    `HcClinicaEnvioTest` en verde; todo `:core:data:jvmTest` en verde.
- [x] **T12. Panel de licencias de odontología en la app.** RF-30
  - Hecho cuando: test del panel: fecha futura sobre una vencida queda activa con la respuesta del servidor; verde.

## E4 — App: interfaz y prueba local

- [x] **T13. Primer plano y cierre por licencia.** RF-21, RF-22, RF-26
  - Hecho cuando: `App.kt` conecta `ON_RESUME`/`ON_PAUSE` a `RevisionDeLicencia` (verificado en web, Android e iOS) y al
    cerrarse muestra el ingreso con el texto de licencia vencida; compilan web, Android e iOS.
- [x] **T14. Prueba local de la app con odontología.** RF-20 a RF-30 — parcial: E2E hecho; falta la prueba manual del usuario
  - Hecho cuando: en `devWeb` contra la copia local: vencer la licencia con la app abierta (cierra al siguiente pedido o al
    volver al frente), una HC vigente no cierra, renovar destraba, lo pendiente se conserva y sale con el mismo médico, otro
    médico no lo envía; restauración exacta.

- T14 (2026-12-05): un segundo `devWeb` en otro puerto no se puede sin afectar al de :8080 (comparten `composeApp/build`,
  `Entornos.kt` generado y la salida de webpack). En su lugar, `HcOdontologiaLicenciaVencidaE2ETest` (se saltea sin
  propiedades; comando en su KDoc) corrió una vez en verde contra la copia local: vigente no cierra; carga una alerta; el
  administrador vence la licencia por `PUT licencias`; el envío recibe `403 licencia_vencida`, la revisión cierra la sesión con el
  aviso y el envío queda «En espera»; con la sesión de otro médico no sale; renovar a futuro reactiva; vuelve su médico, la
  revisión destraba y sale. Restauración exacta (foto, disco, tokens, `.env`).
  - **Prueba manual (pendiente del usuario)**, en la copia local: cortar el `devWeb` de :8080 (o usar otra copia del repo) y
    levantar `./gradlew devWeb` contra el MAMP; un médico de odontología de prueba (datos inventados), y en phpMyAdmin su fila de
    `medico_licencias`. Mirar: (1) con la app abierta, poner `fecha_expiracion_licencia` en el pasado: al cargar algo en
    Trabajo Realizado (o al volver a la pestaña después de un minuto) la app se cierra y el ingreso dice «Tu licencia está
    vencida…»; (2) lo cargado queda; (3) ingresar con otro médico en el mismo navegador: lo de antes no sale (pestaña Red, sin
    `POST` de odontología); (4) renovar desde el panel de licencias de la app (vence futuro) y entrar con el primero: sale;
    (5) pestaña oculta más de 30 min: no consulta; visible: consulta cada 30 min; (6) con licencia de pediatría vigente y la de
    odontología vencida, no se cierra (solo odontología frenada). Al terminar, restaurar la fila de licencia y volver a levantar
    el devWeb contra producción con el comando de siempre.

## E5 — Pediatría (**BLOQUEADA** hasta recibir el código de producción)

- [x] **T15. Sincronizar con producción.** — repo `rodri89/hc_pediatria`, `/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`
  - Hecho cuando: commit local «sincronizar con producción» en `main` (sin `.env`, `vendor`, `storage`, archivos subidos);
    rama `licencia-vencida` encima; ubicada la regla de licencia de su API Salud 360 y el guardado del panel; T1 repetida
    para esta web.
- [x] **T16. Web de pediatría.** RF-1 a RF-17
  - Hecho cuando: T2 a T5 aplicadas a pediatría, con sus tests en verde; commits locales.
- [x] **T17. API de pediatría.** RF-15, RF-30
  - Hecho cuando: como T7, en la API de pediatría; tests en verde; commit local.
- [x] **T18. Prueba por HTTP de pediatría.** RF-1 a RF-17, RF-15, RF-30
  - Hecho cuando: como T6 y el curl de T7, con restauración exacta.

- Pediatría (2026-12-05), decisión del usuario: base = copia local `salud360-api` @ `acc49d7`, **sin** traer origin.
  `origin/salud360-api` tiene 10 commits más (24–28/09), entre ellos `7e9cb27` (control de licencia en la API: fila de **mayor**
  id, `Carbon::now`, `PUT licencias` sin reactivar); al unir ramas hay que resolverlo con la regla de la 008.
  - T15: sin «sincronizar»; `c256fca` (`.gitignore`: `/database/aux/`) en `salud360-api` (stash «migracion eli» intacto) y rama
    `licencia-vencida` encima.
  - T16: `39c4a0f`, `ed5d30b`, `98116dc`, `ea28c54` (mismo código que odontología; Unit 9/40).
  - T17: sin cambios: la API de `acc49d7` no tiene regla de licencia ni `PUT licencias` (RF-15/RF-30 quedan para la unión con
    origin).
  - T18: `/tmp/lv008p/http.sh` 50/50; foto, disco (`public/img`, `storage/app`), `.env` y sesiones previas iguales.
  - Archivos de producción: `/tmp/pediatria-prod-008/` (11, con `LEEME.txt`).

## E6 — Clínica (**BLOQUEADA** hasta recibir el código de producción)

- [x] **T19. Sincronizar con producción.** — repo `rodri89/hclinica`, `/Applications/MAMP/htdocs/HClinica/HClinica` (no la copia sin git)
  - Hecho cuando: como T15, para clínica.
- [x] **T20. Web de clínica.** RF-1 a RF-17
  - Hecho cuando: T2 a T5 aplicadas a clínica, con sus tests en verde; commits locales.
- [x] **T21. API de clínica.** RF-15, RF-30
  - Hecho cuando: como T7, en la API de la HC general; tests en verde; commit local.
- [x] **T22. Prueba por HTTP de clínica.** RF-1 a RF-17, RF-15, RF-30
  - Hecho cuando: como T6 y el curl de T7, con restauración exacta.

- Clínica (2026-12-05), decisión del usuario: base = copia local `main` @ `3ad56cc` (repo rodri89/hclinica), sin traer
  origin (`origin/main` +2: `608be67` transcriptor, `87ba62e` archivo con nombre inválido; no tocan archivos de la 008).
  - T19: sin «sincronizar»; rama `licencia-vencida` desde `3ad56cc`.
  - T20: `0dbb1d6`, `5a0354a`, `677f647`, `f5254ce` (mismo diseño; la plantilla del médico de clínica es distinta: solo se
    agregó el vigía). Unit 9/40.
  - T21: sin cambios: la copia local no tiene API Salud 360 (ni controladores `Api`, ni rutas, ni regla ni `PUT licencias`).
    RF-15/RF-30 quedan pendientes del código de producción de esa API.
  - T22: `/tmp/lv008c/http.sh` 50/50 contra `hc_clinica`; foto, disco, `.env` y sesiones previas iguales (una que borró el GC
    se repuso desde copia).
  - Producción: `/tmp/clinica-prod-008/` (11 archivos, `LEEME.txt`).
  - Ojo: el repo de clínica tiene trackeado `hc_clinica.sql` en la raíz (commit `a7c6044`, volcado con INSERT de pacientes):
    no se tocó; decidir si sacarlo del repo (y de la historia).

## E7 — Integración y cierre

- [ ] **T23. Rama de integración de odontología.** RNF-4
  - Hecho cuando: rama local que junta `main` + `salud360-api` + `saldos-por-fecha` + `licencia-vencida` sin conflictos
    (o resueltos y anotados), suite Unit completa en verde y la prueba de T6/T7 repetida sobre ella; lista de archivos y MD5
    para producción.
- [ ] **T24. Prueba manual.** RF-1 a RF-30
  - Hecho cuando: el usuario pasó en las tres webs (copias locales): `medico_home` a mano con licencia vencida, AJAX que
    lleva a «licencia expirada», por vencer con su aviso, inactiva en la ventana, sin fila, secretaria del vencido, panel del
    admin y las 4 rutas sin sesión, renovar con fecha futura; y en la app (`devWeb` y un teléfono): los casos de T14 y una
    HC sin fila.
- [ ] **T25. Cierre y lista de producción.** RNF-4
  - Hecho cuando: escrita (no ejecutada) la lista del plan §8.4 por web, con el `SELECT` de solo lectura previo, y
    propuestas las líneas para la memoria y `AGENTS.md`.
