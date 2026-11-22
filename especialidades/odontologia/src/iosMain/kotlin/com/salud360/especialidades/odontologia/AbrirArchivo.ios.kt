@file:OptIn(ExperimentalForeignApi::class)

package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToFile
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIViewController

/**
 * iOS: el archivo va al directorio temporal y se ofrece con `UIDocumentInteractionController` (menú «Abrir en…»), que dice si hay
 * alguna app que lo abra (RF-47c). El controlador se retiene mientras la pantalla esté (UIKit no lo retiene).
 */
@Composable
actual fun rememberAbrirArchivo(): suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir {
    val controlador = LocalUIViewController.current
    val visor = remember { VisorDelSistema() }
    return remember(controlador) { { nombre, _, bytes -> visor.abrir(arribaDe(controlador), nombre, bytes) } }
}

private class VisorDelSistema {
    private var actual: UIDocumentInteractionController? = null

    fun abrir(sobre: UIViewController, nombre: String, bytes: ByteArray): ResultadoDeAbrir {
        val ruta = NSTemporaryDirectory() + nombreSeguro(nombre)
        val data = bytes.usePinned { NSData.dataWithBytes(it.addressOf(0), bytes.size.toULong()) }
        if (!data.writeToFile(ruta, true)) return ResultadoDeAbrir.SIN_APP
        val documento = UIDocumentInteractionController.interactionControllerWithURL(NSURL.fileURLWithPath(ruta))
        actual = documento
        val vista = sobre.view
        val hayApp = documento.presentOpenInMenuFromRect(vista.bounds, inView = vista, animated = true)
        return if (hayApp) ResultadoDeAbrir.ABIERTO else ResultadoDeAbrir.SIN_APP
    }
}
