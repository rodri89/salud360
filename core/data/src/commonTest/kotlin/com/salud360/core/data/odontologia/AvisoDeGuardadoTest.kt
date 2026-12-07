package com.salud360.core.data.odontologia

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Spec 101 RF-8b y RF-8c (T4): el aviso breve de «Alerta Médica» y «Odontograma» sale una sola vez por tanda de cambios,
 * cuando el guardado está confirmado y pasaron 2 segundos sin cambios nuevos; nunca sin cambios ni tras una falla. El reloj es
 * el del test: cada llamada recibe «ahora» en ms.
 */
class AvisoDeGuardadoTest {

    @Test
    fun un_cambio_guardado_avisa_a_los_2_segundos_una_sola_vez() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alConfirmarGuardado(650)
        assertFalse(aviso.avisoEn(1_000))
        assertFalse(aviso.avisoEn(1_999))
        assertTrue(aviso.avisoEn(2_000))
        assertFalse(aviso.avisoEn(2_001), "una sola vez")
        assertFalse(aviso.avisoEn(10_000))
    }

    @Test
    fun cambios_a_menos_de_2_segundos_dan_un_solo_aviso() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alConfirmarGuardado(650)
        aviso.alCambiar(1_500)
        assertFalse(aviso.avisoEn(2_000), "el segundo cambio corre la espera")
        aviso.alConfirmarGuardado(2_150)
        aviso.alCambiar(3_000)
        aviso.alConfirmarGuardado(3_650)
        assertFalse(aviso.avisoEn(4_999))
        assertTrue(aviso.avisoEn(5_000))
        assertFalse(aviso.avisoEn(9_000))
    }

    @Test
    fun sin_guardado_confirmado_no_hay_aviso() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        assertFalse(aviso.avisoEn(5_000))
        aviso.alConfirmarGuardado(6_000) // guardado lento: avisa recién al confirmarse
        assertTrue(aviso.avisoEn(6_000))
        assertFalse(aviso.avisoEn(6_001))
    }

    @Test
    fun un_cambio_nuevo_despues_del_guardado_espera_su_propio_guardado() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alConfirmarGuardado(650)
        aviso.alCambiar(1_000)
        assertFalse(aviso.avisoEn(3_500), "el último cambio todavía no se guardó")
        aviso.alConfirmarGuardado(3_600)
        assertTrue(aviso.avisoEn(3_600))
    }

    @Test
    fun una_tanda_nueva_vuelve_a_avisar() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alConfirmarGuardado(650)
        assertTrue(aviso.avisoEn(2_000))
        aviso.alCambiar(10_000)
        aviso.alConfirmarGuardado(10_650)
        assertFalse(aviso.avisoEn(11_999))
        assertTrue(aviso.avisoEn(12_000))
    }

    @Test
    fun sin_cambios_no_hay_aviso() {
        val aviso = AvisoDeGuardado()
        assertFalse(aviso.avisoEn(0))
        assertFalse(aviso.avisoEn(60_000))
        aviso.alConfirmarGuardado(1_000) // abrir y cerrar la sección guarda lo mismo: no es un cambio
        assertFalse(aviso.avisoEn(5_000))
    }

    @Test
    fun tras_una_falla_no_hay_aviso() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alFallar()
        assertFalse(aviso.avisoEn(2_000))
        assertFalse(aviso.avisoEn(10_000))
    }

    @Test
    fun una_falla_despues_de_confirmar_tambien_cancela_el_aviso() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alConfirmarGuardado(650)
        aviso.alCambiar(1_000)
        aviso.alFallar()
        assertFalse(aviso.avisoEn(5_000))
    }

    @Test
    fun despues_de_una_falla_un_cambio_nuevo_guardado_avisa() {
        val aviso = AvisoDeGuardado()
        aviso.alCambiar(0)
        aviso.alFallar()
        aviso.alCambiar(3_000)
        aviso.alConfirmarGuardado(3_650)
        assertTrue(aviso.avisoEn(5_000))
    }
}
