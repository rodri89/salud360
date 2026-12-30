package com.salud360.core.data.consultorio

import com.salud360.core.model.auth.Rol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Spec 010 (RF-22 a RF-29, RF-33, RF-35): cuál es el consultorio del tema según el rol y qué colores y qué cabecera de la
 * barra lateral salen de él. Datos inventados.
 */
class TemaReglasTest {

    // ---------- Consultorio del tema (RF-27, RF-28, RF-33, D7, D16) ----------

    @Test
    fun medico_con_su_principal() {
        assertEquals("7", consultorioDelTema(Rol.MEDICO, principal = "7", activosDeLaSecretaria = emptyList(), ultimoAplicado = null))
        assertEquals("7", consultorioDelTema(Rol.MEDICO, principal = "7", activosDeLaSecretaria = listOf("3"), ultimoAplicado = "3"))
    }

    @Test
    fun medico_sin_principal_no_tiene() {
        assertNull(consultorioDelTema(Rol.MEDICO, principal = null, activosDeLaSecretaria = emptyList(), ultimoAplicado = "7"))
        assertNull(consultorioDelTema(Rol.MEDICO, principal = "0", activosDeLaSecretaria = emptyList(), ultimoAplicado = "7"))
        assertNull(consultorioDelTema(Rol.MEDICO, principal = "", activosDeLaSecretaria = emptyList(), ultimoAplicado = null))
    }

    @Test
    fun secretaria_con_uno_varios_o_ninguno() {
        assertEquals("4", consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = listOf("4"), ultimoAplicado = "9"))
        assertNull(consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = listOf("4", "5"), ultimoAplicado = "4"))
        assertEquals(
            "9",
            consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = emptyList(), ultimoAplicado = "9"),
            "sin ninguno activo mantiene el último",
        )
        assertNull(consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = emptyList(), ultimoAplicado = null))
    }

    @Test
    fun secretaria_con_el_mismo_consultorio_repetido_o_un_cero_cuenta_uno() {
        assertEquals("4", consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = listOf("4", "4"), ultimoAplicado = null))
        assertEquals("4", consultorioDelTema(Rol.SECRETARIA, principal = null, activosDeLaSecretaria = listOf("0", "4", ""), ultimoAplicado = null))
    }

    @Test
    fun el_administrador_nunca_tiene() {
        assertNull(consultorioDelTema(Rol.ADMIN, principal = "7", activosDeLaSecretaria = listOf("4"), ultimoAplicado = "4"))
    }

    // ---------- Tema de la app ----------

    private val estiloCompleto = EstiloInformado.ConEstilo(
        EstiloDelConsultorio("#1a5276", "#85c1e9", "#ffeeaa", "#ffffff", "#d4e6f1", TipoDeLetra.GEORGIA),
        camposInvalidos = emptyList(),
    )

    private fun consultorio(estilo: EstiloInformado = estiloCompleto, nombre: String? = "Consultorio Inventado", icono: String? = "icono-7") =
        ConsultorioParaElTema(id = "7", nombre = nombre, estilo = estilo, icono = icono)

    @Test
    fun con_estilo_propio_colores_por_rol_y_texto_en_blanco_o_negro() {
        val tema = temaDeLaApp(consultorio(), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!
        assertEquals(
            ColoresDelTema(
                primario = "#1a5276", sobrePrimario = BLANCO,
                secundario = "#85c1e9", sobreSecundario = NEGRO,
                terciario = "#ffeeaa", sobreTerciario = NEGRO,
            ),
            tema.colores,
        )
        assertEquals(
            CabeceraDeLaBarraLateral(
                icono = "icono-7",
                titulo = "Consultorio Inventado",
                subtitulo = "Ana Pérez · Médico",
                colorTitulo = "#ffffff",
                colorSubtitulo = "#d4e6f1",
            ),
            tema.cabecera,
        )
    }

    @Test
    fun subtitulo_de_la_secretaria() {
        val tema = temaDeLaApp(consultorio(), nombreUsuario = "  Luis Gómez ", rol = Rol.SECRETARIA)!!
        assertEquals("Luis Gómez · Secretaria", tema.cabecera.subtitulo)
    }

    @Test
    fun sin_nombre_de_usuario_queda_solo_el_rol() {
        assertEquals("Médico", temaDeLaApp(consultorio(), nombreUsuario = " ", rol = Rol.MEDICO)!!.cabecera.subtitulo)
    }

    @Test
    fun sin_estilo_propio_colores_de_la_app_y_la_misma_cabecera() {
        for (estilo in listOf(EstiloInformado.SinEstiloPropio, EstiloInformado.SinDato)) {
            val tema = temaDeLaApp(consultorio(estilo = estilo), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!
            assertEquals(ColoresDelTema.DE_LA_APP, tema.colores)
            assertEquals(
                CabeceraDeLaBarraLateral("icono-7", "Consultorio Inventado", "Ana Pérez · Médico", null, null),
                tema.cabecera,
                "RF-25: la cabecera se mantiene con los colores de la app",
            )
        }
    }

    @Test
    fun estilo_a_medias_cada_rol_faltante_con_el_color_de_la_app() {
        val aMedias = EstiloInformado.ConEstilo(
            EstiloDelConsultorio(primario = "#000000", secundario = null, terciario = null, titulo = null, subtitulo = "#ffffff", tipoDeLetra = null),
            camposInvalidos = listOf(
                CampoDelEstilo.COLOR_SECUNDARIO, CampoDelEstilo.COLOR_TERCIARIO, CampoDelEstilo.COLOR_TITULO,
                CampoDelEstilo.TIPO_DE_LETRA,
            ),
        )
        val tema = temaDeLaApp(consultorio(estilo = aMedias), nombreUsuario = "Ana Pérez", rol = Rol.SECRETARIA)!!
        assertEquals(ColoresDelTema(primario = "#000000", sobrePrimario = BLANCO), tema.colores)
        assertNull(tema.cabecera.colorTitulo)
        assertEquals("#ffffff", tema.cabecera.colorSubtitulo)
    }

    @Test
    fun sin_nombre_conocido_titulo_nulo_y_se_mantiene_el_icono() {
        for (nombre in listOf(null, "", "   ")) {
            val tema = temaDeLaApp(consultorio(nombre = nombre), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!
            assertNull(tema.cabecera.titulo)
            assertEquals("icono-7", tema.cabecera.icono)
        }
        assertEquals(
            "Consultorio Inventado",
            temaDeLaApp(consultorio(nombre = " Consultorio Inventado "), "Ana Pérez", Rol.MEDICO)!!.cabecera.titulo,
        )
    }

    @Test
    fun sin_icono_dibujable_va_el_logo() {
        assertNull(temaDeLaApp(consultorio(icono = null), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!.cabecera.icono)
    }

    @Test
    fun sin_consultorio_del_tema_o_administrador_no_hay_tema() {
        assertNull(temaDeLaApp(null, nombreUsuario = "Ana Pérez", rol = Rol.MEDICO))
        assertNull(temaDeLaApp(null, nombreUsuario = "Ana Pérez", rol = Rol.SECRETARIA))
        assertNull(temaDeLaApp(consultorio(), nombreUsuario = "Admin Inventado", rol = Rol.ADMIN))
    }

    @Test
    fun el_tipo_de_letra_no_es_parte_del_tema() {
        val conArial = estiloCompleto.copy(valores = estiloCompleto.valores.copy(tipoDeLetra = TipoDeLetra.ARIAL))
        assertEquals(
            temaDeLaApp(consultorio(), "Ana Pérez", Rol.MEDICO),
            temaDeLaApp(consultorio(estilo = conArial), "Ana Pérez", Rol.MEDICO),
        )
    }

    // ---------- Cabecera legible (cambio del 2026-12-30, decisión del usuario tras probar contra producción) ----------

    @Test
    fun con_titulo_y_subtitulo_del_color_del_primario_la_barra_usa_blanco_o_negro() {
        // El consultorio 10 de producción: primario #635252 con título y subtítulo #635252 (en la web van sobre el secundario).
        val consultorio10 = EstiloInformado.ConEstilo(
            EstiloDelConsultorio("#635252", "#fad6e1", "#ffffff", "#635252", "#635252", TipoDeLetra.ARIAL),
            camposInvalidos = emptyList(),
        )
        val cabecera = temaDeLaApp(consultorio(estilo = consultorio10), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!.cabecera
        assertEquals(BLANCO, cabecera.colorTitulo, "el de más contraste con el primario")
        assertEquals(BLANCO, cabecera.colorSubtitulo)

        val legible = EstiloInformado.ConEstilo(
            EstiloDelConsultorio("#2c7b90", "#303f9f", "#009688", "#ffffff", "#ffeeaa", TipoDeLetra.ARIAL),
            camposInvalidos = emptyList(),
        )
        val c = temaDeLaApp(consultorio(estilo = legible), nombreUsuario = "Ana Pérez", rol = Rol.MEDICO)!!.cabecera
        assertEquals("#ffffff", c.colorTitulo, "legible: el del consultorio")
        assertEquals(BLANCO, c.colorSubtitulo, "#ffeeaa sobre #2c7b90 da 4,16:1; con ese primario el blanco (4,84) gana al negro (4,34)")
    }
}
