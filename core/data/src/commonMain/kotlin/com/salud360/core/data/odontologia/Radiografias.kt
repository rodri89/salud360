package com.salud360.core.data.odontologia

// Qué imagen se acepta como radiografía (spec 101, RF-20 a RF-22b). Puro. Replica la validación de la web
// (`MedicoController::guardarRadiografia`): la primera condición que falla, en su orden (extensión, tamaño, contenido).

/** Extensiones permitidas, comparadas en minúsculas (RF-22.1). */
val EXTENSIONES_RADIOGRAFIA = setOf("jpg", "jpeg", "png")

/** 10 MB; exactamente este tamaño se acepta (RF-22.2). */
const val TAMANIO_MAXIMO_RADIOGRAFIA = 10_485_760L

/** Máximos de los campos de texto del bloque de subida (RF-20). */
const val LARGO_TITULO_RADIOGRAFIA = 255
const val LARGO_DESCRIPCION_RADIOGRAFIA = 1000

private const val BYTES_POR_MEGA = 1_048_576L

private val CABECERA_JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
private val CABECERA_PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

/**
 * El aviso de la primera condición que no cumple la imagen [contenido] llamada [nombre], o `null` si se acepta. Sin imagen
 * elegida ([contenido] `null`), RF-21. Una HEIC sale por la extensión; si el sistema la entrega convertida a JPG, pasa (RF-22b).
 */
fun validarRadiografia(nombre: String?, contenido: ByteArray?): String? {
    if (contenido == null) return TextosOdontologia.SELECCIONE_IMAGEN
    // Como `getClientOriginalExtension()` + `strtolower` de la web: lo que sigue al último punto, en minúsculas.
    val extension = nombre.orEmpty().substringAfterLast('.', "").lowercase()
    if (extension !in EXTENSIONES_RADIOGRAFIA) {
        return "Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: $extension"
    }
    if (contenido.size > TAMANIO_MAXIMO_RADIOGRAFIA) {
        return "Error: La imagen no puede ser mayor a 10MB. Tamaño actual: ${megasComoLaWeb(contenido.size.toLong())}MB"
    }
    if (!contenido.empiezaCon(CABECERA_JPEG) && !contenido.empiezaCon(CABECERA_PNG)) return TextosOdontologia.IMAGEN_NO_VALIDA
    return null
}

/**
 * [bytes] en MB como los escribe la web (RF-22, cambio del 2026-11-19): `round($size / 1024 / 1024, 2)` de PHP pasado a texto,
 * es decir redondeado a 2 decimales (la mitad hacia arriba), con punto y sin ceros de relleno ni punto sobrante: «10», «10.5»,
 * «11.44».
 */
fun megasComoLaWeb(bytes: Long): String {
    val centesimas = (bytes * 100 + BYTES_POR_MEGA / 2) / BYTES_POR_MEGA
    val enteros = centesimas / 100
    val decimales = (centesimas % 100).toString().padStart(2, '0').trimEnd('0')
    return if (decimales.isEmpty()) "$enteros" else "$enteros.$decimales"
}

/** RF-20: el título no acepta más de 255 caracteres; lo demás, tal cual. */
fun recortarTitulo(titulo: String): String = titulo.take(LARGO_TITULO_RADIOGRAFIA)

/** RF-20: la descripción no acepta más de 1000 caracteres; lo demás, tal cual. */
fun recortarDescripcion(descripcion: String): String = descripcion.take(LARGO_DESCRIPCION_RADIOGRAFIA)

private fun ByteArray.empiezaCon(cabecera: ByteArray): Boolean =
    size >= cabecera.size && cabecera.indices.all { this[it] == cabecera[it] }
