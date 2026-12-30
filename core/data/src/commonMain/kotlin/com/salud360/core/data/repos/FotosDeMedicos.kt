package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoUno
import com.salud360.core.data.medico.DescargaDeFoto
import com.salud360.core.data.medico.EstadoDeFoto
import com.salud360.core.data.medico.debeReintentar
import com.salud360.core.data.medico.estadoDeLaFoto
import com.salud360.core.data.medico.hayQuePedir
import com.salud360.core.data.network.RespuestaDeBytes
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Spec 013 (plan §6.2; RF-2, RF-3, RF-13, RF-13b, RF-13c, RF-14, RF-16): la foto de cada médico para mostrar. La versión sale
 * de la copia del dispositivo (`medico.foto`): si cambia, la foto cambia sin reabrir la app. Las fotos se recuerdan **en
 * memoria y por versión** (nunca en disco, RF-16): la misma versión se pide una sola vez; un fallo se vuelve a pedir pasados
 * 5 minutos o con [invalidar]; [vaciar] borra todo al cerrar sesión. El pedido es el público de turnos, sin credenciales,
 * con la versión en `v=` (codificada), así ninguna caché devuelve una anterior.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FotosDeMedicos(
    private val db: Salud360Db,
    private val cliente: TurnosOnlineClient,
    private val ahora: () -> Long = { ahoraMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private class Recordada(val descarga: DescargaDeFoto, val en: Long)

    private val memoria = MutableStateFlow<Map<String, Recordada>>(emptyMap())
    private val candado = Mutex()
    private val enCurso = mutableMapOf<String, Deferred<Unit>>()

    /** La foto de [medicoId] según la versión guardada; cambia si cambia la versión o la memoria. */
    fun observar(medicoId: Id): Flow<EstadoDeFoto> {
        val numero = TobbIds.numero(medicoId)?.takeIf { TobbIds.esTobb(medicoId) } ?: return flowOf(EstadoDeFoto.SinFoto)
        return db.authQueries.medicoPorId(medicoId).flujoUno { it.foto }
            .distinctUntilChanged()
            .flatMapLatest<String?, EstadoDeFoto> { version ->
                if (version == null || !hayQuePedir(version)) flowOf(EstadoDeFoto.SinFoto)
                else memoria.map { it[version] }.distinctUntilChanged().transform { recordada ->
                    val vigente = recordada?.takeIf { esVigente(it) }
                    emit(estadoDeLaFoto(version, vigente?.descarga))
                    if (vigente == null) pedir(numero, version)
                }
            }
    }

    /** RF-13b: la próxima vez que se dibuje, se vuelve a pedir esa versión (por ejemplo, después de una lectura de turnos). */
    fun invalidar(version: String) {
        memoria.update { it - version }
    }

    /**
     * RF-13b, tercer caso: una lectura de turnos (catálogo o inicio de sesión) volvió a informar [version]. Si su descarga
     * había fallado, se olvida el fallo y se reintenta la próxima vez que se dibuje; lo que ya se descargó no se toca (sin
     * descargas de más).
     */
    fun invalidarSiFallo(version: String) {
        memoria.update { m -> if (m[version]?.descarga?.let { it !is DescargaDeFoto.Bytes } == true) m - version else m }
    }

    /** RF-13c: al cerrar sesión. */
    fun vaciar() {
        memoria.value = emptyMap()
    }

    /** Lo descargado (también una imagen que no se dibuja, RF-3) vale hasta que cambie la versión; un fallo, 5 minutos. */
    private fun esVigente(r: Recordada): Boolean = r.descarga is DescargaDeFoto.Bytes || !debeReintentar(r.en, ahora())

    /** Una descarga a la vez por versión; si ya hay una vigente cuando le toca, no pide nada. */
    private suspend fun pedir(numero: Long, version: String) {
        val descarga = candado.withLock {
            memoria.value[version]?.takeIf { esVigente(it) }?.let { return }
            enCurso.getOrPut(version) { scope.async { descargar(numero, version) } }
        }
        descarga.await()
    }

    private suspend fun descargar(numero: Long, version: String) {
        val d = when (val r = cliente.publicoBytes("medicos/$numero/foto", mapOf("v" to version))) {
            is RespuestaDeBytes.Bytes -> DescargaDeFoto.Bytes(r.bytes)
            is RespuestaDeBytes.Fallo -> if (r.codigo == "sin_foto") DescargaDeFoto.SinFoto else DescargaDeFoto.Fallo
        }
        candado.withLock {
            memoria.update { it + (version to Recordada(d, ahora())) }
            enCurso.remove(version)
        }
    }
}
