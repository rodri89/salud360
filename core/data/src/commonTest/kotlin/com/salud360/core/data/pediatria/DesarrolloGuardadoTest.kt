package com.salud360.core.data.pediatria

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.network.hc.HcDesarrolloPaciente
import com.salud360.core.data.network.hc.HcValorDesarrollo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 012, T4: el último bloque `desarrollo_paciente` de cada ficha de pediatría, guardado en el dispositivo (D17): uno
 * por servidor y ficha, reemplazado entero solo por una lectura pedida después (RF-16, RF-17), con las edades de las
 * consultas y el tramo del primer toque, un índice con tope de 200 fichas y el borrado al cerrar sesión o cambiar de
 * entorno. Almacén en mapa, sin red ni base. Datos inventados.
 */
class DesarrolloGuardadoTest {

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private val servidor = "https://pediatria.ejemplo.test/"
    private var reloj = 1_000L

    private fun guardado(almacen: Almacen, servidor: String = this.servidor) = DesarrolloGuardado(almacen, servidor, ahora = { reloj })

    private fun bloque(vararg valores: Pair<String, String>, tramos: Map<String, Int> = mapOf("88" to 6)) = HcDesarrolloPaciente(
        version = 1,
        valores = valores.associate { (clave, valor) -> clave to HcValorDesarrollo(valor, "88", "2026-05-02") },
        tramos = tramos,
    )

    @Test
    fun guarda_el_bloque_de_una_ficha_y_lo_lee() = runTest {
        val almacen = Almacen()
        val g = guardado(almacen)
        val pedido = g.numeroDePedido()
        assertTrue(g.guardarBloque(55, pedido, bloque("dm_93" to "1")))
        val r = g.leer(55)!!
        assertTrue(r.conBloque)
        assertEquals(pedido, r.pedidoEn)
        assertEquals(ValorGuardado("1", "88", "2026-05-02"), r.valores["dm_93"])
        assertEquals(mapOf("88" to 6), r.tramos)
        assertNull(g.leer(56), "otra ficha no tiene nada")
        assertTrue(almacen.valores.keys.contains("pediatria.desarrollo.https://pediatria.ejemplo.test.55"), almacen.valores.keys.toString())
        assertEquals(r, g.observar(55).first())
    }

    @Test
    fun un_bloque_nuevo_reemplaza_entero_al_anterior_sin_mezclar() = runTest {
        val g = guardado(Almacen())
        g.guardarBloque(55, g.numeroDePedido(), bloque("dm_93" to "1", "dm_70" to "0"))
        g.guardarBloque(55, g.numeroDePedido(), bloque("dm_105" to "1", tramos = mapOf("90" to 12)))
        val r = g.leer(55)!!
        assertEquals(setOf("dm_105"), r.valores.keys, "RF-17: no queda nada del anterior")
        assertEquals(mapOf("90" to 12), r.tramos)
    }

    @Test
    fun una_lectura_pedida_antes_que_llega_despues_no_pisa() = runTest {
        val g = guardado(Almacen())
        val viejo = g.numeroDePedido()
        val nuevo = g.numeroDePedido()
        assertTrue(nuevo > viejo)
        assertTrue(g.guardarBloque(55, nuevo, bloque("dm_105" to "1")))
        assertFalse(g.guardarBloque(55, viejo, bloque("dm_93" to "1")), "RF-17: queda el de la lectura pedida última")
        assertEquals(setOf("dm_105"), g.leer(55)!!.valores.keys)
    }

    @Test
    fun el_numero_de_pedido_crece_aunque_el_reloj_no_avance_y_sobrevive_a_otra_sesion() = runTest {
        val almacen = Almacen()
        val g = guardado(almacen)
        val a = g.numeroDePedido()
        val b = g.numeroDePedido()
        assertTrue(b > a)
        g.guardarBloque(55, b, bloque("dm_93" to "1"))
        // Otra sesión de la app (objeto nuevo, mismo almacén) con el reloj más adelante: su lectura reemplaza.
        reloj += 60_000
        val otra = guardado(almacen)
        assertTrue(otra.guardarBloque(55, otra.numeroDePedido(), bloque("dm_70" to "0")))
        assertEquals(setOf("dm_70"), otra.leer(55)!!.valores.keys)
    }

    @Test
    fun las_edades_y_el_tramo_del_primer_toque_se_conservan_al_reemplazar_el_bloque() = runTest {
        val g = guardado(Almacen())
        g.guardarEdades(55, mapOf("88" to 6, "90" to -2))
        g.guardarEdades(55, mapOf("90" to 9))
        assertFalse(g.leer(55)!!.conBloque, "solo edades: todavía sin bloque (RF-21)")
        assertTrue(g.guardarTramoPrimerToque(55, "c-local", 9))
        assertFalse(g.guardarTramoPrimerToque(55, "c-local", 12), "el primero guardado manda")
        g.guardarBloque(55, g.numeroDePedido(), bloque("dm_93" to "1"))
        val r = g.leer(55)!!
        assertEquals(mapOf("88" to 6, "90" to 9), r.edades)
        assertEquals(mapOf("c-local" to 9), r.tramoPrimerToque)
        assertTrue(r.conBloque)
    }

    @Test
    fun con_mas_de_200_fichas_se_borra_la_menos_usada() = runTest {
        val almacen = Almacen()
        val g = guardado(almacen)
        for (ficha in 1L..200L) g.guardarEdades(ficha, mapOf("1" to 1))
        g.guardarEdades(1, mapOf("2" to 2)) // la 1 se vuelve a usar: pasa al final
        g.guardarEdades(201, mapOf("1" to 1))
        assertNull(g.leer(2), "la menos usada se va")
        assertEquals(mapOf("1" to 1, "2" to 2), g.leer(1)?.edades)
        assertEquals(mapOf("1" to 1), g.leer(201)?.edades)
        assertEquals(200, almacen.valores.keys.count { it.startsWith("pediatria.desarrollo.https") }, "tope de 200")
    }

    @Test
    fun borrar_todo_deja_el_almacen_sin_registros_ni_indice() = runTest {
        val almacen = Almacen()
        almacen.guardar("otra.clave", "se queda")
        val g = guardado(almacen)
        g.guardarBloque(55, g.numeroDePedido(), bloque("dm_93" to "1"))
        g.guardarEdades(56, mapOf("1" to 1))
        g.borrarTodo()
        assertEquals(mapOf("otra.clave" to "se queda"), almacen.valores)
        assertNull(g.leer(55))
        assertNull(g.observar(55).first())
    }

    @Test
    fun al_crearse_borra_lo_de_otro_servidor_y_nunca_lo_lee() = runTest {
        val almacen = Almacen()
        val dev = guardado(almacen, "http://localhost:8888/pediatria")
        dev.guardarBloque(55, dev.numeroDePedido(), bloque("dm_93" to "1"))
        val prod = guardado(almacen, servidor)
        assertNull(prod.leer(55), "la clave lleva el servidor")
        assertTrue(almacen.valores.keys.none { it.contains("localhost") }, "RF-16: al cambiar de entorno se borra: ${almacen.valores.keys}")
        prod.guardarBloque(55, prod.numeroDePedido(), bloque("dm_70" to "0"))
        assertEquals(setOf("dm_70"), guardado(almacen, servidor).leer(55)!!.valores.keys, "lo del servidor actual se queda")
    }

    @Test
    fun un_registro_roto_se_trata_como_si_no_hubiera() = runTest {
        val almacen = Almacen()
        almacen.guardar("pediatria.desarrollo.https://pediatria.ejemplo.test.55", "{no es json")
        val g = guardado(almacen)
        assertNull(g.leer(55))
        assertTrue(g.guardarBloque(55, g.numeroDePedido(), bloque("dm_93" to "1")))
    }
}
