# Plan 009 — Un paciente, una sola vez

Estado: **aprobado por el usuario el 2026-12-07**. Parte de la spec aprobada el 2026-12-07. Rama `improve-search-patient`
(desde `main`). Decisiones cerradas: **PD1 = sin migración** (`paciente_extra` + consultas nuevas en `.sq`; el esquema no
cambia) y **PD2 = queda el de menor `updated_at`, desempate por id menor** (ver §5).

## 1. Enfoque

Hoy cada fuente crea su propio registro de paciente (`tobb-p<N>`, `hc-<esp>-p<ficha>`, UUID) y la base guarda **una sola
ficha por paciente y HC** (`paciente_extra(especialidad, 'hc_paciente_id')`); el envío diferido (`HcApiSync`,
`HcClinicaEnvio`, `OdontologiaEnvio`) junta lo pendiente **por paciente + especialidad**. Por eso el plan distingue dos
formas de unir, decididas por una regla pura:

- **Absorber** (unión física): cuando los registros no tienen fichas distintas en una misma HC. Todo lo del registro
  absorbido pasa al que queda (se generaliza `PacientesRepository.reemplazarPorRemoto`, que ya repunta 11 tablas), el
  absorbido queda `deleted = 1` y se le anota `paciente_extra('salud360', 'unido_a', <destino>)` para que las carteras, la
  navegación y los restos lo redirijan (RF-9, RF-9b, RF-12).
- **Satélite** (fichas gemelas, RF-15): cuando dos registros unibles tienen **fichas distintas de la misma HC**, no se
  mezclan: el de menor prioridad queda como registro **satélite** del principal
  (`paciente_extra('salud360', 'gemela_de', <principal>)`), oculto en todas las listas y búsquedas, con sus propios datos
  y su propia ficha. Abrir la HC X del principal mira el grupo (principal + satélites): si una sola de esas filas tiene
  ficha de X se abre esa; si hay varias, se elige (RF-16 a RF-18b) y se abre **el registro dueño de esa ficha**. Así cada
  dato sigue perteneciendo a su ficha y el envío diferido (por paciente + especialidad) nunca manda lo de una ficha a la
  otra (RF-10, RF-17) **sin tocar el esquema**.

Todo lo que decide (DNI normalizado, compatibilidad, grupos, precedencia, absorber o satélite, qué se ve) son funciones
puras en `core/data` (`commonMain`, sin red ni Compose); el ejecutor solo aplica el plan en una transacción por unión.

## 2. Módulos y archivos

| Módulo | Archivo | Qué hace | RF |
|---|---|---|---|
| `core/data` | `repos/UnionDePacientes.kt` (nuevo, puro) | `dniNormalizado` (= `documentoParaHc`), fecha y sexo vacíos/compatibles, `gruposPorDni`, `grupoUnible`, `prioridad`, `planDeUnion(registros, ocupados)` → lista de `Absorber(origen, destino)` / `Satelite(origen, principal)`; bloqueos de RF-10b y RF-30 como datos de entrada | 1–7, 10b, 13, 15, 19, 30 |
| `core/data` | `repos/FusionDePacientes.kt` (se amplía) | `unirFichas(queda, absorbidos)` (completa vacíos; notas distintas una debajo de otra, RF-8b); `fusionarVinculos` con **bloqueado si alguno lo está** (D9) | 8, 8b, 24 |
| `core/data` | `repos/BusquedaDePacientes.kt` (nuevo, puro) | `filtroDeBusqueda(texto)` → texto para nombre y `qDni` normalizado (vacío si no es de dígitos; «solo ceros» → nadie por DNI; «solo puntos/espacios» → búsqueda vacía); `unirResultados(remotos, locales)` sin repetir por número de turnos | 22, 23, 23b |
| `core/data` | `repos/PrivacidadDeLaFicha.kt` (nuevo, puro) | `consultasVisibles(consultas, habilitadas, registroPorHc)`; `datosPersonalesVisibles(p, habilitadas)` (padre, madre, teléfonos de ellos y hermanos solo con pediatría); `motivosVisibles` | 25–28, 26b |
| `core/data` | `repos/FichasGemelas.kt` (nuevo, puro) | `opcionesDeFicha(grupo, especialidad)`; `fichaAAbrir(opciones, elegida)` (una sola → esa; varias sin elegida → preguntar; elegida que ya no está → olvidar, RF-18b); texto del aviso y del cartel «ficha N de M» | 16, 18, 18b |
| `core/data` | `repos/UnificadorDePacientes.kt` (nuevo) | Lee los registros del dispositivo, arma la entrada del plan (fichas por HC, número de turnos, `dirty` del paciente, datos de HC `dirty` sin ficha, ocupados), aplica cada acción **en su propia transacción**, con un `Mutex` (una pasada a la vez); `destinoDe(id)` (sigue `unido_a`); barrido de restos que todavía apuntan a un id absorbido | 3, 9, 9b, 10, 11, 12, 14, 20, 21, 30 |
| `core/data` | `repos/PacientesEnUso.kt` (nuevo) | Registro en memoria (`MutableStateFlow<Set<Id>>`) de pacientes con consulta abierta en pantalla o envío en curso; lo consulta el unificador | 30 |
| `core/data` | `repos/PacientesRepository.kt` | `absorber(origen, destino)` (lo que hoy hace `reemplazarPorRemoto`, más: `paciente_extra` sin perder el vínculo con la ficha, elegidas por médico, marca 104 RF-75b, `unido_a`); `reemplazarPorRemoto` pasa a usarlo; `observarPagina`/`observarTotal`/`buscar` con `filtroDeBusqueda` | 7, 9, 22, 23 |
| `core/data` | `repos/PacientesHcRepository.kt`, `odontologia/VinculoOdontologia.kt` | Carteras: el id de una ficha que apunta a un registro absorbido se redirige con `destinoDe` (no se recrea, RF-12); `indicePorDni` ignora satélites; en odontología, varias fichas unibles → satélites (102 RF-25/RF-27 modificadas) | 12, 15, 19 |
| `core/data` | `odontologia/DeudoresGuardados.kt`, `DeudoresRepository.kt` | Repuntar los ids del listado guardado al absorber; agrupar filas de un principal y sus satélites en una (total sumado) | 9, 22 |
| `core/data` | `repos/AgendaTurnosOnline.kt` (T5b, cambio de plan aprobado el 2026-12-07) | Cuando turnos confirma el alta (`ANOTAR_ID_REMOTO`) o el `PUT pacientes/{id}`, limpia el `dirty` del paciente **solo si la fila no cambió mientras viajaba el pedido** (mismo `updated_at`; consulta nueva `limpiarPacienteSinCambios` en `Pacientes.sq`, sin cambio de esquema; no cambia `updated_at`). Sin esto RF-10b frenaba para siempre toda alta hecha en la app, porque solo `SyncEngine` limpiaba ese `dirty` y pega a rutas que no existen | 7, 10b, 20 |
| `core/data` | `sync/HcApiSync.kt`, `sync/HcClinicaEnvio.kt`, `sync/OdontologiaEnvio.kt` | Marcan el paciente en `PacientesEnUso` mientras envían (solo eso: no cambia qué ni cómo envían) | 30 |
| `core/data` | `DataModule.kt` | Registra `UnificadorDePacientes` y `PacientesEnUso` (singletons; sin genéricos sueltos) | — |
| `core/database` | `Pacientes.sq` (**solo consultas, sin cambio de esquema**) | Búsqueda por DNI normalizado (`ltrim(replace(replace(dni,'.',''),' ',''),'0') LIKE :qDni || '%'`); `NOT EXISTS` de `gemela_de` en `pacientesDeMedicoPagina`, `contarPacientesDeMedico`, `pacientesPagina`, `contarPacientes`, `buscar*`, `pacientesDeMedico`; consultas de apoyo (extras por clave, registros con datos de HC `dirty` por especialidad, repuntar extras sin pisar el vínculo con la ficha) | 22, 23 |
| `features/pacientes` | `PacientesViewModel.kt`, `PacientesScreens.kt` | La lista llama al unificador al abrir y después de traer turnos y carteras (cualquier rol); la ficha usa `consultasVisibles`, `datosPersonalesVisibles` (el formulario conserva sin mostrar lo que no ve); si el id está absorbido, lleva al destino | 9b, 20, 25–28, 26b |
| `features/hc` | `HistoriaClinicaViewModel.kt`, `ConsultaViewModel.kt`, pantalla nueva `ElegirFichaScreen.kt` | Marcan/desmarcan `PacientesEnUso`; selector de ficha gemela y cartel «Este paciente tiene otras fichas… estás viendo la ficha N de M · Cambiar» | 16–18b, 30 |
| `features/turnos` | `AgendaViewModel.kt` | Resultados remotos + locales con `unirResultados` | 22 |
| `composeApp` | `MainShell.kt` | Ruta `hc/{pacienteId}/{esp}`: resuelve el registro a abrir con `fichaAAbrir` (o muestra el selector); ruta `pacientes/{id}` con id absorbido → destino; la elegida se guarda por médico | 9b, 16, 18 |

La elección de ficha se guarda en `paciente_extra(principal, <esp>, 'ficha_elegida:<medicoId>', <registroId>)`, `dirty = 0`
(D7). Todas las marcas nuevas (`unido_a`, `gemela_de`, `ficha_elegida:*`) son `dirty = 0`: nunca salen del dispositivo
(RF-11; regla «dato remoto no queda dirty»).

## 3. Lógica (puntos finos)

- **Entrada del plan por registro**: id, DNI de sus datos personales (T9), fecha y sexo actuales (T2), número de turnos
  (`TobbIds.numero(id)` o `paciente_extra('turnos','tobb_id')`), ficha por HC con API, si es satélite o absorbido,
  `bloqueado` = paciente `dirty` (alta o edición sin confirmar) **o** datos `dirty` de una HC con API sin ficha de esa HC
  (RF-10b, T8), y si está en `PacientesEnUso` (RF-30). Un registro bloqueado no entra en ninguna unión, por ningún camino.
- **Grupo**: número de turnos primero (RF-6, une siempre salvo bloqueados); después grupos por DNI válido; un grupo por DNI
  con dos números de turnos (RF-4) o un par incompatible (RF-5) no se une.
- **Prioridad** (quién queda): con número de turnos; si no, el «que está desde antes» (PD2); empate → id menor.
- **Absorber o satélite**: se absorbe si para cada HC con API las fichas son iguales o una de las dos falta; si no, el de
  menor prioridad queda satélite del principal. Un satélite nunca es principal de otro (el grupo es plano).
- **Mismo resultado sin importar el orden** entre registros no unidos (test con permutaciones).
- **Nunca se pisa con vacíos** (`unirFichas`), notas distintas se conservan (RF-8b), DNI del que queda (T9).
- **Navegación**: `destinoDe` sigue la cadena `unido_a` (con tope para no ciclar).
- **Restos**: si una pestaña vieja escribe con un id ya absorbido, la pasada siguiente repunta esas filas al destino.

## 4. Sin conexión

Fuera de alcance (D6). Lo único que se garantiza es RF-10b: lo no confirmado no se une. No se agrega lógica sin señal ni
se toca la que ya existe; la unión y la limpieza no piden nada a la red (RF-21).

## 5. Base local — decisiones (cerradas por el usuario el 2026-12-07, con la opción recomendada)

**PD1. Sin migración (aprobado).** Todo se resuelve con `paciente_extra` (tabla genérica, clave libre) y consultas
nuevas en `Pacientes.sq`; el esquema no cambia (sigue en `10.sqm`, esquema 11).
- A favor: no hay que reservar número ni coordinar con otras ramas; una base ya migrada no queda atada a esta app;
  `verifyMigrations` está apagado y nadie controlaría una migración por nosotros.
- En contra: la búsqueda por DNI normalizado recorre la tabla (sin índice sobre la expresión): con 5000 filas es del orden
  de milisegundos (lo mide T9); y el modelo de satélites es un concepto más que hay que conocer.
- **Alternativa descartada (con migración `11.sqm`)**: columna `ficha_hc INTEGER` al final de `consulta`, `antecedente`,
  `registro_clinico`, `laboratorio`, `archivo`, `pendiente`, `vacuna_aplicada`, `seccion_valor`… (y sus `.sq`), una tabla
  `paciente_ficha(paciente_id, especialidad, ficha_id, PRIMARY KEY(...))` y una columna `dni_normalizado` con índice en
  `paciente`. Exige reescribir los tres envíos diferidos y la lectura de cada HC para filtrar por ficha: mucho más riesgo
  que el satélite, para el mismo comportamiento.
- Números de migración verificados: `main` y todas las ramas publicadas (`hc_odontologia` llega a `10.sqm`;
  `hc-pediatria-fase-2`, `feature/*` y `docs/*` a `5.sqm`); el reviewer confirmó la 009 en las ramas locales, pero **las
  migraciones de las ramas solo locales no las pude ver**: si se elige la alternativa, reservar `11.sqm` recién después de
  `git ls-tree` en todas.

**PD2. «El que está desde antes en el dispositivo» (RF-8) sin columna de alta.** La tabla `paciente` no guarda cuándo
llegó cada fila. Propuesta: el de menor `updated_at` (las filas de cartera casi no se reescriben), y ante empate el id
menor. Alternativa: agregar `creado_at` (migración); no ayuda con las filas que ya existen, que seguirían sin dato.
**Aprobado:** la aproximación, sin migración (menor `updated_at`; empate → id menor).

## 6. Cambios fuera de este repo

**Ninguno.** Ni las APIs Laravel (pediatría, clínica, odontología) ni turnos cambian; a turnos solo se le manda el texto de
búsqueda sin puntos ni espacios por el pedido que ya existe (`pacientes/buscar`). Sin dependencias nuevas.

## 7. Interfaz

- **Pacientes** (médico, secretaria, administrador): una fila por persona; búsqueda por DNI con o sin puntos.
- **Ficha del paciente**: solo consultas y motivos de las HC habilitadas; padre, madre y hermanos solo con pediatría (el
  formulario los conserva aunque no los muestre).
- **HC con fichas gemelas** (médico): selector «Este paciente tiene N fichas en la web de <HC> con el mismo DNI. Elegí cuál
  abrir.» y, después, el cartel con «Cambiar».
- **Selector de paciente al dar turno** y **Deudores**: sin repetidos.

## 8. Reglas del repo que se respetan

- El autoguardado (600 ms) no llama a nada nuevo; la unión no envía nada y no toca `HcApiSync` salvo para marcar
  «enviando».
- Nada de lo que escribe la unión queda `dirty`; lo `dirty` previo bloquea la unión (RF-10b) en vez de moverse.
- Nunca se pisa un dato con vacíos; nada se borra físicamente (absorbido = `deleted = 1` con todo repuntado).
- Sin datos reales en tests ni docs: DNI ficticios generados (`99000xxx`) y nombres «PRUEBA».
- Koin: los singletons nuevos son clases propias (sin `Map` genérico suelto).

## 9. Tests

| Test (módulo `:core:data`, `commonTest` salvo indicación) | Cubre |
|---|---|
| `UnionDePacientesTest` | RF-1–7, 10b, 13, 15, 19, 30 (entrada), T2, T8, T9; casos límite de la spec (madre/hijo, mellizos, A/B/C, permutaciones) |
| `FusionDePacientesTest` (ampliado) | RF-8, 8b, 24, D9 |
| `BusquedaDePacientesTest` | RF-23, 23b, 22 (`unirResultados`) |
| `PrivacidadDeLaFichaTest` | RF-25–28, **RF-26b** (principio 5) |
| `FichasGemelasTest` | RF-16, 18, 18b (decisión, textos) |
| `UnificadorDePacientesTest` (`jvmTest`, base en memoria) | RF-3, 9, 10, 11, 12, 14 (falla inyectada a mitad), 20, 21 (sin cliente de red), 24, 30; conteos por tabla antes/después y `dirty` intacto |
| `PacientesRepositoryTest` (`jvmTest`, ampliado) | RF-22, 23 en SQL (listas y conteos sin satélites ni absorbidos) |
| `PacientesHcRepositoryTest` / `OdontologiaRepositoryTest` (`jvmTest`, ampliados) | RF-12 (la cartera no recrea), 15/19 en odontología, 102 RF-25/27 modificadas |
| `UnificadorRendimientoTest` (`jvmTest`) | RNF: 5000 registros generados, pasada completa < 60 s y búsqueda < 1 s en JVM (referencia; en web se mide a mano) |

Comandos: `./gradlew :core:data:jvmTest` (uno solo: `--tests '*UnionDePacientesTest*'`); compilación de pantallas:
`./gradlew :features:pacientes:compileKotlinJvm :features:hc:compileKotlinJvm :features:turnos:compileKotlinJvm
:composeApp:compileKotlinWasmJs`. En Windows, `.\gradlew`.

**Prueba manual** (`devWeb` contra las copias locales, con pacientes de prueba ficticios creados para la prueba y borrados
al final; nunca producción): RF-9b, RF-16, RF-18, RF-18b (pantallas), RF-22 en pantalla (lista, selector de turno,
Deudores), RF-26 y RF-26b en la ficha con dos médicos en el mismo navegador, conteos antes/después de la limpieza y el
tiempo de la limpieza en la web (RNF).

## 10. Riesgos

- Otra pestaña del navegador con la HC abierta no está en `PacientesEnUso`: lo que escriba con un id absorbido lo repunta la
  pasada siguiente (barrido de restos).
- Absorber reusa `reemplazarPorRemoto`: su regla de `paciente_extra` («gana el que ya tenía el destino») se cambia para que
  el vínculo con la ficha **nunca** se pierda (si chocan dos fichas distintas no se absorbe: es satélite).
