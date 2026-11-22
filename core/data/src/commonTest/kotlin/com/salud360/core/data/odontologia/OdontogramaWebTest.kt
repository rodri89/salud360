package com.salud360.core.data.odontologia

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El odontograma de la web (`cuadrados` y `circulos` tal cual los guarda) al modelo de la 101 (spec 102, T9, RF-43). Zonas
 * del dibujo de la web: `top`, `bottom`, `left`, `right` y `center`, las mismas posiciones para todas las piezas.
 */
class OdontogramaWebTest {

    private fun obj(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    private fun leer(cuadrados: String? = null, circulos: String? = null, tiempo: String = "", plan: String = "") =
        odontogramaDeLaWeb(cuadrados?.let(::obj), circulos?.let(::obj), tiempo, plan)

    // ---------- Formato actual ----------

    @Test
    fun caras_del_formato_actual_0_blanco_1_azul_2_rojo() {
        val o = leer(circulos = """{"11":{"top":1,"bottom":2,"left":0,"right":1,"center":{"color":2,"cruz":0}}}""")
        val p = o.pieza(11)
        assertEquals(ColorCara.AZUL, p.color(Cara.SUPERIOR))
        assertEquals(ColorCara.ROJO, p.color(Cara.INFERIOR))
        assertEquals(ColorCara.BLANCO, p.color(Cara.IZQUIERDA))
        assertEquals(ColorCara.AZUL, p.color(Cara.DERECHA))
        assertEquals(ColorCara.ROJO, p.color(Cara.CENTRO))
        assertEquals(Cruz.SIN, p.cruz)
    }

    @Test
    fun cruz_del_formato_actual_0_sin_1_roja_2_negra() {
        val o = leer(
            circulos = """{"11":{"center":{"color":0,"cruz":1}},"12":{"center":{"color":1,"cruz":2}},"13":{"center":{"color":0,"cruz":0}}}""",
        )
        assertEquals(Cruz.ROJA, o.pieza(11).cruz)
        assertEquals(Cruz.NEGRA, o.pieza(12).cruz)
        // El color del centro se conserva aparte de la cruz.
        assertEquals(ColorCara.AZUL, o.pieza(12).color(Cara.CENTRO))
        assertTrue(o.pieza(13).enBlanco)
    }

    @Test
    fun casillero_y_tilde_del_formato_actual() {
        val o = leer(cuadrados = """{"11":{"check":true,"letras":"aB"},"12":{"check":false,"letras":null},"13":{"check":false,"letras":"C"}}""")
        assertEquals("aB", o.pieza(11).casillero)
        assertTrue(o.pieza(11).tilde)
        assertTrue(o.pieza(12).enBlanco)
        assertEquals("C", o.pieza(13).casillero)
        assertEquals(false, o.pieza(13).tilde)
    }

    @Test
    fun el_casillero_se_queda_con_los_dos_primeros_caracteres_como_el_de_la_app() {
        assertEquals("AB", leer(cuadrados = """{"11":{"check":false,"letras":"ABC"}}""").pieza(11).casillero)
    }

    @Test
    fun tiempo_estimado_y_plan_pasan_tal_cual() {
        val o = leer(tiempo = "3 meses", plan = "Arreglos")
        assertEquals("3 meses", o.tiempoEstimado)
        assertEquals("Arreglos", o.planTratamiento)
    }

    @Test
    fun cuadrados_y_circulos_de_la_misma_pieza_se_juntan() {
        val o = leer(cuadrados = """{"26":{"check":true,"letras":"x"}}""", circulos = """{"26":{"top":2,"center":{"color":0,"cruz":2}}}""")
        assertEquals(EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.ROJO), cruz = Cruz.NEGRA, casillero = "x", tilde = true), o.pieza(26))
    }

    @Test
    fun una_pieza_en_blanco_no_figura_entre_las_marcadas() {
        val o = leer(
            cuadrados = """{"11":{"check":false,"letras":""}}""",
            circulos = """{"11":{"top":0,"left":0,"right":0,"bottom":0,"center":{"cruz":0,"color":0}}}""",
        )
        assertTrue(o.piezas.isEmpty())
    }

    // ---------- Formatos viejos ----------

    @Test
    fun cara_vieja_true_es_azul_y_false_es_blanco() {
        val o = leer(circulos = """{"11":{"top":true,"bottom":false,"left":true,"right":false,"center":true}}""")
        val p = o.pieza(11)
        assertEquals(ColorCara.AZUL, p.color(Cara.SUPERIOR))
        assertEquals(ColorCara.BLANCO, p.color(Cara.INFERIOR))
        assertEquals(ColorCara.AZUL, p.color(Cara.IZQUIERDA))
        assertEquals(ColorCara.AZUL, p.color(Cara.CENTRO))
    }

    @Test
    fun centro_viejo_como_numero_es_su_color_sin_cruz() {
        val o = leer(circulos = """{"11":{"top":0,"center":1},"12":{"center":2},"13":{"center":0}}""")
        assertEquals(ColorCara.AZUL, o.pieza(11).color(Cara.CENTRO))
        assertEquals(ColorCara.ROJO, o.pieza(12).color(Cara.CENTRO))
        assertEquals(Cruz.SIN, o.pieza(12).cruz)
        assertTrue(o.pieza(13).enBlanco)
    }

    @Test
    fun cruz_vieja_true_roja_negra_negra_y_otro_valor_sin_cruz() {
        val o = leer(
            circulos = """{"11":{"center":{"color":false,"cruz":"true"}},"12":{"center":{"color":true,"cruz":"negra"}},
                "13":{"center":{"color":0,"cruz":false}},"14":{"center":{"color":0,"cruz":"roja"}},"15":{"center":{"color":0,"cruz":true}}}""",
        )
        assertEquals(Cruz.ROJA, o.pieza(11).cruz)
        assertEquals(Cruz.NEGRA, o.pieza(12).cruz)
        assertEquals(ColorCara.AZUL, o.pieza(12).color(Cara.CENTRO))
        assertEquals(Cruz.SIN, o.pieza(13).cruz)
        assertEquals(Cruz.SIN, o.pieza(14).cruz)
        assertEquals(Cruz.SIN, o.pieza(15).cruz)
    }

    @Test
    fun numeros_como_texto_se_leen_como_los_lee_la_web() {
        val o = leer(circulos = """{"11":{"top":"2","center":{"color":"1","cruz":"2"}}}""")
        assertEquals(ColorCara.ROJO, o.pieza(11).color(Cara.SUPERIOR))
        assertEquals(ColorCara.AZUL, o.pieza(11).color(Cara.CENTRO))
        assertEquals(Cruz.NEGRA, o.pieza(11).cruz)
    }

    @Test
    fun cuadrado_viejo_que_no_es_objeto_queda_en_blanco_como_en_la_web() {
        // La web solo carga los cuadrados que son objetos: un `true` suelto no prende el tilde.
        val o = leer(cuadrados = """{"11":false,"18":true}""", circulos = """{"18":{"top":1}}""")
        assertTrue(o.pieza(11).enBlanco)
        assertEquals(false, o.pieza(18).tilde)
        assertEquals(ColorCara.AZUL, o.pieza(18).color(Cara.SUPERIOR))
    }

    // ---------- Lo que no se entiende ----------

    @Test
    fun valores_desconocidos_quedan_en_blanco_sin_inventar_marcas() {
        val o = leer(
            circulos = """{"11":{"top":3,"bottom":-1,"left":"azul","right":null,"center":{"color":7,"cruz":5}},
                "12":{"top":1.5,"center":[1,2]},"13":"x","14":null}""",
            cuadrados = """{"11":{"check":"si","letras":5},"13":[1]}""",
        )
        assertTrue(o.piezas.isEmpty(), o.piezas.toString())
    }

    @Test
    fun zonas_desconocidas_se_ignoran_sin_perder_las_demas() {
        val o = leer(circulos = """{"11":{"arriba":2,"top":1,"oclusal":2}}""")
        assertEquals(mapOf(Cara.SUPERIOR to ColorCara.AZUL), o.pieza(11).caras)
    }

    @Test
    fun piezas_que_no_estan_en_el_odontograma_se_ignoran() {
        val o = leer(cuadrados = """{"19":{"check":true,"letras":"A"},"abc":{"check":true}}""", circulos = """{"99":{"top":1},"55":{"top":2}}""")
        assertEquals(setOf(55), o.piezas.keys)
    }

    @Test
    fun sin_cuadrados_ni_circulos_es_un_odontograma_en_blanco() {
        val o = odontogramaDeLaWeb(null, null, "", "")
        assertTrue(o.piezas.isEmpty())
        assertEquals("", o.tiempoEstimado)
    }

    @Test
    fun las_52_piezas_de_la_web_en_blanco_dan_un_odontograma_vacio() {
        val circulos = PIEZAS_ODONTOGRAMA.joinToString(",", "{", "}") {
            """"$it":{"top":0,"left":0,"right":0,"bottom":0,"center":{"cruz":0,"color":0}}"""
        }
        val cuadrados = PIEZAS_ODONTOGRAMA.joinToString(",", "{", "}") { """"$it":{"check":false,"letras":null}""" }
        assertTrue(leer(cuadrados, circulos).piezas.isEmpty())
    }

    @Test
    fun lo_leido_de_la_web_va_y_vuelve_por_los_campos_de_la_101() {
        val o = leer(
            cuadrados = """{"11":{"check":true,"letras":"aB"}}""",
            circulos = """{"11":{"top":1,"center":{"color":2,"cruz":1}},"85":{"right":2}}""",
            tiempo = "3 meses", plan = "Arreglos",
        )
        assertEquals(o, odontogramaDesdeCampos(o.aCampos()))
    }
}
