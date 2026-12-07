# Tareas — Spec 103: HC de odontología, Deudores

Estado: aprobadas (2026-12-05). Plan: [plan.md](plan.md).

15 tareas en 4 etapas, **todas seguidas, sin parada intermedia** (decisión del usuario, 2026-12-05). Servidor: copia A (`/Applications/MAMP/htdocs/HCPediatria/public_html/odontologia/odontologia`),
rama `salud360-api`, commits locales sin push; tests con `php vendor/phpunit/phpunit/phpunit --testsuite Unit`. App: rama
`hc_odontologia`, `./gradlew`. Nada en producción.

## E1 — Servidor

- [x] **T1. Preparación.** RNF-4, RNF-5 — hecho 2026-12-05 (sin cambios en A): índices y foto en la memoria; datos inventados y limpieza en `/tmp/odo-103/` (fuera del repo); Unit 419 / 671
  - Hecho cuando: anotados en la memoria `SHOW INDEX` de `consultas`, `plan_tratamiento_pagos` y `medico_pacientes` y los
    conteos y `CHECKSUM TABLE` de partida; preparados los datos inventados de prueba (dos médicos, filas de los dos, sin
    consulta, consulta borrada, a favor, 0,004, ortodoncia) con su SQL de limpieza por id; suite Unit en verde.
- [x] **T2. Reglas de deudores.** RF-10, RF-11, RF-14, RF-15, RF-17 — hecho 2026-12-05: commit local `7a81b80` en `salud360-api`; test 14 (rojo 14 errores → verde)
  - Hecho cuando: `Salud360DeudoresReglasTest` (rojo y después verde) cubre filas del médico, saldo con `SaldosReglas`,
    deudor redondeado > 0, orden, tope de 1000 con total y cantidad de todos y total exacto; commit local.
- [x] **T3. Pedido `GET deudores`.** RF-2, RF-3, RF-10 a RF-17 — hecho 2026-12-05: commit local `3dc176c`; curl con los datos de T1 = lo esperado; errores 401/403/403/429; base igual antes y después
  - Hecho cuando: `DeudoresController` y la ruta responden con el formato del plan y los mismos errores que la 102 (sin
    token, licencia, médico no vinculado, 429); curl con los datos de T1 da los deudores esperados; base igual antes y
    después; commit local.
- [x] **T4. `del_medico` en la historia y doc.** RF-36 — hecho 2026-12-05: commit local `8afe712`; test (rojo 1 error → verde); `historia` igual salvo `del_medico`; Unit 435 / 701
  - Hecho cuando: cada fila del trabajo realizado trae `del_medico` (verdadero, falso, nulo → falso);
    `Salud360HistoriaReglasTest` ampliado en verde; curl de `historia` sin otros cambios en la respuesta;
    `md/API_SALUD360_ODONTOLOGIA.md` documenta `GET deudores` y `del_medico`; commit local.

## E2 — App: datos

- [x] **T5. DTOs y cliente.** RF-2, RF-12, RF-17, RF-36
  - Hecho cuando: `DeudoresDto`, `DeudorDto`, `TrabajoWebDto.delMedico` y `OdontologiaApi.deudores()`; tests de parseo
    (con y sin `del_medico`, `incompleta`) en verde.
- [x] **T6. Reglas puras.** RF-13 a RF-15, RF-20, RF-21, RF-30, RF-31, RF-33, RF-34, RF-36, RF-43
  - Hecho cuando: `DeudoresOdontologiaTest` cubre orden, total, filtro (tildes, DNI con puntos), «N de M», marca de
    pendientes, fila del médico, «De tus trabajos», minuto y volver, última consulta; verde.
- [x] **T7. Listado guardado.** RF-41, RF-41b, RF-42, RF-45
  - Hecho cuando: `DeudoresGuardados` en `Settings` por servidor y médico; `DeudoresGuardadosTest` (otro médico, otro
    servidor, respuesta con error no pisa) en verde; nada en la base ni `dirty`.
- [x] **T8. Marca «del médico» en las filas.** RF-36
  - Hecho cuando: `filaDeTrabajoWeb` guarda `del_medico` con el médico; `OdontologiaBackendTest` ampliado (otro médico no
    la hereda, web vieja sin marca) y `OdontologiaRepository.deTusTrabajos` en verde.
- [x] **T9. Repositorio de Deudores.** RF-2, RF-3, RF-30 a RF-34, RF-40 a RF-45
  - Hecho cuando: `DeudoresRepositoryTest` (servidor falso) cubre traer y guardar, errores con su motivo, 429 sin
    reintento, un minuto, volver con confirmados, marcas, abrir (vinculado, agrega por DNI, dos fichas con el mismo DNI,
    sin consulta → HC); registrado en `DataModule`; `:core:data:jvmTest` en verde.

## E3 — App: interfaz

- [x] **T10. Entrada de menú.** RF-1
  - Hecho cuando: `MainShell` muestra «Deudores» al médico con odontología habilitada y backend de odontología; no a
    secretaria ni admin ni sin URL; compila web, Android e iOS.
- [x] **T11. Pantalla Deudores.** RF-11b, RF-12 a RF-17, RF-20, RF-21, RF-40, RF-41
  - Hecho cuando: `DeudoresScreen` muestra total y cantidad, buscador y «N de M», filas, vacío, sin coincidencias, tope,
    «Actualizado el …» y motivo, «Actualizar»; tests de estado del módulo en verde.
- [x] **T12. Tocar un deudor y volver.** RF-30 a RF-33
  - Hecho cuando: el tap abre la última consulta o la HC (sin crear nada) y agrega/vincula al que no está en la app; al
    volver repite el pedido según RF-33; compila web, Android e iOS.
- [x] **T13. «De tus trabajos».** RF-35, RF-36
  - Hecho cuando: `TrabajoRealizadoSeccion` muestra el saldo total y «De tus trabajos» con su marca, oculto sin filas del
    médico o con web vieja; tests del módulo en verde.

## E4 — Punta a punta y cierre

- [x] **T14. E2E y prueba manual.** RF-1 a RF-45 — parcial: E2E hecho; falta la prueba manual del usuario
  - Hecho cuando: `HcOdontologiaDeudoresE2ETest` (se saltea sin propiedades) en verde contra la copia local con limpieza
    por id; y el usuario pasó en `devWeb` y en un teléfono: entrada solo para el médico; listado con saldos «solo del
    médico» (paciente con filas de otro médico, sin consulta, a favor); orden, total y «N de M»; tap a la última consulta,
    a la HC sin consultas y a uno que no estaba en la app; «De tus trabajos» en la HC (y oculto sin filas del médico);
    pago sin señal con «Hay cambios sin enviar» y al volver; sin señal con «Actualizado el …»; otro médico en el mismo
    navegador no ve el listado anterior; licencia vencida con su motivo.
  - E2E (2026-12-05): `HcOdontologiaDeudoresE2ETest` en verde, una vez, contra la copia local con los datos inventados de
    `/tmp/odo-103/preparar.sql` (comando y propiedades en su KDoc); token de turnos local creado y borrado; base, disco,
    tokens y `.env` iguales antes y después. **Falta la prueba manual del usuario** (abajo).
  - **Prueba manual (pendiente del usuario)**, en `http://localhost:8080` (el devWeb contra **producción**, después de subir
    la API de §6.4 del plan; antes, «Deudores» muestra el error de la web) y en un teléfono. Sin credenciales acá: con su
    usuario médico de odontología y, aparte, uno de secretaria y uno de admin. Mirar:
    1. Menú: el médico con odontología ve «Deudores» después de «Pacientes»; un médico sin odontología, la secretaria y el
       admin no (y si pegan la URL `/deudores`, ven el aviso de HC no habilitada).
    2. Listado: arriba «De tus trabajos realizados», «Total adeudado: …» con dos decimales y coma, y «N deudores»; filas de
       mayor a menor deuda (a igual saldo, por apellido y nombre) con apellido y nombre, DNI, teléfono, saldo y «Último
       trabajo: dd/mm/aaaa»; un dato vacío en la web queda vacío.
    3. Comparar con la **web** (Deudores de odontología): pueden diferir a propósito (DW-103-1 a 6): la web redondea a entero,
       ordena por apellido y suma **todas** las filas del paciente; la app, solo las de las consultas del médico. Elegir un
       paciente con trabajos de otro odontólogo o filas sin consulta y verificar que la app solo cuenta las suyas; uno con
       saldo a favor o saldado no figura.
    4. Comparar con la **HC del paciente** en la app: en Trabajo Realizado, el «Saldo» total (todas las filas, igual que la
       web) y debajo «De tus trabajos: …», que tiene que ser **el mismo número** que su fila en Deudores. En un paciente sin
       filas del médico, «De tus trabajos» no aparece.
    5. Buscador: por apellido sin tildes ni mayúsculas, por nombre y por DNI con puntos («30.111.222»); «N de M deudores»; el
       total sigue siendo el de todos; algo que no existe → «No hay deudores que coincidan con la búsqueda».
    6. Tocar un deudor: abre su última consulta (la primera de la lista de su HC); uno sin consultas listadas abre su HC
       (sin crear nada); uno que no estaba en «Pacientes» aparece después ahí, una sola vez (no se duplica con el del mismo
       DNI).
    7. Pago: en esa consulta cargar un pago en Trabajo Realizado; «De tus trabajos» cambia enseguida. Volver a Deudores: si
       la web ya lo confirmó, el saldo baja sin esperar el minuto. Con el navegador sin red (DevTools → Offline) cargar otro
       pago y volver: la fila sigue con el saldo de la web y «Hay cambios sin enviar»; al volver la red y salir el envío, al
       volver a Deudores se corrige. **Borrar después los pagos de prueba** (desde la app o la web).
    8. Sin red: «Actualizar» → el motivo nombrando odontología y el listado anterior con «Actualizado el dd/mm/aaaa hh:mm»;
       nunca «No hay pacientes con saldo pendiente.».
    9. «Actualizar» dos veces seguidas pide de nuevo; entrar y salir de Deudores varias veces en menos de un minuto no pide
       cada vez (pestaña Red de DevTools: un `GET deudores` por minuto).
    10. Cerrar sesión y entrar con otro médico en el mismo navegador: no ve el listado del anterior (ni sin red).
    11. Licencia vencida (si hay un médico de prueba así; no vencer la de nadie para probar): el motivo de licencia y, si tenía,
        el listado guardado con su fecha.
- [x] **T15. Cierre y lista de producción.** RNF-4
  - Hecho cuando: escrita (no ejecutada) la lista de producción del plan §6.3 con la verificación previa del
    `MedicoController`, la doc al día y propuestas las líneas para la memoria de odontología.
