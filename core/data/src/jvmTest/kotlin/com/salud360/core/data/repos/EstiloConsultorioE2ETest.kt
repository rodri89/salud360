package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.consultorio.EstiloInformado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TEXTO_COLOR_INVALIDO
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.estiloInformadoDe
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.RespuestaDeBytes
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.PerfilMedico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T13): la capa de datos de la app contra un turnos de verdad, **solo la copia local** con la rama
 * `feature/consultorio-estilo-api` y **solo sobre un consultorio inventado** (`.consultorio`). Cubre lo verificable sin
 * pantalla de M1, M2, M3, M6 y M7. Se saltea solo si no recibe las propiedades:
 *
 * ```
 * ./gradlew :core:data:jvmTest --tests '*EstiloConsultorioE2ETest*' --rerun \
 *   "-Psalud360.test.turnos.estilo=http://localhost:8888/TurnosOnlineBB/TurnosImage/public/index.php" \
 *   "-Psalud360.test.turnos.estilo.token=<token de prueba del administrador>" \
 *   "-Psalud360.test.turnos.estilo.consultorio=16"
 * ```
 *
 * Deja el consultorio **inactivo**, con su estilo original y **otro** ícono (la API no puede volver a un archivo viejo):
 * los nombres de los íconos subidos salen en la salida del test, para borrarlos y volver `foto` y `updated_at` a mano. Nunca
 * correrlo contra producción.
 *
 * Spec 010, cambio del 2026-12-28 (T22): [editar_datos_y_alta_en_tres_pasos_contra_la_copia_local] necesita la rama
 * `feature/consultorio-editar-api` (con `PUT consultorios/{id}`) y el consultorio inventado **inactivo**. Además de lo de
 * arriba, crea **dos consultorios nuevos** («Prueba Spec010 Alta …»): sus ids salen en la salida, para borrarlos (y volver el
 * `AUTO_INCREMENT`) a mano. Los dos casos juntos pasan el límite de turnos (60 pedidos por minuto con el mismo token,
 * «Too Many Attempts»): correrlos de a uno (`--tests '*EstiloConsultorioE2ETest.estilo_icono*'` y
 * `'*EstiloConsultorioE2ETest.editar_datos*'`), con un minuto entre los dos.
 */
class EstiloConsultorioE2ETest {
    private val url = System.getProperty("salud360.test.turnos.estilo")
    private val token = System.getProperty("salud360.test.turnos.estilo.token")
    private val numero = System.getProperty("salud360.test.turnos.estilo.consultorio")?.toLongOrNull()

    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private fun imagen(ancho: Int, alto: Int, formato: String, color: Color): ByteArray {
        val tipo = if (formato == "jpg") BufferedImage.TYPE_INT_RGB else BufferedImage.TYPE_INT_ARGB
        val img = BufferedImage(ancho, alto, tipo)
        val g = img.createGraphics()
        g.color = color
        g.fillRect(0, 0, ancho, alto)
        g.color = Color.WHITE
        g.fillOval(ancho / 4, alto / 4, ancho / 2, alto / 2)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, formato, it) }.toByteArray()
    }

    private fun medidas(bytes: ByteArray): Pair<Int, Int> = ImageIO.read(bytes.inputStream()).let { it.width to it.height }

    private suspend fun Salud360Db.fila(id: String): Consultorio = turnosQueries.consultorioPorId(id).uno { it.toModel() }!!

    private suspend fun filaDeTurnos(c: TurnosOnlineClient, n: Long): JsonObject =
        (c.tobbGet("consultorios-admin")["consultorios"] as JsonArray).map { it as JsonObject }.first { (it["id"] as JsonPrimitive).content == "$n" }

    @Test
    fun estilo_icono_tema_y_login_contra_la_copia_local() = runBlocking {
        if (url.isNullOrBlank() || token.isNullOrBlank() || numero == null) return@runBlocking
        require(!url.contains("turnosonlinebb.com")) { "Nunca contra producción" }
        val n = numero
        val id = TobbIds.consultorio(n)
        val archivoDb = File.createTempFile("salud360-010-e2e", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivoDb.absolutePath))
        val carpeta = kotlin.io.path.createTempDirectory("salud360-010-e2e").toFile().also { it.deleteOnExit() }
        val archivos = ArchivoStore(carpeta.absolutePath)
        val cliente = TurnosOnlineClient(url).apply { token = this@EstiloConsultorioE2ETest.token }
        val estilos = EstiloDeConsultorios(db, cliente, archivos, Almacen(), url)
        val agenda = AgendaTurnosOnline(db, cliente, null, url, estilos)
        val subidos = mutableListOf<String>()

        // ---------- M1: el catálogo del administrador trae estilo e ícono; inactivo no se puede cambiar ----------
        agenda.traerConsultoriosAdmin()
        val inicial = db.fila(id)
        println("E2E 010 · inicial: activo=${inicial.activo} icono=${inicial.iconoVersion} estilo=${inicial.estiloEstado}")
        val original = assertIs<EstiloInformado.ConEstilo>(inicial.estiloGuardado(), "el consultorio inventado tiene estilo propio").valores
        assertTrue(original.tipoDeLetra != null && listOf(original.primario, original.secundario, original.terciario, original.titulo, original.subtitulo).all { it != null })
        estilos.refrescarIconosDelPanel(listOf(id))
        val conIcono = db.fila(id)
        assertEquals(Consultorio.ICONO_GUARDADO, conIcono.iconoEstado, "RF-4c: el ícono se baja")
        assertNotNull(estilos.bytesDelIcono(conIcono))
        assertEquals(emptyList(), db.turnosQueries.consultoriosDirty().lista { it.id }, "RF-46")

        if (!inicial.activo) {
            val inactivo = estilos.guardarEstilo(id, ValoresDelEstilo("#111111", "#222222", "#333333", "#ffffff", "#eeeeee", TipoDeLetra.ARIAL)).await()
            assertFalse(inactivo.ok)
            assertTrue(inactivo.texto.endsWith("está inactivo: activalo para cambiar el estilo o el ícono"), inactivo.texto)
            agenda.cambiarActivoConsultorio(id, activo = true)
        }
        try {
            // ---------- M2: guardar el estilo (normalizado, sin tocar el ícono) y volver al estilo por defecto ----------
            val nuevo = ValoresDelEstilo("1A5276", "#2E86C1", "#85c1e9", "#FFFFFF", "#d4e6f1", TipoDeLetra.TREBUCHET_MS)
            val guardado = estilos.guardarEstilo(id, nuevo).await()
            assertTrue(guardado.ok, guardado.texto)
            assertEquals("Estilo de «${inicial.nombre}» guardado en turnos.", guardado.texto)
            val tras = db.fila(id)
            assertEquals(listOf("#1a5276", "#2e86c1", "#85c1e9", "#ffffff", "#d4e6f1", "'Trebuchet MS', sans-serif"), listOf(tras.colorPrimario, tras.colorSecundario, tras.colorTerciario, tras.colorTitulo, tras.colorSubtitulo, tras.tipoLetra))
            val enTurnos = filaDeTurnos(cliente, n)
            assertEquals(conIcono.iconoVersion, (enTurnos["foto"] as JsonPrimitive).content, "RF-48: el estilo no toca el ícono")
            assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(enTurnos))

            assertEquals(TEXTO_COLOR_INVALIDO, estilos.guardarEstilo(id, nuevo.copy(terciario = "#fff")).await().texto, "RF-8: no se manda")

            assertTrue(estilos.guardarEstilo(id, null).await().ok)
            assertEquals(EstiloInformado.SinEstiloPropio, db.fila(id).estiloGuardado())
            assertTrue(filaDeTurnos(cliente, n)["config"] is JsonNull, "RF-13: en turnos queda sin estilo propio")

            // ---------- M3: PNG cuadrado y JPEG no cuadrado (300 × 300), GIF rechazado, quitar ----------
            val png = imagen(120, 120, "png", Color(0x7b, 0x1f, 0xa2))
            val subidaPng = estilos.subirIcono(id, "prueba.png", png).await()
            assertTrue(subidaPng.ok, subidaPng.texto)
            val trasPng = db.fila(id)
            subidos += trasPng.iconoVersion!!
            assertEquals(Consultorio.ICONO_GUARDADO, trasPng.iconoEstado)
            assertEquals(300 to 300, medidas(estilos.bytesDelIcono(trasPng)!!), "RF-18: el que procesó turnos")
            assertTrue(filaDeTurnos(cliente, n)["config"] is JsonNull, "RF-48: el ícono no toca el estilo")

            val jpg = imagen(400, 200, "jpg", Color(0x1a, 0x52, 0x76))
            assertTrue(estilos.subirIcono(id, "prueba.jpg", jpg).await().ok)
            val trasJpg = db.fila(id)
            subidos += trasJpg.iconoVersion!!
            assertNotEquals(trasPng.iconoVersion, trasJpg.iconoVersion, "cada subida tiene versión nueva")
            assertEquals(300 to 300, medidas(estilos.bytesDelIcono(trasJpg)!!), "deformado a 300 × 300")
            assertFalse(File(trasPng.iconoRuta!!).exists(), "RF-31: la copia anterior se borra")

            val gif = imagen(20, 20, "gif", Color.RED)
            assertEquals(MotivoDeIcono.TIPO, estilos.subirIcono(id, "prueba.gif", gif).await().motivoDeIcono, "RF-17: no se manda")
            val rechazo = assertFailsWith<TobbException> { cliente.tobbMultipart("consultorios/$n/icono", "icono", "prueba.gif", gif) }
            assertEquals(422 to "imagen_tipo", rechazo.status to rechazo.codigo, "turnos valida lo mismo")

            val quitado = estilos.quitarIcono(id).await()
            assertTrue(quitado.ok, quitado.texto)
            assertEquals(Consultorio.ICONO_SIN_ICONO, db.fila(id).iconoEstado)
            assertEquals("sin_icono", assertIs<RespuestaDeBytes.Fallo>(cliente.tobbBytes("consultorios/$n/icono")).codigo)

            // Vuelve el estilo original (completo) y un ícono para el tema y el login.
            assertTrue(estilos.guardarEstilo(id, ValoresDelEstilo(original.primario!!, original.secundario!!, original.terciario!!, original.titulo!!, original.subtitulo!!, original.tipoDeLetra!!)).await().ok)
            assertTrue(estilos.subirIcono(id, "prueba-final.png", png).await().ok)
            subidos += db.fila(id).iconoVersion!!

            // ---------- M6 (datos): el refresco del tema de un médico con este consultorio de principal ----------
            val otraDb = createDatabase(DriverFactory(File.createTempFile("salud360-010-e2e-tema", ".db").also { it.delete(); it.deleteOnExit() }.absolutePath))
            otraDb.turnosQueries.upsertConsultorio(Consultorio(id, inicial.nombre).toRow(1, dirty = false))
            val estilosDelMedico = EstiloDeConsultorios(otraDb, cliente, ArchivoStore(carpeta.absolutePath + "/medico"), Almacen(), url)
            val medico = Sesion(Usuario("u-prueba", "medico@ejemplo.test", "Ana", "Inventada", Rol.MEDICO), "tok", medico = PerfilMedico("m-prueba", emptyList(), true, consultorioId = id))
            estilosDelMedico.refrescarParaElTema(medico)
            val delMedico = otraDb.turnosQueries.consultorioPorId(id).uno { it.toModel() }!!
            assertEquals(original.primario, delMedico.colorPrimario, "RF-30: el estilo llega con `catalogos`")
            assertEquals(Consultorio.ICONO_GUARDADO, delMedico.iconoEstado, "y el ícono del consultorio del tema")
            val tema = TemaDelConsultorio(otraDb, Almacen()).temaDe(medico)
            val t = tema.first()!!
            assertEquals(inicial.nombre, t.cabecera.titulo)
            assertEquals("Ana Inventada · Médico", t.cabecera.subtitulo)
            assertEquals(original.primario, t.colores.primario)

            // ---------- M7 (datos): login tematizado con la consulta pública, sin credenciales ----------
            val publico = TurnosOnlineClient(url)
            val login = LoginTematizado(publico, ArchivoStore(carpeta.absolutePath + "/login"), Almacen(), url)
            login.alAbrir("?consultorio=$n")
            login.cargar()
            val tl = login.tema.value
            assertNotNull(tl, "un consultorio publicado")
            assertEquals(inicial.nombre, tl.nombre)
            assertEquals(original.primario, tl.colores.primario)
            assertEquals(original.titulo, tl.colorTitulo)
            assertNotNull(tl.icono?.let { login.bytesDelIcono(it) }, "con su ícono")
            login.alAbrir("?consultorio=007")
            assertEquals("$n", login.recordado(), "RF-38")
        } finally {
            // ---------- Cierre: el consultorio inventado vuelve a quedar inactivo ----------
            if (!inicial.activo) runCatching { agenda.cambiarActivoConsultorio(id, activo = false) }
            println("E2E 010 · íconos subidos (borrar de public/images/consultorios): ${subidos.joinToString()}")
        }

        // M7: inactivo ya no está disponible: el login borra lo recordado (RF-41); y un id inexistente, igual.
        if (!inicial.activo) {
            val login = LoginTematizado(TurnosOnlineClient(url), ArchivoStore(carpeta.absolutePath + "/login2"), Almacen(), url)
            login.alAbrir("?consultorio=$n")
            login.cargar()
            assertNull(login.recordado(), "RF-41: inactivo = no disponible")
            assertNull(login.tema.value)
        }
        val inexistente = LoginTematizado(TurnosOnlineClient(url), ArchivoStore(carpeta.absolutePath + "/login3"), Almacen(), url)
        inexistente.alAbrir("?consultorio=999999")
        inexistente.cargar()
        assertNull(inexistente.recordado())
        assertEquals(emptyList(), db.turnosQueries.consultoriosDirty().lista { it.id }, "RF-46: nada quedó pendiente")
    }

    // ---------- T22: editar los datos y el alta en tres pasos (RF-57 a RF-61g, RF-64 a RF-66) ----------

    @Test
    fun editar_datos_y_alta_en_tres_pasos_contra_la_copia_local() = runBlocking {
        if (url.isNullOrBlank() || token.isNullOrBlank() || numero == null) return@runBlocking
        require(!url.contains("turnosonlinebb.com")) { "Nunca contra producción" }
        val n = numero
        val id = TobbIds.consultorio(n)
        val db = createDatabase(DriverFactory(File.createTempFile("salud360-010-e2e-datos", ".db").also { it.delete(); it.deleteOnExit() }.absolutePath))
        val carpeta = kotlin.io.path.createTempDirectory("salud360-010-e2e-datos").toFile().also { it.deleteOnExit() }
        val cliente = TurnosOnlineClient(url).apply { token = this@EstiloConsultorioE2ETest.token }
        val estilos = EstiloDeConsultorios(db, cliente, ArchivoStore(carpeta.absolutePath), Almacen(), url)
        val agenda = AgendaTurnosOnline(db, cliente, null, url, estilos)
        val edicion = EdicionDeConsultorios(agenda, estilos, db)
        val subidos = mutableListOf<String>()
        val creados = mutableListOf<Long>()

        agenda.traerConsultoriosAdmin()
        val inicial = db.fila(id)
        require(!inicial.activo) { "El consultorio inventado tiene que estar inactivo (la reactivación es parte de la prueba)" }
        val original = assertIs<EstiloInformado.ConEstilo>(inicial.estiloGuardado()).valores
        val otroActivo = (cliente.tobbGet("consultorios-admin")["consultorios"] as JsonArray).map { it as JsonObject }
            .first { (it["activo"] as JsonPrimitive).content == "1" && (it["id"] as JsonPrimitive).content != "$n" && (it["nombre"] as? JsonPrimitive)?.content?.isNotBlank() == true }
        val nombreDelOtro = (otroActivo["nombre"] as JsonPrimitive).content
        val png = imagen(120, 120, "png", Color(0x00, 0x96, 0x88))
        try {
            // RF-59: inactivo, turnos no deja cambiar los datos y no cambia nada.
            val inactivo = edicion.guardarDatos(id, DatosNormalizados("Prueba Spec010 Editado", inicial.direccion, inicial.telefono)).await()
            assertFalse(inactivo.ok)
            assertEquals("«${inicial.nombre}» está inactivo: activalo para cambiar sus datos, el estilo o el ícono", inactivo.texto)
            assertEquals(inicial.nombre, (filaDeTurnos(cliente, n)["nombre"] as JsonPrimitive).content)

            // RF-66: el alta con el mismo nombre (otras mayúsculas) reactiva el inactivo, con su dirección y su teléfono de
            // antes, y le aplica el estilo y el ícono elegidos (pasos 2 y 3), con los avisos de reemplazo.
            val elegido = COLORES_INICIALES_DE_LA_APP.copy(primario = "#00695c", tipoDeLetra = TipoDeLetra.VERDANA)
            val reactivacion = edicion.agregar(AltaCompleta(inicial.nombre.uppercase(), "Calle Que No Se Usa 1", "2910000001", elegido, ImagenDelAlta("reactivar.png", png)))!!.await()
            assertTrue(reactivacion.ok, reactivacion.texto)
            assertTrue(reactivacion.reactivado)
            assertEquals(
                "Se reactivó «${inicial.nombre}» con su dirección y su teléfono de antes. Se reemplazó el estilo que tenía. Se reemplazó el ícono que tenía.",
                reactivacion.texto,
            )
            val reactivado = db.fila(id)
            subidos += reactivado.iconoVersion!!
            assertEquals(listOf(true, inicial.direccion, inicial.telefono), listOf(reactivado.activo, reactivado.direccion, reactivado.telefono))
            assertEquals(listOf("#00695c", "Verdana, sans-serif", Consultorio.ICONO_GUARDADO), listOf(reactivado.colorPrimario, reactivado.tipoLetra, reactivado.iconoEstado))

            // RF-57: los tres datos, con el teléfono vacío (turnos guarda 0); la copia cambia con la respuesta; el estilo y el
            // ícono no cambian (cada parte manda solo lo suyo).
            val editado = edicion.guardarDatos(id, DatosNormalizados("Prueba Spec010 Editado", "Calle Editada 456", "0")).await()
            assertTrue(editado.ok, editado.texto)
            assertEquals("Datos de «Prueba Spec010 Editado» guardados en turnos.", editado.texto)
            val enTurnos = filaDeTurnos(cliente, n)
            assertEquals(listOf("Prueba Spec010 Editado", "Calle Editada 456", "0"), listOf("nombre", "direccion", "telefono").map { (enTurnos[it] as JsonPrimitive).content })
            assertEquals(reactivado.iconoVersion, (enTurnos["foto"] as JsonPrimitive).content, "los datos no tocan el ícono")
            assertEquals("#00695c", db.fila(id).colorPrimario, "ni el estilo")
            assertEquals(listOf("Prueba Spec010 Editado", "Calle Editada 456", "0"), db.fila(id).let { listOf(it.nombre, it.direccion, it.telefono) })

            // RF-58: el nombre de otro activo es duplicado y no cambia nada; RF-59: un teléfono inválido marca el campo.
            val duplicado = edicion.guardarDatos(id, DatosNormalizados(nombreDelOtro.lowercase(), "Calle Editada 456", "0")).await()
            assertFalse(duplicado.ok)
            assertEquals("Ya existe el consultorio «$nombreDelOtro» en turnos", duplicado.texto)
            val invalido = edicion.guardarDatos(id, DatosNormalizados("Prueba Spec010 Editado", "Calle Editada 456", "12ab")).await()
            assertFalse(invalido.ok)
            assertEquals(CampoDeDatos.TELEFONO, invalido.campoDeDatos, invalido.texto)
            assertEquals("Prueba Spec010 Editado", (filaDeTurnos(cliente, n)["nombre"] as JsonPrimitive).content)

            // RF-61f: el catálogo común trae el nombre nuevo a la copia de un médico; RF-61g: el login público, también.
            val otraDb = createDatabase(DriverFactory(File.createTempFile("salud360-010-e2e-datos-medico", ".db").also { it.delete(); it.deleteOnExit() }.absolutePath))
            otraDb.turnosQueries.upsertConsultorio(Consultorio(id, inicial.nombre, inicial.direccion, inicial.telefono).toRow(1, dirty = false))
            val medico = Sesion(Usuario("u-prueba", "medico@ejemplo.test", "Ana", "Inventada", Rol.MEDICO), "tok", medico = PerfilMedico("m-prueba", emptyList(), true, consultorioId = id))
            EstiloDeConsultorios(otraDb, cliente, ArchivoStore(carpeta.absolutePath + "/medico"), Almacen(), url).refrescarParaElTema(medico)
            val delMedico = otraDb.turnosQueries.consultorioPorId(id).uno { it.toModel() }!!
            assertEquals(listOf("Prueba Spec010 Editado", "Calle Editada 456"), listOf(delMedico.nombre, delMedico.direccion))
            val login = LoginTematizado(TurnosOnlineClient(url), ArchivoStore(carpeta.absolutePath + "/login"), Almacen(), url)
            login.alAbrir("?consultorio=$n")
            login.cargar()
            assertEquals("Prueba Spec010 Editado", login.tema.value?.nombre)

            // RF-64: un alta nueva sin tocar los colores ni elegir ícono: solo el paso 1, sin estilo propio.
            val simple = edicion.agregar(AltaCompleta("Prueba Spec010 Alta Simple Inventada", "Calle Inventada 7", "2910000007", COLORES_INICIALES_DE_LA_APP.copy(primario = "2C7B90"), null))!!.await()
            assertTrue(simple.ok, simple.texto)
            val nSimple = TobbIds.numero(simple.consultorio!!.id)!!
            creados += nSimple
            assertEquals("Consultorio «Prueba Spec010 Alta Simple Inventada» agregado en turnos.", simple.texto)
            assertTrue(filaDeTurnos(cliente, nSimple)["config"] is JsonNull, "sin estilo propio en turnos")
            assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, db.fila(simple.consultorio!!.id).estiloEstado)

            // RF-64: con colores e ícono, los tres pasos.
            val completa = edicion.agregar(AltaCompleta("Prueba Spec010 Alta Completa Inventada", "Calle Inventada 8", "2910000008", elegido, ImagenDelAlta("alta.png", png)))!!.await()
            assertTrue(completa.ok, completa.texto)
            val idCompleta = completa.consultorio!!.id
            val nCompleta = TobbIds.numero(idCompleta)!!
            creados += nCompleta
            assertEquals(
                "Consultorio «Prueba Spec010 Alta Completa Inventada» agregado en turnos. Estilo de «Prueba Spec010 Alta Completa Inventada» guardado en turnos. Ícono de «Prueba Spec010 Alta Completa Inventada» guardado en turnos.",
                completa.texto,
            )
            val filaCompleta = filaDeTurnos(cliente, nCompleta)
            assertIs<EstiloInformado.ConEstilo>(estiloInformadoDe(filaCompleta))
            subidos += (filaCompleta["foto"] as JsonPrimitive).content
            assertEquals(300 to 300, medidas(estilos.bytesDelIcono(db.fila(idCompleta))!!))
            assertEquals(emptyList(), db.turnosQueries.consultoriosDirty().lista { it.id }, "RF-46: nada quedó pendiente")
        } finally {
            // Vuelven los datos y el estilo del inventado (el ícono no: lo restaura el SQL de la salida) y queda inactivo.
            runCatching { edicion.guardarDatos(id, DatosNormalizados(inicial.nombre, inicial.direccion, inicial.telefono)).await() }
            runCatching {
                estilos.guardarEstilo(id, ValoresDelEstilo(original.primario!!, original.secundario!!, original.terciario!!, original.titulo!!, original.subtitulo!!, original.tipoDeLetra!!)).await()
            }
            runCatching { agenda.cambiarActivoConsultorio(id, activo = false) }
            println("E2E 010 · datos: consultorios creados (borrar): ${creados.joinToString()} · íconos subidos (borrar): ${subidos.joinToString()}")
        }
        agenda.traerConsultoriosAdmin()
        val final = db.fila(id)
        assertEquals(listOf(inicial.nombre, inicial.direccion, inicial.telefono, false), listOf(final.nombre, final.direccion, final.telefono, final.activo), "el inventado vuelve a como estaba")
    }
}
