package com.salud360.core.data.repos

import com.salud360.core.data.admin.AVISO_TURNOS_SIN_EL_PEDIDO
import com.salud360.core.data.admin.AccionDeCatalogo
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.admin.motivoDeTurnos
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
import com.salud360.core.model.turnos.EspecialidadTurnos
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
 * Spec 007 (T6): las especialidades del panel del administrador contra turnos. El catálogo del administrador fija nombre,
 * estado, vigencia y origen; el catálogo común no cambia estado ni vigencia de las especialidades (sí la de los
 * consultorios); un catálogo con error no cambia nada; alta, reactivación, duplicado y activar/desactivar cambian la copia
 * solo con la respuesta y con el estado devuelto; nada queda `dirty`.
 *
 * Turnos falso en `127.0.0.1` (nunca el cliente por omisión, que apunta a producción) y base temporal. Datos inventados.
 */
class AgendaTurnosOnlineEspecialidadesTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val agenda: AgendaTurnosOnline, val vigencia: VigenciaDelCatalogo, val origen: String)

    private suspend fun escena(turnos: TurnosFalsoDeAgenda): Escena {
        val cliente = TurnosOnlineClient(turnos.url).apply { token = TOKEN }
        val archivo = File.createTempFile("salud360-007-especialidades", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val vigencia = VigenciaDelCatalogo(Almacen())
        return Escena(db, AgendaTurnosOnline(db, cliente, vigencia, turnos.url), vigencia, turnos.url)
    }

    private suspend fun Salud360Db.especialidad(n: Long): EspecialidadTurnos? =
        authQueries.especialidadPorId(TobbIds.especialidad(n)).uno { it.toModel() }

    private suspend fun Salud360Db.nadaDirty() {
        assertEquals(emptyList(), authQueries.especialidadesDirty().lista { it.id })
        assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })
    }

    private val catalogoAdmin = """{"ok":true,"especialidades":[
        {"id":1,"nombre":"Pediatría","activo":1,"medicos_activos":19},
        {"id":7,"nombre":"Odontología","activo":0,"medicos_activos":0},
        {"id":9,"nombre":"Clínica Médica","activo":1}]}"""

    // ---------- Catálogo del administrador ----------

    @Test
    fun el_catalogo_del_administrador_fija_nombre_estado_vigencia_y_origen() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            // Antes: una de turnos con otro nombre y su HC, una creada solo en el dispositivo y la vigencia de otro turnos.
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(1), "Pediatria vieja", codigoHc = "pediatria", color = "#fff").toRow(1, dirty = false))
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos("e-local-1", "Cardiología").toRow(1, dirty = false))
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia("https://otro-turnos", setOf("e-local-1")))
            turnos.responderA("GET", "especialidades", 200, catalogoAdmin)

            val r = e.agenda.traerEspecialidadesAdmin()

            assertEquals(listOf(TobbIds.especialidad(1), TobbIds.especialidad(7), TobbIds.especialidad(9)), r.map { it.especialidad.id })
            assertEquals(listOf(19, 0, null), r.map { it.medicosActivos }, "sin el dato, null (se usa la copia del dispositivo)")
            assertEquals(
                EspecialidadTurnos(TobbIds.especialidad(1), "Pediatría", codigoHc = "pediatria", color = "#fff", activo = true),
                e.db.especialidad(1), "nombre y estado de turnos; la HC y el color de la copia se conservan",
            )
            assertEquals(false, e.db.especialidad(7)?.activo)
            assertEquals(Vigencia(e.origen, setOf(TobbIds.especialidad(1), TobbIds.especialidad(7), TobbIds.especialidad(9))), e.vigencia.vigencia(Catalogo.ESPECIALIDADES))
            assertNotNull(e.db.authQueries.especialidadPorId("e-local-1").uno { it.toModel() }, "lo que no vino queda, no vigente")
            assertEquals(mapOf(TobbIds.especialidad(1) to 19, TobbIds.especialidad(7) to 0), e.agenda.medicosActivosPorEspecialidad.value)
            assertEquals(1, turnos.pedidosA("/api/salud360/especialidades").size)
            assertEquals(TOKEN, turnos.pedidosA("/api/salud360/especialidades").single().token)
            e.db.nadaDirty()
        }
    }

    @Test
    fun un_catalogo_con_error_o_incompleto_no_cambia_nada() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(1), "Pediatría", activo = true).toRow(1, dirty = false))
            val antes = Vigencia(e.origen, setOf(TobbIds.especialidad(1)))
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, antes)
            for ((estado, cuerpo) in listOf(
                500 to """{"ok":false,"mensaje":"Error interno"}""",
                200 to """{"ok":true}""",
                200 to """{"ok":true,"especialidades":[{"id":1}]}""",
                404 to """<html>Not Found</html>""",
                403 to """{"ok":false,"codigo":"sin_permiso","mensaje":"Solo el administrador"}""",
            )) {
                turnos.responderA("GET", "especialidades", estado, cuerpo)
                assertFailsWith<TobbException>("$estado $cuerpo") { e.agenda.traerEspecialidadesAdmin() }
                assertEquals(antes, e.vigencia.vigencia(Catalogo.ESPECIALIDADES))
                assertEquals(EspecialidadTurnos(TobbIds.especialidad(1), "Pediatría", activo = true), e.db.especialidad(1))
            }
            // Un turnos sin el pedido: el 404 sin código se reconoce como tal (RF-20).
            turnos.responderA("GET", "especialidades", 404, """<html>Not Found</html>""")
            val error = assertFailsWith<TobbException> { e.agenda.traerEspecialidadesAdmin() }
            assertEquals(AVISO_TURNOS_SIN_EL_PEDIDO, motivoDeTurnos(error, AccionDeCatalogo.TRAER_CATALOGO, null))
        }
    }

    @Test
    fun una_lista_vacia_completa_deja_todo_no_vigente() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia(e.origen, setOf(TobbIds.especialidad(1))))
            turnos.responderA("GET", "especialidades", 200, """{"ok":true,"especialidades":[]}""")
            assertTrue(e.agenda.traerEspecialidadesAdmin().isEmpty())
            assertEquals(Vigencia(e.origen, emptySet()), e.vigencia.vigencia(Catalogo.ESPECIALIDADES))
        }
    }

    // ---------- Catálogo común ----------

    @Test
    fun el_catalogo_comun_no_cambia_estado_ni_vigencia_de_las_especialidades() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(7), "Odontología", codigoHc = "odontologia", activo = false).toRow(1, dirty = false))
            val antes = Vigencia(e.origen, setOf(TobbIds.especialidad(7)))
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, antes)
            turnos.especialidadesDelCatalogo = """[{"id":7,"nombre":"Odontologia distinta"},{"id":20,"nombre":"Deportología"}]"""

            e.agenda.sincronizarAdministracion()

            assertEquals(EspecialidadTurnos(TobbIds.especialidad(7), "Odontología", codigoHc = "odontologia", activo = false), e.db.especialidad(7), "la conocida no cambia")
            assertEquals("Deportología", e.db.especialidad(20)?.nombre, "la desconocida entra para mostrar su nombre")
            assertEquals(antes, e.vigencia.vigencia(Catalogo.ESPECIALIDADES), "ni la vigencia")
            e.db.nadaDirty()
        }
    }


    // ---------- Alta y reactivación ----------

    @Test
    fun el_alta_sale_con_el_nombre_y_la_copia_cambia_con_la_respuesta() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia(e.origen, setOf(TobbIds.especialidad(1))))
            turnos.responderA("POST", "especialidades", 201, """{"ok":true,"resultado":"creada","especialidad":{"id":23,"nombre":"Prueba Especialidad","activo":1,"medicos_activos":0}}""")

            val alta = e.agenda.crearEspecialidad("  Prueba Especialidad ")

            assertFalse(alta.reactivada)
            assertEquals(EspecialidadTurnos(TobbIds.especialidad(23), "Prueba Especialidad", activo = true), alta.especialidad)
            assertEquals(alta.especialidad, e.db.especialidad(23))
            assertEquals("""{"nombre":"Prueba Especialidad"}""", turnos.pedidosA("/api/salud360/especialidades").single().cuerpo)
            assertEquals(setOf(TobbIds.especialidad(1), TobbIds.especialidad(23)), e.vigencia.vigencia(Catalogo.ESPECIALIDADES)?.ids, "queda elegible enseguida")
            assertEquals(0, e.agenda.medicosActivosPorEspecialidad.value[TobbIds.especialidad(23)])
            e.db.nadaDirty()
        }
    }

    @Test
    fun la_reactivacion_deja_activa_la_que_estaba_inactiva() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(7), "Odontología", codigoHc = "odontologia", activo = false).toRow(1, dirty = false))
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia(e.origen, setOf(TobbIds.especialidad(7))))
            turnos.responderA("POST", "especialidades", 200, """{"ok":true,"resultado":"reactivada","especialidad":{"id":7,"nombre":"Odontología","activo":1,"medicos_activos":2}}""")

            val alta = e.agenda.crearEspecialidad("odontologia")

            assertTrue(alta.reactivada)
            assertEquals(EspecialidadTurnos(TobbIds.especialidad(7), "Odontología", codigoHc = "odontologia", activo = true), e.db.especialidad(7))
            e.db.nadaDirty()
        }
    }

    @Test
    fun con_otra_vigencia_el_alta_no_la_mezcla() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            val otra = Vigencia("https://otro-turnos", setOf(TobbIds.especialidad(1)))
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, otra)
            turnos.responderA("POST", "especialidades", 201, """{"ok":true,"resultado":"creada","especialidad":{"id":23,"nombre":"X","activo":1,"medicos_activos":0}}""")
            e.agenda.crearEspecialidad("X")
            assertEquals(otra, e.vigencia.vigencia(Catalogo.ESPECIALIDADES), "la lista es de otro turnos: hace falta Actualizar")
            assertEquals(true, e.db.especialidad(23)?.activo)
        }
    }

    @Test
    fun duplicado_sin_conexion_o_sin_el_pedido_no_cambian_nada() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            for ((estado, cuerpo, codigo) in listOf(
                Triple(409, """{"ok":false,"codigo":"duplicado","mensaje":"Ya existe la especialidad «Pediatría» en turnos.","especialidad":{"id":1,"nombre":"Pediatría","activo":1}}""", "duplicado"),
                Triple(422, """{"ok":false,"codigo":"datos_invalidos","mensaje":"Falta el nombre de la especialidad."}""", "datos_invalidos"),
                Triple(404, """<html>Not Found</html>""", null),
                Triple(200, """{"ok":true}""", "respuesta"),
            )) {
                turnos.responderA("POST", "especialidades", estado, cuerpo)
                val error = assertFailsWith<TobbException> { e.agenda.crearEspecialidad("Pediatría") }
                assertEquals(codigo, error.codigo, "$estado")
            }
            assertEquals(emptyList(), e.db.authQueries.especialidades().lista { it.id })
            assertNull(e.vigencia.vigencia(Catalogo.ESPECIALIDADES))
        }
    }

    // ---------- Activar / desactivar ----------

    @Test
    fun cambiar_el_estado_sale_con_el_booleano_y_la_copia_toma_lo_que_devolvio_turnos() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(9), "Clínica", codigoHc = "clinica", activo = true).toRow(1, dirty = false))
            // Otro administrador la había desactivado y reactivado: turnos devuelve activa aunque se pidió desactivar.
            turnos.responderA("PUT", "especialidades/9/activo", 200, """{"ok":true,"especialidad":{"id":9,"nombre":"Clínica","activo":1,"medicos_activos":4},"mensaje":"Especialidad «Clínica» activada en turnos."}""")

            val r = e.agenda.cambiarActivoEspecialidad(TobbIds.especialidad(9), activo = false)

            assertEquals(true, r.activo, "el estado que devolvió turnos")
            assertEquals(EspecialidadTurnos(TobbIds.especialidad(9), "Clínica", codigoHc = "clinica", activo = true), e.db.especialidad(9))
            val pedido = turnos.pedidosA("/api/salud360/especialidades/9/activo").single()
            assertEquals("PUT", pedido.metodo)
            assertEquals("""{"activo":false}""", pedido.cuerpo)
            assertEquals(4, e.agenda.medicosActivosPorEspecialidad.value[TobbIds.especialidad(9)])
            e.db.nadaDirty()
        }
    }

    @Test
    fun desactivar_deja_la_copia_inactiva() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(9), "Clínica", activo = true).toRow(1, dirty = false))
            turnos.responderA("PUT", "especialidades/9/activo", 200, """{"ok":true,"especialidad":{"id":9,"nombre":"Clínica","activo":0,"medicos_activos":4}}""")
            assertEquals(false, e.agenda.cambiarActivoEspecialidad(TobbIds.especialidad(9), activo = false).activo)
            assertEquals(false, e.db.especialidad(9)?.activo)
        }
    }

    @Test
    fun una_que_ya_no_existe_o_un_error_no_cambian_la_copia() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            e.db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(9), "Clínica", activo = true).toRow(1, dirty = false))
            for ((estado, cuerpo, codigo) in listOf(
                Triple(404, """{"ok":false,"codigo":"especialidad_no_encontrada","mensaje":"La especialidad ya no existe en turnos."}""", "especialidad_no_encontrada"),
                Triple(404, """<html>Not Found</html>""", null),
                Triple(403, """{"ok":false,"codigo":"sin_permiso","mensaje":"Solo el administrador"}""", "sin_permiso"),
                Triple(200, """{"ok":true}""", "respuesta"),
            )) {
                turnos.responderA("PUT", "especialidades/9/activo", estado, cuerpo)
                val error = assertFailsWith<TobbException> { e.agenda.cambiarActivoEspecialidad(TobbIds.especialidad(9), activo = false) }
                assertEquals(codigo, error.codigo, "$estado")
                assertEquals(true, e.db.especialidad(9)?.activo)
            }
            assertEquals(
                "La especialidad «Clínica» ya no existe en turnos",
                motivoDeTurnos(TobbException(404, "especialidad_no_encontrada", "x"), AccionDeCatalogo.CAMBIAR_ESTADO, "Clínica"),
            )
        }
    }

    @Test
    fun un_id_que_no_es_de_turnos_no_se_pide() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            assertFailsWith<TobbException> { e.agenda.cambiarActivoEspecialidad("e-local-1", activo = false) }
            assertTrue(turnos.pedidos().isEmpty())
        }
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
