# Spec 008 — Licencia vencida: sin acceso en las webs ni en la app

Estado: aprobada (2026-12-05; el usuario confirmó RF-15)

> Numeración: transversal (`0xx`). **008 confirmado libre en todas las ramas por el reviewer (2026-12-05).** Toca las
> tres webs Laravel (odontología, pediatría y clínica), sus API Salud 360 (solo en la regla de licencia, RF-15 y RF-30) y
> la app; se trabaja en `hc_odontologia` y se avisa como cambio compartido.

## Contexto y objetivo

Pedido del usuario (2026-12-05): «quiero que en la web, si la licencia esta vencida no puedas ingresar, hoy si ingresas y
la licencia esta vencida si yo escribo en la url medico_home o algo asi, podes usar la pagina sin problemas, valida que en
la app tampoco pueda suceder eso».

**Cómo es hoy (relevado en el código, solo lectura; los nombres de clases y rutas viven acá y en el plan, no en los RF):**

- **Webs (odontología, pediatría y clínica, igual en las tres):** la licencia se mira **solo al iniciar sesión**
  (`LoginController::redirectPath`/`validarLicencia` y `RedirectIfAuthenticated`). Regla: la fila que devuelve
  `first()` de `users` unida a `medico_licencias` (sin orden explícito); si `fecha_aviso_expiracion` ≤ hoy ≤
  `fecha_expiracion_licencia` → **por vencer** (entra y pasa por `aviso_licencia_expirada`; se mira **antes** que
  `activo`, así que una fila inactiva dentro de esa ventana entra); si no, y la expiración es anterior a hoy o `activo` = 0
  → **vencida** (pone `activo` = 0 y lleva a `licencia_expirada`, **con la sesión abierta**); sin fila → error 500. «Hoy»
  se calcula llamando a `date_default_timezone_set('America/Argentina/Buenos_Aires')`, que cambia la zona horaria de todo
  el proceso. El middleware de las rutas del médico (`usuarioMedico`) solo mira `usuario_tipo` = 2: con la sesión
  abierta, escribir `medico_home` (o cualquier ruta del médico) deja usar la web con la licencia vencida. Las vistas
  `licencia_expirada` y `aviso_licencia_expirada` usan `Auth::user()` (sin sesión fallan). Los AJAX del médico (JSON) no
  manejan 401/403.
- **Administrador en las webs:** `usuario_tipo` = 1 en las tres (verificado en el `redirectPath` de cada una: `'1'` →
  `admin_home`). Los middlewares `usuarioAdmin` y `usuarioSecretaria` están vacíos. Las rutas que cambian
  `medico_licencias` son cuatro, iguales en las tres (`AdminController`, `MedicoLicencia::find` y guardar):
  `/update_exp_licencia`, `/update_aviso_licencia`, `/update_importe` y `/update_activo`. `Auth::routes()` (ingreso,
  salida, recuperar contraseña) está **dentro** del grupo `usuarioAdmin`. `/update_exp_licencia` hoy cambia solo la fecha:
  una licencia vencida (`activo` = 0) sigue inactiva aunque se le ponga una fecha futura.
- **API Salud 360:** valida la licencia en cada pedido con la misma regla que la web (en odontología, `LicenciaReglas`:
  menor id, «por vencer» antes que `activo`, hoy en Argentina); el panel de licencias de la app guarda con
  `PUT licencias/{medico}` (odontología, `LicenciaAdminReglas`; pediatría y HC general tienen lo suyo, 004 y 005).
- **App:** no hay forma de saltear la licencia por URL, por el `#` de la web ni con la sesión guardada (004 con su
  enmienda D22/D25). Lo que falta: **si la licencia vence con la app abierta, la sesión no se cierra**; un
  `403 licencia_vencida` solo deja los envíos «En espera» y el perfil se refresca solo después de iniciar sesión.

Objetivo: que un médico con la licencia vencida **no pueda usar** ni la web ni la app, en ningún momento, sin romper el
aviso de «por vencer», lo que hace la secretaria ni el panel del administrador; y que renovar la licencia baste para
volver a entrar.

## Usuarios

- **Médico** con una o más HC con licencia (pediatría, HC general/clínica, odontología): es a quien se le corta el acceso.
- **Secretaria de un médico con licencia vencida**: **no se bloquea** (decisión del usuario).
- **Administrador**: sin cambios en lo que hace; solo él puede cambiar licencias en la web (RF-11) y, al renovar, la
  licencia queda activa sola (RF-17, RF-30).

## Historias de usuario

- HU-1. Como dueño del sistema, quiero que un médico con la licencia vencida no pueda usar la web aunque escriba la
  dirección de una página a mano o tenga la sesión abierta.
- HU-2. Como dueño del sistema, quiero que si la licencia vence mientras el médico usa la app, la app se cierre a la
  licencia vencida.
- HU-3. Como médico, quiero que lo que cargué y no se envió no se pierda y salga cuando renueve, y que nadie más lo envíe.
- HU-4. Como administrador, quiero que al poner una fecha nueva la licencia quede renovada sin otro paso.

## Definiciones

- **Ruta del médico (web)**: cualquier página o pedido en segundo plano reservado al médico en esa web.
- **Fila que manda**: si el médico tiene varias filas de licencia, la de **menor id**, como la API de la 102 (RF-30b);
  las demás se ignoran.
- **Hoy**: la fecha del día en hora de Argentina (RF-16).
- **Licencia vencida (web y API)**: sin fila; o fecha de vencimiento anterior a hoy; o **inactiva (`activo` = 0), siempre,
  aunque hoy esté dentro de la ventana de aviso** (RF-15).
- **Licencia por vencer**: activa y hoy entre la fecha de aviso y la de vencimiento.
- **Licencia vencida (app)**: la de la 004 con su enmienda D22/D25 —se consulta cada HC con licencia del médico y la app se
  cierra **solo si todas** contestan vencida— con «sin fila» contada como vencida (RF-28).
- **Rutas de licencia del administrador (web)**: las cuatro que cambian la licencia de un médico (vencimiento, aviso,
  importe y activo).

## Requisitos funcionales

### A. Las tres webs

- RF-1: CUANDO llega un pedido a **cualquier** ruta del médico, EL SISTEMA (la web) revisa la licencia de ese médico con
  la regla de las definiciones y el hoy de RF-16.
- RF-2: SI la licencia está vencida, ENTONCES EL SISTEMA **cierra la sesión** (sale, invalida la sesión y olvida el
  «recordarme») y lleva a la página «licencia expirada»; con la regla del ingreso, deja la licencia inactiva. (Decisión
  del usuario)
- RF-3: SI el pedido es en segundo plano (espera JSON), ENTONCES EL SISTEMA, además de cerrar la sesión, responde `403`
  con el código `licencia_vencida`; las páginas del médico lo manejan **en un solo lugar común a todas** (la plantilla del
  médico), para cualquier pedido en segundo plano: no muestran un error ni quedan colgadas, y van solas a «licencia
  expirada», que muestra su texto de siempre. Un `401` (sesión cerrada en otra pestaña) lleva al ingreso. (Decisión del
  usuario)
- RF-4: MIENTRAS la licencia esté por vencer, EL SISTEMA deja pasar cada pedido; el aviso de «por vencer» sigue
  apareciendo al ingresar, como hoy, y no en cada pedido.
- RF-5: CUANDO un médico con la licencia vencida inicia sesión, vuelve con el «recordarme» o entra después de recuperar la
  contraseña, EL SISTEMA no deja la sesión abierta: la cierra y muestra «licencia expirada».
- RF-6: SI el médico no tiene fila de licencia, ENTONCES EL SISTEMA lo trata como **licencia vencida** (RF-2, RF-5), en
  lugar del error 500 de hoy. (Decisión del usuario)
- RF-7: EL SISTEMA muestra la página «licencia expirada» **sin sesión**: muestra el texto de licencia vencida y el acceso a
  «Iniciar sesión».
- RF-8: CUANDO la licencia se renueva (RF-17, RF-30), EL SISTEMA deja entrar en el próximo ingreso, sin otro paso.
- RF-9: EL SISTEMA no bloquea a la secretaria de un médico con la licencia vencida: sus rutas siguen como hoy. (Decisión
  del usuario)
- RF-10: EL SISTEMA aplica la sección A igual en las tres webs (odontología, pediatría y clínica).
- RF-11: CUANDO llega un pedido a una ruta de licencia del administrador, EL SISTEMA (la web) exige una **sesión iniciada de
  administrador**; sin sesión responde como un pedido sin autenticar (lleva a iniciar sesión, o `401` si espera JSON) y con
  sesión de otro tipo de usuario responde `403`, **sin cambiar nada** de la licencia. (Decisión del usuario, 2026-12-05)
- RF-12: EL SISTEMA no cambia el control de las **demás** rutas del administrador: el ingreso, la salida y la recuperación
  de contraseña siguen respondiendo **sin sesión** como hoy, y el login del médico, de la secretaria y del administrador
  sigue funcionando. El arreglo se aplica **solo** a las cuatro rutas de licencia.
- RF-13: EL SISTEMA mantiene el panel de licencias del administrador funcionando igual con su sesión (ver médicos, cambiar
  vencimiento, aviso, importe y activo).
- RF-14: SI el médico tiene varias filas de licencia, ENTONCES EL SISTEMA (la web, al ingresar y en cada pedido) usa la
  **fila que manda** (menor id), la misma que la API, y en esa fila escribe el «inactiva» de RF-2.
- RF-15: EL SISTEMA (la web **y la API Salud 360** de las tres) trata una licencia **inactiva como vencida siempre**,
  también dentro de la ventana de aviso. **Reemplaza** el orden actual de la web y de la 102 (RF-30b), que miraba «por
  vencer» antes que «activa». (Criterio del planificador: con RF-17 y RF-30 una licencia solo queda inactiva por
  vencimiento o porque el administrador la desactivó, y en los dos casos tiene que bloquear.)
- RF-16: EL SISTEMA calcula «hoy» en hora de Argentina **sin cambiar la zona horaria del resto de la web**: la revisión de
  cada pedido no puede alterar las fechas que la página guarda o muestra. (Restricción técnica, B3)
- RF-17: CUANDO el administrador pone en el panel de la web una fecha de vencimiento **posterior a hoy**, EL SISTEMA deja la
  licencia **activa** sola, en el mismo guardado. **Reemplaza** el comportamiento de hoy, que cambia solo la fecha y la deja
  inactiva. Desactivarla sigue siendo con «activo». (Decisión del usuario, 2026-12-05)

### B. La app

- RF-20: CUANDO cualquier pedido a la API de una HC con licencia (lectura o envío) responde `403 licencia_vencida`, EL
  SISTEMA vuelve a consultar la licencia de **todas** las HC con licencia del médico, como al iniciar sesión (004, D25).
- RF-21: EL SISTEMA también consulta la licencia mientras la app está **en primer plano** con la sesión de un médico: al
  volver al frente y cada 30 minutos; en segundo plano (o con la pestaña oculta en la web) no consulta. (Decisión del
  usuario, 2026-12-05)
- RF-22: SI la consulta de RF-20 o RF-21 da que **todas** las HC con licencia están vencidas (RF-28), ENTONCES EL SISTEMA
  **cierra la sesión** y muestra la pantalla de licencia vencida del ingreso, con su texto. (Decisión del usuario)
- RF-23: SI al menos una HC con licencia está vigente, ENTONCES EL SISTEMA no cierra la sesión: la HC vencida queda frenada
  como hoy (su pantalla dice licencia vencida y lo pendiente queda «En espera»); SI esa HC se renueva, ENTONCES se destraba
  en la siguiente consulta de RF-20 o RF-21, sin volver a ingresar.
- RF-24: SI la consulta no es concluyente (sin conexión, servidor caído, error), ENTONCES EL SISTEMA no cierra la sesión por
  eso y vuelve a intentar en la próxima ocasión de RF-20 o RF-21.
- RF-25: CUANDO cierra la sesión por licencia vencida, EL SISTEMA **conserva** en el dispositivo todo lo cargado y no
  enviado (odontología, HC general y pediatría), incluido un envío que estaba en curso y fue rechazado: no lo borra ni lo
  envía; sale cuando ese médico vuelve a ingresar con la licencia vigente. (Decisión del usuario)
- RF-26: EL SISTEMA sigue sin dejar saltear la licencia por la dirección (`#` de la web), por un enlace o con la sesión
  guardada: toda entrada pasa por la consulta del ingreso.
- RF-27: EL SISTEMA no cambia nada para la secretaria ni para el administrador (salvo RF-30 en su panel).
- RF-28: EL SISTEMA trata **«sin fila de licencia» como vencida** en la app, igual que la web (RF-6): al iniciar o
  restaurar la sesión y en RF-20 a RF-22. Un médico cuyas HC con licencia están todas vencidas o sin fila no entra (o se le
  cierra la sesión); si al menos una está vigente, entra y las vencidas o sin fila quedan frenadas. **Reemplaza**: la 004
  (P3, RF-21/RF-22 y su T3b: «sin fila → entra y solo esa HC queda frenada»); de la enmienda D25 de la 005, los casos «sin
  fila → entra» (médico solo de clínica sin fila; «una vencida y la otra vigente **o sin fila** → entra»); y la 102 RF-30
  («con *sin fila* entra y solo la HC de odontología queda sin poder usarse»). Lo demás de la 004, D25 y la 102 sigue
  igual. (Decisión del usuario, 2026-12-05)
- RF-29: EL SISTEMA envía lo pendiente de un médico **solo con la sesión de ese mismo médico**: mientras en el dispositivo
  entra otro médico (o nadie), queda guardado y «En espera», sin enviarse ni mostrarse como propio del otro; sale cuando
  su médico vuelve a ingresar con la licencia vigente. Vale para odontología, la HC general y pediatría. (Decisión del
  usuario, 2026-12-05)
- RF-30: CUANDO el administrador guarda en el panel de licencias de la app una fecha de vencimiento **posterior a hoy y
  distinta de la que tenía**, EL SISTEMA (la API que guarda licencias de cada HC) la deja **activa**, como la web (RF-17),
  salvo que en ese mismo guardado el administrador la marque inactiva (manda lo explícito). **Reemplaza** el «guarda si está
  activa tal como la manda el panel» de la 102 (RF-36) y lo equivalente del panel de pediatría (004, RF-17) y de la HC
  general (005, panel de licencias). (Decisión del usuario, 2026-12-05)

### C. Lo que no cambia

- RF-40: La API Salud 360 de las tres webs sigue validando la licencia en cada pedido con sus reglas actuales (incluida su
  gracia, si la tiene), **salvo** RF-15 (inactiva = vencida siempre) y RF-30 (renovar deja activa).
- RF-41: El texto y el período de aviso de «por vencer» no cambian.

## Riesgos conocidos de seguridad (fuera de alcance por decisión del usuario)

- **R-1. Controles vacíos de administrador y secretaria**: las rutas del administrador y de la secretaria no controlan
  quién llama. Las cuatro de licencia **se arreglan en esta spec** (RF-11 a RF-13); el resto del grupo de administrador
  (por ejemplo `/registrar`, `/vincular_secretaria_medico`, `/seleccionar_medico_admin`, las páginas `admin_*`) y las de
  secretaria **siguen sin control**.
- **R-2. Rutas compartidas sin sesión**: `alta_paciente_medico_secretaria`, `consultar_paciente`, `paciente_consultar`,
  `get_paciente_id` y otras se pueden llamar sin sesión (datos de pacientes).
- El usuario decidió (2026-12-05) **no arreglar en esta spec** lo que queda de R-1 ni R-2. Quedan para una spec aparte;
  esta spec no los empeora.

## Requisitos no funcionales

- RNF-1: Web, Android e iOS (app); las tres webs.
- RNF-2: La revisión de RF-1 es una lectura por pedido; sin cambios de esquema en ninguna base.
- RNF-3: Sin datos reales ni tokens en el repo; pruebas contra copias locales con datos inventados.
- RNF-4: Producción (cada web, sus API y la app) con aprobación aparte.
- RNF-5 (restricción y riesgo para el plan, B3): hoy la web fija la zona horaria global (`date_default_timezone_set`) al
  validar la licencia; si la revisión de cada pedido hiciera lo mismo, cambiaría la hora de todo lo que la web guarda o
  muestra en ese pedido. El plan calcula el día en Argentina con una zona explícita (sin tocar la global) y lo cubre con
  un test (con la zona global distinta, por ejemplo UTC, a las 22:00–23:59 de Argentina, el día es el de Argentina y la zona
  global no cambia).
- RNF-6 (para el plan): RF-29 obliga a revisar cada cola de la app (la de odontología de la 104, la de la HC general de la
  005 y el envío diferido y el motor de sincronización de pediatría) para que tome solo lo del médico de la sesión, con
  test por cola.

## Dependencias fuera de este repo

- **Web y API de odontología**: sobre la copia A (`main` ya sincronizado con producción B), en una rama nueva; local
  primero; producción con aprobación aparte. Coordinar con lo pendiente de subir de la 104 y la 103 en los mismos archivos.
- **Web y API de pediatría**: sobre el **código de producción** que pasa el usuario, con un commit «sincronizar con
  producción» primero en su repo y después una rama nueva; local primero; producción con aprobación aparte.
- **Web y API de clínica (HC general)**: igual que pediatría.
- **La rama base de cada web la fija el plan** (nombre y commit).
- En las tres webs: la revisión por pedido, el cierre de sesión y el `403` en segundo plano con su manejo común en la
  plantilla del médico, el ingreso que no deja la sesión abierta (también «recordarme» y recuperar contraseña), «sin fila»
  como vencida, la fila de menor id, «inactiva = vencida», el hoy de Argentina sin zona global, la página «licencia
  expirada» sin sesión, la renovación que activa (RF-17) y las cuatro rutas de licencia con sesión de administrador sin
  tocar el ingreso ni el resto del grupo; con su prueba (login de los tres tipos de usuario y panel antes y después).
- En las tres API Salud 360: «inactiva = vencida» (RF-15) y la renovación que activa al guardar licencias (RF-30).

## Casos límite

- Médico con la web abierta cuando vence la licencia: el siguiente clic o pedido en segundo plano lo saca a «licencia
  expirada» (RF-2, RF-3).
- Médico cargando una consulta larga sin guardar cuando vence (cambio de día): al guardar, el pedido recibe `403`, no se
  guarda nada y la página va a «licencia expirada»; lo tipeado se pierde, como hoy cuando vence la sesión (aceptado: el
  aviso de «por vencer» avisa antes).
- Pedido en segundo plano que estaba en curso cuando otra pestaña cerró la sesión: recibe `401` o `403` y se maneja igual
  (RF-3).
- Médico que escribe `medico_home` en la barra con la licencia vencida: no entra (RF-2).
- Médico con «recordarme» y licencia vencida: al volver no queda con sesión (RF-5).
- Médico que recupera la contraseña con la licencia vencida: el cambio de contraseña funciona, pero no queda con sesión
  (RF-5, RF-12).
- Médico «por vencer»: usa la web normalmente; ve el aviso al ingresar (RF-4).
- Licencia inactiva por el administrador con hoy dentro de la ventana de aviso: no entra (RF-15), ni a la web ni a la app.
- Médico con dos filas de licencia, la de menor id vencida y la otra vigente: está vencido (RF-14), igual en la web y en la
  API.
- Médico sin fila de licencia: no entra a la web (RF-6) ni a la app si no tiene otra HC vigente (RF-28).
- Médico con pediatría sin fila y odontología vigente: entra a la app; pediatría queda frenada (RF-28).
- Licencia vencida que el administrador renueva con una fecha futura (web o app): queda activa y el médico entra en su
  próximo ingreso (RF-8, RF-17, RF-30).
- Administrador que pone una fecha **pasada** o de hoy: no se reactiva sola.
- Pedido sin sesión (o de un médico) a una ruta de licencia: no cambia nada (RF-11).
- Administrador que inicia sesión y cambia una licencia desde el panel de la web: funciona como hoy, más RF-17 (RF-13).
- Página de ingreso, «olvidé mi contraseña» y salir sin sesión: siguen respondiendo (RF-12).
- Varias pestañas abiertas: la primera que pide algo cierra la sesión de todas; las demás van a «licencia expirada» o al
  ingreso en su siguiente pedido (RF-3).
- Revisión a las 23:59 y 00:00 de Argentina con el servidor en otra zona: vale el día de Argentina (RF-16).
- Secretaria de un médico vencido: sigue trabajando (RF-9).
- App con pediatría vencida y odontología vigente: no se cierra; pediatría queda frenada (RF-23); si se renueva pediatría
  con la app abierta, se destraba en la siguiente revisión (al volver al frente o a los 30 minutos).
- App con un envío en curso cuando vence: el envío queda «En espera» (rechazado con `403`), se revisa la licencia (RF-20) y,
  si se cierra la sesión, el envío se conserva (RF-25).
- App en segundo plano cuando vence: no consulta; al volver al frente consulta y se cierra (RF-21, RF-22).
- App con todas las HC vencidas y sin señal: no se cierra hasta que una consulta concluya (RF-24); los servidores igual
  rechazan cada pedido.
- App con pendientes del médico A y entra el médico B en el mismo dispositivo: lo de A no sale ni se le muestra a B; sale
  cuando A vuelve con licencia vigente (RF-29).
- App en la web con la sesión guardada y licencia vencida al recargar: no entra (RF-26).

## Fuera de alcance

- Arreglar R-2 y lo que queda de R-1 fuera de las rutas de licencia (decisión del usuario).
- Bloquear a la secretaria de un médico vencido.
- Cambiar las demás reglas de la API Salud 360 (fuera de RF-15 y RF-30), los textos de vencimiento o el resto del panel de
  licencias.
- Guardar en el navegador lo tipeado en una página de la web cuando se corta por licencia.
- Avisar por correo o en la app antes del vencimiento (más allá del aviso actual de la web).

## Criterios de finalización

- En las tres webs, contra copias locales: con la licencia vencida, inactiva (también en la ventana de aviso) o sin fila,
  ninguna ruta del médico se puede usar escribiendo la dirección, con la sesión abierta, con «recordarme» ni tras
  recuperar la contraseña; los pedidos en segundo plano llevan a «licencia expirada»; «por vencer» sigue entrando con su
  aviso; la secretaria sigue trabajando; «licencia expirada» funciona sin sesión; la zona horaria del resto de la web no
  cambia; las cuatro rutas de licencia rechazan sin sesión de administrador sin cambiar nada; el ingreso y el panel del
  administrador siguen funcionando; renovar con fecha futura deja la licencia activa.
- En la app: con todas las HC con licencia vencidas o sin fila, la sesión se cierra al recibir `403 licencia_vencida` o en
  la revisión en primer plano, sin perder lo pendiente; con una vigente, no se cierra; lo pendiente de un médico solo sale
  con su sesión; renovar desde el panel de la app deja la licencia activa.
- Tests en verde (app, webs y API).

## Dudas abiertas

Ninguna.

## Historial de decisiones

- 2026-12-05 (usuario, al pedir la spec): (1) en las tres webs, con licencia vencida, cualquier pedido a una ruta del
  médico cierra la sesión y lleva a «licencia expirada»; «por vencer» sigue pasando; los AJAX reciben `403
  licencia_vencida` y la página va sola a licencia expirada; (2) no se arreglan los middlewares vacíos ni las rutas
  compartidas sin sesión (riesgo conocido R-1 y R-2); (3) la secretaria no se bloquea; (4) en la app, si vence con la app
  abierta se cierra la sesión (al recibir `403 licencia_vencida` o en la revisión periódica), sin perder lo pendiente y
  con la regla D25; (5) pediatría y clínica sobre el código de producción con «sincronizar con producción» primero;
  odontología sobre A en una rama nueva. Además: sin fila = vencida en la web, «licencia expirada» sin sesión, la API
  Salud 360 no cambia.
- 2026-12-05 (usuario, respuestas a Q1 a Q3): (1) sin fila de licencia = vencida **también en la app** (RF-28 nuevo;
  reemplaza la 004 P3 y los casos «sin fila → entra» de D25); (2) revisión al volver al frente y cada 30 minutos (RF-21);
  (3) se arreglan **solo las rutas de licencia del administrador** para que exijan sesión de administrador
  (`usuario_tipo` 1): verificadas en las tres webs, son `/update_exp_licencia`, `/update_aviso_licencia`,
  `/update_importe` y `/update_activo` (RF-11 a RF-13); sin romper `Auth::routes()` (que está dentro del grupo de
  administrador), el login ni el panel; el resto de R-1 y R-2 sigue como riesgo conocido. Total: 24 RF.
- 2026-12-05 (revisión QA del reviewer, con observaciones; 008 confirmado libre en todas las ramas):
  - B1 (usuario): poner un vencimiento posterior a hoy deja la licencia activa sola, en el panel de las tres webs (RF-17)
    y en el de la app / la API que guarda licencias (RF-30); reemplaza el «solo cambia la fecha» de la web y el «activo
    tal como lo manda el panel» de la 102 RF-36, la 004 RF-17 y el panel de la 005. Así se cumple RF-8.
  - B2 (usuario): lo pendiente de un médico solo lo envía ese médico, en las tres colas (RF-29, RNF-6).
  - B3 (técnico): hoy en Argentina sin cambiar la zona horaria global, con test (RF-16, RNF-5).
  - Menores, con la sugerencia del reviewer y criterio del planificador: fila que manda = menor id como la API (RF-14);
    **inactiva = vencida siempre**, también en la ventana de aviso, en la web y en la API (RF-15; cambia la 102 RF-30b y
    el orden de la web, y por eso RF-40 suma esta excepción); la 102 RF-30 agregada a lo que reemplaza RF-28; casos límite
    web (consulta larga sin guardar, AJAX en curso, recordarme, recuperar contraseña) y app (envío en curso, renovada con
    la app abierta se destraba en la siguiente revisión, revisión solo en primer plano); RF-3 como manejo común en la
    plantilla del médico; `usuario_tipo` = 1 del administrador verificado en las tres webs; nombres de clases y rutas
    movidos al contexto; la rama base de cada web la fija el plan. Total: 30 RF.
