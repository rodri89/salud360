package com.salud360.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

/**
 * iOS: el selector lo aporta `iosApp` (Swift, `PHPickerViewController`, con los bytes originales: un HEIC llega como HEIC),
 * registrándolo con `registrarSelectorDeImagen` de `composeApp`. Sin registrar, tocar «Elegir imagen» no hace nada.
 */
object IosSelectorDeImagen {
    var abrir: ((onElegida: (nombre: String, bytes: ByteArray) -> Unit) -> Unit)? = null
}

@Composable
actual fun rememberSelectorDeImagen(onElegida: (nombre: String, bytes: ByteArray) -> Unit): () -> Unit = {
    val abrir = IosSelectorDeImagen.abrir
    if (abrir == null) println("Salud 360 · el selector de imágenes de iOS no está registrado (iosApp)") else abrir(onElegida)
}

actual fun decodificarImagenUi(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
