package com.salud360.core.data.network.hc

import com.salud360.core.data.hcgeneral.ErrorPerfil
import com.salud360.core.data.network.TobbException
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Cliente de la API `/api/salud360/...` de una historia clínica (hc_pediatria, hclinica, ...).
 *
 * Cada especialidad vive en su propio sistema Laravel, pero todas hablan el mismo contrato que
 * turnosonlinebb: respuestas `{ok, mensaje, codigo, ...}` y el **token de turnosonlinebb** en los dos
 * encabezados, porque turnos es la identidad única y estas APIs no emiten tokens propios.
 *
 * Es un gemelo del método genérico de `TurnosOnlineClient`. No se extrajo una base común a propósito:
 * ese refactor toca la agenda, que funciona, y queda para una fase posterior.
 */
/**
 * Clientes de historia clínica por código de especialidad.
 *
 * Va envuelto en un tipo propio a propósito: Koin indexa cada definición por la clase **sin** sus
 * genéricos, así que `Map<String, HcApiClient>` y `Map<String, HcBackend>` serían la misma definición.
 * La segunda pisaría a la primera y pedir los clientes desde los backends terminaría resolviéndose a
 * sí mismo: recursión infinita al arrancar la app.
 */
class HcApiClients(val porEspecialidad: Map<String, HcApiClient>)

class HcApiClient(
    baseUrl: String,
    /** Código de la especialidad, solo para mensajes de error entendibles. */
    private val especialidad: String,
    engine: io.ktor.client.engine.HttpClientEngine? = null,
) {
    private val base = baseUrl.trimEnd('/') + "/api/salud360/"

    /** La dirección de la API (termina en `/api/salud360/`): identifica al servidor, por ejemplo para recordar su versión. */
    val servidor: String get() = base
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; encodeDefaults = true }
    private val http = (if (engine != null) HttpClient(engine) else HttpClient()).config {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) { requestTimeoutMillis = 30_000; connectTimeoutMillis = 10_000 }
        expectSuccess = false
    }

    /** Token de turnosonlinebb. Lo copia `AuthRepository` al iniciar sesión, igual que al cliente de turnos. */
    var token: String? = null

    /**
     * Spec 008 (RF-20): se llama con el código de la especialidad cuando cualquier pedido (lectura, envío, subida o descarga)
     * responde `403 licencia_vencida`, para volver a consultar la licencia (`RevisionDeLicencia`). Sin conectar, nada.
     */
    var alRechazarLicencia: (especialidad: String) -> Unit = {}

    private fun auth(builder: HttpRequestBuilder) {
        token?.let {
            builder.header(HttpHeaders.Authorization, "Bearer $it")
            // Algunos hostings descartan Authorization cuando PHP corre como CGI.
            builder.header("X-Salud360-Token", it)
        }
    }

    /**
     * Llama a la API y devuelve el objeto JSON. Si responde `ok: false` o un error HTTP lanza [TobbException]
     * con su código, que es lo que permite distinguir "falta vincular al médico" de "se cayó la red".
     */
    suspend fun pedir(
        metodo: HttpMethod,
        ruta: String,
        params: Map<String, Any?> = emptyMap(),
        cuerpo: String? = null,
        /** Encabezados propios del pedido (la clave de envío de odontología, spec 104). */
        encabezados: Map<String, String> = emptyMap(),
    ): JsonObject {
        val r = try {
            http.request(base + ruta.trimStart('/')) {
                method = metodo
                auth(this)
                encabezados.forEach { (k, v) -> header(k, v) }
                accept(ContentType.Application.Json)
                params.forEach { (k, v) -> if (v != null) parameter(k, v) }
                if (cuerpo != null) { contentType(ContentType.Application.Json); setBody(cuerpo) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // En web el fallo de red llega como kotlin.Error, que no hereda de Exception.
            throw TobbException(0, "red", "Sin conexión con la historia clínica de $especialidad: ${e.message ?: "error de red"}")
        }
        return interpretar(r)
    }

    private suspend fun interpretar(r: HttpResponse): JsonObject =
        interpretar(r.status.value, runCatching { r.bodyAsText() }.getOrDefault(""))

    /**
     * La respuesta ya leída: el objeto si salió bien; si no, [TobbException] con el código y, en un `422 validacion`,
     * los `errores` campo por campo (RF-13); en un `409 paciente_ambiguo`, los `candidatos` (RF-11).
     */
    internal fun interpretar(status: Int, texto: String): JsonObject {
        val obj = runCatching { json.parseToJsonElement(texto).jsonObject }.getOrNull()
        val ok = obj?.get("ok")?.jsonPrimitive?.booleanOrNull
        if (status !in 200..299 || ok == false || obj == null) {
            val mensaje = obj?.get("mensaje")?.jsonPrimitive?.contentOrNull
                ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
                ?: texto.ifBlank { "La historia clínica de $especialidad respondió $status" }
            val errores = obj?.get("errores")
                ?.let { runCatching { json.decodeFromJsonElement(ListSerializer(ErrorPerfil.serializer()), it) }.getOrNull() }
                .orEmpty()
            val candidatos = obj?.get("candidatos")
                ?.let { runCatching { json.decodeFromJsonElement(ListSerializer(HcPacienteCandidato.serializer()), it) }.getOrNull() }
                .orEmpty()
            val codigo = obj?.get("codigo")?.jsonPrimitive?.contentOrNull
            if (status == 403 && codigo == "licencia_vencida") alRechazarLicencia(especialidad)
            throw TobbException(status, codigo, mensaje, errores, candidatos, cuerpo = obj)
        }
        return obj
    }

    /**
     * Sube un archivo en multiparte. Un archivo por pedido: el médico saca la foto en el consultorio,
     * donde la señal es mala, y si se corta a la mitad se reintenta ese y no los diez de la consulta.
     *
     * Lleva su propio tiempo de espera, más largo que el de los pedidos de texto: una foto de teléfono
     * por una conexión de datos no entra en treinta segundos.
     */
    suspend fun subir(
        ruta: String,
        campos: Map<String, String>,
        nombre: String,
        mime: String,
        bytes: ByteArray,
        /** Nombre del campo del archivo: `archivo` en la HC general, `imagen` en odontología (como la web, spec 104). */
        campoArchivo: String = "archivo",
        encabezados: Map<String, String> = emptyMap(),
    ): JsonObject {
        val r = try {
            http.post(base + ruta.trimStart('/')) {
                auth(this)
                encabezados.forEach { (k, v) -> header(k, v) }
                accept(ContentType.Application.Json)
                timeout { requestTimeoutMillis = ESPERA_ARCHIVO_MS }
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            campos.forEach { (k, v) -> append(k, v) }
                            append(campoArchivo, bytes, Headers.build {
                                append(HttpHeaders.ContentType, mime)
                                append(HttpHeaders.ContentDisposition, "filename=\"$nombre\"")
                            })
                        },
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw TobbException(0, "red", "No se pudo subir el archivo a $especialidad: ${e.message ?: "error de red"}")
        }
        return interpretar(r)
    }

    /**
     * Baja un archivo ya subido. La API lo sirve comprobando de quién es el paciente, en vez de dejarlo
     * colgado de una URL pública que abre cualquiera con el enlace.
     *
     * Si en lugar del archivo llega un JSON, es un error de la API: se interpreta como tal.
     */
    suspend fun descargar(ruta: String, params: Map<String, Any?> = emptyMap()): ByteArray {
        val r = try {
            http.get(base + ruta.trimStart('/')) {
                auth(this)
                timeout { requestTimeoutMillis = ESPERA_ARCHIVO_MS }
                params.forEach { (k, v) -> if (v != null) parameter(k, v) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw TobbException(0, "red", "No se pudo bajar el archivo de $especialidad: ${e.message ?: "error de red"}")
        }
        if (!r.status.isSuccess() || r.contentType()?.match(ContentType.Application.Json) == true) {
            interpretar(r)
            throw TobbException(r.status.value, "respuesta", "$especialidad devolvió una respuesta en vez del archivo")
        }
        return r.body()
    }

    suspend fun get(ruta: String, params: Map<String, Any?> = emptyMap()): JsonObject = pedir(HttpMethod.Get, ruta, params)
    suspend fun post(ruta: String, cuerpo: String? = null, encabezados: Map<String, String> = emptyMap()): JsonObject =
        pedir(HttpMethod.Post, ruta, emptyMap(), cuerpo, encabezados)
    suspend fun put(ruta: String, cuerpo: String? = null, encabezados: Map<String, String> = emptyMap()): JsonObject =
        pedir(HttpMethod.Put, ruta, emptyMap(), cuerpo, encabezados)
    /** `DELETE`; con [cuerpo] lleva un JSON, igual que un `POST` (la baja de una consulta de la HC general manda `clave` y `dispositivo`). */
    suspend fun delete(ruta: String, cuerpo: String? = null, encabezados: Map<String, String> = emptyMap()): JsonObject =
        pedir(HttpMethod.Delete, ruta, emptyMap(), cuerpo, encabezados)

    /**
     * POST auth/salir: le pide a la HC que olvide [token] (RF-59). Va por parámetro y no es el de [token]: cuando
     * `AuthRepository.logout` revoca en segundo plano, el cliente ya lo olvidó. No mira el estado de la respuesta (una
     * API vieja contesta 404 y da igual). Un fallo de red se propaga y lo ignora quien llama.
     */
    suspend fun salir(token: String) {
        http.post(base + "auth/salir") {
            accept(ContentType.Application.Json)
            header(HttpHeaders.Authorization, "Bearer $token")
            header("X-Salud360-Token", token)
        }
    }

    /** Serializa el cuerpo de un pedido. */
    fun <T> cuerpo(serializer: KSerializer<T>, valor: T): String = json.encodeToString(serializer, valor)

    /** Decodifica una parte de la respuesta (`paciente`, `consulta`, ...). */
    fun <T> leer(serializer: KSerializer<T>, obj: JsonObject, clave: String): T =
        json.decodeFromJsonElement(serializer, obj[clave] ?: throw TobbException(0, "respuesta", "Falta '$clave' en la respuesta de $especialidad"))

    /**
     * Decodifica la respuesta entera (`{ok, pacientes, hay_mas, ...}`); lo que el DTO no tiene se ignora. Si no tiene
     * la forma esperada, [TobbException] `respuesta`, como [leer] cuando falta la clave.
     */
    fun <T> leerTodo(serializer: KSerializer<T>, obj: JsonObject): T =
        runCatching { json.decodeFromJsonElement(serializer, obj) }
            .getOrElse { throw TobbException(0, "respuesta", "Respuesta inesperada de $especialidad: ${it.message}") }

    /** Decodifica una parte opcional; null si no vino o vino nula. */
    fun <T> leerOpcional(serializer: KSerializer<T>, obj: JsonObject, clave: String): T? {
        val el = obj[clave] ?: return null
        return runCatching { json.decodeFromJsonElement(serializer, el) }.getOrNull()
    }

    private companion object {
        /** Subir o bajar una foto por datos móviles no entra en los treinta segundos de un pedido normal. */
        const val ESPERA_ARCHIVO_MS = 120_000L
    }
}
