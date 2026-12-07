package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable

/**
 * Spec 102 (RF-46, RF-47c): abre un archivo (un ZIP o RAR de la web) con el visor del sistema y dice si había una app para
 * abrirlo. Android: `ACTION_VIEW` con el `FileProvider` que ya existe; iOS: `UIDocumentInteractionController` (menú «Abrir en»);
 * web: lo descarga al equipo; JVM: `Desktop.open`. Sin dependencias nuevas.
 */
@Composable
expect fun rememberAbrirArchivo(): suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir

/** Un nombre de archivo sin caracteres raros para el disco temporal (el original se muestra igual en la pantalla). */
internal fun nombreSeguro(nombre: String): String = nombre.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "archivo" }
