package com.salud360.core.data.medico

import com.salud360.core.data.consultorio.sePuedeDibujar

// Spec 013 (plan §5): reglas puras de la foto del médico. La foto es de turnos (`medicos.foto`, el nombre del archivo, que
// cambia con cada subida: es la versión); el dispositivo guarda solo esa versión, nunca la imagen (RF-16).

const val FOTO_POR_DEFECTO = "medico_sin_foto.png"

const val TEXTO_SIN_FOTO = "Sin foto"
const val TEXTO_FOTO_NO_SE_CARGO = "No se pudo cargar la foto"
const val TEXTO_FOTO_NO_DIBUJABLE = "La foto está en un formato que la app no muestra; subí una PNG o JPEG"
const val TEXTO_FOTO_300 = "Se guarda un cuadrado al centro de la imagen, en 300 × 300"
const val TEXTO_SIN_CONEXION_FOTO = "Sin conexión: la foto no se puede cambiar ahora"
const val AVISO_TURNOS_SIN_EL_PEDIDO_FOTO = "Este turnos todavía no permite cambiar la foto desde la app"

/** RF-13b: cuánto se recuerda un fallo antes de volver a pedir la foto. */
const val REINTENTO_DE_FOTO_MS = 5 * 60_000L

fun preguntaQuitarFoto(nombre: String) = "¿Quitar la foto de «$nombre»? Va a quedar sin foto en la app y en la web de turnos."
fun avisoFotoGuardada(nombre: String) = "Foto de «$nombre» guardada en turnos."
fun avisoFotoQuitada(nombre: String) = "Foto de «$nombre» quitada en turnos."

/** Null, vacío o la imagen por defecto de turnos. */
fun esSinFoto(version: String?): Boolean = version.isNullOrBlank() || version.trim() == FOTO_POR_DEFECTO

/** Con una versión propia hay que pedir la foto; «sin foto» no pide nada (RF-2). */
fun hayQuePedir(version: String?): Boolean = !esSinFoto(version)

/**
 * RF-17, RF-17b: la versión a guardar con lo que informó turnos. Si el campo no vino (servidor viejo), la guardada; vacía o
 * la imagen por defecto son la versión «sin foto» (es como turnos dice que no tiene); si no, el nombre informado.
 */
fun versionDeFoto(informada: String?, campoPresente: Boolean, guardada: String?): String? = when {
    !campoPresente -> guardada
    esSinFoto(informada) -> FOTO_POR_DEFECTO
    else -> informada
}

/** Lo que respondió turnos al pedir la foto. */
sealed interface DescargaDeFoto {
    class Bytes(val bytes: ByteArray) : DescargaDeFoto

    /** 404 `sin_foto`: turnos lo dice igual sin foto, sin el archivo o sin el médico (RF-2). */
    data object SinFoto : DescargaDeFoto

    /** Sin conexión o cualquier otra falla. */
    data object Fallo : DescargaDeFoto
}

sealed interface EstadoDeFoto {
    data object SinFoto : EstadoDeFoto
    data object Cargando : EstadoDeFoto
    class Lista(val bytes: ByteArray) : EstadoDeFoto
    data object NoSeCargo : EstadoDeFoto
    data object NoDibujable : EstadoDeFoto
}

/**
 * RF-2, RF-3: qué se muestra con la versión guardada y lo que respondió turnos ([descarga] null = todavía no respondió).
 * La decisión entre «Sin foto» y «No se pudo cargar» sale de la versión, porque turnos responde igual en los dos casos.
 */
fun estadoDeLaFoto(version: String?, descarga: DescargaDeFoto?): EstadoDeFoto = when {
    esSinFoto(version) -> EstadoDeFoto.SinFoto
    descarga == null -> EstadoDeFoto.Cargando
    descarga is DescargaDeFoto.Bytes -> if (sePuedeDibujar(descarga.bytes)) EstadoDeFoto.Lista(descarga.bytes) else EstadoDeFoto.NoDibujable
    else -> EstadoDeFoto.NoSeCargo
}

/** RF-13b: un fallo de las [falloEnMs] se vuelve a intentar pasados 5 minutos. */
fun debeReintentar(falloEnMs: Long, ahoraMs: Long): Boolean = ahoraMs - falloEnMs >= REINTENTO_DE_FOTO_MS
