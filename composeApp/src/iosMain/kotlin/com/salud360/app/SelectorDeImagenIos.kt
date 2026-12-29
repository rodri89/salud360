package com.salud360.app

import com.salud360.core.ui.platform.IosSelectorDeImagen
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.posix.memcpy

/**
 * Spec 010 (T10): lo llama `iosApp` (Swift) al arrancar para conectar el selector de imágenes del ícono del consultorio
 * (`PHPickerViewController`). [abrir] muestra el selector y, con la imagen elegida, llama a `alElegir` con su nombre y sus
 * bytes originales (sin convertir: un HEIC llega como HEIC y lo rechaza la validación, RF-17). Si se cancela, no llama.
 *
 * Desde Swift: `SelectorDeImagenIosKt.registrarSelectorDeImagen { alElegir in ... }`.
 */
fun registrarSelectorDeImagen(abrir: (alElegir: (nombre: String, datos: NSData) -> Unit) -> Unit) {
    IosSelectorDeImagen.abrir = { onElegida ->
        abrir { nombre, datos ->
            val bytes = datos.aByteArray()
            println("Salud 360 · imagen elegida en iOS: $nombre, ${bytes.size} bytes")
            onElegida(nombre, bytes)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.aByteArray(): ByteArray {
    val largo = length.toInt()
    val bytes = ByteArray(largo)
    if (largo > 0) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
