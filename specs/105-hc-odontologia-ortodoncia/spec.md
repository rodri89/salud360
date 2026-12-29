# Spec 105 — HC de odontología: consultas de ortodoncia y secciones Historia médica, Examen clínico, Examen intrabucal y Plan de pagos

Estado: aprobada (2026-12-10)

Depende de: **106** (Perfiles HC de odontología: servidor y panel), **107** (lo que ve el médico según su perfil), 102,
103 y 104.

## Contexto y objetivo

La app ya muestra y escribe en la web de odontología cinco secciones (Alerta médica, Radiografías, Odontograma, Plan de
tratamiento y Trabajo realizado; specs 101, 102 y 104) y lista solo las **consultas de odontología general** de la web
(tipo 5). La web tiene además la **consulta de ortodoncia** (tipo 1) con secciones que la app nunca incluyó: **Historia
médica, Examen clínico, Examen intrabucal y Plan de pagos** (pedido del usuario, 2026-12-10). Su Plan de tratamiento y
su Trabajo realizado son los mismos que la app ya muestra.

Esta spec:
- hace que la app liste también las consultas de ortodoncia de la web, para **todos** los médicos de odontología;
- agrega a la app las **cuatro secciones nuevas**, en **solo lectura** (su escritura va en una spec posterior);
- permite editar las **cinco secciones de la 104** también desde una consulta de ortodoncia.

**Qué secciones ve cada médico lo decide su perfil HC de odontología (specs 106 y 107)**, no el perfil 1/2 de la web ni el
tipo de consulta (decisión del usuario, 2026-12-10). La web sigue siendo la **dueña de los datos** (constitución #2) y la
app no inventa respuestas que el médico no dio (constitución #3).

**Lo que se vio en la copia local de la web de odontología (igual a producción, decisión del 2026-11-20):**

- La consulta de ortodoncia de la web muestra: Historia médica, Examen clínico, Examen intrabucal, Odontograma,
  Radiografías, Plan de pagos, Plan de tratamiento y Trabajo realizado; la de odontología general: Alerta médica,
  Radiografías, Odontograma, Plan de tratamiento y Trabajo realizado. Las secciones son del paciente, no de la consulta.
- Existe en la web otro «Trabajo realizado» con fecha, texto e «Hito» (sin montos) que no se incluye en ninguna
  consulta: **no es parte de esta spec** (decisión del usuario, 2026-12-10).
- Historia médica, Examen clínico y Examen intrabucal se guardan **una sola vez por paciente** (cada guardado pisa el
  anterior y deja como referencia la consulta desde la que se guardó); la web toma la fila sin fijar un orden. Plan de
  pagos es una **lista de cuotas por paciente** que la web ordena solo por fecha y que, al regenerarse con menos cuotas,
  **borra** las que sobran.
- Las casillas de esas tres secciones son sí/no sin «sin cargar»: una casilla sin marcar no distingue «no» de «no se
  completó». La respuesta de «tratamiento médico» la web la guarda como `si` o `no` y solo marca la opción si el valor es
  exactamente ese.

Contenido de cada sección nueva en la web (lo que la app tiene que poder mostrar):

- **Historia médica**: «El paciente ha sufrido alguna vez:» con ocho casillas (Enfermedades sanguíneas, Problemas
  endócrinos, Accidentes faciales, Trastornos óseos, Herpes, Hepatitis, Fiebre reumática, Traumatismos dentarios); «El
  paciente ha estado en tratamiento médico durante los 2 últimos años:» SI / NO; «Medicación actual» (texto libre).
- **Examen clínico** («Examen extrabucal»): Estructura facial (Simétrica, Asimétrica); Tercio inferior (Normal,
  Aumentado, Disminuido); Competencia labial (Normal, No cierra, Con tensión); Línea media facial (Coincide, No
  coincide); Sonrisa gingival (No, Sí); Perfil (Cóncavo, Convexo, Recto); Surco mentolabial (Normal, Pronunciado, No
  existe); Surco nasolabial (Normal, Pronunciado, No existe); Nariz (Normal, Grande, Pequeña). Cada opción es una casilla.
- **Examen intrabucal**: Encías (Normal, Hipertrófica, Edematosa); Higiene oral (Buena, Regular, Deficiente); Líneas
  medias dentarias (Coinciden, No coinciden); Overjet (Normal, Aumentado, Disminuido); Overbite (Normal, Aumentado,
  Disminuido); Lateral derecho — Canina y Molar (Case I, Case II, Case III cada una); Lateral izquierdo — Canina y Molar
  (Case I, Case II, Case III cada una); Mordida (Abierta, Cruzada ant., Cruzada post.). Cada opción es una casilla.
- **Plan de pagos**: tabla de cuotas con Cuota (texto), Valor (monto con decimales), Descripción, Extra, Fecha y Pagado
  (sí/no).

## Usuarios

- **Médico con la HC `odontologia` habilitada** (con o sin agenda), vinculado en la web y con licencia vigente (reglas de
  la 102): ve sus consultas de los dos tipos y las secciones de su perfil (107).
- **Administrador**: arma los perfiles (106); no ve historias clínicas.
- **Secretaria**: no ve historias clínicas (sin cambios).

## Historias de usuario

- HU-1. Como odontólogo, quiero ver en la app todas mis consultas de la web con el paciente, también las de ortodoncia.
- HU-2. Como odontólogo con esas secciones en mi perfil, quiero ver la historia médica, el examen clínico y el examen
  intrabucal del paciente, para conocerlo sin abrir la web.
- HU-3. Como odontólogo, quiero ver el plan de pagos con qué cuotas están pagadas, para saber qué le corresponde abonar.
- HU-4. Como odontólogo, quiero editar el odontograma, las radiografías, el plan, el trabajo realizado y la alerta
  también desde una consulta de ortodoncia, como desde una de odontología general.
- HU-5. Como odontólogo sin señal o con la licencia vencida, quiero seguir viendo lo último que se trajo.
- HU-6. Como odontólogo, quiero que tocar un deudor me lleve a su última consulta, también si es de ortodoncia.

## Definiciones

- **Consulta de ortodoncia**: consulta de la web de tipo 1. **Consulta de odontología general**: de tipo 5.
- **Secciones nuevas**: Historia médica, Examen clínico, Examen intrabucal y Plan de pagos.
- **Secciones de la 104**: Alerta médica, Odontograma, Radiografías, Plan de tratamiento y Trabajo realizado (debe, haber y
  saldo).
- **Perfil del médico**: su perfil HC de odontología (106), con las secciones que ocultó para sí (107).
- **Bloque de ortodoncia**: la parte de la respuesta de la historia con las secciones nuevas (RF-2).
- **Sección sin cargar**: dentro de un bloque de ortodoncia, la web no tiene ninguna fila de esa sección para el paciente.
- **Consulta de referencia, envío, cola de envíos y sus estados**: como en la 104.
- **Vista sin consulta**: la vista de solo lectura de la 102 (RF-54 de la 102).
- **La web, la API, médico vinculado, cartera, vínculo del paciente, consulta de la web listada**: como en la 102, con el
  cambio de RF-20.

## Requisitos funcionales

### A. Lo que entrega y acepta la API de la web (comportamiento; se implementa fuera de este repo)

- RF-1: EL SISTEMA (la API) entrega, en la historia del paciente de la 102 (RF-10 de la 102) y para **cualquier** médico,
  las consultas de ortodoncia del médico con ese paciente (cerradas y en curso, con su fecha de creación y su estado, como
  las de la 102) junto con las de odontología general.
- RF-2: EL SISTEMA (la API) agrega a esa historia un **bloque de ortodoncia** con la historia médica, el examen clínico, el
  examen intrabucal y la lista de cuotas del plan de pagos del paciente, para cualquier médico; las reglas de acceso,
  cartera, licencia y límite de pedidos son las de la 102.
- RF-3: EL SISTEMA (la API) entrega, dentro del bloque, cada sección nueva con su id de la web, sus fechas de alta y de
  última modificación y su consulta de referencia (que puede venir vacía), o la marca explícita «sin cargar» si la web no
  tiene fila; nunca una fila inventada con todo en «no». «Sin bloque» (servidor viejo) y «sección sin cargar» son
  respuestas distintas.
- RF-4: EL SISTEMA (la API) entrega el valor de cada cuota con sus decimales tal como los guarda la web, y «pagado» como
  sí/no.
- RF-5: SI la web tiene más de una fila de historia médica, examen clínico o examen intrabucal para el mismo paciente,
  ENTONCES la API entrega la de **menor id** (DW-105-1).
- RF-6: EL SISTEMA (la API) no crea, modifica ni borra nada de las secciones nuevas ni de las consultas de ortodoncia (RF-7
  de la 102 sigue valiendo para la lectura).
- RF-7: EL SISTEMA (la API de escritura de la 104) acepta como consulta de referencia de un cambio de **Alerta médica,
  Odontograma, Radiografías, Plan de tratamiento o Trabajo realizado** una consulta de ortodoncia del médico con ese
  paciente, **sin condición de perfil**, con las mismas reglas, validaciones, respuestas, saldos y registro de envíos que
  para una consulta de odontología general.
- RF-8: EL SISTEMA (la API) no crea consultas de ortodoncia: el alta de consulta de la 104 sigue creando solo consultas de
  odontología general.
- RF-9: EL SISTEMA (la API) se publica con la lectura (RF-1 a RF-5), la escritura (RF-7) y la configuración de la 106
  **juntas**, en un mismo despliegue. SI aun así la lectura llega antes que la escritura, ENTONCES los cambios hechos desde
  una consulta de ortodoncia quedan en la app como un rechazo de la 104 («No se pudo enviar: <motivo de la web>», con
  «Reintentar» y «Descartar»), sin perder nada del dispositivo.

### B. Consultas de ortodoncia en la app

- RF-20: EL SISTEMA lista, para todo médico de odontología, sus consultas de la web con ese paciente de **los dos tipos**
  (odontología general y ortodoncia) más las creadas desde la app que esperan su alta (104, RF-14), todas juntas de la
  más reciente a la más antigua por su fecha de creación (dd/mm/aaaa, hora de Argentina); las de ortodoncia llevan la
  marca «Ortodoncia» y las que la web tiene en curso, «En curso». Las de otros médicos no se listan.
- RF-21: CUANDO el médico abre una consulta listada de cualquier tipo, EL SISTEMA muestra en la cabecera su fecha y las
  marcas «De la web», «Ortodoncia» y «En curso» que correspondan, y debajo las secciones del **perfil del médico** (107),
  en su orden y con sus nombres; el tipo de la consulta no cambia qué secciones se ven.
- RF-22: EL SISTEMA muestra las secciones nuevas siempre en **solo lectura** (sin editar, agregar ni borrar), con la
  etiqueta «Solo lectura» en su tarjeta, en cualquier consulta y en la vista sin consulta.
- RF-23: EL SISTEMA permite, dentro de cualquier consulta listada (también una de ortodoncia), las acciones de la 104 sobre
  las secciones de la 104 que estén en el perfil del médico, con esa consulta como consulta de referencia (RF-15 de la 104)
  y con el mismo envío diferido, estados, avisos, conflictos, reintentos, descarte y saldos de la 104. (Decisión del
  usuario, 2026-12-10)
- RF-24: EL SISTEMA muestra la cabecera de una consulta de ortodoncia como en cualquier consulta de odontología (104 RF-30
  y 107 RF-20 a RF-24: contador de envíos y lista de rechazados de secciones que no se ven), y no ofrece cerrar, anular ni
  continuar la consulta (RF-11 de la 104).
- RF-25: «Nueva consulta», el alta o completado de la ficha del paciente y el aviso de paciente sin ficha siguen como en
  la 104 para todos los médicos con perfil (RF-10, RF-70 a RF-79, RF-75b y RF-79b de la 104): crea siempre una consulta de
  odontología general, que muestra las secciones del perfil del médico, **también si su perfil no tiene ninguna sección
  editable** (107 RF-13). Para el médico **sin perfil**, «Nueva consulta» no crea nada (ni consulta ni ficha) y muestra el
  aviso, y sus consultas se ven sin secciones (107 RF-31, RF-32). (Decisión del usuario, 2026-12-10)

### C. Lo que se ve en las secciones nuevas

- RF-30: CUANDO el médico abre la HC de odontología de un paciente vinculado, EL SISTEMA trae las secciones nuevas y las
  consultas de ortodoncia junto con lo demás, en el mismo pedido de la 102 (sin pedidos extra por sección).
- RF-31: EL SISTEMA muestra las secciones nuevas como datos del **paciente**: lo mismo desde cualquier consulta listada y
  desde la vista sin consulta, **solo si están en el perfil del médico**; fuera del perfil no se muestran aunque el
  paciente tenga datos, ni si el médico las ocultó para sí (107 RF-11, RF-40, DW-107-1).
- RF-32: EL SISTEMA muestra en la Historia médica las ocho afecciones con su casilla marcada o no, la respuesta del
  tratamiento médico en los últimos 2 años y la medicación actual, con los textos de la web.
- RF-32b: EL SISTEMA marca «SI» solo si la web guardó exactamente `si`, y «NO» solo si guardó exactamente `no` (en
  minúscula y sin espacios), como la web; con cualquier otro valor (vacío, «Si», «SI», « no », u otro texto) no marca
  ninguna de las dos. (Decisión del usuario, 2026-12-10)
- RF-33: EL SISTEMA muestra en el Examen clínico y en el Examen intrabucal cada grupo con sus opciones y la casilla
  marcada o no, con los textos y el orden de la web (Contexto y objetivo).
- RF-34: EL SISTEMA muestra el Plan de pagos como una tabla con Cuota, Valor, Descripción, Extra, Fecha (dd/mm/aaaa) y
  Pagado, ordenada por fecha de la más vieja a la más nueva y, a igual fecha, por id de la web de menor a mayor (DW-105-2);
  las cuotas sin fecha van primero, como las ordenan la API y la web.
- RF-35: EL SISTEMA muestra el valor de cada cuota con dos decimales y coma decimal, con su signo, igual que los montos de
  la 102.
- RF-36: SI un bloque de ortodoncia trae una sección **sin cargar** y la app nunca tuvo datos de esa sección para el
  paciente, ENTONCES EL SISTEMA muestra «Sin datos cargados en la web» y no muestra casillas vacías ni un «NO» que la web
  no tiene.
- RF-36b: SI la historia llega **sin bloque** de ortodoncia (servidor viejo) y el perfil del médico incluye una sección
  nueva, ENTONCES EL SISTEMA muestra en esa tarjeta **lo último traído**: los datos, si alguna vez llegaron; «Sin datos
  cargados en la web», si la última respuesta **con** bloque la traía «sin cargar»; y «La web de odontología todavía no
  envía esta sección» **solo si el bloque nunca llegó** para ese paciente. (Cambio de requisitos del usuario,
  2026-12-11; coherente con RF-38c)
- RF-37: EL SISTEMA muestra las secciones de la 104 en una consulta de ortodoncia con los mismos datos, pantallas, orden y
  formatos que ya usa la app (102, 103 y 104), sin un «Trabajo realizado» con «Hito»; un cambio hecho desde una consulta
  de ortodoncia se ve igual desde las demás consultas del paciente.

### D. Lo que la web deja de mandar

- RF-38: SI un bloque completo y correcto ya no trae una cuota del plan de pagos, o una historia completa y correcta ya no
  trae una consulta de ortodoncia que antes traía, ENTONCES EL SISTEMA la conserva, la sigue mostrando en su lugar y la
  marca «Ya no figura en la web», como 102 RF-58; la marca se quita sola si vuelve a llegar.
- RF-38b: SI un bloque completo y correcto trae «sin cargar» una sección de una sola fila (Historia médica, Examen clínico
  o Examen intrabucal) que antes tenía datos, ENTONCES EL SISTEMA sigue mostrando los últimos datos traídos y marca la
  tarjeta entera con «Ya no figura en la web» (no muestra «Sin datos cargados en la web»); la marca se quita sola si la
  sección vuelve a llegar.
- RF-38c: EL SISTEMA no aplica RF-38 ni RF-38b cuando la historia llega sin bloque (servidor viejo): no marca ni borra
  nada (102, RF-57).
- RF-39: CUANDO una respuesta completa y correcta trae un valor distinto para un dato de las secciones nuevas ya traído,
  EL SISTEMA muestra el de la web (102, RF-59); un vacío o una respuesta con error nunca reemplaza lo ya traído (102,
  RF-57). **Excepción (cambio del 2026-12-12, spec 108 RF-16b):** una fila completa y válida del bloque `ortodoncia`
  (Historia médica, Examen clínico, Examen intrabucal o una cuota del Plan de pagos) reemplaza sus textos **aunque vengan
  vacíos** («la web manda»); «un vacío no pisa» sigue valiendo para errores, filas que no se entienden, respuestas sin
  bloque y claves que no vinieron.
- RF-40: SI la HC no se pudo leer (sin señal, error del servidor, licencia vencida, paciente sin vincular), ENTONCES EL
  SISTEMA muestra los motivos de la 102 y, en las consultas de ortodoncia y las secciones nuevas, lo último que se trajo;
  nunca muestra «Sin datos cargados en la web» por un error.

### E. Deudores (103)

- RF-41: CUANDO el médico toca un deudor, EL SISTEMA abre la **última consulta** del paciente entre todas las que la HC
  lista para él (RF-20: los dos tipos y las que esperan su alta), por fecha de creación, con las secciones de su perfil
  (el Trabajo realizado editable si está en su perfil, RF-23; si no está, la consulta se abre sin él). La lista de
  Deudores no depende del perfil (103).
- RF-42: SI el paciente no tiene ninguna consulta listada para ese médico, ENTONCES EL SISTEMA sigue la 103 (RF-31 de la
  103: abre la HC del paciente; tocar un deudor nunca crea una consulta ni escribe nada).

### F. Lo que esta spec reemplaza de la 102, la 103 y la 104

| RF anterior | Decía | Pasa a ser |
|---|---|---|
| 102 RF-41 | Solo se listan las consultas de odontología general del médico; las de ortodoncia no | Se listan las de los dos tipos, para todos los médicos; las de ortodoncia con «Ortodoncia» (RF-20) |
| 102 RF-41b, RF-42 y RF-54 | La consulta y la vista sin consulta muestran las cinco secciones | Muestran las secciones del perfil del médico (107 RF-10; RF-21) |
| 104 RF-15 | La consulta de referencia es una consulta de odontología general listada | También una consulta de ortodoncia listada (RF-7, RF-23) |
| 103 RF-30 | El tap abre la última consulta listada (sin las de ortodoncia) | Incluye las de ortodoncia (RF-41) |
| 103, caso límite «filas solo en ortodoncia → HC» | Abre la HC del paciente porque no hay consulta listada | Abre la consulta de ortodoncia más reciente (RF-41) |
| 102 RF-7 | La API no escribe nada clínico (ya ampliado por la 104) | Además acepta la consulta de ortodoncia como referencia (RF-7) |

La 104 RF-10, RF-70 a RF-79, RF-75b y RF-79b y la 103 RF-31 **no cambian**.

## Diferencias deliberadas con la web

- DW-105-1: con varias filas de historia médica o de un examen para el mismo paciente, la web toma una sin orden fijo; la
  app muestra la de menor id (RF-5).
- DW-105-2: a igual fecha, la web no fija el orden de las cuotas; la app las ordena por id (RF-34).
- DW-105-3: la web muestra las secciones según el perfil 1/2 de su usuario y el tipo de consulta; la app, según el perfil
  HC de la 106 y la 107 (en cualquier tipo de consulta).

## Requisitos no funcionales

- RNF-1: Sin conexión, EL SISTEMA muestra lo último traído (consultas de ortodoncia y secciones nuevas) desde la caché del
  dispositivo, como la 102, con la configuración guardada del médico (107, RF-2); lo leído no queda pendiente de envío.
  Los cambios hechos sin señal desde una consulta de ortodoncia quedan en la cola de la 104.
- RNF-2: Funciona igual en web, Android e iOS.
- RNF-3: Sin cambios para pediatría, la HC general ni las demás especialidades.
- RNF-4: **Sin migración de la base local** ni dependencias nuevas, salvo aprobación del usuario.
- RNF-5: Sin migraciones en la base de la web por esta spec (la de la 106 es aparte). Los cambios en la API de
  odontología son: (a) ampliar la lectura (RF-1 a RF-5) y (b) que la escritura de la 104 acepte una consulta de
  ortodoncia como referencia (RF-7), sin nuevos pedidos de escritura. Se hacen en la copia local del Laravel de
  odontología (copia A, rama de la API), sin push y sin tocar producción (autorización del usuario, 2026-12-10), y van a
  producción juntos y con la 106 (RF-9), solo con aprobación aparte. La app de la 105 se publica junto con la de la 106 y
  la 107.
- RNF-6: Repo público: sin datos reales de pacientes ni tokens en tests, fixtures ni documentación.
- RNF-7: Ningún volcado de base de datos de la web entra en un commit: **antes de cualquier commit en la copia A** se
  agregan los volcados `.sql` de su carpeta de base de datos al `.gitignore` local de esa copia (sin push). Su contenido
  no se lee, no se cita ni se copia. (Decisión del usuario, 2026-12-10)

## Riesgos

- R-1: Un médico que hasta hoy solo veía consultas de odontología general empieza a ver sus consultas de ortodoncia (si
  tiene) mezcladas en la lista; las distingue la marca «Ortodoncia».
- R-2: Si la escritura de RF-7 no llega a producción junto con la lectura, los cambios desde una consulta de ortodoncia
  quedan rechazados (RF-9).
- Los riesgos del perfil 1 por defecto y del médico de prueba pasan a la 106 (R-1, R-2 de la 106); el de la alerta no
  visible fuera del perfil, a la 107 (R-1 de la 107).

## Casos límite

- Paciente con historia médica cargada desde la consulta de ortodoncia de otro médico: se ve igual (es del paciente) si
  la sección está en el perfil del médico; si no está, no se ve (107 RF-11); la consulta del otro médico no se lista.
- Perfil sin Alerta médica (por ejemplo «Ortodoncia») y paciente con alerta en la web: la alerta no se ve en ninguna
  consulta, tampoco en una de odontología general (107 RF-11, R-1 de la 107).
- Sección nueva fuera del perfil que la web deja de mandar: no se ve, tampoco su marca «Ya no figura en la web» (RF-38,
  RF-38b); si vuelve al perfil, se ve con la marca que corresponda.
- Deudor abierto por un médico cuyo perfil no tiene Trabajo realizado: la consulta se abre sin esa sección (RF-41).
- Cambio hecho desde una consulta de ortodoncia en una sección que después sale del perfil y la web lo rechaza: se
  resuelve desde el contador de la cabecera (107, RF-21).
- Perfil con solo secciones nuevas (todas de solo lectura): «Nueva consulta» crea igual la consulta (107 RF-13, RF-25).
- Médico con consultas de los dos tipos con el mismo paciente: todas en una lista, por fecha; todas muestran las mismas
  secciones (las de su perfil).
- Perfil con Alerta médica abierto desde una consulta de ortodoncia: la alerta se edita y su consulta de referencia pasa
  a esa consulta de ortodoncia (104, RF-20).
- Trabajo realizado editado desde una consulta de ortodoncia: la consulta de referencia de la fila pasa a esa consulta
  (104, RF-25); los saldos se recalculan igual.
- Consulta de ortodoncia «En curso» en la web: se edita igual que una de odontología general en curso en la 104.
- Dos dispositivos cambian la misma sección: conflicto y «Enviar igual» como en la 104.
- Servidor viejo (sin bloque ni consultas de ortodoncia): la lista sigue como hoy y las tarjetas nuevas siguen RF-36b.
- API de producción vuelta atrás con la app publicada (el bloque llegó antes y ahora no): cada tarjeta sigue con lo
  último traído, incluido «Sin datos cargados en la web» si así había llegado; no pasa a «La web de odontología todavía
  no envía esta sección» (RF-36b).
- Casillas contradictorias (por ejemplo «Simétrica» y «Asimétrica» a la vez): se muestran las dos marcadas, sin corregir.
- Sección con fila pero todas las casillas sin marcar: se muestran las casillas sin marcar, no «Sin datos cargados en la
  web».
- Tratamiento médico guardado como «Si» o con espacios: no se marca ninguna opción (RF-32b).
- Consulta de referencia de una sección vacía, de otro médico o de otro tipo: la sección se muestra igual.
- Plan de pagos con cuotas de igual fecha, valor 0 o descripción y extra vacíos: se muestran tal cual, a igual fecha por id.
- Cuota con valor negativo (la web no lo impide): se muestra con su signo (RF-35).
- Plan de pagos regenerado en la web con menos cuotas: las que faltan quedan con «Ya no figura en la web» (RF-38).
- Historia médica borrada en la web: la tarjeta sigue con los últimos datos y «Ya no figura en la web» (RF-38b).
- Medicación actual muy larga o con saltos de línea: se muestra completa, con sus saltos.
- Deudor con filas solo en consultas de ortodoncia del médico: el tap abre la consulta de ortodoncia más reciente (RF-41).
- Paciente sin ficha: como la 104 (RF-79b): HC vacía sin aviso; «Nueva consulta» crea la ficha y la consulta.

## Fuera de alcance

- **La escritura** de las secciones nuevas (Historia médica, Examen clínico, Examen intrabucal y Plan de pagos: crear,
  editar, borrar, marcar cuotas pagadas, generar el plan de pagos): spec posterior.
- Crear consultas de ortodoncia desde la app.
- Perfiles HC, catálogo, panel del administrador y asignación (spec 106); configuración del médico, armado por perfil,
  ocultar secciones, contador y médico sin perfil (spec 107).
- El «Trabajo realizado» con «Hito» y sin montos de la web (decisión del usuario, 2026-12-10).
- «Análisis radiográfico», «Conductas», la consulta con foto, pendientes, resumen e interconsultores.
- Corregir datos inconsistentes de la web (casillas contradictorias, filas repetidas).
- Llevar la API ampliada a producción (aprobación aparte).

## Criterios de finalización

- Un médico de odontología abre la HC de un paciente vinculado en web, Android e iOS y ve sus consultas de los dos tipos,
  las de ortodoncia con «Ortodoncia»; dentro de cualquiera, las secciones de su perfil (107) con los mismos datos que la
  web (comparado a mano contra la copia local): las nuevas en solo lectura y las de la 104 editables, con los cambios
  llegando a la web con esa consulta como referencia (también una de ortodoncia).
- «Nueva consulta», el alta de ficha y Deudores sin consultas funcionan como en la 104 y la 103.
- Un paciente sin las secciones nuevas cargadas muestra «Sin datos cargados en la web»; con la API caída, lo último
  traído y el motivo.
- Tests en verde de:
  - listado y orden de consultas con los dos tipos y la marca «Ortodoncia»; secciones según el perfil en cualquier tipo;
  - lectura: «sin bloque» vs. «sin cargar» vs. fila con casillas sin marcar, `si`/`no` exactos, orden y formato del plan
    de pagos, lo que la web deja de mandar (cuota, consulta, sección de una fila);
  - escritura: consulta de ortodoncia como referencia de las cinco secciones de la 104, rechazo si la escritura no está
    desplegada (RF-9), y el contador de la cabecera de una consulta de ortodoncia con los envíos de secciones fuera del
    perfil (RF-24);
  - sin conexión: consultas de ortodoncia y secciones nuevas con lo último traído;
  - Deudores: el tap abre la consulta más reciente de los dos tipos (RF-41).
- La API de la copia local entrega lo nuevo sin escribir nada al leer (base igual antes y después, salvo las tablas de
  perfiles de la 106, donde la asignación automática puede escribir en el primer pedido de un médico, 106 RF-43) y acepta escrituras
  con consulta de ortodoncia como referencia (probado contra la copia local y limpiado después, como en la 104).
- El `.gitignore` de la copia A excluye los volcados `.sql` antes de cualquier commit allí (RNF-7).
- Sin migraciones ni dependencias nuevas sin aprobación.

## Notas para el plan

- Tamaño estimado: 10 a 12 tareas (servidor: lectura y escritura de la API; app: lectura, listado, secciones nuevas,
  escritura desde ortodoncia, Deudores). Si el plan pasa de 10 tareas, se separa en dos tandas o specs: **servidor**
  (API de odontología) y **app**.

## Dudas abiertas

Ninguna.

Historial de decisiones:

- 2026-12-10 (usuario, primera pasada): las secciones nuevas son las de la consulta de ortodoncia; se listan las
  consultas de ortodoncia; «Plan de tratamiento» y «Trabajo realizado» son los que la app ya muestra, no el de «Hito»;
  orden de la web; se autoriza ampliar la API de odontología (copia local, sin push ni producción).
- 2026-12-10 (usuario, segunda pasada): las secciones de la 104 se editan desde una consulta de ortodoncia (amplía la
  escritura de la 104); las cuatro nuevas siguen en solo lectura.
- 2026-12-10 (usuario, corrección tras la QA del reviewer): «tratamiento médico» solo `si`/`no` exactos (RF-32b); volcados
  `.sql` al `.gitignore` de la copia A antes de cualquier commit (RNF-7); paciente sin ficha como la 104 RF-79b. El
  planificador fijó: «sin bloque» vs. «sin cargar» (RF-3, RF-36, RF-36b); lo que la web deja de mandar (RF-38 a RF-38c);
  menor id (DW-105-1) y orden por id (DW-105-2); despliegue conjunto (RF-9); tabla de reemplazos.
- 2026-12-10 (usuario, cambio de requisitos «Perfiles HC como en clínica»): qué secciones ve cada médico lo decide su
  perfil HC de odontología (**spec 106**, de la que esta depende), no el perfil 1/2 de la web ni el tipo de consulta; la
  app lista las consultas de los dos tipos para todos; «Nueva consulta» crea siempre una consulta tipo 5 como la 104 y el
  alta/completado de ficha vuelve a ser como la 104 para todos; catálogo de 9 secciones; las cinco de la 104 se editan
  desde cualquier consulta listada, también una de ortodoncia, sin condición de perfil (RF-7). **Quedan sin efecto**: la
  definición de «ortodoncista», el perfil 1/2 en la API y el perfil guardado en preferencias (antes RF-1 y RF-11 a RF-15),
  la visibilidad por perfil (antes RF-20, RF-21, RF-25, RF-26), «Nueva consulta» del ortodoncista y su vista sin
  consulta (antes RF-27 a RF-29b), Deudores del ortodoncista (antes RF-41 a RF-43), el orden fijo de las tarjetas (antes
  RF-22) y los riesgos R-1/R-2 del perfil 1 (pasan a la 106). Se renumeraron los RF.
- 2026-12-10 (usuario, Q1 de la 106, hoy en la 107): los datos de secciones que no están en el perfil del médico **no se
  muestran** (107 RF-11, DW-107-1, diferencia deliberada con clínica); se ajustaron RF-31, RF-41 y los casos límite
  (alerta no visible, «Ya no figura en la web», Deudores).
- 2026-12-10 (usuario, Q2 de la 106, hoy en la 107): los envíos rechazados o en conflicto de secciones fuera del perfil se
  resuelven desde el contador de la cabecera (107 RF-21); se ajustaron RF-24, un caso límite y los criterios.
- 2026-12-10 (usuario, tras la QA del reviewer de la 105/106): la 106 se divide en 106 (servidor y panel) y **107** (lo que
  ve el médico); esta spec depende de las dos; las referencias a la 106 pasan a la 107 donde corresponde (secciones fuera
  del perfil, contador, configuración guardada); RF-24 remite a la cabecera «como en cualquier consulta (107)»; un perfil
  sin secciones editables crea igual la consulta (RF-25, A2); ocultar secciones por médico (107) también vale acá (RF-31).
- 2026-12-10 (usuario, Q1 y Q2 de la 107): el médico sin perfil ve sus consultas sin secciones y «Nueva consulta» no
  crea nada; se ajustó RF-25.
- 2026-12-10 (planificador, QA final del reviewer): referencias del historial a la 107; criterio de la API «salvo las
  tablas de perfiles de la 106»; nota de tamaño para el plan.
- 2026-12-11 (usuario, cambio de requisitos tras la validación del reviewer): RF-36b pasa a «se mantiene lo último
  traído»: «La web de odontología todavía no envía esta sección» solo si el bloque nunca llegó para el paciente; si llegó
  y decía «sin cargar», sigue «Sin datos cargados en la web» aunque después responda un servidor viejo (coherente con
  RF-38c). Se cambia la spec, no el código (el código ya lo hace). RF-34 aclara que las cuotas sin fecha van primero.
- 2026-12-12 (usuario, cambio de requisitos durante la 108): «la web manda» en las cuatro secciones de ortodoncia: una
  fila completa y válida del bloque reemplaza los textos aunque vengan vacíos (excepción a RF-39 / 102 RF-57; detalle en
  108 RF-16b). Motivo: con la escritura de la 108, guardar la historia médica entera reenviaba un texto que la web había
  vaciado.
- Número 105 confirmado libre en todas las ramas por el reviewer (2026-12-10).
