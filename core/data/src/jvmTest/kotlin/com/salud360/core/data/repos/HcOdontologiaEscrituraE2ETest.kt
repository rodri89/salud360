package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.odontologia.queHaceNuevaConsulta
import com.salud360.core.data.odontologia.fichaParaEnviar
import com.salud360.core.data.odontologia.QueHaceNuevaConsulta
import com.salud360.core.data.odontologia.MotivoSinVinculo
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.OdontologiaEscrituraApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.network.hc.TrabajoEscritoDto
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.claveDeEnvio
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.ColaOdontologia
import com.salud360.core.data.odontologia.ColorCara
import com.salud360.core.data.odontologia.Cruz
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.EstadoPieza
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.SECCIONES_QUE_ESCRIBEN
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.esPropioOdontologia
import com.salud360.core.data.odontologia.odontogramaParaLaWeb
import com.salud360.core.data.odontologia.pendientesDelPaciente
import com.salud360.core.data.odontologia.remotoIdDeLaWeb
import com.salud360.core.data.odontologia.CAMPO_MEDICACION
import com.salud360.core.data.odontologia.CAMPO_PAGADO
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.CAMPO_TRATAMIENTO_MEDICO
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.CASILLAS_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.CASILLAS_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.CuotaEnPantalla
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.HistoriaParaEnviar
import com.salud360.core.data.odontologia.RespuestaTratamiento
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.camposDeCuotaNueva
import com.salud360.core.data.odontologia.datosDeCuota
import com.salud360.core.data.odontologia.formularioDeCuota
import com.salud360.core.data.odontologia.formularioDeLaFila
import com.salud360.core.data.odontologia.formularioVacio
import com.salud360.core.data.odontologia.historiaParaEnviar
import com.salud360.core.data.sync.OdontologiaEnvio
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.test.assertFalse
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 104 (T23): la escritura de la HC de odontología contra una API de odontología de verdad, por el mismo camino que la app
 * (repositorio → cola → motor real `OdontologiaEnvio` → API → lectura): crear una consulta, la alerta, el plan (alta, cambios de
 * cada campo, baja), el trabajo realizado (una fila con fecha anterior que reordena los saldos, edición y bajas), el odontograma
 * con un conflicto y «Enviar igual», una radiografía PNG y una ZIP (bytes inventados) con su baja, una respuesta perdida que se
 * reintenta con la misma clave sin duplicar (RF-33).
 *
 * Se saltea sola sin propiedades: además de las de `HcOdontologiaE2ETest` pide `salud360.test.hc.odontologia.escritura=si`, para
 * que esas no escriban por error. **Solo contra la copia local** (turnos local + la API de odontología en el MAMP), nunca contra
 * producción. Antes (sin nada que configurar en el `.env`: escriben las cinco secciones, RF-3): el médico con su número de
 * turnos y la licencia vigente, un paciente de su cartera **sin alerta, plan ni trabajos** con el DNI de prueba (inventado) y
 * los tokens creados en el turnos local. Deja filas en la web (la consulta, la alerta, el odontograma cambiado y los envíos de
 * `salud360_envios`): se limpian por id (las que imprime al final) y por clave (`odo:e2e104…`) y se restaura el odontograma; ver
 * `memoria/odontologia.md`. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaEscrituraE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
 *   -Psalud360.test.hc.odontologia.dni=<DNI inventado del paciente de prueba> \
 *   -Psalud360.test.hc.odontologia.escritura=si
 * ```
 */
class HcOdontologiaEscrituraE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val dni = System.getProperty("salud360.test.hc.odontologia.dni").orEmpty()
    private val escritura = System.getProperty("salud360.test.hc.odontologia.escritura").orEmpty()
    private val dniNuevo = System.getProperty("salud360.test.hc.odontologia.dni.nuevo").orEmpty()
    private val dniCompletar = System.getProperty("salud360.test.hc.odontologia.dni.completar").orEmpty()
    private val dniOrtodoncia = System.getProperty("salud360.test.hc.odontologia.dni.ortodoncia").orEmpty()
    private val dniOrtodonciaEscritura = System.getProperty("salud360.test.hc.odontologia.dni.ortodoncia.escritura").orEmpty()

    /** RF-33: la web aplica el alta y la respuesta se pierde una vez (como un corte de señal después de guardar). */
    private class PierdeUnaRespuesta(private val real: OdontologiaEscrituraApi) : OdontologiaEscrituraApi by real {
        var perder = false
        var perdidas = 0
        override suspend fun agregarTrabajo(
            clave: String, pacienteWebId: Long, fecha: LocalDate, trabajoRealizado: String, debe: String, haber: String, consultaWebId: Long,
        ): TrabajoEscritoDto {
            val r = real.agregarTrabajo(clave, pacienteWebId, fecha, trabajoRealizado, debe, haber, consultaWebId)
            if (perder) {
                perder = false
                perdidas++
                throw TobbException(0, "red", "respuesta perdida (simulada)")
            }
            return r
        }
    }

    @Test
    fun escribeCadaSeccionComoLaAppContraLaCopiaLocal() {
        if (url.isBlank() || token.isBlank() || dni.isBlank() || escritura != "si") {
            println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni / .escritura=si, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-escritura-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-escritura-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        val creados = mutableListOf<String>()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val hq = db.historiaClinicaQueries
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val cola = ColaOdontologia(db)
                val paciente = "p-e2e-odontologia-escritura"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dni, nombre = "Prueba", apellido = "E2E").toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val store = ArchivoStore(adjuntos.absolutePath)
                val api104 = PierdeUnaRespuesta(assertNotNull(backend.escritura))
                val motor = OdontologiaEnvio(db, cola, api104, fichaDe = { pacientes.fichaConocida(it, ODO) }, archivos = store, scope = ambito)
                val dispositivo = "e2e104${ahoraMillis()}"
                val repo = OdontologiaRepository(
                    db, store, lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) },
                    escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = dispositivo),
                )

                // RF-3: el perfil dice qué secciones escriben; para esta prueba, las cinco.
                backend.licenciaDelServidor()
                assertEquals(SECCIONES_QUE_ESCRIBEN, backend.seccionesQueEscriben.value, "escriben siempre las cinco y las de ortodoncia (RF-3, 108)")
                val perfil = api.perfil()
                val medico = TobbIds.medico(perfil.medicoIdTobb)
                val ficha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO)).fichaId
                backend.traerConsultas(paciente, medico, forzar = true)
                val antes = api.historia(ficha)
                assertNull(antes.alerta, "el paciente de prueba no tiene que tener alerta")
                assertTrue(antes.planTratamiento.isEmpty() && antes.trabajoRealizado.isEmpty(), "ni plan ni trabajos")

                suspend fun enviar(conPermisos: Boolean = false) = motor.enviar(paciente, conPermisos)
                suspend fun pendientes() = pendientesDelPaciente(cola.envios(paciente))
                suspend fun nadaDirty() {
                    assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                    assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })
                }

                // ---------- RF-10: la consulta, creada una sola vez ----------
                val propia = repo.nuevaConsulta(paciente, medico, hoy())
                enviar()
                assertEquals(0, pendientes())
                assertNull(hq.consultaPorId(propia.id).lista { it }.singleOrNull(), "la odp-c pasó a la de la web")
                val consulta = backend.traerConsultas(paciente, medico, forzar = true)
                    .filter { (remotoIdDeLaWeb(it.id) ?: 0) > (antes.consultas.maxOfOrNull { c -> c.id } ?: 0) }.single()
                val consultaWeb = remotoIdDeLaWeb(consulta.id)!!
                creados += "consulta $consultaWeb"

                // RF-33: la misma clave dos veces es la misma consulta.
                val claveRepetida = claveDeEnvio(dispositivo, "repetida", AccionOdontologia.CONSULTA_ALTA)
                val primera = api104.crearConsulta(claveRepetida, ficha)
                val segunda = api104.crearConsulta(claveRepetida, ficha)
                assertEquals(primera.id, segunda.id)
                creados += "consulta ${primera.id}"
                assertEquals(antes.consultas.size + 2, api.historia(ficha).consultas.size, "una por clave")

                // ---------- RF-20: la alerta ----------
                repo.guardarAlerta(paciente, consulta.id, AlertaMedica(true, "Alergia inventada E2E"))
                enviar()
                assertEquals(0, pendientes())
                val alertaWeb = assertNotNull(api.historia(ficha).alerta)
                assertEquals("si", alertaWeb.alerta)
                assertEquals("Alergia inventada E2E", alertaWeb.alertaDescripcion)
                assertEquals(consultaWeb, alertaWeb.consultaId)
                creados += "alerta ${alertaWeb.id}"

                // ---------- RF-22, RF-27, RF-42: el plan ----------
                val plan = repo.agregarTrabajoPlan(paciente, consulta.id, hoy(), "Plan inventado E2E")
                assertTrue(esPropioOdontologia(plan.id))
                enviar()
                val planWeb = api.historia(ficha).planTratamiento.single()
                creados += "plan ${planWeb.id}"
                val planId = IdsOdontologiaWeb.plan(planWeb.id)
                assertEquals(hoy().toString(), planWeb.fecha?.take(10))
                assertTrue(repo.marcarCompletado(planId, true))
                assertTrue(repo.cambiarFechaPlan(planId, hoy().minus(2, DateTimeUnit.DAY)))
                assertEquals(com.salud360.core.data.odontologia.ResultadoEdicion.ACTUALIZADO, repo.editarTextoPlan(planId, "Plan inventado E2E (editado)"))
                enviar()
                assertEquals(0, pendientes())
                val planCambiado = api.historia(ficha).planTratamiento.single()
                assertEquals(true, planCambiado.completado)
                assertEquals(hoy().minus(2, DateTimeUnit.DAY).toString(), planCambiado.fecha?.take(10))
                assertEquals("Plan inventado E2E (editado)", planCambiado.trabajoRealizar)
                assertTrue(repo.eliminarTrabajoPlan(planId))
                enviar()
                assertTrue(api.historia(ficha).planTratamiento.isEmpty(), "borrado físico en la web")

                // ---------- RF-23, RF-24, RF-24b, RF-25: el trabajo realizado y sus saldos ----------
                repo.agregarTrabajoRealizado(paciente, consulta.id, hoy(), "Trabajo A E2E", debe = 100_000, haber = 0)
                enviar()
                // RF-33: la web aplica B (fecha anterior) y la respuesta se pierde; el reintento, con la misma clave, no lo duplica.
                repo.agregarTrabajoRealizado(paciente, consulta.id, hoy().minus(30, DateTimeUnit.DAY), "Trabajo B E2E", debe = 50_025, haber = 0)
                api104.perder = true
                enviar()
                assertEquals(1, api104.perdidas)
                assertIs<EstadoEnvioOdontologia.EnEspera>(cola.envios(paciente).single().estado)
                enviar()
                assertEquals(0, pendientes())
                val trabajos = api.historia(ficha).trabajoRealizado
                assertEquals(2, trabajos.size, "la respuesta perdida no duplicó la fila")
                trabajos.forEach { creados += "trabajo ${it.id}" }
                val a = trabajos.single { it.trabajoRealizado == "Trabajo A E2E" }
                val b = trabajos.single { it.trabajoRealizado == "Trabajo B E2E" }
                assertEquals("500.25", b.saldo, "la de fecha anterior va primero")
                assertEquals("1500.25", a.saldo)
                fun saldosDeLaApp() = runBlocking { repo.trabajosRealizados(paciente).associate { it.trabajo.texto to it.saldo } }
                assertEquals(mapOf("Trabajo B E2E" to 50_025L, "Trabajo A E2E" to 150_025L), saldosDeLaApp(), "la app muestra los mismos saldos")
                val aId = IdsOdontologiaWeb.trabajo(a.id)
                assertEquals(
                    com.salud360.core.data.odontologia.ResultadoEdicion.ACTUALIZADO,
                    repo.editarTrabajoRealizado(aId, hoy(), "Trabajo A E2E (editado)", debe = 120_000, haber = 0, consultaId = consulta.id),
                )
                enviar()
                val aEditado = api.historia(ficha).trabajoRealizado.single { it.id == a.id }
                assertEquals("1200.00", aEditado.debe)
                assertEquals("1700.25", aEditado.saldo)
                assertTrue(repo.eliminarTrabajoRealizado(IdsOdontologiaWeb.trabajo(b.id)))
                enviar()
                assertEquals("1200.00", api.historia(ficha).trabajoRealizado.single().saldo, "la baja recalcula")
                assertEquals(mapOf("Trabajo A E2E (editado)" to 120_000L), saldosDeLaApp())
                assertTrue(repo.eliminarTrabajoRealizado(aId))
                enviar()
                assertTrue(api.historia(ficha).trabajoRealizado.isEmpty())

                // ---------- RF-21, RF-40: el odontograma con un conflicto y «Enviar igual» ----------
                val delaApp = OdontogramaPaciente(
                    piezas = mapOf(11 to EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.AZUL), cruz = Cruz.ROJA, casillero = "X", tilde = true)),
                    tiempoEstimado = "2 meses (E2E)", planTratamiento = "Plan del odontograma E2E",
                )
                repo.guardarOdontograma(paciente, consulta.id, delaApp)
                enviar()
                assertEquals(0, pendientes())
                assertEquals("2 meses (E2E)", api.historia(ficha).odontograma?.tiempoEstimado)
                // Otro dispositivo lo cambia en la web después de la última lectura de la app.
                delay(1_100)
                val (cuadrados, circulos) = odontogramaParaLaWeb(delaApp)
                val versionWeb = api.historia(ficha).odontograma?.version
                api104.guardarOdontograma(claveDeEnvio("${dispositivo}otro", IdsOdontologiaWeb.odontograma(ficha), AccionOdontologia.ODONTOGRAMA), ficha, cuadrados, circulos, "otro dispositivo", "otro", consultaWeb, versionWeb, forzar = false)
                repo.guardarOdontograma(paciente, consulta.id, delaApp.copy(tiempoEstimado = "3 meses (E2E)"))
                enviar()
                val enConflicto = cola.envios(paciente).single()
                assertIs<EstadoEnvioOdontologia.Conflicto>(enConflicto.estado, "La web tiene cambios más nuevos")
                assertEquals("otro dispositivo", api.historia(ficha).odontograma?.tiempoEstimado, "no pisó la web")
                motor.enviarIgual(paciente, enConflicto.clave)
                assertEquals(0, pendientes())
                assertEquals("3 meses (E2E)", api.historia(ficha).odontograma?.tiempoEstimado, "«Enviar igual» pisa la web")

                // ---------- RF-26, RF-27: radiografías PNG y ZIP ----------
                val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + "imagen inventada E2E".encodeToByteArray()
                val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + "zip inventado E2E".encodeToByteArray()
                repo.agregarRadiografia(paciente, consulta.id, "PNG E2E", "inventada", "e2e.png", png, hoy()).getOrThrow()
                repo.agregarRadiografia(paciente, consulta.id, "ZIP E2E", "", "e2e.zip", zip, hoy()).getOrThrow()
                enviar()
                assertEquals(0, pendientes())
                val radiografias = api.historia(ficha).radiografias
                assertEquals(setOf("e2e.png", "e2e.zip"), radiografias.map { it.nombreOriginal }.toSet())
                radiografias.forEach { creados += "radiografia ${it.id}" }
                val delPng = radiografias.single { it.nombreOriginal == "e2e.png" }
                assertTrue(delPng.esImagen)
                val bajado = assertIs<ArchivoTraido.Listo>(repo.archivoDeRadiografia(repo.radiografias(paciente).single { it.id == IdsOdontologiaWeb.radiografia(delPng.id) }))
                assertTrue(png.contentEquals(bajado.bytes), "la web guardó los mismos bytes")

                assertTrue(repo.eliminarRadiografia(IdsOdontologiaWeb.radiografia(delPng.id)))
                enviar()
                assertTrue(repo.eliminarRadiografia(IdsOdontologiaWeb.radiografia(radiografias.single { it.nombreOriginal == "e2e.zip" }.id)))
                enviar()
                assertEquals(0, pendientes())
                assertTrue(api.historia(ficha).radiografias.isEmpty(), "las dos borradas en la web, con su archivo")

                // RF-36: lo del dispositivo es lo de la web y no queda nada para el sync general.
                backend.traerConsultas(paciente, medico, forzar = true)
                assertTrue(repo.radiografias(paciente).isEmpty() && repo.plan(paciente).isEmpty() && repo.trabajosRealizados(paciente).isEmpty())
                assertEquals(AlertaMedica(true, "Alergia inventada E2E"), repo.alerta(paciente))
                assertEquals("3 meses (E2E)", repo.odontograma(paciente).tiempoEstimado)
                nadaDirty()
            }
        } finally {
            ambito.cancel()
            println("HcOdontologiaEscrituraE2ETest: creado en la web (limpiar por id): ${creados.joinToString()}")
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    /**
     * Spec 104 (T23c, RF-70 a RF-79): un paciente de la app sin ficha en la web (DNI inventado, `.dni.nuevo`): «Nueva consulta»
     * pone la ficha primera en la cola (una sola aunque se toque dos veces), la HC avisa que se crea, lo cargado espera, y el motor
     * crea la ficha asignada al médico, guarda el vínculo y después manda la consulta y la alerta. La misma clave dos veces es la
     * misma ficha. Deja la ficha, su asignación, las consultas, la alerta y los envíos: se limpian por id y por clave.
     */
    @Test
    fun creaLaFichaDelPacienteNuevoConNuevaConsulta() {
        if (url.isBlank() || token.isBlank() || dniNuevo.isBlank() || escritura != "si") {
            println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni.nuevo / .escritura=si, no se corre la ficha nueva.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-ficha-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-ficha-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        val creados = mutableListOf<String>()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val cola = ColaOdontologia(db)
                val paciente = "p-e2e-odontologia-ficha-nueva"
                db.pacientesQueries.upsertPaciente(
                    Paciente(id = paciente, dni = dniNuevo, nombre = "Prueba", apellido = "Ficha Nueva E2E", fechaNacimiento = LocalDate(1990, 5, 10)).toRow(ahoraMillis(), dirty = false),
                )
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val store = ArchivoStore(adjuntos.absolutePath)
                val api104 = assertNotNull(backend.escritura)
                val motor = OdontologiaEnvio(db, cola, api104, fichaDe = { pacientes.fichaConocida(it, ODO) }, archivos = store, scope = ambito)
                val dispositivo = "e2e104f${ahoraMillis()}"
                val repo = OdontologiaRepository(
                    db, store, lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) },
                    escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = dispositivo),
                )
                backend.licenciaDelServidor()
                assertEquals(SECCIONES_QUE_ESCRIBEN, backend.seccionesQueEscriben.value)
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val sinVincular = assertIs<VinculoPorDni.SinVincular>(pacientes.vinculoPorDni(paciente, ODO), "el DNI nuevo no tiene ficha")
                assertEquals(MotivoSinVinculo.SIN_FICHA, sinVincular.motivo)
                assertEquals(QueHaceNuevaConsulta.FICHA_Y_CONSULTA, queHaceNuevaConsulta(sinVincular, escribeAlguna = true))

                // RF-70, RF-76: la ficha primera, una sola aunque «Nueva consulta» se toque dos veces.
                val c1 = repo.nuevaConsulta(paciente, medico, hoy(), crearFicha = true)
                val c2 = repo.nuevaConsulta(paciente, medico, hoy(), crearFicha = true)
                assertEquals(1, cola.envios(paciente).count { it.accion == AccionOdontologia.FICHA })
                // RF-79: lo cargado se ve y espera; la HC avisa que la ficha se crea.
                repo.guardarAlerta(paciente, c1.id, AlertaMedica(true, "Alerta inventada de la ficha nueva E2E"))
                assertEquals(AlertaMedica(true, "Alerta inventada de la ficha nueva E2E"), repo.alerta(paciente))
                // RF-79b: sin aviso; la HC se ve vacía mientras la ficha está en camino.
                assertTrue(backend.traerConsultas(paciente, medico, forzar = true).isEmpty())

                // RF-77, RF-78: la ficha, después las consultas y la alerta; el vínculo queda guardado.
                motor.enviar(paciente)
                assertEquals(0, pendientesDelPaciente(cola.envios(paciente)))
                val ficha = assertNotNull(pacientes.fichaConocida(paciente, ODO), "el vínculo quedó guardado")
                creados += "ficha $ficha"
                assertEquals(VinculoPorDni.Vinculado(ficha), pacientes.vinculoPorDni(paciente, ODO))
                val historia = api.historia(ficha)
                assertEquals(2, historia.consultas.size, "las dos consultas")
                historia.consultas.forEach { creados += "consulta ${it.id}" }
                assertEquals("si", historia.alerta?.alerta)
                historia.alerta?.let { creados += "alerta ${it.id}" }
                assertTrue(listOf(c1.id, c2.id).none { id -> db.historiaClinicaQueries.consultaPorId(id).lista { it }.isNotEmpty() }, "las odp-c pasaron a las de la web")
                assertEquals(AlertaMedica(true, "Alerta inventada de la ficha nueva E2E"), repo.alerta(paciente), "la alerta, ahora de la ficha")
                val vinculo = db.pacientesQueries.extrasDePaciente(paciente, ODO).lista { it }.single { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }
                assertEquals(0L, vinculo.dirty)
                // RF-75b: crearla cuenta como completada.
                assertTrue(db.pacientesQueries.extrasDePaciente(paciente, ODO).lista { it.toModel() }.any { it.clave == EXTRA_FICHA_COMPLETADA })

                // RF-76: la misma clave dos veces es la misma ficha (y ya en la cartera, sin tocarla).
                val clave = claveDeEnvio(dispositivo, "repetida", AccionOdontologia.FICHA)
                val datos = fichaParaEnviar(db.pacientesQueries.pacientePorId(paciente).lista { it.toModel() }.single())
                val primera = api104.crearFicha(clave, datos)
                val segunda = api104.crearFicha(clave, datos)
                assertEquals(ficha to ficha, primera.id to segunda.id)
                assertTrue(db.historiaClinicaQueries.registrosDePacienteTodos(paciente, ODO).lista { it }.none { it.dirty != 0L })
            }
        } finally {
            ambito.cancel()
            println("HcOdontologiaEscrituraE2ETest (ficha nueva): creado en la web (limpiar por id): ${creados.joinToString()}")
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    /**
     * Spec 104 (T23d, RF-75, RF-75b): un paciente **ya vinculado** cuya ficha de la cartera tiene campos vacíos (`.dni.completar`,
     * DNI inventado): la primera «Nueva consulta» desde la app manda antes el completado (una vez, aunque se toque dos veces) y la
     * consulta no lo espera; la web completa solo los vacíos. Deja las consultas y los envíos; la ficha la prepara y restaura el
     * script de la prueba.
     */
    @Test
    fun completaLaFichaDelPacienteVinculadoUnaVez() {
        if (url.isBlank() || token.isBlank() || dniCompletar.isBlank() || escritura != "si") {
            println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni.completar / .escritura=si, no se corre el completado.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-completar-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-completar-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        val creados = mutableListOf<String>()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val cola = ColaOdontologia(db)
                val paciente = "p-e2e-odontologia-completar"
                db.pacientesQueries.upsertPaciente(
                    Paciente(id = paciente, dni = dniCompletar, nombre = "Otro Nombre", apellido = "Completar E2E", telefono = "2914000000", fechaNacimiento = LocalDate(1990, 5, 10)).toRow(ahoraMillis(), dirty = false),
                )
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val store = ArchivoStore(adjuntos.absolutePath)
                val motor = OdontologiaEnvio(db, cola, assertNotNull(backend.escritura), fichaDe = { pacientes.fichaConocida(it, ODO) }, archivos = store, scope = ambito)
                val repo = OdontologiaRepository(
                    db, store, lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) },
                    escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = "e2e104d${ahoraMillis()}"),
                )
                backend.licenciaDelServidor()
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val ficha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "la ficha de prueba está en la cartera").fichaId
                val antes = api.buscarPorDni(dniCompletar).single { it.id == ficha }

                repo.nuevaConsulta(paciente, medico, hoy())
                repo.nuevaConsulta(paciente, medico, hoy())
                assertEquals(
                    listOf(AccionOdontologia.COMPLETAR_FICHA, AccionOdontologia.CONSULTA_ALTA, AccionOdontologia.CONSULTA_ALTA),
                    cola.envios(paciente).map { it.accion }, "una sola vez, antes de la consulta",
                )
                motor.enviar(paciente)
                assertEquals(0, pendientesDelPaciente(cola.envios(paciente)))
                api.historia(ficha).consultas.forEach { creados += "consulta ${it.id}" }
                val despues = api.buscarPorDni(dniCompletar).single { it.id == ficha }
                assertEquals(antes.nombre, despues.nombre, "no pisa lo cargado")
                assertEquals("2914000000", despues.telefono, "completa el vacío")
                assertTrue(db.pacientesQueries.extrasDePaciente(paciente, ODO).lista { it }.single { it.clave == EXTRA_FICHA_COMPLETADA }.dirty == 0L)
                repo.nuevaConsulta(paciente, medico, hoy())
                assertTrue(cola.envios(paciente).none { it.accion == AccionOdontologia.COMPLETAR_FICHA }, "las siguientes no lo repiten")
            }
        } finally {
            ambito.cancel()
            println("HcOdontologiaEscrituraE2ETest (completar): consultas de la ficha de prueba (limpiar por id): ${creados.joinToString()}")
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    /**
     * Spec 105 (T9; RF-7, RF-8, RF-23, RF-6): desde una consulta de **ortodoncia** listada (tipo 1, del médico), las cinco secciones
     * de la 104 por el mismo camino que la app (repositorio → cola → motor real → API): alerta, plan (alta y baja), trabajo realizado
     * (alta con su saldo, edición y baja), odontograma y una radiografía PNG inventada (alta y baja), todas con esa consulta de
     * referencia; después, «Nueva consulta» sigue creando una de odontología general (tipo 5) y la escritura no tocó el bloque
     * `ortodoncia`. RF-9 (servidor sin la 105 T2) no se prueba acá: queda en `OdontologiaEnvioTest`.
     *
     * Se saltea sola sin `.dni.ortodoncia` y `.escritura=si`. **Solo contra la copia local**: el paciente del escenario de
     * `HcOdontologiaE2ETest.leeLaOrtodonciaComoLaApp` (con una consulta tipo 1 del médico en curso, **sin alerta, odontograma,
     * plan, trabajos ni radiografías**). Deja en la web la alerta, el odontograma, la consulta nueva y los envíos (clave
     * `odo:e2e105…`): se limpian con el SQL de ese KDoc (por paciente, id y clave), que también vuelve los `AUTO_INCREMENT`.
     *
     * ```
     * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaEscrituraE2ETest.escribeDesdeUnaConsultaDeOrtodoncia*' \
     *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
     *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
     *   -Psalud360.test.hc.odontologia.dni.ortodoncia=<DNI inventado> -Psalud360.test.hc.odontologia.escritura=si
     * ```
     */
    @Test
    fun escribeDesdeUnaConsultaDeOrtodoncia() {
        if (url.isBlank() || token.isBlank() || dniOrtodoncia.isBlank() || escritura != "si") {
            println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni.ortodoncia / .escritura=si, no se corre la ortodoncia.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-ortodoncia-escritura-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-ortodoncia-escritura-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        val creados = mutableListOf<String>()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val hq = db.historiaClinicaQueries
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val cola = ColaOdontologia(db)
                val paciente = "p-e2e-odontologia-ortodoncia-escritura"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dniOrtodoncia, nombre = "Prueba", apellido = "Ortodoncia E2E").toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val store = ArchivoStore(adjuntos.absolutePath)
                val motor = OdontologiaEnvio(db, cola, assertNotNull(backend.escritura), fichaDe = { pacientes.fichaConocida(it, ODO) }, archivos = store, scope = ambito)
                val repo = OdontologiaRepository(
                    db, store, lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) },
                    escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = "e2e105${ahoraMillis()}"),
                )
                backend.licenciaDelServidor()
                assertEquals(SECCIONES_QUE_ESCRIBEN, backend.seccionesQueEscriben.value, "escriben las cinco y las de ortodoncia")
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val ficha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "el DNI de ortodoncia tiene una sola ficha").fichaId
                val consultas = backend.traerConsultas(paciente, medico, forzar = true)
                val antes = api.historia(ficha)
                assertNull(antes.alerta, "el paciente de prueba no tiene que tener alerta")
                assertNull(antes.odontograma, "ni odontograma")
                assertTrue(antes.planTratamiento.isEmpty() && antes.trabajoRealizado.isEmpty() && antes.radiografias.isEmpty(), "ni plan, trabajos ni radiografías")
                val bloqueAntes = assertNotNull(antes.ortodoncia, "la copia local tiene que tener la 105")

                // RF-23: la consulta de ortodoncia en curso, listada y marcada en la app.
                val ortoWeb = assertNotNull(antes.consultas.firstOrNull { it.tipo == 1 && it.estado == "en_curso" }, "una consulta de ortodoncia en curso del médico").id
                val orto = consultas.single { it.id == IdsOdontologiaWeb.consulta(ortoWeb) }
                assertTrue(orto.id in backend.consultasDeOrtodoncia(paciente))

                suspend fun enviar() {
                    motor.enviar(paciente)
                    assertEquals(0, pendientesDelPaciente(cola.envios(paciente)), "todo confirmado: ${cola.envios(paciente).map { it.accion to it.estado }}")
                }

                // RF-7: las cinco secciones con la consulta de ortodoncia de referencia.
                repo.guardarAlerta(paciente, orto.id, AlertaMedica(true, "Alergia inventada E2E 105"))
                val plan = repo.agregarTrabajoPlan(paciente, orto.id, hoy(), "Plan inventado E2E 105")
                assertTrue(esPropioOdontologia(plan.id))
                repo.agregarTrabajoRealizado(paciente, orto.id, hoy(), "Trabajo inventado E2E 105", debe = 100_050, haber = 20_000)
                repo.guardarOdontograma(
                    paciente, orto.id,
                    OdontogramaPaciente(piezas = mapOf(21 to EstadoPieza(caras = mapOf(Cara.SUPERIOR to ColorCara.AZUL))), tiempoEstimado = "1 mes (E2E 105)"),
                )
                val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + "imagen inventada E2E 105".encodeToByteArray()
                repo.agregarRadiografia(paciente, orto.id, "PNG E2E 105", "inventada", "e2e105.png", png, hoy()).getOrThrow()
                enviar()
                val escrita = api.historia(ficha)
                val alerta = assertNotNull(escrita.alerta).also { creados += "alerta ${it.id}" }
                val planWeb = escrita.planTratamiento.single().also { creados += "plan ${it.id}" }
                val trabajo = escrita.trabajoRealizado.single().also { creados += "trabajo ${it.id}" }
                val odontograma = assertNotNull(escrita.odontograma)
                val radiografia = escrita.radiografias.single().also { creados += "radiografia ${it.id}" }
                assertEquals(
                    List(5) { ortoWeb },
                    listOf(alerta.consultaId, planWeb.consultaId, trabajo.consultaId, odontograma.consultaId, radiografia.consultaId),
                    "las cinco con la consulta de ortodoncia de referencia",
                )
                assertEquals("si" to "Alergia inventada E2E 105", alerta.alerta to alerta.alertaDescripcion)
                assertEquals("800.50", trabajo.saldo, "el saldo como desde una de odontología general")
                assertEquals("1 mes (E2E 105)", odontograma.tiempoEstimado)
                val bajado = assertIs<ArchivoTraido.Listo>(repo.archivoDeRadiografia(repo.radiografias(paciente).single { it.id == IdsOdontologiaWeb.radiografia(radiografia.id) }))
                assertTrue(png.contentEquals(bajado.bytes), "la web guardó los mismos bytes")

                // La edición del trabajo y las bajas, también desde la consulta de ortodoncia.
                val trabajoId = IdsOdontologiaWeb.trabajo(trabajo.id)
                assertEquals(
                    com.salud360.core.data.odontologia.ResultadoEdicion.ACTUALIZADO,
                    repo.editarTrabajoRealizado(trabajoId, hoy(), "Trabajo inventado E2E 105 (editado)", debe = 100_050, haber = 50_000, consultaId = orto.id),
                )
                enviar()
                val editado = api.historia(ficha).trabajoRealizado.single()
                assertEquals(ortoWeb to "500.50", editado.consultaId to editado.saldo)
                assertTrue(repo.eliminarTrabajoPlan(IdsOdontologiaWeb.plan(planWeb.id)))
                assertTrue(repo.eliminarTrabajoRealizado(trabajoId))
                assertTrue(repo.eliminarRadiografia(IdsOdontologiaWeb.radiografia(radiografia.id)))
                enviar()
                val sinFilas = api.historia(ficha)
                assertTrue(sinFilas.planTratamiento.isEmpty() && sinFilas.trabajoRealizado.isEmpty() && sinFilas.radiografias.isEmpty(), "borrados en la web")

                // RF-8: «Nueva consulta» sigue creando una de odontología general, sin la marca de ortodoncia.
                repo.nuevaConsulta(paciente, medico, hoy())
                enviar()
                val conNueva = api.historia(ficha)
                val nueva = conNueva.consultas.single { c -> antes.consultas.none { it.id == c.id } }.also { creados += "consulta ${it.id}" }
                assertEquals(5, nueva.tipo)
                backend.traerConsultas(paciente, medico, forzar = true)
                assertTrue(IdsOdontologiaWeb.consulta(nueva.id) !in backend.consultasDeOrtodoncia(paciente))
                assertTrue(orto.id in backend.consultasDeOrtodoncia(paciente))

                // RF-6: la escritura no tocó el bloque de ortodoncia; en el dispositivo, nada pendiente.
                assertEquals(bloqueAntes, conNueva.ortodoncia)
                assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })
            }
        } finally {
            ambito.cancel()
            println("HcOdontologiaEscrituraE2ETest (ortodoncia): creado en la web (limpiar por paciente/id): ${creados.joinToString()}")
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    /**
     * Spec 108 (A8; RF-10 a RF-28, RF-42): Historia médica, Examen clínico, Examen intrabucal y Plan de pagos por el mismo camino
     * que la app (repositorio → cola → motor real → API → lectura): la historia sin SI ni NO queda como borrador sin enviar; con SI
     * pisa la fila de **menor id** y pasa la referencia; lo que otro dispositivo vacía en la web se vacía en la app al releer y el
     * siguiente envío no lo reescribe (RF-16b); guardar sin cambios no manda (RF-15); el examen clínico sin cargar se crea con
     * todo en «no» (RF-14, RF-17) y el intrabucal se pisa entero; cuotas: alta, «Generar» (las que había, intactas), cambio de
     * solo la descripción de una negativa (el valor no viaja, RF-21b), cambio de una pagada (RF-24), «Pagado», la misma clave dos
     * veces = una cuota (RF-42), cuota borrada en la web con un cambio de la app («Esa cuota ya no existe en la web», RF-28; al
     * descartar y al releer deja de verse, sin la marca «Ya no figura», descartada antes o no) y sin él («Ya no figura en la web»,
     * RF-28c), bajas desde la app (RF-28b); saldos sin tocar (RF-29b) y ninguna consulta nueva (RF-5). RF-44 (API sin la 108) y la licencia vencida no se prueban acá: quedan en `OdontologiaEnvioTest` y en el curl de S4.
     *
     * Se saltea sola sin `.dni.ortodoncia.escritura` y `.escritura=si`. **Solo contra la copia local** con la 108 (S1–S3) y datos
     * inventados; antes guardar `users` 2 y 3, `medico_licencias` 1 y los `AUTO_INCREMENT` para restaurarlos tal cual; si las
     * tablas `salud360_perfil*` y `salud360_cargas` están vacías, vaciarlas al final (el primer pedido del médico dispara la
     * asignación automática de la 106):
     * ```
     * -- Preparar (hc_odontologia, ids 9908xx; médico de prueba = users.id 3):
     * update users set medico_id_tobb=<médico de turnos del token> where id=3;
     * update medico_licencias set activo=1, fecha_expiracion_licencia='2027-12-31' where id=1;
     * insert into pacientes (id,nombre,apellido,dni,activo,…) values (990801,'Prueba','Escritura Ortodoncia E2E',99010881,1,…);
     * insert into medico_pacientes (id,medico_user_id,paciente_id,activo) values (990801,3,990801,1);
     * insert into consultas (id,paciente_id,medico_id,tipo_consulta,activo,…) values (990811,990801,3,1,2,…),(990812,990801,3,5,1,…);  -- activo 2 = en curso
     * insert into medical_histories (id,consulta_id,paciente_id,tratamiento_medico,comentario_historia_medica,check1..check8,…)
     *   values (990821,990812,990801,'Si','Medicación vieja inventada',1,0,0,0,0,0,0,0,…),(990822,990811,990801,'no','fila más nueva',0,…);
     * insert into examen_intrabucals (id,paciente_id,consulta_id,encias_normal,higiene_regular,<las demás casillas en 0>,…)
     *   values (990831,990801,990812,1,1,…);                                        -- sin examen_clinicos: «sin cargar»
     * insert into plan_pagos (id,paciente_id,consulta_id,cuota,valor,descripcion,extra,fecha,pagado,…) values
     *   (990841,990801,null,'Cuota vieja negativa E2E',-250.50,null,'extra viejo','2026-10-01',0,…),
     *   (990842,990801,990812,'Cuota pagada E2E',1000.00,'pagada','', '2026-10-15',1,…),
     *   (990843,990801,990812,'Cuota con cambio E2E',10.00,'','','2026-11-01',0,…),
     *   (990844,990801,990812,'Cuota que borra la web E2E',20.00,'','','2026-11-15',0,…),
     *   (990840,990801,990812,'Cuota con cambio al releer E2E',30.00,'','','2026-11-20',0,…);
     * insert into plan_tratamiento_pagos (id,paciente_id,consulta_id,fecha,trabajo_realizado,debe,haber,saldo,…)
     *   values (990851,990801,990812,'2026-10-01','trabajo inventado',100.00,0.00,0.00,…);  -- saldo mal a propósito
     * -- Limpiar (por paciente, id y clave; después volver los AUTO_INCREMENT, users 2/3, licencia 1 y los perfiles):
     * delete from medical_histories where paciente_id=990801; delete from examen_clinicos where paciente_id=990801;
     * delete from examen_intrabucals where paciente_id=990801; delete from plan_pagos where paciente_id=990801;
     * delete from plan_tratamiento_pagos where paciente_id=990801; delete from salud360_envios where clave like 'odo:e2e108%';
     * delete from consultas where paciente_id=990801; delete from medico_pacientes where id=990801; delete from pacientes where id=990801;
     * ```
     * ```
     * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaEscrituraE2ETest.escribeLasSeccionesDeOrtodoncia*' \
     *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
     *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
     *   -Psalud360.test.hc.odontologia.dni.ortodoncia.escritura=<DNI inventado> -Psalud360.test.hc.odontologia.escritura=si
     * ```
     */
    @Test
    fun escribeLasSeccionesDeOrtodonciaComoLaApp() {
        if (url.isBlank() || token.isBlank() || dniOrtodonciaEscritura.isBlank() || escritura != "si") {
            println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni.ortodoncia.escritura / .escritura=si, no se corre la 108.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-108-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-108-e2e-adjuntos", "").also { it.delete() }
        val ambito = CoroutineScope(SupervisorJob())
        val creados = mutableListOf<String>()
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val hq = db.historiaClinicaQueries
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val cola = ColaOdontologia(db)
                val paciente = "p-e2e-odontologia-108"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dniOrtodonciaEscritura, nombre = "Prueba", apellido = "Escritura Ortodoncia E2E").toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes, cola)
                val store = ArchivoStore(adjuntos.absolutePath)
                val api108 = assertNotNull(backend.escritura)
                val motor = OdontologiaEnvio(db, cola, api108, fichaDe = { pacientes.fichaConocida(it, ODO) }, archivos = store, scope = ambito)
                val dispositivo = "e2e108${ahoraMillis()}"
                val otro = "${dispositivo}otro"
                val repo = OdontologiaRepository(
                    db, store, lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) },
                    escritura = EscrituraDelRepositorio(cola, escribe = backend::escribe, dispositivo = dispositivo),
                )
                backend.licenciaDelServidor()
                assertEquals(SECCIONES_QUE_ESCRIBEN, backend.seccionesQueEscriben.value, "escriben las cinco y las de ortodoncia")
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val ficha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "el DNI de la 108 tiene una sola ficha").fichaId
                suspend fun releer() = backend.traerConsultas(paciente, medico, forzar = true)
                releer()
                val antes = api.historia(ficha)
                val bloqueAntes = assertNotNull(antes.ortodoncia, "la copia local tiene que tener la 105")
                val ortoWeb = assertNotNull(antes.consultas.firstOrNull { it.tipo == 1 && it.estado == "en_curso" }, "una consulta de ortodoncia en curso").id
                val generalWeb = assertNotNull(antes.consultas.firstOrNull { it.tipo == 5 }, "una consulta de odontología general").id
                val orto = IdsOdontologiaWeb.consulta(ortoWeb)
                val general = IdsOdontologiaWeb.consulta(generalWeb)

                fun JsonObject.texto(k: String) = this[k]?.jsonPrimitive?.content
                fun JsonObject.marcadas(casillas: List<String>) = casillas.filter { this[it]?.jsonPrimitive?.boolean == true }.toSet()
                fun JsonObject.referencia() = this["consulta_id"]?.jsonPrimitive?.longOrNull
                fun JsonObject.sinCargar() = this["sin_cargar"]?.jsonPrimitive?.boolean == true
                suspend fun bloque() = assertNotNull(api.historia(ficha).ortodoncia)
                suspend fun ortodoncia() = repo.observarOrtodoncia(paciente).first()
                suspend fun pendientes() = pendientesDelPaciente(cola.envios(paciente))
                suspend fun enviar() {
                    motor.enviar(paciente)
                    assertEquals(0, pendientes(), "todo confirmado: ${cola.envios(paciente).map { it.accion to it.estado }}")
                }
                suspend fun cuota(id: String) = assertNotNull(ortodoncia().cuotas.singleOrNull { it.id == id && it.activo }, "la cuota $id en la app")

                assertFalse(bloqueAntes.historiaMedica.sinCargar(), "el escenario trae historia médica")
                assertTrue(bloqueAntes.examenClinico.sinCargar(), "y el examen clínico sin cargar")
                assertFalse(bloqueAntes.examenIntrabucal.sinCargar(), "y el examen intrabucal cargado")
                assertEquals(5, bloqueAntes.planPagos.size, "y cinco cuotas")
                val saldosAntes = antes.trabajoRealizado.map { it.id to it.saldo }

                // ---------- RF-11, RF-11b: la historia sin SI ni NO (la web tiene «Si») queda como borrador y no sale ----------
                val historiaId = IdsOdontologiaWeb.historiaMedica(ficha)
                val formWeb = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, assertNotNull(ortodoncia().historiaMedica).campos)
                assertEquals(RespuestaTratamiento.NINGUNA, formWeb.tratamiento, "«Si» no es «si»: se abre sin opción (105 RF-32b)")
                assertIs<HistoriaParaEnviar.Borrador>(repo.guardarHistoriaMedica(paciente, orto, formWeb.copy(marcadas = formWeb.marcadas + "check2")))
                assertEquals(0, pendientes(), "el borrador no es un envío")
                assertNotNull(ortodoncia().borradorHistoria)
                repo.descartarBorradorHistoriaMedica(paciente)
                assertNull(ortodoncia().borradorHistoria)
                assertEquals(bloqueAntes.historiaMedica, bloque().historiaMedica, "la web, igual")

                // ---------- RF-10, RF-13: con SI sale entera, pisa la de menor id y la referencia pasa a la de ortodoncia ----------
                val historia1 = formWeb.copy(tratamiento = RespuestaTratamiento.SI, marcadas = setOf("check2", "check8"), medicacion = "Medicación inventada E2E 108")
                assertIs<HistoriaParaEnviar.Envio>(repo.guardarHistoriaMedica(paciente, orto, historia1))
                enviar()
                val hm1 = bloque().historiaMedica
                assertEquals(bloqueAntes.historiaMedica["id"], hm1["id"], "la fila de menor id")
                assertEquals("si" to "Medicación inventada E2E 108", hm1.texto(CAMPO_TRATAMIENTO_MEDICO) to hm1.texto(CAMPO_MEDICACION))
                assertEquals(setOf("check2", "check8"), hm1.marcadas(CASILLAS_HISTORIA_MEDICA))
                assertEquals(ortoWeb, hm1.referencia())
                creados += "medical_histories ${hm1["id"]}"
                val enLaApp = assertNotNull(ortodoncia().historiaMedica)
                assertEquals(historiaId to "si", enLaApp.id to enLaApp.campos[CAMPO_TRATAMIENTO_MEDICO], "la app muestra lo devuelto (RF-16)")

                // ---------- RF-13, RF-16b: otro dispositivo la pisa con la medicación vacía; la app la vacía al releer ----------
                val vacia = assertIs<HistoriaParaEnviar.Envio>(historiaParaEnviar(FormularioDeUnaFila(tratamiento = RespuestaTratamiento.NO))).datos
                api108.guardarSeccionDeUnaFila(claveDeEnvio(otro, historiaId, AccionOdontologia.HISTORIA_MEDICA), SeccionDeUnaFila.HISTORIA_MEDICA, ficha, vacia, generalWeb)
                releer()
                val releida = assertNotNull(ortodoncia().historiaMedica)
                assertEquals("no" to "", releida.campos[CAMPO_TRATAMIENTO_MEDICO] to releida.campos[CAMPO_MEDICACION], "gana lo último; el vacío de la web, vacío")
                val historia2 = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, releida.campos).copy(marcadas = setOf("check5"))
                assertIs<HistoriaParaEnviar.Envio>(repo.guardarHistoriaMedica(paciente, orto, historia2))
                enviar()
                val hm2 = bloque().historiaMedica
                assertEquals("no" to "", hm2.texto(CAMPO_TRATAMIENTO_MEDICO) to hm2.texto(CAMPO_MEDICACION), "no reescribió la medicación vieja")
                assertEquals(setOf("check5"), hm2.marcadas(CASILLAS_HISTORIA_MEDICA))
                assertEquals(ortoWeb, hm2.referencia())

                // RF-15: guardar lo mismo no manda nada.
                repo.guardarHistoriaMedica(paciente, orto, historia2)
                assertEquals(0, pendientes(), "sin cambios no hay envío")

                // ---------- RF-12, RF-14, RF-17: el examen clínico sin cargar se crea entero, todo en «no» ----------
                // (La API lo acepta así; desde la A10 la pantalla solo lo guarda con un cambio del médico, RF-17b.)
                assertNull(ortodoncia().examenClinico)
                repo.guardarExamen(paciente, general, SeccionDeUnaFila.EXAMEN_CLINICO, formularioVacio(SeccionDeUnaFila.EXAMEN_CLINICO))
                enviar()
                val ec = bloque().examenClinico
                assertFalse(ec.sinCargar(), "la web la creó")
                assertEquals(emptySet(), ec.marcadas(CASILLAS_EXAMEN_CLINICO), "todo en «no»")
                assertEquals(generalWeb, ec.referencia())
                creados += "examen_clinicos ${ec["id"]}"
                assertEquals(IdsOdontologiaWeb.examenClinico(ficha), ortodoncia().examenClinico?.id)

                // ---------- RF-12, RF-13: el examen intrabucal se pisa entero (lo que tenía y no se marca, en «no») ----------
                val intrabucal = assertNotNull(ortodoncia().examenIntrabucal)
                val formIntrabucal = formularioDeLaFila(SeccionDeUnaFila.EXAMEN_INTRABUCAL, intrabucal.campos)
                assertTrue(formIntrabucal.marcadas.isNotEmpty(), "el escenario trae casillas marcadas")
                val marcadasIntrabucal = setOf(CASILLAS_EXAMEN_INTRABUCAL.first(), CASILLAS_EXAMEN_INTRABUCAL.last()) - formIntrabucal.marcadas
                repo.guardarExamen(paciente, orto, SeccionDeUnaFila.EXAMEN_INTRABUCAL, formIntrabucal.copy(marcadas = marcadasIntrabucal))
                enviar()
                val ei = bloque().examenIntrabucal
                assertEquals(bloqueAntes.examenIntrabucal["id"], ei["id"])
                assertEquals(marcadasIntrabucal, ei.marcadas(CASILLAS_EXAMEN_INTRABUCAL))
                assertEquals(ortoWeb, ei.referencia())

                // ---------- RF-20, RF-21, RF-26: agregar una cuota (valor con coma) ----------
                val previas = bloqueAntes.planPagos.map { it.id }.toSet()
                val nuevaLocal = repo.agregarCuota(paciente, orto, CuotaEnPantalla("Cuota adicional E2E", "1500,5", "Desc E2E 108", "", hoy(), false))
                assertTrue(esPropioOdontologia(nuevaLocal))
                enviar()
                val agregada = bloque().planPagos.single { it.id !in previas }.also { creados += "plan_pagos ${it.id}" }
                assertEquals(
                    listOf("Cuota adicional E2E", "1500.50", "Desc E2E 108", hoy().toString(), "false", "$ortoWeb"),
                    listOf(agregada.cuota, agregada.valor, agregada.descripcion, agregada.fecha?.take(10), "${agregada.pagado}", "${agregada.consultaId}"),
                )
                assertTrue(ortodoncia().cuotas.none { it.id == nuevaLocal && it.activo }, "la odp- pasó a la de la web")
                cuota(IdsOdontologiaWeb.cuota(agregada.id))

                // ---------- RF-22, RF-23: generar 2 iniciales y 3 mensuales; las que había quedan intactas ----------
                assertEquals(5, repo.generarCuotas(paciente, orto, "2", "1000", "3", "2500,25", hoy()).size)
                enviar()
                val trasGenerar = bloque().planPagos
                val generadas = trasGenerar.filter { it.id !in previas && it.id != agregada.id }.sortedBy { it.id }
                generadas.forEach { creados += "plan_pagos ${it.id}" }
                assertEquals(
                    listOf("Cuota inicial 1" to "1000.00", "Cuota inicial 2" to "1000.00", "Cuota mensual 1" to "2500.25", "Cuota mensual 2" to "2500.25", "Cuota mensual 3" to "2500.25"),
                    generadas.map { it.cuota to it.valor },
                )
                assertTrue(generadas.all { it.consultaId == ortoWeb && !it.pagado && it.fecha?.take(10) == hoy().toString() })
                assertEquals((bloqueAntes.planPagos + agregada).associateBy { it.id }, trasGenerar.filter { it.id in previas || it.id == agregada.id }.associateBy { it.id }, "no tocó las demás")

                // ---------- RF-21b, RF-24, RF-25: cambios de solo lo tocado ----------
                val negativa = bloqueAntes.planPagos.single { it.valor.startsWith("-") }
                val pagada = bloqueAntes.planPagos.single { it.pagado }
                val negativaId = IdsOdontologiaWeb.cuota(negativa.id)
                val pagadaId = IdsOdontologiaWeb.cuota(pagada.id)
                val formNegativa = formularioDeCuota(assertNotNull(datosDeCuota(cuota(negativaId))))
                assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarCuota(negativaId, formNegativa.copy(descripcion = "Desc cambiada E2E 108"), general))
                val formPagada = formularioDeCuota(assertNotNull(datosDeCuota(cuota(pagadaId))))
                assertEquals(ResultadoEdicion.ACTUALIZADO, repo.editarCuota(pagadaId, formPagada.copy(cuota = "Cuota pagada (editada) E2E", valor = "1200"), orto))
                assertEquals(ResultadoEdicion.ACTUALIZADO, repo.marcarCuotaPagada(IdsOdontologiaWeb.cuota(agregada.id), true, orto))
                enviar()
                val trasEditar = bloque().planPagos.associateBy { it.id }
                val negativaWeb = trasEditar.getValue(negativa.id)
                assertEquals(negativa.copy(descripcion = "Desc cambiada E2E 108", consultaId = generalWeb), negativaWeb.copy(updatedAt = negativa.updatedAt), "solo la descripción y la referencia; el valor negativo intacto")
                val pagadaWeb = trasEditar.getValue(pagada.id)
                assertEquals(pagada.copy(cuota = "Cuota pagada (editada) E2E", valor = "1200.00", consultaId = ortoWeb), pagadaWeb.copy(updatedAt = pagada.updatedAt), "sigue pagada")
                assertEquals(agregada.copy(pagado = true), trasEditar.getValue(agregada.id).copy(updatedAt = agregada.updatedAt))

                // ---------- RF-42: la misma clave dos veces es la misma cuota ----------
                val claveRepetida = claveDeEnvio(otro, "repetida", AccionOdontologia.CUOTA_ALTA)
                val campos = camposDeCuotaNueva(CuotaEnPantalla("Cuota repetida E2E", "10", "", "", hoy(), false))
                val r1 = api108.agregarCuota(claveRepetida, ficha, campos, ortoWeb)
                val r2 = api108.agregarCuota(claveRepetida, ficha, campos, ortoWeb)
                creados += "plan_pagos ${r1.id}"
                assertEquals(r1.id, r2.id)
                assertEquals(1, bloque().planPagos.count { it.cuota == "Cuota repetida E2E" })
                releer()

                // ---------- RF-28: otro dispositivo borra una cuota y la app la cambia después ----------
                suspend fun cambioDeUnaCuotaQueLaWebBorro(texto: String): Pair<String, EnvioOdontologia> {
                    val borrada = bloqueAntes.planPagos.single { it.cuota == texto }
                    val id = IdsOdontologiaWeb.cuota(borrada.id)
                    api108.borrarCuota(claveDeEnvio(otro, id, AccionOdontologia.CUOTA_BAJA), borrada.id)
                    assertEquals(ResultadoEdicion.ACTUALIZADO, repo.marcarCuotaPagada(id, true, orto))
                    motor.enviar(paciente)
                    val rechazado = cola.envios(paciente).single { it.estado != EstadoEnvioOdontologia.Descartado }
                    assertEquals(id, rechazado.datoId)
                    val estado = assertIs<EstadoEnvioOdontologia.Rechazado>(rechazado.estado)
                    assertTrue(estado.yaNoExiste && "Esa cuota ya no existe en la web" in estado.motivo, "motivo: ${estado.motivo}")
                    assertTrue(cuota(id).campos[CAMPO_PAGADO] == "1", "mientras, se ve lo del dispositivo")
                    return id to rechazado
                }
                // «Descartar»: deja de verse enseguida y la relectura no la vuelve a mostrar.
                val (conCambioId, rechazado) = cambioDeUnaCuotaQueLaWebBorro("Cuota con cambio E2E")
                motor.descartar(paciente, rechazado.clave)
                assertEquals(0, pendientes())
                assertTrue(ortodoncia().cuotas.none { it.id == conCambioId && it.activo }, "al descartar deja de verse")
                releer()
                assertTrue(ortodoncia().cuotas.none { it.id == conCambioId && it.activo }, "ni al releer")
                assertFalse(ortodoncia().ausencias.fila(conCambioId), "y sin la marca «Ya no figura»")
                // Releer sin descartar: inactiva, sin la marca «Ya no figura» y el envío deja de estar pendiente.
                val (alReleerId, _) = cambioDeUnaCuotaQueLaWebBorro("Cuota con cambio al releer E2E")
                releer()
                assertEquals(0, pendientes())
                assertTrue(ortodoncia().cuotas.none { it.id == alReleerId && it.activo }, "al releer deja de verse")
                assertFalse(ortodoncia().ausencias.fila(alReleerId), "sin la marca «Ya no figura»")

                // ---------- RF-28c: la web borra otra sin que la app tenga un envío ----------
                val borradaEnLaWeb = bloqueAntes.planPagos.single { it.cuota == "Cuota que borra la web E2E" }
                api108.borrarCuota(claveDeEnvio(otro, IdsOdontologiaWeb.cuota(borradaEnLaWeb.id), AccionOdontologia.CUOTA_BAJA), borradaEnLaWeb.id)
                releer()
                assertTrue(ortodoncia().ausencias.fila(IdsOdontologiaWeb.cuota(borradaEnLaWeb.id)), "«Ya no figura en la web»")

                // ---------- RF-27, RF-28b: bajas desde la app ----------
                val repetidaId = IdsOdontologiaWeb.cuota(r1.id)
                val generadaId = IdsOdontologiaWeb.cuota(generadas.last().id)
                assertTrue(repo.eliminarCuota(repetidaId))
                assertTrue(repo.eliminarCuota(generadaId))
                enviar()
                val finales = bloque().planPagos.map { it.id }.toSet()
                assertTrue(r1.id !in finales && generadas.last().id !in finales, "borradas en la web")
                releer()
                val trasBajas = ortodoncia()
                assertTrue(listOf(repetidaId, generadaId).none { id -> trasBajas.ausencias.fila(id) || trasBajas.cuotas.any { it.id == id && it.activo } }, "sin marca y fuera del plan")

                // ---------- RF-29b, RF-5: saldos intactos, ninguna consulta nueva; en el dispositivo, nada pendiente ----------
                val despues = api.historia(ficha)
                assertEquals(saldosAntes, despues.trabajoRealizado.map { it.id to it.saldo }, "el plan de pagos no recalcula saldos")
                assertEquals(antes.consultas.map { it.id }.toSet(), despues.consultas.map { it.id }.toSet())
                assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })
            }
        } finally {
            ambito.cancel()
            println("HcOdontologiaEscrituraE2ETest (108): creado en la web (limpiar por paciente/id/clave): ${creados.joinToString()}")
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private companion object {
        const val ODO = "odontologia"
    }
}
