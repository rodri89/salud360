package com.salud360.core.data.consultorio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (RF-16, RF-17, RF-4b, D10): el ícono se reconoce por su contenido, hasta 2 097 152 bytes y 4096 px por lado,
 * como en turnos. Las imágenes son cabeceras armadas acá, sin archivos.
 */
class IconoReglasTest {

    private fun bytes(vararg valores: Int) = ByteArray(valores.size) { valores[it].toByte() }

    private fun int32(valor: Int) = bytes(valor ushr 24 and 0xFF, valor ushr 16 and 0xFF, valor ushr 8 and 0xFF, valor and 0xFF)

    private fun int16(valor: Int) = bytes(valor ushr 8 and 0xFF, valor and 0xFF)

    private val firmaPng = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** Firma + IHDR (largo 13, ancho, alto, profundidad 8, color 6, compresión, filtro, entrelazado) + IEND. */
    private fun png(ancho: Int, alto: Int, relleno: Int = 0): ByteArray =
        firmaPng + int32(13) + "IHDR".encodeToByteArray() + int32(ancho) + int32(alto) +
            bytes(8, 6, 0, 0, 0) + int32(0) + int32(0) + "IEND".encodeToByteArray() + int32(0) + ByteArray(relleno)

    /** SOI, un APP0 (JFIF), un DQT chico, SOF0 o SOF2 con las medidas, SOS y EOI. */
    private fun jpeg(ancho: Int, alto: Int, sof: Int = 0xC0, relleno: Int = 0): ByteArray =
        bytes(0xFF, 0xD8) +
            bytes(0xFF, 0xE0) + int16(16) + "JFIF".encodeToByteArray() + bytes(0, 1, 1, 0) + int16(1) + int16(1) + bytes(0, 0) +
            bytes(0xFF, 0xDB) + int16(4) + bytes(0, 1) +
            bytes(0xFF, sof) + int16(11) + bytes(8) + int16(alto) + int16(ancho) + bytes(1, 1, 0x11, 0) +
            bytes(0xFF, 0xDA) + int16(8) + bytes(1, 1, 0, 0, 0x3F, 0) + ByteArray(relleno) + bytes(0xFF, 0xD9)

    private fun heic() = int32(24) + "ftypheic".encodeToByteArray() + int32(0) + "mif1heic".encodeToByteArray() + ByteArray(16)

    private fun webp() = "RIFF".encodeToByteArray() + int32(100) + "WEBPVP8 ".encodeToByteArray() + ByteArray(16)

    private fun gif() = "GIF89a".encodeToByteArray() + bytes(10, 0, 10, 0, 0, 0, 0) + ByteArray(16)

    // ---------- Formato por firma ----------

    @Test
    fun formato_por_el_contenido() {
        assertEquals(FormatoDeImagen.PNG, formatoPorFirma(png(10, 10)))
        assertEquals(FormatoDeImagen.JPEG, formatoPorFirma(jpeg(10, 10)))
        assertEquals(FormatoDeImagen.HEIC, formatoPorFirma(heic()))
        assertEquals(FormatoDeImagen.WEBP, formatoPorFirma(webp()))
        assertEquals(FormatoDeImagen.GIF, formatoPorFirma(gif()))
        assertEquals(FormatoDeImagen.GIF, formatoPorFirma("GIF87a".encodeToByteArray() + ByteArray(10)))
        assertEquals(FormatoDeImagen.OTRO, formatoPorFirma("BM".encodeToByteArray() + ByteArray(30)), "BMP")
        assertEquals(FormatoDeImagen.OTRO, formatoPorFirma(ByteArray(0)))
        assertEquals(FormatoDeImagen.OTRO, formatoPorFirma(firmaPng.copyOf(7)), "firma PNG incompleta")
        assertEquals(FormatoDeImagen.OTRO, formatoPorFirma(bytes(0xFF, 0xD8)), "firma JPEG incompleta")
    }

    // ---------- Medidas ----------

    @Test
    fun medidas_de_png_y_jpeg() {
        assertEquals(300 to 200, dimensiones(png(300, 200)))
        assertEquals(640 to 480, dimensiones(jpeg(640, 480)))
        assertEquals(800 to 600, dimensiones(jpeg(800, 600, sof = 0xC2)), "JPEG progresivo")
        assertEquals(4096 to 4096, dimensiones(png(4096, 4096)))
    }

    @Test
    fun jpeg_con_bytes_de_relleno_antes_del_marcador() {
        val conRelleno = bytes(0xFF, 0xD8, 0xFF, 0xFF, 0xFF) + jpeg(12, 34).copyOfRange(3, jpeg(12, 34).size)
        assertEquals(12 to 34, dimensiones(conRelleno))
    }

    @Test
    fun cabeceras_rotas_sin_medidas() {
        assertNull(dimensiones(firmaPng), "PNG sin IHDR")
        assertNull(dimensiones(png(10, 10).copyOf(20)), "PNG cortado en el IHDR")
        assertNull(dimensiones(firmaPng + int32(13) + "IDAT".encodeToByteArray() + ByteArray(20)), "primer bloque no IHDR")
        assertNull(dimensiones(png(0, 10)), "ancho cero")
        assertNull(dimensiones(png(-1, 10)), "ancho que no entra en 31 bits")
        assertNull(dimensiones(bytes(0xFF, 0xD8, 0xFF, 0xD9)), "JPEG sin SOF")
        assertNull(dimensiones(jpeg(10, 10).copyOf(30)), "JPEG cortado antes del SOF")
        assertNull(dimensiones(jpeg(0, 10)), "alto o ancho cero")
        assertNull(dimensiones(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x01)), "largo de segmento imposible")
        assertNull(dimensiones(bytes(0xFF, 0xD8) + ByteArray(30)), "sin marcadores")
        assertNull(dimensiones(gif()), "solo PNG y JPEG")
    }

    // ---------- Validación (RF-16, RF-17) ----------

    @Test
    fun png_y_jpeg_chicos_son_validos() {
        assertEquals(IconoValidado.Valido(FormatoDeImagen.PNG, 300, 300), validarIcono(png(300, 300)))
        assertEquals(IconoValidado.Valido(FormatoDeImagen.JPEG, 640, 480), validarIcono(jpeg(640, 480)))
    }

    @Test
    fun heic_webp_y_gif_solo_png_o_jpeg() {
        for (imagen in listOf(heic(), webp(), gif())) {
            val invalido = assertIs<IconoValidado.Invalido>(validarIcono(imagen))
            assertEquals(MotivoDeIcono.TIPO, invalido.motivo)
        }
        assertEquals("Solo PNG o JPEG. Si es HEIC, WebP o GIF, exportala como JPEG.", MotivoDeIcono.TIPO.texto)
    }

    @Test
    fun el_limite_de_tamano_es_2097152_bytes() {
        val justo = png(10, 10).let { it + ByteArray(MAXIMO_BYTES_DEL_ICONO - it.size) }
        assertEquals(2_097_152, justo.size)
        assertIs<IconoValidado.Valido>(validarIcono(justo))
        val unoMas = justo + ByteArray(1)
        assertEquals(2_097_153, unoMas.size)
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.GRANDE), validarIcono(unoMas))
        assertEquals("La imagen supera los 2 MB.", MotivoDeIcono.GRANDE.texto)
    }

    @Test
    fun grande_gana_al_tipo_como_en_turnos() {
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.GRANDE), validarIcono(gif() + ByteArray(MAXIMO_BYTES_DEL_ICONO)))
    }

    @Test
    fun el_lado_maximo_es_4096_px() {
        assertIs<IconoValidado.Valido>(validarIcono(png(4096, 4096)))
        assertIs<IconoValidado.Valido>(validarIcono(jpeg(4096, 10)))
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DIMENSIONES), validarIcono(png(4097, 10)))
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DIMENSIONES), validarIcono(jpeg(10, 4097)))
        assertEquals("La imagen mide más de 4096 píxeles de lado.", MotivoDeIcono.DIMENSIONES.texto)
    }

    @Test
    fun cabecera_rota_o_vacia_es_danada() {
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DANADA), validarIcono(ByteArray(0)))
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DANADA), validarIcono(firmaPng))
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DANADA), validarIcono(jpeg(10, 10).copyOf(30)))
        assertEquals(IconoValidado.Invalido(MotivoDeIcono.DANADA), validarIcono(bytes(0xFF, 0xD8, 0xFF)))
        assertEquals("La imagen está dañada o no se puede abrir.", MotivoDeIcono.DANADA.texto)
    }

    @Test
    fun codigos_de_turnos_a_motivos() {
        assertEquals(MotivoDeIcono.TIPO, MotivoDeIcono.porCodigo("imagen_tipo"))
        assertEquals(MotivoDeIcono.GRANDE, MotivoDeIcono.porCodigo("imagen_grande"))
        assertEquals(MotivoDeIcono.DANADA, MotivoDeIcono.porCodigo("imagen_danada"))
        assertEquals(MotivoDeIcono.DIMENSIONES, MotivoDeIcono.porCodigo("imagen_dimensiones"))
        assertNull(MotivoDeIcono.porCodigo("sin_permiso"))
        assertNull(MotivoDeIcono.porCodigo(null))
    }

    // ---------- Versión y dibujo (RF-4b, D9) ----------

    @Test
    fun sin_icono_es_vacio_o_la_imagen_por_defecto_de_turnos() {
        assertTrue(esSinIcono(null))
        assertTrue(esSinIcono(""))
        assertTrue(esSinIcono("  "))
        assertTrue(esSinIcono("consultorio_sin_foto.png"))
        assertFalse(esSinIcono("c5_1700000000_abc.png"))
    }

    @Test
    fun solo_se_dibujan_png_y_jpeg_legibles() {
        assertTrue(sePuedeDibujar(png(300, 300)))
        assertTrue(sePuedeDibujar(jpeg(300, 300)))
        assertTrue(sePuedeDibujar(png(5000, 5000)), "el lado máximo es para subir, no para dibujar")
        assertFalse(sePuedeDibujar(gif()))
        assertFalse(sePuedeDibujar(webp()))
        assertFalse(sePuedeDibujar("BM".encodeToByteArray() + ByteArray(30)))
        assertFalse(sePuedeDibujar(firmaPng))
        assertFalse(sePuedeDibujar(ByteArray(0)))
    }
}
