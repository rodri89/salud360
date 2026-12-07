# Spec 101 — HC de odontología: pantallas (primera entrega, guardado en el dispositivo)

Estado: aprobada (2026-11-19)

## Contexto y objetivo

La historia clínica de odontología vive hoy en una web Laravel propia (repo `rodri89/hc_odontologia`). Se migra a
Salud 360 en tres entregas:

1. **Esta spec (101)**: las pantallas de la HC de odontología en la app, con lo que carga el médico guardado en la
   base del dispositivo (como las especialidades declarativas). No habla con ningún servidor.
2. Spec posterior (102): lectura desde la web (API nueva en el Laravel de odontología).
3. Spec de escritura (posterior; la 103 pasó a ser Deudores): escritura hacia la web (rutas y controlador Salud 360 en el Laravel de odontología, como
   pediatría y clínica).

Las secciones a migrar, por pedido del usuario, son **Alerta Médica, Radiografías, Odontograma, Plan de Tratamiento y
Trabajo Realizado**. Coinciden exactamente con las de la consulta de odontología general de la web (la que crea el
médico de perfil «odontología», tipo de consulta 5). La entrada de menú **Deudores** también se migra, pero al final y
en otra spec: no está en el repo y el usuario va a proveer el código de producción.

Se replican «tal cual» la web en campos, textos, listas, estados y acciones, con el estilo visual de la app (como se
hizo con pediatría y clínica). Las únicas diferencias son las de «Diferencias deliberadas con la web».

**Hallazgo clave de la web:** las cinco secciones son **del paciente, no de la consulta**. La web guarda en cada dato
una consulta de referencia, pero siempre muestra y edita todo lo del paciente: hay un solo odontograma y una sola
alerta por paciente, y las radiografías, el plan de tratamiento y el trabajo realizado son listas del paciente que se
ven iguales desde cualquier consulta. La web identifica esos datos solo por paciente, no por médico.

**Referencia:** la rama `main` del repo (un solo commit, 2026-09-07). El usuario confirmó el 2026-11-19 que las cinco
pantallas de producción son iguales a las del repo. El repo sí está atrasado en otras cosas que no afectan a esta spec
(la columna de saldo y las tablas de alerta médica y radiografías no tienen migración en el repo, y Deudores no existe):
se tienen en cuenta en la 102 (lectura), en la de escritura y en la de Deudores (103).

**Licencia:** la HC de odontología lleva licencia como pediatría (la licencia del médico vive en la base de odontología
y la informa su servidor). Como esta entrega no habla con ningún servidor, el control real se activa en la spec 102; acá
no se bloquea por licencia (RF-9).

## Usuarios

- **Médico con la HC `odontologia` habilitada** (con o sin agenda): único usuario de estas pantallas. La habilitación la
  decide el administrador en turnos («Historias clínicas Salud 360», ya disponible); la app no la deduce de la
  especialidad.
- **Secretaria**: no ve historias clínicas (decisión del 2026-11-09); no ve estas pantallas.
- **Administrador**: no usa la HC; solo habilita el código en turnos.

## Historias de usuario

- HU-1. Como odontólogo, quiero abrir la HC de odontología de un paciente y ver sus datos y las cinco secciones de la
  web, para atenderlo desde la app igual que en la web.
- HU-2. Como odontólogo, quiero marcar una alerta médica con su descripción, para tenerla a la vista en cada consulta.
- HU-3. Como odontólogo, quiero subir, ver en grande y borrar radiografías del paciente.
- HU-4. Como odontólogo, quiero marcar el odontograma (caras por color, cruces, tildes y anotaciones por pieza) de
  adultos y de niños, con el tiempo estimado y el plan de tratamiento en texto.
- HU-5. Como odontólogo, quiero una lista de trabajos a realizar con fecha y casilla de completado.
- HU-6. Como odontólogo, quiero registrar los trabajos realizados con debe, haber y saldo acumulado, para saber cuánto
  me debe el paciente.
- HU-7. Como odontólogo, quiero que todo lo cargado quede guardado en el dispositivo aunque no haya señal.

## Definiciones

- **Pieza**: diente identificado con la numeración FDI de la web. Permanentes (adultos): 11–18, 21–28, 31–38, 41–48.
  Temporales (niños): 51–55, 61–65, 71–75, 81–85.
- **Diagrama de la pieza**: un cuadrado dividido por sus dos diagonales en cuatro triángulos —**superior, inferior,
  izquierda y derecha**— y un **centro** circular de diámetro igual a 3/10 del lado, en el medio. Son posiciones
  visuales del dibujo (la web no las nombra como vestibular, mesial, etc.). A estas cinco zonas se las llama **caras**.
- **Color de cara**: uno de tres valores, en ciclo: **blanco** (sin marcar, `#FFFFFF`), **azul** (`#1976D2`) y **rojo**
  (`#D32F2F`), los mismos de la web.
- **Cruz**: aspa de dos trazos diagonales dibujada encima del diagrama, como en la web: cada trazo va de 1/5 a 4/5 del
  lado en ambos ejes (no llega a las esquinas) y tiene un grosor de 1/5 del lado; el cruce de los trazos tapa el centro.
  Tres estados en ciclo: **sin cruz**, **cruz roja** (`#D32F2F`) y **cruz negra**.
- **Casillero de la pieza**: recuadro asociado a cada pieza con un texto de hasta 2 caracteres y un **tilde** verde (✓)
  que se prende o apaga.
- **Saldo**: acumulado del trabajo realizado del paciente: saldo de la fila anterior + debe − haber; la primera fila
  parte de 0. Positivo = el paciente debe; negativo = saldo a favor.
- **Consulta de referencia**: la consulta que queda asociada a un dato de las cinco secciones (ver RF-6).
- **Hoy**: la fecha local del dispositivo al momento de la acción.
- **Aviso breve**: mensaje temporal de la app (el equivalente del «snackbar» de la web) que desaparece solo.

## Requisitos funcionales

### Acceso y estructura

- RF-1: EL SISTEMA ofrece la historia clínica «Odontología» (código `odontologia`) solo al médico que la tiene
  habilitada según turnos, junto con las demás HC que tenga habilitadas.
- RF-2: SI quien abre la ficha del paciente es una secretaria o un administrador, ENTONCES EL SISTEMA no muestra la HC de
  odontología.
- RF-3: CUANDO el médico abre una consulta de odontología, EL SISTEMA muestra un único tipo de consulta, «Consulta», con
  la pestaña de datos del paciente común a las HC de la app y, debajo, las secciones en este orden y con estos títulos:
  «Alerta Médica», «Radiografías», «Odontograma», «Plan de Tratamiento» y «Trabajo Realizado».
- RF-4: EL SISTEMA muestra en los datos del paciente, al menos, los que muestra la web: DNI, nombre, apellido, fecha de
  nacimiento, edad en años (calculada con «hoy»), mail, localidad, domicilio, teléfono, obra social, número de afiliado
  y plan.
- RF-5: EL SISTEMA muestra cada sección como una tarjeta con su título que se abre y se cierra al tocar el título, y que
  empieza cerrada, como en la web.
- RF-6: EL SISTEMA guarda lo cargado en las cinco secciones **por paciente**: lo mismo se ve y se edita desde cualquier
  consulta de odontología del paciente y lo comparten todos los médicos con odontología que lo atienden en el
  dispositivo, como en la web. La consulta de referencia es, como en la web: para la alerta, la última consulta desde la
  que se guardó; para el odontograma, la consulta desde la que se guardó por primera vez (no cambia después); para cada
  radiografía y cada fila del plan y del trabajo realizado, la consulta desde la que se agregó.
- RF-6b: CUANDO el médico abre una consulta anterior de odontología (en curso o cerrada), EL SISTEMA le muestra las
  cinco secciones del paciente editables, igual que en una consulta nueva. **Diferencia con la web** (DW-6).
- RF-7: EL SISTEMA guarda lo cargado en la base del dispositivo, sin conexión, y lo conserva al cerrar y reabrir la app
  (en la web, al recargar la pestaña).
- RF-8: CUANDO el médico cambia un campo, una opción o una marca de «Alerta Médica» u «Odontograma», EL SISTEMA lo guarda
  solo, con el indicador de autoguardado de la app, sin botón «GUARDAR». **Diferencia con la web** (DW-7).
- RF-8b: CUANDO se confirma el guardado de uno o más cambios de «Alerta Médica» y pasan 2 segundos sin nuevos cambios en
  esa sección, EL SISTEMA muestra una sola vez el aviso breve «ALERTA MÉDICA GUARDADA»; con la misma regla, en
  «Odontograma» muestra «Odontograma guardado correctamente». Cambios separados por menos de 2 segundos dan un solo
  aviso; abrir o cerrar la sección sin cambiar nada no da aviso. (DW-7)
- RF-8c: SI falla el guardado de «Alerta Médica» u «Odontograma», ENTONCES EL SISTEMA muestra «Error al guardar» en el
  indicador de autoguardado de la cabecera de la consulta (en lugar de «Guardado» o «En edición») hasta el próximo
  guardado que salga bien, muestra además en «Alerta Médica» el aviso breve «ALERTA MÉDICA FALLO» (el texto de la web),
  y no muestra el aviso de guardado. (Cambio del 2026-11-19; DW-7)
- RF-9: MIENTRAS no exista la lectura desde el servidor de odontología (spec 102), EL SISTEMA no bloquea ni limita la HC
  de odontología por licencia.

### Consulta

- RF-70: CUANDO el médico elige «Nueva consulta» en la HC de odontología, EL SISTEMA crea la consulta en curso aunque
  después no se cargue nada (como la web); SI el paciente ya tiene una consulta de odontología en curso de ese médico,
  ENTONCES EL SISTEMA ofrece continuarla, como en las demás HC de la app.
- RF-71: EL SISTEMA cierra y anula la consulta de odontología como en las demás HC de la app; anular una consulta no
  borra nada de lo cargado en las cinco secciones, porque es del paciente.
- RF-72: EL SISTEMA lista las consultas anteriores de odontología con su fecha y tipo, como en las demás HC; al abrir
  una, los datos propios de esa consulta se ven como en las demás HC de la app y las cinco secciones muestran el estado
  actual del paciente (no el que tenían en esa fecha), editables según RF-6b.

### Alerta Médica

- RF-10: EL SISTEMA muestra en «Alerta Médica» la opción «Alerta:» con dos valores, «SI» y «NO», sin ninguno elegido
  mientras el médico no elija.
- RF-11: CUANDO la alerta está en «SI», EL SISTEMA muestra el campo de texto largo «Descripción de la alerta»
  (con la ayuda «Ingrese los detalles de la alerta médica...») y un ícono de advertencia rojo junto al título de la
  sección, visible aunque la tarjeta esté cerrada.
- RF-12: CUANDO la alerta pasa a «NO», EL SISTEMA oculta la descripción y el ícono, sin borrar el texto ya escrito (si
  vuelve a «SI», reaparece).
- RF-13: MIENTRAS la alerta no tenga valor elegido, EL SISTEMA no muestra el ícono ni la descripción y no guarda un «NO»
  que el médico no eligió.
- RF-14: EL SISTEMA muestra la alerta activa solo en su sección (el ícono del título de RF-11); no la muestra en el
  encabezado del paciente, en la lista de pacientes ni en otras pantallas, como la web.

### Radiografías

- RF-20: EL SISTEMA muestra en «Radiografías» un bloque «Subir Nueva Radiografía» con: «Título (opcional)» (ayuda
  «Ej: Radiografía Panorámica», hasta 255 caracteres), «Descripción (opcional)» (ayuda «Descripción de la radiografía»,
  hasta 1000 caracteres), «Seleccionar Imagen» con la leyenda «Formatos permitidos: JPG, JPEG, PNG. Tamaño máximo:
  10MB» y el botón «Subir Radiografía». Los campos de texto no aceptan más caracteres que esos máximos.
- RF-21: SI se toca «Subir Radiografía» sin imagen elegida, ENTONCES EL SISTEMA avisa «Por favor seleccione una imagen» y
  no agrega nada.
- RF-22: SI la imagen elegida no cumple alguna condición, ENTONCES EL SISTEMA no la agrega y muestra el aviso de la
  **primera** condición que falla, en este orden (el de la web):
  1. extensión distinta de jpg, jpeg o png (sin distinguir mayúsculas): «Error: El archivo debe ser JPG, JPEG o PNG.
     Extensión recibida: <extensión>»;
  2. más de 10 MB (10 485 760 bytes; exactamente ese tamaño se acepta): «Error: La imagen no puede ser mayor a 10MB.
     Tamaño actual: <MB>MB», con <MB> = bytes / 1 048 576 redondeado a 2 decimales y escrito como la web, sin ceros de
     relleno ni punto sobrante (por ejemplo «10MB», «10.5MB», «11.44MB»; separador decimal «.»). (Cambio del
     2026-11-19)
  3. contenido que no es una imagen JPEG o PNG: «Error: El archivo no es una imagen válida».
- RF-22b: SI en iOS (o en cualquier plataforma) la imagen llega en un formato no permitido, como HEIC, ENTONCES EL
  SISTEMA la rechaza según RF-22 (por ejemplo, «Extensión recibida: heic»), como la web; si el sistema operativo la
  entrega ya convertida a JPG, se acepta.
- RF-23: CUANDO se sube una radiografía válida, EL SISTEMA la agrega a la galería del paciente con la fecha y hora de
  carga, vacía el título, la descripción y la imagen elegida, y avisa «Radiografía subida correctamente».
- RF-23b: SI la radiografía no se puede guardar en el dispositivo (sin espacio, límite de almacenamiento del navegador
  superado u otro error), ENTONCES EL SISTEMA avisa «Error: No se pudo guardar la radiografía en el dispositivo», no la
  agrega a la galería y conserva el título, la descripción y la imagen elegida para reintentar.
- RF-24: EL SISTEMA muestra bajo el título «Radiografías del Paciente» todas las radiografías del paciente, de la más
  reciente a la más antigua, cada una con miniatura, título (si tiene), descripción (si tiene), fecha y hora de carga y
  un botón para eliminarla.
- RF-25: MIENTRAS el paciente no tenga radiografías, EL SISTEMA muestra «No hay radiografías cargadas para este
  paciente.».
- RF-26: CUANDO se toca una miniatura, EL SISTEMA muestra la imagen completa con su título (o «Radiografía» si no tiene)
  y su descripción.
- RF-27: CUANDO se toca eliminar, EL SISTEMA pregunta «¿Está seguro de eliminar esta radiografía?»; si se confirma, la
  quita de la galería y avisa «Radiografía eliminada»; si se cancela, no cambia nada. SI la baja falla, ENTONCES avisa
  «Error al eliminar radiografía» y la radiografía queda en la galería.
- RF-28: EL SISTEMA permite elegir la imagen desde los archivos del dispositivo en web, Android e iOS, y desde la galería
  en Android e iOS.
- RF-29: EL SISTEMA ofrece además sacar la radiografía con la cámara en Android e iOS solo si se puede sin dependencias
  nuevas; si no, la cámara queda fuera de esta entrega.

### Odontograma

- RF-30: EL SISTEMA muestra arriba del odontograma dos campos de texto: «Tiempo estimado» (ayuda «12 meses») y «Plan
  Tratamiento» (ayuda «Describa el plan de tratamiento»).
- RF-31: EL SISTEMA muestra dos odontogramas, siempre los dos y en este orden: **adultos** y **niños**, con la
  disposición de la web (de izquierda a derecha, con un espacio entre las dos mitades):
  - Adultos, arriba: 18 a 11 | 21 a 28; abajo: 48 a 41 | 31 a 38.
  - Niños, arriba: 55 a 51 | 61 a 65; abajo: 85 a 81 | 71 a 75.
- RF-32: EL SISTEMA muestra por cada pieza su número, su diagrama y su casillero; en las piezas de arriba el casillero va
  sobre el número y el número sobre el diagrama, y en las de abajo el diagrama va primero, después el número y después
  el casillero (en espejo, como en la web).
- RF-33: CUANDO se toca una cara que no está tapada por una cruz, EL SISTEMA cambia su color en el ciclo
  blanco → azul → rojo → blanco.
- RF-34: MIENTRAS la pieza no tiene cruz, CUANDO se mantiene presionado su centro durante 800 ms o más, EL SISTEMA pone
  la cruz roja, sin cambiar el color del centro. **Diferencia con la web** (DW-1).
- RF-35: MIENTRAS la pieza tiene cruz, CUANDO se toca sobre los trazos de la cruz, EL SISTEMA la avanza en el ciclo
  cruz roja → cruz negra → sin cruz; los toques fuera de los trazos siguen cambiando las caras (RF-33), y el centro,
  tapado por el cruce, no se puede tocar ni mantener presionado hasta quitar la cruz, como en la web.
- RF-36: CUANDO se toca el número de una pieza, EL SISTEMA prende o apaga el tilde verde de su casillero.
- RF-37: EL SISTEMA permite escribir en el casillero de cada pieza hasta 2 caracteres y los guarda y muestra tal cual se
  escribieron, sin pasarlos a mayúsculas, como la web.
- RF-38: EL SISTEMA guarda un solo odontograma por paciente (caras, cruces, tildes, casilleros, tiempo estimado y plan
  tratamiento): el mismo en todas sus consultas, sin historial de versiones, como la web.
- RF-39: MIENTRAS el paciente no tenga odontograma cargado, EL SISTEMA lo muestra todo en blanco, sin cruces, sin tildes
  y con los casilleros vacíos.
- RF-40: EL SISTEMA muestra cada diagrama y cada casillero al menos del tamaño que tienen en la web (40 × 40 px CSS) y,
  si el odontograma no entra a lo ancho de la pantalla, permite desplazarlo horizontalmente sin superponer piezas.
- RF-41: EL SISTEMA no muestra leyenda del significado de colores ni cruces, como la web.

### Plan de Tratamiento

- RF-50: EL SISTEMA muestra en «Plan de Tratamiento» el campo «Trabajo a realizar» (ayuda «Describa el trabajo a
  realizar») y el botón «Agregar».
- RF-51: SI se toca «Agregar» con el campo vacío o solo con espacios, ENTONCES EL SISTEMA avisa «Debe ingresar el trabajo
  a realizar» y no agrega nada.
- RF-52: CUANDO se agrega un trabajo, EL SISTEMA crea una fila con fecha = hoy, el texto escrito y «Completado» sin
  marcar, vacía el campo y avisa «TRABAJO AGREGADO».
- RF-53: EL SISTEMA muestra los trabajos del paciente en una tabla con las columnas «Fecha», «Trabajo a realizar»,
  «Completado» y «Acción», ordenada de la fecha más reciente a la más antigua y, a igual fecha, del más viejo al más
  nuevo (como la web al recargar); la tabla respeta ese orden en todo momento, también con la fila recién agregada.
  (DW-8)
- RF-54: CUANDO se cambia la fecha de una fila con el selector de fecha, EL SISTEMA guarda la nueva fecha, reubica la
  fila según RF-53 y avisa «FECHA ACTUALIZADA». (DW-5)
- RF-54b: SI se intenta dejar vacía la fecha de una fila, ENTONCES EL SISTEMA conserva la fecha anterior y no guarda
  nada. (DW-10)
- RF-55: CUANDO se marca o desmarca «Completado», EL SISTEMA guarda el estado de esa fila y avisa «TRABAJO MARCADO COMO
  COMPLETADO» o «TRABAJO MARCADO COMO PENDIENTE».
- RF-56: EL SISTEMA muestra en cada fila, junto al botón de eliminar, un botón con ícono de lápiz («Editar»); CUANDO se
  toca, abre el diálogo «Editar trabajo a realizar» con el campo «Trabajo a realizar» con el texto actual de la fila y
  los botones «Guardar» y «Cancelar». En el diálogo solo se edita el texto: la fecha y «Completado» se siguen cambiando
  desde la fila (RF-54, RF-55). (Cambio del 2026-11-20; DW-13)
- RF-56b: SI se toca «Guardar» con el campo vacío o solo con espacios, ENTONCES EL SISTEMA avisa «Debe ingresar el
  trabajo a realizar», no guarda nada y deja el diálogo abierto.
- RF-56c: CUANDO se toca «Guardar» con un texto distinto del guardado, EL SISTEMA guarda el texto nuevo sin cambiar la
  fecha, «Completado», la posición en la tabla ni la consulta de referencia de la fila, cierra el diálogo y avisa
  «TRABAJO ACTUALIZADO».
- RF-56d: SI falla el guardado de la edición, ENTONCES EL SISTEMA deja la fila como estaba, avisa «ERROR AL ACTUALIZAR
  TRABAJO» y deja el diálogo abierto con lo escrito.
- RF-57: CUANDO se toca eliminar en una fila, EL SISTEMA pregunta «¿Está seguro de eliminar este trabajo?»; si se
  confirma, la quita y avisa «TRABAJO ELIMINADO»; si se cancela, no cambia nada. (DW-3)
- RF-58: SI falla el guardado de una acción del plan, ENTONCES EL SISTEMA deja la tabla como estaba y avisa, con los
  textos de la web: «ERROR AL AGREGAR TRABAJO», «ERROR AL ACTUALIZAR FECHA», «ERROR AL ACTUALIZAR ESTADO» o «ERROR AL
  ELIMINAR».

### Trabajo Realizado

- RF-60: EL SISTEMA muestra en «Trabajo Realizado» los campos «Fecha» (con hoy por defecto), «Trabajo Realizado» (ayuda
  «Describa el trabajo realizado»), «Debe», «Haber», «Saldo» (solo lectura) y el botón «Agregar».
- RF-61: EL SISTEMA acepta en «Debe» y «Haber» solo números enteros mayores o iguales a 0, de hasta 8 dígitos; un campo
  vacío vale 0. Si se escribe o se pega algo que no cumple, el campo conserva el valor que tenía. (DW-9)
- RF-62: SI se toca «Agregar» con «Trabajo Realizado» vacío o solo con espacios, ENTONCES EL SISTEMA avisa «Debe ingresar
  el trabajo realizado» y no agrega nada.
- RF-62b: SI se toca «Agregar» con «Fecha» vacía, ENTONCES EL SISTEMA avisa «Debe ingresar la fecha» y no agrega nada.
  (DW-10)
- RF-62c: SI se toca «Agregar» con «Trabajo Realizado» y «Fecha» vacíos a la vez, ENTONCES EL SISTEMA muestra primero el
  aviso de RF-62 y después el de RF-62b, y no agrega nada. (Cambio del 2026-11-19)
- RF-63: CUANDO se agrega un trabajo, EL SISTEMA crea una fila con la fecha, el texto, el debe y el haber (también con
  debe y haber en 0, como la web), recalcula los saldos, vacía «Trabajo Realizado», «Debe» y «Haber» (la fecha queda
  como estaba) y avisa «TRABAJO AGREGADO».
- RF-64: EL SISTEMA calcula el saldo de cada fila como saldo de la fila anterior + debe − haber, recorriendo las filas
  del paciente por fecha ascendente y, a igual fecha, por orden de carga; la primera parte de 0. **Diferencia con la
  web** (DW-2).
- RF-65: EL SISTEMA muestra los trabajos del paciente en una tabla con las columnas «Fecha», «Trabajo Realizado»,
  «Debe», «Haber», «Saldo» y «Acción», en el orden de RF-64.
- RF-66: CUANDO se abre la sección o se agrega, edita (RF-69e) o elimina una fila, EL SISTEMA muestra en el campo «Saldo» el
  saldo de la última fila de la tabla, o 0 si no hay filas.
- RF-67: CUANDO cambia el contenido de «Debe» o de «Haber», EL SISTEMA muestra en el campo «Saldo» la diferencia
  debe − haber del contenido actual de los dos campos (vacío = 0), no el saldo resultante, como la web; si se borran los
  dos, muestra 0.
- RF-68: CUANDO se toca eliminar en una fila, EL SISTEMA pregunta «¿Está seguro de eliminar este trabajo?»; si se
  confirma, la quita, recalcula los saldos de las filas siguientes según RF-64 y avisa «TRABAJO ELIMINADO»; si se
  cancela, no cambia nada. (DW-3)
- RF-69: EL SISTEMA muestra debe, haber y saldo como números enteros, sin decimales ni separador de miles. Una fila ya
  agregada se edita según RF-69c a RF-69f y se elimina según RF-68. (Cambio del 2026-11-20: antes no se editaba, como
  en la web; DW-13)
- RF-69b: SI falla el guardado al agregar o eliminar, ENTONCES EL SISTEMA deja la tabla y el saldo como estaban y avisa
  «ERROR AL AGREGAR TRABAJO» o «ERROR AL ELIMINAR».
- RF-69c: EL SISTEMA muestra en cada fila, junto al botón de eliminar, un botón con ícono de lápiz («Editar»); CUANDO se
  toca, abre el diálogo «Editar trabajo realizado» con «Fecha», «Trabajo Realizado», «Debe» y «Haber» con los valores
  actuales de la fila y los botones «Guardar» y «Cancelar». (Cambio del 2026-11-20; DW-13)
- RF-69d: EL SISTEMA aplica a los campos del diálogo las mismas reglas que al agregar: «Debe» y «Haber» según RF-61, y
  SI al tocar «Guardar» el texto o la fecha están vacíos, ENTONCES avisa como RF-62 y RF-62b, en el orden de RF-62c,
  no guarda nada y deja el diálogo abierto.
- RF-69e: CUANDO se toca «Guardar» con algún cambio en fecha, texto, debe o haber, EL SISTEMA guarda los cuatro valores
  sin cambiar la consulta de referencia ni el orden de carga de la fila, cierra el diálogo, ubica la fila en su lugar
  según RF-64 (por la fecha nueva), recalcula todos los saldos, muestra en «Saldo» el saldo actual (salvo que se estén
  escribiendo montos en el formulario de alta) y avisa «TRABAJO ACTUALIZADO».
- RF-69f: SI falla el guardado de la edición, ENTONCES EL SISTEMA deja la tabla y los saldos como estaban, avisa «ERROR
  AL ACTUALIZAR TRABAJO» y deja el diálogo abierto con lo escrito.

### Edición de filas (Plan de Tratamiento y Trabajo Realizado)

- RF-76: CUANDO se toca «Cancelar» o se cierra el diálogo de edición sin «Guardar», EL SISTEMA lo cierra sin cambiar
  nada; CUANDO se toca «Guardar» sin ningún cambio respecto de lo guardado (en el plan, el mismo texto; en el trabajo
  realizado, la misma fecha, texto, debe y haber, con los montos comparados como números), EL SISTEMA cierra el diálogo
  sin guardar ni avisar. (Cambio del 2026-11-20)
- RF-77: SI al tocar «Guardar» la fila ya no existe (la eliminó otra pestaña, otra ventana u otro médico en el mismo
  dispositivo), ENTONCES EL SISTEMA no la vuelve a crear, cierra el diálogo, la quita de la tabla (recalculando los
  saldos en el trabajo realizado) y avisa «EL TRABAJO YA NO EXISTE». (Cambio del 2026-11-20)
- RF-78: MIENTRAS un diálogo de edición está abierto, EL SISTEMA no cambia lo escrito en él aunque la sección vuelva a
  leer la base (por ejemplo, al plegarla y desplegarla); lo que se guarda al tocar «Guardar» son solo los campos que el
  diálogo edita. (Cambio del 2026-11-20)

### Formato de fechas

- RF-75: EL SISTEMA muestra las fechas de estas secciones con el formato de la app, dd/mm/aaaa, y la fecha y hora de las
  radiografías como dd/mm/aaaa hh:mm (24 h). (DW-11)

## Diferencias deliberadas con la web

Todo lo demás replica la web tal cual. Estas son las únicas diferencias (la numeración salta DW-4, que se descartó):

- DW-1 (RF-34; planificador, aceptada por el usuario): en la web, al mantener presionado el centro de una pieza, además
  de poner la cruz cambia el color del centro (el clic que se dispara al soltar). En la app la pulsación larga solo pone
  la cruz.
- DW-2 (RF-64 y RF-68; planificador, aceptada por el usuario): en la web, al agregar un trabajo realizado el saldo se
  calcula sobre el último cargado (sin mirar la fecha), y recién al eliminar se recalcula por fecha. En la app los
  saldos siempre siguen el orden por fecha y orden de carga, también al agregar una fila con fecha anterior.
- DW-3 (RF-57 y RF-68; usuario): en la web eliminar un trabajo del plan o del trabajo realizado no pide confirmación;
  en la app sí, como en Radiografías.
- DW-5 (RF-54; planificador, aceptada por el usuario): en la web, al cambiar la fecha de un trabajo del plan la fila no
  se mueve hasta recargar; en la app se reubica en el momento.
- DW-6 (RF-6b; usuario): en la web las consultas previas son de solo lectura (un resumen; los formularios se ocultan) y
  en la app, por convención de la spec 001, las consultas anteriores también. En odontología las cinco secciones del
  paciente se editan desde cualquier consulta, anterior o cerrada.
- DW-7 (RF-8, RF-8b; usuario): en la web la alerta y el odontograma se guardan solo con el botón «GUARDAR». En la app se
  autoguardan y muestran los avisos de la web («ALERTA MÉDICA GUARDADA», «Odontograma guardado correctamente») una vez
  por tanda de cambios; si un autoguardado falla, la cabecera dice «Error al guardar» (RF-8c), algo que la web no
  tiene.
- DW-8 (RF-53; planificador, por decisión del usuario de resolver los hallazgos menores): en la web la fila nueva del
  plan aparece al final de la tabla hasta recargar; en la app la tabla siempre está en el orden de la web al recargar.
- DW-9 (RF-61; planificador, ídem): la web deja escribir negativos y decimales en Debe y Haber (trunca los decimales y
  guarda el negativo); la app solo acepta enteros de 0 en adelante, de hasta 8 dígitos (el tope de la columna de la web).
- DW-10 (RF-54b, RF-62b; planificador, ídem): en la web, dejar vacía la fecha de una fila del plan o agregar un trabajo
  realizado sin fecha falla en silencio; la app conserva la fecha anterior o avisa «Debe ingresar la fecha».
- DW-11 (RF-75; planificador, ídem): la web muestra las fechas como aaaa-mm-dd y aaaa-mm-dd hh:mm:ss; la app usa su
  formato habitual.
- DW-12 (planificador, ídem): la web muestra avisos al cargar las secciones («PLAN DE TRATAMIENTO CARGADO», «TRABAJOS
  REALIZADOS CARGADOS»); la app no, porque abrir una sección no es una acción del médico.
- DW-13 (RF-56 a RF-56d, RF-69c a RF-69f, RF-76 a RF-78; usuario, 2026-11-20): en la web las filas del plan y del
  trabajo realizado no se editan (solo se agregan y se eliminan; en el plan, además, se cambian fecha y completado). En
  la app se edita el texto de un trabajo del plan y la fecha, el texto, el debe y el haber de un trabajo realizado,
  desde un diálogo con «Guardar» y «Cancelar».

## Requisitos no funcionales

- RNF-1: Funciona igual en web, Android e iOS.
- RNF-2: Ningún dato de odontología cargado en esta entrega (textos, marcas, filas ni imágenes) sale del dispositivo:
  con conexión, mientras se cargan, editan y eliminan datos en las cinco secciones y durante los 2 minutos siguientes,
  la app no hace ningún pedido de red que contenga esos datos. Qué se envía y cuándo lo deciden la 102 y la spec de escritura; nada
  de lo cargado ahora puede salir por su cuenta cuando se agreguen.
  - Riesgo para el plan: la app ya tiene mecanismos genéricos de sincronización y de subida de adjuntos que toman como
    pendiente lo cargado localmente; el plan tiene que mostrar cómo se evita que estos datos salgan, hoy y al sumar la
    API, y cómo se prueba.
- RNF-3: Sin cambios en el esquema de la base local. Si el plan concluye que hace falta una migración, se para y se
  pregunta al usuario.
- RNF-4: Sin dependencias nuevas sin aprobación del usuario.
- RNF-5: Repo público: ni datos reales de pacientes ni imágenes reales en tests, ejemplos o docs.
- RNF-6: Interfaz, mensajes y textos en español, con el estilo visual de la app.

## Casos límite

- Paciente sin fecha de nacimiento: la edad queda vacía; no se inventa.
- Un paciente adulto también ve el odontograma de niños (y viceversa): la web muestra siempre los dos.
- Una cara puede tener color y la pieza cruz al mismo tiempo: se guardan las dos cosas por separado; al quitar la cruz,
  el centro conserva su color.
- Con cruz visible: un toque sobre los trazos avanza la cruz aunque debajo haya una cara; el centro no responde (RF-35).
- Mantener presionado el centro sin cruz: solo pone la cruz roja, no cambia el color del centro (RF-34, DW-1).
- Casillero: si se pega un texto de más de 2 caracteres, se conservan los 2 primeros (igual que la web).
- Imagen de exactamente 10 485 760 bytes: se acepta; un byte más, se rechaza con «Tamaño actual: 10MB» (redondeo de la
  web, RF-22); 11 010 048 bytes dicen «10.5MB» y 11 995 709 bytes, «11.44MB».
- Autoguardado de la alerta o del odontograma que falla: la cabecera dice «Error al guardar» hasta que un guardado salga
  bien (RF-8c).
- Trabajo realizado sin texto y sin fecha: primero el aviso del texto, después el de la fecha (RF-62c).
- Edición (cambio del 2026-11-20):
  - «Guardar» sin cambios, o con montos escritos distinto pero del mismo valor (por ejemplo «0» y vacío): no guarda ni
    avisa (RF-76).
  - Editar el texto de un trabajo del plan no cambia su fecha, su «Completado» ni su lugar en la tabla (RF-56c).
  - Cambiar la fecha de un trabajo realizado a una anterior o posterior: la fila se reubica y cambian los saldos desde la
    fecha más vieja de las dos; dos filas con la misma fecha siguen ordenadas por orden de carga, que no cambia al editar
    (RF-69e).
  - Editar debe o haber de una fila del medio: cambian su saldo y los de todas las siguientes (RF-69e).
  - La fila se eliminó en otra pestaña mientras el diálogo estaba abierto: al guardar, «EL TRABAJO YA NO EXISTE» y no
    se recrea (RF-77).
  - Otra pestaña cambió la misma fila mientras el diálogo estaba abierto: en el plan se guarda solo el texto (la fecha y
    «Completado» de la otra pestaña se respetan); en el trabajo realizado, los cuatro campos del diálogo pisan lo de la
    otra pestaña (queda lo último que se guardó) (RF-78).
  - Plegar y desplegar la sección con el diálogo abierto no cambia lo escrito en el diálogo (RF-78).
  - Editar desde una consulta anterior o cerrada: se puede (RF-6b); la consulta de referencia de la fila sigue siendo la
    del alta.
- Imagen con extensión no permitida y además de más de 10 MB: solo sale el aviso de la extensión (RF-22).
- Imagen con extensión permitida pero contenido que no es imagen: se rechaza con «El archivo no es una imagen válida».
- Foto HEIC elegida en iOS: se rechaza, salvo que el sistema la entregue convertida a JPG (RF-22b).
- Dispositivo sin espacio o navegador sin cuota al subir una radiografía: aviso de error y no se pierde lo escrito
  (RF-23b).
- Trabajo realizado cargado con fecha anterior a filas existentes: se ubica por fecha y se recalculan los saldos de las
  posteriores (RF-64, DW-2).
- Trabajo realizado con Debe 0 y Haber 0: se acepta (como la web) y la fila repite el saldo anterior.
- Haber mayor que el debe acumulado: saldo negativo, se muestra con signo menos.
- Debe o Haber con decimales, negativos, más de 8 dígitos o texto pegado: el campo no lo acepta y conserva su valor.
- Debe y Haber borrados después de escribirlos: «Saldo» muestra 0, como la web (RF-67).
- Fechas futuras (en el plan o en el trabajo realizado): se aceptan, como en la web.
- Fecha vacía: en el plan se conserva la anterior (RF-54b); en el trabajo realizado no se agrega (RF-62b).
- Plan de tratamiento: dos trabajos con la misma fecha se muestran del más viejo al más nuevo.
- Dos médicos con odontología atienden al mismo paciente en el mismo dispositivo: ven y editan los mismos datos
  (RF-6).
- Paciente duplicado (dos fichas con el mismo DNI): cada ficha tiene sus propios datos de odontología; no se unen.
- Dos pestañas o ventanas editando la misma sección del mismo paciente: queda lo último que se guardó; la otra ve el
  cambio al reabrir la sección o recargar. No se mezclan cambios.
- Consulta creada y dejada sin cargar nada: queda en curso como cualquier otra y se puede cerrar o anular (RF-70,
  RF-71); anularla no borra datos del paciente.
- Consulta anterior abierta: sus datos propios se ven como en las demás HC y las cinco secciones muestran el estado
  actual del paciente, editables (RF-6b, RF-72).
- Lo cargado en un dispositivo no aparece en la web ni en otro dispositivo hasta la spec de escritura, y la pantalla no lo
  avisa (decisión del usuario).
- Médico sin licencia vigente en la base de odontología: en esta entrega usa la HC igual (RF-9).
- Dos HC habilitadas (p. ej. odontología y otra): el médico elige cuál abrir, como hoy.

## Fuera de alcance

- Lectura desde la web de odontología (API nueva en su Laravel): spec 102.
- Escritura hacia la web (rutas, controlador Salud 360, subida de radiografías): spec de escritura (posterior a la 103,
  Deudores).
- **Deudores** (entrada del menú): spec 103, sobre la lectura de la 102.
- Cualquier cambio en el Laravel de odontología o en turnos.
- Las secciones de la consulta de **ortodoncia** de la web (perfil 1, tipo de consulta 1): Historia médica, Examen
  clínico, Examen intrabucal, Trabajo realizado con «Hito» y Plan de pagos (el Plan de pagos es de ortodoncia, no del
  Plan de Tratamiento).
- «Análisis radiográfico» (en la web es una tarjeta vacía que no se incluye en ninguna consulta).
- Consulta con foto / HC digitalizada, pendientes, resumen de consulta e interconsultores.
- El control de licencia (la HC lleva licencia, pero se activa en la spec 102).
- Pendientes para la 102:
  - Qué pasa con lo cargado en el dispositivo cuando llegue la lectura de la web (sin borrar nada sin preguntar).
  - Por DW-2, los saldos que calcula la app pueden no coincidir con el saldo que la web guarda en cada fila; la 102
    decide cuál se muestra.
- Pendiente para la spec de escritura (decisión del usuario, 2026-11-19; antes decía «la 103»): las cabeceras de las
  consultas de odontología quedan en el dispositivo marcadas como pendientes de envío, como en todas las HC; la spec de
  escritura decide cómo evitar que se creen solas en la web cuando se agregue el envío.
- Hallazgos para la spec de escritura (2026-11-20; no cambian los requisitos de esta spec): el usuario confirmó que la
  copia local del Laravel de odontología es igual a producción, y esa copia es más nueva que el repo de GitHub que se
  usó como referencia acá:
  - ya edita filas: el texto del Plan de Tratamiento y la fecha, texto, debe y haber del Trabajo Realizado (por eso DW-13
    ya no es una diferencia de función, sí de forma: la web edita con el mismo formulario de alta); al editar el Trabajo
    Realizado la web **cambia la consulta de referencia** de la fila a la consulta desde la que se editó (acá no cambia,
    RF-69e);
  - ya tiene la pantalla Deudores (pacientes de la cartera cuyo último saldo cargado es > 0);
  - las radiografías aceptan también **ZIP y RAR de hasta 50 MB** (las imágenes siguen hasta 10 MB), con el aviso «El
    archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: …» y «El archivo no puede ser mayor a <10MB|50MB>.
    Tamaño actual: …MB» (acá, RF-22, solo imágenes y los textos del repo).
- Leyenda del odontograma y avisos de alerta fuera de su sección (decisión del usuario: igual que la web).
- Migrar datos existentes de la web al dispositivo.

## Criterios de finalización

- Un médico con `odontologia` habilitada abre la HC de un paciente en web, Android e iOS y ve los datos del paciente y
  las cinco secciones con todos los campos, textos, estados y acciones de esta spec; la secretaria no la ve.
- Lo cargado sobrevive a cerrar y reabrir la app (y a recargar la web), sin conexión, y se ve igual desde otra consulta
  del mismo paciente, nueva, anterior o cerrada.
- Se comprobó RNF-2 observando el tráfico de red de la app.
- Tests en verde de las reglas de cálculo y validación (ciclos de color y cruz, largo del casillero, orden de las listas,
  saldos, validaciones de imagen, de montos y de fechas, momento de los avisos de autoguardado); prueba manual de los RF
  de interfaz con `devWeb` y en un teléfono.
- Sin migración de esquema ni dependencias nuevas (o aprobadas por el usuario).

## Dudas abiertas

Ninguna.

Historial de decisiones (2026-11-19):

- Primera pasada (11 dudas, usuario): ortodoncia y su Plan de pagos fuera; turnos ya habilita `odontologia`; la HC lleva
  licencia, con control desde la 102 (RF-9); edición desde consultas anteriores (RF-6b); confirmación al eliminar
  (DW-3); alerta solo en su sección (RF-14); cámara solo sin dependencias nuevas (RF-29); saldo mientras se escribe
  igual que la web (RF-67); sin aviso de «solo en el dispositivo»; sin leyenda (RF-41); producción igual al repo en las
  cinco pantallas.
- Segunda pasada (usuario): casillero igual que la web (RF-37; se descartó DW-4); DW-5 aceptada.
- Revisión QA (usuario): B1 → editable desde consultas anteriores (DW-6); B2 → autoguardado con avisos (RF-8b, DW-7);
  HEIC → rechazo como la web (RF-22b). Los hallazgos menores se resolvieron con la recomendación del planificador, por
  decisión del usuario: DW-8 a DW-12, RF-6 (consulta de referencia y datos compartidos entre médicos), RF-22, RF-20,
  RF-23b, RF-35, RF-54b, RF-58, RF-62b, RF-66, RF-67, RF-69b, RF-70 a RF-72, RF-75, RNF-2 reformulado (con el riesgo
  para el plan) y los casos límite nuevos.
- Cambio de requisitos con la spec aprobada (usuario, 2026-11-19): RF-22, el tamaño se escribe como la web (redondeo a
  2 decimales sin ceros de relleno); RF-8c, «Error al guardar» en la cabecera cuando falla un autoguardado de alerta u
  odontograma (DW-7); RF-62c nuevo, orden de los avisos con texto y fecha vacíos.
- Cambio de requisitos con la spec aprobada (usuario, 2026-11-20; pedido: «agrega la opcion de editar un plan de
  tratamiento y un trabajo realizado»): en el plan se edita el texto (RF-56 reescrito, RF-56b a RF-56d); en el trabajo
  realizado, fecha, texto, debe y haber con las mismas validaciones que al agregar y saldos recalculados (RF-69 y RF-66
  ajustados, RF-69c a RF-69f); comunes RF-76 a RF-78 (cancelar, guardar sin cambios, fila que ya no existe, diálogo
  abierto). Botón lápiz junto al tacho y diálogo con «Guardar» / «Cancelar». La consulta de referencia de la fila no
  cambia al editar. Diferencia con la web DW-13. Textos propuestos por el planificador: «Editar», «Editar trabajo a
  realizar», «Editar trabajo realizado», «TRABAJO ACTUALIZADO», «ERROR AL ACTUALIZAR TRABAJO», «EL TRABAJO YA NO EXISTE».
- Corrección de texto (usuario, 2026-11-20; sin cambiar requisitos): la 103 pasó a ser Deudores, así que las referencias a
  «la 103» como escritura dicen ahora «spec de escritura» (contexto, RNF-2, casos límite, fuera de alcance; también en
  `plan.md`). Se agregaron a «Fuera de alcance» los hallazgos de la copia local = producción para la spec de escritura
  (edición de filas con cambio de consulta de referencia, Deudores, radiografías ZIP/RAR de 50 MB).
