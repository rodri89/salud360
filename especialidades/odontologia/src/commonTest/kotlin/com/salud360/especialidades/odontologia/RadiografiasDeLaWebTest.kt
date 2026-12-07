package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.ArchivoTraido
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.model.hc.Archivo
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 102 (T16): las radiografías de la web en pantalla (RF-45 a RF-47c) y los montos del trabajo realizado de la web (RF-44,
 * RF-44b). Las imágenes se piden al mostrarse; los ZIP/RAR se abren con el visor; los avisos de archivo que no llega, sin espacio
 * y sin app para abrir. Tiempo virtual.
 */
class RadiografiasDeLaWebTest {
    private val hoy = LocalDate(2026, 11, 20)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    private val zip = byteArrayOf(0x50, 0x4B, 3, 4)

    private val placa = Radiografia(
        "odw-r9001", "Placa", "", 1, Archivo("odw-f9001", "p1", null, "odw-r9001", "odo_radiografias", "placa.png", "image/png", remotoId = "9001"),
        esImagen = true, fechaHora = LocalDateTime(2026, 11, 20, 10, 0),
    )
    private val estudio = Radiografia(
        "odw-r9002", "Estudio", "", 2, Archivo("odw-f9002", "p1", null, "odw-r9002", "odo_radiografias", "estudio.zip", "application/zip", remotoId = "9002"),
        esImagen = false,
    )

    /** Lo que contesta el repositorio para cada radiografía, y cuántas veces se pidió. */
    private class Datos(var traer: (Radiografia) -> ArchivoTraido) : DatosRadiografias {
        val pedidas = mutableListOf<String>()
        override suspend fun leer() = emptyList<Radiografia>()
        override suspend fun agregar(titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate) =
            Result.failure<Radiografia>(IllegalStateException("no"))
        override suspend fun eliminar(id: String) = false
        override suspend fun imagen(radiografia: Radiografia): ByteArray? = error("con la web se usa traer")
        override suspend fun traer(radiografia: Radiografia): ArchivoTraido {
            pedidas += radiografia.id
            return traer.invoke(radiografia)
        }
    }

    private fun TestScope.estado(datos: Datos) = AvisosBreves(this).let { avisos ->
        EstadoRadiografias(this, datos, { hoy }, avisos, soloLectura = true) to avisos
    }

    // ---------- Imágenes (RF-45, RF-47, RF-47b) ----------

    @Test
    fun la_imagen_se_pide_al_mostrarse_y_se_ve() = runTest {
        val datos = Datos { ArchivoTraido.Listo(png, guardado = true) }
        val (e, avisos) = estado(datos)
        assertContentEquals(png, e.imagen(placa))
        assertEquals(listOf("odw-r9001"), datos.pedidas)
        assertFalse(e.noSePudoTraer(placa))
        runCurrent()
        assertNull(avisos.actual)
    }

    @Test
    fun si_no_se_puede_traer_dice_no_se_pudo_y_se_reintenta_sin_quitarla() = runTest {
        val datos = Datos { ArchivoTraido.NoSePudo }
        val (e, _) = estado(datos)
        assertNull(e.imagen(placa))
        assertTrue(e.noSePudoTraer(placa))
        assertEquals("No se pudo traer el archivo", T.NO_SE_PUDO_TRAER_ARCHIVO)
        val antes = e.intentos
        datos.traer = { ArchivoTraido.Listo(png, guardado = true) }
        e.reintentar(placa)
        assertFalse(e.noSePudoTraer(placa))
        assertTrue(e.intentos > antes, "la miniatura se vuelve a pedir")
        assertContentEquals(png, e.imagen(placa))
    }

    @Test
    fun sin_espacio_se_ve_esa_vez_y_se_avisa() = runTest {
        val (e, avisos) = estado(Datos { ArchivoTraido.Listo(png, guardado = false) })
        assertContentEquals(png, e.imagen(placa))
        runCurrent()
        assertEquals(AvisoBreve("No hay espacio en el dispositivo para guardar el archivo", esError = true), avisos.actual)
        assertEquals(T.SIN_ESPACIO_PARA_EL_ARCHIVO, avisos.actual?.texto)
    }

    @Test
    fun una_del_dispositivo_sin_archivo_no_se_marca_como_fallida() = runTest {
        val (e, _) = estado(Datos { ArchivoTraido.NoEsta })
        assertNull(e.imagen(placa))
        assertFalse(e.noSePudoTraer(placa))
    }

    // ---------- ZIP y RAR (RF-46, RF-47c) ----------

    private class Visor(var resultado: ResultadoDeAbrir = ResultadoDeAbrir.ABIERTO) {
        val abiertos = mutableListOf<Triple<String, String, ByteArray>>()
        suspend fun abrir(nombre: String, mime: String, bytes: ByteArray): ResultadoDeAbrir {
            abiertos += Triple(nombre, mime, bytes)
            return resultado
        }
    }

    @Test
    fun un_zip_se_baja_y_se_abre_con_el_visor_con_su_nombre_original_y_su_tipo() = runTest {
        val datos = Datos { ArchivoTraido.Listo(zip, guardado = true) }
        val (e, avisos) = estado(datos)
        val visor = Visor()
        e.abrir(estudio, visor::abrir)
        runCurrent()
        val (nombre, mime, bytes) = visor.abiertos.single()
        assertEquals("estudio.zip", nombre); assertEquals("application/zip", mime); assertContentEquals(zip, bytes)
        assertNull(avisos.actual)
        assertNull(e.abriendo)
    }

    @Test
    fun sin_app_para_abrirlo_se_avisa_y_no_queda_como_fallido() = runTest {
        val (e, avisos) = estado(Datos { ArchivoTraido.Listo(zip, guardado = true) })
        e.abrir(estudio, Visor(ResultadoDeAbrir.SIN_APP)::abrir)
        runCurrent()
        assertEquals(AvisoBreve("No hay una aplicación para abrir este archivo en el dispositivo", esError = true), avisos.actual)
        assertEquals(T.SIN_APP_PARA_ABRIR, avisos.actual?.texto)
        assertFalse(e.noSePudoTraer(estudio))
    }

    @Test
    fun si_el_zip_no_llega_no_se_abre_nada_y_se_puede_reintentar() = runTest {
        val (e, _) = estado(Datos { ArchivoTraido.NoSePudo })
        val visor = Visor()
        e.abrir(estudio, visor::abrir)
        runCurrent()
        assertTrue(visor.abiertos.isEmpty())
        assertTrue(e.noSePudoTraer(estudio))
    }

    @Test
    fun sin_espacio_el_zip_se_abre_igual_y_se_avisa() = runTest {
        val (e, avisos) = estado(Datos { ArchivoTraido.Listo(zip, guardado = false) })
        val visor = Visor()
        e.abrir(estudio, visor::abrir)
        runCurrent()
        assertEquals(1, visor.abiertos.size)
        assertEquals(T.SIN_ESPACIO_PARA_EL_ARCHIVO, avisos.actual?.texto)
    }

    @Test
    fun un_toque_mientras_se_abre_no_lo_pide_dos_veces() = runTest {
        val datos = Datos { ArchivoTraido.Listo(zip, guardado = true) }
        val (e, _) = estado(datos)
        e.abrir(estudio, Visor()::abrir)
        e.abrir(estudio, Visor()::abrir)
        runCurrent()
        assertEquals(1, datos.pedidas.size)
    }

    // ---------- Fecha y hora (RF-45) y montos (RF-44, RF-44b) ----------

    @Test
    fun la_fecha_y_hora_de_una_de_la_web_es_la_de_carga_en_argentina() {
        assertEquals("20/11/2026 10:00", fechaHoraDeRadiografia(placa))
    }

    @Test
    fun los_montos_de_la_web_van_con_dos_decimales_y_los_del_dispositivo_enteros() {
        assertEquals("1500,50", textoDeMonto(150050, deLaWeb = true))
        assertEquals("-250,50", textoDeMonto(-25050, deLaWeb = true))
        assertEquals("0,00", textoDeMonto(0, deLaWeb = true))
        assertEquals("1000", textoDeMonto(1000, deLaWeb = false), "la 101, como siempre")
        assertEquals("-400", textoDeMonto(-400, deLaWeb = false))
    }
}
