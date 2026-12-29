package com.salud360.especialidades.odontologia

import com.salud360.core.data.repos.resultadoDeOdontologia
import com.salud360.core.data.repos.ResultadoDeGuardar
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.data.odontologia.queHaceNuevaConsulta
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.QueHaceNuevaConsulta
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.salud360.core.data.odontologia.AccionDeEnvio
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.accionesDeEnvio
import com.salud360.core.data.odontologia.clavesDeLaAccion
import com.salud360.core.data.odontologia.estadoVisible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoDeEscrituraHc
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.estadoDeEscrituraHc
import com.salud360.core.data.odontologia.textoDelEstado
import com.salud360.core.data.repos.HcBackends
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.sync.OdontologiaEnvio
import com.salud360.core.model.hc.Consulta
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.features.hc.EscrituraDeLaHc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.odontologia.EnvioQueNoSeVe
import com.salud360.core.data.repos.HcRepository
import com.salud360.core.data.repos.hoy
import org.koin.compose.koinInject

// La escritura de odontología en la pantalla (spec 104): qué secciones escriben, la cola del paciente y el estado de cada dato.

/**
 * Spec 104: la escritura de odontología para `features/hc` (la cabecera de la consulta y «Nueva consulta»). Sin backend (sin URL de
 * odontología) no escribe nada: la 101 como siempre.
 */
class EscrituraDeLaHcOdontologia(
    private val backend: OdontologiaBackend?,
    private val cola: ColaOdontologia,
    private val repo: OdontologiaRepository,
    private val envio: OdontologiaEnvio,
    private val pacientes: PacientesHcRepository,
    /** Spec 107 (RF-22): las consultas del paciente, para describir el alta de una consulta en la lista del contador. */
    private val hc: HcRepository? = null,
) : EscrituraDeLaHc {
    private val acciones = AccionesDeEnvioOdontologia(envio, backend)
    override fun observar(pacienteId: String): Flow<EstadoDeEscrituraHc> {
        val b = backend ?: return flowOf(EstadoDeEscrituraHc())
        return combine(b.seccionesQueEscriben, cola.observar(pacienteId)) { secciones, envios -> estadoDeEscrituraHc(secciones, envios) }
    }

    /**
     * Spec 104 (RF-70 a RF-74): con el vínculo del paciente decide si crea la consulta, la ficha y la consulta (sin pedir
     * confirmación) o nada (la vista de la 102, con el aviso del vínculo arriba).
     */
    override suspend fun nuevaConsulta(pacienteId: String, medicoId: String): Consulta? {
        val escribeAlguna = !backend?.seccionesQueEscriben?.value.isNullOrEmpty()
        val vinculo = if (escribeAlguna) pacientes.vinculoPorDni(pacienteId, OdontologiaRepository.ESPECIALIDAD) else VinculoPorDni.Vinculado(0)
        return when (queHaceNuevaConsulta(vinculo, escribeAlguna)) {
            QueHaceNuevaConsulta.CONSULTA -> repo.nuevaConsulta(pacienteId, medicoId, hoy())
            QueHaceNuevaConsulta.FICHA_Y_CONSULTA -> repo.nuevaConsulta(pacienteId, medicoId, hoy(), crearFicha = true)
            QueHaceNuevaConsulta.VISTA -> null
        }
    }

    override fun alAbrir(pacienteId: String) {
        if (backend != null) envio.alAbrirLaHc(pacienteId)
    }

    /** El botón «Guardar» de la consulta: manda ya la cola del paciente (también lo que esperaba un permiso) y dice cómo quedó. */
    override suspend fun enviarYa(pacienteId: String): ResultadoDeGuardar {
        if (backend == null) return ResultadoDeGuardar.GUARDADO
        envio.enviar(pacienteId, conPermisos = true)
        return resultadoDeOdontologia(cola.envios(pacienteId))
    }

    /**
     * Spec 107 (RF-21, RF-22, RF-33): los rechazados o en conflicto de secciones que no se ven, con el dato de cada uno buscado en lo
     * que muestran las secciones del dispositivo. Sin backend, ninguno (la cabecera ni muestra el contador).
     */
    override fun observarEnviosQueNoSeVen(pacienteId: String, resuelta: DefinicionResuelta?, ocultas: Set<String>): Flow<List<EnvioQueNoSeVe>> {
        if (backend == null || resuelta == null || !resuelta.porPerfil) return flowOf(emptyList())
        val filas = combine(
            repo.observarPlan(pacienteId),
            repo.observarTrabajosRealizados(pacienteId),
            repo.observarRadiografias(pacienteId),
            hc?.observarConsultas(pacienteId, OdontologiaRepository.ESPECIALIDAD) ?: flowOf(emptyList()),
            repo.observarOrtodoncia(pacienteId),
        ) { plan, trabajos, radiografias, consultas, ortodoncia ->
            FilasDelPaciente(plan, trabajos, radiografias, consultas, ortodoncia.cuotas)
        }
        return combine(cola.observar(pacienteId), filas) { envios, f -> enviosQueNoSeVenDelPaciente(envios, resuelta, ocultas, f) }
            .distinctUntilChanged()
    }

    /** Spec 107 (RF-21, RF-23): cada acción va al dato con `clavesDeLaAccion`, como desde su fila; «Ver lo de la web» no muestra nada. */
    @Composable
    override fun ListaDelContador(pacienteId: String, medicoId: String, lista: List<EnvioQueNoSeVe>, alCerrar: () -> Unit) {
        ListaDelContadorOdontologia(lista, hacer = { item, accion ->
            acciones.hacer(accion, pacienteId, medicoId, item.datoId, cola.envios(pacienteId))
        }, alCerrar = alCerrar)
    }
}

/** Las secciones que escriben ahora (la app y la web); sin backend de odontología, ninguna. */
@Composable
internal fun rememberSeccionesQueEscriben(): List<String> {
    val backends = koinInject<HcBackends>()
    val backend = remember(backends) { backends.porEspecialidad[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend }
    return backend?.seccionesQueEscriben?.collectAsState()?.value.orEmpty()
}

/** Los envíos del paciente en la cola del dispositivo (RF-30). */
@Composable
internal fun rememberEnvios(pacienteId: String): List<EnvioOdontologia> {
    val cola = koinInject<ColaOdontologia>()
    val envios by remember(pacienteId) { cola.observar(pacienteId) }.collectAsState(emptyList())
    return envios
}

/**
 * El envío de un dato en pantalla: su estado (RF-30) y las acciones de un rechazo o un conflicto (RF-34, RF-40). [datoId] null:
 * el dato no tiene envíos (la alerta o el odontograma sin cambios). [alTerminar] vuelve a leer la sección.
 */
internal class EnvioDeDato(
    val entorno: EntornoDeSeccion,
    val datoId: String?,
    val envios: List<EnvioOdontologia>,
    val alTerminar: () -> Unit,
) {
    val estado: EstadoEnvioOdontologia? get() = datoId?.let { estadoVisible(it, envios) }
}

/** El dato de la alerta o el odontograma (uno por paciente) en la cola; null si no tiene envíos vigentes. */
internal fun datoDeLaAccion(envios: List<EnvioOdontologia>, accion: AccionOdontologia): String? =
    envios.firstOrNull { it.accion == accion && it.estado != EstadoEnvioOdontologia.Descartado }?.datoId

/**
 * Spec 104: lo que hace cada acción con el motor de envío. «Descartar» y «Ver lo de la web» descartan y vuelven a leer la web
 * (RF-34, RF-40: se ve lo de la web); «Reintentar» y «Enviar igual» vuelven a mandar con la misma clave.
 */
internal class AccionesDeEnvioOdontologia(private val envio: OdontologiaEnvio, private val backend: OdontologiaBackend?) {
    suspend fun hacer(accion: AccionDeEnvio, d: EnvioDeDato) {
        hacer(accion, d.entorno.pacienteId, d.entorno.medicoId, d.datoId, d.envios)
        d.alTerminar()
    }

    /** Spec 107 (RF-21, RF-23): lo mismo para un dato sin sección a la vista (la lista del contador), con [medicoId] de la consulta. */
    suspend fun hacer(accion: AccionDeEnvio, pacienteId: String, medicoId: String?, datoId: String?, envios: List<EnvioOdontologia>) {
        val claves = datoId?.let { clavesDeLaAccion(it, envios, accion) }.orEmpty()
        when (accion) {
            AccionDeEnvio.REINTENTAR -> claves.forEach { envio.reintentar(pacienteId, it) }
            AccionDeEnvio.ENVIAR_IGUAL -> claves.forEach { envio.enviarIgual(pacienteId, it) }
            AccionDeEnvio.DESCARTAR, AccionDeEnvio.VER_LO_DE_LA_WEB -> {
                claves.forEach { envio.descartar(pacienteId, it) }
                if (backend != null && medicoId != null) {
                    try {
                        backend.traerConsultas(pacienteId, medicoId, forzar = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Sin señal: lo de la web se ve con la próxima lectura; lo descartado ya no tapa nada (RF-38).
                    }
                }
            }
        }
    }
}

/** El estado del envío del dato y, si fue rechazado o está en conflicto, sus botones (un toque a la vez). */
@Composable
internal fun EnvioDelDato(d: EnvioDeDato) {
    val estado = d.estado
    EstadoDeEnvioVista(estado)
    val acciones = accionesDeEnvio(estado)
    if (acciones.isEmpty() || d.entorno.soloLectura) return
    val envio = koinInject<OdontologiaEnvio>()
    val backends = koinInject<HcBackends>()
    val hacer = remember(envio, backends) {
        AccionesDeEnvioOdontologia(envio, backends.porEspecialidad[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend)
    }
    val ambito = rememberCoroutineScope()
    var ocupado by remember(d.datoId) { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        acciones.forEach { a ->
            TextButton(
                enabled = !ocupado,
                onClick = {
                    ocupado = true
                    ambito.launch { try { hacer.hacer(a, d) } finally { ocupado = false } }
                },
            ) { Text(a.texto) }
        }
    }
}

/**
 * Spec 104 (RF-75b): el completado de la ficha del paciente no es de ninguna sección; solo se muestra si la web lo rechazó, con
 * «Reintentar» y «Descartar» (no frena lo demás). Va con la alerta, la primera tarjeta.
 */
@Composable
internal fun CompletadoDeLaFicha(ctx: EntornoDeSeccion, envios: List<EnvioOdontologia>) {
    val completado = envios.firstOrNull { it.accion == AccionOdontologia.COMPLETAR_FICHA && it.estado is EstadoEnvioOdontologia.Rechazado } ?: return
    val entorno = EntornoDeSeccion(ctx.pacienteId, ctx.consultaId, soloLectura = false, ctx.scope, ctx.alGuardar, ctx.alFallar, medicoId = ctx.medicoId)
    Text("Ficha del paciente en la web", style = MaterialTheme.typography.labelMedium)
    EnvioDelDato(EnvioDeDato(entorno, completado.datoId, envios) {})
}

/** RF-30: «Falta enviar», «Enviando», «En espera: …», «No se pudo enviar: …» o «La web tiene cambios más nuevos»; nada si ya está en la web. */
@Composable
internal fun EstadoDeEnvioVista(estado: EstadoEnvioOdontologia?) {
    if (estado == null || estado == EstadoEnvioOdontologia.Descartado) return
    val color = when (estado) {
        is EstadoEnvioOdontologia.Rechazado, is EstadoEnvioOdontologia.Conflicto -> Salud360Colors.Danger
        is EstadoEnvioOdontologia.EnEspera -> Salud360Colors.Warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        textoDelEstado(estado), color = color, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
