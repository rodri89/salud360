package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TrabajoRealizado
import kotlinx.coroutines.CompletableDeferred
import com.salud360.core.data.odontologia.ResultadoEdicion
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 101 RF-60 a RF-69b (T13): «Trabajo Realizado» en pantalla. Validación del alta en el orden de RF-62c (dos avisos, uno
 * después del otro), montos que solo aceptan enteros de hasta 8 dígitos, el campo «Saldo» (saldo actual al abrir, agregar o
 * eliminar; debe − haber mientras se escribe), saldos recalculados por fecha, baja con confirmación y fallos sin tocar nada.
 */
class TrabajoRealizadoTest {
    private val hoy = LocalDate.parse("2026-11-19")
    private fun dia(d: String) = LocalDate.parse(d)

    private class DatosFalsos(inicial: List<TrabajoRealizado> = emptyList()) : DatosTrabajos {
        val filas = inicial.toMutableList()
        var fallar = false
        var alta = 100L
        var espera: CompletableDeferred<Unit>? = null
        override suspend fun leer() = filas.toList()
        override suspend fun agregar(fecha: LocalDate, texto: String, debe: Long, haber: Long): TrabajoRealizado {
            espera?.await()
            if (fallar) error("sin espacio (simulado)")
            return TrabajoRealizado("n$alta", fecha, texto, debe, haber, alta++).also { filas += it }
        }
        override suspend fun eliminar(id: String): Boolean {
            if (fallar) error("sin espacio (simulado)")
            return filas.removeAll { it.id == id }
        }
        val ediciones = mutableListOf<TrabajoRealizado>()
        /** Como el repositorio: relee la fila, «ya no existe» si no está, «sin cambios» si los cuatro campos son iguales. */
        override suspend fun editar(id: String, fecha: LocalDate, texto: String, debe: Long, haber: Long): ResultadoEdicion {
            if (fallar) error("sin espacio (simulado)")
            val i = filas.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return ResultadoEdicion.YA_NO_EXISTE
            val nueva = filas[i].copy(fecha = fecha, texto = texto, debe = debe, haber = haber)
            if (nueva == filas[i]) return ResultadoEdicion.SIN_CAMBIOS
            ediciones += nueva
            filas[i] = nueva
            return ResultadoEdicion.ACTUALIZADO
        }
    }

    private fun fila(id: String, fecha: String, debe: Long, haber: Long, alta: Long) =
        TrabajoRealizado(id, LocalDate.parse(fecha), "trabajo $id", debe, haber, alta)

    private fun TestScope.estado(datos: DatosFalsos): Pair<EstadoTrabajos, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoTrabajos(this, datos, hoy = { hoy }, avisos)
        estado.recargar()
        runCurrent()
        return estado to avisos
    }

    // ---------- Avisos en cola ----------

    @Test
    fun avisos_en_orden_uno_despues_del_otro() = runTest {
        val avisos = AvisosBreves(this)
        avisos.mostrarEnOrden(listOf("uno", "dos"), esError = true)
        assertEquals(AvisoBreve("uno", esError = true), avisos.actual)
        advanceTimeBy(DURACION_AVISO_MS); runCurrent()
        assertEquals(AvisoBreve("dos", esError = true), avisos.actual)
        advanceTimeBy(DURACION_AVISO_MS); runCurrent()
        assertNull(avisos.actual)
    }

    @Test
    fun un_aviso_nuevo_corta_la_cola() = runTest {
        val avisos = AvisosBreves(this)
        avisos.mostrarEnOrden(listOf("uno", "dos"))
        avisos.mostrar("otro")
        advanceTimeBy(DURACION_AVISO_MS - 1); runCurrent()
        assertEquals("otro", avisos.actual?.texto)
        advanceTimeBy(DURACION_AVISO_MS); runCurrent()
        assertNull(avisos.actual, "«dos» ya no sale")
    }

    // ---------- Al abrir (RF-60, RF-65, RF-66) ----------

    @Test
    fun al_abrir_fecha_de_hoy_campos_vacios_y_el_saldo_actual() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1), fila("b", "2026-11-05", 0, 300, 2))))
        assertEquals(hoy, estado.fecha)
        assertEquals("", estado.texto)
        assertEquals("", estado.debe)
        assertEquals("", estado.haber)
        assertEquals(listOf(1000L, 700L), estado.filas.map { it.saldo })
        assertEquals(700L, estado.saldoMostrado)
    }

    @Test
    fun sin_filas_el_saldo_es_cero() = runTest {
        val (estado, _) = estado(DatosFalsos())
        assertEquals(0L, estado.saldoMostrado)
    }

    // ---------- Montos y «Saldo» mientras se escribe (RF-61, RF-67) ----------

    @Test
    fun los_montos_solo_aceptan_enteros_de_hasta_8_digitos() = runTest {
        val (estado, _) = estado(DatosFalsos())
        estado.escribirDebe("1500")
        estado.escribirDebe("1500.5")
        estado.escribirDebe("-3")
        estado.escribirDebe("123456789")
        estado.escribirDebe("abc")
        assertEquals("1500", estado.debe)
        estado.escribirHaber("200")
        estado.escribirHaber("2,5")
        assertEquals("200", estado.haber)
    }

    @Test
    fun mientras_se_escribe_saldo_es_debe_menos_haber() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(fila("a", "2026-11-01", 5000, 0, 1))))
        estado.escribirDebe("800")
        assertEquals(800L, estado.saldoMostrado, "no el saldo resultante (5800), como la web")
        estado.escribirHaber("300")
        assertEquals(500L, estado.saldoMostrado)
        estado.escribirDebe("")
        assertEquals(-300L, estado.saldoMostrado)
        estado.escribirHaber("")
        assertEquals(0L, estado.saldoMostrado, "todo borrado muestra 0")
    }

    @Test
    fun un_monto_rechazado_no_cambia_el_saldo_mostrado() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(fila("a", "2026-11-01", 5000, 0, 1))))
        estado.escribirDebe("abc")
        assertEquals(5000L, estado.saldoMostrado)
    }

    // ---------- Alta (RF-62, RF-62b, RF-62c, RF-63) ----------

    @Test
    fun sin_texto_ni_fecha_avisa_primero_el_texto_y_despues_la_fecha() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.cambiarFecha(null)
        estado.agregar(); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_TRABAJO_REALIZADO, esError = true), avisos.actual)
        advanceTimeBy(DURACION_AVISO_MS); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_FECHA, esError = true), avisos.actual)
        assertTrue(datos.filas.isEmpty())
    }

    @Test
    fun sin_fecha_avisa_y_no_agrega() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.escribir("Extracción")
        estado.cambiarFecha(null)
        estado.agregar(); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_FECHA, esError = true), avisos.actual)
        assertTrue(datos.filas.isEmpty())
    }

    @Test
    fun agregar_guarda_recalcula_vacia_texto_y_montos_y_deja_la_fecha() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1), fila("c", "2026-11-10", 0, 300, 2)))
        val (estado, avisos) = estado(datos)
        estado.escribir("Corona")
        estado.cambiarFecha(dia("2026-11-05")) // anterior a «c»: va en el medio y recalcula
        estado.escribirDebe("500")
        estado.agregar(); runCurrent()
        val nueva = datos.filas.last()
        assertEquals(TrabajoRealizado(nueva.id, dia("2026-11-05"), "Corona", 500, 0, nueva.alta), nueva)
        assertEquals(listOf("a", nueva.id, "c"), estado.filas.map { it.trabajo.id })
        assertEquals(listOf(1000L, 1500L, 1200L), estado.filas.map { it.saldo })
        assertEquals("", estado.texto)
        assertEquals("", estado.debe)
        assertEquals("", estado.haber)
        assertEquals(dia("2026-11-05"), estado.fecha, "la fecha queda como estaba")
        assertEquals(1200L, estado.saldoMostrado, "saldo actual al agregar")
        assertEquals(AvisoBreve(T.TRABAJO_AGREGADO, esError = false), avisos.actual)
    }

    @Test
    fun con_debe_y_haber_vacios_se_agrega_en_cero() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 800, 0, 1)))
        val (estado, _) = estado(datos)
        estado.escribir("Control")
        estado.agregar(); runCurrent()
        assertEquals(0L, datos.filas.last().debe)
        assertEquals(0L, datos.filas.last().haber)
        assertEquals(listOf(800L, 800L), estado.filas.map { it.saldo })
    }

    @Test
    fun si_falla_el_alta_tabla_saldo_y_campos_quedan_como_estaban() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.escribir("Corona")
        estado.escribirDebe("500")
        estado.agregar(); runCurrent()
        assertEquals(listOf("a"), estado.filas.map { it.trabajo.id })
        assertEquals(500L, estado.saldoMostrado, "sigue mostrando lo que se estaba escribiendo")
        assertEquals("Corona", estado.texto)
        assertEquals("500", estado.debe)
        assertEquals(AvisoBreve(T.ERROR_AGREGAR_TRABAJO, esError = true), avisos.actual)
    }

    // ---------- Baja (RF-68, RF-69b) ----------

    @Test
    fun la_baja_pide_confirmacion_y_cancelar_no_cambia_nada() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, avisos) = estado(datos)
        estado.pedirBaja(estado.filas.single().trabajo)
        assertEquals("a", estado.bajaPorConfirmar?.id)
        estado.cancelarBaja(); runCurrent()
        assertNull(estado.bajaPorConfirmar)
        assertEquals(1, datos.filas.size)
        assertNull(avisos.actual)
    }

    @Test
    fun confirmar_la_baja_recalcula_los_saldos_siguientes() = runTest {
        val datos = DatosFalsos(
            listOf(fila("a", "2026-11-01", 1000, 0, 1), fila("b", "2026-11-02", 500, 0, 2), fila("c", "2026-11-03", 0, 200, 3)),
        )
        val (estado, avisos) = estado(datos)
        estado.escribirDebe("99") // el saldo mostrado pasa a 99
        estado.pedirBaja(estado.filas.first { it.trabajo.id == "b" }.trabajo)
        estado.confirmarBaja(); runCurrent()
        assertEquals(listOf(1000L, 800L), estado.filas.map { it.saldo })
        assertEquals(800L, estado.saldoMostrado, "saldo actual al eliminar")
        assertEquals(AvisoBreve(T.TRABAJO_ELIMINADO, esError = false), avisos.actual)
    }

    @Test
    fun si_falla_la_baja_la_fila_y_el_saldo_quedan() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.pedirBaja(estado.filas.single().trabajo)
        estado.confirmarBaja(); runCurrent()
        assertEquals(listOf("a"), estado.filas.map { it.trabajo.id })
        assertEquals(1000L, estado.saldoMostrado)
        assertEquals(AvisoBreve(T.ERROR_ELIMINAR, esError = true), avisos.actual)
    }

    // ---------- Releer al desplegar la tarjeta (corrección C2, 2026-11-20) ----------

    @Test
    fun recargar_trae_lo_de_la_otra_pestania_con_saldos_y_saldo_actual() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, _) = estado(datos)
        estado.escribir("a medio escribir")
        datos.filas += fila("b", "2026-11-02", 0, 400, 2) // la agregó otra pestaña
        estado.recargar(); runCurrent()
        assertEquals(listOf(1000L, 600L), estado.filas.map { it.saldo })
        assertEquals(600L, estado.saldoMostrado, "sin montos escritos, muestra el saldo actual")
        assertEquals("a medio escribir", estado.texto)
        assertEquals(hoy, estado.fecha)
    }

    @Test
    fun recargar_con_montos_escritos_no_los_toca_ni_cambia_el_saldo_mostrado() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, _) = estado(datos)
        estado.escribirDebe("300")
        datos.filas += fila("b", "2026-11-02", 0, 400, 2)
        estado.recargar(); runCurrent()
        assertEquals(listOf(1000L, 600L), estado.filas.map { it.saldo }, "la tabla sí se actualiza")
        assertEquals("300", estado.debe)
        assertEquals(300L, estado.saldoMostrado, "sigue mostrando debe − haber de lo que se escribe")
    }

    @Test
    fun recargar_con_un_alta_en_curso_no_pisa_la_tabla() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1))).apply { espera = CompletableDeferred() }
        val (estado, _) = estado(datos)
        estado.escribir("Corona")
        estado.agregar(); runCurrent()
        datos.filas.clear()
        estado.recargar(); runCurrent()
        assertEquals(listOf("a"), estado.filas.map { it.trabajo.id })
        datos.espera!!.complete(Unit); runCurrent()
        assertEquals(2, estado.filas.size)
    }

    // ---------- Edición de filas (T19; cambio del 2026-11-20: RF-66, RF-69c a RF-69f, RF-76 a RF-78) ----------

    @Test
    fun el_lapiz_abre_el_dialogo_con_los_valores_actuales_y_cancelar_no_cambia_nada() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 200, 1)))
        val (estado, avisos) = estado(datos)
        val t = estado.filas.single().trabajo
        estado.abrirEdicion(t)
        assertEquals(EdicionTrabajo(t, dia("2026-11-01"), "trabajo a", "1000", "200"), estado.edicion)
        estado.escribirEdicion("otro")
        estado.escribirDebeEdicion("5")
        estado.cancelarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertEquals(t, estado.filas.single().trabajo)
        assertTrue(datos.ediciones.isEmpty())
        assertNull(avisos.actual)
    }

    @Test
    fun los_montos_del_dialogo_siguen_las_reglas_del_alta() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1))))
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirDebeEdicion("1500")
        estado.escribirDebeEdicion("12.5")
        estado.escribirDebeEdicion("-3")
        estado.escribirDebeEdicion("123456789")
        estado.escribirHaberEdicion("abc")
        assertEquals("1500", estado.edicion?.debe)
        assertEquals("0", estado.edicion?.haber)
    }

    @Test
    fun guardar_sin_texto_ni_fecha_avisa_en_el_orden_de_RF_62c_y_deja_el_dialogo_abierto() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirEdicion(" ")
        estado.cambiarFechaEdicion(null)
        estado.guardarEdicion(); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_TRABAJO_REALIZADO, esError = true), avisos.actual)
        advanceTimeBy(DURACION_AVISO_MS); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_FECHA, esError = true), avisos.actual)
        assertEquals(" ", estado.edicion?.texto)
        assertTrue(datos.ediciones.isEmpty())
    }

    @Test
    fun guardar_cambios_reubica_recalcula_y_muestra_el_saldo_actual() = runTest {
        val datos = DatosFalsos(
            listOf(fila("a", "2026-11-01", 1000, 0, 1), fila("b", "2026-11-05", 500, 0, 2), fila("c", "2026-11-09", 0, 300, 3)),
        )
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.filas.first { it.trabajo.id == "b" }.trabajo)
        estado.cambiarFechaEdicion(dia("2026-11-20"))
        estado.escribirEdicion("Corona")
        estado.escribirDebeEdicion("600")
        estado.guardarEdicion(); runCurrent()
        assertEquals(listOf(TrabajoRealizado("b", dia("2026-11-20"), "Corona", 600, 0, 2)), datos.ediciones)
        assertNull(estado.edicion)
        assertEquals(listOf("a", "c", "b"), estado.filas.map { it.trabajo.id }, "reubicada por la fecha nueva")
        assertEquals(listOf(1000L, 700L, 1300L), estado.filas.map { it.saldo })
        assertEquals(1300L, estado.saldoMostrado, "«Saldo» pasa al saldo actual")
        assertEquals(AvisoBreve(T.TRABAJO_ACTUALIZADO, esError = false), avisos.actual)
    }

    @Test
    fun guardar_con_montos_escritos_en_el_alta_no_cambia_el_saldo_mostrado() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, _) = estado(datos)
        estado.escribirDebe("40")
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirDebeEdicion("2000")
        estado.guardarEdicion(); runCurrent()
        assertEquals(listOf(2000L), estado.filas.map { it.saldo })
        assertEquals(40L, estado.saldoMostrado, "sigue mostrando debe − haber de lo que se escribe en el alta")
    }

    @Test
    fun guardar_sin_cambios_cierra_sin_avisar_y_compara_los_montos_como_numeros() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 7, 0, 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirDebeEdicion("007")
        estado.escribirHaberEdicion("")
        estado.guardarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertNull(avisos.actual)
        assertTrue(datos.ediciones.isEmpty())
    }

    @Test
    fun si_la_fila_ya_no_existe_cierra_la_quita_recalcula_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1), fila("b", "2026-11-02", 500, 0, 2)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.filas.first { it.trabajo.id == "a" }.trabajo)
        estado.escribirEdicion("otro")
        datos.filas.removeAll { it.id == "a" }
        estado.guardarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertEquals(listOf(500L), estado.filas.map { it.saldo })
        assertEquals(500L, estado.saldoMostrado)
        assertEquals(AvisoBreve(T.TRABAJO_YA_NO_EXISTE, esError = true), avisos.actual)
    }

    @Test
    fun si_falla_el_guardado_tabla_y_saldos_quedan_y_el_dialogo_sigue_abierto() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirDebeEdicion("2000")
        datos.fallar = true
        estado.guardarEdicion(); runCurrent()
        assertEquals(listOf(1000L), estado.filas.map { it.saldo })
        assertEquals(1000L, estado.saldoMostrado)
        assertEquals("2000", estado.edicion?.debe)
        assertEquals(AvisoBreve(T.ERROR_ACTUALIZAR_TRABAJO, esError = true), avisos.actual)
    }

    @Test
    fun releer_con_el_dialogo_abierto_no_pisa_lo_escrito_ni_la_tabla() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1000, 0, 1)))
        val (estado, _) = estado(datos)
        estado.abrirEdicion(estado.filas.single().trabajo)
        estado.escribirDebeEdicion("1234")
        datos.filas += fila("b", "2026-11-02", 0, 400, 2)
        estado.recargar(); runCurrent()
        assertEquals("1234", estado.edicion?.debe)
        assertEquals(listOf("a"), estado.filas.map { it.trabajo.id })
        estado.cancelarEdicion()
        estado.recargar(); runCurrent()
        assertEquals(listOf("a", "b"), estado.filas.map { it.trabajo.id })
    }

    // ---------- Spec 104 (T20): con la web, montos de hasta 2 decimales en centavos y el monto sin tocar exacto ----------

    private fun TestScope.estadoConLaWeb(datos: DatosFalsos): Pair<EstadoTrabajos, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoTrabajos(this, datos, hoy = { hoy }, avisos, conDecimales = true)
        estado.recargar()
        runCurrent()
        return estado to avisos
    }

    @Test
    fun con_la_web_el_alta_acepta_2_decimales_y_los_manda_en_centavos() = runTest {
        val datos = DatosFalsos()
        val (estado) = estadoConLaWeb(datos)
        estado.escribir("Consulta")
        estado.escribirDebe("1500,5")
        estado.escribirHaber("0,25")
        assertEquals(150025L, estado.saldoMostrado, "debe − haber mientras se escribe, en centavos")
        estado.escribirDebe("1500,555")
        assertEquals("1500,5", estado.debe, "tres decimales no se aceptan")
        estado.agregar()
        runCurrent()
        assertEquals(150050L, datos.filas.single().debe)
        assertEquals(25L, datos.filas.single().haber)
    }

    @Test
    fun con_la_web_la_edicion_muestra_2_decimales_y_un_monto_sin_tocar_vuelve_exacto() = runTest {
        val datos = DatosFalsos(listOf(fila("odw-t26", "2025-10-14", debe = 150050, haber = -25050, alta = 26)))
        val (estado) = estadoConLaWeb(datos)
        estado.abrirEdicion(datos.filas.single())
        assertEquals("1500,50", estado.edicion!!.debe)
        assertEquals("-250,50", estado.edicion!!.haber)
        estado.escribirEdicion("Texto nuevo")
        estado.escribirDebeEdicion("1600")
        estado.guardarEdicion()
        runCurrent()
        val editada = datos.ediciones.single()
        assertEquals(160000L, editada.debe)
        assertEquals(-25050L, editada.haber, "el haber negativo de la web, sin tocar, vuelve exacto")
    }

    @Test
    fun sin_la_web_los_montos_siguen_enteros_como_la_101() = runTest {
        val datos = DatosFalsos()
        val (estado) = estado(datos)
        estado.escribir("x")
        estado.escribirDebe("1500,5")
        assertEquals("", estado.debe)
        estado.escribirDebe("1500")
        estado.agregar()
        runCurrent()
        assertEquals(1500L, datos.filas.single().debe)
    }

    // ---------- Spec 103 (T13, RF-35, RF-36): «De tus trabajos» junto al saldo total ----------

    @Test
    fun de_tus_trabajos_con_su_marca_y_oculto_sin_dato() {
        assertNull(lineaDeTusTrabajos(null), "sin filas del médico o web vieja: no se muestra")
        assertEquals(LineaDeTusTrabajos("De tus trabajos: 700,00", null), lineaDeTusTrabajos(com.salud360.core.data.odontologia.DeTusTrabajos(70000, false)))
        assertEquals(
            LineaDeTusTrabajos("De tus trabajos: -0,50", "Hay cambios sin enviar"),
            lineaDeTusTrabajos(com.salud360.core.data.odontologia.DeTusTrabajos(-50, true)),
        )
    }
}
