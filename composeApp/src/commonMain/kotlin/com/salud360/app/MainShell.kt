package com.salud360.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.salud360.core.data.admin.CambiosSinGuardar
import com.salud360.core.data.odontologia.puedeVerDeudores
import com.salud360.core.data.repos.DestinoDeudor
import com.salud360.core.data.repos.EleccionDeFicha
import com.salud360.core.data.repos.FichaAAbrir
import com.salud360.core.data.repos.OpcionDeFicha
import com.salud360.core.data.repos.DeudoresRepository
import com.salud360.core.data.repos.HcRepository
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.UnificadorDePacientes
import com.salud360.core.data.repos.historiasClinicasVisibles
import com.salud360.core.data.repos.puedeAbrirHistoriaClinica
import com.salud360.core.data.repos.puedeVerAgenda
import com.salud360.core.data.repos.puedeVerConfigDeAgenda
import com.salud360.core.data.repos.puedeVerHorarios
import com.salud360.core.data.repos.puedeVerMenuConfig
import com.salud360.core.data.repos.puedeVerRecetas
import com.salud360.core.data.sync.SyncEngine
import com.salud360.core.model.auth.AvisoLicencia
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.ui.components.InitialsAvatar
import com.salud360.core.ui.components.LoadingIndicator
import com.salud360.core.ui.components.toDisplay
import com.salud360.core.ui.theme.LocalCabeceraDelConsultorio
import com.salud360.core.ui.theme.LocalIsDarkTheme
import com.salud360.core.ui.theme.LocalMarca
import com.salud360.core.ui.theme.LocalTemaDeColores
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.especialidades.odontologia.DeudoresScreen
import com.salud360.features.admin.AdminScreen
import com.salud360.features.hc.ConfigSeccionesHcScreen
import com.salud360.features.hc.ConsultaScreen
import com.salud360.features.hc.ElegirFichaScreen
import com.salud360.features.hc.EspecialidadRegistry
import com.salud360.features.hc.FichaEnPantalla
import com.salud360.features.hc.HistoriaClinicaScreen
import com.salud360.features.pacientes.PacienteDetalleScreen
import com.salud360.features.pacientes.PacienteFormScreen
import com.salud360.features.pacientes.PacientesListScreen
import com.salud360.features.turnos.AgendaDiaScreen
import com.salud360.features.turnos.AgendaSemanaScreen
import com.salud360.features.turnos.AsignarTurnoScreen
import com.salud360.features.turnos.ConfigAgendaScreen
import com.salud360.features.turnos.ConfigSeccionScreen
import com.salud360.features.turnos.HorariosScreen
import com.salud360.features.turnos.ObrasSocialesScreen
import com.salud360.features.turnos.RecetasScreen
import com.salud360.features.turnos.SeccionConfig
import com.salud360.features.turnos.SelectorMedicoScreen
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** Destinos de navegación. */
private object Rutas {
    const val AGENDA = "agenda"
    const val AGENDA_SEMANA = "agenda/semana"
    const val ASIGNAR = "agenda/asignar"
    const val PACIENTES = "pacientes"
    // Tres segmentos a propósito: "pacientes/nuevo" lo capturaba "pacientes/{id}" (id = "nuevo") y la ficha quedaba en blanco.
    const val PACIENTE_NUEVO = "pacientes/nuevo/alta"
    const val PACIENTE = "pacientes/{id}"
    const val PACIENTE_EDITAR = "pacientes/{id}/editar"
    const val HC = "hc/{pacienteId}/{especialidad}"
    const val CONSULTA = "consulta/{id}"
    const val HORARIOS = "config/horarios"
    const val CONFIG_AGENDA = "config/agenda"
    const val CONFIG_SECCION = "config/seccion/{seccion}"
    const val CONFIG_HC = "config/historia-clinica"
    const val OBRAS_SOCIALES = "config/obras-sociales"
    const val RECETAS = "recetas"
    const val ADMIN = "admin"
    const val ADMIN_CONFIG_MEDICO = "admin/medico/{id}/config"
    const val ADMIN_CONFIG_SECCION = "admin/medico/{id}/config/{seccion}"
    const val ADMIN_OBRAS_SOCIALES = "admin/medico/{id}/obras-sociales"
    const val ADMIN_HORARIOS_MEDICO = "admin/medico/{id}/horarios/{consultorioId}"
    const val SELECTOR = "selector"
    // Spec 103: Deudores de odontología, solo del médico (RF-1).
    const val DEUDORES = "deudores"
}

private data class ItemNav(val ruta: String, val titulo: String, val icono: ImageVector)

/** Las pantallas de administración son exclusivas del rol ADMIN. */
private fun esRutaDeAdmin(ruta: String?) = ruta == Rutas.ADMIN || ruta?.startsWith("${Rutas.ADMIN}/") == true

/**
 * Registra una pantalla de administración. La ruta queda siempre en el grafo —en web puede llegar desde la
 * URL y navegar a un destino inexistente sería un error— pero solo se dibuja para el administrador; a los
 * demás los saca de ahí el efecto de [MainShell] que devuelve al inicio del rol.
 */
private fun NavGraphBuilder.pantallaAdmin(ruta: String, esAdmin: Boolean, contenido: @Composable (NavBackStackEntry) -> Unit) {
    composable(ruta) { entry -> if (esAdmin) contenido(entry) }
}

/** Recetas está oculto en el menú hasta que se termine de definir; poner en true para volver a mostrarlo. */
private const val MOSTRAR_RECETAS = false

/**
 * Médico que está siendo gestionado (el propio, o el elegido por la secretaria). [tieneTurnos] es «tiene agenda» tal como
 * lo informa turnos (el del médico en su sesión; el de `Medico.tieneTurnos` del elegido en el caso de la secretaria): no se
 * deduce del consultorio. Qué se ve con ese dato lo decide `AgendaDelMedico`.
 *
 * [especialidades] son las historias clínicas que el rol puede ver (`historiasClinicasVisibles`): las que el administrador
 * le habilitó al médico y la app trae; para la secretaria siempre queda vacía, porque solo ve turnos.
 */
data class ContextoMedico(val medicoId: String, val consultorioId: String?, val nombre: String, val especialidades: List<String>, val tieneTurnos: Boolean)

/** Consultorio donde abrir la agenda del contexto; `null` si [puedeVerAgenda] dice que no (sin agenda o sin consultorio). */
private fun ContextoMedico.consultorioParaAgenda(): String? = consultorioId?.takeIf { puedeVerAgenda(tieneTurnos, it) }

/** Consultorio de los horarios de atención del contexto; `null` si [puedeVerHorarios] dice que no. */
private fun ContextoMedico.consultorioParaHorarios(): String? = consultorioId?.takeIf { puedeVerHorarios(tieneTurnos, it) }

/**
 * Cierra por ruta las pantallas de turnos (D-P9): en web la URL restaura la ruta aunque el administrador haya apagado la
 * agenda después. Sin agenda muestra el aviso en vez de [contenido]; sin contexto (la secretaria todavía no eligió médico)
 * muestra [sinContexto]. [regla] es la de `AgendaDelMedico` que corresponde a la pantalla.
 */
@Composable
private fun SoloConAgenda(
    c: ContextoMedico?,
    regla: (tieneAgenda: Boolean) -> Boolean = ::puedeVerConfigDeAgenda,
    sinContexto: @Composable () -> Unit = {},
    contenido: @Composable (ContextoMedico) -> Unit,
) {
    when {
        c == null -> sinContexto()
        !regla(c.tieneTurnos) -> Text("Este médico no tiene agenda de turnos", Modifier.padding(16.dp))
        else -> contenido(c)
    }
}

/**
 * Aviso de las rutas de historia clínica y de consulta cuando el rol o la habilitación no alcanzan. En web la URL restaura
 * la ruta aunque el administrador haya quitado la historia clínica después, o la haya abierto una secretaria.
 */
@Composable
private fun SinHistoriaClinicaHabilitada() {
    Text("No tenés habilitada esta historia clínica", Modifier.padding(16.dp))
}

/**
 * Spec 009 (RF-9b): una ruta con el id de un registro de paciente que se absorbió al unir (pantalla vieja, «atrás» del
 * navegador, URL guardada) lleva al registro que quedó con [alCambiar], sin pasar por «paciente no encontrado». Con un id
 * que no se absorbió muestra [contenido].
 */
@Composable
private fun ConRegistroQueQuedo(id: String, alCambiar: (destino: String) -> Unit, contenido: @Composable () -> Unit) {
    val unificador = koinInject<UnificadorDePacientes>()
    val destino by produceState<String?>(null, id) { value = unificador.destinoDe(id) }
    val d = destino
    when {
        d == null -> LoadingIndicator()
        d != id -> LaunchedEffect(d) { alCambiar(d) }
        else -> contenido()
    }
}

/**
 * Spec 009 (RF-16 a RF-18b): qué registro abre la HC [especialidad] del paciente [pacienteId]. Sin fichas gemelas, el de
 * siempre (o el único dueño de la ficha), sin aviso. Con varias y sin elegir, solo [ElegirFichaScreen] (ningún dato clínico
 * de esa HC antes de elegir); con la elegida por [medicoId] en este dispositivo, esa, con el cartel y «Cambiar». La elegida
 * que ya no está se olvida al abrir (`EleccionDeFicha.abrir`). [onVolver]: salir sin elegir.
 */
@Composable
private fun ConFichaDeLaHc(
    pacienteId: String,
    especialidad: String,
    medicoId: String,
    nombreHc: String,
    onVolver: () -> Unit,
    contenido: @Composable (registroId: String, ficha: FichaEnPantalla?) -> Unit,
) {
    val eleccion = koinInject<EleccionDeFicha>()
    val scope = rememberCoroutineScope()
    // Cada elección vuelve a resolver (la base manda); «Cambiar» solo muestra el selector encima de la ficha que estaba.
    var vuelta by remember(pacienteId, especialidad, medicoId) { mutableStateOf(0) }
    var cambiando by remember(pacienteId, especialidad, medicoId) { mutableStateOf(false) }
    val resolucion by produceState<EleccionDeFicha.Resolucion?>(null, pacienteId, especialidad, medicoId, vuelta) {
        value = eleccion.abrir(pacienteId, especialidad, medicoId)
    }
    val r = resolucion ?: return LoadingIndicator()
    val elegir: (OpcionDeFicha) -> Unit = { o ->
        scope.launch {
            eleccion.elegir(r.principal, especialidad, medicoId, o.registroId)
            cambiando = false
            vuelta++
        }
    }
    when (val d = r.decision) {
        is FichaAAbrir.SinFicha -> contenido(r.principal, null)
        is FichaAAbrir.Preguntar -> ElegirFichaScreen(especialidad, nombreHc, d.opciones, onElegir = elegir, onVolver = onVolver)
        is FichaAAbrir.Abrir ->
            if (cambiando) ElegirFichaScreen(especialidad, nombreHc, r.opciones, onElegir = elegir, onVolver = { cambiando = false })
            else contenido(d.opcion.registroId, if (d.conCartel) FichaEnPantalla(d.numero, d.total, onCambiar = { cambiando = true }) else null)
    }
}

/**
 * Shell principal con navegación adaptativa: barra lateral (con el degradado de marca) en
 * pantallas anchas, barra inferior en teléfonos. El menú depende del rol y de lo que tiene
 * habilitado el médico (agenda y/o historias clínicas).
 */
@Composable
fun MainShell(sesion: Sesion, onLogout: () -> Unit, anchoMaximoContenido: Dp? = null, alIniciarNavegacion: (suspend (NavHostController) -> Unit)? = null) {
    val nav = rememberNavController()
    // En web ata las rutas a la URL del navegador (recargar vuelve a la misma pantalla; atrás/adelante funcionan).
    LaunchedEffect(nav) { alIniciarNavegacion?.invoke(nav) }
    val registry = koinInject<EspecialidadRegistry>()
    val sync = koinInject<SyncEngine>()
    val hc = koinInject<HcRepository>()
    // Spec 103 (RF-1): solo existe con la URL de odontología en el entorno (`DataModule`).
    val koin = getKoin()
    val conWebDeOdontologia = remember { koin.getOrNull<DeudoresRepository>() != null }
    val estadoSync by sync.estado.collectAsState()
    val rol = sesion.usuario.rol
    val operador = sesion.usuario.nombreCompleto

    // Para el médico el contexto es él mismo; la secretaria lo elige en el selector.
    var contexto by remember(sesion) {
        mutableStateOf(sesion.medico?.let { m -> ContextoMedico(m.medicoId, m.consultorioId, sesion.usuario.nombreCompleto, historiasClinicasVisibles(rol, m.especialidades, registry::existe), m.tieneTurnos) })
    }

    // Señal «nueva consulta» de la ficha hacia la historia clínica (paciente y especialidad). Es estado en memoria y no
    // un argumento de la ruta a propósito: en web la ruta queda en la URL y recargar crearía una consulta sola. La
    // historia clínica la apaga en cuanto la atiende.
    var hcConNuevaConsulta by remember(sesion) { mutableStateOf<Pair<String, String>?>(null) }

    val items = remember(rol, contexto) {
        val c = contexto
        buildList {
            when (rol) {
                Rol.MEDICO -> {
                    if (c != null && puedeVerAgenda(c.tieneTurnos, c.consultorioId)) add(ItemNav(Rutas.AGENDA, "Agenda", Icons.Default.CalendarMonth))
                    add(ItemNav(Rutas.PACIENTES, "Pacientes", Icons.Default.People))
                    if (c != null && puedeVerDeudores(rol, c.especialidades, conWebDeOdontologia)) add(ItemNav(Rutas.DEUDORES, "Deudores", Icons.Default.Payments))
                    // Recetas queda oculto por ahora (pendiente de definir); la ruta sigue registrada.
                    if (c != null && puedeVerRecetas(c.tieneTurnos) && MOSTRAR_RECETAS) add(ItemNav(Rutas.RECETAS, "Recetas", Icons.Default.Receipt))
                    // Config: agenda (si tiene) y secciones de las historias clínicas habilitadas.
                    if (c != null && puedeVerMenuConfig(c.tieneTurnos, c.especialidades)) add(ItemNav(Rutas.CONFIG_AGENDA, "Config", Icons.Default.Settings))
                }
                Rol.SECRETARIA -> {
                    add(ItemNav(Rutas.SELECTOR, "Médico", Icons.Default.SwapHoriz))
                    // Con un médico sin agenda la secretaria solo ve Pacientes (RF-10): ni Agenda, ni Obras sociales, ni «Nuevo turno».
                    if (c != null) {
                        if (puedeVerAgenda(c.tieneTurnos, c.consultorioId)) add(ItemNav(Rutas.AGENDA, "Agenda", Icons.Default.CalendarMonth))
                        add(ItemNav(Rutas.PACIENTES, "Pacientes", Icons.Default.People))
                        if (puedeVerRecetas(c.tieneTurnos) && MOSTRAR_RECETAS) add(ItemNav(Rutas.RECETAS, "Recetas", Icons.Default.Receipt))
                        if (puedeVerConfigDeAgenda(c.tieneTurnos)) add(ItemNav(Rutas.OBRAS_SOCIALES, "Obras sociales", Icons.Default.HealthAndSafety))
                    }
                }
                Rol.ADMIN -> { add(ItemNav(Rutas.ADMIN, "Administración", Icons.Default.AdminPanelSettings)); add(ItemNav(Rutas.PACIENTES, "Pacientes", Icons.Default.People)) }
            }
        }
    }
    val inicio = items.firstOrNull()?.ruta ?: Rutas.PACIENTES

    // El aviso de licencia lo informa cada historia clínica al validar la sesión: la fecha vive en su
    // base, no en la del dispositivo. Se pregunta una vez al entrar, y si no se puede no pasa nada:
    // es un recordatorio. La licencia ya vencida no llega hasta acá, porque no deja entrar.
    var avisos by remember(sesion) { mutableStateOf(emptyList<AvisoLicencia>()) }
    LaunchedEffect(sesion, rol) {
        if (rol == Rol.MEDICO) avisos = runCatching { hc.avisosDeLicencia() }.getOrDefault(emptyList())
    }
    val backStack by nav.currentBackStackEntryAsState()
    val rutaActual = backStack?.destination?.route

    // En web la ruta se refleja en la URL y la URL sobrevive al cierre de sesión: si el administrador dejó la
    // página en "admin" y después entra un médico, la navegación restauraría esa pantalla. Se vuelve al inicio del rol.
    LaunchedEffect(rutaActual, rol) {
        if (rol != Rol.ADMIN && esRutaDeAdmin(rutaActual)) {
            nav.navigate(inicio) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
        }
    }

    // Spec 010 (RF-15): al salir de «Administración» (otra opción del menú o «Salir») con cambios sin guardar en el editor de
    // estilo del consultorio, se pregunta antes. Sin editor (`CambiosSinGuardar` sin guardián), sigue directo.
    val cambiosSinGuardar = remember { koin.getOrNull<CambiosSinGuardar>() }
    val salirDeAdmin: (() -> Unit) -> Unit = { seguir ->
        if (cambiosSinGuardar != null && esRutaDeAdmin(rutaActual)) cambiosSinGuardar.antesDeSalir(seguir) else seguir()
    }
    val navegar: (String) -> Unit = { ruta ->
        if (esRutaDeAdmin(ruta)) nav.navigate(ruta) { launchSingleTop = true } else salirDeAdmin { nav.navigate(ruta) { launchSingleTop = true } }
    }
    val salir: () -> Unit = { salirDeAdmin(onLogout) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (ancho) BarraLateral(items, rutaActual, sesion, contexto, estadoSync.online, estadoSync.pendientes, onNavegar = navegar, onLogout = salir)
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    if (!ancho) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        // Spec 010 (RF-22, RF-24): en teléfonos, sin ícono ni textos del consultorio; en modo claro con estilo propio,
                        // la opción elegida en el color primario y el indicador en el primario al 16 %. Sin tema, como siempre.
                        val primarioDelTema = LocalTemaDeColores.current?.primario
                        val coloresItem = if (primarioDelTema != null) {
                            NavigationBarItemDefaults.colors(selectedIconColor = primarioDelTema, selectedTextColor = primarioDelTema, indicatorColor = primarioDelTema.copy(alpha = 0.16f))
                        } else NavigationBarItemDefaults.colors()
                        items.forEach { it -> NavigationBarItem(selected = rutaActual?.startsWith(it.ruta) == true, onClick = { navegar(it.ruta) }, icon = { Icon(it.icono, contentDescription = it.titulo) }, label = { Text(it.titulo) }, colors = coloresItem) }
                        NavigationBarItem(selected = false, onClick = salir, icon = { Icon(Icons.Default.Logout, contentDescription = "Salir") }, label = { Text("Salir") }, colors = coloresItem)
                    }
                },
            ) { padding ->
                // consumeWindowInsets evita sumar dos veces la barra de navegación; imePadding corre el contenido por encima del teclado.
                // En web (anchoMaximoContenido) el contenido se acota y se centra para que las secciones no se estiren.
                Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    // widthIn va antes de fillMaxSize: al revés, fillMaxSize fija el ancho del padre y el máximo no se aplica.
                    val contenido = if (anchoMaximoContenido != null) Modifier.widthIn(max = anchoMaximoContenido).fillMaxSize() else Modifier.fillMaxSize()
                    Column(contenido) {
                    // Arriba de todo y pegado a la izquierda: que se vea al entrar sin taparle nada a
                    // la pantalla, que sigue abajo con el resto del alto.
                    avisos.forEach { AvisoDeLicencia(it) }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                    NavHost(navController = nav, startDestination = inicio) {
                        composable(Rutas.SELECTOR) {
                            val s = sesion.secretaria
                            if (s == null) Text("Sin perfil de secretaria") else SelectorMedicoScreen(
                                s.consultorioIds, s.medicoIds,
                                foto = { m -> FotoMedico(m.id, m.nombreCompleto, size = 52) },
                                medicoActualId = contexto?.medicoId,
                                onElegido = { m, consultorioId ->
                                    // La secretaria solo opera turnos: agenda, pacientes y obras sociales del médico elegido. No ve
                                    // historias clínicas (sus `especialidades` quedan vacías por la regla), aunque el médico las tenga.
                                    // «Tiene agenda» es el dato de turnos del médico elegido, no se deduce del consultorio.
                                    val consultorio = consultorioId.ifBlank { null }
                                    contexto = ContextoMedico(m.id, consultorio, m.nombreCompleto, historiasClinicasVisibles(rol, m.especialidadesHc, registry::existe), m.tieneTurnos)
                                    nav.navigate(if (puedeVerAgenda(m.tieneTurnos, consultorio)) Rutas.AGENDA else Rutas.PACIENTES) { launchSingleTop = true }
                                },
                            )
                        }
                        composable(Rutas.AGENDA) {
                            SoloConAgenda(contexto, sinContexto = { Text("Elegí un médico con agenda", Modifier.padding(16.dp)) }) { c ->
                                val consultorio = c.consultorioParaAgenda()
                                if (consultorio == null) Text("Elegí un médico con agenda", Modifier.padding(16.dp))
                                else AgendaDiaScreen(c.medicoId, consultorio, operador, tituloMedico = if (rol == Rol.SECRETARIA) c.nombre else null,
                                    onAbrirPaciente = { nav.navigate("pacientes/$it") }, onVerSemana = { nav.navigate(Rutas.AGENDA_SEMANA) },
                                    fotoMedico = if (rol == Rol.SECRETARIA) ({ FotoMedico(c.medicoId, c.nombre, size = 48) }) else null,
                                    puedeModificar = rol == Rol.SECRETARIA)
                            }
                        }
                        composable(Rutas.AGENDA_SEMANA) { SoloConAgenda(contexto) { c -> c.consultorioParaAgenda()?.let { AgendaSemanaScreen(c.medicoId, it, operador, onVolver = { nav.popBackStack() }, puedeModificar = rol == Rol.SECRETARIA) } } }
                        composable(Rutas.ASIGNAR) { SoloConAgenda(contexto) { c -> c.consultorioParaAgenda()?.let { AsignarTurnoScreen(c.medicoId, it, operador, onVolver = { nav.popBackStack() }) } } }

                        composable(Rutas.PACIENTES) {
                            PacientesListScreen(medicoId = if (rol == Rol.ADMIN) null else contexto?.medicoId, traerCarteras = rol == Rol.MEDICO, onAbrir = { nav.navigate("pacientes/${it.id}") }, onNuevo = { nav.navigate(Rutas.PACIENTE_NUEVO) },
                                titulo = if (rol == Rol.SECRETARIA && contexto != null) "Pacientes de ${contexto!!.nombre}" else "Pacientes")
                        }
                        composable(Rutas.PACIENTE_NUEVO) {
                            PacienteFormScreen(null, contexto?.medicoId, onGuardado = { nav.popBackStack(); nav.navigate("pacientes/${it.id}") }, onVolver = { nav.popBackStack() },
                                historiasClinicas = historiasClinicasVisibles(rol, contexto?.especialidades.orEmpty(), registry::existe))
                        }
                        composable(Rutas.PACIENTE) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@composable
                            ConRegistroQueQuedo(id, alCambiar = { nav.navigate("pacientes/$it") { popUpTo(Rutas.PACIENTE) { inclusive = true } } }) {
                                // Solo las historias clínicas que el rol puede ver: la secretaria y el administrador, ninguna (sin tarjeta).
                                val esp = historiasClinicasVisibles(rol, contexto?.especialidades.orEmpty(), registry::existe).map { it to registry.nombre(it) }
                                PacienteDetalleScreen(id, esp, contexto?.medicoId.orEmpty(), onEditar = { nav.navigate("pacientes/$id/editar") }, onAbrirHc = { hcConNuevaConsulta = null; nav.navigate("hc/$id/$it") },
                                    // Solo este camino lleva la señal «nueva consulta»; no viaja en la ruta (ver hcConNuevaConsulta).
                                    onNuevaConsulta = { hcConNuevaConsulta = id to it; nav.navigate("hc/$id/$it") },
                                    onVerConsulta = { nav.navigate("consulta/${it.id}") },
                                    onNuevoTurno = if (contexto?.consultorioParaAgenda() != null) ({ nav.navigate(Rutas.ASIGNAR) }) else null, onVolver = { nav.popBackStack() })
                            }
                        }
                        composable(Rutas.PACIENTE_EDITAR) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@composable
                            ConRegistroQueQuedo(id, alCambiar = { nav.navigate("pacientes/$it/editar") { popUpTo(Rutas.PACIENTE_EDITAR) { inclusive = true } } }) {
                                PacienteFormScreen(id, contexto?.medicoId, onGuardado = { nav.popBackStack() }, onVolver = { nav.popBackStack() },
                                    historiasClinicas = historiasClinicasVisibles(rol, contexto?.especialidades.orEmpty(), registry::existe))
                            }
                        }
                        composable(Rutas.HC) { entry ->
                            val pacienteId = entry.savedStateHandle.get<String>("pacienteId") ?: return@composable
                            val especialidad = entry.savedStateHandle.get<String>("especialidad") ?: return@composable
                            val medicoId = contexto?.medicoId ?: return@composable
                            // Cerrada por ruta: solo el médico con esa historia habilitada (también si la URL la restaura en web).
                            if (!puedeAbrirHistoriaClinica(rol, contexto?.especialidades.orEmpty(), especialidad)) return@composable SinHistoriaClinicaHabilitada()
                            ConRegistroQueQuedo(pacienteId, alCambiar = { destino ->
                                // La señal «nueva consulta» sigue al registro que quedó (no viaja en la ruta).
                                if (hcConNuevaConsulta == (pacienteId to especialidad)) hcConNuevaConsulta = destino to especialidad
                                nav.navigate("hc/$destino/$especialidad") { popUpTo(Rutas.HC) { inclusive = true } }
                            }) {
                                ConFichaDeLaHc(pacienteId, especialidad, medicoId, registry.nombre(especialidad), onVolver = { hcConNuevaConsulta = null; nav.popBackStack() }) { registroId, ficha ->
                                    HistoriaClinicaScreen(registroId, especialidad, medicoId, onAbrirConsulta = { nav.navigate("consulta/${it.id}") }, onVolver = { nav.popBackStack() },
                                        iniciarNueva = hcConNuevaConsulta == (pacienteId to especialidad), onNuevaConsultaAtendida = { hcConNuevaConsulta = null }, fichaGemela = ficha)
                                }
                            }
                        }
                        composable(Rutas.CONSULTA) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@composable
                            val medicoId = contexto?.medicoId ?: sesion.usuario.id
                            // La consulta pertenece a una especialidad: se la busca para comprobar que el médico la tiene habilitada.
                            // `null` = todavía leyendo; vacío = no existe o no es de un médico (la regla la cierra igual).
                            val especialidad by produceState<String?>(null, id, rol) {
                                value = if (rol == Rol.MEDICO) hc.consulta(id)?.especialidad.orEmpty() else ""
                            }
                            val de = especialidad
                            when {
                                de == null -> LoadingIndicator()
                                !puedeAbrirHistoriaClinica(rol, contexto?.especialidades.orEmpty(), de) -> SinHistoriaClinicaHabilitada()
                                else -> ConsultaScreen(id, medicoId, onCerrada = { nav.popBackStack() }, onVolver = { nav.popBackStack() }, historiasClinicas = contexto?.especialidades.orEmpty())
                            }
                        }
                        composable(Rutas.DEUDORES) {
                            // Cerrada por ruta como las demás: en web la URL puede restaurarla para otro rol o sin odontología.
                            val c = contexto
                            if (c == null || !puedeVerDeudores(rol, c.especialidades, conWebDeOdontologia)) return@composable SinHistoriaClinicaHabilitada()
                            // Spec 103 (T12): la última consulta o la HC del paciente; al volver, la pantalla pide según RF-33.
                            DeudoresScreen(c.medicoId, alAbrir = { d ->
                                when (d) {
                                    is DestinoDeudor.Consulta -> nav.navigate("consulta/${d.consultaId}")
                                    is DestinoDeudor.Hc -> { hcConNuevaConsulta = null; nav.navigate("hc/${d.pacienteId}/${OdontologiaRepository.ESPECIALIDAD}") }
                                }
                            })
                        }
                        composable(Rutas.RECETAS) {
                            val ids = if (rol == Rol.SECRETARIA) sesion.secretaria?.medicoIds ?: emptyList() else listOfNotNull(contexto?.medicoId)
                            SoloConAgenda(contexto, regla = ::puedeVerRecetas, sinContexto = { RecetasScreen(ids, onVolver = { nav.popBackStack() }) }) { RecetasScreen(ids, onVolver = { nav.popBackStack() }) }
                        }
                        composable(Rutas.CONFIG_AGENDA) {
                            contexto?.let { c ->
                                ConfigAgendaScreen(
                                    c.medicoId, onVolver = { nav.popBackStack() },
                                    // La configuración de la HC no depende de la agenda (RF-16); el resto es de turnos (RF-7, RF-8).
                                    secciones = SeccionConfig.entries.filter { s ->
                                        when (s) {
                                            SeccionConfig.HORARIOS -> puedeVerHorarios(c.tieneTurnos, c.consultorioId)
                                            SeccionConfig.HISTORIA_CLINICA -> c.especialidades.isNotEmpty()
                                            else -> puedeVerConfigDeAgenda(c.tieneTurnos)
                                        }
                                    },
                                    onAbrir = { s ->
                                        when (s) {
                                            SeccionConfig.HORARIOS -> nav.navigate(Rutas.HORARIOS)
                                            SeccionConfig.OBRAS_SOCIALES -> nav.navigate(Rutas.OBRAS_SOCIALES)
                                            SeccionConfig.HISTORIA_CLINICA -> nav.navigate(Rutas.CONFIG_HC)
                                            else -> nav.navigate("config/seccion/${s.ruta}")
                                        }
                                    },
                                )
                            }
                        }
                        composable(Rutas.CONFIG_HC) {
                            contexto?.let { c -> ConfigSeccionesHcScreen(c.medicoId, c.especialidades, onVolver = { nav.popBackStack() }) }
                        }
                        composable(Rutas.CONFIG_SECCION) { entry ->
                            val seccion = SeccionConfig.porRuta(entry.savedStateHandle.get<String>("seccion")) ?: return@composable
                            SoloConAgenda(contexto) { c -> ConfigSeccionScreen(c.medicoId, seccion, esAdmin = rol == Rol.ADMIN, onVolver = { nav.popBackStack() }) }
                        }
                        composable(Rutas.HORARIOS) { SoloConAgenda(contexto) { c -> c.consultorioParaHorarios()?.let { HorariosScreen(c.medicoId, it, onVolver = { nav.popBackStack() }) } } }
                        composable(Rutas.OBRAS_SOCIALES) {
                            SoloConAgenda(contexto, sinContexto = { ObrasSocialesScreen(null, onVolver = { nav.popBackStack() }) }) { c -> ObrasSocialesScreen(c.medicoId, onVolver = { nav.popBackStack() }) }
                        }

                        val esAdmin = rol == Rol.ADMIN
                        pantallaAdmin(Rutas.ADMIN, esAdmin) {
                            AdminScreen(onAbrirConfigMedico = { nav.navigate("admin/medico/$it/config") }, onAbrirHorarios = { m, c -> nav.navigate("admin/medico/$m/horarios/$c") })
                        }
                        pantallaAdmin(Rutas.ADMIN_CONFIG_MEDICO, esAdmin) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@pantallaAdmin
                            // Horarios se abre desde la tarjeta del médico en Administración (necesita el consultorio).
                            ConfigAgendaScreen(
                                id, onVolver = { nav.popBackStack() },
                                secciones = SeccionConfig.entries.filter { it != SeccionConfig.HORARIOS && it != SeccionConfig.HISTORIA_CLINICA },
                                onAbrir = { s ->
                                    if (s == SeccionConfig.OBRAS_SOCIALES) nav.navigate("admin/medico/$id/obras-sociales") else nav.navigate("admin/medico/$id/config/${s.ruta}")
                                },
                            )
                        }
                        pantallaAdmin(Rutas.ADMIN_CONFIG_SECCION, esAdmin) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@pantallaAdmin
                            val seccion = SeccionConfig.porRuta(entry.savedStateHandle.get<String>("seccion")) ?: return@pantallaAdmin
                            ConfigSeccionScreen(id, seccion, esAdmin = true, onVolver = { nav.popBackStack() })
                        }
                        pantallaAdmin(Rutas.ADMIN_OBRAS_SOCIALES, esAdmin) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@pantallaAdmin
                            ObrasSocialesScreen(id, onVolver = { nav.popBackStack() })
                        }
                        pantallaAdmin(Rutas.ADMIN_HORARIOS_MEDICO, esAdmin) { entry ->
                            val id = entry.savedStateHandle.get<String>("id") ?: return@pantallaAdmin
                            val c = entry.savedStateHandle.get<String>("consultorioId") ?: return@pantallaAdmin
                            HorariosScreen(id, c, onVolver = { nav.popBackStack() })
                        }
                    }
                    }
                    }
                }
            }
        }
    }
}

/**
 * "Tu licencia está por vencer", con la fecha. Ámbar: no impide trabajar, pero si llega el día el
 * médico deja de entrar a la historia clínica, así que tiene que enterarse antes y no ese día.
 */
@Composable
private fun AvisoDeLicencia(aviso: AvisoLicencia) {
    val fecha = runCatching { LocalDate.parse(aviso.vence).toDisplay() }.getOrDefault(aviso.vence)
    Row(
        Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Salud360Colors.Warning.copy(alpha = 0.18f))
            .border(1.dp, Salud360Colors.Warning, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = Salud360Colors.Warning)
        Text("Tu licencia está por vencer el $fecha", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Si se muestra el estado de sincronización con el servidor propio de Salud 360.
 *
 * Apagado mientras ese servidor no esté desplegado: hoy cuenta filas que esperan a un destino que no
 * existe, así que marca pendientes para siempre. Lo de pediatría viaja por otro camino y tiene su
 * propio aviso, el de la historia clínica. Poner en true cuando el servidor esté arriba.
 */
private const val MOSTRAR_ESTADO_SYNC = false

@Composable
private fun BarraLateral(
    items: List<ItemNav>, rutaActual: String?, sesion: Sesion, contexto: ContextoMedico?, online: Boolean, pendientes: Int,
    onNavegar: (String) -> Unit, onLogout: () -> Unit,
) {
    // Spec 010 (RF-22 a RF-25): con consultorio del tema, la cabecera muestra su ícono, su nombre y «nombre · rol». En modo claro
    // con estilo propio, el fondo es el color primario y los textos, las opciones y los botones van en el color del título
    // (el subtítulo en el suyo); en modo oscuro o sin estilo propio, en blanco sobre el degradado, como siempre.
    val cabecera = LocalCabeceraDelConsultorio.current
    val claro = !LocalIsDarkTheme.current
    val colorTitulo = cabecera?.colorTitulo?.takeIf { claro } ?: Color.White
    val colorSubtitulo = cabecera?.colorSubtitulo?.takeIf { claro } ?: Color.White.copy(alpha = 0.9f)
    val conPrimario = LocalTemaDeColores.current?.primario != null
    NavigationRail(
        modifier = Modifier.fillMaxHeight().width(112.dp).background(LocalMarca.current),
        containerColor = Color.Transparent, contentColor = colorTitulo,
        header = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp)) {
                if (cabecera == null) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = Color.White, modifier = Modifier.height(32.dp))
                    Text("Salud 360", color = Color.White, fontWeight = FontWeight.Bold)
                } else {
                    val icono = cabecera.icono
                    if (icono != null) {
                        Image(icono, contentDescription = cabecera.titulo, contentScale = ContentScale.Fit, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                    } else {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = colorTitulo, modifier = Modifier.height(32.dp))
                    }
                    // La barra mide 112 dp: un nombre largo se corta en dos líneas.
                    Text(
                        cabecera.titulo ?: "Salud 360", color = colorTitulo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Foto del médico gestionado (el propio, o el que eligió la secretaria); si no hay, iniciales del usuario.
                FotoMedico(contexto?.medicoId, contexto?.nombre ?: sesion.usuario.nombreCompleto, size = 44, colorIniciales = Color.White.copy(alpha = 0.25f))
                if (cabecera == null) {
                    Text(sesion.usuario.nombre, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                } else {
                    Text(cabecera.subtitulo, color = colorSubtitulo, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                if (contexto != null && contexto.nombre != sesion.usuario.nombreCompleto) Text(contexto.nombre.substringBefore(","), color = colorSubtitulo.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        },
    ) {
        // El indicador de la opción elegida en el color del título y su ícono en el primario (con estilo propio en modo claro).
        val coloresItem = NavigationRailItemDefaults.colors(
            selectedIconColor = if (conPrimario) MaterialTheme.colorScheme.primary else Salud360Colors.TealEnd,
            unselectedIconColor = colorTitulo,
            indicatorColor = colorTitulo.copy(alpha = 0.9f),
            selectedTextColor = colorTitulo,
            unselectedTextColor = colorTitulo,
        )
        items.forEach { it ->
            NavigationRailItem(
                selected = rutaActual?.startsWith(it.ruta) == true, onClick = { onNavegar(it.ruta) },
                icon = { Icon(it.icono, contentDescription = it.titulo) }, label = { Text(it.titulo, color = colorTitulo) },
                colors = coloresItem,
            )
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 12.dp)) {
            // Oculto por ahora. Este indicador es del servidor propio de Salud 360, que no está
            // desplegado, así que siempre muestra pendientes y la nube tachada: el médico lee que algo
            // no se guardó, cuando en realidad su historia clínica ya viajó a pediatría por otro camino.
            // Se vuelve a mostrar cuando ese servidor exista.
            if (MOSTRAR_ESTADO_SYNC) {
                Icon(if (online) Icons.Default.CloudDone else Icons.Default.CloudOff, contentDescription = null, tint = if (online) Salud360Colors.NeonGreen else Salud360Colors.Warning)
                Text(if (pendientes > 0) "$pendientes por sincronizar" else if (online) "Sincronizado" else "Sin conexión", color = colorTitulo, style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onLogout) { Icon(Icons.Default.Logout, contentDescription = "Cerrar sesión", tint = colorTitulo) }
        }
    }
}
