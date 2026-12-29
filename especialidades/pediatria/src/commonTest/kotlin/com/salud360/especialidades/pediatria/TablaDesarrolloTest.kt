package com.salud360.especialidades.pediatria

import com.salud360.core.data.pediatria.ValorDeHito
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 012, T8: cómo se dibuja cada hito de un tramo en la tabla de desarrollo madurativo: tildado o no, la marca de
 * heredado (tilde atenuado y leyenda) solo en los logrados heredados, y la tabla completa también en solo lectura (RF-6,
 * RF-14, D7). Usa el catálogo real de la app. Datos inventados.
 */
class TablaDesarrolloTest {

    private val heredado = ValorDeHito("1", LocalDate(2026, 3, 5))

    @Test
    fun el_tramo_trae_todos_sus_hitos_en_las_cuatro_columnas_con_o_sin_valor() {
        val columnas = celdasDelTramo(6, emptyMap())
        assertEquals(TipoHito.entries.toList(), columnas.map { it.first })
        assertEquals(HitosDesarrollo.hitosDeTramo(6).map { it.id }.toSet(), columnas.flatMap { it.second }.map { it.hito.id }.toSet(),
            "RF-14: la tabla completa, también lo sin tildar")
        assertTrue(columnas.flatMap { it.second }.none { it.tildado })
    }

    @Test
    fun logrado_propio_tildado_sin_marca_y_no_logrado_sin_tildar() {
        val celdas = celdasDelTramo(6, mapOf("dm_70" to ValorDeHito("1", null), "dm_71" to ValorDeHito("0", null))).flatMap { it.second }.associateBy { it.hito.id }
        assertTrue(celdas.getValue(70).tildado)
        assertFalse(celdas.getValue(70).atenuado)
        assertNull(celdas.getValue(70).leyenda)
        assertFalse(celdas.getValue(71).tildado)
        assertEquals(ValorDeHito("0", null), celdas.getValue(71).valor, "la celda guarda el valor para el toque")
    }

    @Test
    fun logrado_heredado_atenuado_con_leyenda_y_no_logrado_heredado_sin_nada() {
        val celdas = celdasDelTramo(6, mapOf("dm_70" to heredado, "dm_71" to ValorDeHito("0", LocalDate(2026, 3, 5)))).flatMap { it.second }.associateBy { it.hito.id }
        assertTrue(celdas.getValue(70).tildado)
        assertTrue(celdas.getValue(70).atenuado)
        assertEquals("de la consulta del 05/03/2026", celdas.getValue(70).leyenda)
        assertFalse(celdas.getValue(71).tildado)
        assertFalse(celdas.getValue(71).atenuado, "D7")
        assertNull(celdas.getValue(71).leyenda)
    }

    @Test
    fun un_heredado_sin_fecha_se_ve_tildado_atenuado_y_sin_leyenda() {
        val celda = celdasDelTramo(6, mapOf("dm_70" to ValorDeHito("1", null, sinFecha = true))).flatMap { it.second }.single { it.hito.id == 70 }
        assertTrue(celda.tildado)
        assertTrue(celda.atenuado, "es heredado: no se ve como propio")
        assertNull(celda.leyenda, "sin fecha no hay leyenda")
    }

    @Test
    fun los_valores_de_otro_tramo_no_aparecen() {
        val celdas = celdasDelTramo(9, mapOf("dm_70" to heredado)).flatMap { it.second }
        assertTrue(celdas.none { it.hito.id == 70 })
    }

    @Test
    fun la_cantidad_de_filas_es_la_de_la_columna_mas_larga() {
        val columnas = celdasDelTramo(12, emptyMap())
        assertEquals(columnas.maxOf { it.second.size }, filasDeLaTabla(columnas))
    }
}
