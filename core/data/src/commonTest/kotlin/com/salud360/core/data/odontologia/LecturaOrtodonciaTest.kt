package com.salud360.core.data.odontologia

import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lo que se lee del bloque `ortodoncia` y de las consultas de ortodoncia de la web (spec 105, T4; RF-1, RF-3, RF-20, RF-30,
 * RF-38 a RF-40): ids propios, «sin cargar» frente a una fila con todo sin marcar, las cuotas y las marcas guardadas en
 * `paciente_extra`. Datos inventados.
 */
class LecturaOrtodonciaTest {

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    // ---------- Ids (RF-55 de la 102) ----------

    @Test
    fun cada_seccion_nueva_tiene_su_id_odw_por_ficha_y_cada_cuota_el_suyo() {
        assertEquals("odw-historia_medica-1", IdsOdontologiaWeb.historiaMedica(1))
        assertEquals("odw-examen_clinico-1", IdsOdontologiaWeb.examenClinico(1))
        assertEquals("odw-examen_intrabucal-1", IdsOdontologiaWeb.examenIntrabucal(1))
        assertEquals("odw-q7", IdsOdontologiaWeb.cuota(7))
        assertEquals(7L, remotoIdDeLaWeb(IdsOdontologiaWeb.cuota(7)))
        val ids = listOf(
            IdsOdontologiaWeb.historiaMedica(1), IdsOdontologiaWeb.examenClinico(1), IdsOdontologiaWeb.examenIntrabucal(1),
            IdsOdontologiaWeb.cuota(1), IdsOdontologiaWeb.consulta(1), IdsOdontologiaWeb.plan(1), IdsOdontologiaWeb.trabajo(1),
            IdsOdontologiaWeb.radiografia(1), IdsOdontologiaWeb.archivoRadiografia(1), IdsOdontologiaWeb.alerta(1), IdsOdontologiaWeb.odontograma(1),
        )
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all(::esDeLaWebOdontologia))
        // Las de una sola fila van por ficha, como la alerta: no tienen id de fila de la web.
        assertNull(remotoIdDeLaWeb(IdsOdontologiaWeb.historiaMedica(1)))
    }

    @Test
    fun las_secciones_nuevas_se_guardan_con_el_id_de_su_seccion_del_catalogo() {
        assertEquals(
            listOf("odo_historia_medica", "odo_examen_clinico", "odo_examen_intrabucal", "odo_plan_pagos"),
            listOf(TIPO_HISTORIA_MEDICA, TIPO_EXAMEN_CLINICO, TIPO_EXAMEN_INTRABUCAL, TIPO_CUOTA),
        )
        assertEquals(TIPOS_DE_ORTODONCIA, setOf(TIPO_HISTORIA_MEDICA, TIPO_EXAMEN_CLINICO, TIPO_EXAMEN_INTRABUCAL, TIPO_CUOTA))
    }

    @Test
    fun las_columnas_son_las_de_la_web_en_su_orden() {
        assertEquals((1..8).map { "check$it" }, CASILLAS_HISTORIA_MEDICA)
        assertEquals(24, CASILLAS_EXAMEN_CLINICO.size)
        assertEquals("estructura_simetrica", CASILLAS_EXAMEN_CLINICO.first()); assertEquals("nariz_pequena", CASILLAS_EXAMEN_CLINICO.last())
        assertEquals(29, CASILLAS_EXAMEN_INTRABUCAL.size)
        assertEquals("encias_normal", CASILLAS_EXAMEN_INTRABUCAL.first()); assertEquals("mordida_cruzada_post", CASILLAS_EXAMEN_INTRABUCAL.last())
        assertEquals(CASILLAS_EXAMEN_CLINICO.size, CASILLAS_EXAMEN_CLINICO.toSet().size)
        assertEquals(CASILLAS_EXAMEN_INTRABUCAL.size, CASILLAS_EXAMEN_INTRABUCAL.toSet().size)
    }

    // ---------- Secciones de una fila (RF-3, RF-32b, RF-36) ----------

    @Test
    fun sin_cargar_es_sin_cargar_aunque_vengan_otras_claves() {
        assertEquals(SeccionDeOrtodoncia.SinCargar, historiaMedicaDeLaWeb(json("""{"sin_cargar": true}""")))
        assertEquals(SeccionDeOrtodoncia.SinCargar, examenDeLaWeb(json("""{"sin_cargar": true, "id": 4, "encias_normal": true}"""), CASILLAS_EXAMEN_INTRABUCAL))
    }

    @Test
    fun la_historia_medica_guarda_las_casillas_y_los_textos_tal_cual() {
        val s = historiaMedicaDeLaWeb(json(
            """{"sin_cargar": false, "id": 12, "check1": true, "check2": false, "check3": false, "check4": false, "check5": false,
               "check6": false, "check7": false, "check8": true, "tratamiento_medico": " Si ",
               "comentario_historia_medica": "Ibuprofeno\nOmeprazol", "consulta_id": 36,
               "created_at": "2026-01-02 10:00:00", "updated_at": "2026-01-03 10:00:00"}""",
        ))
        val fila = assertIs<SeccionDeOrtodoncia.ConFila>(s)
        assertEquals(12L, fila.remotoId); assertEquals(36L, fila.consultaId)
        assertEquals("1", fila.campos["check1"]); assertEquals("0", fila.campos["check2"]); assertEquals("1", fila.campos["check8"])
        // RF-32b: el texto tal cual, sin normalizar (la regla de qué se marca es de la pantalla).
        assertEquals(" Si ", fila.campos[CAMPO_TRATAMIENTO_MEDICO])
        assertEquals("Ibuprofeno\nOmeprazol", fila.campos[CAMPO_MEDICACION])
    }

    @Test
    fun una_fila_con_todo_sin_marcar_es_una_fila_y_no_sin_cargar() {
        val campos = CASILLAS_EXAMEN_CLINICO.joinToString(",") { "\"$it\": false" }
        val fila = assertIs<SeccionDeOrtodoncia.ConFila>(examenDeLaWeb(json("""{"sin_cargar": false, "id": 3, $campos, "consulta_id": null}"""), CASILLAS_EXAMEN_CLINICO))
        assertEquals(CASILLAS_EXAMEN_CLINICO.associateWith { "0" }, fila.campos)
        assertNull(fila.consultaId)
    }

    @Test
    fun casillas_contradictorias_quedan_como_vienen_y_una_que_falta_no_se_inventa() {
        val fila = assertIs<SeccionDeOrtodoncia.ConFila>(
            examenDeLaWeb(json("""{"sin_cargar": false, "id": 3, "estructura_simetrica": true, "estructura_asimetrica": 1}"""), CASILLAS_EXAMEN_CLINICO),
        )
        assertEquals(mapOf("estructura_simetrica" to "1", "estructura_asimetrica" to "1"), fila.campos)
    }

    @Test
    fun la_medicacion_vacia_viene_vacia_y_la_que_no_vino_o_es_null_no_viene() {
        // Spec 108 RF-16b: el vacío reemplaza lo ya traído; lo que no vino, no.
        fun campos(t: String) = assertIs<SeccionDeOrtodoncia.ConFila>(historiaMedicaDeLaWeb(json("""{"sin_cargar": false, "id": 1$t}"""))).campos
        assertEquals("", campos(""", "comentario_historia_medica": """"")[CAMPO_MEDICACION])
        assertFalse(CAMPO_MEDICACION in campos(""))
        assertFalse(CAMPO_MEDICACION in campos(""", "comentario_historia_medica": null"""))
    }

    @Test
    fun la_consulta_de_referencia_en_cero_o_rara_queda_vacia() {
        assertNull(assertIs<SeccionDeOrtodoncia.ConFila>(historiaMedicaDeLaWeb(json("""{"sin_cargar": false, "id": 1, "consulta_id": 0}"""))).consultaId)
        assertNull(assertIs<SeccionDeOrtodoncia.ConFila>(historiaMedicaDeLaWeb(json("""{"sin_cargar": false, "id": 1, "consulta_id": "x"}"""))).consultaId)
    }

    @Test
    fun lo_que_no_se_entiende_no_es_ni_fila_ni_sin_cargar() {
        for (t in listOf("""{}""", """{"sin_cargar": false}""", """{"sin_cargar": false, "id": 0}""", """{"id": 5}""", """{"sin_cargar": "no", "id": 5}""")) {
            assertEquals(SeccionDeOrtodoncia.NoSeEntiende, historiaMedicaDeLaWeb(json(t)), t)
        }
    }

    // ---------- Cuotas del plan de pagos (RF-4, RF-34, RF-35) ----------

    @Test
    fun la_cuota_guarda_el_valor_exacto_con_su_signo_y_pagado() {
        val c = assertIs<CuotaLeida>(cuotaDeLaWeb(7, "Cuota 1", "15000.50", "Seña", "", "2026-02-01", pagado = true))
        assertEquals(IdsOdontologiaWeb.cuota(7), c.id); assertEquals(LocalDate(2026, 2, 1), c.fecha)
        assertEquals("1500050", c.campos[CAMPO_VALOR_CENTAVOS]); assertEquals("15000.50", c.campos[CAMPO_VALOR_WEB])
        assertEquals("Cuota 1", c.campos[CAMPO_CUOTA]); assertEquals("Seña", c.campos[CAMPO_DESCRIPCION_CUOTA]); assertEquals("", c.campos[CAMPO_EXTRA])
        assertEquals("1", c.campos[CAMPO_PAGADO]); assertEquals("7", c.campos[CAMPO_ALTA_CUOTA])
        assertEquals("-25050", cuotaDeLaWeb(8, "", "-250.50", "", "", "2026-02-01", pagado = false)!!.campos[CAMPO_VALOR_CENTAVOS])
        assertEquals("0", cuotaDeLaWeb(9, "", "0.00", "", "", "2026-02-01", pagado = false)!!.campos[CAMPO_PAGADO])
    }

    @Test
    fun una_cuota_sin_la_clave_de_descripcion_o_extra_no_la_pone_y_una_vacia_si() {
        // Spec 108 RF-16b: lo vacío reemplaza lo ya traído; lo que no vino, no.
        val sinClaves = cuotaDeLaWeb(7, "Cuota 1", "100.00", null, null, "2026-02-01", pagado = false)!!.campos
        assertFalse(CAMPO_DESCRIPCION_CUOTA in sinClaves); assertFalse(CAMPO_EXTRA in sinClaves)
        val vacias = cuotaDeLaWeb(7, "Cuota 1", "100.00", "", "", "2026-02-01", pagado = false)!!.campos
        assertEquals("" to "", vacias[CAMPO_DESCRIPCION_CUOTA] to vacias[CAMPO_EXTRA])
    }

    @Test
    fun una_cuota_sin_fecha_se_guarda_sin_fecha_y_una_con_valor_raro_no_se_guarda() {
        assertNull(cuotaDeLaWeb(7, "", "100.00", "", "", null, pagado = false)!!.fecha)
        assertNull(cuotaDeLaWeb(7, "", "100.00", "", "", "2026-02-30", pagado = false)!!.fecha)
        assertNull(cuotaDeLaWeb(7, "", "1,5", "", "", "2026-02-01", pagado = false))
        assertNull(cuotaDeLaWeb(7, "", "", "", "", "2026-02-01", pagado = false))
    }

    // ---------- Consultas de ortodoncia y bloque guardados en paciente_extra (RF-1, RF-20, RF-36, RF-36b) ----------

    @Test
    fun el_tipo_de_la_web_dice_si_es_de_ortodoncia_y_sin_tipo_no_se_sabe() {
        assertEquals(true, esConsultaDeOrtodoncia(1))
        assertEquals(false, esConsultaDeOrtodoncia(5))
        assertEquals(false, esConsultaDeOrtodoncia(2))
        assertNull(esConsultaDeOrtodoncia(null))
    }

    private fun extra(clave: String, valor: String, especialidad: String = "odontologia") = PacienteExtra("p1", especialidad, clave, valor)

    @Test
    fun las_consultas_de_ortodoncia_salen_de_sus_marcas() {
        val extras = listOf(
            extra(claveDeConsultaDeOrtodoncia("odw-c42"), "1"), extra(claveDeConsultaDeOrtodoncia("odw-c43"), "1"),
            extra("odo_ausente_odw-c42", "2026-12-11"), extra(claveDeConsultaDeOrtodoncia("odw-c44"), "1", especialidad = "clinica"),
        )
        assertEquals(setOf("odw-c42", "odw-c43"), consultasDeOrtodoncia(extras))
        assertTrue(consultasDeOrtodoncia(emptyList()).isEmpty())
    }

    @Test
    fun el_bloque_llego_solo_si_llego_para_la_ficha_vinculada() {
        val vinculo = extra(PacientesHcRepository.EXTRA_HC_PACIENTE_ID, "1")
        assertTrue(llegoElBloqueDeOrtodoncia(listOf(vinculo, extra(EXTRA_BLOQUE_ORTODONCIA, "1"))))
        assertFalse(llegoElBloqueDeOrtodoncia(listOf(vinculo)), "servidor viejo: nunca llegó")
        assertFalse(llegoElBloqueDeOrtodoncia(listOf(vinculo, extra(EXTRA_BLOQUE_ORTODONCIA, "2"))), "llegó para otra ficha")
        assertFalse(llegoElBloqueDeOrtodoncia(listOf(extra(EXTRA_BLOQUE_ORTODONCIA, "1"))), "sin vínculo")
        // La clave del bloque no se confunde con la de una consulta.
        assertFalse(EXTRA_BLOQUE_ORTODONCIA.startsWith(PREFIJO_CONSULTA_ORTODONCIA))
    }
}
