package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewModelScope
import com.salud360.features.hc.SeccionContext
import kotlinx.coroutines.CoroutineScope

/**
 * Lo que una sección de odontología necesita de la pantalla que la muestra: el paciente, la consulta a la que se atribuye lo cargado
 * (vacía en la vista sin consulta), si es de solo lectura con la web (RF-50), dónde corre el autoguardado y cómo avisar a la cabecera
 * «Guardado» / «Error al guardar». Sale de una consulta ([rememberEntorno]) o de la vista de «Nueva consulta» ([entornoDeLaVista]).
 */
class EntornoDeSeccion(
    val pacienteId: String,
    val consultaId: String,
    val soloLectura: Boolean,
    val scope: CoroutineScope,
    val alGuardar: () -> Unit,
    val alFallar: () -> Unit,
)

/** El de una consulta: el autoguardado sigue en el `viewModelScope` de la consulta aunque se cierre la tarjeta. */
@Composable
internal fun rememberEntorno(ctx: SeccionContext): EntornoDeSeccion =
    remember(ctx) {
        EntornoDeSeccion(ctx.pacienteId, ctx.consultaId, ctx.soloLecturaDeLaWeb, ctx.vm.viewModelScope, ctx.vm::avisarGuardadoLocal, ctx.vm::avisarFalloLocal)
    }

/**
 * Spec 102 (RF-54): el de la vista sin consulta. No hay consulta (ni del dispositivo ni de la web), todo es de solo lectura y no hay
 * guardado que avisar.
 */
fun entornoDeLaVista(pacienteId: String, scope: CoroutineScope): EntornoDeSeccion =
    EntornoDeSeccion(pacienteId, consultaId = "", soloLectura = true, scope = scope, alGuardar = {}, alFallar = {})
