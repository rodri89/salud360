# Spec 103 — HC de odontología: Deudores

Estado: aprobada (2026-12-05)

> Numeración: la 103 estaba reservada para Deudores desde la 101. Depende de la 102 (lectura, vínculo y cartera) y de la
> 104 (escritura, en producción): usa la misma regla de saldo (104, RF-23 y RF-63) y abre las consultas como la 104.

## Contexto y objetivo

Pedido original del usuario al empezar odontología: «las secciones que debemos replicar son Alerta Medica, Radiografias,
Odontograma, Plan de tratamiento, Trabajo Realizado, y en el menu Deudores». Después: «deudores es basicamente un listado
de los pacientes que tienen deudas, asique arma algo para mostrar eso, que sea un listado de los pacientes que tienen
deudas pendientes, y al hacer tap en ese item que me abra una consulta de ese paciente». Hoy: «para la historia clinica
de odontologia podes armar la pantalla de deudores».

Objetivo: que el odontólogo vea en la app, en un solo lugar, qué pacientes de su cartera le deben, cuánto y desde cuándo,
con los datos de la web (el dueño del dato), y que desde ahí llegue a la última consulta del paciente.

**Qué hace hoy la web (B = producción, `MedicoController::listarDeudores` y `medico/deudores.blade.php`)**, la referencia:

- La ve solo un médico (`usuario_tipo` 2); a otro usuario le devuelve la lista vacía.
- Lista los pacientes **de la cartera del médico** (asignación activa en `medico_pacientes`) y **activos**, cuyo saldo de
  la **última fila** del trabajo realizado es **mayor que 0**. El saldo es el del paciente con **todas** sus filas (no
  separa por médico). En producción la «última fila» es la de mayor id y el saldo es el guardado en la fila; con la 104
  (RF-63, rama `saldos-por-fecha`) pasa a ser la última por fecha e id con el saldo recalculado.
- Muestra número de orden, apellido, nombre, DNI, teléfono, saldo **redondeado a entero** y un botón; ordena por
  apellido; tiene el buscador, la paginación y el orden por columna de la tabla; sin deudores: «No hay pacientes con saldo
  pendiente.»; con error: «Error al cargar el listado.».
- El botón selecciona al paciente y lleva a las opciones de nueva consulta.

## Usuarios

- **Médico con la HC `odontologia` habilitada y vinculado con la web de odontología** (102, RF-20): ve sus deudores.
- **Secretaria y administrador**: no ven Deudores (como en la web).

## Historias de usuario

- HU-1. Como odontólogo, quiero ver qué pacientes me deben y cuánto, de mayor a menor, con el total adeudado.
- HU-2. Como odontólogo, quiero buscar un deudor por nombre o DNI y llamarlo (veo su teléfono).
- HU-3. Como odontólogo, quiero tocar un deudor y llegar a su última consulta para cargar el pago.
- HU-4. Como odontólogo sin señal, quiero ver el último listado que se trajo y saber de cuándo es.

## Definiciones

- **Fila del médico**: una fila del trabajo realizado del paciente en la web cuya **consulta de referencia** existe y es
  de ese médico (la consulta la creó el médico que entra, de cualquier tipo de consulta). Una fila **sin consulta de
  referencia** (vacía, o vaciada porque la web borró la consulta) **no es de ningún médico** y no cuenta en ningún saldo
  por médico. (Decisión del usuario, 2026-12-05; criterio del planificador para las filas sin consulta)
- **Saldo del médico con el paciente**: el último saldo de la regla de la 104 (RF-23) —acumulado de debe − haber,
  ordenado por fecha e id, desde 0— calculado **solo sobre las filas del médico**. No es el saldo del paciente que
  muestra su HC (todas las filas, 102 RF-44) ni el de la web (DW-103-6).
- **Deudor**: paciente de la cartera del médico en la web (asignación activa), con la ficha activa, cuyo saldo del médico
  con el paciente, redondeado a 2 decimales, es **mayor que 0** (debe = lo que se le cobra, haber = lo que paga; decisión
  del usuario).
- **Fecha del último trabajo**: la fecha de la última fila **del médico** por fecha e id.

## Requisitos funcionales

### A. Acceso

- RF-1: EL SISTEMA muestra la entrada «Deudores» en el menú del médico, junto a sus pacientes, **solo** si tiene la HC
  `odontologia` habilitada y la app tiene dirección de la web de odontología para ese entorno (sin ella, como la 101, no
  hay entrada); la secretaria y el administrador no la ven.
- RF-2: CUANDO el médico abre «Deudores», EL SISTEMA trae el listado de la web en **un solo pedido**, sin pedir la historia
  de cada paciente.
- RF-3: SI el médico no está vinculado con la web de odontología, la licencia de odontología está vencida o sin fila, o la
  HC no está habilitada en la web, ENTONCES EL SISTEMA no muestra deudores nuevos y dice el motivo con los textos de la
  102 (RF-60), nombrando la HC; lo guardado antes se ve como en RF-41.

### B. Qué se lista

- RF-10: EL SISTEMA lista como deudores los pacientes que cumplen la definición: cartera del médico con asignación activa,
  ficha activa y saldo mayor que 0. Un saldo 0 o a favor del paciente (negativo) no se lista. (Decisión del usuario)
- RF-11: EL SISTEMA (la API) calcula el saldo **solo con las filas del médico** que entra, con la regla de la 104 (por
  fecha e id, desde 0), **no** con el saldo guardado en las filas (que es el del paciente con todas sus filas). Las filas
  de otros odontólogos y las que no tienen consulta de referencia no cuentan. (Decisión del usuario, 2026-12-05)
- RF-11b: EL SISTEMA aclara en la pantalla que los saldos son «De tus trabajos realizados»: el número puede ser distinto
  del saldo total que muestra la HC del paciente, que suma todos los trabajos del paciente; la HC muestra además «De tus
  trabajos» (RF-36), que es el mismo número del listado (DW-103-6).
- RF-12: EL SISTEMA muestra en cada fila: apellido y nombre, DNI, teléfono, saldo y fecha del último trabajo
  (dd/mm/aaaa); un dato vacío en la web se muestra vacío, sin inventarlo. (Decisión del usuario)
- RF-13: EL SISTEMA muestra los montos **con dos decimales**, coma decimal y sin separador de miles (como la 102, RF-44b),
  en lugar del entero redondeado de la web (DW-103-1).
- RF-14: EL SISTEMA ordena de **mayor a menor deuda**; a igual saldo, por apellido y nombre. (Decisión del usuario)
- RF-15: EL SISTEMA muestra arriba el **total adeudado** y la cantidad de deudores. El total es la suma **exacta** de los
  saldos de todos los deudores (sin redondear cada uno), redondeada a 2 decimales **solo al mostrarla**; por eso puede
  diferir en un centavo de sumar a mano los saldos mostrados.
- RF-17: EL SISTEMA trae el listado en **una sola respuesta, sin páginas**: el tamaño esperado (decenas a pocos cientos de
  deudores por médico) entra en un pedido. Como tope, la web devuelve como mucho los **1000 de mayor deuda**, junto con la
  cantidad y el total de **todos** los deudores; SI hay más, ENTONCES EL SISTEMA muestra «Se muestran los 1000 de mayor
  deuda» y el total y la cantidad siguen siendo los de todos. (Criterio del planificador)
- RF-16: SI el médico no tiene deudores, ENTONCES EL SISTEMA muestra «No hay pacientes con saldo pendiente.» (el texto de
  la web), distinto de cualquier error (RF-40).

### C. Buscador

- RF-20: EL SISTEMA filtra el listado mientras el médico escribe, por nombre, apellido o DNI, sin distinguir mayúsculas ni
  tildes, y por DNI también con puntos o espacios; sin pedir nada a la web.
- RF-21: MIENTRAS haya un filtro, EL SISTEMA sigue mostrando el total adeudado de todos los deudores (RF-15) y además «N de
  M» deudores; sin coincidencias, muestra «No hay deudores que coincidan con la búsqueda». (Decisión del usuario,
  2026-12-05)

### D. Tocar un deudor

- RF-30: CUANDO el médico toca un deudor, EL SISTEMA abre la **última consulta** de ese paciente: la más reciente por fecha
  de creación de las que la HC del paciente lista para ese médico (102, RF-41, y las creadas desde la app que esperan su
  alta, 104, RF-14), con sus secciones como en la 104 (el trabajo realizado editable para cargar el pago).
- RF-31: SI el paciente no tiene ninguna consulta listada para ese médico, ENTONCES EL SISTEMA abre la **HC del paciente**
  (su lista de consultas, vacía), desde donde «Nueva consulta» crea una como en la 104 (RF-10); tocar un deudor nunca crea
  una consulta ni escribe nada en la web. (Criterio del planificador)
- RF-32: SI el deudor no está todavía en la lista de pacientes de la app, ENTONCES EL SISTEMA lo agrega o lo vincula por DNI
  con las reglas de la cartera de la 102 (RF-27, RF-29, RF-29b) y lo abre como en RF-30 o RF-31; nunca crea un segundo
  paciente con el mismo DNI. (Criterio del planificador)
- RF-33: CUANDO el médico vuelve de la consulta a «Deudores», EL SISTEMA vuelve a traer el listado **aunque no haya pasado
  el minuto de RF-43** si mientras tanto la web confirmó algún envío del trabajo realizado de ese paciente; si no, rige
  RF-43. No espera a que se confirmen los envíos que siguen pendientes: esos se ven con RF-34 y entran en el próximo pedido
  (al abrir, al volver o con «Actualizar»). (Criterio del planificador)
- RF-34: SI el paciente tiene envíos sin confirmar (pendientes, rechazados o en conflicto, 104) de **filas del médico** en el
  trabajo realizado —las mismas que cuentan en «De tus trabajos», RF-36—, ENTONCES su fila en Deudores muestra el saldo
  de la web con la marca «Hay cambios sin enviar», sin recalcularlo con lo del dispositivo. Los envíos descartados y los
  de filas de otros médicos no cuentan.
- RF-35: EL SISTEMA sigue mostrando en «Trabajo Realizado» de la HC el saldo **total** del paciente con todas sus filas,
  como en la 102 (RF-44, RF-44b) y la 104 (RF-23, RF-38), y como la web.
- RF-36: EL SISTEMA muestra en «Trabajo Realizado», junto al saldo total, «De tus trabajos: <saldo>»: el saldo del médico
  con el paciente (definición), en cualquier consulta de odontología del paciente, se llegue desde Deudores o no.
  - SI el paciente no tiene **ninguna** fila del médico, ENTONCES «De tus trabajos» **no se muestra** (un «0,00» haría
    creer que hubo trabajos saldados). (Criterio del planificador)
  - SI la web no informa qué filas son del médico (por ejemplo, una versión anterior de la web), ENTONCES «De tus
    trabajos» no se muestra.
  - Cuenta las mismas filas que muestra la tabla en ese momento: una fila del médico cargada o editada desde la app que la
    web todavía no confirmó cuenta como se ve en el dispositivo (104, RF-38), y una descartada no cuenta. Mientras haya
    alguna así, «De tus trabajos» lleva «Hay cambios sin enviar» y puede diferir del saldo de Deudores, que es el de la web
    (RF-34).
  - Lo que esto **agrega** sobre la 102 y la 104: la 102 (RF-44, RF-44b) y la 104 (RF-23, RF-52) solo muestran el saldo
    total; los demás RF de esa pantalla (tabla, orden, edición, montos, estados de envío) no cambian. (Decisión del usuario,
    2026-12-05)

### E. Señal, actualización y errores

- RF-40: SI no se puede traer el listado, ENTONCES EL SISTEMA dice el motivo, nombrando la HC, con los textos de la 102
  (RF-60): sin conexión, sesión vencida, no habilitada, médico no vinculado o vinculado más de una vez, licencia vencida,
  demasiados pedidos, turnos no disponible u otro con el mensaje de la web. Un error nunca se muestra como «No hay
  pacientes con saldo pendiente.».
- RF-41: EL SISTEMA guarda en el dispositivo el último listado traído **completo y correcto** con su fecha y hora; MIENTRAS
  no se pueda traer uno nuevo, muestra ese con «Actualizado el dd/mm/aaaa hh:mm» y el motivo de RF-40; si nunca se trajo,
  solo el motivo. Ese listado puede estar desactualizado (pagos cargados después en la web o en otro dispositivo): la fecha
  lo dice y no se corrige sin un pedido nuevo.
- RF-41b: EL SISTEMA guarda el listado **por médico y por servidor de odontología** (entorno): nunca muestra el de otro
  médico ni el de otro entorno, y después de cerrar sesión no se lo muestra a quien entre después en el mismo dispositivo.
  (Decisión del usuario, 2026-12-05)
- RF-42: EL SISTEMA reemplaza el listado guardado solo con una respuesta completa y correcta; nunca con una con error,
  incompleta o dudosa (102, RF-57). Un deudor que ya no figura en una respuesta correcta deja de listarse (ya no debe).
- RF-43: EL SISTEMA trae el listado al abrir «Deudores», al volver de una consulta (RF-33) y con «Actualizar»; no repite el
  pedido antes de un minuto salvo «Actualizar» (como la 102, RF-61).
- RF-44: SI la web responde «demasiados pedidos», ENTONCES EL SISTEMA no reintenta solo y lo avisa (102, RF-63).
- RF-45: EL SISTEMA guarda el listado sin dejar nada pendiente de envío: no sale hacia turnos ni hacia otro servidor, y
  Deudores no escribe nada en la web.

## Requisitos no funcionales

- RNF-1: Web, Android e iOS.
- RNF-2: Un solo pedido por apertura o «Actualizar», liviano para un hosting con pocas conexiones (sin la historia de cada
  paciente).
- RNF-3: Sin datos reales ni tokens en el repo; pruebas contra la copia local con datos inventados.
- RNF-4: Sin cambios de esquema en el servidor de odontología; cualquier cambio de esquema local de la app se pregunta
  antes. Producción con aprobación aparte.
- RNF-5 (nota para el plan): el pedido de deudores parte de las consultas del médico o de su cartera, con los índices que
  ya tiene la base; sin índices nuevos.

## Diferencias deliberadas con la web

- DW-103-1 (RF-13): la web redondea el saldo a entero; la app lo muestra con dos decimales.
- DW-103-2 (RF-14): la web ordena por apellido; la app, de mayor a menor deuda.
- DW-103-3 (RF-11): si la web de producción todavía calcula Deudores con la fila de mayor id y su saldo guardado (sin el
  cambio de la 104, RF-63), su pantalla puede diferir **todavía más** de la app; la app siempre usa la regla por fecha e
  id.
- DW-103-4 (RF-30, RF-31): la web lleva a las opciones de nueva consulta; la app abre la última consulta o la HC del
  paciente, sin crear nada.
- DW-103-5 (RF-12, RF-15): la app suma la fecha del último trabajo y el total adeudado, que la web no muestra.
- DW-103-6 (RF-10, RF-11, RF-11b): la web lista y suma el saldo del paciente con **todas** sus filas; la app, solo con las
  del médico que entra. Por eso, aun con el cambio de la 104 en producción, **la pantalla Deudores de la web y la de la app
  dan otros números** (y otros pacientes) cuando el paciente tiene trabajos de otro odontólogo o filas sin consulta; y el
  saldo de Deudores puede no coincidir con el saldo total de la HC del paciente en la app (que suma todas), pero sí con su
  «De tus trabajos» (RF-36). La web no muestra «De tus trabajos». (Decisión del usuario, 2026-12-05)

## Dependencias fuera de este repo

- **Laravel de odontología, API** (copia A, rama `salud360-api`; local primero, producción con aprobación aparte): un
  pedido nuevo de **solo lectura** con la lista de deudores de la cartera del médico autenticado, en una respuesta: por
  cada paciente, el id de su ficha, apellido, nombre, DNI, teléfono, saldo (calculado con la regla de la 104 solo sobre
  las filas del médico: consulta de referencia existente con `consultas.medico_id` = el usuario del médico; las filas con
  `consulta_id` vacío no cuentan, RF-11) y fecha del último trabajo del médico; más la cantidad y el total de todos los
  deudores y si la lista se cortó en el tope de 1000 (RF-17); sin páginas; con los mismos controles que la lectura de la 102 (token de turnos,
  médico vinculado, HC habilitada, licencia, límite de pedidos) y sus códigos de error. No escribe nada (ni
  `medico_infos`), sin tablas ni columnas nuevas; reglas puras con su test, documentación en
  `md/API_SALUD360_ODONTOLOGIA.md` y prueba por HTTP contra la copia local.
- **Laravel de odontología, API — lectura de la historia (cambio aditivo al pedido de la 102):** cada fila del trabajo
  realizado indica si es del médico que pide (su consulta de referencia existe y es de él), porque la app no conoce todas
  las consultas del médico (solo lista las de odontología general, 102 RF-41) (RF-36). Sin escrituras ni esquema nuevo.
- **Verificación previa (web de producción):** antes de comparar la app con la web, confirmar si el `MedicoController.php`
  de la rama `saldos-por-fecha` (104, RF-63; paso 3 de su lista de producción) está subido: el usuario no lo sabe
  (2026-12-05). Se verifica comparando el MD5 del archivo de producción con el de esa rama y el de `main` de A. Con o sin
  él, la pantalla Deudores de la web da otros números que la app por la regla «solo del médico» (DW-103-6).

## Casos límite

- Paciente con filas cargadas por otro odontólogo: no cuentan para este médico; si este médico no tiene filas con saldo
  positivo, el paciente no aparece aunque deba al otro (RF-11).
- Paciente que debe 1000 a este médico y tiene 1000 a favor con otro: aparece con 1000 en Deudores y su HC muestra saldo
  total 0 y «De tus trabajos: 1000,00» (DW-103-6, RF-36).
- Paciente sin trabajos de este médico (solo de otro odontólogo): la HC muestra el saldo total y no muestra «De tus
  trabajos» (RF-36).
- Paciente con todos los trabajos de este médico: el saldo total y «De tus trabajos» son iguales; se muestran los dos.
- El médico carga un pago sin señal: el saldo total y «De tus trabajos» de la HC lo incluyen con «Hay cambios sin enviar»;
  Deudores sigue con el saldo de la web hasta que la web lo confirme (RF-34, RF-36).
- Fila del médico en una consulta de ortodoncia (no listada en la app): cuenta en «De tus trabajos» porque la web la
  informa como suya.
- Fila cuya consulta la web borró (`consulta_id` quedó vacío) o cargada sin consulta: no cuenta para ningún médico.
- Fila editada por otro odontólogo: con la 104 (RF-25) y en la web, la consulta de referencia pasa a la del que edita, así
  que la fila pasa a ser de él.
- Filas de la web con negativos o más de 2 decimales: entran en el saldo tal como están (102, RF-44); el saldo se muestra
  con 2 decimales.
- Saldo 0,004: redondeado da 0,00 y no se lista (definición de deudor).
- Paciente con saldo positivo pero asignación al médico desactivada o ficha inactiva: no se lista (como la web).
- Pago cargado desde la app sin señal: la fila sigue con el saldo de la web y «Hay cambios sin enviar» hasta que la web lo
  confirme (RF-34).
- Deudor que es paciente de la cartera pero no está en la app: el tap lo agrega o lo vincula (RF-32).
- Dos pacientes de la app con el mismo DNI que un deudor: no se vincula con ninguno; se abre la copia propia de la cartera
  (102, RF-27).
- Deudor sin consultas del médico: se abre su HC (RF-31).
- Deudor cuyas filas del médico están solo en consultas de ortodoncia (que la app no lista): figura en Deudores, pero el
  tap abre la HC del paciente porque no hay consulta listada (RF-31).
- Pago registrado en una consulta de **otro** odontólogo: baja el saldo de ese otro, no el de este médico (la fila es del
  otro); en Deudores este médico sigue viendo la deuda.
- Dos fichas con el mismo DNI en la cartera, las dos con deuda: aparecen como dos filas (una por ficha); el tap de cada
  una abre el paciente de la app vinculado con esa ficha o, si no hay ninguno, la copia propia de esa ficha de la cartera
  (102, RF-25 y RF-27); nunca mezcla las dos.
- Web de odontología con una versión anterior que no informa si cada fila es del médico: la HC no muestra «De tus
  trabajos» (RF-36); Deudores, que depende del pedido nuevo, muestra el motivo de error de la web (RF-40).
- App sin dirección de la web de odontología para el entorno: no hay entrada «Deudores» (RF-1).
- Otro médico entra en el mismo dispositivo, o la app cambia de entorno: no ve el listado guardado del anterior (RF-41b).
- Más de 1000 deudores: se ven los 1000 de mayor deuda con su aviso, y el total y la cantidad son los de todos (RF-17).
- Saldos 0,005 + 0,005 + 0,005: cada uno se muestra 0,01; el total exacto 0,015 se muestra 0,02 (RF-15).
- Licencia vencida con un listado guardado: se ve el guardado con su fecha y el motivo (RF-41).

## Fuera de alcance

- Cobrar, registrar pagos o mandar recordatorios desde Deudores (el pago se carga en el trabajo realizado, 104).
- Deudores de otros médicos, de la secretaria o del administrador.
- Exportar o imprimir el listado.
- Cambiar la pantalla Deudores de la web.

## Criterios de finalización

- Con la copia local y datos inventados: el listado de la app tiene los mismos pacientes que la regla de la definición
  aplicada a la base (solo filas del médico), con el saldo que da la regla sobre esas filas, ordenado de mayor a menor y
  con el total correcto; con un paciente sin trabajos de otros médicos, el mismo saldo que su HC.
- El buscador filtra por nombre y DNI; el tap abre la última consulta o la HC.
- En la HC, «Trabajo Realizado» muestra el saldo total y «De tus trabajos», que coincide con el saldo del paciente en
  Deudores cuando no hay nada sin enviar.
- Sin señal se ve el último listado con su fecha; los errores se distinguen de «sin deudores».
- La secretaria y el administrador no ven la entrada.
- Tests en verde (app y servidor); la base del servidor queda igual antes y después de las pruebas (solo lectura).

## Dudas abiertas

Ninguna.

## Historial de decisiones

- 2026-12-05 (usuario, al pedir la spec): datos de la web; deudor = saldo positivo (debe = lo que se cobra, haber = lo que
  paga); saldo con la regla por fecha e id de la 104; cada fila con nombre, DNI, teléfono, saldo y fecha del último
  trabajo; de mayor deuda a menor; total adeudado arriba; buscador por nombre o DNI; el tap abre la última consulta.
- 2026-12-05 (criterio del planificador, a confirmar con la aprobación): solo médicos con odontología habilitada (RF-1);
  sin consultas, el tap abre la HC del paciente sin crear nada (RF-31); los de la cartera que no están en la app se agregan
  o vinculan por DNI al tocarlos (RF-32); sin señal, el último listado guardado con su fecha (RF-41); montos con 2
  decimales (RF-13); los saldos a favor no se listan (RF-10); lo pendiente de enviar se marca sin recalcular (RF-34).
- 2026-12-05 (usuario, respuestas a Q1 a Q3): (1) el saldo cuenta **solo los trabajos realizados del médico que entra**
  (definición, RF-11, RF-11b nuevo, RF-35 nuevo, DW-103-6); una fila es del médico por su consulta de referencia; por
  criterio del planificador, las filas sin consulta de referencia (o con la consulta borrada) no cuentan para nadie;
  (2) con búsqueda, el total es el de todos los deudores con «N de M» (RF-21); (3) no sabe si el `MedicoController` de
  `saldos-por-fecha` está en producción: queda como verificación previa en dependencias, y con la regla «solo del
  médico» la web igual da otros números (DW-103-3, DW-103-6). Pregunta nueva Q4 (saldo de la HC). Total: 25 RF.
- 2026-12-05 (usuario, Q4 = opción c): la HC sigue mostrando el saldo total y suma «De tus trabajos» con la misma regla
  de «fila del médico» (RF-35 reescrito, RF-36 nuevo, como agregado a la pantalla del trabajo realizado de la 102/104).
  Criterio del planificador: sin filas del médico no se muestra; las filas sin confirmar cuentan como en la tabla, con
  «Hay cambios sin enviar». Suma un dato aditivo a la lectura de la historia de la API. Total: 26 RF.
- 2026-12-05 (revisión QA del reviewer, con observaciones; número 103 confirmado libre en todas las ramas):
  - B1 (usuario): el listado guardado es **por médico y por servidor de odontología**; nunca se muestra el de otro médico
    ni el de otro entorno, ni después de cerrar sesión (RF-41b nuevo).
  - Menores, con criterio del planificador: (2) al volver de una consulta se repite el pedido sin esperar el minuto solo si
    la web confirmó envíos del trabajo realizado de ese paciente, sin esperar los pendientes (RF-33); (3) casos de dos
    fichas con el mismo DNI, web sin el dato «fila del médico» (se oculta «De tus trabajos», RF-36) y app sin dirección
    de odontología (sin entrada, RF-1); (4) total = suma exacta, redondeo solo al mostrar (RF-15); (5) una sola respuesta
    sin páginas, tope de 1000 de mayor deuda con total y cantidad de todos (RF-17 nuevo); (6) nota para el plan sin
    índices nuevos (RNF-5); (7) pago en la consulta de otro odontólogo; (8) filas solo en ortodoncia → HC; (9) RF-34
    alineado con RF-36 (filas del médico, pendientes/rechazados/en conflicto, sin descartados); (10) RF-36 sin detalles de
    implementación; (11) DW en orden; (12) el listado guardado puede estar desactualizado (RF-41). Total: 28 RF.
