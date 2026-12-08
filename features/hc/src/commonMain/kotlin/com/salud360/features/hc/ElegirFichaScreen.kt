package com.salud360.features.hc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salud360.core.data.repos.OpcionDeFicha
import com.salud360.core.data.repos.TEXTO_CAMBIAR_FICHA
import com.salud360.core.data.repos.avisoDeFichasGemelas
import com.salud360.core.data.repos.cartelDeFichaElegida
import com.salud360.core.ui.components.BackButton
import com.salud360.core.ui.components.LinkButton
import com.salud360.core.ui.components.PillButton
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.theme.Salud360Colors

/**
 * Spec 009 (RF-16): el paciente tiene varias fichas de la HC [especialidad] ([nombreHc]) (fichas gemelas) y el médico todavía no eligió.
 * Solo muestra el aviso y, por ficha, nombre y apellido, fecha de nacimiento y número de ficha: ningún dato clínico de esa
 * HC hasta elegir. [onVolver] sale sin elegir (atrás, o la ficha que estaba abierta si se llegó con «Cambiar»).
 */
@Composable
fun ElegirFichaScreen(especialidad: String, nombreHc: String, opciones: List<OpcionDeFicha>, onElegir: (OpcionDeFicha) -> Unit, onVolver: () -> Unit) {
    val color = Salud360Colors.especialidad(especialidad)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(nombreHc, icon = Icons.Default.Info, collapsible = false) {
            Text(avisoDeFichasGemelas(opciones.size, nombreHc), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        SectionCard("Fichas", collapsible = false) {
            opciones.forEach { o ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Badge, contentDescription = null, tint = color)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.nombre.ifBlank { "Sin nombre" }, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOfNotNull(o.nacimiento?.let { "Nació el $it" }, "Ficha ${o.ficha}").joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PillButton("Abrir", onClick = { onElegir(o) })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            }
        }
        BackButton(onClick = onVolver)
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Spec 009 (RF-18): la HC muestra la ficha elegida de un paciente con fichas gemelas, la [numero] de [total]. El cartel queda
 * a la vista mientras se ve la ficha, con [TEXTO_CAMBIAR_FICHA] para volver a elegir.
 */
data class FichaEnPantalla(val numero: Int, val total: Int, val onCambiar: () -> Unit)

/** El cartel de [FichaEnPantalla] arriba de la HC. */
@Composable
internal fun CartelDeFichaElegida(nombreHc: String, ficha: FichaEnPantalla) {
    SectionCard("Otras fichas de este paciente", icon = Icons.Default.Info, collapsible = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(cartelDeFichaElegida(nombreHc, ficha.numero, ficha.total), modifier = Modifier.weight(1f))
            LinkButton(TEXTO_CAMBIAR_FICHA, onClick = ficha.onCambiar)
        }
    }
}
