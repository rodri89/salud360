package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.HcDesarrolloPaciente
import com.salud360.core.data.network.hc.HcValorDesarrollo
import com.salud360.core.data.pediatria.DesarrolloGuardado
import com.salud360.core.data.pediatria.ValorPendiente
import com.salud360.core.data.pediatria.ValorPrevio
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.SeccionValor
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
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
 * Spec 012, T7: lo que junta `HcRepository` para la tabla de desarrollo madurativo de una consulta de pediatría (registro
 * guardado de su ficha, pendientes de otras consultas del más nuevo al más viejo, previos con fecha), el tramo del primer
 * toque y el error de lectura. Base SQLite temporal, `DesarrolloGuardado` con un almacén en mapa y un backend falso que
 * no habla con la red. Datos inventados.
 */
class HcRepositoryDesarrolloTest {

    private val paciente = "p-1"
    private val ficha = 55L

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    /** Un backend de pediatría que no pide nada y solo informa el error del bloque. */
    private class BackendFalso(var error: String? = null) : HcBackend, LecturaDeDesarrollo {
        var pedidos = 0
        override val especialidad = "pediatria"
        override suspend fun asegurarConsulta(consulta: Consulta): String? { pedidos++; return null }
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) { pedidos++ }
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) { pedidos++ }
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> { pedidos++; return emptyMap() }
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) { pedidos++ }
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? { pedidos++; return null }
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) { pedidos++ }
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? { pedidos++; return null }
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> { pedidos++; return emptyList() }
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) { pedidos++ }
        override fun errorDeDesarrollo(consultaLocalId: Id): String? = error
    }

    private class Escena(val db: Salud360Db, val repo: HcRepository, val guardado: DesarrolloGuardado, val backend: BackendFalso) {
        fun consulta(id: String) = runBlocking { repo.consulta(id)!! }
    }

    private fun conEscena(conFicha: Boolean = true, preparar: suspend (Salud360Db) -> Unit = {}, bloque: suspend (Escena) -> Unit) {
        val archivo = File.createTempFile("salud360-desarrollo-repo", ".db").also { it.delete(); it.deleteOnExit() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                db.pacientesQueries.upsertPaciente(Paciente(paciente, dni = "99012020", nombre = "Prueba", apellido = "T012").toRow(1, dirty = false))
                if (conFicha) db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, "pediatria", HcPediatriaBackend.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(1, dirty = false))
                val hq = db.historiaClinicaQueries
                hq.upsertConsulta(Consulta("c-88", paciente, "m-1", "pediatria", "control", LocalDate(2026, 3, 20), EstadoConsulta.ABIERTA, remotoId = "88").toRow(1, dirty = false))
                hq.upsertConsulta(Consulta("c-80", paciente, "m-1", "pediatria", "control", LocalDate(2025, 12, 20), EstadoConsulta.CERRADA, remotoId = "80").toRow(1, dirty = false))
                hq.upsertConsulta(Consulta("c-nueva", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 1), EstadoConsulta.ABIERTA).toRow(1, dirty = true))
                preparar(db)
                val guardado = DesarrolloGuardado(Almacen(), "http://pediatria.ejemplo.test")
                val backend = BackendFalso()
                bloque(Escena(db, HcRepository(db, mapOf("pediatria" to backend), desarrollo = guardado), guardado, backend))
            }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun valor(db: Salud360Db, consulta: String, campo: String, valor: String, dirty: Boolean) =
        db.historiaClinicaQueries.upsertSeccionValor(SeccionValor(consulta, "desarrollo", campo, valor).toRow(1, dirty = dirty))

    @Test
    fun con_registro_guardado_junta_el_registro_los_pendientes_y_los_previos() = conEscena(preparar = { db ->
        valor(db, "c-nueva", "dm_70", "1", dirty = true)
        valor(db, "c-80", "dm_71", "0", dirty = true)
        valor(db, "c-80", "dm_75", "1", dirty = false)
        valor(db, "c-88", "dm_93", "1", dirty = true) // de la consulta que se mira: no es pendiente de otra
    }) { e ->
        e.guardado.guardarBloque(ficha, e.guardado.numeroDePedido(), HcDesarrolloPaciente(1, mapOf("dm_105" to HcValorDesarrollo("1", "80", "2025-12-20")), mapOf("88" to 9)))
        val entrada = e.repo.observarEntradaDesarrollo(e.consulta("c-88"), "desarrollo").first()
        assertTrue(entrada.registro!!.conBloque)
        assertEquals(setOf("dm_105"), entrada.registro!!.valores.keys)
        assertEquals(
            listOf(ValorPendiente("dm_70", "1", "c-nueva", null, LocalDate(2026, 12, 1)), ValorPendiente("dm_71", "0", "c-80", "80", LocalDate(2025, 12, 20))),
            entrada.pendientes, "del más nuevo al más viejo; sin id de la web, null",
        )
        assertEquals(setOf("dm_70", "dm_71", "dm_75"), entrada.previos.map { it.clave }.toSet())
        assertEquals(ValorPrevio("dm_75", "1", "c-80", LocalDate(2025, 12, 20)), entrada.previos.single { it.clave == "dm_75" })
        assertEquals(0, e.backend.pedidos, "no llama a la red")
    }

    @Test
    fun sin_registro_guardado_o_sin_ficha_vinculada_no_hay_registro() {
        conEscena { e -> assertNull(e.repo.observarEntradaDesarrollo(e.consulta("c-88"), "desarrollo").first().registro) }
        conEscena(conFicha = false) { e ->
            assertNull(e.repo.observarEntradaDesarrollo(e.consulta("c-88"), "desarrollo").first().registro)
            assertFalse(e.repo.guardarTramoPrimerToque(e.consulta("c-88"), 9), "sin ficha no se puede guardar el primer toque")
        }
    }

    @Test
    fun el_registro_se_actualiza_cuando_llega_un_bloque() = conEscena { e ->
        val flujo = e.repo.observarEntradaDesarrollo(e.consulta("c-88"), "desarrollo")
        assertNull(flujo.first().registro)
        e.guardado.guardarBloque(ficha, e.guardado.numeroDePedido(), HcDesarrolloPaciente(1, emptyMap(), emptyMap()))
        assertTrue(flujo.first().registro!!.conBloque)
    }

    @Test
    fun el_tramo_del_primer_toque_se_guarda_una_vez_por_consulta() = conEscena { e ->
        assertTrue(e.repo.guardarTramoPrimerToque(e.consulta("c-88"), 9))
        assertFalse(e.repo.guardarTramoPrimerToque(e.consulta("c-88"), 12), "manda el primero")
        assertTrue(e.repo.guardarTramoPrimerToque(e.consulta("c-nueva"), 6), "otra consulta tiene el suyo")
        assertEquals(mapOf("c-88" to 9, "c-nueva" to 6), e.guardado.leer(ficha)!!.tramoPrimerToque)
        assertEquals(emptyList(), e.db.historiaClinicaQueries.seccionValoresDirty().lista { it.campo }, "guardar el tramo no deja nada pendiente")
    }

    @Test
    fun el_error_de_lectura_sale_del_backend_y_las_demas_hc_no_tienen() = conEscena(preparar = { db ->
        db.historiaClinicaQueries.upsertConsulta(Consulta("c-clinica", paciente, "m-1", "clinica", "consulta", LocalDate(2026, 3, 20), EstadoConsulta.ABIERTA).toRow(1, dirty = false))
    }) { e ->
        assertNull(e.repo.errorDeDesarrollo(e.consulta("c-88")))
        e.backend.error = "No se pudo leer el desarrollo madurativo"
        assertEquals("No se pudo leer el desarrollo madurativo", e.repo.errorDeDesarrollo(e.consulta("c-88")))
        assertNull(e.repo.errorDeDesarrollo(e.consulta("c-clinica")), "RF: las demás HC no cambian")
        assertNull(e.repo.observarEntradaDesarrollo(e.consulta("c-clinica"), "desarrollo").first().registro)
    }
}
