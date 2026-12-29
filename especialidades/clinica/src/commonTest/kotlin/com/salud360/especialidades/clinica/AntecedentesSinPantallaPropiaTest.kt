package com.salud360.especialidades.clinica

import com.salud360.core.model.especialidad.TipoSeccion
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011 (RF-60): las secciones de antecedentes de la HC general no traen pantalla propia (`renderKey`), así que la consulta las
 * sigue dibujando con la sección compartida de siempre (casillas, nota común y nota del perfil 4). Solo pediatría cambió.
 */
class AntecedentesSinPantallaPropiaTest {
    @Test
    fun las_secciones_de_antecedentes_de_la_hc_general_usan_la_seccion_compartida() {
        val antecedentes = (catalogoHcGeneral.secciones + catalogoHcGeneral.legadas).map { it.def }.filter { it.tipo == TipoSeccion.ANTECEDENTES }
        assertTrue(antecedentes.isNotEmpty())
        antecedentes.forEach { assertNull(it.renderKey, "la sección ${it.id} no tiene que tener pantalla propia") }
    }
}
