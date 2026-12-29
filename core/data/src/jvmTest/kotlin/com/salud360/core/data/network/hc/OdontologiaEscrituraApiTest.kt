package com.salud360.core.data.network.hc

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.MOTIVO_ARCHIVO_MUY_GRANDE
import com.salud360.core.data.odontologia.MOTIVO_FUERA_DE_CARTERA
import com.salud360.core.data.odontologia.MOTIVO_LICENCIA_VENCIDA
import com.salud360.core.data.odontologia.MOTIVO_WEB_SIN_ESCRITURA
import com.salud360.core.data.odontologia.MontoAEnviar
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.clasificarErrorOdontologia
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * El cliente de la escritura de odontología (spec 104, T14, RF-10, RF-20 a RF-27) contra un servidor local de la JVM que
 * contesta como el Laravel de odontología (`md/API_SALUD360_ODONTOLOGIA.md`, sección «Escritura del médico») y anota cada
 * pedido: método, ruta, la clave de envío en `X-Salud360-Clave`, el cuerpo JSON o multipart, y cada error como
 * [TobbException] que [clasificarErrorOdontologia] entiende. Datos inventados.
 */
class OdontologiaEscrituraApiTest {

    private class Pedido(val metodo: String, val ruta: String, val clave: String?, val tipo: String?, val cuerpo: ByteArray) {
        val texto get() = cuerpo.toString(Charsets.UTF_8)
        val json: JsonObject get() = Json.parseToJsonElement(texto).jsonObject
    }

    private fun conServidor(estado: Int = 200, respuesta: String, bloque: suspend (OdontologiaEscrituraApi, List<Pedido>) -> Unit) {
        val pedidos = CopyOnWriteArrayList<Pedido>()
        val servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/") { x ->
            pedidos.add(Pedido(x.requestMethod, x.requestURI.path, x.requestHeaders.getFirst("X-Salud360-Clave"), x.requestHeaders.getFirst("Content-Type"), x.requestBody.readBytes()))
            val cuerpo = respuesta.toByteArray(Charsets.UTF_8)
            x.responseHeaders.add("Content-Type", if (respuesta.startsWith("{")) "application/json" else "text/html")
            x.sendResponseHeaders(estado, cuerpo.size.toLong())
            x.responseBody.use { it.write(cuerpo) }
        }
        servidor.start()
        try {
            val cliente = HcApiClient("http://127.0.0.1:${servidor.address.port}/odontologia/public/index.php", "odontologia").apply { token = "token-de-prueba-1" }
            runBlocking { bloque(OdontologiaEscrituraApiRemota(cliente), pedidos) }
        } finally {
            servidor.stop(0)
        }
    }

    private val base = "/odontologia/public/index.php/api/salud360/"
    private val trabajo = """{"id":32,"fecha":"2026-11-10","trabajo_realizado":"A","debe":"1000.00","haber":"0.00","saldo":"1500.25","consulta_id":37,"created_at":"2026-11-22 16:00:00","updated_at":"2026-11-22 16:00:00"}"""
    private val saldos = """[{"id":34,"saldo":"500.25"},{"id":32,"saldo":"1500.25"}]"""

    @Test
    fun alta_de_consulta() = conServidor(201, """{"ok":true,"consulta":{"id":45,"estado":"cerrada","activo":1,"fecha":"2026-11-22","creada":"2026-11-22 13:32:39"}}""") { api, pedidos ->
        assertEquals(ConsultaOdontologiaWebDto(45, "cerrada", 1, "2026-11-22", "2026-11-22 13:32:39"), api.crearConsulta("odo:d:odp-c1:consulta_alta", 3))
        val p = pedidos.single()
        assertEquals("POST", p.metodo)
        assertEquals(base + "consultas", p.ruta)
        assertEquals("odo:d:odp-c1:consulta_alta", p.clave)
        assertEquals(3, p.json["paciente_id"]!!.jsonPrimitive.int)
    }

    @Test
    fun alta_de_la_ficha_del_paciente_nuevo() = conServidor(201, """{"ok":true,"resultado":"creada","ficha":{"id":8,"nombre":"JUAN","apellido":"NUEVO","dni":"30999888","sexo":null,"fecha_nacimiento":"1000-01-01","telefono":"","mail":"","domicilio":"","localidad":"","obra_social":"","numero_afiliado":"","obra_social_plan":""}}""") { api, pedidos ->
        // Spec 104 (T23c, RF-71): los datos del paciente y la clave; la ficha como la cartera.
        val ficha = api.crearFicha("odo:d:p2:ficha", mapOf("dni" to "30999888", "nombre" to "Juan", "apellido" to "Nuevo", "fecha_nacimiento" to ""))
        assertEquals(8L to "30999888", ficha.id to ficha.dni)
        val p = pedidos.single()
        assertEquals("POST" to base + "pacientes", p.metodo to p.ruta)
        assertEquals("odo:d:p2:ficha", p.clave)
        assertEquals("Juan", p.json["nombre"]!!.jsonPrimitive.content)
        assertEquals("", p.json["fecha_nacimiento"]!!.jsonPrimitive.content)
    }

    @Test
    fun alerta_con_version_y_enviar_igual() = conServidor(respuesta = """{"ok":true,"alerta":{"id":2,"alerta":"si","alerta_descripcion":"x","consulta_id":43,"created_at":"a","updated_at":"b","version":"b"}}""") { api, pedidos ->
        val a = api.guardarAlerta("odo:d:odw-alerta-7:alerta", 2, "si", "x", 43, version = null, forzar = false)
        assertEquals("b", a.version)
        api.guardarAlerta("odo:d:odw-alerta-7.2:alerta", 2, "no", "", 40, version = "2026-11-22 16:37:48", forzar = true)
        assertEquals(listOf("PUT", "PUT"), pedidos.map { it.metodo })
        assertEquals(base + "pacientes/2/alerta", pedidos[0].ruta)
        assertEquals(JsonNull, pedidos[0].json["version"])
        assertEquals(false, pedidos[0].json["forzar"]!!.jsonPrimitive.boolean)
        assertEquals(43, pedidos[0].json["consulta_id"]!!.jsonPrimitive.int)
        assertEquals("si", pedidos[0].json["alerta"]!!.jsonPrimitive.content)
        assertEquals("2026-11-22 16:37:48", pedidos[1].json["version"]!!.jsonPrimitive.content)
        assertEquals(true, pedidos[1].json["forzar"]!!.jsonPrimitive.boolean)
        assertEquals("odo:d:odw-alerta-7.2:alerta", pedidos[1].clave)
    }

    @Test
    fun odontograma_entero() = conServidor(respuesta = """{"ok":true,"odontograma":{"id":3,"cuadrados":{},"circulos":{},"tiempo_estimado":"3 meses","plan_tratamiento":"","consulta_id":43,"version":"v"}}""") { api, pedidos ->
        val cuadrados = JsonObject(mapOf("11" to JsonObject(mapOf("check" to JsonPrimitive(true), "letras" to JsonPrimitive("d")))))
        val circulos = JsonObject(mapOf("11" to JsonObject(mapOf("top" to JsonPrimitive(1)))))
        assertEquals("v", api.guardarOdontograma("odo:d:odw-odontograma-7:odontograma", 2, cuadrados, circulos, "3 meses", "", 43, "v0", false).version)
        val p = pedidos.single()
        assertEquals(base + "pacientes/2/odontograma", p.ruta)
        assertEquals(cuadrados, p.json["cuadrados"])
        assertEquals(circulos, p.json["circulos"])
        assertEquals("3 meses", p.json["tiempo_estimado"]!!.jsonPrimitive.content)
        assertEquals("v0", p.json["version"]!!.jsonPrimitive.content)
    }

    @Test
    fun plan_alta_cambios_de_un_campo_y_baja() = conServidor(respuesta = """{"ok":true,"plan":{"id":3,"trabajo_realizar":"Limpieza","fecha":"2026-11-01","completado":false,"consulta_id":37},"eliminado":3}""") { api, pedidos ->
        assertEquals(3, api.agregarPlan("k1", 3, "Limpieza", LocalDate(2026, 11, 1), 37).id)
        api.cambiarPlan("k2", 3, CambioDelPlan.Fecha(LocalDate(2026, 10, 15)))
        api.cambiarPlan("k3", 3, CambioDelPlan.Completado(true))
        api.cambiarPlan("k4", 3, CambioDelPlan.Texto("Limpieza (editada)"))
        assertEquals(3, api.borrarPlan("k5", 3))
        assertEquals(listOf("POST", "PUT", "PUT", "PUT", "DELETE"), pedidos.map { it.metodo })
        assertEquals(listOf("pacientes/3/plan", "plan/3", "plan/3", "plan/3", "plan/3").map { base + it }, pedidos.map { it.ruta })
        assertEquals(listOf("k1", "k2", "k3", "k4", "k5"), pedidos.map { it.clave })
        assertEquals(mapOf("trabajo_realizar" to "Limpieza", "fecha" to "2026-11-01", "consulta_id" to "37"), pedidos[0].json.mapValues { it.value.jsonPrimitive.content })
        assertEquals(setOf("fecha"), pedidos[1].json.keys)
        assertEquals("2026-10-15", pedidos[1].json["fecha"]!!.jsonPrimitive.content)
        assertEquals(setOf("completado"), pedidos[2].json.keys)
        assertEquals(true, pedidos[2].json["completado"]!!.jsonPrimitive.boolean)
        assertEquals(setOf("trabajo_realizar"), pedidos[3].json.keys)
        assertEquals("", pedidos[4].texto, "la baja no lleva cuerpo")
    }

    @Test
    fun trabajo_alta_edicion_con_monto_sin_tocar_y_baja_con_saldos() = conServidor(respuesta = """{"ok":true,"trabajo":$trabajo,"saldos":$saldos,"eliminado":34}""") { api, pedidos ->
        val alta = api.agregarTrabajo("k1", 3, LocalDate(2026, 11, 10), "A", "1000.00", "0.00", 37)
        assertEquals(32, alta.trabajo.id)
        assertEquals(listOf(SaldoWebDto(34, "500.25"), SaldoWebDto(32, "1500.25")), alta.saldos)
        api.cambiarTrabajo("k2", 32, LocalDate(2026, 11, 25), "A editada", MontoAEnviar("800.00", false), MontoAEnviar("-250.50", true), 45)
        val baja = api.borrarTrabajo("k3", 34)
        assertEquals(34, baja.eliminado)
        assertEquals(2, baja.saldos.size)
        assertEquals(listOf("POST" to "pacientes/3/trabajos", "PUT" to "trabajos/32", "DELETE" to "trabajos/34"), pedidos.map { it.metodo to it.ruta.removePrefix(base) })
        val alt = pedidos[0].json
        assertEquals(listOf("fecha", "trabajo_realizado", "debe", "haber", "consulta_id"), alt.keys.toList())
        assertEquals("1000.00", alt["debe"]!!.jsonPrimitive.content)
        val ed = pedidos[1].json
        assertEquals("-250.50", ed["haber"]!!.jsonPrimitive.content)
        assertEquals(true, ed["haber_sin_tocar"]!!.jsonPrimitive.boolean)
        assertEquals(false, ed["debe_sin_tocar"]!!.jsonPrimitive.boolean)
        assertEquals(45, ed["consulta_id"]!!.jsonPrimitive.int)
    }

    @Test
    fun radiografia_en_multipart_con_el_campo_imagen_y_baja() = conServidor(201, """{"ok":true,"radiografia":{"id":5,"titulo":"Panorámica","descripcion":"","nombre_original":"placa.JPG","es_imagen":true,"consulta_id":37},"eliminado":5}""") { api, pedidos ->
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
        val r = api.subirRadiografia("odo:d:odp-r1:radiografia_alta", 3, "placa.JPG", bytes, "Panorámica", "", 37)
        assertEquals(5, r.id)
        assertEquals(5, api.borrarRadiografia("odo:d:odw-r5:radiografia_baja", 5))
        val p = pedidos[0]
        assertEquals("POST", p.metodo)
        assertEquals(base + "pacientes/3/radiografias", p.ruta)
        assertEquals("odo:d:odp-r1:radiografia_alta", p.clave)
        assertTrue(p.tipo!!.startsWith("multipart/form-data"), p.tipo)
        val texto = p.cuerpo.toString(Charsets.ISO_8859_1)
        assertTrue("name=imagen" in texto.replace("\"", ""), "el campo del archivo es «imagen»")
        assertTrue("filename=placa.JPG" in texto.replace("\"", ""))
        assertTrue("Content-Type: image/jpeg" in texto)
        assertTrue(texto.contains(bytes.toString(Charsets.ISO_8859_1)), "los bytes van tal cual")
        assertTrue(Regex("""name="?consulta_id"?\r\n(?:[^\r\n]+\r\n)*\r\n37\r\n""").containsMatchIn(texto), texto.take(600))
        assertTrue(Regex("""name="?titulo"?\r\n(?:[^\r\n]+\r\n)*\r\nPan""").containsMatchIn(texto))
        assertEquals("DELETE", pedidos[1].metodo)
        assertEquals(base + "radiografias/5", pedidos[1].ruta)
    }

    @Test
    fun el_tipo_del_archivo_sale_de_su_extension() {
        assertEquals("image/jpeg", tipoDeRadiografia("placa.JPG"))
        assertEquals("image/jpeg", tipoDeRadiografia("a.jpeg"))
        assertEquals("image/png", tipoDeRadiografia("a.png"))
        assertEquals("application/zip", tipoDeRadiografia("estudio.zip"))
        assertEquals("application/vnd.rar", tipoDeRadiografia("estudio.rar"))
        assertEquals("application/octet-stream", tipoDeRadiografia("x"))
    }

    // ---------- Spec 108 (A2): ortodoncia ----------

    @Test
    fun las_tres_secciones_de_una_fila_van_enteras_por_put_con_la_consulta_de_referencia() =
        conServidor(respuesta = """{"ok":true,"historia_medica":{"sin_cargar":false,"id":4,"check1":true,"tratamiento_medico":"si","comentario_historia_medica":"","consulta_id":43},"examen_clinico":{"sin_cargar":false,"id":5,"consulta_id":43},"examen_intrabucal":{"sin_cargar":false,"id":6,"consulta_id":43}}""") { api, pedidos ->
            val historia = mapOf("check1" to "1", "check2" to "0", "tratamiento_medico" to "si", "comentario_historia_medica" to "")
            val h = api.guardarSeccionDeUnaFila("odo:d:odw-historia_medica-2:historia_medica", SeccionDeUnaFila.HISTORIA_MEDICA, 2, historia, 43)
            assertEquals(4, h["id"]!!.jsonPrimitive.int, "la sección guardada, con la forma de la lectura")
            assertEquals(5, api.guardarSeccionDeUnaFila("k2", SeccionDeUnaFila.EXAMEN_CLINICO, 2, mapOf("perfil_recto" to "1"), 40)["id"]!!.jsonPrimitive.int)
            assertEquals(6, api.guardarSeccionDeUnaFila("k3", SeccionDeUnaFila.EXAMEN_INTRABUCAL, 2, emptyMap(), 40)["id"]!!.jsonPrimitive.int)
            assertEquals(
                listOf("pacientes/2/historia-medica", "pacientes/2/examen-clinico", "pacientes/2/examen-intrabucal").map { "PUT" to base + it },
                pedidos.map { it.metodo to it.ruta },
            )
            assertEquals(listOf("odo:d:odw-historia_medica-2:historia_medica", "k2", "k3"), pedidos.map { it.clave })
            assertEquals(historia + ("consulta_id" to "43"), pedidos[0].json.mapValues { it.value.jsonPrimitive.content })
            assertEquals(listOf("check1", "check2", "tratamiento_medico", "comentario_historia_medica", "consulta_id"), pedidos[0].json.keys.toList())
            assertEquals(mapOf("perfil_recto" to "1", "consulta_id" to "40"), pedidos[1].json.mapValues { it.value.jsonPrimitive.content })
            assertEquals(40, pedidos[2].json["consulta_id"]!!.jsonPrimitive.int)
        }

    private val cuota = """{"id":71,"cuota":"Cuota adicional","valor":"100.50","descripcion":"","extra":"","fecha":"2026-12-12","pagado":false,"consulta_id":43,"created_at":"a","updated_at":"b"}"""
    private val cuotaNueva = mapOf("cuota" to "Cuota adicional", "valor" to "100.50", "descripcion" to "", "extra" to "", "fecha" to "2026-12-12", "pagado" to "0")

    @Test
    fun alta_de_una_cuota() = conServidor(201, """{"ok":true,"cuota":$cuota}""") { api, pedidos ->
        assertEquals(
            CuotaWebDto(71, "Cuota adicional", "100.50", "", "", "2026-12-12", false, 43, "a", "b"),
            api.agregarCuota("odo:d:odp-q1:cuota_alta", 3, cuotaNueva, 43),
        )
        val p = pedidos.single()
        assertEquals("POST" to base + "pacientes/3/plan-pagos", p.metodo to p.ruta)
        assertEquals("odo:d:odp-q1:cuota_alta", p.clave)
        assertEquals(cuotaNueva + ("consulta_id" to "43"), p.json.mapValues { it.value.jsonPrimitive.content })
    }

    @Test
    fun generar_manda_todas_las_cuotas_en_un_pedido_y_las_recibe_en_el_mismo_orden() =
        conServidor(201, """{"ok":true,"cuotas":[$cuota,${cuota.replace("\"id\":71", "\"id\":72").replace("Cuota adicional", "Cuota mensual 1")}]}""") { api, pedidos ->
            val lista = listOf(cuotaNueva + ("cuota" to "Cuota inicial 1"), cuotaNueva + ("cuota" to "Cuota mensual 1"))
            val r = api.generarCuotas("odo:d:odp-gg:cuotas_generar", 3, lista, 43)
            assertEquals(listOf(71L, 72L), r.map { it.id })
            assertEquals("Cuota mensual 1", r[1].cuota)
            val p = pedidos.single()
            assertEquals("POST" to base + "pacientes/3/plan-pagos", p.metodo to p.ruta)
            assertEquals(setOf("cuotas", "consulta_id"), p.json.keys)
            assertEquals(43, p.json["consulta_id"]!!.jsonPrimitive.int)
            val cuotas = p.json["cuotas"]!!.jsonArray.map { c -> c.jsonObject.mapValues { it.value.jsonPrimitive.content } }
            assertEquals(lista, cuotas)
        }

    @Test
    fun el_cambio_de_una_cuota_lleva_solo_los_campos_cambiados_y_la_baja_no_lleva_cuerpo() =
        conServidor(respuesta = """{"ok":true,"cuota":${cuota.replace("\"pagado\":false", "\"pagado\":true")},"eliminado":71}""") { api, pedidos ->
            assertEquals(true, api.cambiarCuota("odo:d:odw-q71:cuota_editar", 71, mapOf("pagado" to "1"), 45).pagado)
            assertEquals(71, api.borrarCuota("odo:d:odw-q71:cuota_baja", 71))
            assertEquals(listOf("PUT" to "plan-pagos/71", "DELETE" to "plan-pagos/71"), pedidos.map { it.metodo to it.ruta.removePrefix(base) })
            assertEquals(mapOf("pagado" to "1", "consulta_id" to "45"), pedidos[0].json.mapValues { it.value.jsonPrimitive.content })
            assertEquals(listOf("odo:d:odw-q71:cuota_editar", "odo:d:odw-q71:cuota_baja"), pedidos.map { it.clave })
            assertEquals("", pedidos[1].texto)
        }

    @Test
    fun la_cuota_que_ya_no_existe_llega_como_rechazo_y_una_ruta_desconocida_como_espera() {
        // RF-28, RF-44: con código es «ya no existe»; sin código, la web todavía no tiene la 108.
        conServidor(404, """{"ok":false,"codigo":"no_encontrado","mensaje":"Esa cuota ya no existe en la web"}""") { api, _ ->
            val e = assertFailsWith<TobbException> { api.cambiarCuota("k", 71, mapOf("descripcion" to "x"), 43) }
            assertEquals(EstadoEnvioOdontologia.Rechazado("Esa cuota ya no existe en la web", yaNoExiste = true), clasificarErrorOdontologia(e))
        }
        conServidor(404, "<html>Not Found</html>") { api, _ ->
            val e = assertFailsWith<TobbException> { api.guardarSeccionDeUnaFila("k", SeccionDeUnaFila.HISTORIA_MEDICA, 2, emptyMap(), 43) }
            assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_WEB_SIN_ESCRITURA, true), clasificarErrorOdontologia(e))
        }
        conServidor(422, """{"ok":false,"codigo":"validacion","mensaje":"Cuota 2: Valor: hasta 8 enteros y 2 decimales, sin negativos"}""") { api, _ ->
            val e = assertFailsWith<TobbException> { api.generarCuotas("k", 3, listOf(cuotaNueva), 43) }
            assertEquals(EstadoEnvioOdontologia.Rechazado("Cuota 2: Valor: hasta 8 enteros y 2 decimales, sin negativos"), clasificarErrorOdontologia(e))
        }
    }

    // ---------- Errores ----------

    private fun error(estado: Int, cuerpo: String): EstadoEnvioOdontologia {
        var resultado: EstadoEnvioOdontologia? = null
        conServidor(estado, cuerpo) { api, _ ->
            val e = assertFailsWith<TobbException> { api.guardarAlerta("k", 2, "si", "", 43, null, false) }
            assertEquals(estado, e.status)
            resultado = clasificarErrorOdontologia(e)
        }
        return resultado!!
    }

    @Test
    fun el_409_llega_como_conflicto_con_la_version_de_la_web() {
        assertEquals(
            EstadoEnvioOdontologia.Conflicto("2026-11-22 16:37:48"),
            error(409, """{"ok":false,"codigo":"conflicto","mensaje":"La web tiene cambios más nuevos","version":"2026-11-22 16:37:48","alerta":null}"""),
        )
    }

    @Test
    fun el_413_es_que_el_servidor_no_acepta_ese_tamanio_aunque_venga_en_html() {
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_ARCHIVO_MUY_GRANDE), error(413, """{"ok":false,"codigo":"archivo_muy_grande","mensaje":"El servidor no acepta archivos de ese tamaño"}"""))
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_ARCHIVO_MUY_GRANDE), error(413, "<html>413 Request Entity Too Large</html>"))
    }

    @Test
    fun el_422_trae_el_mensaje_de_la_web() {
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("El archivo no es una imagen válida. MIME type: text/plain"),
            error(422, """{"ok":false,"codigo":"validacion","mensaje":"El archivo no es una imagen válida. MIME type: text/plain"}"""),
        )
    }

    @Test
    fun los_403_de_permiso_quedan_en_espera_y_los_del_dato_se_rechazan() {
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_WEB_SIN_ESCRITURA, true), error(403, """{"ok":false,"codigo":"seccion_no_habilitada","mensaje":"x"}"""))
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_LICENCIA_VENCIDA, true), error(403, """{"ok":false,"codigo":"licencia_vencida","mensaje":"x","licencia":null}"""))
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_FUERA_DE_CARTERA), error(403, """{"ok":false,"codigo":"no_corresponde","mensaje":"x"}"""))
        assertEquals(EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true), error(404, """{"ok":false,"codigo":"no_encontrado","mensaje":"Ese trabajo ya no existe en la web"}"""))
    }

    @Test
    fun sin_red_queda_en_espera() = runBlocking {
        val api = OdontologiaEscrituraApiRemota(HcApiClient("http://127.0.0.1:1/x", "odontologia"))
        val e = assertFailsWith<TobbException> { api.crearConsulta("k", 3) }
        assertEquals("red", e.codigo)
        assertTrue(clasificarErrorOdontologia(e) is EstadoEnvioOdontologia.EnEspera)
    }
}
