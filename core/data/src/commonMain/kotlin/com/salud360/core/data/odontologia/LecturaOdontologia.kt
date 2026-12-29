package com.salud360.core.data.odontologia

import com.salud360.core.model.Id
import com.salud360.core.model.hc.EstadoConsulta
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours

// Lectura de la HC de odontología desde la web (spec 102). Puro: ids propios de lo traído, qué se ve mientras rija la
// lectura, estado y fechas de las consultas de la web, y las marcas de tiempo de la web pasadas a hora de Argentina.

/** Prefijo de todo lo traído de la web de odontología (RF-55). Distinto de los ids del dispositivo y de `hcc-` (HC general). */
const val PREFIJO_ODONTOLOGIA_WEB = "odw-"

/**
 * RF-50: la HC de odontología es de solo lectura y muestra solo lo de la web, hasta que exista la spec de escritura. Lo
 * cargado en el dispositivo con la 101 queda guardado, oculto (RF-51 a RF-53).
 */
const val LECTURA_ACTIVA = true

/**
 * Ids estables de lo traído (RF-55): traer lo mismo dos veces da el mismo id, así que no se duplica. Las filas usan el id de
 * la web; la alerta y el odontograma (uno por paciente), el id de la ficha de la web.
 */
object IdsOdontologiaWeb {
    fun consulta(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}c$remotoId"
    fun plan(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}p$remotoId"
    fun trabajo(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}t$remotoId"
    fun radiografia(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}r$remotoId"

    /** La fila de `archivo` de una radiografía de la web (la imagen o el ZIP/RAR, cuando se baja). */
    fun archivoRadiografia(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}f$remotoId"
    fun alerta(fichaWebId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}alerta-$fichaWebId"
    fun odontograma(fichaWebId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}odontograma-$fichaWebId"

    /** Spec 105: las secciones de ortodoncia de una sola fila, como la alerta, van por ficha; cada cuota, por su id de la web. */
    fun historiaMedica(fichaWebId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}historia_medica-$fichaWebId"
    fun examenClinico(fichaWebId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}examen_clinico-$fichaWebId"
    fun examenIntrabucal(fichaWebId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}examen_intrabucal-$fichaWebId"
    fun cuota(remotoId: Long): Id = "${PREFIJO_ODONTOLOGIA_WEB}q$remotoId"
}

private val TIPOS_DE_FILA = setOf('c', 'p', 't', 'r', 'f', 'q')

fun esDeLaWebOdontologia(id: Id): Boolean = id.startsWith(PREFIJO_ODONTOLOGIA_WEB)

/** El id de la web de una consulta o fila traída (`odw-c42` → 42); `null` si no es uno de esos. */
fun remotoIdDeLaWeb(id: Id): Long? {
    if (!esDeLaWebOdontologia(id)) return null
    val resto = id.removePrefix(PREFIJO_ODONTOLOGIA_WEB)
    if (resto.length < 2 || resto[0] !in TIPOS_DE_FILA || resto.drop(1).any { it !in '0'..'9' }) return null
    return resto.drop(1).toLongOrNull()
}

/**
 * RF-52 y RF-53: mientras rija la lectura, solo se ve lo traído de la web; lo del dispositivo queda oculto, sin borrarse. Spec 104
 * (RF-50): también lo creado en el dispositivo para la web (`odp-`), que todavía espera su confirmación.
 */
fun visibleEnLectura(id: Id, lecturaActiva: Boolean = LECTURA_ACTIVA): Boolean =
    !lecturaActiva || esDeLaWebOdontologia(id) || esPropioOdontologia(id)

// ---------- Consultas de la web (RF-41) ----------

private const val ACTIVO_EN_CURSO = 2
private const val ESTADO_EN_CURSO = "en_curso"

/** En curso en la web (`activo` 2) es una consulta abierta, que se muestra «En curso»; si no, cerrada. Manda `activo`. */
fun estadoDeConsultaWeb(estado: String, activo: Int): EstadoConsulta = when {
    activo == ACTIVO_EN_CURSO -> EstadoConsulta.ABIERTA
    activo == 1 -> EstadoConsulta.CERRADA
    estado == ESTADO_EN_CURSO -> EstadoConsulta.ABIERTA
    else -> EstadoConsulta.CERRADA
}

/** La fecha de la consulta en hora de Argentina: la `fecha` que manda la web o, si no sirve, el día de `creada`. */
fun fechaDeConsultaWeb(fecha: String?, creada: String?): LocalDate? =
    diaDeLaWeb(fecha) ?: creadaDeConsultaWeb(creada)?.date

/** `creada` de una consulta (`aaaa-mm-dd hh:mm:ss`), que la web ya manda en hora de Argentina. */
fun creadaDeConsultaWeb(creada: String?): LocalDateTime? = marcaDeLaWeb(creada)

/** Una consulta de la web como la lista la app. */
data class ConsultaWebLeida(
    val remotoId: Long,
    val estado: EstadoConsulta,
    val fecha: LocalDate?,
    val creada: LocalDateTime?,
) {
    val id: Id get() = IdsOdontologiaWeb.consulta(remotoId)
    val enCurso: Boolean get() = estado == EstadoConsulta.ABIERTA
}

fun consultaWebLeida(remotoId: Long, estado: String, activo: Int, fecha: String?, creada: String?): ConsultaWebLeida =
    ConsultaWebLeida(remotoId, estadoDeConsultaWeb(estado, activo), fechaDeConsultaWeb(fecha, creada), creadaDeConsultaWeb(creada))

/**
 * RF-41: de la más nueva a la más vieja por la fecha de creación (si falta, por el día) y, a igual fecha, por id
 * descendente; las que no tienen fecha, al final.
 */
fun ordenarConsultasWeb(consultas: List<ConsultaWebLeida>): List<ConsultaWebLeida> =
    consultas.sortedWith(
        compareByDescending<ConsultaWebLeida, LocalDateTime?>(nullsFirst()) { it.creada ?: it.fecha?.atTime(0, 0) }
            .thenByDescending { it.remotoId },
    )

// ---------- Marcas de tiempo de la web ----------

/** Argentina está en UTC−3 todo el año (sin horario de verano desde 2009): no hace falta la base de zonas, que la web no trae. */
private val DIFERENCIA_ARGENTINA = 3.hours

/**
 * Una marca de la web en UTC (`created_at`, `aaaa-mm-dd hh:mm:ss`, como la guarda Laravel) en hora de Argentina; `null` si no
 * se entiende. Para la fecha y hora de carga de una radiografía (RF-45).
 */
fun utcAArgentina(marca: String?): LocalDateTime? {
    val utc = marcaDeLaWeb(marca) ?: return null
    return (utc.toInstant(TimeZone.UTC) - DIFERENCIA_ARGENTINA).toLocalDateTime(TimeZone.UTC)
}

private val MARCA = Regex("""(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2})""")

/** `aaaa-mm-dd hh:mm:ss` tal cual, o `null` (incluida la fecha en ceros y las imposibles). */
private fun marcaDeLaWeb(texto: String?): LocalDateTime? {
    val m = MARCA.matchEntire(texto?.trim().orEmpty()) ?: return null
    val (a, me, d, h, mi, s) = m.destructured
    return runCatching { LocalDateTime(a.toInt(), me.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt()) }.getOrNull()
}

/** `aaaa-mm-dd` de la web, o `null`. */
internal fun diaDeLaWeb(texto: String?): LocalDate? {
    val t = texto?.trim().orEmpty()
    if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(t)) return null
    return runCatching { LocalDate.parse(t) }.getOrNull()
}

/** El instante (ms desde 1970) de una marca de la web en UTC; `null` si no se entiende. Sirve de orden de carga. */
internal fun instanteDeLaWeb(marca: String?): Long? = marcaDeLaWeb(marca)?.toInstant(TimeZone.UTC)?.toEpochMilliseconds()

/** El día de hoy en Argentina para el instante [ms]. */
internal fun hoyEnArgentina(ms: Long): LocalDate =
    (kotlin.time.Instant.fromEpochMilliseconds(ms) - DIFERENCIA_ARGENTINA).toLocalDateTime(TimeZone.UTC).date

/**
 * Lo traído de la web que dejó de venir (RF-58), para las marcas «Ya no figura en la web» de las secciones: la alerta, el
 * odontograma y las filas (plan, trabajo realizado, radiografías) por su id `odw-…`.
 */
data class AusenciasOdontologia(val alerta: Boolean = false, val odontograma: Boolean = false, val ids: Set<String> = emptySet()) {
    fun fila(id: String): Boolean = id in ids
}
