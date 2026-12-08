package com.salud360.core.data.repos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 009, RF-16, RF-18 y RF-18b: qué ficha de una HC se abre cuando el paciente tiene fichas gemelas, y los textos del
 * aviso y del cartel. Todo puro. Datos inventados.
 */
class FichasGemelasTest {

    private val principal = RegistroParaUnir(
        "tobb-p7", "99000101", nombre = "ANA", apellido = "PRUEBA", fechaNacimiento = "2015-03-01", fichas = mapOf("pediatria" to "20"),
    )
    private val satelite = RegistroParaUnir(
        "hc-pediatria-p9", "99000101", nombre = "ANITA", apellido = "PRUEBA", fechaNacimiento = "1000-01-01",
        fichas = mapOf("pediatria" to "9", "clinica" to "5"), gemelaDe = "tobb-p7",
    )
    private val sateliteSinPediatria = RegistroParaUnir(
        "hc-odontologia-p3", "99000101", fichas = mapOf("odontologia" to "3"), gemelaDe = "tobb-p7",
    )
    private val grupo = listOf(principal, satelite, sateliteSinPediatria)

    // ---- opcionesDeFicha ----

    @Test
    fun rf16_las_opciones_son_los_registros_del_grupo_con_ficha_de_esa_hc_ordenadas_por_numero_de_ficha() {
        val r = opcionesDeFicha(grupo, "pediatria")

        assertEquals(listOf("hc-pediatria-p9" to "9", "tobb-p7" to "20"), r.map { it.registroId to it.ficha }, "9 antes que 20 (como número)")
    }

    @Test
    fun rf16_cada_opcion_muestra_nombre_apellido_fecha_de_nacimiento_y_numero_de_ficha() {
        val r = opcionesDeFicha(grupo, "pediatria")

        assertEquals(OpcionDeFicha("tobb-p7", "20", "ANA PRUEBA", "01/03/2015"), r.last())
        assertNull(r.first().nacimiento, "1000-01-01 es la fecha vacía de la web: no se muestra")
        assertEquals("ANITA PRUEBA", r.first().nombre)
    }

    @Test
    fun rf16_una_hc_que_nadie_del_grupo_tiene_no_da_opciones() {
        assertTrue(opcionesDeFicha(grupo, "gineco").isEmpty())
    }

    @Test
    fun rf16_la_misma_ficha_en_dos_registros_cuenta_una_vez() {
        val repetido = satelite.copy(id = "uuid-1", fichas = mapOf("pediatria" to "20"))

        assertEquals(listOf("9", "20"), opcionesDeFicha(grupo + repetido, "pediatria").map { it.ficha })
    }

    @Test
    fun rf26_hepatologia_es_la_hc_general() {
        assertEquals(listOf("hc-pediatria-p9"), opcionesDeFicha(grupo, "hepatologia").map { it.registroId })
    }

    // ---- fichaAAbrir ----

    @Test
    fun sin_ficha_vinculada_se_abre_como_hoy() {
        assertEquals(FichaAAbrir.SinFicha(olvidarElegida = false), fichaAAbrir(emptyList(), elegida = null))
        assertEquals(FichaAAbrir.SinFicha(olvidarElegida = true), fichaAAbrir(emptyList(), elegida = "tobb-p7"))
    }

    @Test
    fun rf18b_una_sola_ficha_se_abre_sin_preguntar_ni_mostrar_el_aviso() {
        val opciones = opcionesDeFicha(grupo, "clinica")

        val r = assertIs<FichaAAbrir.Abrir>(fichaAAbrir(opciones, elegida = null))

        assertEquals("hc-pediatria-p9", r.opcion.registroId)
        assertFalse(r.conCartel)
        assertFalse(r.olvidarElegida)
    }

    @Test
    fun rf18b_una_sola_ficha_con_una_elegida_que_ya_no_esta_la_olvida_y_abre_esa() {
        val r = assertIs<FichaAAbrir.Abrir>(fichaAAbrir(opcionesDeFicha(grupo, "clinica"), elegida = "tobb-p7"))

        assertEquals("hc-pediatria-p9", r.opcion.registroId)
        assertTrue(r.olvidarElegida)
        assertFalse(r.conCartel)
    }

    @Test
    fun rf16_varias_fichas_sin_elegida_pregunta() {
        val opciones = opcionesDeFicha(grupo, "pediatria")

        assertEquals(FichaAAbrir.Preguntar(opciones, olvidarElegida = false), fichaAAbrir(opciones, elegida = null))
    }

    @Test
    fun rf18_varias_fichas_con_la_elegida_por_el_medico_abre_esa_con_el_cartel() {
        val opciones = opcionesDeFicha(grupo, "pediatria")

        val r = assertIs<FichaAAbrir.Abrir>(fichaAAbrir(opciones, elegida = "tobb-p7"))

        assertEquals("tobb-p7", r.opcion.registroId)
        assertEquals(2, r.numero)
        assertEquals(2, r.total)
        assertTrue(r.conCartel)
        assertFalse(r.olvidarElegida)
    }

    @Test
    fun rf18b_varias_fichas_con_una_elegida_que_ya_no_esta_la_olvida_y_pregunta() {
        val opciones = opcionesDeFicha(grupo, "pediatria")

        assertEquals(FichaAAbrir.Preguntar(opciones, olvidarElegida = true), fichaAAbrir(opciones, elegida = "uuid-que-ya-no-esta"))
    }

    // ---- textos y clave ----

    @Test
    fun rf16_texto_del_aviso() {
        assertEquals(
            "Este paciente tiene 2 fichas en la web de Pediatría con el mismo DNI. Elegí cuál abrir.",
            avisoDeFichasGemelas(2, "Pediatría"),
        )
    }

    @Test
    fun rf18_texto_del_cartel() {
        assertEquals(
            "Este paciente tiene otras fichas en la web de Odontología: estás viendo la ficha 1 de 3",
            cartelDeFichaElegida("Odontología", numero = 1, total = 3),
        )
        assertEquals("Cambiar", TEXTO_CAMBIAR_FICHA)
    }

    @Test
    fun d7_la_eleccion_se_guarda_por_medico() {
        assertEquals("ficha_elegida:tobb-m1", claveDeFichaElegida("tobb-m1"))
        assertTrue(claveDeFichaElegida("tobb-m1") != claveDeFichaElegida("tobb-m2"))
    }
}
