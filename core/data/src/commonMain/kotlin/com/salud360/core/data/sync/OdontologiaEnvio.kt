package com.salud360.core.data.sync

import com.salud360.core.data.odontologia.MOTIVO_FALTA_EL_MEDICO
import com.salud360.core.data.odontologia.PREFIJO_REEMPLAZO
import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.data.repos.PacientesEnUso
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.data.odontologia.esPropioOdontologia
import com.salud360.core.data.odontologia.fichaParaEnviar
import com.salud360.core.data.odontologia.IdsFichaPendiente
import com.salud360.core.data.network.hc.HcPacienteFicha
import co.touchlab.kermit.Logger
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.BajaConSaldosDto
import com.salud360.core.data.network.hc.CambioDelPlan
import com.salud360.core.data.network.hc.ConsultaOdontologiaWebDto
import com.salud360.core.data.network.hc.OdontogramaWebDto
import com.salud360.core.data.network.hc.OdontologiaEscrituraApi
import com.salud360.core.data.network.hc.PlanWebDto
import com.salud360.core.data.network.hc.RadiografiaWebDto
import com.salud360.core.data.network.hc.SaldoWebDto
import com.salud360.core.data.network.hc.TrabajoEscritoDto
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.MOTIVO_FALTA_LA_CONSULTA
import com.salud360.core.data.odontologia.MontoAEnviar
import com.salud360.core.data.odontologia.clasificarErrorOdontologia
import com.salud360.core.data.odontologia.ocultaAlDescartar
import com.salud360.core.data.odontologia.consultaWebLeida
import com.salud360.core.data.odontologia.odontogramaDesdeCampos
import com.salud360.core.data.odontologia.odontogramaParaLaWeb
import com.salud360.core.data.odontologia.planDeEnvio
import com.salud360.core.data.odontologia.remotoIdDeLaWeb
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.filaDeAlertaWeb
import com.salud360.core.data.repos.filaDeOdontogramaWeb
import com.salud360.core.data.repos.filaDePlanWeb
import com.salud360.core.data.repos.filaDeRadiografiaWeb
import com.salud360.core.data.repos.filaDeTrabajoWeb
import com.salud360.core.data.repos.filaDeCuotaWeb
import com.salud360.core.data.repos.filaDeSeccionWeb
import com.salud360.core.data.network.hc.CuotaWebDto
import com.salud360.core.data.odontologia.CAMPO_ALTA_CUOTA
import com.salud360.core.data.odontologia.SeccionDeOrtodoncia
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.cubre
import com.salud360.core.data.odontologia.cuotasDelEnvio
import com.salud360.core.data.odontologia.examenDeLaWeb
import com.salud360.core.data.odontologia.historiaMedicaDeLaWeb
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/**
 * El motor de envío de la HC de odontología (spec 104, RF-10b, RF-16, RF-30 a RF-37, RF-40, RF-41), sobre la cola del
 * dispositivo ([ColaOdontologia]) y la API de escritura ([OdontologiaEscrituraApi]). `HcApiSync` no atiende a odontología
 * (`envioPropio`), así que lo de la 101 (sus filas y las cabeceras `dirty`) nunca sale: esta cola solo manda lo que ella misma
 * guardó (RNF-6).
 *
 * - El autoguardado (600 ms) solo suma a la cola y llama a [avisarCambio]: el envío sale **unos 4 s después del último cambio**
 *   del paciente (RF-31), nunca desde el autoguardado.
 * - Un envío a la vez, en el orden de [planDeEnvio] (la consulta antes que lo que cuelga de ella), cada uno con **su clave**
 *   (la misma en cada reintento: la web lo aplica una vez, RF-33); se corta en el primero que falla.
 * - Falla transitoria: «En espera» y reintento a los 15 s, al minuto, a los 5 minutos y después cada 5 minutos. Falla de
 *   permiso (licencia, sesión, vínculo, sección, HC): «En espera» hasta [alAbrirLaHc] o [alAbrirOIniciar]. Rechazo o conflicto:
 *   esperan al médico ([reintentar], [enviarIgual], [descartar]).
 * - Confirmado: en **una transacción** se reemplaza lo del dispositivo por lo que devolvió la web (`odp-…` → `odw-…`, la
 *   referencia de lo que colgaba de una consulta nueva, los saldos, la versión) y el envío sale de la cola (RF-36). Nada queda
 *   `dirty`.
 *
 * Sin API (odontología sin URL en el entorno) no manda nada; sin ficha de la web del paciente, «En espera».
 */
class OdontologiaEnvio(
    private val db: Salud360Db,
    private val cola: ColaOdontologia,
    private val api: OdontologiaEscrituraApi?,
    /** La ficha de la web del paciente (el vínculo por DNI de la 102); null si no está vinculado. */
    private val fichaDe: suspend (Id) -> Long?,
    /** Donde están los bytes de las radiografías cargadas en el dispositivo. */
    private val archivos: ArchivoStore? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /** Cómo se espera: por omisión, de verdad; los tests usan el reloj virtual de `runTest`. */
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    private val ahora: () -> Long = ::ahoraMillis,
    /**
     * Spec 008 (RF-25, RF-29): solo sale lo del médico de la sesión (sin sesión, nada); lo de otro médico se conserva tal cual.
     * `null` (los tests de la 104): sin ese filtro.
     */
    private val medicoDeLaSesion: (() -> Id?)? = null,
    /** Spec 009 (RF-30): el paciente queda «en uso» mientras se envía lo suyo, así no se une a mitad del envío. */
    private val enUso: PacientesEnUso? = null,
) {
    private val log = Logger.withTag("EnvioOdontologia")
    private val candado = Mutex()
    private val esperas = mutableMapOf<Id, Job>()
    private val hq get() = db.historiaClinicaQueries

    fun observar(pacienteId: Id): Flow<List<EnvioOdontologia>> = cola.observar(pacienteId)

    /** RF-31: hubo un cambio del paciente: el envío sale unos [ESPERA_MS] después del último (cada cambio vuelve a contar). */
    fun avisarCambio(pacienteId: Id) = programar(pacienteId, ESPERA_MS)

    /** Al abrir la HC del paciente: también lo que esperaba un permiso. */
    fun alAbrirLaHc(pacienteId: Id): Job = scope.launch { enviar(pacienteId, conPermisos = true) }

    /** Al abrir la app o iniciar sesión: todo lo que quedó en la cola, también lo que esperaba un permiso. */
    fun alAbrirOIniciar(): Job = scope.launch { cola.pacientesConEnvios().forEach { enviar(it, conPermisos = true) } }

    /** «Reintentar» (RF-34): lo rechazado vuelve a salir, con su clave. */
    suspend fun reintentar(pacienteId: Id, clave: String) {
        cola.actualizar(pacienteId, clave) { it.copy(estado = EstadoEnvioOdontologia.Pendiente) }
        enviar(pacienteId, conPermisos = true)
    }

    /** «Enviar igual» (RF-40): pisa la web aunque haya cambiado. */
    suspend fun enviarIgual(pacienteId: Id, clave: String) {
        cola.actualizar(pacienteId, clave) { it.copy(estado = EstadoEnvioOdontologia.Pendiente, datos = it.datos + (FORZAR to "1")) }
        enviar(pacienteId, conPermisos = true)
    }

    /** «Descartar» y «Ver lo de la web» (RF-34, RF-40): no se manda; la lectura vuelve a mostrar lo de la web. */
    suspend fun descartar(pacienteId: Id, clave: String) {
        // Spec 104 (T22, RF-41): el alta descartada de una fila del dispositivo, o la fila que la web ya no tiene, se oculta
        // (inactiva, sin dirty). Se mira antes de descartar: después el rechazo ya no está.
        val envioAntes = cola.envio(pacienteId, clave)
        // RF-75b: descartar el completado de la ficha también cuenta: no se vuelve a mandar.
        if (envioAntes?.accion == AccionOdontologia.COMPLETAR_FICHA) marcarFichaCompletada(pacienteId, ahora())
        val oculta = envioAntes?.takeIf(::ocultaAlDescartar)
        cola.actualizar(pacienteId, clave) { it.copy(estado = EstadoEnvioOdontologia.Descartado) }
        val envio = oculta ?: return
        // Spec 108: el alta descartada de cuotas oculta cada una (en «Generar cuotas», todas) y descarta sus cambios: la web nunca las tuvo.
        val esAltaDeCuotas = envio.accion == AccionOdontologia.CUOTA_ALTA || envio.accion == AccionOdontologia.CUOTAS_GENERAR
        val filas = if (envio.accion == AccionOdontologia.CUOTAS_GENERAR) cuotasDelEnvio(envio).map { it.id } else listOf(envio.datoId)
        for (id in filas) {
            val fila = hq.registroPorId(id).lista { it.toModel() }.firstOrNull()?.takeIf { it.pacienteId == pacienteId && it.activo } ?: continue
            hq.upsertRegistro(fila.copy(activo = false).toRow(ahora(), dirty = false))
        }
        if (esAltaDeCuotas && esPropioOdontologia(envio.datoId)) {
            cola.envios(pacienteId).filter { it.datoId in filas && it.estado != EstadoEnvioOdontologia.Descartado }
                .forEach { e -> cola.actualizar(pacienteId, e.clave) { it.copy(estado = EstadoEnvioOdontologia.Descartado) } }
        }
    }

    /** Manda ahora lo que corresponde del paciente (sin esperar los 4 s). [conPermisos]: también lo que esperaba un permiso. */
    suspend fun enviar(pacienteId: Id, conPermisos: Boolean = false) = candado.withLock {
        // Spec 009 (RF-30): mientras se envía, el paciente no se une.
        enUso?.marcar(pacienteId)
        try {
            enviarConCandado(pacienteId, conPermisos)
        } finally {
            enUso?.desmarcar(pacienteId)
        }
    }

    private suspend fun enviarConCandado(pacienteId: Id, conPermisos: Boolean) {
        val api = api ?: return
        val plan = planDeEnvio(delMedicoDeLaSesion(pacienteId) ?: return, conPermisos)
        plan.bloqueados.forEach { (clave, estado) -> cola.actualizar(pacienteId, clave) { if (it.estado == estado) it else it.copy(estado = estado) } }
        if (plan.aEnviar.isEmpty()) return
        // Spec 104 (RF-77, RF-78): la ficha del paciente nuevo sale primera y, confirmada, es la de lo que sigue.
        var ficha = fichaDe(pacienteId)
        for ((i, anotado) in plan.aEnviar.withIndex()) {
            if (anotado.accion != AccionOdontologia.FICHA && anotado.accion != AccionOdontologia.COMPLETAR_FICHA && ficha == null) {
                plan.aEnviar.drop(i).forEach { e -> cola.actualizar(pacienteId, e.clave) { it.copy(estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_VINCULO, porPermiso = true)) } }
                break
            }
            // Releído: la confirmación de una consulta o de un alta anterior pudo repuntar su consulta o su dato.
            val e = cola.envio(pacienteId, anotado.clave) ?: continue
            cola.guardar(e.copy(estado = EstadoEnvioOdontologia.Enviando))
            val falla = try {
                val respuesta = mandar(api, ficha ?: 0L, e)
                db.transaction {
                    confirmar(e, (respuesta as? Respuesta.DeFicha)?.takeIf { e.accion == AccionOdontologia.FICHA }?.dto?.id ?: ficha ?: 0L, respuesta)
                    cola.quitar(pacienteId, e.clave)
                }
                if (respuesta is Respuesta.DeFicha && e.accion == AccionOdontologia.FICHA) ficha = respuesta.dto.id
                null
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                t
            } ?: continue
            val estado = clasificarErrorOdontologia(falla)
            log.w { "envío ${e.accion.codigo} de $pacienteId: ${falla.message}" }
            cola.guardar(e.copy(estado = estado, intentos = e.intentos + 1))
            // RF-75b: un completado de la ficha rechazado no frena lo demás (la consulta no depende de él).
            if (e.accion == AccionOdontologia.COMPLETAR_FICHA && estado is EstadoEnvioOdontologia.Rechazado) continue
            if (estado is EstadoEnvioOdontologia.EnEspera && !estado.porPermiso) {
                programar(pacienteId, ESPERAS_DE_REINTENTO[e.intentos.coerceIn(0, ESPERAS_DE_REINTENTO.lastIndex)])
            }
            break
        }
    }

    // ---------- El médico de cada envío (spec 008, RF-29) ----------

    /**
     * Los envíos del paciente que puede mandar la sesión: los de su médico. El de un envío es el que lo cargó o, en los de antes
     * de la 008, el de su consulta (el alta de una consulta, el de esa consulta; la ficha, el de lo que la sigue). Sin médico
     * identificable queda «En espera: falta el médico que lo cargó». `null`: no hay sesión de médico, no sale nada.
     */
    private suspend fun delMedicoDeLaSesion(pacienteId: Id): List<EnvioOdontologia>? {
        val todos = cola.envios(pacienteId)
        val filtro = medicoDeLaSesion ?: return todos
        val sesion = filtro() ?: return null
        val medicos = todos.associate { it.clave to medicoDe(it) }
        val deLoQueSigue = todos.filterNot { it.esDeLaFicha() }.sortedBy { it.orden }.firstNotNullOfOrNull { medicos[it.clave] }
        return todos.filter { e ->
            when (medicos[e.clave] ?: deLoQueSigue.takeIf { e.esDeLaFicha() }) {
                sesion -> true
                null -> {
                    val espera = EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_EL_MEDICO, porPermiso = true)
                    if (e.estado != espera && e.estado != EstadoEnvioOdontologia.Descartado) cola.guardar(e.copy(estado = espera))
                    false
                }
                else -> false
            }
        }
    }

    private fun EnvioOdontologia.esDeLaFicha() = accion == AccionOdontologia.FICHA || accion == AccionOdontologia.COMPLETAR_FICHA

    private suspend fun medicoDe(e: EnvioOdontologia): Id? {
        e.medicoId?.let { return it }
        val consulta = e.consultaId ?: e.datoId.takeIf { e.accion == AccionOdontologia.CONSULTA_ALTA } ?: return null
        return hq.consultaPorId(consulta).lista { it.toModel() }.firstOrNull()?.medicoId
    }

    // ---------- Esperas ----------

    private fun programar(pacienteId: Id, espera: Long) {
        scope.launch {
            val yo = currentCoroutineContext()[Job]
            val anterior = candadoDeEsperas { esperas.put(pacienteId, yo!!) }
            if (anterior != yo) anterior?.cancel()
            esperar(espera)
            candadoDeEsperas { if (esperas[pacienteId] == yo) esperas.remove(pacienteId) }
            enviar(pacienteId)
        }
    }

    private val candadoEsperas = Mutex()
    private suspend fun <T> candadoDeEsperas(bloque: () -> T): T = candadoEsperas.withLock { bloque() }

    // ---------- El pedido de cada envío ----------

    private sealed interface Respuesta {
        data class DeConsulta(val dto: ConsultaOdontologiaWebDto) : Respuesta
        data class DeAlerta(val dto: AlertaWebDto) : Respuesta
        data class DeOdontograma(val dto: OdontogramaWebDto) : Respuesta
        data class DePlan(val dto: PlanWebDto) : Respuesta
        data class DeTrabajo(val dto: TrabajoEscritoDto) : Respuesta
        data class DeBaja(val saldos: List<SaldoWebDto> = emptyList()) : Respuesta
        data class DeRadiografia(val dto: RadiografiaWebDto) : Respuesta
        data class DeFicha(val dto: HcPacienteFicha) : Respuesta

        /** Spec 108: la sección de una fila como la guardó la web (forma de la lectura). */
        data class DeSeccion(val seccion: SeccionDeUnaFila, val json: JsonObject) : Respuesta

        /** Spec 108: las cuotas guardadas, en el orden enviado (una sola salvo en «Generar cuotas»). */
        data class DeCuotas(val cuotas: List<CuotaWebDto>) : Respuesta
    }

    private suspend fun mandar(api: OdontologiaEscrituraApi, ficha: Long, e: EnvioOdontologia): Respuesta {
        val d = e.datos
        fun texto(campo: String) = d[campo].orEmpty()
        fun fecha() = LocalDate.parse(texto("fecha"))
        fun version() = texto("version").ifEmpty { null }
        fun forzar() = d[FORZAR] == "1"
        fun consulta(): Long = e.consultaId?.let(::remotoIdDeLaWeb)
            ?: throw IllegalStateException(MOTIVO_FALTA_LA_CONSULTA)
        fun fila(): Long = remotoIdDeLaWeb(e.datoId) ?: throw IllegalStateException("${e.datoId} no es una fila de la web")
        return when (e.accion) {
            AccionOdontologia.FICHA, AccionOdontologia.COMPLETAR_FICHA -> {
                // RF-71: los datos del paciente al enviarla (si se corrigió el DNI, va el corregido).
                val paciente = db.pacientesQueries.pacientePorId(e.pacienteId).lista { it.toModel() }.firstOrNull()
                    ?: throw IllegalStateException("El paciente ya no está en el dispositivo")
                Respuesta.DeFicha(api.crearFicha(e.clave, fichaParaEnviar(paciente)))
            }
            AccionOdontologia.CONSULTA_ALTA -> Respuesta.DeConsulta(api.crearConsulta(e.clave, ficha))
            AccionOdontologia.ALERTA -> Respuesta.DeAlerta(
                api.guardarAlerta(e.clave, ficha, texto("alerta"), texto("alerta_descripcion"), consulta(), version(), forzar()),
            )
            AccionOdontologia.ODONTOGRAMA -> {
                val (cuadrados, circulos) = odontogramaParaLaWeb(odontogramaDesdeCampos(d))
                Respuesta.DeOdontograma(
                    api.guardarOdontograma(
                        e.clave, ficha, cuadrados, circulos, texto(CAMPO_TIEMPO), texto(CAMPO_PLAN), consulta(), version(), forzar(),
                    ),
                )
            }
            AccionOdontologia.PLAN_ALTA -> Respuesta.DePlan(api.agregarPlan(e.clave, ficha, texto("trabajo_realizar"), fecha(), consulta()))
            AccionOdontologia.PLAN_FECHA -> Respuesta.DePlan(api.cambiarPlan(e.clave, fila(), CambioDelPlan.Fecha(fecha())))
            AccionOdontologia.PLAN_COMPLETADO -> Respuesta.DePlan(api.cambiarPlan(e.clave, fila(), CambioDelPlan.Completado(d["completado"] == "1")))
            AccionOdontologia.PLAN_TEXTO -> Respuesta.DePlan(api.cambiarPlan(e.clave, fila(), CambioDelPlan.Texto(texto("trabajo_realizar"))))
            AccionOdontologia.PLAN_BAJA -> {
                api.borrarPlan(e.clave, fila())
                Respuesta.DeBaja()
            }
            AccionOdontologia.TRABAJO_ALTA -> Respuesta.DeTrabajo(
                api.agregarTrabajo(e.clave, ficha, fecha(), texto("trabajo_realizado"), texto("debe"), texto("haber"), consulta()),
            )
            AccionOdontologia.TRABAJO_EDITAR -> Respuesta.DeTrabajo(
                api.cambiarTrabajo(
                    e.clave, fila(), fecha(), texto("trabajo_realizado"),
                    MontoAEnviar(texto("debe"), d["debe_sin_tocar"] == "1"), MontoAEnviar(texto("haber"), d["haber_sin_tocar"] == "1"), consulta(),
                ),
            )
            AccionOdontologia.TRABAJO_BAJA -> Respuesta.DeBaja(api.borrarTrabajo(e.clave, fila()).let(BajaConSaldosDto::saldos))
            AccionOdontologia.RADIOGRAFIA_ALTA -> {
                val archivo = hq.archivoPorId(texto("archivo_id")).lista { it.toModel() }.firstOrNull()
                val bytes = archivo?.rutaLocal?.let { archivos?.leer(it) }
                    ?: throw IllegalStateException("La radiografía ya no está en el dispositivo")
                Respuesta.DeRadiografia(api.subirRadiografia(e.clave, ficha, texto("nombre"), bytes, texto("titulo"), texto("descripcion"), consulta()))
            }
            AccionOdontologia.RADIOGRAFIA_BAJA -> {
                api.borrarRadiografia(e.clave, fila())
                Respuesta.DeBaja()
            }
            // Spec 108: las secciones de una fila enteras (gana lo último) y cada cuota con solo lo suyo (RF-20, RF-25, RF-26).
            AccionOdontologia.HISTORIA_MEDICA, AccionOdontologia.EXAMEN_CLINICO, AccionOdontologia.EXAMEN_INTRABUCAL -> {
                val seccion = seccionDeUnaFila(e.accion)
                Respuesta.DeSeccion(seccion, api.guardarSeccionDeUnaFila(e.clave, seccion, ficha, d - FORZAR, consulta()))
            }
            AccionOdontologia.CUOTA_ALTA -> Respuesta.DeCuotas(listOf(api.agregarCuota(e.clave, ficha, d - FORZAR, consulta())))
            AccionOdontologia.CUOTAS_GENERAR -> Respuesta.DeCuotas(api.generarCuotas(e.clave, ficha, cuotasDelEnvio(e).map { it.campos }, consulta()))
            AccionOdontologia.CUOTA_EDITAR -> Respuesta.DeCuotas(listOf(api.cambiarCuota(e.clave, fila(), d - FORZAR, consulta())))
            AccionOdontologia.CUOTA_BAJA -> {
                api.borrarCuota(e.clave, fila())
                Respuesta.DeBaja()
            }
        }
    }

    private fun seccionDeUnaFila(accion: AccionOdontologia): SeccionDeUnaFila = when (accion) {
        AccionOdontologia.HISTORIA_MEDICA -> SeccionDeUnaFila.HISTORIA_MEDICA
        AccionOdontologia.EXAMEN_CLINICO -> SeccionDeUnaFila.EXAMEN_CLINICO
        else -> SeccionDeUnaFila.EXAMEN_INTRABUCAL
    }

    // ---------- Confirmación (dentro de la transacción) ----------

    private suspend fun confirmar(e: EnvioOdontologia, ficha: Long, r: Respuesta) {
        val sello = ahora()
        val p = e.pacienteId
        when (r) {
            is Respuesta.DeFicha -> {
                // RF-75b: el completado solo deja la marca; no cambia nada del paciente en la app.
                if (e.accion == AccionOdontologia.FICHA) confirmarFicha(p, r.dto.id, sello)
                marcarFichaCompletada(p, sello)
            }
            is Respuesta.DeConsulta -> {
                val local = hq.consultaPorId(e.datoId).lista { it.toModel() }.firstOrNull()
                val leida = consultaWebLeida(r.dto.id, r.dto.estado, r.dto.activo, r.dto.fecha, r.dto.creada)
                val nueva = Consulta(
                    leida.id, p, local?.medicoId.orEmpty(), OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA,
                    leida.fecha ?: local?.fecha ?: LocalDate.parse("1970-01-01"), leida.estado, remotoId = r.dto.id.toString(),
                )
                hq.upsertConsulta(nueva.toRow(sello, dirty = false))
                local?.let { hq.upsertConsulta(it.toRow(sello, deleted = true, dirty = false)) }
                repuntarConsulta(p, e.datoId, nueva.id, sello)
                anotarReemplazo(p, e.datoId, nueva.id, sello)
            }
            is Respuesta.DeAlerta -> {
                hq.upsertRegistro(filaDeAlertaWeb(p, ficha, r.dto).toRow(sello, dirty = false))
                actualizarVersion(e, r.dto.version)
            }
            is Respuesta.DeOdontograma -> {
                hq.upsertRegistro(filaDeOdontogramaWeb(p, ficha, r.dto).toRow(sello, dirty = false))
                actualizarVersion(e, r.dto.version)
            }
            is Respuesta.DePlan -> filaDePlanWeb(p, ficha, r.dto)?.let { reemplazar(e, it.id, sello) { hq.upsertRegistro(it.toRow(sello, dirty = false)) } }
            is Respuesta.DeTrabajo -> {
                // Spec 103 (RF-36): la fila que la app confirmó es del médico de su consulta (la respuesta no trae `del_medico`).
                val medicoDeLaConsulta = e.consultaId?.let { c -> hq.consultaPorId(c).lista { it.toModel() }.firstOrNull()?.medicoId }
                filaDeTrabajoWeb(p, ficha, r.dto.trabajo, medicoDeLaConsulta, delMedico = medicoDeLaConsulta?.let { true })?.let { reemplazar(e, it.id, sello) { hq.upsertRegistro(it.toRow(sello, dirty = false)) } }
                guardarSaldos(r.dto.saldos, sello)
            }
            is Respuesta.DeBaja -> {
                // La web borró también el archivo de la radiografía: la copia del dispositivo sobra.
                if (e.accion == AccionOdontologia.RADIOGRAFIA_BAJA) {
                    hq.archivosDeRegistro(e.datoId).lista { it.toModel() }.mapNotNull { it.rutaLocal }.forEach { runCatching { archivos?.borrar(it) } }
                }
                borrarRegistro(e.datoId, sello)
                guardarSaldos(r.saldos, sello)
            }
            is Respuesta.DeRadiografia -> {
                val (registro, archivo) = filaDeRadiografiaWeb(p, ficha, r.dto)
                val local = hq.archivosDeRegistro(e.datoId).lista { it.toModel() }.firstOrNull()
                reemplazar(e, registro.id, sello) {
                    hq.upsertRegistro(registro.toRow(sello, dirty = false))
                    hq.upsertArchivo(archivo.copy(rutaLocal = local?.rutaLocal, tamanioBytes = local?.tamanioBytes ?: 0).toRow(sello, dirty = false))
                }
            }
            is Respuesta.DeSeccion -> {
                val id = when (r.seccion) {
                    SeccionDeUnaFila.HISTORIA_MEDICA -> IdsOdontologiaWeb.historiaMedica(ficha)
                    SeccionDeUnaFila.EXAMEN_CLINICO -> IdsOdontologiaWeb.examenClinico(ficha)
                    SeccionDeUnaFila.EXAMEN_INTRABUCAL -> IdsOdontologiaWeb.examenIntrabucal(ficha)
                }
                val leida = if (r.seccion == SeccionDeUnaFila.HISTORIA_MEDICA) historiaMedicaDeLaWeb(r.json) else examenDeLaWeb(r.json, r.seccion.casillas)
                // La web ya la guardó: si su respuesta no se entiende, la próxima lectura trae cómo quedó (reintentar no cambia nada).
                if (leida is SeccionDeOrtodoncia.ConFila) {
                    val web = filaDeSeccionWeb(p, ficha, id, r.seccion.tipo, leida)
                    reemplazar(e, id, sello) { escribirConfirmada(e, e.datoId, web, sello) }
                } else {
                    log.w { "la ${r.seccion} que devolvió la web no se entiende: queda la del dispositivo" }
                }
            }
            is Respuesta.DeCuotas -> {
                // En «Generar cuotas» la web las devuelve en el orden enviado: cada cuota del dispositivo pasa a la suya.
                val viejas = if (e.accion == AccionOdontologia.CUOTAS_GENERAR) cuotasDelEnvio(e).map { it.id } else listOf(e.datoId)
                if (viejas.size != r.cuotas.size) log.w { "la web devolvió ${r.cuotas.size} cuotas de ${viejas.size}" }
                for ((vieja, dto) in viejas.zip(r.cuotas)) {
                    val web = filaDeCuotaWeb(p, ficha, dto)
                    if (web == null) log.w { "la cuota ${dto.id} que devolvió la web no se entiende (valor): no se guarda" }
                    reemplazar(e, IdsOdontologiaWeb.cuota(dto.id), sello, vieja) { web?.let { escribirConfirmada(e, vieja, it, sello) } }
                }
            }
        }
    }

    /**
     * Spec 108 (RF-16, RF-30): la fila confirmada con lo que devolvió la web; si todavía quedan otros envíos del mismo dato (salieron
     * o se cargaron después), sigue con lo del dispositivo encima, hasta que se confirme el último. Ya figura en la web: sin marca.
     */
    private suspend fun escribirConfirmada(e: EnvioOdontologia, vieja: Id, web: RegistroClinico, sello: Long) {
        val quedan = cola.envios(e.pacienteId).any {
            it.clave != e.clave && it.estado != EstadoEnvioOdontologia.Descartado && (it.cubre(vieja) || it.cubre(web.id))
        }
        val local = if (quedan) (hq.registroPorId(vieja).lista { it.toModel() }.firstOrNull() ?: hq.registroPorId(web.id).lista { it.toModel() }.firstOrNull()) else null
        val fila = local?.let { l ->
            web.copy(campos = web.campos + l.campos.filterKeys { it != OdontologiaBackend.CAMPO_FICHA && it != CAMPO_ALTA_CUOTA }, fecha = l.fecha ?: web.fecha)
        } ?: web
        hq.upsertRegistro(fila.toRow(sello, dirty = false))
        val marca = OdontologiaBackend.PREFIJO_MARCA + web.id
        db.pacientesQueries.extrasDePaciente(e.pacienteId, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }.filter { it.clave == marca }
            .forEach { db.pacientesQueries.upsertPacienteExtra(it.toRow(sello, deleted = true, dirty = false)) }
    }

    /**
     * Spec 104 (RF-78): la ficha confirmada. El vínculo del paciente (el mismo de la 102, sin `dirty`), la alerta y el odontograma
     * cargados mientras tanto pasan a los ids de la ficha y las filas creadas para la web toman su número.
     */
    private suspend fun confirmarFicha(pacienteId: Id, fichaId: Long, sello: Long) {
        val pq = db.pacientesQueries
        val esp = OdontologiaRepository.ESPECIALIDAD
        pq.upsertPacienteExtra(PacienteExtra(pacienteId, esp, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, fichaId.toString()).toRow(sello, dirty = false))
        pq.extrasDePaciente(pacienteId, esp).lista { it.toModel() }.filter { it.clave == PacientesHcRepository.EXTRA_VINCULO_DESCARTADO }
            .forEach { pq.upsertPacienteExtra(it.toRow(sello, deleted = true, dirty = false)) }
        val renombres = mapOf(
            IdsFichaPendiente.alerta(pacienteId) to IdsOdontologiaWeb.alerta(fichaId),
            IdsFichaPendiente.odontograma(pacienteId) to IdsOdontologiaWeb.odontograma(fichaId),
        )
        for (r in hq.registrosDePacienteTodos(pacienteId, esp).lista { it.toModel() }) {
            if (!esPropioOdontologia(r.id) || !r.campos[OdontologiaBackend.CAMPO_FICHA].isNullOrEmpty()) continue
            val campos = r.campos + (OdontologiaBackend.CAMPO_FICHA to fichaId.toString())
            val nuevoId = renombres[r.id]
            if (nuevoId == null) {
                hq.upsertRegistro(r.copy(campos = campos).toRow(sello, dirty = false))
            } else {
                hq.upsertRegistro(r.copy(id = nuevoId, campos = campos).toRow(sello, dirty = false))
                hq.upsertRegistro(r.toRow(sello, deleted = true, dirty = false))
            }
        }
        cola.envios(pacienteId).filter { it.datoId in renombres }.forEach { cola.guardar(it.copy(datoId = renombres.getValue(it.datoId))) }
    }

    /** RF-75b: la ficha del paciente ya se completó (o se creó, o se descartó su completado) desde este dispositivo. */
    private suspend fun marcarFichaCompletada(pacienteId: Id, sello: Long) {
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, OdontologiaRepository.ESPECIALIDAD, EXTRA_FICHA_COMPLETADA, "1").toRow(sello, dirty = false))
    }

    /**
     * Escribe la fila de la web ([escribir]) y, si el envío era de una fila del dispositivo ([vieja], `odp-`; en «Generar cuotas»,
     * cada cuota), la borra y repunta la cola.
     */
    private suspend fun reemplazar(e: EnvioOdontologia, idWeb: Id, sello: Long, vieja: Id = e.datoId, escribir: suspend () -> Unit) {
        escribir()
        if (vieja == idWeb) return
        borrarRegistro(vieja, sello)
        anotarReemplazo(e.pacienteId, vieja, idWeb, sello)
        cola.envios(e.pacienteId).filter { it.datoId == vieja && it.clave != e.clave }.forEach { cola.guardar(it.copy(datoId = idWeb)) }
    }

    /**
     * C3: lo creado en el dispositivo ([vieja], `odp-…`) ya es [nueva] en la web: queda anotado (`paciente_extra`, `dirty = 0`) para
     * que la pantalla, que sigue con el id `odp-`, pueda editarlo o borrarlo (`OdontologiaRepository.filaActiva`).
     */
    private suspend fun anotarReemplazo(pacienteId: Id, vieja: Id, nueva: Id, sello: Long) {
        if (!esPropioOdontologia(vieja)) return
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, OdontologiaRepository.ESPECIALIDAD, PREFIJO_REEMPLAZO + vieja, nueva).toRow(sello, dirty = false))
    }

    /** Baja en el dispositivo de una fila (y su archivo), con `dirty = 0`. */
    private suspend fun borrarRegistro(id: Id, sello: Long) {
        hq.registroPorId(id).lista { it.toModel() }.firstOrNull()?.let { hq.upsertRegistro(it.toRow(sello, deleted = true, dirty = false)) }
        hq.archivosDeRegistro(id).lista { it.toModel() }.forEach { hq.upsertArchivo(it.toRow(sello, deleted = true, dirty = false)) }
    }

    /** Lo que colgaba de la consulta del dispositivo pasa a la de la web: filas, archivos y la cola. */
    private suspend fun repuntarConsulta(pacienteId: Id, vieja: Id, nueva: Id, sello: Long) {
        hq.registrosDePacienteTodos(pacienteId, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }
            .filter { it.consultaId == vieja }.forEach { hq.upsertRegistro(it.copy(consultaId = nueva).toRow(sello, dirty = false)) }
        hq.archivosDePacienteTodos(pacienteId).lista { it.toModel() }
            .filter { it.consultaId == vieja }.forEach { hq.upsertArchivo(it.copy(consultaId = nueva).toRow(sello, dirty = false)) }
        cola.envios(pacienteId).filter { it.consultaId == vieja }.forEach { cola.guardar(it.copy(consultaId = nueva)) }
    }

    /** Lo que sigue en la cola de la alerta o el odontograma va con la versión nueva: si no, la web lo tomaría por un cambio ajeno. */
    private suspend fun actualizarVersion(e: EnvioOdontologia, version: String?) {
        cola.envios(e.pacienteId).filter { it.datoId == e.datoId && it.clave != e.clave }
            .forEach { cola.guardar(it.copy(datos = it.datos + ("version" to version.orEmpty()))) }
    }

    private suspend fun guardarSaldos(saldos: List<SaldoWebDto>, sello: Long) {
        for (s in saldos) {
            val fila = hq.registroPorId(IdsOdontologiaWeb.trabajo(s.id)).lista { it.toModel() }.firstOrNull() ?: continue
            if (fila.campos[OdontologiaBackend.CAMPO_SALDO_WEB] == s.saldo) continue
            hq.upsertRegistro(fila.copy(campos = fila.campos + (OdontologiaBackend.CAMPO_SALDO_WEB to s.saldo)).toRow(sello, dirty = false))
        }
    }

    companion object {
        /** RF-31: unos 4 s después del último cambio. */
        const val ESPERA_MS = 4_000L

        /** Reintentos de las fallas transitorias: 15 s, 1 min, 5 min y después cada 5 min. */
        val ESPERAS_DE_REINTENTO = listOf(15_000L, 60_000L, 300_000L)

        const val FORZAR = "forzar"
        const val MOTIVO_SIN_VINCULO = "el paciente no está vinculado con la web de odontología"
        private const val CAMPO_TIEMPO = com.salud360.core.data.odontologia.CAMPO_TIEMPO_ESTIMADO
        private const val CAMPO_PLAN = com.salud360.core.data.odontologia.CAMPO_PLAN_TRATAMIENTO
    }
}
