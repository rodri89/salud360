package com.salud360.core.data.repos

import com.salud360.core.data.admin.AVISO_OTRO_TURNOS
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.FilaDelCatalogo
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T7, RF-1, RF-2, RF-7, RF-31, RF-34, RF-44): el repositorio del panel expone especialidades y consultorios
 * elegibles y de la pestaña según la vigencia y el turnos actual; lo no vigente sigue dando el nombre en la tarjeta del
 * médico; altas y cambios de estado van a turnos (la copia cambia con la respuesta) y no queda forma de hacerlos solo en el
 * dispositivo. Turnos falso en `127.0.0.1`, base temporal, datos inventados.
 */
class AdminRepositoryEspecialidadesTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val admin: AdminRepository, val vigencia: VigenciaDelCatalogo, val origen: String)

    private suspend fun escena(turnos: TurnosFalsoDeAgenda): Escena {
        val archivo = File.createTempFile("salud360-007-admin", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val vigencia = VigenciaDelCatalogo(Almacen())
        val agenda = AgendaTurnosOnline(db, TurnosOnlineClient(turnos.url).apply { token = "tok-de-prueba" }, vigencia, turnos.url)
        val admin = AdminRepository(db, ApiClient("http://127.0.0.1:1"), agenda = agenda, vigencia = vigencia, turnosActual = turnos.url)
        return Escena(db, admin, vigencia, turnos.url)
    }

    private suspend fun sembrar(db: Salud360Db) {
        listOf(
            EspecialidadTurnos(TobbIds.especialidad(1), "Pediatría"),
            EspecialidadTurnos(TobbIds.especialidad(7), "Odontología", activo = false),
            EspecialidadTurnos(TobbIds.especialidad(9), "Clínica Médica"),
            EspecialidadTurnos(TobbIds.especialidad(20), "Deportología"),
            EspecialidadTurnos("e-local-1", "Creada solo acá"),
        ).forEach { db.authQueries.upsertEspecialidad(it.toRow(1, dirty = false)) }
        listOf(
            Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001"),
            Consultorio(TobbIds.consultorio(4), "Rincón Inventado 615", "Rincón Inventado 615", "0000003", activo = false),
            Consultorio(TobbIds.consultorio(5), "Alameda Inventada 104"),
            Consultorio("c-local-1", "Solo local"),
        ).forEach { db.turnosQueries.upsertConsultorio(it.toRow(1, dirty = false)) }
    }

    private fun Escena.vigentes() {
        vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia(origen, setOf(TobbIds.especialidad(1), TobbIds.especialidad(7), TobbIds.especialidad(9))))
        vigencia.fijar(Catalogo.CONSULTORIOS, Vigencia(origen, setOf(TobbIds.consultorio(3), TobbIds.consultorio(4))))
    }

    @Test
    fun elegibles_y_pestania_salen_de_la_vigencia_del_turnos_actual() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            sembrar(e.db)
            e.vigentes()
            assertEquals(listOf("Clínica Médica", "Pediatría"), e.admin.observarEspecialidadesElegibles().first().map { it.nombre })
            assertEquals(
                listOf(
                    FilaDelCatalogo(TobbIds.especialidad(9), "Clínica Médica", true, "Activa"),
                    FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", false, "Inactiva"),
                    FilaDelCatalogo(TobbIds.especialidad(1), "Pediatría", true, "Activa"),
                ),
                e.admin.observarEspecialidadesDeLaPestania().first(),
            )
            assertEquals(listOf("Dique Inventado 433"), e.admin.observarConsultoriosElegibles().first().map { it.nombre })
            assertEquals(
                listOf(TobbIds.consultorio(3), TobbIds.consultorio(4)),
                e.admin.observarConsultoriosDeLaPestania().first().map { it.id }, "vigentes activos e inactivos, con sus datos",
            )
            assertEquals("Bulevar Inventado 505", e.admin.observarConsultoriosDeLaPestania().first().first().direccion)
            assertNull(e.admin.observarAvisoDeOtroTurnos(Catalogo.ESPECIALIDADES).first())
        }
    }

    @Test
    fun con_la_vigencia_de_otro_turnos_no_hay_nada_y_se_avisa() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            sembrar(e.db)
            e.vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia("https://otro-turnos", setOf(TobbIds.especialidad(1))))
            assertTrue(e.admin.observarEspecialidadesElegibles().first().isEmpty())
            assertTrue(e.admin.observarEspecialidadesDeLaPestania().first().isEmpty())
            assertTrue(e.admin.observarConsultoriosElegibles().first().isEmpty(), "sin vigencia de consultorios, nada")
            assertEquals(AVISO_OTRO_TURNOS, e.admin.observarAvisoDeOtroTurnos(Catalogo.ESPECIALIDADES).first())
        }
    }

    @Test
    fun la_lista_sigue_a_la_vigencia_cuando_cambia() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            sembrar(e.db)
            assertTrue(e.admin.observarEspecialidadesElegibles().first().isEmpty())
            e.vigentes()
            assertEquals(2, e.admin.observarEspecialidadesElegibles().first().size)
        }
    }

    @Test
    fun lo_no_vigente_sigue_dando_el_nombre_para_la_tarjeta_del_medico() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            sembrar(e.db)
            e.vigentes()
            assertEquals("Deportología", e.admin.observarEspecialidades().first().first { it.id == TobbIds.especialidad(20) }.nombre)
            assertEquals("Creada solo acá", e.admin.observarEspecialidades().first().first { it.id == "e-local-1" }.nombre)
            assertTrue(e.admin.observarEspecialidadesElegibles().first().none { it.id == TobbIds.especialidad(20) || it.id == "e-local-1" })
        }
    }

    @Test
    fun el_alta_y_el_cambio_de_estado_van_a_turnos_y_la_copia_cambia_con_la_respuesta() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena(turnos)
            sembrar(e.db)
            e.vigentes()
            turnos.responderA("POST", "especialidades", 201, """{"ok":true,"resultado":"creada","especialidad":{"id":23,"nombre":"Cardiología","activo":1,"medicos_activos":0}}""")
            assertEquals("Cardiología", e.admin.crearEspecialidad("Cardiología").especialidad.nombre)
            assertTrue(e.admin.observarEspecialidadesElegibles().first().any { it.id == TobbIds.especialidad(23) }, "elegible enseguida")

            turnos.responderA("PUT", "especialidades/1/activo", 200, """{"ok":true,"especialidad":{"id":1,"nombre":"Pediatría","activo":0,"medicos_activos":19}}""")
            e.admin.cambiarActivoEspecialidad(TobbIds.especialidad(1), activo = false)
            assertTrue(e.admin.observarEspecialidadesElegibles().first().none { it.id == TobbIds.especialidad(1) })
            assertEquals(19, e.admin.medicosActivosPorEspecialidad.value[TobbIds.especialidad(1)])

            turnos.responderA("PUT", "consultorios/3/activo", 409, """{"ok":false,"codigo":"con_turnos","mensaje":"tiene turnos","turnos_por_delante":2}""")
            assertFailsWith<TobbException> { e.admin.cambiarActivoConsultorio(TobbIds.consultorio(3), activo = false) }
            assertEquals(listOf("Dique Inventado 433"), e.admin.observarConsultoriosElegibles().first().map { it.nombre }, "sin respuesta afirmativa no cambia")

            turnos.responderA("POST", "consultorios", 201, """{"ok":true,"resultado":"creado","consultorio":{"id":16,"nombre":"Dique Inventado 433","direccion":"Calle Inventada 123","telefono":"2914550000","activo":1}}""")
            e.admin.crearConsultorio("Dique Inventado 433", "Calle Inventada 123", "2914550000")
            assertTrue(e.admin.observarConsultoriosElegibles().first().any { it.id == TobbIds.consultorio(16) })

            assertEquals(emptyList(), e.db.authQueries.especialidadesDirty().lista { it.id })
            assertEquals(emptyList(), e.db.turnosQueries.consultoriosDirty().lista { it.id })
        }
    }

    @Test
    fun sin_turnos_configurado_las_altas_fallan_sin_tocar_nada() = runBlocking {
        val archivo = File.createTempFile("salud360-007-admin-sin", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val admin = AdminRepository(db, ApiClient("http://127.0.0.1:1"))
        assertFailsWith<TobbException> { admin.crearEspecialidad("X") }
        assertFailsWith<TobbException> { admin.crearConsultorio("X", "Calle Inventada 1", "1") }
        assertTrue(admin.observarEspecialidadesElegibles().first().isEmpty())
        assertEquals(emptyList(), db.authQueries.especialidades().lista { it.id })
    }

    @Test
    fun no_queda_forma_de_crear_o_cambiar_especialidades_ni_consultorios_solo_en_el_dispositivo() {
        val admin = AdminRepository::class.java.methods.map { it.name }
        val turnos = TurnosRepository::class.java.methods.map { it.name }
        assertTrue(admin.none { it.startsWith("guardarEspecialidad") }, "AdminRepository.guardarEspecialidad escribía con dirty")
        assertTrue(turnos.none { it.startsWith("guardarConsultorio") }, "TurnosRepository.guardarConsultorio escribía con dirty")
    }
}
