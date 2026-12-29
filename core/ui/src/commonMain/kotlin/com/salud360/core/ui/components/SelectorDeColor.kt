package com.salud360.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// Spec 010 (T10, RF-7): el selector de color del editor de estilo, dibujado con Compose (sin dependencias). Tono, saturación y
// brillo con `Slider`, muestras y el código escrito. La conversión es pura y se prueba en `SelectorDeColorTest`.

/** Tono (0 a 360°), saturación y brillo (0 a 1). */
data class Hsv(val tono: Float, val saturacion: Float, val brillo: Float)

private val FORMATO_HEX = Regex("^#?[0-9a-fA-F]{6}$")

/** `#rrggbb` (con o sin `#`, sin distinguir mayúsculas) → [Hsv], o null si no tiene ese formato. Un gris tiene tono 0. */
fun hsvDeHex(hex: String): Hsv? {
    if (!FORMATO_HEX.matches(hex)) return null
    val n = hex.removePrefix("#").toInt(16)
    val r = (n shr 16 and 0xFF) / 255f
    val g = (n shr 8 and 0xFF) / 255f
    val b = (n and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val tono = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return Hsv(tono, if (max == 0f) 0f else d / max, max)
}

/** [Hsv] → `#rrggbb` en minúsculas. Saturación y brillo se recortan a 0..1; el tono da la vuelta (360° = 0°). */
fun hexDeHsv(hsv: Hsv): String {
    val h = ((hsv.tono % 360f) + 360f) % 360f
    val s = hsv.saturacion.coerceIn(0f, 1f)
    val v = hsv.brillo.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return "#" + listOf(r, g, b).joinToString("") { ((it + m) * 255f).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0') }
}

/** Las muestras del selector: los cinco valores por defecto de la web de turnos y colores de uso común. */
val MUESTRAS_DE_COLOR = listOf(
    "#1a5276", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1",
    "#000000", "#333333", "#7f8c8d", "#c0392b", "#e67e22",
    "#f1c40f", "#27ae60", "#16a085", "#2c7b90", "#8e44ad",
)

private fun colorDe(hex: String): Color? = hsvDeHex(hex)?.let { Color(0xFF000000 or hex.removePrefix("#").toLong(16)) }

/**
 * El diálogo para elegir un color: muestras, tono, saturación, brillo y el código. [inicial] puede no ser válido (lo escrito
 * en el editor): entonces arranca en negro. «Aceptar» devuelve el código normalizado (`#` y minúsculas).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorDeColor(
    titulo: String,
    inicial: String,
    onElegido: (String) -> Unit,
    onCancelar: () -> Unit,
    textoInvalido: String = "Color inválido: usá seis dígitos hexadecimales, por ejemplo #1a5276",
) {
    var hsv by remember { mutableStateOf(hsvDeHex(inicial) ?: Hsv(0f, 0f, 0f)) }
    var texto by remember { mutableStateOf(if (hsvDeHex(inicial) != null) "#" + inicial.removePrefix("#").lowercase() else inicial) }
    val valido = hsvDeHex(texto) != null
    fun desdeHsv(nuevo: Hsv) {
        hsv = nuevo
        texto = hexDeHsv(nuevo)
    }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp))
                        .background(colorDe(texto) ?: colorDe(hexDeHsv(hsv)) ?: Color.Black)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MUESTRAS_DE_COLOR.forEach { m ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(colorDe(m)!!)
                                .border(if (m == texto) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { desdeHsv(hsvDeHex(m)!!) }
                                .semantics { contentDescription = "Muestra $m" },
                        )
                    }
                }
                Deslizador("Tono", hsv.tono, 0f..360f) { desdeHsv(hsv.copy(tono = it)) }
                Deslizador("Saturación", hsv.saturacion, 0f..1f) { desdeHsv(hsv.copy(saturacion = it)) }
                Deslizador("Brillo", hsv.brillo, 0f..1f) { desdeHsv(hsv.copy(brillo = it)) }
                TextField(
                    label = "Código",
                    value = texto,
                    onValueChange = { nuevo -> texto = nuevo.trim(); hsvDeHex(texto)?.let { hsv = it } },
                    placeholder = "#1a5276",
                    isError = !valido,
                    supportingText = if (valido) null else textoInvalido,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onElegido("#" + texto.removePrefix("#").lowercase()) }, enabled = valido) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun Deslizador(etiqueta: String, valor: Float, rango: ClosedFloatingPointRange<Float>, alCambiar: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(etiqueta, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { contentDescription = etiqueta })
        Slider(value = valor, onValueChange = alCambiar, valueRange = rango, colors = SliderDefaults.colors(), modifier = Modifier.fillMaxWidth())
    }
}
