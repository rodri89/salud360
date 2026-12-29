package com.salud360.especialidades.odontologia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.odontologia.AccionDeEnvio
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.DatoDelEnvio
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EnvioQueNoSeVe
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.listaDelContador
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.ui.theme.Salud360Colors
import kotlinx.coroutines.launch

// La lista del contador de la cabecera (spec 107, RF-21 a RF-25, RF-33): los envíos rechazados o en conflicto de secciones que el
// médico no ve, con el dato de cada uno buscado en el dispositivo y las acciones de la 104, sin mostrar la sección.

/** Lo del paciente en el dispositivo con que se describe el dato de cada envío (RF-22): lo mismo que muestran las secciones. */
internal data class FilasDelPaciente(
    val plan: List<TrabajoPlan> = emptyList(),
    val trabajos: List<TrabajoConSaldo> = emptyList(),
    val radiografias: List<Radiografia> = emptyList(),
    val consultas: List<Consulta> = emptyList(),
    /** Spec 108: las filas del plan de pagos (`odo_plan_pagos`), como las muestra su sección. */
    val cuotas: List<RegistroClinico> = emptyList(),
)

/**
 * El dato de [envio] en [filas], en su sección; null si no está (una baja, otra ficha) o si no hace falta buscarlo (alerta,
 * odontograma, ficha): `descripcionDelEnvio` usa entonces lo que lleva el envío.
 */
internal fun datoDelEnvio(envio: EnvioOdontologia, filas: FilasDelPaciente): DatoDelEnvio? = when (envio.accion) {
    AccionOdontologia.PLAN_ALTA, AccionOdontologia.PLAN_FECHA, AccionOdontologia.PLAN_COMPLETADO, AccionOdontologia.PLAN_TEXTO,
    AccionOdontologia.PLAN_BAJA ->
        filas.plan.firstOrNull { it.id == envio.datoId }?.let { DatoDelEnvio.FilaDelPlan(it.fecha, it.texto) }
    AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA ->
        filas.trabajos.firstOrNull { it.trabajo.id == envio.datoId }?.trabajo
            ?.let { DatoDelEnvio.FilaDelTrabajo(it.fecha, it.texto, it.debe, it.haber) }
    AccionOdontologia.RADIOGRAFIA_ALTA, AccionOdontologia.RADIOGRAFIA_BAJA ->
        filas.radiografias.firstOrNull { it.id == envio.datoId }?.let { DatoDelEnvio.Radiografia(it.titulo, it.archivo.nombre) }
    AccionOdontologia.CONSULTA_ALTA -> filas.consultas.firstOrNull { it.id == envio.datoId }?.let { DatoDelEnvio.Consulta(it.fecha) }
    AccionOdontologia.ALERTA, AccionOdontologia.ODONTOGRAMA, AccionOdontologia.FICHA, AccionOdontologia.COMPLETAR_FICHA -> null
    // Spec 108 (RF-33): cada cuota por su fila; las secciones de una fila van por su nombre y un «Generar» por sus cuotas en el envío.
    AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA ->
        filas.cuotas.firstOrNull { it.id == envio.datoId }
            ?.let { DatoDelEnvio.Cuota(it.fecha, it.campos[CAMPO_CUOTA].orEmpty(), it.campos[CAMPO_VALOR_CENTAVOS]?.toLongOrNull()) }
    AccionOdontologia.HISTORIA_MEDICA, AccionOdontologia.EXAMEN_CLINICO, AccionOdontologia.EXAMEN_INTRABUCAL,
    AccionOdontologia.CUOTAS_GENERAR -> null
}

/** La lista del contador de una consulta (nunca la vista sin consulta, RF-25) con el dato de cada envío buscado en [filas]. */
internal fun enviosQueNoSeVenDelPaciente(
    envios: List<EnvioOdontologia>,
    resuelta: DefinicionResuelta?,
    ocultas: Set<String>,
    filas: FilasDelPaciente,
): List<EnvioQueNoSeVe> = listaDelContador(envios, resuelta, ocultas, catalogoHcOdontologia) { datoDelEnvio(it, filas) }

/**
 * RF-21, RF-23: cada envío con su sección (nombre del catálogo), su dato, su motivo y sus botones. «Ver lo de la web» descarta y
 * vuelve a leer la web como desde la fila, pero no muestra el dato: el envío sale de la lista. La lista vacía la cierra la consulta.
 */
@Composable
internal fun ListaDelContadorOdontologia(
    lista: List<EnvioQueNoSeVe>,
    hacer: suspend (EnvioQueNoSeVe, AccionDeEnvio) -> Unit,
    alCerrar: () -> Unit,
) {
    val ambito = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(TITULO_LISTA_DEL_CONTADOR) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AYUDA_LISTA_DEL_CONTADOR, style = MaterialTheme.typography.bodySmall)
                lista.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider()
                    item.seccion?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    Text(item.dato, style = MaterialTheme.typography.bodyMedium)
                    Text(item.motivo, color = Salud360Colors.Danger, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        item.acciones.forEach { a ->
                            TextButton(
                                enabled = ocupado == null,
                                onClick = {
                                    ocupado = item.datoId
                                    ambito.launch { try { hacer(item, a) } finally { ocupado = null } }
                                },
                            ) { Text(a.texto) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

internal const val TITULO_LISTA_DEL_CONTADOR = "Envíos de secciones que no se ven"
internal const val AYUDA_LISTA_DEL_CONTADOR =
    "Estos datos son de secciones que no están en tu perfil o que ocultaste. Resolvelos desde acá."
