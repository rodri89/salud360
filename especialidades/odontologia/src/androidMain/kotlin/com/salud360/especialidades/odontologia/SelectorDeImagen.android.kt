package com.salud360.especialidades.odontologia

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.salud360.features.hc.platform.ArchivoElegido
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.io.File
import kotlin.time.Clock

/**
 * Android: archivos con el selector de documentos (solo JPG/PNG), galería con el selector de fotos del sistema y cámara con la
 * app de cámara del sistema (RF-29), que escribe la foto en un archivo temporal de la app compartido por el `FileProvider` que ya
 * existe (`cache/compartidos/`). No hace falta el permiso `CAMERA`: la app no lo declara y la foto la saca otra app. Sin cámara
 * en el dispositivo, la opción no aparece.
 */
@Composable
actual fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit, conComprimidos: Boolean): (() -> Unit)? {
    val context = LocalContext.current
    val elegida by rememberUpdatedState(alElegir)
    val alVolver: (Uri?) -> Unit = { uri -> uri?.let { leerImagen(context, it) }?.let(elegida) }
    return when (origen) {
        OrigenImagen.ARCHIVOS -> {
            val selector = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), alVolver)
            // Spec 104: con la web, también ZIP/RAR (Android suele informar el RAR como `application/octet-stream`; la validación decide).
            val tipos = if (conComprimidos) tiposDeRadiografia(true) + "application/octet-stream" else TIPOS_IMAGEN
            val abrir: () -> Unit = { selector.launch(tipos.toTypedArray()) }
            abrir
        }
        OrigenImagen.GALERIA -> {
            val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), alVolver)
            val abrir: () -> Unit = { selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            abrir
        }
        OrigenImagen.CAMARA -> rememberCamara(context) { elegida(it) }
    }
}

@Composable
private fun rememberCamara(context: Context, alElegir: (ArchivoElegido) -> Unit): (() -> Unit)? {
    val hayCamara = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    // La ruta sobrevive a que el sistema recree la actividad mientras la cámara está abierta.
    var ruta by rememberSaveable { mutableStateOf<String?>(null) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { sacada ->
        val archivo = ruta?.let(::File)
        ruta = null
        if (archivo == null) return@rememberLauncherForActivityResult
        val bytes = if (sacada) runCatching { archivo.readBytes() }.getOrNull() else null
        archivo.delete()
        if (bytes != null && bytes.isNotEmpty()) {
            val ahora = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            alElegir(ArchivoElegido(nombreDeFotoDeCamara(ahora), bytes))
        }
    }
    if (!hayCamara) return null
    return {
        val dir = File(context.cacheDir, "compartidos").apply { mkdirs() }
        val archivo = File(dir, "camara_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archivo)
        ruta = archivo.absolutePath
        try {
            camara.launch(uri)
        } catch (e: ActivityNotFoundException) {
            ruta = null
        }
    }
}

private fun leerImagen(context: Context, uri: Uri): ArchivoElegido? {
    val resolver = context.contentResolver
    val nombre = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (c.moveToFirst() && i >= 0) c.getString(i) else null
    } ?: "imagen"
    val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return null
    return ArchivoElegido(nombreConExtension(nombre, resolver.getType(uri)), bytes)
}
