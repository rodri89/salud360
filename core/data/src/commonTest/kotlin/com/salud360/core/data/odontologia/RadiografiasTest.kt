package com.salud360.core.data.odontologia

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Spec 101 RF-20, RF-21, RF-22 y RF-22b (T4): qué imagen se acepta como radiografía, con el aviso exacto de la primera
 * condición que falla (el orden de la web: extensión, tamaño, contenido), y los máximos de título y descripción.
 */
class RadiografiasTest {

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val heic = byteArrayOf(0, 0, 0, 0x18, 0x66, 0x74, 0x79, 0x70, 0x68, 0x65, 0x69, 0x63) // ....ftypheic
    private val pdf = "%PDF-1.4".encodeToByteArray()

    /** Un JPEG de [tamanio] bytes: la cabecera y relleno. */
    private fun jpegDe(tamanio: Int) = ByteArray(tamanio).also { jpeg.copyInto(it) }

    // ---------- Aceptadas ----------

    @Test
    fun jpg_jpeg_y_png_se_aceptan_sin_distinguir_mayusculas() {
        assertNull(validarRadiografia("panoramica.jpg", jpeg))
        assertNull(validarRadiografia("panoramica.jpeg", jpeg))
        assertNull(validarRadiografia("panoramica.png", png))
        assertNull(validarRadiografia("PANORAMICA.JPG", jpeg))
        assertNull(validarRadiografia("Foto.JpEg", jpeg))
        assertNull(validarRadiografia("captura.PNG", png))
    }

    @Test
    fun la_extension_y_el_contenido_pueden_no_coincidir_si_los_dos_son_permitidos() {
        assertNull(validarRadiografia("foto.png", jpeg))
        assertNull(validarRadiografia("foto.jpg", png))
    }

    @Test
    fun exactamente_10_mb_se_acepta() {
        assertNull(validarRadiografia("grande.jpg", jpegDe(10_485_760)))
    }

    @Test
    fun una_heic_que_el_sistema_entrega_convertida_a_jpg_se_acepta() {
        assertNull(validarRadiografia("IMG_0001.jpg", jpeg))
    }

    // ---------- Sin imagen (RF-21) ----------

    @Test
    fun sin_imagen_pide_elegir_una() {
        assertEquals("Por favor seleccione una imagen", validarRadiografia(null, null))
        assertEquals("Por favor seleccione una imagen", validarRadiografia("foto.jpg", null))
    }

    // ---------- Extensión (RF-22.1, RF-22b) ----------

    @Test
    fun extension_no_permitida_con_la_extension_recibida_en_minusculas() {
        assertEquals("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: heic", validarRadiografia("IMG_0001.HEIC", heic))
        assertEquals("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: pdf", validarRadiografia("estudio.pdf", pdf))
        assertEquals("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: gif", validarRadiografia("a.b.gif", jpeg))
    }

    @Test
    fun sin_extension_la_extension_recibida_queda_vacia() {
        assertEquals("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: ", validarRadiografia("radiografia", jpeg))
    }

    @Test
    fun con_extension_y_tamano_mal_solo_avisa_la_extension() {
        assertEquals(
            "Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: bmp",
            validarRadiografia("enorme.bmp", jpegDe(20_000_000)),
        )
    }

    // ---------- Tamaño (RF-22.2, cambio del 2026-11-19: como la web, `round(…, 2)` de PHP sin ceros de relleno) ----------

    @Test
    fun un_byte_mas_de_10_mb_se_rechaza_con_el_tamano_como_la_web() {
        assertEquals(
            "Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 10MB",
            validarRadiografia("grande.jpg", jpegDe(10_485_761)),
        )
    }

    @Test
    fun los_tres_ejemplos_de_la_spec() {
        assertEquals("Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 10MB", validarRadiografia("a.jpg", jpegDe(10_485_761)))
        assertEquals("Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 10.5MB", validarRadiografia("b.jpg", jpegDe(11_010_048)))
        assertEquals("Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 11.44MB", validarRadiografia("c.jpg", jpegDe(11_995_709)))
    }

    @Test
    fun el_tamano_se_redondea_a_2_decimales_sin_ceros_de_relleno() {
        assertEquals(
            "Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 11.44MB", // 11,4440918 MB
            validarRadiografia("grande.png", ByteArray(12_000_000).also { png.copyInto(it) }),
        )
        assertEquals(
            "Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 15MB",
            validarRadiografia("grande.jpg", jpegDe(15 * 1_048_576)),
        )
        assertEquals("15", megasComoLaWeb(15L * 1_048_576), "sin «.00»")
        assertEquals("10.5", megasComoLaWeb(11_010_048), "10,5 exacto: sin el cero final")
        assertEquals("10.01", megasComoLaWeb(10_495_247)) // 10,009047…
        assertEquals("10.1", megasComoLaWeb(10_590_618)) // 10,099998… → 10,10
        assertEquals("10.13", megasComoLaWeb(10_616_832)) // 10,125 exacto: la mitad redondea hacia arriba, como round() de PHP
        assertEquals("10.12", megasComoLaWeb(10_616_831))
        assertEquals("11", megasComoLaWeb(11_534_331)) // 10,999999… → 11,00
    }

    @Test
    fun con_tamano_y_contenido_mal_solo_avisa_el_tamano() {
        assertEquals(
            "Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 11.44MB",
            validarRadiografia("falsa.jpg", ByteArray(12_000_000)),
        )
    }

    // ---------- Contenido (RF-22.3) ----------

    @Test
    fun contenido_que_no_es_jpeg_ni_png_se_rechaza() {
        assertEquals("Error: El archivo no es una imagen válida", validarRadiografia("estudio.jpg", pdf), "PDF renombrado")
        assertEquals("Error: El archivo no es una imagen válida", validarRadiografia("foto.jpg", heic), "HEIC renombrada")
        assertEquals("Error: El archivo no es una imagen válida", validarRadiografia("vacia.png", ByteArray(0)))
        assertEquals("Error: El archivo no es una imagen válida", validarRadiografia("corta.jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertEquals("Error: El archivo no es una imagen válida", validarRadiografia("texto.png", "hola".encodeToByteArray()))
    }

    // ---------- Máximos (RF-20) ----------

    @Test
    fun el_titulo_no_pasa_de_255_caracteres() {
        assertEquals("a".repeat(255), recortarTitulo("a".repeat(255)))
        assertEquals("a".repeat(255), recortarTitulo("a".repeat(300)))
        assertEquals("Panorámica ", recortarTitulo("Panorámica "), "tal cual")
    }

    @Test
    fun la_descripcion_no_pasa_de_1000_caracteres() {
        assertEquals("b".repeat(1000), recortarDescripcion("b".repeat(1000)))
        assertEquals("b".repeat(1000), recortarDescripcion("b".repeat(1001)))
        assertEquals("", recortarDescripcion(""))
    }
}
