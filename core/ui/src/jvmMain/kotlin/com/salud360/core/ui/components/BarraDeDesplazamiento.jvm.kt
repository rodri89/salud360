package com.salud360.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** El target jvm es para el servidor y los tests, no muestra pantallas: no se dibuja barra. */
@Composable
actual fun BarraDeDesplazamientoVertical(estado: ScrollState, modifier: Modifier) = Unit
