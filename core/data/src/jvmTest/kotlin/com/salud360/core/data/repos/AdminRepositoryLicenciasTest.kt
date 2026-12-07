package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcLicenciaRequest
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.HistoriaOdontologiaDto
import com.salud360.core.data.network.hc.LicenciaOdontologiaDto
import com.salud360.core.data.network.hc.LicenciasOdontologiaApi
import com.salud360.core.data.network.hc.LicenciasOdontologiaDto
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PaginaCartera
import com.salud360.core.data.network.hc.PerfilOdontologiaDto
import com.salud360.core.data.odontologia.LicenciaOdontologiaDelPanel
import com.salud360.core.data.odontologia.TextosLicenciaOdontologia
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Licencias frente a un backend de solo lectura (spec 002, E5.3, RF-61): registrar el backend de la HC general no
 * puede cambiar nada para un médico que solo usa clínica —sigue sin destino y `guardarLicencia` sigue devolviendo
 * `true`— ni para pediatría, que sigue guardando allá. Spec 102 (T13): las de odontología se leen y se guardan contra su servidor
 * por métodos aparte, en memoria, sin tocar la tabla `licencia` ni la licencia de pediatría del mismo médico. Sobre una base SQLite de verdad en un archivo temporal;
 * datos inventados.
 */
class AdminRepositoryLicenciasTest {

    /**
     * Backend falso. [guardaLicencias] imita a pediatría (guarda y contesta [respuesta]); con `false` deja el
     * `guardarLicencia` por defecto de la interfaz (`false`), como el de clínica. Anota cada llamada de licencias.
     */
    private class BackendFalso(
        override val especialidad: String,
        override val soloLectura: Boolean,
        val guardaLicencias: Boolean = false,
        var respuesta: Boolean = true,
        val licenciasDelServidor: List<Licencia> = emptyList(),
        override val administraLicencia: Boolean = true,
    ) : HcBackend {
        val llamadas = mutableListOf<String>()

        override suspend fun traerLicencias(): List<Licencia> {
            llamadas += "traerLicencias"
            return licenciasDelServidor
        }

        override suspend fun guardarLicencia(licencia: Licencia): Boolean {
            llamadas += "guardarLicencia"
            return if (guardaLicencias) respuesta else super.guardarLicencia(licencia)
        }

        override suspend fun asegurarConsulta(consulta: Consulta): String? = error("no es un envío")
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) = error("no es un envío")
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) = error("no es un envío")
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> = error("no es un envío")
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) = error("no es un envío")
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? = error("no es un envío")
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) = error("no es un envío")
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? = null
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> = emptyList()
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) = Unit
    }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) {
        val archivo = File.createTempFile("salud360-admin", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(Salud360Db(driver))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private fun repo(db: Salud360Db, vararg backends: BackendFalso) =
        AdminRepository(db, ApiClient("http://localhost"), backends.associateBy { it.especialidad })

    private val licencia = Licencia("m-99000001", fechaExpiracion = "2027-01-31", fechaAviso = "2027-01-01", importe = 1000.0)

    private suspend fun AdminRepository.conMedico(hcs: List<String>) {
        guardarMedico(Medico("m-99000001", "u-99000001", "Prueba", "Inventada", especialidadesHc = hcs))
    }

    /** La licencia local con todas sus columnas (`dirty` incluido). */
    private suspend fun filasDeLicencia(db: Salud360Db) = db.authQueries.licencias().lista { it }

    private fun clinicaSoloLectura() = BackendFalso("clinica", soloLectura = true)

    /**
     * La HC general con escritura (spec 005, T23): ya no es de solo lectura, así que lo único que la deja afuera del panel es que no
     * administra licencias (RF-66). Con el `guardarLicencia` por defecto (`false`), como el de `HcClinicaBackend`.
     */
    private fun clinicaConEscritura() = BackendFalso("clinica", soloLectura = false, administraLicencia = false)
    private fun pediatria(respuesta: Boolean = true) = BackendFalso("pediatria", soloLectura = false, guardaLicencias = true, respuesta = respuesta)

    @Test
    fun medico_solo_de_clinica_guarda_y_devuelve_true_sin_llamar_al_backend_de_solo_lectura() = conBase { db ->
        val clinica = clinicaSoloLectura()
        val r = repo(db, clinica)
        r.conMedico(listOf("clinica"))

        assertTrue(r.guardarLicencia(licencia), "sin destino que la cobre sigue siendo true, como antes de registrar clínica")

        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(licencia, r.licencia("m-99000001"))
    }

    @Test
    fun registrar_clinica_de_solo_lectura_no_cambia_nada_frente_a_no_registrarla() = conBase { db ->
        // Lo que hace hoy el código (sin backend de clínica) es la vara: mismo resultado y misma fila, `dirty` incluido.
        val sin = repo(db)
        sin.conMedico(listOf("clinica"))
        val resultadoSin = sin.guardarLicencia(licencia)
        val filasSin = filasDeLicencia(db)

        val con = repo(db, clinicaSoloLectura())
        val resultadoCon = con.guardarLicencia(licencia)

        assertTrue(resultadoSin)
        assertEquals(resultadoSin, resultadoCon)
        assertEquals(1, filasSin.size)
        // `updated_at` es de reloj, no se compara; las demás columnas (dirty = 1: no hay nadie que la limpie) sí.
        assertEquals(filasSin.single().copy(updated_at = 0), filasDeLicencia(db).single().copy(updated_at = 0))
    }

    @Test
    fun pediatria_sigue_recibiendo_la_licencia_y_la_deja_limpia() = conBase { db ->
        val pediatria = pediatria()
        val clinica = clinicaSoloLectura()
        val r = repo(db, pediatria, clinica)
        r.conMedico(listOf("pediatria"))

        assertTrue(r.guardarLicencia(licencia))

        assertEquals(listOf("guardarLicencia"), pediatria.llamadas)
        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(0L, filasDeLicencia(db).single().dirty)
    }

    @Test
    fun pediatria_que_no_la_acepta_devuelve_false_y_la_deja_sucia() = conBase { db ->
        val pediatria = pediatria(respuesta = false)
        val r = repo(db, pediatria, clinicaSoloLectura())
        r.conMedico(listOf("pediatria"))

        assertFalse(r.guardarLicencia(licencia))

        assertEquals(listOf("guardarLicencia"), pediatria.llamadas)
        assertEquals(1L, filasDeLicencia(db).single().dirty)
    }

    @Test
    fun medico_de_pediatria_y_clinica_manda_la_respuesta_de_pediatria_y_clinica_no_cuenta() = conBase { db ->
        // Antes de registrar clínica el destino era solo pediatría; con clínica de solo lectura registrada, también.
        val pediatriaRechaza = pediatria(respuesta = false)
        val clinica = clinicaSoloLectura()
        val r = repo(db, pediatriaRechaza, clinica)
        r.conMedico(listOf("pediatria", "clinica"))

        assertFalse(r.guardarLicencia(licencia), "la respuesta es la de pediatría, no la 'false' por defecto de clínica")

        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(1L, filasDeLicencia(db).single().dirty)
    }

    // ---- la HC general con escritura no administra licencias desde la app (spec 005, RF-66) ----

    @Test
    fun medico_solo_de_clinica_con_escritura_guarda_y_devuelve_true_sin_llamar_al_backend() = conBase { db ->
        val clinica = clinicaConEscritura()
        val r = repo(db, clinica)
        r.conMedico(listOf("clinica"))

        assertTrue(r.guardarLicencia(licencia), "sin destino que la cobre sigue siendo true, como antes de que la HC general escriba")

        assertEquals(emptyList(), clinica.llamadas, "cero llamadas al backend de la HC general")
        assertEquals(licencia, r.licencia("m-99000001"))
    }

    @Test
    fun la_licencia_local_queda_igual_con_la_hc_general_escribiendo_que_sin_registrarla() = conBase { db ->
        val sin = repo(db)
        sin.conMedico(listOf("clinica"))
        val resultadoSin = sin.guardarLicencia(licencia)
        val filasSin = filasDeLicencia(db)

        val con = repo(db, clinicaConEscritura())
        val resultadoCon = con.guardarLicencia(licencia)

        assertTrue(resultadoSin)
        assertEquals(resultadoSin, resultadoCon)
        assertEquals(filasSin.single().copy(updated_at = 0), filasDeLicencia(db).single().copy(updated_at = 0), "misma fila, `dirty` incluido")
    }

    @Test
    fun pediatria_sigue_igual_con_la_hc_general_escribiendo() = conBase { db ->
        val pediatria = pediatria()
        val clinica = clinicaConEscritura()
        val r = repo(db, pediatria, clinica)
        r.conMedico(listOf("pediatria"))

        assertTrue(r.guardarLicencia(licencia))

        assertEquals(listOf("guardarLicencia"), pediatria.llamadas)
        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(0L, filasDeLicencia(db).single().dirty)
    }

    @Test
    fun medico_de_pediatria_y_clinica_con_escritura_manda_la_respuesta_de_pediatria() = conBase { db ->
        val pediatriaRechaza = pediatria(respuesta = false)
        val clinica = clinicaConEscritura()
        val r = repo(db, pediatriaRechaza, clinica)
        r.conMedico(listOf("pediatria", "clinica"))

        assertFalse(r.guardarLicencia(licencia), "la respuesta es la de pediatría, no la 'false' por defecto de la HC general")

        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(listOf("guardarLicencia"), pediatriaRechaza.llamadas)
        assertEquals(1L, filasDeLicencia(db).single().dirty)
    }

    @Test
    fun sincronizarLicencias_no_le_pregunta_nada_a_la_hc_general_con_escritura() = conBase { db ->
        val deClinica = Licencia("m-99000002", "2027-02-28", "2027-02-01")
        val clinica = BackendFalso("clinica", soloLectura = false, licenciasDelServidor = listOf(deClinica), administraLicencia = false)
        val pediatria = BackendFalso("pediatria", soloLectura = false, guardaLicencias = true, licenciasDelServidor = listOf(licencia))
        val r = repo(db, clinica, pediatria)

        r.sincronizarLicencias()

        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(listOf("traerLicencias"), pediatria.llamadas)
        assertEquals(listOf(licencia.medicoId), filasDeLicencia(db).map { it.medico_id })
    }

    @Test
    fun un_backend_que_administra_su_licencia_y_escribe_si_es_destino() = conBase { db ->
        // Es lo que habilita E5: una HC que escribe y además administra su licencia entra al panel como pediatría.
        val clinicaE5 = BackendFalso("clinica", soloLectura = false, guardaLicencias = true, administraLicencia = true)
        val r = repo(db, clinicaE5)
        r.conMedico(listOf("clinica"))

        assertTrue(r.guardarLicencia(licencia))

        assertEquals(listOf("guardarLicencia"), clinicaE5.llamadas)
    }

    @Test
    fun sincronizarLicencias_no_le_pregunta_nada_al_backend_de_solo_lectura() = conBase { db ->
        val deClinica = Licencia("m-99000002", "2027-02-28", "2027-02-01")
        val clinica = BackendFalso("clinica", soloLectura = true, licenciasDelServidor = listOf(deClinica))
        val pediatria = BackendFalso("pediatria", soloLectura = false, guardaLicencias = true, licenciasDelServidor = listOf(licencia))
        val r = repo(db, clinica, pediatria)

        r.sincronizarLicencias()

        assertEquals(emptyList(), clinica.llamadas)
        assertEquals(listOf("traerLicencias"), pediatria.llamadas)
        assertEquals(listOf(licencia.medicoId), filasDeLicencia(db).map { it.medico_id })
    }

    // ------------------------------------------------------------------
    // Spec 102 (T13, RF-35 a RF-37, D5): las licencias de odontología se leen y se guardan contra su servidor, en memoria
    // ------------------------------------------------------------------

    /** La API de licencias de odontología falsa: contesta [listado] y [alGuardar], o lanza [fallo]; anota cada pedido. */
    private class LicenciasOdontologiaFalsa : LicenciasOdontologiaApi {
        var listado = LicenciasOdontologiaDto(emptyList())
        var alGuardar: (Long, HcLicenciaRequest) -> LicenciaOdontologiaDto = { n, l ->
            LicenciaOdontologiaDto(n, l.vence, l.avisoDesde, l.importe, l.activo, filas = 1)
        }
        var fallo: TobbException? = null
        val pedidos = mutableListOf<String>()
        val guardadas = mutableListOf<Pair<Long, HcLicenciaRequest>>()

        override suspend fun licencias(): LicenciasOdontologiaDto {
            pedidos += "licencias"
            fallo?.let { throw it }
            return listado
        }

        override suspend fun guardar(medicoIdTobb: Long, licencia: HcLicenciaRequest): LicenciaOdontologiaDto {
            pedidos += "guardar:$medicoIdTobb"
            fallo?.let { throw it }
            guardadas += medicoIdTobb to licencia
            return alGuardar(medicoIdTobb, licencia)
        }
    }

    /** La API clínica de odontología: el panel no la usa nunca. */
    private class OdontologiaQueNoSeLlama : OdontologiaApi {
        override suspend fun perfil(): PerfilOdontologiaDto = error("el panel no pide el perfil")
        override suspend fun pagina(desde: Int, limite: Int): PaginaCartera = error("el panel no pide la cartera")
        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> = error("el panel no busca pacientes")
        override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto = error("el panel no pide historias")
        override suspend fun archivo(radiografiaWebId: Long): ByteArray = error("el panel no baja archivos")
    }

    private fun odontologia(db: Salud360Db, licencias: LicenciasOdontologiaFalsa) =
        OdontologiaBackend(db, OdontologiaQueNoSeLlama(), PacientesHcRepository(db, PacientesHcApis(emptyMap()), emptyMap()), licencias = licencias)

    private fun repoConOdontologia(db: Salud360Db, licencias: LicenciasOdontologiaFalsa, vararg otros: HcBackend) =
        AdminRepository(db, ApiClient("http://localhost"), (otros.toList() + odontologia(db, licencias)).associateBy { it.especialidad })

    private suspend fun AdminRepository.medicos(vararg medicos: Pair<Long, List<String>>) {
        medicos.forEach { (n, hcs) -> guardarMedico(Medico(TobbIds.medico(n), "u-$n", "Prueba $n", "Inventada", especialidadesHc = hcs)) }
    }

    private fun licenciaWeb(n: Long, vence: String = "2027-01-31", filas: Int = 1, vencida: Int = 0, porVencer: Int = 0) =
        LicenciaOdontologiaDto(n, vence, "2027-01-01", importe = 1500.5, activo = 1, vencida = vencida, porVencer = porVencer, filas = filas)

    @Test
    fun las_licencias_de_odontologia_se_leen_por_medico_con_su_estado_y_sin_tocar_la_tabla_local() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa().apply {
            listado = LicenciasOdontologiaDto(
                licencias = listOf(licenciaWeb(43), licenciaWeb(12, vence = "2026-02-01", filas = 2, vencida = 1)),
                medicosSinLicencia = listOf(50), medicosDuplicados = listOf(60),
            )
        }
        val pediatria = pediatria()
        val r = repoConOdontologia(db, licencias, pediatria)
        r.medicos(43L to listOf("odontologia"), 12L to listOf("pediatria", "odontologia"), 50L to listOf("odontologia"),
            60L to listOf("odontologia"), 70L to listOf("odontologia"), 80L to listOf("pediatria"))
        // La licencia de pediatría del médico 12, en el dispositivo.
        val dePediatria = Licencia(TobbIds.medico(12), "2027-12-31", "2027-12-01", 900.0)
        db.authQueries.upsertLicencia(dePediatria.toRow(1, dirty = false))
        val antes = filasDeLicencia(db)

        val panel = r.licenciasDeOdontologia().getOrThrow().associateBy { it.medicoId }

        assertEquals(setOf(43L, 12L, 50L, 60L, 70L).map { TobbIds.medico(it) }.toSet(), panel.keys, "solo los médicos con odontología")
        val m43 = assertIs<LicenciaOdontologiaDelPanel.ConLicencia>(panel.getValue(TobbIds.medico(43)))
        assertEquals(Licencia(TobbIds.medico(43), "2027-01-31", "2027-01-01", 1500.5, activo = true), m43.licencia)
        assertNull(m43.aviso)
        val m12 = assertIs<LicenciaOdontologiaDelPanel.ConLicencia>(panel.getValue(TobbIds.medico(12)))
        assertTrue(m12.vencida)
        assertEquals("Tiene 2 licencias en la web; se usa la primera", m12.aviso)
        assertIs<LicenciaOdontologiaDelPanel.SinLicencia>(panel.getValue(TobbIds.medico(50)))
        val duplicado = assertIs<LicenciaOdontologiaDelPanel.NoVinculado>(panel.getValue(TobbIds.medico(60)))
        assertEquals(TextosLicenciaOdontologia.DUPLICADO, duplicado.motivo)
        val sinVinculo = assertIs<LicenciaOdontologiaDelPanel.NoVinculado>(panel.getValue(TobbIds.medico(70)))
        assertEquals(TextosLicenciaOdontologia.NO_VINCULADO, sinVinculo.motivo)

        assertEquals(antes, filasDeLicencia(db), "D5: la tabla licencia (y la de pediatría del 12) queda igual")
        assertEquals(dePediatria, r.licencia(TobbIds.medico(12)))
        assertEquals(emptyList(), pediatria.llamadas)
        assertEquals(listOf("licencias"), licencias.pedidos)
    }

    @Test
    fun guardar_una_licencia_de_odontologia_la_manda_a_la_web_y_devuelve_como_quedo_sin_tocar_la_tabla_local() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa().apply {
            alGuardar = { n, l -> LicenciaOdontologiaDto(n, l.vence, l.avisoDesde, l.importe, l.activo, porVencer = 1, filas = 2) }
        }
        val pediatria = pediatria()
        val r = repoConOdontologia(db, licencias, pediatria)
        r.medicos(12L to listOf("pediatria", "odontologia"))
        val dePediatria = Licencia(TobbIds.medico(12), "2027-12-31", "2027-12-01", 900.0)
        db.authQueries.upsertLicencia(dePediatria.toRow(1, dirty = false))
        val antes = filasDeLicencia(db)

        val nueva = Licencia(TobbIds.medico(12), fechaExpiracion = "2027-03-31", fechaAviso = "2027-03-01", importe = 15000.5, activo = false)
        val quedo = r.guardarLicenciaDeOdontologia(nueva).getOrThrow()

        assertEquals(listOf(12L to HcLicenciaRequest("2027-03-31", "2027-03-01", 15000.5, 0)), licencias.guardadas)
        assertEquals(nueva, quedo.licencia)
        assertTrue(quedo.porVencer)
        assertEquals("Tiene 2 licencias en la web; se usa la primera", quedo.aviso)
        assertEquals(antes, filasDeLicencia(db))
        assertEquals(emptyList(), pediatria.llamadas, "la de pediatría no se toca ni se manda")
    }

    @Test
    fun el_alta_de_un_medico_sin_fila_devuelve_lo_que_quedo_en_la_web() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa()
        val r = repoConOdontologia(db, licencias)
        r.medicos(50L to listOf("odontologia"))
        val quedo = r.guardarLicenciaDeOdontologia(Licencia(TobbIds.medico(50), "2027-05-31", "2027-05-01", 20000.0)).getOrThrow()
        assertEquals("2027-05-31", quedo.licencia.fechaExpiracion)
        assertNull(quedo.aviso)
        assertTrue(filasDeLicencia(db).isEmpty())
    }

    @Test
    fun si_la_web_no_guarda_la_licencia_se_avisa_y_no_queda_nada() = conBase { db ->
        for ((estado, codigo) in listOf(0 to "red", 404 to "medico_no_vinculado", 409 to "medico_duplicado", 422 to "datos_invalidos", 403 to "sin_permiso")) {
            val licencias = LicenciasOdontologiaFalsa().apply { fallo = TobbException(estado, codigo, "no se guardó") }
            val r = repoConOdontologia(db, licencias)
            r.medicos(43L to listOf("odontologia"))
            val resultado = r.guardarLicenciaDeOdontologia(Licencia(TobbIds.medico(43), "2027-03-31", "2027-03-01"))
            assertEquals(codigo, (resultado.exceptionOrNull() as TobbException).codigo, codigo)
            assertTrue(filasDeLicencia(db).isEmpty(), codigo)
        }
    }

    @Test
    fun si_no_se_pueden_leer_las_licencias_de_odontologia_llega_el_error() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa().apply { fallo = TobbException(0, "red", "sin conexión") }
        val r = repoConOdontologia(db, licencias)
        r.medicos(43L to listOf("odontologia"))
        assertEquals("red", (r.licenciasDeOdontologia().exceptionOrNull() as TobbException).codigo)
    }

    @Test
    fun un_medico_que_no_es_de_turnos_no_se_puede_guardar_y_no_se_pide_nada() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa()
        val r = repoConOdontologia(db, licencias)
        val resultado = r.guardarLicenciaDeOdontologia(Licencia("m-local-1", "2027-03-31", "2027-03-01"))
        assertTrue(resultado.isFailure)
        assertTrue(licencias.pedidos.isEmpty())
    }

    @Test
    fun sin_backend_de_odontologia_no_hay_licencias_de_odontologia_y_guardar_falla() = conBase { db ->
        val r = repo(db, pediatria())
        // T19: sin URL de odontología el panel no muestra la sección (queda como antes).
        assertFalse(r.conLicenciasDeOdontologia)
        assertTrue(repoConOdontologia(db, LicenciasOdontologiaFalsa(), pediatria()).conLicenciasDeOdontologia)
        r.medicos(43L to listOf("odontologia"))
        assertEquals(emptyList(), r.licenciasDeOdontologia().getOrThrow())
        assertTrue(r.guardarLicenciaDeOdontologia(Licencia(TobbIds.medico(43), "2027-03-31", "2027-03-01")).isFailure)
    }

    @Test
    fun con_odontologia_registrada_las_licencias_de_pediatria_siguen_igual() = conBase { db ->
        val licencias = LicenciasOdontologiaFalsa()
        val pediatria = pediatria()
        val r = repoConOdontologia(db, licencias, pediatria)
        r.medicos(12L to listOf("pediatria", "odontologia"))
        val l = Licencia(TobbIds.medico(12), "2027-12-31", "2027-12-01", 900.0)
        assertTrue(r.guardarLicencia(l))
        r.sincronizarLicencias()
        assertEquals(listOf("guardarLicencia", "traerLicencias"), pediatria.llamadas)
        assertTrue(licencias.pedidos.isEmpty(), "odontología no es destino de las licencias de siempre")
        assertEquals(l, r.licencia(TobbIds.medico(12)))
    }
}
