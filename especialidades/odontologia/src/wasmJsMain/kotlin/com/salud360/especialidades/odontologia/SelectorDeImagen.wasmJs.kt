package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import com.salud360.features.hc.platform.ArchivoElegido
import com.salud360.features.hc.platform.rememberFilePicker

/** Web: el `<input type=file>` de la app (el mismo de los adjuntos), con JPG y PNG (spec 104: y ZIP/RAR con la web). No hay galería. */
@Composable
actual fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit, conComprimidos: Boolean): (() -> Unit)? {
    // El RAR no tiene un tipo fijo en los navegadores: también por extensión.
    val abrir = rememberFilePicker(if (conComprimidos) tiposDeRadiografia(true) + listOf(".zip", ".rar") else TIPOS_IMAGEN, alElegir)
    return if (origen == OrigenImagen.ARCHIVOS) abrir else null
}
