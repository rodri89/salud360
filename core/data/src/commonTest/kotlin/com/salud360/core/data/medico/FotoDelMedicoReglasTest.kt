package com.salud360.core.data.medico

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Spec 013 (T4; RF-2, RF-3, RF-13b, RF-17, RF-17b): reglas puras de la foto del médico. Imágenes inventadas (cabeceras
 * mínimas).
 */
class FotoDelMedicoReglasTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + byteArrayOf(10, 0, 10, 0) + ByteArray(20)

    // ---------- Versión (RF-17, RF-17b) ----------

    @Test
    fun campo_ausente_conserva_la_version_guardada() {
        assertEquals("m7_1_ab.png", versionDeFoto(informada = null, campoPresente = false, guardada = "m7_1_ab.png"))
        assertEquals(null, versionDeFoto(informada = null, campoPresente = false, guardada = null))
    }

    @Test
    fun vacio_o_la_imagen_por_defecto_son_la_version_sin_foto() {
        // Antes se descartaban y quedaba la vieja (RF-17b): ahora son el cambio a «sin foto».
        assertEquals(FOTO_POR_DEFECTO, versionDeFoto(informada = "", campoPresente = true, guardada = "m7_1_ab.png"))
        assertEquals(FOTO_POR_DEFECTO, versionDeFoto(informada = null, campoPresente = true, guardada = "m7_1_ab.png"))
        assertEquals(FOTO_POR_DEFECTO, versionDeFoto(informada = "medico_sin_foto.png", campoPresente = true, guardada = "m7_1_ab.png"))
        assertEquals("medico_sin_foto.png", FOTO_POR_DEFECTO)
    }

    @Test
    fun un_nombre_es_la_version() {
        assertEquals("m7_2_cd.png", versionDeFoto(informada = "m7_2_cd.png", campoPresente = true, guardada = "m7_1_ab.png"))
        assertEquals("Foto Pérez.jpg1567029135.jpg", versionDeFoto("Foto Pérez.jpg1567029135.jpg", true, null))
    }

    @Test
    fun sin_foto_es_nulo_vacio_o_la_imagen_por_defecto() {
        assertTrue(esSinFoto(null))
        assertTrue(esSinFoto(" "))
        assertTrue(esSinFoto("medico_sin_foto.png"))
        assertFalse(esSinFoto("m7_1_ab.png"))
    }

    // ---------- Estado (RF-2, RF-3) ----------

    @Test
    fun sin_foto_no_pide_nada() {
        assertEquals(EstadoDeFoto.SinFoto, estadoDeLaFoto(FOTO_POR_DEFECTO, descarga = null))
        assertEquals(EstadoDeFoto.SinFoto, estadoDeLaFoto(null, descarga = DescargaDeFoto.Fallo))
        assertFalse(hayQuePedir(FOTO_POR_DEFECTO))
        assertFalse(hayQuePedir(null))
        assertTrue(hayQuePedir("m7_1_ab.png"))
    }

    @Test
    fun una_version_propia_sin_respuesta_todavia_esta_cargando() {
        assertEquals(EstadoDeFoto.Cargando, estadoDeLaFoto("m7_1_ab.png", descarga = null))
    }

    @Test
    fun una_version_propia_con_sin_foto_o_falla_no_se_cargo() {
        assertEquals(EstadoDeFoto.NoSeCargo, estadoDeLaFoto("m7_1_ab.png", DescargaDeFoto.SinFoto))
        assertEquals(EstadoDeFoto.NoSeCargo, estadoDeLaFoto("m7_1_ab.png", DescargaDeFoto.Fallo))
    }

    @Test
    fun un_gif_no_se_dibuja_y_un_png_esta_listo() {
        assertEquals(EstadoDeFoto.NoDibujable, estadoDeLaFoto("m7_1_ab.gif", DescargaDeFoto.Bytes(gif)))
        val lista = assertIs<EstadoDeFoto.Lista>(estadoDeLaFoto("m7_1_ab.png", DescargaDeFoto.Bytes(png)))
        assertTrue(lista.bytes.contentEquals(png))
    }

    // ---------- Reintento (RF-13b) ----------

    @Test
    fun un_fallo_se_reintenta_a_los_5_minutos() {
        val fallo = 1_000_000L
        assertFalse(debeReintentar(fallo, fallo + 4 * 60_000 + 59_000), "a los 4:59 no")
        assertTrue(debeReintentar(fallo, fallo + 5 * 60_000), "a los 5:00 sí")
    }

    // ---------- Textos ----------

    @Test
    fun textos_exactos() {
        assertEquals("Sin foto", TEXTO_SIN_FOTO)
        assertEquals("No se pudo cargar la foto", TEXTO_FOTO_NO_SE_CARGO)
        assertEquals("La foto está en un formato que la app no muestra; subí una PNG o JPEG", TEXTO_FOTO_NO_DIBUJABLE)
        assertEquals("Se guarda un cuadrado al centro de la imagen, en 300 × 300", TEXTO_FOTO_300)
        assertEquals("¿Quitar la foto de «Ana Inventada»? Va a quedar sin foto en la app y en la web de turnos.", preguntaQuitarFoto("Ana Inventada"))
        assertEquals("Foto de «Ana Inventada» guardada en turnos.", avisoFotoGuardada("Ana Inventada"))
        assertEquals("Foto de «Ana Inventada» quitada en turnos.", avisoFotoQuitada("Ana Inventada"))
        assertEquals("Sin conexión: la foto no se puede cambiar ahora", TEXTO_SIN_CONEXION_FOTO)
        assertEquals("Este turnos todavía no permite cambiar la foto desde la app", AVISO_TURNOS_SIN_EL_PEDIDO_FOTO)
    }
}
