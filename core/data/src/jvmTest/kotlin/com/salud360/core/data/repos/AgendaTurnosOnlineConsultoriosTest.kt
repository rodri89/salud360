package com.salud360.core.data.repos

import com.salud360.core.data.admin.AccionDeCatalogo
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.admin.motivoDeTurnosConsultorio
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
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T6b): los consultorios del panel del administrador contra turnos. El catálogo de consultorios del administrador
 * fija datos, estado, vigencia y origen; el catálogo común ya no cambia la vigencia ni el estado de los consultorios; alta,
 * reactivación, duplicado, `con_turnos` y activar/desactivar cambian la copia solo con la respuesta; nada queda `dirty`.
 *
 * Turnos falso en `127.0.0.1` (nunca el cliente por omisión, que apunta a producción) y base temporal. Datos inventados.
 */
class AgendaTurnosOnlineConsultoriosTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val agenda: AgendaTurnosOnline, val vigencia: VigenciaDelCatalogo, val origen: String)

    private suspend fun escena(turnos: TurnosFalsoDeAgenda): Escena {
        val cliente = TurnosOnlineClient(turnos.url).apply { token = TOKEN }
        val archivo = File.createTempFile("salud360-007-consultorios", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val vigencia = VigenciaDelCatalogo(Almacen())
        return Escena(db, AgendaTurnosOnline(db, cliente, vigencia, turnos.url), vigencia, turnos.url)
    }

    private suspend fun Salud360Db.consultorio(n: Long): Consultorio? = turnosQueries.consultorioPorId(TobbIds.consultorio(n)).uno { it.toModel() }

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })

    private val catalogoAdmin = """{"ok":true,"consultorios":[
        {"id":3,"nombre":"Dique Inventado 433","direccion":"Bulevar Inventado 505","telefono":"0000001","activo":1,"medicos_activos":4,"secretarias_activas":2,"turnos_por_delante":0},
        {"id":4,"nombre":"Rincón Inventado 615","direccion":"Rincón Inventado 615","telefono":"0000003","activo":0,"medicos_activos":0,"secretarias_activas":1,"turnos_por_delante":0},
        {"id":1,"nombre":"","direccion":"9 Inventada - 541","telefono":"0000002","activo":1}]}"""

    @Test
    fun el_catalogo_de_consultorios_del_administrador_fija_datos_estado_vigencia_y_origen() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(3), "Viejo", "Vieja", "1", foto = "f.png", colorPrimario = "#123").toRow(1, dirty = false))
            e.db.turnosQueries.upsertConsultorio(Consultorio("c-local-1", "Solo local").toRow(1, dirty = false))
            turnos.responderA("GET", "consultorios-admin", 200, catalogoAdmin)

            val r = e.agenda.traerConsultoriosAdmin()

            assertEquals(listOf(TobbIds.consultorio(3), TobbIds.consultorio(4), TobbIds.consultorio(1)), r.map { it.consultorio.id })
            assertEquals(
                Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", colorPrimario = "#123", activo = true),
                e.db.consultorio(3), "datos y estado de turnos; foto y colores de la copia",
            )
            assertEquals(false, e.db.consultorio(4)?.activo)
            assertEquals(Vigencia(e.origen, setOf(TobbIds.consultorio(3), TobbIds.consultorio(4), TobbIds.consultorio(1))), e.vigencia.vigencia(Catalogo.CONSULTORIOS))
            assertNotNull(e.db.turnosQueries.consultorioPorId("c-local-1").uno { it.toModel() }, "lo que no vino queda, no vigente")
            val c3 = e.agenda.cantidadesPorConsultorio.value.getValue(TobbIds.consultorio(3))
            assertEquals(CantidadesDeConsultorio(medicosActivos = 4, secretariasActivas = 2, turnosPorDelante = 0), c3)
            assertEquals(CantidadesDeConsultorio(null, null, null), e.agenda.cantidadesPorConsultorio.value.getValue(TobbIds.consultorio(1)))
            assertEquals(TOKEN, turnos.pedidosA("/api/salud360/consultorios-admin").single().token)
            e.db.nadaDirty()
        }
    }

    @Test
    fun un_catalogo_con_error_o_incompleto_no_cambia_nada() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            val antes = Vigencia(e.origen, setOf(TobbIds.consultorio(3)))
            e.vigencia.fijar(Catalogo.CONSULTORIOS, antes)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", activo = true).toRow(1, dirty = false))
            for ((estado, cuerpo) in listOf(
                500 to """{"ok":false,"mensaje":"Error interno"}""",
                200 to """{"ok":true}""",
                200 to """{"ok":true,"consultorios":[{"id":3}]}""",
                404 to """<html>Not Found</html>""",
            )) {
                turnos.responderA("GET", "consultorios-admin", estado, cuerpo)
                assertFailsWith<TobbException>("$estado") { e.agenda.traerConsultoriosAdmin() }
                assertEquals(antes, e.vigencia.vigencia(Catalogo.CONSULTORIOS))
                assertEquals(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", activo = true), e.db.consultorio(3))
            }
        }
    }

    @Test
    fun el_catalogo_comun_ya_no_cambia_la_vigencia_ni_el_estado_de_los_consultorios() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            val conocido = Consultorio(TobbIds.consultorio(5), "Consultorio viejo", "Calle vieja", "1", activo = false)
            e.db.turnosQueries.upsertConsultorio(conocido.toRow(1, dirty = false))
            val antes = Vigencia(e.origen, setOf(TobbIds.consultorio(5)))
            e.vigencia.fijar(Catalogo.CONSULTORIOS, antes)
            turnos.consultoriosDelCatalogo = """[{"id":5,"nombre":"Consultorio de prueba"},{"id":6,"nombre":"Otro","direccion":"Calle Inventada 1","telefono":"2914550000"}]"""

            e.agenda.sincronizarAdministracion()

            assertEquals(conocido, e.db.consultorio(5), "el conocido no cambia (ni el estado)")
            assertEquals("Calle Inventada 1", e.db.consultorio(6)?.direccion, "el desconocido entra para mostrar su nombre")
            assertEquals(antes, e.vigencia.vigencia(Catalogo.CONSULTORIOS))
            e.db.nadaDirty()
        }
    }

    @Test
    fun el_alta_sale_con_los_tres_datos_y_la_copia_cambia_con_la_respuesta() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.vigencia.fijar(Catalogo.CONSULTORIOS, Vigencia(e.origen, setOf(TobbIds.consultorio(3))))
            turnos.responderA("POST", "consultorios", 201, """{"ok":true,"resultado":"creado","consultorio":{"id":16,"nombre":"Dique Inventado 433","direccion":"Calle Inventada 123","telefono":"2914550000","activo":1,"medicos_activos":0,"secretarias_activas":0,"turnos_por_delante":0}}""")

            val alta = e.agenda.crearConsultorio(" Dique Inventado 433 ", "Calle Inventada 123", "(0291) 455-0000")

            assertFalse(alta.reactivado)
            assertEquals(Consultorio(TobbIds.consultorio(16), "Dique Inventado 433", "Calle Inventada 123", "2914550000", activo = true), alta.consultorio)
            assertEquals(alta.consultorio, e.db.consultorio(16))
            assertEquals(
                """{"nombre":"Dique Inventado 433","direccion":"Calle Inventada 123","telefono":"02914550000"}""",
                turnos.pedidosA("/api/salud360/consultorios").single().cuerpo,
            )
            assertEquals(setOf(TobbIds.consultorio(3), TobbIds.consultorio(16)), e.vigencia.vigencia(Catalogo.CONSULTORIOS)?.ids, "elegible enseguida (RF-36)")
            e.db.nadaDirty()
        }
    }

    @Test
    fun la_reactivacion_trae_los_datos_que_tenia_en_turnos() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(4), "Rincón Inventado 615", "Rincón Inventado 615", "0000003", activo = false).toRow(1, dirty = false))
            turnos.responderA("POST", "consultorios", 200, """{"ok":true,"resultado":"reactivado","consultorio":{"id":4,"nombre":"Rincón Inventado 615","direccion":"Rincón Inventado 615","telefono":"0000003","activo":1}}""")

            val alta = e.agenda.crearConsultorio("rincon inventado 615", "Otra dirección", "999")

            assertTrue(alta.reactivado)
            assertEquals(Consultorio(TobbIds.consultorio(4), "Rincón Inventado 615", "Rincón Inventado 615", "0000003", activo = true), e.db.consultorio(4))
        }
    }

    @Test
    fun un_telefono_que_no_sirve_no_se_pide() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            val error = assertFailsWith<TobbException> { e.agenda.crearConsultorio("X", "Calle Inventada 1", "291-ABC") }
            assertEquals("datos_invalidos", error.codigo)
            assertTrue(turnos.pedidos().isEmpty())
        }
    }

    @Test
    fun duplicado_o_errores_del_alta_no_cambian_nada() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            for ((estado, cuerpo, codigo) in listOf(
                Triple(409, """{"ok":false,"codigo":"duplicado","mensaje":"Ya existe el consultorio «Dique Inventado 433» en turnos."}""", "duplicado"),
                Triple(422, """{"ok":false,"codigo":"datos_invalidos","mensaje":"El nombre del consultorio puede tener hasta 150 caracteres."}""", "datos_invalidos"),
                Triple(404, """<html>Not Found</html>""", null),
                Triple(200, """{"ok":true}""", "respuesta"),
            )) {
                turnos.responderA("POST", "consultorios", estado, cuerpo)
                val error = assertFailsWith<TobbException> { e.agenda.crearConsultorio("Dique Inventado 433", "Calle Inventada 1", "1") }
                assertEquals(codigo, error.codigo, "$estado")
            }
            assertEquals(emptyList(), e.db.turnosQueries.consultorios().lista { it.id })
            assertNull(e.vigencia.vigencia(Catalogo.CONSULTORIOS))
        }
    }

    @Test
    fun desactivar_toma_el_estado_que_devolvio_turnos() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", activo = true).toRow(1, dirty = false))
            turnos.responderA("PUT", "consultorios/3/activo", 200, """{"ok":true,"consultorio":{"id":3,"nombre":"Dique Inventado 433","direccion":"Bulevar Inventado 505","telefono":"0000001","activo":0,"medicos_activos":4,"secretarias_activas":2,"turnos_por_delante":0},"mensaje":"Consultorio «Dique Inventado 433» desactivado en turnos."}""")

            val r = e.agenda.cambiarActivoConsultorio(TobbIds.consultorio(3), activo = false)

            assertEquals(false, r.activo)
            assertEquals(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", activo = false), e.db.consultorio(3))
            assertEquals("""{"activo":false}""", turnos.pedidosA("/api/salud360/consultorios/3/activo").single().cuerpo)
            assertEquals(CantidadesDeConsultorio(4, 2, 0), e.agenda.cantidadesPorConsultorio.value[TobbIds.consultorio(3)])
            e.db.nadaDirty()
        }
    }

    @Test
    fun con_turnos_por_delante_o_si_ya_no_existe_no_cambia_nada() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", activo = true).toRow(1, dirty = false))
            turnos.responderA("PUT", "consultorios/3/activo", 409, """{"ok":false,"codigo":"con_turnos","mensaje":"«Dique Inventado 433» tiene 2 turnos por delante: no se puede desactivar hasta que no tenga turnos pendientes.","turnos_por_delante":2,"consultorio":{"id":3,"nombre":"Dique Inventado 433","direccion":"x","telefono":"1","activo":1}}""")
            val conTurnos = assertFailsWith<TobbException> { e.agenda.cambiarActivoConsultorio(TobbIds.consultorio(3), activo = false) }
            assertEquals("con_turnos", conTurnos.codigo)
            assertEquals(
                "«Dique Inventado 433» tiene 2 turnos por delante: no se puede desactivar hasta que no tenga turnos pendientes",
                motivoDeTurnosConsultorio(conTurnos, AccionDeCatalogo.CAMBIAR_ESTADO, "Dique Inventado 433"), "la cantidad viene en el cuerpo",
            )
            assertEquals(true, e.db.consultorio(3)?.activo)

            turnos.responderA("PUT", "consultorios/3/activo", 404, """{"ok":false,"codigo":"consultorio_no_encontrado","mensaje":"El consultorio ya no existe en turnos."}""")
            val noEsta = assertFailsWith<TobbException> { e.agenda.cambiarActivoConsultorio(TobbIds.consultorio(3), activo = false) }
            assertEquals("El consultorio «Dique Inventado 433» ya no existe en turnos", motivoDeTurnosConsultorio(noEsta, AccionDeCatalogo.CAMBIAR_ESTADO, "Dique Inventado 433"))
            assertEquals(true, e.db.consultorio(3)?.activo)
            e.db.nadaDirty()
        }
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
