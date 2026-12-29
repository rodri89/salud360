package com.salud360.core.data.repos

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.salud360.core.data.AppConfig
import com.salud360.core.data.dataModule
import com.salud360.core.data.hcgeneral.ConfigGuardada
import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcApiClients
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Configuración del médico por historia clínica (spec 107, T1, RF-1 a RF-3): [ConfigHcRepository] con el código de la HC
 * guarda en `hc_config` la fila de odontología aparte de la de clínica (mismo médico, `hc_codigo = "odontologia"`), con la
 * misma regla de remota / guardada / primera vez, y el `dataModule` real registra el envoltorio [ConfigsHc] con uno por HC,
 * cada uno contra su propio servidor. Base SQLite en un archivo temporal, APIs falsas o servidores locales; datos inventados.
 */
class ConfigHcRepositoryOdontologiaTest {

    private val medico = "tobb-m1"
    private val odontologia = OdontologiaRepository.ESPECIALIDAD
    private val perfilOdo = PerfilHc(
        3, "Perfil de prueba odontología",
        listOf(PestaniaPerfil("Consulta", listOf(SeccionPerfil("odo_odontograma", "Odontograma", setOf(CONSULTA))))),
    )
    private val perfilClinica = PerfilHc(
        7, "Perfil de prueba clínica",
        listOf(PestaniaPerfil("Consulta", listOf(SeccionPerfil("nota", "Notas", setOf(CONSULTA))))),
    )

    private class ApiFalsa(var respuesta: PerfilHc? = null) : ConfigHcApi {
        var fallo: TobbException? = null
        var llamadas = 0
        override suspend fun config(): PerfilHc? {
            llamadas++
            fallo?.let { throw it }
            return respuesta
        }
    }

    private fun conBase(bloque: suspend (Salud360Db, SqlDriver) -> Unit) {
        val archivo = File.createTempFile("salud360-config-odo", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver), driver)
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private fun odo(db: Salud360Db, api: ConfigHcApi?) = ConfigHcRepository(db, api, odontologia)

    @Test
    fun por_defecto_es_el_de_clinica() = conBase { db, driver ->
        val repo = ConfigHcRepository(db, ApiFalsa(perfilClinica))
        assertEquals(CodigosHc.GENERAL, repo.codigoHc)
        repo.refrescar(medico)
        assertEquals(listOf(CodigosHc.GENERAL), codigos(driver))
    }

    @Test
    fun la_fila_de_odontologia_va_aparte_de_la_de_clinica() = conBase { db, driver ->
        val clinica = ConfigHcRepository(db, ApiFalsa(perfilClinica))
        val odo = odo(db, ApiFalsa(perfilOdo))
        assertEquals(odontologia, odo.codigoHc)

        odo.refrescar(medico)
        assertNull(clinica.guardada(medico), "lo de odontología no es la configuración de clínica")
        assertEquals(ConfigGuardada(perfilOdo), odo.guardada(medico))

        clinica.refrescar(medico)
        assertEquals(ConfigGuardada(perfilClinica), clinica.guardada(medico))
        assertEquals(ConfigGuardada(perfilOdo), odo.guardada(medico), "clínica no pisa la de odontología")
        assertEquals(listOf(CodigosHc.GENERAL, odontologia), codigos(driver))

        // Sin perfil en odontología no toca la de clínica.
        odo(db, ApiFalsa(null)).refrescar(medico)
        assertEquals(ConfigGuardada(null), odo.guardada(medico))
        assertEquals(ConfigGuardada(perfilClinica), clinica.guardada(medico))
    }

    @Test
    fun remota_buena_manda_y_un_fallo_usa_la_guardada_sin_vencimiento() = conBase { db, _ ->
        val api = ApiFalsa(perfilOdo)
        val repo = odo(db, api)
        assertEquals(EstadoConfigHc.ConPerfil(perfilOdo), repo.estado(medico, conRed = true))

        api.fallo = TobbException(403, "licencia_vencida", "Tu licencia está vencida")
        assertEquals(EstadoConfigHc.ConPerfil(perfilOdo), repo.estado(medico, conRed = true))
        val antes = api.llamadas
        assertEquals(EstadoConfigHc.ConPerfil(perfilOdo), repo.estado(medico, conRed = false))
        assertEquals(antes, api.llamadas, "sin red ni se pregunta")

        api.fallo = null
        api.respuesta = null
        assertEquals(EstadoConfigHc.SinPerfil, repo.estado(medico, conRed = true))
    }

    @Test
    fun primera_vez_sin_conexion_nombra_odontologia_y_no_usa_la_de_clinica() = conBase { db, _ ->
        ConfigHcRepository(db, ApiFalsa(perfilClinica)).refrescar(medico)
        val repo = odo(db, ApiFalsa(perfilOdo))
        assertEquals(
            EstadoConfigHc.PrimeraVezSinConexion("red", "Sin conexión con la historia clínica de odontología"),
            repo.estado(medico, conRed = false),
        )
        val api = ApiFalsa().apply { fallo = TobbException(403, "medico_no_vinculado", "Tu usuario no está vinculado") }
        assertEquals(
            EstadoConfigHc.PrimeraVezSinConexion("medico_no_vinculado", "Tu usuario no está vinculado"),
            odo(db, api).estado(medico, conRed = true),
        )
        assertNull(repo.guardada(medico))
    }

    @Test
    fun sin_url_de_odontologia_es_como_sin_conexion_y_lo_dice() = conBase { db, _ ->
        val repo = odo(db, null)
        val e = assertFailsWith<TobbException> { repo.refrescar(medico) }
        assertEquals("red", e.codigo)
        assertEquals("Este entorno no tiene configurada la historia clínica de odontología", e.message)
        // Clínica, con el texto de siempre.
        val c = assertFailsWith<TobbException> { ConfigHcRepository(db, null).refrescar(medico) }
        assertEquals("Este entorno no tiene configurada la historia clínica general", c.message)
        assertEquals(
            EstadoConfigHc.PrimeraVezSinConexion("red", "Sin conexión con la historia clínica general"),
            ConfigHcRepository(db, null).estado(medico, conRed = false),
        )
    }

    @Test
    fun un_fallo_no_borra_lo_guardado() = conBase { db, _ ->
        val api = ApiFalsa(perfilOdo)
        val repo = odo(db, api)
        repo.refrescar(medico)
        api.fallo = TobbException(0, "red", "Sin conexión")
        assertFailsWith<TobbException> { repo.refrescar(medico) }
        assertEquals(ConfigGuardada(perfilOdo), repo.guardada(medico))
    }

    // --- Koin: el envoltorio ConfigsHc del dataModule real ---

    private class Servidor(private val perfil: String) {
        val pedidos = CopyOnWriteArrayList<String>()
        private val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") { x ->
                val ruta = x.requestURI.path.removePrefix("/api/salud360/")
                pedidos.add("${x.requestMethod} $ruta")
                val (estado, cuerpo) = if (ruta == "config") 200 to """{"ok": true, "perfil": $perfil}"""
                else 404 to """{"ok": false, "mensaje": "No existe.", "codigo": "no_encontrado"}"""
                x.requestBody.readBytes()
                val bytes = cuerpo.toByteArray(Charsets.UTF_8)
                x.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                x.sendResponseHeaders(estado, bytes.size.toLong())
                x.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val url get() = "http://127.0.0.1:${http.address.port}"
        fun parar() = http.stop(0)
    }

    private val jsonClinica = """{"id": 7, "nombre": "De clínica", "pestanias": [{"nombre": "Consulta", "secciones":
        [{"seccion": "nota", "nombre": "Notas", "consulta": true, "telemedicina": false}]}]}"""
    private val jsonOdontologia = """{"id": 3, "nombre": "De odontología", "pestanias": [{"nombre": "Consulta", "secciones":
        [{"seccion": "odo_odontograma", "nombre": "Odontograma", "consulta": true, "telemedicina": false}]}]}"""

    private fun conKoin(clinica: Boolean, odontologia: Boolean, bloque: suspend (Koin, Servidor, Servidor, SqlDriver) -> Unit) {
        val sClinica = Servidor(jsonClinica)
        val sOdontologia = Servidor(jsonOdontologia)
        val archivo = File.createTempFile("salud360-configs", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    val urls = buildMap {
                        if (clinica) put(CodigosHc.GENERAL, sClinica.url)
                        if (odontologia) put(OdontologiaRepository.ESPECIALIDAD, sOdontologia.url)
                    }
                    val config = AppConfig(entorno = "dev", turnosUrl = "http://127.0.0.1:1", hcUrls = urls)
                    val koin = koinApplication {
                        modules(dataModule(Salud360Db(driver), config, mapOf(CodigosHc.GENERAL to "Clínica", OdontologiaRepository.ESPECIALIDAD to "Odontología")))
                    }.koin
                    koin.get<HcApiClients>().porEspecialidad.values.forEach { it.token = "token-de-prueba" }
                    bloque(koin, sClinica, sOdontologia, driver)
                } finally {
                    driver.close()
                }
            }
        } finally {
            sClinica.parar()
            sOdontologia.parar()
            archivo.delete()
        }
    }

    @Test
    fun con_las_dos_urls_cada_hc_pide_a_su_servidor_y_guarda_su_fila() = conKoin(clinica = true, odontologia = true) { koin, sC, sO, driver ->
        val configs = koin.get<ConfigsHc>()
        assertSame(configs, koin.get<ConfigsHc>(), "uno solo para toda la app")
        assertEquals(setOf(CodigosHc.GENERAL, odontologia), configs.porHc.keys)
        assertSame(koin.get<ConfigHcRepository>(), configs[CodigosHc.GENERAL], "el de clínica es el que se sigue pidiendo solo")

        val odo = assertNotNull(configs[odontologia])
        assertEquals(odontologia, odo.codigoHc)
        assertEquals("De odontología", (odo.estado(medico, conRed = true) as EstadoConfigHc.ConPerfil).perfil.nombre)
        assertEquals(listOf("GET config"), sO.pedidos.toList())
        assertEquals(emptyList(), sC.pedidos.toList(), "odontología no le pide nada a clínica")

        val clinicaRepo = koin.get<ConfigHcRepository>()
        assertEquals("De clínica", (clinicaRepo.estado(medico, conRed = true) as EstadoConfigHc.ConPerfil).perfil.nombre)
        assertEquals(listOf("GET config"), sC.pedidos.toList())
        assertEquals(listOf("GET config"), sO.pedidos.toList(), "clínica no le pide nada a odontología")
        assertEquals(listOf(CodigosHc.GENERAL, odontologia), codigos(driver))
    }

    @Test
    fun sin_url_de_odontologia_solo_esta_clinica_y_de_hc_dice_que_falta() = conKoin(clinica = true, odontologia = false) { koin, _, _, _ ->
        val configs = koin.get<ConfigsHc>()
        assertEquals(setOf(CodigosHc.GENERAL), configs.porHc.keys)
        assertNull(configs[odontologia])
        val sinUrl = configs.deHc(odontologia)
        assertEquals(odontologia, sinUrl.codigoHc)
        val e = assertFailsWith<TobbException> { sinUrl.refrescar(medico) }
        assertEquals("Este entorno no tiene configurada la historia clínica de odontología", e.message)
    }

    @Test
    fun sin_url_de_clinica_clinica_sigue_como_hoy() = conKoin(clinica = false, odontologia = true) { koin, _, _, _ ->
        val configs = koin.get<ConfigsHc>()
        // Clínica se sigue registrando sin URL (sin conexión, como hoy): está en el envoltorio y es el mismo.
        assertSame(koin.get<ConfigHcRepository>(), configs[CodigosHc.GENERAL])
        assertSame(configs[CodigosHc.GENERAL], configs.deHc(CodigosHc.GENERAL))
        assertTrue(odontologia in configs.porHc.keys)
        val e = assertFailsWith<TobbException> { koin.get<ConfigHcRepository>().refrescar(medico) }
        assertEquals("Este entorno no tiene configurada la historia clínica general", e.message)
    }

    private fun codigos(driver: SqlDriver): List<String> =
        driver.executeQuery(null, "SELECT hc_codigo FROM hc_config ORDER BY hc_codigo", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(c.getString(0)!!) })
        }, 0).value
}
