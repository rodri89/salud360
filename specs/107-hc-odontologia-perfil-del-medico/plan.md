# Plan 107 — HC de odontología: lo que ve el médico según su perfil

Spec: [spec.md](spec.md) (aprobada 2026-12-10). Depende de la **106** (API `GET config` y catálogo de 9 ids). Sigue la
**105**.

## 1. Resumen

Todo en este repo; **ningún cambio fuera** (la API `GET config` es de la 106). **Sin migración local**: la caché va en
`hc_config` (`medico_id`, `hc_codigo`) con `hc_codigo = "odontologia"`, y las ocultas en la preferencia
`secciones_ocultas_odontologia` que ya existe. Sin dependencias nuevas.

## 2. Módulos y archivos

### 2.1 `core/data` (T1, T2, T4, T6)
- `repos/ConfigHcRepository.kt`: el código de HC pasa a parámetro del constructor (por defecto `CodigosHc.GENERAL`, así
  clínica queda igual) y los textos de error nombran la HC. Nuevo envoltorio **`ConfigsHc(porHc: Map<String,
  ConfigHcRepository>)`** registrado en `DataModule` (clase propia por Koin; trabajo-por-historia-clinica.md §5); se
  mantiene el `single { ConfigHcRepository(...) }` de clínica. Odontología con `ConfigHcApiRemota` sobre el cliente de
  `odontologia` (`GET config`, mismo JSON que clínica, 106 plan §2.4). RF-1 a RF-3.
- `odontologia/DefinicionOdontologia.kt` (nuevo, puro): `armarDefinicionOdontologia(catalogo, perfil)` → un solo tipo de
  consulta con el **código de la HC de odontología actual (`consulta`)** y la pestaña de datos del paciente como hoy
  (RF-10); sus secciones = las del perfil con tipo `CONSULTA` (`control` en el JSON), en orden y con su nombre, sin
  repetidas (la primera), sin las desconocidas (listadas para el aviso, RF-4). **Nunca agrega secciones fuera del perfil**
  (RF-11). Devuelve también `sinPerfil` / `primeraVezSinConexion` (mismo `EstadoConfigHc` de clínica).
- `odontologia/PerfilEnLaConsulta.kt` (nuevo, puro): `queHaceNuevaConsultaPorPerfil(estado)` → crear / no crear con el aviso
  (RF-13, RF-32); `seccionesVisibles(perfil, ocultas)` (RF-40, RF-42).
- `odontologia/EnviosQueNoSeVen.kt` (nuevo, puro): `enviosParaElContador(envios, visibles)` → solo rechazados o en
  conflicto de secciones que no se ven (RF-20, RF-21, RF-24); `descripcionDelEnvio(envio, fila)` con los textos de RF-22
  (fechas dd/mm/aaaa con `TextosOdontologia`); `accionesDelEnvio` reutiliza `accionesDeEnvio` de la 104.

### 2.2 `features/hc` (T3, T5)
- `DefinicionesHc.kt`: recibe `ConfigsHc` y resuelve por código (`registry.catalogo(codigo)` + la config de ese código);
  para odontología usa `armarDefinicionOdontologia` (seleccionado por un **armador** que aporta la contribución, ver 2.3),
  para clínica `resolverDefinicion` como hoy.
- `ConsultaViewModel`: el bloque de RF-22/RF-34 de clínica («fuera del perfil, solo lectura al final») se salta cuando el
  catálogo lo pide (`CatalogoHc.muestraFueraDelPerfil = false`, campo nuevo al final con valor por defecto `true`, así
  clínica no cambia). Sin perfil en odontología: sin secciones (RF-31).
- `ConfigSeccionesHcScreen.kt`: odontología pasa por la rama `porPerfil` (lista del perfil, «Mostrar todas» que conserva lo
  de afuera, avisos sin perfil y primera vez, RF-40 a RF-43); el modal de la primera consulta igual (RF-41).
- `EscrituraDeLaHc` (interfaz de la 104): método nuevo con implementación por defecto vacía para la lista del contador
  (otras HC sin cambio); `ConsultaScreen` muestra la lista al tocar el contador solo si hay elementos (RF-21, RF-24).

### 2.3 `especialidades/odontologia` (T3, T4, T7)
- `Odontologia.kt`: la contribución aporta el **catálogo de odontología** (`CatalogoHc` con los 9 ids de la 106; las cuatro
  nuevas aparecen como «la app no sabe mostrarla» hasta la 105) con `muestraFueraDelPerfil = false` y su armador.
- `EscrituraDeLaHcOdontologia` / `HistoriaClinicaViewModel` (vía `EscrituraDeLaHc`): «Nueva consulta» según
  `queHaceNuevaConsultaPorPerfil` (perfil sin editables crea, RF-13; sin perfil no crea nada, ni ficha, RF-32); aviso
  «Falta que el administrador te asigne un perfil» (RF-30).
- Lista del contador (RF-21 a RF-23): composable propio con «Reintentar», «Descartar», «Ver lo de la web» (descarta y
  relee sin mostrar el dato) y «Enviar igual», usando las acciones de `OdontologiaEnvio` de la 104.

### 2.4 `composeApp`
- `AppDi.kt`: registrar `ConfigsHc` y, si hace falta, el envoltorio `CatalogosHc` de la 106 (sin tocar el `single<CatalogoHc>`
  de clínica).

## 3. Sin conexión y reconciliación
- Configuración: la remota buena manda; si falla, la guardada sin vencimiento; nunca vista → aviso (misma regla
  `estadoConfig` de clínica). Nada `dirty`.
- Envíos: la cola de la 104 sigue igual; la lista del contador solo los muestra. Envío rechazado de un paciente sin
  consultas listadas: queda en la cola (caso límite de la spec).

## 4. Decisiones (con la alternativa descartada)
- **D1. `armarDefinicionOdontologia` propio**, no `armarDefinicion` de clínica (que suma Telemedicina, HC digitalizada y
  legadas, y muestra lo de afuera). Descartado: parametrizar el de clínica (riesgo para clínica).
- **D2. Tipo `control` del JSON ↔ tipo `consulta` de la app de odontología**: la traducción vive en el armador. Descartado:
  cambiar el código del tipo de odontología (las consultas guardadas usan `consulta`).
- **D3. `CatalogoHc.muestraFueraDelPerfil`** (campo al final, por defecto `true`). Descartado: preguntar por el código
  `odontologia` dentro de `features/hc` (lógica de una HC en el código compartido).
- **D4. Envoltorio `ConfigsHc`**. Descartado: `named(...)` en cada `get()` de clínica.

## 5. Tests y RF
| Parte | Test (`./gradlew <módulo>:jvmTest --rerun`) | RF |
|---|---|---|
| Config por HC | `:core:data` `ConfigHcRepositoryOdontologiaTest` (fila separada por `hc_codigo`; remota/guardada/primera vez) + `ConfigHcRepositoryTest` de clínica igual | RF-1 a RF-3 |
| Armado | `:core:data` `DefinicionOdontologiaTest` (orden, nombres, tipo, desconocidas, repetidas, nada fuera del perfil, sin perfil) | RF-4, RF-10, RF-11, RF-30, RF-31 |
| Nueva consulta y ocultas | `:core:data` `PerfilEnLaConsultaTest`; `PreguntaSeccionesTest` igual | RF-13, RF-32, RF-40 a RF-44 |
| Contador | `:core:data` `EnviosQueNoSeVenTest` (qué entra, descripción por sección, acciones, vacío) | RF-20 a RF-25, RF-33 |
| Pantallas | `:especialidades:odontologia:jvmTest` (estados) + compilación | RF-21, RF-30 a RF-32 |
| Clínica igual | `DefinicionHcGeneralTest`, `EstadoConfigTest`, `ConfigHcRepositoryTest`, `PreguntaSeccionesTest` | RNF-2 |

Compilación: `./gradlew :features:hc:compileKotlinJvm` y `-Pentorno=dev :composeApp:compileKotlinWasmJs`,
`compileAndroidMain`, `compileKotlinIosSimulatorArm64`.

## 6. Prueba manual (`./gradlew devWeb`, médico de odontología, copia local con la 106)
1. Perfil de tres secciones reordenadas y renombradas: así en una consulta; sin conexión, lo último recibido; navegador
   limpio y sin conexión: aviso de primera vez.
2. Paciente con datos en una sección fuera del perfil: no aparece en ninguna pantalla; al sumarla en el panel, aparece.
3. Configuración → Secciones: ocultar, «Mostrar todas», modal de la primera consulta.
4. Quitar del perfil una sección con un envío rechazado (forzar un 404 como en la 104): resolverlo desde el contador con
   las cuatro acciones.
5. Perfil sin secciones editables: «Nueva consulta» crea; médico sin perfil: aviso, consultas sin secciones, «Nueva
   consulta» no crea nada.
6. Clínica: Configuración → Secciones y una consulta, iguales que antes.

## 7. Riesgos del plan
- `ConsultaViewModel` y `ConfigSeccionesHcScreen` son compartidos: cada tarea corre los tests de clínica nombrados.
- Las cuatro secciones nuevas quedan «desconocidas» hasta la 105: el perfil «Ortodoncia» muestra el aviso de actualizar
  la app en el entorno de prueba hasta entonces (esperado; por eso se publican juntas).
