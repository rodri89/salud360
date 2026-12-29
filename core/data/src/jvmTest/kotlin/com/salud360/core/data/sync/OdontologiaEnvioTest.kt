package com.salud360.core.data.sync

import com.salud360.core.data.odontologia.MOTIVO_FALTA_EL_MEDICO
import com.salud360.core.data.repos.AlertaMedica
import com.salud360.core.data.repos.EscrituraDelRepositorio
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.BajaConSaldosDto
import com.salud360.core.data.network.hc.CambioDelPlan
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.odontologia.AccionDeEnvio
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.DATO_FICHA
import com.salud360.core.data.odontologia.IdsFichaPendiente
import com.salud360.core.data.odontologia.MOTIVO_FICHA_NO_CREADA
import com.salud360.core.data.odontologia.clavesDeLaAccion
import com.salud360.core.data.odontologia.claveDeConsultaDeOrtodoncia
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.data.network.hc.ConsultaOdontologiaWebDto
import com.salud360.core.data.network.hc.OdontogramaWebDto
import com.salud360.core.data.network.hc.OdontologiaEscrituraApi
import com.salud360.core.data.network.hc.PlanWebDto
import com.salud360.core.data.network.hc.RadiografiaWebDto
import com.salud360.core.data.network.hc.SaldoWebDto
import com.salud360.core.data.network.hc.TrabajoEscritoDto
import com.salud360.core.data.network.hc.TrabajoWebDto
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.MOTIVO_LICENCIA_VENCIDA
import com.salud360.core.data.odontologia.MOTIVO_SIN_CONEXION
import com.salud360.core.data.odontologia.MontoAEnviar
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.salud360.core.data.network.hc.CuotaWebDto
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_DESCRIPCION_CUOTA
import com.salud360.core.data.odontologia.CAMPO_MEDICACION
import com.salud360.core.data.odontologia.CAMPO_PAGADO
import com.salud360.core.data.odontologia.CAMPO_TRATAMIENTO_MEDICO
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.CuotaDelEnvio
import com.salud360.core.data.odontologia.MOTIVO_WEB_SIN_ESCRITURA
import com.salud360.core.data.odontologia.PREFIJO_REEMPLAZO
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.TIPO_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.TIPO_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.datosDeGenerar
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El motor de envío de odontología (spec 104, T15, RF-10b, RF-16, RF-30 a RF-37, RF-40, RF-41), con una API falsa que anota
 * cada pedido y un reloj virtual (`runTest`): nada duerme. Base temporal; datos inventados.
 */
class OdontologiaEnvioTest {
    private val archivoDb = File.createTempFile("salud360-envio-odo", ".db").also { it.delete() }
    private val carpeta = File.createTempFile("salud360-envio-odo", "").also { it.delete(); it.mkdirs() }
    private val driver = runBlocking { DriverFactory(archivoDb.absolutePath).createDriver() }
    private val db = Salud360Db(driver)
    private val archivos = ArchivoStore(carpeta.absolutePath)
    private val cola = ColaOdontologia(db) { 1L }
    private val hq get() = db.historiaClinicaQueries

    @AfterTest
    fun cerrar() {
        driver.close()
        archivoDb.delete()
        carpeta.deleteRecursively()
    }

    private val ficha = 7L
    private val paciente = "p1"
    private val medico = "tobb-m43"
    private val odp = "odp-c1"
    private val webC = 45L

    /** API falsa: responde lo que se le programa (o falla), en orden, y anota cada pedido con su clave. */
    private class ApiFalsa : OdontologiaEscrituraApi {
        val pedidos = mutableListOf<String>()
        val claves = mutableListOf<String>()
        val fallas = ArrayDeque<Throwable?>()
        var ultimoForzar: Boolean? = null
        var ultimaVersion: String? = "-"
        var ultimaConsultaRef: Long? = null
        /** Spec 105: la consulta de referencia de cada pedido que la lleva, en orden. */
        val referencias = mutableListOf<Long>()

        private fun pedido(que: String, clave: String) {
            pedidos += que
            claves += clave
            fallas.removeFirstOrNull()?.let { throw it }
        }

        var fichaDatos: Map<String, String> = emptyMap()

        override suspend fun crearFicha(clave: String, datos: Map<String, String>): HcPacienteFicha {
            fichaDatos = datos
            pedido("ficha ${datos["dni"]}", clave)
            return HcPacienteFicha(id = 8, dni = datos["dni"].orEmpty(), nombre = "ANA")
        }

        override suspend fun crearConsulta(clave: String, pacienteWebId: Long): ConsultaOdontologiaWebDto {
            pedido("consulta $pacienteWebId", clave)
            return ConsultaOdontologiaWebDto(45, "cerrada", 1, "2026-11-22", "2026-11-22 13:32:39")
        }

        override suspend fun guardarAlerta(clave: String, pacienteWebId: Long, alerta: String, descripcion: String, consultaWebId: Long, version: String?, forzar: Boolean): AlertaWebDto {
            ultimoForzar = forzar
            ultimaVersion = version
            ultimaConsultaRef = consultaWebId
            referencias += consultaWebId
            pedido("alerta $alerta $consultaWebId", clave)
            return AlertaWebDto(2, alerta, descripcion, consultaWebId, "2026-11-22 16:00:00", "2026-11-22 16:00:01", version = "2026-11-22 16:00:01")
        }

        override suspend fun guardarOdontograma(clave: String, pacienteWebId: Long, cuadrados: JsonObject, circulos: JsonObject, tiempoEstimado: String, planTratamiento: String, consultaWebId: Long, version: String?, forzar: Boolean): OdontogramaWebDto {
            referencias += consultaWebId
            pedido("odontograma ${cuadrados.size}", clave)
            return OdontogramaWebDto(3, cuadrados, circulos, tiempoEstimado, planTratamiento, consultaWebId, version = "v2")
        }

        override suspend fun agregarPlan(clave: String, pacienteWebId: Long, trabajoRealizar: String, fecha: LocalDate, consultaWebId: Long): PlanWebDto {
            referencias += consultaWebId
            pedido("plan alta $trabajoRealizar $fecha", clave)
            return PlanWebDto(9, trabajoRealizar, fecha.toString(), false, consultaWebId)
        }

        override suspend fun cambiarPlan(clave: String, planWebId: Long, cambio: CambioDelPlan): PlanWebDto {
            pedido("plan $planWebId $cambio", clave)
            return PlanWebDto(planWebId, "Limpieza", "2026-12-01", cambio is CambioDelPlan.Completado, 45L)
        }

        override suspend fun borrarPlan(clave: String, planWebId: Long): Long {
            pedido("plan baja $planWebId", clave)
            return planWebId
        }

        override suspend fun agregarTrabajo(clave: String, pacienteWebId: Long, fecha: LocalDate, trabajoRealizado: String, debe: String, haber: String, consultaWebId: Long): TrabajoEscritoDto {
            referencias += consultaWebId
            pedido("trabajo alta $fecha $debe $haber", clave)
            return TrabajoEscritoDto(TrabajoWebDto(34, fecha.toString(), trabajoRealizado, debe, haber, "500.25", consultaWebId), listOf(SaldoWebDto(34, "500.25"), SaldoWebDto(32, "1500.25")))
        }

        override suspend fun cambiarTrabajo(clave: String, trabajoWebId: Long, fecha: LocalDate, trabajoRealizado: String, debe: MontoAEnviar, haber: MontoAEnviar, consultaWebId: Long): TrabajoEscritoDto {
            referencias += consultaWebId
            pedido("trabajo $trabajoWebId ${debe.texto}/${debe.sinTocar} ${haber.texto}/${haber.sinTocar}", clave)
            return TrabajoEscritoDto(TrabajoWebDto(trabajoWebId, fecha.toString(), trabajoRealizado, debe.texto, haber.texto, "1.00", consultaWebId), listOf(SaldoWebDto(trabajoWebId, "1.00")))
        }

        override suspend fun borrarTrabajo(clave: String, trabajoWebId: Long): BajaConSaldosDto {
            pedido("trabajo baja $trabajoWebId", clave)
            return BajaConSaldosDto(trabajoWebId, emptyList())
        }

        override suspend fun subirRadiografia(clave: String, pacienteWebId: Long, nombre: String, bytes: ByteArray, titulo: String, descripcion: String, consultaWebId: Long): RadiografiaWebDto {
            referencias += consultaWebId
            pedido("radiografia $nombre ${bytes.size}", clave)
            return RadiografiaWebDto(5, titulo, descripcion, nombre, true, consultaWebId, "2026-11-22 16:00:00", "2026-11-22 16:00:00")
        }

        override suspend fun borrarRadiografia(clave: String, radiografiaWebId: Long): Long {
            pedido("radiografia baja $radiografiaWebId", clave)
            return radiografiaWebId
        }

        // Spec 108: la web devuelve lo guardado con la forma de la lectura (la sección con id 11; cuotas nuevas desde el 61 o el 71).
        override suspend fun guardarSeccionDeUnaFila(clave: String, seccion: SeccionDeUnaFila, pacienteWebId: Long, datos: Map<String, String>, consultaWebId: Long): JsonObject {
            referencias += consultaWebId
            pedido("seccion ${seccion.name} $pacienteWebId $datos", clave)
            return JsonObject(
                mapOf("sin_cargar" to JsonPrimitive(false), "id" to JsonPrimitive(11), "consulta_id" to JsonPrimitive(consultaWebId)) +
                    datos.mapValues { (k, v) -> if (k in seccion.casillas) JsonPrimitive(v == "1") else JsonPrimitive(v) },
            )
        }

        /** Las cuotas de la web: un cambio pisa solo los campos enviados. */
        private val cuotasWeb = mutableMapOf<Long, CuotaWebDto>()

        private fun cuotaWeb(id: Long, campos: Map<String, String>, consultaWebId: Long): CuotaWebDto {
            val antes = cuotasWeb[id] ?: CuotaWebDto(id, "Cuota inicial 1", "1500.00", fecha = "2026-12-01")
            return CuotaWebDto(
                id, campos["cuota"] ?: antes.cuota, campos["valor"] ?: antes.valor, campos["descripcion"] ?: antes.descripcion ?: "",
                campos["extra"] ?: antes.extra ?: "", campos["fecha"] ?: antes.fecha, campos["pagado"]?.let { it == "1" } ?: antes.pagado, consultaWebId,
            ).also { cuotasWeb[id] = it }
        }

        override suspend fun agregarCuota(clave: String, pacienteWebId: Long, campos: Map<String, String>, consultaWebId: Long): CuotaWebDto {
            referencias += consultaWebId
            pedido("cuota alta ${campos["cuota"]} ${campos["valor"]}", clave)
            return cuotaWeb(61, campos, consultaWebId)
        }

        override suspend fun generarCuotas(clave: String, pacienteWebId: Long, cuotas: List<Map<String, String>>, consultaWebId: Long): List<CuotaWebDto> {
            referencias += consultaWebId
            pedido("cuotas generar ${cuotas.map { it["cuota"] }}", clave)
            return cuotas.mapIndexed { i, c -> cuotaWeb(71L + i, c, consultaWebId) }
        }

        override suspend fun cambiarCuota(clave: String, cuotaWebId: Long, campos: Map<String, String>, consultaWebId: Long): CuotaWebDto {
            referencias += consultaWebId
            pedido("cuota $cuotaWebId $campos", clave)
            return cuotaWeb(cuotaWebId, campos, consultaWebId)
        }

        override suspend fun borrarCuota(clave: String, cuotaWebId: Long): Long {
            pedido("cuota baja $cuotaWebId", clave)
            return cuotaWebId
        }
    }

    private val api = ApiFalsa()

    private fun TestScope.motor() = OdontologiaEnvio(db, cola, api, fichaDe = { if (it == paciente) ficha else null }, archivos = archivos, scope = backgroundScope)

    private fun envio(clave: String, accion: AccionOdontologia, dato: String, orden: Long, consulta: String? = "odw-c43", datos: Map<String, String> = emptyMap()) =
        EnvioOdontologia(clave, accion, paciente, dato, consulta, datos, orden)

    private suspend fun preparar() {
        db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        hq.upsertConsulta(Consulta(odp, paciente, medico, OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, LocalDate(2026, 11, 22), EstadoConsulta.CERRADA).toRow(1, dirty = false))
    }

    private suspend fun alertaEnLaCola(clave: String = "k-alerta", consulta: String? = "odw-c43", orden: Long = 2) =
        cola.sumar(envio(clave, AccionOdontologia.ALERTA, IdsOdontologiaWeb.alerta(ficha), orden, consulta, mapOf("alerta" to "si", "alerta_descripcion" to "Penicilina", "version" to "")))

    // ---------- ~4 s después del último cambio (RF-31) ----------

    @Test
    fun sale_unos_4_segundos_despues_del_ultimo_cambio_y_no_antes() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        m.avisarCambio(paciente)
        advanceTimeBy(3_000)
        m.avisarCambio(paciente) // otro cambio: vuelve a contar
        advanceTimeBy(3_999)
        runCurrent()
        assertEquals(emptyList(), api.pedidos, "el autoguardado solo marca: todavía no salió nada")
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("alerta si 43"), api.pedidos)
        assertEquals(emptyList(), cola.envios(paciente), "confirmado: sale de la cola")
    }

    // ---------- Orden y confirmación (RF-16, RF-36) ----------

    @Test
    fun la_consulta_sale_primero_y_al_confirmarse_pasa_de_odp_a_odw_con_lo_que_cuelga_de_ella() = runTest {
        preparar()
        hq.upsertRegistro(RegistroClinico("odp-pX", paciente, odp, OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 22), mapOf("trabajo" to "Limpieza")).toRow(1, dirty = false))
        alertaEnLaCola(consulta = odp, orden = 1)
        cola.sumar(envio("k-consulta", AccionOdontologia.CONSULTA_ALTA, odp, 2, consulta = null))
        motor().enviar(paciente)
        assertEquals(listOf("consulta 7", "alerta si 45"), api.pedidos, "la alerta va con la consulta que contestó la web")
        assertEquals(listOf("k-consulta", "k-alerta"), api.claves)
        val nueva = hq.consultaPorId(IdsOdontologiaWeb.consulta(webC)).lista { it.toModel() }.single()
        assertEquals("45", nueva.remotoId)
        assertEquals(medico, nueva.medicoId)
        assertNull(hq.consultaPorId(odp).lista { it }.singleOrNull(), "la odp- quedó borrada")
        assertEquals(IdsOdontologiaWeb.consulta(webC), hq.registroPorId("odp-pX").lista { it.toModel() }.single().consultaId, "lo que colgaba de ella apunta a la nueva")
        assertEquals("2026-11-22 16:00:01", hq.registroPorId(IdsOdontologiaWeb.alerta(ficha)).lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_VERSION])
        assertTrue(cola.envios(paciente).isEmpty())
        assertTrue(hq.consultasDirty().lista { it.id }.isEmpty() && hq.registrosDirty().lista { it.id }.isEmpty(), "nada queda dirty")
    }

    @Test
    fun un_alta_de_plan_pasa_de_odp_a_odw_y_sus_cambios_siguientes_apuntan_a_la_fila_de_la_web() = runTest {
        preparar()
        hq.upsertRegistro(RegistroClinico("odp-p1", paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 1), mapOf("trabajo" to "Limpieza")).toRow(1, dirty = false))
        cola.guardar(envio("k1", AccionOdontologia.PLAN_ALTA, "odp-p1", 1, datos = mapOf("trabajo_realizar" to "Limpieza", "fecha" to "2026-11-01")).copy(estado = EstadoEnvioOdontologia.Enviando))
        cola.guardar(envio("k2", AccionOdontologia.PLAN_COMPLETADO, "odp-p1", 2, datos = mapOf("completado" to "1")))
        motor().enviar(paciente)
        assertEquals(listOf("plan alta Limpieza 2026-11-01", "plan 9 Completado(completado=true)"), api.pedidos)
        val web = hq.registroPorId(IdsOdontologiaWeb.plan(9)).lista { it.toModel() }.single()
        assertEquals("1", web.campos[OdontologiaRepository.CAMPO_COMPLETADO])
        assertEquals("7", web.campos[OdontologiaBackend.CAMPO_FICHA])
        assertNull(hq.registroPorId("odp-p1").lista { it }.singleOrNull())
    }

    @Test
    fun el_trabajo_realizado_guarda_los_saldos_de_todas_las_filas_que_devolvio_la_web() = runTest {
        preparar()
        hq.upsertRegistro(RegistroClinico(IdsOdontologiaWeb.trabajo(32), paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_TRABAJO, LocalDate(2026, 11, 10), mapOf(OdontologiaBackend.CAMPO_SALDO_WEB to "1000.00"), remotoId = "32").toRow(1, dirty = false))
        hq.upsertRegistro(RegistroClinico("odp-t1", paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_TRABAJO, LocalDate(2026, 11, 1)).toRow(1, dirty = false))
        cola.sumar(envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1", 1, datos = mapOf("fecha" to "2026-11-01", "trabajo_realizado" to "C", "debe" to "500.25", "haber" to "0.00")))
        motor().enviar(paciente)
        assertEquals(listOf("trabajo alta 2026-11-01 500.25 0.00"), api.pedidos)
        assertEquals("1500.25", hq.registroPorId(IdsOdontologiaWeb.trabajo(32)).lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_SALDO_WEB])
        val c = hq.registroPorId(IdsOdontologiaWeb.trabajo(34)).lista { it.toModel() }.single()
        assertEquals("50025", c.campos[OdontologiaBackend.CAMPO_DEBE_CENTAVOS])
        assertEquals("500.25", c.campos[OdontologiaBackend.CAMPO_SALDO_WEB])
        assertNull(hq.registroPorId("odp-t1").lista { it }.singleOrNull())
    }

    @Test
    fun la_edicion_manda_el_monto_sin_tocar_exacto() = runTest {
        preparar()
        cola.sumar(envio("k1", AccionOdontologia.TRABAJO_EDITAR, IdsOdontologiaWeb.trabajo(26), 1, datos = mapOf(
            "fecha" to "2026-11-20", "trabajo_realizado" to "B", "debe" to "0.00", "haber" to "-250.50", "debe_sin_tocar" to "0", "haber_sin_tocar" to "1",
        )))
        motor().enviar(paciente)
        assertEquals(listOf("trabajo 26 0.00/false -250.50/true"), api.pedidos)
    }

    @Test
    fun la_radiografia_sube_los_bytes_del_dispositivo_y_pasa_a_odw() = runTest {
        preparar()
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2)
        val ruta = archivos.guardar("odp-f1", "placa.jpg", bytes)
        hq.upsertRegistro(RegistroClinico("odp-r1", paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_RADIOGRAFIA, LocalDate(2026, 11, 22)).toRow(1, dirty = false))
        hq.upsertArchivo(Archivo("odp-f1", paciente, "odw-c43", "odp-r1", OdontologiaRepository.SECCION_RADIOGRAFIAS, "placa.jpg", "image/jpeg", bytes.size.toLong(), rutaLocal = ruta).toRow(1, dirty = false))
        cola.sumar(envio("k1", AccionOdontologia.RADIOGRAFIA_ALTA, "odp-r1", 1, datos = mapOf("titulo" to "Pano", "descripcion" to "", "nombre" to "placa.jpg", "archivo_id" to "odp-f1")))
        motor().enviar(paciente)
        assertEquals(listOf("radiografia placa.jpg 5"), api.pedidos)
        val archivo = hq.archivoPorId(IdsOdontologiaWeb.archivoRadiografia(5)).lista { it.toModel() }.single()
        assertEquals(ruta, archivo.rutaLocal, "el archivo del dispositivo queda: no se vuelve a bajar")
        assertEquals(IdsOdontologiaWeb.radiografia(5), archivo.registroId)
        assertTrue(hq.archivosDeRegistro("odp-r1").lista { it }.isEmpty())
        assertNull(hq.registroPorId("odp-r1").lista { it }.singleOrNull())
    }

    // ---------- Fallas (RF-34, RF-35, RF-40) ----------

    @Test
    fun sin_red_queda_en_espera_y_se_reintenta_con_esperas_crecientes_y_la_misma_clave() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        repeat(3) { api.fallas.addLast(TobbException(0, "red", "sin red")) }
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), cola.envios(paciente).single().estado)
        advanceTimeBy(14_999); runCurrent()
        assertEquals(1, api.pedidos.size)
        advanceTimeBy(2); runCurrent()
        assertEquals(2, api.pedidos.size, "a los 15 s")
        advanceTimeBy(60_001); runCurrent()
        assertEquals(3, api.pedidos.size, "al minuto")
        advanceTimeBy(299_000); runCurrent()
        assertEquals(3, api.pedidos.size)
        advanceTimeBy(1_001); runCurrent()
        assertEquals(4, api.pedidos.size, "a los 5 minutos, y salió")
        assertEquals(setOf("k-alerta"), api.claves.toSet(), "siempre la misma clave: la web lo aplica una vez")
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun corta_en_la_primera_falla_y_lo_que_sigue_no_sale() = runTest {
        preparar()
        alertaEnLaCola(orden = 1)
        cola.sumar(envio("k-plan", AccionOdontologia.PLAN_TEXTO, IdsOdontologiaWeb.plan(3), 2, datos = mapOf("trabajo_realizar" to "Corona")))
        api.fallas.addLast(TobbException(503, "tobb_caido", "x"))
        motor().enviar(paciente)
        assertEquals(1, api.pedidos.size)
        assertEquals(EstadoEnvioOdontologia.Pendiente, cola.envio(paciente, "k-plan")!!.estado)
    }

    @Test
    fun por_licencia_queda_en_espera_hasta_abrir_la_hc() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        api.fallas.addLast(TobbException(403, "licencia_vencida", "x"))
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_LICENCIA_VENCIDA, true), cola.envios(paciente).single().estado)
        advanceTimeBy(3_600_000); runCurrent()
        assertEquals(1, api.pedidos.size, "una falla de permiso no se reintenta sola")
        m.avisarCambio(paciente)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(1, api.pedidos.size, "ni con un cambio nuevo")
        m.alAbrirLaHc(paciente)
        runCurrent()
        assertEquals(2, api.pedidos.size, "al abrir la HC (o al iniciar sesión) se vuelve a intentar")
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun un_rechazo_no_se_reintenta_solo_y_reintentar_lo_vuelve_a_mandar() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        api.fallas.addLast(TobbException(422, "validacion", "La alerta tiene que ser SI o NO."))
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.Rechazado("La alerta tiene que ser SI o NO."), cola.envios(paciente).single().estado)
        advanceTimeBy(3_600_000); runCurrent()
        assertEquals(1, api.pedidos.size)
        m.reintentar(paciente, "k-alerta")
        runCurrent()
        assertEquals(2, api.pedidos.size)
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun un_conflicto_espera_al_medico_y_enviar_igual_fuerza() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        api.fallas.addLast(TobbException(409, "conflicto", "La web tiene cambios más nuevos", cuerpo = JsonObject(mapOf("version" to kotlinx.serialization.json.JsonPrimitive("v9")))))
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.Conflicto("v9"), cola.envios(paciente).single().estado)
        assertEquals(false, api.ultimoForzar)
        assertNull(api.ultimaVersion, "la versión vacía viaja como null: la app no tenía alerta")
        m.enviarIgual(paciente, "k-alerta")
        runCurrent()
        assertEquals(true, api.ultimoForzar)
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun descartar_no_manda_y_deja_ver_lo_de_la_web() = runTest {
        preparar()
        val m = motor()
        alertaEnLaCola()
        m.descartar(paciente, "k-alerta")
        m.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos)
        assertEquals(EstadoEnvioOdontologia.Descartado, cola.envios(paciente).single().estado)
    }

    @Test
    fun descartar_el_alta_de_una_fila_del_dispositivo_la_oculta_sin_borrarla() = runTest {
        // Spec 104 (T22, RF-34): lo descartado no se ve; la fila queda en el dispositivo (inactiva) y nunca sale.
        preparar()
        hq.upsertRegistro(RegistroClinico("odp-p1", paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 1), mapOf("trabajo" to "Limpieza")).toRow(1, dirty = false))
        cola.guardar(envio("k1", AccionOdontologia.PLAN_ALTA, "odp-p1", 1, datos = mapOf("trabajo_realizar" to "Limpieza", "fecha" to "2026-11-01")).copy(estado = EstadoEnvioOdontologia.Rechazado("x")))
        motor().descartar(paciente, "k1")
        val fila = hq.registroPorId("odp-p1").lista { it.toModel() }.single()
        assertEquals(false, fila.activo)
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty(), "nada queda dirty")
        assertEquals(EstadoEnvioOdontologia.Descartado, cola.envios(paciente).single().estado)
    }

    @Test
    fun la_fila_que_la_web_ya_no_tiene_deja_de_verse_al_descartar() = runTest {
        // RF-41: el 404 queda como rechazo con el texto de la web; al descartar, la fila se oculta sin borrarse ni quedar pendiente.
        preparar()
        hq.upsertRegistro(RegistroClinico(IdsOdontologiaWeb.plan(5), paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 1), mapOf("trabajo" to "Limpieza")).toRow(1, dirty = false))
        cola.sumar(envio("k1", AccionOdontologia.PLAN_TEXTO, IdsOdontologiaWeb.plan(5), 1, datos = mapOf("trabajo_realizar" to "Otra")))
        api.fallas.addLast(TobbException(404, "no_encontrado", "Ese trabajo ya no existe en la web"))
        val m = motor()
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true), cola.envio(paciente, "k1")!!.estado)
        assertTrue(hq.registroPorId(IdsOdontologiaWeb.plan(5)).lista { it.toModel() }.single().activo, "hasta que el médico elija, se ve")
        m.descartar(paciente, "k1")
        assertEquals(false, hq.registroPorId(IdsOdontologiaWeb.plan(5)).lista { it.toModel() }.single().activo)
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty())
        assertEquals(EstadoEnvioOdontologia.Descartado, cola.envio(paciente, "k1")!!.estado)
    }

    @Test
    fun una_consulta_rechazada_deja_lo_que_cuelga_de_ella_sin_poder_enviarse() = runTest {
        preparar()
        cola.sumar(envio("k-consulta", AccionOdontologia.CONSULTA_ALTA, odp, 1, consulta = null))
        alertaEnLaCola(consulta = odp, orden = 2)
        api.fallas.addLast(TobbException(403, "no_corresponde", "x"))
        val m = motor()
        m.enviar(paciente)
        assertEquals(1, api.pedidos.size)
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.Rechazado("la consulta no se creó en la web"), cola.envio(paciente, "k-alerta")!!.estado)
        assertEquals(1, api.pedidos.size)
    }

    @Test
    fun el_cambio_siguiente_de_la_alerta_va_con_la_version_que_devolvio_la_web() = runTest {
        preparar()
        alertaEnLaCola(clave = "k1", orden = 1)
        cola.guardar(envio("k2", AccionOdontologia.ALERTA, IdsOdontologiaWeb.alerta(ficha), 2, datos = mapOf("alerta" to "no", "alerta_descripcion" to "", "version" to "")))
        motor().enviar(paciente)
        assertEquals(listOf("alerta si 43", "alerta no 43"), api.pedidos)
        assertEquals("2026-11-22 16:00:01", api.ultimaVersion, "si no, la web lo rechazaría por cambios más nuevos que son los propios")
    }

    @Test
    fun sin_api_o_sin_ficha_no_manda_nada() = runTest {
        preparar()
        alertaEnLaCola()
        OdontologiaEnvio(db, cola, null, fichaDe = { ficha }, scope = backgroundScope).enviar(paciente, conPermisos = true)
        assertEquals(EstadoEnvioOdontologia.Pendiente, cola.envios(paciente).single().estado)
        OdontologiaEnvio(db, cola, api, fichaDe = { null }, scope = backgroundScope).enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos)
        assertTrue(cola.envios(paciente).single().estado is EstadoEnvioOdontologia.EnEspera)
    }

    // ---------- Spec 104 (T23c, RF-70 a RF-78): la ficha del paciente nuevo ----------

    private val nuevo = "p2"
    private val consultaNueva = "odp-c2"

    /** El motor con la ficha que el dispositivo conoce de verdad (`paciente_extra`), como en la app. */
    private fun TestScope.motorConVinculos() = OdontologiaEnvio(
        db, cola, api,
        fichaDe = { p ->
            if (p == paciente) ficha
            else db.pacientesQueries.extrasDePaciente(p, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }
                .firstOrNull { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }?.valor?.toLongOrNull()
        },
        archivos = archivos, scope = backgroundScope,
    )

    private fun envioDe(clave: String, accion: AccionOdontologia, dato: String, orden: Long, consulta: String? = consultaNueva, datos: Map<String, String> = emptyMap()) =
        EnvioOdontologia(clave, accion, nuevo, dato, consulta, datos, orden)

    private suspend fun prepararSinFicha() {
        db.pacientesQueries.upsertPaciente(
            Paciente(id = nuevo, dni = "30.999.888", nombre = "Juan", apellido = "Nuevo", fechaNacimiento = LocalDate(1990, 5, 10)).toRow(1, dirty = false),
        )
        hq.upsertConsulta(Consulta(consultaNueva, nuevo, medico, OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, LocalDate(2026, 11, 30), EstadoConsulta.CERRADA).toRow(1, dirty = false))
        hq.upsertRegistro(RegistroClinico(IdsFichaPendiente.alerta(nuevo), nuevo, consultaNueva, OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_ALERTA, campos = mapOf("alerta" to "si", "descripcion" to "x", OdontologiaBackend.CAMPO_FICHA to "")).toRow(1, dirty = false))
        hq.upsertRegistro(RegistroClinico("odp-pn", nuevo, consultaNueva, OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_PLAN, LocalDate(2026, 11, 30), mapOf("trabajo" to "Limpieza", OdontologiaBackend.CAMPO_FICHA to "")).toRow(1, dirty = false))
        cola.guardar(envioDe("k0", AccionOdontologia.FICHA, nuevo, 1, consulta = null))
        cola.guardar(envioDe("k1", AccionOdontologia.CONSULTA_ALTA, consultaNueva, 2, consulta = null, datos = mapOf(DATO_FICHA to "k0")))
        cola.guardar(envioDe("k2", AccionOdontologia.ALERTA, IdsFichaPendiente.alerta(nuevo), 3, datos = mapOf("alerta" to "si", "alerta_descripcion" to "x", "version" to "")))
        cola.guardar(envioDe("k3", AccionOdontologia.PLAN_ALTA, "odp-pn", 4, datos = mapOf("trabajo_realizar" to "Limpieza", "fecha" to "2026-11-30")))
    }

    @Test
    fun la_ficha_sale_primera_guarda_el_vinculo_y_despues_salen_la_consulta_y_lo_cargado() = runTest {
        prepararSinFicha()
        motorConVinculos().enviar(nuevo)
        assertEquals(listOf("ficha 30999888", "consulta 8", "alerta si 45", "plan alta Limpieza 2026-11-30"), api.pedidos)
        assertEquals("k0", api.claves.first(), "con su clave")
        assertEquals("Juan", api.fichaDatos["nombre"], "los datos del paciente al enviarla (RF-71)")
        assertEquals("1990-05-10", api.fichaDatos["fecha_nacimiento"])
        val vinculo = db.pacientesQueries.extrasDePaciente(nuevo, OdontologiaRepository.ESPECIALIDAD).lista { it }
            .single { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }
        assertEquals("8" to 0L, vinculo.valor to vinculo.dirty, "el vínculo, sin dirty (RF-78)")
        assertNull(hq.registroPorId(IdsFichaPendiente.alerta(nuevo)).lista { it }.singleOrNull(), "la alerta pasó a la de la ficha")
        assertEquals("8", hq.registroPorId(IdsOdontologiaWeb.alerta(8)).lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_FICHA])
        assertEquals("8", hq.registroPorId(IdsOdontologiaWeb.plan(9)).lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_FICHA])
        assertTrue(cola.envios(nuevo).isEmpty())
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty() && db.pacientesQueries.pacienteExtrasDirty().lista { it.clave }.isEmpty())
    }

    @Test
    fun antes_de_confirmar_la_ficha_los_datos_cargados_quedan_con_la_ficha_vacia_y_se_completan_al_confirmar() = runTest {
        prepararSinFicha()
        api.fallas.addLast(TobbException(0, "red", "sin red"))
        val m = motorConVinculos()
        m.enviar(nuevo)
        assertEquals(listOf("ficha 30999888"), api.pedidos)
        assertEquals("", hq.registroPorId("odp-pn").lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_FICHA])
        m.enviar(nuevo)
        assertEquals(listOf("k0", "k0"), api.claves.take(2), "el reintento lleva la misma clave (RF-76)")
        assertTrue(cola.envios(nuevo).isEmpty())
    }

    @Test
    fun con_la_ficha_rechazada_lo_que_esperaba_no_se_puede_enviar_y_reintentar_vuelve_a_intentar_la_ficha() = runTest {
        prepararSinFicha()
        api.fallas.addLast(TobbException(409, "paciente_ambiguo", "hay más de una ficha de odontología con el DNI 30999888 en la web: avisale al administrador de la web"))
        val m = motorConVinculos()
        m.enviar(nuevo)
        assertEquals(EstadoEnvioOdontologia.Rechazado("hay más de una ficha de odontología con el DNI 30999888 en la web: avisale al administrador de la web"), cola.envio(nuevo, "k0")!!.estado)
        m.enviar(nuevo)
        for (k in listOf("k1", "k2", "k3")) assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA), cola.envio(nuevo, k)!!.estado, k)
        assertEquals(1, api.pedidos.size, "no se pidió nada más")
        clavesDeLaAccion(IdsFichaPendiente.alerta(nuevo), cola.envios(nuevo), AccionDeEnvio.REINTENTAR).forEach { m.reintentar(nuevo, it) }
        assertEquals(listOf("ficha 30999888", "ficha 30999888", "consulta 8", "alerta si 45"), api.pedidos, "la ficha, la consulta y la alerta; el plan espera su Reintentar")
    }

    @Test
    fun descartar_la_ficha_descarta_lo_que_esperaba_y_no_manda_nada() = runTest {
        prepararSinFicha()
        api.fallas.addLast(TobbException(422, "dni_invalido", "DNI malo"))
        val m = motorConVinculos()
        m.enviar(nuevo)
        m.enviar(nuevo)
        clavesDeLaAccion("odp-pn", cola.envios(nuevo), AccionDeEnvio.DESCARTAR).forEach { m.descartar(nuevo, it) }
        assertTrue(cola.envios(nuevo).all { it.estado == EstadoEnvioOdontologia.Descartado })
        m.enviar(nuevo, conPermisos = true)
        assertEquals(1, api.pedidos.size)
        assertTrue(db.pacientesQueries.extrasDePaciente(nuevo, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }.none { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID })
    }

    // ---------- Spec 104 (T23d, RF-75, RF-75b): completar la ficha del paciente vinculado ----------

    private suspend fun marcada(p: String): PacienteExtra? =
        db.pacientesQueries.extrasDePaciente(p, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }.firstOrNull { it.clave == EXTRA_FICHA_COMPLETADA }

    @Test
    fun el_completado_sale_antes_de_la_consulta_y_al_confirmarse_deja_la_marca() = runTest {
        preparar()
        cola.guardar(envio("k0", AccionOdontologia.COMPLETAR_FICHA, paciente, 1, consulta = null))
        cola.guardar(envio("k1", AccionOdontologia.CONSULTA_ALTA, odp, 2, consulta = null))
        motorConVinculos().enviar(paciente)
        assertEquals(listOf("ficha 30111222", "consulta $ficha"), api.pedidos)
        assertEquals("k0", api.claves.first())
        assertEquals(0L, db.pacientesQueries.extrasDePaciente(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it }.single { it.clave == EXTRA_FICHA_COMPLETADA }.dirty)
        assertEquals(listOf<PacienteExtra>(), db.pacientesQueries.extrasDePaciente(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }.filter { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }, "no toca el vínculo")
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun si_el_completado_se_rechaza_la_consulta_sale_igual_y_descartarlo_deja_la_marca() = runTest {
        preparar()
        cola.guardar(envio("k0", AccionOdontologia.COMPLETAR_FICHA, paciente, 1, consulta = null))
        cola.guardar(envio("k1", AccionOdontologia.CONSULTA_ALTA, odp, 2, consulta = null))
        api.fallas.addLast(TobbException(422, "validacion", "Faltan el nombre o el apellido del paciente."))
        val m = motorConVinculos()
        m.enviar(paciente)
        assertEquals(listOf("ficha 30111222", "consulta $ficha"), api.pedidos, "la consulta no esperó")
        assertEquals(EstadoEnvioOdontologia.Rechazado("Faltan el nombre o el apellido del paciente."), cola.envio(paciente, "k0")!!.estado)
        assertNull(marcada(paciente))
        m.descartar(paciente, "k0")
        assertEquals("1", marcada(paciente)?.valor)
    }

    @Test
    fun crear_la_ficha_tambien_cuenta_como_completada() = runTest {
        prepararSinFicha()
        motorConVinculos().enviar(nuevo)
        assertEquals("1", marcada(nuevo)?.valor)
    }

    // ---------- Corrección C3 (2026-12-05): editar o borrar una fila recién agregada después de confirmarse ----------

    /** El repositorio de la app sobre la misma base y cola, con todas las secciones escribiendo (como en la app). */
    private suspend fun repoDeLaApp(): OdontologiaRepository {
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, OdontologiaRepository.ESPECIALIDAD, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(1, dirty = false))
        var n = 100L
        return OdontologiaRepository(db, archivos, lecturaDeLaWeb = true, escritura = EscrituraDelRepositorio(cola, escribe = { true }, dispositivo = "disp", secuencia = { ++n }))
    }

    private val hoyC3 = LocalDate(2026, 12, 5)

    @Test
    fun el_trabajo_recien_agregado_se_edita_y_se_borra_despues_de_confirmarse() = runTest {
        preparar()
        val repo = repoDeLaApp()
        val m = motorConVinculos()
        val t = repo.agregarTrabajoRealizado(paciente, "odw-c43", hoyC3, "Trabajo", debe = 10_000, haber = 0)
        m.enviar(paciente)
        assertTrue(cola.envios(paciente).isEmpty(), "el alta se confirmó (odp → odw-t34)")
        // La pantalla sigue con el id `odp-` que le devolvió el alta.
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTrabajoRealizado(t.id, hoyC3, "Trabajo editado", debe = 20_000, haber = 0, consultaId = "odw-c43"))
        val edicion = cola.envios(paciente).single()
        assertEquals(AccionOdontologia.TRABAJO_EDITAR to IdsOdontologiaWeb.trabajo(34), edicion.accion to edicion.datoId)
        assertEquals(listOf("Trabajo editado"), repo.trabajosRealizados(paciente).map { it.trabajo.texto })
        m.enviar(paciente)
        assertTrue(repo.eliminarTrabajoRealizado(t.id), "la baja también encuentra la fila")
        assertEquals(AccionOdontologia.TRABAJO_BAJA to IdsOdontologiaWeb.trabajo(34), cola.envios(paciente).single().let { it.accion to it.datoId })
    }

    @Test
    fun el_plan_recien_agregado_cambia_cada_campo_y_se_borra_despues_de_confirmarse() = runTest {
        preparar()
        val repo = repoDeLaApp()
        val m = motorConVinculos()
        val p = repo.agregarTrabajoPlan(paciente, "odw-c43", hoyC3, "Limpieza")
        m.enviar(paciente)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan(p.id, "Limpieza profunda"))
        assertTrue(repo.marcarCompletado(p.id, true))
        assertTrue(repo.cambiarFechaPlan(p.id, LocalDate(2026, 12, 10)))
        assertEquals(setOf(IdsOdontologiaWeb.plan(9)), cola.envios(paciente).map { it.datoId }.toSet())
        assertTrue(repo.eliminarTrabajoPlan(p.id))
    }

    @Test
    fun la_radiografia_recien_subida_se_borra_despues_de_confirmarse() = runTest {
        preparar()
        val repo = repoDeLaApp()
        val m = motorConVinculos()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        val r = repo.agregarRadiografia(paciente, "odw-c43", "Placa", "", "placa.png", png, hoyC3).getOrThrow()
        m.enviar(paciente)
        assertTrue(repo.eliminarRadiografia(r.id))
        assertEquals(AccionOdontologia.RADIOGRAFIA_BAJA to IdsOdontologiaWeb.radiografia(5), cola.envios(paciente).single().let { it.accion to it.datoId })
    }

    @Test
    fun completar_un_plan_cuya_alta_no_salio_no_se_pierde() = runTest {
        // El alta del plan no lleva «completado»: el cambio no se puede juntar con ella, sale después.
        preparar()
        val repo = repoDeLaApp()
        val p = repo.agregarTrabajoPlan(paciente, "odw-c43", hoyC3, "Limpieza")
        assertTrue(repo.marcarCompletado(p.id, true))
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan(p.id, "Limpieza profunda"))
        motorConVinculos().enviar(paciente)
        assertEquals(listOf("plan alta Limpieza profunda 2026-12-05", "plan 9 Completado(completado=true)"), api.pedidos, "el texto se junta con el alta; el completado sale después")
    }

    @Test
    fun lo_que_se_carga_en_una_consulta_nueva_ya_confirmada_va_con_la_consulta_de_la_web() = runTest {
        preparar()
        val repo = repoDeLaApp()
        val m = motorConVinculos()
        val c = repo.nuevaConsulta(paciente, medico, hoyC3)
        m.enviar(paciente)
        // La pantalla sigue en la consulta `odp-c…` que abrió.
        repo.guardarAlerta(paciente, c.id, AlertaMedica(true, "Penicilina"))
        assertEquals(IdsOdontologiaWeb.consulta(webC), cola.envios(paciente).single { it.accion == AccionOdontologia.ALERTA }.consultaId)
        m.enviar(paciente)
        assertTrue(cola.envios(paciente).none { it.accion == AccionOdontologia.ALERTA }, "la alerta salió, no quedó «la consulta no se creó»")
    }

    // ---------- Spec 103 (T8, RF-36): lo que la app confirmó cuenta como del médico ----------

    @Test
    fun el_trabajo_confirmado_por_la_app_queda_marcado_como_del_medico_de_su_consulta() = runTest {
        preparar()
        hq.upsertConsulta(Consulta("odw-c43", paciente, medico, OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, LocalDate(2026, 11, 22), EstadoConsulta.CERRADA, remotoId = "43").toRow(1, dirty = false))
        hq.upsertRegistro(RegistroClinico("odp-t1", paciente, "odw-c43", OdontologiaRepository.ESPECIALIDAD, OdontologiaRepository.TIPO_TRABAJO, LocalDate(2026, 11, 22), mapOf("trabajo" to "x")).toRow(1, dirty = false))
        cola.guardar(envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1", 1, datos = mapOf("fecha" to "2026-11-22", "trabajo_realizado" to "x", "debe" to "10.00", "haber" to "0.00")))
        motor().enviar(paciente)
        val c = hq.registroPorId(IdsOdontologiaWeb.trabajo(34)).lista { it.toModel() }.single().campos
        assertEquals("1" to medico, c[OdontologiaBackend.CAMPO_DEL_MEDICO] to c[OdontologiaBackend.CAMPO_DEL_MEDICO_DE])
    }

    // ---------- Spec 008 (T10, RF-25, RF-29): lo pendiente solo sale con la sesión de su médico ----------

    private fun TestScope.motorDe(sesion: () -> String?) =
        OdontologiaEnvio(db, cola, api, fichaDe = { if (it == paciente) ficha else null }, archivos = archivos, scope = backgroundScope, medicoDeLaSesion = sesion)

    private suspend fun consultaDe(id: String, medicoId: String) =
        hq.upsertConsulta(Consulta(id, paciente, medicoId, OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, LocalDate(2026, 11, 22), EstadoConsulta.CERRADA, remotoId = id.removePrefix("odw-c")).toRow(1, dirty = false))

    @Test
    fun con_la_sesion_de_otro_medico_no_sale_y_vuelve_el_suyo_y_sale() = runTest {
        preparar()
        cola.sumar(envio("k-a", AccionOdontologia.ALERTA, IdsOdontologiaWeb.alerta(ficha), 1, datos = mapOf("alerta" to "si", "alerta_descripcion" to "x", "version" to "")).copy(medicoId = medico))
        motorDe { "tobb-m99" }.enviar(paciente, conPermisos = true)
        motorDe { null }.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos, "ni con otro médico ni sin sesión")
        assertEquals(EstadoEnvioOdontologia.Pendiente, cola.envios(paciente).single().estado, "se conserva tal cual")
        motorDe { medico }.enviar(paciente, conPermisos = true)
        assertEquals(listOf("alerta si 43"), api.pedidos)
        assertTrue(cola.envios(paciente).isEmpty())
    }

    @Test
    fun un_envio_viejo_sin_medico_es_del_medico_de_su_consulta() = runTest {
        preparar()
        consultaDe("odw-c43", medico)
        alertaEnLaCola()
        motorDe { "tobb-m99" }.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos)
        motorDe { medico }.enviar(paciente, conPermisos = true)
        assertEquals(listOf("alerta si 43"), api.pedidos)
    }

    @Test
    fun la_ficha_vieja_sin_medico_es_del_medico_de_la_consulta_que_la_sigue_y_sin_ninguno_queda_en_espera() = runTest {
        preparar()
        cola.sumar(envio("k-consulta", AccionOdontologia.CONSULTA_ALTA, odp, 2, consulta = null))
        motorDe { "tobb-m99" }.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos, "la consulta odp-c1 es de $medico")
        cola.quitar(paciente, "k-consulta")
        cola.sumar(envio("k-sin", AccionOdontologia.ALERTA, IdsOdontologiaWeb.alerta(ficha), 3, consulta = null, datos = mapOf("alerta" to "si")))
        motorDe { medico }.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos)
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_EL_MEDICO, porPermiso = true), cola.envios(paciente).single().estado)
        assertEquals("falta el médico que lo cargó", MOTIVO_FALTA_EL_MEDICO)
    }

    // ---------- Spec 009 (RF-9, RF-10): la cola de un registro absorbido ----------

    @Test
    fun la_cola_de_un_registro_absorbido_sale_una_vez_y_a_nombre_del_que_queda() = runTest {
        val absorbido = "p0"
        preparar()
        db.pacientesQueries.upsertPaciente(Paciente(id = absorbido, dni = "99000123", nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        // La consulta del dispositivo y lo que cuelga de ella eran del registro que se absorbe.
        hq.upsertConsulta(Consulta(odp, absorbido, medico, OdontologiaRepository.ESPECIALIDAD, OdontologiaBackend.TIPO_CONSULTA, LocalDate(2026, 11, 22), EstadoConsulta.CERRADA).toRow(1, dirty = false))
        cola.sumar(EnvioOdontologia("k-consulta", AccionOdontologia.CONSULTA_ALTA, absorbido, odp, null, emptyMap(), 1))
        cola.sumar(EnvioOdontologia("k-alerta", AccionOdontologia.ALERTA, absorbido, IdsOdontologiaWeb.alerta(ficha), odp, mapOf("alerta" to "si", "alerta_descripcion" to "", "version" to ""), 2))

        com.salud360.core.data.repos.PacientesRepository(db).absorber(absorbido, paciente)

        assertEquals(listOf(paciente, paciente), cola.envios(paciente).map { it.pacienteId })
        assertEquals(emptyList(), cola.envios(absorbido))
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val guardados = db.pacientesQueries.extrasDePaciente(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }
            .filter { it.clave.startsWith(com.salud360.core.data.odontologia.PREFIJO_COLA_ODONTOLOGIA) }
        assertEquals(listOf(paciente, paciente), guardados.map { json.decodeFromString(EnvioOdontologia.serializer(), it.valor).pacienteId }, "el JSON también se pasó")

        val m = motor()
        m.enviar(paciente)
        assertEquals(listOf("consulta 7", "alerta si 45"), api.pedidos)
        assertEquals(emptyList(), cola.envios(paciente), "confirmado: sale de la cola")
        assertEquals(emptyList(), cola.envios(absorbido), "nada vuelve al absorbido")
        assertEquals(paciente, hq.consultaPorId(IdsOdontologiaWeb.consulta(webC)).lista { it.toModel() }.single().pacienteId)
        assertEquals(emptyList(), hq.consultasDePacienteTodas(absorbido).lista { it.id })
        assertEquals(emptyList(), hq.registrosDePacienteTodos(absorbido, OdontologiaRepository.ESPECIALIDAD).lista { it.id })
        assertEquals(emptyList(), db.pacientesQueries.extrasDePaciente(absorbido, OdontologiaRepository.ESPECIALIDAD).lista { it.clave })

        m.enviar(paciente, conPermisos = true)
        m.enviar(absorbido, conPermisos = true)
        assertEquals(listOf("consulta 7", "alerta si 45"), api.pedidos, "no se manda dos veces")
    }

    // ---------- Spec 105 (T7, RF-7, RF-9, RF-23): una consulta de ortodoncia como referencia ----------

    private val ortodoncia = "odw-c50"

    /** Una consulta de ortodoncia (tipo 1) del médico traída de la web, con su marca, como la deja la lectura (T4). */
    private suspend fun conConsultaDeOrtodoncia() {
        preparar()
        consultaDe(ortodoncia, medico)
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, OdontologiaRepository.ESPECIALIDAD, claveDeConsultaDeOrtodoncia(ortodoncia), "1").toRow(1, dirty = false))
    }

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    /** Lo que el médico carga desde la consulta de ortodoncia en las cinco secciones de la 104. */
    private suspend fun cargarDesdeOrtodoncia(repo: OdontologiaRepository) {
        repo.guardarAlerta(paciente, ortodoncia, AlertaMedica(true, "Penicilina"))
        repo.guardarOdontograma(paciente, ortodoncia, OdontogramaPaciente(tiempoEstimado = "18 meses").cambiarPieza(16) { it.tocarCara(Cara.CENTRO) })
        repo.agregarTrabajoPlan(paciente, ortodoncia, hoyC3, "Brackets")
        repo.agregarTrabajoRealizado(paciente, ortodoncia, hoyC3, "Cuota", debe = 0, haber = 30_000)
        repo.agregarRadiografia(paciente, ortodoncia, "Tele", "", "tele.png", png, hoyC3).getOrThrow()
    }

    @Test
    fun desde_una_consulta_de_ortodoncia_cada_seccion_sale_con_esa_consulta_y_se_confirma_como_siempre() = runTest {
        conConsultaDeOrtodoncia()
        val repo = repoDeLaApp()
        val m = motorDe { medico }
        cargarDesdeOrtodoncia(repo)
        m.enviar(paciente)
        assertEquals(listOf("alerta si 50", "odontograma 52", "plan alta Brackets 2026-12-05", "trabajo alta 2026-12-05 0.00 300.00", "radiografia tele.png 11"), api.pedidos)
        assertEquals(List(5) { 50L }, api.referencias, "la web recibe la consulta de ortodoncia como referencia")
        assertTrue(cola.envios(paciente).isEmpty(), "todo confirmado")
        // Confirmado como en la 104: lo de la web cuelga de la consulta de ortodoncia y el trabajo es del médico de esa consulta.
        assertEquals(ortodoncia, hq.registroPorId(IdsOdontologiaWeb.alerta(ficha)).lista { it.toModel() }.single().consultaId)
        assertEquals(ortodoncia, hq.registroPorId(IdsOdontologiaWeb.plan(9)).lista { it.toModel() }.single().consultaId)
        val t = hq.registroPorId(IdsOdontologiaWeb.trabajo(34)).lista { it.toModel() }.single()
        assertEquals(Triple(ortodoncia, "1", medico), Triple(t.consultaId, t.campos[OdontologiaBackend.CAMPO_DEL_MEDICO], t.campos[OdontologiaBackend.CAMPO_DEL_MEDICO_DE]))
        // La edición del trabajo desde la consulta de ortodoncia también la lleva (RF-25 de la 104).
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTrabajoRealizado(IdsOdontologiaWeb.trabajo(34), hoyC3, "Cuota 1", debe = 0, haber = 30_000, consultaId = ortodoncia))
        m.enviar(paciente)
        assertEquals(50L, api.referencias.last())
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty() && hq.consultasDirty().lista { it.id }.isEmpty(), "nada queda dirty")
    }

    @Test
    fun si_la_web_todavia_no_acepta_la_consulta_de_ortodoncia_queda_rechazado_sin_perder_nada() = runTest {
        // RF-9 / R-2: la lectura de la 105 llegó a producción sin la escritura: la web rechaza la referencia (422 de la 104).
        conConsultaDeOrtodoncia()
        val repo = repoDeLaApp()
        val m = motorDe { medico }
        cargarDesdeOrtodoncia(repo)
        val ajena = "La consulta de referencia no es una consulta de odontología de este paciente."
        repeat(5) { api.fallas.addLast(TobbException(422, "validacion", ajena)) }
        repeat(5) { m.enviar(paciente) }
        assertEquals(5, api.pedidos.size, "cada uno se intentó una vez")
        assertTrue(cola.envios(paciente).all { it.estado == EstadoEnvioOdontologia.Rechazado(ajena) }, "«No se pudo enviar: <motivo de la web>»")
        advanceTimeBy(3_600_000); runCurrent()
        assertEquals(5, api.pedidos.size, "un rechazo no se reintenta solo")

        // Nada del dispositivo se perdió: se sigue viendo lo cargado y nada quedó dirty.
        assertEquals(AlertaMedica(true, "Penicilina"), repo.alerta(paciente))
        assertEquals("18 meses", repo.odontograma(paciente).tiempoEstimado)
        assertEquals(listOf("Brackets"), repo.plan(paciente).map { it.texto })
        assertEquals(listOf("Cuota"), repo.trabajosRealizados(paciente).map { it.trabajo.texto })
        assertEquals(listOf("Tele"), repo.radiografias(paciente).map { it.titulo })
        assertTrue(hq.registrosDirty().lista { it.id }.isEmpty() && hq.archivosDirty().lista { it.id }.isEmpty())

        // Con la web ya actualizada: «Reintentar» lo manda con la misma consulta; «Descartar» no manda y oculta el alta.
        val plan = repo.plan(paciente).single().id
        clavesDeLaAccion(plan, cola.envios(paciente), AccionDeEnvio.DESCARTAR).forEach { m.descartar(paciente, it) }
        assertTrue(repo.plan(paciente).isEmpty())
        cola.envios(paciente).filter { it.estado is EstadoEnvioOdontologia.Rechazado }.forEach { m.reintentar(paciente, it.clave) }
        assertEquals(List(5) { 50L } + List(4) { 50L }, api.referencias)
        assertEquals(1, api.pedidos.count { it.startsWith("plan alta") }, "el plan descartado no salió de nuevo")
        assertEquals(listOf(EstadoEnvioOdontologia.Descartado), cola.envios(paciente).map { it.estado })
    }

    // ---------- Spec 108 (A3, RF-16, RF-26, RF-28, RF-28b, RF-30): secciones de una fila y cuotas ----------

    private val historia = IdsOdontologiaWeb.historiaMedica(ficha)
    private val esp = OdontologiaRepository.ESPECIALIDAD

    private fun fila(id: String, tipo: String, campos: Map<String, String>, fecha: LocalDate? = null, consulta: String? = "odw-c40", activo: Boolean = true) =
        RegistroClinico(id, paciente, consulta, esp, tipo, fecha, campos, activo = activo)

    private suspend fun guardarFila(r: RegistroClinico) = hq.upsertRegistro(r.toRow(1, dirty = false))
    private suspend fun leerFila(id: String) = hq.registroPorId(id).lista { it.toModel() }.singleOrNull()
    private suspend fun marcas() = db.pacientesQueries.extrasDePaciente(paciente, esp).lista { it.toModel() }.filter { it.clave.startsWith(OdontologiaBackend.PREFIJO_MARCA) }
    private suspend fun reemplazo(odp: String) = db.pacientesQueries.extrasDePaciente(paciente, esp).lista { it.toModel() }.firstOrNull { it.clave == PREFIJO_REEMPLAZO + odp }?.valor
    private suspend fun nadaDirty() = hq.registrosDirty().lista { it.id }.isEmpty() && hq.consultasDirty().lista { it.id }.isEmpty()

    private val datosHistoria = (1..8).associate { "check$it" to if (it == 2) "1" else "0" } + mapOf(CAMPO_TRATAMIENTO_MEDICO to "si", CAMPO_MEDICACION to "")

    private fun cuotaCampos(cuota: String, valor: String = "1500.00") =
        mapOf("cuota" to cuota, "valor" to valor, "descripcion" to "", "extra" to "", "fecha" to "2026-12-01", "pagado" to "0")

    @Test
    fun la_historia_medica_sale_entera_con_su_consulta_y_al_confirmarse_queda_lo_que_devolvio_la_web() = runTest {
        preparar()
        // La fila de la web, con medicación vieja y «Ya no figura en la web» (la web la había borrado: RF-14 la crea de nuevo).
        guardarFila(fila(historia, TIPO_HISTORIA_MEDICA, mapOf("check1" to "1", CAMPO_TRATAMIENTO_MEDICO to "Si", CAMPO_MEDICACION to "Aspirina", OdontologiaBackend.CAMPO_FICHA to "7")))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, esp, OdontologiaBackend.PREFIJO_MARCA + historia, "2026-12-01").toRow(1, dirty = false))
        cola.sumar(envio("k-hm", AccionOdontologia.HISTORIA_MEDICA, historia, 1, datos = datosHistoria))
        motor().enviar(paciente)
        assertEquals(listOf("seccion HISTORIA_MEDICA 7 $datosHistoria"), api.pedidos)
        assertEquals(listOf(43L), api.referencias, "con la consulta desde la que se guardó")
        val r = leerFila(historia)!!
        assertEquals("0", r.campos["check1"])
        assertEquals("1", r.campos["check2"])
        assertEquals("si", r.campos[CAMPO_TRATAMIENTO_MEDICO])
        assertEquals("", r.campos[CAMPO_MEDICACION], "vacía = vacía: lo devuelto reemplaza la fila entera")
        assertEquals(Triple("odw-c43", "11", "7"), Triple(r.consultaId, r.remotoId, r.campos[OdontologiaBackend.CAMPO_FICHA]))
        assertTrue(marcas().isEmpty(), "confirmada, ya figura en la web")
        assertTrue(cola.envios(paciente).isEmpty())
        assertTrue(nadaDirty())
    }

    @Test
    fun un_examen_sin_fila_en_el_dispositivo_se_crea_con_lo_que_devolvio_la_web() = runTest {
        preparar()
        val id = IdsOdontologiaWeb.examenClinico(ficha)
        val datos = SeccionDeUnaFila.EXAMEN_CLINICO.casillas.associateWith { "0" }
        cola.sumar(envio("k-ec", AccionOdontologia.EXAMEN_CLINICO, id, 1, datos = datos))
        motor().enviar(paciente)
        val r = leerFila(id)!!
        assertEquals(TIPO_EXAMEN_CLINICO, r.tipo)
        assertEquals(datos, r.campos - OdontologiaBackend.CAMPO_FICHA, "todo en «no», como la web")
        assertTrue(nadaDirty())
    }

    @Test
    fun con_otro_envio_de_la_misma_seccion_pendiente_se_sigue_viendo_lo_del_dispositivo() = runTest {
        // RF-30: el primero (ya salido) se confirma; el segundo se rechaza: la fila sigue con lo último cargado en el dispositivo.
        preparar()
        val enDispositivo = fila(historia, TIPO_HISTORIA_MEDICA, datosHistoria + (CAMPO_MEDICACION to "Ibuprofeno") + (OdontologiaBackend.CAMPO_FICHA to "7"))
        guardarFila(enDispositivo)
        cola.guardar(envio("k1", AccionOdontologia.HISTORIA_MEDICA, historia, 1, datos = datosHistoria).copy(estado = EstadoEnvioOdontologia.Enviando, intentos = 1))
        cola.guardar(envio("k2", AccionOdontologia.HISTORIA_MEDICA, historia, 2, datos = datosHistoria + (CAMPO_MEDICACION to "Ibuprofeno")))
        api.fallas.addLast(null)
        api.fallas.addLast(TobbException(422, "validacion", "x"))
        motor().enviar(paciente)
        assertEquals(2, api.pedidos.size)
        assertEquals("Ibuprofeno", leerFila(historia)!!.campos[CAMPO_MEDICACION])
        assertEquals(listOf("k2"), cola.envios(paciente).map { it.clave })
    }

    @Test
    fun una_cuota_nueva_pasa_de_odp_a_odw_con_su_consulta_y_su_cambio_siguiente_va_a_la_cuota_de_la_web() = runTest {
        preparar()
        guardarFila(fila("odp-q1", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota adicional", CAMPO_VALOR_CENTAVOS to "150050"), LocalDate(2026, 12, 1), consulta = "odw-c43"))
        cola.guardar(envio("k1", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1, datos = cuotaCampos("Cuota adicional", "1500.50")).copy(estado = EstadoEnvioOdontologia.Enviando, intentos = 1))
        cola.guardar(envio("k2", AccionOdontologia.CUOTA_EDITAR, "odp-q1", 2, consulta = "odw-c44", datos = mapOf("pagado" to "1")))
        motor().enviar(paciente)
        assertEquals(listOf("cuota alta Cuota adicional 1500.50", "cuota 61 {pagado=1}"), api.pedidos)
        assertEquals(listOf(43L, 44L), api.referencias, "cada cuota con la consulta desde la que se creó o se cambió")
        assertNull(leerFila("odp-q1"))
        assertEquals("odw-q61", reemplazo("odp-q1"), "la pantalla sigue con el odp- (C3)")
        val r = leerFila("odw-q61")!!
        assertEquals(TIPO_CUOTA, r.tipo)
        assertEquals(Triple("150050", "1", "odw-c44"), Triple(r.campos[CAMPO_VALOR_CENTAVOS], r.campos[CAMPO_PAGADO], r.consultaId))
        assertEquals(LocalDate(2026, 12, 1), r.fecha)
        assertEquals("7", r.campos[OdontologiaBackend.CAMPO_FICHA])
        assertTrue(cola.envios(paciente).isEmpty())
        assertTrue(nadaDirty())
    }

    @Test
    fun generar_manda_todas_las_cuotas_en_un_pedido_y_cada_una_pasa_a_su_cuota_de_la_web() = runTest {
        preparar()
        guardarFila(fila("odp-q1", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota inicial 1", CAMPO_VALOR_CENTAVOS to "150000"), LocalDate(2026, 12, 1)))
        guardarFila(fila("odp-q2", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota mensual 1", CAMPO_VALOR_CENTAVOS to "50000"), LocalDate(2026, 12, 1)))
        val cuotas = listOf(CuotaDelEnvio("odp-q1", cuotaCampos("Cuota inicial 1")), CuotaDelEnvio("odp-q2", cuotaCampos("Cuota mensual 1", "500.00")))
        cola.guardar(envio("k-g", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = datosDeGenerar(cuotas)).copy(estado = EstadoEnvioOdontologia.Enviando, intentos = 1))
        cola.guardar(envio("k-e", AccionOdontologia.CUOTA_EDITAR, "odp-q2", 2, datos = mapOf("descripcion" to "Diciembre")))
        motor().enviar(paciente)
        assertEquals(listOf("cuotas generar [Cuota inicial 1, Cuota mensual 1]", "cuota 72 {descripcion=Diciembre}"), api.pedidos)
        assertEquals(listOf("k-g", "k-e"), api.claves, "un solo envío para todas")
        assertNull(leerFila("odp-q1"))
        assertNull(leerFila("odp-q2"))
        assertEquals(listOf("odw-q71", "odw-q72"), listOf(reemplazo("odp-q1"), reemplazo("odp-q2")))
        assertEquals("Cuota inicial 1", leerFila("odw-q71")!!.campos[CAMPO_CUOTA])
        assertEquals("50000", leerFila("odw-q72")!!.campos[CAMPO_VALOR_CENTAVOS])
        assertEquals("Diciembre", leerFila("odw-q72")!!.campos[CAMPO_DESCRIPCION_CUOTA])
        assertTrue(cola.envios(paciente).isEmpty())
        assertTrue(nadaDirty())
    }

    @Test
    fun la_baja_confirmada_saca_la_cuota_sin_marca() = runTest {
        // RF-28b: borrada desde la app, no queda ni con «Ya no figura en la web».
        preparar()
        guardarFila(fila("odw-q30", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota mensual 3", OdontologiaBackend.CAMPO_FICHA to "7"), LocalDate(2026, 12, 1)))
        cola.sumar(envio("k1", AccionOdontologia.CUOTA_BAJA, "odw-q30", 1))
        motor().enviar(paciente)
        assertEquals(listOf("cuota baja 30"), api.pedidos)
        assertNull(leerFila("odw-q30"))
        assertTrue(marcas().isEmpty())
        assertTrue(cola.envios(paciente).isEmpty())
        assertTrue(nadaDirty())
    }

    @Test
    fun el_cambio_de_una_cuota_que_la_web_ya_no_tiene_queda_rechazado_y_al_descartar_deja_de_verse_sin_marca() = runTest {
        // RF-28: «Esa cuota ya no existe en la web», con «Descartar»; no se recrea.
        preparar()
        guardarFila(fila("odw-q30", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota mensual 3", OdontologiaBackend.CAMPO_FICHA to "7"), LocalDate(2026, 12, 1)))
        cola.sumar(envio("k1", AccionOdontologia.CUOTA_EDITAR, "odw-q30", 1, datos = mapOf("pagado" to "1")))
        api.fallas.addLast(TobbException(404, "no_encontrado", "Esa cuota ya no existe en la web"))
        val m = motor()
        m.enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.Rechazado("Esa cuota ya no existe en la web", yaNoExiste = true), cola.envio(paciente, "k1")!!.estado)
        assertTrue(leerFila("odw-q30")!!.activo, "hasta que el médico elija, se ve")
        m.descartar(paciente, "k1")
        assertEquals(false, leerFila("odw-q30")!!.activo)
        assertTrue(marcas().isEmpty())
        assertEquals(1, api.pedidos.size, "no se recrea")
        assertTrue(nadaDirty())
    }

    @Test
    fun una_web_sin_la_108_deja_las_cuotas_en_espera_sin_perder_nada() = runTest {
        // RF-44: 404 sin código = la web todavía no acepta estos cambios.
        preparar()
        guardarFila(fila("odp-q1", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota adicional"), LocalDate(2026, 12, 1)))
        cola.sumar(envio("k1", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1, datos = cuotaCampos("Cuota adicional")))
        api.fallas.addLast(TobbException(404, null, "Not Found"))
        motor().enviar(paciente)
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_WEB_SIN_ESCRITURA, porPermiso = true), cola.envio(paciente, "k1")!!.estado)
        assertTrue(leerFila("odp-q1")!!.activo)
    }

    @Test
    fun descartar_un_generar_rechazado_oculta_sus_cuotas_y_descarta_sus_cambios() = runTest {
        preparar()
        guardarFila(fila("odp-q1", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota inicial 1"), LocalDate(2026, 12, 1)))
        guardarFila(fila("odp-q2", TIPO_CUOTA, mapOf(CAMPO_CUOTA to "Cuota mensual 1"), LocalDate(2026, 12, 1)))
        val cuotas = listOf(CuotaDelEnvio("odp-q1", cuotaCampos("Cuota inicial 1")), CuotaDelEnvio("odp-q2", cuotaCampos("Cuota mensual 1")))
        cola.guardar(envio("k-g", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = datosDeGenerar(cuotas)).copy(estado = EstadoEnvioOdontologia.Rechazado("Cuota 2: x"), intentos = 1))
        cola.guardar(envio("k-e", AccionOdontologia.CUOTA_EDITAR, "odp-q2", 2, datos = mapOf("pagado" to "1")))
        val m = motor()
        clavesDeLaAccion("odp-q1", cola.envios(paciente), AccionDeEnvio.DESCARTAR).forEach { m.descartar(paciente, it) }
        assertEquals(listOf(false, false), listOf(leerFila("odp-q1")!!.activo, leerFila("odp-q2")!!.activo), "la web no las tiene")
        assertTrue(cola.envios(paciente).all { it.estado == EstadoEnvioOdontologia.Descartado }, "el cambio de una cuota que nunca existió tampoco sale")
        m.enviar(paciente, conPermisos = true)
        assertEquals(emptyList(), api.pedidos)
        assertTrue(nadaDirty())
    }
}
