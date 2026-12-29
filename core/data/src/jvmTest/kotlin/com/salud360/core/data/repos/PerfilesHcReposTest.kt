package com.salud360.core.data.repos

import com.salud360.core.data.AppConfig
import com.salud360.core.data.dataModule
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcApiClients
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.especialidad.CodigosHc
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
 * Perfiles HC por historia clínica (spec 106, T5, RF-20, RF-25, RF-28): el `dataModule` real registra el envoltorio
 * [PerfilesHcRepos] con un [PerfilesHcRepository] por cada HC con perfiles y URL en el entorno (clínica y odontología), cada
 * uno contra su propio servidor, sin que Koin los confunda (borra los genéricos: por eso el envoltorio). El de clínica es el
 * mismo que se sigue pidiendo solo (`PerfilesHcRepository`), así el aviso de asignaciones cambiadas es uno.
 *
 * Dos servidores locales de la JVM (`127.0.0.1`) que contestan el catálogo de cada HC; datos inventados.
 */
class PerfilesHcReposTest {

    private class Servidor(val nombre: String, private val catalogo: String) {
        val pedidos = CopyOnWriteArrayList<String>()
        private val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") { x ->
                val ruta = x.requestURI.path.removePrefix("/api/salud360/")
                pedidos.add("${x.requestMethod} $ruta")
                val (estado, cuerpo) = when {
                    ruta == "config/catalogo" -> 200 to """{"ok": true, "secciones": $catalogo}"""
                    ruta == "config/perfiles" -> 200 to """{"ok": true, "perfiles": [{"id": 1, "nombre": "De $nombre", "medicos": 2}]}"""
                    ruta.startsWith("config/asignaciones/") && x.requestMethod == "PUT" ->
                        200 to """{"ok": true, "asignacion": {"medico_id_tobb": 43, "vinculado": false, "perfil_id": null}}"""
                    else -> 404 to """{"ok": false, "mensaje": "No existe.", "codigo": "no_encontrado"}"""
                }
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

    private val catalogoClinica = """[{"id": "motivo_consulta", "nombre": "Motivo de consulta", "descripcion": ""}]"""
    private val catalogoOdontologia = """[{"id": "odo_alerta_medica", "nombre": "Alerta médica", "descripcion": ""},
        {"id": "odo_plan_pagos", "nombre": "Plan de pagos", "descripcion": ""}]"""

    /** Koin con el `dataModule` real; [urls] dice qué HC tienen URL (`"clinica"`/`"odontologia"` → servidor local). */
    private fun conKoin(clinica: Boolean, odontologia: Boolean, bloque: suspend (Koin, Servidor, Servidor) -> Unit) {
        val sClinica = Servidor("clínica", catalogoClinica)
        val sOdontologia = Servidor("odontología", catalogoOdontologia)
        val archivo = File.createTempFile("salud360-perfiles", ".db").also { it.delete() }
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
                    bloque(koin, sClinica, sOdontologia)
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
    fun con_las_dos_urls_hay_un_repositorio_por_hc_y_cada_uno_usa_su_servidor() = conKoin(clinica = true, odontologia = true) { koin, sC, sO ->
        val repos = koin.get<PerfilesHcRepos>()
        assertEquals(setOf(CodigosHc.GENERAL, OdontologiaRepository.ESPECIALIDAD), repos.porHc.keys)
        val clinica = assertNotNull(repos[CodigosHc.GENERAL])
        val odontologia = assertNotNull(repos[OdontologiaRepository.ESPECIALIDAD])
        assertEquals(CodigosHc.GENERAL, clinica.codigoHc)
        assertEquals(OdontologiaRepository.ESPECIALIDAD, odontologia.codigoHc)

        assertEquals(listOf("odo_alerta_medica", "odo_plan_pagos"), odontologia.catalogo().map { it.id })
        assertEquals(listOf("GET config/catalogo"), sO.pedidos.toList())
        assertEquals(emptyList(), sC.pedidos.toList(), "el de odontología no le pide nada a clínica")

        assertEquals(listOf("motivo_consulta"), clinica.catalogo().map { it.id })
        assertEquals(listOf("De clínica"), clinica.perfiles().map { it.nombre })
        assertEquals(listOf("GET config/catalogo", "GET config/perfiles"), sC.pedidos.toList())
        assertEquals(listOf("GET config/catalogo"), sO.pedidos.toList(), "el de clínica no le pide nada a odontología")
    }

    @Test
    fun el_de_clinica_es_el_mismo_que_se_pide_solo_y_comparte_el_aviso_de_asignaciones() = conKoin(clinica = true, odontologia = true) { koin, _, sO ->
        val repos = koin.get<PerfilesHcRepos>()
        assertSame(koin.get<PerfilesHcRepository>(), repos[CodigosHc.GENERAL], "quien ya pide `PerfilesHcRepository` sigue con el de clínica")
        assertSame(repos, koin.get<PerfilesHcRepos>(), "uno solo para toda la app")

        // Asignar en odontología va a su servidor (RF-25) y avisa solo en su repositorio.
        val asignada = repos.porHc.getValue(OdontologiaRepository.ESPECIALIDAD).asignar(43, null)
        assertEquals(43L, asignada.medicoIdTobb)
        assertNull(asignada.perfilId)
        assertEquals(listOf("PUT config/asignaciones/43"), sO.pedidos.toList())
    }

    @Test
    fun sin_url_de_odontologia_solo_esta_clinica_como_hoy() = conKoin(clinica = true, odontologia = false) { koin, _, _ ->
        val repos = koin.get<PerfilesHcRepos>()
        assertEquals(setOf(CodigosHc.GENERAL), repos.porHc.keys)
        assertNull(repos[OdontologiaRepository.ESPECIALIDAD])
    }

    @Test
    fun sin_url_de_clinica_solo_esta_odontologia_y_el_de_clinica_sigue_registrado_como_sin_conexion() =
        conKoin(clinica = false, odontologia = true) { koin, _, _ ->
            val repos = koin.get<PerfilesHcRepos>()
            assertEquals(setOf(OdontologiaRepository.ESPECIALIDAD), repos.porHc.keys)
            // El de clínica de siempre se sigue resolviendo (sin URL = sin conexión, como hoy), con el mismo mensaje.
            val e = assertFailsWith<TobbException> { koin.get<PerfilesHcRepository>().catalogo() }
            assertEquals("red", e.codigo)
            assertEquals("Este entorno no tiene configurada la historia clínica general", e.message)
        }

    @Test
    fun sin_ninguna_url_el_envoltorio_queda_vacio() = conKoin(clinica = false, odontologia = false) { koin, _, _ ->
        assertTrue(koin.get<PerfilesHcRepos>().porHc.isEmpty())
    }

    @Test
    fun sin_cliente_el_mensaje_nombra_la_historia_clinica_de_ese_repositorio() = runBlocking {
        val odontologia = PerfilesHcRepository(null, OdontologiaRepository.ESPECIALIDAD, "historia clínica de odontología")
        val e = assertFailsWith<TobbException> { odontologia.perfiles() }
        assertEquals("red", e.codigo)
        assertEquals("Este entorno no tiene configurada la historia clínica de odontología", e.message)
        // Sin decir nada, es el de clínica de siempre.
        assertEquals(CodigosHc.GENERAL, PerfilesHcRepository(null).codigoHc)
    }

    @Test
    fun de_hc_sin_url_da_uno_sin_conexion_que_lo_dice_y_con_url_el_registrado() = conKoin(clinica = false, odontologia = true) { koin, _, _ ->
        // T7 (RF-18): el alta y la ficha piden el de cada HC del médico; sin URL, el panel dice que el entorno no la tiene.
        val repos = koin.get<PerfilesHcRepos>()
        assertSame(repos[OdontologiaRepository.ESPECIALIDAD], repos.deHc(OdontologiaRepository.ESPECIALIDAD))
        val clinica = repos.deHc(CodigosHc.GENERAL)
        assertEquals(CodigosHc.GENERAL, clinica.codigoHc)
        val e = assertFailsWith<TobbException> { clinica.perfiles() }
        assertEquals("red", e.codigo)
        assertEquals("Este entorno no tiene configurada la historia clínica general", e.message)
    }

    @Test
    fun de_hc_sin_url_de_odontologia() = conKoin(clinica = true, odontologia = false) { koin, _, _ ->
        val e = assertFailsWith<TobbException> { koin.get<PerfilesHcRepos>().deHc(OdontologiaRepository.ESPECIALIDAD).asignar(43, 1) }
        assertEquals("red", e.codigo)
        assertEquals("Este entorno no tiene configurada la historia clínica de odontología", e.message)
    }
}
