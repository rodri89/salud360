package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.CAMPO_ALTA_CUOTA
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_DESCRIPCION_CUOTA
import com.salud360.core.data.odontologia.CAMPO_EXTRA
import com.salud360.core.data.odontologia.CAMPO_PAGADO
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.CuotaEnPantalla
import com.salud360.core.data.odontologia.OrtodonciaDelPaciente
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.TextosEscrituraOrtodoncia
import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.odontologia.TextosOrtodoncia
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 108 (A6; RF-20 a RF-27, RF-29, RF-2): el plan de pagos en pantalla. Agregar una «Cuota adicional» de hoy, «Generar
 * cuotas» con su validación (todo o nada), editar una cuota en un diálogo (un valor viejo negativo sin tocar no se valida),
 * «Pagado» desde la fila, borrar con confirmación y «Esa cuota ya no existe en la web»; solo lectura en la vista sin consulta.
 * Lo que se ve sale de la base (la lectura de [OrtodonciaDelPaciente]); cada acción la guarda el repositorio y encola su envío.
 */
class PlanDePagosPantallaTest {
    private val hoy = LocalDate.parse("2026-12-14")

    private class DatosFalsos : DatosPlanDePagos {
        val altas = mutableListOf<CuotaEnPantalla>()
        val generadas = mutableListOf<List<Any>>()
        val ediciones = mutableListOf<Pair<String, CuotaEnPantalla>>()
        val pagos = mutableListOf<Pair<String, Boolean>>()
        val bajas = mutableListOf<String>()
        var resultadoEdicion = ResultadoEdicion.ACTUALIZADO
        var existe = true
        var fallo: Exception? = null
        var espera: CompletableDeferred<Unit>? = null

        override suspend fun agregar(cuota: CuotaEnPantalla): String {
            espera?.await()
            fallo?.let { throw it }
            altas += cuota
            return "odp-q${altas.size}"
        }

        override suspend fun generar(iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String, hoy: LocalDate): List<String> {
            fallo?.let { throw it }
            generadas += listOf(iniciales, valorIniciales, mensuales, valorMensuales, hoy)
            return listOf("odp-q1")
        }

        override suspend fun editar(id: String, editada: CuotaEnPantalla): ResultadoEdicion {
            fallo?.let { throw it }
            ediciones += id to editada
            return resultadoEdicion
        }

        override suspend fun marcarPagada(id: String, pagado: Boolean): ResultadoEdicion {
            fallo?.let { throw it }
            pagos += id to pagado
            return if (existe) ResultadoEdicion.ACTUALIZADO else ResultadoEdicion.YA_NO_EXISTE
        }

        override suspend fun eliminar(id: String): Boolean {
            fallo?.let { throw it }
            bajas += id
            return existe
        }
    }

    private fun TestScope.estado(d: DatosFalsos, soloLectura: Boolean = false): Pair<EstadoPlanDePagos, AvisosBreves> {
        val avisos = AvisosBreves(this)
        return EstadoPlanDePagos(this, d, { hoy }, avisos, soloLectura) to avisos
    }

    private fun cuota(id: String, texto: String, centavos: Long, fecha: String?, pagado: Boolean = false, alta: Long? = null, descripcion: String = "") =
        RegistroClinico(
            id, "p1", "c1", OdontologiaRepository.ESPECIALIDAD, TIPO_CUOTA, fecha?.let(LocalDate::parse),
            buildMap {
                put(CAMPO_CUOTA, texto); put(CAMPO_VALOR_CENTAVOS, centavos.toString()); put(CAMPO_DESCRIPCION_CUOTA, descripcion)
                put(CAMPO_EXTRA, ""); put(CAMPO_PAGADO, if (pagado) "1" else "0")
                alta?.let { put(CAMPO_ALTA_CUOTA, it.toString()) }
            },
        )

    private val inicial = cuota("odw-q10", "Cuota inicial 1", 150_000, "2026-03-05", pagado = true)
    private val negativa = cuota("odw-q11", "Cuota mensual 1", -10_000, "2026-04-05", descripcion = "vieja")

    private fun conCuotas(vararg c: RegistroClinico) = OrtodonciaDelPaciente(cuotas = c.toList(), llegoElBloque = true)

    // ---------- Qué muestra ----------

    @Test
    fun antes_de_la_primera_lectura_no_muestra_nada_ni_deja_agregar() = runTest {
        val (e, _) = estado(DatosFalsos())
        assertNull(e.cuotas)
        assertNull(e.aviso)
        assertFalse(e.puedeAgregar)
    }

    @Test
    fun sin_cuotas_en_la_web_avisa_y_deja_agregar_y_generar() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(OrtodonciaDelPaciente(llegoElBloque = true))
        assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, e.aviso)
        assertNull(e.cuotas)
        assertTrue(e.puedeAgregar)
    }

    @Test
    fun sin_el_bloque_de_la_web_y_sin_cuotas_no_ofrece_agregar() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(OrtodonciaDelPaciente())
        assertEquals(TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA, e.aviso)
        assertFalse(e.puedeAgregar)
    }

    @Test
    fun rf29_las_cuotas_en_el_orden_de_la_105_y_la_nueva_despues_de_las_de_la_web_de_su_fecha() = runTest {
        val (e, _) = estado(DatosFalsos())
        val sinFecha = cuota("odw-q30", "Sin fecha", 100, null)
        val nueva = cuota("odp-qa", "Cuota adicional", 100, "2026-03-05", alta = 9_999_999_999)
        e.mostrar(conCuotas(negativa, nueva, inicial, sinFecha))
        assertEquals(listOf("odw-q30", "odw-q10", "odp-qa", "odw-q11"), e.cuotas?.map { it.id })
        assertNull(e.aviso)
        assertTrue(e.puedeAgregar)
    }

    @Test
    fun rf28c_la_cuota_que_ya_no_figura_lleva_su_marca() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(conCuotas(inicial).copy(ausencias = AusenciasOdontologia(ids = setOf(inicial.id))))
        assertTrue(e.cuotas!!.single().yaNoFigura)
    }

    // ---------- Agregar (RF-20, RF-21, RF-26) ----------

    @Test
    fun rf21_agregar_abre_una_cuota_adicional_de_hoy_sin_valor() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(conCuotas())
        e.abrirAlta()
        val ed = assertNotNull(e.edicion)
        assertTrue(ed.esAlta)
        assertEquals(CuotaEnPantalla(TextosEscrituraOrtodoncia.CUOTA_ADICIONAL, "", "", "", hoy, false), ed.cuota)
    }

    @Test
    fun rf21_sin_valor_avisa_y_no_agrega() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.guardarEdicion()
        runCurrent()
        assertEquals(AvisoBreve(TextosEscrituraOrtodoncia.VALOR_INVALIDO, esError = true), avisos.actual)
        assertTrue(d.altas.isEmpty())
        assertNotNull(e.edicion, "el diálogo sigue abierto")
    }

    @Test
    fun rf20_agregar_guarda_la_cuota_y_cierra_el_dialogo() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("1500,5")
        e.escribirDescripcion("Seña")
        e.guardarEdicion()
        runCurrent()
        assertEquals(listOf(CuotaEnPantalla("Cuota adicional", "1500,5", "Seña", "", hoy, false)), d.altas)
        assertNull(e.edicion)
        assertEquals(AvisoBreve(TextosPlanDePagos.CUOTA_AGREGADA, esError = false), avisos.actual)
    }

    @Test
    fun rf21_el_valor_solo_acepta_hasta_8_enteros_y_2_decimales_sin_negativos() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("10,55")
        e.escribirValor("10,555")
        assertEquals("10,55", e.edicion?.cuota?.valor)
        e.escribirValor("-1")
        e.escribirValor("123456789")
        e.escribirValor("abc")
        assertEquals("10,55", e.edicion?.cuota?.valor)
    }

    @Test
    fun rf21_la_cuota_vacia_o_la_fecha_vacia_avisan() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("10")
        e.escribirCuota("  ")
        e.guardarEdicion()
        assertEquals(TextosEscrituraOrtodoncia.CUOTA_VACIA, avisos.actual?.texto)
        e.escribirCuota("Seña")
        e.cambiarFecha(null)
        e.guardarEdicion()
        assertEquals(TextosOdontologia.INGRESE_FECHA, avisos.actual?.texto)
        runCurrent()
        assertTrue(d.altas.isEmpty())
    }

    @Test
    fun un_doble_toque_en_guardar_agrega_una_sola_vez() = runTest {
        val d = DatosFalsos().apply { espera = CompletableDeferred() }
        val (e, _) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("10")
        e.guardarEdicion()
        runCurrent()
        assertTrue(e.guardandoEdicion)
        e.guardarEdicion()
        d.espera!!.complete(Unit)
        runCurrent()
        assertEquals(1, d.altas.size)
        assertFalse(e.guardandoEdicion)
    }

    @Test
    fun si_falla_al_guardar_avisa_y_el_dialogo_queda_como_estaba() = runTest {
        val d = DatosFalsos().apply { fallo = IllegalStateException("sin espacio (simulado)") }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("10")
        e.guardarEdicion()
        runCurrent()
        assertEquals(AvisoBreve(TextosPlanDePagos.ERROR_GUARDAR, esError = true), avisos.actual)
        assertEquals("10", e.edicion?.cuota?.valor)
    }

    @Test
    fun el_aviso_de_validacion_del_repositorio_se_muestra_tal_cual() = runTest {
        val d = DatosFalsos().apply { fallo = IllegalArgumentException(TextosEscrituraOrtodoncia.CUOTA_LARGA) }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirAlta()
        e.escribirValor("10")
        e.guardarEdicion()
        runCurrent()
        assertEquals(AvisoBreve(TextosEscrituraOrtodoncia.CUOTA_LARGA, esError = true), avisos.actual)
    }

    // ---------- Editar (RF-21b, RF-24, RF-25) ----------

    @Test
    fun rf24_editar_abre_la_cuota_como_esta_tambien_si_esta_pagada() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(conCuotas(inicial))
        e.abrirEdicion(inicial.id)
        val ed = assertNotNull(e.edicion)
        assertFalse(ed.esAlta)
        assertEquals(CuotaEnPantalla("Cuota inicial 1", "1500,00", "", "", LocalDate.parse("2026-03-05"), true), ed.cuota)
    }

    @Test
    fun rf21b_un_valor_negativo_sin_tocar_no_se_valida_y_se_guarda_lo_cambiado() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(negativa))
        e.abrirEdicion(negativa.id)
        assertEquals("-100,00", e.edicion?.cuota?.valor)
        e.escribirDescripcion("nueva")
        e.guardarEdicion()
        runCurrent()
        assertEquals(listOf(negativa.id to CuotaEnPantalla("Cuota mensual 1", "-100,00", "nueva", "", LocalDate.parse("2026-04-05"), false)), d.ediciones)
        assertNull(e.edicion)
        assertEquals(TextosPlanDePagos.CUOTA_ACTUALIZADA, avisos.actual?.texto)
    }

    @Test
    fun rf21b_un_valor_negativo_que_se_toca_se_valida() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(negativa))
        e.abrirEdicion(negativa.id)
        e.escribirValor("")
        e.guardarEdicion()
        runCurrent()
        assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, avisos.actual?.texto)
        assertTrue(d.ediciones.isEmpty())
    }

    @Test
    fun editar_sin_cambios_cierra_sin_aviso() = runTest {
        val d = DatosFalsos().apply { resultadoEdicion = ResultadoEdicion.SIN_CAMBIOS }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.abrirEdicion(inicial.id)
        e.guardarEdicion()
        runCurrent()
        assertNull(e.edicion)
        assertNull(avisos.actual)
    }

    @Test
    fun rf28_editar_una_cuota_que_ya_no_existe_avisa_y_cierra() = runTest {
        val d = DatosFalsos().apply { resultadoEdicion = ResultadoEdicion.YA_NO_EXISTE }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.abrirEdicion(inicial.id)
        e.escribirExtra("x")
        e.guardarEdicion()
        runCurrent()
        assertNull(e.edicion)
        assertEquals(AvisoBreve(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true), avisos.actual)
    }

    @Test
    fun cancelar_la_edicion_no_guarda_nada() = runTest {
        val d = DatosFalsos()
        val (e, _) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.abrirEdicion(inicial.id)
        e.escribirCuota("otra")
        e.cancelarEdicion()
        runCurrent()
        assertNull(e.edicion)
        assertTrue(d.ediciones.isEmpty())
    }

    @Test
    fun una_cuota_sin_valor_en_centavos_no_se_abre() = runTest {
        val (e, _) = estado(DatosFalsos())
        val rota = inicial.copy(id = "odw-q99", campos = inicial.campos - CAMPO_VALOR_CENTAVOS)
        e.mostrar(conCuotas(rota))
        assertFalse(e.sePuedeEditar(rota.id))
        e.abrirEdicion(rota.id)
        assertNull(e.edicion)
        assertTrue(e.sePuedeEditar("inexistente").not())
    }

    // ---------- Pagado (RF-20, RF-25) ----------

    @Test
    fun rf20_marcar_pagado_es_un_cambio_de_la_cuota() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(negativa))
        e.marcarPagada(negativa.id, true)
        runCurrent()
        assertEquals(listOf(negativa.id to true), d.pagos)
        assertNull(avisos.actual)
    }

    @Test
    fun rf28_pagar_una_cuota_que_ya_no_existe_avisa() = runTest {
        val d = DatosFalsos().apply { existe = false }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(negativa))
        e.marcarPagada(negativa.id, true)
        runCurrent()
        assertEquals(AvisoBreve(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true), avisos.actual)
    }

    // ---------- Borrar (RF-27) ----------

    @Test
    fun rf27_borrar_pide_confirmacion_con_el_texto_y_la_fecha() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.pedirBaja(inicial.id)
        assertEquals("¿Borrar la cuota Cuota inicial 1 del 05/03/2026?", e.confirmacionDeBaja)
        runCurrent()
        assertTrue(d.bajas.isEmpty(), "sin confirmar no borra")
        e.confirmarBaja()
        runCurrent()
        assertEquals(listOf(inicial.id), d.bajas)
        assertNull(e.confirmacionDeBaja)
        assertEquals(TextosPlanDePagos.CUOTA_BORRADA, avisos.actual?.texto)
    }

    @Test
    fun rf27_sin_fecha_la_confirmacion_no_la_nombra() = runTest {
        val (e, _) = estado(DatosFalsos())
        val sinFecha = cuota("odw-q30", "Cuota adicional", 100, null)
        e.mostrar(conCuotas(sinFecha))
        e.pedirBaja(sinFecha.id)
        assertEquals("¿Borrar la cuota Cuota adicional?", e.confirmacionDeBaja)
    }

    @Test
    fun rf27_cancelar_no_borra() = runTest {
        val d = DatosFalsos()
        val (e, _) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.pedirBaja(inicial.id)
        e.cancelarBaja()
        e.confirmarBaja()
        runCurrent()
        assertTrue(d.bajas.isEmpty())
        assertNull(e.confirmacionDeBaja)
    }

    @Test
    fun rf28_borrar_una_cuota_que_ya_no_existe_avisa() = runTest {
        val d = DatosFalsos().apply { existe = false }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.pedirBaja(inicial.id)
        e.confirmarBaja()
        runCurrent()
        assertEquals(AvisoBreve(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true), avisos.actual)
    }

    // ---------- Generar (RF-22, RF-22b, RF-23) ----------

    @Test
    fun rf22b_generar_con_cero_y_cero_avisa_y_no_genera() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.abrirGenerar()
        e.escribirIniciales("0")
        e.escribirMensuales("0")
        e.guardarGenerar()
        runCurrent()
        assertEquals(TextosEscrituraOrtodoncia.GENERAR_VACIO, avisos.actual?.texto)
        assertTrue(d.generadas.isEmpty())
        assertNotNull(e.generar)
    }

    @Test
    fun rf22b_mas_de_120_avisa() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirGenerar()
        e.escribirMensuales("121")
        e.escribirValorMensuales("500")
        e.guardarGenerar()
        runCurrent()
        assertEquals(TextosEscrituraOrtodoncia.CANTIDAD_INVALIDA, avisos.actual?.texto)
        assertTrue(d.generadas.isEmpty())
    }

    @Test
    fun rf22b_las_cantidades_solo_aceptan_enteros_y_los_valores_hasta_2_decimales() = runTest {
        val (e, _) = estado(DatosFalsos())
        e.mostrar(conCuotas())
        e.abrirGenerar()
        e.escribirIniciales("12")
        e.escribirIniciales("1,5")
        e.escribirIniciales("-1")
        e.escribirIniciales("1234")
        assertEquals("12", e.generar?.iniciales)
        e.escribirValorIniciales("10,55")
        e.escribirValorIniciales("10,555")
        assertEquals("10,55", e.generar?.valorIniciales)
    }

    @Test
    fun rf22b_una_clase_con_cantidad_sin_valor_avisa() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirGenerar()
        e.escribirIniciales("2")
        e.guardarGenerar()
        runCurrent()
        assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, avisos.actual?.texto)
        assertTrue(d.generadas.isEmpty())
    }

    @Test
    fun rf22_generar_manda_lo_cargado_con_hoy_y_cierra() = runTest {
        val d = DatosFalsos()
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas(inicial))
        e.abrirGenerar()
        e.escribirIniciales("2")
        e.escribirValorIniciales("1000,50")
        e.escribirMensuales("10")
        e.escribirValorMensuales("500")
        e.guardarGenerar()
        runCurrent()
        assertEquals(listOf(listOf<Any>("2", "1000,50", "10", "500", hoy)), d.generadas)
        assertNull(e.generar)
        assertEquals(TextosPlanDePagos.CUOTAS_GENERADAS, avisos.actual?.texto)
    }

    @Test
    fun si_falla_generar_avisa_y_el_dialogo_queda_abierto() = runTest {
        val d = DatosFalsos().apply { fallo = IllegalStateException("sin espacio (simulado)") }
        val (e, avisos) = estado(d)
        e.mostrar(conCuotas())
        e.abrirGenerar()
        e.escribirIniciales("1")
        e.escribirValorIniciales("10")
        e.guardarGenerar()
        runCurrent()
        assertEquals(AvisoBreve(TextosPlanDePagos.ERROR_GUARDAR, esError = true), avisos.actual)
        assertNotNull(e.generar)
    }

    // ---------- Solo lectura (RF-2) ----------

    @Test
    fun rf2_en_solo_lectura_se_ve_pero_nada_se_cambia() = runTest {
        val d = DatosFalsos()
        val (e, _) = estado(d, soloLectura = true)
        e.mostrar(conCuotas(inicial))
        assertEquals(1, e.cuotas?.size)
        assertFalse(e.puedeAgregar)
        assertFalse(e.sePuedeEditar(inicial.id))
        e.abrirAlta()
        e.abrirGenerar()
        e.abrirEdicion(inicial.id)
        e.pedirBaja(inicial.id)
        e.marcarPagada(inicial.id, false)
        runCurrent()
        assertNull(e.edicion)
        assertNull(e.generar)
        assertNull(e.confirmacionDeBaja)
        assertTrue(d.pagos.isEmpty())
    }
}
