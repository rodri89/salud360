package com.salud360.core.data.pediatria

import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.FichaAntecedente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T11: el cuerpo del formato nuevo (`PUT consultas/{id}/antecedentes`, contrato de `md/API_SALUD360_PEDIATRIA.md`),
 * el reemplazo de la copia local al leer, la transición de lo pendiente de la versión anterior y las notas no llegadas.
 */
class EnvioAntecedentesPediatriaTest {

    private val paciente = "p-1"

    private fun item(
        id: String, remoto: String = "", consulta: String? = "c-1", numero: Int = 1, origen: String = FichaAntecedente.ORIGEN_APP,
        campos: Map<String, CampoFicha> = emptyMap(), tocados: Set<String> = emptySet(), pacienteId: String = paciente, provisorio: Boolean = false,
    ) = FichaAntecedente(id = id, pacienteId = pacienteId, especialidad = "pediatria", categoria = FichaAntecedente.PERSONALES,
        consultaId = consulta, remotoId = remoto, numero = numero, provisorio = provisorio, origen = origen, campos = campos, tocados = tocados)

    private fun familiares(
        id: String, remoto: String = "", rol: String = FichaAntecedente.ROL_PROPIA, consulta: String? = "c-1",
        origen: String = FichaAntecedente.ORIGEN_APP, campos: Map<String, CampoFicha> = emptyMap(), tocados: Set<String> = emptySet(),
    ) = FichaAntecedente(id = id, pacienteId = paciente, especialidad = "pediatria", categoria = FichaAntecedente.FAMILIARES,
        consultaId = consulta, remotoId = remoto, origen = origen, rol = rol, campos = campos, tocados = tocados)

    // ---------------------------------------------------------------- cuerpo del formato nuevo (RF-4, RF-5, RF-7)

    @Test
    fun manda_solo_lo_tocado_con_la_forma_del_contrato() {
        val f = item("f-local", campos = mapOf(
            "alergias" to CampoFicha(estado = "si", detalle = "Polen"),
            "qx" to CampoFicha(estado = "sin_cargar", detalle = ""),
            "internaciones" to CampoFicha(estado = "no"),
            "enfermedad_actual" to CampoFicha(texto = ""),
            "traumatismos" to CampoFicha(estado = "si", detalle = "No tocado"),
        ), tocados = setOf("alergias", "qx", "internaciones", "enfermedad_actual"))
        val cuerpo = cuerpoAEnviar(f, null)!!
        assertEquals("f-local", cuerpo.personales!!.ref)
        assertEquals(
            mapOf(
                "alergias" to CampoFicha(estado = "si", detalle = "Polen"),
                "qx" to CampoFicha(estado = "sin_cargar", detalle = ""),
                "internaciones" to CampoFicha(estado = "no"),
                "enfermedad_actual" to CampoFicha(texto = ""),
            ),
            cuerpo.personales!!.campos,
        )
        assertNull(cuerpo.familiares)
    }

    @Test
    fun la_nota_de_familiares_va_aparte_y_vaciarla_la_manda_vacia() {
        val f = familiares("f-fam", campos = mapOf("hta" to CampoFicha(estado = "no", detalle = ""), "nota" to CampoFicha(texto = "")),
            tocados = setOf("hta", "nota"))
        val parte = cuerpoAEnviar(null, f)!!.familiares!!
        assertEquals(mapOf("hta" to CampoFicha(estado = "no", detalle = "")), parte.campos)
        assertEquals(CampoFicha(texto = ""), parte.nota)
        assertNull(parte.ref)
    }

    @Test
    fun sin_nada_tocado_no_hay_cuerpo_y_el_item_nuevo_vacio_no_se_manda() {
        assertNull(cuerpoAEnviar(item("f-1", campos = mapOf("qx" to CampoFicha(estado = "si"))), null))
        // Tocado y vuelto atrás, nunca enviado: sigue vacío (RF-33).
        val vacio = item("f-local", campos = mapOf("qx" to CampoFicha(estado = "sin_cargar", detalle = "")), tocados = setOf("qx"))
        assertNull(cuerpoAEnviar(vacio, null))
        // Si ya está en la web, vaciarlo es un cambio a propósito y se manda.
        assertEquals(setOf("qx"), cuerpoAEnviar(vacio.copy(remotoId = "99"), null)!!.personales!!.campos.keys)
    }

    @Test
    fun una_clave_que_no_es_del_contrato_no_viaja() {
        val f = item("f-1", campos = mapOf("vapeo" to CampoFicha(estado = "si"), "otro" to CampoFicha(estado = "si", detalle = "x")),
            tocados = setOf("vapeo", "otro", "nota"))
        assertEquals(setOf("otro"), cuerpoAEnviar(f, null)!!.personales!!.campos.keys)
    }

    // ---------------------------------------------------------------- confirmación del envío (RF-42, T13)

    @Test
    fun con_la_confirmacion_se_limpia_lo_enviado_salvo_lo_no_guardado_y_lo_que_cambio_mientras_viajaba() {
        val enviado = item("f-1", campos = mapOf(
            "alergias" to CampoFicha(estado = "si", detalle = "Polen"), "qx" to CampoFicha(estado = "no", detalle = ""),
            "enfermedad_actual" to CampoFicha(texto = "Tos"),
        ), tocados = setOf("alergias", "qx", "enfermedad_actual"))
        val parte = cuerpoAEnviar(enviado, null)!!.personales!!
        // Mientras viajaba, el médico cambió la enfermedad actual y tocó traumatismos.
        val ahora = enviado.copy(
            campos = enviado.campos + ("enfermedad_actual" to CampoFicha(texto = "Tos y fiebre")) + ("traumatismos" to CampoFicha(estado = "si", detalle = "")),
            tocados = enviado.tocados + "traumatismos",
        )
        assertEquals(
            setOf("alergias", "enfermedad_actual", "traumatismos"),
            tocadosDespuesDeConfirmar(ahora, FichaAntecedente.PERSONALES, parte, noGuardados = listOf("personales.alergias.detalle", "familiares.nota")),
        )
        assertEquals(emptySet(), tocadosDespuesDeConfirmar(enviado, FichaAntecedente.PERSONALES, parte, noGuardados = emptyList()))
    }

    @Test
    fun la_nota_no_guardada_sigue_tocada() {
        val f = familiares("f-p", campos = mapOf("hta" to CampoFicha(estado = "si", detalle = ""), "nota" to CampoFicha(texto = "Larga")), tocados = setOf("hta", "nota"))
        val parte = cuerpoAEnviar(null, f)!!.familiares!!
        assertEquals(setOf("nota"), tocadosDespuesDeConfirmar(f, FichaAntecedente.FAMILIARES, parte, noGuardados = listOf("familiares.nota")))
        assertEquals("nota", claveDeNoGuardado("familiares.nota"))
        assertEquals("alergias", claveDeNoGuardado("personales.alergias.detalle"))
        assertEquals("vapeo", claveDeNoGuardado("familiares.vapeo"))
    }

    // ---------------------------------------------------------------- reemplazo al leer (RF-34, RF-48 a RF-50, RF-59)

    @Test
    fun lo_leido_reemplaza_la_copia_salvo_lo_pendiente() {
        val viejo = item("f-viejo", remoto = "11", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-11")
        val mezclado = item("f-mezcla", remoto = "", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-12")
        val pendiente = item("f-pend", remoto = "13", consulta = "c-13", campos = mapOf("qx" to CampoFicha(estado = "si")), tocados = setOf("qx"))
        val leidas = listOf(
            item("hcp-11", remoto = "11", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-11", numero = 1, campos = mapOf("alergias" to CampoFicha(estado = "no", detalle = ""))),
            item("hcp-13", remoto = "13", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-13", numero = 3),
            item("hcp-14", remoto = "14", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-14", numero = 4),
        )
        val r = reemplazoAlLeer(paciente, listOf(viejo, mezclado, pendiente), leidas)
        // El que ya estaba conserva su id local (las internaciones lo señalan); el pendiente no se pisa (RF-48).
        assertEquals(listOf("f-viejo", "hcp-14"), r.guardar.map { it.id })
        assertEquals(leidas[0].campos, r.guardar[0].campos)
        assertEquals(listOf("f-mezcla"), r.borrar, "lo que la web ya no tiene se borra (limpia la copia mezclada, RF-50)")
        assertTrue(r.guardar.all { it.tocados.isEmpty() }, "lo leído no queda pendiente (RF-49)")
    }

    @Test
    fun el_item_local_pendiente_de_una_consulta_que_la_web_ya_tiene_se_queda_con_el_numero_definitivo() {
        val local = item("f-local", remoto = "", consulta = "c-1", numero = 9, provisorio = true,
            campos = mapOf("qx" to CampoFicha(estado = "si")), tocados = setOf("qx"))
        val web = item("hcp-50", remoto = "50", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-1", numero = 8)
        val r = reemplazoAlLeer(paciente, listOf(local), listOf(web))
        // Un solo ítem para la consulta (RF-32): el local, con lo cargado, el id de la web y el número definitivo (RF-30).
        assertEquals(listOf(local.copy(remotoId = "50", numero = 8, provisorio = false)), r.pendientesActualizados)
        assertEquals(emptyList(), r.guardar, "lo leído de esa consulta no pisa lo pendiente (RF-48)")
        assertEquals(emptyList(), r.borrar)
    }

    @Test
    fun el_item_creado_en_la_app_sigue_siendo_de_la_app_despues_de_releer() {
        // Enviado y releído: toma lo de la web pero no pasa a «creado en la web» (seguiría editable en su consulta, RF-28).
        val enviado = item("f-local", remoto = "50", consulta = "c-1", numero = 8)
        val web = item("hcp-50", remoto = "50", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-1", numero = 8,
            campos = mapOf("qx" to CampoFicha(estado = "si", detalle = "")))
        val r = reemplazoAlLeer(paciente, listOf(enviado), listOf(web))
        assertEquals(listOf(web.copy(id = "f-local", origen = FichaAntecedente.ORIGEN_APP)), r.guardar)
        // En familiares manda la web: si la propia dejó de ser la vigente, se tiene que ver así (RF-12).
        val propiaEnviada = familiares("f-prop", remoto = "456")
        val leida = familiares("hcp-p456", remoto = "456", origen = FichaAntecedente.ORIGEN_WEB)
        assertEquals(FichaAntecedente.ORIGEN_WEB, reemplazoAlLeer(paciente, listOf(propiaEnviada), listOf(leida)).guardar.single().origen)
    }

    @Test
    fun el_item_vacio_se_conserva_salvo_que_la_web_ya_tenga_uno_para_esa_consulta() {
        val vacio = nuevoItem("f-vacio", paciente, "pediatria", "c-1", "", 6, null)
        assertEquals(emptyList(), reemplazoAlLeer(paciente, listOf(vacio), emptyList()).borrar, "RF-34")
        val web = item("hcp-50", remoto = "50", origen = FichaAntecedente.ORIGEN_WEB, consulta = "c-1", numero = 6)
        val r = reemplazoAlLeer(paciente, listOf(vacio), listOf(web))
        assertEquals(listOf("f-vacio"), r.borrar, "RF-32")
        assertEquals(listOf("hcp-50"), r.guardar.map { it.id })
    }

    @Test
    fun familiares_la_vigente_se_reemplaza_siempre_y_la_propia_pendiente_no() {
        val vigenteVieja = familiares("f-vig", remoto = "400", rol = FichaAntecedente.ROL_VIGENTE, consulta = null, origen = FichaAntecedente.ORIGEN_WEB)
        val propia = familiares("f-prop", campos = mapOf("hta" to CampoFicha(estado = "si", detalle = "")), tocados = setOf("hta"))
        val leidas = listOf(
            familiares("hcp-v456", remoto = "456", rol = FichaAntecedente.ROL_VIGENTE, consulta = "c-9", origen = FichaAntecedente.ORIGEN_WEB),
            familiares("hcp-p456", remoto = "456", rol = FichaAntecedente.ROL_PROPIA, consulta = "c-1", origen = FichaAntecedente.ORIGEN_WEB),
        )
        val r = reemplazoAlLeer(paciente, listOf(vigenteVieja, propia), leidas)
        assertEquals(listOf("f-vig"), r.guardar.map { it.id }, "la vigente conserva su fila y toma lo leído")
        assertEquals("456", r.guardar.single().remotoId)
        // La propia pendiente gana sobre la propia leída y toma su id en la web.
        assertEquals(listOf(propia.copy(remotoId = "456")), r.pendientesActualizados)
        assertEquals(emptyList(), r.borrar)
    }

    @Test
    fun solo_toca_la_ficha_de_pediatria_del_paciente_que_se_lee() {
        val otro = item("f-otro", remoto = "77", origen = FichaAntecedente.ORIGEN_WEB, pacienteId = "p-gemela")
        val r = reemplazoAlLeer(paciente, listOf(otro), emptyList())
        assertEquals(emptyList(), r.borrar, "RF-59: nunca se mezclan dos fichas de pediatría")
    }

    // ---------------------------------------------------------------- transición de la versión anterior (RF-51 a RF-53, D15)

    private fun viejo(id: String, categoria: String, clave: String, flag: Boolean, detalle: String, consulta: String? = "c-1") =
        Antecedente(id, paciente, "pediatria", categoria, clave, flag, detalle, consulta)

    private val etiqueta: (String, String) -> String = { _, clave -> clave.replaceFirstChar { it.uppercase() } }

    @Test
    fun con_item_se_aplica_en_el_item_y_el_no_pasa_a_sin_cargar_con_su_detalle_al_aviso() {
        val pasos = transicionPendientesViejos(
            listOf(viejo("a1", "personales", "alergias", true, "Polen"), viejo("a2", "personales", "qx", false, "Hernia"),
                viejo("a3", "personales", "traumatismos", false, "")),
            consultaSeEnvia = { true }, consultaTieneItem = { true }, version = VersionServidor.ACTUALIZADO, etiqueta = etiqueta,
        )
        assertEquals(
            listOf(
                PasoTransicion("a1", AccionTransicion.APLICAR_EN_ITEM, "c-1", "alergias", CampoFicha(estado = "si", detalle = "Polen"), null),
                PasoTransicion("a2", AccionTransicion.APLICAR_EN_ITEM, "c-1", "qx", CampoFicha(estado = "sin_cargar", detalle = ""), "Qx: Hernia"),
                PasoTransicion("a3", AccionTransicion.APLICAR_EN_ITEM, "c-1", "traumatismos", CampoFicha(estado = "sin_cargar", detalle = ""), null),
            ),
            pasos,
        )
    }

    @Test
    fun personales_sin_item_espera_al_nuevo_item_y_familiares_va_siempre() {
        val pasos = transicionPendientesViejos(
            listOf(viejo("a1", "personales", "otro", true, "x"), viejo("a2", "familiares", "hta", true, "Abuela"),
                viejo("a3", "personales", "enfermedad_actual", true, "Tos")),
            consultaSeEnvia = { true }, consultaTieneItem = { false }, version = VersionServidor.ACTUALIZADO, etiqueta = etiqueta,
        )
        assertEquals(AccionTransicion.ESPERAR_NUEVO_ITEM, pasos[0].accion)
        assertEquals(AVISO_TOCA_NUEVO_ITEM, "Tocá “Nuevo ítem” para enviar estos antecedentes")
        assertEquals(PasoTransicion("a2", AccionTransicion.APLICAR_EN_FAMILIARES, "c-1", "hta", CampoFicha(estado = "si", detalle = "Abuela"), null), pasos[1])
        assertEquals(AccionTransicion.ESPERAR_NUEVO_ITEM, pasos[2].accion)
    }

    @Test
    fun de_una_consulta_que_ya_no_se_envia_va_al_aviso_y_deja_de_estar_pendiente() {
        val pasos = transicionPendientesViejos(
            listOf(viejo("a1", "personales", "alergias", true, "Polen"), viejo("a2", "familiares", "dbt", false, ""),
                viejo("a3", "personales", "qx", true, "", consulta = null)),
            consultaSeEnvia = { it == "c-otra" }, consultaTieneItem = { true }, version = VersionServidor.ACTUALIZADO, etiqueta = etiqueta,
        )
        assertEquals(
            listOf(
                PasoTransicion("a1", AccionTransicion.AVISO_Y_LIMPIAR, "c-1", "alergias", null, "Alergias: Sí, Polen"),
                PasoTransicion("a2", AccionTransicion.AVISO_Y_LIMPIAR, "c-1", "dbt", null, "Dbt: No"),
                PasoTransicion("a3", AccionTransicion.AVISO_Y_LIMPIAR, null, "qx", null, "Qx: Sí"),
            ),
            pasos,
        )
    }

    @Test
    fun las_notas_no_se_reenvian_y_la_enfermedad_actual_vacia_no_borra() {
        val pasos = transicionPendientesViejos(
            listOf(viejo("a1", "familiares", "nota", true, "Nota"), viejo("a2", "personales", "nota", true, "Nota personal"),
                viejo("a3", "personales", "enfermedad_actual", false, "")),
            consultaSeEnvia = { true }, consultaTieneItem = { true }, version = VersionServidor.ACTUALIZADO, etiqueta = etiqueta,
        )
        // La de familiares ya está en los avisos (12.sqm, RF-44); la de personales se ve solo para leer (RF-41).
        assertEquals(listOf(AccionTransicion.LIMPIAR, AccionTransicion.LIMPIAR, AccionTransicion.LIMPIAR), pasos.map { it.accion })
    }

    @Test
    fun con_el_servidor_viejo_o_desconocido_no_hay_transicion_y_otras_hc_no_se_tocan() {
        val sucios = listOf(viejo("a1", "personales", "alergias", true, "Polen"))
        assertEquals(emptyList(), transicionPendientesViejos(sucios, { true }, { true }, VersionServidor.VIEJO, etiqueta), "RF-56")
        assertEquals(emptyList(), transicionPendientesViejos(sucios, { true }, { true }, VersionServidor.DESCONOCIDA, etiqueta))
        val deClinica = listOf(Antecedente("c1", paciente, "clinica", "personales", "alergias", true, "x", "c-1"))
        assertEquals(emptyList(), transicionPendientesViejos(deClinica, { true }, { true }, VersionServidor.ACTUALIZADO, etiqueta), "RF-60")
    }

    // ---------------------------------------------------------------- notas no llegadas (RF-44, D5)

    private fun aviso(id: String, texto: String, comparar: Boolean, origen: String = AvisoParaCopiar.NOTA_NO_LLEGADA) =
        AvisoParaCopiar(id, paciente, "pediatria", origen, texto, comparar, 1000)

    @Test
    fun la_nota_no_llegada_se_muestra_solo_si_difiere_de_la_vigente_y_con_el_servidor_actualizado() {
        val vigente = familiares("f-v", remoto = "456", rol = FichaAntecedente.ROL_VIGENTE, origen = FichaAntecedente.ORIGEN_WEB,
            campos = mapOf("nota" to CampoFicha(texto = "Abuela con HTA ")))
        val avisos = listOf(aviso("n1", "Abuela con HTA", comparar = true), aviso("n2", "Tío celíaco", comparar = true),
            aviso("d1", "Qx: Hernia", comparar = false, origen = AvisoParaCopiar.DETALLE_DE_NO))
        val r = avisosAMostrar(avisos, vigente, VersionServidor.ACTUALIZADO)
        assertEquals(listOf("n2", "d1"), r.mostrar.map { it.id })
        assertEquals(listOf("n1"), r.yaEstanEnLaWeb.map { it.id }, "igual a la vigente (sin contar espacios de los bordes)")
        // Con el servidor viejo o sin leer la vigente, las notas no se comparan ni se muestran (RF-56); los demás avisos sí.
        assertEquals(listOf("d1"), avisosAMostrar(avisos, vigente, VersionServidor.VIEJO).mostrar.map { it.id })
        assertEquals(listOf("d1"), avisosAMostrar(avisos, vigente, VersionServidor.DESCONOCIDA).mostrar.map { it.id })
        // Sin ficha vigente leída del todo (paciente sin familiares en la web), la nota se muestra.
        assertEquals(listOf("n1", "n2", "d1"), avisosAMostrar(avisos, null, VersionServidor.ACTUALIZADO).mostrar.map { it.id })
    }
}
