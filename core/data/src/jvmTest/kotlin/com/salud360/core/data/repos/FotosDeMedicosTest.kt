package com.salud360.core.data.repos

import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.medico.EstadoDeFoto
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 013 (T6; RF-2, RF-3, RF-13, RF-13b, RF-13c, RF-14): ver la foto del médico. Memoria por versión, el pedido con `v=`
 * y sin credenciales, el reintento a los 5 minutos y el vaciado. Turnos falso en `127.0.0.1` (nunca producción), reloj falso,
 * base temporal; imágenes inventadas.
 */
class FotosDeMedicosTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val png2 = png + byteArrayOf(1, 2, 3)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private class Pedido(val ruta: String, val consultaCruda: String?, val v: String?, val autorizacion: String?)

    /** `GET /api/salud360/medicos/{n}/foto`: responde lo que diga [respuesta] según la versión pedida. */
    private class TurnosFalso : AutoCloseable {
        val pedidos = CopyOnWriteArrayList<Pedido>()

        @Volatile
        var respuesta: (String?) -> Triple<Int, String, ByteArray> = { Triple(404, "application/json", """{"ok":false,"codigo":"sin_foto"}""".toByteArray()) }
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url get() = "http://127.0.0.1:${server.address.port}"

        init {
            server.createContext("/") { x ->
                val cruda = x.requestURI.rawQuery
                val v = cruda?.split("&")?.firstOrNull { it.startsWith("v=") }?.removePrefix("v=")?.let { URLDecoder.decode(it, "UTF-8") }
                pedidos += Pedido(x.requestURI.path, cruda, v, x.requestHeaders.getFirst("Authorization"))
                val (estado, tipo, cuerpo) = respuesta(v)
                x.responseHeaders.add("Content-Type", tipo)
                x.sendResponseHeaders(estado, cuerpo.size.toLong())
                x.responseBody.use { it.write(cuerpo) }
            }
            server.start()
        }

        override fun close() = server.stop(0)
    }

    private fun bytes(b: ByteArray) = Triple(200, "image/png", b)

    private var reloj = 1_000_000L

    private class Escena(val db: Salud360Db, val fotos: FotosDeMedicos)

    private suspend fun escena(t: TurnosFalso, foto: String?): Escena {
        val archivo = File.createTempFile("salud360-013-fotos", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        db.authQueries.upsertMedico(Medico(TobbIds.medico(7), "tobb-u1007", "Medico7", "Prueba", foto = foto).toRow(1, dirty = false))
        // Con token puesto: el pedido de la foto igual tiene que ir sin credenciales.
        val cliente = TurnosOnlineClient(t.url).apply { token = "tok-de-prueba" }
        return Escena(db, FotosDeMedicos(db, cliente, ahora = { reloj }))
    }

    private suspend fun FotosDeMedicos.listo(): EstadoDeFoto = withTimeout(5_000) { observar(TobbIds.medico(7)).first { it != EstadoDeFoto.Cargando } }

    @Test
    fun la_misma_version_se_pide_una_sola_vez() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { bytes(png) }
            val e = escena(t, "m7_1_ab.png")
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertEquals(1, t.pedidos.size, "RF-13: con la misma versión no se vuelve a pedir")
            assertEquals("/api/salud360/medicos/7/foto", t.pedidos.single().ruta)
        }
    }

    @Test
    fun si_cambia_la_version_en_la_base_el_flow_pide_la_nueva() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { v -> bytes(if (v == "m7_2_cd.png") png2 else png) }
            val e = escena(t, "m7_1_ab.png")
            val primera = assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertTrue(primera.bytes.contentEquals(png))
            e.db.authQueries.guardarFotoMedico("m7_2_cd.png", TobbIds.medico(7))
            val nueva = withTimeout(5_000) {
                e.fotos.observar(TobbIds.medico(7)).first { it is EstadoDeFoto.Lista && it.bytes.contentEquals(png2) }
            }
            assertIs<EstadoDeFoto.Lista>(nueva)
            assertEquals(listOf("m7_1_ab.png", "m7_2_cd.png"), t.pedidos.map { it.v })
        }
    }

    @Test
    fun el_pedido_lleva_la_version_codificada_y_sin_credenciales() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { bytes(png) }
            val e = escena(t, "Foto Pérez.jpg1567029135.jpg")
            e.fotos.listo()
            val p = t.pedidos.single()
            assertEquals("Foto Pérez.jpg1567029135.jpg", p.v, "turnos recibe la versión tal cual")
            assertFalse(p.consultaCruda!!.contains(' ') || p.consultaCruda.contains('é'), "codificada para URL: ${p.consultaCruda}")
            assertNull(p.autorizacion, "RF-14: sin credenciales, como siempre")
        }
    }

    @Test
    fun sin_foto_con_version_propia_no_se_cargo_y_un_gif_no_se_dibuja() = runBlocking {
        TurnosFalso().use { t ->
            assertEquals(EstadoDeFoto.NoSeCargo, escena(t, "m7_1_ab.png").fotos.listo(), "RF-2")
            t.respuesta = { bytes(gif) }
            assertEquals(EstadoDeFoto.NoDibujable, escena(t, "m7_1_ab.gif").fotos.listo(), "RF-3")
        }
    }

    @Test
    fun sin_foto_guardada_no_se_pide_nada() = runBlocking {
        TurnosFalso().use { t ->
            assertEquals(EstadoDeFoto.SinFoto, escena(t, "medico_sin_foto.png").fotos.observar(TobbIds.medico(7)).first())
            assertEquals(EstadoDeFoto.SinFoto, escena(t, null).fotos.observar(TobbIds.medico(7)).first())
            assertEquals(EstadoDeFoto.SinFoto, escena(t, "x.png").fotos.observar("local-medico-1").first(), "un médico que no es de turnos")
            assertEquals(0, t.pedidos.size)
        }
    }

    @Test
    fun un_fallo_no_se_reintenta_antes_de_5_minutos_y_si_despues_o_con_invalidar() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { Triple(500, "text/html", "<html>error</html>".toByteArray()) }
            val e = escena(t, "m7_1_ab.png")
            assertEquals(EstadoDeFoto.NoSeCargo, e.fotos.listo())
            t.respuesta = { bytes(png) }
            reloj += 4 * 60_000 + 59_000
            assertEquals(EstadoDeFoto.NoSeCargo, e.fotos.listo(), "a los 4:59 sigue el fallo recordado")
            assertEquals(1, t.pedidos.size)
            reloj += 1_000
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo(), "a los 5:00 se vuelve a pedir")
            assertEquals(2, t.pedidos.size)

            // Con `invalidar`, aunque no hayan pasado 5 minutos.
            t.respuesta = { Triple(500, "text/html", ByteArray(0)) }
            e.fotos.invalidar("m7_1_ab.png")
            assertEquals(EstadoDeFoto.NoSeCargo, e.fotos.listo())
            t.respuesta = { bytes(png) }
            e.fotos.invalidar("m7_1_ab.png")
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertEquals(4, t.pedidos.size)
        }
    }

    @Test
    fun vaciar_borra_todo() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { bytes(png) }
            val e = escena(t, "m7_1_ab.png")
            e.fotos.listo()
            e.fotos.vaciar()
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertEquals(2, t.pedidos.size, "RF-13c: la sesión siguiente la vuelve a pedir")
        }
    }

    // ---------- Corrección vuelta 1 (RF-13b, tercer caso): una lectura de turnos vuelve a informar la versión ----------

    @Test
    fun una_lectura_que_vuelve_a_informar_la_version_reintenta_solo_lo_que_fallo() = runBlocking {
        TurnosFalso().use { t ->
            t.respuesta = { Triple(500, "text/html", ByteArray(0)) }
            val e = escena(t, "m7_1_ab.png")
            assertEquals(EstadoDeFoto.NoSeCargo, e.fotos.listo())
            t.respuesta = { bytes(png) }
            e.fotos.invalidarSiFallo("m7_1_ab.png")
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo(), "se reintenta sin esperar los 5 minutos")
            assertEquals(2, t.pedidos.size)

            // Lo que ya está bien no se vuelve a pedir: ni de esta versión ni de una que nunca se pidió.
            e.fotos.invalidarSiFallo("m7_1_ab.png")
            e.fotos.invalidarSiFallo("m9_1_zz.png")
            assertIs<EstadoDeFoto.Lista>(e.fotos.listo())
            assertEquals(2, t.pedidos.size, "sin descargas de más")
        }
    }
}
