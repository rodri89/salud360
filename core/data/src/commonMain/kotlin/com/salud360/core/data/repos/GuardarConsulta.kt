package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.CabeceraDeConsulta
import com.salud360.core.data.hcgeneral.EstadoDeLaConsulta
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.model.hc.EstadoEnvio

// El botón «Guardar» al final de la consulta (todas las HC, 2026-12-05): guarda ya lo que el autoguardado tenía pendiente y manda ya
// lo que la HC envía a la web, con su motor de siempre. Puro: cuándo se ve el botón y qué dice el aviso según cómo quedó el envío.

/** Cómo quedó lo guardado con el botón, de mejor a peor; [texto] es el aviso. */
enum class ResultadoDeGuardar(val texto: String) {
    /** Todo guardado y, si la HC envía a la web, enviado. */
    GUARDADO("Guardado"),

    /** Guardado en el dispositivo; falta enviar (sin señal o una falla pasajera): sale solo. */
    PENDIENTE("Guardado en el dispositivo; se envía cuando haya conexión"),

    /** Guardado, pero la web rechazó algo o tiene cambios más nuevos: el detalle sigue en cada dato. */
    CON_RECHAZOS("Guardado, pero hay cambios que no se pudieron enviar"),
}

/** El botón se ve solo si la consulta se edita: con candado (cerrada, de la web o sin escritura) no. */
fun muestraBotonGuardar(cabecera: CabeceraDeConsulta): Boolean = cabecera != CabeceraDeConsulta.CANDADO

/** El peor de los resultados de cada envío (pediatría, la HC general, odontología); sin ninguno, «Guardado». */
fun peorResultado(resultados: List<ResultadoDeGuardar>): ResultadoDeGuardar = resultados.maxByOrNull { it.ordinal } ?: ResultadoDeGuardar.GUARDADO

/** `HcApiSync` (pediatría): no rechaza datos; si la consulta sigue con cambios sin enviar, quedó pendiente. */
fun resultadoDelMotorDeSiempre(quedaSinEnviar: Boolean): ResultadoDeGuardar =
    if (quedaSinEnviar) ResultadoDeGuardar.PENDIENTE else ResultadoDeGuardar.GUARDADO

/** La HC general (`HcClinicaEnvio`): por el estado de envío de la consulta; `null` = no es de su cola. */
fun resultadoDeLaHcGeneral(estado: EstadoDeLaConsulta?): ResultadoDeGuardar = when (estado?.envio) {
    null, EstadoEnvio.Descartado -> ResultadoDeGuardar.GUARDADO
    is EstadoEnvio.NoSePudoEnviar -> ResultadoDeGuardar.CON_RECHAZOS
    EstadoEnvio.Pendiente, is EstadoEnvio.EnEspera -> ResultadoDeGuardar.PENDIENTE
}

/** Odontología (`OdontologiaEnvio`): por la cola del paciente; lo descartado no cuenta. */
fun resultadoDeOdontologia(envios: List<EnvioOdontologia>): ResultadoDeGuardar = peorResultado(
    envios.mapNotNull {
        when (it.estado) {
            EstadoEnvioOdontologia.Descartado -> null
            is EstadoEnvioOdontologia.Rechazado, is EstadoEnvioOdontologia.Conflicto -> ResultadoDeGuardar.CON_RECHAZOS
            else -> ResultadoDeGuardar.PENDIENTE
        }
    },
)
