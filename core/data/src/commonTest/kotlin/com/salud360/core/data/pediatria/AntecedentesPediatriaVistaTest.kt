package com.salud360.core.data.pediatria

import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 011, T14: lo que ve la pantalla de antecedentes de pediatría, armado con las reglas de T10 y T11 a partir de la copia local,
 * la versión del servidor, los avisos y la vista elegida. Sin red ni base.
 */
class AntecedentesPediatriaVistaTest {

    private val paciente = "p-1"
    private val abierta = Consulta("c-1", paciente, "m-1", "pediatria", "control", LocalDate(2026, 12, 29), EstadoConsulta.ABIERTA, remotoId = "88")

    private fun item(id: String, numero: Int, consulta: String?, remoto: String = id.removePrefix("f-"), origen: String = FichaAntecedente.ORIGEN_WEB) =
        FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.PERSONALES, consulta, "", remoto, numero, origen = origen)

    private fun ficha(id: String, remoto: String, rol: String, consulta: String? = null, origen: String = FichaAntecedente.ORIGEN_WEB, nota: String = "") =
        FichaAntecedente(id, paciente, "pediatria", FichaAntecedente.FAMILIARES, consulta, "", remoto, origen = origen, rol = rol,
            campos = if (nota.isEmpty()) emptyMap() else mapOf("nota" to CampoFicha(texto = nota)))

    private fun entrada(
        consulta: Consulta = abierta,
        copia: List<FichaAntecedente> = emptyList(),
        leidas: List<FichaAntecedente> = emptyList(),
        avisos: List<AvisoParaCopiar> = emptyList(),
        antecedentes: List<Antecedente> = emptyList(),
        pendientesViejos: Int = 0,
        version: VersionServidor = VersionServidor.ACTUALIZADO,
        error: String? = null,
        avisoDeEnvio: String? = null,
        vista: VistaDeItems = VistaDeItems.UNO_POR_VEZ,
    ) = EntradaAntecedentes(consulta, "m-1", copia, leidas, avisos, antecedentes, pendientesViejos, version, error, avisoDeEnvio, mapOf("familiares.nota" to 500), vista)

    private val copia = listOf(item("f-12", 2, "c-12"), item("f-11", 1, "c-11"), item("f-13", 3, "c-13"))

    @Test
    fun ordena_abre_el_ultimo_y_ofrece_nuevo_item_en_la_consulta_abierta_sin_item() {
        val ui = armarAntecedentesPediatria(entrada(copia = copia))
        assertEquals(listOf("f-11", "f-12", "f-13"), ui.items.map { it.id })
        assertEquals("f-13", ui.itemInicial?.id)
        assertTrue(ui.puedeNuevoItem)
        assertEquals(4, ui.numeroProvisorio)
        assertNull(ui.itemEditableId)
        assertEquals(VistaDeItems.UNO_POR_VEZ, ui.vista)
        assertEquals(500, ui.topes["familiares.nota"])
        assertFalse(ui.soloLectura)
    }

    @Test
    fun el_item_de_la_app_de_esta_consulta_abre_y_se_edita() {
        val local = item("f-local", 4, "c-1", remoto = "", origen = FichaAntecedente.ORIGEN_APP)
        val ui = armarAntecedentesPediatria(entrada(copia = copia + local))
        assertEquals("f-local", ui.itemInicial?.id)
        assertEquals("f-local", ui.itemEditableId)
        assertFalse(ui.puedeNuevoItem)
    }

    @Test
    fun en_una_consulta_cerrada_o_de_otro_medico_todo_es_solo_para_leer() {
        val local = item("f-local", 4, "c-1", remoto = "99", origen = FichaAntecedente.ORIGEN_APP)
        for (c in listOf(abierta.copy(estado = EstadoConsulta.CERRADA), abierta.copy(medicoId = "otro"))) {
            val ui = armarAntecedentesPediatria(entrada(consulta = c, copia = copia + local))
            assertNull(ui.itemEditableId)
            assertFalse(ui.puedeNuevoItem)
            assertTrue(ui.familiaresSoloLectura)
            assertEquals("f-local", ui.itemInicial?.id, "una consulta pasada abre la suya")
        }
    }

    @Test
    fun todos_va_del_mas_nuevo_al_mas_viejo() {
        assertEquals(listOf("f-13", "f-12", "f-11"), armarAntecedentesPediatria(entrada(copia = copia, vista = VistaDeItems.TODOS)).itemsEnVista.map { it.id })
        assertEquals(listOf("f-11", "f-12", "f-13"), armarAntecedentesPediatria(entrada(copia = copia)).itemsEnVista.map { it.id })
    }

    @Test
    fun familiares_con_la_propia_vieja_muestra_la_vigente_con_el_aviso_de_rf_12() {
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE, nota = "Nota vigente")
        val vieja = ficha("f-p", "400", FichaAntecedente.ROL_PROPIA, consulta = "c-1")
        val ui = armarAntecedentesPediatria(entrada(copia = listOf(vigente, vieja)))
        assertEquals("f-v", ui.familiares?.id)
        assertTrue(ui.familiaresSoloLectura)
        assertEquals(AVISO_FICHA_NO_VIGENTE, ui.avisoFichaNoVigente)
        // Sin propia, la vigente y se edita (la propia se crea al primer cambio).
        val sinPropia = armarAntecedentesPediatria(entrada(copia = listOf(vigente)))
        assertEquals("f-v", sinPropia.familiares?.id)
        assertFalse(sinPropia.familiaresSoloLectura)
        assertNull(sinPropia.avisoFichaNoVigente)
    }

    @Test
    fun con_el_servidor_viejo_todo_solo_para_leer_con_lo_leido_de_esta_consulta_y_el_aviso() {
        val leidaItem = item("hcp-vieja-personales-c-1", 0, "c-1", remoto = "").copy(rol = FichaAntecedente.ROL_LEIDA_SERVIDOR_VIEJO)
        val leidaFam = ficha("hcp-vieja-familiares-c-1", "", FichaAntecedente.ROL_LEIDA_SERVIDOR_VIEJO, consulta = "c-1")
        val ui = armarAntecedentesPediatria(entrada(copia = copia, leidas = listOf(leidaItem, leidaFam), version = VersionServidor.VIEJO))
        assertTrue(ui.soloLectura)
        assertEquals(AVISO_SERVIDOR_VIEJO, ui.avisoServidorViejo)
        assertEquals(listOf(leidaItem.id), ui.items.map { it.id }, "lo de la consulta tal como lo leyó, sin mezclar")
        assertEquals(leidaFam.id, ui.familiares?.id)
        assertFalse(ui.puedeNuevoItem)
        assertNull(ui.itemEditableId)
        assertTrue(ui.familiaresSoloLectura)
        // Sin nada leído todavía de esta consulta, la copia, igual solo para leer.
        assertEquals(listOf("f-11", "f-12", "f-13"), armarAntecedentesPediatria(entrada(copia = copia, version = VersionServidor.VIEJO)).items.map { it.id })
    }

    @Test
    fun con_version_desconocida_se_carga_como_con_el_actualizado() {
        val ui = armarAntecedentesPediatria(entrada(copia = copia, version = VersionServidor.DESCONOCIDA))
        assertFalse(ui.soloLectura)
        assertTrue(ui.puedeNuevoItem)
        assertNull(ui.avisoServidorViejo)
    }

    @Test
    fun avisos_para_copiar_aviso_de_envio_y_lo_que_espera_al_nuevo_item() {
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE, nota = "Igual")
        val avisos = listOf(
            AvisoParaCopiar("n1", paciente, "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Igual", true, 1),
            AvisoParaCopiar("n2", paciente, "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Distinta", true, 2),
        )
        val ui = armarAntecedentesPediatria(entrada(copia = listOf(vigente), avisos = avisos, pendientesViejos = 2, avisoDeEnvio = "Algunos no se guardaron"))
        assertEquals(listOf("n2"), ui.avisosParaCopiar.map { it.id })
        assertEquals("Algunos no se guardaron", ui.avisoDeEnvio)
        assertEquals(AVISO_TOCA_NUEVO_ITEM, ui.avisoNuevoItem, "RF-52")
        // Con el ítem ya creado no hace falta el aviso.
        val conItem = armarAntecedentesPediatria(entrada(copia = listOf(item("f-l", 1, "c-1", "", FichaAntecedente.ORIGEN_APP)), pendientesViejos = 2))
        assertNull(conItem.avisoNuevoItem)
    }

    @Test
    fun la_nota_de_personales_vieja_se_muestra_solo_para_leer() {
        val nota = Antecedente("a-n", paciente, "pediatria", "personales", "nota", true, "Nota personal vieja", "c-0")
        assertEquals("Nota personal vieja", armarAntecedentesPediatria(entrada(antecedentes = listOf(nota))).notaPersonalesVieja)
        assertNull(armarAntecedentesPediatria(entrada(antecedentes = listOf(nota.copy(detalle = " ")))).notaPersonalesVieja)
    }

    @Test
    fun la_vista_se_recuerda_como_texto_y_por_defecto_es_uno_por_vez() {
        assertEquals("hc.antecedentes.vista", CLAVE_VISTA_DE_ITEMS)
        assertEquals(VistaDeItems.UNO_POR_VEZ, vistaDesdeTexto(null))
        assertEquals(VistaDeItems.UNO_POR_VEZ, vistaDesdeTexto("otra"))
        assertEquals(VistaDeItems.TODOS, vistaDesdeTexto("TODOS"))
    }

    @Test
    fun cada_cambio_se_aplica_con_las_reglas_de_los_tres_estados() {
        val f = item("f-l", 1, "c-1", "", FichaAntecedente.ORIGEN_APP)
        val si = aplicarCambio(f, "qx", CambioDeCampo.Estado(EstadoCasilla.SI))
        assertEquals(CampoFicha(estado = "si", detalle = ""), si.campos["qx"])
        assertEquals(CampoFicha(estado = "si", detalle = "Hernia"), aplicarCambio(si, "qx", CambioDeCampo.Detalle("Hernia")).campos["qx"])
        assertEquals(CampoFicha(texto = "Tos"), aplicarCambio(f, "enfermedad_actual", CambioDeCampo.Texto("Tos")).campos["enfermedad_actual"])
    }

    // ---------------------------------------------------------------- T15: lo que la pantalla necesita además

    @Test
    fun con_el_bloque_roto_la_seccion_queda_solo_para_leer_con_lo_ultimo_leido() {
        val local = item("f-local", 4, "c-1", remoto = "", origen = FichaAntecedente.ORIGEN_APP)
        val vigente = ficha("f-v", "456", FichaAntecedente.ROL_VIGENTE)
        val ui = armarAntecedentesPediatria(entrada(copia = copia + local + vigente, error = "No se pudieron leer"))
        assertEquals("No se pudieron leer", ui.error)
        assertEquals(4, ui.items.size, "lo último leído se sigue viendo (RF-43)")
        assertNull(ui.itemEditableId)
        assertFalse(ui.puedeNuevoItem)
        assertTrue(ui.familiaresSoloLectura)
    }

    private fun internacion(id: String, item: String? = null, remoto: String? = null, activo: Boolean = true) =
        RegistroClinico(id, paciente, null, "pediatria", "internacion",
            campos = buildMap { item?.let { put("_item", it) }; remoto?.let { put("_item_remoto", it) }; put("motivo", id) }, activo = activo)

    @Test
    fun las_internaciones_van_en_su_item_y_las_demas_en_otras() {
        val local = item("f-local", 4, "c-1", remoto = "", origen = FichaAntecedente.ORIGEN_APP)
        val items = copia + local
        val g = agruparInternaciones(items, listOf(
            internacion("i1", item = "f-11", remoto = "11"),
            internacion("i2", remoto = "12"),
            internacion("i3", item = "f-local"),
            internacion("i4", remoto = "999"),
            internacion("i5"),
            internacion("i6", item = "f-11", activo = false),
            RegistroClinico("x", paciente, null, "pediatria", "interconsulta"),
        ))
        assertEquals(listOf("i1"), g.de("f-11").map { it.id })
        assertEquals(listOf("i2"), g.de("f-12").map { it.id }, "por el id de la web del ítem")
        assertEquals(listOf("i3"), g.de("f-local").map { it.id })
        assertEquals(emptyList(), g.de("f-13"))
        assertEquals(listOf("i4", "i5"), g.otras.map { it.id }, "ninguna desaparece (RF-35)")
    }

    @Test
    fun internaciones_no_pasa_a_no_ni_sin_cargar_con_internaciones_cargadas() {
        assertEquals(listOf(EstadoCasilla.SI), estadosPermitidos(CamposPediatria.INTERNACIONES, cantidadDeInternaciones = 2))
        assertEquals(EstadoCasilla.entries.toList(), estadosPermitidos(CamposPediatria.INTERNACIONES, cantidadDeInternaciones = 0))
        assertEquals(EstadoCasilla.entries.toList(), estadosPermitidos("qx", cantidadDeInternaciones = 2))
    }

    @Test
    fun el_aviso_de_nuevo_item_solo_en_una_consulta_que_se_envia() {
        assertEquals(AVISO_TOCA_NUEVO_ITEM, armarAntecedentesPediatria(entrada(pendientesViejos = 1)).avisoNuevoItem)
        assertNull(armarAntecedentesPediatria(entrada(consulta = abierta.copy(estado = EstadoConsulta.CERRADA), pendientesViejos = 1)).avisoNuevoItem)
        assertNull(armarAntecedentesPediatria(entrada(consulta = abierta.copy(medicoId = "otro"), pendientesViejos = 1)).avisoNuevoItem)
    }
}
