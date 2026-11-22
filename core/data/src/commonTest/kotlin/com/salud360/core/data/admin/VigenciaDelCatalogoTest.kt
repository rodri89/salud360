package com.salud360.core.data.admin

import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.model.TobbIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec 007 (T5, RF-3, RF-4, RF-9): la vigencia de cada catálogo del administrador, guardada como texto en `Settings`. */
class VigenciaDelCatalogoTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private val local = "http://localhost:8888/TurnosOnlineBB/TurnosImage/public/index.php"
    private val especialidades = Vigencia(local, setOf(TobbIds.especialidad(1), TobbIds.especialidad(7)))
    private val consultorios = Vigencia("https://turnosonlinebb.com", setOf(TobbIds.consultorio(3)))

    @Test
    fun sin_nada_guardado_no_hay_vigencia() {
        val v = VigenciaDelCatalogo(Almacen())
        assertNull(v.vigencia(Catalogo.ESPECIALIDADES))
        assertNull(v.observar(Catalogo.CONSULTORIOS).value)
    }

    @Test
    fun guarda_y_lee_origen_e_ids_de_cada_catalogo_por_separado() {
        val almacen = Almacen()
        val v = VigenciaDelCatalogo(almacen)
        v.fijar(Catalogo.ESPECIALIDADES, especialidades)
        v.fijar(Catalogo.CONSULTORIOS, consultorios)
        assertEquals(especialidades, v.vigencia(Catalogo.ESPECIALIDADES))
        assertEquals(consultorios, v.vigencia(Catalogo.CONSULTORIOS))
        assertEquals(especialidades, v.observar(Catalogo.ESPECIALIDADES).value)
        // Sobrevive a otra instancia (es lo guardado, no la memoria).
        val otra = VigenciaDelCatalogo(almacen)
        assertEquals(especialidades, otra.vigencia(Catalogo.ESPECIALIDADES))
        assertEquals(consultorios, otra.observar(Catalogo.CONSULTORIOS).value)
    }

    @Test
    fun un_catalogo_nuevo_reemplaza_al_anterior_y_vacio_es_valido() {
        val v = VigenciaDelCatalogo(Almacen())
        v.fijar(Catalogo.ESPECIALIDADES, especialidades)
        val vacia = Vigencia(local, emptySet())
        v.fijar(Catalogo.ESPECIALIDADES, vacia)
        assertEquals(vacia, v.vigencia(Catalogo.ESPECIALIDADES))
        assertEquals(vacia, v.observar(Catalogo.ESPECIALIDADES).value)
    }

    @Test
    fun borrar_todo_deja_sin_vigencia_los_dos() {
        val almacen = Almacen()
        val v = VigenciaDelCatalogo(almacen)
        v.fijar(Catalogo.ESPECIALIDADES, especialidades)
        v.fijar(Catalogo.CONSULTORIOS, consultorios)
        v.borrarTodo()
        assertNull(v.vigencia(Catalogo.ESPECIALIDADES))
        assertNull(v.observar(Catalogo.CONSULTORIOS).value)
        assertTrue(almacen.valores.keys.none { it.startsWith(VigenciaDelCatalogo.PREFIJO) })
    }

    @Test
    fun lo_guardado_ilegible_es_sin_vigencia() {
        val almacen = Almacen().apply { guardar(Catalogo.ESPECIALIDADES.clave, "{roto") }
        assertNull(VigenciaDelCatalogo(almacen).vigencia(Catalogo.ESPECIALIDADES))
    }
}
