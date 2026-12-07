package com.salud360.core.data.odontologia

import com.salud360.core.data.repos.avisoDeLicenciaConFechaInvalida
import com.salud360.core.data.repos.renovarLicencia
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Licencia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Qué muestra la sección «Odontología» del panel de licencias (spec 102, RF-35 a RF-37). */
sealed interface EstadoLicenciasOdontologia {
    /** Sin URL de odontología en el entorno: la sección no existe y el panel queda como antes. */
    data object Oculta : EstadoLicenciasOdontologia

    data object Leyendo : EstadoLicenciasOdontologia

    /** Lo leído de la web, una entrada por médico con odontología habilitada (vacía: ninguno la tiene). */
    data class Leidas(val filas: List<LicenciaOdontologiaDelPanel>) : EstadoLicenciasOdontologia

    /** La lectura falló: el [motivo] (RF-60), nunca una lista vacía. */
    data class NoSePudoLeer(val motivo: String) : EstadoLicenciasOdontologia
}

/**
 * La sección «Odontología» del panel de licencias del administrador, **en memoria** (D5: la tabla `licencia` del dispositivo es de
 * pediatría). [cargar] la lee de la web; [guardar] la guarda allá y muestra lo que quedó (RF-36); si no llega, avisa y no muestra
 * el cambio. Un médico sin vínculo o vinculado más de una vez no se puede cargar (RF-37). Un guardado por médico a la vez; el
 * importe se guarda al dejar de tipear, como el de pediatría. [avisar] recibe el texto y si es un error (el snackbar del panel).
 */
class PanelLicenciasOdontologia(
    private val scope: CoroutineScope,
    private val hayApi: Boolean,
    private val leer: suspend () -> Result<List<LicenciaOdontologiaDelPanel>>,
    private val guardarEnLaWeb: suspend (Licencia) -> Result<LicenciaOdontologiaDelPanel.ConLicencia>,
    private val avisar: (texto: String, esError: Boolean) -> Unit,
    private val hoy: () -> LocalDate,
) {
    private val _estado = MutableStateFlow<EstadoLicenciasOdontologia>(if (hayApi) EstadoLicenciasOdontologia.Leyendo else EstadoLicenciasOdontologia.Oculta)
    val estado: StateFlow<EstadoLicenciasOdontologia> = _estado

    private val _guardando = MutableStateFlow<Set<Id>>(emptySet())

    /** Médicos cuya licencia de odontología se está guardando: sus controles quedan quietos. */
    val guardando: StateFlow<Set<Id>> = _guardando

    private val importes = mutableMapOf<Id, Job>()

    /** El último cambio pedido mientras se guardaba otro del mismo médico: sale cuando contesta el anterior. */
    private val pendientes = mutableMapOf<Id, Pair<Licencia, String>>()

    /** RF-35: lee de la web (al abrir el panel, después de traer los médicos de turnos). Sin URL, nada. */
    fun cargar() {
        if (!hayApi) return
        _estado.value = EstadoLicenciasOdontologia.Leyendo
        scope.launch {
            _estado.value = leer().fold(
                { EstadoLicenciasOdontologia.Leidas(it) },
                { EstadoLicenciasOdontologia.NoSePudoLeer(motivoDeOdontologia(NOMBRE_HC, it).texto) },
            )
        }
    }

    private fun fila(medicoId: Id): LicenciaOdontologiaDelPanel? =
        (estado.value as? EstadoLicenciasOdontologia.Leidas)?.filas?.firstOrNull { it.medicoId == medicoId }

    /**
     * RF-36: guarda [l] en la web (con licencia o, si no tiene fila, el alta) y muestra lo que quedó; RF-37: sin vínculo, nada.
     * Con otro guardado del mismo médico en vuelo, [l] queda pendiente (pisa al pendiente anterior) y sale después: nunca dos
     * pedidos cruzados.
     */
    fun guardar(l: Licencia, avisoDeExito: String = TextosLicenciaOdontologia.GUARDADA) {
        val actual = fila(l.medicoId)
        if (actual == null || actual is LicenciaOdontologiaDelPanel.NoVinculado) return
        if (l.medicoId in _guardando.value) {
            pendientes[l.medicoId] = l to avisoDeExito
            return
        }
        _guardando.update { it + l.medicoId }
        scope.launch {
            try {
                guardarEnLaWeb(l).fold(
                    { quedo ->
                        _estado.update { e ->
                            if (e is EstadoLicenciasOdontologia.Leidas) e.copy(filas = e.filas.map { if (it.medicoId == l.medicoId) quedo else it }) else e
                        }
                        avisar(avisoDeExito, false)
                    },
                    { avisar(TextosLicenciaOdontologia.noGuardada(motivoDeOdontologia(NOMBRE_HC, it).texto), true) },
                )
            } finally {
                _guardando.update { it - l.medicoId }
            }
            pendientes.remove(l.medicoId)?.let { (siguiente, aviso) -> guardar(siguiente, aviso) }
        }
    }

    /** El alta de un médico vinculado sin fila: un año, con aviso el último mes (como pediatría). Con licencia, no hay alta. */
    fun nueva(medicoId: Id) {
        if (fila(medicoId) !is LicenciaOdontologiaDelPanel.SinLicencia) return
        val vence = hoy().plus(DatePeriod(years = 1))
        guardar(Licencia(medicoId, vence.toString(), vence.minus(DatePeriod(months = 1)).toString()), TextosLicenciaOdontologia.CARGADA)
    }

    /** Un mes más a «Vence» y a «Aviso desde», juntos; con una fecha que no se lee, nada. */
    fun renovar(l: Licencia) {
        val renovada = renovarLicencia(l)
        if (renovada == null) avisar(avisoDeLicenciaConFechaInvalida(), true) else guardar(renovada, TextosLicenciaOdontologia.RENOVADA)
    }

    /** El importe, al dejar de tipear ([PAUSA_DEL_IMPORTE_MS]); parte de lo que hay en la sección y, si ya es ese, no guarda. */
    fun guardarImporte(medicoId: Id, importe: Double) {
        importes.remove(medicoId)?.cancel()
        importes[medicoId] = scope.launch {
            delay(PAUSA_DEL_IMPORTE_MS)
            importes.remove(medicoId)
            val actual = (fila(medicoId) as? LicenciaOdontologiaDelPanel.ConLicencia)?.licencia ?: return@launch
            if (actual.importe != importe) guardar(actual.copy(importe = importe))
        }
    }

    private companion object {
        const val NOMBRE_HC = "Odontología"
        const val PAUSA_DEL_IMPORTE_MS = 800L
    }
}
