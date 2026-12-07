package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import com.salud360.features.hc.platform.ArchivoElegido

/** JVM (solo para tests): sin selector. */
@Composable
actual fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit, conComprimidos: Boolean): (() -> Unit)? = null
