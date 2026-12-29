import SwiftUI

@main
struct iOSApp: App {
    init() {
        // Spec 010: «Elegir imagen» del ícono del consultorio abre el selector de fotos del sistema.
        SelectorDeImagen.registrar()
    }

    var body: some Scene {
        WindowGroup {
            ContentView().ignoresSafeArea(.keyboard)
        }
    }
}
