package com.salud360.core.data.sync

import com.salud360.core.data.repos.EstadoLicenciaRemoto
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Spec 008 (T9, RF-20, RF-21, RF-23, RF-24): cuándo se vuelve a consultar la licencia con la app abierta. Un `403
 * licencia_vencida` de cualquier HC, volver al frente y cada 30 min en primer plano; una a la vez y como mucho una por minuto;
 * una HC frenada que vuelve a estar vigente se destraba. Reloj virtual.
 */
class RevisionDeLicenciaTest {
    private val vigente = EstadoLicenciaRemoto.Vigente("2027-12-31", "2027-11-01", porVencer = false)

    private class Escena(val t: TestScope) {
        var revisiones = 0
        var respuesta: suspend () -> Map<String, EstadoLicenciaRemoto>? = { emptyMap() }
        val destrabadas = mutableListOf<String>()
        val r = RevisionDeLicencia(
            t.backgroundScope,
            revisar = { revisiones++; respuesta() },
            destrabar = { destrabadas += it },
            ahora = { t.testScheduler.currentTime },
        )
    }

    @Test
    fun un_rechazo_dispara_una_revision_y_una_rafaga_no_repite_antes_del_minuto() = runTest {
        val e = Escena(this)
        e.r.alRechazarLicencia("odontologia"); e.r.alRechazarLicencia("odontologia"); e.r.alRechazarLicencia("pediatria")
        runCurrent()
        assertEquals(1, e.revisiones, "uno a la vez")
        advanceTimeBy(30_000); e.r.alRechazarLicencia("odontologia"); runCurrent()
        assertEquals(1, e.revisiones, "como mucho una por minuto")
        advanceTimeBy(30_001); e.r.alRechazarLicencia("odontologia"); runCurrent()
        assertEquals(2, e.revisiones)
    }

    @Test
    fun cada_30_minutos_solo_en_primer_plano() = runTest {
        val e = Escena(this)
        e.r.alVolverAlFrente(); runCurrent()
        assertEquals(1, e.revisiones, "al volver al frente")
        advanceTimeBy(RevisionDeLicencia.CADA_MS); runCurrent()
        assertEquals(2, e.revisiones)
        e.r.alIrseAlFondo()
        advanceTimeBy(RevisionDeLicencia.CADA_MS * 3); runCurrent()
        assertEquals(2, e.revisiones, "en segundo plano no consulta")
        e.r.alVolverAlFrente(); runCurrent()
        assertEquals(3, e.revisiones)
        e.r.detener()
        advanceTimeBy(RevisionDeLicencia.CADA_MS * 2); runCurrent()
        assertEquals(3, e.revisiones, "detenida (cierre de sesión)")
    }

    @Test
    fun volver_al_frente_dos_veces_en_un_minuto_no_repite() = runTest {
        val e = Escena(this)
        e.r.alVolverAlFrente(); runCurrent()
        advanceTimeBy(10_000); e.r.alIrseAlFondo(); e.r.alVolverAlFrente(); runCurrent()
        assertEquals(1, e.revisiones)
    }

    @Test
    fun la_hc_frenada_que_vuelve_a_estar_vigente_se_destraba_una_vez() = runTest {
        val e = Escena(this)
        e.respuesta = { mapOf("pediatria" to vigente, "odontologia" to EstadoLicenciaRemoto.Vencida) }
        e.r.alRechazarLicencia("odontologia"); runCurrent()
        assertTrue(e.destrabadas.isEmpty(), "sigue vencida")
        e.respuesta = { mapOf("pediatria" to vigente, "odontologia" to vigente) }
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alVolverAlFrente(); runCurrent()
        assertEquals(listOf("odontologia"), e.destrabadas, "pediatría nunca estuvo frenada")
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alVolverAlFrente(); runCurrent()
        assertEquals(listOf("odontologia"), e.destrabadas, "ya destrabada")
    }

    @Test
    fun sin_respuesta_o_con_error_no_pasa_nada_y_se_reintenta_en_la_proxima_ocasion() = runTest {
        val e = Escena(this)
        e.respuesta = { error("sin red (simulado)") }
        e.r.alRechazarLicencia("odontologia"); runCurrent()
        e.respuesta = { mapOf("odontologia" to EstadoLicenciaRemoto.SinDato) }
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alVolverAlFrente(); runCurrent()
        assertTrue(e.destrabadas.isEmpty(), "sin dato no destraba")
        e.respuesta = { null }
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alVolverAlFrente(); runCurrent()
        e.respuesta = { mapOf("odontologia" to vigente) }
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alVolverAlFrente(); runCurrent()
        assertEquals(listOf("odontologia"), e.destrabadas)
        assertEquals(4, e.revisiones)
    }

    @Test
    fun al_iniciar_sesion_arranca_el_temporizador_sin_volver_a_preguntar_enseguida() = runTest {
        val e = Escena(this)
        e.r.alIniciarSesion(); runCurrent()
        assertEquals(0, e.revisiones, "el ingreso ya consultó la licencia")
        advanceTimeBy(10_000); e.r.alVolverAlFrente(); runCurrent()
        assertEquals(0, e.revisiones, "dentro del minuto")
        advanceTimeBy(RevisionDeLicencia.CADA_MS); runCurrent()
        assertEquals(1, e.revisiones)
        advanceTimeBy(RevisionDeLicencia.ANTI_REBOTE_MS); e.r.alRechazarLicencia("odontologia"); runCurrent()
        assertEquals(2, e.revisiones, "un rechazo pasado el minuto sí")
    }
}
