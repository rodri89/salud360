package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.ColorCara
import com.salud360.core.data.odontologia.Cruz
import com.salud360.core.data.odontologia.EstadoPieza
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.TextosOdontologia
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 101 RF-8, RF-8b, RF-33 a RF-38 (T11): qué zona del diagrama se tocó (con las proporciones de la spec: centro de 3/10
 * del lado; trazos de la cruz de 1/5 a 4/5 y de 1/5 de grosor), qué hace cada gesto sobre esa zona y el estado del odontograma
 * en pantalla con su autoguardado. Las coordenadas van de 0 a 1 en cada eje, con (0, 0) arriba a la izquierda.
 */
class OdontogramaPantallaTest {

    // ---------- Zonas del diagrama ----------

    @Test
    fun los_cuatro_triangulos_y_el_centro() {
        assertEquals(ZonaDiagrama.EnCara(Cara.SUPERIOR), zonaTocada(0.5f, 0.05f, conCruz = false))
        assertEquals(ZonaDiagrama.EnCara(Cara.INFERIOR), zonaTocada(0.5f, 0.95f, conCruz = false))
        assertEquals(ZonaDiagrama.EnCara(Cara.IZQUIERDA), zonaTocada(0.05f, 0.5f, conCruz = false))
        assertEquals(ZonaDiagrama.EnCara(Cara.DERECHA), zonaTocada(0.95f, 0.5f, conCruz = false))
        assertEquals(ZonaDiagrama.EnCara(Cara.CENTRO), zonaTocada(0.5f, 0.5f, conCruz = false))
    }

    @Test
    fun el_centro_tiene_3_decimos_del_lado_de_diametro() {
        assertEquals(ZonaDiagrama.EnCara(Cara.CENTRO), zonaTocada(0.64f, 0.5f, conCruz = false), "adentro del radio 0,15")
        assertEquals(ZonaDiagrama.EnCara(Cara.DERECHA), zonaTocada(0.66f, 0.5f, conCruz = false), "afuera del radio 0,15")
        assertEquals(ZonaDiagrama.EnCara(Cara.SUPERIOR), zonaTocada(0.5f, 0.34f, conCruz = false))
    }

    @Test
    fun sin_cruz_no_hay_trazos() {
        assertEquals(ZonaDiagrama.EnCara(Cara.SUPERIOR), zonaTocada(0.3f, 0.25f, conCruz = false))
    }

    @Test
    fun con_cruz_los_trazos_tapan_lo_de_abajo() {
        assertEquals(ZonaDiagrama.EnCruz, zonaTocada(0.5f, 0.5f, conCruz = true), "el cruce, encima del centro")
        assertEquals(ZonaDiagrama.EnCruz, zonaTocada(0.3f, 0.3f, conCruz = true))
        assertEquals(ZonaDiagrama.EnCruz, zonaTocada(0.3f, 0.25f, conCruz = true), "dentro del grosor (1/10 a cada lado)")
        assertEquals(ZonaDiagrama.EnCruz, zonaTocada(0.75f, 0.25f, conCruz = true), "el otro trazo")
        assertEquals(ZonaDiagrama.EnCruz, zonaTocada(0.21f, 0.79f, conCruz = true))
    }

    @Test
    fun los_trazos_no_llegan_a_las_esquinas_ni_cubren_todo() {
        assertEquals(ZonaDiagrama.EnCara(Cara.SUPERIOR), zonaTocada(0.12f, 0.1f, conCruz = true), "antes de 1/5: esquina libre")
        assertEquals(ZonaDiagrama.EnCara(Cara.IZQUIERDA), zonaTocada(0.05f, 0.5f, conCruz = true))
        assertEquals(ZonaDiagrama.EnCara(Cara.SUPERIOR), zonaTocada(0.5f, 0.05f, conCruz = true))
        assertEquals(ZonaDiagrama.EnCara(Cara.CENTRO), zonaTocada(0.5f, 0.645f, conCruz = true), "centro fuera del grosor de los trazos")
    }

    @Test
    fun fuera_del_diagrama_no_hay_zona() {
        assertNull(zonaTocada(-0.01f, 0.5f, conCruz = false))
        assertNull(zonaTocada(0.5f, 1.01f, conCruz = true))
    }

    // ---------- Gestos sobre la zona (RF-33 a RF-35) ----------

    @Test
    fun tocar_una_cara_cambia_su_color() {
        val pieza = aplicarToque(EstadoPieza(), zonaTocada(0.5f, 0.05f, conCruz = false))
        assertEquals(ColorCara.AZUL, pieza.color(Cara.SUPERIOR))
    }

    @Test
    fun con_cruz_tocar_los_trazos_avanza_la_cruz_y_no_la_cara_de_abajo() {
        val conCruz = EstadoPieza(cruz = Cruz.ROJA)
        val pieza = aplicarToque(conCruz, zonaTocada(0.3f, 0.25f, conCruz = true))
        assertEquals(Cruz.NEGRA, pieza.cruz)
        assertEquals(ColorCara.BLANCO, pieza.color(Cara.SUPERIOR))
    }

    @Test
    fun con_cruz_las_caras_libres_siguen_cambiando() {
        val pieza = aplicarToque(EstadoPieza(cruz = Cruz.NEGRA), zonaTocada(0.05f, 0.5f, conCruz = true))
        assertEquals(ColorCara.AZUL, pieza.color(Cara.IZQUIERDA))
        assertEquals(Cruz.NEGRA, pieza.cruz)
    }

    @Test
    fun con_cruz_el_centro_no_responde_ni_al_toque_ni_a_la_pulsacion_larga() {
        val conCruz = EstadoPieza(caras = mapOf(Cara.CENTRO to ColorCara.AZUL), cruz = Cruz.ROJA)
        val zona = zonaTocada(0.5f, 0.645f, conCruz = true)
        assertSame(conCruz, aplicarToque(conCruz, zona))
        assertSame(conCruz, aplicarPulsacionLarga(conCruz, zona))
    }

    @Test
    fun la_pulsacion_larga_solo_cuenta_en_el_centro() {
        assertEquals(Cruz.ROJA, aplicarPulsacionLarga(EstadoPieza(), zonaTocada(0.5f, 0.5f, conCruz = false)).cruz)
        assertEquals(Cruz.SIN, aplicarPulsacionLarga(EstadoPieza(), zonaTocada(0.5f, 0.05f, conCruz = false)).cruz, "en una cara no hace nada")
        assertEquals(EstadoPieza(), aplicarPulsacionLarga(EstadoPieza(), null))
    }

    @Test
    fun fuera_del_diagrama_no_pasa_nada() {
        assertEquals(EstadoPieza(), aplicarToque(EstadoPieza(), null))
    }

    // ---------- Estado del odontograma en pantalla (RF-8, RF-8b, RF-36 a RF-38) ----------

    private class Registro {
        val guardados = mutableListOf<OdontogramaPaciente>()
        val indicador = mutableListOf<Long>()
        val fallas = mutableListOf<Long>()
        var fallar = false
        var enLaBase = OdontogramaPaciente()
    }

    private fun TestScope.estado(r: Registro): Pair<EstadoOdontograma, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoOdontograma(
            scope = this,
            ahora = { testScheduler.currentTime },
            guardar = {
                if (r.fallar) error("sin espacio (simulado)")
                r.guardados += it
                r.enLaBase = it
            },
            leer = { r.enLaBase },
            alGuardar = { r.indicador += testScheduler.currentTime },
            alFallar = { r.fallas += testScheduler.currentTime },
            avisos = avisos,
        )
        return estado to avisos
    }

    @Test
    fun cada_gesto_se_autoguarda_y_avisa_una_vez() = runTest {
        val r = Registro()
        val (estado, avisos) = estado(r)
        estado.tocar(16, zonaTocada(0.5f, 0.5f, conCruz = false))
        estado.pulsacionLarga(26, zonaTocada(0.5f, 0.5f, conCruz = false))
        estado.tocarNumero(55)
        estado.escribirCasillero(85, "caries")
        estado.escribirTiempoEstimado("12 meses")
        estado.escribirPlanTratamiento("Conductos")
        advanceTimeBy(600); runCurrent()
        val esperado = OdontogramaPaciente(tiempoEstimado = "12 meses", planTratamiento = "Conductos")
            .cambiarPieza(16) { it.tocarCara(Cara.CENTRO) }
            .cambiarPieza(26) { it.pulsacionLargaCentro() }
            .cambiarPieza(55) { it.tocarNumero() }
            .cambiarPieza(85) { it.escribirCasillero("ca") }
        assertEquals(listOf(esperado), r.guardados, "un solo guardado con todo")
        assertEquals(listOf(600L), r.indicador)
        advanceTimeBy(1_400); runCurrent()
        assertEquals(AvisoBreve(TextosOdontologia.ODONTOGRAMA_GUARDADO, esError = false), avisos.actual)
    }

    @Test
    fun un_gesto_que_no_cambia_nada_no_guarda() = runTest {
        val r = Registro()
        val (estado, avisos) = estado(r)
        estado.cargar(OdontogramaPaciente().cambiarPieza(16) { it.pulsacionLargaCentro() })
        estado.tocar(16, zonaTocada(0.5f, 0.645f, conCruz = true)) // centro tapado por la cruz
        estado.tocar(16, null)
        advanceTimeBy(10_000); runCurrent()
        assertTrue(r.guardados.isEmpty())
        assertNull(avisos.actual)
    }

    @Test
    fun cargar_no_guarda_y_no_pisa_lo_tocado() = runTest {
        val r = Registro()
        val (estado, _) = estado(r)
        val guardado = OdontogramaPaciente(tiempoEstimado = "6 meses")
        estado.cargar(guardado)
        assertEquals(guardado, estado.odontograma)
        estado.escribirTiempoEstimado("8 meses")
        estado.cargar(OdontogramaPaciente(tiempoEstimado = "viejo"))
        assertEquals("8 meses", estado.odontograma.tiempoEstimado)
        advanceTimeBy(600); runCurrent()
        assertEquals(listOf(OdontogramaPaciente(tiempoEstimado = "8 meses")), r.guardados)
    }

    @Test
    fun el_casillero_queda_tal_cual_con_2_caracteres() = runTest {
        val (estado, _) = estado(Registro())
        estado.escribirCasillero(11, "aB3")
        assertEquals("aB", estado.odontograma.pieza(11).casillero)
    }

    @Test
    fun si_falla_el_guardado_avisa_la_falla_a_la_cabecera_sin_aviso_breve() = runTest {
        val r = Registro().apply { fallar = true }
        val (estado, avisos) = estado(r)
        estado.tocarNumero(11)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf(600L), r.fallas, "«Error al guardar» en la cabecera (RF-8c)")
        assertTrue(r.indicador.isEmpty())
        assertNull(avisos.actual, "ni «Odontograma guardado correctamente» ni otro aviso")
        r.fallar = false
        estado.tocarNumero(12)
        advanceTimeBy(600); runCurrent()
        assertEquals(listOf(10_600L), r.indicador, "el próximo guardado bueno vuelve a «Guardado»")
    }

    // ---------- Releer al desplegar la tarjeta (corrección C2, 2026-11-20) ----------

    @Test
    fun recargar_despues_de_guardar_trae_lo_de_la_otra_pestania() = runTest {
        val r = Registro()
        val (estado, _) = estado(r)
        estado.tocarNumero(11)
        advanceTimeBy(600); runCurrent()
        val deLaOtra = OdontogramaPaciente(tiempoEstimado = "6 meses").cambiarPieza(48) { it.pulsacionLargaCentro() }
        r.enLaBase = deLaOtra
        estado.recargar(); runCurrent()
        assertEquals(deLaOtra, estado.odontograma)
        assertEquals(1, r.guardados.size, "recargar no guarda")
    }

    @Test
    fun recargar_con_cambios_sin_guardar_no_los_pisa() = runTest {
        val r = Registro()
        val (estado, _) = estado(r)
        estado.escribirTiempoEstimado("12 me")
        r.enLaBase = OdontogramaPaciente(tiempoEstimado = "de la otra pestaña")
        estado.recargar(); runCurrent()
        assertEquals("12 me", estado.odontograma.tiempoEstimado)
        advanceTimeBy(600); runCurrent()
        assertEquals("12 me", r.enLaBase.tiempoEstimado)
    }
}
