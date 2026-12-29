package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.data.hcgeneral.mostrarTodas
import com.salud360.core.data.hcgeneral.resolverDefinicion
import com.salud360.core.data.repos.debePreguntarSecciones
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionCatalogo
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.SeccionesComunes
import com.salud360.core.model.especialidad.TipoConsultaDef
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.salud360.core.model.especialidad.TipoSeccion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 107 (T4): «Nueva consulta» según el perfil (RF-13, RF-32), el aviso del médico sin perfil (RF-30, RF-31) y las secciones de
 * la vista sin consulta (RF-10, RF-11). T5: las secciones que el médico oculta para sí dentro del perfil (RF-40 a RF-44). El catálogo imita al de la app (`catalogoHcOdontologia`, `muestraFueraDelPerfil = false`).
 */
class PerfilEnLaConsultaTest {
    private fun seccion(id: String, titulo: String) =
        SeccionDef(id, titulo, TipoSeccion.CUSTOM, renderKey = id, inicialmenteExpandida = false)

    private val base = EspecialidadDefinition(
        codigo = "odontologia",
        nombre = "Odontología",
        nombreLegacy = "hc_odontologia",
        tiposConsulta = listOf(
            TipoConsultaDef(
                "consulta", "Consulta", "control",
                pestanias = listOf(SeccionesComunes.DATOS_PACIENTE),
                secciones = listOf("odo_alerta_medica", "odo_radiografias", "odo_odontograma", "odo_plan_tratamiento", "odo_trabajo_realizado"),
            ),
        ),
        secciones = listOf(
            seccion("odo_alerta_medica", "Alerta médica"),
            seccion("odo_radiografias", "Radiografías"),
            seccion("odo_odontograma", "Odontograma"),
            seccion("odo_plan_tratamiento", "Plan de tratamiento"),
            seccion("odo_trabajo_realizado", "Trabajo realizado"),
        ),
    )
    private val catalogo = CatalogoHc(base = base, secciones = base.secciones.map { SeccionCatalogo(it) }, muestraFueraDelPerfil = false)

    private fun perfil(vararg secciones: Pair<String, String>) = PerfilHc(
        id = 3, nombre = "Odontología general",
        pestanias = listOf(PestaniaPerfil("Consulta", secciones.map { (id, nombre) -> SeccionPerfil(id, nombre, setOf(CONSULTA)) })),
    )

    private fun conPerfil(p: PerfilHc) = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(p))
    private val sinPerfil = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.SinPerfil)
    private val primeraVez = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.PrimeraVezSinConexion("red", "Sin conexión con la HC de odontología"))

    // ---- «Nueva consulta» (RF-13, RF-32) ----

    @Test
    fun con_perfil_crea() {
        val r = conPerfil(perfil("odo_odontograma" to "Dientes", "odo_alerta_medica" to "Alerta"))
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(r))
    }

    @Test
    fun perfil_sin_ninguna_seccion_que_se_edite_crea_igual() {
        // RF-13: solo secciones nuevas de la 105 (que la app todavía no sabe mostrar) o ninguna: la consulta se crea igual.
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(conPerfil(perfil("odo_plan_pagos" to "Plan de pagos"))))
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(conPerfil(perfil())))
    }

    @Test
    fun sin_perfil_no_crea_y_avisa() {
        // RF-32: el botón está, pero no crea nada (ni consulta ni ficha): muestra el aviso de RF-30.
        assertEquals(NuevaConsultaPorPerfil.AVISO, queHaceNuevaConsultaPorPerfil(sinPerfil))
    }

    @Test
    fun la_primera_vez_sin_la_configuracion_tampoco_crea() {
        // RF-3: sin haber recibido nunca el perfil no hay con qué armar la consulta; se avisa (el aviso de la primera vez).
        assertEquals(NuevaConsultaPorPerfil.AVISO, queHaceNuevaConsultaPorPerfil(primeraVez))
    }

    @Test
    fun la_definicion_fija_crea_como_siempre() {
        // Sin URL de odontología (decisión del usuario, 2026-12-11) o cualquier HC de definición fija: como hoy.
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(DefinicionResuelta.estatica(base)))
    }

    @Test
    fun clinica_sin_perfil_sigue_sin_ofrecer_nueva_consulta() {
        // RNF-2: clínica sin perfil no muestra el botón, como hoy (001 RF-19).
        val clinica = CatalogoHc(base = base.copy(codigo = "clinica"), secciones = base.secciones.map { SeccionCatalogo(it) })
        assertEquals(NuevaConsultaPorPerfil.NO_SE_OFRECE, queHaceNuevaConsultaPorPerfil(resolverDefinicion(clinica, EstadoConfigHc.SinPerfil)))
    }

    @Test
    fun sin_definicion_todavia_no_crea() {
        assertEquals(NuevaConsultaPorPerfil.NO_SE_OFRECE, queHaceNuevaConsultaPorPerfil(null))
    }

    // ---- Aviso sin perfil (RF-30, RF-31) ----

    @Test
    fun odontologia_resuelta_no_muestra_lo_de_afuera() {
        assertFalse(sinPerfil.muestraFueraDelPerfil)
        assertFalse(conPerfil(perfil()).muestraFueraDelPerfil)
        // Las demás HC, como hoy.
        assertTrue(DefinicionResuelta.estatica(base).muestraFueraDelPerfil)
    }

    @Test
    fun el_aviso_sin_perfil_de_odontologia_dice_que_no_hay_secciones() {
        assertEquals(
            "Hasta entonces no podés cargar consultas nuevas y tus consultas se ven sin secciones.",
            textoSinPerfil(sinPerfil, LugarDelAviso.HISTORIA_CLINICA),
        )
        assertEquals("Hasta entonces la consulta se ve sin secciones.", textoSinPerfil(sinPerfil, LugarDelAviso.CONSULTA))
        assertEquals("Hasta entonces la consulta se ve sin secciones.", textoSinPerfil(sinPerfil, LugarDelAviso.CONSULTA, soloLectura = true))
        assertEquals(
            "Hasta entonces «Nueva consulta» no crea ninguna consulta y la historia clínica se ve sin secciones.",
            textoSinPerfil(sinPerfil, LugarDelAviso.VISTA_SIN_CONSULTA),
        )
        assertEquals("Falta que el administrador te asigne un perfil", TITULO_SIN_PERFIL)
    }

    @Test
    fun el_aviso_sin_perfil_de_clinica_queda_igual() {
        val clinica = resolverDefinicion(CatalogoHc(base = base.copy(codigo = "clinica"), secciones = base.secciones.map { SeccionCatalogo(it) }), EstadoConfigHc.SinPerfil)
        assertEquals(
            "Hasta entonces no podés cargar consultas nuevas. Las anteriores se pueden abrir para leerlas.",
            textoSinPerfil(clinica, LugarDelAviso.HISTORIA_CLINICA),
        )
        assertEquals("Las consultas anteriores se pueden leer.", textoSinPerfil(clinica, LugarDelAviso.CONSULTA, soloLectura = true))
        assertEquals(
            "Podés seguir esta consulta en \"Datos\" y cerrarla, o anularla desde la historia clínica.",
            textoSinPerfil(clinica, LugarDelAviso.CONSULTA),
        )
    }

    @Test
    fun con_perfil_no_hay_aviso() {
        assertNull(textoSinPerfil(conPerfil(perfil("odo_alerta_medica" to "Alerta")), LugarDelAviso.HISTORIA_CLINICA))
        assertNull(textoSinPerfil(primeraVez, LugarDelAviso.CONSULTA))
    }

    // ---- Vista sin consulta (RF-10, RF-11, RF-31) ----

    @Test
    fun la_vista_sin_consulta_muestra_solo_las_del_perfil_en_su_orden_y_con_sus_nombres() {
        val r = conPerfil(perfil("odo_trabajo_realizado" to "Trabajos", "odo_alerta_medica" to "Alerta", "odo_plan_pagos" to "Plan de pagos"))
        val vista = seccionesDeLaVistaSinConsulta(r)
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica"), vista.map { it.id })
        assertEquals(listOf("Trabajos", "Alerta"), vista.map { it.titulo })
    }

    @Test
    fun la_vista_sin_consulta_sin_perfil_o_sin_configuracion_no_muestra_ninguna() {
        assertEquals(emptyList(), seccionesDeLaVistaSinConsulta(sinPerfil))
        assertEquals(emptyList(), seccionesDeLaVistaSinConsulta(primeraVez))
        assertEquals(emptyList(), seccionesDeLaVistaSinConsulta(null))
    }

    @Test
    fun la_vista_sin_consulta_con_la_definicion_fija_muestra_las_cinco() {
        // La 102 como hasta ahora cuando la HC no se arma con perfil.
        assertEquals(base.secciones, seccionesDeLaVistaSinConsulta(DefinicionResuelta.estatica(base)))
    }

    // ---- Ocultar secciones dentro del perfil (T5, RF-40 a RF-44) ----

    @Test
    fun para_elegir_son_las_del_perfil_en_su_orden_y_con_sus_nombres() {
        // RF-40 y RF-41: la lista de Configuración y la del modal de la primera consulta.
        val r = conPerfil(perfil("odo_trabajo_realizado" to "Trabajos", "odo_alerta_medica" to "Alerta", "odo_plan_pagos" to "Plan de pagos"))
        val paraElegir = seccionesParaElegir(r)
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica"), paraElegir.map { it.id })
        assertEquals(listOf("Trabajos", "Alerta"), paraElegir.map { it.titulo })
    }

    @Test
    fun sin_perfil_o_sin_configuracion_no_hay_que_elegir_ni_modal() {
        // RF-43: en Configuración va el aviso en lugar de la lista y el modal de la primera consulta no sale.
        listOf(sinPerfil, primeraVez, null).forEach { r ->
            assertEquals(emptyList(), seccionesParaElegir(r))
            assertFalse(debePreguntarSecciones(configGuardada = false, soloLectura = false, haySeccionesParaElegir = seccionesParaElegir(r).isNotEmpty()))
        }
    }

    @Test
    fun con_perfil_y_sin_preferencia_el_modal_pregunta() {
        val r = conPerfil(perfil("odo_odontograma" to "Dientes"))
        assertTrue(debePreguntarSecciones(configGuardada = false, soloLectura = false, haySeccionesParaElegir = seccionesParaElegir(r).isNotEmpty()))
    }

    @Test
    fun las_visibles_son_las_del_perfil_menos_las_ocultas() {
        val r = conPerfil(perfil("odo_trabajo_realizado" to "Trabajos", "odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes"))
        val visibles = seccionesVisiblesDelPerfil(r, ocultas = setOf("odo_alerta_medica"))
        assertEquals(listOf("odo_trabajo_realizado", "odo_odontograma"), visibles.map { it.id })
        assertEquals(listOf("Trabajos", "Dientes"), visibles.map { it.titulo })
    }

    @Test
    fun una_oculta_fuera_del_perfil_no_hace_aparecer_nada_y_vuelve_oculta_si_la_reponen() {
        // RF-42: la preferencia no se poda; la de afuera no se muestra por estar «oculta» ni por nada.
        val ocultas = setOf("odo_radiografias", "odo_odontograma")
        val sin = conPerfil(perfil("odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes"))
        assertEquals(listOf("odo_alerta_medica"), seccionesVisiblesDelPerfil(sin, ocultas).map { it.id })
        val repuesta = conPerfil(perfil("odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes", "odo_radiografias" to "Rx"))
        assertEquals(listOf("odo_alerta_medica"), seccionesVisiblesDelPerfil(repuesta, ocultas).map { it.id })
    }

    @Test
    fun mostrar_todas_destapa_solo_las_del_perfil() {
        // RF-42: «Mostrar todas» conserva las ocultas de afuera del perfil.
        val r = conPerfil(perfil("odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes"))
        val ocultas = setOf("odo_odontograma", "odo_radiografias")
        assertEquals(setOf("odo_radiografias"), mostrarTodas(ocultas, seccionesParaElegir(r).map { it.id }))
    }

    @Test
    fun todas_ocultas_deja_la_consulta_sin_secciones() {
        val r = conPerfil(perfil("odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes"))
        assertEquals(emptyList(), seccionesVisiblesDelPerfil(r, setOf("odo_alerta_medica", "odo_odontograma")))
    }

    @Test
    fun la_preferencia_de_antes_de_los_perfiles_se_aplica_sin_traducir_ids() {
        // RF-44: la app ya guardaba los ids `odo_*` de la 101; el catálogo de la 106 usa los mismos.
        val deAntes = "odo_radiografias,odo_trabajo_realizado".split(',').toSet()
        val r = conPerfil(
            perfil(
                "odo_alerta_medica" to "Alerta médica", "odo_radiografias" to "Radiografías", "odo_odontograma" to "Odontograma",
                "odo_plan_tratamiento" to "Plan de tratamiento", "odo_trabajo_realizado" to "Trabajo realizado",
            ),
        )
        assertEquals(
            listOf("odo_alerta_medica", "odo_odontograma", "odo_plan_tratamiento"),
            seccionesVisiblesDelPerfil(r, deAntes).map { it.id },
        )
    }

    @Test
    fun sin_perfil_ninguna_visible_aunque_no_haya_ocultas() {
        assertEquals(emptyList(), seccionesVisiblesDelPerfil(sinPerfil, emptySet()))
        assertEquals(emptyList(), seccionesVisiblesDelPerfil(primeraVez, emptySet()))
        assertEquals(emptyList(), seccionesVisiblesDelPerfil(null, emptySet()))
    }

    @Test
    fun la_vista_sin_consulta_aplica_las_ocultas_del_perfil() {
        val r = conPerfil(perfil("odo_trabajo_realizado" to "Trabajos", "odo_alerta_medica" to "Alerta"))
        assertEquals(listOf("odo_alerta_medica"), seccionesDeLaVistaSinConsulta(r, setOf("odo_trabajo_realizado", "odo_radiografias")).map { it.id })
    }

    @Test
    fun la_vista_sin_consulta_con_la_definicion_fija_sigue_como_hoy_aunque_haya_ocultas() {
        // Sin perfiles (sin URL de odontología), la 102 como hasta ahora: las cinco.
        assertEquals(base.secciones, seccionesDeLaVistaSinConsulta(DefinicionResuelta.estatica(base), setOf("odo_radiografias")))
    }
}
