package com.salud360.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

// Spec 010 (T10, RF-16): el selector de imagen del ícono del consultorio, en web, Android e iOS. Es una copia chica de
// `rememberFilePicker` de `features/hc` (decisión 5 del plan: no tocar archivos de las HC). Devuelve los bytes **tal cual**
// (un HEIC llega como HEIC): la validación (PNG o JPEG, 2 MB, 4096 px) es de `validarIcono` (core/data).

/** Tipos que ofrece el diálogo del sistema: todas las imágenes, para que una HEIC, WebP o GIF muestre su motivo (RF-17). */
const val TIPOS_DE_IMAGEN = "image/*"

/** Devuelve la función que abre el selector de imágenes del sistema; [onElegida] recibe el nombre y los bytes originales. */
@Composable
expect fun rememberSelectorDeImagen(onElegida: (nombre: String, bytes: ByteArray) -> Unit): () -> Unit

/** Decodifica un PNG o JPEG a bitmap de Compose (vista previa e ícono), o null si no se puede. */
expect fun decodificarImagenUi(bytes: ByteArray): ImageBitmap?
