package com.salud360.especialidades.odontologia

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Spec 101 RF-22 y RF-22b (T14): el nombre de la imagen que entrega el selector del sistema. Si ya trae extensión se respeta tal
 * cual (la validación decide); si no trae (puede pasar con la galería de Android), se completa con la de su tipo, así una JPG o
 * PNG no se rechaza por «Extensión recibida: » y una HEIC se sigue rechazando como HEIC.
 */
class SelectorDeImagenTest {

    @Test
    fun con_extension_queda_tal_cual() {
        assertEquals("IMG_0001.JPG", nombreConExtension("IMG_0001.JPG", "image/jpeg"))
        assertEquals("foto.heic", nombreConExtension("foto.heic", "image/jpeg"), "no se disfraza una HEIC")
        assertEquals("a.png", nombreConExtension("a.png", null))
    }

    @Test
    fun sin_extension_se_completa_con_la_del_tipo() {
        assertEquals("1000012345.jpg", nombreConExtension("1000012345", "image/jpeg"))
        assertEquals("1000012345.png", nombreConExtension("1000012345", "image/png"))
        assertEquals("1000012345.heic", nombreConExtension("1000012345", "image/heic"))
        assertEquals("1000012345.heif", nombreConExtension("1000012345", "image/heif"))
    }

    @Test
    fun sin_extension_ni_tipo_conocido_queda_igual() {
        assertEquals("1000012345", nombreConExtension("1000012345", null))
        assertEquals("1000012345", nombreConExtension("1000012345", "application/octet-stream"))
    }

    // ---------- Fotos de iOS (T15, RF-22b): se piden como JPEG, así que el nombre termina en .jpg ----------

    @Test
    fun la_foto_de_ios_llega_como_jpg() {
        assertEquals("IMG_0001.jpg", nombreDeFotoComoJpeg("IMG_0001"))
        assertEquals("IMG_0001.jpg", nombreDeFotoComoJpeg("IMG_0001.HEIC"), "la HEIC llega convertida")
        assertEquals("captura.jpg", nombreDeFotoComoJpeg("captura.png"))
    }

    // ---------- Cámara (T16, RF-29): JPG con la fecha y hora en que se sacó ----------

    @Test
    fun la_foto_de_la_camara_lleva_fecha_y_hora() {
        assertEquals("foto_20261119_093005.jpg", nombreDeFotoDeCamara(LocalDateTime(2026, 11, 19, 9, 30, 5)))
        assertEquals("foto_20260101_000000.jpg", nombreDeFotoDeCamara(LocalDateTime(2026, 1, 1, 0, 0)))
    }

    @Test
    fun la_foto_sin_nombre_se_llama_foto() {
        assertEquals("foto.jpg", nombreDeFotoComoJpeg(null))
        assertEquals("foto.jpg", nombreDeFotoComoJpeg("  "))
    }

    @Test
    fun con_la_web_el_selector_suma_zip_y_rar_y_sin_ella_solo_imagenes() {
        // Spec 104 (RF-26): el selector de archivos suma ZIP/RAR solo cuando la sección escribe en la web.
        assertEquals(listOf("image/jpeg", "image/png"), tiposDeRadiografia(conComprimidos = false))
        val conComprimidos = tiposDeRadiografia(conComprimidos = true)
        kotlin.test.assertTrue(conComprimidos.containsAll(listOf("image/jpeg", "image/png", "application/zip", "application/vnd.rar")))
        assertEquals("rar", nombreConExtension("estudio", "application/vnd.rar").substringAfterLast('.'))
        assertEquals("estudio.zip", nombreConExtension("estudio", "application/zip"))
    }
}
