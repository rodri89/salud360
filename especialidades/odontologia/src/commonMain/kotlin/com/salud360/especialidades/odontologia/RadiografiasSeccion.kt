package com.salud360.especialidades.odontologia

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.components.TextField
import com.salud360.features.hc.SeccionContext
import com.salud360.features.hc.platform.decodificarImagen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/** Botones de la galería de fotos y de la cámara (Android e iOS). La spec no les da texto. */
private const val GALERIA = "Galería"
private const val CAMARA = "Cámara"

/**
 * «Radiografías» (spec 101, RF-20 a RF-28, RF-75): el bloque «Subir Nueva Radiografía» (título y descripción opcionales, la
 * imagen desde los archivos —y la galería y la cámara en Android e iOS, si hay—, la leyenda de formatos y «Subir Radiografía») y, debajo, «Radiografías del
 * Paciente», de la más nueva a la más vieja, con miniatura, título, descripción, fecha y hora y eliminar (con confirmación). La
 * miniatura abre la imagen completa. Guarda solo en el dispositivo con el repositorio de odontología: no pasa por el envío de
 * adjuntos de la HC (RNF-2). Siempre editable (RF-6b) y cerrada al empezar (RF-5).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RadiografiasSeccion(s: SeccionDef, ctx: SeccionContext) = RadiografiasSeccion(s, rememberEntorno(ctx, "radiografias"))

/** La sección con su [EntornoDeSeccion]: el de una consulta o el de la vista sin consulta (spec 102, RF-54). */
@Composable
internal fun RadiografiasSeccion(s: SeccionDef, ctx: EntornoDeSeccion) {
    val repo = koinInject<OdontologiaRepository>()
    val archivos = koinInject<ArchivoStore>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoRadiografias(
            ctx.scope, DatosRadiografiasDelRepositorio(repo, archivos, ctx.pacienteId, ctx.consultaId), ::hoy, avisos,
            soloLectura = ctx.soloLectura, conLaWeb = ctx.conLaWeb,
        )
    }
    val ausencias = rememberAusencias(ctx, repo)
    // Spec 104 (RF-26): con la web, el selector de archivos suma ZIP/RAR (la galería y la cámara siguen con imágenes).
    val desdeArchivos = rememberSelectorDeImagen(OrigenImagen.ARCHIVOS, estado::elegir, conComprimidos = estado.conLaWeb)
    val desdeGaleria = rememberSelectorDeImagen(OrigenImagen.GALERIA, estado::elegir)
    val desdeCamara = rememberSelectorDeImagen(OrigenImagen.CAMARA, estado::elegir)
    val abrirConElVisor = rememberAbrirArchivo()

    Column {
        SectionCard(s.titulo, initiallyExpanded = false, trailing = ctx.etiqueta?.let { e -> { StatusChip(e, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } }) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }
            // Spec 102 (RF-50): con la lectura de la web no se sube nada; la galería se ve.
            if (!estado.soloLectura) {
                Text(T.SUBIR_NUEVA_RADIOGRAFIA, style = MaterialTheme.typography.titleSmall)
                TextField(T.TITULO_OPCIONAL, estado.titulo, estado::escribirTitulo, placeholder = T.AYUDA_TITULO)
                TextAreaField(T.DESCRIPCION_OPCIONAL, estado.descripcion, estado::escribirDescripcion, minLines = 3, placeholder = T.AYUDA_DESCRIPCION_RADIOGRAFIA)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    desdeArchivos?.let { OutlinedButton(onClick = it) { Text(T.SELECCIONAR_IMAGEN) } }
                    desdeGaleria?.let { OutlinedButton(onClick = it) { Text(GALERIA) } }
                    desdeCamara?.let { OutlinedButton(onClick = it) { Text(CAMARA) } }
                }
                estado.elegida?.let { Text(it.nombre, style = MaterialTheme.typography.bodyMedium) }
                Text(T.FORMATOS_PERMITIDOS, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = estado::subir, enabled = !estado.subiendo) { Text(T.SUBIR_RADIOGRAFIA) }

                HorizontalDivider()
            }
            Text(T.RADIOGRAFIAS_DEL_PACIENTE, style = MaterialTheme.typography.titleSmall)
            if (estado.radiografias.isEmpty()) {
                Text(T.SIN_RADIOGRAFIAS, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val envios = rememberEnvios(ctx.pacienteId)
                estado.radiografias.forEach { Tarjeta(it, estado, ausencias.marcaDeFila(it.id), abrirConElVisor, EnvioDeDato(ctx, it.id, envios) { estado.recargar(); ausencias.recargar() }) }
            }
        }
        AvisoBreveVista(avisos.actual)
    }

    estado.viendo?.let { ImagenCompleta(it, estado) }
    estado.bajaPorConfirmar?.let { radiografia ->
        ConfirmDialog(
            title = T.CONFIRMAR_ELIMINAR_RADIOGRAFIA,
            message = tituloParaVer(radiografia),
            onConfirm = estado::confirmarBaja,
            onDismiss = estado::cancelarBaja,
            destructive = true,
        )
    }
}

/**
 * La imagen decodificada fuera del hilo de la pantalla, o `null` mientras carga, si no está en el dispositivo o si no se pudo traer
 * de la web (spec 102, RF-45: se pide recién al mostrarla; «Reintentar» la vuelve a pedir).
 */
@Composable
private fun imagenDe(radiografia: Radiografia, estado: EstadoRadiografias): ImageBitmap? {
    val imagen by produceState<ImageBitmap?>(null, radiografia.id, estado.intentos) {
        value = withContext(Dispatchers.Default) { estado.imagen(radiografia)?.let(::decodificarImagen) }
    }
    return imagen
}

@Composable
private fun Tarjeta(
    radiografia: Radiografia,
    estado: EstadoRadiografias,
    marca: String?,
    abrirConElVisor: suspend (String, String, ByteArray) -> ResultadoDeAbrir,
    envio: EnvioDeDato,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        when {
            // RF-47: en lugar de la miniatura o el ícono, el aviso con «Reintentar»; la radiografía sigue en la lista.
            estado.noSePudoTraer(radiografia) -> Column(Modifier.size(96.dp), verticalArrangement = Arrangement.Center) {
                Text(T.NO_SE_PUDO_TRAER_ARCHIVO, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { estado.reintentar(radiografia) }) { Text(T.REINTENTAR) }
            }
            // RF-46: un ZIP o RAR de la web, sin miniatura: el ícono y, al tocarlo, se baja y se abre con el visor (en la web, se descarga).
            !radiografia.esImagen -> Box(
                Modifier.size(96.dp).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = estado.abriendo == null) { estado.abrir(radiografia, abrirConElVisor) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.AttachFile, contentDescription = "Abrir ${radiografia.archivo.nombre}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                val imagen = imagenDe(radiografia, estado)
                Box(
                    Modifier.size(96.dp).background(MaterialTheme.colorScheme.surfaceVariant).clickable { estado.ver(radiografia) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (imagen != null) {
                        Image(imagen, contentDescription = "Ver ${tituloParaVer(radiografia)}", contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp))
                    } else {
                        Icon(Icons.Default.Image, contentDescription = "Ver ${tituloParaVer(radiografia)}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (radiografia.titulo.isNotBlank()) Text(radiografia.titulo, style = MaterialTheme.typography.titleSmall)
            if (!radiografia.esImagen) Text(radiografia.archivo.nombre, style = MaterialTheme.typography.bodyMedium)
            if (radiografia.descripcion.isNotBlank()) Text(radiografia.descripcion, style = MaterialTheme.typography.bodyMedium)
            Text(fechaHoraDeRadiografia(radiografia), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MarcaDeLaWeb(marca)
            // Spec 104 (RF-30): el estado del envío de la radiografía (su alta o su baja).
            EnvioDelDato(envio)
        }
        if (!estado.soloLectura) IconButton(onClick = { estado.pedirBaja(radiografia) }) {
            Icon(Icons.Default.Delete, contentDescription = "Eliminar radiografía", tint = MaterialTheme.colorScheme.error)
        }
    }
}

/** RF-26: la imagen completa con su título (o «Radiografía») y su descripción. */
@Composable
private fun ImagenCompleta(radiografia: Radiografia, estado: EstadoRadiografias) {
    val imagen = imagenDe(radiografia, estado)
    AlertDialog(
        onDismissRequest = estado::cerrarVista,
        title = { Text(tituloParaVer(radiografia)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (imagen != null) {
                    Image(imagen, contentDescription = tituloParaVer(radiografia), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp))
                }
                if (radiografia.descripcion.isNotBlank()) Text(radiografia.descripcion)
            }
        },
        confirmButton = { TextButton(onClick = estado::cerrarVista) { Text("Cerrar") } },
    )
}
