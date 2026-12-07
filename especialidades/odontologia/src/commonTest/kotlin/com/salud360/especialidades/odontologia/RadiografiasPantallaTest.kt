package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.megasComoLaWeb
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.model.hc.Archivo
import com.salud360.features.hc.platform.ArchivoElegido
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Spec 101 RF-20 a RF-27 (T14): «Radiografías» en pantalla. Los máximos de título y descripción, la validación al tocar
 * «Subir Radiografía» (sin imagen, extensión, tamaño, contenido; el aviso exacto de la primera que falla), la subida (galería
 * de la más nueva a la más vieja, campos vacíos, aviso), el fallo del dispositivo (no se agrega y se conserva lo escrito), la
 * imagen completa y la baja con confirmación.
 */
class RadiografiasPantallaTest {
    private val hoy = LocalDate.parse("2026-11-19")
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
    private val heic = byteArrayOf(0, 0, 0, 0x18, 0x66, 0x74, 0x79, 0x70, 0x68, 0x65, 0x69, 0x63)

    private fun radiografia(id: String, alta: Long, titulo: String = "") = Radiografia(
        id, titulo, "", alta, Archivo("a-$id", "p1", "c1", id, "odo_radiografias", "$id.jpg", "image/jpeg", 7, rutaLocal = "ruta-$id"),
    )

    private class DatosFalsos(inicial: List<Radiografia> = emptyList()) : DatosRadiografias {
        val filas = inicial.toMutableList()
        val subidas = mutableListOf<Triple<String, String, String>>()
        var fallar = false
        var rechazo: String? = null
        var alta = 1_000L
        var espera: CompletableDeferred<Unit>? = null
        override suspend fun leer() = filas.toList()
        override suspend fun agregar(titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate): Result<Radiografia> {
            espera?.await()
            if (fallar) return Result.failure(IllegalStateException("cuota llena (simulado)"))
            rechazo?.let { return Result.failure(IllegalArgumentException(it)) }
            subidas += Triple(titulo, descripcion, nombre)
            val id = "r$alta"
            val nueva = Radiografia(id, titulo, descripcion, alta++, Archivo("a-$id", "p1", "c1", id, "odo_radiografias", nombre, "image/jpeg", bytes.size.toLong()))
            filas += nueva
            return Result.success(nueva)
        }
        override suspend fun eliminar(id: String): Boolean {
            if (fallar) error("sin espacio (simulado)")
            return filas.removeAll { it.id == id }
        }
        override suspend fun imagen(radiografia: Radiografia): ByteArray? = null
    }

    private fun TestScope.estado(datos: DatosFalsos): Pair<EstadoRadiografias, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoRadiografias(this, datos, hoy = { hoy }, avisos)
        estado.recargar()
        runCurrent()
        return estado to avisos
    }

    // ---------- Galería (RF-24, RF-25) ----------

    @Test
    fun la_galeria_va_de_la_mas_nueva_a_la_mas_vieja() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(radiografia("vieja", 1), radiografia("nueva", 3), radiografia("medio", 2))))
        assertEquals(listOf("nueva", "medio", "vieja"), estado.radiografias.map { it.id })
    }

    @Test
    fun sin_radiografias_la_galeria_esta_vacia() = runTest {
        val (estado, _) = estado(DatosFalsos())
        assertTrue(estado.radiografias.isEmpty())
    }

    // ---------- Campos (RF-20) ----------

    @Test
    fun titulo_y_descripcion_no_aceptan_mas_que_sus_maximos() = runTest {
        val (estado, _) = estado(DatosFalsos())
        estado.escribirTitulo("t".repeat(300))
        estado.escribirDescripcion("d".repeat(1200))
        assertEquals(255, estado.titulo.length)
        assertEquals(1000, estado.descripcion.length)
    }

    // ---------- Validación al subir (RF-21, RF-22, RF-22b) ----------

    @Test
    fun sin_imagen_pide_elegir_una() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve(T.SELECCIONE_IMAGEN, esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
    }

    @Test
    fun una_heic_se_rechaza_por_la_extension() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.elegir(ArchivoElegido("IMG_0001.HEIC", heic))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: heic", esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
        assertEquals("IMG_0001.HEIC", estado.elegida?.nombre, "la elegida queda para cambiarla")
    }

    @Test
    fun una_de_mas_de_10_mb_se_rechaza_con_el_tamano_como_la_web() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.elegir(ArchivoElegido("grande.jpg", ByteArray(11_010_048).also { jpeg.copyInto(it) }))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("Error: La imagen no puede ser mayor a 10MB. Tamaño actual: 10.5MB", esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
    }

    @Test
    fun un_pdf_renombrado_se_rechaza_por_el_contenido() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.elegir(ArchivoElegido("estudio.jpg", "%PDF-1.4".encodeToByteArray()))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve(T.IMAGEN_NO_VALIDA, esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
    }

    // ---------- Subida (RF-23, RF-23b) ----------

    @Test
    fun subir_agrega_arriba_vacia_los_campos_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(radiografia("vieja", 1)))
        val (estado, avisos) = estado(datos)
        estado.escribirTitulo("Panorámica")
        estado.escribirDescripcion("Control anual")
        estado.elegir(ArchivoElegido("pano.jpg", jpeg))
        estado.subir(); runCurrent()
        assertEquals(listOf(Triple("Panorámica", "Control anual", "pano.jpg")), datos.subidas)
        assertEquals(listOf("r1000", "vieja"), estado.radiografias.map { it.id })
        assertEquals("", estado.titulo)
        assertEquals("", estado.descripcion)
        assertNull(estado.elegida)
        assertEquals(AvisoBreve(T.RADIOGRAFIA_SUBIDA, esError = false), avisos.actual)
    }

    @Test
    fun si_el_dispositivo_no_puede_guardar_no_se_agrega_y_se_conserva_todo() = runTest {
        val datos = DatosFalsos().apply { fallar = true }
        val (estado, avisos) = estado(datos)
        estado.escribirTitulo("Panorámica")
        estado.escribirDescripcion("x")
        val imagen = ArchivoElegido("pano.jpg", jpeg)
        estado.elegir(imagen)
        estado.subir(); runCurrent()
        assertTrue(estado.radiografias.isEmpty())
        assertEquals("Panorámica", estado.titulo)
        assertEquals("x", estado.descripcion)
        assertSame(imagen, estado.elegida)
        assertEquals(AvisoBreve(T.ERROR_GUARDAR_RADIOGRAFIA, esError = true), avisos.actual)
    }

    @Test
    fun mientras_se_sube_no_se_puede_subir_de_nuevo() = runTest {
        val datos = DatosFalsos().apply { espera = CompletableDeferred() }
        val (estado, _) = estado(datos)
        estado.elegir(ArchivoElegido("pano.jpg", jpeg))
        estado.subir(); runCurrent()
        assertTrue(estado.subiendo)
        estado.subir(); runCurrent()
        datos.espera!!.complete(Unit); runCurrent()
        assertFalse(estado.subiendo)
        assertEquals(1, datos.subidas.size)
    }

    // ---------- Imagen completa (RF-26) ----------

    @Test
    fun ver_y_cerrar_la_imagen_completa() = runTest {
        val (estado, _) = estado(DatosFalsos(listOf(radiografia("a", 1))))
        estado.ver(estado.radiografias.single())
        assertEquals("a", estado.viendo?.id)
        estado.cerrarVista()
        assertNull(estado.viendo)
    }

    @Test
    fun el_titulo_de_la_vista_es_radiografia_si_no_tiene() {
        assertEquals("Radiografía", tituloParaVer(radiografia("a", 1, titulo = "")))
        assertEquals("Radiografía", tituloParaVer(radiografia("a", 1, titulo = "   ")))
        assertEquals("Panorámica", tituloParaVer(radiografia("a", 1, titulo = "Panorámica")))
    }

    // ---------- Baja (RF-27) ----------

    @Test
    fun la_baja_pide_confirmacion_y_cancelar_no_cambia_nada() = runTest {
        val datos = DatosFalsos(listOf(radiografia("a", 1)))
        val (estado, avisos) = estado(datos)
        estado.pedirBaja(estado.radiografias.single())
        assertEquals("a", estado.bajaPorConfirmar?.id)
        estado.cancelarBaja(); runCurrent()
        assertNull(estado.bajaPorConfirmar)
        assertEquals(1, datos.filas.size)
        assertNull(avisos.actual)
    }

    @Test
    fun confirmar_la_baja_la_quita_y_avisa() = runTest {
        val datos = DatosFalsos(listOf(radiografia("a", 1), radiografia("b", 2)))
        val (estado, avisos) = estado(datos)
        estado.pedirBaja(estado.radiografias.first { it.id == "a" })
        estado.confirmarBaja(); runCurrent()
        assertEquals(listOf("b"), estado.radiografias.map { it.id })
        assertEquals(AvisoBreve(T.RADIOGRAFIA_ELIMINADA, esError = false), avisos.actual)
    }

    @Test
    fun si_falla_la_baja_queda_en_la_galeria() = runTest {
        val datos = DatosFalsos(listOf(radiografia("a", 1)))
        val (estado, avisos) = estado(datos)
        datos.fallar = true
        estado.pedirBaja(estado.radiografias.single())
        estado.confirmarBaja(); runCurrent()
        assertEquals(listOf("a"), estado.radiografias.map { it.id })
        assertEquals(AvisoBreve(T.ERROR_ELIMINAR_RADIOGRAFIA, esError = true), avisos.actual)
    }

    // ---------- Releer al desplegar la tarjeta (corrección C2, 2026-11-20) ----------

    @Test
    fun recargar_trae_las_de_la_otra_pestania_y_no_toca_lo_elegido() = runTest {
        val datos = DatosFalsos(listOf(radiografia("vieja", 1)))
        val (estado, _) = estado(datos)
        estado.escribirTitulo("Panorámica")
        val imagen = ArchivoElegido("pano.jpg", jpeg)
        estado.elegir(imagen)
        datos.filas += radiografia("de-la-otra", 5)
        estado.recargar(); runCurrent()
        assertEquals(listOf("de-la-otra", "vieja"), estado.radiografias.map { it.id })
        assertEquals("Panorámica", estado.titulo)
        assertSame(imagen, estado.elegida)
    }

    @Test
    fun recargar_mientras_se_sube_no_pisa_la_galeria() = runTest {
        val datos = DatosFalsos(listOf(radiografia("vieja", 1))).apply { espera = CompletableDeferred() }
        val (estado, _) = estado(datos)
        estado.elegir(ArchivoElegido("pano.jpg", jpeg))
        estado.subir(); runCurrent()
        datos.filas.clear()
        estado.recargar(); runCurrent()
        assertEquals(listOf("vieja"), estado.radiografias.map { it.id })
        datos.espera!!.complete(Unit); runCurrent()
        assertEquals(2, estado.radiografias.size)
    }

    // ---------- Spec 104 (T21, RF-26): con la web, también ZIP/RAR hasta 50 MB y los textos de la web ----------

    private val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3)

    private fun TestScope.estadoConLaWeb(datos: DatosFalsos): Pair<EstadoRadiografias, AvisosBreves> {
        val avisos = AvisosBreves(this)
        val estado = EstadoRadiografias(this, datos, hoy = { hoy }, avisos, conLaWeb = true)
        estado.recargar()
        runCurrent()
        return estado to avisos
    }

    @Test
    fun con_la_web_un_zip_se_sube() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estadoConLaWeb(datos)
        estado.elegir(ArchivoElegido("estudio.zip", zip))
        estado.subir(); runCurrent()
        assertEquals(listOf(Triple("", "", "estudio.zip")), datos.subidas)
        assertEquals(AvisoBreve(T.RADIOGRAFIA_SUBIDA, esError = false), avisos.actual)
    }

    @Test
    fun con_la_web_los_avisos_son_los_de_la_web_en_su_orden() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estadoConLaWeb(datos)
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("Debe seleccionar un archivo", esError = true), avisos.actual)
        estado.elegir(ArchivoElegido("IMG_0001.HEIC", heic))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: heic", esError = true), avisos.actual)
        val grande = ByteArray(53_477_376).also { zip.copyInto(it) }
        estado.elegir(ArchivoElegido("grande.rar", grande))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("El archivo no puede ser mayor a 50MB. Tamaño actual: ${megasComoLaWeb(53_477_376)}MB", esError = true), avisos.actual)
        estado.elegir(ArchivoElegido("falso.zip", "%PDF-1.4".encodeToByteArray()))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("El archivo ZIP o RAR no es válido", esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
    }

    @Test
    fun con_la_web_el_rechazo_del_repositorio_se_muestra_con_su_texto_y_si_no_entra_en_el_dispositivo_el_aviso_de_la_101() = runTest {
        val datos = DatosFalsos().apply { rechazo = "El archivo ZIP o RAR no es válido" }
        val (estado, avisos) = estadoConLaWeb(datos)
        estado.elegir(ArchivoElegido("estudio.zip", zip))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("El archivo ZIP o RAR no es válido", esError = true), avisos.actual)
        datos.rechazo = null
        datos.fallar = true
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve(T.ERROR_GUARDAR_RADIOGRAFIA, esError = true), avisos.actual, "RF-23b: no entra en el dispositivo, no se agrega")
        assertTrue(estado.radiografias.isEmpty())
        assertEquals("estudio.zip", estado.elegida?.nombre)
    }

    @Test
    fun sin_la_web_un_zip_se_sigue_rechazando_como_la_101() = runTest {
        val datos = DatosFalsos()
        val (estado, avisos) = estado(datos)
        estado.elegir(ArchivoElegido("estudio.zip", zip))
        estado.subir(); runCurrent()
        assertEquals(AvisoBreve("Error: El archivo debe ser JPG, JPEG o PNG. Extensión recibida: zip", esError = true), avisos.actual)
        assertTrue(datos.subidas.isEmpty())
    }
}
