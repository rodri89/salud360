# Plan 013 — Foto del médico

Estado: borrador (2026-12-30). Parte de la spec 013 aprobada el 2026-12-30.

## 1. Resumen

- **Turnos:**
  - dos pedidos nuevos con sesión, solo para el administrador, para subir la foto de un médico (recorte al centro en
    300 × 300 con `fit`) y quitarla, sin borrar el archivo anterior;
  - la `foto_url` de la API pública pasa a llevar la versión;
  - el pedido que ya existe para ver la foto acepta `?v=`;
  - reglas puras con phpunit.
- **App:**
  - una regla pura para la versión de la foto («sin foto» = imagen por defecto o vacío; campo ausente = conservar);
  - la versión se guarda sin `dirty` y la tarjeta no la pisa;
  - un repositorio de fotos en memoria por versión, con reintento y vaciado al cerrar sesión, que reemplaza la caché de
    `TurnosOnlineClient.fotoMedico`;
  - un repositorio para subir y quitar, con scope propio y avisos (patrón de `EstiloDeConsultorios`);
  - la lógica del panel;
  - la foto y sus acciones en la tarjeta del médico.
- **Sin migración**: `medico.foto` ya existe y guarda el nombre del archivo. Se agrega una consulta en `Auth.sq`, sin
  cambio de esquema. **Sin dependencias nuevas.**

## 2. Dónde se trabaja y despliegue

| Qué | Dónde | Rama |
|---|---|---|
| App | `/Users/rodrigobanegas/AndroidStudioProjects/salud360-consultorio` | `feature/consultorio-colores-icono` (hoy igual a `main` `1242424`) |
| Turnos | `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage` (base local `tobb`) | `feature/medico-foto-api`, ya creada por el usuario desde `main` `c66ee3a` |

**Despliegue** (producción, con aprobación aparte; fuera de las tareas):
1. **Turnos primero.** Pushear a `main` de turnos despliega por GitHub Actions. Los cambios son aditivos: una app vieja
   no usa los pedidos nuevos, y `foto_url` con `?v=` sigue devolviendo la imagen.
2. **Después la app.** Contra un turnos sin los pedidos, la app avisa con RF-19 y sigue mostrando la foto.

## 3. Turnos (fuera de este repo)

### 3.1 Lo que hay

- `CatalogoController@fotoMedico` (`GET medicos/{id}/foto`, sin sesión):
  - responde 404 `sin_foto` si la foto está vacía, es `medico_sin_foto.png` o tiene `..` o `/`, si el médico no existe
    o si falta el archivo;
  - busca el archivo en `public_path`, `DOCUMENT_ROOT` y `../public_html`, y si no lo encuentra, por su URL;
  - responde con `Cache-Control: public, max-age=86400`.
- `MedicoController@actualizarFoto` (web): `Image::make()->resize(300, 300)`, nombre `<original><time>.<ext>` en
  `images/medicos/`.
- `IconoConsultorioReglas` (010) tiene `tipoPorFirma`, `motivo` (tamaño, tipo, dimensiones, error de subida),
  `MAXIMO_BYTES`, `MAXIMO_LADO`, `motivoSinArchivo` y `mensaje`. `ConsultorioEstiloController@subirIcono` es el modelo
  del controlador.
- `ReservaPublicaService::datosProfesional` (`ReservaPublicaService.php:144`) arma `foto_url` sin versión. Es el único
  lugar, y lo usa solo `GET /api/publico/consultorios/{id}`.

### 3.2 Reglas puras: `app/Services/Salud360/FotoMedicoReglas.php` (nuevo)

- `FOTO_POR_DEFECTO = 'medico_sin_foto.png'`.
- `esSinFoto($foto)`: vacío o la imagen por defecto.
- `nombreDeArchivo($id, $segundos, $azar, $tipo)` → `m<id>_<segundos>_<azar>.<png|jpg>`.
- `rutaRelativa($nombre)` → `images/medicos/<nombre>`.
- La validación **reusa** `IconoConsultorioReglas::tipoPorFirma` y `::motivo`, con los mismos códigos (`imagen_tipo`,
  `imagen_grande`, `imagen_danada`, `imagen_dimensiones`) y los mismos límites.
- `urlPublica($baseUrl, $id, $foto)`:
  - null si es «sin foto» (como hoy `ReservaPublicaReglas::tieneFoto`);
  - si no, `<base>/api/salud360/medicos/<id>/foto?v=<rawurlencode(foto)>`.
- Tests en `tests/Unit/Salud360FotoMedicoReglasTest.php`.

### 3.3 Pedidos con sesión (grupo `salud360`)

| Pedido | Qué hace | Respuestas |
|---|---|---|
| `POST medicos/{id}/foto` | Multiparte, campo `foto`. Valida como el ícono. Guarda con `Image::make($ruta)->fit(300, 300)->save(rutaRelativa(nombre))`: `fit` recorta el cuadrado del centro y lo lleva a 300 × 300 sin deformar. Escribe solo `medicos.foto` y `updated_at`. **No borra** el archivo anterior | 200 `{ok, medico: {id, foto}}` · 403 `sin_permiso` · 404 `medico_no_encontrado` · 422 `imagen_*` |
| `DELETE medicos/{id}/foto` | `foto = 'medico_sin_foto.png'`. No borra archivos. Repetirlo es ok | 200 `{ok, medico: {id, foto}}` · 403 · 404 `medico_no_encontrado` |

- Aceptan cualquier médico existente, activo o no.
- Un turnos viejo responde 404 **sin `codigo`** (ruta inexistente); un 413 del servidor web, la app lo toma como
  `imagen_grande`.
- Controlador nuevo `MedicoFotoController` (`subir`, `quitar`).
- Rutas `Route::post('medicos/{id}/foto', …)` y `Route::delete(…)` dentro del grupo `salud360`, con
  `->where('id', '[0-9]+')`. El `GET` público sigue fuera del grupo y no cambia.

### 3.4 Versión en la API pública y en el pedido de la foto

- `ReservaPublicaService::datosProfesional` arma `foto_url` con `FotoMedicoReglas::urlPublica(url('/'), …)`. El campo,
  su nombre y el nulo sin foto no cambian (RF-15b).
- `CatalogoController@fotoMedico` no necesita código para aceptar `?v=`, porque ya ignora la query string. Se comprueba
  por curl y se documenta.
- `md/API_SALUD360.md`: sección «Foto del médico (spec 013 de Salud 360)»; `md/API_PUBLICA.md`: `foto_url` con `?v=`.

### 3.5 Prueba en turnos

- Tests: `PATH=/Applications/MAMP/bin/php/php7.4.33/bin:$PATH vendor/bin/phpunit --testsuite Unit`, más `php -l` y
  `php artisan route:clear`.
- **Médico inventado:** se crea con `POST usuarios` (rol médico, datos inventados; `AltaUsuarioController` deja la foto
  por defecto). Antes se anotan los conteos y `CHECKSUM TABLE` de las tablas que escribe el alta (`users`, `medicos` y
  las que toque) y de `medicos`. Al final se borran por id las filas del inventado y sus archivos `images/medicos/m<id>_*`,
  y se vuelve el `AUTO_INCREMENT`. La base tiene que quedar igual.
- **Límite de pedidos:** el grupo `api` tiene `throttle:60,1` por IP, compartido con toda la API, y el público agrega
  el suyo. Los scripts de curl esperan entre pedidos (por ejemplo, `sleep 1`) y no pasan de 60 por minuto.
- Tokens de prueba con `TokenService::crear` (de administrador y de médico), borrados al final.

## 4. Base local

**Sin migración (confirmado).** `medico.foto` (TEXT, nullable) ya guarda el nombre del archivo que manda turnos, y es la
versión. En `Auth.sq` se agrega una consulta, **sin cambio de esquema**:

```
guardarFotoMedico: UPDATE medico SET foto = ? WHERE id = ?;
```

- No cambia `dirty` ni `updated_at`: la fila no queda pendiente de envío por la foto (RF-20).
- Hoy `Medico.toRow` tiene `dirty = true` por omisión y `AdminRepository.guardarMedico` reescribe la fila entera con
  `dirty = 1` (la tabla `medico` sí pasa por `SyncEngine`). Por eso la foto nunca se guarda por ese camino.

## 5. Lógica pura (`core/data`, commonMain)

Archivo nuevo `medico/FotoDelMedicoReglas.kt` (paquete `com.salud360.core.data.medico`):

- `FOTO_POR_DEFECTO = "medico_sin_foto.png"`.
- `esSinFoto(version: String?)`: null, vacío o la imagen por defecto.
- `versionDeFoto(informada: String?, campoPresente: Boolean, guardada: String?)` (RF-17, RF-17b):
  - campo ausente → la guardada;
  - vacía o la imagen por defecto → `FOTO_POR_DEFECTO`;
  - si no, la informada.
- `estadoDeLaFoto(version, resultadoDeDescarga)` → `SinFoto` / `Cargando` / `Lista(bytes)` / `NoSeCargo` / `NoDibujable`
  (RF-2, RF-3), usando `sePuedeDibujar` de la 010.
- `debeReintentar(fallo, ahora)`: pasaron 5 minutos (RF-13b), con el reloj como parámetro.
- Textos: «Sin foto», «No se pudo cargar la foto», el de RF-3, el de RF-4, el de RF-8, los avisos de RF-6 y RF-8,
  RF-12 y RF-19.

## 6. Datos (`core/data`)

### 6.1 La versión en la copia del dispositivo

- **`AgendaTurnosOnline.sincronizarAdministracion`**: hoy pone `foto = m.foto` (null pisa). Pasa a usar `versionDeFoto`
  con `previos[id]?.foto`. Para saber si el campo vino, se lee el objeto crudo del catálogo (como hace la 010 con
  `config`), porque `TobbMedicoCatalogo.foto` tiene `null` por omisión.
- **`TurnosImportador.importarMedico`**: hoy `m.foto?.takeIf { it.isNotBlank() && it != "medico_sin_foto.png" } ?:
  previo?.foto` (conserva la vieja). Pasa a `versionDeFoto`, para el médico de la sesión y para los de la secretaria.
  El DTO del perfil (`TobbMedico.foto`, en `core/model`) tampoco distingue ausente de null: se trata null como «ausente».
  El catálogo y el perfil de turnos siempre mandan el campo, así que en la práctica llega el valor; queda anotado.
- **`AdminRepository.guardarMedico`** (RF-20b): antes del `upsert`, toma la `foto` de la fila del dispositivo y no la
  del `Medico` que trae la pantalla. Así la tarjeta abierta antes de un cambio no vuelve a la versión anterior.
- **Servidor propio** (`server/TurnosBridge.kt`): no se toca. La app no habla con él.

### 6.2 `repos/FotosDeMedicos.kt` (nuevo): ver la foto

- `observar(medicoId): Flow<EstadoDeFoto>`: combina la fila del médico (`medicoPorId` como `Flow`, de ahí sale la
  versión) con la memoria. Si cambia la versión en la base, cambia la foto (RF-13).
- **Memoria por versión** (`Map<String, Resultado>`, con `Mutex`): una descarga a la vez por versión. Un fallo se guarda
  con su hora y se reintenta según `debeReintentar` o cuando `invalidar(version)` lo pide una lectura (RF-13b).
- **Pedido:** `TurnosOnlineClient.publicoBytes("medicos/$n/foto", mapOf("v" to version))`, sin credenciales (como hoy);
  Ktor codifica el parámetro para URL (RF-14).
  - Las respuestas se leen así: «sin foto» con versión propia → `NoSeCargo` (RF-2); bytes que no son PNG o JPEG →
    `NoDibujable` (RF-3).
- **`vaciar()`**: lo llama `AuthRepository` al cerrar sesión, por el gancho `alCerrarSesion` que ya existe (RF-13c).
- **Reloj** como parámetro (`ahora: () -> Long`) para los tests.
- **`TurnosOnlineClient.fotoMedico` y su mapa `fotos` se borran**; `FotoMedico` pasa a usar este repositorio.

### 6.3 `repos/FotoDelMedico.kt` (nuevo): subir y quitar

- Mismo patrón que `EstiloDeConsultorios`: recibe `db`, `TurnosOnlineClient`, `FotosDeMedicos` y un `CoroutineScope`
  propio con `SupervisorJob`.
- `subir(medicoId, nombre, bytes): Deferred<AvisoDeFoto>`:
  - valida con `validarIcono` (010);
  - pide `tobbMultipart("medicos/$n/foto", "foto", nombre, bytes)`;
  - con la respuesta, `guardarFotoMedico(foto, id)` y `FotosDeMedicos.invalidar`.
- `quitar(medicoId)`: `tobbDelete("medicos/$n/foto")`, y lo mismo.
- Los errores se mapean como en la 010:
  - 403 → «Solo el administrador puede cambiar la foto»;
  - 404 `medico_no_encontrado` → «El médico «X» ya no existe en turnos»;
  - 422 `imagen_*` y 413 → los textos de RF-5;
  - sin red → texto de sin conexión;
  - 404 sin `codigo` → RF-19.
- `avisos: SharedFlow<AvisoDeFoto>` (RF-11, RF-11b): el resultado se aplica a la fila aunque el médico ya no esté en la
  pestaña.
- **Koin:** `single { FotosDeMedicos(...) }` y `single { FotoDelMedico(...) }` en `DataModule`. `AuthRepository` recibe
  `alCerrarSesion` con el vaciado sumado al que ya tiene.

## 7. Panel (`core/data/admin/PanelFotoDelMedico.kt`, nuevo)

Sigue el patrón de `PanelEstiloConsultorio`, sin Compose. Por médico abierto lleva:
- la imagen elegida (`ImagenElegida` de la 010, con `validarIcono` y `sePudoAbrir`) y su aviso (RF-4, RF-5);
- `enCurso: Set<Id>` (RF-10);
- la confirmación de quitar (RF-8);
- `puedeSubir`: imagen válida, con conexión y sin pedido en curso;
- `puedeQuitar`: tiene foto, con conexión y sin pedido en curso;
- el aviso de sin conexión (RF-12).

La conexión es `AdminViewModel.conexionConTurnos` (010: la última lectura del catálogo o un pedido que falló por red).
`AdminViewModel` lo arma con `FotoDelMedico` y suma `fotoDelMedico.avisos` a su snackbar cuando el panel está en
pantalla.

## 8. Interfaz

- **`core/ui/components/FotoRedonda.kt`** (nuevo): `FotoRedonda(bytes: ByteArray?, nombre, size, colorIniciales)`.
  - Dibuja la imagen en un círculo con `ContentScale.Crop` (recorte al centro), o `InitialsAvatar` si no hay bytes o no
    se puede decodificar (`decodificarImagenUi` de la 010).
  - **Decisión:** `FotoMedico` no se mueve entero a `core/ui`, porque necesita Koin y `core/data`, y `core/ui` no depende
    de `core/data`. Lo visual va a `core/ui`; la fuente de datos queda en `FotosDeMedicos`.
- **`composeApp/.../FotoMedico.kt`**: misma firma. Usa `FotosDeMedicos.observar(medicoId)` y `FotoRedonda`, y deja de
  usar `TurnosOnlineClient.fotoMedico` y `decodificarImagen` de `features/hc`. Las tres llamadas de `MainShell` no
  cambian.
- **`features/admin`**:
  - en `MedicoCard` (`AdminScreens.kt`), arriba de «Historias clínicas habilitadas», una fila «Foto» con `FotoRedonda`
    de 72 dp (estado de RF-1 a RF-3), «Elegir imagen», la vista previa (`FotoRedonda` con los bytes elegidos, igual que
    la barra lateral, RF-4), el aviso de 300 × 300, «Subir foto», «Quitar foto», «Guardando…» y el aviso de sin
    conexión;
  - un composable propio, `SeccionDeFotoDelMedico`, con `rememberSelectorDeImagen` de la 010. No se reusa
    `SeccionDeIcono`, porque sus textos y su vista previa cuadrada son del ícono.
- **`App.kt`**: junta `fotoDelMedico.avisos` en el mismo snackbar que los de la 010 cuando el panel no está en pantalla
  (`CambiosSinGuardar.panelEnPantalla`).

## 9. Sin conexión

- La foto solo se ve con conexión, como hoy (RF-16).
- La versión sigue en la base y no se pierde.
- Sin conexión el panel deshabilita las acciones (RF-12).
- Nada queda pendiente de envío (RF-18).

## 10. Decisiones

1. **Lo visual de la foto va a `core/ui` (`FotoRedonda`) y los datos a `core/data` (`FotosDeMedicos`).**
   - *Descartado:* mover `FotoMedico` entero a `core/ui`, que no depende de `core/data` ni de Koin; o hacer que
     `features/admin` dependa de `composeApp`.
2. **Memoria por versión en un repositorio propio.**
   - *Descartado:* arreglar el mapa por número de `TurnosOnlineClient`. Mezcla red con caché y no se puede invalidar
     desde la base.
3. **`guardarFotoMedico` como un `UPDATE` de una sola columna.**
   - *Descartado:* el `upsert` del médico, que reescribe todo y lo deja `dirty`.
4. **`fit(300, 300)` de Intervention** para el recorte al centro.
   - *Descartado:* recortar en la app. Turnos ya procesa las imágenes y así la web y la app quedan iguales.
5. **La validación reusa `IconoConsultorioReglas`** en turnos y `validarIcono` en la app.
   - *Descartado:* copiar las reglas. Son las mismas por decisión del usuario.
6. **No se borra el archivo anterior** (decisión del usuario, como la 010).

## 11. Tests y verificación

Comandos: `./gradlew :core:data:jvmTest`, `:core:ui:jvmTest`, `:features:admin:compileKotlinJvm`,
`:composeApp:compileKotlinWasmJs`, `:composeApp:compileDebugKotlinAndroid` y `:server:compileKotlin`.

| RF | Cómo se cubre |
|---|---|
| RF-1 a RF-3 | `FotoDelMedicoReglasTest` (estado) + `FotosDeMedicosTest` (servidor falso: «sin foto» con versión propia, GIF) + M2 |
| RF-4, RF-5 | `PanelFotoDelMedicoTest` (imagen válida e inválida, textos) + M3 |
| RF-6, RF-7 | `FotoDelMedicoTest` (versión con la respuesta, sin `dirty`, errores) + M3 y M5 |
| RF-8, RF-9 | `FotoDelMedicoTest` + `PanelFotoDelMedicoTest` (confirmación, «Quitar» solo con foto) |
| RF-10, RF-11, RF-11b | `PanelFotoDelMedicoTest` (en curso) + `FotoDelMedicoTest` (sigue aunque se cancele quien llamó; aplica a un médico inactivo) |
| RF-12 | `PanelFotoDelMedicoTest` (sin conexión) + M6 |
| RF-13, RF-13b, RF-13c, RF-14 | `FotosDeMedicosTest` (cambio de versión, reintento a los 5 minutos con reloj falso, vaciado, `v` en la query) |
| RF-15, RF-17, RF-17b | `FotoDelMedicoReglasTest` (`versionDeFoto`) + `AgendaTurnosOnline…`/`TurnosImportador…` (imagen por defecto, vacío y ausente) |
| RF-15b | phpunit `urlPublica` + curl de T3 |
| RF-16, RF-18, RF-20, RF-20b | `FotoDelMedicoTest` (`dirty = 0`) + `AdminRepositoryFotoTest` (`guardarMedico` no pisa la versión) |
| RF-19 | `FotoDelMedicoTest` (404 sin `codigo`) + M7 |

Prueba manual (T10) con `./gradlew devWeb` contra la copia local de turnos en `feature/medico-foto-api`. Nunca contra
producción.

## 12. Riesgos

- **`dirty` de la tabla `medico`.** `guardarMedico` deja la fila `dirty = 1` (comportamiento de hoy) y `SyncEngine` la
  intentaría mandar a rutas que no existen en turnos. La foto no se escribe por ese camino; si algún día existen esas
  rutas, la fila iría con la versión vigente, no con una vieja (RF-20b).
- **El médico de prueba en la base local de turnos**: el alta escribe en varias tablas. Hay que anotar todas antes y
  dejar la base igual (conteos, `CHECKSUM` y `AUTO_INCREMENT`).
- **El límite de 60 pedidos por minuto por IP**, compartido con toda la API, puede cortar una pasada de curl. Hay que
  espaciar los pedidos.
- **Archivos viejos acumulados** en `images/medicos/` (decisión del usuario).
- **Nombres de archivo de la web con espacios o acentos**: el `?v=` va codificado; se prueba con uno así.
- **Ruta de imágenes en el hosting** (`public_html`): se resuelve como en `fotoMedico` y en el ícono de la 010;
  producción se verifica aparte.
- **El perfil del médico no distingue «ausente» de `null`** en el DTO de `core/model`: se trata como ausente.

## 13. Orden de las tareas

- **Turnos:** T1 → T2 → T3.
- **App:**
  - T4 → T5;
  - T4 → T6;
  - T5 y T6 → T7;
  - T7 → T8;
  - T6 y T8 → T9.
- **Cierre:** T10 necesita todo, con T2 y T3 andando en la copia local.
- T4 puede empezar en paralelo con T1.
