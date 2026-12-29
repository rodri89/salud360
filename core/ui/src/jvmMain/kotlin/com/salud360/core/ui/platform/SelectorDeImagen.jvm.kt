package com.salud360.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.imageio.ImageIO

/** JVM (solo para compilar y probar): el diálogo de archivos de AWT. */
@Composable
actual fun rememberSelectorDeImagen(onElegida: (nombre: String, bytes: ByteArray) -> Unit): () -> Unit = {
    val dialog = FileDialog(null as Frame?, "Elegir imagen", FileDialog.LOAD)
    dialog.isVisible = true
    val f = dialog.file?.let { File(dialog.directory, it) }
    if (f != null && f.exists()) onElegida(f.name, f.readBytes())
}

actual fun decodificarImagenUi(bytes: ByteArray): ImageBitmap? =
    runCatching { ImageIO.read(bytes.inputStream())?.toComposeImageBitmap() }.getOrNull()
