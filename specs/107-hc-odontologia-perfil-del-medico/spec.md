# Spec 107 — HC de odontología: lo que ve el médico según su perfil HC

Estado: implementada (2026-12-11; falta la prueba manual del usuario)

Depende de: **106** (perfiles, catálogo y asignaciones en el servidor de odontología y en el panel). La **105** depende de
esta.

## Contexto y objetivo

Con la 106, cada médico de odontología tiene (o no) un perfil HC armado por el administrador: una lista ordenada de
secciones del catálogo de odontología con sus nombres. Esta spec define **qué ve el médico en la app** según ese perfil:
cómo se recibe y se guarda la configuración, cómo se arma la consulta, que **lo que no está en el perfil no se muestra**,
cómo oculta secciones para sí, qué pasa con los envíos de secciones fuera del perfil y qué ve un médico sin perfil.
Qué muestra y qué escribe cada sección sigue en las specs 101 a 105.

Se reutiliza lo que ya existe para clínica (spec 001): la caché del perfil en el dispositivo, separada por médico y por
historia clínica, y la preferencia de secciones ocultas con su pantalla de Configuración y el modal de la primera
consulta.

## Usuarios

- **Médico con la HC `odontologia` habilitada** (con o sin agenda), vinculado en la web.
- **Administrador** y **secretaria**: no ven historias clínicas (sin cambios).

## Historias de usuario

- HU-1. Como odontólogo, quiero ver en cada consulta las secciones de mi perfil, en su orden y con sus nombres.
- HU-2. Como odontólogo sin señal, quiero que la app siga usando mi perfil.
- HU-3. Como odontólogo, quiero ocultar para mí secciones de mi perfil que no uso, como en clínica.
- HU-4. Como odontólogo, quiero poder resolver un envío rechazado aunque su sección ya no esté en mi perfil.

## Definiciones

- **Perfil, catálogo de odontología, asignación**: como en la 106.
- **Configuración del médico**: su perfil de odontología (o «sin perfil») tal como lo informa la web (106, RF-28).
- **Secciones visibles**: las del perfil del médico menos las que ocultó para sí (RF-40).
- **Contador de envíos**: el número de envíos que faltan de toda la HC del paciente en la cabecera de la consulta (104,
  RF-30).
- **Vista sin consulta**: la vista de solo lectura de la 102 (RF-54 de la 102).

## Requisitos funcionales

### A. Configuración del médico en el dispositivo

- RF-1: CUANDO el médico abre la HC de odontología con conexión, EL SISTEMA trae su configuración vigente de la web y la
  guarda en el dispositivo en el mismo lugar que la de clínica (por médico y por historia clínica, con el código
  `odontologia`, sin pendiente de envío); un cambio que llega con una consulta abierta se aplica la próxima vez que la
  abre, sin perder lo que estaba cargando.
- RF-2: MIENTRAS no haya conexión o la configuración no se pueda traer (sin señal, licencia vencida, error), EL SISTEMA
  usa la última configuración recibida, sin vencimiento.
- RF-3: SI el médico nunca recibió la configuración y no se puede traer, ENTONCES EL SISTEMA le dice que la primera vez
  hace falta conexión (con el motivo) y no pierde nada de lo que ya tenga en el dispositivo.
- RF-4: SI la configuración trae una sección que la app no sabe mostrar, ENTONCES EL SISTEMA la omite, muestra el resto y
  avisa una vez por sesión que hace falta actualizar la app (como RF-27 de la 001).
- RF-5: CUANDO el administrador crea o cambia un perfil que usa solo secciones del catálogo, EL SISTEMA se lo muestra a
  los médicos asignados sin publicar una versión nueva de la app.

### B. Armado de la consulta

- RF-10: CUANDO el médico abre una consulta de odontología (de cualquier tipo de la web, 105) o la vista sin consulta,
  EL SISTEMA muestra la cabecera y la pestaña de datos del paciente **como hoy** (no se suma ninguna pestaña) y debajo
  sus secciones visibles, en el orden del perfil y con sus nombres.
- RF-11: EL SISTEMA **no muestra** ninguna sección que no esté en el perfil del médico, ni para editar ni para leer,
  aunque el paciente tenga datos en ella (cargados por otro médico, desde otro tipo de consulta o antes de un cambio de
  perfil). Los datos no se borran del dispositivo ni de la web. (Decisión del usuario, 2026-12-10; DW-107-1)
- RF-12: Qué secciones visibles se editan y cuáles son solo lectura lo deciden las specs 104 y 105 (las cuatro nuevas de
  la 105 son siempre solo lectura).
- RF-13: CUANDO el perfil del médico no tiene ninguna sección editable (por ejemplo, solo secciones nuevas de la 105),
  EL SISTEMA igual **crea la consulta** con «Nueva consulta», como la 104 (RF-10 de la 104), y la muestra con sus
  secciones en solo lectura. (Decisión del usuario, 2026-12-10)

### C. Ocultar secciones (como en clínica)

- RF-40: EL SISTEMA permite al médico ocultar para sí secciones de su perfil de odontología en Configuración →
  «Secciones de la historia clínica», con la lista de las secciones de su perfil (con los nombres del perfil, en su
  orden) y «Mostrar todas», guardado en su preferencia de secciones ocultas de odontología, como en clínica (001 RF-28).
  (Decisión del usuario, 2026-12-10)
- RF-41: CUANDO el médico abre por primera vez una consulta de odontología, EL SISTEMA le muestra el modal de elegir
  secciones con las de su perfil, como hoy para todas las historias clínicas (101 Q2).
- RF-42: EL SISTEMA nunca muestra, por esta preferencia, una sección que no esté en el perfil; las ocultas que quedaron
  fuera del perfil no se borran de la preferencia (vuelven ocultas si el administrador las repone) y «Mostrar todas» solo
  destapa las del perfil (como clínica).
- RF-43: SI el médico no tiene perfil o nunca recibió la configuración, ENTONCES EL SISTEMA muestra en Configuración el
  aviso de RF-30 o de RF-3 en lugar de la lista (como clínica) y no muestra el modal de la primera consulta.
- RF-44: EL SISTEMA guarda una preferencia de secciones ocultas de odontología que ya exista en el dispositivo (de antes
  de los perfiles) tal como está y la aplica sobre las secciones del perfil, **sin traducir ids**: la preferencia guarda los
  ids `odo_*` que la app ya usa (`odo_alerta_medica`, `odo_radiografias`, `odo_odontograma`, `odo_plan_tratamiento`,
  `odo_trabajo_realizado`) y el catálogo de la 106 usa esos mismos ids (las cuatro nuevas, con el mismo prefijo).

### D. Envíos de secciones que no se ven

- RF-20: SI el médico tiene envíos pendientes, rechazados o en conflicto de una sección que no está en su perfil o que
  ocultó para sí, ENTONCES EL SISTEMA los sigue enviando como la 104 y los cuenta en el contador de envíos.
- RF-21: CUANDO el médico toca el contador de envíos en una consulta y hay al menos un envío rechazado o en conflicto de
  una sección que no se ve (fuera del perfil u oculta), EL SISTEMA lista esos envíos, sin mostrar la sección, cada uno con:
  el nombre por defecto de la sección del catálogo, el dato al que se refiere y su motivo, y las acciones de la 104 que
  correspondan a su estado («Reintentar», «Descartar», «Ver lo de la web», «Enviar igual»). (Decisión del usuario,
  2026-12-10)
- RF-22: EL SISTEMA describe el dato de cada envío de RF-21 así: Alerta médica → «Alerta médica»; Odontograma →
  «Odontograma»; Radiografía → su título o, sin título, el nombre del archivo; fila del Plan de tratamiento → su fecha
  (dd/mm/aaaa) y su texto; fila del Trabajo realizado → su fecha (dd/mm/aaaa), su texto, debe y haber; alta de consulta o
  de ficha → «Consulta del <fecha>» o «Ficha del paciente». (Criterio del planificador)
- RF-23: CUANDO el médico elige «Ver lo de la web» en esa lista, EL SISTEMA hace lo mismo que en la 104 (descarta el envío
  y vuelve a leer la web) pero no muestra el dato; el envío sale de la lista. (Criterio del planificador)
- RF-24: SI no hay envíos rechazados o en conflicto de secciones que no se ven, ENTONCES tocar el contador no hace nada
  distinto de hoy; los pendientes o enviándose solo se cuentan. CUANDO la lista queda vacía, EL SISTEMA la cierra.
- RF-25: EL SISTEMA no muestra el contador ni esta lista en la vista sin consulta (que sigue como la 102, con candado):
  los envíos se resuelven desde cualquier consulta del paciente.

### E. Médico sin perfil

- RF-30: SI el médico tiene la HC de odontología habilitada pero no tiene perfil (el administrador se lo quitó, su perfil
  de la web no es 1 ni 2, o su perfil inicial fue borrado; 106 RF-44 a RF-46), ENTONCES EL SISTEMA le muestra «Falta que el
  administrador te asigne un perfil» arriba de la HC y en cada consulta.
- RF-31: MIENTRAS el médico no tenga perfil, EL SISTEMA le muestra la lista de sus consultas (105, RF-20) y le deja
  abrir cada una con su cabecera y el aviso de RF-30, **sin ninguna sección** (ni para editar ni para leer), coherente con
  RF-11. (Decisión del usuario, 2026-12-10)
- RF-32: CUANDO un médico sin perfil toca «Nueva consulta», EL SISTEMA **no crea nada** en la web ni en el dispositivo
  (ni consulta ni ficha del paciente, ni completa sus vacíos) y muestra el aviso de RF-30. (Decisión del usuario,
  2026-12-10)
- RF-33: EL SISTEMA muestra igual al médico sin perfil el contador de envíos y la lista de RF-21 (todas sus secciones
  están «fuera del perfil»), para que pueda resolver lo que tenía pendiente.

## Diferencias deliberadas

- DW-107-1: en clínica, los datos de secciones que no están en el perfil del médico se ven al final, solo lectura (001
  RF-22) o en la ficha (001 RF-34), y el médico sin perfil lee sus consultas anteriores (001 RF-19); en odontología **no
  se muestran** (RF-11) y el médico sin perfil ve sus consultas sin secciones (RF-31).

## Requisitos no funcionales

- RNF-1: **Sin migración de la base local**: la caché del perfil y la preferencia de secciones ocultas usan lo que ya
  existe para clínica.
- RNF-2: Clínica, pediatría y las demás especialidades no cambian (los cambios en la pantalla de Configuración y en el
  armado de la consulta son aditivos, por historia clínica).
- RNF-3: Web, Android e iOS.
- RNF-4: Repo público: sin datos reales ni tokens.

## Riesgos

- R-1: Por RF-11, un médico cuyo perfil no tiene Alerta médica (o Historia médica) no ve en la app una alerta o un
  antecedente cargado en la web. Se mitiga sumando la sección al perfil (106).

## Casos límite

- Médico que cambia de perfil: sus consultas siguen visibles; lo que no esté en el perfil nuevo deja de verse y vuelve a
  verse, con lo último traído, si la sección vuelve a su perfil.
- Perfil sin Alerta médica y paciente con alerta en la web: no se ve en ninguna consulta (RF-11, R-1).
- Paciente con historia médica cargada por un ortodoncista, abierto por un médico con «Odontología general»: no la ve.
- Sección fuera del perfil que la web deja de mandar: no se ve, tampoco su marca «Ya no figura en la web»; si vuelve al
  perfil, se ve con la marca que corresponda (105, RF-38 y RF-38b).
- Perfil sin Trabajo realizado: el médico no ve el saldo ni «De tus trabajos» en la HC; en Deudores (103) el paciente
  sigue figurando y el tap abre la consulta, sin la sección.
- El administrador quita del perfil una sección con envíos pendientes: siguen saliendo (RF-20); si la web los rechaza, se
  resuelven desde el contador (RF-21).
- Envío rechazado de una sección que vuelve al perfil o que el médico vuelve a mostrar: se ve otra vez en su fila, como en
  la 104, y deja de figurar en la lista del contador.
- Médico con todas las secciones de su perfil ocultas: la consulta se ve sin secciones, con el contador.
- Configuración recibida con una sección repetida (dato roto en la base): cada sección se muestra una vez, en el primer
  lugar en que aparece.
- Médico con clínica y odontología: dos configuraciones y dos preferencias de ocultas, por separado.
- Primera vez sin conexión en un dispositivo nuevo: aviso de RF-3; lo ya guardado en el dispositivo no se pierde.
- Médico sin perfil con un paciente sin ficha en la web: HC vacía (104 RF-79b) y «Nueva consulta» no crea la ficha ni la
  consulta (RF-32).
- Médico sin perfil con un envío rechazado de un paciente sin ninguna consulta listada (no hay dónde tocar el contador):
  el envío queda en la cola, sin perderse ni reenviarse solo, hasta que el médico tenga perfil o alguna consulta de ese
  paciente vuelva a listarse; entonces se resuelve desde su fila o desde el contador (RF-21).
- Médico sin perfil que toca un deudor (103): se abre su última consulta sin secciones, con el aviso (RF-31); sin
  consultas, la HC del paciente.
- Diferencia con clínica: en clínica el médico sin perfil lee sus consultas anteriores (001 RF-19); acá las ve sin
  secciones (RF-31, DW-107-1).

## Fuera de alcance

- Perfiles, catálogo, panel y asignación (106).
- Qué muestra y qué escribe cada sección (101 a 105).
- Mostrar al médico datos de secciones fuera de su perfil (RF-11).

## Criterios de finalización

- Un médico con un perfil de tres secciones reordenadas y renombradas lo ve así en web, Android e iOS, en una consulta de
  cada tipo; sin conexión ve lo último recibido; la primera vez sin conexión, el aviso.
- Un paciente con datos en una sección fuera del perfil no la muestra en ninguna pantalla; con la sección de nuevo en el
  perfil, se ve con lo último traído.
- Ocultar y «Mostrar todas» en Configuración y el modal de la primera consulta funcionan con las secciones del perfil.
- Un envío rechazado de una sección fuera del perfil se resuelve desde el contador con las cuatro acciones.
- Un perfil sin secciones editables crea la consulta con «Nueva consulta».
- Un médico sin perfil ve el aviso y sus consultas sin secciones, y «Nueva consulta» no crea nada (ni consulta ni ficha).
- Clínica igual: `DefinicionHcGeneralTest`, `EstadoConfigTest`, `ConfigHcRepositoryTest`, `PreguntaSeccionesTest` y los demás
  tests de `core:data` en verde.
- Tests nuevos en verde: estado de la configuración de odontología (RF-1 a RF-3), armado por perfil (orden, nombres,
  omitir lo desconocido, no mostrar lo de afuera aunque tenga datos), ocultas por perfil (RF-40 a RF-44), lista del
  contador (qué entra, cómo se describe cada dato, acciones, vacía), sin perfil (RF-30 a RF-33).

## Dudas abiertas

Ninguna.

Historial de decisiones:

- 2026-12-10 (usuario, en la 106 original): el perfil decide solo las secciones; lo que no está en el perfil no se
  muestra (RF-11, DW-107-1); envíos rechazados o en conflicto de secciones fuera del perfil desde el contador de la
  cabecera, sin mostrar la sección.
- 2026-12-10 (usuario, tras la QA del reviewer): (A2) perfil sin secciones editables: «Nueva consulta» crea igual (RF-13);
  (A3) ocultar secciones por médico se mantiene como en clínica, dentro del perfil (RF-40 a RF-44); (A4) esta spec nace de
  dividir la 106.
- 2026-12-10 (planificador, tras la QA): la pestaña de datos del paciente queda como hoy (RF-10; la HC de odontología ya
  la tiene); qué dato describe cada envío (RF-22); «Ver lo de la web» sin mostrar el dato (RF-23); contador sin
  rechazados fuera del perfil (RF-24); la vista sin consulta sin contador (RF-25); las ocultas por el médico también entran
  en la lista del contador (RF-20, RF-21); el médico sin perfil también ve el contador (RF-33).
- 2026-12-10 (usuario, Q1 y Q2): el médico sin perfil ve la lista de sus consultas y cada una con su cabecera y el aviso,
  sin secciones (RF-31); «Nueva consulta» no crea nada y muestra el aviso (RF-32).
- 2026-12-10 (planificador, QA final del reviewer): ids de la preferencia de ocultas = ids del catálogo, sin traducción
  (RF-44, verificado en el código actual); caso límite del envío rechazado sin consulta donde resolverlo.
- 2026-12-11 (usuario, durante la T4): si el entorno **no tiene la URL de la HC de odontología**, la app sigue como hoy:
  definición fija de la 101, las cinco secciones, sin perfiles (ni aviso de primera vez ni de sin perfil).
- Número 107: libre en todas las ramas (reviewer, ramas locales y remotas; no hay `specs/105*` a `109*`).
