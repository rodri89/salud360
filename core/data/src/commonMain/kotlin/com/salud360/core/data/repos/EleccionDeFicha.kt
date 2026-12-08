package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoLista
import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * De qué registro se abre y se muestra cada HC de un paciente con fichas gemelas (spec 009, RF-16, RF-18, RF-18b).
 * [principal]: el registro del grupo (el que se ve en las listas). [registros]: el principal y sus satélites.
 * [registroPorHc]: para la ficha del paciente (`consultasVisibles`); vacío sin satélites (todo como hoy).
 */
data class RegistrosDeLaFicha(val registros: List<Id>, val registroPorHc: Map<String, Id?>)

/**
 * La elección de ficha gemela en el dispositivo (spec 009, T8; RF-16, RF-18, RF-18b, D7). Lee el grupo (el principal y sus
 * satélites, marca `gemela_de`) de la base y decide con [fichaAAbrir]. La elección se guarda por médico en el principal
 * (`paciente_extra(principal, <HC>, ficha_elegida:<médico>)`, `dirty = 0`: nunca sale del dispositivo). Sin red.
 */
class EleccionDeFicha(private val db: Salud360Db) {
    private val q get() = db.pacientesQueries

    /**
     * Qué hacer al abrir la HC desde un id (el principal, un satélite o un absorbido): [decision] y todas las [opciones] de
     * esa HC en el grupo (las que ofrece «Cambiar», RF-18).
     */
    data class Resolucion(val principal: Id, val decision: FichaAAbrir, val opciones: List<OpcionDeFicha>)

    /**
     * Qué ficha abre [medicoId] en [especialidad] para el paciente de [id]. Si la elegida ya no corresponde a ninguna ficha
     * (RF-18b), la olvida acá mismo: con una sola ficha se abre esa sin aviso; con varias se vuelve a preguntar.
     */
    suspend fun abrir(id: Id, especialidad: String, medicoId: Id): Resolucion {
        val principal = principalDe(id)
        val esp = normalizarCodigoHc(especialidad) ?: especialidad
        val opciones = opcionesDeFicha(grupo(principal), esp)
        val decision = fichaAAbrir(opciones, elegida(principal, esp, medicoId))
        if (decision.olvidarElegida) olvidar(principal, esp, medicoId)
        return Resolucion(principal, decision, opciones)
    }

    /** [medicoId] eligió la ficha del registro [registroId] en [especialidad] (RF-16): la próxima vez se abre directo (RF-18). */
    suspend fun elegir(principal: Id, especialidad: String, medicoId: Id, registroId: Id) {
        val esp = normalizarCodigoHc(especialidad) ?: especialidad
        q.upsertPacienteExtra(PacienteExtra(principal, esp, claveDeFichaElegida(medicoId), registroId).toRow(ahoraMillis(), dirty = false))
    }

    /**
     * Para la ficha del paciente: de qué registro se muestran las consultas de cada HC de [especialidades]. Con fichas gemelas,
     * el dueño de la ficha que abriría la HC; `null` mientras haya que elegir (RF-16: nada de esa HC antes de elegir). Solo lee.
     */
    suspend fun paraLaFicha(id: Id, especialidades: List<String>, medicoId: Id): RegistrosDeLaFicha {
        val principal = principalDe(id)
        val grupo = grupo(principal)
        if (grupo.size <= 1) return RegistrosDeLaFicha(listOf(principal), emptyMap())
        val porHc = especialidades.mapNotNull(::normalizarCodigoHc).distinct().associateWith { esp ->
            when (val d = fichaAAbrir(opcionesDeFicha(grupo, esp), elegida(principal, esp, medicoId))) {
                is FichaAAbrir.Abrir -> d.opcion.registroId
                is FichaAAbrir.Preguntar -> null
                is FichaAAbrir.SinFicha -> principal
            }
        }
        return RegistrosDeLaFicha(grupo.map { it.id }, porHc)
    }

    /** [paraLaFicha], de nuevo cada vez que cambian las marcas del paciente (una elección hecha en la HC se ve al volver). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observarParaLaFicha(id: Id, especialidades: List<String>, medicoId: Id): Flow<RegistrosDeLaFicha> =
        flow { emit(principalDe(id)) }
            .flatMapLatest { principal -> q.satelitesDe(principal).flujoLista { it }.map { paraLaFicha(principal, especialidades, medicoId) } }
            .distinctUntilChanged()

    /** El principal del grupo de [id]: sigue `unido_a` y, si es un satélite cuyo principal está, su principal. */
    private suspend fun principalDe(id: Id): Id {
        val actual = destinoDeUnion(q, id)
        val principal = q.extraPorClave(actual, EXTRA_UNION, EXTRA_GEMELA_DE).uno { it }?.takeIf { it.deleted == 0L }?.valor ?: return actual
        return if (q.pacientePorId(principal).uno { it } != null) principal else actual
    }

    /** El principal y sus satélites que siguen en el dispositivo, con sus fichas vigentes por HC. */
    private suspend fun grupo(principal: Id): List<RegistroParaUnir> {
        val ids = listOf(principal) + q.satelitesDe(principal).lista { it }.filter { it != principal }.sorted()
        return ids.mapNotNull { id ->
            val p = q.pacientePorId(id).uno { it } ?: return@mapNotNull null
            val fichas = q.extrasDePacienteTodas(id).lista { it }
                .filter { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID && it.deleted == 0L && it.valor.isNotBlank() }
                .associate { it.especialidad to it.valor }
            RegistroParaUnir(id, p.dni, p.nombre, p.apellido, p.fecha_nacimiento, p.sexo, fichas = fichas)
        }
    }

    private suspend fun elegida(principal: Id, esp: String, medicoId: Id): Id? =
        q.extraPorClave(principal, esp, claveDeFichaElegida(medicoId)).uno { it }?.takeIf { it.deleted == 0L }?.valor

    /** La baja de la elección (RF-18b), sin salir del dispositivo. */
    private suspend fun olvidar(principal: Id, esp: String, medicoId: Id) {
        val fila = q.extraPorClave(principal, esp, claveDeFichaElegida(medicoId)).uno { it } ?: return
        q.upsertPacienteExtra(fila.copy(deleted = 1L, dirty = 0L, updated_at = ahoraMillis()))
    }
}
