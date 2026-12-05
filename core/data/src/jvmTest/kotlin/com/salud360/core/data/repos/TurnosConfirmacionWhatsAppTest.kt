package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.turnos.DatosConfirmacionTurno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Los datos del mensaje de confirmación salen de lo que ya hay en el dispositivo (médico, especialidad, consultorio); sin red. */
class TurnosConfirmacionWhatsAppTest {
    private fun conDb(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-confirmacion", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try { bloque(Salud360Db(driver)) } finally { driver.close() }
            }
        } finally {
            archivo.delete()
        }
    }

    private val turno = Turno(
        "t1", "p1", "m1", "c1", LocalDate(2026, 12, 9), LocalTime(9, 5),
        pacienteNombre = "PRUEBA, ANA", pacienteTelefono = "2914123456",
    )

    @Test
    fun junta_medico_especialidad_consultorio_y_paciente() = conDb { db ->
        db.authQueries.upsertMedico(Medico("m1", "u1", "Juana", "Ejemplo", sexo = "F", consultorioId = "c1", especialidadId = "e1").toRow(0, dirty = false))
        db.authQueries.upsertEspecialidad(EspecialidadTurnos("e1", "Odontología").toRow(0, dirty = false))
        db.turnosQueries.upsertConsultorio(Consultorio("c1", "Consultorio Centro", direccion = "Calle Falsa 123").toRow(0, dirty = false))
        val repo = TurnosRepository(db)
        assertEquals(
            DatosConfirmacionTurno("Ana", "Juana", "Ejemplo", "F", "Odontología", "Consultorio Centro", "Calle Falsa 123", turno.fecha, turno.horario, "2914123456"),
            repo.datosConfirmacion(turno, Paciente(id = "p1", dni = "99000701", nombre = "Ana", apellido = "Prueba", telefono = "2910000000")),
        )
        assertTrue(db.authQueries.medicosDirty().lista { it.id }.isEmpty(), "no escribe nada")
    }

    @Test
    fun sin_datos_en_el_dispositivo_quedan_vacios_y_el_telefono_sale_de_la_ficha() = conDb { db ->
        val d = TurnosRepository(db).datosConfirmacion(turno.copy(pacienteTelefono = ""), Paciente(id = "p1", dni = "99000701", nombre = "Ana", apellido = "Prueba", telefono = "2910000000"))
        assertEquals(DatosConfirmacionTurno("Ana", "", "", "", "", "", "", turno.fecha, turno.horario, "2910000000"), d)
        assertEquals("PRUEBA, ANA", TurnosRepository(db).datosConfirmacion(turno, null).paciente)
    }
}
