package com.salud360.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
actual fun BarraDeDesplazamientoVertical(estado: ScrollState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(estado), modifier.fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp))
}
