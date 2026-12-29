package com.salud360.core.data.network.hc

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Spec 012, T4: el bloque `desarrollo_paciente` de `GET consultas/{id}` y `edad_meses` de `GET consultas`, leídos con el
 * cliente de siempre (`HcApiClient`, que ignora claves desconocidas). Respuestas con la forma del contrato de
 * `md/API_SALUD360_PEDIATRIA.md` del repo de pediatría; datos inventados.
 */
class HcDesarrolloPacienteDtoTest {

    private val api = HcApiClient("http://127.0.0.1:1", "pediatria")

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    private val conBloque = json(
        """
        {"ok": true, "consulta": {"id": 88, "paciente_id": 55, "medico_id": 9, "edad_meses": 9},
         "secciones": {"desarrollo": {"dm_93": "1"}},
         "desarrollo_paciente": {
           "version": 1,
           "valores": {"dm_93": {"valor": "1", "consulta_id": "88", "fecha": "2026-03-20"},
                       "dm_70": {"valor": "0", "consulta_id": "80", "fecha": "2025-12-20"}},
           "tramos": {"80": 6, "88": 9}
         }}
        """,
    )

    @Test
    fun lee_el_bloque_completo() {
        val b = api.leerOpcional(HcDesarrolloPaciente.serializer(), conBloque, "desarrollo_paciente")!!
        assertEquals(1, b.version)
        assertEquals(HcValorDesarrollo("1", "88", "2026-03-20"), b.valores["dm_93"])
        assertEquals(HcValorDesarrollo("0", "80", "2025-12-20"), b.valores["dm_70"])
        assertEquals(mapOf("80" to 6, "88" to 9), b.tramos)
    }

    @Test
    fun el_bloque_vacio_es_de_objetos_vacios() {
        val vacio = json("""{"ok": true, "desarrollo_paciente": {"version": 1, "valores": {}, "tramos": {}}}""")
        assertEquals(HcDesarrolloPaciente(1, emptyMap(), emptyMap()), api.leerOpcional(HcDesarrolloPaciente.serializer(), vacio, "desarrollo_paciente"))
    }

    @Test
    fun un_servidor_sin_el_bloque_no_lo_trae() {
        assertNull(api.leerOpcional(HcDesarrolloPaciente.serializer(), json("""{"ok": true, "secciones": {}}"""), "desarrollo_paciente"))
    }

    @Test
    fun un_bloque_de_otra_version_con_claves_nuevas_se_lee_igual() {
        val futuro = json(
            """{"ok": true, "desarrollo_paciente": {"version": 2, "nuevo": true,
                "valores": {"dm_93": {"valor": "1", "consulta_id": "88", "fecha": "2026-03-20", "extra": 1}}, "tramos": {}}}""",
        )
        val b = api.leerOpcional(HcDesarrolloPaciente.serializer(), futuro, "desarrollo_paciente")!!
        assertEquals(2, b.version)
        assertEquals("1", b.valores["dm_93"]?.valor)
    }

    @Test
    fun la_consulta_trae_edad_meses_y_sin_ella_queda_null() {
        val r = json(
            """{"ok": true, "consultas": [
                {"id": 88, "paciente_id": 55, "medico_id": 9, "tipo": "control", "fecha": "2026-03-20", "estado": "CERRADA", "edad_meses": 9},
                {"id": 90, "paciente_id": 55, "medico_id": 9, "edad_meses": -2},
                {"id": 91, "paciente_id": 55, "medico_id": 9}]}""",
        )
        val consultas = api.leerOpcional(ListSerializer(HcConsulta.serializer()), r, "consultas")!!
        assertEquals(listOf(9, -2, null), consultas.map { it.edadMeses })
    }
}
