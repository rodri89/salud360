package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoLista
import com.salud360.core.data.flujoUno
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.valorDeLaColaPara
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.Paciente_extra as PacienteExtraRow
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Cartera de pacientes. Un paciente es único por DNI en todo el sistema y se vincula a uno o
 * más médicos (reemplaza a las tablas `medico_pacientes` de cada proyecto).
 */
class PacientesRepository(private val db: Salud360Db) {
    private val q get() = db.pacientesQueries

    fun observar(id: Id): Flow<Paciente?> = q.pacientePorId(id).flujoUno { it.toModel() }
    /** Fichas de varios pacientes (por ejemplo, los de los turnos del día) para mostrar afiliado, plan, etc. */
    fun observarPorIds(ids: List<Id>): Flow<List<Paciente>> =
        if (ids.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList()) else q.pacientesPorIds(ids).flujoLista { it.toModel() }
    suspend fun porId(id: Id): Paciente? = q.pacientePorId(id).uno { it.toModel() }
    suspend fun porDni(dni: String): Paciente? = q.pacientePorDni(dni.trim()).uno { it.toModel() }

    /** La cartera del médico como se muestra: sin satélites (spec 009, fichas gemelas). */
    fun observarDeMedico(medicoId: Id): Flow<List<Paciente>> = q.pacientesVisiblesDeMedico(medicoId).flujoLista { it.toModel() }
    fun observarTodos(): Flow<List<Paciente>> = q.pacientes().flujoLista { it.toModel() }

    /**
     * Página del listado (los primeros `limite`, ordenados por apellido) con filtro por DNI (prefijo del DNI normalizado:
     * con o sin puntos, spec 009 RF-23) o apellido/nombre (contiene) resuelto en SQL, sin satélites (RF-22). `medicoId`
     * null = todos (administrador). Reactivo: se vuelve a emitir al cambiar la base.
     */
    fun observarPagina(medicoId: Id?, texto: String, limite: Long): Flow<List<Paciente>> {
        val f = filtroDeBusqueda(texto)
        return if (medicoId != null) q.pacientesDeMedicoPagina(medicoId, f.texto, f.qDni, f.qDoc, limite).flujoLista { it.toModel() }
        else q.pacientesPagina(f.texto, f.qDni, f.qDoc, limite).flujoLista { it.toModel() }
    }

    /** Total de pacientes que cumplen el mismo filtro que [observarPagina]. */
    fun observarTotal(medicoId: Id?, texto: String): Flow<Long> {
        val f = filtroDeBusqueda(texto)
        val flujo = if (medicoId != null) q.contarPacientesDeMedico(medicoId, f.texto, f.qDni, f.qDoc).flujoUno { it }
        else q.contarPacientes(f.texto, f.qDni, f.qDoc).flujoUno { it }
        return flujo.map { it ?: 0L }
    }
    fun observarPendientesActivacion(): Flow<List<Paciente>> = q.pacientesPendientesActivacion().flujoLista { it.toModel() }

    /** Búsqueda por DNI (prefijo, con o sin puntos) o por apellido/nombre (contiene), como `pacienteConsultar` de las apps. */
    suspend fun buscar(texto: String, medicoId: Id? = null, limite: Long = 50): List<Paciente> {
        val f = filtroDeBusqueda(texto)
        if (f.vacia) return if (medicoId != null) q.pacientesVisiblesDeMedico(medicoId).lista { it.toModel() }.take(limite.toInt()) else emptyList()
        return if (medicoId != null) q.buscarPacientesDeMedico(medicoId, f.texto, f.qDni, f.qDoc, limite).lista { it.toModel() }
        else q.buscarPacientes(f.texto, f.qDni, f.qDoc, limite).lista { it.toModel() }
    }

    /**
     * Alta o actualización. Si ya existe otro paciente con el mismo DNI se reutiliza (comportamiento de
     * `altaPacienteMedicoSecretaria`): se lo vincula al médico indicado y se devuelve **su** ficha, sin pisarla con
     * lo que se escribió. Quien llama distingue ese caso porque el id devuelto es distinto del que se pasó.
     */
    suspend fun guardar(paciente: Paciente, vincularA: Id? = null): Paciente {
        val existente = if (paciente.dni.isNotBlank()) porDni(paciente.dni) else null
        if (existente != null && existente.id != paciente.id) {
            if (vincularA != null) vincular(vincularA, existente.id)
            return existente
        }
        val normalizado = paciente.copy(
            nombre = paciente.nombre.trim().uppercase(),
            apellido = paciente.apellido.trim().uppercase(),
            dni = paciente.dni.trim(),
            nota = paciente.nota.trim(),
        )
        db.transaction {
            q.upsertPaciente(normalizado.toRow(ahoraMillis()))
            if (vincularA != null) {
                q.upsertMedicoPaciente(MedicoPaciente(vincularA, normalizado.id).toRow(ahoraMillis()))
            }
        }
        return normalizado
    }

    /**
     * Reemplaza la ficha local `idLocal` por la que turnos tiene para ese DNI ([remoto], id `tobb-p<N>`), sin dejar dos
     * filas con el mismo DNI (spec 009 RF-7). En una sola transacción:
     * - la ficha `remoto.id` queda con los datos de turnos, sin pisar con vacíos lo que ya había (ver [fusionarFicha]),
     *   y sin `dirty`: su dueño es turnos;
     * - todo lo que apuntaba a `idLocal` pasa a `remoto.id` como en [absorber] (vínculos con médicos con [fusionarVinculos],
     *   bloqueado si lo estaba en cualquiera, D9; `paciente_extra`; turnos, recetas y todo lo de las HC), con una diferencia:
     *   si las dos tienen fichas distintas de una misma HC queda la que ya tenía el id de turnos y la otra se conserva con la
     *   ficha local absorbida (el alta no puede esperar a decidir fichas gemelas);
     * - la ficha local sobrante se marca borrada, sin `dirty`, con `unido_a` = `remoto.id`.
     *
     * Es idempotente y sirve aunque la ficha de turnos ya estuviera en el dispositivo (la sincronizó otra pantalla antes)
     * o aunque la local ya no exista. Devuelve la ficha que quedó.
     */
    suspend fun reemplazarPorRemoto(idLocal: Id, remoto: Paciente): Paciente {
        val ahora = ahoraMillis()
        var ficha = remoto
        db.transaction {
            val mismo = idLocal == remoto.id
            val local = if (mismo) null else q.pacientePorId(idLocal).uno { it.toModel() }
            val previa = q.pacientePorId(remoto.id).uno { it.toModel() } ?: local
            ficha = fusionarFicha(previa, remoto)
            q.upsertPaciente(ficha.toRow(ahora, dirty = false))
            if (mismo) return@transaction
            pasarRegistro(idLocal, remoto.id, local, ahora, conservarDirtyDeVinculos = false) {}
        }
        return ficha
    }

    /**
     * Une el registro [origen] al [destino] (spec 009, RF-8, RF-8b, RF-9, RF-11, RF-24), todo o nada (RF-14):
     * - [destino] conserva su id, su DNI y sus datos; los vacíos se completan con los de [origen] ([unirFichas]);
     * - todo lo que apuntaba a [origen] pasa a [destino]: vínculos con médicos ([fusionarVinculos]), cada `paciente_extra`
     *   (vínculo con cada ficha, ficha elegida por médico, marcas como la de la 104 RF-75b, colas de envío), turnos, recetas
     *   y todo lo de las HC; las marcas de otros registros que lo nombran (`unido_a`, `gemela_de`, ficha elegida) también;
     * - [origen] queda `deleted = 1` con `unido_a` = [destino].
     *
     * Nada nuevo queda `dirty` y lo pendiente sigue pendiente (las filas se mueven con su `dirty`). Si [origen] ya no está (se
     * absorbió antes) solo repunta los restos que todavía lo nombran. Lanza [FichasDistintasAlUnir] (sin tocar nada) si los dos
     * tienen fichas distintas de una misma HC: eso no se absorbe, es una ficha gemela (RF-15). Lanza
     * [IllegalArgumentException] si [destino] no está. Devuelve el registro que queda.
     */
    suspend fun absorber(origen: Id, destino: Id): Paciente = absorber(origen, destino) {}

    /** [absorber] con [aMitad], que se llama con todo repuntado y antes de dar de baja al absorbido (tests de RF-14). */
    internal suspend fun absorber(origen: Id, destino: Id, aMitad: () -> Unit): Paciente {
        require(origen != destino) { "no se puede unir $origen consigo mismo" }
        var queda: Paciente? = null
        db.transaction {
            val fila = q.pacientePorId(destino).uno { it } ?: throw IllegalArgumentException("no está el registro $destino")
            val actual = fila.toModel()
            val absorbido = q.pacientePorId(origen).uno { it.toModel() }
            val chocan = fichasQueChocan(origen, destino)
            if (chocan.isNotEmpty()) throw FichasDistintasAlUnir(origen, destino, chocan)
            val unida = if (absorbido == null) actual else unirFichas(actual, listOf(absorbido))
            if (unida != actual) q.upsertPaciente(unida.toRow(fila.updated_at, dirty = fila.dirty != 0L))
            pasarRegistro(origen, destino, absorbido, ahoraMillis(), conservarDirtyDeVinculos = true, aMitad)
            queda = unida
        }
        return checkNotNull(queda)
    }

    /** HC en las que [origen] y [destino] tienen vínculos vigentes con fichas distintas. */
    private suspend fun fichasQueChocan(origen: Id, destino: Id): Set<String> {
        fun fichas(filas: List<PacienteExtraRow>) =
            filas.filter { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID && it.deleted == 0L }.associate { it.especialidad to it.valor }
        val delDestino = fichas(q.extrasDePacienteTodas(destino).lista { it })
        return fichas(q.extrasDePacienteTodas(origen).lista { it }).filter { (esp, ficha) -> delDestino[esp].let { it != null && it != ficha } }.keys
    }

    /**
     * Pasa a [destino] todo lo que apunta a [origen] y, si [absorbido] estaba, lo da de baja con `unido_a`. Corre dentro de
     * la transacción de quien llama. Los vínculos con médicos conservan su `dirty` si [conservarDirtyDeVinculos].
     */
    private suspend fun pasarRegistro(
        origen: Id, destino: Id, absorbido: Paciente?, ahora: Long, conservarDirtyDeVinculos: Boolean, aMitad: () -> Unit,
    ) {
        val deOrigen = q.vinculosDePaciente(origen).lista { it }
        if (deOrigen.isNotEmpty()) {
            val deDestino = q.vinculosDePaciente(destino).lista { it }
            val sucios = (deOrigen + deDestino).filter { it.dirty != 0L }.map { it.medico_id }.toSet()
            fusionarVinculos(deOrigen.map { it.toModel() }, deDestino.map { it.toModel() }, destino).forEach {
                q.upsertMedicoPaciente(it.toRow(ahora, dirty = conservarDirtyDeVinculos && it.medicoId in sucios))
            }
        }
        q.borrarVinculosDePaciente(origen)
        pasarExtras(origen, destino)
        q.repuntarTurnosDePaciente(destino, origen)
        q.repuntarRecetasDePaciente(destino, origen)
        q.repuntarConsultasDePaciente(destino, origen)
        q.repuntarAntecedentesDePaciente(destino, origen)
        q.repuntarRegistrosDePaciente(destino, origen)
        q.repuntarLaboratoriosDePaciente(destino, origen)
        q.repuntarArchivosDePaciente(destino, origen)
        q.repuntarPendientesDePaciente(destino, origen)
        q.repuntarVacunasDePaciente(destino, origen)
        pasarAntecedentesComoLaWeb(origen, destino)
        q.repuntarReferenciasDeUnion(destino, origen)
        aMitad()
        if (absorbido != null) {
            q.upsertPaciente(absorbido.toRow(ahora, deleted = true, dirty = false))
            q.upsertPacienteExtra(PacienteExtra(origen, EXTRA_UNION, EXTRA_UNIDO_A, destino).toRow(ahora, dirty = false))
        }
    }

    /**
     * Spec 011 (corrección; RF-44, RF-48, RF-59): los ítems, las fichas de familiares y los avisos para copiar de [origen] pasan a
     * [destino]. Si los dos tenían la copia de la misma ficha de la web (mismo id remoto), queda una sola: la que tiene cambios sin
     * enviar (RF-48) o, si ninguna, la del que queda (la vigente y la propia de la misma ficha son dos filas y se conservan). Si las dos
     * tienen cambios sin enviar, se juntan campo por campo y en el mismo campo gana la del que queda: no se pierde ninguno. Así «Nuevo ítem» encuentra el ítem de la consulta y no crea otro (RF-27).
     */
    private suspend fun pasarAntecedentesComoLaWeb(origen: Id, destino: Id) {
        val fq = db.fichasAntecedentesQueries
        val delDestino = fq.fichasDelPacienteTodas(destino).lista { it }.map { it.id }.toSet()
        fq.repuntarFichasDePaciente(destino, origen)
        fq.repuntarAvisosDePaciente(destino, origen)
        fq.fichasDelPacienteTodas(destino).lista { it }
            .filter { it.remoto_id.isNotEmpty() && it.deleted == 0L }
            .groupBy { listOf(it.especialidad, it.categoria, it.rol, it.remoto_id) }.values
            .filter { it.size > 1 }
            .forEach { iguales ->
                val pendientes = iguales.filter { it.dirty != 0L }.sortedByDescending { it.id in delDestino }
                if (pendientes.size > 1) {
                    // Las dos con cambios sin enviar: se juntan campo por campo; en el mismo campo gana la del que queda (va primera).
                    val juntas = pendientes.map { it.toModel() }.reduce { base, otra ->
                        val nuevos = otra.tocados - base.tocados
                        base.copy(campos = base.campos + otra.campos.filterKeys { it in nuevos }, tocados = base.tocados + nuevos)
                    }
                    fq.upsertFichaAntecedente(juntas.toRow(ahoraMillis(), dirty = true))
                    iguales.filter { it.id != juntas.id }.forEach { fq.eliminarFicha(it.id) }
                    return@forEach
                }
                val queda = pendientes.firstOrNull() ?: iguales.firstOrNull { it.id in delDestino } ?: iguales.first()
                iguales.filter { it.id != queda.id }.forEach { fq.eliminarFicha(it.id) }
            }
    }

    /**
     * Cada `paciente_extra` de [origen] pasa a [destino] con su valor, su `updated_at`, su baja y su `dirty`, salvo que
     * [destino] ya tenga uno vigente con esa clave: si es igual (o el de [origen] estaba dado de baja) el de [origen] sobra
     * (si estaba pendiente, el de [destino] queda pendiente); si es distinto queda el de [destino] y el de [origen] se
     * conserva con él (nada se borra). Las marcas de la unión del propio [origen] (`unido_a`, `gemela_de`) no se pasan. Un
     * envío de la cola de odontología pasa con [destino] también dentro de su JSON (si no, se mandaría a nombre del absorbido).
     */
    private suspend fun pasarExtras(origen: Id, destino: Id) {
        for (deOrigen in q.extrasDePacienteTodas(origen).lista { it }) {
            if (deOrigen.especialidad == EXTRA_UNION && (deOrigen.clave == EXTRA_UNIDO_A || deOrigen.clave == EXTRA_GEMELA_DE)) continue
            val fila = if (deOrigen.especialidad != OdontologiaRepository.ESPECIALIDAD) deOrigen
            else deOrigen.copy(valor = valorDeLaColaPara(deOrigen.clave, deOrigen.valor, destino))
            val delDestino = q.extraPorClave(destino, fila.especialidad, fila.clave).uno { it }
            when {
                delDestino == null || (delDestino.deleted != 0L && fila.deleted == 0L) -> {
                    q.upsertPacienteExtra(fila.copy(paciente_id = destino))
                    q.borrarPacienteExtra(origen, fila.especialidad, fila.clave)
                }
                delDestino.deleted != 0L || fila.deleted != 0L || delDestino.valor == fila.valor -> {
                    if (fila.dirty != 0L && fila.deleted == 0L && delDestino.dirty == 0L) q.upsertPacienteExtra(delDestino.copy(dirty = 1L))
                    q.borrarPacienteExtra(origen, fila.especialidad, fila.clave)
                }
                else -> Unit
            }
        }
    }

    suspend fun vincular(medicoId: Id, pacienteId: Id) {
        val actual = q.vinculo(medicoId, pacienteId).uno { it.toModel() }
        if (actual == null || !actual.activo) q.upsertMedicoPaciente(MedicoPaciente(medicoId, pacienteId).toRow(ahoraMillis()))
    }

    suspend fun bloquear(medicoId: Id, pacienteId: Id, bloqueado: Boolean) {
        val actual = q.vinculo(medicoId, pacienteId).uno { it.toModel() } ?: MedicoPaciente(medicoId, pacienteId)
        q.upsertMedicoPaciente(actual.copy(bloqueado = bloqueado).toRow(ahoraMillis()))
    }

    suspend fun desvincular(medicoId: Id, pacienteId: Id) {
        val actual = q.vinculo(medicoId, pacienteId).uno { it.toModel() } ?: return
        q.upsertMedicoPaciente(actual.copy(activo = false).toRow(ahoraMillis()))
    }

    suspend fun vinculosDe(pacienteId: Id): List<MedicoPaciente> = q.vinculosDePaciente(pacienteId).lista { it.toModel() }

    suspend fun activar(pacienteId: Id) {
        val p = porId(pacienteId) ?: return
        q.upsertPaciente(p.copy(activo = true).toRow(ahoraMillis()))
    }

    suspend fun eliminar(pacienteId: Id) {
        val p = porId(pacienteId) ?: return
        q.upsertPaciente(p.toRow(ahoraMillis(), deleted = true))
    }

    // ---- datos extra por especialidad ----

    fun observarExtras(pacienteId: Id, especialidad: String): Flow<Map<String, String>> =
        q.extrasDePaciente(pacienteId, especialidad).flujoLista { it.toModel() }.map { lista -> lista.associate { it.clave to it.valor } }

    /** Las mismas filas que [observarExtras], enteras: la lectura de la HC general reconoce las suyas por clave. */
    fun observarFilasExtra(pacienteId: Id, especialidad: String): Flow<List<PacienteExtra>> =
        q.extrasDePaciente(pacienteId, especialidad).flujoLista { it.toModel() }

    suspend fun guardarExtra(pacienteId: Id, especialidad: String, clave: String, valor: String) {
        q.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, clave, valor).toRow(ahoraMillis()))
    }
}

/**
 * Prefijo del documento tal cual (`:qDoc` de `Pacientes.sq`): solo si el texto tiene algo más que dígitos, puntos y
 * espacios (un documento con letras se sigue encontrando como hoy). Con dígitos solos se busca por `qDni`, nunca así: «0»
 * no tiene que traer a nadie por DNI (RF-23b).
 */
private val FiltroDeBusqueda.qDoc: String
    get() = if (texto.all { it.isDigit() || it == '.' || it.isWhitespace() }) "" else texto

/** Los dos registros tienen fichas distintas de las HC [especialidades]: no se absorben (spec 009, RF-15: fichas gemelas). */
class FichasDistintasAlUnir(origen: Id, destino: Id, val especialidades: Set<String>) :
    IllegalStateException("$origen y $destino tienen fichas distintas en ${especialidades.sorted().joinToString()}")
