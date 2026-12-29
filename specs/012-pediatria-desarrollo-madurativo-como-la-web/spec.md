# Spec 012 — Desarrollo madurativo de pediatría como en la web

Estado: aprobada (2026-12-29, con D1 a D19)

## Contexto y objetivo

El usuario comparó el desarrollo madurativo de un mismo paciente y una misma consulta en la web de pediatría y en la
app: **en la web está más completo**.

Verificado en el código el 2026-12-29 (app en `origin/main` `a203a38`, rama `fix/desarrollo-madurativo`; web y API de
pediatría en la copia local, rama `salud360-desarrollo`):

- **Los hitos son del paciente, no de la consulta, y la web los junta de todas las consultas.** Al dibujar un tramo de
  edad, la web pide las filas de ese tramo de **todas** las consultas del paciente que estén activas como fila, sin
  mirar el estado de la consulta (también las de consultas dadas de baja o abiertas por otro médico), sin ordenar, y
  en la tabla gana la última que llega (en la práctica, la fila creada más recientemente). La observación, en cambio,
  es solo de la consulta.
- **La API devuelve solo los hitos de esa consulta.** La app completa con los «valores previos» de otras consultas,
  pero los saca del dispositivo: solo existen si esas consultas se abrieron antes en ese dispositivo. Por eso la app
  muestra menos que la web.
- **Tramo inicial distinto.** En una consulta ya cargada, la web abre en el tramo del primer hito guardado en esa
  consulta (la primera fila que devuelve la base, logrado o no); si no tiene hitos, usa la edad guardada en la
  consulta. En una consulta nueva, por la edad según la fecha de nacimiento. La edad guardada en la consulta puede ser
  un tramo (la guarda la web al abrir una consulta nueva), `-2` (la web, cuando se carga la fecha de la consulta a
  mano), `0` (consultas viejas de la web) o meses reales, también mayores de 24 (la guarda la API). La app siempre abre
  por la edad a la fecha de la consulta y, sin fecha de nacimiento, en «Menor de 1 mes».
- **Solo lectura distinta.** En una consulta cerrada la app lista solo los hitos logrados; la web muestra la tabla
  completa del tramo, con lo tildado y lo no tildado.
- **Bajas.** Si una fila se da de baja en la web, la app conserva el valor viejo (la lectura solo agrega).
- Sin diferencias en el catálogo (176 hitos más la observación, mismos ids) ni en la escritura.
- **Tramo de 24 meses:** la web **nunca** dibuja la tabla de ese tramo, ni en una consulta nueva ni en una cargada (a
  partir de 24 muestra solo la observación); la app sí la muestra.

Respecto del diagnóstico del implementer: se confirma todo; se agrega que la web también cuenta filas de consultas
dadas de baja y de otros médicos, que en una consulta pasada muestra valores de consultas **posteriores** (gana la
fila más nueva, no la de esa consulta), que sin hitos en la consulta usa la edad guardada en ella y que nunca muestra
el tramo de 24 meses.

El usuario decidió (2026-12-29) apartarse de la web en dos puntos: en cada casilla manda el valor de la consulta que
se mira, y las consultas dadas de baja no cuentan.

**Objetivo:** que la app muestre en el desarrollo madurativo de pediatría lo que el paciente tiene registrado en todas
sus consultas, aunque nunca se hayan abierto en el dispositivo, con el tramo inicial de la web y la tabla completa en
solo lectura, sin cambiar cómo se guarda.

## Usuarios

- Médico con la HC de pediatría habilitada, con o sin agenda, en consultas de pediatría que muestran el desarrollo
  madurativo (control de salud, hasta los 72 meses).
- Secretaria y administrador no ven historias clínicas: sin cambios.
- Ninguna otra HC usa esta sección: no cambian.

## Historias de usuario

- HU-1. Como pediatra, quiero ver en cada hito lo que el paciente ya logró en cualquier consulta, para no volver a
  evaluar lo ya registrado.
- HU-2. Como pediatra, quiero distinguir lo evaluado en esta consulta de lo que viene de otra, y de cuándo.
- HU-3. Como pediatra, quiero confirmar con un toque un hito logrado que viene de otra consulta.
- HU-4. Como pediatra, quiero que una consulta ya cargada abra en el tramo en que se evaluó, como en la web.
- HU-5. Como pediatra, quiero ver en una consulta cerrada la tabla completa del tramo, con lo logrado y lo no logrado.
- HU-6. Como pediatra sin señal, quiero ver lo último que se leyó.

## Definiciones

- **Hito cargado:** hito con valor «logrado» o «no logrado» en una consulta. En la web, una fila activa del hito con
  `checked` 1 o 0; cualquier otro valor no cuenta (la observación usa 2 y no es un hito).
- **Consultas que cuentan:** todas las consultas de pediatría del paciente que existen y no están dadas de baja, de
  cualquier médico, abiertas o cerradas, anteriores o posteriores a la que se mira. Una fila sin consulta (`consulta_id
  = 0`) o de una consulta que no existe no cuenta.
- **Consulta más reciente:** entre las consultas que cuentan, la de fecha clínica más nueva (el día); a igual día, la
  creada después.
- **Valor del paciente para un hito:** el de la consulta que se mira, si esa consulta tiene ese hito cargado; si no,
  el de la consulta más reciente que lo tenga cargado.
- **Valor heredado:** valor del paciente que viene de otra consulta distinta de la que se mira.
- **Bloque del paciente:** lo que informa la web (A1) para un paciente: por cada hito cargado en alguna consulta que
  cuenta, el valor de la consulta más reciente que lo tiene, con esa consulta y su fecha.
- **Pendiente de otra consulta:** hito cargado en el dispositivo en una consulta distinta de la que se mira y todavía
  no enviado.
- **Tramo de la consulta:** tramo de edad del catálogo (0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18 o 24 meses) en que
  abre la tabla. «Pasar una edad a tramo» = el mayor tramo que no supera esa edad en meses.
- **Primer hito de la consulta:** el hito cargado (logrado o no) de la fila de esa consulta con menor identificador en
  la web.
- **Edad guardada válida:** la edad en meses guardada en la consulta, si es un entero mayor que 0. `0`, `-2` y
  cualquier negativo no son válidos. Un tramo o una cantidad de meses (también mayor de 24) se pasan a tramo igual.

## Requisitos funcionales

### Lectura de lo que tiene la web
- RF-1: CUANDO se lee con conexión una consulta de pediatría, EL SISTEMA obtiene de la web el bloque del paciente,
  aunque las consultas del paciente no estén en el dispositivo. *(Cambio en la API de pediatría, A1.)*
- RF-2: MIENTRAS el dispositivo tiene un bloque del paciente, EL SISTEMA calcula el valor del paciente para cada hito
  solo con: lo cargado en la consulta que se mira (en el dispositivo), el bloque y los pendientes de otras consultas.
  Lo leído y ya enviado de otras consultas que haya en el dispositivo no cuenta.
- RF-3: SI el valor del bloque para un hito viene de la consulta que se mira, ENTONCES EL SISTEMA lo trata como valor
  de esa consulta (no heredado).
- RF-4: CUANDO un pendiente de otra consulta y el bloque tienen el mismo hito, EL SISTEMA se queda con el de la
  consulta más reciente; si son de la misma consulta, gana el pendiente. A igual día, decide el orden de creación; una
  consulta creada en el dispositivo que todavía no existe en la web se considera creada después de todas las de la web.
- RF-5: EL SISTEMA muestra en cada casilla el valor del paciente para ese hito; un hito sin valor se ve sin tildar.
- RF-6: EL SISTEMA muestra un hito logrado heredado con el tilde atenuado y la leyenda «de la consulta del
  dd/mm/aaaa», con la fecha de la consulta de donde sale; un hito de la consulta que se mira se ve con el tilde normal
  y sin leyenda. Un «no logrado» heredado se ve sin tildar y sin leyenda.
- RF-7: CUANDO el médico cambia de tramo con los chips, EL SISTEMA muestra los valores del paciente de ese tramo con el
  mismo criterio, sin pedir nada a la web.
- RF-8: EL SISTEMA muestra solo la observación de la consulta que se mira; nunca la de otra consulta.

### Tocar un hito en la consulta abierta
- RF-9: MIENTRAS la consulta no esté en solo lectura, CUANDO el médico toca un hito logrado heredado, EL SISTEMA lo
  guarda como «logrado» en la consulta abierta y le quita la marca; un primer toque sobre un heredado nunca guarda
  «no logrado».
- RF-10: MIENTRAS la consulta no esté en solo lectura, CUANDO el médico toca un hito de la consulta abierta (propio, o
  recién confirmado), EL SISTEMA alterna entre «logrado» y «no logrado» y lo guarda en esa consulta; un hito sin valor
  o con «no logrado» heredado pasa a «logrado» propio con el primer toque.

### Tramo inicial
- RF-11: CUANDO se abre una consulta que tiene hitos cargados, EL SISTEMA abre la tabla en el tramo del primer hito de
  esa consulta, el que informa la web (A1); si la consulta todavía no lo tiene informado (sin conexión, o hitos solo en
  el dispositivo), el del primer hito guardado en el dispositivo para esa consulta (el más antiguo en guardarse).
- RF-12: CUANDO se abre una consulta sin hitos cargados, EL SISTEMA abre en el tramo de la edad guardada en la
  consulta si es válida; si no, en el de la edad del paciente a la fecha de la consulta según su fecha de nacimiento;
  si tampoco hay, en «Menor de 1 mes». La edad guardada es la que la lectura de la consulta ya informa.
- RF-13: SI el tramo inicial se conoce recién después de que el médico eligió otro tramo con los chips, ENTONCES EL
  SISTEMA no mueve la tabla.

### Solo lectura
- RF-14: MIENTRAS la consulta está en solo lectura, EL SISTEMA muestra la tabla completa del tramo, con los hitos
  logrados tildados (con la marca de RF-6 si son heredados) y los demás sin tildar, y permite cambiar de tramo con los
  chips.
- RF-15: EL SISTEMA omite la sección en solo lectura solo si el paciente no tiene ningún hito cargado (logrado o no) en
  ninguna consulta que cuenta y la consulta no tiene observación.

### Copia local, bajas y escritura
- RF-16: EL SISTEMA guarda en el dispositivo el último bloque del paciente leído, uno por ficha de pediatría (con su id
  en pediatría como clave; nunca mezclado entre dos fichas de pediatría ni entre pacientes unidos de la spec 009), sin
  dejarlo pendiente de envío y aparte de los datos que muestra la ficha del paciente y de los valores de las
  consultas; CUANDO se cierra sesión o cambia el entorno, EL SISTEMA borra los bloques guardados.
- RF-17: CUANDO llega un bloque nuevo, EL SISTEMA reemplaza entero el anterior de esa ficha de pediatría (no los
  mezcla); si dos lecturas se cruzan, queda el de la lectura que se pidió última.
- RF-18: EL SISTEMA no deja pendiente de envío nada de lo que solo leyó de la web, y lo leído no pisa lo que el médico
  cargó y todavía no se envió.
- RF-19: CUANDO se lee una consulta, la lectura trae un bloque del paciente válido y la web ya no tiene un hito (o la
  observación) que el dispositivo tenía guardado para esa consulta sin cambios pendientes, EL SISTEMA lo quita de la
  copia de esa consulta (por ejemplo, una fila dada de baja en la web); nunca quita lo pendiente. SI la lectura no trae
  el bloque, ENTONCES EL SISTEMA no quita nada y esos hitos se siguen viendo como hoy. *(Cambiado después de la
  aprobación.)*
- RF-20: MIENTRAS no hay conexión, EL SISTEMA usa el último bloque guardado, lo de la consulta que se mira y los
  pendientes de otras consultas.
- RF-21: SI el dispositivo no tiene ningún bloque de esa ficha de pediatría (servidor sin actualizar, o nunca leído con
  conexión), ENTONCES EL SISTEMA completa los valores como hoy, con lo que tiene el dispositivo de otras consultas, sin
  mostrar error; igual valen la marca de heredado (RF-6), «tocar lo confirma» (RF-9, RF-10) y la solo lectura
  completa (RF-14), y el tramo inicial sigue RF-11 y RF-12 (la edad guardada sale de `edad_meses` de la lectura de la
  consulta de siempre).
- RF-22: SI el servidor falla al armar el bloque, ENTONCES la web devuelve la consulta sin el bloque (no un error) y EL
  SISTEMA, que no puede distinguirlo de un servidor sin actualizar, usa el último bloque guardado sin aviso. SI llega un
  bloque que no se entiende, ENTONCES EL SISTEMA lo dice en la sección y usa el último bloque guardado, sin presentarlo
  como «sin datos». *(Cambiado después de la aprobación.)*
- RF-23: EL SISTEMA sigue guardando igual: el hito se escribe en la consulta abierta y la observación es de la
  consulta; se envía con el envío diferido, nunca desde el autoguardado, y el formato de escritura hacia la API no
  cambia.

### Otras historias clínicas
- RF-24: EL SISTEMA no cambia ninguna otra sección ni otra HC; los tests existentes de pediatría y de las demás HC
  siguen en verde.

## Requisitos no funcionales

- Web, Android e iOS por igual.
- Dueño del dato: la base de pediatría; el dispositivo es copia. Nunca se pisa un dato con vacíos ni se inventa una
  respuesta.
- Repo público: ejemplos y tests con datos inventados.
- **Efecto conocido y aceptado en la web:** cualquier valor guardado en la consulta abierta, logrado o no, pasa a ser
  el que la web muestra para ese hito en **todas** las consultas del paciente, porque la web muestra la fila más
  nueva. Lo que esta spec evita es que un primer toque escriba «no logrado» sobre un heredado (RF-9).
- **Cambios fuera de este repo (requieren aprobación del usuario):** en la API de pediatría
  (`/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`, rama `salud360-desarrollo`):
  - A1. `GET consultas/{id}` suma, sin tocar lo que ya devuelve, un bloque de solo lectura con:
    - para cada hito cargado (`checked` 0 o 1, fila activa) en alguna consulta que cuenta (incluida la consulta
      pedida; sin la observación ni filas sin consulta), el valor de la consulta más reciente que lo tiene, el id de
      esa consulta y su fecha clínica (el día);
    - el tramo de la consulta pedida: el del primer hito de esa consulta, o vacío si no tiene hitos cargados;
    - una marca de versión del bloque, para que la app distinga un servidor sin actualizar (RF-21).
    La edad guardada no se repite: la lectura de la consulta ya la informa (`edad_meses`). La fecha clínica es la de
    creación de la consulta, como en el resto de la API. No escribe nada ni toca `medico_infos`.
  - Despliegue: en ese repo **un push a `main` despliega a producción** (rsync); no se usa FTP. Se prueba en la copia
    local y el push a `main` es un paso con aprobación aparte. El servidor puede ir antes o después de la app (RF-21);
    conviene antes.
- **Formato de escritura hacia la API: no cambia** (RF-23).
- **Base local: sin migración prevista.** El bloque se guarda en un lugar del dispositivo que ya existe, como dato de la
  ficha de pediatría con `dirty = 0`, fuera de lo que leen la ficha del paciente y la unión de la spec 009 (el plan
  elige dónde). Si el plan no encuentra un lugar así, se pide aprobación para una migración y se reserva el número en
  todas las ramas (la 010 tiene reservada `11.sqm`; la 011 usó la suya en `main`).
- Las reglas (valor por hito, competencia por fecha, marca de heredado, tocar un heredado, tramo inicial, edad válida,
  cuándo se omite la sección, reemplazo del bloque, bajas) se prueban sin pantalla.

## Casos límite

- Paciente sin ningún hito en ninguna consulta: tabla vacía en consulta abierta; sección omitida en solo lectura si
  tampoco hay observación.
- El mismo hito logrado en una consulta y no logrado en otra posterior, sin valor en la que se mira: gana la más
  reciente; el «no logrado» tapa al logrado más viejo y se ve sin tildar y sin leyenda (D7).
- Hito cargado en una consulta posterior a la que se mira y no en esta: se ve heredado, con la fecha de la posterior.
- Hito «no logrado» en la consulta que se mira y «logrado» en una posterior: se ve sin tildar (manda la que se mira).
- Hito de una consulta dada de baja, o fila sin consulta: no cuenta. Hito de una consulta abierta de otro médico:
  cuenta, y si ese médico lo cambia, la app lo ve en la próxima lectura con conexión.
- Dos consultas del mismo día con el mismo hito y valores distintos: gana la creada después.
- Pendiente de otra consulta creada sin señal (todavía no existe en la web) del mismo día que la consulta del bloque:
  gana el pendiente (RF-4).
- Primer toque sobre un logrado heredado: queda «logrado» propio; el segundo toque lo pasa a «no logrado» y eso cambia
  lo que la web muestra en las demás consultas (efecto aceptado).
- Fila dada de baja en la web para esa consulta: deja de verse con la próxima lectura que traiga el bloque (RF-19); en
  otra consulta: deja de influir con el
  próximo bloque (RF-17).
- Consulta sin hitos con edad guardada `-2` o `0` y paciente con fecha de nacimiento: tramo por la fecha de
  nacimiento. Con edad guardada 30 (meses reales): tramo de 24 meses. Sin edad válida ni fecha de nacimiento:
  «Menor de 1 mes».
- Primer hito de la consulta en un tramo distinto al de la edad: abre en el del hito (RF-11).
- El médico ya cambió de tramo cuando llega la lectura: la tabla no se mueve (RF-13).
- Paciente de 24 meses o más: la app sigue mostrando la tabla del tramo de 24 meses (ver Fuera de alcance).
- Servidor sin el bloque, o que falló al armarlo: último bloque guardado sin aviso, o como hoy si no hay ninguno
  (RF-21, RF-22). Bloque que llega y no se entiende: aviso y último bloque (RF-22).
- Sin conexión y ficha de pediatría nunca leída: como hoy (RF-21).
- **Aceptado:** sin señal, en una consulta nunca leída en el dispositivo, si una consulta posterior tiene valor para
  un hito, puede mostrarse ese valor como heredado aunque la consulta que se mira tenga el suyo en la web; se corrige
  en la próxima lectura con conexión.
- Consulta con la fecha cambiada en el dispositivo y todavía sin enviar: compite con la fecha del dispositivo (D8).
- Se cierra sesión o se cambia de entorno: se borran los bloques guardados (D17).
- Pacientes unidos o fichas gemelas de pediatría (spec 009): cada ficha de pediatría con su bloque (RF-16).

## Fuera de alcance

- Cambiar cómo se guarda (hitos y observación siguen siendo de la consulta).
- Copiar que la web nunca muestre la tabla del tramo de 24 meses.
- Copiar los criterios de la web que el usuario descartó (gana la fila más nueva aunque la consulta tenga su valor;
  cuentan las consultas dadas de baja).
- Arreglos en la web de pediatría.
- El catálogo de hitos (es el mismo).

## Criterios de finalización

- Con un paciente de prueba con hitos en varias consultas en la copia local, ninguna abierta antes en el dispositivo:
  en la consulta abierta y en una cerrada se ven todos los hitos registrados, con la marca y la fecha en los heredados,
  y el tramo inicial esperado.
- Tocar un heredado lo confirma como «logrado»; el segundo toque lo pasa a «no logrado».
- En solo lectura se ve la tabla completa del tramo.
- Una fila dada de baja o una consulta dada de baja en la web deja de influir en la app.
- Con un servidor sin el bloque, la app se ve como hoy.
- Lo cargado sin enviar no se pierde ni se pisa; nada leído queda pendiente.
- Tests de las reglas en verde; prueba manual del usuario contra la copia local; producción con aprobación aparte.

## Decisiones a confirmar en la aprobación

Las marcadas **(usuario)** las tomó el usuario el 2026-12-29; las demás, el planificador.

- D1. **(usuario)** Valor que gana: el de la consulta que se mira; si no lo tiene, el de la consulta más reciente.
- D2. **(usuario)** Cuentan todas las consultas menos las dadas de baja (de cualquier médico, abiertas o cerradas,
  anteriores o posteriores).
- D3. **(usuario)** Valor heredado con tilde atenuado y «de la consulta del <fecha>» (RF-6).
- D4. **(usuario)** La observación es solo de cada consulta (RF-8).
- D5. **(usuario)** Sin hitos: primero la edad guardada en la consulta si es válida; si no, la edad por fecha de
  nacimiento; si no, «Menor de 1 mes» (RF-12).
- D6. **(usuario)** Tocar lo confirma: el primer toque sobre un logrado heredado guarda «logrado» en esta consulta; para
  «no logrado» hay que tocar otra vez. Efecto aceptado: un «no logrado» explícito cambia lo que la web muestra en las
  demás consultas (RF-9, RF-10).
- D7. Un «no logrado» heredado se ve sin tildar y sin leyenda, igual que un hito sin valor, aunque tape un logrado más
  viejo; la marca solo aparece en los logrados heredados (RF-6). Alternativa: mostrar «no logrado en la consulta del
  <fecha>».
- D8. «Más reciente» es por día de la consulta y, a igual día, entre consultas de la web gana la de id mayor; una
  consulta creada en el dispositivo que todavía no existe en la web cuenta como creada después, y una consulta con la
  fecha cambiada en el dispositivo y sin enviar compite con la fecha del dispositivo (RF-4). Alternativa: por la fila
  guardada más recientemente (más parecido a la web).
- D9. Edad guardada válida = entero mayor que 0, pasado a tramo (sirve igual para un tramo guardado por la web o para
  meses reales de la API); `0`, `-2` y negativos no valen (RF-12).
- D10. Primer hito = fila de la consulta con menor id, contando también los «no logrado», como la web (RF-11).
- D11. «Hito cargado» incluye el «no logrado»: cuenta para el valor del paciente, para el tramo inicial y para no
  omitir la sección en solo lectura (RF-15). Solo cuentan filas con `checked` 0 o 1 y con una consulta que existe.
- D12. Con bloque, lo leído y ya enviado de otras consultas en el dispositivo deja de contar; solo cuentan el bloque,
  la consulta que se mira y los pendientes de otras consultas (RF-2). Sin bloque, como hoy (RF-21).
- D13. El bloque incluye también la consulta pedida, así es el mismo para cualquier consulta del paciente y se guarda
  uno por ficha de pediatría, reemplazado entero por la lectura pedida última (RF-3, RF-16, RF-17).
- D14. El bloque no repite la edad guardada: se usa `edad_meses` de la lectura de la consulta (A1).
- D15. El tramo inicial que llega tarde no mueve la tabla si el médico ya eligió otro tramo (RF-13).
- D16. Fecha de la leyenda en formato dd/mm/aaaa, como el resto de la app (RF-6).
- D17. Sin migración: el bloque se guarda en un lugar existente del dispositivo, fuera de la ficha del paciente y de la
  unión de la spec 009, con la ficha de pediatría (su id en pediatría) como clave; se borra al cerrar sesión y al
  cambiar de entorno. El lugar exacto lo elige el plan; si no hay uno así, se pide aprobación para migrar.
- D18. Sin bloque, la completitud es la de hoy, pero la marca de heredado, «tocar lo confirma», la solo lectura
  completa y el tramo inicial nuevo valen igual (RF-21).
- D19. Aceptado: sin señal, en una consulta nunca leída, un valor de una consulta posterior puede verse como heredado
  aunque la consulta tenga el suyo en la web (caso límite).

## Cambios después de la aprobación

- 2026-12-29 (aprobado por el usuario; motivo: decisión del usuario tras la validación): **RF-19.** Los hitos que la web
  dio de baja se quitan de la copia del dispositivo solo cuando la lectura trae un bloque del paciente válido, y nunca
  sobre lo pendiente. Con un servidor sin el bloque no se quita nada: se siguen viendo como hoy.
- 2026-12-29 (aprobado por el usuario; motivo: decisión del usuario tras la validación): **RF-22.** Si el servidor
  falla al armar el bloque, devuelve la consulta sin él, en lugar de un error. La app no puede distinguirlo de un
  servidor sin actualizar: usa el último bloque guardado, sin aviso. El aviso queda solo para un bloque que llega y no
  se entiende.
- 2026-12-29 (aprobado por el usuario; motivo: decisión del usuario tras la validación), **aclaraciones sin cambio de
  RF:**
  - Si el paciente no tiene vínculo con su ficha de pediatría, no se guarda el tramo del primer toque; el tramo inicial
    de RF-11 sin conexión cae a la edad (RF-12).
  - Un valor heredado cuya fecha no se entiende se ve atenuado y sin leyenda (RF-6).
