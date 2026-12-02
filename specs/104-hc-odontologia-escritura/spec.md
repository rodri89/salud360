# Spec 104 — HC de odontología: escritura hacia la web

Estado: aprobada (2026-11-22); cambio de requisitos del 2026-11-30 (ficha del paciente nuevo, sección B2) aprobado el
2026-11-30.

> Numeración: la 103 queda reservada para **Deudores** (pendiente). Depende de la 101 (pantallas) y de la 102 (lectura).
> La API Salud 360 de odontología de la 102 **está en producción** en `https://odontologia.hclinicadigital.com`: el
> usuario la subió y respondió `401 sin_token` a un pedido sin token (2026-11-22).

## Contexto y objetivo

Hoy la HC de odontología en la app **lee** de la web (102) y está **toda en solo lectura**; lo cargado en el dispositivo
con la 101 quedó oculto sin borrarse. El pedido original del usuario cierra con «…y por ultimo hacemos la escritura
(tambien debemos agregar rutas a las apis y el controller de salud360 en el server de odontologia, asi como lo hicimos
en pediatria y clinica)», y hoy: «comenza con la spec de escritura».

Objetivo: que el médico pueda **cargar desde la app** lo mismo que carga en la web en las cinco secciones (alerta,
radiografías, odontograma, plan de tratamiento y trabajo realizado) y que quede **en la base de la web** (el dueño del
dato), con el mismo resultado que si lo hubiera hecho en la web, funcionando sin señal y sin duplicar nada.

**Qué escribe hoy la web (B = producción, `MedicoController`)**, que es la referencia de comportamiento:

| Sección (tabla) | Alta | Cambio | Baja |
|---|---|---|---|
| Alerta (`alerta_medica`, una por paciente) | crea si no hay: `alerta` (`si`/`no`, obligatoria), `alerta_descripcion`, `consulta_id` | reescribe los tres campos; **`consulta_id` pasa a la consulta desde la que se guarda** | no hay |
| Odontograma (`odontogramas`, uno por paciente) | crea con `cuadrados`, `circulos` (JSON completos), `tiempo_estimado`, `plan_tratamiento` (vacíos como texto vacío) y `consulta_id` | **reemplaza todo** el odontograma; `consulta_id` no cambia | no hay |
| Plan de tratamiento (`plan_tratamiento`) | `trabajo_realizar`, `fecha` = hoy del servidor, `completado` = no, `consulta_id` | por separado: `completado`, `fecha` o `trabajo_realizar` | **borrado físico** |
| Trabajo realizado (`plan_tratamiento_pagos`) | `fecha`, `trabajo_realizado`, `debe`, `haber` (con decimales; vacío = 0), `consulta_id` y `saldo` = saldo de la **última fila cargada** + debe − haber | **los cuatro campos juntos**; `consulta_id` pasa a la consulta desde la que se edita; recalcula `saldo` de esa fila y de las siguientes | **borrado físico** y recalcula los siguientes |
| Radiografías (`radiografias`) | archivo JPG/JPEG/PNG (≤ 10 MB) o ZIP/RAR (≤ 50 MB) guardado en `public/radiografias`, `ruta_imagen`, `nombre_original`, `titulo`, `descripcion`, `consulta_id` | no hay | **borrado físico** de la fila y del archivo |
| Consultas (`consultas`) | «nueva consulta»: retoma una del médico y el paciente con `activo` = 2 si existe (la web nunca crea ninguna así), si no crea `tipo_consulta` = 5, `activo` = 1, `es_foto` = 0, edad 0; y escribe `medico_infos` | no hay cierre ni anulación | no hay |
| Deudores (pantalla) | lista los pacientes cuyo saldo de la **última fila cargada** (mayor id) es > 0 | — | — |

**Decisiones previas que esta spec respeta:** el dueño del dato es la web; la 102 sigue valiendo para la lectura; lo
cargado con la 101 nunca se borra sin preguntar; el envío nunca sale del autoguardado; nada con dueño remoto queda
pendiente para el motor de sincronización general; la API de odontología vive en la copia A (rama `salud360-api`) y no
puede depender del código web que le falta a A; producción con aprobación aparte.

## Usuarios

- **Médico con la HC `odontologia` habilitada, vinculado y con licencia vigente**: escribe sobre pacientes de su cartera.
- **Secretaria y administrador**: no escriben historia clínica.

## Historias de usuario

- HU-1. Como odontólogo, quiero cargar desde la app la alerta, el odontograma, el plan, el trabajo realizado y las
  radiografías y verlos después en la web.
- HU-2. Como odontólogo sin señal, quiero cargar igual y que se envíe solo cuando vuelva, sin duplicados.
- HU-3. Como odontólogo, quiero saber qué falta enviar y por qué algo no se envió.
- HU-4. Como odontólogo, quiero que los saldos del trabajo realizado den lo mismo en la app, en la web y en Deudores.

## Definiciones

- **Sección habilitada para escribir**: desde el 2026-12-01, **todas** las secciones de odontología, siempre (RF-3); no
  hay secciones apagadas. Donde esta spec dice «las secciones habilitadas» se lee «todas las secciones», y los casos
  «sin secciones habilitadas» o «ninguna sección habilitada» ya no ocurren.
- **Envío**: lo que la app manda a la web por un cambio del médico (alta, cambio o baja de una fila, guardar la alerta o
  el odontograma, subir o borrar una radiografía, crear una consulta), con una **clave propia del dispositivo** que lo
  identifica para no aplicarlo dos veces.
- **Pendiente**: un envío todavía no confirmado por la web («Falta enviar», «Enviando» o «En espera»). **Rechazado**: la
  web lo contestó con un error que no se arregla reintentando. **En conflicto**: la web lo rechazó porque el dato cambió
  allá después de la última lectura (RF-40).
- **Descartado**: un envío que el médico decidió no mandar; lo del dispositivo se conserva oculto (como lo de la 101) y
  nunca se envía.
- **Saldo**: el de la 101 (RF-64): acumulado de debe − haber por fecha y orden de carga (en la web, el id), desde 0.

## Requisitos funcionales

### A. Qué se escribe y desde dónde

- RF-1: EL SISTEMA permite, en cada sección habilitada, las mismas acciones de la 101 y la web: alerta (SI/NO y
  descripción), odontograma (caras, cruces, tildes, casilleros, tiempo estimado y plan), plan de tratamiento (agregar,
  cambiar fecha, marcar completado, editar texto, eliminar), trabajo realizado (agregar, editar los cuatro campos,
  eliminar) y radiografías (subir y eliminar).
- RF-2: EL SISTEMA guarda cada cambio primero en el dispositivo y lo **envía a la web** como envío; la pantalla muestra
  el cambio enseguida con su estado (RF-30).
- RF-3: EL SISTEMA (la web y la app) escribe **siempre en todas las secciones de odontología**, como pediatría, sin
  ninguna habilitación por sección ni en el servidor (variable de entorno) ni en la app (lista en el código): no hace falta
  tocar el `.env`, limpiar la caché ni publicar la app para encender una sección. Una sección que se agregue en el futuro
  escribe en cuanto existen su pedido en la API y su pantalla. (Decisión del usuario, 2026-12-01; reemplaza la habilitación
  por sección del 2026-11-22)
- RF-3b: EL SISTEMA (la API) informa en el perfil del médico las **cinco secciones siempre** como secciones que escriben,
  para que una app que todavía lea ese dato vea todo habilitado; la app de esta spec no depende de él.
- RF-4: EL SISTEMA escribe solo sobre pacientes de la cartera del médico, vinculados (102, RF-20 a RF-29c); un paciente no
  vinculado sigue sin datos de odontología y sin escritura, **salvo la creación de su ficha con «Nueva consulta»
  (RF-70 a RF-79)**. (Cambio del 2026-11-30)
- RF-5: MIENTRAS la licencia de odontología esté vencida o sin fila, EL SISTEMA no envía nada: lo cargado queda pendiente
  con el motivo «En espera: licencia de odontología vencida» y la web rechaza cualquier escritura con «licencia vencida».

### B. Consultas

- RF-10: CUANDO el médico toca «Nueva consulta» con al menos una sección habilitada, EL SISTEMA **crea siempre una consulta
  nueva** de odontología general (tipo 5) en la web, como la web (que en la práctica nunca deja una en curso para retomar),
  y la abre en la app editable en las secciones habilitadas. Sin señal, la consulta se crea en el dispositivo y se crea en
  la web al volver la conexión, una sola vez. (Decisión del usuario, 2026-11-22)
- RF-10b: EL SISTEMA crea una sola consulta por toque: mientras se está creando, «Nueva consulta» no se puede volver a
  tocar, y un reintento del mismo pedido no crea otra (RF-33).
- RF-10c: SI dos dispositivos del médico crean una consulta sin señal, ENTONCES al volver la conexión quedan dos consultas
  en la web, como pasaría en la web (aceptado).
- RF-11: EL SISTEMA no cierra ni anula consultas de odontología, ni en la web (la web no lo hace) ni en la app: la
  consulta de odontología no ofrece «Guardar y cerrar consulta», «Anular consulta» ni «continuar la consulta en curso».
  (Decisión del usuario, 2026-11-22)
- RF-12: (Sin efecto desde el 2026-12-01: siempre hay secciones que escriben, RF-3; «Nueva consulta» ya no abre la vista
  de solo lectura de la 102.)
- RF-13: EL SISTEMA no crea en la web, ni ahora ni después, las consultas de odontología que se crearon solo en el
  dispositivo antes de esta entrega (las cabeceras pendientes que dejó la 101); siguen ocultas (102, RF-53).
- RF-14: EL SISTEMA lista la consulta creada desde la app junto con las demás consultas de la web del médico (102, RF-41),
  con su fecha; mientras su alta no esté confirmada, con «Falta enviar». No queda ninguna consulta «en curso» de
  odontología en el dispositivo: cada consulta es de la web o está esperando su alta.
- RF-15: EL SISTEMA permite escribir en las secciones habilitadas desde cualquier consulta de la web listada del médico
  (las secciones son del paciente); esa consulta es la consulta de referencia del cambio.
- RF-16: MIENTRAS la consulta de referencia de un cambio no exista todavía en la web, EL SISTEMA no envía ese cambio y lo
  muestra «En espera: falta crear la consulta en la web»; SI el alta de esa consulta es rechazada o el médico la descarta,
  ENTONCES los cambios que dependían de ella quedan «No se pudo enviar: la consulta no se creó en la web», con
  «Reintentar» (vuelve a intentar el alta) y «Descartar» (RF-34).

### B2. Paciente sin ficha en la web: se crea con la primera consulta (cambio del 2026-11-30)

Un paciente creado en la app (o en turnos) no tiene ficha en la web de odontología: la 102 lo deja sin vínculo («No hay
una ficha de odontología con el DNI … en tu cartera de la web») y, sin ficha, no hay consultas ni secciones que escribir.
La web, al dar de alta un paciente, busca primero una ficha activa con ese DNI y, si no hay, la crea; en los dos casos la
asigna al médico.

- RF-70: CUANDO el médico toca «Nueva consulta» en un paciente sin vínculo porque no hay ficha con ese DNI en su cartera
  (102, RF-24), con al menos una sección habilitada, EL SISTEMA crea **la ficha en la web, asignada al médico, y después
  la consulta** (RF-10), **sin pedir confirmación**: el toque en «Nueva consulta» alcanza. (Decisión del usuario,
  2026-11-30) La ficha se crea **solo**
  desde «Nueva consulta»: sin ficha no hay consultas de la web desde las que escribir una sección (RF-15).
- RF-71: EL SISTEMA crea la ficha con los datos que el paciente tiene en la app al momento de enviarla: DNI (como número),
  nombre y apellido, y si los tiene, fecha de nacimiento, sexo, teléfono, mail, domicilio, localidad, obra social, número
  de afiliado y plan; con el formato de la web (mayúsculas donde la web las pone; lo que falta, vacío como en la web), activa,
  y la asigna al médico en su cartera. No escribe `medico_infos`, ni consultas (la consulta es otro envío), ni nada de las
  secciones.
- RF-72: SI el DNI del paciente no es válido (la regla de la 102, RF-23), ENTONCES EL SISTEMA no ofrece crear la ficha:
  muestra el aviso de la 102, RF-23, y «Nueva consulta» no crea nada; la web rechaza igual una ficha con ese DNI.
- RF-73: SI en la web hay exactamente una ficha activa con ese DNI que **no** está en la cartera del médico (por ejemplo, de
  otro odontólogo), ENTONCES EL SISTEMA **la asigna al médico, como la web**, y la usa; no crea otra. (Decisión del
  usuario, 2026-11-30)
- RF-73b: CUANDO asigna una ficha que ya existía (RF-73), EL SISTEMA **completa solo sus campos vacíos** con los datos del
  paciente en la app (nombre, apellido, fecha de nacimiento, sexo, teléfono, mail, domicilio, localidad, obra social,
  número de afiliado y plan), con el formato de RF-71, y **nunca pisa lo ya cargado** ni cambia el DNI. Cuenta como vacío:
  `NULL`, un texto vacío o de solo espacios, una fecha `1000-01-01` o `0000-00-00` (con cualquier hora) y, en los campos
  numéricos, `0`. Un dato que la app tampoco tiene no se toca. Es parte del mismo pedido de ficha: se hace en la misma
  transacción que la asignación y, repetido con la misma clave, no vuelve a escribir (RF-76). (Decisión del usuario,
  2026-11-30; DW-104-3)
- RF-74: SI en la web hay más de una ficha activa con ese DNI, ENTONCES EL SISTEMA no crea ni asigna ninguna y muestra «No
  se pudo enviar: hay más de una ficha de odontología con el DNI <documento> en la web: avisale al administrador de la web»
  (DW-104-2).
- RF-75: SI cuando llega el pedido la ficha ya está en la cartera del médico (creada mientras tanto en la web o desde otro
  dispositivo), ENTONCES EL SISTEMA usa esa, no crea otra y **completa solo sus campos vacíos** con la misma regla de
  RF-73b (nunca pisa lo cargado, el DNI, `activo` ni la foto); si no hay nada vacío que la app pueda llenar, no escribe.
  (Decisión del usuario, 2026-12-01)
- RF-75b: CUANDO el médico toca «Nueva consulta» por primera vez en un paciente **ya vinculado** y la consulta se crea
  desde la app, EL SISTEMA agrega antes de la consulta, en la cola del paciente, un envío para completar la ficha (el mismo
  pedido de ficha, RF-75), **una sola vez por paciente y dispositivo** e idempotente por clave (RF-76); una vez confirmado
  o descartado, no vuelve a mandarlo. La consulta y sus cambios **no esperan** a ese envío: si se rechaza, queda «No se
  pudo enviar: <mensaje>» con «Reintentar» y «Descartar» sin frenar lo demás. Un paciente cuya ficha se creó o se asignó
  con RF-70 a RF-73b ya cuenta como completado. Abrir la HC, leer o escribir una sección no lo dispara. (Decisión del
  usuario, 2026-12-01)
- RF-76: EL SISTEMA crea la ficha **una sola vez** aunque el pedido se repita (clave de envío, RF-33); un doble toque en
  «Nueva consulta» crea una ficha y una consulta (RF-10b); dos dispositivos sin señal dejan **una** ficha (el segundo la
  encuentra, RF-75) y dos consultas (RF-10c).
- RF-77: SI no hay conexión, ENTONCES la creación de la ficha queda como **el primer envío del paciente**, antes que la
  consulta y sus cambios; la consulta y lo cargado en ella muestran «En espera: falta crear la ficha en la web»; SI la ficha
  es rechazada (RF-72, RF-74) o el médico la descarta, ENTONCES la consulta y sus cambios quedan «No se pudo enviar: la ficha
  no se creó en la web», con «Reintentar» (vuelve a intentar la ficha) y «Descartar» (RF-34). La falta de licencia, de
  sección habilitada, de sesión o de vínculo del médico la deja en espera (RF-35).
- RF-78: CUANDO la web confirma la ficha, EL SISTEMA guarda el vínculo del paciente con ella (102, RF-21), deja de mostrar el
  aviso de «sin ficha», envía la consulta y lo cargado, y desde ahí el paciente es uno vinculado más: lee de la web y
  escribe en las secciones habilitadas. La próxima cartera trae la ficha como ese mismo paciente (102, RF-27), sin
  duplicarlo.
- RF-79: MIENTRAS la ficha no esté confirmada, la consulta nueva es editable en las secciones habilitadas (lo cargado
  espera, RF-77) y la HC muestra la consulta en la lista con su estado de envío (RF-14), sin ningún aviso sobre la ficha
  (RF-79b). Con más de una ficha en la cartera (102, RF-25) o sin secciones habilitadas (RF-12), todo sigue como en la 102,
  salvo RF-79b. (Ajustado el 2026-12-01)
- RF-79b: EL SISTEMA **nunca muestra** el motivo «sin ficha» (102, RF-24: «No hay una ficha de odontología con el DNI
  <documento> en tu cartera de la web»), ni arriba de la HC ni en la lista de pacientes ni en ningún otro lugar, con o sin
  secciones habilitadas: un paciente sin ficha se ve como una HC de odontología **vacía**, con el mismo texto de lista vacía
  que un paciente vinculado sin consultas («Todavía no hay consultas de odontología en la web»), sin aviso de error; si hay
  alguna sección habilitada, «Nueva consulta» crea la ficha (RF-70) y si no, abre la vista de la 102 (RF-12). Los demás
  motivos siguen igual: DNI inválido (102, RF-23), varias fichas (102, RF-25), ya no vinculado (102, RF-29c), sin
  conexión, licencia y los de la lectura (102, RF-60). (Decisión del usuario, 2026-12-01)

### C. Cómo se escribe cada sección (resultado igual al de la web)

- RF-20: CUANDO se guarda la alerta, EL SISTEMA deja en la web `alerta` (`si`/`no`) y la descripción, y la consulta de
  referencia pasa a la consulta desde la que se guardó (como la web); una alerta «sin elegir» no se envía (101, RF-13).
- RF-21: CUANDO se guarda el odontograma, EL SISTEMA envía el **odontograma completo** del paciente en el formato actual de
  la web (caras 0/1/2, centro con color y cruz 0/1/2, casilleros con letras y tilde) más tiempo estimado y plan; la web lo
  reemplaza entero y conserva la consulta de referencia con la que se creó.
- RF-22: CUANDO se agrega un trabajo al plan, EL SISTEMA lo crea en la web con la fecha que muestra la app (hoy del
  dispositivo; DW-104-1), sin completar y con la consulta de referencia; los cambios de fecha, completado y texto se envían
  cada uno por separado y solo cambian ese campo (101, RF-78).
- RF-23: CUANDO se agrega, edita o elimina un trabajo realizado, EL SISTEMA (la API) guarda la fila y **recalcula y guarda
  el `saldo` de todas las filas del paciente** con la regla de saldo (fecha e id, desde 0), y la app muestra el mismo
  saldo. La web del navegador y su pantalla Deudores pasan a usar la misma regla (RF-63). (Decisión del usuario,
  2026-11-22)
- RF-24: EL SISTEMA acepta en debe y haber montos **mayores o iguales a 0 con hasta 2 decimales** (hasta 8 dígitos
  enteros), sin negativos. (Decisión del usuario, 2026-11-22)
- RF-24b: CUANDO se edita un trabajo realizado, EL SISTEMA envía **los cuatro campos juntos** (fecha, texto, debe y haber),
  como la web y el diálogo de la 101; SI el médico no tocó un monto que en la web tiene más de 2 decimales o es negativo,
  ENTONCES envía ese monto **exacto como vino de la web** (aunque el diálogo lo muestre con 2 decimales) y no lo rechaza por
  RF-24; si lo tocó, vale RF-24.
- RF-25: CUANDO se edita un trabajo realizado, la consulta de referencia de la fila **pasa a la consulta desde la que se
  edita**, como en la web. (Decisión del usuario, 2026-11-22)
- RF-26: CUANDO se sube una radiografía, EL SISTEMA (la app antes de guardar y la web al recibirla) aplica las reglas de la
  web de producción, en este orden y con estos textos: título de hasta 255 caracteres y descripción de hasta 1000
  («Error de validación: <motivo>»); sin archivo, «Debe seleccionar un archivo»; extensión distinta de jpg, jpeg, png, zip
  o rar, «El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: <extensión>»; más de 10 MB una imagen o de
  50 MB un ZIP/RAR, «El archivo no puede ser mayor a <10MB|50MB>. Tamaño actual: <MB como la web>MB»; imagen que no es
  imagen, «El archivo no es una imagen válida»; ZIP/RAR que no lo es, «El archivo ZIP o RAR no es válido». Cuando el aviso
  lo da la web, se muestra su texto completo (con el tipo que detectó). El selector de la app suma ZIP/RAR. (Decisión del
  usuario, 2026-11-22; reemplaza los textos de la 101, RF-22)
- RF-27: CUANDO se elimina una fila del plan, del trabajo realizado o una radiografía (con la confirmación de la 101), EL
  SISTEMA la elimina en la web **como la web**: borrado físico de la fila y, en las radiografías, del archivo. (Decisión
  del usuario, 2026-11-22)

### D. Envío, señal y reintentos

- RF-30: EL SISTEMA muestra en cada fila, en la alerta, en el odontograma y en cada radiografía su estado de envío: «Falta
  enviar», «Enviando», «En espera: <motivo>», «No se pudo enviar: <motivo>» o «La web tiene cambios más nuevos», y nada
  cuando ya está en la web; la cabecera de cualquier consulta de odontología del paciente muestra cuántos envíos faltan
  de **toda la HC del paciente** (las secciones son del paciente).
- RF-31: EL SISTEMA nunca envía desde el autoguardado: junta los cambios y manda unos 4 segundos después del último, como
  pediatría, y en el orden en que se hicieron por paciente (por ejemplo, la consulta antes que sus cambios y la fila antes
  que su edición).
- RF-32: SI no hay conexión, ENTONCES EL SISTEMA guarda todo en el dispositivo como pendiente y lo envía solo cuando vuelve
  la conexión, al abrir la app o al tocar «Reintentar».
- RF-33: EL SISTEMA aplica cada envío **una sola vez** en la web aunque se repita (reintento, doble toque, pérdida de la
  respuesta): la web guarda la clave de cada envío aplicado en una **tabla nueva de registro de envíos** de la base de
  odontología y, ante la misma clave, devuelve el mismo resultado sin volver a aplicarlo. (Decisión del usuario,
  2026-11-22)
- RF-34: SI la web rechaza un envío (datos inválidos, fila que ya no existe, paciente fuera de la cartera), ENTONCES EL
  SISTEMA lo conserva en el dispositivo, lo marca «No se pudo enviar: <mensaje de la web>» y ofrece «Reintentar» y
  «Descartar» (descartar lo deja descartado y vuelve a mostrar lo de la web, sin borrar nada de la web).
- RF-35: SI la falla es transitoria o de permiso que puede cambiar (sin conexión, turnos caído, demasiados pedidos, error
  del servidor, **la web todavía no acepta cambios desde la app** —un pedido de escritura que el servidor no conoce, por
  ejemplo la API sin actualizar—, licencia vencida, sesión vencida, médico no vinculado o HC no habilitada),
  ENTONCES EL SISTEMA no lo da por rechazado: lo deja «En espera: <motivo>» y lo vuelve a intentar solo cuando corresponde
  (con esperas crecientes las transitorias; las de permiso, al volver a abrir la HC o iniciar sesión).
- RF-36: CUANDO un envío se confirma, EL SISTEMA reemplaza lo del dispositivo por lo que devolvió la web (ids de la web,
  saldos, ruta de la radiografía) y no deja nada pendiente para el motor de sincronización general.
- RF-37: EL SISTEMA no muestra nunca como «en la web» algo que la web no confirmó.
- RF-38: MIENTRAS un dato (una fila, la alerta, el odontograma o una radiografía) tenga un envío pendiente, rechazado o en
  conflicto, EL SISTEMA muestra la versión del dispositivo de ese dato y **la lectura de la web no la reemplaza** (lo demás
  sí se actualiza con la web); deja de valer cuando el envío se confirma o el médico lo descarta o elige «Ver lo de la
  web» (RF-40). (Decisión del usuario, 2026-11-22)

### E. Conflictos con lo que otro cambió en la web

- RF-40: SI el odontograma o la alerta cambiaron en la web después de la última lectura de la app (por la web, por otro
  médico o por otro dispositivo del mismo médico), ENTONCES la web **rechaza** el envío con «La web tiene cambios más
  nuevos» y EL SISTEMA ofrece:
  - «Ver lo de la web»: trae lo de la web y lo muestra; el envío de ese dato queda **descartado** (lo del dispositivo se
    conserva oculto y no se envía);
  - «Enviar igual»: reenvía pisando la web.
  Hasta que elija, rige RF-38. (Decisión del usuario, 2026-11-22)
- RF-41: SI se edita o elimina una fila que en la web ya no existe, ENTONCES EL SISTEMA muestra «Ese trabajo ya no existe en
  la web», no la recrea y la quita al actualizar (como la 101, RF-77).
- RF-42: En el plan, cada cambio pisa solo su campo (RF-22). En el trabajo realizado, la edición manda la fila entera
  (RF-24b) y queda lo último que llegó a la web.

### F. Lo de la 101 y la solo lectura

- RF-50: EL SISTEMA sigue ocultando, sin borrarlo ni enviarlo, todo lo cargado solo en el dispositivo con la 101 (102,
  RF-52), también con las secciones habilitadas; nunca se envía solo. (Decisión del usuario, 2026-11-22)
- RF-51: EL SISTEMA vuelve a habilitar en las secciones habilitadas lo que la 102 suspendió (102, RF-50): carga, edición,
  bajas, subidas y autoguardado, con los avisos de la 101; la cabecera deja de decir «Solo lectura» cuando la consulta
  tiene alguna sección habilitada.
- RF-52: EL SISTEMA sigue mostrando debe, haber y saldos con dos decimales (102, RF-44b), también en lo cargado desde la
  app.

### G. Lo que no cambia y la web

- RF-60: EL SISTEMA (la API) nunca escribe `medico_infos` ni cambia lo que el médico tiene abierto en la web; en
  particular, el alta de consultas de la API **no** reproduce lo que `crearNuevaConsulta` de la web escribe en
  `medico_infos`.
- RF-61: EL SISTEMA (la API) no depende del código web que le falta a la copia A: implementa la escritura en archivos
  propios de la API, sobre el esquema real de la base, con el comportamiento de producción (B).
- RF-62: EL SISTEMA no cambia pediatría, la HC general ni otra HC.
- RF-63: CUANDO el médico agrega, edita o elimina un trabajo realizado **en la web del navegador**, o abre su pantalla
  Deudores, la web usa la misma regla de saldo que la API: recalcula y guarda el saldo de todas las filas del paciente por
  fecha e id, y Deudores toma el saldo de la última fila por fecha e id. (Decisión del usuario, 2026-11-22; cambio en la
  web de producción, ver dependencias)

### H. Lo que esta spec reemplaza de la 101 y la 102

Desde el 2026-12-01 todas las secciones escriben siempre (RF-3), así que estos RF valen así en todas:

| RF anterior | Decía | Pasa a ser |
|---|---|---|
| 101 RF-7 y RNF-2; 102 RF-64 | Lo cargado queda en el dispositivo y no se envía a ningún servidor | Se guarda en el dispositivo **y se envía a la web** (RF-2, RF-30 a RF-38) |
| 101 RF-61 (y DW-9) | Debe y haber: enteros ≥ 0 de hasta 8 dígitos | ≥ 0 con hasta 2 decimales, sin negativos; un monto viejo no tocado se envía exacto (RF-24, RF-24b) |
| 101 RF-69e (y DW-13) | Al editar un trabajo realizado, la consulta de referencia no cambia | Pasa a la consulta desde la que se edita, como la web (RF-25) |
| 101 RF-20 y RF-22 | Radiografías: solo JPG, JPEG o PNG hasta 10 MB, con sus textos | También ZIP/RAR hasta 50 MB, con los textos y el orden de la web (RF-26) |
| 101 RF-27, RF-57, RF-68 | Eliminar quita la fila del dispositivo | Además la borra físicamente en la web (RF-27) |
| 101 RF-70 y RF-71 | «Nueva consulta» crea una consulta en el dispositivo, que se continúa, se cierra y se anula como en las demás HC | Crea siempre una consulta nueva en la web; no se continúa, no se cierra ni se anula (RF-10 a RF-16) |
| 102 RF-50 y RF-50b | Toda la HC de odontología en solo lectura, con «Solo lectura» en la cabecera | Las secciones habilitadas vuelven a cargar y editar (RF-51) |
| 102 RF-54 y RF-54b | «Nueva consulta» abre una vista de solo lectura que no crea consulta | Con alguna sección habilitada, crea la consulta en la web (RF-10); sin ninguna, sigue la vista (RF-12) |
| 102 RF-7 | La API no escribe nada clínico | La API escribe las cinco secciones y las consultas con las reglas de esta spec |
| 102 RF-59 | Un valor distinto de la web reemplaza lo del dispositivo | No mientras haya un envío pendiente, rechazado o en conflicto de ese dato (RF-38) |
| 102 RF-71 | La API no cambia nada de lo que la web hace en el navegador | **La web del navegador cambia** su regla de saldo y su pantalla Deudores (RF-63) |
| 104 RF-3 del 2026-11-22 (decisión 6) | Habilitación por sección en el servidor y en la app, encendidas de a una | Sin habilitación: todas las secciones escriben siempre; el perfil informa las cinco (RF-3, RF-3b); RF-12 sin efecto; «sección no habilitada» ya no existe |
| 102 RF-24 y RF-26 | Sin ficha con ese DNI en la cartera: no se vincula, no se pide nada y no hay escritura | Con alguna sección habilitada, «Nueva consulta» crea (o asigna) la ficha en la web y vincula (RF-70 a RF-79) |
| 102 RF-24 y RF-26 (el aviso), **con o sin secciones habilitadas** | Se muestra «No hay una ficha de odontología con el DNI <documento> en tu cartera de la web» arriba de la HC | No se muestra nunca: HC vacía como un paciente sin consultas (RF-79b); los demás motivos de RF-23, RF-25, RF-29c y RF-60 siguen |
| 102 RF-29b | Nada de los pacientes sale hacia otro servidor | La ficha de un paciente sin ficha se envía a la web de odontología con «Nueva consulta» (RF-71); hacia turnos sigue sin salir nada |
| 102, plan (decisión «sin migraciones en el servidor») | El servidor de odontología no tiene tablas nuevas | **Revocada para la 104**: tabla nueva de registro de envíos (RF-33), migración local primero y producción con aprobación aparte |

DW-2 de la 101 (saldos por fecha y orden de carga) deja de ser una diferencia con la web: la API (RF-23) y la web del
navegador (RF-63) guardan los saldos con esa misma regla.

### Diferencias deliberadas con la web (104)

- DW-104-1 (RF-22): en la web, el alta de un trabajo del plan toma la fecha de hoy **del servidor**; desde la app se guarda
  la fecha **que vio el médico** (hoy del dispositivo), también si se envía más tarde sin señal.
- DW-104-2 (RF-74): con más de una ficha activa con el mismo DNI, la web usa la primera que encuentra; la app no crea ni
  asigna ninguna y avisa (vincular la equivocada cruzaría dos historias clínicas). Con una sola ficha, la API asigna sin
  duplicar la asignación (la web puede repetir la fila de asignación si estaba desactivada).
- DW-104-3 (RF-73b, RF-75, RF-75b): al asignar una ficha existente, la web no la cambia; la API completa sus campos vacíos
  con los datos de la app, sin pisar nada cargado (como pediatría), también si la ficha ya estaba en la cartera.

## Requisitos no funcionales

- RNF-1: Web, Android e iOS; todo funciona sin conexión y se reconcilia después.
- RNF-2: Ningún envío desde el autoguardado; pocos pedidos a un hosting con pocas conexiones (agrupados por paciente).
- RNF-3: Sin datos reales ni tokens en el repo; pruebas contra la copia local; los datos de prueba se limpian por id con
  conteos antes y después.
- RNF-4: Producción (subir la API de escritura, el cambio de la web y publicar la app) con aprobación aparte.
- RNF-5: El servidor de odontología suma **una tabla nueva de registro de envíos** (aprobada por el usuario el 2026-11-22;
  primero en la copia local, producción con aprobación aparte). Cualquier otro cambio de esquema, del servidor o de la base
  local de la app, se pregunta antes.
- RNF-6 (riesgo para el plan): el envío diferido de la app (el de pediatría) toma lo pendiente de las especialidades con
  backend; con la escritura de odontología, **no puede empujar las cabeceras de consulta pendientes que dejó la 101**
  (RF-13) ni lo oculto de la 101 (RF-50). El plan define cómo y lo cubre con un test.
- RNF-7: Los detalles de implementación (esperas crecientes, el tope de subida del hosting) los fija el plan.
- RNF-8: Agregar una sección o una opción nueva no exige tocar el `.env` del servidor, limpiar su caché de configuración ni
  publicar la app para encenderla (RF-3). (2026-12-01)

## Dependencias fuera de este repo

- **Laravel de odontología, API** (copia A, rama `salud360-api`, local primero; producción con aprobación aparte): pedidos
  de escritura de la API Salud 360 para las cinco secciones y la creación de consultas, con las reglas de la sección C, la
  clave de envío (RF-33), el rechazo por cambios más nuevos (RF-40), el perfil con las cinco secciones (RF-3b), la licencia
  (RF-5) y el recálculo de saldos (RF-23); reglas puras con su test; documentación en `md/API_SALUD360_ODONTOLOGIA.md`;
  prueba por HTTP contra la copia local con limpieza; la **tabla nueva de registro de envíos** (migración aprobada); y la
  medición de los límites de subida del hosting (tamaño máximo de archivo y de pedido) para que entren 50 MB.
  **Cambio del 2026-11-30:** un pedido nuevo para crear (o asignar) la ficha del paciente con su clave de envío (RF-70 a
  RF-77), que escribe solo `pacientes` (alta, o los campos vacíos de una ficha que asigna, RF-73b) y la asignación al
  médico (`medico_pacientes`), nunca `medico_infos`; sin tablas ni columnas nuevas.
- **Laravel de odontología, web del navegador** (cambio nuevo, decisión del usuario 2026-11-22): en el código de
  producción (B), `guardarPlanTratamientoPago`, `actualizarPlanTratamientoPago` y `eliminarPlanTratamientoPago` recalculan
  y guardan el saldo de todas las filas del paciente por fecha e id, y `listarDeudores` toma el saldo de la última fila por
  fecha e id (RF-63); con su prueba. **Se hace sobre el código de B**, porque la copia A no tiene `actualizarPlanTratamientoPago`
  ni `listarDeudores`; antes de desplegar hay que **sincronizar A con B** (pendiente ya anotado en la 102). Aprobación
  aparte.

## Casos límite

- Dos dispositivos del mismo médico cargan la misma fila del plan sin señal: cada uno manda su envío con su clave; no se
  duplican los suyos; en cada campo queda lo último que llegó (RF-42).
- Dos dispositivos del mismo médico cambian el odontograma sin señal: el segundo en llegar recibe «La web tiene cambios
  más nuevos» y el médico elige (RF-40).
- Respuesta perdida después de que la web guardó: el reintento con la misma clave no duplica (RF-33).
- Doble toque en «Nueva consulta»: una sola consulta (RF-10b).
- Cambios cargados en una consulta creada sin señal: esperan a que la consulta exista en la web (RF-16).
- Agregar un trabajo realizado con fecha anterior: la API recalcula todos los saldos y la app y la web muestran los mismos
  (RF-23, RF-63).
- Fila de la web con haber negativo o con 3 decimales: al editar solo el texto, se envía el monto exacto (RF-24b).
- Lectura de la web mientras hay un envío pendiente de esa fila: se sigue viendo lo del dispositivo (RF-38).
- Sesión de turnos vencida sin señal: los envíos quedan «En espera: iniciá sesión de nuevo» y salen después del próximo
  ingreso (RF-35).
- Médico que pierde el vínculo o la HC con envíos pendientes: quedan «En espera: <motivo>» sin perderse (RF-35).
- Licencia que vence con envíos pendientes: quedan «En espera» hasta que se renueve (RF-5).
- App nueva publicada contra un servidor que todavía no tiene la escritura (pedido desconocido): los envíos quedan «En
  espera: la web todavía no acepta cambios desde la app» y salen cuando el servidor se actualiza; nunca se toman como «ya
  no existe en la web» (RF-35, RF-41).
- Paciente que sale de la cartera con envíos pendientes: «No se pudo enviar: el paciente ya no está en tu cartera» (RF-34).
- Radiografía de 50 MB sin señal: queda pendiente si entra en el almacenamiento del dispositivo; si no, el aviso de la 101
  (RF-23b) y no se agrega. Si el servidor no acepta un archivo de ese tamaño, «No se pudo enviar: el servidor no acepta
  archivos de ese tamaño».
- La web borró la fila que la app quería editar: RF-41.
- Paciente creado en la app sin señal, con «Nueva consulta» y cambios cargados: al volver la señal sale primero la ficha,
  después la consulta y después los cambios (RF-77).
- El DNI del paciente se corrige en la app antes de que salga la ficha: se manda el DNI corregido (RF-71); si se corrige
  después, rige la 102, RF-29c.
- La secretaria crea la ficha en la web mientras la de la app espera: la web ya la tiene en la cartera y no se duplica
  (RF-75).
- Paciente con una ficha de otro odontólogo, con teléfono vacío y fecha de nacimiento `1000-01-01`: se asigna al médico y
  se completan esos dos con los de la app; el resto de la ficha queda igual (RF-73, RF-73b).
- Ficha existente con `cantidad_hermanos` 0: la app no tiene ese dato y no se toca (RF-73b).
- Paciente ya vinculado con el teléfono vacío en la web: con su primera «Nueva consulta» desde la app sale primero el
  completado (solo el teléfono) y después la consulta; las siguientes consultas no lo repiten (RF-75b).
- Paciente ya vinculado con la ficha completa: el envío de completado sale una vez y la web no escribe nada (RF-75).
- Paciente con DNI de prueba de turnos (99999) o inválido: no se ofrece crear (RF-72).
- Paciente cuya ficha salió de la cartera (102, RF-29c): «Nueva consulta» la vuelve a asignar como en RF-73 y RF-73b.

## Fuera de alcance

- Deudores en la app (spec 103).
- Las secciones de ortodoncia y la consulta con foto.
- Enviar a la web lo cargado solo en el dispositivo con la 101 (sigue oculto; si hace falta, una spec chica después para
  revisarlo y enviarlo o descartarlo uno por uno).
- Producción (RNF-4).

## Criterios de finalización

- Con la copia local: desde la app se crea una consulta y se cargan, editan y eliminan datos de las cinco secciones; todo
  aparece igual en la web (B como referencia de comportamiento) y en la base, sin duplicados ni filas de más.
- Sin señal: lo cargado queda pendiente y se envía al volver, una sola vez, y lo pendiente no se pisa con la lectura.
- Los saldos de la web, la app y Deudores de la web coinciden después de cada cambio, hecho desde la app o desde la web.
- Ningún envío sale del autoguardado; las cabeceras de la 101 no se envían; `medico_infos` no cambia (conteos y
  `CHECKSUM TABLE`).
- Un paciente creado en la app, sin ficha en la web, queda con ficha en la cartera del médico y su primera consulta con
  «Nueva consulta», con y sin señal, sin fichas duplicadas y sin tocar `medico_infos`.
- Tests en verde (app y servidor).

> Recordatorio para el implementer: borrar el archivo vacío `specs/104-hc-odontologia-escritura/_tail_unused.txt`, que el
> planificador dejó por error.

## Dudas abiertas

Ninguna (Q1 a Q3 del cambio del 2026-11-30 resueltas por el usuario; ver historial).

## Historial de decisiones

- 2026-11-22 (usuario, aceptó todas las recomendaciones de la primera pasada): (1) eliminar = borrado físico como la web,
  con la confirmación de la 101 (RF-27); (2) montos ≥ 0 con hasta 2 decimales, sin negativos y sin tocar los que ya están
  en la web (RF-24, RF-24b); (3) la API recalcula y guarda el saldo de todas las filas del paciente por fecha e id en cada
  alta, edición y baja, y Deudores usa la misma regla (RF-23); (4) «Nueva consulta» crea en la web como la web y la app no
  cierra ni anula (RF-10, RF-11); (5) al editar un trabajo realizado la consulta de referencia cambia como la web
  (RF-25); (6) habilitación por sección, en orden alerta, plan, trabajo realizado, odontograma y radiografías (RF-3);
  (7) se suben ZIP/RAR de hasta 50 MB como la web (RF-26); (8) tabla nueva de registro de envíos en la base de odontología
  (RF-33, RNF-5): **revoca para la 104 la decisión «sin migraciones en el servidor» de la 102**; (9) en alerta y odontograma
  la web rechaza si cambió desde la última lectura y el médico elige (RF-40); (10) lo de la 101 sigue oculto y nunca se
  envía solo (RF-50).
- 2026-11-22 (revisión QA del reviewer, con observaciones; decisiones del usuario):
  - B1: mientras haya un envío pendiente, rechazado o en conflicto, se ve lo del dispositivo y la lectura no lo reemplaza;
    «Ver lo de la web» descarta ese envío (RF-38, RF-40).
  - B2: **también cambia la web de producción**: alta, edición, baja del trabajo realizado y Deudores usan la regla por
    fecha e id (RF-63); se hace sobre B y hay que sincronizar A con B antes de desplegar; contradice la 102 RF-71 (tabla
    H).
  - Menor 3: «Nueva consulta» siempre crea una nueva, como la web; doble toque = una; dos dispositivos sin señal = dos;
    no hay consulta «en curso» local (RF-10 a RF-14).
  - Menores 4 a 15, con la sugerencia del reviewer: escrituras que esperan el alta de su consulta (RF-16); fecha del plan
    como DW-104-1; trabajo realizado con los cuatro campos y monto viejo exacto, RF-42 corregido (RF-24b); «sección no
    habilitada» en espera (RF-35); «Ver lo de la web» y conflicto entre dispositivos (RF-40); casos de sesión, vínculo,
    tamaño y límites de subida; textos y orden de radiografías de B (RF-26); riesgo de las cabeceras de la 101 (RNF-6);
    `medico_infos` explícito (RF-60); API de la 102 en producción confirmada; ~4 s y detalles al plan (RF-31, RNF-7);
    pendientes de toda la HC del paciente (RF-30).
- 2026-11-30 (cambio de requisitos; usuario): probando contra producción, un paciente nuevo creado en la app quedaba en
  solo lectura y sin «Nueva consulta» (además de que la 104 todavía no está en producción: las rutas de escritura dan 404).
  Decisión: **cuando el paciente no tiene ficha en la web de odontología, la app la crea en la web con «Nueva consulta»**,
  con los datos de la app, asignada al médico, como pediatría (sección B2, RF-70 a RF-79; RF-4 ajustado; tabla H; DW-104-2).
  Dudas Q1 a Q3 abiertas. Total: 52 RF.
- 2026-11-30 (usuario, aprobó el cambio): Q1 una ficha con ese DNI de otro odontólogo **se asigna** al médico (RF-73);
  Q2 **sin confirmación**: la ficha se crea al tocar «Nueva consulta» (RF-70); Q3 al asignar una ficha existente se
  **completan solo los campos vacíos** con los datos de la app, sin pisar lo cargado, en la misma transacción e
  idempotente por clave (RF-73b nuevo, DW-104-3); RF-75 no cambia una ficha que ya estaba en la cartera. Total: 53 RF.
- 2026-12-01 (usuario): **RF-75 cambia**: una ficha que ya está en la cartera también se completa solo en sus campos
  vacíos (regla de RF-73b). Para el paciente ya vinculado (que nunca llamaba al pedido de ficha), RF-75b nuevo con la
  recomendación del planificador: una vez por paciente y dispositivo, con la primera «Nueva consulta» desde la app, como
  envío previo a la consulta que no la frena, idempotente por clave y sin escribir si no hay nada vacío. Total: 54 RF.
- 2026-12-01 (usuario: «no muestres el label No hay una ficha de odontologia con el DNI en tu cartera de la web»): el
  aviso de la 102, RF-24, no se muestra nunca, con o sin secciones habilitadas (RF-79b nuevo; tabla H). Criterio del
  planificador: en su lugar nada, la HC vacía como la de un paciente sin consultas; RF-79 deja de mostrar «La ficha de
  odontología se crea en la web al enviar la primera consulta» (también es un aviso sobre la ficha); los demás motivos
  siguen. (El pedido citaba la 102 RF-23; el aviso es el de RF-24, RF-23 es el del DNI inválido y sigue.) Total: 55 RF.
- 2026-12-01 (usuario: «no quiero ir encendiendo asi, porque si el dia de mañana agrego opciones tengo que tocar el env y
  hacer un clear cache, que se pueda de una»): **se revierte la decisión 6 del 2026-11-22**: sin habilitación por
  sección; todas las secciones escriben siempre, como pediatría (RF-3 reescrito, RF-3b nuevo, RF-12 sin efecto, RNF-8;
  definición, RF-35, RNF-7, casos límite, dependencias y tabla H ajustados). Criterio del planificador: el perfil informa
  siempre las cinco secciones; un pedido de escritura que el servidor no conoce (API sin actualizar) queda en espera y no
  se toma como fila borrada. Total: 56 RF (RF-12 queda sin efecto pero numerado).
