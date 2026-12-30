# Spec 010 — Colores e ícono del consultorio: el administrador los carga y la app se tiñe con ellos

Estado: aprobada (2026-12-23, decisiones D1 a D25). Renumerada de 009 a 010 el 2026-12-23 por decisión del usuario:
`origin/main` ya tiene `specs/009-pacientes-unicos-por-dni/`. El contenido aprobado no cambió. Ajustes de redacción del
mismo día (barra lateral en vez de barra superior; botón «Iniciar sesión»): ver «Cambios después de la aprobación».
**Cambio de requisitos aprobado por el usuario el 2026-12-28** (RF-54 a RF-67 y sus letras, con todas las «Decisiones
a confirmar»): editar el consultorio completo, columna «Id» y alta con ícono y colores. Está al final («Cambio aprobado:
editar el consultorio completo»), y los RF que reemplaza llevan una nota en su lugar. Estado de la implementación: T1 a
T12 hechas y aprobadas por el reviewer; falta la prueba manual de T13; los cambios de turnos de T1 a T3 ya están en
producción (merge `0f6518b` en `main` de turnosonlinebb). Las tareas del cambio son T14 a T22.

## Relación con otras specs

- **Reemplaza en parte a la 007**:
  - la segunda oración de su RF-44 («El estilo y la foto del consultorio no se piden ni se cambian»);
  - en su «Fuera de alcance», la foto y el estilo de un consultorio.
  Desde esta spec, la pestaña «Consultorios» lee y cambia en turnos el ícono y el estilo. El resto de la 007 sigue
  igual: nombre, dirección y teléfono siguen sin editarse. El «nada local» de la 007 significa «nada cambiado solo en
  el dispositivo»: guardar una copia de lo que informa turnos (para el tema y sin conexión) está permitido. La 007 lleva
  una nota que remite acá.
  [Cambiado por el cambio aprobado del 2026-12-28: nombre, dirección y teléfono de un consultorio activo también se
  editan en turnos (RF-56 a RF-61b); y el refresco de RF-30 los actualiza para médico y secretaria (RF-61f), como
  excepción a la RF-4 de la 007 solo para esos tres datos.]
- Usa la regla de vigencia del catálogo de la 007: lo de otro turnos no se muestra.

## Contexto y objetivo

El usuario pidió poder cargar desde la app los colores y el ícono de un consultorio, como ya se hace en la web de
turnosonlinebb, y que **la app se vea con ellos** para los usuarios de ese consultorio. También pidió que el login web
se vea ya con los colores del consultorio cuando se llega desde el sitio de ese consultorio (por ejemplo, Espacio
Moreno). Lo que se vio (2026-12-22 y 2026-12-23):

**En la web de turnos (pantalla «Admin Consultorios», solo el administrador, solo consultorios activos):**
- **Ícono («Foto»)**: se elige un archivo de imagen y se guarda **redimensionado a 300 × 300** (sin conservar la
  proporción). No hay control de tipo ni de tamaño. Cada subida guarda un archivo con nombre nuevo. Un consultorio sin
  ícono tiene la imagen por defecto de turnos. **Si se toca «Actualizar» sin elegir archivo, el consultorio se queda sin
  ícono** (error de la web que esta spec no replica).
- **Estilo («Configurar Estilos»)**: seis valores que la web guarda juntos:
  - Color primario (barra de navegación y pie), por defecto `#1a5276`.
  - Color secundario (cabecera), por defecto `#2e86c1`.
  - Color terciario (detalles), por defecto `#85c1e9`.
  - Color del título (texto de la cabecera), por defecto `#ffffff`.
  - Color del subtítulo, por defecto `#d4e6f1`.
  - Tipo de letra de la navegación, uno de siete: Arial, Helvetica, Times New Roman, Georgia, Verdana, Trebuchet MS,
    Segoe UI (Arial por defecto).
  Un consultorio nuevo no tiene estilo propio y usa el del sitio.
- **Dónde se ven**: en las páginas que ven los pacientes al pedir turno en ese consultorio.
- **Identificador del consultorio**: turnos solo tiene el id numérico. Su página «consultorio=<texto>» no usa un slug
  guardado: busca por coincidencia parcial del nombre o de la dirección, así que el mismo texto puede dar consultorios
  distintos. La API pública que usa el sitio de Espacio Moreno identifica al consultorio por id.
- **Qué es «publicado» hoy en turnos**: lo definen dos configuraciones de turnos.
  - La web pública de turnos lista los consultorios **activos**, salvo los que turnos configura como **ocultos en la
    web** (hoy, Espacio Moreno).
  - La API pública que usa Espacio Moreno publica solo los consultorios activos que turnos configura como **publicados
    en esa API**.
  - Esa API tiene hoy un límite de 60 lecturas por minuto por IP y deja llamarla desde el navegador solo a los dominios
    que turnos configura (Espacio Moreno y uno local de desarrollo).

**En la API de turnos para Salud 360:** ningún pedido deja cambiar el ícono ni el estilo. El catálogo común informa el
nombre del archivo del ícono pero no el estilo. El catálogo del administrador no informa ninguno de los dos. No hay una
forma de pedir el ícono del consultorio (la del médico sí existe), ni una pública que dé el estilo.

**En Salud 360:**
- El panel no muestra ni cambia el ícono ni el estilo.
- La app tiene un solo aspecto, en modo claro y en modo oscuro.
- La secretaria puede estar vinculada a varios consultorios.
- El médico tiene un consultorio principal, que puede faltar (turnos informa `0` si no tiene agenda), y puede atender en
  otros por sus horarios.

**Objetivo:**
1. Que el administrador vea y cambie desde la app el ícono y el estilo de cada consultorio activo, con el mismo efecto
   que en la web de turnos.
2. Que el médico y la secretaria vean la app con los colores y el ícono de su consultorio, también sin conexión.
3. Que el login web llegue ya tematizado desde el sitio del consultorio.

## Usuarios

- **Administrador**: ve el ícono y el estilo de todos los consultorios de turnos y cambia los de los **activos**. Ve la
  app con el estilo por defecto. [Desde el cambio aprobado del 2026-12-28: también cambia en turnos el nombre, la
  dirección y el teléfono de los activos, y carga ícono y colores en el alta.]
- **Médico**: ve la app con el tema de su consultorio principal; sin principal, con el estilo por defecto. No edita.
- **Secretaria**: con exactamente un consultorio vinculado **activo**, ve la app con el tema de ese; con varios activos,
  con el estilo por defecto. No edita.
- **Cualquiera que abra el login web** desde el link de un consultorio publicado, sin una sesión abierta: ve el login
  con el tema de ese consultorio.
- No depende de las historias clínicas habilitadas ni de tener agenda.

## Historias de usuario

- HU-1. Como administrador, quiero ver el ícono y los colores actuales de cada consultorio para saber cómo se ven en la
  web de turnos y en la app.
- HU-2. Como administrador, quiero subir, cambiar o quitar el ícono de un consultorio activo desde la app (web, Android o
  iOS) para no tener que entrar a la web de turnos.
- HU-3. Como administrador, quiero elegir los cinco colores y el tipo de letra de un consultorio activo, viendo cómo
  quedan antes de guardar, y poder volver al estilo por defecto.
- HU-4. Como médico o secretaria, quiero ver la app con los colores y el ícono de mi consultorio, también sin conexión.
- HU-5. Como usuario que llega desde el sitio de mi consultorio, quiero ver el login de Salud 360 con sus colores y su
  ícono, para que la entrada se vea como parte del sitio del consultorio. El tema es solo una cuestión de imagen, no una
  señal de seguridad: cualquiera puede armar un link con el id de un consultorio publicado, y el login exige las mismas
  credenciales con tema o sin él.

## Definiciones

- **Estilo del consultorio**: los cinco colores y el tipo de letra, guardados en turnos. Turnos puede informar el estilo
  de tres formas:
  - **sin estilo propio**: el estilo viene informado como nulo;
  - **estilo a medias**: vienen algunas de las seis claves;
  - **sin el dato**: el estilo ni siquiera viene (servidor viejo).
- **Formato de color válido**: seis dígitos hexadecimales, con o sin `#` adelante y sin distinguir mayúsculas (por
  ejemplo `#1A5276` o `1a5276`). Se guarda y se muestra como `#` seguido de seis dígitos en minúscula. Son inválidos los
  colores de tres dígitos, los nombres («red») y cualquier otra cosa.
- **Estilo por defecto de la app**: el aspecto actual de Salud 360, **claro u oscuro según el modo del dispositivo**. No
  son los valores por defecto de la web.
- **Valores por defecto del formulario**: los que muestra la web de turnos para un consultorio sin estilo propio. Son el
  punto de partida del editor.
- **Ícono del consultorio**: la imagen que turnos guarda como «foto» del consultorio.
  - **Sin ícono** = la imagen por defecto de turnos o ninguna.
  - **Versión del ícono** = el nombre del archivo que informa turnos. Cambia con cada subida y vuelve al de por defecto al
    quitarlo.
- **Tema de la app**: los colores y el ícono con que se dibuja la app para el usuario de la sesión. El tipo de letra
  **no** forma parte del tema: solo se ve en la web de turnos. Los colores del tema se aplican **solo en modo claro**; en
  modo oscuro se usa el oscuro de siempre, pero el ícono del consultorio se sigue mostrando.
- **Consultorio del tema**: el consultorio cuyo estilo e ícono se aplican al usuario de la sesión, según su rol en esa
  sesión (en turnos cada usuario tiene un solo rol):
  - médico: su consultorio principal; si turnos informa `0` o ninguno, no tiene;
  - secretaria: se cuentan solo sus consultorios vinculados **activos**, tal como los informa hoy turnos. Con
    exactamente uno, es ese. Con varios, no tiene. Con ninguno, mantiene el último que tuvo (RF-33) o, si nunca tuvo,
    no tiene;
  - administrador: nunca tiene.
  No depende de la pantalla ni del consultorio que el usuario esté mirando.
- **Consultorio recordado (solo web)**: el consultorio que la web guardó en el navegador al abrirse con el link de un
  consultorio. Decide el tema del login. Es del navegador, no del usuario: en un equipo compartido lo ve cualquiera que
  use ese navegador.
- **Consultorio publicado**: un consultorio **activo** que cumple al menos una de estas dos condiciones, con el mismo
  criterio que ya usa turnos (sin campos nuevos):
  - se lista en la web pública de turnos, porque no está configurado como oculto;
  - está configurado como publicado en la API pública.
- **Arranque con sesión guardada**: abrir la app con una sesión que quedó guardada. En la web, abrir o recargar la
  página. Volver la app al frente desde segundo plano **no** cuenta.
- **Id válido en el link**: solo dígitos, sin ceros a la izquierda, de 1 a 2147483647, y el parámetro aparece una sola
  vez.
- **Contraste insuficiente**: relación de contraste menor que 4,5:1 (fórmula de WCAG 2.x) entre un color de texto y el
  color sobre el que va.
- **Imagen válida para el ícono**: un archivo PNG o JPEG reconocido por su contenido (no por la extensión ni por el tipo
  que informa el sistema), de hasta 2 097 152 bytes (2 MB), que se puede abrir como imagen y mide como mucho 4096 píxeles
  de ancho y 4096 de alto.

## Requisitos funcionales

### Administrador: ver
- RF-1: CUANDO el administrador abre un consultorio en la pestaña «Consultorios», EL SISTEMA muestra su ícono actual (o
  «Sin ícono») y su estilo tal como lo tiene turnos: los cinco colores (muestra y código) y el tipo de letra.
- RF-2: SI turnos informa que el consultorio no tiene estilo propio, ENTONCES EL SISTEMA muestra los valores por defecto
  del formulario con la leyenda «Sin estilo propio (estilo por defecto)».
  [Reemplazado por RF-61c (cambio aprobado del 2026-12-28): el editor arranca con los colores iniciales de la app y la
  leyenda de RF-61c.]
- RF-3: SI turnos informa un estilo a medias, un color con formato inválido o un tipo de letra fuera de los siete,
  ENTONCES EL SISTEMA:
  - muestra, para cada campo faltante o inválido, el valor por defecto del formulario;
  - avisa nombrando los campos («Turnos no tiene un valor válido para: color terciario, tipo de letra»);
  - no cambia nada en turnos hasta que el administrador guarde.
  [Cambiado por RF-61d (cambio aprobado del 2026-12-28): cada campo faltante o inválido muestra su color inicial de la
  app; el aviso no cambia.]
- RF-4: SI turnos informa el ícono pero no se puede descargar (el archivo no está en turnos o la descarga falla),
  ENTONCES EL SISTEMA muestra «No se pudo cargar el ícono» (distinto de «Sin ícono») y, si hay una copia guardada, la
  muestra marcada como «copia guardada».
- RF-4b: SI el ícono descargado está en un formato que la app no puede dibujar (por ejemplo, uno subido desde la web de
  turnos como GIF, WebP o BMP), ENTONCES EL SISTEMA:
  - muestra en el panel «El ícono está en un formato que la app no muestra; subí uno PNG o JPEG»;
  - usa el logo de la app en el tema y en el login;
  - no lo vuelve a descargar hasta que cambie su versión.
- RF-4c: CUANDO el administrador abre la pestaña «Consultorios» o toca «Actualizar», EL SISTEMA descarga los íconos
  cuya versión cambió o que no tiene guardados, de todos los consultorios de la lista. Los demás no se descargan de
  nuevo. Mientras descarga, muestra el ícono guardado o «Cargando ícono…».
- RF-5: MIENTRAS no hay conexión, EL SISTEMA:
  - muestra el estilo y el ícono guardados en el dispositivo, con el aviso «Sin conexión: se muestra lo último leído de
    turnos»;
  - deshabilita guardar, volver al estilo por defecto, subir y quitar el ícono.
- RF-6: EL SISTEMA muestra los consultorios inactivos con su ícono y su estilo en solo lectura, con la leyenda
  «Inactivo: activalo para cambiar el estilo o el ícono», y sin acciones de edición.
  [Cambiado por RF-56b y RF-61 (cambio aprobado del 2026-12-28): la acción de la fila es «Ver» y la leyenda pasa a
  «Inactivo: activalo para cambiar sus datos, el estilo o el ícono».]

### Administrador: cambiar el estilo
- RF-7: EL SISTEMA deja elegir cada uno de los cinco colores y el tipo de letra entre los siete de la web. Un color se
  puede elegir visualmente o escribir en el formato de color válido.
- RF-8: SI un color escrito no tiene el formato de color válido, ENTONCES EL SISTEMA marca ese campo con «Color inválido:
  usá seis dígitos hexadecimales, por ejemplo #1a5276» y no deja guardar.
- RF-9: MIENTRAS el administrador edita, EL SISTEMA muestra una vista previa con los valores elegidos:
  - la cabecera de la página del consultorio en la web: barra, cabecera con título y subtítulo, ícono y pie;
  - la barra lateral de la app en modo claro, con la cabecera de RF-24, y botones principales, secundarios y acentos.
  La vista previa no dibuja el tipo de letra: muestra su nombre con la aclaración «El tipo de letra solo se ve en la web
  de turnos».
- RF-10: MIENTRAS el estilo en edición tiene contraste insuficiente en alguno de estos pares, EL SISTEMA muestra un aviso
  que nombra el par («El color del título se lee poco sobre el color primario») **y deja guardar igual**:
  - color del título sobre el color primario (barra lateral de la app);
  - color del subtítulo sobre el color primario (barra lateral de la app);
  - color del título sobre el color secundario (cabecera de la web);
  - color del subtítulo sobre el color secundario (cabecera de la web).
- RF-11: CUANDO el administrador toca «Guardar en turnos», EL SISTEMA manda a turnos los seis valores juntos, con el
  formato normalizado. Recién con la confirmación de turnos, muestra el estilo que turnos devolvió y el aviso «Estilo de
  «<consultorio>» guardado en turnos.».
  [Cambiado por RF-56 (cambio aprobado del 2026-12-28): el botón se llama «Guardar estilo»; el aviso no cambia.]
- RF-12: SI turnos rechaza o no responde el guardado del estilo, ENTONCES EL SISTEMA:
  - conserva en pantalla lo elegido;
  - muestra el motivo: sin permiso, consultorio inexistente, consultorio inactivo, datos inválidos con el campo, sin
    conexión;
  - no da el estilo por guardado.
- RF-13: CUANDO el administrador toca «Volver al estilo por defecto», EL SISTEMA pide confirmación con el texto
  «¿Volver «<consultorio>» al estilo por defecto? Se borran sus colores y su tipo de letra en turnos; el ícono no
  cambia.» (botones «Volver al estilo por defecto» y «Cancelar»). Con la confirmación, pide a turnos que el consultorio
  quede sin estilo propio y, cuando turnos confirma, muestra lo de RF-2.
- RF-14: MIENTRAS hay un guardado del estilo o del ícono en curso para un consultorio, EL SISTEMA no deja mandar otro
  cambio de ese consultorio y muestra «Guardando…».
- RF-15: SI el administrador tiene cambios sin guardar (estilo distinto del de turnos o una imagen elegida sin subir) y
  toca «Actualizar», cambia de consultorio o sale de la pestaña, ENTONCES EL SISTEMA pregunta «Hay cambios sin guardar en
  «<consultorio>». ¿Descartarlos?» (botones «Descartar» y «Seguir editando»). Solo con «Descartar» sigue adelante.
- RF-15b: SI el administrador sale de la pestaña o cambia de consultorio mientras hay un guardado o una subida en curso,
  ENTONCES EL SISTEMA:
  - no pregunta ni cancela el pedido;
  - con la respuesta de turnos, actualiza lo guardado y muestra el aviso de resultado (RF-11, RF-12, RF-18 o RF-19)
    donde esté el administrador;
  - si la app se cierra antes de la respuesta, lo vigente es lo que informe turnos en la próxima lectura.

### Administrador: cambiar el ícono
- RF-16: CUANDO el administrador elige una imagen (en web, Android o iOS), EL SISTEMA la valida contra la definición de
  imagen válida. Si la acepta, la muestra en la vista previa con el aviso «Turnos la guarda en 300 × 300: si no es
  cuadrada, se verá deformada», y la manda a turnos solo cuando el administrador toca «Subir ícono».
- RF-17: SI la imagen elegida no es válida, ENTONCES EL SISTEMA no la manda y muestra el motivo:
  - «Solo PNG o JPEG», también para HEIC, WebP o GIF, con la sugerencia de exportarla como JPEG;
  - «La imagen supera los 2 MB»;
  - «La imagen está dañada o no se puede abrir»;
  - «La imagen mide más de 4096 píxeles de lado».
- RF-18: CUANDO turnos confirma el ícono nuevo, EL SISTEMA muestra el ícono que turnos guardó, ya en 300 × 300, y el aviso
  «Ícono de «<consultorio>» guardado en turnos.».
- RF-19: SI turnos rechaza o no responde la subida, ENTONCES EL SISTEMA:
  - muestra el motivo, con los mismos textos de RF-17 cuando turnos rechaza la imagen;
  - sigue mostrando el ícono anterior como el vigente;
  - conserva la imagen elegida para reintentar.
- RF-20: CUANDO el administrador toca «Quitar ícono», EL SISTEMA pide confirmación con el texto «¿Quitar el ícono de
  «<consultorio>»? Va a quedar sin ícono en la web de turnos y en la app.» (botones «Quitar ícono» y «Cancelar»). Con la
  confirmación, pide a turnos que vuelva a la imagen por defecto y, cuando turnos confirma, muestra «Sin ícono».
- RF-21: EL SISTEMA solo quita el ícono con «Quitar ícono». Guardar el estilo nunca lo borra (al revés que la web).
  «Subir ícono» solo está disponible con una imagen válida elegida.

### Tema de la app (médico y secretaria)
- RF-22: MIENTRAS hay una sesión de médico o de secretaria, el consultorio del tema tiene estilo propio y el dispositivo
  está en modo claro, EL SISTEMA dibuja la app con ese estilo, con los roles de color de Material:
  - color primario: el fondo de la barra de navegación lateral (pantallas anchas) y los botones principales;
  - color secundario: los acentos y los botones secundarios. Cuando el secundario se usa como color de texto o de ícono
    sobre el fondo de la pantalla (links, flechas, «Guardando…») y no llega a 4,5:1 contra ese fondo, va el primario del
    consultorio si llega; si tampoco, el secundario de la app. Los botones con relleno en secundario no cambian;
  - color terciario: el tercer acento (el rol «terciario» de Material);
  - el texto sobre botones con relleno y sobre acentos (botones principales y secundarios, chips, el botón «Iniciar
    sesión» del login) va en blanco o negro, el que tenga más contraste con su fondo;
  - los botones de ícono y los textos de las opciones de la barra lateral, que no tienen relleno propio, van en el color
    del título (RF-24); si ese color no llega a 4,5:1 contra el primario (la regla de RF-10), en blanco o negro, el de más contraste con el
    primario. Son las únicas dos reglas de color de texto;
  - en teléfonos, la barra de navegación inferior solo toma los colores del tema (los roles de arriba), sin ícono ni
    textos del consultorio.
  [Ajustado el 2026-12-23: la app no tiene barra superior; ver «Cambios después de la aprobación».]
  [Ajustado el 2026-12-30: color del título legible sobre el primario; ver «Cambios después de la aprobación».]
  [Ajustado el 2026-12-30: el secundario como texto, legible sobre el fondo; ver «Cambios después de la aprobación».]
- RF-23: MIENTRAS el dispositivo está en modo oscuro, EL SISTEMA usa los colores del modo oscuro de siempre, pero
  mantiene en la cabecera de la barra lateral el ícono, el nombre del consultorio y el subtítulo de RF-24.
- RF-24: MIENTRAS hay consultorio del tema y la app muestra la barra de navegación lateral (pantallas anchas), EL SISTEMA
  muestra en la cabecera de esa barra, en lugar del logo y el nombre de la app:
  - el ícono del consultorio (o el logo de la app si no tiene ícono);
  - como título, el nombre del consultorio, en el color del título;
  - como subtítulo, el nombre y el rol del usuario («<Nombre Apellido> · Médico» o «… · Secretaria»), en el color del
    subtítulo;
  - las opciones y los botones de la barra, en el color del título;
  - el título, el subtítulo (y el nombre del médico elegido) y las opciones: si ese color no llega a 4,5:1 contra el primario (la regla de RF-10), en blanco o negro, el de más contraste con el
    primario. El indicador de la opción elegida va en ese mismo color, con su ícono en el
    primario.
  En modo oscuro o sin estilo propio, título, subtítulo y botones van con los colores del estilo por defecto de la app.
  SI el dispositivo todavía no conoce el nombre del consultorio del tema (por ejemplo, primer arranque sin conexión),
  ENTONCES EL SISTEMA muestra como título el de hoy de la app y mantiene el ícono si lo tiene.
  MIENTRAS la app muestra la barra de navegación inferior (teléfonos), EL SISTEMA no muestra ícono, título ni subtítulo
  del consultorio: solo aplica los colores (RF-22).
  [Ajustado el 2026-12-23: antes decía «barra superior»; ver «Cambios después de la aprobación».]
  [Ajustado el 2026-12-30: colores legibles sobre el primario; ver «Cambios después de la aprobación».]
- RF-25: SI el consultorio del tema no tiene estilo propio, ENTONCES EL SISTEMA usa los colores del estilo por defecto de
  la app y mantiene la cabecera de RF-24.
- RF-26: SI el estilo del consultorio del tema está a medias o tiene valores inválidos, ENTONCES EL SISTEMA usa para cada
  rol faltante o inválido el color del estilo por defecto de la app, y dibuja el resto con el estilo del consultorio.
- RF-27: SI el usuario no tiene consultorio del tema (médico sin principal, secretaria con varios consultorios activos,
  o sin ninguno y sin tema anterior), ENTONCES EL SISTEMA dibuja la app y sus barras de navegación como hoy.
- RF-28: MIENTRAS hay una sesión de administrador, EL SISTEMA dibuja la app y sus barras de navegación como hoy, aunque esté en
  la vista previa de un consultorio.
- RF-29: EL SISTEMA no cambia el tema mientras el usuario navega: no depende de la pantalla ni del consultorio que esté
  mirando en la agenda.
- RF-30: EL SISTEMA actualiza el estilo y el ícono del consultorio del tema, y recalcula cuál es ese consultorio, solo con
  lo que turnos ya informa:
  - al iniciar sesión;
  - en cada arranque con sesión guardada (ver Definiciones).
  Volver al frente desde segundo plano no actualiza, y no hay pedidos periódicos nuevos.
  [Ampliado por RF-61f (cambio aprobado del 2026-12-28): el mismo refresco actualiza también nombre, dirección y teléfono
  de los consultorios del catálogo común.]
- RF-31: CUANDO la versión del ícono informada es distinta de la guardada, EL SISTEMA descarga el ícono nuevo,
  reemplaza la copia guardada y borra la anterior. Con la misma versión no lo vuelve a descargar.
- RF-32: EL SISTEMA guarda en el dispositivo, para cada consultorio, los seis valores del estilo (o la marca de sin
  estilo propio), la versión del ícono y su imagen. Sin conexión, el tema se dibuja con lo último guardado.
- RF-33: SI el consultorio del tema se desactiva en turnos o deja de venir en el catálogo, ENTONCES EL SISTEMA:
  - **médico**: si sigue siendo su principal, mantiene el último estilo e ícono guardados de ese consultorio;
  - **secretaria**: si no le queda ningún consultorio activo, mantiene el último tema aplicado. Si le queda
    exactamente uno activo, pasa al tema de ese. Si le quedan varios, usa el estilo por defecto;
  - en los dos casos, si nunca se guardó nada de ese consultorio, usa el estilo por defecto de la app.
- RF-34: CUANDO se cierra la sesión, EL SISTEMA deja de aplicar el tema. Una sesión siguiente en el mismo dispositivo
  nunca ve el tema de otro usuario: ve el suyo según su rol (en la web, el login vuelve a lo de RF-40).
- RF-35: EL SISTEMA no aplica el tipo de letra del consultorio en la app: la app usa siempre su letra.

### Login web tematizado
- RF-36: CUANDO la web de Salud 360 se abre con un id válido en el parámetro `consultorio` del link
  (`?consultorio=<id>`, con el id numérico del consultorio en turnos), EL SISTEMA guarda ese id en el navegador como
  consultorio recordado (reemplaza al anterior). Si no hay una sesión abierta, muestra el login con su tema. Si hay una
  sesión abierta, la sesión sigue con la regla por rol y el consultorio recordado recién se usa en el próximo login.
- RF-37: El login tematizado muestra:
  - el ícono del consultorio y su nombre arriba del formulario (sin nombre si turnos no lo informa);
  - el fondo de la cabecera en el color primario, con el nombre en el color del título (si no llega a 4,5:1 contra el
    primario, en blanco o negro, el de más contraste con el primario);
  - el botón «Iniciar sesión» (el texto no cambia) en el color primario, con texto en blanco o negro según RF-22;
  - el fondo de toda la pantalla del login en el color primario.
  En modo oscuro, colores oscuros de siempre con el ícono y el nombre. En modo oscuro y sin tema, el fondo de la pantalla
  queda con el degradado de siempre.
  [Ajustado después de la aprobación: fondo de la pantalla; ver «Cambios después de la aprobación».]
  [Ajustado el 2026-12-30: nombre legible sobre el primario; ver «Cambios después de la aprobación».]
- RF-38: SI el parámetro no trae un id válido (letras, signos, decimales, espacios, ceros a la izquierda, un número
  mayor que 2147483647 o el parámetro repetido), ENTONCES EL SISTEMA lo ignora, conserva el consultorio recordado que
  hubiera y no muestra ningún aviso.
- RF-39: SI el parámetro vale exactamente `0` o viene vacío, ENTONCES EL SISTEMA borra el consultorio recordado y lo
  guardado de él, y muestra el login como hoy.
- RF-40: CUANDO se muestra el login y hay consultorio recordado, EL SISTEMA pide a turnos, sin sesión, el nombre, el
  estilo y el ícono de ese consultorio (consulta pública e ícono público). Lo dibuja con la respuesta y lo guarda en el
  navegador.
- RF-41: SI turnos responde con su respuesta propia de «consultorio no disponible» (no existe, está inactivo o no está
  publicado: turnos no distingue los tres casos), ENTONCES EL SISTEMA borra el consultorio recordado y lo guardado de
  él, y muestra el login como hoy.
- RF-42: SI no hay conexión o turnos no responde al mostrar el login, ENTONCES EL SISTEMA usa lo guardado de ese
  consultorio en el navegador, o el login como hoy si no hay nada guardado, sin aviso de error.
- RF-43: SI turnos responde que la consulta pública no existe (servidor viejo: una respuesta de «ruta inexistente»,
  distinta de la de RF-41), ENTONCES EL SISTEMA muestra el login con lo guardado en el navegador, o como hoy si no hay
  nada guardado, sin borrar el consultorio recordado.
- RF-43b: SI el ícono público de un consultorio disponible no se puede dibujar o no se puede descargar, ENTONCES EL
  SISTEMA muestra el login con los colores del consultorio y el logo de la app.
- RF-44: CUANDO el usuario inicia sesión, EL SISTEMA aplica la regla por rol (RF-22 a RF-28), no el consultorio
  recordado. CUANDO cierra sesión, el login vuelve a mostrar el consultorio recordado.
- RF-45: EL SISTEMA tiene el login tematizado solo en la web. Android e iOS no leen links ni muestran un login tematizado.

### Dueño del dato, servidor viejo y caché
- RF-46: EL SISTEMA trata el ícono y el estilo como datos de turnos:
  - lo vigente es siempre lo último que informó turnos;
  - ningún cambio queda pendiente de envío en el dispositivo;
  - ningún cambio se aplica antes de que turnos lo confirme.
- RF-47: CUANDO el administrador toca «Actualizar» en la pestaña, EL SISTEMA vuelve a leer de turnos el ícono y el estilo
  de todos los consultorios (con RF-15 si hay cambios sin guardar).
- RF-48: EL SISTEMA no cambia nada más del consultorio al guardar el estilo o el ícono. Un cambio de estilo no toca el
  ícono, ni al revés.
- RF-49: EL SISTEMA distingue estas respuestas de turnos al pedir un ícono con sesión (panel y tema). Para el ícono
  público del login valen RF-41 a RF-43b:

  | Respuesta de turnos | Qué hace el sistema |
  |---|---|
  | No tiene la forma de pedir el ícono (servidor viejo) | Conserva la copia guardada y no da el ícono por quitado. |
  | El consultorio no tiene ícono | Muestra «Sin ícono» y borra la copia guardada. |
  | El consultorio tiene ícono pero el archivo no está | Aplica RF-4 y conserva la copia guardada. |
  | El consultorio no existe | Deja de pedirlo. En el panel, lo saca de la lista con el próximo catálogo; en el tema, aplica RF-33. |

- RF-50: SI turnos informa un consultorio sin el dato del estilo (servidor viejo), ENTONCES EL SISTEMA conserva el estilo
  guardado y no lo borra. Solo un estilo informado como nulo significa «sin estilo propio».
- RF-51: SI turnos responde que no tiene el pedido para guardar el estilo, subir o quitar el ícono (servidor viejo),
  ENTONCES EL SISTEMA muestra «Este turnos todavía no permite cambiar el estilo o el ícono desde la app» y no cambia nada.
  El resto de la pestaña «Consultorios» sigue funcionando.
- RF-52: CUANDO cambia el turnos contra el que trabaja el dispositivo (otro entorno), EL SISTEMA borra el estilo, los
  íconos guardados y, en la web, el consultorio recordado y lo guardado de él. Mientras tanto no muestra nada de otro
  turnos (regla de vigencia de la 007).
- RF-53: EL SISTEMA borra la copia guardada de un ícono cuando:
  - turnos informa que el consultorio no tiene ícono;
  - llega una versión nueva;
  - cambia el entorno.
  Fuera de esos casos, conserva el estilo y los íconos guardados aunque se cierre la sesión: son datos públicos de turnos
  y los necesita la siguiente sesión sin conexión.

## Requisitos no funcionales

- **Sin conexión**:
  - El tema del médico y de la secretaria y el login tematizado funcionan con lo último guardado.
  - El administrador ve lo guardado y no puede cambiar nada (RF-5).
- **Plataformas**:
  - el tema y la subida del ícono: web, Android e iOS;
  - el login tematizado por link: solo web.
- **Mismo efecto que la web**: lo que se guarda desde la app se ve igual en la web de turnos, porque los seis valores se
  guardan de la misma forma y el ícono se procesa igual, a 300 × 300. Lo guardado desde la web se ve igual en la app.
- **Datos sensibles**:
  - la consulta pública de RF-40 devuelve solo el nombre, el estilo y la versión del ícono de un consultorio publicado:
    ni dirección, ni teléfono, ni médicos;
  - el ícono público solo se sirve para consultorios publicados, que ya lo muestran en la web de turnos o en el sitio
    del consultorio;
  - los ejemplos de documentación y de pruebas usan consultorios inventados.
- **Equipo compartido**: el consultorio recordado queda en el navegador para cualquiera que lo use, y no cambia ni se
  borra al cerrar sesión. Se cambia con otro link o se borra con `?consultorio=0` (RF-39). Solo revela qué consultorio
  publicado se usó, un dato público.
- **Cambios necesarios en la API de turnosonlinebb** (autorizados por el usuario el 2026-12-23, solo en la copia local,
  sin push ni producción; los pedidos, la rama y el orden van en el plan):
  1. Guardar el estilo de un consultorio: los seis valores, o dejarlo sin estilo propio. Valida el formato de color y el
     tipo de letra.
  2. Subir el ícono de un consultorio, con las mismas reglas de imagen válida que la app y el mismo procesamiento a
     300 × 300 de la web. También quitarlo.
  3. Los pedidos 1 y 2 son solo del administrador y solo de consultorios activos, con respuestas distintas para «sin
     permiso», «no existe», «inactivo», «datos inválidos» e «imagen inválida» (por tipo, tamaño, dañada o dimensiones).
  4. Informar el estilo (siempre presente, nulo si no tiene) y la versión del ícono en el catálogo común y en el del
     administrador. El del administrador incluye los consultorios inactivos.
  5. Servir el ícono de un consultorio **con sesión**: para cualquier usuario de la app y cualquier consultorio
     existente, activo o no, con las respuestas distintas de RF-49.
  6. Servir sin sesión, **solo para consultorios publicados** (definición), dos cosas:
     - la consulta pública: nombre, estilo y versión del ícono del consultorio, por su id;
     - el ícono público del consultorio, por su id.
     Las dos tienen las mismas reglas:
     - **sin enumeración**: inexistente, inactivo y no publicado dan exactamente la misma respuesta propia de
       «consultorio no disponible», distinguible de la «ruta inexistente» de un servidor viejo (RF-41, RF-43);
     - **solo lectura** (pedido GET simple, sin cookies ni credenciales), que se puede llamar desde cualquier origen del
       navegador porque solo expone datos ya públicos;
     - **límite por IP**: 60 pedidos por minuto, contados juntos para las dos, como el límite de lectura de la API
       pública actual. Al superarlo, turnos responde «demasiados pedidos» y la app aplica RF-42.

  El perfil de la secretaria **no cambia**: se usa la lista de consultorios activos que ya informa.
- **Cambio de esquema de la base local** (aprobado en principio por el usuario el 2026-12-23; número y detalle en el
  plan): hay que guardar los tres colores que faltan, el tipo de letra, la distinción entre «sin estilo propio» y «sin el
  dato», la versión del ícono y la imagen. Va en una migración nueva con las columnas al final.
- **Dependencias nuevas**: ninguna. La app ya tiene un selector de archivos e imágenes multiplataforma. No se incluyen
  fuentes. Si hiciera falta una biblioteca de selector de color o de lectura de imágenes, se pregunta antes.

## Casos límite

- **Estilo a medias** en turnos: el editor muestra los campos faltantes con el valor por defecto del formulario y al
  guardar manda los seis (RF-3). El tema usa el estilo por defecto de la app para esos roles (RF-26).
- **Ícono que no carga**: nunca se muestra una imagen rota (RF-4, RF-49).
- **Dos administradores a la vez**: gana el último guardado. La app muestra lo que devolvió turnos.
- **Consultorio que se desactiva o se borra durante la edición**: turnos rechaza el guardado y se muestra el motivo.
- **Consultorio del tema**: en un dispositivo nuevo, si el consultorio ya estaba inactivo y nunca se guardó nada, estilo
  por defecto (RF-33).
- **Médico**:
  - si atiende en varios consultorios por sus horarios, ve siempre el tema del principal (RF-29);
  - si su principal se desactiva, sigue con lo guardado de ese consultorio (RF-33);
  - si pierde el principal (turnos informa `0`), en el próximo arranque pasa al estilo por defecto (RF-30).
- **Secretaria** (cuentan solo los consultorios activos):
  - si le vinculan un segundo consultorio activo, en el próximo arranque pasa al estilo por defecto;
  - si tiene dos activos y uno se desactiva, le queda uno solo activo y pasa al tema de ese;
  - si su único consultorio activo se desactiva y no le queda ninguno, mantiene el último tema aplicado (RF-33);
  - si su único consultorio se desactiva y le queda otro activo, pasa al tema de ese.
- **Ícono subido desde la web de turnos en un formato que la app no dibuja**: RF-4b. Nunca se ve una imagen rota y no
  se descarga en bucle.
- **Salir de la pestaña con un guardado en curso**: RF-15b.
- **Cambio de modo claro u oscuro con la app abierta**: el tema cambia al momento. Con el claro vuelven los colores del
  consultorio.
- **«Volver al estilo por defecto»** en un consultorio que ya no tenía estilo propio: turnos responde ok y no cambia nada.
- **Login web**:
  - con el link de un consultorio y una sesión ya abierta: se recuerda el consultorio, no se muestra el login y manda la
    regla por rol hasta cerrar sesión (RF-36);
  - con un link de otro consultorio: reemplaza al recordado (RF-36);
  - con `?consultorio=0`: lo borra (RF-39);
  - con valores raros (`007`, `+5`, `5.0`, ` 5`, `abc`, `99999999999`, `?consultorio=3&consultorio=4`): se ignoran
    (RF-38);
  - con el link de un consultorio activo pero no publicado: turnos responde «no disponible» y se borra lo recordado
    (RF-41);
  - en un equipo compartido, el siguiente que use el navegador ve el mismo login tematizado. Es solo imagen: no da acceso
    ni cambia la seguridad.
- **Colores poco legibles**: el editor avisa (RF-10) pero deja guardar. La barra lateral del tema los respeta tal cual. Los
  textos sobre botones y acentos siguen la regla de blanco o negro.
- **Imagen elegida desde la galería de iOS en HEIC**: se rechaza con la sugerencia de exportarla como JPEG (RF-17).
- **Servidor viejo**: ver RF-43 y RF-49 a RF-51. El tema y el login siguen con lo último guardado, y el panel no ofrece
  cambios que turnos no acepte.

## Fuera de alcance

- ~~Cambiar nombre, dirección o teléfono de un consultorio (sigue como en la 007).~~ [Sale de «Fuera de alcance» con el
  cambio aprobado del 2026-12-28: se editan los de un consultorio activo (RF-56 a RF-61b). Sigue fuera de alcance editar
  un consultorio inactivo.]
- Editar el ícono o el estilo de consultorios inactivos.
- Colores o ícono por médico o por especialidad.
- Cambiar cómo procesa turnos las imágenes (sigue en 300 × 300).
- Arreglar la web de turnos: el borrado del ícono al «Actualizar» sin archivo, o que no use el color terciario ni el del
  subtítulo.
- Un slug o identificador por texto para el link del consultorio. Se usa el id.
- Links que abran las apps de Android o iOS.
- Tematizar la app en modo oscuro.
- Aplicar el tipo de letra en la app.
- ~~Cargar estilo e ícono en el mismo paso del alta del consultorio.~~ [Sale de «Fuera de alcance» con el cambio
  aprobado del 2026-12-28: RF-62 a RF-67.]

## Criterios de finalización

- El administrador cambia en la app los colores, el tipo de letra y el ícono de un consultorio activo de la copia local
  de turnos. La página de ese consultorio en la web de turnos local se ve con esos valores.
- Un médico y una secretaria de ese consultorio ven la app con su tema en modo claro, con la barra de RF-24, también sin
  conexión. En modo oscuro ven el oscuro de siempre con el ícono. El administrador ve la app como hoy.
  [Ajustado el 2026-12-23: «con la barra de RF-24» es la cabecera de la barra lateral en pantallas anchas; en teléfonos,
  solo los colores.]
- Abrir la web local con `?consultorio=<id>` muestra el login con ese tema, y se mantiene después de cerrar sesión.
- Lo cambiado desde la web de turnos local llega a la app al volver a abrirla (RF-30) o con «Actualizar» (RF-47).
- Con un turnos sin los pedidos nuevos, la app no pierde lo guardado y el panel lo avisa (RF-43, RF-49 a RF-51).
- Los RF de lógica tienen tests en verde. Los de interfaz se verifican en `devWeb` contra la copia local de turnos.
- Ninguna fila del dispositivo queda pendiente de envío por estos cambios.
- Nada probado contra producción ni empujado al repo de turnos.

## Decisiones a confirmar en la aprobación

Las tomó el planificador al corregir la QA (2026-12-23):

- **D1 (#1)**: la 010 reemplaza la segunda oración de la 007 RF-44 y el punto de foto y estilo de su «Fuera de alcance»;
  la 007 lleva una nota.
- **D2 (link del login)**: el identificador es el **id numérico** de turnos, no un slug. Turnos no tiene slug guardado y
  su búsqueda por texto es ambigua; la API pública de Espacio Moreno ya usa el id. No se crea slug.
- **D3 (consulta pública; decisión del usuario, segunda corrección)**: solo para consultorios **publicados**, con el
  criterio que ya usa turnos: activo y listado en su web pública, o publicado en su API pública. Sin campos nuevos. Los
  demás reciben la misma respuesta que uno inexistente.
- **D4 (link inválido o para borrar)**:
  - lo que no es un id válido se ignora sin aviso y se conserva lo recordado (definición de id válido y RF-38);
  - `0` o vacío borra lo recordado;
  - la respuesta «no disponible» de turnos borra lo recordado.
- **D5 (barra en modo oscuro)**: en modo oscuro la cabecera de la barra lateral mantiene ícono, nombre del consultorio y
  subtítulo con colores oscuros (RF-23).
- **D6 (#4)**: tabla de RF-49 con cuatro respuestas distintas de turnos.
- **D7 (#7; decisión del usuario, segunda corrección)**: el perfil de turnos no se toca.
  - Para la secretaria cuentan solo sus consultorios activos. Con exactamente uno, su tema; con varios, el estilo por
    defecto. Si se desactiva el de su tema y no le queda ninguno activo, mantiene lo guardado.
  - El principal desactivado del médico sigue mandando, con lo guardado.
  - En un dispositivo nuevo sin nada guardado, estilo por defecto.
- **D8 (#8)**:
  - estilo nulo = sin estilo propio;
  - sin el dato = servidor viejo, se conserva lo guardado;
  - a medias = se completa con los valores por defecto del formulario en el editor y con el estilo por defecto de la app
    en el tema.
- **D9 (#10)**: la versión del ícono es el nombre de archivo que ya informa turnos (cambia con cada subida). No hace
  falta una fecha nueva.
- **D10 (#11)**:
  - el tipo se reconoce por el contenido;
  - 2 MB son 2 097 152 bytes;
  - el máximo es 4096 px por lado;
  - se rechazan HEIC, WebP y GIF;
  - turnos valida lo mismo.
- **D11 (#12)**: confirmación al descartar cambios sin guardar (RF-15).
- **D12 (#13)**: la vista previa no dibuja el tipo de letra; muestra su nombre y la aclaración.
- **D13 (#14, #20)**: el estilo y los íconos guardados se borran al cambiar de entorno y en los casos de RF-53. No se
  borran al cerrar sesión.
- **D14 (#15)**: los inactivos se ven en el panel en solo lectura.
- **D15 (#16)**: textos de confirmación de RF-13, RF-15 y RF-20.
- **D16 (#17)**: manda el rol de la sesión. En turnos cada usuario tiene uno solo.
- **D17 (#18)**: formato de color con o sin `#`, sin distinguir mayúsculas, normalizado a `#` y minúsculas. Tres dígitos o
  nombres son inválidos.
- **D18 (#19, #5)**: rutas, ramas, archivos, número de migración y numeración de la spec pasan al plan.
- **D19 (B-1, B-2)**: dos servicios públicos, la consulta y el ícono, con las mismas reglas:
  - solo consultorios publicados;
  - la misma respuesta propia de «no disponible» para inexistente, inactivo y no publicado, distinta de «ruta
    inexistente».
- **D20 (I-2)**:
  - límite de 60 pedidos por minuto por IP, contados juntos para la consulta y el ícono, igual que la lectura de la API
    pública actual;
  - GET simple, sin credenciales, que se puede llamar **desde cualquier origen**. No se restringe a dominios porque solo
    expone datos ya públicos y la web de Salud 360 corre en dominios distintos según el entorno.
- **D21**: el ícono con sesión (panel y tema) lo puede pedir cualquier usuario de la app, para cualquier consultorio
  existente, activo o no. No es sensible, y el tema puede necesitar el de un consultorio desactivado.
- **D22 (I-4)**: un ícono en un formato que la app no dibuja se trata como «no se puede mostrar», con un aviso en el
  panel y el logo de la app en el tema y el login. No se vuelve a descargar hasta que cambie su versión (RF-4b).
- **D23 (I-5)**: el administrador descarga los íconos al abrir la pestaña y con «Actualizar», solo los que cambiaron de
  versión o no tiene (RF-4c).
- **D24 (I-3)**: con una sesión abierta, el link solo recuerda el consultorio y no muestra el login (RF-36).
- **D25 (M-1 a M-6)**:
  - «arranque con sesión guardada» incluye recargar la web y no incluye volver al frente;
  - dos reglas de color de texto: botones con relleno en blanco o negro, botones de ícono y opciones de la barra lateral
    en el color del título; [ajustado el 2026-12-30: si el color del título o del subtítulo no llega a 4,5:1 contra el
    primario, la app usa blanco o negro, el de más contraste con el primario; ver «Cambios después de la aprobación»]
  - sin nombre conocido del consultorio, el título de hoy de la app;
  - id válido estricto, y el parámetro repetido se ignora;
  - HU-5 reescrita: el tema no es señal de seguridad;
  - un guardado en curso no se cancela al salir (RF-15b).
- Confirmados por el usuario: texto de botones y acentos en blanco o negro según el contraste, y umbral WCAG de 4,5:1
  con los pares de RF-10.

## Cambios después de la aprobación

- **2026-12-23 (decisiones del usuario al revisar el plan; ajustes de redacción, sin RF nuevos):**
  - **Barra:** la app no tiene barra superior y no se agrega. El ícono, el nombre del consultorio (título) y
    «nombre · rol» (subtítulo) van en la cabecera de la barra de navegación lateral (pantallas anchas), con sus colores.
    En teléfonos, la barra de navegación inferior solo toma los colores, sin ícono ni textos. Cambian RF-9, RF-10 (nombre
    de los pares), RF-22, RF-23, RF-24, RF-25, RF-27, RF-28, un caso límite, un criterio de finalización, D5 y D25.
  - **Login:** el botón sigue diciendo «Iniciar sesión» (antes la spec decía «Ingresar»). Cambian RF-22 y RF-37.
- **Fondo del login tematizado (decisión del usuario tras la validación de T12):** el login tematizado de la web pinta
  también el fondo de toda la pantalla con el color primario del consultorio. RF-37 pedía solo la cabecera y el botón; el
  reviewer lo marcó como desvío y el usuario decidió dejarlo. En modo oscuro y sin tema, el fondo queda con el degradado
  de siempre. Cambia RF-37.
- **2026-12-28 (cambio de requisitos aprobado por el usuario): editar el consultorio completo.** «Editar»/«Ver» por fila
  con datos, estilo e ícono; columna «Id»; acciones visibles sin desplazar la tabla; editor de un consultorio sin estilo
  propio con los colores de la app; nombre nuevo visible para médico y secretaria con el refresco de RF-30; alta con
  ícono y colores. RF nuevos RF-54 a RF-67 (con RF-56b, RF-56c, RF-57b, RF-61b a RF-61g, RF-63b, RF-64b, RF-64c y
  RF-66b). Cambian RF-2, RF-3, RF-6, RF-11, RF-30, «Usuarios», «Relación con otras specs» y «Fuera de alcance», cada uno
  con su nota. Pedido nuevo en turnos para editar los datos. Detalle en «Cambio aprobado: editar el consultorio
  completo».
- **2026-12-29 (técnico, autorizado por el usuario; sin cambio de requisitos): número de la migración local.** La
  migración de la base del dispositivo de esta spec pasa de `11.sqm` (v11 → v12) a `13.sqm` (v13 → v14), con el mismo
  contenido. Motivo: `main` publicó la `12.sqm` de la spec 011 (esquema v13), y una base v13 nunca correría una `11.sqm`
  (SQLDelight corre solo las migraciones con número mayor o igual que la versión guardada). Lo de RNF «Cambio de esquema de
  la base local» no cambia; el número y el detalle siguen en el plan (D18).
- **2026-12-30 (decisión del usuario tras probar contra producción): título y subtítulo legibles sobre el primario.** El
  consultorio 10 de producción tiene primario `#635252` y título y subtítulo `#635252` (en la web de turnos el título va
  sobre el secundario, `#fad6e1`, y se lee); en la app, la barra lateral pinta el fondo en el primario y las opciones, los
  íconos, «Cerrar sesión» y los textos en el color del título, así que quedaban invisibles. Regla nueva: si el color del
  título (o del subtítulo) no llega a 4,5:1 contra el primario (la misma de RF-10), la app usa blanco o negro, el de más
  contraste con el primario; si se lee bien, el del consultorio. Aplica a la cabecera de la barra lateral (título,
  subtítulo y nombre del médico elegido), a las opciones del menú (íconos, textos e indicador de la elegida), a «Cerrar
  sesión», a la cabecera del login tematizado y a la vista previa de la app en el editor (que muestra lo que se va a ver).
  El aviso de contraste de RF-10 no cambia, el modo oscuro tampoco, y la web de turnos sigue usando los colores tal cual.
  Cambian RF-22, RF-24, RF-37 y D25, con su nota.
- **2026-12-30 (decisión del usuario tras probar contra producción): el secundario como texto, legible sobre el fondo.**
  El consultorio 10 de producción tiene secundario `#fad6e1` (rosa claro) y primario `#635252`. La app usa el secundario
  como color de texto en los links («LinkButton»), en los valores con link y su flecha, y en «Guardando…» del editor; rosa
  sobre blanco no se lee. Regla nueva: cuando el secundario del consultorio se usa como texto o ícono sobre el fondo de la
  pantalla y no llega a 4,5:1 contra el fondo y la superficie claros (la regla de RF-10), va el primario del consultorio si
  llega; si tampoco, el secundario de la app (el índigo de siempre). Si el secundario se lee, se usa. Los botones con
  relleno en secundario no cambian (su texto ya va en blanco o negro), y el modo oscuro tampoco. Cambia RF-22, con su nota.
- **2026-12-29 (anotación tras la revisión de T21; sin cambio de requisitos): RF-56c con el editor en un diálogo.** Como
  el editor del consultorio se abre en un diálogo de pantalla completa (plan §14.7), mientras está abierto la fila queda
  tapada y no se puede tocar «Desactivar» ni «Activar». RF-56c se cumple por la lógica (`antesDeCambiarActivo`, con tests):
  pregunta por los cambios sin guardar y no deja cambiar el estado con un guardado en curso; en pantalla, ese caso hoy no
  se puede provocar.

## Cambio aprobado: editar el consultorio completo (2026-12-28)

> **Aprobado por el usuario el 2026-12-28**, en su segunda versión (corregida tras la QA del reviewer), con todas las
> «Decisiones a confirmar». Las dudas C-1 a C-8 y los puntos 1, 5, 6 y 11 de la QA los decidió el usuario; los demás
> puntos técnicos los propuso el planificador y el usuario los confirmó. Rige desde la aprobación. Los RF que reemplaza
> llevan una nota en su lugar, y hay una entrada en «Cambios después de la aprobación».

**Pedido del usuario (2026-12-28):** «En la sección del admin, en la pestaña consultorios, abajo donde está el listado,
agregá un editar y que ahí pueda editar todo: nombre, dirección, teléfono, ícono, colores, etc. Además agregá la columna
id del consultorio así puedo verla. Y al momento de crear un consultorio también, que me permita agregar el ícono y los
colores; por defecto pone los colores que ya maneja la app.» También dijo que «el diseño de los colores no lo puede ver
aún».

**Lo que se vio (2026-12-28):**
- **Por qué no ve el editor.** La acción «Estilo e ícono» existe, pero en la web queda fuera de la vista:
  - las cinco columnas del listado y la de acciones suman más que el ancho máximo del contenido en la web, así que las
    acciones («Estilo e ícono» y también «Desactivar/Activar») solo aparecen desplazando la tabla hacia el costado, sin
    barra de desplazamiento visible;
  - al tocarla, el editor se abre debajo de la tabla, que puede ser alta, sin otra señal que la fila resaltada;
  - la web publicada todavía no tiene la 010.
  Es un problema de la pantalla, no de los datos.
- **Estado de la 010:** T1 a T12 están hechas y las aprobó el reviewer; falta la prueba manual de T13. Los cambios de
  turnos de la 010 (T1 a T3: estilo, ícono con y sin sesión, consulta pública) **ya están en producción** (merge
  `0f6518b` en `main` de turnosonlinebb, verificado). Salud 360 con la 010 todavía no está publicada.
- **Turnos (producción, con la 010):**
  - la tabla de consultorios tiene id, nombre, dirección, teléfono (número entero, obligatorio: no admite vacío), foto
    (el ícono), config (el estilo), activo y fechas, y nada más;
  - la API deja crear un consultorio (nombre, dirección y teléfono; sin ícono ni estilo), activarlo o desactivarlo,
    guardar su estilo y subir, quitar o pedir su ícono;
  - **no hay forma de cambiar el nombre, la dirección ni el teléfono**: ni en la API ni en la web de turnos (la web solo
    da de alta, cambia la foto y configura los estilos).
  - Para editar esos datos hace falta un pedido nuevo en turnos (ver «Cambio necesario en turnos»).

### Definiciones nuevas

- **Colores iniciales de la app**: el punto de partida del estilo cuando no hay uno propio, tanto en el alta como en el
  editor de un consultorio sin estilo propio. Son los colores de la app en modo claro:
  - color primario `#2c7b90`;
  - color secundario `#303f9f`;
  - color terciario `#009688`;
  - color del título `#ffffff`;
  - color del subtítulo `#ffffff`;
  - tipo de letra Arial.
  Con estos valores ninguno de los cuatro pares de RF-10 tiene contraste insuficiente:
  - blanco sobre `#2c7b90` da 4,8:1;
  - blanco sobre `#303f9f` da 9,0:1.
  Así, ni el alta ni el editor arrancan con un aviso de contraste. Reemplazan a los «valores por defecto del formulario»
  de la web como punto de partida (RF-2 y RF-3, ver «Qué reemplaza»).
- **Estilo tocado en el alta**: al menos uno de los seis valores del estilo del alta es distinto de su color inicial de
  la app en el momento de tocar «Agregar en turnos». Se comparan normalizados:
  - los colores, en el formato normalizado de la spec (`#` y seis dígitos en minúscula), así que `#2C7B90` y `2c7b90`
    son iguales a `#2c7b90`;
  - el tipo de letra, por cuál de los siete es.
  Si el administrador cambia un valor y lo vuelve a dejar como estaba, no cuenta como tocado.
- **Datos normalizados del consultorio**, para decidir si hubo cambios y para mandarlos:
  - nombre y dirección, sin los espacios del principio ni del final (recortar no cuenta como cambio);
  - teléfono, solo sus dígitos (sin espacios, guiones ni paréntesis) y sin ceros a la izquierda, porque turnos lo guarda
    como número;
  - teléfono vacío, igual a `0`.
- **Sin teléfono**: turnos informa el teléfono `0`. La app lo muestra vacío («Sin teléfono» en el listado).

### Requisitos nuevos

**Listado:**
- RF-54: EL SISTEMA muestra en el listado de «Consultorios» una columna «Id» con el número del consultorio en turnos (el
  mismo que va en el link `?consultorio=<id>` de RF-36).
- RF-55: EL SISTEMA muestra, sin que el administrador desplace la tabla hacia los costados, al menos el nombre, el Id y
  las acciones («Editar» o «Ver», y «Desactivar/Activar») de cada fila:
  - en la web, con una ventana de 1024 o más píxeles de ancho: todas las columnas;
  - en una tablet de 800 dp de ancho: todas las columnas;
  - en un teléfono de 360 dp de ancho: nombre, Id y acciones. Las demás columnas pueden pasar a una segunda línea de la
    fila o verse desplazando la tabla, pero las acciones nunca quedan fuera de la vista.
- RF-56: CUANDO el administrador toca «Editar» en una fila de un consultorio activo, EL SISTEMA abre un único editor de
  ese consultorio con el título «Editar «<nombre>»». Ese título queda visible en la pantalla sin que el administrador
  desplace nada, en los tres anchos de RF-55. El editor tiene tres partes, cada una con su propio botón:
  - **datos**: nombre, dirección y teléfono, con «Guardar datos»;
  - **estilo**: los cinco colores y el tipo de letra (RF-1 a RF-15b), con «Guardar estilo» (antes «Guardar en turnos»,
    RF-11);
  - **ícono**: con «Subir ícono» y «Quitar ícono» (RF-16 a RF-21).
  «Editar» reemplaza a la acción «Estilo e ícono». Cada botón manda solo su parte: guardar los datos no cambia el estilo
  ni el ícono, y al revés (como RF-48). Hay un solo editor abierto por vez: abrir otro consultorio aplica RF-15.
- RF-56b: CUANDO el consultorio está inactivo, la acción de su fila se llama «Ver» y abre el mismo editor con el título
  «Ver «<nombre>»», todo en solo lectura (RF-61).
- RF-56c: CUANDO el administrador desactiva o activa el consultorio que tiene abierto en el editor, EL SISTEMA:
  - si hay cambios sin guardar en el editor, pregunta primero como en RF-15, y solo con «Descartar» sigue con la
    confirmación de desactivar de la 007;
  - si hay un guardado en curso de ese consultorio (RF-14), no deja desactivar ni activar hasta que termine;
  - con la respuesta de turnos, el editor pasa a solo lectura («Ver») al desactivarlo y a editable («Editar») al
    activarlo.

**Editar los datos:**
- RF-57: CUANDO el administrador cambia el nombre, la dirección o el teléfono y toca «Guardar datos», EL SISTEMA manda a
  turnos los tres datos normalizados, con estas reglas:
  - nombre y dirección, obligatorios y dentro de su largo, como en el alta de la 007 (RF-35);
  - teléfono **opcional al editar**: vacío, o solo dígitos y hasta 15 después de quitar espacios, guiones y paréntesis.
    En el alta sigue siendo obligatorio.
  Recién con la confirmación muestra lo que devolvió turnos (el teléfono sin el 0 inicial, o vacío si turnos informa
  `0`) y avisa «Datos de «<consultorio>» guardados en turnos.».
- RF-57b: MIENTRAS los datos normalizados en edición son iguales a los que tiene turnos, EL SISTEMA deja «Guardar datos»
  deshabilitado. Recortar espacios del principio o del final no cuenta como cambio.
- RF-58: SI otro consultorio **activo** de turnos (no el mismo) ya tiene el mismo nombre normalizado, con la misma regla
  de normalización que el alta de la 007, ENTONCES turnos lo rechaza y EL SISTEMA muestra «Ya existe el consultorio
  «<nombre>» en turnos» y no cambia nada. Lo decide turnos: la app no lo controla antes con su copia, que puede estar
  vieja.
- RF-59: SI turnos rechaza o no responde el guardado de los datos, ENTONCES EL SISTEMA:
  - conserva lo escrito;
  - muestra el motivo: sin permiso, consultorio inexistente, consultorio inactivo, datos inválidos con el campo, sin
    conexión;
  - no da los datos por guardados.
- RF-60: SI turnos no tiene el pedido para editar los datos (servidor viejo), ENTONCES EL SISTEMA muestra «Este turnos
  todavía no permite editar el nombre, la dirección o el teléfono desde la app», no cambia nada y deja guardar el estilo
  y el ícono como hasta ahora.
- RF-61: EL SISTEMA trata los datos como el estilo y el ícono:
  - cuentan para «cambios sin guardar» (RF-15) y para «guardando» (RF-14);
  - sin conexión quedan en solo lectura (RF-5);
  - en un consultorio inactivo quedan en solo lectura, como el estilo y el ícono (RF-6, que pasa a decir «Inactivo:
    activalo para cambiar sus datos, el estilo o el ícono»);
  - nunca se guardan solo en el dispositivo (RF-46).
- RF-61b: MIENTRAS el nombre o la dirección en edición son distintos de los que tiene turnos, EL SISTEMA muestra la
  leyenda «Cambiar el nombre o la dirección cambia cómo aparece el consultorio en la web de turnos (su página
  «consultorio=…») y en los recordatorios de turnos» y deja guardar igual. MIENTRAS el teléfono en edición está vacío,
  muestra además «Sin teléfono: turnos lo guarda como 0 y así lo van a ver sus recordatorios», y deja guardar igual.
- RF-61c: CUANDO el administrador abre el editor de un consultorio sin estilo propio, EL SISTEMA arranca el estilo con
  los colores iniciales de la app (no con los de la web de turnos), con la leyenda «Sin estilo propio: la web de turnos
  usa los colores del sitio y la app, los suyos. Estos son los colores de la app como punto de partida.». Abrirlo no
  cuenta como cambio sin guardar. Si el administrador toca «Guardar estilo», el consultorio pasa a tener estilo propio
  con esos valores. Reemplaza el punto de partida de RF-2.
- RF-61d: CUANDO el estilo de un consultorio está a medias o tiene valores inválidos, EL SISTEMA muestra en cada campo
  faltante o inválido su color inicial de la app (antes, el valor por defecto del formulario de la web), con el aviso de
  RF-3. Reemplaza ese punto de RF-3.
- RF-61e: EL SISTEMA distingue dos acciones con nombres distintos:
  - «Restablecer los colores de la app» (en el alta y en el editor): vuelve a poner los colores iniciales de la app en
    los campos, **sin pedir nada a turnos**; lo que quede se guarda con «Agregar en turnos» o «Guardar estilo»;
  - «Volver al estilo por defecto» (solo en el editor, RF-13, sin cambios): pide a turnos que el consultorio quede **sin
    estilo propio**, con su confirmación.

**Lo que ven el médico, la secretaria y el login después de editar:**
- RF-61f: EL SISTEMA actualiza el nombre, la dirección y el teléfono de los consultorios que vienen en el catálogo común
  con el mismo refresco de RF-30 (al iniciar sesión y en cada arranque con sesión guardada), sin pedidos nuevos. Así el
  médico y la secretaria ven el nombre nuevo en la cabecera de la barra lateral (RF-24). Es una excepción, solo para
  esos tres datos, a la regla de la 007 de que el catálogo común no cambia los datos de un consultorio ya conocido; el
  estado y la vigencia siguen como en la 007.
- RF-61g: El login tematizado toma el nombre nuevo en su próxima consulta pública (RF-40), sin cambios.

**Alta con ícono y colores:**
- RF-62: CUANDO el administrador carga un consultorio nuevo, EL SISTEMA ofrece, además de nombre, dirección y teléfono,
  elegir el ícono (con la validación de RF-16 y RF-17) y los cinco colores y el tipo de letra (RF-7 y RF-8), con la vista
  previa (RF-9) y los avisos de contraste (RF-10).
- RF-63: EL SISTEMA arranca el estilo del alta con los colores iniciales de la app, sin aviso de contraste, y ofrece
  «Restablecer los colores de la app» (RF-61e).
- RF-63b: SI un color del alta no tiene el formato válido, ENTONCES EL SISTEMA lo marca como en RF-8 y no deja tocar
  «Agregar en turnos» hasta corregirlo o restablecer los colores. No agrega el consultorio sin el estilo por eso.
- RF-64: CUANDO el administrador toca «Agregar en turnos», EL SISTEMA hace tres pasos seguidos, cada uno recién cuando
  turnos confirmó el anterior:
  1. crea el consultorio con nombre, dirección y teléfono (el alta de la 007, sin cambios: el teléfono es obligatorio);
  2. si el estilo del alta está tocado, guarda los seis valores como en RF-11; si no, no lo manda y el consultorio queda
     sin estilo propio;
  3. si hay una imagen válida elegida, la sube como en RF-16 y RF-18; si no, queda sin ícono.
  Avisa el resultado («Consultorio «<nombre>» agregado en turnos.», más el del estilo y el del ícono si se mandaron) y
  vacía el formulario del alta cuando el paso 1 salió bien.
- RF-64b: MIENTRAS corren los tres pasos, EL SISTEMA:
  - muestra «Agregando…» en el botón y no deja tocar «Agregar en turnos» de nuevo;
  - en cuanto el paso 1 sale bien, muestra la fila nueva en el listado con «Guardando…» hasta que terminan los pasos 2 y
    3, y no deja mandar otro cambio de ese consultorio (RF-14);
  - sigue con los pasos aunque el administrador cambie de solapa o salga de «Administración», y muestra el resultado
    donde esté, como en RF-15b. Si la app se cierra a la mitad, vale lo que informe turnos en la próxima lectura.
- RF-64c: SI el formulario del alta tiene algo cargado (un dato escrito, el estilo tocado o una imagen elegida) y el
  administrador sale de la solapa o de «Administración», ENTONCES EL SISTEMA pregunta «Hay un consultorio nuevo sin
  agregar. ¿Descartarlo?» (botones «Descartar» y «Seguir editando»). «Actualizar» y abrir el editor de otro consultorio no
  vacían el formulario del alta y no preguntan.
- RF-65: SI el paso 1 sale bien pero falla el paso 2 o el 3, ENTONCES EL SISTEMA:
  - avisa «Se agregó «<nombre>», pero no se pudo guardar <el estilo | el ícono>: <motivo>» (con los motivos de RF-12 o
    RF-19);
  - si falló el estilo, igual intenta el ícono;
  - no da por guardado lo que falló;
  - abre el editor de ese consultorio con lo que falló cargado como cambio sin guardar (el estilo elegido y la imagen
    elegida, que se conserva como en RF-19), para reintentar con «Guardar estilo» o «Subir ícono».
  SI turnos no tiene el pedido del estilo o del ícono (servidor viejo, RF-51), ENTONCES EL SISTEMA avisa «Se agregó
  «<nombre>», pero este turnos todavía no permite cambiar el estilo o el ícono desde la app», no intenta el paso que
  falta y no abre el editor para reintentar.
  SI falla el paso 1, ENTONCES EL SISTEMA no hace los pasos 2 y 3, muestra el motivo de la 007 y conserva todo lo cargado
  en el formulario (también la imagen elegida).
- RF-66: SI el alta reactiva un consultorio inactivo con el mismo nombre (RF-38 de la 007), ENTONCES EL SISTEMA, con el
  consultorio ya activo, le aplica el estilo (solo si está tocado) y el ícono elegido (si hay), con los pasos 2 y 3 de
  RF-64. La dirección y el teléfono siguen siendo los que tenía, como en la 007. Si no se tocó el estilo ni se eligió
  ícono, conserva los que tenía. Avisa:
  - «Se reactivó «<nombre>» con su dirección y su teléfono de antes.»;
  - si tenía estilo propio y se mandó uno: «Se reemplazó el estilo que tenía.»;
  - si tenía ícono y se subió uno: «Se reemplazó el ícono que tenía.».
- RF-66b: MIENTRAS el nombre del alta coincide (normalizado como en la 007) con un consultorio **inactivo** de la lista,
  EL SISTEMA muestra antes de agregar: «Ya hay un consultorio inactivo con ese nombre: al agregar se reactiva con su
  dirección y su teléfono, y se le aplican el ícono y los colores elegidos.». Es solo un aviso, con la lista del
  dispositivo; lo que pasa lo decide turnos en el paso 1.
- RF-67: SI turnos no responde el alta, ENTONCES EL SISTEMA no hace los pasos 2 y 3 y conserva el formulario. La próxima
  lectura del catálogo dice si el consultorio se creó; si se creó, el estilo y el ícono se cargan desde «Editar».

**Casos límite:**
- Cambiar el nombre o la dirección cambia lo que encuentra la página «consultorio=<texto>» de turnos (busca por
  coincidencia parcial del nombre o la dirección) y lo que dicen los recordatorios (usan dirección y teléfono). Es el
  efecto esperado: el editor lo avisa (RF-61b) y deja guardar.
- Renombrar a un nombre que tiene otro consultorio **inactivo**: se permite (como el alta de la 007, el duplicado solo
  cuenta contra activos).
- Renombrar al mismo nombre con otras mayúsculas o acentos (por ejemplo «Centro» → «centro»): no es duplicado, porque es
  el mismo consultorio; turnos guarda lo escrito.
- Guardar los datos sin cambios: no se puede, «Guardar datos» está deshabilitado (RF-57b). Si igual llegara a turnos,
  responde ok y no cambia nada.
- Nombre o dirección con espacios de más al principio o al final: no cuentan como cambio y se mandan recortados.
- Teléfono `0291 455-0000` y `2914550000`: son el mismo teléfono normalizado; no cuenta como cambio.
- Teléfono borrado al editar: se guarda; turnos guarda `0` y la app lo muestra vacío, con la leyenda de RF-61b.
- Un consultorio que ya tenía teléfono `0` (sin teléfono): se puede editar su nombre o su dirección sin escribir un
  teléfono.
- Dos administradores editan a la vez: gana el último guardado.
- Consultorio sin estilo propio abierto en el editor y cerrado sin tocar nada: sigue sin estilo propio (abrirlo no
  guarda nada, RF-61c).
- Alta sin tocar los colores: el consultorio queda sin estilo propio. La web de turnos usa los colores del sitio y la app
  los suyos.
- Alta con los colores cambiados y vueltos a dejar como estaban, o escritos con otras mayúsculas o sin `#`: no cuenta
  como tocado y queda sin estilo propio.
- Alta con un color inválido: no se puede agregar hasta corregirlo (RF-63b).
- Alta con una imagen inválida: RF-17 la rechaza al elegirla; el alta puede seguir sin ícono o con otra imagen válida.
- Alta que reactiva un consultorio que ya tenía estilo e ícono, sin tocar nada: conserva lo que tenía (RF-66).
- Tocar «Agregar en turnos» dos veces seguidas: el segundo toque no hace nada (RF-64b).
- Salir de «Administración» mientras corre el alta: los pasos siguen y el resultado se avisa (RF-64b).
- Alta sin conexión: no se puede agregar (como en la 007).
- Desactivar desde la fila el consultorio que está abierto en el editor con cambios: primero se pregunta por los
  cambios (RF-56c).
- Turnos sin el pedido de editar datos: RF-60. Estilo e ícono siguen andando, porque turnos ya los tiene en producción.

**Qué reemplaza, una vez aprobado:**
- En esta spec:
  - «Fuera de alcance»: «Cambiar nombre, dirección o teléfono de un consultorio» y «Cargar estilo e ícono en el mismo
    paso del alta del consultorio»;
  - RF-56 reemplaza la acción «Estilo e ícono» de la interfaz de RF-1;
  - RF-2: el editor de un consultorio sin estilo propio ya no arranca con los valores por defecto del formulario de la
    web sino con los colores iniciales de la app, y cambia la leyenda (RF-61c);
  - RF-3: los campos faltantes o inválidos se completan con los colores iniciales de la app (RF-61d); el aviso no cambia;
  - definición «Valores por defecto del formulario»: queda sin uso en la app (solo describe lo que muestra la web de
    turnos);
  - RF-6: la leyenda pasa a «Inactivo: activalo para cambiar sus datos, el estilo o el ícono», y la acción de la fila,
    a «Ver» (RF-56b, RF-61);
  - RF-11: el botón «Guardar en turnos» pasa a llamarse «Guardar estilo» (el aviso de resultado no cambia);
  - RF-13: sin cambios de texto; se aclara frente a «Restablecer los colores de la app» (RF-61e);
  - RF-30: el refresco también actualiza nombre, dirección y teléfono de los consultorios del catálogo común (RF-61f);
  - el contexto «nombre, dirección y teléfono siguen sin editarse» de «Relación con otras specs»;
  - «Usuarios»: el administrador también cambia en turnos nombre, dirección y teléfono de los consultorios activos.
- En la 007:
  - su «Fuera de alcance» deja de excluir nombre, dirección y teléfono (la nota ya está puesta, marcada como pendiente
    de aprobación);
  - RF-44 sigue: «nada local» = nada cambiado solo en el dispositivo; editar se hace en turnos;
  - la regla de que el catálogo común no cambia los datos de un consultorio ya conocido tiene una excepción: nombre,
    dirección y teléfono se actualizan con el refresco de RF-30 (RF-61f).
- **AGENTS.md**: la línea de los campos «solo locales» habla de la tarjeta del **médico** (consultorio, especialidad,
  teléfono y mail del médico) y no cambia. Hay que agregar que los datos del consultorio (nombre, dirección, teléfono,
  ícono y estilo) se guardan en turnos desde la pestaña «Consultorios», con la copia local actualizada recién con la
  respuesta. Esto lo propone el planificador y lo escribe quien tenga permiso sobre AGENTS.md.

**Cambio necesario en turnos** (autorizado por el usuario el 2026-12-28, solo en la copia local
`/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`, en la rama nueva `feature/consultorio-editar-api` desde
`origin/main`, que crea el usuario; sin push ni producción, que va aparte. El pedido exacto va en el plan):
- 7\. **Editar los datos de un consultorio**:
  - recibe nombre, dirección y teléfono;
  - nombre y dirección, obligatorios, recortados y dentro del largo de su columna, como en el alta;
  - teléfono **opcional**: si viene vacío (o no viene), turnos guarda `0`, porque la columna es un número obligatorio y
    no admite vacío; si viene, solo dígitos (después de quitar espacios, guiones y paréntesis) y hasta 15;
  - responde el teléfono como lo guardó (`0` cuando quedó sin teléfono), en la misma forma que el catálogo del
    administrador, y la app lo muestra vacío (definición «Sin teléfono»);
  - si otro consultorio **activo** (no el mismo) tiene el mismo nombre normalizado (la normalización del alta de la
    007), responde «duplicado» con el nombre existente y no cambia nada; turnos es quien decide el duplicado;
  - es solo del administrador («sin permiso» para los demás);
  - con un consultorio inactivo responde «inactivo» y no cambia nada;
  - si no existe, responde «consultorio no encontrado», distinto de «ruta inexistente»;
  - datos inválidos: responde «datos inválidos» con el campo;
  - cambia solo esos tres campos y la fecha de actualización (no toca ícono, estilo ni estado); con los mismos datos,
    responde ok sin cambiar nada;
  - devuelve la fila como el catálogo del administrador.
- El alta, el estilo y el ícono no cambian en turnos: el alta con ícono y colores son tres pedidos que ya existen
  (RF-64), y el catálogo común ya informa nombre, dirección y teléfono (RF-61f).

**Criterios de finalización de este cambio:**
- En la web (ventana de 1024 píxeles), en una tablet (800 dp) y en un teléfono (360 dp), el listado muestra la columna
  «Id» y las acciones sin desplazar la tabla, y «Editar» deja el título del editor a la vista.
- Con la copia local de turnos en la rama `feature/consultorio-editar-api`, el administrador cambia nombre, dirección y
  teléfono (y lo deja vacío) de un consultorio activo inventado, y la web de turnos local muestra los datos nuevos. Un
  médico de ese consultorio ve el nombre nuevo al volver a abrir la app.
- Un consultorio sin estilo propio abre el editor con los colores de la app y sin aviso de contraste.
- Un alta sin tocar colores queda sin estilo propio. Un alta con colores e ícono queda con los dos. Un alta que reactiva
  un consultorio inactivo le aplica lo elegido y lo avisa.
- Contra un turnos sin el pedido nuevo (producción de hoy), «Guardar datos» muestra el texto de RF-60 y el estilo y el
  ícono se siguen guardando.
- Los RF de lógica tienen tests en verde. Nada probado contra producción ni empujado al repo de turnos.

### Decisiones de este cambio (respuestas del usuario, 2026-12-28)

- **C-1:** alcanzan nombre, dirección y teléfono, más el ícono y los colores (RF-56).
- **C-2:** un botón por parte: «Guardar datos», «Guardar estilo» y «Subir ícono» (RF-56).
- **C-3:** un consultorio inactivo queda todo en solo lectura (RF-61; turnos responde «inactivo»).
- **C-4 (corregida por el punto 6 de la QA):** colores iniciales de la app: primario `#2c7b90`, secundario `#303f9f`,
  terciario `#009688`, título `#ffffff`, subtítulo **`#ffffff`** (antes `#d5ebf1`) y Arial. Así no arrancan con aviso
  de contraste (Definiciones nuevas).
- **C-5:** en el alta, sin tocar ningún color queda sin estilo propio; el estilo solo se guarda si se tocó algún valor
  (RF-64).
- **C-6:** si el alta reactiva un consultorio inactivo, se le aplican el ícono y los colores elegidos (estos solo si se
  tocaron) (RF-66).
- **C-7:** tres pedidos seguidos (crear, estilo, ícono), sin tocar el alta de turnos; si falla un paso después de
  crear, se avisa y se reintenta desde «Editar» (RF-64, RF-65).
- **C-8:** al cambiar el nombre o la dirección, el editor muestra una leyenda y deja guardar igual (RF-61b).
- **Turnos:** editar los datos se agrega en la copia local, en la rama nueva `feature/consultorio-editar-api` desde
  `origin/main` que crea el usuario, sin push.
- **QA punto 1 (usuario):** el refresco de RF-30 también actualiza nombre, dirección y teléfono para el médico y la
  secretaria; el login lo toma en su próxima consulta pública; sin pedidos nuevos (RF-61f, RF-61g).
- **QA punto 5 (usuario):** al editar, el teléfono es opcional; en el alta sigue obligatorio. Nombre y dirección
  siguen obligatorios (RF-57, turnos 7).
- **QA punto 6 (usuario):** subtítulo inicial blanco `#ffffff` (C-4 corregida).
- **QA punto 11 (usuario):** un consultorio sin estilo propio arranca en el editor con los colores de la app; cambian
  RF-2 y RF-3 (RF-61c, RF-61d); los dos botones parecidos quedan como «Restablecer los colores de la app» y «Volver al
  estilo por defecto» (RF-61e).

### Decisiones del planificador (confirmadas por el usuario al aprobar, 2026-12-28)

- **QA 2:** RF-55 con tres anchos concretos: web ≥ 1024 px y tablet de 800 dp, con todas las columnas; teléfono de
  360 dp, con nombre, Id y acciones siempre visibles y el resto en segunda línea o desplazable.
- **QA 3:** RF-56 comprobable: el título «Editar «<nombre>»» queda visible sin desplazar, en los tres anchos. Un solo
  editor abierto por vez.
- **QA 4:** un color inválido en el alta no deja agregar hasta corregirlo (RF-63b). «Tocado» se compara con los colores
  normalizados y el tipo de letra por cuál es.
- **QA 5 (cómo):** el teléfono vacío se guarda como `0` en turnos y la app muestra `0` como «sin teléfono»; leyenda que
  avisa que los recordatorios lo verán como 0 (RF-61b).
- **QA 7:** avisos de la reactivación («Se reactivó…», «Se reemplazó el estilo/el ícono que tenía») y aviso previo
  cuando el nombre coincide con un consultorio inactivo de la lista (RF-66, RF-66b).
- **QA 8:**
  - los tres pasos del alta siguen aunque el administrador salga de la pantalla;
  - el botón queda en «Agregando…» y no se puede tocar dos veces;
  - la fila nueva muestra «Guardando…»;
  - salir con un alta a medio cargar pregunta; «Actualizar» y abrir otro editor no la vacían;
  - si falla el paso 2 o el 3, el editor del consultorio nuevo se abre con lo que falló (incluida la imagen) para
    reintentar (RF-64b, RF-64c, RF-65).
- **QA 9:** con un turnos sin el pedido del estilo o del ícono, el alta avisa con el texto de RF-51 y no abre el editor
  para reintentar (RF-65).
- **QA 10:** el duplicado lo decide turnos (excluye al mismo consultorio y cuenta solo los activos); la app no lo
  controla antes (RF-58). El aviso de RF-66b es solo informativo.
- **QA 11 (alcance):** además de RF-2, también RF-3 completa los campos faltantes o inválidos con los colores de la app
  (RF-61d), para que el editor tenga un solo punto de partida. Agregué «Restablecer los colores de la app» también en
  el editor.
- **QA 12:** desactivar o activar el consultorio abierto: primero pregunta por los cambios sin guardar; no se puede con
  un guardado en curso; después el editor pasa a «Ver» o a «Editar» (RF-56c).
- **QA 13:** en un consultorio inactivo la acción se llama «Ver» y abre el editor en solo lectura (RF-56b).
- **QA 14:** «Guardar datos» queda deshabilitado sin cambios. Recortar espacios no cuenta como cambio, y el teléfono se
  compara normalizado (solo dígitos, sin ceros a la izquierda; vacío = `0`) (RF-57b).
- **QA 1 (alcance):** RF-61f actualiza los tres datos de **todos** los consultorios que vienen en el catálogo común, no
  solo el del tema (el pedido ya los trae).

Este cambio no tiene dudas abiertas.

## Dudas abiertas

Ninguna que solo pueda responder el usuario, salvo que no acepte alguna de las decisiones D1 a D18. El cambio aprobado
del 2026-12-28 tampoco tiene dudas abiertas.
