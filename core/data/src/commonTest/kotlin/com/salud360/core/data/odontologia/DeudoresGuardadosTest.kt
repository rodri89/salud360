package com.salud360.core.data.odontologia

import com.salud360.core.data.admin.AlmacenDeTexto
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El último listado de Deudores guardado por servidor de odontología y médico (spec 103, T7, RF-41, RF-41b, RF-42, RF-45). */
class DeudoresGuardadosTest {
    private class Almacen : AlmacenDeTexto {
        val datos = mutableMapOf<String, String>()
        override fun leer(clave: String) = datos[clave]
        override fun guardar(clave: String, valor: String) { datos[clave] = valor }
        override fun borrar(clave: String) { datos.remove(clave) }
    }

    private val local = "http://localhost:8888/odontologia/public/index.php"
    private val listado = ListadoDeDeudores(
        listOf(Deudor(5, "PRUEBA C", "DOS", "99000602", "", 130050, LocalDate(2026, 10, 5)), Deudor(4, "PRUEBA B", "UNO", "99000601", "", 70000, null)),
        cantidad = 2, total = 200050, incompleta = false, actualizado = 1_796_159_100_000L,
    )

    @Test
    fun se_guarda_y_se_lee_por_servidor_y_medico() {
        val a = Almacen()
        DeudoresGuardados(a, local).guardar("tobb-m43", listado)
        assertEquals(listado, DeudoresGuardados(a, "$local/").leer("tobb-m43"), "la barra final no cambia el servidor")
        assertNull(DeudoresGuardados(a, local).leer("tobb-m44"), "otro médico no lo ve")
        assertNull(DeudoresGuardados(a, "https://odontologia.ejemplo.test").leer("tobb-m43"), "otro servidor (otro entorno) tampoco")
        assertTrue(a.datos.keys.single().startsWith("odo_deudores_"))
    }

    @Test
    fun un_guardado_ilegible_no_se_muestra_y_un_listado_nuevo_reemplaza_al_viejo() {
        val a = Almacen()
        val g = DeudoresGuardados(a, local)
        g.guardar("tobb-m43", listado)
        val nuevo = listado.copy(deudores = listado.deudores.take(1), cantidad = 1, total = 130050, actualizado = listado.actualizado + 1)
        g.guardar("tobb-m43", nuevo)
        assertEquals(nuevo, g.leer("tobb-m43"))
        a.datos[a.datos.keys.single()] = "{roto"
        assertNull(g.leer("tobb-m43"))
    }
}
