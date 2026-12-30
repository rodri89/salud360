package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.medico.TEXTO_FOTO_300
import com.salud360.core.data.medico.TEXTO_SIN_CONEXION_FOTO
import com.salud360.core.data.repos.AccionDeFoto
import com.salud360.core.data.repos.AvisoDeFoto
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 013 (T8; RF-1, RF-4, RF-5, RF-8, RF-10, RF-12): la foto en la tarjeta del médico, sin Compose. `FotoDelMedico` falso
 * con `CompletableDeferred`; tiempo virtual; datos e imágenes inventados.
 */
class PanelFotoDelMedicoTest {
    private val id7 = TobbIds.medico(7)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private class Turnos(foto: String?) {
        val medicos = MutableStateFlow(listOf(Medico(TobbIds.medico(7), "tobb-u1007", "Ana", "Inventada", foto = foto)))
        val conexion = MutableStateFlow(true)
        val avisos = MutableSharedFlow<AvisoDeFoto>(extraBufferCapacity = 8)
        val subidas = mutableListOf<Pair<Id, String>>()
        val quitados = mutableListOf<Id>()
        var respuesta = CompletableDeferred<AvisoDeFoto>()
        val mostrados = mutableListOf<Pair<String, Boolean>>()

        suspend fun responder(aviso: AvisoDeFoto) {
            respuesta.complete(aviso)
            avisos.emit(aviso)
        }
    }

    private fun TestScope.panel(t: Turnos) = PanelFotoDelMedico(
        scope = backgroundScope,
        medicos = t.medicos,
        conexion = t.conexion,
        avisos = t.avisos,
        subir = { id, nombre, _ -> t.subidas += id to nombre; t.respuesta },
        quitar = { id -> t.quitados += id; t.respuesta },
        avisar = { texto, error -> t.mostrados += texto to error },
    ).also { runCurrent() }

    private suspend fun PanelFotoDelMedico.de7() = estado(id7).first()

    @Test
    fun una_imagen_valida_habilita_subir_con_el_aviso_y_una_invalida_muestra_el_motivo() = runTest {
        val t = Turnos("m7_1_ab.png")
        val p = panel(t)
        assertFalse(p.de7().puedeSubir, "sin imagen elegida no se sube nada")
        p.elegirImagen(id7, "logo.png", png, sePudoAbrir = true)
        runCurrent()
        assertTrue(p.de7().puedeSubir)
        assertEquals(TEXTO_FOTO_300, p.de7().imagen!!.avisoDeFoto)
        p.elegirImagen(id7, "a.gif", gif, sePudoAbrir = true)
        runCurrent()
        assertFalse(p.de7().puedeSubir)
        assertEquals(MotivoDeIcono.TIPO.texto, p.de7().imagen!!.avisoDeFoto)
        p.subir(id7)
        runCurrent()
        assertTrue(t.subidas.isEmpty(), "una imagen inválida no se manda")
    }

    @Test
    fun quitar_foto_solo_con_foto() = runTest {
        assertTrue(panel(Turnos("m7_1_ab.png")).de7().puedeQuitar)
        assertFalse(panel(Turnos("medico_sin_foto.png")).de7().puedeQuitar)
        assertFalse(panel(Turnos(null)).de7().tieneFoto)
    }

    @Test
    fun quitar_pide_confirmacion_con_el_texto_de_rf8() = runTest {
        val t = Turnos("m7_1_ab.png")
        val p = panel(t)
        p.pedirQuitar(id7)
        assertEquals(PreguntaDelEstilo("¿Quitar la foto de «Ana Inventada»? Va a quedar sin foto en la app y en la web de turnos.", "Quitar foto", "Cancelar"), p.pregunta.value)
        p.cancelar()
        runCurrent()
        assertTrue(t.quitados.isEmpty())
        p.pedirQuitar(id7)
        p.confirmar()
        runCurrent()
        assertEquals(listOf(id7), t.quitados)
        assertNull(p.pregunta.value)
    }

    @Test
    fun con_un_pedido_en_curso_dice_guardando_y_no_manda_otro() = runTest {
        val t = Turnos("m7_1_ab.png")
        val p = panel(t)
        p.elegirImagen(id7, "logo.png", png, sePudoAbrir = true)
        p.subir(id7)
        runCurrent()
        val e = p.de7()
        assertTrue(e.guardando)
        assertFalse(e.puedeSubir)
        assertFalse(e.puedeQuitar)
        p.subir(id7)
        p.pedirQuitar(id7)
        runCurrent()
        assertEquals(1, t.subidas.size, "RF-10")
        assertNull(p.pregunta.value)

        t.medicos.value = listOf(t.medicos.value.single().copy(foto = "m7_2_cd.png"))
        t.responder(AvisoDeFoto(id7, AccionDeFoto.SUBIR, true, "Foto de «Ana Inventada» guardada en turnos."))
        runCurrent()
        assertFalse(p.de7().guardando)
        assertNull(p.de7().imagen, "con el ok se va la imagen elegida")
        assertEquals("Foto de «Ana Inventada» guardada en turnos." to false, t.mostrados.single())
    }

    @Test
    fun sin_conexion_todo_deshabilitado_con_el_aviso() = runTest {
        val t = Turnos("m7_1_ab.png")
        val p = panel(t)
        p.elegirImagen(id7, "logo.png", png, sePudoAbrir = true)
        t.conexion.value = false
        runCurrent()
        val e = p.de7()
        assertEquals(TEXTO_SIN_CONEXION_FOTO, e.avisoSinConexion)
        assertFalse(e.puedeSubir)
        assertFalse(e.puedeQuitar)
        p.subir(id7)
        p.pedirQuitar(id7)
        runCurrent()
        assertTrue(t.subidas.isEmpty() && t.quitados.isEmpty())
        assertNull(p.pregunta.value)
    }

    @Test
    fun con_un_rechazo_se_conserva_la_imagen_elegida() = runTest {
        val t = Turnos("m7_1_ab.png")
        val p = panel(t)
        p.elegirImagen(id7, "logo.png", png, sePudoAbrir = true)
        p.subir(id7)
        runCurrent()
        t.responder(AvisoDeFoto(id7, AccionDeFoto.SUBIR, false, "Sin conexión con turnos: no se cambió nada"))
        runCurrent()
        assertEquals("logo.png", p.de7().imagen?.nombre, "RF-7: para reintentar")
        assertTrue(p.de7().puedeSubir)
        assertEquals("Sin conexión con turnos: no se cambió nada" to true, t.mostrados.single())
    }

    @Test
    fun una_imagen_que_no_se_puede_abrir_queda_rechazada() = runTest {
        val p = panel(Turnos("m7_1_ab.png"))
        p.elegirImagen(id7, "rota.png", png, sePudoAbrir = false)
        runCurrent()
        assertEquals(MotivoDeIcono.DANADA.texto, p.de7().imagen!!.avisoDeFoto)
        assertFalse(p.de7().puedeSubir)
    }
}
