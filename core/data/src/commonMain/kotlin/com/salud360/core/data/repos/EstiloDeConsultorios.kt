package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.esRutaNoEncontrada
import com.salud360.core.data.admin.mismoTurnos
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.EstiloDelConsultorio
import com.salud360.core.data.consultorio.EstiloInformado
import com.salud360.core.data.consultorio.FormatoDeImagen
import com.salud360.core.data.consultorio.IconoValidado
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TEXTO_COLOR_INVALIDO
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.camposInvalidosDe
import com.salud360.core.data.consultorio.consultorioDelTema
import com.salud360.core.data.consultorio.cuerpoParaGuardar
import com.salud360.core.data.consultorio.esSinIcono
import com.salud360.core.data.consultorio.estiloInformadoDe
import com.salud360.core.data.consultorio.formatoPorFirma
import com.salud360.core.data.consultorio.normalizarColor
import com.salud360.core.data.consultorio.sePuedeDibujar
import com.salud360.core.data.consultorio.validarIcono
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.network.RespuestaDeBytes
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

// Spec 010 (plan §6.2): el estilo y el ícono de los consultorios, cuyo dueño es turnos. El dispositivo guarda una copia (para
// el tema, el panel y sin conexión) que cambia solo con lo que informa o confirma turnos (RF-46) y nunca queda `dirty`.

const val AVISO_TURNOS_SIN_EL_PEDIDO_ESTILO = "Este turnos todavía no permite cambiar el estilo o el ícono desde la app"

/** Qué informó turnos del ícono (`foto`): nada (turnos viejo), sin ícono, o la versión (el nombre del archivo, D9). */
sealed interface VersionInformada {
    data object SinDato : VersionInformada
    data object SinIcono : VersionInformada
    data class Version(val version: String) : VersionInformada
}

/** La versión del ícono de una fila cruda de turnos ([clave] `foto` en los catálogos, `icono_version` en la consulta pública). */
fun versionInformadaDe(obj: JsonObject, clave: String = "foto"): VersionInformada {
    if (clave !in obj) return VersionInformada.SinDato
    val valor = (obj[clave] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    return if (esSinIcono(valor)) VersionInformada.SinIcono else VersionInformada.Version(valor!!)
}

/** El estilo guardado de un consultorio, como lo había informado turnos (para el tema y el editor). */
fun Consultorio.estiloGuardado(): EstiloInformado = when (estiloEstado) {
    Consultorio.ESTILO_SIN_ESTILO_PROPIO -> EstiloInformado.SinEstiloPropio
    Consultorio.ESTILO_PROPIO -> {
        val valores = EstiloDelConsultorio(
            primario = normalizarColor(colorPrimario),
            secundario = normalizarColor(colorSecundario),
            terciario = normalizarColor(colorTerciario),
            titulo = normalizarColor(colorTitulo),
            subtitulo = normalizarColor(colorSubtitulo),
            tipoDeLetra = TipoDeLetra.porCss(tipoLetra),
        )
        EstiloInformado.ConEstilo(valores, camposInvalidosDe(valores))
    }
    else -> EstiloInformado.SinDato
}

enum class AccionDeEstilo {
    GUARDAR_ESTILO, VOLVER_AL_DEFECTO, SUBIR_ICONO, QUITAR_ICONO,

    /** Spec 010, cambio del 2026-12-28: guardar nombre, dirección y teléfono (`EdicionDeConsultorios`). */
    GUARDAR_DATOS,

    /** Spec 010, cambio del 2026-12-28: el alta en tres pasos, con un solo aviso (`EdicionDeConsultorios`). */
    ALTA,
}

/**
 * El resultado de un cambio pedido desde el panel (RF-11, RF-12, RF-18, RF-19, RF-20), también si ya nadie lo espera
 * (RF-15b). [motivoDeIcono] y [campo] son los del rechazo, si los hay.
 */
data class AvisoDeEstilo(
    val consultorioId: Id,
    val accion: AccionDeEstilo,
    val ok: Boolean,
    val texto: String,
    val motivoDeIcono: MotivoDeIcono? = null,
    val campo: CampoDelEstilo? = null,
    /** El dato que turnos marcó al rechazar `GUARDAR_DATOS` (RF-59). */
    val campoDeDatos: CampoDeDatos? = null,
)

/**
 * Spec 010: aplica el estilo y la versión del ícono que informa turnos, guarda el estilo, sube, quita y trae el ícono, refresca
 * el tema y borra todo al cambiar de turnos.
 *
 * - Lo que escribe va solo a las columnas del estilo o solo a las del ícono (RF-48), sin `dirty` (RF-46).
 * - Guardar, subir y quitar corren en [scope] (propio, con `SupervisorJob`): salir de la pantalla no los corta, y el resultado
 *   sale también por [avisos] (RF-15b).
 * - El ícono se guarda en [archivos]; la fila guarda su clave (`icono_ruta`).
 */
class EstiloDeConsultorios(
    private val db: Salud360Db,
    private val turnos: TurnosOnlineClient,
    private val archivos: ArchivoStore,
    private val almacen: AlmacenDeTexto,
    /** El turnos actual (su URL): si cambia, se borra todo (RF-52). */
    private val origen: String,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val log = Logger.withTag("EstiloConsultorios")
    private val q get() = db.turnosQueries

    private val _avisos = MutableSharedFlow<AvisoDeEstilo>(extraBufferCapacity = 32)

    /** El resultado de cada guardado, subida o quitado, llegue cuando llegue (el snackbar del administrador, RF-15b). */
    val avisos: SharedFlow<AvisoDeEstilo> = _avisos

    /** Un ícono a la vez: el panel y el tema pueden pedir el mismo. */
    private val descargas = Mutex()

    /** RF-49: los que turnos dijo que no existen; no se vuelven a pedir en esta sesión de la app. */
    private val inexistentes = mutableSetOf<Id>()

    private suspend fun consultorio(id: Id): Consultorio? = q.consultorioPorId(id).uno { it.toModel() }

    // ------------------------------------------------------------------
    // Lo que informa turnos (catálogos y respuestas)
    // ------------------------------------------------------------------

    /** Cada consultorio de una respuesta con la lista `consultorios` (`catalogos`, `consultorios-admin`). */
    suspend fun aplicarCatalogo(respuesta: JsonObject) {
        (respuesta["consultorios"] as? JsonArray)?.forEach { (it as? JsonObject)?.let { fila -> aplicarDelCatalogo(fila) } }
    }

    /**
     * Una fila cruda de turnos (`id`, `config`, `foto`). Solo cambia un consultorio que ya está en el dispositivo y solo las
     * columnas del estilo y del ícono: sin `config` conserva el estilo (RF-50); sin `foto`, el ícono.
     */
    suspend fun aplicarDelCatalogo(fila: JsonObject) {
        val n = (fila["id"] as? JsonPrimitive)?.longOrNull ?: return
        val id = TobbIds.consultorio(n)
        aplicarEstilo(id, estiloInformadoDe(fila))
        aplicarVersion(id, versionInformadaDe(fila))
    }

    private suspend fun aplicarEstilo(id: Id, informado: EstiloInformado) {
        when (informado) {
            EstiloInformado.SinDato -> Unit
            EstiloInformado.SinEstiloPropio ->
                q.guardarEstiloConsultorio(null, null, null, null, null, null, Consultorio.ESTILO_SIN_ESTILO_PROPIO.toLong(), id)
            is EstiloInformado.ConEstilo -> with(informado.valores) {
                q.guardarEstiloConsultorio(
                    primario, secundario, terciario, titulo, subtitulo, tipoDeLetra?.css, Consultorio.ESTILO_PROPIO.toLong(), id,
                )
            }
        }
    }

    /** Una versión nueva deja el ícono pendiente y conserva la copia hasta que llegue la nueva (RF-4); sin ícono la borra (RF-53). */
    private suspend fun aplicarVersion(id: Id, informada: VersionInformada) {
        val c = consultorio(id) ?: return
        when (informada) {
            VersionInformada.SinDato -> Unit
            VersionInformada.SinIcono -> if (c.iconoEstado != Consultorio.ICONO_SIN_ICONO || c.iconoRuta != null || c.iconoVersion != null) {
                quedarSinIcono(c)
            }
            is VersionInformada.Version -> if (informada.version != c.iconoVersion) {
                q.guardarIconoConsultorio(informada.version, Consultorio.ICONO_DESCONOCIDO.toLong(), c.iconoRuta, id)
            }
        }
    }

    private suspend fun quedarSinIcono(c: Consultorio) {
        c.iconoRuta?.let { borrarArchivo(it) }
        q.guardarIconoConsultorio(null, Consultorio.ICONO_SIN_ICONO.toLong(), null, c.id)
    }

    // ------------------------------------------------------------------
    // El ícono (RF-4, RF-4b, RF-4c, RF-31, RF-49)
    // ------------------------------------------------------------------

    /** Hay que bajarlo: tiene versión y está pendiente, falló la vez anterior o la copia ya no está. */
    private suspend fun necesitaDescargar(c: Consultorio): Boolean {
        if (esSinIcono(c.iconoVersion) || c.id in inexistentes) return false
        return when (c.iconoEstado) {
            Consultorio.ICONO_DESCONOCIDO, Consultorio.ICONO_NO_DESCARGADO -> true
            Consultorio.ICONO_GUARDADO -> c.iconoRuta?.let { !archivos.existe(it) } ?: true
            else -> false
        }
    }

    /** RF-4c: los íconos de [ids] que cambiaron de versión o no están guardados, uno por uno. */
    suspend fun refrescarIconosDelPanel(ids: List<Id>) {
        ids.forEach { id -> consultorio(id)?.takeIf { necesitaDescargar(it) }?.let { traerIcono(it.id) } }
    }

    /** Los bytes del ícono guardado (también la copia de una versión anterior que no se pudo reemplazar), o null: va el logo. */
    suspend fun bytesDelIcono(c: Consultorio): ByteArray? = c.iconoRuta?.let { runCatching { archivos.leer(it) }.getOrNull() }

    private suspend fun traerIcono(id: Id): Unit = descargas.withLock {
        val c = consultorio(id) ?: return@withLock
        val version = c.iconoVersion?.takeUnless { esSinIcono(it) } ?: return@withLock
        val n = TobbIds.numero(id) ?: return@withLock
        val r = turnos.tobbBytes("consultorios/$n/icono", mapOf("v" to version))
        // Si mientras tanto llegó otra versión, esta respuesta ya no sirve.
        val actual = consultorio(id)?.takeIf { it.iconoVersion == version } ?: return@withLock
        when (r) {
            is RespuestaDeBytes.Bytes -> guardarBytes(actual, version, r.bytes)
            is RespuestaDeBytes.Fallo -> when (r.codigo) {
                "sin_icono" -> quedarSinIcono(actual)
                "consultorio_no_encontrado" -> {
                    inexistentes += id
                    q.guardarIconoConsultorio(version, Consultorio.ICONO_NO_DESCARGADO.toLong(), actual.iconoRuta, id)
                }
                // `icono_no_encontrado`, ruta inexistente (turnos viejo), sin red u otro error: se conserva la copia.
                else -> {
                    log.w { "no se pudo traer el ícono de $id: ${r.status} ${r.codigo} ${r.mensaje}" }
                    q.guardarIconoConsultorio(version, Consultorio.ICONO_NO_DESCARGADO.toLong(), actual.iconoRuta, id)
                }
            }
        }
        Unit
    }

    private suspend fun guardarBytes(c: Consultorio, version: String, bytes: ByteArray) {
        if (!sePuedeDibujar(bytes)) {
            // RF-4b: no se dibuja ni se vuelve a pedir hasta otra versión; la copia anterior es de otra versión (RF-53).
            c.iconoRuta?.let { borrarArchivo(it) }
            q.guardarIconoConsultorio(version, Consultorio.ICONO_NO_DIBUJABLE.toLong(), null, c.id)
            return
        }
        val extension = if (formatoPorFirma(bytes) == FormatoDeImagen.JPEG) "jpg" else "png"
        val ruta = try {
            archivos.guardar(claveDelIcono(c.id, version), "icono.$extension", bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.w { "no se pudo guardar el ícono de ${c.id}: ${e.message}" }
            q.guardarIconoConsultorio(version, Consultorio.ICONO_NO_DESCARGADO.toLong(), c.iconoRuta, c.id)
            return
        }
        q.guardarIconoConsultorio(version, Consultorio.ICONO_GUARDADO.toLong(), ruta, c.id)
        c.iconoRuta?.takeIf { it != ruta }?.let { borrarArchivo(it) }
    }

    /** Una clave por consultorio y versión (solo letras y números: va en un nombre de archivo o en IndexedDB). */
    private fun claveDelIcono(id: Id, version: String): String =
        "consultorio-icono-" + "$id-$version".map { if (it.isLetterOrDigit() && it.code < 128) it else '_' }.joinToString("")

    private suspend fun borrarArchivo(ruta: String) {
        runCatching { archivos.borrar(ruta) }.onFailure { log.w { "no se pudo borrar $ruta: ${it.message}" } }
    }

    // ------------------------------------------------------------------
    // Cambios del administrador (RF-11 a RF-13, RF-17 a RF-21, RF-51)
    // ------------------------------------------------------------------

    /**
     * RF-11 y RF-13: los seis valores, o `null` para volver al estilo por defecto. Cambia la copia con lo que devuelve turnos.
     * Con [publicar] en false el resultado no sale por [avisos] (el alta de `EdicionDeConsultorios` junta un solo aviso).
     */
    fun guardarEstilo(id: Id, valores: ValoresDelEstilo?, publicar: Boolean = true): Deferred<AvisoDeEstilo> {
        val accion = if (valores == null) AccionDeEstilo.VOLVER_AL_DEFECTO else AccionDeEstilo.GUARDAR_ESTILO
        return lanzar(id, accion, publicar) { n ->
            val cuerpo = try {
                cuerpoParaGuardar(valores)
            } catch (e: IllegalArgumentException) {
                return@lanzar AvisoDeEstilo(id, accion, ok = false, texto = TEXTO_COLOR_INVALIDO)
            }
            val fila = filaDe(turnos.tobbPut("consultorios/$n/estilo", cuerpo))
            aplicarEstilo(id, estiloInformadoDe(fila))
            AvisoDeEstilo(id, accion, ok = true, texto = "Estilo de «${nombreDe(id)}» guardado en turnos.")
        }
    }

    /** RF-16 a RF-19: valida, sube y después baja el ícono procesado por turnos (300 × 300). Una imagen inválida no se manda. */
    fun subirIcono(id: Id, nombre: String, bytes: ByteArray, publicar: Boolean = true): Deferred<AvisoDeEstilo> = lanzar(id, AccionDeEstilo.SUBIR_ICONO, publicar) { n ->
        val validado = validarIcono(bytes)
        if (validado is IconoValidado.Invalido) {
            return@lanzar AvisoDeEstilo(id, AccionDeEstilo.SUBIR_ICONO, ok = false, texto = validado.motivo.texto, motivoDeIcono = validado.motivo)
        }
        val fila = filaDe(turnos.tobbMultipart("consultorios/$n/icono", "icono", nombre, bytes))
        aplicarVersion(id, versionInformadaDe(fila))
        consultorio(id)?.takeIf { necesitaDescargar(it) }?.let { traerIcono(id) }
        AvisoDeEstilo(id, AccionDeEstilo.SUBIR_ICONO, ok = true, texto = "Ícono de «${nombreDe(id)}» guardado en turnos.")
    }

    /** RF-20: turnos vuelve a la imagen por defecto; con la respuesta, la copia queda sin ícono. */
    fun quitarIcono(id: Id): Deferred<AvisoDeEstilo> = lanzar(id, AccionDeEstilo.QUITAR_ICONO) { n ->
        val fila = filaDe(turnos.tobbDelete("consultorios/$n/icono"))
        aplicarVersion(id, versionInformadaDe(fila))
        AvisoDeEstilo(id, AccionDeEstilo.QUITAR_ICONO, ok = true, texto = "Ícono de «${nombreDe(id)}» quitado en turnos.")
    }

    /** Publica un aviso que arma otro repositorio (`EdicionDeConsultorios`): lo muestran el panel o `App` (RF-15b). */
    suspend fun publicar(aviso: AvisoDeEstilo) {
        _avisos.emit(aviso)
    }

    private fun lanzar(id: Id, accion: AccionDeEstilo, publicar: Boolean = true, pedido: suspend (Long) -> AvisoDeEstilo): Deferred<AvisoDeEstilo> = scope.async {
        val aviso = try {
            val n = TobbIds.numero(id) ?: throw TobbException(400, "consultorio", "El consultorio $id no pertenece a turnosonlinebb")
            pedido(n)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            avisoDeRechazo(id, accion, e)
        }
        if (publicar) _avisos.emit(aviso)
        aviso
    }

    private fun filaDe(respuesta: JsonObject): JsonObject =
        respuesta["consultorio"] as? JsonObject ?: throw TobbException(500, "respuesta", "turnosonlinebb respondió sin el consultorio")

    private suspend fun nombreDe(id: Id): String = consultorio(id)?.nombre ?: id

    private suspend fun avisoDeRechazo(id: Id, accion: AccionDeEstilo, e: Throwable): AvisoDeEstilo {
        val nombre = nombreDe(id)
        val t = e as? TobbException
        val motivoDeIcono = when {
            t == null -> null
            t.status == 413 -> MotivoDeIcono.GRANDE
            else -> MotivoDeIcono.porCodigo(t.codigo)
        }
        val campo = t?.takeIf { it.codigo == "datos_invalidos" }
            ?.let { (it.cuerpo?.get("campo") as? JsonPrimitive)?.contentOrNull }
            ?.let { clave -> CampoDelEstilo.entries.firstOrNull { it.clave == clave } }
        val texto = when {
            esRutaNoEncontrada(e) -> AVISO_TURNOS_SIN_EL_PEDIDO_ESTILO
            t == null -> "Turnos no pudo guardar el cambio: ${e.message ?: "error"}"
            t.status == 0 || t.codigo == "red" -> "Sin conexión con turnos: no se cambió nada"
            motivoDeIcono != null -> motivoDeIcono.texto
            t.codigo == "sin_permiso" -> "Solo el administrador puede cambiar el estilo o el ícono"
            t.codigo == "consultorio_no_encontrado" -> "El consultorio «$nombre» ya no existe en turnos"
            t.codigo == "consultorio_inactivo" -> "«$nombre» está inactivo: activalo para cambiar el estilo o el ícono"
            t.codigo == "datos_invalidos" && campo != null -> "Turnos no aceptó el valor de ${campo.etiqueta}"
            t.codigo == "datos_invalidos" -> "Turnos no aceptó el estilo: ${t.message ?: "datos inválidos"}"
            else -> "Turnos no pudo guardar el cambio: ${t.message?.trim()?.ifEmpty { null } ?: "error ${t.status}"}"
        }
        return AvisoDeEstilo(id, accion, ok = false, texto = texto, motivoDeIcono = motivoDeIcono, campo = campo)
    }

    // ------------------------------------------------------------------
    // Tema (RF-30) y cambio de turnos (RF-52)
    // ------------------------------------------------------------------

    /**
     * RF-30: al iniciar sesión y en cada arranque con sesión guardada (no al volver al frente). Lee `GET catalogos`, aplica el
     * estilo y la versión de los consultorios que vienen (solo esas columnas) y baja el ícono del consultorio del tema si
     * cambió. El administrador no tiene tema (RF-28). Sin conexión o con un error no hace nada.
     */
    suspend fun refrescarParaElTema(sesion: Sesion?, ultimoAplicado: Id? = null) {
        if (sesion == null || sesion.usuario.rol == Rol.ADMIN) return
        val catalogo = try {
            turnos.tobbGet("catalogos")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.i { "sin el catálogo para el tema: ${e.message}" }
            return
        }
        aplicarCatalogo(catalogo)
        aplicarDatosDelCatalogo(catalogo)
        val id = consultorioDelTema(
            sesion.usuario.rol,
            principal = sesion.medico?.consultorioId,
            activosDeLaSecretaria = sesion.secretaria?.consultorioIds.orEmpty(),
            ultimoAplicado = ultimoAplicado,
        ) ?: return
        consultorio(id)?.takeIf { necesitaDescargar(it) }?.let { traerIcono(id) }
    }

    /**
     * RF-61f (cambio del 2026-12-28): nombre, dirección y teléfono de cada consultorio del catálogo común **que ya está en el
     * dispositivo**, para que médico y secretaria vean el nombre nuevo (RF-24). Excepción, solo para esos tres datos, a la
     * regla de la 007: no toca el estado ni la vigencia, no crea desconocidos y no pisa con vacíos (un nombre o una dirección
     * en blanco o ausentes, o un teléfono ausente, conservan lo guardado; el teléfono `0` es «sin teléfono» y sí se guarda).
     */
    private suspend fun aplicarDatosDelCatalogo(respuesta: JsonObject) {
        (respuesta["consultorios"] as? JsonArray)?.forEach { elemento ->
            val fila = elemento as? JsonObject ?: return@forEach
            val n = (fila["id"] as? JsonPrimitive)?.longOrNull ?: return@forEach
            val c = consultorio(TobbIds.consultorio(n)) ?: return@forEach
            fun texto(clave: String) = (fila[clave] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()
            val nombre = texto("nombre")?.takeIf { it.isNotEmpty() } ?: c.nombre
            val direccion = texto("direccion")?.takeIf { it.isNotEmpty() } ?: c.direccion
            val telefono = texto("telefono")?.takeIf { it.isNotEmpty() } ?: c.telefono
            if (nombre != c.nombre || direccion != c.direccion || telefono != c.telefono) {
                q.guardarDatosConsultorio(nombre, direccion, telefono, c.id)
            }
        }
    }

    /**
     * RF-52 y RF-53: si el turnos guardado no es el actual (o no hay ninguno anotado), borra el estilo, los íconos y sus
     * archivos de todos los consultorios y anota el actual. Se llama al arrancar, antes de restaurar la sesión.
     */
    suspend fun limpiarSiCambioElTurnos() {
        val guardado = almacen.leer(CLAVE_ORIGEN)
        if (guardado != null && mismoTurnos(guardado, origen)) return
        q.rutasDeIconos().lista { it }.filterNotNull().forEach { borrarArchivo(it) }
        q.borrarEstilosEIconos()
        inexistentes.clear()
        almacen.guardar(CLAVE_ORIGEN, origen)
    }

    companion object {
        /** El turnos al que corresponden el estilo y los íconos guardados (`Settings`). */
        const val CLAVE_ORIGEN = "estilo010.origen"
    }
}
