package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.CabeceraDeConsulta
import com.salud360.core.data.hcgeneral.EdicionDeConsulta
import com.salud360.core.data.hcgeneral.cabeceraDeConsulta
import com.salud360.core.data.hcgeneral.edicionConLaWeb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lo que la pantalla de odontología decide con la escritura (spec 104, T18, RF-1, RF-3, RF-30, RF-51): qué sección se edita,
 * qué dice la cabecera y el estado de envío de la alerta y el odontograma. Sin secciones que escriban, todo como la 102.
 */
class EscrituraEnPantallaTest {

    @Test
    fun sin_escritura_no_escribe_ninguna_seccion() {
        val e = EstadoDeEscrituraHc()
        assertFalse(e.escribeAlguna)
        assertEquals(0, e.pendientes)
        assertFalse(e.escribe("alerta"))
    }

    @Test
    fun cada_seccion_se_edita_solo_si_escribe_y_sin_la_web_como_la_101() {
        assertFalse(seccionEnSoloLectura("alerta", soloLecturaDeLaWeb = false, secciones = emptyList()), "sin URL: la 101, editable")
        for (s in SECCIONES_ESCRITURA) {
            assertTrue(seccionEnSoloLectura(s, soloLecturaDeLaWeb = true, secciones = emptyList()), "sin secciones: la 102, todo en solo lectura ($s)")
        }
        assertFalse(seccionEnSoloLectura("alerta", soloLecturaDeLaWeb = true, secciones = listOf("alerta")))
        assertTrue(seccionEnSoloLectura("plan_tratamiento", soloLecturaDeLaWeb = true, secciones = listOf("alerta")), "las demás siguen en solo lectura")
    }

    @Test
    fun la_seccion_que_no_escribe_dice_solo_lectura_solo_si_otra_escribe() {
        assertEquals("Solo lectura", etiquetaDeSeccion("plan_tratamiento", soloLecturaDeLaWeb = true, secciones = listOf("alerta")))
        assertNull(etiquetaDeSeccion("alerta", soloLecturaDeLaWeb = true, secciones = listOf("alerta")))
        assertNull(etiquetaDeSeccion("plan_tratamiento", soloLecturaDeLaWeb = true, secciones = emptyList()), "la 102: lo dice la cabecera de la consulta")
        assertNull(etiquetaDeSeccion("plan_tratamiento", soloLecturaDeLaWeb = false, secciones = emptyList()))
    }

    @Test
    fun la_cabecera_cuenta_los_envios_que_faltan_de_toda_la_hc_del_paciente() {
        assertEquals("Todo enviado a la web", textoDePendientes(0))
        assertEquals("1 cambio sin enviar", textoDePendientes(1))
        assertEquals("3 cambios sin enviar", textoDePendientes(3))
        val envios = listOf(
            EnvioOdontologia("k1", AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odw-c42", orden = 1),
            EnvioOdontologia("k2", AccionOdontologia.PLAN_TEXTO, "p1", "odw-p5", "odw-c42", orden = 2, estado = EstadoEnvioOdontologia.Descartado),
            EnvioOdontologia("k3", AccionOdontologia.PLAN_ALTA, "p1", "odp-p1", "odw-c40", orden = 3),
        )
        assertEquals(EstadoDeEscrituraHc(listOf("alerta"), pendientes = 2), estadoDeEscrituraHc(listOf("alerta"), envios))
    }

    @Test
    fun la_cabecera_deja_de_decir_solo_lectura_cuando_alguna_seccion_escribe() {
        assertEquals(CabeceraDeConsulta.PENDIENTES_DE_ENVIO, cabeceraDeConsulta(soloLectura = true, seccionesEditablesEnLectura = true, soloLecturaConLaWeb = true, escribeAlguna = true))
        assertEquals(CabeceraDeConsulta.CANDADO, cabeceraDeConsulta(soloLectura = true, seccionesEditablesEnLectura = true, soloLecturaConLaWeb = true, escribeAlguna = false), "la 102")
        assertEquals(CabeceraDeConsulta.INDICADOR_DE_GUARDADO, cabeceraDeConsulta(soloLectura = true, seccionesEditablesEnLectura = true, soloLecturaConLaWeb = false, escribeAlguna = false), "la 101")
        assertEquals(CabeceraDeConsulta.CANDADO, cabeceraDeConsulta(soloLectura = true, seccionesEditablesEnLectura = false, soloLecturaConLaWeb = false), "las demás HC")
    }

    @Test
    fun con_la_web_ninguna_consulta_de_odontologia_se_cierra_ni_se_reabre() {
        val abierta = EdicionDeConsulta(soloLectura = false, puedeCerrar = true, puedeReabrir = false)
        val cerrada = EdicionDeConsulta(soloLectura = true, puedeCerrar = false, puedeReabrir = true)
        assertEquals(EdicionDeConsulta(soloLectura = true, puedeCerrar = false, puedeReabrir = false), edicionConLaWeb(abierta, soloLecturaConLaWeb = true))
        assertEquals(EdicionDeConsulta(soloLectura = true, puedeCerrar = false, puedeReabrir = false), edicionConLaWeb(cerrada, soloLecturaConLaWeb = true))
        assertEquals(cerrada, edicionConLaWeb(cerrada, soloLecturaConLaWeb = false), "sin la web, como siempre")
    }

    @Test
    fun la_alerta_y_el_odontograma_muestran_el_estado_de_su_envio() {
        val envios = listOf(
            EnvioOdontologia("k1", AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odw-c42", orden = 1, estado = EstadoEnvioOdontologia.Enviando),
            EnvioOdontologia("k2", AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odw-c42", orden = 2, estado = EstadoEnvioOdontologia.Rechazado("x")),
        )
        assertEquals(EstadoEnvioOdontologia.Rechazado("x"), estadoDeLaAccion(envios, AccionOdontologia.ALERTA))
        assertNull(estadoDeLaAccion(envios, AccionOdontologia.ODONTOGRAMA))
        assertEquals("No se pudo enviar: x", estadoDeLaAccion(envios, AccionOdontologia.ALERTA)?.let(::textoDelEstado))
    }

    // ---------- Montos de la pantalla (T20, RF-24, RF-24b, RF-52) ----------

    @Test
    fun con_la_web_los_montos_tienen_hasta_2_decimales_y_van_en_centavos_y_sin_la_web_enteros_como_la_101() {
        assertEquals("1500,5", aceptarMontoDeEntrada("1500,5", "1500", conDecimales = true))
        assertEquals("1500", aceptarMontoDeEntrada("1500,5", "1500", conDecimales = false), "la 101: solo enteros")
        assertEquals(150050L, valorDeEntrada("1500,5", conDecimales = true))
        assertEquals(1500L, valorDeEntrada("1500", conDecimales = false))
        assertEquals(150050L - 25L, saldoDeEntrada("1500,5", "0,25", conDecimales = true))
        assertEquals("1500,50", textoInicialDeMonto(150050L, conDecimales = true))
        assertEquals("-250,50", textoInicialDeMonto(-25050L, conDecimales = true))
        assertEquals("1000", textoInicialDeMonto(1000L, conDecimales = false))
    }

    @Test
    fun un_monto_que_el_medico_no_toco_vuelve_exacto_aunque_sea_negativo() {
        assertEquals(-25050L, valorDeEdicion("-250,50", original = -25050L, conDecimales = true), "sin tocar: el de la web")
        assertEquals(160000L, valorDeEdicion("1600", original = 150050L, conDecimales = true))
        assertEquals(0L, valorDeEdicion("", original = 150050L, conDecimales = true), "vaciado: 0")
        assertEquals(700L, valorDeEdicion("700", original = 500L, conDecimales = false))
    }

    // ---------- Rechazos y conflictos (T22, RF-16, RF-34, RF-40) ----------

    @Test
    fun un_rechazo_ofrece_reintentar_y_descartar_y_un_conflicto_ver_lo_de_la_web_y_enviar_igual() {
        assertEquals(listOf(AccionDeEnvio.REINTENTAR, AccionDeEnvio.DESCARTAR), accionesDeEnvio(EstadoEnvioOdontologia.Rechazado("x")))
        assertEquals(listOf(AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL), accionesDeEnvio(EstadoEnvioOdontologia.Conflicto("v")))
        for (e in listOf(null, EstadoEnvioOdontologia.Pendiente, EstadoEnvioOdontologia.Enviando, EstadoEnvioOdontologia.EnEspera("x", false), EstadoEnvioOdontologia.Descartado)) {
            assertTrue(accionesDeEnvio(e).isEmpty(), "$e no ofrece nada")
        }
        assertEquals(listOf("Reintentar", "Descartar", "Ver lo de la web", "Enviar igual"), AccionDeEnvio.entries.map { it.texto })
    }

    @Test
    fun cada_accion_va_a_los_envios_del_dato_en_ese_estado() {
        val envios = listOf(
            EnvioOdontologia("k1", AccionOdontologia.PLAN_TEXTO, "p1", "odw-p5", "odw-c42", orden = 1, estado = EstadoEnvioOdontologia.Rechazado("x")),
            EnvioOdontologia("k2", AccionOdontologia.PLAN_FECHA, "p1", "odw-p5", "odw-c42", orden = 2, estado = EstadoEnvioOdontologia.Rechazado("y")),
            EnvioOdontologia("k3", AccionOdontologia.PLAN_COMPLETADO, "p1", "odw-p5", "odw-c42", orden = 3),
            EnvioOdontologia("k4", AccionOdontologia.ODONTOGRAMA, "p1", "odw-odontograma-7", "odw-c42", orden = 4, estado = EstadoEnvioOdontologia.Conflicto("v")),
        )
        assertEquals(listOf("k1", "k2"), clavesDeLaAccion("odw-p5", envios, AccionDeEnvio.DESCARTAR))
        assertEquals(listOf("k1", "k2"), clavesDeLaAccion("odw-p5", envios, AccionDeEnvio.REINTENTAR))
        assertEquals(listOf("k4"), clavesDeLaAccion("odw-odontograma-7", envios, AccionDeEnvio.VER_LO_DE_LA_WEB))
        assertEquals(listOf("k4"), clavesDeLaAccion("odw-odontograma-7", envios, AccionDeEnvio.ENVIAR_IGUAL))
        assertTrue(clavesDeLaAccion("odw-p5", envios, AccionDeEnvio.ENVIAR_IGUAL).isEmpty())
    }

    @Test
    fun reintentar_lo_que_esperaba_la_consulta_vuelve_a_intentar_su_alta() {
        val envios = listOf(
            EnvioOdontologia("kc", AccionOdontologia.CONSULTA_ALTA, "p1", "odp-cabc", null, orden = 1, estado = EstadoEnvioOdontologia.Rechazado("x")),
            EnvioOdontologia("ka", AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odp-cabc", orden = 2, estado = EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA)),
        )
        assertEquals(listOf("kc", "ka"), clavesDeLaAccion("odw-alerta-7", envios, AccionDeEnvio.REINTENTAR))
        assertEquals(listOf("ka"), clavesDeLaAccion("odw-alerta-7", envios, AccionDeEnvio.DESCARTAR), "descartar solo lo del dato")
    }

    @Test
    fun descartar_el_alta_de_una_fila_del_dispositivo_la_oculta_y_lo_demas_vuelve_a_lo_de_la_web() {
        fun e(accion: AccionOdontologia, dato: String) = EnvioOdontologia("k", accion, "p1", dato, "odw-c42", orden = 1)
        assertTrue(ocultaAlDescartar(e(AccionOdontologia.PLAN_ALTA, "odp-p1")))
        assertTrue(ocultaAlDescartar(e(AccionOdontologia.TRABAJO_ALTA, "odp-t1")))
        assertTrue(ocultaAlDescartar(e(AccionOdontologia.RADIOGRAFIA_ALTA, "odp-r1")))
        assertFalse(ocultaAlDescartar(e(AccionOdontologia.CONSULTA_ALTA, "odp-cabc")), "la consulta queda: su alta se puede reintentar desde lo que cuelga")
        assertFalse(ocultaAlDescartar(e(AccionOdontologia.PLAN_TEXTO, "odw-p5")))
        assertFalse(ocultaAlDescartar(e(AccionOdontologia.TRABAJO_BAJA, "odw-t5")))
        // RF-41: la fila que la web ya no tiene deja de verse al descartar.
        assertTrue(ocultaAlDescartar(e(AccionOdontologia.TRABAJO_EDITAR, "odw-t5").copy(estado = EstadoEnvioOdontologia.Rechazado("x", yaNoExiste = true))))
        assertFalse(ocultaAlDescartar(e(AccionOdontologia.TRABAJO_EDITAR, "odw-t5").copy(estado = EstadoEnvioOdontologia.Rechazado("x"))))
    }
}
