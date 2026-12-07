package com.salud360.especialidades.odontologia

import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.odontologia.Deudor
import com.salud360.core.data.odontologia.ListadoDeDeudores
import com.salud360.core.data.odontologia.TextosDeudores
import com.salud360.core.data.repos.DestinoDeudor
import com.salud360.core.data.repos.EstadoDeudores
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 103 (T11, T12): la pantalla de Deudores. Total y cantidad, rótulo, filas, búsqueda con «N de M», vacío, sin coincidencias,
 * tope, guardado con su fecha y el motivo (un error nunca es «No hay pacientes con saldo pendiente.»), «Actualizar», tocar un
 * deudor y volver. Datos inventados.
 */
class DeudoresPantallaTest {
    private val actualizado = 1_796_159_100_000L
    private val a = Deudor(5, "PRUEBA C", "DOS", "99000602", "", 130050, LocalDate(2026, 10, 5))
    private val b = Deudor(4, "PÉREZ", "UNO", "99000601", "2910000000", 70000, null)
    private fun listado(vararg d: Deudor, cantidad: Int = d.size, total: Long = d.sumOf { it.saldo }, incompleta: Boolean = false) =
        ListadoDeDeudores(d.toList(), cantidad, total, incompleta, actualizado)

    private class DatosFalsos(inicial: EstadoDeudores) : DatosDeudores {
        val _estado = MutableStateFlow(inicial)
        val _marcas = MutableStateFlow(emptySet<Long>())
        val llamadas = mutableListOf<String>()
        var destino: DestinoDeudor = DestinoDeudor.Hc("p-1")
        var fallarAlAbrir = false
        override val estado: StateFlow<EstadoDeudores> = _estado
        override val marcas = _marcas
        override suspend fun traer(forzado: Boolean) { llamadas += "traer:$forzado" }
        override suspend fun alVolver() { llamadas += "alVolver" }
        override suspend fun abrir(deudor: Deudor): DestinoDeudor {
            llamadas += "abrir:${deudor.fichaId}"
            if (fallarAlAbrir) error("simulado")
            return destino
        }
    }

    @Test
    fun total_cantidad_rotulo_y_filas() {
        val v = vistaDeDeudores(EstadoDeudores("m", listado(a, b)), "", setOf(4L))
        assertEquals("Total adeudado: 2000,50", v.total)
        assertEquals("2 deudores", v.cantidad)
        assertEquals(TextosDeudores.DE_TUS_TRABAJOS_REALIZADOS, v.rotulo)
        assertEquals(listOf("PRUEBA C, DOS", "PÉREZ, UNO"), v.filas.map { it.nombre })
        assertEquals("1300,50", v.filas[0].saldo)
        assertEquals("05/10/2026", v.filas[0].fecha)
        assertEquals("", v.filas[1].fecha, "un dato vacío se muestra vacío")
        assertEquals("", v.filas[0].telefono)
        assertEquals(listOf(false, true), v.filas.map { it.conCambiosSinEnviar })
        assertNull(v.nDeM)
        assertNull(v.vacio)
        assertNull(v.motivo)
        assertNull(v.actualizado, "con un pedido bueno no hace falta la fecha")
        assertFalse(v.tope)
        assertEquals("1 deudor", vistaDeDeudores(EstadoDeudores("m", listado(a)), "", emptySet()).cantidad)
    }

    @Test
    fun la_busqueda_filtra_y_el_total_sigue_siendo_el_de_todos() {
        var v = vistaDeDeudores(EstadoDeudores("m", listado(a, b)), "perez", emptySet())
        assertEquals(listOf(4L), v.filas.map { it.deudor.fichaId })
        assertEquals("Total adeudado: 2000,50", v.total)
        assertEquals("1 de 2 deudores", v.nDeM)
        v = vistaDeDeudores(EstadoDeudores("m", listado(a, b)), "zzz", emptySet())
        assertEquals(TextosDeudores.SIN_COINCIDENCIAS, v.vacio)
        assertEquals("0 de 2 deudores", v.nDeM)
    }

    @Test
    fun sin_deudores_el_texto_de_la_web_y_con_tope_el_aviso() {
        assertEquals(TextosDeudores.SIN_DEUDORES, vistaDeDeudores(EstadoDeudores("m", listado()), "", emptySet()).vacio)
        val v = vistaDeDeudores(EstadoDeudores("m", listado(a, cantidad = 1002, total = 502513_02, incompleta = true)), "", emptySet())
        assertTrue(v.tope)
        assertEquals("1002 deudores", v.cantidad)
        assertEquals("Total adeudado: 502513,02", v.total)
    }

    @Test
    fun un_error_muestra_el_motivo_y_lo_guardado_con_su_fecha_y_nunca_el_vacio() {
        val motivo = MotivoHc(MotivoHc.Tipo.SIN_CONEXION, "Historia clínica de Odontología: sin conexión")
        var v = vistaDeDeudores(EstadoDeudores("m", listado(a), motivo), "", emptySet())
        assertEquals(motivo.texto, v.motivo)
        assertEquals("Actualizado el 01/12/2026 18:05", v.actualizado)
        assertEquals(1, v.filas.size)
        v = vistaDeDeudores(EstadoDeudores("m", null, motivo), "", emptySet())
        assertNull(v.vacio, "nunca se trajo: solo el motivo")
        assertNull(v.total)
        v = vistaDeDeudores(EstadoDeudores("m", listado(), motivo), "", emptySet())
        assertNull(v.vacio, "un error nunca se muestra como «No hay pacientes con saldo pendiente.»")
        assertTrue(vistaDeDeudores(EstadoDeudores("m", null, cargando = true), "", emptySet()).cargando)
    }

    @Test
    fun al_entrar_vuelve_y_actualizar_fuerza() = runTest {
        val datos = DatosFalsos(EstadoDeudores("m", listado(a, b)))
        val p = PantallaDeudores(backgroundScope, datos)
        p.iniciar(); runCurrent()
        assertEquals(listOf("alVolver"), datos.llamadas, "al abrir y al volver de un paciente (RF-33, RF-43)")
        p.actualizar(); runCurrent()
        assertEquals("traer:true", datos.llamadas.last())
        datos._marcas.value = setOf(5L); runCurrent()
        assertTrue(p.vista.filas.first { it.deudor.fichaId == 5L }.conCambiosSinEnviar)
        p.buscar("dos")
        assertEquals("1 de 2 deudores", p.vista.nDeM)
    }

    @Test
    fun tocar_un_deudor_lleva_a_su_destino_una_vez_y_un_fallo_se_avisa() = runTest {
        val datos = DatosFalsos(EstadoDeudores("m", listado(a)))
        datos.destino = DestinoDeudor.Consulta("p-1", "odw-c43")
        val p = PantallaDeudores(backgroundScope, datos)
        val destinos = mutableListOf<DestinoDeudor>()
        p.abrir(a) { destinos += it }
        p.abrir(a) { destinos += it }
        runCurrent()
        assertEquals(listOf<DestinoDeudor>(DestinoDeudor.Consulta("p-1", "odw-c43")), destinos)
        assertEquals(1, datos.llamadas.count { it.startsWith("abrir") }, "un toque doble no abre dos veces")
        assertFalse(p.abriendo)
        datos.fallarAlAbrir = true
        p.abrir(a) { destinos += it }; runCurrent()
        assertEquals(1, destinos.size)
        assertEquals(TEXTO_NO_SE_PUDO_ABRIR, p.aviso)
    }
}
