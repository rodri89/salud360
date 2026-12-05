package com.salud360.especialidades.odontologia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.TextosDeudores
import com.salud360.core.data.repos.DestinoDeudor
import com.salud360.core.data.repos.DeudoresRepository
import com.salud360.core.ui.components.EmptyState
import com.salud360.core.ui.components.LoadingIndicator
import com.salud360.core.ui.components.ScreenTitle
import com.salud360.core.ui.components.SearchBar
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.theme.Salud360Colors
import org.koin.compose.koinInject

/**
 * «Deudores» de odontología (spec 103, RF-11b a RF-21, RF-40, RF-41): total y cantidad, rótulo «De tus trabajos realizados»,
 * buscador con «N de M», filas, «Actualizar», el motivo y la fecha de lo guardado. Tocar un deudor lleva a [alAbrir] (su última
 * consulta o su HC, T12); al volver, la pantalla se compone de nuevo y pide según RF-33.
 */
@Composable
fun DeudoresScreen(medicoId: String, alAbrir: (DestinoDeudor) -> Unit) {
    val repo = koinInject<DeudoresRepository>()
    val ambito = rememberCoroutineScope()
    val pantalla = remember(medicoId) { PantallaDeudores(ambito, DatosDeudoresDelRepositorio(repo, medicoId)) }
    LaunchedEffect(pantalla) { pantalla.iniciar() }
    val v = pantalla.vista

    Column(Modifier.padding(16.dp).fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { ScreenTitle(TextosDeudores.TITULO, v.rotulo) }
            TextButton(onClick = pantalla::actualizar, enabled = !v.cargando) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text("Actualizar")
            }
        }
        if (v.total != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(v.total, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                v.cantidad?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        if (v.tope) Text(TextosDeudores.TOPE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        v.motivo?.let { motivo ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                Icon(Icons.Default.CloudOff, contentDescription = null, tint = Salud360Colors.Warning)
                Column {
                    Text(motivo, style = MaterialTheme.typography.bodyMedium)
                    v.actualizado?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        pantalla.aviso?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 4.dp)) }
        Spacer(Modifier.height(8.dp))
        SearchBar(value = pantalla.buscado, onValueChange = pantalla::buscar)
        v.nDeM?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(12.dp))
        when {
            pantalla.abriendo -> LoadingIndicator(text = "Abriendo paciente...")
            v.total == null && v.cargando -> LoadingIndicator(text = "Cargando deudores...")
            v.vacio != null -> EmptyState(v.vacio, icon = Icons.Default.Payments)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(v.filas, key = { it.deudor.fichaId }) { f -> FilaDeudor(f) { pantalla.abrir(f.deudor, alAbrir) } }
            }
        }
    }
}

@Composable
private fun FilaDeudor(f: FilaDeudorVista, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(f.nombre, fontWeight = FontWeight.SemiBold)
                Text(listOf("DNI ${f.dni}".takeIf { f.dni.isNotBlank() }, "Tel. ${f.telefono}".takeIf { f.telefono.isNotBlank() }).filterNotNull().joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                if (f.fecha.isNotEmpty()) Text("Último trabajo: ${f.fecha}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (f.conCambiosSinEnviar) StatusChip(TextosDeudores.CAMBIOS_SIN_ENVIAR, Salud360Colors.Warning, pequeno = true)
            }
            Text(f.saldo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
