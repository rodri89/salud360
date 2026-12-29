import PhotosUI
import SwiftUI
import UIKit
import UniformTypeIdentifiers
import ComposeApp

/// Spec 010 (T10): el selector de imágenes del ícono del consultorio. Usa `PHPickerViewController` (no pide permiso de
/// fotos) y entrega los bytes **originales** de la imagen elegida, sin convertir: un HEIC llega como HEIC y lo rechaza la
/// validación de la app con la sugerencia de exportarlo como JPEG (RF-17).
final class SelectorDeImagen: NSObject, PHPickerViewControllerDelegate {
    static let compartido = SelectorDeImagen()

    private var alElegir: ((String, Data) -> Void)?

    /// Lo llama `iOSApp` al arrancar: desde ahí, «Elegir imagen» de la app abre este selector.
    static func registrar() {
        SelectorDeImagenIosKt.registrarSelectorDeImagen { alElegir in
            DispatchQueue.main.async {
                compartido.abrir { nombre, datos in _ = alElegir(nombre, datos) }
            }
        }
    }

    private func abrir(alElegir: @escaping (String, Data) -> Void) {
        guard let presentador = Self.controladorVisible() else {
            print("Salud 360 · no hay pantalla para mostrar el selector de imágenes")
            return
        }
        self.alElegir = alElegir
        var configuracion = PHPickerConfiguration()
        configuracion.filter = .images
        configuracion.selectionLimit = 1
        // `.current`: la imagen tal como está guardada (sin pasarla a otro formato).
        configuracion.preferredAssetRepresentationMode = .current
        let picker = PHPickerViewController(configuration: configuracion)
        picker.delegate = self
        presentador.present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        let entregar = alElegir
        alElegir = nil
        guard let entregar, let proveedor = results.first?.itemProvider else { return }
        // El primer tipo de imagen registrado es el formato original del archivo (HEIC, JPEG, PNG, GIF…).
        let tipo = proveedor.registeredTypeIdentifiers
            .compactMap { UTType($0) }
            .first { $0.conforms(to: .image) } ?? .image
        proveedor.loadDataRepresentation(forTypeIdentifier: tipo.identifier) { datos, error in
            guard let datos else {
                print("Salud 360 · no se pudo leer la imagen elegida: \(error?.localizedDescription ?? "sin datos")")
                return
            }
            let base = proveedor.suggestedName ?? "imagen"
            let nombre = tipo.preferredFilenameExtension.map { "\(base).\($0)" } ?? base
            print("Salud 360 · imagen elegida: \(nombre), \(datos.count) bytes")
            DispatchQueue.main.async { entregar(nombre, datos) }
        }
    }

    /// El controlador que está arriba de todo en la ventana activa (el de Compose o uno presentado encima).
    private static func controladorVisible() -> UIViewController? {
        let ventana = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap { $0.windows }
            .first { $0.isKeyWindow }
        var actual = ventana?.rootViewController
        while let presentado = actual?.presentedViewController { actual = presentado }
        return actual
    }
}
