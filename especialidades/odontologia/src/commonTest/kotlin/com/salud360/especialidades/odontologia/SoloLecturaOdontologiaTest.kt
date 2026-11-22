package com.salud360.especialidades.odontologia

import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.data.repos.AlertaMedica
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.model.hc.Archivo
import com.salud360.features.hc.platform.ArchivoElegido
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 102 (T15, RF-50, RF-58): con la lectura de la web (`soloLectura`), ninguna de las cinco secciones carga, edita, da de baja,
 * marca, sube ni autoguarda —lo que se ve no cambia y no se escribe nada— y se ven las marcas «Ya no figura en la web». Con
 * `soloLectura = false` (sin URL de odontología) todo sigue como en la 101 (lo prueban los tests de cada sección). Tiempo virtual.
 */
class SoloLecturaOdontologiaTest {
    private val hoy = LocalDate(2026, 11, 20)

    /** Lo que se escribió (no debería haber nada). */
    private val escrituras = mutableListOf<String>()

    private fun TestScope.avisos() = AvisosBreves(this)

    // ---------- Alerta y odontograma: sin autoguardado ----------

    @Test
    fun la_alerta_en_solo_lectura_no_cambia_ni_se_guarda() = runTest {
        val web = AlertaMedica(alerta = true, descripcion = "de la web")
        val estado = EstadoAlerta(
            scope = this, ahora = { testScheduler.currentTime }, guardar = { escrituras += "alerta" }, leer = { web },
            alGuardar = { escrituras += "indicador" }, alFallar = { escrituras += "falla" }, avisos = avisos(), soloLectura = true,
        )
        estado.recargar(); runCurrent()
        assertEquals(web, estado.alerta)
        estado.elegir(false)
        estado.escribirDescripcion("otra cosa")
        advanceTimeBy(5_000); runCurrent()
        assertEquals(web, estado.alerta, "lo que se ve es lo de la web")
        assertTrue(escrituras.isEmpty(), "ni guardado ni «Guardado» en la cabecera: $escrituras")
        assertTrue(estado.soloLectura)
    }

    @Test
    fun el_odontograma_en_solo_lectura_no_cambia_con_ningun_gesto() = runTest {
        val web = OdontogramaPaciente(tiempoEstimado = "de la web").cambiarPieza(11) { it.tocarCara(Cara.SUPERIOR) }
        val estado = EstadoOdontograma(
            scope = this, ahora = { testScheduler.currentTime }, guardar = { escrituras += "odontograma" }, leer = { web },
            alGuardar = { escrituras += "indicador" }, alFallar = { escrituras += "falla" }, avisos = avisos(), soloLectura = true,
        )
        estado.recargar(); runCurrent()
        estado.tocar(11, null)
        estado.tocarNumero(11)
        estado.escribirCasillero(11, "AB")
        estado.escribirTiempoEstimado("x")
        estado.escribirPlanTratamiento("y")
        advanceTimeBy(5_000); runCurrent()
        assertEquals(web, estado.odontograma)
        assertTrue(escrituras.isEmpty(), "$escrituras")
    }

    @Test
    fun sin_solo_lectura_la_alerta_se_autoguarda_como_en_la_101() = runTest {
        val estado = EstadoAlerta(
            scope = this, ahora = { testScheduler.currentTime }, guardar = { escrituras += "alerta" }, leer = { AlertaMedica() },
            alGuardar = {}, alFallar = {}, avisos = avisos(),
        )
        assertFalse(estado.soloLectura)
        estado.elegir(true)
        advanceTimeBy(600); runCurrent()
        assertEquals(listOf("alerta"), escrituras)
    }

    // ---------- Plan y trabajo realizado: sin altas, ediciones, marcas ni bajas ----------

    private inner class PlanQueAnota(private val filas: List<TrabajoPlan>) : DatosPlan {
        override suspend fun leer() = filas
        override suspend fun agregar(fecha: LocalDate, texto: String): TrabajoPlan { escrituras += "plan.agregar"; error("no") }
        override suspend fun cambiarFecha(id: String, fecha: LocalDate): Boolean { escrituras += "plan.fecha"; return true }
        override suspend fun marcarCompletado(id: String, completado: Boolean): Boolean { escrituras += "plan.completado"; return true }
        override suspend fun eliminar(id: String): Boolean { escrituras += "plan.eliminar"; return true }
        override suspend fun editarTexto(id: String, texto: String): ResultadoEdicion { escrituras += "plan.editar"; return ResultadoEdicion.ACTUALIZADO }
    }

    @Test
    fun el_plan_en_solo_lectura_no_ofrece_ninguna_accion_que_escriba() = runTest {
        val fila = TrabajoPlan("odw-p5", hoy, "Limpieza", completado = false, alta = 5)
        val estado = EstadoPlan(this, PlanQueAnota(listOf(fila)), { hoy }, avisos(), soloLectura = true)
        estado.recargar(); runCurrent()
        assertEquals(listOf(fila), estado.trabajos)
        estado.escribir("nuevo"); estado.agregar()
        estado.cambiarFecha(fila.id, LocalDate(2026, 12, 1))
        estado.marcarCompletado(fila.id, true)
        estado.pedirBaja(fila); estado.confirmarBaja()
        estado.abrirEdicion(fila); estado.escribirEdicion("otro"); estado.guardarEdicion()
        advanceTimeBy(5_000); runCurrent()
        assertTrue(escrituras.isEmpty(), "$escrituras")
        assertEquals("", estado.texto)
        assertNull(estado.bajaPorConfirmar, "no hay diálogo de baja")
        assertNull(estado.edicion, "no hay diálogo de edición")
        assertEquals(listOf(fila), estado.trabajos)
    }

    private inner class TrabajosQueAnotan(private val filas: List<TrabajoRealizado>) : DatosTrabajos {
        override suspend fun leer() = filas
        override suspend fun agregar(fecha: LocalDate, texto: String, debe: Long, haber: Long): TrabajoRealizado { escrituras += "trabajo.agregar"; error("no") }
        override suspend fun eliminar(id: String): Boolean { escrituras += "trabajo.eliminar"; return true }
        override suspend fun editar(id: String, fecha: LocalDate, texto: String, debe: Long, haber: Long): ResultadoEdicion {
            escrituras += "trabajo.editar"; return ResultadoEdicion.ACTUALIZADO
        }
    }

    @Test
    fun el_trabajo_realizado_en_solo_lectura_no_ofrece_ninguna_accion_que_escriba() = runTest {
        val fila = TrabajoRealizado("odw-t26", hoy, "Consulta", debe = 150050, haber = 0, alta = 26)
        val estado = EstadoTrabajos(this, TrabajosQueAnotan(listOf(fila)), { hoy }, avisos(), soloLectura = true)
        estado.recargar(); runCurrent()
        val fechaAntes = estado.fecha
        estado.cambiarFecha(null); estado.escribir("x"); estado.escribirDebe("10"); estado.escribirHaber("5"); estado.agregar()
        estado.pedirBaja(fila); estado.confirmarBaja()
        estado.abrirEdicion(fila); estado.cambiarFechaEdicion(hoy); estado.escribirEdicion("y")
        estado.escribirDebeEdicion("1"); estado.escribirHaberEdicion("2"); estado.guardarEdicion()
        advanceTimeBy(5_000); runCurrent()
        assertTrue(escrituras.isEmpty(), "$escrituras")
        assertEquals(fechaAntes, estado.fecha)
        assertEquals("", estado.texto); assertEquals("", estado.debe); assertEquals("", estado.haber)
        assertNull(estado.bajaPorConfirmar)
        assertNull(estado.edicion)
        assertEquals(listOf("odw-t26"), estado.filas.map { it.trabajo.id })
        assertEquals(150050L, estado.saldoMostrado, "el saldo de la web se sigue viendo")
    }

    // ---------- Radiografías: sin subidas ni bajas, se pueden ver ----------

    private inner class RadiografiasQueAnotan(private val filas: List<Radiografia>) : DatosRadiografias {
        override suspend fun leer() = filas
        override suspend fun agregar(titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate): Result<Radiografia> {
            escrituras += "radiografia.agregar"; return Result.failure(IllegalStateException("no"))
        }
        override suspend fun eliminar(id: String): Boolean { escrituras += "radiografia.eliminar"; return true }
        override suspend fun imagen(radiografia: Radiografia): ByteArray? = byteArrayOf(1)
    }

    @Test
    fun las_radiografias_en_solo_lectura_se_ven_pero_no_se_suben_ni_se_borran() = runTest {
        val placa = Radiografia("odw-r9001", "Placa", "", 1, Archivo("odw-f9001", "p1", null, "odw-r9001", "odo_radiografias", "placa.png", "image/png"))
        val estado = EstadoRadiografias(this, RadiografiasQueAnotan(listOf(placa)), { hoy }, avisos(), soloLectura = true)
        estado.recargar(); runCurrent()
        estado.escribirTitulo("t"); estado.escribirDescripcion("d")
        estado.elegir(ArchivoElegido("a.jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        estado.subir()
        estado.pedirBaja(placa); estado.confirmarBaja()
        advanceTimeBy(5_000); runCurrent()
        assertTrue(escrituras.isEmpty(), "$escrituras")
        assertEquals("", estado.titulo); assertEquals("", estado.descripcion); assertNull(estado.elegida)
        assertNull(estado.bajaPorConfirmar)
        // Verla completa no escribe nada (RF-45).
        estado.ver(placa)
        assertEquals(placa, estado.viendo)
        assertEquals(listOf(placa), estado.radiografias)
    }

    // ---------- «Ya no figura en la web» (RF-58) ----------

    @Test
    fun las_marcas_de_lo_que_ya_no_figura_se_ven_en_cada_seccion() = runTest {
        val ausencias = AusenciasOdontologia(alerta = true, odontograma = false, ids = setOf("odw-p5", "odw-r9001"))
        val estado = EstadoAusencias(this) { ausencias }
        assertNull(estado.marcaDeAlerta, "antes de leer, ninguna")
        estado.recargar(); runCurrent()
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, estado.marcaDeAlerta)
        assertNull(estado.marcaDeOdontograma)
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, estado.marcaDeFila("odw-p5"))
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, estado.marcaDeFila("odw-r9001"))
        assertNull(estado.marcaDeFila("odw-t26"))
    }

    @Test
    fun sin_lectura_de_la_web_no_hay_marcas() = runTest {
        val estado = EstadoAusencias(this) { AusenciasOdontologia() }
        estado.recargar(); runCurrent()
        assertNull(estado.marcaDeAlerta)
        assertNull(estado.marcaDeFila("plan-local"))
    }
}
