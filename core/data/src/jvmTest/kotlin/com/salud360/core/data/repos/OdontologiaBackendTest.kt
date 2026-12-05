package com.salud360.core.data.repos

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.ConsultaOdontologiaWebDto
import com.salud360.core.data.network.hc.HcLicenciaPropia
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
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.SECCIONES_ESCRITURA
import com.salud360.core.data.odontologia.ColorCara
import com.salud360.core.data.odontologia.TextosVinculoOdontologia
import com.salud360.core.data.odontologia.odontogramaDesdeCampos
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.auth.AvisoLicencia
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El backend de odontología de solo lectura (spec 102, T11, RF-10, RF-21, RF-40, RF-45, RF-46, RF-55 a RF-59, RF-61, RF-64)
 * contra una [OdontologiaApi] falsa (en el proceso, anota cada pedido) y una base SQLite de verdad en un archivo temporal.
 * El contrato HTTP de esa API ya lo prueba `OdontologiaApiTest`. Datos inventados.
 */
class OdontologiaBackendTest {

    private val medico = "tobb-m1"
    private val paciente = "tobb-p1"
    private val ficha = 1L

    private class ApiFalsa : OdontologiaApi {
        var fichas = listOf(HcPacienteFicha(id = 1, nombre = "Ana", apellido = "Prueba", dni = "30111222"))
        var respuesta: (Long) -> HistoriaOdontologiaDto = { error("sin historia") }
        var fallo: Throwable? = null
        var archivos = mapOf<Long, ByteArray>()
        val pedidos = mutableListOf<String>()

        var perfilRespuesta: () -> PerfilOdontologiaDto = { error("sin perfil") }
        override suspend fun perfil(): PerfilOdontologiaDto {
            pedidos += "perfil"
            return perfilRespuesta()
        }
        override suspend fun pagina(desde: Int, limite: Int): PaginaCartera {
            pedidos += "pagina"
            return PaginaCartera(fichas.drop(desde).take(limite), false)
        }
        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> {
            pedidos += "dni:$dni"
            return fichas.filter { it.dni == dni }
        }
        override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto {
            pedidos += "historia:$pacienteWebId"
            fallo?.let { throw it }
            return respuesta(pacienteWebId)
        }
        override suspend fun archivo(radiografiaWebId: Long): ByteArray {
            pedidos += "archivo:$radiografiaWebId"
            return archivos[radiografiaWebId]
                ?: throw TobbException(404, "archivo_no_encontrado", "El archivo de la radiografía no está en el servidor.")
        }
    }

    private val odontogramaWeb = OdontogramaWebDto(
        id = 1,
        cuadrados = Json.parseToJsonElement("""{"11":{"check":true,"letras":"aB"}}""").jsonObject,
        circulos = Json.parseToJsonElement("""{"11":{"top":1,"center":{"color":2,"cruz":0}}}""").jsonObject,
        tiempoEstimado = "3 meses", planTratamiento = "Arreglos", consultaId = 7,
    )

    private fun completa(pacienteId: Long = ficha) = HistoriaOdontologiaDto(
        pacienteId = pacienteId,
        alerta = AlertaWebDto(id = 1, alerta = "si", alertaDescripcion = "Alérgica a la penicilina", consultaId = 36),
        odontograma = odontogramaWeb,
        planTratamiento = listOf(
            PlanWebDto(id = 5, trabajoRealizar = "Limpieza", fecha = "2026-06-05", completado = false, consultaId = 42),
            PlanWebDto(id = 1, trabajoRealizar = "Extracción", fecha = "2025-10-14", completado = true, consultaId = null),
        ),
        trabajoRealizado = listOf(
            TrabajoWebDto(id = 26, fecha = "2025-10-14", trabajoRealizado = "Consulta", debe = "1500.50", haber = "-250.50", saldo = "1751.00", consultaId = 36),
            TrabajoWebDto(id = 27, fecha = "2025-10-15", trabajoRealizado = "Pago", debe = "0.00", haber = "50.00", saldo = "1701.00"),
        ),
        radiografias = listOf(
            RadiografiaWebDto(id = 9002, titulo = "Estudio", nombreOriginal = "estudio.zip", esImagen = false, createdAt = "2026-11-20 14:00:00"),
            RadiografiaWebDto(id = 9001, titulo = "Placa", descripcion = "Panorámica", nombreOriginal = "placa.png", esImagen = true,
                consultaId = 42, createdAt = "2026-11-20 13:00:00"),
        ),
        consultas = listOf(
            ConsultaOdontologiaWebDto(id = 42, estado = "en_curso", activo = 2, fecha = "2026-11-20", creada = "2026-11-20 10:00:00"),
            ConsultaOdontologiaWebDto(id = 36, estado = "cerrada", activo = 1, fecha = "2025-10-14", creada = "2025-10-14 09:00:00"),
        ),
    )

    private class Contexto(val db: Salud360Db, val driver: SqlDriver, val api: ApiFalsa, val backend: OdontologiaBackend, val reloj: LongArray, val cola: ColaOdontologia)

    private fun conBackend(
        vincular: Boolean = true,
        /** Spec 104: con la API de escritura (y la cola); escriben siempre las cinco secciones (RF-3). */
        escritura: Boolean = false,
        bloque: suspend Contexto.() -> Unit,
    ) {
        val archivo = File.createTempFile("salud360-odo-backend", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    val db = Salud360Db(driver)
                    db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
                    db.pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medico, paciente).toRow(1, dirty = false))
                    if (vincular) {
                        db.pacientesQueries.upsertPacienteExtra(
                            PacienteExtra(paciente, ODO, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(1, dirty = false),
                        )
                    }
                    val api = ApiFalsa().apply { respuesta = { completa(it) } }
                    val pacientes = PacientesHcRepository(
                        db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                        esperar = {}, estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                    )
                    val reloj = longArrayOf(1_795_200_000_000L)
                    val cola = ColaOdontologia(db) { reloj[0] }
                    val backend = if (!escritura) OdontologiaBackend(db, api, pacientes, ahora = { reloj[0] }, cola = cola)
                    else OdontologiaBackend(db, api, pacientes, ahora = { reloj[0] }, escritura = EscrituraOdontologiaQueNoSeLlama(), cola = cola)
                    Contexto(db, driver, api, backend, reloj, cola).bloque()
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private suspend fun Contexto.registro(id: String): RegistroClinico? = db.historiaClinicaQueries.registroPorId(id).uno { it.toModel() }
    private suspend fun Contexto.consulta(id: String): Consulta? = db.historiaClinicaQueries.consultaPorId(id).uno { it.toModel() }
    private suspend fun Contexto.archivo(id: String): Archivo? = db.historiaClinicaQueries.archivoPorId(id).uno { it.toModel() }

    private fun Contexto.contar(sql: String): Long =
        driver.executeQuery(null, sql, { c -> QueryResult.Value(if (c.next().value) c.getLong(0) ?: 0L else 0L) }, 0).value

    private fun Contexto.nadaDirty() {
        for (t in listOf("consulta", "registro_clinico", "archivo", "paciente", "paciente_extra", "medico_paciente")) {
            assertEquals(0L, contar("SELECT count(*) FROM $t WHERE dirty = 1"), "$t dirty")
        }
    }

    private fun Contexto.pasarMinutos(n: Int) { reloj[0] += n * 60_000L }

    // ---------- Lo que declara ----------

    @Test
    fun sin_secciones_que_escriban_es_de_solo_lectura_envia_por_su_cuenta_no_administra_licencias_y_se_puede_actualizar() = conBackend {
        assertEquals(ODO, backend.especialidad)
        assertTrue(backend.soloLectura)
        // Spec 104 (D1): la cola propia (`OdontologiaEnvio`); `HcApiSync` no la atiende, así no salen las cabeceras ni lo dirty de la 101.
        assertTrue(backend.envioPropio)
        assertFalse(backend.administraLicencia)
        assertTrue(backend is Refrescable)
    }

    @Test
    fun ninguna_operacion_de_envio_existe() = conBackend {
        val c = Consulta("odw-c42", paciente, medico, ODO, "consulta", LocalDate(2026, 11, 20), remotoId = "42")
        val a = Archivo("x", paciente, seccion = "s", nombre = "a.png", mime = "image/png")
        val envios: List<suspend () -> Unit> = listOf(
            { backend.asegurarConsulta(c) }, { backend.enviarSecciones("42", emptyMap()) }, { backend.enviarExamen("42", emptyMap()) },
            { backend.enviarRegistros("42", emptyList()) }, { backend.enviarEstado(c, "42") },
            { backend.subirArchivo("42", a, byteArrayOf(1)) }, { backend.borrarArchivo("42", a) },
        )
        for (envio in envios) assertFailsWith<UnsupportedOperationException> { envio() }
        assertTrue(api.pedidos.isEmpty())
        assertFalse(backend.guardarLicencia(com.salud360.core.model.auth.Licencia(medico, "2027-01-31", "2027-01-01")))
    }

    // ---------- Traer la historia (RF-10, RF-40, RF-55, RF-56) ----------

    @Test
    fun la_historia_queda_guardada_con_ids_odw_remoto_id_y_sin_pendiente_de_envio() = conBackend {
        val consultas = backend.traerConsultas(paciente, medico)
        assertEquals(listOf("historia:1"), api.pedidos)
        assertEquals(setOf("odw-c42", "odw-c36"), consultas.map { it.id }.toSet())

        val enCurso = assertNotNull(consulta("odw-c42"))
        assertEquals("42", enCurso.remotoId); assertEquals(EstadoConsulta.ABIERTA, enCurso.estado); assertEquals(ODO, enCurso.especialidad)
        assertEquals(LocalDate(2026, 11, 20), enCurso.fecha); assertEquals(medico, enCurso.medicoId); assertFalse(enCurso.propia)
        assertEquals("consulta", enCurso.tipo)
        assertEquals(EstadoConsulta.CERRADA, consulta("odw-c36")!!.estado)

        val alerta = assertNotNull(registro("odw-alerta-1"))
        assertEquals("si", alerta.campos["alerta"]); assertEquals("Alérgica a la penicilina", alerta.campos["descripcion"])
        assertEquals("odw-c36", alerta.consultaId); assertEquals("1", alerta.remotoId); assertEquals(paciente, alerta.pacienteId)

        val odontograma = odontogramaDesdeCampos(registro("odw-odontograma-1")!!.campos)
        assertEquals(ColorCara.AZUL, odontograma.pieza(11).color(Cara.SUPERIOR))
        assertEquals("aB", odontograma.pieza(11).casillero)
        assertEquals("3 meses", odontograma.tiempoEstimado)

        val plan = registro("odw-p5")!!
        assertEquals(LocalDate(2026, 6, 5), plan.fecha); assertEquals("Limpieza", plan.campos["trabajo"]); assertEquals("0", plan.campos["completado"])
        assertEquals("5", plan.remotoId); assertEquals("odw-c42", plan.consultaId); assertEquals("5", plan.campos["alta"])
        assertNull(registro("odw-p1")!!.consultaId)
        assertEquals("1", registro("odw-p1")!!.campos["completado"])

        val trabajo = registro("odw-t26")!!
        assertEquals("150050", trabajo.campos["debe_c"]); assertEquals("-25050", trabajo.campos["haber_c"])
        assertEquals("1751.00", trabajo.campos["saldo_web"]); assertEquals("Consulta", trabajo.campos["trabajo"])
        // Los campos enteros de la 101 no se usan: lo de la web no se confunde con lo del dispositivo.
        assertNull(trabajo.campos["debe"]); assertNull(trabajo.campos["haber"])

        val placa = registro("odw-r9001")!!
        assertEquals("Placa", placa.campos["titulo"]); assertEquals("Panorámica", placa.campos["descripcion"]); assertEquals("1", placa.campos["es_imagen"])
        // created_at de la web (UTC) en hora de Argentina (RF-45).
        assertEquals("2026-11-20T10:00", placa.campos["creada"]); assertEquals(LocalDate(2026, 11, 20), placa.fecha)
        val archivoPlaca = archivo("odw-f9001")!!
        assertEquals("odw-r9001", archivoPlaca.registroId); assertEquals("9001", archivoPlaca.remotoId)
        assertEquals("image/png", archivoPlaca.mime); assertNull(archivoPlaca.rutaLocal); assertEquals(OdontologiaRepository.SECCION_RADIOGRAFIAS, archivoPlaca.seccion)
        assertEquals("application/zip", archivo("odw-f9002")!!.mime)
        assertEquals("0", registro("odw-r9002")!!.campos["es_imagen"])

        nadaDirty()
    }

    @Test
    fun traer_dos_veces_no_duplica() = conBackend {
        backend.traerConsultas(paciente, medico)
        val antes = listOf("consulta", "registro_clinico", "archivo").map { contar("SELECT count(*) FROM $it") }
        backend.traerConsultas(paciente, medico, forzar = true)
        assertEquals(antes, listOf("consulta", "registro_clinico", "archivo").map { contar("SELECT count(*) FROM $it") })
        assertEquals(2, api.pedidos.count { it.startsWith("historia") })
        nadaDirty()
    }

    // ---------- Spec 102, T18 (RF-60, RF-61, RF-63): «Actualizar» y los motivos desde la historia clínica ----------

    @Test
    fun actualizar_desde_la_historia_se_salta_la_espera_y_abrir_no() = conBackend {
        val hc = HcRepository(db, mapOf(ODO to backend))
        assertTrue(hc.puedeActualizar(ODO))
        hc.traerConsultasRemotas(paciente, medico, ODO)
        hc.traerConsultasRemotas(paciente, medico, ODO)
        assertEquals(1, api.pedidos.count { it.startsWith("historia") })
        hc.actualizarConsultasRemotas(paciente, medico, ODO)
        assertEquals(2, api.pedidos.count { it.startsWith("historia") })
    }

    @Test
    fun demasiados_pedidos_no_se_reintenta_solo_y_se_avisa_con_su_texto() = conBackend {
        val hc = HcRepository(db, mapOf(ODO to backend))
        api.fallo = TobbException(429, "demasiados_pedidos", "Too Many Attempts.")
        val e = assertFailsWith<TobbException> { hc.traerConsultasRemotas(paciente, medico, ODO) }
        assertEquals(1, api.pedidos.count { it.startsWith("historia") }, "un solo pedido: no reintenta")
        assertEquals(
            "Historia clínica de Odontología: demasiados pedidos seguidos. Intentá de nuevo en un momento.",
            hc.motivoDeLaLectura(ODO, "Odontología", e).texto,
        )
        // Las demás HC, con el motivo de siempre.
        val caido = TobbException(503, "tobb_caido", "x")
        assertEquals(com.salud360.core.data.hcgeneral.motivoDeLaLectura("Clínica", caido), hc.motivoDeLaLectura("clinica", "Clínica", caido))
        assertEquals(
            "Historia clínica de Odontología: turnosonlinebb no está disponible. Intentá de nuevo en un momento.",
            hc.motivoDeLaLectura(ODO, "Odontología", caido).texto,
        )
    }

    @Test
    fun sin_ficha_con_la_ficha_en_camino_o_descartada_no_hay_aviso_y_si_la_web_la_rechazo_si() = conBackend(vincular = false) {
        // Spec 104 (RF-79b): ni «sin ficha» ni «la ficha se crea…»; el rechazo de la ficha sí se dice.
        val hc = HcRepository(db, mapOf(ODO to backend))
        api.fichas = emptyList()
        cola.guardar(EnvioOdontologia("k0", AccionOdontologia.FICHA, paciente, paciente, null, orden = 1))
        hc.traerConsultasRemotas(paciente, medico, ODO)
        cola.actualizar(paciente, "k0") { it.copy(estado = EstadoEnvioOdontologia.Descartado) }
        hc.traerConsultasRemotas(paciente, medico, ODO)
        cola.actualizar(paciente, "k0") { it.copy(estado = EstadoEnvioOdontologia.Rechazado("hay más de una ficha")) }
        val e = assertFailsWith<TobbException> { hc.traerConsultasRemotas(paciente, medico, ODO) }
        assertEquals("No se pudo crear la ficha de odontología en la web: hay más de una ficha", hc.motivoDeLaLectura(ODO, "Odontología", e).texto)
        assertEquals(0, api.pedidos.count { it.startsWith("historia") })
    }

    @Test
    fun sin_ficha_la_hc_se_ve_vacia_sin_aviso_y_no_se_pide_la_historia() = conBackend(vincular = false) {
        // Spec 104 (RF-79b): un paciente sin ficha es una HC de odontología vacía, como un paciente sin consultas.
        val hc = HcRepository(db, mapOf(ODO to backend))
        api.fichas = emptyList()
        hc.traerConsultasRemotas(paciente, medico, ODO)
        assertTrue(backend.traerConsultas(paciente, medico, forzar = true).isEmpty())
        assertEquals(0, api.pedidos.count { it.startsWith("historia") })
    }

    @Test
    fun los_demas_motivos_del_paciente_se_siguen_mostrando() = conBackend(vincular = false) {
        // Spec 104 (RF-79b): DNI inválido, varias fichas y ya no vinculado, con su texto de la 102.
        val hc = HcRepository(db, mapOf(ODO to backend))
        api.fichas = listOf(HcPacienteFicha(id = 1, dni = "30111222"), HcPacienteFicha(id = 2, dni = "30111222"))
        val varias = assertFailsWith<TobbException> { hc.traerConsultasRemotas(paciente, medico, ODO) }
        assertEquals("varias_fichas", varias.codigo)
        assertTrue(hc.motivoDeLaLectura(ODO, "Odontología", varias).texto.isNotBlank())
        db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = "12A", nombre = "Ana", apellido = "Prueba").toRow(2, dirty = false))
        assertEquals("documento_invalido", assertFailsWith<TobbException> { hc.traerConsultasRemotas(paciente, medico, ODO) }.codigo)
        db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(3, dirty = false))
        api.fichas = emptyList()
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, ODO, PacientesHcRepository.EXTRA_VINCULO_DESCARTADO, "1").toRow(3, dirty = false))
        val ya = assertFailsWith<TobbException> { hc.traerConsultasRemotas(paciente, medico, ODO) }
        assertEquals(TextosVinculoOdontologia.YA_NO_VINCULADO, hc.motivoDeLaLectura(ODO, "Odontología", ya).texto)
    }

    @Test
    fun dentro_del_minuto_no_vuelve_a_pedir_salvo_actualizar() = conBackend {
        backend.traerConsultas(paciente, medico)
        pasarMinutos(0)
        backend.traerConsultas(paciente, medico)
        assertEquals(1, api.pedidos.count { it.startsWith("historia") })
        backend.traerConsultas(paciente, medico, forzar = true)
        assertEquals(2, api.pedidos.count { it.startsWith("historia") })
        pasarMinutos(1)
        backend.traerConsultas(paciente, medico)
        assertEquals(3, api.pedidos.count { it.startsWith("historia") })
    }

    @Test
    fun traer_una_consulta_no_pide_nada_porque_el_contenido_es_del_paciente() = conBackend {
        backend.traerConsulta("odw-c42", "42")
        assertTrue(api.pedidos.isEmpty())
    }

    @Test
    fun lo_del_dispositivo_nunca_se_toca() = conBackend {
        val q = db.historiaClinicaQueries
        val alertaLocal = RegistroClinico("odo_alerta:$paciente", paciente, "c-local", ODO, "odo_alerta", campos = mapOf("alerta" to "no"))
        val planLocal = RegistroClinico("plan-local", paciente, "c-local", ODO, "odo_plan", LocalDate(2026, 1, 1), mapOf("trabajo" to "del dispositivo"))
        val consultaLocal = Consulta("c-local", paciente, medico, ODO, "consulta", LocalDate(2026, 1, 1))
        q.upsertRegistro(alertaLocal.toRow(5, dirty = false)); q.upsertRegistro(planLocal.toRow(5, dirty = false))
        q.upsertConsulta(consultaLocal.toRow(5, dirty = false))
        backend.traerConsultas(paciente, medico)
        assertEquals(alertaLocal, registro(alertaLocal.id)); assertEquals(planLocal, registro(planLocal.id))
        assertEquals(consultaLocal.copy(updatedAt = consulta("c-local")!!.updatedAt), consulta("c-local"))
        // Las del dispositivo no se marcan como «ya no figura».
        assertTrue(backend.marcasAusentes(paciente).keys.none { !it.startsWith("odw-") })
    }

    @Test
    fun las_consultas_que_devuelve_son_solo_las_de_la_web() = conBackend {
        db.historiaClinicaQueries.upsertConsulta(Consulta("c-local", paciente, medico, ODO, "consulta", LocalDate(2026, 1, 1)).toRow(5, dirty = false))
        assertTrue(backend.traerConsultas(paciente, medico).all { it.id.startsWith("odw-c") })
    }

    // ---------- Vacíos, errores y lo que deja de venir (RF-57 a RF-59) ----------

    @Test
    fun un_error_no_escribe_nada_y_lo_ya_traido_queda() = conBackend {
        backend.traerConsultas(paciente, medico)
        val antes = registro("odw-t26")
        api.fallo = TobbException(0, "red", "sin conexión")
        assertFailsWith<TobbException> { backend.traerConsultas(paciente, medico, forzar = true) }
        assertEquals(antes, registro("odw-t26"))
        assertTrue(backend.marcasAusentes(paciente).isEmpty())
    }

    @Test
    fun una_respuesta_de_otra_ficha_es_dudosa_y_no_se_aplica() = conBackend {
        api.respuesta = { completa(pacienteId = 99) }
        val e = assertFailsWith<TobbException> { backend.traerConsultas(paciente, medico) }
        assertEquals("respuesta", e.codigo)
        assertEquals(0L, contar("SELECT count(*) FROM registro_clinico"))
    }

    @Test
    fun lo_que_deja_de_venir_se_conserva_y_se_marca_y_se_desmarca_si_vuelve() = conBackend {
        backend.traerConsultas(paciente, medico)
        api.respuesta = {
            completa().copy(
                alerta = null,
                planTratamiento = completa().planTratamiento.filter { it.id != 5L },
                radiografias = emptyList(),
                consultas = completa().consultas.filter { it.id != 36L },
            )
        }
        backend.traerConsultas(paciente, medico, forzar = true)
        val marcas = backend.marcasAusentes(paciente)
        assertEquals(setOf("odw-alerta-1", "odw-p5", "odw-r9001", "odw-r9002", "odw-c36"), marcas.keys)
        assertEquals("2026-11-20", marcas.getValue("odw-p5"))
        assertNotNull(registro("odw-alerta-1")); assertNotNull(registro("odw-p5")); assertNotNull(consulta("odw-c36"))
        assertTrue(archivo("odw-f9001")!!.activo)

        api.respuesta = { completa(it) }
        backend.traerConsultas(paciente, medico, forzar = true)
        assertTrue(backend.marcasAusentes(paciente).isEmpty())
        nadaDirty()
    }

    @Test
    fun un_vacio_no_pisa_lo_ya_traido_y_un_valor_distinto_si() = conBackend {
        backend.traerConsultas(paciente, medico)
        api.respuesta = {
            completa().copy(
                alerta = AlertaWebDto(id = 1, alerta = "si", alertaDescripcion = ""),
                planTratamiento = listOf(PlanWebDto(id = 5, trabajoRealizar = "Limpieza profunda", fecha = "2026-06-06", completado = true, consultaId = 42)),
            )
        }
        backend.traerConsultas(paciente, medico, forzar = true)
        assertEquals("Alérgica a la penicilina", registro("odw-alerta-1")!!.campos["descripcion"])
        val plan = registro("odw-p5")!!
        assertEquals("Limpieza profunda", plan.campos["trabajo"]); assertEquals(LocalDate(2026, 6, 6), plan.fecha); assertEquals("1", plan.campos["completado"])
    }

    @Test
    fun las_filas_que_no_se_entienden_no_se_guardan_ni_se_marcan() = conBackend {
        api.respuesta = {
            completa().copy(
                trabajoRealizado = listOf(TrabajoWebDto(id = 30, fecha = null, trabajoRealizado = "x"), TrabajoWebDto(id = 31, fecha = "2025-10-14", debe = "1,5")),
                consultas = listOf(ConsultaOdontologiaWebDto(id = 50, fecha = null, creada = null)),
            )
        }
        backend.traerConsultas(paciente, medico)
        assertNull(registro("odw-t30")); assertNull(registro("odw-t31")); assertNull(consulta("odw-c50"))
        assertTrue(backend.marcasAusentes(paciente).isEmpty())
    }

    @Test
    fun la_radiografia_ya_bajada_conserva_su_archivo_del_dispositivo() = conBackend {
        backend.traerConsultas(paciente, medico)
        val bajada = archivo("odw-f9001")!!.copy(rutaLocal = "idb:odw-f9001", tamanioBytes = 70)
        db.historiaClinicaQueries.upsertArchivo(bajada.toRow(9, dirty = false))
        backend.traerConsultas(paciente, medico, forzar = true)
        assertEquals("idb:odw-f9001", archivo("odw-f9001")!!.rutaLocal)
        assertEquals(70L, archivo("odw-f9001")!!.tamanioBytes)
    }

    // ---------- Vínculo (RF-21, RF-26, RF-29c) ----------

    @Test
    fun sin_vinculo_busca_por_dni_y_si_hay_una_ficha_trae_la_historia() = conBackend(vincular = false) {
        backend.traerConsultas(paciente, medico)
        assertEquals(listOf("dni:30111222", "historia:1"), api.pedidos)
        nadaDirty()
    }

    @Test
    fun sin_ficha_con_ese_dni_no_pide_la_historia_ni_da_motivo() = conBackend(vincular = false) {
        // Spec 104 (RF-79b): antes, «No hay una ficha de odontología con el DNI…» (102, RF-24); ahora, nada.
        api.fichas = emptyList()
        assertTrue(backend.traerConsultas(paciente, medico).isEmpty())
        assertTrue(api.pedidos.none { it.startsWith("historia") })
    }

    @Test
    fun no_corresponde_muestra_ya_no_vinculado_y_no_descarta_el_vinculo() = conBackend {
        api.fallo = TobbException(403, "no_corresponde", "Este paciente no está en tu cartera de odontología de la web.")
        val e = assertFailsWith<TobbException> { backend.traerConsultas(paciente, medico) }
        assertEquals("no_corresponde", e.codigo)
        assertEquals(TextosVinculoOdontologia.YA_NO_VINCULADO, e.message)
        assertEquals(1L, PacientesHcRepository(db, PacientesHcApis(emptyMap()), emptyMap()).fichaConocida(paciente, ODO))
    }

    // ---------- Archivos (RF-11, RF-45, RF-46) ----------

    @Test
    fun el_archivo_de_una_radiografia_se_baja_aparte() = conBackend {
        backend.traerConsultas(paciente, medico)
        val bytes = byteArrayOf(1, 2, 3)
        api.archivos = mapOf(9001L to bytes)
        assertContentEquals(bytes, backend.bajarArchivo("42", archivo("odw-f9001")!!))
        assertEquals("archivo:9001", api.pedidos.last())
    }

    @Test
    fun el_archivo_que_falta_en_el_servidor_es_null_y_otros_errores_llegan() = conBackend {
        backend.traerConsultas(paciente, medico)
        assertNull(backend.bajarArchivo("42", archivo("odw-f9002")!!))
    }

    @Test
    fun un_archivo_que_no_es_una_radiografia_de_la_web_no_se_pide() = conBackend {
        val local = Archivo("a1", paciente, seccion = OdontologiaRepository.SECCION_RADIOGRAFIAS, nombre = "a.png", mime = "image/png")
        assertNull(backend.bajarArchivo("", local))
        assertNull(backend.bajarArchivo("", local.copy(id = "odw-f1", seccion = "otra", remotoId = "1")))
        assertTrue(api.pedidos.isEmpty())
    }

    // ---------- Licencia (RF-30 a RF-33) ----------

    private fun perfilCon(licencia: HcLicenciaPropia?) = PerfilOdontologiaDto(rol = "medico", hc = ODO, medicoIdTobb = 43, licencia = licencia)

    private fun vencida(licencia: String?): TobbException {
        val extra = if (licencia != null) ""","licencia":$licencia""" else ""
        val cuerpo = """{"ok":false,"mensaje":"vencida","codigo":"licencia_vencida"$extra}"""
        return TobbException(403, "licencia_vencida", "vencida", cuerpo = Json.parseToJsonElement(cuerpo).jsonObject)
    }

    @Test
    fun la_licencia_vigente_y_por_vencer_sale_del_perfil() = conBackend {
        api.perfilRespuesta = { perfilCon(HcLicenciaPropia(vence = "2027-01-31", avisoDesde = "2027-01-01", porVencer = false)) }
        assertEquals(EstadoLicenciaRemoto.Vigente("2027-01-31", "2027-01-01", false), backend.licenciaDelServidor())
        assertNull(backend.avisoDeLicencia())
        api.perfilRespuesta = { perfilCon(HcLicenciaPropia(vence = "2026-11-30", avisoDesde = "2026-11-01", porVencer = true)) }
        assertEquals(EstadoLicenciaRemoto.Vigente("2026-11-30", "2026-11-01", true), backend.licenciaDelServidor())
        assertEquals(AvisoLicencia(ODO, "2026-11-30"), backend.avisoDeLicencia())
        assertEquals(listOf("perfil", "perfil", "perfil", "perfil"), api.pedidos)
    }

    @Test
    fun un_perfil_sin_licencia_o_sin_fecha_es_sin_dato() = conBackend {
        api.perfilRespuesta = { perfilCon(null) }
        assertEquals(EstadoLicenciaRemoto.SinDato, backend.licenciaDelServidor())
        api.perfilRespuesta = { perfilCon(HcLicenciaPropia(vence = "", porVencer = true)) }
        assertEquals(EstadoLicenciaRemoto.SinDato, backend.licenciaDelServidor())
        assertNull(backend.avisoDeLicencia())
    }

    @Test
    fun licencia_vencida_con_fecha_es_vencida_y_con_licencia_nula_es_sin_fila() = conBackend {
        api.perfilRespuesta = { throw vencida("""{"vence":"2026-09-30","vencida":true}""") }
        assertEquals(EstadoLicenciaRemoto.Vencida, backend.licenciaDelServidor())
        assertNull(backend.avisoDeLicencia())
        api.perfilRespuesta = { throw vencida("null") }
        assertEquals(EstadoLicenciaRemoto.SinLicencia, backend.licenciaDelServidor())
        // Sin la clave: ante la duda, vencida (RF-21 de la 004).
        api.perfilRespuesta = { throw vencida(null) }
        assertEquals(EstadoLicenciaRemoto.Vencida, backend.licenciaDelServidor())
    }

    @Test
    fun cualquier_otro_error_es_sin_dato() = conBackend {
        val errores = listOf(
            TobbException(0, "red", "sin conexión"), TobbException(401, "token", "sesión"), TobbException(403, "hc_no_habilitada", "x"),
            TobbException(403, "medico_no_vinculado", "x"), TobbException(429, "demasiados_pedidos", "x"), TobbException(503, "tobb_caido", "x"),
        )
        for (e in errores) {
            api.perfilRespuesta = { throw e }
            assertEquals(EstadoLicenciaRemoto.SinDato, backend.licenciaDelServidor(), e.codigo)
        }
        api.perfilRespuesta = { throw IllegalStateException("roto") }
        assertEquals(EstadoLicenciaRemoto.SinDato, backend.licenciaDelServidor())
        assertNull(backend.avisoDeLicencia())
    }

    @Test
    fun la_licencia_la_decide_solo_el_servidor_sin_copia_local() = conBackend {
        assertTrue(backend.licenciaSinCopiaLocal)
        api.perfilRespuesta = { perfilCon(HcLicenciaPropia(vence = "2027-01-31", avisoDesde = "2027-01-01")) }
        backend.licenciaDelServidor()
        assertEquals(0L, contar("SELECT count(*) FROM licencia"))
    }

    // ---------- Cartera (RF-27) ----------

    @Test
    fun traer_pacientes_trae_la_cartera_por_dni() = conBackend(vincular = false) {
        assertEquals(1, backend.traerPacientes(medico))
        assertEquals(listOf("pagina"), api.pedidos)
        assertEquals(1L, PacientesHcRepository(db, PacientesHcApis(emptyMap()), emptyMap()).fichaConocida(paciente, ODO))
        nadaDirty()
    }

    // ---------- Spec 104: secciones que escriben, la lectura que no pisa y la versión (RF-3, RF-38, RF-40) ----------

    private fun perfilConSecciones(vararg secciones: String) =
        PerfilOdontologiaDto(licencia = HcLicenciaPropia(vence = "2027-01-31", avisoDesde = "2027-01-01"), seccionesEscritura = secciones.toList())

    @Test
    fun con_la_api_de_escritura_escriben_siempre_las_cinco_aunque_el_perfil_no_informe_ninguna() = conBackend(escritura = true) {
        // Cambio del 2026-12-01 (RF-3, RF-3b): sin habilitación por sección; ni el perfil ni un .env deciden.
        assertEquals(SECCIONES_ESCRITURA, backend.seccionesQueEscriben.value)
        assertFalse(backend.soloLectura)
        api.perfilRespuesta = { perfilConSecciones() }
        backend.licenciaDelServidor()
        assertEquals(SECCIONES_ESCRITURA, backend.seccionesQueEscriben.value)
        assertTrue(SECCIONES_ESCRITURA.all { backend.escribe(it) })
        assertFalse(backend.escribe("deudores"))
    }

    @Test
    fun sin_api_de_escritura_nada_escribe() = conBackend {
        api.perfilRespuesta = { perfilConSecciones("alerta") }
        backend.licenciaDelServidor()
        assertEquals(emptyList(), backend.seccionesQueEscriben.value)
        assertTrue(backend.soloLectura)
    }

    @Test
    fun la_lectura_guarda_la_version_de_la_alerta_y_del_odontograma() = conBackend {
        api.respuesta = { completa(it).copy(alerta = completa(it).alerta!!.copy(version = "2026-11-22 16:00:01"), odontograma = odontogramaWeb.copy(version = "v2")) }
        backend.traerConsultas(paciente, medico)
        assertEquals("2026-11-22 16:00:01", registro("odw-alerta-1")!!.campos[OdontologiaBackend.CAMPO_VERSION])
        assertEquals("v2", registro("odw-odontograma-1")!!.campos[OdontologiaBackend.CAMPO_VERSION])
    }

    @Test
    fun la_lectura_no_pisa_lo_que_tiene_un_envio_pendiente_rechazado_o_en_conflicto() = conBackend {
        backend.traerConsultas(paciente, medico)
        val hq = db.historiaClinicaQueries
        // Lo que cambió el médico en el dispositivo y espera su envío.
        val plan = registro("odw-p5")!!
        hq.upsertRegistro(plan.copy(campos = plan.campos + (OdontologiaRepository.CAMPO_TRABAJO to "Limpieza (editada)")).toRow(2, dirty = false))
        val alerta = registro("odw-alerta-1")!!
        hq.upsertRegistro(alerta.copy(campos = alerta.campos + (OdontologiaRepository.CAMPO_ALERTA to "no")).toRow(2, dirty = false))
        val trabajo = registro("odw-t26")!!
        hq.upsertRegistro(trabajo.copy(campos = trabajo.campos + (OdontologiaRepository.CAMPO_TRABAJO to "Descartado en el dispositivo")).toRow(2, dirty = false))
        val propio = RegistroClinico("odp-pnuevo", paciente, "odw-c42", ODO, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 22),
            mapOf(OdontologiaRepository.CAMPO_TRABAJO to "Nuevo", OdontologiaBackend.CAMPO_FICHA to "1"))
        hq.upsertRegistro(propio.toRow(2, dirty = false))
        fun envio(clave: String, accion: AccionOdontologia, dato: String, estado: EstadoEnvioOdontologia) =
            EnvioOdontologia(clave, accion, paciente, dato, "odw-c42", orden = 1, estado = estado)
        cola.guardar(envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", EstadoEnvioOdontologia.Pendiente))
        cola.guardar(envio("k2", AccionOdontologia.ALERTA, "odw-alerta-1", EstadoEnvioOdontologia.Conflicto("v9")))
        cola.guardar(envio("k3", AccionOdontologia.TRABAJO_EDITAR, "odw-t26", EstadoEnvioOdontologia.Descartado))
        cola.guardar(envio("k4", AccionOdontologia.PLAN_ALTA, "odp-pnuevo", EstadoEnvioOdontologia.Rechazado("x")))

        pasarMinutos(2)
        backend.traerConsultas(paciente, medico)

        assertEquals("Limpieza (editada)", registro("odw-p5")!!.campos[OdontologiaRepository.CAMPO_TRABAJO], "pendiente: se ve lo del dispositivo")
        assertEquals("no", registro("odw-alerta-1")!!.campos[OdontologiaRepository.CAMPO_ALERTA], "en conflicto: también")
        assertEquals("Consulta", registro("odw-t26")!!.campos[OdontologiaRepository.CAMPO_TRABAJO], "descartado: vuelve lo de la web")
        assertEquals("Extracción", registro("odw-p1")!!.campos[OdontologiaRepository.CAMPO_TRABAJO], "lo demás se actualiza")
        assertEquals(propio, registro("odp-pnuevo"), "lo creado en el dispositivo queda como está")
        assertTrue(backend.marcasAusentes(paciente).keys.none { it.startsWith("odp-") }, "y no se marca «Ya no figura»")
        nadaDirty()
    }

    @Test
    fun al_releer_la_fila_que_la_web_ya_no_tiene_y_se_rechazo_por_eso_deja_de_verse_sin_marca() = conBackend {
        // RF-41: no se queda con «Ya no figura en la web»: se oculta (inactiva, sin borrarse) y su envío deja de estar pendiente.
        backend.traerConsultas(paciente, medico)
        cola.guardar(EnvioOdontologia("k1", AccionOdontologia.PLAN_TEXTO, paciente, "odw-p5", "odw-c42", orden = 1,
            estado = EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true)))
        cola.guardar(EnvioOdontologia("k2", AccionOdontologia.PLAN_TEXTO, paciente, "odw-p1", "odw-c42", orden = 2,
            estado = EstadoEnvioOdontologia.Rechazado("otro motivo")))
        api.respuesta = { completa().copy(planTratamiento = completa().planTratamiento.filter { it.id != 5L && it.id != 1L }) }
        backend.traerConsultas(paciente, medico, forzar = true)
        assertEquals(false, registro("odw-p5")!!.activo, "se oculta")
        assertEquals(EstadoEnvioOdontologia.Descartado, cola.envio(paciente, "k1")!!.estado, "y no queda pendiente")
        assertEquals(setOf("odw-p1"), backend.marcasAusentes(paciente).keys.filter { it.startsWith("odw-p") }.toSet(), "sin marca la de RF-41; la otra, como la 102")
        assertTrue(registro("odw-p1")!!.activo)
        nadaDirty()
    }

    // ---------- Spec 103 (T8, RF-36): la marca «del médico» de cada fila del trabajo realizado ----------

    @Test
    fun la_marca_del_medico_se_guarda_con_el_medico_y_otro_medico_no_la_hereda() = conBackend {
        api.respuesta = { completa(it).copy(trabajoRealizado = completa(it).trabajoRealizado.mapIndexed { i, t -> t.copy(delMedico = i == 0) }) }
        backend.traerConsultas(paciente, medico)
        val t26 = registro("odw-t26")!!.campos
        assertEquals("1" to medico, t26[OdontologiaBackend.CAMPO_DEL_MEDICO] to t26[OdontologiaBackend.CAMPO_DEL_MEDICO_DE])
        assertEquals("0", registro("odw-t27")!!.campos[OdontologiaBackend.CAMPO_DEL_MEDICO])
        assertEquals(true, com.salud360.core.data.odontologia.filaEsDelMedico("odw-t26", "odw-c36", t26, medico, emptySet()))
        assertNull(com.salud360.core.data.odontologia.filaEsDelMedico("odw-t26", "odw-c36", t26, "tobb-m2", emptySet()), "otro médico no la hereda")
        nadaDirty()
    }

    @Test
    fun una_web_vieja_no_deja_marca() = conBackend {
        backend.traerConsultas(paciente, medico)
        assertNull(registro("odw-t26")!!.campos[OdontologiaBackend.CAMPO_DEL_MEDICO])
        assertNull(registro("odw-t26")!!.campos[OdontologiaBackend.CAMPO_DEL_MEDICO_DE])
    }

    private companion object {
        const val ODO = "odontologia"
    }
}
