package com.salud360.core.data.repos

import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.ConsultaOdontologiaWebDto
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.HistoriaOdontologiaDto
import com.salud360.core.data.network.hc.OdontogramaWebDto
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.network.hc.PaginaCartera
import com.salud360.core.data.network.hc.PerfilOdontologiaDto
import com.salud360.core.data.network.hc.PlanWebDto
import com.salud360.core.data.network.hc.RadiografiaWebDto
import com.salud360.core.data.network.hc.TrabajoWebDto
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.data.sync.SyncAdapters
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.Paciente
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Spec 101 RNF-2 (T7): nada de lo cargado en las cinco secciones de odontología puede salir del dispositivo. Se carga de todo
 * (altas, cambios, ediciones de filas —T18— y bajas) con consultas abiertas como lo hace la app, y se comprueba que:
 * - el motor viejo (`SyncEngine`, por `SyncAdapters.todos`) no tiene nada para mandar;
 * - no hay filas `dirty` de odontología en `paciente_extra`, `registro_clinico` ni `archivo`;
 * - `HcApiSync.empujarTodo()` no llama a ningún backend (uno falso de pediatría falla y anota si lo llaman).
 *
 * Spec 102 (T12): con el backend de odontología (de solo lectura) leyendo de la web, sigue sin salir nada —ni lo traído ni el
 * vínculo ni los datos completados del paciente— y lo cargado en el dispositivo con la 101 queda idéntico.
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

    // ------------------------------------------------------------------
    // Spec 102 (T12, RF-29b, RF-51, RF-64): con el backend de odontología registrado, leer de la web no deja nada para mandar
    // ------------------------------------------------------------------

    /** La API de odontología falsa: cartera de una ficha con el DNI del paciente y su historia; anota cada pedido. */
    private class OdontologiaFalsa : OdontologiaApi {
        val pedidos = mutableListOf<String>()
        var perfil = PerfilOdontologiaDto()
        override suspend fun perfil(): PerfilOdontologiaDto { pedidos += "perfil"; return perfil }
        override suspend fun pagina(desde: Int, limite: Int): PaginaCartera {
            pedidos += "pagina"
            return PaginaCartera(listOf(HcPacienteFicha(id = 7, nombre = "Ana", apellido = "Prueba", dni = DNI, sexo = "F", telefono = "111")), false)
        }
        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> { pedidos += "dni"; return emptyList() }
        override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto {
            pedidos += "historia"
            return HistoriaOdontologiaDto(
                pacienteId = pacienteWebId,
                alerta = AlertaWebDto(id = 1, alerta = "si", alertaDescripcion = "inventada"),
                odontograma = OdontogramaWebDto(id = 1, tiempoEstimado = "2 meses"),
                planTratamiento = listOf(PlanWebDto(id = 5, trabajoRealizar = "Limpieza", fecha = "2026-06-05")),
                trabajoRealizado = listOf(TrabajoWebDto(id = 26, fecha = "2025-10-14", trabajoRealizado = "Consulta", debe = "1500.50", haber = "0.00")),
                radiografias = listOf(RadiografiaWebDto(id = 9001, titulo = "Placa", nombreOriginal = "placa.png", esImagen = true)),
                consultas = listOf(ConsultaOdontologiaWebDto(id = 42, estado = "en_curso", activo = 2, fecha = "2026-11-20")),
            )
        }
        override suspend fun archivo(radiografiaWebId: Long): ByteArray { pedidos += "archivo"; return byteArrayOf(1) }
    }

    /** Lo de la 101 del paciente tal como está en la base (filas enteras, con `updated_at`), sin lo traído de la web. */
    private suspend fun loDelDispositivo(db: Salud360Db): List<Any> {
        val hq = db.historiaClinicaQueries
        return hq.registrosDePacienteTodos(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it }.filter { !it.id.startsWith("odw-") } +
            hq.archivosDePacienteTodos(paciente).lista { it }.filter { !it.id.startsWith("odw-") } +
            hq.consultasDePaciente(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it }.filter { !it.id.startsWith("odw-") }
    }

    private suspend fun leerDeLaWeb(db: Salud360Db, api: OdontologiaFalsa): OdontologiaBackend {
        db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = DNI, nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        val pacientes = PacientesHcRepository(
            db, PacientesHcApis(mapOf(OdontologiaRepository.ESPECIALIDAD to PacientesOdontologiaApi(api))), emptyMap(),
            estrategias = mapOf(OdontologiaRepository.ESPECIALIDAD to EstrategiaCartera.POR_DNI),
        )
        val backend = OdontologiaBackend(db, api, pacientes)
        // La cartera vincula al paciente de la app por DNI y completa sus vacíos; después se lee su historia.
        assertEquals(1, backend.traerPacientes(medicoA))
        backend.traerConsultas(paciente, medicoA)
        return backend
    }

    @Test
    fun leer_de_la_web_con_el_backend_registrado_no_deja_nada_para_mandar() = conBase { db, archivos ->
        cargarDeTodo(db, archivos)
        val api = OdontologiaFalsa()
        leerDeLaWeb(db, api)
        assertEquals(listOf("pagina", "historia"), api.pedidos)
        // Se leyó de verdad.
        assertTrue(db.historiaClinicaQueries.registroPorId("odw-t26").uno { it } != null)

        val cambios = SyncAdapters.todos(db).flatMap { it.dirty() }
        assertTrue(cambios.isEmpty(), "SyncEngine mandaría: ${cambios.map { "${it.tabla}/${it.registroId}" }}")
        val hq = db.historiaClinicaQueries
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty(), "registro_clinico dirty")
        assertTrue(hq.archivosDirty().lista { it.id }.isEmpty(), "archivo dirty")
        assertTrue(hq.consultasDirty().lista { it.id }.none { it.startsWith("odw-") }, "consulta de la web dirty")
        assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it }.isEmpty(), "paciente_extra dirty (vínculo, marcas)")
        assertTrue(db.pacientesQueries.pacientesDirty().lista { it.id }.isEmpty(), "paciente dirty (completado desde la cartera)")
        assertTrue(db.pacientesQueries.medicoPacientesDirty().lista { it }.isEmpty(), "medico_paciente dirty")
    }

    @Test
    fun leer_de_la_web_no_cambia_nada_de_lo_cargado_en_el_dispositivo() = conBase { db, archivos ->
        cargarDeTodo(db, archivos)
        val antes = loDelDispositivo(db)
        assertTrue(antes.isNotEmpty())
        val repo = OdontologiaRepository(db, archivos)
        val alertaAntes = repo.alerta(paciente)
        val planAntes = repo.plan(paciente)
        val trabajosAntes = repo.trabajosRealizados(paciente)
        val radiografiasAntes = repo.radiografias(paciente).map { it.id }

        leerDeLaWeb(db, OdontologiaFalsa())

        assertEquals(antes, loDelDispositivo(db), "las filas de la 101 quedan idénticas (incluido updated_at)")
        assertEquals(alertaAntes, repo.alerta(paciente))
        assertEquals(planAntes.map { it.id }, repo.plan(paciente).filter { !it.id.startsWith("odw-") }.map { it.id })
        assertEquals(trabajosAntes.map { it.trabajo.id }, repo.trabajosRealizados(paciente).map { it.trabajo.id }.filter { !it.startsWith("odw-") })
        assertTrue(repo.radiografias(paciente).map { it.id }.containsAll(radiografiasAntes))
    }

    @Test
    fun empujar_todo_con_el_backend_de_odontologia_no_le_pide_nada() = conBase { db, archivos ->
        val consultas = cargarDeTodo(db, archivos)
        val api = OdontologiaFalsa()
        val odontologia = leerDeLaWeb(db, api)
        val pedidosAntes = api.pedidos.toList()
        val hq = db.historiaClinicaQueries
        val suciasAntes = hq.consultasDirty().lista { it.id }.toSet()
        // Q4 de la 101: siguen sucias solo las cabeceras de las consultas del dispositivo.
        assertEquals(consultas.toSet(), suciasAntes)

        val pediatria = BackendQueNoSeLlama()
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        try {
            val sync = HcApiSync(
                db, mapOf(pediatria.especialidad to pediatria, OdontologiaRepository.ESPECIALIDAD to odontologia), archivos, scope,
            )
            sync.empujarTodo()
            withTimeout(30_000) { while (job.children.any { it.isActive }) delay(20) }
            assertEquals(pedidosAntes, api.pedidos, "HcApiSync no le pide nada a odontología (ni enviar ni bajar)")
            assertEquals(emptyList(), pediatria.llamadas)
            assertEquals(suciasAntes, hq.consultasDirty().lista { it.id }.toSet())
            assertTrue(hq.registrosDirty().lista { it.id }.isEmpty())
            assertTrue(hq.archivosDirty().lista { it.id }.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    // ------------------------------------------------------------------
    // Spec 104 (RNF-6, RF-13, RF-50): con la escritura encendida, lo de la 101 sigue sin salir por ningún lado
    // ------------------------------------------------------------------

    @Test
    fun con_la_escritura_encendida_nada_de_la_101_sale_ni_entra_en_la_cola() = conBase { db, archivos ->
        val consultas = cargarDeTodo(db, archivos)
        val api = OdontologiaFalsa().apply {
            perfil = PerfilOdontologiaDto(
                licencia = com.salud360.core.data.network.hc.HcLicenciaPropia(vence = "2027-01-31", avisoDesde = "2027-01-01"),
                seccionesEscritura = com.salud360.core.data.odontologia.SECCIONES_ESCRITURA,
            )
        }
        db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = DNI, nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        val pacientes = PacientesHcRepository(
            db, PacientesHcApis(mapOf(OdontologiaRepository.ESPECIALIDAD to PacientesOdontologiaApi(api))), emptyMap(),
            estrategias = mapOf(OdontologiaRepository.ESPECIALIDAD to EstrategiaCartera.POR_DNI),
        )
        val cola = com.salud360.core.data.odontologia.ColaOdontologia(db)
        val escritura = EscrituraOdontologiaQueNoSeLlama()
        val odontologia = OdontologiaBackend(db, api, pacientes, escritura = escritura, cola = cola)
        odontologia.licenciaDelServidor()
        assertFalse(odontologia.soloLectura, "las cinco secciones escriben")
        assertTrue(odontologia.envioPropio)
        odontologia.traerPacientes(medicoA)
        odontologia.traerConsultas(paciente, medicoA)

        val hq = db.historiaClinicaQueries
        val suciasAntes = hq.consultasDirty().lista { it.id }.toSet()
        assertEquals(consultas.toSet(), suciasAntes, "las cabeceras de la 101 siguen dirty, como estaban")
        val pediatria = BackendQueNoSeLlama()
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        try {
            val sync = HcApiSync(db, mapOf(pediatria.especialidad to pediatria, OdontologiaRepository.ESPECIALIDAD to odontologia), archivos, scope)
            sync.empujarTodo()
            withTimeout(30_000) { while (job.children.any { it.isActive }) delay(20) }
        } finally {
            scope.cancel()
        }
        assertEquals(emptyList(), escritura.llamadas, "HcApiSync no escribe en la web de odontología")
        assertEquals(emptyList(), pediatria.llamadas)
        assertEquals(suciasAntes, hq.consultasDirty().lista { it.id }.toSet(), "ni toca las cabeceras")
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty())
        assertTrue(cola.pacientesConEnvios().isEmpty(), "nada de la 101 entra en la cola de envío")
        val cambios = SyncAdapters.todos(db).flatMap { it.dirty() }.filter { it.tabla != "consultas" }
        assertTrue(cambios.isEmpty(), "SyncEngine mandaría: ${cambios.map { "${it.tabla}/${it.registroId}" }}")
    }

    private companion object {
        const val DNI = "30111222"
    }
}
