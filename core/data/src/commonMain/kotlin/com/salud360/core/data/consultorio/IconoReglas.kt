package com.salud360.core.data.consultorio

// Spec 010: el ícono del consultorio. Reglas puras, iguales a las de turnos (`IconoConsultorioReglas`, D10): el tipo se
// reconoce por el contenido (solo PNG o JPEG), hasta 2 097 152 bytes y 4096 px por lado, y los motivos de rechazo en el
// mismo orden y con los mismos textos (RF-17). Las medidas se leen de la cabecera (IHDR del PNG, SOFn del JPEG), sin
// decodificar la imagen: si además se puede dibujar lo decide la pantalla.

const val MAXIMO_BYTES_DEL_ICONO = 2_097_152
const val MAXIMO_LADO_DEL_ICONO = 4096

/** La imagen por defecto de turnos para un consultorio sin ícono. */
const val ICONO_SIN_FOTO = "consultorio_sin_foto.png"

enum class FormatoDeImagen { PNG, JPEG, HEIC, WEBP, GIF, OTRO }

/** Los motivos de rechazo, con el código que usa turnos y el texto de RF-17 (los mismos de `IconoConsultorioReglas::mensaje`). */
enum class MotivoDeIcono(val codigo: String, val texto: String) {
    TIPO("imagen_tipo", "Solo PNG o JPEG. Si es HEIC, WebP o GIF, exportala como JPEG."),
    GRANDE("imagen_grande", "La imagen supera los 2 MB."),
    DANADA("imagen_danada", "La imagen está dañada o no se puede abrir."),
    DIMENSIONES("imagen_dimensiones", "La imagen mide más de $MAXIMO_LADO_DEL_ICONO píxeles de lado.");

    companion object {
        /** El motivo de un rechazo de turnos (RF-19), o null si el código no es de la imagen. */
        fun porCodigo(codigo: String?): MotivoDeIcono? = entries.firstOrNull { it.codigo == codigo }
    }
}

sealed interface IconoValidado {
    data class Valido(val formato: FormatoDeImagen, val ancho: Int, val alto: Int) : IconoValidado
    data class Invalido(val motivo: MotivoDeIcono) : IconoValidado
}

private val FIRMA_PNG = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val FIRMA_JPEG = intArrayOf(0xFF, 0xD8, 0xFF)

/** Marcas `ftyp` de HEIF/HEIC (fotos del iPhone). */
private val MARCAS_HEIC = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1")

private fun ByteArray.u8(i: Int): Int = this[i].toInt() and 0xFF

private fun ByteArray.empiezaCon(firma: IntArray): Boolean = size >= firma.size && firma.indices.all { u8(it) == firma[it] }

private fun ByteArray.ascii(desde: Int, largo: Int): String? =
    if (size < desde + largo) null else (desde until desde + largo).map { u8(it).toChar() }.joinToString("")

private fun ByteArray.u16(i: Int): Int = (u8(i) shl 8) or u8(i + 1)

private fun ByteArray.u32(i: Int): Int = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)

/** El formato por los primeros bytes, nunca por el nombre ni por el tipo que informa el sistema. */
fun formatoPorFirma(bytes: ByteArray): FormatoDeImagen = when {
    bytes.empiezaCon(FIRMA_PNG) -> FormatoDeImagen.PNG
    bytes.empiezaCon(FIRMA_JPEG) -> FormatoDeImagen.JPEG
    bytes.ascii(0, 6).let { it == "GIF87a" || it == "GIF89a" } -> FormatoDeImagen.GIF
    bytes.ascii(0, 4) == "RIFF" && bytes.ascii(8, 4) == "WEBP" -> FormatoDeImagen.WEBP
    bytes.ascii(4, 4) == "ftyp" && bytes.ascii(8, 4) in MARCAS_HEIC -> FormatoDeImagen.HEIC
    else -> FormatoDeImagen.OTRO
}

/** Ancho y alto de un PNG o JPEG leídos de la cabecera, o null si no es uno de los dos o la cabecera está rota. */
fun dimensiones(bytes: ByteArray): Pair<Int, Int>? {
    val medidas = when (formatoPorFirma(bytes)) {
        FormatoDeImagen.PNG -> dimensionesPng(bytes)
        FormatoDeImagen.JPEG -> dimensionesJpeg(bytes)
        else -> null
    }
    return medidas?.takeIf { (ancho, alto) -> ancho > 0 && alto > 0 }
}

/** El primer bloque de un PNG es siempre el IHDR: largo (13), «IHDR», ancho y alto en 32 bits. */
private fun dimensionesPng(bytes: ByteArray): Pair<Int, Int>? {
    if (bytes.size < 24 || bytes.ascii(12, 4) != "IHDR") return null
    return bytes.u32(16) to bytes.u32(20)
}

/** Recorre los segmentos hasta el primer SOFn (C0 a CF, salvo C4, C8 y CC): FF Cn, largo, precisión, alto, ancho. */
private fun dimensionesJpeg(bytes: ByteArray): Pair<Int, Int>? {
    var i = 2
    while (i < bytes.size) {
        if (bytes.u8(i) != 0xFF) return null
        while (i < bytes.size && bytes.u8(i) == 0xFF) i++
        if (i >= bytes.size) return null
        val marcador = bytes.u8(i)
        i++
        when (marcador) {
            0xD9, 0xDA -> return null // fin de la imagen o comienzo de los datos sin haber visto el SOF
            0x01, in 0xD0..0xD7 -> continue // marcadores sin largo
        }
        if (i + 2 > bytes.size) return null
        val largo = bytes.u16(i)
        if (largo < 2) return null
        if (marcador in 0xC0..0xCF && marcador != 0xC4 && marcador != 0xC8 && marcador != 0xCC) {
            if (largo < 7 || i + 7 > bytes.size) return null
            return bytes.u16(i + 5) to bytes.u16(i + 3)
        }
        i += largo
    }
    return null
}

/**
 * RF-16 y RF-17, en el orden de turnos: vacía → dañada; más de 2 MB → grande; ni PNG ni JPEG → tipo; sin medidas →
 * dañada; más de 4096 px de lado → dimensiones.
 */
fun validarIcono(bytes: ByteArray): IconoValidado {
    if (bytes.isEmpty()) return IconoValidado.Invalido(MotivoDeIcono.DANADA)
    if (bytes.size > MAXIMO_BYTES_DEL_ICONO) return IconoValidado.Invalido(MotivoDeIcono.GRANDE)
    val formato = formatoPorFirma(bytes)
    if (formato != FormatoDeImagen.PNG && formato != FormatoDeImagen.JPEG) return IconoValidado.Invalido(MotivoDeIcono.TIPO)
    val (ancho, alto) = dimensiones(bytes) ?: return IconoValidado.Invalido(MotivoDeIcono.DANADA)
    if (ancho > MAXIMO_LADO_DEL_ICONO || alto > MAXIMO_LADO_DEL_ICONO) return IconoValidado.Invalido(MotivoDeIcono.DIMENSIONES)
    return IconoValidado.Valido(formato, ancho, alto)
}

/** La versión del ícono que informa turnos no es un ícono propio: vacía o la imagen por defecto (D9). */
fun esSinIcono(version: String?): Boolean = version.isNullOrBlank() || version == ICONO_SIN_FOTO

/** RF-4b: la app solo dibuja PNG o JPEG con la cabecera legible; lo demás va con el logo de la app. */
fun sePuedeDibujar(bytes: ByteArray): Boolean = dimensiones(bytes) != null
