# Spec 007 — Especialidades y consultorios del administrador: los de turnos, con alta y activación en turnos

Estado: aprobada (2026-11-21), incluido el cambio de requisitos del mismo día (consultorios en turnos, RF-4, RF-8 y RF-34
a RF-44)

> Numeración: spec transversal (centena 0xx). **007 confirmado libre en todas las ramas** (locales y remotas) por el
> reviewer con `git ls-tree` (2026-11-21); en `main` local existe `006-seguridad-pacientes-turnos`. Se trabaja en la rama
> `hc_odontologia` por decisión del usuario y se avisa como **cambio compartido** (toca el panel de administración que
> usan todas las HC).

## Contexto y objetivo

El administrador quiso crear un médico desde Administración → Usuarios, eligió «Odontología» en «Especialidad (turnos)»
y turnos respondió «Falta la especialidad del médico.» (turnos rechaza el alta si la especialidad no existe en su
tabla de especialidades). Lo que se vio en el código:

- La lista de especialidades del panel sale de una **copia en el dispositivo** que **suma** lo que trae cada turnos y
  **nunca quita** lo que ya no viene. Si en el mismo navegador se usó otro turnos (por ejemplo, el local y después
  producción), quedan especialidades de los dos mezcladas, y los ids de un turnos no sirven en el otro. Lo mismo pasa
  con los consultorios. Además, lo que se guarda al iniciar sesión marca como activa la especialidad del médico.
- La pestaña «Especialidades» del panel **crea la especialidad solo en el dispositivo**, con un id propio que no es de
  turnos y con pendiente de envío (el motor de sincronización general la intenta mandar a una ruta de turnos que no
  existe). Al elegirla en el alta de un médico, la app manda una especialidad vacía y turnos la rechaza. Es la causa
  más probable del caso de «Odontología».
- El selector busca la especialidad elegida **por nombre** y se queda con la primera: con nombres repetidos puede
  tomar la equivocada.
- «Desactivar/Activar» en esa pestaña también cambia solo el dispositivo (y deja la fila pendiente de envío).
- Turnos no tiene hoy pedidos de la API para dar de alta ni para activar o desactivar una especialidad: solo la
  pantalla web de su administrador.
- En turnos, una especialidad **activa** se ofrece a los pacientes para pedir turno (la lista pública de especialidades
  y la elección de especialidad del flujo de turnos solo muestran las activas) y se informa a la app en el catálogo; una
  **inactiva** deja de ofrecerse en esas dos listas, pero sus médicos siguen con ella: el resto de las pantallas de
  turnos muestran el nombre de la especialidad del médico sin mirar si está activa, y el alta de un médico acepta
  cualquier especialidad que exista.
- El «código de HC» de la especialidad que guarda el dispositivo no lo guarda turnos y ya no decide nada (las HC se
  habilitan por médico, AGENTS.md); solo lo muestra la tabla de la pestaña y lo conservan las migraciones locales.
- **Consultorios en turnos** (visto el 2026-11-21): la tabla de turnos exige nombre, dirección, teléfono (guardado como
  **número entero**, sin ceros a la izquierda) y foto (la web pone «consultorio_sin_foto.png» si no se sube una); el
  estilo es opcional. Un consultorio **inactivo** deja de ofrecerse a los pacientes (elegir consultorio y la página de
  cada consultorio), deja de informarse a la app y a la pantalla de administración web, y **las secretarias vinculadas
  dejan de verlo** (su lista de consultorios filtra los activos); los médicos que atienden ahí conservan su consultorio,
  sus horarios y sus turnos. **Riesgo encontrado:** el envío de recordatorios de turnos de turnos busca el consultorio
  del turno **solo si está activo** y usa su dirección y teléfono sin controlar que exista: con un consultorio inactivo
  que tenga turnos por delante, ese envío falla.
- La pestaña «Consultorios» del panel también crea y activa/desactiva **solo en el dispositivo** (deja filas pendientes
  de envío).

Pedido del usuario: «dale, corregilo asi no me vuelve a pasar, y en caso de que falte en la app, si yo voy a la pestaña
de especialidades deberia poder agregarlo y que lo agregue en turnos o donde sea, pero que pueda resolver».

Objetivo: que las especialidades y los consultorios del panel sean **exactamente los del turnos con el que se
trabaja**, que nunca se mande a turnos algo que no es suyo, y que el administrador pueda **crear, desactivar y
reactivar especialidades y consultorios en turnos** (el dueño del dato) desde la app.

## Usuarios

- **Administrador**: único que ve las pestañas «Especialidades» y «Consultorios», da de alta, desactiva y activa
  especialidades y consultorios y elige
  la especialidad y el consultorio al crear o editar un médico.
- **Médico y secretaria**: no cambia nada para ellos en la app, salvo que una secretaria deja de ver un consultorio
  desactivado (RF-42). Los **pacientes** de turnos ven en su lista pública las
  especialidades activas (RF-23, RF-26).

## Historias de usuario

- HU-1. Como administrador, quiero elegir en el alta de un médico solo especialidades y consultorios que existen en el
  turnos que estoy usando, para que el alta no falle.
- HU-2. Como administrador, si falta una especialidad, quiero crearla desde la pestaña «Especialidades» y que quede en
  turnos, para elegirla enseguida.
- HU-3. Como administrador, quiero desactivar o volver a activar una especialidad en turnos desde la app.
- HU-3b. Como administrador, quiero agregar, desactivar y reactivar consultorios en turnos desde la app.
- HU-4. Como administrador que usa la app contra más de un turnos en el mismo navegador, quiero que no se mezclen.

## Definiciones

- **Turnos actual**: el turnosonlinebb al que está conectada la sesión (local o producción, según el entorno).
- **Catálogo del administrador**: la lista completa de especialidades del turnos actual, **activas e inactivas**, cada
  una con su estado y, si turnos lo informa, la cantidad de médicos activos que la tienen (pedido nuevo de turnos, solo
  para el administrador). Para los consultorios, el **catálogo de consultorios del administrador**: todos, activos e
  inactivos, con nombre, dirección, teléfono, estado y, si turnos lo informa, la cantidad de médicos activos, de
  secretarias activas vinculadas y de turnos por delante (pedido nuevo de turnos).
- **Catálogo común**: el catálogo de siempre, que informa solo especialidades activas y consultorios activos.
- **Vigente**: una especialidad que vino en el **último catálogo del administrador completo y correcto** del turnos actual;
  un consultorio que vino en el último catálogo de consultorios del administrador completo y correcto del turnos actual. Lo demás que haya en el
  dispositivo (de otro turnos, que turnos ya no informa o creado solo en el dispositivo) es **no vigente**.
- **Elegible**: una especialidad o un consultorio vigente y **activo** en turnos, siempre que el último catálogo
  sea **del turnos actual** (RF-9). Es lo único que se ofrece en los selectores del alta y de la tarjeta del médico.
- **Nombre normalizado**: el nombre sin espacios al principio ni al final, con un solo espacio entre palabras, en
  minúsculas y sin tildes ni diéresis («Odontología» = «odontologia» = « ODONTOLOGIA »).

## Requisitos funcionales

### Listas, vigencia y selectores

- RF-1: EL SISTEMA ofrece en los selectores «Especialidad (turnos)» y «Consultorio» del alta de un médico y de su tarjeta
  **solo las especialidades y los consultorios elegibles**, ordenados por nombre.
- RF-2: EL SISTEMA muestra en la pestaña «Especialidades» todas las especialidades vigentes, activas e inactivas, con las
  columnas «Especialidad», «Estado» («Activa» / «Inactiva») y la acción; la columna de historia clínica se quita (el dato
  se conserva en el dispositivo).
- RF-3: CUANDO llega un catálogo del administrador completo y correcto del turnos actual, EL SISTEMA deja vigentes
  exactamente las especialidades que vinieron, con el nombre y el estado que informa turnos, marca no vigentes las demás
  del dispositivo y recuerda de qué turnos vino ese catálogo. **Solo este catálogo decide la vigencia y el estado de las
  especialidades.**
- RF-4: CUANDO llega un catálogo de consultorios del administrador completo y correcto del turnos actual, EL SISTEMA deja
  vigentes exactamente los consultorios que vinieron, con el nombre, la dirección, el teléfono y el estado que informa
  turnos, marca no vigentes los demás y recuerda de qué turnos vino. **Solo ese catálogo decide la vigencia y el estado de
  los consultorios.** El catálogo común no cambia la vigencia ni el estado de especialidades ni de consultorios.
  (Cambio del 2026-11-21: antes decidía el catálogo común)
- RF-5: CUANDO se inicia sesión (o se refresca el perfil) y llega la especialidad o el consultorio del médico, EL SISTEMA
  no cambia la vigencia ni el estado de lo que ya conoce; SI es una especialidad o un consultorio que el dispositivo no
  conocía, ENTONCES lo agrega como no vigente, solo para mostrar su nombre en la tarjeta del médico.
- RF-6: SI un catálogo no se pudo traer o vino incompleto o con error, ENTONCES EL SISTEMA no cambia qué es vigente ni su
  estado y muestra el motivo en la pestaña («No se pudo actualizar la lista de turnos: <motivo>»).
- RF-7: EL SISTEMA no borra del dispositivo las especialidades ni los consultorios no vigentes: los oculta de listas y
  selectores, y los sigue usando solo para mostrar el nombre en la tarjeta de un médico que ya los tenía.
- RF-8: EL SISTEMA trae los catálogos del turnos actual (el común y los dos del administrador) al abrir el panel de
  administración y cuando el administrador toca «Actualizar» en la pestaña «Especialidades» o en «Consultorios».
- RF-9: MIENTRAS el último catálogo guardado sea de **otro** turnos que el actual (se cambió de entorno, también sin
  conexión), EL SISTEMA no considera elegible ninguna especialidad ni ningún consultorio, y avisa en la pestaña y en el
  alta «La lista es de otro turnos: tocá Actualizar (hace falta conexión)» hasta traer el catálogo de este turnos.
- RF-10: EL SISTEMA identifica lo elegido en un selector por su identidad, no por su nombre; SI dos elegibles tienen el
  mismo nombre, ENTONCES los muestra distinguibles (por ejemplo «Odontología (1)» y «Odontología (2)», en el orden en que
  los informa turnos).
- RF-11: SI al crear un médico (o al guardar su especialidad o su consultorio) lo elegido no es elegible, ENTONCES EL
  SISTEMA no manda nada a turnos y avisa «La especialidad «<nombre>» no está disponible en turnos: tocá Actualizar en
  Especialidades o agregala desde ahí» (o «El consultorio «<nombre>» no está en turnos: tocá Actualizar»).
- RF-12: SI al dar de alta un usuario con rol **médico** no hay ninguna especialidad elegible (o ningún consultorio
  elegible), ENTONCES EL SISTEMA lo avisa («No hay especialidades activas en turnos. Agregá una desde la pestaña
  Especialidades» / «No hay consultorios en turnos») y no deja crear ese médico. El alta de una secretaria o de un
  administrador no se frena por esto.

### Alta de una especialidad en turnos

- RF-13: EL SISTEMA muestra en la pestaña «Especialidades» el formulario «Nueva especialidad» con el campo «Nombre»
  (obligatorio, hasta 255 caracteres) y el botón «Agregar en turnos».
- RF-14: CUANDO el administrador toca «Agregar en turnos» con un nombre válido, EL SISTEMA pide a turnos el alta y,
  recién con la respuesta afirmativa, agrega la especialidad al dispositivo como vigente y activa con la identidad que
  devolvió turnos, vacía el campo y avisa «Especialidad «<nombre>» agregada en turnos»; queda elegible enseguida.
- RF-15: SI el nombre está vacío o solo con espacios, ENTONCES EL SISTEMA no deja tocar «Agregar en turnos».
- RF-16: SI ya hay una especialidad vigente y **activa** con el mismo nombre normalizado, ENTONCES EL SISTEMA no pide nada
  a turnos y avisa «Ya existe la especialidad «<nombre existente>»».
- RF-17: CUANDO en turnos existe una especialidad **inactiva** con el mismo nombre normalizado, «Agregar en turnos» la
  **reactiva** en lugar de crear otra; con la respuesta, EL SISTEMA la deja vigente y activa y avisa «Se reactivó la
  especialidad «<nombre>» en turnos». (Decisión del usuario, 2026-11-21)
- RF-18: SI turnos responde que ya existe una especialidad activa con ese nombre normalizado (la lista del dispositivo
  estaba vieja), ENTONCES EL SISTEMA no agrega nada, avisa «Ya existe la especialidad «<nombre>» en turnos» y actualiza
  la lista (RF-8).
- RF-19: SI no hay conexión, turnos rechaza el pedido, la sesión venció o el que lo pide no es administrador, ENTONCES
  EL SISTEMA no cambia nada en el dispositivo, deja escrito el nombre y muestra el motivo («Sin conexión: la
  especialidad no se creó», el mensaje de turnos, etc.).
- RF-20: SI el turnos actual todavía no tiene el pedido (responde «ruta no encontrada», distinto de «especialidad no
  encontrada»), ENTONCES EL SISTEMA no cambia nada y avisa «Este turnos todavía no permite cambiar especialidades desde la
  app». Vale también para activar y desactivar (RF-24) y para el catálogo del administrador (RF-3: sin él, la vigencia
  queda como estaba y se avisa lo mismo).
- RF-21: MIENTRAS el pedido de alta está en curso, EL SISTEMA no deja tocar «Agregar en turnos» otra vez.
- RF-22: EL SISTEMA no pide en el formulario «Historia clínica asociada»: turnos no la guarda y las historias clínicas se
  habilitan por médico (spec 005-agenda y AGENTS.md). Lo que el dispositivo ya tenía en ese dato no se borra.
- RF-23: La especialidad creada queda activa y, como cualquier especialidad activa de turnos, aparece en la lista
  pública donde los pacientes eligen especialidad aunque todavía no tenga médicos. (Decisión del usuario, 2026-11-21)

### Desactivar y activar en turnos

- RF-24: EL SISTEMA ofrece en cada fila de la pestaña «Especialidades» «Desactivar» (si está activa) o «Activar» (si
  está inactiva); el cambio se hace **en turnos**: CUANDO turnos responde, EL SISTEMA deja en el dispositivo **el estado
  que devolvió turnos** (aunque otro administrador lo haya cambiado antes y no coincida con lo pedido), avisa
  «Especialidad «<nombre>» desactivada en turnos» o «… activada en turnos» según ese estado, y actualiza la lista
  (RF-8); antes de la respuesta, la fila no cambia.
- RF-25: CUANDO el administrador toca «Desactivar», EL SISTEMA pide confirmación con el texto «Los pacientes no van a
  poder elegir «<nombre>» para pedir turno y no se va a poder asignar a médicos nuevos. Los médicos activos que ya la
  tienen (<cantidad>, <según turnos | según este dispositivo>) no cambian.»: la cantidad es la que informa turnos en el
  catálogo del administrador y, si turnos no la informa, la de la copia del dispositivo, y el texto dice cuál; si
  cancela, no pasa nada.
- RF-26: CUANDO se desactiva una especialidad, EL SISTEMA (turnos) no cambia nada de los médicos que la tienen: siguen con
  esa especialidad, con su agenda y sus turnos. La especialidad deja de ofrecerse a los pacientes en la lista pública y
  deja de ser elegible en la app (RF-1). **Se puede desactivar aunque tenga médicos activos**, con la confirmación de
  RF-25. (Decisión del usuario, 2026-11-21)
- RF-27: SI no hay conexión, turnos rechaza el pedido, la sesión venció o el que lo pide no es administrador, ENTONCES EL
  SISTEMA no cambia el estado en el dispositivo y muestra el motivo («Sin conexión: no se cambió la especialidad», el
  mensaje de turnos, etc.).
- RF-28: SI turnos responde que la especialidad no existe («especialidad no encontrada»), ENTONCES EL SISTEMA no cambia
  nada, avisa «La especialidad «<nombre>» ya no existe en turnos» y actualiza la lista (RF-8).
- RF-29: MIENTRAS el pedido de una fila está en curso, EL SISTEMA no deja tocar otra vez su botón.
- RF-30: CUANDO una especialidad se activa, vuelve a ser elegible y a ofrecerse a los pacientes en turnos.

### Nada local que se haga pasar por turnos

- RF-31: EL SISTEMA no crea, desactiva ni activa especialidades solo en el dispositivo y no deja ninguna especialidad ni
  consultorio pendiente de envío.
- RF-32: CUANDO se aplica esta versión, EL SISTEMA deja sin pendiente de envío todas las especialidades y los
  consultorios del dispositivo, sin borrarlos: los creados solo en el dispositivo (sin identidad de turnos) quedan no
  vigentes; los de turnos que habían quedado pendientes por un «Desactivar/Activar» local quedan no elegibles hasta que
  el próximo catálogo de su turnos (RF-3, RF-4) les devuelva el estado que informa turnos.
- RF-33: EL SISTEMA (turnos) responde el alta, la activación, la desactivación y los catálogos del administrador
  (especialidades y consultorios) solo al administrador de Salud 360.

### Consultorios en turnos (cambio del 2026-11-21)

- RF-34: EL SISTEMA muestra en la pestaña «Consultorios» todos los consultorios vigentes, activos e inactivos, con las
  columnas «Consultorio», «Dirección», «Teléfono», «Estado» y la acción, y el botón «Actualizar» (RF-8).
- RF-35: EL SISTEMA muestra el formulario «Nuevo consultorio» con «Nombre» (obligatorio, hasta 255 caracteres),
  «Dirección» (obligatoria, hasta 255), «Teléfono» (obligatorio, solo dígitos, hasta 15) y el botón «Agregar en turnos»,
  que no se puede tocar con algún campo vacío o inválido; SI el teléfono tiene otra cosa que dígitos (se aceptan espacios,
  guiones y paréntesis, que se quitan), ENTONCES lo avisa «El teléfono tiene que tener solo números».
- RF-36: CUANDO el administrador toca «Agregar en turnos» con datos válidos, EL SISTEMA pide a turnos el alta y, recién con
  la respuesta afirmativa, agrega el consultorio al dispositivo como vigente y activo con la identidad y los datos que
  devolvió turnos, vacía el formulario y avisa «Consultorio «<nombre>» agregado en turnos»; queda elegible enseguida.
- RF-37: SI ya hay un consultorio vigente y activo con el mismo nombre normalizado, ENTONCES EL SISTEMA no pide nada a
  turnos y avisa «Ya existe el consultorio «<nombre existente>»»; SI lo responde turnos, ENTONCES avisa «Ya existe el
  consultorio «<nombre>» en turnos» y actualiza la lista.
- RF-38: CUANDO en turnos existe un consultorio **inactivo** con el mismo nombre normalizado, «Agregar en turnos» lo
  **reactiva** en lugar de crear otro, con la dirección y el teléfono que ya tenía en turnos (los escritos en el formulario
  no se usan), y EL SISTEMA avisa «Se reactivó el consultorio «<nombre>» en turnos, con la dirección y el teléfono que
  tenía». (Decisión del usuario, 2026-11-21)
- RF-39: EL SISTEMA ofrece en cada fila «Desactivar» o «Activar»; el cambio se hace **en turnos** con las mismas reglas que
  las especialidades (RF-24, RF-27 a RF-29): la fila cambia con el estado que devuelve turnos, sin conexión o con error no
  cambia nada y se avisa, y no se puede tocar dos veces mientras el pedido está en curso.
- RF-40: CUANDO el administrador toca «Desactivar» un consultorio, EL SISTEMA pide confirmación con el texto «Los pacientes
  no van a poder elegir «<nombre>» para pedir turno y no se va a poder asignar a médicos nuevos. Las secretarias
  vinculadas (<n>) dejan de verlo. Los médicos que atienden ahí (<n>) y sus turnos no cambian. (<según turnos | según
  este dispositivo>)»; las cantidades son las que informa turnos y, si no las informa, las de la copia del dispositivo.
- RF-41: SI el consultorio tiene **turnos por delante** según turnos, ENTONCES EL SISTEMA (turnos) no lo desactiva y
  responde la cantidad, y la app avisa ««<nombre>» tiene <n> turnos por delante: no se puede desactivar hasta que no
  tenga turnos pendientes» (evita que fallen los recordatorios de esos turnos). (Decisión del usuario, 2026-11-21)
- RF-42: CUANDO se desactiva un consultorio, EL SISTEMA (turnos) no cambia a los médicos, sus horarios ni sus turnos, ni
  borra el vínculo de las secretarias; al reactivarlo, las secretarias vinculadas lo vuelven a ver.
- RF-43: Los avisos de «turnos sin el pedido» (RF-20), «no existe en turnos» (RF-28, con «El consultorio «<nombre>» ya no
  existe en turnos») y sin conexión o rechazo (RF-19, RF-27) valen igual para los consultorios.
- RF-44: EL SISTEMA no crea, activa ni desactiva consultorios solo en el dispositivo; la pestaña «Consultorios» ya no
  guarda nada local (RF-31). El estilo y la foto del consultorio no se piden ni se cambian.
  > **[Reemplazado en parte por la 010, 2026-12-23]** La segunda oración ya no rige: desde la spec 010
  > (`010-consultorio-colores-icono`) la pestaña «Consultorios» lee y cambia en turnos el ícono y el estilo. El «nada
  > local» de este RF significa «nada cambiado solo en el dispositivo»: guardar una copia de lo que informa turnos (para
  > el tema y sin conexión) está permitido.

## Requisitos no funcionales

- RNF-1: Funciona en web, Android e iOS.
- RNF-2: Sin cambios en el esquema de la base local si se puede. **Riesgo para el plan:** guardar si una especialidad o
  un consultorio es vigente y de qué turnos vino el último catálogo (RF-3, RF-4, RF-9) puede requerir una migración
  local; esta spec no lo decide: el plan lo evalúa y, si hace falta, lo pregunta al usuario reservando el número.
- RNF-3: Sin datos reales ni tokens en el repo; las pruebas contra turnos se hacen en la copia local.
- RNF-4: Producción (subir los pedidos nuevos de turnos, publicar la app) requiere aprobación aparte.

## Dependencias fuera de este repo

En el **Laravel de turnos** (`TurnosOnlineBB`, copia local primero, en una rama sin push como en la 102; producción con
aprobación aparte), API Salud 360, todo **solo para el administrador** y con su test de reglas (nombre normalizado,
duplicados, reactivación):

1. **Alta de especialidad**: recibe el nombre; rechaza vacío o de más de 255 caracteres; si existe una **activa** con el
   mismo nombre normalizado, responde «duplicado» con el nombre existente; si existe una **inactiva**, la reactiva y lo
   informa; si no, la crea activa con la foto **vacía** (la columna es obligatoria; igual que la pantalla web de turnos
   cuando no se sube foto) y sin color. Devuelve la identidad, el nombre, el estado y si se creó o se reactivó.
2. **Activar o desactivar una especialidad**: recibe la identidad y el estado nuevo; no toca a los médicos; devuelve el
   estado que quedó. Si la especialidad no existe responde con un código propio («especialidad no encontrada»), distinto
   del «ruta no encontrada» de un turnos que todavía no tiene el pedido.
3. **Catálogo del administrador**: todas las especialidades, activas e inactivas, con su estado y, si se puede, la
   cantidad de médicos activos que tiene cada una. Para el resto de los usuarios el catálogo común no cambia.

Para los **consultorios** (cambio del 2026-11-21), con su test de reglas:

4. **Alta de consultorio**: recibe nombre, dirección y teléfono; rechaza vacíos, nombre o dirección de más de 255 y un
   teléfono que no sea solo dígitos (hasta 15); si existe uno **activo** con el mismo nombre normalizado, responde
   «duplicado» con el nombre existente; si existe uno **inactivo**, lo reactiva sin cambiar sus datos y lo informa; si no,
   lo crea activo con la foto «consultorio_sin_foto.png» (como la pantalla web de turnos) y sin estilo. Devuelve la
   identidad, los datos guardados, el estado y si se creó o se reactivó.
5. **Activar o desactivar un consultorio**: recibe la identidad y el estado nuevo; no toca médicos, horarios, turnos ni
   vínculos de secretarias; al desactivar, si tiene turnos por delante, no lo desactiva y responde la cantidad; devuelve el estado que quedó; si no existe, «consultorio no encontrado» (distinto de «ruta no
   encontrada»).
6. **Catálogo de consultorios del administrador**: todos, activos e inactivos, con nombre, dirección, teléfono, estado y,
   si se puede, la cantidad de médicos activos, de secretarias activas vinculadas y de turnos por delante.

## Casos límite

- Navegador usado antes contra el turnos local y ahora contra producción: hasta traer el catálogo de producción no hay
  nada elegible y se avisa (RF-9); después, solo las de producción (RF-3, RF-4).
- Cambio de entorno sin conexión: nada elegible y el aviso de RF-9; el alta de un médico no se puede hacer igual (pide
  conexión).
- Inicio de sesión de un médico cuya especialidad está inactiva en turnos: no la reactiva en el dispositivo (RF-5).
- Producción no tiene «Odontología»: no aparece en el selector; el administrador la agrega desde «Especialidades» y
  queda en turnos (RF-14).
- Producción tiene «Odontología» inactiva: «Agregar en turnos» la reactiva (RF-17).
- «Odontología» creada antes solo en el dispositivo: queda oculta y deja de estar pendiente de envío (RF-32).
- Especialidad de turnos desactivada antes solo en el dispositivo: deja de estar pendiente y vuelve al estado que informe
  turnos en el próximo catálogo; hasta entonces no se ofrece (RF-32).
- Médico que ya tenía una especialidad que turnos dejó de informar o desactivó: su tarjeta sigue mostrando el nombre,
  pero esa especialidad no se ofrece para elegir (RF-7, RF-26).
- Desactivar una especialidad con médicos activos: se puede, con la confirmación que dice cuántos y según quién (RF-25,
  RF-26).
- Dos administradores cambian la misma especialidad: cada uno ve el estado que devolvió turnos y la lista se actualiza
  (RF-24).
- Activar y desactivar seguido: cada pedido espera su respuesta; la fila muestra lo que confirmó turnos (RF-24, RF-29).
- Dos especialidades con el mismo nombre en turnos: se muestran distinguibles y se elige la correcta (RF-10).
- «Odontologia» y «Odontología»: es el mismo nombre normalizado; no se crea una segunda (RF-16 a RF-18).
- Catálogo que falla al abrir el panel: listas y estados quedan como estaban y se avisa (RF-6).
- Sin conexión al agregar, activar o desactivar: no cambia nada y se avisa (RF-19, RF-27).
- Turnos viejo sin los pedidos nuevos: «Este turnos todavía no permite cambiar especialidades desde la app» (RF-20).
- Especialidad borrada en turnos mientras se la desactivaba: «ya no existe en turnos» y se actualiza la lista (RF-28).
- Alta de una secretaria sin especialidades ni consultorios elegibles: se puede (RF-12).
- Consultorios (cambio del 2026-11-21):
  - Teléfono con 0 adelante («0291…»): turnos lo guarda como número y queda sin el 0; la app muestra lo que devolvió
    turnos (RF-36).
  - Teléfono con espacios, guiones o paréntesis: se quitan; con letras u otros signos, no se puede agregar (RF-35).
  - Producción tiene «Centro» inactivo: «Agregar en turnos» lo reactiva con sus datos de antes (RF-38).
  - Desactivar un consultorio con turnos por delante: turnos no lo deja y se avisa la cantidad (RF-41).
  - Desactivar uno con médicos o secretarias y sin turnos por delante: se puede, con la confirmación que dice cuántos
    (RF-40); una secretaria que solo tenía ese consultorio deja de verlo hasta que se reactive (RF-42).
  - Consultorio creado antes solo en el dispositivo: queda oculto y sin pendiente de envío (RF-32, RF-44).

## Fuera de alcance

- Editar el nombre, la foto o el color de una especialidad.
- Editar el nombre, la dirección, el teléfono, la foto o el estilo de un consultorio (el alta y la activación sí están,
  RF-34 a RF-44).
  > **[Reemplazado en parte por la 010, 2026-12-23]** La foto (ícono) y el estilo de un consultorio activo sí se editan
  > desde la spec 010; nombre, dirección y teléfono siguen fuera de alcance.
  > **[Reemplazado en parte por el cambio de la 010 aprobado el 2026-12-28]** Nombre, dirección y teléfono de un
  > consultorio **activo** también se editan en turnos desde la pestaña «Consultorios» (RF-56 a RF-61b de la 010). En
  > este punto solo queda fuera de alcance editar un consultorio inactivo. También, nombre, dirección y
  > teléfono de los consultorios que vienen en el catálogo común se actualizan al iniciar sesión y al abrir la app
  > (RF-61f de la 010): es una excepción, solo para esos tres datos, a la regla de esta spec de que el catálogo común no
  > cambia los datos de un consultorio ya conocido. El estado y la vigencia siguen como acá.
- Arreglar en turnos el envío de recordatorios con un consultorio inactivo (RF-41 lo evita al no dejar desactivar uno con
  turnos por delante).
- Cambiar desde la app la especialidad o el consultorio de un médico **en turnos** (la tarjeta del médico sigue
  guardando esos datos solo en el dispositivo, como hoy; AGENTS.md).
- Producción (RNF-4).

## Criterios de finalización

- Con el turnos local: se agrega una especialidad desde la app, aparece en la web de turnos y se elige enseguida para
  crear un médico, que turnos acepta; se desactiva y deja de ofrecerse a los pacientes y en la app, sin tocar a sus
  médicos; se vuelve a activar.
- Con el turnos local: se agrega un consultorio desde la app (aparece en la web de turnos y se elige en el alta de un
  médico), se desactiva uno sin turnos por delante (sale de la lista pública y de la secretaria vinculada, los médicos no
  cambian) y se reactiva; uno con turnos por delante no se deja desactivar.
- Tras usar el navegador contra dos turnos distintos, los selectores muestran solo especialidades y consultorios del
  actual (y nada antes de traer su catálogo).
- Nada no elegible llega a turnos en un alta (RF-11) y nada de esto queda pendiente de envío (RF-31, RF-32).
- Tests en verde (app y turnos); prueba manual con `devWeb` contra el turnos local.

## Dudas abiertas

Ninguna.

## Historial de decisiones

- 2026-11-21 (usuario): el selector «Consultorio» sigue la misma regla de vigencia, sin alta de consultorios; «Agregar en
  turnos» reactiva una especialidad inactiva con el mismo nombre; «Desactivar/Activar» se queda y cambia **en turnos**
  (pedido nuevo de turnos; la copia local cambia con la respuesta); la especialidad nueva queda activa y aparece en la
  lista pública, como el alta desde la web de turnos.
- 2026-11-21 (revisión QA del reviewer, con observaciones):
  - Número 007 confirmado libre en todas las ramas.
  - B1 (usuario): se puede desactivar una especialidad con médicos activos, con la confirmación que dice cuántos y que no
    cambian (RF-25, RF-26).
  - B2: solo el catálogo del administrador decide la vigencia y el estado de las especialidades; el catálogo común y el
    inicio de sesión no los cambian (RF-3 a RF-5).
  - Menores, con la sugerencia del reviewer: limpiar también filas de turnos pendientes por un desactivar local (RF-32);
    entorno cambiado sin conexión (RF-9); códigos distintos para «ruta no encontrada» y «especialidad no encontrada»
    (RF-20, RF-28); dos administradores (RF-24); RF-12 solo para el rol médico; cantidad de médicos «según turnos» o
    «según este dispositivo» (RF-25); se quita la columna de HC de la tabla, el dato se conserva porque lo usan las
    migraciones locales (RF-2); foto vacía obligatoria en el alta de turnos; riesgo de migración local para el plan
    (RNF-2); RF renumerados en orden.
- 2026-11-21 (usuario, cambio de requisitos con la spec aprobada): la pestaña «Consultorios» también crea y
  activa/desactiva **en turnos**, con las mismas reglas que las especialidades (dueño = turnos, la copia cambia con la
  respuesta, errores visibles, nada solo local, duplicados por nombre normalizado, inactivo con el mismo nombre →
  reactivar, desactivar con confirmación). Nuevos RF-34 a RF-44, RF-4 y RF-8 ajustados, dependencias 4 a 6.
- 2026-11-21 (usuario): aprobó el agregado de consultorios; un consultorio con turnos por delante **no** se desactiva
  (turnos lo rechaza y la app avisa cuántos, RF-41); al reactivar uno inactivo se usan sus datos de antes, no los del
  formulario, y se avisa (RF-38).
