package com.salud360.core.data.pediatria

import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Corrección de la validación de la spec 011 (RF-37, RF-46, RF-52 a RF-54): de qué consulta sale cada internación pendiente y
 * cuándo, y qué pasa con las que dejó la versión anterior sin ítem. Sin red ni base. Datos inventados.
 */
class InternacionesPediatriaTest {

    private val paciente = "p-1"

    private fun item(id: String, consulta: String, remoto: String = "", origen: String = FichaAntecedente.ORIGEN_APP) =
        FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, consulta, "", remoto, 1, origen = origen)

    private fun internacion(id: String, item: String? = null, remoto: String = "", consulta: String? = null, motivo: String = "Neumonía") =
        RegistroClinico(id, paciente, consulta, "pediatria", "internacion",
            campos = buildMap { put("motivo", motivo); item?.let { put("_item", it) } }, remotoId = remoto)

    private val fichas = listOf(item("f-a", "c-a"), item("f-b", "c-b", remoto = "124")).associateBy { it.id }

    @Test
    fun cada_internacion_tiene_su_destino() {
        assertEquals(DestinoDeInternacion.Actualizacion, destinoDeInternacion(internacion("r1", item = "f-a", remoto = "900"), fichas), "RF-54")
        assertEquals(DestinoDeInternacion.ConSuItem("c-a", listo = false), destinoDeInternacion(internacion("r2", item = "f-a"), fichas))
        assertEquals(DestinoDeInternacion.ConSuItem("c-b", listo = true), destinoDeInternacion(internacion("r3", item = "f-b"), fichas))
        assertEquals(DestinoDeInternacion.DeLaVersionAnterior, destinoDeInternacion(internacion("r4"), fichas), "sin ítem")
        assertEquals(DestinoDeInternacion.DeLaVersionAnterior, destinoDeInternacion(internacion("r5", item = "f-no-esta"), fichas), "ítem que ya no está")
    }

    @Test
    fun sale_solo_con_la_consulta_de_su_item_y_cuando_el_item_tiene_id_en_la_web() {
        val todas = listOf(internacion("r-a", item = "f-a"), internacion("r-b", item = "f-b"), internacion("r-act", item = "f-a", remoto = "900"), internacion("r-vieja"))
        assertEquals(listOf("r-b", "r-act"), internacionesQueSalenCon("c-b", todas, fichas).map { it.id })
        assertEquals(listOf("r-act"), internacionesQueSalenCon("c-a", todas, fichas).map { it.id }, "la de c-a espera a que su ítem tenga id")
        assertEquals(listOf("r-act"), internacionesQueSalenCon("c-otra", todas, fichas).map { it.id }, "nunca con la consulta que drena")
    }

    @Test
    fun el_cierre_espera_solo_las_internaciones_de_esa_consulta() {
        val todas = listOf(internacion("r-a", item = "f-a"), internacion("r-b", item = "f-b"), internacion("r-vieja"))
        assertTrue(hayInternacionesDeLaConsulta("c-a", todas, fichas))
        assertTrue(hayInternacionesDeLaConsulta("c-b", todas, fichas))
        assertFalse(hayInternacionesDeLaConsulta("c-otra", todas, fichas), "ni la vieja del paciente ni las de otras consultas")
    }

    @Test
    fun la_consulta_con_la_que_se_programa_el_envio_es_la_de_su_item() {
        assertEquals("c-a", consultaDeLaInternacion(internacion("r-a", item = "f-a", consulta = null), fichas))
        assertEquals(null, consultaDeLaInternacion(internacion("r-vieja"), fichas))
        assertEquals("c-x", consultaDeLaInternacion(internacion("r-vieja", consulta = "c-x"), fichas))
    }

    // ---------------------------------------------------------------- las de la versión anterior (RF-52, RF-53)

    private fun consulta(id: String, dia: Int) = Consulta(id, paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, dia), EstadoConsulta.ABIERTA)

    @Test
    fun sin_consulta_que_se_envie_van_al_aviso_para_copiar() {
        val pasos = transicionInternacionesViejas(listOf(internacion("r-v", motivo = "Bronquiolitis")), emptyList()) { null }
        val paso = pasos.single() as PasoInternacionVieja.AvisoYLimpiar
        assertEquals("r-v", paso.registroId)
        assertEquals("Internación: Motivo: Bronquiolitis", paso.texto)
    }

    @Test
    fun la_que_paso_al_aviso_queda_marcada_como_no_enviada_y_la_marca_no_viaja() {
        val r = internacion("r-v")
        assertFalse(noSeEnvioALaWeb(r))
        val marcada = marcarNoEnviada(r)
        assertTrue(noSeEnvioALaWeb(marcada))
        assertTrue(marcada.campos.keys.filter { !it.startsWith("_") } == r.campos.keys.filter { !it.startsWith("_") }, "solo un campo interno (no viaja)")
    }

    @Test
    fun con_una_consulta_que_se_envia_sin_item_esperan_y_con_item_se_cuelgan_de_el() {
        val viejas = listOf(internacion("r-v"))
        val c = consulta("c-1", 29)
        assertEquals(listOf(PasoInternacionVieja.Esperar("r-v", "c-1")), transicionInternacionesViejas(viejas, listOf(c)) { null })
        assertEquals(listOf(PasoInternacionVieja.Adjuntar("r-v", "f-1")),
            transicionInternacionesViejas(viejas, listOf(c)) { if (it.id == "c-1") item("f-1", "c-1") else null })
    }

    @Test
    fun una_vieja_con_su_consulta_anotada_solo_va_a_esa() {
        val vieja = internacion("r-v", consulta = "c-vieja")
        val pasos = transicionInternacionesViejas(listOf(vieja), listOf(consulta("c-1", 29))) { item("f-1", it.id) }
        assertTrue(pasos.single() is PasoInternacionVieja.AvisoYLimpiar, "su consulta ya no se envía")
    }

    @Test
    fun las_viejas_cuentan_para_el_aviso_de_nuevo_item_de_la_consulta() {
        assertTrue(esperaNuevoItemEn(internacion("r-v"), "c-1"))
        assertTrue(esperaNuevoItemEn(internacion("r-v", consulta = "c-1"), "c-1"))
        assertFalse(esperaNuevoItemEn(internacion("r-v", consulta = "c-otra"), "c-1"))
    }
}
