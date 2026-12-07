package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.number
import com.salud360.features.hc.platform.ArchivoElegido

/** De dónde se elige la imagen de una radiografía (RF-28) o se saca con la cámara (RF-29). */
enum class OrigenImagen { ARCHIVOS, GALERIA, CAMARA }

/** Tipos que se ofrecen en el selector (RF-20): JPG/JPEG y PNG. La validación de RF-22 va igual al subir. */
internal val TIPOS_IMAGEN = listOf("image/jpeg", "image/png")

/** Spec 104 (RF-26): los tipos de ZIP y RAR que informan los sistemas (el RAR no tiene uno solo). */
internal val TIPOS_COMPRIMIDO = listOf("application/zip", "application/x-zip-compressed", "application/vnd.rar", "application/x-rar-compressed", "application/x-rar")

/** Los tipos del selector de archivos: con la web ([conComprimidos]) suma ZIP/RAR; la validación va igual al subir. */
fun tiposDeRadiografia(conComprimidos: Boolean): List<String> = if (conComprimidos) TIPOS_IMAGEN + TIPOS_COMPRIMIDO else TIPOS_IMAGEN

/**
 * Selector de imagen de la plataforma para [origen], o `null` si no lo tiene (RF-28, RF-29): archivos en web, Android e iOS;
 * galería en Android e iOS; cámara en Android e iOS solo si el dispositivo tiene una (en web, JVM o el simulador, `null`).
 * Devuelve la función que abre el selector.
 */
@Composable
expect fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit, conComprimidos: Boolean = false): (() -> Unit)?

private val EXTENSION_POR_TIPO = mapOf(
    "image/jpeg" to "jpg",
    "image/png" to "png",
    "image/heic" to "heic",
    "image/heif" to "heif",
    "application/zip" to "zip",
    "application/x-zip-compressed" to "zip",
    "application/vnd.rar" to "rar",
    "application/x-rar-compressed" to "rar",
    "application/x-rar" to "rar",
)

/**
 * El nombre del archivo elegido, con extensión: si ya la trae queda tal cual; si no (la galería de Android puede no darla), se
 * completa con la de su [mime], para que la validación de RF-22 juzgue por el tipo real.
 */
fun nombreConExtension(nombre: String, mime: String?): String {
    if (nombre.substringAfterLast('.', "").isNotEmpty()) return nombre
    val extension = EXTENSION_POR_TIPO[mime] ?: return nombre
    return "$nombre.$extension"
}

/**
 * RF-22b: el nombre de una foto de la fototeca de iOS, que se pide como JPEG (el sistema convierte la HEIC). Lo que traiga el
 * nombre sugerido después del último punto se cambia por `.jpg`; sin nombre, «foto.jpg».
 */
fun nombreDeFotoComoJpeg(sugerido: String?): String {
    val base = sugerido?.trim().orEmpty().let { if ('.' in it) it.substringBeforeLast('.') else it }.ifBlank { "foto" }
    return "$base.jpg"
}

/** RF-29: el nombre de la foto sacada con la cámara (siempre JPEG), con la fecha y hora del dispositivo. */
fun nombreDeFotoDeCamara(ahora: LocalDateTime): String {
    fun Int.dos() = toString().padStart(2, '0')
    return "foto_${ahora.year}${ahora.month.number.dos()}${ahora.day.dos()}_${ahora.hour.dos()}${ahora.minute.dos()}${ahora.second.dos()}.jpg"
}
