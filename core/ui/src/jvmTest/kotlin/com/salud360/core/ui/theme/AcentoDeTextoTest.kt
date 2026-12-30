package com.salud360.core.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Spec 010, cambio del 2026-12-30 (decisión del usuario tras probar contra producción; RF-22): el color con que la app escribe
 * en «secundario» sobre el fondo de la pantalla (links, «Guardando…»). Si el secundario del consultorio no llega a 4,5:1
 * contra el fondo y la superficie claros, va el primario del consultorio si llega; si tampoco, el secundario de la app.
 */
class AcentoDeTextoTest {
    private val rosa = Color(0xFFFAD6E1)
    private val marronGris = Color(0xFF635252)
    private val amarillo = Color(0xFFFFEEAA)
    private val indigo = Color(0xFF303F9F)

    @Test
    fun el_consultorio_10_escribe_en_su_primario() {
        // Producción: secundario rosa claro (no se lee sobre blanco), primario #635252 (sí).
        val tema = TemaDeColores(primario = marronGris, secundario = rosa)
        assertEquals(marronGris, acentoDeTextoDe(oscuro = false, tema = tema))
    }

    @Test
    fun si_ni_el_secundario_ni_el_primario_se_leen_va_el_de_la_app() {
        val tema = TemaDeColores(primario = amarillo, secundario = rosa)
        assertEquals(LightColors.secondary, acentoDeTextoDe(oscuro = false, tema = tema))
        assertEquals(LightColors.secondary, acentoDeTextoDe(oscuro = false, tema = TemaDeColores(secundario = rosa)), "sin primario propio, el de la app")
    }

    @Test
    fun el_secundario_que_se_lee_se_conserva() {
        assertEquals(indigo, acentoDeTextoDe(oscuro = false, tema = TemaDeColores(primario = Color(0xFF2C7B90), secundario = indigo)))
    }

    @Test
    fun en_modo_oscuro_y_sin_tema_queda_el_de_siempre() {
        assertEquals(DarkColors.secondary, acentoDeTextoDe(oscuro = true, tema = TemaDeColores(primario = marronGris, secundario = rosa)))
        assertEquals(LightColors.secondary, acentoDeTextoDe(oscuro = false, tema = null))
        assertEquals(DarkColors.secondary, acentoDeTextoDe(oscuro = true, tema = null))
    }

    @Test
    fun el_contraste_es_el_de_wcag() {
        assertEquals(21f, contraste(Color.White, Color.Black), 0.01f)
        assertEquals(1f, contraste(marronGris, marronGris), 0.01f)
        assertTrue(contraste(rosa, Color.White) < 4.5f, "el rosa del 10 sobre blanco no se lee")
        assertTrue(contraste(marronGris, Color.White) >= 4.5f)
    }
}
