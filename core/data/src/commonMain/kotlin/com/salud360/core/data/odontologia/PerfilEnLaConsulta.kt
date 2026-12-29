package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.seccionesDelPerfil
import com.salud360.core.model.especialidad.SeccionDef

// Lo que cambia en la HC de odontología según el perfil del médico (spec 107, RF-10, RF-11, RF-13, RF-30 a RF-32, RF-40 a RF-44).
// Puro: lo usan la historia clínica («Nueva consulta» y el aviso), la consulta (el aviso y el modal de la primera vez),
// Configuración → Secciones y la vista sin consulta de la 102.

/** Qué hace «Nueva consulta» con la definición resuelta del médico. */
enum class NuevaConsultaPorPerfil {
    /** Con perfil (aunque no tenga ninguna sección que se edite, RF-13) o con la definición fija: la crea como la 104. */
    CREAR,

    /** Odontología sin perfil o sin la configuración la primera vez: el botón está, no crea nada y muestra el aviso (RF-32). */
    AVISO,

    /** Sin botón: clínica sin perfil (001 RF-19) o la definición todavía no está. */
    NO_SE_OFRECE,
}

fun queHaceNuevaConsultaPorPerfil(r: DefinicionResuelta?): NuevaConsultaPorPerfil = when {
    r == null -> NuevaConsultaPorPerfil.NO_SE_OFRECE
    r.tiposNuevos.isNotEmpty() -> NuevaConsultaPorPerfil.CREAR
    r.porPerfil && !r.muestraFueraDelPerfil -> NuevaConsultaPorPerfil.AVISO
    else -> NuevaConsultaPorPerfil.NO_SE_OFRECE
}

/** RF-30: el título del aviso del médico sin perfil (el mismo en clínica). */
const val TITULO_SIN_PERFIL = "Falta que el administrador te asigne un perfil"

/** Dónde se muestra el aviso del médico sin perfil. */
enum class LugarDelAviso { HISTORIA_CLINICA, CONSULTA, VISTA_SIN_CONSULTA }

/**
 * El texto debajo de [TITULO_SIN_PERFIL], o null si el médico tiene perfil. En odontología (RF-30, RF-31) dice que no hay secciones;
 * en clínica, los textos de siempre (001 RF-19).
 */
fun textoSinPerfil(r: DefinicionResuelta, lugar: LugarDelAviso, soloLectura: Boolean = false): String? = when {
    !r.sinPerfil -> null
    !r.muestraFueraDelPerfil -> when (lugar) {
        LugarDelAviso.HISTORIA_CLINICA -> "Hasta entonces no podés cargar consultas nuevas y tus consultas se ven sin secciones."
        LugarDelAviso.CONSULTA -> "Hasta entonces la consulta se ve sin secciones."
        LugarDelAviso.VISTA_SIN_CONSULTA -> "Hasta entonces «Nueva consulta» no crea ninguna consulta y la historia clínica se ve sin secciones."
    }
    lugar == LugarDelAviso.CONSULTA ->
        if (soloLectura) "Las consultas anteriores se pueden leer."
        else "Podés seguir esta consulta en \"Datos\" y cerrarla, o anularla desde la historia clínica."
    else -> "Hasta entonces no podés cargar consultas nuevas. Las anteriores se pueden abrir para leerlas."
}

/**
 * Las secciones de la vista sin consulta de la 102 (RF-10, RF-11): con perfil, las visibles del perfil ([seccionesVisiblesDelPerfil]:
 * en su orden, con sus nombres y sin las [ocultas] por el médico); sin perfil o sin la configuración, ninguna (RF-31). Con la
 * definición fija, las de siempre, como hoy (no miran la preferencia).
 */
fun seccionesDeLaVistaSinConsulta(r: DefinicionResuelta?, ocultas: Set<String> = emptySet()): List<SeccionDef> = when {
    r == null -> emptyList()
    r.porPerfil -> seccionesVisiblesDelPerfil(r, ocultas)
    else -> r.definicion.secciones
}

/**
 * Entre qué secciones elige el médico cuáles ve, en Configuración → «Secciones de la historia clínica» y en el modal de la primera
 * consulta (RF-40, RF-41): las de su perfil, en su orden y con sus nombres. Sin perfil o sin la configuración, ninguna: va el aviso
 * en lugar de la lista y no hay modal (RF-43). Vacío también con una definición que no se arma por perfil.
 */
fun seccionesParaElegir(r: DefinicionResuelta?): List<SeccionDef> {
    if (r == null || !r.porPerfil) return emptyList()
    val def = r.definicion
    return seccionesDelPerfil(def).mapNotNull { def.seccion(it) }
}

/**
 * Las secciones que ve el médico: las de su perfil menos las que ocultó para sí (RF-40). La preferencia ([ocultas], los ids `odo_*`
 * tal como se guardan, sin traducir, RF-44) nunca hace aparecer algo de afuera del perfil y lo de afuera no se poda (RF-42).
 */
fun seccionesVisiblesDelPerfil(r: DefinicionResuelta?, ocultas: Set<String>): List<SeccionDef> =
    seccionesParaElegir(r).filter { it.id !in ocultas }
