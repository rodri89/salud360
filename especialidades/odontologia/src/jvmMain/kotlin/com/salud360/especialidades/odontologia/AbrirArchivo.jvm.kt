package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

/** JVM (escritorio y tests): un archivo temporal abierto con la app del sistema; sin `Desktop`, no hay app. */
@Composable
actual fun rememberAbrirArchivo(): suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir =
    remember { { nombre, _, bytes -> abrir(nombre, bytes) } }

private suspend fun abrir(nombre: String, bytes: ByteArray): ResultadoDeAbrir = withContext(Dispatchers.IO) {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) return@withContext ResultadoDeAbrir.SIN_APP
    val archivo = File.createTempFile("salud360_", "_" + nombreSeguro(nombre)).apply { writeBytes(bytes) }
    runCatching { Desktop.getDesktop().open(archivo) }.fold({ ResultadoDeAbrir.ABIERTO }, { ResultadoDeAbrir.SIN_APP })
}
