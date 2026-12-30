package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.BLANCO
import com.salud360.core.data.consultorio.ColoresDelTema
import com.salud360.core.data.consultorio.NEGRO
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.network.TurnosOnlineClient
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T12; RF-36 a RF-45, RF-52): el login web con los colores del consultorio recordado. Turnos falso en `127.0.0.1`
 * (nunca el cliente por omisión, que apunta a producción), almacén en memoria y carpeta temporal. Datos inventados.
 */
class LoginTematizadoTest {

    private class Pedido(val ruta: String, val consulta: String, val autorizacion: String?, val token: String?)

    private class Respuesta(val estado: Int, val cuerpo: ByteArray, val tipo: String)

    private class TurnosFalso : AutoCloseable {
        private val respuestas = java.util.concurrent.ConcurrentHashMap<String, Respuesta>()
        val pedidos = CopyOnWriteArrayList<Pedido>()
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        fun json(ruta: String, estado: Int, texto: String) { respuestas[ruta] = Respuesta(estado, texto.encodeToByteArray(), "application/json") }
        fun bytes(ruta: String, cuerpo: ByteArray, tipo: String) { respuestas[ruta] = Respuesta(200, cuerpo, tipo) }
        fun pedidosA(ruta: String) = pedidos.filter { it.ruta == ruta }

        init {
            server.createContext("/") { x -> atender(x) }
            server.start()
        }

        private fun atender(x: HttpExchange) {
            val ruta = x.requestURI.path.removePrefix("/api/salud360/")
            pedidos += Pedido(ruta, x.requestURI.rawQuery.orEmpty(), x.requestHeaders.getFirst("Authorization"), x.requestHeaders.getFirst("X-Salud360-Token"))
            val r = respuestas[ruta] ?: Respuesta(404, "<html>Not Found</html>".encodeToByteArray(), "text/html")
            x.responseHeaders.add("Content-Type", r.tipo)
            x.sendResponseHeaders(r.estado, r.cuerpo.size.toLong())
            x.responseBody.use { it.write(r.cuerpo) }
        }

        override fun close() = server.stop(0)
    }

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private fun carpeta() = kotlin.io.path.createTempDirectory("salud360-010-login").toFile().also { it.deleteOnExit() }

    private fun login(url: String, almacen: Almacen, archivos: ArchivoStore = ArchivoStore(carpeta().absolutePath), origen: String = url) =
        LoginTematizado(TurnosOnlineClient(url).apply { token = "tok-de-una-sesion" }, archivos, almacen, origen)

    private fun urlSinServidor(): String = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private fun consulta(version: String? = "c18_1.png", estilo: String = """{"color_primario":"#1a5276","color_secundario":"#85c1e9","titulo_color":"#ffffff"}""") =
        """{"ok":true,"consultorio":{"id":18,"nombre":"Consultorio Inventado","estilo":$estilo,"icono_version":${version?.let { "\"$it\"" } ?: "null"}}}"""

    private val noDisponible = """{"ok":false,"codigo":"consultorio_no_disponible","mensaje":"El consultorio no está disponible."}"""

    private suspend fun recordado18(t: TurnosFalso, almacen: Almacen = Almacen()): Pair<LoginTematizado, Almacen> {
        val l = login(t.url, almacen)
        l.alAbrir("?consultorio=18")
        return l to almacen
    }

    // ---------- El parámetro del link (RF-36, RF-38, RF-39) ----------

    @Test
    fun el_link_recuerda_borra_o_se_ignora() = runBlocking {
        val almacen = Almacen()
        val l = login(urlSinServidor(), almacen)
        l.alAbrir("?consultorio=18")
        assertEquals("18", l.recordado())
        l.alAbrir("?consultorio=007")
        assertEquals("18", l.recordado(), "un valor raro se ignora y conserva lo recordado")
        l.alAbrir("?consultorio=3&consultorio=4")
        assertEquals("18", l.recordado())
        l.alAbrir("")
        assertEquals("18", l.recordado(), "sin parámetro no cambia nada")
        l.alAbrir("?consultorio=20")
        assertEquals("20", l.recordado(), "otro link reemplaza al recordado")
        l.alAbrir("?consultorio=0")
        assertNull(l.recordado(), "`0` borra")
        l.alAbrir("?consultorio=5")
        l.alAbrir("?consultorio=")
        assertNull(l.recordado(), "vacío borra")
        assertNull(l.tema.value)
    }

    // ---------- La consulta pública (RF-40 a RF-43b) ----------

    @Test
    fun ok_arma_el_tema_lo_guarda_y_no_manda_credenciales() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta())
            t.bytes("publico/consultorios/18/icono", png, "image/png")
            val (l, almacen) = recordado18(t)

            l.cargar()

            val tema = l.tema.value!!
            assertEquals("Consultorio Inventado", tema.nombre)
            assertEquals(ColoresDelTema(primario = "#1a5276", sobrePrimario = BLANCO, secundario = "#85c1e9", sobreSecundario = NEGRO), tema.colores)
            assertEquals("#ffffff", tema.colorTitulo)
            assertContentEquals(png, l.bytesDelIcono(tema.icono!!))
            assertEquals("v=c18_1.png", t.pedidosA("publico/consultorios/18/icono").single().consulta)
            assertTrue(t.pedidos.all { it.autorizacion == null && it.token == null }, "RF-40: sin credenciales aunque haya token")

            // Otra pestaña sin red ve lo mismo con lo guardado en el navegador (RF-42).
            val otra = login(urlSinServidor(), almacen)
            otra.cargar()
            assertEquals(tema.copy(icono = otra.tema.value?.icono), otra.tema.value)
            assertTrue(almacen.valores.keys.any { it.startsWith("login010.") })
        }
    }

    @Test
    fun el_titulo_que_no_se_lee_sobre_el_primario_va_en_blanco_o_negro() = runBlocking {
        // Cambio del 2026-12-30 (decisión del usuario tras probar contra producción): el consultorio 10, título = primario.
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta(version = null, estilo = """{"color_primario":"#635252","color_secundario":"#fad6e1","titulo_color":"#635252"}"""))
            val (l, _) = recordado18(t)
            l.cargar()
            assertEquals(BLANCO, l.tema.value!!.colorTitulo)
        }
    }

    @Test
    fun la_misma_version_del_icono_no_se_vuelve_a_pedir() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta())
            t.bytes("publico/consultorios/18/icono", png, "image/png")
            val (l, _) = recordado18(t)
            l.cargar()
            l.cargar()
            assertEquals(2, t.pedidosA("publico/consultorios/18").size)
            assertEquals(1, t.pedidosA("publico/consultorios/18/icono").size)

            t.json("publico/consultorios/18", 200, consulta(version = null))
            l.cargar()
            assertNull(l.tema.value!!.icono, "sin ícono: el logo")
        }
    }

    @Test
    fun no_disponible_borra_lo_recordado_y_lo_guardado() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta())
            t.bytes("publico/consultorios/18/icono", png, "image/png")
            val (l, almacen) = recordado18(t)
            l.cargar()
            val ruta = l.tema.value!!.icono!!

            t.json("publico/consultorios/18", 404, noDisponible)
            l.cargar()

            assertNull(l.tema.value)
            assertNull(l.recordado())
            assertFalse(File(ruta).exists(), "también el ícono guardado")
            assertTrue(almacen.valores.keys.none { it == "login010.recordado" || it == "login010.datos" })
        }
    }

    @Test
    fun red_429_y_turnos_viejo_usan_lo_guardado_sin_borrar() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta())
            t.bytes("publico/consultorios/18/icono", png, "image/png")
            val (l, almacen) = recordado18(t)
            l.cargar()
            val guardado = l.tema.value!!

            t.json("publico/consultorios/18", 429, """{"ok":false,"mensaje":"Hiciste demasiados intentos seguidos.","codigo":"limite"}""")
            l.cargar()
            assertEquals(guardado, l.tema.value, "429: lo guardado")

            t.json("publico/consultorios/18", 404, "<html>Not Found</html>")
            l.cargar()
            assertEquals(guardado, l.tema.value, "RF-43: un 404 sin codigo no borra")
            assertEquals("18", l.recordado())

            val sinRed = login(urlSinServidor(), almacen)
            sinRed.cargar()
            assertEquals("Consultorio Inventado", sinRed.tema.value?.nombre, "RF-42: sin red, lo guardado")
            assertEquals("18", sinRed.recordado())
        }
    }

    @Test
    fun sin_nada_guardado_y_sin_red_el_login_de_siempre() = runBlocking {
        val l = login(urlSinServidor(), Almacen())
        l.alAbrir("?consultorio=18")
        l.cargar()
        assertNull(l.tema.value)
        assertEquals("18", l.recordado(), "se conserva para la próxima")
    }

    @Test
    fun un_icono_que_no_se_dibuja_o_no_baja_da_el_logo_con_los_colores() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta(version = "c18_2.gif"))
            t.bytes("publico/consultorios/18/icono", gif, "image/gif")
            val (l, _) = recordado18(t)
            l.cargar()
            assertNull(l.tema.value!!.icono, "RF-43b: GIF → el logo")
            assertEquals("#1a5276", l.tema.value!!.colores.primario)
            l.cargar()
            assertEquals(1, t.pedidosA("publico/consultorios/18/icono").size, "no se vuelve a pedir hasta otra versión")

            t.json("publico/consultorios/18", 200, consulta(version = "c18_3.png"))
            t.json("publico/consultorios/18/icono", 404, """{"ok":false,"mensaje":"No está.","codigo":"icono_no_encontrado"}""")
            l.cargar()
            assertNull(l.tema.value!!.icono, "RF-43b: no se pudo descargar → el logo")
            assertEquals("Consultorio Inventado", l.tema.value!!.nombre)
        }
    }

    @Test
    fun sin_estilo_propio_el_nombre_y_el_icono_con_los_colores_de_la_app() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta(version = null, estilo = "null"))
            val (l, _) = recordado18(t)
            l.cargar()
            assertEquals(ColoresDelTema.DE_LA_APP, l.tema.value!!.colores)
            assertEquals("Consultorio Inventado", l.tema.value!!.nombre)
            assertNull(l.tema.value!!.colorTitulo)
        }
    }

    @Test
    fun sin_consultorio_recordado_no_se_pide_nada() = runBlocking {
        TurnosFalso().use { t ->
            val l = login(t.url, Almacen())
            l.cargar()
            assertNull(l.tema.value)
            assertEquals(0, t.pedidos.size)
        }
    }

    // ---------- Cambio de turnos (RF-52) ----------

    @Test
    fun con_otro_turnos_se_borra_lo_recordado() = runBlocking {
        TurnosFalso().use { t ->
            t.json("publico/consultorios/18", 200, consulta())
            t.bytes("publico/consultorios/18/icono", png, "image/png")
            val almacen = Almacen()
            val archivos = ArchivoStore(carpeta().absolutePath)
            val l = login(t.url, almacen, archivos)
            l.alAbrir("?consultorio=18")
            l.cargar()
            val ruta = l.tema.value!!.icono!!

            val otro = login(t.url, almacen, archivos, origen = "https://otro-turnos.test")
            otro.alAbrir("")
            assertNull(otro.recordado())
            assertNull(otro.tema.value)
            assertFalse(File(ruta).exists())
            otro.alAbrir("?consultorio=18")
            assertEquals("18", otro.recordado(), "después se puede volver a recordar")
        }
    }
}
