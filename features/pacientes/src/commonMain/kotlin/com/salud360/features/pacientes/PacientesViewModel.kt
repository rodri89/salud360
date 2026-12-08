package com.salud360.features.pacientes

import co.touchlab.kermit.Logger
import androidx.lifecycle.ViewModel
import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.data.repos.EleccionDeFicha
import com.salud360.core.data.repos.RegistrosDeLaFicha
import com.salud360.core.data.repos.UnificadorDePacientes
import com.salud360.core.data.repos.conservarDatosOcultos
import com.salud360.core.data.repos.consultasVisibles
import com.salud360.core.data.repos.datosPersonalesVisibles
import com.salud360.core.data.repos.motivosVisibles
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.repos.HcRepository
import com.salud360.core.data.repos.PacienteGuardado
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.data.repos.PacientesRepository
import com.salud360.core.data.repos.TurnosRepository
import com.salud360.core.data.repos.avisoDePacienteYaExistia
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.newId
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * Listado y búsqueda de pacientes. Si se indica `medicoId` se limita a su cartera (médico o
 * secretaria operando para un médico); si es null muestra todos (administrador).
 *
 * Si el médico es de turnosonlinebb: al abrir la pantalla se trae de una vez toda su cartera
 * (`pacientes/vinculados`) y se guarda vinculada localmente, así la lista aparece cargada sin
 * tener que escribir. La cartera son los pacientes asociados al médico (`medico_paciente`): los que
 * dio de alta o tienen turno con él. La búsqueda filtra solo dentro de esa cartera: no consulta la
 * web (un paciente ajeno entra a la lista dándolo de alta con su DNI o dándole un turno, no
 * buscándolo acá).
 *
 * La cartera de cada historia clínica la pide solo el médico mismo ([traerCarteras]): las APIs de HC se la niegan a
 * la secretaria y al administrador (`403 sin_permiso`), que verían ese motivo en cada lista de un médico.
 *
 * Spec 009 (RF-20, RF-21): al abrir, con cualquier rol, se unen los registros repetidos del dispositivo, y otra vez después
 * de traer turnos y las carteras (pueden haber llegado registros nuevos de la misma persona). La lista se observa de la
 * base, así que se muestra con lo que hay mientras tanto y se acomoda sola.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class PacientesListViewModel(
    private val pacientes: PacientesRepository,
    private val turnos: TurnosRepository,
    private val pacientesHc: PacientesHcRepository,
    private val unificador: UnificadorDePacientes,
    private val medicoId: Id?,
    private val traerCarteras: Boolean,
) : ViewModel() {
    val busqueda = MutableStateFlow("")
    private val remota = medicoId != null && turnos.esRemota(medicoId)
    private val _cargandoCartera = MutableStateFlow(false)
    val cargandoCartera: StateFlow<Boolean> = _cargandoCartera

    /** Por qué no llegó la cartera de una historia clínica: uno por HC que falló, nombrándola. Vacía si no hubo problema. */
    private val _motivos = MutableStateFlow<List<String>>(emptyList())
    val motivos: StateFlow<List<String>> = _motivos

    /**
     * Paginado: la lista observa solo los primeros `limite` pacientes (filtro resuelto en SQL) y el límite crece de a
     * [PAGINA] cuando la pantalla llega al final. Así una cartera de miles de pacientes no se mapea ni recompone entera.
     */
    private val limite = MutableStateFlow(PAGINA)
    private val filtro = busqueda.debounce(200).map { it.trim() }.distinctUntilChanged()

    val lista: StateFlow<List<Paciente>> = combine(filtro, limite) { q, lim -> q to lim }
        .flatMapLatest { (q, lim) -> pacientes.observarPagina(medicoId, q, lim) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Total que cumple el filtro (para el título y para saber si hay más páginas). */
    val total: StateFlow<Long> = filtro.flatMapLatest { q -> pacientes.observarTotal(medicoId, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val hayMas: StateFlow<Boolean> = combine(total, limite) { t, lim -> t > lim }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Pide la siguiente página (la llama la pantalla al acercarse al final de la lista). */
    fun cargarMas() { if (hayMas.value) limite.value += PAGINA }

    init {
        // Al cambiar la búsqueda se vuelve a la primera página.
        viewModelScope.launch { filtro.collect { limite.value = PAGINA } }
        viewModelScope.launch { unificar() }
        if (medicoId != null) {
            viewModelScope.launch {
                _cargandoCartera.value = true
                if (remota) runCatching { turnos.sincronizarPacientesVinculados(medicoId) }
                // Y la cartera de cada historia clínica. Para el médico que no atiende por agenda es
                // la única que tiene: en turnos no le dieron ningún turno, así que no hay pacientes
                // de dónde sacarlos, y la lista le quedaba vacía.
                //
                // Si falla se avisa. Una lista vacía y un error acá se ven igual —no hay pacientes—,
                // y el motivo real (el médico sin vincular, la historia clínica sin habilitar) queda
                // escondido en el log, donde no lo ve nadie. Un motivo por cada historia clínica que
                // no llegó; las demás se guardan igual.
                if (traerCarteras) _motivos.value = pacientesHc.sincronizarCarteras(medicoId).motivos.map { it.texto }
                _cargandoCartera.value = false
                unificar()
            }
        }
    }

    /** Una pasada del unificador (de a una: las demás esperan su turno). Si falla, la lista sigue como estaba. */
    private suspend fun unificar() {
        try {
            unificador.unificar()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Logger.withTag("PacientesListViewModel").w { "no se pudo unir pacientes repetidos: ${e.message}" }
        }
    }

    private companion object {
        const val PAGINA = 50L
    }
}

data class PacienteFormState(
    val paciente: Paciente,
    val errores: Map<String, String> = emptyMap(),
    val guardando: Boolean = false,
    val guardado: Boolean = false,
    /** Un paciente con ese DNI ya existe: se reutilizará su ficha. */
    val existente: Paciente? = null,
    /** La ficha se guardó en el dispositivo pero no se pudo actualizar turnosonlinebb (sin conexión, etc.). */
    val avisoRemoto: String? = null,
    /**
     * El DNI ya existía en el sistema: no se creó otro paciente, se lo asoció al médico y [paciente] es la ficha que
     * ya tenía el sistema (no la que se escribió). Null si fue un alta nueva o una edición.
     */
    val avisoExistente: String? = null,
)

/**
 * Alta / edición de la ficha del paciente (formulario compartido por médico y secretaria).
 *
 * Spec 009 (RF-26b): el formulario solo tiene los datos personales que el usuario puede ver con sus [historias] (las HC que
 * ve, `historiasClinicasVisibles`); al guardar, lo que no se mostró se toma de la ficha guardada, así nunca se pisa con vacíos.
 */
class PacienteFormViewModel(
    private val pacientes: PacientesRepository,
    private val turnos: TurnosRepository,
    private val pacienteId: Id?,
    private val vincularA: Id?,
    private val historias: List<String> = emptyList(),
) : ViewModel() {
    private val _state = MutableStateFlow(PacienteFormState(Paciente(newId(), "", "", "")))
    val state: StateFlow<PacienteFormState> = _state.asStateFlowCompat()

    /** El DNI ya estaba en el dispositivo y falta que turnos asocie al médico (el `POST` de alta lo hace). */
    private var asociarEnTurnos = false

    init {
        if (pacienteId != null) viewModelScope.launch {
            pacientes.porId(pacienteId)?.let { p -> _state.value = _state.value.copy(paciente = visible(p)) }
        }
    }

    private fun visible(p: Paciente): Paciente = datosPersonalesVisibles(p, historias)

    fun actualizar(transform: (Paciente) -> Paciente) {
        _state.value = _state.value.copy(paciente = transform(_state.value.paciente), guardado = false)
    }

    fun verificarDni() {
        val dni = _state.value.paciente.dni.trim()
        if (dni.isEmpty()) return
        viewModelScope.launch {
            val e = pacientes.porDni(dni)
            _state.value = _state.value.copy(existente = e?.takeIf { it.id != _state.value.paciente.id })
        }
    }

    fun usarExistente() {
        val e = _state.value.existente ?: return
        _state.value = _state.value.copy(paciente = visible(e), existente = null)
    }

    fun guardar(onOk: (Paciente) -> Unit) {
        val p = _state.value.paciente
        val errores = buildMap {
            if (p.nombre.isBlank()) put("nombre", "Requerido")
            if (p.apellido.isBlank()) put("apellido", "Requerido")
            if (p.dni.isBlank()) put("dni", "Requerido")
            else if (p.dni.any { !it.isDigit() }) put("dni", "Solo números")
        }
        if (errores.isNotEmpty()) { _state.value = _state.value.copy(errores = errores); return }
        _state.value = _state.value.copy(guardando = true, errores = emptyMap(), avisoRemoto = null, avisoExistente = null)
        viewModelScope.launch {
            // Lo que el formulario no mostró (RF-26b) sale de la ficha guardada recién leída, no de la que se abrió: si
            // mientras tanto llegó un dato de otra HC, tampoco se pisa.
            val completo = conservarDatosOcultos(p, original = pacientes.porId(p.id) ?: p, habilitadas = historias)
            // Primero el dispositivo, que no depende de la red; después turnosonlinebb.
            val guardado = pacientes.guardar(completo, vincularA)
            // Un id distinto es que el DNI ya estaba en el dispositivo con otra ficha: se la asoció sin pisarla.
            val duplicadoLocal = guardado.id != p.id
            // Si turnos no llegó a asociarlo, el reintento tiene que volver a ser un alta (un PUT no asocia).
            if (duplicadoLocal) asociarEnTurnos = true
            val remoto = guardarEnTurnosOnline(guardado.id, esAlta = asociarEnTurnos)
            if (remoto.aviso == null) asociarEnTurnos = false
            val ficha = visible(remoto.guardado?.paciente ?: guardado)
            val yaExistia = duplicadoLocal || remoto.guardado?.yaExistia == true
            _state.value = _state.value.copy(
                paciente = ficha, guardando = false, guardado = true, avisoRemoto = remoto.aviso,
                avisoExistente = if (yaExistia) avisoDePacienteYaExistia() else null,
            )
            // Si ya existía no se navega solo: el aviso tiene que leerse, y la pantalla ofrece «Ver ficha».
            if (!yaExistia) onOk(ficha)
        }
    }

    /** Lo que pasó al mandar la ficha a turnosonlinebb: lo que devolvió (null si no correspondía o falló) y el aviso si falló. */
    private class ResultadoRemoto(val guardado: PacienteGuardado? = null, val aviso: String? = null)

    /**
     * Manda la ficha a turnosonlinebb cuando el médico es de la web (la da de alta si todavía no existe allá; si el DNI
     * ya existía allá, la ficha local se reemplaza por la de turnos y no quedan dos). Sin esto lo editado se pierde en
     * cuanto la web vuelve a informar al paciente. Si no se pudo, el resultado trae el aviso a mostrar.
     */
    private suspend fun guardarEnTurnosOnline(pacienteId: Id, esAlta: Boolean): ResultadoRemoto {
        val medicoId = vincularA ?: return ResultadoRemoto()
        if (!turnos.esRemota(medicoId)) return ResultadoRemoto()
        return try {
            ResultadoRemoto(guardado = turnos.guardarPacienteRemoto(medicoId, pacienteId, consultorioId = null, esAlta = esAlta))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            ResultadoRemoto(aviso = "Se guardó en este dispositivo, pero no se pudo actualizar turnosonlinebb: ${e.message ?: "sin conexión"}. Volvé a guardar para reintentar.")
        }
    }
}

/**
 * Ficha del paciente con su actividad: consultas por especialidad y turnos.
 *
 * Spec 009 (RF-25 a RF-28, RF-26b): solo se ve lo de las HC de [historias]: consultas, motivos y los datos personales propios
 * de una HC (padre, madre y hermanos, de pediatría). Lo demás no se borra: no se muestra.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PacienteDetalleViewModel(
    pacientes: PacientesRepository,
    private val hc: HcRepository,
    turnos: TurnosRepository,
    private val pacienteId: Id,
    private val medicoId: Id,
    /** Las HC que el médico ve en esta ficha (código y nombre, de `historiasClinicasVisibles`): solo esas se leen. */
    private val historias: List<Pair<String, String>> = emptyList(),
    /** Spec 009 (RF-16, RF-18): con fichas gemelas, de qué registro se muestra cada HC; sin él, todo del paciente como antes. */
    private val eleccion: EleccionDeFicha? = null,
) : ViewModel() {
    private val habilitadas = historias.map { it.first }
    val paciente: StateFlow<Paciente?> = pacientes.observar(pacienteId).map { p -> p?.let { datosPersonalesVisibles(it, habilitadas) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** El paciente y sus satélites, y la ficha que se ve de cada HC: la elegida por este médico o ninguna hasta elegir (RF-16). */
    private val registros = eleccion?.observarParaLaFicha(pacienteId, habilitadas, medicoId) ?: flowOf(RegistrosDeLaFicha(listOf(pacienteId), emptyMap()))

    val consultas: StateFlow<List<Consulta>> = registros.flatMapLatest { r ->
        combine(r.registros.map { hc.observarConsultasTodas(it) }) { listas -> listas.toList().flatten() }
            .map { consultasVisibles(it, habilitadas, r.registroPorHc) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val turnos: StateFlow<List<Turno>> = turnos.observarTurnosDePaciente(pacienteId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _motivos = MutableStateFlow<List<String>>(emptyList())

    /** Por qué no se pudo traer cada HC que falló (nombrándola), para que la lista vacía no se lea como «sin consultas». */
    val motivos: StateFlow<List<String>> = _motivos

    private val _leyendo = MutableStateFlow(false)

    /** La lectura de las HC al abrir la ficha está en curso. */
    val leyendo: StateFlow<Boolean> = _leyendo

    init {
        // Las historias clínicas con sistema propio se traen acá y no recién al entrar en cada una: el médico abre la ficha
        // para ver qué pasó con el paciente. La lista se observa de la base, así que aparecen solas. Solo las HC que el médico
        // ve y en paralelo (antes, todas una detrás de otra y los errores se perdían: causa probable de que la primera vez
        // no aparecieran las consultas previas); cada error queda en [motivos].
        if (medicoId.isNotBlank() && historias.isNotEmpty()) {
            _leyendo.value = true
            viewModelScope.launch {
                try {
                    // Con fichas gemelas cada HC se lee del registro dueño de la ficha que se ve; la que falta elegir, de ninguno.
                    val porHc = eleccion?.paraLaFicha(pacienteId, habilitadas, medicoId)?.registroPorHc.orEmpty()
                    val lecturas = historias
                        .groupBy { (codigo, _) -> if (normalizarCodigoHc(codigo) in porHc) porHc[normalizarCodigoHc(codigo)] else pacienteId }
                        .mapNotNull { (registro, suyas) -> registro?.let { r -> async { hc.traerConsultasDeLaFicha(r, medicoId, suyas) } } }
                        .awaitAll().flatten()
                    _motivos.value = motivosVisibles(lecturas, habilitadas)
                } finally {
                    _leyendo.value = false
                }
            }
        }
    }
}

private fun <T> MutableStateFlow<T>.asStateFlowCompat(): StateFlow<T> = this
