package com.salud360.core.data.pediatria

import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.FichaAntecedente
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 011, T10: reglas puras de los antecedentes de pediatría como en la web (tres estados, lista de ítems, vistas, ficha de
 * familiares a mostrar y topes). Las claves y estados son los del contrato de la API (`md/API_SALUD360_PEDIATRIA.md`).
 */
class AntecedentesPediatriaTest {

    private val paciente = "p-1"

    private fun item(
        id: String, numero: Int, consulta: String?, remoto: String = id.removePrefix("f-"), origen: String = FichaAntecedente.ORIGEN_WEB,
        consultaRemota: String = "", campos: Map<String, CampoFicha> = emptyMap(), provisorio: Boolean = false,
    ) = FichaAntecedente(
        id = id, pacienteId = paciente, especialidad = "pediatria", categoria = FichaAntecedente.PERSONALES, consultaId = consulta,
        consultaRemota = consultaRemota, remotoId = remoto, numero = numero, provisorio = provisorio, origen = origen, campos = campos,
    )

    private fun ficha(id: String, remoto: String, rol: String, origen: String = FichaAntecedente.ORIGEN_WEB, consulta: String? = null) =
        FichaAntecedente(id = id, pacienteId = paciente, especialidad = "pediatria", categoria = FichaAntecedente.FAMILIARES,
            consultaId = consulta, remotoId = remoto, origen = origen, rol = rol)

    // ---------------------------------------------------------------- tres estados (RF-1 a RF-4)

    @Test
    fun una_casilla_nunca_cargada_se_ve_sin_cargar_y_los_codigos_son_los_de_la_api() {
        val f = item("f-1", 1, "c-1", campos = mapOf("alergias" to CampoFicha(estado = "si", detalle = "Polen"), "qx" to CampoFicha(estado = "no")))
        assertEquals(EstadoCasilla.SI, estadoDe(f, "alergias"))
        assertEquals(EstadoCasilla.NO, estadoDe(f, "qx"))
        assertEquals(EstadoCasilla.SIN_CARGAR, estadoDe(f, "traumatismos"))
        assertEquals(EstadoCasilla.SIN_CARGAR, EstadoCasilla.desde("cualquier cosa"))
        assertEquals(listOf("si", "no", "sin_cargar"), EstadoCasilla.entries.map { it.codigo })
    }

    @Test
    fun elegir_si_o_no_guarda_eso_y_volver_a_sin_cargar_guarda_sin_cargar_nunca_no() {
        val vacio = item("f-1", 1, "c-1", origen = FichaAntecedente.ORIGEN_APP, remoto = "")
        val si = aplicarEstado(vacio, "alergias", EstadoCasilla.SI)
        assertEquals(CampoFicha(estado = "si", detalle = ""), si.campos["alergias"])
        assertEquals(setOf("alergias"), si.tocados)
        val sinCargar = aplicarEstado(aplicarDetalle(si, "alergias", "Polen"), "alergias", EstadoCasilla.SIN_CARGAR)
        assertEquals(CampoFicha(estado = "sin_cargar", detalle = ""), sinCargar.campos["alergias"])
        assertEquals(EstadoCasilla.SIN_CARGAR, estadoDe(sinCargar, "alergias"))
    }

    @Test
    fun pasar_de_si_a_no_vacia_el_detalle_como_la_web() {
        val f = item("f-1", 1, "c-1", campos = mapOf("qx" to CampoFicha(estado = "si", detalle = "Hernia")))
        assertEquals(CampoFicha(estado = "no", detalle = ""), aplicarEstado(f, "qx", EstadoCasilla.NO).campos["qx"])
    }

    @Test
    fun la_casilla_de_internaciones_no_tiene_detalle() {
        val f = aplicarEstado(item("f-1", 1, "c-1"), "internaciones", EstadoCasilla.SI)
        assertEquals(CampoFicha(estado = "si"), f.campos["internaciones"])
        assertSame(f, aplicarDetalle(f, "internaciones", "x"), "no hay detalle que escribir")
    }

    @Test
    fun vaciar_a_proposito_un_detalle_o_la_enfermedad_actual_queda_tocado_con_el_vacio() {
        val f = item("f-1", 1, "c-1", campos = mapOf(
            "alergias" to CampoFicha(estado = "si", detalle = "Polen"), "enfermedad_actual" to CampoFicha(texto = "Otitis"),
        ))
        val vaciado = aplicarTexto(aplicarDetalle(f, "alergias", ""), "enfermedad_actual", "")
        assertEquals(CampoFicha(estado = "si", detalle = ""), vaciado.campos["alergias"])
        assertEquals(CampoFicha(texto = ""), vaciado.campos["enfermedad_actual"])
        assertEquals(setOf("alergias", "enfermedad_actual"), vaciado.tocados)
    }

    @Test
    fun el_detalle_solo_se_escribe_en_una_casilla_en_si() {
        val f = item("f-1", 1, "c-1", campos = mapOf("qx" to CampoFicha(estado = "no")))
        assertSame(f, aplicarDetalle(f, "qx", "No va"))
        assertSame(f, aplicarDetalle(f, "traumatismos", "Sin cargar"))
    }

    @Test
    fun la_nota_de_familiares_es_un_texto() {
        val f = aplicarTexto(ficha("f-9", "", FichaAntecedente.ROL_PROPIA, FichaAntecedente.ORIGEN_APP), "nota", "Nota\ncon | barra")
        assertEquals(CampoFicha(texto = "Nota\ncon | barra"), f.campos["nota"])
        assertEquals(setOf("nota"), f.tocados)
    }

    @Test
    fun las_claves_son_las_del_contrato() {
        assertEquals(listOf("alergias", "qx", "traumatismos", "transfusiones", "otro"), CamposPediatria.CASILLAS_PERSONALES)
        assertEquals(
            listOf("hta", "dbt", "asma", "alergia", "enf_cv", "muerte_subita", "enf_celiaca", "enf_tiroideas", "enf_neurologicas",
                "convulsion_febril", "enf_psiquiatrica", "enf_oh", "tabaquismo", "otro"),
            CamposPediatria.CASILLAS_FAMILIARES,
        )
        assertEquals("internaciones", CamposPediatria.INTERNACIONES)
        assertEquals("enfermedad_actual", CamposPediatria.ENFERMEDAD_ACTUAL)
        assertEquals("nota", CamposPediatria.NOTA)
    }

    // ---------------------------------------------------------------- orden y lista (RF-18, RF-19, RF-21)

    private val enviados = listOf(item("f-14", 5, "c-14"), item("f-12", 2, "c-12"), item("f-13", 2, "c-13"), item("f-11", 1, "c-11"), item("f-20", 0, "c-20"))

    @Test
    fun por_numero_a_igual_numero_por_como_los_creo_la_web_y_el_sin_enviar_ultimo() {
        val nuevo = item("f-local", 6, "c-abierta", remoto = "", origen = FichaAntecedente.ORIGEN_APP, provisorio = true)
        assertEquals(listOf("f-20", "f-11", "f-12", "f-13", "f-14", "f-local"), ordenar(enviados + nuevo).map { it.id })
        // El id de la web es numérico: «9» va antes que «10» (no orden de texto).
        assertEquals(listOf("f-9", "f-10"), ordenar(listOf(item("f-10", 3, "c-10"), item("f-9", 3, "c-9"))).map { it.id })
    }

    @Test
    fun todos_va_del_mas_nuevo_al_mas_viejo() {
        assertEquals(listOf("f-14", "f-13", "f-12", "f-11", "f-20"), ordenTodos(enviados).map { it.id })
    }

    @Test
    fun uno_por_vez_abre_el_item_de_la_consulta_y_si_no_tiene_el_ultimo() {
        val orden = ordenar(enviados)
        assertEquals("f-12", itemInicial(orden, consultaId = "c-12", consultaRemota = "")?.id, "una consulta pasada abre el suyo, como la web")
        assertEquals("f-14", itemInicial(orden, consultaId = "c-otra", consultaRemota = "")?.id)
        assertNull(itemInicial(emptyList(), "c-1", ""))
        // Se reconoce por la consulta del dispositivo o por la de la web.
        val porRemota = listOf(item("f-31", 1, consulta = null, consultaRemota = "88"), item("f-32", 2, consulta = null, consultaRemota = "90"))
        assertEquals("f-31", itemInicial(porRemota, consultaId = "c-local", consultaRemota = "88")?.id)
    }

    @Test
    fun la_posicion_es_sobre_el_total_y_deshabilita_anterior_y_siguiente_en_los_bordes() {
        val orden = ordenar(enviados)
        assertEquals(Posicion(1, 5, hayAnterior = false, haySiguiente = true), posicion(orden, orden.first()))
        assertEquals(Posicion(3, 5, hayAnterior = true, haySiguiente = true), posicion(orden, orden[2]))
        assertEquals(Posicion(5, 5, hayAnterior = true, haySiguiente = false), posicion(orden, orden.last()))
        assertEquals("3/5", posicion(orden, orden[2]).texto)
    }

    @Test
    fun la_etiqueta_muestra_el_numero_y_marca_el_provisorio() {
        assertEquals("Ítem 5", etiquetaDeItem(item("f-14", 5, "c-14")))
        assertEquals("Ítem 9 (provisorio)", etiquetaDeItem(item("f-l", 9, "c-1", remoto = "", origen = FichaAntecedente.ORIGEN_APP, provisorio = true)))
        assertEquals("Ítem sin número", etiquetaDeItem(item("f-20", 0, "c-20")))
        assertEquals("Ítem 5 · 02/05/2026", etiquetaDeItem(item("f-14", 5, "c-14").copy(fecha = LocalDate(2026, 5, 2)), conFecha = true))
    }

    // ---------------------------------------------------------------- «Nuevo ítem» y edición (RF-23, RF-25 a RF-28, D3, D11)

    @Test
    fun el_numero_provisorio_es_la_cuenta_de_la_web_mas_uno() {
        // Como el «Nuevo» de la web: los ítems de otras consultas que muestra la lectura, más 1.
        assertEquals(6, numeroProvisorio(enviados, consultaId = "c-abierta", consultaRemota = ""))
        assertEquals(1, numeroProvisorio(emptyList(), "c-abierta", ""))
        // Un ítem de esta consulta no se cuenta.
        assertEquals(5, numeroProvisorio(enviados, consultaId = "c-14", consultaRemota = ""))
    }

    @Test
    fun nuevo_item_solo_en_una_consulta_abierta_que_se_envia_y_sin_item() {
        assertTrue(muestraNuevoItem(enviados, "c-abierta", "", abierta = true, seEnvia = true))
        assertFalse(muestraNuevoItem(enviados, "c-12", "", abierta = true, seEnvia = true), "ya tiene ítem (de la web)")
        assertFalse(muestraNuevoItem(enviados, "c-abierta", "", abierta = false, seEnvia = true))
        assertFalse(muestraNuevoItem(enviados, "c-abierta", "", abierta = true, seEnvia = false))
        val conLocal = enviados + item("f-local", 6, "c-abierta", remoto = "", origen = FichaAntecedente.ORIGEN_APP, provisorio = true)
        assertFalse(muestraNuevoItem(conLocal, "c-abierta", "", abierta = true, seEnvia = true), "ya lo creó en el dispositivo")
        assertTrue(muestraNuevoItem(emptyList(), "c-abierta", "", abierta = true, seEnvia = true), "sin ítems también")
    }

    @Test
    fun el_item_nuevo_nace_vacio_provisorio_y_de_la_app() {
        val nuevo = nuevoItem("f-local", paciente, "pediatria", "c-abierta", "77", numero = 6, fecha = LocalDate(2026, 12, 29))
        assertEquals(FichaAntecedente.PERSONALES, nuevo.categoria)
        assertEquals(FichaAntecedente.ORIGEN_APP, nuevo.origen)
        assertTrue(nuevo.provisorio)
        assertEquals("", nuevo.remotoId)
        assertEquals(emptyMap(), nuevo.campos)
        assertEquals(emptySet(), nuevo.tocados)
        assertTrue(estaVacio(nuevo))
        assertTrue((CamposPediatria.CASILLAS_PERSONALES + CamposPediatria.INTERNACIONES).all { estadoDe(nuevo, it) == EstadoCasilla.SIN_CARGAR })
    }

    @Test
    fun se_edita_solo_el_item_creado_en_la_app_para_la_consulta_abierta_que_se_envia() {
        val local = item("f-local", 6, "c-abierta", remoto = "", origen = FichaAntecedente.ORIGEN_APP, provisorio = true)
        val enviado = local.copy(remotoId = "99", provisorio = false)
        val deLaWeb = item("f-50", 6, "c-abierta")
        assertTrue(puedeEditarItem(local, "c-abierta", "", abierta = true, seEnvia = true))
        assertTrue(puedeEditarItem(enviado, "c-abierta", "", abierta = true, seEnvia = true), "ya enviado sigue editable mientras esté abierta")
        assertFalse(puedeEditarItem(local, "c-abierta", "", abierta = false, seEnvia = true), "cerrada")
        assertFalse(puedeEditarItem(local, "c-abierta", "", abierta = true, seEnvia = false))
        assertFalse(puedeEditarItem(deLaWeb, "c-abierta", "", abierta = true, seEnvia = true), "el de la consulta abierta creado en la web")
        assertFalse(puedeEditarItem(item("f-12", 2, "c-12"), "c-abierta", "", abierta = true, seEnvia = true), "de otra consulta")
    }

    // ---------------------------------------------------------------- ítem vacío (RF-33, RF-34, D2)

    @Test
    fun un_item_sin_ningun_dato_esta_vacio_aunque_se_haya_tocado() {
        val vuelto = aplicarEstado(aplicarEstado(nuevoItem("f-l", paciente, "pediatria", "c-1", "", 1, null), "qx", EstadoCasilla.SI), "qx", EstadoCasilla.SIN_CARGAR)
        assertTrue(estaVacio(vuelto))
        assertFalse(estaVacio(aplicarEstado(vuelto, "qx", EstadoCasilla.NO)), "un No es un dato")
        assertFalse(estaVacio(aplicarTexto(vuelto, "enfermedad_actual", "Tos")))
    }

    @Test
    fun el_item_vacio_sin_enviar_se_descarta_al_cerrar_o_si_deja_de_enviarse() {
        val vacio = nuevoItem("f-l", paciente, "pediatria", "c-1", "", 1, null)
        assertFalse(descartarItemVacio(vacio, abierta = true, seEnvia = true), "se conserva mientras siga abierta y se envíe")
        assertTrue(descartarItemVacio(vacio, abierta = false, seEnvia = true))
        assertTrue(descartarItemVacio(vacio, abierta = true, seEnvia = false))
        assertFalse(descartarItemVacio(aplicarEstado(vacio, "qx", EstadoCasilla.SI), abierta = false, seEnvia = true), "con datos no")
        assertFalse(descartarItemVacio(vacio.copy(remotoId = "99"), abierta = false, seEnvia = true), "ya está en la web")
        assertFalse(descartarItemVacio(item("f-12", 2, "c-12"), abierta = false, seEnvia = true), "de la web")
    }

    // ---------------------------------------------------------------- familiares (RF-9, RF-12, D12)

    @Test
    fun se_muestra_la_vigente_y_la_propia_no_vigente_deja_familiares_solo_para_leer_con_aviso() {
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE)
        val propiaVieja = ficha("f-p", "400", FichaAntecedente.ROL_PROPIA, consulta = "c-1")
        val vista = fichaFamiliaresAMostrar(vigente, propiaVieja)
        assertSame(vigente, vista.ficha)
        assertTrue(vista.propiaNoVigente)
        assertTrue(familiaresSoloLectura(vista, abierta = true, seEnvia = true))
        assertEquals(
            "Esta consulta tiene una ficha de antecedentes familiares más vieja que la que muestra la web: los cambios no se verían en la web",
            AVISO_FICHA_NO_VIGENTE,
        )
    }

    @Test
    fun la_propia_que_es_la_vigente_o_la_creada_en_la_app_se_muestra_y_se_edita() {
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE)
        val propiaVigente = ficha("f-p", "456", FichaAntecedente.ROL_PROPIA, consulta = "c-1")
        assertSame(propiaVigente, fichaFamiliaresAMostrar(vigente, propiaVigente).ficha)
        assertFalse(fichaFamiliaresAMostrar(vigente, propiaVigente).propiaNoVigente)
        // La de la app (copia de la vigente con lo que cambió el médico), enviada o no: es la que se ve.
        val deLaApp = ficha("f-a", "", FichaAntecedente.ROL_PROPIA, FichaAntecedente.ORIGEN_APP, consulta = "c-1")
        assertSame(deLaApp, fichaFamiliaresAMostrar(vigente, deLaApp).ficha)
        val enviada = deLaApp.copy(remotoId = "500")
        assertSame(enviada, fichaFamiliaresAMostrar(vigente, enviada).ficha)
        assertFalse(familiaresSoloLectura(fichaFamiliaresAMostrar(vigente, deLaApp), abierta = true, seEnvia = true))
    }

    @Test
    fun sin_propia_la_vigente_y_sin_ninguna_nada_y_la_web_puede_avisar_que_no_es_la_vigente() {
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE)
        assertSame(vigente, fichaFamiliaresAMostrar(vigente, null).ficha)
        assertNull(fichaFamiliaresAMostrar(null, null).ficha)
        // RF-13: la web respondió `vigente: false` al guardar en la propia (la marca la guarda quien envía).
        val deLaApp = ficha("f-a", "500", FichaAntecedente.ROL_PROPIA, FichaAntecedente.ORIGEN_APP, consulta = "c-1")
        val vista = fichaFamiliaresAMostrar(vigente, deLaApp, laWebDijoNoVigente = true)
        assertSame(vigente, vista.ficha)
        assertTrue(vista.propiaNoVigente)
    }

    @Test
    fun familiares_queda_solo_para_leer_si_la_consulta_esta_cerrada_o_no_se_envia() {
        val vista = fichaFamiliaresAMostrar(ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE), null)
        assertFalse(familiaresSoloLectura(vista, abierta = true, seEnvia = true))
        assertTrue(familiaresSoloLectura(vista, abierta = false, seEnvia = true))
        assertTrue(familiaresSoloLectura(vista, abierta = true, seEnvia = false))
    }

    // ---------------------------------------------------------------- topes (RF-8, D8)

    @Test
    fun las_claves_de_los_topes_son_las_que_informa_la_lectura() {
        assertEquals("personales.alergias.detalle", claveDeTope(FichaAntecedente.PERSONALES, "alergias"))
        assertEquals("personales.enfermedad_actual", claveDeTope(FichaAntecedente.PERSONALES, "enfermedad_actual"))
        assertEquals("familiares.hta.detalle", claveDeTope(FichaAntecedente.FAMILIARES, "hta"))
        assertEquals("familiares.nota", claveDeTope(FichaAntecedente.FAMILIARES, "nota"))
        assertEquals("internacion.motivo", claveDeTope(CATEGORIA_INTERNACION, "motivo"))
    }

    @Test
    fun el_tope_es_el_informado_y_sin_el_16383() {
        val topes = mapOf("familiares.nota" to 500, "personales.qx.detalle" to 0)
        assertEquals(500, topeDe("familiares.nota", topes))
        assertEquals(16383, topeDe("familiares.hta.detalle", topes))
        assertEquals(16383, topeDe("personales.qx.detalle", topes), "un tope inválido no vale")
        assertEquals(16383, TOPE_POR_DEFECTO)
    }

    @Test
    fun cuenta_caracteres_no_unidades_de_texto() {
        assertEquals(5, caracteres("ñandú"))
        assertEquals(3, caracteres("a😀b"), "un emoji es un carácter aunque ocupe dos unidades")
    }

    @Test
    fun avisa_cuantos_quedan_desde_el_80_por_ciento() {
        assertNull(quedanCaracteres("a".repeat(79), 100))
        assertEquals(20, quedanCaracteres("a".repeat(80), 100))
        assertEquals(0, quedanCaracteres("a".repeat(100), 100))
        // El 80 % de 16383 es 13106,4: el aviso arranca en 13107 (redondeo para arriba).
        assertEquals(3276, quedanCaracteres("a".repeat(13107), 16383))
        assertNull(quedanCaracteres("a".repeat(13106), 16383))
    }

    @Test
    fun no_deja_escribir_ni_pegar_mas_de_lo_que_entra_y_nunca_recorta() {
        assertEquals("abc", aceptarTexto(anterior = "ab", nuevo = "abc", tope = 3))
        assertEquals("ab", aceptarTexto(anterior = "ab", nuevo = "abcd", tope = 3), "lo pegado que no entra no se acepta")
        assertEquals("a", aceptarTexto(anterior = "abcdef", nuevo = "a", tope = 3), "borrar siempre se puede")
        assertEquals("abcde", aceptarTexto(anterior = "abcdef", nuevo = "abcde", tope = 3), "achicar un texto que ya se pasaba también")
    }

    // ---------------------------------------------------------------- lectura de un servidor viejo y etiquetas (T12)

    @Test
    fun el_formato_viejo_de_una_consulta_se_lee_tal_como_vino() {
        assertEquals(
            mapOf(
                "alergias" to CampoFicha(estado = "si", detalle = "Polen"),
                "qx" to CampoFicha(estado = "no", detalle = ""),
                "otro" to CampoFicha(estado = "sin_cargar", detalle = ""),
                "enfermedad_actual" to CampoFicha(texto = "Tos"),
            ),
            camposDesdeFormatoViejo(FichaAntecedente.PERSONALES, mapOf(
                "alergias" to "1|Polen", "qx" to "0|", "otro" to "|", "enfermedad_actual" to "1|Tos", "nota" to "1|No existe en personales", "vapeo" to "1|",
            )),
        )
        assertEquals(
            mapOf("hta" to CampoFicha(estado = "si", detalle = "Abuela | paterna"), "nota" to CampoFicha(texto = "Nota\ncon salto")),
            camposDesdeFormatoViejo(FichaAntecedente.FAMILIARES, mapOf("hta" to "1|Abuela | paterna", "nota" to "1|Nota\ncon salto")),
        )
    }

    @Test
    fun las_etiquetas_son_las_de_la_pantalla() {
        assertEquals("Cirugías (Qx)", etiquetaDeCampo(FichaAntecedente.PERSONALES, "qx"))
        assertEquals("Enfermedad actual", etiquetaDeCampo(FichaAntecedente.PERSONALES, "enfermedad_actual"))
        assertEquals("Enf. O-H", etiquetaDeCampo(FichaAntecedente.FAMILIARES, "enf_oh"))
        assertEquals("Nota", etiquetaDeCampo(FichaAntecedente.FAMILIARES, "nota"))
        assertEquals("vapeo", etiquetaDeCampo(FichaAntecedente.FAMILIARES, "vapeo"))
    }
}
