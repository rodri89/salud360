package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.salud360.features.hc.platform.abrirArchivo

/** Web (RF-46): abrir es descargar el archivo al equipo, con la descarga de siempre de la app. */
@Composable
actual fun rememberAbrirArchivo(): suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir =
    remember {
        { nombre, mime, bytes ->
            abrirArchivo(nombre, mime, bytes)
            ResultadoDeAbrir.ABIERTO
        }
    }
