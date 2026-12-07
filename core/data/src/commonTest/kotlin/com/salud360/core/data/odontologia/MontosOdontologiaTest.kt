package com.salud360.core.data.odontologia

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Montos del trabajo realizado de la web en centavos exactos, su formato y el saldo (spec 102, T9, RF-44, RF-44b). */
class MontosOdontologiaTest {

    // ---------- Centavos exactos ----------

    @Test
    fun los_montos_de_la_web_se_leen_en_centavos_exactos() {
        val casos = mapOf(
            "1500.50" to 150050L, "0.00" to 0L, "100" to 10000L, "100.5" to 10050L, "0.01" to 1L,
            "99999999.99" to 9999999999L, " 12.30 " to 1230L, "+5" to 500L, "007.10" to 710L,
        )
        for ((texto, centavos) in casos) assertEquals(centavos, centavosDeLaWeb(texto), texto)
    }

    @Test
    fun los_negativos_conservan_el_signo() {
        assertEquals(-25050L, centavosDeLaWeb("-250.50"))
        assertEquals(-50L, centavosDeLaWeb("-0.50"))
        assertEquals(-9999999999L, centavosDeLaWeb("-99999999.99"))
        assertEquals(0L, centavosDeLaWeb("-0.00"))
    }

    @Test
    fun lo_que_no_es_un_monto_exacto_es_null() {
        for (texto in listOf(null, "", " ", "abc", "1,50", "1.505", "1.", ".5", "--1", "1e3", "1 000", "12345678901234567890")) {
            assertNull(centavosDeLaWeb(texto), texto.toString())
        }
    }

    // ---------- Formato (RF-44b) ----------

    @Test
    fun se_muestran_con_dos_decimales_coma_y_sin_separador_de_miles() {
        assertEquals("1500,00", montoParaMostrar(150000))
        assertEquals("1500,50", montoParaMostrar(150050))
        assertEquals("0,00", montoParaMostrar(0))
        assertEquals("0,05", montoParaMostrar(5))
        assertEquals("99999999,99", montoParaMostrar(9999999999))
    }

    @Test
    fun los_negativos_llevan_el_signo_menos() {
        assertEquals("-250,50", montoParaMostrar(-25050))
        assertEquals("-0,50", montoParaMostrar(-50))
        assertEquals("-99999999,99", montoParaMostrar(-9999999999))
    }

    @Test
    fun ida_y_vuelta_texto_de_la_web_a_pantalla() {
        assertEquals("1500,50", montoParaMostrar(centavosDeLaWeb("1500.50")!!))
        assertEquals("-250,50", montoParaMostrar(centavosDeLaWeb("-250.50")!!))
    }

    // ---------- Filas y saldo (RF-44) ----------

    @Test
    fun una_fila_de_la_web_queda_con_su_id_propio_y_la_web_como_orden_de_carga() {
        val t = assertNotNull(trabajoRealizadoDeLaWeb(26, "2025-10-14", "Consulta", "1500.50", "-250.50"))
        assertEquals("odw-t26", t.id)
        assertEquals(LocalDate(2025, 10, 14), t.fecha)
        assertEquals("Consulta", t.texto)
        assertEquals(150050L, t.debe)
        assertEquals(-25050L, t.haber)
        assertEquals(26L, t.alta)
    }

    @Test
    fun una_fila_sin_fecha_o_con_un_monto_que_no_se_entiende_no_se_arma() {
        assertNull(trabajoRealizadoDeLaWeb(1, null, "x", "1.00", "0.00"))
        assertNull(trabajoRealizadoDeLaWeb(1, "2025-02-30", "x", "1.00", "0.00"))
        assertNull(trabajoRealizadoDeLaWeb(1, "2025-10-14", "x", "1,00", "0.00"))
        assertNull(trabajoRealizadoDeLaWeb(1, "2025-10-14", "x", "1.00", ""))
    }

    @Test
    fun el_saldo_es_el_de_la_101_con_centavos_y_negativos() {
        val filas = listOfNotNull(
            trabajoRealizadoDeLaWeb(27, "2025-10-15", "Pago", "0.00", "50.25"),
            trabajoRealizadoDeLaWeb(26, "2025-10-14", "Consulta", "100.00", "10.00"),
            trabajoRealizadoDeLaWeb(28, "2025-10-15", "Ajuste", "-5.50", "0.00"),
        )
        val conSaldo = conSaldos(filas)
        // Por fecha y, a igual fecha, por orden de alta en la web.
        assertEquals(listOf("odw-t26", "odw-t27", "odw-t28"), conSaldo.map { it.trabajo.id })
        assertEquals(listOf(9000L, 3975L, 3425L), conSaldo.map { it.saldo })
        assertEquals("34,25", montoParaMostrar(saldoActual(conSaldo)))
    }

    @Test
    fun el_saldo_a_favor_es_negativo_y_se_muestra_con_signo() {
        val filas = listOfNotNull(
            trabajoRealizadoDeLaWeb(1, "2025-10-14", "Seña", "0.00", "300.00"),
            trabajoRealizadoDeLaWeb(2, "2025-10-14", "Consulta", "49.50", "0.00"),
        )
        assertEquals("-250,50", montoParaMostrar(saldoActual(conSaldos(filas))))
    }

    @Test
    fun la_suma_de_centavos_no_pierde_precision() {
        // Con Double, 0.1 + 0.2 no da 0.3.
        val filas = listOfNotNull(
            trabajoRealizadoDeLaWeb(1, "2025-10-14", "a", "0.10", "0.00"),
            trabajoRealizadoDeLaWeb(2, "2025-10-14", "b", "0.20", "0.00"),
        )
        assertEquals("0,30", montoParaMostrar(saldoActual(conSaldos(filas))))
    }
}
