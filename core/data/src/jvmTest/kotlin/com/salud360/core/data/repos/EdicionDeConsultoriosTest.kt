package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TipoDeLetra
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
import com.salud360.core.model.turnos.Consultorio
import com.sun.net.httpserver.HttpExchange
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010, cambio del 2026-12-28 (T17; RF-57 a RF-60, RF-64, RF-64b, RF-65, RF-66, RF-67): `EdicionDeConsultorios` contra un
 * turnos falso en `127.0.0.1` (nunca el cliente por omisión, que apunta a producción). Guardar los datos y el alta en tres
 * pasos (crear → estilo si se tocó → ícono si se eligió), cada uno con la respuesta del anterior, en un scope propio.
 * Datos inventados.
 */
class EdicionDeConsultoriosTest {

    // ---------- Turnos falso: JSON y bytes, con el orden de llegadas y respuestas ----------

    private class Respuesta(val estado: Int, val cuerpo: ByteArray, val tipo: String)

    private class TurnosFalso : AutoCloseable {
        private val respuestas = java.util.concurrent.ConcurrentHashMap<String, Respuesta>()

        /** «llega METODO ruta» y «responde METODO ruta», en orden. */
        val eventos = CopyOnWriteArrayList<String>()

        @Volatile
        var antesDeResponder: ((String) -> Unit)? = null
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        fun json(metodo: String, ruta: String, estado: Int, texto: String) {
            respuestas["$metodo $ruta"] = Respuesta(estado, texto.encodeToByteArray(), "application/json")
        }

        fun bytes(metodo: String, ruta: String, cuerpo: ByteArray, tipo: String) {
            respuestas["$metodo $ruta"] = Respuesta(200, cuerpo, tipo)
        }

        fun llegadas() = eventos.filter { it.startsWith("llega ") }.map { it.removePrefix("llega ") }

        init {
            server.executor = java.util.concurrent.Executors.newCachedThreadPool()
            server.createContext("/") { x -> atender(x) }
            server.start()
        }

        private fun atender(x: HttpExchange) {
            val clave = "${x.requestMethod} ${x.requestURI.path.removePrefix("/api/salud360/")}"
            x.requestBody.readBytes()
            eventos += "llega $clave"
            antesDeResponder?.invoke(clave)
            val r = respuestas[clave] ?: Respuesta(404, "<html>Not Found</html>".encodeToByteArray(), "text/html")
            x.responseHeaders.add("Content-Type", r.tipo)
            x.sendResponseHeaders(r.estado, r.cuerpo.size.toLong())
            x.responseBody.use { it.write(r.cuerpo) }
            eventos += "responde $clave"
        }

        override fun close() = server.stop(0)
    }

    private class Almacen : AlmacenDeTexto {
        val v = mutableMapOf<String, String>()
        override fun leer(clave: String) = v[clave]
        override fun guardar(clave: String, valor: String) { v[clave] = valor }
        override fun borrar(clave: String) { v.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val estilos: EstiloDeConsultorios, val edicion: EdicionDeConsultorios)

    private suspend fun escena(url: String): Escena {
        val archivo = File.createTempFile("salud360-010-edicion", ".db").also { it.delete(); it.deleteOnExit() }
        val carpeta = kotlin.io.path.createTempDirectory("salud360-010-edicion").toFile().also { it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val cliente = TurnosOnlineClient(url).apply { token = "tok-de-prueba" }
        val estilos = EstiloDeConsultorios(db, cliente, ArchivoStore(carpeta.absolutePath), Almacen(), url)
        val agenda = AgendaTurnosOnline(db, cliente, null, url, estilos)
        return Escena(db, estilos, EdicionDeConsultorios(agenda, estilos, db))
    }

    // ---------- Datos ----------

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)

    private val estiloTocado = COLORES_INICIALES_DE_LA_APP.copy(primario = "#7b1fa2", tipoDeLetra = TipoDeLetra.GEORGIA)

    private fun alta(estilo: com.salud360.core.data.consultorio.ValoresDelEstilo = estiloTocado, imagen: ImagenDelAlta? = ImagenDelAlta("logo.png", png)) =
        AltaCompleta("Consultorio Nuevo Inventado", "Calle Inventada 1", "291 455-0000", estilo, imagen)

    private val estiloJson = """{"color_primario":"#7b1fa2","color_secundario":"#303f9f","color_terciario":"#009688","titulo_color":"#ffffff","subtitulo_color":"#ffffff","titulo_tipo_letra":"Georgia, serif"}"""

    private fun fila(n: Long, nombre: String = "Consultorio Nuevo Inventado", foto: String = "consultorio_sin_foto.png", config: String = "null", direccion: String = "Calle Inventada 1", telefono: String = "2914550000") =
        """{"id":$n,"nombre":"$nombre","direccion":"$direccion","telefono":"$telefono","activo":1,"medicos_activos":0,"secretarias_activas":0,"turnos_por_delante":0,"foto":"$foto","config":$config}"""

    private fun TurnosFalso.altaCompleta(n: Long = 20, resultado: String = "creado", estadoAlta: Int = 201) {
        json("POST", "consultorios", estadoAlta, """{"ok":true,"resultado":"$resultado","consultorio":${fila(n)}}""")
        json("PUT", "consultorios/$n/estilo", 200, """{"ok":true,"consultorio":${fila(n, config = estiloJson)}}""")
        json("POST", "consultorios/$n/icono", 200, """{"ok":true,"consultorio":${fila(n, foto = "c${n}_1_x.png", config = estiloJson)}}""")
        bytes("GET", "consultorios/$n/icono", png, "image/png")
    }

    private suspend fun Salud360Db.c(n: Long): Consultorio? = turnosQueries.consultorioPorId(TobbIds.consultorio(n)).uno { it.toModel() }

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })

    private fun urlSinServidor(): String = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }

    // ---------- Alta en tres pasos (RF-64) ----------

    @Test
    fun los_tres_pasos_en_orden_cada_uno_despues_de_la_respuesta_del_anterior() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            val e = escena(t.url)
            val aviso = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(10_000) { e.estilos.avisos.first() } }

            val r = e.edicion.agregar(alta())!!.await()

            assertEquals(listOf("POST consultorios", "PUT consultorios/20/estilo", "POST consultorios/20/icono", "GET consultorios/20/icono"), t.llegadas())
            for ((antes, despues) in listOf("POST consultorios" to "PUT consultorios/20/estilo", "PUT consultorios/20/estilo" to "POST consultorios/20/icono")) {
                assertTrue(t.eventos.indexOf("responde $antes") < t.eventos.indexOf("llega $despues"), "$despues después de la respuesta de $antes")
            }
            assertTrue(r.ok)
            assertEquals(TobbIds.consultorio(20), r.consultorio?.id)
            assertNull(r.estiloPendiente)
            assertNull(r.imagenPendiente)
            val c = e.db.c(20)!!
            assertEquals(listOf("#7b1fa2", "Georgia, serif", Consultorio.ESTILO_PROPIO), listOf(c.colorPrimario, c.tipoLetra, c.estiloEstado))
            assertEquals(Consultorio.ICONO_GUARDADO, c.iconoEstado)
            assertEquals(
                "Consultorio «Consultorio Nuevo Inventado» agregado en turnos. Estilo de «Consultorio Nuevo Inventado» guardado en turnos. Ícono de «Consultorio Nuevo Inventado» guardado en turnos.",
                r.texto,
            )
            val publicado = aviso.await()
            assertEquals(AccionDeEstilo.ALTA, publicado.accion)
            assertEquals(r.texto, publicado.texto, "un solo aviso para todo el alta")
            assertTrue(publicado.ok)
            e.db.nadaDirty()
        }
    }

    @Test
    fun sin_estilo_tocado_no_se_manda_el_estilo_y_sin_imagen_no_hay_subida() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            val e = escena(t.url)

            val r = e.edicion.agregar(alta(estilo = COLORES_INICIALES_DE_LA_APP.copy(primario = "2C7B90"), imagen = null))!!.await()

            assertEquals(listOf("POST consultorios"), t.llegadas())
            assertTrue(r.ok)
            assertEquals("Consultorio «Consultorio Nuevo Inventado» agregado en turnos.", r.texto)
            assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, e.db.c(20)!!.estiloEstado, "sin estilo propio")
        }
    }

    @Test
    fun si_falla_el_estilo_igual_se_intenta_el_icono_y_el_estilo_queda_pendiente() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            t.json("PUT", "consultorios/20/estilo", 422, """{"ok":false,"mensaje":"x","codigo":"datos_invalidos","campo":"titulo_color"}""")
            val e = escena(t.url)

            val r = e.edicion.agregar(alta())!!.await()

            assertEquals(listOf("POST consultorios", "PUT consultorios/20/estilo", "POST consultorios/20/icono", "GET consultorios/20/icono"), t.llegadas())
            assertFalse(r.ok)
            assertEquals(estiloTocado, r.estiloPendiente)
            assertNull(r.imagenPendiente)
            assertEquals(
                "Se agregó «Consultorio Nuevo Inventado», pero no se pudo guardar el estilo: Turnos no aceptó el valor de color del título. Ícono de «Consultorio Nuevo Inventado» guardado en turnos.",
                r.texto,
            )
            assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, e.db.c(20)!!.estiloEstado, "no da por guardado lo que falló")
        }
    }

    @Test
    fun si_falla_el_icono_el_resultado_trae_la_imagen() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            t.json("POST", "consultorios/20/icono", 422, """{"ok":false,"mensaje":"x","codigo":"imagen_danada"}""")
            val e = escena(t.url)

            val r = e.edicion.agregar(alta())!!.await()

            assertFalse(r.ok)
            assertNull(r.estiloPendiente)
            assertEquals("logo.png", r.imagenPendiente?.nombre)
            assertEquals(
                "Se agregó «Consultorio Nuevo Inventado», pero no se pudo guardar el ícono: ${MotivoDeIcono.DANADA.texto} Estilo de «Consultorio Nuevo Inventado» guardado en turnos.",
                r.texto,
            )
            assertEquals(Consultorio.ESTILO_PROPIO, e.db.c(20)!!.estiloEstado)
        }
    }

    @Test
    fun turnos_sin_el_pedido_del_estilo_no_intenta_el_icono_ni_deja_nada_para_reintentar() = runBlocking {
        TurnosFalso().use { t ->
            t.json("POST", "consultorios", 201, """{"ok":true,"resultado":"creado","consultorio":${fila(20)}}""")
            // Ni estilo ni ícono: el 404 sin `codigo` de un turnos viejo.
            val e = escena(t.url)

            val r = e.edicion.agregar(alta())!!.await()

            assertEquals(listOf("POST consultorios", "PUT consultorios/20/estilo"), t.llegadas(), "el ícono no se intenta")
            assertFalse(r.ok)
            assertNull(r.estiloPendiente)
            assertNull(r.imagenPendiente)
            assertEquals("Se agregó «Consultorio Nuevo Inventado», pero este turnos todavía no permite cambiar el estilo o el ícono desde la app", r.texto)
        }
    }

    @Test
    fun turnos_sin_el_pedido_del_icono_tampoco_deja_la_imagen_pendiente() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            t.json("POST", "consultorios/20/icono", 404, "<html>Not Found</html>")
            val e = escena(t.url)
            val r = e.edicion.agregar(alta(estilo = COLORES_INICIALES_DE_LA_APP))!!.await()
            assertNull(r.imagenPendiente)
            assertEquals("Se agregó «Consultorio Nuevo Inventado», pero este turnos todavía no permite cambiar el estilo o el ícono desde la app", r.texto)
        }
    }

    @Test
    fun si_falla_el_paso_1_no_hay_pasos_2_ni_3() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            t.json("POST", "consultorios", 409, """{"ok":false,"mensaje":"x","codigo":"duplicado","consultorio":${fila(3, nombre = "Consultorio Nuevo Inventado")}}""")
            val e = escena(t.url)

            val r = e.edicion.agregar(alta())!!.await()

            assertEquals(listOf("POST consultorios"), t.llegadas())
            assertFalse(r.ok)
            assertNull(r.consultorio, "el formulario se conserva entero")
            assertEquals("Ya existe el consultorio «Consultorio Nuevo Inventado» en turnos", r.texto)
            assertTrue(r.duplicado, "007 RF-37: quien llamó vuelve a traer el catálogo")
        }
        val sinRed = escena(urlSinServidor())
        var creado: Consultorio? = null
        val r = sinRed.edicion.agregar(alta()) { creado = it }!!.await()
        assertNull(r.consultorio)
        assertFalse(r.duplicado)
        assertNull(creado, "sin paso 1 no avisa que se creó")
        assertEquals("Sin conexión: el consultorio no se creó", r.texto, "RF-67: no hay pasos 2 ni 3")
    }

    @Test
    fun avisa_que_se_creo_en_cuanto_responde_el_paso_1_antes_de_los_pasos_2_y_3() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            val creados = CopyOnWriteArrayList<Consultorio>()
            val alLlegarElEstilo = CopyOnWriteArrayList<Int>()
            t.antesDeResponder = { clave -> if (clave == "PUT consultorios/20/estilo") alLlegarElEstilo += creados.size }
            val e = escena(t.url)

            val r = e.edicion.agregar(alta()) { creados += it }!!.await()

            assertEquals(listOf(1), alLlegarElEstilo, "RF-64: el formulario se vacía con el paso 1, no al terminar")
            assertEquals(TobbIds.consultorio(20), creados.single().id)
            assertFalse(r.duplicado)
        }
    }

    // ---------- Reactivación (RF-66) ----------

    @Test
    fun reactivado_avisa_la_reactivacion_y_el_reemplazo_solo_de_lo_que_tenia() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta(n = 4, resultado = "reactivado", estadoAlta = 200)
            // El 4 tenía estilo propio pero no ícono (turnos lo informa en la fila de la reactivación).
            t.json("POST", "consultorios", 200, """{"ok":true,"resultado":"reactivado","consultorio":${fila(4, config = """{"color_primario":"#111111"}""", direccion = "Dirección de antes", telefono = "111")}}""")
            val e = escena(t.url)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(4), "Consultorio Nuevo Inventado", "Dirección de antes", "111", activo = false).toRow(1, dirty = false))

            val r = e.edicion.agregar(alta())!!.await()

            assertTrue(r.ok)
            assertTrue(r.reactivado)
            assertEquals(
                "Se reactivó «Consultorio Nuevo Inventado» con su dirección y su teléfono de antes. Se reemplazó el estilo que tenía. Ícono de «Consultorio Nuevo Inventado» guardado en turnos.",
                r.texto,
            )
            val c = e.db.c(4)!!
            assertEquals(listOf("Dirección de antes", "111", true), listOf(c.direccion, c.telefono, c.activo))
        }
    }

    @Test
    fun reactivado_con_icono_y_sin_tocar_el_estilo_conserva_el_estilo_y_reemplaza_el_icono() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta(n = 4, resultado = "reactivado", estadoAlta = 200)
            t.json("POST", "consultorios", 200, """{"ok":true,"resultado":"reactivado","consultorio":${fila(4, foto = "c4_0_viejo.png", config = estiloJson)}}""")
            val e = escena(t.url)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(4), "Consultorio Nuevo Inventado", activo = false).toRow(1, dirty = false))

            val r = e.edicion.agregar(alta(estilo = COLORES_INICIALES_DE_LA_APP))!!.await()

            assertEquals(listOf("POST consultorios", "POST consultorios/4/icono", "GET consultorios/4/icono"), t.llegadas(), "sin estilo tocado no se manda")
            assertEquals(
                "Se reactivó «Consultorio Nuevo Inventado» con su dirección y su teléfono de antes. Se reemplazó el ícono que tenía.",
                r.texto,
            )
            assertEquals(Consultorio.ESTILO_PROPIO, e.db.c(4)!!.estiloEstado, "conserva el estilo que tenía")
        }
    }

    @Test
    fun reactivado_sin_tocar_nada_conserva_lo_que_tenia() = runBlocking {
        TurnosFalso().use { t ->
            t.json("POST", "consultorios", 200, """{"ok":true,"resultado":"reactivado","consultorio":${fila(4, foto = "c4_0_viejo.png", config = estiloJson)}}""")
            val e = escena(t.url)
            val r = e.edicion.agregar(alta(estilo = COLORES_INICIALES_DE_LA_APP, imagen = null))!!.await()
            assertEquals(listOf("POST consultorios"), t.llegadas())
            assertEquals("Se reactivó «Consultorio Nuevo Inventado» con su dirección y su teléfono de antes.", r.texto)
        }
    }

    // ---------- «Agregando…» y scope propio (RF-64b) ----------

    @Test
    fun el_segundo_toque_no_hace_nada_y_el_alta_sigue_aunque_se_cancele_el_scope_de_quien_llamo() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            val llego = CountDownLatch(1)
            val seguir = CountDownLatch(1)
            t.antesDeResponder = { clave -> if (clave == "POST consultorios") { llego.countDown(); seguir.await(5, TimeUnit.SECONDS) } }
            val e = escena(t.url)
            val aviso = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(10_000) { e.estilos.avisos.first() } }

            val pantalla = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            pantalla.launch { e.edicion.agregar(alta())!!.await() }
            assertTrue(llego.await(5, TimeUnit.SECONDS))
            assertTrue(e.edicion.agregando.value, "«Agregando…»")
            assertNull(e.edicion.agregar(alta()), "el segundo toque no hace nada")
            pantalla.cancel()
            seguir.countDown()

            assertTrue(aviso.await().ok)
            withTimeout(5_000) { e.edicion.agregando.first { !it } }
            assertEquals(1, t.llegadas().count { it == "POST consultorios" })
            assertNotNull(e.db.c(20))
            assertEquals(Consultorio.ICONO_GUARDADO, e.db.c(20)!!.iconoEstado, "los tres pasos terminaron")
        }
    }

    @Test
    fun con_el_paso_1_hecho_el_consultorio_queda_en_curso_hasta_terminar() = runBlocking {
        TurnosFalso().use { t ->
            t.altaCompleta()
            val enEstilo = CountDownLatch(1)
            val seguir = CountDownLatch(1)
            t.antesDeResponder = { clave -> if (clave == "PUT consultorios/20/estilo") { enEstilo.countDown(); seguir.await(5, TimeUnit.SECONDS) } }
            val e = escena(t.url)
            val pedido = e.edicion.agregar(alta())!!
            assertTrue(enEstilo.await(5, TimeUnit.SECONDS))
            assertEquals(setOf(TobbIds.consultorio(20)), e.edicion.enCurso.value, "la fila nueva con «Guardando…»")
            seguir.countDown()
            pedido.await()
            assertEquals(emptySet(), e.edicion.enCurso.value)
        }
    }

    // ---------- Guardar los datos (RF-57 a RF-60) ----------

    @Test
    fun guardar_los_datos_avisa_con_el_nombre_que_devolvio_turnos() = runBlocking {
        TurnosFalso().use { t ->
            t.json("PUT", "consultorios/3", 200, """{"ok":true,"consultorio":${fila(3, nombre = "Dique Editado", telefono = "0")}}""")
            val e = escena(t.url)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Calle Inventada 1", "2914550000").toRow(1, dirty = false))
            val publicado = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(10_000) { e.estilos.avisos.first() } }

            val aviso = e.edicion.guardarDatos(TobbIds.consultorio(3), DatosNormalizados("Dique Editado", "Calle Inventada 1", "0")).await()

            assertEquals(AvisoDeEstilo(TobbIds.consultorio(3), AccionDeEstilo.GUARDAR_DATOS, ok = true, texto = "Datos de «Dique Editado» guardados en turnos."), aviso)
            assertEquals(aviso, publicado.await())
            assertEquals("Dique Editado", e.db.c(3)!!.nombre)
            assertEquals(emptySet(), e.edicion.enCurso.value)
            e.db.nadaDirty()
        }
    }

    @Test
    fun los_rechazos_de_los_datos_dicen_el_motivo_y_el_campo_sin_cambiar_nada() = runBlocking {
        TurnosFalso().use { t ->
            val e = escena(t.url)
            val antes = Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Calle Inventada 1", "2914550000")
            e.db.turnosQueries.upsertConsultorio(antes.toRow(1, dirty = false))
            t.json("PUT", "consultorios/3", 422, """{"ok":false,"mensaje":"El teléfono tiene que tener solo números (hasta 15).","codigo":"datos_invalidos","campo":"telefono"}""")
            val r = e.edicion.guardarDatos(TobbIds.consultorio(3), DatosNormalizados("Dique Inventado 433", "Calle Inventada 1", "1")).await()
            assertFalse(r.ok)
            assertEquals("Turnos no aceptó el teléfono: El teléfono tiene que tener solo números (hasta 15).", r.texto)
            assertEquals(CampoDeDatos.TELEFONO, r.campoDeDatos)

            t.json("PUT", "consultorios/3", 404, "<html>Not Found</html>")
            assertEquals(
                "Este turnos todavía no permite editar el nombre, la dirección o el teléfono desde la app",
                e.edicion.guardarDatos(TobbIds.consultorio(3), DatosNormalizados("Otro", "Calle Inventada 1", "1")).await().texto,
            )
            assertEquals(antes, e.db.c(3))
        }
    }
}
