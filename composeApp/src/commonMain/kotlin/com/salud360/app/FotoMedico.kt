package com.salud360.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.salud360.core.data.medico.EstadoDeFoto
import com.salud360.core.data.repos.FotosDeMedicos
import com.salud360.core.ui.components.FotoRedonda
import com.salud360.core.ui.theme.Salud360Colors
import kotlinx.coroutines.flow.flowOf
import org.koin.compose.koinInject

/**
 * Avatar circular del médico: su foto de turnosonlinebb o, mientras carga, si no tiene o si no se pudo cargar, las iniciales.
 * Spec 013: la foto sale de `FotosDeMedicos` (la versión de la copia del dispositivo, en memoria por versión), así cambia sin
 * reabrir la app (RF-6, RF-13), y se dibuja con `FotoRedonda` (recortada al centro). Solo los médicos importados de la web
 * (`tobb-m…`) tienen foto.
 */
@Composable
fun FotoMedico(medicoId: String?, nombre: String, size: Int = 40, colorIniciales: Color = Salud360Colors.TealStart, modifier: Modifier = Modifier) {
    val fotos = koinInject<FotosDeMedicos>()
    val estado by remember(medicoId) { medicoId?.let { fotos.observar(it) } ?: flowOf(EstadoDeFoto.SinFoto) }.collectAsState(EstadoDeFoto.Cargando)
    FotoRedonda((estado as? EstadoDeFoto.Lista)?.bytes, nombre, size, colorIniciales, modifier)
}
