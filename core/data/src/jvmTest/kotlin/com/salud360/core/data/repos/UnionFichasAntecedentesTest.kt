package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.data.pediatria.CuerpoAntecedentes
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Corrección de la validación de la spec 011 (RF-44, RF-48, RF-59): los antecedentes de pediatría como en la web siguen al
 * paciente que queda cuando se unen dos registros (spec 009): ítems, fichas y avisos para copiar pasan a él, el mismo ítem de la
 * web no queda dos veces, lo pendiente cuenta para la unión y los restos del absorbido se barren. Datos inventados.
 */
class UnionFichasAntecedentesTest {

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-union-fichas", ".db").also { it.delete(); it.deleteOnExit() }
        try {
            runBlocking { bloque(createDatabase(DriverFactory(archivo.absolutePath))) }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun Salud360Db.paciente(id: String) =
        pacientesQueries.upsertPaciente(Paciente(id, "99011010", "ANA", "PRUEBA").toRow(1L, dirty = false))

    private fun ficha(id: String, paciente: String, consulta: String?, remoto: String, origen: String = FichaAntecedente.ORIGEN_WEB,
                      tocados: Set<String> = emptySet()) =
        FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, consulta, "", remoto, 1, origen = origen,
            campos = if (tocados.isEmpty()) emptyMap() else mapOf("qx" to CampoFicha(estado = "si", detalle = "")), tocados = tocados)

    private suspend fun Salud360Db.fichas(paciente: String) = fichasAntecedentesQueries.fichasDePaciente(paciente, "pediatria").lista { it.toModel() }

    @Test
    fun los_items_las_fichas_y_los_avisos_pasan_al_que_queda_y_nuevo_item_no_duplica() = conBase { db ->
        db.paciente("p-a"); db.paciente("p-b")
        db.historiaClinicaQueries.upsertConsulta(Consulta("c-a", "p-a", "m-1", "pediatria", "control", LocalDate(2026, 12, 29), EstadoConsulta.ABIERTA).toRow(1, dirty = false))
        val fq = db.fichasAntecedentesQueries
        fq.upsertFichaAntecedente(ficha("f-app", "p-a", "c-a", "", origen = FichaAntecedente.ORIGEN_APP).toRow(1, dirty = false))
        fq.insertarAviso(AvisoParaCopiar("n1", "p-a", "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Nota", true, 1).toRow())

        PacientesRepository(db).absorber("p-a", "p-b")

        assertEquals(listOf("f-app"), db.fichas("p-b").map { it.id })
        assertEquals(emptyList(), db.fichas("p-a"))
        assertEquals(listOf("n1"), fq.avisosDePaciente("p-b", "pediatria").lista { it.id })
        val consulta = db.historiaClinicaQueries.consultaPorId("c-a").uno { it.toModel() }!!
        val repo = HcRepository(db, mapOf("pediatria" to BackendDeFichas()))
        assertEquals("f-app", repo.crearItem(consulta, "m-1")?.id, "el ítem de esa consulta ya existe: no se crea otro (RF-27)")
        assertEquals(1, db.fichas("p-b").size)
    }

    @Test
    fun el_mismo_item_de_la_web_no_queda_dos_veces_y_gana_el_pendiente() = conBase { db ->
        db.paciente("p-a"); db.paciente("p-b")
        val fq = db.fichasAntecedentesQueries
        fq.upsertFichaAntecedente(ficha("f-a", "p-a", null, "124", tocados = setOf("qx")).toRow(1, dirty = true))
        fq.upsertFichaAntecedente(ficha("f-b", "p-b", null, "124").toRow(1, dirty = false))
        fq.upsertFichaAntecedente(ficha("f-b2", "p-b", null, "125").toRow(1, dirty = false))

        PacientesRepository(db).absorber("p-a", "p-b")

        assertEquals(listOf("f-a", "f-b2"), db.fichas("p-b").map { it.id }.sorted(), "un solo 124, el que tenía cambios sin enviar (RF-48)")
        assertEquals(listOf("f-a"), fq.fichasDirty().lista { it.id })
    }

    @Test
    fun si_las_dos_copias_tienen_cambios_sin_enviar_se_juntan_campo_por_campo_y_en_el_mismo_gana_el_que_queda() = conBase { db ->
        db.paciente("p-a"); db.paciente("p-b")
        val fq = db.fichasAntecedentesQueries
        fun pendiente(id: String, paciente: String, campos: Map<String, CampoFicha>) =
            FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, null, "", "124", 1, origen = FichaAntecedente.ORIGEN_WEB,
                campos = campos, tocados = campos.keys)
        fq.upsertFichaAntecedente(pendiente("f-a", "p-a", mapOf(
            "qx" to CampoFicha(estado = "si", detalle = "Del absorbido"), "alergias" to CampoFicha(estado = "si", detalle = "Polen"),
        )).toRow(1, dirty = true))
        fq.upsertFichaAntecedente(pendiente("f-b", "p-b", mapOf(
            "qx" to CampoFicha(estado = "si", detalle = "Del que queda"), "otro" to CampoFicha(estado = "no", detalle = ""),
        )).toRow(1, dirty = true))

        PacientesRepository(db).absorber("p-a", "p-b")

        val queda = db.fichas("p-b").single()
        assertEquals("f-b", queda.id)
        assertEquals(setOf("qx", "alergias", "otro"), queda.tocados, "no se pierde ningún cambio sin enviar")
        assertEquals("Del que queda", queda.campos["qx"]?.detalle, "el mismo campo: gana el del paciente que queda")
        assertEquals("Polen", queda.campos["alergias"]?.detalle)
        assertEquals(listOf("f-b"), fq.fichasDirty().lista { it.id })
    }

    @Test
    fun lo_pendiente_cuenta_como_dato_de_hc_sin_enviar_y_los_restos_del_absorbido_se_barren() = conBase { db ->
        db.paciente("p-a")
        db.fichasAntecedentesQueries.upsertFichaAntecedente(ficha("f-a", "p-a", null, "", tocados = setOf("qx")).toRow(1, dirty = true))
        assertTrue(db.pacientesQueries.datosDeHcSucios().lista { it }.any { it.paciente_id == "p-a" && it.especialidad == "pediatria" })

        // Un absorbido con una ficha y un aviso que quedaron a su nombre (los escribió después una pantalla vieja).
        db.paciente("p-viejo")
        db.pacientesQueries.upsertPaciente(Paciente("p-viejo", "99011010", "ANA", "PRUEBA").toRow(1L, deleted = true, dirty = false))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("p-viejo", "salud360", "unido_a", "p-a").toRow(1L, dirty = false))
        assertEquals(emptyList(), db.pacientesQueries.absorbidosConRestos().lista { it.paciente_id })
        db.fichasAntecedentesQueries.insertarAviso(AvisoParaCopiar("n1", "p-viejo", "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Nota", true, 1).toRow())
        assertEquals(listOf("p-viejo"), db.pacientesQueries.absorbidosConRestos().lista { it.paciente_id })
        db.fichasAntecedentesQueries.borrarAviso("n1")
        db.fichasAntecedentesQueries.upsertFichaAntecedente(ficha("f-v", "p-viejo", null, "126").toRow(1, dirty = false))
        assertEquals(listOf("p-viejo"), db.pacientesQueries.absorbidosConRestos().lista { it.paciente_id })
    }

    /** Lo mínimo de un backend con el formato nuevo: el repositorio no llama a la red para «Nuevo ítem». */
    private class BackendDeFichas : HcBackend, EnvioDeFichasAntecedentes {
        override val especialidad = "pediatria"
        override suspend fun asegurarConsulta(consulta: Consulta): String? = null
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = Unit
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = Unit
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = emptyMap()
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = Unit
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = null
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = Unit
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = emptyList()
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
        override fun versionDelServidor() = VersionServidor.ACTUALIZADO
        override fun versionVerificadaEnLaSesion() = true
        override fun topesDeAntecedentes(): Map<String, Int> = emptyMap()
        override fun errorDeAntecedentes(consultaLocalId: Id): String? = null
        override suspend fun transicionarPendientesViejos(pacienteId: Id) = Unit
        override suspend fun averiguarVersion(consultaLocalId: Id, remotoId: String) = VersionServidor.ACTUALIZADO
        override suspend fun enviarAntecedentes(remotoId: String, cuerpo: CuerpoAntecedentes) = RespuestaAntecedentes()
        override suspend fun enviarRegistrosConRechazos(remotoId: String, registros: List<RegistroClinico>) = ResultadoRegistros(emptyMap(), emptySet())
    }
}
