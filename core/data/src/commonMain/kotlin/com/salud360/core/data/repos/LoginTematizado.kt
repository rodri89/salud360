package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.mismoTurnos
import com.salud360.core.data.consultorio.AccionDelLink
import com.salud360.core.data.consultorio.ColoresDelTema
import com.salud360.core.data.consultorio.EstiloInformado
import com.salud360.core.data.consultorio.FormatoDeImagen
import com.salud360.core.data.consultorio.colorLegibleSobre
import com.salud360.core.data.consultorio.coloresDelTema
import com.salud360.core.data.consultorio.estiloInformadoDe
import com.salud360.core.data.consultorio.formatoPorFirma
import com.salud360.core.data.consultorio.leerParametroConsultorio
import com.salud360.core.data.consultorio.sePuedeDibujar
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.network.RespuestaDeBytes
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.model.Id
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Spec 010 (plan §6.4; RF-36 a RF-45, RF-52): el login de la web con los colores del consultorio recordado. Solo lo registra
// la web (`wasmJsMain/main.kt`): Android e iOS no leen links ni tienen login tematizado (RF-45). No depende de la sesión
// (RF-44): `App` lo usa solo cuando no hay sesión, así que vuelve al cerrar sesión.

/** Lo que dibuja el login: nombre (null si turnos no lo informa), colores, color del título y el ícono guardado (o el logo). */
data class TemaDelLogin(
    val consultorioId: Id,
    val nombre: String?,
    val colores: ColoresDelTema,
    val colorTitulo: String?,
    /** Clave del ícono en `ArchivoStore`, o null: el logo de la app (RF-43b). */
    val icono: String?,
)

/** Lo guardado en el navegador del consultorio recordado: la última respuesta de turnos y el ícono bajado. */
@Serializable
private data class DatosDelLogin(
    val consultorio: JsonObject,
    val ruta: String? = null,
    /** La versión de la que es la [ruta] (o la que no se pudo dibujar). */
    val version: String? = null,
    val noDibujable: Boolean = false,
)

/**
 * El consultorio recordado (`login010.recordado`) y lo guardado de él (`login010.datos`) van en el almacén del navegador
 * (`localStorage`); el ícono, en [archivos] (IndexedDB). Es del navegador, no del usuario.
 */
class LoginTematizado(
    private val turnos: TurnosOnlineClient,
    private val archivos: ArchivoStore,
    private val almacen: AlmacenDeTexto,
    /** El turnos actual (su URL): si cambia, se borra lo recordado (RF-52). */
    private val origen: String,
) {
    private val log = Logger.withTag("LoginTematizado")
    private val json = Json { ignoreUnknownKeys = true }

    private val _tema = MutableStateFlow<TemaDelLogin?>(null)

    /** El tema del login, o null: el login de siempre. */
    val tema: StateFlow<TemaDelLogin?> = _tema

    fun recordado(): Id? = almacen.leer(CLAVE_RECORDADO)?.takeIf { it.isNotBlank() }

    /**
     * Al abrir la web, con `window.location.search` (RF-36, RF-38, RF-39): un id válido reemplaza al recordado; `0` o vacío lo
     * borran; lo demás se ignora. Con una sesión abierta solo recuerda: el login se muestra recién al cerrar sesión.
     */
    suspend fun alAbrir(query: String) {
        revisarOrigen()
        when (val accion = leerParametroConsultorio(query)) {
            AccionDelLink.Ninguno, AccionDelLink.Ignorar -> Unit
            AccionDelLink.Borrar -> borrar()
            is AccionDelLink.Recordar -> if (accion.id != recordado()) {
                borrarGuardado()
                almacen.guardar(CLAVE_RECORDADO, accion.id)
            }
        }
        _tema.value = temaGuardado()
    }

    /** RF-52: con otro turnos, lo recordado y lo guardado de él no sirven. */
    private suspend fun revisarOrigen() {
        val guardado = almacen.leer(CLAVE_ORIGEN)
        if (guardado != null && mismoTurnos(guardado, origen)) return
        if (guardado != null) borrar()
        almacen.guardar(CLAVE_ORIGEN, origen)
    }

    /**
     * RF-40 a RF-43b, al mostrar el login: dibuja lo guardado y pide a turnos, sin credenciales, la consulta pública y, si
     * cambió la versión, el ícono público. «No disponible» borra todo (RF-41); sin red, sin respuesta, `429` o un `404` sin
     * `codigo` (turnos viejo) dejan lo guardado (RF-42, RF-43).
     */
    suspend fun cargar() {
        val id = recordado() ?: run { _tema.value = null; return }
        _tema.value = temaGuardado()
        val respuesta = try {
            turnos.publicoGet("publico/consultorios/$id")
        } catch (e: CancellationException) {
            throw e
        } catch (e: TobbException) {
            if (e.codigo == NO_DISPONIBLE) borrar() else log.i { "login sin la consulta pública (${e.status} ${e.codigo}): se usa lo guardado" }
            return
        }
        val consultorio = respuesta["consultorio"] as? JsonObject ?: return
        if (recordado() != id) return
        val previos = datos()
        var ruta = previos?.ruta
        var versionDeLaRuta = previos?.version
        var noDibujable = previos?.noDibujable ?: false
        when (val v = versionInformadaDe(consultorio, "icono_version")) {
            VersionInformada.SinDato -> Unit
            VersionInformada.SinIcono -> {
                ruta?.let { borrarArchivo(it) }
                ruta = null; versionDeLaRuta = null; noDibujable = false
            }
            is VersionInformada.Version -> if (v.version != versionDeLaRuta || (ruta == null && !noDibujable)) {
                when (val r = turnos.publicoBytes("publico/consultorios/$id/icono", mapOf("v" to v.version))) {
                    is RespuestaDeBytes.Bytes -> if (sePuedeDibujar(r.bytes)) {
                        val nueva = guardarIcono(id, v.version, r.bytes)
                        if (nueva != null) {
                            ruta?.takeIf { it != nueva }?.let { borrarArchivo(it) }
                            ruta = nueva; versionDeLaRuta = v.version; noDibujable = false
                        }
                    } else {
                        // RF-43b: no se dibuja ni se vuelve a pedir hasta otra versión.
                        ruta?.let { borrarArchivo(it) }
                        ruta = null; versionDeLaRuta = v.version; noDibujable = true
                    }
                    is RespuestaDeBytes.Fallo -> if (r.codigo == NO_DISPONIBLE) {
                        borrar()
                        return
                    } // Si no, RF-43b: los colores con el logo; se reintenta la próxima vez.
                }
            }
        }
        almacen.guardar(CLAVE_DATOS, json.encodeToString(DatosDelLogin.serializer(), DatosDelLogin(consultorio, ruta, versionDeLaRuta, noDibujable)))
        _tema.value = temaGuardado()
    }

    /** Los bytes del ícono del tema (o null: el logo). */
    suspend fun bytesDelIcono(ruta: String): ByteArray? = runCatching { archivos.leer(ruta) }.getOrNull()

    private fun datos(): DatosDelLogin? =
        almacen.leer(CLAVE_DATOS)?.let { runCatching { json.decodeFromString(DatosDelLogin.serializer(), it) }.getOrNull() }

    /** El tema con lo guardado del consultorio recordado (el ícono, solo si es el de la versión vigente y se dibuja). */
    private fun temaGuardado(): TemaDelLogin? {
        val id = recordado() ?: return null
        val d = datos() ?: return null
        val c = d.consultorio
        if ((c["id"] as? JsonPrimitive)?.contentOrNull != id) return null
        val estilo = estiloInformadoDe(c, clave = "estilo")
        val vigente = (versionInformadaDe(c, "icono_version") as? VersionInformada.Version)?.version
        return TemaDelLogin(
            consultorioId = id,
            nombre = (c["nombre"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            colores = coloresDelTema(estilo),
            // Cambio del 2026-12-30: si no se lee sobre el primario de la cabecera, blanco o negro.
            colorTitulo = (estilo as? EstiloInformado.ConEstilo)?.valores?.let { colorLegibleSobre(it.titulo, it.primario) },
            icono = d.ruta?.takeIf { vigente != null && d.version == vigente && !d.noDibujable },
        )
    }

    private suspend fun guardarIcono(id: Id, version: String, bytes: ByteArray): String? {
        val extension = if (formatoPorFirma(bytes) == FormatoDeImagen.JPEG) "jpg" else "png"
        val clave = "login-consultorio-" + "$id-$version".map { if (it.isLetterOrDigit() && it.code < 128) it else '_' }.joinToString("")
        return try {
            archivos.guardar(clave, "icono.$extension", bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.w { "no se pudo guardar el ícono del login: ${e.message}" }
            null
        }
    }

    private suspend fun borrarGuardado() {
        datos()?.ruta?.let { borrarArchivo(it) }
        almacen.borrar(CLAVE_DATOS)
    }

    /** RF-39, RF-41, RF-52: sin consultorio recordado ni nada guardado de él. */
    private suspend fun borrar() {
        borrarGuardado()
        almacen.borrar(CLAVE_RECORDADO)
        _tema.value = null
    }

    private suspend fun borrarArchivo(ruta: String) {
        runCatching { archivos.borrar(ruta) }
    }

    private companion object {
        const val CLAVE_RECORDADO = "login010.recordado"
        const val CLAVE_DATOS = "login010.datos"
        const val CLAVE_ORIGEN = "login010.origen"
        const val NO_DISPONIBLE = "consultorio_no_disponible"
    }
}
