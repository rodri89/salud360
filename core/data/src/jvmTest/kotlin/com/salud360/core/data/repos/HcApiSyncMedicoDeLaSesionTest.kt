package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Spec 008 (T11, RF-25, RF-29): la cola de pediatría ([HcApiSync]) solo envía las consultas del médico de la sesión; lo del otro
 * médico (o sin sesión) queda `dirty`, tal cual, y sale cuando vuelve a entrar su médico. Base temporal; datos inventados.
 */
class HcApiSyncMedicoDeLaSesionTest {
    private class BackendFalso : HcBackend {
        override val especialidad = "pediatria"
        val enviadas = mutableListOf<Id>()
        override suspend fun asegurarConsulta(consulta: Consulta): String? = "R-${consulta.id}"
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = Unit
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = Unit
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = emptyMap()
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) { enviadas += consulta.id }
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = null
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = Unit
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = emptyList()
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-hcapisync-medico", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try { bloque(Salud360Db(driver)) } finally { driver.close() }
            }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun Salud360Db.consulta(id: Id, medicoId: Id) = historiaClinicaQueries.upsertConsulta(
        Consulta(id, "p1", medicoId, "pediatria", "consulta", LocalDate(2026, 12, 5), EstadoConsulta.CERRADA).toRow(1, dirty = true),
    )

    @Test
    fun solo_salen_las_consultas_del_medico_de_la_sesion() = conBase { db ->
        db.consulta("c-a", "m-a")
        db.consulta("c-b", "m-b")
        val backend = BackendFalso()
        var sesion: Id? = "m-b"
        val sync = HcApiSync(db, mapOf("pediatria" to backend), null, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), medicoDeLaSesion = { sesion })

        sync.empujarTodo()
        assertEquals(listOf("c-b"), backend.enviadas)
        assertEquals(listOf("c-a"), db.historiaClinicaQueries.consultasDirty().lista { it.id }, "lo de A queda tal cual")

        sesion = null
        sync.empujarYa("c-a")
        assertEquals(listOf("c-b"), backend.enviadas, "sin sesión no sale nada")
        assertEquals(true, sync.enviarYa("c-a"), "«Guardar» tampoco lo manda: queda sin enviar")
        assertEquals(listOf("c-b"), backend.enviadas)

        sesion = "m-a"
        sync.empujarTodo()
        assertEquals(listOf("c-b", "c-a"), backend.enviadas, "vuelve A y sale")
        assertTrue(db.historiaClinicaQueries.consultasDirty().lista { it.id }.isEmpty())
    }
}
