package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.AlertaMedica
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.features.hc.EspecialidadContribution
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 102 (T17, RF-54, RF-54b): «Nueva consulta» con la lectura de la web abre una vista de solo lectura que no crea ninguna
 * consulta. La cabecera, que odontología aporta la vista y que las secciones de la vista no tienen consulta ni escriben. Que
 * al salir no queda nada en la base lo comprueban `OdontologiaRepositoryTest` (lo que leen las secciones no crea consultas) y
 * `NuevaConsultaDirectaTest` (con la vista, «Nueva consulta» nunca crea).
 */
class VistaSoloLecturaTest {

    @Test
    fun la_cabecera_dice_historia_clinica_de_odontologia_la_fecha_de_hoy_y_solo_lectura() {
        val c = cabeceraDeLaVista(LocalDate(2026, 11, 21))
        assertEquals("Historia clínica de odontología", c.titulo)
        assertEquals(T.TITULO_VISTA_SIN_CONSULTA, c.titulo)
        assertEquals("21/11/2026", c.fecha)
        assertEquals("Solo lectura", c.indicador)
        // Sin marca «De la web» ni «En curso» (RF-54).
        val textos = listOf(c.titulo, c.fecha, c.indicador)
        assertTrue(textos.none { "De la web" in it || "En curso" in it })
    }

    @Test
    fun odontologia_aporta_la_vista_y_las_demas_no() {
        assertNotNull(odontologiaContribution.vistaSinConsulta)
        assertNull(EspecialidadContribution(EspecialidadDefinition("otra", "Otra", "otra", emptyList(), emptyList())).vistaSinConsulta)
    }

    @Test
    fun las_secciones_de_la_vista_no_tienen_consulta_y_son_de_solo_lectura() = runTest {
        var guardados = 0
        val e = entornoDeLaVista("p1", this)
        assertEquals("p1", e.pacienteId)
        assertEquals("", e.consultaId, "no hay consulta: ni del dispositivo ni de la web")
        assertTrue(e.soloLectura)
        // Sin consulta no hay cabecera de guardado que avisar: no hacen nada.
        e.alGuardar(); e.alFallar()
        // Las mismas reglas que una consulta en lectura: lo que el médico toque no se escribe (los estados lo bloquean).
        val alerta = EstadoAlerta(
            scope = this, ahora = { 0 }, guardar = { guardados++ }, leer = { AlertaMedica() },
            alGuardar = e.alGuardar, alFallar = e.alFallar, avisos = AvisosBreves(this), soloLectura = e.soloLectura,
        )
        alerta.elegir(true)
        alerta.escribirDescripcion("x")
        testScheduler.advanceUntilIdle()
        assertEquals(0, guardados)
        assertFalse(alerta.conAlerta)
    }
}
