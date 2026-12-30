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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.salud360.core.data.admin.CambiosSinGuardar
import com.salud360.core.data.repos.LoginTematizado
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.getKoin
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import com.salud360.core.data.consultorio.ColoresDelTema
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.repos.EstiloDeConsultorios
import com.salud360.core.data.repos.FotoDelMedico
import com.salud360.core.data.repos.TemaDelConsultorio
import com.salud360.core.ui.theme.CabeceraDelConsultorio
import com.salud360.core.ui.theme.LocalCabeceraDelConsultorio
import com.salud360.core.ui.theme.TemaDeColores
import com.salud360.core.ui.theme.colorDeHex
import com.salud360.features.hc.platform.decodificarImagen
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
    // Spec 010 (T8): el tema del consultorio de la sesión (médico o secretaria). Sin sesión o con el administrador, como siempre.
    val temaDelConsultorio = koinInject<TemaDelConsultorio>()
    val archivos = koinInject<ArchivoStore>()
    val temaDeLaApp by temaDelConsultorio.tema.collectAsState()
    val iconoDelTema by produceState<ImageBitmap?>(null, temaDeLaApp?.cabecera?.icono) {
        value = temaDeLaApp?.cabecera?.icono?.let { ruta -> runCatching { archivos.leer(ruta)?.let { decodificarImagen(it) } }.getOrNull() }
    }
    val cabecera = temaDeLaApp?.cabecera?.let { CabeceraDelConsultorio(iconoDelTema, it.titulo, it.subtitulo, colorDeHex(it.colorTitulo), colorDeHex(it.colorSubtitulo)) }
    // Spec 010 (RF-36 a RF-45): el login con los colores del consultorio recordado; solo existe en la web (lo registra `main.kt`).
    val koin = getKoin()
    val loginTematizado = remember { koin.getOrNull<LoginTematizado>() }
    val temaDelLogin by (loginTematizado?.tema ?: MutableStateFlow(null)).collectAsState()
    val iconoDelLogin by produceState<ImageBitmap?>(null, temaDelLogin?.icono) {
        value = temaDelLogin?.icono?.let { ruta -> runCatching { loginTematizado?.bytesDelIcono(ruta)?.let { decodificarImagen(it) } }.getOrNull() }
    }
    val sesionActual by koinInject<AuthRepository>().sesion.collectAsState()
    // Con sesión manda la regla por rol (RF-44); sin sesión, el consultorio recordado (vuelve al cerrar sesión).
    val coloresDelTema = if (sesionActual == null) temaDelLogin?.colores else temaDeLaApp?.colores
    Salud360Theme(darkTheme = darkTheme ?: androidx.compose.foundation.isSystemInDarkTheme(), tema = coloresDelTema?.aTemaDeColores()) {
        CompositionLocalProvider(LocalCabeceraDelConsultorio provides cabecera) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val auth = koinInject<AuthRepository>()
            val estilos = koinInject<EstiloDeConsultorios>()
            val fotoDelMedico = koinInject<FotoDelMedico>()
            val cambiosSinGuardar = koinInject<CambiosSinGuardar>()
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
                // Spec 010 (RF-52): con otro turnos (cambio de entorno) se borran el estilo y los íconos guardados.
                runCatching { estilos.limpiarSiCambioElTurnos() }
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
            // Spec 010 (RF-30): el estilo y el ícono del consultorio del tema se refrescan al iniciar sesión y en cada arranque con la
            // sesión guardada (también si cambia cuál es ese consultorio), nunca al volver al frente (no va en ON_RESUME).
            val consultorioDelTema by temaDelConsultorio.consultorioDelTemaId.collectAsState()
            LaunchedEffect(sesion?.token, consultorioDelTema) {
                val s = sesion ?: return@LaunchedEffect
                runCatching { estilos.refrescarParaElTema(s, temaDelConsultorio.ultimoAplicado(s.usuario.id)) }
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

            // Spec 010 (RF-15b): el resultado de un guardado del estilo o del ícono que llega con el administrador fuera de
            // «Administración» se muestra acá; con el panel en pantalla lo muestra el panel (`CambiosSinGuardar.panelEnPantalla`).
            val avisosDeLaApp = remember { SnackbarHostState() }
            LaunchedEffect(estilos) {
                estilos.avisos.collect { aviso ->
                    if (cambiosSinGuardar.avisoParaLaApp(aviso)) {
                        launch { avisosDeLaApp.showSnackbar(aviso.texto, withDismissAction = !aviso.ok, duration = if (aviso.ok) SnackbarDuration.Short else SnackbarDuration.Long) }
                    }
                }
            }
            // Spec 013 (RF-11): lo mismo con el resultado de subir o quitar la foto de un médico.
            LaunchedEffect(fotoDelMedico) {
                fotoDelMedico.avisos.collect { aviso ->
                    if (!cambiosSinGuardar.panelEnPantalla.value) {
                        launch { avisosDeLaApp.showSnackbar(aviso.texto, withDismissAction = !aviso.ok, duration = if (aviso.ok) SnackbarDuration.Short else SnackbarDuration.Long) }
                    }
                }
            }
            // RF-40: al mostrar el login (al abrir sin sesión y al cerrar sesión), la consulta pública del consultorio recordado.
            LaunchedEffect(restaurando, sesion == null) {
                if (!restaurando && sesion == null) runCatching { loginTematizado?.cargar() }
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    restaurando -> Box(Modifier.fillMaxSize()) { LoadingIndicator(text = "Abriendo Salud 360...") }
                    sesion == null -> LoginScreen(
                        onLogin = {},
                        consultorio = temaDelLogin?.let { CabeceraDelConsultorio(iconoDelLogin, it.nombre, "", colorDeHex(it.colorTitulo), null) },
                    )
                    else -> MainShell(sesion = sesion!!, onLogout = { appScope.launch { auth.logout() } }, anchoMaximoContenido = anchoMaximoContenido, alIniciarNavegacion = alIniciarNavegacion)
                }
                SnackbarHost(avisosDeLaApp, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            }
        }
        }
    }
}

/** Spec 010: los colores del tema (texto `#rrggbb`) para `Salud360Theme`. */
private fun ColoresDelTema.aTemaDeColores() = TemaDeColores(
    primario = colorDeHex(primario), sobrePrimario = colorDeHex(sobrePrimario),
    secundario = colorDeHex(secundario), sobreSecundario = colorDeHex(sobreSecundario),
    terciario = colorDeHex(terciario), sobreTerciario = colorDeHex(sobreTerciario),
)
