package com.salud360.especialidades.odontologia

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.odontologia.LugarDelAviso
import com.salud360.core.data.odontologia.NuevaConsultaPorPerfil
import com.salud360.core.data.odontologia.queHaceNuevaConsultaPorPerfil
import com.salud360.core.data.odontologia.seccionesDeLaVistaSinConsulta
import com.salud360.core.data.odontologia.textoSinPerfil
import com.salud360.core.data.repos.ConfigHcApi
import com.salud360.core.data.repos.ConfigHcRepository
import com.salud360.core.data.repos.ConfigsHc
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.salud360.features.hc.DefinicionesHc
import com.salud360.features.hc.EspecialidadContribution
import com.salud360.features.hc.EspecialidadRegistry
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 107 (T3; RF-5, RF-10, RF-11, RF-31): [DefinicionesHc] resuelve cada HC con perfiles por su código: odontología con su
 * catálogo, su armador (`armarDefinicionOdontologia`) y su configuración de [ConfigsHc]; clínica con `resolverDefinicion` y la
 * suya, como hoy. Sin URL de odontología en el entorno, la definición fija de siempre (la 101). Base SQLite en un archivo
 * temporal y APIs falsas; datos inventados.
 */
class DefinicionesHcOdontologiaTest {

    private val medico = "tobb-m1"
    private val codigo = OdontologiaRepository.ESPECIALIDAD

    private class ApiFalsa(var respuesta: PerfilHc?) : ConfigHcApi {
        var fallo: TobbException? = null
        override suspend fun config(): PerfilHc? {
            fallo?.let { throw it }
            return respuesta
        }
    }

    private fun perfil(vararg secciones: Pair<String, String>) = PerfilHc(
        3, "Perfil de prueba",
        listOf(PestaniaPerfil("Consulta", secciones.map { (id, nombre) -> SeccionPerfil(id, nombre, setOf(CONSULTA)) })),
    )

    /** Una HC con perfiles sin armador propio, como clínica (la base es la de odontología con otro código: solo importa el armado). */
    private val catalogoClinica = CatalogoHc(base = odontologia.copy(codigo = CodigosHc.GENERAL, nombre = "Clínica"), secciones = catalogoHcOdontologia.secciones)
    private val clinica = EspecialidadContribution(catalogoClinica.base, catalogo = catalogoClinica)

    /** El registro como lo arma `hcFeatureModule` con estas contribuciones (sin escrituras: necesitan Koin). */
    private val registry = listOf(odontologiaContribution, clinica).let { cs ->
        EspecialidadRegistry(
            definiciones = cs.map { it.definicion },
            renderers = emptyMap(),
            catalogos = cs.mapNotNull { c -> c.catalogo?.let { c.definicion.codigo to it } }.toMap(),
            armadores = cs.mapNotNull { c -> c.armador?.let { c.definicion.codigo to it } }.toMap(),
        )
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-definiciones-odo", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private fun definiciones(db: Salud360Db, odo: ConfigHcApi?, cli: ConfigHcApi? = ApiFalsa(null)) = DefinicionesHc(
        registry,
        ConfigsHc(
            db,
            listOfNotNull(
                CodigosHc.GENERAL to ConfigHcRepository(db, cli),
                odo?.let { codigo to ConfigHcRepository(db, it, codigo) },
            ).toMap(),
        ),
    )

    @Test
    fun la_contribucion_aporta_su_catalogo_sin_lo_de_afuera_y_su_armador() {
        assertSame(catalogoHcOdontologia, odontologiaContribution.catalogo)
        assertFalse(catalogoHcOdontologia.muestraFueraDelPerfil)
        assertNotNull(odontologiaContribution.armador)
        // Por defecto (clínica) se sigue mostrando lo de afuera en solo lectura (RF-22/RF-34 de la 001).
        assertTrue(catalogoClinica.muestraFueraDelPerfil)
    }

    @Test
    fun odontologia_con_url_se_arma_con_el_perfil_del_medico() = conBase { db ->
        val defs = definiciones(db, ApiFalsa(perfil("odo_odontograma" to "Dientes", "odo_alerta_medica" to "Alerta", "odo_plan_pagos" to "Plan de pagos")))
        assertNull(defs.estatica(codigo), "con perfiles no hay definición fija")
        assertSame(catalogoHcOdontologia, defs.catalogo(codigo))
        val r = defs.resolver(codigo, medico)!!
        assertTrue(r.porPerfil)
        val tipo = r.definicion.tiposConsulta.single()
        assertEquals("consulta", tipo.codigo)
        // RF-10, RF-11: solo las del perfil, en su orden y con su nombre; nada de afuera, ni para leer. Spec 105 (T8): el plan de
        // pagos ya se sabe mostrar.
        assertEquals(listOf("odo_odontograma", "odo_alerta_medica", "odo_plan_pagos"), tipo.secciones)
        assertEquals(listOf("Dientes", "Alerta", "Plan de pagos"), r.definicion.secciones.map { it.titulo })
        assertEquals(emptyList(), r.desconocidas)
        assertEquals(listOf("consulta"), r.tiposNuevos.map { it.codigo })
    }

    @Test
    fun un_cambio_de_perfil_en_la_web_se_ve_al_volver_a_resolver() = conBase { db ->
        // RF-5: sin publicar otra versión de la app.
        val api = ApiFalsa(perfil("odo_alerta_medica" to "Alerta"))
        val defs = definiciones(db, api)
        assertEquals(listOf("odo_alerta_medica"), defs.resolver(codigo, medico)!!.definicion.tiposConsulta.single().secciones)
        api.respuesta = perfil("odo_trabajo_realizado" to "Trabajos", "odo_radiografias" to "Rx")
        assertEquals(listOf("odo_trabajo_realizado", "odo_radiografias"), defs.resolver(codigo, medico)!!.definicion.tiposConsulta.single().secciones)
    }

    @Test
    fun sin_perfil_las_consultas_quedan_sin_secciones() = conBase { db ->
        // RF-31.
        val r = definiciones(db, ApiFalsa(null)).resolver(codigo, medico)!!
        assertTrue(r.sinPerfil)
        assertEquals(emptyList(), r.definicion.secciones)
        assertEquals(emptyList(), r.definicion.tiposConsulta.single().secciones)
        assertEquals(emptyList(), r.tiposNuevos)
    }

    @Test
    fun sin_conexion_vale_la_ultima_recibida_y_la_de_clinica_va_aparte() = conBase { db ->
        val odo = ApiFalsa(perfil("odo_radiografias" to "Rx"))
        val cli = ApiFalsa(null)
        val defs = definiciones(db, odo, cli)
        defs.resolver(codigo, medico)
        odo.fallo = TobbException(0, "red", "Sin conexión")
        val r = defs.resolver(codigo, medico)!!
        assertEquals(listOf("odo_radiografias"), r.definicion.tiposConsulta.single().secciones)
        // Clínica sigue con su propia fila (sin perfil) y su armado de siempre (Consulta, Telemedicina, HC digitalizada).
        val c = defs.resolver(CodigosHc.GENERAL, medico)!!
        assertTrue(c.sinPerfil)
        assertEquals(3, c.definicion.tiposConsulta.size)
    }

    @Test
    fun la_primera_vez_sin_conexion_no_muestra_nada() = conBase { db ->
        val api = ApiFalsa(null).apply { fallo = TobbException(0, "red", "Sin conexión") }
        val r = definiciones(db, api).resolver(codigo, medico)!!
        assertNotNull(r.primeraVezSinConexion)
        assertEquals(emptyList(), r.definicion.secciones)
    }

    @Test
    fun sin_url_de_odontologia_queda_la_definicion_fija_de_siempre() = conBase { db ->
        // Entorno sin `hc.odontologia` (la 101): ni perfil ni aviso de primera vez.
        val defs = definiciones(db, odo = null)
        assertNull(defs.catalogo(codigo))
        val fija = defs.estatica(codigo)!!
        assertSame(odontologia, fija.definicion)
        assertFalse(fija.porPerfil)
        assertEquals(fija, defs.resolver(codigo, medico))
        // Clínica sin URL sigue igual que hoy: se resuelve con su configuración (sin conexión), no con la fija.
        assertNull(definiciones(db, odo = null, cli = null).estatica(CodigosHc.GENERAL))
    }

    @Test
    fun nueva_consulta_y_vista_sin_consulta_segun_el_perfil() = conBase { db ->
        // T4 (RF-10, RF-11, RF-13): con perfil crea, aunque solo tenga secciones de solo lectura (las de ortodoncia de la 105); la
        // vista sin consulta, solo las del perfil.
        val api = ApiFalsa(perfil("odo_trabajo_realizado" to "Trabajos", "odo_alerta_medica" to "Alerta"))
        val defs = definiciones(db, api)
        val r = defs.resolver(codigo, medico)!!
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(r))
        assertEquals(listOf("Trabajos", "Alerta"), seccionesDeLaVistaSinConsulta(r).map { it.titulo })
        assertNull(textoSinPerfil(r, LugarDelAviso.HISTORIA_CLINICA))
        api.respuesta = perfil("odo_plan_pagos" to "Plan de pagos")
        val soloLectura = defs.resolver(codigo, medico)
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(soloLectura))
        // Spec 105 (RF-22, RF-31): en la vista sin consulta también, menos las ocultas por el médico.
        api.respuesta = perfil("odo_historia_medica" to "Historia", "odo_examen_clinico" to "Extrabucal", "odo_examen_intrabucal" to "Intrabucal", "odo_plan_pagos" to "Pagos")
        val orto = defs.resolver(codigo, medico)!!
        assertEquals(listOf("Historia", "Extrabucal", "Intrabucal", "Pagos"), seccionesDeLaVistaSinConsulta(orto).map { it.titulo })
        assertEquals(listOf("Historia", "Pagos"), seccionesDeLaVistaSinConsulta(orto, setOf("odo_examen_clinico", "odo_examen_intrabucal")).map { it.titulo })
    }

    @Test
    fun sin_perfil_nueva_consulta_no_crea_y_avisa() = conBase { db ->
        // T4 (RF-30 a RF-32): el botón está, no crea nada y la vista sin consulta queda sin secciones, con el aviso.
        val r = definiciones(db, ApiFalsa(null)).resolver(codigo, medico)!!
        assertEquals(NuevaConsultaPorPerfil.AVISO, queHaceNuevaConsultaPorPerfil(r))
        assertEquals(emptyList(), seccionesDeLaVistaSinConsulta(r))
        assertEquals("Hasta entonces la consulta se ve sin secciones.", textoSinPerfil(r, LugarDelAviso.CONSULTA))
        // Clínica sin perfil, como hoy: sin botón y con su texto.
        val c = definiciones(db, ApiFalsa(null), ApiFalsa(null)).resolver(CodigosHc.GENERAL, medico)!!
        assertEquals(NuevaConsultaPorPerfil.NO_SE_OFRECE, queHaceNuevaConsultaPorPerfil(c))
        assertEquals(
            "Hasta entonces no podés cargar consultas nuevas. Las anteriores se pueden abrir para leerlas.",
            textoSinPerfil(c, LugarDelAviso.HISTORIA_CLINICA),
        )
    }

    @Test
    fun sin_url_de_odontologia_nueva_consulta_y_la_vista_como_siempre() = conBase { db ->
        // Decisión del usuario (2026-12-11): sin la URL, la 101 (crea y, si hubiera vista, las cinco secciones).
        val fija = definiciones(db, odo = null).resolver(codigo, medico)!!
        assertEquals(NuevaConsultaPorPerfil.CREAR, queHaceNuevaConsultaPorPerfil(fija))
        assertEquals(odontologia.secciones, seccionesDeLaVistaSinConsulta(fija))
    }
}
