package com.salud360.core.data.repos

import com.salud360.core.data.admin.esRutaNoEncontrada
import com.salud360.core.data.consultorio.IconoValidado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.validarIcono
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.medico.AVISO_TURNOS_SIN_EL_PEDIDO_FOTO
import com.salud360.core.data.medico.avisoFotoGuardada
import com.salud360.core.data.medico.avisoFotoQuitada
import com.salud360.core.data.medico.versionDeFoto
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class AccionDeFoto { SUBIR, QUITAR }

/** El resultado de subir o quitar la foto de [medicoId], para mostrar donde esté el administrador (RF-11). */
data class AvisoDeFoto(val medicoId: Id, val accion: AccionDeFoto, val ok: Boolean, val texto: String)

/**
 * Spec 013 (plan §6.3; RF-6 a RF-9, RF-11, RF-11b, RF-18 a RF-20): subir y quitar la foto del médico en turnos (su dueño).
 * Todo corre en un scope propio: cerrar la tarjeta o salir de la pantalla no corta el pedido, y el resultado sale por
 * [avisos]. La copia cambia recién con la respuesta, con `guardarFotoMedico` (sin `dirty`, sin tocar nada más), también si
 * el médico ya está inactivo, y la memoria de fotos olvida esa versión para pedirla de nuevo.
 */
class FotoDelMedico(
    private val db: Salud360Db,
    private val turnos: TurnosOnlineClient,
    private val fotos: FotosDeMedicos,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _avisos = MutableSharedFlow<AvisoDeFoto>(extraBufferCapacity = 16)
    val avisos: SharedFlow<AvisoDeFoto> = _avisos

    /** RF-4 a RF-7: valida como el ícono de la 010; una imagen inválida no se manda. */
    fun subir(medicoId: Id, nombre: String, bytes: ByteArray): Deferred<AvisoDeFoto> = lanzar(medicoId, AccionDeFoto.SUBIR) { n ->
        val validado = validarIcono(bytes)
        if (validado is IconoValidado.Invalido) return@lanzar AvisoDeFoto(medicoId, AccionDeFoto.SUBIR, ok = false, texto = validado.motivo.texto)
        aplicar(medicoId, turnos.tobbMultipart("medicos/$n/foto", "foto", nombre, bytes))
        AvisoDeFoto(medicoId, AccionDeFoto.SUBIR, ok = true, texto = avisoFotoGuardada(nombreDe(medicoId)))
    }

    /** RF-8: turnos vuelve a la imagen por defecto; con la respuesta, la copia queda «sin foto». */
    fun quitar(medicoId: Id): Deferred<AvisoDeFoto> = lanzar(medicoId, AccionDeFoto.QUITAR) { n ->
        aplicar(medicoId, turnos.tobbDelete("medicos/$n/foto"))
        AvisoDeFoto(medicoId, AccionDeFoto.QUITAR, ok = true, texto = avisoFotoQuitada(nombreDe(medicoId)))
    }

    private fun lanzar(medicoId: Id, accion: AccionDeFoto, pedido: suspend (Long) -> AvisoDeFoto): Deferred<AvisoDeFoto> = scope.async {
        val aviso = try {
            val n = TobbIds.numero(medicoId)?.takeIf { TobbIds.esTobb(medicoId) }
                ?: throw TobbException(400, "medico", "El médico $medicoId no pertenece a turnosonlinebb")
            pedido(n)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            avisoDeRechazo(medicoId, accion, e)
        }
        _avisos.emit(aviso)
        aviso
    }

    /** La versión que confirmó turnos (`{medico: {id, foto}}`), con su propia consulta; la memoria la vuelve a pedir. */
    private suspend fun aplicar(medicoId: Id, respuesta: JsonObject) {
        val medico = respuesta["medico"] as? JsonObject ?: throw TobbException(500, "respuesta", "turnosonlinebb respondió sin el médico")
        val version = versionDeFoto((medico["foto"] as? JsonPrimitive)?.contentOrNull, campoPresente = true, guardada = null) ?: return
        // En transacción, como `AdminRepository.guardarMedico`: no se mezcla con una tarjeta que se está guardando.
        db.transaction { db.authQueries.guardarFotoMedico(version, medicoId) }
        fotos.invalidar(version)
    }

    private suspend fun nombreDe(medicoId: Id): String =
        db.authQueries.medicoPorId(medicoId).uno { it.toModel() }?.let { "${it.nombre} ${it.apellido}".trim() } ?: medicoId

    private suspend fun avisoDeRechazo(medicoId: Id, accion: AccionDeFoto, e: Throwable): AvisoDeFoto {
        val t = e as? TobbException
        val motivo = when {
            t == null -> null
            t.status == 413 -> MotivoDeIcono.GRANDE
            else -> MotivoDeIcono.porCodigo(t.codigo)
        }
        val texto = when {
            esRutaNoEncontrada(e) -> AVISO_TURNOS_SIN_EL_PEDIDO_FOTO
            t == null -> "Turnos no pudo guardar la foto: ${e.message ?: "error"}"
            t.status == 0 || t.codigo == "red" -> "Sin conexión con turnos: no se cambió nada"
            motivo != null -> motivo.texto
            t.codigo == "sin_permiso" -> "Solo el administrador puede cambiar la foto"
            t.codigo == "medico_no_encontrado" -> "El médico «${nombreDe(medicoId)}» ya no existe en turnos"
            else -> "Turnos no pudo guardar la foto: ${t.message?.trim()?.ifEmpty { null } ?: "error ${t.status}"}"
        }
        return AvisoDeFoto(medicoId, accion, ok = false, texto = texto)
    }
}
