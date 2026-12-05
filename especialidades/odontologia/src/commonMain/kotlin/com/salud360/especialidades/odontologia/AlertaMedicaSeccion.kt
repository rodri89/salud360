package com.salud360.especialidades.odontologia

import com.salud360.features.hc.secciones.LocalGuardandoConsulta
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.AccionOdontologia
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
import com.salud360.core.ui.components.StatusChip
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
fun AlertaMedicaSeccion(s: SeccionDef, ctx: SeccionContext) = AlertaMedicaSeccion(s, rememberEntorno(ctx, "alerta"))

/** La sección con su [EntornoDeSeccion]: el de una consulta o el de la vista sin consulta (spec 102, RF-54). */
@Composable
internal fun AlertaMedicaSeccion(s: SeccionDef, ctx: EntornoDeSeccion) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoAlerta(
            scope = ctx.scope,
            ahora = ::ahoraMillis,
            guardar = { repo.guardarAlerta(ctx.pacienteId, ctx.consultaId, it) },
            leer = { repo.alerta(ctx.pacienteId) },
            alGuardar = ctx.alGuardar,
            alFallar = ctx.alFallar,
            avisos = avisos,
            soloLectura = ctx.soloLectura,
        )
    }
    // El botón «Guardar» de la consulta: lo que el autoguardado tenía pendiente se guarda ya.
    val guardando = LocalGuardandoConsulta.current
    LaunchedEffect(estado, guardando) { if (guardando) estado.volcarYa() }
    val ausencias = rememberAusencias(ctx, repo)
    // Al abrir la sección: el ícono del título se ve aunque la tarjeta esté cerrada.
    LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }

    Column {
        SectionCard(
            s.titulo,
            initiallyExpanded = false,
            trailing = if (estado.conAlerta || ctx.etiqueta != null) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ctx.etiqueta?.let { StatusChip(it, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) }
                        if (estado.conAlerta) Icon(Icons.Default.Warning, contentDescription = "Alerta médica activa", tint = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                null
            },
        ) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }
            MarcaDeLaWeb(ausencias.marcaDeAlerta)
            // Spec 104 (RF-30): el estado del envío de la alerta.
            val envios = rememberEnvios(ctx.pacienteId)
            EnvioDelDato(EnvioDeDato(ctx, datoDeLaAccion(envios, AccionOdontologia.ALERTA), envios) { estado.recargar(); ausencias.recargar() })
            // Spec 104 (RF-75b): si la web rechazó completar la ficha del paciente, acá con «Reintentar» y «Descartar».
            CompletadoDeLaFicha(ctx, envios)
            // Spec 102 (RF-50): con la lectura de la web, se ve pero no se elige ni se escribe.
            SiNoField(T.ALERTA, estado.alerta.alerta, estado::elegir, enabled = !estado.soloLectura)
            if (estado.conAlerta) {
                TextAreaField(
                    T.DESCRIPCION_ALERTA, estado.alerta.descripcion, estado::escribirDescripcion,
                    placeholder = T.AYUDA_DESCRIPCION_ALERTA.takeIf { !estado.soloLectura }, readOnly = estado.soloLectura,
                )
            }
        }
        AvisoBreveVista(avisos.actual)
    }
}
