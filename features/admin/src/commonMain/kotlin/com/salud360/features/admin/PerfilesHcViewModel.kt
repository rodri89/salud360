package com.salud360.features.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.hcgeneral.ErrorPerfil
import com.salud360.core.data.hcgeneral.ErroresPorCampo
import com.salud360.core.data.hcgeneral.MedicoAsignable
import com.salud360.core.data.hcgeneral.ReglasPerfil
import com.salud360.core.data.hcgeneral.SeccionCatalogoAdmin
import com.salud360.core.data.hcgeneral.agregarPestania
import com.salud360.core.data.hcgeneral.agregarSeccion
import com.salud360.core.data.hcgeneral.catalogoParaAdmin
import com.salud360.core.data.hcgeneral.historiasConPerfiles
import com.salud360.core.data.hcgeneral.historiasDelSelector
import com.salud360.core.data.hcgeneral.duplicarPerfil
import com.salud360.core.data.hcgeneral.marcarTipo
import com.salud360.core.data.hcgeneral.medicosParaAsignar
import com.salud360.core.data.hcgeneral.moverPestania
import com.salud360.core.data.hcgeneral.moverSeccion
import com.salud360.core.data.hcgeneral.moverSeccionAPestania
import com.salud360.core.data.hcgeneral.nombreDeHcEnMensajes
import com.salud360.core.data.hcgeneral.quitarPestania
import com.salud360.core.data.hcgeneral.quitarSeccion
import com.salud360.core.data.hcgeneral.reglasDePerfil
import com.salud360.core.data.hcgeneral.renombrarPestania
import com.salud360.core.data.hcgeneral.renombrarSeccion
import com.salud360.core.data.hcgeneral.seccionesParaAgregar
import com.salud360.core.data.hcgeneral.ubicarErrores
import com.salud360.core.data.hcgeneral.validarPerfil
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.AdminRepository
import com.salud360.core.data.repos.PerfilesHcRepos
import com.salud360.core.data.repos.PerfilesHcRepository
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.especialidad.AsignacionPerfil
import com.salud360.core.model.especialidad.CatalogosHc
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.ResumenPerfil
import com.salud360.core.model.especialidad.SeccionCatalogoRemota
import com.salud360.core.model.especialidad.TipoConsultaHc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lo de una historia clínica en el panel (spec 106): su catálogo, sus perfiles y sus asignaciones, todo de su propia API.
 * [mensaje] y [sinConexion] son de esa HC: un fallo de odontología no deja a clínica sin conexión.
 */
data class PerfilesDeHc(
    val codigo: String,
    val perfiles: List<ResumenPerfil> = emptyList(),
    val catalogo: List<SeccionCatalogoAdmin> = emptyList(),
    val asignaciones: List<AsignacionPerfil> = emptyList(),
    /** Resultado de la última acción o motivo del último fallo, tal como lo manda la API (RF-13). */
    val mensaje: String? = null,
    /** El último pedido falló por falta de conexión (o el entorno no tiene esa HC): no se puede tocar nada hasta reintentar (RF-14). */
    val sinConexion: Boolean = false,
) {
    /** «historia clínica general» / «historia clínica de odontología», para los avisos. */
    val nombre: String get() = nombreDeHcEnMensajes(codigo)
    val reglas: ReglasPerfil get() = reglasDePerfil(codigo)
}

data class PerfilesHcUi(
    /** Las historias clínicas del selector de la solapa (RF-20). */
    val historias: List<String> = listOf(CodigosHc.GENERAL),
    /** La elegida en el selector: la que muestran la lista y el editor. */
    val hc: String = CodigosHc.GENERAL,
    /** Lo de cada HC con perfiles, también las que no están en el selector (el alta y la ficha las nombran, RF-18). */
    val porHc: Map<String, PerfilesDeHc> = emptyMap(),
    /** Médicos de turnos guardados en el dispositivo, para cruzarlos con las asignaciones de cada HC. */
    val medicosTurnos: List<Medico> = emptyList(),
    /** Perfil abierto en el editor; null = se ve la lista. */
    val editor: EditorPerfilUi? = null,
    /** Hay un pedido en curso: las acciones esperan a que termine. */
    val cargando: Boolean = false,
) {
    fun de(codigoHc: String): PerfilesDeHc = porHc[codigoHc] ?: PerfilesDeHc(codigoHc)

    /** La HC elegida en el selector. */
    val actual: PerfilesDeHc get() = de(hc)
    val perfiles: List<ResumenPerfil> get() = actual.perfiles
    val catalogo: List<SeccionCatalogoAdmin> get() = actual.catalogo
    val mensaje: String? get() = actual.mensaje
    val sinConexion: Boolean get() = actual.sinConexion

    /** Los avisos de todas las HC, en el orden del selector: los que muestra la solapa de médicos. */
    val mensajes: List<String> get() = historiasConPerfiles.mapNotNull { porHc[it]?.mensaje }

    /** Médicos con [codigoHc] habilitada en turnos y su perfil de esa HC (RF-17; spec 106, RF-20). */
    fun medicosDe(codigoHc: String): List<MedicoAsignable> = medicosParaAsignar(medicosTurnos, de(codigoHc).asignaciones, codigoHc)

    /** Los de la HC elegida. */
    val medicos: List<MedicoAsignable> get() = medicosDe(hc)
}

/** Perfil en edición. El [borrador] solo cambia con las acciones del administrador: un guardado fallido no lo toca (RF-13). */
data class EditorPerfilUi(
    /** La historia clínica del perfil: con sus reglas se edita y valida, y a su API va al guardar (spec 106). */
    val codigoHc: String,
    val borrador: PerfilHc,
    /** Como se abrió, para avisar antes de salir con cambios sin guardar. */
    val original: PerfilHc,
    val errores: ErroresPorCampo = ErroresPorCampo.NINGUNO,
    /**
     * Ya se intentó guardar con errores: desde ahí cada cambio vuelve a validar, así los errores siguen al campo
     * aunque se muevan pestañas o secciones (los del servidor se reemplazan por los de [validarPerfil]).
     */
    val validarAlEditar: Boolean = false,
) {
    val nuevo: Boolean get() = original.id == null
    val hayCambios: Boolean get() = borrador != original
    val reglas: ReglasPerfil get() = reglasDePerfil(codigoHc)
}

/**
 * Solapa "Perfiles HC" del administrador, por historia clínica (spec 106): clínica en hclinica y odontología en su web
 * ([PerfilesHcRepos], nada local). Lo de cada HC se pide al abrir y después de cada cambio; sin conexión no se ofrece
 * ninguna acción de esa HC. Clínica se ve y se edita como siempre.
 */
class PerfilesHcViewModel(
    repos: PerfilesHcRepos,
    /** Lo que esta versión de la app sabe mostrar de cada HC, para marcar las secciones del catálogo remoto (RF-16; 106 RF-3). */
    private val catalogosApp: CatalogosHc,
    admin: AdminRepository,
) : ViewModel() {
    /** Una por HC con perfiles que la app conoce; sin URL en el entorno, una que dice que no está configurada (RF-18). */
    private val repoDe: Map<String, PerfilesHcRepository> =
        historiasConPerfiles.filter { catalogosApp[it] != null }.associateWith { repos.deHc(it) }

    private val _state = MutableStateFlow(
        historiasDelSelector(repos.porHc.keys).filter { it in repoDe }.ifEmpty { listOf(CodigosHc.GENERAL) }.let { historias ->
            PerfilesHcUi(historias = historias, hc = historias.first(), porHc = repoDe.keys.associateWith { PerfilesDeHc(it) })
        },
    )
    val state: StateFlow<PerfilesHcUi> = _state.asStateFlow()

    init {
        // Los médicos son de turnos: los trae el panel de administración a la base del dispositivo y llegan solos.
        admin.observarMedicos().onEach { m -> _state.update { it.copy(medicosTurnos = m) } }.launchIn(viewModelScope)
        // Una asignación hecha en otro lado (el alta de un médico) cambia la lista y los conteos de esa HC. Las de acá ya
        // recargan: llegan con un pedido en curso y `ejecutar` las ignora.
        repoDe.forEach { (codigo, repo) ->
            repo.asignacionesCambiadas.onEach { ejecutar(codigo) { recargar(codigo); null } }.launchIn(viewModelScope)
        }
        reintentar()
    }

    /** Cambia la HC de la solapa (RF-20); con el editor abierto o una acción en curso no. */
    fun elegirHc(codigoHc: String) {
        val s = _state.value
        if (s.editor != null || s.cargando || codigoHc !in s.historias) return
        _state.update { it.copy(hc = codigoHc) }
    }

    /** Vuelve a pedir lo de todas las HC; cada una que falla lo dice en la suya, sin frenar a las demás. */
    fun reintentar() {
        if (_state.value.cargando) return
        _state.update { s -> s.copy(cargando = true, porHc = s.porHc.mapValues { it.value.copy(mensaje = null) }) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    repoDe.keys.forEach { codigo ->
                        launch {
                            try {
                                recargar(codigo)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                fallo(codigo, e)
                            }
                        }
                    }
                }
            } finally {
                _state.update { it.copy(cargando = false) }
            }
        }
    }

    /** Crea "Copia de X" con las mismas pestañas y secciones (RF-12); el nombre no choca con ninguno de la lista. */
    fun duplicar(id: Long) {
        val codigo = _state.value.hc
        ejecutar(codigo) {
            val repo = repo(codigo)
            val copia = repo.crear(duplicarPerfil(repo.perfil(id), _state.value.de(codigo).perfiles.map { it.nombre }))
            recargar(codigo)
            "Se creó \"${copia.nombre}\""
        }
    }

    /**
     * La pantalla solo lo ofrece sin médicos asignados (RF-11), pero la lista puede estar vieja: si mientras tanto le
     * asignaron uno, la API contesta `409 perfil_con_medicos` y se muestra su mensaje con la lista al día.
     */
    fun borrar(id: Long) {
        val codigo = _state.value.hc
        ejecutar(codigo) {
            try {
                repo(codigo).borrar(id)
            } catch (e: TobbException) {
                if (e.codigo != "perfil_con_medicos") throw e
                recargar(codigo)
                return@ejecutar e.message
            }
            recargar(codigo)
            "Perfil borrado"
        }
    }

    /** [asignar] en la HC elegida en la solapa. */
    fun asignar(medico: MedicoAsignable, perfilId: Long?) = asignar(_state.value.hc, medico, perfilId)

    /**
     * Asigna, cambia o quita ([perfilId] null) el perfil de [codigoHc] del médico, por su número de turnos (RF-17; 106
     * RF-25): el de la otra HC no se toca. Después se recarga esa HC: la asignación y los conteos salen de su API.
     */
    fun asignar(codigoHc: String, medico: MedicoAsignable, perfilId: Long?) {
        if (!puedeTocar(codigoHc) || medico.perfilId == perfilId) return
        ejecutar(codigoHc) {
            repo(codigoHc).asignar(medico.medicoIdTobb, perfilId)
            recargar(codigoHc)
            val perfil = _state.value.de(codigoHc).perfiles.firstOrNull { it.id == perfilId }?.nombre
            if (perfil == null) "${medico.nombre} quedó sin perfil" else "${medico.nombre} ahora tiene \"$perfil\""
        }
    }

    // ---- Editor (RF-3 a RF-9; odontología sin pestañas ni tipos, 106 RF-13) ----

    /** Perfil nuevo: en clínica con una pestaña vacía; en odontología con su única pestaña, «Consulta». */
    fun nuevoPerfil() {
        val codigo = _state.value.hc
        if (!puedeTocar(codigo)) return
        val vacio = reglasDePerfil(codigo).perfilVacio()
        _state.update { it.copy(editor = EditorPerfilUi(codigo, vacio, vacio)).conMensaje(codigo, null) }
    }

    /** Lo lee entero de su API: el que se abre es el último guardado, no una copia vieja (RF-15). */
    fun editar(id: Long) {
        val codigo = _state.value.hc
        ejecutar(codigo) {
            val perfil = repo(codigo).perfil(id)
            _state.update { it.copy(editor = EditorPerfilUi(codigo, perfil, perfil)) }
            null
        }
    }

    /** Vuelve a la lista descartando el borrador (la pantalla pide confirmación si hay cambios). */
    fun cerrarEditor() {
        val s = _state.value
        if (s.cargando) return
        _state.update { it.copy(editor = null).conMensaje(s.hc, null) }
    }

    fun renombrarPerfil(nombre: String) = cambiar { copy(nombre = nombre) }
    fun agregarPestania() = cambiarPestanias { agregarPestania() }
    fun renombrarPestania(i: Int, nombre: String) = cambiarPestanias { renombrarPestania(i, nombre) }
    fun moverPestania(i: Int, delta: Int) = cambiarPestanias { moverPestania(i, delta) }
    fun quitarPestania(i: Int) = cambiarPestanias { quitarPestania(i) }
    fun renombrarSeccion(i: Int, j: Int, nombre: String) = cambiar { renombrarSeccion(i, j, nombre) }
    fun marcarTipo(i: Int, j: Int, tipo: TipoConsultaHc, marcado: Boolean) {
        // Odontología: todas solo en Consulta (106 RF-10, RF-13).
        if (_state.value.editor?.reglas?.eligeTipos == false) return
        cambiar { marcarTipo(i, j, tipo, marcado) }
    }
    fun moverSeccion(i: Int, j: Int, delta: Int) = cambiar { moverSeccion(i, j, delta) }
    fun moverSeccionAPestania(i: Int, j: Int, destino: Int) = cambiarPestanias { moverSeccionAPestania(i, j, destino) }
    fun quitarSeccion(i: Int, j: Int) = cambiar { quitarSeccion(i, j) }

    /** Solo las que ofrece [seccionesParaAgregar]: soportadas por la app y no usadas (RF-9, RF-16); entra con Consulta (RF-8). */
    fun agregarSeccion(i: Int, seccionId: String) = cambiar {
        val catalogo = _state.value.actual.catalogo
        val ofrecida = seccionesParaAgregar(catalogo, this).firstOrNull { it.id == seccionId }
        if (ofrecida == null) this else agregarSeccion(i, seccionId, catalogo.map { it.remota() })
    }

    /**
     * Valida en la app y, si pasa, manda el perfil entero a la API de su HC (alta o reemplazo, RF-15). Los errores, de la
     * app o del 422, quedan junto a su campo; cualquier fallo deja el borrador como estaba para reintentar (RF-13). Bien
     * guardado, vuelve a la lista al día.
     */
    fun guardar() {
        val editor = _state.value.editor ?: return
        val codigo = editor.codigoHc
        val errores = validar(editor)
        if (errores.isNotEmpty()) {
            _state.update {
                it.copy(editor = editor.copy(errores = ubicarErrores(errores, editor.borrador), validarAlEditar = true))
                    .conMensaje(codigo, "Hay que corregir lo marcado antes de guardar.")
            }
            return
        }
        ejecutar(codigo) {
            val guardado = try {
                repo(codigo).guardar(editor.borrador)
            } catch (e: TobbException) {
                if (e.errores.isEmpty()) throw e
                _state.update { s ->
                    s.copy(editor = s.editor?.copy(errores = ubicarErrores(e.errores, s.editor.borrador), validarAlEditar = true))
                }
                return@ejecutar e.message
            }
            _state.update { it.copy(editor = null) }
            recargar(codigo)
            "Se guardó \"${guardado.nombre}\""
        }
    }

    private fun validar(editor: EditorPerfilUi, perfil: PerfilHc = editor.borrador): List<ErrorPerfil> {
        val datos = _state.value.de(editor.codigoHc)
        val otros = datos.perfiles.filter { it.id != perfil.id }.map { it.nombre }
        return validarPerfil(perfil, otros, datos.catalogo.map { it.id }, editor.reglas)
    }

    /** Cambios de pestañas: odontología tiene una sola y no se toca (106 RF-13). */
    private fun cambiarPestanias(cambio: PerfilHc.() -> PerfilHc) {
        if (_state.value.editor?.reglas?.editaPestanias == false) return
        cambiar(cambio)
    }

    /** Aplica un cambio al borrador; sin conexión o con un pedido en curso no se edita (RF-14). */
    private fun cambiar(cambio: PerfilHc.() -> PerfilHc) {
        val editor = _state.value.editor ?: return
        if (!puedeTocar(editor.codigoHc)) return
        val borrador = editor.borrador.cambio()
        if (borrador == editor.borrador) return
        val errores = if (editor.validarAlEditar) ubicarErrores(validar(editor, borrador), borrador) else editor.errores
        _state.update { it.copy(editor = editor.copy(borrador = borrador, errores = errores)) }
    }

    private fun puedeTocar(codigoHc: String) = _state.value.let { !it.cargando && !it.de(codigoHc).sinConexion }

    private fun repo(codigoHc: String): PerfilesHcRepository = repoDe.getValue(codigoHc)

    private suspend fun recargar(codigoHc: String) {
        val repo = repo(codigoHc)
        // El catálogo no cambia mientras la pantalla está abierta: se pide una sola vez por HC.
        val catalogo = _state.value.de(codigoHc).catalogo.ifEmpty { catalogoParaAdmin(repo.catalogo(), catalogosApp[codigoHc]!!) }
        val perfiles = repo.perfiles()
        val asignaciones = repo.asignaciones()
        actualizarHc(codigoHc) { it.copy(catalogo = catalogo, perfiles = perfiles, asignaciones = asignaciones, sinConexion = false) }
    }

    private fun fallo(codigoHc: String, e: Throwable) {
        val red = (e as? TobbException)?.codigo == "red"
        actualizarHc(codigoHc) { it.copy(mensaje = e.message ?: "No se pudo completar la acción", sinConexion = red) }
    }

    private fun actualizarHc(codigoHc: String, cambio: (PerfilesDeHc) -> PerfilesDeHc) =
        _state.update { s -> s.copy(porHc = s.porHc + (codigoHc to cambio(s.de(codigoHc)))) }

    private fun PerfilesHcUi.conMensaje(codigoHc: String, mensaje: String?) =
        copy(porHc = porHc + (codigoHc to de(codigoHc).copy(mensaje = mensaje)))

    /**
     * Corre [accion] de [codigoHc] si no hay otra en curso; lo que devuelve (o el motivo del fallo) queda en el
     * [PerfilesDeHc.mensaje] de esa HC.
     */
    private fun ejecutar(codigoHc: String, accion: suspend () -> String?) {
        if (_state.value.cargando || codigoHc !in repoDe) return
        _state.update { it.copy(cargando = true).conMensaje(codigoHc, null) }
        viewModelScope.launch {
            try {
                val mensaje = accion()
                _state.update { it.copy(cargando = false).conMensaje(codigoHc, mensaje) }
            } catch (e: CancellationException) {
                _state.update { it.copy(cargando = false) }
                throw e
            } catch (e: Throwable) {
                fallo(codigoHc, e)
                _state.update { it.copy(cargando = false) }
            }
        }
    }
}

private fun SeccionCatalogoAdmin.remota() = SeccionCatalogoRemota(id, nombre, descripcion)
