package com.salud360.especialidades.pediatria

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salud360.core.data.pediatria.CLAVE_OBSERVACION
import com.salud360.core.data.pediatria.omitirEnSoloLectura
import com.salud360.core.data.pediatria.tramoVisible
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.features.hc.SeccionContext
import com.salud360.features.hc.iconoSeccion
import com.salud360.features.hc.secciones.SeccionVacia

/** Cuatro columnas entran en el ancho de una tablet (808 dp de contenido); en teléfono la tabla se desplaza horizontalmente. */
private val ANCHO_COLUMNA = 196.dp

/**
 * Tabla de hitos del desarrollo madurativo como en la web (spec 012): cuatro columnas (motor grueso, motor fino, psicosocial,
 * lenguaje) y una fila por hito del tramo; se puede revisar otro tramo con los chips.
 *
 * Cada casilla muestra el valor del **paciente** para ese hito (`ConsultaViewModel.desarrolloDelPaciente`): lo de esta
 * consulta, o el de la consulta más reciente que lo tiene según el bloque de la web y lo pendiente de otras consultas
 * (sin bloque, lo de otras consultas del dispositivo, como antes). Un logrado heredado se ve con el tilde atenuado y «de la
 * consulta del dd/mm/aaaa» (RF-6); tocarlo lo confirma como propio (`tocarHito`, RF-9, RF-10). Abre en el tramo inicial
 * (RF-11, RF-12) y, si el médico ya eligió otro con los chips, no se mueve (RF-13). En solo lectura se ve la tabla
 * completa sin poder tocarla (RF-14) y se omite solo sin ningún hito cargado ni observación (RF-15). La observación es de
 * la consulta (RF-8).
 */
@Composable
fun DesarrolloMadurativoSeccion(s: SeccionDef, ctx: SeccionContext) {
    val valores by ctx.vm.valores.collectAsState()
    val d = remember(ctx.consultaId, s.id) { ctx.vm.desarrolloDelPaciente(s.id, HitosDesarrollo.tramos) }.collectAsState(null).value ?: return
    // El tramo que eligió el médico con los chips; mientras no elija, el inicial (que puede llegar después de la lectura).
    var elegido by remember(ctx.consultaId) { mutableStateOf<Int?>(null) }
    val tramo = tramoVisible(elegido, d.tramoInicial)
    val ro = ctx.soloLectura
    val observacion = valores[s.id]?.get(CLAVE_OBSERVACION).orEmpty()
    if (ro && omitirEnSoloLectura(d.hayHitoCargado, observacion)) { SeccionVacia(); return }
    val columnas = celdasDelTramo(tramo, d.valores)
    val filas = filasDeLaTabla(columnas)

    SectionCard(s.titulo, icon = iconoSeccion(s.icono ?: "desarrollo"), initiallyExpanded = s.inicialmenteExpandida) {
        // RF-22: la lectura del bloque falló; se ve lo último guardado (no es «sin datos»).
        d.error?.let { Text("$it Se muestra lo último guardado en este dispositivo.", style = MaterialTheme.typography.bodySmall, color = Salud360Colors.Danger) }
        Text(HitosDesarrollo.tituloDeTramo(tramo), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Salud360Colors.Indigo)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HitosDesarrollo.tramos.forEach { t ->
                FilterChip(selected = t == tramo, onClick = { elegido = t }, label = { Text(HitosDesarrollo.etiquetaCorta(t)) })
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Column {
                Row(Modifier.clip(MaterialTheme.shapes.small).background(Salud360Colors.BrandGradient).padding(vertical = 8.dp)) {
                    columnas.forEach { (area, _) ->
                        Text(area.etiqueta, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(ANCHO_COLUMNA).padding(horizontal = 8.dp))
                    }
                }
                repeat(filas) { i ->
                    Row(Modifier.background(if (i % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.Transparent), verticalAlignment = Alignment.Top) {
                        columnas.forEach { (_, celdas) ->
                            Box(Modifier.width(ANCHO_COLUMNA).padding(horizontal = 4.dp)) {
                                celdas.getOrNull(i)?.let { celda -> CasillaDeHito(celda, ro) { ctx.vm.tocarHito(s.id, celda.hito.clave, celda.valor, tramo) } }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
        if (!ro || observacion.isNotBlank()) TextAreaField("Observación", observacion, { ctx.setValor(s.id, CLAVE_OBSERVACION, it) }, minLines = 3, readOnly = ro)
    }
}

/** Un hito: la casilla (atenuada si es un logrado heredado), la descripción y, si es heredado, de qué consulta viene. */
@Composable
private fun CasillaDeHito(celda: CeldaHito, soloLectura: Boolean, onTocar: () -> Unit) {
    val primario = MaterialTheme.colorScheme.primary
    val colores = if (celda.atenuado) {
        CheckboxDefaults.colors(checkedColor = primario.copy(alpha = ALFA_HEREDADO), disabledCheckedColor = primario.copy(alpha = ALFA_HEREDADO * 0.8f))
    } else {
        CheckboxDefaults.colors()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // El toque siempre pasa por `tocarHito` (un heredado se confirma como «logrado», no se destilda), por eso se ignora el valor
        // que propone la casilla.
        Checkbox(checked = celda.tildado, enabled = !soloLectura, onCheckedChange = { onTocar() }, colors = colores)
        Column {
            Text(celda.hito.descripcion, style = MaterialTheme.typography.bodyMedium)
            celda.leyenda?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Opacidad del tilde de un logrado heredado (RF-6). */
private const val ALFA_HEREDADO = 0.45f
