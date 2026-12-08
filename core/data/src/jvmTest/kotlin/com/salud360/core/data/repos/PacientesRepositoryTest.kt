package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.Laboratorio
import com.salud360.core.model.hc.Pendiente
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.VacunaAplicada
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.turnos.Receta
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cartera de pacientes del médico, fusión de la ficha local con la de turnos (`reemplazarPorRemoto`) y unión de dos
 * registros de la misma persona (`absorber`, spec 009).
 *
 * Base temporal en archivo (nunca la del dispositivo). Todos los ids, DNI y nombres son inventados.
 */
class PacientesRepositoryTest {

    private val medico = "tobb-m1"
    private val otroMedico = "tobb-m2"
    private val fecha = LocalDate(2026, 3, 10)

    // ---- la lista del médico es solo su cartera ----

    @Test
    fun un_paciente_sin_vinculo_no_aparece_en_la_lista_del_medico_pero_si_en_la_del_admin() = runBlocking {
        val (db, repo) = escena()
        repo.guardar(Paciente("p-propio", "30000001", "ANA", "PROPIA"), vincularA = medico)
        // Como los que dejaba la búsqueda global: guardados en el dispositivo, sin vínculo con el médico.
        repo.guardar(Paciente("tobb-p9", "30000009", "BETO", "AJENO"))
        db.pacientesQueries.upsertPaciente(Paciente("tobb-p10", "30000010", "CARLA", "AJENA").toRow(1L, dirty = false))

        assertEquals(listOf("p-propio"), repo.observarPagina(medico, "", 50).first().map { it.id })
        assertEquals(1L, repo.observarTotal(medico, "").first())
        assertEquals(setOf("p-propio", "tobb-p9", "tobb-p10"), repo.observarPagina(null, "", 50).first().map { it.id }.toSet(), "el admin sigue viendo todos")
        assertEquals(3L, repo.observarTotal(null, "").first())
    }

    @Test
    fun la_busqueda_del_medico_no_encuentra_a_los_que_no_son_suyos() = runBlocking {
        val (_, repo) = escena()
        repo.guardar(Paciente("p-propio", "30000001", "ANA", "PRUEBA"), vincularA = medico)
        repo.guardar(Paciente("tobb-p9", "30000009", "BETO", "PRUEBA"))
        repo.guardar(Paciente("p-del-otro", "30000002", "DORA", "PRUEBA"), vincularA = otroMedico)

        assertEquals(listOf("p-propio"), repo.observarPagina(medico, "prueba", 50).first().map { it.id })
        assertEquals(listOf("p-propio"), repo.buscar("PRUEBA", medico).map { it.id })
        assertEquals(1L, repo.observarTotal(medico, "PRUEBA").first())
        assertTrue(repo.observarPagina(medico, "30000009", 50).first().isEmpty(), "ni por DNI")
    }

    @Test
    fun un_vinculo_dado_de_baja_saca_al_paciente_de_la_lista() = runBlocking {
        val (_, repo) = escena()
        repo.guardar(Paciente("p-1", "30000001", "ANA", "PRUEBA"), vincularA = medico)
        repo.desvincular(medico, "p-1")

        assertTrue(repo.observarPagina(medico, "", 50).first().isEmpty())
    }

    // ---- spec 009 (RF-22, RF-23, RF-23b): sin satélites ni absorbidos; DNI con o sin puntos ----

    @Test
    fun lista_conteo_y_busqueda_no_muestran_satelites_ni_absorbidos() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("tobb-p7", "99000101", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("hc-pediatria-p20", "99000101", "ANA", "PRUEBA"), medico)
        db.marcarGemela("hc-pediatria-p20", principal = "tobb-p7")
        db.sembrar(Paciente("uuid-1", "99000101", "ANA", "PRUEBA"), medico)
        repo.eliminar("uuid-1")
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("uuid-1", EXTRA_UNION, EXTRA_UNIDO_A, "tobb-p7").toRow(1L, dirty = false))

        for (m in listOf(medico, null)) {
            assertEquals(listOf("tobb-p7"), repo.observarPagina(m, "", 50).first().map { it.id }, "lista de $m")
            assertEquals(1L, repo.observarTotal(m, "").first(), "conteo de $m")
            assertEquals(listOf("tobb-p7"), repo.observarPagina(m, "PRUEBA", 50).first().map { it.id }, "por nombre, $m")
            assertEquals(listOf("tobb-p7"), repo.observarPagina(m, "99.000.1", 50).first().map { it.id }, "por DNI, $m")
            assertEquals(1L, repo.observarTotal(m, "99000101").first(), "conteo por DNI, $m")
            assertEquals(listOf("tobb-p7"), repo.buscar("prueba", m).map { it.id }, "buscar, $m")
            assertEquals(listOf("tobb-p7"), repo.buscar("99000", m).map { it.id }, "buscar por DNI, $m")
        }
        assertEquals(listOf("tobb-p7"), repo.buscar("", medico).map { it.id }, "sin texto, la cartera del médico")
        assertEquals(listOf("tobb-p7"), repo.observarDeMedico(medico).first().map { it.id })
    }

    @Test
    fun una_marca_de_satelite_dada_de_baja_ya_no_oculta_al_registro() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("tobb-p7", "99000102", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("hc-pediatria-p20", "99000102", "ANA", "PRUEBA"), medico)
        db.pacientesQueries.upsertPacienteExtra(
            PacienteExtra("hc-pediatria-p20", EXTRA_UNION, EXTRA_GEMELA_DE, "tobb-p7").toRow(1L, deleted = true, dirty = false),
        )
        // Otra clave de la misma especialidad tampoco oculta.
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("tobb-p7", EXTRA_UNION, "otra_marca", "x").toRow(1L, dirty = false))

        assertEquals(2L, repo.observarTotal(medico, "").first())
        assertEquals(2L, repo.observarTotal(null, "").first())
    }

    @Test
    fun el_dni_guardado_con_puntos_se_encuentra_sin_puntos_y_al_reves() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("p-puntos", "99.000.123", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("p-sin", "99000124", "BETO", "PRUEBA"), medico)
        db.sembrar(Paciente("p-espacios", " 99 000 125", "CARLA", "PRUEBA"), medico)
        db.sembrar(Paciente("p-otro", "98000126", "DORA", "PRUEBA"), medico)
        val todos = setOf("p-puntos", "p-sin", "p-espacios")

        for (m in listOf(medico, null)) {
            for (texto in listOf("99000", "99.000", " 99 000 ", "9900", "99.000.12")) {
                assertEquals(todos, repo.observarPagina(m, texto, 50).first().map { it.id }.toSet(), "«$texto», $m")
                assertEquals(3L, repo.observarTotal(m, texto).first(), "conteo «$texto», $m")
                assertEquals(todos, repo.buscar(texto, m).map { it.id }.toSet(), "buscar «$texto», $m")
            }
            assertEquals(listOf("p-puntos"), repo.observarPagina(m, "99000123", 50).first().map { it.id })
            assertEquals(listOf("p-sin"), repo.observarPagina(m, "99.000.124", 50).first().map { it.id })
            assertEquals(listOf("p-espacios"), repo.buscar("99.000.125", m).map { it.id })
        }
    }

    @Test
    fun solo_ceros_no_trae_a_nadie_por_dni_y_solo_puntos_es_la_lista_completa() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("p-cero", "0099000127", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("p-1", "99000128", "BETO", "PRUEBA"), medico)

        for (m in listOf(medico, null)) {
            for (texto in listOf("0", "00")) {
                assertTrue(repo.observarPagina(m, texto, 50).first().isEmpty(), "«$texto», $m")
                assertEquals(0L, repo.observarTotal(m, texto).first(), "conteo «$texto», $m")
                assertTrue(repo.buscar(texto, m).isEmpty(), "buscar «$texto», $m")
            }
            assertEquals(2L, repo.observarTotal(m, "0099").first(), "los ceros de adelante no cuentan, $m")
            assertEquals(2L, repo.observarTotal(m, "009900012").first(), "«009900012» = «9900012», $m")
            assertEquals(2L, repo.observarTotal(m, ". .").first(), "solo puntos y espacios = lista completa, $m")
            assertEquals(2, repo.observarPagina(m, ". .", 50).first().size)
        }
        assertEquals(setOf("p-cero", "p-1"), repo.buscar(". .", medico).map { it.id }.toSet(), "como sin texto: la cartera del médico")
        assertTrue(repo.buscar(". .", null).isEmpty(), "como sin texto: el administrador no recibe a todos")
    }

    @Test
    fun un_cero_en_el_nombre_se_sigue_buscando_como_hoy() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("p-1", "99000129", "ANA0", "PRUEBA"), medico)

        assertEquals(listOf("p-1"), repo.observarPagina(medico, "0", 50).first().map { it.id }, "«0» busca en el nombre")
    }

    @Test
    fun letras_y_numeros_mezclados_se_buscan_como_hoy() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("p-doc", "AB990001", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("p-1", "99000130", "PEREZ 123", "PRUEBA"), medico)

        assertEquals(listOf("p-doc"), repo.observarPagina(medico, "ab99", 50).first().map { it.id }, "documento con letras: prefijo, como hoy")
        assertEquals(listOf("p-1"), repo.buscar("perez 123", medico).map { it.id })
        assertEquals(1L, repo.observarTotal(null, "perez 123").first())
    }

    @Test
    fun el_conteo_coincide_con_las_filas() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("tobb-p7", "99.000.131", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("hc-pediatria-p21", "99000131", "ANA", "PRUEBA"), medico)
        db.marcarGemela("hc-pediatria-p21", principal = "tobb-p7")
        db.sembrar(Paciente("p-2", "99000132", "BETO", "PRUEBA"), medico)
        db.sembrar(Paciente("p-3", "0", "CARLA", "OTRA"), null)
        db.sembrar(Paciente("p-4", "99000133", "DORA", "PRUEBA"), otroMedico)

        for (m in listOf(medico, otroMedico, null)) {
            for (texto in listOf("", "prueba", "99.000", "99000131", "0", "00", ". .", "carla", "perez 123", "9")) {
                assertEquals(
                    repo.observarPagina(m, texto, 50).first().size.toLong(), repo.observarTotal(m, texto).first(), "«$texto», $m",
                )
            }
        }
    }

    // ---- guardar: un DNI que ya existe se asocia, no se pisa ----

    @Test
    fun guardar_con_un_dni_que_ya_esta_en_el_dispositivo_lo_asocia_sin_pisar_sus_datos() = runBlocking {
        val (db, repo) = escena()
        repo.guardar(Paciente("tobb-p9", "30000009", "BETO", "AJENO", telefono = "555", obraSocial = "OS DE TURNOS"))

        val r = repo.guardar(Paciente("uuid-nuevo", "30000009", "otro nombre", "otro apellido", telefono = "111", obraSocial = "OS DEL MEDICO"), vincularA = medico)

        assertEquals("tobb-p9", r.id)
        assertEquals("BETO", r.nombre, "se devuelve la ficha que ya tenía el sistema")
        assertEquals("555", r.telefono)
        assertEquals("OS DE TURNOS", r.obraSocial)
        val enBase = assertNotNull(repo.porId("tobb-p9"))
        assertEquals(r, enBase, "lo escrito por el médico no pisa lo existente")
        assertNull(repo.porId("uuid-nuevo"))
        assertEquals(1, db.filasConDni("30000009"))
        assertEquals(listOf("tobb-p9"), repo.observarPagina(medico, "", 50).first().map { it.id }, "queda asociado al médico")
    }

    @Test
    fun guardar_una_edicion_de_la_propia_ficha_si_actualiza_los_datos() = runBlocking {
        val (_, repo) = escena()
        repo.guardar(Paciente("p-1", "30000001", "ANA", "PRUEBA", telefono = "111"), vincularA = medico)

        repo.guardar(Paciente("p-1", "30000001", "ana", "prueba", telefono = "222"), vincularA = medico)

        assertEquals("222", assertNotNull(repo.porId("p-1")).telefono)
    }

    // ---- reemplazarPorRemoto ----

    @Test
    fun reemplazar_repunta_vinculos_extras_y_todas_las_tablas_con_paciente_id() = runBlocking {
        val (db, repo) = escena()
        db.sembrarFichaConTodo("uuid-1")

        val r = repo.reemplazarPorRemoto("uuid-1", remota())

        assertEquals("tobb-p7", r.id)
        assertNull(repo.porId("uuid-1"), "la ficha local sobrante desaparece")
        assertEquals(1, db.filasConDni("30111222"), "una sola fila con ese DNI")
        assertEquals("tobb-p7", repo.porDni("30111222")?.id)
        // vínculos
        assertTrue(repo.vinculosDe("uuid-1").isEmpty())
        val vinculo = db.pacientesQueries.vinculo(medico, "tobb-p7").uno { it }
        assertNotNull(vinculo, "conserva el vínculo con el médico")
        assertEquals(1L, vinculo.activo)
        assertEquals(0L, vinculo.dirty, "el vínculo con un paciente de turnos no queda dirty")
        assertEquals(listOf("tobb-p7"), repo.observarPagina(medico, "", 50).first().map { it.id })
        // paciente_extra
        assertTrue(db.pacientesQueries.extrasDePaciente("uuid-1", "pediatria").lista { it }.isEmpty())
        assertEquals("12", db.pacientesQueries.extrasDePaciente("tobb-p7", "pediatria").lista { it }.single { it.clave == "hc_paciente_id" }.valor)
        // el resto de las tablas con paciente_id
        assertEquals(0, db.referenciasA("uuid-1").values.sum(), "nada apunta al id viejo: ${db.referenciasA("uuid-1")}")
        assertEquals(TABLAS_CON_PACIENTE_ID.associateWith { 1 }, db.referenciasA("tobb-p7").filterKeys { it in TABLAS_CON_PACIENTE_ID }, "todo apunta al id de turnos")
    }

    @Test
    fun reemplazar_conserva_los_datos_de_turnos_y_no_pisa_con_vacios_lo_local() = runBlocking {
        val (_, repo) = escena()
        repo.guardar(
            Paciente("uuid-1", "30111222", "ANA", "PRUEBA", telefono = "111", mail = "local@ejemplo.test", obraSocial = "OS LOCAL", nombreMadre = "MADRE DE PRUEBA"),
            vincularA = medico,
        )

        val r = repo.reemplazarPorRemoto("uuid-1", Paciente("tobb-p7", "30111222", "ANA MARIA", "PRUEBA", telefono = "222", obraSocial = "OS TURNOS"))

        assertEquals("ANA MARIA", r.nombre)
        assertEquals("222", r.telefono, "mandan los datos de turnos")
        assertEquals("OS TURNOS", r.obraSocial)
        assertEquals("local@ejemplo.test", r.mail, "turnos no trae mail: no se pisa con vacío")
        assertEquals("MADRE DE PRUEBA", r.nombreMadre, "un dato que turnos no conoce se conserva")
        assertEquals(r, repo.porId("tobb-p7"))
    }

    @Test
    fun reemplazar_deja_la_ficha_de_turnos_sin_dirty() = runBlocking {
        val (db, repo) = escena()
        repo.guardar(Paciente("uuid-1", "30111222", "ANA", "PRUEBA"), vincularA = medico)

        repo.reemplazarPorRemoto("uuid-1", remota())

        assertFalse(db.pacientesQueries.pacientesDirty().lista { it.id }.contains("tobb-p7"), "el dueño es turnos: no queda dirty")
    }

    @Test
    fun reemplazar_es_idempotente() = runBlocking {
        val (db, repo) = escena()
        db.sembrarFichaConTodo("uuid-1")

        val primera = repo.reemplazarPorRemoto("uuid-1", remota())
        val vinculosDespues = db.pacientesQueries.vinculosDePaciente("tobb-p7").lista { it.toModel() }
        val referenciasDespues = db.referenciasA("tobb-p7")
        val segunda = repo.reemplazarPorRemoto("uuid-1", remota())

        assertEquals(primera, segunda)
        assertEquals(1, db.filasConDni("30111222"))
        assertEquals(vinculosDespues, db.pacientesQueries.vinculosDePaciente("tobb-p7").lista { it.toModel() })
        assertEquals(referenciasDespues, db.referenciasA("tobb-p7"))
        assertEquals(0, db.referenciasA("uuid-1").values.sum())
    }

    @Test
    fun reemplazar_cuando_la_ficha_de_turnos_ya_estaba_en_el_dispositivo_las_fusiona() = runBlocking {
        val (db, repo) = escena()
        // La remota llegó antes por una sincronización: con su vínculo de otro médico, uno inactivo del propio y un extra de HC.
        db.pacientesQueries.upsertPaciente(Paciente("tobb-p7", "30111222", "ANA", "PRUEBA", telefono = "999").toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(otroMedico, "tobb-p7").toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "tobb-p7", activo = false).toRow(1L, dirty = false))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("tobb-p7", "pediatria", "hc_paciente_id", "12").toRow(1L, dirty = false))
        db.sembrarFichaConTodo("uuid-1", hcPacienteId = "77")

        val r = repo.reemplazarPorRemoto("uuid-1", remota())

        assertEquals("tobb-p7", r.id)
        assertEquals(1, db.filasConDni("30111222"), "queda una sola fila")
        assertNull(repo.porId("uuid-1"))
        val vinculos = db.pacientesQueries.vinculosDePaciente("tobb-p7").lista { it.toModel() }.associateBy { it.medicoId }
        assertEquals(setOf(medico, otroMedico), vinculos.keys, "ni se pierde el del otro médico ni se duplica el propio")
        assertTrue(assertNotNull(vinculos[medico]).activo, "el médico que dio el alta queda activo")
        assertEquals(1, db.vinculosEnBruto("tobb-p7", medico), "la clave (médico, paciente) no se duplica")
        assertEquals("12", db.pacientesQueries.extrasDePaciente("tobb-p7", "pediatria").lista { it }.single { it.clave == "hc_paciente_id" }.valor, "ante un mismo extra gana el que ya estaba con turnos")
        assertEquals(0, db.referenciasA("uuid-1").values.sum(), "nada apunta al id viejo: ${db.referenciasA("uuid-1")}")
        assertEquals(TABLAS_CON_PACIENTE_ID.associateWith { 1 }, db.referenciasA("tobb-p7").filterKeys { it in TABLAS_CON_PACIENTE_ID })
    }

    @Test
    fun reemplazar_si_la_ficha_local_ya_no_esta_solo_guarda_la_de_turnos() = runBlocking {
        val (db, repo) = escena()

        val r = repo.reemplazarPorRemoto("uuid-que-no-existe", remota())

        assertEquals(remota(), r)
        assertEquals(1, db.filasConDni("30111222"))
        assertTrue(repo.vinculosDe("tobb-p7").isEmpty(), "no inventa vínculos")
    }

    @Test
    fun reemplazar_no_toca_a_otros_pacientes() = runBlocking {
        val (db, repo) = escena()
        db.sembrarFichaConTodo("uuid-1")
        db.sembrarFichaConTodo("uuid-otro", dni = "30999888", sufijo = "-otro")

        repo.reemplazarPorRemoto("uuid-1", remota())

        assertNotNull(repo.porId("uuid-otro"))
        assertEquals(TABLAS_CON_PACIENTE_ID.associateWith { 1 }, db.referenciasA("uuid-otro").filterKeys { it in TABLAS_CON_PACIENTE_ID })
        assertEquals(1, db.pacientesQueries.vinculosDePaciente("uuid-otro").lista { it }.size)
    }

    @Test
    fun reemplazar_con_el_mismo_id_solo_actualiza_la_ficha() = runBlocking {
        val (db, repo) = escena()
        db.pacientesQueries.upsertPaciente(Paciente("tobb-p7", "30111222", "ANA", "PRUEBA", telefono = "111").toRow(1L))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "tobb-p7").toRow(1L, dirty = false))

        val r = repo.reemplazarPorRemoto("tobb-p7", remota())

        assertEquals("222", r.telefono)
        assertEquals(listOf("tobb-p7"), repo.observarPagina(medico, "", 50).first().map { it.id })
        assertEquals(1, db.filasConDni("30111222"))
    }

    @Test
    fun reemplazar_respeta_el_bloqueo_de_cualquiera_de_los_dos() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("tobb-p7", "30111222", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("uuid-1", "30111222", "ANA", "PRUEBA"), null)
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "uuid-1", bloqueado = true).toRow(1L))

        repo.reemplazarPorRemoto("uuid-1", remota())

        assertTrue(assertNotNull(repo.vinculosDe("tobb-p7").single { it.medicoId == medico }).bloqueado, "D9: el bloqueo se respeta")
    }

    @Test
    fun reemplazar_deja_al_local_borrado_sin_dirty_y_anota_a_donde_se_unio() = runBlocking {
        val (db, repo, ruta) = escena()
        db.sembrarFichaConTodo("uuid-1")

        repo.reemplazarPorRemoto("uuid-1", remota())

        val (deleted, dirty) = filaPaciente(ruta, "uuid-1")
        assertEquals(1L, deleted)
        assertEquals(0L, dirty, "lo que cambia al unir no queda pendiente de envío (RF-11)")
        val marca = assertNotNull(db.extraEnBruto("uuid-1", EXTRA_UNION, EXTRA_UNIDO_A))
        assertEquals("tobb-p7", marca.valor)
        assertEquals(0L, marca.dirty)
    }

    @Test
    fun reemplazar_con_fichas_distintas_deja_la_de_turnos_y_conserva_la_otra_en_el_absorbido() = runBlocking {
        val (db, repo) = escena()
        db.pacientesQueries.upsertPaciente(Paciente("tobb-p7", "30111222", "ANA", "PRUEBA").toRow(1L, dirty = false))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("tobb-p7", "pediatria", "hc_paciente_id", "12").toRow(1L, dirty = false))
        db.sembrarFichaConTodo("uuid-1", hcPacienteId = "77")

        repo.reemplazarPorRemoto("uuid-1", remota())

        assertEquals("12", db.extraEnBruto("tobb-p7", "pediatria", "hc_paciente_id")?.valor)
        assertEquals("77", db.extraEnBruto("uuid-1", "pediatria", "hc_paciente_id")?.valor, "nada se borra: queda con el registro absorbido")
    }

    // ---- absorber (spec 009: RF-7, RF-8, RF-8b, RF-9, RF-11, RF-14, RF-24) ----

    @Test
    fun absorber_repunta_todas_las_tablas_y_deja_al_absorbido_borrado_con_unido_a() = runBlocking {
        val (db, repo, ruta) = escena()
        db.sembrarFichaConTodo("hc-pediatria-p12", dni = "99000201", dirty = false)
        db.sembrarFichaConTodo("tobb-p7", dni = "99000201", sufijo = "-d", dirty = false)
        val antes = TABLAS_CON_PACIENTE_ID.associateWith { db.referenciasA("hc-pediatria-p12").getValue(it) + db.referenciasA("tobb-p7").getValue(it) }

        val r = repo.absorber(origen = "hc-pediatria-p12", destino = "tobb-p7")

        assertEquals("tobb-p7", r.id)
        assertEquals(TABLAS_CON_PACIENTE_ID.associateWith { 2 }, antes)
        assertEquals(antes, db.referenciasA("tobb-p7").filterKeys { it in TABLAS_CON_PACIENTE_ID }, "los conteos por tabla suman lo mismo")
        assertEquals(0, db.referenciasA("hc-pediatria-p12").values.sum(), "nada apunta al absorbido: ${db.referenciasA("hc-pediatria-p12")}")
        assertNull(repo.porId("hc-pediatria-p12"))
        assertEquals(1L to 0L, filaPaciente(ruta, "hc-pediatria-p12"), "no se borra físicamente ni queda dirty")
        val marca = assertNotNull(db.extraEnBruto("hc-pediatria-p12", EXTRA_UNION, EXTRA_UNIDO_A))
        assertEquals("tobb-p7", marca.valor)
        assertEquals(0L, marca.dirty)
        assertEquals(0L, marca.deleted)
        assertEquals(listOf("tobb-p7"), repo.observarPagina(medico, "", 50).first().map { it.id })
        assertEquals(1, db.vinculosEnBruto("tobb-p7", medico))
    }

    @Test
    fun absorber_conserva_las_fichas_la_elegida_por_medico_la_marca_de_la_104_y_completa_los_datos() = runBlocking {
        val (db, repo) = escena()
        val origen = "hc-pediatria-p12"
        val destino = "tobb-p7"
        db.sembrar(Paciente(origen, "99000202", "ANA", "PRUEBA", telefono = "111", nota = "nota A"), medico)
        db.sembrar(Paciente(destino, "99.000.202", "ANA MARIA", "PRUEBA", mail = "prueba@ejemplo.test", nota = "nota B"), otroMedico)
        db.extraSinDirty(origen, "pediatria", "hc_paciente_id", "12")
        db.extraSinDirty(origen, "pediatria", claveDeFichaElegida(medico), origen)
        db.extraSinDirty(origen, "odontologia", "odo_ficha_completada", "1")
        db.extraSinDirty(destino, "clinica", "hc_paciente_id", "34")
        // Satélite del absorbido (ficha gemela de pediatría) y un registro que ya se había unido a él.
        db.sembrar(Paciente("hc-pediatria-p13", "99000202", "ANA", "PRUEBA"), medico)
        db.extraSinDirty("hc-pediatria-p13", "pediatria", "hc_paciente_id", "13")
        db.marcarGemela("hc-pediatria-p13", principal = origen)
        db.extraSinDirty("uuid-viejo", EXTRA_UNION, EXTRA_UNIDO_A, origen)

        val r = repo.absorber(origen, destino)

        assertEquals("12", db.extraEnBruto(destino, "pediatria", "hc_paciente_id")?.valor, "el vínculo con cada ficha se conserva")
        assertEquals("34", db.extraEnBruto(destino, "clinica", "hc_paciente_id")?.valor)
        assertEquals("1", db.extraEnBruto(destino, "odontologia", "odo_ficha_completada")?.valor, "la marca de la 104 RF-75b")
        assertEquals(destino, db.extraEnBruto(destino, "pediatria", claveDeFichaElegida(medico))?.valor, "la elegida apunta al registro dueño de la ficha")
        assertEquals(destino, db.extraEnBruto("hc-pediatria-p13", EXTRA_UNION, EXTRA_GEMELA_DE)?.valor, "el satélite pasa al que queda")
        assertEquals(destino, db.extraEnBruto("uuid-viejo", EXTRA_UNION, EXTRA_UNIDO_A)?.valor)
        assertEquals("13", db.extraEnBruto("hc-pediatria-p13", "pediatria", "hc_paciente_id")?.valor, "el satélite conserva su ficha")
        // RF-8, RF-8b, T9: los datos y el DNI del que queda; los vacíos se completan; las notas distintas, las dos.
        assertEquals("99.000.202", r.dni)
        assertEquals("ANA MARIA", r.nombre)
        assertEquals("111", r.telefono)
        assertEquals("prueba@ejemplo.test", r.mail)
        assertEquals("nota B\nnota A", r.nota)
        assertEquals(r, repo.porId(destino))
        assertEquals(setOf(medico, otroMedico), repo.vinculosDe(destino).map { it.medicoId }.toSet(), "RF-24: en la lista de cada médico")
        assertEquals(1L, repo.observarTotal(null, "").first(), "el satélite sigue oculto")
    }

    @Test
    fun absorber_respeta_el_bloqueo_y_deja_activo_si_alguno_lo_estaba() = runBlocking {
        val (db, repo) = escena()
        val tercero = "tobb-m3"
        db.sembrar(Paciente("p-a", "99000203", "ANA", "PRUEBA"), null)
        db.sembrar(Paciente("p-b", "99000203", "ANA", "PRUEBA"), null)
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "p-a", bloqueado = true).toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(otroMedico, "p-a", activo = false).toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(tercero, "p-a").toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "p-b").toRow(1L, dirty = false))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(otroMedico, "p-b").toRow(1L, dirty = false))

        repo.absorber(origen = "p-a", destino = "p-b")

        val vinculos = repo.vinculosDe("p-b").associateBy { it.medicoId }
        assertEquals(setOf(medico, otroMedico, tercero), vinculos.keys)
        assertTrue(vinculos.getValue(medico).bloqueado, "D9")
        assertTrue(vinculos.getValue(otroMedico).activo, "activo si alguno lo estaba")
        assertTrue(vinculos.getValue(tercero).activo)
        assertTrue(repo.vinculosDe("p-a").isEmpty())
    }

    @Test
    fun absorber_no_deja_nada_nuevo_dirty_y_lo_pendiente_sigue_pendiente() = runBlocking {
        val (db, repo) = escena()
        db.sembrarFichaConTodo("p-a", dni = "99000204", dirty = false)
        db.sembrarFichaConTodo("p-b", dni = "99000204", sufijo = "-d", dirty = false)
        // Pendiente de envío del que queda y del absorbido (una consulta sin enviar sigue su camino, RF-9).
        db.pacientesQueries.upsertPaciente(Paciente("p-b", "99000204", "ANA", "PRUEBA", telefono = "111").toRow(1L, dirty = true))
        db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, "p-b").toRow(1L, dirty = true))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("p-b", "pediatria", "solo_destino", "x").toRow(1L, dirty = true))
        db.historiaClinicaQueries.upsertConsulta(Consulta("consulta-d", "p-b", medico, "pediatria", "control", fecha).toRow(1L, dirty = true))
        db.historiaClinicaQueries.upsertConsulta(Consulta("consulta", "p-a", medico, "pediatria", "control", fecha).toRow(1L, dirty = true))
        val antes = db.sucios()

        repo.absorber(origen = "p-a", destino = "p-b")

        assertEquals(antes, db.sucios(), "ni se agrega ni se pierde nada pendiente")
        assertEquals(setOf("p-b"), db.historiaClinicaQueries.consultasDirty().lista { it.paciente_id }.toSet())
    }

    @Test
    fun una_falla_a_mitad_de_absorber_deja_todo_como_estaba() = runBlocking {
        val (db, repo, ruta) = escena()
        db.sembrarFichaConTodo("p-a", dni = "99000205", dirty = false)
        db.sembrarFichaConTodo("p-b", dni = "99000205", sufijo = "-d", dirty = false)
        db.extraSinDirty("p-a", "clinica", "hc_paciente_id", "34")
        val antes = volcado(ruta)

        assertFailsWith<IllegalStateException> { repo.absorber("p-a", "p-b") { error("corte a mitad de la unión") } }

        assertEquals(antes, volcado(ruta), "RF-14: todo o nada")
        assertNotNull(repo.porId("p-a"), "se reintenta en la pasada siguiente")
        Unit
    }

    @Test
    fun absorber_no_mezcla_fichas_distintas_de_la_misma_hc() = runBlocking {
        val (db, repo, ruta) = escena()
        db.sembrarFichaConTodo("p-a", dni = "99000206", hcPacienteId = "12", dirty = false)
        db.sembrarFichaConTodo("p-b", dni = "99000206", sufijo = "-d", hcPacienteId = "13", dirty = false)
        val antes = volcado(ruta)

        assertFailsWith<FichasDistintasAlUnir> { repo.absorber("p-a", "p-b") }

        assertEquals(antes, volcado(ruta), "fichas gemelas: no se absorbe (es satélite)")
    }

    @Test
    fun absorber_un_vinculo_dado_de_baja_no_choca_con_una_ficha() = runBlocking {
        val (db, repo) = escena()
        db.sembrar(Paciente("p-a", "99000207", "ANA", "PRUEBA"), medico)
        db.sembrar(Paciente("p-b", "99000207", "ANA", "PRUEBA"), medico)
        db.extraSinDirty("p-a", "pediatria", "hc_paciente_id", "12")
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("p-b", "pediatria", "hc_paciente_id", "13").toRow(1L, deleted = true, dirty = false))

        repo.absorber("p-a", "p-b")

        val ficha = assertNotNull(db.extraEnBruto("p-b", "pediatria", "hc_paciente_id"))
        assertEquals("12", ficha.valor, "la ficha vigente reemplaza al vínculo descartado")
        assertEquals(0L, ficha.deleted)
    }

    @Test
    fun absorber_de_nuevo_solo_repunta_los_restos() = runBlocking {
        val (db, repo) = escena()
        db.sembrarFichaConTodo("p-a", dni = "99000208", dirty = false)
        db.sembrarFichaConTodo("p-b", dni = "99000208", sufijo = "-d", dirty = false)
        val primera = repo.absorber("p-a", "p-b")
        // Una pestaña vieja escribe con el id absorbido.
        db.historiaClinicaQueries.upsertConsulta(Consulta("consulta-resto", "p-a", medico, "pediatria", "control", fecha).toRow(2L))

        val segunda = repo.absorber("p-a", "p-b")

        assertEquals(primera, segunda)
        assertEquals(0, db.referenciasA("p-a").values.sum())
        assertEquals(3, db.referenciasA("p-b").getValue("consulta"))
        assertEquals("p-b", db.extraEnBruto("p-a", EXTRA_UNION, EXTRA_UNIDO_A)?.valor)
    }

    @Test
    fun absorber_hacia_un_registro_que_no_esta_no_hace_nada() = runBlocking {
        val (db, repo, ruta) = escena()
        db.sembrarFichaConTodo("p-a", dni = "99000209", dirty = false)
        val antes = volcado(ruta)

        assertFailsWith<IllegalArgumentException> { repo.absorber("p-a", "p-que-no-esta") }

        assertEquals(antes, volcado(ruta))
    }

    // ---- armado ----

    private fun remota() = Paciente("tobb-p7", "30111222", "ANA MARIA", "PRUEBA", telefono = "222", obraSocial = "OS TURNOS")

    private data class Escena(val db: Salud360Db, val repo: PacientesRepository, val ruta: String)

    private suspend fun escena(): Escena {
        val archivo = File.createTempFile("salud360-pacientes", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        return Escena(db, PacientesRepository(db), archivo.absolutePath)
    }

    /** Todas las filas (también las borradas) de las tablas que toca la unión, leídas por otra conexión. */
    private fun volcado(ruta: String): Map<String, List<String>> = DriverManager.getConnection("jdbc:sqlite:$ruta").use { con ->
        (TABLAS_CON_PACIENTE_ID + setOf("paciente", "paciente_extra", "medico_paciente")).associateWith { tabla ->
            con.createStatement().use { st ->
                st.executeQuery("SELECT * FROM $tabla").use { rs ->
                    val columnas = rs.metaData.columnCount
                    buildList { while (rs.next()) add((1..columnas).joinToString("|") { rs.getString(it).orEmpty() }) }.sorted()
                }
            }
        }
    }

    /** Lo pendiente de envío, sin el id del paciente (que cambia al unir): qué fila de qué tabla está `dirty`. */
    private suspend fun Salud360Db.sucios(): Set<String> = buildSet {
        pacientesQueries.pacientesDirty().lista { it }.forEach { add("paciente:${it.id}:${it.deleted}") }
        pacientesQueries.pacienteExtrasDirty().lista { it }.forEach { add("extra:${it.especialidad}/${it.clave}=${it.valor}") }
        pacientesQueries.medicoPacientesDirty().lista { it }.forEach { add("vinculo:${it.medico_id}") }
        turnosQueries.turnosDirty().lista { it }.forEach { add("turno:${it.id}") }
        turnosQueries.recetasDirty().lista { it }.forEach { add("receta:${it.id}") }
        historiaClinicaQueries.consultasDirty().lista { it }.forEach { add("consulta:${it.id}") }
        historiaClinicaQueries.antecedentesDirty().lista { it }.forEach { add("antecedente:${it.id}") }
        historiaClinicaQueries.registrosDirty().lista { it }.forEach { add("registro:${it.id}") }
        historiaClinicaQueries.laboratoriosDirty().lista { it }.forEach { add("laboratorio:${it.id}") }
        historiaClinicaQueries.archivosDirty().lista { it }.forEach { add("archivo:${it.id}") }
        historiaClinicaQueries.pendientesDirty().lista { it }.forEach { add("pendiente:${it.id}") }
        historiaClinicaQueries.vacunasDirty().lista { it }.forEach { add("vacuna:${it.id}") }
    }

    /** `deleted` y `dirty` de la fila del paciente, aunque esté borrada (leída por otra conexión). */
    private fun filaPaciente(ruta: String, id: String): Pair<Long, Long> = DriverManager.getConnection("jdbc:sqlite:$ruta").use { con ->
        con.prepareStatement("SELECT deleted, dirty FROM paciente WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> assertTrue(rs.next(), "fila de $id"); rs.getLong(1) to rs.getLong(2) }
        }
    }

    private suspend fun Salud360Db.extraEnBruto(pacienteId: String, especialidad: String, clave: String) =
        pacientesQueries.extraPorClave(pacienteId, especialidad, clave).uno { it }

    private suspend fun Salud360Db.extraSinDirty(pacienteId: String, especialidad: String, clave: String, valor: String) {
        pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, clave, valor).toRow(1L, dirty = false))
    }

    /** Filas no borradas con ese DNI. */
    /** Guarda el registro tal cual (sin la regla de `guardar` que reutiliza el mismo DNI) y, si hay [medicoId], su vínculo. */
    private suspend fun Salud360Db.sembrar(p: Paciente, medicoId: String?) {
        pacientesQueries.upsertPaciente(p.toRow(1L, dirty = false))
        medicoId?.let { pacientesQueries.upsertMedicoPaciente(MedicoPaciente(it, p.id).toRow(1L, dirty = false)) }
    }

    /** Marca [id] como satélite de [principal] (spec 009, fichas gemelas), como lo hará el unificador: sin `dirty`. */
    private suspend fun Salud360Db.marcarGemela(id: String, principal: String) {
        pacientesQueries.upsertPacienteExtra(PacienteExtra(id, EXTRA_UNION, EXTRA_GEMELA_DE, principal).toRow(1L, dirty = false))
    }

    private suspend fun Salud360Db.filasConDni(dni: String): Int =
        pacientesQueries.pacientes().lista { it }.count { it.dni == dni }

    /** Filas de `medico_paciente` (incluso las borradas) de ese par. */
    private suspend fun Salud360Db.vinculosEnBruto(pacienteId: String, medicoId: String): Int =
        pacientesQueries.vinculosDePaciente(pacienteId).lista { it }.count { it.medico_id == medicoId }

    /** Cuántas filas de cada tabla con `paciente_id` apuntan a ese paciente (con las consultas que ve el resto del código). */
    private suspend fun Salud360Db.referenciasA(id: String): Map<String, Int> = mapOf(
        "turno" to turnosQueries.turnosDePaciente(id).lista { it }.size,
        "receta" to turnosQueries.recetasDeMedico(medico).lista { it.paciente_id }.count { it == id },
        "consulta" to historiaClinicaQueries.consultasDePacienteTodas(id).lista { it }.size,
        "antecedente" to historiaClinicaQueries.antecedentesDePaciente(id, "pediatria").lista { it }.size,
        "registro_clinico" to historiaClinicaQueries.registrosDePacienteTodos(id, "pediatria").lista { it }.size,
        "laboratorio" to historiaClinicaQueries.laboratoriosDePaciente(id, "pediatria", "general").lista { it }.size,
        "archivo" to historiaClinicaQueries.archivosDePacienteTodos(id).lista { it }.size,
        "pendiente" to historiaClinicaQueries.pendientesDePaciente(id, medico).lista { it }.size,
        "vacuna_aplicada" to historiaClinicaQueries.vacunasDePaciente(id).lista { it }.size,
    )

    /**
     * Deja una ficha local con un vínculo, dos extras y una fila en cada tabla que referencia a `paciente_id`.
     * Los ids de las filas llevan el sufijo para poder sembrar dos pacientes en la misma base.
     */
    private suspend fun Salud360Db.sembrarFichaConTodo(
        id: String, dni: String = "30111222", sufijo: String = "", hcPacienteId: String = "12", dirty: Boolean = true,
    ) {
        val ahora = 1L
        pacientesQueries.upsertPaciente(Paciente(id, dni, "ANA", "PRUEBA", telefono = "111").toRow(ahora, dirty = dirty))
        pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, id).toRow(ahora, dirty = dirty))
        pacientesQueries.upsertPacienteExtra(PacienteExtra(id, "pediatria", "hc_paciente_id", hcPacienteId).toRow(ahora, dirty = dirty))
        pacientesQueries.upsertPacienteExtra(PacienteExtra(id, "pediatria", "solo_local", "dato").toRow(ahora, dirty = dirty))
        turnosQueries.upsertTurno(Turno("turno$sufijo", id, medico, "tobb-c1", fecha, LocalTime(9, 0)).toRow(ahora, dirty = dirty))
        turnosQueries.upsertReceta(Receta("receta$sufijo", id, medico, null, "motivo de prueba").toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertConsulta(Consulta("consulta$sufijo", id, medico, "pediatria", "control", fecha).toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertAntecedente(Antecedente("antecedente$sufijo", id, "pediatria", "personales", "asma").toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertRegistro(RegistroClinico("registro$sufijo", id, null, "pediatria", "estudio").toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertLaboratorio(Laboratorio("laboratorio$sufijo", id, null, "pediatria", "general", fecha).toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertArchivo(Archivo("archivo$sufijo", id, null, null, "estudios", "estudio.pdf", "application/pdf").toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertPendiente(Pendiente("pendiente$sufijo", id, medico, "pedir estudio").toRow(ahora, dirty = dirty))
        historiaClinicaQueries.upsertVacuna(VacunaAplicada("vacuna$sufijo", id, "BCG").toRow(ahora, dirty = dirty))
    }

    private companion object {
        /** Las tablas locales con una columna `paciente_id` que la fusión tiene que repuntar (sin contar `paciente_extra` ni `medico_paciente`). */
        val TABLAS_CON_PACIENTE_ID = setOf(
            "turno", "receta", "consulta", "antecedente", "registro_clinico", "laboratorio", "archivo", "pendiente", "vacuna_aplicada",
        )
    }
}
