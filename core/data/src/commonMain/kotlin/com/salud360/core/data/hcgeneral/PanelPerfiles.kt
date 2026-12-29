package com.salud360.core.data.hcgeneral

import com.salud360.core.data.odontologia.TextosLicenciaOdontologia
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.CodigosHc

// ---- Panel de perfiles por historia clínica (spec 106) ----
// Reglas puras de la solapa «Perfiles HC» y del alta del médico cuando hay más de una HC con perfiles: qué HC se
// ofrecen, con qué reglas se valida cada una, cómo se lee el perfil de la web y qué se avisa al dar de alta.

private const val ODONTOLOGIA = OdontologiaRepository.ESPECIALIDAD

/** Las historias clínicas con perfiles, en el orden del selector (RF-20). */
private val HISTORIAS_CON_PERFILES = listOf(CodigosHc.GENERAL, ODONTOLOGIA)

/** Todas las historias clínicas con perfiles, en el orden del selector. */
val historiasConPerfiles: List<String> get() = HISTORIAS_CON_PERFILES

/** Las HC que ofrece el selector de «Perfiles HC»: las que tienen perfiles y están en [configuradas] (RF-20). */
fun historiasDelPanel(configuradas: Collection<String>): List<String> =
    HISTORIAS_CON_PERFILES.filter { it in configuradas }

/**
 * Las del selector de la solapa: [historiasDelPanel] y, si el entorno no tiene ninguna, clínica sola, como hoy (se ve sin
 * conexión y lo dice).
 */
fun historiasDelSelector(configuradas: Collection<String>): List<String> =
    historiasDelPanel(configuradas).ifEmpty { listOf(CodigosHc.GENERAL) }

/**
 * Un selector de perfil por cada una de estas en el alta y en la ficha del médico (RF-26): las HC con perfiles que tiene
 * [historiasClinicas] (lo tildado en el alta o lo habilitado en turnos), estén o no configuradas en el entorno (sin URL el
 * selector dice que no se puede, RF-18).
 */
fun historiasConPerfilDelMedico(historiasClinicas: Collection<String>): List<String> =
    HISTORIAS_CON_PERFILES.filter { it in historiasClinicas }

/** Cómo se nombra la HC en los avisos («Sin conexión con la …», «Este entorno no tiene configurada la …»). */
fun nombreDeHcEnMensajes(codigoHc: String): String = when (codigoHc) {
    CodigosHc.GENERAL -> "historia clínica general"
    ODONTOLOGIA -> "historia clínica de odontología"
    else -> "historia clínica $codigoHc"
}

/**
 * Por qué un médico de la lista de «Perfiles HC» no está vinculado: en clínica, el texto de siempre; en odontología, «no
 * vinculado en la web» (RF-27) o, si la API manda `medico_duplicado`, el motivo de la 102 (caso límite de RF-47).
 */
fun textoNoVinculado(codigoHc: String, motivo: String?): String = when {
    codigoHc == CodigosHc.GENERAL -> "Todavía sin usuario en la historia clínica general"
    motivo == "medico_duplicado" -> TextosLicenciaOdontologia.DUPLICADO
    else -> "No vinculado en la web"
}

/** [textoPerfilWeb] donde lo muestra el panel: solo odontología (RF-26); clínica no lo mostraba y no cambia (RNF-3). */
fun perfilWebEnElPanel(codigoHc: String, perfilWeb: Int?): String? =
    if (codigoHc == CodigosHc.GENERAL) null else textoPerfilWeb(codigoHc, perfilWeb)

/** El nombre de la HC en el selector y en el aviso del alta: «Clínica» / «Odontología». */
fun etiquetaDeHcDelPanel(codigoHc: String): String = when (codigoHc) {
    CodigosHc.GENERAL -> "Clínica"
    ODONTOLOGIA -> "Odontología"
    else -> codigoHc
}

/** Con qué reglas se arma y valida un perfil de [codigoHc]: odontología las suyas (RF-13); las demás, las de clínica. */
fun reglasDePerfil(codigoHc: String): ReglasPerfil =
    if (codigoHc == ODONTOLOGIA) ReglasPerfilOdontologia else ReglasPerfilClinica

/**
 * El perfil del médico en la web de [codigoHc], como dato informativo (RF-26): en odontología 1 = Ortodoncia y
 * 2 = Odontología general; en clínica 2 = Hepatología y 1, 5 o 9 = Clínica general (spec 001 RF-32); cualquier otro,
 * «otro». Null si no hay dato (médico no vinculado) o la HC no tiene perfiles.
 */
fun textoPerfilWeb(codigoHc: String, perfilWeb: Int?): String? {
    if (perfilWeb == null) return null
    val cual = when (codigoHc) {
        ODONTOLOGIA -> when (perfilWeb) {
            1 -> "Ortodoncia"
            2 -> "Odontología general"
            else -> "otro"
        }
        CodigosHc.GENERAL -> when (perfilWeb) {
            2 -> "Hepatología"
            1, 5, 9 -> "Clínica general"
            else -> "otro"
        }
        else -> return null
    }
    return "Perfil en la web: $cual"
}

/** Cómo terminó, en el alta, la asignación del perfil de una HC. */
sealed interface AsignacionDelAlta {
    data object Asignada : AsignacionDelAlta

    /** [motivo]: el mensaje del error («sin conexión», «turnos no devolvió su número de médico»…). */
    data class Fallida(val motivo: String) : AsignacionDelAlta
}

/** Lo que se le muestra al administrador después del alta; [esError] lo pinta como error. */
data class AvisoDeAlta(val texto: String, val esError: Boolean)

/**
 * Aviso del alta de [email] con el resultado de cada perfil pedido, por código de HC (RF-26b). Las HC sin perfil
 * elegido no van en [resultados]. El usuario ya existe en turnos: se avisa qué falta, no que falló el alta.
 *
 * Solo clínica pedida: los mismos textos de siempre (RNF-3). Si no, cada fallo como pide la spec («no se pudo asignar
 * el perfil de Odontología: <motivo>. Asignalo en Perfiles HC»), en el orden del selector y nombrando todos.
 */
fun avisoDeAlta(email: String, resultados: Map<String, AsignacionDelAlta>): AvisoDeAlta {
    val creado = "Usuario $email creado"
    if (resultados.isEmpty()) return AvisoDeAlta(creado, esError = false)
    val enOrden = resultados.entries.sortedBy { (codigo, _) ->
        HISTORIAS_CON_PERFILES.indexOf(codigo).let { if (it < 0) Int.MAX_VALUE else it }
    }
    val fallidas = enOrden.mapNotNull { (codigo, r) -> (r as? AsignacionDelAlta.Fallida)?.let { codigo to it.motivo } }

    if (fallidas.isEmpty()) {
        val nombres = enOrden.map { (codigo, _) -> nombreEnElAlta(codigo) }
        val texto = if (nombres.size == 1) "$creado, con su perfil de ${nombres.single()}"
        else "$creado, con sus perfiles de ${nombres.dropLast(1).joinToString(", de ")} y de ${nombres.last()}"
        return AvisoDeAlta(texto, esError = false)
    }
    if (resultados.keys == setOf(CodigosHc.GENERAL)) {
        return AvisoDeAlta("$creado; falta asignarle el perfil: ${fallidas.single().second}", esError = true)
    }
    val detalle = fallidas.joinToString("; ") { (codigo, motivo) ->
        "no se pudo asignar el perfil de ${etiquetaDeHcDelPanel(codigo)}: $motivo"
    }
    val cierre = if (fallidas.size == 1) "Asignalo en Perfiles HC" else "Asignalos en Perfiles HC"
    return AvisoDeAlta("$creado; $detalle. $cierre", esError = true)
}

/** Cómo se nombra la HC en «con su perfil de …» (el de clínica es el texto de siempre). */
private fun nombreEnElAlta(codigoHc: String): String = when (codigoHc) {
    CodigosHc.GENERAL -> "la historia clínica general"
    ODONTOLOGIA -> "odontología"
    else -> codigoHc
}
