package com.salud360.app

import com.salud360.core.data.sync.RevisionDeLicencia
import com.salud360.core.data.hcgeneral.medicoParaEnfermedades
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.salud360.core.data.admin.LimpiezaCatalogo007
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavHostController
import com.salud360.core.data.repos.AuthRepository
import com.salud360.core.data.sync.HcClinicaEnvio
import com.salud360.core.data.sync.OdontologiaEnvio
import com.salud360.core.data.sync.ObservadorDeConexion
import com.salud360.core.data.sync.SyncEngine
import com.salud360.core.ui.components.LoadingIndicator
import com.salud360.core.ui.theme.Salud360Theme
import com.salud360.features.auth.LoginScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Raíz de la aplicación: restaura la sesión guardada, muestra el login o el shell principal
 * según el rol, y mantiene la sincronización periódica mientras la app está abierta.
 */
@Composable
/**
 * `anchoMaximoContenido`: si se pasa (web), el contenido del shell se acota a ese ancho y se centra.
 * `alIniciarNavegacion`: gancho de la plataforma al crear el navegador de pantallas (en web ata las rutas a la URL,
 * así recargar la página vuelve a la misma pantalla).
 */
fun App(darkTheme: Boolean? = null, anchoMaximoContenido: Dp? = null, alIniciarNavegacion: (suspend (NavHostController) -> Unit)? = null) {
    Salud360Theme(darkTheme = darkTheme ?: androidx.compose.foundation.isSystemInDarkTheme()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val auth = koinInject<AuthRepository>()
            val sync = koinInject<SyncEngine>()
            val envioClinica = koinInject<HcClinicaEnvio>()
            val envioOdontologia = koinInject<OdontologiaEnvio>()
            val conexion = koinInject<ObservadorDeConexion>()
            val limpieza007 = koinInject<LimpiezaCatalogo007>()
            val revisionDeLicencia = koinInject<RevisionDeLicencia>()
            val sesion by auth.sesion.collectAsState()
            var restaurando by remember { mutableStateOf(true) }
            val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

            LaunchedEffect(Unit) {
                // Spec 007 (RF-32): una sola vez por dispositivo, especialidades y consultorios quedan sin pendiente de envío.
                runCatching { limpieza007.correrSiHaceFalta() }
                auth.restaurar()
                restaurando = false
            }
            LaunchedEffect(sesion?.token) {
                if (sesion != null) {
                    sync.iniciarPeriodico(appScope)
                    // Spec 005, T31 (RF-57): con sesión (la restaurada al abrir la app o la recién iniciada) se retoma lo propio pendiente de la
                    // HC general, y cada vez que vuelva la conexión también. Sin sesión, ninguno de los dos hace nada.
                    envioClinica.observar(conexion)
                    envioClinica.alAbrirOIniciar()
                    // Spec 104: lo que quedó en la cola de odontología (también lo que esperaba un permiso).
                    envioOdontologia.alAbrirOIniciar()
                } else {
                    sync.detener()
                    envioClinica.dejarDeObservar(conexion)
                }
            }
            // Spec 008 (RF-20 a RF-22): con la sesión de un médico la licencia se vuelve a consultar al volver al frente y cada 30 min en
            // primer plano (en la web, el ciclo de vida sigue la visibilidad de la pestaña). Sin sesión de médico, nada.
            val esMedico = sesion?.let(::medicoParaEnfermedades) != null
            LaunchedEffect(sesion?.token, esMedico) {
                if (esMedico) revisionDeLicencia.alIniciarSesion() else revisionDeLicencia.detener()
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                // La sesión dura hasta que cambia el día: al volver a la app (en la web, a la pestaña) se revisa; con la app abierta no se corta.
                appScope.launch { auth.revisarVencimiento() }
                if (esMedico) revisionDeLicencia.alVolverAlFrente()
            }
            LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { revisionDeLicencia.alIrseAlFondo() }

            when {
                restaurando -> Box(Modifier.fillMaxSize()) { LoadingIndicator(text = "Abriendo Salud 360...") }
                sesion == null -> LoginScreen(onLogin = {})
                else -> MainShell(sesion = sesion!!, onLogout = { appScope.launch { auth.logout() } }, anchoMaximoContenido = anchoMaximoContenido, alIniciarNavegacion = alIniciarNavegacion)
            }
        }
    }
}
