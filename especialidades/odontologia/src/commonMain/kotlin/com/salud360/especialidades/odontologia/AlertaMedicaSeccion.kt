package com.salud360.especialidades.odontologia

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.SiNoField
import com.salud360.core.ui.components.TextAreaField
import com.salud360.features.hc.SeccionContext
import org.koin.compose.koinInject

/**
 * «Alerta Médica» (spec 101, RF-10 a RF-14). Tarjeta propia que siempre empieza cerrada (RF-5) y no mira `ctx.soloLectura`: lo
 * de odontología es del paciente y se edita desde cualquier consulta (RF-6b, DW-6). Con «SI», ícono rojo junto al título (visible
 * con la tarjeta cerrada) y la descripción; con «NO», se ocultan sin borrar el texto. Se autoguarda (RF-8) en el `viewModelScope`
 * de la consulta, así el guardado sigue aunque se cierre la tarjeta. La alerta solo se ve acá (RF-14).
 */
@Composable
fun AlertaMedicaSeccion(s: SeccionDef, ctx: SeccionContext) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId) {
        EstadoAlerta(
            scope = ctx.vm.viewModelScope,
            ahora = ::ahoraMillis,
            guardar = { repo.guardarAlerta(ctx.pacienteId, ctx.consultaId, it) },
            leer = { repo.alerta(ctx.pacienteId) },
            alGuardar = ctx.vm::avisarGuardadoLocal,
            alFallar = ctx.vm::avisarFalloLocal,
            avisos = avisos,
        )
    }
    // Al abrir la sección: el ícono del título se ve aunque la tarjeta esté cerrada.
    LaunchedEffect(estado) { estado.recargar() }

    Column {
        SectionCard(
            s.titulo,
            initiallyExpanded = false,
            trailing = if (estado.conAlerta) {
                { Icon(Icons.Default.Warning, contentDescription = "Alerta médica activa", tint = MaterialTheme.colorScheme.error) }
            } else {
                null
            },
        ) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar() }
            SiNoField(T.ALERTA, estado.alerta.alerta, estado::elegir)
            if (estado.conAlerta) {
                TextAreaField(T.DESCRIPCION_ALERTA, estado.alerta.descripcion, estado::escribirDescripcion, placeholder = T.AYUDA_DESCRIPCION_ALERTA)
            }
        }
        AvisoBreveVista(avisos.actual)
    }
}
