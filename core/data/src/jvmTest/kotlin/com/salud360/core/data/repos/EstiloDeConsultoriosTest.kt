package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.EstiloInformado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.cuerpoParaGuardar
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.PerfilMedico
import com.salud360.core.model.auth.PerfilSecretaria
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.turnos.Consultorio
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T7; RF-4, RF-4b, RF-4c, RF-11 a RF-13, RF-18 a RF-21, RF-30, RF-31, RF-46 a RF-53): `EstiloDeConsultorios` contra
 * un turnos falso en `127.0.0.1` (nunca el cliente por omisión, que apunta a producción), con base y carpeta de archivos
 * temporales. Datos inventados.
 */
class EstiloDeConsultoriosTest {

    // ---------- Turnos falso: JSON y bytes ----------

    private class Pedido(val metodo: String, val ruta: String, val consulta: String, val cuerpo: ByteArray, val tipo: String?)

    private class Respuesta(val estado: Int, val cuerpo: ByteArray, val tipo: String)

    private class TurnosFalso : AutoCloseable {
        private val respuestas = java.util.concurrent.ConcurrentHashMap<String, Respuesta>()
        val pedidos = CopyOnWriteArrayList<Pedido>()

        /** Se corre antes de contestar (para demorar una respuesta). */
        @Volatile
        var antesDeResponder: ((Pedido) -> Unit)? = null
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        fun json(metodo: String, ruta: String, estado: Int, texto: String) {
            respuestas["$metodo $ruta"] = Respuesta(estado, texto.encodeToByteArray(), "application/json")
        }

        fun bytes(metodo: String, ruta: String, estado: Int, cuerpo: ByteArray, tipo: String) {
            respuestas["$metodo $ruta"] = Respuesta(estado, cuerpo, tipo)
        }

        fun pedidosA(metodo: String, ruta: String) = pedidos.filter { it.metodo == metodo && it.ruta == ruta }

        init {
            server.executor = java.util.concurrent.Executors.newCachedThreadPool()
            server.createContext("/") { x -> atender(x) }
            server.start()
        }

        private fun atender(x: HttpExchange) {
            val ruta = x.requestURI.path.removePrefix("/api/salud360/")
            val p = Pedido(x.requestMethod, ruta, x.requestURI.rawQuery.orEmpty(), x.requestBody.readBytes(), x.requestHeaders.getFirst("Content-Type"))
            pedidos += p
            antesDeResponder?.invoke(p)
            val r = respuestas["${x.requestMethod} $ruta"] ?: Respuesta(404, "<html>Not Found</html>".encodeToByteArray(), "text/html")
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

    private class Escena(val db: Salud360Db, val estilos: EstiloDeConsultorios, val archivos: ArchivoStore, val almacen: Almacen, val carpeta: File)

    private suspend fun escena(url: String, almacen: Almacen = Almacen(), origen: String = url): Escena {
        val archivo = File.createTempFile("salud360-010-estilos", ".db").also { it.delete(); it.deleteOnExit() }
        val carpeta = kotlin.io.path.createTempDirectory("salud360-010-iconos").toFile().also { it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val archivos = ArchivoStore(carpeta.absolutePath)
        val cliente = TurnosOnlineClient(url).apply { token = TOKEN }
        return Escena(db, EstiloDeConsultorios(db, cliente, archivos, almacen, origen), archivos, almacen, carpeta)
    }

    private fun urlSinServidor(): String = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }

    // ---------- Datos ----------

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val otroPng = png + ByteArray(8) { 7 }
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private val estiloCompletoJson = """{"color_primario":"#111111","color_secundario":"#222222","color_terciario":"#333333","titulo_color":"#444444","subtitulo_color":"#555555","titulo_tipo_letra":"Georgia, serif"}"""

    private fun fila(n: Long, foto: String? = "consultorio_sin_foto.png", config: String? = "null", activo: Int = 1): String {
        val partes = mutableListOf(""""id":$n""", """"nombre":"Consultorio Inventado $n"""", """"direccion":"Calle Inventada $n"""", """"telefono":"1"""", """"activo":$activo""")
        if (foto != null) partes += """"foto":"$foto""""
        if (config != null) partes += """"config":$config"""
        return partes.joinToString(",", "{", "}")
    }

    private fun obj(texto: String) = Json.parseToJsonElement(texto).jsonObject

    private suspend fun Salud360Db.sembrar(n: Long, c: Consultorio.() -> Consultorio = { this }) =
        turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(n), "Consultorio Inventado $n").c().toRow(1, dirty = false))

    private suspend fun Salud360Db.consultorio(n: Long): Consultorio = turnosQueries.consultorioPorId(TobbIds.consultorio(n)).uno { it.toModel() }!!

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })

    private fun Consultorio.estilo() = listOf(colorPrimario, colorSecundario, colorTerciario, colorTitulo, colorSubtitulo, tipoLetra, estiloEstado)
    private fun Consultorio.icono() = listOf(iconoVersion, iconoEstado, iconoRuta)

    /** Un consultorio con estilo propio y un ícono guardado de verdad en la carpeta. */
    private suspend fun Escena.conIconoGuardado(n: Long, version: String = "c${n}_1_viejo.png"): String {
        val ruta = archivos.guardar("prueba-$n", "icono.png", png)
        db.sembrar(n) {
            copy(
                colorPrimario = "#aaaaaa", colorSecundario = "#bbbbbb", colorTerciario = "#cccccc", colorTitulo = "#dddddd",
                colorSubtitulo = "#eeeeee", tipoLetra = "Arial, sans-serif", estiloEstado = Consultorio.ESTILO_PROPIO,
                iconoVersion = version, iconoEstado = Consultorio.ICONO_GUARDADO, iconoRuta = ruta,
            )
        }
        return ruta
    }

    // ---------- Aplicar el catálogo (D8, RF-50, RF-53) ----------

    @Test
    fun config_ausente_conserva_y_null_es_sin_estilo_propio() = runBlocking {
        val e = escena(urlSinServidor())
        e.conIconoGuardado(5)
        val antes = e.db.consultorio(5)

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = null, config = null)))
        assertEquals(antes, e.db.consultorio(5), "turnos viejo: sin `config` ni `foto` no cambia nada")

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = null, config = "null")))
        val sinEstilo = e.db.consultorio(5)
        assertEquals(listOf(null, null, null, null, null, null, Consultorio.ESTILO_SIN_ESTILO_PROPIO), sinEstilo.estilo())
        assertEquals(antes.icono(), sinEstilo.icono(), "el estilo no toca el ícono")
        assertEquals(EstiloInformado.SinEstiloPropio, sinEstilo.estiloGuardado())

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = null, config = """{"color_primario":"1A1A1A","titulo_tipo_letra":"Comic"}""")))
        val aMedias = e.db.consultorio(5)
        assertEquals(listOf("#1a1a1a", null, null, null, null, null, Consultorio.ESTILO_PROPIO), aMedias.estilo())
        val guardado = assertIs<EstiloInformado.ConEstilo>(aMedias.estiloGuardado())
        assertEquals(CampoDelEstilo.entries - CampoDelEstilo.COLOR_PRIMARIO, guardado.camposInvalidos)

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = null, config = estiloCompletoJson)))
        assertEquals(listOf("#111111", "#222222", "#333333", "#444444", "#555555", "Georgia, serif", Consultorio.ESTILO_PROPIO), e.db.consultorio(5).estilo())
        assertEquals(TipoDeLetra.GEORGIA, assertIs<EstiloInformado.ConEstilo>(e.db.consultorio(5).estiloGuardado()).valores.tipoDeLetra)
        e.db.nadaDirty()
    }

    @Test
    fun version_nueva_deja_el_icono_pendiente_con_la_copia_y_sin_icono_la_borra() = runBlocking {
        val e = escena(urlSinServidor())
        val ruta = e.conIconoGuardado(5)

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_1_viejo.png", config = null)))
        assertEquals(listOf("c5_1_viejo.png", Consultorio.ICONO_GUARDADO, ruta), e.db.consultorio(5).icono(), "misma versión: nada")

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_2_nuevo.png", config = null)))
        assertEquals(listOf("c5_2_nuevo.png", Consultorio.ICONO_DESCONOCIDO, ruta), e.db.consultorio(5).icono(), "pendiente, con la copia anterior")
        assertTrue(File(ruta).exists())
        assertEquals(Consultorio.ESTILO_PROPIO, e.db.consultorio(5).estiloEstado, "el ícono no toca el estilo")

        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "consultorio_sin_foto.png", config = null)))
        assertEquals(listOf(null, Consultorio.ICONO_SIN_ICONO, null), e.db.consultorio(5).icono())
        assertFalse(File(ruta).exists(), "RF-53: sin ícono borra la copia")
        e.db.nadaDirty()
    }

    @Test
    fun un_consultorio_que_no_esta_en_el_dispositivo_no_se_crea() = runBlocking {
        val e = escena(urlSinServidor())
        e.estilos.aplicarDelCatalogo(obj(fila(9, foto = "c9_1.png", config = estiloCompletoJson)))
        assertNull(e.db.turnosQueries.consultorioPorId(TobbIds.consultorio(9)).uno { it.toModel() })
    }

    // ---------- Traer el ícono (RF-4, RF-4b, RF-4c, RF-31, RF-49) ----------

    @Test
    fun version_nueva_reemplaza_la_copia_y_borra_la_anterior_y_la_misma_no_se_vuelve_a_pedir() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val vieja = e.conIconoGuardado(5)
            t.bytes("GET", "consultorios/5/icono", 200, otroPng, "image/png")
            e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_2_nuevo.png", config = null)))

            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))

            val c = e.db.consultorio(5)
            assertEquals(listOf("c5_2_nuevo.png", Consultorio.ICONO_GUARDADO), c.icono().take(2))
            assertContentEquals(otroPng, e.archivos.leer(c.iconoRuta!!))
            assertFalse(File(vieja).exists(), "la anterior se borra")
            assertEquals("v=c5_2_nuevo.png", t.pedidosA("GET", "consultorios/5/icono").single().consulta)
            assertEquals(otroPng.contentHashCode(), e.estilos.bytesDelIcono(c)?.contentHashCode())

            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
            assertEquals(1, t.pedidosA("GET", "consultorios/5/icono").size, "misma versión: no se vuelve a pedir")

            File(c.iconoRuta!!).delete()
            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
            assertEquals(2, t.pedidosA("GET", "consultorios/5/icono").size, "RF-4c: si no lo tiene guardado, se pide")
            e.db.nadaDirty()
        }
    }

    @Test
    fun un_gif_queda_no_dibujable_y_no_se_vuelve_a_pedir_hasta_otra_version() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val vieja = e.conIconoGuardado(5)
            t.bytes("GET", "consultorios/5/icono", 200, gif, "image/gif")
            e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_2.gif", config = null)))

            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
            assertEquals(listOf("c5_2.gif", Consultorio.ICONO_NO_DIBUJABLE, null), e.db.consultorio(5).icono())
            assertFalse(File(vieja).exists(), "llegó una versión nueva: la anterior se borra")
            assertNull(e.estilos.bytesDelIcono(e.db.consultorio(5)), "el tema usa el logo")

            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
            assertEquals(1, t.pedidosA("GET", "consultorios/5/icono").size)

            t.bytes("GET", "consultorios/5/icono", 200, png, "image/png")
            e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_3.png", config = null)))
            e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
            assertEquals(Consultorio.ICONO_GUARDADO, e.db.consultorio(5).iconoEstado)
            assertEquals(2, t.pedidosA("GET", "consultorios/5/icono").size)
        }
    }

    @Test
    fun la_tabla_de_respuestas_del_icono_con_sesion() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val rutas = (1L..5L).associateWith { e.conIconoGuardado(it) }
            t.json("GET", "consultorios/1/icono", 404, """{"ok":false,"mensaje":"Sin ícono.","codigo":"sin_icono"}""")
            t.json("GET", "consultorios/2/icono", 404, """{"ok":false,"mensaje":"No está.","codigo":"icono_no_encontrado"}""")
            // 3: turnos viejo (ruta inexistente: 404 sin `codigo`, lo que contesta el falso por omisión).
            t.json("GET", "consultorios/4/icono", 404, """{"ok":false,"mensaje":"No existe.","codigo":"consultorio_no_encontrado"}""")
            t.json("GET", "consultorios/5/icono", 500, """{"ok":false,"mensaje":"Error."}""")
            val ids = (1L..5L).map { TobbIds.consultorio(it) }
            ids.forEachIndexed { i, _ -> e.estilos.aplicarDelCatalogo(obj(fila(i + 1L, foto = "c${i + 1}_2_nuevo.png", config = null))) }

            e.estilos.refrescarIconosDelPanel(ids)

            assertEquals(listOf(null, Consultorio.ICONO_SIN_ICONO, null), e.db.consultorio(1).icono(), "sin ícono: se borra")
            assertFalse(File(rutas.getValue(1)).exists())
            for (n in 2L..5L) {
                assertEquals(listOf("c${n}_2_nuevo.png", Consultorio.ICONO_NO_DESCARGADO, rutas.getValue(n)), e.db.consultorio(n).icono(), "consultorio $n: conserva la copia")
                assertTrue(File(rutas.getValue(n)).exists())
            }

            e.estilos.refrescarIconosDelPanel(ids)
            assertEquals(1, t.pedidosA("GET", "consultorios/4/icono").size, "el que no existe deja de pedirse")
            assertEquals(2, t.pedidosA("GET", "consultorios/2/icono").size, "el que falló se vuelve a intentar")
            assertEquals(1, t.pedidosA("GET", "consultorios/1/icono").size, "sin ícono no se pide")
            e.db.nadaDirty()
        }
    }

    @Test
    fun sin_red_conserva_la_copia() = runBlocking {
        val e = escena(urlSinServidor())
        val ruta = e.conIconoGuardado(5)
        e.estilos.aplicarDelCatalogo(obj(fila(5, foto = "c5_2.png", config = null)))
        e.estilos.refrescarIconosDelPanel(listOf(TobbIds.consultorio(5)))
        assertEquals(listOf("c5_2.png", Consultorio.ICONO_NO_DESCARGADO, ruta), e.db.consultorio(5).icono())
        assertContentEquals(png, e.estilos.bytesDelIcono(e.db.consultorio(5)), "RF-4: se muestra la copia guardada")
    }

    // ---------- Guardar el estilo (RF-11, RF-12, RF-13, RF-46, RF-48, RF-51) ----------

    @Test
    fun guardar_el_estilo_manda_los_seis_y_cambia_la_copia_con_la_respuesta() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val ruta = e.conIconoGuardado(5)
            val antes = e.db.consultorio(5)
            // Turnos devuelve lo que guardó (normalizado): eso es lo que queda, no lo que se mandó.
            t.json("PUT", "consultorios/5/estilo", 200, """{"ok":true,"consultorio":${fila(5, foto = "otro_nombre.png", config = estiloCompletoJson)}}""")
            val valores = COLORES_INICIALES_DE_LA_APP.copy(primario = "1A1A1A")

            val aviso = e.estilos.guardarEstilo(TobbIds.consultorio(5), valores).await()

            assertEquals(AvisoDeEstilo(TobbIds.consultorio(5), AccionDeEstilo.GUARDAR_ESTILO, ok = true, texto = "Estilo de «Consultorio Inventado 5» guardado en turnos."), aviso)
            assertEquals(cuerpoParaGuardar(valores), obj(t.pedidosA("PUT", "consultorios/5/estilo").single().cuerpo.decodeToString()))
            val c = e.db.consultorio(5)
            assertEquals(listOf("#111111", "#222222", "#333333", "#444444", "#555555", "Georgia, serif", Consultorio.ESTILO_PROPIO), c.estilo())
            assertEquals(listOf("c5_1_viejo.png", Consultorio.ICONO_GUARDADO, ruta), c.icono(), "RF-48: el estilo no toca el ícono aunque la fila traiga otra foto")
            assertEquals(antes.copy(colorPrimario = c.colorPrimario, colorSecundario = c.colorSecundario, colorTerciario = c.colorTerciario, colorTitulo = c.colorTitulo, colorSubtitulo = c.colorSubtitulo, tipoLetra = c.tipoLetra), c)
            e.db.nadaDirty()
        }
    }

    @Test
    fun volver_al_estilo_por_defecto_manda_null() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.conIconoGuardado(5)
            t.json("PUT", "consultorios/5/estilo", 200, """{"ok":true,"consultorio":${fila(5, config = "null")}}""")

            val aviso = e.estilos.guardarEstilo(TobbIds.consultorio(5), null).await()

            assertTrue(aviso.ok)
            assertEquals(AccionDeEstilo.VOLVER_AL_DEFECTO, aviso.accion)
            assertEquals("""{"estilo":null}""", t.pedidosA("PUT", "consultorios/5/estilo").single().cuerpo.decodeToString())
            assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, e.db.consultorio(5).estiloEstado)
            assertEquals(Consultorio.ICONO_GUARDADO, e.db.consultorio(5).iconoEstado)
        }
    }

    @Test
    fun los_rechazos_del_estilo_no_cambian_la_copia_y_dicen_el_motivo() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.conIconoGuardado(5)
            val antes = e.db.consultorio(5)
            val casos = listOf(
                (403 to """{"ok":false,"mensaje":"x","codigo":"sin_permiso"}""") to "Solo el administrador puede cambiar el estilo o el ícono",
                (404 to """{"ok":false,"mensaje":"x","codigo":"consultorio_no_encontrado"}""") to "El consultorio «Consultorio Inventado 5» ya no existe en turnos",
                (409 to """{"ok":false,"mensaje":"x","codigo":"consultorio_inactivo"}""") to "«Consultorio Inventado 5» está inactivo: activalo para cambiar el estilo o el ícono",
                (422 to """{"ok":false,"mensaje":"x","codigo":"datos_invalidos","campo":"titulo_color"}""") to "Turnos no aceptó el valor de color del título",
                (404 to "<html>Not Found</html>") to "Este turnos todavía no permite cambiar el estilo o el ícono desde la app",
                (500 to """{"ok":false,"mensaje":"Se cayó la base."}""") to "Turnos no pudo guardar el cambio: Se cayó la base.",
            )
            for ((respuesta, texto) in casos) {
                t.json("PUT", "consultorios/5/estilo", respuesta.first, respuesta.second)
                val aviso = e.estilos.guardarEstilo(TobbIds.consultorio(5), COLORES_INICIALES_DE_LA_APP).await()
                assertFalse(aviso.ok)
                assertEquals(texto, aviso.texto)
                assertEquals(antes, e.db.consultorio(5), "no da el estilo por guardado: $texto")
            }
            val campo = e.estilos.guardarEstilo(TobbIds.consultorio(5), COLORES_INICIALES_DE_LA_APP).await()
            assertEquals(null, campo.campo, "el 500 no trae campo")
        }
        val sinRed = escena(urlSinServidor())
        sinRed.db.sembrar(5)
        val aviso = sinRed.estilos.guardarEstilo(TobbIds.consultorio(5), COLORES_INICIALES_DE_LA_APP).await()
        assertEquals("Sin conexión con turnos: no se cambió nada", aviso.texto)
    }

    @Test
    fun el_campo_invalido_viaja_en_el_aviso() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5)
            t.json("PUT", "consultorios/5/estilo", 422, """{"ok":false,"mensaje":"x","codigo":"datos_invalidos","campo":"color_terciario"}""")
            assertEquals(CampoDelEstilo.COLOR_TERCIARIO, e.estilos.guardarEstilo(TobbIds.consultorio(5), COLORES_INICIALES_DE_LA_APP).await().campo)
        }
    }

    // ---------- Subir y quitar el ícono (RF-17 a RF-21) ----------

    @Test
    fun subir_el_icono_manda_el_multipart_y_baja_el_procesado() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val vieja = e.conIconoGuardado(5)
            val estiloAntes = e.db.consultorio(5).estilo()
            t.json("POST", "consultorios/5/icono", 200, """{"ok":true,"consultorio":${fila(5, foto = "c5_9_procesado.png", config = "null")}}""")
            t.bytes("GET", "consultorios/5/icono", 200, otroPng, "image/png")

            val aviso = e.estilos.subirIcono(TobbIds.consultorio(5), "logo.png", png).await()

            assertEquals(AvisoDeEstilo(TobbIds.consultorio(5), AccionDeEstilo.SUBIR_ICONO, ok = true, texto = "Ícono de «Consultorio Inventado 5» guardado en turnos."), aviso)
            val subida = t.pedidosA("POST", "consultorios/5/icono").single()
            assertTrue(subida.tipo!!.startsWith("multipart/form-data"))
            assertTrue("name=\"icono\"" in subida.cuerpo.decodeToString() || "name=icono" in subida.cuerpo.decodeToString())
            val c = e.db.consultorio(5)
            assertEquals(listOf("c5_9_procesado.png", Consultorio.ICONO_GUARDADO), c.icono().take(2))
            assertContentEquals(otroPng, e.archivos.leer(c.iconoRuta!!), "RF-18: la que procesó turnos, no la elegida")
            assertFalse(File(vieja).exists())
            assertEquals(estiloAntes, c.estilo(), "RF-48: el ícono no toca el estilo aunque la fila traiga `config: null`")
            e.db.nadaDirty()
        }
    }

    @Test
    fun los_rechazos_de_la_subida_no_cambian_nada_y_una_imagen_invalida_no_se_manda() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val ruta = e.conIconoGuardado(5)
            val antes = e.db.consultorio(5)

            t.json("POST", "consultorios/5/icono", 422, """{"ok":false,"mensaje":"x","codigo":"imagen_tipo"}""")
            assertEquals(MotivoDeIcono.TIPO.texto, e.estilos.subirIcono(TobbIds.consultorio(5), "a.png", png).await().texto)
            t.bytes("POST", "consultorios/5/icono", 413, "<html>413</html>".encodeToByteArray(), "text/html")
            val grande = e.estilos.subirIcono(TobbIds.consultorio(5), "a.png", png).await()
            assertEquals(MotivoDeIcono.GRANDE.texto, grande.texto, "el 413 del servidor web es imagen_grande")
            assertEquals(MotivoDeIcono.GRANDE, grande.motivoDeIcono)
            t.json("POST", "consultorios/5/icono", 404, "<html>Not Found</html>")
            assertEquals("Este turnos todavía no permite cambiar el estilo o el ícono desde la app", e.estilos.subirIcono(TobbIds.consultorio(5), "a.png", png).await().texto)
            assertEquals(3, t.pedidosA("POST", "consultorios/5/icono").size)

            val local = e.estilos.subirIcono(TobbIds.consultorio(5), "a.gif", gif).await()
            assertEquals(MotivoDeIcono.TIPO, local.motivoDeIcono)
            assertEquals(3, t.pedidosA("POST", "consultorios/5/icono").size, "RF-17: una imagen inválida no se manda")

            assertEquals(antes, e.db.consultorio(5))
            assertTrue(File(ruta).exists(), "RF-19: el anterior sigue vigente")
        }
    }

    @Test
    fun quitar_el_icono_deja_sin_icono_y_borra_la_copia() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val ruta = e.conIconoGuardado(5)
            val estiloAntes = e.db.consultorio(5).estilo()
            t.json("DELETE", "consultorios/5/icono", 200, """{"ok":true,"consultorio":${fila(5, foto = "consultorio_sin_foto.png", config = "null")}}""")

            val aviso = e.estilos.quitarIcono(TobbIds.consultorio(5)).await()

            assertEquals(AvisoDeEstilo(TobbIds.consultorio(5), AccionDeEstilo.QUITAR_ICONO, ok = true, texto = "Ícono de «Consultorio Inventado 5» quitado en turnos."), aviso)
            assertEquals(listOf(null, Consultorio.ICONO_SIN_ICONO, null), e.db.consultorio(5).icono())
            assertFalse(File(ruta).exists())
            assertEquals(estiloAntes, e.db.consultorio(5).estilo())
            e.db.nadaDirty()
        }
    }

    // ---------- RF-15b: el pedido no depende de quien lo pidió ----------

    @Test
    fun el_pedido_sigue_y_avisa_aunque_se_cancele_el_scope_de_quien_lo_pidio() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5)
            val llego = CountDownLatch(1)
            val seguir = CountDownLatch(1)
            t.antesDeResponder = { p -> if (p.metodo == "PUT") { llego.countDown(); seguir.await(5, TimeUnit.SECONDS) } }
            t.json("PUT", "consultorios/5/estilo", 200, """{"ok":true,"consultorio":${fila(5, config = estiloCompletoJson)}}""")
            val aviso = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(10_000) { e.estilos.avisos.first() } }

            val pantalla = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            pantalla.launch { e.estilos.guardarEstilo(TobbIds.consultorio(5), COLORES_INICIALES_DE_LA_APP).await() }
            assertTrue(llego.await(5, TimeUnit.SECONDS))
            pantalla.cancel()
            seguir.countDown()

            assertTrue(aviso.await().ok)
            assertEquals(Consultorio.ESTILO_PROPIO, e.db.consultorio(5).estiloEstado)
        }
    }

    // ---------- Refresco del tema (RF-30, RF-31) ----------

    private fun sesion(rol: Rol, principal: String? = null, consultorios: List<String> = emptyList()) = Sesion(
        Usuario(TobbIds.usuario(12), "usuario@ejemplo.test", "Ana", "Inventada", rol), "tok",
        medico = if (rol == Rol.MEDICO) PerfilMedico(TobbIds.medico(7), emptyList(), tieneTurnos = true, consultorioId = principal) else null,
        secretaria = if (rol == Rol.SECRETARIA) PerfilSecretaria(TobbIds.secretaria(3), consultorios, emptyList()) else null,
    )

    private val catalogos =
        """{"ok":true,"medicos":[],"especialidades":[],"obras_sociales":[],"consultorios":[${fila(5, foto = "c5_2.png", config = estiloCompletoJson)},${fila(6, foto = "c6_2.png", config = "null")}]}"""

    @Test
    fun el_refresco_del_tema_aplica_el_catalogo_y_baja_solo_el_icono_del_consultorio_del_tema() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5)
            e.db.sembrar(6)
            t.json("GET", "catalogos", 200, catalogos)
            t.bytes("GET", "consultorios/5/icono", 200, png, "image/png")
            t.bytes("GET", "consultorios/6/icono", 200, png, "image/png")

            e.estilos.refrescarParaElTema(sesion(Rol.MEDICO, principal = TobbIds.consultorio(5)))

            assertEquals(Consultorio.ESTILO_PROPIO, e.db.consultorio(5).estiloEstado)
            assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, e.db.consultorio(6).estiloEstado, "se aplican todos los que vienen")
            assertEquals(Consultorio.ICONO_GUARDADO, e.db.consultorio(5).iconoEstado)
            assertEquals(listOf("c6_2.png", Consultorio.ICONO_DESCONOCIDO, null), e.db.consultorio(6).icono(), "el de otro consultorio queda pendiente")
            assertEquals(0, t.pedidosA("GET", "consultorios/6/icono").size)
            assertEquals("Consultorio Inventado 5", e.db.consultorio(5).nombre, "no cambia nombre ni estado (regla de la 007)")

            e.estilos.refrescarParaElTema(sesion(Rol.MEDICO, principal = TobbIds.consultorio(5)))
            assertEquals(1, t.pedidosA("GET", "consultorios/5/icono").size, "misma versión: no se vuelve a bajar")

            e.estilos.refrescarParaElTema(sesion(Rol.SECRETARIA, consultorios = listOf(TobbIds.consultorio(6))))
            assertEquals(1, t.pedidosA("GET", "consultorios/6/icono").size, "secretaria con un solo consultorio")
            e.db.nadaDirty()
        }
    }

    // ---------- RF-61f (cambio del 2026-12-28): el refresco del tema también trae nombre, dirección y teléfono ----------

    @Test
    fun el_refresco_del_tema_actualiza_los_datos_de_los_conocidos_sin_crear_ni_cambiar_el_estado() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5) { copy(nombre = "Nombre viejo", direccion = "Dirección vieja", telefono = "999", activo = false) }
            e.db.sembrar(6) { copy(nombre = "Seis viejo", direccion = "Calle seis", telefono = "66") }
            // El 5 con datos nuevos; el 6 sin nombre ni dirección ni teléfono (no se pisa con vacíos); el 7 no está en el dispositivo.
            t.json(
                "GET", "catalogos", 200,
                """{"ok":true,"medicos":[],"especialidades":[],"obras_sociales":[],"consultorios":[""" +
                    """{"id":5,"nombre":"Consultorio Editado","direccion":"Calle Editada 456","telefono":0,"foto":null,"config":null},""" +
                    """{"id":6,"nombre":"  ","direccion":null,"config":null},""" +
                    """{"id":7,"nombre":"Desconocido","direccion":"Otra","telefono":"7","config":null}]}""",
            )

            e.estilos.refrescarParaElTema(sesion(Rol.MEDICO, principal = TobbIds.consultorio(5)))

            val c5 = e.db.consultorio(5)
            assertEquals(listOf("Consultorio Editado", "Calle Editada 456", "0"), listOf(c5.nombre, c5.direccion, c5.telefono))
            assertFalse(c5.activo, "el estado no cambia (regla de la 007)")
            val c6 = e.db.consultorio(6)
            assertEquals(listOf("Seis viejo", "Calle seis", "66"), listOf(c6.nombre, c6.direccion, c6.telefono), "sin pisar con vacíos")
            assertNull(e.db.turnosQueries.consultorioPorId(TobbIds.consultorio(7)).uno { it.toModel() }, "no crea desconocidos")
            e.db.nadaDirty()

            val tema = TemaDelConsultorio(e.db, Almacen()).temaDe(sesion(Rol.MEDICO, principal = TobbIds.consultorio(5))).first()
            assertEquals("Consultorio Editado", tema?.cabecera?.titulo, "RF-24 con el nombre nuevo")
        }
    }

    @Test
    fun el_administrador_no_trae_los_datos_por_el_refresco_del_tema() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5) { copy(nombre = "Nombre viejo") }
            t.json("GET", "catalogos", 200, catalogos)
            e.estilos.refrescarParaElTema(sesion(Rol.ADMIN))
            assertEquals("Nombre viejo", e.db.consultorio(5).nombre)
            assertEquals(0, t.pedidos.size)
        }
    }

    @Test
    fun el_administrador_no_refresca_y_sin_red_no_pasa_nada() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            e.db.sembrar(5)
            t.json("GET", "catalogos", 200, catalogos)
            e.estilos.refrescarParaElTema(sesion(Rol.ADMIN))
            assertEquals(0, t.pedidos.size)
        }
        val e = escena(urlSinServidor())
        e.conIconoGuardado(5)
        val antes = e.db.consultorio(5)
        e.estilos.refrescarParaElTema(sesion(Rol.MEDICO, principal = TobbIds.consultorio(5)))
        assertEquals(antes, e.db.consultorio(5))
    }

    // ---------- Cambio de entorno (RF-52, RF-53) ----------

    @Test
    fun con_otro_turnos_se_borra_todo() = runBlocking {
        val almacen = Almacen().apply { guardar(EstiloDeConsultorios.CLAVE_ORIGEN, "https://otro-turnos.test/") }
        val e = escena("https://turnos-actual.test", almacen)
        val r5 = e.conIconoGuardado(5)
        val r6 = e.conIconoGuardado(6)

        e.estilos.limpiarSiCambioElTurnos()

        for (n in listOf(5L, 6L)) {
            assertEquals(listOf(null, null, null, null, null, null, Consultorio.ESTILO_SIN_DATO), e.db.consultorio(n).estilo())
            assertEquals(listOf(null, Consultorio.ICONO_DESCONOCIDO, null), e.db.consultorio(n).icono())
        }
        assertFalse(File(r5).exists())
        assertFalse(File(r6).exists())
        assertEquals("https://turnos-actual.test", almacen.leer(EstiloDeConsultorios.CLAVE_ORIGEN))
        assertEquals("Consultorio Inventado 5", e.db.consultorio(5).nombre, "el consultorio sigue; solo se borra lo de esta spec")
        e.db.nadaDirty()
    }

    @Test
    fun con_el_mismo_turnos_no_se_borra_nada_y_sin_origen_se_limpia_y_se_anota() = runBlocking {
        val almacen = Almacen().apply { guardar(EstiloDeConsultorios.CLAVE_ORIGEN, "https://turnos-actual.test/") }
        val e = escena("https://turnos-actual.test", almacen)
        val ruta = e.conIconoGuardado(5)
        val antes = e.db.consultorio(5)
        e.estilos.limpiarSiCambioElTurnos()
        assertEquals(antes, e.db.consultorio(5))
        assertTrue(File(ruta).exists())

        almacen.borrar(EstiloDeConsultorios.CLAVE_ORIGEN)
        e.estilos.limpiarSiCambioElTurnos()
        assertEquals(Consultorio.ICONO_DESCONOCIDO, e.db.consultorio(5).iconoEstado)
        assertFalse(File(ruta).exists())
        assertEquals("https://turnos-actual.test", almacen.leer(EstiloDeConsultorios.CLAVE_ORIGEN))
    }

    // ---------- Ganchos en `AgendaTurnosOnline` ----------

    @Test
    fun los_catalogos_de_agenda_turnos_online_aplican_el_estilo_y_la_version() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val agenda = AgendaTurnosOnline(e.db, TurnosOnlineClient(t.url).apply { token = TOKEN }, null, t.url, estilos = e.estilos)

            t.json("GET", "catalogos", 200, catalogos)
            agenda.sincronizarAdministracion()
            assertEquals(Consultorio.ESTILO_PROPIO, e.db.consultorio(5).estiloEstado, "catálogo común: el desconocido entra y toma el estilo")
            assertEquals("c5_2.png", e.db.consultorio(5).iconoVersion)

            t.json("GET", "consultorios-admin", 200, """{"ok":true,"consultorios":[${fila(5, foto = "c5_3.png", config = "null", activo = 0)}]}""")
            agenda.traerConsultoriosAdmin()
            assertEquals(listOf(Consultorio.ESTILO_SIN_ESTILO_PROPIO, "c5_3.png", false), e.db.consultorio(5).let { listOf(it.estiloEstado, it.iconoVersion, it.activo) })

            t.json("PUT", "consultorios/5/activo", 200, """{"ok":true,"consultorio":${fila(5, foto = "c5_4.png", config = estiloCompletoJson, activo = 1)}}""")
            agenda.cambiarActivoConsultorio(TobbIds.consultorio(5), activo = true)
            assertEquals(listOf(Consultorio.ESTILO_PROPIO, "c5_4.png", true), e.db.consultorio(5).let { listOf(it.estiloEstado, it.iconoVersion, it.activo) })

            t.json("POST", "consultorios", 200, """{"ok":true,"resultado":"creado","consultorio":${fila(8, foto = "c8_1.png", config = estiloCompletoJson)}}""")
            agenda.crearConsultorio("Consultorio Inventado 8", "Calle Inventada 8", "1")
            assertEquals(listOf(Consultorio.ESTILO_PROPIO, "c8_1.png"), e.db.consultorio(8).let { listOf(it.estiloEstado, it.iconoVersion) })

            t.json("GET", "consultorios-admin", 200, """{"ok":true,"consultorios":[${fila(5, foto = null, config = null)}]}""")
            agenda.traerConsultoriosAdmin()
            assertEquals(listOf(Consultorio.ESTILO_PROPIO, "c5_4.png"), e.db.consultorio(5).let { listOf(it.estiloEstado, it.iconoVersion) }, "turnos viejo: conserva")
            assertEquals(0, t.pedidos.count { it.ruta.endsWith("/icono") }, "los catálogos no bajan íconos (eso lo pide el panel o el tema)")
            e.db.nadaDirty()
        }
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
