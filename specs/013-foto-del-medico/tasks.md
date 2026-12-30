# Tareas 013 — Foto del médico

Estado: borrador (2026-12-30). Plan en `plan.md`.

Las tareas van en orden. Cada una se termina con los tests en verde y se marca acá con su resultado.

**Dependencias:**
- **Turnos:** T1 → T2 → T3.
- **App:**
  - T4 → T5 y T4 → T6;
  - T5 y T6 → T7;
  - T7 → T8;
  - T6 y T8 → T9.
- **Cierre:** T10 necesita todo, con T2 y T3 andando en la copia local de turnos.
- T4 puede empezar en paralelo con T1.

**Sin migración.** Solo una consulta nueva en `Auth.sq`, sin cambio de esquema. Sin dependencias nuevas.

**Despliegue** (aparte, con aprobación): turnos primero (pushear a `main` de turnos despliega), después la app.

**Convenciones:**
- Tests de la app: `./gradlew :core:data:jvmTest` (en Windows `.\gradlew`); uno solo con `--tests '*Nombre*'`.
- Tests de turnos, en `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`:
  `PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit --testsuite Unit`.
- curl contra la copia local: como mucho 60 pedidos por minuto (el `throttle:60,1` de la API es por IP y compartido),
  con `sleep 1` entre pedidos.

## Turnos (repo aparte, copia local, rama `feature/medico-foto-api`)

- [x] **T1. [turnos] Reglas puras de la foto del médico.** RF-5 (servidor), RF-15b, RF-17 (servidor)
  - **Resultado (2026-12-30, sin commit por pedido del usuario):** rama `feature/medico-foto-api` (desde `c66ee3a`, limpia).
    `app/Services/Salud360/FotoMedicoReglas.php` (nuevo): `FOTO_POR_DEFECTO`, `esSinFoto`, `nombreDeArchivo`
    (`m<id>_<segundos>_<azar>.<png|jpg>`), `rutaRelativa` y `urlPublica` (null sin foto y también con `..` o `/`, como
    `ReservaPublicaReglas::tieneFoto`, para no cambiar cuándo `foto_url` es nulo; `rawurlencode`; sin duplicar la barra
    de la base). `tests/Unit/Salud360FotoMedicoReglasTest.php` 10 (rojo: 10 errores sin la clase). `phpunit --testsuite
    Unit` → `OK (585 tests, 1235 assertions)`; `php -l` limpio. La API pública está en `app/Services/Publico/` (el plan
    decía `Salud360/`).
  - **Precondición:** la rama `feature/medico-foto-api` existe y está en uso (`git branch --show-current`, `git status`
    sin cambios ajenos mezclados). Si no, se para y se avisa.
  - `app/Services/Salud360/FotoMedicoReglas.php` (plan §3.2): `esSinFoto`, `nombreDeArchivo`, `rutaRelativa` y
    `urlPublica` (con `rawurlencode`). La validación reusa `IconoConsultorioReglas`.
  - `tests/Unit/Salud360FotoMedicoReglasTest.php`, primero en rojo:
    - vacío y `medico_sin_foto.png` = sin foto;
    - el nombre de archivo nuevo cambia con los segundos y el azar;
    - `urlPublica` es null sin foto, lleva `?v=` codificado (un nombre con espacio y acento) y es la misma para la misma
      foto.
  - Hecho cuando phpunit `--testsuite Unit` está en verde, sin cambios en los tests existentes, `php -l` pasa limpio y
    hay un commit local sin push.

- [x] **T2. [turnos] `POST` y `DELETE medicos/{id}/foto`.** RF-6 a RF-9, RF-19 (servidor), RF-11b (inactivo)
  - **Resultado (2026-12-30, sin commit por pedido del usuario):** `app/Http/Controllers/Api/Salud360/MedicoFotoController.php`
    (`subir` con `fit(300, 300)` y nombre de `FotoMedicoReglas`, sin borrar el anterior; `quitar` idempotente), dos rutas
    en el grupo `salud360` (`route:list` las muestra, con `api,salud360`), sección «Foto del médico (spec 013 de Salud
    360)» y dos filas en la tabla de `md/API_SALUD360.md`. `php -l` limpio; `phpunit --testsuite Unit` → `OK (585 tests,
    1235 assertions)`.
  - Curl contra la copia local con un médico inventado (id 44, «Fotoprueba Inventado Spec013», creado con `POST usuarios`)
    y tokens de prueba de administrador y de ese médico, en dos tandas con 1 s entre pedidos y 60 s entre tandas: PNG
    600 × 400 → 200 `m44_…png`, y el archivo mide 300 × 300 con el centro (abierto y mirado: sin las bandas de los
    costados); JPEG → 200 con otro nombre, y el PNG anterior sigue en la carpeta; GIF → 422 `imagen_tipo`; 3 MB → 422
    `imagen_grande`; 5000 px → 422 `imagen_dimensiones`; bytes rotos → 422 `imagen_danada`; sin archivo → 422
    `imagen_danada`; token de médico (POST y DELETE) → 403 `sin_permiso`; id 999999 (POST y DELETE) → 404
    `medico_no_encontrado`; con el inventado desactivado → 200; `DELETE` → `medico_sin_foto.png`, repetido → 200; en la
    fila solo cambiaron `foto` y `updated_at` (diff del resto de las columnas). La página pública `consultorio=donado`
    mostró `images/medicos/m44_…png` con el inventado visible un momento (`castigo_automatico = 1`, que es lo que filtra la
    vista).
  - Limpieza: borrados el médico 44 y el usuario 74 (el alta no escribió `salud360_medico_hc` ni `secretarias`), los 4
    archivos `m44_*` y los dos tokens; `AUTO_INCREMENT` de `medicos`, `users` y `salud360_tokens` vueltos. `CHECKSUM
    TABLE` de `users`, `medicos`, `secretarias`, `salud360_medico_hc`, `salud360_tokens` y `consultorios`, los conteos y
    los `AUTO_INCREMENT`: idénticos a la foto de antes; la carpeta `images/medicos/` con la misma lista (69 archivos).
  - `MedicoFotoController` (`subir` con `fit(300, 300)`, sin borrar el archivo anterior; `quitar` vuelve a la imagen por
    defecto) y las dos rutas dentro del grupo `salud360`.
  - Sección «Foto del médico (spec 013 de Salud 360)» en `md/API_SALUD360.md` (plan §3.3).
  - Hecho cuando:
    - phpunit `Unit` está en verde y `route:list` muestra las rutas;
    - con un **médico inventado** creado con `POST usuarios` y tokens de prueba de administrador y de médico, curl
      (espaciado) da:
      - PNG 600 × 400 → 200, y el archivo guardado mide 300 × 300 con el centro de la imagen (se abre y se mira);
      - JPEG → 200 con otro nombre; el archivo anterior **sigue** en `images/medicos/`;
      - GIF → `imagen_tipo`; 3 MB → `imagen_grande`; 5000 px → `imagen_dimensiones`; bytes rotos → `imagen_danada`;
      - sin archivo → `imagen_danada` (como el ícono);
      - médico → 403 `sin_permiso`;
      - id inexistente → 404 `medico_no_encontrado`;
      - con el inventado desactivado → 200 igual;
      - `DELETE` → `medico_sin_foto.png`, y repetido → 200;
      - solo cambian `foto` y `updated_at` del médico;
    - la página pública de turnos local que muestra médicos (con el inventado visible un momento) usa la foto nueva;
    - se limpian el médico inventado y las filas que creó el alta (anotadas antes), sus archivos `m<id>_*` y los
      tokens. Conteos, `CHECKSUM TABLE` y `AUTO_INCREMENT` quedan como antes;
    - hay un commit local.

- [x] **T3. [turnos] `foto_url` con versión en la API pública y `?v=` en el pedido de la foto.** RF-14 (servidor), RF-15b
  - **Resultado (2026-12-30, sin commit por pedido del usuario):** `app/Services/Publico/ReservaPublicaService.php`
    (`datosProfesional`): `foto_url` = `FotoMedicoReglas::urlPublica(url('/'), id, foto)`, mismo campo, misma ruta y mismo
    nulo. Doc: `md/API_PUBLICA.md` (ejemplo con `?v=` y la explicación; la dirección sin `?v=` sigue andando) y
    `md/API_SALUD360.md` (`?v=` aceptado y descartado). `CatalogoController@fotoMedico` sin cambios.
  - Tests: dos casos más en `Salud360FotoMedicoReglasTest` (12): hay dirección exactamente cuando
    `ReservaPublicaReglas::tieneFoto` dice que hay foto, y sin `?v=` es la dirección de siempre. Pasaron enseguida (la
    regla ya estaba de T1; el cambio del servicio usa la base y se prueba por curl). `phpunit --testsuite Unit` →
    `OK (587 tests, 1245 assertions)`, `PublicoReservaReglasTest` sin cambios; `php -l` limpio.
  - Curl sin token contra la copia local: la base local no tiene el consultorio 18 que publica `PUBLICO_CONSULTORIOS`, así
    que el `.env` local se cambió un momento a `3` (copia de respaldo, restaurado idéntico, mismo SHA-1). Médico inventado
    (id 44, `POST usuarios`, visible y con agenda por SQL): sin foto → `foto_url: null`; con foto, dos pedidos → la misma
    dirección `…/medicos/44/foto?v=m44_…png`; otra foto → cambia a `?v=m44_…jpg`; un nombre de la web con espacio y acento
    (`Foto Pérez prueba spec013.png`, puesto por SQL) → `?v=Foto%20P%C3%A9rez%20prueba%20spec013.png`; `GET
    medicos/44/foto` sin `v` y con `v` → 200 `image/png`, los mismos bytes que el archivo (mismo SHA-1); `DELETE` → `null`.
  - Limpieza: como en T2 (médico 44, usuario 74, token, archivos `m44_*` y el de prueba con acento, `AUTO_INCREMENT`);
    CHECKSUM, conteos y `AUTO_INCREMENT` de las seis tablas y la carpeta `images/medicos/`: idénticos a la foto de antes.
  - `ReservaPublicaService::datosProfesional` (`:144`) usa `FotoMedicoReglas::urlPublica`.
  - Documentación en `md/API_PUBLICA.md` y `md/API_SALUD360.md` (`?v=` aceptado y descartado).
  - Hecho cuando:
    - phpunit `Unit` está en verde (incluido `PublicoReservaReglasTest`, sin cambios);
    - curl sin token, con un médico inventado visible en un consultorio publicado de la copia local, da:
      - `foto_url` con `?v=<nombre>`;
      - dos pedidos seguidos sin cambios dan la misma dirección;
      - después de subir otra foto (T2), la dirección cambia;
      - sin foto, `foto_url` es `null`;
      - `GET medicos/{id}/foto` sin `v` y con `v` devuelve los mismos bytes;
    - la base queda igual que antes, como en T2, y hay un commit local.

## Salud 360 (este repo)

- [x] **T4. Reglas puras de la foto: versión, estado y reintento.** RF-2, RF-3, RF-13b, RF-17, RF-17b
  - **Resultado (2026-12-30, sin commit):** `core/data/.../medico/FotoDelMedicoReglas.kt`: `FOTO_POR_DEFECTO`, `esSinFoto`,
    `hayQuePedir`, `versionDeFoto`, `DescargaDeFoto` (bytes, «sin foto», falla), `EstadoDeFoto`, `estadoDeLaFoto` (con
    `sePuedeDibujar` de la 010), `debeReintentar` (5 min) y los textos de RF-1 a RF-19. `FotoDelMedicoReglasTest` 10 (rojo:
    no compilaba). `./gradlew :core:data:jvmTest` → 4217 sin fallas (en la primera corrida falló una vez
    `OdontologiaEnvioTest` con «uncaught exceptions before the test started», una excepción suelta de otro test del mismo
    proceso; solo y en la segunda corrida completa, verde). `:core:data:compileKotlinWasmJs` compila.
  - `core/data/.../medico/FotoDelMedicoReglas.kt` (plan §5).
  - `FotoDelMedicoReglasTest` en commonTest, primero en rojo:
    - `versionDeFoto`: ausente → la guardada; `""` y la imagen por defecto → la imagen por defecto; nombre → nombre;
    - `estadoDeLaFoto`: «sin foto» no pide nada; versión propia con «sin foto» o falla → «No se pudo cargar»; GIF → «no
      dibujable»; PNG → lista;
    - `debeReintentar`: a los 4:59 no, a los 5:00 sí;
    - textos exactos.
  - Hecho cuando `./gradlew :core:data:jvmTest` está en verde y compila `:core:data:compileKotlinWasmJs`.

- [x] **T5. La versión en la copia del dispositivo: sin `dirty`, sin pisarla desde la tarjeta y con «sin foto».**
      RF-16, RF-17, RF-17b, RF-18, RF-20, RF-20b
  - Consulta `guardarFotoMedico` en `Auth.sq`, **sin cambio de esquema**.
  - `AdminRepository.guardarMedico` conserva la `foto` de la fila del dispositivo.
  - `AgendaTurnosOnline.sincronizarAdministracion` y `TurnosImportador.importarMedico` usan `versionDeFoto` (plan §6.1).
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con:
      - `AdminRepositoryFotoTest`: con la tarjeta abierta con una versión vieja, `guardarMedico` deja la versión de la
        base; `guardarFotoMedico` no cambia `dirty` ni `updated_at`;
      - casos nuevos en los tests de catálogo e importador: la imagen por defecto y el vacío pasan a «sin foto» (antes
        se conservaba la vieja); el campo ausente conserva; nada queda `dirty`;
    - los tests existentes de `AgendaTurnosOnline*` y `TurnosImportador*` siguen en verde (si alguno fijaba el
      comportamiento viejo de la imagen por defecto, se actualiza a propósito y se anota acá).
  - **Resultado (2026-12-30, sin commit):** consulta `guardarFotoMedico` en `Auth.sq` (`UPDATE medico SET foto = ? WHERE id
    = ?`, sin cambio de esquema ni migración); `AdminRepository.guardarMedico` conserva la `foto` de la fila del dispositivo
    (la del `Medico` solo si el médico no estaba); `AgendaTurnosOnline.sincronizarAdministracion` usa `versionDeFoto` con
    `medicosConFotoInformada` (lee el objeto crudo del catálogo para saber si vino `foto`); `TurnosImportador.importarMedico`
    usa `versionDeFoto` (`null` del perfil = ausente). El turnos falso (`TurnosFalsoDeAgenda.MedicoFalso`) suma `foto` y
    `fotoPresente`.
  - Tests: `FotoDelMedicoEnLaCopiaTest` 6 (rojo: no compilaba sin `guardarFotoMedico`), en un solo archivo en lugar de
    `AdminRepositoryFotoTest` más casos sueltos en los tests de catálogo e importador: la tarjeta con una versión vieja deja
    la de la base (y lo local sí se guarda); `guardarFotoMedico` no cambia `dirty`, `updated_at` ni nada más; el catálogo con
    la imagen por defecto, vacía o `null` pasa a «sin foto», con un nombre lo guarda y sin el campo conserva; el inicio de
    sesión con la imagen por defecto o vacía pasa a «sin foto» (antes conservaba la vieja), con un nombre lo guarda y con
    `null` conserva; nada `dirty`. Ningún test existente fijaba el comportamiento viejo. `./gradlew :core:data:jvmTest` →
    4223 sin fallas.

- [x] **T6. `FotosDeMedicos`: fotos en memoria por versión, reintento y vaciado al cerrar sesión.** RF-2, RF-3, RF-13,
      RF-13b, RF-13c, RF-14
  - `repos/FotosDeMedicos.kt` (plan §6.2).
  - Se borran `TurnosOnlineClient.fotoMedico` y su mapa.
  - Gancho `alCerrarSesion` de `AuthRepository` y registro en `DataModule`.
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `FotosDeMedicosTest` (servidor falso y reloj falso):
      - la misma versión se pide una sola vez;
      - si cambia la versión en la base, el `Flow` pide la nueva;
      - el pedido lleva `v=` codificado y sin credenciales;
      - «sin foto» con versión propia → `NoSeCargo`; GIF → `NoDibujable`;
      - un fallo no se reintenta antes de 5 minutos y sí después, o con `invalidar`;
      - `vaciar()` borra todo;
      - cerrar sesión por `AuthRepository` llama a `vaciar`;
    - compilan `:composeApp:compileKotlinWasmJs` y `:server:compileKotlin`.
  - **Resultado (2026-12-30, sin commit):** `core/data/.../repos/FotosDeMedicos.kt` (`observar(medicoId)` con la versión de
    `medicoPorId` y la memoria por versión con `Mutex` y una descarga a la vez; `invalidar`; `vaciar`; reloj y scope como
    parámetros; pedido `publicoBytes("medicos/$n/foto", v=…)`, sin credenciales; `sin_foto` → «no se cargó», bytes que no
    se dibujan → «no dibujable», que vale hasta que cambie la versión). `TurnosOnlineClient.fotoMedico` y su mapa, borrados.
    `cerrarSesionDeDatos` suma `vaciarFotos` (corre aunque fallen los pasos anteriores) y `DataModule` registra
    `FotosDeMedicos` y lo pasa a `AuthRepository`. Adelantado de T9 para que compile `composeApp`: `FotoMedico.kt` usa
    `FotosDeMedicos.observar` (sigue dibujando con `decodificarImagen`; `FotoRedonda` va en T9).
  - Tests (rojo: no compilaban): `FotosDeMedicosTest` 7 (turnos falso y reloj falso): la misma versión una sola vez; si
    cambia la versión en la base, el `Flow` pide la nueva; `v=` codificado (espacio y acento) y sin `Authorization` aunque
    haya token; «sin foto» con versión propia → `NoSeCargo`; GIF → `NoDibujable`; sin foto guardada (o un médico local) no
    pide nada; un fallo no se reintenta a los 4:59 y sí a los 5:00, o con `invalidar`; `vaciar` hace pedir de nuevo.
    `CerrarSesionDeDatosTest` +1: las fotos se vacían también si fallan los pasos anteriores (es lo que corre
    `AuthRepository` al cerrar sesión). `./gradlew :core:data:jvmTest :composeApp:compileKotlinWasmJs :server:compileKotlin
    -Pentorno=release` → `BUILD SUCCESSFUL`, core:data 4231 sin fallas.
  - Queda para después (no está en las tareas): que una lectura de turnos llame a `invalidar` cuando vuelve a informar una
    versión que había fallado (RF-13b, tercer caso). Hoy se reintenta a los 5 minutos o con `invalidar`.

- [x] **T7. `FotoDelMedico`: subir y quitar, con scope propio y avisos.** RF-6 a RF-9, RF-11, RF-11b, RF-18 a RF-20
  - `repos/FotoDelMedico.kt` (plan §6.3) y su registro en `DataModule`.
  - Hecho cuando `:core:data:jvmTest` está en verde con `FotoDelMedicoTest` (servidor falso):
    - una imagen inválida no se manda (textos de RF-5);
    - el multipart lleva el campo `foto`;
    - la respuesta deja la versión nueva con `guardarFotoMedico` (`dirty = 0`, nada más del médico cambia) e invalida
      la memoria;
    - 403, 404 `medico_no_encontrado`, 422 `imagen_*`, 413 y red dan sus textos y no cambian nada;
    - 404 sin `codigo` da el texto de RF-19;
    - el pedido termina y avisa aunque se cancele el scope de quien llamó;
    - con el médico ya inactivo en la base, la versión se aplica igual;
    - quitar deja la imagen por defecto.
  - **Resultado (2026-12-30, sin commit):** `core/data/.../repos/FotoDelMedico.kt` (`subir` valida con `validarIcono` y manda
    `tobbMultipart("medicos/$n/foto", "foto", …)`; `quitar` con `tobbDelete`; con la respuesta `{medico: {id, foto}}`,
    `guardarFotoMedico` y `FotosDeMedicos.invalidar`; scope propio con `SupervisorJob`; `avisos`; `AvisoDeFoto` y
    `AccionDeFoto`; los rechazos como en la 010). Registro en `DataModule`. El nombre del aviso es «Nombre Apellido».
  - Tests: `FotoDelMedicoTest` 6 (rojo: no compilaba): GIF no se manda (texto de RF-5); el multipart lleva `name="foto"`, la
    respuesta deja solo la versión nueva (la fila igual salvo `foto`, nada `dirty`) y la memoria olvida un fallo anterior
    de esa versión; 403, 404 `medico_no_encontrado`, 422 `imagen_grande`/`imagen_dimensiones`, 413, 404 sin `codigo` (RF-19)
    y sin red dan sus textos y no cambian nada; el pedido termina y avisa aunque se cancele el scope de quien llamó; con el
    médico inactivo la versión se aplica; quitar deja la imagen por defecto. `./gradlew :core:data:jvmTest` → 4237 sin
    fallas.

- [x] **T8. `PanelFotoDelMedico` y cableado en `AdminViewModel`.** RF-1, RF-4, RF-5, RF-8, RF-10, RF-12
  - `core/data/.../admin/PanelFotoDelMedico.kt` (plan §7).
  - `AdminViewModel`: el panel, con `conexionConTurnos` y los avisos de `FotoDelMedico`.
  - Hecho cuando:
    - `:core:data:jvmTest` está en verde con `PanelFotoDelMedicoTest`:
      - imagen válida → «Subir foto» habilitado y el aviso de 300 × 300; inválida → motivo y deshabilitado;
      - «Quitar foto» solo con foto;
      - confirmación con el texto de RF-8;
      - con un pedido en curso de ese médico, «Guardando…» y nada más se manda;
      - sin conexión, todo deshabilitado con el aviso de RF-12;
      - con un rechazo se conserva la imagen elegida;
    - compila `:features:admin:compileKotlinJvm`.
  - **Resultado (2026-12-30, sin commit):** `core/data/.../admin/PanelFotoDelMedico.kt`: `FotoEnLaTarjeta` (tiene foto,
    imagen elegida, «Guardando…», aviso sin conexión, `puedeElegir`/`puedeSubir`/`puedeQuitar`), `estado(medicoId)`,
    `elegirImagen` (con `imagenElegida` de la 010), `descartarImagen`, `subir`, `pedirQuitar`/`confirmar`/`cancelar`,
    `enCurso`, y `ImagenElegida.avisoDeFoto` (el aviso de 300 × 300 de la foto, no el del ícono). Los avisos se muestran
    si el panel está en pantalla; con el ok de una subida se va la imagen elegida. `AdminViewModel.panelFoto` (con
    `conexionConTurnos` y los avisos de `FotoDelMedico`; un «Sin conexión» marca la conexión caída, como el editor de la
    010) y `AdminModule` le pasa `FotoDelMedico` (no depende de `ArchivoStore`).
  - Tests: `PanelFotoDelMedicoTest` 7 (rojo: no compilaba): imagen válida → «Subir foto» y el aviso de 300 × 300;
    inválida (GIF) o que no se puede abrir → motivo y deshabilitado, y no se manda; «Quitar foto» solo con foto;
    confirmación con el texto de RF-8; con un pedido en curso, «Guardando…» y nada más se manda; sin conexión, todo
    deshabilitado con el aviso de RF-12; un rechazo conserva la imagen. `./gradlew :core:data:jvmTest
    :features:admin:compileKotlinJvm` → `BUILD SUCCESSFUL`, core:data 4244 sin fallas.

- [x] **T9. Interfaz: `FotoRedonda`, `FotoMedico` con la versión y la foto en la tarjeta del médico.** RF-1 a RF-4,
      RF-6, RF-8, RF-10, RF-12, RF-13 (pantalla)
  - `core/ui/components/FotoRedonda.kt`.
  - `FotoMedico` (`composeApp`) con `FotosDeMedicos` y `FotoRedonda`.
  - `SeccionDeFotoDelMedico` en `MedicoCard` (`AdminScreens.kt`).
  - Avisos en `App.kt` cuando el panel no está en pantalla (plan §8).
  - Hecho cuando:
    - compilan `:features:admin:compileKotlinJvm`, `:composeApp:compileKotlinWasmJs` y
      `:composeApp:compileDebugKotlinAndroid`;
    - `:core:data:jvmTest` y `:core:ui:jvmTest` siguen en verde;
    - en `devWeb`, contra la copia local, la tarjeta de un médico muestra la foto, «Elegir imagen» abre el selector y la
      vista previa es redonda y recortada al centro (prueba rápida; la completa es T10).
  - **Resultado (2026-12-30, sin commit; código y compilación — la prueba en `devWeb` queda para hacer a mano, con T10):**
    `core/ui/.../components/FotoRedonda.kt` (círculo con `ContentScale.Crop` o las iniciales; decodifica con
    `decodificarImagenUi`); `composeApp/.../FotoMedico.kt` con `FotosDeMedicos` y `FotoRedonda` (misma firma; las tres
    llamadas de `MainShell` no cambian; ya no usa `decodificarImagen` de `features/hc`); `SeccionDeFotoDelMedico` arriba de
    «Historias clínicas habilitadas» en `MedicoCard` (`AdminScreens.kt`): la foto vigente de 72 dp con «Sin foto», «Cargando…»,
    «No se pudo cargar la foto» o el aviso de formato; «Elegir imagen» (`rememberSelectorDeImagen` de la 010); la vista
    previa redonda y recortada con el nombre y el aviso de 300 × 300 o el motivo; «Subir foto», «Descartar imagen», «Quitar
    foto» (solo con foto), «Guardando…» y el aviso de sin conexión. La confirmación de quitar se dibuja una sola vez en
    `MedicosTab`. `App.kt` junta los avisos de `FotoDelMedico` en el snackbar de la app cuando el panel no está en pantalla.
  - `./gradlew :core:data:jvmTest :core:ui:jvmTest :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs
    :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64 -Pentorno=release` → `BUILD SUCCESSFUL`;
    core:ui 40 sin fallas; core:data `UP-TO-DATE` (4244 en verde en T8, T9 no lo tocó).

- [x] **Correcciones tras la validación, vuelta 1 (2026-12-30, sin commit).**
  1. **RF-13b, tercer caso:** `FotosDeMedicos.invalidarSiFallo(version)` olvida la versión solo si lo recordado es una
     falla (lo descargado no se toca: sin descargas de más). `AgendaTurnosOnline` y `TurnosImportador` reciben
     `alLeerFotoDeMedico` y lo llaman con cada versión **propia** que informa turnos (no con «sin foto» ni con el campo
     ausente); `AuthRepository` se lo pasa al importador. `DataModule` conecta los dos con `FotosDeMedicos::invalidarSiFallo`.
  2. **`AdminRepository.guardarMedico` en `db.transaction`** (leer la foto de la base y reescribir la fila juntos), y la
     escritura de la versión en `FotoDelMedico.aplicar` también en una transacción: en la web la base tiene una sola
     conexión y una sentencia suelta de otra corrutina se metería en medio de la transacción abierta en vez de esperar.
  - Tests primero (rojo: no compilaban): `FotosDeMedicosTest` +1 (un fallo se reintenta con `invalidarSiFallo`; lo que ya
    está bien, o una versión nunca pedida, no se vuelve a pedir), `FotoDelMedicoEnLaCopiaTest` +3 (el catálogo avisa solo
    las fotos propias que vinieron; el catálogo con `FotosDeMedicos` real reintenta la foto que había fallado —2 pedidos—;
    el inicio de sesión avisa solo la versión propia). Sin test nuevo para la transacción: en la JVM el driver no suspende
    dentro de la transacción y no hay forma determinista de meter la respuesta en el medio; los tests de la tarjeta
    (`guardar_la_tarjeta_con_una_version_vieja_deja_la_de_la_base`) siguen en verde. `./gradlew :core:data:jvmTest
    :features:admin:compileKotlinJvm :composeApp:compileKotlinWasmJs :composeApp:compileAndroidMain -Pentorno=release` →
    `BUILD SUCCESSFUL in 9m 6s`, core:data 4248 sin fallas.

- [ ] **T10. Prueba manual contra la copia local de turnos y cierre.** Criterios de finalización
  - Con `./gradlew devWeb` (http://localhost:8080) y la rama `feature/medico-foto-api` servida en el MAMP, sobre un
    médico inventado:
    - **M1.** Como administrador, en «Médicos», la tarjeta muestra «Sin foto» con las iniciales (RF-1).
    - **M2.** Una foto subida desde la web de turnos en GIF muestra el aviso de RF-3. Un archivo borrado a mano en turnos
      muestra «No se pudo cargar la foto» (RF-2).
    - **M3.** Subir un JPEG de 600 × 400: vista previa redonda y recortada; la foto queda en la tarjeta; la web de
      turnos local la muestra recortada en 300 × 300. HEIC y GIF se rechazan con su texto (RF-4 a RF-6).
    - **M4.** Sin reabrir la app ni recargar: cerrar sesión y entrar como una secretaria de ese médico (selector y
      agenda) y después como el médico (barra lateral); se ve la foto nueva (RF-6, RF-13c).
    - **M5.** Quitar la foto: confirmación, «Sin foto» en la tarjeta y en la web de turnos. El archivo anterior sigue en
      la carpeta (RF-8).
    - **M6.** Sin red (DevTools offline): las acciones quedan deshabilitadas con el aviso de RF-12. Salir de la pestaña
      con una subida en curso: el aviso llega igual (RF-11).
    - **M7.** Contra un turnos sin la rama (`main`), «Subir foto» muestra el texto de RF-19 y la foto se sigue viendo.
    - **M8.** La API pública local (`GET /api/publico/consultorios/{id}`) da `foto_url` con `?v=` y cambia al subir otra
      foto (RF-15b).
    - **M9.** Android: subir y ver. iOS (Xcode): subir; un HEIC se rechaza.
  - Hecho cuando:
    - M1 a M9 están marcados acá con su resultado (o los deja anotados el usuario como pendientes);
    - todos los `jvmTest` del repo y el phpunit de turnos están en verde;
    - el médico inventado, sus filas, sus archivos y los tokens se limpiaron de la base local, que queda igual que antes;
    - `specs/README.md` y `MEMORY.md` están actualizados;
    - nada se probó contra producción ni se pusheó.
