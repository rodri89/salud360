package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.IconoValidado
import com.salud360.core.data.medico.TEXTO_FOTO_300
import com.salud360.core.data.medico.TEXTO_SIN_CONEXION_FOTO
import com.salud360.core.data.medico.esSinFoto
import com.salud360.core.data.medico.preguntaQuitarFoto
import com.salud360.core.data.repos.AccionDeFoto
import com.salud360.core.data.repos.AvisoDeFoto
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Medico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Spec 013 (plan §7; RF-1, RF-4, RF-5, RF-8, RF-10, RF-12): la foto en la tarjeta del médico de la pestaña «Médicos», sin
// Compose para poder probarla (como `PanelEstiloConsultorio` de la 010). Los pedidos los hace `FotoDelMedico` en su scope
// (salir no los corta, RF-11); acá se decide qué se puede tocar, qué se pregunta y qué se muestra.

/** RF-4, RF-5: el aviso de la imagen elegida: el del cuadrado de 300 × 300 o el motivo del rechazo. */
val ImagenElegida.avisoDeFoto: String
    get() = when (val v = validado) {
        is IconoValidado.Valido -> TEXTO_FOTO_300
        is IconoValidado.Invalido -> v.motivo.texto
    }

/** Lo que dibuja la sección «Foto» de la tarjeta de un médico. */
data class FotoEnLaTarjeta(
    val tieneFoto: Boolean,
    val imagen: ImagenElegida?,
    /** RF-10: hay una subida o un quitado en curso de este médico («Guardando…»). */
    val guardando: Boolean,
    /** RF-12: sin conexión con turnos, con su aviso. */
    val avisoSinConexion: String?,
    val puedeElegir: Boolean,
    val puedeSubir: Boolean,
    val puedeQuitar: Boolean,
)

/**
 * Spec 013 (T8): la foto de los médicos de la pestaña. [medicos] es la copia del dispositivo (de ahí la versión y el nombre),
 * [conexion] el criterio de la 010 (RF-12), [avisos] los resultados de `FotoDelMedico`, que se muestran con [avisar] si
 * [enPantalla] dice que el panel se ve (si no, los muestra `App`).
 */
class PanelFotoDelMedico(
    private val scope: CoroutineScope,
    private val medicos: StateFlow<List<Medico>>,
    private val conexion: StateFlow<Boolean>,
    avisos: Flow<AvisoDeFoto>,
    private val subir: (Id, String, ByteArray) -> Deferred<AvisoDeFoto>,
    private val quitar: (Id) -> Deferred<AvisoDeFoto>,
    private val avisar: (texto: String, esError: Boolean) -> Unit,
    private val enPantalla: () -> Boolean = { true },
) {
    private val imagenes = MutableStateFlow<Map<Id, ImagenElegida>>(emptyMap())
    private val _enCurso = MutableStateFlow<Set<Id>>(emptySet())

    /** RF-10: los médicos con un pedido de foto en curso. */
    val enCurso: StateFlow<Set<Id>> = _enCurso

    private val _pregunta = MutableStateFlow<PreguntaDelEstilo?>(null)

    /** RF-8: la confirmación de quitar. */
    val pregunta: StateFlow<PreguntaDelEstilo?> = _pregunta
    private var alConfirmar: (() -> Unit)? = null

    init {
        scope.launch { avisos.collect { alRecibir(it) } }
    }

    /** La sección «Foto» de [medicoId]. */
    fun estado(medicoId: Id): Flow<FotoEnLaTarjeta> =
        combine(medicos, conexion, _enCurso, imagenes) { lista, con, curso, imgs -> armar(lista, con, curso, imgs, medicoId) }

    private fun actual(medicoId: Id) = armar(medicos.value, conexion.value, _enCurso.value, imagenes.value, medicoId)

    private fun armar(lista: List<Medico>, conexion: Boolean, enCurso: Set<Id>, imagenes: Map<Id, ImagenElegida>, medicoId: Id): FotoEnLaTarjeta {
        val m = lista.firstOrNull { it.id == medicoId }
        val tieneFoto = !esSinFoto(m?.foto)
        val imagen = imagenes[medicoId]
        val guardando = medicoId in enCurso
        val habilitado = conexion && !guardando && m != null
        return FotoEnLaTarjeta(
            tieneFoto = tieneFoto,
            imagen = imagen,
            guardando = guardando,
            avisoSinConexion = if (conexion) null else TEXTO_SIN_CONEXION_FOTO,
            puedeElegir = habilitado,
            puedeSubir = habilitado && imagen?.valida == true,
            puedeQuitar = habilitado && tieneFoto,
        )
    }

    /** RF-4, RF-5: valida la imagen elegida (no la manda); [sePudoAbrir] es si la plataforma pudo decodificarla. */
    fun elegirImagen(medicoId: Id, nombre: String, bytes: ByteArray, sePudoAbrir: Boolean) {
        imagenes.update { it + (medicoId to imagenElegida(nombre, bytes, sePudoAbrir)) }
    }

    fun descartarImagen(medicoId: Id) {
        imagenes.update { it - medicoId }
    }

    /** RF-6: solo con una imagen válida, con conexión y sin otro pedido de ese médico. */
    fun subir(medicoId: Id) {
        val e = actual(medicoId).takeIf { it.puedeSubir } ?: return
        val img = e.imagen ?: return
        lanzar(medicoId) { subir(medicoId, img.nombre, img.bytes) }
    }

    /** RF-8: pregunta y, con la confirmación, pide quitarla. */
    fun pedirQuitar(medicoId: Id) {
        actual(medicoId).takeIf { it.puedeQuitar } ?: return
        val m = medicos.value.firstOrNull { it.id == medicoId } ?: return
        alConfirmar = { if (actual(medicoId).puedeQuitar) lanzar(medicoId) { quitar(medicoId) } }
        _pregunta.value = PreguntaDelEstilo(preguntaQuitarFoto("${m.nombre} ${m.apellido}".trim()), "Quitar foto", "Cancelar")
    }

    fun confirmar() {
        val accion = alConfirmar ?: return
        alConfirmar = null
        _pregunta.value = null
        accion()
    }

    fun cancelar() {
        alConfirmar = null
        _pregunta.value = null
    }

    private fun lanzar(medicoId: Id, pedido: () -> Deferred<AvisoDeFoto>) {
        if (medicoId in _enCurso.value) return
        _enCurso.update { it + medicoId }
        val respuesta = pedido()
        scope.launch {
            try {
                respuesta.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // El resultado (también un error) llega por los avisos.
            } finally {
                _enCurso.update { it - medicoId }
            }
        }
    }

    /** RF-6, RF-7, RF-11: el aviso se muestra acá si el panel se ve; con el ok de una subida se va la imagen elegida. */
    private fun alRecibir(aviso: AvisoDeFoto) {
        if (enPantalla()) avisar(aviso.texto, !aviso.ok)
        if (aviso.ok && aviso.accion == AccionDeFoto.SUBIR) imagenes.update { it - aviso.medicoId }
    }
}
