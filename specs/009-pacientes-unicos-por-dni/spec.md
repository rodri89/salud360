# Spec 009 — Un paciente, una sola vez: unir por DNI y no mostrar HC ajenas

Estado: aprobada (por el usuario, 2026-12-07; corregida tras dos QA del reviewer; D1 a D9 cerradas; sin dudas abiertas).
Plan y tareas en `plan.md` y `tasks.md` (borrador).

> Numeración: transversal (`0xx`). **009 confirmado libre en `main`, en todas las ramas publicadas y en todas las ramas
> locales (reviewer, 2026-12-07).** Cruza pediatría, la HC general (clínica, con todos sus perfiles; hepatología es un
> perfil de la HC general, 002 RF-8 y 001 RF-29) y odontología, y la lista de pacientes de turnos: se trabaja en la rama
> `improve-search-patient` y se avisa a las demás HC como cambio compartido.
>
> **Modifica la spec 002**: RF-37 (la parte «no lo empareja por documento»), su caso límite «Paciente que está en la
> cartera de clínica y en la de pediatría… si ninguna, quedan dos» y la decisión P9. **Modifica la spec 102**: RF-25 y
> RF-27 (fichas gemelas en odontología, D3). Ver «Relación con otras specs».

## Contexto y objetivo

Pedido del usuario (2026-12-07): «mejoremos el tema del buscador de pediatría, vi que los pacientes se ven duplicados en
ese listado». Ejemplo: al buscar un paciente en pediatría aparecen tres opciones con el mismo DNI y cada una abre una
historia clínica distinta, como si fueran tres pacientes. Y sobre un paciente que está en varias HC: el médico de una HC
no tiene que poder ver que ese paciente tiene historias clínicas en otra HC que él no tiene habilitada.

Cómo es hoy (relevado en el código):

- La lista del médico muestra una fila por cada registro de paciente del dispositivo, sin agrupar. El mismo chico puede
  estar tres veces: como paciente de turnos, como ficha de la cartera de pediatría que la web no tiene vinculada con
  turnos (spec 002, RF-37: «no lo empareja por documento»), y otra vez si se creó en la app. Cada registro tiene su propio
  vínculo con la HC, así que cada uno abre otra historia.
- Cuando la app resuelve el vínculo de un paciente de turnos con su ficha de la web, la próxima cartera trae esa ficha
  como el paciente de turnos, pero el registro anterior de la cartera **queda** en la lista: duplicado que no se limpia.
- La web de pediatría ya tiene fichas repetidas con el mismo documento (fichas gemelas); cada una llega como otro paciente.
- Un paciente creado en la app sin señal, o desde la agenda con su número de turnos, no se une con el que ya estaba.
- El DNI se compara como texto exacto: «12.345.678» y «12345678» son pacientes distintos y la búsqueda por DNI con puntos
  no encuentra al guardado sin puntos.
- Lo mismo pasa entre HC: el mismo DNI en la cartera de clínica y en la de pediatría son dos pacientes.
- El dispositivo guarda **una sola ficha por paciente y HC**, y lo pendiente de una HC se junta por paciente y HC para
  enviarse con cualquier consulta abierta de ese paciente: si se unieran dos registros con fichas distintas sin más, lo
  pendiente de uno iría a la ficha del otro. Esta spec lo prohíbe (RF-10, RF-17).
- Privacidad: la ficha del paciente ofrece solo las HC habilitadas al médico, pero su lista de «últimas consultas» muestra
  las consultas de **todas** las HC que hayan quedado en el dispositivo (otro médico que usó el mismo navegador, o una HC
  que se le deshabilitó). Lo mismo puede pasar con adjuntos y vacunas.

Objetivo: **cada persona aparece una sola vez** en la lista y en la búsqueda, la HC que se abre es siempre la misma, y
**ningún usuario ve datos ni la existencia de una HC que no tiene habilitada**. Unir solo cuando es seguro: ante la duda,
quedan separados como hoy.

## Usuarios
- **Médico** con o sin agenda, con cualquier combinación de pediatría, HC general y odontología habilitadas en turnos.
- **Secretaria**: no ve historias clínicas (decisión del 2026-11-09); ve la lista de pacientes del médico para dar
  turnos, que también deja de tener duplicados.
- **Administrador**: igual que hoy; no ve datos de una HC que no tenga habilitada.
- Varios usuarios en el **mismo dispositivo o navegador**, uno después del otro (cerrar sesión no borra la base local).

## Historias de usuario
- HU-1. Como pediatra, quiero que cada paciente aparezca una sola vez en mi lista para no abrir la historia equivocada.
- HU-2. Como médico, quiero encontrar a un paciente escribiendo el DNI con o sin puntos.
- HU-3. Como médico de un paciente que tiene dos fichas en la web de mi HC, quiero que la app me avise y me deje elegir
  cuál abrir, en vez de verlo dos veces en la lista.
- HU-4. Como médico, quiero que los duplicados que ya tengo en el dispositivo desaparezcan sin perder consultas ni lo que
  todavía no se envió.
- HU-5. Como médico de clínica, no quiero ver (ni enterarme de) las consultas de pediatría u odontología de un paciente si
  no tengo esas HC habilitadas.

## Definiciones
- **Registro de paciente**: cada paciente guardado en el dispositivo; puede venir de turnos, de la cartera de una HC o
  haberse creado en la app. Hoy una misma persona puede tener varios.
- **DNI normalizado**: el documento sin puntos ni espacios y sin ceros a la izquierda («012.345.678» → «12345678»).
- **DNI válido**: el de la spec 002 aplicado al DNI normalizado: solo dígitos, entre 1000 y 2147483647 y distinto de
  99999 (el paciente con el que turnos bloquea horarios). Vacío, 0, 1 (el que pone pediatría cuando no hay), con signo
  menos, letras u otros signos: **no válido**.
- **Número de turnos**: el identificador del paciente en turnosonlinebb.
- **Vínculo explícito**: el número de turnos que la web de una HC tiene guardado en su ficha, o el que la app ya conoce
  del registro.
- **Fecha de nacimiento vacía**: sin cargar, texto vacío, `1000-01-01` o `0000-00-00` (como en la 104), o una fecha que no
  se puede leer. Dos fechas se comparan solo por día, mes y año (sin hora).
- **Sexo vacío**: sin cargar o un valor que no se reconoce. Se reconocen, sin distinguir mayúsculas ni tildes, «M»,
  «masculino», «varón», «hombre» como masculino y «F», «femenino», «mujer» como femenino; los códigos numéricos de cada web
  se traducen como ya los traduce la app al leer esa web, y si no hay traducción conocida cuentan como vacíos.
- **Fechas compatibles / sexos compatibles**: iguales, o al menos uno vacío.
- **Grupo por DNI**: todos los registros del dispositivo (no borrados) con el mismo DNI normalizado válido. Un registro
  que ya es resultado de una unión participa **solo con el DNI de sus datos personales** (los del registro que quedó,
  RF-8); los DNI de los registros que absorbió (por ejemplo, unidos por número de turnos con DNI distintos, RF-6) no
  cuentan.
- **Grupo unible**: un grupo por DNI en el que, comparando los **datos que cada registro tiene en el dispositivo en ese
  momento** (un registro ya unido cuenta como uno solo, con sus datos actuales), todos los pares tienen fechas y sexos
  compatibles, y que tiene **como mucho un** número de turnos distinto. El nombre y el apellido no se comparan (D1).
- **Ficha de un dato**: la ficha de la web (de una HC) a la que pertenece cada dato clínico guardado en el dispositivo
  (consulta y todo lo que cuelga de ella, y también lo que es del paciente en esa HC: antecedentes, listas, vacunas,
  enfermedades, odontograma, adjuntos sin consulta). Lo trae la web o es la ficha del registro al que se cargó.
- **Fichas gemelas**: dos o más fichas de **una misma HC** vinculadas con el mismo paciente después de unir (por tener el
  mismo DNI válido o por un vínculo explícito con el mismo número de turnos).
- **Unir**: dejar un solo registro para la persona, con todo lo que colgaba de los demás.
- **Dato de una HC** (para la privacidad):
  - Pediatría: sus consultas y todo lo que cuelga de ellas, antecedentes, vacunas, crecimiento y adjuntos.
  - HC general (todos sus perfiles, incluido hepatología): consultas, antecedentes, laboratorios, estudios, enfermedades,
    pendientes y adjuntos.
  - Odontología: consultas, alerta médica, radiografías, odontograma, plan de tratamiento, trabajo realizado, saldos y
    adjuntos.
  - Un adjunto o pendiente es de la HC de su consulta o de su sección; si no se puede saber de qué HC es, no se muestra
    fuera de una HC.
  - **No son datos de una HC**: los datos personales del paciente (salvo padre, madre y hermanos: RF-26b, D8), la nota libre del paciente, sus
    turnos y sus recetas: se muestran como hoy.

## Requisitos funcionales

### Comparar documentos
- RF-1: EL SISTEMA compara documentos siempre por su DNI normalizado, al unir y al buscar.
- RF-2: SI el DNI de un registro no es válido, ENTONCES EL SISTEMA no lo une por documento con ningún otro (queda como
  hoy, con el id propio de su HC o de turnos).

### Unir registros de la misma persona
- RF-3: CUANDO llega al dispositivo un paciente (de turnos, de la cartera de pediatría, de la HC general o de
  odontología, o creado en la app) y su grupo por DNI es unible, EL SISTEMA lo guarda como el paciente de ese grupo y no
  crea otro registro.
- RF-4: SI el grupo por DNI tiene dos o más números de turnos distintos, ENTONCES EL SISTEMA no une por documento ningún
  registro de ese grupo.
- RF-5: SI en el grupo por DNI hay algún par de registros con fechas de nacimiento o sexos no compatibles, ENTONCES EL
  SISTEMA no une por documento ningún registro de ese grupo (D1, D2). El resultado no depende del orden en que llegaron
  los registros que están en el dispositivo en ese momento.
- RF-6: EL SISTEMA une siempre (salvo RF-10b y RF-30) los registros que tienen el mismo número de turnos (vínculo explícito de la web o número
  que la app ya conoce), aunque el DNI no coincida o no sea válido y aunque las fechas o los sexos no sean compatibles: es
  una identidad que declara el dueño del dato, no una suposición (la primera parte de la RF-37 de la 002 sigue igual).
- RF-7: CUANDO un paciente creado en la app recibe su número de turnos (al registrarse en turnos o al tomarse desde la
  agenda) y ya hay otro registro con ese número, EL SISTEMA los une.
- RF-8: CUANDO une registros, EL SISTEMA conserva como registro el de mayor prioridad (1. el que tiene número de turnos;
  2. si ninguno tiene, el que está desde antes en el dispositivo) y sus datos personales; los demás solo completan los
  datos vacíos. Nunca reemplaza un dato cargado por uno vacío. Si después llega el registro de turnos, se vuelve a unir
  con la misma regla (el id del paciente puede cambiar una vez más).
- RF-8b: CUANDO une registros con notas libres distintas y no vacías, EL SISTEMA conserva todas, una debajo de la otra,
  sin repetir las iguales.
- RF-9: CUANDO une registros, EL SISTEMA pasa al registro que queda todo lo que apuntaba a los otros: consultas y todo lo
  que cuelga de ellas, datos del paciente de cada HC, adjuntos, vacunas, el vínculo con cada ficha de cada HC, la
  pertenencia a la lista de cada médico, turnos, recetas, notas, la ficha elegida (RF-18), las marcas guardadas por
  paciente (por ejemplo la de la 104 RF-75b), las colas de envío pendientes, el listado de Deudores guardado (103 RF-41b)
  y cualquier otra referencia guardada en el dispositivo. No borra ni vacía ningún dato clínico.
- RF-9b: SI el médico tenía abierta en pantalla (o en el historial de navegación) una pantalla de un registro que se
  absorbió, ENTONCES EL SISTEMA la lleva al registro que queda, sin mostrar «paciente no encontrado».
- RF-10: CUANDO une registros con cambios todavía sin enviar a la web de una HC, EL SISTEMA conserva la ficha de cada
  dato y envía cada cambio una sola vez **a la ficha a la que pertenece**, aunque el paciente tenga abierta una consulta de
  otra ficha de esa HC.
- RF-10b: SI un registro tiene el alta en turnos sin confirmar, ediciones de sus datos personales pendientes de envío a
  turnos (por ejemplo, un teléfono cambiado sin enviar) o datos de una HC sin ficha (cargados antes de resolver su
  vínculo), ENTONCES EL SISTEMA no une **ese registro entero** con ningún otro, por ningún camino (ni por DNI ni por número
  de turnos, RF-6 y RF-7): lo une recién cuando turnos confirma el alta y las ediciones, y la HC resuelve su ficha; hasta
  entonces se ve aparte, como hoy (D6, T8).
- RF-11: EL SISTEMA hace la unión solo en el dispositivo: no escribe nada en turnos ni en las webs de las HC por haber
  unido, y lo que cambia al unir no queda pendiente de envío. Los cambios que ya estaban pendientes en el registro que
  queda se envían como antes.
- RF-12: CUANDO vuelve a traer la cartera de una HC o la lista de turnos, EL SISTEMA no vuelve a crear un registro aparte
  para una persona que ya unió.
- RF-13: EL SISTEMA no separa sola una unión ya hecha, aunque después cambie el DNI, la fecha de nacimiento o el sexo de
  alguno de los datos, o llegue un registro nuevo que haría el grupo no unible (ese registro nuevo queda aparte). El
  vínculo con cada ficha sigue las reglas de su HC (en odontología, la 102 RF-29c lo puede descartar; en pediatría y la HC
  general no se revalida).
- RF-14: SI una unión no se puede completar (corte, cierre de la app, error), ENTONCES EL SISTEMA deja todo como estaba
  antes de esa unión (todo o nada) y la vuelve a intentar la próxima vez.
- RF-30: MIENTRAS un registro tiene una consulta abierta en pantalla en ese dispositivo o un envío a la web en curso, EL
  SISTEMA no lo une; lo intenta en la próxima pasada (RF-20) o al volver a traer la cartera.

### Fichas gemelas de una misma HC
Vale igual para pediatría, la HC general y odontología (D3).

- RF-15: CUANDO, al unir, el paciente queda vinculado con fichas gemelas en una HC, EL SISTEMA guarda el vínculo con
  todas y cada dato sigue perteneciendo a su ficha.
- RF-16: CUANDO el médico abre esa HC de un paciente con fichas gemelas y todavía no eligió ficha (RF-18), EL SISTEMA
  muestra solo «Este paciente tiene N fichas en la web de <HC> con el mismo DNI. Elegí cuál abrir.» con, por ficha,
  nombre, apellido, fecha de nacimiento y número de ficha, sin mostrar antes ningún dato clínico de esa HC, y abre solo la
  que elige: muestra solo las consultas y datos del paciente de esa ficha.
- RF-17: MIENTRAS el médico trabaja en la ficha elegida, EL SISTEMA guarda y envía todo lo nuevo (consultas, secciones,
  datos del paciente, adjuntos) a esa ficha y no a otra.
- RF-18: CUANDO el médico vuelve a abrir esa HC, EL SISTEMA abre directamente la ficha que **ese médico** eligió en ese
  dispositivo y MIENTRAS la muestra, deja a la vista «Este paciente tiene otras fichas en la web de <HC>: estás viendo la
  ficha N de M» con el botón «Cambiar», que vuelve a la elección de RF-16 (D4, D7). Otro médico en el mismo dispositivo
  elige la suya.
- RF-18b: SI la ficha recordada ya no está vinculada con el paciente (por la regla de su HC, RF-13), ENTONCES EL SISTEMA
  olvida esa elección y vuelve a preguntar (RF-16); si queda una sola ficha, la abre sin preguntar ni mostrar el aviso.
- RF-19: SI los registros de una misma HC con el mismo DNI no forman un grupo unible (RF-4, RF-5), ENTONCES EL SISTEMA no
  los une: quedan como pacientes separados, como hoy (en odontología, con el aviso de la RF-25 de la 102, sin vincular).

### Limpiar lo que ya está en el dispositivo
- RF-20: CUANDO cualquier usuario abre la lista de pacientes, EL SISTEMA aplica RF-3 a RF-19 y RF-30 a **todos** los
  registros del dispositivo (no solo los del usuario en sesión), incluidos los que quedaron sueltos después de vincular un
  paciente con su ficha y los creados en la app que ya tienen número de turnos.
- RF-21: MIENTRAS limpia, EL SISTEMA sigue mostrando la lista y la búsqueda con lo que hay, y no hace ningún pedido a turnos
  ni a las webs por la limpieza.

### Lista y búsqueda
- RF-22: EL SISTEMA muestra a cada paciente una sola vez, y con una cantidad que coincide con las filas que muestra, en: la
  lista de pacientes del médico (y la que ve su secretaria), el selector de paciente al dar o asignar un turno, los
  resultados de búsqueda en turnos sumados a los del dispositivo (un resultado de turnos que ya está en el dispositivo se
  muestra una vez, por número de turnos) y el listado de Deudores de odontología (103).
- RF-23: CUANDO el texto buscado tiene solo dígitos, puntos y espacios y al normalizarlo queda al menos un dígito, EL
  SISTEMA busca los pacientes del dispositivo cuyo DNI normalizado empieza con el texto normalizado («12.345» y «12345»
  encuentran «12.345.678» y «12345678») y a turnos le manda el texto sin puntos ni espacios; la búsqueda por nombre y
  apellido sigue como hoy. Vale para todos los buscadores de pacientes de la app.
- RF-23b: SI el texto buscado es solo puntos y espacios, ENTONCES EL SISTEMA lo trata como búsqueda vacía (lista completa);
  SI son solo ceros («0», «00»), ENTONCES EL SISTEMA no encuentra a nadie por DNI (ningún DNI válido empieza con 0).
- RF-24: CUANDO une registros, EL SISTEMA muestra al paciente en la lista de cada médico que tenía alguno de esos
  registros, y en la de ningún otro. SI en alguno de los registros el paciente estaba **bloqueado** para un médico,
  ENTONCES queda bloqueado para ese médico después de unir (D9); si no, y en alguno estaba activo en la lista de ese médico,
  queda activo.

### Privacidad entre historias clínicas
- RF-25: EL SISTEMA muestra en la ficha del paciente (lista de consultas, adjuntos, vacunas y cualquier dato de una HC)
  solo lo de las HC que el usuario de la sesión tiene habilitadas.
- RF-26: EL SISTEMA no muestra en ninguna pantalla, para una HC que el usuario no tiene habilitada, ni su nombre, ni que el
  paciente tiene ficha o consultas en ella, ni cuántas, ni avisos o motivos de error de esa HC.
- RF-26b: EL SISTEMA muestra los datos personales del paciente que son propios de una HC (padre, madre y hermanos, que
  solo trae pediatría) solo a quien tiene esa HC habilitada; los datos personales comunes (teléfono, mail, domicilio, obra
  social, fecha de nacimiento, sexo) se muestran a todos, vengan de donde vengan (D8).
- RF-27: SI al usuario se le deshabilita una HC, ENTONCES EL SISTEMA deja de mostrarle sus datos sin borrarlos; SI se la
  vuelven a habilitar, ENTONCES los vuelve a mostrar.
- RF-28: SI el usuario no tiene ninguna HC habilitada (secretaria, o administrador o médico sin HC), ENTONCES EL SISTEMA no
  muestra consultas ni datos de ninguna HC en la ficha del paciente.
- RF-29: EL SISTEMA no borra la base del dispositivo al cerrar sesión (sin cambios respecto de hoy).

## Requisitos no funcionales
- Funciona igual en web, Android e iOS. Se especifica **con conexión** (D6): esta spec no agrega lógica para el uso sin
  señal ni cambia la que ya existe (desvío del principio 2 de la constitución aceptado por el usuario para esta spec,
  anotado como pendiente).
- La unión y la limpieza usan solo lo que ya está en el dispositivo.
- Cero pedidos nuevos a turnos o a las webs de las HC por unir o limpiar.
- Con 5000 registros de pacientes en el dispositivo (prueba con datos generados): la limpieza completa termina en menos de
  60 s en la web, y mientras tanto la lista responde a una búsqueda o un toque en menos de 1 s.
- Ni datos reales, ni DNI de prueba de personas reales, ni tokens en el repositorio (incluidos tests y esta spec).
- No hacen falta cambios en las APIs Laravel ni en turnos.
- **Riesgo cierto de migración de la base local**: guardar varias fichas por paciente y HC, la ficha de cada dato, la
  ficha elegida por médico y buscar por DNI normalizado en 5000 registros probablemente lo exijan. Se decide en el plan,
  con aprobación explícita del usuario antes de crear la migración (numeración global: `main` llega a `10.sqm`).

## Casos límite
- Mismo chico como paciente de turnos y como ficha de pediatría sin vínculo, mismo DNI, una sola fecha cargada: se unen
  (fechas compatibles).
- Madre (en clínica, con su DNI) y su hijo (en pediatría, cargado con el DNI de la madre), fechas distintas: no se unen
  (RF-5).
- A (turnos, sin fecha), B (pediatría, fecha X) y C (clínica, fecha Y) con el mismo DNI en el dispositivo a la vez: B y C no
  son compatibles → no se une ninguno (RF-5), sin importar el orden. Si A y B ya estaban unidos y C llega después: A+B
  siguen unidos y C queda aparte (RF-13). Dos dispositivos con historias distintas pueden quedar distinto: se acepta (la
  unión es solo local).
- Mellizos con el DNI de un padre, misma fecha y sexo compatible: fichas gemelas → un solo paciente con elección de ficha
  (D1). Con sexo cargado y distinto, separados (D2).
- Hermanos con el DNI de un padre y fechas distintas: quedan separados (RF-19).
- Fecha `1000-01-01` o `0000-00-00` en una ficha: cuenta como vacía. «2015-03-01» y «2015-03-01 00:00:00»: iguales.
- Sexo «M» en turnos y «masculino» en una cartera: iguales. Sexo con un código desconocido: vacío.
- Nombre de pila distinto con mismo DNI, fechas y sexos compatibles: se unen (D1). (La 002 RF-11 sigue desempatando por
  apellido al resolver el vínculo con la web: es otra regla, no cambia.)
- Ficha con DNI 1 y su gemela con el DNI real: la de DNI 1 no es válida y queda aparte, como hoy (RF-2), salvo que la web
  la tenga vinculada con el mismo número de turnos (RF-6).
- Dos pacientes de turnos con el mismo DNI: no se une nada por documento (RF-4).
- Fichas de una HC vinculadas en la web con números de turnos distintos: son dos personas para turnos; no se unen (RF-4).
- Ficha vinculada por la web con un número de turnos, con fecha distinta de la de turnos: se une igual (RF-6).
- Registro creado en la app cuya alta turnos todavía no confirmó (o con datos de una HC sin ficha), con el DNI de un
  paciente de turnos del dispositivo: se ve aparte hasta que se confirma, y recién ahí se une (RF-10b, D6).
- Consulta pendiente de envío de la ficha 10 y consulta abierta de la ficha 20 del mismo paciente unido: cada una va a su
  ficha (RF-10).
- Médico con la consulta abierta en pantalla mientras corre la limpieza: ese paciente no se une hasta que la cierra (RF-30).
- Dos registros a unir con consultas abiertas de la misma HC y el mismo tipo: se conservan las dos (nada se borra, RF-9).
- Corte de luz o cierre de la pestaña en medio de una unión: queda todo como antes y se reintenta (RF-14).
- Paciente unido al que después le corrigen el DNI en turnos: sigue unido (RF-13).
- Dos carteras sin turnos con teléfonos distintos: queda el del registro que estaba antes en el dispositivo (RF-8).
- Dos notas libres distintas: quedan las dos (RF-8b).
- Médico con el paciente inactivo en un registro y activo en otro: queda activo (RF-24).
- Médico con el paciente bloqueado en un registro y no bloqueado en otro: queda bloqueado para ese médico (RF-24, D9); para
  los demás médicos no cambia.
- Dos registros con el mismo número de turnos y el absorbido con un teléfono cambiado sin enviar: no se unen hasta que
  turnos confirma el cambio (RF-10b); recién ahí se unen y no se pierde nada.
- Registro unido por número de turnos que tenía dos DNI (el de turnos y otro en una cartera): para unirse por DNI con otros
  cuenta solo el DNI de turnos (definición de grupo por DNI).
- A y B ya unidos (con la fecha que completó B) y llega C con otra fecha: C se compara con A+B tal como están y queda aparte
  (RF-5, T2).
- Médico de clínica y pediatra que usan el mismo navegador: cada uno ve en la ficha del paciente solo los datos de sus HC
  (RF-25, RF-26), y cada uno su ficha elegida (RF-18, D7). El médico de clínica ve teléfono, obra social, fecha de
  nacimiento y sexo del paciente unido, pero no padre, madre ni hermanos (RF-26b, D8).
- Médico al que el administrador le saca pediatría: deja de ver esos datos en la ficha; las del dispositivo no se borran
  (RF-27).
- Paciente con fichas gemelas en una HC que el médico no tiene habilitada: no ve aviso ni elección (RF-26).
- Fichas gemelas compatibles en odontología: un solo paciente con elección de ficha (D3). Si no son compatibles, sigue el
  aviso de la 102 sin vincular (RF-19).
- Ficha elegida de odontología que la cartera deja de traer (102 RF-29c): se vuelve a preguntar; si queda una sola, se abre
  sin aviso (RF-18b).
- Elección hecha en un dispositivo: en otro dispositivo se vuelve a preguntar.
- Pantalla abierta de un registro absorbido (o «atrás» del navegador): lleva al registro que queda (RF-9b).
- Búsqueda con «12.» o un solo dígito: prefijo del DNI normalizado. «0» o «00»: nadie por DNI. Solo «. .»: lista completa
  (RF-23b). Letras y números mezclados («perez 123»): como hoy.
- Búsqueda en turnos que trae un paciente ya presente en el dispositivo: aparece una vez (RF-22).

## Fuera de alcance
- Unificar las fichas gemelas en la base de la web de cada HC (otro repo, aparte), y corregir DNI en turnos o en las webs.
- Escribir el vínculo con turnos (número de turnos) en las webs por haber unido.
- Cambiar cómo turnos guarda o busca el DNI.
- Las fichas con DNI inválido (por ejemplo, DNI 1) y sus gemelas: siguen como hoy (salvo RF-6).
- Separar desde la app dos pacientes unidos por error (D5). **Queda como pendiente** para una spec posterior si aparece
  algún caso real; mientras tanto, RF-2 a RF-5, RF-10b y RF-19 dejan separados los casos dudosos.
- Borrar la base del dispositivo al cerrar sesión.
- **Sin señal** (D6): cualquier comportamiento especial sin conexión (unir o limpiar sin señal, altas sin confirmar que
  esperan la conexión, HC deshabilitadas mientras no hay señal). **Queda como pendiente** para una spec posterior; esta
  spec solo garantiza que lo no confirmado no se une (RF-10b).
- El control de acceso a las fichas en la API de turnos (spec 006).

## Criterios de finalización
- Cada RF de lógica con test en verde (RF-1 a RF-15, RF-17, RF-18b, RF-19 a RF-21, RF-23 a RF-28, RF-26b, RF-30), con
  datos generados en el test; RF-26b con un test de la regla de qué datos personales se muestran según las HC habilitadas
  (principio 5); los de pantalla (RF-9b, RF-16, RF-18, RF-22, RF-26, RF-26b en la ficha), además con su paso manual
  (incluida la elección de ficha en odontología).
- Prueba manual en `devWeb` contra las copias locales, **con pacientes de prueba creados para la prueba** (DNI ficticios
  libres en las copias, nunca datos reales) y borrados al terminar: un paciente cargado como turnos + ficha de pediatría +
  alta en la app sale una vez y abre siempre la misma HC; dos fichas gemelas de prueba con el aviso y la elección; búsqueda
  por DNI con y sin puntos; dos médicos en el mismo navegador sin ver las HC del otro; ningún pendiente perdido ni
  duplicado después de la limpieza (conteos antes y después).
- Notas agregadas en las specs 002 (RF-37, caso límite, P9) y 102 (RF-25, RF-27, caso límite).

## Relación con otras specs
- **002, RF-37**: queda así: «CUANDO llega en la cartera un paciente que la web tiene vinculado con turnosonlinebb, EL
  SISTEMA lo guarda como el mismo paciente que llega de turnosonlinebb; SI no tiene ese vínculo, ENTONCES EL SISTEMA lo une
  por DNI según la spec 009 (RF-1 a RF-5) y, si no hay con quién unirlo, lo guarda con un id propio de esa historia
  clínica, siempre el mismo.» Se sugiere agregar en la 002, junto a RF-37, al caso límite de las dos carteras y a P9:
  «[modificado por la 009: se une por DNI válido cuando es seguro]».
- **002, RF-11**: la elección entre fichas posibles al resolver el vínculo sigue igual (y su desempate por apellido, que no
  choca con D1: D1 solo rige al unir registros del dispositivo); esta spec agrega la elección al abrir la HC cuando ya hay
  fichas gemelas vinculadas.
- **102 (odontología)**: RF-22 a RF-24 y RF-29c no cambian (la comparación «como número» ya era la normalizada). **Modifica
  la RF-25** (D3), que queda así: «SI hay más de una ficha con ese DNI en la cartera, ENTONCES EL SISTEMA, si forman un
  grupo unible según la spec 009, vincula al paciente con todas y deja elegir cuál abrir (009 RF-15 a RF-18b); si no, no
  vincula y muestra «Hay más de una ficha de odontología con el DNI <documento> en la web: avisale al administrador de la
  web».» **Modifica la RF-27**, que queda así: «CUANDO el médico abre su lista de pacientes, EL SISTEMA suma su cartera de
  odontología: cada ficha se une con los registros del dispositivo según la spec 009 (RF-3 a RF-8); si no hay con quién
  unirla, se agrega con un id propio de odontología, siempre el mismo.» Se sugiere agregar en la 102, junto a RF-25, RF-27
  y al caso límite «Dos fichas en la cartera con el mismo DNI»: «[modificado por la 009]».
- **103 RF-41b y 104 RF-75b**: lo guardado por paciente pasa al registro que queda (RF-9); no cambian sus reglas.

## Decisiones cerradas (usuario, 2026-12-07; todas con la opción recomendada)
- D1 (era P1). Solo la fecha de nacimiento (y el sexo, D2) generan duda; el nombre de pila y el apellido no se comparan,
  porque suelen estar escritos distinto en cada base. Consecuencia aceptada: mellizos con el DNI de un padre, misma fecha y
  sexo compatible quedan como un solo paciente con elección de ficha. Descartado: exigir el mismo nombre de pila.
- D2 (era P2). Sexo cargado y distinto en ambos registros también es duda: no se unen (RF-5, RF-19).
- D3 (era P3). La elección de ficha gemela vale igual en odontología; modifica la RF-25 (y la RF-27) de la 102.
  Descartado: dejar odontología como está.
- D4 (era P4). La ficha elegida se recuerda y se abre directo, con el aviso de que hay otras fichas y el botón «Cambiar»
  siempre a la vista (RF-18, RF-18b). Descartado: preguntar cada vez.
- D5 (era P5). Separar pacientes unidos por error queda fuera de alcance, anotado como pendiente.

## Decisiones cerradas (usuario, 2026-12-07, segunda ronda)
- D6 (era P1 de la segunda ronda). El usuario: «por ahora no importa, la app siempre va a tener conexión, ya veremos luego el tema de la no
  conexión». El uso sin señal queda **fuera de alcance** (pendiente). Comportamiento mínimo y seguro: un registro con alta
  no confirmada por turnos o con datos de una HC sin ficha no se une hasta que se confirme (RF-10b); no hay lógica especial
  sin conexión. Descartado: unir ya (alta que no sale, datos sin ficha a la ficha elegida).
- D7 (era P2 de la segunda ronda). La ficha gemela elegida se recuerda **por médico en cada dispositivo** (RF-18). Descartado: una elección para
  todo el dispositivo.
- D8 (era P3 de la segunda ronda). Los datos personales propios de una HC (padre, madre, hermanos de pediatría) solo los ve quien tiene esa HC;
  los comunes (teléfono, mail, domicilio, obra social, fecha de nacimiento, sexo) los ven todos (RF-26b). Descartado:
  mostrarlos a todos, o no completar nada con datos de una cartera.

## Decisiones técnicas del planificador (QA del reviewer, 2026-12-07)
- T1. Precedencia del registro que queda: con número de turnos > el que está desde antes (RF-8). Descartado: priorizar una
  HC sobre otra (no hay dueño claro entre carteras).
- T2. (Redefinida tras la segunda QA, H21.) Compatibilidad por grupo entero, con los datos que cada registro tiene en el
  dispositivo en ese momento; un registro ya unido cuenta como uno, con sus datos actuales. Entre registros todavía no
  unidos el resultado no depende del orden. Para uno ya unido sí puede depender, pero solo en la dirección segura: una unión
  solo completa vacíos, así que deja más datos para comparar y nunca hace compatible lo que antes no lo era (a lo sumo deja
  aparte un registro que con los datos originales se habría unido). Así **no hace falta conservar los datos originales**
  de cada registro ni sumar eso a la migración. Descartado: comparar con los datos originales (obligaría a guardarlos
  aparte, con más riesgo de migración).
- T3. El número de turnos une aunque fecha o sexo difieran (RF-6): lo declara el dueño del dato. Descartado: aplicarle
  también la duda (rompería la 002 RF-37 vigente).
- T4. No unir registros con una consulta abierta en pantalla o un envío en curso (RF-30). Descartado: unir y redirigir lo
  que escriba el autoguardado (riesgo de escribir con un id que ya no existe).
- T5. La limpieza recorre todo el dispositivo, para cualquier rol (RF-20): la privacidad la cuidan RF-24 a RF-28.
- T6. Notas libres distintas se conservan las dos (RF-8b): principio 3, no se pierde lo que alguien escribió.
- T7. La pertenencia de una ficha a un paciente sigue la regla de cada HC; la unión de registros no se deshace (RF-13,
  RF-18b).
- T8. (Segunda QA, H2 y H22.) RF-10b frena **el registro entero**, no solo lo afectado, y por cualquier camino de unión
  (también RF-6 y RF-7): es lo más simple y seguro, porque no hay que decidir qué parte de un registro se mueve y qué parte
  espera, y lo pendiente nunca cambia de destino. Descartado: unir y dejar esperando solo lo pendiente (dos estados por
  registro, más casos de error).
- T9. (Segunda QA, H24.) Un registro ya unido participa en un grupo por DNI solo con el DNI de sus datos personales (los
  del registro que quedó, RF-8). Descartado: que cuenten todos los DNI que absorbió (un mismo paciente estaría en varios
  grupos a la vez y podría unir a dos personas por transitividad).

## Decisiones cerradas (usuario, 2026-12-07, tercera ronda)
- D9. Si en alguno de los registros el paciente está **bloqueado** para un médico, después de unir queda bloqueado para
  ese médico: se respeta el bloqueo (RF-24). Descartado: que gane «activo».

## Dudas abiertas
- Ninguna.
