package com.salud360.features.admin

import com.salud360.core.data.admin.PanelConsultorios
import com.salud360.core.data.admin.CambiosSinGuardar
import com.salud360.core.data.admin.FormularioDeAlta
import com.salud360.core.data.admin.PanelEstiloConsultorio
import com.salud360.core.data.admin.PanelFotoDelMedico
import com.salud360.core.data.repos.FotoDelMedico
import com.salud360.core.data.admin.avisoEsperarElGuardado
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.EdicionDeConsultorios
import com.salud360.core.data.repos.EstiloDeConsultorios
import com.salud360.core.data.admin.PanelEspecialidades
import com.salud360.core.data.admin.FilaDelCatalogo
import com.salud360.core.data.admin.avisoAlCambiarEspecialidad
import com.salud360.core.data.admin.avisoAlCambiarConsultorio
import com.salud360.core.data.admin.avisoAntesDeCrear
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.motivoDeTurnosConsultorio
import com.salud360.core.data.admin.motivoDeTurnos
import com.salud360.core.data.admin.AccionDeCatalogo
import com.salud360.core.data.odontologia.PanelLicenciasOdontologia
import com.salud360.core.data.hcgeneral.AsignacionDelAlta
import com.salud360.core.data.hcgeneral.avisoDeAlta
import com.salud360.core.data.hcgeneral.historiasConPerfilDelMedico
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.repos.AdminRepository
import com.salud360.core.data.network.tobb.TobbAltaUsuario
import com.salud360.core.data.repos.CambioDeAgenda
import com.salud360.core.data.repos.ConfigTiposEditor
import com.salud360.core.data.repos.EstadoTiposDelMedico
import com.salud360.core.data.repos.EstadoAgenda
import com.salud360.core.data.repos.MOTIVO_SIN_MEDICO_DEL_USUARIO
import com.salud360.core.data.repos.PerfilesHcRepos
import com.salud360.core.data.repos.TurnosRepository
import com.salud360.core.data.repos.avisoDeAgendaGuardada
import com.salud360.core.data.repos.avisoDeLicenciaConFechaInvalida
import com.salud360.core.data.repos.avisoDeLicenciaGuardada
import com.salud360.core.data.repos.avisoDeLicenciaNoAceptada
import com.salud360.core.data.repos.avisoDeLicenciaNoGuardada
import com.salud360.core.data.repos.avisoDeLicenciaRenovada
import com.salud360.core.data.repos.avisoDeMedicoActivoGuardado
import com.salud360.core.data.repos.avisoDeMedicoActivoNoGuardado
import com.salud360.core.data.repos.alternarOpcion
import com.salud360.core.data.repos.alternarTipo
import com.salud360.core.data.repos.aPedido
import com.salud360.core.data.repos.avisoDeTipoCreado
import com.salud360.core.data.repos.avisoDeTipoNoCreado
import com.salud360.core.data.repos.avisoDeTiposGuardados
import com.salud360.core.data.repos.avisoDeTiposNoGuardados
import com.salud360.core.data.repos.cambiarCondicion
import com.salud360.core.data.repos.conTipoCreado
import com.salud360.core.data.repos.errorDelNombreDeTipo
import com.salud360.core.data.repos.nombreNuevoDeTipo
import com.salud360.core.data.repos.tiposListos
import com.salud360.core.data.repos.avisoDeHistoriasClinicasGuardadas
import com.salud360.core.data.repos.avisoDeHistoriasClinicasNoGuardadas
import com.salud360.core.data.repos.cambioDeAgenda
import com.salud360.core.data.repos.hoy
import com.salud360.core.data.repos.licenciasVisiblesEnElPanel
import com.salud360.core.data.repos.medicosVisiblesEnElPanel
import com.salud360.core.data.repos.mostrarEnTurnosEnElAlta
import com.salud360.core.data.repos.nuevasHistoriasClinicas
import com.salud360.core.data.repos.renovarLicencia as renovarLicenciaPura
import com.salud360.core.data.sync.SyncEngine
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Secretaria
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.core.model.newId
import com.salud360.core.model.turnos.CondicionTipoTurno
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import com.salud360.core.model.turnos.Feriado
import com.salud360.core.model.turnos.TipoTurnoCatalogo
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Panel del administrador: usuarios, médicos, secretarias, consultorios, especialidades, feriados y licencias. */
class AdminViewModel(
    private val admin: AdminRepository,
    private val turnos: TurnosRepository,
    private val sync: SyncEngine,
    /** Para asignar el perfil de cada HC con perfiles en el alta de un médico (RF-18; spec 106, RF-26). */
    private val perfilesHc: PerfilesHcRepos,
    /** Códigos y nombres de las historias clínicas disponibles en la app. */
    val especialidadesHc: List<Pair<String, String>>,
    /** Spec 010: el estilo y el ícono de los consultorios; sin él (sin `ArchivoStore`) no hay editor. */
    private val estilos: EstiloDeConsultorios? = null,
    /** Spec 010 (RF-15): el guardián que consulta el menú de `MainShell` antes de salir de «Administración». */
    private val cambiosSinGuardar: CambiosSinGuardar? = null,
    /** Spec 010, cambio del 2026-12-28 (T18): guardar los datos de un consultorio; como [estilos], sin él no hay editor. */
    private val edicion: EdicionDeConsultorios? = null,
    /** Spec 013: subir y quitar la foto de un médico en turnos; sin él, la tarjeta no ofrece cambiar la foto. */
    private val fotoDelMedico: FotoDelMedico? = null,
) : ViewModel() {
    val usuarios: StateFlow<List<Usuario>> = admin.observarUsuarios().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val medicos: StateFlow<List<Medico>> = admin.observarMedicos().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val secretarias: StateFlow<List<Secretaria>> = admin.observarSecretarias().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val consultorios: StateFlow<List<Consultorio>> = turnos.observarConsultorios().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val especialidades: StateFlow<List<EspecialidadTurnos>> = admin.observarEspecialidades().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val feriados: StateFlow<List<Feriado>> = turnos.observarFeriados().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** Spec 007 (RF-1, RF-9): lo que ofrecen los selectores de especialidad y consultorio: solo lo elegible del turnos actual. */
    val especialidadesElegibles: StateFlow<List<EspecialidadTurnos>> = admin.observarEspecialidadesElegibles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val consultoriosElegibles: StateFlow<List<Consultorio>> = admin.observarConsultoriosElegibles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Spec 007 (RF-9): «La lista es de otro turnos…» si alguno de los dos catálogos guardados es de otro turnos. */
    val avisoDeOtroTurnos: StateFlow<String?> = combine(
        admin.observarAvisoDeOtroTurnos(VigenciaDelCatalogo.Catalogo.ESPECIALIDADES),
        admin.observarAvisoDeOtroTurnos(VigenciaDelCatalogo.Catalogo.CONSULTORIOS),
    ) { a, b -> a ?: b }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Spec 007 (RF-2): las filas de la pestaña «Especialidades» (vigentes, activas e inactivas). */
    val especialidadesDeLaPestania: StateFlow<List<FilaDelCatalogo>> = admin.observarEspecialidadesDeLaPestania().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _actualizandoCatalogos = MutableStateFlow(false)

    /** «Actualizar» en curso (RF-8): el botón queda quieto. */
    val actualizandoCatalogos: StateFlow<Boolean> = _actualizandoCatalogos

    /**
     * Los dos catálogos del administrador; cada uno que falla avisa su motivo (RF-6, RF-20) y no cambia nada. Spec 010: el de
     * consultorios dice si hay conexión con turnos (RF-5) y, con él, se bajan los íconos que cambiaron (RF-4c).
     */
    private suspend fun traerCatalogosDelAdministrador() {
        runCatching { admin.traerEspecialidades() }.onFailure { avisarError(motivoDeTurnos(it, AccionDeCatalogo.TRAER_CATALOGO, null)) }
        runCatching { admin.traerConsultorios() }
            .onSuccess { _conexionConTurnos.value = true }
            .onFailure {
                if (esSinConexionConTurnos(it)) _conexionConTurnos.value = false
                avisarError(motivoDeTurnosConsultorio(it, AccionDeCatalogo.TRAER_CATALOGO, null))
            }
        estilos?.let { e -> runCatching { e.refrescarIconosDelPanel(admin.observarConsultoriosDeLaPestania().first().map { it.id }) } }
    }

    /** RF-8: «Actualizar» en «Especialidades» o «Consultorios»: el catálogo común y los dos del administrador. Spec 010 (RF-15, RF-47): con cambios sin guardar en el editor de estilo, pregunta antes. */
    fun actualizarCatalogos() {
        val panel = panelEstilo
        if (panel != null) panel.antesDe(::hacerActualizarCatalogos) else hacerActualizarCatalogos()
    }

    private fun hacerActualizarCatalogos() {
        if (_actualizandoCatalogos.value) return
        _actualizandoCatalogos.value = true
        viewModelScope.launch {
            try {
                runCatching { turnos.sincronizarAdministracion() }
                    .onFailure { avisarError("No se pudo actualizar la lista de turnos: ${it.message ?: "sin conexión"}") }
                traerCatalogosDelAdministrador()
            } finally {
                _actualizandoCatalogos.value = false
            }
        }
    }

    /** Spec 007 (T9): la pestaña «Especialidades» contra turnos (alta, confirmación, en curso, avisos). */
    val panelEspecialidades = PanelEspecialidades(
        scope = viewModelScope,
        elegibles = { admin.observarEspecialidadesElegibles().first() },
        crear = admin::crearEspecialidad,
        cambiarActivo = admin::cambiarActivoEspecialidad,
        medicosSegunTurnos = { admin.medicosActivosPorEspecialidad.value },
        medicosLocales = { id -> admin.observarMedicos().first().count { it.activo && it.especialidadId == id } },
        actualizar = ::traerCatalogosDelAdministrador,
        avisar = { texto, esError -> if (esError) avisarError(texto) else avisar(texto) },
    )

    /** Spec 007 (RF-34): los consultorios de la pestaña (vigentes, activos e inactivos, con dirección y teléfono). */
    val consultoriosDeLaPestania: StateFlow<List<Consultorio>> = admin.observarConsultoriosDeLaPestania().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Spec 007 (T9b): la pestaña «Consultorios» contra turnos (alta, confirmación, `con_turnos`, en curso, avisos). */
    val panelConsultorios = PanelConsultorios(
        scope = viewModelScope,
        elegibles = { admin.observarConsultoriosElegibles().first() },
        crear = admin::crearConsultorio,
        cambiarActivo = admin::cambiarActivoConsultorio,
        cantidadesSegunTurnos = { admin.cantidadesPorConsultorio.value },
        // Lo del dispositivo, si turnos no informó las cantidades: secretarias vinculadas y médicos activos con ese consultorio.
        localesDe = { id ->
            admin.observarSecretarias().first().count { id in it.consultorioIds } to
                admin.observarMedicos().first().count { it.activo && it.consultorioId == id }
        },
        actualizar = ::traerCatalogosDelAdministrador,
        avisar = { texto, esError -> if (esError) avisarError(texto) else avisar(texto) },
    )

    private val _conexionConTurnos = MutableStateFlow(true)

    /**
     * Spec 010 (RF-5): si la última lectura del catálogo de consultorios llegó a turnos. Sin conexión, el editor de estilo queda
     * en solo lectura hasta que una lectura («Actualizar») vuelva a llegar. No usa `ObservadorDeConexion`: su único aviso lo
     * ocupa la cola de la HC general (`iniciar` reemplaza al anterior).
     */
    val conexionConTurnos: StateFlow<Boolean> = _conexionConTurnos

    /**
     * Spec 010 (T9; T18): el editor del consultorio (datos, estilo e ícono) de la pestaña «Consultorios». Los pedidos van por
     * [estilos] y [edicion] (su scope: salir no los corta) y los resultados se muestran en el snackbar del panel (RF-15b).
     * Null sin [estilos] o sin [edicion].
     */
    val panelEstilo: PanelEstiloConsultorio? = if (estilos == null || edicion == null) null else estilos.let { e ->
        PanelEstiloConsultorio(
            scope = viewModelScope,
            filas = consultoriosDeLaPestania,
            conexion = conexionConTurnos,
            avisos = e.avisos,
            guardarEstilo = e::guardarEstilo,
            subirIcono = e::subirIcono,
            quitarIcono = e::quitarIcono,
            guardarDatos = edicion::guardarDatos,
            avisar = { texto, esError ->
                if (esError && texto.startsWith("Sin conexión")) _conexionConTurnos.value = false
                if (esError) avisarError(texto) else avisar(texto)
            },
            cambiosSinGuardar = cambiosSinGuardar,
            enCursoExterno = edicion.enCurso,
        )
    }

    /**
     * Spec 010, cambio del 2026-12-28 (T19): el formulario del alta con ícono y colores, en tres pasos por [edicion]. Si falla el
     * estilo o el ícono, abre el editor con eso (RF-65). Null sin editor (ahí sigue el alta de la 007, `PanelConsultorios`).
     */
    val formularioDeAlta: FormularioDeAlta? = if (panelEstilo == null || edicion == null) null else FormularioDeAlta(
        scope = viewModelScope,
        consultorios = consultoriosDeLaPestania,
        elegibles = { admin.observarConsultoriosElegibles().first() },
        conexion = conexionConTurnos,
        agregar = edicion::agregar,
        agregandoExterno = edicion.agregando,
        abrirConPendiente = panelEstilo::abrirConPendiente,
        avisar = { texto, esError -> if (esError) avisarError(texto) else avisar(texto) },
        // 007 RF-37: tras un duplicado de turnos, la lista se vuelve a traer (lo mismo que hacía `PanelConsultorios`).
        actualizar = ::traerCatalogosDelAdministrador,
        cambiosSinGuardar = cambiosSinGuardar,
    )

    /**
     * Spec 013 (T8): la foto en la tarjeta de cada médico. Los pedidos van por [fotoDelMedico] (su scope: cerrar la tarjeta o
     * salir no los corta, RF-11); los avisos salen en el snackbar del panel si está en pantalla y, si no, en `App`. Usa la
     * misma conexión con turnos que el editor de consultorios (RF-12). Null sin [fotoDelMedico].
     */
    val panelFoto: PanelFotoDelMedico? = fotoDelMedico?.let { f ->
        PanelFotoDelMedico(
            scope = viewModelScope,
            medicos = admin.observarMedicos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList()),
            conexion = conexionConTurnos,
            avisos = f.avisos,
            subir = f::subir,
            quitar = f::quitar,
            avisar = { texto, esError ->
                if (esError && texto.startsWith("Sin conexión")) _conexionConTurnos.value = false
                if (esError) avisarError(texto) else avisar(texto)
            },
            enPantalla = { cambiosSinGuardar?.panelEnPantalla?.value ?: true },
        )
    }

    /** Spec 010 (RF-15, RF-64c): antes de salir de la solapa «Consultorios», pregunta por el editor y por el alta. */
    fun antesDeSalirDeConsultorios(seguir: () -> Unit) {
        val cambios = cambiosSinGuardar
        val panel = panelEstilo
        when {
            cambios != null -> cambios.antesDeSalir(seguir)
            panel != null -> panel.antesDe(seguir)
            else -> seguir()
        }
    }

    /**
     * Spec 010 (RF-56c): «Desactivar»/«Activar» de un consultorio pasa antes por el editor: si es el abierto y tiene cambios sin
     * guardar, pregunta; con un guardado en curso no deja. Después sigue la confirmación de la 007 (`PanelConsultorios`).
     */
    fun pedirCambioConsultorio(c: Consultorio) {
        val panel = panelEstilo ?: return panelConsultorios.pedirCambio(c)
        if (!panel.antesDeCambiarActivo(c.id) { panelConsultorios.pedirCambio(c) }) avisarError(avisoEsperarElGuardado(c.nombre))
    }

    override fun onCleared() {
        panelEstilo?.soltar()
        formularioDeAlta?.soltar()
        super.onCleared()
    }

    /** Spec 010 (T11, RF-15b): `AdminScreen` avisa si está en pantalla; si no, los avisos del estilo los muestra `App`. */
    fun panelEnPantalla(visible: Boolean) {
        cambiosSinGuardar?.panelEnPantalla?.value = visible
    }

    /** Spec 010 (RF-4c): al abrir la solapa «Consultorios», los íconos que cambiaron o no están guardados. */
    fun refrescarIconosDelPanel() {
        val e = estilos ?: return
        viewModelScope.launch { runCatching { e.refrescarIconosDelPanel(admin.observarConsultoriosDeLaPestania().first().map { it.id }) } }
    }

    /** Spec 010: los bytes del ícono guardado de [c] (o su copia), o null: va «Sin ícono» o el logo. */
    suspend fun bytesDelIcono(c: Consultorio): ByteArray? = estilos?.bytesDelIcono(c)

    /** Nombre de cada especialidad y consultorio del dispositivo (también lo no vigente), para los avisos y la tarjeta (RF-7). */
    private suspend fun nombresDelCatalogo(): Map<Id, String> =
        admin.observarEspecialidades().first().associate { it.id to it.nombre } + turnos.observarConsultorios().first().associate { it.id to it.nombre }

    val licencias: StateFlow<List<Licencia>> = admin.observarLicencias().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Médicos que muestran las pestañas «Médicos» y «Licencias»: sin los desactivados (el médico o su usuario). La
     * pestaña «Secretarias» sigue usando [medicos], para que una secretaria con un médico inactivo tildado pueda destildarlo.
     */
    val medicosActivos: StateFlow<List<Medico>> = combine(admin.observarMedicos(), admin.observarUsuarios(), ::medicosVisiblesEnElPanel)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Licencias de [medicosActivos]. */
    val licenciasVisibles: StateFlow<List<Licencia>> = combine(admin.observarLicencias(), medicosActivos, ::licenciasVisiblesEnElPanel)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Último aviso para el administrador. La pantalla lo muestra en un snackbar y lo limpia al mostrarlo, así el mismo
     * texto repetido se vuelve a mostrar. Se publica con [avisar] y [avisarError].
     */
    val mensaje = MutableStateFlow<Aviso?>(null)

    private fun avisar(texto: String) { mensaje.value = Aviso(texto) }
    private fun avisarError(texto: String) { mensaje.value = Aviso(texto, esError = true) }

    /**
     * Spec 102 (T19, RF-35 a RF-37): la sección «Odontología» de la pestaña Licencias, en memoria (se lee de la web al abrir el
     * panel y se guarda allá). Sin URL de odontología queda oculta y el panel es el de siempre.
     */
    val licenciasOdontologia = PanelLicenciasOdontologia(
        scope = viewModelScope,
        hayApi = admin.conLicenciasDeOdontologia,
        leer = admin::licenciasDeOdontologia,
        guardarEnLaWeb = admin::guardarLicenciaDeOdontologia,
        avisar = { texto, esError -> if (esError) avisarError(texto) else avisar(texto) },
        hoy = ::hoy,
    )

    private val _guardandoAgenda = MutableStateFlow<Set<Id>>(emptySet())

    /**
     * Médicos cuya agenda se está guardando en turnos ahora mismo: la tarjeta deshabilita sus interruptores mientras
     * espera la confirmación (D-P10, para que dos toques no manden dos pedidos cruzados).
     */
    val guardandoAgenda: StateFlow<Set<Id>> = _guardandoAgenda

    private val _guardandoHc = MutableStateFlow<Set<Id>>(emptySet())

    /**
     * Médicos cuyas historias clínicas se están guardando en turnos ahora mismo: la tarjeta deshabilita sus casillas
     * mientras espera, para no mandar dos listas pisadas una sobre la otra.
     */
    val guardandoHc: StateFlow<Set<Id>> = _guardandoHc

    private val _guardandoTipos = MutableStateFlow<Set<Id>>(emptySet())

    /**
     * Médicos cuyos tipos de turno se están guardando en turnos ahora mismo: la sección deshabilita sus controles y un
     * segundo guardado del mismo médico se ignora.
     */
    val guardandoTipos: StateFlow<Set<Id>> = _guardandoTipos

    private val _tiposDelMedico = MutableStateFlow<Map<Id, EstadoTiposDelMedico>>(emptyMap())

    /**
     * Tipos de turno por médico, en memoria (turnos es el dueño: no se guardan en el dispositivo). Un médico entra acá
     * recién cuando el administrador abre su sección de tipos ([cargarTiposDelMedico]).
     */
    val tiposDelMedico: StateFlow<Map<Id, EstadoTiposDelMedico>> = _tiposDelMedico

    private val _catalogoTipos = MutableStateFlow<List<TipoTurnoCatalogo>>(emptyList())

    /** Catálogo global de tipos de turno (con inactivos), compartido por todas las tarjetas; se trae junto con los tipos de cada médico. */
    val catalogoTipos: StateFlow<List<TipoTurnoCatalogo>> = _catalogoTipos

    private val _creandoTipo = MutableStateFlow(false)

    /** Hay un alta de tipo de turno en vuelo: el botón «Crear» queda quieto. */
    val creandoTipo: StateFlow<Boolean> = _creandoTipo

    private val _guardandoUsuarios = MutableStateFlow<Set<Id>>(emptySet())

    /** Usuarios (por id de usuario) cuyo «activo» se está guardando en turnos ahora mismo: su botón queda deshabilitado. */
    val guardandoUsuarios: StateFlow<Set<Id>> = _guardandoUsuarios

    // Guardados de licencia en vuelo por médico (un contador, porque un cambio de fechas y uno de importe pueden solaparse).
    private val _enVueloPorLicencia = mutableMapOf<Id, Int>()
    private val _guardandoLicencias = MutableStateFlow<Set<Id>>(emptySet())

    /** Médicos (por id de médico) cuya licencia se está guardando ahora mismo: el botón «Renovar» queda deshabilitado. */
    val guardandoLicencias: StateFlow<Set<Id>> = _guardandoLicencias

    init {
        // Médicos, consultorios, especialidades, usuarios y secretarias son de turnosonlinebb, que es
        // su dueño. Se traen al abrir el panel y quedan en la base del dispositivo; las listas se
        // observan de ahí, así que aparecen solas. Antes esto lo llenaba el servidor propio de
        // Salud 360, que no está desplegado, y el panel se veía vacío.
        viewModelScope.launch {
            runCatching { turnos.sincronizarAdministracion() }
                .onFailure { avisarError("No se pudo traer la administración de turnos: ${it.message ?: "sin conexión"}") }
            // Spec 007 (RF-8): los catálogos del administrador deciden qué es elegible; sin ellos no se puede dar de alta un médico.
            traerCatalogosDelAdministrador()
            // Las de odontología, con los médicos ya traídos (la lista sale de los que tienen odontología habilitada).
            licenciasOdontologia.cargar()
        }
        // Las licencias son de la historia clínica, no de turnos: las trae su propia API y solo las
        // informa al administrador. Un médico no ve ninguna y la pestaña se comporta como antes.
        viewModelScope.launch {
            runCatching { admin.sincronizarLicencias() }
                .onFailure { avisarError("No se pudieron traer las licencias: ${it.message ?: "sin conexión"}") }
        }
    }

    /**
     * Da de alta a quien va a usar la app. Va a turnosonlinebb, que es el dueño de la identidad: es
     * la contraseña con la que se entra, y la historia clínica valida la sesión contra ese sistema.
     *
     * El médico que solo usa historia clínica se crea con [tieneAgenda] en false y [mostrarEnTurnos] en false: queda
     * activo, que es lo que le permite entrar, pero no aparece en las listas para pedirle turno (RF-14). Ofrecerse
     * para pedir turno solo tiene sentido con agenda, así que sin agenda no se manda.
     */
    fun crearUsuario(
        nombre: String,
        apellido: String,
        email: String,
        password: String,
        rol: Rol,
        especialidadId: Id? = null,
        consultorioId: Id? = null,
        mostrarEnTurnos: Boolean = false,
        historiasClinicas: List<String> = emptyList(),
        /** Perfil de la HC general, si se habilitó "Clínica" (RF-18); se asigna después del alta. */
        perfilId: Long? = null,
        /**
         * Si el médico tiene agenda de turnos (RF-14). Va al final y con valor por omisión para que el alta de
         * secretarias y administradores no lo necesite: para ellos no viaja (`null`, D-P5).
         */
        tieneAgenda: Boolean = false,
        /**
         * Spec 106 (RF-26): el perfil elegido de cada HC con perfiles, por código (null o sin entrada = sin perfil). Solo
         * cuentan las HC de [historiasClinicas]; el de clínica también puede venir en [perfilId].
         */
        perfiles: Map<String, Long?> = emptyMap(),
        /** Spec 007: se llama solo si el alta salió (así el formulario no se vacía si se frenó o falló). */
        alCrear: () -> Unit = {},
    ) = viewModelScope.launch {
        // Spec 007 (RF-11, RF-12): sin elegibles o con algo que no es elegible no se manda nada a turnos.
        avisoAntesDeCrear(rol, especialidadId, consultorioId, admin.observarEspecialidadesElegibles().first(), admin.observarConsultoriosElegibles().first(), nombresDelCatalogo())
            ?.let { avisarError(it); return@launch }
        val esMedico = rol == Rol.MEDICO
        val alta = TobbAltaUsuario(
            nombre = nombre.trim(), apellido = apellido.trim(), email = email.trim().lowercase(), password = password,
            rol = rol.name.lowercase(),
            especialidadId = TobbIds.numero(especialidadId),
            consultorioId = TobbIds.numero(consultorioId),
            mostrarEnTurnos = mostrarEnTurnosEnElAlta(esMedico, tieneAgenda, mostrarEnTurnos),
            tieneAgenda = if (esMedico) tieneAgenda else null,
            historiasClinicas = historiasClinicas,
        )
        val creado = runCatching { turnos.crearUsuario(alta) }
            .getOrElse { avisarError("No se pudo crear el usuario: ${it.message ?: "sin conexión"}"); return@launch }
        alCrear()
        val email = creado.usuario.email
        val numero = creado.medicoIdTobb
        // Cada perfil va por número de médico de turnos a la API de su HC, que lo guarda aunque todavía no tenga el usuario
        // vinculado. Si uno no se puede, el usuario ya existe en turnos y los otros se asignan igual: se avisa qué falta,
        // no que falló el alta (106 RF-26b).
        val elegidos = (perfiles + listOfNotNull(perfilId?.let { CodigosHc.GENERAL to it }))
        val resultados = historiasConPerfilDelMedico(historiasClinicas).mapNotNull { codigo ->
            val elegido = elegidos[codigo] ?: return@mapNotNull null
            codigo to when (numero) {
                null -> AsignacionDelAlta.Fallida("turnos no devolvió su número de médico")
                else -> runCatching { perfilesHc.deHc(codigo).asignar(numero, elegido) }.fold(
                    onSuccess = { AsignacionDelAlta.Asignada },
                    onFailure = { AsignacionDelAlta.Fallida(it.message ?: "sin conexión") },
                )
            }
        }.toMap()
        val aviso = avisoDeAlta(email, resultados)
        if (aviso.esError) avisarError(aviso.texto) else avisar(aviso.texto)
    }

    /**
     * Prende o apaga «Tiene agenda de turnos» de un médico (RF-2, RF-5, RF-18). El dueño del dato es turnos: no hay
     * cambio optimista, la tarjeta sigue mostrando lo guardado hasta que turnos confirma, y la copia del dispositivo la
     * escribe el repositorio recién con esa respuesta. Qué pedido sale lo decide `AgendaDelMedico.cambioDeAgenda`
     * (apagar la agenda apaga también «visible»); si turnos no confirma, [mensaje] dice por qué y el interruptor vuelve solo.
     */
    fun cambiarAgenda(m: Medico, tieneAgenda: Boolean) = pedirCambioDeAgenda(m, tieneAgenda = tieneAgenda, visible = null)

    /** Prende o apaga «Visible para pacientes en la web» (RF-2, RF-6), con la misma espera de confirmación que [cambiarAgenda]. */
    fun cambiarVisible(m: Medico, visible: Boolean) = pedirCambioDeAgenda(m, tieneAgenda = null, visible = visible)

    private fun pedirCambioDeAgenda(m: Medico, tieneAgenda: Boolean?, visible: Boolean?) = viewModelScope.launch {
        // `m` es la copia que tiene la pantalla: se manda solo el campo tocado, así no se pisa con un valor viejo lo
        // que otro administrador haya cambiado en el otro (D-P4).
        val antes = EstadoAgenda(tieneAgenda = m.tieneTurnos, visible = m.visibleEnTurnos)
        val cambio = when (val pedido = cambioDeAgenda(antes, tieneAgenda = tieneAgenda, visible = visible)) {
            is CambioDeAgenda.Rechazado -> {
                avisarError(pedido.motivo)
                return@launch
            }
            is CambioDeAgenda.Enviar -> pedido
        }
        _guardandoAgenda.value = _guardandoAgenda.value + m.id
        try {
            runCatching { turnos.guardarAgenda(m.id, tieneAgenda = cambio.tieneAgenda, visible = cambio.visible) }
                .onSuccess { guardada ->
                    // RF-18: si la agenda se apagó y el médico tiene turnos futuros, se avisa cuántos (no se cancelan).
                    avisar(avisoDeAgendaGuardada(antes, guardada) ?: "Agenda guardada en turnos")
                }
                .onFailure { avisarError("No se pudo guardar la agenda: ${it.message ?: "sin conexión"}") }
        } finally {
            _guardandoAgenda.value = _guardandoAgenda.value - m.id
        }
    }

    /**
     * Activa o desactiva a un usuario médico desde la pestaña Usuarios. El dueño del dato es turnos (donde el «activo»
     * del usuario es el del médico): se pide con `PUT medicos/{id}/activo` y no hay cambio optimista, la tabla sigue
     * mostrando lo que hay en la base local, que el repositorio escribe recién con la confirmación. Mientras espera,
     * el botón de ese usuario queda quieto ([guardandoUsuarios]) y un segundo pedido del mismo usuario se ignora.
     * Éxito o error se avisan por [mensaje]. Quién puede cambiarlo lo decide `puedeCambiarActivoDelUsuario`.
     */
    fun cambiarActivoUsuario(u: Usuario, activo: Boolean) = viewModelScope.launch {
        if (u.id in _guardandoUsuarios.value) return@launch
        _guardandoUsuarios.value = _guardandoUsuarios.value + u.id
        try {
            runCatching {
                val medico = admin.observarMedicos().first().firstOrNull { it.usuarioId == u.id }
                    ?: throw IllegalStateException(MOTIVO_SIN_MEDICO_DEL_USUARIO)
                turnos.guardarActivoMedico(medico.id, activo)
            }
                .onSuccess { avisar(avisoDeMedicoActivoGuardado(it)) }
                .onFailure { avisarError(avisoDeMedicoActivoNoGuardado(it.message)) }
        } finally {
            _guardandoUsuarios.value = _guardandoUsuarios.value - u.id
        }
    }

    fun guardarMedico(m: Medico) = viewModelScope.launch { admin.guardarMedico(m) }

    /** Spec 007 (RF-11): la especialidad de la tarjeta del médico, solo si es elegible; si no, avisa y no guarda nada. */
    fun cambiarEspecialidadDelMedico(m: Medico, especialidadId: Id?) = viewModelScope.launch {
        if (especialidadId == null || especialidadId == m.especialidadId) return@launch
        avisoAlCambiarEspecialidad(especialidadId, admin.observarEspecialidadesElegibles().first(), nombresDelCatalogo())?.let { avisarError(it); return@launch }
        admin.guardarMedico(m.copy(especialidadId = especialidadId))
    }

    /** Spec 007 (RF-11): ídem para el consultorio. */
    fun cambiarConsultorioDelMedico(m: Medico, consultorioId: Id?) = viewModelScope.launch {
        if (consultorioId == null || consultorioId == m.consultorioId) return@launch
        avisoAlCambiarConsultorio(consultorioId, admin.observarConsultoriosElegibles().first(), nombresDelCatalogo())?.let { avisarError(it); return@launch }
        admin.guardarMedico(m.copy(consultorioId = consultorioId))
    }

    /**
     * Habilita o quita una historia clínica del médico. El dueño del dato es turnos: se manda la lista exacta que debe
     * quedar y no hay cambio optimista; la casilla sigue mostrando lo guardado hasta que turnos confirma (la copia del
     * dispositivo la escribe el repositorio recién con esa respuesta). Mientras espera, las casillas de ese médico
     * quedan quietas ([guardandoHc]). Éxito o error se avisan por [mensaje].
     */
    fun setEspecialidadHc(m: Medico, codigo: String, habilitada: Boolean) = viewModelScope.launch {
        if (m.id in _guardandoHc.value) return@launch
        val lista = nuevasHistoriasClinicas(m.especialidadesHc, codigo, habilitada)
        _guardandoHc.value = _guardandoHc.value + m.id
        try {
            runCatching { turnos.guardarHistoriasClinicas(m.id, lista) }
                .onSuccess { avisar(avisoDeHistoriasClinicasGuardadas()) }
                .onFailure { avisarError(avisoDeHistoriasClinicasNoGuardadas(it.message)) }
        } finally {
            _guardandoHc.value = _guardandoHc.value - m.id
        }
    }

    /**
     * Trae de turnos el catálogo de tipos y los tipos habilitados de [medicoId]. Se llama a demanda, cuando el
     * administrador abre la sección «Tipos de turno» de ESE médico (no al abrir la pestaña, para no hacer un pedido por
     * médico). Si ya están cargados (o se están cargando) no vuelve a pedir, para no pisar lo que se esté editando;
     * si falló, se vuelve a pedir (el botón «Reintentar»).
     */
    fun cargarTiposDelMedico(medicoId: Id) {
        val actual = _tiposDelMedico.value[medicoId]
        if (actual is EstadoTiposDelMedico.Listo || actual is EstadoTiposDelMedico.Cargando) return
        _tiposDelMedico.update { it + (medicoId to EstadoTiposDelMedico.Cargando) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val catalogo = async { turnos.tiposDeTurno() }
                    val delMedico = async { turnos.tiposDelMedico(medicoId) }
                    catalogo.await() to delMedico.await()
                }
            }
                .onSuccess { (catalogo, delMedico) ->
                    _catalogoTipos.value = catalogo
                    _tiposDelMedico.update { it + (medicoId to tiposListos(catalogo, delMedico)) }
                }
                .onFailure { e -> _tiposDelMedico.update { it + (medicoId to EstadoTiposDelMedico.Error(e.message ?: "sin conexión")) } }
        }
    }

    /** Tilda o destilda un tipo de turno del médico (solo en pantalla hasta [guardarTiposDelMedico]). */
    fun alternarTipoDelMedico(medicoId: Id, tipoId: Int, habilitado: Boolean) =
        editarTipos(medicoId) { alternarTipo(it, tipoId, habilitado) }

    /** Cambia la condición («Siempre», primera consulta, seguimiento) de un tipo tildado. */
    fun cambiarCondicionDelTipo(medicoId: Id, tipoId: Int, condicion: CondicionTipoTurno) =
        editarTipos(medicoId) { cambiarCondicion(it, tipoId, condicion) }

    /** Marca o desmarca una opción (subtipo que se elige al confirmar) de un tipo tildado. */
    fun alternarOpcionDelTipo(medicoId: Id, tipoId: Int, opcionId: Int, marcada: Boolean) =
        editarTipos(medicoId) { alternarOpcion(it, _catalogoTipos.value, tipoId, opcionId, marcada) }

    /** Aplica una regla pura al editor del médico. Se ignora mientras se guarda, y borra los avisos del guardado anterior. */
    private fun editarTipos(medicoId: Id, regla: (ConfigTiposEditor) -> ConfigTiposEditor) {
        if (medicoId in _guardandoTipos.value) return
        _tiposDelMedico.update { estados ->
            val listo = estados[medicoId] as? EstadoTiposDelMedico.Listo ?: return@update estados
            val nuevo = regla(listo.editor)
            if (nuevo == listo.editor) estados else estados + (medicoId to listo.copy(editor = nuevo, avisos = emptyList()))
        }
    }

    /**
     * Guarda en turnos la lista exacta de tipos habilitados del médico. El dueño del dato es turnos: no hay cambio
     * optimista, la sección sigue mostrando lo editado y recién con el `200` se reemplaza por lo que turnos informó (con
     * sus avisos, p. ej. un tipo quitado que todavía tiene horarios, que no es un error). Mientras espera
     * ([guardandoTipos]) un segundo guardado del mismo médico se ignora. Éxito o error se avisan por [mensaje].
     */
    fun guardarTiposDelMedico(medicoId: Id) = viewModelScope.launch {
        if (medicoId in _guardandoTipos.value) return@launch
        val listo = _tiposDelMedico.value[medicoId] as? EstadoTiposDelMedico.Listo ?: return@launch
        if (!listo.hayCambios) return@launch
        _guardandoTipos.value = _guardandoTipos.value + medicoId
        try {
            runCatching { turnos.guardarTiposDelMedico(medicoId, aPedido(listo.editor)) }
                .onSuccess { guardado ->
                    _tiposDelMedico.update { it + (medicoId to tiposListos(_catalogoTipos.value, guardado.tipos, guardado.avisos)) }
                    avisar(avisoDeTiposGuardados(guardado.avisos))
                }
                .onFailure { avisarError(avisoDeTiposNoGuardados(it.message)) }
        } finally {
            _guardandoTipos.value = _guardandoTipos.value - medicoId
        }
    }

    /**
     * Crea un tipo de turno en el catálogo de turnos. Con éxito vuelve a pedir el catálogo (si ese pedido falla, suma el
     * tipo creado al que ya había) y [onCreado] deja limpiar el campo; el tipo aparece en todas las listas sin tildar.
     * Un nombre repetido (409), inválido (422) o cualquier otro error se avisan con el motivo real y no limpian el campo.
     */
    fun crearTipoTurno(nombre: String, onCreado: () -> Unit = {}) = viewModelScope.launch {
        if (_creandoTipo.value) return@launch
        val limpio = nombreNuevoDeTipo(nombre)
        if (limpio == null) {
            avisarError(avisoDeTipoNoCreado(errorDelNombreDeTipo(nombre) ?: "escribí el nombre del tipo"))
            return@launch
        }
        _creandoTipo.value = true
        try {
            runCatching {
                val creado = turnos.crearTipoTurno(limpio)
                runCatching { turnos.tiposDeTurno() }.getOrElse { conTipoCreado(_catalogoTipos.value, creado) }
            }
                .onSuccess { catalogo ->
                    _catalogoTipos.value = catalogo
                    avisar(avisoDeTipoCreado())
                    onCreado()
                }
                .onFailure { avisarError(avisoDeTipoNoCreado(it.message)) }
        } finally {
            _creandoTipo.value = false
        }
    }

    fun guardarSecretaria(s: Secretaria) = viewModelScope.launch { admin.guardarSecretaria(s) }
    // Spec 007: especialidades y consultorios se crean y se activan/desactivan solo en turnos (`panelEspecialidades`,
    // `panelConsultorios`); ya no hay alta ni cambio solo en el dispositivo.
    fun agregarFeriado(fecha: LocalDate, descripcion: String) = viewModelScope.launch { turnos.guardarFeriado(Feriado(newId(), fecha, descripcion)) }
    fun eliminarFeriado(f: Feriado) = viewModelScope.launch { turnos.eliminarFeriado(f) }
    /**
     * La licencia manda sobre el ingreso del médico a la historia clínica, así que el guardado que
     * importa es el de allá: si no llegó, se avisa en vez de dejar la pantalla como si hubiera andado.
     * Toda actualización avisa por [mensaje]: [avisoDeExito] si la historia clínica la aceptó, error si no o si falló.
     */
    fun guardarLicencia(l: Licencia, avisoDeExito: String = avisoDeLicenciaGuardada()) = viewModelScope.launch {
        _enVueloPorLicencia[l.medicoId] = (_enVueloPorLicencia[l.medicoId] ?: 0) + 1
        _guardandoLicencias.value = _enVueloPorLicencia.keys.toSet()
        try {
            runCatching { admin.guardarLicencia(l) }
                .onSuccess { if (it) avisar(avisoDeExito) else avisarError(avisoDeLicenciaNoAceptada()) }
                .onFailure { avisarError(avisoDeLicenciaNoGuardada(it.message)) }
        } finally {
            val quedan = (_enVueloPorLicencia[l.medicoId] ?: 1) - 1
            if (quedan <= 0) _enVueloPorLicencia.remove(l.medicoId) else _enVueloPorLicencia[l.medicoId] = quedan
            _guardandoLicencias.value = _enVueloPorLicencia.keys.toSet()
        }
    }

    /**
     * Da de alta la licencia de un médico que no tenía ninguna. Sin licencia no entra a la historia
     * clínica, así que cargarla es el paso de habilitarlo: un año, con aviso el último mes.
     */
    fun nuevaLicencia(medicoId: Id) {
        val vence = hoy().plus(DatePeriod(years = 1))
        guardarLicencia(Licencia(medicoId, vence.toString(), vence.minus(DatePeriod(months = 1)).toString()), avisoDeExito = "Licencia cargada")
    }

    /**
     * Renueva la licencia un mes (RenovacionDeLicencia.kt): «Vence» y «Aviso desde» se guardan juntos, en un solo
     * guardado, por el mismo camino que [guardarLicencia]. Si una de las dos fechas no se puede leer no se toca nada.
     */
    fun renovarLicencia(l: Licencia) {
        val renovada = renovarLicenciaPura(l)
        if (renovada == null) avisarError(avisoDeLicenciaConFechaInvalida()) else guardarLicencia(renovada, avisoDeLicenciaRenovada())
    }

    /**
     * El importe se guarda cuando el administrador deja de tipear, no en cada tecla (cada guardado es un aviso y un
     * envío a la historia clínica). Cada tecla reinicia la espera de [PAUSA_DEL_IMPORTE_MS]; vive acá y no en la pantalla
     * para que un cambio de solapa no se lleve el guardado pendiente. Al vencer la espera se parte de la licencia que hay
     * guardada, no de la copia de la pantalla, así no pisa una fecha cambiada mientras tanto; y si el importe ya es ese, no guarda.
     */
    fun guardarImporte(medicoId: Id, importe: Double) {
        importesPendientes.remove(medicoId)?.cancel()
        importesPendientes[medicoId] = viewModelScope.launch {
            delay(PAUSA_DEL_IMPORTE_MS)
            val actual = admin.observarLicencias().first().firstOrNull { it.medicoId == medicoId }
            importesPendientes.remove(medicoId)
            // El guardado va en otra corrutina (guardarLicencia): una tecla nueva no cancela uno que ya salió.
            if (actual != null && actual.importe != importe) guardarLicencia(actual.copy(importe = importe))
        }
    }

    private val importesPendientes = mutableMapOf<Id, Job>()

    fun sincronizar() = viewModelScope.launch { if (sync.sincronizar()) avisar("Sincronizado") else avisarError("No se pudo sincronizar") }
}

/** Cuánto espera el campo «Importe» de la licencia después de la última tecla antes de guardar. */
private const val PAUSA_DEL_IMPORTE_MS = 800L

/** Aviso del panel de administración: [esError] lo muestra con el color de error en lugar del de éxito. */
data class Aviso(val texto: String, val esError: Boolean = false)

/** Spec 010 (RF-5): la lectura no llegó a turnos (sin red). */
private fun esSinConexionConTurnos(e: Throwable): Boolean = e is TobbException && (e.codigo == "red" || e.status == 0)
