package com.salud360.core.data.odontologia

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Spec 101 RF-31, RF-33 a RF-37 y RF-39 (T1): las piezas del odontograma, su disposición y lo que hace cada gesto sobre una
 * pieza. Los gestos son puros: la pantalla decide qué zona se tocó (caras o trazos de la cruz) y llama a la operación.
 */
class OdontogramaTest {

    // ---------- Piezas y disposición (RF-31) ----------

    @Test
    fun adultos_en_el_orden_de_la_web() {
        assertEquals(listOf(18, 17, 16, 15, 14, 13, 12, 11), ODONTOGRAMA_ADULTOS.arriba.izquierda)
        assertEquals(listOf(21, 22, 23, 24, 25, 26, 27, 28), ODONTOGRAMA_ADULTOS.arriba.derecha)
        assertEquals(listOf(48, 47, 46, 45, 44, 43, 42, 41), ODONTOGRAMA_ADULTOS.abajo.izquierda)
        assertEquals(listOf(31, 32, 33, 34, 35, 36, 37, 38), ODONTOGRAMA_ADULTOS.abajo.derecha)
    }

    @Test
    fun ninos_en_el_orden_de_la_web() {
        assertEquals(listOf(55, 54, 53, 52, 51), ODONTOGRAMA_NINOS.arriba.izquierda)
        assertEquals(listOf(61, 62, 63, 64, 65), ODONTOGRAMA_NINOS.arriba.derecha)
        assertEquals(listOf(85, 84, 83, 82, 81), ODONTOGRAMA_NINOS.abajo.izquierda)
        assertEquals(listOf(71, 72, 73, 74, 75), ODONTOGRAMA_NINOS.abajo.derecha)
    }

    @Test
    fun siempre_los_dos_odontogramas_primero_adultos() {
        assertEquals(listOf(ODONTOGRAMA_ADULTOS, ODONTOGRAMA_NINOS), ODONTOGRAMAS)
    }

    @Test
    fun son_52_piezas_fdi_sin_repetir() {
        assertEquals(52, PIEZAS_ODONTOGRAMA.size)
        assertEquals(52, PIEZAS_ODONTOGRAMA.toSet().size)
        val esperadas = (11..18) + (21..28) + (31..38) + (41..48) + (51..55) + (61..65) + (71..75) + (81..85)
        assertEquals(esperadas.toSet(), PIEZAS_ODONTOGRAMA.toSet())
    }

    @Test
    fun la_fila_de_arriba_y_la_de_abajo() {
        // RF-32: en las de arriba el casillero va sobre el número; en las de abajo, en espejo.
        listOf(18, 11, 21, 28, 55, 51, 61, 65).forEach { assertTrue(esPiezaDeArriba(it), "$it es de arriba") }
        listOf(48, 41, 31, 38, 85, 81, 71, 75).forEach { assertFalse(esPiezaDeArriba(it), "$it es de abajo") }
    }

    // ---------- Odontograma en blanco (RF-39) ----------

    @Test
    fun sin_odontograma_todo_en_blanco() {
        val vacio = OdontogramaPaciente()
        assertEquals("", vacio.tiempoEstimado)
        assertEquals("", vacio.planTratamiento)
        PIEZAS_ODONTOGRAMA.forEach { numero ->
            val pieza = vacio.pieza(numero)
            Cara.entries.forEach { assertEquals(ColorCara.BLANCO, pieza.color(it), "pieza $numero, cara $it") }
            assertEquals(Cruz.SIN, pieza.cruz)
            assertFalse(pieza.tilde)
            assertEquals("", pieza.casillero)
            assertTrue(pieza.enBlanco)
        }
    }

    // ---------- Caras (RF-33) ----------

    @Test
    fun cada_toque_avanza_el_color_blanco_azul_rojo_blanco() {
        Cara.entries.forEach { cara ->
            val azul = EstadoPieza().tocarCara(cara)
            assertEquals(ColorCara.AZUL, azul.color(cara))
            val rojo = azul.tocarCara(cara)
            assertEquals(ColorCara.ROJO, rojo.color(cara))
            val blanco = rojo.tocarCara(cara)
            assertEquals(ColorCara.BLANCO, blanco.color(cara))
            assertTrue(blanco.enBlanco, "volver a blanco deja la pieza sin nada marcado")
        }
    }

    @Test
    fun tocar_una_cara_no_cambia_las_otras() {
        val pieza = EstadoPieza().tocarCara(Cara.SUPERIOR).tocarCara(Cara.DERECHA).tocarCara(Cara.DERECHA)
        assertEquals(ColorCara.AZUL, pieza.color(Cara.SUPERIOR))
        assertEquals(ColorCara.ROJO, pieza.color(Cara.DERECHA))
        assertEquals(ColorCara.BLANCO, pieza.color(Cara.INFERIOR))
        assertEquals(ColorCara.BLANCO, pieza.color(Cara.IZQUIERDA))
        assertEquals(ColorCara.BLANCO, pieza.color(Cara.CENTRO))
    }

    @Test
    fun con_cruz_las_caras_de_afuera_siguen_cambiando() {
        val conCruz = EstadoPieza(cruz = Cruz.ROJA)
        listOf(Cara.SUPERIOR, Cara.INFERIOR, Cara.IZQUIERDA, Cara.DERECHA).forEach { cara ->
            val tocada = conCruz.tocarCara(cara)
            assertEquals(ColorCara.AZUL, tocada.color(cara))
            assertEquals(Cruz.ROJA, tocada.cruz, "tocar una cara no cambia la cruz")
        }
    }

    @Test
    fun con_cruz_el_centro_esta_tapado_y_no_cambia() {
        val roja = EstadoPieza(caras = mapOf(Cara.CENTRO to ColorCara.AZUL), cruz = Cruz.ROJA)
        assertEquals(roja, roja.tocarCara(Cara.CENTRO))
        val negra = roja.copy(cruz = Cruz.NEGRA)
        assertEquals(negra, negra.tocarCara(Cara.CENTRO))
    }

    // ---------- Pulsación larga en el centro (RF-34, DW-1) ----------

    @Test
    fun pulsacion_larga_sin_cruz_pone_la_cruz_roja() {
        val pieza = EstadoPieza().pulsacionLargaCentro()
        assertEquals(Cruz.ROJA, pieza.cruz)
    }

    @Test
    fun pulsacion_larga_no_cambia_el_color_del_centro() {
        assertEquals(ColorCara.BLANCO, EstadoPieza().pulsacionLargaCentro().color(Cara.CENTRO))
        val azul = EstadoPieza(caras = mapOf(Cara.CENTRO to ColorCara.AZUL))
        assertEquals(ColorCara.AZUL, azul.pulsacionLargaCentro().color(Cara.CENTRO))
    }

    @Test
    fun pulsacion_larga_con_cruz_no_hace_nada() {
        val roja = EstadoPieza(cruz = Cruz.ROJA)
        assertEquals(roja, roja.pulsacionLargaCentro())
        val negra = EstadoPieza(caras = mapOf(Cara.CENTRO to ColorCara.ROJO), cruz = Cruz.NEGRA)
        assertEquals(negra, negra.pulsacionLargaCentro())
    }

    // ---------- Cruz (RF-35) ----------

    @Test
    fun tocar_la_cruz_avanza_roja_negra_sin() {
        val negra = EstadoPieza(cruz = Cruz.ROJA).tocarCruz()
        assertEquals(Cruz.NEGRA, negra.cruz)
        val sin = negra.tocarCruz()
        assertEquals(Cruz.SIN, sin.cruz)
        assertTrue(sin.enBlanco)
    }

    @Test
    fun sin_cruz_no_hay_trazos_que_tocar() {
        val pieza = EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.ROJO))
        assertEquals(pieza, pieza.tocarCruz())
    }

    @Test
    fun cara_y_cruz_se_guardan_por_separado_y_al_quitar_la_cruz_el_centro_conserva_su_color() {
        val pieza = EstadoPieza()
            .tocarCara(Cara.CENTRO) // azul
            .pulsacionLargaCentro() // cruz roja
            .tocarCara(Cara.CENTRO) // tapado: no cambia
            .tocarCruz() // negra
            .tocarCruz() // sin
        assertEquals(Cruz.SIN, pieza.cruz)
        assertEquals(ColorCara.AZUL, pieza.color(Cara.CENTRO))
        assertEquals(ColorCara.ROJO, pieza.tocarCara(Cara.CENTRO).color(Cara.CENTRO), "sin cruz el centro vuelve a responder")
    }

    // ---------- Tilde (RF-36) ----------

    @Test
    fun tocar_el_numero_prende_y_apaga_el_tilde() {
        val prendido = EstadoPieza().tocarNumero()
        assertTrue(prendido.tilde)
        assertFalse(prendido.enBlanco)
        val apagado = prendido.tocarNumero()
        assertFalse(apagado.tilde)
        assertTrue(apagado.enBlanco)
    }

    @Test
    fun el_tilde_no_toca_caras_ni_cruz_ni_casillero() {
        val pieza = EstadoPieza(caras = mapOf(Cara.IZQUIERDA to ColorCara.AZUL), cruz = Cruz.NEGRA, casillero = "ab")
        assertEquals(pieza.copy(tilde = true), pieza.tocarNumero())
    }

    // ---------- Casillero (RF-37) ----------

    @Test
    fun el_casillero_guarda_hasta_2_caracteres_tal_cual() {
        assertEquals("a", EstadoPieza().escribirCasillero("a").casillero)
        assertEquals("aB", EstadoPieza().escribirCasillero("aB").casillero, "sin pasar a mayúsculas")
        assertEquals("x ", EstadoPieza().escribirCasillero("x ").casillero, "sin recortar espacios")
    }

    @Test
    fun pegar_mas_de_2_caracteres_conserva_los_2_primeros() {
        assertEquals("ca", EstadoPieza().escribirCasillero("caries").casillero)
    }

    @Test
    fun borrar_el_casillero_lo_deja_vacio() {
        val pieza = EstadoPieza().escribirCasillero("ok").escribirCasillero("")
        assertEquals("", pieza.casillero)
        assertTrue(pieza.enBlanco)
    }

    // ---------- Sobre el odontograma del paciente ----------

    @Test
    fun cambiar_una_pieza_no_toca_las_demas() {
        val odontograma = OdontogramaPaciente().cambiarPieza(16) { it.tocarCara(Cara.CENTRO) }
        assertEquals(ColorCara.AZUL, odontograma.pieza(16).color(Cara.CENTRO))
        assertEquals(ColorCara.BLANCO, odontograma.pieza(26).color(Cara.CENTRO))
        assertEquals(ColorCara.BLANCO, odontograma.pieza(55).color(Cara.CENTRO))
    }

    @Test
    fun una_pieza_que_vuelve_a_blanco_deja_de_figurar_como_marcada() {
        val marcada = OdontogramaPaciente().cambiarPieza(71) { it.tocarNumero() }
        assertEquals(setOf(71), marcada.piezas.keys)
        val desmarcada = marcada.cambiarPieza(71) { it.tocarNumero() }
        assertTrue(desmarcada.piezas.isEmpty())
        assertEquals(OdontogramaPaciente(), desmarcada)
    }

    // ---------- Guardar y leer en los campos del registro (RF-30, RF-38, RF-39; T2) ----------

    private fun completo(): OdontogramaPaciente = OdontogramaPaciente(tiempoEstimado = "12 meses ", planTratamiento = "Conductos\ny coronas")
        .cambiarPieza(18) { it.tocarCara(Cara.SUPERIOR).tocarCara(Cara.IZQUIERDA).tocarCara(Cara.IZQUIERDA) }
        .cambiarPieza(26) { it.tocarCara(Cara.CENTRO).pulsacionLargaCentro().tocarCruz() } // centro azul, cruz negra
        .cambiarPieza(41) { it.pulsacionLargaCentro() } // cruz roja
        .cambiarPieza(55) { it.tocarNumero().escribirCasillero("aB") }
        .cambiarPieza(85) { it.escribirCasillero("x") }

    @Test
    fun ida_y_vuelta_conserva_todo() {
        val odontograma = completo()
        assertEquals(odontograma, odontogramaDesdeCampos(odontograma.aCampos()))
    }

    @Test
    fun los_campos_del_registro() {
        val campos = completo().aCampos()
        assertEquals(setOf(CAMPO_TIEMPO_ESTIMADO, CAMPO_PLAN_TRATAMIENTO, CAMPO_PIEZAS), campos.keys)
        assertEquals("12 meses ", campos[CAMPO_TIEMPO_ESTIMADO], "los textos se guardan tal cual")
        assertEquals("Conductos\ny coronas", campos[CAMPO_PLAN_TRATAMIENTO])
    }

    @Test
    fun solo_se_guardan_las_piezas_con_algo_marcado() {
        val piezas = Json.parseToJsonElement(completo().aCampos().getValue(CAMPO_PIEZAS)).jsonObject
        assertEquals(setOf("18", "26", "41", "55", "85"), piezas.keys)
    }

    @Test
    fun una_pieza_desmarcada_no_se_guarda() {
        val odontograma = completo().cambiarPieza(85) { it.escribirCasillero("") }
        val piezas = Json.parseToJsonElement(odontograma.aCampos().getValue(CAMPO_PIEZAS)).jsonObject
        assertFalse("85" in piezas.keys)
    }

    @Test
    fun el_json_de_las_piezas_es_compacto() {
        val piezas = completo().aCampos().getValue(CAMPO_PIEZAS)
        assertFalse(piezas.contains('\n') || piezas.contains(": ") || piezas.contains(", "), piezas)
    }

    @Test
    fun odontograma_en_blanco_se_guarda_sin_piezas_y_se_lee_en_blanco() {
        val campos = OdontogramaPaciente().aCampos()
        assertEquals("{}", campos[CAMPO_PIEZAS])
        assertEquals("", campos[CAMPO_TIEMPO_ESTIMADO])
        assertEquals("", campos[CAMPO_PLAN_TRATAMIENTO])
        assertEquals(OdontogramaPaciente(), odontogramaDesdeCampos(campos))
    }

    @Test
    fun sin_campos_se_lee_en_blanco() {
        assertEquals(OdontogramaPaciente(), odontogramaDesdeCampos(emptyMap()))
    }

    @Test
    fun json_vacio_o_ilegible_se_lee_en_blanco() {
        listOf("", "   ", "{}", "no es json", "{\"18\":", "[1,2,3]", "null", "42").forEach { texto ->
            val leido = odontogramaDesdeCampos(mapOf(CAMPO_PIEZAS to texto, CAMPO_TIEMPO_ESTIMADO to "6 meses"))
            assertTrue(leido.piezas.isEmpty(), "«$texto» se lee sin piezas")
            assertEquals("6 meses", leido.tiempoEstimado, "lo que sí se entiende se conserva")
        }
    }

    @Test
    fun lo_que_no_se_entiende_dentro_de_las_piezas_se_lee_en_blanco() {
        val texto = """{"99":{"tilde":true},"abc":{"tilde":true},"11":"roja","12":{"cruz":"violeta","tilde":"si"},""" +
            """"13":{"caras":{"centro":"verde","lateral":"azul","superior":"rojo"},"cruz":"negra"},"14":{"casillero":"abcd"},"15":{}}"""
        val leido = odontogramaDesdeCampos(mapOf(CAMPO_PIEZAS to texto))
        assertEquals(setOf(13, 14), leido.piezas.keys, "piezas fuera del odontograma, mal formadas o sin nada no figuran")
        assertEquals(EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.ROJO), cruz = Cruz.NEGRA), leido.pieza(13))
        assertEquals("ab", leido.pieza(14).casillero, "el casillero nunca pasa de 2 caracteres")
        assertTrue(leido.pieza(12).enBlanco)
    }
}
