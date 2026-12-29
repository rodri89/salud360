package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.pediatria.AVISO_SERVIDOR_VIEJO
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.data.pediatria.claveDeVersion
import com.salud360.core.data.pediatria.fichaFamiliaresAMostrar
import com.salud360.core.data.pediatria.noSeEnvioALaWeb
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.SeccionValor
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T13: el envío de los antecedentes de pediatría por el envío diferido (`HcApiSync`) con `HcPediatriaBackend` reales
 * contra un servidor falso en `127.0.0.1`: `PUT consultas/{id}/antecedentes` con el formato nuevo y solo lo tocado, la versión
 * averiguada antes de mandar, el orden con el cierre, `no_guardados`, los 503 y el 404 del servidor viejo, `vigente: false`, las
 * internaciones con `item_id` y la transición de lo pendiente viejo. Respuestas inventadas.
 */
class HcPediatriaAntecedentesEnvioTest {

    private val paciente = "p-1"

    private data class Pedido(val metodo: String, val ruta: String, val cuerpo: String) {
        val json: JsonObject get() = Json.parseToJsonElement(cuerpo).jsonObject
    }

    private class Respuesta(val status: Int, val cuerpo: String)

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private inner class Escena(
        val db: Salud360Db, val backend: HcPediatriaBackend, val sync: HcApiSync, val almacen: Almacen, val url: String,
        val pedidos: MutableList<Pedido>, val respuestas: MutableMap<String, Respuesta>,
    ) {
        val q get() = db.fichasAntecedentesQueries
        fun ficha(id: String): FichaAntecedente? = runBlocking { q.fichaPorId(id).uno { it.toModel() } }
        fun sucia(id: String): Boolean = runBlocking { q.fichasDirty().lista { it.id } }.contains(id)
        fun rutas(): List<String> = pedidos.map { "${it.metodo} ${it.ruta.substringAfter("/api/salud360/")}" }
        fun pedido(ruta: String): Pedido? = pedidos.lastOrNull { "${it.metodo} ${it.ruta.substringAfter("/api/salud360/")}" == ruta }
        fun responder(ruta: String, status: Int, cuerpo: String) { respuestas[ruta] = Respuesta(status, cuerpo) }
        fun consultaSucia(): Boolean = runBlocking { db.historiaClinicaQueries.consultasDirty().lista { it.id } }.contains("c-1")
        fun marcarVersion(v: VersionServidor) { almacen.guardar(claveDeVersion("$url/api/salud360/"), v.name) }
        suspend fun enviar() = sync.enviarYa("c-1")
    }

    private fun lectura(conMarca: Boolean, personales: String = "[]", familiares: String = """{"vigente": null, "propia": null}""") =
        """{"ok": true, ${if (conMarca) "\"version_antecedentes\": 2," else ""} "consulta": {"id": 88}, "secciones": {}, "examen_fisico": null,
            "registros": [] ${if (conMarca) ""","antecedentes": {"version": 2, "personales": $personales, "familiares": $familiares, "topes": {}}""" else ""}}"""

    private fun conEscena(
        estado: EstadoConsulta = EstadoConsulta.ABIERTA,
        consultaSucia: Boolean = false,
        preparar: suspend (Salud360Db) -> Unit = {},
        bloque: suspend (Escena) -> Unit,
    ) {
        val archivo = File.createTempFile("salud360-antecedentes-envio", ".db").also { it.delete(); it.deleteOnExit() }
        val pedidos = CopyOnWriteArrayList<Pedido>()
        val respuestas = mutableMapOf(
            "GET consultas/88" to Respuesta(200, lectura(conMarca = true)),
            "PUT consultas/88/secciones" to Respuesta(200, """{"ok": true, "guardadas": [], "desconocidas": [], "version_antecedentes": 2}"""),
            "PUT consultas/88/registros" to Respuesta(200, """{"ok": true, "ids": {}, "desconocidos": []}"""),
            "POST consultas/88/cerrar" to Respuesta(200, """{"ok": true, "consulta": {"id": 88}}"""),
        )
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.executor = Executors.newCachedThreadPool { r -> Thread(r).also { it.isDaemon = true } }
        server.createContext("/") { x ->
            val cuerpo = x.requestBody.readBytes().toString(Charsets.UTF_8)
            pedidos += Pedido(x.requestMethod, x.requestURI.path, cuerpo)
            val clave = "${x.requestMethod} ${x.requestURI.path.substringAfter("/api/salud360/")}"
            val r = respuestas[clave] ?: Respuesta(404, """{"ok": false, "mensaje": "No existe", "codigo": "no_encontrado"}""")
            val bytes = r.cuerpo.toByteArray(Charsets.UTF_8)
            x.responseHeaders.add("Content-Type", "application/json")
            x.sendResponseHeaders(r.status, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
        server.start()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                db.historiaClinicaQueries.upsertConsulta(
                    Consulta("c-1", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 29), estado, remotoId = "88").toRow(1, dirty = consultaSucia),
                )
                preparar(db)
                val url = "http://127.0.0.1:${server.address.port}"
                val almacen = Almacen()
                val api = HcApiClient(url, "pediatria").also { it.token = "token-de-prueba" }
                val backend = HcPediatriaBackend(db, api, almacen = almacen, medicoDeLaSesion = { "m-1" })
                val sync = HcApiSync(db, mapOf("pediatria" to backend), null, scope, medicoDeLaSesion = { "m-1" })
                bloque(Escena(db, backend, sync, almacen, url, pedidos, respuestas))
            }
        } finally {
            scope.cancel()
            server.stop(0)
            archivo.delete()
        }
    }

    private suspend fun item(db: Salud360Db, campos: Map<String, CampoFicha>, tocados: Set<String>, remoto: String = "", numero: Int = 9, id: String = "f-item") =
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, "c-1", "88", remoto, numero, provisorio = remoto.isEmpty(),
                origen = FichaAntecedente.ORIGEN_APP, campos = campos, tocados = tocados).toRow(1, dirty = tocados.isNotEmpty()),
        )

    private suspend fun propia(db: Salud360Db, campos: Map<String, CampoFicha>, tocados: Set<String>) =
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente("f-propia", paciente, "pediatria", FichaAntecedente.FAMILIARES, "c-1", "88", "", origen = FichaAntecedente.ORIGEN_APP,
                rol = FichaAntecedente.ROL_PROPIA, campos = campos, tocados = tocados).toRow(1, dirty = true),
        )

    private val alergias = mapOf("alergias" to CampoFicha(estado = "si", detalle = "Polen"))

    // ---------------------------------------------------------------- alta, número y formato (RF-5, RF-29, RF-30, RF-45, RF-57)

    @Test
    fun manda_solo_lo_tocado_toma_el_numero_definitivo_y_limpia_con_la_confirmacion() = conEscena(
        preparar = { db -> item(db, alergias + ("qx" to CampoFicha(estado = "no", detalle = "")), tocados = setOf("alergias")) },
    ) { e ->
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 7}}""")
        assertEquals(false, e.enviar())
        // Versión desconocida: primero la averigua con una lectura de la consulta (RF-57), después manda.
        assertEquals(listOf("GET consultas/88", "PUT consultas/88/antecedentes"), e.rutas())
        assertEquals(
            Json.parseToJsonElement("""{"personales": {"ref": "f-item", "campos": {"alergias": {"estado": "si", "detalle": "Polen"}}}}""").jsonObject,
            e.pedido("PUT consultas/88/antecedentes")!!.json,
            "formato nuevo, solo lo tocado, sin nulos",
        )
        val f = e.ficha("f-item")!!
        assertEquals("124", f.remotoId)
        assertEquals(7, f.numero, "el número definitivo reemplaza al provisorio (9)")
        assertFalse(f.provisorio)
        assertEquals(emptySet(), f.tocados)
        assertFalse(e.sucia("f-item"), "tocados y dirty se limpian juntos, con la confirmación")
    }

    @Test
    fun con_la_version_ya_verificada_en_la_sesion_no_vuelve_a_leer() = conEscena(
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 7}}""")
        e.backend.traerConsulta("c-1", "88")
        e.pedidos.clear()
        e.enviar()
        assertEquals(listOf("PUT consultas/88/antecedentes"), e.rutas())
    }

    @Test
    fun el_autoguardado_no_manda_nada_hasta_la_espera_del_envio_diferido() = conEscena(
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.sync.marcarSucia("c-1", esperaMs = 60_000)
        assertEquals(emptyList(), e.rutas(), "RF-45")
    }

    // ---------------------------------------------------------------- no_guardados y familiares (RF-13, RF-42)

    @Test
    fun lo_no_guardado_sigue_pendiente_con_aviso_y_lo_demas_se_limpia() = conEscena(
        preparar = { db -> propia(db, mapOf("hta" to CampoFicha(estado = "si", detalle = "Abuela"), "nota" to CampoFicha(texto = "Nota larga")), setOf("hta", "nota")) },
    ) { e ->
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": ["familiares.nota"], "familiares": {"id": "456", "vigente": true}}""")
        assertEquals(true, e.enviar(), "la consulta queda con algo sin enviar")
        val p = e.ficha("f-propia")!!
        assertEquals("456", p.remotoId)
        assertEquals(setOf("nota"), p.tocados)
        assertTrue(e.sucia("f-propia"))
        assertTrue(e.sync.avisosDeAntecedentes.value["c-1"]!!.contains("no se guardaron"))
        assertEquals(
            Json.parseToJsonElement("""{"familiares": {"campos": {"hta": {"estado": "si", "detalle": "Abuela"}}, "nota": {"texto": "Nota larga"}}}""").jsonObject,
            e.pedido("PUT consultas/88/antecedentes")!!.json,
        )
    }

    @Test
    fun si_la_web_dice_que_la_propia_no_es_la_vigente_familiares_queda_con_el_aviso() = conEscena(
        preparar = { db ->
            propia(db, mapOf("hta" to CampoFicha(estado = "si", detalle = "Abuela")), setOf("hta"))
            db.fichasAntecedentesQueries.upsertFichaAntecedente(
                FichaAntecedente("f-vig", paciente, "pediatria", FichaAntecedente.FAMILIARES, null, "90", "500", origen = FichaAntecedente.ORIGEN_WEB,
                    rol = FichaAntecedente.ROL_VIGENTE).toRow(1, dirty = false),
            )
        },
    ) { e ->
        e.marcarVersion(VersionServidor.ACTUALIZADO)
        e.backend.traerConsulta("c-1", "88").let { } // verificada en la sesión; la lectura no trae fichas: la vigente local se va
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "familiares": {"id": "456", "vigente": false}}""")
        e.enviar()
        val p = e.ficha("f-propia")!!
        assertEquals("456", p.remotoId)
        assertFalse(e.sucia("f-propia"))
        val vigente = FichaAntecedente("f-v", paciente, "pediatria", FichaAntecedente.FAMILIARES, null, "", "500", origen = FichaAntecedente.ORIGEN_WEB, rol = FichaAntecedente.ROL_VIGENTE)
        assertTrue(fichaFamiliaresAMostrar(vigente, p).propiaNoVigente, "RF-13: se muestra con el aviso de RF-12")
    }

    // ---------------------------------------------------------------- reintentos y servidor viejo (RF-46, RF-56, D18)

    @Test
    fun un_404_de_consulta_no_encontrada_no_vuelve_viejo_al_servidor() = conEscena(
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.marcarVersion(VersionServidor.ACTUALIZADO)
        e.backend.traerConsulta("c-1", "88")
        e.responder("PUT consultas/88/antecedentes", 404, """{"ok": false, "mensaje": "Consulta no encontrada.", "codigo": "no_encontrado"}""")
        assertEquals(true, e.enviar())
        assertEquals(VersionServidor.ACTUALIZADO, e.backend.versionDelServidor())
        assertTrue(e.sucia("f-item"))
    }

    @Test
    fun un_503_de_ocupado_se_reintenta_sin_limpiar_nada_ni_cerrar() = conEscena(
        estado = EstadoConsulta.CERRADA, consultaSucia = true,
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.marcarVersion(VersionServidor.ACTUALIZADO)
        e.backend.traerConsulta("c-1", "88")
        e.pedidos.clear()
        e.responder("PUT consultas/88/antecedentes", 503, """{"ok": false, "mensaje": "Ocupado", "codigo": "antecedentes_ocupados"}""")
        assertEquals(true, e.enviar())
        assertTrue(e.sucia("f-item"))
        assertTrue(e.consultaSucia(), "el cierre no sale")
        assertNull(e.pedido("POST consultas/88/cerrar"))
        assertEquals(VersionServidor.ACTUALIZADO, e.backend.versionDelServidor())
    }

    @Test
    fun un_503_de_no_disponible_o_un_404_lo_vuelven_viejo_y_al_reintentar_el_cierre_sale() {
        // Un 404 sin código es una ruta que no existe (servidor sin la spec 011); el `404 no_encontrado` es otra cosa (la consulta).
        for ((status, cuerpo) in listOf(
            503 to """{"ok": false, "mensaje": "No", "codigo": "antecedentes_no_disponibles"}""",
            404 to """{"message": ""}""",
        )) {
            conEscena(estado = EstadoConsulta.CERRADA, consultaSucia = true, preparar = { db -> item(db, alergias, tocados = setOf("alergias")) }) { e ->
                e.marcarVersion(VersionServidor.ACTUALIZADO)
                e.backend.traerConsulta("c-1", "88")
                e.responder("PUT consultas/88/antecedentes", status, cuerpo)
                assertEquals(true, e.enviar())
                assertEquals(VersionServidor.VIEJO, e.backend.versionDelServidor(), "$status $cuerpo")
                assertTrue(e.consultaSucia(), "en el primer intento todavía no sale")
                // El reintento: con el servidor viejo, el cierre sale y los antecedentes quedan pendientes con aviso.
                e.pedidos.clear()
                e.enviar()
                assertEquals(listOf("POST consultas/88/cerrar"), e.rutas())
                assertFalse(e.consultaSucia())
                assertTrue(e.sucia("f-item"))
                assertEquals(AVISO_SERVIDOR_VIEJO, e.sync.avisosDeAntecedentes.value["c-1"])
            }
        }
    }

    @Test
    fun con_el_servidor_actualizado_los_antecedentes_van_antes_que_el_cierre_y_si_fallan_el_cierre_espera() = conEscena(
        estado = EstadoConsulta.CERRADA, consultaSucia = true,
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.responder("PUT consultas/88/antecedentes", 500, """{"ok": false, "mensaje": "Error"}""")
        e.enviar()
        assertNull(e.pedido("POST consultas/88/cerrar"), "si los antecedentes fallan, el cierre no sale")
        e.pedidos.clear()
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 7}}""")
        assertEquals(false, e.enviar())
        assertEquals(listOf("PUT consultas/88/antecedentes", "POST consultas/88/cerrar"), e.rutas(), "antecedentes antes que el cierre")
        assertFalse(e.consultaSucia())
    }

    @Test
    fun con_el_servidor_viejo_el_cierre_sale_y_los_antecedentes_y_las_internaciones_quedan_pendientes() = conEscena(
        estado = EstadoConsulta.CERRADA, consultaSucia = true,
        preparar = { db ->
            item(db, alergias, tocados = setOf("alergias"))
            db.historiaClinicaQueries.upsertRegistro(RegistroClinico("r-int", paciente, "c-1", "pediatria", "internacion", campos = mapOf("motivo" to "M", "_item" to "f-item")).toRow(1))
        },
    ) { e ->
        e.responder("GET consultas/88", 200, lectura(conMarca = false))
        e.enviar()
        assertEquals(listOf("GET consultas/88", "POST consultas/88/cerrar"), e.rutas())
        assertTrue(e.sucia("f-item"))
        assertTrue(runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }.contains("r-int"))
        assertEquals(AVISO_SERVIDOR_VIEJO, e.sync.avisosDeAntecedentes.value["c-1"])
    }

    @Test
    fun con_version_desconocida_que_no_se_puede_averiguar_no_se_manda_nada_y_el_cierre_espera() = conEscena(
        estado = EstadoConsulta.CERRADA, consultaSucia = true,
        preparar = { db -> item(db, alergias, tocados = setOf("alergias")) },
    ) { e ->
        e.responder("GET consultas/88", 500, """{"ok": false, "mensaje": "Caído"}""")
        assertEquals(true, e.enviar())
        assertEquals(listOf("GET consultas/88"), e.rutas())
        assertTrue(e.sucia("f-item"))
        assertTrue(e.consultaSucia())
        assertEquals(VersionServidor.DESCONOCIDA, e.backend.versionDelServidor())
    }

    @Test
    fun las_secciones_salen_primero_y_su_respuesta_con_la_marca_ya_dice_la_version() = conEscena(
        preparar = { db ->
            item(db, alergias, tocados = setOf("alergias"))
            db.historiaClinicaQueries.upsertSeccionValor(SeccionValor("c-1", "motivo_consulta", "texto", "Control").toRow(1, dirty = true))
        },
    ) { e ->
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 7}}""")
        assertEquals(false, e.enviar())
        assertEquals(listOf("PUT consultas/88/secciones", "PUT consultas/88/antecedentes"), e.rutas(), "RF-55: el guardado de secciones verifica la versión")
    }

    // ---------------------------------------------------------------- internaciones (RF-37)

    @Test
    fun la_internacion_viaja_con_el_item_id_de_su_item_y_la_rechazada_sigue_pendiente() = conEscena(
        preparar = { db ->
            item(db, alergias, tocados = emptySet(), remoto = "124", numero = 7)
            val hq = db.historiaClinicaQueries
            hq.upsertRegistro(RegistroClinico("r-ok", paciente, "c-1", "pediatria", "internacion", campos = mapOf("motivo" to "Neumonía", "_item" to "f-item", "_item_remoto" to "124")).toRow(1))
            hq.upsertRegistro(RegistroClinico("r-mal", paciente, "c-1", "pediatria", "internacion", campos = mapOf("motivo" to "x".repeat(10), "_item" to "f-item")).toRow(1))
        },
    ) { e ->
        e.responder("GET consultas/88", 200, lectura(conMarca = true, personales = """[{"id": "124", "numero": 7, "consulta_id": "88", "de_esta_consulta": true, "campos": {}}]"""))
        e.responder("PUT consultas/88/registros", 200, """{"ok": true, "ids": {"r-ok": "900"}, "desconocidos": [], "no_guardados": ["r-mal"]}""")
        e.enviar()
        val registros = e.pedido("PUT consultas/88/registros")!!.json["registros"].toString()
        assertTrue(registros.contains("\"item_id\":\"124\""), registros)
        assertFalse(registros.contains("_item"), "los campos internos no viajan")
        val sucios = runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }
        assertEquals(listOf("r-mal"), sucios)
        assertEquals("900", runBlocking { e.db.historiaClinicaQueries.registroPorId("r-ok").uno { it.remoto_id } })
    }

    // ---------------------------------------------------------------- pendientes de la versión anterior (RF-51)

    @Test
    fun lo_pendiente_viejo_viaja_en_el_item_y_ya_no_por_el_formato_viejo() = conEscena(
        preparar = { db ->
            item(db, emptyMap(), tocados = emptySet(), remoto = "124", numero = 7)
            db.historiaClinicaQueries.upsertAntecedente(Antecedente("a-qx", paciente, "pediatria", "personales", "qx", true, "Hernia", "c-1").toRow(1, dirty = true))
            db.historiaClinicaQueries.upsertSeccionValor(SeccionValor("c-1", "motivo_consulta", "texto", "Control").toRow(1, dirty = true))
        },
    ) { e ->
        e.responder("GET consultas/88", 200, lectura(conMarca = true, personales = """[{"id": "124", "numero": 7, "consulta_id": "88", "de_esta_consulta": true, "campos": {}}]"""))
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 7}}""")
        assertEquals(false, e.enviar())
        val secciones = e.pedido("PUT consultas/88/secciones")!!.json["secciones"]!!.jsonObject
        assertEquals(setOf("motivo_consulta"), secciones.keys, "los antecedentes de pediatría ya no van como secciones")
        assertEquals(
            Json.parseToJsonElement("""{"personales": {"ref": "f-item", "campos": {"qx": {"estado": "si", "detalle": "Hernia"}}}}""").jsonObject,
            e.pedido("PUT consultas/88/antecedentes")!!.json,
        )
        assertEquals(emptyList(), runBlocking { e.db.historiaClinicaQueries.antecedentesDirty().lista { it.id } })
        assertFalse(e.sucia("f-item"))
    }

    // ---------------------------------------------------------------- corrección de la validación: internaciones por consulta

    /** Una segunda consulta abierta del mismo paciente (remota 89) con el ítem nuevo de la app y una internación cargada en él. */
    private val dosConsultas: suspend (Salud360Db) -> Unit = { db ->
        val hq = db.historiaClinicaQueries
        hq.upsertConsulta(Consulta("c-2", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 30), EstadoConsulta.ABIERTA, remotoId = "89").toRow(1, dirty = false))
        db.fichasAntecedentesQueries.upsertFichaAntecedente(
            FichaAntecedente("f-2", paciente, "pediatria", FichaAntecedente.PERSONALES, "c-2", "89", "", 9, provisorio = true,
                origen = FichaAntecedente.ORIGEN_APP, campos = mapOf("internaciones" to CampoFicha(estado = "si")), tocados = setOf("internaciones")).toRow(1, dirty = true),
        )
        // Como la guarda la pantalla: del paciente (sin consulta) y colgada del ítem por su id local.
        hq.upsertRegistro(RegistroClinico("r-int", paciente, null, "pediatria", "internacion", campos = mapOf("motivo" to "Neumonía", "_item" to "f-2")).toRow(1))
    }

    private fun Escena.respuestasDe89() {
        responder("GET consultas/89", 200, lectura(conMarca = true).replace("\"id\": 88", "\"id\": 89"))
        responder("PUT consultas/89/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-2", "id": "125", "numero": 9}}""")
        responder("PUT consultas/89/registros", 200, """{"ok": true, "ids": {"r-int": "901"}, "desconocidos": []}""")
    }

    @Test
    fun la_internacion_del_item_nuevo_de_otra_consulta_no_sale_con_la_que_drena_y_despues_sale_con_la_suya() = conEscena(
        preparar = { db ->
            dosConsultas(db)
            db.historiaClinicaQueries.upsertSeccionValor(SeccionValor("c-1", "motivo_consulta", "texto", "Control").toRow(1, dirty = true))
        },
    ) { e ->
        e.respuestasDe89()
        e.enviar() // drena primero c-1
        assertNull(e.pedido("PUT consultas/88/registros"), "la internación no viaja con otra consulta: ${e.rutas()}")
        assertTrue(runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }.contains("r-int"))

        e.pedidos.clear()
        e.sync.enviarYa("c-2")
        val rutas = e.rutas()
        assertTrue(rutas.indexOf("PUT consultas/89/antecedentes") in 0 until rutas.indexOf("PUT consultas/89/registros"), "primero el ítem, después la internación: $rutas")
        val registros = e.pedido("PUT consultas/89/registros")!!.json["registros"].toString()
        assertTrue(registros.contains("\"item_id\":\"125\""), registros)
        assertEquals(emptyList(), runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } })
    }

    @Test
    fun sin_id_del_item_en_la_web_la_internacion_no_sale_nunca_sin_item_id() = conEscena(preparar = dosConsultas) { e ->
        e.respuestasDe89()
        e.responder("PUT consultas/89/antecedentes", 500, """{"ok": false, "mensaje": "Error"}""")
        e.sync.enviarYa("c-2")
        assertNull(e.pedido("PUT consultas/89/registros"), "sin el id del ítem no sale: ${e.rutas()}")
        assertTrue(runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }.contains("r-int"))
    }

    @Test
    fun el_cierre_no_espera_las_internaciones_de_otra_consulta_del_paciente() = conEscena(
        estado = EstadoConsulta.CERRADA, consultaSucia = true, preparar = dosConsultas,
    ) { e ->
        e.respuestasDe89()
        e.enviar()
        assertTrue(e.rutas().contains("POST consultas/88/cerrar"), "RF-46: espera solo lo de esa consulta: ${e.rutas()}")
        assertFalse(e.consultaSucia())
    }

    @Test
    fun la_internacion_vieja_sin_item_espera_al_nuevo_item_y_se_cuelga_de_el() = conEscena(
        preparar = { db ->
            db.historiaClinicaQueries.upsertRegistro(RegistroClinico("r-vieja", paciente, null, "pediatria", "internacion", campos = mapOf("motivo" to "Bronquiolitis")).toRow(1))
        },
    ) { e ->
        e.marcarVersion(VersionServidor.ACTUALIZADO)
        e.backend.transicionarPendientesViejos(paciente)
        assertEquals(mapOf("motivo" to "Bronquiolitis"), registro(e, "r-vieja").campos, "sin ítem: espera (RF-52)")
        item(e.db, emptyMap(), tocados = emptySet())
        e.backend.transicionarPendientesViejos(paciente)
        assertEquals("f-item", registro(e, "r-vieja").campos["_item"], "con el ítem creado se cuelga de él")
        assertTrue(runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }.contains("r-vieja"))
        // El ítem queda en «Internaciones: Sí» y tocado, como cuando la pantalla agrega una (RF-39): deja de estar vacío.
        val conInternacion = e.ficha("f-item")!!
        assertEquals("si", conInternacion.campos["internaciones"]?.estado)
        assertTrue("internaciones" in conInternacion.tocados)
        assertTrue(e.sucia("f-item"))

        // Cerrar la consulta ya no lo descarta como vacío (RF-33, RF-34).
        HcRepository(e.db, mapOf("pediatria" to e.backend)).cerrarConsulta("c-1")
        assertTrue(e.ficha("f-item") != null, "el ítem con la internación no se descarta al cerrar")

        // Y la internación llega a salir: primero el ítem (obtiene su id en la web) y después ella, con ese `item_id`.
        e.responder("PUT consultas/88/antecedentes", 200, """{"ok": true, "version_antecedentes": 2, "no_guardados": [], "personales": {"ref": "f-item", "id": "124", "numero": 9}}""")
        e.responder("PUT consultas/88/registros", 200, """{"ok": true, "ids": {"r-vieja": "902"}, "desconocidos": []}""")
        e.enviar()
        val rutas = e.rutas()
        assertTrue(rutas.indexOf("PUT consultas/88/antecedentes") in 0 until rutas.indexOf("PUT consultas/88/registros"), "primero el ítem: $rutas")
        assertEquals(
            Json.parseToJsonElement("""{"personales": {"ref": "f-item", "campos": {"internaciones": {"estado": "si"}}}}""").jsonObject,
            e.pedido("PUT consultas/88/antecedentes")!!.json,
        )
        val registros = e.pedido("PUT consultas/88/registros")!!.json["registros"].toString()
        assertTrue(registros.contains("\"item_id\":\"124\""), registros)
        assertEquals(emptyList(), runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } })
        assertEquals("902", registro(e, "r-vieja").remotoId)
    }

    @Test
    fun la_internacion_vieja_sin_consulta_que_se_envie_va_al_aviso_para_copiar() = conEscena(
        estado = EstadoConsulta.CERRADA,
        preparar = { db ->
            db.historiaClinicaQueries.upsertRegistro(RegistroClinico("r-vieja", paciente, null, "pediatria", "internacion", campos = mapOf("motivo" to "Bronquiolitis")).toRow(1))
        },
    ) { e ->
        e.marcarVersion(VersionServidor.ACTUALIZADO)
        e.backend.transicionarPendientesViejos(paciente)
        assertFalse(runBlocking { e.db.historiaClinicaQueries.registrosDirty().lista { it.id } }.contains("r-vieja"), "RF-53: deja de estar pendiente")
        assertTrue(noSeEnvioALaWeb(registro(e, "r-vieja")), "en «Otras internaciones» se ve como no enviada")
        val avisos = runBlocking { e.db.fichasAntecedentesQueries.avisosDePaciente(paciente, "pediatria").lista { it.toModel() } }
        assertEquals(listOf("Internación: Motivo: Bronquiolitis"), avisos.map { it.texto })
    }

    private fun registro(e: Escena, id: String): RegistroClinico = runBlocking { e.db.historiaClinicaQueries.registroPorId(id).uno { it.toModel() }!! }
}
