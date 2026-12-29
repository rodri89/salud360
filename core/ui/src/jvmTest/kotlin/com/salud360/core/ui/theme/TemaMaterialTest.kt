package com.salud360.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Spec 010 (T8; RF-22, RF-23, RF-25, RF-26): el esquema de Material con los colores del consultorio. Solo en modo claro; los
 * `on*` van en blanco o negro; un rol sin color va con el de la app; en modo oscuro, el oscuro de siempre.
 */
class TemaMaterialTest {
    private val rojo = Color(0xFFB71C1C)
    private val celeste = Color(0xFF85C1E9)
    private val amarillo = Color(0xFFFFEEAA)

    @Test
    fun colores_por_rol_en_modo_claro() {
        val tema = TemaDeColores(primario = rojo, sobrePrimario = Color.White, secundario = celeste, sobreSecundario = Color.Black, terciario = amarillo, sobreTerciario = Color.Black)
        val c = esquemaDeColores(oscuro = false, tema = tema)
        assertEquals(listOf(rojo, Color.White, celeste, Color.Black, amarillo, Color.Black), listOf(c.primary, c.onPrimary, c.secondary, c.onSecondary, c.tertiary, c.onTertiary))
        assertEquals(LightColors.background, c.background, "lo demás, de la app")
        assertEquals(LightColors.surface, c.surface)
    }

    @Test
    fun sin_el_on_se_elige_blanco_o_negro_por_contraste() {
        val c = esquemaDeColores(oscuro = false, tema = TemaDeColores(primario = Color(0xFF1A5276), secundario = celeste))
        assertEquals(Color.White, c.onPrimary)
        assertEquals(Color.Black, c.onSecondary)
    }

    @Test
    fun los_roles_faltantes_van_con_el_color_de_la_app() {
        val c = esquemaDeColores(oscuro = false, tema = TemaDeColores(primario = rojo, sobrePrimario = Color.White))
        assertEquals(rojo, c.primary)
        assertEquals(listOf(LightColors.secondary, LightColors.onSecondary, LightColors.tertiary, LightColors.onTertiary), listOf(c.secondary, c.onSecondary, c.tertiary, c.onTertiary))
        assertEquals(LightColors, esquemaDeColores(oscuro = false, tema = null))
        assertEquals(LightColors, esquemaDeColores(oscuro = false, tema = TemaDeColores()), "sin estilo propio")
    }

    @Test
    fun en_modo_oscuro_siempre_el_oscuro_de_siempre() {
        assertEquals(DarkColors, esquemaDeColores(oscuro = true, tema = TemaDeColores(primario = rojo, secundario = celeste, terciario = amarillo)))
        assertEquals(DarkColors, esquemaDeColores(oscuro = true, tema = null))
    }

    @Test
    fun el_pincel_de_marca_es_el_primario_solo_en_modo_claro_con_primario() {
        assertEquals(SolidColor(rojo), marcaDe(oscuro = false, tema = TemaDeColores(primario = rojo)))
        assertSame(Salud360Colors.BrandGradient, marcaDe(oscuro = true, tema = TemaDeColores(primario = rojo)))
        assertSame(Salud360Colors.BrandGradient, marcaDe(oscuro = false, tema = TemaDeColores(secundario = celeste)))
        assertSame(Salud360Colors.BrandGradient, marcaDe(oscuro = false, tema = null))
    }

    @Test
    fun el_tema_visible_es_null_en_modo_oscuro_o_sin_colores() {
        val tema = TemaDeColores(primario = rojo)
        assertEquals(tema, temaVisible(oscuro = false, tema = tema))
        assertNull(temaVisible(oscuro = true, tema = tema))
        assertNull(temaVisible(oscuro = false, tema = TemaDeColores()))
        assertNull(temaVisible(oscuro = false, tema = null))
    }

    @Test
    fun color_de_un_codigo_hexadecimal() {
        assertEquals(Color(0xFF1A5276), colorDeHex("#1a5276"))
        assertEquals(Color(0xFFFFFFFF), colorDeHex("FFFFFF"))
        assertNull(colorDeHex("#fff"))
        assertNull(colorDeHex("rojo"))
        assertNull(colorDeHex(null))
    }
}
