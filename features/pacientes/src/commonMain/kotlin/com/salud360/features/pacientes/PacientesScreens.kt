package com.salud360.features.pacientes

import com.salud360.core.data.repos.muestraDatosDePediatria
import com.salud360.core.data.repos.textoSinConsultasEnLaFicha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import com.salud360.core.ui.components.linkWhatsApp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import com.salud360.core.model.turnos.Turno
import com.salud360.core.ui.components.AcceptButton
import com.salud360.core.ui.components.ActionRow
import com.salud360.core.ui.components.BackButton
import com.salud360.core.ui.components.BrandPanel
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.EmptyState
import com.salud360.core.ui.components.FormRow
import com.salud360.core.ui.components.FormRowResponsivo
import com.salud360.core.ui.components.InitialsAvatar
import com.salud360.core.ui.components.LabelValue
import com.salud360.core.ui.components.LinkButton
import com.salud360.core.ui.components.LoadingIndicator
import com.salud360.core.ui.components.NotaInline
import com.salud360.core.ui.components.NotaPacienteCard
import com.salud360.core.ui.components.PillButton
import com.salud360.core.ui.components.PlainCard
import com.salud360.core.ui.components.PuntoNota
import com.salud360.core.ui.components.RadioGroupField
import com.salud360.core.ui.components.ScreenTitle
import com.salud360.core.ui.components.SearchBar
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.SelectField
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.components.TextField
import com.salud360.core.ui.components.toDisplay
import com.salud360.core.ui.theme.Salud360Colors
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Listado con búsqueda (reemplaza a las DataTables de "Buscar paciente"). */
@Composable
fun PacientesListScreen(
    medicoId: Id?,
    traerCarteras: Boolean,
    onAbrir: (Paciente) -> Unit,
    onNuevo: () -> Unit,
    titulo: String = "Pacientes",
    vm: PacientesListViewModel = koinViewModel(key = "pacientes-$medicoId-$traerCarteras") { parametersOf(medicoId, traerCarteras) },
) {
    val lista by vm.lista.collectAsState()
    val busqueda by vm.busqueda.collectAsState()
    val cargandoCartera by vm.cargandoCartera.collectAsState()
    val motivos by vm.motivos.collectAsState()
    val total by vm.total.collectAsState()
    val hayMas by vm.hayMas.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Paginado: al acercarse al final de lo cargado se pide la página siguiente.
    LaunchedEffect(listState, lista.size, hayMas) {
        if (!hayMas) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { ultimo -> if (ultimo >= lista.size - 10) vm.cargarMas() }
    }
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onNuevo, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Nuevo paciente", tint = Color.White)
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).fillMaxSize()) {
            ScreenTitle(titulo, if (hayMas) "$total pacientes · mostrando ${lista.size}" else "$total pacientes")
            SearchBar(value = busqueda, onValueChange = { vm.busqueda.value = it })
            Spacer(Modifier.height(12.dp))
            // Los avisos van antes de la lista y no en lugar de ella: puede haber pacientes viejos en el
            // dispositivo y aun así no haberse podido traer los de una historia clínica.
            motivos.forEach { texto ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = Salud360Colors.Warning)
                    Text(texto, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (lista.isEmpty() && cargandoCartera) {
                LoadingIndicator(text = "Cargando pacientes...")
            } else if (lista.isEmpty()) {
                // Sin búsqueda y con motivos, los motivos de arriba ya dicen por qué está vacía: "no hay pacientes"
                // haría creer que el médico no tiene ninguno.
                if (busqueda.isNotBlank() || motivos.isEmpty()) {
                    EmptyState(textoListaVacia(medicoId, busqueda), icon = Icons.Default.PersonSearch)
                }
            } else {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lista, key = { it.id }) { p -> PacienteItem(p, onClick = { onAbrir(p) }) }
                    if (hayMas) item(key = "mas") {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                            com.salud360.core.ui.components.LinkButton("Mostrar más", onClick = vm::cargarMas)
                        }
                    }
                }
            }
        }
    }
}

/**
 * La lista de un médico (o de la secretaria con su médico) son solo sus pacientes asociados: por eso una lista vacía
 * no quiere decir que no haya pacientes en el sistema, y se explica cómo se suman.
 */
private fun textoListaVacia(medicoId: Id?, busqueda: String): String = when {
    medicoId == null -> if (busqueda.isBlank()) "Todavía no hay pacientes cargados" else "No se encontraron pacientes"
    busqueda.isBlank() -> "No hay pacientes asociados. Creá uno nuevo con el botón + o dales un turno."
    else -> "No se encontraron pacientes entre los asociados. Para sumar uno nuevo usá el botón +."
}

@Composable
fun PacienteItem(p: Paciente, onClick: () -> Unit) {
    // Con clave por id: al reciclar la fila en la lista, si no, se abriría la nota de otro paciente.
    var notaAbierta by rememberSaveable(p.id) { mutableStateOf(false) }
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(p.nombreCompleto, color = if (p.sexo == Sexo.F) Salud360Colors.SkyEnd else Salud360Colors.TealStart)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // weight(fill = false) + maxLines: un nombre largo no empuja el punto fuera de la tarjeta.
                    Text(
                        p.nombreCompleto, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    PuntoNota(p.nota, notaAbierta) { notaAbierta = !notaAbierta }
                }
                Text(
                    listOfNotNull("DNI ${p.dni}", p.edad(hoy())?.let { "${it.anios} años" }, p.obraSocial.ifBlank { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NotaInline(p.nota, notaAbierta)
            }
            if (!p.activo) StatusChip("Pendiente", Salud360Colors.Warning)
        }
    }
}

/**
 * Alta / edición de la ficha (campos unificados de las siete apps). [historiasClinicas]: las HC que ve el usuario
 * (`historiasClinicasVisibles`); padre, madre y hermanos solo aparecen con pediatría (spec 009, RF-26b).
 */
@Composable
fun PacienteFormScreen(
    pacienteId: Id?,
    vincularA: Id?,
    onGuardado: (Paciente) -> Unit,
    onVolver: () -> Unit,
    historiasClinicas: List<String> = emptyList(),
    vm: PacienteFormViewModel = koinViewModel(key = "paciente-form-$pacienteId") { parametersOf(pacienteId, vincularA, historiasClinicas) },
) {
    val conDatosDePediatria = muestraDatosDePediatria(historiasClinicas)
    val state by vm.state.collectAsState()
    val p = state.paciente
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val onCopiado: () -> Unit = { scope.launch { snackbarHostState.showSnackbar("Copiado") } }
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(padding)) {
        val ancho = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenTitle(if (pacienteId == null) "Nuevo paciente" else "Actualizar paciente")

            state.avisoExistente?.let { aviso ->
                PlainCard {
                    Text(aviso, fontWeight = FontWeight.SemiBold)
                    Text("Los datos que ves son los que ya tenía el sistema; lo que escribiste no los pisó.", style = MaterialTheme.typography.bodyMedium)
                    ActionRow { AcceptButton("Ver ficha", onClick = { onGuardado(p) }) }
                }
            }

            state.existente?.let { e ->
                PlainCard {
                    Text("Ya existe un paciente con DNI ${e.dni}: ${e.nombreCompleto}", fontWeight = FontWeight.SemiBold)
                    Text("Podés usar su ficha para no duplicarlo.", style = MaterialTheme.typography.bodyMedium)
                    ActionRow { AcceptButton("Usar ficha existente", onClick = vm::usarExistente) }
                }
            }

            SectionCard("Datos personales", collapsible = false) {
                FormRow {
                    TextField("DNI *", p.dni, { v -> vm.actualizar { it.copy(dni = v.filter { c -> c.isDigit() }) } }, Modifier.weight(1f),
                        keyboardType = KeyboardType.Number, isError = "dni" in state.errores, supportingText = state.errores["dni"])
                    DateField("Fecha de nacimiento", p.fechaNacimiento, { v -> vm.actualizar { it.copy(fechaNacimiento = v) } }, Modifier.weight(1f))
                }
                FormRow {
                    TextField("Apellido *", p.apellido, { v -> vm.actualizar { it.copy(apellido = v) } }, Modifier.weight(1f), isError = "apellido" in state.errores, supportingText = state.errores["apellido"])
                    TextField("Nombre *", p.nombre, { v -> vm.actualizar { it.copy(nombre = v) } }, Modifier.weight(1f), isError = "nombre" in state.errores, supportingText = state.errores["nombre"])
                }
                RadioGroupField("Sexo", p.sexo?.etiqueta, Sexo.entries.map { it.etiqueta }, { e -> vm.actualizar { it.copy(sexo = Sexo.entries.first { s -> s.etiqueta == e }) } })
                FormRowResponsivo(ancho, campos = listOf(
                    { TextField("Teléfono", p.telefono, { v -> vm.actualizar { it.copy(telefono = v) } }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Phone) },
                    { TextField("Mail", p.mail, { v -> vm.actualizar { it.copy(mail = v) } }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Email) },
                ))
                FormRowResponsivo(ancho, campos = listOf(
                    { TextField("Domicilio", p.domicilio, { v -> vm.actualizar { it.copy(domicilio = v) } }, Modifier.fillMaxWidth()) },
                    { TextField("Localidad", p.localidad, { v -> vm.actualizar { it.copy(localidad = v) } }, Modifier.fillMaxWidth()) },
                ))
                TextField("Nacionalidad", p.nacionalidad, { v -> vm.actualizar { it.copy(nacionalidad = v) } })
                TextAreaField(
                    "Nota interna", p.nota, { v -> vm.actualizar { it.copy(nota = v) } },
                    minLines = 2, placeholder = "Ej: no cobrar, es familiar del médico",
                )
            }

            SectionCard("Obra social") {
                FormRowResponsivo(ancho, pesos = listOf(1.4f, 1f, 0.8f), campos = listOf(
                    { TextField("Obra social", p.obraSocial, { v -> vm.actualizar { it.copy(obraSocial = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                    { TextField("N° afiliado", p.numeroAfiliado, { v -> vm.actualizar { it.copy(numeroAfiliado = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                    { TextField("Plan", p.obraSocialPlan, { v -> vm.actualizar { it.copy(obraSocialPlan = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                ))
                FormRowResponsivo(ancho, pesos = listOf(1.4f, 1f, 0.8f), campos = listOf(
                    { TextField("Obra social opcional", p.obraSocialOpcional, { v -> vm.actualizar { it.copy(obraSocialOpcional = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                    { TextField("N° afiliado", p.numeroAfiliadoOpcional, { v -> vm.actualizar { it.copy(numeroAfiliadoOpcional = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                    { TextField("Plan", p.obraSocialPlanOpcional, { v -> vm.actualizar { it.copy(obraSocialPlanOpcional = v) } }, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado) },
                ))
            }

            SectionCard("Familia y contacto", initiallyExpanded = false) {
                // Padre, madre y hermanos son de pediatría: sin ella no se muestran ni se editan (el guardado los conserva).
                if (conDatosDePediatria) {
                    FormRowResponsivo(ancho, campos = listOf(
                        { TextField("Nombre de la madre", p.nombreMadre, { v -> vm.actualizar { it.copy(nombreMadre = v) } }, Modifier.fillMaxWidth()) },
                        { TextField("Teléfono madre", p.telefonoMadre, { v -> vm.actualizar { it.copy(telefonoMadre = v) } }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Phone) },
                    ))
                    FormRowResponsivo(ancho, campos = listOf(
                        { TextField("Nombre del padre", p.nombrePadre, { v -> vm.actualizar { it.copy(nombrePadre = v) } }, Modifier.fillMaxWidth()) },
                        { TextField("Teléfono padre", p.telefonoPadre, { v -> vm.actualizar { it.copy(telefonoPadre = v) } }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Phone) },
                    ))
                }
                FormRowResponsivo(ancho, campos = buildList<@Composable () -> Unit> {
                    if (conDatosDePediatria) add { SelectField("Hermanos", p.cantidadHermanos?.toString(), (0..9).map { it.toString() }, { v -> vm.actualizar { it.copy(cantidadHermanos = v?.toIntOrNull()) } }, Modifier.fillMaxWidth()) }
                    add { TextField("Familiar de contacto", p.nombreFamiliar, { v -> vm.actualizar { it.copy(nombreFamiliar = v) } }, Modifier.fillMaxWidth()) }
                    add { TextField("Teléfono familiar", p.telefonoFamiliar, { v -> vm.actualizar { it.copy(telefonoFamiliar = v) } }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Phone) }
                })
            }

            state.avisoRemoto?.let { aviso ->
                Text(aviso, color = Salud360Colors.Warning, style = MaterialTheme.typography.bodyMedium)
            }

            ActionRow {
                BackButton(onClick = onVolver)
                // Si el paciente ya existía no hay nada más que guardar (salvo reintentar un aviso de turnos): se pasa a «Ver ficha».
                if (state.avisoExistente == null || state.avisoRemoto != null) {
                    PillButton(if (state.guardando) "Guardando..." else "Guardar", onClick = { vm.guardar(onGuardado) }, enabled = !state.guardando)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    }
}

/** Link de WhatsApp para un teléfono (se le agrega el código de país si no lo tiene). */
/** Ficha del paciente + accesos a sus historias clínicas y turnos. */
@Composable
fun PacienteDetalleScreen(
    pacienteId: Id,
    especialidadesDisponibles: List<Pair<String, String>>,
    medicoId: Id,
    onEditar: () -> Unit,
    onAbrirHc: (especialidad: String) -> Unit,
    onNuevaConsulta: (especialidad: String) -> Unit,
    onVerConsulta: (Consulta) -> Unit,
    onNuevoTurno: (() -> Unit)?,
    onVolver: () -> Unit,
    vm: PacienteDetalleViewModel = koinViewModel(key = "paciente-$pacienteId") { parametersOf(pacienteId, medicoId, especialidadesDisponibles) },
) {
    val paciente by vm.paciente.collectAsState()
    val consultas by vm.consultas.collectAsState()
    val motivos by vm.motivos.collectAsState()
    val leyendo by vm.leyendo.collectAsState()
    val turnos by vm.turnos.collectAsState()
    // Mientras la base responde se muestra el indicador; si el id no existe, un aviso en vez de una pantalla en blanco.
    val p = paciente ?: run {
        var esperando by remember { mutableStateOf(true) }
        LaunchedEffect(pacienteId) { kotlinx.coroutines.delay(1_500); esperando = false }
        if (esperando) LoadingIndicator(text = "Abriendo ficha...")
        else Column(Modifier.fillMaxSize().padding(16.dp)) { EmptyState("No se encontró el paciente"); ActionRow { BackButton(onClick = onVolver) } }
        return
    }
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val onCopiado: () -> Unit = { scope.launch { snackbarHostState.showSnackbar("Copiado") } }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialsAvatar(p.nombreCompleto, size = 56, color = Color.White.copy(alpha = 0.25f))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.nombreCompleto, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(
                        listOfNotNull("DNI ${p.dni}", p.edad(hoy())?.toString(), p.sexo?.etiqueta).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
                LinkButton("Editar", onClick = onEditar, color = Color.White)
            }
        }

        NotaPacienteCard(p.nota)

        SectionCard("Datos", icon = Icons.Default.Edit, initiallyExpanded = false) {
            FormRow {
                LabelValue("Fecha de nacimiento", p.fechaNacimiento?.toDisplay() ?: "", Modifier.weight(1f))
                LabelValue("Teléfono", p.telefono, Modifier.weight(1f), onClick = if (p.telefono.isNotBlank()) ({ uriHandler.openUri(linkWhatsApp(p.telefono)) }) else null)
            }
            LabelValue("Mail", p.mail, Modifier.fillMaxWidth())
            FormRow {
                LabelValue("Domicilio", p.domicilio, Modifier.weight(1f))
                LabelValue("Localidad", p.localidad, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabelValue("Obra social", p.obraSocial, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado)
                LabelValue("N° afiliado", p.numeroAfiliado, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado)
                LabelValue("Plan", p.obraSocialPlan, Modifier.fillMaxWidth(), mostrarCopiar = true, onCopiado = onCopiado)
            }
            // Padre y madre son de pediatría (RF-26b): sin ella el ViewModel ya los trae vacíos y no se rotulan.
            val conDatosDePediatria = muestraDatosDePediatria(especialidadesDisponibles.map { it.first })
            if (p.nombreMadre.isNotBlank() || p.nombrePadre.isNotBlank() || p.nombreFamiliar.isNotBlank()) FormRow {
                if (conDatosDePediatria) {
                    LabelValue("Madre", listOf(p.nombreMadre, p.telefonoMadre).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f))
                    LabelValue("Padre", listOf(p.nombrePadre, p.telefonoPadre).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f))
                }
                LabelValue("Familiar", listOf(p.nombreFamiliar, p.telefonoFamiliar).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f))
            }
        }

        if (especialidadesDisponibles.isNotEmpty()) SectionCard("Historia clínica", icon = Icons.Default.FolderOpen, collapsible = false) {
            if (especialidadesDisponibles.size == 1) {
                // Una sola historia clínica: no hay nada que elegir, el botón lleva directo a elegir el tipo de consulta nueva.
                val (codigo, _) = especialidadesDisponibles.first()
                PillButton("Nueva consulta", icon = Icons.Default.Add, onClick = { onNuevaConsulta(codigo) })
            } else {
                Text(
                    "Seleccioná la historia clínica que deseás trabajar",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    especialidadesDisponibles.forEach { (codigo, nombre) -> PillButton(nombre, onClick = { onAbrirHc(codigo) }) }
                }
            }
            // Por qué no llegó una HC (nombrándola); con un motivo a la vista, la lista vacía no dice «sin consultas».
            motivos.forEach { Text(it, color = Salud360Colors.Danger, style = MaterialTheme.typography.bodyMedium) }
            if (consultas.isEmpty()) textoSinConsultasEnLaFicha(motivos, leyendo)?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            consultas.take(10).forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.fecha.toDisplay(), fontWeight = FontWeight.SemiBold, modifier = Modifier.width(100.dp))
                    Text("${c.especialidad} · ${c.tipo}", modifier = Modifier.weight(1f))
                    StatusChip(c.estado.name.lowercase().replaceFirstChar { it.uppercase() }, if (c.estado.name == "ABIERTA") Salud360Colors.Warning else Salud360Colors.Success)
                    LinkButton("Ver", onClick = { onVerConsulta(c) })
                }
            }
        }

        SectionCard("Turnos", icon = Icons.Default.CalendarMonth, initiallyExpanded = turnos.isNotEmpty()) {
            if (onNuevoTurno != null) ActionRow { AcceptButton("Asignar turno", onClick = onNuevoTurno) }
            if (turnos.isEmpty()) Text("Sin turnos", color = MaterialTheme.colorScheme.onSurfaceVariant)
            turnos.take(15).forEach { t -> TurnoLinea(t) }
        }

        ActionRow { BackButton(onClick = onVolver) }
        Spacer(Modifier.height(24.dp))
    }
    }
}

@Composable
private fun TurnoLinea(t: Turno) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${t.fecha.toDisplay()} ${t.horario.hour.toString().padStart(2, '0')}:${t.horario.minute.toString().padStart(2, '0')}", modifier = Modifier.width(150.dp), fontWeight = FontWeight.SemiBold)
        Text(t.tipoTurno.etiqueta + if (t.sobreturno) " (sobreturno)" else "", modifier = Modifier.weight(1f))
        val (texto, color) = when {
            t.estado.name == "CANCELADO" -> "Cancelado" to Salud360Colors.Danger
            t.asistencia.name == "ASISTIO" -> "Asistió" to Salud360Colors.Success
            t.asistencia.name == "NO_ASISTIO" -> "No asistió" to Salud360Colors.Warning
            else -> "Activo" to Salud360Colors.TealStart
        }
        StatusChip(texto, color)
    }
}
