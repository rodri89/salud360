package com.salud360.core.model.hc

import com.salud360.core.model.Id
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * Un campo de una ficha de antecedentes de pediatría, con el formato de la API (spec 011, §1.1 del plan): una casilla lleva
 * [estado] (`si` | `no` | `sin_cargar`) y su [detalle]; la casilla de internaciones, solo [estado]; la enfermedad actual y la
 * nota de familiares, [texto]. Lo que no aplica queda en null.
 */
@Serializable
data class CampoFicha(
    val estado: String? = null,
    val detalle: String? = null,
    val texto: String? = null,
)

/**
 * Un ítem de antecedentes personales o una ficha de antecedentes familiares de pediatría, como en la web (spec 011).
 * Los personales son una lista: un ítem por consulta, con [numero]; los familiares tienen la ficha vigente del paciente y la
 * propia de la consulta ([rol]). Lo leído de la web viene con [origen] `web`; lo creado en el dispositivo, `app`, con
 * [provisorio] hasta que la web devuelve el número definitivo. [tocados]: las claves de [campos] cambiadas y sin enviar.
 * La nota de familiares va en [campos] con la clave `nota`.
 */
data class FichaAntecedente(
    val id: Id,
    val pacienteId: Id,
    val especialidad: String,
    val categoria: String,
    val consultaId: Id? = null,
    val consultaRemota: String = "",
    val remotoId: String = "",
    val numero: Int = 0,
    val provisorio: Boolean = false,
    val fecha: LocalDate? = null,
    val origen: String,
    val rol: String = "",
    val campos: Map<String, CampoFicha> = emptyMap(),
    val tocados: Set<String> = emptySet(),
) {
    companion object {
        const val PERSONALES = "personales"
        const val FAMILIARES = "familiares"
        const val ORIGEN_WEB = "web"
        const val ORIGEN_APP = "app"
        const val ROL_VIGENTE = "vigente"
        const val ROL_PROPIA = "propia"

        /**
         * Lo de una consulta leído de un servidor viejo (sin la marca de versión, RF-56): se guarda aparte, tal como vino, solo
         * para mostrarlo en esa consulta; no es parte de la copia y la próxima lectura con el servidor actualizado lo borra.
         */
        const val ROL_LEIDA_SERVIDOR_VIEJO = "leida_servidor_viejo"
    }
}

/**
 * Un texto que no llegó a la web y se muestra para copiar a mano hasta que el médico toca «Ya lo copié» (spec 011, RF-44,
 * RF-52, RF-53). Con [compararConVigente], solo si difiere de la nota de la ficha vigente.
 */
data class AvisoParaCopiar(
    val id: Id,
    val pacienteId: Id,
    val especialidad: String,
    val origen: String,
    val texto: String,
    val compararConVigente: Boolean = false,
    val creadoEn: Long,
) {
    companion object {
        const val NOTA_NO_LLEGADA = "nota_no_llegada"
        const val PENDIENTE_ANTERIOR = "pendiente_anterior"
        const val DETALLE_DE_NO = "detalle_de_no"
    }
}
