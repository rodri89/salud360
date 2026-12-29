package com.salud360.core.data.hcgeneral

import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionCatalogoRemota
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc
import kotlinx.serialization.Serializable

/** Largo máximo de los nombres de perfil, pestaña y sección (`PerfilesService::LARGO_NOMBRE` de hclinica). */
const val LARGO_NOMBRE_PERFIL = 60

/**
 * Un error de validación de un perfil: la misma forma que `errores` en el 422 `validacion` de hclinica, así la
 * pantalla muestra igual los de la app y los del servidor. [campo] dice dónde (`nombre`, `pestanias.1.nombre`,
 * `pestanias.1.secciones.0.seccion`...) y [mensaje] qué corregir.
 */
@Serializable
data class ErrorPerfil(val campo: String, val mensaje: String)

/**
 * Reglas de un perfil antes de mandarlo (RF-2, RF-4, RF-8, RF-9): espejo de `PerfilesService::validar` de hclinica,
 * con los mismos `campo` y las repeticiones marcadas en la segunda aparición. La autoridad es el servidor; esto avisa
 * antes. Los nombres de perfil y de pestaña se comparan además sin tildes (el servidor no, pero el `unique` de su
 * base sí y contesta 422 igual).
 *
 * [otrosNombres]: los de los demás perfiles (al editar, sin el propio). [catalogoIds]: los del catálogo **remoto**
 * (`config/catalogo`), no los de la app: una sección que la app no sabe mostrar sigue siendo válida (RF-16).
 * [reglas]: las de la historia clínica del perfil (spec 106); por defecto, las de clínica.
 */
fun validarPerfil(
    perfil: PerfilHc,
    otrosNombres: Collection<String>,
    catalogoIds: Collection<String>,
    reglas: ReglasPerfil = ReglasPerfilClinica,
): List<ErrorPerfil> {
    val errores = mutableListOf<ErrorPerfil>()
    fun agregar(campo: String, mensaje: String) {
        errores += ErrorPerfil(campo, mensaje)
    }

    val nombre = perfil.nombre.trim()
    val errorNombre = errorDeNombre(nombre, "El nombre del perfil")
    if (errorNombre != null) {
        agregar("nombre", errorNombre)
    } else {
        val clave = claveDeNombre(nombre)
        otrosNombres.firstOrNull { claveDeNombre(it) == clave }?.let { otro ->
            agregar("nombre", "Ya hay otro perfil llamado \"${otro.trim()}\": elegí otro nombre.")
        }
    }

    // Odontología (spec 106, RF-13): una sola pestaña, como `PerfilesReglas::validar` de la web, que corta ahí.
    if (!reglas.editaPestanias && perfil.pestanias.size > 1) {
        agregar("pestanias", "Los perfiles de odontología tienen una sola pestaña, «${reglas.pestaniaUnica}».")
        return errores
    }

    val nombresPestanias = mutableSetOf<String>()
    val seccionesVistas = mutableSetOf<String>()
    var cantidadSecciones = 0
    perfil.pestanias.forEachIndexed { i, pestania ->
        // La pestaña única no se edita ni la mira la web: su nombre no se valida.
        val nombrePestania = pestania.nombre.trim()
        val errorPestania = if (reglas.editaPestanias) errorDeNombre(nombrePestania, "El nombre de la pestaña") else null
        if (errorPestania != null) {
            agregar("pestanias.$i.nombre", errorPestania)
        } else if (reglas.editaPestanias && !nombresPestanias.add(claveDeNombre(nombrePestania))) {
            agregar(
                "pestanias.$i.nombre",
                "Ya hay otra pestaña llamada \"$nombrePestania\" en este perfil: cambiá el nombre de una.",
            )
        }

        pestania.secciones.forEachIndexed { j, seccion ->
            cantidadSecciones++
            val lugar = "pestanias.$i.secciones.$j"
            val nombreSeccion = seccion.nombre.trim()

            errorDeNombre(nombreSeccion, "El nombre de la sección")?.let { agregar("$lugar.nombre", it) }

            if (seccion.seccion !in catalogoIds) {
                agregar("$lugar.seccion", "La sección no está en el catálogo: elegí una de la lista.")
            } else if (!seccionesVistas.add(seccion.seccion)) {
                // El servidor nombra la sección con el nombre del catálogo; acá solo están los ids, así que va el
                // nombre que le puso el administrador (el que ve en pantalla).
                val cual = nombreSeccion.ifEmpty { seccion.seccion }
                val como = if (reglas.editaPestanias) "dejala en una sola pestaña." else "dejala una sola vez."
                agregar("$lugar.seccion", "La sección \"$cual\" está dos veces en el perfil: $como")
            }

            if (!reglas.eligeTipos) {
                if (seccion.tipos != reglas.tipos) {
                    agregar(lugar, "La sección va solo en Consulta: las de odontología no tienen telemedicina.")
                }
            } else if (seccion.tipos.isEmpty()) {
                agregar(lugar, "La sección no está marcada para ningún tipo: marcá Consulta, Telemedicina o las dos.")
            }
        }
    }

    if (cantidadSecciones == 0) {
        val donde = if (reglas.editaPestanias) " en alguna pestaña" else ""
        agregar("pestanias", "El perfil no tiene secciones: agregá al menos una$donde.")
    }
    return errores
}

/**
 * Lo que cambia entre los perfiles de cada historia clínica (spec 106). Clínica: pestañas libres y secciones en Consulta,
 * Telemedicina o las dos. Odontología (RF-10, RF-13): una sola pestaña fija, «Consulta», y todas las secciones solo en
 * Consulta; el editor no ofrece pestañas ni tipos.
 */
sealed class ReglasPerfil(
    /** Null = pestañas libres; si no, el nombre de la única pestaña, que no se edita. */
    val pestaniaUnica: String?,
    /** Tipos de consulta que puede tener una sección. */
    val tipos: Set<TipoConsultaHc>,
) {
    /** Si el editor deja agregar, renombrar, mover y quitar pestañas. */
    val editaPestanias: Boolean get() = pestaniaUnica == null

    /** Si el editor deja marcar Consulta/Telemedicina en cada sección. */
    val eligeTipos: Boolean get() = tipos.size > 1

    /** El borrador de un perfil nuevo: clínica con una «Pestaña 1» vacía (como siempre); odontología con «Consulta». */
    fun perfilVacio(): PerfilHc {
        val vacio = PerfilHc(nombre = "", pestanias = emptyList())
        return pestaniaUnica?.let { vacio.copy(pestanias = listOf(PestaniaPerfil(it, emptyList()))) } ?: vacio.agregarPestania()
    }
}

data object ReglasPerfilClinica : ReglasPerfil(null, setOf(TipoConsultaHc.CONSULTA, TipoConsultaHc.TELEMEDICINA))

data object ReglasPerfilOdontologia : ReglasPerfil("Consulta", setOf(TipoConsultaHc.CONSULTA))

/**
 * Sección del catálogo recién agregada a un perfil (RF-8): con el nombre por defecto (el del catálogo de hclinica,
 * "Decidido" B1) y solo en Consulta. [seccionId] tiene que estar en [catalogo].
 */
fun nuevaSeccion(seccionId: String, catalogo: List<SeccionCatalogoRemota>): SeccionPerfil {
    val delCatalogo = requireNotNull(catalogo.firstOrNull { it.id == seccionId }) {
        "La sección $seccionId no está en el catálogo"
    }
    return SeccionPerfil(seccionId, delCatalogo.nombre, setOf(TipoConsultaHc.CONSULTA))
}

/**
 * Forma de comparar nombres de perfil, de pestaña y de enfermedad: sin espacios de más, sin mayúsculas y sin tildes.
 * Pública para que el resto de la HC general (por ejemplo, el nombre de una copia) compare igual.
 *
 * Es la misma regla que `EnfermedadesReglas::normalizar`/`clave` de hclinica: [nombreNormalizado] (solo los espacios
 * de la spec, no NBSP ni los demás Unicode), minúsculas y la tabla [SIN_TILDE].
 */
fun claveDeNombre(nombre: String): String =
    nombreNormalizado(nombre).lowercase().map { SIN_TILDE[it] ?: it }.joinToString("")

/** Mensaje si el nombre (ya recortado) está vacío o es largo; null si está bien. */
private fun errorDeNombre(nombre: String, que: String): String? = when {
    nombre.isEmpty() -> "$que está vacío: escribí uno."
    caracteres(nombre) > LARGO_NOMBRE_PERFIL -> "$que tiene más de $LARGO_NOMBRE_PERFIL caracteres: acortalo."
    else -> null
}

/** Largo en caracteres como `mb_strlen` (code points): un par sustituto UTF-16 cuenta uno. */
internal fun caracteres(texto: String): Int {
    var n = 0
    var i = 0
    while (i < texto.length) {
        i += if (texto[i].isHighSurrogate() && i + 1 < texto.length && texto[i + 1].isLowSurrogate()) 2 else 1
        n++
    }
    return n
}

/**
 * Letras con tilde (ya en minúscula) y su base, como las iguala `utf8mb4_unicode_ci` de hclinica (también ñ = n).
 * `Normalizer` no existe en common, por eso la tabla.
 */
private val SIN_TILDE: Map<Char, Char> = buildMap {
    fun base(letras: String, base: Char) = letras.forEach { put(it, base) }
    base("àáâãäå", 'a')
    base("èéêë", 'e')
    base("ìíîï", 'i')
    base("òóôõö", 'o')
    base("ùúûü", 'u')
    base("ýÿ", 'y')
    base("ñ", 'n')
    base("ç", 'c')
}
