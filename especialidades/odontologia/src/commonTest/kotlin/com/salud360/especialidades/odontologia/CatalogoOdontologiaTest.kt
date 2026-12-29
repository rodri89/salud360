package com.salud360.especialidades.odontologia

import com.salud360.core.data.hcgeneral.catalogoParaAdmin
import com.salud360.core.data.odontologia.armarDefinicionOdontologia
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionCatalogoRemota
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.salud360.core.model.especialidad.TipoSeccion

/**
 * Spec 106 (T7, RF-3): lo que esta versión de la app sabe mostrar de la HC de odontología, para marcar el catálogo de la web
 * en el panel del administrador. Las cinco secciones de la 101 y, desde la 105 (T8), las cuatro nuevas de ortodoncia: ya no
 * sale ninguna «Requiere actualizar la app».
 */
class CatalogoOdontologiaTest {

    @Test
    fun la_app_sabe_mostrar_las_cinco_secciones_de_la_101_y_las_cuatro_de_ortodoncia() {
        assertSame(odontologia, catalogoHcOdontologia.base)
        assertEquals(OdontologiaRepository.ESPECIALIDAD, catalogoHcOdontologia.base.codigo)
        assertEquals(
            listOf(
                "odo_alerta_medica", "odo_radiografias", "odo_odontograma", "odo_plan_tratamiento", "odo_trabajo_realizado",
                "odo_historia_medica", "odo_examen_clinico", "odo_examen_intrabucal", "odo_plan_pagos",
            ),
            catalogoHcOdontologia.ids,
        )
        // Las de la 101 con el título de la definición: el mismo que ve el médico. La definición fija (sin URL) no cambia.
        assertEquals(odontologia.secciones, catalogoHcOdontologia.secciones.take(5).map { it.def })
        assertEquals(5, odontologia.secciones.size)
        // Las de ortodoncia, con los nombres por defecto del catálogo, a medida y cerradas al empezar, como las demás.
        val nuevas = catalogoHcOdontologia.secciones.drop(5).map { it.def }
        assertEquals(listOf("Historia médica", "Examen clínico", "Examen intrabucal", "Plan de pagos"), nuevas.map { it.titulo })
        nuevas.forEach { d ->
            assertEquals(TipoSeccion.CUSTOM, d.tipo, d.id)
            assertEquals(d.id, d.renderKey)
            assertFalse(d.inicialmenteExpandida, d.id)
        }
    }

    @Test
    fun ninguna_seccion_del_catalogo_de_la_web_requiere_actualizar_la_app() {
        // El catálogo de la web, en su orden (plan 106 §2.3).
        val remoto = listOf(
            "odo_alerta_medica", "odo_historia_medica", "odo_examen_clinico", "odo_examen_intrabucal", "odo_odontograma",
            "odo_radiografias", "odo_plan_pagos", "odo_plan_tratamiento", "odo_trabajo_realizado",
        ).map { SeccionCatalogoRemota(it, it) }
        val admin = catalogoParaAdmin(remoto, catalogoHcOdontologia)
        assertEquals(remoto.map { it.id }, admin.map { it.id })
        assertTrue(admin.all { it.soportada }, admin.filter { !it.soportada }.map { it.id }.toString())
    }

    @Test
    fun con_el_catalogo_de_la_app_la_consulta_del_perfil_queda_como_hoy() {
        // Spec 107 (T2, RF-10): el tipo `consulta` de siempre, con la pestaña de datos del paciente y las del perfil.
        val perfil = PerfilHc(
            id = 1, nombre = "Odontología general",
            pestanias = listOf(
                PestaniaPerfil(
                    "Consulta",
                    listOf(
                        SeccionPerfil("odo_odontograma", "Dientes", setOf(TipoConsultaHc.CONSULTA)),
                        SeccionPerfil("odo_historia_medica", "Antecedentes", setOf(TipoConsultaHc.CONSULTA)),
                        SeccionPerfil("odo_alerta_medica", "Alerta médica", setOf(TipoConsultaHc.CONSULTA)),
                    ),
                ),
            ),
        )
        val armada = armarDefinicionOdontologia(catalogoHcOdontologia, perfil)
        val tipo = armada.definicion.tiposConsulta.single()
        assertEquals(odontologia.tiposConsulta.single().copy(secciones = listOf("odo_odontograma", "odo_historia_medica", "odo_alerta_medica")), tipo)
        // Spec 105 (RF-21): la historia médica ya se muestra, en su lugar y con el nombre del perfil.
        assertEquals(listOf("Dientes", "Antecedentes", "Alerta médica"), armada.definicion.secciones.map { it.titulo })
        assertEquals(emptyList(), armada.desconocidas)
    }

    @Test
    fun el_perfil_ortodoncia_muestra_sus_secciones_en_su_orden_y_cada_una_tiene_su_pantalla() {
        // Spec 105 (RF-21, RF-31): las ocho de la consulta de ortodoncia de la web, en el orden del perfil.
        val ids = listOf(
            "odo_historia_medica", "odo_examen_clinico", "odo_examen_intrabucal", "odo_odontograma", "odo_radiografias",
            "odo_plan_pagos", "odo_plan_tratamiento", "odo_trabajo_realizado",
        )
        val perfil = PerfilHc(
            id = 2, nombre = "Ortodoncia",
            pestanias = listOf(PestaniaPerfil("Consulta", ids.map { SeccionPerfil(it, "Nombre de $it", setOf(TipoConsultaHc.CONSULTA)) })),
        )
        val armada = armarDefinicionOdontologia(catalogoHcOdontologia, perfil)
        assertEquals(ids, armada.definicion.tiposConsulta.single().secciones)
        assertEquals(ids.map { "Nombre de $it" }, armada.definicion.secciones.map { it.titulo })
        assertEquals(emptyList(), armada.desconocidas)
        // Cada una se dibuja con su renderer (el de la consulta) por su renderKey.
        armada.definicion.secciones.forEach { assertTrue(it.renderKey in odontologiaContribution.renderers.keys, it.id) }
    }
}
