package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.CLAVE_NOTA_PERFIL4
import com.salud360.core.data.hcgeneral.notaPerfil4
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.pediatria.CambioDeCampo
import com.salud360.core.data.pediatria.EstadoCasilla
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011 (RF-60): los antecedentes de las demás HC siguen exactamente como antes. La HC general (casillas, nota común y la nota
 * del perfil 4 que llega de la web) y una HC declarativa con API (que manda sus antecedentes como sección `antecedentes_<categoria>`
 * con "<tilde>|<detalle>") usan la tabla `antecedente` de siempre: nada pasa a `ficha_antecedente`, no hay «Nuevo ítem», ni versión,
 * ni avisos, y cerrar la consulta no descarta nada. Base SQLite temporal y backends falsos. Datos inventados.
 */
class AntecedentesOtrasHcSinCambiosTest {

    /** Una HC declarativa con API propia, sin el formato nuevo de pediatría: el motor de siempre. */
    private class BackendDeclarativo(override val especialidad: String) : HcBackend {
        val secciones = mutableListOf<Map<String, Map<String, String>>>()
        override suspend fun asegurarConsulta(consulta: Consulta): String = "70"
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) { this.secciones += secciones }
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = Unit
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = emptyMap()
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = Unit
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = null
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = Unit
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = emptyList()
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-otras-hc", ".db").also { it.delete(); it.deleteOnExit() }
        try {
            runBlocking { bloque(createDatabase(DriverFactory(archivo.absolutePath))) }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun consulta(db: Salud360Db, id: String, especialidad: String): Consulta {
        val c = Consulta(id, "p-1", "m-1", especialidad, "consulta", LocalDate(2026, 12, 29), EstadoConsulta.ABIERTA)
        db.historiaClinicaQueries.upsertConsulta(c.toRow(1, dirty = false))
        return c
    }

    private suspend fun antecedentes(db: Salud360Db, especialidad: String): List<Antecedente> =
        db.historiaClinicaQueries.antecedentesDirty().lista { it.toModel() }.filter { it.especialidad == especialidad }

    @Test
    fun la_hc_general_sigue_con_sus_casillas_la_nota_comun_y_la_nota_del_perfil_4() = conBase { db ->
        val repo = HcRepository(db, mapOf("cardiologia" to BackendDeclarativo("cardiologia")))
        val c = consulta(db, "c-gen", "clinica")
        // La nota del perfil 4 llega de la web (lectura de la HC general): solo para leer, no se escribe desde la app.
        db.historiaClinicaQueries.upsertAntecedente(
            Antecedente("hcc-a-1", "p-1", "clinica", "familiares", CLAVE_NOTA_PERFIL4, true, "Nota del perfil 4", null).toRow(1, dirty = false),
        )
        assertTrue(repo.guardarAntecedente("p-1", "clinica", "personales", "alergias", true, "Penicilina", c.id))
        assertTrue(repo.guardarAntecedente("p-1", "clinica", "familiares", "nota", true, "Nota común", c.id))
        assertFalse(repo.guardarAntecedente("p-1", "clinica", "familiares", CLAVE_NOTA_PERFIL4, true, "Pisada", c.id), "la del perfil 4 es de la web")

        val todos = repo.observarAntecedentes("p-1", "clinica").first()
        assertEquals("Penicilina", todos.single { it.clave == "alergias" }.detalle)
        assertEquals("Nota común", todos.single { it.clave == "nota" }.detalle)
        assertEquals("Nota del perfil 4", notaPerfil4(todos))
        assertEquals(setOf("alergias", "nota"), antecedentes(db, "clinica").map { it.clave }.toSet(), "pendientes como siempre")

        assertNothingNew(db, repo, c)
        repo.cerrarConsulta(c.id)
        assertEquals(3, repo.observarAntecedentes("p-1", "clinica").first().size, "cerrar no descarta antecedentes")
    }

    @Test
    fun una_hc_declarativa_con_api_manda_sus_antecedentes_como_siempre() = conBase { db ->
        val backend = BackendDeclarativo("cardiologia")
        val repo = HcRepository(db, mapOf("cardiologia" to backend))
        val sync = HcApiSync(db, mapOf("cardiologia" to backend))
        val c = consulta(db, "c-dec", "cardiologia")
        repo.guardarAntecedente("p-1", "cardiologia", "personales", "hta", true, "Desde 2020", c.id)
        repo.guardarAntecedente("p-1", "cardiologia", "personales", "dbt", false, "", c.id)
        repo.guardarAntecedente("p-1", "cardiologia", "familiares", "nota", true, "Padre infartado", c.id)
        assertNothingNew(db, repo, c)

        sync.enviarYa(c.id)
        assertEquals(
            mapOf(
                "antecedentes_personales" to mapOf("hta" to "1|Desde 2020", "dbt" to "0|"),
                "antecedentes_familiares" to mapOf("nota" to "1|Padre infartado"),
            ),
            backend.secciones.single(),
            "una sección por categoría con \"<tilde>|<detalle>\", como antes",
        )
        assertEquals(emptyList(), antecedentes(db, "cardiologia"), "enviados: ya no quedan pendientes")
    }

    /** Lo de la spec 011 no aparece en esa HC: ni fichas, ni ítems, ni versión, ni avisos, ni topes. */
    private suspend fun assertNothingNew(db: Salud360Db, repo: HcRepository, c: Consulta) {
        assertNull(repo.versionDeAntecedentes(c.especialidad))
        assertEquals(emptyMap(), repo.topesDeAntecedentes(c.especialidad))
        assertNull(repo.errorDeAntecedentes(c.especialidad, c.id))
        assertNull(repo.crearItem(c, "m-1"))
        assertFalse(repo.guardarCampoItem(c, "m-1", "alergias", CambioDeCampo.Estado(EstadoCasilla.SI)))
        assertFalse(repo.guardarCampoFamiliares(c, "m-1", "hta", CambioDeCampo.Estado(EstadoCasilla.SI)))
        assertEquals(emptyList(), repo.observarFichasAntecedentes(c.pacienteId, c.especialidad).first())
        assertEquals(emptyList(), repo.observarAvisosParaCopiar(c.pacienteId, c.especialidad).first())
        assertEquals(emptyList(), db.fichasAntecedentesQueries.fichasDirty().lista { it.id })
    }
}
