package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.data.pediatria.claveDeVersion
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T12: la lectura de una consulta de pediatría en `HcPediatriaBackend`. Con la marca `version_antecedentes`, el bloque
 * `antecedentes` reemplaza la copia local de `ficha_antecedente` (reglas de T11), las internaciones quedan con su ítem (`_item`),
 * lo pendiente de la versión anterior pasa al ítem, a la ficha o a los avisos, y nada leído queda `dirty`. Sin la marca (servidor
 * viejo) se guarda solo lo de esa consulta, sin mezclar ni borrar. Servidor falso en `127.0.0.1` con respuestas inventadas.
 */
class HcPediatriaAntecedentesLecturaTest {

    private val paciente = "p-1"

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val backend: HcPediatriaBackend, val almacen: Almacen, val url: String) {
        val q get() = db.fichasAntecedentesQueries
        fun fichas(): List<FichaAntecedente> = runBlocking { q.fichasDePaciente("p-1", "pediatria").lista { it.toModel() } }
        fun sucias(): List<String> = runBlocking { q.fichasDirty().lista { it.id } }
        fun avisos(): List<AvisoParaCopiar> = runBlocking { q.avisosDePaciente("p-1", "pediatria").lista { it.toModel() } }
        fun antecedentes(): List<Antecedente> = runBlocking { db.historiaClinicaQueries.antecedentesDePaciente("p-1", "pediatria").lista { it.toModel() } }
        fun antecedentesSucios(): List<String> = runBlocking { db.historiaClinicaQueries.antecedentesDirty().lista { it.id } }
        suspend fun leer() = backend.traerConsulta("c-abierta", "88")
    }

    private fun conEscena(respuesta: String, preparar: suspend (Salud360Db) -> Unit = {}, sesion: String? = null, bloque: suspend (Escena) -> Unit) {
        val archivo = File.createTempFile("salud360-antecedentes-lectura", ".db").also { it.delete(); it.deleteOnExit() }
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.executor = Executors.newCachedThreadPool { r -> Thread(r).also { it.isDaemon = true } }
        server.createContext("/") { x ->
            x.requestBody.readBytes()
            val bytes = respuesta.toByteArray(Charsets.UTF_8)
            x.responseHeaders.add("Content-Type", "application/json")
            x.sendResponseHeaders(200, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val hq = db.historiaClinicaQueries
                hq.upsertConsulta(Consulta("c-abierta", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 29), EstadoConsulta.ABIERTA, remotoId = "88").toRow(1, dirty = false))
                hq.upsertConsulta(Consulta("c-cerrada", paciente, "m-1", "pediatria", "control", LocalDate(2026, 5, 2), EstadoConsulta.CERRADA, remotoId = "77").toRow(1, dirty = false))
                preparar(db)
                val url = "http://127.0.0.1:${server.address.port}"
                val almacen = Almacen()
                val api = HcApiClient(url, "pediatria").also { it.token = "token-de-prueba" }
                bloque(Escena(db, HcPediatriaBackend(db, api, almacen = almacen, medicoDeLaSesion = sesion?.let { s -> { s } }), almacen, url))
            }
        } finally {
            server.stop(0)
            archivo.delete()
        }
    }

    // ---------------------------------------------------------------- respuestas inventadas

    private fun casilla(estado: String, detalle: String = "") = """{"estado": "$estado", "detalle": "$detalle"}"""

    private fun item(id: Int, numero: Int, consulta: Int, deEsta: Boolean, campos: String = """"alergias": ${casilla("sin_cargar")}""") =
        """{"id": "$id", "numero": $numero, "consulta_id": "$consulta", "fecha": "2026-05-02", "de_esta_consulta": $deEsta, "campos": {$campos}}"""

    private val bloqueCompleto = """
        "antecedentes": {
          "version": 2,
          "personales": [
            ${item(123, 1, 77, false, """"alergias": ${casilla("si", "Polen")}, "internaciones": {"estado": "si"}, "enfermedad_actual": {"texto": "Otitis"}""")},
            ${item(124, 2, 88, true, """"qx": ${casilla("no")}""")}
          ],
          "familiares": {
            "vigente": {"id": "456", "consulta_id": "77", "campos": {"hta": ${casilla("si", "Abuela")}}, "nota": {"texto": "Nota vigente"}},
            "propia": null
          },
          "topes": {"familiares.nota": 500, "personales.alergias.detalle": 16383}
        }
    """

    private fun respuesta(conMarca: Boolean, antecedentes: String = bloqueCompleto, secciones: String = "", registros: String = "[]") = """
        {"ok": true, ${if (conMarca) "\"version_antecedentes\": 2," else ""}
         "consulta": {"id": 88, "paciente_id": 55, "tipo": "control", "estado": "ABIERTA"},
         "secciones": {$secciones},
         "examen_fisico": null,
         "registros": $registros
         ${if (conMarca) ", $antecedentes" else ""}}
    """

    // ---------------------------------------------------------------- con la marca (servidor actualizado)

    @Test
    fun con_la_marca_el_bloque_llena_la_copia_sin_nada_dirty_y_se_recuerda_la_version() = conEscena(respuesta(conMarca = true)) { e ->
        e.leer()
        val fichas = e.fichas()
        val personales = fichas.filter { it.categoria == FichaAntecedente.PERSONALES }.sortedBy { it.numero }
        assertEquals(listOf("123", "124"), personales.map { it.remotoId })
        assertEquals(listOf("c-cerrada", "c-abierta"), personales.map { it.consultaId }, "la consulta local, por su id de la web")
        assertEquals(listOf("77", "88"), personales.map { it.consultaRemota })
        assertEquals(CampoFicha(estado = "si", detalle = "Polen"), personales[0].campos["alergias"])
        assertEquals(CampoFicha(texto = "Otitis"), personales[0].campos["enfermedad_actual"])
        assertEquals(LocalDate(2026, 5, 2), personales[0].fecha)
        assertTrue(personales.all { it.origen == FichaAntecedente.ORIGEN_WEB && it.tocados.isEmpty() })
        val vigente = fichas.single { it.categoria == FichaAntecedente.FAMILIARES }
        assertEquals(FichaAntecedente.ROL_VIGENTE, vigente.rol)
        assertEquals("456", vigente.remotoId)
        assertEquals(CampoFicha(texto = "Nota vigente"), vigente.campos["nota"], "la nota va en los campos")
        assertEquals(emptyList(), e.sucias(), "lo leído nunca queda dirty (RF-49)")
        assertEquals("ACTUALIZADO", e.almacen.valores[claveDeVersion("${e.url}/api/salud360/")])
        assertEquals(VersionServidor.ACTUALIZADO, e.backend.versionDelServidor())
        assertTrue(e.backend.versionVerificadaEnLaSesion())
        assertEquals(500, e.backend.topesDeAntecedentes()["familiares.nota"])
        assertNull(e.backend.errorDeAntecedentes("c-abierta"))
    }

    @Test
    fun con_la_marca_las_secciones_viejas_de_antecedentes_ya_no_se_vuelcan_en_antecedente() = conEscena(
        respuesta(conMarca = true, secciones = """"antecedentes_personales": {"alergias": "1|Polen"}, "antecedentes_familiares": {"hta": "1|Abuela"}, "motivo_consulta": {"texto": "Control"}"""),
    ) { e ->
        e.leer()
        assertEquals(emptyList(), e.antecedentes())
        val motivo = e.db.historiaClinicaQueries.valoresDeConsulta("c-abierta").lista { it.toModel() }
        assertEquals(listOf("motivo_consulta"), motivo.map { it.seccion }, "las demás secciones siguen igual")
    }

    @Test
    fun las_internaciones_quedan_con_el_id_local_de_su_item() = conEscena(
        respuesta(conMarca = true, registros = """[
            {"id": "900", "tipo": "internacion", "campos": {"motivo": "Neumonía", "lugar": "", "duracion": "", "indicacion_alta": ""}, "item_id": "123"},
            {"id": "901", "tipo": "internacion", "campos": {"motivo": "De un ítem que ya no está", "lugar": "", "duracion": "", "indicacion_alta": ""}, "item_id": "999"}
        ]"""),
    ) { e ->
        e.leer()
        val item = e.fichas().single { it.remotoId == "123" }
        val internaciones = e.db.historiaClinicaQueries.registrosDePacienteTodos(paciente, "pediatria").lista { it.toModel() }.associateBy { it.remotoId }
        assertEquals(item.id, internaciones.getValue("900").campos["_item"])
        assertEquals("123", internaciones.getValue("900").campos["_item_remoto"])
        assertNull(internaciones.getValue("901").campos["_item"], "su ítem no está entre los del paciente: va a «Otras internaciones»")
        assertEquals("999", internaciones.getValue("901").campos["_item_remoto"])
        assertEquals("Neumonía", internaciones.getValue("900").campos["motivo"])
    }

    @Test
    fun releer_reemplaza_lo_viejo_y_conserva_el_id_local() = conEscena(
        respuesta(conMarca = true),
        preparar = { db ->
            val q = db.fichasAntecedentesQueries
            // Como dejó una lectura anterior: el 123 con otros datos y uno que la web ya no tiene.
            q.upsertFichaAntecedente(FichaAntecedente("f-123", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-cerrada", "77", "123", 1, origen = FichaAntecedente.ORIGEN_WEB).toRow(1, dirty = false))
            q.upsertFichaAntecedente(FichaAntecedente("f-viejo", paciente, "pediatria", FichaAntecedente.PERSONALES, null, "70", "120", 3, origen = FichaAntecedente.ORIGEN_WEB).toRow(1, dirty = false))
        },
    ) { e ->
        e.leer()
        val ids = e.fichas().filter { it.categoria == FichaAntecedente.PERSONALES }.associate { it.remotoId to it.id }
        assertEquals("f-123", ids["123"], "la fila de antes conserva su id (las internaciones la señalan)")
        assertNull(ids["120"], "lo que la web ya no tiene se borra (RF-50)")
        assertEquals(CampoFicha(estado = "si", detalle = "Polen"), e.fichas().single { it.id == "f-123" }.campos["alergias"])
    }

    @Test
    fun el_item_local_pendiente_no_se_pisa_y_toma_el_numero_de_la_web() = conEscena(
        respuesta(conMarca = true),
        preparar = { db ->
            db.fichasAntecedentesQueries.upsertFichaAntecedente(
                FichaAntecedente("f-local", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-abierta", "88", "", 3, provisorio = true,
                    origen = FichaAntecedente.ORIGEN_APP, campos = mapOf("qx" to CampoFicha(estado = "si", detalle = "Hernia")), tocados = setOf("qx"))
                    .toRow(1, dirty = true),
            )
        },
    ) { e ->
        e.leer()
        val local = e.fichas().single { it.consultaId == "c-abierta" && it.categoria == FichaAntecedente.PERSONALES }
        assertEquals("f-local", local.id)
        assertEquals(CampoFicha(estado = "si", detalle = "Hernia"), local.campos["qx"], "lo cargado no se pisa (RF-48)")
        assertEquals("124", local.remotoId)
        assertEquals(2, local.numero)
        assertEquals(false, local.provisorio)
        assertEquals(listOf("f-local"), e.sucias(), "sigue pendiente")
    }

    @Test
    fun el_item_vacio_se_va_si_la_web_ya_tiene_uno_para_esa_consulta_y_si_no_se_queda() {
        val vacio = FichaAntecedente("f-vacio", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-abierta", "88", "", 3, provisorio = true, origen = FichaAntecedente.ORIGEN_APP)
        val preparar: suspend (Salud360Db) -> Unit = { db -> db.fichasAntecedentesQueries.upsertFichaAntecedente(vacio.toRow(1, dirty = false)) }
        conEscena(respuesta(conMarca = true), preparar) { e ->
            e.leer()
            assertNull(e.fichas().firstOrNull { it.id == "f-vacio" }, "RF-32")
            assertEquals("124", e.fichas().single { it.consultaId == "c-abierta" && it.categoria == FichaAntecedente.PERSONALES }.remotoId)
        }
        val sinElDeEsta = bloqueCompleto.replace(item(124, 2, 88, true, """"qx": ${casilla("no")}"""), item(125, 2, 76, false))
        conEscena(respuesta(conMarca = true, antecedentes = sinElDeEsta), preparar) { e ->
            e.leer()
            assertNotNull(e.fichas().firstOrNull { it.id == "f-vacio" }, "RF-34")
        }
    }

    @Test
    fun un_bloque_roto_no_toca_la_copia_lo_dice_y_lo_demas_de_la_consulta_sigue() = conEscena(
        respuesta(conMarca = true, antecedentes = """"antecedentes": {"version": 2, "topes": {}}""", secciones = """"motivo_consulta": {"texto": "Control"}"""),
        preparar = { db ->
            db.fichasAntecedentesQueries.upsertFichaAntecedente(
                FichaAntecedente("f-123", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-cerrada", "77", "123", 1, origen = FichaAntecedente.ORIGEN_WEB).toRow(1, dirty = false),
            )
        },
    ) { e ->
        e.leer()
        assertEquals(listOf("f-123"), e.fichas().map { it.id }, "lo último leído queda (RF-43)")
        assertNotNull(e.backend.errorDeAntecedentes("c-abierta"))
        assertEquals(listOf("motivo_consulta"), e.db.historiaClinicaQueries.valoresDeConsulta("c-abierta").lista { it.toModel() }.map { it.seccion })
    }

    // ---------------------------------------------------------------- transición de lo pendiente de la versión anterior

    @Test
    fun lo_pendiente_viejo_pasa_al_item_a_la_ficha_propia_o_a_los_avisos() = conEscena(
        respuesta(conMarca = true),
        preparar = { db ->
            val hq = db.historiaClinicaQueries
            // Pendientes de la versión anterior: personales de la consulta abierta (que tiene ítem en la web), familiares y uno de una cerrada.
            hq.upsertAntecedente(Antecedente("a-qx", paciente, "pediatria", "personales", "qx", false, "Hernia", "c-abierta").toRow(1, dirty = true))
            hq.upsertAntecedente(Antecedente("a-hta", paciente, "pediatria", "familiares", "dbt", true, "Tío", "c-abierta").toRow(1, dirty = true))
            hq.upsertAntecedente(Antecedente("a-viejo", paciente, "pediatria", "personales", "otro", true, "Asma", "c-cerrada").toRow(1, dirty = true))
            hq.upsertAntecedente(Antecedente("a-clinica", paciente, "clinica", "personales", "alergias", true, "x", null).toRow(1, dirty = true))
        },
    ) { e ->
        e.leer()
        val item = e.fichas().single { it.consultaId == "c-abierta" && it.categoria == FichaAntecedente.PERSONALES }
        assertEquals(CampoFicha(estado = "sin_cargar", detalle = ""), item.campos["qx"], "el «no» viejo se manda «sin cargar»")
        assertTrue("qx" in item.tocados)
        val propia = e.fichas().single { it.rol == FichaAntecedente.ROL_PROPIA }
        assertEquals(FichaAntecedente.ORIGEN_APP, propia.origen)
        assertEquals(CampoFicha(estado = "si", detalle = "Tío"), propia.campos["dbt"])
        assertEquals(CampoFicha(estado = "si", detalle = "Abuela"), propia.campos["hta"], "la propia nace como copia de la vigente")
        assertEquals(setOf("dbt"), propia.tocados)
        assertEquals(setOf(item.id, propia.id), e.sucias().toSet())
        assertEquals(
            setOf("Cirugías (Qx): Hernia" to AvisoParaCopiar.DETALLE_DE_NO, "Otro: Sí, Asma" to AvisoParaCopiar.PENDIENTE_ANTERIOR),
            e.avisos().map { it.texto to it.origen }.toSet(),
        )
        assertEquals(listOf("a-clinica"), e.antecedentesSucios(), "lo de pediatría deja de estar pendiente; lo de otras HC no se toca")
    }

    @Test
    fun personales_viejo_de_una_consulta_sin_item_queda_esperando_el_nuevo_item() = conEscena(
        respuesta(conMarca = true, antecedentes = bloqueCompleto.replace(item(124, 2, 88, true, """"qx": ${casilla("no")}"""), item(125, 2, 76, false))),
        preparar = { db ->
            db.historiaClinicaQueries.upsertAntecedente(Antecedente("a-qx", paciente, "pediatria", "personales", "qx", true, "Hernia", "c-abierta").toRow(1, dirty = true))
        },
    ) { e ->
        e.leer()
        assertEquals(listOf("a-qx"), e.antecedentesSucios(), "sigue pendiente (RF-52)")
        assertNull(e.fichas().firstOrNull { it.consultaId == "c-abierta" && it.categoria == FichaAntecedente.PERSONALES }, "no se crea el ítem solo")
    }

    // ---------------------------------------------------------------- sin la marca (servidor viejo)

    @Test
    fun sin_la_marca_se_guarda_solo_lo_de_esa_consulta_sin_mezclar_ni_borrar() = conEscena(
        respuesta(conMarca = false, secciones = """"antecedentes_personales": {"alergias": "1|Polen", "qx": "0|"}, "antecedentes_familiares": {"hta": "1|Abuela", "nota": "1|Nota"}"""),
        preparar = { db ->
            db.fichasAntecedentesQueries.upsertFichaAntecedente(
                FichaAntecedente("f-123", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-cerrada", "77", "123", 1, origen = FichaAntecedente.ORIGEN_WEB).toRow(1, dirty = false),
            )
            db.historiaClinicaQueries.upsertAntecedente(Antecedente("a-hoy", paciente, "pediatria", "personales", "otro", true, "De antes", "c-cerrada").toRow(1, dirty = false))
            db.historiaClinicaQueries.upsertAntecedente(Antecedente("a-sucio", paciente, "pediatria", "personales", "qx", true, "x", "c-abierta").toRow(1, dirty = true))
        },
    ) { e ->
        e.leer()
        assertEquals(VersionServidor.VIEJO, e.backend.versionDelServidor())
        assertEquals("VIEJO", e.almacen.valores[claveDeVersion("${e.url}/api/salud360/")])
        // La copia de antes queda (RF-56) y lo de esta consulta se guarda aparte, tal como vino.
        assertNotNull(e.fichas().firstOrNull { it.id == "f-123" })
        val leidas = e.fichas().filter { it.rol == FichaAntecedente.ROL_LEIDA_SERVIDOR_VIEJO }
        assertEquals(setOf(FichaAntecedente.PERSONALES, FichaAntecedente.FAMILIARES), leidas.map { it.categoria }.toSet())
        val personales = leidas.single { it.categoria == FichaAntecedente.PERSONALES }
        assertEquals("c-abierta", personales.consultaId)
        assertEquals(CampoFicha(estado = "si", detalle = "Polen"), personales.campos["alergias"])
        assertEquals(CampoFicha(estado = "no", detalle = ""), personales.campos["qx"])
        assertEquals(CampoFicha(texto = "Nota"), leidas.single { it.categoria == FichaAntecedente.FAMILIARES }.campos["nota"])
        // `antecedente` no se mezcla con lo leído y lo pendiente sigue pendiente (no hay transición con el servidor viejo).
        assertEquals(listOf("a-hoy", "a-sucio"), e.antecedentes().map { it.id }.sorted())
        assertEquals("De antes", e.antecedentes().single { it.id == "a-hoy" }.detalle)
        assertEquals(listOf("a-sucio"), e.antecedentesSucios())
        assertEquals(emptyList(), e.sucias())
    }

    @Test
    fun la_version_cambia_de_actualizado_a_viejo_si_la_marca_desaparece() {
        conEscena(respuesta(conMarca = false)) { e ->
            e.almacen.guardar(claveDeVersion("${e.url}/api/salud360/"), "ACTUALIZADO")
            assertEquals(VersionServidor.ACTUALIZADO, e.backend.versionDelServidor())
            assertTrue(!e.backend.versionVerificadaEnLaSesion())
            e.leer()
            assertEquals(VersionServidor.VIEJO, e.backend.versionDelServidor())
        }
    }

    @Test
    fun las_internaciones_sin_item_id_de_un_servidor_viejo_no_llevan_item() = conEscena(
        respuesta(conMarca = false, registros = """[{"id": "900", "tipo": "internacion", "campos": {"motivo": "M", "lugar": "", "duracion": "", "indicacion_alta": ""}}]"""),
    ) { e ->
        e.leer()
        val r: RegistroClinico = e.db.historiaClinicaQueries.registrosDePacienteTodos(paciente, "pediatria").lista { it.toModel() }.single()
        assertNull(r.campos["_item"])
        assertNull(r.campos["_item_remoto"])
    }

    @Test
    fun al_leer_se_descarta_el_item_vacio_de_una_consulta_que_dejo_de_enviarse() {
        val sinElDeEsta = bloqueCompleto.replace(item(124, 2, 88, true, """"qx": ${casilla("no")}"""), item(125, 2, 76, false))
        fun vacio(id: String, consulta: String) =
            FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, consulta, "", "", 3, provisorio = true, origen = FichaAntecedente.ORIGEN_APP)
        conEscena(respuesta(conMarca = true, antecedentes = sinElDeEsta), sesion = "m-1", preparar = { db ->
            db.historiaClinicaQueries.upsertConsulta(Consulta("c-otro", paciente, "m-2", "pediatria", "control", LocalDate(2026, 12, 28), EstadoConsulta.ABIERTA).toRow(1, dirty = false))
            listOf(vacio("f-vacio", "c-abierta"), vacio("f-otro", "c-otro"), vacio("f-cerrada", "c-cerrada")).forEach {
                db.fichasAntecedentesQueries.upsertFichaAntecedente(it.toRow(1, dirty = false))
            }
        }) { e ->
            e.leer()
            val ids = e.fichas().map { it.id }
            assertTrue("f-vacio" in ids, "la abierta del médico de la sesión lo conserva (RF-34)")
            assertFalse("f-otro" in ids, "la de otro médico ya no se envía desde esta sesión: $ids")
            assertFalse("f-cerrada" in ids, "cerrada: $ids")
        }
    }
}
