package com.salud360.core.data.network

import com.salud360.core.data.network.tobb.TobbConsultorio
import com.salud360.core.data.network.tobb.TobbConsultorioDelAdmin
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T6; RF-4, RF-18, RF-40, RF-43, RF-49, RF-51, transporte): bytes con sesión, subida multipart del ícono y los
 * pedidos públicos del login, que nunca llevan credenciales. Servidor HTTP falso en `127.0.0.1` (nunca el cliente por
 * omisión, que apunta a producción). Datos inventados.
 */
class TurnosOnlineClientBinarioTest {

    private class Pedido(val metodo: String, val ruta: String, val consulta: String, val encabezados: Map<String, List<String>>, val cuerpo: ByteArray) {
        fun encabezado(nombre: String): String? = encabezados.entries.firstOrNull { it.key.equals(nombre, ignoreCase = true) }?.value?.firstOrNull()
    }

    private class Respuesta(val estado: Int, val cuerpo: ByteArray, val tipo: String)

    private class TurnosFalso : AutoCloseable {
        private val respuestas = java.util.concurrent.ConcurrentHashMap<String, Respuesta>()
        val pedidos = java.util.concurrent.CopyOnWriteArrayList<Pedido>()
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        fun responder(metodo: String, ruta: String, estado: Int, cuerpo: ByteArray, tipo: String) {
            respuestas["$metodo $ruta"] = Respuesta(estado, cuerpo, tipo)
        }

        fun json(metodo: String, ruta: String, estado: Int, texto: String) = responder(metodo, ruta, estado, texto.encodeToByteArray(), "application/json")

        fun html(metodo: String, ruta: String, estado: Int) =
            responder(metodo, ruta, estado, "<!DOCTYPE html><html><body>Not Found</body></html>".encodeToByteArray(), "text/html; charset=UTF-8")

        init {
            server.createContext("/") { x -> atender(x) }
            server.start()
        }

        private fun atender(x: HttpExchange) {
            val ruta = x.requestURI.path.removePrefix("/api/salud360/")
            val cuerpo = x.requestBody.readBytes()
            pedidos += Pedido(x.requestMethod, ruta, x.requestURI.rawQuery.orEmpty(), x.requestHeaders.toMap(), cuerpo)
            val r = respuestas["${x.requestMethod} $ruta"]
                ?: Respuesta(404, "<html>Not Found</html>".encodeToByteArray(), "text/html")
            x.responseHeaders.add("Content-Type", r.tipo)
            x.sendResponseHeaders(r.estado, if (r.cuerpo.isEmpty()) -1 else r.cuerpo.size.toLong())
            if (r.cuerpo.isNotEmpty()) x.responseBody.use { it.write(r.cuerpo) } else x.close()
        }

        override fun close() = server.stop(0)
    }

    /** Un puerto que nadie escucha: la falla de red. */
    private fun urlSinServidor(): String = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(32) { it.toByte() }

    /** Todos los valores de byte, para comprobar que el multipart no altera nada (ni CR/LF ni bytes altos). */
    private val todosLosBytes = png + ByteArray(256) { it.toByte() } + "\r\n--\r\n".encodeToByteArray()

    private fun cliente(url: String) = TurnosOnlineClient(url).apply { token = TOKEN }

    private fun ByteArray.contiene(parte: ByteArray): Boolean =
        (0..size - parte.size).any { i -> parte.indices.all { this[i + it] == parte[it] } }

    // ---------- Bytes con sesión ----------

    @Test
    fun bytes_con_sesion_200() = runBlocking {
        TurnosFalso().use { t ->
            t.responder("GET", "consultorios/16/icono", 200, png, "image/png")

            val r = assertIs<RespuestaDeBytes.Bytes>(cliente(t.url).tobbBytes("consultorios/16/icono", mapOf("v" to "c16_1_abc.png")))

            assertContentEquals(png, r.bytes)
            assertEquals("image/png", r.tipo)
            val p = t.pedidos.single()
            assertEquals("GET", p.metodo)
            assertEquals("v=c16_1_abc.png", p.consulta)
            assertEquals("Bearer $TOKEN", p.encabezado("Authorization"))
            assertEquals(TOKEN, p.encabezado("X-Salud360-Token"))
        }
    }

    @Test
    fun bytes_404_con_codigo_y_404_sin_codigo_se_distinguen() = runBlocking {
        TurnosFalso().use { t ->
            t.json("GET", "consultorios/16/icono", 404, """{"ok":false,"mensaje":"El consultorio no tiene ícono.","codigo":"sin_icono"}""")
            t.json("GET", "consultorios/17/icono", 404, """{"ok":false,"mensaje":"No está el archivo.","codigo":"icono_no_encontrado"}""")
            t.html("GET", "consultorios/18/icono", 404)
            val c = cliente(t.url)

            assertEquals(RespuestaDeBytes.Fallo(404, "sin_icono", "El consultorio no tiene ícono."), c.tobbBytes("consultorios/16/icono"))
            assertEquals("icono_no_encontrado", assertIs<RespuestaDeBytes.Fallo>(c.tobbBytes("consultorios/17/icono")).codigo)
            val viejo = assertIs<RespuestaDeBytes.Fallo>(c.tobbBytes("consultorios/18/icono"))
            assertEquals(404, viejo.status)
            assertNull(viejo.codigo, "turnos viejo: la ruta no existe")
        }
    }

    @Test
    fun bytes_sin_red() = runBlocking {
        val r = assertIs<RespuestaDeBytes.Fallo>(cliente(urlSinServidor()).tobbBytes("consultorios/16/icono"))
        assertEquals(0, r.status)
        assertEquals("red", r.codigo)
    }

    // ---------- Subida multipart ----------

    @Test
    fun el_multipart_llega_con_el_campo_icono_y_los_bytes_intactos() = runBlocking {
        TurnosFalso().use { t ->
            t.json("POST", "consultorios/16/icono", 200, """{"ok":true,"consultorio":{"id":16,"nombre":"Inventado","foto":"c16_2_x.png","config":null}}""")

            val obj = cliente(t.url).tobbMultipart("consultorios/16/icono", "icono", "logo \"raro\".png", todosLosBytes)

            assertEquals("c16_2_x.png", obj["consultorio"]!!.jsonObject["foto"]!!.jsonPrimitive.content)
            val p = t.pedidos.single()
            assertEquals("POST", p.metodo)
            assertEquals("Bearer $TOKEN", p.encabezado("Authorization"))
            assertEquals(TOKEN, p.encabezado("X-Salud360-Token"))
            assertTrue(p.encabezado("Content-Type")!!.startsWith("multipart/form-data"), p.encabezado("Content-Type"))
            val texto = p.cuerpo.decodeToString()
            assertTrue("name=\"icono\"" in texto || "name=icono" in texto, "campo icono")
            assertTrue("filename=" in texto, "con nombre de archivo")
            assertTrue(p.cuerpo.contiene(todosLosBytes), "los bytes viajan intactos")
            assertEquals(1, Regex("name=\"?icono\"?").findAll(texto).count(), "una sola parte")
        }
    }

    @Test
    fun el_multipart_informa_el_rechazo_el_413_y_la_falla_de_red() = runBlocking {
        TurnosFalso().use { t ->
            t.json("POST", "consultorios/16/icono", 422, """{"ok":false,"mensaje":"Solo PNG o JPEG.","codigo":"imagen_tipo"}""")
            t.responder("POST", "consultorios/17/icono", 413, "<html>413 Request Entity Too Large</html>".encodeToByteArray(), "text/html")
            t.html("POST", "consultorios/18/icono", 404)
            val c = cliente(t.url)

            val tipo = assertFailsWith<TobbException> { c.tobbMultipart("consultorios/16/icono", "icono", "a.gif", png) }
            assertEquals(422, tipo.status)
            assertEquals("imagen_tipo", tipo.codigo)
            val grande = assertFailsWith<TobbException> { c.tobbMultipart("consultorios/17/icono", "icono", "a.png", png) }
            assertEquals(413, grande.status)
            val viejo = assertFailsWith<TobbException> { c.tobbMultipart("consultorios/18/icono", "icono", "a.png", png) }
            assertEquals(404, viejo.status)
            assertNull(viejo.codigo)
        }
        val red = assertFailsWith<TobbException> { cliente(urlSinServidor()).tobbMultipart("consultorios/16/icono", "icono", "a.png", png) }
        assertEquals(0, red.status)
        assertEquals("red", red.codigo)
    }

    // ---------- Pedidos públicos del login ----------

    @Test
    fun los_pedidos_publicos_no_llevan_credenciales_aunque_haya_sesion() = runBlocking {
        TurnosFalso().use { t ->
            t.json("GET", "publico/consultorios/16", 200, """{"ok":true,"consultorio":{"id":16,"nombre":"Inventado","estilo":null,"icono_version":"c16_2_x.png"}}""")
            t.responder("GET", "publico/consultorios/16/icono", 200, png, "image/png")
            val c = cliente(t.url)

            val obj = c.publicoGet("publico/consultorios/16")
            val icono = assertIs<RespuestaDeBytes.Bytes>(c.publicoBytes("publico/consultorios/16/icono", mapOf("v" to "c16_2_x.png")))

            assertEquals("Inventado", obj["consultorio"]!!.jsonObject["nombre"]!!.jsonPrimitive.content)
            assertContentEquals(png, icono.bytes)
            assertEquals(2, t.pedidos.size)
            for (p in t.pedidos) {
                assertNull(p.encabezado("Authorization"), "${p.ruta} sin Authorization")
                assertNull(p.encabezado("X-Salud360-Token"), "${p.ruta} sin X-Salud360-Token")
                assertNull(p.encabezado("Cookie"), "${p.ruta} sin cookies")
            }
            assertEquals("v=c16_2_x.png", t.pedidos[1].consulta)
            assertEquals(TOKEN, c.token, "la sesión no se toca")
        }
    }

    @Test
    fun consulta_publica_no_disponible_ruta_inexistente_y_limite() = runBlocking {
        TurnosFalso().use { t ->
            val noDisponible = """{"ok":false,"codigo":"consultorio_no_disponible","mensaje":"El consultorio no está disponible."}"""
            t.json("GET", "publico/consultorios/9", 404, noDisponible)
            t.json("GET", "publico/consultorios/9/icono", 404, noDisponible)
            t.html("GET", "publico/consultorios/8", 404)
            t.json("GET", "publico/consultorios/7", 429, """{"ok":false,"mensaje":"Hiciste demasiados intentos seguidos.","codigo":"limite"}""")
            t.json("GET", "publico/consultorios/6/icono", 404, """{"ok":false,"mensaje":"Sin ícono.","codigo":"sin_icono"}""")
            val c = cliente(t.url)

            val nd = assertFailsWith<TobbException> { c.publicoGet("publico/consultorios/9") }
            assertEquals(404 to "consultorio_no_disponible", nd.status to nd.codigo)
            val viejo = assertFailsWith<TobbException> { c.publicoGet("publico/consultorios/8") }
            assertEquals(404 to null, viejo.status to viejo.codigo)
            val limite = assertFailsWith<TobbException> { c.publicoGet("publico/consultorios/7") }
            assertEquals(429 to "limite", limite.status to limite.codigo)

            assertEquals(RespuestaDeBytes.Fallo(404, "consultorio_no_disponible", "El consultorio no está disponible."), c.publicoBytes("publico/consultorios/9/icono"))
            assertEquals("sin_icono", assertIs<RespuestaDeBytes.Fallo>(c.publicoBytes("publico/consultorios/6/icono")).codigo)
            assertNull(assertIs<RespuestaDeBytes.Fallo>(c.publicoBytes("publico/consultorios/8/icono")).codigo)
        }
    }

    @Test
    fun pedidos_publicos_sin_red() = runBlocking {
        val c = cliente(urlSinServidor())
        val e = assertFailsWith<TobbException> { c.publicoGet("publico/consultorios/16") }
        assertEquals(0 to "red", e.status to e.codigo)
        assertEquals(0 to "red", assertIs<RespuestaDeBytes.Fallo>(c.publicoBytes("publico/consultorios/16/icono")).let { it.status to it.codigo })
    }

    // ---------- `foto` en los DTO ----------

    @Test
    fun foto_en_los_dto_de_consultorio() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        assertEquals("c5_1_a.png", json.decodeFromString(TobbConsultorio.serializer(), """{"id":5,"nombre":"X","foto":"c5_1_a.png","config":null}""").foto)
        assertNull(json.decodeFromString(TobbConsultorio.serializer(), """{"id":5,"nombre":"X"}""").foto, "turnos viejo")
        val admin = """{"id":3,"nombre":"X","direccion":"D","telefono":"1","activo":1,"foto":"consultorio_sin_foto.png","config":{"color_primario":"#000000"}}"""
        assertEquals("consultorio_sin_foto.png", json.decodeFromString(TobbConsultorioDelAdmin.serializer(), admin).foto)
        assertNull(json.decodeFromString(TobbConsultorioDelAdmin.serializer(), """{"id":3,"nombre":"X","direccion":"D","telefono":"1","activo":1}""").foto)
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
