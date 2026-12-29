package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.DeTusTrabajos
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.IdsFichaPendiente
import com.salud360.core.data.odontologia.DATO_FICHA
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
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
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.SECCIONES_ESCRITURA
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.consultasDeOrtodoncia
import com.salud360.core.data.network.hc.CuotaWebDto
import com.salud360.core.data.network.hc.OrtodonciaWebDto
import com.salud360.core.data.odontologia.CAMPO_ALTA_CUOTA
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_DESCRIPCION_CUOTA
import com.salud360.core.data.odontologia.CAMPO_MEDICACION
import com.salud360.core.data.odontologia.CAMPO_PAGADO
import com.salud360.core.data.odontologia.CAMPO_TRATAMIENTO_MEDICO
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.CASILLAS_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.CuotaEnPantalla
import com.salud360.core.data.odontologia.DatosDeCuota
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.HistoriaParaEnviar
import com.salud360.core.data.odontologia.PREFIJO_REEMPLAZO
import com.salud360.core.data.odontologia.RespuestaTratamiento
import com.salud360.core.data.odontologia.SECCIONES_QUE_ESCRIBEN
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TIPO_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.TextosEscrituraOrtodoncia
import com.salud360.core.data.odontologia.camposDeCuotaNueva
import com.salud360.core.data.odontologia.cuotaAdicional
import com.salud360.core.data.odontologia.cuotasDelEnvio
import com.salud360.core.data.odontologia.cuotasGeneradas
import com.salud360.core.data.odontologia.cuotasOrdenadas
import com.salud360.core.data.odontologia.datosDeCuota
import com.salud360.core.data.odontologia.formularioDeCuota
import com.salud360.core.data.odontologia.formularioDeLaFila
import com.salud360.core.data.odontologia.formularioVacio
import com.salud360.core.data.odontologia.historiaParaEnviar
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.assertFalse
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.Paciente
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
 * El repositorio de odontología cuando escriben las secciones habilitadas (spec 104, T17, RF-1, RF-2, RF-10, RF-22, RF-24,
 * RF-25, RF-27, RF-50): cambia lo del dispositivo enseguida (altas `odp-`, cambios y bajas de lo de la web) y deja el envío en
 * la cola; lo que no escribe sigue en solo lectura y lo de la 101 sigue oculto. Base temporal; datos inventados.
 */
class OdontologiaRepositoryEscrituraTest {
    private val paciente = "p-99000301"
    private val medico = "m-99000301"
    private val hoy = LocalDate.parse("2026-11-22")
    private val ficha = 7L
    private val consulta = "odw-c42"

    private class WebFalsa(
        /** Spec 108: el bloque `ortodoncia` que manda la web (null = servidor sin la 105). */
        var ortodoncia: OrtodonciaWebDto? = null,
    ) : OdontologiaApi {
        override suspend fun perfil(): PerfilOdontologiaDto = PerfilOdontologiaDto()
        override suspend fun pagina(desde: Int, limite: Int): PaginaCartera = PaginaCartera(emptyList(), false)
        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> = listOf(HcPacienteFicha(id = 7, dni = "30111222"))
        override suspend fun archivo(radiografiaWebId: Long): ByteArray = byteArrayOf(1)
        override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto = HistoriaOdontologiaDto(
            pacienteId = pacienteWebId,
            alerta = AlertaWebDto(id = 1, alerta = "no", alertaDescripcion = "de la web", version = "v1"),
            odontograma = OdontogramaWebDto(id = 1, tiempoEstimado = "de la web", version = "v2"),
            planTratamiento = listOf(PlanWebDto(id = 5, trabajoRealizar = "Plan de la web", fecha = "2026-06-05", consultaId = 42)),
            trabajoRealizado = listOf(TrabajoWebDto(id = 26, fecha = "2025-10-14", trabajoRealizado = "Trabajo de la web", debe = "1500.50", haber = "-250.50", consultaId = 42)),
            radiografias = listOf(RadiografiaWebDto(id = 9001, titulo = "Placa de la web", nombreOriginal = "placa.png", esImagen = true, createdAt = "2026-11-20 13:00:00")),
            consultas = listOf(
                ConsultaOdontologiaWebDto(id = 42, estado = "cerrada", activo = 1, fecha = "2026-11-20", tipo = 5),
                // Spec 105: una consulta de ortodoncia (tipo 1) del médico, en curso en la web.
                ConsultaOdontologiaWebDto(id = 50, estado = "en_curso", activo = 1, fecha = "2026-11-21", tipo = 1),
            ),
            ortodoncia = ortodoncia,
        )
    }

    private class Contexto(
        val db: Salud360Db, val repo: OdontologiaRepository, val repo101: OdontologiaRepository, val cola: ColaOdontologia, val avisos: MutableList<Id>,
        val web: WebFalsa, val backend: OdontologiaBackend,
    )

    private fun conEscritura(secciones: List<String> = SECCIONES_ESCRITURA, ortodoncia: OrtodonciaWebDto? = null, bloque: suspend Contexto.() -> Unit) {
        val archivo = File.createTempFile("salud360-odo-escritura", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odo-escritura", "").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    val db = Salud360Db(driver)
                    db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(0, dirty = false))
                    db.historiaClinicaQueries.upsertConsulta(Consulta("c101", paciente, medico, OdontologiaRepository.ESPECIALIDAD, "consulta", hoy, EstadoConsulta.ABIERTA).toRow(0, dirty = true))
                    val store = ArchivoStore(adjuntos.absolutePath)
                    val repo101 = OdontologiaRepository(db, store)
                    repo101.guardarAlerta(paciente, "c101", AlertaMedica(alerta = true, descripcion = "del dispositivo"))
                    repo101.agregarTrabajoPlan(paciente, "c101", hoy, "Plan del dispositivo")
                    val pacientes = PacientesHcRepository(
                        db, PacientesHcApis(mapOf(OdontologiaRepository.ESPECIALIDAD to PacientesOdontologiaApi(WebFalsa()))), emptyMap(),
                        estrategias = mapOf(OdontologiaRepository.ESPECIALIDAD to EstrategiaCartera.POR_DNI),
                    )
                    val web = WebFalsa(ortodoncia)
                    val cola = ColaOdontologia(db)
                    val backend = OdontologiaBackend(db, web, pacientes, cola = cola)
                    backend.traerConsultas(paciente, medico)
                    val avisos = mutableListOf<Id>()
                    var n = 0L
                    val escritura = EscrituraDelRepositorio(cola, escribe = { it in secciones }, dispositivo = "disp", avisar = { avisos += it }, secuencia = { ++n }, medicoDeLaSesion = { medico })
                    val repo = OdontologiaRepository(db, store, lecturaDeLaWeb = true, escritura = escritura)
                    Contexto(db, repo, repo101, cola, avisos, web, backend).bloque()
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private suspend fun Contexto.envios(): List<EnvioOdontologia> = cola.envios(paciente)
    private suspend fun Contexto.nadaDirtyNuevo() {
        assertEquals(listOf("c101"), db.historiaClinicaQueries.consultasDirty().lista { it.id }, "solo la cabecera de la 101, como estaba")
        assertTrue(db.historiaClinicaQueries.registrosDirty().lista { it.id }.isEmpty())
        assertTrue(db.historiaClinicaQueries.archivosDirty().lista { it.id }.isEmpty())
        assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it.clave }.isEmpty())
    }

    // ---------- Alerta y odontograma (RF-20, RF-21, RF-40) ----------

    @Test
    fun la_alerta_cambia_en_el_dispositivo_y_queda_su_envio_con_la_version_leida() = conEscritura {
        repo.guardarAlerta(paciente, consulta, AlertaMedica(alerta = true, descripcion = "Penicilina"))
        assertEquals(AlertaMedica(true, "Penicilina"), repo.alerta(paciente))
        val e = envios().single()
        assertEquals(AccionOdontologia.ALERTA, e.accion)
        assertEquals("odw-alerta-7", e.datoId)
        assertEquals(consulta, e.consultaId, "la consulta desde la que se guarda")
        assertEquals(mapOf("alerta" to "si", "alerta_descripcion" to "Penicilina", "version" to "v1"), e.datos)
        assertTrue(e.clave.startsWith("odo:disp:odw-alerta-7.") && e.clave.endsWith(":alerta"), e.clave)
        assertEquals(listOf(paciente), avisos, "el motor espera ~4 s antes de mandar (RF-31)")
        assertEquals(consulta, db.historiaClinicaQueries.registroPorId("odw-alerta-7").lista { it.toModel() }.single().consultaId)
        nadaDirtyNuevo()
    }

    @Test
    fun la_alerta_sin_elegir_no_se_manda() = conEscritura {
        repo.guardarAlerta(paciente, consulta, AlertaMedica(alerta = null, descripcion = "x"))
        assertTrue(envios().isEmpty())
    }

    @Test
    fun el_odontograma_se_manda_entero_con_su_version() = conEscritura {
        val o = OdontogramaPaciente(tiempoEstimado = "3 meses").cambiarPieza(16) { it.tocarCara(Cara.CENTRO) }
        repo.guardarOdontograma(paciente, consulta, o)
        assertEquals(o, repo.odontograma(paciente))
        val e = envios().single()
        assertEquals(AccionOdontologia.ODONTOGRAMA, e.accion)
        assertEquals("v2", e.datos["version"])
        assertEquals("3 meses", e.datos["tiempo_estimado"])
        assertTrue("16" in e.datos.getValue("piezas"))
    }

    @Test
    fun una_seccion_que_no_escribe_sigue_en_solo_lectura() = conEscritura(secciones = listOf("plan_tratamiento")) {
        assertFailsWith<IllegalStateException> { repo.guardarAlerta(paciente, consulta, AlertaMedica(true, "x")) }
        assertFailsWith<IllegalStateException> { repo.agregarTrabajoRealizado(paciente, consulta, hoy, "x", 100, 0) }
        assertTrue(repo.agregarRadiografia(paciente, consulta, "t", "", "a.jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()), hoy).isFailure)
        assertEquals(AlertaMedica(false, "de la web"), repo.alerta(paciente))
        assertTrue(envios().isEmpty())
        repo.agregarTrabajoPlan(paciente, consulta, hoy, "Corona")
        assertEquals(1, envios().size, "la que escribe, escribe")
    }

    // ---------- Plan (RF-22, RF-27, RF-42) ----------

    @Test
    fun el_plan_se_agrega_con_id_odp_y_cada_cambio_manda_su_campo() = conEscritura {
        val nuevo = repo.agregarTrabajoPlan(paciente, consulta, hoy, "Corona")
        assertTrue(nuevo.id.startsWith("odp-p"), nuevo.id)
        assertEquals(listOf("Corona", "Plan de la web"), repo.plan(paciente).map { it.texto }, "se ve enseguida, sin lo de la 101")
        repo.cambiarFechaPlan("odw-p5", LocalDate.parse("2026-12-01"))
        repo.marcarCompletado("odw-p5", true)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan("odw-p5", "Plan editado"))
        val p5 = repo.plan(paciente).single { it.id == "odw-p5" }
        assertEquals(Triple(LocalDate.parse("2026-12-01"), true, "Plan editado"), Triple(p5.fecha, p5.completado, p5.texto))
        assertEquals(
            listOf(
                AccionOdontologia.PLAN_ALTA to mapOf("trabajo_realizar" to "Corona", "fecha" to "2026-11-22"),
                AccionOdontologia.PLAN_FECHA to mapOf("fecha" to "2026-12-01"),
                AccionOdontologia.PLAN_COMPLETADO to mapOf("completado" to "1"),
                AccionOdontologia.PLAN_TEXTO to mapOf("trabajo_realizar" to "Plan editado"),
            ),
            envios().map { it.accion to it.datos },
        )
        repo.eliminarTrabajoPlan("odw-p5")
        assertEquals(listOf("Corona"), repo.plan(paciente).map { it.texto })
        assertEquals(AccionOdontologia.PLAN_BAJA, envios().last().accion)
        // Borrar el que todavía no llegó a la web no manda nada.
        repo.eliminarTrabajoPlan(nuevo.id)
        assertTrue(envios().none { it.datoId == nuevo.id })
        nadaDirtyNuevo()
    }

    // ---------- Trabajo realizado (RF-23 a RF-25) ----------

    @Test
    fun el_trabajo_realizado_va_en_centavos_y_un_monto_sin_tocar_viaja_exacto() = conEscritura {
        val nuevo = repo.agregarTrabajoRealizado(paciente, consulta, hoy, "Consulta", debe = 50025, haber = 0)
        assertTrue(nuevo.id.startsWith("odp-t"))
        assertEquals(listOf(175100L, 175100L + 50025L), repo.trabajosRealizados(paciente).map { it.saldo }, "debe − haber: el haber negativo de la web suma")
        assertEquals(mapOf("fecha" to "2026-11-22", "trabajo_realizado" to "Consulta", "debe" to "500.25", "haber" to "0.00"), envios().single().datos)

        // Edición de la fila de la web: el haber (-250.50) no se tocó; el debe sí. La consulta pasa a la de la edición.
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTrabajoRealizado("odw-t26", LocalDate.parse("2025-10-14"), "Texto nuevo", debe = 160000, haber = -25050, consultaId = "odw-c43"))
        val e = envios().last()
        assertEquals(AccionOdontologia.TRABAJO_EDITAR, e.accion)
        assertEquals(
            mapOf(
                "fecha" to "2025-10-14", "trabajo_realizado" to "Texto nuevo", "debe" to "1600.00", "haber" to "-250.50",
                "debe_sin_tocar" to "0", "haber_sin_tocar" to "1",
            ),
            e.datos,
        )
        assertEquals("odw-c43", e.consultaId)
        assertEquals(160000L, repo.trabajosRealizados(paciente).first().trabajo.debe)
        repo.eliminarTrabajoRealizado("odw-t26")
        assertEquals(AccionOdontologia.TRABAJO_BAJA, envios().last().accion)
        nadaDirtyNuevo()
    }

    // ---------- Radiografías (RF-26, RF-27) ----------

    @Test
    fun la_radiografia_acepta_zip_queda_odp_y_su_envio_lleva_el_archivo_del_dispositivo() = conEscritura {
        val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3)
        val r = repo.agregarRadiografia(paciente, consulta, "Estudio", "", "estudio.zip", zip, hoy).getOrThrow()
        assertTrue(r.id.startsWith("odp-r"))
        assertEquals(false, repo.radiografias(paciente).first { it.id == r.id }.esImagen)
        val e = envios().single()
        assertEquals(AccionOdontologia.RADIOGRAFIA_ALTA, e.accion)
        assertEquals(r.archivo.id, e.datos["archivo_id"])
        assertEquals("estudio.zip", e.datos["nombre"])
        val invalida = repo.agregarRadiografia(paciente, consulta, "", "", "informe.txt", zip, hoy)
        assertEquals("El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: txt", invalida.exceptionOrNull()?.message)
        repo.eliminarRadiografia("odw-r9001")
        assertEquals(AccionOdontologia.RADIOGRAFIA_BAJA, envios().last().accion)
        assertTrue(repo.radiografias(paciente).none { it.id == "odw-r9001" })
        nadaDirtyNuevo()
    }

    // ---------- Nueva consulta (RF-10) ----------

    @Test
    fun nueva_consulta_queda_odp_y_lo_que_se_carga_desde_ella_espera_su_alta() = conEscritura {
        marcarFichaCompletada()
        val c = repo.nuevaConsulta(paciente, medico, hoy)
        assertTrue(c.id.startsWith("odp-c"))
        assertEquals(EstadoConsulta.CERRADA, c.estado, "no queda ninguna en curso (RF-11)")
        assertEquals(c, db.historiaClinicaQueries.consultaPorId(c.id).lista { it.toModel() }.single().copy(updatedAt = null))
        repo.guardarAlerta(paciente, c.id, AlertaMedica(true, "x"))
        assertEquals(listOf(AccionOdontologia.CONSULTA_ALTA to null, AccionOdontologia.ALERTA to c.id), envios().map { it.accion to it.consultaId })
        nadaDirtyNuevo()
    }

    @Test
    fun sin_ninguna_seccion_que_escriba_nueva_consulta_no_se_crea() = conEscritura(secciones = emptyList()) {
        assertFailsWith<IllegalStateException> { repo.nuevaConsulta(paciente, medico, hoy) }
        assertTrue(envios().isEmpty())
    }

    // ---------- Lo de la 101 (RF-50) ----------

    @Test
    fun lo_de_la_101_sigue_oculto_y_sin_tocar() = conEscritura {
        val antes = db.historiaClinicaQueries.registrosDePacienteTodos(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it }.filter { !it.id.startsWith("odw-") && !it.id.startsWith("odp-") }
        repo.agregarTrabajoPlan(paciente, consulta, hoy, "Corona")
        repo.guardarAlerta(paciente, consulta, AlertaMedica(true, "x"))
        assertTrue(repo.plan(paciente).none { it.texto == "Plan del dispositivo" })
        assertEquals(antes, db.historiaClinicaQueries.registrosDePacienteTodos(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it }.filter { !it.id.startsWith("odw-") && !it.id.startsWith("odp-") })
        assertTrue(envios().none { !it.datoId.startsWith("odw-") && !it.datoId.startsWith("odp-") }, "nada de la 101 entra en la cola")
        assertEquals(AlertaMedica(true, "del dispositivo"), repo101.alerta(paciente), "sin URL se ve como siempre")
        assertNull(repo.observarPlan(paciente).first().firstOrNull { it.texto == "Plan del dispositivo" })
    }

    // ---------- Spec 104 (T23c, RF-70, RF-76, RF-79): «Nueva consulta» de un paciente sin ficha ----------

    private val sinFicha = "p-30999888"

    private suspend fun Contexto.conPacienteSinFicha() {
        db.pacientesQueries.upsertPaciente(Paciente(id = sinFicha, dni = "30999888", nombre = "Juan", apellido = "Nuevo").toRow(0, dirty = false))
    }

    @Test
    fun nueva_consulta_de_un_paciente_sin_ficha_pone_la_ficha_primera_y_una_sola_vez() = conEscritura {
        conPacienteSinFicha()
        val c = repo.nuevaConsulta(sinFicha, medico, hoy, crearFicha = true)
        val otra = repo.nuevaConsulta(sinFicha, medico, hoy, crearFicha = true)
        val e = cola.envios(sinFicha)
        assertEquals(listOf(AccionOdontologia.FICHA, AccionOdontologia.CONSULTA_ALTA, AccionOdontologia.CONSULTA_ALTA), e.map { it.accion })
        assertEquals(sinFicha, e[0].datoId)
        assertEquals(listOf(e[0].clave, e[0].clave), e.drop(1).map { it.datos[DATO_FICHA] }, "las dos consultas esperan la misma ficha")
        assertEquals(listOf(c.id, otra.id), e.drop(1).map { it.datoId })
        nadaDirtyNuevo()
    }

    @Test
    fun mientras_se_crea_la_ficha_lo_cargado_se_ve_y_espera_y_al_descartarla_deja_de_verse() = conEscritura {
        conPacienteSinFicha()
        val c = repo.nuevaConsulta(sinFicha, medico, hoy, crearFicha = true)
        repo.guardarAlerta(sinFicha, c.id, AlertaMedica(true, "Penicilina"))
        repo.agregarTrabajoPlan(sinFicha, c.id, hoy, "Limpieza")
        assertEquals(AlertaMedica(true, "Penicilina"), repo.alerta(sinFicha))
        assertEquals(listOf("Limpieza"), repo.plan(sinFicha).map { it.texto })
        val alerta = cola.envios(sinFicha).single { it.accion == AccionOdontologia.ALERTA }
        assertEquals(IdsFichaPendiente.alerta(sinFicha) to c.id, alerta.datoId to alerta.consultaId)
        assertEquals("", db.historiaClinicaQueries.registroPorId(IdsFichaPendiente.alerta(sinFicha)).lista { it.toModel() }.single().campos[OdontologiaBackend.CAMPO_FICHA])
        val fichaEnvio = cola.envios(sinFicha).single { it.accion == AccionOdontologia.FICHA }
        cola.actualizar(sinFicha, fichaEnvio.clave) { it.copy(estado = EstadoEnvioOdontologia.Descartado) }
        assertEquals(AlertaMedica(), repo.alerta(sinFicha))
        assertTrue(repo.plan(sinFicha).isEmpty())
        nadaDirtyNuevo()
    }

    // ---------- Spec 104 (T23d, RF-75b): completar la ficha del paciente vinculado ----------

    private suspend fun Contexto.marcarFichaCompletada() =
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, OdontologiaRepository.ESPECIALIDAD, EXTRA_FICHA_COMPLETADA, "1").toRow(0, dirty = false))

    @Test
    fun la_primera_nueva_consulta_de_un_paciente_vinculado_completa_su_ficha_antes_y_una_sola_vez() = conEscritura {
        val c1 = repo.nuevaConsulta(paciente, medico, hoy)
        repo.nuevaConsulta(paciente, medico, hoy)
        val e = envios()
        assertEquals(listOf(AccionOdontologia.COMPLETAR_FICHA, AccionOdontologia.CONSULTA_ALTA, AccionOdontologia.CONSULTA_ALTA), e.map { it.accion })
        assertEquals(paciente, e[0].datoId)
        assertTrue(e[1].datos[DATO_FICHA] == null, "la consulta no espera al completado")
        assertEquals(c1.id, e[1].datoId)
        nadaDirtyNuevo()
    }

    @Test
    fun con_la_marca_no_se_vuelve_a_completar_y_sin_ficha_se_crea_en_lugar_de_completar() = conEscritura {
        marcarFichaCompletada()
        repo.nuevaConsulta(paciente, medico, hoy)
        assertEquals(listOf(AccionOdontologia.CONSULTA_ALTA), envios().map { it.accion })
        conPacienteSinFicha()
        repo.nuevaConsulta(sinFicha, medico, hoy, crearFicha = true)
        assertEquals(listOf(AccionOdontologia.FICHA, AccionOdontologia.CONSULTA_ALTA), cola.envios(sinFicha).map { it.accion })
    }

    // ---------- Spec 103 (T8, RF-36): «De tus trabajos» ----------

    @Test
    fun de_tus_trabajos_suma_las_filas_del_medico_y_avisa_lo_que_no_salio() = conEscritura {
        val t = db.historiaClinicaQueries.registroPorId("odw-t26").lista { it.toModel() }.single()
        // Sin marca (web vieja): no se muestra.
        assertNull(repo.observarDeTusTrabajos(paciente, medico).first())
        db.historiaClinicaQueries.upsertRegistro(t.copy(campos = t.campos + mapOf(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medico)).toRow(1, dirty = false))
        assertEquals(DeTusTrabajos(150050 - (-25050), conCambiosSinEnviar = false), repo.observarDeTusTrabajos(paciente, medico).first())
        assertNull(repo.observarDeTusTrabajos(paciente, "tobb-m99").first(), "de otro médico no se sabe: no se muestra")
        // Un pago cargado desde la app en una consulta del médico cuenta enseguida, con «Hay cambios sin enviar».
        repo.agregarTrabajoRealizado(paciente, "odw-c42", hoy, "Pago", debe = 0, haber = 50000)
        assertEquals(DeTusTrabajos(175100 - 50000, conCambiosSinEnviar = true), repo.observarDeTusTrabajos(paciente, medico).first())
    }

    @Test
    fun la_baja_pendiente_de_una_fila_del_medico_tambien_es_un_cambio_sin_enviar() = conEscritura {
        val t = db.historiaClinicaQueries.registroPorId("odw-t26").lista { it.toModel() }.single()
        db.historiaClinicaQueries.upsertRegistro(t.copy(campos = t.campos + mapOf(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medico)).toRow(1, dirty = false))
        repo.agregarTrabajoRealizado(paciente, "odw-c42", hoy, "Pago", debe = 0, haber = 50000)
        cola.envios(paciente).forEach { cola.quitar(paciente, it.clave) }
        assertEquals(false, repo.observarDeTusTrabajos(paciente, medico).first()?.conCambiosSinEnviar)
        repo.eliminarTrabajoRealizado("odw-t26")
        assertEquals(DeTusTrabajos(-50000, conCambiosSinEnviar = true), repo.observarDeTusTrabajos(paciente, medico).first())
    }

    // ---------- Spec 008 (T10, RF-29): el envío lleva el médico de la sesión ----------

    @Test
    fun cada_envio_se_encola_con_el_medico_de_la_sesion() = conEscritura {
        repo.guardarAlerta(paciente, consulta, AlertaMedica(alerta = true, descripcion = "Penicilina"))
        assertEquals(medico, envios().single().medicoId)
    }

    // ---------- Spec 105 (T7, RF-7, RF-23): escribir desde una consulta de ortodoncia ----------

    private val ortodoncia = "odw-c50"

    @Test
    fun desde_una_consulta_de_ortodoncia_las_cinco_secciones_se_encolan_con_esa_consulta_de_referencia() = conEscritura {
        val extras = db.pacientesQueries.extrasDePaciente(paciente, OdontologiaRepository.ESPECIALIDAD).lista { it.toModel() }
        assertEquals(setOf(ortodoncia), consultasDeOrtodoncia(extras), "la consulta tipo 1 llegó con su marca (T4)")
        repo.guardarAlerta(paciente, ortodoncia, AlertaMedica(alerta = true, descripcion = "Penicilina"))
        repo.guardarOdontograma(paciente, ortodoncia, OdontogramaPaciente(tiempoEstimado = "18 meses").cambiarPieza(16) { it.tocarCara(Cara.CENTRO) })
        val plan = repo.agregarTrabajoPlan(paciente, ortodoncia, hoy, "Brackets")
        val trabajo = repo.agregarTrabajoRealizado(paciente, ortodoncia, hoy, "Cuota", debe = 0, haber = 30000)
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarTrabajoRealizado("odw-t26", LocalDate.parse("2025-10-14"), "Editado", debe = 150050, haber = -25050, consultaId = ortodoncia))
        val placa = repo.agregarRadiografia(paciente, ortodoncia, "Telerradiografía", "", "tele.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3), hoy).getOrThrow()

        assertEquals(
            listOf(
                AccionOdontologia.ALERTA, AccionOdontologia.ODONTOGRAMA, AccionOdontologia.PLAN_ALTA,
                AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.RADIOGRAFIA_ALTA,
            ),
            envios().map { it.accion },
        )
        assertTrue(envios().all { it.consultaId == ortodoncia }, "cada envío va con la consulta de ortodoncia: ${envios().map { it.consultaId }}")
        // La referencia en el dispositivo, como en la 104: la alerta y la edición del trabajo pasan a esta consulta; lo nuevo cuelga de ella.
        suspend fun referencia(id: Id) = db.historiaClinicaQueries.registroPorId(id).lista { it.toModel() }.single().consultaId
        assertEquals(ortodoncia, referencia("odw-alerta-7"))
        assertEquals(ortodoncia, referencia("odw-t26"))
        assertEquals(listOf(ortodoncia, ortodoncia, ortodoncia), listOf(plan.id, trabajo.id, placa.id).map { referencia(it) })
        assertEquals("consulta", db.historiaClinicaQueries.consultaPorId(ortodoncia).lista { it.toModel() }.single().tipo, "D1: con el tipo de siempre")
        // Los saldos se recalculan igual (el haber de la cuota resta).
        assertEquals(listOf(175100L, 145100L), repo.trabajosRealizados(paciente).map { it.saldo })
        nadaDirtyNuevo()
    }

    @Test
    fun de_tus_trabajos_cuenta_lo_cargado_en_una_consulta_de_ortodoncia_del_medico() = conEscritura {
        val t = db.historiaClinicaQueries.registroPorId("odw-t26").lista { it.toModel() }.single()
        db.historiaClinicaQueries.upsertRegistro(t.copy(campos = t.campos + mapOf(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medico)).toRow(1, dirty = false))
        repo.agregarTrabajoRealizado(paciente, ortodoncia, hoy, "Cuota", debe = 0, haber = 30000)
        assertEquals(DeTusTrabajos(175100 - 30000, conCambiosSinEnviar = true), repo.observarDeTusTrabajos(paciente, medico).first())
    }

    // ---------- Spec 108 (A4): Historia médica, exámenes y plan de pagos ----------

    private fun casillasJson(nombres: List<String>, marcadas: Set<String> = emptySet()) = nombres.joinToString(",") { "\"$it\": ${it in marcadas}" }

    private fun bloqueOrtodoncia(
        medicacion: String = "Ibuprofeno",
        clinicoMarcadas: Set<String> = emptySet(),
        cuotas: List<CuotaWebDto> = listOf(
            CuotaWebDto(id = 7, cuota = "Cuota inicial 1", valor = "15000.50", descripcion = "Seña", fecha = "2026-03-01", pagado = true, consultaId = 42),
            CuotaWebDto(id = 8, cuota = "Cuota mensual 1", valor = "-250.50", fecha = "2026-04-01"),
        ),
        historiaSinCargar: Boolean = false,
    ) = OrtodonciaWebDto(
        historiaMedica = Json.parseToJsonElement(
            if (historiaSinCargar) """{"sin_cargar": true}"""
            else """{"sin_cargar": false, "id": 12, ${casillasJson(CASILLAS_HISTORIA_MEDICA, setOf("check1"))}, "tratamiento_medico": "si",
               "comentario_historia_medica": "$medicacion", "consulta_id": 42}""",
        ).jsonObject,
        examenClinico = Json.parseToJsonElement("""{"sin_cargar": false, "id": 3, ${casillasJson(CASILLAS_EXAMEN_CLINICO, clinicoMarcadas)}, "consulta_id": 42}""").jsonObject,
        examenIntrabucal = Json.parseToJsonElement("""{"sin_cargar": true}""").jsonObject,
        planPagos = cuotas,
    )

    private fun conOrtodoncia(bloque: suspend Contexto.() -> Unit) = conEscritura(SECCIONES_QUE_ESCRIBEN, bloqueOrtodoncia(), bloque)

    private suspend fun Contexto.fila(id: Id): RegistroClinico? = db.historiaClinicaQueries.registroPorId(id).lista { it.toModel() }.firstOrNull()

    private suspend fun Contexto.releer() = backend.traerConsultas(paciente, medico, forzar = true)

    private val historiaWeb = "odw-historia_medica-7"

    @Test
    fun la_historia_medica_con_si_o_no_cambia_en_el_dispositivo_y_sale_entera_con_la_consulta_desde_la_que_se_guardo() = conOrtodoncia {
        val form = FormularioDeUnaFila(setOf("check2", "check8"), RespuestaTratamiento.NO, "Enalapril")
        assertEquals(historiaParaEnviar(form), repo.guardarHistoriaMedica(paciente, ortodoncia, form))
        val h = fila(historiaWeb)!!
        assertEquals(ortodoncia, h.consultaId, "RF-10: la referencia pasa a la consulta desde la que se guardó")
        assertEquals(listOf("0", "1", "0", "0", "0", "0", "0", "1"), CASILLAS_HISTORIA_MEDICA.map { h.campos[it] })
        assertEquals("no" to "Enalapril", h.campos[CAMPO_TRATAMIENTO_MEDICO] to h.campos[CAMPO_MEDICACION])
        assertEquals("7", h.campos[OdontologiaBackend.CAMPO_FICHA])
        val e = envios().single()
        assertEquals(Triple(AccionOdontologia.HISTORIA_MEDICA, historiaWeb, ortodoncia), Triple(e.accion, e.datoId, e.consultaId))
        assertEquals((historiaParaEnviar(form) as HistoriaParaEnviar.Envio).datos, e.datos, "entera (RF-13)")
        assertEquals(listOf(paciente), avisos)

        // RF-15: otro cambio antes de salir se junta; guardar lo mismo no manda nada.
        val otro = form.copy(tratamiento = RespuestaTratamiento.SI)
        repo.guardarHistoriaMedica(paciente, consulta, otro)
        repo.guardarHistoriaMedica(paciente, consulta, otro)
        assertEquals("si", envios().single().datos[CAMPO_TRATAMIENTO_MEDICO])
        assertEquals(consulta, envios().single().consultaId)
        assertNull(repo.borradorHistoriaMedica(paciente))
        nadaDirtyNuevo()
    }

    @Test
    fun abrir_la_historia_medica_y_guardarla_sin_cambios_no_manda_nada() = conOrtodoncia {
        val web = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, fila(historiaWeb)!!.campos)
        repo.guardarHistoriaMedica(paciente, ortodoncia, web)
        repo.guardarExamen(paciente, ortodoncia, SeccionDeUnaFila.EXAMEN_CLINICO, FormularioDeUnaFila())
        assertTrue(envios().isEmpty())
        assertEquals("odw-c42", fila(historiaWeb)!!.consultaId, "sin cambios tampoco se toca la referencia")
    }

    @Test
    fun sin_si_ni_no_queda_un_borrador_que_no_se_envia_no_tapa_la_lectura_y_se_descarta() = conOrtodoncia {
        val borrador = FormularioDeUnaFila(setOf("check3"), RespuestaTratamiento.NINGUNA, "Aspirina")
        assertEquals(HistoriaParaEnviar.Borrador(TextosEscrituraOrtodoncia.FALTA_SI_NO), repo.guardarHistoriaMedica(paciente, ortodoncia, borrador))
        assertTrue(envios().isEmpty(), "RF-11b: no es un envío ni suma al contador")
        assertEquals(borrador, repo.borradorHistoriaMedica(paciente))
        assertEquals(borrador, repo.observarOrtodoncia(paciente).first().borradorHistoria)
        assertEquals("Ibuprofeno", fila(historiaWeb)!!.campos[CAMPO_MEDICACION], "lo de la web queda como estaba")

        // La lectura se sigue guardando por debajo.
        web.ortodoncia = bloqueOrtodoncia(medicacion = "Paracetamol")
        releer()
        assertEquals("Paracetamol", fila(historiaWeb)!!.campos[CAMPO_MEDICACION])
        assertEquals(borrador, repo.borradorHistoriaMedica(paciente), "y el borrador sigue")

        repo.descartarBorradorHistoriaMedica(paciente)
        assertNull(repo.borradorHistoriaMedica(paciente))
        assertNull(repo.observarOrtodoncia(paciente).first().borradorHistoria)

        // Al elegir SI o NO el borrador pasa a ser un envío normal.
        repo.guardarHistoriaMedica(paciente, ortodoncia, borrador)
        repo.guardarHistoriaMedica(paciente, ortodoncia, borrador.copy(tratamiento = RespuestaTratamiento.SI))
        assertNull(repo.borradorHistoriaMedica(paciente))
        assertEquals(listOf(AccionOdontologia.HISTORIA_MEDICA), envios().map { it.accion })
        nadaDirtyNuevo()
    }

    @Test
    fun los_examenes_salen_enteros_y_uno_sin_cargar_se_crea_con_todo_en_no() = conOrtodoncia {
        val intrabucal = "odw-examen_intrabucal-7"
        assertNull(fila(intrabucal), "la web lo manda sin cargar")
        repo.guardarExamen(paciente, ortodoncia, SeccionDeUnaFila.EXAMEN_INTRABUCAL, formularioVacio(SeccionDeUnaFila.EXAMEN_INTRABUCAL))
        val creado = fila(intrabucal)!!
        assertEquals(TIPO_EXAMEN_INTRABUCAL to ortodoncia, creado.tipo to creado.consultaId)
        assertTrue(CASILLAS_EXAMEN_INTRABUCAL.all { creado.campos[it] == "0" }, "RF-17: lo no marcado queda en «no»")
        repo.guardarExamen(paciente, ortodoncia, SeccionDeUnaFila.EXAMEN_CLINICO, FormularioDeUnaFila(setOf("perfil_recto", "perfil_concavo")))
        assertEquals("1", fila("odw-examen_clinico-7")!!.campos["perfil_recto"])
        val (i, c) = envios()
        assertEquals(AccionOdontologia.EXAMEN_INTRABUCAL to intrabucal, i.accion to i.datoId)
        assertEquals(CASILLAS_EXAMEN_INTRABUCAL.associateWith { "0" }, i.datos)
        assertEquals(AccionOdontologia.EXAMEN_CLINICO, c.accion)
        assertEquals(CASILLAS_EXAMEN_CLINICO.associateWith { if (it == "perfil_recto" || it == "perfil_concavo") "1" else "0" }, c.datos, "casillas independientes")
        assertFailsWith<IllegalArgumentException> { repo.guardarExamen(paciente, ortodoncia, SeccionDeUnaFila.HISTORIA_MEDICA, FormularioDeUnaFila()) }
        nadaDirtyNuevo()
    }

    @Test
    fun mientras_la_seccion_tiene_su_envio_la_lectura_no_la_pisa() = conOrtodoncia {
        repo.guardarExamen(paciente, ortodoncia, SeccionDeUnaFila.EXAMEN_CLINICO, FormularioDeUnaFila(setOf("nariz_grande")))
        web.ortodoncia = bloqueOrtodoncia(clinicoMarcadas = setOf("nariz_pequena"))
        releer()
        assertEquals("1" to "0", fila("odw-examen_clinico-7")!!.campos.let { it["nariz_grande"] to it["nariz_pequena"] }, "RF-30: la del dispositivo")
        cola.envios(paciente).forEach { e -> cola.actualizar(paciente, e.clave) { it.copy(estado = EstadoEnvioOdontologia.Descartado) } }
        releer()
        assertEquals("0" to "1", fila("odw-examen_clinico-7")!!.campos.let { it["nariz_grande"] to it["nariz_pequena"] }, "descartado: lo de la web")
    }

    // ---------- A10, vuelta 1 (RF-15, RF-17b): volver a lo de antes antes de que salga el envío ----------

    private val intrabucalWeb = "odw-examen_intrabucal-7"
    private val clinicoWeb = "odw-examen_clinico-7"

    private suspend fun Contexto.ponerEstado(estado: EstadoEnvioOdontologia, intentos: Int = 0) =
        envios().forEach { e -> cola.actualizar(paciente, e.clave) { it.copy(estado = estado, intentos = intentos) } }

    @Test
    fun rf17b_desmarcar_una_sin_cargar_antes_del_envio_no_crea_nada_ni_deja_envio_ni_fila_local() = conOrtodoncia {
        val s = SeccionDeUnaFila.EXAMEN_INTRABUCAL
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("encias_normal")))
        assertEquals(1, envios().size)
        assertEquals("1", fila(intrabucalWeb)!!.campos["encias_normal"], "pasados los 600 ms ya está en el dispositivo")

        repo.guardarExamen(paciente, ortodoncia, s, formularioVacio(s))
        assertTrue(envios().isEmpty(), "el envío sale de la cola")
        assertNull(fila(intrabucalWeb), "sin la fila provisoria")
        assertNull(repo.observarOrtodoncia(paciente).first().examenIntrabucal)
        nadaDirtyNuevo()
    }

    @Test
    fun rf15_desmarcar_una_con_fila_antes_del_envio_no_manda_nada_y_la_referencia_no_cambia() = conOrtodoncia {
        val s = SeccionDeUnaFila.EXAMEN_CLINICO
        val antes = fila(clinicoWeb)!!
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("nariz_grande")))
        assertEquals(ortodoncia, fila(clinicoWeb)!!.consultaId)

        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila())
        assertTrue(envios().isEmpty())
        assertEquals(antes, fila(clinicoWeb), "la fila de la web tal cual, con su consulta de referencia")
        assertEquals(consulta, fila(clinicoWeb)!!.consultaId)
        nadaDirtyNuevo()
    }

    @Test
    fun rf15_tambien_se_deshace_un_envio_en_espera() = conOrtodoncia {
        val s = SeccionDeUnaFila.EXAMEN_CLINICO
        val antes = fila(clinicoWeb)!!
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("nariz_grande")))
        ponerEstado(EstadoEnvioOdontologia.EnEspera("sin conexión", porPermiso = false), intentos = 1)
        // Un segundo cambio no se junta con el que ya intentó salir: queda otro envío detrás.
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("nariz_grande", "perfil_recto")))
        assertEquals(2, envios().size)

        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("nariz_grande")))
        assertEquals(1, envios().size, "vuelve al estado del primero: sale solo el segundo")
        assertEquals("1" to "0", fila(clinicoWeb)!!.campos.let { it["nariz_grande"] to it["perfil_recto"] })

        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila())
        assertTrue(envios().isEmpty())
        assertEquals(antes, fila(clinicoWeb))
    }

    @Test
    fun rf15_si_el_envio_ya_salio_volver_a_lo_de_antes_si_se_manda() = conOrtodoncia {
        val s = SeccionDeUnaFila.EXAMEN_CLINICO
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila(setOf("nariz_grande")))
        ponerEstado(EstadoEnvioOdontologia.Enviando)
        repo.guardarExamen(paciente, ortodoncia, s, FormularioDeUnaFila())
        assertEquals(listOf(EstadoEnvioOdontologia.Enviando, EstadoEnvioOdontologia.Pendiente), envios().map { it.estado })
        assertEquals("0", envios().last().datos["nariz_grande"])
        assertEquals("0", fila(clinicoWeb)!!.campos["nariz_grande"])
        assertEquals(ortodoncia, fila(clinicoWeb)!!.consultaId, "como antes de la A10")
    }

    @Test
    fun rf11b_la_historia_sin_cargar_marcada_y_desmarcada_no_deja_borrador() = conEscritura(SECCIONES_QUE_ESCRIBEN, bloqueOrtodoncia(historiaSinCargar = true)) {
        assertNull(fila(historiaWeb))
        repo.guardarHistoriaMedica(paciente, ortodoncia, FormularioDeUnaFila(setOf("check3")))
        assertEquals(FormularioDeUnaFila(setOf("check3")), repo.borradorHistoriaMedica(paciente))

        repo.guardarHistoriaMedica(paciente, ortodoncia, FormularioDeUnaFila())
        assertNull(repo.borradorHistoriaMedica(paciente), "sin borrador vacío con «Falta elegir SI o NO»")
        assertTrue(envios().isEmpty())
        assertNull(fila(historiaWeb))
        nadaDirtyNuevo()
    }

    @Test
    fun rf17b_la_historia_sin_cargar_con_si_y_vuelta_atras_no_crea_nada() = conEscritura(SECCIONES_QUE_ESCRIBEN, bloqueOrtodoncia(historiaSinCargar = true)) {
        repo.guardarHistoriaMedica(paciente, ortodoncia, FormularioDeUnaFila(setOf("check3"), RespuestaTratamiento.SI))
        assertEquals(1, envios().size)
        assertTrue(fila(historiaWeb) != null)

        repo.guardarHistoriaMedica(paciente, ortodoncia, FormularioDeUnaFila())
        assertTrue(envios().isEmpty())
        assertNull(fila(historiaWeb))
        assertNull(repo.borradorHistoriaMedica(paciente))
        nadaDirtyNuevo()
    }

    @Test
    fun rf15_la_historia_con_fila_vuelta_atras_no_manda_nada() = conOrtodoncia {
        val antes = fila(historiaWeb)!!
        val web = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, antes.campos)
        repo.guardarHistoriaMedica(paciente, ortodoncia, web.copy(medicacion = "Otra"))
        assertEquals(1, envios().size)
        repo.guardarHistoriaMedica(paciente, ortodoncia, web)
        assertTrue(envios().isEmpty())
        assertEquals(antes, fila(historiaWeb))
    }

    @Test
    fun guardar_despues_de_releer_no_manda_un_texto_que_la_web_vacio() = conOrtodoncia {
        // RF-16b: la relectura vacía la medicación y la descripción; lo que la app manda después no las reescribe.
        web.ortodoncia = bloqueOrtodoncia(
            medicacion = "",
            cuotas = listOf(
                CuotaWebDto(id = 7, cuota = "Cuota inicial 1", valor = "15000.50", descripcion = "", fecha = "2026-03-01", pagado = true, consultaId = 42),
                CuotaWebDto(id = 8, cuota = "Cuota mensual 1", valor = "-250.50", fecha = "2026-04-01"),
            ),
        )
        releer()
        val leida = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, fila(historiaWeb)!!.campos)
        assertEquals("", leida.medicacion)
        repo.guardarHistoriaMedica(paciente, ortodoncia, leida.copy(marcadas = leida.marcadas + "check5"))
        assertEquals("", envios().single().datos[CAMPO_MEDICACION], "no vuelve la medicación vieja")
        assertEquals("", formularioDeCuota(datosDeCuota(fila("odw-q7")!!)!!).descripcion)
        nadaDirtyNuevo()
    }

    @Test
    fun sin_la_escritura_de_ortodoncia_las_secciones_no_se_cargan() = conEscritura(ortodoncia = bloqueOrtodoncia()) {
        assertFailsWith<IllegalStateException> { repo.guardarHistoriaMedica(paciente, ortodoncia, FormularioDeUnaFila(tratamiento = RespuestaTratamiento.SI)) }
        assertFailsWith<IllegalStateException> { repo.agregarCuota(paciente, ortodoncia, cuotaAdicional(hoy).copy(valor = "10")) }
        assertTrue(envios().isEmpty())
    }

    // ---------- Plan de pagos ----------

    private suspend fun Contexto.cuotas() = cuotasOrdenadas(repo.observarOrtodoncia(paciente).first().cuotas)

    @Test
    fun una_cuota_agregada_queda_odp_se_ordena_como_las_demas_y_sale_con_sus_campos() = conOrtodoncia {
        val c = CuotaEnPantalla("Cuota adicional", "1500,5", "Ortodoncia", "", LocalDate.parse("2026-03-01"), false)
        val id = repo.agregarCuota(paciente, ortodoncia, c)
        assertTrue(id.startsWith("odp-q"), id)
        assertEquals(listOf("odw-q7", id, "odw-q8"), cuotas().map { it.id }, "RF-29: misma fecha, después de la de la web")
        val nueva = fila(id)!!
        assertEquals(Triple("150050", "0", ortodoncia), Triple(nueva.campos[CAMPO_VALOR_CENTAVOS], nueva.campos[CAMPO_PAGADO], nueva.consultaId))
        assertEquals(DatosDeCuota("Cuota adicional", 150050, "Ortodoncia", "", LocalDate.parse("2026-03-01"), false), datosDeCuota(nueva))
        val e = envios().single()
        assertEquals(Triple(AccionOdontologia.CUOTA_ALTA, id, ortodoncia), Triple(e.accion, e.datoId, e.consultaId))
        assertEquals(camposDeCuotaNueva(c), e.datos)
        // Inválida: no escribe nada.
        assertFailsWith<IllegalArgumentException> { repo.agregarCuota(paciente, ortodoncia, c.copy(valor = "10,555")) }
        assertEquals(3, cuotas().size)
        assertEquals(1, envios().size)
        nadaDirtyNuevo()
    }

    @Test
    fun generar_cuotas_es_un_solo_envio_y_no_toca_las_que_ya_hay() = conOrtodoncia {
        val antes = listOf(fila("odw-q7"), fila("odw-q8"))
        val ids = repo.generarCuotas(paciente, ortodoncia, "1", "20000", "2", "5000,5", hoy)
        assertEquals(3, ids.size)
        assertTrue(ids.all { it.startsWith("odp-q") })
        assertEquals(antes, listOf(fila("odw-q7"), fila("odw-q8")), "RF-23")
        assertEquals(listOf("odw-q7", "odw-q8") + ids, cuotas().map { it.id })
        assertEquals(listOf("Cuota inicial 1", "Cuota mensual 1", "Cuota mensual 2"), ids.map { fila(it)!!.campos[CAMPO_CUOTA] })
        val e = envios().single()
        assertEquals(AccionOdontologia.CUOTAS_GENERAR, e.accion)
        assertTrue(e.datoId.startsWith("odp-g"))
        assertEquals(ids, cuotasDelEnvio(e).map { it.id })
        assertEquals(cuotasGeneradas("1", "20000", "2", "5000,5", hoy).map(::camposDeCuotaNueva), cuotasDelEnvio(e).map { it.campos })
        assertFailsWith<IllegalArgumentException> { repo.generarCuotas(paciente, ortodoncia, "0", "", "121", "10", hoy) }
        assertEquals(5, cuotas().size)
        nadaDirtyNuevo()
    }

    @Test
    fun editar_una_cuota_manda_solo_lo_cambiado_y_su_referencia_pasa_a_esa_consulta() = conOrtodoncia {
        val saldos = repo.trabajosRealizados(paciente)
        val q8 = datosDeCuota(fila("odw-q8")!!)!!
        // RF-21b: el valor negativo de la web, sin tocar, no se valida ni viaja.
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarCuota("odw-q8", formularioDeCuota(q8).copy(descripcion = "Ajuste"), ortodoncia))
        val e = envios().single()
        assertEquals(Triple(AccionOdontologia.CUOTA_EDITAR, "odw-q8", ortodoncia), Triple(e.accion, e.datoId, e.consultaId))
        assertEquals(mapOf("descripcion" to "Ajuste"), e.datos)
        val f = fila("odw-q8")!!
        assertEquals(Triple("Ajuste", "-25050", ortodoncia), Triple(f.campos[CAMPO_DESCRIPCION_CUOTA], f.campos[CAMPO_VALOR_CENTAVOS], f.consultaId))
        assertEquals(ResultadoEdicion.SIN_CAMBIOS, repo.editarCuota("odw-q8", formularioDeCuota(datosDeCuota(f)!!), ortodoncia))

        // RF-24, RF-25: la pagada se edita igual; «Pagado» es un cambio de la cuota.
        val q7 = datosDeCuota(fila("odw-q7")!!)!!
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarCuota("odw-q7", formularioDeCuota(q7).copy(valor = "16000", fecha = LocalDate.parse("2026-03-05")), consulta))
        assertEquals(mapOf("valor" to "16000.00", "fecha" to "2026-03-05"), envios().last().datos)
        assertEquals("1600000" to LocalDate.parse("2026-03-05"), fila("odw-q7")!!.let { it.campos[CAMPO_VALOR_CENTAVOS] to it.fecha })
        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.marcarCuotaPagada("odw-q7", false, ortodoncia))
        assertEquals(mapOf("pagado" to "0"), envios().last().datos)
        assertEquals(ResultadoEdicion.SIN_CAMBIOS, repo.marcarCuotaPagada("odw-q7", false, ortodoncia))
        assertFailsWith<IllegalArgumentException> { repo.editarCuota("odw-q7", formularioDeCuota(q7).copy(valor = "-1"), ortodoncia) }
        assertEquals(ResultadoEdicion.YA_NO_EXISTE, repo.editarCuota("odw-q999", formularioDeCuota(q7), ortodoncia))

        assertEquals(saldos, repo.trabajosRealizados(paciente), "RF-29b: el plan de pagos no cambia saldos")
        nadaDirtyNuevo()
    }

    @Test
    fun una_cuota_del_dispositivo_ya_confirmada_se_edita_y_se_borra_por_su_id_de_la_web() = conOrtodoncia {
        val id = repo.agregarCuota(paciente, ortodoncia, cuotaAdicional(hoy).copy(valor = "100"))
        // Lo que deja el motor al confirmar el alta (C3): la fila de la web, la marca de reemplazo y la cola sin el alta.
        val confirmada = fila(id)!!.copy(id = "odw-q99", remotoId = "99", campos = fila(id)!!.campos + (CAMPO_ALTA_CUOTA to "99"))
        db.historiaClinicaQueries.upsertRegistro(confirmada.toRow(1, dirty = false))
        db.historiaClinicaQueries.upsertRegistro(fila(id)!!.toRow(1, deleted = true, dirty = false))
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, OdontologiaRepository.ESPECIALIDAD, PREFIJO_REEMPLAZO + id, "odw-q99").toRow(1, dirty = false))
        envios().forEach { cola.quitar(paciente, it.clave) }

        assertEquals(ResultadoEdicion.ACTUALIZADO, repo.marcarCuotaPagada(id, true, ortodoncia))
        assertTrue(repo.eliminarCuota(id))
        assertEquals(listOf(AccionOdontologia.CUOTA_EDITAR to "odw-q99", AccionOdontologia.CUOTA_BAJA to "odw-q99"), envios().map { it.accion to it.datoId })
        assertTrue(cuotas().none { it.id == "odw-q99" })
    }

    @Test
    fun borrar_una_cuota_de_la_web_deja_su_baja_y_una_que_no_salio_no_manda_nada() = conOrtodoncia {
        assertTrue(repo.eliminarCuota("odw-q7"))
        assertEquals(AccionOdontologia.CUOTA_BAJA to "odw-q7", envios().single().let { it.accion to it.datoId })
        assertEquals(false, fila("odw-q7")!!.activo)
        assertFalse(repo.eliminarCuota("odw-q7"), "ya no está")

        val suelta = repo.agregarCuota(paciente, ortodoncia, cuotaAdicional(hoy).copy(valor = "100"))
        val generadas = repo.generarCuotas(paciente, ortodoncia, "2", "10", "0", "", hoy)
        assertTrue(repo.eliminarCuota(suelta))
        assertTrue(repo.eliminarCuota(generadas[0]))
        assertEquals(listOf(AccionOdontologia.CUOTA_BAJA, AccionOdontologia.CUOTAS_GENERAR), envios().map { it.accion })
        assertEquals(listOf(generadas[1]), cuotasDelEnvio(envios().last()).map { it.id })
        assertEquals(listOf("odw-q8", generadas[1]), cuotas().map { it.id })

        // Mientras la baja de la web espera, la lectura no la vuelve a mostrar.
        releer()
        assertEquals(false, fila("odw-q7")!!.activo)
        nadaDirtyNuevo()
    }
}
