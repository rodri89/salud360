package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TrabajoPlan
import kotlinx.coroutines.CompletableDeferred
import com.salud360.core.data.odontologia.ResultadoEdicion
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 101 RF-51 a RF-58 (T12): «Plan de Tratamiento» en pantalla. El alta (validación, fecha de hoy, campo vacío y aviso), la
 * tabla siempre en orden (también con la fila nueva), el cambio de fecha (reubica; vacía conserva la anterior), la casilla, la
 * baja con confirmación y, si algo falla, la tabla como estaba con el aviso de la web.
 */
class PlanTratamientoTest {
    private val hoy = LocalDate.parse("2026-11-19")

    /** Datos del plan en memoria; [fallar] hace fallar la próxima escritura. */
    private class DatosFalsos(inicial: List<TrabajoPlan> = emptyList()) : DatosPlan {
        val filas = inicial.toMutableList()
        var fallar = false
        var alta = 100L
        var espera: CompletableDeferred<Unit>? = null
        override suspend fun leer() = filas.toList()
        override suspend fun agregar(fecha: LocalDate, texto: String): TrabajoPlan {
            espera?.await()
            if (fallar) error("sin espacio (simulado)")
            return TrabajoPlan("n${alta}", fecha, texto, completado = false, alta = alta++).also { filas += it }
        }
        override suspend fun cambiarFecha(id: String, fecha: LocalDate): Boolean {
            if (fallar) error("sin espacio (simulado)")
            val i = filas.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return false
            filas[i] = filas[i].copy(fecha = fecha)
            return true
        }
        override suspend fun marcarCompletado(id: String, completado: Boolean): Boolean {
            if (fallar) error("sin espacio (simulado)")
            val i = filas.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return false
            filas[i] = filas[i].copy(completado = completado)
            return true
        }
        override suspend fun eliminar(id: String): Boolean {
            if (fallar) error("sin espacio (simulado)")
            return filas.removeAll { it.id == id }
        }
        val ediciones = mutableListOf<Pair<String, String>>()
        var esperaEdicion: CompletableDeferred<Unit>? = null
        /** Como el repositorio: relee la fila, «ya no existe» si no está, «sin cambios» si es el mismo texto. */
        override suspend fun editarTexto(id: String, texto: String): ResultadoEdicion {
            esperaEdicion?.await()
            if (fallar) error("sin espacio (simulado)")
            val i = filas.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return ResultadoEdicion.YA_NO_EXISTE
            if (filas[i].texto == texto) return ResultadoEdicion.SIN_CAMBIOS
            ediciones += id to texto
            filas[i] = filas[i].copy(texto = texto)
            return ResultadoEdicion.ACTUALIZADO
        }
    }

    private fun fila(id: String, fecha: String, alta: Long, completado: Boolean = false) =
        TrabajoPlan(id, LocalDate.parse(fecha), "trabajo $id", completado, alta)

    private fun TestScope.estado(datos: DatosFalsos): Pair<EstadoPlan, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoPlan(this, datos, hoy = { hoy }, avisos)
        estado.recargar()
        runCurrent()
        return estado to avisos
    }

    // ---------- Carga y orden (RF-53) ----------

    @Test
    fun carga_en_el_orden_de_la_web() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(fila("a", "2026-11-01", 1), fila("b", "2026-11-09", 2), fila("c", "2026-11-09", 3))))
        assertEquals(listOf("b", "c", "a"), estado.trabajos.map { it.id })
    }

    // ---------- Alta (RF-51, RF-52) ----------

    @Test
    fun agregar_vacio_o_con_espacios_avisa_y_no_agrega() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.escribir("   ")
        estado.agregar(); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_TRABAJO_A_REALIZAR, esError = true), avisos.actual)
        assertTrue(datos.filas.isEmpty())
        assertEquals("   ", estado.texto, "no se borra lo escrito")
    }

    @Test
    fun agregar_crea_la_fila_con_hoy_sin_completar_vacia_el_campo_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(fila("vieja", "2026-11-01", 1), fila("futura", "2026-12-01", 2)))
        val (estado, avisos) = estado(datos)
        estado.escribir("Limpieza")
        estado.agregar(); runCurrent()
        val nueva = datos.filas.last()
        assertEquals(TrabajoPlan(nueva.id, hoy, "Limpieza", completado = false, alta = nueva.alta), nueva)
        assertEquals(listOf("futura", nueva.id, "vieja"), estado.trabajos.map { it.id }, "en su lugar, no al final (DW-8)")
        assertEquals("", estado.texto)
        assertEquals(AvisoBreve(T.TRABAJO_AGREGADO, esError = false), avisos.actual)
    }

    @Test
    fun si_falla_el_alta_la_tabla_y_el_campo_quedan_como_estaban() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-01", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.escribir("Conducto")
        estado.agregar(); runCurrent()
        assertEquals(listOf("a"), estado.trabajos.map { it.id })
        assertEquals("Conducto", estado.texto)
        assertEquals(AvisoBreve(T.ERROR_AGREGAR_TRABAJO, esError = true), avisos.actual)
    }

    // ---------- Fecha (RF-54, RF-54b) ----------

    @Test
    fun cambiar_la_fecha_guarda_reubica_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1), fila("b", "2026-11-05", 2)))
        val (estado, avisos) = estado(datos)
        estado.cambiarFecha("b", LocalDate.parse("2026-11-20")); runCurrent()
        assertEquals(listOf("b", "a"), estado.trabajos.map { it.id })
        assertEquals(LocalDate.parse("2026-11-20"), datos.filas.first { it.id == "b" }.fecha)
        assertEquals(AvisoBreve(T.FECHA_ACTUALIZADA, esError = false), avisos.actual)
    }

    @Test
    fun dejar_la_fecha_vacia_conserva_la_anterior_y_no_guarda() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true // si intentara guardar, fallaría
        estado.cambiarFecha("a", null); runCurrent()
        assertEquals(LocalDate.parse("2026-11-10"), estado.trabajos.single().fecha)
        assertNull(avisos.actual)
        estado.cambiarFecha("a", LocalDate.parse("2026-11-10")); runCurrent()
        assertNull(avisos.actual, "la misma fecha tampoco guarda")
    }

    @Test
    fun si_falla_el_cambio_de_fecha_queda_la_anterior() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.cambiarFecha("a", LocalDate.parse("2026-11-11")); runCurrent()
        assertEquals(LocalDate.parse("2026-11-10"), estado.trabajos.single().fecha)
        assertEquals(AvisoBreve(T.ERROR_ACTUALIZAR_FECHA, esError = true), avisos.actual)
    }

    // ---------- Completado (RF-55) ----------

    @Test
    fun marcar_y_desmarcar_completado_avisa_cada_estado() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.marcarCompletado("a", true); runCurrent()
        assertTrue(estado.trabajos.single().completado)
        assertEquals(AvisoBreve(T.MARCADO_COMPLETADO, esError = false), avisos.actual)
        estado.marcarCompletado("a", false); runCurrent()
        assertEquals(false, estado.trabajos.single().completado)
        assertEquals(AvisoBreve(T.MARCADO_PENDIENTE, esError = false), avisos.actual)
    }

    @Test
    fun si_falla_la_casilla_queda_como_estaba() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.marcarCompletado("a", true); runCurrent()
        assertEquals(false, estado.trabajos.single().completado)
        assertEquals(AvisoBreve(T.ERROR_ACTUALIZAR_ESTADO, esError = true), avisos.actual)
    }

    // ---------- Baja (RF-57, DW-3) ----------

    @Test
    fun la_baja_pide_confirmacion_y_cancelar_no_cambia_nada() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.pedirBaja(estado.trabajos.single())
        assertEquals("a", estado.bajaPorConfirmar?.id)
        estado.cancelarBaja(); runCurrent()
        assertNull(estado.bajaPorConfirmar)
        assertEquals(1, datos.filas.size)
        assertEquals(1, estado.trabajos.size)
        assertNull(avisos.actual)
    }

    @Test
    fun confirmar_la_baja_la_quita_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1), fila("b", "2026-11-01", 2)))
        val (estado, avisos) = estado(datos)
        estado.pedirBaja(estado.trabajos.first { it.id == "a" })
        estado.confirmarBaja(); runCurrent()
        assertNull(estado.bajaPorConfirmar)
        assertEquals(listOf("b"), estado.trabajos.map { it.id })
        assertEquals(AvisoBreve(T.TRABAJO_ELIMINADO, esError = false), avisos.actual)
    }

    @Test
    fun si_falla_la_baja_la_fila_queda() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.pedirBaja(estado.trabajos.single())
        estado.confirmarBaja(); runCurrent()
        assertEquals(listOf("a"), estado.trabajos.map { it.id })
        assertEquals(AvisoBreve(T.ERROR_ELIMINAR, esError = true), avisos.actual)
    }

    @Test
    fun una_fila_que_ya_no_existe_cuenta_como_falla() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        datos.filas.clear() // la borró otra pestaña
        estado.marcarCompletado("a", true); runCurrent()
        assertEquals(AvisoBreve(T.ERROR_ACTUALIZAR_ESTADO, esError = true), avisos.actual)
    }

    // ---------- Releer al desplegar la tarjeta (corrección C2, 2026-11-20) ----------

    @Test
    fun recargar_trae_lo_de_la_otra_pestania_y_no_toca_lo_escrito() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, _) = estado(datos)
        estado.escribir("a medio escribir")
        datos.filas += fila("otra", "2026-11-12", 2) // la agregó otra pestaña
        datos.filas[0] = datos.filas[0].copy(completado = true)
        estado.recargar(); runCurrent()
        assertEquals(listOf("otra", "a"), estado.trabajos.map { it.id })
        assertTrue(estado.trabajos.first { it.id == "a" }.completado)
        assertEquals("a medio escribir", estado.texto)
    }

    @Test
    fun recargar_con_un_alta_en_curso_no_pisa_la_tabla() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1))).apply { espera = CompletableDeferred() }
        val (estado, _) = estado(datos)
        estado.escribir("Limpieza")
        estado.agregar(); runCurrent() // en curso
        datos.filas.clear() // si la recarga se aplicara, se vería la tabla vacía
        estado.recargar(); runCurrent()
        assertEquals(listOf("a"), estado.trabajos.map { it.id })
        datos.espera!!.complete(Unit); runCurrent()
        assertEquals(2, estado.trabajos.size, "al terminar el alta, la fila nueva queda")
    }

    @Test
    fun recargar_con_una_baja_por_confirmar_no_pisa_la_tabla() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, _) = estado(datos)
        estado.pedirBaja(estado.trabajos.single())
        datos.filas.clear()
        estado.recargar(); runCurrent()
        assertEquals(listOf("a"), estado.trabajos.map { it.id })
        assertEquals("a", estado.bajaPorConfirmar?.id)
    }

    // ---------- Edición de filas (T19; cambio del 2026-11-20: RF-56 a RF-56d, RF-76 a RF-78) ----------

    @Test
    fun el_lapiz_abre_el_dialogo_con_el_texto_actual_y_cancelar_no_cambia_nada() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        assertEquals(EdicionPlan(estado.trabajos.single(), "trabajo a"), estado.edicion)
        estado.escribirEdicion("otro")
        estado.cancelarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertEquals("trabajo a", estado.trabajos.single().texto)
        assertTrue(datos.ediciones.isEmpty())
        assertNull(avisos.actual)
    }

    @Test
    fun guardar_vacio_o_con_espacios_avisa_y_deja_el_dialogo_abierto() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        estado.escribirEdicion("   ")
        estado.guardarEdicion(); runCurrent()
        assertEquals(AvisoBreve(T.INGRESE_TRABAJO_A_REALIZAR, esError = true), avisos.actual)
        assertEquals("   ", estado.edicion?.texto, "el diálogo sigue abierto con lo escrito")
        assertTrue(datos.ediciones.isEmpty())
    }

    @Test
    fun guardar_un_texto_nuevo_lo_guarda_cierra_y_avisa_sin_mover_la_fila() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1), fila("b", "2026-11-10", 2, completado = true), fila("c", "2026-11-01", 3)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.first { it.id == "b" })
        estado.escribirEdicion("Conducto y corona")
        estado.guardarEdicion(); runCurrent()
        assertEquals(listOf("b" to "Conducto y corona"), datos.ediciones)
        assertNull(estado.edicion)
        assertEquals(listOf("a", "b", "c"), estado.trabajos.map { it.id }, "mismo lugar")
        val b = estado.trabajos.first { it.id == "b" }
        assertEquals("Conducto y corona", b.texto)
        assertEquals(LocalDate.parse("2026-11-10"), b.fecha)
        assertTrue(b.completado)
        assertEquals(AvisoBreve(T.TRABAJO_ACTUALIZADO, esError = false), avisos.actual)
    }

    @Test
    fun guardar_sin_cambios_cierra_sin_avisar() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        estado.guardarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertNull(avisos.actual)
        assertTrue(datos.ediciones.isEmpty())
    }

    @Test
    fun si_la_fila_ya_no_existe_cierra_la_quita_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1), fila("b", "2026-11-01", 2)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.first { it.id == "a" })
        estado.escribirEdicion("otro")
        datos.filas.removeAll { it.id == "a" } // la borró otra pestaña
        estado.guardarEdicion(); runCurrent()
        assertNull(estado.edicion)
        assertEquals(listOf("b"), estado.trabajos.map { it.id })
        assertEquals(AvisoBreve(T.TRABAJO_YA_NO_EXISTE, esError = true), avisos.actual)
        assertTrue(datos.filas.none { it.id == "a" }, "no se recrea")
    }

    @Test
    fun si_falla_el_guardado_la_fila_queda_y_el_dialogo_sigue_abierto_con_lo_escrito() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, avisos) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        estado.escribirEdicion("otro")
        datos.fallar = true
        estado.guardarEdicion(); runCurrent()
        assertEquals("trabajo a", estado.trabajos.single().texto)
        assertEquals("otro", estado.edicion?.texto)
        assertEquals(AvisoBreve(T.ERROR_ACTUALIZAR_TRABAJO, esError = true), avisos.actual)
    }

    @Test
    fun mientras_se_guarda_no_se_guarda_de_nuevo() = runTest {
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1))).apply { esperaEdicion = CompletableDeferred() }
        val (estado, _) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        estado.escribirEdicion("otro")
        estado.guardarEdicion(); runCurrent()
        assertTrue(estado.guardandoEdicion)
        estado.guardarEdicion(); runCurrent()
        datos.esperaEdicion!!.complete(Unit); runCurrent()
        assertEquals(1, datos.ediciones.size)
        assertTrue(!estado.guardandoEdicion)
    }

    @Test
    fun releer_con_el_dialogo_abierto_no_pisa_lo_escrito_ni_la_tabla() = runTest {
        // RF-78 y C2: el diálogo abierto cuenta como acción en curso.
        val datos = DatosFalsos(listOf(fila("a", "2026-11-10", 1)))
        val (estado, _) = estado(datos)
        estado.abrirEdicion(estado.trabajos.single())
        estado.escribirEdicion("a medio escribir")
        datos.filas[0] = datos.filas[0].copy(texto = "de la otra pestaña")
        datos.filas += fila("nueva", "2026-11-12", 2)
        estado.recargar(); runCurrent()
        assertEquals("a medio escribir", estado.edicion?.texto)
        assertEquals(listOf("a"), estado.trabajos.map { it.id }, "con el diálogo abierto no se aplica la relectura")
        estado.cancelarEdicion()
        estado.recargar(); runCurrent()
        assertEquals(listOf("nueva", "a"), estado.trabajos.map { it.id }, "al cerrarlo, la relectura vuelve a aplicarse")
    }
}
