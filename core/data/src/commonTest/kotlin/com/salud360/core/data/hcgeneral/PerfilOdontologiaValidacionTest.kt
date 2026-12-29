package com.salud360.core.data.hcgeneral

import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.salud360.core.model.especialidad.TipoConsultaHc.TELEMEDICINA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Reglas de un perfil de odontología antes de mandarlo a la web (spec 106, RF-10, RF-11, RF-13): una sola pestaña
 * «Consulta», todas las secciones solo en Consulta, y los mismos `campo` y textos que `PerfilesReglas::validar` de la web
 * de odontología.
 */
class PerfilOdontologiaValidacionTest {
    private val catalogoIds = listOf(
        "odo_alerta_medica", "odo_historia_medica", "odo_examen_clinico", "odo_examen_intrabucal", "odo_odontograma",
        "odo_radiografias", "odo_plan_pagos", "odo_plan_tratamiento", "odo_trabajo_realizado",
    )

    private fun seccion(id: String, nombre: String, vararg tipos: TipoConsultaHc = arrayOf(CONSULTA)) =
        SeccionPerfil(id, nombre, tipos.toSet())

    private fun perfil(vararg secciones: SeccionPerfil, nombre: String = "Ortodoncia") =
        PerfilHc(nombre = nombre, pestanias = listOf(PestaniaPerfil("Consulta", secciones.toList())))

    private val valido = perfil(
        seccion("odo_historia_medica", "Historia médica"),
        seccion("odo_odontograma", "Odontograma"),
        seccion("odo_trabajo_realizado", "Trabajos"),
    )

    private fun validar(perfil: PerfilHc, otros: List<String> = emptyList()) =
        validarPerfil(perfil, otros, catalogoIds, ReglasPerfilOdontologia)

    private fun unError(perfil: PerfilHc, campo: String, otros: List<String> = emptyList()): String {
        val errores = validar(perfil, otros)
        assertEquals(listOf(campo), errores.map { it.campo }, "errores: $errores")
        return errores.single().mensaje
    }

    @Test
    fun un_perfil_con_una_pestania_y_secciones_en_consulta_es_valido() {
        assertEquals(emptyList(), validar(valido))
    }

    @Test
    fun el_nombre_de_la_pestania_no_se_valida_porque_no_se_edita() {
        // RF-13: el administrador no la renombra; la web tampoco la mira (la informa fija, «Consulta»).
        assertEquals(emptyList(), validar(valido.copy(pestanias = listOf(valido.pestanias.single().copy(nombre = "")))))
    }

    @Test
    fun nombre_del_perfil_vacio_largo_o_usado() {
        assertTrue("vacío" in unError(valido.copy(nombre = "   "), "nombre"))
        assertTrue("60" in unError(valido.copy(nombre = "x".repeat(61)), "nombre"))
        assertEquals(emptyList(), validar(valido.copy(nombre = "x".repeat(60))))
        val usado = unError(valido.copy(nombre = "ortodóncia"), "nombre", otros = listOf("Ortodoncia"))
        assertEquals("Ya hay otro perfil llamado \"Ortodoncia\": elegí otro nombre.", usado)
    }

    @Test
    fun nombre_de_una_seccion_vacio_o_largo() {
        val vacio = perfil(seccion("odo_odontograma", " "))
        assertTrue("vacío" in unError(vacio, "pestanias.0.secciones.0.nombre"))
        val largo = perfil(seccion("odo_alerta_medica", "Alerta"), seccion("odo_odontograma", "y".repeat(61)))
        assertTrue("60" in unError(largo, "pestanias.0.secciones.1.nombre"))
    }

    @Test
    fun sin_secciones_no_se_guarda() {
        assertEquals(
            "El perfil no tiene secciones: agregá al menos una.",
            unError(perfil(), "pestanias"),
        )
        assertEquals(
            "El perfil no tiene secciones: agregá al menos una.",
            unError(PerfilHc(nombre = "Vacío", pestanias = emptyList()), "pestanias"),
        )
    }

    @Test
    fun una_seccion_repetida_se_nombra() {
        val repetida = perfil(
            seccion("odo_odontograma", "Odontograma"),
            seccion("odo_alerta_medica", "Alerta"),
            seccion("odo_odontograma", "Dientes"),
        )
        assertEquals(
            "La sección \"Dientes\" está dos veces en el perfil: dejala una sola vez.",
            unError(repetida, "pestanias.0.secciones.2.seccion"),
        )
    }

    @Test
    fun una_seccion_fuera_del_catalogo_remoto() {
        assertTrue("catálogo" in unError(perfil(seccion("motivo_consulta", "Motivo")), "pestanias.0.secciones.0.seccion"))
    }

    @Test
    fun mas_de_una_pestania_es_un_error_y_no_se_sigue_mirando() {
        // Como la web: más de una pestaña corta ahí (RF-13), aunque haya otros errores.
        val dos = PerfilHc(
            nombre = "",
            pestanias = listOf(
                PestaniaPerfil("Consulta", listOf(seccion("odo_odontograma", "Odontograma"))),
                PestaniaPerfil("Otra", listOf(seccion("odo_radiografias", ""))),
            ),
        )
        val errores = validar(dos)
        assertEquals(listOf("nombre", "pestanias"), errores.map { it.campo })
        assertEquals("Los perfiles de odontología tienen una sola pestaña, «Consulta».", errores.last().mensaje)
    }

    @Test
    fun las_secciones_van_solo_en_consulta() {
        // RF-10, RF-13: sin telemedicina ni sección sin tipo.
        val conTelemedicina = perfil(seccion("odo_odontograma", "Odontograma", CONSULTA, TELEMEDICINA))
        assertTrue("solo en Consulta" in unError(conTelemedicina, "pestanias.0.secciones.0"))
        val sinTipo = perfil(seccion("odo_odontograma", "Odontograma", *emptyArray()))
        assertTrue("solo en Consulta" in unError(sinTipo, "pestanias.0.secciones.0"))
    }

    @Test
    fun una_seccion_nueva_queda_en_consulta_y_es_valida() {
        val catalogo = catalogoIds.map { com.salud360.core.model.especialidad.SeccionCatalogoRemota(it, "Nombre de $it") }
        val conNueva = valido.agregarSeccion(0, "odo_radiografias", catalogo)
        assertEquals(setOf(CONSULTA), conNueva.pestanias.single().secciones.last().tipos)
        assertEquals(emptyList(), validar(conNueva))
    }

    @Test
    fun el_perfil_vacio_de_odontologia_tiene_la_pestania_consulta() {
        assertEquals(PerfilHc(nombre = "", pestanias = listOf(PestaniaPerfil("Consulta", emptyList()))), ReglasPerfilOdontologia.perfilVacio())
        // Clínica, como hasta ahora: una «Pestaña 1» vacía.
        assertEquals(PerfilHc(nombre = "", pestanias = emptyList()).agregarPestania(), ReglasPerfilClinica.perfilVacio())
    }

    @Test
    fun el_editor_de_odontologia_no_ofrece_pestanias_ni_tipos() {
        // RF-13.
        assertEquals(false, ReglasPerfilOdontologia.editaPestanias)
        assertEquals(false, ReglasPerfilOdontologia.eligeTipos)
        assertEquals(true, ReglasPerfilClinica.editaPestanias)
        assertEquals(true, ReglasPerfilClinica.eligeTipos)
    }

    @Test
    fun clinica_sigue_con_sus_reglas_por_defecto() {
        // Dos pestañas y Telemedicina son válidas en clínica (RNF-3): el parámetro nuevo tiene sus reglas por defecto.
        val clinica = PerfilHc(
            nombre = "Clínica general",
            pestanias = listOf(
                PestaniaPerfil("Consulta", listOf(SeccionPerfil("a", "A", setOf(CONSULTA, TELEMEDICINA)))),
                PestaniaPerfil("Estudios", listOf(SeccionPerfil("b", "B", setOf(TELEMEDICINA)))),
            ),
        )
        assertEquals(emptyList(), validarPerfil(clinica, emptyList(), listOf("a", "b")))
        assertEquals(emptyList(), validarPerfil(clinica, emptyList(), listOf("a", "b"), ReglasPerfilClinica))
        assertEquals(setOf(CONSULTA, TELEMEDICINA), ReglasPerfilClinica.tipos)
        assertEquals(setOf(CONSULTA), ReglasPerfilOdontologia.tipos)
    }
}
