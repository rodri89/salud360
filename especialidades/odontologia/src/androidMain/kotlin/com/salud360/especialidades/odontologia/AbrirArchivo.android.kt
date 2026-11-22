package com.salud360.especialidades.odontologia

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Android: el archivo va a `cache/compartidos` (la ruta que comparte el `FileProvider` de la app) y se abre con `ACTION_VIEW`. */
@Composable
actual fun rememberAbrirArchivo(): suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir {
    val context = LocalContext.current
    return remember(context) { { nombre, mime, bytes -> abrir(context, nombre, mime, bytes) } }
}

private suspend fun abrir(context: Context, nombre: String, mime: String, bytes: ByteArray): ResultadoDeAbrir {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "compartidos").apply { mkdirs() }
        val archivo = File(dir, nombreSeguro(nombre)).apply { writeBytes(bytes) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archivo)
    }
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        ResultadoDeAbrir.ABIERTO
    } catch (e: ActivityNotFoundException) {
        ResultadoDeAbrir.SIN_APP
    }
}
