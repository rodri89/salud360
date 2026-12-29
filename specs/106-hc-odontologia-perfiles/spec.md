# Spec 106 — HC de odontología: Perfiles HC en el servidor de odontología y en el panel del administrador

Estado: aprobada (2026-12-10)

Relacionadas: **107** (lo que ve el médico según su perfil; depende de esta) y **105** (consultas de ortodoncia y
secciones nuevas; depende de esta y de la 107).

## Contexto y objetivo

En la HC general (clínica) el administrador arma **perfiles** eligiendo secciones de un catálogo, le asigna a cada médico
su perfil y la app muestra exactamente eso (spec 001; hepatología es un perfil de clínica). La HC de odontología tiene
hoy las secciones fijas en el código: las cinco de la consulta de odontología general (specs 101 a 104).

La web de odontología tiene dos composiciones según el perfil del usuario de la web: **perfil 1 → consulta de
ortodoncia** (Historia médica, Examen clínico, Examen intrabucal, Odontograma, Radiografías, Plan de pagos, Plan de
tratamiento y Trabajo realizado) y **perfil 2 → consulta de odontología general** (Alerta médica, Radiografías,
Odontograma, Plan de tratamiento y Trabajo realizado).

El usuario pidió (2026-12-10) hacer **como en clínica**: que el administrador cree los perfiles de odontología y elija qué
secciones tiene cada uno. Esta spec cubre **el servidor de odontología** (tablas, rutas de configuración, carga inicial y
asignación automática al vincularse) y **el panel del administrador** (Perfiles HC por historia clínica, editor,
alta/ficha del médico). Lo que ve el médico va en la **107**.

Los perfiles de odontología son de la **web de odontología** (dueña de la HC, constitución #2): viven en su base, en
tablas nuevas como las de clínica (autorización del usuario, 2026-12-10).

## Usuarios

- **Administrador** de Salud 360 (cuenta de administrador de turnosonlinebb, el mismo que gestiona licencias): arma los
  perfiles de odontología y se los asigna a los médicos.
- **Médico con la HC `odontologia` habilitada**: recibe su perfil (107); no edita perfiles.
- **Secretaria**: no ve perfiles (sin cambios).

## Historias de usuario

- HU-1. Como administrador, quiero crear perfiles de odontología eligiendo secciones del catálogo, ordenarlas y ponerles
  el nombre que usan los médicos.
- HU-2. Como administrador, quiero asignarle a cada odontólogo su perfil desde su ficha o al darlo de alta, también si
  tiene clínica y odontología.
- HU-3. Como administrador, quiero que al publicar ya estén armados «Odontología general» y «Ortodoncia» y asignados como
  en la web, y que un médico que se vincula después reciba el suyo solo.
- HU-4. Como administrador de clínica, quiero que los perfiles de clínica sigan funcionando igual.

## Definiciones

- **La web, la API, médico vinculado**: como en la spec 102.
- **Catálogo de odontología**: las nueve secciones que la app sabe mostrar en la HC de odontología, en este orden y con
  estos nombres por defecto: Alerta médica, Historia médica, Examen clínico, Examen intrabucal, Odontograma,
  Radiografías, Plan de pagos, Plan de tratamiento y Trabajo realizado. Agregar una sección al catálogo requiere
  programarla en la web y en la app; usarla en otro perfil no. Los ids del catálogo son los que la app ya usa para las
  cinco secciones actuales (`odo_alerta_medica`, `odo_radiografias`, `odo_odontograma`, `odo_plan_tratamiento`,
  `odo_trabajo_realizado`) y, para las cuatro nuevas de la 105, ids con el mismo prefijo `odo_` (el plan fija cuáles).
- **Perfil de odontología**: un nombre y una lista ordenada de secciones del catálogo, cada una con el nombre que se
  muestra. Tiene una sola pestaña, «Consulta», y cada sección va en el único tipo de consulta de la HC de odontología
  («Consulta»; sin telemedicina).
- **Asignación**: el perfil de odontología que usa cada médico (por su número de médico de turnos). Uno o ninguno.
- **Perfil de la web**: el perfil del usuario médico en la web de odontología (1 = ortodoncia, 2 = odontología general).
  Solo se usa para la carga inicial y la asignación automática (RF-40 a RF-46); en el panel se muestra como dato
  informativo («Perfil en la web: Ortodoncia / Odontología general / otro»).
- **Perfiles iniciales**: «Odontología general» y «Ortodoncia», tal como los crea la carga inicial; se reconocen por su
  identificador, no por su nombre.
- **Marca de asignación**: lo que el servidor guarda para saber que a un médico ya se le asignó (o quitó) un perfil alguna
  vez, sea por la carga inicial, por la asignación automática o por el administrador.

## Requisitos funcionales

### A. Catálogo

- RF-1: EL SISTEMA (la API de odontología) informa el catálogo de odontología con el id, el nombre por defecto y una
  descripción de cada sección.
- RF-2: EL SISTEMA no permite crear secciones desde el administrador: solo elegir del catálogo.
- RF-3: SI el catálogo informa una sección que la app del administrador no sabe mostrar, ENTONCES EL SISTEMA la lista
  como «requiere actualizar la app» y no permite agregarla a un perfil desde esa versión (como RF-16 de la 001).

### B. Armar perfiles (administrador)

- RF-10: CUANDO el administrador guarda un perfil de odontología con nombre y al menos una sección, EL SISTEMA lo guarda
  en la web de odontología, con todas sus secciones en el tipo «Consulta».
- RF-11: SI el nombre del perfil o de una sección está vacío o supera 60 caracteres, el perfil no tiene ninguna sección,
  tiene una sección repetida o el nombre del perfil ya lo usa otro perfil de odontología, ENTONCES EL SISTEMA no lo
  guarda y dice qué corregir (y cuál está repetida).
- RF-12: CUANDO el administrador agrega, quita o reordena secciones, o cambia el nombre que se muestra de una sección,
  EL SISTEMA guarda el cambio; el nombre cambiado vale solo en ese perfil.
- RF-13: EL SISTEMA no ofrece, en los perfiles de odontología, agregar ni renombrar pestañas ni elegir tipos de consulta
  (Consulta/Telemedicina).
- RF-14: CUANDO el administrador renombra un perfil, EL SISTEMA no cambia sus asignaciones.
- RF-15: EL SISTEMA no permite borrar un perfil que tenga médicos asignados y lo dice.
- RF-16: CUANDO el administrador duplica un perfil, EL SISTEMA crea «Copia de <nombre>» (con un número si ya existe) con
  las mismas secciones, orden y nombres.
- RF-17: SI la web rechaza o no recibe un cambio, ENTONCES EL SISTEMA se lo muestra al administrador con el motivo y
  conserva en pantalla lo que estaba editando para reintentar.
- RF-18: MIENTRAS no haya conexión (o el entorno no tenga la web de odontología), EL SISTEMA no permite editar perfiles
  ni asignaciones de odontología, y lo dice.
- RF-19: SI dos administradores guardan el mismo perfil, ENTONCES EL SISTEMA se queda con el último guardado completo.
- RF-20: EL SISTEMA muestra en la solapa «Perfiles HC» del panel un selector de historia clínica (Clínica / Odontología,
  solo las que el entorno tiene configuradas); cada una lista sus perfiles con cuántos médicos lo tienen, su catálogo y
  sus médicos asignables (los que tienen esa historia clínica habilitada en turnos). Clínica se ve y se edita
  exactamente como hoy.

### C. Asignar médicos (administrador)

- RF-25: CUANDO el administrador le asigna, cambia o quita el perfil de odontología a un médico, EL SISTEMA lo guarda en
  la web de odontología con su marca de asignación; quitarlo deja al médico sin perfil.
- RF-26: CUANDO el administrador da de alta o edita un médico con la HC `odontologia` habilitada, EL SISTEMA le ofrece
  elegir su perfil de odontología (como el de clínica, RF-18 de la 001), con el perfil de la web como dato informativo;
  un médico con las dos historias clínicas tiene un selector por cada una y un perfil de cada una, por separado.
- RF-26b: SI al dar de alta un médico con las dos historias clínicas una de las dos asignaciones falla, ENTONCES EL
  SISTEMA crea igual el usuario, guarda la otra asignación y avisa «Usuario <mail> creado; no se pudo asignar el perfil
  de <Clínica|Odontología>: <motivo>. Asignalo en Perfiles HC»; si fallan las dos, nombra las dos.
- RF-27: SI el médico todavía no está vinculado en la web de odontología (102, RF-4), ENTONCES EL SISTEMA guarda igual la
  asignación por su número de médico de turnos y lo muestra como «no vinculado en la web».
- RF-28: EL SISTEMA (la API) acepta leer y cambiar perfiles y asignaciones solo del administrador de Salud 360 (como las
  licencias, 102 RF-38); al médico solo le informa su propia configuración (perfil con sus secciones, o «sin perfil»).
- RF-29: EL SISTEMA (la API) no controla el perfil al escribir: la escritura de la 104 y la 105 sigue aceptando todas sus
  secciones (104, RF-3); el perfil decide qué ofrece la app (107).

### D. Carga inicial y asignación automática (servidor de odontología)

- RF-40: EL SISTEMA (la API) crea, **una sola vez por base de datos** (la copia local y, al desplegar, producción, cada una
  con su propia carga), los perfiles «Odontología general» (Alerta médica, Radiografías, Odontograma, Plan de
  tratamiento, Trabajo realizado) y «Ortodoncia» (Historia médica, Examen clínico, Examen intrabucal, Odontograma,
  Radiografías, Plan de pagos, Plan de tratamiento, Trabajo realizado), en ese orden y con los nombres por defecto, y deja
  una marca de que la carga se hizo.
- RF-41: EL SISTEMA (la API), en esa carga, asigna «Ortodoncia» a los médicos vinculados cuyo perfil de la web es 1 y
  «Odontología general» a los de perfil 2, con su marca de asignación; los de otro perfil de la web quedan sin perfil y
  **sin** marca (RF-44 los vuelve a mirar).
- RF-42: EL SISTEMA (la API) no vuelve a hacer la carga inicial si ya se hizo en esa base: nunca pisa perfiles ni
  asignaciones que el administrador cambió después.
- RF-43: CUANDO un médico vinculado sin marca de asignación hace su primer pedido autenticado a la API (por ejemplo, al
  iniciar sesión o al pedir su configuración), EL SISTEMA (la API), antes de responder, le asigna el perfil inicial que
  corresponde a su perfil de la web con la regla de RF-41 y le deja la marca. Así recibe perfil un médico que se vincula
  después de la carga inicial. (Decisión del usuario, 2026-12-10) La asignación corre **solo si ese pedido está
  autorizado** (token válido, HC habilitada, médico vinculado una sola vez y licencia vigente o por vencer): con una
  respuesta de error (por ejemplo 401, 403 `licencia_vencida`, `medico_no_vinculado` o «vinculado más de una vez») no
  escribe nada y se vuelve a intentar en el próximo pedido autorizado. Es una excepción a lo que la API registra al leer
  (102 RF-7; ver sección «Lo que esta spec reemplaza»).
- RF-44: SI el perfil de la web de ese médico no es 1 ni 2, ENTONCES EL SISTEMA (la API) no le asigna nada ni le deja
  marca: queda sin perfil y se vuelve a mirar en su próximo pedido (por si cambian su perfil en la web).
- RF-45: SI el perfil inicial que le correspondería fue **borrado**, ENTONCES EL SISTEMA (la API) no lo vuelve a crear, no
  le asigna otro y le deja la marca: queda sin perfil. SI fue **renombrado o modificado**, ENTONCES se asigna igual (se
  reconoce por su identificador).
- RF-46: EL SISTEMA (la API) nunca reemplaza una asignación hecha o quitada por el administrador: la asignación automática
  corre solo para médicos **sin** marca de asignación; un médico al que el administrador le quitó el perfil sigue sin
  perfil.
- RF-47: SI más de un usuario médico activo de la web tiene el mismo número de médico de turnos (102, RF-4b), ENTONCES EL
  SISTEMA (la API) no asigna nada a ninguno, ni en la carga inicial ni automáticamente (no elige uno, como la 102).
- RF-48: EL SISTEMA (la API) no cambia el perfil de la web ni las pantallas de la web: la web sigue mostrando sus
  secciones por su perfil 1/2; la web y la app pueden mostrar secciones distintas para el mismo médico (DW-106-1).

## Lo que esta spec reemplaza

| RF anterior | Decía | Pasa a ser |
|---|---|---|
| 102 RF-7 | Al leer, la API solo registra sesiones, la licencia vencida que marca inactiva y las licencias del administrador | Además, en un pedido autorizado de un médico vinculado sin marca de asignación, registra su perfil inicial y la marca (RF-43); nada más |
| 102 RF-41b, RF-42 y RF-54; 101/102 (cinco secciones fijas) | La HC de odontología muestra siempre las cinco secciones | Las secciones las decide el perfil (107) |

## Diferencias deliberadas

- DW-106-1: la web arma la consulta por su perfil 1/2 y el tipo de consulta; la app, por el perfil HC (107).

## Cambios fuera de este repo (dependencias)

En el Laravel de odontología (copia A, rama de la API Salud 360, sin push ni producción; autorización del usuario,
2026-12-10):
- **Migración** con tablas nuevas de perfiles, sus secciones (id del catálogo, nombre, orden, tipo «Consulta»), las
  asignaciones por número de médico de turnos (una por médico, con su marca) y la marca de la carga inicial; sin tocar
  tablas de la web.
- **Rutas de configuración**: catálogo; lista, alta, cambio, baja y copia de perfiles; lista y cambio de asignaciones
  (con el perfil de la web como dato informativo); solo administrador; y la configuración del médico que pide.
- **Carga inicial** (RF-40 a RF-42) y **asignación automática** (RF-43 a RF-47) en la API.
- Las ampliaciones de lectura y escritura de la 105 van en la misma rama y se despliegan juntas con estas.

Ninguno en turnosonlinebb ni en clínica.

## Cambios compartidos en la app (panel del administrador)

Hoy el panel está hecho solo para clínica: un único repositorio de perfiles contra la API de clínica, el editor recibe
el catálogo de clínica, los médicos asignables salen de los que tienen la HC general, el alta asigna un solo perfil y el
dato «perfil en la web» está documentado como el de clínica («2 = hepatología»). Esta spec lo vuelve **por historia
clínica** de forma **aditiva**:
- dos instancias de perfiles (una por historia clínica) registradas **sin depender de los tipos genéricos** (Koin borra los
  genéricos: calificador por historia clínica o envoltorio propio, docs/trabajo-por-historia-clinica.md §5);
- catálogo, médicos asignables, alta y ficha por historia clínica;
- el «perfil en la web» se interpreta según la historia clínica (en odontología, 1 = ortodoncia, 2 = odontología general).

## Requisitos no funcionales

- RNF-1: La configuración vive en la base de la web de odontología; la app la lee y, para el administrador, la escribe a
  través de la API. Nunca queda pendiente de envío en el dispositivo.
- RNF-2: Sin migración de la base local por esta spec (la caché del médico es de la 107 y tampoco la necesita).
- RNF-3: **Clínica no cambia**: sus perfiles, su editor (pestañas, tipos Consulta/Telemedicina), sus asignaciones, el alta
  del médico y lo que ve el médico de clínica quedan iguales.
- RNF-4: Pediatría y las demás especialidades no cambian.
- RNF-5: El panel funciona en web, Android e iOS.
- RNF-6: La migración del servidor se prueba primero en una base descartable y en la copia local; nunca en producción sin
  aprobación aparte. Antes de cualquier commit en la copia A, sus volcados `.sql` de la carpeta de base de datos van al
  `.gitignore` local (como la 105, RNF-7); su contenido no se lee ni se copia.
- RNF-7: Repo público: sin datos reales ni tokens.

## Riesgos

- R-1: La web deja **perfil 1 por defecto** al dar de alta un usuario: un odontólogo general con perfil 1 recibe
  «Ortodoncia» (sin Alerta médica), en la carga inicial o al vincularse. Se corrige reasignándole el perfil desde el panel
  (desde entonces lo manda el administrador, RF-46). Asumido sin verificar producción (2026-12-10).
- R-2: En la copia local el médico de prueba tiene perfil 1 y consultas de odontología general: tras la carga inicial ve
  «Ortodoncia». Las pruebas manuales pendientes de la 103 y la 104 con ese médico cambian: asignarle «Odontología
  general» antes de pasarlas o actualizarlas.
- R-3: Si la 106 se publica sin la 105 y la 107, el perfil «Ortodoncia» tiene secciones que la app no muestra todavía. Se
  publican juntas.
- R-4: Con la regla de la 107 (lo que no está en el perfil no se muestra), un médico con «Ortodoncia» no ve la Alerta
  médica de sus pacientes. Se mitiga sumándola al perfil desde el panel.

## Casos límite

- Médico con clínica y odontología: dos perfiles, uno por historia clínica; cambiar uno no toca el otro.
- Alta con las dos historias clínicas y una asignación fallida: RF-26b.
- Perfil inicial renombrado por el administrador antes de que se vincule un médico nuevo: se le asigna igual (RF-45).
- Perfil inicial borrado: los médicos nuevos de ese perfil de la web quedan sin perfil (RF-45).
- Médico con perfil de la web 3 (u otro): sin perfil, y se vuelve a mirar en cada pedido hasta que tenga 1 o 2 o el
  administrador le asigne uno (RF-44).
- El administrador quita el perfil a un médico: queda sin perfil y la asignación automática no lo vuelve a tocar (RF-46).
- Médico vinculado dos veces en la web: sin asignación automática (RF-47); el panel lo muestra con el motivo de la 102.
- Médico no vinculado con perfil asignado por el administrador: lo recibe cuando quede vinculado (RF-27); al vincularse
  ya tiene marca, así que la asignación automática no lo pisa.
- Carga inicial en producción con perfiles ya creados a mano (no debería pasar): la marca de carga no existe, así que la
  carga crea los dos iniciales; si el nombre ya lo usa otro perfil, se agrega un número como en RF-16.
- Dos pedidos simultáneos del mismo médico sin marca: una sola asignación.

## Fuera de alcance

- Lo que ve el médico (107) y qué muestra o escribe cada sección (101 a 105).
- Que la web lea esta configuración en vez de su perfil 1/2.
- Pestañas propias, tipos de consulta o telemedicina en odontología.
- Crear secciones nuevas del catálogo.
- Perfiles por paciente o por consulta.
- Llevar la API a producción (aprobación aparte).

## Criterios de finalización

- Contra la copia local: el administrador crea un perfil de odontología con tres secciones reordenadas y renombradas, lo
  duplica, se lo asigna a un médico desde la ficha y a otro desde el alta (también con clínica y odontología a la vez).
- La carga inicial deja los dos perfiles y las asignaciones por perfil 1/2; repetirla no cambia nada; un médico que se
  vincula después recibe su perfil en su primer pedido; uno al que el administrador le quitó el perfil no lo recibe.
- Clínica igual: tests existentes en verde (`PerfilValidacionTest`, `EditorPerfilTest`, `PerfilCopiaTest`,
  `PerfilesDtoTest`, `DefinicionHcGeneralTest`, `EstadoConfigTest`, `ConfigHcRepositoryTest`, `PreguntaSeccionesTest`) y
  prueba a mano de la solapa «Perfiles HC» y del alta de un médico de clínica.
- Tests nuevos en verde: validación del perfil de odontología (RF-11, una pestaña, tipo «Consulta»), médicos asignables
  por historia clínica, alta con dos asignaciones y una fallida (RF-26b), dos instancias de perfiles resueltas por Koin
  sin confundirse; en la API, permisos, carga inicial idempotente, asignación automática (RF-43 a RF-47) y borrado con
  médicos.
- Base de la copia local igual antes y después de las pruebas, salvo las tablas nuevas; el `.gitignore` de la copia A
  excluye los volcados `.sql` antes de cualquier commit.

## Dudas abiertas

Ninguna.

Historial de decisiones:

- 2026-12-10 (usuario): spec aparte de la 105; perfiles en la base de odontología con migración en el servidor (copia A,
  sin push ni producción); base local sin cambios; un perfil por médico desde la ficha o el alta; el perfil decide solo
  las secciones; catálogo de 9; el administrador ordena y renombra con el editor de clínica y una sola pestaña
  «Consulta»; carga inicial con «Odontología general» y «Ortodoncia» por perfil 2/1 de la web.
- 2026-12-10 (usuario): lo que no está en el perfil no se muestra; envíos rechazados de secciones fuera del perfil desde el
  contador de la cabecera (ambos pasan a la 107).
- 2026-12-10 (usuario, tras la QA del reviewer): (A1) asignación automática al vincularse con la regla de la carga inicial
  (RF-43 a RF-47); (A4) la 106 se divide: queda servidor + panel; lo que ve el médico pasa a la **107**.
- 2026-12-10 (planificador, tras la QA): carga inicial una vez por base (RF-40); vinculado dos veces sin asignación
  (RF-47, derivado de 102 RF-4b); perfil inicial borrado/renombrado (RF-45); perfil de la web distinto de 1/2 sin marca
  (RF-44); secciones de odontología con el tipo «Consulta» (RF-10); alta con una asignación fallida (RF-26b); cambios
  compartidos del panel y trampa de Koin; tests de clínica nombrados; orden de riesgos.
- 2026-12-10 (usuario, Q1 y Q2 de la 107): un médico que queda sin perfil (RF-44 a RF-46) ve sus consultas sin
  secciones y no puede crear consultas desde la app hasta que tenga uno (107 RF-31, RF-32); sin cambios en esta spec.
- 2026-12-10 (planificador, QA final del reviewer): la asignación automática corre solo en pedidos autorizados (no con
  401/403, incluida la licencia vencida), coherente con la 102 (RF-5: con licencia vencida la API responde sin datos) y
  la 104 (RF-5: con licencia vencida no se escribe nada); excepción explícita a 102 RF-7 en «Lo que esta spec
  reemplaza»; ids del catálogo = los `odo_*` actuales.
- Número 106: libre en todas las ramas (reviewer, ramas locales y remotas; no hay `specs/105*` a `109*`).
