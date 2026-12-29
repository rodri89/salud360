package com.salud360.core.data.pediatria

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 012, T5: lo que ve el médico en la tabla de desarrollo madurativo: el valor del paciente para cada hito (bloque de
 * la web, lo de la consulta que se mira y lo pendiente de otras consultas, D1, D8, D12; sin bloque, como hoy, RF-21),
 * la marca de heredado, «tocar lo confirma», el tramo inicial y cuándo se omite en solo lectura. Las fechas y el orden son
 * los mismos que usa `DesarrolloReglas.php` de la API: por día y, a igual día, el id de la web mayor. Datos inventados.
 */
class DesarrolloDelPacienteTest {

    private val tramos = listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18, 24)
    private val mira = ConsultaQueSeMira(localId = "c-mira", remotoId = "900803")

    private fun web(valor: String, consulta: String, fecha: String) = ValorGuardado(valor, consulta, fecha)
    private fun pendiente(clave: String, valor: String, local: String, remoto: String?, fecha: String) =
        ValorPendiente(clave, valor, local, remoto, LocalDate.parse(fecha))
    private fun previo(clave: String, valor: String, local: String, fecha: String) = ValorPrevio(clave, valor, local, LocalDate.parse(fecha))
    private fun propio(valor: String) = ValorDeHito(valor, heredadoDe = null)
    private fun heredado(valor: String, fecha: String) = ValorDeHito(valor, heredadoDe = LocalDate.parse(fecha))

    // ------------------------------------------------------------------ con bloque (D1, D8, D12, RF-2 a RF-4)

    @Test
    fun lo_de_la_consulta_que_se_mira_gana_siempre() {
        val v = valoresDelPaciente(
            propios = mapOf("dm_75" to "0", "observacion" to "No es un hito"),
            bloque = mapOf("dm_75" to web("1", "900805", "2026-09-20")),
            pendientesDeOtras = listOf(pendiente("dm_75", "1", "c-otra", null, "2026-12-29")),
            previosSinBloque = emptyList(),
            consulta = mira,
        )
        assertEquals(mapOf("dm_75" to propio("0")), v, "D1; la observación no es un hito")
    }

    @Test
    fun un_valor_del_bloque_de_la_consulta_que_se_mira_es_propio() {
        val v = valoresDelPaciente(emptyMap(), mapOf("dm_105" to web("1", "900803", "2026-06-20")), emptyList(), emptyList(), mira)
        assertEquals(propio("1"), v["dm_105"], "RF-3")
        // Y le gana a un pendiente más nuevo de otra consulta (D1).
        val conPendiente = valoresDelPaciente(
            emptyMap(), mapOf("dm_105" to web("1", "900803", "2026-06-20")),
            listOf(pendiente("dm_105", "0", "c-otra", null, "2026-12-29")), emptyList(), mira,
        )
        assertEquals(propio("1"), conPendiente["dm_105"])
    }

    @Test
    fun el_bloque_hereda_con_su_fecha_y_un_no_logrado_tapa_al_logrado_mas_viejo() {
        val v = valoresDelPaciente(
            emptyMap(),
            mapOf("dm_75" to web("0", "900802", "2026-03-20"), "dm_93" to web("1", "900802", "2026-03-20")),
            emptyList(), emptyList(), mira,
        )
        assertEquals(heredado("0", "2026-03-20"), v["dm_75"])
        assertEquals(heredado("1", "2026-03-20"), v["dm_93"])
    }

    @Test
    fun con_bloque_lo_leido_y_enviado_de_otras_consultas_no_cuenta() {
        val v = valoresDelPaciente(
            emptyMap(), bloque = emptyMap(), pendientesDeOtras = emptyList(),
            previosSinBloque = listOf(previo("dm_70", "1", "c-vieja", "2025-12-20")), consulta = mira,
        )
        assertEquals(emptyMap(), v, "D12: con bloque los previos del dispositivo no se usan")
    }

    @Test
    fun pendiente_contra_bloque_por_dia() {
        val bloque = mapOf("dm_93" to web("1", "900802", "2026-03-20"))
        val mas = valoresDelPaciente(emptyMap(), bloque, listOf(pendiente("dm_93", "0", "c-p", "900890", "2026-04-01")), emptyList(), mira)
        assertEquals(heredado("0", "2026-04-01"), mas["dm_93"], "el pendiente es de un día posterior: gana, aunque sea «no logrado»")
        val menos = valoresDelPaciente(emptyMap(), bloque, listOf(pendiente("dm_93", "0", "c-p", "900890", "2026-01-01")), emptyList(), mira)
        assertEquals(heredado("1", "2026-03-20"), menos["dm_93"], "el bloque es de un día posterior")
    }

    @Test
    fun pendiente_contra_bloque_a_igual_dia_gana_el_id_mayor_como_en_la_api() {
        // Los dos son del 2026-06-20 (como 900803 y 900804 en `cargar_t012.sql`).
        val bloque804 = mapOf("dm_105" to web("0", "900804", "2026-06-20"))
        val pend803 = listOf(pendiente("dm_105", "1", "c-803", "900803", "2026-06-20"))
        val otra = ConsultaQueSeMira("c-otra-vista", "900700")
        assertEquals(heredado("0", "2026-06-20"), valoresDelPaciente(emptyMap(), bloque804, pend803, emptyList(), otra)["dm_105"], "gana 900804")
        val bloque803 = mapOf("dm_105" to web("0", "900803", "2026-06-20"))
        val pend804 = listOf(pendiente("dm_105", "1", "c-804", "900804", "2026-06-20"))
        assertEquals(heredado("1", "2026-06-20"), valoresDelPaciente(emptyMap(), bloque803, pend804, emptyList(), otra)["dm_105"], "gana el pendiente de 900804")
    }

    @Test
    fun una_consulta_que_todavia_no_esta_en_la_web_cuenta_como_creada_despues() {
        val v = valoresDelPaciente(
            emptyMap(), mapOf("dm_93" to web("1", "900999", "2026-06-20")),
            listOf(pendiente("dm_93", "0", "c-nueva", null, "2026-06-20")), emptyList(), mira,
        )
        assertEquals(heredado("0", "2026-06-20"), v["dm_93"])
        val enBlanco = valoresDelPaciente(
            emptyMap(), mapOf("dm_93" to web("1", "900999", "2026-06-20")),
            listOf(pendiente("dm_93", "0", "c-nueva", "", "2026-06-20")), emptyList(), mira,
        )
        assertEquals(heredado("0", "2026-06-20"), enBlanco["dm_93"], "un remoto vacío es lo mismo que sin remoto")
    }

    @Test
    fun de_la_misma_consulta_gana_el_pendiente() {
        val v = valoresDelPaciente(
            emptyMap(), mapOf("dm_93" to web("1", "900802", "2026-03-20")),
            listOf(pendiente("dm_93", "0", "c-802", "900802", "2026-03-20")), emptyList(), mira,
        )
        assertEquals(heredado("0", "2026-03-20"), v["dm_93"], "RF-4")
    }

    @Test
    fun entre_pendientes_de_otras_consultas_tambien_gana_el_mas_reciente_y_no_cuentan_los_de_la_que_se_mira() {
        val v = valoresDelPaciente(
            emptyMap(), emptyMap(),
            listOf(
                pendiente("dm_70", "1", "c-a", "900801", "2025-12-20"),
                pendiente("dm_70", "0", "c-b", "900802", "2026-03-20"),
                pendiente("dm_71", "1", "c-mira", "900803", "2026-06-20"), // de la que se mira: es propio, no pendiente de otra
            ),
            emptyList(), mira,
        )
        assertEquals(mapOf("dm_70" to heredado("0", "2026-03-20")), v)
    }

    @Test
    fun una_fecha_del_bloque_que_no_se_entiende_pierde_contra_un_pendiente() {
        val v = valoresDelPaciente(emptyMap(), mapOf("dm_93" to web("1", "900802", "")), listOf(pendiente("dm_93", "0", "c-p", "900001", "2020-01-01")), emptyList(), mira)
        assertEquals(heredado("0", "2020-01-01"), v["dm_93"])
        val solo = valoresDelPaciente(emptyMap(), mapOf("dm_93" to web("1", "900802", "basura")), emptyList(), emptyList(), mira)
        assertEquals(ValorDeHito("1", heredadoDe = null, sinFecha = true), solo["dm_93"], "se ve el valor, sin leyenda")
    }

    @Test
    fun valores_que_no_son_cero_ni_uno_no_cuentan() {
        val v = valoresDelPaciente(
            mapOf("dm_70" to "2"), mapOf("dm_71" to web("x", "900802", "2026-03-20")),
            listOf(pendiente("dm_75", "", "c-p", null, "2026-12-29")), emptyList(), mira,
        )
        assertEquals(emptyMap(), v)
    }

    // ------------------------------------------------------------------ sin bloque (RF-21, D18)

    @Test
    fun sin_bloque_como_hoy_pero_con_la_marca_de_heredado() {
        val v = valoresDelPaciente(
            propios = mapOf("dm_70" to "1"),
            bloque = null,
            pendientesDeOtras = listOf(pendiente("dm_71", "1", "c-p", null, "2026-12-29")), // ya viene en los previos
            previosSinBloque = listOf(
                previo("dm_70", "0", "c-1", "2026-01-01"),
                previo("dm_71", "1", "c-2", "2026-02-02"),
                previo("dm_71", "0", "c-1", "2026-01-01"),
            ),
            consulta = mira,
        )
        assertEquals(mapOf("dm_70" to propio("1"), "dm_71" to heredado("1", "2026-02-02")), v)
    }

    // ------------------------------------------------------------------ marca, leyenda y tocar (RF-6, RF-9, RF-10, D6, D7, D16)

    @Test
    fun la_marca_solo_en_los_logrados_heredados_y_la_leyenda_en_dd_mm_aaaa() {
        assertTrue(marcaVisible(heredado("1", "2026-03-20")))
        assertFalse(marcaVisible(heredado("0", "2026-03-20")), "D7")
        assertFalse(marcaVisible(propio("1")))
        assertFalse(marcaVisible(null))
        assertTrue(marcaVisible(ValorDeHito("1", null, sinFecha = true)), "un logrado heredado sin fecha también va atenuado")
        assertFalse(marcaVisible(ValorDeHito("0", null, sinFecha = true)), "un «no logrado» heredado sin fecha, sin marca (D7)")
        assertNull(leyendaDe(ValorDeHito("1", null, sinFecha = true)), "sin fecha no hay leyenda")
        assertEquals("de la consulta del 05/03/2026", leyendaDe(ValorDeHito("1", LocalDate(2026, 3, 5))))
        assertNull(leyendaDe(ValorDeHito("1", null)), "propio: sin leyenda")
        assertNull(leyendaDe(ValorDeHito("0", LocalDate(2026, 3, 5))), "«no logrado» heredado: sin leyenda")
        assertEquals("de la consulta del 05/03/2026", leyenda(LocalDate(2026, 3, 5)))
    }

    @Test
    fun tocar_lo_confirma() {
        assertEquals("1", alTocar(heredado("1", "2026-03-20")), "RF-9: el primer toque sobre un logrado heredado guarda «logrado»")
        assertEquals("1", alTocar(heredado("0", "2026-03-20")), "RF-10: «no logrado» heredado pasa a logrado")
        assertEquals("1", alTocar(null), "sin valor")
        assertEquals("0", alTocar(propio("1")), "propio: alterna")
        assertEquals("1", alTocar(propio("0")))
        assertEquals("1", alTocar(ValorDeHito("1", null, sinFecha = true)), "un valor heredado sin fecha también se confirma")
    }

    // ------------------------------------------------------------------ tramo inicial (RF-11, RF-12, RF-13, D5, D9)

    @Test
    fun la_edad_guardada_vale_si_es_mayor_que_cero() {
        assertFalse(edadGuardadaValida(null))
        assertFalse(edadGuardadaValida(0))
        assertFalse(edadGuardadaValida(-2))
        assertTrue(edadGuardadaValida(1))
        assertTrue(edadGuardadaValida(30))
    }

    @Test
    fun el_tramo_de_una_edad_es_el_mayor_que_no_la_supera() {
        assertEquals(0, tramoDe(0, tramos))
        assertEquals(7, tramoDe(8, tramos))
        assertEquals(9, tramoDe(11, tramos))
        assertEquals(24, tramoDe(30, tramos))
        assertEquals(0, tramoDe(-1, tramos))
    }

    @Test
    fun tramo_inicial_con_hitos_el_de_la_web_y_si_no_el_del_primer_toque() {
        assertEquals(9, tramoInicial(tramoWeb = 9, tramoPrimerToque = 12, edadGuardada = 30, edadPorNacimiento = 18, tramos = tramos))
        assertEquals(12, tramoInicial(null, 12, 30, 18, tramos), "sin lo de la web: el del primer hito guardado en el dispositivo")
    }

    @Test
    fun tramo_inicial_sin_hitos_por_edad_guardada_nacimiento_o_menor_de_un_mes() {
        assertEquals(24, tramoInicial(null, null, edadGuardada = 30, edadPorNacimiento = 6, tramos = tramos), "edad guardada 30 → 24")
        assertEquals(6, tramoInicial(null, null, edadGuardada = 0, edadPorNacimiento = 6, tramos = tramos), "0 no vale: por nacimiento")
        assertEquals(15, tramoInicial(null, null, edadGuardada = -2, edadPorNacimiento = 16, tramos = tramos), "-2 no vale")
        assertEquals(0, tramoInicial(null, null, edadGuardada = -2, edadPorNacimiento = null, tramos = tramos), "«Menor de 1 mes»")
        assertEquals(0, tramoInicial(null, null, null, null, tramos))
    }

    @Test
    fun el_tramo_que_llega_tarde_no_mueve_la_tabla_si_el_medico_ya_eligio() {
        assertEquals(12, tramoVisible(elegido = 12, inicial = 6), "RF-13")
        assertEquals(6, tramoVisible(elegido = null, inicial = 6))
    }

    // ------------------------------------------------------------------ solo lectura (RF-15, D11)

    @Test
    fun en_solo_lectura_se_omite_solo_sin_ningun_hito_ni_observacion() {
        assertTrue(omitirEnSoloLectura(hayHitoCargado = false, observacion = " "))
        assertFalse(omitirEnSoloLectura(hayHitoCargado = true, observacion = ""))
        assertFalse(omitirEnSoloLectura(hayHitoCargado = false, observacion = "Camina con apoyo"))
        assertTrue(hayHitoCargado(mapOf("dm_70" to heredado("0", "2026-03-20"))), "un «no logrado» es un hito cargado")
        assertFalse(hayHitoCargado(emptyMap()))
    }
}
