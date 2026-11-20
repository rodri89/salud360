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
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.fechaParaMostrar
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.TextField
import com.salud360.features.hc.SeccionContext
import org.koin.compose.koinInject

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
fun TrabajoRealizadoSeccion(s: SeccionDef, ctx: SeccionContext) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId) {
        EstadoTrabajos(ctx.vm.viewModelScope, DatosTrabajosDelRepositorio(repo, ctx.pacienteId, ctx.consultaId), ::hoy, avisos)
    }

    Column {
        SectionCard(s.titulo, initiallyExpanded = false) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar() }
            DateField(T.FECHA, estado.fecha, estado::cambiarFecha)
            TextField(T.TRABAJO_REALIZADO, estado.texto, estado::escribir, placeholder = T.AYUDA_TRABAJO_REALIZADO)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(T.DEBE, estado.debe, estado::escribirDebe, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                TextField(T.HABER, estado.haber, estado::escribirHaber, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                TextField(T.SALDO, "${estado.saldoMostrado}", {}, Modifier.weight(1f), readOnly = true)
            }
            Button(onClick = estado::agregar) { Text(T.AGREGAR) }
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Encabezado(T.FECHA, COL_FECHA)
                    Encabezado(T.TRABAJO_REALIZADO, COL_TRABAJO)
                    Encabezado(T.DEBE, COL_MONTO, TextAlign.End)
                    Encabezado(T.HABER, COL_MONTO, TextAlign.End)
                    Encabezado(T.SALDO, COL_MONTO, TextAlign.End)
                    Encabezado(T.ACCION, COL_ACCION, TextAlign.Center)
                }
                HorizontalDivider(Modifier.width(COL_FECHA + COL_TRABAJO + COL_MONTO * 3 + COL_ACCION))
                estado.filas.forEach { Fila(it, estado) }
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
private fun Fila(fila: TrabajoConSaldo, estado: EstadoTrabajos) {
    val t = fila.trabajo
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(fechaParaMostrar(t.fecha), modifier = Modifier.width(COL_FECHA))
        Text(t.texto, modifier = Modifier.width(COL_TRABAJO))
        Text("${t.debe}", textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        Text("${t.haber}", textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        Text("${fila.saldo}", textAlign = TextAlign.End, modifier = Modifier.width(COL_MONTO))
        Row(Modifier.width(COL_ACCION), horizontalArrangement = Arrangement.Center) {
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
                    TextField(T.DEBE, edicion.debe, estado::escribirDebeEdicion, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    TextField(T.HABER, edicion.haber, estado::escribirHaberEdicion, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                }
                AvisoBreveVista(avisos.actual)
            }
        },
        confirmButton = { TextButton(onClick = estado::guardarEdicion, enabled = !estado.guardandoEdicion) { Text(T.GUARDAR) } },
        dismissButton = { TextButton(onClick = estado::cancelarEdicion) { Text(T.CANCELAR) } },
    )
}
