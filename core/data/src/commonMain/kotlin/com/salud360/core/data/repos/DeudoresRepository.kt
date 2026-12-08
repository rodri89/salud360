package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoLista
import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.Deudor
import com.salud360.core.data.odontologia.DeudoresGuardados
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.ListadoDeDeudores
import com.salud360.core.data.odontologia.agruparDeudores
import com.salud360.core.data.odontologia.PREFIJO_COLA_ODONTOLOGIA
import com.salud360.core.data.odontologia.filaEsDelMedico
import com.salud360.core.data.odontologia.hayCambiosSinEnviar
import com.salud360.core.data.odontologia.listadoDeLaWeb
import com.salud360.core.data.odontologia.motivoDeOdontologia
import com.salud360.core.data.odontologia.puedePedirDeudores
import com.salud360.core.data.odontologia.seConfirmoAlgunTrabajo
import com.salud360.core.data.odontologia.ultimaConsultaDelDeudor
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/** Lo que muestra la pantalla de Deudores: el último listado bueno (con su fecha) y, si el último pedido falló, el motivo. */
data class EstadoDeudores(
    val medicoId: Id,
    val listado: ListadoDeDeudores? = null,
    val motivo: MotivoHc? = null,
    val cargando: Boolean = false,
)

/** A dónde lleva tocar un deudor (RF-30, RF-31). */
sealed interface DestinoDeudor {
    val pacienteId: Id

    data class Consulta(override val pacienteId: Id, val consultaId: Id) : DestinoDeudor

    data class Hc(override val pacienteId: Id) : DestinoDeudor
}

/**
 * Deudores de odontología (spec 103): el listado del médico en un pedido (`GET deudores`), guardado por servidor y médico
 * ([DeudoresGuardados]); los errores con los motivos de la 102, sin reintentar; un pedido por minuto salvo «Actualizar» o al
 * volver de un paciente cuyos envíos del trabajo realizado confirmó la web; las marcas de cambios sin enviar (cola de la 104);
 * y abrir un deudor (lo agrega o vincula por DNI como la cartera). Solo lee de la web; nada queda `dirty`.
 *
 * @param traerConsultas lee de la web las consultas de un paciente sin ninguna en el dispositivo, para abrir la última (una
 *   falla se ignora: se abre la HC, que muestra su motivo).
 */
class DeudoresRepository(
    private val db: Salud360Db,
    private val api: OdontologiaApi,
    private val pacientes: PacientesHcRepository,
    private val guardados: DeudoresGuardados,
    private val cola: ColaOdontologia,
    private val nombreHc: String = "odontología",
    private val ahora: () -> Long = ::ahoraMillis,
    private val traerConsultas: suspend (pacienteId: Id, medicoId: Id) -> Unit = { _, _ -> },
) {
    private val _estado = MutableStateFlow(EstadoDeudores(medicoId = ""))
    private var ultimoPedido: Long? = null

    /** El paciente abierto desde Deudores y su cola en ese momento (RF-33). */
    private var abierto: Pair<Id, List<EnvioOdontologia>>? = null

    /** El estado del médico [medicoId]; si era otro, arranca con su guardado (nunca el de otro médico, RF-41b). */
    fun estado(medicoId: Id): StateFlow<EstadoDeudores> {
        delMedico(medicoId)
        return _estado
    }

    private fun delMedico(medicoId: Id) {
        if (_estado.value.medicoId == medicoId) return
        _estado.value = EstadoDeudores(medicoId, listado = guardados.leer(medicoId))
        ultimoPedido = null
        abierto = null
    }

    /**
     * RF-2, RF-40 a RF-44: pide el listado (no antes de un minuto del último pedido, salvo [forzado]). Bueno → se guarda y se
     * muestra; error o respuesta dudosa → el motivo, y sigue lo guardado. Nunca reintenta solo.
     */
    suspend fun traer(medicoId: Id, forzado: Boolean = false) {
        delMedico(medicoId)
        // Lo guardado también en una fila por paciente, aunque no se pida de nuevo (las uniones pueden ser posteriores).
        _estado.value.listado?.let { l -> agrupar(l).takeIf { it != l }?.let { a -> _estado.update { it.copy(listado = a) } } }
        val t = ahora()
        if (!puedePedirDeudores(ultimoPedido, t, forzado)) return
        ultimoPedido = t
        _estado.update { it.copy(cargando = true) }
        try {
            val listado = listadoDeLaWeb(api.deudores(), t)
                ?: throw TobbException(0, "respuesta", "La web mandó un listado de deudores que no se entiende")
            // Se guarda lo que mandó la web; se muestra una fila por paciente (spec 009, RF-22).
            guardados.guardar(medicoId, listado)
            _estado.value = EstadoDeudores(medicoId, agrupar(listado))
        } catch (e: CancellationException) {
            _estado.update { it.copy(cargando = false) }
            throw e
        } catch (e: Throwable) {
            _estado.update { it.copy(motivo = motivoDeOdontologia(nombreHc, e), cargando = false) }
        }
    }

    /** RF-33: al volver del paciente abierto, se pide de nuevo si la web confirmó algún envío de su trabajo realizado. */
    suspend fun alVolver(medicoId: Id) {
        val (pacienteId, antes) = abierto ?: return traer(medicoId)
        abierto = null
        traer(medicoId, forzado = seConfirmoAlgunTrabajo(antes, cola.envios(pacienteId)))
    }

    /**
     * RF-30 a RF-32: el paciente de la app de ese deudor (vinculado, o agregado o vinculado por DNI) y su última consulta para el
     * médico; sin ninguna, la HC. No crea consultas ni escribe en la web.
     */
    suspend fun abrir(deudor: Deudor, medicoId: Id): DestinoDeudor {
        val ficha = HcPacienteFicha(id = deudor.fichaId, nombre = deudor.nombre, apellido = deudor.apellido, dni = deudor.dni, telefono = deudor.telefono)
        val pacienteId = pacientes.pacienteDeFichaPorDni(ficha, ESPECIALIDAD, medicoId)
        abierto = pacienteId to cola.envios(pacienteId)
        val ultima = ultimaConsulta(pacienteId, medicoId) ?: run {
            try {
                traerConsultas(pacienteId, medicoId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // La HC muestra el motivo al abrirla.
            }
            ultimaConsulta(pacienteId, medicoId)
        }
        return ultima?.let { DestinoDeudor.Consulta(pacienteId, it) } ?: DestinoDeudor.Hc(pacienteId)
    }

    /** Spec 009 (RF-22): el principal y sus satélites (fichas gemelas) en una fila ([agruparDeudores]). */
    private suspend fun agrupar(listado: ListadoDeDeudores): ListadoDeDeudores {
        val (registroDeFicha, principalDe) = gruposDeFichas()
        return agruparDeudores(listado, registroDeFicha, principalDe)
    }

    /** Ficha de odontología → registro vinculado (no borrado), y satélite → principal. */
    private suspend fun gruposDeFichas(): Pair<Map<Long, Id>, Map<Id, Id>> {
        val q = db.pacientesQueries
        val vivos = q.pacientes().lista { it.id }.toSet()
        return registrosDeFichas(q.extrasConPrefijo(ESPECIALIDAD, PacientesHcRepository.EXTRA_HC_PACIENTE_ID).lista { it.toModel() }, vivos) to
            principales(q.satelites().lista { it.paciente_id to it.valor }, vivos)
    }

    private suspend fun ultimaConsulta(pacienteId: Id, medicoId: Id): Id? {
        val consultas = db.historiaClinicaQueries.consultasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }
        val extras = db.pacientesQueries.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }
        return ultimaConsultaDelDeudor(consultas, medicoId, extras)?.id
    }

    /**
     * RF-34: las fichas de los deudores con algún envío vigente (no descartado) del trabajo realizado en filas del médico. Se
     * recalcula cuando cambia la cola o un vínculo.
     */
    fun observarMarcas(medicoId: Id): Flow<Set<Long>> {
        val q = db.pacientesQueries
        return combine(
            q.extrasConPrefijo(ESPECIALIDAD, "$PREFIJO_COLA_ODONTOLOGIA%").flujoLista { it.toModel().pacienteId },
            q.extrasConPrefijo(ESPECIALIDAD, PacientesHcRepository.EXTRA_HC_PACIENTE_ID).flujoLista { it.toModel() },
            q.satelites().flujoLista { it.paciente_id to it.valor },
        ) { conEnvios, vinculos, satelites ->
            val marcadas = conEnvios.toSet().filter { conCambiosSinEnviar(it, medicoId) }.flatMap { p ->
                vinculos.filter { it.pacienteId == p && it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }.mapNotNull { it.valor.toLongOrNull() }
            }.toSet()
            // Spec 009: la fila de un principal y sus satélites es una sola, con la ficha de cualquiera de ellos.
            val vivos = q.pacientes().lista { it.id }.toSet()
            val registroDeFicha = registrosDeFichas(vinculos, vivos)
            val principalDe = principales(satelites, vivos)
            fun grupo(ficha: Long): Id? = registroDeFicha[ficha]?.let { principalDe[it] ?: it }
            val gruposMarcados = marcadas.mapNotNull(::grupo).toSet()
            marcadas + registroDeFicha.keys.filter { grupo(it) in gruposMarcados }
        }.distinctUntilChanged()
    }

    private suspend fun conCambiosSinEnviar(pacienteId: Id, medicoId: Id): Boolean {
        val envios = cola.envios(pacienteId).filter { it.accion in DEL_TRABAJO && it.estado != EstadoEnvioOdontologia.Descartado }
        if (envios.isEmpty()) return false
        val consultasDelMedico = db.historiaClinicaQueries.consultasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() }
            .filter { it.medicoId == medicoId }.map { it.id }.toSet()
        // Por id y aunque esté dada de baja (la baja pendiente también es un cambio sin enviar).
        val delMedico = envios.mapNotNull { e -> db.historiaClinicaQueries.registroPorId(e.datoId).lista { it.toModel() }.firstOrNull() }
            .filter { filaEsDelMedico(it.id, it.consultaId, it.campos, medicoId, consultasDelMedico) == true }.map { it.id }.toSet()
        return hayCambiosSinEnviar(envios, delMedico)
    }

    private companion object {
        const val ESPECIALIDAD = OdontologiaRepository.ESPECIALIDAD

        fun registrosDeFichas(vinculos: List<PacienteExtra>, vivos: Set<Id>): Map<Long, Id> =
            vinculos.filter { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID && it.pacienteId in vivos }
                .mapNotNull { v -> v.valor.toLongOrNull()?.let { it to v.pacienteId } }
                .groupBy({ it.first }, { it.second }).mapValues { (_, ids) -> ids.min() }

        fun principales(satelites: List<Pair<Id, Id>>, vivos: Set<Id>): Map<Id, Id> =
            satelites.filter { (s, p) -> s in vivos && p in vivos }.toMap()
        val DEL_TRABAJO = setOf(AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA)
    }
}
