package com.salud360.core.data.admin

import com.salud360.core.data.network.TobbException
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlin.jvm.JvmName
import kotlinx.serialization.json.JsonPrimitive

// Especialidades y consultorios de turnos en el panel del administrador (spec 007). Puro: qué se ofrece en los selectores
// (lo elegible), qué muestra la pestaña, cómo se distinguen los nombres repetidos, los avisos, la confirmación de
// «Desactivar», los motivos de los errores de turnos y qué hace el inicio de sesión con lo que ya se conoce.

/**
 * Qué vino en el último catálogo del administrador **completo y correcto** de un turnos: su [origen] (la URL del turnos) y
 * los [ids] que trajo, que son los vigentes. Una por catálogo (especialidades y consultorios); la guarda T5 en `Settings`.
 */
data class Vigencia(val origen: String?, val ids: Set<Id>)

/** Una fila de las pestañas «Especialidades» y «Consultorios»: el nombre y el estado en turnos (RF-2). */
data class FilaDelCatalogo(val id: Id, val nombre: String, val activo: Boolean, val estado: String)

/** Qué se estaba haciendo cuando turnos falló, para el texto del motivo. */
enum class AccionDeCatalogo { TRAER_CATALOGO, CREAR, CAMBIAR_ESTADO }

const val AVISO_OTRO_TURNOS = "La lista es de otro turnos: tocá Actualizar (hace falta conexión)"
const val AVISO_SIN_ESPECIALIDADES = "No hay especialidades activas en turnos. Agregá una desde la pestaña Especialidades"
const val AVISO_SIN_CONSULTORIOS = "No hay consultorios en turnos"
const val AVISO_TURNOS_SIN_EL_PEDIDO = "Este turnos todavía no permite cambiar especialidades desde la app"

// ---------- Nombre normalizado (RF-16 a RF-18) ----------

private val SIN_MARCAS = mapOf(
    'á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u',
    'à' to 'a', 'è' to 'e', 'ì' to 'i', 'ò' to 'o', 'ù' to 'u',
    'â' to 'a', 'ê' to 'e', 'î' to 'i', 'ô' to 'o', 'û' to 'u',
    'ä' to 'a', 'ë' to 'e', 'ï' to 'i', 'ö' to 'o', 'ü' to 'u',
)

private val ESPACIOS = Regex("\\s+")

/**
 * La misma regla que turnos (`EspecialidadesReglas::normalizarNombre`): sin espacios al principio ni al final, uno solo entre
 * palabras, en minúsculas y sin tildes ni diéresis. La ñ no es una tilde: queda («Peña» no es «Pena»).
 */
fun normalizarNombre(nombre: String): String =
    nombre.trim().replace(ESPACIOS, " ").lowercase().map { SIN_MARCAS[it] ?: it }.joinToString("")

// ---------- Turnos actual y vigencia (RF-1, RF-2, RF-9) ----------

/** Si dos URLs son el mismo turnos (sin importar espacios ni la barra final). */
fun mismoTurnos(a: String?, b: String?): Boolean {
    fun limpia(u: String?) = u?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
    val x = limpia(a) ?: return false
    return x == limpia(b)
}

private fun Vigencia?.delTurnos(turnosActual: String): Set<Id>? = this?.takeIf { mismoTurnos(it.origen, turnosActual) }?.ids

private fun <T> ordenadas(lista: List<T>, nombre: (T) -> String, id: (T) -> Id): List<T> =
    lista.sortedWith(compareBy<T>({ normalizarNombre(nombre(it)) }, { TobbIds.numero(id(it)) ?: Long.MAX_VALUE }, { id(it) }))

/** RF-1, RF-9: las especialidades vigentes y activas, solo si el último catálogo es del turnos actual; por nombre. */
fun elegibles(especialidades: List<EspecialidadTurnos>, vigencia: Vigencia?, turnosActual: String): List<EspecialidadTurnos> {
    val ids = vigencia.delTurnos(turnosActual) ?: return emptyList()
    return ordenadas(especialidades.filter { it.activo && it.id in ids }, { it.nombre }, { it.id })
}

/** RF-1, RF-9 (consultorios): los vigentes y activos, solo si el último catálogo es del turnos actual; por nombre. */
@JvmName("consultoriosElegibles")
fun elegibles(consultorios: List<Consultorio>, vigencia: Vigencia?, turnosActual: String): List<Consultorio> {
    val ids = vigencia.delTurnos(turnosActual) ?: return emptyList()
    return ordenadas(consultorios.filter { it.activo && it.id in ids }, { it.nombre }, { it.id })
}

/** RF-2: las especialidades vigentes del turnos actual, activas e inactivas, con su estado («Activa» / «Inactiva»). */
fun filasDeLaPestania(especialidades: List<EspecialidadTurnos>, vigencia: Vigencia?, turnosActual: String): List<FilaDelCatalogo> {
    val ids = vigencia.delTurnos(turnosActual) ?: return emptyList()
    return ordenadas(especialidades.filter { it.id in ids }, { it.nombre }, { it.id })
        .map { FilaDelCatalogo(it.id, it.nombre, it.activo, if (it.activo) "Activa" else "Inactiva") }
}

/** RF-34: los consultorios vigentes del turnos actual, activos e inactivos, con sus datos (la pestaña muestra dirección y teléfono). */
fun consultoriosDeLaPestania(consultorios: List<Consultorio>, vigencia: Vigencia?, turnosActual: String): List<Consultorio> {
    val ids = vigencia.delTurnos(turnosActual) ?: return emptyList()
    return ordenadas(consultorios.filter { it.id in ids }, { it.nombre }, { it.id })
}

/** RF-9: el aviso de la pestaña y del alta cuando el último catálogo es de otro turnos; sin ningún catálogo, ninguno. */
fun avisoDeOtroTurnos(vigencia: Vigencia?, turnosActual: String): String? =
    if (vigencia?.origen != null && !mismoTurnos(vigencia.origen, turnosActual)) AVISO_OTRO_TURNOS else null

// ---------- Etiquetas distinguibles (RF-10) ----------

/**
 * RF-10: la etiqueta de cada elemento por su id. Los de nombre único, su nombre; los de nombre repetido (normalizado),
 * «Nombre (1)», «Nombre (2)» en el orden en que los informa turnos (su número de turnos).
 */
fun etiquetasDistinguibles(especialidades: List<EspecialidadTurnos>): Map<Id, String> =
    etiquetas(especialidades, { it.id }, { it.nombre })

@JvmName("etiquetasDeConsultorios")
fun etiquetasDistinguibles(consultorios: List<Consultorio>): Map<Id, String> = etiquetas(consultorios, { it.id }, { it.nombre })

private fun <T> etiquetas(lista: List<T>, id: (T) -> Id, nombre: (T) -> String): Map<Id, String> {
    val repetidos = lista.groupBy { normalizarNombre(nombre(it)) }
    val numero = mutableMapOf<Id, Int>()
    repetidos.values.filter { it.size > 1 }.forEach { grupo ->
        grupo.sortedWith(compareBy<T>({ TobbIds.numero(id(it)) ?: Long.MAX_VALUE }, { id(it) }))
            .forEachIndexed { i, e -> numero[id(e)] = i + 1 }
    }
    return lista.associate { e ->
        val base = nombre(e).trim()
        id(e) to (numero[id(e)]?.let { "$base ($it)" } ?: base)
    }
}

// ---------- Lo elegido y los avisos del alta (RF-11, RF-12, RF-16) ----------

/** RF-10, RF-11: lo elegido vale por su identidad y tiene que estar entre los elegibles. */
fun esElegible(id: Id?, elegibles: List<EspecialidadTurnos>): Boolean = id != null && elegibles.any { it.id == id }

@JvmName("esConsultorioElegible")
fun esElegible(id: Id?, elegibles: List<Consultorio>): Boolean = id != null && elegibles.any { it.id == id }

fun avisoEspecialidadNoElegible(nombre: String): String =
    "La especialidad «$nombre» no está disponible en turnos: tocá Actualizar en Especialidades o agregala desde ahí"

fun avisoConsultorioNoElegible(nombre: String): String = "El consultorio «$nombre» no está en turnos: tocá Actualizar"

/**
 * RF-12: el aviso que frena el alta de un **médico** sin especialidades (primero) o sin consultorios elegibles. El alta de
 * una secretaria o de un administrador no se frena: null.
 */
fun avisoSinElegibles(rol: Rol, hayEspecialidades: Boolean, hayConsultorios: Boolean): String? = when {
    rol != Rol.MEDICO -> null
    !hayEspecialidades -> AVISO_SIN_ESPECIALIDADES
    !hayConsultorios -> AVISO_SIN_CONSULTORIOS
    else -> null
}

/** RF-16: la elegible (vigente y activa) con el mismo nombre normalizado, si la hay: entonces no se pide nada a turnos. */
fun duplicadoLocal(nombre: String, elegibles: List<EspecialidadTurnos>): EspecialidadTurnos? {
    val buscado = normalizarNombre(nombre)
    return elegibles.firstOrNull { normalizarNombre(it.nombre) == buscado }
}

fun avisoDuplicadoLocal(nombreExistente: String): String = "Ya existe la especialidad «$nombreExistente»"

// ---------- Confirmación de «Desactivar» (RF-25) ----------

/**
 * RF-25: la cantidad de médicos activos es la que informa turnos ([cantidadTurnos]) y, si no la informa, la de la copia del
 * dispositivo ([cantidadLocal]); el texto dice de dónde sale.
 */
fun textoConfirmacionDesactivar(nombre: String, cantidadTurnos: Int?, cantidadLocal: Int): String {
    val cantidad = if (cantidadTurnos != null) "$cantidadTurnos, según turnos" else "$cantidadLocal, según este dispositivo"
    return "Los pacientes no van a poder elegir «$nombre» para pedir turno y no se va a poder asignar a médicos nuevos. " +
        "Los médicos activos que ya la tienen ($cantidad) no cambian."
}

// ---------- Motivos de los errores de turnos (RF-6, RF-18 a RF-20, RF-27, RF-28) ----------

/**
 * RF-20: el 404 de un turnos que no tiene el pedido viene **sin** código (distinto de `especialidad_no_encontrada`). También
 * el `sin_ruta` con que `AgendaTurnosOnline` envuelve ese 404 (o un 405) en otros pedidos.
 */
fun esRutaNoEncontrada(e: Throwable): Boolean =
    e is TobbException && ((e.status == 404 && e.codigo.isNullOrBlank()) || ((e.status == 404 || e.status == 405) && e.codigo == "sin_ruta"))

private fun esSinConexion(e: TobbException) = e.codigo == "red" || (e.status == 0 && e.codigo == null)

private fun esSesionVencida(e: TobbException) = e.status == 401 || e.codigo == "token" || e.codigo == "sin_token"

/**
 * El texto para mostrar cuando turnos no hizo lo pedido. [nombre] es el de la especialidad (para los avisos que la
 * nombran); con [AccionDeCatalogo.TRAER_CATALOGO], «No se pudo actualizar la lista de turnos: <motivo>» (RF-6).
 */
fun motivoDeTurnos(e: Throwable, accion: AccionDeCatalogo, nombre: String?): String {
    if (esRutaNoEncontrada(e)) return AVISO_TURNOS_SIN_EL_PEDIDO
    val mensaje = e.message?.trim()?.takeIf { it.isNotEmpty() } ?: "error"
    if (e !is TobbException) return if (accion == AccionDeCatalogo.TRAER_CATALOGO) "No se pudo actualizar la lista de turnos: $mensaje" else mensaje
    return when (accion) {
        AccionDeCatalogo.TRAER_CATALOGO -> "No se pudo actualizar la lista de turnos: " + when {
            esSinConexion(e) -> "sin conexión"
            esSesionVencida(e) -> "sesión vencida, volvé a iniciar sesión"
            e.codigo == "sin_permiso" -> "solo el administrador puede ver esta lista"
            else -> mensaje
        }
        AccionDeCatalogo.CREAR, AccionDeCatalogo.CAMBIAR_ESTADO -> when {
            esSinConexion(e) ->
                if (accion == AccionDeCatalogo.CREAR) "Sin conexión: la especialidad no se creó" else "Sin conexión: no se cambió la especialidad"
            esSesionVencida(e) -> "Sesión vencida: volvé a iniciar sesión"
            e.codigo == "sin_permiso" -> "Solo el administrador puede hacer esto en turnos"
            e.codigo == "duplicado" -> "Ya existe la especialidad «${nombre.orEmpty()}» en turnos"
            e.codigo == "especialidad_no_encontrada" -> "La especialidad «${nombre.orEmpty()}» ya no existe en turnos"
            else -> mensaje
        }
    }
}

// ---------- Inicio de sesión (RF-5) ----------

/**
 * RF-5: lo que llega del médico al iniciar sesión (o al refrescar el perfil) no cambia el estado de lo que el dispositivo
 * ya conoce; si es vigente, tampoco el nombre. Lo desconocido ([previa] null) entra tal cual, no vigente, para mostrar su
 * nombre en la tarjeta del médico.
 */
fun fusionarDelInicioDeSesion(previa: EspecialidadTurnos?, informada: EspecialidadTurnos, vigente: Boolean): EspecialidadTurnos = when {
    previa == null -> informada
    vigente -> previa
    else -> previa.copy(nombre = informada.nombre)
}

/** RF-5 (consultorios): igual; no vigente, se actualizan nombre, dirección y teléfono, nunca el estado. */
fun fusionarDelInicioDeSesion(previa: Consultorio?, informada: Consultorio, vigente: Boolean): Consultorio = when {
    previa == null -> informada
    vigente -> previa
    else -> previa.copy(nombre = informada.nombre, direccion = informada.direccion, telefono = informada.telefono)
}

// ---------- T6b: consultorios (RF-35, RF-37, RF-38, RF-40, RF-41, RF-43) ----------

const val AVISO_TELEFONO = "El teléfono tiene que tener solo números"
const val AVISO_TURNOS_SIN_EL_PEDIDO_CONSULTORIOS = "Este turnos todavía no permite cambiar consultorios desde la app"

/** Máximo de dígitos del teléfono (la columna de turnos es `bigint`; la misma regla que turnos). */
const val MAXIMO_DIGITOS_TELEFONO = 15

/** Máximo de nombre y dirección que pide la spec; turnos aplica el largo real de sus columnas (y lo dice en su mensaje). */
const val MAXIMO_TEXTO_CONSULTORIO = 255

private val SEPARADORES_DE_TELEFONO = setOf(' ', '\t', '-', '(', ')')

/** RF-35: sin espacios, guiones ni paréntesis, tiene que quedar solo dígitos, hasta 15; si no, null. */
fun limpiarTelefono(texto: String): String? {
    val limpio = texto.trim().filterNot { it in SEPARADORES_DE_TELEFONO }
    return limpio.takeIf { it.isNotEmpty() && it.length <= MAXIMO_DIGITOS_TELEFONO && it.all { c -> c in '0'..'9' } }
}

/** RF-35: el aviso del campo «Teléfono» si tiene otra cosa que dígitos; vacío, ninguno (el botón queda quieto). */
fun avisoDelTelefono(texto: String): String? = if (texto.isBlank() || limpiarTelefono(texto) != null) null else AVISO_TELEFONO

/** Los datos de «Nuevo consultorio» como se mandan a turnos. */
data class DatosDeConsultorio(val nombre: String, val direccion: String, val telefono: String)

/** RF-35: los tres campos obligatorios, nombre y dirección hasta 255 y un teléfono válido; si falta algo, null (no se puede tocar «Agregar en turnos»). */
fun datosDeConsultorio(nombre: String, direccion: String, telefono: String): DatosDeConsultorio? {
    val n = nombre.trim().replace(ESPACIOS, " ")
    val d = direccion.trim().replace(ESPACIOS, " ")
    val t = limpiarTelefono(telefono) ?: return null
    if (n.isEmpty() || d.isEmpty() || n.length > MAXIMO_TEXTO_CONSULTORIO || d.length > MAXIMO_TEXTO_CONSULTORIO) return null
    return DatosDeConsultorio(n, d, t)
}

/** RF-37: el consultorio elegible con el mismo nombre normalizado, si lo hay: entonces no se pide nada a turnos. */
@JvmName("consultorioDuplicadoLocal")
fun duplicadoLocal(nombre: String, elegibles: List<Consultorio>): Consultorio? {
    val buscado = normalizarNombre(nombre)
    return elegibles.firstOrNull { normalizarNombre(it.nombre) == buscado }
}

fun avisoConsultorioDuplicadoLocal(nombreExistente: String): String = "Ya existe el consultorio «$nombreExistente»"

fun avisoConsultorioAgregado(nombre: String): String = "Consultorio «$nombre» agregado en turnos"

fun avisoConsultorioReactivado(nombre: String): String =
    "Se reactivó el consultorio «$nombre» en turnos, con la dirección y el teléfono que tenía"

/**
 * RF-40: las cantidades son las que informa turnos ([secretariasTurnos], [medicosTurnos]); si no informa las dos, las de la
 * copia del dispositivo. El texto dice de dónde salen.
 */
fun textoConfirmacionDesactivarConsultorio(
    nombre: String,
    secretariasTurnos: Int?,
    medicosTurnos: Int?,
    secretariasLocal: Int,
    medicosLocal: Int,
): String {
    val deTurnos = secretariasTurnos != null && medicosTurnos != null
    val secretarias = if (deTurnos) secretariasTurnos else secretariasLocal
    val medicos = if (deTurnos) medicosTurnos else medicosLocal
    return "Los pacientes no van a poder elegir «$nombre» para pedir turno y no se va a poder asignar a médicos nuevos. " +
        "Las secretarias vinculadas ($secretarias) dejan de verlo. Los médicos que atienden ahí ($medicos) y sus turnos no cambian. " +
        "(${if (deTurnos) "según turnos" else "según este dispositivo"})"
}

/**
 * RF-41, RF-43: el texto para mostrar cuando turnos no hizo lo pedido con un consultorio. `con_turnos` usa la cantidad que
 * manda turnos en el cuerpo (`turnos_por_delante`); sin ella, su mensaje.
 */
fun motivoDeTurnosConsultorio(e: Throwable, accion: AccionDeCatalogo, nombre: String?): String {
    if (esRutaNoEncontrada(e)) return AVISO_TURNOS_SIN_EL_PEDIDO_CONSULTORIOS
    if (e !is TobbException || accion == AccionDeCatalogo.TRAER_CATALOGO) return motivoDeTurnos(e, accion, nombre)
    val mensaje = e.message?.trim()?.takeIf { it.isNotEmpty() } ?: "error"
    return when {
        esSinConexion(e) -> if (accion == AccionDeCatalogo.CREAR) "Sin conexión: el consultorio no se creó" else "Sin conexión: no se cambió el consultorio"
        e.codigo == "duplicado" -> "Ya existe el consultorio «${nombre.orEmpty()}» en turnos"
        e.codigo == "consultorio_no_encontrado" -> "El consultorio «${nombre.orEmpty()}» ya no existe en turnos"
        e.codigo == "con_turnos" -> turnosPorDelante(e)
            ?.let { "«${nombre.orEmpty()}» tiene $it turnos por delante: no se puede desactivar hasta que no tenga turnos pendientes" }
            ?: mensaje
        else -> motivoDeTurnos(e, accion, nombre)
    }
}

// ---------- Spec 010, cambio del 2026-12-28: editar nombre, dirección y teléfono (RF-57 a RF-60) ----------

/** RF-60: turnos viejo, sin `PUT consultorios/{id}` (404 sin `codigo`). */
const val AVISO_TURNOS_SIN_EL_PEDIDO_DATOS = "Este turnos todavía no permite editar el nombre, la dirección o el teléfono desde la app"

/** El motivo de un rechazo al guardar los datos, y el campo que turnos marcó (si lo marcó). */
data class MotivoAlEditarDatos(val texto: String, val campo: com.salud360.core.data.consultorio.CampoDeDatos? = null)

/**
 * RF-58 y RF-59: el texto para mostrar cuando turnos no guardó los datos de [nombre] (el consultorio como lo tiene la app).
 * En `duplicado` nombra el existente que manda turnos (o, sin él, [nombre]); en `datos_invalidos`, el campo y el mensaje de
 * turnos (que trae el largo real de su columna).
 */
fun motivoAlEditarDatos(e: Throwable, nombre: String): MotivoAlEditarDatos {
    if (esRutaNoEncontrada(e)) return MotivoAlEditarDatos(AVISO_TURNOS_SIN_EL_PEDIDO_DATOS)
    val t = e as? TobbException ?: return MotivoAlEditarDatos("Turnos no pudo guardar los datos: ${e.message ?: "error"}")
    val mensaje = t.message?.trim()?.takeIf { it.isNotEmpty() } ?: "error ${t.status}"
    return when {
        esSinConexion(t) -> MotivoAlEditarDatos("Sin conexión con turnos: no se cambió nada")
        t.codigo == "sin_permiso" -> MotivoAlEditarDatos("Solo el administrador puede editar consultorios")
        t.codigo == "consultorio_no_encontrado" -> MotivoAlEditarDatos("El consultorio «$nombre» ya no existe en turnos")
        t.codigo == "consultorio_inactivo" -> MotivoAlEditarDatos("«$nombre» está inactivo: activalo para cambiar sus datos, el estilo o el ícono")
        t.codigo == "duplicado" -> MotivoAlEditarDatos("Ya existe el consultorio «${nombreDelCuerpo(t, "consultorio") ?: nombre.trim()}» en turnos")
        t.codigo == "datos_invalidos" -> {
            val campo = when ((t.cuerpo?.get("campo") as? JsonPrimitive)?.content) {
                "nombre" -> com.salud360.core.data.consultorio.CampoDeDatos.NOMBRE
                "direccion" -> com.salud360.core.data.consultorio.CampoDeDatos.DIRECCION
                "telefono" -> com.salud360.core.data.consultorio.CampoDeDatos.TELEFONO
                else -> null
            }
            val que = when (campo) {
                com.salud360.core.data.consultorio.CampoDeDatos.NOMBRE -> "el nombre"
                com.salud360.core.data.consultorio.CampoDeDatos.DIRECCION -> "la dirección"
                com.salud360.core.data.consultorio.CampoDeDatos.TELEFONO -> "el teléfono"
                null -> "los datos"
            }
            MotivoAlEditarDatos("Turnos no aceptó $que: $mensaje", campo)
        }
        else -> MotivoAlEditarDatos("Turnos no pudo guardar los datos: $mensaje")
    }
}

private fun turnosPorDelante(e: TobbException): Int? =
    (e.cuerpo?.get("turnos_por_delante") as? JsonPrimitive)?.content?.toIntOrNull()

// ---------- T8: selectores por identidad y validación del alta (RF-1, RF-9 a RF-12) ----------

/** Una opción de un selector: la identidad y la etiqueta que se muestra (distinguible si el nombre se repite). */
data class OpcionDelSelector(val id: Id, val etiqueta: String)

/** RF-1, RF-10: las opciones de los elegibles, en su orden, con etiquetas distinguibles. */
fun opcionesDelSelector(elegibles: List<EspecialidadTurnos>): List<OpcionDelSelector> {
    val etiquetas = etiquetasDistinguibles(elegibles)
    return elegibles.map { OpcionDelSelector(it.id, etiquetas.getValue(it.id)) }
}

@JvmName("opcionesDeConsultorios")
fun opcionesDelSelector(elegibles: List<Consultorio>): List<OpcionDelSelector> {
    val etiquetas = etiquetasDistinguibles(elegibles)
    return elegibles.map { OpcionDelSelector(it.id, etiquetas.getValue(it.id)) }
}

/** RF-10: la identidad de la etiqueta elegida (nunca se busca por nombre). */
fun idDeEtiqueta(etiqueta: String?, opciones: List<OpcionDelSelector>): Id? = opciones.firstOrNull { it.etiqueta == etiqueta }?.id

/**
 * Lo que muestra el selector para [id]: su etiqueta si es elegible; si ya no lo es (RF-7, la tarjeta de un médico que la
 * tenía), su nombre con «(no disponible en turnos)»; sin dato, null.
 */
fun valorDelSelector(id: Id?, opciones: List<OpcionDelSelector>, nombres: Map<Id, String>): String? {
    if (id == null) return null
    opciones.firstOrNull { it.id == id }?.let { return it.etiqueta }
    return nombres[id]?.let { "$it (no disponible en turnos)" }
}

/**
 * RF-11, RF-12: el aviso que frena el alta antes de mandar nada a turnos, o null si se puede mandar. Para un médico: sin
 * elegibles, el de RF-12; con algo elegido que no es elegible, el de RF-11 (con el nombre de [nombres], o el id). Para una
 * secretaria o un administrador, ninguno.
 */
fun avisoAntesDeCrear(
    rol: Rol,
    especialidadId: Id?,
    consultorioId: Id?,
    especialidades: List<EspecialidadTurnos>,
    consultorios: List<Consultorio>,
    nombres: Map<Id, String>,
): String? {
    if (rol != Rol.MEDICO) return null
    avisoSinElegibles(rol, especialidades.isNotEmpty(), consultorios.isNotEmpty())?.let { return it }
    if (especialidadId != null) avisoAlCambiarEspecialidad(especialidadId, especialidades, nombres)?.let { return it }
    if (consultorioId != null) avisoAlCambiarConsultorio(consultorioId, consultorios, nombres)?.let { return it }
    return null
}

/** RF-11: al cambiar la especialidad de la tarjeta, el aviso si lo elegido no es elegible (no se guarda nada). */
fun avisoAlCambiarEspecialidad(id: Id, elegibles: List<EspecialidadTurnos>, nombres: Map<Id, String>): String? =
    if (esElegible(id, elegibles)) null else avisoEspecialidadNoElegible(nombres[id] ?: id)

/** RF-11: ídem para el consultorio. */
fun avisoAlCambiarConsultorio(id: Id, elegibles: List<Consultorio>, nombres: Map<Id, String>): String? =
    if (esElegible(id, elegibles)) null else avisoConsultorioNoElegible(nombres[id] ?: id)

