package com.salud360.core.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T10; RF-7): la conversión tono, saturación y brillo ↔ `#rrggbb` del selector de color. Ida y vuelta exacta con los
 * cinco colores por defecto de la web de turnos, negro y blanco.
 */
class SelectorDeColorTest {
    private val porDefecto = listOf("#1a5276", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1")

    @Test
    fun ida_y_vuelta_exacta() {
        for (hex in porDefecto + listOf("#000000", "#ffffff", "#ff0000", "#00ff00", "#0000ff", "#7b1fa2", "#808080", "#010203", "#fefdfc")) {
            val hsv = hsvDeHex(hex)!!
            assertEquals(hex, hexDeHsv(hsv), "ida y vuelta de $hex")
        }
    }

    @Test
    fun ida_y_vuelta_de_todos_los_grises_y_de_una_grilla() {
        for (g in 0..255) {
            val hex = "#" + listOf(g, g, g).joinToString("") { it.toString(16).padStart(2, '0') }
            assertEquals(hex, hexDeHsv(hsvDeHex(hex)!!))
        }
        for (r in 0..255 step 15) for (gr in 0..255 step 17) for (b in 0..255 step 51) {
            val hex = "#" + listOf(r, gr, b).joinToString("") { it.toString(16).padStart(2, '0') }
            assertEquals(hex, hexDeHsv(hsvDeHex(hex)!!), "ida y vuelta de $hex")
        }
    }

    @Test
    fun valores_conocidos() {
        assertEquals(Hsv(0f, 0f, 0f), hsvDeHex("#000000"))
        assertEquals(Hsv(0f, 0f, 1f), hsvDeHex("#FFFFFF"), "acepta mayúsculas")
        assertEquals(Hsv(0f, 1f, 1f), hsvDeHex("ff0000"), "acepta sin numeral")
        assertEquals(Hsv(120f, 1f, 1f), hsvDeHex("#00ff00"))
        assertEquals(Hsv(240f, 1f, 1f), hsvDeHex("#0000ff"))
        assertEquals("#ff0000", hexDeHsv(Hsv(360f, 1f, 1f)), "360° es 0°")
        assertEquals("#00ffff", hexDeHsv(Hsv(180f, 1f, 1f)))
    }

    @Test
    fun formatos_invalidos_y_valores_fuera_de_rango() {
        assertNull(hsvDeHex("#fff"))
        assertNull(hsvDeHex("rojo"))
        assertNull(hsvDeHex(""))
        assertEquals("#ffffff", hexDeHsv(Hsv(-10f, -1f, 2f)), "se recorta al rango: sin saturación y brillo 1")
        assertEquals("#000000", hexDeHsv(Hsv(0f, 0f, -1f)))
        assertTrue(hexDeHsv(Hsv(-90f, 1f, 1f)) == hexDeHsv(Hsv(270f, 1f, 1f)), "un tono negativo da la vuelta")
    }

    @Test
    fun las_muestras_son_colores_validos_y_sin_repetir() {
        assertTrue(MUESTRAS_DE_COLOR.size >= 10)
        assertEquals(MUESTRAS_DE_COLOR.size, MUESTRAS_DE_COLOR.toSet().size)
        assertTrue(MUESTRAS_DE_COLOR.all { Regex("^#[0-9a-f]{6}$").matches(it) })
        assertTrue(MUESTRAS_DE_COLOR.containsAll(porDefecto), "incluyen los de la web de turnos")
    }
}
