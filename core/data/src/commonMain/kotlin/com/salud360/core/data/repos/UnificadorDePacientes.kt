package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.PacientesQueries
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * El registro que quedó de [id] siguiendo las marcas `unido_a` (RF-9b, RF-12), sin ciclar; si [id] no se absorbió, él mismo.
 * Lo usan el unificador y las carteras (una ficha cuyo registro se absorbió va al que quedó, no lo vuelve a crear).
 */
internal suspend fun destinoDeUnion(q: PacientesQueries, id: Id): Id {
    val vistos = mutableSetOf(id)
    var actual = id
    while (true) {
        val siguiente = q.extraPorClave(actual, EXTRA_UNION, EXTRA_UNIDO_A).uno { it }?.takeIf { it.deleted == 0L }?.valor ?: return actual
        if (!vistos.add(siguiente)) return actual
        actual = siguiente
    }
}

/** Qué hizo una pasada del unificador. [omitidos]: acciones del plan que no se aplicaron (en uso o la base cambió). */
data class ResultadoDeUnificacion(val absorbidos: Int = 0, val satelites: Int = 0, val repuntados: Int = 0, val omitidos: Int = 0)

/**
 * Une los registros de paciente del dispositivo que son la misma persona (spec 009, RF-3 a RF-21, RF-30). Solo usa la base:
 * no pide nada a turnos ni a las webs (RF-21) y lo que escribe nunca queda pendiente de envío (RF-11).
 *
 * Una pasada ([unificar]), de a una por vez:
 * 1. **Restos**: lo que todavía está a nombre de un registro ya absorbido (una pantalla vieja siguió escribiendo con su id)
 *    pasa al registro que quedó ([destinoDe]).
 * 2. **Satélites**: los médicos que tienen un satélite en su lista también tienen al principal (RF-24).
 * 3. **Plan**: arma la entrada de [planDeUnion] con todos los registros (de cualquier médico, RF-20) y lo aplica, cada acción
 *    en su propia transacción (RF-14): [PacientesRepository.absorber] o marcar el satélite. Los registros en [enUso] no se
 *    tocan (RF-30): quedan para la pasada siguiente, como lo que falle.
 *
 * @param especialidadesConApi las HC con API: sus datos sin enviar y sin ficha frenan la unión del registro (RF-10b).
 */
class UnificadorDePacientes(
    private val db: Salud360Db,
    private val pacientes: PacientesRepository,
    private val enUso: PacientesEnUso,
    private val especialidadesConApi: Set<String>,
) {
    private val log = Logger.withTag("UnificadorDePacientes")
    private val q get() = db.pacientesQueries
    private val candado = Mutex()

    suspend fun unificar(): ResultadoDeUnificacion = candado.withLock {
        val repuntados = barrerRestos()
        completarListasConSatelites()
        var absorbidos = 0
        var satelites = 0
        var omitidos = 0
        for (accion in planDeUnion(registrosParaUnir(), enUso.ocupados)) {
            val destino = when (accion) {
                is Absorber -> accion.destino
                is Satelite -> accion.principal
            }
            if (enUso.ocupado(accion.origen) || enUso.ocupado(destino)) {
                omitidos++
                continue
            }
            try {
                when (accion) {
                    is Absorber -> pacientes.absorber(accion.origen, accion.destino).also { absorbidos++ }
                    is Satelite -> if (marcarSatelite(accion.origen, accion.principal)) satelites++ else omitidos++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Todo o nada (RF-14): esa acción no dejó nada a medias y se vuelve a intentar en la pasada siguiente.
                log.w { "no se pudo unir ${accion.origen} con $destino: ${e.message}" }
                omitidos++
            }
        }
        ResultadoDeUnificacion(absorbidos, satelites, repuntados, omitidos)
    }

    /** El registro que quedó de [id]: sigue las marcas `unido_a` (RF-9b). Si [id] no se absorbió, él mismo. */
    suspend fun destinoDe(id: Id): Id = destinoDeUnion(q, id)

    // ---------- 1. Restos ----------

    private suspend fun barrerRestos(): Int {
        var repuntados = 0
        for (fila in q.absorbidosConRestos().lista { it }) {
            val origen = fila.paciente_id
            val destino = destinoDe(origen)
            if (destino == origen || enUso.ocupado(origen) || enUso.ocupado(destino)) continue
            if (q.pacientePorId(destino).uno { it } == null) continue
            try {
                pacientes.absorber(origen, destino)
                renovarMarca(origen)
                repuntados++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                log.w { "no se pudieron pasar los restos de $origen a $destino: ${e.message}" }
            }
        }
        return repuntados
    }

    /**
     * Lo que [PacientesRepository.absorber] dejó con el absorbido a propósito (un dato con otro valor en el que quedó) no es un
     * resto: la marca `unido_a` pasa a ser posterior, así la pasada siguiente no lo vuelve a mirar.
     */
    private suspend fun renovarMarca(origen: Id) {
        val filas = q.extrasDePacienteTodas(origen).lista { it }
        val marca = filas.firstOrNull { it.especialidad == EXTRA_UNION && it.clave == EXTRA_UNIDO_A && it.deleted == 0L } ?: return
        val sello = maxOf(ahoraMillis(), filas.maxOf { it.updated_at })
        if (sello > marca.updated_at) q.upsertPacienteExtra(marca.copy(updated_at = sello, dirty = 0L))
    }

    // ---------- 2. Satélites ----------

    /** Un médico con el satélite en su lista y sin vínculo con el principal recibe ese vínculo tal cual (RF-24). */
    private suspend fun completarListasConSatelites() {
        for (s in q.satelites().lista { it }) {
            val principal = s.valor
            if (q.pacientePorId(principal).uno { it } == null) continue
            val delPrincipal = q.vinculosDePaciente(principal).lista { it.medico_id }.toSet()
            val faltan = q.vinculosDePaciente(s.paciente_id).lista { it.toModel() }.filter { it.medicoId !in delPrincipal }
            if (faltan.isEmpty()) continue
            val ahora = ahoraMillis()
            db.transaction { faltan.forEach { q.upsertMedicoPaciente(it.copy(pacienteId = principal).toRow(ahora, dirty = false)) } }
        }
    }

    /**
     * [origen] queda como satélite de [principal] (RF-15): con sus datos, su ficha y lo suyo, oculto en las listas. Los vínculos
     * con médicos del satélite se suman al principal como al absorber ([fusionarVinculos]: activo o bloqueado si lo estaba en
     * cualquiera, D9). Nada queda `dirty` que no lo estuviera. false si alguno de los dos ya no está.
     */
    private suspend fun marcarSatelite(origen: Id, principal: Id): Boolean {
        var hecho = false
        db.transaction {
            if (q.pacientePorId(origen).uno { it } == null || q.pacientePorId(principal).uno { it } == null) return@transaction
            val ahora = ahoraMillis()
            q.upsertPacienteExtra(PacienteExtra(origen, EXTRA_UNION, EXTRA_GEMELA_DE, principal).toRow(ahora, dirty = false))
            val delPrincipal = q.vinculosDePaciente(principal).lista { it }
            val antes = delPrincipal.associate { it.medico_id to it.toModel() }
            val sucios = delPrincipal.filter { it.dirty != 0L }.map { it.medico_id }.toSet()
            fusionarVinculos(q.vinculosDePaciente(origen).lista { it.toModel() }, antes.values.toList(), principal)
                .filter { antes[it.medicoId] != it }
                .forEach { q.upsertMedicoPaciente(it.toRow(ahora, dirty = it.medicoId in sucios)) }
            hecho = true
        }
        return hecho
    }

    // ---------- 3. Entrada del plan ----------

    private suspend fun registrosParaUnir(): List<RegistroParaUnir> {
        val extras = q.extrasParaUnir().lista { it }
        val fichas = extras.filter { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }
            .groupBy { it.paciente_id }.mapValues { (_, filas) -> filas.associate { it.especialidad to it.valor } }
        val numeros = extras.filter { it.especialidad == AgendaTurnosOnline.EXTRA_TURNOS && it.clave == AgendaTurnosOnline.EXTRA_TOBB_ID }
            .associate { it.paciente_id to it.valor.toLongOrNull() }
        val gemelas = extras.filter { it.especialidad == EXTRA_UNION && it.clave == EXTRA_GEMELA_DE }.associate { it.paciente_id to it.valor }
        val sucios = q.datosDeHcSucios().lista { it }.groupBy({ it.paciente_id }, { it.especialidad.orEmpty() })
        return q.pacientes().lista { it }.map { p ->
            val suyas = fichas[p.id].orEmpty()
            RegistroParaUnir(
                id = p.id,
                dni = p.dni,
                nombre = p.nombre,
                apellido = p.apellido,
                fechaNacimiento = p.fecha_nacimiento,
                sexo = p.sexo,
                numeroTurnos = numeroDeTurnosDelId(p.id) ?: numeros[p.id],
                fichas = suyas,
                updatedAt = p.updated_at,
                gemelaDe = gemelas[p.id],
                pendienteDeTurnos = p.dirty != 0L,
                datosDeHcSinFicha = sucios[p.id].orEmpty().any { sinFicha(it, suyas) },
            )
        }
    }

    /** Datos sin enviar de [especialidad] ('' = de una HC que no se sabe) que no tienen ficha en [fichas] (RF-10b). */
    private fun sinFicha(especialidad: String, fichas: Map<String, String>): Boolean {
        if (especialidad.isEmpty()) return especialidadesConApi.any { it !in fichas }
        val codigo = normalizarCodigoHc(especialidad) ?: especialidad
        return codigo in especialidadesConApi && codigo !in fichas
    }
}
