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
        // Los códigos son los tipos de envío del servidor.
        assertEquals(
            listOf("consulta_alta", "alerta", "odontograma", "plan_alta", "plan_fecha", "plan_completado", "plan_texto", "plan_baja",
                "trabajo_alta", "trabajo_editar", "trabajo_baja", "radiografia_alta", "radiografia_baja", "ficha", "completar_ficha"),
            AccionOdontologia.entries.map { it.codigo },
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
