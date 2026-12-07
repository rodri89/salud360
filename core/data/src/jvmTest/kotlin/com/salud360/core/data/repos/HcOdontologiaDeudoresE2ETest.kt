package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.DeudoresGuardados
import com.salud360.core.data.odontologia.centavosDeLaWeb
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 103 (T14): Deudores contra una API de odontología de verdad, por el mismo camino que la app. **Solo lee**: `GET deudores`
 * en un pedido (RF-2), comparado con la regla (RF-10, RF-11) aplicada a la `historia` de cada deudor (la suma de debe − haber de
 * las filas con `del_medico`, RF-36); orden, cantidad y total (RF-14, RF-15); que los datos inventados que no deben figurar no
 * figuren; abrir un deudor que no está en la app (RF-30, RF-32) y que «De tus trabajos» de su HC dé el mismo saldo (DW-103-6).
 * Nada queda `dirty`.
 *
 * Se saltea sola sin propiedades. **Solo contra la copia local** con los datos inventados de la spec (fichas con DNI 99000601 a
 * 99000608 del médico de prueba, filas de otro médico, sin consulta, a favor, saldada, asignación y ficha inactivas), nunca contra
 * producción. Los tokens se crean en el turnos local y se borran al terminar; los datos se quitan por id. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaDeudoresE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
 *   -Psalud360.test.hc.odontologia.deudores=99000602:1300.50,99000608:700.00,99000601:700.00 \
 *   -Psalud360.test.hc.odontologia.deudores.no=99000603,99000604,99000605,99000606,99000607
 * ```
 */
class HcOdontologiaDeudoresE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val esperados = System.getProperty("salud360.test.hc.odontologia.deudores").orEmpty()
    private val noListados = System.getProperty("salud360.test.hc.odontologia.deudores.no").orEmpty()

    private class Almacen : AlmacenDeTexto {
        val datos = mutableMapOf<String, String>()
        override fun leer(clave: String) = datos[clave]
        override fun guardar(clave: String, valor: String) { datos[clave] = valor }
        override fun borrar(clave: String) { datos.remove(clave) }
    }

    @Test
    fun elListadoDeDeudoresEsElDeLaRegla() {
        if (url.isBlank() || token.isBlank() || esperados.isBlank()) {
            println("HcOdontologiaDeudoresE2ETest: sin -Psalud360.test.hc.odontologia / .token / .deudores, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-deudores-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-deudores-e2e-adjuntos", "").also { it.delete() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes)
                val repo = DeudoresRepository(
                    db, api, pacientes, DeudoresGuardados(Almacen(), url), ColaOdontologia(db), nombreHc = "Odontología",
                    traerConsultas = { p, m -> backend.traerConsultas(p, m) },
                )

                // RF-2: un pedido; RF-14, RF-15: orden, cantidad y total.
                repo.traer(medico, forzado = true)
                val estado = repo.estado(medico).first()
                assertNull(estado.motivo, "el pedido tiene que salir bien: ${estado.motivo?.texto}")
                val listado = assertNotNull(estado.listado)
                assertFalse(listado.incompleta)
                assertEquals(listado.deudores.size, listado.cantidad)
                assertEquals(listado.deudores.sumOf { it.saldo }, listado.total)
                assertEquals(listado.deudores.sortedWith(compareByDescending<com.salud360.core.data.odontologia.Deudor> { it.saldo }.thenBy { it.apellido }.thenBy { it.nombre }), listado.deudores)
                assertTrue(listado.deudores.all { it.saldo > 0 }, "RF-10: solo saldos mayores que 0")

                // Los inventados: los que deben figurar con su saldo, y los que no (a favor, saldado, sin consulta, inactivos).
                val porDni = listado.deudores.associateBy { it.dni }
                for ((dni, saldo) in esperados.split(',').map { it.trim().split(':') }.map { it[0] to it[1] }) {
                    assertEquals(centavosDeLaWeb(saldo), porDni[dni]?.saldo, "saldo del DNI $dni")
                }
                noListados.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { assertNull(porDni[it], "el DNI $it no debe figurar") }

                // RF-11, RF-36: el saldo de cada deudor es el de sus filas del médico en la historia.
                for (d in listado.deudores) {
                    val filas = api.historia(d.fichaId).trabajoRealizado
                    assertTrue(filas.all { it.delMedico != null }, "la web informa del_medico en cada fila")
                    val delMedico = filas.filter { it.delMedico == true }.sumOf { centavosDeLaWeb(it.debe)!! - centavosDeLaWeb(it.haber)!! }
                    assertEquals(d.saldo, delMedico, "ficha ${d.fichaId}")
                }

                // RF-30, RF-32: el deudor de más deuda, que no está en la app, se agrega y abre su última consulta; «De tus trabajos»
                // de su HC es el mismo número que el listado (DW-103-6).
                val primero = listado.deudores.first()
                val destino = assertIs<DestinoDeudor.Consulta>(repo.abrir(primero, medico))
                val hc = OdontologiaRepository(db, ArchivoStore(adjuntos.absolutePath), lecturaDeLaWeb = true)
                assertEquals(primero.saldo, hc.observarDeTusTrabajos(destino.pacienteId, medico).first()?.saldo)

                // Nada pendiente de envío.
                assertTrue(db.pacientesQueries.pacientesDirty().lista { it.id }.isEmpty())
                assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it.clave }.isEmpty())
                assertTrue(db.historiaClinicaQueries.consultasDirty().lista { it.id }.isEmpty())
                assertTrue(db.historiaClinicaQueries.registrosDirty().lista { it.id }.isEmpty())
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private companion object {
        const val ODO = OdontologiaRepository.ESPECIALIDAD
    }
}
