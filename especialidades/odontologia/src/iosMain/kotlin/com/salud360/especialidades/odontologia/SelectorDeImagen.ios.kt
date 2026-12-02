@file:OptIn(ExperimentalForeignApi::class)

package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import com.salud360.features.hc.platform.ArchivoElegido
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeJPEG
import platform.UniformTypeIdentifiers.UTTypeZIP
import platform.UniformTypeIdentifiers.UTTypePNG
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * iOS (T15, T16; RF-28, RF-29, RF-22b): archivos con `UIDocumentPickerViewController` (solo JPEG y PNG, como copia), la
 * fototeca con `PHPickerViewController`, pidiendo la representación `public.jpeg` (el sistema entrega la HEIC ya convertida a
 * JPG), y la cámara con `UIImagePickerController`, solo si el dispositivo tiene una (en el simulador no aparece; el permiso es
 * `NSCameraUsageDescription` del `Info.plist`). Sin dependencias: frameworks del sistema desde Kotlin/Native. Se presenta sobre
 * el controlador que tenga la pantalla arriba.
 */
@Composable
actual fun rememberSelectorDeImagen(origen: OrigenImagen, alElegir: (ArchivoElegido) -> Unit, conComprimidos: Boolean): (() -> Unit)? {
    if (origen == OrigenImagen.CAMARA && !UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)) {
        return null
    }
    val controlador = LocalUIViewController.current
    val elegida by rememberUpdatedState(alElegir)
    // Los delegados de UIKit son referencias débiles: el presentador los retiene mientras la pantalla esté.
    val presentador = remember(origen, conComprimidos) { PresentadorDeSelector(origen, conComprimidos) { elegida(it) } }
    return { presentador.abrir(arribaDe(controlador)) }
}

/** Spec 104: con la web, también ZIP y RAR (el RAR no tiene tipo del sistema: por extensión). */
private fun tiposDeArchivos(conComprimidos: Boolean): List<UTType> =
    listOf(UTTypeJPEG, UTTypePNG) + if (conComprimidos) listOfNotNull(UTTypeZIP, UTType.typeWithFilenameExtension("rar")) else emptyList()

internal fun arribaDe(controlador: UIViewController): UIViewController {
    var actual = controlador
    while (true) actual = actual.presentedViewController ?: return actual
}

private class PresentadorDeSelector(private val origen: OrigenImagen, private val conComprimidos: Boolean, alElegir: (ArchivoElegido) -> Unit) {
    private val delegadoArchivos = DelegadoArchivos(alElegir)
    private val delegadoFotos = DelegadoFotos(alElegir)
    private val delegadoCamara = DelegadoCamara(alElegir)

    fun abrir(desde: UIViewController) {
        val selector: UIViewController = when (origen) {
            OrigenImagen.ARCHIVOS -> UIDocumentPickerViewController(forOpeningContentTypes = tiposDeArchivos(conComprimidos), asCopy = true).also {
                it.delegate = delegadoArchivos
                it.allowsMultipleSelection = false
            }
            OrigenImagen.GALERIA -> {
                val configuracion = PHPickerConfiguration().also {
                    it.filter = PHPickerFilter.imagesFilter
                    it.selectionLimit = 1
                }
                PHPickerViewController(configuration = configuracion).also { it.delegate = delegadoFotos }
            }
            OrigenImagen.CAMARA -> UIImagePickerController().also {
                it.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
                it.delegate = delegadoCamara
            }
        }
        desde.presentViewController(selector, animated = true, completion = null)
    }
}

/** Archivos: el selector se cierra solo; la copia que entrega trae el nombre con su extensión. */
private class DelegadoArchivos(private val alElegir: (ArchivoElegido) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val conAcceso = url.startAccessingSecurityScopedResource()
        try {
            val bytes = NSData.dataWithContentsOfURL(url)?.aBytes() ?: return
            alElegir(ArchivoElegido(url.lastPathComponent ?: "imagen", bytes))
        } finally {
            if (conAcceso) url.stopAccessingSecurityScopedResource()
        }
    }
}

/**
 * Fotos: hay que cerrar el selector a mano. El archivo JPEG que da el sistema es temporal (se borra al volver del bloque), así
 * que se lee ahí mismo y se entrega en el hilo principal.
 */
private class DelegadoFotos(private val alElegir: (ArchivoElegido) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val proveedor = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider ?: return
        val nombre = nombreDeFotoComoJpeg(proveedor.suggestedName)
        val jpeg = UTTypeJPEG.identifier
        if (!proveedor.hasItemConformingToTypeIdentifier(jpeg)) return
        proveedor.loadFileRepresentationForTypeIdentifier(jpeg) { url, _ ->
            val bytes = url?.let { NSData.dataWithContentsOfURL(it) }?.aBytes() ?: return@loadFileRepresentationForTypeIdentifier
            dispatch_async(dispatch_get_main_queue()) { alElegir(ArchivoElegido(nombre, bytes)) }
        }
    }
}

/** Cámara: hay que cerrarla a mano; la foto se entrega como JPEG (calidad 0,9) con la fecha y hora en el nombre. */
private class DelegadoCamara(private val alElegir: (ArchivoElegido) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val imagen = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage ?: return
        val bytes = UIImageJPEGRepresentation(imagen, 0.9)?.aBytes() ?: return
        val ahora = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        alElegir(ArchivoElegido(nombreDeFotoDeCamara(ahora), bytes))
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

private fun NSData.aBytes(): ByteArray {
    val tamanio = length.toInt()
    val bytes = ByteArray(tamanio)
    if (tamanio > 0) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
