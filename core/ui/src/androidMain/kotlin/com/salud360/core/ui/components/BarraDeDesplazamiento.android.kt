package com.salud360.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** En el teléfono se baja con el dedo: no se dibuja barra. */
@Composable
actual fun BarraDeDesplazamientoVertical(estado: ScrollState, modifier: Modifier) = Unit
