package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.EstadoConfigHc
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
import com.salud360.core.model.especialidad.TipoConsultaHc.TELEMEDICINA
import com.salud360.core.model.especialidad.TipoSeccion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 107 (T2): la consulta de odontología armada con el perfil del médico (RF-4, RF-10, RF-11, RF-30, RF-31). El catálogo
 * imita al de la app (`catalogoHcOdontologia`, cinco secciones de la 101, un solo tipo `consulta` con la pestaña de datos del
 * paciente); las cuatro nuevas de la 105 todavía son desconocidas.
 */
class DefinicionOdontologiaTest {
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
        seccionesEditablesEnLectura = true,
        avisoSoloLecturaConLaWeb = "Solo lectura",
    )
    private val catalogo = CatalogoHc(base = base, secciones = base.secciones.map { SeccionCatalogo(it) })

    private fun s(id: String, nombre: String, vararg tipos: com.salud360.core.model.especialidad.TipoConsultaHc = arrayOf(CONSULTA)) =
        SeccionPerfil(id, nombre, tipos.toSet())

    /** Perfil de odontología como lo arma la web (106): una pestaña «Consulta», secciones de tipo `control`. */
    private fun perfil(vararg secciones: SeccionPerfil) = PerfilHc(id = 3, nombre = "Odontología general", pestanias = listOf(PestaniaPerfil("Consulta", secciones.toList())))

    private val tresReordenadas = perfil(
        s("odo_trabajo_realizado", "Trabajos"),
        s("odo_alerta_medica", "Alerta"),
        s("odo_odontograma", "Odontograma"),
    )

    private fun tipo(p: PerfilHc?) = armarDefinicionOdontologia(catalogo, p).definicion.tiposConsulta.single()

    @Test
    fun un_solo_tipo_con_el_codigo_de_siempre_y_la_pestania_de_datos_del_paciente() {
        val t = tipo(tresReordenadas)
        assertEquals("consulta", t.codigo)
        assertEquals("Consulta", t.nombre)
        assertEquals(listOf(SeccionesComunes.DATOS_PACIENTE), t.pestanias)
        // Como hoy: sin grupos (la pantalla de siempre, sin pestañas del perfil, RF-10).
        assertEquals(emptyList(), t.grupos)
        val def = armarDefinicionOdontologia(catalogo, tresReordenadas).definicion
        assertEquals("odontologia", def.codigo)
        assertTrue(def.seccionesEditablesEnLectura)
        assertEquals("Solo lectura", def.avisoSoloLecturaConLaWeb)
    }

    @Test
    fun las_secciones_del_perfil_en_su_orden_y_con_sus_nombres() {
        val armada = armarDefinicionOdontologia(catalogo, tresReordenadas)
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica", "odo_odontograma"), tipo(tresReordenadas).secciones)
        assertEquals(listOf("Trabajos", "Alerta", "Odontograma"), armada.definicion.secciones.map { it.titulo })
        // El resto de la sección es la del catálogo (la dibuja el mismo renderer).
        val trabajos = armada.definicion.seccion("odo_trabajo_realizado")!!
        assertEquals(TipoSeccion.CUSTOM, trabajos.tipo)
        assertEquals("odo_trabajo_realizado", trabajos.renderKey)
        assertFalse(trabajos.inicialmenteExpandida)
        assertFalse(armada.sinPerfil)
        assertEquals(emptyList(), armada.desconocidas)
    }

    @Test
    fun nada_fuera_del_perfil_ni_para_leer() {
        // RF-11: las que no están en el perfil no existen en la definición, aunque el paciente tenga datos en ellas.
        val def = armarDefinicionOdontologia(catalogo, tresReordenadas).definicion
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica", "odo_odontograma"), def.secciones.map { it.id })
        assertNull(def.seccion("odo_radiografias"))
        assertNull(def.seccion("odo_plan_tratamiento"))
    }

    @Test
    fun las_que_la_app_no_sabe_mostrar_se_omiten_y_se_listan() {
        // RF-4: las cuatro de la 105, mientras la app no las sepa mostrar.
        val p = perfil(
            s("odo_alerta_medica", "Alerta médica"),
            s("odo_historia_medica", "Historia médica"),
            s("odo_odontograma", "Odontograma"),
            s("odo_plan_pagos", "Plan de pagos"),
            s("odo_historia_medica", "Repetida"),
        )
        val armada = armarDefinicionOdontologia(catalogo, p)
        assertEquals(listOf("odo_alerta_medica", "odo_odontograma"), tipo(p).secciones)
        assertEquals(listOf("odo_historia_medica", "odo_plan_pagos"), armada.desconocidas)
    }

    @Test
    fun una_seccion_repetida_va_una_vez_en_su_primer_lugar_y_con_su_primer_nombre() {
        val p = perfil(
            s("odo_odontograma", "Dientes"),
            s("odo_alerta_medica", "Alerta"),
            s("odo_odontograma", "Otra vez"),
        )
        val def = armarDefinicionOdontologia(catalogo, p).definicion
        assertEquals(listOf("odo_odontograma", "odo_alerta_medica"), tipo(p).secciones)
        assertEquals(listOf("Dientes", "Alerta"), def.secciones.map { it.titulo })
    }

    @Test
    fun solo_las_de_tipo_consulta_y_de_todas_las_pestanias_en_orden() {
        // La web arma una sola pestaña; si llegara otra (dato roto) se toman sus secciones a continuación. Una sección
        // sin el tipo `control` no va (odontología no tiene telemedicina).
        val p = PerfilHc(
            id = 4, nombre = "Raro",
            pestanias = listOf(
                PestaniaPerfil("Consulta", listOf(s("odo_radiografias", "Rx"), s("odo_plan_tratamiento", "Plan", TELEMEDICINA))),
                PestaniaPerfil("Otra", listOf(s("odo_alerta_medica", "Alerta", CONSULTA, TELEMEDICINA))),
            ),
        )
        assertEquals(listOf("odo_radiografias", "odo_alerta_medica"), tipo(p).secciones)
        assertNull(armarDefinicionOdontologia(catalogo, p).definicion.seccion("odo_plan_tratamiento"))
    }

    @Test
    fun perfil_sin_secciones_queda_sin_secciones() {
        val p = PerfilHc(id = 5, nombre = "Vacío", pestanias = listOf(PestaniaPerfil("Consulta", emptyList())))
        val armada = armarDefinicionOdontologia(catalogo, p)
        assertEquals(emptyList(), tipo(p).secciones)
        assertEquals(emptyList(), armada.definicion.secciones)
        assertFalse(armada.sinPerfil)
    }

    @Test
    fun sin_perfil_el_tipo_sin_ninguna_seccion() {
        // RF-30, RF-31: las consultas se abren con su cabecera y sin secciones, ni para leer.
        val armada = armarDefinicionOdontologia(catalogo, null)
        assertTrue(armada.sinPerfil)
        assertEquals("consulta", tipo(null).codigo)
        assertEquals(listOf(SeccionesComunes.DATOS_PACIENTE), tipo(null).pestanias)
        assertEquals(emptyList(), tipo(null).secciones)
        assertEquals(emptyList(), armada.definicion.secciones)
        assertEquals(emptyList(), armada.desconocidas)
    }

    @Test
    fun resuelta_segun_el_estado_de_la_configuracion() {
        val conPerfil = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(tresReordenadas))
        assertTrue(conPerfil.porPerfil)
        assertFalse(conPerfil.sinPerfil)
        assertNull(conPerfil.primeraVezSinConexion)
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica", "odo_odontograma"), conPerfil.definicion.tiposConsulta.single().secciones)

        val desconocida = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(perfil(s("odo_examen_clinico", "Examen"))))
        assertEquals(listOf("odo_examen_clinico"), desconocida.desconocidas)

        val sinPerfil = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.SinPerfil)
        assertTrue(sinPerfil.sinPerfil)
        assertNull(sinPerfil.primeraVezSinConexion)
        assertEquals(emptyList(), sinPerfil.definicion.tiposConsulta.single().secciones)

        val primeraVez = EstadoConfigHc.PrimeraVezSinConexion("red", "Sin conexión con la HC de odontología")
        val sinConfig = resolverDefinicionOdontologia(catalogo, primeraVez)
        assertFalse(sinConfig.sinPerfil)
        assertEquals(primeraVez, sinConfig.primeraVezSinConexion)
        // Nunca vista: sin secciones (RF-11: no se muestra nada que no esté en un perfil recibido).
        assertEquals(emptyList(), sinConfig.definicion.secciones)
    }

    @Test
    fun con_perfil_se_ofrece_su_tipo_aunque_no_tenga_grupos() {
        // T3: sin grupos (la pantalla de siempre), «Nueva consulta» sigue ofreciendo `consulta`, como antes de la 107; también
        // con un perfil solo de secciones que la app no sabe mostrar (RF-13).
        val conPerfil = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(tresReordenadas))
        assertEquals(listOf("consulta"), conPerfil.tiposNuevos.map { it.codigo })
        val soloNuevas = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(perfil(s("odo_plan_pagos", "Plan de pagos"))))
        assertEquals(listOf("consulta"), soloNuevas.tiposNuevos.map { it.codigo })
        // Sin perfil o sin la configuración la primera vez, ninguno (RF-32), como clínica.
        assertEquals(emptyList(), resolverDefinicionOdontologia(catalogo, EstadoConfigHc.SinPerfil).tiposNuevos)
        val primeraVez = EstadoConfigHc.PrimeraVezSinConexion("red", "Sin conexión con la HC de odontología")
        assertEquals(emptyList(), resolverDefinicionOdontologia(catalogo, primeraVez).tiposNuevos)
    }

    @Test
    fun las_secciones_del_perfil_para_configuracion_salen_del_tipo_sin_grupos() {
        // T3: `seccionesDelPerfil` (Configuración → Secciones) con un tipo sin grupos usa sus secciones, en el orden del perfil.
        val def = armarDefinicionOdontologia(catalogo, tresReordenadas).definicion
        assertEquals(listOf("odo_trabajo_realizado", "odo_alerta_medica", "odo_odontograma"), com.salud360.core.data.hcgeneral.seccionesDelPerfil(def))
        assertEquals(emptyList(), com.salud360.core.data.hcgeneral.seccionesDelPerfil(armarDefinicionOdontologia(catalogo, null).definicion))
    }
}
