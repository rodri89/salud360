package com.salud360.core.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.salud360.core.ui.platform.decodificarImagenUi
import com.salud360.core.ui.theme.Salud360Colors

/**
 * Spec 013 (plan §8; RF-1, RF-4): una foto en un círculo, recortada al centro (`ContentScale.Crop`), o las iniciales de
 * [nombre] si no hay [bytes] o no se pueden decodificar. Es como se ve la foto del médico en la barra lateral, en el selector
 * de médico, en la agenda y en la vista previa de la tarjeta (lo que se va a ver es lo que se elige). Solo dibuja: de dónde
 * salen los bytes lo decide quien la usa.
 */
@Composable
fun FotoRedonda(bytes: ByteArray?, nombre: String, size: Int = 40, colorIniciales: Color = Salud360Colors.TealStart, modifier: Modifier = Modifier) {
    val imagen = remember(bytes) { bytes?.let { decodificarImagenUi(it) } }
    if (imagen != null) {
        Image(imagen, contentDescription = nombre, contentScale = ContentScale.Crop, modifier = modifier.size(size.dp).clip(CircleShape))
    } else {
        InitialsAvatar(nombre, modifier = modifier, size = size, color = colorIniciales)
    }
}
