package com.salud360.core.data.repos

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.salud360.core.data.hcgeneral.ResultadoVinculo
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.HcPacienteRequest
import com.salud360.core.data.network.hc.HcResolverRespuesta
import com.salud360.core.data.network.hc.PacientesHcApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PaginaCartera
import com.salud360.core.data.odontologia.MotivoSinVinculo
import com.salud360.core.data.odontologia.TextosVinculoOdontologia
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.lista
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.pacientes.Sexo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La cartera y el vínculo de odontología **por DNI** en [PacientesHcRepository] (spec 102, T10, RF-21 a RF-29c), sobre una
 * base SQLite de verdad en un archivo temporal y una API falsa. Nada de lo que se guarda queda `dirty` (RF-29b): si quedara,
 * `SyncEngine` lo mandaría a turnos.
 */
class PacientesHcRepositoryPorDniTest {

    private val medico = "tobb-m1"
    private val odo = "odontologia"

    private class ApiFalsa(var fichas: List<HcPacienteFicha> = emptyList()) : PacientesHcApi {
        var falloEnPagina: Int? = null
        var falloAlBuscar: Throwable? = null
        val busquedas = mutableListOf<String>()
        var paginas = 0

        override suspend fun pagina(desde: Int, limite: Int): PaginaCartera {
            if (falloEnPagina == paginas++) throw TobbException(0, "red", "sin conexión")
            val pagina = fichas.drop(desde).take(limite)
            return PaginaCartera(pagina, desde + pagina.size < fichas.size)
        }

        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> {
            busquedas += dni
            falloAlBuscar?.let { throw it }
            return fichas.filter { it.dni.filter(Char::isDigit).trimStart('0') == dni.filter(Char::isDigit).trimStart('0') }
        }

        override suspend fun resolver(pedido: HcPacienteRequest, elegida: Long?): HcResolverRespuesta =
            error("odontología no resuelve pacientes")
    }

    private fun ficha(id: Long, dni: String, sexo: String? = "F") = HcPacienteFicha(
        id = id, nombre = "NOMBRE $id", apellido = "PRUEBA", dni = dni, sexo = sexo, fechaNacimiento = "1990-05-04",
        telefono = "tel web $id", mail = "web$id@ejemplo.test", domicilio = "Calle $id", localidad = "Bahía",
        obraSocial = "OS", numeroAfiliado = "99", obraSocialPlan = "P1",
    )

    private fun conBase(bloque: suspend (Salud360Db, SqlDriver) -> Unit) {
        val archivo = File.createTempFile("salud360-odo-cartera", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver), driver)
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private fun repo(db: Salud360Db, api: PacientesHcApi) = PacientesHcRepository(
        db, PacientesHcApis(mapOf(odo to api)), mapOf(odo to "Odontología"),
        esperar = {}, estrategias = mapOf(odo to EstrategiaCartera.POR_DNI),
    )

    private suspend fun paciente(db: Salud360Db, p: Paciente, dirty: Boolean = false, delMedico: Boolean = true) {
        db.pacientesQueries.upsertPaciente(p.toRow(1, dirty = dirty))
        if (delMedico) db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, p.id).toRow(1, dirty = false))
    }

    private suspend fun leer(db: Salud360Db, id: String): Paciente? = db.pacientesQueries.pacientePorId(id).uno { it.toModel() }

    private fun contar(driver: SqlDriver, sql: String): Long =
        driver.executeQuery(null, sql, { c -> QueryResult.Value(if (c.next().value) c.getLong(0) ?: 0L else 0L) }, 0).value

    private fun nadaDirty(driver: SqlDriver, salvo: String = "''") {
        assertEquals(0L, contar(driver, "SELECT count(*) FROM paciente WHERE dirty = 1 AND id NOT IN ($salvo)"), "paciente dirty")
        assertEquals(0L, contar(driver, "SELECT count(*) FROM paciente_extra WHERE dirty = 1"), "paciente_extra dirty")
        assertEquals(0L, contar(driver, "SELECT count(*) FROM medico_paciente WHERE dirty = 1"), "medico_paciente dirty")
    }

    // ---------- Cartera (RF-27, RF-29, RF-29b) ----------

    @Test
    fun la_ficha_que_coincide_con_un_paciente_de_la_app_lo_vincula_y_completa_sus_vacios() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30.111.222", nombre = "Ana", apellido = "Turnos", telefono = "111"))
        val api = ApiFalsa(listOf(ficha(10, "30111222")))
        assertEquals(1, repo(db, api).traerCartera(medico, odo))
        val r = repo(db, api)
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
        val p = leer(db, "tobb-p1")!!
        assertEquals("Ana", p.nombre); assertEquals("Turnos", p.apellido); assertEquals("111", p.telefono); assertEquals("30.111.222", p.dni)
        assertEquals(Sexo.F, p.sexo); assertEquals(LocalDate(1990, 5, 4), p.fechaNacimiento)
        assertEquals("web10@ejemplo.test", p.mail); assertEquals("Calle 10", p.domicilio); assertEquals("OS", p.obraSocial)
        // Ningún paciente nuevo: es el de la app.
        assertEquals(1L, contar(driver, "SELECT count(*) FROM paciente"))
        nadaDirty(driver)
    }

    @Test
    fun el_paciente_de_la_app_que_no_estaba_en_la_lista_del_medico_pasa_a_estarlo() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"), delMedico = false)
        repo(db, ApiFalsa(listOf(ficha(10, "30111222")))).traerCartera(medico, odo)
        assertEquals(1L, contar(driver, "SELECT count(*) FROM medico_paciente WHERE medico_id = '$medico' AND paciente_id = 'tobb-p1'"))
        nadaDirty(driver)
    }

    @Test
    fun la_ficha_sin_paciente_de_la_app_se_agrega_con_su_id_propio() = conBase { db, driver ->
        repo(db, ApiFalsa(listOf(ficha(11, "30111999")))).traerCartera(medico, odo)
        val p = leer(db, "hc-odontologia-p11")!!
        assertEquals("30111999", p.dni); assertEquals("NOMBRE 11", p.nombre); assertEquals(Sexo.F, p.sexo)
        assertEquals(11L, repo(db, ApiFalsa()).fichaConocida("hc-odontologia-p11", odo))
        assertEquals(1L, contar(driver, "SELECT count(*) FROM medico_paciente WHERE paciente_id = 'hc-odontologia-p11'"))
        nadaDirty(driver)
    }

    @Test
    fun la_ficha_que_coincide_con_varios_pacientes_se_agrega_aparte_sin_vincular_a_ninguno() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111333", nombre = "Uno", apellido = "A"))
        paciente(db, Paciente(id = "tobb-p2", dni = "30.111.333", nombre = "Dos", apellido = "B"))
        val r = repo(db, ApiFalsa(listOf(ficha(12, "30111333"))))
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("tobb-p1", odo))
        assertNull(r.fichaConocida("tobb-p2", odo))
        assertEquals(12L, r.fichaConocida("hc-odontologia-p12", odo))
        assertEquals("Uno", leer(db, "tobb-p1")!!.nombre)
        assertNull(leer(db, "tobb-p1")!!.sexo)
        nadaDirty(driver)
    }

    @Test
    fun un_paciente_de_la_app_con_cambios_sin_enviar_se_vincula_pero_no_se_completa() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"), dirty = true)
        val r = repo(db, ApiFalsa(listOf(ficha(10, "30111222"))))
        r.traerCartera(medico, odo)
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
        // Completarlo lo mandaría a turnos junto con lo que el médico cambió: se deja como está.
        assertNull(leer(db, "tobb-p1")!!.sexo)
        assertEquals(1L, contar(driver, "SELECT dirty FROM paciente WHERE id = 'tobb-p1'"))
        nadaDirty(driver, salvo = "'tobb-p1'")
    }

    @Test
    fun repetir_la_cartera_no_duplica_ni_ensucia() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        val api = ApiFalsa(listOf(ficha(10, "30111222"), ficha(11, "30111999")) + (100L..450L).map { ficha(it, "${40_000_000 + it}") })
        repeat(2) { repo(db, api).traerCartera(medico, odo) }
        assertEquals(1L + 1 + 351, contar(driver, "SELECT count(*) FROM paciente"))
        assertEquals(353L, contar(driver, "SELECT count(*) FROM paciente_extra WHERE especialidad = 'odontologia' AND clave = 'hc_paciente_id' AND deleted = 0"))
        nadaDirty(driver)
    }

    @Test
    fun un_paciente_propio_que_ya_estaba_no_se_pisa_con_la_ficha() = conBase { db, _ ->
        val r = repo(db, ApiFalsa(listOf(ficha(11, "30111999"))))
        r.traerCartera(medico, odo)
        db.pacientesQueries.upsertPaciente(leer(db, "hc-odontologia-p11")!!.copy(telefono = "cargado en la app").toRow(2, dirty = false))
        repo(db, ApiFalsa(listOf(ficha(11, "30111999").copy(telefono = "")))).traerCartera(medico, odo)
        assertEquals("cargado en la app", leer(db, "hc-odontologia-p11")!!.telefono)
    }

    // ---------- Con la unión de la spec 009 (102 RF-25 y RF-27 modificadas, 009 RF-12, RF-15, RF-19) ----------

    private fun unificador(db: Salud360Db) = UnificadorDePacientes(db, PacientesRepository(db), PacientesEnUso(), setOf(odo))

    private fun vivos(driver: SqlDriver): List<String> =
        driver.executeQuery(null, "SELECT id FROM paciente WHERE deleted = 0 ORDER BY id", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(c.getString(0).orEmpty()) })
        }, 0).value

    private suspend fun gemelaDe(db: Salud360Db, id: String): String? =
        db.pacientesQueries.extraPorClave(id, EXTRA_UNION, EXTRA_GEMELA_DE).uno { it }?.takeIf { it.deleted == 0L }?.valor

    @Test
    fun dos_fichas_unibles_con_el_mismo_dni_quedan_como_principal_y_satelite_sin_el_aviso_de_varias_fichas() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        val api = ApiFalsa(listOf(ficha(10, "30111222"), ficha(11, "30.111.222")))
        val r = repo(db, api)
        r.traerCartera(medico, odo)
        unificador(db).unificar()

        assertEquals(listOf("hc-odontologia-p11", "tobb-p1"), vivos(driver))
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
        assertEquals(11L, r.fichaConocida("hc-odontologia-p11", odo))
        assertEquals("tobb-p1", gemelaDe(db, "hc-odontologia-p11"), "la otra ficha queda como gemela (RF-15)")
        assertEquals(VinculoPorDni.Vinculado(10), r.vinculoPorDni("tobb-p1", odo), "sin el aviso de «varias fichas»")
        assertTrue(api.busquedas.isEmpty())
        assertEquals(listOf("tobb-p1"), PacientesRepository(db).observarPagina(medico, "", 50).first().map { it.id }, "una fila")
        nadaDirty(driver)
    }

    @Test
    fun dos_fichas_no_unibles_con_el_mismo_dni_no_se_vinculan_y_avisan_como_la_102() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        // Madre e hijo con el mismo DNI: fechas distintas (009 RF-5, RF-19).
        val api = ApiFalsa(listOf(ficha(10, "30111222"), ficha(11, "30111222").copy(fechaNacimiento = "2018-02-03")))
        val r = repo(db, api)
        r.traerCartera(medico, odo)
        unificador(db).unificar()

        assertEquals(listOf("hc-odontologia-p10", "hc-odontologia-p11", "tobb-p1"), vivos(driver))
        assertNull(r.fichaConocida("tobb-p1", odo))
        assertNull(gemelaDe(db, "hc-odontologia-p11"))
        assertNull(leer(db, "tobb-p1")!!.fechaNacimiento, "no se completa con ninguna de las dos")
        val v = r.vinculoPorDni("tobb-p1", odo)
        assertEquals(MotivoSinVinculo.VARIAS_FICHAS, (v as VinculoPorDni.SinVincular).motivo)
        assertEquals(TextosVinculoOdontologia.variasFichas("30111222"), v.mensaje)
        nadaDirty(driver)
    }

    @Test
    fun repetir_la_cartera_despues_de_unir_no_recrea_ni_vuelve_a_unir() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        val api = ApiFalsa(listOf(ficha(10, "30111222"), ficha(11, "30111222"), ficha(12, "30111999")))
        val u = unificador(db)
        repo(db, api).traerCartera(medico, odo)
        u.unificar()
        val antes = vivos(driver)

        repeat(2) { repo(db, api).traerCartera(medico, odo) }

        assertEquals(antes, vivos(driver))
        assertEquals(1L, contar(driver, "SELECT count(*) FROM paciente WHERE id = 'hc-odontologia-p10' AND deleted = 1"), "el absorbido no revive")
        assertEquals(0, u.unificar().let { it.absorbidos + it.satelites + it.repuntados })
        assertEquals(10L, repo(db, api).fichaConocida("tobb-p1", odo))
        nadaDirty(driver)
    }

    @Test
    fun una_ficha_con_el_dni_de_un_principal_y_su_satelite_va_con_el_principal() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        paciente(db, Paciente(id = "hc-pediatria-p5", dni = "30.111.222", nombre = "Ana", apellido = "Pediatria"))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("hc-pediatria-p5", EXTRA_UNION, EXTRA_GEMELA_DE, "tobb-p1").toRow(1, dirty = false))
        val r = repo(db, ApiFalsa(listOf(ficha(10, "30111222"))))
        r.traerCartera(medico, odo)

        assertEquals(10L, r.fichaConocida("tobb-p1", odo), "el satélite no cuenta como otro paciente con ese DNI")
        assertEquals(listOf("hc-pediatria-p5", "tobb-p1"), vivos(driver))
        nadaDirty(driver)
    }

    @Test
    fun una_ficha_nueva_de_un_paciente_que_ya_tiene_otra_va_con_su_id_propio() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val r = repo(db, ApiFalsa(listOf(ficha(11, "30111222"))))
        r.traerCartera(medico, odo)
        assertEquals(11L, r.fichaConocida("hc-odontologia-p11", odo), "nunca se mezclan dos fichas en un registro")
        assertTrue(db.pacientesQueries.extrasDePacienteTodas("tobb-p1").lista { it }.none { it.valor == "11" })
        nadaDirty(driver)
    }

    // ---------- Descartar el vínculo (RF-29c) ----------

    private suspend fun vincular(db: Salud360Db, pacienteId: String, fichaId: Long) =
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, odo, "hc_paciente_id", fichaId.toString()).toRow(1, dirty = false))

    @Test
    fun una_cartera_completa_sin_la_ficha_vinculada_descarta_el_vinculo() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val api = ApiFalsa(listOf(ficha(11, "30111999")))
        val r = repo(db, api)
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("tobb-p1", odo))
        // La próxima vez vuelve a buscar por DNI y, mientras no aparezca, avisa que ya no está vinculado.
        assertEquals(
            VinculoPorDni.SinVincular(MotivoSinVinculo.YA_NO_VINCULADO, TextosVinculoOdontologia.YA_NO_VINCULADO),
            r.vinculoPorDni("tobb-p1", odo),
        )
        assertEquals(listOf("30111222"), api.busquedas)
        nadaDirty(driver)
    }

    @Test
    fun una_cartera_completa_con_la_ficha_con_otro_dni_descarta_el_vinculo() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val r = repo(db, ApiFalsa(listOf(ficha(10, "30111888"))))
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("tobb-p1", odo))
        nadaDirty(driver)
    }

    @Test
    fun un_propio_cuya_ficha_cambio_de_dni_se_desvincula_y_no_se_vuelve_a_vincular_solo() = conBase { db, _ ->
        repo(db, ApiFalsa(listOf(ficha(11, "30111999")))).traerCartera(medico, odo)
        val r = repo(db, ApiFalsa(listOf(ficha(11, "30111777"))))
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("hc-odontologia-p11", odo))
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("hc-odontologia-p11", odo))
        assertEquals("30111999", leer(db, "hc-odontologia-p11")!!.dni)
    }

    @Test
    fun una_cartera_que_falla_a_mitad_de_camino_no_descarta_nada() = conBase { db, _ ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val api = ApiFalsa((100L..450L).map { ficha(it, "${40_000_000 + it}") }).apply { falloEnPagina = 1 }
        val r = repo(db, api)
        assertFailsWith<TobbException> { r.traerCartera(medico, odo) }
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
    }

    @Test
    fun si_la_ficha_vuelve_a_aparecer_con_el_mismo_dni_se_vuelve_a_vincular() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val r = repo(db, ApiFalsa(emptyList()))
        r.traerCartera(medico, odo)
        assertNull(r.fichaConocida("tobb-p1", odo))
        repo(db, ApiFalsa(listOf(ficha(10, "30111222")))).traerCartera(medico, odo)
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
        assertEquals(0L, contar(driver, "SELECT count(*) FROM paciente_extra WHERE clave = 'hc_vinculo_descartado' AND deleted = 0"))
        nadaDirty(driver)
    }

    @Test
    fun los_vinculos_de_otro_medico_no_se_tocan() = conBase { db, _ ->
        paciente(db, Paciente(id = "tobb-p9", dni = "30111222", nombre = "Otro", apellido = "Medico"), delMedico = false)
        vincular(db, "tobb-p9", 90)
        val r = repo(db, ApiFalsa(emptyList()))
        r.traerCartera(medico, odo)
        assertEquals(90L, r.fichaConocida("tobb-p9", odo))
    }

    // ---------- Vínculo de un paciente (RF-21 a RF-25) ----------

    @Test
    fun con_el_vinculo_guardado_no_se_busca() = conBase { db, _ ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        vincular(db, "tobb-p1", 10)
        val api = ApiFalsa()
        assertEquals(VinculoPorDni.Vinculado(10), repo(db, api).vinculoPorDni("tobb-p1", odo))
        assertTrue(api.busquedas.isEmpty())
    }

    @Test
    fun una_sola_ficha_vincula_y_queda_guardado_sin_pendiente_de_envio() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30.111.222", nombre = "Ana", apellido = "Turnos"))
        val api = ApiFalsa(listOf(ficha(10, "30111222")))
        val r = repo(db, api)
        assertEquals(VinculoPorDni.Vinculado(10), r.vinculoPorDni("tobb-p1", odo))
        assertEquals(listOf("30111222"), api.busquedas)
        assertEquals(10L, r.fichaConocida("tobb-p1", odo))
        // La segunda vez no vuelve a buscar.
        r.vinculoPorDni("tobb-p1", odo)
        assertEquals(1, api.busquedas.size)
        nadaDirty(driver)
    }

    @Test
    fun dni_invalido_no_busca() = conBase { db, _ ->
        paciente(db, Paciente(id = "tobb-p1", dni = "12A", nombre = "Ana", apellido = "Turnos"))
        val api = ApiFalsa()
        val r = repo(db, api).vinculoPorDni("tobb-p1", odo)
        assertEquals(MotivoSinVinculo.DOCUMENTO_INVALIDO, (r as VinculoPorDni.SinVincular).motivo)
        assertTrue(api.busquedas.isEmpty())
    }

    @Test
    fun ninguna_o_varias_fichas_no_vinculan() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        val ninguna = repo(db, ApiFalsa()).vinculoPorDni("tobb-p1", odo)
        assertEquals(MotivoSinVinculo.SIN_FICHA, (ninguna as VinculoPorDni.SinVincular).motivo)
        val varias = repo(db, ApiFalsa(listOf(ficha(10, "30111222"), ficha(11, "30111222")))).vinculoPorDni("tobb-p1", odo)
        assertEquals(MotivoSinVinculo.VARIAS_FICHAS, (varias as VinculoPorDni.SinVincular).motivo)
        assertNull(repo(db, ApiFalsa()).fichaConocida("tobb-p1", odo))
        assertEquals(0L, contar(driver, "SELECT count(*) FROM paciente_extra"))
    }

    @Test
    fun un_error_de_la_api_llega_tal_cual_y_no_guarda_nada() = conBase { db, driver ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        val error = TobbException(403, "licencia_vencida", "vencida")
        val r = repo(db, ApiFalsa().apply { falloAlBuscar = error }).vinculoPorDni("tobb-p1", odo)
        assertEquals(VinculoPorDni.NoSePudo(error), r)
        assertEquals(0L, contar(driver, "SELECT count(*) FROM paciente_extra"))
    }

    @Test
    fun el_vinculo_de_siempre_con_la_estrategia_por_dni_no_usa_resolver() = conBase { db, _ ->
        paciente(db, Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Turnos"))
        paciente(db, Paciente(id = "tobb-p2", dni = "30111333", nombre = "Beto", apellido = "Turnos"))
        paciente(db, Paciente(id = "tobb-p3", dni = "1", nombre = "Caro", apellido = "Turnos"))
        val r = repo(db, ApiFalsa(listOf(ficha(10, "30111222"))))
        assertEquals(ResultadoVinculo.Vinculado(10), r.vinculo("tobb-p1", odo))
        val sin = r.vinculo("tobb-p2", odo)
        assertEquals("sin_ficha", (sin as ResultadoVinculo.NoSePudo).error.codigo)
        assertEquals(TextosVinculoOdontologia.sinFicha("30111333"), sin.error.message)
        assertTrue(r.vinculo("tobb-p3", odo) is ResultadoVinculo.DocumentoInvalido)
    }
}
