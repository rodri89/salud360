package com.salud360.especialidades.odontologia

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.fechaParaMostrar
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.CalendarioDialog
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextField
import com.salud360.features.hc.SeccionContext
import org.koin.compose.koinInject

// Anchos de las columnas de la tabla: si no entran, la tabla se desplaza a lo ancho.
private val COL_FECHA = 150.dp
private val COL_TRABAJO = 280.dp
private val COL_COMPLETADO = 110.dp
private val COL_ACCION = 112.dp

/**
 * «Plan de Tratamiento» (spec 101, RF-50 a RF-58, RF-75): «Trabajo a realizar» y «Agregar» arriba; debajo, la tabla del paciente
 * (Fecha, Trabajo a realizar, Completado, Acción) siempre en el orden de la web. La fecha se cambia con el calendario de la app
 * (dejarla vacía no hace nada), la casilla marca completado, el texto no se edita y la baja pide confirmación. Fechas dd/mm/aaaa.
 * Siempre editable (RF-6b) y cerrada al empezar (RF-5).
 */
@Composable
fun PlanTratamientoSeccion(s: SeccionDef, ctx: SeccionContext) = PlanTratamientoSeccion(s, rememberEntorno(ctx, "plan_tratamiento"))

/** La sección con su [EntornoDeSeccion]: el de una consulta o el de la vista sin consulta (spec 102, RF-54). */
@Composable
internal fun PlanTratamientoSeccion(s: SeccionDef, ctx: EntornoDeSeccion) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoPlan(ctx.scope, DatosPlanDelRepositorio(repo, ctx.pacienteId, ctx.consultaId), ::hoy, avisos, soloLectura = ctx.soloLectura)
    }
    val ausencias = rememberAusencias(ctx, repo)

    Column {
        SectionCard(s.titulo, initiallyExpanded = false, trailing = ctx.etiqueta?.let { e -> { StatusChip(e, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } }) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }
            // Spec 102 (RF-50): con la lectura de la web no hay alta.
            if (!estado.soloLectura) {
                TextField(T.TRABAJO_A_REALIZAR, estado.texto, estado::escribir, placeholder = T.AYUDA_TRABAJO_A_REALIZAR)
                Button(onClick = estado::agregar) { Text(T.AGREGAR) }
            }
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Encabezado(T.FECHA, COL_FECHA)
                    Encabezado(T.TRABAJO_A_REALIZAR, COL_TRABAJO)
                    Encabezado(T.COMPLETADO, COL_COMPLETADO)
                    if (!estado.soloLectura) Encabezado(T.ACCION, COL_ACCION)
                }
                HorizontalDivider(Modifier.width(COL_FECHA + COL_TRABAJO + COL_COMPLETADO + if (estado.soloLectura) 0.dp else COL_ACCION))
                val envios = rememberEnvios(ctx.pacienteId)
                estado.trabajos.forEach { Fila(it, estado, ausencias.marcaDeFila(it.id), EnvioDeDato(ctx, it.id, envios) { estado.recargar(); ausencias.recargar() }) }
            }
        }
        AvisoBreveVista(avisos.actual)
    }

    estado.edicion?.let { DialogoEditarPlan(it, estado, avisos) }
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
private fun Encabezado(texto: String, ancho: Dp) {
    Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(ancho))
}

@Composable
private fun Fila(trabajo: TrabajoPlan, estado: EstadoPlan, marca: String?, envio: EnvioDeDato) {
    var elegirFecha by remember(trabajo.id) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (estado.soloLectura) {
            Text(fechaParaMostrar(trabajo.fecha), modifier = Modifier.width(COL_FECHA))
        } else {
            TextButton(onClick = { elegirFecha = true }, modifier = Modifier.width(COL_FECHA)) {
                Text(fechaParaMostrar(trabajo.fecha))
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.CalendarMonth, contentDescription = "Cambiar la fecha", modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.width(COL_TRABAJO)) {
            Text(trabajo.texto)
            MarcaDeLaWeb(marca)
            // Spec 104 (RF-30): el estado del envío de la fila (sus cambios salen cada uno por separado, RF-42).
            EnvioDelDato(envio)
        }
        Row(Modifier.width(COL_COMPLETADO), horizontalArrangement = Arrangement.Center) {
            Checkbox(trabajo.completado, onCheckedChange = { estado.marcarCompletado(trabajo.id, it) }, enabled = !estado.soloLectura)
        }
        if (!estado.soloLectura) Row(Modifier.width(COL_ACCION), horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { estado.abrirEdicion(trabajo) }) {
                Icon(Icons.Default.Edit, contentDescription = T.EDITAR)
            }
            IconButton(onClick = { estado.pedirBaja(trabajo) }) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar trabajo", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (elegirFecha) {
        CalendarioDialog(inicial = trabajo.fecha, onElegida = { estado.cambiarFecha(trabajo.id, it) }, onCerrar = { elegirFecha = false })
    }
}

/**
 * RF-56 a RF-56d, RF-76: «Editar trabajo a realizar», solo con el texto (la fecha y «Completado» se cambian desde la fila).
 * Los avisos se ven también dentro del diálogo, que tapa la pantalla.
 */
@Composable
private fun DialogoEditarPlan(edicion: EdicionPlan, estado: EstadoPlan, avisos: AvisosBreves) {
    AlertDialog(
        onDismissRequest = estado::cancelarEdicion,
        title = { Text(T.EDITAR_TRABAJO_A_REALIZAR) },
        text = {
            Column {
                TextField(T.TRABAJO_A_REALIZAR, edicion.texto, estado::escribirEdicion, placeholder = T.AYUDA_TRABAJO_A_REALIZAR)
                AvisoBreveVista(avisos.actual)
            }
        },
        confirmButton = { TextButton(onClick = estado::guardarEdicion, enabled = !estado.guardandoEdicion) { Text(T.GUARDAR) } },
        dismissButton = { TextButton(onClick = estado::cancelarEdicion) { Text(T.CANCELAR) } },
    )
}
