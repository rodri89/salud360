package com.salud360.features.admin

import com.salud360.core.data.admin.PanelFotoDelMedico
import com.salud360.core.data.admin.avisoDeFoto
import com.salud360.core.data.medico.EstadoDeFoto
import com.salud360.core.data.medico.TEXTO_SIN_FOTO
import com.salud360.core.data.medico.TEXTO_FOTO_NO_SE_CARGO
import com.salud360.core.data.medico.TEXTO_FOTO_NO_DIBUJABLE
import com.salud360.core.data.repos.FotosDeMedicos
import com.salud360.core.ui.components.FotoRedonda
import com.salud360.core.ui.components.CancelButton
import com.salud360.core.ui.platform.decodificarImagenUi
import com.salud360.core.ui.platform.rememberSelectorDeImagen
import com.salud360.core.ui.theme.colorDeTextoAcento
import org.koin.compose.koinInject
import com.salud360.core.data.admin.OpcionDelSelector
import com.salud360.core.data.admin.valorDelSelector
import com.salud360.core.data.admin.opcionesDelSelector
import com.salud360.core.data.admin.idDeEtiqueta
import com.salud360.core.data.admin.avisoSinElegibles
import com.salud360.core.data.admin.AYUDA_CONTRASENA
import com.salud360.core.data.admin.contrasenaCorta
import com.salud360.core.data.admin.faltantesDelAlta
import com.salud360.core.data.admin.textoDeFaltantes
import com.salud360.core.data.admin.TEXTO_GUARDANDO
import com.salud360.core.data.admin.estadoDelIcono
import com.salud360.core.data.consultorio.telefonoDelListado
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.data.hcgeneral.historiasConPerfilDelMedico
import com.salud360.core.data.odontologia.TextosLicenciaOdontologia
import com.salud360.core.data.odontologia.PanelLicenciasOdontologia
import com.salud360.core.data.odontologia.LicenciaOdontologiaDelPanel
import com.salud360.core.data.odontologia.EstadoLicenciasOdontologia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.salud360.core.data.repos.EstadoTiposDelMedico
import com.salud360.core.data.repos.avisoDeTiposNoCargados
import com.salud360.core.data.repos.errorDelNombreDeTipo
import com.salud360.core.data.repos.hoy
import com.salud360.core.data.repos.importeEscrito
import com.salud360.core.data.repos.mostrarEnTurnosEnElAlta
import com.salud360.core.data.repos.nombreNuevoDeTipo
import com.salud360.core.data.repos.opcionesPosibles
import com.salud360.core.data.repos.puedeCambiarActivoDelUsuario
import com.salud360.core.data.repos.puedeCambiarVisible
import com.salud360.core.data.repos.puedeMarcarMostrarEnElAlta
import com.salud360.core.data.repos.puedeVerConfigDeAgenda
import com.salud360.core.data.repos.puedeVerHorarios
import com.salud360.core.data.repos.puedeVerTiposDeTurno
import com.salud360.core.data.repos.textoDelImporte
import com.salud360.core.data.repos.tiposOfrecidos
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Secretaria
import com.salud360.core.model.turnos.CondicionTipoTurno
import com.salud360.core.ui.components.AcceptButton
import com.salud360.core.ui.components.ActionRow
import com.salud360.core.ui.components.CheckboxField
import com.salud360.core.ui.components.DataTable
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.EmptyState
import com.salud360.core.ui.components.LinkButton
import com.salud360.core.ui.components.NumberField
import com.salud360.core.ui.components.PillButton
import com.salud360.core.ui.components.PlainCard
import com.salud360.core.ui.components.RadioGroupField
import com.salud360.core.ui.components.ScreenTitle
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.SelectField
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TableColumn
import com.salud360.core.ui.components.TextField
import com.salud360.core.ui.components.toDisplay
import com.salud360.core.ui.theme.Salud360Colors
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.datetime.LocalDate
import org.koin.compose.viewmodel.koinViewModel

private val SOLAPAS = listOf("Usuarios", "Médicos", "Secretarias", "Consultorios", "Especialidades", "Feriados", "Licencias", "Perfiles HC")

/** Panel de administración con solapas. */
@Composable
fun AdminScreen(onAbrirConfigMedico: (medicoId: String) -> Unit, onAbrirHorarios: (medicoId: String, consultorioId: String) -> Unit, vm: AdminViewModel = koinViewModel()) {
    var solapa by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    // Cada aviso del ViewModel se muestra una vez como snackbar y se limpia al tomarlo: el mismo texto repetido vuelve a
    // verse, y uno nuevo reemplaza al que está en pantalla.
    LaunchedEffect(vm) {
        vm.mensaje.filterNotNull().collectLatest { aviso ->
            vm.mensaje.value = null
            snackbar.showSnackbar(AvisoVisible(aviso.texto, aviso.esError))
        }
    }
    // Uno solo para todo el panel: el alta y la ficha del médico eligen el perfil de la HC general con lo mismo
    // que muestra la solapa "Perfiles HC" (RF-18).
    val perfilesVm: PerfilesHcViewModel = koinViewModel()
    // Spec 010 (RF-15b): mientras el panel está en pantalla, los avisos del estilo salen en este snackbar; si no, en `App`.
    DisposableEffect(vm) {
        vm.panelEnPantalla(true)
        onDispose { vm.panelEnPantalla(false) }
    }
    // Spec 010 (RF-15, RF-64c): salir de «Consultorios» con cambios sin guardar en el editor o con el alta a medio cargar
    // pregunta antes (`CambiosSinGuardar`); al salir, el editor se cierra. Las demás solapas cambian directo.
    val cambiarSolapa: (Int) -> Unit = { i ->
        if (i != solapa) {
            if (solapa != SOLAPA_CONSULTORIOS) solapa = i else vm.antesDeSalirDeConsultorios { vm.panelEstilo?.cerrar(); solapa = i }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle("Administración", modifier = Modifier.weight(1f))
                LinkButton("Sincronizar ahora", onClick = vm::sincronizar)
            }
            ScrollableTabRow(selectedTabIndex = solapa, edgePadding = 0.dp, containerColor = Color.Transparent) {
                SOLAPAS.forEachIndexed { i, t -> Tab(selected = solapa == i, onClick = { cambiarSolapa(i) }, text = { Text(t) }) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (solapa) {
                    0 -> UsuariosTab(vm, perfilesVm)
                    1 -> MedicosTab(vm, perfilesVm, onAbrirConfigMedico, onAbrirHorarios)
                    2 -> SecretariasTab(vm)
                    SOLAPA_CONSULTORIOS -> ConsultoriosTab(vm, snackbar)
                    4 -> EspecialidadesTab(vm)
                    5 -> FeriadosTab(vm)
                    6 -> LicenciasTab(vm)
                    7 -> PerfilesHcTab(perfilesVm)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        SnackbarDelPanel(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

private const val SOLAPA_CONSULTORIOS = 3

/** Los avisos del panel (verde o rojo). Spec 010 (T21): también dentro del editor de consultorio, que tapa el de atrás. */
@Composable
internal fun SnackbarDelPanel(snackbar: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(snackbar, modifier) { data ->
        val esError = (data.visuals as? AvisoVisible)?.esError == true
        Snackbar(
            data,
            containerColor = if (esError) MaterialTheme.colorScheme.error else Salud360Colors.SuccessDark,
            contentColor = Color.White,
            dismissActionContentColor = Color.White,
        )
    }
}

/** El aviso tal como lo muestra el snackbar: los errores duran más y se pueden cerrar a mano. */
private class AvisoVisible(override val message: String, val esError: Boolean) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = esError
    override val duration: SnackbarDuration = if (esError) SnackbarDuration.Long else SnackbarDuration.Short
}

@Composable
private fun UsuariosTab(vm: AdminViewModel, perfilesVm: PerfilesHcViewModel) {
    val usuarios by vm.usuarios.collectAsState()
    val perfiles by perfilesVm.state.collectAsState()
    // Spec 106 (RF-26): el perfil elegido de cada HC con perfiles, por código.
    var perfilIds by remember { mutableStateOf(emptyMap<String, Long?>()) }
    val guardandoUsuarios by vm.guardandoUsuarios.collectAsState()
    var nombre by remember { mutableStateOf("") }
    var apellido by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rol by remember { mutableStateOf(Rol.MEDICO) }
    // Spec 007 (RF-1, RF-10): solo lo elegible, elegido por identidad y con nombres repetidos distinguibles.
    val opcionesEspecialidad = opcionesDelSelector(vm.especialidadesElegibles.collectAsState().value)
    val opcionesConsultorio = opcionesDelSelector(vm.consultoriosElegibles.collectAsState().value)
    val avisoDeOtroTurnos by vm.avisoDeOtroTurnos.collectAsState()
    var consultorioId by remember { mutableStateOf<String?>(null) }
    var especialidadId by remember { mutableStateOf<String?>(null) }
    // Por defecto sin agenda y sin publicar: el que se da de alta desde acá suele ser el que solo usa
    // historia clínica, y aparecer para pedir turno sin horarios cargados confunde al paciente.
    var tieneAgenda by remember { mutableStateOf(false) }
    var mostrarEnTurnos by remember { mutableStateOf(false) }
    var hcElegidas by remember { mutableStateOf(emptySet<String>()) }
    val esMedico = rol == Rol.MEDICO
    // RF-12: sin especialidades o consultorios elegibles no se puede dar de alta un médico (sí una secretaria o un administrador).
    val sinElegibles = avisoSinElegibles(rol, opcionesEspecialidad.isNotEmpty(), opcionesConsultorio.isNotEmpty())
    // Lo que se exige es lo de siempre; la lista de faltantes lo dice debajo del botón.
    val faltantes = faltantesDelAlta(nombre, apellido, email, password, esMedico, especialidadId, consultorioId)
    val completo = faltantes.isEmpty() && (!esMedico || sinElegibles == null)
    SectionCard("Nuevo usuario", collapsible = false) {
        Text("El alta se hace en turnos, que es donde vive la contraseña con la que se entra a la app y a la historia clínica.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField("Nombre", nombre, { nombre = it }, Modifier.weight(1f))
            TextField("Apellido", apellido, { apellido = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField("Mail", email, { email = it }, Modifier.weight(1f), keyboardType = KeyboardType.Email)
            // El recordatorio del mínimo, siempre a la vista; en rojo si lo escrito no llega.
            val corta = contrasenaCorta(password)
            androidx.compose.material3.OutlinedTextField(
                password, { password = it }, label = { Text("Contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true,
                isError = corta, supportingText = { Text(AYUDA_CONTRASENA, color = if (corta) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                modifier = Modifier.weight(1f),
            )
        }
        RadioGroupField("Rol", rol.etiqueta(), Rol.entries.map { it.etiqueta() }, { v -> rol = Rol.entries.first { it.etiqueta() == v } })
        if (esMedico) {
            // Las dos son obligatorias del otro lado. El consultorio es dónde figura, no dónde
            // atiende: el que solo usa historia clínica no tiene horarios en ninguno.
            avisoDeOtroTurnos?.let { Text(it, color = Salud360Colors.Danger) }
            sinElegibles?.let { Text(it, color = Salud360Colors.Danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectField("Especialidad (turnos)", valorDelSelector(especialidadId, opcionesEspecialidad, emptyMap()), opcionesEspecialidad.map { it.etiqueta },
                    { v -> especialidadId = idDeEtiqueta(v, opcionesEspecialidad) }, Modifier.weight(1f))
                SelectField("Consultorio", valorDelSelector(consultorioId, opcionesConsultorio, emptyMap()), opcionesConsultorio.map { it.etiqueta },
                    { v -> consultorioId = idDeEtiqueta(v, opcionesConsultorio) }, Modifier.weight(1f))
            }
            Text("Historias clínicas habilitadas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.especialidadesHc.forEach { (codigo, nombreHc) ->
                    CheckboxField(nombreHc, codigo in hcElegidas, { marcada -> hcElegidas = if (marcada) hcElegidas + codigo else hcElegidas - codigo })
                }
            }
            historiasConPerfilDelMedico(hcElegidas).forEach { codigo ->
                val hc = perfiles.de(codigo)
                PerfilDeHc(hc, perfiles.cargando, perfilIds[codigo], "Sin conexión con la ${hc.nombre}: el perfil se le asigna después, en Perfiles HC.") {
                    perfilIds = perfilIds + (codigo to it)
                }
            }
            CheckboxField("Tiene agenda de turnos", tieneAgenda, { tieneAgenda = it; mostrarEnTurnos = mostrarEnTurnosEnElAlta(esMedico, it, mostrarEnTurnos) })
            // Ofrecerse para pedir turno solo tiene sentido con agenda (RF-14): la regla está en AgendaDelMedico.
            CheckboxField("Mostrar para pedir turno", mostrarEnTurnosEnElAlta(esMedico, tieneAgenda, mostrarEnTurnos), { mostrarEnTurnos = it }, enabled = puedeMarcarMostrarEnElAlta(tieneAgenda))
        }
        ActionRow {
            PillButton("Crear usuario", enabled = completo, onClick = {
                // Solo los de las HC tildadas (el VM también lo controla).
                val elegidos = if (esMedico) perfilIds.filterKeys { it in hcElegidas } else emptyMap()
                // Spec 007: el formulario se vacía solo si el alta salió (si se frenó por RF-11 o falló, queda lo escrito).
                vm.crearUsuario(
                    nombre, apellido, email, password, rol, especialidadId, consultorioId, mostrarEnTurnos, hcElegidas.toList(),
                    tieneAgenda = tieneAgenda, perfiles = elegidos,
                ) {
                    nombre = ""; apellido = ""; email = ""; password = ""
                    especialidadId = null; consultorioId = null; tieneAgenda = false; mostrarEnTurnos = false; hcElegidas = emptySet(); perfilIds = emptyMap()
                }
            })
        }
        if (!completo) textoDeFaltantes(faltantes)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    DataTable(
        columns = listOf(TableColumn("Apellido y nombre", 240.dp), TableColumn("Mail", 260.dp), TableColumn("Rol", 110.dp), TableColumn("Activo", 80.dp)),
        rows = usuarios, cells = { u -> listOf(u.nombreCompleto, u.email, u.rol.etiqueta(), if (u.activo) "Sí" else "No") },
        // Solo el médico tiene «activo» en turnos (el de secretarias y administradores es siempre 1): para ellos no hay botón.
        trailing = { u ->
            if (puedeCambiarActivoDelUsuario(u.rol)) {
                LinkButton(if (u.activo) "Desactivar" else "Activar", onClick = { vm.cambiarActivoUsuario(u, !u.activo) }, enabled = u.id !in guardandoUsuarios)
            }
        },
    )
}

fun Rol.etiqueta() = when (this) { Rol.ADMIN -> "Administrador"; Rol.MEDICO -> "Médico"; Rol.SECRETARIA -> "Secretaria" }

@Composable
private fun MedicosTab(vm: AdminViewModel, perfilesVm: PerfilesHcViewModel, onConfig: (String) -> Unit, onHorarios: (String, String) -> Unit) {
    val medicos by vm.medicosActivos.collectAsState()
    val consultorios by vm.consultorios.collectAsState()
    val especialidades by vm.especialidades.collectAsState()
    // Spec 007 (RF-1, RF-7, RF-10): los selectores de la tarjeta ofrecen solo lo elegible; lo que el médico ya tenía y no es
    // elegible se sigue viendo por su nombre.
    val opcionesEspecialidad = opcionesDelSelector(vm.especialidadesElegibles.collectAsState().value)
    val opcionesConsultorio = opcionesDelSelector(vm.consultoriosElegibles.collectAsState().value)
    val nombres = especialidades.associate { it.id to it.nombre } + consultorios.associate { it.id to it.nombre }
    val avisoDeOtroTurnos by vm.avisoDeOtroTurnos.collectAsState()
    avisoDeOtroTurnos?.let { Text(it, color = Salud360Colors.Danger) }
    val perfiles by perfilesVm.state.collectAsState()
    // Lo que respondió cada HC al cambiar un perfil desde una ficha (RF-13).
    perfiles.mensajes.forEach { Text(it, color = Salud360Colors.Indigo) }
    if (medicos.isEmpty()) EmptyState("No hay médicos activos. Creá un usuario con rol Médico.")
    medicos.forEach { m ->
        MedicoCard(m, vm, perfiles, perfilesVm, opcionesConsultorio, opcionesEspecialidad, nombres, onConfig, onHorarios)
    }
    // Spec 013 (RF-8): la confirmación de «Quitar foto» es una sola para todo el panel.
    vm.panelFoto?.let { panel ->
        val pregunta by panel.pregunta.collectAsState()
        pregunta?.let { p -> ConfirmDialog(p.confirmar, p.texto, onConfirm = panel::confirmar, onDismiss = panel::cancelar, confirmText = p.confirmar, dismissText = p.cancelar, destructive = true) }
    }
}

/**
 * Spec 013 (plan §8; RF-1 a RF-6, RF-8, RF-10, RF-12): la foto del médico en su tarjeta. Muestra la vigente (o «Sin foto», «No
 * se pudo cargar la foto» o el aviso de formato), la imagen elegida en la vista previa redonda y recortada al centro, como se
 * va a ver, y las acciones. Las reglas están en `PanelFotoDelMedico` (core/data, con tests).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeccionDeFotoDelMedico(m: Medico, panel: PanelFotoDelMedico) {
    val fotos = koinInject<FotosDeMedicos>()
    val vigente by remember(m.id) { fotos.observar(m.id) }.collectAsState(EstadoDeFoto.Cargando)
    val e by remember(m.id) { panel.estado(m.id) }.collectAsState(null)
    val estado = e ?: return
    val nombre = "${m.nombre} ${m.apellido}".trim()
    // RF-4, RF-5: además de la cabecera, la imagen tiene que poder abrirse (la decodifica la plataforma).
    val elegir = rememberSelectorDeImagen { archivo, bytes -> panel.elegirImagen(m.id, archivo, bytes, sePudoAbrir = decodificarImagenUi(bytes) != null) }
    Text("Foto", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FotoRedonda((vigente as? EstadoDeFoto.Lista)?.bytes, nombre, size = 72)
            when (vigente) {
                EstadoDeFoto.SinFoto -> Text(TEXTO_SIN_FOTO, style = MaterialTheme.typography.bodySmall)
                EstadoDeFoto.Cargando -> Text("Cargando…", style = MaterialTheme.typography.bodySmall)
                EstadoDeFoto.NoSeCargo -> Text(TEXTO_FOTO_NO_SE_CARGO, style = MaterialTheme.typography.bodySmall, color = Salud360Colors.Warning)
                EstadoDeFoto.NoDibujable -> Text(TEXTO_FOTO_NO_DIBUJABLE, style = MaterialTheme.typography.bodySmall, color = Salud360Colors.Warning)
                is EstadoDeFoto.Lista -> Unit
            }
        }
        estado.imagen?.let { img ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // La vista previa como en la barra lateral: redonda y recortada al centro (RF-4).
                if (img.valida) FotoRedonda(img.bytes, nombre, size = 72)
                Column(Modifier.weight(1f, fill = false)) {
                    Text(img.nombre, fontWeight = FontWeight.SemiBold)
                    Text(img.avisoDeFoto, style = MaterialTheme.typography.bodySmall, color = if (img.valida) MaterialTheme.colorScheme.onSurfaceVariant else Salud360Colors.Danger)
                }
            }
        }
    }
    if (estado.guardando) Text(TEXTO_GUARDANDO, color = colorDeTextoAcento(), fontWeight = FontWeight.SemiBold)
    estado.avisoSinConexion?.let { Text(it, color = Salud360Colors.Warning) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AcceptButton("Elegir imagen", onClick = elegir, enabled = estado.puedeElegir)
        PillButton("Subir foto", onClick = { panel.subir(m.id) }, enabled = estado.puedeSubir)
        if (estado.imagen != null) LinkButton("Descartar imagen", onClick = { panel.descartarImagen(m.id) })
        if (estado.tieneFoto) CancelButton("Quitar foto", onClick = { panel.pedirQuitar(m.id) }, enabled = estado.puedeQuitar)
    }
}

/**
 * Perfil de una HC en el alta y en la ficha del médico (RF-18; spec 106, RF-26: uno por HC con perfiles); sin conexión, o
 * sin esa HC en el entorno, no se puede elegir (RF-14, 106 RF-18).
 */
@Composable
private fun PerfilDeHc(hc: PerfilesDeHc, cargando: Boolean, actual: Long?, avisoSinConexion: String, onElegir: (Long?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Perfil de la ${hc.nombre}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectorPerfil(actual, hc.perfiles, !cargando && !hc.sinConexion, onElegir)
    }
    if (hc.sinConexion) Text(avisoSinConexion, style = MaterialTheme.typography.bodyMedium, color = Salud360Colors.Warning)
}

@Composable
private fun MedicoCard(
    m: Medico,
    vm: AdminViewModel,
    perfiles: PerfilesHcUi,
    perfilesVm: PerfilesHcViewModel,
    consultorios: List<OpcionDelSelector>,
    especialidades: List<OpcionDelSelector>,
    nombres: Map<String, String>,
    onConfig: (String) -> Unit,
    onHorarios: (String, String) -> Unit,
) {
    val guardandoAgenda by vm.guardandoAgenda.collectAsState()
    val guardandoHc by vm.guardandoHc.collectAsState()
    SectionCard(m.nombreCompleto, initiallyExpanded = false, trailing = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (m.tieneTurnos) StatusChip("Turnos", Salud360Colors.TealStart)
            m.especialidadesHc.forEach { StatusChip(vm.especialidadesHc.firstOrNull { e -> e.first == it }?.second ?: it, Salud360Colors.especialidad(it)) }
        }
    }) {
        // Spec 013: la foto del médico (se guarda en turnos, como la de la web).
        vm.panelFoto?.let { panel ->
            SeccionDeFotoDelMedico(m, panel)
            HorizontalDivider()
        }
        Text("Historias clínicas habilitadas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Se guardan en turnos (el dueño del dato): la casilla muestra lo guardado y vuelve sola si turnos no confirma.
        // Quietas mientras su pedido está en vuelo, para no mandar dos listas pisadas.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            vm.especialidadesHc.forEach { (codigo, nombre) ->
                CheckboxField(nombre, codigo in m.especialidadesHc, { vm.setEspecialidadHc(m, codigo, it) }, enabled = m.id !in guardandoHc)
            }
        }
        // Uno por HC con perfiles, cada uno con lo suyo (106 RF-26): cambiar uno no toca el otro.
        historiasConPerfilDelMedico(m.especialidadesHc).forEach { codigo ->
            // El mismo de "Perfiles HC": por número de turnos, también si la web todavía no lo tiene vinculado.
            perfiles.medicosDe(codigo).firstOrNull { it.medicoId == m.id }?.let { asignable ->
                val hc = perfiles.de(codigo)
                PerfilDeHc(hc, perfiles.cargando, asignable.perfilId, "Sin conexión con la ${hc.nombre}: el perfil no se puede cambiar ahora.") {
                    perfilesVm.asignar(codigo, asignable, it)
                }
                PerfilWeb(codigo, asignable.perfilWeb)
            }
        }
        HorizontalDivider()
        // Los dos interruptores escriben en turnos (el dueño del dato) y muestran lo guardado: si turnos no
        // confirma, vuelven solos y `mensaje` dice por qué. Quietos mientras su pedido está en vuelo.
        val guardando = m.id in guardandoAgenda
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Switch(checked = m.tieneTurnos, onCheckedChange = { vm.cambiarAgenda(m, it) }, enabled = !guardando)
            Text("Tiene agenda de turnos")
            Switch(checked = m.visibleEnTurnos, onCheckedChange = { vm.cambiarVisible(m, it) }, enabled = !guardando && puedeCambiarVisible(m.tieneTurnos, m.visibleEnTurnos))
            Text("Visible para pacientes en la web")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SelectField("Consultorio", valorDelSelector(m.consultorioId, consultorios, nombres), consultorios.map { it.etiqueta },
                { v -> vm.cambiarConsultorioDelMedico(m, idDeEtiqueta(v, consultorios)) }, Modifier.weight(1f))
            SelectField("Especialidad (turnos)", valorDelSelector(m.especialidadId, especialidades, nombres), especialidades.map { it.etiqueta },
                { v -> vm.cambiarEspecialidadDelMedico(m, idDeEtiqueta(v, especialidades)) }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField("Teléfono", m.telefono, { vm.guardarMedico(m.copy(telefono = it)) }, Modifier.weight(1f))
            TextField("Mail de contacto", m.mail, { vm.guardarMedico(m.copy(mail = it)) }, Modifier.weight(1f))
        }
        if (puedeVerTiposDeTurno(m.tieneTurnos, m.id)) TiposDeTurnoDelMedico(m, vm)
        val verConfig = puedeVerConfigDeAgenda(m.tieneTurnos)
        val verHorarios = puedeVerHorarios(m.tieneTurnos, m.consultorioId)
        if (verConfig || verHorarios) ActionRow {
            if (verConfig) AcceptButton("Módulos y configuración", onClick = { onConfig(m.id) })
            if (verHorarios) AcceptButton("Horarios", onClick = { onHorarios(m.id, m.consultorioId!!) })
        }
    }
}

/**
 * Sección «Tipos de turno» de la tarjeta del médico (solo administrador). `SectionCard` no compone su contenido mientras
 * está cerrado, así que los tipos se piden a turnos recién cuando el administrador la abre —uno por médico, no uno por
 * tarjeta al abrir la pestaña—. Las reglas están en `TiposDeTurnoDelMedico` (core/data); acá solo se muestran.
 */
@Composable
private fun TiposDeTurnoDelMedico(m: Medico, vm: AdminViewModel) {
    SectionCard("Tipos de turno", initiallyExpanded = false) {
        val estados by vm.tiposDelMedico.collectAsState()
        LaunchedEffect(m.id) { vm.cargarTiposDelMedico(m.id) }
        when (val estado = estados[m.id]) {
            null, EstadoTiposDelMedico.Cargando -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Cargando los tipos de turno…")
            }
            is EstadoTiposDelMedico.Error -> {
                Text(avisoDeTiposNoCargados(estado.motivo), color = MaterialTheme.colorScheme.error)
                ActionRow { AcceptButton("Reintentar", onClick = { vm.cargarTiposDelMedico(m.id) }) }
            }
            is EstadoTiposDelMedico.Listo -> TiposDeTurnoListos(m, estado, vm)
        }
    }
}

@Composable
private fun TiposDeTurnoListos(m: Medico, estado: EstadoTiposDelMedico.Listo, vm: AdminViewModel) {
    val catalogo by vm.catalogoTipos.collectAsState()
    val guardandoTipos by vm.guardandoTipos.collectAsState()
    val creandoTipo by vm.creandoTipo.collectAsState()
    var nuevoTipo by remember { mutableStateOf("") }
    // Se guarda en turnos y lo editado queda en pantalla hasta que turnos confirma: mientras tanto, controles quietos.
    val guardando = m.id in guardandoTipos
    val ofrecidos = tiposOfrecidos(catalogo)
    Text(
        "Tildá los tipos que atiende este médico. Cada uno puede ofrecerse siempre, solo en la primera consulta o solo en las consultas de seguimiento.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (ofrecidos.isEmpty()) Text("Todavía no hay tipos de turno. Creá el primero más abajo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    ofrecidos.forEach { tipo ->
        val e = estado.editor.estadoDe(tipo.id)
        CheckboxField(tipo.nombre, e.habilitado, { vm.alternarTipoDelMedico(m.id, tipo.id, it) }, enabled = !guardando)
        // Como en la web: las opciones y la condición aparecen solo con el tipo tildado.
        if (e.habilitado) Column(Modifier.padding(start = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectField(
                "Se ofrece", e.condicion.etiqueta, CondicionTipoTurno.entries.map { it.etiqueta },
                { v -> CondicionTipoTurno.entries.firstOrNull { it.etiqueta == v }?.let { vm.cambiarCondicionDelTipo(m.id, tipo.id, it) } },
                Modifier.fillMaxWidth(), readOnly = guardando, allowEmpty = false,
            )
            val posibles = opcionesPosibles(catalogo, tipo.id)
            if (posibles.isNotEmpty()) {
                Text("Opciones que se eligen al confirmar el turno", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    posibles.forEach { o ->
                        CheckboxField(o.nombre, o.id in e.opciones, { vm.alternarOpcionDelTipo(m.id, tipo.id, o.id, it) }, enabled = !guardando)
                    }
                }
            }
        }
    }
    // Avisos del último guardado (p. ej. un tipo quitado que sigue con horarios): no son un error, quedan visibles hasta la próxima edición.
    estado.avisos.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    ActionRow { PillButton("Guardar tipos de turno", enabled = estado.hayCambios && !guardando, onClick = { vm.guardarTiposDelMedico(m.id) }) }
    HorizontalDivider()
    TextField(
        "Nuevo tipo de turno", nuevoTipo, { nuevoTipo = it }, Modifier.fillMaxWidth(),
        isError = errorDelNombreDeTipo(nuevoTipo) != null, supportingText = errorDelNombreDeTipo(nuevoTipo),
    )
    ActionRow {
        PillButton("Crear", enabled = nombreNuevoDeTipo(nuevoTipo) != null && !creandoTipo, onClick = { vm.crearTipoTurno(nuevoTipo) { nuevoTipo = "" } })
    }
}

@Composable
private fun SecretariasTab(vm: AdminViewModel) {
    val secretarias by vm.secretarias.collectAsState()
    val medicos by vm.medicos.collectAsState()
    val consultorios by vm.consultorios.collectAsState()
    if (secretarias.isEmpty()) EmptyState("Todavía no hay secretarias. Creá un usuario con rol Secretaria.")
    secretarias.forEach { s ->
        SectionCard("${s.apellido}, ${s.nombre}", initiallyExpanded = false) {
            Text("Consultorios que administra", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                consultorios.forEach { c -> CheckboxField(c.nombre, c.id in s.consultorioIds, { on -> vm.guardarSecretaria(s.copy(consultorioIds = if (on) s.consultorioIds + c.id else s.consultorioIds - c.id)) }) }
            }
            Text("Médicos a los que asiste (historia clínica)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                medicos.forEach { m -> CheckboxField(m.nombreCompleto, m.id in s.medicoIds, { on -> vm.guardarSecretaria(s.copy(medicoIds = if (on) s.medicoIds + m.id else s.medicoIds - m.id)) }) }
            }
        }
    }
}

/**
 * Spec 010 (T21, RF-55): las columnas de «Consultorios». Con las acciones (184 dp) y los márgenes de la fila (16) suman 754 dp:
 * entran sin desplazar en la web con 1024 px de ventana (880 dp útiles con la barra lateral) y en una tablet de 800 dp (768
 * útiles; `MainShell` muestra la barra lateral recién desde 840). Por debajo de 600 dp, la compacta.
 */
private val COLUMNAS_CONSULTORIOS = listOf(
    TableColumn("Id", 48.dp), TableColumn("Consultorio", 130.dp), TableColumn("Dirección", 120.dp),
    TableColumn("Teléfono", 96.dp), TableColumn("Estado", 88.dp), TableColumn("Ícono", 72.dp),
)
private val ANCHO_COMPACTO_CONSULTORIOS = 600.dp

/** Spec 010 (T19): «Nuevo consultorio» con `FormularioDeAlta`; se vacía solo si el paso 1 salió bien (RF-64). */
@Composable
private fun NuevoConsultorio(formulario: com.salud360.core.data.admin.FormularioDeAlta) {
    val alta by formulario.estado.collectAsState()
    val pregunta by formulario.pregunta.collectAsState()
    SectionCard("Nuevo consultorio", collapsible = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField("Nombre", alta.nombre, { formulario.cambiarDato(com.salud360.core.data.consultorio.CampoDeDatos.NOMBRE, it) }, Modifier.weight(1f), readOnly = alta.agregando)
            TextField("Dirección", alta.direccion, { formulario.cambiarDato(com.salud360.core.data.consultorio.CampoDeDatos.DIRECCION, it) }, Modifier.weight(1f), readOnly = alta.agregando)
            TextField("Teléfono", alta.telefono, { formulario.cambiarDato(com.salud360.core.data.consultorio.CampoDeDatos.TELEFONO, it) }, Modifier.weight(0.7f), keyboardType = KeyboardType.Phone, readOnly = alta.agregando)
        }
        alta.avisoDelTelefono?.let { Text(it, color = Salud360Colors.Danger) }
        alta.avisoDeReactivacionPrevia?.let { Text(it, color = Salud360Colors.Warning) }
        // RF-62, RF-63: el ícono y los colores, opcionales; los colores arrancan en los de la app.
        SectionCard("Ícono y colores (opcional)", initiallyExpanded = alta.estiloTocado || alta.imagen != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // RF-64b: mientras se agrega, el formulario queda quieto.
                SeccionDeIcono(alta.imagen, habilitado = !alta.agregando, onElegida = formulario::elegirImagen, onDescartar = formulario::descartarImagen)
                EditorDeColores(alta.valores, alta.erroresDeColor, soloLectura = alta.agregando, onColor = formulario::cambiarColor, onTipoDeLetra = formulario::cambiarTipoDeLetra)
                alta.avisosDeContraste.forEach { Text("⚠ $it", color = Salud360Colors.Warning) }
                ActionRow { LinkButton("Restablecer los colores de la app", onClick = formulario::restablecerColores, enabled = !alta.agregando) }
                val vista = alta.imagen?.takeIf { it.valida }?.let { remember(it) { com.salud360.core.ui.platform.decodificarImagenUi(it.bytes) } }
                VistasPrevias(alta.valores, alta.nombre.ifBlank { "Consultorio nuevo" }, vista)
            }
        }
        ActionRow {
            AcceptButton(if (alta.agregando) "Agregando…" else "Agregar en turnos", enabled = alta.puedeAgregar, onClick = formulario::agregar)
        }
    }
    pregunta?.let { p ->
        ConfirmDialog("Consultorio sin agregar", p.texto, onConfirm = formulario::confirmar, onDismiss = formulario::cancelar, confirmText = p.confirmar, dismissText = p.cancelar, destructive = true)
    }
}

/**
 * Spec 007 (T9b): los consultorios **de turnos**. Todo se pide a turnos y la lista cambia con su respuesta (nada local, RF-44);
 * las reglas están en `PanelConsultorios` (core/data, con tests). La foto y el estilo no se piden ni se cambian.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsultoriosTab(vm: AdminViewModel, snackbar: SnackbarHostState) {
    val panel = vm.panelConsultorios
    val consultorios by vm.consultoriosDeLaPestania.collectAsState()
    val agregando by panel.agregando.collectAsState()
    val enCurso by panel.enCurso.collectAsState()
    val confirmacion by panel.confirmacion.collectAsState()
    val actualizando by vm.actualizandoCatalogos.collectAsState()
    val avisoDeOtroTurnos by vm.avisoDeOtroTurnos.collectAsState()
    var nombre by remember { mutableStateOf("") }
    var direccion by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    avisoDeOtroTurnos?.let { Text(it, color = Salud360Colors.Danger) }
    ActionRow { AcceptButton(if (actualizando) "Actualizando…" else "Actualizar", enabled = !actualizando, onClick = vm::actualizarCatalogos) }
    val formulario = vm.formularioDeAlta
    // Spec 010 (T19, T21): con el editor, el alta va por `FormularioDeAlta` (tres pasos, con ícono y colores).
    if (formulario != null) NuevoConsultorio(formulario) else SectionCard("Nuevo consultorio", collapsible = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField("Nombre", nombre, { nombre = it }, Modifier.weight(1f))
            TextField("Dirección", direccion, { direccion = it }, Modifier.weight(1f))
            TextField("Teléfono", telefono, { telefono = it }, Modifier.weight(0.7f), keyboardType = KeyboardType.Phone)
        }
        panel.avisoDelTelefono(telefono)?.let { Text(it, color = Salud360Colors.Danger) }
        // Los campos se vacían solo si turnos lo agregó o lo reactivó.
        ActionRow {
            AcceptButton(
                if (agregando) "Agregando…" else "Agregar en turnos",
                enabled = panel.puedeAgregar(nombre, direccion, telefono) && !agregando,
                onClick = { panel.agregar(nombre, direccion, telefono) { nombre = ""; direccion = ""; telefono = "" } },
            )
        }
    }
    if (consultorios.isEmpty()) EmptyState("No hay consultorios de este turnos. Tocá Actualizar.")
    // Spec 010 (T21; RF-54, RF-55, RF-56): Id, Consultorio, Dirección, Teléfono, Estado e Ícono (miniatura); las acciones
    // «Editar»/«Ver» y «Desactivar/Activar» quedan fijas a la derecha, y en un teléfono la fila va en dos líneas (Id y nombre
    // arriba con las acciones). «Editar» abre el editor en un diálogo. Al abrir la solapa se bajan los íconos que cambiaron (RF-4c).
    val panelEstilo = vm.panelEstilo
    val enCursoDelEditor by (panelEstilo?.enCurso ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet())).collectAsState()
    LaunchedEffect(Unit) { vm.refrescarIconosDelPanel() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // En la compacta las dos acciones van una debajo de la otra.
        val compacta = maxWidth < ANCHO_COMPACTO_CONSULTORIOS
        DataTable(
            columns = COLUMNAS_CONSULTORIOS,
            rows = consultorios,
            cells = { c ->
                val guardando = c.id in enCurso || c.id in enCursoDelEditor
                listOf(
                    TobbIds.numero(c.id)?.toString().orEmpty(), c.nombre, c.direccion, telefonoDelListado(c.telefono),
                    if (guardando) TEXTO_GUARDANDO else if (c.activo) "Activo" else "Inactivo", textoCortoDelIcono(estadoDelIcono(c)),
                )
            },
            trailingWidth = if (compacta) 112.dp else 184.dp,
            accionesFijas = true,
            anchoCompacto = ANCHO_COMPACTO_CONSULTORIOS,
            columnasPrincipales = 2,
            celdasPropias = if (panelEstilo != null) mapOf(5 to { c: Consultorio -> MiniaturaDelIcono(c, vm, estadoDelIcono(c)) }) else emptyMap(),
            trailing = { c ->
                FlowRow(verticalArrangement = Arrangement.Center) {
                    if (panelEstilo != null) LinkButton(if (c.activo) "Editar" else "Ver", onClick = { panelEstilo.abrir(c.id) })
                    // RF-56c: pasa antes por el editor (cambios sin guardar, guardado en curso).
                    LinkButton(if (c.activo) "Desactivar" else "Activar", onClick = { vm.pedirCambioConsultorio(c) }, enabled = c.id !in enCurso && c.id !in enCursoDelEditor)
                }
            },
        )
    }
    if (panelEstilo != null) EditorDeConsultorioDialog(panelEstilo, vm, snackbar)
    confirmacion?.let { c ->
        ConfirmDialog("Desactivar «${c.nombre}»", c.texto, onConfirm = panel::confirmar, onDismiss = panel::cancelar, confirmText = "Desactivar", destructive = true)
    }
}

/**
 * Spec 007 (T9): las especialidades **de turnos**. Todo se pide a turnos y la lista cambia con su respuesta (nada local);
 * las reglas (duplicado, confirmación, en curso, avisos) están en `PanelEspecialidades` (core/data, con tests).
 */
@Composable
private fun EspecialidadesTab(vm: AdminViewModel) {
    val panel = vm.panelEspecialidades
    val filas by vm.especialidadesDeLaPestania.collectAsState()
    val agregando by panel.agregando.collectAsState()
    val enCurso by panel.enCurso.collectAsState()
    val confirmacion by panel.confirmacion.collectAsState()
    val actualizando by vm.actualizandoCatalogos.collectAsState()
    val avisoDeOtroTurnos by vm.avisoDeOtroTurnos.collectAsState()
    var nombre by remember { mutableStateOf("") }
    avisoDeOtroTurnos?.let { Text(it, color = Salud360Colors.Danger) }
    ActionRow { AcceptButton(if (actualizando) "Actualizando…" else "Actualizar", enabled = !actualizando, onClick = vm::actualizarCatalogos) }
    SectionCard("Nueva especialidad", collapsible = false) {
        TextField("Nombre", nombre, { nombre = it }, Modifier.fillMaxWidth())
        // El campo se vacía solo si turnos la agregó o la reactivó (RF-14, RF-19).
        ActionRow { AcceptButton(if (agregando) "Agregando…" else "Agregar en turnos", enabled = panel.puedeAgregar(nombre) && !agregando, onClick = { panel.agregar(nombre) { nombre = "" } }) }
    }
    if (filas.isEmpty()) EmptyState("No hay especialidades de este turnos. Tocá Actualizar.")
    DataTable(
        columns = listOf(TableColumn("Especialidad", 280.dp), TableColumn("Estado", 120.dp)),
        rows = filas, cells = { f -> listOf(f.nombre, f.estado) },
        trailing = { f -> LinkButton(if (f.activo) "Desactivar" else "Activar", onClick = { panel.pedirCambio(f) }, enabled = f.id !in enCurso) },
    )
    confirmacion?.let { c ->
        ConfirmDialog("Desactivar «${c.nombre}»", c.texto, onConfirm = panel::confirmar, onDismiss = panel::cancelar, confirmText = "Desactivar", destructive = true)
    }
}

@Composable
private fun FeriadosTab(vm: AdminViewModel) {
    val feriados by vm.feriados.collectAsState()
    var fecha by remember { mutableStateOf<LocalDate?>(null) }
    var descripcion by remember { mutableStateOf("") }
    SectionCard("Nuevo feriado", collapsible = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DateField("Fecha", fecha, { fecha = it }, Modifier.width(200.dp))
            TextField("Descripción", descripcion, { descripcion = it }, Modifier.weight(1f))
            AcceptButton("Agregar", enabled = fecha != null, onClick = { fecha?.let { vm.agregarFeriado(it, descripcion) }; fecha = null; descripcion = "" })
        }
    }
    DataTable(
        columns = listOf(TableColumn("Fecha", 140.dp), TableColumn("Descripción", 300.dp)),
        rows = feriados.filter { it.fecha >= hoy().let { h -> LocalDate(h.year, 1, 1) } }, cells = { f -> listOf(f.fecha.toDisplay(), f.descripcion) },
        trailing = { f -> LinkButton("Quitar", onClick = { vm.eliminarFeriado(f) }) },
    )
}

@Composable
private fun LicenciasTab(vm: AdminViewModel) {
    val medicos by vm.medicosActivos.collectAsState()
    val licencias by vm.licenciasVisibles.collectAsState()
    val guardandoLicencias by vm.guardandoLicencias.collectAsState()
    // La licencia es el permiso para entrar a una historia clínica, así que solo tiene sentido para
    // los médicos que tienen alguna habilitada. Al resto no se les cobra ni se les vence nada.
    val conHc = medicos.filter { it.especialidadesHc.isNotEmpty() }
    Text("La licencia controla el acceso del médico a la historia clínica (vencida = no puede ingresar; aviso = se le muestra un recordatorio).", style = MaterialTheme.typography.bodyMedium)
    if (conHc.isEmpty()) {
        Text("Ningún médico tiene historia clínica habilitada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    conHc.forEach { m ->
        val l = licencias.firstOrNull { it.medicoId == m.id }
        PlainCard {
            // Primera línea: quién es y cómo está. Los controles van debajo, así ninguno pisa a otro en un ancho angosto.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(m.nombreCompleto, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (l == null) {
                    StatusChip("Sin dato", Salud360Colors.Grey)
                } else {
                    val vencida = runCatching { LocalDate.parse(l.fechaExpiracion) < hoy() }.getOrDefault(false)
                    StatusChip(if (!l.activo || vencida) "Vencida" else "Vigente", if (!l.activo || vencida) Salud360Colors.Danger else Salud360Colors.Success)
                }
            }
            if (l == null) {
                // Sin dato no se inventa una fecha: antes se mostraba la de hoy, que se leía como si la licencia
                // venciera hoy. La licencia vive en la base de la historia clínica y la app todavía no la trae.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sin licencia cargada", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    // Sin licencia el médico no entra a la historia clínica, así que darla de alta es
                    // parte de habilitarlo y tiene que poder hacerse desde acá.
                    TextButton(onClick = { vm.nuevaLicencia(m.id) }) { Text("Cargar licencia") }
                }
            } else {
                // Cada cambio se guarda y avisa por el snackbar del panel. El importe se guarda cuando se deja de tipear
                // (AdminViewModel.guardarImporte), no en cada tecla.
                var importe by remember { mutableStateOf(textoDelImporte(l.importe, "")) }
                LaunchedEffect(l.importe) { importe = textoDelImporte(l.importe, importe) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateField("Vence", runCatching { LocalDate.parse(l.fechaExpiracion) }.getOrNull(), { it?.let { d -> vm.guardarLicencia(l.copy(fechaExpiracion = d.toString())) } }, Modifier.width(180.dp))
                    DateField("Aviso desde", runCatching { LocalDate.parse(l.fechaAviso) }.getOrNull(), { it?.let { d -> vm.guardarLicencia(l.copy(fechaAviso = d.toString())) } }, Modifier.width(180.dp))
                    NumberField("Importe", importe, { importe = it; importeEscrito(it)?.let { v -> vm.guardarImporte(m.id, v) } }, Modifier.width(140.dp), suffix = "$")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Suma un mes a «Vence» y a «Aviso desde»; queda quieto mientras se guarda esta licencia.
                    PillButton("Renovar", onClick = { vm.renovarLicencia(l) }, enabled = m.id !in guardandoLicencias)
                    Switch(checked = l.activo, onCheckedChange = { vm.guardarLicencia(l.copy(activo = it)) })
                    Text("Activa")
                }
            }
        }
    }
    LicenciasDeOdontologia(vm.licenciasOdontologia, medicos)
}

/**
 * Spec 102 (T19, RF-35 a RF-37): la sección «Odontología», leída de la web al abrir el panel y guardada allá (en memoria, no en el
 * dispositivo). Sin URL de odontología no se dibuja. Cada cambio se guarda en la web y se muestra lo que quedó; un error lo dice
 * el snackbar del panel. Un médico sin vínculo (o con más de uno) se muestra con el motivo y sin controles.
 */
@Composable
private fun LicenciasDeOdontologia(panel: PanelLicenciasOdontologia, medicos: List<Medico>) {
    val estado by panel.estado.collectAsState()
    val guardando by panel.guardando.collectAsState()
    if (estado == EstadoLicenciasOdontologia.Oculta) return
    Spacer(Modifier.height(8.dp))
    Text(TextosLicenciaOdontologia.TITULO, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    when (val e = estado) {
        EstadoLicenciasOdontologia.Oculta -> Unit
        EstadoLicenciasOdontologia.Leyendo -> Text(TextosLicenciaOdontologia.LEYENDO, color = MaterialTheme.colorScheme.onSurfaceVariant)
        is EstadoLicenciasOdontologia.NoSePudoLeer -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(e.motivo, color = Salud360Colors.Danger, modifier = Modifier.weight(1f))
            TextButton(onClick = panel::cargar) { Text("Reintentar") }
        }
        is EstadoLicenciasOdontologia.Leidas -> {
            // Solo los médicos que muestra el panel (sin los desactivados), en el orden de la web.
            val filas = e.filas.mapNotNull { f -> medicos.firstOrNull { it.id == f.medicoId }?.let { it to f } }
            if (filas.isEmpty()) Text(TextosLicenciaOdontologia.SIN_MEDICOS, color = MaterialTheme.colorScheme.onSurfaceVariant)
            filas.forEach { (m, f) -> LicenciaDeOdontologia(panel, m, f, m.id in guardando) }
        }
    }
}

@Composable
private fun LicenciaDeOdontologia(panel: PanelLicenciasOdontologia, m: Medico, f: LicenciaOdontologiaDelPanel, guardando: Boolean) {
    PlainCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(m.nombreCompleto, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            when (f) {
                // Vencida o por vencer, según la web (RF-30b), que es la que decide.
                is LicenciaOdontologiaDelPanel.ConLicencia -> when {
                    !f.licencia.activo || f.vencida -> StatusChip("Vencida", Salud360Colors.Danger)
                    f.porVencer -> StatusChip("Por vencer", Salud360Colors.Warning)
                    else -> StatusChip("Vigente", Salud360Colors.Success)
                }
                is LicenciaOdontologiaDelPanel.SinLicencia -> StatusChip("Sin licencia", Salud360Colors.Grey)
                is LicenciaOdontologiaDelPanel.NoVinculado -> StatusChip("Sin vínculo", Salud360Colors.Danger)
            }
        }
        when (f) {
            is LicenciaOdontologiaDelPanel.NoVinculado -> Text(f.motivo, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is LicenciaOdontologiaDelPanel.SinLicencia -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(TextosLicenciaOdontologia.SIN_LICENCIA, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { panel.nueva(m.id) }, enabled = !guardando) { Text("Cargar licencia") }
            }
            is LicenciaOdontologiaDelPanel.ConLicencia -> {
                val l = f.licencia
                f.aviso?.let { Text(it, color = Salud360Colors.Warning) }
                var importe by remember(m.id) { mutableStateOf(textoDelImporte(l.importe, "")) }
                LaunchedEffect(l.importe) { importe = textoDelImporte(l.importe, importe) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateField("Vence", runCatching { LocalDate.parse(l.fechaExpiracion) }.getOrNull(), { it?.let { d -> panel.guardar(l.copy(fechaExpiracion = d.toString())) } }, Modifier.width(180.dp))
                    DateField("Aviso desde", runCatching { LocalDate.parse(l.fechaAviso) }.getOrNull(), { it?.let { d -> panel.guardar(l.copy(fechaAviso = d.toString())) } }, Modifier.width(180.dp))
                    NumberField("Importe", importe, { importe = it; importeEscrito(it)?.let { v -> panel.guardarImporte(m.id, v) } }, Modifier.width(140.dp), suffix = "$")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Renovar", onClick = { panel.renovar(l) }, enabled = !guardando)
                    Switch(checked = l.activo, onCheckedChange = { panel.guardar(l.copy(activo = it)) })
                    Text("Activa")
                }
            }
        }
    }
}
