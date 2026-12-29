# Spec 011 — Antecedentes de pediatría como en la web (lista de personales y nota de familiares)

Estado: aprobada (2026-12-28: D1 a D19, cambio de formato de escritura hacia la API de pediatría —D19, A3, A6— y
migración local en principio)

## Contexto y objetivo

Un especialista que usa la HC de pediatría en la app y en la web reportó dos cosas:

1. En «Antecedentes personales» la app muestra **un solo ítem** y en la web ve **varios** (8 en su paciente).
2. En «Antecedentes familiares» la web muestra el contenido de **«Nota:»** y la app lo muestra vacío.

Verificado en el código de los dos repos el 2026-12-28 (copia local de la web y de la API de pediatría, rama
`salud360-api`; app en `origin/main`):

- **Personales en la web son una lista de ítems por paciente.** Cada ítem es una ficha completa (enfermedad
  actual, internaciones, alergias, Qx, traumatismos, transfusiones, otro) de **una** consulta (como máximo uno por
  consulta), con un número correlativo. La web abre en el último ítem (en una consulta pasada, en el de esa
  consulta), los recorre uno por vez con «<» y «>» buscando por número del 1 a la cantidad, y los muestra **solo
  para leer**. Un ítem nuevo se crea **solo** con «Nuevo», que existe únicamente en una consulta nueva: arranca
  **vacío**, recién ahí se habilitan los campos, y toma el número «cantidad de ítems + 1», contando los ítems
  activos de consultas activas. Después de «Guardar» no se vuelve a guardar. No hay tope de 8.
- **Las casillas de personales son de tres estados** (Sí, No, sin cargar): la web solo pone Sí o No si el médico lo
  elige, y al pasar a «No» borra el detalle.
- **Internaciones en la web:** se cargan desde el ítem que se está mostrando, que en una consulta nueva es el
  recién creado con «Nuevo» (antes los campos están bloqueados). Cada internación guarda de qué ítem cuelga, se
  numera dentro de ese ítem y se recorre con su propio anterior/siguiente; al guardar una, la web marca
  «Internaciones: Sí» en ese ítem.
- **Familiares en la web son una ficha por consulta, y vale la última.** La web muestra siempre la ficha activa más
  reciente del paciente (la de mayor id, sin importar el estado de su consulta). Al guardar escribe la ficha
  **entera** en la consulta actual, con cada casilla en Sí o No (nunca deja «sin cargar»): en la práctica, una copia
  de la anterior con los cambios del médico.
- **La app no entiende ninguna de las dos cosas.** La API, al leer una consulta, devuelve solo la ficha de
  personales y la de familiares **de esa consulta**, y la app guarda un único valor por casilla y paciente: cada
  consulta que se abre pisa a la anterior y quedan casillas del ítem viejo. La app trata las casillas como
  tildado/destildado: destildar manda «No». Las internaciones se ven en una lista única del paciente.
- **La nota de familiares no viaja.** La API no la lee ni la escribe; lo escrito en la app se descarta en el
  servidor **sin aviso**.
- **Riesgo actual de escritura.** Tocar una casilla en una consulta sin ficha crea en la web una ficha **solo con
  esa casilla** (el resto «sin cargar», sin nota). En familiares, la web la muestra como vigente y «desaparecen» la
  nota y las demás casillas (las fichas viejas no se borran). En personales, el ítem creado por la API queda **con
  número 0**: la web no lo alcanza con «<»/«>»; lo mismo pasa con el ítem vacío que la API crea para colgar una
  internación cargada desde la app. La API tampoco permite vaciar un detalle (ignora el vacío).
- La app ofrece una «Nota» en los **personales** de pediatría, pero la ficha de la web no tiene nota.
- Perinatales y neonatales no sufren esto (una sola ficha por paciente). Las secciones de la consulta prenatal son
  de la consulta, no antecedentes del paciente.

**Objetivo:** que en pediatría el médico vea y cargue en la app los antecedentes personales y familiares como en la
web, que lo cargado llegue completo a la web sin fichas incompletas ni ítems sin número, y que nada se descarte sin
aviso.

## Usuarios

- Médico con la HC de pediatría habilitada en turnos, con o sin agenda, en los tipos de consulta de pediatría con
  pestañas de antecedentes personales y familiares (control de salud, enfermedad, telemedicina).
- La secretaria y el administrador no ven historias clínicas: sin cambios.
- Las demás HC (clínica, hematología, cardiología y las declarativas) comparten la pantalla y el almacenamiento de
  antecedentes: no deben cambiar.

## Historias de usuario

- HU-1. Como pediatra, quiero ver en la app todos los ítems de antecedentes personales de mi paciente, como en la
  web, para no perder información de consultas anteriores.
- HU-2. Como pediatra, quiero crear con «Nuevo ítem» el ítem de antecedentes personales de la consulta de hoy, con
  sus internaciones, y que en la web aparezca como un ítem más, numerado, sin pisar los anteriores.
- HU-3. Como pediatra, quiero elegir entre ver los ítems uno por vez (como en la web) o todos juntos.
- HU-4. Como pediatra, quiero ver y escribir la nota de antecedentes familiares en la app y encontrarla igual en la
  web.
- HU-5. Como pediatra, quiero que si cambio una casilla de familiares en la app, la web siga mostrando la ficha
  completa.
- HU-6. Como pediatra, quiero que una casilla quede «sin cargar» mientras no elija Sí o No, como en la web.
- HU-7. Como pediatra sin señal, quiero ver lo último que se leyó y cargar igual, para que se envíe al volver la
  conexión.

## Definiciones

- **Casilla de tres estados:** casilla de personales o familiares de pediatría con los valores Sí, No y «sin
  cargar». «Sin cargar» es el valor con que nace y no equivale a «No».
- **Ítems del paciente:** los ítems de personales activos cuya consulta está activa en la web, más el de la
  consulta abierta aunque esa consulta todavía no esté activa (el mismo conjunto que recorre la web).
- **Número de ítem nuevo:** la cantidad de ítems activos del paciente con consulta activa, más 1: exactamente lo que
  calcula «Nuevo» de la web.
- **Ítem de la consulta abierta:** el ítem que pertenece a la consulta que el médico tiene abierta en la app, haya
  sido creado en la app o en la web.
- **Ítem sin enviar:** ítem creado en el dispositivo que la web todavía no registró. Su número es **provisorio**
  (el número de ítem nuevo calculado con lo leído); el definitivo lo pone la web.
- **Ficha vigente de familiares:** la ficha de antecedentes familiares activa del paciente con el mayor
  identificador en la web, sin filtrar por el estado de su consulta (el mismo criterio que la web).
- **Ficha propia no vigente:** ficha de familiares de la consulta abierta que existe en la web y no es la vigente
  (hay otra más nueva).
- **Consulta que se envía:** consulta de pediatría abierta que la app manda a la web (no cerrada ni de solo
  lectura).
- **Marca de versión de antecedentes:** dato que agrega esta spec (A4) en las respuestas de la API de pediatría a la
  lectura de una consulta y al guardado de sus secciones. Indica que el servidor tiene **todos** los cambios A1 a A8.
- **Versión del servidor:** lo que el dispositivo sabe del servidor de pediatría al que está conectado, según la
  última de esas respuestas que recibió: **actualizado** (traía la marca), **viejo** (no la traía) o
  **desconocida** (todavía no recibió ninguna de ese servidor).
- **Aviso para copiar a mano:** aviso que muestra al médico un dato que no se va a enviar (por ejemplo, una nota que
  nunca llegó a la web), con la opción de copiarlo, y que se sigue mostrando cada vez que abre ese paciente hasta
  que el médico toca «Ya lo copié».
- **Nota no llegada:** nota de familiares de pediatría que ya estaba en el dispositivo al instalar la versión de la
  app con esta spec (la API anterior nunca guardó ninguna).
- **Formato viejo de escritura:** la forma en que la app instalada hoy manda cada casilla (la marca y el detalle,
  con el detalle vacío cuando no hay). **Formato nuevo:** el que agrega esta spec para decir explícitamente «sin
  cargar» y «vaciar el detalle», que la app instalada hoy nunca produce.

## Requisitos funcionales

### Casillas de tres estados
- RF-1: EL SISTEMA muestra cada casilla de personales y familiares de pediatría con tres estados (Sí, No, sin
  cargar) y una casilla nunca cargada se ve «sin cargar».
- RF-2: EL SISTEMA solo guarda Sí o No cuando el médico elige ese valor; volver a «sin cargar» guarda «sin cargar»,
  nunca «No».
- RF-3: CUANDO el médico pasa una casilla de Sí a No o a «sin cargar», EL SISTEMA vacía su detalle, como la web.
- RF-4: CUANDO el médico vacía a propósito un detalle o la enfermedad actual, EL SISTEMA guarda el vacío en la web;
  SI el médico no tocó ese campo, ENTONCES EL SISTEMA no lo manda.
- RF-5: EL SISTEMA manda el «sin cargar» y el vaciado explícitos con el formato nuevo; la web solo los aplica cuando
  llegan en el formato nuevo. El formato viejo nunca borra texto: un detalle o un texto que llega vacío (por ejemplo,
  la enfermedad actual) no borra lo que la web tenía; vaciar a propósito solo se puede con el formato nuevo.
  *(Cambio en la API de pediatría y en el formato de escritura, A8; cambiado después de la aprobación.)*

### Nota y topes de largo
- RF-6: CUANDO se lee de la web una consulta de pediatría, EL SISTEMA muestra la nota de la ficha vigente de
  familiares.
- RF-7: CUANDO el médico escribe o cambia la nota en una consulta que se envía, EL SISTEMA la guarda en la web en la
  ficha de familiares de esa consulta, en el mismo campo «Nota» que muestra la web; vaciarla a propósito la guarda
  vacía y no tocarla no la manda.
- RF-8: EL SISTEMA no deja escribir ni pegar en la nota de familiares, los detalles de las casillas, la enfermedad
  actual y los campos de las internaciones más caracteres que el tope que informa la web para esa columna (hoy 16383
  caracteres en todas, columnas `text` utf8mb4); sin tope informado, usa 16383. A partir del 80 % del tope muestra los
  caracteres que quedan. La web nunca recorta: lo que no entra queda como «no guardado», con aviso (RF-42).
  *(Cambiado después de la aprobación.)*

### Ficha de familiares
- RF-9: CUANDO se abre con conexión una consulta de pediatría, EL SISTEMA muestra en familiares la ficha vigente del
  paciente en la web, no la de la última consulta abierta en el dispositivo.
- RF-10: CUANDO la app guarda familiares en una consulta que todavía no tiene ficha en la web, la web crea la ficha de
  esa consulta como copia completa de la ficha vigente en ese momento (casillas, detalles y nota) y aplica encima
  solo lo que el médico cambió. *(Cambio en la API de pediatría, A2.)*
- RF-11: CUANDO la app guarda familiares en una consulta cuya ficha propia es la vigente, la web actualiza solo los
  campos que el médico cambió.
- RF-12: SI la consulta abierta tiene una ficha propia no vigente, ENTONCES EL SISTEMA muestra la ficha vigente,
  deja la sección de familiares solo para leer y avisa «Esta consulta tiene una ficha de antecedentes familiares
  más vieja que la que muestra la web: los cambios no se verían en la web».
- RF-13: SI el envío diferido manda cambios de familiares y la web encuentra que la ficha propia de esa consulta no
  es la vigente (por ejemplo, porque la ficha más nueva se creó mientras el dispositivo estaba sin señal), ENTONCES
  la web los guarda igual en la ficha de esa consulta (sin copiar ni tocar la vigente) y lo informa, y EL SISTEMA
  muestra el aviso de RF-12 en esa consulta. *(A2.)*
- RF-14: EL SISTEMA nunca deja en la web una ficha de familiares con «sin cargar» o vacío en un campo que la ficha
  de partida tenía cargado y el médico no tocó.
- RF-15: SI el paciente no tiene ninguna ficha de familiares en la web, ENTONCES la ficha de la consulta nace con lo
  que cargó el médico y el resto «sin cargar».
- RF-16: EL SISTEMA dispone de un script, aparte de la app, que completa las fichas de familiares parciales creadas
  antes de que se despliegue esta spec en el servidor: en cada una, solo las casillas «sin cargar» (con su detalle)
  y la nota vacía, tomándolas de la ficha activa anterior del mismo paciente, sin pisar nunca un dato. Está
  documentado en el repo de pediatría; se corre primero en la copia local con conteos y sumas de control antes y
  después, y en producción **solo con aprobación del usuario**. *(Fuera de este repo, A9.)*

### Lista de antecedentes personales: lectura y vistas
- RF-17: CUANDO se abre con conexión una consulta de pediatría, EL SISTEMA muestra en «Antecedentes personales»
  todos los ítems del paciente, cada uno con su número, la fecha de su consulta y sus internaciones.
- RF-18: EL SISTEMA ofrece dos vistas de los ítems con un interruptor:
  - «Uno por vez» (por defecto): un ítem a la vista con anterior/siguiente y la posición sobre el total («3/8»);
    anterior se deshabilita en el primero y siguiente en el último. El título del ítem muestra su número.
  - «Todos»: los ítems uno debajo del otro, del más nuevo al más viejo, cada uno con «Ítem N · fecha de la
    consulta».
- RF-19: CUANDO se abre «Uno por vez», EL SISTEMA muestra el ítem de la consulta abierta si lo tiene (en una
  consulta pasada, el de esa consulta, como la web); si no lo tiene, el último.
- RF-20: CUANDO el médico cambia de vista, EL SISTEMA recuerda la elección en ese dispositivo y la usa en las
  siguientes consultas de pediatría.
- RF-21: EL SISTEMA ordena los ítems por su número y, a igual número (ítems en 0 o repetidos), por el orden en que la
  web los creó; un ítem sin enviar va último.
- RF-22: EL SISTEMA muestra cada ítem exactamente con lo que tiene su ficha en la web (o, si está sin enviar, con lo
  cargado en el dispositivo): nunca completa un ítem con casillas de otro.
- RF-23: EL SISTEMA muestra solo para leer los ítems de otras consultas y el ítem de la consulta abierta que fue
  creado en la web.
- RF-24: SI el paciente no tiene ítems, ENTONCES EL SISTEMA muestra «Sin antecedentes personales cargados» en lugar
  de la lista y, en una consulta que se envía, el botón «Nuevo ítem».

### Lista de antecedentes personales: crear y cargar el ítem de la consulta
- RF-25: MIENTRAS la consulta abierta se envía y todavía no tiene ítem (ni en el dispositivo ni en la web), EL
  SISTEMA muestra el botón «Nuevo ítem»; en cualquier otro caso no lo muestra.
- RF-26: CUANDO el médico toca «Nuevo ítem», EL SISTEMA crea en el dispositivo el ítem de la consulta abierta, vacío
  (todas las casillas «sin cargar», sin copiar ítems anteriores), con número provisorio marcado como tal, lo deja a
  la vista y lo habilita para cargar. Antes de tocar el botón no hay nada que cargar.
- RF-27: CUANDO el médico toca «Nuevo ítem» más de una vez, o la consulta ya tiene ítem, EL SISTEMA no crea un
  segundo ítem: cada consulta tiene como máximo uno, también en la web.
- RF-28: MIENTRAS la consulta abierta se envía, EL SISTEMA permite cargar el ítem creado en la app para esa consulta;
  lo cargado se guarda en el dispositivo con el autoguardado y viaja con el envío diferido. Cerrada la consulta, el
  ítem queda solo para leer.
- RF-29: CUANDO llega a la web el primer envío con datos del ítem de una consulta, la web lo registra con el número
  de ítem nuevo, calculado en ese momento dentro de una transacción; lo no cargado queda «sin cargar». La app
  reemplaza el número provisorio por el definitivo que devuelve la web. Si de todos modos queda repetido (por
  ejemplo, con un «Nuevo» de la web o con otra consulta abierta al mismo tiempo), lo corrige el script de RF-38.
  *(Cambio en la API de pediatría, A3.)*
- RF-30: CUANDO el número definitivo es distinto del provisorio, EL SISTEMA actualiza el número a la vista sin
  cambiar de ítem ni perder lo cargado.
- RF-31: CUANDO la app vuelve a enviar el ítem de esa consulta, la web actualiza el mismo ítem: no crea otro ni le
  cambia el número (salvo que tuviera número 0, en cuyo caso le pone el número de ítem nuevo).
- RF-32: SI la web ya tiene un ítem para esa consulta cuando llega el primer envío, ENTONCES la web aplica lo enviado
  sobre ese ítem y no crea otro, y la app se queda con un solo ítem para esa consulta.
- RF-33: SI el ítem creado con «Nuevo ítem» sigue sin ningún dato, ENTONCES EL SISTEMA no lo manda a la web (como un
  «Nuevo» sin guardar de la web).
- RF-34: EL SISTEMA conserva el ítem vacío sin enviar mientras su consulta siga abierta y se envíe, también después
  de leer de la web (salvo que la web ya tenga un ítem para esa consulta: RF-32); CUANDO la consulta se cierra o deja
  de enviarse, EL SISTEMA lo descarta del dispositivo. Nunca aparece en otra consulta ni en otro dispositivo.

### Internaciones
- RF-35: EL SISTEMA muestra las internaciones dentro del ítem del que cuelgan en la web y deja de mostrarlas como una
  lista aparte del paciente. Las internaciones cuyo ítem no está entre los ítems del paciente (por ejemplo, de una
  consulta dada de baja) se muestran solo para leer en un grupo «Otras internaciones», para que ninguna desaparezca.
- RF-36: EL SISTEMA permite cargar internaciones solo en el ítem de la consulta abierta creado en la app, después de
  «Nuevo ítem» y mientras la consulta se envía; las de otros ítems se ven solo para leer.
- RF-37: CUANDO la app envía una internación, la web la registra colgada del ítem de esa consulta (registrándolo antes
  si todavía no estaba en la web, RF-29), con el número siguiente dentro de ese ítem, y marca «Internaciones: Sí» en
  ese ítem. Nunca toca ítems de otras consultas ni crea ítems sin un «Nuevo ítem». *(Cambio en la API de
  pediatría, A6.)*
- RF-38: EL SISTEMA dispone de un script, aparte de la app, que repara la numeración de los ítems de personales (los
  que quedaron en 0, repetidos o con huecos, usando el mismo conjunto que cuenta la web) y marca «Internaciones: Sí»
  en los ítems que tienen internaciones activas y no lo tienen marcado. Está documentado en el repo de pediatría
  (qué toca, cómo se corre, cómo se verifica y cómo se vuelve atrás), se corre fuera del horario de atención o con
  aviso previo a los médicos, primero en la copia local con conteos y sumas de control antes y después, y en
  producción **solo con aprobación del usuario**. *(Fuera de este repo, A7.)*
- RF-39: CUANDO el médico agrega una internación en el ítem, EL SISTEMA pone «Internaciones: Sí» en ese ítem, como la
  web; MIENTRAS el ítem tenga internaciones, EL SISTEMA deja deshabilitados «No» y «sin cargar» en «Internaciones».
  *(Cambiado después de la aprobación.)*

### Nota de personales
- RF-40: EL SISTEMA no ofrece la «Nota» en los antecedentes personales de pediatría.
- RF-41: SI el dispositivo ya tiene una nota de personales de pediatría escrita, ENTONCES EL SISTEMA la muestra solo
  para leer, con el aviso «No se envía a la web», en cualquier consulta del paciente y en ambas vistas, y no la manda
  ni la deja pendiente.

### Que nada se pierda sin aviso
- RF-42: SI la web no guarda un dato de antecedentes que la app mandó (lo ignora o lo rechaza), ENTONCES EL SISTEMA
  lo conserva en el dispositivo, no lo da por enviado y muestra el aviso de envío fallido de la consulta.
  *(Requiere que la API informe qué datos de antecedentes no guardó, A5.)*
- RF-43: SI falla la lectura de la consulta, o llega la consulta pero falta o no se entiende la parte de
  antecedentes, ENTONCES EL SISTEMA lo dice en la sección afectada, la deja solo para leer con lo último leído y no
  lo muestra igual que «sin datos»; el resto de la consulta sigue igual.
- RF-44: CUANDO se lee con conexión, con el servidor actualizado, un paciente cuya copia tiene una nota no llegada
  distinta de la nota de la ficha vigente, EL SISTEMA la muestra con un aviso para copiar a mano, explicando que nunca
  llegó a la web. La nota no queda pendiente de envío; se conserva en el dispositivo (solo para ese aviso) hasta que
  el médico toca «Ya lo copié», y recién ahí se borra.

### Envío y cierre de la consulta
- RF-45: EL SISTEMA envía los antecedentes por el envío diferido de la consulta, nunca desde el autoguardado.
- RF-46: CUANDO el médico cierra una consulta con antecedentes (o internaciones) pendientes de envío y el servidor
  está actualizado (o su versión todavía no se conoce), EL SISTEMA los envía antes que el cierre, en el mismo envío;
  el cierre no sale mientras queden antecedentes de esa consulta sin confirmar, y si fallan, la consulta queda con el
  aviso de envío fallido y se reintenta todo junto. SI el servidor es viejo, ENTONCES EL SISTEMA envía el cierre igual
  y los antecedentes de esa consulta quedan pendientes con el aviso de RF-56. *(Cambiado después de la aprobación.)*

### Sin conexión y copia local
- RF-47: MIENTRAS no hay conexión, EL SISTEMA muestra los ítems de personales y la ficha de familiares leídos la
  última vez y permite crear con «Nuevo ítem» y cargar el ítem de la consulta abierta (con sus internaciones) y la
  ficha de familiares, que se envían al volver la conexión con el envío diferido.
- RF-48: EL SISTEMA no pisa con lo que llega de la web lo que el médico cargó y todavía no se envió.
- RF-49: EL SISTEMA no deja pendiente de envío nada de lo que solo leyó de la web.
- RF-50: CUANDO se leen con conexión, con el servidor actualizado, los antecedentes de un paciente, EL SISTEMA
  reemplaza la copia del dispositivo de sus ítems de personales y sus fichas de familiares de pediatría por lo leído,
  salvo lo pendiente de envío, el ítem vacío de RF-34, la nota de personales de RF-41 y lo que espera «Ya lo
  copié». Así se limpia la copia mezclada de versiones anteriores.

### Lo pendiente de la versión anterior
- RF-51: CUANDO, con el servidor actualizado, hay antecedentes de pediatría pendientes de envío guardados por la
  versión anterior de la app, EL SISTEMA los envía como el ítem o la ficha de su consulta si esa consulta todavía se
  envía y ya tiene ítem (o, en familiares, siempre); las casillas que la versión anterior dejó en «no» se tratan como
  «sin cargar», porque esa versión no distinguía, y su detalle, si tenía, va al aviso para copiar a mano.
- RF-52: SI lo pendiente de la versión anterior es de personales o de internaciones de una consulta que se envía y
  todavía no tiene ítem, ENTONCES EL SISTEMA no crea el ítem solo: lo deja pendiente con el aviso «Tocá “Nuevo ítem”
  para enviar estos antecedentes» y lo envía con el ítem en cuanto el médico lo crea.
- RF-53: SI lo pendiente de la versión anterior es de una consulta que ya no se envía, ENTONCES EL SISTEMA lo muestra
  con un aviso para copiar a mano y deja de tenerlo pendiente.
- RF-54: Las internaciones ya enviadas por la versión anterior (con identificador de la web) siguen en el ítem del
  que cuelgan en la web; sus cambios pendientes se envían como actualización de esa internación.

### Versión del servidor de pediatría
- RF-55: CUANDO recibe una respuesta de pediatría a la lectura de una consulta o al guardado de sus secciones, EL
  SISTEMA actualiza la versión del servidor según tenga o no la marca, y la recuerda en el dispositivo para ese
  servidor (también si cambia de actualizado a viejo).
- RF-56: SI la versión del servidor es vieja, ENTONCES EL SISTEMA muestra los antecedentes personales y familiares de
  pediatría solo para leer, con lo de la consulta abierta tal como lo leyó, sin mezclar consultas y sin borrar la
  copia del dispositivo, con el aviso «Antecedentes solo para leer: el servidor de pediatría todavía no está
  actualizado»; no ofrece «Nuevo ítem», no manda antecedentes ni internaciones (lo pendiente sigue pendiente, con
  ese aviso) y no aplica RF-44, RF-50 ni RF-51 a RF-53. Las demás secciones siguen igual.
- RF-57: MIENTRAS la versión del servidor es desconocida (sin conexión y sin ninguna respuesta previa de ese
  servidor), EL SISTEMA permite cargar como con el servidor actualizado; CUANDO el envío diferido va a mandar
  antecedentes o internaciones sin conocer la versión, EL SISTEMA primero la averigua con una lectura de esa
  consulta y, si resulta vieja, aplica RF-56 a lo pendiente.
- RF-58: EL SISTEMA también averigua la versión antes de mandar antecedentes cuando el envío diferido sale sin que se
  haya leído esa consulta en la sesión (por ejemplo, al recuperar la señal); las demás secciones se envían igual.

### Fichas de pediatría del paciente (spec 009)
- RF-59: EL SISTEMA muestra los ítems y la ficha de familiares de la ficha de pediatría que se abre (la elegida, si
  el paciente tiene fichas gemelas o satélite) y nunca mezcla antecedentes de dos fichas de pediatría; el reemplazo de
  RF-50 se hace por ficha.

### Otras historias clínicas
- RF-60: EL SISTEMA no cambia cómo se ven, se guardan ni se envían los antecedentes de las demás HC (incluidas la HC
  general con su nota común y la nota del perfil 4): un test de reglas lo demuestra con casillas, notas y envío de
  la HC general y de una HC declarativa, que dan lo mismo que antes de esta spec.

## Requisitos no funcionales

- Web, Android e iOS por igual.
- Sin conexión: RF-47 a RF-49 y RF-57. Lo clínico funciona sin señal y se reconcilia después.
- El dueño del dato es la base de pediatría; el dispositivo es copia. Nunca se pisa un dato con vacíos ni se
  inventa una respuesta.
- Repo público: ejemplos y tests con datos inventados.
- **Cambios fuera de este repo (requieren aprobación del usuario):** en la API de pediatría (repo aparte,
  `/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`), en la rama actual `salud360-api`,
  solo en la copia local hasta que se apruebe producción:
  - A1. Leer y escribir la `nota` de antecedentes familiares (RF-6, RF-7).
  - A2. Al crear la ficha de familiares de una consulta, copiar la ficha vigente; si la consulta ya tiene ficha,
    actualizar solo lo recibido e informar si esa ficha no es la vigente (RF-10 a RF-14).
  - A3. Registrar el ítem de personales de una consulta con el número de ítem nuevo (la cuenta de la web), en una
    transacción, sin duplicar el ítem de la consulta y numerando los que estén en 0 (RF-27, RF-29, RF-31, RF-32).
  - A4. Informar, al leer una consulta, la lista de ítems de personales del paciente (con id, número, consulta, fecha
    y sus internaciones), la ficha vigente de familiares y la propia de la consulta; y poner la marca de versión de
    antecedentes en la lectura de la consulta y en la respuesta al guardado de secciones (RF-9, RF-17, RF-55).
  - A5. Informar los datos de antecedentes que no guardó (RF-42).
  - A6. Internaciones como la web: colgar del ítem de la consulta, numerar dentro del ítem y marcar «Internaciones:
    Sí»; mapear la casilla «Internaciones» del ítem (RF-36, RF-37, RF-39).
  - A7. Script documentado de reparación de la numeración de ítems y de «Internaciones: Sí» (RF-38).
  - A8. Aceptar, solo en el formato nuevo, el «sin cargar» y el vaciado explícitos; el formato viejo sigue
    significando lo de hoy (RF-2 a RF-5).
  - A9. Script documentado de compleción de fichas de familiares parciales (RF-16).
  - **Orden de subida a producción:** se sube **por FTP, archivo por archivo**, después de pushear el repo hermano,
    con aprobación aparte y nunca con pruebas automáticas contra producción. La marca de versión vive en un único
    lugar que se sube **último**, después de todos los cambios de lectura y escritura; mientras no esté, la app trata
    al servidor como viejo (RF-56). Antes se compara la copia local con lo que hay en el servidor. Los scripts A7 y
    A9 se corren después de la subida. El servidor va antes que la app.
- **Formato de escritura hacia la API — CAMBIA (requiere aprobación del usuario):** el «sin cargar» y el vaciado
  explícitos viajan con un formato nuevo que la app instalada hoy nunca produce (RF-5, A8); también cambia lo que la
  app manda para registrar el ítem y sus internaciones (A3, A6). El formato viejo sigue aceptado con su significado
  de hoy. El detalle lo fija el plan.
- **Base local:** la migración está autorizada en principio si el plan la necesita (por ejemplo, para guardar varios
  ítems por paciente con su id y su número de la web). El número se reserva en el plan confirmándolo en todas las
  ramas: `11.sqm` ya la usa la rama `feature/consultorio-colores-icono` (spec 010). La vista elegida (RF-20) y la
  versión del servidor (RF-55) son datos del dispositivo, no clínicos.
- Las reglas (tres estados, formato nuevo y viejo, qué ítem se muestra y en qué orden, cuándo aparece «Nuevo ítem»,
  qué se puede editar, qué se envía y en qué orden, qué se reemplaza, ciclo del ítem vacío, avisos para copiar a mano,
  versión del servidor) se prueban sin pantalla.

## Casos límite

- Paciente sin ítems de personales y sin ficha de familiares en la web (RF-15, RF-24).
- Ítem de una consulta dada de baja en la web: no está entre los ítems del paciente (sus internaciones van a «Otras
  internaciones», RF-35); la ficha de familiares de una consulta dada de baja sí puede ser la vigente.
- La consulta abierta todavía no está activa en la web: su ítem cuenta como uno más en la lista pero no para el
  número de ítem nuevo, como en la web.
- Dos consultas abiertas a la vez (en la web y en la app, o en dos dispositivos) que registran su ítem: pueden
  recibir el mismo número, como pasaría en la web; lo corrige el script de RF-38.
- La app y la web guardan el ítem de la misma consulta (o la ficha de familiares de la misma consulta) mientras está
  abierta: queda lo último que se guardó, como entre dos pestañas de la web.
- `consultas/abrir` reutiliza una consulta abierta de ayer: el ítem y la ficha son los de esa consulta; si ya tiene
  ítem, no aparece «Nuevo ítem».
- Varios toques en «Nuevo ítem», o tocarlo sin señal y otra vez después de reabrir la consulta: un solo ítem (RF-27).
- «Nuevo ítem» sin señal y, mientras tanto, la web registra otro ítem: el número definitivo cambia (RF-30).
- «Nuevo ítem» sin señal y, mientras tanto, la web crea un ítem para la **misma** consulta: queda uno solo (RF-32).
- Ítem creado, dejado vacío y consulta cerrada: se descarta, no viaja (RF-33, RF-34).
- Consulta cerrada sin señal con antecedentes pendientes: el cierre espera a que salgan los antecedentes (RF-46).
- Consulta cerrada con el servidor viejo y antecedentes pendientes: el cierre llega a la web y los antecedentes
  quedan pendientes con aviso hasta que el servidor se actualice (RF-46, RF-56).
- Ítems en 0, repetidos o con huecos: se muestran todos (RF-21) hasta que el script los repare (RF-38).
- El script de RF-38 corre mientras alguien registra un ítem: se corre fuera de horario o con aviso; un número que
  quede mal se corrige en una nueva pasada y la app lo toma en la próxima lectura (RF-30).
- Ficha de familiares parcial creada por la app antes del despliegue: la web la sigue mostrando hasta que corra el
  script de RF-16; una ficha con «sin cargar» puesto a propósito después del despliegue no la toca el script.
- Ficha propia no vigente en la consulta abierta (RF-12), o detectada recién al enviar sin señal (RF-13).
- El médico marca una casilla de familiares y no toca la nota: la nota de la ficha de partida se conserva (RF-10).
- Detalle vaciado a propósito (RF-4); casilla pasada a No: su detalle se vacía (RF-3).
- **App vieja contra servidor nuevo:** la app instalada hoy sigue mandando el formato viejo; la web lo interpreta como
  hoy (un detalle vacío no borra nada y la casilla destildada sigue llegando como «No», porque esa app no puede
  decir otra cosa), y además ya recibe la copia de la ficha vigente y el número de ítem.
- **App nueva contra servidor viejo:** antecedentes solo para leer y lo pendiente esperando (RF-56).
- Servidor a medio subir por FTP: sin la marca, la app lo trata como viejo (RF-56).
- Versión desconocida, sin señal y paciente nunca leído: se carga igual y la versión se averigua antes de enviar
  (RF-57); la sección dice que todavía no hay datos leídos.
- Lo pendiente de la versión anterior con casillas en «no» sin detalle: van como «sin cargar» (RF-51); con detalle,
  el detalle va al aviso para copiar a mano.
- Internación pendiente de la versión anterior en una consulta sin ítem: espera a «Nuevo ítem» (RF-52).
- Nota o detalle sobre el tope, también pegados (RF-8). Nota con saltos de línea o con «|»: llega entera.
- Nota no llegada igual a la de la web (el médico ya la copió): no se muestra (RF-44). El médico cierra el aviso sin
  tocar «Ya lo copié»: vuelve a aparecer la próxima vez que abre al paciente.
- Paciente con muchos ítems (por ejemplo 30): «Uno por vez» muestra «30/30» y «Todos» los muestra todos.
- Consulta cerrada o de solo lectura: todo para leer y sin «Nuevo ítem».
- Paciente con fichas gemelas de pediatría o recién unido: los antecedentes son los de la ficha que se abre (RF-59).
- Consultas prenatal, lactancia y HC digitalizada: no tienen esas pestañas; sin cambios.

## Fuera de alcance

- Editar o borrar desde la app ítems de otras consultas o creados en la web (la web tampoco lo permite).
- Borrar el ítem de la consulta abierta una vez enviado, o borrar internaciones.
- Perinatales y neonatales (ya funcionan como una sola ficha por paciente).
- Las secciones de la consulta prenatal.
- Arreglos en las pantallas de la web (por ejemplo, el contador «N/N» al abrir, o que «NUEVA» internación desbloquee
  los campos de un ítem viejo).
- Que la app instalada hoy deje de mandar «No» al destildar (se corrige al actualizar la app).
- Antecedentes de la HC general (clínica) y de las demás HC.

## Criterios de finalización

- Con un paciente de prueba con varios ítems (con internaciones) y una ficha de familiares con nota en la copia local
  de pediatría, la app muestra los mismos ítems (cantidad, números, contenido e internaciones) y la misma nota que la
  web, en las dos vistas.
- En una consulta nueva, «Nuevo ítem» crea un solo ítem vacío; al cargarlo, la web muestra un ítem más, con el número
  de ítem nuevo, alcanzable con «<»/«>»; una internación cargada ahí aparece en ese ítem con «Internaciones: Sí».
- Cambiar una casilla de familiares en una consulta nueva deja en la web una ficha vigente completa.
- Una casilla que el médico no eligió llega «sin cargar»; un detalle vaciado a propósito llega vacío; el formato
  viejo no borra detalles (probado contra la copia local).
- La nota escrita en la app aparece en la web; un dato que la web no guarde queda pendiente con aviso.
- Con el servidor viejo (sin la marca), los antecedentes de pediatría quedan solo para leer con el aviso y lo
  pendiente no sale.
- Lo mismo funciona sin señal y se envía al volver, antes del cierre de la consulta.
- Los scripts de RF-16 y RF-38 corrieron en la copia local con conteos antes y después iguales salvo lo reparado.
- El test de RF-60 y los tests existentes de las demás HC en verde.
- Tests de las reglas en verde; prueba manual del usuario contra la copia local; producción con aprobación aparte.

## Decisiones a confirmar en la aprobación

Las marcadas **(usuario)** las tomó el usuario; las demás, el planificador.

- D1. La vista elegida se recuerda **por dispositivo**, para todos los pacientes y médicos de ese dispositivo
  (RF-20). Alternativa: por médico.
- D2. El ítem creado con «Nuevo ítem» y dejado sin datos **no se manda** y se descarta al cerrar la consulta (RF-33,
  RF-34). Alternativa: registrarlo vacío en la web.
- D3. El ítem sin enviar muestra un **número provisorio** marcado como tal (RF-26, RF-30). Alternativa: «Ítem nuevo»
  sin número.
- D4. A igual número, los ítems se ordenan por el orden en que la web los creó, y el ítem sin enviar va último (RF-21).
- D5. **(usuario)** Las notas no llegadas **no se reenvían**: se muestran para copiar a mano (RF-44). Planificador:
  el aviso se repite hasta «Ya lo copié».
- D6. El script de numeración toca solo a los pacientes con algún ítem en 0, repetido o con huecos; conserva el
  número de los ítems ya bien numerados cuando se puede y asigna a los demás los números libres de 1 a N en el orden
  en que se crearon; además marca «Internaciones: Sí» donde hay internaciones activas (RF-38).
- D7. **(usuario)** Con el servidor viejo, antecedentes de pediatría solo para leer con aviso (RF-56).
  Planificador: se reconoce por la marca de versión en la lectura de la consulta y en el guardado de secciones, la
  marca se sube última y la versión se recuerda por servidor (RF-55 a RF-58).
- D8. **(cambiada después de la aprobación)** Tope de largo: el que informa la web para la columna de cada campo (hoy
  16383 caracteres para la nota, los detalles, la enfermedad actual y los campos de internaciones, todas `text`
  utf8mb4); sin tope informado, 16383. Aviso desde el 80 %. La web nunca recorta: lo que no entra queda «no guardado»,
  con aviso (RF-8, RF-42).
- D9. **(usuario)** Un script completa las fichas de familiares parciales con la ficha anterior, solo en lo «sin
  cargar» o vacío, sin pisar nada (RF-16). Planificador: como la web nunca deja una casilla de familiares «sin
  cargar», una ficha se considera parcial si tiene **al menos una casilla «sin cargar»** y fue creada **antes del
  despliegue de esta spec**; en ella se completan esas casillas (con su detalle) y la nota si está vacía. Una nota
  vacía sola no alcanza para considerarla parcial (la web pudo haberla borrado a propósito).
- D10. **(usuario)** Número de ítem nuevo exactamente como «Nuevo» de la web, calculado por la API en una
  transacción; los repetidos raros los corrige el script (RF-29, RF-38).
- D11. **(usuario)** El ítem creado en la app se edita mientras su consulta esté abierta y después queda solo para
  leer; si también se guarda desde la web en la misma consulta, gana el último que guardó (RF-28). Planificador: el
  ítem de la consulta abierta creado en la web no se edita en la app (RF-23).
- D12. **(usuario)** La app muestra siempre la ficha vigente; con una ficha propia no vigente, familiares queda solo
  para leer con aviso (RF-12). Planificador: si eso se descubre recién al enviar, la web guarda los cambios en la ficha
  de esa consulta y la app muestra el mismo aviso (RF-13).
- D13. Las internaciones se numeran **dentro del ítem**, como las recorre la web, y no por paciente como hoy en la API
  (RF-37); la lista aparte de internaciones del paciente se reemplaza por las internaciones de cada ítem, con «Otras
  internaciones» para las que no tienen un ítem visible (RF-35).
- D14. «Uno por vez» muestra la posición sobre el total («3/8») en la barra y el número del ítem en el título (RF-18).
- D15. Lo pendiente de la versión anterior: se envía si su consulta todavía se envía (en personales e internaciones,
  recién después de «Nuevo ítem»); las casillas en «no» pasan a «sin cargar» y su detalle va al aviso para copiar; si
  la consulta ya no se envía, aviso para copiar (RF-51 a RF-53).
- D16. Las internaciones que la API colgó antes de ítems vacíos de número 0 se quedan en esos ítems; el script los
  numera y les marca «Internaciones: Sí» (RF-38).
- D17. Con versión desconocida se deja cargar sin señal y la versión se averigua antes de mandar antecedentes
  (RF-57, RF-58). Alternativa: no dejar cargar antecedentes hasta conocer la versión.
- D18. **(usuario, cambiada después de la aprobación)** Con el servidor actualizado (o versión desconocida), el cierre
  de la consulta espera a que se confirmen sus antecedentes pendientes; con el servidor viejo, el cierre sale igual y
  los antecedentes quedan pendientes con aviso (RF-46).
- D19. Formato nuevo para el «sin cargar» y el vaciado explícitos, con el viejo conservando su significado (RF-5, A8).

## Cambios después de la aprobación

- 2026-12-28 (respuesta del usuario a las dudas del plan): **RF-46 y D18.** Con el servidor viejo, el cierre de la
  consulta sale igual y los antecedentes de esa consulta quedan pendientes con aviso; con el servidor actualizado (o
  versión desconocida) el cierre sigue esperando a los antecedentes. Se suma el caso límite correspondiente. No cambian
  otros RF.
- 2026-12-28 (aprobado por el usuario; motivo: verificado contra producción en T1/T2): **RF-8 y D8.** En producción
  (MariaDB, sin modo estricto) y en la copia local, todas las columnas de texto de antecedentes e internaciones son
  `text` utf8mb4, no `varchar(191)`. El tope de cada texto es el que informa la web para esa columna (hoy 16383
  caracteres); sin tope informado, 16383. La web nunca recorta: lo que no entra queda como «no guardado», con aviso.
  El aviso desde el 80 % no cambia.
- 2026-12-29 (aprobado por el usuario; motivo: decisión del usuario tras la validación): **RF-5.** El formato viejo
  (el de la app instalada hoy) nunca borra texto: un texto que llega vacío, como la enfermedad actual, ya no se borra
  (antes solo se protegían los detalles). Vaciar a propósito solo se puede con el formato nuevo. Así una app sin
  actualizar no puede borrar lo escrito en la web.
- 2026-12-29 (aprobado por el usuario; motivo: decisión del usuario tras la validación): **RF-39.** Agregar una
  internación en el ítem pone «Internaciones: Sí» en ese ítem desde la app, como la web; mientras el ítem tenga
  internaciones, «No» y «sin cargar» quedan deshabilitados.
