package com.salud360.core.data.repos

import com.salud360.core.model.Id
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Pacientes que no se pueden unir ahora (spec 009, RF-30): con una consulta abierta en pantalla en este dispositivo o con un
 * envío a la web en curso. Solo en memoria. Cada uso se marca y se desmarca: un paciente sigue ocupado mientras le quede
 * algún uso (la pantalla y el envío pueden coincidir).
 *
 * [marcar] y [desmarcar] no suspenden (una pantalla desmarca al cerrarse). El unificador mira [ocupado] justo antes de cada
 * unión; lo que se escriba con un id ya absorbido en el instante entre esa mirada y la unión lo repunta la pasada siguiente.
 */
class PacientesEnUso {
    private val usos = MutableStateFlow<Map<Id, Int>>(emptyMap())

    /** Los ocupados ahora. */
    val ocupados: Set<Id> get() = usos.value.keys

    fun ocupado(id: Id): Boolean = id in usos.value

    fun marcar(id: Id) = usos.update { it + (id to (it[id] ?: 0) + 1) }

    fun desmarcar(id: Id) = usos.update { actual ->
        when (val n = actual[id] ?: 0) {
            0 -> actual
            1 -> actual - id
            else -> actual + (id to n - 1)
        }
    }

    /** Corre [bloque] con [id] marcado (null: sin marcar nada) y lo desmarca al terminar, también si falla o se cancela. */
    suspend fun <T> durante(id: Id?, bloque: suspend () -> T): T {
        if (id == null) return bloque()
        marcar(id)
        try {
            return bloque()
        } finally {
            desmarcar(id)
        }
    }
}
