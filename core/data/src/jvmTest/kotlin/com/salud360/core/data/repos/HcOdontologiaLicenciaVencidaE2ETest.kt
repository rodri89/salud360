package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.HcLicenciaRequest
import com.salud360.core.data.network.hc.LicenciasOdontologiaApiRemota
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.MOTIVO_LICENCIA_VENCIDA
import com.salud360.core.data.sync.OdontologiaEnvio
import com.salud360.core.data.sync.RevisionDeLicencia
import com.salud360.core.data.hcgeneral.medicoParaEnfermedades
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 008 (T14, RF-20 a RF-25, RF-29, RF-30): la licencia de odontología que vence **con la app abierta**, contra una API de
 * odontología de verdad y por el mismo camino que la app (cliente → aviso del `403` → `RevisionDeLicencia` →
 * `AuthRepository.revisarLicencia` → cierre por licencia; renovación → destrabe de la cola). Lo pendiente se conserva, no sale con
 * la sesión de otro médico y sale con la de su médico cuando renueva.
 *
 * Se saltea sola sin propiedades. **Solo contra la copia local** (turnos local + la API de odontología en el MAMP), nunca contra
 * producción: el médico con su número de turnos y la licencia vigente, un paciente de su cartera con el DNI de prueba (inventado)
 * y una consulta suya; un token del médico y uno de un administrador de turnos, creados en el turnos local y borrados al terminar.
 * Cambia la licencia del médico por `PUT licencias` (la vence y la renueva) y deja la alerta del paciente y el envío en
 * `salud360_envios`: se restauran por id y con la foto de la base. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaLicenciaVencidaE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token del médico> -Psalud360.test.hc.odontologia.token.admin=<token del admin> \
 *   -Psalud360.test.hc.odontologia.dni=<DNI inventado> -Psalud360.test.hc.odontologia.licencia=si
 * ```
 */
class HcOdontologiaLicenciaVencidaE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val tokenAdmin = System.getProperty("salud360.test.hc.odontologia.token.admin").orEmpty()
    private val dni = System.getProperty("salud360.test.hc.odontologia.dni").orEmpty()
    private val licencia = System.getProperty("salud360.test.hc.odontologia.licencia").orEmpty()

    @Test
    fun laLicenciaQueVenceConLaAppAbiertaLaCierraYRenovarDestraba() {
        if (url.isBlank() || token.isBlank() || tokenAdmin.isBlank() || dni.isBlank() || licencia != "si") {
            println("HcOdontologiaLicenciaVencidaE2ETest: sin -Psalud360.test.hc.odontologia / .token / .token.admin / .dni / .licencia=si, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-licencia-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-licencia-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val admin = LicenciasOdontologiaApiRemota(HcApiClient(url, ODO).also { it.token = tokenAdmin })
                val numero = api.perfil().medicoIdTobb
                val medico = TobbIds.medico(numero)
                val original = admin.licencias().licencias.single { it.medicoIdTobb == numero }

                // La sesión del médico como queda después de ingresar (sin pasar por turnos).
                val usuario = Usuario("u-e2e-008", "medico-e2e@ejemplo.test", "Medico", "Prueba", Rol.MEDICO)
                db.authQueries.upsertMedico(Medico(medico, usuario.id, "Medico", "Prueba", especialidadesHc = listOf(ODO)).toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val cola = ColaOdontologia(db)
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val auth = AuthRepository(
                    db, ApiClient("http://127.0.0.1:1"), TurnosOnlineClient("http://127.0.0.1:1"),
                    hcClients = mapOf(ODO to cliente), backendsHc = mapOf(ODO to backend),
                )
                val sesionDelMedico = assertNotNull(resolverPerfil(db, usuario)).copy(token = token)
                auth.guardarSesion(sesionDelMedico)
                val motor = OdontologiaEnvio(
                    db, cola, assertNotNull(backend.escritura), fichaDe = { pacientes.fichaConocida(it, ODO) }, scope = ambito,
                    medicoDeLaSesion = { auth.sesion.value?.let(::medicoParaEnfermedades) },
                )
                var reloj = 0L
                val destrabes = mutableListOf<Job>()
                val revision = RevisionDeLicencia(ambito, auth::revisarLicencia, destrabar = { destrabes += motor.alAbrirOIniciar() }, ahora = { reloj })
                cliente.alRechazarLicencia = revision::alRechazarLicencia

                try {
                    // Vigente: la revisión no cierra.
                    assertIs<EstadoLicenciaRemoto.Vigente>(auth.revisarLicencia()?.get(ODO))
                    assertNotNull(auth.sesion.value)

                    // El médico carga la alerta del paciente; queda en la cola, con su médico.
                    val paciente = "p-e2e-008"
                    db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dni, nombre = "Prueba", apellido = "E2E").toRow(ahoraMillis(), dirty = false))
                    val consulta = backend.traerConsultas(paciente, medico).first().id
                    val repo = OdontologiaRepository(
                        db, ArchivoStore(adjuntos.absolutePath), lecturaDeLaWeb = true,
                        escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = "e2e008${ahoraMillis()}", medicoDeLaSesion = { medico }),
                    )
                    val texto = "Alergia E2E 008 ${ahoraMillis()}"
                    repo.guardarAlerta(paciente, consulta, AlertaMedica(alerta = true, descripcion = texto))
                    assertEquals(medico, cola.envios(paciente).single().medicoId)

                    // La licencia vence con la app abierta (el administrador la vence en la web).
                    admin.guardar(numero, HcLicenciaRequest("2020-01-31", "2020-01-01", original.importe, 1))
                    motor.enviar(paciente)
                    withTimeout(15_000) { while (auth.sesion.value != null) delay(50) }
                    assertTrue(auth.cerradaPorLicencia.value, "RF-22: el ingreso dice licencia vencida")
                    val enEspera = cola.envios(paciente).single()
                    assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_LICENCIA_VENCIDA, porPermiso = true), enEspera.estado, "RF-25: se conserva")

                    // Otro médico en el mismo dispositivo: no lo manda.
                    auth.guardarSesion(sesionDelMedico.copy(token = token, medico = sesionDelMedico.medico!!.copy(medicoId = "tobb-m999998")))
                    motor.enviar(paciente, conPermisos = true)
                    assertEquals(enEspera, cola.envios(paciente).single(), "RF-29: con otro médico no sale")

                    // Renueva y vuelve a entrar su médico: la revisión lo destraba y sale.
                    admin.guardar(numero, HcLicenciaRequest("2030-12-31", "2030-12-01", original.importe, 0)).let {
                        assertEquals(1, it.activo, "RF-30: renovar a futuro reactiva")
                    }
                    auth.guardarSesion(sesionDelMedico)
                    assertNotNull(auth.revisarLicencia())
                    reloj += RevisionDeLicencia.ANTI_REBOTE_MS
                    revision.alVolverAlFrente()
                    withTimeout(15_000) { while (destrabes.isEmpty()) delay(50) }
                    destrabes.toList().joinAll()
                    assertTrue(cola.envios(paciente).isEmpty(), "salió con su médico")
                    assertNotNull(auth.sesion.value)
                    backend.traerConsultas(paciente, medico, forzar = true)
                    assertEquals(texto, repo.alerta(paciente).descripcion)
                    assertTrue(db.historiaClinicaQueries.registrosDirty().lista { it.id }.isEmpty())
                } finally {
                    // La licencia decide si el médico entra: siempre como estaba (el `updated_at` lo restaura la limpieza).
                    admin.guardar(numero, HcLicenciaRequest(original.vence, original.avisoDesde, original.importe, original.activo))
                    revision.detener()
                }
            }
        } finally {
            ambito.cancel()
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private companion object {
        const val ODO = OdontologiaRepository.ESPECIALIDAD
    }
}
