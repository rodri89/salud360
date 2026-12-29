package com.salud360.core.data.pediatria

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T11 (RF-55 a RF-58, D17, D18): la versión del servidor de pediatría sale de la marca `version_antecedentes` de las
 * respuestas, se recuerda por servidor, puede ser desconocida y se averigua antes de mandar antecedentes.
 */
class VersionDelServidorPediatriaTest {

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    @Test
    fun la_marca_dice_si_el_servidor_esta_actualizado() {
        assertEquals(VersionServidor.ACTUALIZADO, versionDesdeRespuesta(json("""{"ok": true, "version_antecedentes": 2, "consulta": {}}""")))
        assertEquals(VersionServidor.ACTUALIZADO, versionDesdeRespuesta(json("""{"ok": true, "version_antecedentes": 3}""")), "una versión posterior también")
        // Sin la marca (o con una anterior a la 2) el servidor es viejo, también si antes estaba actualizado (RF-55).
        assertEquals(VersionServidor.VIEJO, versionDesdeRespuesta(json("""{"ok": true, "consulta": {}}""")))
        assertEquals(VersionServidor.VIEJO, versionDesdeRespuesta(json("""{"ok": true, "version_antecedentes": 1}""")))
        assertEquals(VersionServidor.VIEJO, versionDesdeRespuesta(json("""{"ok": true, "version_antecedentes": "x"}""")))
    }

    @Test
    fun una_respuesta_que_no_es_de_exito_no_dice_nada() {
        assertNull(versionDesdeRespuesta(null))
        assertNull(versionDesdeRespuesta(json("""{"ok": false, "codigo": "token"}""")))
        assertNull(versionDesdeRespuesta(json("""{"codigo": "tobb_caido"}""")))
    }

    @Test
    fun se_recuerda_por_servidor_como_texto_y_sin_dato_es_desconocida() {
        assertEquals("pediatria.antecedentes.version.https://pediatria.ejemplo/api", claveDeVersion("https://pediatria.ejemplo/api/"))
        for (v in VersionServidor.entries) assertEquals(v, versionDesdeTexto(v.name))
        assertEquals(VersionServidor.DESCONOCIDA, versionDesdeTexto(null))
        assertEquals(VersionServidor.DESCONOCIDA, versionDesdeTexto("otra cosa"))
    }

    @Test
    fun antes_de_mandar_antecedentes_se_averigua_si_es_desconocida_o_no_se_verifico_en_la_sesion() {
        assertTrue(hayQueAveriguar(VersionServidor.DESCONOCIDA, verificadaEnLaSesion = false, hayAntecedentesParaMandar = true))
        assertTrue(hayQueAveriguar(VersionServidor.ACTUALIZADO, verificadaEnLaSesion = false, hayAntecedentesParaMandar = true), "RF-58")
        assertTrue(hayQueAveriguar(VersionServidor.VIEJO, verificadaEnLaSesion = false, hayAntecedentesParaMandar = true), "pudo actualizarse")
        assertFalse(hayQueAveriguar(VersionServidor.ACTUALIZADO, verificadaEnLaSesion = true, hayAntecedentesParaMandar = true))
        assertFalse(hayQueAveriguar(VersionServidor.VIEJO, verificadaEnLaSesion = true, hayAntecedentesParaMandar = true))
        assertFalse(hayQueAveriguar(VersionServidor.DESCONOCIDA, verificadaEnLaSesion = false, hayAntecedentesParaMandar = false), "las demás secciones se envían igual")
    }

    @Test
    fun con_desconocida_se_deja_cargar_como_con_el_actualizado_y_con_el_viejo_solo_leer() {
        assertTrue(sePuedeCargar(VersionServidor.ACTUALIZADO))
        assertTrue(sePuedeCargar(VersionServidor.DESCONOCIDA), "D17")
        assertFalse(sePuedeCargar(VersionServidor.VIEJO))
        assertEquals("Antecedentes solo para leer: el servidor de pediatría todavía no está actualizado", AVISO_SERVIDOR_VIEJO)
    }

    // ---------------------------------------------------------------- envío y cierre (RF-46, D18)

    @Test
    fun con_el_servidor_actualizado_se_mandan_los_antecedentes_y_el_cierre_espera_a_que_se_confirmen() {
        assertEquals(DecisionDeEnvio(mandarAntecedentes = true, cierreSale = false, aviso = null), decisionDeEnvio(VersionServidor.ACTUALIZADO, hayPendientes = true))
        assertEquals(DecisionDeEnvio(mandarAntecedentes = false, cierreSale = true, aviso = null), decisionDeEnvio(VersionServidor.ACTUALIZADO, hayPendientes = false))
    }

    @Test
    fun con_version_desconocida_que_no_se_pudo_averiguar_no_se_manda_nada_y_el_cierre_espera() {
        assertEquals(DecisionDeEnvio(mandarAntecedentes = false, cierreSale = false, aviso = null), decisionDeEnvio(VersionServidor.DESCONOCIDA, hayPendientes = true))
        assertEquals(DecisionDeEnvio(mandarAntecedentes = false, cierreSale = true, aviso = null), decisionDeEnvio(VersionServidor.DESCONOCIDA, hayPendientes = false))
    }

    @Test
    fun con_el_servidor_viejo_el_cierre_sale_y_los_antecedentes_quedan_pendientes_con_aviso() {
        assertEquals(DecisionDeEnvio(mandarAntecedentes = false, cierreSale = true, aviso = AVISO_SERVIDOR_VIEJO), decisionDeEnvio(VersionServidor.VIEJO, hayPendientes = true))
        assertEquals(DecisionDeEnvio(mandarAntecedentes = false, cierreSale = true, aviso = null), decisionDeEnvio(VersionServidor.VIEJO, hayPendientes = false))
    }
}
