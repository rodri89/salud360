package com.salud360.core.data.odontologia

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 101 RF-51, RF-53, RF-54, RF-54b, RF-61, RF-62, RF-62b, RF-64, RF-66 y RF-67 (T3): el orden del plan de tratamiento,
 * los saldos del trabajo realizado, los montos de «Debe» y «Haber» y las validaciones de las altas.
 */
class ListasOdontologiaTest {

    private fun dia(d: Int, m: Int = 3, a: Int = 2026) = LocalDate(a, m, d)

    private fun plan(id: String, fecha: LocalDate, alta: Long) = TrabajoPlan(id, fecha, "trabajo $id", completado = false, alta = alta)

    private fun realizado(id: String, fecha: LocalDate, debe: Long, haber: Long, alta: Long) =
        TrabajoRealizado(id, fecha, "trabajo $id", debe, haber, alta)

    // ---------- Orden del plan (RF-53, RF-54, DW-8) ----------

    @Test
    fun plan_de_la_fecha_mas_reciente_a_la_mas_antigua() {
        val lista = listOf(plan("a", dia(1), 1), plan("b", dia(20), 2), plan("c", dia(10), 3))
        assertEquals(listOf("b", "c", "a"), ordenarPlan(lista).map { it.id })
    }

    @Test
    fun plan_a_igual_fecha_del_mas_viejo_al_mas_nuevo() {
        val lista = listOf(plan("nuevo", dia(5), 300), plan("viejo", dia(5), 100), plan("medio", dia(5), 200))
        assertEquals(listOf("viejo", "medio", "nuevo"), ordenarPlan(lista).map { it.id })
    }

    @Test
    fun la_fila_recien_agregada_queda_en_su_lugar_y_no_al_final() {
        val antes = listOf(plan("a", dia(10), 1), plan("b", dia(1), 2))
        val conNueva = antes + plan("nueva", dia(5), 3)
        assertEquals(listOf("a", "nueva", "b"), ordenarPlan(conNueva).map { it.id })
        val hoyRepetido = antes + plan("otra", dia(10), 4)
        assertEquals(listOf("a", "otra", "b"), ordenarPlan(hoyRepetido).map { it.id }, "a igual fecha, la nueva va después")
    }

    @Test
    fun cambiar_la_fecha_reubica_la_fila() {
        val lista = listOf(plan("a", dia(10), 1), plan("b", dia(5), 2), plan("c", dia(1), 3))
        val cambiada = lista.map { if (it.id == "c") it.copy(fecha = dia(20)) else it }
        assertEquals(listOf("c", "a", "b"), ordenarPlan(cambiada).map { it.id })
    }

    // ---------- Fecha de una fila del plan (RF-54b, DW-10) ----------

    @Test
    fun fecha_vacia_conserva_la_anterior_y_no_hay_nada_que_guardar() {
        assertNull(fechaNuevaDeFila(nueva = null, anterior = dia(3)))
    }

    @Test
    fun la_misma_fecha_no_es_un_cambio() {
        assertNull(fechaNuevaDeFila(nueva = dia(3), anterior = dia(3)))
    }

    @Test
    fun otra_fecha_se_guarda_aunque_sea_futura() {
        assertEquals(dia(4), fechaNuevaDeFila(nueva = dia(4), anterior = dia(3)))
        assertEquals(dia(1, 1, 2030), fechaNuevaDeFila(nueva = dia(1, 1, 2030), anterior = dia(3)))
    }

    // ---------- Validaciones de las altas (RF-51, RF-62, RF-62b) ----------

    @Test
    fun texto_vacio_o_con_espacios_no_se_puede_agregar() {
        assertFalse(textoObligatorioCargado(""))
        assertFalse(textoObligatorioCargado("   "))
        assertFalse(textoObligatorioCargado(" \n\t "))
        assertTrue(textoObligatorioCargado("Limpieza"))
        assertTrue(textoObligatorioCargado("  x  "))
    }

    @Test
    fun trabajo_realizado_sin_fecha_no_se_puede_agregar() {
        assertFalse(fechaCargadaParaAgregar(null))
        assertTrue(fechaCargadaParaAgregar(dia(1)))
        assertTrue(fechaCargadaParaAgregar(dia(1, 1, 2030)), "las fechas futuras se aceptan, como en la web")
    }

    // ---------- Avisos del alta de un trabajo realizado (RF-62, RF-62b, RF-62c) ----------

    @Test
    fun con_texto_y_fecha_vacios_primero_el_aviso_del_texto_y_despues_el_de_la_fecha() {
        assertEquals(
            listOf("Debe ingresar el trabajo realizado", "Debe ingresar la fecha"),
            avisosAlAgregarTrabajo(texto = "  ", fecha = null),
        )
    }

    @Test
    fun solo_falta_uno_sale_solo_ese_aviso() {
        assertEquals(listOf("Debe ingresar el trabajo realizado"), avisosAlAgregarTrabajo(texto = "", fecha = dia(1)))
        assertEquals(listOf("Debe ingresar la fecha"), avisosAlAgregarTrabajo(texto = "Extracción", fecha = null))
    }

    @Test
    fun con_texto_y_fecha_no_hay_avisos() {
        assertTrue(avisosAlAgregarTrabajo(texto = "Extracción", fecha = dia(1)).isEmpty())
        assertTrue(avisosAlAgregarTrabajo(texto = "Control", fecha = dia(1, 1, 2030)).isEmpty(), "fecha futura")
    }

    // ---------- Saldos del trabajo realizado (RF-64, DW-2) ----------

    @Test
    fun saldos_acumulados_desde_cero_por_fecha() {
        val filas = conSaldos(
            listOf(
                realizado("a", dia(1), debe = 1000, haber = 0, alta = 1),
                realizado("b", dia(2), debe = 0, haber = 400, alta = 2),
                realizado("c", dia(3), debe = 250, haber = 100, alta = 3),
            ),
        )
        assertEquals(listOf("a", "b", "c"), filas.map { it.trabajo.id })
        assertEquals(listOf(1000L, 600L, 750L), filas.map { it.saldo })
    }

    @Test
    fun una_fila_con_fecha_anterior_se_ubica_por_fecha_y_recalcula_las_siguientes() {
        val filas = conSaldos(
            listOf(
                realizado("a", dia(1), debe = 1000, haber = 0, alta = 1),
                realizado("c", dia(10), debe = 0, haber = 300, alta = 2),
                realizado("b", dia(5), debe = 500, haber = 0, alta = 3), // cargada última, con fecha del medio
            ),
        )
        assertEquals(listOf("a", "b", "c"), filas.map { it.trabajo.id })
        assertEquals(listOf(1000L, 1500L, 1200L), filas.map { it.saldo })
    }

    @Test
    fun a_igual_fecha_por_orden_de_carga() {
        val filas = conSaldos(
            listOf(
                realizado("segunda", dia(5), debe = 0, haber = 200, alta = 20),
                realizado("primera", dia(5), debe = 300, haber = 0, alta = 10),
            ),
        )
        assertEquals(listOf("primera", "segunda"), filas.map { it.trabajo.id })
        assertEquals(listOf(300L, 100L), filas.map { it.saldo })
    }

    @Test
    fun una_fila_en_cero_repite_el_saldo_anterior() {
        val filas = conSaldos(
            listOf(
                realizado("a", dia(1), debe = 800, haber = 0, alta = 1),
                realizado("cero", dia(2), debe = 0, haber = 0, alta = 2),
            ),
        )
        assertEquals(listOf(800L, 800L), filas.map { it.saldo })
    }

    @Test
    fun haber_mayor_que_lo_debido_da_saldo_negativo() {
        val filas = conSaldos(
            listOf(
                realizado("a", dia(1), debe = 100, haber = 0, alta = 1),
                realizado("b", dia(2), debe = 0, haber = 350, alta = 2),
            ),
        )
        assertEquals(-250L, filas.last().saldo)
        assertEquals(-250L, saldoActual(filas))
    }

    @Test
    fun la_baja_de_una_fila_intermedia_recalcula_las_siguientes() {
        val todas = listOf(
            realizado("a", dia(1), debe = 1000, haber = 0, alta = 1),
            realizado("b", dia(2), debe = 500, haber = 0, alta = 2),
            realizado("c", dia(3), debe = 0, haber = 200, alta = 3),
        )
        assertEquals(listOf(1000L, 1500L, 1300L), conSaldos(todas).map { it.saldo })
        val sinB = conSaldos(todas.filterNot { it.id == "b" })
        assertEquals(listOf("a", "c"), sinB.map { it.trabajo.id })
        assertEquals(listOf(1000L, 800L), sinB.map { it.saldo })
    }

    @Test
    fun sin_filas_no_hay_saldos() {
        assertTrue(conSaldos(emptyList()).isEmpty())
    }

    // ---------- Campo «Saldo» (RF-66, RF-67) ----------

    @Test
    fun saldo_actual_es_el_de_la_ultima_fila_o_cero() {
        assertEquals(0L, saldoActual(emptyList()))
        val filas = conSaldos(
            listOf(
                realizado("tarde", dia(9), debe = 0, haber = 100, alta = 1),
                realizado("temprano", dia(1), debe = 700, haber = 0, alta = 2),
            ),
        )
        assertEquals(600L, saldoActual(filas), "la última por fecha, no la última cargada")
    }

    @Test
    fun mientras_se_escribe_muestra_debe_menos_haber() {
        assertEquals(500L, saldoMientrasSeEscribe(debe = "800", haber = "300"))
        assertEquals(-300L, saldoMientrasSeEscribe(debe = "", haber = "300"), "vacío vale 0")
        assertEquals(800L, saldoMientrasSeEscribe(debe = "800", haber = ""))
        assertEquals(0L, saldoMientrasSeEscribe(debe = "", haber = ""), "todo borrado muestra 0")
        assertEquals(99_999_999L, saldoMientrasSeEscribe(debe = "99999999", haber = "0"))
    }

    // ---------- Montos de «Debe» y «Haber» (RF-61, DW-9) ----------

    @Test
    fun montos_enteros_de_hasta_8_digitos_se_aceptan() {
        assertEquals("0", aceptarMonto(nuevo = "0", anterior = ""))
        assertEquals("1500", aceptarMonto(nuevo = "1500", anterior = "150"))
        assertEquals("12345678", aceptarMonto(nuevo = "12345678", anterior = "1234567"))
    }

    @Test
    fun el_campo_vacio_se_acepta_y_vale_cero() {
        assertEquals("", aceptarMonto(nuevo = "", anterior = "15"))
        assertEquals(0L, valorDeMonto(""))
        assertEquals(15L, valorDeMonto("15"))
        assertEquals(7L, valorDeMonto("007"))
    }

    @Test
    fun lo_que_no_cumple_deja_el_valor_anterior() {
        listOf(
            "12.5", "12,5", // decimales
            "-5", // negativo
            "123456789", // 9 dígitos
            "abc", "12a", "1 000", " 12", "1e3", "+3", // texto pegado
            "١٢", // dígitos que no son 0 a 9
        ).forEach { nuevo ->
            assertEquals("42", aceptarMonto(nuevo = nuevo, anterior = "42"), "«$nuevo» no se acepta")
        }
    }

    // ---------- Edición de filas (cambio del 2026-11-20: RF-56b, RF-56c, RF-69d, RF-69e, RF-76) ----------

    @Test
    fun editar_el_plan_con_texto_vacio_o_con_espacios_avisa() {
        assertEquals(listOf("Debe ingresar el trabajo a realizar"), avisosAlEditarPlan(""))
        assertEquals(listOf("Debe ingresar el trabajo a realizar"), avisosAlEditarPlan("  \n "))
        assertTrue(avisosAlEditarPlan("Conducto").isEmpty())
    }

    @Test
    fun editar_un_trabajo_realizado_avisa_en_el_orden_de_RF_62c() {
        assertEquals(listOf("Debe ingresar el trabajo realizado", "Debe ingresar la fecha"), avisosAlEditarTrabajo(" ", null))
        assertEquals(listOf("Debe ingresar el trabajo realizado"), avisosAlEditarTrabajo("", dia(1)))
        assertEquals(listOf("Debe ingresar la fecha"), avisosAlEditarTrabajo("Corona", null))
        assertTrue(avisosAlEditarTrabajo("Corona", dia(1)).isEmpty())
    }

    @Test
    fun el_plan_sin_cambios_es_el_mismo_texto_tal_cual() {
        val fila = plan("a", dia(5), 1)
        assertTrue(planSinCambios(fila, "trabajo a"))
        assertFalse(planSinCambios(fila, "trabajo a "), "un espacio de más es otro texto")
        assertFalse(planSinCambios(fila, "Trabajo a"))
    }

    @Test
    fun el_trabajo_realizado_sin_cambios_compara_los_montos_como_numeros() {
        val fila = realizado("a", dia(5), debe = 0, haber = 7, alta = 1)
        assertTrue(trabajoSinCambios(fila, dia(5), "trabajo a", debe = "", haber = "7"), "vacío = 0")
        assertTrue(trabajoSinCambios(fila, dia(5), "trabajo a", debe = "0", haber = "007"), "«007» = 7")
        assertFalse(trabajoSinCambios(fila, dia(6), "trabajo a", debe = "0", haber = "7"), "otra fecha")
        assertFalse(trabajoSinCambios(fila, dia(5), "otro", debe = "0", haber = "7"), "otro texto")
        assertFalse(trabajoSinCambios(fila, dia(5), "trabajo a", debe = "1", haber = "7"), "otro debe")
        assertFalse(trabajoSinCambios(fila, dia(5), "trabajo a", debe = "0", haber = ""), "otro haber")
    }

    @Test
    fun editar_el_plan_solo_cambia_el_texto_y_no_su_lugar() {
        val fila = TrabajoPlan("b", dia(5), "viejo", completado = true, alta = 20)
        val editada = aplicarEdicionPlan(fila, "nuevo")
        assertEquals(TrabajoPlan("b", dia(5), "nuevo", completado = true, alta = 20), editada)
        val lista = listOf(plan("a", dia(5), 10), fila, plan("c", dia(5), 30))
        assertEquals(listOf("a", "b", "c"), ordenarPlan(lista.map { if (it.id == "b") editada else it }).map { it.id })
    }

    @Test
    fun editar_un_trabajo_realizado_conserva_el_orden_de_carga() {
        val fila = realizado("b", dia(5), debe = 100, haber = 0, alta = 20)
        val editada = aplicarEdicionTrabajo(fila, dia(6), "nuevo", debe = 300, haber = 50)
        assertEquals(TrabajoRealizado("b", dia(6), "nuevo", 300, 50, alta = 20), editada)
    }

    @Test
    fun una_fecha_nueva_reubica_la_fila_y_recalcula_los_saldos() {
        val a = realizado("a", dia(1), debe = 1000, haber = 0, alta = 1)
        val b = realizado("b", dia(5), debe = 500, haber = 0, alta = 2)
        val c = realizado("c", dia(9), debe = 0, haber = 300, alta = 3)
        fun conEdicion(editada: TrabajoRealizado) = conSaldos(listOf(a, b, c).map { if (it.id == editada.id) editada else it })

        // La fila del medio pasa a ser la última.
        val alFinal = conEdicion(aplicarEdicionTrabajo(b, dia(20), b.texto, debe = 500, haber = 0))
        assertEquals(listOf("a", "c", "b"), alFinal.map { it.trabajo.id })
        assertEquals(listOf(1000L, 700L, 1200L), alFinal.map { it.saldo })

        // La última pasa a una fecha anterior a todas.
        val alPrincipio = conEdicion(aplicarEdicionTrabajo(c, dia(1, m = 2), c.texto, debe = 0, haber = 300))
        assertEquals(listOf("c", "a", "b"), alPrincipio.map { it.trabajo.id })
        assertEquals(listOf(-300L, 700L, 1200L), alPrincipio.map { it.saldo })

        // Misma fecha que otra: desempata el orden de carga, que no cambia al editar.
        val mismaFecha = conEdicion(aplicarEdicionTrabajo(a, dia(5), a.texto, debe = 1000, haber = 0))
        assertEquals(listOf("a", "b", "c"), mismaFecha.map { it.trabajo.id }, "a (alta 1) antes que b (alta 2)")
        val mismaFechaB = conEdicion(aplicarEdicionTrabajo(b, dia(1), b.texto, debe = 500, haber = 0))
        assertEquals(listOf("a", "b", "c"), mismaFechaB.map { it.trabajo.id }, "b (alta 2) después de a (alta 1)")
        assertEquals(listOf(1000L, 1500L, 1200L), mismaFechaB.map { it.saldo })
    }
}
