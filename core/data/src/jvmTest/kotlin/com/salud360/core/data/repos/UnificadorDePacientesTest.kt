package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.odontologia.PREFIJO_COLA_ODONTOLOGIA
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.pacientes.Sexo
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * El unificador de pacientes (spec 009, T5): lee los registros del dispositivo, arma el plan de [planDeUnion] y lo aplica
 * con [PacientesRepository.absorber] o marcando satélites. Sin cliente de red (RF-21): solo la base.
 *
 * Base temporal en archivo (nunca la del dispositivo). DNI ficticios `99000xxx` y nombres «PRUEBA».
 */
class UnificadorDePacientesTest {

    private val medico = "tobb-m1"
    private val otroMedico = "tobb-m2"
    private val fecha = LocalDate(2026, 3, 10)
    private val conApi = setOf("pediatria", "clinica", "odontologia")

    // ---- RF-3, RF-6, RF-8, RF-9: un solo registro ----

    @Test
    fun turnos_cartera_de_pediatria_y_alta_confirmada_quedan_en_un_registro() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico, actualizado = 30)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99.000.101", "ANITA", "PRUEBA", fechaNacimiento = LocalDate(2015, 3, 1)), medico, actualizado = 10)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.db.sembrar(Paciente("uuid-alta", "099000101", "ANA", "PRUEBA", telefono = "111"), otroMedico, actualizado = 20)
        e.db.consulta("c-alta", "uuid-alta", "pediatria", dirty = false)

        val r = e.unificador.unificar()

        assertEquals(2, r.absorbidos)
        assertEquals(listOf("tobb-p1"), e.db.pacientesQueries.pacientes().lista { it.id }, "queda el de turnos (RF-8)")
        val queda = e.repo.porId("tobb-p1")!!
        assertEquals("99000101", queda.dni, "su DNI")
        assertEquals(LocalDate(2015, 3, 1), queda.fechaNacimiento, "completa la fecha vacía")
        assertEquals("111", queda.telefono, "completa el teléfono vacío")
        assertEquals("20", e.db.fichaDe("tobb-p1", "pediatria"), "el vínculo con la ficha pasa (RF-9)")
        assertEquals("tobb-p1", e.db.historiaClinicaQueries.consultaPorId("c-alta").uno { it.paciente_id })
        assertEquals(listOf("tobb-p1"), e.repo.observarPagina(medico, "", 50).first().map { it.id })
        assertEquals(listOf("tobb-p1"), e.repo.observarPagina(otroMedico, "", 50).first().map { it.id }, "RF-24")
        assertEquals("tobb-p1", e.unificador.destinoDe("hc-pediatria-p20"))
        assertEquals("tobb-p1", e.unificador.destinoDe("uuid-alta"))
        assertTrue(e.db.sucios().isEmpty(), "nada queda pendiente por unir (RF-11): ${e.db.sucios()}")
    }

    @Test
    fun el_mismo_numero_de_turnos_une_aunque_las_fechas_no_coincidan() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p5", "99000105", "ANA", "PRUEBA", fechaNacimiento = LocalDate(2015, 3, 1)), medico)
        e.db.sembrar(Paciente("uuid-local", "99000999", "ANA", "PRUEBA", fechaNacimiento = LocalDate(2016, 1, 1)), medico)
        e.db.extra("uuid-local", "turnos", "tobb_id", "5")

        e.unificador.unificar()

        assertEquals(listOf("tobb-p5"), e.db.pacientesQueries.pacientes().lista { it.id })
    }

    @Test
    fun un_grupo_que_no_es_unible_queda_como_esta() = runBlocking {
        val e = escena()
        // Madre e hijo con el mismo DNI y fechas distintas (RF-5).
        e.db.sembrar(Paciente("hc-clinica-p3", "99000103", "MADRE", "PRUEBA", fechaNacimiento = LocalDate(1990, 1, 1)), medico)
        e.db.sembrar(Paciente("hc-pediatria-p4", "99000103", "HIJO", "PRUEBA", fechaNacimiento = LocalDate(2018, 1, 1)), medico)

        val r = e.unificador.unificar()

        assertEquals(0, r.absorbidos + r.satelites)
        assertEquals(setOf("hc-clinica-p3", "hc-pediatria-p4"), e.db.pacientesQueries.pacientes().lista { it.id }.toSet())
    }

    // ---- RF-15, RF-10: fichas gemelas ----

    @Test
    fun fichas_gemelas_quedan_como_principal_y_satelite_y_lo_pendiente_sigue_en_su_registro() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("tobb-p1", "pediatria", "10")
        e.db.consulta("c10", "tobb-p1", "pediatria", dirty = true)
        e.db.antecedente("a10", "tobb-p1", "pediatria", dirty = true)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), otroMedico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.db.consulta("c20", "hc-pediatria-p20", "pediatria", dirty = true)
        e.db.antecedente("a20", "hc-pediatria-p20", "pediatria", dirty = true)
        val antes = e.db.sucios()

        val r = e.unificador.unificar()

        assertEquals(1, r.satelites)
        assertEquals(0, r.absorbidos)
        assertEquals("tobb-p1", e.db.extraValor("hc-pediatria-p20", EXTRA_UNION, EXTRA_GEMELA_DE))
        assertNotNull(e.repo.porId("hc-pediatria-p20"), "el satélite no se borra")
        assertEquals("10", e.db.fichaDe("tobb-p1", "pediatria"))
        assertEquals("20", e.db.fichaDe("hc-pediatria-p20", "pediatria"))
        // Lo que arma `HcApiSync` sale de la consulta y de lo sucio del mismo paciente y especialidad: nada se movió.
        assertEquals("tobb-p1", e.db.historiaClinicaQueries.consultaPorId("c10").uno { it.paciente_id })
        assertEquals("hc-pediatria-p20", e.db.historiaClinicaQueries.consultaPorId("c20").uno { it.paciente_id })
        assertEquals(
            mapOf("a10" to "tobb-p1", "a20" to "hc-pediatria-p20"),
            e.db.historiaClinicaQueries.antecedentesDirty().lista { it }.associate { it.id to it.paciente_id },
        )
        assertEquals(antes, e.db.sucios(), "lo pendiente sigue igual")
        // Una sola fila en las listas, también para el médico que solo tenía el satélite (RF-22, RF-24).
        assertEquals(listOf("tobb-p1"), e.repo.observarPagina(medico, "", 50).first().map { it.id })
        assertEquals(listOf("tobb-p1"), e.repo.observarPagina(otroMedico, "", 50).first().map { it.id })
        assertEquals(1L, e.repo.observarTotal(null, "").first())
    }

    @Test
    fun el_bloqueo_del_satelite_pasa_al_principal() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("tobb-p1", "pediatria", "10")
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), null)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "hc-pediatria-p20", bloqueado = true).toRow(1L, dirty = false))

        e.unificador.unificar()

        assertTrue(e.repo.vinculosDe("tobb-p1").single { it.medicoId == medico }.bloqueado, "D9")
    }

    // ---- RF-10b: bloqueados ----

    @Test
    fun un_registro_con_el_paciente_pendiente_de_turnos_no_se_une() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.sembrar(Paciente("uuid-alta", "99000101", "ANA", "PRUEBA"), medico, dirty = true)

        e.unificador.unificar()

        assertEquals(setOf("tobb-p1", "uuid-alta"), e.db.pacientesQueries.pacientes().lista { it.id }.toSet())
    }

    @Test
    fun un_alta_que_turnos_confirmo_se_une_con_su_ficha_de_turnos_en_la_pasada_siguiente() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val e = escena()
            // T5b: el alta hecha en la app que turnos creó (ANOTAR_ID_REMOTO) ya no queda pendiente para siempre.
            e.repo.guardar(Paciente("uuid-alta", "99000101", "ANA", "PRUEBA", telefono = "111"), vincularA = medico)
            turnos.respuestaDeAltaDePaciente = 201 to
                """{"ok":true,"creado":true,"paciente":{"id":7,"nombre":"Ana","apellido":"Prueba","dni":"99000101"}}"""
            val agenda = AgendaTurnosOnline(e.db, TurnosOnlineClient(turnos.url).apply { token = "tok-de-prueba" })
            agenda.guardarPacienteRemoto("uuid-alta", medico, consultorioId = null)
            // Después la agenda trae al mismo paciente con su número de turnos.
            e.db.sembrar(Paciente("tobb-p7", "99000101", "ANA", "PRUEBA"), otroMedico)

            val r = e.unificador.unificar()

            assertEquals(1, r.absorbidos, "RF-7, RF-20")
            assertEquals(listOf("tobb-p7"), e.db.pacientesQueries.pacientes().lista { it.id })
            assertEquals("111", e.repo.porId("tobb-p7")?.telefono)
            assertEquals("tobb-p7", e.unificador.destinoDe("uuid-alta"))
        }
    }

    @Test
    fun un_registro_con_datos_de_una_hc_sin_ficha_no_se_une() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.consulta("c1", "tobb-p1", "pediatria", dirty = true)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")

        e.unificador.unificar()

        assertEquals(setOf("tobb-p1", "hc-pediatria-p20"), e.db.pacientesQueries.pacientes().lista { it.id }.toSet())
    }

    @Test
    fun un_adjunto_sin_consulta_pendiente_frena_si_falta_alguna_ficha() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("tobb-p1", "pediatria", "10")
        e.db.historiaClinicaQueries.upsertArchivo(Archivo("ar1", "tobb-p1", null, null, "familigrama", "f.jpg", "image/jpeg").toRow(1L, dirty = true))
        e.db.sembrar(Paciente("hc-clinica-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-clinica-p20", "clinica", "20")

        e.unificador.unificar()

        assertEquals(2, e.db.pacientesQueries.pacientes().lista { it.id }.size, "no se sabe de qué HC es: lado seguro")
    }

    @Test
    fun una_cola_de_odontologia_sin_ficha_frena_la_union() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.extra("tobb-p1", "odontologia", PREFIJO_COLA_ODONTOLOGIA + "x1", "{}")
        e.db.sembrar(Paciente("hc-odontologia-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-odontologia-p20", "odontologia", "20")

        e.unificador.unificar()

        assertEquals(2, e.db.pacientesQueries.pacientes().lista { it.id }.size)
    }

    @Test
    fun lo_pendiente_de_una_hc_sin_api_o_con_su_ficha_no_frena() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.consulta("c-local", "tobb-p1", "nutricion", dirty = true)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.db.consulta("c20", "hc-pediatria-p20", "pediatria", dirty = true)

        e.unificador.unificar()

        assertEquals(listOf("tobb-p1"), e.db.pacientesQueries.pacientes().lista { it.id })
        assertEquals(setOf("c-local", "c20"), e.db.historiaClinicaQueries.consultasDirty().lista { it.id }.toSet(), "siguen pendientes")
        assertEquals("tobb-p1", e.db.historiaClinicaQueries.consultaPorId("c20").uno { it.paciente_id })
    }

    // ---- RF-30: en uso ----

    @Test
    fun un_registro_en_uso_no_se_une_y_si_en_la_pasada_siguiente() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")

        e.enUso.marcar("hc-pediatria-p20")
        assertEquals(0, e.unificador.unificar().absorbidos)
        assertEquals(2, e.db.pacientesQueries.pacientes().lista { it.id }.size)

        e.enUso.desmarcar("hc-pediatria-p20")
        assertEquals(1, e.unificador.unificar().absorbidos)
        assertEquals(listOf("tobb-p1"), e.db.pacientesQueries.pacientes().lista { it.id })
    }

    @Test
    fun marcar_dos_veces_necesita_dos_desmarcados() = runBlocking {
        val enUso = PacientesEnUso()
        enUso.marcar("p1")
        enUso.marcar("p1")
        enUso.desmarcar("p1")
        assertTrue(enUso.ocupado("p1"))
        enUso.desmarcar("p1")
        assertFalse(enUso.ocupado("p1"))
        enUso.durante("p2") { assertTrue(enUso.ocupado("p2")) }
        assertFalse(enUso.ocupado("p2"))
    }

    // ---- idempotencia ----

    @Test
    fun dos_pasadas_seguidas_dejan_la_misma_base() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("tobb-p1", "pediatria", "10")
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA", sexo = Sexo.F), medico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.db.sembrar(Paciente("hc-clinica-p7", "99.000.101", "ANA", "PRUEBA", telefono = "222"), otroMedico)
        e.db.ficha("hc-clinica-p7", "clinica", "7")
        e.db.extra("hc-clinica-p7", "clinica", "nota_hc", "distinta en cada uno")
        e.db.extra("tobb-p1", "clinica", "nota_hc", "la del principal")
        e.db.consulta("c7", "hc-clinica-p7", "clinica", dirty = true)
        e.db.sembrar(Paciente("hc-clinica-p8", "99000108", "SOLO", "PRUEBA"), medico)

        e.unificador.unificar()
        val primera = volcado(e.ruta)
        val r = e.unificador.unificar()

        assertEquals(0, r.absorbidos + r.satelites + r.repuntados)
        assertEquals(primera, volcado(e.ruta))
    }

    // ---- restos (pestaña vieja) y destinoDe ----

    @Test
    fun lo_que_se_escribe_despues_con_un_id_absorbido_se_repunta() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), medico)
        e.db.ficha("hc-pediatria-p20", "pediatria", "20")
        e.unificador.unificar()

        // Otra pestaña con la HC abierta del absorbido sigue escribiendo con su id.
        e.db.consulta("c-vieja", "hc-pediatria-p20", "pediatria", dirty = true)
        e.db.turnosQueries.upsertTurno(Turno("t-viejo", "hc-pediatria-p20", medico, "tobb-c1", fecha, LocalTime(9, 0)).toRow(5L, dirty = false))
        e.db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(otroMedico, "hc-pediatria-p20").toRow(5L, dirty = false))
        e.db.pacientesQueries.upsertPacienteExtra(PacienteExtra("hc-pediatria-p20", "pediatria", "dato_nuevo", "x").toRow(Long.MAX_VALUE / 2, dirty = false))

        val r = e.unificador.unificar()

        assertEquals(1, r.repuntados)
        assertEquals("tobb-p1", e.db.historiaClinicaQueries.consultaPorId("c-vieja").uno { it.paciente_id })
        assertEquals(1, e.db.turnosQueries.turnosDePaciente("tobb-p1").lista { it }.size)
        assertEquals(listOf("tobb-p1"), e.repo.observarPagina(otroMedico, "", 50).first().map { it.id })
        assertEquals("x", e.db.extraValor("tobb-p1", "pediatria", "dato_nuevo"))
        assertTrue(e.db.historiaClinicaQueries.consultaPorId("c-vieja").uno { it.dirty == 1L } == true, "lo pendiente sigue pendiente")
        assertEquals(0, e.unificador.unificar().repuntados, "y la siguiente ya no encuentra nada")
    }

    @Test
    fun los_restos_siguen_la_cadena_de_uniones() = runBlocking {
        val e = escena()
        e.db.sembrar(Paciente("tobb-p1", "99000101", "ANA", "PRUEBA"), medico)
        e.db.sembrar(Paciente("hc-a", "0", "ANA", "PRUEBA"), medico)
        e.db.sembrar(Paciente("hc-b", "0", "ANA", "PRUEBA"), medico)
        e.db.extra("hc-a", EXTRA_UNION, EXTRA_UNIDO_A, "hc-b")
        e.db.extra("hc-b", EXTRA_UNION, EXTRA_UNIDO_A, "tobb-p1")
        e.db.borrar("hc-a")
        e.db.borrar("hc-b")
        e.db.consulta("c-a", "hc-a", "pediatria", dirty = false)

        e.unificador.unificar()

        assertEquals("tobb-p1", e.db.historiaClinicaQueries.consultaPorId("c-a").uno { it.paciente_id })
    }

    @Test
    fun destino_de_sigue_la_cadena_y_no_cicla() = runBlocking {
        val e = escena()
        e.db.extra("a", EXTRA_UNION, EXTRA_UNIDO_A, "b")
        e.db.extra("b", EXTRA_UNION, EXTRA_UNIDO_A, "c")
        e.db.extra("x", EXTRA_UNION, EXTRA_UNIDO_A, "y")
        e.db.extra("y", EXTRA_UNION, EXTRA_UNIDO_A, "x")

        assertEquals("c", e.unificador.destinoDe("a"))
        assertEquals("c", e.unificador.destinoDe("c"))
        assertEquals("suelto", e.unificador.destinoDe("suelto"))
        assertTrue(e.unificador.destinoDe("x") in setOf("x", "y"), "un ciclo no cuelga")
    }

    @Test
    fun una_marca_unido_a_dada_de_baja_no_cuenta() = runBlocking {
        val e = escena()
        e.db.pacientesQueries.upsertPacienteExtra(PacienteExtra("a", EXTRA_UNION, EXTRA_UNIDO_A, "b").toRow(1L, deleted = true, dirty = false))
        assertEquals("a", e.unificador.destinoDe("a"))
    }

    // ---- escena ----

    private data class Escena(val db: Salud360Db, val repo: PacientesRepository, val enUso: PacientesEnUso, val unificador: UnificadorDePacientes, val ruta: String)

    private suspend fun escena(): Escena {
        val archivo = File.createTempFile("salud360-unificador", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val repo = PacientesRepository(db)
        val enUso = PacientesEnUso()
        return Escena(db, repo, enUso, UnificadorDePacientes(db, repo, enUso, conApi), archivo.absolutePath)
    }

    private suspend fun Salud360Db.sembrar(p: Paciente, medicoId: String?, actualizado: Long = 1L, dirty: Boolean = false) {
        pacientesQueries.upsertPaciente(p.toRow(actualizado, dirty = dirty))
        medicoId?.let { pacientesQueries.upsertMedicoPaciente(MedicoPaciente(it, p.id).toRow(1L, dirty = false)) }
    }

    private suspend fun Salud360Db.borrar(id: String) {
        val fila = pacientesQueries.pacientePorId(id).uno { it }!!
        pacientesQueries.upsertPaciente(fila.copy(deleted = 1L, dirty = 0L))
        pacientesQueries.borrarVinculosDePaciente(id)
    }

    private suspend fun Salud360Db.extra(pacienteId: String, especialidad: String, clave: String, valor: String) =
        pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, clave, valor).toRow(1L, dirty = false))

    private suspend fun Salud360Db.ficha(pacienteId: String, especialidad: String, ficha: String) =
        extra(pacienteId, especialidad, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha)

    private suspend fun Salud360Db.extraValor(pacienteId: String, especialidad: String, clave: String): String? =
        pacientesQueries.extraPorClave(pacienteId, especialidad, clave).uno { it }?.takeIf { it.deleted == 0L }?.valor

    private suspend fun Salud360Db.fichaDe(pacienteId: String, especialidad: String) =
        extraValor(pacienteId, especialidad, PacientesHcRepository.EXTRA_HC_PACIENTE_ID)

    private suspend fun Salud360Db.consulta(id: String, pacienteId: String, especialidad: String, dirty: Boolean) =
        historiaClinicaQueries.upsertConsulta(Consulta(id, pacienteId, medico, especialidad, "control", fecha).toRow(1L, dirty = dirty))

    private suspend fun Salud360Db.antecedente(id: String, pacienteId: String, especialidad: String, dirty: Boolean) =
        historiaClinicaQueries.upsertAntecedente(Antecedente(id, pacienteId, especialidad, "personales", "asma").toRow(1L, dirty = dirty))

    /** Lo pendiente de envío: qué fila de qué tabla está `dirty`. */
    private suspend fun Salud360Db.sucios(): Set<String> = buildSet {
        pacientesQueries.pacientesDirty().lista { it }.forEach { add("paciente:${it.id}") }
        pacientesQueries.pacienteExtrasDirty().lista { it }.forEach { add("extra:${it.paciente_id}/${it.especialidad}/${it.clave}") }
        pacientesQueries.medicoPacientesDirty().lista { it }.forEach { add("vinculo:${it.medico_id}/${it.paciente_id}") }
        historiaClinicaQueries.consultasDirty().lista { it }.forEach { add("consulta:${it.id}") }
        historiaClinicaQueries.antecedentesDirty().lista { it }.forEach { add("antecedente:${it.id}") }
        historiaClinicaQueries.archivosDirty().lista { it }.forEach { add("archivo:${it.id}") }
    }

    /** Todas las filas (también las borradas) de las tablas que toca la unión, leídas por otra conexión. */
    private fun volcado(ruta: String): Map<String, List<String>> = DriverManager.getConnection("jdbc:sqlite:$ruta").use { con ->
        listOf(
            "paciente", "paciente_extra", "medico_paciente", "turno", "receta", "consulta", "antecedente", "registro_clinico",
            "laboratorio", "archivo", "pendiente", "vacuna_aplicada",
        ).associateWith { tabla ->
            con.createStatement().use { st ->
                st.executeQuery("SELECT * FROM $tabla").use { rs ->
                    val columnas = rs.metaData.columnCount
                    buildList { while (rs.next()) add((1..columnas).joinToString("|") { rs.getString(it).orEmpty() }) }.sorted()
                }
            }
        }
    }
}
