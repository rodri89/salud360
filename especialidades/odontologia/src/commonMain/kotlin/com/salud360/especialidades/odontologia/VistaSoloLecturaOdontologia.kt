package com.salud360.especialidades.odontologia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.fechaParaMostrar
import com.salud360.core.data.repos.hoy
import com.salud360.core.ui.components.BackButton
import com.salud360.core.ui.components.BrandPanel
import com.salud360.core.ui.components.StatusChip
import kotlinx.datetime.LocalDate

/** La cabecera de la vista sin consulta (RF-54): sin marca «De la web» ni «En curso». */
data class CabeceraDeLaVista(val titulo: String, val fecha: String, val indicador: String)

fun cabeceraDeLaVista(hoy: LocalDate): CabeceraDeLaVista = CabeceraDeLaVista(T.TITULO_VISTA_SIN_CONSULTA, fechaParaMostrar(hoy), T.SOLO_LECTURA)

/**
 * Spec 102 (RF-54, RF-54b): lo que abre «Nueva consulta» mientras la HC de odontología se lee de la web. La cabecera, el aviso de
 * solo lectura y las cinco secciones del paciente con lo ya traído de la web (vacías si nunca se trajo nada; el motivo, si la
 * lectura falló o el paciente no está vinculado, lo muestra arriba la historia clínica). No crea ninguna consulta, ni en el
 * dispositivo ni en la web, ni ofrece «Guardar y cerrar consulta» o «Anular consulta»: al salir no queda nada.
 */
@Composable
fun VistaSoloLecturaOdontologia(pacienteId: String, alVolver: () -> Unit) {
    val ambito = rememberCoroutineScope()
    val entorno = remember(pacienteId) { entornoDeLaVista(pacienteId, ambito) }
    val cabecera = remember { cabeceraDeLaVista(hoy()) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cabecera.titulo, style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(cabecera.fecha, color = Color.White.copy(alpha = 0.9f))
                }
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                StatusChip(cabecera.indicador, Color.White)
            }
        }
        Text(T.AVISO_SOLO_LECTURA, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        odontologia.secciones.forEach { s ->
            when (s.id) {
                ALERTA_MEDICA -> AlertaMedicaSeccion(s, entorno)
                RADIOGRAFIAS -> RadiografiasSeccion(s, entorno)
                ODONTOGRAMA -> OdontogramaSeccion(s, entorno)
                PLAN_TRATAMIENTO -> PlanTratamientoSeccion(s, entorno)
                TRABAJO_REALIZADO -> TrabajoRealizadoSeccion(s, entorno)
            }
        }
        BackButton(onClick = alVolver)
    }
}
