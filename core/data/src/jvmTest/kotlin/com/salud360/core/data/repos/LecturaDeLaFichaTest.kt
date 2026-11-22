package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import java.io.File
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La lectura de las HC con API al abrir la ficha del paciente (causa probable de «la primera vez no aparecen las consultas
 * previas»): solo las HC que el médico ve, en paralelo (una lenta no demora a las otras), cada error informado con su motivo
 * y sin impedir que las otras guarden. Base temporal, backends falsos, sin dormir; datos inventados.
 */
class LecturaDeLaFichaTest {
    private val pedidas = Collections.synchronizedList(mutableListOf<String>())

    /** Un backend que, al leer, espera [antes] (si se lo dan), guarda una consulta y avisa [hecho]; o falla con [error]. */
    private inner class Falso(
        override val especialidad: String,
        private val db: Salud360Db,
        val antes: CompletableDeferred<Unit>? = null,
        val hecho: CompletableDeferred<Unit> = CompletableDeferred(),
        val error: Throwable? = null,
    ) : HcBackend {
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> {
            pedidas += especialidad
            antes?.await()
            error?.let { throw it }
            val c = Consulta("c-$especialidad", pacienteId, medicoId, especialidad, "control", LocalDate(2026, 11, 1), EstadoConsulta.CERRADA, remotoId = "1")
            db.historiaClinicaQueries.upsertConsulta(c.toRow(2, dirty = false))
            hecho.complete(Unit)
            return listOf(c)
        }
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
        override suspend fun asegurarConsulta(consulta: Consulta): String? = null
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = Unit
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = Unit
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = emptyMap()
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = Unit
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = null
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = Unit
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
    }

    private suspend fun base(): Salud360Db {
        val archivo = File.createTempFile("salud360-lectura-ficha", ".db").also { it.delete(); it.deleteOnExit() }
        return createDatabase(DriverFactory(archivo.absolutePath)).also {
            it.pacientesQueries.upsertPaciente(Paciente(id = "p1", dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        }
    }

    private suspend fun Salud360Db.consultas() = historiaClinicaQueries.consultasDePacienteTodas("p1").lista { it.id }.toSet()

    @Test
    fun se_leen_solo_las_hc_que_el_medico_ve_y_tienen_api() {
        assertEquals(listOf("odontologia"), historiasALeerEnLaFicha(listOf("odontologia", "gineco"), setOf("clinica", "odontologia", "pediatria")))
        assertEquals(listOf("pediatria", "clinica"), historiasALeerEnLaFicha(listOf("pediatria", "clinica"), setOf("clinica", "odontologia", "pediatria")), "en el orden de la ficha")
        // Secretaria y administrador no ven ninguna (historiasClinicasVisibles): no se lee ninguna.
        assertTrue(historiasALeerEnLaFicha(emptyList(), setOf("clinica", "pediatria")).isEmpty())
    }

    @Test
    fun solo_se_piden_las_habilitadas() = runBlocking {
        val db = base()
        val hc = HcRepository(db, listOf("clinica", "odontologia", "pediatria").associateWith { Falso(it, db) })
        val r = hc.traerConsultasDeLaFicha("p1", "tobb-m43", listOf("odontologia" to "Odontología"))
        assertEquals(listOf("odontologia"), pedidas.toList())
        assertEquals(listOf(LecturaDeLaFicha("odontologia", motivo = null)), r)
        assertEquals(setOf("c-odontologia"), db.consultas())
    }

    @Test
    fun una_lenta_no_demora_a_las_otras() = runBlocking {
        val db = base()
        val traba = CompletableDeferred<Unit>()
        val lenta = Falso("pediatria", db, antes = traba)
        val rapida = Falso("odontologia", db)
        val hc = HcRepository(db, mapOf("pediatria" to lenta, "odontologia" to rapida))
        // Pediatría va primero y queda trabada: odontología igual guarda (ya se ve en la ficha, que observa la base).
        val lectura = async { hc.traerConsultasDeLaFicha("p1", "tobb-m43", listOf("pediatria" to "Pediatría", "odontologia" to "Odontología")) }
        withTimeout(10_000) { rapida.hecho.await() }
        assertEquals(setOf("c-odontologia"), db.consultas())
        assertFalse(lenta.hecho.isCompleted)
        traba.complete(Unit)
        assertEquals(listOf(LecturaDeLaFicha("pediatria", null), LecturaDeLaFicha("odontologia", null)), lectura.await())
        assertEquals(setOf("c-odontologia", "c-pediatria"), db.consultas())
    }

    @Test
    fun el_error_de_una_queda_informado_con_su_motivo_y_las_otras_guardan() = runBlocking {
        val db = base()
        val hc = HcRepository(db, mapOf(
            "pediatria" to Falso("pediatria", db, error = TobbException(403, "licencia_vencida", "x")),
            "odontologia" to Falso("odontologia", db),
        ))
        val r = hc.traerConsultasDeLaFicha("p1", "tobb-m43", listOf("pediatria" to "Pediatría", "odontologia" to "Odontología"))
        assertEquals(
            listOf(
                LecturaDeLaFicha("pediatria", "Historia clínica de Pediatría: licencia vencida. Comunicate con el administrador para renovarla."),
                LecturaDeLaFicha("odontologia", null),
            ),
            r,
        )
        assertEquals(setOf("c-odontologia"), db.consultas())
        assertEquals(listOf("Historia clínica de Pediatría: licencia vencida. Comunicate con el administrador para renovarla."), motivosDeLaFicha(r))
    }

    @Test
    fun una_hc_sin_api_o_sin_habilitar_no_da_error() = runBlocking {
        val db = base()
        val hc = HcRepository(db, mapOf("odontologia" to Falso("odontologia", db)))
        val r = hc.traerConsultasDeLaFicha("p1", "tobb-m43", listOf("gineco" to "Ginecología", "odontologia" to "Odontología"))
        assertEquals(listOf(LecturaDeLaFicha("odontologia", null)), r, "gineco no tiene API: no se lee ni se informa")
        assertTrue(motivosDeLaFicha(r).isEmpty())
    }

    @Test
    fun la_lista_vacia_con_motivo_no_dice_sin_consultas() {
        assertEquals("Sin consultas registradas", textoSinConsultasEnLaFicha(motivos = emptyList(), leyendo = false))
        assertEquals("Trayendo las consultas…", textoSinConsultasEnLaFicha(motivos = emptyList(), leyendo = true))
        assertNull(textoSinConsultasEnLaFicha(motivos = listOf("Historia clínica de Pediatría: sin conexión."), leyendo = false))
    }
}
