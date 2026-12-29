package com.salud360.especialidades.odontologia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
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
import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.odontologia.LugarDelAviso
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TITULO_SIN_PERFIL
import com.salud360.core.data.odontologia.seccionesDeLaVistaSinConsulta
import com.salud360.core.data.odontologia.textoSinPerfil
import com.salud360.core.data.repos.hoy
import com.salud360.core.ui.components.BackButton
import com.salud360.core.ui.components.BrandPanel
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.core.ui.components.StatusChip
import kotlinx.datetime.LocalDate

/** La cabecera de la vista sin consulta (RF-54): sin marca «De la web» ni «En curso». */
data class CabeceraDeLaVista(val titulo: String, val fecha: String, val indicador: String)

fun cabeceraDeLaVista(hoy: LocalDate): CabeceraDeLaVista = CabeceraDeLaVista(T.TITULO_VISTA_SIN_CONSULTA, fechaParaMostrar(hoy), T.SOLO_LECTURA)

/**
 * Spec 102 (RF-54, RF-54b): lo que abre «Nueva consulta» mientras la HC de odontología se lee de la web. La cabecera, el aviso de
 * solo lectura y las secciones del paciente con lo ya traído de la web (vacías si nunca se trajo nada; el motivo, si la
 * lectura falló o el paciente no está vinculado, lo muestra arriba la historia clínica). No crea ninguna consulta, ni en el
 * dispositivo ni en la web, ni ofrece «Guardar y cerrar consulta» o «Anular consulta»: al salir no queda nada.
 *
 * Spec 107 (RF-10, RF-11, RF-31, RF-32, RF-40): las secciones son las de [resuelta] (solo las del perfil, en su orden y con sus
 * nombres) menos las [ocultas] por el médico; sin perfil o sin la configuración la primera vez, ninguna y el aviso.
 */
@Composable
fun VistaSoloLecturaOdontologia(pacienteId: String, resuelta: DefinicionResuelta?, ocultas: Set<String>, alVolver: () -> Unit) {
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
        resuelta?.let { r ->
            textoSinPerfil(r, LugarDelAviso.VISTA_SIN_CONSULTA)?.let { texto ->
                SectionCard(TITULO_SIN_PERFIL, collapsible = false) { Text(texto) }
            }
            r.primeraVezSinConexion?.let { p ->
                SectionCard("La primera vez hace falta conexión", icon = Icons.Default.CloudOff, collapsible = false) {
                    Text(p.mensaje, color = Salud360Colors.Danger)
                    Text(
                        "Para cargar consultas nuevas, la app tiene que recibir la configuración de tu historia clínica al menos una vez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        seccionesDeLaVistaSinConsulta(resuelta, ocultas).forEach { s ->
            when (s.id) {
                ALERTA_MEDICA -> AlertaMedicaSeccion(s, entorno)
                RADIOGRAFIAS -> RadiografiasSeccion(s, entorno)
                ODONTOGRAMA -> OdontogramaSeccion(s, entorno)
                PLAN_TRATAMIENTO -> PlanTratamientoSeccion(s, entorno)
                TRABAJO_REALIZADO -> TrabajoRealizadoSeccion(s, entorno)
                // Spec 105 (RF-31) y 108 (RF-2): las de ortodoncia, también acá y siempre de solo lectura, con «Solo lectura».
                HISTORIA_MEDICA -> SeccionDeUnaFilaTarjeta(s, entorno, SeccionDeUnaFila.HISTORIA_MEDICA, enLaVistaSinConsulta = true)
                EXAMEN_CLINICO -> SeccionDeUnaFilaTarjeta(s, entorno, SeccionDeUnaFila.EXAMEN_CLINICO, enLaVistaSinConsulta = true)
                EXAMEN_INTRABUCAL -> SeccionDeUnaFilaTarjeta(s, entorno, SeccionDeUnaFila.EXAMEN_INTRABUCAL, enLaVistaSinConsulta = true)
                PLAN_PAGOS -> PlanPagosSeccion(s, entorno, enLaVistaSinConsulta = true)
            }
        }
        BackButton(onClick = alVolver)
    }
}
