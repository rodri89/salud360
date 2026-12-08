package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.ExamenFisico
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
 * Pediatría, consulta «Enfermedad»: el examen físico muestra solo el texto, pero las medidas que ya tenía (cargadas antes en la app o
 * venidas de la web) no se borran. Lo que hace la pantalla al escribir la nota —el examen guardado con la nota cambiada— se guarda en el
 * dispositivo y viaja a pediatría con las medidas de antes, nunca con vacíos. Base temporal y backend falso; datos inventados.
 */
class HcPediatriaExamenOcultoTest {
    private class BackendFalso : HcBackend {
        override val especialidad = "pediatria"
        val examenes = mutableListOf<Map<String, String>>()
        override suspend fun asegurarConsulta(consulta: Consulta): String? = "R-${consulta.id}"
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = Unit
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) { examenes += campos }
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = emptyMap()
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = Unit
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = null
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = Unit
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = emptyList()
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-examen-oculto", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try { bloque(Salud360Db(driver)) } finally { driver.close() }
            }
        } finally {
            archivo.delete()
        }
    }

    private val medidas = ExamenFisico(
        "c1", peso = "12.5", pesoPercentil = "P50", talla = "0.9", tallaPercentil = "P25", imc = "15.43", imcPercentil = "P75",
        perimetroCefalico = "48", perimetroCefalicoPercentil = "P50", tensionArterial = "90/60", ipd = "20", nota = "",
    )

    @Test
    fun escribir_la_nota_conserva_las_medidas_ocultas_en_la_base_y_en_el_envio() = conBase { db ->
        val hq = db.historiaClinicaQueries
        hq.upsertConsulta(Consulta("c1", "p1", "m1", "pediatria", "enfermedad", LocalDate(2026, 12, 5), EstadoConsulta.ABIERTA).toRow(1, dirty = false))
        hq.upsertExamenFisico(medidas.toRow(1, dirty = false)) // como venido de la web
        val backend = BackendFalso()
        val hc = HcRepository(db, mapOf("pediatria" to backend))

        // La pantalla: el examen guardado, con la nota que escribe el médico.
        val enPantalla = hq.examenFisicoDeConsulta("c1").lista { it.toModel() }.single()
        assertTrue(hc.guardarExamenFisico(enPantalla.copy(nota = "Faringe congestiva")))

        val guardado = hq.examenFisicoDeConsulta("c1").lista { it.toModel() }.single()
        assertEquals(medidas.copy(nota = "Faringe congestiva"), guardado, "las medidas siguen en el dispositivo")

        HcApiSync(db, mapOf("pediatria" to backend), null, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), medicoDeLaSesion = { "m1" })
            .empujarTodo()

        assertEquals(
            listOf(HcPediatriaBackend.aCampos(medidas.copy(nota = "Faringe congestiva"))),
            backend.examenes,
            "viajan las medidas de antes, no vacíos",
        )
        assertEquals("12.5", backend.examenes.single()["peso"])
        assertEquals("P50", backend.examenes.single()["peso_percentil"])
    }
}
