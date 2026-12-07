package com.salud360.especialidades.odontologia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewModelScope
import com.salud360.features.hc.SeccionContext
import kotlinx.coroutines.CoroutineScope
import com.salud360.core.data.odontologia.etiquetaDeSeccion
import com.salud360.core.data.odontologia.seccionEnSoloLectura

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
    /** Spec 104: «Solo lectura» en la tarjeta de una sección que no escribe mientras otra sí (la cabecera ya no lo dice). */
    val etiqueta: String? = null,
    /** Spec 104 (RF-52): la HC se lee de la web: lo que se ve es de la web o creado para ella (montos con dos decimales). */
    val conLaWeb: Boolean = false,
    /** Spec 104 (RF-40): el médico de la consulta, para volver a leer la web con «Ver lo de la web»; null en la vista sin consulta. */
    val medicoId: String? = null,
)

/**
 * El de una consulta: el autoguardado sigue en el `viewModelScope` de la consulta aunque se cierre la tarjeta. Spec 104 (RF-3):
 * con la lectura de la web, la sección [seccion] (código del servidor) se edita solo si escribe; sin ninguna que escriba, la 102.
 */
@Composable
internal fun rememberEntorno(ctx: SeccionContext, seccion: String): EntornoDeSeccion {
    val secciones = rememberSeccionesQueEscriben()
    return remember(ctx, secciones) {
        EntornoDeSeccion(
            ctx.pacienteId, ctx.consultaId, seccionEnSoloLectura(seccion, ctx.soloLecturaDeLaWeb, secciones), ctx.vm.viewModelScope,
            ctx.vm::avisarGuardadoLocal, ctx.vm::avisarFalloLocal, etiquetaDeSeccion(seccion, ctx.soloLecturaDeLaWeb, secciones),
            conLaWeb = ctx.soloLecturaDeLaWeb, medicoId = ctx.vm.ui.value.consulta?.medicoId,
        )
    }
}

/**
 * Spec 102 (RF-54): el de la vista sin consulta. No hay consulta (ni del dispositivo ni de la web), todo es de solo lectura y no hay
 * guardado que avisar.
 */
fun entornoDeLaVista(pacienteId: String, scope: CoroutineScope): EntornoDeSeccion =
    EntornoDeSeccion(pacienteId, consultaId = "", soloLectura = true, scope = scope, alGuardar = {}, alFallar = {}, conLaWeb = true)
