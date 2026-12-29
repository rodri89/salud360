package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.SeccionesComunes
import com.salud360.core.model.especialidad.TipoSeccion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 101 RF-1, RF-3 y RF-5 (T9): la definición de la HC de odontología. Un solo tipo de consulta («Consulta») con la pestaña
 * de datos del paciente y las cinco secciones de la web en orden, todas a medida y cerradas al empezar, sin API propia.
 */
class OdontologiaDefinicionTest {
    private val def = odontologiaContribution.definicion

    @Test
    fun codigo_nombre_y_sin_api() {
        assertEquals("odontologia", def.codigo)
        assertEquals(OdontologiaRepository.ESPECIALIDAD, def.codigo, "el mismo código con el que guarda el repositorio")
        assertEquals("Odontología", def.nombre)
        assertEquals("hc_odontologia", def.nombreLegacy)
        assertNull(def.apiBaseUrl, "sin backend en esta entrega (RF-9, RNF-2)")
    }

    @Test
    fun un_solo_tipo_de_consulta_con_la_pestania_de_datos() {
        val tipo = def.tiposConsulta.single()
        assertEquals("consulta", tipo.codigo)
        assertEquals("Consulta", tipo.nombre)
        assertEquals(listOf(SeccionesComunes.DATOS_PACIENTE), tipo.pestanias)
        assertTrue(tipo.grupos.isEmpty(), "todas las secciones juntas, debajo de la pestaña")
    }

    @Test
    fun las_cinco_secciones_en_el_orden_y_con_los_titulos_de_la_web() {
        val tipo = def.tiposConsulta.single()
        assertEquals(TextosOdontologia.TITULOS_SECCIONES, tipo.secciones.map { def.seccion(it)!!.titulo })
        assertEquals(tipo.secciones, def.secciones.map { it.id }, "la definición no trae otras secciones")
    }

    @Test
    fun todas_a_medida_y_cerradas_al_empezar() {
        def.secciones.forEach { s ->
            assertEquals(TipoSeccion.CUSTOM, s.tipo, s.id)
            assertFalse(s.inicialmenteExpandida, "${s.id} empieza cerrada (RF-5)")
            assertTrue(!s.renderKey.isNullOrBlank(), "${s.id} tiene renderKey")
        }
        assertEquals(def.secciones.size, def.secciones.map { it.renderKey }.toSet().size, "renderKey sin repetir")
    }

    @Test
    fun cada_seccion_tiene_su_renderer_registrado() {
        // Las de la definición fija y, desde la 105 (T8), las cuatro de ortodoncia del catálogo: una por sección, ninguna de más.
        assertTrue(odontologiaContribution.renderers.keys.containsAll(def.secciones.map { it.renderKey!! }))
        assertEquals(catalogoHcOdontologia.secciones.map { it.def.renderKey!! }.toSet(), odontologiaContribution.renderers.keys)
    }

    @Test
    fun las_secciones_se_editan_tambien_en_lectura_y_la_cabecera_lo_muestra() {
        // Corrección C1 (2026-11-20; RF-6b, RF-8, RF-8c): en una consulta anterior o cerrada la cabecera muestra «Guardado» /
        // «Error al guardar» en lugar del candado. Solo odontología lo declara: por defecto queda apagado.
        assertTrue(def.seccionesEditablesEnLectura)
        assertFalse(com.salud360.core.model.especialidad.EspecialidadDefinition("otra", "Otra", "otra", emptyList(), emptyList()).seccionesEditablesEnLectura)
    }

    @Test
    fun con_la_lectura_de_la_web_toda_la_hc_pasa_a_solo_lectura_con_su_aviso() {
        // Spec 102 (RF-50, RF-50b): con URL de odontología, candado, «Solo lectura» y este aviso; sin URL, la 101 (C1, arriba).
        assertEquals("La historia clínica de odontología se puede consultar; la carga se hace en la web por ahora", def.avisoSoloLecturaConLaWeb)
        assertEquals(TextosOdontologia.AVISO_SOLO_LECTURA, def.avisoSoloLecturaConLaWeb)
        assertNull(com.salud360.core.model.especialidad.EspecialidadDefinition("otra", "Otra", "otra", emptyList(), emptyList()).avisoSoloLecturaConLaWeb)
    }

    @Test
    fun con_su_catalogo_de_perfiles_y_sin_datos_de_otras_hc() {
        // Spec 107 (T3): el catálogo de perfiles es el suyo (antes, ninguno); sin URL igual queda la definición fija.
        assertSame(catalogoHcOdontologia, odontologiaContribution.catalogo)
        assertTrue(def.antecedentes.isEmpty())
        assertTrue(def.laboratorios.isEmpty())
        assertTrue(def.registros.isEmpty())
        assertTrue(def.fichaExtra.isEmpty())
        assertSame(odontologia, def)
    }

    @Test
    fun aporta_su_escritura_para_la_cabecera_y_nueva_consulta() {
        // Spec 104 (RF-10, RF-30, RF-51): la arma `hcFeatureModule` con lo registrado; la vista de la 102 sigue para cuando no escribe ninguna.
        kotlin.test.assertNotNull(odontologiaContribution.escritura)
        kotlin.test.assertNotNull(odontologiaContribution.vistaSinConsulta)
    }
}
