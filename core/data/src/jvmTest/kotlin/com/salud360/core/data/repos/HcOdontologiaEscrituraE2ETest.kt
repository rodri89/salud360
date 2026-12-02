package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.EXTRA_FICHA_COMPLETADA
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.odontologia.queHaceNuevaConsulta
import com.salud360.core.data.odontologia.fichaParaEnviar
import com.salud360.core.data.odontologia.TEXTO_FICHA_PENDIENTE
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
import com.salud360.core.data.odontologia.MOTIVO_SECCION_NO_HABILITADA
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.SECCIONES_ESCRITURA
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.esPropioOdontologia
import com.salud360.core.data.odontologia.odontogramaParaLaWeb
import com.salud360.core.data.odontologia.pendientesDelPaciente
import com.salud360.core.data.odontologia.remotoIdDeLaWeb
import com.salud360.core.data.sync.OdontologiaEnvio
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
 * reintenta con la misma clave sin duplicar (RF-33) y, con `.env`, una sección deshabilitada que deja el envío «En espera» hasta
 * que vuelve (RF-35).
 *
 * Se saltea sola sin propiedades: además de las de `HcOdontologiaE2ETest` pide `salud360.test.hc.odontologia.escritura=si`, para
 * que esas no escriban por error. **Solo contra la copia local** (turnos local + la API de odontología en el MAMP), nunca contra
 * producción. Antes: las cinco secciones en `SALUD360_SECCIONES_ESCRITURA` del `.env` de la API, el médico con su número de
 * turnos y la licencia vigente, un paciente de su cartera **sin alerta, plan ni trabajos** con el DNI de prueba (inventado) y
 * los tokens creados en el turnos local. Deja filas en la web (la consulta, la alerta, el odontograma cambiado y los envíos de
 * `salud360_envios`): se limpian por id (las que imprime al final) y por clave (`odo:e2e104…`) y se restaura el odontograma; ver
 * `memoria/odontologia.md`. Con `salud360.test.hc.odontologia.env` (la ruta del `.env` de la API local) el test cambia esa línea
 * un momento y la vuelve a dejar byte por byte. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaEscrituraE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
 *   -Psalud360.test.hc.odontologia.dni=<DNI inventado del paciente de prueba> \
 *   -Psalud360.test.hc.odontologia.escritura=si \
 *   -Psalud360.test.hc.odontologia.env=<ruta del .env de la API local>
 * ```
 */
class HcOdontologiaEscrituraE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val dni = System.getProperty("salud360.test.hc.odontologia.dni").orEmpty()
    private val escritura = System.getProperty("salud360.test.hc.odontologia.escritura").orEmpty()
    private val env = System.getProperty("salud360.test.hc.odontologia.env").orEmpty()
    private val dniNuevo = System.getProperty("salud360.test.hc.odontologia.dni.nuevo").orEmpty()
    private val dniCompletar = System.getProperty("salud360.test.hc.odontologia.dni.completar").orEmpty()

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
                assertEquals(SECCIONES_ESCRITURA, backend.seccionesQueEscriben.value, "SALUD360_SECCIONES_ESCRITURA tiene que tener las cinco")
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

                // ---------- RF-35: una sección deshabilitada deja el envío en espera hasta que vuelve ----------
                val pngId = IdsOdontologiaWeb.radiografia(delPng.id)
                if (env.isBlank()) {
                    println("HcOdontologiaEscrituraE2ETest: sin -Psalud360.test.hc.odontologia.env, no se prueba la sección deshabilitada.")
                    assertTrue(repo.eliminarRadiografia(pngId))
                    enviar()
                } else {
                    val archivoEnv = File(env)
                    val original = archivoEnv.readBytes()
                    try {
                        val sinRadiografias = String(original).lines().joinToString("\n") { linea ->
                            if (linea.startsWith("SALUD360_SECCIONES_ESCRITURA=")) "SALUD360_SECCIONES_ESCRITURA=" + SECCIONES_ESCRITURA.filter { it != "radiografias" }.joinToString(",") else linea
                        }
                        archivoEnv.writeText(sinRadiografias)
                        assertTrue(repo.eliminarRadiografia(pngId))
                        enviar()
                        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_SECCION_NO_HABILITADA, porPermiso = true), cola.envios(paciente).single().estado)
                        enviar()
                        assertEquals(1, pendientes(), "lo que espera un permiso no sale solo")
                    } finally {
                        archivoEnv.writeBytes(original)
                    }
                    // Al volver a abrir la HC (con permisos) sale.
                    enviar(conPermisos = true)
                    assertEquals(0, pendientes())
                }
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
                assertTrue(backend.seccionesQueEscriben.value.contains("alerta"), "SALUD360_SECCIONES_ESCRITURA tiene que tener alerta")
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
                val aviso = runCatching { backend.traerConsultas(paciente, medico, forzar = true) }.exceptionOrNull()
                assertEquals(TEXTO_FICHA_PENDIENTE, (aviso as? TobbException)?.message)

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

    private companion object {
        const val ODO = "odontologia"
    }
}
