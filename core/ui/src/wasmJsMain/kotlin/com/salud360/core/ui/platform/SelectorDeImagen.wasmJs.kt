package com.salud360.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// Web: un `<input type="file">`. Los bytes pasan a Kotlin en base64 para no sumar `kotlinx-browser` a `core/ui` (los cuerpos
// `js()` tienen que ser la única sentencia de la función).
private fun abrirSelectorDeImagen(accept: String, callback: (String, String) -> Unit): Unit = js(
    """{
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = accept;
        input.onchange = () => {
            const f = input.files && input.files[0];
            if (!f) return;
            f.arrayBuffer().then(buf => {
                const bytes = new Uint8Array(buf);
                let bin = '';
                for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
                callback(btoa(bin), f.name);
            });
        };
        input.click();
    }"""
)

@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun rememberSelectorDeImagen(onElegida: (nombre: String, bytes: ByteArray) -> Unit): () -> Unit = {
    abrirSelectorDeImagen(TIPOS_DE_IMAGEN) { base64, nombre -> onElegida(nombre, Base64.decode(base64)) }
}

actual fun decodificarImagenUi(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
