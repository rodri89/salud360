package com.salud360.core.data.sync

import co.touchlab.kermit.Logger
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.pediatria.AVISO_SERVIDOR_VIEJO
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.data.pediatria.claveDeNoGuardado
import com.salud360.core.data.pediatria.consultaDeLaInternacion
import com.salud360.core.data.pediatria.hayInternacionesDeLaConsulta
import com.salud360.core.data.pediatria.internacionesQueSalenCon
import com.salud360.core.data.pediatria.cuerpoAEnviar
import com.salud360.core.data.pediatria.decisionDeEnvio
import com.salud360.core.data.pediatria.etiquetaDeCampo
import com.salud360.core.data.pediatria.hayQueAveriguar
import com.salud360.core.data.pediatria.tocadosDespuesDeConfirmar
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.repos.EnvioDeFichasAntecedentes
import com.salud360.core.data.repos.HcBackend
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.repos.HcPediatriaBackend
import com.salud360.core.data.repos.PacientesEnUso
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Envía a la API de cada historia clínica lo que se fue guardando en el dispositivo.
 *
 * La historia clínica se guarda **primero en el dispositivo**: el autoguardado de la consulta dispara
 * cada 600 ms de pausa mientras el médico escribe con el paciente delante, y el consultorio puede no
 * tener señal. Este motor junta los cambios pendientes de una consulta y los manda en un solo pedido,
 * con su propia espera de unos segundos, así treinta segundos de tecleo son unos pocos envíos y no uno
 * por tecla.
 *
 * Si el envío falla, la fila queda marcada como pendiente y se reintenta con esperas crecientes.
 * Nada se pierde: lo peor que pasa es que tarde en llegar.
 *
 * **Candado contra el envío (spec 002, RF-47 y RF-48):** un backend con [HcBackend.soloLectura] no recibe nada de este
 * motor, y lo que esté `dirty` en el dispositivo queda como está (ni se limpia ni se marca como enviado, para cuando
 * exista el envío). Se corta acá, en el motor, y no solo en el backend: `marcarSucia`, `empujarYa` y `empujarTodo` no
 * programan ni llaman nada, y [drenar] —por donde pasa todo envío, también los reintentos— sale antes de leer lo
 * pendiente. El contador [pendientes] no cambia: sigue contando lo local sin enviar.
 *
 * **Envío propio (spec 005, RF-5):** un backend con [HcBackend.envioPropio] (la HC general) se trata igual de cortado —nada se
 * manda ni se programa y lo `dirty` queda como está—, y además **no se cuenta** en [pendientes]: lo cuenta su propio motor. Sin esa
 * declaración, nada cambia: pediatría y las demás siguen como siempre.
 */
class HcApiSync(
    private val db: Salud360Db,
    /** Backend por código de especialidad. Una especialidad sin backend no se envía a ningún lado. */
    private val backends: Map<String, HcBackend>,
    /** Archivos guardados en el dispositivo. Sin él los adjuntos no se suben, el resto va igual. */
    private val archivos: ArchivoStore? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /**
     * Spec 008 (RF-25, RF-29): solo se envían las consultas del médico de la sesión (sin sesión, ninguna); lo de otro médico queda
     * `dirty`, tal cual, hasta que entre el suyo. `null` (tests anteriores): sin ese filtro.
     */
    private val medicoDeLaSesion: (() -> Id?)? = null,
    /** Spec 009 (RF-30): el paciente queda «en uso» mientras se envía su consulta, así no se une a mitad del envío. */
    private val enUso: PacientesEnUso? = null,
) {
    private val log = Logger.withTag("HcApiSync")
    private val hq get() = db.historiaClinicaQueries

    private val jobs = mutableMapOf<Id, Job>()
    private val candado = Mutex()
    private val _pendientes = MutableStateFlow(0)

    /** Cuántas consultas tienen cambios sin enviar, para avisarlo en la pantalla. */
    val pendientes: StateFlow<Int> = _pendientes.asStateFlow()

    private val fq get() = db.fichasAntecedentesQueries
    private val _avisosDeAntecedentes = MutableStateFlow<Map<Id, String>>(emptyMap())

    /**
     * Spec 011: por consulta, el aviso de que sus antecedentes quedaron pendientes después de un envío: lo que la web no guardó
     * (RF-42) o el servidor viejo (RF-46, RF-56). Se borra cuando un envío los deja confirmados.
     */
    val avisosDeAntecedentes: StateFlow<Map<Id, String>> = _avisosDeAntecedentes.asStateFlow()

    /** true si esta especialidad tiene API configurada. */
    fun activo(especialidad: String): Boolean = backends.containsKey(especialidad)

    /** Este motor no atiende a [backend]: es de solo lectura o envía por su cuenta ([HcBackend.envioPropio]). Sin backend, no. */
    private fun noLoAtiendeEsteMotor(backend: HcBackend?): Boolean = backend != null && (backend.soloLectura || backend.envioPropio)

    /**
     * true si la consulta es de una especialidad cuyo backend este motor no atiende (una que no existe no lo es).
     * Parte del candado contra el envío (ver la nota de la clase): corta antes de programar nada.
     */
    private suspend fun noLaAtiendeEsteMotor(consultaId: Id): Boolean {
        val especialidad = hq.consultaPorId(consultaId).uno { it.especialidad } ?: return false
        return noLoAtiendeEsteMotor(backends[especialidad])
    }

    /** true si la consulta es de una especialidad que envía por su cuenta: lo suyo ni se manda ni se cuenta acá. */
    private suspend fun esDeEnvioPropio(consultaId: Id): Boolean {
        val especialidad = hq.consultaPorId(consultaId).uno { it.especialidad } ?: return false
        return backends[especialidad]?.envioPropio == true
    }

    /**
     * Avisa que una consulta cambió. Reinicia la espera, así el envío sale cuando el médico deja de
     * escribir y no en cada tecla. Con un backend de solo lectura no programa nada.
     */
    fun marcarSucia(consultaId: Id, esperaMs: Long = ESPERA_MS) {
        scope.launch {
            if (noLaAtiendeEsteMotor(consultaId)) return@launch
            candado.withLock {
                jobs[consultaId]?.cancel()
                jobs[consultaId] = scope.launch {
                    delay(esperaMs)
                    drenar(consultaId)
                }
            }
        }
    }

    /** Envía ya, sin esperar: al cerrar la consulta, al salir de la pantalla o al volver la conexión. */
    fun empujarYa(consultaId: Id) {
        scope.launch {
            if (noLaAtiendeEsteMotor(consultaId)) return@launch
            candado.withLock { jobs[consultaId]?.cancel(); jobs.remove(consultaId) }
            drenar(consultaId)
        }
    }

    /**
     * El botón «Guardar» de la consulta (2026-12-05): manda ya, como [empujarYa], pero espera ese envío y dice si la consulta quedó con
     * algo sin enviar (`true`: sin señal o falla pasajera; el reintento sigue programado como siempre). `null` si este motor no la atiende
     * (solo lectura, envío propio o sin backend): no llama a nada.
     */
    suspend fun enviarYa(consultaId: Id): Boolean? {
        if (noLaAtiendeEsteMotor(consultaId)) return null
        val especialidad = hq.consultaPorId(consultaId).uno { it.toModel() }?.especialidad ?: return null
        if (!backends.containsKey(especialidad)) return null
        candado.withLock { jobs[consultaId]?.cancel(); jobs.remove(consultaId) }
        drenar(consultaId)
        return consultaId in hq.consultasDirty().lista { it.id } ||
            consultaId in hq.seccionValoresDirty().lista { it.consulta_id } ||
            consultaId in hq.examenesFisicosDirty().lista { it.consulta_id } ||
            consultaId in hq.archivosDirty().lista { it.consulta_id } ||
            consultaId in consultasDeAntecedentesPendientes()
    }

    /** Reintenta todo lo que haya quedado pendiente (al recuperar la conexión o al abrir la app). */
    fun empujarTodo() {
        scope.launch {
            val ids = mutableSetOf<Id>()
            ids += hq.consultasDirty().lista { it.id }
            ids += hq.seccionValoresDirty().lista { it.consulta_id }
            ids += hq.examenesFisicosDirty().lista { it.consulta_id }
            ids += hq.archivosDirty().lista { it.consulta_id }.filterNotNull()
            ids += consultasDeAntecedentesPendientes()
            ids.forEach { drenar(it) }
            recontar()
        }
    }

    /**
     * Manda todo lo pendiente de una consulta: la crea en la API si hace falta, después las secciones,
     * el examen físico y el estado. Solo se limpia lo que el servidor confirmó.
     */
    private suspend fun drenar(consultaId: Id, intento: Int = 0) {
        val fila = hq.consultaPorId(consultaId).uno { it.toModel() } ?: return
        // Spec 008 (RF-29): lo de otro médico (o sin sesión) no sale.
        medicoDeLaSesion?.let { sesion -> if (sesion() != fila.medicoId) return }
        // Sin backend, de solo lectura o de envío propio: no se manda nada y las filas siguen `dirty` (el candado de la clase).
        val backend = backends[fila.especialidad]?.takeUnless { noLoAtiendeEsteMotor(it) } ?: return
        enUso?.marcar(fila.pacienteId)
        try {
            val remotoId = backend.asegurarConsulta(fila)
            if (remotoId == null) {
                log.w { "la consulta $consultaId todavía no se puede enviar (falta resolver el paciente)" }
                return
            }

            val secciones = hq.seccionValoresDirty().lista { it }
                .filter { it.consulta_id == consultaId && it.deleted == 0L }
            // Spec 011: un backend con el formato nuevo manda los antecedentes aparte (abajo); lo pendiente de la versión
            // anterior pasa a sus fichas al leer con el servidor actualizado, y nunca viaja como sección.
            val conFichas = backend as? EnvioDeFichasAntecedentes
            // Los antecedentes del paciente no son una sección sino casillas de su propia tabla, pero
            // viajan como si lo fueran: una sección por categoría, con el valor "<tilde>|<detalle>".
            // Van en el mismo pedido que las secciones, con la consulta en la que se los cargó.
            val antecedentes = if (conFichas != null) emptyList() else hq.antecedentesDirty().lista { it }
                .filter { it.paciente_id == fila.pacienteId && it.especialidad == fila.especialidad && it.deleted == 0L }
            if (secciones.isNotEmpty() || antecedentes.isNotEmpty()) {
                val cuerpo = secciones.groupBy { it.seccion }
                    .mapValues { (_, filas) -> filas.associate { it.campo to it.valor } } +
                    antecedentes.groupBy { "antecedentes_${it.categoria}" }
                        .mapValues { (_, filas) -> filas.associate { it.clave to "${it.flag}|${it.detalle}" } }
                backend.enviarSecciones(remotoId, cuerpo)
                secciones.forEach { hq.limpiarSeccionValor(it.consulta_id, it.seccion, it.campo) }
                antecedentes.forEach { hq.limpiarAntecedente(it.id) }
            }

            // Spec 011: los antecedentes de esta consulta, con el formato nuevo, antes que las listas y que el estado. Primero se
            // averigua la versión si no se conoce o no se verificó en la sesión (RF-57, RF-58).
            var version: VersionServidor? = null
            var noGuardados = emptyList<String>()
            if (conFichas != null) {
                val paraMandar = antecedentesConContenido(consultaId) || internacionesPendientes(fila.pacienteId, fila.especialidad).isNotEmpty() ||
                    hq.antecedentesDirty().lista { it }.any { it.paciente_id == fila.pacienteId && it.especialidad == fila.especialidad && it.deleted == 0L }
                version = conFichas.versionDelServidor()
                if (hayQueAveriguar(version, conFichas.versionVerificadaEnLaSesion(), paraMandar)) {
                    version = conFichas.averiguarVersion(consultaId, remotoId)
                }
                if (version == VersionServidor.ACTUALIZADO) {
                    conFichas.transicionarPendientesViejos(fila.pacienteId)
                    noGuardados = enviarFichas(conFichas, consultaId, remotoId)
                }
            }

            // Las listas: como los antecedentes, son del paciente, y se mandan con la consulta en la
            // que se las cargó. La API devuelve con qué id quedó cada una; sin guardarlo, el próximo
            // envío las duplicaría del otro lado. Spec 011: con el formato nuevo, una internación sale solo con el servidor
            // actualizado, solo con la consulta de su ítem y cuando el ítem ya tiene id en la web, así viaja siempre con su
            // `item_id` (RF-37, RF-56); las que la web no guardó siguen pendientes (RF-42).
            val sucios = hq.registrosDirty().lista { it.toModel() }
                .filter { it.pacienteId == fila.pacienteId && it.especialidad == fila.especialidad }
            val fichasDelPaciente = if (conFichas == null) emptyMap() else fichasPorId(fila.pacienteId, fila.especialidad)
            val internacionesQueSalen = if (conFichas == null || version != VersionServidor.ACTUALIZADO) emptySet() else
                internacionesQueSalenCon(consultaId, sucios.filter { it.tipo == TIPO_INTERNACION }, fichasDelPaciente).map { it.id }.toSet()
            val registros = sucios.filter { conFichas == null || it.tipo != TIPO_INTERNACION || it.id in internacionesQueSalen }
            if (registros.isNotEmpty()) {
                val resultado = conFichas?.enviarRegistrosConRechazos(remotoId, registros)
                val ids = resultado?.ids ?: backend.enviarRegistros(remotoId, registros)
                registros.forEach { r ->
                    ids[r.id]?.let { hq.guardarRemotoIdRegistro(it, r.id) }
                    if (resultado == null || r.id !in resultado.noGuardados) hq.limpiarRegistro(r.id)
                }
                resultado?.noGuardados?.takeIf { it.isNotEmpty() }?.let { noGuardados = noGuardados + it.map { id -> "internacion.$id" } }
            }

            // Los adjuntos van después de las listas: la foto de un examen complementario cuelga de
            // esa fila y necesita el id con el que quedó del otro lado. Se suben de a uno, porque la
            // foto se saca en el consultorio y, si se corta la señal, conviene reintentar esa sola.
            if (archivos != null) {
                for (a in hq.archivosPendientesDeConsulta(consultaId, fila.pacienteId).lista { it.toModel() }) {
                    if (!a.activo) {
                        backend.borrarArchivo(remotoId, a)
                    } else if (a.remotoId.isBlank()) {
                        val bytes = a.rutaLocal?.let { archivos.leer(it) }
                        if (bytes == null) {
                            // Pasa con lo que bajó otro dispositivo: la fila está, el archivo no.
                            log.w { "el adjunto ${a.nombre} no está en este dispositivo: no se sube" }
                        } else {
                            backend.subirArchivo(remotoId, a, bytes)?.let { hq.guardarRemotoIdArchivo(it, a.id) }
                        }
                    }
                    hq.limpiarArchivo(a.id)
                }
            }

            val examenSucio = hq.examenesFisicosDirty().lista { it }.firstOrNull { it.consulta_id == consultaId }
            if (examenSucio != null) {
                backend.enviarExamen(remotoId, HcPediatriaBackend.aCampos(examenSucio.toModel()))
                hq.limpiarExamenFisico(consultaId)
            }

            // Spec 011 (RF-46, D18): con el servidor actualizado o sin conocer la versión, el cierre espera a los antecedentes de esta
            // consulta; con el viejo sale igual y lo pendiente queda con aviso.
            // Solo lo de ESTA consulta: su ítem, su ficha y las internaciones de su ítem (no las de otras consultas del paciente).
            val pendientesDeAntecedentes = conFichas != null && (antecedentesConContenido(consultaId) ||
                hayInternacionesDeLaConsulta(consultaId, internacionesPendientes(fila.pacienteId, fila.especialidad), fichasPorId(fila.pacienteId, fila.especialidad)))
            val decision = conFichas?.let { decisionDeEnvio(version ?: it.versionDelServidor(), pendientesDeAntecedentes) }
            if (conFichas != null) anotarAviso(consultaId, decision?.aviso, noGuardados)
            val esperaPorAntecedentes = fila.estado == EstadoConsulta.CERRADA && decision != null && !decision.cierreSale
            if (hq.consultasDirty().lista { it.id }.contains(consultaId) && !esperaPorAntecedentes) {
                backend.enviarEstado(fila, remotoId)
                hq.limpiarConsulta(consultaId)
            }
            log.i { "consulta $consultaId enviada a ${fila.especialidad}" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Lo pendiente sigue marcado, así que no se pierde: se reintenta con una espera mayor.
            if (intento < ESPERAS.size) {
                log.w { "no se pudo enviar la consulta $consultaId (${e.message}); reintento en ${ESPERAS[intento] / 1000}s" }
                scope.launch {
                    delay(ESPERAS[intento])
                    drenar(consultaId, intento + 1)
                }
            } else {
                log.e { "la consulta $consultaId sigue sin poder enviarse: ${e.message}" }
            }
        } finally {
            enUso?.desmarcar(fila.pacienteId)
            candado.withLock { jobs.remove(consultaId) }
            recontar()
        }
    }

    /**
     * Spec 011: manda el ítem de personales y la ficha propia de familiares de esta consulta (solo lo tocado) y, con la confirmación,
     * limpia `tocados` y `dirty` juntos de lo que la web guardó: el número y el id definitivos, la ficha que no es la vigente
     * (RF-13: pasa a mostrarse como la de la web, con el aviso). Devuelve lo que la web no guardó, que sigue pendiente (RF-42).
     */
    private suspend fun enviarFichas(backend: EnvioDeFichasAntecedentes, consultaId: Id, remotoId: String): List<String> {
        val (item, propia) = fichasPendientes(consultaId)
        val cuerpo = cuerpoAEnviar(item, propia) ?: return emptyList()
        val r = backend.enviarAntecedentes(remotoId, cuerpo)
        val ahora = ahoraMillis()
        cuerpo.personales?.let { parte ->
            val actual = item?.let { fq.fichaPorId(it.id).uno { f -> f.toModel() } } ?: return@let
            val confirmada = if (r.personalesId != null) actual.copy(remotoId = r.personalesId, numero = r.numero ?: actual.numero, provisorio = false) else actual
            guardarConfirmada(confirmada, tocadosDespuesDeConfirmar(actual, FichaAntecedente.PERSONALES, parte, r.noGuardados), ahora)
        }
        cuerpo.familiares?.let { parte ->
            val actual = propia?.let { fq.fichaPorId(it.id).uno { f -> f.toModel() } } ?: return@let
            val confirmada = actual.copy(
                remotoId = r.familiaresId ?: actual.remotoId,
                origen = if (r.familiaresVigente == false) FichaAntecedente.ORIGEN_WEB else actual.origen,
            )
            guardarConfirmada(confirmada, tocadosDespuesDeConfirmar(actual, FichaAntecedente.FAMILIARES, parte, r.noGuardados), ahora)
        }
        return r.noGuardados
    }

    private suspend fun guardarConfirmada(ficha: FichaAntecedente, tocados: Set<String>, ahora: Long) {
        fq.upsertFichaAntecedente(ficha.copy(tocados = tocados).toRow(ahora, dirty = tocados.isNotEmpty()))
    }

    /** El ítem de personales y la ficha propia de familiares de esta consulta con cambios sin enviar. */
    private suspend fun fichasPendientes(consultaId: Id): Pair<FichaAntecedente?, FichaAntecedente?> {
        val sucias = fq.fichasDirty().lista { it.toModel() }.filter { it.consultaId == consultaId }
        return sucias.firstOrNull { it.categoria == FichaAntecedente.PERSONALES } to
            sucias.firstOrNull { it.categoria == FichaAntecedente.FAMILIARES && it.rol == FichaAntecedente.ROL_PROPIA }
    }

    /** Si esta consulta tiene antecedentes con algo para mandar (el ítem vacío nunca enviado no cuenta, RF-33). */
    private suspend fun antecedentesConContenido(consultaId: Id): Boolean {
        val (item, propia) = fichasPendientes(consultaId)
        return cuerpoAEnviar(item, propia) != null
    }

    private suspend fun fichasPorId(pacienteId: Id, especialidad: String): Map<Id, FichaAntecedente> =
        fq.fichasDePaciente(pacienteId, especialidad).lista { it.toModel() }.associateBy { it.id }

    private suspend fun internacionesPendientes(pacienteId: Id, especialidad: String) =
        hq.registrosDirty().lista { it.toModel() }.filter { it.pacienteId == pacienteId && it.especialidad == especialidad && it.tipo == TIPO_INTERNACION }

    private fun anotarAviso(consultaId: Id, avisoDeVersion: String?, noGuardados: List<String>) {
        val texto = avisoDeVersion ?: noGuardados.takeIf { it.isNotEmpty() }?.let { lista ->
            val nombres = lista.joinToString(", ") { clave ->
                val categoria = clave.substringBefore(".")
                if (categoria == TIPO_INTERNACION) "una internación" else etiquetaDeCampo(categoria, claveDeNoGuardado(clave))
            }
            "Algunos antecedentes no se guardaron en la web ($nombres): quedan pendientes en este dispositivo."
        }
        _avisosDeAntecedentes.value = if (texto == null) _avisosDeAntecedentes.value - consultaId else _avisosDeAntecedentes.value + (consultaId to texto)
    }

    private suspend fun recontar() {
        val ids = mutableSetOf<Id>()
        ids += hq.consultasDirty().lista { it.id }
        ids += hq.seccionValoresDirty().lista { it.consulta_id }
        ids += hq.examenesFisicosDirty().lista { it.consulta_id }
        ids += hq.archivosDirty().lista { it.consulta_id }.filterNotNull()
        ids += consultasDeAntecedentesPendientes()
        // Lo de una HC que envía por su cuenta lo cuenta su propio motor (spec 005, RF-5, RF-31); lo de solo lectura sí se cuenta (Q16-A).
        _pendientes.value = ids.count { !esDeEnvioPropio(it) }
    }

    /**
     * Consultas por las que hay que mandar antecedentes o filas de las listas. Unos y otras son del
     * paciente, no de la consulta, así que se los manda con aquella en la que se los cargó; si no
     * quedó anotada, con la última del paciente en esa especialidad, que es lo que la web muestra.
     */
    private suspend fun consultasDeAntecedentesPendientes(): Set<Id> {
        val ids = mutableSetOf<Id>()
        val fichasDe = mutableMapOf<Pair<Id, String>, Map<Id, FichaAntecedente>>()
        val pendientes = hq.antecedentesDirty().lista { Triple(it.paciente_id, it.especialidad, it.consulta_id) }
            .filter { it.first.isNotBlank() } +
            // Spec 011: una internación de pediatría se manda con la consulta de su ítem, no con la que se haya anotado.
            hq.registrosDirty().lista { it.toModel() }.map { r ->
                val consulta = if (r.tipo != TIPO_INTERNACION || backends[r.especialidad] !is EnvioDeFichasAntecedentes) r.consultaId
                else consultaDeLaInternacion(r, fichasDe.getOrPut(r.pacienteId to r.especialidad) { fichasPorId(r.pacienteId, r.especialidad) })
                Triple(r.pacienteId, r.especialidad, consulta)
            } +
            // Spec 011: las fichas de antecedentes con algo para mandar (el ítem vacío nunca enviado no cuenta).
            fq.fichasDirty().lista { it.toModel() }
                .filter { f -> cuerpoAEnviar(f.takeIf { it.categoria == FichaAntecedente.PERSONALES }, f.takeIf { it.categoria == FichaAntecedente.FAMILIARES }) != null }
                .map { Triple(it.pacienteId, it.especialidad, it.consultaId) }
        for ((pacienteId, especialidad, consultaId) in pendientes) {
            // Lo de un backend de solo lectura no se resuelve a una consulta: igual que sin backend, ni se envía ni se cuenta.
            // (y lo de uno de envío propio, que tampoco se cuenta acá).
            val backend = backends[especialidad]
            if (backend == null || noLoAtiendeEsteMotor(backend)) continue
            val consulta = consultaId?.let { hq.consultaPorId(it).uno { c -> c.id } }
                ?: hq.consultasDePaciente(pacienteId, especialidad).lista { it.id }.firstOrNull()
            if (consulta != null) ids += consulta
        }
        return ids
    }

    companion object {
        /** Espera desde el último cambio hasta el envío. Suficiente para no cortar mientras se escribe. */
        const val ESPERA_MS = 4_000L

        /** Esperas de los reintentos cuando el envío falla. */
        val ESPERAS = listOf(15_000L, 60_000L, 300_000L)

        private const val TIPO_INTERNACION = "internacion"
    }
}
