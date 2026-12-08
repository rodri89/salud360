# Spec 102 — HC de odontología: lectura desde la web

Estado: aprobada (2026-11-20)

## Contexto y objetivo

La spec 101 armó en la app las cinco secciones de la HC de odontología (Alerta Médica, Radiografías, Odontograma, Plan de
Tratamiento y Trabajo Realizado), guardadas solo en el dispositivo. Los médicos siguen cargando todo en la web de
odontología (su Laravel y su base), que es la **dueña de los datos clínicos** (constitución #2).

Esta spec hace que la app **lea** de la web de odontología lo que la web tiene de cada paciente, con el mismo ingreso
único de turnosonlinebb que ya usan pediatría y la HC general. Para eso hace falta una **API nueva para Salud 360 en el
Laravel de odontología** (como la de pediatría y la de clínica), que esta spec describe por su comportamiento y que el
usuario pidió hacer nosotros (sobre la copia local, nunca sobre producción sin aprobación aparte). La HC de odontología
lleva **licencia** como pediatría (lo dejó escrito la 101): el control y el panel del administrador se activan acá.

Orden de entregas decidido por el usuario (2026-11-20): **102 lectura** (esta) → **103 Deudores** (sobre esta lectura) →
**spec de escritura** hacia la web (posterior). Mientras no haya escritura, **la HC de odontología queda en solo lectura
en la app** (RF-50).

**Referencia (decisión del usuario, 2026-11-20):** la copia local del Laravel de odontología **es igual a producción** y
es la referencia de esta spec, de la 103 y de la escritura. Lo que se vio en ella:
- El Trabajo Realizado de la consulta de odontología guarda por fila fecha, texto, debe, haber (con decimales) y **un
  saldo calculado al guardar**: saldo de la fila anterior + debe − haber. Debe = lo que se le cobra al paciente por el
  trabajo; haber = lo que paga. **Saldo positivo = el paciente debe** (la web lista como deudores a los de saldo > 0).
- La web ya permite **editar** filas del Plan (texto) y del Trabajo Realizado (todo), y al editar el Trabajo Realizado
  cambia la consulta de referencia de la fila a la consulta desde la que se editó.
- La web ya tiene una pantalla **Deudores** (último saldo cargado de cada paciente de la cartera > 0).
- Las radiografías pueden ser **imágenes (JPG, JPEG, PNG, hasta 10 MB) o archivos ZIP/RAR (hasta 50 MB)**.
- La base de odontología identifica al médico de turnos (número de médico de turnos en su usuario, entero, 0 si no
  tiene, sin control de repetidos) pero **no** guarda el paciente de turnosonlinebb: el paciente se vincula **solo por
  DNI** (decisión del usuario; sin migración en el servidor).
- La licencia vive en la tabla de licencias de la web (fecha de aviso, fecha de vencimiento, importe y activo, por
  usuario médico); al ingresar, la web toma **una** fila del médico, la da por vencida si la fecha de vencimiento ya pasó
  (hora de Argentina) o si está inactiva, y en ese caso la marca inactiva.

## Usuarios

- **Médico con la HC `odontologia` habilitada** en turnosonlinebb (con o sin agenda): lee su HC de odontología.
- **Administrador**: ve y renueva las licencias de odontología desde el panel de la app (RF-35 a RF-38). No ve
  historias clínicas.
- **Secretaria**: no ve historias clínicas ni recibe datos de esta API.

## Historias de usuario

- HU-1. Como odontólogo, quiero ver en la app la alerta, las radiografías, el odontograma, el plan y el trabajo realizado
  que cargué en la web, para atender desde el teléfono con la historia real del paciente.
- HU-2. Como odontólogo, quiero ver la lista de mis consultas de odontología del paciente que están en la web.
- HU-3. Como odontólogo, quiero ver la historia de odontología de un paciente aunque no tenga una consulta mía con él.
- HU-4. Como odontólogo, quiero que la app use mi licencia de odontología como la web.
- HU-5. Como odontólogo, quiero que lo que cargué solo en el dispositivo no se pierda cuando llegue lo de la web, aunque
  por ahora no se vea.
- HU-6. Como odontólogo sin señal, quiero seguir viendo lo último que se trajo.
- HU-7. Como administrador, quiero ver y renovar las licencias de odontología desde el panel, como las de pediatría.

## Definiciones

- **La web**: el Laravel de odontología y su base (la copia local = producción). Dueña de los datos clínicos y de la
  licencia de odontología.
- **La API**: las rutas nuevas para Salud 360 en ese Laravel. Aceptan el token de turnosonlinebb (no emiten tokens).
- **Médico vinculado**: el único usuario médico activo de la web cuyo número de médico de turnos coincide con el del
  token (el 0 no vincula a nadie).
- **Cartera**: los pacientes asignados al médico en la web (activos en la web y en la asignación).
- **Vínculo del paciente**: a qué ficha de la web corresponde un paciente de la app; se resuelve **solo por DNI** dentro
  de la cartera del médico y se guarda **solo en el dispositivo** (RF-20 a RF-29c).
- **Documento válido**: el de la spec 002 (solo dígitos, con puntos o espacios como separadores, entre 1000 y
  2147483647 y distinto de 99999).
- **Dato de la web**: lo traído de la web. **Dato del dispositivo**: lo cargado en la app con la 101 y nunca enviado.
- **Consulta de la web listada**: una consulta de odontología general de la web del médico que entra con el paciente,
  cerrada (en la web, `activo` = 1) o en curso (`activo` = 2).
- **Vista de solo lectura**: la pantalla que abre «Nueva consulta» mientras rija RF-50 (RF-54): muestra las cinco
  secciones de la web y no crea ni guarda ninguna consulta.
- **Saldo**: el de la 101 (RF-64): acumulado de debe − haber por fecha y orden de carga, desde 0. Positivo = el
  paciente debe (deudor); negativo = saldo a favor.
- **Respuesta completa y correcta**: una respuesta de la API sin error y con todos los datos pedidos.

## Requisitos funcionales

### A. La API de la web (comportamiento)

- RF-1: EL SISTEMA (la API) acepta el token de turnosonlinebb en cada pedido, lo valida contra turnosonlinebb y reconoce
  al médico por su número de médico de turnos; no pide la contraseña de la web.
- RF-2: SI el token no es válido o venció, ENTONCES la API responde «sesión vencida» sin datos.
- RF-3: SI turnosonlinebb no tiene la HC `odontologia` habilitada para ese médico, ENTONCES la API responde «historia
  clínica no habilitada» sin datos.
- RF-4: SI ningún usuario médico activo de la web tiene ese número de médico de turnos (un número 0 en la web no
  coincide con nadie), ENTONCES la API responde «médico no vinculado» sin datos.
- RF-4b: SI más de un usuario médico activo de la web tiene ese número de médico de turnos, ENTONCES la API responde
  «médico vinculado más de una vez» sin datos y no elige uno.
- RF-5: SI la licencia de odontología del médico está vencida, inactiva o no existe (regla de RF-30b), ENTONCES la API
  responde «licencia vencida», con la licencia en el cuerpo (o vacía si no tiene fila), igual que pediatría (spec 004).
- RF-6: EL SISTEMA (la API) responde los datos clínicos solo a médicos y solo sobre pacientes de su cartera; a una
  secretaria, a un administrador o por un paciente fuera de la cartera responde «no corresponde», sin datos. Las
  licencias (RF-35 a RF-38) las responde solo al administrador.
- RF-7: EL SISTEMA (la API) no crea, modifica ni borra datos clínicos, pacientes, asignaciones ni vínculos en la base de
  odontología, ni lo que la web usa para saber qué paciente y consulta mira el médico en su pantalla. Lo único que
  registra es: lo necesario para el acceso (sesiones), marcar inactiva una licencia vencida como hace la web al ingresar
  (RF-30b) y las licencias que guarda el administrador (RF-36).
- RF-8: EL SISTEMA (la API) informa en un pedido el estado de la licencia de odontología del médico (vigente con fecha
  de vencimiento y de aviso, vencida o sin fila), para la regla de la spec 004.
- RF-9: EL SISTEMA (la API) entrega en un pedido la cartera del médico con, por paciente: su id de la web, nombre,
  apellido, DNI, sexo, teléfono, fecha de nacimiento, mail, domicilio, localidad, obra social, número de afiliado y
  plan.
- RF-10: EL SISTEMA (la API) entrega en un solo pedido, para un paciente de la cartera, todo lo de las cinco secciones
  (alerta, odontograma con tiempo estimado y plan, plan de tratamiento, trabajo realizado y la lista de radiografías
  sin el contenido de los archivos) y las consultas de la web listadas (RF-41) con su fecha de creación y su estado.
- RF-11: EL SISTEMA (la API) entrega el contenido de una radiografía (imagen, ZIP o RAR) en un pedido aparte, solo si es
  de un paciente de la cartera.
- RF-12: EL SISTEMA (la API) entrega cada fila con su id de la web, sus fechas y su consulta de referencia, que puede
  venir vacía (la web la deja vacía si la consulta se borró); en el trabajo realizado, también debe, haber y el saldo
  que guardó la web, con sus decimales.
- RF-13: SI un médico supera el límite de pedidos de la API, ENTONCES la API responde «demasiados pedidos». El límite
  se cuenta por médico y alcanza para abrir la HC de un paciente con todas sus miniaturas; varios dispositivos detrás de
  una misma conexión (un consultorio) no se frenan entre sí.
- RF-13b: SI desde una misma IP llegan, en un minuto, más pedidos de los permitidos sin token o con un token que hay
  que validar contra turnosonlinebb (falso, desconocido o con la sesión vencida), ENTONCES la API responde «demasiados
  pedidos» **sin consultar a turnosonlinebb**. Un token ya validado no cuenta para este límite (varios dispositivos de un
  consultorio detrás de una misma conexión no se frenan; para ellos rige RF-13), y cerrar sesión también queda bajo él.
  (Decisión del usuario, 2026-11-21)
- RF-14: SI turnosonlinebb no responde al validar el token, ENTONCES la API responde que turnos no está disponible (sin
  datos), salvo un token que ya validó hace poco.

### B. Vínculo del médico y del paciente

- RF-20: EL SISTEMA reconoce al médico por el número de médico de turnos guardado en su usuario de la web; si falta o se
  repite, aplica RF-4 o RF-4b (corregirlo es tarea del administrador de la web, fuera de la app).
- RF-21: EL SISTEMA guarda en el dispositivo el vínculo de cada paciente con su ficha de odontología, sin dejarlo
  pendiente de envío y sin escribirlo en la web, y no lo vuelve a buscar mientras siga valiendo (RF-29c).
- RF-22: CUANDO un paciente de la app todavía no tiene vínculo con odontología, EL SISTEMA busca en la cartera del médico
  las fichas activas con el mismo DNI (comparado como número); SI hay exactamente una, ENTONCES lo vincula con ella.
- RF-23: SI el DNI del paciente no es válido, ENTONCES EL SISTEMA no busca y muestra «El documento «<documento>» no sirve
  para la historia clínica de odontología: corregilo en la ficha del paciente».
- RF-24: SI no hay ninguna ficha con ese DNI en la cartera, ENTONCES EL SISTEMA no vincula y muestra «No hay una ficha de
  odontología con el DNI <documento> en tu cartera de la web».
- RF-25: SI hay más de una ficha con ese DNI en la cartera, ENTONCES EL SISTEMA no vincula y muestra «Hay más de una
  ficha de odontología con el DNI <documento> en la web: avisale al administrador de la web»; no deja elegir una.
  [modificado por la 009. Texto vigente: «SI hay más de una ficha con ese DNI en la cartera, ENTONCES EL SISTEMA, si
  forman un grupo unible según la spec 009, vincula al paciente con todas y deja elegir cuál abrir (009 RF-15 a RF-18b);
  si no, no vincula y muestra «Hay más de una ficha de odontología con el DNI <documento> en la web: avisale al
  administrador de la web».»]
- RF-26: MIENTRAS el paciente no esté vinculado, EL SISTEMA no pide nada de odontología para él, muestra el motivo de
  RF-23 a RF-25 arriba de la HC y no muestra datos de odontología (lo del dispositivo queda oculto, RF-52).
- RF-27: CUANDO el médico abre su lista de pacientes, EL SISTEMA suma su cartera de odontología (como la de pediatría y
  la HC general): un paciente de la cartera cuyo DNI coincide con exactamente un paciente de la app se toma como ese
  paciente (y queda vinculado); si no coincide con ninguno, se agrega con un id propio de odontología, siempre el
  mismo; si coincide con más de uno, se agrega con su id propio y no se vincula con ninguno. [modificado por la 009.
  Texto vigente: «CUANDO el médico abre su lista de pacientes, EL SISTEMA suma su cartera de odontología: cada ficha se
  une con los registros del dispositivo según la spec 009 (RF-3 a RF-8); si no hay con quién unirla, se agrega con un id
  propio de odontología, siempre el mismo.»]
- RF-28: SI la cartera no se pudo traer, ENTONCES EL SISTEMA muestra arriba de la lista el motivo nombrando la HC (los de
  RF-60), y sigue mostrando los pacientes que ya estaban.
- RF-29: EL SISTEMA nunca reemplaza un dato de la ficha del paciente ya cargado en la app por uno vacío ni por otro
  distinto que llegue de la cartera de odontología; solo completa los vacíos (incluido el sexo).
- RF-29b: EL SISTEMA guarda los pacientes que agrega desde la cartera y los datos que completa **sin pendiente de envío**:
  nada de eso sale hacia turnosonlinebb ni hacia otro servidor.
- RF-29c: CUANDO una cartera completa y correcta ya no trae la ficha vinculada, o la trae con un DNI distinto del
  paciente de la app, EL SISTEMA descarta el vínculo guardado, deja de mostrar lo traído de esa ficha (sin borrarlo) y
  vuelve a buscar por DNI la próxima vez (RF-22); mientras tanto muestra «Este paciente ya no está vinculado con una
  ficha de tu cartera de odontología de la web». Una respuesta «no corresponde» al pedir el contenido de un paciente
  vinculado muestra el mismo motivo y no descarta el vínculo hasta que lo confirme la cartera.

### C. Licencia

- RF-30: EL SISTEMA trata a odontología como una HC con licencia más, con las reglas de la spec 004 (con su enmienda de
  la 005): se consulta al servidor de odontología al iniciar sesión, al restaurarla y al refrescar el perfil; con
  respuesta *vigente* entra; con *vencida* (con fecha) aplica la regla de combinación con las demás HC con licencia del
  médico; con *sin fila* entra y solo la HC de odontología queda sin poder usarse; sin respuesta concluyente, entra.
- RF-30b: EL SISTEMA (la API) decide la licencia como la web: SI el médico tiene **varias filas** de licencia, ENTONCES
  usa la misma que toma la web al ingresar (la primera cargada) e ignora las demás; esa fila está *vencida* si su fecha de
  vencimiento es anterior a hoy en hora de Argentina o si está inactiva, y en ese caso la marca inactiva; está *por
  vencer* si hoy está entre la fecha de aviso y la de vencimiento.
- RF-31: EL SISTEMA no guarda copia local de la licencia de odontología para decidir el ingreso (como clínica): sin
  respuesta concluyente, deja entrar.
- RF-32: MIENTRAS la licencia de odontología esté vencida o sin fila, EL SISTEMA no trae nada de odontología, muestra en
  la HC el texto de licencia vencida de odontología y sigue mostrando lo ya traído de la web (en solo lectura).
- RF-33: CUANDO la licencia esté por vencer, EL SISTEMA avisa la fecha de vencimiento de odontología como ya lo hace con
  las otras HC con licencia.
- RF-34: EL SISTEMA reemplaza el «no se bloquea por licencia» de la 101 (RF-9) por las reglas de esta sección.
- RF-35: CUANDO el administrador abre el panel de licencias, EL SISTEMA muestra también la licencia de odontología de cada
  médico con odontología habilitada, leída de la web en ese momento (como pediatría, spec 004 RF-17): fecha de aviso,
  fecha de vencimiento, importe y si está activa; SI el médico tiene varias filas en la web, ENTONCES muestra la de RF-30b
  y avisa «Tiene <n> licencias en la web; se usa la primera».
- RF-36: CUANDO el administrador guarda una licencia de odontología, EL SISTEMA guarda en la web la fecha de aviso, la
  fecha de vencimiento, el importe y si está activa, en la fila de RF-30b; SI el médico no tiene ninguna fila, ENTONCES
  crea una con esos datos (alta); nunca crea una segunda fila. Muestra lo que quedó en la web; SI no llega, ENTONCES avisa
  que no se guardó y no muestra el cambio como hecho.
- RF-37: SI un médico con odontología habilitada no está vinculado en la web (o está vinculado más de una vez), ENTONCES
  EL SISTEMA lo muestra en el panel sin licencia de odontología, con el motivo, y no deja cargarle la licencia desde la
  app.
- RF-38: EL SISTEMA (la API) acepta leer y guardar licencias solo del administrador de Salud 360.

### D. Lo que se ve

- RF-40: CUANDO el médico abre la HC de odontología de un paciente vinculado, EL SISTEMA trae de la web, en un solo
  pedido, las cinco secciones y las consultas de la web listadas.
- RF-41: EL SISTEMA lista solo las consultas de odontología general de la web del médico que entra con ese paciente,
  cerradas y en curso, de la más reciente a la más antigua por su fecha de creación, mostrada en hora de Argentina
  (dd/mm/aaaa); las que la web tiene en curso llevan la marca «En curso». Las de otros médicos, las de ortodoncia y las
  que existen solo en el dispositivo (RF-53) no se listan. (Decisión del usuario, 2026-11-20)
- RF-41b: CUANDO el médico abre una consulta de la web listada, EL SISTEMA muestra en la cabecera su fecha, la marca «De
  la web» (y «En curso» si corresponde) y el indicador «Solo lectura», y debajo las cinco secciones del paciente.
- RF-42: EL SISTEMA muestra la alerta, el odontograma (caras, cruces, tildes, casilleros, tiempo estimado y plan), el plan
  de tratamiento, el trabajo realizado y las radiografías de la web con las mismas pantallas, reglas de orden y formatos
  de la 101 (salvo RF-44b), desde cualquier consulta de la web listada o desde la vista de solo lectura (son del
  paciente, RF-6 de la 101).
- RF-43: EL SISTEMA entiende el odontograma de la web en su formato actual (caras con 0 blanco, 1 azul, 2 rojo; centro con
  color y cruz 0 sin cruz, 1 roja, 2 negra) y también en los formatos viejos que la web convirtió con sus migraciones
  (cara `true` = azul y `false` = blanco; cruz `'true'` = roja, `'negra'` = negra y cualquier otro valor = sin cruz); lo
  que no entiende lo muestra en blanco y sin cruz, sin inventar marcas.
- RF-44: EL SISTEMA calcula el saldo del trabajo realizado con la regla de la 101 (RF-64), tomando como orden de carga el
  orden de alta en la web, con los montos exactos que manda la web (con decimales y con signo), y muestra ese saldo; el
  saldo guardado por la web no se muestra (decisión del usuario).
- RF-44b: EL SISTEMA muestra debe, haber y saldos del trabajo realizado de la web **con dos decimales**, coma decimal y
  sin separador de miles (por ejemplo «1500,00», «-250,50»); los negativos llevan el signo menos y entran en el saldo
  como cualquier otro valor. Es distinto de la 101 (enteros) **solo para lo leído de la web**. (Decisión del usuario,
  2026-11-20)
- RF-45: EL SISTEMA muestra cada radiografía de imagen de la web con miniatura, título, descripción y fecha y hora de
  carga; trae la imagen recién cuando hay que mostrarla (miniatura o imagen completa) y la guarda en el dispositivo
  para no volver a pedirla.
- RF-46: EL SISTEMA muestra cada radiografía ZIP o RAR de la web sin miniatura, con un ícono de archivo, su nombre
  original, título, descripción y fecha y hora; CUANDO se la toca, la descarga (si no está en el dispositivo) y la abre
  con el visor del sistema; en la app web, abrirla es descargarla al equipo.
- RF-47: SI no se puede traer una imagen o un archivo, ENTONCES EL SISTEMA muestra en su lugar «No se pudo traer el
  archivo» con «Reintentar», sin quitarlo de la lista.
- RF-47b: SI no se puede guardar en el dispositivo una imagen o un archivo traído (sin espacio o límite de
  almacenamiento del navegador), ENTONCES EL SISTEMA igual lo muestra o lo abre esa vez si lo pudo traer, avisa «No hay
  espacio en el dispositivo para guardar el archivo» y lo vuelve a pedir la próxima vez.
- RF-47c: SI el dispositivo no tiene una app que abra el archivo (por ejemplo un RAR), ENTONCES EL SISTEMA avisa «No hay
  una aplicación para abrir este archivo en el dispositivo» y no lo da por fallido (queda guardado).

### E. Solo lectura, datos de la web y datos del dispositivo

- RF-50: EL SISTEMA muestra la HC de odontología **solo para leer**, en toda consulta y en la vista de solo lectura,
  desde esta entrega y hasta que exista la spec de escritura, haya o no señal y esté o no vinculado el paciente
  (decisión del usuario). Quedan suspendidos de la 101: la edición desde consultas anteriores (RF-6b), el autoguardado y
  sus avisos (RF-8, RF-8b, RF-8c), toda alta, edición, baja, marca o subida en las cinco secciones (alerta, odontograma,
  plan, trabajo realizado y radiografías, con sus diálogos y confirmaciones) y la creación de consultas (RF-70); no se
  muestran los botones, campos de carga ni gestos de esas acciones.
- RF-50b: EL SISTEMA muestra en la cabecera de toda pantalla de la HC de odontología el indicador «Solo lectura» (el
  candado de la app) en lugar de «Guardado», «En edición» o «Error al guardar», y debajo el aviso «La historia clínica de
  odontología se puede consultar; la carga se hace en la web por ahora».
- RF-51: EL SISTEMA conserva sin cambios lo que el médico cargó solo en el dispositivo con la 101 (alerta, odontograma,
  filas del plan y del trabajo realizado, radiografías con sus archivos y consultas): nunca lo borra, no lo reemplaza
  con lo de la web, no lo envía y no lo marca como enviado.
- RF-52: MIENTRAS rija RF-50, EL SISTEMA **oculta** todo lo cargado solo en el dispositivo con la 101 y muestra solo lo
  traído de la web: las secciones, las listas, el saldo y las radiografías se arman únicamente con datos de la web.
  Ocultar no borra nada (RF-51); la spec de escritura decide qué se hace con eso. (Decisión del usuario, 2026-11-20)
- RF-53: MIENTRAS rija RF-50, EL SISTEMA oculta también las consultas de odontología que existen solo en el dispositivo
  (abiertas, cerradas o anuladas): no se listan, no se ofrecen para continuar y no se pueden abrir; siguen guardadas
  sin cambios.
- RF-54: MIENTRAS rija RF-50, EL SISTEMA ofrece en la HC de odontología el botón «Nueva consulta», que abre la vista de
  solo lectura: en la cabecera, «Historia clínica de odontología», la fecha de hoy y el indicador «Solo lectura» (sin
  marca «De la web» ni «En curso»); debajo, las cinco secciones de la web del paciente. La vista no crea ninguna
  consulta, ni en el dispositivo ni en la web; al salir no queda nada guardado, no aparece en la lista de consultas y
  no se ofrece para continuar. No ofrece «Guardar y cerrar consulta» ni «Anular consulta». (Decisión del usuario,
  2026-11-20; reemplaza el «se oculta Nueva consulta» de la pasada anterior)
- RF-54b: SI el paciente no está vinculado o la lectura no se pudo hacer, ENTONCES la vista de solo lectura muestra el
  motivo (RF-26, RF-60) y las secciones con lo ya traído de la web, o vacías si nunca se trajo nada.
- RF-55: EL SISTEMA da a cada dato traído un identificador propio de odontología que no coincide con los del
  dispositivo ni con los de otra HC, y traer lo mismo dos veces no lo duplica.
- RF-56: EL SISTEMA guarda lo traído de la web sin pendiente de envío.
- RF-57: EL SISTEMA nunca reemplaza ni borra un dato traído por un valor vacío, ni por uno de una respuesta con error,
  incompleta o dudosa.
- RF-58: SI algo ya traído deja de figurar en una respuesta completa y correcta (una fila, una radiografía, una consulta,
  la alerta o el odontograma), ENTONCES EL SISTEMA lo conserva, lo sigue mostrando y lo marca «Ya no figura en la web»;
  la marca se quita sola si vuelve a llegar.
- RF-59: CUANDO una respuesta completa y correcta trae un valor distinto para un dato ya traído, EL SISTEMA muestra el de
  la web (el dueño del dato).

### F. Conexión, errores y pedidos

- RF-60: MIENTRAS no haya conexión o falle la lectura, EL SISTEMA sigue mostrando lo ya traído de la web (lo del
  dispositivo sigue oculto, RF-52) y dice, nombrando la HC, el motivo: sin conexión, sesión vencida, no habilitada,
  médico no vinculado, médico vinculado más de una vez, licencia vencida, paciente no vinculado (RF-23 a RF-25),
  paciente que ya no está en la cartera (RF-29c), demasiados pedidos, turnos no disponible u otro con el mensaje de la
  web. Un error nunca se muestra igual que «sin datos».
- RF-61: EL SISTEMA trae datos de la web al abrir la HC del paciente, al abrir una consulta de la web o la vista de solo
  lectura, y cuando el médico toca «Actualizar»; no los refresca solo en otro momento, y no repite el pedido del mismo
  paciente antes de un minuto salvo «Actualizar».
- RF-62: EL SISTEMA trae todo el contenido de un paciente en un solo pedido y pide cada imagen o archivo por separado,
  solo cuando hay que mostrarlo o abrirlo y no está en el dispositivo.
- RF-63: SI la web responde «demasiados pedidos», ENTONCES EL SISTEMA no reintenta solo y lo avisa.
- RF-64: EL SISTEMA no envía a la web ningún dato clínico de odontología en esta entrega, ni lo deja programado: ni al
  abrir, ni al salir, ni al volver la conexión, ni al cerrar sesión (RNF-2 de la 101 sigue valiendo).

### G. Lo que no cambia

- RF-70: EL SISTEMA no cambia el comportamiento de pediatría, de la HC general ni de otra HC por esta entrega, salvo que
  la regla de licencia y el panel de licencias cuenten una HC más.
- RF-71: EL SISTEMA (la API) no cambia nada de lo que la web hace hoy en el navegador.

## Requisitos no funcionales

- RNF-1: Funciona en web, Android e iOS; lo traído se ve sin conexión.
- RNF-2: Abrir la HC de un paciente con señal normal no hace esperar al médico por las imágenes: las secciones se ven
  apenas llega el contenido, y las miniaturas aparecen a medida que llegan.
- RNF-3: Ningún dato real, token, mail ni contraseña en el repositorio, en los tests ni en las pruebas documentadas; los
  datos de prueba son inventados.
- RNF-4: Todo se prueba contra la copia local (MAMP) de la web de odontología y de turnos. **Producción** (subir la API,
  el cambio de turnos, publicar la app) requiere aprobación aparte del usuario.
- RNF-5: Cambios en el esquema de la base local de la app: solo si el plan demuestra que hacen falta, y con aprobación
  del usuario.
- RNF-6: Textos en español, con el estilo de la app.

## Dependencias fuera de este repo

- **Laravel de odontología** (copia local primero; producción con aprobación aparte): las rutas y el controlador de la
  API Salud 360 (RF-1 a RF-14) y los pedidos de licencias del administrador (RF-35 a RF-38). Sin migraciones en su base.
- **Laravel de turnos** (`TurnosOnlineBB`, copia local primero; producción con aprobación aparte): agregar `odontologia`
  al catálogo de historias clínicas que ofrece la pantalla del administrador (hoy en la copia local no está y se
  habilitó a mano), para que se pueda habilitar a un médico desde ahí.

## Casos límite

- Paciente vinculado sin nada en la web: las secciones se ven vacías, sin aviso de error, aunque el dispositivo tenga
  datos de la 101 (quedan ocultos, RF-52).
- Paciente con consultas de otro médico en la web y ninguna del médico que entra: la lista queda vacía; con «Nueva
  consulta» (vista de solo lectura, RF-54) se ven las cinco secciones del paciente, que son del paciente y no de la
  consulta.
- Consulta de la web en curso (`activo` 2): se lista con «En curso» y se abre en solo lectura (RF-41, RF-41b).
- Fecha de una consulta creada cerca de la medianoche: se muestra la fecha de Argentina (RF-41).
- Paciente fuera de la cartera: «No hay una ficha de odontología con el DNI … en tu cartera de la web» (RF-24).
- Dos fichas en la cartera con el mismo DNI: no se vincula y se avisa (RF-25). [modificado por la 009]
- DNI con puntos o espacios: se comparan solo los dígitos; «12.345.678» y «12345678» son el mismo.
- DNI 99999 o inválido: RF-23.
- Paciente de la cartera con el mismo DNI que dos pacientes de la app: se agrega aparte, sin vincular (RF-27).
- Paciente vinculado al que la web le cambia el DNI o lo saca de la cartera: deja de verse lo traído y se avisa
  (RF-29c); si después vuelve a la cartera con el mismo DNI, se vuelve a vincular.
- Médico con número de turnos 0 en la web, o con el mismo número en dos usuarios: «médico no vinculado» o «médico
  vinculado más de una vez» (RF-4, RF-4b).
- Médico con dos filas de licencia en la web: manda la primera; el panel lo avisa (RF-30b, RF-35).
- Odontograma de la web en formato viejo o con piezas desconocidas: se muestra lo que se entiende; lo demás en blanco
  (RF-43).
- Trabajo realizado de la web con montos con decimales o negativos: se muestran con dos decimales y signo, y entran en
  el saldo (RF-44, RF-44b).
- Trabajo realizado de la web cargado con fechas fuera de orden: el saldo que muestra la app (RF-44) puede no coincidir
  con el que guardó la web en cada fila, ni con el de la pantalla Deudores de la web.
- Fila, radiografía o consulta con consulta de referencia vacía en la web: se muestra igual (RF-12).
- Radiografía cuyo archivo ya no está en el servidor: «No se pudo traer el archivo» (RF-47).
- ZIP o RAR de 50 MB sin señal: no se descarga; se avisa el motivo al tocarlo.
- Dispositivo o navegador sin espacio al traer una imagen o un ZIP/RAR: se ve o se abre esa vez y se avisa (RF-47b).
- RAR en un teléfono sin app para abrirlo: RF-47c. En la app web, el ZIP o RAR se descarga al equipo (RF-46).
- Varias pestañas o dispositivos del mismo consultorio abriendo historias a la vez: no se frenan entre sí por compartir
  conexión (RF-13).
- Licencia vencida de odontología y vigente de pediatría: entra a la app y solo odontología queda frenada.
- Médico con datos solo en el dispositivo (101) cuyo paciente se vincula: dejan de verse, pero no se borran (RF-51 a
  RF-53); siguen guardados para la spec de escritura.
- Alerta u odontograma cargados solo en el dispositivo y no en la web: no se ven; la sección se muestra como la trae la
  web (vacía, si la web no tiene).
- Paciente que solo tiene consultas de odontología del dispositivo: la lista de consultas queda vacía; «Nueva consulta»
  abre la vista de solo lectura (RF-53, RF-54).
- Salir de la vista de solo lectura: no queda ninguna consulta nueva ni «en curso» (RF-54).
- Después de actualizar a esta versión, lo del dispositivo queda oculto también para pacientes no vinculados o sin
  señal (RF-50, RF-52).
- Sin conexión desde el primer uso: no se ve ningún dato de odontología, solo el motivo.
- Consulta del dispositivo abierta (en curso) de la 101: queda oculta, sin cerrarse ni anularse (RF-53).

## Fuera de alcance

- **Escritura** hacia la web (crear, editar o borrar desde la app): spec de escritura, posterior. Incluye volver a
  habilitar la carga en la app (lo suspendido en RF-50), los pendientes que la 101 dejó para esa spec (cabeceras de
  consulta del dispositivo marcadas pendientes de envío) y qué se hace con lo cargado solo en el dispositivo.
- **Deudores**: spec 103, sobre esta lectura. Esta spec deja lo que necesita:
  - deudor = paciente con **saldo POSITIVO** (verificado en la web: saldo = acumulado de debe − haber; la web lista como
    deudores a los de saldo > 0), calculado con la regla de RF-44 sobre los montos exactos de la web (con decimales), no
    con el saldo guardado por la web;
  - la cartera con nombre, DNI y teléfono (RF-9);
  - el trabajo realizado de cada paciente con sus fechas (para la fecha del último trabajo);
  - las consultas de la web listadas (RF-41), para abrir la última (y la vista de solo lectura, RF-54, si no tiene).
  La 103 agrega el pedido de la API con la lista de deudores de toda la cartera.
- Las consultas de ortodoncia de la web y sus secciones (historia médica, exámenes, plan de pagos).
- Crear o modificar fichas de pacientes en la web; guardar el vínculo del paciente en la web.
- Corregir en la web los números de médico de turnos repetidos o en 0, o las licencias repetidas.
- Producción (RNF-4).

## Criterios de finalización

- Con la copia local de la web y de turnos: un médico vinculado ve en la app, en solo lectura, las cinco secciones y sus
  consultas (cerradas y en curso) de un paciente de prueba cargadas desde la web, con los montos y saldos con dos
  decimales (RF-44, RF-44b) y las radiografías (imágenes y ZIP).
- «Nueva consulta» abre la vista de solo lectura y al salir no queda ninguna consulta guardada.
- Lo cargado solo en el dispositivo con la 101 (incluidas sus consultas) no se ve y sigue guardado sin cambios
  (comprobado con un test sobre la base del dispositivo).
- DNI inválido, sin ficha, dos fichas, paciente que sale de la cartera, sesión vencida, HC no habilitada, médico no
  vinculado, médico vinculado dos veces, licencia vencida, sin fila de licencia, demasiados pedidos y sin conexión se
  ven con su motivo.
- El administrador ve y renueva una licencia de odontología desde el panel y queda guardada en la web, sin crear filas
  de más.
- La API no escribe nada clínico ni de pacientes (comprobado con conteos de la base antes y después).
- Ningún paciente agregado o completado desde la cartera queda pendiente de envío.
- `odontologia` se puede habilitar desde la pantalla del administrador del turnos local.
- Tests en verde (app y servidor); pruebas de punta a punta solo contra las copias locales.

## Dudas abiertas

Ninguna.

## Historial de decisiones

- 2026-11-20 (usuario, primera pasada): copia local = producción; ZIP/RAR con ícono y visor del sistema; vínculo solo por
  DNI, sin migración ni escritura en la web; todo en solo lectura hasta la escritura; saldo recalculado por la app;
  panel de licencias con odontología; solo las consultas del médico que entra; `odontologia` al catálogo de turnos;
  Deudores = saldo positivo.
- 2026-11-20 (usuario, segunda pasada): lo cargado solo en el dispositivo con la 101 se **oculta** sin borrarlo mientras
  rija la solo lectura (RF-52); por coherencia, también las consultas de odontología del dispositivo (RF-53).
- 2026-11-20 (revisión QA del reviewer, con observaciones; decisiones del usuario):
  - B1: «Nueva consulta» se muestra y abre una vista de solo lectura que no se guarda (RF-54, RF-54b); reemplaza el
    «se oculta Nueva consulta».
  - B2: se listan las consultas de odontología general del médico, cerradas y en curso («En curso»), por fecha de
    creación en hora de Argentina (RF-41, RF-41b).
  - B3: montos y saldos de la web con dos decimales y signo (RF-44, RF-44b).
  - Hallazgos menores, resueltos con el criterio del planificador por decisión del usuario: lo suspendido de la 101 y la
    cabecera (RF-50, RF-50b); formatos del odontograma según las migraciones de la web (RF-43); número de turnos en 0 o
    repetido (RF-4, RF-4b, RF-20); varias filas de licencia, campos y alta (RF-30b, RF-35 a RF-38); paciente que sale de
    la cartera o cambia de DNI (RF-29c); límite de pedidos por médico (RF-13); pacientes de la cartera sin pendiente de
    envío (RF-29b); sin espacio y sin app para abrir (RF-47b, RF-47c, RF-46); RF-60 reescrito; sexo de la ficha (RF-9,
    RF-29); consulta de referencia vacía (RF-12); los números (límite por minuto, caché, conexiones del hosting, cuenta
    exacta de pedidos) pasan al plan. La 101 ya no dice «103 = escritura» en ningún lado (verificado).
- 2026-11-21 (usuario, por la observación 2 del reviewer de la 102): se agrega un límite por IP para los pedidos sin token
  o con un token que hay que validar contra turnos (RF-13b), así los tokens falsos no quedan sin límite ni cargan a
  turnos; el número (30 por minuto, configurable) va al plan.
