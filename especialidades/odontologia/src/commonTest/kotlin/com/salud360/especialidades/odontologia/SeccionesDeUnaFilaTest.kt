package com.salud360.especialidades.odontologia

import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.CAMPO_MEDICACION
import com.salud360.core.data.odontologia.CAMPO_TRATAMIENTO_MEDICO
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.OrtodonciaDelPaciente
import com.salud360.core.data.odontologia.RespuestaTratamiento
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TextosEscrituraOrtodoncia
import com.salud360.core.data.odontologia.TextosOrtodoncia
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 108 (A5 y A10; RF-1, RF-2, RF-11, RF-11b, RF-15, RF-17 a RF-17c, RF-30): las tarjetas de Historia médica, Examen clínico y
 * Examen intrabucal en pantalla. Editables en una consulta (autoguardado de 600 ms, que guarda en el dispositivo y nunca envía);
 * una sin cargar muestra directamente el formulario vacío con «Sin datos cargados en la web» y solo se guarda con un cambio; el
 * borrador de la historia médica con su aviso y «Descartar»; solo lectura sin el bloque y en la vista sin consulta. Tiempo virtual.
 */
class SeccionesDeUnaFilaTest {

    private class Registro {
        val guardados = mutableListOf<Pair<Long, FormularioDeUnaFila>>()
        var descartes = 0
        var indicador = 0
        var fallas = 0
        var fallar = false
        var demoraGuardado = 0L
    }

    private fun TestScope.estado(r: Registro, seccion: SeccionDeUnaFila = SeccionDeUnaFila.EXAMEN_CLINICO, soloLectura: Boolean = false) =
        EstadoSeccionDeUnaFila(
            scope = this,
            ahora = { testScheduler.currentTime },
            seccion = seccion,
            guardar = {
                if (r.demoraGuardado > 0) delay(r.demoraGuardado)
                if (r.fallar) error("sin espacio (simulado)")
                r.guardados += testScheduler.currentTime to it
            },
            borrarBorrador = { r.descartes++ },
            alGuardar = { r.indicador++ },
            alFallar = { r.fallas++ },
            soloLectura = soloLectura,
        )

    private fun fila(tipo: String, vararg campos: Pair<String, String>, id: String = "odw-x-1") =
        RegistroClinico(id, "p1", "c1", OdontologiaRepository.ESPECIALIDAD, tipo, campos = campos.toMap())

    private val clinico = fila(SeccionDeUnaFila.EXAMEN_CLINICO.tipo, "estructura_simetrica" to "1", "tercio_normal" to "0")
    private val historia = fila(SeccionDeUnaFila.HISTORIA_MEDICA.tipo, "check1" to "1", CAMPO_TRATAMIENTO_MEDICO to "si", CAMPO_MEDICACION to "Ibuprofeno")

    // ---------- Qué muestra la tarjeta ----------

    @Test
    fun antes_de_la_primera_lectura_no_muestra_nada() = runTest {
        val e = estado(Registro())
        assertNull(e.formulario)
        assertNull(e.aviso)
    }

    @Test
    fun con_fila_se_edita_lo_de_la_web() = runTest {
        val e = estado(Registro())
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        assertEquals(FormularioDeUnaFila(marcadas = setOf("estructura_simetrica")), e.formulario)
        assertNull(e.aviso)
        assertNull(e.marca)
        assertTrue(e.editable)
    }

    @Test
    fun la_fila_que_ya_no_figura_lleva_la_marca() = runTest {
        val e = estado(Registro())
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true, ausencias = AusenciasOdontologia(ids = setOf(clinico.id))))
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, e.marca)
    }

    @Test
    fun rf17_sin_cargar_en_la_web_muestra_el_formulario_vacio_con_el_aviso_sin_guardar_nada() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        assertEquals(FormularioDeUnaFila(), e.formulario, "directo, nada marcado")
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso, "una casilla vacía no es un «no» de la web")
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty(), "abrir la tarjeta no guarda")
    }

    @Test
    fun rf17_la_historia_medica_sin_cargar_se_abre_sin_si_ni_no() = runTest {
        val e = estado(Registro(), SeccionDeUnaFila.HISTORIA_MEDICA)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        assertEquals(FormularioDeUnaFila(tratamiento = RespuestaTratamiento.NINGUNA), e.formulario)
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso)
    }

    @Test
    fun rf17b_guardar_la_consulta_sin_cambios_no_crea_nada() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.volcarYa()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty())
    }

    @Test
    fun rf17b_el_primer_cambio_guarda_la_seccion_y_al_crearse_la_fila_se_va_el_aviso() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.marcar("nariz_grande", true)
        advanceUntilIdle()
        assertEquals(listOf(FormularioDeUnaFila(setOf("nariz_grande"))), r.guardados.map { it.second })
        e.mostrar(OrtodonciaDelPaciente(examenClinico = fila(clinico.tipo, "nariz_grande" to "1"), llegoElBloque = true))
        assertNull(e.aviso)
        assertEquals(setOf("nariz_grande"), e.formulario?.marcadas)
    }

    @Test
    fun rf17b_guardar_la_consulta_con_un_cambio_lo_guarda_ya_una_sola_vez() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.marcar("nariz_grande", true)
        e.volcarYa()
        assertEquals(listOf(FormularioDeUnaFila(setOf("nariz_grande"))), r.guardados.map { it.second })
        advanceUntilIdle()
        e.volcarYa()
        assertEquals(1, r.guardados.size)
    }

    @Test
    fun rf15_marcar_y_desmarcar_antes_del_autoguardado_no_guarda_nada() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.marcar("nariz_grande", true)
        advanceTimeBy(300)
        e.marcar("nariz_grande", false)
        e.volcarYa()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty(), "sin fila en la web: no se crea")
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        assertEquals(setOf("estructura_simetrica"), e.formulario?.marcadas, "nada quedó pendiente que tape la lectura")
    }

    @Test
    fun rf15_desmarcar_pasados_los_600_ms_guarda_lo_de_antes_para_que_el_repositorio_lo_deshaga() = runTest {
        // Lo guardado ya está en el dispositivo (aunque la lectura nueva todavía no haya llegado): volver al vacío es un cambio.
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.marcar("nariz_grande", true)
        advanceUntilIdle()
        e.marcar("nariz_grande", false)
        advanceUntilIdle()
        assertEquals(listOf(FormularioDeUnaFila(setOf("nariz_grande")), FormularioDeUnaFila()), r.guardados.map { it.second })
    }

    @Test
    fun rf17b_la_historia_vacia_con_una_casilla_sin_si_ni_no_guarda_el_borrador() = runTest {
        // El repositorio decide borrador o envío (historiaParaEnviar); acá solo se ve que el cambio se guarda.
        val r = Registro()
        val e = estado(r, SeccionDeUnaFila.HISTORIA_MEDICA)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        e.marcar("check3", true)
        advanceUntilIdle()
        assertEquals(listOf(FormularioDeUnaFila(setOf("check3"))), r.guardados.map { it.second })
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true, borradorHistoria = FormularioDeUnaFila(setOf("check3"))))
        assertEquals(TextosEscrituraOrtodoncia.FALTA_SI_NO, e.aviso)
        assertTrue(e.puedeDescartarBorrador)
    }

    @Test
    fun volcar_sin_nada_pendiente_no_guarda() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        e.volcarYa()
        assertTrue(r.guardados.isEmpty())
    }

    @Test
    fun rf17c_sin_el_bloque_de_la_web_queda_en_solo_lectura_sin_formulario() = runTest {
        // El servidor no informa la sección: no se sabe si hay una fila en la web y el envío entero la pisaría.
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = false))
        assertEquals(TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA, e.aviso)
        assertNull(e.formulario)
        e.marcar("nariz_grande", true)
        e.volcarYa()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty())
    }

    // ---------- Autoguardado (RF-3) ----------

    @Test
    fun marcar_una_casilla_guarda_600_ms_despues_el_formulario_entero() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        e.marcar("tercio_normal", true)
        advanceTimeBy(300)
        e.marcar("estructura_simetrica", false)
        advanceTimeBy(599); runCurrent()
        assertTrue(r.guardados.isEmpty())
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf(900L to FormularioDeUnaFila(marcadas = setOf("tercio_normal"))), r.guardados)
        assertEquals(1, r.indicador, "«Guardado» en la cabecera")
    }

    @Test
    fun un_cambio_que_no_cambia_nada_no_guarda() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        e.marcar("estructura_simetrica", true)
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty())
    }

    @Test
    fun historia_medica_elige_si_o_no_y_escribe_la_medicacion() = runTest {
        val r = Registro()
        val e = estado(r, SeccionDeUnaFila.HISTORIA_MEDICA)
        e.mostrar(OrtodonciaDelPaciente(historiaMedica = historia, llegoElBloque = true))
        assertEquals(FormularioDeUnaFila(setOf("check1"), RespuestaTratamiento.SI, "Ibuprofeno"), e.formulario)
        e.elegir(RespuestaTratamiento.NO)
        e.escribirMedicacion("")
        advanceUntilIdle()
        assertEquals(listOf(FormularioDeUnaFila(setOf("check1"), RespuestaTratamiento.NO, "")), r.guardados.map { it.second })
    }

    @Test
    fun una_lectura_nueva_no_pisa_lo_que_todavia_no_se_guardo() = runTest {
        val r = Registro()
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        e.marcar("nariz_grande", true)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = fila(clinico.tipo), llegoElBloque = true))
        assertEquals(setOf("estructura_simetrica", "nariz_grande"), e.formulario?.marcadas)
        advanceUntilIdle()
        // Ya guardado: la próxima lectura (lo que devolvió la web) sí se ve.
        e.mostrar(OrtodonciaDelPaciente(examenClinico = fila(clinico.tipo, "perfil_recto" to "1"), llegoElBloque = true))
        assertEquals(setOf("perfil_recto"), e.formulario?.marcadas)
    }

    @Test
    fun si_falla_el_guardado_avisa_a_la_cabecera() = runTest {
        val r = Registro().apply { fallar = true }
        val e = estado(r)
        e.mostrar(OrtodonciaDelPaciente(examenClinico = clinico, llegoElBloque = true))
        e.marcar("nariz_grande", true)
        advanceUntilIdle()
        assertEquals(1, r.fallas)
        assertEquals(0, r.indicador)
    }

    // ---------- Borrador de la historia médica (RF-11, RF-11b) ----------

    @Test
    fun el_borrador_se_muestra_con_su_aviso_y_descartar_vuelve_a_lo_de_la_web() = runTest {
        val r = Registro()
        val e = estado(r, SeccionDeUnaFila.HISTORIA_MEDICA)
        val borrador = FormularioDeUnaFila(setOf("check2"), medicacion = "Nada")
        e.mostrar(OrtodonciaDelPaciente(historiaMedica = historia, llegoElBloque = true, borradorHistoria = borrador))
        assertEquals(borrador, e.formulario)
        assertEquals(TextosEscrituraOrtodoncia.FALTA_SI_NO, e.aviso)
        assertTrue(e.puedeDescartarBorrador)

        e.descartarBorrador()
        advanceUntilIdle()
        assertEquals(1, r.descartes)
        assertEquals(FormularioDeUnaFila(setOf("check1"), RespuestaTratamiento.SI, "Ibuprofeno"), e.formulario, "lo de la web, ya")
        e.mostrar(OrtodonciaDelPaciente(historiaMedica = historia, llegoElBloque = true))
        assertNull(e.aviso)
        assertFalse(e.puedeDescartarBorrador)
    }

    @Test
    fun descartar_el_borrador_corta_lo_que_esperaba_guardarse() = runTest {
        val r = Registro()
        val e = estado(r, SeccionDeUnaFila.HISTORIA_MEDICA)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true, borradorHistoria = FormularioDeUnaFila(setOf("check2"))))
        e.marcar("check3", true)
        e.descartarBorrador()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty(), "no vuelve a crear el borrador")
        assertEquals(FormularioDeUnaFila(), e.formulario, "sin fila en la web: otra vez el formulario vacío")
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso)
    }

    @Test
    fun una_fila_de_la_web_sin_si_ni_no_exactos_se_abre_sin_opcion_y_sin_aviso_hasta_que_se_edita() = runTest {
        val e = estado(Registro(), SeccionDeUnaFila.HISTORIA_MEDICA)
        e.mostrar(OrtodonciaDelPaciente(historiaMedica = fila(historia.tipo, CAMPO_TRATAMIENTO_MEDICO to "Si"), llegoElBloque = true))
        assertEquals(RespuestaTratamiento.NINGUNA, e.formulario?.tratamiento)
        assertNull(e.aviso)
    }

    @Test
    fun el_borrador_es_solo_de_la_historia_medica() = runTest {
        val e = estado(Registro(), SeccionDeUnaFila.EXAMEN_INTRABUCAL)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true, borradorHistoria = FormularioDeUnaFila(setOf("check2"))))
        assertEquals(FormularioDeUnaFila(), e.formulario)
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso)
        assertFalse(e.puedeDescartarBorrador)
    }

    // ---------- Vista sin consulta (RF-2) ----------

    @Test
    fun rf2_en_solo_lectura_se_ve_lo_de_la_web_y_nada_se_cambia_ni_guarda() = runTest {
        val r = Registro()
        val e = estado(r, SeccionDeUnaFila.HISTORIA_MEDICA, soloLectura = true)
        e.mostrar(OrtodonciaDelPaciente(historiaMedica = historia, llegoElBloque = true, borradorHistoria = FormularioDeUnaFila(setOf("check2"))))
        assertFalse(e.editable)
        assertEquals(FormularioDeUnaFila(setOf("check1"), RespuestaTratamiento.SI, "Ibuprofeno"), e.formulario, "el borrador no tapa la web")
        assertNull(e.aviso)
        assertFalse(e.puedeDescartarBorrador)
        e.marcar("check4", true)
        e.elegir(RespuestaTratamiento.NO)
        e.escribirMedicacion("x")
        e.volcarYa()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty())
        assertEquals(setOf("check1"), e.formulario?.marcadas)
    }

    @Test
    fun rf17c_en_la_vista_sin_consulta_sin_cargar_avisa_sin_formulario() = runTest {
        val r = Registro()
        val e = estado(r, soloLectura = true)
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso)
        assertNull(e.formulario)
        e.marcar("nariz_grande", true)
        e.volcarYa()
        advanceUntilIdle()
        assertTrue(r.guardados.isEmpty())
    }

    // ---------- Código y acción de cada sección ----------

    @Test
    fun cada_seccion_con_su_codigo_del_servidor_y_su_accion_en_la_cola() {
        assertEquals(
            listOf("historia_medica", "examen_clinico", "examen_intrabucal"),
            SeccionDeUnaFila.entries.map(::codigoDeSeccion),
        )
        assertEquals(
            listOf(AccionOdontologia.HISTORIA_MEDICA, AccionOdontologia.EXAMEN_CLINICO, AccionOdontologia.EXAMEN_INTRABUCAL),
            SeccionDeUnaFila.entries.map(::accionDeSeccion),
        )
    }

    @Test
    fun la_etiqueta_solo_lectura_queda_en_la_vista_sin_consulta() {
        assertEquals("Solo lectura", etiquetaDeOrtodoncia(enLaVistaSinConsulta = true, etiquetaDeLaConsulta = null))
        assertNull(etiquetaDeOrtodoncia(enLaVistaSinConsulta = false, etiquetaDeLaConsulta = null), "en una consulta que escribe, ninguna")
        assertEquals("Solo lectura", etiquetaDeOrtodoncia(enLaVistaSinConsulta = false, etiquetaDeLaConsulta = "Solo lectura"))
    }
}
