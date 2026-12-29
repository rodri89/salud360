package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.DeudorDto
import com.salud360.core.data.network.hc.DeudoresDto
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.HistoriaOdontologiaDto
import com.salud360.core.data.network.hc.OdontologiaApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.network.hc.PaginaCartera
import com.salud360.core.data.network.hc.PerfilOdontologiaDto
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.Deudor
import com.salud360.core.data.odontologia.DeudoresGuardados
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.claveDeConsultaDeOrtodoncia
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El repositorio de Deudores de odontología (spec 103, T9) con una web falsa y una base temporal: un pedido por listado, el
 * guardado por médico, los errores con su motivo (sin reintentar), el minuto, volver con envíos confirmados, las marcas de
 * cambios sin enviar y abrir un deudor (vinculado, agregado por DNI, dos fichas con el mismo DNI, sin consulta → la HC). Nada
 * queda `dirty` y nada se escribe en la web. Datos inventados.
 */
class DeudoresRepositoryTest {
    private val medico = "tobb-m43"
    private val ODO = OdontologiaRepository.ESPECIALIDAD

    private class Almacen : AlmacenDeTexto {
        val datos = mutableMapOf<String, String>()
        override fun leer(clave: String) = datos[clave]
        override fun guardar(clave: String, valor: String) { datos[clave] = valor }
        override fun borrar(clave: String) { datos.remove(clave) }
    }

    private class WebFalsa : OdontologiaApi {
        var pedidos = 0
        var respuesta: () -> DeudoresDto = { DeudoresDto() }
        override suspend fun perfil() = PerfilOdontologiaDto()
        override suspend fun pagina(desde: Int, limite: Int) = PaginaCartera(emptyList(), false)
        override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> = emptyList()
        override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto = throw TobbException(0, "red", "no se usa")
        override suspend fun archivo(radiografiaWebId: Long) = byteArrayOf()
        override suspend fun deudores(): DeudoresDto { pedidos++; return respuesta() }
    }

    private class Contexto(
        val db: Salud360Db,
        val web: WebFalsa,
        val almacen: Almacen,
        val cola: ColaOdontologia,
        val repo: DeudoresRepository,
        val reloj: LongArray,
        val traidas: MutableList<Id>,
        /** Lo que deja en la base la lectura de las consultas de un paciente sin ninguna (por defecto, nada). */
        val alTraer: Array<(suspend (Id) -> Unit)?>,
    )

    private fun conRepo(bloque: suspend Contexto.() -> Unit) {
        val archivo = File.createTempFile("salud360-deudores", ".db").also { it.delete() }
        try {
            runBlocking {
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    val db = Salud360Db(driver)
                    val web = WebFalsa()
                    val pacientes = PacientesHcRepository(
                        db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(web))), emptyMap(),
                        estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                    )
                    val almacen = Almacen()
                    val cola = ColaOdontologia(db)
                    val reloj = longArrayOf(1_796_159_100_000L)
                    val traidas = mutableListOf<Id>()
                    val alTraer = arrayOfNulls<suspend (Id) -> Unit>(1)
                    val repo = DeudoresRepository(
                        db, web, pacientes, DeudoresGuardados(almacen, "http://localhost:8888/odontologia"), cola,
                        ahora = { reloj[0] }, traerConsultas = { p, _ -> traidas += p; alTraer[0]?.invoke(p) },
                    )
                    Contexto(db, web, almacen, cola, repo, reloj, traidas, alTraer).bloque()
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    private val dos = DeudoresDto(
        listOf(
            DeudorDto(5, "PRUEBA C", "DOS", "99000602", "", "1300.50", "2026-10-05"),
            DeudorDto(4, "PRUEBA B", "UNO", "99000601", "2910000000", "700.00", null),
        ),
        cantidad = 2, total = "2000.50",
    )

    private fun deudor(ficha: Long, dni: String) = Deudor(ficha, "PRUEBA", "X", dni, "", 100, null)

    private suspend fun Contexto.nadaDirty() {
        assertTrue(db.pacientesQueries.pacientesDirty().lista { it.id }.isEmpty(), "pacientes")
        assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it.clave }.isEmpty(), "extras")
        assertTrue(db.historiaClinicaQueries.consultasDirty().lista { it.id }.isEmpty(), "consultas")
        assertTrue(db.historiaClinicaQueries.registrosDirty().lista { it.id }.isEmpty(), "registros")
    }

    private suspend fun Contexto.paciente(id: Id, dni: String, ficha: Long? = null) {
        db.pacientesQueries.upsertPaciente(Paciente(id = id, dni = dni, nombre = "Ana", apellido = "Prueba").toRow(0, dirty = false))
        if (ficha != null) {
            db.pacientesQueries.upsertPacienteExtra(PacienteExtra(id, ODO, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(0, dirty = false))
        }
    }

    private suspend fun Contexto.consulta(id: Id, pacienteId: Id, fecha: String, medicoId: Id = medico) =
        db.historiaClinicaQueries.upsertConsulta(
            Consulta(id, pacienteId, medicoId, ODO, OdontologiaBackend.TIPO_CONSULTA, LocalDate.parse(fecha), EstadoConsulta.CERRADA, remotoId = id.removePrefix("odw-c")).toRow(0, dirty = false),
        )

    // ---------- Traer y guardar (RF-2, RF-41, RF-41b, RF-42, RF-43, RF-45) ----------

    @Test
    fun un_pedido_trae_el_listado_lo_guarda_y_no_se_repite_antes_del_minuto() = conRepo {
        assertNull(repo.estado(medico).first().listado, "nunca se trajo")
        web.respuesta = { dos }
        repo.traer(medico)
        val e = repo.estado(medico).first()
        assertEquals(1, web.pedidos)
        assertEquals(listOf(5L, 4L), e.listado!!.deudores.map { it.fichaId })
        assertEquals(200050L to reloj[0], e.listado!!.total to e.listado!!.actualizado)
        assertNull(e.motivo)
        assertEquals(e.listado, DeudoresGuardados(almacen, "http://localhost:8888/odontologia").leer(medico))
        reloj[0] += 59_999
        repo.traer(medico)
        assertEquals(1, web.pedidos, "un minuto")
        repo.traer(medico, forzado = true)
        assertEquals(2, web.pedidos, "«Actualizar»")
        reloj[0] += 60_000
        repo.traer(medico)
        assertEquals(3, web.pedidos)
        assertNull(repo.estado("tobb-m44").first().listado, "otro médico no ve el guardado")
        nadaDirty()
    }

    @Test
    fun un_error_dice_el_motivo_y_deja_el_guardado_con_su_fecha() = conRepo {
        web.respuesta = { dos }
        repo.traer(medico)
        val guardado = repo.estado(medico).first().listado
        reloj[0] += 120_000
        web.respuesta = { throw TobbException(0, "red", "sin red") }
        repo.traer(medico)
        var e = repo.estado(medico).first()
        assertEquals(MotivoHc.Tipo.SIN_CONEXION, e.motivo?.tipo)
        assertTrue(e.motivo!!.texto.contains("dontología"), e.motivo!!.texto)
        assertEquals(guardado, e.listado, "se ve el guardado con su fecha")
        web.respuesta = { throw TobbException(403, "licencia_vencida", "vencida") }
        repo.traer(medico, forzado = true)
        assertEquals(MotivoHc.Tipo.LICENCIA_VENCIDA, repo.estado(medico).first().motivo?.tipo)
        web.respuesta = { throw TobbException(403, "medico_no_vinculado", "x") }
        repo.traer(medico, forzado = true)
        assertEquals(MotivoHc.Tipo.MEDICO_NO_VINCULADO, repo.estado(medico).first().motivo?.tipo)
        // Una respuesta dudosa tampoco pisa lo guardado.
        web.respuesta = { dos.copy(total = "mucho") }
        repo.traer(medico, forzado = true)
        e = repo.estado(medico).first()
        assertNotNull(e.motivo)
        assertEquals(guardado, e.listado)
        assertEquals(guardado, DeudoresGuardados(almacen, "http://localhost:8888/odontologia").leer(medico))
    }

    @Test
    fun demasiados_pedidos_no_se_reintenta_solo() = conRepo {
        web.respuesta = { throw TobbException(429, "demasiados_pedidos", "Demasiados pedidos") }
        repo.traer(medico)
        assertEquals(1, web.pedidos)
        assertNotNull(repo.estado(medico).first().motivo)
        assertNull(repo.estado(medico).first().listado, "un error nunca es «No hay pacientes con saldo pendiente.»")
        reloj[0] += 30_000
        repo.traer(medico)
        assertEquals(1, web.pedidos)
    }

    @Test
    fun una_respuesta_correcta_sin_un_deudor_lo_saca() = conRepo {
        web.respuesta = { dos }
        repo.traer(medico)
        web.respuesta = { dos.copy(deudores = dos.deudores.take(1), cantidad = 1, total = "1300.50") }
        repo.traer(medico, forzado = true)
        assertEquals(listOf(5L), repo.estado(medico).first().listado!!.deudores.map { it.fichaId })
    }

    // ---------- Abrir un deudor (RF-30 a RF-32) ----------

    @Test
    fun abrir_un_deudor_vinculado_va_a_su_ultima_consulta() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        consulta("odw-c40", "p-1", "2026-10-01")
        consulta("odw-c43", "p-1", "2026-11-20")
        consulta("odw-c50", "p-1", "2026-11-25", medicoId = "tobb-m99")
        assertEquals(DestinoDeudor.Consulta("p-1", "odw-c43"), repo.abrir(deudor(5, "99000602"), medico))
        assertTrue(traidas.isEmpty(), "con consultas no hace falta leer")
        assertEquals(0, web.pedidos)
        nadaDirty()
    }

    @Test
    fun un_deudor_que_no_esta_en_la_app_se_agrega_y_sin_consultas_abre_la_hc() = conRepo {
        val d = repo.abrir(Deudor(4, "PRUEBA B", "UNO", "99000601", "2910000000", 70000, null), medico)
        assertEquals(DestinoDeudor.Hc("hc-odontologia-p4"), d)
        assertEquals(listOf("hc-odontologia-p4"), traidas, "se leen sus consultas una vez")
        val p = db.pacientesQueries.pacientePorId("hc-odontologia-p4").lista { it.toModel() }.single()
        assertEquals(Triple("PRUEBA B", "UNO", "99000601"), Triple(p.apellido, p.nombre, p.dni))
        assertEquals(4L, extraFicha("hc-odontologia-p4"))
        assertNotNull(db.pacientesQueries.vinculo(medico, "hc-odontologia-p4").lista { it }.singleOrNull(), "en la lista del médico")
        // Otra vez: el mismo paciente, sin crear otro.
        repo.abrir(Deudor(4, "PRUEBA B", "UNO", "99000601", "", 70000, null), medico)
        assertEquals(1, db.pacientesQueries.pacientes().lista { it.id }.size)
        nadaDirty()
    }

    // ---------- Spec 105 (RF-41, RF-42): la última consulta incluye las de ortodoncia ----------

    private suspend fun Contexto.deOrtodoncia(consultaId: Id, pacienteId: Id) =
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, ODO, claveDeConsultaDeOrtodoncia(consultaId), "1").toRow(0, dirty = false))

    @Test
    fun abrir_un_deudor_va_a_la_mas_reciente_aunque_sea_de_ortodoncia() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        consulta("odw-c40", "p-1", "2026-10-01")
        consulta("odw-c90", "p-1", "2026-11-20")
        deOrtodoncia("odw-c90", "p-1")
        consulta("odw-c95", "p-1", "2026-11-25", medicoId = "tobb-m99")
        deOrtodoncia("odw-c95", "p-1")
        assertEquals(DestinoDeudor.Consulta("p-1", "odw-c90"), repo.abrir(deudor(5, "99000602"), medico), "la de ortodoncia del médico, no la de otro")
        assertTrue(traidas.isEmpty())
        assertEquals(0, web.pedidos)
        nadaDirty()
    }

    @Test
    fun un_deudor_con_consultas_solo_de_ortodoncia_abre_la_mas_reciente_y_no_la_hc() = conRepo {
        // El caso límite de la 103 («filas solo en ortodoncia → HC») pasa a abrir la consulta de ortodoncia (105).
        alTraer[0] = { p ->
            consulta("odw-c90", p, "2026-09-01"); deOrtodoncia("odw-c90", p)
            consulta("odw-c91", p, "2026-11-02"); deOrtodoncia("odw-c91", p)
        }
        val d = repo.abrir(Deudor(4, "PRUEBA B", "UNO", "99000601", "", 70000, null), medico)
        assertEquals(DestinoDeudor.Consulta("hc-odontologia-p4", "odw-c91"), d)
        assertEquals(listOf("hc-odontologia-p4"), traidas, "se leen sus consultas una vez")
        nadaDirty()
    }

    @Test
    fun sin_consultas_del_medico_de_ningun_tipo_sigue_la_103_y_abre_la_hc() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        consulta("odw-c95", "p-1", "2026-11-25", medicoId = "tobb-m99")
        deOrtodoncia("odw-c95", "p-1")
        assertEquals(DestinoDeudor.Hc("p-1"), repo.abrir(deudor(5, "99000602"), medico))
        assertEquals(listOf("p-1"), traidas)
        assertEquals(1, db.historiaClinicaQueries.consultasDePaciente("p-1", ODO).lista { it.id }.size, "no crea ninguna consulta")
        nadaDirty()
    }

    private suspend fun Contexto.extraFicha(p: Id) =
        db.pacientesQueries.extrasDePaciente(p, ODO).lista { it.toModel() }.firstOrNull { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }?.valor?.toLong()

    @Test
    fun un_paciente_de_la_app_con_ese_dni_se_vincula_y_no_se_crea_otro() = conRepo {
        paciente("p-2", "99.000.602")
        assertEquals(DestinoDeudor.Hc("p-2"), repo.abrir(deudor(5, "99000602"), medico))
        assertEquals(5L, extraFicha("p-2"))
        assertEquals(listOf("p-2"), db.pacientesQueries.pacientes().lista { it.id })
        nadaDirty()
    }

    @Test
    fun dos_fichas_con_el_mismo_dni_nunca_se_mezclan() = conRepo {
        paciente("p-3", "99000603", ficha = 7)
        assertEquals(DestinoDeudor.Hc("p-3"), repo.abrir(deudor(7, "99000603"), medico))
        assertEquals(DestinoDeudor.Hc("hc-odontologia-p8"), repo.abrir(deudor(8, "99000603"), medico), "la copia propia de la otra ficha")
        assertEquals(7L, extraFicha("p-3"))
        assertEquals(8L, extraFicha("hc-odontologia-p8"))
        nadaDirty()
    }

    // ---------- Con la unión de la spec 009 (RF-9, RF-22) ----------

    private suspend fun Contexto.satelite(id: Id, principal: Id) =
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra(id, EXTRA_UNION, EXTRA_GEMELA_DE, principal).toRow(0, dirty = false))

    private val conGemelas = DeudoresDto(
        listOf(
            DeudorDto(5, "PRUEBA", "ANA", "99000602", "", "1300.50", "2026-10-05"),
            DeudorDto(6, "PRUEBA", "ANITA", "99000602", "", "200.00", "2026-11-01"),
            DeudorDto(4, "PRUEBA B", "UNO", "99000601", "2910000000", "700.00", null),
        ),
        cantidad = 3, total = "2200.50",
    )

    @Test
    fun el_principal_y_su_satelite_van_en_una_fila_con_el_total_sumado() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        paciente("hc-odontologia-p6", "99000602", ficha = 6)
        satelite("hc-odontologia-p6", "p-1")
        web.respuesta = { conGemelas }
        repo.traer(medico)
        val l = repo.estado(medico).first().listado!!
        assertEquals(listOf(5L to 150050L, 4L to 70000L), l.deudores.map { it.fichaId to it.saldo })
        assertEquals(2, l.cantidad, "la cantidad coincide con las filas")
        assertEquals(220050L, l.total)
        assertEquals(3, DeudoresGuardados(almacen, "http://localhost:8888/odontologia").leer(medico)!!.deudores.size, "se guarda lo que mandó la web")
        nadaDirty()
    }

    @Test
    fun el_guardado_tambien_se_muestra_en_una_fila_aunque_no_se_pida_de_nuevo() = conRepo {
        web.respuesta = { conGemelas }
        repo.traer(medico)
        assertEquals(3, repo.estado(medico).first().listado!!.deudores.size, "todavía no son la misma persona")
        // Después se unen (la ficha 6 queda como satélite) y se vuelve a la pantalla antes del minuto.
        paciente("p-1", "99000602", ficha = 5)
        paciente("hc-odontologia-p6", "99000602", ficha = 6)
        satelite("hc-odontologia-p6", "p-1")
        repo.alVolver(medico)
        assertEquals(1, web.pedidos)
        assertEquals(listOf(5L, 4L), repo.estado(medico).first().listado!!.deudores.map { it.fichaId })
    }

    @Test
    fun la_marca_de_un_satelite_se_ve_en_la_fila_del_principal() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        paciente("hc-odontologia-p6", "99000602", ficha = 6)
        satelite("hc-odontologia-p6", "p-1")
        consulta("odw-c43", "hc-odontologia-p6", "2026-11-20")
        trabajo("odw-t26", "hc-odontologia-p6", medico)
        cola.guardar(envio("k1", "hc-odontologia-p6", "odw-t26"))
        assertTrue(5L in repo.observarMarcas(medico).first())
    }

    @Test
    fun abrir_un_deudor_cuya_copia_propia_se_absorbio_va_al_registro_que_quedo() = conRepo {
        // Dos pacientes de la app con el DNI (no se empareja con ninguno) y la copia propia de la ficha 4 ya absorbida en p-a.
        paciente("p-a", "99000601")
        paciente("p-b", "99000601")
        paciente("hc-odontologia-p4", "99000601")
        PacientesRepository(db).absorber("hc-odontologia-p4", "p-a")

        assertEquals(DestinoDeudor.Hc("p-a"), repo.abrir(deudor(4, "99000601"), medico))
        assertNull(db.pacientesQueries.pacientePorId("hc-odontologia-p4").lista { it }.firstOrNull(), "no revive")
        assertEquals(4L, extraFicha("p-a"))
        assertNotNull(db.pacientesQueries.vinculo(medico, "p-a").lista { it }.singleOrNull())
        nadaDirty()
    }

    // ---------- Volver y marcas (RF-33, RF-34) ----------

    private fun envio(clave: String, p: Id, dato: Id, estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente) =
        EnvioOdontologia(clave, AccionOdontologia.TRABAJO_EDITAR, p, dato, "odw-c43", orden = 1, estado = estado)

    private suspend fun Contexto.trabajo(id: Id, p: Id, delMedicoDe: Id?) {
        val campos = mapOf("trabajo" to "x") + (delMedicoDe?.let { mapOf(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to it) } ?: emptyMap())
        db.historiaClinicaQueries.upsertRegistro(RegistroClinico(id, p, "odw-c43", ODO, OdontologiaRepository.TIPO_TRABAJO, LocalDate(2026, 11, 20), campos).toRow(0, dirty = false))
    }

    @Test
    fun al_volver_se_pide_de_nuevo_solo_si_la_web_confirmo_algun_trabajo() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        consulta("odw-c43", "p-1", "2026-11-20")
        cola.guardar(envio("k1", "p-1", "odw-t26"))
        repo.traer(medico)
        repo.abrir(deudor(5, "99000602"), medico)
        repo.alVolver(medico)
        assertEquals(1, web.pedidos, "sigue pendiente: rige el minuto")
        repo.abrir(deudor(5, "99000602"), medico)
        cola.quitar("p-1", "k1")
        repo.alVolver(medico)
        assertEquals(2, web.pedidos, "la web lo confirmó: aunque no pasó el minuto")
        repo.alVolver(medico)
        assertEquals(2, web.pedidos, "ya se volvió")
    }

    @Test
    fun la_marca_es_de_los_deudores_con_envios_vigentes_de_filas_del_medico() = conRepo {
        paciente("p-1", "99000602", ficha = 5)
        paciente("p-2", "99000601", ficha = 4)
        paciente("p-3", "99000603", ficha = 7)
        trabajo("odw-t26", "p-1", medico)
        trabajo("odw-t27", "p-2", "tobb-m99")
        trabajo("odw-t28", "p-3", medico)
        cola.guardar(envio("k1", "p-1", "odw-t26"))
        cola.guardar(envio("k2", "p-2", "odw-t27"))
        cola.guardar(envio("k3", "p-3", "odw-t28", EstadoEnvioOdontologia.Descartado))
        assertEquals(setOf(5L), repo.observarMarcas(medico).first())
        cola.quitar("p-1", "k1")
        assertEquals(emptySet(), repo.observarMarcas(medico).first())
    }
}
