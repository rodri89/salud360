package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.consultorio.IconoValidado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.avisosDeContraste
import com.salud360.core.data.consultorio.errorDelColor
import com.salud360.core.data.consultorio.esSinIcono
import com.salud360.core.data.consultorio.leyendasDeDatos
import com.salud360.core.data.consultorio.mismosDatos
import com.salud360.core.data.consultorio.normalizarColor
import com.salud360.core.data.consultorio.normalizarDatos
import com.salud360.core.data.consultorio.telefonoParaMostrar
import com.salud360.core.data.consultorio.validarDatosAlEditar
import com.salud360.core.data.consultorio.validarIcono
import com.salud360.core.data.consultorio.valoresDelFormulario
import com.salud360.core.data.repos.AccionDeEstilo
import com.salud360.core.data.repos.AvisoDeEstilo
import com.salud360.core.data.repos.ImagenDelAlta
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

// Spec 010 (plan §6.5 y §14.6): el editor del consultorio de la pestaña «Consultorios» (datos, estilo e ícono), sin Compose
// para poder probarlo. Los pedidos los hacen `EstiloDeConsultorios` y `EdicionDeConsultorios` (en su scope: salir no los
// corta, RF-15b); acá se decide qué se puede tocar, qué se pregunta y qué se muestra. La pantalla solo dibuja
// [PanelEstiloConsultorio.estado] y llama a estas funciones.

const val TEXTO_SIN_CONEXION_ESTILO = "Sin conexión: se muestra lo último leído de turnos"
const val TEXTO_INACTIVO_ESTILO = "Inactivo: activalo para cambiar sus datos, el estilo o el ícono"
const val TEXTO_GUARDANDO = "Guardando…"
const val TEXTO_COPIA_GUARDADA = "copia guardada"
const val TEXTO_ICONO_300 = "Turnos la guarda en 300 × 300: si no es cuadrada, se verá deformada"
const val TEXTO_TIPO_DE_LETRA_SOLO_WEB = "El tipo de letra solo se ve en la web de turnos"

/** RF-56c: el consultorio tiene un guardado en curso y no se puede activar ni desactivar hasta que termine. */
fun avisoEsperarElGuardado(nombre: String) = "Esperá a que termine de guardarse «$nombre» para activarlo o desactivarlo"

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

/**
 * RF-16, RF-17: valida la imagen elegida (no la manda). [sePudoAbrir] es si la plataforma pudo decodificarla
 * (`decodificarImagenUi`): una cabecera PNG o JPEG sana con el contenido roto no es una imagen válida («se puede abrir como
 * imagen», Definiciones) y queda rechazada como dañada. Los demás motivos (tamaño, tipo, medidas) van antes, como en turnos.
 * Lo usan el editor y el alta (RF-62).
 */
fun imagenElegida(nombre: String, bytes: ByteArray, sePudoAbrir: Boolean): ImagenElegida {
    val validado = validarIcono(bytes).let {
        if (it is IconoValidado.Valido && !sePudoAbrir) IconoValidado.Invalido(MotivoDeIcono.DANADA) else it
    }
    return ImagenElegida(nombre, bytes, validado)
}

/** Una confirmación (RF-13, RF-15, RF-20): el texto y los dos botones. */
data class PreguntaDelEstilo(val texto: String, val confirmar: String, val cancelar: String)

/** Lo escrito en la parte de datos, tal cual (se normaliza al comparar y al mandar). */
data class DatosEnEdicion(val nombre: String, val direccion: String, val telefono: String)

/** Todo lo que dibuja el editor del consultorio abierto. */
data class EstadoDelEditor(
    val consultorio: Consultorio,
    /** RF-56, RF-56b: «Editar «<nombre>»» o, si está inactivo, «Ver «<nombre>»». */
    val titulo: String,
    /** RF-56b: inactivo, todo en solo lectura. */
    val soloLectura: Boolean,
    /** RF-57: los datos en edición, o los de turnos (el teléfono `0` se muestra vacío). */
    val nombre: String,
    val direccion: String,
    val telefono: String,
    /** RF-57 y RF-59: lo escrito que no vale, o el campo que marcó turnos al rechazar. */
    val erroresDeDatos: Map<CampoDeDatos, String>,
    /** RF-61b: las leyendas de nombre o dirección cambiados y de «Sin teléfono» (dejan guardar igual). */
    val leyendasDeDatos: List<String>,
    val puedeEditarDatos: Boolean,
    /** RF-57b: hay cambios en los datos normalizados y son válidos. */
    val puedeGuardarDatos: Boolean,
    /** RF-61: el guardado en curso es el de los datos. */
    val guardandoDatos: Boolean,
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
    /** RF-14, RF-61: hay un guardado de los datos, del estilo o del ícono (o los pasos 2 y 3 de un alta) en curso. */
    val guardando: Boolean,
    val puedeEditar: Boolean,
    val puedeGuardar: Boolean,
    val puedeVolverAlDefecto: Boolean,
    val puedeSubir: Boolean,
    val puedeQuitar: Boolean,
    /**
     * RF-15, RF-61: los datos o el estilo son distintos de los de turnos, o hay una imagen válida elegida sin subir (nunca
     * mientras se guarda).
     */
    val hayCambiosSinGuardar: Boolean,
)

/**
 * Lo que comparten el editor, el formulario del alta, el menú de `MainShell` y `App` (un `single` en memoria):
 * - RF-15, RF-64c: quien sale de «Administración» pregunta antes si hay cambios sin guardar. Hay un guardián por tipo
 *   ([EDITOR] y [ALTA]; uno nuevo del mismo tipo reemplaza al anterior) y se pregunta en ese orden por cada uno que tenga
 *   algo: con «Descartar» en uno sigue con el próximo, y recién al final sale. Sin guardianes, sigue.
 * - RF-15b: [panelEnPantalla] dice quién muestra cada aviso de `EstiloDeConsultorios`: el panel si está en pantalla; si no
 *   (el administrador se fue de «Administración» con un guardado en curso), `App`. Así ninguno sale dos veces.
 */
class CambiosSinGuardar {
    private val guardias = mutableMapOf<String, (() -> Unit) -> Unit>()

    /** El panel de administración está en pantalla (lo pone `AdminScreen` mientras se dibuja). */
    val panelEnPantalla = MutableStateFlow(false)

    /** `App` muestra [aviso] solo si el panel no está en pantalla. */
    @Suppress("UNUSED_PARAMETER")
    fun avisoParaLaApp(aviso: AvisoDeEstilo): Boolean = !panelEnPantalla.value

    fun registrar(tipo: String, g: (() -> Unit) -> Unit) { guardias[tipo] = g }

    fun soltar(g: (() -> Unit) -> Unit) { guardias.entries.removeAll { it.value === g } }

    /** Corre [continuar] ya, o después de que el administrador confirme «Descartar» en cada guardián que pregunte. */
    fun antesDeSalir(continuar: () -> Unit) {
        val lista = ORDEN.mapNotNull { guardias[it] }
        fun desde(i: Int) {
            if (i == lista.size) continuar() else lista[i] { desde(i + 1) }
        }
        desde(0)
    }

    companion object {
        const val EDITOR = "editor"
        const val ALTA = "alta"
        private val ORDEN = listOf(EDITOR, ALTA)
    }
}

/**
 * Spec 010 (T9; T18): el editor del consultorio completo, datos, estilo e ícono (conserva el nombre de cuando solo editaba el
 * estilo, para no romper el cableado). [filas] son los consultorios de la pestaña (la copia del dispositivo, que cambia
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
    /** T18 (RF-57): `EdicionDeConsultorios.guardarDatos`. */
    private val guardarDatos: (Id, DatosNormalizados) -> Deferred<AvisoDeEstilo>,
    private val avisar: (texto: String, esError: Boolean) -> Unit,
    private val cambiosSinGuardar: CambiosSinGuardar? = null,
    /** `EdicionDeConsultorios.enCurso`: también los pasos 2 y 3 de un alta (RF-64b), que no pasan por este panel. */
    private val enCursoExterno: StateFlow<Set<Id>> = MutableStateFlow(emptySet()),
) {
    private val abierto = MutableStateFlow<Id?>(null)
    private val edicion = MutableStateFlow<ValoresDelEstilo?>(null)
    private val imagen = MutableStateFlow<ImagenElegida?>(null)
    private val datos = MutableStateFlow<DatosEnEdicion?>(null)

    /** RF-59: el campo que marcó turnos en el último rechazo de los datos, hasta que se lo cambia. */
    private val errorDeTurnos = MutableStateFlow<Pair<CampoDeDatos, String>?>(null)

    /** Los pedidos de este panel en curso, con su acción. */
    private val pedidos = MutableStateFlow<Map<Id, AccionDeEstilo>>(emptyMap())

    /** RF-14, RF-64b: los consultorios con un guardado, una subida o los pasos 2 y 3 de un alta en curso («Guardando…»). */
    val enCurso: StateFlow<Set<Id>> = combine(pedidos, enCursoExterno) { p, e -> p.keys + e }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _pregunta = MutableStateFlow<PreguntaDelEstilo?>(null)
    val pregunta: StateFlow<PreguntaDelEstilo?> = _pregunta
    private var alConfirmar: (() -> Unit)? = null

    /** Lo que se mandó a guardar por consultorio: con el ok, el editor vuelve a lo guardado si no se tocó otra cosa. */
    private val enviado = mutableMapOf<Id, ValoresDelEstilo?>()
    private val datosEnviados = mutableMapOf<Id, DatosNormalizados>()

    /** El editor del consultorio abierto, o null (ninguno abierto, o ya no está en la lista). */
    val estado: StateFlow<EstadoDelEditor?> = combine(
        combine(filas, conexion, pedidos, enCursoExterno) { f, con, p, e -> Entorno(f, con, p, e) },
        combine(abierto, edicion, imagen, datos, errorDeTurnos) { id, ed, img, d, err -> Edicion(id, ed, img, d, err) },
    ) { entorno, ed -> armar(entorno, ed) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private class Entorno(val filas: List<Consultorio>, val conexion: Boolean, val pedidos: Map<Id, AccionDeEstilo>, val externo: Set<Id>)

    private class Edicion(
        val id: Id?, val estilo: ValoresDelEstilo?, val imagen: ImagenElegida?, val datos: DatosEnEdicion?, val errorDeTurnos: Pair<CampoDeDatos, String>?,
    )

    private val guardia: (() -> Unit) -> Unit = { continuar -> antesDe(continuar) }

    init {
        cambiosSinGuardar?.registrar(CambiosSinGuardar.EDITOR, guardia)
        scope.launch { avisos.collect { alRecibir(it) } }
    }

    /** Suelta el guardián de [CambiosSinGuardar] (al cerrar el panel). */
    fun soltar() {
        cambiosSinGuardar?.soltar(guardia)
    }

    private fun actual(): EstadoDelEditor? = armar(
        Entorno(filas.value, conexion.value, pedidos.value, enCursoExterno.value),
        Edicion(abierto.value, edicion.value, imagen.value, datos.value, errorDeTurnos.value),
    )

    private fun enCurso(id: Id): Boolean = id in pedidos.value || id in enCursoExterno.value

    private fun armar(entorno: Entorno, ed: Edicion): EstadoDelEditor? {
        val c = entorno.filas.firstOrNull { it.id == ed.id } ?: return null
        val conexion = entorno.conexion
        val edicion = ed.estilo
        val imagen = ed.imagen
        val formulario = valoresDelFormulario(c.estiloGuardado())
        val valores = edicion ?: formulario.valores
        val errores = colores(valores).mapNotNull { (campo, texto) -> errorDelColor(texto)?.let { campo to it } }.toMap()
        val guardando = c.id in entorno.pedidos || c.id in entorno.externo
        val icono = estadoDelIcono(c)
        val puedeEditar = c.activo && conexion && !guardando
        val cambioDeEstilo = edicion != null && !mismos(edicion, formulario.valores)
        // Los datos: lo escrito o lo de turnos; se comparan y se validan normalizados (RF-57, RF-57b).
        val escritos = ed.datos ?: DatosEnEdicion(c.nombre, c.direccion, telefonoParaMostrar(c.telefono))
        val validados = validarDatosAlEditar(escritos.nombre, escritos.direccion, escritos.telefono)
        val cambioDeDatos = ed.datos != null && !mismosDatos(normalizarDatos(escritos.nombre, escritos.direccion, escritos.telefono), c)
        val erroresDeDatos = if (ed.datos == null) emptyMap() else buildMap {
            ed.errorDeTurnos?.let { (campo, texto) -> put(campo, texto) }
            putAll(validados.errores)
        }
        val editableSinConexion = c.activo && conexion
        return EstadoDelEditor(
            consultorio = c,
            titulo = if (c.activo) "Editar «${c.nombre}»" else "Ver «${c.nombre}»",
            soloLectura = !c.activo,
            nombre = escritos.nombre,
            direccion = escritos.direccion,
            telefono = escritos.telefono,
            erroresDeDatos = erroresDeDatos,
            leyendasDeDatos = if (editableSinConexion) leyendasDeDatos(escritos.nombre, escritos.direccion, escritos.telefono, c) else emptyList(),
            puedeEditarDatos = puedeEditar,
            puedeGuardarDatos = puedeEditar && validados.datos != null && cambioDeDatos,
            guardandoDatos = entorno.pedidos[c.id] == AccionDeEstilo.GUARDAR_DATOS,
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
            hayCambiosSinGuardar = !guardando && (cambioDeEstilo || imagen?.valida == true || cambioDeDatos),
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
            vaciar()
            accion()
        }
    }

    private fun vaciar() {
        edicion.value = null
        imagen.value = null
        datos.value = null
        errorDeTurnos.value = null
    }

    /** Abre el editor de [id] (con la pregunta de RF-15 si el abierto tiene cambios). */
    fun abrir(id: Id) {
        if (abierto.value == id) return
        antesDe {
            abierto.value = id
            vaciar()
        }
    }

    /**
     * RF-65: abre el editor del consultorio recién agregado con lo que falló en los pasos 2 y 3 del alta como cambio sin
     * guardar, para reintentar con «Guardar estilo» o «Subir ícono». La imagen ya se validó al elegirla en el alta.
     */
    fun abrirConPendiente(id: Id, estilo: ValoresDelEstilo?, imagen: ImagenDelAlta?) {
        antesDe {
            abierto.value = id
            vaciar()
            edicion.value = estilo
            this.imagen.value = imagen?.let { ImagenElegida(it.nombre, it.bytes, validarIcono(it.bytes)) }
        }
    }

    /**
     * RF-56c: antes de activar o desactivar [id]. Con un guardado en curso de ese consultorio devuelve false y no sigue; si es
     * el abierto y tiene cambios sin guardar, pregunta como RF-15 y sigue (con la confirmación de la 007) solo con «Descartar».
     * Con la respuesta de turnos, el editor pasa solo a «Ver» o «Editar» (lo dice la fila).
     */
    fun antesDeCambiarActivo(id: Id, seguir: () -> Unit): Boolean {
        if (enCurso(id)) return false
        if (abierto.value == id) antesDe(seguir) else seguir()
        return true
    }

    /** Cierra el editor sin preguntar (lo que esté en curso sigue y avisa igual: RF-15b). */
    fun cerrar() {
        abierto.value = null
        vaciar()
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

    /** RF-16, RF-17: valida la imagen elegida (no la manda); ver [imagenElegida]. */
    fun elegirImagen(nombre: String, bytes: ByteArray, sePudoAbrir: Boolean) {
        editable() ?: return
        imagen.value = imagenElegida(nombre, bytes, sePudoAbrir)
    }

    fun descartarImagen() {
        imagen.value = null
    }

    /** RF-57, RF-61: cambia lo escrito en un dato (sin conexión, inactivo o guardando, no se puede). */
    fun cambiarDatos(campo: CampoDeDatos, texto: String) {
        val e = actual()?.takeIf { it.puedeEditarDatos } ?: return
        val d = datos.value ?: DatosEnEdicion(e.nombre, e.direccion, e.telefono)
        datos.value = when (campo) {
            CampoDeDatos.NOMBRE -> d.copy(nombre = texto)
            CampoDeDatos.DIRECCION -> d.copy(direccion = texto)
            CampoDeDatos.TELEFONO -> d.copy(telefono = texto)
        }
        if (errorDeTurnos.value?.first == campo) errorDeTurnos.value = null
    }

    /** RF-61e: vuelve a poner los colores iniciales de la app en los campos, sin pedir nada a turnos. */
    fun restablecerColores() {
        editable() ?: return
        edicion.value = COLORES_INICIALES_DE_LA_APP
    }

    // ------------------------------------------------------------------
    // Pedidos a turnos (RF-11, RF-13, RF-14, RF-18 a RF-21)
    // ------------------------------------------------------------------

    /** RF-57: manda los tres datos normalizados; la copia cambia recién con la respuesta. */
    fun guardarDatos() {
        val e = actual()?.takeIf { it.puedeGuardarDatos } ?: return
        val d = validarDatosAlEditar(e.nombre, e.direccion, e.telefono).datos ?: return
        val id = e.consultorio.id
        errorDeTurnos.value = null
        datosEnviados[id] = d
        lanzar(id, AccionDeEstilo.GUARDAR_DATOS) { guardarDatos(id, d) }
    }

    /** RF-11: manda los seis valores (también si el estilo estaba a medias y no se tocó, RF-3). */
    fun guardar() {
        val e = actual()?.takeIf { it.puedeGuardar } ?: return
        enviado[e.consultorio.id] = e.valores
        lanzar(e.consultorio.id, AccionDeEstilo.GUARDAR_ESTILO) { guardarEstilo(e.consultorio.id, e.valores) }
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
            if (!enCurso(id)) {
                enviado[id] = null
                lanzar(id, AccionDeEstilo.VOLVER_AL_DEFECTO) { guardarEstilo(id, null) }
            }
        }
    }

    /** RF-16, RF-21: solo con una imagen válida elegida. */
    fun subirIcono() {
        val e = actual()?.takeIf { it.puedeSubir } ?: return
        val img = e.imagen ?: return
        lanzar(e.consultorio.id, AccionDeEstilo.SUBIR_ICONO) { subirIcono(e.consultorio.id, img.nombre, img.bytes) }
    }

    /** RF-20: pregunta y, con la confirmación, pide a turnos que vuelva a la imagen por defecto. */
    fun pedirQuitarIcono() {
        val e = actual()?.takeIf { it.puedeQuitar } ?: return
        val id = e.consultorio.id
        preguntar(
            PreguntaDelEstilo("¿Quitar el ícono de «${e.consultorio.nombre}»? Va a quedar sin ícono en la web de turnos y en la app.", "Quitar ícono", "Cancelar"),
        ) {
            if (!enCurso(id)) lanzar(id, AccionDeEstilo.QUITAR_ICONO) { quitarIcono(id) }
        }
    }

    private fun lanzar(id: Id, accion: AccionDeEstilo, pedido: () -> Deferred<AvisoDeEstilo>) {
        if (enCurso(id)) return
        pedidos.update { it + (id to accion) }
        val respuesta = pedido()
        scope.launch {
            try {
                respuesta.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // El resultado (también un error) llega por los avisos.
            } finally {
                pedidos.update { it - id }
            }
        }
    }

    /** El resultado de un pedido: se muestra siempre, acá o en `App` (RF-15b); si es del abierto y salió, el editor vuelve a lo guardado. */
    private fun alRecibir(aviso: AvisoDeEstilo) {
        // Con el panel fuera de pantalla lo muestra `App` (T11): no sale dos veces.
        if (cambiosSinGuardar == null || !cambiosSinGuardar.avisoParaLaApp(aviso)) avisar(aviso.texto, !aviso.ok)
        val datosMandados = if (aviso.accion == AccionDeEstilo.GUARDAR_DATOS) datosEnviados.remove(aviso.consultorioId) else null
        if (aviso.consultorioId != abierto.value) return
        if (!aviso.ok) {
            // RF-59: conserva lo escrito y marca el campo que dijo turnos.
            if (aviso.accion == AccionDeEstilo.GUARDAR_DATOS) errorDeTurnos.value = aviso.campoDeDatos?.let { it to aviso.texto }
            return
        }
        when (aviso.accion) {
            AccionDeEstilo.GUARDAR_ESTILO, AccionDeEstilo.VOLVER_AL_DEFECTO -> {
                val mandado = enviado.remove(aviso.consultorioId)
                val ed = edicion.value
                if (ed == null || aviso.accion == AccionDeEstilo.VOLVER_AL_DEFECTO || (mandado != null && mismos(ed, mandado))) edicion.value = null
            }
            AccionDeEstilo.SUBIR_ICONO -> imagen.value = null
            // Con lo que devolvió turnos, el editor vuelve a mostrarlo si no se escribió otra cosa mientras tanto.
            AccionDeEstilo.GUARDAR_DATOS -> {
                val d = datos.value
                if (d == null || normalizarDatos(d.nombre, d.direccion, d.telefono) == datosMandados) datos.value = null
            }
            // El alta la maneja `FormularioDeAlta` (T19), que abre el editor con lo pendiente.
            AccionDeEstilo.QUITAR_ICONO, AccionDeEstilo.ALTA -> Unit
        }
    }
}
