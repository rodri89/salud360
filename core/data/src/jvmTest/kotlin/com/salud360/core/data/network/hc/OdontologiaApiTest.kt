package com.salud360.core.data.network.hc

import com.salud360.core.data.network.TobbException
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.lang.reflect.Modifier
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El cliente de la API de odontología (spec 102, T8, RF-8 a RF-12, RF-35, RF-36) contra un servidor local de la JVM
 * (`127.0.0.1`, puerto libre) que contesta lo que documenta `md/API_SALUD360_ODONTOLOGIA.md` del Laravel de odontología y
 * anota cada pedido. Los datos son inventados.
 *
 * Lo del médico ([OdontologiaApi]) son solo `GET` sin cuerpo; lo único que escribe es el `PUT` de una licencia del
 * administrador ([LicenciasOdontologiaApi]). Cada error llega como [TobbException] con su estado y su código, en un solo
 * pedido.
 */
class OdontologiaApiTest {

    private class Pedido(
        val metodo: String,
        val ruta: String,
        val query: Map<String, String>,
        val cuerpo: String,
        val contentType: String?,
        val authorization: String?,
        val tokenPropio: String?,
    )

    private class Respuesta(val estado: Int, val cuerpo: ByteArray, val tipo: String = "application/json; charset=utf-8")

    private class Contexto(val api: OdontologiaApi, val licencias: LicenciasOdontologiaApi, val pedidos: List<Pedido>)

    private fun json(estado: Int, cuerpo: String) = Respuesta(estado, cuerpo.toByteArray(Charsets.UTF_8))

    private fun conServidor(manejar: (Pedido) -> Respuesta, bloque: suspend Contexto.() -> Unit) {
        val pedidos = CopyOnWriteArrayList<Pedido>()
        val servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/") { x ->
            val query = (x.requestURI.rawQuery ?: "").split("&").filter { it.isNotEmpty() }
                .associate { URLDecoder.decode(it.substringBefore("="), "UTF-8") to URLDecoder.decode(it.substringAfter("=", ""), "UTF-8") }
            val p = Pedido(
                x.requestMethod, x.requestURI.path, query, x.requestBody.readBytes().toString(Charsets.UTF_8),
                x.requestHeaders.getFirst("Content-Type"), x.requestHeaders.getFirst("Authorization"),
                x.requestHeaders.getFirst("X-Salud360-Token"),
            )
            pedidos.add(p)
            val r = manejar(p)
            x.responseHeaders.add("Content-Type", r.tipo)
            x.sendResponseHeaders(r.estado, if (r.cuerpo.isEmpty()) -1 else r.cuerpo.size.toLong())
            x.responseBody.use { if (r.cuerpo.isNotEmpty()) it.write(r.cuerpo) }
        }
        servidor.start()
        try {
            val cliente = HcApiClient("http://127.0.0.1:${servidor.address.port}/odontologia/public/index.php", "odontologia")
                .apply { token = "token-de-prueba-1" }
            runBlocking { Contexto(OdontologiaApiRemota(cliente), LicenciasOdontologiaApiRemota(cliente), pedidos).bloque() }
        } finally {
            servidor.stop(0)
        }
    }

    private fun conServidor(estado: Int, cuerpo: String, bloque: suspend Contexto.() -> Unit) =
        conServidor({ json(estado, cuerpo) }, bloque)

    private fun Pedido.assertGetDelMedico(ruta: String) {
        assertEquals("GET", metodo)
        assertEquals("/odontologia/public/index.php/api/salud360/$ruta", this.ruta)
        assertEquals("", cuerpo, "un GET con cuerpo")
        assertNull(contentType, "un GET con Content-Type")
        assertEquals("Bearer token-de-prueba-1", authorization)
        assertEquals("token-de-prueba-1", tokenPropio)
    }

    // ------------------------------------------------------------------
    // Perfil (RF-8)
    // ------------------------------------------------------------------

    private val perfil = """
        {"ok":true,"perfil":{"usuario":{"id":3,"nombre":"Prueba, Ana","email":"ana@ejemplo.test"},"rol":"medico",
         "hc":"odontologia","medico_id_tobb":43,"licencia":{"vence":"2027-01-31","aviso_desde":"2027-01-01","por_vencer":false}}}
    """.trimIndent()

    @Test
    fun perfil_es_un_get_y_trae_la_licencia() = conServidor(200, perfil) {
        val p = api.perfil()
        assertEquals(43L, p.medicoIdTobb)
        assertEquals("medico", p.rol)
        assertEquals("odontologia", p.hc)
        assertEquals(3L, p.usuario?.id)
        assertEquals(HcLicenciaPropia(vence = "2027-01-31", avisoDesde = "2027-01-01", porVencer = false), p.licencia)
        pedidos.single().assertGetDelMedico("auth/perfil")
    }

    @Test
    fun perfil_por_vencer() = conServidor(
        200,
        """{"ok":true,"perfil":{"rol":"medico","medico_id_tobb":43,"licencia":{"vence":"2026-11-30","aviso_desde":"2026-11-01","por_vencer":true}}}""",
    ) {
        assertEquals(true, api.perfil().licencia?.porVencer)
    }

    @Test
    fun perfil_sin_licencia_o_con_licencia_nula() = conServidor(200, """{"ok":true,"perfil":{"rol":"medico","medico_id_tobb":43,"licencia":null}}""") {
        assertNull(api.perfil().licencia)
    }

    // ------------------------------------------------------------------
    // Cartera y búsqueda por DNI (RF-9, RF-22)
    // ------------------------------------------------------------------

    private val ficha1 = """{"id":1,"nombre":"Ana","apellido":"Prueba","dni":"30111222","sexo":"F","fecha_nacimiento":"1990-05-04",
        "telefono":"111","mail":"ana@ejemplo.test","domicilio":"Calle 1","localidad":"Bahía","obra_social":"OS","numero_afiliado":"99",
        "obra_social_plan":"P1"}"""
    private val ficha2 = """{"id":2,"nombre":"Beto","apellido":"Prueba","dni":"30111333","sexo":null,"fecha_nacimiento":null,
        "telefono":"","mail":"","domicilio":"","localidad":"","obra_social":"","numero_afiliado":"","obra_social_plan":""}"""

    @Test
    fun la_cartera_es_un_get_con_desde_y_limite_y_trae_las_fichas_de_rf9() = conServidor(
        200, """{"ok":true,"pacientes":[$ficha1,$ficha2],"total":3,"desde":0,"hay_mas":1}""",
    ) {
        val pagina = api.pagina(desde = 0, limite = 2)
        assertTrue(pagina.hayMas)
        assertEquals(listOf(1L, 2L), pagina.fichas.map { it.id })
        with(pagina.fichas[0]) {
            assertEquals("30111222", dni); assertEquals("F", sexo); assertEquals("1990-05-04", fechaNacimiento)
            assertEquals("111", telefono); assertEquals("ana@ejemplo.test", mail); assertEquals("Calle 1", domicilio)
            assertEquals("Bahía", localidad); assertEquals("OS", obraSocial); assertEquals("99", numeroAfiliado); assertEquals("P1", obraSocialPlan)
            assertEquals(0L, pacienteIdTobb)
        }
        assertNull(pagina.fichas[1].sexo)
        assertNull(pagina.fichas[1].fechaNacimiento)
        val p = pedidos.single()
        p.assertGetDelMedico("pacientes")
        assertEquals(mapOf("desde" to "0", "limite" to "2"), p.query)
    }

    @Test
    fun la_ultima_pagina_no_tiene_mas() = conServidor(200, """{"ok":true,"pacientes":[$ficha2],"total":3,"desde":2,"hay_mas":0}""") {
        assertFalse(api.pagina(2, 2).hayMas)
    }

    @Test
    fun buscar_por_dni_es_un_get_con_el_dni_tal_cual_y_devuelve_las_fichas() = conServidor(
        200, """{"ok":true,"pacientes":[$ficha1,$ficha2],"total":2,"desde":0,"hay_mas":0}""",
    ) {
        val fichas = api.buscarPorDni("30.111.222")
        assertEquals(listOf(1L, 2L), fichas.map { it.id })
        val p = pedidos.single()
        p.assertGetDelMedico("pacientes")
        assertEquals(mapOf("dni" to "30.111.222"), p.query)
    }

    @Test
    fun buscar_por_dni_sin_fichas_es_una_lista_vacia() = conServidor(200, """{"ok":true,"pacientes":[],"total":0,"desde":0,"hay_mas":0}""") {
        assertTrue(api.buscarPorDni("30111222").isEmpty())
    }

    @Test
    fun buscar_con_un_dni_que_no_sirve_es_422_dni_invalido() = conServidor(
        422, """{"ok":false,"mensaje":"El documento no sirve.","codigo":"dni_invalido"}""",
    ) {
        val e = assertFailsWith<TobbException> { api.buscarPorDni("12A") }
        assertEquals(422, e.status)
        assertEquals("dni_invalido", e.codigo)
    }

    // ------------------------------------------------------------------
    // Historia (RF-10, RF-12, RF-41)
    // ------------------------------------------------------------------

    private val historia = """
        {"ok":true,"paciente_id":1,
         "alerta":{"id":1,"alerta":"si","alerta_descripcion":"Alérgica a la penicilina","consulta_id":null,
                   "created_at":"2025-10-14 18:30:00","updated_at":"2025-10-14 18:31:00"},
         "odontograma":{"id":1,"cuadrados":{"11":{"check":true,"letras":"C"}},
                        "circulos":{"11":{"top":1,"left":0,"right":2,"bottom":0,"center":{"cruz":2,"color":1}}},
                        "tiempo_estimado":"3 meses","plan_tratamiento":"Arreglos","consulta_id":7,
                        "created_at":"2025-08-08 02:35:28","updated_at":"2025-10-14 18:34:01"},
         "plan_tratamiento":[
           {"id":5,"trabajo_realizar":"Limpieza","fecha":"2026-06-05","completado":false,"consulta_id":44,"created_at":null,"updated_at":null},
           {"id":1,"trabajo_realizar":"Extracción","fecha":"2025-10-14","completado":true,"consulta_id":null,"created_at":null,"updated_at":null}],
         "trabajo_realizado":[
           {"id":26,"fecha":"2025-10-14","trabajo_realizado":"Consulta","debe":"1500.50","haber":"-250.50","saldo":"1751.00",
            "consulta_id":36,"created_at":"2025-10-14 10:00:00","updated_at":"2025-10-14 10:00:00"},
           {"id":27,"fecha":"2025-10-15","trabajo_realizado":"Pago","debe":"0.00","haber":"99999999.99","saldo":"-99998248.99",
            "consulta_id":null,"created_at":null,"updated_at":null}],
         "radiografias":[
           {"id":9002,"titulo":"Estudio","descripcion":"","nombre_original":"estudio.zip","es_imagen":false,"consulta_id":null,
            "created_at":"2026-11-20 11:00:00","updated_at":"2026-11-20 11:00:00"},
           {"id":9001,"titulo":"Placa","descripcion":"Panorámica","nombre_original":"placa.png","es_imagen":true,"consulta_id":42,
            "created_at":"2026-11-20 10:00:00","updated_at":"2026-11-20 10:00:00"}],
         "consultas":[
           {"id":42,"estado":"en_curso","activo":2,"fecha":"2026-11-20","creada":"2026-11-20 23:30:00"},
           {"id":36,"estado":"cerrada","activo":1,"fecha":"2025-10-14","creada":"2025-10-14 09:00:00"},
           {"id":30,"estado":"cerrada","activo":1,"fecha":null,"creada":null}]}
    """.trimIndent()

    @Test
    fun historia_es_un_get_a_la_ruta_del_paciente() = conServidor(200, historia) {
        val h = api.historia(1)
        assertEquals(1L, h.pacienteId)
        pedidos.single().assertGetDelMedico("pacientes/1/historia")
        assertTrue(pedidos.single().query.isEmpty())
    }

    @Test
    fun historia_trae_la_alerta_y_el_odontograma_con_su_json_tal_cual() = conServidor(200, historia) {
        val h = api.historia(1)
        val a = assertNotNull(h.alerta)
        assertEquals(1L, a.id); assertEquals("si", a.alerta); assertEquals("Alérgica a la penicilina", a.alertaDescripcion)
        assertNull(a.consultaId)
        assertEquals("2025-10-14 18:30:00", a.createdAt)
        val o = assertNotNull(h.odontograma)
        assertEquals(7L, o.consultaId); assertEquals("3 meses", o.tiempoEstimado); assertEquals("Arreglos", o.planTratamiento)
        assertEquals(true, o.cuadrados!!["11"]!!.jsonObject["check"]!!.jsonPrimitive.boolean)
        val centro = o.circulos!!["11"]!!.jsonObject["center"]!!.jsonObject
        assertEquals(2, centro["cruz"]!!.jsonPrimitive.int)
        assertEquals(1, centro["color"]!!.jsonPrimitive.int)
    }

    @Test
    fun historia_trae_el_plan_en_el_orden_de_la_web() = conServidor(200, historia) {
        val plan = api.historia(1).planTratamiento
        assertEquals(listOf(5L, 1L), plan.map { it.id })
        assertEquals(listOf(false, true), plan.map { it.completado })
        assertEquals(listOf(44L, null), plan.map { it.consultaId })
        assertEquals("2026-06-05", plan[0].fecha)
        assertEquals("Limpieza", plan[0].trabajoRealizar)
    }

    @Test
    fun historia_trae_los_montos_como_texto_exacto_con_signo() = conServidor(200, historia) {
        val t = api.historia(1).trabajoRealizado
        assertEquals(listOf("1500.50", "0.00"), t.map { it.debe })
        assertEquals(listOf("-250.50", "99999999.99"), t.map { it.haber })
        assertEquals(listOf("1751.00", "-99998248.99"), t.map { it.saldo })
        assertEquals(listOf(36L, null), t.map { it.consultaId })
        assertEquals("Consulta", t[0].trabajoRealizado)
        assertEquals("2025-10-14", t[0].fecha)
    }

    @Test
    fun historia_trae_las_radiografias_sin_bytes_con_es_imagen() = conServidor(200, historia) {
        val r = api.historia(1).radiografias
        assertEquals(listOf(9002L, 9001L), r.map { it.id })
        assertEquals(listOf(false, true), r.map { it.esImagen })
        assertEquals(listOf("estudio.zip", "placa.png"), r.map { it.nombreOriginal })
        assertEquals(listOf(null, 42L), r.map { it.consultaId })
        assertEquals("2026-11-20 10:00:00", r[1].createdAt)
        assertEquals("Panorámica", r[1].descripcion)
    }

    @Test
    fun historia_trae_las_consultas_con_estado_y_fecha_de_argentina() = conServidor(200, historia) {
        val c = api.historia(1).consultas
        assertEquals(listOf(42L, 36L, 30L), c.map { it.id })
        assertEquals(listOf("en_curso", "cerrada", "cerrada"), c.map { it.estado })
        assertEquals(listOf(2, 1, 1), c.map { it.activo })
        assertEquals(listOf("2026-11-20", "2025-10-14", null), c.map { it.fecha })
        assertEquals("2026-11-20 23:30:00", c[0].creada)
    }

    @Test
    fun historia_de_un_paciente_sin_nada() = conServidor(
        200,
        """{"ok":true,"paciente_id":2,"alerta":null,"odontograma":null,"plan_tratamiento":[],"trabajo_realizado":[],"radiografias":[],"consultas":[]}""",
    ) {
        val h = api.historia(2)
        assertNull(h.alerta); assertNull(h.odontograma)
        assertTrue(h.planTratamiento.isEmpty() && h.trabajoRealizado.isEmpty() && h.radiografias.isEmpty() && h.consultas.isEmpty())
    }

    @Test
    fun historia_con_odontograma_viejo_o_que_no_es_objeto() = conServidor(
        200,
        """{"ok":true,"paciente_id":3,"alerta":null,
            "odontograma":{"id":2,"cuadrados":{"11":false,"18":true},"circulos":null,"tiempo_estimado":"","plan_tratamiento":"",
                           "consulta_id":19,"created_at":null,"updated_at":null},
            "plan_tratamiento":[],"trabajo_realizado":[],"radiografias":[],"consultas":[]}""",
    ) {
        val o = assertNotNull(api.historia(3).odontograma)
        assertEquals(false, o.cuadrados!!["11"]!!.jsonPrimitive.boolean)
        assertNull(o.circulos)
    }

    @Test
    fun historia_sin_alguna_lista_es_un_error_de_respuesta_y_no_una_historia_vacia() = conServidor(
        200, """{"ok":true,"paciente_id":1,"alerta":null,"odontograma":null}""",
    ) {
        // Una historia a medias no puede tomarse por «la web no tiene nada» (RF-57: no se pisa con vacíos).
        val e = assertFailsWith<TobbException> { api.historia(1) }
        assertEquals("respuesta", e.codigo)
    }

    @Test
    fun historia_de_un_paciente_fuera_de_la_cartera_es_403_no_corresponde() = conServidor(
        403, """{"ok":false,"mensaje":"Este paciente no está en tu cartera de odontología de la web.","codigo":"no_corresponde"}""",
    ) {
        val e = assertFailsWith<TobbException> { api.historia(9) }
        assertEquals(403, e.status)
        assertEquals("no_corresponde", e.codigo)
        assertEquals(1, pedidos.size)
    }

    // ------------------------------------------------------------------
    // Archivo de una radiografía (RF-11)
    // ------------------------------------------------------------------

    @Test
    fun el_archivo_es_un_get_y_devuelve_los_bytes_exactos() {
        val bytes = ByteArray(300) { (it * 7).toByte() }
        conServidor({ Respuesta(200, bytes, "application/zip") }) {
            assertContentEquals(bytes, api.archivo(9002))
            val p = pedidos.single()
            p.assertGetDelMedico("radiografias/9002/archivo")
        }
    }

    @Test
    fun el_archivo_que_falta_en_el_servidor_es_404_archivo_no_encontrado() = conServidor(
        404, """{"ok":false,"mensaje":"El archivo de la radiografía no está en el servidor.","codigo":"archivo_no_encontrado"}""",
    ) {
        val e = assertFailsWith<TobbException> { api.archivo(9003) }
        assertEquals(404, e.status)
        assertEquals("archivo_no_encontrado", e.codigo)
    }

    @Test
    fun un_json_ok_en_lugar_del_archivo_es_un_error() = conServidor(200, """{"ok":true}""") {
        assertFailsWith<TobbException> { api.archivo(9001) }
    }

    // ------------------------------------------------------------------
    // Licencias del administrador (RF-35, RF-36)
    // ------------------------------------------------------------------

    private val listado = """
        {"ok":true,"licencias":[
           {"medico_id_tobb":12,"vence":"2026-11-30","aviso_desde":"2026-11-01","importe":200,"activo":1,"vencida":0,"por_vencer":1,"filas":1},
           {"medico_id_tobb":43,"vence":"2026-02-01","aviso_desde":"2026-01-01","importe":1500.5,"activo":1,"vencida":1,"por_vencer":0,"filas":2}],
         "medicos_sin_licencia":[50],"medicos_duplicados":[60,61]}
    """.trimIndent()

    @Test
    fun el_listado_de_licencias_es_un_get_con_las_filas_y_los_medicos_sin_licencia_o_duplicados() = conServidor(200, listado) {
        val l = licencias.licencias()
        assertEquals(listOf(12L, 43L), l.licencias.map { it.medicoIdTobb })
        with(l.licencias[1]) {
            assertEquals("2026-02-01", vence); assertEquals("2026-01-01", avisoDesde); assertEquals(1500.5, importe)
            assertEquals(1, activo); assertEquals(1, vencida); assertEquals(0, porVencer); assertEquals(2, filas)
        }
        assertEquals(1, l.licencias[0].porVencer)
        assertEquals(listOf(50L), l.medicosSinLicencia)
        assertEquals(listOf(60L, 61L), l.medicosDuplicados)
        pedidos.single().assertGetDelMedico("licencias")
    }

    @Test
    fun guardar_una_licencia_es_un_put_con_el_cuerpo_json_y_devuelve_como_quedo() = conServidor(
        200,
        """{"ok":true,"licencia":{"medico_id_tobb":43,"vence":"2027-03-31","aviso_desde":"2027-03-01","importe":15000.5,"activo":1,"vencida":0,"por_vencer":0,"filas":1}}""",
    ) {
        val quedo = licencias.guardar(43, HcLicenciaRequest(vence = "2027-03-31", avisoDesde = "2027-03-01", importe = 15000.5, activo = 1))
        assertEquals(43L, quedo.medicoIdTobb)
        assertEquals(15000.5, quedo.importe)
        assertEquals(1, quedo.filas)
        val p = pedidos.single()
        assertEquals("PUT", p.metodo)
        assertEquals("/odontologia/public/index.php/api/salud360/licencias/43", p.ruta)
        assertTrue(p.contentType!!.startsWith("application/json"))
        assertEquals(
            Json.parseToJsonElement("""{"vence":"2027-03-31","aviso_desde":"2027-03-01","importe":15000.5,"activo":1}"""),
            Json.parseToJsonElement(p.cuerpo),
        )
        assertEquals("Bearer token-de-prueba-1", p.authorization)
    }

    @Test
    fun los_errores_de_guardar_una_licencia_llegan_con_su_codigo() {
        for ((estado, codigo) in listOf(422 to "datos_invalidos", 404 to "medico_no_vinculado", 409 to "medico_duplicado", 403 to "sin_permiso")) {
            conServidor(estado, """{"ok":false,"mensaje":"m","codigo":"$codigo","medico_id_tobb":43}""") {
                val e = assertFailsWith<TobbException> {
                    licencias.guardar(43, HcLicenciaRequest(vence = "2027-03-31", avisoDesde = "2027-03-01", importe = 1.0, activo = 1))
                }
                assertEquals(estado, e.status, codigo)
                assertEquals(codigo, e.codigo)
                assertEquals(1, pedidos.size, "un solo pedido: $codigo")
            }
        }
    }

    // ------------------------------------------------------------------
    // Errores de la API (RF-2 a RF-6, RF-13, RF-14)
    // ------------------------------------------------------------------

    private val errores = listOf(
        401 to "sin_token", 401 to "token", 403 to "hc_no_habilitada", 403 to "medico_no_vinculado", 403 to "medico_duplicado",
        403 to "sin_permiso", 403 to "no_corresponde", 429 to "demasiados_pedidos", 503 to "tobb_caido",
    )

    private val operaciones: List<Pair<String, suspend Contexto.() -> Unit>> = listOf(
        "perfil" to { api.perfil() },
        "pagina" to { api.pagina(0, 300) },
        "buscarPorDni" to { api.buscarPorDni("30111222") },
        "historia" to { api.historia(1) },
        "archivo" to { api.archivo(9001) },
        "licencias" to { licencias.licencias() },
    )

    @Test
    fun cada_codigo_de_error_llega_con_su_status_en_cada_operacion_y_en_un_solo_pedido() {
        for ((estado, codigo) in errores) {
            for ((nombre, operacion) in operaciones) {
                conServidor(estado, """{"ok":false,"mensaje":"Mensaje de $codigo","codigo":"$codigo"}""") {
                    val e = assertFailsWith<TobbException>("$nombre / $codigo") { operacion() }
                    assertEquals(estado, e.status, "$nombre / $codigo")
                    assertEquals(codigo, e.codigo, "$nombre / $codigo")
                    assertEquals("Mensaje de $codigo", e.message, "$nombre / $codigo")
                    assertEquals(1, pedidos.size, "$nombre / $codigo: sin reintento propio")
                }
            }
        }
    }

    @Test
    fun licencia_vencida_trae_la_licencia_en_el_cuerpo() = conServidor(
        403,
        """{"ok":false,"mensaje":"Tu licencia de la historia clínica de odontología está vencida. Avisale al administrador.","codigo":"licencia_vencida","licencia":{"vence":"2026-09-30","vencida":true}}""",
    ) {
        val e = assertFailsWith<TobbException> { api.historia(1) }
        assertEquals(403, e.status)
        assertEquals("licencia_vencida", e.codigo)
        assertEquals("2026-09-30", e.cuerpo!!["licencia"]!!.jsonObject["vence"]!!.jsonPrimitive.content)
    }

    @Test
    fun licencia_vencida_sin_fila_trae_licencia_nula() = conServidor(
        403, """{"ok":false,"mensaje":"m","codigo":"licencia_vencida","licencia":null}""",
    ) {
        val e = assertFailsWith<TobbException> { api.perfil() }
        assertEquals(JsonNull, e.cuerpo!!["licencia"])
    }

    @Test
    fun demasiados_pedidos_trae_cuanto_esperar() = conServidor(
        429, """{"ok":false,"mensaje":"Demasiados pedidos.","codigo":"demasiados_pedidos","reintentar_en":29}""",
    ) {
        val e = assertFailsWith<TobbException> { api.pagina(0, 300) }
        assertEquals(429, e.status)
        assertEquals(29, e.cuerpo!!["reintentar_en"]!!.jsonPrimitive.int)
    }

    @Test
    fun medico_no_vinculado_trae_el_numero_de_medico() = conServidor(
        403, """{"ok":false,"mensaje":"m","codigo":"medico_no_vinculado","medico_id_tobb":43}""",
    ) {
        val e = assertFailsWith<TobbException> { api.perfil() }
        assertEquals(43, e.cuerpo!!["medico_id_tobb"]!!.jsonPrimitive.int)
    }

    @Test
    fun una_respuesta_cortada_es_un_error() = conServidor(200, """{"ok":true,"pacientes":[{"id":1,"nom""") {
        assertFailsWith<TobbException> { api.pagina(0, 300) }
    }

    @Test
    fun servidor_apagado_es_sin_conexion_en_un_solo_intento() {
        val servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        val puerto = servidor.address.port
        servidor.stop(0)
        val cliente = HcApiClient("http://127.0.0.1:$puerto", "odontologia")
        val api = OdontologiaApiRemota(cliente)
        for (operacion in listOf<suspend () -> Unit>({ api.perfil() }, { api.historia(1) }, { api.archivo(1) })) {
            val e = assertFailsWith<TobbException> { runBlocking { operacion() } }
            assertEquals(0, e.status)
            assertEquals("red", e.codigo)
        }
    }

    // ------------------------------------------------------------------
    // Forma de las clases: lo del médico solo lee
    // ------------------------------------------------------------------

    private fun publicos(clase: Class<*>): Set<String> = clase.declaredMethods
        .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic && !it.isBridge && '$' !in it.name }
        .map { it.name }
        .toSet()

    @Test
    fun la_api_del_medico_solo_tiene_lecturas_y_la_de_licencias_leer_y_guardar() {
        // Spec 103: `deudores` es otra lectura.
        val lecturas = setOf("perfil", "pagina", "buscarPorDni", "historia", "archivo", "deudores")
        assertEquals(lecturas, publicos(OdontologiaApi::class.java))
        assertEquals(lecturas, publicos(OdontologiaApiRemota::class.java))
        assertEquals(setOf("licencias", "guardar"), publicos(LicenciasOdontologiaApi::class.java))
        assertEquals(setOf("licencias", "guardar"), publicos(LicenciasOdontologiaApiRemota::class.java))
    }

    @Test
    fun todas_las_lecturas_del_medico_son_get_sin_cuerpo() {
        conServidor({ p ->
            when {
                p.ruta.endsWith("/archivo") -> Respuesta(200, byteArrayOf(1, 2, 3), "image/png")
                p.ruta.endsWith("/historia") -> json(200, historia)
                p.ruta.endsWith("/auth/perfil") -> json(200, perfil)
                p.ruta.endsWith("/deudores") -> json(200, """{"ok":true,"deudores":[],"cantidad":0,"total":"0.00","incompleta":false}""")
                else -> json(200, """{"ok":true,"pacientes":[],"total":0,"desde":0,"hay_mas":0}""")
            }
        }) {
            api.perfil(); api.pagina(0, 300); api.buscarPorDni("30111222"); api.historia(1); api.archivo(9001); api.deudores()
            assertEquals(6, pedidos.size)
            pedidos.forEach { assertEquals("GET", it.metodo); assertEquals("", it.cuerpo); assertNull(it.contentType) }
        }
    }

    @Test
    fun el_odontograma_se_puede_volver_a_leer_como_objeto_json() = conServidor(200, historia) {
        val o = api.historia(1).odontograma!!
        // Lo traduce T9 (`OdontogramaWeb`): acá solo tiene que llegar entero.
        assertTrue(o.cuadrados is JsonObject)
        assertEquals(setOf("11"), o.circulos!!.keys)
    }

    // ------------------------------------------------------------------
    // Spec 103 (T5): deudores y `del_medico`
    // ------------------------------------------------------------------

    @Test
    fun deudores_es_un_get_y_trae_la_lista_el_total_y_si_se_corto() = conServidor(
        200,
        """{"ok":true,"deudores":[{"paciente_id":5,"apellido":"PRUEBA C","nombre":"DOS","dni":"99000602","telefono":"",
            "saldo":"1300.50","fecha_ultimo_trabajo":"2026-10-05"},{"paciente_id":4,"apellido":"PRUEBA B","nombre":"UNO",
            "dni":"99000601","telefono":"2910000000","saldo":"700.00","fecha_ultimo_trabajo":null}],"cantidad":1002,
            "total":"502513.02","incompleta":true}""",
    ) {
        val d = api.deudores()
        pedidos.single().assertGetDelMedico("deudores")
        assertEquals(DeudorDto(5, "PRUEBA C", "DOS", "99000602", "", "1300.50", "2026-10-05"), d.deudores.first())
        assertNull(d.deudores[1].fechaUltimoTrabajo)
        assertEquals(1002, d.cantidad)
        assertEquals("502513.02", d.total)
        assertTrue(d.incompleta)
    }

    @Test
    fun deudores_sin_ninguno_y_sin_incompleta_de_una_web_que_no_lo_manda() = conServidor(200, """{"ok":true,"deudores":[],"cantidad":0,"total":"0.00"}""") {
        val d = api.deudores()
        assertTrue(d.deudores.isEmpty())
        assertFalse(d.incompleta)
    }

    @Test
    fun deudores_con_error_sale_como_siempre() = conServidor(403, """{"ok":false,"codigo":"licencia_vencida","mensaje":"x","licencia":null}""") {
        val e = kotlin.test.assertFailsWith<TobbException> { api.deudores() }
        assertEquals(403 to "licencia_vencida", e.status to e.codigo)
    }

    @Test
    fun el_trabajo_realizado_trae_del_medico_y_una_web_vieja_no() = conServidor(
        200,
        """{"ok":true,"paciente_id":1,"alerta":null,"odontograma":null,"plan_tratamiento":[],"radiografias":[],"consultas":[],
            "trabajo_realizado":[{"id":1,"fecha":"2026-10-05","debe":"10.00","haber":"0.00","del_medico":true},
            {"id":2,"fecha":"2026-10-05","debe":"10.00","haber":"0.00","del_medico":false},{"id":3,"fecha":"2026-10-05"}]}""",
    ) {
        assertEquals(listOf(true, false, null), api.historia(1).trabajoRealizado.map { it.delMedico })
    }
}
