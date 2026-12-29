package com.salud360.core.data.odontologia

import com.salud360.core.data.network.TobbException
import com.salud360.core.model.Id
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// Escritura de la HC de odontología hacia la web (spec 104). Puro: qué secciones escriben, ids y claves de envío, qué se manda
// en cada acción, cómo se juntan los cambios en la cola y en qué orden salen, qué hacer con cada error, montos con dos
// decimales, el estado que se ve en cada dato y la validación de radiografías de la web. Sin red, base ni reloj.

// ---------- Secciones (RF-3) ----------

/**
 * Las secciones de odontología, en el orden de RF-3 (códigos del servidor). Desde el 2026-12-01 (RF-3, RF-3b) escriben **siempre
 * todas** cuando hay API de escritura, como pediatría: sin habilitación por sección en la app ni en la web.
 */
val SECCIONES_ESCRITURA = listOf("alerta", "plan_tratamiento", "trabajo_realizado", "odontograma", "radiografias")

/** Spec 108: las cuatro secciones de ortodoncia que escriben (códigos de sus acciones; `secciones_escritura` del servidor no las informa). */
val SECCIONES_ESCRITURA_ORTODONCIA = listOf("historia_medica", "examen_clinico", "examen_intrabucal", "plan_pagos")

/** Todas las secciones que escriben con la API de escritura: las cinco de la 104 y las cuatro de ortodoncia (spec 108). */
val SECCIONES_QUE_ESCRIBEN = SECCIONES_ESCRITURA + SECCIONES_ESCRITURA_ORTODONCIA

/** Cada acción de escritura: su [codigo] es el tipo de envío del servidor y su [seccion], la que tiene que estar habilitada. */
@Serializable
enum class AccionOdontologia(val codigo: String, val seccion: String?) {
    /** La consulta pide alguna sección habilitada, no una en particular. */
    CONSULTA_ALTA("consulta_alta", null),
    ALERTA("alerta", "alerta"),
    ODONTOGRAMA("odontograma", "odontograma"),
    PLAN_ALTA("plan_alta", "plan_tratamiento"),
    PLAN_FECHA("plan_fecha", "plan_tratamiento"),
    PLAN_COMPLETADO("plan_completado", "plan_tratamiento"),
    PLAN_TEXTO("plan_texto", "plan_tratamiento"),
    PLAN_BAJA("plan_baja", "plan_tratamiento"),
    TRABAJO_ALTA("trabajo_alta", "trabajo_realizado"),
    TRABAJO_EDITAR("trabajo_editar", "trabajo_realizado"),
    TRABAJO_BAJA("trabajo_baja", "trabajo_realizado"),
    RADIOGRAFIA_ALTA("radiografia_alta", "radiografias"),
    RADIOGRAFIA_BAJA("radiografia_baja", "radiografias"),

    /** Spec 104 (RF-70): la ficha del paciente nuevo, asignada al médico; como la consulta, pide alguna sección habilitada. */
    FICHA("ficha", null),

    /** Spec 104 (RF-75b): completar solo los vacíos de la ficha que ya está en la cartera (el mismo pedido de ficha). */
    COMPLETAR_FICHA("completar_ficha", null),

    // Spec 108: las secciones de ortodoncia. Al final: la cola guarda la acción por su nombre.

    /** RF-10, RF-12: las secciones de una fila, enteras (como la alerta, sin versión: gana lo último, DW-108-1). */
    HISTORIA_MEDICA("historia_medica", "historia_medica"),
    EXAMEN_CLINICO("examen_clinico", "examen_clinico"),
    EXAMEN_INTRABUCAL("examen_intrabucal", "examen_intrabucal"),

    /** RF-20: cada acción sobre el plan de pagos es un envío aparte; generar, uno solo con todas las cuotas (D2, [datosDeGenerar]). */
    CUOTA_ALTA("cuota_alta", "plan_pagos"),
    CUOTAS_GENERAR("cuotas_generar", "plan_pagos"),

    /** RF-25: solo los campos cambiados (también «Pagado»). */
    CUOTA_EDITAR("cuota_editar", "plan_pagos"),
    CUOTA_BAJA("cuota_baja", "plan_pagos"),
    ;

    val esAlta: Boolean
        get() = this == CONSULTA_ALTA || this == PLAN_ALTA || this == TRABAJO_ALTA || this == RADIOGRAFIA_ALTA || this == CUOTA_ALTA ||
            this == CUOTAS_GENERAR
    val esBaja: Boolean get() = this == PLAN_BAJA || this == TRABAJO_BAJA || this == RADIOGRAFIA_BAJA || this == CUOTA_BAJA

    /**
     * Reemplaza al envío anterior de lo mismo si ese todavía no salió: la alerta, el odontograma y las secciones de una fila
     * enteros (RF-15 de la 108), un campo del plan, la fila del trabajo. El cambio de una cuota no: lleva solo sus campos.
     */
    internal val reemplazable: Boolean
        get() = this == ALERTA || this == ODONTOGRAMA || this == PLAN_FECHA || this == PLAN_COMPLETADO || this == PLAN_TEXTO || this == TRABAJO_EDITAR ||
            this == HISTORIA_MEDICA || this == EXAMEN_CLINICO || this == EXAMEN_INTRABUCAL
}

// ---------- Ids y claves (RF-33, RF-50) ----------

/**
 * Corrección C3 (2026-12-05): marca en `paciente_extra` (`odo_reemplazo_<id odp>` → id de la web, `dirty = 0`) que deja el motor al
 * confirmar el alta de una fila o consulta creada en el dispositivo, para que la pantalla pueda seguir usando el id `odp-`.
 */
const val PREFIJO_REEMPLAZO = "odo_reemplazo_"

/** Prefijo de lo creado en el dispositivo para la web y todavía no confirmado (RF-50). Distinto de `odw-` y de los ids de la 101. */
const val PREFIJO_ODONTOLOGIA_PROPIO = "odp-"

/** Ids de lo creado en el dispositivo con la escritura: al confirmarse pasa al `odw-` de la web (RF-36). */
object IdsOdontologiaPropios {
    fun consulta(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}c$uuid"
    fun plan(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}p$uuid"
    fun trabajo(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}t$uuid"
    fun radiografia(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}r$uuid"

    /** Spec 108: una cuota del plan de pagos. */
    fun cuota(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}q$uuid"

    /** Spec 108: el envío de «Generar cuotas» (no es una fila: sus cuotas van en [cuotasDelEnvio]). */
    fun generacion(uuid: String): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}g$uuid"
}

fun esPropioOdontologia(id: Id): Boolean = id.startsWith(PREFIJO_ODONTOLOGIA_PROPIO)

/** Lo que acepta el servidor (`EnviosReglas::claveValida`). */
const val LARGO_CLAVE_DE_ENVIO = 120
val CLAVE_VALIDA = Regex("""odo:[A-Za-z0-9._-]+:[A-Za-z0-9._-]+:[a-z_]+""")

private val NO_PERMITIDO = Regex("""[^A-Za-z0-9._-]""")

/**
 * RF-33: `odo:<dispositivo>:<id local>[.<secuencia>]:<acción>`, hasta 120 caracteres. [secuencia] distingue envíos sucesivos
 * de la misma acción sobre el mismo dato (cada uno se aplica una vez en la web). Si no entra, se acorta el dispositivo.
 */
fun claveDeEnvio(dispositivo: String, idLocal: Id, accion: AccionOdontologia, secuencia: Long? = null): String {
    fun limpio(s: String) = s.replace(NO_PERMITIDO, "_").ifEmpty { "_" }
    val dato = limpio(idLocal) + (secuencia?.let { ".$it" } ?: "")
    val resto = ":$dato:${accion.codigo}"
    val lugar = (LARGO_CLAVE_DE_ENVIO - "odo:".length - resto.length).coerceAtLeast(1)
    return "odo:" + limpio(dispositivo).take(lugar) + resto
}

// ---------- El envío y su estado (RF-30) ----------

/** Cómo está un envío. Confirmado no hay: el envío confirmado sale de la cola (RF-36). */
@Serializable
sealed interface EstadoEnvioOdontologia {
    /** «Falta enviar». */
    @Serializable data object Pendiente : EstadoEnvioOdontologia

    /** «Enviando». */
    @Serializable data object Enviando : EstadoEnvioOdontologia

    /** «En espera: <motivo>» (RF-35): transitorio (reintento con esperas crecientes) o de permiso (al abrir la HC o iniciar sesión). */
    @Serializable data class EnEspera(val motivo: String, val porPermiso: Boolean) : EstadoEnvioOdontologia

    /**
     * «No se pudo enviar: <motivo>» (RF-34): no se reintenta solo; «Reintentar» o «Descartar». [yaNoExiste]: la web ya no tiene
     * la fila (`404`, RF-41): al descartar o al releer sin ella, deja de verse.
     */
    @Serializable data class Rechazado(val motivo: String, val yaNoExiste: Boolean = false) : EstadoEnvioOdontologia

    /** «La web tiene cambios más nuevos» (RF-40): «Ver lo de la web» o «Enviar igual». [version] es la de la web. */
    @Serializable data class Conflicto(val version: String?) : EstadoEnvioOdontologia

    /** El médico lo descartó: no se envía y se ve lo de la web (RF-34). */
    @Serializable data object Descartado : EstadoEnvioOdontologia
}

/**
 * Un envío de la cola: la [accion] sobre el dato [datoId] (id local: `odw-` de la web u `odp-` del dispositivo) del paciente,
 * con su consulta de referencia [consultaId] (id local; `odp-c…` mientras su alta no se confirme) y los [datos] que van en el
 * pedido, ya validados (montos con dos decimales). [orden] es el orden en que se hizo; [intentos], cuántas veces salió.
 */
@Serializable
data class EnvioOdontologia(
    val clave: String,
    val accion: AccionOdontologia,
    val pacienteId: Id,
    val datoId: Id,
    val consultaId: Id?,
    val datos: Map<String, String> = emptyMap(),
    val orden: Long,
    val estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente,
    val intentos: Int = 0,
    /**
     * Spec 008 (RF-29): el médico de la sesión que lo cargó; solo sale con su sesión. `null` en los envíos de antes de la 008
     * (se toma el de su consulta). Va en el JSON con valor por defecto: sin migración.
     */
    val medicoId: Id? = null,
    /**
     * Spec 108 (A10, RF-15, RF-17b): en las secciones de una fila, la fila del dispositivo como estaba antes de este envío, para
     * deshacerlo si el médico vuelve a eso antes de que salga. `null` en las demás acciones y en los envíos de antes (sin migración).
     */
    val anterior: FilaAnterior? = null,
) {
    /** Nunca salió: se puede cambiar o sacar sin que la web lo haya visto. */
    val sinSalir: Boolean get() = estado == EstadoEnvioOdontologia.Pendiente && intentos == 0

    /** A10: se puede sacar de la cola volviendo la fila a [anterior]: tiene la foto y no está saliendo ni resuelto por la web. */
    val deshacible: Boolean get() = anterior != null && (estado == EstadoEnvioOdontologia.Pendiente || estado is EstadoEnvioOdontologia.EnEspera)
}

/**
 * A10: la fila de una sección de una fila antes de un envío. [fila] `null`: no había (sección sin cargar); deshacer la quita.
 * La fecha va como texto `aaaa-mm-dd`.
 */
@Serializable
data class FilaAnterior(val fila: FotoDeFila? = null)

@Serializable
data class FotoDeFila(
    val consultaId: Id? = null,
    val fecha: String? = null,
    val campos: Map<String, String> = emptyMap(),
    val activo: Boolean = true,
    val remotoId: String = "",
)

// ---------- Textos (spec 104) ----------

const val MOTIVO_SIN_CONEXION = "sin conexión"
const val MOTIVO_SERVIDOR = "la web de odontología no responde"
const val MOTIVO_DEMASIADOS_PEDIDOS = "demasiados pedidos seguidos"
/** T23f (RF-35): la web todavía no tiene la escritura (ruta desconocida, o un servidor viejo con la sección apagada). */
const val MOTIVO_WEB_SIN_ESCRITURA = "la web todavía no acepta cambios desde la app"
const val MOTIVO_LICENCIA_VENCIDA = "licencia de odontología vencida"
const val MOTIVO_SESION_VENCIDA = "iniciá sesión de nuevo"
const val MOTIVO_NO_VINCULADO = "tu usuario no está vinculado con la web de odontología"
const val MOTIVO_HC_NO_HABILITADA = "historia clínica de odontología no habilitada"
const val MOTIVO_FALTA_LA_CONSULTA = "falta crear la consulta en la web"
const val MOTIVO_CONSULTA_NO_CREADA = "la consulta no se creó en la web"
const val MOTIVO_FUERA_DE_CARTERA = "el paciente ya no está en tu cartera"
const val MOTIVO_ARCHIVO_MUY_GRANDE = "el servidor no acepta archivos de ese tamaño"
const val MOTIVO_SIN_MENSAJE = "la web no lo aceptó"
/** Spec 008 (RF-29): un envío viejo sin médico y sin consulta de la que deducirlo. */
const val MOTIVO_FALTA_EL_MEDICO = "falta el médico que lo cargó"
const val TEXTO_CAMBIOS_MAS_NUEVOS = "La web tiene cambios más nuevos"

/** El texto del estado para la pantalla (RF-30). */
fun textoDelEstado(estado: EstadoEnvioOdontologia): String = when (estado) {
    EstadoEnvioOdontologia.Pendiente -> "Falta enviar"
    EstadoEnvioOdontologia.Enviando -> "Enviando"
    is EstadoEnvioOdontologia.EnEspera -> "En espera: ${estado.motivo}"
    is EstadoEnvioOdontologia.Rechazado -> "No se pudo enviar: ${estado.motivo}"
    is EstadoEnvioOdontologia.Conflicto -> TEXTO_CAMBIOS_MAS_NUEVOS
    EstadoEnvioOdontologia.Descartado -> "Descartado: no se envió a la web"
}

// ---------- Errores (RF-34, RF-35, RF-40, RF-41) ----------

/**
 * Qué hacer con un error de un envío. Transitorio (sin red, `429`, `5xx`, turnos caído, subida cortada, respuesta que no se lee)
 * → «En espera», con reintento. De permiso (licencia, sesión, vínculo, HC, o la web sin la escritura: 404/405 sin código) → «En espera» hasta abrir la HC
 * o iniciar sesión. Del dato (`422`, `404 no_encontrado`, `403 no_corresponde`, `413`) → «No se pudo enviar» con el mensaje de la web.
 * `409 conflicto` → «La web tiene cambios más nuevos».
 */
fun clasificarErrorOdontologia(error: Throwable): EstadoEnvioOdontologia {
    val e = error as? TobbException ?: return EstadoEnvioOdontologia.EnEspera(MOTIVO_SERVIDOR, porPermiso = false)
    fun espera(motivo: String) = EstadoEnvioOdontologia.EnEspera(motivo, porPermiso = false)
    fun permiso(motivo: String) = EstadoEnvioOdontologia.EnEspera(motivo, porPermiso = true)
    fun rechazo(motivo: String? = null) =
        EstadoEnvioOdontologia.Rechazado(motivo ?: e.message?.trim()?.takeIf { it.isNotEmpty() } ?: MOTIVO_SIN_MENSAJE)
    return when (e.codigo) {
        "red" -> espera(MOTIVO_SIN_CONEXION)
        "seccion_no_habilitada" -> permiso(MOTIVO_WEB_SIN_ESCRITURA)
        "licencia_vencida" -> permiso(MOTIVO_LICENCIA_VENCIDA)
        "sin_token", "token" -> permiso(MOTIVO_SESION_VENCIDA)
        "medico_no_vinculado", "medico_duplicado" -> permiso(MOTIVO_NO_VINCULADO)
        "hc_no_habilitada", "sin_permiso" -> permiso(MOTIVO_HC_NO_HABILITADA)
        "no_corresponde" -> rechazo(MOTIVO_FUERA_DE_CARTERA)
        // RF-74: más de una ficha con ese DNI (409, pero no es un conflicto de versión).
        "paciente_ambiguo" -> rechazo()
        "archivo_muy_grande" -> rechazo(MOTIVO_ARCHIVO_MUY_GRANDE)
        "no_encontrado" -> rechazo().copy(yaNoExiste = true)
        "conflicto" -> EstadoEnvioOdontologia.Conflicto(e.cuerpo?.get("version")?.jsonPrimitive?.contentOrNull)
        else -> when {
            e.status == 401 -> permiso(MOTIVO_SESION_VENCIDA)
            e.status == 429 -> espera(MOTIVO_DEMASIADOS_PEDIDOS)
            e.status == 0 || e.status >= 500 || e.status in 200..299 -> espera(MOTIVO_SERVIDOR)
            e.status == 409 -> EstadoEnvioOdontologia.Conflicto(e.cuerpo?.get("version")?.jsonPrimitive?.contentOrNull)
            e.status == 413 -> rechazo(MOTIVO_ARCHIVO_MUY_GRANDE)
            // T23f: un 404/405 sin código es una ruta que la web todavía no tiene: queda en espera, no rechazado ni borrado.
            e.status == 404 || e.status == 405 -> permiso(MOTIVO_WEB_SIN_ESCRITURA)
            else -> rechazo()
        }
    }
}

// ---------- Estados visibles y «se deja pisar» (RF-30, RF-37, RF-38) ----------

private fun EstadoEnvioOdontologia.peso(): Int = when (this) {
    is EstadoEnvioOdontologia.Conflicto -> 5
    is EstadoEnvioOdontologia.Rechazado -> 4
    is EstadoEnvioOdontologia.EnEspera -> 3
    EstadoEnvioOdontologia.Enviando -> 2
    EstadoEnvioOdontologia.Pendiente -> 1
    EstadoEnvioOdontologia.Descartado -> 0
}

/** El estado que muestra el dato [datoId]: el más importante de sus envíos vigentes; null si no tiene (es lo de la web). */
fun estadoVisible(datoId: Id, envios: List<EnvioOdontologia>): EstadoEnvioOdontologia? =
    envios.filter { it.cubre(datoId) && it.estado != EstadoEnvioOdontologia.Descartado }.maxByOrNull { it.estado.peso() }?.estado

/** Cuántos envíos del paciente faltan confirmar (para la cabecera); lo descartado no cuenta. */
fun pendientesDelPaciente(envios: List<EnvioOdontologia>): Int = envios.count { it.estado != EstadoEnvioOdontologia.Descartado }

/** RF-38: la lectura de la web reemplaza el dato solo si no tiene un envío pendiente, rechazado o en conflicto. */
fun seDejaPisar(datoId: Id, envios: List<EnvioOdontologia>): Boolean = estadoVisible(datoId, envios) == null

// ---------- Cola: juntar cambios y orden (RF-16, RF-31) ----------

/**
 * Suma [nuevo] a la [cola] del paciente juntando lo que todavía no salió (lo que salió puede estar aplicado en la web: no se toca):
 * - la baja de una fila del dispositivo cuya alta no salió saca el alta y sus cambios, sin mandar nada;
 * - el cambio de una fila cuya alta no salió se suma a los datos del alta;
 * - un cambio que reemplaza a otro igual que no salió (la alerta, el odontograma, un mismo campo del plan, la fila del trabajo,
 *   una sección de una fila de ortodoncia) le pone sus datos;
 * - spec 108: el cambio de una cuota generada cuyo «Generar cuotas» no salió se suma a esa cuota dentro de él, y su baja la saca
 *   (con la última, sale el generar entero);
 * - si no, va al final.
 */
private val SE_JUNTAN_CON_EL_ALTA =
    setOf(AccionOdontologia.PLAN_TEXTO, AccionOdontologia.PLAN_FECHA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.CUOTA_EDITAR)

fun sumarALaCola(cola: List<EnvioOdontologia>, nuevo: EnvioOdontologia): List<EnvioOdontologia> {
    // Spec 108: el cambio o la baja de una cuota generada cuyo «Generar» no salió se hace dentro de él.
    val generarSinSalir = cola.firstOrNull { it.accion == AccionOdontologia.CUOTAS_GENERAR && it.sinSalir && it.cubre(nuevo.datoId) }
    if (generarSinSalir != null && (nuevo.accion == AccionOdontologia.CUOTA_EDITAR || nuevo.accion == AccionOdontologia.CUOTA_BAJA)) {
        val cuotas = cuotasDelEnvio(generarSinSalir)
        val quedan = if (nuevo.accion == AccionOdontologia.CUOTA_BAJA) cuotas.filterNot { it.id == nuevo.datoId }
        else cuotas.map { if (it.id == nuevo.datoId) it.copy(campos = it.campos + nuevo.datos) else it }
        val sinLaCuota = if (nuevo.accion == AccionOdontologia.CUOTA_BAJA) cola.filterNot { it.datoId == nuevo.datoId } else cola
        return if (quedan.isEmpty()) sinLaCuota.filterNot { it === generarSinSalir }
        else sinLaCuota.map { if (it === generarSinSalir) it.copy(datos = it.datos + datosDeGenerar(quedan)) else it }
    }
    val altaSinSalir = cola.firstOrNull { it.datoId == nuevo.datoId && it.accion.esAlta && it.sinSalir }
    if (altaSinSalir != null && nuevo.accion.esBaja) return cola.filterNot { it.datoId == nuevo.datoId }
    // C3: solo se junta con el alta lo que el alta manda (texto y fecha del plan, la fila del trabajo); el completado del plan
    // no va en el alta y sale después de ella.
    if (altaSinSalir != null && nuevo.accion in SE_JUNTAN_CON_EL_ALTA) {
        return cola.map { if (it === altaSinSalir) it.copy(datos = it.datos + nuevo.datos) else it }
    }
    val igual = cola.lastOrNull { it.datoId == nuevo.datoId && it.accion == nuevo.accion && it.accion.reemplazable }
    if (igual != null && igual.sinSalir) {
        return cola.map { if (it === igual) it.copy(datos = nuevo.datos, consultaId = nuevo.consultaId) else it }
    }
    return cola + nuevo
}

// ---------- Generar cuotas (spec 108, RF-22, D2) ----------

/** El dato del envío de «Generar cuotas» con la lista de cuotas (JSON). */
const val DATO_CUOTAS = "cuotas"

/** Una cuota de un «Generar cuotas»: su [id] del dispositivo (`odp-q…`) y sus [campos] como los recibe la API ([camposDeCuotaNueva]). */
@Serializable
data class CuotaDelEnvio(val id: Id, val campos: Map<String, String>)

private val jsonDeLaCola = Json { ignoreUnknownKeys = true }

/** Los datos del envío de «Generar cuotas»: todas las cuotas, en el orden en que se generaron (la web las devuelve en ese orden). */
fun datosDeGenerar(cuotas: List<CuotaDelEnvio>): Map<String, String> =
    mapOf(DATO_CUOTAS to jsonDeLaCola.encodeToString(ListSerializer(CuotaDelEnvio.serializer()), cuotas))

/** Las cuotas de un «Generar cuotas»; vacía en cualquier otra acción. */
fun cuotasDelEnvio(e: EnvioOdontologia): List<CuotaDelEnvio> {
    if (e.accion != AccionOdontologia.CUOTAS_GENERAR) return emptyList()
    val texto = e.datos[DATO_CUOTAS] ?: return emptyList()
    return runCatching { jsonDeLaCola.decodeFromString(ListSerializer(CuotaDelEnvio.serializer()), texto) }.getOrDefault(emptyList())
}

/** El envío es del dato [datoId]: el suyo o, en «Generar cuotas», cualquiera de sus cuotas (RF-29: cada una muestra su estado). */
fun EnvioOdontologia.cubre(datoId: Id): Boolean =
    this.datoId == datoId || (accion == AccionOdontologia.CUOTAS_GENERAR && cuotasDelEnvio(this).any { it.id == datoId })

/** Lo que sale ahora y lo que queda frenado por su consulta, con el estado que le corresponde (RF-16). */
data class PlanDeEnvioOdontologia(val aEnviar: List<EnvioOdontologia>, val bloqueados: Map<String, EstadoEnvioOdontologia>)

/**
 * RF-16, RF-31: lo que sale de la cola de un paciente, en el orden en que se hizo, con el alta de cada consulta antes que lo que
 * cuelga de ella. Sale lo pendiente y lo que espera por una falla transitoria; lo que espera un permiso, solo con
 * [conPermisos] (al abrir la HC o iniciar sesión). Lo rechazado, en conflicto o descartado no sale solo. Lo que cuelga de una
 * consulta del dispositivo cuya alta espera queda «En espera: falta crear la consulta»; si el alta se rechazó, se descartó o no
 * está, «No se pudo enviar: la consulta no se creó en la web». Spec 104 (RF-77): la ficha del paciente nuevo sale antes que la
 * consulta que depende de ella; mientras espera, la consulta y lo que cuelga de ella quedan «En espera: falta crear la ficha»; si
 * se rechazó o se descartó, «No se pudo enviar: la ficha no se creó en la web».
 */
fun planDeEnvio(envios: List<EnvioOdontologia>, conPermisos: Boolean = false): PlanDeEnvioOdontologia {
    fun sale(e: EnvioOdontologia): Boolean = when (val s = e.estado) {
        EstadoEnvioOdontologia.Pendiente, EstadoEnvioOdontologia.Enviando -> true
        is EstadoEnvioOdontologia.EnEspera -> !s.porPermiso || conPermisos
        else -> false
    }
    val ordenados = envios.sortedBy { it.orden }
    val porClave = envios.associateBy { it.clave }
    val altas = ordenados.filter { it.accion == AccionOdontologia.CONSULTA_ALTA }.associateBy { it.datoId }
    val aEnviar = mutableListOf<EnvioOdontologia>()
    val bloqueados = mutableMapOf<String, EstadoEnvioOdontologia>()

    // Spec 104 (RF-77): cómo frena la ficha de la que depende [alta] (su clave en [DATO_FICHA]); null si no depende de ninguna,
    // ya se confirmó (salió de la cola) o sale ahora.
    fun frenoDeLaFicha(alta: EnvioOdontologia): EstadoEnvioOdontologia? {
        val ficha = alta.datos[DATO_FICHA]?.let(porClave::get) ?: return null
        return when {
            ficha.estado is EstadoEnvioOdontologia.Rechazado || ficha.estado == EstadoEnvioOdontologia.Descartado ->
                EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA)
            sale(ficha) -> null
            else -> EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_LA_FICHA, porPermiso = false)
        }
    }

    // El alta de la consulta, con su ficha antes (RF-77).
    fun sumarAlta(alta: EnvioOdontologia) {
        alta.datos[DATO_FICHA]?.let(porClave::get)?.takeIf { sale(it) && it !in aEnviar }?.let { aEnviar += it }
        if (alta !in aEnviar) aEnviar += alta
    }

    for (e in ordenados) {
        if (!sale(e) || e in aEnviar) continue
        if (e.accion == AccionOdontologia.CONSULTA_ALTA) {
            val freno = frenoDeLaFicha(e)
            if (freno != null) bloqueados[e.clave] = freno else sumarAlta(e)
            continue
        }
        val consulta = e.consultaId?.takeIf { esPropioOdontologia(it) }
        if (consulta != null) {
            val alta = altas[consulta]
            val freno = alta?.let(::frenoDeLaFicha)
            when {
                freno != null -> bloqueados[e.clave] = freno
                alta == null || alta.estado is EstadoEnvioOdontologia.Rechazado || alta.estado == EstadoEnvioOdontologia.Descartado ->
                    bloqueados[e.clave] = EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA)
                !sale(alta) -> bloqueados[e.clave] = EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_LA_CONSULTA, porPermiso = false)
                else -> {
                    sumarAlta(alta)
                    aEnviar += e
                }
            }
            continue
        }
        aEnviar += e
    }
    return PlanDeEnvioOdontologia(aEnviar, bloqueados)
}

// ---------- Qué se manda (RF-20 a RF-26) ----------

/** RF-20: la alerta «sin elegir» no se manda (101, RF-13). */
fun datosDeAlerta(alerta: Boolean?, descripcion: String): Map<String, String>? =
    alerta?.let { mapOf("alerta" to if (it) "si" else "no", "alerta_descripcion" to descripcion) }

private fun ColorCara.codigoWeb(): Int = when (this) {
    ColorCara.BLANCO -> 0
    ColorCara.AZUL -> 1
    ColorCara.ROJO -> 2
}

private fun Cruz.codigoWeb(): Int = when (this) {
    Cruz.SIN -> 0
    Cruz.ROJA -> 1
    Cruz.NEGRA -> 2
}

/**
 * RF-21: el odontograma **completo** en el formato actual de la web (todas las piezas, como lo guarda la web): `cuadrados`
 * `{"11": {"check": bool, "letras": texto|null}}` y `circulos` `{"11": {"top", "left", "right", "bottom": 0|1|2, "center":
 * {"cruz": 0|1|2, "color": 0|1|2}}}`. Es la inversa de [odontogramaDeLaWeb].
 */
fun odontogramaParaLaWeb(o: OdontogramaPaciente): Pair<JsonObject, JsonObject> {
    val cuadrados = buildJsonObject {
        for (n in PIEZAS_ODONTOGRAMA) {
            val p = o.pieza(n)
            put("$n", buildJsonObject {
                put("check", p.tilde)
                put("letras", if (p.casillero.isEmpty()) JsonNull else JsonPrimitive(p.casillero))
            })
        }
    }
    val circulos = buildJsonObject {
        for (n in PIEZAS_ODONTOGRAMA) {
            val p = o.pieza(n)
            put("$n", buildJsonObject {
                put("top", p.color(Cara.SUPERIOR).codigoWeb())
                put("left", p.color(Cara.IZQUIERDA).codigoWeb())
                put("right", p.color(Cara.DERECHA).codigoWeb())
                put("bottom", p.color(Cara.INFERIOR).codigoWeb())
                put("center", buildJsonObject {
                    put("cruz", p.cruz.codigoWeb())
                    put("color", p.color(Cara.CENTRO).codigoWeb())
                })
            })
        }
    }
    return cuadrados to circulos
}

// ---------- Montos (RF-24, RF-24b) ----------

private val MONTO_DE_ENTRADA = Regex("""(\d{0,$DIGITOS_MONTO})(?:[.,](\d{0,2}))?""")

/** RF-24: lo que queda en «Debe» o «Haber» al escribir [nuevo]: hasta 8 enteros y 2 decimales (coma o punto), sin negativos; si no, [anterior]. */
fun aceptarMontoConDecimales(nuevo: String, anterior: String): String = if (MONTO_DE_ENTRADA.matches(nuevo)) nuevo else anterior

/** Los centavos de un monto aceptado por [aceptarMontoConDecimales]; vacío vale 0. */
fun centavosDeEntrada(texto: String): Long {
    val m = MONTO_DE_ENTRADA.matchEntire(texto.trim()) ?: return 0L
    val enteros = m.groupValues[1].ifEmpty { "0" }.toLong()
    val decimales = m.groupValues[2].padEnd(2, '0').toLong()
    return enteros * 100 + decimales
}

/** El monto como lo recibe la API: punto decimal y dos decimales («1500.50», «-250.50»). */
fun montoParaLaWeb(centavos: Long): String {
    val abs = if (centavos < 0) -centavos else centavos
    val texto = "${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
    return if (centavos < 0) "-$texto" else texto
}

/** Un monto del trabajo realizado tal como va en el pedido; [sinTocar] le dice a la web que no lo valide (RF-24b). */
data class MontoAEnviar(val texto: String, val sinTocar: Boolean)

/** RF-24b: si el médico no tocó el monto y la fila tiene el [original] de la web, va ese, exacto; si no, lo cargado ([nuevo]). */
fun montoParaEnviar(nuevo: String, original: String?, tocado: Boolean): MontoAEnviar =
    if (!tocado && original != null) MontoAEnviar(original, sinTocar = true)
    else MontoAEnviar(montoParaLaWeb(centavosDeEntrada(nuevo)), sinTocar = false)

// ---------- Radiografías (RF-26) ----------

val EXTENSIONES_IMAGEN_WEB = setOf("jpg", "jpeg", "png")
val EXTENSIONES_COMPRIMIDO_WEB = setOf("zip", "rar")
const val TAMANIO_MAXIMO_COMPRIMIDO = 52_428_800L

private val FIRMA_JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
private val FIRMA_PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val FIRMAS_ZIP = listOf(byteArrayOf(0x50, 0x4B, 0x03, 0x04), byteArrayOf(0x50, 0x4B, 0x05, 0x06), byteArrayOf(0x50, 0x4B, 0x07, 0x08))
private val FIRMAS_RAR = listOf(
    byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00),
    byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00),
)

/**
 * RF-26: el primer problema de la radiografía en el orden y con los textos de la web (B), o null si se puede enviar: título y
 * descripción («Error de validación: …»), archivo, extensión, tamaño (10 MB una imagen, 50 MB un ZIP/RAR) y contenido (por los
 * primeros bytes, como la API). La web agrega a los dos últimos el tipo que detectó; acá no hay tipo.
 */
fun validarRadiografiaParaEnviar(nombre: String?, contenido: ByteArray?, titulo: String, descripcion: String): String? {
    val textos = buildList {
        if (titulo.length > LARGO_TITULO_RADIOGRAFIA) add("The titulo may not be greater than $LARGO_TITULO_RADIOGRAFIA characters.")
        if (descripcion.length > LARGO_DESCRIPCION_RADIOGRAFIA) add("The descripcion may not be greater than $LARGO_DESCRIPCION_RADIOGRAFIA characters.")
    }
    if (textos.isNotEmpty()) return "Error de validación: " + textos.joinToString(" | ")
    if (contenido == null) return "Debe seleccionar un archivo"
    val extension = nombre.orEmpty().substringAfterLast('.', "").lowercase()
    val imagen = extension in EXTENSIONES_IMAGEN_WEB
    if (!imagen && extension !in EXTENSIONES_COMPRIMIDO_WEB) {
        return "El archivo debe ser JPG, JPEG, PNG, ZIP o RAR. Extensión recibida: $extension"
    }
    val maximo = if (imagen) TAMANIO_MAXIMO_RADIOGRAFIA else TAMANIO_MAXIMO_COMPRIMIDO
    if (contenido.size > maximo) {
        return "El archivo no puede ser mayor a ${if (imagen) "10MB" else "50MB"}. Tamaño actual: ${megasComoLaWeb(contenido.size.toLong())}MB"
    }
    if (imagen && !contenido.empiezaConAlguna(listOf(FIRMA_JPEG, FIRMA_PNG))) return "El archivo no es una imagen válida"
    if (!imagen && !contenido.empiezaConAlguna(FIRMAS_ZIP + FIRMAS_RAR)) return "El archivo ZIP o RAR no es válido"
    return null
}

private fun ByteArray.empiezaConAlguna(firmas: List<ByteArray>): Boolean =
    firmas.any { f -> size >= f.size && f.indices.all { this[it] == f[it] } }
