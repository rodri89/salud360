package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.model.tobb.TobbConsultorio
import com.salud360.core.model.tobb.TobbMedico
import com.salud360.core.model.tobb.TobbPerfil
import com.salud360.core.model.tobb.TobbUsuario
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

/**
 * Spec 007 (T6, RF-5): el inicio de sesión (`TurnosImportador`) no reactiva ni cambia el estado de la especialidad o el
 * consultorio que el dispositivo ya conoce; si son vigentes, tampoco el nombre. Lo desconocido entra para mostrar el
 * nombre. Base temporal, sin red; datos inventados.
 */
class TurnosImportadorEspecialidadTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private val turnosActual = "http://127.0.0.1:1"

    private fun perfil(especialidad: String = "Odontologia nueva", consultorio: TobbConsultorio = TobbConsultorio(5, "Consultorio nuevo", "Otra 1", "999")) =
        TobbPerfil(
            TobbUsuario(12, "Medico", "medico@ejemplo.test", 2), "medico",
            medico = TobbMedico(id = 7, nombre = "Medico7", apellido = "Prueba", especialidadId = 3, especialidad = especialidad, consultorioId = 5, consultorio = consultorio),
        )

    private suspend fun base(): Salud360Db {
        val archivo = File.createTempFile("salud360-007-importador", ".db").also { it.delete(); it.deleteOnExit() }
        return createDatabase(DriverFactory(archivo.absolutePath))
    }

    private suspend fun Salud360Db.especialidad(): EspecialidadTurnos? = authQueries.especialidadPorId(TobbIds.especialidad(3)).uno { it.toModel() }
    private suspend fun Salud360Db.consultorio(): Consultorio? = turnosQueries.consultorioPorId(TobbIds.consultorio(5)).uno { it.toModel() }

    private suspend fun sembrar(db: Salud360Db) {
        db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(3), "Odontología", codigoHc = "odontologia", activo = false).toRow(1, dirty = false))
        db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(5), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", activo = false).toRow(1, dirty = false))
    }

    @Test
    fun lo_conocido_y_vigente_no_cambia() = runBlocking {
        val db = base()
        sembrar(db)
        val vigencia = VigenciaDelCatalogo(Almacen())
        vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia(turnosActual, setOf(TobbIds.especialidad(3))))
        vigencia.fijar(Catalogo.CONSULTORIOS, Vigencia(turnosActual, setOf(TobbIds.consultorio(5))))

        TurnosImportador(db, vigencia, turnosActual).importar(perfil())

        assertEquals(EspecialidadTurnos(TobbIds.especialidad(3), "Odontología", codigoHc = "odontologia", activo = false), db.especialidad())
        assertEquals(Consultorio(TobbIds.consultorio(5), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", activo = false), db.consultorio())
        assertEquals(TobbIds.especialidad(3), db.authQueries.medicoPorId("tobb-m7").uno { it.toModel() }?.especialidadId)
        assertEquals(emptyList(), db.authQueries.especialidadesDirty().lista { it.id })
    }

    @Test
    fun lo_conocido_no_vigente_actualiza_el_nombre_pero_nunca_el_estado() = runBlocking {
        val db = base()
        sembrar(db)
        // Vigencia de otro turnos: para este, no es vigente.
        val vigencia = VigenciaDelCatalogo(Almacen())
        vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia("https://otro", setOf(TobbIds.especialidad(3))))

        TurnosImportador(db, vigencia, turnosActual).importar(perfil())

        assertEquals(EspecialidadTurnos(TobbIds.especialidad(3), "Odontologia nueva", codigoHc = "odontologia", activo = false), db.especialidad())
        assertEquals(Consultorio(TobbIds.consultorio(5), "Consultorio nuevo", "Otra 1", "999", foto = "f.png", activo = false), db.consultorio())
    }

    @Test
    fun sin_vigencia_tampoco_reactiva() = runBlocking {
        val db = base()
        sembrar(db)
        TurnosImportador(db).importar(perfil())
        assertEquals(false, db.especialidad()?.activo, "antes el inicio de sesión la dejaba activa")
        assertEquals(false, db.consultorio()?.activo)
    }

    @Test
    fun lo_desconocido_entra_para_mostrar_el_nombre() = runBlocking {
        val db = base()
        TurnosImportador(db, VigenciaDelCatalogo(Almacen()), turnosActual).importar(perfil(especialidad = "Pediatría"))
        assertEquals("Pediatría", db.especialidad()?.nombre)
        assertEquals("pediatria", db.especialidad()?.codigoHc, "el código de HC por nombre, como siempre")
        assertEquals("Consultorio nuevo", db.consultorio()?.nombre)
    }
}
