package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import com.salud360.features.hc.platform.ArchivoElegido
import com.salud360.features.hc.platform.rememberFilePicker

/** Web: el `<input type=file>` de la app (el mismo de los adjuntos), solo con JPG y PNG. No hay galería. */
@Composable
actual fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit): (() -> Unit)? {
    val abrir = rememberFilePicker(TIPOS_IMAGEN, alElegir)
    return if (origen == OrigenImagen.ARCHIVOS) abrir else null
}
