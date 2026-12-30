package com.salud360.core.data

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Spec 012 (corrección del reviewer): al cerrar sesión, los bloques del desarrollo madurativo guardados se borran siempre
 * (RF-16), también si falla lo de enfermedades. La falla no se esconde: sigue hacia quien cierra la sesión, como antes.
 */
class CerrarSesionDeDatosTest {

    @Test
    fun corre_los_dos_pasos_en_orden() = runBlocking {
        val pasos = mutableListOf<String>()
        cerrarSesionDeDatos({ pasos += "enfermedades" }, { pasos += "desarrollo" })
        assertEquals(listOf("enfermedades", "desarrollo"), pasos)
    }

    @Test
    fun si_falla_lo_de_enfermedades_igual_borra_el_desarrollo_y_la_falla_sigue() = runBlocking {
        val pasos = mutableListOf<String>()
        val error = assertFailsWith<IllegalStateException> {
            cerrarSesionDeDatos({ error("falló enfermedades") }, { pasos += "desarrollo" })
        }
        assertEquals("falló enfermedades", error.message)
        assertEquals(listOf("desarrollo"), pasos)
    }

    // ---------- Spec 013 (T6, RF-13c): las fotos de los médicos recordadas en memoria se vacían al cerrar sesión ----------

    @Test
    fun vacia_las_fotos_tambien_si_falla_lo_anterior() = runBlocking {
        val pasos = mutableListOf<String>()
        cerrarSesionDeDatos({ pasos += "enfermedades" }, { pasos += "desarrollo" }, { pasos += "fotos" })
        assertEquals(listOf("enfermedades", "desarrollo", "fotos"), pasos)

        pasos.clear()
        assertFailsWith<IllegalStateException> {
            cerrarSesionDeDatos({ error("falló enfermedades") }, { error("falló desarrollo") }, { pasos += "fotos" })
        }
        assertEquals(listOf("fotos"), pasos)
    }
}
