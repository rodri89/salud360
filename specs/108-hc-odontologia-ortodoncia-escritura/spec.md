# Spec 108 — HC de odontología: escritura de Historia médica, Examen clínico, Examen intrabucal y Plan de pagos

Estado: implementada (2026-12-14; aprobada el 2026-12-12). Falta la prueba manual del usuario y el despliegue (plan §7.1).

Depende de: **104** (escritura: envío diferido, estados, consulta de referencia, registro de envíos), **105** (lectura de
estas cuatro secciones y consultas de ortodoncia), **106** y **107** (perfil del médico).

## Contexto y objetivo

La spec 105 hizo que la app muestre, en **solo lectura**, cuatro secciones de la consulta de ortodoncia de la web:
Historia médica, Examen clínico, Examen intrabucal y Plan de pagos. Ya están en producción y el usuario las probó
(2026-12-12). El pedido original era leerlas primero y **después escribirlas**: esta spec cubre la escritura desde la app.
Plan de tratamiento y Trabajo realizado ya se escriben (104/105) y no cambian.

La web es la dueña de los datos (constitución #2): la app escribe con las reglas con las que guarda la web (salvo las
diferencias deliberadas anotadas), por la API Salud 360 del Laravel de odontología, con la cola de envíos de la 104 (sin
señal, sin duplicados, con estados).

**Cómo guarda hoy la web estas secciones (copia local = producción):**

- **Historia médica** (una fila por paciente): al guardar la consulta de ortodoncia, la web toma la fila del paciente
  (sin orden fijo) y la **pisa entera** (ocho casillas, `tratamiento_medico`, «Medicación actual»), dejando como consulta
  de referencia la consulta desde la que se guardó; si no hay fila, la crea. **No guarda sin elegir SI o NO**: la web
  exige `tratamiento_medico`, y lo guarda como `si` o `no` (minúscula). «Medicación actual» puede quedar vacía.
- **Examen clínico** y **Examen intrabucal** (una fila por paciente cada uno): igual que la historia médica, se pisan
  enteros con todas las casillas (independientes: la web permite marcar opciones contradictorias) y la consulta de
  referencia pasa a la consulta desde la que se guardó.
- **Plan de pagos** (lista de cuotas por paciente: cuota (texto), valor (hasta 8 enteros y 2 decimales), descripción,
  extra, fecha, pagado):
  - «Crear plan de pagos» genera, a partir de cantidad y valor de cuotas iniciales y mensuales, filas «Cuota inicial N» y
    «Cuota mensual N» con el valor **redondeado a entero** y la fecha de hoy; «+» agrega una «Cuota adicional» con valor
    con decimales.
  - En cada cuota se editan descripción, extra, fecha y «Pagado»; «Actualizar» cambia el valor de las cuotas **no
    pagadas** iniciales/mensuales.
  - «Guardar» manda la lista entera y la web la aplica **por posición** sobre las cuotas existentes (las que sobran se
    borran) y pone en **todas** la consulta desde la que se guardó. Ojo: la web muestra las cuotas ordenadas por fecha
    pero las guarda por posición sin orden fijo, así que puede pisar una cuota con los datos de otra.
  - La pantalla de la web no ofrece borrar una cuota suelta (existe la ruta, pero no un botón).

## Usuarios

- **Médico con la HC `odontologia` habilitada**, vinculado, con licencia vigente y con la sección en su perfil (107): la
  escribe. Si la sección no está en su perfil, no la ve ni la escribe (107 RF-11).
- **Secretaria** y **administrador**: sin cambios (no ven historias clínicas).

## Historias de usuario

- HU-1. Como odontólogo, quiero completar y corregir la historia médica, el examen clínico y el examen intrabucal desde la
  app, para no tener que abrir la web.
- HU-2. Como odontólogo, quiero armar el plan de pagos, editar sus cuotas, borrar las que no van y marcar las pagadas desde
  la app.
- HU-3. Como odontólogo sin señal, quiero cargar igual y que se envíe solo cuando vuelva la conexión.

## Definiciones

- **Secciones de una fila**: Historia médica, Examen clínico, Examen intrabucal.
- **Cuota**: una fila del plan de pagos.
- **Envío, cola, estados, consulta de referencia, descartado**: como en la 104.
- **Gana lo último**: en las secciones de una fila, lo que llega a la web reemplaza lo que hay, sin comparar con lo que
  la app había leído (DW-108-1).

## Requisitos funcionales

### A. Qué se escribe y desde dónde

- RF-1: EL SISTEMA permite editar las cuatro secciones en cualquier consulta listada del médico (de odontología general o
  de ortodoncia, 105 RF-20), con esa consulta como consulta de referencia del cambio, si la sección está en su perfil y
  no la ocultó para sí (107). Esto reemplaza el «siempre solo lectura» de la 105 (RF-22) y de la 107 (RF-12).
- RF-2: EL SISTEMA no permite editar en la vista sin consulta, porque no tiene consulta de referencia (104 RF-15 y RF-16):
  ahí siguen en solo lectura.
- RF-3: EL SISTEMA guarda cada cambio primero en el dispositivo (autoguardado como la 101) y lo envía a la web con la cola de
  la 104: nunca desde el autoguardado, unos 4 segundos después del último cambio, en orden, una sola vez aunque se repita
  (clave de envío), con «Falta enviar», «Enviando», «En espera» o «No se pudo enviar» y el contador de la cabecera (104
  RF-30 a RF-38; 107 RF-20 a RF-25 para lo que no se ve). En estas cuatro secciones no existe el estado «La web tiene
  cambios más nuevos» (DW-108-1).
- RF-4: MIENTRAS la licencia de odontología esté vencida o la consulta de referencia no exista todavía en la web, EL SISTEMA
  no envía y lo deja «En espera» con el motivo de la 104 (RF-5, RF-16).
- RF-5: EL SISTEMA no crea consultas por escribir estas secciones: «Nueva consulta» sigue como la 104/107 (tipo 5).

### B. Secciones de una fila

- RF-10: CUANDO se guarda la Historia médica, EL SISTEMA deja en la web las ocho casillas, `tratamiento_medico`
  exactamente `si` o `no` y «Medicación actual» (vacía = vacía), y la consulta de referencia de la fila pasa a la consulta
  desde la que se guardó, como la web. (Decisión del usuario, 2026-12-12)
- RF-11: SI la Historia médica no tiene elegido SI o NO, ENTONCES EL SISTEMA guarda lo cargado en el dispositivo como
  **borrador**, **no lo envía** y muestra en la tarjeta «Falta elegir SI o NO en tratamiento médico», como la web (que no la
  guarda sin eso); una fila de la web con un valor distinto de `si`/`no` (105 RF-32b) se muestra sin opción elegida y, al
  editarla, hay que elegir una.
- RF-11b: EL SISTEMA trata ese borrador como algo que **no es un envío**: no tiene estado de envío ni suma al contador de
  la cabecera; la tarjeta lo muestra con el aviso de RF-11 y un botón «Descartar», que lo borra y vuelve a mostrar lo de la
  web; la lectura de la web se sigue guardando por debajo (no la tapa, a diferencia de 104 RF-38) y es lo que queda al
  descartar. CUANDO el médico elige SI o NO, el borrador pasa a ser un envío normal (RF-3). (Criterio del planificador)
- RF-17: MIENTRAS una sección de una fila esté **sin cargar** en la web (llegó el bloque `ortodoncia` sin fila) y el médico
  pueda editarla (consulta listada, RF-1), EL SISTEMA muestra **directamente el formulario vacío** para completar, **sin
  botón «Cargar»**, con el aviso «Sin datos cargados en la web» arriba del formulario (así una casilla vacía no se presenta
  como un «no» de la web, constitución #3). La Historia médica aparece sin SI/NO elegido; marcar algo sin SI/NO deja el
  borrador de RF-11/RF-11b. (Decisión del usuario, 2026-12-14; reemplaza el botón «Cargar» del 2026-12-12)
- RF-17b: EL SISTEMA crea la fila en la web **solo con el primer cambio del médico** en ese formulario (y la Historia médica,
  además, con SI o NO elegido, RF-11): abrir la consulta, desplegar la tarjeta o tocar el «Guardar» de la consulta sin haber
  cambiado nada **no** crea ni envía nada. Al crearse, lo no marcado queda en «no», como la web, y el aviso desaparece.
  (Criterio del planificador, 2026-12-14: crear la fila sin que el médico cargue nada inventaría respuestas, constitución #3)
- RF-17c: EL SISTEMA no muestra el formulario en la vista sin consulta (RF-2) ni cuando la historia llegó **sin bloque**
  `ortodoncia` (105 RF-36b): ahí la tarjeta sigue en solo lectura con el texto de la 105 («Sin datos cargados en la web» o
  «La web de odontología todavía no envía esta sección», según lo último traído).
- RF-12: CUANDO se guarda el Examen clínico o el Examen intrabucal, EL SISTEMA deja en la web todas sus casillas (las
  marcadas en sí, las demás en no; independientes, como la web) y la consulta de referencia pasa a la consulta desde la
  que se guardó. (Decisión del usuario, 2026-12-12)
- RF-13: EL SISTEMA envía cada sección de una fila **entera** (como la web) y **gana lo último** (DW-108-1): la API no
  compara versiones ni rechaza por cambios hechos en la web o en otro dispositivo; si hay varias filas del paciente,
  escribe la de menor id (DW-105-1, la misma que muestra la app). (Decisión del usuario, 2026-12-12)
- RF-14: SI cuando llega el envío la fila ya no existe en la web (la borraron), ENTONCES EL SISTEMA (la API) la **crea** con
  lo enviado, como hace la web cuando no hay fila (coherente con «gana lo último»; criterio del planificador).
- RF-15: EL SISTEMA no envía una sección de una fila que el médico abrió y no cambió; varios cambios seguidos de la misma
  sección que todavía no salieron se juntan en un solo envío con la sección entera (como la alerta de la 104).
- RF-16: CUANDO el envío se confirma, EL SISTEMA muestra lo que devolvió la web (104 RF-36); mientras no se confirme, la
  versión del dispositivo (104 RF-38). Lo que la web cambie después se ve en la próxima lectura.
- RF-16b: CUANDO llega una fila completa y válida del bloque `ortodoncia` (Historia médica, Examen clínico, Examen
  intrabucal o una cuota del Plan de pagos) y ese dato no tiene un envío pendiente ni rechazado (RF-30), EL SISTEMA reemplaza
  **todos** sus valores por los de la web, **también los textos vacíos** (medicación, descripción, extra): «la web manda».
  Así, lo que la app envía después (la sección entera, RF-13) nunca reescribe un texto que la web había vaciado. «Un vacío no
  pisa» (102 RF-57) sigue valiendo para respuestas con error, filas que no se entienden, respuestas sin bloque (105 RF-38c) y
  claves que no vinieron en la fila. (Decisión del usuario, 2026-12-12)

### C. Plan de pagos (por cuota)

- RF-20: EL SISTEMA permite, en el plan de pagos, cada una de estas acciones como un **envío aparte** (decisión del
  usuario, 2026-12-12): agregar una cuota; generar varias (RF-22); editar los campos de una cuota (cuota, valor,
  descripción, extra, fecha); marcar o desmarcar «Pagado»; y borrar una cuota.
- RF-21: EL SISTEMA acepta en el valor de una cuota montos mayores o iguales a 0 con hasta 2 decimales y hasta 8 enteros
  (como debe/haber en la 104 RF-24), con coma o punto; la cuota (texto) es obligatoria y de **hasta 191 caracteres** (largo
  de la columna; si la API informa otro tope, manda la API), con el aviso «Cuota: hasta 191 caracteres»; descripción y extra
  son opcionales, de hasta el tope de su columna de texto (65.535 bytes), con el aviso «Descripción: es demasiado larga» /
  «Extra: es demasiado largo»; la fecha es obligatoria (dd/mm/aaaa). Un valor con más de 2 decimales, negativo o con más de
  8 enteros muestra «Valor: hasta 8 enteros y 2 decimales, sin negativos». Una cuota nueva sin texto propuesto lleva «Cuota
  adicional», como la web.
- RF-21b: SI el médico no tocó el valor de una cuota que en la web es negativo o tiene más de 2 decimales, ENTONCES EL
  SISTEMA no lo valida con RF-21 ni lo envía (al editar se mandan solo los campos cambiados, RF-25), como 104 RF-24b; si lo
  tocó, vale RF-21.
- RF-22: CUANDO el médico genera cuotas a partir de cantidad y valor de iniciales y mensuales, EL SISTEMA crea «Cuota inicial
  1…N» y «Cuota mensual 1…M» con ese valor **con hasta 2 decimales, sin redondear** (DW-108-2), la fecha de hoy del
  dispositivo (DW-108-5) y sin pagar.
- RF-22b: EL SISTEMA valida «Generar cuotas» antes de crear nada: cantidades enteras de **0 a 120** cada una (iniciales y
  mensuales), **al menos una cuota en total** y el valor de cada tipo con cantidad mayor que 0 con la regla de RF-21; si
  algo no cumple, no genera ninguna y avisa «Cantidad: un número entero de 0 a 120», «Generá al menos una cuota» o el aviso
  de valor de RF-21. (Máximo de 120: criterio del planificador, diez años de cuotas mensuales)
- RF-23: CUANDO el médico genera cuotas, EL SISTEMA **solo agrega** las cuotas nuevas al final del plan y **no toca ninguna
  existente**, ni pagadas ni no pagadas (no cambia su valor ni las borra); para quitar alguna, el médico la borra una por
  una (RF-27). (Decisión del usuario, 2026-12-12)
- RF-24: EL SISTEMA permite editar a mano cualquier campo de una cuota pagada, como de una no pagada. (Decisión del usuario,
  2026-12-12)
- RF-25: CUANDO se edita una cuota o se marca/desmarca «Pagado», EL SISTEMA envía **solo los campos cambiados** (como el plan
  de tratamiento de la 104, RF-22 y RF-42) y gana lo último en cada campo; la consulta de referencia de esa cuota pasa a la
  consulta desde la que se cambió. Las demás cuotas no cambian. (Decisión del usuario, 2026-12-12; «solo los campos
  cambiados» y «Pagado» como cambio de la cuota: criterio del planificador)
- RF-26: CUANDO se agrega o se genera, cada cuota nueva queda con la consulta desde la que se creó como consulta de
  referencia.
- RF-27: CUANDO el médico borra una cuota, EL SISTEMA pide confirmación («¿Borrar la cuota <texto> del <fecha>?») y la borra
  en la web como la ruta de la web (borrado físico). (Decisión del usuario, 2026-12-12)
- RF-28: SI una cuota que la web ya no tiene tenía un envío pendiente o rechazado (edición, «Pagado» o borrado), ENTONCES EL
  SISTEMA muestra «Esa cuota ya no existe en la web» en ese envío, con «Descartar», no la recrea y, al descartar o al
  releer, la deja inactiva sin la marca «Ya no figura en la web» (como la fila del trabajo en 104 RF-41 tras la corrección
  del 2026-11-22).
- RF-28b: CUANDO una cuota borrada **desde la app** se confirma, EL SISTEMA la saca del plan y la relectura no la muestra
  ni le pone «Ya no figura en la web».
- RF-28c: SI la web borró una cuota **sin** que la app tuviera un envío de por medio, ENTONCES EL SISTEMA aplica la 105 RF-38:
  la conserva, la sigue mostrando y la marca «Ya no figura en la web».
- RF-29: EL SISTEMA muestra cada cuota con su estado de envío y el plan sigue ordenado como la 105 RF-34 (sin fecha
  primero, después fecha e id); una cuota agregada desde la app y todavía sin confirmar se ordena con los mismos criterios.
- RF-29b: EL SISTEMA no cambia saldos, Deudores (103) ni «De tus trabajos» por nada del plan de pagos (cuotas ni «Pagado»):
  esos números siguen saliendo solo del Trabajo realizado.

### D. Lo que muestra la app mientras tanto

- RF-30: MIENTRAS una sección o cuota tenga un envío pendiente o rechazado, EL SISTEMA muestra la versión del dispositivo y
  la lectura de la web no la reemplaza (104 RF-38); con el envío confirmado, muestra lo que devolvió la web.
- RF-31: SI la web rechaza un envío por datos inválidos, ENTONCES EL SISTEMA muestra «No se pudo enviar: <mensaje de la
  web>» con «Reintentar» y «Descartar» (104 RF-34); descartar vuelve a mostrar lo de la web.
- RF-32: SI la sección sale del perfil o el médico la oculta con envíos rechazados, ENTONCES se resuelven desde el contador
  (107 RF-21), con la descripción de RF-33.
- RF-33: EL SISTEMA describe el dato de estos envíos en la lista del contador así: «Historia médica», «Examen clínico»,
  «Examen intrabucal», y cada cuota por su texto, su fecha (dd/mm/aaaa) y su valor (107 RF-22 ampliado).

### E. La API de la web (comportamiento; fuera de este repo)

- RF-40: EL SISTEMA (la API) acepta escribir la historia médica, el examen clínico y el examen intrabucal de un paciente de
  la cartera, enteros, con la consulta de referencia (una consulta listada del médico de cualquier tipo) y la clave de
  envío, con las reglas de la web (`tratamiento_medico` obligatorio y solo `si`/`no`; casillas sí/no); escribe la fila de
  menor id o la crea si no hay (RF-13, RF-14) y devuelve la sección guardada.
- RF-41: EL SISTEMA (la API) acepta, sobre cuotas del paciente y con clave de envío: alta de una cuota, alta de varias en un
  solo pedido (generar, todas o ninguna), cambio de los campos enviados de una cuota (incluido «pagado») y borrado de una
  cuota; con las validaciones de RF-21 y la consulta de referencia de RF-25/RF-26; devuelve lo guardado con su id. Una cuota
  inexistente responde «Esa cuota ya no existe en la web» (salvo el reintento de un envío ya aplicado, que repite su
  respuesta, como la 104).
- RF-42: EL SISTEMA (la API) registra cada envío aplicado en el registro de envíos de la 104 (misma clave = misma respuesta,
  sin volver a aplicarlo); no escribe `medico_infos`; no cambia las pantallas ni las rutas de la web.
- RF-43: EL SISTEMA (la API) responde los mismos errores que la 104 (licencia, cartera, consulta no listada, validación,
  fila inexistente); no responde «conflicto» en estas cuatro secciones.
- RF-44: EL SISTEMA (la API ampliada) llega a producción **antes que la app o junto con ella**. SI la app llega antes, ENTONCES
  los envíos de estas secciones quedan «En espera: la web todavía no acepta cambios desde la app» (104 RF-35), sin perder
  nada del dispositivo, y salen solos cuando la API esté.

### F. Lo que esta spec reemplaza

| RF anterior | Decía | Pasa a ser |
|---|---|---|
| 105 RF-6 | La API no crea, modifica ni borra nada de las secciones nuevas | Las escribe con RF-40 a RF-42 |
| 105 RF-22 | Las cuatro secciones nuevas siempre en solo lectura | Editables en una consulta listada (RF-1); solo lectura en la vista sin consulta (RF-2) |
| 107 RF-12 | Las cuatro nuevas de la 105 son siempre solo lectura | Editables según RF-1 |
| 107 RF-13 (ejemplo) | «Un perfil sin secciones editables (por ejemplo, solo secciones nuevas de la 105)» | Un perfil con solo secciones nuevas **sí** tiene secciones editables; RF-13 sigue valiendo para un perfil sin ninguna editable |
| 105 RF-39 (= 102 RF-57) en las secciones de ortodoncia | Un vacío nunca reemplaza lo ya traído | Una fila completa y válida del bloque reemplaza también los textos vacíos (RF-16b); «un vacío no pisa» queda para errores, filas que no se entienden, sin bloque y claves ausentes |
| 102 RF-7 (con las excepciones de la 104 y la 106 RF-43) | La API solo escribe lo de la 104, las sesiones, la licencia y la asignación automática | Además escribe historia médica, exámenes y cuotas del plan de pagos (RF-40, RF-41) |

## Diferencias deliberadas

- DW-108-1: en las secciones de una fila **gana lo último**, a diferencia de la alerta y el odontograma de la 104 (RF-40:
  «La web tiene cambios más nuevos», «Ver lo de la web», «Enviar igual»). Decisión del usuario, 2026-12-12. Riesgo: un
  cambio hecho en la web o en otro dispositivo después de la última lectura se pisa sin aviso.
- DW-108-2: al generar cuotas, la web redondea el valor a entero; la app lo deja con hasta 2 decimales.
- DW-108-3: la web guarda el plan de pagos entero por posición y cambia la consulta de referencia de todas las cuotas; la
  app escribe cuota por cuota y solo cambia la referencia de la cuota que crea o modifica.
- DW-108-4: en la web el texto de la cuota no se edita y el valor solo en las «Cuota adicional» (o al «Actualizar» las no
  pagadas); la app permite editar el texto y el valor de cualquier cuota, pagada o no (RF-20, RF-24).
- DW-108-5: la fecha de una cuota nueva (agregada o generada) es la de hoy del **dispositivo**; la web usa la del servidor
  (como 104 DW-104-1).

## Requisitos no funcionales

- RNF-1: Sin conexión: todo se guarda en el dispositivo y se envía al volver (104 RF-32); lo leído no queda `dirty`.
- RNF-2: **Sin migración de la base local** (la cola de la 104 y los datos de la 105 ya tienen dónde guardarse). Sin
  dependencias nuevas.
- RNF-3: **Sin migraciones en la base de la web**: el registro de envíos de la 104 ya existe. Los cambios en la API se
  hacen en la copia A del Laravel de odontología (rama de la API), sin push ni producción (autorización del usuario,
  2026-12-12); antes de cualquier commit allí, el `.gitignore` de volcados ya está (106 T1).
- RNF-4: Web, Android e iOS.
- RNF-5: Repo público: sin datos reales ni tokens.

## Casos límite

- Historia médica con SI/NO sin elegir y casillas marcadas: queda como borrador con el aviso de RF-11, sin contar en el
  contador; «Descartar» vuelve a lo de la web (RF-11b).
- Sección de una fila sin cargar en una consulta listada: el formulario vacío directamente, con el aviso «Sin datos cargados
  en la web» (RF-17); abrir y tocar «Guardar» de la consulta sin cambiar nada no crea nada (RF-17b); marcar una casilla y
  desmarcarla antes del envío: no sale nada si al final no hay cambios (RF-15).
- Sección sin cargar en la vista sin consulta o con una historia sin bloque: solo lectura, sin formulario (RF-17c).
- Plan de pagos sin cuotas: sin cambios, ya ofrece «Agregar cuota» y «Generar cuotas» (RF-20); no hay «Cargar».
- Examen sin fila: marcar una sola casilla crea la fila con esa en «sí» y las demás en «no» (RF-17b).
- Cuota con valor -100 en la web a la que el médico solo le cambia la descripción: se envía solo la descripción; el valor no
  se valida ni se toca (RF-21b).
- «Generar cuotas» con 0 iniciales y 0 mensuales, con 121 mensuales o con valor 10,555: no se genera nada y se avisa
  (RF-22b).
- Cuota borrada desde la app: desaparece al confirmarse, sin marca (RF-28b); borrada en la web: queda con «Ya no figura en
  la web» (RF-28c); borrada en la web mientras la app tenía un cambio de ella: «Esa cuota ya no existe en la web» (RF-28).
- Marcar pagada una cuota: no cambia saldos ni Deudores (RF-29b).
- App publicada antes que la API: envíos «En espera» hasta que la API esté (RF-44).
- Historia médica de la web con «Si» (mayúscula): se ve sin opción elegida; al guardar hay que elegir y se envía `si`.
- Filas repetidas de un examen: se escribe la de menor id (RF-13).
- La misma sección editada en la web (o en otro dispositivo) después de la última lectura: el envío de la app la pisa
  entera (DW-108-1); la próxima lectura muestra lo que quedó.
- Historia médica borrada en la web antes de que llegue el envío: se crea de nuevo con lo enviado (RF-14).
- Medicación vaciada en la web y después la historia médica guardada desde la app (por ejemplo, marcando una casilla): la
  relectura ya dejó la medicación vacía en la app (RF-16b), así que el envío entero no la reescribe. Igual con la
  descripción o el extra de una cuota vaciados en la web.
- Medicación vaciada en la web mientras la app tiene un cambio pendiente de la historia médica: lo pendiente manda (RF-30)
  y, al enviarse, gana lo último (DW-108-1).
- Respuesta sin la clave de la medicación (o con la fila mal formada): no se vacía nada (102 RF-57).
- La misma cuota editada en la web y en la app: en cada campo queda lo último que llegó (RF-25); los campos que la app no
  tocó quedan como los dejó la web.
- La web vuelve a guardar el plan por posición después de cambios de la app: puede pisar cuotas (comportamiento de la web,
  fuera de alcance); la app muestra lo que haya en la próxima lectura.
- Generar con cuotas pagadas o no pagadas existentes: ninguna cambia; las nuevas se suman (RF-23). Si ya había «Cuota
  inicial 1», generar otra vez crea otra «Cuota inicial 1» (la numeración arranca en 1 en cada generación, como la web);
  el médico puede renombrarla o borrar la que sobre.
- Médico cuyo perfil no tiene la sección: no la ve ni la escribe; un envío viejo de esa sección se resuelve desde el
  contador.
- Escritura desde una consulta de ortodoncia en curso en la web: igual que una de odontología general (105 RF-23).
- API sin actualizar (pedido desconocido): «En espera: la web todavía no acepta cambios desde la app» (104 RF-35).

## Fuera de alcance

- Plan de tratamiento y Trabajo realizado (104/105, sin cambios).
- Cambiar las pantallas de la web o corregir su guardado por posición del plan de pagos.
- Crear consultas de ortodoncia desde la app.
- El «Trabajo realizado» con «Hito» de la web.
- Llevar la API a producción (aprobación aparte).

## Criterios de finalización

- Desde una consulta de cada tipo, el médico edita las tres secciones de una fila y el plan de pagos (agregar, generar,
  editar, pagar, borrar); lo enviado se ve igual en la web (comparado contra la copia local) con la consulta de referencia
  de RF-10, RF-12, RF-25 y RF-26.
- Sin señal se guarda y se envía al volver, una sola vez; una historia médica sin SI/NO no sale.
- Una sección de una fila sin cargar muestra el formulario vacío con el aviso, sin «Cargar»; abrirla y tocar «Guardar» sin
  cambios no crea la fila; el primer cambio la crea; en la vista sin consulta y sin bloque, solo lectura (RF-17 a RF-17c).
- Un cambio hecho en la web antes del envío queda pisado (DW-108-1); una cuota borrada en la web muestra RF-28.
- Tests en verde de reglas puras (validación de cuota y montos, SI/NO, generación de cuotas sin tocar pagadas, campos
  cambiados, qué se envía y cuándo, descripción en el contador), de la cola (claves, orden, confirmación) y de la API
  (Unit de la copia A + curl contra la copia local con base igual antes y después).
- Generar cuotas con un plan que ya tiene cuotas (pagadas y no pagadas) solo agrega las nuevas; las existentes quedan
  iguales en la web.
- Un texto vaciado en la web se vacía en la app al releer y no vuelve a la web al guardar desde la app (RF-16b); el test
  `un_valor_distinto_reemplaza_y_un_vacio_no_pisa_en_las_secciones_nuevas` se reemplaza por uno que fija «la web manda» en
  las filas completas y «un vacío no pisa» en errores, filas mal formadas, sin bloque y claves ausentes.

## Notas para el plan

- El plan **separa servidor y app** (estimado: más de 10 tareas entre los dos; decisión del usuario, 2026-12-12): un solo
  `plan.md` y un `tasks.md` con dos tandas, **tanda S** (servidor, copia A, máximo 10 tareas: pedidos de las secciones de
  una fila, pedidos del plan de pagos, documentación y pasada por curl) y **tanda A** (app, máximo 10 tareas: reglas puras,
  cola y repositorio, pantallas, E2E y cierre). La tanda S se cierra antes de empezar la A. Si una tanda no entra en 10, se
  pasa a 108a (servidor) y 108b (app).

## Dudas abiertas

Ninguna.

Historial de decisiones:

- 2026-12-12: borrador del planificador a pedido del usuario («ahora debemos agregar la escritura en esas»), tras probar
  la 105/106/107 contra producción; relevado el guardado de la web (filas pisadas, SI/NO obligatorio, plan de pagos por
  posición) y la API de la 104; 6 dudas abiertas.
- 2026-12-12 (usuario): (1) plan de pagos por cuota —agregar, generar, editar, pagar y borrar con confirmación, cada uno un
  envío—, una cuota pagada se edita a mano y al generar no se tocan las pagadas; (2) consulta de referencia como la web en
  las secciones de una fila y solo en la cuota creada o modificada; (3) generar con 2 decimales (DW-108-2); (4) en las
  secciones de una fila gana lo último (DW-108-1); (5) se autoriza ampliar la API (copia A, sin push ni producción, sin
  migración del servidor); (6) una sola spec, separando servidor y app si el plan pasa de 10 tareas.
- 2026-12-12 (planificador, por coherencia con «gana lo último»): no se manda ni compara versión en las secciones de una
  fila (RF-13); una fila borrada en la web se crea de nuevo (RF-14); en las cuotas se mandan solo los campos cambiados y
  «Pagado» es un cambio de la cuota que mueve su consulta de referencia (RF-25); una cuota borrada en la web responde «ya
  no existe» (RF-28, como 104 RF-41).
- 2026-12-12 (usuario, Q1): «Generar cuotas» solo agrega las nuevas y no toca ninguna existente, pagada o no; para quitar,
  se borra una por una (RF-23). El planificador fijó que la numeración arranca en 1 en cada generación, como la web (caso
  límite).
- 2026-12-12, QA del reviewer (CAMBIOS NECESARIOS): decisión del usuario al hallazgo 1 —sección de una fila sin cargar:
  «Sin datos cargados en la web» + «Cargar», lo no marcado queda en «no» (RF-17)—. Correcciones del planificador: borrador
  de la historia médica sin SI/NO (RF-11b); tres casos de cuota que la web ya no tiene (RF-28 a RF-28c, cita corregida a
  104 RF-41 tras su corrección); topes de texto (RF-21); valores viejos negativos sin tocar (RF-21b); validación de
  «Generar» con máximo 120 (RF-22b); plan de pagos no cambia saldos ni Deudores (RF-29b); orden de despliegue (RF-44);
  tabla de reemplazos (F); DW-108-4 y DW-108-5; separación servidor/app fijada en Notas para el plan.
- 2026-12-12 (usuario, cambio de requisitos durante la implementación, A4 hecha): «la web manda» en las cuatro secciones
  de ortodoncia (RF-16b; excepción a 105 RF-39 / 102 RF-57, fila en la tabla F); lo pendiente o rechazado sigue sin
  pisarse (RF-30). Tarea nueva A4b en `tasks.md` (sin renumerar).
- 2026-12-14 (usuario, cambio de requisitos con la 108 implementada y la API en producción, probando la web local): «no
  quiero que aparezca cargar, que directamente se muestren la sección a completar». RF-17 pasa a mostrar el formulario vacío
  directamente, sin «Cargar», con el aviso «Sin datos cargados en la web» arriba. El planificador fijó, por la constitución
  #3: la fila se crea solo con el primer cambio del médico (no al abrir ni con «Guardar» sin cambios; antes, «Guardar» sí la
  creaba), RF-17b; sin bloque y en la vista sin consulta, solo lectura sin formulario (RF-17c); la Historia médica sin SI/NO
  y su borrador, igual; el Plan de pagos no cambia. Tarea nueva A10 (sin renumerar).
- Número 108: libre en las ramas remotas (`main`, `hc_odontologia` y las demás de GitHub, revisadas el 2026-12-12) y en
  `specs/` de este árbol; las ramas solo locales de otras PCs no se pudieron revisar.
