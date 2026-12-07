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

    private class WebFalsa : OdontologiaApi {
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
            consultas = listOf(ConsultaOdontologiaWebDto(id = 42, estado = "cerrada", activo = 1, fecha = "2026-11-20")),
        )
    }

    private class Contexto(val db: Salud360Db, val repo: OdontologiaRepository, val repo101: OdontologiaRepository, val cola: ColaOdontologia, val avisos: MutableList<Id>)

    private fun conEscritura(secciones: List<String> = SECCIONES_ESCRITURA, bloque: suspend Contexto.() -> Unit) {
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
                    OdontologiaBackend(db, WebFalsa(), pacientes).traerConsultas(paciente, medico)
                    val cola = ColaOdontologia(db)
                    val avisos = mutableListOf<Id>()
                    var n = 0L
                    val escritura = EscrituraDelRepositorio(cola, escribe = { it in secciones }, dispositivo = "disp", avisar = { avisos += it }, secuencia = { ++n }, medicoDeLaSesion = { medico })
                    val repo = OdontologiaRepository(db, store, lecturaDeLaWeb = true, escritura = escritura)
                    Contexto(db, repo, repo101, cola, avisos).bloque()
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
}
