package com.salud360.core.data.pediatria

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 012, T7: lo que recibe la sección de desarrollo madurativo de una consulta, armado con las reglas de la T5 a partir
 * de lo que junta el repositorio (registro guardado, pendientes y previos) y de lo propio de la consulta en memoria. Sin
 * red ni base. Datos inventados.
 */
class DesarrolloDeLaConsultaTest {

    private val tramos = listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18, 24)
    private val consulta = ConsultaQueSeMira("c-88", "88")

    private fun registro(conBloque: Boolean = true, valores: Map<String, ValorGuardado> = emptyMap(), tramos: Map<String, Int> = emptyMap(),
                         edades: Map<String, Int> = emptyMap(), primerToque: Map<String, Int> = emptyMap()) =
        RegistroDesarrollo(conBloque, 1, valores, tramos, edades, primerToque)

    private fun armar(entrada: EntradaDesarrollo, propios: Map<String, String> = emptyMap(), edadPorNacimiento: Int? = null, error: String? = null) =
        armarDesarrolloDeLaConsulta(entrada, propios, consulta, edadPorNacimiento, tramos, error)

    @Test
    fun con_bloque_usa_el_bloque_lo_pendiente_y_el_tramo_de_la_web_de_esta_consulta() {
        val d = armar(EntradaDesarrollo(
            registro = registro(
                valores = mapOf("dm_93" to ValorGuardado("1", "80", "2026-03-20")),
                tramos = mapOf("88" to 9, "80" to 6), edades = mapOf("88" to 30), primerToque = mapOf("c-88" to 12),
            ),
            pendientes = listOf(ValorPendiente("dm_70", "1", "c-90", null, LocalDate(2026, 12, 1))),
            previos = listOf(ValorPrevio("dm_75", "1", "c-80", LocalDate(2026, 3, 20))),
        ), propios = mapOf("dm_105" to "0", "observacion" to "Camina"))
        assertEquals(setOf("dm_93", "dm_70", "dm_105"), d.valores.keys, "con bloque los previos no cuentan (D12)")
        assertEquals(LocalDate(2026, 3, 20), d.valores["dm_93"]?.heredadoDe)
        assertEquals(9, d.tramoInicial, "el de la web manda sobre el primer toque y la edad (RF-11)")
        assertEquals("Camina", d.observacion)
        assertTrue(d.conBloque)
        assertTrue(d.hayHitoCargado)
        assertNull(d.error)
    }

    @Test
    fun sin_bloque_como_hoy_y_el_tramo_por_el_primer_toque_o_la_edad() {
        val d = armar(EntradaDesarrollo(
            registro = registro(conBloque = false, edades = mapOf("88" to 30)),
            pendientes = emptyList(),
            previos = listOf(ValorPrevio("dm_75", "1", "c-80", LocalDate(2026, 3, 20))),
        ))
        assertEquals(mapOf("dm_75" to ValorDeHito("1", LocalDate(2026, 3, 20))), d.valores, "RF-21")
        assertEquals(24, d.tramoInicial, "edad guardada 30 → tramo de 24")
        assertFalse(d.conBloque)
        val conToque = armar(EntradaDesarrollo(registro(conBloque = false, edades = mapOf("88" to 30), primerToque = mapOf("c-88" to 6)), emptyList(), emptyList()))
        assertEquals(6, conToque.tramoInicial, "el primer hito guardado en el dispositivo")
    }

    @Test
    fun sin_nada_guardado_tramo_por_nacimiento_o_menor_de_un_mes() {
        assertEquals(15, armar(EntradaDesarrollo(null, emptyList(), emptyList()), edadPorNacimiento = 16).tramoInicial)
        assertEquals(0, armar(EntradaDesarrollo(null, emptyList(), emptyList())).tramoInicial)
        assertEquals(6, armar(EntradaDesarrollo(registro(edades = mapOf("88" to -2)), emptyList(), emptyList()), edadPorNacimiento = 6).tramoInicial, "-2 no vale")
    }

    @Test
    fun el_error_de_lectura_pasa_tal_cual_y_lo_guardado_se_sigue_usando() {
        val d = armar(EntradaDesarrollo(registro(valores = mapOf("dm_93" to ValorGuardado("1", "80", "2026-03-20"))), emptyList(), emptyList()), error = "No se pudo leer")
        assertEquals("No se pudo leer", d.error)
        assertEquals(setOf("dm_93"), d.valores.keys, "RF-22: el último bloque guardado")
    }

    @Test
    fun una_consulta_que_todavia_no_esta_en_la_web_no_tiene_tramo_ni_edad_de_la_web() {
        val nueva = ConsultaQueSeMira("c-nueva", null)
        val d = armarDesarrolloDeLaConsulta(
            EntradaDesarrollo(registro(tramos = mapOf("88" to 9), edades = mapOf("88" to 30)), emptyList(), emptyList()),
            emptyMap(), nueva, edadPorNacimiento = 7, tramos = tramos, error = null,
        )
        assertEquals(7, d.tramoInicial)
    }

    @Test
    fun es_el_primer_hito_de_la_consulta_si_todavia_no_tiene_ninguno_propio() {
        assertTrue(esPrimerHito(mapOf("observacion" to "Algo")))
        assertFalse(esPrimerHito(mapOf("dm_70" to "0")), "un «no logrado» propio ya es un hito")
        assertTrue(esPrimerHito(mapOf("dm_70" to "")), "un valor vacío no cuenta")
    }
}
