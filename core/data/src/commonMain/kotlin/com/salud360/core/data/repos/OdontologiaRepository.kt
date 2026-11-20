package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.files.mimeDe
import com.salud360.core.data.flujoLista
import com.salud360.core.data.flujoUno
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.data.odontologia.aCampos
import com.salud360.core.data.odontologia.conSaldos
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** La alerta médica del paciente (RF-10 a RF-13). [alerta] `null` = el médico todavía no eligió SI ni NO. */
data class AlertaMedica(val alerta: Boolean? = null, val descripcion: String = "")

/** Una radiografía del paciente (RF-24): el registro (título, descripción, alta en ms) y su imagen en el dispositivo. */
data class Radiografia(val id: Id, val titulo: String, val descripcion: String, val alta: Long, val archivo: Archivo)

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
) {
    private val q get() = db.historiaClinicaQueries

    // ---------- Alerta médica (una fila por paciente) ----------

    suspend fun alerta(pacienteId: Id): AlertaMedica = alertaDe(q.registroPorId(idAlerta(pacienteId)).uno { it.toModel() })

    fun observarAlerta(pacienteId: Id): Flow<AlertaMedica> =
        q.registroPorId(idAlerta(pacienteId)).flujoUno { it.toModel() }.map(::alertaDe)

    /** RF-6: la consulta de referencia pasa a ser [consultaId], la última que guardó. RF-13: sin elegir se guarda vacío, no «no». */
    suspend fun guardarAlerta(pacienteId: Id, consultaId: Id, alerta: AlertaMedica) {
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
        odontogramaDe(q.registroPorId(idOdontograma(pacienteId)).uno { it.toModel() })

    fun observarOdontograma(pacienteId: Id): Flow<OdontogramaPaciente> =
        q.registroPorId(idOdontograma(pacienteId)).flujoUno { it.toModel() }.map(::odontogramaDe)

    /** RF-38: uno solo por paciente. RF-6: la consulta de referencia es la primera que lo guardó y no cambia después. */
    suspend fun guardarOdontograma(pacienteId: Id, consultaId: Id, odontograma: OdontogramaPaciente) {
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
        val fila = filaActiva(id, TIPO_TRABAJO) ?: return ResultadoEdicion.YA_NO_EXISTE
        val actual = trabajoRealizadoDe(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        if (trabajoSinCambios(actual, fecha, texto, debe.toString(), haber.toString())) return ResultadoEdicion.SIN_CAMBIOS
        val campos = fila.campos + mapOf(CAMPO_TRABAJO to texto, CAMPO_DEBE to debe.toString(), CAMPO_HABER to haber.toString())
        guardar(fila.copy(fecha = fecha, campos = campos))
        return ResultadoEdicion.ACTUALIZADO
    }

    private fun trabajoRealizadoDe(r: RegistroClinico): TrabajoRealizado? {
        val fecha = r.fecha ?: return null
        val debe = r.campos[CAMPO_DEBE]?.toLongOrNull() ?: 0L
        val haber = r.campos[CAMPO_HABER]?.toLongOrNull() ?: 0L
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
        Radiografia(r.id, r.campos[CAMPO_TITULO].orEmpty(), r.campos[CAMPO_DESCRIPCION].orEmpty(), r.alta(), archivo)
    }.sortedByDescending { it.alta }

    // ---------- Común ----------

    private suspend fun registros(pacienteId: Id, tipo: String): List<RegistroClinico> =
        q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).lista { it.toModel() }

    private fun observarRegistros(pacienteId: Id, tipo: String): Flow<List<RegistroClinico>> =
        q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).flujoLista { it.toModel() }

    /** Reescribe la fila activa [id] de [tipo] con [cambio]. `false` si no existe (o ya está dada de baja). */
    private suspend fun cambiar(id: Id, tipo: String, cambio: (RegistroClinico) -> RegistroClinico): Boolean {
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

        private const val CAMPO_ALERTA = "alerta"
        private const val CAMPO_DESCRIPCION = "descripcion"
        private const val CAMPO_TRABAJO = "trabajo"
        private const val CAMPO_COMPLETADO = "completado"
        private const val CAMPO_DEBE = "debe"
        private const val CAMPO_HABER = "haber"
        private const val CAMPO_TITULO = "titulo"
        private const val CAMPO_ALTA = "alta"
        private const val SI = "si"
        private const val NO = "no"

        /** Ids estables: una sola fila por paciente (D1). */
        fun idAlerta(pacienteId: Id): Id = "$TIPO_ALERTA:$pacienteId"
        fun idOdontograma(pacienteId: Id): Id = "$TIPO_ODONTOGRAMA:$pacienteId"
    }
}
