package com.salud360.especialidades.pediatria

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salud360.core.data.pediatria.AntecedentesPediatriaUi
import com.salud360.core.data.pediatria.CATEGORIA_INTERNACION
import com.salud360.core.data.pediatria.CambioDeCampo
import com.salud360.core.data.pediatria.CamposPediatria
import com.salud360.core.data.pediatria.EstadoCasilla
import com.salud360.core.data.pediatria.VistaDeItems
import com.salud360.core.data.pediatria.aceptarTexto
import com.salud360.core.data.pediatria.agruparInternaciones
import com.salud360.core.data.pediatria.claveDeTope
import com.salud360.core.data.pediatria.estadoDe
import com.salud360.core.data.pediatria.estadosPermitidos
import com.salud360.core.data.pediatria.etiquetaDeCampo
import com.salud360.core.data.pediatria.etiquetaDeItem
import com.salud360.core.data.pediatria.noSeEnvioALaWeb
import com.salud360.core.data.pediatria.posicion
import com.salud360.core.data.pediatria.quedanCaracteres
import com.salud360.core.data.pediatria.topeDe
import com.salud360.core.data.repos.HcPediatriaBackend
import com.salud360.core.model.Id
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.ui.components.AcceptButton
import com.salud360.core.ui.components.ActionRow
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.LinkButton
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.components.TextField
import com.salud360.core.ui.components.toDisplay
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.features.hc.SeccionContext
import com.salud360.features.hc.iconoSeccion
import com.salud360.features.hc.secciones.AntecedentesSeccion
import com.salud360.features.hc.secciones.ArchivosInline
import com.salud360.features.hc.secciones.LocalGuardandoConsulta
import kotlinx.coroutines.delay

/*
 * Spec 011, T15: los antecedentes de pediatría como en la web. Personales es una lista de ítems (uno por consulta) con sus
 * internaciones; familiares, la ficha vigente con su nota. Todo sale de `ConsultaViewModel.antecedentesPediatria` (copia local):
 * la pantalla solo guarda en el dispositivo y el envío diferido manda (RF-45). Va dentro de la columna con desplazamiento de la
 * consulta: nada acá se desplaza por su cuenta en vertical (la barra de la web sigue midiendo la columna entera).
 */

const val RENDER_ANTECEDENTES_PERSONALES = "pediatria_antecedentes_personales"
const val RENDER_ANTECEDENTES_FAMILIARES = "pediatria_antecedentes_familiares"

private const val SIN_CARGAR = "sin cargar"
private const val NO_SE_ENVIA = "No se envía a la web"
private const val NO_SE_ENVIO = "No se envió a la web"

/** Antecedentes personales de pediatría (RF-17 a RF-28, RF-35, RF-36, RF-39 a RF-41, RF-43, RF-52, RF-56). */
@Composable
fun AntecedentesPersonalesPediatria(s: SeccionDef, ctx: SeccionContext) {
    if (!ctx.vm.antecedentesComoLaWeb(ctx.especialidad)) { SeccionDeSiempre(s, ctx); return }
    val a = ctx.vm.antecedentesPediatria.collectAsState().value ?: return
    val ui by ctx.vm.ui.collectAsState()
    val internaciones by remember(ctx.consultaId) { ctx.vm.registros(CATEGORIA_INTERNACION, porPaciente = true) }.collectAsState(emptyList())
    val agrupadas = agruparInternaciones(a.items, internaciones)
    val ro = ctx.soloLectura || a.soloLectura
    val editable = a.itemEditableId?.takeUnless { ctx.soloLectura }
    var actualId by remember(ctx.consultaId) { mutableStateOf<Id?>(null) }
    // Al crear el ítem de la consulta queda a la vista (RF-26).
    LaunchedEffect(a.itemEditableId) { a.itemEditableId?.let { actualId = it } }

    SectionCard(s.titulo, icon = iconoSeccion(s.icono ?: "antecedentes"), initiallyExpanded = s.inicialmenteExpandida) {
        AvisosDeLaSeccion(a, conNuevoItem = !ctx.soloLectura)
        AvisosParaCopiar(a.avisosParaCopiar.filter { it.origen != AvisoParaCopiar.NOTA_NO_LLEGADA }, ctx)
        if (a.items.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = a.vista == VistaDeItems.UNO_POR_VEZ, onClick = { ctx.vm.elegirVistaDeItems(VistaDeItems.UNO_POR_VEZ) }, label = { Text("Uno por vez") })
                FilterChip(selected = a.vista == VistaDeItems.TODOS, onClick = { ctx.vm.elegirVistaDeItems(VistaDeItems.TODOS) }, label = { Text("Todos") })
            }
        }
        if (a.puedeNuevoItem && !ctx.soloLectura) ActionRow { AcceptButton("Nuevo ítem", onClick = { ctx.vm.nuevoItem() }) }
        if (a.items.isEmpty()) Text("Sin antecedentes personales cargados", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else when (a.vista) {
            VistaDeItems.UNO_POR_VEZ -> {
                val actual = a.items.firstOrNull { it.id == actualId } ?: a.itemInicial ?: a.items.last()
                val pos = posicion(a.items, actual)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(etiquetaDeItem(actual), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Salud360Colors.Indigo, modifier = Modifier.weight(1f))
                    IconButton(onClick = { actualId = a.items[pos.numero - 2].id }, enabled = pos.hayAnterior) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Anterior")
                    }
                    Text(pos.texto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Salud360Colors.Indigo)
                    IconButton(onClick = { actualId = a.items[pos.numero].id }, enabled = pos.haySiguiente) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Siguiente")
                    }
                }
                ItemPediatria(actual, actual.id == editable && !ro, a.topes, agrupadas.de(actual.id), ctx)
            }
            VistaDeItems.TODOS -> a.itemsEnVista.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Text(etiquetaDeItem(item, conFecha = true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Salud360Colors.Indigo)
                ItemPediatria(item, item.id == editable && !ro, a.topes, agrupadas.de(item.id), ctx)
            }
        }
        if (agrupadas.otras.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Text("Otras internaciones", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            agrupadas.otras.forEach { InternacionFila(it, editable = false, ctx = ctx, onEditar = {}, onQuitar = {}) }
        }
        // RF-40, RF-41: personales ya no tiene nota; la que quedó en el dispositivo se ve, solo para leer, y no viaja.
        a.notaPersonalesVieja?.let {
            TextAreaField("Nota", it, {}, Modifier.fillMaxWidth(), minLines = 2, readOnly = true)
            Text(NO_SE_ENVIA, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Antecedentes familiares de pediatría: la ficha vigente con su nota (RF-6 a RF-13, RF-43, RF-44, RF-56). */
@Composable
fun AntecedentesFamiliaresPediatria(s: SeccionDef, ctx: SeccionContext) {
    if (!ctx.vm.antecedentesComoLaWeb(ctx.especialidad)) { SeccionDeSiempre(s, ctx); return }
    val a = ctx.vm.antecedentesPediatria.collectAsState().value ?: return
    val ficha = a.familiares
    val ro = ctx.soloLectura || a.familiaresSoloLectura

    SectionCard(s.titulo, icon = iconoSeccion(s.icono ?: "familia"), initiallyExpanded = s.inicialmenteExpandida) {
        AvisosDeLaSeccion(a, conNuevoItem = false)
        a.avisoFichaNoVigente?.let { Aviso(it, Salud360Colors.Warning) }
        AvisosParaCopiar(a.avisosParaCopiar.filter { it.origen == AvisoParaCopiar.NOTA_NO_LLEGADA }, ctx)
        val claves = CamposPediatria.CASILLAS_FAMILIARES
        val cargadas = claves.filter { ficha != null && estadoDe(ficha, it) != EstadoCasilla.SIN_CARGAR }
        val nota = ficha?.campos?.get(CamposPediatria.NOTA)?.texto.orEmpty()
        if (ro && cargadas.isEmpty() && nota.isBlank()) Text("Sin antecedentes familiares cargados", color = MaterialTheme.colorScheme.onSurfaceVariant)
        (if (ro) cargadas else claves).forEach { clave ->
            Casilla(FichaAntecedente.FAMILIARES, clave, ficha, ro, a.topes, cantidadDeInternaciones = 0) { ctx.vm.cambiarCampoFamiliares(clave, it) }
        }
        if (!ro || nota.isNotBlank()) {
            TextoConTope("Nota", nota, topeDe(claveDeTope(FichaAntecedente.FAMILIARES, CamposPediatria.NOTA), a.topes), ro, multiline = true) {
                ctx.vm.cambiarCampoFamiliares(CamposPediatria.NOTA, CambioDeCampo.Texto(it))
            }
        }
    }
}

/** Sin API de pediatría configurada: la sección compartida, como siempre (RF-60). */
@Composable
private fun SeccionDeSiempre(s: SeccionDef, ctx: SeccionContext) {
    val ui by ctx.vm.ui.collectAsState()
    AntecedentesSeccion(s, ctx, ui)
}

/** Un ítem de personales: la enfermedad actual, las casillas de tres estados y sus internaciones. */
@Composable
private fun ItemPediatria(item: FichaAntecedente, editable: Boolean, topes: Map<String, Int>, internaciones: List<RegistroClinico>, ctx: SeccionContext) {
    val cat = FichaAntecedente.PERSONALES
    val casillas = CamposPediatria.CASILLAS_PERSONALES.take(4) + CamposPediatria.INTERNACIONES + CamposPediatria.CASILLAS_PERSONALES.drop(4)
    val enfermedad = item.campos[CamposPediatria.ENFERMEDAD_ACTUAL]?.texto.orEmpty()
    val visibles = if (editable) casillas else casillas.filter { estadoDe(item, it) != EstadoCasilla.SIN_CARGAR || (it == CamposPediatria.INTERNACIONES && internaciones.isNotEmpty()) }
    var editando by remember(item.id) { mutableStateOf<RegistroClinico?>(null) }
    var nueva by remember(item.id) { mutableStateOf(false) }
    var quitar by remember(item.id) { mutableStateOf<RegistroClinico?>(null) }
    fun cambiar(clave: String, cambio: CambioDeCampo) = ctx.vm.cambiarCampoItem(clave, cambio)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!editable && enfermedad.isBlank() && visibles.isEmpty()) Text("Sin datos cargados", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (editable || enfermedad.isNotBlank()) {
            TextoConTope(etiquetaDeCampo(cat, CamposPediatria.ENFERMEDAD_ACTUAL), enfermedad, topeDe(claveDeTope(cat, CamposPediatria.ENFERMEDAD_ACTUAL), topes), !editable, multiline = true) {
                cambiar(CamposPediatria.ENFERMEDAD_ACTUAL, CambioDeCampo.Texto(it))
            }
        }
        visibles.forEach { clave ->
            Casilla(cat, clave, item, !editable, topes, internaciones.size) { cambiar(clave, it) }
            if (clave == CamposPediatria.INTERNACIONES) {
                Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    internaciones.forEach { r -> InternacionFila(r, editable, ctx, onEditar = { editando = r }, onQuitar = { quitar = r }) }
                    // RF-36: se cargan solo en el ítem de la consulta abierta creado en la app.
                    if (editable) ActionRow { AcceptButton("Agregar internación", onClick = { nueva = true }) }
                }
            }
        }
    }

    if (nueva || editando != null) InternacionDialog(
        inicial = editando, fechaDefault = ctx.vm.ui.value.consulta?.fecha, topes = topes,
        onGuardar = { fecha, campos ->
            ctx.vm.guardarRegistro(CATEGORIA_INTERNACION, editando?.id, fecha, campos + (HcPediatriaBackend.CAMPO_ITEM to item.id), porPaciente = true)
            // Con una internación cargada, «Internaciones» es Sí (RF-37, RF-39): además el ítem deja de estar vacío y viaja antes.
            if (estadoDe(item, CamposPediatria.INTERNACIONES) != EstadoCasilla.SI) cambiar(CamposPediatria.INTERNACIONES, CambioDeCampo.Estado(EstadoCasilla.SI))
            nueva = false; editando = null
        },
        onCancelar = { nueva = false; editando = null },
    )
    quitar?.let { r ->
        ConfirmDialog("Quitar", "¿Quitar esta internación?", onConfirm = { ctx.vm.eliminarRegistro(r.id); quitar = null }, onDismiss = { quitar = null }, confirmText = "Quitar", destructive = true)
    }
}

/** Una casilla de tres estados (Sí / No / sin cargar) con su detalle cuando está en Sí (RF-1 a RF-4). */
@Composable
private fun Casilla(
    categoria: String, clave: String, ficha: FichaAntecedente?, soloLectura: Boolean, topes: Map<String, Int>,
    cantidadDeInternaciones: Int, onCambio: (CambioDeCampo) -> Unit,
) {
    val estado = ficha?.let { estadoDe(it, clave) } ?: EstadoCasilla.SIN_CARGAR
    val detalle = ficha?.campos?.get(clave)?.detalle.orEmpty()
    val etiqueta = etiquetaDeCampo(categoria, clave)
    Column(Modifier.fillMaxWidth()) {
        if (soloLectura) {
            Text("$etiqueta: ${textoDe(estado)}" + (if (detalle.isNotBlank()) " — $detalle" else ""), style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(etiqueta, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 6.dp))
            val permitidos = estadosPermitidos(clave, cantidadDeInternaciones)
            EstadoCasilla.entries.forEach { e ->
                FilterChip(
                    selected = estado == e, enabled = e in permitidos || estado == e,
                    onClick = { if (estado != e) onCambio(CambioDeCampo.Estado(e)) }, label = { Text(textoDe(e)) },
                )
            }
        }
        if (estado == EstadoCasilla.SI && CamposPediatria.conDetalle(clave)) {
            TextoConTope("Detalle", detalle, topeDe(claveDeTope(categoria, clave), topes), soloLectura = false, multiline = false) {
                onCambio(CambioDeCampo.Detalle(it))
            }
        }
    }
}

private fun textoDe(e: EstadoCasilla) = when (e) {
    EstadoCasilla.SI -> "Sí"
    EstadoCasilla.NO -> "No"
    EstadoCasilla.SIN_CARGAR -> SIN_CARGAR
}

/**
 * Un texto con el tope de la web (RF-8): no deja escribir ni pegar más de lo que entra (no recorta: lo que no entra no se
 * acepta) y desde el 80 % dice cuántos caracteres quedan. Guarda en el dispositivo con retardo, como el resto de los antecedentes.
 */
@Composable
private fun TextoConTope(label: String, valor: String, tope: Int, soloLectura: Boolean, multiline: Boolean, onGuardar: (String) -> Unit) {
    var texto by remember(valor) { mutableStateOf(valor) }
    var dirty by remember { mutableStateOf(false) }
    val guardando = LocalGuardandoConsulta.current
    LaunchedEffect(texto, dirty, guardando) { if (dirty) { if (!guardando) delay(700); onGuardar(texto); dirty = false } }
    CampoConTope(label, texto, tope, soloLectura, multiline) { texto = it; dirty = true }
}

@Composable
private fun CampoConTope(label: String, texto: String, tope: Int, soloLectura: Boolean, multiline: Boolean, onCambio: (String) -> Unit) {
    val alCambiar: (String) -> Unit = { nuevo -> aceptarTexto(texto, nuevo, tope).let { if (it != texto) onCambio(it) } }
    val quedan = if (soloLectura) null else quedanCaracteres(texto, tope)
    if (multiline) {
        TextAreaField(label, texto, alCambiar, Modifier.fillMaxWidth(), minLines = 2, readOnly = soloLectura)
        quedan?.let { Text(textoQuedan(it), style = MaterialTheme.typography.labelSmall, color = Salud360Colors.Danger) }
    } else {
        TextField(label, texto, alCambiar, Modifier.fillMaxWidth(), readOnly = soloLectura, supportingText = quedan?.let(::textoQuedan))
    }
}

private fun textoQuedan(n: Int) = if (n == 1) "Queda 1 carácter" else "Quedan $n caracteres"

@Composable
private fun InternacionFila(r: RegistroClinico, editable: Boolean, ctx: SeccionContext, onEditar: () -> Unit, onQuitar: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                r.fecha?.let { Text(it.toDisplay(), fontWeight = FontWeight.SemiBold) }
                CamposPediatria.TEXTOS_INTERNACION.forEach { c ->
                    val v = r.campos[c].orEmpty()
                    if (v.isNotBlank()) Text("${etiquetaDeInternacion(c)}: $v", style = MaterialTheme.typography.bodyMedium)
                }
            }
            // La de la versión anterior que pasó al aviso para copiar (RF-53): no está en la web.
            if (noSeEnvioALaWeb(r)) StatusChip(NO_SE_ENVIO, Salud360Colors.Warning, pequeno = true)
            if (editable) {
                LinkButton("Editar", onEditar)
                LinkButton("Quitar", onQuitar)
            }
        }
        ArchivosInline(seccion = "registro", ctx = ctx, registroId = r.id, soloLectura = !editable)
    }
}

private fun etiquetaDeInternacion(campo: String) = when (campo) {
    "motivo" -> "Motivo"
    "lugar" -> "Lugar"
    "duracion" -> "Duración"
    "indicacion_alta" -> "Indicación al alta"
    else -> campo
}

/** Alta y edición de una internación, con los topes de la web en cada texto (RF-8). */
@Composable
private fun InternacionDialog(
    inicial: RegistroClinico?, fechaDefault: kotlinx.datetime.LocalDate?, topes: Map<String, Int>,
    onGuardar: (kotlinx.datetime.LocalDate?, Map<String, String>) -> Unit, onCancelar: () -> Unit,
) {
    var fecha by remember { mutableStateOf(inicial?.fecha ?: fechaDefault) }
    var valores by remember { mutableStateOf(inicial?.campos ?: emptyMap()) }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(if (inicial == null) "Nueva internación" else "Editar internación") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Fecha", fecha, { fecha = it })
                CamposPediatria.TEXTOS_INTERNACION.forEach { c ->
                    CampoConTope(etiquetaDeInternacion(c), valores[c].orEmpty(), topeDe(claveDeTope(CATEGORIA_INTERNACION, c), topes), false, multiline = c == "indicacion_alta") {
                        valores = valores + (c to it)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onGuardar(fecha, valores) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

/** Servidor viejo (RF-56), bloque roto (RF-43), lo que la web no guardó (RF-42) y lo que espera «Nuevo ítem» (RF-52). */
@Composable
private fun AvisosDeLaSeccion(a: AntecedentesPediatriaUi, conNuevoItem: Boolean) {
    a.avisoServidorViejo?.let { Aviso(it, Salud360Colors.Warning) }
    a.error?.let { Aviso("No se pudieron leer los antecedentes de la web: $it. Se ve lo último leído, solo para leer.", Salud360Colors.Danger) }
    a.avisoDeEnvio?.let { Aviso(it, Salud360Colors.Danger) }
    if (conNuevoItem) a.avisoNuevoItem?.let { Aviso(it, Salud360Colors.Indigo) }
}

@Composable
private fun Aviso(texto: String, color: Color) {
    Text(texto, style = MaterialTheme.typography.bodySmall, color = if (color == Salud360Colors.Warning) MaterialTheme.colorScheme.onSurface else color,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
}

/** Lo que nunca llegó a la web, para copiar a mano: «Copiar» y «Ya lo copié», que lo borra del dispositivo (RF-44, RF-51, RF-53). */
@Composable
private fun AvisosParaCopiar(avisos: List<AvisoParaCopiar>, ctx: SeccionContext) {
    if (avisos.isEmpty()) return
    val portapapeles = LocalClipboardManager.current
    avisos.forEach { aviso ->
        Column(Modifier.fillMaxWidth()) {
            Text(
                if (aviso.origen == AvisoParaCopiar.NOTA_NO_LLEGADA) "Esta nota nunca llegó a la web; copiala a mano si hace falta:"
                else "Esto nunca llegó a la web; copialo a mano si hace falta:",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(aviso.texto, style = MaterialTheme.typography.bodyMedium)
            ActionRow {
                LinkButton("Copiar", { portapapeles.setText(AnnotatedString(aviso.texto)) })
                LinkButton("Ya lo copié", { ctx.vm.yaLoCopie(aviso.id) })
            }
        }
    }
}
