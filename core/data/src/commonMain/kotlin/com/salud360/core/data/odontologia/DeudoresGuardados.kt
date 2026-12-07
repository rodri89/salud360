package com.salud360.core.data.odontologia

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.model.Id
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * El último listado de Deudores traído completo y correcto (spec 103, RF-41, RF-41b, RF-42, RF-45), en `Settings` (sin
 * migración, nada en la base ni `dirty`), con clave por servidor de odontología ([servidor], la URL del entorno) y médico:
 * nunca se muestra el de otro médico ni el de otro entorno. Solo se escribe con [guardar] (una respuesta correcta).
 */
class DeudoresGuardados(private val almacen: AlmacenDeTexto, servidor: String) {
    private val servidor = servidor.trim().trimEnd('/')

    private fun clave(medicoId: Id) = "odo_deudores_${servidor.hashCode().toUInt().toString(16)}_$medicoId"

    fun leer(medicoId: Id): ListadoDeDeudores? {
        val texto = almacen.leer(clave(medicoId)) ?: return null
        val g = runCatching { json.decodeFromString(Guardado.serializer(), texto) }.getOrNull() ?: return null
        // Se guarda también el servidor: un choque de la clave no muestra el listado de otro entorno.
        if (g.servidor != servidor || g.medicoId != medicoId) return null
        return runCatching {
            ListadoDeDeudores(
                g.deudores.map { Deudor(it.ficha, it.apellido, it.nombre, it.dni, it.telefono, it.saldo, it.fecha?.let(LocalDate::parse)) },
                g.cantidad, g.total, g.incompleta, g.actualizado,
            )
        }.getOrNull()
    }

    fun guardar(medicoId: Id, listado: ListadoDeDeudores) {
        val g = Guardado(
            servidor, medicoId,
            listado.deudores.map { GuardadoDeudor(it.fichaId, it.apellido, it.nombre, it.dni, it.telefono, it.saldo, it.fechaUltimoTrabajo?.toString()) },
            listado.cantidad, listado.total, listado.incompleta, listado.actualizado,
        )
        almacen.guardar(clave(medicoId), json.encodeToString(Guardado.serializer(), g))
    }

    @Serializable
    private data class Guardado(
        val servidor: String,
        val medicoId: String,
        val deudores: List<GuardadoDeudor>,
        val cantidad: Int,
        val total: Long,
        val incompleta: Boolean,
        val actualizado: Long,
    )

    @Serializable
    private data class GuardadoDeudor(
        val ficha: Long,
        val apellido: String,
        val nombre: String,
        val dni: String,
        val telefono: String,
        val saldo: Long,
        val fecha: String?,
    )

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
