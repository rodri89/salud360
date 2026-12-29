package com.salud360.core.data.admin

import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.sync.SyncAdapters
import com.salud360.core.data.sync.TABLAS_CLINICAS_DE_CONTENIDO
import com.salud360.core.data.sync.TABLAS_DE_TURNOS_DEL_ADMINISTRADOR
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.TobbIds
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.sync.Tablas
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T5, RF-31, RF-32): la limpieza única deja sin pendiente de envío las especialidades y los consultorios del
 * dispositivo (sin borrarlos) y borra la vigencia; no vuelve a correr. Y `SyncEngine` ya no maneja esas dos tablas: su dueño
 * es turnos.
 */
class LimpiezaCatalogo007Test {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-limpieza-007", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun cargar(db: Salud360Db) {
        // Una creada solo en el dispositivo (id propio) y una de turnos «desactivada» a mano; las dos pendientes de envío.
        db.authQueries.upsertEspecialidad(EspecialidadTurnos("e-local-1", "Odontología").toRow(1, dirty = true))
        db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(3), "Pediatría", activo = false).toRow(1, dirty = true))
        db.authQueries.upsertEspecialidad(EspecialidadTurnos(TobbIds.especialidad(9), "Clínica").toRow(1, dirty = false))
        db.turnosQueries.upsertConsultorio(Consultorio("c-local-1", "Nuevo").toRow(1, dirty = true))
        db.turnosQueries.upsertConsultorio(Consultorio(TobbIds.consultorio(4), "Dique Inventado 433", activo = false).toRow(1, dirty = true))
        // Otra tabla con pendientes: no se toca.
        db.pacientesQueries.upsertPaciente(Paciente(id = "p1", dni = "1", nombre = "Prueba", apellido = "Inventada").toRow(1, dirty = true))
    }

    @Test
    fun una_vez_deja_sin_pendiente_especialidades_y_consultorios_sin_borrarlos_y_borra_la_vigencia() = conBase { db ->
        cargar(db)
        val almacen = Almacen()
        val vigencia = VigenciaDelCatalogo(almacen)
        vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia("http://turnos", setOf(TobbIds.especialidad(3))))
        vigencia.fijar(Catalogo.CONSULTORIOS, Vigencia("http://turnos", setOf(TobbIds.consultorio(4))))

        assertTrue(LimpiezaCatalogo007(db, almacen, vigencia).correrSiHaceFalta())

        assertEquals(emptyList(), db.authQueries.especialidadesDirty().lista { it.id })
        assertEquals(emptyList(), db.turnosQueries.consultoriosDirty().lista { it.id })
        // Nada se borra ni cambia de estado.
        assertEquals(setOf("e-local-1", TobbIds.especialidad(3), TobbIds.especialidad(9)), db.authQueries.especialidades().lista { it.id }.toSet())
        assertEquals(0L, db.authQueries.especialidades().lista { it }.first { it.id == TobbIds.especialidad(3) }.activo)
        assertEquals(setOf("c-local-1", TobbIds.consultorio(4)), db.turnosQueries.consultorios().lista { it.id }.toSet())
        // El paciente pendiente sigue pendiente.
        assertEquals(listOf("p1"), db.pacientesQueries.pacientesDirty().lista { it.id })
        // Sin vigencia: nada elegible hasta el primer catálogo del administrador.
        assertNull(vigencia.vigencia(Catalogo.ESPECIALIDADES))
        assertNull(vigencia.vigencia(Catalogo.CONSULTORIOS))
        assertNull(VigenciaDelCatalogo(almacen).vigencia(Catalogo.ESPECIALIDADES))
    }

    @Test
    fun no_vuelve_a_correr() = conBase { db ->
        cargar(db)
        val almacen = Almacen()
        val vigencia = VigenciaDelCatalogo(almacen)
        assertTrue(LimpiezaCatalogo007(db, almacen, vigencia).correrSiHaceFalta())
        // Después: una vigencia nueva y una fila pendiente (no debería pasar, pero si pasa no se tapa).
        vigencia.fijar(Catalogo.ESPECIALIDADES, Vigencia("http://turnos", setOf(TobbIds.especialidad(9))))
        db.authQueries.upsertEspecialidad(EspecialidadTurnos("e-local-2", "Otra").toRow(2, dirty = true))
        assertFalse(LimpiezaCatalogo007(db, almacen, VigenciaDelCatalogo(almacen)).correrSiHaceFalta())
        assertEquals(listOf("e-local-2"), db.authQueries.especialidadesDirty().lista { it.id })
        assertEquals(setOf(TobbIds.especialidad(9)), VigenciaDelCatalogo(almacen).vigencia(Catalogo.ESPECIALIDADES)?.ids)
    }

    @Test
    fun SyncEngine_ya_no_maneja_especialidades_ni_consultorios_y_lo_demas_sigue_igual() = conBase { db ->
        assertEquals(setOf(Tablas.ESPECIALIDADES, Tablas.CONSULTORIOS), TABLAS_DE_TURNOS_DEL_ADMINISTRADOR)
        val completos = SyncAdapters.completos(db).map { it.tabla }
        val todos = SyncAdapters.todos(db).map { it.tabla }
        assertTrue(Tablas.ESPECIALIDADES !in todos && Tablas.CONSULTORIOS !in todos)
        assertTrue(Tablas.ESPECIALIDADES in completos && Tablas.CONSULTORIOS in completos, "el servidor (`:server`) no cambia")
        assertEquals(
            completos.filter { it !in TABLAS_CLINICAS_DE_CONTENIDO && it !in TABLAS_DE_TURNOS_DEL_ADMINISTRADOR },
            todos,
            "el resto, las mismas tablas y en el mismo orden",
        )
        // Lo pendiente de esas dos tablas ya no sale por el motor.
        cargar(db)
        val cambios = SyncAdapters.todos(db).flatMap { it.dirty() }
        assertTrue(cambios.none { it.tabla == Tablas.ESPECIALIDADES || it.tabla == Tablas.CONSULTORIOS })
        assertEquals(listOf("p1"), cambios.filter { it.tabla == Tablas.PACIENTES }.map { it.registroId })
    }

    @Test
    fun las_consultas_nuevas_no_cambian_el_esquema() {
        assertEquals(13L, Salud360Db.Schema.version, "sin migración nueva en esta spec (la última es la 12.sqm, esquema v13, spec 011)")
    }
}
