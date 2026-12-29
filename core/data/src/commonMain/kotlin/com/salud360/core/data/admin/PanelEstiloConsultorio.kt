package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.IconoValidado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.avisosDeContraste
import com.salud360.core.data.consultorio.errorDelColor
import com.salud360.core.data.consultorio.esSinIcono
import com.salud360.core.data.consultorio.normalizarColor
import com.salud360.core.data.consultorio.validarIcono
import com.salud360.core.data.consultorio.valoresDelFormulario
import com.salud360.core.data.repos.AccionDeEstilo
import com.salud360.core.data.repos.AvisoDeEstilo
import com.salud360.core.data.repos.estiloGuardado
import com.salud360.core.model.Id
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Spec 010 (plan §6.5): el editor de estilo e ícono de la pestaña «Consultorios», sin Compose para poder probarlo. Los pedidos
// los hace `EstiloDeConsultorios` (en su scope: salir no los corta, RF-15b); acá se decide qué se puede tocar, qué se pregunta
// y qué se muestra. La pantalla (T11) solo dibuja [PanelEstiloConsultorio.estado] y llama a estas funciones.

const val TEXTO_SIN_CONEXION_ESTILO = "Sin conexión: se muestra lo último leído de turnos"
const val TEXTO_INACTIVO_ESTILO = "Inactivo: activalo para cambiar el estilo o el ícono"
const val TEXTO_GUARDANDO = "Guardando…"
const val TEXTO_COPIA_GUARDADA = "copia guardada"
const val TEXTO_ICONO_300 = "Turnos la guarda en 300 × 300: si no es cuadrada, se verá deformada"
const val TEXTO_TIPO_DE_LETRA_SOLO_WEB = "El tipo de letra solo se ve en la web de turnos"

/** Qué se puede mostrar del ícono de un consultorio (RF-1, RF-4, RF-4b, RF-4c). [ruta] es la copia guardada, si hay. */
sealed interface EstadoDelIcono {
    val texto: String?

    data object SinIcono : EstadoDelIcono { override val texto = "Sin ícono" }
    data class Guardado(val ruta: String) : EstadoDelIcono { override val texto: String? = null }
    data class Cargando(val ruta: String?) : EstadoDelIcono { override val texto = "Cargando ícono…" }

    /** RF-4: con [ruta], se muestra la copia marcada con [TEXTO_COPIA_GUARDADA]. */
    data class NoSeCargo(val ruta: String?) : EstadoDelIcono { override val texto = "No se pudo cargar el ícono" }
    data object NoDibujable : EstadoDelIcono { override val texto = "El ícono está en un formato que la app no muestra; subí uno PNG o JPEG" }
}

fun estadoDelIcono(c: Consultorio): EstadoDelIcono = when {
    esSinIcono(c.iconoVersion) -> EstadoDelIcono.SinIcono
    c.iconoEstado == Consultorio.ICONO_GUARDADO && c.iconoRuta != null -> EstadoDelIcono.Guardado(c.iconoRuta!!)
    c.iconoEstado == Consultorio.ICONO_NO_DIBUJABLE -> EstadoDelIcono.NoDibujable
    c.iconoEstado == Consultorio.ICONO_NO_DESCARGADO -> EstadoDelIcono.NoSeCargo(c.iconoRuta)
    else -> EstadoDelIcono.Cargando(c.iconoRuta)
}

/** La imagen elegida y su validación (RF-16, RF-17): [aviso] es el de 300 × 300 o el motivo del rechazo. */
class ImagenElegida(val nombre: String, val bytes: ByteArray, val validado: IconoValidado) {
    val valida: Boolean get() = validado is IconoValidado.Valido
    val aviso: String get() = when (val v = validado) {
        is IconoValidado.Valido -> TEXTO_ICONO_300
        is IconoValidado.Invalido -> v.motivo.texto
    }
}

/** Una confirmación (RF-13, RF-15, RF-20): el texto y los dos botones. */
data class PreguntaDelEstilo(val texto: String, val confirmar: String, val cancelar: String)

/** Todo lo que dibuja el editor del consultorio abierto. */
data class EstadoDelEditor(
    val consultorio: Consultorio,
    val valores: ValoresDelEstilo,
    /** RF-2: «Sin estilo propio (estilo por defecto)». */
    val leyenda: String?,
    /** RF-3: «Turnos no tiene un valor válido para: …». */
    val avisoDeTurnos: String?,
    /** RF-8: los colores escritos que no tienen el formato válido. */
    val erroresDeColor: Map<CampoDelEstilo, String>,
    /** RF-10: los pares con contraste insuficiente (no frenan el guardado). */
    val avisosDeContraste: List<String>,
    val icono: EstadoDelIcono,
    val imagen: ImagenElegida?,
    /** RF-5: con texto, se muestra lo guardado y no se puede cambiar nada. */
    val avisoSinConexion: String?,
    /** RF-6: con texto, el consultorio está inactivo y se ve en solo lectura. */
    val leyendaInactivo: String?,
    /** RF-14: hay un guardado del estilo o del ícono en curso para este consultorio. */
    val guardando: Boolean,
    val puedeEditar: Boolean,
    val puedeGuardar: Boolean,
    val puedeVolverAlDefecto: Boolean,
    val puedeSubir: Boolean,
    val puedeQuitar: Boolean,
    /** RF-15: el estilo es distinto del de turnos o hay una imagen válida elegida sin subir (nunca mientras se guarda). */
    val hayCambiosSinGuardar: Boolean,
)

/**
 * Lo que comparten el editor de estilo, el menú de `MainShell` y `App` (un `single` en memoria):
 * - RF-15: quien sale de «Administración» pregunta antes si hay cambios sin guardar. Un solo guardián a la vez (el editor);
 *   sin guardián, sigue.
 * - RF-15b: [panelEnPantalla] dice quién muestra cada aviso de `EstiloDeConsultorios`: el panel si está en pantalla; si no
 *   (el administrador se fue de «Administración» con un guardado en curso), `App`. Así ninguno sale dos veces.
 */
class CambiosSinGuardar {
    private var guardia: ((() -> Unit) -> Unit)? = null

    /** El panel de administración está en pantalla (lo pone `AdminScreen` mientras se dibuja). */
    val panelEnPantalla = MutableStateFlow(false)

    /** `App` muestra [aviso] solo si el panel no está en pantalla. */
    @Suppress("UNUSED_PARAMETER")
    fun avisoParaLaApp(aviso: AvisoDeEstilo): Boolean = !panelEnPantalla.value

    fun registrar(g: (() -> Unit) -> Unit) { guardia = g }

    fun soltar(g: (() -> Unit) -> Unit) { if (guardia === g) guardia = null }

    /** Corre [continuar] ya, o después de que el administrador confirme «Descartar». */
    fun antesDeSalir(continuar: () -> Unit) {
        guardia?.invoke(continuar) ?: continuar()
    }
}

/**
 * Spec 010 (T9): el editor de estilo e ícono. [filas] son los consultorios de la pestaña (la copia del dispositivo, que cambia
 * con los catálogos y con las respuestas de turnos); [conexion] dice si hay conexión con turnos (RF-5); [avisos] son los
 * resultados de `EstiloDeConsultorios`, que se muestran con [avisar] aunque el editor ya esté en otro consultorio (RF-15b).
 */
class PanelEstiloConsultorio(
    private val scope: CoroutineScope,
    private val filas: StateFlow<List<Consultorio>>,
    private val conexion: StateFlow<Boolean>,
    avisos: Flow<AvisoDeEstilo>,
    private val guardarEstilo: (Id, ValoresDelEstilo?) -> Deferred<AvisoDeEstilo>,
    private val subirIcono: (Id, String, ByteArray) -> Deferred<AvisoDeEstilo>,
    private val quitarIcono: (Id) -> Deferred<AvisoDeEstilo>,
    private val avisar: (texto: String, esError: Boolean) -> Unit,
    private val cambiosSinGuardar: CambiosSinGuardar? = null,
) {
    private val abierto = MutableStateFlow<Id?>(null)
    private val edicion = MutableStateFlow<ValoresDelEstilo?>(null)
    private val imagen = MutableStateFlow<ImagenElegida?>(null)

    private val _enCurso = MutableStateFlow<Set<Id>>(emptySet())

    /** RF-14: los consultorios con un guardado o una subida en curso. */
    val enCurso: StateFlow<Set<Id>> = _enCurso

    private val _pregunta = MutableStateFlow<PreguntaDelEstilo?>(null)
    val pregunta: StateFlow<PreguntaDelEstilo?> = _pregunta
    private var alConfirmar: (() -> Unit)? = null

    /** Lo que se mandó a guardar por consultorio: con el ok, el editor vuelve a lo guardado si no se tocó otra cosa. */
    private val enviado = mutableMapOf<Id, ValoresDelEstilo?>()

    /** El editor del consultorio abierto, o null (ninguno abierto, o ya no está en la lista). */
    val estado: StateFlow<EstadoDelEditor?> = combine(
        combine(filas, conexion, _enCurso, ::Triple),
        combine(abierto, edicion, imagen, ::Triple),
    ) { (f, con, curso), (id, ed, img) -> armar(f, con, curso, id, ed, img) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val guardia: (() -> Unit) -> Unit = { continuar -> antesDe(continuar) }

    init {
        cambiosSinGuardar?.registrar(guardia)
        scope.launch { avisos.collect { alRecibir(it) } }
    }

    /** Suelta el guardián de [CambiosSinGuardar] (al cerrar el panel). */
    fun soltar() {
        cambiosSinGuardar?.soltar(guardia)
    }

    private fun actual(): EstadoDelEditor? = armar(filas.value, conexion.value, _enCurso.value, abierto.value, edicion.value, imagen.value)

    private fun armar(
        filas: List<Consultorio>, conexion: Boolean, enCurso: Set<Id>, id: Id?, edicion: ValoresDelEstilo?, imagen: ImagenElegida?,
    ): EstadoDelEditor? {
        val c = filas.firstOrNull { it.id == id } ?: return null
        val formulario = valoresDelFormulario(c.estiloGuardado())
        val valores = edicion ?: formulario.valores
        val errores = colores(valores).mapNotNull { (campo, texto) -> errorDelColor(texto)?.let { campo to it } }.toMap()
        val guardando = c.id in enCurso
        val icono = estadoDelIcono(c)
        val puedeEditar = c.activo && conexion && !guardando
        val cambioDeEstilo = edicion != null && !mismos(edicion, formulario.valores)
        return EstadoDelEditor(
            consultorio = c,
            valores = valores,
            leyenda = formulario.leyenda,
            avisoDeTurnos = formulario.aviso,
            erroresDeColor = errores,
            avisosDeContraste = avisosDeContraste(valores),
            icono = icono,
            imagen = imagen,
            avisoSinConexion = if (conexion) null else TEXTO_SIN_CONEXION_ESTILO,
            leyendaInactivo = if (c.activo) null else TEXTO_INACTIVO_ESTILO,
            guardando = guardando,
            puedeEditar = puedeEditar,
            puedeGuardar = puedeEditar && errores.isEmpty(),
            puedeVolverAlDefecto = puedeEditar,
            puedeSubir = puedeEditar && imagen?.valida == true,
            puedeQuitar = puedeEditar && icono != EstadoDelIcono.SinIcono,
            hayCambiosSinGuardar = !guardando && (cambioDeEstilo || imagen?.valida == true),
        )
    }

    private fun colores(v: ValoresDelEstilo) = listOf(
        CampoDelEstilo.COLOR_PRIMARIO to v.primario,
        CampoDelEstilo.COLOR_SECUNDARIO to v.secundario,
        CampoDelEstilo.COLOR_TERCIARIO to v.terciario,
        CampoDelEstilo.COLOR_TITULO to v.titulo,
        CampoDelEstilo.COLOR_SUBTITULO to v.subtitulo,
    )

    /** Iguales si coinciden los colores normalizados (o el texto, si no es válido) y el tipo de letra. */
    private fun mismos(a: ValoresDelEstilo, b: ValoresDelEstilo): Boolean =
        a.tipoDeLetra == b.tipoDeLetra && colores(a).zip(colores(b)).all { (x, y) -> (normalizarColor(x.second) ?: x.second) == (normalizarColor(y.second) ?: y.second) }

    // ------------------------------------------------------------------
    // Navegación y cambios sin guardar (RF-15)
    // ------------------------------------------------------------------

    /** RF-15: si hay cambios sin guardar, pregunta antes de [accion] (actualizar, cambiar de consultorio o salir). */
    fun antesDe(accion: () -> Unit) {
        val e = actual()
        if (e == null || !e.hayCambiosSinGuardar) {
            accion()
            return
        }
        preguntar(PreguntaDelEstilo("Hay cambios sin guardar en «${e.consultorio.nombre}». ¿Descartarlos?", "Descartar", "Seguir editando")) {
            edicion.value = null
            imagen.value = null
            accion()
        }
    }

    /** Abre el editor de [id] (con la pregunta de RF-15 si el abierto tiene cambios). */
    fun abrir(id: Id) {
        if (abierto.value == id) return
        antesDe {
            abierto.value = id
            edicion.value = null
            imagen.value = null
        }
    }

    /** Cierra el editor sin preguntar (lo que esté en curso sigue y avisa igual: RF-15b). */
    fun cerrar() {
        abierto.value = null
        edicion.value = null
        imagen.value = null
        _pregunta.value = null
        alConfirmar = null
    }

    private fun preguntar(p: PreguntaDelEstilo, siConfirma: () -> Unit) {
        alConfirmar = siConfirma
        _pregunta.value = p
    }

    /** El botón principal de la pregunta: recién ahí se hace lo pedido. */
    fun confirmar() {
        val accion = alConfirmar ?: return
        alConfirmar = null
        _pregunta.value = null
        accion()
    }

    /** «Cancelar» o «Seguir editando»: no pasa nada. */
    fun cancelar() {
        alConfirmar = null
        _pregunta.value = null
    }

    // ------------------------------------------------------------------
    // Edición (RF-7, RF-8, RF-16, RF-17)
    // ------------------------------------------------------------------

    private fun editable(): EstadoDelEditor? = actual()?.takeIf { it.consultorio.activo }

    fun cambiarColor(campo: CampoDelEstilo, texto: String) {
        val e = editable() ?: return
        val v = edicion.value ?: e.valores
        edicion.value = when (campo) {
            CampoDelEstilo.COLOR_PRIMARIO -> v.copy(primario = texto)
            CampoDelEstilo.COLOR_SECUNDARIO -> v.copy(secundario = texto)
            CampoDelEstilo.COLOR_TERCIARIO -> v.copy(terciario = texto)
            CampoDelEstilo.COLOR_TITULO -> v.copy(titulo = texto)
            CampoDelEstilo.COLOR_SUBTITULO -> v.copy(subtitulo = texto)
            CampoDelEstilo.TIPO_DE_LETRA -> v
        }
    }

    fun cambiarTipoDeLetra(tipo: TipoDeLetra) {
        val e = editable() ?: return
        edicion.value = (edicion.value ?: e.valores).copy(tipoDeLetra = tipo)
    }

    /**
     * RF-16, RF-17: valida la imagen elegida (no la manda). [sePudoAbrir] es si la plataforma pudo decodificarla
     * (`decodificarImagenUi`): una cabecera PNG o JPEG sana con el contenido roto no es una imagen válida («se puede abrir como
     * imagen», Definiciones) y queda rechazada como dañada. Los demás motivos (tamaño, tipo, medidas) van antes, como en turnos.
     */
    fun elegirImagen(nombre: String, bytes: ByteArray, sePudoAbrir: Boolean) {
        editable() ?: return
        val validado = validarIcono(bytes).let {
            if (it is IconoValidado.Valido && !sePudoAbrir) IconoValidado.Invalido(MotivoDeIcono.DANADA) else it
        }
        imagen.value = ImagenElegida(nombre, bytes, validado)
    }

    fun descartarImagen() {
        imagen.value = null
    }

    // ------------------------------------------------------------------
    // Pedidos a turnos (RF-11, RF-13, RF-14, RF-18 a RF-21)
    // ------------------------------------------------------------------

    /** RF-11: manda los seis valores (también si el estilo estaba a medias y no se tocó, RF-3). */
    fun guardar() {
        val e = actual()?.takeIf { it.puedeGuardar } ?: return
        enviado[e.consultorio.id] = e.valores
        lanzar(e.consultorio.id) { guardarEstilo(e.consultorio.id, e.valores) }
    }

    /** RF-13: pregunta y, con la confirmación, deja el consultorio sin estilo propio. */
    fun pedirVolverAlDefecto() {
        val e = actual()?.takeIf { it.puedeVolverAlDefecto } ?: return
        val id = e.consultorio.id
        preguntar(
            PreguntaDelEstilo(
                "¿Volver «${e.consultorio.nombre}» al estilo por defecto? Se borran sus colores y su tipo de letra en turnos; el ícono no cambia.",
                "Volver al estilo por defecto", "Cancelar",
            ),
        ) {
            if (id !in _enCurso.value) {
                enviado[id] = null
                lanzar(id) { guardarEstilo(id, null) }
            }
        }
    }

    /** RF-16, RF-21: solo con una imagen válida elegida. */
    fun subirIcono() {
        val e = actual()?.takeIf { it.puedeSubir } ?: return
        val img = e.imagen ?: return
        lanzar(e.consultorio.id) { subirIcono(e.consultorio.id, img.nombre, img.bytes) }
    }

    /** RF-20: pregunta y, con la confirmación, pide a turnos que vuelva a la imagen por defecto. */
    fun pedirQuitarIcono() {
        val e = actual()?.takeIf { it.puedeQuitar } ?: return
        val id = e.consultorio.id
        preguntar(
            PreguntaDelEstilo("¿Quitar el ícono de «${e.consultorio.nombre}»? Va a quedar sin ícono en la web de turnos y en la app.", "Quitar ícono", "Cancelar"),
        ) {
            if (id !in _enCurso.value) lanzar(id) { quitarIcono(id) }
        }
    }

    private fun lanzar(id: Id, pedido: () -> Deferred<AvisoDeEstilo>) {
        if (id in _enCurso.value) return
        _enCurso.update { it + id }
        val respuesta = pedido()
        scope.launch {
            try {
                respuesta.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // El resultado (también un error) llega por los avisos.
            } finally {
                _enCurso.update { it - id }
            }
        }
    }

    /** El resultado de un pedido: se muestra siempre, acá o en `App` (RF-15b); si es del abierto y salió, el editor vuelve a lo guardado. */
    private fun alRecibir(aviso: AvisoDeEstilo) {
        // Con el panel fuera de pantalla lo muestra `App` (T11): no sale dos veces.
        if (cambiosSinGuardar == null || !cambiosSinGuardar.avisoParaLaApp(aviso)) avisar(aviso.texto, !aviso.ok)
        if (!aviso.ok || aviso.consultorioId != abierto.value) return
        when (aviso.accion) {
            AccionDeEstilo.GUARDAR_ESTILO, AccionDeEstilo.VOLVER_AL_DEFECTO -> {
                val mandado = enviado.remove(aviso.consultorioId)
                val ed = edicion.value
                if (ed == null || aviso.accion == AccionDeEstilo.VOLVER_AL_DEFECTO || (mandado != null && mismos(ed, mandado))) edicion.value = null
            }
            AccionDeEstilo.SUBIR_ICONO -> imagen.value = null
            AccionDeEstilo.QUITAR_ICONO -> Unit
        }
    }
}
