package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.avisoDeReactivacionPrevia
import com.salud360.core.data.consultorio.avisosDeContraste
import com.salud360.core.data.consultorio.errorDelColor
import com.salud360.core.data.consultorio.estiloTocado
import com.salud360.core.data.repos.AltaCompleta
import com.salud360.core.data.repos.ImagenDelAlta
import com.salud360.core.data.repos.ResultadoDelAlta
import com.salud360.core.model.Id
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Spec 010, cambio del 2026-12-28 (plan §14.6; RF-62 a RF-66b): el formulario «Nuevo consultorio» con ícono y colores, sin
// Compose para poder probarlo. El alta en tres pasos la hace `EdicionDeConsultorios` (en su scope: salir no la corta) y su
// aviso sale por `EstiloDeConsultorios.avisos`, como los del editor; acá se decide qué se puede agregar, qué se pregunta al
// salir y qué pasa con el formulario según el resultado.

const val TEXTO_ALTA_SIN_AGREGAR = "Hay un consultorio nuevo sin agregar. ¿Descartarlo?"

/** Lo que dibuja el formulario del alta. */
data class EstadoDelAlta(
    val nombre: String,
    val direccion: String,
    val telefono: String,
    /** RF-35 de la 007: «El teléfono tiene que tener solo números» si escribió otra cosa. */
    val avisoDelTelefono: String?,
    /** RF-66b: hay un consultorio inactivo con ese nombre y ninguno activo. */
    val avisoDeReactivacionPrevia: String?,
    /** RF-63: arranca en los colores iniciales de la app. */
    val valores: ValoresDelEstilo,
    /** RF-63b: los colores sin el formato válido. */
    val erroresDeColor: Map<CampoDelEstilo, String>,
    val avisosDeContraste: List<String>,
    /** RF-64: el estilo se manda solo si está tocado (normalizado: `2C7B90` es el inicial). */
    val estiloTocado: Boolean,
    val imagen: ImagenElegida?,
    /** RF-64c: un dato escrito, el estilo tocado o una imagen elegida. */
    val tieneAlgoCargado: Boolean,
    /** RF-64b: «Agregando…» (esta alta o una en curso en `EdicionDeConsultorios`). */
    val agregando: Boolean,
    /** Datos válidos con teléfono obligatorio, colores válidos, sin otra alta en curso y con conexión. */
    val puedeAgregar: Boolean,
)

private data class DatosDelAlta(val nombre: String = "", val direccion: String = "", val telefono: String = "")

/**
 * Spec 010 (T19): el formulario del alta. [consultorios] son los de la pestaña (para el aviso de RF-66b), [elegibles] los
 * activos vigentes (el duplicado local de la 007), [agregar] es `EdicionDeConsultorios.agregar` (null con un alta en curso;
 * su segundo parámetro se llama en cuanto el paso 1 sale bien), [abrirConPendiente] es
 * `PanelEstiloConsultorio.abrirConPendiente` (RF-65) y [actualizar] vuelve a traer el catálogo tras un duplicado de turnos
 * (007 RF-37). Mientras se agrega, el formulario no se puede tocar.
 */
class FormularioDeAlta(
    private val scope: CoroutineScope,
    private val consultorios: StateFlow<List<Consultorio>>,
    private val elegibles: suspend () -> List<Consultorio>,
    private val conexion: StateFlow<Boolean>,
    private val agregar: (AltaCompleta, suspend (Consultorio) -> Unit) -> Deferred<ResultadoDelAlta>?,
    private val agregandoExterno: StateFlow<Boolean>,
    private val abrirConPendiente: (Id, ValoresDelEstilo?, ImagenDelAlta?) -> Unit,
    private val avisar: (texto: String, esError: Boolean) -> Unit,
    private val actualizar: suspend () -> Unit = {},
    private val cambiosSinGuardar: CambiosSinGuardar? = null,
) {
    private val datos = MutableStateFlow(DatosDelAlta())
    private val estilo = MutableStateFlow(COLORES_INICIALES_DE_LA_APP)
    private val imagen = MutableStateFlow<ImagenElegida?>(null)

    /** Desde el toque hasta el resultado (incluye el control del duplicado local, antes del pedido). */
    private val agregandoAca = MutableStateFlow(false)

    private val _pregunta = MutableStateFlow<PreguntaDelEstilo?>(null)

    /** RF-64c: la pregunta al salir con el alta a medio cargar. */
    val pregunta: StateFlow<PreguntaDelEstilo?> = _pregunta
    private var alConfirmar: (() -> Unit)? = null

    private val agregando: Flow<Boolean> = combine(agregandoAca, agregandoExterno) { a, b -> a || b }

    val estado: StateFlow<EstadoDelAlta> = combine(
        combine(datos, estilo, imagen, ::Triple),
        consultorios, conexion, agregando,
    ) { (d, v, img), lista, con, ag -> armar(d, v, img, lista, con, ag) }
        .stateIn(scope, SharingStarted.Eagerly, armar(DatosDelAlta(), COLORES_INICIALES_DE_LA_APP, null, consultorios.value, conexion.value, agregandoExterno.value))

    /** El estado con los valores de este momento (sin esperar a que se actualice [estado]). */
    private fun actual(): EstadoDelAlta =
        armar(datos.value, estilo.value, imagen.value, consultorios.value, conexion.value, agregandoAca.value || agregandoExterno.value)

    private val guardia: (() -> Unit) -> Unit = { continuar -> antesDeSalir(continuar) }

    init {
        cambiosSinGuardar?.registrar(CambiosSinGuardar.ALTA, guardia)
    }

    /** Suelta el guardián de [CambiosSinGuardar] (al cerrar el panel). */
    fun soltar() {
        cambiosSinGuardar?.soltar(guardia)
    }

    private fun armar(d: DatosDelAlta, v: ValoresDelEstilo, img: ImagenElegida?, lista: List<Consultorio>, conexion: Boolean, agregando: Boolean): EstadoDelAlta {
        val errores = listOf(
            CampoDelEstilo.COLOR_PRIMARIO to v.primario,
            CampoDelEstilo.COLOR_SECUNDARIO to v.secundario,
            CampoDelEstilo.COLOR_TERCIARIO to v.terciario,
            CampoDelEstilo.COLOR_TITULO to v.titulo,
            CampoDelEstilo.COLOR_SUBTITULO to v.subtitulo,
        ).mapNotNull { (campo, texto) -> errorDelColor(texto)?.let { campo to it } }.toMap()
        val tocado = estiloTocado(v)
        return EstadoDelAlta(
            nombre = d.nombre,
            direccion = d.direccion,
            telefono = d.telefono,
            avisoDelTelefono = avisoDelTelefono(d.telefono),
            avisoDeReactivacionPrevia = avisoDeReactivacionPrevia(d.nombre, lista),
            valores = v,
            erroresDeColor = errores,
            avisosDeContraste = avisosDeContraste(v),
            estiloTocado = tocado,
            imagen = img,
            tieneAlgoCargado = d.nombre.isNotBlank() || d.direccion.isNotBlank() || d.telefono.isNotBlank() || tocado || img != null,
            agregando = agregando,
            puedeAgregar = datosDeConsultorio(d.nombre, d.direccion, d.telefono) != null && errores.isEmpty() && !agregando && conexion,
        )
    }

    // ------------------------------------------------------------------
    // Edición
    // ------------------------------------------------------------------

    /** RF-64b: con un alta en curso, el formulario queda quieto. */
    private fun bloqueado(): Boolean = agregandoAca.value || agregandoExterno.value

    fun cambiarDato(campo: CampoDeDatos, texto: String) {
        if (bloqueado()) return
        datos.value = datos.value.let {
            when (campo) {
                CampoDeDatos.NOMBRE -> it.copy(nombre = texto)
                CampoDeDatos.DIRECCION -> it.copy(direccion = texto)
                CampoDeDatos.TELEFONO -> it.copy(telefono = texto)
            }
        }
    }

    fun cambiarColor(campo: CampoDelEstilo, texto: String) {
        if (bloqueado()) return
        estilo.value = estilo.value.let {
            when (campo) {
                CampoDelEstilo.COLOR_PRIMARIO -> it.copy(primario = texto)
                CampoDelEstilo.COLOR_SECUNDARIO -> it.copy(secundario = texto)
                CampoDelEstilo.COLOR_TERCIARIO -> it.copy(terciario = texto)
                CampoDelEstilo.COLOR_TITULO -> it.copy(titulo = texto)
                CampoDelEstilo.COLOR_SUBTITULO -> it.copy(subtitulo = texto)
                CampoDelEstilo.TIPO_DE_LETRA -> it
            }
        }
    }

    fun cambiarTipoDeLetra(tipo: TipoDeLetra) {
        if (bloqueado()) return
        estilo.value = estilo.value.copy(tipoDeLetra = tipo)
    }

    /** RF-61e: vuelve a los colores iniciales de la app, sin pedir nada a turnos. */
    fun restablecerColores() {
        if (bloqueado()) return
        estilo.value = COLORES_INICIALES_DE_LA_APP
    }

    /** RF-62 (RF-16, RF-17): valida la imagen elegida; una inválida queda a la vista con su motivo y no se manda. */
    fun elegirImagen(nombre: String, bytes: ByteArray, sePudoAbrir: Boolean) {
        if (bloqueado()) return
        imagen.value = imagenElegida(nombre, bytes, sePudoAbrir)
    }

    fun descartarImagen() {
        if (bloqueado()) return
        imagen.value = null
    }

    private fun vaciar() {
        datos.value = DatosDelAlta()
        estilo.value = COLORES_INICIALES_DE_LA_APP
        imagen.value = null
    }

    // ------------------------------------------------------------------
    // Agregar (RF-64 a RF-67)
    // ------------------------------------------------------------------

    /**
     * RF-64: con un activo vigente del mismo nombre avisa sin pedir (la 007); si no, manda el alta en tres pasos. En cuanto el
     * paso 1 sale bien vacía el formulario (sin esperar los pasos 2 y 3) y, al terminar, si falló el estilo o el ícono, abre el
     * editor de ese consultorio con eso (RF-65); si falló el paso 1, conserva todo (RF-67) y, si fue un duplicado de turnos,
     * vuelve a traer el catálogo (007 RF-37). El aviso del resultado lo publica `EdicionDeConsultorios`.
     */
    fun agregar() {
        val e = actual()
        if (!e.puedeAgregar) return
        agregandoAca.value = true
        val alta = AltaCompleta(
            e.nombre, e.direccion, e.telefono, e.valores,
            e.imagen?.takeIf { it.valida }?.let { ImagenDelAlta(it.nombre, it.bytes) },
        )
        scope.launch {
            try {
                duplicadoLocal(alta.nombre, elegibles())?.let {
                    avisar(avisoConsultorioDuplicadoLocal(it.nombre), true)
                    return@launch
                }
                val r = agregar.invoke(alta) { vaciar() }?.await() ?: return@launch
                val c = r.consultorio
                if (c == null) {
                    if (r.duplicado) actualizar()
                    return@launch
                }
                if (r.estiloPendiente != null || r.imagenPendiente != null) abrirConPendiente(c.id, r.estiloPendiente, r.imagenPendiente)
            } finally {
                agregandoAca.value = false
            }
        }
    }

    // ------------------------------------------------------------------
    // Salir con el alta a medio cargar (RF-64c)
    // ------------------------------------------------------------------

    /**
     * RF-64c: si hay algo cargado, pregunta antes de [continuar] (salir de la solapa o de «Administración»). Con un alta en
     * curso no pregunta ni descarta: ya se mandó, y su resultado se avisa igual (RF-64b).
     */
    fun antesDeSalir(continuar: () -> Unit) {
        if (bloqueado() || !actual().tieneAlgoCargado) return continuar()
        alConfirmar = {
            vaciar()
            continuar()
        }
        _pregunta.value = PreguntaDelEstilo(TEXTO_ALTA_SIN_AGREGAR, "Descartar", "Seguir editando")
    }

    /** «Descartar»: vacía el formulario y sigue. */
    fun confirmar() {
        val accion = alConfirmar ?: return
        alConfirmar = null
        _pregunta.value = null
        accion()
    }

    /** «Seguir editando»: no pasa nada. */
    fun cancelar() {
        alConfirmar = null
        _pregunta.value = null
    }
}
