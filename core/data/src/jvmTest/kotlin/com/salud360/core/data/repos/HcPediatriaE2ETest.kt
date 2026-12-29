package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.HcConsulta
import com.salud360.core.data.network.hc.HcRegistroRemoto
import com.salud360.core.data.sync.HcApiSync
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.ExamenFisico
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.SeccionValor
import com.salud360.core.data.pediatria.CambioDeCampo
import com.salud360.core.data.pediatria.CamposPediatria
import com.salud360.core.data.pediatria.EstadoCasilla
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.pacientes.Paciente
import io.ktor.http.HttpMethod
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * La prueba que importa: lo que el médico carga en el dispositivo tiene que aparecer en la base de
 * pediatría, la misma que lee la web.
 *
 * Recorre el camino completo del lado de la app —base local con filas sucias, [HcApiSync],
 * [HcPediatriaBackend] y el cliente HTTP— contra una API de pediatría de verdad. Lo único que queda
 * afuera es la pantalla.
 *
 * Necesita una API levantada y un token de turnosonlinebb, así que **se saltea sola** si no se los
 * pasan. Para correrla contra el MAMP:
 *
 * ```
 * ./gradlew :core:data:jvmTest \
 *   -Psalud360.test.hc.pediatria=http://localhost:8888/HCPediatria/public_html/pediatria/HCDPediatria/public/index.php \
 *   -Psalud360.test.hc.token=<token en claro de tobb.salud360_tokens> \
 *   -Psalud360.test.hc.paciente=tobb-p24726
 * ```
 *
 * El paciente tiene que ser uno de la cartera del médico dueño del token. La consulta que crea la
 * prueba se borra al final (baja lógica, como en la web), salvo que haya caído sobre una que ya
 * existía: `consultas/abrir` reutiliza la consulta abierta del médico y nunca se borra una ajena.
 */
class HcPediatriaE2ETest {

    private val url = System.getProperty("salud360.test.hc.pediatria").orEmpty()
    private val token = System.getProperty("salud360.test.hc.token").orEmpty()

    @Test
    fun loQueSeEscribeEnElDispositivoLlegaAPediatria() {
        if (url.isBlank() || token.isBlank()) {
            println("HcPediatriaE2ETest: sin -Psalud360.test.hc.pediatria / .token, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-e2e", ".db").also { it.delete() }
        runBlocking {
            val db = createDatabase(DriverFactory(archivo.absolutePath))
            val api = HcApiClient(url, "pediatria").also { it.token = token }
            val backend = HcPediatriaBackend(db, api)
            val adjuntos = File(archivo.absolutePath + "-adjuntos")
            val sync = HcApiSync(db, mapOf("pediatria" to backend), ArchivoStore(adjuntos.absolutePath))
            val hq = db.historiaClinicaQueries
            val ahora = ahoraMillis()
            val consultaId = "e2e-$ahora"
            // Las listas y los antecedentes son del paciente y sobreviven a la consulta, así que cada
            // corrida marca lo suyo: si no, dos corridas dejan filas idénticas imposibles de distinguir.
            val registros = registros(consultaId, pacienteId)
            var remotoId = ""
            // `consultas/abrir` reutiliza la consulta abierta que el médico ya tenga de ese tipo (evita
            // duplicados cuando la app reintenta sin señal). Por eso se anota qué consultas existían
            // antes: si la prueba cayó sobre una de ellas, no se borra nada que no haya creado.
            var previas = emptySet<Long>()

            try {
                // --- lo que deja la pantalla: todo en el dispositivo y marcado como pendiente ---
                db.pacientesQueries.upsertPaciente(paciente().toRow(ahora))
                hq.upsertConsulta(
                    Consulta(
                        id = consultaId, pacienteId = pacienteId, medicoId = "tobb-m1", especialidad = "pediatria",
                        tipo = "control", fecha = hoy(), estado = EstadoConsulta.ABIERTA, edadMostrar = EDAD,
                    ).toRow(ahora),
                )
                TEXTOS.forEach { (seccion, texto) ->
                    hq.upsertSeccionValor(SeccionValor(consultaId, seccion, "texto", texto).toRow(ahora))
                }
                FORMULARIOS.forEach { (seccion, campos) ->
                    campos.forEach { (campo, valor) ->
                        hq.upsertSeccionValor(SeccionValor(consultaId, seccion, campo, valor).toRow(ahora))
                    }
                }
                // Spec 011: los antecedentes ya no viajan como secciones; los prueba `losAntecedentesLleganComoEnLaWeb`.
                // Las listas: varias filas por sección, cada una con su id local.
                registros.forEach { r -> hq.upsertRegistro(r.toRow(ahora)) }
                hq.upsertExamenFisico(ExamenFisico(consultaId, peso = PESO, talla = TALLA, nota = NOTA_EXAMEN).toRow(ahora))
                // Dos adjuntos, que son los dos caminos: uno cuelga de la consulta y el otro de una
                // fila de una lista, que del otro lado recién existe después de enviar los registros.
                val store = ArchivoStore(adjuntos.absolutePath)
                for (a in adjuntosDePrueba(consultaId, pacienteId)) {
                    val bytes = imagenPng()
                    hq.upsertArchivo(a.copy(rutaLocal = store.guardar(a.id, a.nombre, bytes), tamanioBytes = bytes.size.toLong()).toRow(ahora))
                }

                val pacienteRemoto = backend.resolverPaciente(pacienteId)
                assertTrue(pacienteRemoto != null, "no se pudo resolver el paciente en pediatría")
                previas = idsDeConsultas(api, pacienteRemoto)

                // --- lo que hace el motor de envío ---
                sync.empujarTodo()
                var faltan = pendientes(hq, consultaId, pacienteId)
                val hasta = ahoraMillis() + 60_000
                while (faltan.isNotEmpty() && ahoraMillis() < hasta) {
                    delay(200)
                    faltan = pendientes(hq, consultaId, pacienteId)
                }
                assertTrue(faltan.isEmpty(), "quedó sin enviar: ${faltan.joinToString()}")
                remotoId = hq.consultaPorId(consultaId).uno { it.remoto_id }.orEmpty()
                assertTrue(remotoId.isNotBlank(), "la consulta no se creó en pediatría")

                // --- lo que ve la web: se relee de la API, que lee las tablas de pediatría ---
                val r = api.get("consultas/$remotoId")
                val secciones = api.leerOpcional(SECCIONES, r, "secciones").orEmpty()
                TEXTOS.forEach { (seccion, texto) ->
                    assertEquals(texto, secciones[seccion]?.get("texto"), "la sección '$seccion' no llegó a pediatría")
                }
                FORMULARIOS.forEach { (seccion, campos) ->
                    campos.forEach { (campo, valor) ->
                        assertEquals(valor, secciones[seccion]?.get(campo), "el campo '$seccion.$campo' no llegó a pediatría")
                    }
                }
                val remotos = api.leerOpcional(ListSerializer(HcRegistroRemoto.serializer()), r, "registros").orEmpty()
                registros.forEach { esperado ->
                    val remoto = remotos.firstOrNull { it.tipo == esperado.tipo && it.campos == esperado.campos }
                    assertTrue(remoto != null, "el registro '${esperado.tipo}' no llegó a pediatría")
                    assertEquals(esperado.fecha?.toString(), remoto.fecha, "la fecha del registro '${esperado.tipo}' no coincide")
                    // El id que devolvió la API quedó anotado: sin eso, el próximo envío lo duplicaría.
                    val local = hq.registroPorId(esperado.id).uno { it.remoto_id }
                    assertEquals(remoto.id, local, "no se guardó el id de pediatría del registro '${esperado.tipo}'")
                }

                val examen = api.leerOpcional(CAMPOS, r, "examen_fisico").orEmpty()
                assertEquals(PESO, examen["peso"], "el peso no llegó a pediatría")
                assertEquals(TALLA, examen["talla"], "la talla no llegó a pediatría")
                assertEquals(NOTA_EXAMEN, examen["nota"], "la nota del examen no llegó a pediatría")

                // Los adjuntos: que estén en la galería de la consulta y que el archivo se pueda bajar.
                val fotos = api.leerOpcional(FOTOS, api.get("consultas/$remotoId/fotos"), "fotos").orEmpty()
                for (a in adjuntosDePrueba(consultaId, pacienteId)) {
                    val remoto = hq.archivoPorId(a.id).uno { it.remoto_id }.orEmpty()
                    assertTrue(remoto.isNotBlank(), "no se guardó el id de pediatría del adjunto '${a.nombre}'")
                    val enLaGaleria = fotos.firstOrNull { it["id"]?.jsonPrimitive?.content == remoto }
                    assertTrue(enLaGaleria != null, "el adjunto '${a.nombre}' no llegó a la galería de pediatría")
                    val tipo = enLaGaleria["tipo"]?.jsonPrimitive?.content.orEmpty()
                    val bajado = api.descargar("fotos/$tipo/$remoto/archivo", mapOf("consulta_id" to remotoId))
                    assertTrue(bajado.isNotEmpty(), "el adjunto '${a.nombre}' quedó vacío en el servidor")
                }
            } finally {
                // Se relee de la base y no de la variable: si la prueba se cortó antes de llegar a
                // asignarla, la consulta ya existe del otro lado y hay que borrarla igual.
                remotoId = hq.consultaPorId(consultaId).uno { it.remoto_id }.orEmpty()
                // Las listas no cuelgan de la consulta: hay que darlas de baja aparte. De paso, es la
                // única prueba del camino de borrado.
                val aBorrar = registros.mapNotNull { r ->
                    hq.registroPorId(r.id).uno { it.remoto_id }?.takeIf { it.isNotBlank() }?.let { r.copy(remotoId = it, activo = false) }
                }
                // Los adjuntos tampoco se van con la consulta: se dan de baja uno por uno. De paso, es
                // la única prueba del camino de borrado de archivos.
                if (remotoId.isNotBlank()) {
                    for (a in adjuntosDePrueba(consultaId, pacienteId)) {
                        val remoto = hq.archivoPorId(a.id).uno { it.remoto_id }.orEmpty()
                        if (remoto.isNotBlank()) runCatching { backend.borrarArchivo(remotoId, a.copy(remotoId = remoto)) }
                    }
                }
                if (aBorrar.isNotEmpty() && remotoId.isNotBlank()) {
                    runCatching { backend.enviarRegistros(remotoId, aBorrar) }
                }
                if (remotoId.isNotBlank() && remotoId.toLongOrNull() !in previas) {
                    runCatching { api.pedir(HttpMethod.Delete, "consultas/$remotoId") }
                } else if (remotoId.isNotBlank()) {
                    println("HcPediatriaE2ETest: la consulta $remotoId ya existía (reutilizada); no se borra.")
                }
                archivo.delete()
                adjuntos.deleteRecursively()
            }
        }
    }

    /**
     * Spec 011 (T16; RF-6, RF-7, RF-10, RF-29, RF-37): los antecedentes de pediatría como en la web, de punta a punta del lado de la
     * app —[HcRepository] (lo que hace la pantalla: «Nuevo ítem», casillas, nota, internación), [HcApiSync] y [HcPediatriaBackend]—
     * contra la API de pediatría **de la copia local apuntada a la base descartable `hc_pediatrica_t011`** con los datos sintéticos de
     * `database/salud360_t011/cargar.sql` y `cargar_http.sql` (paciente 900002, consulta cerrada 900204, médico 900900).
     *
     * Se saltea sin propiedades y **se niega a correr** si la URL no es local o falta `salud360.test.hc.pediatria.t011=1`: escribe.
     * ```
     * DB_DATABASE=hc_pediatrica_t011 php artisan serve --host=127.0.0.1 --port=8765   # en el repo de pediatría
     * ./gradlew :core:data:jvmTest --rerun --tests '*HcPediatriaE2ETest.losAntecedentes*' \
     *   -Psalud360.test.hc.pediatria=http://127.0.0.1:8765 -Psalud360.test.hc.token=<token de cargar_http.sql> \
     *   -Psalud360.test.hc.pediatria.t011=1
     * ```
     * Limpieza: `sh database/salud360_t011/limpiar.sh <cnf>` (borra el rango 900000–900999 de la base descartable, que es donde la
     * API escribe la consulta, el ítem, la ficha y la internación de la corrida).
     */
    @Test
    fun losAntecedentesLleganComoEnLaWeb() {
        if (url.isBlank() || token.isBlank() || System.getProperty("salud360.test.hc.pediatria.t011") != "1") {
            println("HcPediatriaE2ETest.losAntecedentes: sin -Psalud360.test.hc.pediatria / .token / .pediatria.t011=1, no se corre.")
            return
        }
        val host = java.net.URI(url).host.orEmpty()
        check(host == "127.0.0.1" || host == "localhost") { "solo contra la copia local con la base descartable, no contra $host" }
        val archivo = File.createTempFile("salud360-e2e-ant", ".db").also { it.delete() }
        runBlocking {
            val db = createDatabase(DriverFactory(archivo.absolutePath))
            val api = HcApiClient(url, "pediatria").also { it.token = token }
            val backend = HcPediatriaBackend(db, api)
            val repo = HcRepository(db, mapOf("pediatria" to backend))
            val sync = HcApiSync(db, mapOf("pediatria" to backend))
            val hq = db.historiaClinicaQueries
            val fq = db.fichasAntecedentesQueries
            val ahora = ahoraMillis()
            val pacienteLocal = "e2e-p-900002"
            val medico = "tobb-m900900"
            val consultaId = "e2e-ant-$ahora"
            try {
                // El paciente sintético, ya vinculado con su ficha de pediatría (como queda después de abrirlo una vez).
                db.pacientesQueries.upsertPaciente(Paciente(pacienteLocal, dni = "99011002", nombre = "Prueba", apellido = "T011 Numeración Rota").toRow(ahora, dirty = false))
                db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteLocal, "pediatria", HcPediatriaBackend.EXTRA_HC_PACIENTE_ID, "900002").toRow(ahora, dirty = false))
                // La ficha vigente de familiares de partida, escrita como lo haría otra consulta (la 900204, cerrada y propia).
                api.put("consultas/900204/antecedentes", """{"familiares":{"campos":{"hta":{"estado":"si","detalle":"Abuela e2e"}},"nota":{"texto":"Nota vigente e2e"}}}""")

                // --- la consulta nueva se crea en pediatría y se lee (versión, ítems y vigente) ---
                hq.upsertConsulta(Consulta(consultaId, pacienteLocal, medico, "pediatria", "control", hoy(), EstadoConsulta.ABIERTA).toRow(ahora))
                sync.enviarYa(consultaId)
                var c = hq.consultaPorId(consultaId).uno { it.toModel() }!!
                assertTrue(c.remotoId.isNotBlank(), "la consulta no se creó en pediatría")
                repo.traerConsultaRemota(c)
                assertEquals(VersionServidor.ACTUALIZADO, repo.versionDeAntecedentes("pediatria"))
                val leidas = repo.observarFichasAntecedentes(pacienteLocal, "pediatria").first()
                assertEquals(4, leidas.count { it.categoria == FichaAntecedente.PERSONALES }, "los cuatro ítems de la web")
                val vigente = leidas.single { it.rol == FichaAntecedente.ROL_VIGENTE }
                assertEquals("Nota vigente e2e", vigente.campos[CamposPediatria.NOTA]?.texto, "RF-6")

                // --- lo que hace la pantalla: solo en el dispositivo ---
                val item = repo.crearItem(c, medico)!!
                assertEquals(5, item.numero, "provisorio: la cuenta de la web (4) + 1")
                assertTrue(item.provisorio)
                assertTrue(repo.guardarCampoItem(c, medico, CamposPediatria.ENFERMEDAD_ACTUAL, CambioDeCampo.Texto("Bronquiolitis e2e")))
                assertTrue(repo.guardarCampoItem(c, medico, "alergias", CambioDeCampo.Estado(EstadoCasilla.SI)))
                assertTrue(repo.guardarCampoItem(c, medico, "alergias", CambioDeCampo.Detalle("Penicilina e2e")))
                assertTrue(repo.guardarCampoItem(c, medico, "qx", CambioDeCampo.Estado(EstadoCasilla.NO)))
                assertTrue(repo.guardarCampoItem(c, medico, CamposPediatria.INTERNACIONES, CambioDeCampo.Estado(EstadoCasilla.SI)))
                assertTrue(repo.guardarCampoFamiliares(c, medico, "asma", CambioDeCampo.Estado(EstadoCasilla.SI)))
                assertTrue(repo.guardarCampoFamiliares(c, medico, "asma", CambioDeCampo.Detalle("Madre e2e")))
                val internacion = RegistroClinico(
                    "$consultaId-int", pacienteLocal, null, "pediatria", "internacion", null,
                    mapOf("motivo" to "Neumonía e2e", "lugar" to "Hospital de prueba", "duracion" to "2 días", "indicacion_alta" to "",
                        HcPediatriaBackend.CAMPO_ITEM to item.id),
                )
                assertTrue(repo.guardarRegistro(internacion, enConsulta = consultaId))

                // --- el envío diferido ---
                sync.enviarYa(consultaId)
                assertEquals(emptyList(), fq.fichasDirty().lista { it.id }, "quedaron antecedentes sin enviar")
                assertEquals(emptyList(), hq.registrosDirty().lista { it.id }.filter { it == internacion.id }, "la internación no salió")

                // --- lo que ve la web ---
                c = hq.consultaPorId(consultaId).uno { it.toModel() }!!
                val r = api.get("consultas/${c.remotoId}")
                val bloque = r["antecedentes"]!!.jsonObject
                val delItem = bloque["personales"]!!.jsonArray.map { it.jsonObject }.single { it["de_esta_consulta"]?.jsonPrimitive?.booleanOrNull == true }
                val remotoItem = delItem["id"]!!.jsonPrimitive.content
                assertEquals(5, delItem["numero"]?.jsonPrimitive?.intOrNull, "RF-29: el número de la web (4 + 1)")
                val campos = delItem["campos"]!!.jsonObject
                assertEquals("Bronquiolitis e2e", texto(campos, CamposPediatria.ENFERMEDAD_ACTUAL, "texto"))
                assertEquals("si", texto(campos, "alergias", "estado"))
                assertEquals("Penicilina e2e", texto(campos, "alergias", "detalle"))
                assertEquals("no", texto(campos, "qx", "estado"))
                assertEquals("sin_cargar", texto(campos, "traumatismos", "estado"), "lo no cargado queda «sin cargar»")
                assertEquals("si", texto(campos, CamposPediatria.INTERNACIONES, "estado"), "RF-37")
                val remotos = api.leerOpcional(ListSerializer(HcRegistroRemoto.serializer()), r, "registros").orEmpty()
                val enLaWeb = remotos.single { it.tipo == "internacion" && it.campos["motivo"] == "Neumonía e2e" }
                assertEquals(remotoItem, enLaWeb.itemId, "RF-37: colgada del ítem de esta consulta")

                val ficha = bloque["familiares"]!!.jsonObject["vigente"]!!.jsonObject
                assertEquals(c.remotoId, ficha["consulta_id"]?.jsonPrimitive?.content, "la ficha de esta consulta pasa a ser la vigente")
                val fam = ficha["campos"]!!.jsonObject
                assertEquals("si", texto(fam, "asma", "estado"))
                assertEquals("Madre e2e", texto(fam, "asma", "detalle"))
                assertEquals("Abuela e2e", texto(fam, "hta", "detalle"), "RF-10: copia de la vigente")
                assertEquals("Nota vigente e2e", ficha["nota"]?.jsonObject?.get("texto")?.jsonPrimitive?.content, "RF-10: la nota también se copia")
                // La ficha de la otra consulta no se tocó.
                val otra = api.get("consultas/900204")["antecedentes"]!!.jsonObject["familiares"]!!.jsonObject["propia"]!!.jsonObject
                assertEquals("sin_cargar", texto(otra["campos"]!!.jsonObject, "asma", "estado"))

                // El dispositivo: el mismo ítem con el número definitivo, el id de la web y nada pendiente (RF-30).
                val local = fq.fichaPorId(item.id).uno { it.toModel() }!!
                assertEquals(remotoItem, local.remotoId)
                assertEquals(5, local.numero)
                assertTrue(!local.provisorio && local.tocados.isEmpty())

                // --- segunda vuelta: la nota (RF-7) ---
                assertTrue(repo.guardarCampoFamiliares(c, medico, CamposPediatria.NOTA, CambioDeCampo.Texto("Nota nueva e2e")))
                sync.enviarYa(consultaId)
                val ficha2 = api.get("consultas/${c.remotoId}")["antecedentes"]!!.jsonObject["familiares"]!!.jsonObject["vigente"]!!.jsonObject
                assertEquals("Nota nueva e2e", ficha2["nota"]?.jsonObject?.get("texto")?.jsonPrimitive?.content)
                assertEquals("Madre e2e", texto(ficha2["campos"]!!.jsonObject, "asma", "detalle"), "lo no tocado no se pisa")

                // Releer no deja nada pendiente ni duplica el ítem de la consulta (RF-32, RF-49).
                repo.traerConsultaRemota(c)
                assertEquals(emptyList(), fq.fichasDirty().lista { it.id })
                val itemsDeEsta = repo.observarFichasAntecedentes(pacienteLocal, "pediatria").first()
                    .filter { it.categoria == FichaAntecedente.PERSONALES && it.consultaId == consultaId }
                assertEquals(listOf(item.id), itemsDeEsta.map { it.id })
                assertNotNull(itemsDeEsta.single().remotoId.takeIf { it.isNotBlank() })
            } finally {
                archivo.delete()
            }
        }
    }

    /**
     * Spec 012 (T9; RF-1, RF-2, RF-6, RF-9, RF-11, RF-12, RF-16, RF-17, RF-23): el desarrollo madurativo de todo el paciente,
     * como lo junta la web, de punta a punta del lado de la app —[HcPediatriaBackend] (lectura del bloque y las edades),
     * `DesarrolloGuardado`, [HcRepository] y `armarDesarrolloDeLaConsulta` (lo que arma el ViewModel), un toque y el envío
     * diferido— contra la API de pediatría de la **copia local apuntada a la base descartable `hc_pediatrica_t011`** con el
     * catálogo (`catalogo_t012.sh`) y los datos de `cargar.sql`, `cargar_http.sql` y `cargar_t012.sql` (paciente 900020,
     * consulta abierta 900807 sin hitos, médico 900900).
     *
     * Se saltea sin propiedades y **se niega a correr** si la URL no es local o falta `salud360.test.hc.pediatria.t012=1`:
     * escribe un hito en la consulta 900807 de la descartable.
     * ```
     * DB_DATABASE=hc_pediatrica_t011 php artisan serve --host=127.0.0.1 --port=8765   # en el repo de pediatría
     * ./gradlew :core:data:jvmTest --rerun --tests '*HcPediatriaE2ETest.elDesarrollo*' \
     *   -Psalud360.test.hc.pediatria=http://127.0.0.1:8765 -Psalud360.test.hc.token=<token de cargar_http.sql> \
     *   -Psalud360.test.hc.pediatria.t012=1
     * ```
     * Limpieza: `sh database/salud360_t011/limpiar.sh <cnf>` (borra el rango 900000–900999 de la descartable).
     */
    @Test
    fun elDesarrolloDelPacienteLlegaComoEnLaWeb() {
        if (url.isBlank() || token.isBlank() || System.getProperty("salud360.test.hc.pediatria.t012") != "1") {
            println("HcPediatriaE2ETest.elDesarrollo: sin -Psalud360.test.hc.pediatria / .token / .pediatria.t012=1, no se corre.")
            return
        }
        val host = java.net.URI(url).host.orEmpty()
        check(host == "127.0.0.1" || host == "localhost") { "solo contra la copia local con la base descartable, no contra $host" }
        val archivo = File.createTempFile("salud360-e2e-desarrollo", ".db").also { it.delete() }
        runBlocking {
            val db = createDatabase(DriverFactory(archivo.absolutePath))
            val api = HcApiClient(url, "pediatria").also { it.token = token }
            val almacen = object : com.salud360.core.data.admin.AlmacenDeTexto {
                val valores = mutableMapOf<String, String>()
                override fun leer(clave: String) = valores[clave]
                override fun guardar(clave: String, valor: String) { valores[clave] = valor }
                override fun borrar(clave: String) { valores.remove(clave) }
            }
            val guardado = com.salud360.core.data.pediatria.DesarrolloGuardado(almacen, url)
            val backend = HcPediatriaBackend(db, api, desarrollo = guardado)
            val repo = HcRepository(db, mapOf("pediatria" to backend), desarrollo = guardado)
            val sync = HcApiSync(db, mapOf("pediatria" to backend))
            val hq = db.historiaClinicaQueries
            val ahora = ahoraMillis()
            val pacienteLocal = "e2e-p-900020"
            val ficha = 900020L
            val tramos = listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 12, 15, 18, 24)
            try {
                db.pacientesQueries.upsertPaciente(Paciente(pacienteLocal, dni = "99012020", nombre = "Prueba", apellido = "T012 Desarrollo").toRow(ahora, dirty = false))
                db.pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteLocal, "pediatria", HcPediatriaBackend.EXTRA_HC_PACIENTE_ID, ficha.toString()).toRow(ahora, dirty = false))

                // --- la lista de consultas (edades) y la lectura de la consulta abierta sin hitos ---
                val consultas = backend.traerConsultas(pacienteLocal, "tobb-m900900")
                val c = consultas.single { it.remotoId == "900807" }
                assertEquals(18, guardado.leer(ficha)?.edades?.get("900807"), "edad guardada de la consulta (RF-12)")
                repo.traerConsultaRemota(c)
                val r = guardado.leer(ficha)!!
                assertTrue(r.conBloque, "el bloque llegó (RF-1)")
                assertEquals(
                    mapOf("dm_70" to "0", "dm_71" to "1", "dm_75" to "0", "dm_93" to "1", "dm_105" to "0", "dm_107" to "1"),
                    r.valores.mapValues { it.value.valor }, "los esperados de cargar_t012.sql",
                )
                assertEquals("900804", r.valores["dm_105"]?.consultaRemota, "a igual día, la de id mayor (D8)")
                assertEquals(mapOf("900801" to 6, "900802" to 9, "900803" to 12, "900804" to 12, "900805" to 12), r.tramos)
                assertEquals(emptyList(), hq.seccionValoresDirty().lista { it.campo }, "lo leído no queda pendiente (RF-18)")

                // --- lo que ve el médico (lo que arma el ViewModel) ---
                fun armar(propios: Map<String, String>) = runBlocking {
                    com.salud360.core.data.pediatria.armarDesarrolloDeLaConsulta(
                        repo.observarEntradaDesarrollo(hq.consultaPorId(c.id).uno { it.toModel() }!!, "desarrollo").first(), propios,
                        com.salud360.core.data.pediatria.ConsultaQueSeMira(c.id, c.remotoId), null, tramos, repo.errorDeDesarrollo(c),
                    )
                }
                val antes = armar(emptyMap())
                assertEquals(com.salud360.core.data.pediatria.ValorDeHito("1", LocalDate(2026, 3, 20)), antes.valores["dm_93"], "heredado con su fecha (RF-6)")
                assertEquals(18, antes.tramoInicial, "sin hitos: por la edad guardada (RF-12)")
                assertEquals(null, antes.error)

                // --- el médico toca el heredado: queda «logrado» propio y sale por el envío diferido (RF-9, RF-23) ---
                val nuevo = com.salud360.core.data.pediatria.alTocar(antes.valores["dm_93"])
                assertEquals("1", nuevo)
                assertTrue(repo.guardarTramoPrimerToque(c, antes.tramoInicial))
                repo.guardarSeccion(c.id, "desarrollo", mapOf("dm_93" to nuevo))
                assertEquals(false, sync.enviarYa(c.id), "se envió sin quedar nada pendiente")

                // --- la web lo tiene en esta consulta: la próxima lectura lo trae como propio y con su tramo ---
                repo.traerConsultaRemota(c)
                val despues = guardado.leer(ficha)!!
                assertEquals("900807", despues.valores["dm_93"]?.consultaRemota, "la web ya lo cuenta en la consulta 900807")
                assertEquals(9, despues.tramos["900807"], "el tramo del hito 93 (RF-11)")
                val propios = hq.valoresDeSeccion(c.id, "desarrollo").lista { it.campo to it.valor }.toMap()
                val visto = armar(propios)
                assertTrue(visto.valores["dm_93"]!!.esPropio)
                assertEquals(9, visto.tramoInicial, "ahora abre en el tramo de su primer hito, el de la web (RF-11)")
            } finally {
                archivo.delete()
            }
        }
    }

    private fun texto(campos: JsonObject, clave: String, parte: String): String? =
        campos[clave]?.jsonObject?.get(parte)?.jsonPrimitive?.content

    /**
     * Una fila de cada lista, marcada con el id de la consulta de esta corrida. `internacion` no lleva
     * fecha porque del otro lado la tabla no tiene columna; `screening` es de las que se guardan sin
     * pasar por "de la consulta abierta".
     */
    private fun registros(consultaId: String, pacienteId: String): List<RegistroClinico> {
        fun registro(tipo: String, fecha: LocalDate?, campos: Map<String, String>) = RegistroClinico(
            "$consultaId-$tipo", pacienteId, consultaId, "pediatria", tipo, fecha, campos,
        )
        return listOf(
            registro("examen_complementario", LocalDate(2026, 9, 10), mapOf("solicito" to "Hemograma $consultaId", "respuesta" to "Normal")),
            registro("interconsulta", LocalDate(2026, 9, 12), mapOf("especialista" to "Oftalmología $consultaId", "solicito" to "Control de visión", "respuesta" to "")),
            registro("screening", LocalDate(2026, 9, 5), mapOf("evaluacion" to "M-CHAT $consultaId", "respuesta" to "Sin riesgo")),
            registro("internacion", null, mapOf("motivo" to "Bronquiolitis $consultaId", "lugar" to "Hospital Penna", "duracion" to "3 días", "indicacion_alta" to "Control en 48 h")),
        )
    }

    /**
     * Los dos adjuntos de la corrida, que son los dos caminos distintos: el que cuelga de la consulta
     * y el que cuelga de una fila de una lista, que del otro lado recién existe cuando se enviaron los
     * registros. Los ids son fijos para la corrida, así el sembrado y las comprobaciones hablan de lo
     * mismo.
     */
    private fun adjuntosDePrueba(consultaId: String, pacienteId: String) = listOf(
        Archivo(
            id = "$consultaId-foto", pacienteId = pacienteId, consultaId = consultaId,
            seccion = "fotos", nombre = "hc-$consultaId.png", mime = "image/png",
        ),
        Archivo(
            id = "$consultaId-foto-examen", pacienteId = pacienteId, consultaId = consultaId,
            registroId = "$consultaId-examen_complementario",
            seccion = "examenes_complementarios", nombre = "estudio-$consultaId.png", mime = "image/png",
        ),
    )

    /** Un PNG de verdad, chico: del otro lado lo abre una biblioteca de imágenes y no acepta cualquier cosa. */
    private fun imagenPng(): ByteArray {
        val img = BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 8) for (y in 0 until 8) img.setRGB(x, y, if ((x + y) % 2 == 0) 0xFFFFFF else 0x224466)
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }

    /** Qué le queda por enviar al motor, con nombre, para que un fallo diga qué se trabó. */
    private suspend fun pendientes(hq: com.salud360.core.database.HistoriaClinicaQueries, consultaId: String, pacienteId: String): List<String> {
        val out = mutableListOf<String>()
        if (hq.consultaPorId(consultaId).uno { it.remoto_id }.isNullOrBlank()) out += "la consulta no se creó"
        hq.seccionValoresDirty().lista { it }.filter { it.consulta_id == consultaId }
            .forEach { out += "sección ${it.seccion}.${it.campo}" }
        if (hq.examenesFisicosDirty().lista { it.consulta_id }.contains(consultaId)) out += "examen físico"
        hq.antecedentesDirty().lista { it }.filter { it.paciente_id == pacienteId }
            .forEach { out += "antecedente ${it.categoria}.${it.clave}" }
        hq.registrosDirty().lista { it }.filter { it.paciente_id == pacienteId }
            .forEach { out += "registro ${it.tipo} (${it.id})" }
        hq.archivosDirty().lista { it }.filter { it.paciente_id == pacienteId }
            .forEach { out += "adjunto ${it.nombre}" }
        if (hq.consultasDirty().lista { it.id }.contains(consultaId)) out += "estado de la consulta"
        return out
    }

    /** Consultas que el paciente ya tiene en pediatría, para no borrar ninguna que no haya creado la prueba. */
    private suspend fun idsDeConsultas(api: HcApiClient, pacienteRemoto: Long?): Set<Long> {
        val r = api.get("consultas", mapOf("paciente_id" to pacienteRemoto))
        return api.leerOpcional(ListSerializer(HcConsulta.serializer()), r, "consultas").orEmpty().map { it.id }.toSet()
    }

    /**
     * El paciente de prueba, como lo tendría la app después de importarlo de turnos. Pediatría lo
     * ubica por su vínculo con turnos (`tobb-p<n>`) o por documento; nunca pisa la ficha con vacíos.
     */
    private fun paciente() = Paciente(
        id = pacienteId,
        dni = propiedad("salud360.test.hc.dni", "42555111"),
        nombre = propiedad("salud360.test.hc.nombre", "MATEO"),
        apellido = propiedad("salud360.test.hc.apellido", "PRUEBA HC"),
    )

    private val pacienteId: String get() = propiedad("salud360.test.hc.paciente", "tobb-p24726")

    private fun propiedad(clave: String, porDefecto: String) =
        System.getProperty(clave).orEmpty().ifBlank { porDefecto }

    companion object {
        /** Una sección de texto de cada tabla que ya traduce la API: motivo, observaciones y conductas. */
        private val TEXTOS = mapOf(
            "motivo_consulta" to "Prueba e2e: control de salud",
            "observaciones" to "Prueba e2e: sin particularidades",
            "conductas" to "Prueba e2e: control en 3 meses",
        )
        /**
         * Un campo de cada forma de las secciones con tabla propia: casilla con detalle, texto,
         * número, opción de dos valores propios ("+" / "Normal") y sí/no con detalle.
         */
        private val FORMULARIOS = mapOf(
            "alimentacion" to mapOf(
                "pecho" to "1|a libre demanda",
                "leche_vaca" to "0|",
                "dieta_tipo" to "Variada, cuatro comidas",
                "dieta_comidas" to "4",
                "hierro" to "1|1 ml por día",
            ),
            "neonatales" to mapOf("nota" to "Prueba e2e: sin patología neonatal"),
            // Desarrollo madurativo: un campo por hito, con el mismo id que usa la web, más la
            // observación, que del otro lado es un hito más. Los ids son del tramo de 24 meses.
            "desarrollo" to mapOf(
                "dm_156" to "1",
                "dm_157" to "0",
                "observacion" to "Prueba e2e: acorde a la edad",
            ),
            // Las tres de la consulta prenatal, que del otro lado numeran al revés (1/2, el 0 es vacío).
            "prenatal_familia" to mapOf(
                "mama" to "Ana Prueba",
                "mama_edad" to "31",
                "hermanos" to "SI",
            ),
            "prenatal_embarazo" to mapOf(
                "obstetra" to "Dra. Prueba",
                "controles" to "6",
                "serologia1" to "+",
                "serologia1_detalle" to "toxoplasmosis",
                "ptog" to "P",
                "ptog_detalle" to "derivada a nutrición",
                "parto" to "Cesárea",
                "cesarea_detalle" to "programada",
            ),
            "prenatal_obstetricos" to mapOf(
                // Sin el 0: la columna nace en 0 y la web también escribe 0 cuando está vacío, así que
                // un cero cargado a mano no se distingue de "sin cargar" y vuelve vacío.
                "g" to "2",
                "p" to "1",
                "detalle" to "Prueba e2e: sin complicaciones",
            ),
            "perinatales" to mapOf(
                "embarazo" to "CONTROLADO",
                "controles" to "8",
                "patologias" to "SI|hipotiroidismo materno",
                "serologia1" to "-",
                "parto" to "CESÁREA",
                "peso" to "3.250",
                "fei" to "Normal",
                "oea" to "Presentes",
            ),
        )
        /**
         * Una fila de cada lista. `internacion` no lleva fecha porque del otro lado la tabla no tiene
         * columna; `screening` es de las que se guardan sin pasar por "de la consulta abierta".
         */
        private const val PESO = "15.4"
        private const val TALLA = "0.99"
        private const val NOTA_EXAMEN = "Prueba e2e: examen normal"
        private const val EDAD = "3 años, 5 meses y 8 días"

        private val CAMPOS = MapSerializer(String.serializer(), String.serializer())
        private val SECCIONES = MapSerializer(String.serializer(), CAMPOS)
        private val FOTOS = ListSerializer(JsonObject.serializer())
    }
}
