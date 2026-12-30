package com.salud360.core.data.repos

import com.salud360.core.data.admin.AVISO_TURNOS_SIN_EL_PEDIDO_DATOS
import com.salud360.core.data.admin.motivoAlEditarDatos
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Spec 010, cambio del 2026-12-28 (T16; RF-57 a RF-60): `AgendaTurnosOnline.editarConsultorio` contra `PUT consultorios/{n}`
 * de turnos (servidor falso en `127.0.0.1`). La copia cambia solo con la respuesta, conserva estilo e ícono y nada queda
 * `dirty`; cada rechazo lanza `TobbException` sin cambiar nada y `motivoAlEditarDatos` dice el motivo. Datos inventados.
 */
class AgendaTurnosOnlineEditarConsultorioTest {

    private class Escena(val db: Salud360Db, val agenda: AgendaTurnosOnline)

    private suspend fun escena(url: String): Escena {
        val archivo = File.createTempFile("salud360-010-editar", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val cliente = TurnosOnlineClient(url).apply { token = TOKEN }
        val carpeta = kotlin.io.path.createTempDirectory("salud360-010-editar").toFile().also { it.deleteOnExit() }
        val estilos = EstiloDeConsultorios(db, cliente, ArchivoStore(carpeta.absolutePath), object : com.salud360.core.data.admin.AlmacenDeTexto {
            val v = mutableMapOf<String, String>()
            override fun leer(clave: String) = v[clave]
            override fun guardar(clave: String, valor: String) { v[clave] = valor }
            override fun borrar(clave: String) { v.remove(clave) }
        }, url)
        db.turnosQueries.upsertConsultorio(conEstilo.toRow(1, dirty = false))
        return Escena(db, AgendaTurnosOnline(db, cliente, null, url, estilos))
    }

    private val id3 = TobbIds.consultorio(3)

    /** Con estilo propio y un ícono guardado: tienen que quedar intactos. */
    private val conEstilo = Consultorio(
        id3, "Dique Inventado 433", "Bulevar Inventado 505", "2914550000", foto = "c3_1.png", colorPrimario = "#1a5276",
        colorSecundario = "#2e86c1", activo = true, colorTerciario = "#85c1e9", colorTitulo = "#ffffff", colorSubtitulo = "#d4e6f1",
        tipoLetra = "Georgia, serif", estiloEstado = Consultorio.ESTILO_PROPIO, iconoVersion = "c3_1.png",
        iconoEstado = Consultorio.ICONO_GUARDADO, iconoRuta = "/tmp/no-se-usa.png",
    )

    private val datos = DatosNormalizados("Dique Editado", "Calle Editada 456", "0")

    private suspend fun Salud360Db.c3(): Consultorio = turnosQueries.consultorioPorId(id3).uno { it.toModel() }!!

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })

    private fun fila(nombre: String, telefono: String, config: String = """{"color_primario":"#1a5276","color_secundario":"#2e86c1","color_terciario":"#85c1e9","titulo_color":"#ffffff","subtitulo_color":"#d4e6f1","titulo_tipo_letra":"Georgia, serif"}""") =
        """{"id":3,"nombre":"$nombre","direccion":"Calle Editada 456","telefono":"$telefono","activo":1,"medicos_activos":2,"secretarias_activas":1,"turnos_por_delante":0,"foto":"c3_1.png","config":$config}"""

    @Test
    fun la_respuesta_cambia_la_copia_y_conserva_estilo_e_icono() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos.url)
            turnos.responderA("PUT", "consultorios/3", 200, """{"ok":true,"consultorio":${fila("Dique Editado", "0")}}""")

            val c = e.agenda.editarConsultorio(id3, datos)

            val pedido = turnos.pedidos().filter { it.ruta.endsWith("/consultorios/3") }.single()
            assertEquals("PUT", pedido.metodo)
            assertEquals(TOKEN, pedido.token)
            val cuerpo = Json.parseToJsonElement(pedido.cuerpo).jsonObject
            assertEquals(listOf("Dique Editado", "Calle Editada 456", "0"), listOf("nombre", "direccion", "telefono").map { cuerpo[it]!!.jsonPrimitive.content })
            val guardado = e.db.c3()
            assertEquals(listOf("Dique Editado", "Calle Editada 456", "0"), listOf(guardado.nombre, guardado.direccion, guardado.telefono))
            assertEquals(c, guardado)
            assertEquals(
                conEstilo.copy(nombre = "Dique Editado", direccion = "Calle Editada 456", telefono = "0"),
                guardado,
                "estilo, ícono y estado intactos",
            )
            e.db.nadaDirty()
        }
    }

    @Test
    fun los_rechazos_lanzan_sin_cambiar_nada_y_dicen_el_motivo() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos.url)
            val casos = listOf(
                Triple(403, """{"ok":false,"mensaje":"x","codigo":"sin_permiso"}""", "Solo el administrador puede editar consultorios"),
                Triple(404, """{"ok":false,"mensaje":"x","codigo":"consultorio_no_encontrado"}""", "El consultorio «Dique Inventado 433» ya no existe en turnos"),
                Triple(409, """{"ok":false,"mensaje":"x","codigo":"consultorio_inactivo"}""", "«Dique Inventado 433» está inactivo: activalo para cambiar sus datos, el estilo o el ícono"),
                Triple(409, """{"ok":false,"mensaje":"Ya existe.","codigo":"duplicado","consultorio":${fila("Alameda Inventada", "1")}}""", "Ya existe el consultorio «Alameda Inventada» en turnos"),
                Triple(422, """{"ok":false,"mensaje":"El nombre del consultorio puede tener hasta 150 caracteres.","codigo":"datos_invalidos","campo":"nombre"}""", "Turnos no aceptó el nombre: El nombre del consultorio puede tener hasta 150 caracteres."),
                Triple(404, "<html>Not Found</html>", AVISO_TURNOS_SIN_EL_PEDIDO_DATOS),
                Triple(500, """{"ok":false,"mensaje":"Se cayó la base."}""", "Turnos no pudo guardar los datos: Se cayó la base."),
            )
            for ((estado, cuerpo, texto) in casos) {
                turnos.responderA("PUT", "consultorios/3", estado, cuerpo)
                val error = assertFailsWith<TobbException> { e.agenda.editarConsultorio(id3, datos) }
                assertEquals(estado, error.status)
                assertEquals(texto, motivoAlEditarDatos(error, "Dique Inventado 433").texto)
                assertEquals(conEstilo, e.db.c3(), "no cambia nada: $texto")
            }
            assertEquals(CampoDeDatos.NOMBRE, motivoAlEditarDatos(assertFailsWith<TobbException> {
                turnos.responderA("PUT", "consultorios/3", 422, """{"ok":false,"mensaje":"x","codigo":"datos_invalidos","campo":"nombre"}""")
                e.agenda.editarConsultorio(id3, datos)
            }, "Dique Inventado 433").campo)
            e.db.nadaDirty()
        }
    }

    @Test
    fun los_campos_de_datos_invalidos() {
        fun motivo(campo: String?) = motivoAlEditarDatos(
            TobbException(422, "datos_invalidos", "Mensaje de turnos.", cuerpo = Json.parseToJsonElement(if (campo == null) "{}" else """{"campo":"$campo"}""").jsonObject),
            "X",
        )
        assertEquals(CampoDeDatos.DIRECCION to "Turnos no aceptó la dirección: Mensaje de turnos.", motivo("direccion").let { it.campo to it.texto })
        assertEquals(CampoDeDatos.TELEFONO to "Turnos no aceptó el teléfono: Mensaje de turnos.", motivo("telefono").let { it.campo to it.texto })
        assertEquals(null to "Turnos no aceptó los datos: Mensaje de turnos.", motivo(null).let { it.campo to it.texto })
        assertNull(motivoAlEditarDatos(TobbException(409, "duplicado", "x"), "Nombre escrito").campo)
        assertEquals("Ya existe el consultorio «Nombre escrito» en turnos", motivoAlEditarDatos(TobbException(409, "duplicado", "x"), "Nombre escrito").texto, "sin el existente en el cuerpo, el nombre escrito")
    }

    @Test
    fun sin_red_lanza_y_no_cambia_nada() = runBlocking {
        val url = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { "http://127.0.0.1:${it.localPort}" }
        val e = escena(url)
        val error = assertFailsWith<TobbException> { e.agenda.editarConsultorio(id3, datos) }
        assertEquals("Sin conexión con turnos: no se cambió nada", motivoAlEditarDatos(error, "Dique Inventado 433").texto)
        assertEquals(conEstilo, e.db.c3())
    }

    @Test
    fun un_consultorio_que_no_es_de_turnos_no_se_pide() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos.url)
            assertFailsWith<TobbException> { e.agenda.editarConsultorio("c-local-1", datos) }
            assertEquals(0, turnos.pedidos().size, "no sale ningún pedido")
        }
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
