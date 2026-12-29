package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.hayCambiosSinEnviar
import com.salud360.core.data.odontologia.filaEsDelMedico
import com.salud360.core.data.odontologia.deTusTrabajos
import com.salud360.core.data.odontologia.FilaDelMedico
import com.salud360.core.data.odontologia.DeTusTrabajos
import com.salud360.core.data.odontologia.PREFIJO_REEMPLAZO
import com.salud360.core.data.odontologia.completarFichaAntes
import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.data.odontologia.fichaVigente
import com.salud360.core.data.odontologia.IdsFichaPendiente
import com.salud360.core.data.odontologia.DATO_FICHA
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.files.mimeDe
import com.salud360.core.data.flujoLista
import com.salud360.core.data.flujoUno
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.OrtodonciaDelPaciente
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.TIPO_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.TIPO_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.TIPO_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.llegoElBloqueDeOrtodoncia
import com.salud360.core.data.odontologia.CAMPO_ALTA_CUOTA
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_DESCRIPCION_CUOTA
import com.salud360.core.data.odontologia.CAMPO_EXTRA
import com.salud360.core.data.odontologia.CAMPO_PAGADO
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.CAMPO_VALOR_WEB
import com.salud360.core.data.odontologia.CuotaDelEnvio
import com.salud360.core.data.odontologia.CuotaEnPantalla
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.HistoriaParaEnviar
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.FilaAnterior
import com.salud360.core.data.odontologia.FotoDeFila
import com.salud360.core.data.odontologia.formularioDeLaFila
import com.salud360.core.data.odontologia.formularioVacio
import com.salud360.core.data.odontologia.borradorDeHistoria
import com.salud360.core.data.odontologia.camposCambiados
import com.salud360.core.data.odontologia.camposDeCuotaNueva
import com.salud360.core.data.odontologia.centavosDeEntrada
import com.salud360.core.data.odontologia.claveDelBorradorDeHistoria
import com.salud360.core.data.odontologia.cuotasGeneradas
import com.salud360.core.data.odontologia.datosDeCuota
import com.salud360.core.data.odontologia.datosDeGenerar
import com.salud360.core.data.odontologia.examenParaEnviar
import com.salud360.core.data.odontologia.formularioDeCuota
import com.salud360.core.data.odontologia.historiaParaEnviar
import com.salud360.core.data.odontologia.validarCuota
import com.salud360.core.data.odontologia.valorDelBorradorDeHistoria
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.IdsOdontologiaPropios
import com.salud360.core.data.odontologia.SECCIONES_QUE_ESCRIBEN
import com.salud360.core.data.odontologia.centavosDeLaWeb
import com.salud360.core.data.odontologia.claveDeEnvio
import com.salud360.core.data.odontologia.datosDeAlerta
import com.salud360.core.data.odontologia.esPropioOdontologia
import com.salud360.core.data.odontologia.montoParaEnviar
import com.salud360.core.data.odontologia.montoParaLaWeb
import com.salud360.core.data.odontologia.validarRadiografiaParaEnviar
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_DEBE_WEB
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_HABER_WEB
import com.salud360.core.data.repos.OdontologiaBackend.Companion.CAMPO_VERSION
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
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
 * Spec 104: cómo escribe [OdontologiaRepository] en las secciones que escriben en la web. [escribe] dice si una sección
 * escribe (la app y la web, `OdontologiaBackend.escribe`); cada cambio va a [cola] con una clave de [dispositivo] y
 * [secuencia] (también su orden), y [avisar] le dice al motor de envío que hubo un cambio del paciente (sale ~4 s después).
 */
class EscrituraDelRepositorio(
    val cola: ColaOdontologia,
    val escribe: (seccion: String) -> Boolean,
    val dispositivo: String,
    val avisar: (pacienteId: Id) -> Unit = {},
    val secuencia: () -> Long = ::ahoraMillis,
    /** Spec 008 (RF-29): el médico de la sesión, que viaja con cada envío; solo con su sesión sale. */
    val medicoDeLaSesion: () -> Id? = { null },
)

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
    /**
     * Spec 104 (RF-1, RF-2, RF-51): con la lectura de la web, las secciones que escriben vuelven a cargar y editar: lo del
     * dispositivo cambia enseguida (altas con ids `odp-`, cambios y bajas de lo de la web) y el envío queda en la cola. Las que
     * no escriben siguen en solo lectura; lo de la 101 sigue oculto. Null: como en la 102.
     */
    private val escritura: EscrituraDelRepositorio? = null,
) {
    private val q get() = db.historiaClinicaQueries
    private val pq get() = db.pacientesQueries
    private val soloDeLaWeb get() = lecturaDeLaWeb && LECTURA_ACTIVA

    // ---------- Alerta médica (una fila por paciente) ----------

    suspend fun alerta(pacienteId: Id): AlertaMedica = alertaDe(unaFila(pacienteId, ::idAlerta, IdsOdontologiaWeb::alerta, IdsFichaPendiente::alerta))

    fun observarAlerta(pacienteId: Id): Flow<AlertaMedica> = observarUnaFila(pacienteId, ::idAlerta, IdsOdontologiaWeb::alerta, IdsFichaPendiente::alerta).map(::alertaDe)

    /** RF-6: la consulta de referencia pasa a ser [consultaId], la última que guardó. RF-13: sin elegir se guarda vacío, no «no». */
    suspend fun guardarAlerta(pacienteId: Id, consultaId: Id, alerta: AlertaMedica) {
        noEnLectura(SECCION_ALERTA)
        if (escribeEnLaWeb(SECCION_ALERTA)) {
            // RF-20: «sin elegir» no se manda (ni se toca lo que hay).
            val datos = datosDeAlerta(alerta.alerta, alerta.descripcion) ?: return
            val ficha = fichaParaEscribir(pacienteId)
            val id = ficha.alerta(pacienteId)
            val actual = q.registroPorId(id).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId }
            val campos = (actual?.campos ?: mapOf(CAMPO_FICHA to ficha.campo)) +
                mapOf(CAMPO_ALERTA to datos.getValue("alerta"), CAMPO_DESCRIPCION to alerta.descripcion)
            guardar(RegistroClinico(id, pacienteId, consultaId, ESPECIALIDAD, TIPO_ALERTA, campos = campos, remotoId = actual?.remotoId.orEmpty()))
            encolar(pacienteId, AccionOdontologia.ALERTA, id, consultaId, datos + (CAMPO_VERSION to actual?.campos?.get(CAMPO_VERSION).orEmpty()))
            return
        }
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
        odontogramaDe(unaFila(pacienteId, ::idOdontograma, IdsOdontologiaWeb::odontograma, IdsFichaPendiente::odontograma))

    fun observarOdontograma(pacienteId: Id): Flow<OdontogramaPaciente> =
        observarUnaFila(pacienteId, ::idOdontograma, IdsOdontologiaWeb::odontograma, IdsFichaPendiente::odontograma).map(::odontogramaDe)

    /** RF-38: uno solo por paciente. RF-6: la consulta de referencia es la primera que lo guardó y no cambia después. */
    suspend fun guardarOdontograma(pacienteId: Id, consultaId: Id, odontograma: OdontogramaPaciente) {
        noEnLectura(SECCION_ODONTOGRAMA)
        if (escribeEnLaWeb(SECCION_ODONTOGRAMA)) {
            // RF-21: entero; la consulta de referencia es la de la creación.
            val ficha = fichaParaEscribir(pacienteId)
            val id = ficha.odontograma(pacienteId)
            val actual = q.registroPorId(id).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId }
            val version = actual?.campos?.get(CAMPO_VERSION).orEmpty()
            val campos = odontograma.aCampos() + (CAMPO_FICHA to ficha.campo) + listOfNotNull(version.takeIf { it.isNotEmpty() }?.let { CAMPO_VERSION to it })
            guardar(RegistroClinico(id, pacienteId, actual?.consultaId ?: consultaId, ESPECIALIDAD, TIPO_ODONTOGRAMA, campos = campos, remotoId = actual?.remotoId.orEmpty()))
            encolar(pacienteId, AccionOdontologia.ODONTOGRAMA, id, consultaId, odontograma.aCampos() + (CAMPO_VERSION to version))
            return
        }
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
        noEnLectura(SECCION_PLAN)
        if (escribeEnLaWeb(SECCION_PLAN)) {
            // RF-22: con la fecha de la app, sin completar; id `odp-` hasta que la web lo confirme.
            val ficha = fichaParaEscribir(pacienteId)
            val id = IdsOdontologiaPropios.plan(newId())
            val campos = mapOf(CAMPO_TRABAJO to texto, CAMPO_COMPLETADO to "0", CAMPO_ALTA to alta.toString(), CAMPO_FICHA to ficha.campo)
            val fila = guardar(RegistroClinico(id, pacienteId, consultaId, ESPECIALIDAD, TIPO_PLAN, fecha, campos))
            encolar(pacienteId, AccionOdontologia.PLAN_ALTA, id, consultaId, mapOf("trabajo_realizar" to texto, "fecha" to fecha.toString()))
            return trabajoPlanDe(fila)!!
        }
        val campos = mapOf(CAMPO_TRABAJO to texto, CAMPO_COMPLETADO to "0", CAMPO_ALTA to alta.toString())
        return trabajoPlanDe(guardar(RegistroClinico(newId(), pacienteId, consultaId, ESPECIALIDAD, TIPO_PLAN, fecha, campos)))!!
    }

    /** RF-54: la nueva fecha; la consulta de referencia no cambia. `false` si la fila no existe. */
    suspend fun cambiarFechaPlan(id: Id, fecha: LocalDate): Boolean =
        cambiar(id, TIPO_PLAN, SECCION_PLAN, AccionOdontologia.PLAN_FECHA, mapOf("fecha" to fecha.toString())) { it.copy(fecha = fecha) }

    /** RF-55. `false` si la fila no existe. */
    suspend fun marcarCompletado(id: Id, completado: Boolean): Boolean {
        val valor = if (completado) "1" else "0"
        return cambiar(id, TIPO_PLAN, SECCION_PLAN, AccionOdontologia.PLAN_COMPLETADO, mapOf("completado" to valor)) {
            it.copy(campos = it.campos + (CAMPO_COMPLETADO to valor))
        }
    }

    /** RF-57: baja lógica. `false` si la fila no existe. */
    suspend fun eliminarTrabajoPlan(id: Id): Boolean = cambiar(id, TIPO_PLAN, SECCION_PLAN, AccionOdontologia.PLAN_BAJA, emptyMap()) { it.copy(activo = false) }

    /**
     * RF-56c, RF-76, RF-77, RF-78 (D13): relee la fila y cambia solo el texto; la fecha y el completado quedan los de la base
     * (aunque los haya cambiado otra pestaña), igual que la consulta de referencia y el orden de carga. Si la fila ya no existe
     * no la recrea; si el texto es el mismo no escribe. Una falla de escritura llega como excepción y la fila queda igual.
     */
    suspend fun editarTextoPlan(id: Id, texto: String): ResultadoEdicion {
        noEnLectura(SECCION_PLAN)
        val fila = filaActiva(id, TIPO_PLAN)?.takeIf { !escribeEnLaWeb(SECCION_PLAN) || visibleEnLectura(it.id) } ?: return ResultadoEdicion.YA_NO_EXISTE
        val actual = trabajoPlanDe(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        if (planSinCambios(actual, texto)) return ResultadoEdicion.SIN_CAMBIOS
        guardar(fila.copy(campos = fila.campos + (CAMPO_TRABAJO to texto)))
        if (escribeEnLaWeb(SECCION_PLAN)) encolar(fila.pacienteId, AccionOdontologia.PLAN_TEXTO, fila.id, fila.consultaId, mapOf("trabajo_realizar" to texto))
        return ResultadoEdicion.ACTUALIZADO
    }

    private fun trabajoPlanDe(r: RegistroClinico): TrabajoPlan? {
        val fecha = r.fecha ?: return null
        return TrabajoPlan(r.id, fecha, r.campos[CAMPO_TRABAJO].orEmpty(), r.campos[CAMPO_COMPLETADO] == "1", r.alta())
    }

    // ---------- Trabajo realizado (una fila por trabajo; el saldo se calcula al leer, RF-64) ----------

    suspend fun trabajosRealizados(pacienteId: Id): List<TrabajoConSaldo> =
        conSaldos(registros(pacienteId, TIPO_TRABAJO).mapNotNull(::trabajoRealizadoDe))

    /**
     * Spec 103 (RF-36): «De tus trabajos» del médico [medicoId] con el paciente: las filas que muestra la tabla que son suyas
     * ([filaEsDelMedico]: la marca de la web para ese médico; las creadas en el dispositivo, por su consulta) y si alguna tiene un
     * envío sin confirmar. `null` (no se muestra) sin filas suyas o si de alguna no se sabe (web vieja).
     */
    fun observarDeTusTrabajos(pacienteId: Id, medicoId: Id): Flow<DeTusTrabajos?> {
        val consultas = db.historiaClinicaQueries.consultasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }
            .map { cs -> cs.filter { it.medicoId == medicoId }.map { it.id }.toSet() }
        val envios = escritura?.cola?.observar(pacienteId) ?: flowOf(emptyList())
        return combine(observarRegistros(pacienteId, TIPO_TRABAJO), consultas, envios) { filas, delMedico, cola ->
            val marcadas = filas.mapNotNull { r ->
                trabajoRealizadoDe(r)?.let { FilaDelMedico(it, filaEsDelMedico(r.id, r.consultaId, r.campos, medicoId, delMedico)) }
            }
            val saldo = deTusTrabajos(marcadas) ?: return@combine null
            // Una baja pendiente: la fila ya no está en la tabla pero sigue siendo del médico.
            val enTabla = filas.map { it.id }.toSet()
            val dadasDeBaja = cola.filter { it.datoId !in enTabla }.mapNotNull { e ->
                db.historiaClinicaQueries.registroPorId(e.datoId).lista { it.toModel() }.firstOrNull()
                    ?.takeIf { filaEsDelMedico(it.id, it.consultaId, it.campos, medicoId, delMedico) == true }?.id
            }
            DeTusTrabajos(saldo, hayCambiosSinEnviar(cola, marcadas.filter { it.delMedico == true }.map { it.trabajo.id }.toSet() + dadasDeBaja))
        }.distinctUntilChanged()
    }

    fun observarTrabajosRealizados(pacienteId: Id): Flow<List<TrabajoConSaldo>> =
        observarRegistros(pacienteId, TIPO_TRABAJO).map { filas -> conSaldos(filas.mapNotNull(::trabajoRealizadoDe)) }

    /** RF-63: también con debe y haber en 0. [alta] es el orden de carga (RF-64). */
    suspend fun agregarTrabajoRealizado(
        pacienteId: Id, consultaId: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long, alta: Long = ahoraMillis(),
    ): TrabajoRealizado {
        noEnLectura(SECCION_TRABAJO)
        if (escribeEnLaWeb(SECCION_TRABAJO)) {
            // Spec 104 (RF-24): [debe] y [haber] en **centavos** (dos decimales), como las filas de la web.
            val ficha = fichaParaEscribir(pacienteId)
            val id = IdsOdontologiaPropios.trabajo(newId())
            val campos = mapOf(
                CAMPO_TRABAJO to texto, CAMPO_DEBE_CENTAVOS to debe.toString(), CAMPO_HABER_CENTAVOS to haber.toString(),
                CAMPO_ALTA to alta.toString(), CAMPO_FICHA to ficha.campo,
            )
            val fila = guardar(RegistroClinico(id, pacienteId, consultaId, ESPECIALIDAD, TIPO_TRABAJO, fecha, campos))
            encolar(
                pacienteId, AccionOdontologia.TRABAJO_ALTA, id, consultaId,
                mapOf("fecha" to fecha.toString(), "trabajo_realizado" to texto, "debe" to montoParaLaWeb(debe), "haber" to montoParaLaWeb(haber)),
            )
            return trabajoRealizadoDe(fila)!!
        }
        val campos = mapOf(CAMPO_TRABAJO to texto, CAMPO_DEBE to debe.toString(), CAMPO_HABER to haber.toString(), CAMPO_ALTA to alta.toString())
        return trabajoRealizadoDe(guardar(RegistroClinico(newId(), pacienteId, consultaId, ESPECIALIDAD, TIPO_TRABAJO, fecha, campos)))!!
    }

    /** RF-68: baja lógica; los saldos se recalculan al leer. `false` si la fila no existe. */
    suspend fun eliminarTrabajoRealizado(id: Id): Boolean =
        cambiar(id, TIPO_TRABAJO, SECCION_TRABAJO, AccionOdontologia.TRABAJO_BAJA, emptyMap()) { it.copy(activo = false) }

    /**
     * RF-69e, RF-76, RF-77, RF-78 (D13, D14): relee la fila y cambia fecha, texto, debe y haber; la consulta de referencia y el
     * orden de carga no cambian (la fila se ubica por la fecha nueva al leer y los saldos se recalculan). Si la fila ya no
     * existe no la recrea; sin cambios (montos como números) no escribe. Una falla de escritura llega como excepción.
     */
    suspend fun editarTrabajoRealizado(
        id: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long,
        /** Spec 104 (RF-25): la consulta desde la que se edita, que pasa a ser la de referencia (como la web); null, la que tenía. */
        consultaId: Id? = null,
    ): ResultadoEdicion {
        noEnLectura(SECCION_TRABAJO)
        val web = escribeEnLaWeb(SECCION_TRABAJO)
        val fila = filaActiva(id, TIPO_TRABAJO)?.takeIf { !web || visibleEnLectura(it.id) } ?: return ResultadoEdicion.YA_NO_EXISTE
        val actual = trabajoRealizadoDe(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        if (trabajoSinCambios(actual, fecha, texto, debe.toString(), haber.toString())) return ResultadoEdicion.SIN_CAMBIOS
        if (web) {
            // RF-24b: los cuatro campos juntos; un monto que el médico no tocó viaja exacto como vino de la web.
            fun monto(centavos: Long, original: String?) =
                montoParaEnviar(montoParaLaWeb(centavos), original, tocado = original == null || centavosDeLaWeb(original) != centavos)
            val d = monto(debe, fila.campos[CAMPO_DEBE_WEB])
            val h = monto(haber, fila.campos[CAMPO_HABER_WEB])
            val referencia = consultaId ?: fila.consultaId
            val campos = fila.campos + mapOf(CAMPO_TRABAJO to texto, CAMPO_DEBE_CENTAVOS to debe.toString(), CAMPO_HABER_CENTAVOS to haber.toString())
            guardar(fila.copy(fecha = fecha, campos = campos, consultaId = referencia))
            encolar(
                fila.pacienteId, AccionOdontologia.TRABAJO_EDITAR, fila.id, referencia,
                mapOf(
                    "fecha" to fecha.toString(), "trabajo_realizado" to texto, "debe" to d.texto, "haber" to h.texto,
                    "debe_sin_tocar" to if (d.sinTocar) "1" else "0", "haber_sin_tocar" to if (h.sinTocar) "1" else "0",
                ),
            )
            return ResultadoEdicion.ACTUALIZADO
        }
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
        // Las de la web y las creadas para la web (`odp-`, spec 104) van en centavos.
        val web = esDeLaWebOdontologia(r.id) || esPropioOdontologia(r.id)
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
        if (soloDeLaWeb && !escribeEnLaWeb(SECCION_RADIOGRAFIAS_WEB)) return Result.failure(IllegalStateException(TextosOdontologia.NO_SE_CARGA_EN_LA_APP))
        if (soloDeLaWeb) return agregarRadiografiaParaLaWeb(pacienteId, consultaId, titulo, descripcion, nombre, bytes, fecha, alta)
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

    /**
     * RF-27: baja lógica del registro y del archivo; después se borra la imagen del dispositivo. `false` si no existe. Spec 104:
     * de una de la web queda el envío de la baja (el archivo del dispositivo se borra cuando la web confirma); de una creada en el
     * dispositivo que nunca salió, no se manda nada.
     */
    suspend fun eliminarRadiografia(id: Id): Boolean {
        noEnLectura(SECCION_RADIOGRAFIAS_WEB)
        val web = escribeEnLaWeb(SECCION_RADIOGRAFIAS_WEB)
        val registro = filaActiva(id, TIPO_RADIOGRAFIA)?.takeIf { !web || visibleEnLectura(it.id) } ?: return false
        val adjuntos = q.archivosDeRegistro(registro.id).lista { it.toModel() }
        db.transaction {
            q.upsertRegistro(registro.copy(activo = false).toRow(ahoraMillis(), dirty = false))
            adjuntos.forEach { q.upsertArchivo(it.copy(activo = false).toRow(ahoraMillis(), dirty = false)) }
        }
        if (web) {
            encolar(registro.pacienteId, AccionOdontologia.RADIOGRAFIA_BAJA, registro.id, registro.consultaId, emptyMap())
            if (escritura!!.cola.envios(registro.pacienteId).any { it.datoId == registro.id }) return true
        }
        adjuntos.mapNotNull { it.rutaLocal }.forEach { runCatching { archivos.borrar(it) } }
        return true
    }

    /** Spec 104 (RF-26): validada con el orden y los textos de la web (también ZIP/RAR) y con id `odp-` hasta que la web la confirme. */
    private suspend fun agregarRadiografiaParaLaWeb(
        pacienteId: Id, consultaId: Id, titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate, alta: Long,
    ): Result<Radiografia> {
        validarRadiografiaParaEnviar(nombre, bytes, titulo, descripcion)?.let { return Result.failure(IllegalArgumentException(it)) }
        val ficha = runCatching { fichaParaEscribir(pacienteId) }.getOrElse { return Result.failure(it) }
        val uuid = newId()
        val id = IdsOdontologiaPropios.radiografia(uuid)
        val esImagen = nombre.substringAfterLast('.', "").lowercase() in EXTENSIONES_IMAGEN
        val registro = RegistroClinico(
            id, pacienteId, consultaId, ESPECIALIDAD, TIPO_RADIOGRAFIA, fecha,
            mapOf(
                CAMPO_TITULO to titulo, CAMPO_DESCRIPCION to descripcion, CAMPO_ALTA to alta.toString(), CAMPO_FICHA to ficha.campo,
                OdontologiaBackend.CAMPO_NOMBRE_ORIGINAL to nombre, OdontologiaBackend.CAMPO_ES_IMAGEN to if (esImagen) "1" else "0",
            ),
        )
        val archivoId = "${PREFIJO_ARCHIVO_PROPIO}$uuid"
        val ruta = try {
            archivos.guardar(archivoId, nombre, bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val archivo = Archivo(archivoId, pacienteId, consultaId, id, SECCION_RADIOGRAFIAS, nombre, mimeDe(nombre), bytes.size.toLong(), rutaLocal = ruta)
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
        encolar(pacienteId, AccionOdontologia.RADIOGRAFIA_ALTA, id, consultaId, mapOf("titulo" to titulo, "descripcion" to descripcion, "nombre" to nombre, "archivo_id" to archivoId))
        return Result.success(Radiografia(id, titulo, descripcion, alta, archivo, esImagen = esImagen))
    }

    // ---------- Nueva consulta (spec 104, RF-10, RF-11) ----------

    /**
     * RF-10: con al menos una sección que escriba, «Nueva consulta» crea siempre una consulta nueva: queda en el dispositivo con
     * id `odp-c…` (cerrada: no hay consulta «en curso», RF-11) y su alta en la cola; se crea en la web una sola vez. Sin ninguna
     * sección que escriba, falla (es la vista de solo lectura de la 102, RF-12). Spec 104 (RF-70, RF-76, RF-77): con [crearFicha]
     * (paciente sin ficha), antes va la ficha en la cola, **una por paciente** (si ya hay una que vale, la consulta espera esa), y
     * la consulta depende de ella.
     */
    suspend fun nuevaConsulta(pacienteId: Id, medicoId: Id, fecha: LocalDate, crearFicha: Boolean = false): Consulta {
        check(soloDeLaWeb && SECCIONES_QUE_ESCRIBEN.any { escribeEnLaWeb(it) }) { TextosOdontologia.NO_SE_CARGA_EN_LA_APP }
        val fichaClave = if (crearFicha) fichaEnLaCola(pacienteId) else null
        // RF-75b (2026-12-01): la primera vez de un paciente vinculado, antes va el completado de su ficha (la consulta no lo espera).
        if (!crearFicha) completarFichaSiHaceFalta(pacienteId)
        val consulta = Consulta(
            IdsOdontologiaPropios.consulta(newId()), pacienteId, medicoId, ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, fecha, EstadoConsulta.CERRADA,
        )
        db.historiaClinicaQueries.upsertConsulta(consulta.toRow(ahoraMillis(), dirty = false))
        encolar(pacienteId, AccionOdontologia.CONSULTA_ALTA, consulta.id, null, fichaClave?.let { mapOf(DATO_FICHA to it) }.orEmpty())
        return consulta
    }

    private suspend fun completarFichaSiHaceFalta(pacienteId: Id) {
        val e = escritura ?: return
        val marcada = pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }.any { it.clave == EXTRA_FICHA_COMPLETADA }
        if (!completarFichaAntes(fichaWeb(pacienteId) != null, marcada, e.cola.envios(pacienteId))) return
        val n = e.secuencia()
        e.cola.sumar(EnvioOdontologia(claveDeEnvio(e.dispositivo, pacienteId, AccionOdontologia.COMPLETAR_FICHA, n), AccionOdontologia.COMPLETAR_FICHA, pacienteId, pacienteId, null, orden = n, medicoId = e.medicoDeLaSesion()))
    }

    /** La clave de la ficha del paciente en la cola: la que ya vale o una nueva (los datos se leen del paciente al enviarla, RF-71). */
    private suspend fun fichaEnLaCola(pacienteId: Id): String {
        val e = escritura ?: throw IllegalStateException(TextosOdontologia.NO_SE_CARGA_EN_LA_APP)
        fichaVigente(e.cola.envios(pacienteId))?.let { return it.clave }
        val n = e.secuencia()
        val clave = claveDeEnvio(e.dispositivo, pacienteId, AccionOdontologia.FICHA, n)
        e.cola.sumar(EnvioOdontologia(clave, AccionOdontologia.FICHA, pacienteId, pacienteId, null, orden = n, medicoId = e.medicoDeLaSesion()))
        return clave
    }

    private suspend fun radiografiasDe(registros: List<RegistroClinico>): List<Radiografia> = registros.mapNotNull { r ->
        val archivo = q.archivosDeRegistro(r.id).lista { it.toModel() }.firstOrNull() ?: return@mapNotNull null
        val web = esDeLaWebOdontologia(r.id) || esPropioOdontologia(r.id)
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

    // ---------- Secciones nuevas de ortodoncia (spec 105, solo lectura) ----------

    /**
     * Spec 105 (T8; RF-31, RF-36 a RF-38b, RF-40): lo de ortodoncia del paciente para las tarjetas, solo de la ficha vinculada
     * (como lo demás de la web): las tres secciones de una fila, las cuotas, si llegó el bloque para esa ficha y las marcas. Solo
     * lee; sin la lectura de la web (sin URL de odontología) las secciones no existen y no hay nada.
     */
    fun observarOrtodoncia(pacienteId: Id): Flow<OrtodonciaDelPaciente> {
        if (!soloDeLaWeb) return flowOf(OrtodonciaDelPaciente())
        val filas = combine(
            observarRegistros(pacienteId, TIPO_HISTORIA_MEDICA),
            observarRegistros(pacienteId, TIPO_EXAMEN_CLINICO),
            observarRegistros(pacienteId, TIPO_EXAMEN_INTRABUCAL),
            observarRegistros(pacienteId, TIPO_CUOTA),
        ) { historia, clinico, intrabucal, cuotas -> OrtodonciaDelPaciente(historia.firstOrNull(), clinico.firstOrNull(), intrabucal.firstOrNull(), cuotas) }
        val extras = pq.extrasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }
        return combine(filas, extras) { o, e ->
            o.copy(llegoElBloque = llegoElBloqueDeOrtodoncia(e), ausencias = ausenciasDe(e), borradorHistoria = borradorDeHistoria(e, pacienteId))
        }.distinctUntilChanged()
    }

    // ---------- Escritura de ortodoncia (spec 108): secciones de una fila y plan de pagos ----------

    /**
     * RF-10, RF-11, RF-11b: con SI o NO, la historia médica entera va a la cola desde [consultaId] y el borrador se borra; sin
     * elegir, queda como **borrador** en `paciente_extra` (`dirty = 0`): no es un envío, no suma al contador y no tapa la lectura
     * de la web (D3). Devuelve cuál de las dos cosas corresponde a [form].
     *
     * A10 (RF-15, RF-17b): si [form] vuelve a como estaba antes de un envío que no salió, se deshace ([deshacerSiVuelve]) y no
     * queda borrador; un borrador igual a lo que se ve sin él (la fila, o nada en una sin cargar) tampoco se guarda.
     */
    suspend fun guardarHistoriaMedica(pacienteId: Id, consultaId: Id, form: FormularioDeUnaFila): HistoriaParaEnviar {
        soloConLaWeb(SECCION_HISTORIA_MEDICA)
        val resultado = historiaParaEnviar(form)
        if (deshacerSiVuelve(pacienteId, SeccionDeUnaFila.HISTORIA_MEDICA, form)) {
            descartarBorradorHistoriaMedica(pacienteId)
            return resultado
        }
        when (resultado) {
            is HistoriaParaEnviar.Borrador -> if (form == historiaSinBorrador(pacienteId)) descartarBorradorHistoriaMedica(pacienteId)
            else pq.upsertPacienteExtra(
                PacienteExtra(pacienteId, ESPECIALIDAD, claveDelBorradorDeHistoria(pacienteId), valorDelBorradorDeHistoria(form)).toRow(ahoraMillis(), dirty = false),
            )
            is HistoriaParaEnviar.Envio -> {
                guardarSeccionDeUnaFila(pacienteId, consultaId, SeccionDeUnaFila.HISTORIA_MEDICA, resultado.datos)
                descartarBorradorHistoriaMedica(pacienteId)
            }
        }
        return resultado
    }

    /** A10: la historia médica como se ve sin el borrador: la fila activa, o el formulario vacío. */
    private suspend fun historiaSinBorrador(pacienteId: Id): FormularioDeUnaFila {
        val id = fichaParaEscribir(pacienteId).seccion(SeccionDeUnaFila.HISTORIA_MEDICA, pacienteId)
        val fila = q.registroPorId(id).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId && it.activo }
        return fila?.let { formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, it.campos) } ?: formularioVacio(SeccionDeUnaFila.HISTORIA_MEDICA)
    }

    /** RF-11b: lo cargado sin SI ni NO, o `null`. */
    suspend fun borradorHistoriaMedica(pacienteId: Id): FormularioDeUnaFila? =
        borradorDeHistoria(pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }, pacienteId)

    /** RF-11b: «Descartar» el borrador: vuelve a verse lo de la web (que la lectura siguió guardando). */
    suspend fun descartarBorradorHistoriaMedica(pacienteId: Id) {
        val clave = claveDelBorradorDeHistoria(pacienteId)
        pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }.filter { it.clave == clave }
            .forEach { pq.upsertPacienteExtra(it.toRow(ahoraMillis(), deleted = true, dirty = false)) }
    }

    /** RF-12, RF-17: el examen clínico o el intrabucal, entero (lo no marcado en «no»), desde [consultaId]. */
    suspend fun guardarExamen(pacienteId: Id, consultaId: Id, seccion: SeccionDeUnaFila, form: FormularioDeUnaFila) {
        require(seccion != SeccionDeUnaFila.HISTORIA_MEDICA) { "la historia médica se guarda con guardarHistoriaMedica" }
        soloConLaWeb(seccion.accion().seccion!!)
        if (deshacerSiVuelve(pacienteId, seccion, form)) return
        guardarSeccionDeUnaFila(pacienteId, consultaId, seccion, examenParaEnviar(seccion, form))
    }

    /**
     * RF-10, RF-12 a RF-15: la sección en su fila visible (una por ficha; sin cargar, se crea) con [datos] y la referencia en
     * [consultaId], y su envío entero (los que no salieron se juntan, `sumarALaCola`). Si no cambia nada de lo que ya figura en
     * la web, no se escribe ni se manda.
     */
    private suspend fun guardarSeccionDeUnaFila(pacienteId: Id, consultaId: Id, seccion: SeccionDeUnaFila, datos: Map<String, String>) {
        val ficha = fichaParaEscribir(pacienteId)
        val id = ficha.seccion(seccion, pacienteId)
        val previa = q.registroPorId(id).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId }
        val actual = previa?.takeIf { it.activo }
        val yaNoFigura = pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }.any { it.clave == OdontologiaBackend.PREFIJO_MARCA + id }
        if (actual != null && !yaNoFigura && datos.all { (k, v) -> actual.campos[k] == v }) return
        val campos = actual?.campos.orEmpty() + datos + (CAMPO_FICHA to ficha.campo)
        guardar(RegistroClinico(id, pacienteId, consultaId, ESPECIALIDAD, seccion.tipo, campos = campos, remotoId = actual?.remotoId.orEmpty()))
        encolar(pacienteId, seccion.accion(), id, consultaId, datos, FilaAnterior(previa?.let { FotoDeFila(it.consultaId, it.fecha?.toString(), it.campos, it.activo, it.remotoId) }))
    }

    /**
     * A10 (RF-15, RF-17b): si [form] vuelve a como estaba la sección antes de un envío que todavía no salió (pendiente o en
     * espera; no si se está enviando o la web ya lo resolvió), saca ese envío y los que siguen de la cola y deja la fila como
     * estaba: con fila, la de la web con su consulta de referencia; sin cargar, sin la fila provisoria. Nada queda `dirty`.
     * `false` si no hay nada que deshacer (entonces se guarda como siempre y, si ya salió, se manda el nuevo estado).
     */
    private suspend fun deshacerSiVuelve(pacienteId: Id, seccion: SeccionDeUnaFila, form: FormularioDeUnaFila): Boolean {
        val e = escritura ?: return false
        val id = fichaParaEscribir(pacienteId).seccion(seccion, pacienteId)
        var deshecho = false
        db.transaction {
            val deshacibles = e.cola.envios(pacienteId).filter { it.datoId == id && it.accion == seccion.accion() }.takeLastWhile { it.deshacible }
            val desde = deshacibles.indexOfLast { formularioDeLaFoto(seccion, it.anterior!!.fila) == form }
            if (desde < 0) return@transaction
            deshacibles.drop(desde).forEach { e.cola.quitar(pacienteId, it.clave) }
            val foto = deshacibles[desde].anterior!!.fila
            val actual = q.registroPorId(id).uno { it.toModel() }
            if (foto != null) {
                guardar(RegistroClinico(id, pacienteId, foto.consultaId, ESPECIALIDAD, seccion.tipo, foto.fecha?.let(LocalDate::parse), foto.campos, foto.activo, foto.remotoId))
            } else if (actual != null) {
                q.upsertRegistro(actual.toRow(ahoraMillis(), deleted = true, dirty = false))
            }
            deshecho = true
        }
        return deshecho
    }

    /** Lo que la pantalla mostraba de la fila de la foto: sin fila (o inactiva), el formulario vacío. */
    private fun formularioDeLaFoto(seccion: SeccionDeUnaFila, foto: FotoDeFila?): FormularioDeUnaFila =
        foto?.takeIf { it.activo }?.let { formularioDeLaFila(seccion, it.campos) } ?: formularioVacio(seccion)

    private fun SeccionDeUnaFila.accion(): AccionOdontologia = when (this) {
        SeccionDeUnaFila.HISTORIA_MEDICA -> AccionOdontologia.HISTORIA_MEDICA
        SeccionDeUnaFila.EXAMEN_CLINICO -> AccionOdontologia.EXAMEN_CLINICO
        SeccionDeUnaFila.EXAMEN_INTRABUCAL -> AccionOdontologia.EXAMEN_INTRABUCAL
    }

    /** RF-20, RF-21, RF-26: una cuota ya validada ([camposDeCuotaNueva]), con id `odp-` hasta que la web la confirme. */
    suspend fun agregarCuota(pacienteId: Id, consultaId: Id, cuota: CuotaEnPantalla, alta: Long = ahoraMillis()): Id {
        soloConLaWeb(SECCION_PLAN_PAGOS)
        val datos = camposDeCuotaNueva(cuota)
        val ficha = fichaParaEscribir(pacienteId)
        val id = IdsOdontologiaPropios.cuota(newId())
        guardar(filaDeCuotaNueva(id, pacienteId, consultaId, cuota, ficha, alta))
        encolar(pacienteId, AccionOdontologia.CUOTA_ALTA, id, consultaId, datos)
        return id
    }

    /**
     * RF-22, RF-22b, RF-23, D2: las cuotas de [cuotasGeneradas] (si algo no vale, ninguna: `IllegalArgumentException`), cada una
     * con su id `odp-`, al final del plan y en un solo envío; las que ya hay no se tocan. Devuelve sus ids, en orden.
     */
    suspend fun generarCuotas(
        pacienteId: Id, consultaId: Id, iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String, hoy: LocalDate,
        alta: Long = ahoraMillis(),
    ): List<Id> {
        soloConLaWeb(SECCION_PLAN_PAGOS)
        val nuevas = cuotasGeneradas(iniciales, valorIniciales, mensuales, valorMensuales, hoy).map { IdsOdontologiaPropios.cuota(newId()) to it }
        val ficha = fichaParaEscribir(pacienteId)
        db.transaction {
            nuevas.forEachIndexed { i, (id, c) -> guardar(filaDeCuotaNueva(id, pacienteId, consultaId, c, ficha, alta + i)) }
        }
        val cuotas = nuevas.map { (id, c) -> CuotaDelEnvio(id, camposDeCuotaNueva(c)) }
        encolar(pacienteId, AccionOdontologia.CUOTAS_GENERAR, IdsOdontologiaPropios.generacion(newId()), consultaId, datosDeGenerar(cuotas))
        return nuevas.map { it.first }
    }

    /**
     * RF-21b, RF-24, RF-25: la cuota [id] (también la `odp-` ya confirmada, C3) con lo editado; manda **solo los campos cambiados**
     * y su referencia pasa a [consultaId]. Lo inválido falla con el aviso (`IllegalArgumentException`) sin tocar nada.
     */
    suspend fun editarCuota(id: Id, editada: CuotaEnPantalla, consultaId: Id): ResultadoEdicion {
        soloConLaWeb(SECCION_PLAN_PAGOS)
        val fila = filaActiva(id, TIPO_CUOTA)?.takeIf { visibleEnLectura(it.id) } ?: return ResultadoEdicion.YA_NO_EXISTE
        val original = datosDeCuota(fila) ?: return ResultadoEdicion.YA_NO_EXISTE
        validarCuota(editada, original)?.let { throw IllegalArgumentException(it) }
        val cambios = camposCambiados(original, editada)
        if (cambios.isEmpty()) return ResultadoEdicion.SIN_CAMBIOS
        val campos = fila.campos + buildMap {
            cambios["cuota"]?.let { put(CAMPO_CUOTA, it) }
            if ("valor" in cambios) centavosDeEntrada(editada.valor).let {
                put(CAMPO_VALOR_CENTAVOS, it.toString())
                put(CAMPO_VALOR_WEB, montoParaLaWeb(it))
            }
            cambios["descripcion"]?.let { put(CAMPO_DESCRIPCION_CUOTA, it) }
            cambios["extra"]?.let { put(CAMPO_EXTRA, it) }
            cambios["pagado"]?.let { put(CAMPO_PAGADO, it) }
        }
        guardar(fila.copy(campos = campos, fecha = if ("fecha" in cambios) editada.fecha else fila.fecha, consultaId = consultaId))
        encolar(fila.pacienteId, AccionOdontologia.CUOTA_EDITAR, fila.id, consultaId, cambios)
        return ResultadoEdicion.ACTUALIZADO
    }

    /** RF-20, RF-25: marcar o desmarcar «Pagado» es un cambio de la cuota (solo ese campo). */
    suspend fun marcarCuotaPagada(id: Id, pagado: Boolean, consultaId: Id): ResultadoEdicion {
        soloConLaWeb(SECCION_PLAN_PAGOS)
        val original = filaActiva(id, TIPO_CUOTA)?.takeIf { visibleEnLectura(it.id) }?.let(::datosDeCuota) ?: return ResultadoEdicion.YA_NO_EXISTE
        return editarCuota(id, formularioDeCuota(original).copy(pagado = pagado), consultaId)
    }

    /**
     * RF-27: baja de la cuota (la confirmación la pide la pantalla); deja de verse enseguida. La que todavía no salió (sola o
     * dentro de un «Generar cuotas») sale de la cola sin mandar nada. `false` si no existe.
     */
    suspend fun eliminarCuota(id: Id): Boolean {
        soloConLaWeb(SECCION_PLAN_PAGOS)
        return cambiar(id, TIPO_CUOTA, SECCION_PLAN_PAGOS, AccionOdontologia.CUOTA_BAJA, emptyMap()) { it.copy(activo = false) }
    }

    /** Una cuota cargada en el dispositivo, como las de la web; [alta] la ordena después de las de la web de su fecha (RF-29). */
    private fun filaDeCuotaNueva(id: Id, pacienteId: Id, consultaId: Id, c: CuotaEnPantalla, ficha: FichaDeEscritura, alta: Long): RegistroClinico {
        val centavos = centavosDeEntrada(c.valor)
        val campos = mapOf(
            CAMPO_CUOTA to c.cuota, CAMPO_VALOR_CENTAVOS to centavos.toString(), CAMPO_VALOR_WEB to montoParaLaWeb(centavos),
            CAMPO_DESCRIPCION_CUOTA to c.descripcion, CAMPO_EXTRA to c.extra, CAMPO_PAGADO to if (c.pagado) "1" else "0",
            CAMPO_ALTA_CUOTA to alta.toString(), CAMPO_FICHA to ficha.campo,
        )
        return RegistroClinico(id, pacienteId, consultaId, ESPECIALIDAD, TIPO_CUOTA, c.fecha, campos)
    }

    /** Las secciones de ortodoncia no existen fuera de la lectura de la web: solo se escriben si escriben en la web. */
    private fun soloConLaWeb(seccion: String) {
        check(escribeEnLaWeb(seccion)) { TextosOdontologia.NO_SE_CARGA_EN_LA_APP }
    }

    // ---------- Común ----------

    private suspend fun registros(pacienteId: Id, tipo: String): List<RegistroClinico> {
        val filas = q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).lista { it.toModel() }
        return if (soloDeLaWeb) deLaFicha(filas, fichaWeb(pacienteId), fichaEnCamino(pacienteId)) else filas
    }

    private fun observarRegistros(pacienteId: Id, tipo: String): Flow<List<RegistroClinico>> {
        val filas = q.registrosDePaciente(pacienteId, ESPECIALIDAD, tipo).flujoLista { it.toModel() }
        if (!soloDeLaWeb) return filas
        return combine(filas, observarFichaWeb(pacienteId), observarFichaEnCamino(pacienteId)) { f, ficha, enCamino -> deLaFicha(f, ficha, enCamino) }
    }

    // ---------- Lectura de la web (spec 102) ----------

    /**
     * RF-50: mientras rige la lectura de la web, nada se carga en la app; cualquier escritura falla sin tocar la base. Spec 104:
     * salvo en las secciones que escriben ([seccion]).
     */
    private fun noEnLectura(seccion: String) {
        check(!soloDeLaWeb || escribeEnLaWeb(seccion)) { TextosOdontologia.NO_SE_CARGA_EN_LA_APP }
    }

    /** Spec 104: con la lectura de la web, [seccion] escribe en la web (habilitada en la app y en la web). */
    private fun escribeEnLaWeb(seccion: String): Boolean = soloDeLaWeb && escritura?.escribe?.invoke(seccion) == true

    /**
     * La ficha de la web del paciente para escribir; sin vínculo no se puede (RF-4), salvo mientras se crea su ficha (spec 104,
     * RF-79): entonces lo cargado queda sin número de ficha y la alerta y el odontograma con ids provisorios, hasta que el motor
     * confirma la ficha.
     */
    private suspend fun fichaParaEscribir(pacienteId: Id): FichaDeEscritura {
        fichaWeb(pacienteId)?.toLongOrNull()?.let { return FichaDeEscritura(it) }
        if (fichaEnCamino(pacienteId)) return FichaDeEscritura(null)
        throw IllegalStateException(SIN_VINCULO)
    }

    /** La ficha con la que se escribe: su número, o null mientras se crea. */
    private class FichaDeEscritura(val numero: Long?) {
        val campo: String get() = numero?.toString() ?: ""
        fun alerta(pacienteId: Id): Id = numero?.let(IdsOdontologiaWeb::alerta) ?: IdsFichaPendiente.alerta(pacienteId)
        fun odontograma(pacienteId: Id): Id = numero?.let(IdsOdontologiaWeb::odontograma) ?: IdsFichaPendiente.odontograma(pacienteId)

        /** Spec 108: la fila de una sección de una fila (la que muestra la app, DW-105-1). */
        fun seccion(seccion: SeccionDeUnaFila, pacienteId: Id): Id = numero?.let {
            when (seccion) {
                SeccionDeUnaFila.HISTORIA_MEDICA -> IdsOdontologiaWeb.historiaMedica(it)
                SeccionDeUnaFila.EXAMEN_CLINICO -> IdsOdontologiaWeb.examenClinico(it)
                SeccionDeUnaFila.EXAMEN_INTRABUCAL -> IdsOdontologiaWeb.examenIntrabucal(it)
            }
        } ?: IdsFichaPendiente.seccion(seccion, pacienteId)
    }

    /** Spec 104 (RF-77): la ficha del paciente nuevo está en la cola (no descartada). */
    private suspend fun fichaEnCamino(pacienteId: Id): Boolean = escritura?.cola?.envios(pacienteId)?.let(::fichaVigente) != null

    private fun observarFichaEnCamino(pacienteId: Id): Flow<Boolean> =
        escritura?.cola?.observar(pacienteId)?.map { fichaVigente(it) != null }?.distinctUntilChanged() ?: flowOf(false)

    /** Spec 104 (RF-2): el envío de este cambio a la cola (juntando lo que no salió) y el aviso al motor. */
    private suspend fun encolar(
        pacienteId: Id, accion: AccionOdontologia, datoId: Id, consultaIdPedida: Id?, datos: Map<String, String>, anterior: FilaAnterior? = null,
    ) {
        val e = escritura ?: return
        // C3: la consulta `odp-c…` que la pantalla sigue teniendo abierta ya puede estar confirmada: va la de la web.
        val consultaId = consultaIdPedida?.let { idVigente(it) }
        val n = e.secuencia()
        e.cola.sumar(
            EnvioOdontologia(
                claveDeEnvio(e.dispositivo, datoId, accion, n), accion, pacienteId, datoId, consultaId, datos, orden = n,
                medicoId = e.medicoDeLaSesion(), anterior = anterior,
            ),
        )
        e.avisar(pacienteId)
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

    /**
     * RF-52, RF-29c: solo las filas traídas de la web de la ficha vinculada; sin vínculo, ninguna. Spec 104 (RF-79): mientras se crea
     * la ficha ([enCamino]), lo cargado para ella (`odp-…` sin número de ficha).
     */
    private fun deLaFicha(filas: List<RegistroClinico>, ficha: String?, enCamino: Boolean = false): List<RegistroClinico> = when {
        ficha != null -> filas.filter { visibleEnLectura(it.id) && it.campos[CAMPO_FICHA] == ficha }
        enCamino -> filas.filter { esPropioOdontologia(it.id) && it.campos[CAMPO_FICHA].isNullOrEmpty() }
        else -> emptyList()
    }

    /** La ficha de odontología de la web con la que está vinculado el paciente (`paciente_extra`), o null. */
    private suspend fun fichaWeb(pacienteId: Id): String? =
        pq.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }.fichaDe()

    private fun observarFichaWeb(pacienteId: Id): Flow<String?> =
        pq.extrasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }.map { it.fichaDe() }.distinctUntilChanged()

    private fun List<PacienteExtra>.fichaDe(): String? =
        firstOrNull { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }?.valor?.takeIf { it.isNotBlank() }

    /** La alerta o el odontograma (una fila por paciente): el del dispositivo, o con la lectura el de la ficha vinculada. */
    private suspend fun unaFila(pacienteId: Id, delDispositivo: (Id) -> Id, deLaWeb: (Long) -> Id, enCamino: (Id) -> Id): RegistroClinico? {
        if (!soloDeLaWeb) return q.registroPorId(delDispositivo(pacienteId)).uno { it.toModel() }
        val ficha = fichaWeb(pacienteId)?.toLongOrNull()
        val id = when {
            ficha != null -> deLaWeb(ficha)
            fichaEnCamino(pacienteId) -> enCamino(pacienteId)
            else -> return null
        }
        return q.registroPorId(id).uno { it.toModel() }?.takeIf { it.pacienteId == pacienteId }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observarUnaFila(pacienteId: Id, delDispositivo: (Id) -> Id, deLaWeb: (Long) -> Id, enCamino: (Id) -> Id): Flow<RegistroClinico?> {
        if (!soloDeLaWeb) return q.registroPorId(delDispositivo(pacienteId)).flujoUno { it.toModel() }
        return combine(observarFichaWeb(pacienteId), observarFichaEnCamino(pacienteId)) { f, c -> f to c }.distinctUntilChanged().flatMapLatest { (ficha, camino) ->
            val n = ficha?.toLongOrNull()
            val id = when {
                n != null -> deLaWeb(n)
                camino -> enCamino(pacienteId)
                else -> return@flatMapLatest flowOf(null)
            }
            q.registroPorId(id).flujoUno { it.toModel() }.map { r -> r?.takeIf { it.pacienteId == pacienteId } }
        }
    }

    /**
     * Reescribe la fila activa [id] de [tipo] con [cambio]. `false` si no existe (o ya está dada de baja). Spec 104: si [seccion]
     * escribe en la web, solo lo que se ve (de la web o creado para ella) y con el envío de [accion] con [datos].
     */
    private suspend fun cambiar(
        id: Id, tipo: String, seccion: String, accion: AccionOdontologia, datos: Map<String, String>,
        cambio: (RegistroClinico) -> RegistroClinico,
    ): Boolean {
        noEnLectura(seccion)
        val web = escribeEnLaWeb(seccion)
        val actual = filaActiva(id, tipo)?.takeIf { !web || visibleEnLectura(it.id) } ?: return false
        guardar(cambio(actual))
        if (web) encolar(actual.pacienteId, accion, actual.id, actual.consultaId, datos)
        return true
    }

    /**
     * La fila [id] de odontología y de [tipo], si existe y no está dada de baja. Corrección C3 (spec 104): una fila creada en el
     * dispositivo (`odp-…`) que la web ya confirmó se busca por su id de la web, el que anotó el motor al confirmarla: la pantalla
     * puede seguir con el `odp-` que le devolvió el alta.
     */
    private suspend fun filaActiva(id: Id, tipo: String): RegistroClinico? =
        q.registroPorId(idVigente(id)).uno { it.toModel() }?.takeIf { it.tipo == tipo && it.activo && it.especialidad == ESPECIALIDAD }

    /** C3: el id de la web de una fila o consulta `odp-` ya confirmada (`odo_reemplazo_<odp>`); si no, el mismo. */
    private suspend fun idVigente(id: Id): Id {
        if (!esPropioOdontologia(id)) return id
        val clave = PREFIJO_REEMPLAZO + id
        return pq.extrasConPrefijo(ESPECIALIDAD, clave).lista { it.toModel() }.firstOrNull { it.clave == clave }?.valor?.takeIf { it.isNotBlank() } ?: id
    }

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

        /** Spec 104: los códigos de sección de la escritura (los del servidor). */
        const val SECCION_ALERTA = "alerta"
        const val SECCION_PLAN = "plan_tratamiento"
        const val SECCION_TRABAJO = "trabajo_realizado"
        const val SECCION_ODONTOGRAMA = "odontograma"
        const val SECCION_RADIOGRAFIAS_WEB = "radiografias"

        /** Spec 108: las de ortodoncia (`SECCIONES_ESCRITURA_ORTODONCIA`). */
        const val SECCION_HISTORIA_MEDICA = "historia_medica"
        const val SECCION_PLAN_PAGOS = "plan_pagos"
        private const val SIN_VINCULO = "El paciente no está vinculado con la web de odontología"
        private const val PREFIJO_ARCHIVO_PROPIO = "odp-f"
        private val EXTENSIONES_IMAGEN = setOf("jpg", "jpeg", "png")

        /** Ids estables: una sola fila por paciente (D1). */
        fun idAlerta(pacienteId: Id): Id = "$TIPO_ALERTA:$pacienteId"
        fun idOdontograma(pacienteId: Id): Id = "$TIPO_ODONTOGRAMA:$pacienteId"
    }
}
