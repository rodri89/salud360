package com.salud360.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.salud360.core.data.sync.RevisionDeLicencia
import com.salud360.core.data.repos.DeudoresRepository
import com.salud360.core.data.odontologia.DeudoresGuardados
import com.salud360.core.data.admin.comoAlmacenDeTexto
import com.salud360.core.data.pediatria.DesarrolloGuardado
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.LimpiezaCatalogo007
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.hcgeneral.medicoParaEnfermedades
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.network.hc.ClinicaAdjuntosApiRemota
import com.salud360.core.data.network.hc.EnfermedadesApiRemota
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.HcApiClients
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.PacientesHcApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.repos.AdminRepository
import com.salud360.core.data.repos.AgendaTurnosOnline
import com.salud360.core.data.repos.AuthRepository
import com.salud360.core.data.repos.ConfigHcApiRemota
import com.salud360.core.data.repos.ConfigHcRepository
import com.salud360.core.data.repos.ConfigsHc
import com.salud360.core.data.repos.EnfermedadesRepository
import com.salud360.core.data.repos.EscrituraDelRepositorio
import com.salud360.core.data.repos.EstrategiaCartera
import com.salud360.core.data.repos.HcBackends
import com.salud360.core.data.repos.HcClinicaBackend
import com.salud360.core.data.repos.HcPediatriaBackend
import com.salud360.core.data.repos.HcRepository
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.data.repos.EleccionDeFicha
import com.salud360.core.data.repos.EdicionDeConsultorios
import com.salud360.core.data.repos.EstiloDeConsultorios
import com.salud360.core.data.repos.FotoDelMedico
import com.salud360.core.data.repos.FotosDeMedicos
import com.salud360.core.data.repos.TemaDelConsultorio
import com.salud360.core.data.repos.PacientesEnUso
import com.salud360.core.data.repos.PacientesRepository
import com.salud360.core.data.repos.PerfilesHcRepository
import com.salud360.core.data.repos.PerfilesHcRepos
import com.salud360.core.data.hcgeneral.nombreDeHcEnMensajes
import com.salud360.core.data.repos.TurnosPorConsulta
import com.salud360.core.data.repos.RecordarIngreso
import com.salud360.core.data.repos.RevocaSesion
import com.salud360.core.data.repos.TurnosRepository
import com.salud360.core.data.repos.UnificadorDePacientes
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.data.sync.HcClinicaEnvio
import com.salud360.core.data.sync.ObservadorDeConexion
import com.salud360.core.data.sync.ObservadorDeConexionDelSistema
import com.salud360.core.data.sync.SyncEngine
import com.salud360.core.database.Salud360Db
import com.russhwolf.settings.Settings
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.core.model.newId
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Configuración del entorno en el que corre la app.
 *
 * @param entorno "dev" (MAMP local) o "release" (producción).
 * @param turnosUrl base de turnosonlinebb (identidad, agenda, pacientes); la API cuelga de `<turnosUrl>/api/salud360/`.
 * @param hcUrls base de la API de cada historia clínica por código de especialidad (ej. "pediatria" → hc_pediatria).
 * @param apiBaseUrl servidor de sincronización propio (Ktor, hoy no desplegado).
 */
data class AppConfig(
    val entorno: String,
    val turnosUrl: String,
    val hcUrls: Map<String, String> = emptyMap(),
    val apiBaseUrl: String = turnosUrl.trimEnd('/') + "/api/salud360",
) {
    val esDev: Boolean get() = entorno == "dev"

    /** URL base de la API de una historia clínica, o null si esa especialidad todavía no tiene API configurada. */
    fun hcUrl(codigoEspecialidad: String): String? = hcUrls[codigoEspecialidad]?.takeIf { it.isNotBlank() }
}

/**
 * Módulo Koin de la capa de datos.
 * La base se crea de forma asíncrona en el arranque de cada plataforma (`createDatabase`) y se
 * pasa ya lista; la plataforma también aporta [com.salud360.core.data.files.ArchivoStore].
 *
 * @param nombresHc código de HC → nombre visible, del registro de especialidades (para los motivos de la cartera).
 */
/**
 * `alCerrarSesion` del `AuthRepository`: la copia de enfermedades del médico (E12), los bloques del desarrollo madurativo
 * guardados (spec 012, RF-16) y las fotos de los médicos recordadas en memoria (spec 013, RF-13c). Cada paso corre aunque
 * fallen los anteriores; la falla sigue igual hacia quien cierra la sesión.
 */
internal suspend fun cerrarSesionDeDatos(
    cerrarEnfermedades: suspend () -> Unit,
    borrarDesarrollo: suspend () -> Unit,
    vaciarFotos: suspend () -> Unit = {},
) {
    try {
        cerrarEnfermedades()
    } finally {
        try {
            borrarDesarrollo()
        } finally {
            vaciarFotos()
        }
    }
}

fun dataModule(db: Salud360Db, config: AppConfig, nombresHc: Map<String, String>): Module = module {
    single { config }
    single { db }
    single { Settings() }
    single { ApiClient(config.apiBaseUrl) }
    single { TurnosOnlineClient(config.turnosUrl) }
    single { SyncEngine(get(), get(), get(), get<Settings>().idDelDispositivo()) }
    // Spec 007 (T5): la vigencia de los catálogos del administrador (en Settings, sin migración) y su limpieza única.
    single { VigenciaDelCatalogo(get<Settings>().comoAlmacenDeTexto()) }
    // Spec 104: la cola de envíos de odontología del dispositivo (en `paciente_extra`, dirty = 0).
    single { com.salud360.core.data.odontologia.ColaOdontologia(get()) }
    single { LimpiezaCatalogo007(get(), get<Settings>().comoAlmacenDeTexto(), get()) }
    // Clientes de las historias clínicas que ya tienen API propia (`salud360.entorno.*.hc.<codigo>`).
    // Las que no están configuradas siguen guardando solo en el dispositivo, sin cambiar nada.
    single {
        HcApiClients(
            config.hcUrls.mapNotNull { (codigo, url) ->
                url.takeIf { it.isNotBlank() }?.let { codigo to HcApiClient(it, codigo) }
            }.toMap(),
        )
    }
    // El turno de cada consulta propia de la HC general, compartido por la cola de envío y la lectura (`HcClinicaBackend`): nunca dos a la vez
    // sobre la misma consulta (spec 005, T29). Va aparte porque la cola necesita la API de escritura del backend y el backend, el turno.
    single { TurnosPorConsulta() }
    // `HcBackendsSoloLecturaTest` obliga a decidir `soloLectura`, `envioPropio` y `administraLicencia` de cada código que se agregue acá.
    // La HC general se registra con lectura y escritura (spec 005, T23): usa el mismo cliente completo (misma URL y mismo token) que su
    // configuración, su cartera y sus enfermedades; el backend lee por su envoltorio de solo lectura y recibe aparte la API de escritura,
    // que todavía no usa (el motor de envío es `HcClinicaEnvio`, T24). Sin URL de la HC general en el entorno no se registra y todo
    // queda como antes (sin API).
    single {
        val auth = lazy { get<AuthRepository>() }
        HcBackends(
            get<HcApiClients>().porEspecialidad.mapNotNull { (codigo, cliente) ->
                when (codigo) {
                    "pediatria" -> codigo to HcPediatriaBackend(
                        get(), cliente, almacen = get<Settings>().comoAlmacenDeTexto(),
                        medicoDeLaSesion = { auth.value.sesion.value?.let(::medicoParaEnfermedades) },
                        desarrollo = get<DesarrolloGuardado>(),
                    )
                    CodigosHc.GENERAL -> codigo to HcClinicaBackend(get(), cliente, get<PacientesHcRepository>(), turnos = get())
                    // Spec 102: odontología, de solo lectura (sin URL en el entorno, no se registra y queda como en la 101).
                    OdontologiaRepository.ESPECIALIDAD -> codigo to OdontologiaBackend(get(), cliente, get<PacientesHcRepository>(), cola = get())
                    else -> null
                }
            }.toMap(),
        )
    }
    // Cartera y vínculo de pacientes de cada HC con API, pediatría y la general por igual (spec 002). Las consultas de
    // la general solo se leen (`HcClinicaBackend` arriba).
    single {
        val clientes = get<HcApiClients>().porEspecialidad
        PacientesHcApis(
            listOfNotNull(
                clientes["pediatria"]?.let { "pediatria" to PacientesHcApiRemota(it, "pediatria_paciente_id") },
                clientes[CodigosHc.GENERAL]?.let { CodigosHc.GENERAL to PacientesHcApiRemota(it, "hc_paciente_id") },
                clientes[OdontologiaRepository.ESPECIALIDAD]?.let { OdontologiaRepository.ESPECIALIDAD to PacientesOdontologiaApi(OdontologiaApiRemota(it)) },
            ).toMap(),
        )
    }
    // Odontología vincula y empareja solo por DNI (spec 102); las demás, como siempre.
    single {
        PacientesHcRepository(get(), get(), nombresHc, estrategias = mapOf(OdontologiaRepository.ESPECIALIDAD to EstrategiaCartera.POR_DNI))
    }
    // Spec 008 (RF-29): solo lo del médico de la sesión (pediatría). Se pregunta al enviar.
    single {
        val auth = lazy { get<AuthRepository>() }
        HcApiSync(get(), get<HcBackends>().porEspecialidad, get(), medicoDeLaSesion = { auth.value.sesion.value?.let(::medicoParaEnfermedades) }, enUso = get())
    }
    // El observador de conexión (spec 005, T31, RF-57): lo aporta cada plataforma con `ObservadorDeConexionDelSistema` (como `ArchivoStore`)
    // y `App` lo conecta con la cola de envío cuando hay sesión.
    single<ObservadorDeConexion> { get<ObservadorDeConexionDelSistema>() }
    // La cola de envío de la HC general (spec 005, T24 y T25): una sola. Envía por la API de escritura del backend de la HC general (si el
    // entorno no tiene su URL, no envía nada), con el mismo id de dispositivo que el resto de la app. La llaman el autoguardado y los
    // disparadores (T31, T36) y las pantallas; desde T104 también manda los documentos. `HcApiSync` ignora a la HC general por `envioPropio`.
    single {
        val auth = lazy { get<AuthRepository>() }
        HcClinicaEnvio(
            db = get(),
            turnos = get(),
            escritura = (get<HcBackends>().porEspecialidad[CodigosHc.GENERAL] as? HcClinicaBackend)?.escritura,
            pacientes = get(),
            dispositivo = get<Settings>().idDelDispositivo(),
            nombreHc = nombresHc[CodigosHc.GENERAL] ?: CodigosHc.GENERAL,
            // Solo se envía lo del médico de la sesión (RF-50). Se pregunta al enviar, no al armar: la sesión cambia con cada ingreso.
            medicoDeLaSesion = { auth.value.sesion.value?.let(::medicoParaEnfermedades) },
            // Los documentos de E4 (T104) por el mismo cliente completo (y el mismo token) que el resto de la HC general. La plataforma aporta
            // `ArchivoStore` (como para `HcApiSync`): `getOrNull` deja el módulo armable sin él (los tests que no lo registran).
            adjuntos = get<HcApiClients>().porEspecialidad[CodigosHc.GENERAL]?.let { ClinicaAdjuntosApiRemota(it) },
            archivos = getOrNull<ArchivoStore>(),
            enUso = get(),
        )
    }
    // Spec 012 (D17): el último bloque del desarrollo madurativo de cada ficha de pediatría, en `Settings` y con el servidor de pediatría
    // en la clave (al crearse borra lo de otro entorno). Sin URL de pediatría no se usa, pero igual se borra al cerrar sesión.
    single { DesarrolloGuardado(get<Settings>().comoAlmacenDeTexto(), get<HcApiClients>().porEspecialidad["pediatria"]?.servidor.orEmpty()) }
    // Spec 013 (RF-13, RF-13c): las fotos de los médicos en memoria por versión; se vacían al cerrar sesión (`alCerrarSesion`).
    single { FotosDeMedicos(get(), get()) }
    // Spec 013 (RF-6 a RF-11): subir y quitar la foto de un médico en turnos, en su propio scope (salir no corta el pedido).
    single { FotoDelMedico(get(), get(), get()) }
    // `alCerrarSesion`: al cerrar sesión, los pedidos de enfermedades que ya salieron no reescriben la copia (E12), y se borran los bloques
    // del desarrollo madurativo guardados (spec 012, RF-16).
    // `backendsHc`: los backends con API (pediatría informa la licencia; clínica, de solo lectura, contesta «sin dato») para que el ingreso la consulte al
    // servidor. Se resuelven sin pedir nada a la red; los backends no dependen de `AuthRepository`, así que no hay ciclo.
    // `revocar` (RF-59): al cerrar sesión, en segundo plano, turnos y cada HC con API (hclinica y pediatría) olvidan el token.
    single {
        val enfermedades = get<EnfermedadesRepository>()
        val desarrollo = get<DesarrolloGuardado>()
        val fotos = get<FotosDeMedicos>()
        val turnos = get<TurnosOnlineClient>()
        val clientes = get<HcApiClients>().porEspecialidad
        AuthRepository(
            get(), get(), turnos, get(), clientes, { cerrarSesionDeDatos(enfermedades::cerrarSesion, desarrollo::borrarTodo, fotos::vaciar) },
            revocar = listOf(RevocaSesion(turnos::cerrarSesion)) + clientes.values.map { RevocaSesion(it::salir) },
            backendsHc = get<HcBackends>().porEspecialidad,
            vigenciaDelCatalogo = get(),
            turnosActual = config.turnosUrl,
            alLeerFotoDeMedico = fotos::invalidarSiFallo,
        )
    }
    // «Recordar este mail» (en Settings) y «Recordar contraseña» (cifrada): la `CredencialRecordada` la registra cada plataforma con
    // `CredencialRecordadaDelSistema` (como `ArchivoStore`; en Android necesita el contexto).
    single { RecordarIngreso(get<Settings>().comoAlmacenDeTexto(), get()) }
    // Spec 008 (RF-20 a RF-24): la licencia se vuelve a consultar con la app abierta. Al crearse escucha el `403 licencia_vencida`
    // de cada cliente de HC; `App` le avisa el primer plano. Una HC que vuelve a estar vigente destraba su cola.
    single {
        val auth = get<AuthRepository>()
        val clientes = get<HcApiClients>().porEspecialidad
        RevisionDeLicencia(
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            revisar = auth::revisarLicencia,
            destrabar = { esp ->
                when (esp) {
                    OdontologiaRepository.ESPECIALIDAD -> get<com.salud360.core.data.sync.OdontologiaEnvio>().alAbrirOIniciar()
                    CodigosHc.GENERAL -> get<HcClinicaEnvio>().alAbrirOIniciar()
                    else -> get<HcApiSync>().empujarTodo()
                }
            },
        ).also { r -> clientes.values.forEach { it.alRechazarLicencia = r::alRechazarLicencia } }
    }
    single { PacientesRepository(get()) }
    // Spec 009: quién está en uso (consulta abierta o envío en curso) y la unión de registros de la misma persona, solo en el
    // dispositivo. Los datos sin enviar de una HC con API (las de `HcBackends`) y sin su ficha frenan la unión (RF-10b).
    single { PacientesEnUso() }
    single { UnificadorDePacientes(get(), get(), get(), especialidadesConApi = get<HcBackends>().porEspecialidad.keys) }
    // Spec 009 (RF-16, RF-18): qué ficha gemela se abre y la elegida por médico en este dispositivo.
    single { EleccionDeFicha(get()) }
    // Con la cola de envío de la HC general: cerrar y anular una consulta propia piden el envío, y reabrir y anular miran si el cierre viaja.
    single { HcRepository(get(), get<HcBackends>().porEspecialidad, get<HcClinicaEnvio>(), almacen = get<Settings>().comoAlmacenDeTexto(), desarrollo = get()) }
    // Spec 102: con backend de odontología (URL en el entorno) se lee solo lo de la web; sin él, la 101 como siempre.
    // Spec 104: el motor de envío de odontología (cola propia; `HcApiSync` no la atiende). Sin URL de odontología no manda nada.
    single {
        val backend = get<HcBackends>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend
        val pacientes = get<PacientesHcRepository>()
        val auth = lazy { get<AuthRepository>() }
        com.salud360.core.data.sync.OdontologiaEnvio(
            get(), get(), backend?.escritura,
            fichaDe = { p -> pacientes.fichaConocida(p, OdontologiaRepository.ESPECIALIDAD) },
            archivos = getOrNull<ArchivoStore>(),
            // Spec 008 (RF-29): solo lo del médico de la sesión. Se pregunta al enviar: la sesión cambia con cada ingreso.
            medicoDeLaSesion = { auth.value.sesion.value?.let(::medicoParaEnfermedades) },
            enUso = get(),
        )
    }
    single {
        val backend = get<HcBackends>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD]
        val envio = lazy { get<com.salud360.core.data.sync.OdontologiaEnvio>() }
        val auth = lazy { get<AuthRepository>() }
        OdontologiaRepository(
            get(), get(),
            // Spec 104: con backend (URL en el entorno) se lee de la web, escriba alguna sección o no.
            lecturaDeLaWeb = backend != null,
            bajarDeLaWeb = backend?.let { b -> { archivo -> b.bajarArchivo("", archivo) } },
            // Spec 104: las secciones que escriben (la app y la web) encolan su envío; sin backend, como la 101.
            escritura = (backend as? OdontologiaBackend)?.let { b ->
                EscrituraDelRepositorio(get(), escribe = b::escribe, dispositivo = get<Settings>().idDelDispositivo(), avisar = { p -> envio.value.avisarCambio(p) },
                    medicoDeLaSesion = { auth.value.sesion.value?.let(::medicoParaEnfermedades) })
            },
        )
    }
    // Spec 103: Deudores de odontología, solo con URL de odontología en el entorno (sin ella no se registra ni hay menú). El
    // listado guardado va en Settings por servidor y médico.
    config.hcUrl(OdontologiaRepository.ESPECIALIDAD)?.let { url ->
        single {
            val backend = get<HcBackends>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD]
            DeudoresRepository(
                get(), OdontologiaApiRemota(get<HcApiClients>().porEspecialidad.getValue(OdontologiaRepository.ESPECIALIDAD)), get(),
                DeudoresGuardados(get<Settings>().comoAlmacenDeTexto(), url), get(),
                nombreHc = nombresHc[OdontologiaRepository.ESPECIALIDAD] ?: OdontologiaRepository.ESPECIALIDAD,
                traerConsultas = { p, m -> backend?.traerConsultas(p, m) },
            )
        }
    }
    // Spec 010: el estilo y el ícono de los consultorios (copia de lo que informa turnos), con los íconos en el `ArchivoStore`
    // que aporta cada plataforma y el turnos actual como origen (si cambia, se borra todo).
    single { EstiloDeConsultorios(get(), get(), get<ArchivoStore>(), get<Settings>().comoAlmacenDeTexto(), config.turnosUrl) }
    // Spec 010, cambio del 2026-12-28 (T17): guardar los datos de un consultorio y el alta en tres pasos (datos, estilo e
    // ícono), en su propio scope. Necesita `EstiloDeConsultorios`, así que quien lo pide lo hace solo si hay `ArchivoStore`.
    single { EdicionDeConsultorios(get(), get(), get()) }
    // Spec 010 (T9, RF-15): el guardián de cambios sin guardar del editor de estilo, que consulta el menú antes de salir.
    single { com.salud360.core.data.admin.CambiosSinGuardar() }
    // Spec 010 (T8): el tema de la sesión (consultorio del tema y último aplicado por usuario, en Settings).
    single { TemaDelConsultorio(get(), get<Settings>().comoAlmacenDeTexto(), get<AuthRepository>().sesion) }
    // Spec 007: con la vigencia de los catálogos del administrador y el turnos actual como origen. Spec 010: los catálogos
    // aplican el estilo y la versión del ícono; sin `ArchivoStore` (tests que no lo registran) quedan como antes.
    single {
        AgendaTurnosOnline(
            get(), get(), get(), config.turnosUrl, estilos = getOrNull<ArchivoStore>()?.let { get<EstiloDeConsultorios>() },
            // Spec 013 (RF-13b): una foto que había fallado se reintenta cuando el catálogo vuelve a informar su versión.
            alLeerFotoDeMedico = get<FotosDeMedicos>()::invalidarSiFallo,
        )
    }
    single { TurnosRepository(get(), get()) }
    // Spec 007: especialidades y consultorios contra turnos, con la vigencia de sus catálogos y el turnos actual.
    single { AdminRepository(get(), get(), get<HcBackends>().porEspecialidad, agenda = get(), vigencia = get(), turnosActual = config.turnosUrl) }
    // HC general (hclinica): configuración por perfiles, fuera de `HcBackends` (que solo lleva sus consultas, de la spec 002).
    // Sin URL de hclinica en el entorno los dos se comportan como sin conexión.
    single { ConfigHcRepository(get(), get<HcApiClients>().porEspecialidad[CodigosHc.GENERAL]?.let { ConfigHcApiRemota(it) }) }
    // Spec 107: la configuración del médico por HC. Clínica es la de arriba (con o sin URL, como hoy); odontología, con su
    // propio cliente y su fila `odontologia` en `hc_config`, solo si el entorno tiene su URL.
    single {
        ConfigsHc(
            get(),
            listOfNotNull(
                CodigosHc.GENERAL to get<ConfigHcRepository>(),
                get<HcApiClients>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD]?.let {
                    OdontologiaRepository.ESPECIALIDAD to ConfigHcRepository(get(), ConfigHcApiRemota(it), OdontologiaRepository.ESPECIALIDAD)
                },
            ).toMap(),
        )
    }
    single { PerfilesHcRepository(get<HcApiClients>().porEspecialidad[CodigosHc.GENERAL]) }
    // Spec 106: los perfiles por historia clínica para el panel, solo de las HC con URL en el entorno. Clínica es el de arriba (mismo aviso
    // de asignaciones); odontología, con su propio cliente.
    single {
        val clientes = get<HcApiClients>().porEspecialidad
        PerfilesHcRepos(
            listOfNotNull(
                clientes[CodigosHc.GENERAL]?.let { CodigosHc.GENERAL to get<PerfilesHcRepository>() },
                clientes[OdontologiaRepository.ESPECIALIDAD]?.let {
                    OdontologiaRepository.ESPECIALIDAD to PerfilesHcRepository(it, OdontologiaRepository.ESPECIALIDAD, nombreDeHcEnMensajes(OdontologiaRepository.ESPECIALIDAD))
                },
            ).toMap(),
        )
    }
    // Enfermedades de la HC general (spec 003): también fuera de `HcBackends`; nunca pasan por `HcApiSync` ni `SyncEngine`.
    // El controlador de cada consulta lo arma su ViewModel con `PacientesHcRepository`.
    single {
        EnfermedadesRepository(
            get(),
            get<HcApiClients>().porEspecialidad[CodigosHc.GENERAL]?.let { EnfermedadesApiRemota(it) },
            nombresHc[CodigosHc.GENERAL] ?: CodigosHc.GENERAL,
        )
    }
}

/** El id estable de este dispositivo (se crea la primera vez): lo usan el motor de turnos y los pedidos de escritura de la HC general. */
private fun Settings.idDelDispositivo(): String =
    getStringOrNull("dispositivo_id") ?: newId().also { putString("dispositivo_id", it) }
