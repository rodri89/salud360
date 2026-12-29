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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salud360.core.data.admin.EstadoDelEditor
import com.salud360.core.data.admin.EstadoDelIcono
import com.salud360.core.data.admin.PanelEstiloConsultorio
import com.salud360.core.data.admin.TEXTO_COPIA_GUARDADA
import com.salud360.core.data.admin.TEXTO_GUARDANDO
import com.salud360.core.data.admin.TEXTO_TIPO_DE_LETRA_SOLO_WEB
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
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

// Spec 010 (T11, plan §7.4): el editor de estilo e ícono de un consultorio en la pestaña «Consultorios» del administrador. Solo
// dibuja `PanelEstiloConsultorio` (core/data, con tests) y le pasa lo que toca el administrador.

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

/** La miniatura de la columna «Ícono»: la imagen, o el texto de su estado (RF-1, RF-4, RF-4b, RF-4c). */
@Composable
fun MiniaturaDelIcono(c: Consultorio, vm: AdminViewModel, estado: EstadoDelIcono) {
    val icono = rememberIconoDelConsultorio(c, vm)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (icono != null) Image(icono, contentDescription = "Ícono de ${c.nombre}", contentScale = ContentScale.Fit, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)))
        val texto = when {
            estado is EstadoDelIcono.NoSeCargo && icono != null -> "${estado.texto} ($TEXTO_COPIA_GUARDADA)"
            icono != null && estado is EstadoDelIcono.Guardado -> null
            else -> estado.texto
        }
        texto?.let { Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp)) }
    }
}

/** El editor del consultorio abierto en [panel], con sus confirmaciones. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstiloConsultorioScreen(panel: PanelEstiloConsultorio, vm: AdminViewModel) {
    val estado by panel.estado.collectAsState()
    val pregunta by panel.pregunta.collectAsState()
    val e = estado ?: return
    SectionCard("Estilo e ícono de «${e.consultorio.nombre}»", collapsible = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionRow { LinkButton("Cerrar", onClick = { panel.antesDe(panel::cerrar) }) }
            e.leyendaInactivo?.let { Text(it, color = Salud360Colors.Danger, fontWeight = FontWeight.SemiBold) }
            e.avisoSinConexion?.let { Text(it, color = Salud360Colors.Warning, fontWeight = FontWeight.SemiBold) }
            if (e.guardando) Text(TEXTO_GUARDANDO, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
            e.leyenda?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            e.avisoDeTurnos?.let { Text(it, color = Salud360Colors.Warning) }

            Colores(panel, e)
            TipoDeLetraElegido(panel, e)
            e.avisosDeContraste.forEach { Text("⚠ $it", color = Salud360Colors.Warning) }

            ActionRow {
                PillButton("Guardar en turnos", onClick = panel::guardar, enabled = e.puedeGuardar)
                CancelButton("Volver al estilo por defecto", onClick = panel::pedirVolverAlDefecto, enabled = e.puedeVolverAlDefecto)
            }

            Text("Vista previa", style = MaterialTheme.typography.titleMedium)
            val icono = rememberIconoDelConsultorio(e.consultorio, vm)
            val vistaIcono = e.imagen?.takeIf { it.valida }?.let { remember(it) { decodificarImagenUi(it.bytes) } } ?: icono
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                VistaPreviaWeb(e, vistaIcono)
                VistaPreviaApp(e, vistaIcono)
            }

            Icono(panel, e, icono)
        }
    }
    pregunta?.let { p ->
        ConfirmDialog(p.confirmar, p.texto, onConfirm = panel::confirmar, onDismiss = panel::cancelar, confirmText = p.confirmar, dismissText = p.cancelar, destructive = true)
    }
}

@Composable
private fun Colores(panel: PanelEstiloConsultorio, e: EstadoDelEditor) {
    var eligiendo by remember { mutableStateOf<CampoDelEstilo?>(null) }
    ETIQUETAS_DE_COLOR.forEach { (campo, etiqueta) ->
        val texto = e.valores.color(campo)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(colorDe(texto))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
            )
            TextField(
                label = etiqueta, value = texto, onValueChange = { panel.cambiarColor(campo, it) },
                modifier = Modifier.weight(1f), readOnly = e.leyendaInactivo != null,
                isError = campo in e.erroresDeColor, supportingText = e.erroresDeColor[campo], placeholder = "#1a5276",
            )
            LinkButton("Elegir", onClick = { eligiendo = campo }, enabled = e.leyendaInactivo == null)
        }
    }
    eligiendo?.let { campo ->
        SelectorDeColor(
            titulo = ETIQUETAS_DE_COLOR.first { it.first == campo }.second.substringBefore(" ("),
            inicial = e.valores.color(campo),
            onElegido = { panel.cambiarColor(campo, it); eligiendo = null },
            onCancelar = { eligiendo = null },
        )
    }
}

@Composable
private fun TipoDeLetraElegido(panel: PanelEstiloConsultorio, e: EstadoDelEditor) {
    SelectField(
        label = "Tipo de letra de la navegación", value = e.valores.tipoDeLetra.nombre,
        options = TipoDeLetra.entries.map { it.nombre },
        onValueChange = { n -> TipoDeLetra.entries.firstOrNull { it.nombre == n }?.let(panel::cambiarTipoDeLetra) },
        readOnly = e.leyendaInactivo != null, allowEmpty = false,
    )
    Text(TEXTO_TIPO_DE_LETRA_SOLO_WEB, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** RF-9: la página del consultorio en la web de turnos: barra, cabecera con ícono, título y subtítulo, y pie. */
@Composable
private fun VistaPreviaWeb(e: EstadoDelEditor, icono: ImageBitmap?) {
    val v = e.valores
    Column(Modifier.width(320.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))) {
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
                Text(e.consultorio.nombre, color = colorDe(v.titulo, Color.White), fontWeight = FontWeight.Bold)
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

/** RF-9: la app en modo claro: la barra lateral con la cabecera de RF-24 y botones principales, secundarios y acentos. */
@Composable
private fun VistaPreviaApp(e: EstadoDelEditor, icono: ImageBitmap?) {
    val v = e.valores
    val titulo = colorDe(v.titulo, Color.White)
    Row(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))) {
        Column(
            Modifier.width(112.dp).height(260.dp).background(colorDe(v.primario, Color.Gray)).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconoOLogo(icono, titulo, 40)
            Text(e.consultorio.nombre, color = titulo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text("Ana Pérez · Médico", color = colorDe(v.subtitulo, Color.White), style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            listOf("Agenda", "Pacientes", "Config").forEach { Text(it, color = titulo, style = MaterialTheme.typography.labelSmall) }
        }
        Column(Modifier.width(200.dp).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** RF-16 a RF-21: el ícono vigente, la imagen elegida con su aviso, «Subir ícono» y «Quitar ícono». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Icono(panel: PanelEstiloConsultorio, e: EstadoDelEditor, vigente: ImageBitmap?) {
    // RF-16/RF-17: además de la cabecera, la imagen tiene que poder abrirse (la decodifica la plataforma).
    val elegir = rememberSelectorDeImagen { nombre, bytes -> panel.elegirImagen(nombre, bytes, sePudoAbrir = decodificarImagenUi(bytes) != null) }
    Text("Ícono", style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vigente != null) Image(vigente, contentDescription = "Ícono vigente", contentScale = ContentScale.Fit, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
        val texto = when (val i = e.icono) {
            is EstadoDelIcono.NoSeCargo -> if (vigente != null) "${i.texto} ($TEXTO_COPIA_GUARDADA)" else i.texto
            is EstadoDelIcono.Guardado -> if (vigente == null) "Cargando ícono…" else null
            else -> i.texto
        }
        texto?.let { Text(it) }
    }
    e.imagen?.let { img ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (img.valida) remember(img) { decodificarImagenUi(img.bytes) }?.let {
                // Como la guarda turnos: 300 × 300 sin conservar la proporción (RF-16).
                Image(it, contentDescription = "Imagen elegida", contentScale = ContentScale.FillBounds, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
            }
            Column {
                Text(img.nombre, fontWeight = FontWeight.SemiBold)
                Text(img.aviso, color = if (img.valida) MaterialTheme.colorScheme.onSurfaceVariant else Salud360Colors.Danger)
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AcceptButton("Elegir imagen", onClick = elegir, enabled = e.leyendaInactivo == null)
        PillButton("Subir ícono", onClick = panel::subirIcono, enabled = e.puedeSubir)
        if (e.imagen != null) LinkButton("Descartar imagen", onClick = panel::descartarImagen)
        CancelButton("Quitar ícono", onClick = panel::pedirQuitarIcono, enabled = e.puedeQuitar)
    }
}
