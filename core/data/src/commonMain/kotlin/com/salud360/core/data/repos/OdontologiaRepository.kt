package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.files.mimeDe
import com.salud360.core.data.flujoLista
import com.salud360.core.data.flujoUno
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.odontologia.LECTURA_ACTIVA
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.data.odontologia.aCampos
import com.salud360.core.data.odontologia.conSaldos
import com.salud360.core.data.odontologia.esDeLaWebOdontologia
import com.salud360.core.data.odontologia.visibleEnLectura
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_DEBE_CENTAVOS
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_FICHA
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_HABER_CENTAVOS
import com.salud360.core.data.odontologia.odontogramaDesdeCampos
import com.salud360.core.data.odontologia.ordenarPlan
import com.salud360.core.data.odontologia.planSinCambios
import com.salud360.core.data.odontologia.recortarDescripcion
import com.salud360.core.data.odontologia.recortarTitulo
import com.salud360.core.data.odontologia.trabajoSinCambios
import com.salud360.core.data.odontologia.validarRadiografia
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.newId
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** La alerta médica del paciente (RF-10 a RF-13). [alerta] `null` = el médico todavía no eligió SI ni NO. */
data class AlertaMedica(val alerta: Boolean? = null, val descripcion: String = "")

/**
 * Una radiografía del paciente (RF-24): el registro (título, descripción, alta en ms) y su imagen en el dispositivo. Spec 102: las
 * de la web pueden ser ZIP o RAR ([esImagen] `false`, RF-46) y traen la [fechaHora] de carga en hora de Argentina (RF-45); las
 * del dispositivo son siempre imágenes y su fecha sale de [alta].
 */
data class Radiografia(
    val id: Id,
    val titulo: String,
    val descripcion: String,
    val alta: Long,
    val archivo: Archivo,
    val esImagen: Boolean = true,
    val fechaHora: LocalDateTime? = null,
)

/** El archivo de una radiografía para mostrarlo o abrirlo (spec 102, RF-45 a RF-47b). */
sealed interface ArchivoTraido {
    /** Los bytes; [guardado] `false` si no se pudo guardar en el dispositivo (sin espacio, RF-47b): se ve esa vez y se vuelve a pedir. */
    class Listo(val bytes: ByteArray, val guardado: Boolean) : ArchivoTraido

    /** RF-47: no se pudo traer de la web («No se pudo traer el archivo», con «Reintentar»). */
    data object NoSePudo : ArchivoTraido

    /** Una del dispositivo cuyo archivo no está: como en la 101, sin aviso. */
    data object NoEsta : ArchivoTraido
}

/**
 * Lo de odontología del paciente (spec 101), solo en el dispositivo: filas de `registro_clinico` (y, para las radiografías,
 * `archivo`) de la especialidad `odontologia`, **siempre con `dirty = 0`** (D2, RNF-2). No usa `paciente_extra` (lo empuja
 * `SyncEngine`, D1) ni llama a `HcApiSync`, `SyncEngine` ni a ningún backend: odontología no tiene API en esta entrega.
 * Todo es por paciente: se lee igual desde cualquier consulta y médico (RF-6), y cada guardado reescribe la fila entera
 * (gana lo último).
 */
class OdontologiaRepository(
    private val db: Salud360Db,
    private val archivos: ArchivoStore,
    /**
     * Spec 102 (RF-50 a RF-53): true si la HC se lee de la web (hay backend de odontología). Mientras rija la lectura
     * ([LECTURA_ACTIVA]) se leen **solo** las filas traídas de la web (`odw-…`) de la ficha vinculada del paciente; lo cargado
     * con la 101 queda en la base, sin cambios y oculto. En false (sin URL de odontología) todo es como en la 101.
     */
    private val lecturaDeLaWeb: Boolean = false,
    /** Spec 102 (RF-45, RF-46): baja de la web el archivo de una radiografía traída (el backend de odontología); null sin backend. */
    private val bajarDeLaWeb: (suspend (Archivo) -> ByteArray?)? = null,
) {
    private val q get() = db.historiaClinicaQueries
    private val pq get() = db.pacientesQueries
    private val soloDeLaWeb get() = lecturaDeLaWeb && LECTURA_ACTIVA

    // ---------- Alerta médica (una fila por paciente) ----------

    suspend fun alerta(pacienteId: Id): AlertaMedica = alertaDe(unaFila(pacienteId, ::idAlerta, IdsOdontologiaWeb::alerta))

    fun observarAlerta(pacienteId: Id): Flow<AlertaMedica> = observarUnaFila(pacienteId, ::idAlerta, IdsOdontologiaWeb::alerta).map(::alertaDe)

    /** RF-6: la consulta de referencia pasa a ser [consultaId], la última que guardó. RF-13: sin elegir se guarda vacío, no «no». */
    suspend fun guardarAlerta(pacienteId: Id, consultaId: Id, alerta: AlertaMedica) {
        noEnLectura()
        val campos = mapOf(
            CAMPO_ALERTA to when (alerta.alerta) {
                true -> SI
                false -> NO
                null -> ""
            },
            CAMPO_DESCRIPCION to alerta.descripcion,
        )
        guardar(RegistroClinico(idAlerta(pacienteId), pacienteId, consultaId, ESPECIALIDAD, TIPO_ALERTA, campos = campos))
    }

    private fun alertaDe(registro: RegistroClinico?): AlertaMedica {
        val campos = registro?.takeIf { it.activo }?.campos ?: return AlertaMedica()
        val alerta = when (campos[CAMPO_ALERTA]) {
            SI -> true
            NO -> false
            else -> null
        }
        return AlertaMedica(alerta, campos[CAMPO_DESCRIPCION].orEmpty())
    }

    // ---------- Odontograma (una fila por paciente) ----------

    suspend fun odontograma(pacienteId: Id): OdontogramaPaciente =
        odontogramaDe(unaFila(pacienteId, ::idOdontograma, IdsOdontologiaWeb::odontograma))

    fun observarOdontograma(pacienteId: Id): Flow<OdontogramaPaciente> =
        observarUnaFila(pacienteId, ::idOdontograma, IdsOdontologiaWeb::odontograma).map(::odontogramaDe)

    /** RF-38: uno solo por paciente. RF-6: la consulta de referencia es la primera que lo guardó y no cambia después. */
    suspend fun guardarOdontograma(pacienteId: Id, consultaId: Id, odontograma: OdontogramaPaciente) {
        noEnLectura()
        val id = idOdontograma(pacienteId)
        val primera = q.registroPorId(id).uno { it.toModel() }?.consultaId ?: consultaId
        guardar(RegistroClinico(id, pacienteId, primera, ESPECIALIDAD, TIPO_ODONTOGRAMA, campos = odontograma.aCampos()))
    }

    private fun odontogramaDe(registro: RegistroClinico?): OdontogramaPaciente =
        registro?.takeIf { it.activo }?.let { odontogramaDesdeCampos(it.campos) } ?: OdontogramaPaciente()

    // ---------- Plan de tratamiento (una fila por trabajo) ----------

    suspend fun plan(pacienteId: Id): List<TrabajoPlan> = ordenarPlan(registros(pacienteId, TIPO_PLAN).mapNotNull(::trabajoPlanDe))

    fun observarPlan(pacienteId: Id): Flow<List<TrabajoPlan>> =
        observarRegistros(pacienteId, TIPO_PLAN).map { filas -> ordenarPlan(filas.mapNotNull(::trabajoPlanDe)) }

    /** RF-52: sin completar, con la consulta desde la que se agrega. [alta] es el orden de carga (RF-53). */
    suspend fun agregarTrabajoPlan(pacienteId: Id, consultaId: Id, fecha: LocalDate, texto: String, alta: Long = ahoraMillis()): TrabajoPlan {
        noEnLectura()
        val campos = mapOf(CAMPO_TRABAJO to texto, CAMPO_COMPLETADO to "0", CAMPO_ALTA to alta.toString())
        return trabajoPlanDe(guardar(RegistroClinico(newId(), pacienteId, consultaId, ESPECIALIDAD, TIPO_PLAN, fecha, campos)))!!
    }

    /** RF-54: la nueva fecha; la consulta de referencia no cambia. `false` si la fila no existe. */
    suspend fun cambiarFechaPlan(id: Id, fecha: LocalDate): Boolean = cambiar(id, TIPO_PLAN) { it.copy(fecha = fecha) }

    /** RF-55. `false` si la fila no existe. */
    suspend fun marcarCompletado(id: Id, completado: Boolean): Boolean =
        cambiar(id, TIPO_PLAN) { it.copy(campos = it.campos + (CAMPO_COMPLETADO to if (completado) "1" else "0")) }

    /** RF-57: baja lógica. `false` si la fila no existe. */
    suspend fun eliminarTrabajoPlan(id: Id): Boolean = cambiar(id, TIPO_PLAN) { it.copy(activo = false) }

    /**
     * RF-56c, RF-76, RF-77, RF-78 (D13): relee la fila y cambia solo el texto; la fecha y el completado quedan los de la base
     * (aunque los haya cambiado otra pestaña), igual que la consulta de referencia y el orden de carga. Si la fila ya no existe
     * no la recrea; si el texto es el mismo no escribe. Una falla de escritura llega como excepción y la fila queda igual.
     */
    suspend fun editarTextoPlan(id: Id, texto: String): ResultadoEdicion {
        noEnLectura()
        val fila = filaActiva(id, TIPO_PLAN) ?: return ResultadoEdicion.YA_NO_EXISTE
        val actual = trabajoPlanDe(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        if (planSinCambios(actual, texto)) return ResultadoEdicion.SIN_CAMBIOS
        guardar(fila.copy(campos = fila.campos + (CAMPO_TRABAJO to texto)))
        return ResultadoEdicion.ACTUALIZADO
    }

    private fun trabajoPlanDe(r: RegistroClinico): TrabajoPlan? {
        val fecha = r.fecha ?: return null
        return TrabajoPlan(r.id, fecha, r.campos[CAMPO_TRABAJO].orEmpty(), r.campos[CAMPO_COMPLETADO] == "1", r.alta())
    }

    // ---------- Trabajo realizado (una fila por trabajo; el saldo se calcula al leer, RF-64) ----------

    suspend fun trabajosRealizados(pacienteId: Id): List<TrabajoConSaldo> =
        conSaldos(registros(pacienteId, TIPO_TRABAJO).mapNotNull(::trabajoRealizadoDe))

    fun observarTrabajosRealizados(pacienteId: Id): Flow<List<TrabajoConSaldo>> =
        observarRegistros(pacienteId, TIPO_TRABAJO).map { filas -> conSaldos(filas.mapNotNull(::trabajoRealizadoDe)) }

    /** RF-63: también con debe y haber en 0. [alta] es el orden de carga (RF-64). */
    suspend fun agregarTrabajoRealizado(
        pacienteId: Id, consultaId: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long, alta: Long = ahoraMillis(),
    ): TrabajoRealizado {
        noEnLectura()
        val campos = mapOf(CAMPO_TRABAJO to texto, CAMPO_DEBE to debe.toString(), CAMPO_HABER to haber.toString(), CAMPO_ALTA to alta.toString())
        return trabajoRealizadoDe(guardar(RegistroClinico(newId(), pacienteId, consultaId, ESPECIALIDAD, TIPO_TRABAJO, fecha, campos)))!!
    }

    /** RF-68: baja lógica; los saldos se recalculan al leer. `false` si la fila no existe. */
    suspend fun eliminarTrabajoRealizado(id: Id): Boolean = cambiar(id, TIPO_TRABAJO) { it.copy(activo = false) }

    /**
     * RF-69e, RF-76, RF-77, RF-78 (D13, D14): relee la fila y cambia fecha, texto, debe y haber; la consulta de referencia y el
     * orden de carga no cambian (la fila se ubica por la fecha nueva al leer y los saldos se recalculan). Si la fila ya no
     * existe no la recrea; sin cambios (montos como números) no escribe. Una falla de escritura llega como excepción.
     */
    suspend fun editarTrabajoRealizado(id: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long): ResultadoEdicion {
        noEnLectura()
        val fila = filaActiva(id, TIPO_TRABAJO) ?: return ResultadoEdicion.YA_NO_EXISTE
        val actual = trabajoRealizadoDe(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        if (trabajoSinCambios(actual, fecha, texto, debe.toString(), haber.toString())) return ResultadoEdicion.SIN_CAMBIOS
        val campos = fila.campos + mapOf(CAMPO_TRABAJO to texto, CAMPO_DEBE to debe.toString(), CAMPO_HABER to haber.toString())
        guardar(fila.copy(fecha = fecha, campos = campos))
        return ResultadoEdicion.ACTUALIZADO
    }

    /**
     * Las filas del dispositivo llevan montos enteros (101); las de la web, **centavos** exactos (`debe_c`, `haber_c`, RF-44): se
     * leen tal cual y la pantalla los formatea con dos decimales (RF-44b). Con la lectura solo hay filas de la web, así que el
     * saldo nunca mezcla las dos unidades.
     */
    private fun trabajoRealizadoDe(r: RegistroClinico): TrabajoRealizado? {
        val fecha = r.fecha ?: return null
        val web = esDeLaWebOdontologia(r.id)
        val debe = r.campos[if (web) CAMPO_DEBE_CENTAVOS else CAMPO_DEBE]?.toLongOrNull() ?: 0L
        val haber = r.campos[if (web) CAMPO_HABER_CENTAVOS else CAMPO_HABER]?.toLongOrNull() ?: 0L
        return TrabajoRealizado(r.id, fecha, r.campos[CAMPO_TRABAJO].orEmpty(), debe, haber, r.alta())
    }

    // ---------- Radiografías (un registro + su archivo) ----------

    /** RF-24: de la más reciente a la más antigua. */
    suspend fun radiografias(pacienteId: Id): List<Radiografia> = radiografiasDe(registros(pacienteId, TIPO_RADIOGRAFIA))

    fun observarRadiografias(pacienteId: Id): Flow<List<Radiografia>> =
        observarRegistros(pacienteId, TIPO_RADIOGRAFIA).map { radiografiasDe(it) }

    /**
     * RF-23 y RF-23b: guarda la imagen en el dispositivo y, recién entonces, el registro y el archivo enlazado, con la consulta
     * desde la que se agrega y [fecha] (hoy). Si la imagen no es válida (RF-22) o el dispositivo no la puede guardar, no escribe
     * nada y devuelve el error.
     */
    suspend fun agregarRadiografia(
        pacienteId: Id, consultaId: Id, titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate,
        alta: Long = ahoraMillis(),
    ): Result<Radiografia> {
        if (soloDeLaWeb) return Result.failure(IllegalStateException(TextosOdontologia.NO_SE_CARGA_EN_LA_APP))
        validarRadiografia(nombre, bytes)?.let { return Result.failure(IllegalArgumentException(it)) }
        val registro = RegistroClinico(
            newId(), pacienteId, consultaId, ESPECIALIDAD, TIPO_RADIOGRAFIA, fecha,
            mapOf(CAMPO_TITULO to recortarTitulo(titulo), CAMPO_DESCRIPCION to recortarDescripcion(descripcion), CAMPO_ALTA to alta.toString()),
        )
        val archivoId = newId()
        val ruta = try {
            archivos.guardar(archivoId, nombre, bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val archivo = Archivo(
            archivoId, pacienteId, consultaId, registro.id, SECCION_RADIOGRAFIAS, nombre, mimeDe(nombre), bytes.size.toLong(), rutaLocal = ruta,
        )
        try {
            db.transaction {
                q.upsertRegistro(registro.toRow(ahoraMillis(), dirty = false))
                q.upsertArchivo(archivo.toRow(ahoraMillis(), dirty = false))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { archivos.borrar(ruta) }
            return Result.failure(e)
        }
        return Result.success(Radiografia(registro.id, registro.campos[CAMPO_TITULO].orEmpty(), registro.campos[CAMPO_DESCRIPCION].orEmpty(), alta, archivo))
    }

    /** RF-27: baja lógica del registro y del archivo; después se borra la imagen del dispositivo. `false` si no existe. */
    suspend fun eliminarRadiografia(id: Id): Boolean {
        noEnLectura()
        val registro = q.registroPorId(id).uno { it.toModel() }?.takeIf { it.tipo == TIPO_RADIOGRAFIA && it.activo } ?: return false
        val adjuntos = q.archivosDeRegistro(id).lista { it.toModel() }
        db.transaction {
            q.upsertRegistro(registro.copy(activo = false).toRow(ahoraMillis(), dirty = false))
            adjuntos.forEach { q.upsertArchivo(it.copy(activo = false).toRow(ahoraMillis(), dirty = false)) }
        }
        adjuntos.mapNotNull { it.rutaLocal }.forEach { runCatching { archivos.borrar(it) } }
        return true
    }

    private suspend fun radiografiasDe(registros: List<RegistroClinico>): List<Radiografia> = registros.mapNotNull { r ->
        val archivo = q.archivosDeRegistro(r.id).lista { it.toModel() }.firstOrNull() ?: return@mapNotNull null
        val web = esDeLaWebOdontologia(r.id)
        Radiografia(
            r.id, r.campos[CAMPO_TITULO].orEmpty(), r.campos[CAMPO_DESCRIPCION].orEmpty(), r.alta(), archivo,
            esImagen = !web || r.campos[OdontologiaBackend.CAMPO_ES_IMAGEN] == "1",
            fechaHora = if (web) r.campos[OdontologiaBackend.CAMPO_CREADA]?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } else null,
        )
    }.sortedByDescending { it.alta }

    /**
     * RF-45 a RF-47b: el archivo de [radiografia]. Si ya está en el dispositivo, de ahí. Si es de la web y no está, se baja
     * (`radiografias/{id}/archivo`) y se guarda con [ArchivoStore], anotando la ruta en su fila (`dirty = 0`): la próxima vez no
     * se pide. Si no se puede guardar, igual se devuelve (esa vez) con `guardado = false`. Esto no es una carga del médico:
     * escribe solo la copia del archivo traído, también con la lectura de la web.
     */
    suspend fun archivoDeRadiografia(radiografia: Radiografia): ArchivoTraido {
        val a = radiografia.archivo
        a.rutaLocal?.let { ruta ->
            val locales = runCatching { archivos.leer(ruta) }.getOrNull()
            if (locales != null) return ArchivoTraido.Listo(locales, guardado = true)
        }
        if (!esDeLaWebOdontologia(a.id)) return ArchivoTraido.NoEsta
        val bajar = bajarDeLaWeb ?: return ArchivoTraido.NoSePudo
        val bytes = try {
            bajar(a)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return ArchivoTraido.NoSePudo
        val guardado = try {
            val ruta = archivos.guardar(a.id, a.nombre, bytes)
            val actual = q.archivoPorId(a.id).uno { it.toModel() } ?: a
            q.upsertArchivo(actual.copy(rutaLocal = ruta, tamanioBytes = bytes.size.toLong()).toRow(ahoraMillis(), dirty = false))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        return ArchivoTraido.Listo(bytes, guardado)
    }

    // ---------- Común ----------

    private suspend fun registros(pacienteId: Id, tipo: String): List<RegistroClinico> {
        val filas = q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).lista { it.toModel() }
        return if (soloDeLaWeb) deLaFicha(filas, fichaWeb(pacienteId)) else filas
    }

    private fun observarRegistros(pacienteId: Id, tipo: String): Flow<List<RegistroClinico>> {
        val filas = q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).flujoLista { it.toModel() }
        if (!soloDeLaWeb) return filas
        return combine(filas, observarFichaWeb(pacienteId)) { f, ficha -> deLaFicha(f, ficha) }
    }

    // ---------- Lectura de la web (spec 102) ----------

    /** RF-50: mientras rige la lectura de la web, nada se carga en la app; cualquier escritura falla sin tocar la base. */
    private fun noEnLectura() {
        check(!soloDeLaWeb) { TextosOdontologia.NO_SE_CARGA_EN_LA_APP }
    }

    /** RF-58: lo traído que dejó de venir, para las marcas «Ya no figura en la web». Sin la lectura, ninguna. */
    suspend fun ausencias(pacienteId: Id): AusenciasOdontologia =
        if (!soloDeLaWeb) AusenciasOdontologia()
        else ausenciasDe(pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() })

    fun observarAusencias(pacienteId: Id): Flow<AusenciasOdontologia> =
        if (!soloDeLaWeb) flowOf(AusenciasOdontologia())
        else pq.extrasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }.map(::ausenciasDe).distinctUntilChanged()

    private fun ausenciasDe(extras: List<PacienteExtra>): AusenciasOdontologia {
        val ficha = extras.fichaDe()?.toLongOrNull()
        val marcadas = extras.filter { it.clave.startsWith(OdontologiaBackend.PREFIJO_MARCA) }
            .map { it.clave.removePrefix(OdontologiaBackend.PREFIJO_MARCA) }.toSet()
        return AusenciasOdontologia(
            alerta = ficha != null && IdsOdontologiaWeb.alerta(ficha) in marcadas,
            odontograma = ficha != null && IdsOdontologiaWeb.odontograma(ficha) in marcadas,
            ids = marcadas,
        )
    }

    /** RF-52, RF-29c: solo las filas traídas de la web de la ficha vinculada; sin vínculo, ninguna. */
    private fun deLaFicha(filas: List<RegistroClinico>, ficha: String?): List<RegistroClinico> =
        if (ficha == null) emptyList() else filas.filter { visibleEnLectura(it.id) && it.campos[CAMPO_FICHA] == ficha }

    /** La ficha de odontología de la web con la que está vinculado el paciente (`paciente_extra`), o null. */
    private suspend fun fichaWeb(pacienteId: Id): String? =
        pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }.fichaDe()

    private fun observarFichaWeb(pacienteId: Id): Flow<String?> =
        pq.extrasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }.map { it.fichaDe() }.distinctUntilChanged()

    private fun List<PacienteExtra>.fichaDe(): String? =
        firstOrNull { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }?.valor?.takeIf { it.isNotBlank() }

    /** La alerta o el odontograma (una fila por paciente): el del dispositivo, o con la lectura el de la ficha vinculada. */
    private suspend fun unaFila(pacienteId: Id, delDispositivo: (Id) -> Id, deLaWeb: (Long) -> Id): RegistroClinico? {
        if (!soloDeLaWeb) return q.registroPorId(delDispositivo(pacienteId)).uno { it.toModel() }
        val ficha = fichaWeb(pacienteId)?.toLongOrNull() ?: return null
        return q.registroPorId(deLaWeb(ficha)).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observarUnaFila(pacienteId: Id, delDispositivo: (Id) -> Id, deLaWeb: (Long) -> Id): Flow<RegistroClinico?> {
        if (!soloDeLaWeb) return q.registroPorId(delDispositivo(pacienteId)).flujoUno { it.toModel() }
        return observarFichaWeb(pacienteId).flatMapLatest { ficha ->
            val n = ficha?.toLongOrNull() ?: return@flatMapLatest flowOf(null)
            q.registroPorId(deLaWeb(n)).flujoUno { it.toModel() }.map { r -> r?.takeIf { it.pacienteId == pacienteId } }
        }
    }

    /** Reescribe la fila activa [id] de [tipo] con [cambio]. `false` si no existe (o ya está dada de baja). */
    private suspend fun cambiar(id: Id, tipo: String, cambio: (RegistroClinico) -> RegistroClinico): Boolean {
        noEnLectura()
        val actual = filaActiva(id, tipo) ?: return false
        guardar(cambio(actual))
        return true
    }

    /** La fila [id] de odontología y de [tipo], si existe y no está dada de baja. */
    private suspend fun filaActiva(id: Id, tipo: String): RegistroClinico? =
        q.registroPorId(id).uno { it.toModel() }?.takeIf { it.tipo == tipo && it.activo && it.especialidad == ESPECIALIDAD }

    private fun RegistroClinico.alta(): Long = campos[CAMPO_ALTA]?.toLongOrNull() ?: 0L

    /** Toda escritura de registros de odontología pasa por acá: nunca `dirty` (D2). */
    private suspend fun guardar(registro: RegistroClinico): RegistroClinico {
        q.upsertRegistro(registro.toRow(ahoraMillis(), dirty = false))
        return registro
    }

    companion object {
        const val ESPECIALIDAD = "odontologia"
        const val TIPO_ALERTA = "odo_alerta"
        const val TIPO_ODONTOGRAMA = "odo_odontograma"
        const val TIPO_PLAN = "odo_plan"
        const val TIPO_TRABAJO = "odo_trabajo"
        const val TIPO_RADIOGRAFIA = "odo_radiografia"
        const val SECCION_RADIOGRAFIAS = "odo_radiografias"

        internal const val CAMPO_ALERTA = "alerta"
        internal const val CAMPO_DESCRIPCION = "descripcion"
        internal const val CAMPO_TRABAJO = "trabajo"
        internal const val CAMPO_COMPLETADO = "completado"
        internal const val CAMPO_DEBE = "debe"
        internal const val CAMPO_HABER = "haber"
        internal const val CAMPO_TITULO = "titulo"
        internal const val CAMPO_ALTA = "alta"
        private const val SI = "si"
        private const val NO = "no"

        /** Ids estables: una sola fila por paciente (D1). */
        fun idAlerta(pacienteId: Id): Id = "$TIPO_ALERTA:$pacienteId"
        fun idOdontograma(pacienteId: Id): Id = "$TIPO_ODONTOGRAMA:$pacienteId"
    }
}
