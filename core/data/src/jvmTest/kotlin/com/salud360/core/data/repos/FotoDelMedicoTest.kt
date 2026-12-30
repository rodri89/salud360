package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.medico.EstadoDeFoto
import com.salud360.core.data.medico.FOTO_POR_DEFECTO
import com.salud360.core.data.medico.AVISO_TURNOS_SIN_EL_PEDIDO_FOTO
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Spec 013 (T7; RF-6 a RF-9, RF-11, RF-11b, RF-18 a RF-20): subir y quitar la foto del médico contra un turnos falso en
 * `127.0.0.1` (nunca producción). La copia cambia recién con la respuesta, con su propia consulta (nada `dirty`, nada más del
 * médico cambia), y el pedido termina aunque se cancele el scope de quien lo pidió. Datos e imágenes inventados.
 */
class FotoDelMedicoTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)
    private val id7 = TobbIds.medico(7)

    private class Respuesta(val estado: Int, val bytes: ByteArray, val tipo: String = "application/json") {
        constructor(estado: Int, texto: String, tipo: String = "application/json") : this(estado, texto.toByteArray(), tipo)
    }

    private class TurnosFalso : AutoCloseable {
        val pedidos = CopyOnWriteArrayList<String>()
        val cuerpos = CopyOnWriteArrayList<String>()
        val respuestas = java.util.concurrent.ConcurrentHashMap<String, Respuesta>()

        @Volatile
        var antesDeResponder: ((String) -> Unit)? = null
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url get() = "http://127.0.0.1:${server.address.port}"

        init {
            server.executor = java.util.concurrent.Executors.newCachedThreadPool()
            server.createContext("/") { x ->
                val clave = "${x.requestMethod} ${x.requestURI.path.removePrefix("/api/salud360/")}"
                cuerpos += String(x.requestBody.readBytes(), Charsets.ISO_8859_1)
                pedidos += clave
                antesDeResponder?.invoke(clave)
                val r = respuestas[clave] ?: Respuesta(404, "<html>Not Found</html>", "text/html")
                val b = r.bytes
                x.responseHeaders.add("Content-Type", r.tipo)
                x.sendResponseHeaders(r.estado, b.size.toLong())
                x.responseBody.use { it.write(b) }
            }
            server.start()
        }

        fun ok(metodo: String, foto: String) {
            respuestas["$metodo medicos/7/foto"] = Respuesta(200, """{"ok":true,"medico":{"id":7,"foto":"$foto"}}""")
        }

        override fun close() = server.stop(0)
    }

    private var reloj = 1_000_000L

    private class Escena(val db: Salud360Db, val fotos: FotosDeMedicos, val foto: FotoDelMedico)

    private suspend fun escena(url: String, activo: Boolean = true): Escena {
        val archivo = File.createTempFile("salud360-013-subir", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        db.authQueries.upsertMedico(
            Medico(id7, "tobb-u1007", "Ana", "Inventada", telefono = "111", foto = "m7_1_vieja.png", activo = activo).toRow(5, dirty = false),
        )
        val cliente = TurnosOnlineClient(url).apply { token = "tok-de-prueba" }
        val fotos = FotosDeMedicos(db, cliente, ahora = { reloj })
        return Escena(db, fotos, FotoDelMedico(db, cliente, fotos))
    }

    private suspend fun Salud360Db.fila() = authQueries.medicoPorId(id7).uno { it }!!

    private fun urlSinServidor(): String = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }

    @Test
    fun una_imagen_invalida_no_se_manda() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val aviso = e.foto.subir(id7, "a.gif", gif).await()
            assertFalse(aviso.ok)
            assertEquals(MotivoDeIcono.TIPO.texto, aviso.texto, "RF-5")
            assertEquals(emptyList(), t.pedidos.toList())
        }
    }

    @Test
    fun subir_manda_el_campo_foto_y_con_la_respuesta_guarda_la_version_sin_dirty_e_invalida_la_memoria() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            // La memoria ya tenía un fallo de la versión que va a quedar (de una lectura anterior): tiene que olvidarlo.
            t.respuestas["GET medicos/7/foto"] = Respuesta(500, "error", "text/html")
            e.db.authQueries.guardarFotoMedico("m7_2_nueva.png", id7)
            assertEquals(EstadoDeFoto.NoSeCargo, withTimeout(5_000) { e.fotos.observar(id7).first { it != EstadoDeFoto.Cargando } })
            e.db.authQueries.guardarFotoMedico("m7_1_vieja.png", id7)
            val antes = e.db.fila()
            t.respuestas["GET medicos/7/foto"] = Respuesta(200, png, "image/png")
            t.ok("POST", "m7_2_nueva.png")
            val avisos = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(5_000) { e.foto.avisos.first() } }

            val aviso = e.foto.subir(id7, "logo.png", png).await()

            assertTrue(aviso.ok, aviso.texto)
            assertEquals("Foto de «Ana Inventada» guardada en turnos.", aviso.texto)
            assertEquals(aviso, avisos.await())
            assertTrue(t.cuerpos.last().contains("name=\"foto\""), "el multipart lleva el campo foto")
            assertEquals(antes.copy(foto = "m7_2_nueva.png"), e.db.fila(), "solo cambia la versión: ni dirty ni updated_at ni nada más")
            assertEquals(emptyList(), e.db.authQueries.medicosDirty().lista { it.id })
            assertIs<EstadoDeFoto.Lista>(withTimeout(5_000) { e.fotos.observar(id7).first { it != EstadoDeFoto.Cargando } }, "la memoria se invalidó")
            Unit
        }
    }

    @Test
    fun los_rechazos_dicen_su_motivo_y_no_cambian_nada() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val antes = e.db.fila()
            val casos = listOf(
                Respuesta(403, """{"ok":false,"codigo":"sin_permiso"}""") to "Solo el administrador puede cambiar la foto",
                Respuesta(404, """{"ok":false,"codigo":"medico_no_encontrado"}""") to "El médico «Ana Inventada» ya no existe en turnos",
                Respuesta(422, """{"ok":false,"codigo":"imagen_grande"}""") to MotivoDeIcono.GRANDE.texto,
                Respuesta(422, """{"ok":false,"codigo":"imagen_dimensiones"}""") to MotivoDeIcono.DIMENSIONES.texto,
                Respuesta(413, "<html>Request Entity Too Large</html>", "text/html") to MotivoDeIcono.GRANDE.texto,
                Respuesta(404, "<html>Not Found</html>", "text/html") to AVISO_TURNOS_SIN_EL_PEDIDO_FOTO,
            )
            for ((respuesta, texto) in casos) {
                t.respuestas["POST medicos/7/foto"] = respuesta
                val aviso = e.foto.subir(id7, "logo.png", png).await()
                assertFalse(aviso.ok)
                assertEquals(texto, aviso.texto, "status ${respuesta.estado}")
            }
            assertEquals(antes, e.db.fila())
        }
        val sinRed = escena(urlSinServidor())
        assertEquals("Sin conexión con turnos: no se cambió nada", sinRed.foto.subir(id7, "logo.png", png).await().texto)
        assertEquals("m7_1_vieja.png", sinRed.db.fila().foto)
    }

    @Test
    fun el_pedido_termina_y_avisa_aunque_se_cancele_el_scope_de_quien_llamo() = runBlocking {
        TurnosFalso().use { t ->
            t.ok("POST", "m7_2_nueva.png")
            val llego = CountDownLatch(1)
            val seguir = CountDownLatch(1)
            t.antesDeResponder = { clave -> if (clave == "POST medicos/7/foto") { llego.countDown(); seguir.await(5, TimeUnit.SECONDS) } }
            val e = escena(t.url)
            val avisos = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(10_000) { e.foto.avisos.first() } }
            val pantalla = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            pantalla.launch { e.foto.subir(id7, "logo.png", png).await() }
            assertTrue(llego.await(5, TimeUnit.SECONDS))
            pantalla.cancel()
            seguir.countDown()
            assertTrue(avisos.await().ok, "RF-11")
            assertEquals("m7_2_nueva.png", e.db.fila().foto)
        }
    }

    @Test
    fun con_el_medico_ya_inactivo_la_version_se_aplica_igual() = runBlocking {
        TurnosFalso().use { t ->
            t.ok("POST", "m7_2_nueva.png")
            val e = escena(t.url, activo = false)
            assertTrue(e.foto.subir(id7, "logo.png", png).await().ok)
            assertEquals("m7_2_nueva.png", e.db.fila().foto, "RF-11b")
        }
    }

    @Test
    fun quitar_deja_la_imagen_por_defecto() = runBlocking {
        TurnosFalso().use { t ->
            t.ok("DELETE", "medico_sin_foto.png")
            val e = escena(t.url)
            val aviso = e.foto.quitar(id7).await()
            assertTrue(aviso.ok)
            assertEquals("Foto de «Ana Inventada» quitada en turnos.", aviso.texto)
            assertEquals(FOTO_POR_DEFECTO, e.db.fila().foto)
            assertEquals(listOf("DELETE medicos/7/foto"), t.pedidos.toList())
            assertEquals(EstadoDeFoto.SinFoto, e.fotos.observar(id7).first())
        }
    }
}
