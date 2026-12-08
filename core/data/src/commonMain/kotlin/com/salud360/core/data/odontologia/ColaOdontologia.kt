package com.salud360.core.data.odontologia

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoLista
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** Prefijo de las filas de la cola en `paciente_extra` (`odo_envio_<clave>`). No choca con las de la 102 (ficha, marcas). */
const val PREFIJO_COLA_ODONTOLOGIA = "odo_envio_"

/**
 * La cola de envíos de odontología del dispositivo (spec 104, RF-32, RF-36): un envío por fila de `paciente_extra` del
 * paciente, especialidad `odontologia`, clave `odo_envio_<clave del envío>` y el envío en JSON. Es un dato local: `dirty = 0`
 * siempre, así el motor de sincronización general no lo ve (RF-36). Sobrevive a cerrar la app; sin migración. Lo de la 101
 * (en `registro_clinico`) y lo de la 102 (la ficha y las marcas de `paciente_extra`) no se tocan.
 *
 * Los bytes de una radiografía no van acá: quedan en `ArchivoStore` y el envío lleva su id.
 */
class ColaOdontologia(private val db: Salud360Db, private val ahora: () -> Long = { ahoraMillis() }) {
    private val q get() = db.pacientesQueries

    /** Los envíos del paciente, en el orden en que se hicieron. Una fila que no se entiende se saltea (no frena a las demás). */
    suspend fun envios(pacienteId: Id): List<EnvioOdontologia> = deFilas(q.extrasDePaciente(pacienteId, ESPECIALIDAD).lista { it.toModel() })

    fun observar(pacienteId: Id): Flow<List<EnvioOdontologia>> =
        q.extrasDePaciente(pacienteId, ESPECIALIDAD).flujoLista { it.toModel() }.map(::deFilas)

    suspend fun envio(pacienteId: Id, clave: String): EnvioOdontologia? = envios(pacienteId).firstOrNull { it.clave == clave }

    /** Los pacientes que tienen algo en la cola (para el motor de envío). */
    suspend fun pacientesConEnvios(): Set<Id> =
        q.extrasConPrefijo(ESPECIALIDAD, "$PREFIJO_COLA_ODONTOLOGIA%").lista { it.toModel() }
            .filter { it.clave.startsWith(PREFIJO_COLA_ODONTOLOGIA) }.map { it.pacienteId }.toSet()

    /** Guarda (o reemplaza) [envio] tal cual. */
    suspend fun guardar(envio: EnvioOdontologia) {
        q.upsertPacienteExtra(filaDeEnvio(envio).toRow(ahora(), dirty = false))
    }

    /** Cambia el envío [clave] del paciente con [cambio]; si no está, nada. */
    suspend fun actualizar(pacienteId: Id, clave: String, cambio: (EnvioOdontologia) -> EnvioOdontologia) {
        envio(pacienteId, clave)?.let { guardar(cambio(it)) }
    }

    suspend fun quitar(pacienteId: Id, clave: String) = q.borrarPacienteExtra(pacienteId, ESPECIALIDAD, PREFIJO_COLA_ODONTOLOGIA + clave)

    /** Suma [nuevo] a la cola de su paciente con [sumarALaCola] (junta lo que no salió) y guarda solo lo que cambió. */
    suspend fun sumar(nuevo: EnvioOdontologia) {
        db.transaction {
            val antes = envios(nuevo.pacienteId)
            val despues = sumarALaCola(antes, nuevo)
            val quedan = despues.map { it.clave }.toSet()
            antes.filter { it.clave !in quedan }.forEach { quitar(it.pacienteId, it.clave) }
            despues.filter { it !in antes }.forEach { guardar(it) }
        }
    }

    private fun deFilas(filas: List<PacienteExtra>): List<EnvioOdontologia> = enviosDeExtras(filas)

    private companion object {
        const val ESPECIALIDAD = "odontologia"
    }
}

private val jsonDeLaCola = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** La fila de `paciente_extra` de un envío de la cola. */
fun filaDeEnvio(envio: EnvioOdontologia): PacienteExtra =
    PacienteExtra(envio.pacienteId, "odontologia", PREFIJO_COLA_ODONTOLOGIA + envio.clave, jsonDeLaCola.encodeToString(EnvioOdontologia.serializer(), envio))

/**
 * Los envíos que hay entre los [extras] del paciente, en orden. Una fila que no se entiende se saltea (no frena a las demás).
 * El paciente de cada envío es el de su fila, no el que dice el JSON: una fila que pasó a otro registro al unir (spec 009,
 * RF-9) es de ese registro.
 */
fun enviosDeExtras(extras: List<PacienteExtra>): List<EnvioOdontologia> =
    extras.filter { it.clave.startsWith(PREFIJO_COLA_ODONTOLOGIA) }
        .mapNotNull { fila -> runCatching { jsonDeLaCola.decodeFromString(EnvioOdontologia.serializer(), fila.valor) }.getOrNull()?.copy(pacienteId = fila.pacienteId) }
        .sortedWith(compareBy({ it.orden }, { it.clave }))

/**
 * El valor de la fila [clave] de `paciente_extra` de odontología cuando pasa al registro [pacienteId] (spec 009, RF-9): si es
 * un envío de la cola, con ese paciente en el JSON; cualquier otra fila (o una que no se entiende), tal cual.
 */
fun valorDeLaColaPara(clave: String, valor: String, pacienteId: Id): String {
    if (!clave.startsWith(PREFIJO_COLA_ODONTOLOGIA)) return valor
    val envio = runCatching { jsonDeLaCola.decodeFromString(EnvioOdontologia.serializer(), valor) }.getOrNull() ?: return valor
    return if (envio.pacienteId == pacienteId) valor else jsonDeLaCola.encodeToString(EnvioOdontologia.serializer(), envio.copy(pacienteId = pacienteId))
}
