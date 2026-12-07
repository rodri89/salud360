package com.salud360.core.data.repos

import com.salud360.core.data.repos.AlLlegarConNuevaConsulta.ABRIR_VISTA
import com.salud360.core.data.repos.AlLlegarConNuevaConsulta.CREAR_DEL_UNICO_TIPO
import com.salud360.core.data.repos.AlLlegarConNuevaConsulta.ELEGIR_TIPO
import com.salud360.core.data.repos.AlLlegarConNuevaConsulta.ESPERAR
import com.salud360.core.data.repos.AlLlegarConNuevaConsulta.NADA
import kotlin.test.Test
import kotlinx.coroutines.async
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El botón «Nueva consulta» de la ficha: qué hace la historia clínica al llegar. Todo puro. */
class NuevaConsultaDirectaTest {

    @Test
    fun sinConsultasCargadasEspera() {
        // Mientras la base no respondió, ni «hay abierta» ni «cuántos tipos» se pueden tomar como datos.
        assertEquals(ESPERAR, alLlegarConNuevaConsulta(consultasCargadas = false, hayAbierta = false, tiposDeConsulta = 6))
        assertEquals(ESPERAR, alLlegarConNuevaConsulta(consultasCargadas = false, hayAbierta = true, tiposDeConsulta = 1))
    }

    @Test
    fun conConsultaAbiertaNoCreaOtra() {
        assertEquals(NADA, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = true, tiposDeConsulta = 1))
        assertEquals(NADA, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = true, tiposDeConsulta = 6))
    }

    @Test
    fun conUnSoloTipoCreaDirecto() {
        assertEquals(CREAR_DEL_UNICO_TIPO, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = false, tiposDeConsulta = 1))
    }

    @Test
    fun conVariosTiposMuestraLaEleccion() {
        assertEquals(ELEGIR_TIPO, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = false, tiposDeConsulta = 2))
        assertEquals(ELEGIR_TIPO, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = false, tiposDeConsulta = 6))
    }

    @Test
    fun sinTiposNoHaceNada() {
        assertEquals(NADA, alLlegarConNuevaConsulta(consultasCargadas = true, hayAbierta = false, tiposDeConsulta = 0))
    }

    // ---------- Spec 102, T17 (RF-54): con la lectura de la web de odontología, «Nueva consulta» abre la vista sin consulta ----------

    @Test
    fun conVistaSinConsultaSiempreAbreLaVistaYNuncaCrea() {
        for (cargadas in listOf(false, true)) for (abierta in listOf(false, true)) for (tipos in listOf(0, 1, 6)) {
            assertEquals(ABRIR_VISTA, alLlegarConNuevaConsulta(cargadas, abierta, tipos, conVistaSinConsulta = true), "$cargadas $abierta $tipos")
        }
    }

    @Test
    fun laVistaSoloSeAbreSiLaHcLaTraeYSeLeeEnteraDeLaWeb() {
        assertTrue(nuevaConsultaAbreVista(tieneVista = true, leeDeLaWeb = true, soloLecturaConLaWeb = true))
        // Sin URL de odontología (release, hoy): la 101 crea la consulta como siempre.
        assertFalse(nuevaConsultaAbreVista(tieneVista = true, leeDeLaWeb = false, soloLecturaConLaWeb = true))
        // La HC general lee de la web pero no tiene vista ni pasa entera a solo lectura: sin cambios.
        assertFalse(nuevaConsultaAbreVista(tieneVista = false, leeDeLaWeb = true, soloLecturaConLaWeb = false))
        assertFalse(nuevaConsultaAbreVista(tieneVista = true, leeDeLaWeb = true, soloLecturaConLaWeb = false))
        assertFalse(nuevaConsultaAbreVista(tieneVista = false, leeDeLaWeb = false, soloLecturaConLaWeb = false))
    }

    // ---------- Spec 104 (RF-10 a RF-12) ----------

    @Test
    fun conAlgunaSeccionQueEscribeCreaLaConsultaPropiaYNoAbreLaVista() {
        assertEquals(AlLlegarConNuevaConsulta.CREAR_PROPIA, alLlegarConNuevaConsulta(false, false, 1, conVistaSinConsulta = true, creaPropia = true), "no hace falta esperar a la base")
        assertEquals(AlLlegarConNuevaConsulta.CREAR_PROPIA, alLlegarConNuevaConsulta(true, true, 1, conVistaSinConsulta = true, creaPropia = true), "no hay «continuar en curso»")
        assertEquals(AlLlegarConNuevaConsulta.ABRIR_VISTA, alLlegarConNuevaConsulta(true, false, 1, conVistaSinConsulta = true, creaPropia = false), "sin secciones, la vista de la 102")
    }

    @Test
    fun unDobleToqueCreaUnaSola() = kotlinx.coroutines.test.runTest {
        val una = UnaALaVez()
        var creadas = 0
        val espera = kotlinx.coroutines.CompletableDeferred<Unit>()
        val primera = async { una.correr { espera.await(); ++creadas } }
        testScheduler.runCurrent()
        assertTrue(una.ocupada)
        assertEquals(null, una.correr { ++creadas }, "el segundo toque no hace nada")
        espera.complete(Unit)
        assertEquals(1, primera.await())
        assertEquals(1, creadas)
        assertEquals(false, una.ocupada)
        assertEquals(2, una.correr { ++creadas }, "después se puede crear otra")
    }
}
