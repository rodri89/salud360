package com.salud360.core.data.repos

import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.PREFIJO_REEMPLAZO
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Bug del 2026-12-05: abrir «Nueva consulta» en odontología mostraba las secciones y, cuando el motor confirmaba el alta (la `odp-c…`
 * pasa a `odw-c…` y la local queda borrada), la pantalla se quedaba con la carga. La consulta abierta sigue a su reemplazo.
 */
class ConsultaVigenteTest {
    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-consulta-vigente", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try { bloque(Salud360Db(driver)) } finally { driver.close() }
            }
        } finally {
            archivo.delete()
        }
    }

    private val fecha = LocalDate(2026, 12, 5)

    @Test
    fun la_consulta_nueva_confirmada_sigue_viendose_con_su_id_de_la_web() = conBase { db ->
        val hq = db.historiaClinicaQueries
        val odp = Consulta("odp-c1", "p1", "m1", "odontologia", "odo_general", fecha, EstadoConsulta.CERRADA)
        hq.upsertConsulta(odp.toRow(1, dirty = false))
        val repo = HcRepository(db, emptyMap())
        assertEquals("odp-c1", repo.observarConsultaVigente("odp-c1").first()?.id)
        // Lo que hace el motor al confirmar el alta.
        hq.upsertConsulta(odp.copy(id = "odw-c45", remotoId = "45").toRow(2, dirty = false))
        hq.upsertConsulta(odp.toRow(2, deleted = true, dirty = false))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("p1", "odontologia", PREFIJO_REEMPLAZO + "odp-c1", "odw-c45").toRow(2, dirty = false))
        assertEquals("odw-c45", repo.observarConsultaVigente("odp-c1").first()?.id)
        assertEquals("odw-c45", repo.consultaVigente("odp-c1")?.id)
    }

    @Test
    fun las_demas_consultas_como_siempre() = conBase { db ->
        val repo = HcRepository(db, emptyMap())
        db.historiaClinicaQueries.upsertConsulta(Consulta("c9", "p1", "m1", "pediatria", "control", fecha).toRow(1))
        assertEquals("c9", repo.observarConsultaVigente("c9").first()?.id)
        assertEquals(null, repo.observarConsultaVigente("no-existe").first())
    }
}
