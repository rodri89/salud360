package com.salud360.core.data.odontologia

import com.salud360.core.data.network.TobbException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Reglas puras de la escritura de odontología (spec 104, T12): secciones, ids y claves, qué se manda en cada acción, cómo se
 * juntan los cambios en la cola y en qué orden salen, errores, montos, estados visibles, «se deja pisar» y radiografías.
 * Datos inventados.
 */
class EscrituraOdontologiaTest {

    private fun envio(
        clave: String,
        accion: AccionOdontologia,
        dato: String,
        orden: Long,
        consulta: String? = "odw-c43",
        estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente,
        intentos: Int = 0,
        datos: Map<String, String> = emptyMap(),
    ) = EnvioOdontologia(clave, accion, "p1", dato, consulta, datos, orden, estado, intentos)

    // ---------- Secciones (RF-3) ----------

    @Test
    fun escriben_siempre_las_cinco_secciones_en_el_orden_de_rf3() {
        // Cambio del 2026-12-01 (RF-3, RF-3b): sin habilitación por sección.
        assertEquals(listOf("alerta", "plan_tratamiento", "trabajo_realizado", "odontograma", "radiografias"), SECCIONES_ESCRITURA)
    }

    @Test
    fun lo_que_la_web_todavia_no_acepta_queda_en_espera_y_no_rechazado() {
        // T23f (RF-35): una ruta que el servidor no conoce (404/405 sin código) o un servidor viejo con la sección apagada.
        val espera = EstadoEnvioOdontologia.EnEspera(MOTIVO_WEB_SIN_ESCRITURA, porPermiso = true)
        assertEquals(espera, clasificarErrorOdontologia(TobbException(404, null, "Not Found")))
        assertEquals(espera, clasificarErrorOdontologia(TobbException(405, null, "")))
        assertEquals(espera, clasificarErrorOdontologia(TobbException(403, "seccion_no_habilitada", "x")))
        assertEquals("En espera: la web todavía no acepta cambios desde la app", textoDelEstado(espera))
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true),
            clasificarErrorOdontologia(TobbException(404, "no_encontrado", "Ese trabajo ya no existe en la web")), "RF-41 sigue",
        )
    }

    @Test
    fun cada_accion_es_de_su_seccion() {
        assertEquals("alerta", AccionOdontologia.ALERTA.seccion)
        assertEquals("plan_tratamiento", AccionOdontologia.PLAN_FECHA.seccion)
        assertEquals("trabajo_realizado", AccionOdontologia.TRABAJO_EDITAR.seccion)
        assertEquals("radiografias", AccionOdontologia.RADIOGRAFIA_BAJA.seccion)
        assertNull(AccionOdontologia.CONSULTA_ALTA.seccion, "la consulta pide alguna sección, no una")
        assertNull(AccionOdontologia.FICHA.seccion, "la ficha del paciente nuevo, igual (spec 104, T23c)")
        // Los códigos son los tipos de envío del servidor (spec 108: los siete de ortodoncia, al final).
        assertEquals(
            listOf("consulta_alta", "alerta", "odontograma", "plan_alta", "plan_fecha", "plan_completado", "plan_texto", "plan_baja",
                "trabajo_alta", "trabajo_editar", "trabajo_baja", "radiografia_alta", "radiografia_baja", "ficha", "completar_ficha",
                "historia_medica", "examen_clinico", "examen_intrabucal", "cuota_alta", "cuotas_generar", "cuota_editar", "cuota_baja"),
            AccionOdontologia.entries.map { it.codigo },
        )
    }

    // ---------- Spec 108 (A2): las acciones de ortodoncia ----------

    @Test
    fun las_cuatro_secciones_de_ortodoncia_escriben_aparte_de_las_cinco_de_la_104() {
        assertEquals(listOf("historia_medica", "examen_clinico", "examen_intrabucal", "plan_pagos"), SECCIONES_ESCRITURA_ORTODONCIA)
        assertEquals(SECCIONES_ESCRITURA + SECCIONES_ESCRITURA_ORTODONCIA, SECCIONES_QUE_ESCRIBEN)
        assertEquals("historia_medica", AccionOdontologia.HISTORIA_MEDICA.seccion)
        assertEquals("examen_clinico", AccionOdontologia.EXAMEN_CLINICO.seccion)
        assertEquals("examen_intrabucal", AccionOdontologia.EXAMEN_INTRABUCAL.seccion)
        for (a in listOf(AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTAS_GENERAR, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA)) {
            assertEquals("plan_pagos", a.seccion, "$a")
            assertEquals(TIPO_CUOTA, seccionDelEnvio(a), "en el contador, la sección del catálogo ($a)")
        }
        assertEquals(TIPO_HISTORIA_MEDICA, seccionDelEnvio(AccionOdontologia.HISTORIA_MEDICA))
        assertEquals(TIPO_EXAMEN_CLINICO, seccionDelEnvio(AccionOdontologia.EXAMEN_CLINICO))
        assertEquals(TIPO_EXAMEN_INTRABUCAL, seccionDelEnvio(AccionOdontologia.EXAMEN_INTRABUCAL))
        assertTrue(SECCIONES_ESCRITURA_ORTODONCIA.containsAll(AccionOdontologia.entries.mapNotNull { it.seccion }.filterNot { it in SECCIONES_ESCRITURA }))
        assertTrue(AccionOdontologia.CUOTA_ALTA.esAlta && AccionOdontologia.CUOTAS_GENERAR.esAlta && AccionOdontologia.CUOTA_BAJA.esBaja)
        assertFalse(AccionOdontologia.HISTORIA_MEDICA.esAlta || AccionOdontologia.CUOTA_EDITAR.esAlta || AccionOdontologia.CUOTA_EDITAR.esBaja)
    }

    @Test
    fun las_claves_de_las_acciones_de_ortodoncia_las_acepta_el_servidor() {
        assertEquals("odo:disp:odw-historia_medica-7:historia_medica", claveDeEnvio("disp", "odw-historia_medica-7", AccionOdontologia.HISTORIA_MEDICA))
        assertEquals("odo:disp:odp-gabc:cuotas_generar", claveDeEnvio("disp", IdsOdontologiaPropios.generacion("abc"), AccionOdontologia.CUOTAS_GENERAR))
        for (a in AccionOdontologia.entries) assertTrue(CLAVE_VALIDA.matches(claveDeEnvio("disp", "odp-qabc", a, secuencia = 3)), "$a")
        assertEquals("odp-qabc", IdsOdontologiaPropios.cuota("abc"))
        assertTrue(esPropioOdontologia(IdsOdontologiaPropios.cuota("abc")))
    }

    @Test
    fun una_seccion_de_una_fila_que_no_salio_se_reemplaza_entera_con_el_ultimo_cambio() {
        // RF-15: la sección va entera; varios cambios seguidos que no salieron son un solo envío, con la consulta del último.
        val primero = envio("k1", AccionOdontologia.EXAMEN_CLINICO, "odw-examen_clinico-7", 1, datos = mapOf("check1" to "1", "check2" to "0"))
        val nuevo = envio("k2", AccionOdontologia.EXAMEN_CLINICO, "odw-examen_clinico-7", 2, consulta = "odw-c50", datos = mapOf("check1" to "0", "check2" to "1"))
        assertEquals(listOf(primero.copy(datos = nuevo.datos, consultaId = "odw-c50")), sumarALaCola(listOf(primero), nuevo))
        // Si ya salió, el nuevo va aparte; y otra sección no la reemplaza.
        val salido = primero.copy(estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), intentos = 1)
        assertEquals(listOf(salido, nuevo), sumarALaCola(listOf(salido), nuevo))
        val historia = envio("k3", AccionOdontologia.HISTORIA_MEDICA, "odw-historia_medica-7", 3, datos = mapOf("tratamiento_medico" to "si"))
        assertEquals(listOf(primero, historia), sumarALaCola(listOf(primero), historia))
        val otraHistoria = envio("k4", AccionOdontologia.HISTORIA_MEDICA, "odw-historia_medica-7", 4, datos = mapOf("tratamiento_medico" to "no"))
        assertEquals(listOf(primero, historia.copy(datos = otraHistoria.datos)), sumarALaCola(listOf(primero, historia), otraHistoria))
        val intrabucal = envio("k5", AccionOdontologia.EXAMEN_INTRABUCAL, "odw-examen_intrabucal-7", 5)
        assertEquals(listOf(intrabucal.copy(datos = mapOf("x" to "1"))), sumarALaCola(listOf(intrabucal), intrabucal.copy(clave = "k6", orden = 6, datos = mapOf("x" to "1"))))
    }

    private val cuotaNueva = mapOf("cuota" to "Cuota adicional", "valor" to "100.00", "descripcion" to "", "extra" to "", "fecha" to "2026-12-12", "pagado" to "0")

    @Test
    fun el_cambio_de_una_cuota_que_no_llego_a_la_web_se_suma_a_su_alta_y_si_no_va_aparte() {
        val alta = envio("k1", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1, datos = cuotaNueva)
        val cambio = envio("k2", AccionOdontologia.CUOTA_EDITAR, "odp-q1", 2, datos = mapOf("pagado" to "1", "descripcion" to "Seña"))
        assertEquals(listOf(alta.copy(datos = cuotaNueva + cambio.datos)), sumarALaCola(listOf(alta), cambio))
        // RF-20, RF-25: con el alta ya salida, o una cuota de la web, cada cambio es un envío aparte con solo sus campos.
        val altaSalida = alta.copy(estado = EstadoEnvioOdontologia.Enviando, intentos = 1)
        assertEquals(listOf(altaSalida, cambio), sumarALaCola(listOf(altaSalida), cambio))
        val deLaWeb = envio("k3", AccionOdontologia.CUOTA_EDITAR, "odw-q9", 3, datos = mapOf("descripcion" to "a"))
        val pagado = envio("k4", AccionOdontologia.CUOTA_EDITAR, "odw-q9", 4, datos = mapOf("pagado" to "1"))
        assertEquals(listOf(deLaWeb, pagado), sumarALaCola(listOf(deLaWeb), pagado), "no se pisan: cada uno lleva sus campos")
    }

    @Test
    fun borrar_una_cuota_que_nunca_llego_a_la_web_saca_su_alta_y_sus_cambios_sin_mandar_nada() {
        val alta = envio("k1", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1, datos = cuotaNueva)
        val cambioSalido = envio("k2", AccionOdontologia.CUOTA_EDITAR, "odp-q1", 2)
        val otro = envio("k3", AccionOdontologia.HISTORIA_MEDICA, "odw-historia_medica-7", 3)
        val baja = envio("k4", AccionOdontologia.CUOTA_BAJA, "odp-q1", 4)
        assertEquals(listOf(otro), sumarALaCola(listOf(alta, cambioSalido, otro), baja))
        // Una cuota de la web (o con el alta salida) se borra en la web: la baja va.
        val bajaWeb = envio("k5", AccionOdontologia.CUOTA_BAJA, "odw-q9", 5)
        assertEquals(listOf(otro, bajaWeb), sumarALaCola(listOf(otro), bajaWeb))
    }

    private val generadas = listOf(
        CuotaDelEnvio("odp-qa", cuotaNueva + ("cuota" to "Cuota inicial 1")),
        CuotaDelEnvio("odp-qb", cuotaNueva + ("cuota" to "Cuota mensual 1")),
    )

    @Test
    fun generar_es_un_solo_envio_con_todas_las_cuotas_y_sus_ids_del_dispositivo() {
        // RF-22, D2: un pedido, todas o ninguna; cada cuota con su id `odp-q…` para confirmarla después.
        val datos = datosDeGenerar(generadas)
        val e = envio("k1", AccionOdontologia.CUOTAS_GENERAR, IdsOdontologiaPropios.generacion("g"), 1, datos = datos)
        assertEquals(generadas, cuotasDelEnvio(e))
        assertEquals(emptyList(), cuotasDelEnvio(envio("k2", AccionOdontologia.CUOTA_ALTA, "odp-qa", 2, datos = cuotaNueva)))
        assertTrue(e.cubre("odp-g" + "g") && e.cubre("odp-qa") && e.cubre("odp-qb"))
        assertFalse(e.cubre("odp-qc"))
        // RF-29: cada cuota generada muestra el estado del envío de todas; la lectura no la pisa mientras tanto.
        val rechazado = e.copy(estado = EstadoEnvioOdontologia.Rechazado("Cuota 2: Valor: hasta 8 enteros y 2 decimales, sin negativos"))
        assertEquals(rechazado.estado, estadoVisible("odp-qb", listOf(rechazado)))
        assertFalse(seDejaPisar("odp-qa", listOf(rechazado)))
        assertEquals(listOf("k1"), clavesDeLaAccion("odp-qa", listOf(rechazado), AccionDeEnvio.DESCARTAR), "se descarta desde cualquiera de sus cuotas")
        assertEquals(listOf("k1"), clavesDeLaAccion("odp-qb", listOf(rechazado), AccionDeEnvio.REINTENTAR))
    }

    @Test
    fun el_cambio_y_la_baja_de_una_cuota_generada_que_no_salio_se_hacen_dentro_del_generar() {
        val gen = envio("k1", AccionOdontologia.CUOTAS_GENERAR, "odp-gg", 1, datos = datosDeGenerar(generadas))
        val cambio = envio("k2", AccionOdontologia.CUOTA_EDITAR, "odp-qb", 2, datos = mapOf("valor" to "250.50"))
        val conCambio = sumarALaCola(listOf(gen), cambio).single()
        assertEquals("k1", conCambio.clave)
        assertEquals(listOf(generadas[0], generadas[1].copy(campos = generadas[1].campos + ("valor" to "250.50"))), cuotasDelEnvio(conCambio))
        // La baja saca esa cuota (y sus cambios aparte); la última que queda saca el generar entero.
        val bajaA = envio("k3", AccionOdontologia.CUOTA_BAJA, "odp-qa", 3)
        val sinA = sumarALaCola(listOf(gen), bajaA).single()
        assertEquals(listOf(generadas[1]), cuotasDelEnvio(sinA))
        val bajaB = envio("k4", AccionOdontologia.CUOTA_BAJA, "odp-qb", 4)
        val otro = envio("k5", AccionOdontologia.EXAMEN_CLINICO, "odw-examen_clinico-7", 5)
        assertEquals(listOf(otro), sumarALaCola(listOf(sinA, otro), bajaB))
        // Con el generar ya salido (la web puede tenerlas), el cambio y la baja van aparte.
        val salido = gen.copy(estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), intentos = 1)
        assertEquals(listOf(salido, cambio), sumarALaCola(listOf(salido), cambio))
        assertEquals(listOf(salido, bajaA), sumarALaCola(listOf(salido), bajaA))
    }

    @Test
    fun la_cuota_que_ya_no_existe_en_la_web_se_rechaza_y_un_servidor_sin_la_108_queda_en_espera() {
        // RF-28, RF-41, RF-44.
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("Esa cuota ya no existe en la web", yaNoExiste = true),
            clasificarErrorOdontologia(TobbException(404, "no_encontrado", "Esa cuota ya no existe en la web")),
        )
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_WEB_SIN_ESCRITURA, porPermiso = true), clasificarErrorOdontologia(TobbException(404, null, "")))
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("Tratamiento médico tiene que ser «si» o «no»."),
            clasificarErrorOdontologia(TobbException(422, "validacion", "Tratamiento médico tiene que ser «si» o «no».")),
        )
    }

    // ---------- Ids y claves (RF-33, RF-50) ----------

    @Test
    fun los_ids_propios_empiezan_con_odp_y_no_se_confunden_con_los_de_la_web_ni_los_de_la_101() {
        assertEquals("odp-cabc", IdsOdontologiaPropios.consulta("abc"))
        assertEquals("odp-pabc", IdsOdontologiaPropios.plan("abc"))
        assertEquals("odp-tabc", IdsOdontologiaPropios.trabajo("abc"))
        assertEquals("odp-rabc", IdsOdontologiaPropios.radiografia("abc"))
        assertTrue(esPropioOdontologia("odp-tabc"))
        assertFalse(esPropioOdontologia("odw-t26"))
        assertFalse(esPropioOdontologia("3f2a9c1e-0000-4000-8000-000000000000"), "un id de la 101")
    }

    @Test
    fun la_clave_es_odo_dispositivo_id_local_y_accion() {
        assertEquals(
            "odo:3f2a9c1e-1111-4222-8333-444455556666:odp-t9b1:trabajo_alta",
            claveDeEnvio("3f2a9c1e-1111-4222-8333-444455556666", "odp-t9b1", AccionOdontologia.TRABAJO_ALTA),
        )
        // Lo que el servidor no acepta en una parte se cambia por «_»; un id local sin nada sirve igual.
        assertEquals("odo:disp_1:odw-c43:consulta_alta", claveDeEnvio("disp 1", "odw-c43", AccionOdontologia.CONSULTA_ALTA))
    }

    @Test
    fun la_clave_no_pasa_de_120_aunque_el_dispositivo_sea_largo_y_sigue_siendo_unica_por_dato_y_accion() {
        val larga = claveDeEnvio("d".repeat(200), "odp-t" + "x".repeat(40), AccionOdontologia.TRABAJO_EDITAR)
        assertTrue(larga.length <= LARGO_CLAVE_DE_ENVIO, larga)
        assertTrue(larga.endsWith(":odp-t${"x".repeat(40)}:trabajo_editar"))
        assertTrue(CLAVE_VALIDA.matches(larga))
        val otra = claveDeEnvio("d".repeat(200), "odp-t" + "x".repeat(40), AccionOdontologia.TRABAJO_BAJA)
        assertTrue(otra != larga)
    }

    @Test
    fun cada_envio_de_un_mismo_dato_tiene_su_propia_clave() {
        val a = claveDeEnvio("disp", "odw-p3", AccionOdontologia.PLAN_FECHA, secuencia = 1)
        val b = claveDeEnvio("disp", "odw-p3", AccionOdontologia.PLAN_FECHA, secuencia = 2)
        assertEquals("odo:disp:odw-p3.1:plan_fecha", a)
        assertTrue(a != b)
    }

    // ---------- Qué se manda (RF-20 a RF-27) ----------

    @Test
    fun la_alerta_sin_elegir_no_se_manda() {
        assertNull(datosDeAlerta(null, "algo"))
        assertEquals(mapOf("alerta" to "si", "alerta_descripcion" to "Penicilina"), datosDeAlerta(true, "Penicilina"))
        assertEquals(mapOf("alerta" to "no", "alerta_descripcion" to ""), datosDeAlerta(false, ""))
    }

    @Test
    fun el_odontograma_viaja_completo_en_el_formato_de_la_web() {
        val o = OdontogramaPaciente(
            piezas = mapOf(
                11 to EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.AZUL, Cara.CENTRO to ColorCara.ROJO), cruz = Cruz.NEGRA, casillero = "aB", tilde = true),
            ),
            tiempoEstimado = "3 meses",
            planTratamiento = "Limpieza",
        )
        val (cuadrados, circulos) = odontogramaParaLaWeb(o)
        assertEquals(PIEZAS_ODONTOGRAMA.size, cuadrados.size)
        assertEquals(PIEZAS_ODONTOGRAMA.map { "$it" }.toSet(), circulos.keys)
        assertEquals(JsonPrimitive(true), cuadrados["11"]!!.jsonObject["check"])
        assertEquals("aB", cuadrados["11"]!!.jsonObject["letras"]!!.jsonPrimitive.content)
        assertEquals(1, circulos["11"]!!.jsonObject["top"]!!.jsonPrimitive.int)
        assertEquals(0, circulos["11"]!!.jsonObject["bottom"]!!.jsonPrimitive.int)
        val centro = circulos["11"]!!.jsonObject["center"]!!.jsonObject
        assertEquals(2, centro["color"]!!.jsonPrimitive.int)
        assertEquals(2, centro["cruz"]!!.jsonPrimitive.int)
        // Una pieza en blanco, como la guarda la web.
        assertEquals("""{"check":false,"letras":null}""", cuadrados["48"].toString())
        assertEquals("""{"top":0,"left":0,"right":0,"bottom":0,"center":{"cruz":0,"color":0}}""", circulos["48"].toString())
    }

    @Test
    fun el_odontograma_ida_y_vuelta_por_la_web_queda_igual() {
        val o = OdontogramaPaciente(
            piezas = mapOf(
                26 to EstadoPieza(caras = mapOf(Cara.IZQUIERDA to ColorCara.ROJO), cruz = Cruz.ROJA),
                55 to EstadoPieza(casillero = "x", tilde = false),
            ),
            tiempoEstimado = "",
            planTratamiento = "Plan",
        )
        val (cuadrados, circulos) = odontogramaParaLaWeb(o)
        assertEquals(o, odontogramaDeLaWeb(cuadrados, circulos, o.tiempoEstimado, o.planTratamiento))
    }

    // ---------- Montos (RF-24, RF-24b) ----------

    @Test
    fun en_la_app_un_monto_acepta_hasta_8_enteros_y_2_decimales_sin_negativos() {
        assertEquals("1500", aceptarMontoConDecimales("1500", ""))
        assertEquals("1500,5", aceptarMontoConDecimales("1500,5", "1500"))
        assertEquals("1500.55", aceptarMontoConDecimales("1500.55", "1500.5"))
        assertEquals("", aceptarMontoConDecimales("", "7"))
        assertEquals("12345678,99", aceptarMontoConDecimales("12345678,99", "12345678,9"))
        assertEquals("1500,55", aceptarMontoConDecimales("1500,555", "1500,55"), "tres decimales: queda lo anterior")
        assertEquals("12345678", aceptarMontoConDecimales("123456789", "12345678"), "nueve enteros: queda lo anterior")
        assertEquals("10", aceptarMontoConDecimales("-10", "10"))
        assertEquals("10", aceptarMontoConDecimales("1.0.0", "10"))
        assertEquals("10", aceptarMontoConDecimales("1a", "10"))
        assertEquals(",5", aceptarMontoConDecimales(",5", ""), "se puede empezar por la coma")
    }

    @Test
    fun un_monto_cargado_se_pasa_a_centavos_y_al_texto_que_acepta_la_web() {
        assertEquals(150050L, centavosDeEntrada("1500,5"))
        assertEquals(150055L, centavosDeEntrada("1500.55"))
        assertEquals(0L, centavosDeEntrada(""))
        assertEquals(50L, centavosDeEntrada(",5"))
        assertEquals("1500.50", montoParaLaWeb(150050L))
        assertEquals("0.00", montoParaLaWeb(0L))
        assertEquals("-250.50", montoParaLaWeb(-25050L))
    }

    @Test
    fun un_monto_que_el_medico_no_toco_viaja_exacto_como_vino_de_la_web() {
        assertEquals(MontoAEnviar("-250.50", sinTocar = true), montoParaEnviar(nuevo = "250,50", original = "-250.50", tocado = false))
        assertEquals(MontoAEnviar("10.555", sinTocar = true), montoParaEnviar(nuevo = "10,56", original = "10.555", tocado = false))
        assertEquals(MontoAEnviar("300.00", sinTocar = false), montoParaEnviar(nuevo = "300", original = "-250.50", tocado = true))
        assertEquals(MontoAEnviar("300.00", sinTocar = false), montoParaEnviar(nuevo = "300", original = null, tocado = false), "una fila nueva no tiene monto de la web")
    }

    // ---------- Errores (RF-34, RF-35, RF-40, RF-41) ----------

    @Test
    fun las_fallas_transitorias_quedan_en_espera_con_reintento_automatico() {
        val casos = listOf(
            TobbException(0, "red", "sin red") to MOTIVO_SIN_CONEXION,
            TobbException(503, "tobb_caido", "x") to MOTIVO_SERVIDOR,
            TobbException(500, null, "x") to MOTIVO_SERVIDOR,
            TobbException(503, "subida_incompleta", "x") to MOTIVO_SERVIDOR,
            TobbException(429, "demasiados_pedidos", "x") to MOTIVO_DEMASIADOS_PEDIDOS,
            IllegalStateException("respuesta rota") to MOTIVO_SERVIDOR,
        )
        for ((e, motivo) in casos) {
            assertEquals(EstadoEnvioOdontologia.EnEspera(motivo, porPermiso = false), clasificarErrorOdontologia(e), "$e")
        }
    }

    @Test
    fun las_fallas_de_permiso_quedan_en_espera_hasta_abrir_la_hc_o_iniciar_sesion() {
        val casos = listOf(
            TobbException(403, "licencia_vencida", "x") to MOTIVO_LICENCIA_VENCIDA,
            TobbException(401, "token", "x") to MOTIVO_SESION_VENCIDA,
            TobbException(401, "sin_token", "x") to MOTIVO_SESION_VENCIDA,
            TobbException(403, "medico_no_vinculado", "x") to MOTIVO_NO_VINCULADO,
            TobbException(403, "medico_duplicado", "x") to MOTIVO_NO_VINCULADO,
            TobbException(403, "hc_no_habilitada", "x") to MOTIVO_HC_NO_HABILITADA,
            TobbException(403, "sin_permiso", "x") to MOTIVO_HC_NO_HABILITADA,
        )
        for ((e, motivo) in casos) {
            assertEquals(EstadoEnvioOdontologia.EnEspera(motivo, porPermiso = true), clasificarErrorOdontologia(e), "${e.codigo}")
        }
        assertEquals("En espera: licencia de odontología vencida", textoDelEstado(clasificarErrorOdontologia(TobbException(403, "licencia_vencida", "x"))))
        assertEquals("En espera: iniciá sesión de nuevo", textoDelEstado(clasificarErrorOdontologia(TobbException(401, "token", "x"))))
    }

    @Test
    fun los_rechazos_de_la_web_no_se_reintentan_solos_y_dicen_el_mensaje_de_la_web() {
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("Haber: El monto no puede ser negativo"),
            clasificarErrorOdontologia(TobbException(422, "validacion", "Haber: El monto no puede ser negativo")),
        )
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true),
            clasificarErrorOdontologia(TobbException(404, "no_encontrado", "Ese trabajo ya no existe en la web")),
        )
        assertEquals("No se pudo enviar: Ese trabajo ya no existe en la web", textoDelEstado(EstadoEnvioOdontologia.Rechazado("Ese trabajo ya no existe en la web", yaNoExiste = true)))
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_FUERA_DE_CARTERA), clasificarErrorOdontologia(TobbException(403, "no_corresponde", "x")))
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_ARCHIVO_MUY_GRANDE), clasificarErrorOdontologia(TobbException(413, "archivo_muy_grande", "x")))
        assertEquals("No se pudo enviar: el paciente ya no está en tu cartera", textoDelEstado(EstadoEnvioOdontologia.Rechazado(MOTIVO_FUERA_DE_CARTERA)))
        assertEquals("No se pudo enviar: el servidor no acepta archivos de ese tamaño", textoDelEstado(EstadoEnvioOdontologia.Rechazado(MOTIVO_ARCHIVO_MUY_GRANDE)))
        assertEquals(EstadoEnvioOdontologia.Rechazado(MOTIVO_SIN_MENSAJE), clasificarErrorOdontologia(TobbException(422, "validacion", " ")))
    }

    @Test
    fun el_409_es_un_conflicto_con_la_version_de_la_web() {
        val cuerpo = JsonObject(mapOf("codigo" to JsonPrimitive("conflicto"), "version" to JsonPrimitive("2026-11-22 16:37:48")))
        assertEquals(
            EstadoEnvioOdontologia.Conflicto("2026-11-22 16:37:48"),
            clasificarErrorOdontologia(TobbException(409, "conflicto", "La web tiene cambios más nuevos", cuerpo = cuerpo)),
        )
        assertEquals("La web tiene cambios más nuevos", textoDelEstado(EstadoEnvioOdontologia.Conflicto(null)))
    }

    // ---------- Estados visibles y «se deja pisar» (RF-30, RF-37, RF-38) ----------

    @Test
    fun cada_dato_muestra_el_estado_de_su_envio_mas_importante() {
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_FECHA, "odw-p3", 1),
            envio("k2", AccionOdontologia.PLAN_TEXTO, "odw-p3", 2, estado = EstadoEnvioOdontologia.Rechazado("x")),
            envio("k3", AccionOdontologia.ALERTA, "odw-alerta-7", 3, estado = EstadoEnvioOdontologia.Enviando),
            envio("k4", AccionOdontologia.TRABAJO_BAJA, "odw-t9", 4, estado = EstadoEnvioOdontologia.Descartado),
        )
        assertEquals(EstadoEnvioOdontologia.Rechazado("x"), estadoVisible("odw-p3", envios))
        assertEquals(EstadoEnvioOdontologia.Enviando, estadoVisible("odw-alerta-7", envios))
        assertNull(estadoVisible("odw-t9", envios), "lo descartado no tiene estado: se ve lo de la web")
        assertNull(estadoVisible("odw-p4", envios), "sin envío: es lo de la web")
        assertEquals(3, pendientesDelPaciente(envios))
        assertEquals("Falta enviar", textoDelEstado(EstadoEnvioOdontologia.Pendiente))
        assertEquals("Enviando", textoDelEstado(EstadoEnvioOdontologia.Enviando))
        assertEquals("No se pudo enviar: x", textoDelEstado(EstadoEnvioOdontologia.Rechazado("x")))
    }

    @Test
    fun la_lectura_no_pisa_un_dato_con_envio_pendiente_rechazado_o_en_conflicto() {
        for (estado in listOf(
            EstadoEnvioOdontologia.Pendiente, EstadoEnvioOdontologia.Enviando, EstadoEnvioOdontologia.EnEspera("x", false),
            EstadoEnvioOdontologia.Rechazado("x"), EstadoEnvioOdontologia.Conflicto(null),
        )) {
            assertFalse(seDejaPisar("odw-p3", listOf(envio("k", AccionOdontologia.PLAN_FECHA, "odw-p3", 1, estado = estado))), "$estado")
        }
        assertTrue(seDejaPisar("odw-p3", listOf(envio("k", AccionOdontologia.PLAN_FECHA, "odw-p3", 1, estado = EstadoEnvioOdontologia.Descartado))))
        assertTrue(seDejaPisar("odw-p3", listOf(envio("k", AccionOdontologia.PLAN_FECHA, "odw-p4", 1))))
        assertTrue(seDejaPisar("odw-p3", emptyList()))
    }

    // ---------- Cola: juntar cambios y orden (RF-16, RF-31) ----------

    @Test
    fun un_cambio_nuevo_de_lo_mismo_reemplaza_al_que_todavia_no_salio() {
        val primero = envio("k1", AccionOdontologia.ALERTA, "odw-alerta-7", 1, datos = mapOf("alerta" to "si"))
        val nuevo = envio("k9", AccionOdontologia.ALERTA, "odw-alerta-7", 9, datos = mapOf("alerta" to "no"))
        assertEquals(listOf(primero.copy(datos = mapOf("alerta" to "no"))), sumarALaCola(listOf(primero), nuevo))
    }

    @Test
    fun un_cambio_no_reemplaza_a_uno_que_ya_salio_porque_la_web_podria_haberlo_aplicado() {
        val salido = envio("k1", AccionOdontologia.ALERTA, "odw-alerta-7", 1, estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), intentos = 1)
        val nuevo = envio("k9", AccionOdontologia.ALERTA, "odw-alerta-7", 9, datos = mapOf("alerta" to "no"))
        assertEquals(listOf(salido, nuevo), sumarALaCola(listOf(salido), nuevo))
        val enviando = envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p3", 1, estado = EstadoEnvioOdontologia.Enviando)
        val otro = envio("k9", AccionOdontologia.PLAN_TEXTO, "odw-p3", 9)
        assertEquals(listOf(enviando, otro), sumarALaCola(listOf(enviando), otro))
    }

    @Test
    fun cambios_distintos_del_plan_salen_cada_uno_por_separado() {
        val fecha = envio("k1", AccionOdontologia.PLAN_FECHA, "odw-p3", 1)
        val texto = envio("k2", AccionOdontologia.PLAN_TEXTO, "odw-p3", 2)
        assertEquals(listOf(fecha, texto), sumarALaCola(listOf(fecha), texto))
    }

    @Test
    fun la_edicion_de_una_fila_que_todavia_no_llego_a_la_web_se_suma_a_su_alta() {
        val alta = envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1", 1, datos = mapOf("fecha" to "2026-11-01", "trabajo_realizado" to "A", "debe" to "100.00", "haber" to "0.00"))
        val edicion = envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odp-t1", 2, datos = mapOf("fecha" to "2026-11-02", "trabajo_realizado" to "A2", "debe" to "200.00", "haber" to "0.00"))
        assertEquals(listOf(alta.copy(datos = edicion.datos)), sumarALaCola(listOf(alta), edicion))
        val altaPlan = envio("k3", AccionOdontologia.PLAN_ALTA, "odp-p1", 3, datos = mapOf("trabajo_realizar" to "x", "fecha" to "2026-11-01"))
        val cambio = envio("k4", AccionOdontologia.PLAN_FECHA, "odp-p1", 4, datos = mapOf("fecha" to "2026-12-01"))
        assertEquals(listOf(altaPlan.copy(datos = mapOf("trabajo_realizar" to "x", "fecha" to "2026-12-01"))), sumarALaCola(listOf(altaPlan), cambio))
    }

    @Test
    fun borrar_una_fila_que_nunca_llego_a_la_web_saca_su_alta_y_sus_cambios_sin_mandar_nada() {
        val alta = envio("k1", AccionOdontologia.PLAN_ALTA, "odp-p1", 1)
        val cambio = envio("k2", AccionOdontologia.PLAN_COMPLETADO, "odp-p1", 2)
        val otro = envio("k3", AccionOdontologia.ALERTA, "odw-alerta-7", 3)
        val baja = envio("k4", AccionOdontologia.PLAN_BAJA, "odp-p1", 4)
        assertEquals(listOf(otro), sumarALaCola(listOf(alta, cambio, otro), baja))
        // Si el alta ya salió, la web puede tenerla: la baja va.
        val altaSalida = alta.copy(estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), intentos = 1)
        assertEquals(listOf(altaSalida, cambio, otro, baja), sumarALaCola(listOf(altaSalida, cambio, otro), baja))
    }

    @Test
    fun la_consulta_sale_antes_que_lo_que_cuelga_de_ella_y_lo_demas_en_el_orden_en_que_se_hizo() {
        val cambioPrimero = envio("k1", AccionOdontologia.ALERTA, "odw-alerta-7", 1, consulta = "odp-c1")
        val alta = envio("k2", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 2, consulta = null)
        val otro = envio("k3", AccionOdontologia.PLAN_TEXTO, "odw-p3", 3)
        val plan = planDeEnvio(listOf(otro, cambioPrimero, alta))
        assertEquals(listOf("k2", "k1", "k3"), plan.aEnviar.map { it.clave })
        assertTrue(plan.bloqueados.isEmpty())
    }

    @Test
    fun lo_que_cuelga_de_una_consulta_que_espera_su_alta_queda_en_espera_y_de_una_rechazada_no_se_pudo_enviar() {
        val altaEnEspera = envio("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1, consulta = null, estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_LICENCIA_VENCIDA, true))
        val cambio = envio("k2", AccionOdontologia.ALERTA, "odw-alerta-7", 2, consulta = "odp-c1")
        val plan = planDeEnvio(listOf(altaEnEspera, cambio))
        assertEquals(emptyList(), plan.aEnviar.map { it.clave }, "el alta espera un permiso: no sale sola")
        assertEquals(listOf("k1", "k2"), planDeEnvio(listOf(altaEnEspera, cambio), conPermisos = true).aEnviar.map { it.clave }, "al abrir la HC sale el alta y lo que cuelga de ella")
        assertEquals(mapOf("k2" to EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_LA_CONSULTA, porPermiso = false)), plan.bloqueados)
        assertEquals("En espera: falta crear la consulta en la web", textoDelEstado(plan.bloqueados.getValue("k2")))

        for (estado in listOf(EstadoEnvioOdontologia.Rechazado("x"), EstadoEnvioOdontologia.Descartado)) {
            val p = planDeEnvio(listOf(altaEnEspera.copy(estado = estado), cambio))
            assertEquals(emptyList(), p.aEnviar.map { it.clave })
            assertEquals(mapOf("k2" to EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA)), p.bloqueados)
        }
        assertEquals("No se pudo enviar: la consulta no se creó en la web", textoDelEstado(EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA)))
        // Sin el alta en la cola y con la consulta todavía del dispositivo, no hay cómo mandarlo.
        assertEquals(mapOf("k2" to EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA)), planDeEnvio(listOf(cambio)).bloqueados)
    }

    @Test
    fun lo_rechazado_lo_descartado_y_lo_que_espera_un_permiso_no_salen_solos() {
        val rechazado = envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p3", 1, estado = EstadoEnvioOdontologia.Rechazado("x"))
        val descartado = envio("k2", AccionOdontologia.PLAN_FECHA, "odw-p3", 2, estado = EstadoEnvioOdontologia.Descartado)
        val conflicto = envio("k3", AccionOdontologia.ALERTA, "odw-alerta-7", 3, estado = EstadoEnvioOdontologia.Conflicto(null))
        val permiso = envio("k4", AccionOdontologia.ODONTOGRAMA, "odw-odontograma-7", 4, estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_LICENCIA_VENCIDA, true))
        val transitorio = envio("k5", AccionOdontologia.TRABAJO_BAJA, "odw-t9", 5, estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false))
        val lista = listOf(rechazado, descartado, conflicto, permiso, transitorio)
        assertEquals(listOf("k5"), planDeEnvio(lista).aEnviar.map { it.clave })
        assertEquals(listOf("k4", "k5"), planDeEnvio(lista, conPermisos = true).aEnviar.map { it.clave }, "al abrir la HC o iniciar sesión")
    }

    // ---------- Radiografías (RF-26) ----------

    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val rar = "Rar!".encodeToByteArray() + byteArrayOf(0x1A, 0x07, 0x00)

    @Test
    fun la_radiografia_se_valida_en_el_orden_y_con_los_textos_de_la_web() {
        assertNull(validarRadiografiaParaEnviar("placa.JPG", jpg, "", ""))
        assertNull(validarRadiografiaParaEnviar("estudio.zip", zip, "t", "d"))
        assertNull(validarRadiografiaParaEnviar("estudio.rar", rar, "t", "d"))
        assertEquals("Error de validación: The titulo may not be greater than 255 characters.", validarRadiografiaParaEnviar("placa.jpg", jpg, "x".repeat(256), ""))
        assertEquals(
            "Error de validación: The titulo may not be greater than 255 characters. | The descripcion may not be greater than 1000 characters.",
            validarRadiografiaParaEnviar(null, null, "x".repeat(256), "y".repeat(1001)),
            "los textos van antes que el archivo",
        )
        assertEquals("Debe seleccionar un archivo", validarRadiografiaParaEnviar(null, null, "", ""))
        assertEquals("El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: pdf", validarRadiografiaParaEnviar("informe.pdf", jpg, "", ""))
        assertEquals("El archivo no puede ser mayor a 10MB. Tamaño actual: 10MB", validarRadiografiaParaEnviar("p.png", ByteArray(10_485_761) { 0 }, "", ""))
        assertEquals("El archivo no puede ser mayor a 50MB. Tamaño actual: 51.5MB", validarRadiografiaParaEnviar("e.zip", ByteArray(54_001_664) { 0 }, "", ""))
        assertEquals("El archivo no es una imagen válida", validarRadiografiaParaEnviar("p.jpg", zip, "", ""))
        assertEquals("El archivo ZIP o RAR no es válido", validarRadiografiaParaEnviar("e.zip", jpg, "", ""))
    }

    @Test
    fun los_largos_de_titulo_y_descripcion_se_cuentan_en_caracteres_como_la_web() {
        assertNull(validarRadiografiaParaEnviar("p.jpg", jpg, "ñ".repeat(255), "á".repeat(1000)))
    }
}
