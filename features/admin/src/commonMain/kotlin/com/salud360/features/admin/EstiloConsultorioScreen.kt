package com.salud360.features.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.salud360.core.data.admin.EstadoDelEditor
import com.salud360.core.data.admin.EstadoDelIcono
import com.salud360.core.data.admin.ImagenElegida
import com.salud360.core.data.admin.PanelEstiloConsultorio
import com.salud360.core.data.admin.TEXTO_COPIA_GUARDADA
import com.salud360.core.data.admin.TEXTO_GUARDANDO
import com.salud360.core.data.admin.TEXTO_TIPO_DE_LETRA_SOLO_WEB
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.colorLegibleSobre
import com.salud360.core.data.consultorio.normalizarColor
import com.salud360.core.data.consultorio.textoSobre
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.ui.components.AcceptButton
import com.salud360.core.ui.components.ActionRow
import com.salud360.core.ui.components.CancelButton
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.LinkButton
import com.salud360.core.ui.components.PillButton
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.SelectField
import com.salud360.core.ui.components.SelectorDeColor
import com.salud360.core.ui.components.TextField
import com.salud360.core.ui.platform.decodificarImagenUi
import com.salud360.core.ui.platform.rememberSelectorDeImagen
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.core.ui.theme.colorDeHex
import com.salud360.core.ui.theme.colorDeTextoAcento

// Spec 010 (T11, plan §7.4; T21, plan §14.7): el editor del consultorio (datos, estilo e ícono) en un diálogo de pantalla
// completa, y las piezas que comparte con el alta (`EditorDeColores`, `VistasPrevias`, `SeccionDeIcono`). Solo dibuja
// `PanelEstiloConsultorio` y `FormularioDeAlta` (core/data, con tests) y les pasa lo que toca el administrador.

private val ETIQUETAS_DE_COLOR = listOf(
    CampoDelEstilo.COLOR_PRIMARIO to "Color primario (barra y pie de la web; barra lateral y botones de la app)",
    CampoDelEstilo.COLOR_SECUNDARIO to "Color secundario (cabecera de la web; acentos de la app)",
    CampoDelEstilo.COLOR_TERCIARIO to "Color terciario (detalles)",
    CampoDelEstilo.COLOR_TITULO to "Color del título",
    CampoDelEstilo.COLOR_SUBTITULO to "Color del subtítulo",
)

private fun ValoresDelEstilo.color(campo: CampoDelEstilo): String = when (campo) {
    CampoDelEstilo.COLOR_PRIMARIO -> primario
    CampoDelEstilo.COLOR_SECUNDARIO -> secundario
    CampoDelEstilo.COLOR_TERCIARIO -> terciario
    CampoDelEstilo.COLOR_TITULO -> titulo
    CampoDelEstilo.COLOR_SUBTITULO -> subtitulo
    CampoDelEstilo.TIPO_DE_LETRA -> ""
}

/** El color de un código escrito, o [siInvalido] mientras no sea válido. */
private fun colorDe(hex: String, siInvalido: Color = Color.Transparent): Color = colorDeHex(normalizarColor(hex)) ?: siInvalido

/** El texto que va encima de [fondo] (blanco o negro, RF-22). */
private fun textoEncima(fondo: String): Color = colorDeHex(normalizarColor(fondo)?.let { textoSobre(it) }) ?: Color.White

/** El ícono guardado de un consultorio (o su copia), leído de `ArchivoStore`; null mientras carga o si no hay. */
@Composable
fun rememberIconoDelConsultorio(c: Consultorio, vm: AdminViewModel): ImageBitmap? {
    val icono by produceState<ImageBitmap?>(null, c.id, c.iconoRuta) {
        value = c.iconoRuta?.let { vm.bytesDelIcono(c)?.let(::decodificarImagenUi) }
    }
    return icono
}

/** El texto corto del ícono para la celda y la segunda línea del listado (RF-1, RF-4, RF-4b, RF-4c). */
fun textoCortoDelIcono(estado: EstadoDelIcono): String = when (estado) {
    EstadoDelIcono.SinIcono -> "Sin ícono"
    is EstadoDelIcono.Guardado -> "Con ícono"
    is EstadoDelIcono.Cargando -> "Cargando…"
    is EstadoDelIcono.NoSeCargo -> "No se cargó"
    EstadoDelIcono.NoDibujable -> "Formato no compatible"
}

/** La miniatura de la columna «Ícono» (28 dp), o el texto corto de su estado (RF-1, RF-4, RF-4b, RF-4c). */
@Composable
fun MiniaturaDelIcono(c: Consultorio, vm: AdminViewModel, estado: EstadoDelIcono) {
    val icono = rememberIconoDelConsultorio(c, vm)
    if (icono != null) {
        Image(icono, contentDescription = "Ícono de ${c.nombre}", contentScale = ContentScale.Fit, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)))
    } else {
        Text(textoCortoDelIcono(estado), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// El editor en un diálogo de pantalla completa (RF-56, RF-56b)
// ---------------------------------------------------------------------------------------------------------------------

/**
 * El editor del consultorio abierto en [panel]: un diálogo de pantalla completa con el título fijo arriba («Editar «…»» o
 * «Ver «…»», siempre a la vista) y las tres partes con scroll. Cerrarlo con cambios pregunta (RF-15). Los avisos se ven en
 * [snackbar] (el del panel), que también se dibuja adentro porque el diálogo tapa el de atrás.
 */
@Composable
fun EditorDeConsultorioDialog(panel: PanelEstiloConsultorio, vm: AdminViewModel, snackbar: SnackbarHostState) {
    val estado by panel.estado.collectAsState()
    val pregunta by panel.pregunta.collectAsState()
    val e = estado ?: return
    val cerrar = { panel.antesDe(panel::cerrar) }
    Dialog(onDismissRequest = cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(e.titulo, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        LinkButton("Cerrar", onClick = cerrar)
                    }
                    HorizontalDivider()
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        e.leyendaInactivo?.let { Text(it, color = Salud360Colors.Danger, fontWeight = FontWeight.SemiBold) }
                        e.avisoSinConexion?.let { Text(it, color = Salud360Colors.Warning, fontWeight = FontWeight.SemiBold) }
                        if (e.guardando) Text(TEXTO_GUARDANDO, color = colorDeTextoAcento(), fontWeight = FontWeight.SemiBold)
                        ParteDatos(panel, e)
                        ParteEstilo(panel, e, vm)
                        SectionCard("Ícono", collapsible = false) {
                            ParteIcono(panel, e, rememberIconoDelConsultorio(e.consultorio, vm))
                        }
                        Spacer(Modifier.height(48.dp))
                    }
                }
                SnackbarDelPanel(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            }
        }
        pregunta?.let { p ->
            ConfirmDialog(p.confirmar, p.texto, onConfirm = panel::confirmar, onDismiss = panel::cancelar, confirmText = p.confirmar, dismissText = p.cancelar, destructive = true)
        }
    }
}

/** RF-57 a RF-61b: nombre, dirección y teléfono, con sus errores, sus leyendas y «Guardar datos». */
@Composable
private fun ParteDatos(panel: PanelEstiloConsultorio, e: EstadoDelEditor) {
    SectionCard("Datos", collapsible = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val soloLectura = !e.puedeEditarDatos
            TextField(
                "Nombre", e.nombre, { panel.cambiarDatos(CampoDeDatos.NOMBRE, it) }, Modifier.fillMaxWidth(), readOnly = soloLectura,
                isError = CampoDeDatos.NOMBRE in e.erroresDeDatos, supportingText = e.erroresDeDatos[CampoDeDatos.NOMBRE],
            )
            TextField(
                "Dirección", e.direccion, { panel.cambiarDatos(CampoDeDatos.DIRECCION, it) }, Modifier.fillMaxWidth(), readOnly = soloLectura,
                isError = CampoDeDatos.DIRECCION in e.erroresDeDatos, supportingText = e.erroresDeDatos[CampoDeDatos.DIRECCION],
            )
            TextField(
                "Teléfono (opcional)", e.telefono, { panel.cambiarDatos(CampoDeDatos.TELEFONO, it) }, Modifier.fillMaxWidth(), readOnly = soloLectura,
                keyboardType = KeyboardType.Phone, isError = CampoDeDatos.TELEFONO in e.erroresDeDatos, supportingText = e.erroresDeDatos[CampoDeDatos.TELEFONO],
            )
            e.leyendasDeDatos.forEach { Text(it, color = Salud360Colors.Warning, style = MaterialTheme.typography.bodySmall) }
            ActionRow {
                PillButton(if (e.guardandoDatos) TEXTO_GUARDANDO else "Guardar datos", onClick = panel::guardarDatos, enabled = e.puedeGuardarDatos)
            }
        }
    }
}

/** RF-7 a RF-15 y RF-61c a RF-61e: los colores, el tipo de letra, «Guardar estilo», los dos «volver» y la vista previa. */
@Composable
private fun ParteEstilo(panel: PanelEstiloConsultorio, e: EstadoDelEditor, vm: AdminViewModel) {
    SectionCard("Estilo", collapsible = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            e.leyenda?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            e.avisoDeTurnos?.let { Text(it, color = Salud360Colors.Warning) }
            EditorDeColores(e.valores, e.erroresDeColor, e.soloLectura, panel::cambiarColor, panel::cambiarTipoDeLetra)
            e.avisosDeContraste.forEach { Text("⚠ $it", color = Salud360Colors.Warning) }
            ActionRow {
                PillButton("Guardar estilo", onClick = panel::guardar, enabled = e.puedeGuardar)
                LinkButton("Restablecer los colores de la app", onClick = panel::restablecerColores, enabled = !e.soloLectura)
                CancelButton("Volver al estilo por defecto", onClick = panel::pedirVolverAlDefecto, enabled = e.puedeVolverAlDefecto)
            }
            val icono = rememberIconoDelConsultorio(e.consultorio, vm)
            val vistaIcono = e.imagen?.takeIf { it.valida }?.let { remember(it) { decodificarImagenUi(it.bytes) } } ?: icono
            VistasPrevias(e.valores, e.consultorio.nombre, vistaIcono)
        }
    }
}

@Composable
private fun ParteIcono(panel: PanelEstiloConsultorio, e: EstadoDelEditor, vigente: ImageBitmap?) {
    SeccionDeIcono(
        imagen = e.imagen,
        habilitado = !e.soloLectura,
        onElegida = panel::elegirImagen,
        onDescartar = panel::descartarImagen,
        vigente = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vigente != null) Image(vigente, contentDescription = "Ícono vigente", contentScale = ContentScale.Fit, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
                val texto = when (val i = e.icono) {
                    is EstadoDelIcono.NoSeCargo -> if (vigente != null) "${i.texto} ($TEXTO_COPIA_GUARDADA)" else i.texto
                    is EstadoDelIcono.Guardado -> if (vigente == null) "Cargando ícono…" else null
                    else -> i.texto
                }
                texto?.let { Text(it) }
            }
        },
        acciones = {
            PillButton("Subir ícono", onClick = panel::subirIcono, enabled = e.puedeSubir)
            CancelButton("Quitar ícono", onClick = panel::pedirQuitarIcono, enabled = e.puedeQuitar)
        },
    )
}

// ---------------------------------------------------------------------------------------------------------------------
// Piezas compartidas con el alta (RF-62)
// ---------------------------------------------------------------------------------------------------------------------

/** RF-7, RF-8: los cinco colores (muestra, código y «Elegir») y el tipo de letra. */
@Composable
fun EditorDeColores(
    valores: ValoresDelEstilo,
    errores: Map<CampoDelEstilo, String>,
    soloLectura: Boolean,
    onColor: (CampoDelEstilo, String) -> Unit,
    onTipoDeLetra: (TipoDeLetra) -> Unit,
) {
    var eligiendo by remember { mutableStateOf<CampoDelEstilo?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ETIQUETAS_DE_COLOR.forEach { (campo, etiqueta) ->
            val texto = valores.color(campo)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(colorDe(texto))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                )
                TextField(
                    label = etiqueta, value = texto, onValueChange = { onColor(campo, it) },
                    modifier = Modifier.weight(1f), readOnly = soloLectura,
                    isError = campo in errores, supportingText = errores[campo], placeholder = "#1a5276",
                )
                LinkButton("Elegir", onClick = { eligiendo = campo }, enabled = !soloLectura)
            }
        }
        SelectField(
            label = "Tipo de letra de la navegación", value = valores.tipoDeLetra.nombre,
            options = TipoDeLetra.entries.map { it.nombre },
            onValueChange = { n -> TipoDeLetra.entries.firstOrNull { it.nombre == n }?.let(onTipoDeLetra) },
            readOnly = soloLectura, allowEmpty = false,
        )
        Text(TEXTO_TIPO_DE_LETRA_SOLO_WEB, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    eligiendo?.let { campo ->
        SelectorDeColor(
            titulo = ETIQUETAS_DE_COLOR.first { it.first == campo }.second.substringBefore(" ("),
            inicial = valores.color(campo),
            onElegido = { onColor(campo, it); eligiendo = null },
            onCancelar = { eligiendo = null },
        )
    }
}

/** RF-9: la web de turnos y la app en modo claro, con [nombre] y [icono]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VistasPrevias(valores: ValoresDelEstilo, nombre: String, icono: ImageBitmap?) {
    Text("Vista previa", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        VistaPreviaWeb(valores, nombre, icono)
        VistaPreviaApp(valores, nombre, icono)
    }
}

/**
 * RF-16, RF-17 (y RF-62 en el alta): [vigente] (lo que hay ahora, si corresponde), la imagen elegida con su aviso, «Elegir
 * imagen», [acciones] (las del editor) y «Descartar imagen».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeccionDeIcono(
    imagen: ImagenElegida?,
    habilitado: Boolean,
    onElegida: (nombre: String, bytes: ByteArray, sePudoAbrir: Boolean) -> Unit,
    onDescartar: () -> Unit,
    vigente: @Composable () -> Unit = {},
    acciones: @Composable () -> Unit = {},
) {
    // RF-16/RF-17: además de la cabecera, la imagen tiene que poder abrirse (la decodifica la plataforma).
    val elegir = rememberSelectorDeImagen { nombre, bytes -> onElegida(nombre, bytes, decodificarImagenUi(bytes) != null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        vigente()
        imagen?.let { img ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (img.valida) remember(img) { decodificarImagenUi(img.bytes) }?.let {
                    // Como la guarda turnos: 300 × 300 sin conservar la proporción (RF-16).
                    Image(it, contentDescription = "Imagen elegida", contentScale = ContentScale.FillBounds, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
                }
                Column(Modifier.weight(1f)) {
                    Text(img.nombre, fontWeight = FontWeight.SemiBold)
                    Text(img.aviso, color = if (img.valida) MaterialTheme.colorScheme.onSurfaceVariant else Salud360Colors.Danger)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AcceptButton("Elegir imagen", onClick = elegir, enabled = habilitado)
            acciones()
            if (imagen != null) LinkButton("Descartar imagen", onClick = onDescartar)
        }
    }
}

/** RF-9: la página del consultorio en la web de turnos: barra, cabecera con ícono, título y subtítulo, y pie. */
@Composable
private fun VistaPreviaWeb(v: ValoresDelEstilo, nombre: String, icono: ImageBitmap?) {
    Column(Modifier.width(280.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))) {
        Text("Web de turnos", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp))
        Row(Modifier.fillMaxWidth().background(colorDe(v.primario, Color.Gray)).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Inicio", "Turnos", "Contacto").forEach { Text(it, color = textoEncima(v.primario), style = MaterialTheme.typography.labelMedium) }
        }
        Row(
            Modifier.fillMaxWidth().background(colorDe(v.secundario, Color.LightGray)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconoOLogo(icono, colorDe(v.titulo, Color.White), 40)
            Column {
                Text(nombre, color = colorDe(v.titulo, Color.White), fontWeight = FontWeight.Bold)
                Text("Pedí tu turno online", color = colorDe(v.subtitulo, Color.White), style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Tipo de letra: ${v.tipoDeLetra.nombre} — $TEXTO_TIPO_DE_LETRA_SOLO_WEB", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 8.dp))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().background(colorDe(v.primario, Color.Gray)).padding(8.dp)) {
            Text("Pie de página", color = textoEncima(v.primario), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * RF-9: la app en modo claro: la barra lateral con la cabecera de RF-24 y botones principales, secundarios y acentos. Muestra
 * lo que se va a ver: un título o subtítulo que no se lee sobre el primario, en blanco o negro (`colorLegibleSobre`).
 */
@Composable
private fun VistaPreviaApp(v: ValoresDelEstilo, nombre: String, icono: ImageBitmap?) {
    val titulo = colorDe(colorLegibleSobre(v.titulo, v.primario) ?: v.titulo, Color.White)
    val subtitulo = colorDe(colorLegibleSobre(v.subtitulo, v.primario) ?: v.subtitulo, Color.White)
    Row(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))) {
        Column(
            Modifier.width(112.dp).height(260.dp).background(colorDe(v.primario, Color.Gray)).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconoOLogo(icono, titulo, 40)
            Text(nombre, color = titulo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text("Ana Pérez · Médico", color = subtitulo, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            listOf("Agenda", "Pacientes", "Config").forEach { Text(it, color = titulo, style = MaterialTheme.typography.labelSmall) }
        }
        Column(Modifier.width(180.dp).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("App (modo claro)", style = MaterialTheme.typography.labelSmall)
            Muestra("Botón principal", v.primario)
            Muestra("Botón secundario", v.secundario)
            Muestra("Acento", v.terciario)
        }
    }
}

@Composable
private fun Muestra(texto: String, fondo: String) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(colorDe(fondo, Color.Gray)).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(texto, color = textoEncima(fondo), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun IconoOLogo(icono: ImageBitmap?, tinte: Color, lado: Int) {
    if (icono != null) Image(icono, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.size(lado.dp).clip(RoundedCornerShape(6.dp)))
    else Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = tinte, modifier = Modifier.size(lado.dp))
}
