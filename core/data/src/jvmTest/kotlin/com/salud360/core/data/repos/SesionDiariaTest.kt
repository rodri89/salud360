package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.json
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.auth.Credenciales
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.hc.Consulta
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * La sesión dura hasta que cambia el día: la regla pura [sesionVencida] y cómo la usa `AuthRepository` (login online, `restaurar`,
 * `revisarVencimiento`, ingreso sin señal). SQLite temporal, reloj falso en UTC y un turnos falso en `127.0.0.1` (o un puerto cerrado
 * para «sin señal»). Mails, tokens y contraseñas inventados.
 */
class SesionDiariaTest {
    private val dia = LocalDate(2026, 12, 8)
    private val diaSiguiente = LocalDate(2026, 12, 9)
    private val diaAnterior = LocalDate(2026, 12, 7)

    // ---- Regla pura ----

    @Test
    fun el_mismo_dia_la_sesion_sigue() = assertFalse(sesionVencida(dia, dia))

    @Test
    fun al_dia_siguiente_vence() = assertTrue(sesionVencida(dia, diaSiguiente))

    @Test
    fun sin_fecha_de_ingreso_esta_vencida() = assertTrue(sesionVencida(null, dia))

    @Test
    fun con_el_reloj_atrasado_esta_vencida() = assertTrue(sesionVencida(dia, diaAnterior))

    // ---- AuthRepository ----

    @Test
    fun el_login_online_pone_la_fecha_de_hoy_y_la_guarda() = runBlocking {
        TurnosFalso().use { turnos ->
            val e = escena(turnos.url)
            val r = e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
            assertIs<ResultadoLogin.Ok>(r)
            assertFalse(r.offline)
            assertEquals(dia, r.sesion.fechaIngreso)
            assertEquals(dia, e.sesionGuardada()?.fechaIngreso)
        }
    }

    @Test
    fun restaurar_el_mismo_dia_conserva_la_sesion_y_su_fecha() = runBlocking {
        TurnosFalso().use { turnos ->
            val e = escena(turnos.url)
            e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
            // Más tarde, el mismo día, se vuelve a abrir la app (otro repositorio sobre la misma base); `restaurar` refresca el perfil
            // con turnos (`refrescarPerfilRemoto`) y la fecha no se pierde en el camino.
            e.reloj.ahora = e.reloj.ahora + 10.hours
            val otra = e.otroRepo(turnos.url)
            val s = otra.restaurar()
            assertNotNull(s)
            assertEquals(dia, s.fechaIngreso)
            assertEquals(dia, otra.sesion.value?.fechaIngreso)
            assertEquals(dia, e.sesionGuardada()?.fechaIngreso)
            assertTrue(turnos.perfiles > 0, "restaurar tendría que haber refrescado el perfil con turnos")
        }
    }

    @Test
    fun restaurar_al_dia_siguiente_cierra_la_sesion_y_la_borra() = runBlocking {
        TurnosFalso().use { turnos ->
            val e = escena(turnos.url)
            e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
            e.reloj.ahora = medianoche(diaSiguiente)
            val otra = e.otroRepo(turnos.url)
            assertNull(otra.restaurar())
            assertNull(otra.sesion.value)
            assertNull(e.sesionGuardada())
        }
    }

    @Test
    fun restaurar_con_el_reloj_atrasado_cierra_la_sesion() = runBlocking {
        val e = escena()
        e.guardarSesion(fecha = dia)
        e.reloj.ahora = medianoche(diaAnterior)
        assertNull(e.repo.restaurar())
        assertNull(e.sesionGuardada())
    }

    @Test
    fun revisarVencimiento_cierra_solo_cuando_cambia_el_dia() = runBlocking {
        TurnosFalso().use { turnos ->
            val e = escena(turnos.url)
            e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
            e.reloj.ahora = e.reloj.ahora + 12.hours
            assertFalse(e.repo.revisarVencimiento())
            assertNotNull(e.repo.sesion.value)

            e.reloj.ahora = medianoche(diaSiguiente)
            assertTrue(e.repo.revisarVencimiento())
            assertNull(e.repo.sesion.value)
            assertNull(e.sesionGuardada())
            // Sin sesión no hay nada que revisar.
            assertFalse(e.repo.revisarVencimiento())
        }
    }

    @Test
    fun refrescarPerfil_conserva_la_fecha() = runBlocking {
        TurnosFalso().use { turnos ->
            val e = escena(turnos.url)
            e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
            e.repo.refrescarPerfil()
            assertEquals(dia, e.repo.sesion.value?.fechaIngreso)
            assertEquals(dia, e.sesionGuardada()?.fechaIngreso)
        }
    }

    @Test
    fun sin_senal_con_la_sesion_del_dia_entra_y_la_conserva() = runBlocking {
        val e = escena()
        e.guardarSesion(fecha = dia)
        val r = e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
        assertIs<ResultadoLogin.Ok>(r)
        assertTrue(r.offline)
        assertEquals(dia, r.sesion.fechaIngreso)
    }

    @Test
    fun sin_senal_con_la_sesion_vencida_no_entra() = runBlocking {
        val e = escena()
        e.guardarSesion(fecha = diaAnterior)
        val r = e.repo.login(Credenciales(EMAIL, "clave-de-prueba"))
        assertEquals(ResultadoLogin.SinConexionYSinSesionPrevia, r)
        assertNull(e.repo.sesion.value)
        assertNull(e.sesionGuardada())
    }

    @Test
    fun una_sesion_guardada_antes_de_este_cambio_se_lee_y_esta_vencida() = runBlocking {
        val e = escena()
        // El JSON tal como lo guardaba la app antes: sin `fechaIngreso`.
        val viejo = """{"usuario":{"id":"u-adm","email":"$EMAIL","nombre":"Admin","apellido":"Prueba","rol":"ADMIN"},"token":"tok-viejo"}"""
        assertNull(json.decodeFromString<Sesion>(viejo).fechaIngreso)
        e.db.authQueries.guardarSesion("u-adm", "tok-viejo", viejo, 1L)
        assertNull(e.repo.restaurar())
        assertNull(e.sesionGuardada())
    }

    @Test
    fun lo_pendiente_de_envio_sigue_despues_del_cierre_por_vencimiento() = runBlocking {
        val e = escena()
        e.guardarSesion(fecha = diaAnterior)
        val pendiente = Consulta("c-prueba", "p-prueba", "m-prueba", "clinica", "control", diaAnterior)
        e.db.historiaClinicaQueries.upsertConsulta(pendiente.toRow(1L, dirty = true))

        assertNull(e.repo.restaurar())

        assertEquals(listOf("c-prueba"), e.db.historiaClinicaQueries.consultasDirty().lista { it.id })
    }

    @Test
    fun cerrar_sesion_a_mano_no_borra_la_contrasena_recordada() = runBlocking {
        val credencial = CredencialFalsa().apply { guardar(Credenciales(EMAIL, "clave-de-prueba")) }
        val e = escena()
        e.guardarSesion(fecha = dia)
        e.repo.restaurar()
        e.repo.logout()
        assertEquals(Credenciales(EMAIL, "clave-de-prueba"), credencial.leer())
    }

    // ---- Armado ----

    private class RelojFalso(var ahora: Instant) : Clock {
        override fun now(): Instant = ahora
    }

    private fun medianoche(d: LocalDate): Instant = d.atStartOfDayIn(TimeZone.UTC)

    private inner class Escena(val db: Salud360Db, val repo: AuthRepository, val reloj: RelojFalso) {
        fun otroRepo(turnosUrl: String) = repo(db, reloj, turnosUrl)

        suspend fun sesionGuardada(): Sesion? = db.authQueries.sesionActual().uno { json.decodeFromString<Sesion>(it.sesion_json) }

        /** La sesión de un ingreso anterior, con la fecha que se le pase. */
        suspend fun guardarSesion(fecha: LocalDate?) {
            val s = Sesion(Usuario("u-adm", EMAIL, "Admin", "Prueba", Rol.ADMIN), "tok-guardado", fechaIngreso = fecha)
            db.authQueries.guardarSesion(s.usuario.id, s.token, json.encodeToString(s), 1L)
        }
    }

    /** Turnos a un puerto cerrado salvo que se pase el del turnos falso: nunca a producción. */
    private fun escena(turnosUrl: String = "http://127.0.0.1:1"): Escena {
        val archivo = File.createTempFile("salud360-sesion-diaria", ".db").also { it.delete(); it.deleteOnExit() }
        val db = runBlocking { createDatabase(DriverFactory(archivo.absolutePath)) }
        val reloj = RelojFalso(medianoche(dia) + 9.hours)
        return Escena(db, repo(db, reloj, turnosUrl), reloj)
    }

    private fun repo(db: Salud360Db, reloj: RelojFalso, turnosUrl: String) = AuthRepository(
        db, ApiClient("http://127.0.0.1:1"), TurnosOnlineClient(turnosUrl), reloj = reloj, zonaHoraria = { TimeZone.UTC },
    )

    /** turnos falso: acepta el login de un administrador (token `tok-login`) y contesta su perfil. */
    private class TurnosFalso : AutoCloseable {
        @Volatile var perfiles = 0
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}"
        private val perfil = """{"usuario":{"id":3,"nombre":"Admin","email":"$EMAIL","tipo":1},"rol":"admin"}"""

        private fun responder(x: com.sun.net.httpserver.HttpExchange, texto: String) {
            val cuerpo = texto.toByteArray()
            x.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            x.sendResponseHeaders(200, cuerpo.size.toLong())
            x.responseBody.use { it.write(cuerpo) }
        }

        init {
            server.createContext("/") { x -> perfiles++; responder(x, """{"ok":true,"perfil":$perfil}""") }
            server.createContext("/api/salud360/auth/login") { x ->
                x.requestBody.readBytes()
                responder(x, """{"ok":true,"access_token":"tok-login","expires_at":null,"perfil":$perfil}""")
            }
            server.start()
        }

        override fun close() = server.stop(0)
    }

    private companion object {
        const val EMAIL = "admin@ejemplo.test"
    }
}

/** La credencial recordada de los tests: en memoria, sin cifrar. */
internal class CredencialFalsa : CredencialRecordada {
    var guardada: Credenciales? = null
    override suspend fun leer(): Credenciales? = guardada
    override suspend fun guardar(credenciales: Credenciales) { guardada = credenciales }
    override suspend fun borrar() { guardada = null }
}
