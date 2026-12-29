package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.HcDesarrolloPaciente
import com.salud360.core.data.network.hc.HcValorDesarrollo
import com.salud360.core.data.pediatria.DesarrolloGuardado
import com.salud360.core.data.pediatria.ValorGuardado
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.SeccionValor
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 012, T6: la lectura del desarrollo madurativo en `HcPediatriaBackend` contra un servidor falso en `127.0.0.1`: el
 * bloque `desarrollo_paciente` y las edades van a `DesarrolloGuardado` (nunca `dirty`), un servidor sin el bloque queda
 * como hoy, un bloque roto se informa y no toca lo guardado, las bajas de `desarrollo` (RF-19) solo con una lectura con el
 * bloque y nunca sobre lo pendiente, y dos lecturas cruzadas dejan la que se pidió última (RF-17). También las consultas
 * nuevas de `HistoriaClinica.sq`. Respuestas inventadas.
 */
class HcPediatriaDesarrolloLecturaTest {

    private val paciente = "p-1"
    private val ficha = 55L

    private class Almacen : AlmacenDeTexto {
        val valores = ConcurrentHashMap<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private class Escena(val db: Salud360Db, val backend: HcPediatriaBackend, val guardado: DesarrolloGuardado, val respuestas: MutableMap<String, String>) {
        val hq get() = db.historiaClinicaQueries
        fun desarrollo(consulta: String): Map<String, String> =
            runBlocking { hq.valoresDeSeccion(consulta, "desarrollo").lista { it.campo to it.valor } }.toMap()
        fun sucios(): List<String> = runBlocking { hq.seccionValoresDirty().lista { "${it.consulta_id}|${it.seccion}|${it.campo}" } }
    }

    private fun bloque(vararg valores: Pair<String, String>, tramos: String = """{"88": 9}""") =
        """"desarrollo_paciente": {"version": 1, "valores": {${valores.joinToString(", ") { (k, v) -> "\"$k\": $v" }}}, "tramos": $tramos}"""

    private fun respuesta(id: Int = 88, edad: Int = 9, desarrollo: String = """"dm_93": "1"""", extra: String = "") = """
        {"ok": true,
         "consulta": {"id": $id, "paciente_id": $ficha, "medico_id": 9, "tipo": "control", "estado": "ABIERTA", "edad_meses": $edad},
         "secciones": {"desarrollo": {$desarrollo}},
         "examen_fisico": null, "registros": [], "fotos": []
         ${if (extra.isEmpty()) "" else ", $extra"}}
    """

    private fun conEscena(retener: CountDownLatch? = null, entro: CountDownLatch? = null, preparar: suspend (Salud360Db) -> Unit = {}, bloque: suspend (Escena) -> Unit) {
        val archivo = File.createTempFile("salud360-desarrollo-lectura", ".db").also { it.delete(); it.deleteOnExit() }
        val respuestas = ConcurrentHashMap<String, String>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.executor = Executors.newCachedThreadPool { r -> Thread(r).also { it.isDaemon = true } }
        server.createContext("/") { x ->
            x.requestBody.readBytes()
            val ruta = x.requestURI.path.substringAfter("/api/salud360/")
            // La lectura de la 88 se retiene hasta que se suelte, para cruzar dos lecturas sin depender de tiempos.
            if (ruta == "consultas/88" && retener != null) { entro?.countDown(); retener.await(10, TimeUnit.SECONDS) }
            val cuerpo = respuestas[ruta] ?: """{"ok": false, "mensaje": "No existe", "codigo": "no_encontrado"}"""
            val bytes = cuerpo.toByteArray(Charsets.UTF_8)
            x.responseHeaders.add("Content-Type", "application/json")
            x.sendResponseHeaders(if (respuestas.containsKey(ruta)) 200 else 404, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                db.pacientesQueries.upsertPaciente(Paciente(paciente, dni = "99012020", nombre = "Prueba", apellido = "T012").toRow(1, dirty = false))
                db.pacientesQueries.upsertPacienteExtra(PacienteExtra(paciente, "pediatria", HcPediatriaBackend.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(1, dirty = false))
                val hq = db.historiaClinicaQueries
                hq.upsertConsulta(Consulta("c-88", paciente, "m-1", "pediatria", "control", LocalDate(2026, 3, 20), EstadoConsulta.ABIERTA, remotoId = "88").toRow(1, dirty = false))
                hq.upsertConsulta(Consulta("c-90", paciente, "m-1", "pediatria", "control", LocalDate(2026, 6, 20), EstadoConsulta.CERRADA, remotoId = "90").toRow(1, dirty = false))
                preparar(db)
                val url = "http://127.0.0.1:${server.address.port}"
                val guardado = DesarrolloGuardado(Almacen(), url)
                val api = HcApiClient(url, "pediatria").also { it.token = "token-de-prueba" }
                bloque(Escena(db, HcPediatriaBackend(db, api, desarrollo = guardado), guardado, respuestas))
            }
        } finally {
            server.stop(0)
            archivo.delete()
        }
    }

    private suspend fun valorLocal(db: Salud360Db, consulta: String, campo: String, valor: String, dirty: Boolean) =
        db.historiaClinicaQueries.upsertSeccionValor(SeccionValor(consulta, "desarrollo", campo, valor).toRow(1, dirty = dirty))

    // ------------------------------------------------------------------ bloque y edades (RF-16, RF-17, RF-18)

    @Test
    fun con_bloque_lo_guarda_con_la_edad_y_nada_queda_pendiente() = conEscena { e ->
        e.respuestas["consultas/88"] = respuesta(extra = bloque("dm_93" to """{"valor": "1", "consulta_id": "88", "fecha": "2026-03-20"}""",
            "dm_70" to """{"valor": "0", "consulta_id": "80", "fecha": "2025-12-20"}"""))
        e.backend.traerConsulta("c-88", "88")
        val r = e.guardado.leer(ficha)!!
        assertTrue(r.conBloque)
        assertEquals(ValorGuardado("0", "80", "2025-12-20"), r.valores["dm_70"])
        assertEquals(mapOf("88" to 9), r.tramos)
        assertEquals(mapOf("88" to 9), r.edades)
        assertEquals(9, e.guardado.tramoWebDe(ficha, "88"), "el tramo de la consulta sale del bloque con su id remoto")
        assertNull(e.guardado.tramoWebDe(ficha, "90"))
        assertEquals(mapOf("dm_93" to "1"), e.desarrollo("c-88"))
        assertEquals(emptyList(), e.sucios(), "RF-18: lo leído no queda pendiente")
        assertNull(e.backend.errorDeDesarrollo("c-88"))
    }

    @Test
    fun sin_bloque_como_hoy_y_sin_bajas() = conEscena(preparar = { db -> valorLocal(db, "c-88", "dm_70", "1", dirty = false) }) { e ->
        e.respuestas["consultas/88"] = respuesta()
        e.backend.traerConsulta("c-88", "88")
        assertFalse(e.guardado.leer(ficha)?.conBloque ?: false, "RF-21: sin bloque")
        assertEquals(mapOf("dm_70" to "1", "dm_93" to "1"), e.desarrollo("c-88"), "sin el bloque no se quita nada (como hoy)")
        assertNull(e.backend.errorDeDesarrollo("c-88"))
    }

    @Test
    fun un_bloque_roto_se_informa_no_toca_lo_guardado_ni_borra_y_lo_demas_se_aplica() = conEscena(
        preparar = { db -> valorLocal(db, "c-88", "dm_70", "1", dirty = false) },
    ) { e ->
        e.guardado.guardarBloque(ficha, e.guardado.numeroDePedido(), HcDesarrolloPaciente(1, mapOf("dm_70" to HcValorDesarrollo("1", "80", "2025-12-20")), emptyMap()))
        e.respuestas["consultas/88"] = respuesta(extra = """"desarrollo_paciente": "no es un objeto"""")
        e.backend.traerConsulta("c-88", "88")
        assertNotNull(e.backend.errorDeDesarrollo("c-88"), "RF-22")
        assertEquals(setOf("dm_70"), e.guardado.leer(ficha)!!.valores.keys, "queda el último bloque guardado")
        assertEquals(mapOf("dm_70" to "1", "dm_93" to "1"), e.desarrollo("c-88"), "sin lectura correcta del bloque no hay bajas; lo demás se aplica")
        // Una lectura buena después limpia el error.
        e.respuestas["consultas/88"] = respuesta(extra = bloque())
        e.backend.traerConsulta("c-88", "88")
        assertNull(e.backend.errorDeDesarrollo("c-88"))
    }

    // ------------------------------------------------------------------ bajas (RF-19)

    @Test
    fun la_web_ya_no_tiene_un_hito_ni_la_observacion_se_quitan_de_la_copia() = conEscena(preparar = { db ->
        valorLocal(db, "c-88", "dm_70", "1", dirty = false)
        valorLocal(db, "c-88", "observacion", "Vieja", dirty = false)
        valorLocal(db, "c-90", "dm_70", "1", dirty = false) // otra consulta: no se toca
    }) { e ->
        e.respuestas["consultas/88"] = respuesta(extra = bloque())
        e.backend.traerConsulta("c-88", "88")
        assertEquals(mapOf("dm_93" to "1"), e.desarrollo("c-88"))
        assertEquals(mapOf("dm_70" to "1"), e.desarrollo("c-90"))
        assertEquals(emptyList(), e.sucios(), "quitar lo dado de baja tampoco deja nada pendiente")
    }

    @Test
    fun un_hito_pendiente_no_se_borra_ni_se_pisa() = conEscena(preparar = { db ->
        valorLocal(db, "c-88", "dm_71", "1", dirty = true)  // cargado acá y sin enviar: la web todavía no lo tiene
        valorLocal(db, "c-88", "dm_93", "0", dirty = true)  // cambiado acá y sin enviar: la web trae el viejo
    }) { e ->
        e.respuestas["consultas/88"] = respuesta(extra = bloque())
        e.backend.traerConsulta("c-88", "88")
        assertEquals(mapOf("dm_71" to "1", "dm_93" to "0"), e.desarrollo("c-88"))
        assertEquals(setOf("c-88|desarrollo|dm_71", "c-88|desarrollo|dm_93"), e.sucios().toSet())
    }

    @Test
    fun sin_desarrollo_en_la_respuesta_y_con_bloque_se_quita_todo_lo_no_pendiente_de_esa_consulta() = conEscena(preparar = { db ->
        valorLocal(db, "c-88", "dm_70", "1", dirty = false)
        valorLocal(db, "c-88", "dm_71", "1", dirty = true)
    }) { e ->
        e.respuestas["consultas/88"] = """{"ok": true, "consulta": {"id": 88, "paciente_id": $ficha, "medico_id": 9, "edad_meses": 9},
            "secciones": {}, "examen_fisico": null, "registros": [], "fotos": [], ${bloque()}}"""
        e.backend.traerConsulta("c-88", "88")
        assertEquals(mapOf("dm_71" to "1"), e.desarrollo("c-88"))
    }

    // ------------------------------------------------------------------ dos lecturas cruzadas (RF-17)

    @Test
    fun dos_lecturas_cruzadas_queda_la_que_se_pidio_ultima() {
        val retener = CountDownLatch(1)
        val entro = CountDownLatch(1)
        conEscena(retener, entro) { e ->
            e.respuestas["consultas/88"] = respuesta(extra = bloque("dm_70" to """{"valor": "1", "consulta_id": "88", "fecha": "2026-03-20"}"""))
            e.respuestas["consultas/90"] = respuesta(id = 90, extra = bloque("dm_105" to """{"valor": "1", "consulta_id": "90", "fecha": "2026-06-20"}"""))
            withContext(Dispatchers.IO) {
                val primera = async { e.backend.traerConsulta("c-88", "88") } // se pide primero y la respuesta llega última
                assertTrue(entro.await(10, TimeUnit.SECONDS))
                e.backend.traerConsulta("c-90", "90")
                retener.countDown()
                primera.await()
            }
            assertEquals(setOf("dm_105"), e.guardado.leer(ficha)!!.valores.keys, "queda la de la lectura pedida última")
        }
    }

    // ------------------------------------------------------------------ edades de la lista (RF-12)

    @Test
    fun la_lista_de_consultas_guarda_la_edad_de_cada_una() = conEscena { e ->
        e.respuestas["consultas"] = """{"ok": true, "consultas": [
            {"id": 88, "paciente_id": $ficha, "medico_id": 9, "fecha": "2026-03-20", "estado": "ABIERTA", "edad_meses": 9},
            {"id": 90, "paciente_id": $ficha, "medico_id": 9, "fecha": "2026-06-20", "estado": "CERRADA", "edad_meses": -2},
            {"id": 91, "paciente_id": $ficha, "medico_id": 9, "fecha": "2026-07-20", "estado": "CERRADA"}]}"""
        e.backend.traerConsultas(paciente, "m-1")
        val r = e.guardado.leer(ficha)!!
        assertEquals(mapOf("88" to 9, "90" to -2), r.edades, "la que no informa edad no se guarda")
        assertFalse(r.conBloque)
        assertEquals(emptyList(), e.sucios())
    }

    // ------------------------------------------------------------------ consultas nuevas de `HistoriaClinica.sq`

    @Test
    fun los_pendientes_de_otras_consultas_van_del_mas_nuevo_al_mas_viejo_y_sin_la_que_se_mira() = conEscena(preparar = { db ->
        val hq = db.historiaClinicaQueries
        hq.upsertConsulta(Consulta("c-nueva", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 29), EstadoConsulta.ABIERTA).toRow(1, dirty = true))
        hq.upsertConsulta(Consulta("c-anulada", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 30), EstadoConsulta.ANULADA).toRow(1, dirty = true))
        valorLocal(db, "c-88", "dm_70", "1", dirty = true)
        valorLocal(db, "c-90", "dm_71", "0", dirty = true)
        valorLocal(db, "c-90", "dm_75", "1", dirty = false)       // ya enviado: no es pendiente
        valorLocal(db, "c-nueva", "dm_93", "1", dirty = true)
        valorLocal(db, "c-anulada", "dm_94", "1", dirty = true)   // consulta anulada: no cuenta
        hq.upsertSeccionValor(SeccionValor("c-90", "alimentacion", "pecho", "1|").toRow(1, dirty = true)) // otra sección
    }) { e ->
        val filas = e.hq.pendientesDeSeccionDePaciente(paciente, "pediatria", "desarrollo", "c-88").lista { it }
        assertEquals(listOf("c-nueva" to "dm_93", "c-90" to "dm_71"), filas.map { it.consulta_id to it.campo })
        assertEquals(listOf("", "90"), filas.map { it.remoto_id })
        assertEquals(listOf("2026-12-29", "2026-06-20"), filas.map { it.fecha })
        val previos = e.hq.ultimosValoresDeSeccionConFecha(paciente, "pediatria", "desarrollo", "c-88").lista { it }
        assertEquals(listOf("dm_93", "dm_71", "dm_75"), previos.map { it.campo }, "como `ultimosValoresDeSeccion`, más fecha y consulta")
        assertEquals("c-90", previos.last().consulta_id)
    }
}
