package com.salud360.core.data.repos

import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.data.sync.SyncAdapters
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Spec 101 RNF-2 (T7): nada de lo cargado en las cinco secciones de odontología puede salir del dispositivo. Se carga de todo
 * (altas, cambios, ediciones de filas —T18— y bajas) con consultas abiertas como lo hace la app, y se comprueba que:
 * - el motor viejo (`SyncEngine`, por `SyncAdapters.todos`) no tiene nada para mandar;
 * - no hay filas `dirty` de odontología en `paciente_extra`, `registro_clinico` ni `archivo`;
 * - `HcApiSync.empujarTodo()` no llama a ningún backend (uno falso de pediatría falla y anota si lo llaman).
 *
 * La cabecera de la consulta sí queda `dirty` (como en todas las HC): es el riesgo conocido que resuelve la spec 103 (Q4).
 * Base SQLite real y datos inventados.
 */
class OdontologiaSinEnvioTest {
    private val paciente = "p-99000301"
    private val medicoA = "m-99000301"
    private val medicoB = "m-99000302"
    private val hoy = LocalDate.parse("2026-11-19")
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)

    /** Backend de pediatría que nadie debería llamar: anota la llamada y falla. */
    private class BackendQueNoSeLlama : HcBackend {
        override val especialidad = "pediatria"
        override val soloLectura = false
        val llamadas = mutableListOf<String>()

        private fun llamado(que: String): Nothing {
            llamadas += que
            error("no se esperaba ninguna llamada al backend ($que)")
        }

        override suspend fun asegurarConsulta(consulta: Consulta): String? = llamado("asegurarConsulta ${consulta.especialidad}")
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = llamado("enviarSecciones")
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = llamado("enviarExamen")
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = llamado("enviarRegistros")
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = llamado("enviarEstado")
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = llamado("subirArchivo")
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = llamado("borrarArchivo")
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = llamado("bajarArchivo")
        override suspend fun guardarLicencia(licencia: Licencia): Boolean = llamado("guardarLicencia")
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = llamado("traerConsultas")
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = llamado("traerConsulta")
    }

    private fun conBase(bloque: suspend (Salud360Db, ArchivoStore) -> Unit) {
        val archivo = File.createTempFile("salud360-odontologia-sin-envio", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-sin-envio", "").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver), ArchivoStore(adjuntos.absolutePath))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    /** Carga de todo en las cinco secciones, desde consultas de dos médicos abiertas como lo hace la app. */
    private suspend fun cargarDeTodo(db: Salud360Db, archivos: ArchivoStore): List<Id> {
        val hc = HcRepository(db)
        val repo = OdontologiaRepository(db, archivos)
        val c1 = hc.abrirConsulta(paciente, medicoA, OdontologiaRepository.ESPECIALIDAD, "consulta", hoy, "").id
        val c2 = hc.abrirConsulta(paciente, medicoB, OdontologiaRepository.ESPECIALIDAD, "consulta", hoy, "").id

        repo.guardarAlerta(paciente, c1, AlertaMedica(alerta = true, descripcion = "Alergia inventada"))
        repo.guardarAlerta(paciente, c2, AlertaMedica(alerta = false, descripcion = "Alergia inventada"))
        repo.guardarOdontograma(paciente, c1, OdontogramaPaciente(tiempoEstimado = "12 meses").cambiarPieza(16) { it.tocarCara(Cara.CENTRO) })
        repo.guardarOdontograma(paciente, c2, OdontogramaPaciente().cambiarPieza(55) { it.pulsacionLargaCentro().tocarNumero() })

        val p1 = repo.agregarTrabajoPlan(paciente, c1, hoy, "Limpieza")
        val p2 = repo.agregarTrabajoPlan(paciente, c2, hoy, "Conducto")
        repo.cambiarFechaPlan(p1.id, LocalDate.parse("2026-12-01"))
        repo.marcarCompletado(p2.id, true)
        repo.eliminarTrabajoPlan(p1.id)
        // Edición de filas (T18, 2026-11-20): también queda solo en el dispositivo.
        repo.editarTextoPlan(p2.id, "Conducto y corona")

        val t1 = repo.agregarTrabajoRealizado(paciente, c1, hoy, "Extracción", debe = 1000, haber = 0)
        val t2 = repo.agregarTrabajoRealizado(paciente, c2, hoy, "Pago", debe = 0, haber = 400)
        repo.eliminarTrabajoRealizado(t1.id)
        repo.editarTrabajoRealizado(t2.id, LocalDate.parse("2026-11-18"), "Pago en efectivo", debe = 0, haber = 500)

        val r1 = repo.agregarRadiografia(paciente, c1, "Panorámica", "inventada", "pano.jpg", jpeg, hoy).getOrThrow()
        repo.agregarRadiografia(paciente, c2, "Periapical", "", "peri.jpg", jpeg, hoy).getOrThrow()
        repo.eliminarRadiografia(r1.id)
        return listOf(c1, c2)
    }

    @Test
    fun el_motor_viejo_no_tiene_nada_para_mandar() = conBase { db, archivos ->
        cargarDeTodo(db, archivos)
        val cambios = SyncAdapters.todos(db).flatMap { it.dirty() }
        assertTrue(cambios.isEmpty(), "SyncEngine mandaría: ${cambios.map { "${it.tabla}/${it.registroId}" }}")
    }

    @Test
    fun no_hay_filas_dirty_de_odontologia() = conBase { db, archivos ->
        cargarDeTodo(db, archivos)
        val extras = db.pacientesQueries.pacienteExtrasDirty().lista { it }.filter { it.especialidad == OdontologiaRepository.ESPECIALIDAD }
        assertTrue(extras.isEmpty(), "paciente_extra dirty: $extras")
        assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it }.isEmpty(), "ni de ninguna otra especialidad")

        val hq = db.historiaClinicaQueries
        val registros = hq.registrosDirty().lista { it }.filter { it.especialidad == OdontologiaRepository.ESPECIALIDAD }
        assertTrue(registros.isEmpty(), "registro_clinico dirty: ${registros.map { it.id }}")
        val archivosSucios = hq.archivosDirty().lista { it }.filter { it.paciente_id == paciente }
        assertTrue(archivosSucios.isEmpty(), "archivo dirty: ${archivosSucios.map { it.id }}")

        // Que la carga existió de verdad (y no que el test pasa porque no se guardó nada).
        val todos = hq.archivosDePacienteTodos(paciente).lista { it }
        assertEquals(2, todos.size)
        val repo = OdontologiaRepository(db, archivos)
        assertEquals(listOf("Conducto y corona"), repo.plan(paciente).map { it.texto }, "la edición del plan se guardó")
        assertEquals(listOf("Pago en efectivo"), repo.trabajosRealizados(paciente).map { it.trabajo.texto }, "y la del trabajo realizado")
    }

    @Test
    fun empujar_todo_no_llama_a_ningun_backend() = conBase { db, archivos ->
        val consultas = cargarDeTodo(db, archivos)
        val hq = db.historiaClinicaQueries
        // El riesgo conocido (Q4): la cabecera de la consulta queda dirty, como en todas las HC; sin backend no sale.
        assertEquals(consultas.toSet(), hq.consultasDirty().lista { it.id }.toSet())

        val backend = BackendQueNoSeLlama()
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        try {
            val sync = HcApiSync(db, mapOf(backend.especialidad to backend), archivos, scope)
            sync.empujarTodo()
            withTimeout(30_000) { while (job.children.any { it.isActive }) delay(20) }
            assertEquals(emptyList(), backend.llamadas, "no tiene que llamar al backend")
            assertEquals(consultas.toSet(), hq.consultasDirty().lista { it.id }.toSet(), "y no toca nada")
            assertTrue(hq.registrosDirty().lista { it.id }.isEmpty())
            assertTrue(hq.archivosDirty().lista { it.id }.isEmpty())
        } finally {
            scope.cancel()
        }
    }
}
