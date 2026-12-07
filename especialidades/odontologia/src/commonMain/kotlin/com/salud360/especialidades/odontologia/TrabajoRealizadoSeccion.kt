package com.salud360.especialidades.odontologia

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.DeTusTrabajos
import com.salud360.core.data.odontologia.TextosDeudores
import com.salud360.core.data.odontologia.montoParaMostrar
import com.salud360.core.ui.theme.Salud360Colors
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.salud360.core.data.odontologia.fechaParaMostrar
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextField
import com.salud360.features.hc.SeccionContext
import org.koin.compose.koinInject

/** Spec 103 (RF-36): «De tus trabajos: <saldo>» y, si alguna fila del médico no salió, «Hay cambios sin enviar». */
data class LineaDeTusTrabajos(val texto: String, val marca: String?)

/** `null` (no se muestra) sin filas del médico o si la web no dice cuáles son (RF-36). */
fun lineaDeTusTrabajos(d: DeTusTrabajos?): LineaDeTusTrabajos? = d?.let {
    LineaDeTusTrabajos("${TextosDeudores.DE_TUS_TRABAJOS}: ${montoParaMostrar(it.saldo)}", TextosDeudores.CAMBIOS_SIN_ENVIAR.takeIf { _ -> it.conCambiosSinEnviar })
}

// Anchos de las columnas de la tabla: si no entran, la tabla se desplaza a lo ancho.
private val COL_FECHA = 110.dp
private val COL_TRABAJO = 240.dp
private val COL_MONTO = 100.dp
private val COL_ACCION = 112.dp

/**
 * «Trabajo Realizado» (spec 101, RF-60 a RF-69b, RF-75): «Fecha» (hoy por defecto), «Trabajo Realizado», «Debe», «Haber»,
 * «Saldo» (solo lectura) y «Agregar»; debajo, la tabla del paciente (Fecha, Trabajo Realizado, Debe, Haber, Saldo, Acción) por
 * fecha y orden de carga con el saldo acumulado. Las filas no se editan, solo se eliminan (con confirmación). Montos enteros
 * sin separador de miles; fechas dd/mm/aaaa. Siempre editable (RF-6b) y cerrada al empezar (RF-5).
 */
@Composable
fun TrabajoRealizadoSeccion(s: SeccionDef, ctx: SeccionContext) = TrabajoRealizadoSeccion(s, rememberEntorno(ctx, "trabajo_realizado"))

/** La sección con su [EntornoDeSeccion]: el de una consulta o el de la vista sin consulta (spec 102, RF-54). */
@Composable
internal fun TrabajoRealizadoSeccion(s: SeccionDef, ctx: EntornoDeSeccion) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoTrabajos(
            ctx.scope, DatosTrabajosDelRepositorio(repo, ctx.pacienteId, ctx.consultaId), ::hoy, avisos, soloLectura = ctx.soloLectura,
            conDecimales = ctx.conLaWeb,
        )
    }
    val ausencias = rememberAusencias(ctx, repo)

    Column {
        SectionCard(s.titulo, initiallyExpanded = false, trailing = ctx.etiqueta?.let { e -> { StatusChip(e, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } }) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }
            // Spec 102 (RF-50): con la lectura de la web no hay alta; «Saldo» queda (el saldo actual, RF-44).
            if (!estado.soloLectura) {
                DateField(T.FECHA, estado.fecha, estado::cambiarFecha)
                TextField(T.TRABAJO_REALIZADO, estado.texto, estado::escribir, placeholder = T.AYUDA_TRABAJO_REALIZADO)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!estado.soloLectura) {
                    TextField(T.DEBE, estado.debe, estado::escribirDebe, Modifier.weight(1f), keyboardType = if (estado.conDecimales) KeyboardType.Decimal else KeyboardType.Number)
                    TextField(T.HABER, estado.haber, estado::escribirHaber, Modifier.weight(1f), keyboardType = if (estado.conDecimales) KeyboardType.Decimal else KeyboardType.Number)
                }
                TextField(T.SALDO, textoDeMonto(estado.saldoMostrado, deLaWeb = estado.conDecimales), {}, Modifier.weight(1f), readOnly = true)
            }
            // Spec 103 (RF-35, RF-36): el saldo total sigue arriba; «De tus trabajos», solo con la web y el médico de la consulta.
            if (ctx.conLaWeb && ctx.medicoId != null) {
                val deTus by remember(ctx.pacienteId, ctx.medicoId) { repo.observarDeTusTrabajos(ctx.pacienteId, ctx.medicoId) }.collectAsState(null)
                lineaDeTusTrabajos(deTus)?.let { l ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(l.texto, style = MaterialTheme.typography.bodyMedium)
                        l.marca?.let { StatusChip(it, Salud360Colors.Warning, pequeno = true) }
                    }
                }
            }
            if (!estado.soloLectura) Button(onClick = estado::agregar) { Text(T.AGREGAR) }
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Encabezado(T.FECHA, COL_FECHA)
                    Encabezado(T.TRABAJO_REALIZADO, COL_TRABAJO)
                    Encabezado(T.DEBE, COL_MONTO, TextAlign.End)
                    Encabezado(T.HABER, COL_MONTO, TextAlign.End)
                    Encabezado(T.SALDO, COL_MONTO, TextAlign.End)
                    if (!estado.soloLectura) Encabezado(T.ACCION, COL_ACCION, TextAlign.Center)
                }
                HorizontalDivider(Modifier.width(COL_FECHA + COL_TRABAJO + COL_MONTO * 3 + if (estado.soloLectura) 0.dp else COL_ACCION))
                val envios = rememberEnvios(ctx.pacienteId)
                estado.filas.forEach { Fila(it, estado, ausencias.marcaDeFila(it.trabajo.id), EnvioDeDato(ctx, it.trabajo.id, envios) { estado.recargar(); ausencias.recargar() }) }
            }
        }
        AvisoBreveVista(avisos.actual)
    }

    estado.edicion?.let { DialogoEditarTrabajo(it, estado, avisos) }
    estado.bajaPorConfirmar?.let { trabajo ->
        ConfirmDialog(
            title = T.CONFIRMAR_ELIMINAR_TRABAJO,
            message = trabajo.texto,
            onConfirm = estado::confirmarBaja,
            onDismiss = estado::cancelarBaja,
            destructive = true,
        )
    }
}

@Composable
private fun Encabezado(texto: String, ancho: Dp, alineacion: TextAlign = TextAlign.Start) {
    Text(
        texto,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = alineacion,
        modifier = Modifier.width(ancho),
    )
}

/** RF-69: montos y saldo enteros, sin decimales ni separador de miles; el saldo negativo, con signo menos. */
@Composable
private fun Fila(fila: TrabajoConSaldo, estado: EstadoTrabajos, marca: String?, envio: EnvioDeDato) {
    val t = fila.trabajo
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(fechaParaMostrar(t.fecha), modifier = Modifier.width(COL_FECHA))
        Column(Modifier.width(COL_TRABAJO)) {
            Text(t.texto)
            MarcaDeLaWeb(marca)
            // Spec 104 (RF-30): el estado del envío de la fila.
            EnvioDelDato(envio)
        }
        // Spec 102 (RF-44b) y 104 (RF-52): con la web, dos decimales y signo; lo del dispositivo (la 101), entero.
        val deLaWeb = estado.conDecimales
        Text(textoDeMonto(t.debe, deLaWeb), textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        Text(textoDeMonto(t.haber, deLaWeb), textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        Text(textoDeMonto(fila.saldo, deLaWeb), textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        if (!estado.soloLectura) Row(Modifier.width(COL_ACCION), horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { estado.abrirEdicion(t) }) {
                Icon(Icons.Default.Edit, contentDescription = T.EDITAR)
            }
            IconButton(onClick = { estado.pedirBaja(t) }) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar trabajo", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * RF-69c a RF-69f, RF-76: «Editar trabajo realizado» con «Fecha», «Trabajo Realizado», «Debe» y «Haber» (los montos con las
 * reglas del alta). Los avisos se ven también dentro del diálogo, que tapa la pantalla.
 */
@Composable
private fun DialogoEditarTrabajo(edicion: EdicionTrabajo, estado: EstadoTrabajos, avisos: AvisosBreves) {
    AlertDialog(
        onDismissRequest = estado::cancelarEdicion,
        title = { Text(T.EDITAR_TRABAJO_REALIZADO) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(T.FECHA, edicion.fecha, estado::cambiarFechaEdicion)
                TextField(T.TRABAJO_REALIZADO, edicion.texto, estado::escribirEdicion, placeholder = T.AYUDA_TRABAJO_REALIZADO)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(T.DEBE, edicion.debe, estado::escribirDebeEdicion, Modifier.weight(1f), keyboardType = if (estado.conDecimales) KeyboardType.Decimal else KeyboardType.Number)
                    TextField(T.HABER, edicion.haber, estado::escribirHaberEdicion, Modifier.weight(1f), keyboardType = if (estado.conDecimales) KeyboardType.Decimal else KeyboardType.Number)
                }
                AvisoBreveVista(avisos.actual)
            }
        },
        confirmButton = { TextButton(onClick = estado::guardarEdicion, enabled = !estado.guardandoEdicion) { Text(T.GUARDAR) } },
        dismissButton = { TextButton(onClick = estado::cancelarEdicion) { Text(T.CANCELAR) } },
    )
}
