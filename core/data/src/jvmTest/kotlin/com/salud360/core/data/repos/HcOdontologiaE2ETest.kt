package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.odontologia.LicenciaOdontologiaDelPanel
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.esDeLaWebOdontologia
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Spec 102 (T20): la HC de odontología contra una API de odontología de verdad, por el mismo camino que la app: perfil (RF-8),
 * cartera (RF-9), vínculo por DNI (RF-22), historia en un pedido (RF-10, guardada con `dirty = 0`), el archivo de una
 * radiografía (RF-11) y, con el token de un administrador, leer y guardar una licencia del panel (RF-35, RF-36), que se deja
 * como estaba.
 *
 * Se saltea sola sin propiedades. **Solo contra la copia local** (turnos local + la API de odontología en el MAMP), nunca contra
 * producción: el médico tiene que tener la licencia vigente y su número de médico de turnos en la web, un paciente de su cartera
 * con el DNI de prueba (inventado) y, para el archivo, una radiografía de ese paciente. Guardar la licencia escribe su
 * `updated_at` en la web aunque se restauren los valores: restaurarlo a mano si se compara la base. Los tokens se crean en el
 * turnos local y se borran al terminar. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --tests '*HcOdontologiaE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
 *   -Psalud360.test.hc.odontologia.token.admin=<token en claro de un administrador> \
 *   -Psalud360.test.hc.odontologia.dni=<DNI inventado del paciente de prueba>
 * ```
 */
class HcOdontologiaE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val tokenAdmin = System.getProperty("salud360.test.hc.odontologia.token.admin").orEmpty()
    private val dni = System.getProperty("salud360.test.hc.odontologia.dni").orEmpty()

    @Test
    fun recorreLaHcDeOdontologiaComoLaApp() {
        if (url.isBlank() || token.isBlank() || dni.isBlank()) {
            println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-e2e-adjuntos", "").also { it.delete() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)

                // RF-8: el perfil dice quién es el médico (su número de turnos) y trae su licencia.
                val perfil = api.perfil()
                assertTrue(perfil.medicoIdTobb > 0, "el médico de prueba tiene que estar vinculado en la web")
                assertNotNull(perfil.licencia, "el perfil trae la licencia de odontología")
                val medico = TobbIds.medico(perfil.medicoIdTobb)

                // RF-9: la cartera, paginada.
                val pagina = api.pagina(0, 300)
                assertTrue(pagina.fichas.isNotEmpty(), "el médico de prueba tiene pacientes en su cartera")

                // RF-22: un paciente de la app con el DNI de prueba se vincula con su ficha, que es de la cartera.
                val paciente = "p-e2e-odontologia"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dni, nombre = "Prueba", apellido = "E2E").toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val vinculo = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "el DNI de prueba tiene una sola ficha")
                assertTrue(pagina.fichas.any { it.id == vinculo.fichaId }, "la ficha vinculada es de la cartera")

                // RF-10: la historia en un pedido, guardada sin pendientes de envío (RF-56) y con ids propios (RF-55).
                val backend = OdontologiaBackend(db, cliente, pacientes)
                val consultas = backend.traerConsultas(paciente, medico)
                assertTrue(consultas.all { esDeLaWebOdontologia(it.id) && it.medicoId == medico })
                val hq = db.historiaClinicaQueries
                assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })

                // RF-11: el archivo de una radiografía, bajado y guardado en el dispositivo como al mostrarla.
                val repo = OdontologiaRepository(db, ArchivoStore(adjuntos.absolutePath), lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) })
                val radiografia = repo.radiografias(paciente).firstOrNull()
                assertNotNull(radiografia, "el paciente de prueba tiene que tener una radiografía en la web")
                val traido = assertIs<ArchivoTraido.Listo>(repo.archivoDeRadiografia(radiografia))
                assertTrue(traido.bytes.isNotEmpty() && traido.guardado)

                // RF-35, RF-36: con el token del administrador, leer y guardar la licencia del médico, y dejarla como estaba.
                if (tokenAdmin.isBlank()) {
                    println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia.token.admin, no se prueban las licencias.")
                    return@runBlocking
                }
                db.authQueries.upsertMedico(Medico(medico, "u-e2e", "Prueba", "Odontología", especialidadesHc = listOf(ODO)).toRow(ahoraMillis()))
                val comoAdmin = OdontologiaBackend(db, HcApiClient(url, ODO).also { it.token = tokenAdmin }, pacientes)
                val admin = AdminRepository(db, ApiClient("http://localhost:1"), mapOf(ODO to comoAdmin))
                val original = assertIs<LicenciaOdontologiaDelPanel.ConLicencia>(admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico })
                val licenciasAntes = db.authQueries.licencias().lista { it }
                try {
                    val cambiada = original.licencia.copy(importe = original.licencia.importe + 1)
                    val quedo = admin.guardarLicenciaDeOdontologia(cambiada).getOrThrow()
                    assertEquals(cambiada.importe, quedo.licencia.importe, "la web devuelve lo que quedó")
                    val releida = admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico }
                    assertEquals(cambiada.importe, (releida as LicenciaOdontologiaDelPanel.ConLicencia).licencia.importe)
                } finally {
                    // La licencia decide si el médico entra: siempre se deja como estaba.
                    admin.guardarLicenciaDeOdontologia(original.licencia).getOrThrow()
                }
                val restaurada = admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico }
                assertEquals(original.licencia, (restaurada as LicenciaOdontologiaDelPanel.ConLicencia).licencia)
                assertEquals(licenciasAntes, db.authQueries.licencias().lista { it }, "la tabla `licencia` del dispositivo no se toca (D5)")
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private companion object {
        const val ODO = "odontologia"
    }
}
