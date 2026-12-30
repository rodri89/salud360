package com.salud360.core.data.consultorio

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec 010: formato de color, tipo de letra, estilo informado por turnos, formulario, cuerpo y contraste WCAG. Datos inventados. */
class EstiloReglasTest {

    // ---------- Color (RF-7, RF-8, D17) ----------

    @Test
    fun color_con_o_sin_numeral_y_sin_distinguir_mayusculas() {
        assertEquals("#1a5276", normalizarColor("#1A5276"))
        assertEquals("#1a5276", normalizarColor("1a5276"))
        assertEquals("#abcdef", normalizarColor("ABCDEF"))
        assertEquals("#000000", normalizarColor("#000000"))
    }

    @Test
    fun colores_invalidos_como_en_turnos() {
        assertNull(normalizarColor(null))
        assertNull(normalizarColor(""))
        assertNull(normalizarColor("#fff"), "tres dígitos")
        assertNull(normalizarColor("red"), "nombre")
        assertNull(normalizarColor("#1a52766"), "siete dígitos")
        assertNull(normalizarColor("##1a5276"))
        assertNull(normalizarColor("#1g5276"))
        assertNull(normalizarColor(" #1a5276"), "turnos no recorta espacios")
        assertNull(normalizarColor("#1a5276\n"))
    }

    @Test
    fun aviso_de_color_invalido_solo_para_los_invalidos() {
        assertEquals(
            "Color inválido: usá seis dígitos hexadecimales, por ejemplo #1a5276",
            errorDelColor("#fff"),
        )
        assertNull(errorDelColor("#1A5276"))
    }

    // ---------- Tipo de letra ----------

    @Test
    fun los_siete_tipos_de_letra_con_el_valor_css_de_la_web() {
        assertEquals(
            listOf(
                "Arial, sans-serif", "Helvetica, sans-serif", "'Times New Roman', serif", "Georgia, serif",
                "Verdana, sans-serif", "'Trebuchet MS', sans-serif", "'Segoe UI', sans-serif",
            ),
            TipoDeLetra.entries.map { it.css },
        )
        assertEquals(
            listOf("Arial", "Helvetica", "Times New Roman", "Georgia", "Verdana", "Trebuchet MS", "Segoe UI"),
            TipoDeLetra.entries.map { it.nombre },
        )
        assertEquals(TipoDeLetra.GEORGIA, TipoDeLetra.porCss("Georgia, serif"))
        assertNull(TipoDeLetra.porCss("Georgia"), "solo el valor CSS exacto")
        assertNull(TipoDeLetra.porCss("georgia, serif"))
    }

    // ---------- Estilo informado (D8, RF-50) ----------

    private fun conConfig(config: JsonObject) = buildJsonObject { put("id", 5); put("config", config) }

    private val completo = buildJsonObject {
        put("color_primario", "#1A1A1A")
        put("color_secundario", "2e86c1")
        put("color_terciario", "#85c1e9")
        put("titulo_color", "#FFFFFF")
        put("subtitulo_color", "#d4e6f1")
        put("titulo_tipo_letra", "Georgia, serif")
    }

    @Test
    fun sin_la_clave_config_es_sin_dato() {
        assertEquals(EstiloInformado.SinDato, estiloInformadoDe(buildJsonObject { put("id", 5) }))
    }

    @Test
    fun config_nulo_es_sin_estilo_propio() {
        val obj = buildJsonObject { put("id", 5); put("config", JsonNull) }
        assertEquals(EstiloInformado.SinEstiloPropio, estiloInformadoDe(obj))
    }

    @Test
    fun estilo_completo_se_normaliza() {
        val informado = assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(conConfig(completo)))
        assertEquals(
            EstiloDelConsultorio("#1a1a1a", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1", TipoDeLetra.GEORGIA),
            informado.valores,
        )
        assertTrue(informado.camposInvalidos.isEmpty())
    }

    @Test
    fun estilo_a_medias_marca_los_faltantes_y_los_invalidos_en_orden() {
        val config = buildJsonObject {
            put("color_primario", "#1a5276")
            put("color_secundario", "red")
            put("titulo_color", 123)
            put("subtitulo_color", "#d4e6f1")
            put("titulo_tipo_letra", "Comic Sans")
            put("otra_clave", "se ignora")
        }
        val informado = assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(conConfig(config)))
        assertEquals("#1a5276", informado.valores.primario)
        assertNull(informado.valores.secundario)
        assertNull(informado.valores.terciario)
        assertNull(informado.valores.titulo, "un número no es un color")
        assertEquals("#d4e6f1", informado.valores.subtitulo)
        assertNull(informado.valores.tipoDeLetra)
        assertEquals(
            listOf(
                CampoDelEstilo.COLOR_SECUNDARIO, CampoDelEstilo.COLOR_TERCIARIO, CampoDelEstilo.COLOR_TITULO,
                CampoDelEstilo.TIPO_DE_LETRA,
            ),
            informado.camposInvalidos,
        )
    }

    @Test
    fun objeto_vacio_es_estilo_a_medias_no_sin_estilo_propio() {
        val informado = assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(conConfig(JsonObject(emptyMap()))))
        assertEquals(CampoDelEstilo.entries, informado.camposInvalidos)
    }

    @Test
    fun config_que_no_es_objeto_ni_nulo_es_estilo_a_medias() {
        val obj = buildJsonObject { put("config", JsonPrimitive("{\"color_primario\":\"#000000\"}")) }
        val informado = assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(obj))
        assertEquals(CampoDelEstilo.entries, informado.camposInvalidos)
    }

    @Test
    fun la_consulta_publica_trae_el_estilo_en_otra_clave() {
        val obj = buildJsonObject { put("id", 5); put("nombre", "Consultorio Inventado"); put("estilo", JsonNull) }
        assertEquals(EstiloInformado.SinEstiloPropio, estiloInformadoDe(obj, clave = "estilo"))
        assertEquals(EstiloInformado.SinDato, estiloInformadoDe(obj))
    }

    // ---------- Formulario (RF-2, RF-3) ----------

    // Cambiado a propósito por la spec 010 (cambio del 2026-12-28, RF-61c y RF-61d): el punto de partida ya no son los
    // valores por defecto del formulario de la web, sino los colores iniciales de la app.
    @Test
    fun los_colores_iniciales_de_la_app() {
        assertEquals(
            ValoresDelEstilo("#2c7b90", "#303f9f", "#009688", "#ffffff", "#ffffff", TipoDeLetra.ARIAL),
            COLORES_INICIALES_DE_LA_APP,
        )
    }

    @Test
    fun con_los_colores_iniciales_ninguno_de_los_cuatro_pares_avisa() {
        assertEquals(emptyList(), avisosDeContraste(COLORES_INICIALES_DE_LA_APP))
        assertEquals(4.8, contraste("#ffffff", "#2c7b90")!!, 0.05)
        assertEquals(9.0, contraste("#ffffff", "#303f9f")!!, 0.05)
    }

    @Test
    fun sin_estilo_propio_arranca_con_los_colores_de_la_app_y_la_leyenda_nueva() {
        val formulario = valoresDelFormulario(EstiloInformado.SinEstiloPropio)
        assertEquals(COLORES_INICIALES_DE_LA_APP, formulario.valores)
        assertEquals(
            "Sin estilo propio: la web de turnos usa los colores del sitio y la app, los suyos. Estos son los colores de la app como punto de partida.",
            formulario.leyenda,
        )
        assertNull(formulario.aviso)
    }

    @Test
    fun estilo_a_medias_completa_con_los_valores_por_defecto_y_avisa() {
        val config = buildJsonObject {
            put("color_primario", "#111111")
            put("color_secundario", "#222222")
            put("titulo_color", "#333333")
            put("subtitulo_color", "#444444")
        }
        val formulario = valoresDelFormulario(estiloInformadoDe(conConfig(config)))
        assertEquals(
            // RF-61d: el campo faltante con su color inicial de la app (antes, `#85c1e9` de la web).
            ValoresDelEstilo("#111111", "#222222", "#009688", "#333333", "#444444", TipoDeLetra.ARIAL),
            formulario.valores,
        )
        assertNull(formulario.leyenda)
        assertEquals("Turnos no tiene un valor válido para: color terciario, tipo de letra", formulario.aviso)
    }

    @Test
    fun estilo_completo_sin_leyenda_ni_aviso() {
        val formulario = valoresDelFormulario(estiloInformadoDe(conConfig(completo)))
        assertEquals(
            ValoresDelEstilo("#1a1a1a", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1", TipoDeLetra.GEORGIA),
            formulario.valores,
        )
        assertNull(formulario.leyenda)
        assertNull(formulario.aviso)
    }

    @Test
    fun sin_dato_muestra_los_colores_iniciales_sin_leyenda() {
        val formulario = valoresDelFormulario(EstiloInformado.SinDato)
        assertEquals(COLORES_INICIALES_DE_LA_APP, formulario.valores)
        assertNull(formulario.leyenda)
        assertNull(formulario.aviso)
    }

    @Test
    fun todos_los_nombres_de_campo_para_el_aviso() {
        assertEquals(
            listOf("color primario", "color secundario", "color terciario", "color del título", "color del subtítulo", "tipo de letra"),
            CampoDelEstilo.entries.map { it.etiqueta },
        )
        assertEquals(
            listOf("color_primario", "color_secundario", "color_terciario", "titulo_color", "subtitulo_color", "titulo_tipo_letra"),
            CampoDelEstilo.entries.map { it.clave },
        )
    }

    // ---------- Cuerpo para guardar (RF-11, RF-13) ----------

    @Test
    fun cuerpo_con_los_seis_valores_normalizados() {
        val cuerpo = cuerpoParaGuardar(ValoresDelEstilo("1A5276", "#2E86C1", "85c1e9", "#FFFFFF", "D4E6F1", TipoDeLetra.TREBUCHET_MS))
        val estilo = cuerpo["estilo"]!!.jsonObject
        assertEquals(
            buildJsonObject {
                put("color_primario", "#1a5276")
                put("color_secundario", "#2e86c1")
                put("color_terciario", "#85c1e9")
                put("titulo_color", "#ffffff")
                put("subtitulo_color", "#d4e6f1")
                put("titulo_tipo_letra", "'Trebuchet MS', sans-serif")
            },
            estilo,
        )
        assertEquals(CampoDelEstilo.entries.map { it.clave }, estilo.keys.toList(), "en el orden de la web")
    }

    @Test
    fun volver_al_estilo_por_defecto_manda_estilo_nulo() {
        assertEquals(buildJsonObject { put("estilo", JsonNull) }, cuerpoParaGuardar(null))
    }

    @Test
    fun un_color_invalido_no_arma_cuerpo() {
        assertFailsWith<IllegalArgumentException> {
            cuerpoParaGuardar(COLORES_INICIALES_DE_LA_APP.copy(terciario = "#fff"))
        }
    }

    // ---------- Contraste (RF-10, RF-22) ----------

    @Test
    fun contraste_wcag_de_valores_conocidos() {
        assertEquals(21.0, contraste("#000000", "#ffffff")!!, 0.001)
        assertEquals(21.0, contraste("#FFFFFF", "000000")!!, 0.001, "simétrico y acepta el formato válido")
        assertEquals(1.0, contraste("#1a5276", "#1a5276")!!, 0.001)
        assertEquals(4.48, contraste("#777777", "#ffffff")!!, 0.01)
        assertEquals(4.54, contraste("#767676", "#ffffff")!!, 0.01)
        assertNull(contraste("#fff", "#000000"))
    }

    @Test
    fun avisos_de_contraste_de_los_cuatro_pares() {
        val todoIgual = ValoresDelEstilo("#808080", "#808080", "#85c1e9", "#808080", "#808080", TipoDeLetra.ARIAL)
        assertEquals(
            listOf(
                "El color del título se lee poco sobre el color primario",
                "El color del subtítulo se lee poco sobre el color primario",
                "El color del título se lee poco sobre el color secundario",
                "El color del subtítulo se lee poco sobre el color secundario",
            ),
            avisosDeContraste(todoIgual),
        )
    }

    @Test
    fun avisos_de_contraste_solo_de_los_pares_que_no_llegan_a_4_5() {
        // Primario oscuro y secundario claro: el título blanco se lee sobre el primario y no sobre el secundario.
        val valores = ValoresDelEstilo("#000000", "#eeeeee", "#85c1e9", "#ffffff", "#000000", TipoDeLetra.ARIAL)
        assertEquals(
            listOf(
                "El color del subtítulo se lee poco sobre el color primario",
                "El color del título se lee poco sobre el color secundario",
            ),
            avisosDeContraste(valores),
        )
        // Justo debajo y justo encima de 4,5:1.
        val limite = ValoresDelEstilo("#ffffff", "#ffffff", "#85c1e9", "#777777", "#767676", TipoDeLetra.ARIAL)
        assertEquals(
            listOf(
                "El color del título se lee poco sobre el color primario",
                "El color del título se lee poco sobre el color secundario",
            ),
            avisosDeContraste(limite),
        )
    }

    @Test
    fun avisos_de_contraste_ignoran_los_colores_invalidos() {
        val valores = ValoresDelEstilo("#fff", "#808080", "#85c1e9", "#808080", "nada", TipoDeLetra.ARIAL)
        assertEquals(listOf("El color del título se lee poco sobre el color secundario"), avisosDeContraste(valores))
    }

    @Test
    fun los_valores_por_defecto_de_la_web_no_avisan_en_los_pares_del_primario() {
        val deLaWeb = ValoresDelEstilo("#1a5276", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1", TipoDeLetra.ARIAL)
        assertEquals(emptyList(), avisosDeContraste(deLaWeb).filter { "primario" in it })
    }

    // ---------- Estilo tocado en el alta (definición; RF-63, RF-64) ----------

    @Test
    fun los_colores_iniciales_no_cuentan_como_tocados_aunque_se_escriban_distinto() {
        assertFalse(estiloTocado(COLORES_INICIALES_DE_LA_APP))
        assertFalse(estiloTocado(COLORES_INICIALES_DE_LA_APP.copy(primario = "#2C7B90")))
        assertFalse(estiloTocado(COLORES_INICIALES_DE_LA_APP.copy(primario = "2c7b90", titulo = "FFFFFF")))
    }

    @Test
    fun cambiar_un_valor_cuenta_y_volverlo_a_dejar_como_estaba_no() {
        assertTrue(estiloTocado(COLORES_INICIALES_DE_LA_APP.copy(terciario = "#85c1e9")))
        assertTrue(estiloTocado(COLORES_INICIALES_DE_LA_APP.copy(tipoDeLetra = TipoDeLetra.GEORGIA)))
        assertTrue(estiloTocado(COLORES_INICIALES_DE_LA_APP.copy(subtitulo = "#fff")), "un color inválido es distinto del inicial")
        val cambiado = COLORES_INICIALES_DE_LA_APP.copy(primario = "#000000")
        assertFalse(estiloTocado(cambiado.copy(primario = "#2c7b90")), "cambiado y vuelto")
    }

    @Test
    fun un_campo_faltante_se_completa_con_su_color_inicial() {
        val soloPrimario = buildJsonObject { put("color_primario", "#123456") }
        val formulario = valoresDelFormulario(estiloInformadoDe(conConfig(soloPrimario)))
        assertEquals(COLORES_INICIALES_DE_LA_APP.copy(primario = "#123456"), formulario.valores)
    }

    @Test
    fun texto_sobre_un_fondo_en_blanco_o_negro() {
        assertEquals(BLANCO, textoSobre("#1a5276"))
        assertEquals(NEGRO, textoSobre("#85c1e9"))
        assertEquals(NEGRO, textoSobre("#FFFFFF"))
        assertEquals(BLANCO, textoSobre("000000"))
        assertEquals(NEGRO, textoSobre("#808080"), "gris medio: el negro contrasta más")
        assertNull(textoSobre("rojo"))
    }

    // ---------- Color legible sobre el primario (cambio del 2026-12-30, decisión del usuario tras probar contra producción) ----------

    @Test
    fun el_titulo_que_no_se_lee_sobre_el_primario_pasa_a_blanco_o_negro() {
        // El consultorio 10 de producción: título y subtítulo del mismo color que el primario (contraste 1:1).
        assertEquals(BLANCO, colorLegibleSobre("#635252", "#635252"), "invisible → el de más contraste con el primario")
        // Primario claro con un título claro: negro.
        assertEquals(NEGRO, colorLegibleSobre("#fff59d", "#fad6e1"))
        // Justo por debajo de 4,5:1 (gris #777777 sobre blanco da 4,48): también se reemplaza.
        assertEquals(NEGRO, colorLegibleSobre("#777777", "#ffffff"))
    }

    @Test
    fun el_titulo_que_se_lee_bien_queda_como_lo_eligio_el_consultorio() {
        assertEquals("#ffffff", colorLegibleSobre("#ffffff", "#2c7b90"))
        assertEquals("#fff59d", colorLegibleSobre("#fff59d", "#7b1fa2"), "4,5:1 o más se respeta, aunque no sea blanco ni negro")
        assertEquals("#767676", colorLegibleSobre("#767676", "#ffffff"), "4,54:1, justo arriba del mínimo")
    }

    @Test
    fun sin_color_o_sin_fondo_valido_no_se_inventa_nada() {
        assertNull(colorLegibleSobre(null, "#635252"), "sin color, el de la app")
        assertEquals("#635252", colorLegibleSobre("#635252", null), "sin primario no hay contra qué medir")
        assertEquals("#635252", colorLegibleSobre("#635252", "rojo"))
        assertEquals(BLANCO, colorLegibleSobre("rojo", "#635252"), "un color inválido no se puede leer: el de más contraste")
    }
}
