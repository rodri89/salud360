package com.salud360.core.data.repos

import com.salud360.core.data.AppConfig
import com.salud360.core.data.dataModule
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import app.cash.sqldelight.async.coroutines.await
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 101 RF-6, RF-7, RF-12, RF-13 y RF-38 (T5): la alerta médica y el odontograma de odontología son **una fila de registro
 * por paciente** (D1), en el dispositivo y nunca `dirty` (D2, RNF-2). Se ven igual desde cualquier consulta y médico; gana lo
 * último guardado. Base SQLite real.
 */
class OdontologiaRepositoryTest {
    private val paciente = "p-99000201"
    private val otroPaciente = "p-99000202"
    private val medicoA = "m-99000201"
    private val medicoB = "m-99000202"
    private val hoy = LocalDate.parse("2026-11-19")

    private val consultaA1 = "odo-a1"
    private val consultaA2 = "odo-a2"
    private val consultaB1 = "odo-b1"

    /**
     * Base SQLite real y adjuntos en una carpeta temporal. Con [adjuntosRotos], la «carpeta» de adjuntos es un archivo común: el
     * `ArchivoStore` de JVM falla al guardar, como un dispositivo sin espacio o un navegador sin cuota (RF-23b).
     */
    private fun conBase(adjuntosRotos: Boolean = false, bloque: suspend (Salud360Db, OdontologiaRepository) -> Unit) =
        conBaseYDriver(adjuntosRotos) { db, repo, _ -> bloque(db, repo) }

    /** Como [conBase], con el driver a mano para simular una falla de escritura de la base (un trigger que aborta). */
    private fun conBaseYDriver(adjuntosRotos: Boolean = false, bloque: suspend (Salud360Db, OdontologiaRepository, SqlDriver) -> Unit) {
        val archivo = File.createTempFile("salud360-odontologia", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-adjuntos", "").also { if (!adjuntosRotos) it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    val db = Salud360Db(driver)
                    db.consulta(consultaA1, medicoA)
                    db.consulta(consultaA2, medicoA)
                    db.consulta(consultaB1, medicoB)
                    bloque(db, OdontologiaRepository(db, ArchivoStore(adjuntos.absolutePath)), driver)
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private suspend fun Salud360Db.consulta(id: Id, medico: Id) = historiaClinicaQueries.upsertConsulta(
        Consulta(id, paciente, medico, OdontologiaRepository.ESPECIALIDAD, "consulta", hoy, EstadoConsulta.ABIERTA, propia = true)
            .toRow(0, dirty = false),
    )

    private suspend fun Salud360Db.filas(tipo: String, pacienteId: Id = paciente): List<RegistroClinico> =
        historiaClinicaQueries.registrosDePaciente(pacienteId, OdontologiaRepository.ESPECIALIDAD, tipo).lista { it.toModel() }

    private suspend fun Salud360Db.sucias(): List<String> = historiaClinicaQueries.registrosDirty().lista { it.id }

    // ---------- Alerta médica ----------

    @Test
    fun sin_alerta_cargada_no_hay_nada_elegido() = conBase { _, repo ->
        assertEquals(AlertaMedica(), repo.alerta(paciente))
        assertNull(repo.alerta(paciente).alerta)
        assertEquals("", repo.alerta(paciente).descripcion)
    }

    @Test
    fun la_alerta_se_guarda_y_se_lee() = conBase { _, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "Alergia a la penicilina"))
        assertEquals(AlertaMedica(alerta = true, descripcion = "Alergia a la penicilina"), repo.alerta(paciente))
        assertEquals(AlertaMedica(alerta = true, descripcion = "Alergia a la penicilina"), repo.observarAlerta(paciente).first())
    }

    @Test
    fun una_sola_fila_de_alerta_por_paciente() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "a"))
        repo.guardarAlerta(paciente, consultaA2, AlertaMedica(alerta = true, descripcion = "ab"))
        repo.guardarAlerta(paciente, consultaB1, AlertaMedica(alerta = false, descripcion = "ab"))
        assertEquals(1, db.filas(OdontologiaRepository.TIPO_ALERTA).size)
    }

    @Test
    fun la_consulta_de_referencia_de_la_alerta_es_la_ultima_que_guardo() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true))
        assertEquals(consultaA1, db.filas(OdontologiaRepository.TIPO_ALERTA).single().consultaId)
        repo.guardarAlerta(paciente, consultaA2, AlertaMedica(alerta = true, descripcion = "x"))
        assertEquals(consultaA2, db.filas(OdontologiaRepository.TIPO_ALERTA).single().consultaId)
    }

    @Test
    fun sin_elegir_no_se_guarda_un_no() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = null, descripcion = ""))
        assertNull(repo.alerta(paciente).alerta)
        val campos = db.filas(OdontologiaRepository.TIPO_ALERTA).single().campos
        assertEquals("", campos["alerta"], "ni «no» ni «si»: vacío")
    }

    @Test
    fun con_no_la_descripcion_se_conserva() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "Hipertenso"))
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = false, descripcion = "Hipertenso"))
        assertEquals(AlertaMedica(alerta = false, descripcion = "Hipertenso"), repo.alerta(paciente))
        assertEquals(mapOf("alerta" to "no", "descripcion" to "Hipertenso"), db.filas(OdontologiaRepository.TIPO_ALERTA).single().campos)
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "Hipertenso"))
        assertEquals(AlertaMedica(alerta = true, descripcion = "Hipertenso"), repo.alerta(paciente), "vuelve a SI y reaparece")
    }

    @Test
    fun la_alerta_la_ve_otro_medico_del_mismo_paciente_y_no_otro_paciente() = conBase { _, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "Anticoagulado"))
        // El médico B lee por paciente, desde su consulta: no hay filtro por médico.
        assertEquals(AlertaMedica(alerta = true, descripcion = "Anticoagulado"), repo.alerta(paciente))
        repo.guardarAlerta(paciente, consultaB1, AlertaMedica(alerta = true, descripcion = "Anticoagulado, sintrom"))
        assertEquals("Anticoagulado, sintrom", repo.alerta(paciente).descripcion)
        assertEquals(AlertaMedica(), repo.alerta(otroPaciente))
    }

    @Test
    fun la_alerta_gana_lo_ultimo_guardado() = conBase { _, repo ->
        // Dos pestañas: cada una guarda la alerta entera; no se mezclan.
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "de la pestaña 1"))
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = false, descripcion = "de la pestaña 2"))
        assertEquals(AlertaMedica(alerta = false, descripcion = "de la pestaña 2"), repo.alerta(paciente))
    }

    // ---------- Odontograma ----------

    private fun marcado(): OdontogramaPaciente = OdontogramaPaciente(tiempoEstimado = "12 meses", planTratamiento = "Conductos")
        .cambiarPieza(16) { it.tocarCara(Cara.CENTRO).pulsacionLargaCentro() }
        .cambiarPieza(55) { it.tocarNumero().escribirCasillero("ok") }

    @Test
    fun sin_odontograma_se_lee_en_blanco() = conBase { _, repo ->
        assertEquals(OdontogramaPaciente(), repo.odontograma(paciente))
        assertEquals(OdontogramaPaciente(), repo.observarOdontograma(paciente).first())
    }

    @Test
    fun el_odontograma_se_guarda_y_se_lee() = conBase { _, repo ->
        repo.guardarOdontograma(paciente, consultaA1, marcado())
        assertEquals(marcado(), repo.odontograma(paciente))
        assertEquals(marcado(), repo.observarOdontograma(paciente).first())
    }

    @Test
    fun un_solo_odontograma_por_paciente_con_la_primera_consulta_de_referencia() = conBase { db, repo ->
        repo.guardarOdontograma(paciente, consultaA1, marcado())
        repo.guardarOdontograma(paciente, consultaA2, marcado().copy(tiempoEstimado = "6 meses"))
        repo.guardarOdontograma(paciente, consultaB1, marcado().copy(tiempoEstimado = "3 meses"))
        val fila = db.filas(OdontologiaRepository.TIPO_ODONTOGRAMA).single()
        assertEquals(consultaA1, fila.consultaId, "la consulta desde la que se guardó por primera vez no cambia")
        assertEquals("3 meses", repo.odontograma(paciente).tiempoEstimado)
    }

    @Test
    fun el_odontograma_gana_lo_ultimo_guardado_entero() = conBase { _, repo ->
        repo.guardarOdontograma(paciente, consultaA1, marcado())
        val otro = OdontogramaPaciente().cambiarPieza(38) { it.tocarCara(Cara.DERECHA) }
        repo.guardarOdontograma(paciente, consultaA1, otro)
        assertEquals(otro, repo.odontograma(paciente), "no se mezcla con lo anterior")
    }

    @Test
    fun el_odontograma_lo_ve_otro_medico_del_mismo_paciente_y_no_otro_paciente() = conBase { _, repo ->
        repo.guardarOdontograma(paciente, consultaB1, marcado())
        assertEquals(marcado(), repo.odontograma(paciente))
        assertEquals(OdontogramaPaciente(), repo.odontograma(otroPaciente))
    }

    // ---------- Nada sale del dispositivo (D2) ----------

    @Test
    fun nada_queda_dirty_y_todo_es_de_odontologia() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "x"))
        repo.guardarAlerta(paciente, consultaB1, AlertaMedica(alerta = false, descripcion = "x"))
        repo.guardarOdontograma(paciente, consultaA1, marcado())
        repo.guardarOdontograma(paciente, consultaA2, OdontogramaPaciente())
        assertTrue(db.sucias().isEmpty(), "ninguna fila dirty: ${db.sucias()}")
        val filas = db.filas(OdontologiaRepository.TIPO_ALERTA) + db.filas(OdontologiaRepository.TIPO_ODONTOGRAMA)
        assertEquals(2, filas.size)
        filas.forEach { assertEquals(OdontologiaRepository.ESPECIALIDAD, it.especialidad) }
    }

    // ---------- Plan de tratamiento (T6) ----------

    private val dia1 = LocalDate.parse("2026-11-01")
    private val dia5 = LocalDate.parse("2026-11-05")
    private val dia9 = LocalDate.parse("2026-11-09")
    private val dia10 = LocalDate.parse("2026-11-10")

    @Test
    fun alta_del_plan_con_fecha_texto_y_sin_completar() = conBase { db, repo ->
        val trabajo = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 100)
        assertEquals(TrabajoPlan(trabajo.id, dia5, "Limpieza", completado = false, alta = 100), trabajo)
        assertEquals(listOf(trabajo), repo.plan(paciente))
        assertEquals(listOf(trabajo), repo.observarPlan(paciente).first())
        assertEquals(consultaA1, db.filas(OdontologiaRepository.TIPO_PLAN).single().consultaId, "la consulta desde la que se agregó")
    }

    @Test
    fun el_plan_se_lee_en_su_orden() = conBase { _, repo ->
        val a = repo.agregarTrabajoPlan(paciente, consultaA1, dia1, "a", alta = 1)
        val b = repo.agregarTrabajoPlan(paciente, consultaA1, dia9, "b", alta = 2)
        val c = repo.agregarTrabajoPlan(paciente, consultaB1, dia9, "c", alta = 3)
        assertEquals(listOf(b, c, a), repo.plan(paciente))
    }

    @Test
    fun cambiar_la_fecha_del_plan_la_guarda_y_reubica_la_fila() = conBase { db, repo ->
        val a = repo.agregarTrabajoPlan(paciente, consultaA1, dia9, "a", alta = 1)
        val b = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "b", alta = 2)
        assertTrue(repo.cambiarFechaPlan(b.id, dia10))
        assertEquals(listOf(b.copy(fecha = dia10), a), repo.plan(paciente))
        assertEquals(consultaA1, db.filas(OdontologiaRepository.TIPO_PLAN).first { it.id == b.id }.consultaId, "no cambia la consulta")
    }

    @Test
    fun marcar_completado_y_pendiente() = conBase { _, repo ->
        val a = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Conducto", alta = 1)
        assertTrue(repo.marcarCompletado(a.id, true))
        assertEquals(true, repo.plan(paciente).single().completado)
        assertTrue(repo.marcarCompletado(a.id, false))
        assertEquals(a, repo.plan(paciente).single())
    }

    @Test
    fun la_baja_del_plan_lo_quita() = conBase { db, repo ->
        val a = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "a", alta = 1)
        val b = repo.agregarTrabajoPlan(paciente, consultaA1, dia1, "b", alta = 2)
        assertTrue(repo.eliminarTrabajoPlan(a.id))
        assertEquals(listOf(b), repo.plan(paciente))
        assertEquals(false, db.historiaClinicaQueries.registroPorId(a.id).lista { it.toModel() }.single().activo, "baja lógica")
    }

    @Test
    fun acciones_sobre_una_fila_que_no_existe_no_hacen_nada() = conBase { _, repo ->
        assertEquals(false, repo.cambiarFechaPlan("no-existe", dia1))
        assertEquals(false, repo.marcarCompletado("no-existe", true))
        assertEquals(false, repo.eliminarTrabajoPlan("no-existe"))
        assertEquals(false, repo.eliminarTrabajoRealizado("no-existe"))
        assertEquals(false, repo.eliminarRadiografia("no-existe"))
    }

    @Test
    fun el_plan_es_del_paciente_y_no_de_otro() = conBase { _, repo ->
        repo.agregarTrabajoPlan(paciente, consultaB1, dia5, "a", alta = 1)
        assertEquals(1, repo.plan(paciente).size)
        assertTrue(repo.plan(otroPaciente).isEmpty())
    }

    // ---------- Trabajo realizado (T6) ----------

    @Test
    fun alta_del_trabajo_realizado_con_saldos_al_leer() = conBase { db, repo ->
        val a = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Extracción", debe = 1000, haber = 0, alta = 1)
        val c = repo.agregarTrabajoRealizado(paciente, consultaA2, dia9, "Pago", debe = 0, haber = 300, alta = 2)
        val b = repo.agregarTrabajoRealizado(paciente, consultaB1, dia5, "Corona", debe = 500, haber = 0, alta = 3) // fecha anterior
        assertEquals(TrabajoRealizado(a.id, dia1, "Extracción", 1000, 0, 1), a)
        val filas = repo.trabajosRealizados(paciente)
        assertEquals(listOf(a, b, c), filas.map { it.trabajo })
        assertEquals(listOf(1000L, 1500L, 1200L), filas.map { it.saldo })
        assertEquals(filas, repo.observarTrabajosRealizados(paciente).first())
        assertEquals(consultaB1, db.filas(OdontologiaRepository.TIPO_TRABAJO).first { it.id == b.id }.consultaId)
    }

    @Test
    fun trabajo_realizado_en_cero_se_guarda() = conBase { _, repo ->
        repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Control", debe = 0, haber = 0, alta = 1)
        assertEquals(listOf(0L), repo.trabajosRealizados(paciente).map { it.saldo })
    }

    @Test
    fun la_baja_del_trabajo_realizado_recalcula_los_saldos() = conBase { _, repo ->
        repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "a", debe = 1000, haber = 0, alta = 1)
        val b = repo.agregarTrabajoRealizado(paciente, consultaA1, dia5, "b", debe = 500, haber = 0, alta = 2)
        repo.agregarTrabajoRealizado(paciente, consultaA1, dia9, "c", debe = 0, haber = 200, alta = 3)
        assertTrue(repo.eliminarTrabajoRealizado(b.id))
        assertEquals(listOf(1000L, 800L), repo.trabajosRealizados(paciente).map { it.saldo })
    }

    // ---------- Radiografías (T6) ----------

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    private suspend fun Salud360Db.archivosDe(pacienteId: Id = paciente) =
        historiaClinicaQueries.archivosDePacienteTodos(pacienteId).lista { it.toModel() }

    @Test
    fun alta_de_radiografia_con_registro_y_archivo_enlazado() = conBase { db, repo ->
        val r = repo.agregarRadiografia(paciente, consultaA1, "Panorámica", "Control anual", "pano.JPG", jpeg, dia5, alta = 500).getOrThrow()
        assertEquals("Panorámica", r.titulo)
        assertEquals("Control anual", r.descripcion)
        assertEquals(500L, r.alta)
        assertEquals("image/jpeg", r.archivo.mime)
        assertEquals(jpeg.size.toLong(), r.archivo.tamanioBytes)
        assertTrue(jpeg.contentEquals(File(r.archivo.rutaLocal!!).readBytes()), "la imagen quedó en el dispositivo")

        val registro = db.filas(OdontologiaRepository.TIPO_RADIOGRAFIA).single()
        assertEquals(r.id, registro.id)
        assertEquals(consultaA1, registro.consultaId, "la consulta desde la que se agregó")
        assertEquals(dia5, registro.fecha)
        val archivo = db.archivosDe().single()
        assertEquals(r.id, archivo.registroId)
        assertEquals(consultaA1, archivo.consultaId)
        assertEquals(OdontologiaRepository.SECCION_RADIOGRAFIAS, archivo.seccion)
        assertEquals(listOf(r), repo.radiografias(paciente))
    }

    @Test
    fun las_radiografias_de_la_mas_reciente_a_la_mas_antigua() = conBase { _, repo ->
        val vieja = repo.agregarRadiografia(paciente, consultaA1, "", "", "a.jpg", jpeg, dia1, alta = 100).getOrThrow()
        val nueva = repo.agregarRadiografia(paciente, consultaB1, "", "", "b.png", png, dia5, alta = 300).getOrThrow()
        val medio = repo.agregarRadiografia(paciente, consultaA2, "", "", "c.jpeg", jpeg, dia5, alta = 200).getOrThrow()
        assertEquals(listOf(nueva, medio, vieja), repo.radiografias(paciente))
        assertEquals(listOf(nueva, medio, vieja), repo.observarRadiografias(paciente).first())
        assertTrue(repo.radiografias(otroPaciente).isEmpty())
    }

    @Test
    fun titulo_y_descripcion_se_recortan_a_sus_maximos() = conBase { _, repo ->
        val r = repo.agregarRadiografia(paciente, consultaA1, "t".repeat(300), "d".repeat(1200), "a.jpg", jpeg, dia1).getOrThrow()
        assertEquals(255, r.titulo.length)
        assertEquals(1000, r.descripcion.length)
    }

    @Test
    fun una_imagen_invalida_no_se_guarda() = conBase { db, repo ->
        val resultado = repo.agregarRadiografia(paciente, consultaA1, "", "", "estudio.pdf", "%PDF".encodeToByteArray(), dia1)
        assertTrue(resultado.isFailure)
        assertEquals("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: pdf", resultado.exceptionOrNull()?.message)
        assertTrue(db.filas(OdontologiaRepository.TIPO_RADIOGRAFIA).isEmpty())
        assertTrue(db.archivosDe().isEmpty())
    }

    @Test
    fun si_el_dispositivo_no_puede_guardar_la_imagen_no_queda_nada() = conBase(adjuntosRotos = true) { db, repo ->
        val resultado = repo.agregarRadiografia(paciente, consultaA1, "Panorámica", "x", "pano.jpg", jpeg, dia1)
        assertTrue(resultado.isFailure, "devuelve el error")
        assertTrue(db.filas(OdontologiaRepository.TIPO_RADIOGRAFIA).isEmpty(), "ni el registro")
        assertTrue(db.archivosDe().isEmpty(), "ni el archivo")
        assertTrue(repo.radiografias(paciente).isEmpty())
    }

    @Test
    fun la_baja_de_una_radiografia_la_quita_y_borra_la_imagen() = conBase { db, repo ->
        val a = repo.agregarRadiografia(paciente, consultaA1, "a", "", "a.jpg", jpeg, dia1, alta = 1).getOrThrow()
        val b = repo.agregarRadiografia(paciente, consultaA1, "b", "", "b.jpg", jpeg, dia1, alta = 2).getOrThrow()
        assertTrue(repo.eliminarRadiografia(a.id))
        assertEquals(listOf(b), repo.radiografias(paciente))
        assertFalse(File(a.archivo.rutaLocal!!).exists(), "la imagen se borró del dispositivo")
        assertTrue(File(b.archivo.rutaLocal!!).exists())
        assertEquals(false, db.archivosDe().single { it.id == a.archivo.id }.activo, "baja lógica del archivo")
    }

    // ---------- Anular la consulta no borra nada (RF-71) ----------

    @Test
    fun anular_la_consulta_no_borra_nada_del_paciente() = conBase { db, repo ->
        repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true, descripcion = "x"))
        repo.guardarOdontograma(paciente, consultaA1, marcado())
        val plan = repo.agregarTrabajoPlan(paciente, consultaA1, dia1, "p", alta = 1)
        val trabajo = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "t", debe = 10, haber = 0, alta = 1)
        val radiografia = repo.agregarRadiografia(paciente, consultaA1, "r", "", "r.jpg", jpeg, dia1, alta = 1).getOrThrow()

        assertTrue(HcRepository(db).anularConsulta(consultaA1))

        assertEquals(AlertaMedica(alerta = true, descripcion = "x"), repo.alerta(paciente))
        assertEquals(marcado(), repo.odontograma(paciente))
        assertEquals(listOf(plan), repo.plan(paciente))
        assertEquals(listOf(trabajo), repo.trabajosRealizados(paciente).map { it.trabajo })
        assertEquals(listOf(radiografia), repo.radiografias(paciente))
        assertTrue(File(radiografia.archivo.rutaLocal!!).exists())
    }

    // ---------- Nada `dirty` en las cinco secciones (T6) ----------

    @Test
    fun nada_de_las_listas_ni_las_radiografias_queda_dirty() = conBase { db, repo ->
        val plan = repo.agregarTrabajoPlan(paciente, consultaA1, dia1, "p", alta = 1)
        repo.cambiarFechaPlan(plan.id, dia5)
        repo.marcarCompletado(plan.id, true)
        repo.eliminarTrabajoPlan(plan.id)
        val t = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "t", debe = 10, haber = 0, alta = 1)
        repo.eliminarTrabajoRealizado(t.id)
        val r1 = repo.agregarRadiografia(paciente, consultaA1, "r", "", "r.jpg", jpeg, dia1, alta = 1).getOrThrow()
        repo.agregarRadiografia(paciente, consultaA1, "s", "", "s.png", png, dia1, alta = 2).getOrThrow()
        repo.eliminarRadiografia(r1.id)
        assertTrue(db.sucias().isEmpty(), "registros dirty: ${db.sucias()}")
        assertTrue(db.historiaClinicaQueries.archivosDirty().lista { it.id }.isEmpty(), "archivos dirty")
    }

    // ---------- Registro en Koin ----------

    @Test
    fun el_repositorio_esta_registrado_en_el_modulo_de_datos() = conBase { db, _ ->
        val adjuntos = File.createTempFile("salud360-odontologia-koin", "").also { it.delete() }
        try {
            val archivos = ArchivoStore(adjuntos.absolutePath)
            val koin = koinApplication {
                modules(
                    dataModule(db, AppConfig(entorno = "dev", turnosUrl = "http://127.0.0.1:1"), emptyMap()),
                    module { single { archivos } },
                )
            }.koin
            val repo = koin.get<OdontologiaRepository>()
            assertSame(repo, koin.get<OdontologiaRepository>(), "uno solo")
            repo.guardarAlerta(paciente, consultaA1, AlertaMedica(alerta = true))
            assertEquals(true, repo.alerta(paciente).alerta)
        } finally {
            adjuntos.deleteRecursively()
        }
    }

    // ---------- Edición de filas (T18; cambio del 2026-11-20: RF-56c, RF-56d, RF-69e, RF-69f, RF-76, RF-77, RF-78) ----------

    private suspend fun Salud360Db.actualizadoEn(id: Id): Long =
        historiaClinicaQueries.registroPorId(id).lista { it.updated_at }.single()

    /** Deja la fila con `updated_at` = 1, para ver si una operación la vuelve a escribir. */
    private suspend fun Salud360Db.envejecer(id: Id) {
        val fila = historiaClinicaQueries.registroPorId(id).lista { it.toModel() }.single()
        historiaClinicaQueries.upsertRegistro(fila.toRow(1, dirty = false))
    }

    /** Toda escritura sobre la fila [id] de `registro_clinico` falla, como un disco lleno o una base bloqueada. */
    private suspend fun SqlDriver.fallarAlEscribir(id: Id) {
        execute(
            null,
            "CREATE TRIGGER falla_simulada BEFORE INSERT ON registro_clinico WHEN NEW.id = '$id' BEGIN SELECT RAISE(ABORT, 'falla simulada'); END",
            0,
        ).await()
    }

    @Test
    fun editar_el_texto_del_plan_no_toca_fecha_completado_ni_consulta() = conBase { db, repo ->
        val trabajo = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 10)
        repo.marcarCompletado(trabajo.id, true)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan(trabajo.id, "Limpieza profunda"))
        assertEquals(listOf(TrabajoPlan(trabajo.id, dia5, "Limpieza profunda", completado = true, alta = 10)), repo.plan(paciente))
        val fila = db.filas(OdontologiaRepository.TIPO_PLAN).single()
        assertEquals(consultaA1, fila.consultaId, "la consulta de referencia no cambia")
        assertTrue(db.sucias().isEmpty(), "nada dirty")
    }

    @Test
    fun editar_un_trabajo_realizado_guarda_los_cuatro_campos_y_conserva_consulta_y_orden_de_carga() = conBase { db, repo ->
        val t = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Extracción", debe = 1000, haber = 0, alta = 10)
        repo.agregarTrabajoRealizado(paciente, consultaA2, dia5, "Pago", debe = 0, haber = 300, alta = 20)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTrabajoRealizado(t.id, dia9, "Extracción y sutura", debe = 1500, haber = 100))
        val filas = repo.trabajosRealizados(paciente)
        assertEquals(TrabajoRealizado(t.id, dia9, "Extracción y sutura", 1500, 100, alta = 10), filas.last().trabajo, "reubicada por la fecha nueva")
        assertEquals(listOf(-300L, 1100L), filas.map { it.saldo })
        assertEquals(consultaA1, db.filas(OdontologiaRepository.TIPO_TRABAJO).first { it.id == t.id }.consultaId)
        assertTrue(db.sucias().isEmpty(), "nada dirty")
    }

    @Test
    fun sin_cambios_no_escribe() = conBase { db, repo ->
        val p = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 10)
        val t = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Extracción", debe = 1000, haber = 0, alta = 10)
        db.envejecer(p.id)
        db.envejecer(t.id)
        assertEquals(ResultadoEdicion.SIN_CAMBIOS, repo.editarTextoPlan(p.id, "Limpieza"))
        assertEquals(ResultadoEdicion.SIN_CAMBIOS, repo.editarTrabajoRealizado(t.id, dia1, "Extracción", debe = 1000, haber = 0))
        assertEquals(1L, db.actualizadoEn(p.id), "la fila del plan no se volvió a escribir")
        assertEquals(1L, db.actualizadoEn(t.id), "la fila del trabajo no se volvió a escribir")
    }

    @Test
    fun una_fila_borrada_ya_no_existe_y_no_se_recrea() = conBase { db, repo ->
        val p = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 10)
        val t = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Extracción", debe = 1000, haber = 0, alta = 10)
        repo.eliminarTrabajoPlan(p.id) // la borró otra pestaña
        repo.eliminarTrabajoRealizado(t.id)
        assertEquals(ResultadoEdicion.YA_NO_EXISTE, repo.editarTextoPlan(p.id, "otro"))
        assertEquals(ResultadoEdicion.YA_NO_EXISTE, repo.editarTrabajoRealizado(t.id, dia1, "otro", debe = 1, haber = 0))
        assertTrue(repo.plan(paciente).isEmpty())
        assertTrue(repo.trabajosRealizados(paciente).isEmpty())
        assertEquals(false, db.historiaClinicaQueries.registroPorId(p.id).lista { it.toModel() }.single().activo, "sigue dada de baja")
        assertEquals("Limpieza", db.historiaClinicaQueries.registroPorId(p.id).lista { it.toModel() }.single().campos["trabajo"])
        assertEquals(ResultadoEdicion.YA_NO_EXISTE, repo.editarTextoPlan("no-existe", "otro"))
        assertEquals(ResultadoEdicion.YA_NO_EXISTE, repo.editarTrabajoRealizado("no-existe", dia1, "otro", debe = 1, haber = 0))
        assertTrue(db.historiaClinicaQueries.registroPorId("no-existe").lista { it.id }.isEmpty(), "no se crea")
    }

    @Test
    fun editar_el_texto_respeta_la_fecha_y_el_completado_que_cambio_otra_pestania() = conBase { _, repo ->
        val p = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 10)
        // Esta pantalla abrió el diálogo con la fila de antes; mientras tanto otra pestaña cambió la fecha y el completado.
        repo.cambiarFechaPlan(p.id, dia9)
        repo.marcarCompletado(p.id, true)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan(p.id, "Limpieza profunda"))
        assertEquals(TrabajoPlan(p.id, dia9, "Limpieza profunda", completado = true, alta = 10), repo.plan(paciente).single())
    }

    @Test
    fun editar_un_trabajo_respeta_lo_que_no_edita_el_dialogo() = conBase { db, repo ->
        val t = repo.agregarTrabajoRealizado(paciente, consultaB1, dia1, "Extracción", debe = 1000, haber = 0, alta = 10)
        repo.editarTrabajoRealizado(t.id, dia5, "Extracción", debe = 1000, haber = 200)
        val fila = db.filas(OdontologiaRepository.TIPO_TRABAJO).single()
        assertEquals(consultaB1, fila.consultaId)
        assertEquals("10", fila.campos["alta"])
        assertTrue(fila.activo)
    }

    @Test
    fun una_falla_de_escritura_deja_la_fila_como_estaba() = conBaseYDriver { db, repo, driver ->
        val p = repo.agregarTrabajoPlan(paciente, consultaA1, dia5, "Limpieza", alta = 10)
        val t = repo.agregarTrabajoRealizado(paciente, consultaA1, dia1, "Extracción", debe = 1000, haber = 0, alta = 20)
        driver.fallarAlEscribir(p.id)
        assertFailsWith<Exception> { repo.editarTextoPlan(p.id, "otro") }
        assertEquals("Limpieza", repo.plan(paciente).single().texto)
        driver.execute(null, "DROP TRIGGER falla_simulada", 0).await()
        driver.fallarAlEscribir(t.id)
        assertFailsWith<Exception> { repo.editarTrabajoRealizado(t.id, dia9, "otro", debe = 1, haber = 1) }
        assertEquals(TrabajoRealizado(t.id, dia1, "Extracción", 1000, 0, alta = 20), repo.trabajosRealizados(paciente).single().trabajo)
        assertTrue(db.sucias().isEmpty())
    }
}
