package com.salud360.especialidades.pediatria

import com.salud360.core.data.hcgeneral.camposExamenDelTipo
import com.salud360.core.data.hcgeneral.muestraEnlaceCurvas
import com.salud360.core.data.hcgeneral.percentilosDelTipo
import com.salud360.core.model.especialidad.CampoExamenFisico
import com.salud360.core.model.especialidad.SeccionesComunes as C
import com.salud360.features.hc.RENDER_CURVAS_CRECIMIENTO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pediatría: la consulta «Enfermedad» sin curvas de crecimiento y con el examen físico solo en texto; «Control de salud» como siempre. */
class PediatriaTest {
    private val control = pediatria.tipoConsulta(C.TIPO_CONTROL)!!
    private val enfermedad = pediatria.tipoConsulta(C.TIPO_ENFERMEDAD)!!

    @Test
    fun enfermedad_no_tiene_la_seccion_de_curvas_y_control_de_salud_si() {
        assertFalse("curvas_crecimiento" in enfermedad.secciones)
        assertTrue("curvas_crecimiento" in control.secciones)
        assertTrue(C.EXAMEN_FISICO in enfermedad.secciones)
    }

    @Test
    fun el_examen_fisico_de_enfermedad_es_solo_el_texto_sin_percentilos_ni_enlace() {
        assertEquals(setOf(CampoExamenFisico.NOTA), camposExamenDelTipo(pediatria, enfermedad))
        assertFalse(percentilosDelTipo(pediatria, enfermedad))
        assertFalse(muestraEnlaceCurvas(pediatria, enfermedad, RENDER_CURVAS_CRECIMIENTO))
    }

    @Test
    fun control_de_salud_sigue_con_todas_las_medidas_percentilos_y_enlace() {
        assertEquals(pediatria.examenFisicoCampos, camposExamenDelTipo(pediatria, control))
        assertTrue(CampoExamenFisico.PESO in camposExamenDelTipo(pediatria, control))
        assertTrue(percentilosDelTipo(pediatria, control))
        assertTrue(muestraEnlaceCurvas(pediatria, control, RENDER_CURVAS_CRECIMIENTO))
    }

    @Test
    fun los_demas_tipos_no_cambian_su_examen() {
        pediatria.tiposConsulta.filter { it.codigo != C.TIPO_ENFERMEDAD }.forEach {
            assertEquals(null, it.examenFisicoCampos, it.codigo)
            assertEquals(null, it.conPercentilos, it.codigo)
        }
    }

    @Test
    fun los_antecedentes_van_por_sus_pantallas_propias_sin_la_subseccion_de_internaciones() {
        val personales = pediatria.seccion(C.ANTECEDENTES_PERSONALES)!!
        val familiares = pediatria.seccion(C.ANTECEDENTES_FAMILIARES)!!
        assertEquals(RENDER_ANTECEDENTES_PERSONALES, personales.renderKey)
        assertEquals(RENDER_ANTECEDENTES_FAMILIARES, familiares.renderKey)
        assertEquals(emptyList(), personales.subsecciones)
        assertTrue(RENDER_ANTECEDENTES_PERSONALES in pediatriaContribution.renderers)
        assertTrue(RENDER_ANTECEDENTES_FAMILIARES in pediatriaContribution.renderers)
        // Los datos y el envío de las internaciones siguen.
        assertTrue(pediatria.registro("internacion") != null)
    }
}
