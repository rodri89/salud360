package com.salud360.features.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.AppConfig
import com.salud360.core.data.repos.AuthRepository
import com.salud360.core.data.repos.RecordarIngreso
import com.salud360.core.data.repos.ResultadoLogin
import com.salud360.core.data.sync.SyncEngine
import com.salud360.core.model.auth.Credenciales
import com.salud360.core.model.auth.Sesion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    /** "Recordar este mail": el mail se guarda en el dispositivo y se completa solo la próxima vez. */
    val recordarEmail: Boolean = false,
    /** "Recordar contraseña": se guarda cifrada tras un ingreso con conexión que sale bien (`RecordarIngreso`). */
    val recordarPassword: Boolean = false,
    /** En la web la casilla de la contraseña avisa que no se use en computadoras compartidas. */
    val avisoComputadoraCompartida: Boolean = false,
    val cargando: Boolean = false,
    val error: String? = null,
    val avisoOffline: Boolean = false,
    val licenciaVencida: Boolean = false,
    /** URL del servidor de Salud 360 al que se conecta la app (se muestra para diagnosticar). */
    val servidor: String = "",
)

class LoginViewModel(
    private val auth: AuthRepository,
    private val sync: SyncEngine,
    private val config: AppConfig,
    private val recordar: RecordarIngreso,
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState(
        avisoComputadoraCompartida = esNavegador,
        // En dev se muestra contra qué MAMP se está probando; en release solo el nombre del entorno.
        servidor = if (config.esDev) "dev · ${config.turnosUrl}" else "release",
    ))
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    // Spec 008 (RF-22): si la sesión se cerró por la licencia (también al restaurar o con la app abierta), el ingreso lo dice.
    init {
        viewModelScope.launch { auth.cerradaPorLicencia.collect { v -> if (v) _state.update { it.copy(licenciaVencida = true) } } }
        // Cada vez que no hay sesión (al abrir, al vencer al cambiar el día, al salir a mano) el ingreso muestra lo recordado: el
        // ViewModel puede sobrevivir a la sesión y si no quedaría la contraseña que se escribió la vez anterior.
        viewModelScope.launch {
            auth.sesion.collect { s ->
                if (s != null) return@collect
                val r = recordar.cargar()
                _state.update {
                    it.copy(email = r.email, password = r.password, recordarEmail = r.marcas.email, recordarPassword = r.marcas.password)
                }
            }
        }
    }

    private fun marcas(s: LoginUiState = _state.value) = RecordarIngreso.Marcas(email = s.recordarEmail, password = s.recordarPassword)

    // Al tocar los campos se limpia el aviso anterior: si no, el cartel de licencia queda al probar con otro usuario.
    fun onEmail(v: String) { auth.olvidarAvisoDeLicencia(); _state.update { it.copy(email = v, error = null, licenciaVencida = false) } }
    fun onPassword(v: String) { auth.olvidarAvisoDeLicencia(); _state.update { it.copy(password = v, error = null, licenciaVencida = false) } }

    /** Al destildar se olvida enseguida (y la contraseña también); al tildar se guarda recién cuando el ingreso sale bien. */
    fun onRecordarEmail(v: Boolean) {
        viewModelScope.launch { aplicar(recordar.marcarEmail(v, marcas())) }
    }

    /** Tildarla tilda también el mail; destildarla la borra enseguida. */
    fun onRecordarPassword(v: Boolean) {
        viewModelScope.launch { aplicar(recordar.marcarPassword(v, marcas())) }
    }

    private fun aplicar(m: RecordarIngreso.Marcas) = _state.update { it.copy(recordarEmail = m.email, recordarPassword = m.password) }

    fun login(onOk: (Sesion) -> Unit) {
        val s = _state.value
        if (s.email.isBlank() || s.password.isBlank()) {
            _state.update { it.copy(error = "Ingresá tu mail y contraseña") }
            return
        }
        _state.update { it.copy(cargando = true, error = null, licenciaVencida = false) }
        viewModelScope.launch {
            val r = auth.login(Credenciales(s.email, s.password))
            // Mail y contraseña recordados: se guardan con un ingreso que sale bien; si turnos rechaza la recordada, se borra.
            val vaciarPassword = recordar.despuesDelIngreso(s.email, s.password, marcas(s), r)
            when (r) {
                is ResultadoLogin.Ok -> {
                    _state.update { it.copy(cargando = false, avisoOffline = r.offline) }
                    if (!r.offline) launch { sync.sincronizar(); auth.refrescarPerfil() }
                    onOk(r.sesion)
                }
                is ResultadoLogin.LicenciaVencida -> _state.update { it.copy(cargando = false, licenciaVencida = true) }
                // Se muestra el motivo que da turnosonlinebb: no siempre es la contraseña (por ejemplo, un usuario
                // sin permiso para usar Salud 360 daba el mismo aviso y no había forma de saberlo desde la pantalla).
                is ResultadoLogin.CredencialesInvalidas -> _state.update {
                    it.copy(
                        cargando = false, error = r.mensaje.ifBlank { "Mail o contraseña incorrectos" },
                        password = if (vaciarPassword) "" else it.password,
                    )
                }
                ResultadoLogin.SinConexionYSinSesionPrevia -> _state.update {
                    // Sin señal solo se entra con la sesión del día; la de otro día ya venció.
                    it.copy(cargando = false, error = "Necesitás conexión para volver a ingresar.")
                }
                is ResultadoLogin.Error -> _state.update { it.copy(cargando = false, error = r.mensaje) }
            }
        }
    }
}
