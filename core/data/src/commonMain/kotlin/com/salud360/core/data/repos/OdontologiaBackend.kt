package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.fichaVigente
import com.salud360.core.data.odontologia.avisoDeLaFicha
import com.salud360.core.data.odontologia.CODIGO_FICHA_PENDIENTE
import com.salud360.core.data.odontologia.motivoDeOdontologia
import com.salud360.core.data.hcgeneral.MotivoHc
import co.touchlab.kermit.Logger
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.HcLicenciaRequest
import com.salud360.core.data.network.hc.HistoriaOdontologiaDto
import com.salud360.core.data.network.hc.OdontologiaEscrituraApi
import com.salud360.core.data.network.hc.OdontologiaEscrituraApiRemota
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.SECCIONES_QUE_ESCRIBEN
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.seDejaPisar
import com.salud360.core.data.odontologia.yaNoExisteEnLaWeb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.OdontogramaWebDto
import com.salud360.core.data.network.hc.PlanWebDto
import com.salud360.core.data.network.hc.TrabajoWebDto
import com.salud360.core.data.network.hc.RadiografiaWebDto
import com.salud360.core.data.network.hc.tipoDeRadiografia
import com.salud360.core.data.network.hc.LicenciaOdontologiaDto
import com.salud360.core.data.network.hc.LicenciasOdontologiaApi
import com.salud360.core.data.network.hc.LicenciasOdontologiaApiRemota
import com.salud360.core.data.network.hc.LicenciasOdontologiaDto
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.EXTRA_BLOQUE_ORTODONCIA
import com.salud360.core.data.odontologia.SeccionDeOrtodoncia
import com.salud360.core.data.odontologia.TIPOS_DE_ORTODONCIA
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.TIPO_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.TIPO_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.TIPO_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.claveDeConsultaDeOrtodoncia
import com.salud360.core.data.odontologia.consultasDeOrtodoncia
import com.salud360.core.data.odontologia.cuotaDeLaWeb
import com.salud360.core.data.odontologia.esConsultaDeOrtodoncia
import com.salud360.core.data.odontologia.examenDeLaWeb
import com.salud360.core.data.odontologia.historiaMedicaDeLaWeb
import com.salud360.core.data.odontologia.llegoElBloqueDeOrtodoncia
import com.salud360.core.data.network.hc.OrtodonciaWebDto
import com.salud360.core.data.network.hc.CuotaWebDto
import com.salud360.core.data.odontologia.MotivoSinVinculo
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.aCampos
import com.salud360.core.data.odontologia.alNoCorresponderElContenido
import com.salud360.core.data.odontologia.consultaWebLeida
import com.salud360.core.data.odontologia.diaDeLaWeb
import com.salud360.core.data.odontologia.esDeLaWebOdontologia
import com.salud360.core.data.odontologia.hoyEnArgentina
import com.salud360.core.data.odontologia.instanteDeLaWeb
import com.salud360.core.data.odontologia.odontogramaDeLaWeb
import com.salud360.core.data.odontologia.remotoIdDeLaWeb
import com.salud360.core.data.odontologia.trabajoRealizadoDeLaWeb
import com.salud360.core.data.odontologia.utcAArgentina
import com.salud360.core.data.odontologia.visibleEnLectura
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_ALERTA
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_ALTA
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_COMPLETADO
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_DESCRIPCION
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_TITULO
import com.salud360.core.data.repos.OdontologiaRepository.Companion.CAMPO_TRABAJO
import com.salud360.core.data.repos.OdontologiaRepository.Companion.ESPECIALIDAD
import com.salud360.core.data.repos.OdontologiaRepository.Companion.SECCION_RADIOGRAFIAS
import com.salud360.core.data.repos.OdontologiaRepository.Companion.TIPO_ALERTA
import com.salud360.core.data.repos.OdontologiaRepository.Companion.TIPO_ODONTOGRAMA
import com.salud360.core.data.repos.OdontologiaRepository.Companion.TIPO_PLAN
import com.salud360.core.data.repos.OdontologiaRepository.Companion.TIPO_RADIOGRAFIA
import com.salud360.core.data.repos.OdontologiaRepository.Companion.TIPO_TRABAJO
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.auth.AvisoLicencia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull

/**
 * La HC de odontología leída de la web (spec 102) y escrita (spec 104): con la API de escritura escriben siempre las cinco
 * secciones (RF-3, cambio del 2026-12-01); sin ella, [soloLectura]. La escritura la manda su cola propia (`OdontologiaEnvio`, [envioPropio]), así que
 * `HcApiSync` nunca le manda nada; no administra licencias desde el panel (D5).
 *
 * [traerConsultas] vincula al paciente por DNI si todavía no lo está (`PacientesHcRepository.vinculoPorDni`, RF-21 a RF-26) y
 * trae en un solo pedido su historia (`pacientes/{id}/historia`, RF-10): las cinco secciones, que son del paciente, y las
 * consultas de la web listadas. Todo se guarda en las tablas genéricas con ids propios `odw-…` (RF-55), `remoto_id` y
 * `dirty = 0` (RF-56): nada sale hacia la web ni hacia turnos. Lo del dispositivo (ids sin `odw-`, spec 101) nunca se toca.
 *
 * - RF-57: un error no escribe nada; un valor vacío no pisa uno ya traído; una fila que no se entiende no se guarda. (Spec 108
 *   RF-16b, excepción a la 105 RF-39: en las cuatro secciones de ortodoncia «la web manda»: una fila completa y válida reemplaza
 *   también los textos vacíos; una clave que no vino sigue sin pisar.)
 * - RF-58: lo ya traído que deja de venir en una respuesta correcta se conserva y se marca «Ya no figura en la web» (filas
 *   `odo_ausente_<id>` de `paciente_extra`, como la HC general); la marca se quita sola si vuelve.
 * - RF-59: un valor distinto que manda la web reemplaza al que había.
 * - Una lectura por minuto por paciente y médico; «Actualizar» ([Refrescable]) se lo salta.
 * - Spec 105: las consultas de ortodoncia (tipo 1) se guardan como las demás, con la marca `odo_ortodoncia_<id>`; el bloque
 *   `ortodoncia` va a `registro_clinico` (tipos `odo_historia_medica`, `odo_examen_clinico`, `odo_examen_intrabucal` y una fila
 *   `odo_plan_pagos` por cuota). Sin bloque (servidor viejo) lo de ortodoncia no se marca ni se desmarca (RF-38c).
 * - Spec 108: lo que la app escribe en esas secciones pasa por la misma regla de la 104 (RF-30): lo que tiene un envío vigente
 *   (también cada cuota de un «Generar cuotas») no se pisa; el borrador de la historia médica no es un envío y no frena nada
 *   (RF-11b). Una cuota que la web borró sin envío de la app se marca como cualquier fila (RF-28c); la que borró la app ya no
 *   está en el dispositivo (RF-28b).
 */
class OdontologiaBackend internal constructor(
    private val db: Salud360Db,
    private val api: OdontologiaApi,
    private val pacientes: PacientesHcRepository,
    private val ahora: () -> Long = ::ahoraMillis,
    /** Las licencias del panel del administrador (T13, D5); sin ella, leerlas o guardarlas falla. */
    private val licencias: LicenciasOdontologiaApi? = null,
    /** Spec 104: la API de escritura; con ella escriben las cinco secciones (RF-3), sin ella ninguna. */
    val escritura: OdontologiaEscrituraApi? = null,
    /** Spec 104 (RF-38): la cola de envíos, para que la lectura no pise lo que tiene un envío pendiente, rechazado o en conflicto. */
    private val cola: ColaOdontologia? = null,
) : HcBackend, Refrescable {
    constructor(db: Salud360Db, cliente: HcApiClient, pacientes: PacientesHcRepository, cola: ColaOdontologia? = null) :
        this(
            db, OdontologiaApiRemota(cliente), pacientes, licencias = LicenciasOdontologiaApiRemota(cliente),
            escritura = OdontologiaEscrituraApiRemota(cliente), cola = cola,
        )

    override val especialidad: String = ESPECIALIDAD

    /**
     * Spec 104 (RF-3, RF-3b; cambio del 2026-12-01): las secciones que escriben: las cinco siempre con la API de escritura (el
     * perfil las informa, pero no decide), ninguna sin ella. Es la lista con que la pantalla decide «Solo lectura»; desde la 108
     * (A5) también las cuatro de ortodoncia ([SECCIONES_QUE_ESCRIBEN], la misma de [escribe]).
     */
    val seccionesQueEscriben: StateFlow<List<String>> = MutableStateFlow(if (escritura != null) SECCIONES_QUE_ESCRIBEN else emptyList()).asStateFlow()

    /** Spec 108: con la API de escritura escriben las cinco de la 104 y las cuatro de ortodoncia ([SECCIONES_QUE_ESCRIBEN]); sin ella, ninguna. */
    fun escribe(seccion: String): Boolean = escritura != null && seccion in SECCIONES_QUE_ESCRIBEN

    /** Spec 104: de solo lectura (como la 102) solo sin API de escritura. */
    override val soloLectura: Boolean get() = escritura == null

    /** Spec 104 (D1): envía por su cola propia (`OdontologiaEnvio`); `HcApiSync` no la atiende y lo de la 101 nunca sale (RNF-6). */
    override val envioPropio: Boolean = true

    /** D5: el panel guarda las licencias de odontología aparte, en memoria; la tabla `licencia` es de pediatría. */
    override val administraLicencia: Boolean = false

    /** RF-53: mientras rija la lectura, solo se listan las consultas traídas de la web (`odw-c…`); las de la 101 quedan ocultas. */
    override fun consultaVisible(consulta: Consulta): Boolean = visibleEnLectura(consulta.id)

    /** RF-60: los motivos propios de odontología (médico vinculado más de una vez, turnos no disponible, los del paciente). */
    override fun motivoDeLaLectura(nombreHc: String, e: Throwable): MotivoHc = motivoDeOdontologia(nombreHc, e)

    /** RF-31: la licencia de odontología la decide solo su servidor; no hay copia local. */
    override val licenciaSinCopiaLocal: Boolean = true

    private val log = Logger.withTag("HcOdontologia")
    private val hq get() = db.historiaClinicaQueries
    private val pq get() = db.pacientesQueries
    private val candado = Mutex()
    private val ultimaLectura = mutableMapOf<String, Long>()

    /** Los envíos del paciente que se está leyendo (con el [candado] tomado). */
    private var envios: List<EnvioOdontologia> = emptyList()

    // ------------------------------------------------------------------
    // Lectura
    // ------------------------------------------------------------------

    override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = traerConsultas(pacienteId, medicoId, forzar = false)

    /**
     * Vincula y trae la historia del paciente, y devuelve sus consultas de la web del médico. Sin vínculo lanza
     * [TobbException] con el código del motivo (`documento_invalido`, `varias_fichas`, `ya_no_vinculado`) y su texto, sin pedir
     * la historia (RF-26); sin ficha con ese DNI devuelve ninguna, sin motivo (spec 104, RF-79b); un error de la API sale tal cual, sin reintento propio, salvo `no_corresponde`, que
     * sale con el texto de RF-29c y **no** descarta el vínculo (lo descarta la cartera).
     */
    override suspend fun traerConsultas(pacienteId: Id, medicoId: Id, forzar: Boolean): List<Consulta> = candado.withLock {
        val ficha = when (val v = pacientes.vinculoPorDni(pacienteId, especialidad)) {
            is VinculoPorDni.Vinculado -> v.fichaId
            is VinculoPorDni.NoSePudo -> throw v.error
            is VinculoPorDni.SinVincular -> {
                // Spec 104 (RF-79b, 2026-12-01): sin ficha (o con la del paciente nuevo en camino) no hay aviso: la HC se ve vacía,
                // como un paciente sin consultas. Solo se dice si la web rechazó la ficha. Los demás motivos, como en la 102.
                val enCamino = cola?.envios(pacienteId)?.let(::fichaVigente)
                    ?.takeIf { v.motivo == MotivoSinVinculo.SIN_FICHA || v.motivo == MotivoSinVinculo.YA_NO_VINCULADO }
                if (enCamino != null) {
                    avisoDeLaFicha(enCamino)?.let { throw TobbException(0, CODIGO_FICHA_PENDIENTE, it) }
                    return@withLock emptyList()
                }
                if (v.motivo == MotivoSinVinculo.SIN_FICHA) return@withLock emptyList()
                throw TobbException(0, codigoDe(v.motivo), v.mensaje)
            }
        }
        val clave = "$pacienteId|$medicoId"
        val ultima = ultimaLectura[clave]
        if (forzar || ultima == null || ahora() - ultima >= ESPERA_MS) {
            val historia = try {
                api.historia(ficha)
            } catch (e: TobbException) {
                if (e.codigo == CODIGO_NO_CORRESPONDE) {
                    throw TobbException(e.status, e.codigo, alNoCorresponderElContenido().mensaje, cuerpo = e.cuerpo)
                }
                throw e
            }
            if (historia.pacienteId != ficha) {
                throw TobbException(0, "respuesta", "Respuesta inesperada de $especialidad: la historia es de la ficha ${historia.pacienteId} y se pidió la $ficha")
            }
            db.transaction { aplicar(pacienteId, medicoId, ficha, historia) }
            ultimaLectura[clave] = ahora()
        }
        consultasDeLaWeb(pacienteId, medicoId)
    }

    /** RF-61: el contenido es del paciente y ya llegó con la historia; abrir una consulta no pide nada. */
    override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit

    /** RF-27: la cartera del médico, emparejada por DNI (`PacientesHcRepository` con la estrategia `POR_DNI`). */
    override suspend fun traerPacientes(medicoId: Id): Int = pacientes.traerCartera(medicoId, especialidad)

    /**
     * Las marcas «Ya no figura en la web» del paciente: id `odw-…` de lo traído → fecha (Argentina) en que se notó.
     */
    suspend fun marcasAusentes(pacienteId: Id): Map<Id, String> =
        pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() }
            .filter { it.clave.startsWith(PREFIJO_MARCA) }
            .associate { it.clave.removePrefix(PREFIJO_MARCA) to it.valor }

    /**
     * RF-11, RF-45, RF-46: los bytes de una radiografía de la web, por `radiografias/{id}/archivo`. `null` si el archivo no es
     * una radiografía de la web o si el servidor ya no lo tiene (`404`); otro error sale tal cual.
     */
    override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? {
        if (archivo.seccion != SECCION_RADIOGRAFIAS || !esDeLaWebOdontologia(archivo.id)) return null
        val id = archivo.remotoId.toLongOrNull()?.takeIf { it > 0 } ?: remotoIdDeLaWeb(archivo.id) ?: return null
        return try {
            api.archivo(id)
        } catch (e: TobbException) {
            if (e.status == 404) null else throw e
        }
    }

    // ------------------------------------------------------------------
    // Licencia (RF-30 a RF-33)
    // ------------------------------------------------------------------

    /**
     * Lo que dice el servidor de odontología ahora (`auth/perfil`, un pedido, sin reintento), con la misma lectura que
     * pediatría (spec 004): con licencia y fecha es [EstadoLicenciaRemoto.Vigente]; el `403 licencia_vencida` es
     * [EstadoLicenciaRemoto.Vencida], salvo con `licencia` **explícitamente nula** (sin fila): [EstadoLicenciaRemoto.SinLicencia];
     * todo lo demás es [EstadoLicenciaRemoto.SinDato]. No escribe nada en el dispositivo (RF-31).
     */
    override suspend fun licenciaDelServidor(): EstadoLicenciaRemoto {
        val perfil = try {
            api.perfil()
        } catch (e: CancellationException) {
            throw e
        } catch (e: TobbException) {
            log.w { "no se pudo preguntar por la licencia de odontología: ${e.codigo ?: e.status}" }
            if (e.status != 403 || e.codigo != CODIGO_LICENCIA_VENCIDA) return EstadoLicenciaRemoto.SinDato
            return if (e.cuerpo?.get("licencia") is JsonNull) EstadoLicenciaRemoto.SinLicencia else EstadoLicenciaRemoto.Vencida
        } catch (e: Throwable) {
            log.w { "no se pudo preguntar por la licencia de odontología: ${e::class.simpleName}" }
            return EstadoLicenciaRemoto.SinDato
        }
        val licencia = perfil.licencia?.takeIf { it.vence.isNotBlank() } ?: return EstadoLicenciaRemoto.SinDato
        return EstadoLicenciaRemoto.Vigente(licencia.vence, licencia.avisoDesde, licencia.porVencer)
    }

    /** RF-33: la fecha de vencimiento de odontología si ya está en la ventana de aviso. */
    override suspend fun avisoDeLicencia(): AvisoLicencia? {
        val licencia = licenciaDelServidor() as? EstadoLicenciaRemoto.Vigente ?: return null
        return if (licencia.porVencer) AvisoLicencia(especialidad, licencia.vence) else null
    }

    // ------------------------------------------------------------------
    // Licencias del panel del administrador (RF-35 a RF-38, D5)
    // ------------------------------------------------------------------

    /**
     * `GET licencias` con el token del administrador. Va aparte de [traerLicencias] (que es para la tabla `licencia` de
     * pediatría): lo de odontología queda en memoria de quien lo pide. Un error sale tal cual (`sin_permiso` si no es el
     * administrador, `red`…).
     */
    suspend fun licenciasDelPanel(): LicenciasOdontologiaDto = apiDeLicencias().licencias()

    /** `PUT licencias/{medicoIdTobb}`: la web edita la primera fila o crea una (nunca una segunda) y devuelve cómo quedó. */
    suspend fun guardarLicenciaDelPanel(medicoIdTobb: Long, licencia: HcLicenciaRequest): LicenciaOdontologiaDto =
        apiDeLicencias().guardar(medicoIdTobb, licencia)

    private fun apiDeLicencias(): LicenciasOdontologiaApi =
        licencias ?: throw TobbException(0, "sin_api", "La historia clínica de odontología no tiene API de licencias")

    // ------------------------------------------------------------------
    // Escritura en el dispositivo (dentro de una transacción)
    // ------------------------------------------------------------------

    private suspend fun aplicar(pacienteId: Id, medicoId: Id, ficha: Long, h: HistoriaOdontologiaDto) {
        val sello = ahora()
        val presentes = mutableSetOf<Id>()
        // Spec 104 (RF-38): lo que tiene un envío pendiente, rechazado o en conflicto se sigue viendo como está en el dispositivo.
        envios = cola?.envios(pacienteId).orEmpty()

        for (c in h.consultas) {
            val leida = consultaWebLeida(c.id, c.estado, c.activo, c.fecha, c.creada)
            presentes += leida.id
            val fecha = leida.fecha
            if (fecha == null) {
                log.w { "la consulta ${c.id} de la web no tiene fecha: no se guarda" }
                continue
            }
            val actual = hq.consultaPorId(leida.id).uno { it.toModel() }
            if (actual != null && actual.pacienteId != pacienteId) continue
            val web = Consulta(leida.id, pacienteId, medicoId, especialidad, TIPO_CONSULTA, fecha, leida.estado, remotoId = c.id.toString())
            if (actual == null || actual.copy(updatedAt = null) != web) hq.upsertConsulta(web.toRow(sello, dirty = false))
            // Spec 105 (D1): la de ortodoncia lleva su marca aparte; sin tipo (servidor viejo), la marca queda como estaba.
            esConsultaDeOrtodoncia(c.tipo)?.let { marcarOrtodoncia(pacienteId, leida.id, it, sello) }
        }

        // Spec 105 (RF-38c): sin bloque (servidor viejo) lo de ortodoncia ya traído no se marca ni se desmarca.
        val noTocar = h.ortodoncia?.let { o ->
            aplicarOrtodoncia(pacienteId, ficha, o, presentes, sello)
            emptySet()
        } ?: deOrtodonciaYaTraido(pacienteId, ficha)

        h.alerta?.let { a ->
            presentes += IdsOdontologiaWeb.alerta(ficha)
            guardar(filaDeAlertaWeb(pacienteId, ficha, a), sello)
        }
        h.odontograma?.let { o ->
            presentes += IdsOdontologiaWeb.odontograma(ficha)
            guardar(filaDeOdontogramaWeb(pacienteId, ficha, o), sello)
        }
        for (p in h.planTratamiento) {
            presentes += IdsOdontologiaWeb.plan(p.id)
            val fila = filaDePlanWeb(pacienteId, ficha, p)
            if (fila == null) {
                log.w { "el plan ${p.id} de la web no tiene fecha: no se guarda" }
                continue
            }
            guardar(fila, sello)
        }
        for (t in h.trabajoRealizado) {
            presentes += IdsOdontologiaWeb.trabajo(t.id)
            val fila = filaDeTrabajoWeb(pacienteId, ficha, t, medicoId)
            if (fila == null) {
                log.w { "el trabajo realizado ${t.id} de la web no se entiende (fecha o montos): no se guarda" }
                continue
            }
            guardar(fila, sello)
        }
        for (r in h.radiografias) {
            presentes += IdsOdontologiaWeb.radiografia(r.id)
            val (registro, archivo) = filaDeRadiografiaWeb(pacienteId, ficha, r)
            if (!guardar(registro, sello)) continue
            guardarArchivo(archivo, sello)
        }
        marcar(pacienteId, medicoId, ficha, presentes, sello, noTocar)
    }

    /**
     * Spec 105: el bloque `ortodoncia`. Cada sección de una fila con datos se guarda (spec 108 RF-16b: la web manda, también los
     * vacíos; RF-30: salvo lo pendiente o rechazado); «sin cargar» no guarda nada y, si ya había una, no la suma a [presentes]:
     * queda con «Ya no figura en la web» (RF-38b). Las cuotas, una fila cada una (D2), con la misma regla. Lo que no se entiende
     * no se guarda ni se marca. Anota que el bloque llegó para esta ficha (RF-36).
     */
    private suspend fun aplicarOrtodoncia(pacienteId: Id, ficha: Long, o: OrtodonciaWebDto, presentes: MutableSet<Id>, sello: Long) {
        val secciones = listOf(
            Triple(IdsOdontologiaWeb.historiaMedica(ficha), TIPO_HISTORIA_MEDICA, historiaMedicaDeLaWeb(o.historiaMedica)),
            Triple(IdsOdontologiaWeb.examenClinico(ficha), TIPO_EXAMEN_CLINICO, examenDeLaWeb(o.examenClinico, CASILLAS_EXAMEN_CLINICO)),
            Triple(IdsOdontologiaWeb.examenIntrabucal(ficha), TIPO_EXAMEN_INTRABUCAL, examenDeLaWeb(o.examenIntrabucal, CASILLAS_EXAMEN_INTRABUCAL)),
        )
        for ((id, tipo, seccion) in secciones) {
            when (seccion) {
                SeccionDeOrtodoncia.SinCargar -> Unit
                SeccionDeOrtodoncia.NoSeEntiende -> {
                    presentes += id
                    log.w { "la sección $tipo de la web no se entiende: no se guarda" }
                }
                is SeccionDeOrtodoncia.ConFila -> {
                    presentes += id
                    guardar(filaDeSeccionWeb(pacienteId, ficha, id, tipo, seccion), sello, laWebManda = true)
                }
            }
        }
        for (c in o.planPagos) {
            presentes += IdsOdontologiaWeb.cuota(c.id)
            val fila = filaDeCuotaWeb(pacienteId, ficha, c)
            if (fila == null) {
                log.w { "la cuota ${c.id} de la web no se entiende (valor): no se guarda" }
                continue
            }
            guardar(fila, sello, laWebManda = true)
        }
        pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, EXTRA_BLOQUE_ORTODONCIA, ficha.toString()).toRow(sello, dirty = false))
    }

    /** Lo de ortodoncia ya traído de esta ficha (secciones nuevas y consultas marcadas): lo que no se toca sin bloque. */
    private suspend fun deOrtodonciaYaTraido(pacienteId: Id, ficha: Long): Set<Id> = buildSet {
        hq.registrosDePacienteTodos(pacienteId, especialidad).lista { it.toModel() }
            .filter { it.tipo in TIPOS_DE_ORTODONCIA && it.campos[CAMPO_FICHA] == ficha.toString() }
            .forEach { add(it.id) }
        addAll(consultasDeOrtodoncia(pacienteId))
    }

    /** La marca de consulta de ortodoncia (`dirty = 0`): se pone o se quita según el tipo que mandó la web. */
    private suspend fun marcarOrtodoncia(pacienteId: Id, consultaId: Id, esOrtodoncia: Boolean, sello: Long) {
        val clave = claveDeConsultaDeOrtodoncia(consultaId)
        val tiene = pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() }.any { it.clave == clave }
        if (esOrtodoncia == tiene) return
        pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, clave, "1").toRow(sello, deleted = !esOrtodoncia, dirty = false))
    }

    /** Spec 105 (RF-20, D1): las consultas de la web del paciente que son de ortodoncia (ids `odw-c…`). */
    suspend fun consultasDeOrtodoncia(pacienteId: Id): Set<Id> =
        consultasDeOrtodoncia(pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() })

    /** Spec 105 (RF-36, RF-36b): si llegó alguna vez el bloque `ortodoncia` para la ficha vinculada del paciente. */
    suspend fun llegoElBloqueDeOrtodoncia(pacienteId: Id): Boolean =
        llegoElBloqueDeOrtodoncia(pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() })

    /**
     * Escribe [web] salvo que lo que hay sea de otro paciente o tenga cambios sin enviar (nunca pasa con `odw-`, pero no se
     * pisa). RF-57: un campo vacío (o una fecha o consulta de referencia que no vino) conserva el valor anterior; con
     * [laWebManda] (spec 108 RF-16b, las filas completas de ortodoncia) un campo vacío sí reemplaza y solo se conservan las
     * claves que no vinieron. `false` si no se pudo escribir.
     */
    private suspend fun guardar(web: RegistroClinico, sello: Long, laWebManda: Boolean = false): Boolean {
        if (!seDejaPisar(web.id, envios)) return false
        val fila = hq.registroPorId(web.id).uno { it }
        val actual = fila?.toModel()
        if (actual != null && (actual.pacienteId != web.pacienteId || fila.dirty != 0L)) return false
        val nuevo = if (actual == null) web else web.copy(
            campos = actual.campos + if (laWebManda) web.campos else web.campos.filter { (k, v) ->
                v.isNotBlank() && !(k == CAMPO_PIEZAS && v == PIEZAS_VACIAS) || actual.campos[k].isNullOrBlank()
            },
            fecha = web.fecha ?: actual.fecha,
            consultaId = web.consultaId ?: actual.consultaId,
        )
        if (nuevo != actual) hq.upsertRegistro(nuevo.toRow(sello, dirty = false))
        return true
    }

    /** El archivo de una radiografía: lo ya bajado al dispositivo (ruta y tamaño) se conserva. */
    private suspend fun guardarArchivo(web: Archivo, sello: Long) {
        val fila = hq.archivoPorId(web.id).uno { it }
        val actual = fila?.toModel()
        if (actual != null && (actual.pacienteId != web.pacienteId || fila.dirty != 0L)) return
        val nuevo = if (actual == null) web else web.copy(
            rutaLocal = actual.rutaLocal,
            tamanioBytes = actual.tamanioBytes,
            nombre = web.nombre.ifBlank { actual.nombre },
            consultaId = web.consultaId ?: actual.consultaId,
        )
        if (nuevo != actual) hq.upsertArchivo(nuevo.toRow(sello, dirty = false))
    }

    /**
     * RF-58: lo ya traído de esta ficha (y las consultas de la web del médico) que no vino se marca; lo marcado que volvió se
     * desmarca. Solo filas `odw-` limpias: lo del dispositivo nunca se marca. Lo de [noTocar] (spec 105, RF-38c) queda como está.
     */
    private suspend fun marcar(pacienteId: Id, medicoId: Id, ficha: Long, presentes: Set<Id>, sello: Long, noTocar: Set<Id> = emptySet()) {
        val traido = buildSet<Id> {
            hq.registrosDePacienteTodos(pacienteId, especialidad).lista { it }
                .filter { it.dirty == 0L && esDeLaWebOdontologia(it.id) }
                .map { it.toModel() }
                .filter { it.campos[CAMPO_FICHA] == ficha.toString() }
                .forEach { add(it.id) }
            hq.consultasDePaciente(pacienteId, especialidad).lista { it }
                .filter { it.dirty == 0L && esDeLaWebOdontologia(it.id) && it.medico_id == medicoId }
                .forEach { add(it.id) }
        } - noTocar
        // Spec 104 (RF-41): la fila que no vino y cuyo envío la web rechazó porque ya no existe deja de verse (inactiva, sin
        // borrarse) sin marca, y ese envío deja de estar pendiente. Spec 108 (RF-28): sin marca aunque una lectura anterior se la
        // hubiera puesto (la web la borró antes de que saliera el cambio).
        val yaNoExisten = (traido - presentes).filter { id -> envios.any { it.datoId == id && yaNoExisteEnLaWeb(it) } }.toSet()
        // Lo mismo si ese envío ya se descartó antes de releer: el descarte de una fila de la web solo la oculta cuando la web
        // respondió que ya no existe (`ocultaAlDescartar`), así que inactiva + envío descartado = descartada por inexistente.
        val descartadasPorInexistentes = (traido - presentes - yaNoExisten).filter { id ->
            envios.any { it.datoId == id && it.estado == EstadoEnvioOdontologia.Descartado } &&
                hq.registroPorId(id).uno { it.toModel() }?.activo == false
        }.toSet()
        val marcadasAntes = marcasAusentes(pacienteId)
        for (id in descartadasPorInexistentes) {
            marcadasAntes[id]?.let { pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, PREFIJO_MARCA + id, it).toRow(sello, deleted = true, dirty = false)) }
        }
        for (id in yaNoExisten) {
            hq.registroPorId(id).uno { it.toModel() }?.takeIf { it.activo }?.let { hq.upsertRegistro(it.copy(activo = false).toRow(sello, dirty = false)) }
            marcadasAntes[id]?.let { pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, PREFIJO_MARCA + id, it).toRow(sello, deleted = true, dirty = false)) }
            envios.filter { it.datoId == id && yaNoExisteEnLaWeb(it) }.forEach { e ->
                cola?.actualizar(pacienteId, e.clave) { it.copy(estado = EstadoEnvioOdontologia.Descartado) }
            }
        }
        val marcadas = marcasAusentes(pacienteId)
        val hoy = hoyEnArgentina(sello).toString()
        (traido - presentes - marcadas.keys - yaNoExisten - descartadasPorInexistentes).sorted().forEach {
            pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, PREFIJO_MARCA + it, hoy).toRow(sello, dirty = false))
        }
        (marcadas.keys intersect presentes).sorted().forEach {
            pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, PREFIJO_MARCA + it, marcadas.getValue(it)).toRow(sello, deleted = true, dirty = false))
        }
    }

    private suspend fun consultasDeLaWeb(pacienteId: Id, medicoId: Id): List<Consulta> =
        hq.consultasDePaciente(pacienteId, especialidad).lista { it.toModel() }
            .filter { esDeLaWebOdontologia(it.id) && it.medicoId == medicoId }

    private fun codigoDe(motivo: MotivoSinVinculo): String = motivo.name.lowercase()

    // ------------------------------------------------------------------
    // Envío: no existe (RF-50)
    // ------------------------------------------------------------------

    override suspend fun asegurarConsulta(consulta: Consulta): String? = noEnvia("asegurarConsulta")
    override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = noEnvia("enviarSecciones")
    override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = noEnvia("enviarExamen")
    override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = noEnvia("enviarRegistros")
    override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = noEnvia("enviarEstado")
    override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = noEnvia("subirArchivo")
    override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = noEnvia("borrarArchivo")

    private fun noEnvia(operacion: String): Nothing =
        throw UnsupportedOperationException("La historia clínica de odontología es de solo lectura ($operacion)")

    companion object {
        /** Una lectura por minuto por paciente y médico, como la HC general. */
        const val ESPERA_MS = 60_000L

        /** El tipo de las consultas de la web (el único de la definición de odontología). */
        const val TIPO_CONSULTA = "consulta"

        /** La ficha de la web de la que vino la fila (para no mezclar dos fichas si el vínculo cambia, RF-29c). */
        const val CAMPO_FICHA = "ficha"

        /** Montos del trabajo realizado en centavos exactos (RF-44) y tal como los mandó la web. */
        const val CAMPO_DEBE_CENTAVOS = "debe_c"
        const val CAMPO_HABER_CENTAVOS = "haber_c"
        const val CAMPO_DEBE_WEB = "debe_web"
        const val CAMPO_HABER_WEB = "haber_web"
        const val CAMPO_SALDO_WEB = "saldo_web"

        /** Radiografías: nombre original, si es imagen («1»/«0») y fecha y hora de carga en Argentina (RF-45, RF-46). */
        const val CAMPO_NOMBRE_ORIGINAL = "nombre_original"
        const val CAMPO_ES_IMAGEN = "es_imagen"
        const val CAMPO_CREADA = "creada"

        /** Spec 104 (RF-40): la versión de la alerta y del odontograma en la web, la que se devuelve al escribir. */
        const val CAMPO_VERSION = "version"

        /** Spec 103 (RF-36): «1»/«0» si la fila del trabajo realizado es del médico de [CAMPO_DEL_MEDICO_DE]; sin ellos, no se sabe. */
        const val CAMPO_DEL_MEDICO = "del_medico"
        const val CAMPO_DEL_MEDICO_DE = "del_medico_de"

        const val PREFIJO_MARCA = "odo_ausente_"
        const val CODIGO_NO_CORRESPONDE = "no_corresponde"
        const val CODIGO_LICENCIA_VENCIDA = "licencia_vencida"

        private const val CAMPO_PIEZAS = com.salud360.core.data.odontologia.CAMPO_PIEZAS
        private const val PIEZAS_VACIAS = "{}"
    }
}

// ---------- Las filas de la web como se guardan en el dispositivo (spec 102; spec 104 las usa al confirmar un envío) ----------

private val ESPECIALIDAD_ODO = OdontologiaRepository.ESPECIALIDAD

private fun refDeConsulta(c: Long?): Id? = c?.let { IdsOdontologiaWeb.consulta(it) }

private fun Map<String, String>.conFicha(ficha: Long): Map<String, String> = this + (OdontologiaBackend.CAMPO_FICHA to ficha.toString())

/** La alerta de la web (una por ficha), con su versión si vino (spec 104, RF-40). */
internal fun filaDeAlertaWeb(pacienteId: Id, ficha: Long, a: AlertaWebDto): RegistroClinico {
    val campos = mapOf(CAMPO_ALERTA to a.alerta, CAMPO_DESCRIPCION to a.alertaDescripcion) +
        listOfNotNull(a.version?.let { OdontologiaBackend.CAMPO_VERSION to it })
    return RegistroClinico(
        IdsOdontologiaWeb.alerta(ficha), pacienteId, refDeConsulta(a.consultaId), ESPECIALIDAD_ODO, TIPO_ALERTA,
        campos = campos.conFicha(ficha), remotoId = a.id.toString(),
    )
}

/** El odontograma de la web (uno por ficha), pasado al modelo de la 101, con su versión si vino. */
internal fun filaDeOdontogramaWeb(pacienteId: Id, ficha: Long, o: OdontogramaWebDto): RegistroClinico {
    val campos = odontogramaDeLaWeb(o.cuadrados, o.circulos, o.tiempoEstimado, o.planTratamiento).aCampos() +
        listOfNotNull(o.version?.let { OdontologiaBackend.CAMPO_VERSION to it })
    return RegistroClinico(
        IdsOdontologiaWeb.odontograma(ficha), pacienteId, refDeConsulta(o.consultaId), ESPECIALIDAD_ODO, TIPO_ODONTOGRAMA,
        campos = campos.conFicha(ficha), remotoId = o.id.toString(),
    )
}

/** Una fila del plan de la web; null sin fecha (no se guarda). */
internal fun filaDePlanWeb(pacienteId: Id, ficha: Long, p: PlanWebDto): RegistroClinico? {
    val fecha = diaDeLaWeb(p.fecha) ?: return null
    val campos = mapOf(CAMPO_TRABAJO to p.trabajoRealizar, CAMPO_COMPLETADO to if (p.completado) "1" else "0", CAMPO_ALTA to p.id.toString())
    return RegistroClinico(
        IdsOdontologiaWeb.plan(p.id), pacienteId, refDeConsulta(p.consultaId), ESPECIALIDAD_ODO, TIPO_PLAN, fecha, campos.conFicha(ficha),
        remotoId = p.id.toString(),
    )
}

/** Una fila del trabajo realizado de la web, con los montos en centavos y como vinieron; null si no se entiende. */
/**
 * Spec 103 (RF-36): con [medicoId] (el médico de la sesión que leyó) y la marca [delMedico] (la de la web, o `true` para una fila que
 * la app misma confirmó), la fila guarda si es de ese médico, **con el médico** (otro médico no la hereda); sin marca, no se sabe.
 */
internal fun filaDeTrabajoWeb(pacienteId: Id, ficha: Long, t: TrabajoWebDto, medicoId: Id? = null, delMedico: Boolean? = t.delMedico): RegistroClinico? {
    val fila = trabajoRealizadoDeLaWeb(t.id, t.fecha, t.trabajoRealizado, t.debe, t.haber) ?: return null
    val marca = if (medicoId != null && delMedico != null) {
        mapOf(OdontologiaBackend.CAMPO_DEL_MEDICO to if (delMedico) "1" else "0", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medicoId)
    } else {
        emptyMap()
    }
    val campos = marca + mapOf(
        CAMPO_TRABAJO to t.trabajoRealizado,
        OdontologiaBackend.CAMPO_DEBE_CENTAVOS to fila.debe.toString(), OdontologiaBackend.CAMPO_HABER_CENTAVOS to fila.haber.toString(),
        OdontologiaBackend.CAMPO_DEBE_WEB to t.debe, OdontologiaBackend.CAMPO_HABER_WEB to t.haber, OdontologiaBackend.CAMPO_SALDO_WEB to t.saldo,
        CAMPO_ALTA to t.id.toString(),
    )
    return RegistroClinico(
        IdsOdontologiaWeb.trabajo(t.id), pacienteId, refDeConsulta(t.consultaId), ESPECIALIDAD_ODO, TIPO_TRABAJO, fila.fecha, campos.conFicha(ficha),
        remotoId = t.id.toString(),
    )
}

/** Spec 105: una sección de una fila de ortodoncia con datos (spec 108: también la que devuelve la web al escribirla). */
internal fun filaDeSeccionWeb(pacienteId: Id, ficha: Long, id: Id, tipo: String, s: SeccionDeOrtodoncia.ConFila): RegistroClinico =
    RegistroClinico(id, pacienteId, refDeConsulta(s.consultaId), ESPECIALIDAD_ODO, tipo, campos = s.campos.conFicha(ficha), remotoId = s.remotoId.toString())

/** Spec 105: una cuota del plan de pagos de la web (spec 108: también la que devuelve al escribirla); null si el valor no se entiende. */
internal fun filaDeCuotaWeb(pacienteId: Id, ficha: Long, c: CuotaWebDto): RegistroClinico? {
    val leida = cuotaDeLaWeb(c.id, c.cuota, c.valor, c.descripcion, c.extra, c.fecha, c.pagado) ?: return null
    return RegistroClinico(leida.id, pacienteId, refDeConsulta(c.consultaId), ESPECIALIDAD_ODO, TIPO_CUOTA, leida.fecha, leida.campos.conFicha(ficha), remotoId = c.id.toString())
}

/** Una radiografía de la web: su registro y la fila de su archivo (sin bytes: se bajan a pedido). */
internal fun filaDeRadiografiaWeb(pacienteId: Id, ficha: Long, r: RadiografiaWebDto): Pair<RegistroClinico, Archivo> {
    val id = IdsOdontologiaWeb.radiografia(r.id)
    val creada = utcAArgentina(r.createdAt)
    val campos = mapOf(
        CAMPO_TITULO to r.titulo, CAMPO_DESCRIPCION to r.descripcion, OdontologiaBackend.CAMPO_NOMBRE_ORIGINAL to r.nombreOriginal,
        OdontologiaBackend.CAMPO_ES_IMAGEN to if (r.esImagen) "1" else "0", OdontologiaBackend.CAMPO_CREADA to (creada?.toString() ?: ""),
        CAMPO_ALTA to (instanteDeLaWeb(r.createdAt) ?: 0L).toString(),
    )
    val registro = RegistroClinico(id, pacienteId, refDeConsulta(r.consultaId), ESPECIALIDAD_ODO, TIPO_RADIOGRAFIA, creada?.date, campos.conFicha(ficha), remotoId = r.id.toString())
    val archivo = Archivo(
        IdsOdontologiaWeb.archivoRadiografia(r.id), pacienteId, refDeConsulta(r.consultaId), id, SECCION_RADIOGRAFIAS,
        r.nombreOriginal, tipoDeRadiografia(r.nombreOriginal), subido = true, remotoId = r.id.toString(),
    )
    return registro to archivo
}
