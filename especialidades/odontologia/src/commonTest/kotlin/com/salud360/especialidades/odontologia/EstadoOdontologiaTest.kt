package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.repos.AlertaMedica
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 101 RF-8, RF-8b, RF-8c y RF-10 a RF-13 (T10): el autoguardado de «Alerta Médica» (600 ms después del último cambio),
 * el aviso breve una sola vez por tanda (2 s sin cambios después de guardar), la falla (aviso de error, sin «Guardado» ni aviso
 * de guardado) y el estado de la alerta. Tiempo virtual: el reloj es el del planificador del test.
 */
class EstadoOdontologiaTest {

    /** Lo que pasa alrededor del autoguardado, anotado con la hora virtual. */
    private class Registro {
        val guardados = mutableListOf<Pair<Long, String>>()
        val indicador = mutableListOf<Long>()
        val avisos = mutableListOf<Long>()
        val fallas = mutableListOf<Long>()
        var fallar = false
        var demoraGuardado = 0L
        /** Lo que hay en la base para la alerta (lo escribe el guardado de esta pestaña o «otra pestaña» en el test). */
        var alertaEnLaBase = AlertaMedica()
        var demoraLectura = 0L
    }

    private fun TestScope.autoguardado(r: Registro, scope: CoroutineScope = this): Autoguardado<String> {
        val ahora = { testScheduler.currentTime }
        return Autoguardado(
            scope = scope,
            ahora = ahora,
            guardar = { valor ->
                if (r.demoraGuardado > 0) delay(r.demoraGuardado)
                if (r.fallar) error("sin espacio (simulado)")
                r.guardados += ahora() to valor
            },
            alGuardar = { r.indicador += ahora() },
            alFallar = { r.fallas += ahora() },
            alAvisar = { r.avisos += ahora() },
        )
    }

    // ---------- Autoguardado (RF-8) ----------

    @Test
    fun guarda_600_ms_despues_del_ultimo_cambio() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("S")
        advanceTimeBy(599); runCurrent()
        assertTrue(r.guardados.isEmpty())
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf(600L to "S"), r.guardados)
        assertEquals(listOf(600L), r.indicador, "enciende el «Guardado» de la cabecera")
    }

    @Test
    fun cambios_seguidos_guardan_una_sola_vez_lo_ultimo() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("A"); advanceTimeBy(300)
        a.cambiar("Al"); advanceTimeBy(300)
        a.cambiar("Ale"); advanceTimeBy(600); runCurrent()
        assertEquals(listOf(1200L to "Ale"), r.guardados)
    }

    @Test
    fun un_cambio_durante_el_guardado_se_guarda_despues() = runTest {
        val r = Registro().apply { demoraGuardado = 100 }
        val a = autoguardado(r)
        a.cambiar("viejo"); advanceTimeBy(650) // el guardado de «viejo» está en curso
        a.cambiar("nuevo"); advanceTimeBy(5_000); runCurrent()
        assertEquals("nuevo", r.guardados.last().second)
    }

    @Test
    fun sin_cambios_no_guarda_ni_avisa() = runTest {
        val r = Registro()
        autoguardado(r)
        advanceTimeBy(10_000); runCurrent()
        assertTrue(r.guardados.isEmpty() && r.indicador.isEmpty() && r.avisos.isEmpty())
    }

    // ---------- Cambios sin guardar (corrección C2, 2026-11-20) ----------

    @Test
    fun hay_cambios_sin_guardar_desde_el_cambio_hasta_que_se_guarda() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        assertFalse(a.hayCambiosSinGuardar)
        a.cambiar("S")
        assertTrue(a.hayCambiosSinGuardar)
        advanceTimeBy(600); runCurrent()
        assertFalse(a.hayCambiosSinGuardar)
    }

    @Test
    fun tras_una_falla_siguen_los_cambios_sin_guardar() = runTest {
        val r = Registro().apply { fallar = true }
        val a = autoguardado(r)
        a.cambiar("S"); advanceTimeBy(1_000); runCurrent()
        assertTrue(a.hayCambiosSinGuardar, "lo escrito no está en la base")
        r.fallar = false
        a.cambiar("SI"); advanceTimeBy(600); runCurrent()
        assertFalse(a.hayCambiosSinGuardar)
    }

    @Test
    fun un_cambio_durante_el_guardado_sigue_sin_guardar_hasta_su_propio_guardado() = runTest {
        val r = Registro().apply { demoraGuardado = 100 }
        val a = autoguardado(r)
        a.cambiar("viejo"); advanceTimeBy(650)
        a.cambiar("nuevo"); runCurrent()
        assertTrue(a.hayCambiosSinGuardar)
        advanceTimeBy(5_000); runCurrent()
        assertFalse(a.hayCambiosSinGuardar)
    }

    // ---------- Aviso breve (RF-8b) ----------

    @Test
    fun avisa_una_vez_a_los_2_segundos_del_ultimo_cambio() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("S")
        advanceTimeBy(1_999); runCurrent()
        assertTrue(r.avisos.isEmpty())
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf(2_000L), r.avisos)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(1, r.avisos.size, "una sola vez")
    }

    @Test
    fun cambios_a_menos_de_2_segundos_dan_un_solo_aviso() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("a"); advanceTimeBy(1_500)
        a.cambiar("ab"); advanceTimeBy(1_500)
        a.cambiar("abc"); advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf(5_000L), r.avisos)
        assertEquals(3, r.guardados.size, "cada cambio separado por más de 600 ms se guarda")
    }

    @Test
    fun una_tanda_nueva_vuelve_a_avisar() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("a"); advanceTimeBy(5_000); runCurrent()
        a.cambiar("b"); advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf(2_000L, 7_000L), r.avisos)
    }

    // ---------- Falla (RF-8c) ----------

    @Test
    fun si_falla_avisa_el_error_y_no_enciende_guardado_ni_avisa_guardado() = runTest {
        val r = Registro().apply { fallar = true }
        val a = autoguardado(r)
        a.cambiar("S"); advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf(600L), r.fallas)
        assertTrue(r.indicador.isEmpty())
        assertTrue(r.avisos.isEmpty())
    }

    @Test
    fun despues_de_una_falla_un_cambio_que_se_guarda_avisa() = runTest {
        val r = Registro().apply { fallar = true }
        val a = autoguardado(r)
        a.cambiar("S"); advanceTimeBy(1_000); runCurrent()
        r.fallar = false
        a.cambiar("SI"); advanceTimeBy(10_000); runCurrent()
        assertEquals(listOf(1_600L), r.indicador)
        assertEquals(listOf(3_000L), r.avisos)
    }

    // ---------- Avisos breves ----------

    @Test
    fun el_aviso_breve_desaparece_solo_y_uno_nuevo_reemplaza_al_anterior() = runTest {
        val avisos = AvisosBreves(this)
        avisos.mostrar("uno")
        assertEquals(AvisoBreve("uno", esError = false), avisos.actual)
        advanceTimeBy(DURACION_AVISO_MS - 1); runCurrent()
        assertEquals("uno", avisos.actual?.texto)
        avisos.mostrar("dos", esError = true)
        advanceTimeBy(DURACION_AVISO_MS - 1); runCurrent()
        assertEquals(AvisoBreve("dos", esError = true), avisos.actual, "el nuevo dura lo suyo")
        advanceTimeBy(1); runCurrent()
        assertNull(avisos.actual)
    }

    // ---------- Alerta médica (RF-10 a RF-13, RF-8b, RF-8c) ----------

    private fun TestScope.estadoAlerta(r: Registro, guardadas: MutableList<AlertaMedica>): Pair<EstadoAlerta, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoAlerta(
            scope = this,
            ahora = { testScheduler.currentTime },
            guardar = {
                if (r.fallar) error("sin espacio (simulado)")
                guardadas += it
                r.alertaEnLaBase = it
            },
            leer = {
                val leida = r.alertaEnLaBase // lo que había al empezar a leer
                if (r.demoraLectura > 0) delay(r.demoraLectura)
                leida
            },
            alGuardar = { r.indicador += testScheduler.currentTime },
            alFallar = { r.fallas += testScheduler.currentTime },
            avisos = avisos,
        )
        return estado to avisos
    }

    @Test
    fun sin_elegir_no_muestra_icono_ni_descripcion() = runTest {
        val (estado, _) = estadoAlerta(Registro(), mutableListOf())
        assertNull(estado.alerta.alerta)
        assertFalse(estado.conAlerta, "sin ícono ni descripción (RF-13)")
    }

    @Test
    fun cargar_lo_guardado_no_es_un_cambio() = runTest {
        val guardadas = mutableListOf<AlertaMedica>()
        val r = Registro()
        val (estado, avisos) = estadoAlerta(r, guardadas)
        estado.cargar(AlertaMedica(alerta = true, descripcion = "Alergia"))
        advanceTimeBy(10_000); runCurrent()
        assertTrue(estado.conAlerta)
        assertTrue(guardadas.isEmpty(), "abrir la sección no guarda")
        assertNull(avisos.actual, "ni avisa")
    }

    @Test
    fun lo_cargado_no_pisa_lo_que_el_medico_ya_toco() = runTest {
        val (estado, _) = estadoAlerta(Registro(), mutableListOf())
        estado.elegir(true)
        estado.cargar(AlertaMedica(alerta = false, descripcion = "vieja"))
        assertEquals(AlertaMedica(alerta = true), estado.alerta)
    }

    @Test
    fun elegir_si_y_escribir_guarda_y_avisa_alerta_guardada() = runTest {
        val guardadas = mutableListOf<AlertaMedica>()
        val r = Registro()
        val (estado, avisos) = estadoAlerta(r, guardadas)
        estado.elegir(true)
        assertTrue(estado.conAlerta, "ícono y descripción con SI (RF-11)")
        estado.escribirDescripcion("Alergia a la penicilina")
        advanceTimeBy(600); runCurrent()
        assertEquals(listOf(AlertaMedica(alerta = true, descripcion = "Alergia a la penicilina")), guardadas)
        assertEquals(listOf(600L), r.indicador)
        advanceTimeBy(1_400); runCurrent()
        assertEquals(AvisoBreve(TextosOdontologia.ALERTA_GUARDADA, esError = false), avisos.actual)
    }

    @Test
    fun no_oculta_sin_borrar_la_descripcion() = runTest {
        val guardadas = mutableListOf<AlertaMedica>()
        val (estado, _) = estadoAlerta(Registro(), guardadas)
        estado.cargar(AlertaMedica(alerta = true, descripcion = "Hipertenso"))
        estado.elegir(false)
        assertFalse(estado.conAlerta, "sin ícono ni descripción (RF-12)")
        advanceTimeBy(600); runCurrent()
        assertEquals(AlertaMedica(alerta = false, descripcion = "Hipertenso"), guardadas.single())
        estado.elegir(true)
        assertEquals("Hipertenso", estado.alerta.descripcion, "vuelve a SI y reaparece")
    }

    @Test
    fun si_falla_avisa_alerta_medica_fallo_y_no_enciende_guardado() = runTest {
        val r = Registro().apply { fallar = true }
        val (estado, avisos) = estadoAlerta(r, mutableListOf())
        estado.elegir(true)
        advanceTimeBy(600); runCurrent()
        assertEquals(AvisoBreve(TextosOdontologia.ALERTA_FALLO, esError = true), avisos.actual)
        assertEquals(listOf(600L), r.fallas, "«Error al guardar» en la cabecera (RF-8c)")
        assertTrue(r.indicador.isEmpty())
        advanceTimeBy(10_000); runCurrent()
        assertNull(avisos.actual, "no sale «ALERTA MÉDICA GUARDADA» después")
    }

    @Test
    fun tras_la_falla_un_guardado_que_sale_bien_vuelve_a_encender_guardado() = runTest {
        val r = Registro().apply { fallar = true }
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.elegir(true)
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf(600L), r.fallas)
        r.fallar = false
        estado.escribirDescripcion("x")
        advanceTimeBy(600); runCurrent()
        assertEquals(listOf(1_600L), r.indicador, "avisarGuardadoLocal() apaga el «Error al guardar»")
        assertEquals(1, r.fallas.size)
    }

    // ---------- Releer al desplegar la tarjeta (corrección C2, 2026-11-20) ----------

    @Test
    fun recargar_sin_cambios_trae_lo_de_la_otra_pestania() = runTest {
        val r = Registro().apply { alertaEnLaBase = AlertaMedica(alerta = false, descripcion = "vieja") }
        val (estado, avisos) = estadoAlerta(r, mutableListOf())
        estado.recargar(); runCurrent()
        assertEquals(AlertaMedica(alerta = false, descripcion = "vieja"), estado.alerta)
        r.alertaEnLaBase = AlertaMedica(alerta = true, descripcion = "de la otra pestaña")
        estado.recargar(); runCurrent()
        assertEquals(AlertaMedica(alerta = true, descripcion = "de la otra pestaña"), estado.alerta)
        assertNull(avisos.actual, "recargar no guarda ni avisa")
    }

    @Test
    fun recargar_con_un_cambio_sin_guardar_no_lo_pisa() = runTest {
        val r = Registro()
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.elegir(true)
        estado.escribirDescripcion("a medio escribir")
        r.alertaEnLaBase = AlertaMedica(alerta = false, descripcion = "de la otra pestaña")
        estado.recargar(); runCurrent() // antes de los 600 ms: todavía sin guardar
        assertEquals(AlertaMedica(alerta = true, descripcion = "a medio escribir"), estado.alerta)
        advanceTimeBy(600); runCurrent()
        assertEquals(AlertaMedica(alerta = true, descripcion = "a medio escribir"), r.alertaEnLaBase, "y se guarda lo de esta pestaña")
    }

    @Test
    fun recargar_despues_de_guardar_trae_lo_de_la_otra_pestania() = runTest {
        val r = Registro()
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.elegir(true)
        advanceTimeBy(600); runCurrent() // guardado: lo tocado ya está en la base
        r.alertaEnLaBase = AlertaMedica(alerta = false, descripcion = "de la otra pestaña")
        estado.recargar(); runCurrent()
        assertEquals(AlertaMedica(alerta = false, descripcion = "de la otra pestaña"), estado.alerta)
        estado.cargar(AlertaMedica(alerta = true, descripcion = "otra vez"))
        assertEquals(AlertaMedica(alerta = true, descripcion = "otra vez"), estado.alerta, "cargar también reemplaza si no hay nada pendiente")
    }

    @Test
    fun recargar_tras_una_falla_no_pisa_lo_que_no_se_guardo() = runTest {
        val r = Registro().apply { fallar = true }
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.escribirDescripcion("no se pudo guardar")
        advanceTimeBy(1_000); runCurrent()
        estado.recargar(); runCurrent()
        assertEquals("no se pudo guardar", estado.alerta.descripcion)
    }

    @Test
    fun una_lectura_que_termina_despues_de_un_cambio_no_lo_pisa() = runTest {
        val r = Registro().apply { demoraLectura = 100; alertaEnLaBase = AlertaMedica(alerta = false) }
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.recargar()
        advanceTimeBy(50)
        estado.elegir(true) // durante la lectura
        advanceTimeBy(1_000); runCurrent() // la lectura vuelve (y además se guarda)
        assertEquals(true, estado.alerta.alerta)
    }

    @Test
    fun una_lectura_que_termina_despues_de_un_guardado_no_trae_lo_viejo() = runTest {
        val r = Registro().apply { demoraLectura = 1_000 }
        val (estado, _) = estadoAlerta(r, mutableListOf())
        estado.elegir(true)
        advanceTimeBy(100)
        estado.recargar() // empieza antes del guardado y termina después
        advanceTimeBy(5_000); runCurrent()
        assertEquals(true, estado.alerta.alerta)
    }

    // ---------- Botón «Guardar» de la consulta (2026-12-05): volcar ya lo pendiente ----------

    @Test
    fun volcar_ya_guarda_el_ultimo_cambio_sin_esperar_y_una_sola_vez() = runTest {
        val r = Registro()
        val a = autoguardado(r)
        a.cambiar("uno")
        a.cambiar("dos")
        a.volcarYa()
        assertEquals(listOf(0L to "dos"), r.guardados, "sin esperar los 600 ms")
        assertFalse(a.hayCambiosSinGuardar)
        advanceTimeBy(2_000)
        assertEquals(1, r.guardados.size, "el autoguardado programado no vuelve a guardar")
        a.volcarYa()
        assertEquals(1, r.guardados.size, "sin cambios, nada")
    }
}
