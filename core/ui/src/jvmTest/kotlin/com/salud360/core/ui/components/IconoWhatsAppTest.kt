package com.salud360.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * El ícono de WhatsApp propio (sin dependencias): el trazado se entiende, ocupa la grilla de 24 y el verde es el de la marca. Deja
 * el mismo trazado como SVG en el directorio temporal para verlo (por ejemplo con `qlmanage -t`).
 */
class IconoWhatsAppTest {
    @Test
    fun el_trazado_se_entiende_y_queda_en_24_x_24() {
        val icono = IconoWhatsApp
        assertEquals(24f to 24f, icono.viewportWidth to icono.viewportHeight)
        val camino = assertIs<VectorPath>(icono.root.single())
        assertTrue(camino.pathData.size > 20, "el glifo completo: globo y teléfono (${camino.pathData.size} nodos)")
        assertEquals(3, camino.pathData.count { it is PathNode.MoveTo || it is PathNode.RelativeMoveTo }, "tres contornos: teléfono, globo interior y exterior")
        assertEquals(Color(0xFF25D366), VerdeWhatsApp)
        val svg = File(System.getProperty("java.io.tmpdir"), "icono-whatsapp.svg")
        svg.writeText(
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="256" height="256"><path fill="#25D366" d="$TRAZADO_WHATSAPP"/></svg>""",
        )
        println("IconoWhatsAppTest: SVG en ${svg.absolutePath}")
    }
}
