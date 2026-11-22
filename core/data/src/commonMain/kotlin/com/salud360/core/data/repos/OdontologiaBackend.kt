package com.salud360.core.data.repos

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
import com.salud360.core.data.network.hc.LicenciaOdontologiaDto
import com.salud360.core.data.network.hc.LicenciasOdontologiaApi
import com.salud360.core.data.network.hc.LicenciasOdontologiaApiRemota
import com.salud360.core.data.network.hc.LicenciasOdontologiaDto
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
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
 * La HC de odontología leída de la web (spec 102), **de solo lectura**: [soloLectura] `true`, así que `HcApiSync` no le manda
 * nada; no envía por su cuenta ni administra licencias desde el panel (D5).
 *
 * [traerConsultas] vincula al paciente por DNI si todavía no lo está (`PacientesHcRepository.vinculoPorDni`, RF-21 a RF-26) y
 * trae en un solo pedido su historia (`pacientes/{id}/historia`, RF-10): las cinco secciones, que son del paciente, y las
 * consultas de la web listadas. Todo se guarda en las tablas genéricas con ids propios `odw-…` (RF-55), `remoto_id` y
 * `dirty = 0` (RF-56): nada sale hacia la web ni hacia turnos. Lo del dispositivo (ids sin `odw-`, spec 101) nunca se toca.
 *
 * - RF-57: un error no escribe nada; un valor vacío no pisa uno ya traído; una fila que no se entiende no se guarda.
 * - RF-58: lo ya traído que deja de venir en una respuesta correcta se conserva y se marca «Ya no figura en la web» (filas
 *   `odo_ausente_<id>` de `paciente_extra`, como la HC general); la marca se quita sola si vuelve.
 * - RF-59: un valor distinto que manda la web reemplaza al que había.
 * - Una lectura por minuto por paciente y médico; «Actualizar» ([Refrescable]) se lo salta.
 */
class OdontologiaBackend internal constructor(
    private val db: Salud360Db,
    private val api: OdontologiaApi,
    private val pacientes: PacientesHcRepository,
    private val ahora: () -> Long = ::ahoraMillis,
    /** Las licencias del panel del administrador (T13, D5); sin ella, leerlas o guardarlas falla. */
    private val licencias: LicenciasOdontologiaApi? = null,
) : HcBackend, Refrescable {
    constructor(db: Salud360Db, cliente: HcApiClient, pacientes: PacientesHcRepository) :
        this(db, OdontologiaApiRemota(cliente), pacientes, licencias = LicenciasOdontologiaApiRemota(cliente))

    override val especialidad: String = ESPECIALIDAD

    /** Spec 102 (D1, RF-50): solo lee; la escritura es una spec posterior. */
    override val soloLectura: Boolean = true

    override val envioPropio: Boolean = false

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

    // ------------------------------------------------------------------
    // Lectura
    // ------------------------------------------------------------------

    override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = traerConsultas(pacienteId, medicoId, forzar = false)

    /**
     * Vincula y trae la historia del paciente, y devuelve sus consultas de la web del médico. Sin vínculo lanza
     * [TobbException] con el código del motivo (`documento_invalido`, `sin_ficha`, `varias_fichas`, `ya_no_vinculado`) y su
     * texto, sin pedir la historia (RF-26); un error de la API sale tal cual, sin reintento propio, salvo `no_corresponde`, que
     * sale con el texto de RF-29c y **no** descarta el vínculo (lo descarta la cartera).
     */
    override suspend fun traerConsultas(pacienteId: Id, medicoId: Id, forzar: Boolean): List<Consulta> = candado.withLock {
        val ficha = when (val v = pacientes.vinculoPorDni(pacienteId, especialidad)) {
            is VinculoPorDni.Vinculado -> v.fichaId
            is VinculoPorDni.NoSePudo -> throw v.error
            is VinculoPorDni.SinVincular -> throw TobbException(0, codigoDe(v.motivo), v.mensaje)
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
        val refDe = { c: Long? -> c?.let { IdsOdontologiaWeb.consulta(it) } }
        val conFicha = { campos: Map<String, String> -> campos + (CAMPO_FICHA to ficha.toString()) }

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
        }

        h.alerta?.let { a ->
            val id = IdsOdontologiaWeb.alerta(ficha)
            presentes += id
            guardar(
                RegistroClinico(
                    id, pacienteId, refDe(a.consultaId), especialidad, TIPO_ALERTA,
                    campos = conFicha(mapOf(CAMPO_ALERTA to a.alerta, CAMPO_DESCRIPCION to a.alertaDescripcion)), remotoId = a.id.toString(),
                ),
                sello,
            )
        }
        h.odontograma?.let { o ->
            val id = IdsOdontologiaWeb.odontograma(ficha)
            presentes += id
            val campos = odontogramaDeLaWeb(o.cuadrados, o.circulos, o.tiempoEstimado, o.planTratamiento).aCampos()
            guardar(
                RegistroClinico(id, pacienteId, refDe(o.consultaId), especialidad, TIPO_ODONTOGRAMA, campos = conFicha(campos), remotoId = o.id.toString()),
                sello,
            )
        }
        for (p in h.planTratamiento) {
            val id = IdsOdontologiaWeb.plan(p.id)
            presentes += id
            val fecha = diaDeLaWeb(p.fecha)
            if (fecha == null) {
                log.w { "el plan ${p.id} de la web no tiene fecha: no se guarda" }
                continue
            }
            val campos = mapOf(CAMPO_TRABAJO to p.trabajoRealizar, CAMPO_COMPLETADO to if (p.completado) "1" else "0", CAMPO_ALTA to p.id.toString())
            guardar(RegistroClinico(id, pacienteId, refDe(p.consultaId), especialidad, TIPO_PLAN, fecha, conFicha(campos), remotoId = p.id.toString()), sello)
        }
        for (t in h.trabajoRealizado) {
            val id = IdsOdontologiaWeb.trabajo(t.id)
            presentes += id
            val fila = trabajoRealizadoDeLaWeb(t.id, t.fecha, t.trabajoRealizado, t.debe, t.haber)
            if (fila == null) {
                log.w { "el trabajo realizado ${t.id} de la web no se entiende (fecha o montos): no se guarda" }
                continue
            }
            val campos = mapOf(
                CAMPO_TRABAJO to t.trabajoRealizado, CAMPO_DEBE_CENTAVOS to fila.debe.toString(), CAMPO_HABER_CENTAVOS to fila.haber.toString(),
                CAMPO_DEBE_WEB to t.debe, CAMPO_HABER_WEB to t.haber, CAMPO_SALDO_WEB to t.saldo, CAMPO_ALTA to t.id.toString(),
            )
            guardar(RegistroClinico(id, pacienteId, refDe(t.consultaId), especialidad, TIPO_TRABAJO, fila.fecha, conFicha(campos), remotoId = t.id.toString()), sello)
        }
        for (r in h.radiografias) {
            val id = IdsOdontologiaWeb.radiografia(r.id)
            presentes += id
            val creada = utcAArgentina(r.createdAt)
            val campos = mapOf(
                CAMPO_TITULO to r.titulo, CAMPO_DESCRIPCION to r.descripcion, CAMPO_NOMBRE_ORIGINAL to r.nombreOriginal,
                CAMPO_ES_IMAGEN to if (r.esImagen) "1" else "0", CAMPO_CREADA to (creada?.toString() ?: ""),
                CAMPO_ALTA to (instanteDeLaWeb(r.createdAt) ?: 0L).toString(),
            )
            val registro = RegistroClinico(id, pacienteId, refDe(r.consultaId), especialidad, TIPO_RADIOGRAFIA, creada?.date, conFicha(campos), remotoId = r.id.toString())
            if (!guardar(registro, sello)) continue
            guardarArchivo(
                Archivo(
                    IdsOdontologiaWeb.archivoRadiografia(r.id), pacienteId, refDe(r.consultaId), id, SECCION_RADIOGRAFIAS,
                    r.nombreOriginal, tipoDeArchivo(r.nombreOriginal), subido = true, remotoId = r.id.toString(),
                ),
                sello,
            )
        }
        marcar(pacienteId, medicoId, ficha, presentes, sello)
    }

    /**
     * Escribe [web] salvo que lo que hay sea de otro paciente o tenga cambios sin enviar (nunca pasa con `odw-`, pero no se
     * pisa). RF-57: un campo vacío (o una fecha o consulta de referencia que no vino) conserva el valor anterior. `false` si
     * no se pudo escribir.
     */
    private suspend fun guardar(web: RegistroClinico, sello: Long): Boolean {
        val fila = hq.registroPorId(web.id).uno { it }
        val actual = fila?.toModel()
        if (actual != null && (actual.pacienteId != web.pacienteId || fila.dirty != 0L)) return false
        val nuevo = if (actual == null) web else web.copy(
            campos = actual.campos + web.campos.filter { (k, v) -> v.isNotBlank() && !(k == CAMPO_PIEZAS && v == PIEZAS_VACIAS) || actual.campos[k].isNullOrBlank() },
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
     * desmarca. Solo filas `odw-` limpias: lo del dispositivo nunca se marca.
     */
    private suspend fun marcar(pacienteId: Id, medicoId: Id, ficha: Long, presentes: Set<Id>, sello: Long) {
        val traido = buildSet {
            hq.registrosDePacienteTodos(pacienteId, especialidad).lista { it }
                .filter { it.dirty == 0L && esDeLaWebOdontologia(it.id) }
                .map { it.toModel() }
                .filter { it.campos[CAMPO_FICHA] == ficha.toString() }
                .forEach { add(it.id) }
            hq.consultasDePaciente(pacienteId, especialidad).lista { it }
                .filter { it.dirty == 0L && esDeLaWebOdontologia(it.id) && it.medico_id == medicoId }
                .forEach { add(it.id) }
        }
        val marcadas = marcasAusentes(pacienteId)
        val hoy = hoyEnArgentina(sello).toString()
        (traido - presentes - marcadas.keys).sorted().forEach {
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

    /** ZIP y RAR con su tipo (la radiografía de la web no es solo imagen, RF-46). */
    private fun tipoDeArchivo(nombre: String): String = when (nombre.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        else -> "application/octet-stream"
    }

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

        const val PREFIJO_MARCA = "odo_ausente_"
        const val CODIGO_NO_CORRESPONDE = "no_corresponde"
        const val CODIGO_LICENCIA_VENCIDA = "licencia_vencida"

        private const val CAMPO_PIEZAS = com.salud360.core.data.odontologia.CAMPO_PIEZAS
        private const val PIEZAS_VACIAS = "{}"
    }
}
