package com.salud360.core.data.sync

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.repos.EstadoLicenciaRemoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Spec 008 (RF-20, RF-21, RF-23, RF-24): vuelve a consultar la licencia mientras la app está abierta con la sesión de un médico.
 *
 * - Cuándo: un `403 licencia_vencida` de cualquier HC ([alRechazarLicencia], lo avisa `HcApiClient`), al volver al frente
 *   ([alVolverAlFrente]) y cada [CADA_MS] **solo en primer plano** ([alIrseAlFondo] lo detiene).
 * - Una revisión a la vez y como mucho una por [ANTI_REBOTE_MS]: una ráfaga de rechazos de la cola es una sola consulta.
 * - [revisar] decide y cierra la sesión si quedan todas vencidas (`AuthRepository.revisarLicencia`); acá solo se mira qué
 *   contestó cada HC: una que estaba frenada (rechazó o contestó vencida o sin fila) y ahora está vigente se [destrabar]
 *   (sus colas reintentan lo «En espera»). Sin respuesta o con error no pasa nada: se reintenta en la próxima ocasión.
 */
class RevisionDeLicencia(
    private val scope: CoroutineScope,
    private val revisar: suspend () -> Map<String, EstadoLicenciaRemoto>?,
    private val destrabar: (especialidad: String) -> Unit,
    private val ahora: () -> Long = ::ahoraMillis,
) {
    private var enCurso: Job? = null
    private var ultima: Long? = null
    private var temporizador: Job? = null
    private val frenadas = mutableSetOf<String>()

    fun alRechazarLicencia(especialidad: String) {
        frenadas += especialidad
        pedir()
    }

    fun alVolverAlFrente() {
        pedir()
        arrancarTemporizador()
    }

    /**
     * Al empezar la sesión de un médico (ingreso o restaurada): el temporizador, **sin** consultar ya (el ingreso acaba de
     * hacerlo); cuenta como la última revisión para el anti-rebote.
     */
    fun alIniciarSesion() {
        ultima = ahora()
        arrancarTemporizador()
    }

    private fun arrancarTemporizador() {
        if (temporizador?.isActive == true) return
        temporizador = scope.launch {
            while (isActive) {
                delay(CADA_MS)
                pedir()
            }
        }
    }

    fun alIrseAlFondo() {
        temporizador?.cancel()
        temporizador = null
    }

    /** Al cerrar la sesión: sin temporizador ni memoria de lo frenado. */
    fun detener() {
        alIrseAlFondo()
        enCurso?.cancel()
        enCurso = null
        ultima = null
        frenadas.clear()
    }

    private fun pedir() {
        if (enCurso?.isActive == true) return
        val t = ahora()
        ultima?.let { if (t - it < ANTI_REBOTE_MS) return }
        ultima = t
        enCurso = scope.launch {
            val estados = try {
                revisar()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } ?: return@launch
            for ((especialidad, estado) in estados) {
                when (estado) {
                    EstadoLicenciaRemoto.Vencida, EstadoLicenciaRemoto.SinLicencia -> frenadas += especialidad
                    is EstadoLicenciaRemoto.Vigente -> if (frenadas.remove(especialidad)) destrabar(especialidad)
                    EstadoLicenciaRemoto.SinDato -> Unit
                }
            }
        }
    }

    companion object {
        const val CADA_MS = 30 * 60_000L
        const val ANTI_REBOTE_MS = 60_000L
    }
}
