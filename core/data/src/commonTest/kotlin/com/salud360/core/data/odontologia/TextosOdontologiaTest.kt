package com.salud360.core.data.odontologia

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** Spec 101 RF-75 (DW-11, T4): las fechas se ven dd/mm/aaaa y la fecha y hora de las radiografías dd/mm/aaaa hh:mm (24 h). */
class TextosOdontologiaTest {

    @Test
    fun fecha_dd_mm_aaaa_con_ceros() {
        assertEquals("05/03/2026", fechaParaMostrar(LocalDate(2026, 3, 5)))
        assertEquals("31/12/2025", fechaParaMostrar(LocalDate(2025, 12, 31)))
        assertEquals("01/01/2030", fechaParaMostrar(LocalDate(2030, 1, 1)))
    }

    @Test
    fun fecha_y_hora_en_24_horas() {
        assertEquals("05/03/2026 09:07", fechaHoraParaMostrar(LocalDateTime(2026, 3, 5, 9, 7)))
        assertEquals("31/12/2025 23:59", fechaHoraParaMostrar(LocalDateTime(2025, 12, 31, 23, 59, 58)), "sin segundos")
        assertEquals("01/01/2026 00:00", fechaHoraParaMostrar(LocalDateTime(2026, 1, 1, 0, 0)))
        assertEquals("15/06/2026 13:30", fechaHoraParaMostrar(LocalDateTime(2026, 6, 15, 13, 30)))
    }

    @Test
    fun las_secciones_en_el_orden_y_con_los_titulos_de_la_web() {
        // RF-3: una sola fuente para la definición de la especialidad y la pantalla.
        assertEquals(
            listOf("Alerta Médica", "Radiografías", "Odontograma", "Plan de Tratamiento", "Trabajo Realizado"),
            TextosOdontologia.TITULOS_SECCIONES,
        )
    }

    @Test
    fun los_textos_de_la_edicion_de_filas() {
        // Cambio del 2026-11-20 (RF-56, RF-56c, RF-56d, RF-69c, RF-69e, RF-69f, RF-77).
        assertEquals("Editar", TextosOdontologia.EDITAR)
        assertEquals("Editar trabajo a realizar", TextosOdontologia.EDITAR_TRABAJO_A_REALIZAR)
        assertEquals("Editar trabajo realizado", TextosOdontologia.EDITAR_TRABAJO_REALIZADO)
        assertEquals("Guardar", TextosOdontologia.GUARDAR)
        assertEquals("Cancelar", TextosOdontologia.CANCELAR)
        assertEquals("TRABAJO ACTUALIZADO", TextosOdontologia.TRABAJO_ACTUALIZADO)
        assertEquals("ERROR AL ACTUALIZAR TRABAJO", TextosOdontologia.ERROR_ACTUALIZAR_TRABAJO)
        assertEquals("EL TRABAJO YA NO EXISTE", TextosOdontologia.TRABAJO_YA_NO_EXISTE)
    }
}
