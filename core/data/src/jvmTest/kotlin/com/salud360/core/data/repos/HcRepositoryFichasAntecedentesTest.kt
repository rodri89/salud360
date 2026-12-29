package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.pediatria.CambioDeCampo
import com.salud360.core.data.pediatria.CuerpoAntecedentes
import com.salud360.core.data.pediatria.EstadoCasilla
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.data.pediatria.VistaDeItems
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T14: lo que hace `HcRepository` con los antecedentes de pediatría: «Nuevo ítem» idempotente, editar el ítem y la ficha
 * de familiares solo en el dispositivo (tres estados, topes, tocados y `dirty`), los avisos para copiar con «Ya lo copié», la vista
 * recordada por dispositivo y el descarte del ítem vacío al cerrar. Base SQLite temporal y un backend falso que cuenta cualquier
 * pedido a la red: el repositorio nunca llama a la API (RF-45). Datos inventados.
 */
class HcRepositoryFichasAntecedentesTest {

    private val paciente = "p-1"

    private class BackendFalso(var version: VersionServidor = VersionServidor.ACTUALIZADO) : HcBackend, EnvioDeFichasAntecedentes {
        var pedidos = 0
        var transiciones = 0
        override val especialidad = "pediatria"
        override suspend fun asegurarConsulta(consulta: Consulta): String? { pedidos++; return null }
        override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) { pedidos++ }
        override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) { pedidos++ }
        override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> { pedidos++; return emptyMap() }
        override suspend fun enviarEstado(consulta: Consulta, remotoId: String) { pedidos++ }
        override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? { pedidos++; return null }
        override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) { pedidos++ }
        override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? { pedidos++; return null }
        override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> { pedidos++; return emptyList() }
        override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) { pedidos++ }
        override fun versionDelServidor() = version
        override fun versionVerificadaEnLaSesion() = true
        override fun topesDeAntecedentes(): Map<String, Int> = mapOf("personales.qx.detalle" to 5, "familiares.nota" to 10)
        override fun errorDeAntecedentes(consultaLocalId: Id): String? = if (consultaLocalId == "c-roto") "No se pudieron leer" else null
        override suspend fun transicionarPendientesViejos(pacienteId: Id) { transiciones++ }
        override suspend fun averiguarVersion(consultaLocalId: Id, remotoId: String): VersionServidor { pedidos++; return version }
        override suspend fun enviarAntecedentes(remotoId: String, cuerpo: CuerpoAntecedentes): RespuestaAntecedentes { pedidos++; return RespuestaAntecedentes() }
        override suspend fun enviarRegistrosConRechazos(remotoId: String, registros: List<RegistroClinico>): ResultadoRegistros { pedidos++; return ResultadoRegistros(emptyMap(), emptySet()) }
    }

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val repo: HcRepository, val backend: BackendFalso, val almacen: Almacen) {
        val q get() = db.fichasAntecedentesQueries
        fun fichas(): List<FichaAntecedente> = runBlocking { q.fichasDePaciente("p-1", "pediatria").lista { it.toModel() } }
        fun sucias(): List<String> = runBlocking { q.fichasDirty().lista { it.id } }
        fun consulta(id: String = "c-1"): Consulta = runBlocking { db.historiaClinicaQueries.consultaPorId(id).uno { it.toModel() }!! }
    }

    private fun conEscena(
        estado: EstadoConsulta = EstadoConsulta.ABIERTA,
        version: VersionServidor = VersionServidor.ACTUALIZADO,
        preparar: suspend (Salud360Db) -> Unit = {},
        bloque: suspend (Escena) -> Unit,
    ) {
        val archivo = File.createTempFile("salud360-fichas-repo", ".db").also { it.delete(); it.deleteOnExit() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                db.historiaClinicaQueries.upsertConsulta(Consulta("c-1", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 29), estado, remotoId = "88").toRow(1, dirty = false))
                preparar(db)
                val backend = BackendFalso(version)
                val almacen = Almacen()
                bloque(Escena(db, HcRepository(db, mapOf("pediatria" to backend), almacen = almacen), backend, almacen))
            }
        } finally {
            archivo.delete()
        }
    }

    private fun web(id: String, numero: Int, consulta: String?, remoto: String) =
        FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, consulta, "", remoto, numero, origen = FichaAntecedente.ORIGEN_WEB)

    private val dosItems: suspend (Salud360Db) -> Unit = { db ->
        db.fichasAntecedentesQueries.upsertFichaAntecedente(web("f-11", 1, null, "11").toRow(1, dirty = false))
        db.fichasAntecedentesQueries.upsertFichaAntecedente(web("f-12", 2, null, "12").toRow(1, dirty = false))
    }

    // ---------------------------------------------------------------- «Nuevo ítem» (RF-26, RF-27, RF-52)

    @Test
    fun nuevo_item_crea_uno_vacio_provisorio_y_no_dos() = conEscena(preparar = dosItems) { e ->
        val item = e.repo.crearItem(e.consulta(), "m-1")!!
        assertEquals(3, item.numero, "provisorio: la cuenta de la web + 1")
        assertTrue(item.provisorio)
        assertEquals(FichaAntecedente.ORIGEN_APP, item.origen)
        assertEquals("c-1", item.consultaId)
        assertEquals("88", item.consultaRemota)
        assertEquals(emptyMap(), item.campos)
        assertEquals(emptyList(), e.sucias(), "vacío no está pendiente: no se manda (RF-33)")
        assertEquals(item, e.repo.crearItem(e.consulta(), "m-1"), "tocarlo otra vez devuelve el mismo (RF-27)")
        assertEquals(3, e.fichas().size)
        assertEquals(1, e.backend.transiciones, "lo viejo que esperaba al ítem pasa a él (RF-52)")
        assertEquals(0, e.backend.pedidos)
    }

    @Test
    fun nuevo_item_no_en_una_consulta_cerrada_de_otro_medico_o_con_el_servidor_viejo() {
        conEscena(estado = EstadoConsulta.CERRADA) { e -> assertNull(e.repo.crearItem(e.consulta(), "m-1")) }
        conEscena { e -> assertNull(e.repo.crearItem(e.consulta(), "otro-medico")) }
        conEscena(version = VersionServidor.VIEJO) { e -> assertNull(e.repo.crearItem(e.consulta(), "m-1")) }
        conEscena(version = VersionServidor.DESCONOCIDA) { e -> assertNotNull(e.repo.crearItem(e.consulta(), "m-1"), "D17") }
    }

    // ---------------------------------------------------------------- editar (RF-2 a RF-4, RF-8, RF-28, RF-45)

    @Test
    fun editar_el_item_guarda_solo_en_el_dispositivo_marca_tocado_y_queda_pendiente() = conEscena(preparar = dosItems) { e ->
        val item = e.repo.crearItem(e.consulta(), "m-1")!!
        assertTrue(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.SI)))
        assertTrue(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Detalle("Hern")))
        val f = e.fichas().single { it.id == item.id }
        assertEquals(CampoFicha(estado = "si", detalle = "Hern"), f.campos["qx"])
        assertEquals(setOf("qx"), f.tocados)
        assertEquals(listOf(item.id), e.sucias())
        assertEquals(0, e.backend.pedidos, "nunca llama a la API (RF-45)")
    }

    @Test
    fun un_texto_sobre_el_tope_no_se_acepta_ni_se_recorta() = conEscena(preparar = dosItems) { e ->
        val item = e.repo.crearItem(e.consulta(), "m-1")!!
        e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.SI))
        assertFalse(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Detalle("Hernia")), "tope informado: 5")
        assertEquals("", e.fichas().single { it.id == item.id }.campos["qx"]?.detalle)
    }

    @Test
    fun no_se_edita_un_item_de_la_web_ni_en_una_consulta_cerrada() {
        conEscena(preparar = { db -> db.fichasAntecedentesQueries.upsertFichaAntecedente(web("f-web", 3, "c-1", "50").toRow(1, dirty = false)) }) { e ->
            assertFalse(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.SI)), "el de la web de esta consulta (RF-23)")
            assertEquals(emptyList(), e.sucias())
        }
        conEscena(estado = EstadoConsulta.CERRADA, preparar = { db ->
            db.fichasAntecedentesQueries.upsertFichaAntecedente(
                FichaAntecedente("f-app", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-1", "88", "99", 3, origen = FichaAntecedente.ORIGEN_APP).toRow(1, dirty = false),
            )
        }) { e ->
            assertFalse(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.SI)), "cerrada (RF-28)")
        }
    }

    @Test
    fun el_primer_cambio_en_familiares_crea_la_propia_como_copia_de_la_vigente() = conEscena(preparar = { db ->
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente("f-v", paciente, "pediatria", FichaAntecedente.FAMILIARES, null, "90", "456", origen = FichaAntecedente.ORIGEN_WEB,
                rol = FichaAntecedente.ROL_VIGENTE, campos = mapOf("hta" to CampoFicha(estado = "si", detalle = "Abuela"), "nota" to CampoFicha(texto = "Nota"))).toRow(1, dirty = false),
        )
    }) { e ->
        assertTrue(e.repo.guardarCampoFamiliares(e.consulta(), "m-1", "dbt", CambioDeCampo.Estado(EstadoCasilla.NO)))
        val propia = e.fichas().single { it.rol == FichaAntecedente.ROL_PROPIA }
        assertEquals(FichaAntecedente.ORIGEN_APP, propia.origen)
        assertEquals("c-1", propia.consultaId)
        assertEquals(CampoFicha(estado = "si", detalle = "Abuela"), propia.campos["hta"])
        assertEquals(CampoFicha(estado = "no", detalle = ""), propia.campos["dbt"])
        assertEquals(setOf("dbt"), propia.tocados, "solo lo cambiado viaja")
        // Un segundo cambio va a la misma propia; la nota tiene tope 10.
        assertTrue(e.repo.guardarCampoFamiliares(e.consulta(), "m-1", "nota", CambioDeCampo.Texto("Nota nueva")))
        assertFalse(e.repo.guardarCampoFamiliares(e.consulta(), "m-1", "nota", CambioDeCampo.Texto("Nota demasiado larga")))
        assertEquals(1, e.fichas().count { it.rol == FichaAntecedente.ROL_PROPIA })
        assertEquals(setOf("dbt", "nota"), e.fichas().single { it.rol == FichaAntecedente.ROL_PROPIA }.tocados)
        assertEquals(0, e.backend.pedidos)
    }

    @Test
    fun familiares_con_la_propia_vieja_no_se_edita() = conEscena(preparar = { db ->
        val q = db.fichasAntecedentesQueries
        q.upsertFichaAntecedente(FichaAntecedente("f-v", paciente, "pediatria", FichaAntecedente.FAMILIARES, null, "", "456", origen = FichaAntecedente.ORIGEN_WEB, rol = FichaAntecedente.ROL_VIGENTE).toRow(1, dirty = false))
        q.upsertFichaAntecedente(FichaAntecedente("f-p", paciente, "pediatria", FichaAntecedente.FAMILIARES, "c-1", "88", "400", origen = FichaAntecedente.ORIGEN_WEB, rol = FichaAntecedente.ROL_PROPIA).toRow(1, dirty = false))
    }) { e ->
        assertFalse(e.repo.guardarCampoFamiliares(e.consulta(), "m-1", "hta", CambioDeCampo.Estado(EstadoCasilla.SI)), "RF-12")
    }

    @Test
    fun con_el_servidor_viejo_no_se_edita_nada() = conEscena(version = VersionServidor.VIEJO, preparar = { db ->
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente("f-app", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-1", "88", "", 3, origen = FichaAntecedente.ORIGEN_APP).toRow(1, dirty = false),
        )
    }) { e ->
        assertFalse(e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.SI)))
        assertFalse(e.repo.guardarCampoFamiliares(e.consulta(), "m-1", "hta", CambioDeCampo.Estado(EstadoCasilla.SI)))
    }

    // ---------------------------------------------------------------- descarte del ítem vacío (RF-33, RF-34, D2)

    @Test
    fun al_cerrar_se_descarta_el_item_vacio_y_el_cargado_se_queda() {
        conEscena(preparar = dosItems) { e ->
            val vacio = e.repo.crearItem(e.consulta(), "m-1")!!
            e.repo.cerrarConsulta("c-1")
            assertNull(e.fichas().firstOrNull { it.id == vacio.id })
            assertEquals(2, e.fichas().size)
        }
        conEscena(preparar = dosItems) { e ->
            val item = e.repo.crearItem(e.consulta(), "m-1")!!
            e.repo.guardarCampoItem(e.consulta(), "m-1", "qx", CambioDeCampo.Estado(EstadoCasilla.NO))
            e.repo.cerrarConsulta("c-1")
            assertNotNull(e.fichas().firstOrNull { it.id == item.id }, "un «No» es un dato: se queda y se manda")
        }
        conEscena(preparar = dosItems) { e ->
            val vacio = e.repo.crearItem(e.consulta(), "m-1")!!
            e.repo.anularConsulta("c-1")
            assertNull(e.fichas().firstOrNull { it.id == vacio.id }, "una consulta anulada deja de enviarse")
        }
    }

    // ---------------------------------------------------------------- copia, avisos y vista (RF-20, RF-41, RF-44, RF-56)

    @Test
    fun la_copia_no_incluye_lo_leido_de_un_servidor_viejo() = conEscena(preparar = { db ->
        dosItems(db)
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente("hcp-vieja-personales-c-1", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-1", "88", "", origen = FichaAntecedente.ORIGEN_WEB,
                rol = FichaAntecedente.ROL_LEIDA_SERVIDOR_VIEJO).toRow(1, dirty = false),
        )
    }) { e ->
        assertEquals(listOf("f-11", "f-12"), e.repo.observarFichasAntecedentes(paciente, "pediatria").first().map { it.id }.sorted())
        assertEquals(listOf("hcp-vieja-personales-c-1"), e.repo.observarLeidasConServidorViejo("c-1").first().map { it.id })
    }

    @Test
    fun ya_lo_copie_borra_el_aviso() = conEscena(preparar = { db ->
        db.fichasAntecedentesQueries.insertarAviso(AvisoParaCopiar("n1", paciente, "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Nota", true, 1).toRow())
        db.fichasAntecedentesQueries.insertarAviso(AvisoParaCopiar("n2", paciente, "pediatria", AvisoParaCopiar.DETALLE_DE_NO, "Qx: x", false, 2).toRow())
    }) { e ->
        assertEquals(listOf("n1", "n2"), e.repo.observarAvisosParaCopiar(paciente, "pediatria").first().map { it.id })
        e.repo.yaLoCopie("n1")
        assertEquals(listOf("n2"), e.repo.observarAvisosParaCopiar(paciente, "pediatria").first().map { it.id })
    }

    @Test
    fun lo_viejo_que_espera_al_nuevo_item_se_cuenta_por_consulta() = conEscena(preparar = { db ->
        val hq = db.historiaClinicaQueries
        hq.upsertAntecedente(Antecedente("a1", paciente, "pediatria", "personales", "qx", true, "x", "c-1").toRow(1, dirty = true))
        hq.upsertAntecedente(Antecedente("a2", paciente, "pediatria", "personales", "otro", true, "x", "c-otra").toRow(1, dirty = true))
        hq.upsertAntecedente(Antecedente("a3", paciente, "pediatria", "personales", "alergias", true, "x", "c-1").toRow(1, dirty = false))
        hq.upsertAntecedente(Antecedente("a4", paciente, "clinica", "personales", "alergias", true, "x", "c-1").toRow(1, dirty = true))
        // Internaciones: la vieja sin ítem cuenta (RF-52); la de la app con su ítem y la ya enviada, no.
        hq.upsertRegistro(RegistroClinico("r-vieja", paciente, null, "pediatria", "internacion", campos = mapOf("motivo" to "x")).toRow(1, dirty = true))
        hq.upsertRegistro(RegistroClinico("r-otra", paciente, "c-otra", "pediatria", "internacion", campos = mapOf("motivo" to "x")).toRow(1, dirty = true))
        hq.upsertRegistro(RegistroClinico("r-enviada", paciente, null, "pediatria", "internacion", campos = mapOf("motivo" to "x"), remotoId = "900").toRow(1, dirty = true))
    }) { e ->
        assertEquals(2, e.repo.observarPendientesViejos(e.consulta()).first())
    }

    @Test
    fun la_vista_se_recuerda_por_dispositivo_y_arranca_en_uno_por_vez() = conEscena { e ->
        assertEquals(VistaDeItems.UNO_POR_VEZ, e.repo.vistaDeItems())
        e.repo.guardarVistaDeItems(VistaDeItems.TODOS)
        assertEquals("TODOS", e.almacen.valores["hc.antecedentes.vista"])
        assertEquals(VistaDeItems.TODOS, e.repo.vistaDeItems())
    }

    @Test
    fun la_version_los_topes_y_el_error_salen_del_backend_y_las_demas_hc_no_tienen() = conEscena { e ->
        assertEquals(VersionServidor.ACTUALIZADO, e.repo.versionDeAntecedentes("pediatria"))
        assertEquals(10, e.repo.topesDeAntecedentes("pediatria")["familiares.nota"])
        assertEquals("No se pudieron leer", e.repo.errorDeAntecedentes("pediatria", "c-roto"))
        assertNull(e.repo.versionDeAntecedentes("clinica"), "RF-60: las demás HC siguen como siempre")
    }
}
