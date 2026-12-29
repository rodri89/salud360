# Plan — Spec 012: desarrollo madurativo de pediatría como en la web

Estado: borrador

Parte de la spec aprobada el 2026-12-29 (24 RF, D1 a D19). Código revisado: app en este worktree
(`fix/desarrollo-madurativo`, desde `origin/main` `a203a38`) y API de pediatría en
`/Applications/MAMP/htdocs/HCPediatria/public_html/pediatria/HCDPediatria`, rama `salud360-desarrollo`.

## 0. Lo que el código dice hoy

- **API.** `SeccionesService::leerDesarrollo` devuelve los hitos (`dm_<id>` con `checked` 0/1) y la observación de la
  consulta pedida. `Salud360Controller::formatearConsulta` ya informa `edad_meses` (`consultas.edad_paciente`) en
  `GET consultas` y `GET consultas/{id}`. `ConsultaController::show` arma la respuesta y ya agrega bloques condicionales
  (los de la spec 011 con `VersionAntecedentes`). Estados de consulta: `0` borrada, `1` cerrada, `2` abierta. La fecha
  clínica es `created_at`.
- **App.** `DesarrolloMadurativoSeccion` (especialidades/pediatria) toma `previos` de
  `ConsultaViewModel.valoresPrevios` → `HcRepository.observarUltimosValores` → `ultimosValoresDeSeccion`
  (`HistoriaClinica.sq`: valores de las otras consultas del dispositivo, por fecha), arranca en
  `HitosDesarrollo.tramoPara(ctx.edadMeses ?: 0)` y en solo lectura filtra los logrados. `HcPediatriaBackend.traerConsulta`
  solo hace upsert de lo recibido (no quita bajas). `HcConsulta` no lee `edad_meses`. `HcPediatriaBackend` ya recibe un
  `AlmacenDeTexto` (`Settings`) y guarda ahí datos por servidor (versión y topes de la 011). `AuthRepository.cerrar` llama a
  `alCerrarSesion` (hoy, `EnfermedadesRepository::cerrarSesion`). Solo pediatría usa esta sección.
- **Tests de la API.** `tests/Unit` con reglas puras (`*Reglas`) y la base descartable `hc_pediatrica_t011`
  (`database/salud360_t011/armar.sh`: esquema sin filas; `cargar*.sql`: datos inventados; `probar_t*.php` por HTTP;
  `conteos.sql` para la base real). La descartable no tiene el catálogo `desarrollo_madurativos`.

## 1. API de pediatría (fuera de este repo; aprobada en la spec, A1)

### 1.1 Reglas puras — `app/Services/Salud360/DesarrolloReglas.php` (nuevo)
- `valoresDelPaciente(array $filas, $idObservacion)`: recibe filas `{hito, checked, consulta_id, consulta_activo,
  consulta_fecha (día), consulta_existe}` y devuelve, por hito, `{valor, consulta_id, fecha}` de la consulta más
  reciente: día desc, `consulta_id` desc. Descarta `checked` distinto de 0/1, la observación, `consulta_id = 0`,
  consultas inexistentes y consultas con `activo = 0`. (RF-1, D2, D8, D11)
- `tramosPorConsulta(array $filas, array $mesDeHito)`: por consulta, el `mes` del catálogo del hito de la fila con menor
  id (logrado o no). (RF-11, D10)

### 1.2 Lectura — `SeccionesService::leerDesarrolloPaciente($pacienteId)` y `ConsultaController::show`
Una consulta (sin N+1): `desarrollo_madurativo_pacientes` activas del paciente con `LEFT JOIN consultas` (para saber si
existe, su `activo`, su día y `paciente_id` igual) y `desarrollo_madurativos.mes`; aplica las reglas. `show` agrega:
```
"desarrollo_paciente": {
  "version": 1,
  "valores": { "dm_123": {"valor": "1", "consulta_id": "88", "fecha": "2026-05-02"} },
  "tramos":  { "88": 6, "90": 9 }
}
```
`valores` incluye la consulta pedida (D13). `tramos` trae el de **todas** las consultas que cuentan con hitos (no solo
la pedida): así la app abre bien cualquier consulta sin conexión con un solo bloque; es un superconjunto de lo que pide
A1 (decisión P2). La edad no se repite (`edad_meses` ya viene en `consulta`, D14). Sin escritura, sin `medico_infos`,
sin tocar lo demás de la respuesta. No depende de la marca de la 011.

### 1.3 Despliegue
Push de `salud360-desarrollo` a `main` del repo de pediatría = **despliegue a producción** (rsync). Con aprobación aparte
y **antes** que la app (la app tolera su ausencia, RF-21). Nada por FTP. Verificación sin credenciales después: `GET
consultas/1` → `401`, no `500`.

## 2. App

### 2.1 Dónde se guarda el bloque (D17) — sin migración
**`Settings`, a través del `AlmacenDeTexto` que ya recibe `HcPediatriaBackend`**, en una clase nueva
`core/data/.../pediatria/DesarrolloGuardado.kt`:
- Clave por registro: `pediatria.desarrollo.<servidor>.<ficha de pediatría>` (`<servidor>` = `api.servidor`, como las
  claves de la 011; `<ficha>` = id del paciente en pediatría). Valor: JSON `{pedidoEn, valores, tramos, edades,
  tramoPrimerToque}`:
  - `valores`, `tramos`: el último bloque, reemplazado entero (RF-17);
  - `edades`: `consulta remota → edad_meses`, actualizado con cada `GET consultas` y `GET consultas/{id}` (RF-12);
  - `tramoPrimerToque`: `consulta local → tramo` en que el médico guardó el primer hito de esa consulta en el
    dispositivo (RF-11 sin conexión: «el primero guardado»; `seccion_valor` no guarda orden de creación).
- Índice: `pediatria.desarrollo.indice` con las claves guardadas en orden de uso; tope de **200 fichas** (se borra la
  menos usada; web `localStorage` ~5 MB, un bloque completo ronda 7 KB) (P3).
- **Borrado:** `borrarTodo()` recorre el índice. Se llama **al cerrar sesión** (en `DataModule`, `alCerrarSesion` pasa a
  llamar a `EnfermedadesRepository::cerrarSesion` y a `DesarrolloGuardado.borrarTodo`) y **al cambiar de entorno**: la
  clave lleva el servidor, así que otro entorno nunca lee estos registros, y al crearse `DesarrolloGuardado` borra los
  registros de un servidor distinto del actual (`borrarDeOtrosServidores`).
- Nunca `dirty`, fuera de `paciente_extra` (no lo leen la ficha del paciente, la unión de la 009 ni `SyncEngine`) y
  fuera de `seccion_valor`.
- *Descartado:* `paciente_extra` (clave por paciente local: la unión de la 009 lo mueve y la ficha lo lee); filas
  ficticias en `seccion_valor` (las verían `ultimosValoresDeSeccion` y la lógica de consultas); tabla nueva (exige
  migración y la `13.sqm` choca con la rama de la 010).

### 2.2 Reglas puras — `core/data/.../pediatria/DesarrolloDelPaciente.kt` (commonMain, sin Compose ni red)
- `ValorDeHito(valor: String?, heredadoDe: LocalDate?)`.
- `valoresDelPaciente(propios, bloque?, pendientesDeOtras, previosSinBloque, consultaQueSeMira)`:
  con bloque: propios > (pendientes vs bloque por día, id de la web, consulta sin id = posterior; misma consulta →
  pendiente); un valor del bloque de la consulta que se mira cuenta como propio; sin bloque: propios > previos del
  dispositivo con su fecha (RF-2 a RF-6, RF-21, D8, D12, D18).
- `alTocar(valor: ValorDeHito): String` → `"1"` sobre heredado, sin valor o «no logrado» heredado; alterna sobre
  propio (RF-9, RF-10, D6).
- `marcaVisible(valor)`: solo logrados heredados (RF-6, D7); `leyenda(fecha)` = «de la consulta del dd/mm/aaaa» (D16).
- `edadGuardadaValida(edad: Int?)`: entero > 0 (D9); `tramoInicial(tramoWeb, tramoPrimerToque, edadGuardada,
  edadPorNacimiento, tramos)` (RF-11, RF-12, D5); `tramoDe(meses, tramos)`.
- `omitirEnSoloLectura(hayHitoCargado, observacion)` (RF-15, D11).
`tramos` se pasa como parámetro (el catálogo sigue en `especialidades/pediatria/HitosDesarrolloCatalogo.kt`).

### 2.3 Datos
- `HcDtos.kt`: `HcConsulta.edadMeses` (`edad_meses`, opcional) y `HcDesarrolloPaciente` (bloque).
- `HcPediatriaBackend`:
  - `traerConsultas` guarda `edades` en `DesarrolloGuardado`.
  - `traerConsulta`: numera cada pedido; si trae `desarrollo_paciente`, lo guarda solo si su número es mayor que el del
    registro (`pedidoEn`) (RF-16, RF-17); guarda `edades[consulta]`; bloque roto → `erroresDeDesarrollo[consulta]` y no
    se toca lo guardado (RF-22); sin bloque → nada (RF-21).
  - **Bajas (RF-19):** después de aplicar `secciones`, quita de la copia de esa consulta los campos de `desarrollo`
    (hitos y observación) que no vinieron y no están pendientes.
- `HistoriaClinica.sq` (consultas nuevas, **sin cambio de esquema**):
  - `pendientesDeSeccionDePaciente`: valores `dirty` de una sección en otras consultas del paciente, con fecha y
    `remoto_id` de la consulta;
  - `ultimosValoresDeSeccionConFecha`: como `ultimosValoresDeSeccion` más fecha y consulta (para la marca sin bloque);
    `ultimosValoresDeSeccion` no se toca;
  - `borrarSeccionValorSinPendiente(consulta, seccion, campo)` (`deleted = 1` solo si `dirty = 0`).
- `HcRepository`: `observarDesarrolloDelPaciente(consulta)` combina valores de la consulta, pendientes de otras, el
  registro de `DesarrolloGuardado` (como `StateFlow`) y los previos con fecha; `guardarTramoPrimerToque`.

### 2.4 Interfaz y ViewModel
- `ConsultaViewModel`: `desarrolloDelPaciente(seccion)` (reemplaza a `valoresPrevios` en esta sección; `valoresPrevios`
  queda), `tocarHito(seccion, clave)` (usa `alTocar` y, si es el primer hito de la consulta, guarda el tramo a la vista),
  edad guardada y error de lectura. Escribe con `setValor` como hoy (autoguardado local, envío diferido: RF-23).
- `DesarrolloMadurativoSeccion`: tilde atenuado y leyenda en logrados heredados; tabla completa en solo lectura con
  chips; `tramoInicial` aplicado solo mientras el médico no tocó un chip (estado «elegido a mano», RF-13); aviso de
  lectura fallida (RF-22); se omite solo si `omitirEnSoloLectura` (RF-15).

## 3. Sin conexión
Todo lo guardado sigue en `seccion_valor` (`dirty` y envío diferido como hoy). Sin conexión se usan el último registro de
`DesarrolloGuardado`, lo propio y los pendientes (RF-20); sin registro, los previos del dispositivo (RF-21). Nada leído
queda `dirty` (RF-18).

## 4. Decisiones de este plan
- P1. Reglas de la API en una clase pura (`DesarrolloReglas`) testeable con phpunit Unit, como `AntecedentesReglas`.
- P2. `tramos` de todas las consultas con hitos en el bloque (superconjunto de A1). *Descartado:* solo el de la pedida
  (sin conexión, una consulta leída por la lista pero nunca abierta no tendría tramo).
- P3. `Settings` con índice y tope de 200 fichas. *Descartado:* tabla nueva (migración, choque con la 010).
- P4. Orden de lecturas por número de pedido en memoria por ficha. *Descartado:* hora del servidor (no viene).
- P5. «Primer hito guardado» sin conexión = tramo a la vista cuando se guardó el primer hito de la consulta (en
  `DesarrolloGuardado`). *Descartado:* `updated_at` de `seccion_valor` (cambia en cada toque).
- P6. Bajas solo para la sección `desarrollo`, para no cambiar otras secciones (RF-24).

## 5. Despliegue
1. API en la copia local (T1 a T3), probada contra la descartable; push a `main` de pediatría con aprobación aparte
   (despliega).
2. App (T4 a T9); prueba manual contra la copia local.
3. Push a `main` de Salud 360 (publica la web) con aprobación aparte, después de la API.

## 6. Tests

| Qué | Dónde | RF |
|---|---|---|
| `DesarrolloReglas` | API, `vendor/bin/phpunit --testsuite Unit` (`DesarrolloReglasTest`) | RF-1, RF-11 |
| Bloque en `GET consultas/{id}` | API, HTTP contra `hc_pediatrica_t011` con catálogo copiado y datos inventados; conteos y `CHECKSUM` de `hc_pediatrica` antes y después | RF-1, RF-11, RF-12 |
| `DesarrolloDelPaciente` | `:core:data:jvmTest --tests '*DesarrolloDelPaciente*'` | RF-2 a RF-6, RF-9 a RF-13, RF-15, RF-21 |
| `DesarrolloGuardado` | `:core:data:jvmTest` (almacén en mapa) | RF-16, RF-17, D17 |
| Lectura, bajas, error, cruce de lecturas | `:core:data:jvmTest`, servidor falso en 127.0.0.1 | RF-16 a RF-22 |
| Repositorio y combinación de flujos | `:core:data:jvmTest` | RF-2, RF-4, RF-11, RF-20, RF-21 |
| Interfaz | `:especialidades:pediatria:jvmTest` + `devWeb` a mano | RF-6, RF-7, RF-13, RF-14, RF-15, RF-22 |
| Regresión | `:core:data:jvmTest`, `:especialidades:pediatria:jvmTest`, `:especialidades:clinica:jvmTest`, `:core:ui:jvmTest` | RF-23, RF-24 |

## 7. Riesgos
- Tamaño de `Settings` en la web (`localStorage`): tope de 200 fichas.
- RF-19 borra copias locales: solo tras una lectura correcta, solo en `desarrollo` y nunca lo pendiente.
- Los `mes` del catálogo tienen que ser exactamente los tramos de la app; T1 lo verifica.
- Push a `main` de pediatría despliega: confirmar antes.
- `edad_meses` vieja en consultas que nunca se volvieron a listar: se actualiza con la próxima lectura.

## 8. Cobertura
§1.1–1.2: RF-1, RF-11, RF-12 (edad ya existente). §2.1: RF-16, RF-17, RF-20, D17. §2.2: RF-2 a RF-6, RF-9 a RF-13,
RF-15, RF-21. §2.3: RF-16 a RF-22. §2.4: RF-6 a RF-10, RF-13 a RF-15, RF-22, RF-23. Regresión: RF-24.
