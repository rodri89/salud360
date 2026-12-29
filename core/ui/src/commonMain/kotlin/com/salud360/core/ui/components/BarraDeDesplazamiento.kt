package com.salud360.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Barra de desplazamiento vertical de una columna con `verticalScroll(estado)`, visible **solo en la web**.
 * En la web la página entera es un lienzo de Compose (`html, body { overflow: hidden }`): el navegador no dibuja su
 * barra y `verticalScroll` no dibuja ninguna, así que quien usa mouse no ve que la pantalla sigue hacia abajo.
 * En Android e iOS no dibuja nada (se baja con el dedo). Va dentro de un `Box`, hermana de la columna, con
 * `Modifier.align(Alignment.CenterEnd)`; ocupa el alto del `Box` y se puede arrastrar.
 */
@Composable
expect fun BarraDeDesplazamientoVertical(estado: ScrollState, modifier: Modifier = Modifier)
