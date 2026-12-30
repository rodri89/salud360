# Spec 013 — Foto del médico: el administrador la carga desde la app

Estado: **aprobada por el usuario el 2026-12-30** (segunda versión, corregida tras la QA del reviewer), con todas las
«Decisiones a confirmar». Las dudas D-1 a D-3 y el punto 1 de la QA los decidió el usuario (ver «Decisiones tomadas»).
Plan y tareas en `plan.md` y `tasks.md`.

## Relación con otras specs

- **Reusa la 010** (colores e ícono del consultorio): las mismas reglas de imagen válida, los mismos motivos de rechazo,
  el aviso de «Guardando…», el resultado con la respuesta de turnos y que salir de la pantalla no corte el pedido.
- **Usa la 005 y la 007**: la pestaña «Médicos» del panel muestra solo los médicos activos, y lo que se guarda en turnos
  cambia la copia del dispositivo recién con la respuesta.
- AGENTS.md dice que los demás campos de la tarjeta del médico (consultorio, especialidad, teléfono y mail) siguen
  siendo solo locales. La foto **no** es uno de ellos: con esta spec se guarda en turnos.

## Contexto y objetivo

Pedido del usuario (2026-12-30): «me falta agregar la foto del especialista, no tenemos esa opción, podés agregarla, que
el admin pueda cargar la foto».

Lo que se vio (2026-12-30):

**En la app:**
- La foto del médico se ve, redonda, en tres lugares:
  - la cabecera de la barra lateral, para el médico de la sesión o el que eligió la secretaria;
  - el selector de médico de la secretaria;
  - la agenda del día vista por la secretaria.
- Sin foto, o mientras carga, se ven las iniciales.
- La app pide la foto a turnos sin sesión, por el número del médico. La recuerda en memoria mientras la app está abierta
  y no la vuelve a pedir, aunque cambie.
- No hay copia de la foto en el dispositivo; sin conexión se ven las iniciales.
- El dispositivo ya guarda, por médico, el nombre del archivo de la foto que informa turnos.
- La tarjeta del médico en la pestaña «Médicos» del panel no muestra la foto y no deja cambiarla.

**En turnos:**
- Cada médico tiene una foto (un archivo con nombre propio, o la imagen por defecto de turnos si no tiene).
- **La web de turnos**:
  - deja cambiarla solo al administrador;
  - la guarda deformada a 300 × 300, sin controlar tipo ni tamaño y sin borrar el archivo anterior;
  - si se envía el formulario sin archivo, el médico queda sin foto.
- **La API de Salud 360**:
  - solo deja **pedir** la foto (sin sesión, con caché de un día en el navegador) o saber que no tiene (código propio
    «sin foto»);
  - no deja subirla ni quitarla.
- La foto es la misma que ven los pacientes en la web de turnos y en el sitio de un consultorio que usa la API pública.

**Objetivo:** que el administrador suba y quite la foto de cada médico desde la app, con el mismo resultado que en la
web de turnos (es la misma foto que ven los pacientes), y que la app muestre la foto nueva sin tener que reabrirse en el
dispositivo donde se cambió.

## Usuarios

- **Administrador**: ve la foto de cada médico activo en su tarjeta de la pestaña «Médicos», y la sube o la quita.
- **Médico y secretaria**:
  - no cambian fotos;
  - ven la foto donde ya la ven hoy (barra lateral, selector de médico y agenda), con conexión, como hoy.
- **Pacientes** (fuera de la app): ven en la web de turnos la foto que cargó el administrador desde la app.
- No depende de las historias clínicas habilitadas ni de tener agenda.

## Historias de usuario

- HU-1. Como administrador, quiero ver la foto actual de cada médico en su tarjeta, para saber cuál tiene cargada.
- HU-2. Como administrador, quiero subir la foto de un médico desde la app (web, Android o iOS), para no tener que entrar
  a la web de turnos.
- HU-3. Como administrador, quiero que la foto no quede deformada aunque no sea cuadrada.
- HU-4. Como administrador, quiero quitar la foto de un médico.
- HU-5. Como médico o secretaria, quiero ver la foto nueva sin reinstalar ni esperar un día.

## Definiciones

- **Foto del médico**: la imagen que turnos guarda para ese médico. Es la misma que ve el paciente en la web de turnos.
- **Sin foto**: turnos informa la imagen por defecto (`medico_sin_foto.png`) o ninguna. Se ven las iniciales.
- **Versión de la foto**: el nombre del archivo que informa turnos. Cambia con cada subida y vuelve al de por defecto al
  quitarla.
- **Imagen válida para la foto**: la misma definición de la 010 para el ícono: PNG o JPEG reconocido por su contenido, de
  hasta 2 097 152 bytes, que se puede abrir y mide como mucho 4096 píxeles de ancho y de alto.
- **Recorte al centro**: el cuadrado más grande que entra en la imagen, centrado (en una imagen de 600 × 400, el cuadrado
  de 400 × 400 que deja 100 píxeles afuera a cada lado). Turnos guarda ese cuadrado en 300 × 300, sin deformar.

## Requisitos funcionales

### Ver la foto en el panel
- RF-1: CUANDO el administrador abre la tarjeta de un médico en la pestaña «Médicos», EL SISTEMA muestra la foto actual
  del médico (o «Sin foto» con sus iniciales), con las acciones «Subir foto» y, si tiene foto, «Quitar foto».
- RF-2: EL SISTEMA decide entre «Sin foto» y «No se pudo cargar la foto» con la versión que tiene guardada del médico,
  porque turnos responde lo mismo («sin foto») cuando el médico no tiene foto, cuando falta el archivo y cuando el médico
  no existe:
  - si la versión guardada es «sin foto» (RF-17), muestra «Sin foto» con las iniciales y no pide nada;
  - si la versión guardada es un archivo propio y turnos responde «sin foto», no responde o falla, muestra las iniciales
    con el aviso «No se pudo cargar la foto» y deja subir otra.
- RF-3: SI la foto descargada está en un formato que la app no puede dibujar (por ejemplo, una subida desde la web de
  turnos como GIF o WebP), ENTONCES EL SISTEMA muestra las iniciales con el aviso «La foto está en un formato que la app
  no muestra; subí una PNG o JPEG», y no la vuelve a pedir hasta que cambie su versión.

### Subir la foto
- RF-4: CUANDO el administrador elige una imagen (en web, Android o iOS), EL SISTEMA la valida con la definición de
  imagen válida. Si la acepta, la muestra en la vista previa igual que se ve en la barra lateral: recortada al centro
  (definición) y en un círculo. Muestra el aviso «Se guarda un cuadrado al centro de la imagen, en 300 × 300», y la manda
  a turnos solo cuando el administrador toca «Subir foto».
- RF-5: SI la imagen elegida no es válida, ENTONCES EL SISTEMA no la manda y muestra el motivo, con los mismos textos de
  la 010:
  - «Solo PNG o JPEG», también para HEIC, WebP o GIF, con la sugerencia de exportarla como JPEG;
  - «La imagen supera los 2 MB»;
  - «La imagen está dañada o no se puede abrir»;
  - «La imagen mide más de 4096 píxeles de lado».
- RF-6: CUANDO turnos confirma la foto nueva, EL SISTEMA:
  - muestra la foto que turnos guardó (300 × 300, recortada al centro) en la tarjeta;
  - avisa «Foto de «<médico>» guardada en turnos.»;
  - la usa en ese mismo dispositivo sin reabrir la app (en la web, sin recargar la página) en la barra lateral, el
    selector de médico y la agenda (RF-13). Esto vale también si en ese dispositivo se cierra la sesión del administrador
    y entra otra (un médico o una secretaria) sin reabrir la app.
- RF-7: SI turnos rechaza o no responde la subida, ENTONCES EL SISTEMA:
  - muestra el motivo: sin permiso, médico inexistente, imagen inválida (con los textos de RF-5) o sin conexión;
  - sigue mostrando la foto anterior como la vigente;
  - conserva la imagen elegida para reintentar.

### Quitar la foto
- RF-8: CUANDO el administrador toca «Quitar foto», EL SISTEMA pide confirmación con el texto «¿Quitar la foto de
  «<médico>»? Va a quedar sin foto en la app y en la web de turnos.» (botones «Quitar foto» y «Cancelar»). Con la
  confirmación, pide a turnos que vuelva a la imagen por defecto y, cuando turnos confirma, muestra «Sin foto» y avisa
  «Foto de «<médico>» quitada en turnos.».
- RF-9: EL SISTEMA solo quita la foto con «Quitar foto». Subir una foto nueva reemplaza la anterior; no hay forma de
  quedar sin foto por error (al revés que el formulario de la web de turnos sin archivo).

### Durante el guardado
- RF-10: MIENTRAS hay una subida o un quitado en curso para un médico, EL SISTEMA muestra «Guardando…» en su tarjeta y no
  deja mandar otro cambio de la foto de ese médico.
- RF-11: SI el administrador cierra la tarjeta, cambia de solapa o sale de «Administración» con un pedido en curso,
  ENTONCES EL SISTEMA no lo cancela y, con la respuesta de turnos, muestra el aviso de resultado donde esté el
  administrador (como RF-15b de la 010).
- RF-11b: SI el médico deja de estar activo mientras su tarjeta está abierta (por ejemplo, el administrador lo desactiva
  en la pestaña «Usuarios»), ENTONCES EL SISTEMA saca la tarjeta de la pestaña «Médicos», como hoy. Si había una subida o
  un quitado en curso, no lo cancela: con la respuesta de turnos actualiza la versión de la foto en la copia del médico
  (que se conserva, inactivo) y muestra el aviso de resultado.
- RF-12: MIENTRAS no hay conexión con turnos, EL SISTEMA deshabilita «Subir foto» y «Quitar foto», con el aviso «Sin
  conexión: la foto no se puede cambiar ahora». Usa el mismo criterio que la 010: no hay conexión desde que una lectura
  del panel o un pedido falla por falta de conexión, hasta que una lectura («Actualizar») vuelve a llegar a turnos.

### Mostrar la foto actualizada
- RF-13: EL SISTEMA recuerda las fotos descargadas en memoria **por versión** (no por médico). CUANDO la versión de la
  foto de un médico cambia en el dispositivo (por la respuesta de RF-6 o RF-8, o por una lectura de turnos), EL SISTEMA
  deja de usar la foto anterior y pide la nueva, sin reabrir la app. Con la misma versión no la vuelve a pedir mientras
  la app está abierta.
- RF-13b: SI la descarga de una foto falla, ENTONCES EL SISTEMA no recuerda el fallo para siempre: la vuelve a pedir la
  próxima vez que tiene que dibujarla, pasados 5 minutos del fallo, o cuando una lectura de turnos vuelve a informar esa
  versión.
- RF-13c: CUANDO se cierra la sesión, EL SISTEMA vacía las fotos recordadas en memoria. La sesión siguiente las vuelve a
  pedir según sus versiones.
- RF-14: EL SISTEMA pide la foto con su versión en la dirección (codificada para URL), de modo que ninguna caché del
  navegador o del dispositivo le devuelva una versión anterior a la que informa turnos.
- RF-15: En los demás dispositivos (por ejemplo, el del médico o el de la secretaria), EL SISTEMA muestra la foto nueva
  cuando ese dispositivo lee de nuevo los datos del médico en turnos: al iniciar sesión, al abrir la app con una sesión
  guardada o con «Actualizar» del panel. No hay consultas periódicas nuevas (D-1).
- RF-15b: EL SISTEMA (turnos, en la API pública) informa para la foto de cada profesional una dirección que **cambia con
  cada versión** de la foto (al subirla o quitarla) y es **la misma mientras la versión no cambia**. Así un paciente del
  sitio de un consultorio ve la foto nueva al recargar la página, y no la de hasta un día antes (D-2). La app no
  interviene.
- RF-16: EL SISTEMA no guarda una copia de la imagen de la foto en el dispositivo: sin conexión se ven las iniciales,
  como hoy. Sí guarda la versión (el nombre del archivo), como hoy.
- RF-17: SI turnos informa la foto de un médico como la imagen por defecto (`medico_sin_foto.png`) o vacía, ENTONCES EL
  SISTEMA la guarda como la versión «sin foto», la toma como un cambio de versión y muestra las iniciales. Ninguno de los
  dos valores se descarta como «sin dato»: es la forma en que turnos dice que no tiene foto. Solo un campo que no viene
  (servidor viejo) conserva lo guardado.
- RF-17b: SI el dispositivo tiene guardada una versión vieja porque el inicio de sesión de antes de esta spec ignoraba la
  imagen por defecto, ENTONCES EL SISTEMA la corrige en la próxima lectura de turnos (inicio de sesión, arranque con
  sesión guardada o «Actualizar»). Hasta entonces, RF-2 muestra «No se pudo cargar la foto», nunca una foto ajena.

### Dueño del dato y turnos viejo
- RF-18: EL SISTEMA trata la foto como dato de turnos: lo vigente es lo último que informó turnos, ningún cambio queda
  pendiente de envío en el dispositivo y ningún cambio se aplica antes de que turnos lo confirme.
- RF-19: SI turnos responde que no tiene el pedido para subir o quitar la foto (servidor viejo: «ruta inexistente»,
  distinto de «médico no encontrado»), ENTONCES EL SISTEMA muestra «Este turnos todavía no permite cambiar la foto desde
  la app» y no cambia nada. Ver la foto sigue funcionando como hoy.
- RF-20: EL SISTEMA no cambia nada más del médico al subir o quitar la foto. La versión nueva se guarda en la copia del
  dispositivo **sin marcarla como pendiente de envío** (dato de turnos, AGENTS.md).
- RF-20b: CUANDO el administrador edita los campos solo locales de la tarjeta del médico (consultorio, especialidad,
  teléfono, mail), EL SISTEMA no cambia la versión de la foto guardada, aunque la tarjeta se haya abierto antes de un
  cambio de foto: guardar esos campos nunca vuelve a una versión anterior.

## Requisitos no funcionales

- **Sin conexión**: la foto se ve solo con conexión, como hoy (RF-16). El administrador no puede cambiarla (RF-12).
- **Plataformas**: ver la foto, en web, Android e iOS. Subirla, en web, Android e iOS, con el selector de imágenes que ya
  usa la 010 (en iOS, el mismo puente).
- **Mismo efecto que la web**: lo que se sube desde la app se ve igual en la web de turnos y en el sitio del consultorio,
  porque es el mismo archivo. La app recorta al centro en vez de deformar; las fotos ya subidas desde la web no cambian.
- **Datos sensibles**: la foto de un médico ya es pública en la web de turnos. Los ejemplos de documentación y de pruebas
  usan médicos e imágenes inventados.
- **Cambios necesarios en la API de turnosonlinebb**: ver «Dependencias fuera de este repo». Confirmados por el usuario
  el 2026-12-30 (D-3): solo en la copia local, en la rama `feature/medico-foto-api` (ya creada desde `main` publicado,
  `c66ee3a`), sin push ni producción.
- **Base local**: sin cambio de esquema; ya se guarda el nombre del archivo de la foto de cada médico.
- **Dependencias nuevas**: ninguna. El recorte lo hace turnos con lo que ya usa para procesar imágenes.

## Dependencias fuera de este repo

En el **Laravel de turnos** (copia local `/Applications/MAMP/htdocs/TurnosOnlineBB/TurnosImage`, rama
`feature/medico-foto-api` ya creada desde `main` publicado `c66ee3a`; sin push ni producción, que va aparte). Los
pedidos 1 a 3 son de la API de Salud 360, solo para el administrador, con su test de reglas:

1. **Subir la foto de un médico** (pedido multiparte):
   - valida la imagen con las mismas reglas que el ícono del consultorio (tipo por contenido, tamaño, dimensiones,
     dañada);
   - recorta el cuadrado al centro y lo guarda en 300 × 300, con un nombre de archivo nuevo, en la misma carpeta que usa
     la web;
   - **no borra** el archivo anterior, como la 010: las páginas de la web de turnos arman la dirección con el nombre del
     archivo y una página cacheada puede seguir pidiéndolo;
   - cambia solo la foto del médico (y su fecha de actualización);
   - devuelve el médico con la foto nueva.
2. **Quitar la foto de un médico**:
   - deja la imagen por defecto (`medico_sin_foto.png`), sin borrar el archivo anterior;
   - repetirlo es ok;
   - devuelve el médico.
3. Los dos tienen respuestas distintas para:
   - «sin permiso» (no es administrador);
   - «médico no encontrado», distinto de la «ruta inexistente» de un turnos viejo;
   - «imagen inválida», por tipo, tamaño, dañada o dimensiones (los mismos códigos que el ícono).
   Aceptan cualquier médico existente, activo o no, como la web; la app solo los ofrece para los activos.
4. **Pedir la foto** (`GET /api/salud360/medicos/{id}/foto`, sin sesión, que ya existe) no cambia su respuesta.
   Acepta y descarta un parámetro de versión en la dirección, que es lo que usa la app (RF-14).
5. **API pública de turnos (D-2)**: la dirección de la foto de cada profesional (`foto_url`) pasa a llevar la versión de
   la foto (el nombre del archivo, codificado para URL) como parámetro. Así cada versión es una dirección distinta y la
   caché de un día no muestra la vieja (RF-15b).
   - Hoy la informa un solo pedido público: `GET /api/publico/consultorios/{id}` (la lista de profesionales). La arma
     un solo lugar (`ReservaPublicaService::datosProfesional`, `ReservaPublicaService.php:144`). Si otro pedido público
     la informa al implementar, lleva lo mismo.
   - Sin romper a los clientes actuales:
     - el campo sigue con el mismo nombre y el mismo significado (una dirección que devuelve la imagen, o nulo sin foto);
     - la dirección sin el parámetro sigue funcionando igual;
     - no cambia ningún otro campo ni otro pedido de la API pública.

## Casos límite

- **Foto no cuadrada**: se guarda el cuadrado del centro; la vista previa ya lo muestra así (RF-4).
- **Foto muy chica** (por ejemplo, 120 × 120): se acepta y turnos la agranda a 300 × 300 (se verá con menos nitidez).
- **Foto subida desde la web de turnos, deformada**: se ve como está; no se corrige.
- **Foto de la web en GIF o WebP**: RF-3. Nunca se ve una imagen rota y no se pide en bucle.
- **Imagen HEIC desde la galería de iOS**: se rechaza con la sugerencia de exportarla como JPEG (RF-5).
- **Dos administradores a la vez**: gana el último guardado. La app muestra lo que devolvió turnos.
- **Médico desactivado con la tarjeta abierta o con una subida en curso**: la tarjeta sale de la pestaña; la subida
  sigue, turnos la guarda (acepta inactivos), la copia del médico toma la versión nueva y se ve el aviso (RF-11b).
- **Médico que ya no existe en turnos**: la foto responde «sin foto»; con una versión propia guardada se ve «No se pudo
  cargar la foto» (RF-2) y subir responde «médico no encontrado» (RF-7).
- **Descarga que falló**: se vuelve a intentar a los 5 minutos al dibujarla, o con la próxima lectura (RF-13b).
- **Administrador cierra sesión y entra una secretaria sin reabrir la app**: ve la foto nueva; las fotos en memoria se
  vacían al cerrar sesión y se vuelven a pedir por versión (RF-6, RF-13c).
- **Administrador cambia el teléfono de la tarjeta después de subir la foto**: la foto sigue siendo la nueva (RF-20b).
- **Versión vieja guardada por un inicio de sesión anterior**: se corrige en la próxima lectura; mientras tanto se ve
  «No se pudo cargar la foto», nunca la foto de otro (RF-17b).
- **Nombre de archivo con espacios o acentos** (los de la web llevan el nombre original): la versión va codificada para
  URL en la dirección (RF-14, dependencia 5).
- **Médico que ve su propia barra lateral mientras el administrador le cambia la foto**: la ve al volver a abrir la app
  o al iniciar sesión (RF-15, D-1).
- **Paciente que tenía abierto el sitio de Espacio Moreno antes del cambio**: ve la foto nueva al recargar la página,
  porque la dirección nueva lleva otra versión (RF-15b).
- **Quitar la foto de un médico que ya no tenía**: «Quitar foto» no aparece (RF-1). Si igual llega a turnos, responde ok.
- **Turnos viejo**: RF-19. Ver la foto sigue igual.
- **Sin conexión**: se ven las iniciales y no se puede cambiar (RF-12, RF-16).

## Fuera de alcance

- Que el médico o la secretaria cambien fotos.
- Copia de la foto en el dispositivo para verla sin conexión.
- Recortar o corregir las fotos ya subidas desde la web de turnos.
- Cambiar la pantalla de la web de turnos (sigue deformando y quitando la foto si se envía sin archivo).
- Elegir a mano el recorte (mover o hacer zoom); se recorta siempre al centro.
- Fotos de secretarias o de administradores.
- Ver la foto en lugares de la app donde hoy no se ve.

## Criterios de finalización

- Con la copia local de turnos en la rama nueva, el administrador sube desde la app la foto de un médico inventado (una
  imagen no cuadrada) y la quita. La web de turnos local muestra la foto recortada al centro en 300 × 300, y después la
  imagen por defecto.
- En el mismo dispositivo, sin reabrir la app ni recargar la web, el administrador cierra sesión y entra una secretaria
  de ese médico (y después el médico): el selector, la agenda y la barra lateral muestran la foto nueva.
- Un turnos sin los pedidos nuevos muestra el aviso de RF-19 y la foto se sigue viendo.
- La API pública local informa para la foto una dirección distinta antes y después de subirla, y la misma en dos
  pedidos seguidos sin cambios. La dirección vieja, sin versión, sigue devolviendo la imagen.
- El archivo de la foto anterior sigue en la carpeta de turnos después de subir o quitar.
- Los RF de lógica tienen tests en verde; los de interfaz se verifican en `devWeb` contra la copia local de turnos.
- Ninguna fila del dispositivo queda pendiente de envío. Nada probado contra producción ni empujado al repo de turnos.

## Decisiones tomadas

- **Del usuario (2026-12-30):**
  - solo el administrador, en la tarjeta del médico de la pestaña «Médicos», con «Subir foto» y «Quitar foto»;
  - recorte al centro en 300 × 300 sin deformar, PNG o JPEG con los límites del ícono; las fotos ya subidas no cambian;
  - se ve con conexión, como hoy, sin copia offline; al cambiar, se actualiza sin reabrir la app (por la versión);
  - es la misma foto que ven los pacientes en la web de turnos.
- **Respuestas del usuario a las dudas (2026-12-30):**
  - **D-1 (a):** los otros dispositivos ven la foto nueva en la próxima lectura (al iniciar sesión, al abrir la app o con
    «Actualizar»), sin consultas periódicas (RF-15).
  - **D-2 (a):** la API pública de turnos manda la dirección de la foto con su versión, así el cambio se ve enseguida,
    sin romper a los clientes actuales (RF-15b, dependencia 5).
  - **D-3 (a):** confirmados los cambios en turnos, en la rama `feature/medico-foto-api`, ya creada desde `main`
    publicado (`c66ee3a`), sin push.
- **Tras la QA del reviewer (2026-12-30), punto 1:** turnos **no borra** el archivo de la foto anterior al subir ni al
  quitar, como la 010 (las páginas de la web de turnos arman la dirección con el nombre del archivo). Ya no aplican el
  borrado ni la regla de «foto compartida entre médicos».

## Decisiones del planificador (confirmadas por el usuario al aprobar, 2026-12-30)

1. Turnos acepta subir o quitar la foto de cualquier médico existente, activo o no (como la web). La app solo ofrece el
   cambio para los activos, que son los únicos que lista la pestaña «Médicos».
2. **QA 2 — «Sin foto» o «No se pudo cargar»** (RF-2): se decide con la versión guardada. Si es «sin foto», no se pide
   nada. Si es un archivo propio, cualquier «sin foto», falla o falta de respuesta de turnos es «No se pudo cargar la
   foto». Un médico inexistente se ve igual que un archivo que falta.
3. **QA 3 — fotos en memoria** (RF-13 a RF-13c): se recuerdan por versión, no por médico. Una descarga fallida se
   reintenta al dibujar pasados 5 minutos, o con la próxima lectura que informe esa versión. Al cerrar sesión se vacían.
4. **QA 4 — «mismo dispositivo»** (RF-6 y criterio): la app abierta en ese dispositivo, sin reabrirla ni recargar la web,
   también si cierra la sesión el administrador y entra un médico o una secretaria.
5. **QA 5 — campos locales y `dirty`** (RF-20, RF-20b): la versión nueva se guarda sin marcar pendiente de envío, y
   guardar los campos locales de la tarjeta nunca vuelve a una versión anterior de la foto.
6. **QA 6 — «sin foto»** (RF-17, RF-17b): la imagen por defecto y el valor vacío son la versión «sin foto»; solo un campo
   ausente conserva lo guardado. Lo que dejó mal guardado el inicio de sesión viejo se corrige en la próxima lectura.
7. **QA 7 — versión codificada para URL** (RF-14, dependencia 5), en la dirección que arma la app y en la de la API
   pública.
8. **QA 8 — RF-15b comprobable**: la dirección pública de la foto cambia con cada versión y es la misma mientras no
   cambia.
9. **QA 9 — pedidos públicos**: hoy `foto_url` sale solo en `GET /api/publico/consultorios/{id}`
   (`ReservaPublicaService::datosProfesional`, línea 144). Si al implementar aparece otro, lleva lo mismo.
10. **QA 11 — médico desactivado** (RF-11b): la tarjeta sale de la pestaña; el pedido en curso sigue, su resultado se
    aplica a la copia del médico (que se conserva inactivo) y se avisa.
11. **QA 12 — vista previa y sin conexión** (RF-4, RF-12): la vista previa es igual que la barra lateral (círculo,
    recorte al centro). «Sin conexión» usa el mismo criterio que la 010: desde que una lectura o un pedido falla por
    falta de conexión hasta que una lectura vuelve a llegar.
12. Una foto chica (menos de 300 px de lado) se acepta y turnos la agranda.
13. El pedido sin sesión que ya existe para pedir la foto acepta y descarta el parámetro de versión (dependencia 4). La
    dirección de la API pública sin el parámetro sigue andando (dependencia 5).

## Dudas abiertas

Ninguna.
