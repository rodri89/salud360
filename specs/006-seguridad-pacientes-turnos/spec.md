# Spec 006 — Control de acceso a las fichas de pacientes en la API Salud 360 de turnosonlinebb

Estado: **Borrador — pausada por decisión del usuario el 2026-11-10; sin plan ni tareas; requiere aprobación de la spec antes de planificar.**

> Pausada a pedido del dueño del producto («lo de seguridad no lo voy a hacer por ahora, dejalo por ahí en una spec»). Esta spec deja registrado el problema, lo que está verificado en el código y las decisiones que faltan, para retomarla más adelante (ver «Cómo se retoma»). Nada de esto se implementa hasta que el usuario apruebe la spec y pida el plan.

## Contexto y objetivo
La API Salud 360 de turnosonlinebb (la que usa la app con un token de sesión) tiene tres operaciones sobre fichas de pacientes que **no comprueban a quién pertenece el paciente**:

- la **búsqueda** de pacientes: es global, no tiene en cuenta al médico, y devuelve la ficha completa (teléfono, mail, domicilio, obra social, nota interna), incluidos los pacientes pendientes de activación y el paciente de bloqueo (DNI 99999), hasta 50 por consulta;
- la **lectura de una ficha**: cualquier usuario autenticado puede leer cualquier paciente, con la lista de médicos con los que está vinculado;
- la **edición de una ficha**: cualquier usuario autenticado puede editar cualquier paciente (y, si cambia el DNI a uno que ya existe, el servidor responde que ese DNI ya existe, con lo que sirve para averiguar qué DNI están cargados).

Son datos de salud de personas reales. Un médico o una secretaria con cuenta legítima —o quien consiga un token— puede leer o modificar fichas ajenas llamando a la API directamente, sin pasar por la app. Es un problema de privacidad y confidencialidad, no de pantalla.

Ya está hecho en entregas anteriores (contexto, **no es parte de esta spec**): la cartera de un médico devuelve la unión de los pacientes vinculados y los que tienen turno con él; el alta con un DNI ya existente de un paciente que no es del médico solo lo vincula y no pisa datos; y la app ya no muestra pacientes ajenos en la pestaña Pacientes. Pero eso es solo pantalla: la API sigue abierta.

**Objetivo:** que el servidor solo deje leer, editar y buscar fichas completas a quien tiene una relación legítima con el paciente (su médico, la secretaria de ese consultorio, el administrador), **sin impedir** los flujos legítimos de hoy, en particular dar turno a un paciente que todavía no está en la cartera del médico.

**La tensión central** (la spec la plantea y no la resuelve; ver «Opciones de diseño para la búsqueda» y las preguntas P1 a P3): la búsqueda es global *a propósito*. La agenda de la app la usa para dar turno a un paciente que todavía no está vinculado al médico. Restringirla sin más impide asignar turno a un paciente nuevo o de otro médico.

## Usuarios
- **Médico dueño:** médico con ficha activa; opera sobre sí mismo. Es el dueño de la relación con «sus» pacientes.
- **Médico ajeno:** un médico respecto de un paciente con el que no tiene relación (quizá sí la tiene otro médico).
- **Secretaria:** opera sobre los médicos de los consultorios que gestiona (activos). *Con permiso* sobre un paciente: está asociado a un médico de esos consultorios. *Sin permiso*: no lo está.
- **Administrador:** opera sobre cualquier médico (ver P5).
- **Médico dado de baja con sesión abierta:** hoy su token sigue vigente (ver Anexo A).
- **Paciente** (web y app de pacientes): es el titular de los datos que se protegen; no se relevó que use esta API (P15).

Aplica a todos los médicos y a todas las especialidades, con o sin agenda y con cualquier historia clínica: el dato protegido (la ficha del paciente) es de turnosonlinebb, que es su dueño.

## Historias de usuario
- HU-1. Como médico, quiero que nadie que no tenga relación con mis pacientes pueda ver ni modificar sus fichas, para cumplir con la confidencialidad que les debo.
- HU-2. Como secretaria, quiero ver y editar las fichas de los pacientes de los consultorios que gestiono, y solo esas.
- HU-3. Como médico o secretaria, quiero seguir pudiendo dar turno a un paciente que todavía no está en mi cartera, para no frenar la atención.
- HU-4. Como administrador, quiero poder resolver un problema con cualquier ficha sin tener que vincularme al paciente (sujeto a P5).
- HU-5. Como dueño del producto, quiero que un médico dado de baja deje de poder leer fichas aunque conserve un token vigente.
- HU-6. Como persona que usa la app publicada, quiero que el cambio no me rompa agenda, ficha ni edición mientras no me actualice.

## Definiciones
- **Paciente asociado a un médico:** tiene vínculo con él (bloqueado o no) **o** algún turno con él, de cualquier estado. Es la misma definición que ya usa la cartera del médico. Si se afina (por ejemplo, un turno cancelado hace años), va a P7.
- **Sus médicos** (de un usuario): para un médico, solo él mismo (si está activo); para una secretaria, los médicos activos de los consultorios activos que gestiona; para el administrador, todos los médicos activos (ver P5). Un médico dado de baja no tiene «sus médicos».
- **Paciente accesible para un usuario:** está asociado a al menos uno de sus médicos. Si el pedido indica un médico concreto, solo se evalúa contra ese médico.
- **Ficha completa:** todos los datos que hoy devuelve el servidor (identidad, contacto, domicilio, obra social, nota interna, estado).
- **Datos mínimos:** el subconjunto de identificación que se decida en P1 (por ejemplo, id, nombre, apellido y DNI).
- **Paciente de bloqueo:** el paciente especial de DNI 99999 que sirve para bloquear horarios; no es una persona.
- **Paciente pendiente:** se registró desde la app de pacientes y espera activación (estado «activo = 2») en un consultorio.
- **La búsqueda / la lectura / la edición:** las tres operaciones de la API descriptas en el contexto (rutas en el Anexo A).

## Opciones de diseño para la búsqueda (sin decidir; ver P1 a P3)
Todas dejan igual la búsqueda dentro de la cartera del médico (ficha completa); difieren en qué pasa con los pacientes **que todavía no están asociados**:

- **(a) Datos mínimos antes del vínculo:** la búsqueda sigue siendo global, pero para pacientes no asociados devuelve solo datos mínimos (nombre y DNI). La ficha completa llega recién cuando hay vínculo o turno. *Ventaja:* el flujo de dar turno casi no cambia. *Costo:* sigue permitiendo averiguar qué personas están en el sistema.
- **(b) DNI exacto para no asociados:** para pacientes no asociados solo se encuentra por DNI completo, no por texto libre ni por mail (con datos mínimos o con el resultado que se defina). *Ventaja:* se corta la exploración masiva. *Costo:* quien da turno tiene que saber el DNI.
- **(c) Dos operaciones:** una búsqueda restringida a la cartera del médico (ficha completa) y otra aparte, explícita, para «dar turno a un paciente nuevo» (con la limitación de (a) y/o (b)). *Ventaja:* la intención queda separada y es más fácil de auditar después. *Costo:* es lo que más cambia en servidor y app.
- **(d) Combinaciones o variantes** que se propongan al retomar.

Lo que cualquiera de las opciones tiene que respetar está en los RF marcados «[depende de P1]».

## Requisitos funcionales
Convención: **[depende de P#]** marca los RF cuya redacción final depende de una decisión abierta; los demás valen sea cual sea la decisión.

### Lectura y edición de una ficha
- RF-1: CUANDO un usuario autenticado pide la ficha de un paciente que es accesible para él, EL SISTEMA devuelve la ficha completa como hoy.
- RF-2: SI un usuario autenticado pide la ficha de un paciente que no es accesible para él, ENTONCES EL SISTEMA responde «no encontrado» con el mismo código y el mismo mensaje que usa para un paciente inexistente, sin ningún dato del paciente. [depende de P8: 404 vs 403]
- RF-3: CUANDO el pedido de lectura o edición indica un médico (parámetro opcional), EL SISTEMA exige que el usuario pueda operar sobre ese médico y evalúa el acceso solo contra él; SI no puede operar sobre ese médico, ENTONCES responde 403 `sin_permiso`, como ya hacen el resto de las operaciones del grupo, sin revelar si el paciente existe.
- RF-4: CUANDO el pedido de lectura o edición no indica médico, EL SISTEMA evalúa el acceso contra todos «sus médicos» del usuario.
- RF-5: EL SISTEMA, al devolver una ficha, incluye en la lista de médicos vinculados solo a los médicos sobre los que el usuario puede operar (el administrador, a todos). [depende de P5 para el administrador]
- RF-6: CUANDO un usuario autenticado edita la ficha de un paciente accesible para él, EL SISTEMA aplica la edición como hoy (solo pisa los campos recibidos).
- RF-7: SI un usuario edita una ficha que no es accesible para él, ENTONCES EL SISTEMA responde como en RF-2 y **no modifica nada**; la comprobación de acceso va **antes** de cualquier validación del contenido, de modo que un usuario sin acceso nunca recibe el aviso de «DNI ya existente» ni ningún otro dato sobre otras fichas.
- RF-8: SI un usuario con acceso cambia el DNI de una ficha a uno que ya pertenece a otro paciente, ENTONCES EL SISTEMA responde «DNI duplicado» como hoy. [revisar en P8: es una forma de averiguar que ese DNI existe]
- RF-9: MIENTRAS un vínculo entre el médico y el paciente está bloqueado por el médico, EL SISTEMA sigue considerando al paciente asociado a ese médico a efectos de leer y editar la ficha. [depende de P7]
- RF-10: EL SISTEMA no permite a ningún rol leer ni editar la ficha del paciente de bloqueo (no es una persona; la app solo necesita su identificador para bloquear horarios). [depende de P9]
- RF-11: MIENTRAS un paciente está pendiente de activación en un consultorio, EL SISTEMA lo considera accesible para los usuarios con permiso sobre ese consultorio, solo lo necesario para verlo y activarlo, y no para otros consultorios. [depende de P9]

### Búsqueda
- RF-12: EL SISTEMA exige las mismas condiciones de hoy para buscar (usuario autenticado, mínimo 2 caracteres, máximo 50 resultados).
- RF-13: CUANDO un usuario busca y el resultado incluye pacientes asociados a alguno de «sus médicos», EL SISTEMA devuelve de ellos la ficha completa como hoy. [depende de P1]
- RF-14: CUANDO un usuario busca y el resultado incluye pacientes que **no** están asociados a ninguno de «sus médicos», EL SISTEMA devuelve de ellos solo los datos mínimos que se decidan —o ninguno, según la opción elegida—, y **nunca** teléfono, mail, domicilio, obra social ni nota interna. [depende de P1]
- RF-15: EL SISTEMA decide el criterio de búsqueda permitido para pacientes no asociados (texto libre, DNI exacto, o ambos) y si el mail sigue siendo criterio de búsqueda. [depende de P2]
- RF-16: EL SISTEMA no devuelve en ninguna búsqueda de texto libre al paciente de bloqueo como si fuera un paciente más. [depende de P9]
- RF-17: CUANDO un usuario con permiso sobre un médico quiere dar turno a un paciente que **no** está asociado a ese médico (nuevo o de otro médico), EL SISTEMA le permite encontrarlo con los datos que alcancen para identificarlo y dar el turno, y al darlo el paciente queda asociado a ese médico (por turno); recién entonces la ficha completa pasa a ser accesible. [depende de P1 y P3]
- RF-18: EL SISTEMA sigue permitiendo a la app obtener el identificador del paciente de bloqueo para bloquear días y horarios, sin exponer la ficha. [depende de P9]
- RF-19: CUANDO la búsqueda indica un médico (parámetro opcional) y el usuario no puede operar sobre él, EL SISTEMA responde 403 `sin_permiso` y no devuelve resultados; SI no indica médico, ENTONCES evalúa contra todos «sus médicos». [depende de P1 y P4: si la búsqueda lleva médico]

### Listado de la cartera
- RF-20: EL SISTEMA devuelve en el listado paginado de pacientes solo los pacientes que cumplan lo que se decida en P6 (hoy incluye también los del consultorio, aunque no tengan relación con el médico). [depende de P6]

### Transversales
- RF-21: MIENTRAS un médico está dado de baja, EL SISTEMA no le permite leer ni editar fichas, aunque su token siga vigente (hoy sí puede).
- RF-22: SI se deniega un acceso, ENTONCES EL SISTEMA usa el formato de error de siempre (`ok`, `mensaje`, `codigo`) y no incluye ningún dato del paciente en el cuerpo, en el mensaje ni en el registro de errores.
- RF-23: EL SISTEMA conserva sin cambios el formato de las respuestas exitosas; los campos que no se devuelven en el modo de datos mínimos salen ausentes o vacíos de forma que la app publicada los tolere.
- RF-24: CUANDO se despliegue el cambio en el servidor, EL SISTEMA sigue permitiendo con la app publicada: dar turno desde la agenda, editar la ficha de un paciente propio, dar de alta un paciente y bloquear días (ver «Criterios de finalización»). [depende de P13]
- RF-25: CUANDO la app guarda una ficha y el servidor la rechaza por falta de acceso, EL SISTEMA muestra un mensaje que dice por qué no se pudo guardar y no deja la copia local como si estuviera guardada en turnosonlinebb.
- RF-26: EL SISTEMA nunca envía a turnosonlinebb una ficha completa construida a partir de una copia local que solo tiene datos mínimos: un dato que el médico no vio no se pisa con vacíos (constitución, principio 3).

## Matriz de acceso esperada (lectura y edición)
Para un paciente existente. Los resultados de «no accesible» dependen de P8 (aquí: «no encontrado»).

| Quién pide | Paciente | Lectura | Edición |
|---|---|---|---|
| Médico dueño | asociado a él por vínculo | permitida | permitida |
| Médico dueño | asociado a él solo por turno (sin vínculo) | permitida | permitida |
| Médico dueño | con vínculo bloqueado por él | permitida (P7) | permitida (P7) |
| Médico ajeno | asociado solo a otros médicos | no encontrado | no encontrado |
| Médico ajeno | sin ninguna asociación | no encontrado | no encontrado |
| Secretaria con permiso | asociado a un médico de un consultorio que gestiona | permitida | permitida |
| Secretaria sin permiso | asociado solo a médicos de consultorios que no gestiona | no encontrado | no encontrado |
| Secretaria | pedido con `medico_id` de un médico que no gestiona | 403 `sin_permiso` | 403 `sin_permiso` |
| Administrador | cualquiera | permitida (P5) | permitida (P5) |
| Médico dado de baja | cualquiera | 403 `sin_permiso` | 403 `sin_permiso` |
| Cualquiera | inexistente | no encontrado | no encontrado |
| Cualquiera | paciente de bloqueo (DNI 99999) | denegada (P9) | denegada (P9) |

Búsqueda: médico dueño, secretaria con permiso y administrador ven ficha completa de los pacientes de su alcance; de los demás, lo que resuelva P1 a P3.

## Requisitos no funcionales
- **Datos sensibles:** esta spec trata datos de salud de pacientes reales. En el repo, nada de datos reales, nombres, DNI ni tokens: los casos de prueba usan pacientes inventados y los E2E nunca van contra producción.
- **Compatibilidad hacia atrás:** hay una app publicada con la versión actual. El cambio se despliega **servidor primero**, con parámetros nuevos opcionales y degradación segura en la app; la app publicada debe seguir funcionando con el servidor nuevo (RF-24).
- **Sin conexión:** no cambia lo clínico ni lo local. La copia del dispositivo es caché; **no se limpia** lo que ya se descargó (ver riesgo 3 y P14).
- **Plataformas:** igual en web, Android e iOS.
- **Desempeño:** la comprobación de acceso no puede agregar una consulta por paciente al resultado de una búsqueda (se resuelve en bloque), y se verifica con un criterio medible al planificar.
- **Dueño del dato:** turnosonlinebb (identidad y pacientes). La regla de acceso se decide y se aplica en el servidor; la app no la reimplementa como única barrera.

## Casos límite
- **Paciente de bloqueo (DNI 99999):** sale hoy en la búsqueda y la app lo necesita para bloquear días; no debe poder editarse ni leerse como ficha (RF-10, RF-16, RF-18).
- **Paciente pendiente (activo = 2):** no tiene vínculo con un médico todavía; el consultorio tiene que poder verlo y activarlo (RF-11), y no los consultorios ajenos.
- **Paciente con turno pero sin vínculo:** está asociado (misma regla que la cartera): lectura y edición permitidas.
- **Paciente con vínculo bloqueado por el médico:** sigue asociado (RF-9, P7).
- **Paciente asociado a dos médicos:** cada uno accede; la lista de médicos vinculados que ve cada uno solo trae a los que él gestiona (RF-5).
- **Secretaria de más de un consultorio:** accede a los pacientes de los médicos de todos sus consultorios activos; si deja de gestionar un consultorio (vínculo inactivo), pierde el acceso a sus pacientes.
- **Médico que cambia de consultorio:** la asociación del paciente es con el médico, no con el consultorio (P4).
- **Turno cancelado:** hoy cuenta como asociación en la cartera; mantenerlo da acceso permanente a quien alguna vez tuvo un turno cancelado (P7).
- **Paciente nuevo sin ningún turno ni vínculo, buscado para dar turno:** RF-17 / P3.
- **Médico dado de baja con sesión abierta:** pierde el acceso a fichas (RF-21); sus pacientes siguen asociados a él pero nadie accede por él.
- **Edición de una ficha con DNI que ya existe:** RF-8 y RF-7.
- **Reintentos de la app con una ficha local mínima:** RF-26.

## Fuera de alcance
- La web antigua de turnosonlinebb (los controladores que están fuera del grupo de la API Salud 360).
- Autenticación y tokens (emisión, duración de seis meses, revocación, cierre de sesiones de médicos dados de baja): esta spec solo hace que el médico dado de baja no pueda leer fichas.
- **Auditoría y registro de accesos:** no se incluye; queda como **posible spec futura** (P12).
- Cifrado de los datos en reposo o en tránsito.
- Roles nuevos o cambios en los permisos de turnos, agenda, horarios o usuarios.
- Las APIs de la historia clínica de pediatría y de la HC clínica (repos aparte), que pueden tener el mismo problema: se deja como pregunta abierta (P11), no se cambia nada ahí.
- Borrar o limpiar fichas ya descargadas en los dispositivos (P14).
- La edición del paciente desde la web de pacientes.

## Riesgos
1. **Romper la app publicada:** restringir la búsqueda, la lectura o la edición puede cortar asignar turno, la ficha, la edición y el bloqueo de días. Mitigación: servidor primero, compatibilidad hacia atrás, y un período de transición (P13).
2. **El vínculo es de autoservicio:** hoy cualquier usuario con permiso sobre un médico puede vincularle un paciente ajeno con el alta por DNI (que además devuelve la ficha completa tal como está) o con el bloqueo por id, y desde ese momento el paciente pasa a ser «asociado». Si el acceso se decide solo por el vínculo, la restricción se esquiva con dos llamadas. Hay que decidir si esas operaciones entran en esta spec (P10).
3. **Copias locales ya descargadas:** la búsqueda guarda en el dispositivo la ficha completa de quien aparece en los resultados; el cambio en el servidor no las borra (P14).
4. **Ficha local mínima pisando datos:** si un dispositivo guarda datos mínimos de un paciente y luego se edita esa copia, el envío completo podría pisar con vacíos la ficha real (RF-26; constitución, principio 3).
5. **Pistas de existencia:** distinguir 403 de 404, el aviso de «DNI ya existente» y el alta por DNI permiten averiguar qué personas están en el sistema (RF-2, RF-7, RF-8, P8).
6. **Falsa seguridad:** si solo se restringe la app y no el servidor, la llamada directa sigue abierta; la regla tiene que vivir en el servidor.
7. **Otras APIs con el mismo problema** (HC de pediatría y HC clínica): quedarían abiertas aunque esta se cierre (P11).

## Dependencias
- **Servidor de turnosonlinebb (API Salud 360, repo aparte):** todos los cambios de comportamiento son ahí. Este repo no los implementa y **el servidor solo se cambia con la aprobación explícita del dueño del producto** (AGENTS.md). Orden de despliegue: servidor primero, compatible hacia atrás; después la app.
- **App Salud 360:** cambios menores de compatibilidad (mensajes de error, no pisar con vacíos, obtener el identificador del paciente de bloqueo de otra forma si hiciera falta); se detallan en el plan, si se aprueba. Hay que relevar de nuevo quién llama a cada operación antes de planificar (ver el Anexo A y «Cómo se retoma»).
- **Documentación de la API del servidor:** la nota «Pendiente (aparte)» sobre estas tres operaciones se cierra cuando se implemente.
- Relación con la spec 005 (agenda por médico): comparte el criterio de que el administrador opera sobre cualquier médico y la secretaria sobre los de sus consultorios.

## Criterios de finalización
Se verifican con pacientes y usuarios inventados, contra un turnosonlinebb local, nunca contra producción.
- Un médico no puede leer ni editar una ficha de un paciente al que no está asociado, ni llamando a la API directamente; recibe la misma respuesta que para un paciente inexistente.
- Una secretaria accede a los pacientes de los médicos de sus consultorios y solo a esos; con un médico que no gestiona recibe 403 `sin_permiso`.
- El administrador accede según lo que resuelva P5.
- Un médico dado de baja con token vigente no puede leer ni editar fichas.
- Un usuario sin acceso que intenta cambiar un DNI no recibe el aviso de «DNI ya existente».
- La búsqueda no devuelve teléfono, mail, domicilio, obra social ni nota interna de pacientes no asociados.
- **Con la app publicada y el servidor nuevo:** se puede dar turno a un paciente de la cartera y a uno nuevo (según lo decidido en P1 a P3), editar una ficha propia, dar de alta un paciente y bloquear un día.
- Cada RF tiene su prueba automática en el servidor (con la matriz de arriba) y, en la app, el cambio de compatibilidad se prueba con las reglas puras; lo de interfaz queda como lista de pasos para el usuario.
- La documentación de la API del servidor refleja las nuevas reglas.

## Dudas abiertas
Preguntas para el dueño del producto. Ninguna tiene respuesta todavía; ninguna se resuelve en esta spec.

- [NECESITA ACLARACIÓN] **P1 — Qué se ve antes del vínculo.** Para un paciente que no está asociado al médico, ¿la búsqueda devuelve nombre y DNI, solo el DNI, o nada? (opciones (a) a (d) de arriba). Es la decisión que más afecta a RF-13, RF-14, RF-17 y RF-19.
- [NECESITA ACLARACIÓN] **P2 — Cómo se busca a quien no es de la cartera.** ¿Texto libre, DNI exacto o ambos? ¿El mail sigue siendo criterio de búsqueda (hoy lo es)? Afecta a RF-15.
- [NECESITA ACLARACIÓN] **P3 — «Asignar turno a un paciente nuevo».** ¿Se resuelve con los datos mínimos de la búsqueda, o hay que darlo de alta antes (alta por DNI, que hoy devuelve la ficha completa de un DNI ajeno)? ¿Qué ve quien da el turno después de darlo? Afecta a RF-17.
- [NECESITA ACLARACIÓN] **P4 — Secretaria: por médico o por consultorio.** ¿Busca y accede por el médico que tiene elegido, o por todos los médicos de sus consultorios? ¿Cuenta el vínculo del paciente con el consultorio como asociación, o solo el del médico? Afecta a RF-3, RF-4 y RF-5.
- [NECESITA ACLARACIÓN] **P5 — Administrador.** ¿Ve y edita todo? ¿También las fichas de pacientes de médicos dados de baja? Hoy el administrador solo opera sobre médicos activos.
- [NECESITA ACLARACIÓN] **P6 — Listado de la cartera.** ¿Se acota a los pacientes asociados al médico, o sigue incluyendo a los del consultorio aunque no tengan relación con él? Afecta a RF-20.
- [NECESITA ACLARACIÓN] **P7 — Qué cuenta como asociado.** ¿Un turno cancelado o muy viejo sigue dando acceso? ¿Un vínculo bloqueado por el médico? Afecta a RF-9.
- [NECESITA ACLARACIÓN] **P8 — Códigos de error.** ¿404 `no_encontrado` para todo lo no accesible (para no filtrar la existencia), y 403 `sin_permiso` solo cuando se indica un médico que el usuario no puede gestionar? ¿Qué hacer con el aviso de «DNI ya existente» incluso para quien sí tiene acceso? Afecta a RF-2, RF-3 y RF-8.
- [NECESITA ACLARACIÓN] **P9 — Casos especiales.** Paciente de bloqueo: ¿nadie lo lee ni lo edita y la app obtiene su identificador de otra forma? Pacientes pendientes: ¿qué ve el consultorio antes de activarlos? Afecta a RF-10, RF-11, RF-16 y RF-18.
- [NECESITA ACLARACIÓN] **P10 — Operaciones vecinas.** El alta por DNI (devuelve la ficha completa de un DNI ajeno y vincula), el bloqueo por id (vincula cualquier paciente) y la activación (no comprueba que el paciente esté pendiente en ese consultorio) permiten esquivar la regla. ¿Entran en esta spec o en una aparte?
- [NECESITA ACLARACIÓN] **P11 — Otras APIs.** ¿Se revisa la misma regla en la API de la HC de pediatría y en la de la HC clínica? Si sí, ¿en esta spec o en una por historia clínica (numeración por centena, ver `specs/README.md`)?
- [NECESITA ACLARACIÓN] **P12 — Registro de accesos.** ¿Hace falta dejar constancia de quién leyó o editó una ficha (auditoría)? Si sí, es una spec aparte; esta solo deja el hueco señalado.
- [NECESITA ACLARACIÓN] **P13 — Compatibilidad y transición.** ¿Se hace un período donde el servidor solo registra los accesos que bloquearía, sin bloquear, para ver qué rompe antes de aplicarlo? ¿Cuánto tiempo conviven la app publicada y la nueva? ¿Se fuerza la actualización? Afecta a RF-24.
- [NECESITA ACLARACIÓN] **P14 — Fichas ya descargadas.** ¿Hay que limpiar de los dispositivos las fichas completas de pacientes que no son de la cartera, o se acepta que queden?
- [NECESITA ACLARACIÓN] **P15 — Otros consumidores.** Confirmar con el dueño del producto si algo más, fuera de este repo (otro cliente, un script), usa estas tres operaciones; en este repo solo se encontró la app (ver Anexo A).

## Cómo se retoma
1. **Relevar de nuevo quién llama a cada operación** (la app, otros consumidores; el Anexo A tiene el estado al 2026-11-10) y confirmar si el servidor o la app cambiaron desde entonces.
2. **Resolver las preguntas abiertas** con el dueño del producto, empezando por P1 a P3 (qué se ve antes del vínculo y cómo se da turno a un paciente nuevo): de ahí dependen la mayoría de los RF.
3. **Pasar a `@reviewer` la spec** ya con las respuestas, ajustar los RF marcados «[depende de P#]» y el estado «Decididas».
4. **Aprobar la spec** (el usuario) y recién entonces pedir el plan (con el orden de despliegue servidor primero y la aprobación explícita para tocar la API) y las tareas.

---

## Anexo A — Evidencia del estado actual (verificada el 2026-11-10; no son requisitos)
Es evidencia para quien planifique: rutas y líneas pueden moverse. Rutas relativas al repo del servidor de turnos (`routes/`, `app/Http/Controllers/Api/Salud360/`) y a este repo (app).

**Servidor (solo lectura)**
- Rutas de pacientes del grupo `salud360`, protegidas solo por el middleware `salud360` (token válido, tipo de usuario 1, 2 o 3): `routes/api.php:97-105` (grupo en `:40`, middleware en `:45`).
- La búsqueda: `PacienteController::buscar` (`PacienteController.php:105-127`). No llama a `resolverMedico`. Mínimo 2 caracteres (`:108`); DNI por prefijo, o apellido, nombre **o mail** (`:112-119`); `limit(50)` (`:121`); devuelve `formatearPaciente` completo.
- La lectura: `show` (`:132-145`): busca por id, devuelve la ficha y los `medicos[]` vinculados de **todos** los médicos; sin comprobación de acceso.
- La edición: `update` (`:211-232`): `Paciente::find`, cambia DNI (409 `dni_duplicado` en `:222-225`) y aplica los campos recibidos; sin comprobación de acceso.
- La ficha completa que se devuelve: `Salud360Controller::formatearPaciente` (`Salud360Controller.php:215-236`; incluye `telefono`, `domicilio`, `localidad`, `mail`, `nota`, obra social, `activo`).
- Operaciones que sí resuelven médico: `index` (`PacienteController.php:20-55`, que además incluye a los pacientes del consultorio por `paciente_secretarias`, `:38-43`), `vinculados` (`:67-100`), `store` (`:155-206`), `pendientes` (`:238-260`).
- Operaciones vecinas con el mismo agujero de fondo (P10): `activar` (`:265-294`, resuelve médico pero no comprueba que el paciente esté pendiente en ese consultorio) y `bloqueo` (`:299-315`, vincula cualquier paciente por id); `store` con un DNI existente de un paciente no asociado devuelve la ficha completa tal cual (`:195-205`).
- Definición de «asociado» ya implementada: `pacientesAsociados` (`:322-339`) y `estaAsociadoAlMedico` (`:342-346`): vínculo en `medico_pacientes` **o** turno con el médico en `turno_registrados`, de cualquier estado.
- Resolución de permisos: `puedeGestionarMedico` (`Salud360Controller.php:101-118`), `resolverMedico` (`:124-137`), `sinPermisoMedico` (`:140-143`, 403 `sin_permiso`); el médico propio se busca con `activo = 1` (`:75-78`); la secretaria, por consultorios activos vinculados (`SecretariaController.php:4602-4624`); el administrador, sobre médicos activos (`:109`).
- Un caso comparable que **sí** comprueba: `TurnoController::show` (`TurnoController.php:68-78`) y `porPaciente` (`:84-101`, resuelve el médico y filtra por él).
- La asignación de turno acepta cualquier `paciente_id` existente (`TurnoController.php:124-131`); el paciente de bloqueo se reconoce por DNI 99999 (`:140-141`).
- La documentación del propio servidor ya registra el problema: `md/API_SALUD360.md:296-297` («Pendiente (aparte)…») y `:831-833` (un médico dado de baja con token vigente puede seguir llamando a estas tres operaciones; los tokens no se revocan).

**App (este repo)**
- La búsqueda la usa la agenda para dar turno: `AgendaViewModel.buscarPacientes` (`features/turnos/.../AgendaViewModel.kt:165-171`) → `TurnosRepository.buscarPacientesRemotos` (`core/data/.../TurnosRepository.kt:86`) → `AgendaTurnosOnline.buscarPacientes` (`core/data/.../AgendaTurnosOnline.kt:792-800`), con las dos pantallas de `AgendaScreens.kt:606` y `:657`. Guarda cada resultado en la base local (`:798`), descartando el DNI 99999.
- La búsqueda también se usa para encontrar el identificador del paciente de bloqueo: `pacienteBloqueo` (`AgendaTurnosOnline.kt:914-921`, consulta por «99999»), llamado desde `:224` y `:236` (bloquear día). **Restringir la búsqueda sin más rompe el bloqueo de días.**
- La edición: `AgendaTurnosOnline.guardarPacienteRemoto` (`:900-912`), que manda **todos** los campos de la ficha local (`TobbPacienteEdicion`), llamada desde `PacientesViewModel.kt:198` vía `TurnosRepository.kt:97-98`. Si la copia local tuviera solo datos mínimos, pisaría con vacíos (RF-26).
- El alta por DNI: `enviarAltaPaciente` (`:859-869`) y `altaPacienteConFusion` (`:876-889`).
- Tolerancia del DTO a datos mínimos: en `TobbPaciente` (`core/data/.../network/tobb/TobbDtos.kt:125-142`) solo `id` es obligatorio; el resto tiene valor por omisión.
- **No se encontró en la app** llamada a la lectura de una ficha por id, al listado paginado, a pendientes, a activar ni a bloqueo de pacientes (ver el relevamiento de «Cómo se retoma»). Verificado por búsqueda de texto en el código al 2026-11-10; no descarta consumidores fuera de este repo (P15).
