package com.salud360.core.data.odontologia

import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

// Lectura de las consultas de ortodoncia y del bloque `ortodoncia` de la web (spec 105, T4). Puro: qué se guarda de cada
// sección nueva (en `registro_clinico`, como las de la 102) y las marcas de `paciente_extra` (consulta de ortodoncia y «el
// bloque llegó»). Sin migración: todo entra en las tablas genéricas.

/** Los tipos de fila de las secciones nuevas: los ids de sus secciones en el catálogo de la 106. */
const val TIPO_HISTORIA_MEDICA = "odo_historia_medica"
const val TIPO_EXAMEN_CLINICO = "odo_examen_clinico"
const val TIPO_EXAMEN_INTRABUCAL = "odo_examen_intrabucal"

/** Una fila por cuota del plan de pagos (D2). */
const val TIPO_CUOTA = "odo_plan_pagos"

val TIPOS_DE_ORTODONCIA: Set<String> = setOf(TIPO_HISTORIA_MEDICA, TIPO_EXAMEN_CLINICO, TIPO_EXAMEN_INTRABUCAL, TIPO_CUOTA)

/** Las ocho afecciones de la historia médica, en el orden de la web (`check1` … `check8`). */
val CASILLAS_HISTORIA_MEDICA: List<String> = (1..8).map { "check$it" }

/** La respuesta de «tratamiento médico en los últimos 2 años», tal cual la guardó la web (RF-32b la decide la pantalla). */
const val CAMPO_TRATAMIENTO_MEDICO = "tratamiento_medico"

/** La medicación actual. */
const val CAMPO_MEDICACION = "comentario_historia_medica"

/** Las casillas del examen clínico (extrabucal), en el orden de la web (`HistoriaReglas::EXAMEN_CLINICO` de la API). */
val CASILLAS_EXAMEN_CLINICO: List<String> = listOf(
    "estructura_simetrica", "estructura_asimetrica",
    "tercio_normal", "tercio_aumentado", "tercio_disminuido",
    "labial_normal", "labial_no_cierra", "labial_tension",
    "linea_coincide", "linea_no_coincide",
    "sonrisa_no", "sonrisa_si",
    "perfil_concavo", "perfil_convexo", "perfil_recto",
    "mentolabial_normal", "mentolabial_pronunciado", "mentolabial_no_existe",
    "nasolabial_normal", "nasolabial_pronunciado", "nasolabial_no_existe",
    "nariz_normal", "nariz_grande", "nariz_pequena",
)

/** Las casillas del examen intrabucal, en el orden de la web (`HistoriaReglas::EXAMEN_INTRABUCAL` de la API). */
val CASILLAS_EXAMEN_INTRABUCAL: List<String> = listOf(
    "encias_normal", "encias_hipertrofica", "encias_edematosa",
    "higiene_buena", "higiene_regular", "higiene_deficiente",
    "lineas_medias_coinciden", "lineas_medias_no_coinciden",
    "overjet_normal", "overjet_aumentado", "overjet_disminuido",
    "overbite_normal", "overbite_aumentado", "overbite_disminuido",
    "ld_canina_case1", "ld_canina_case2", "ld_canina_case3",
    "ld_molar_case1", "ld_molar_case2", "ld_molar_case3",
    "li_canina_case1", "li_canina_case2", "li_canina_case3",
    "li_molar_case1", "li_molar_case2", "li_molar_case3",
    "mordida_abierta", "mordida_cruzada_ant", "mordida_cruzada_post",
)

/** Una sección de una sola fila del bloque, como vino. */
sealed interface SeccionDeOrtodoncia {
    /** La web no tiene fila (RF-3): nunca se inventa una con todo en «no». */
    data object SinCargar : SeccionDeOrtodoncia

    /** [campos]: cada casilla que vino, «1»/«0», y los textos tal cual; una casilla o un texto que no vino no se inventa. */
    data class ConFila(val remotoId: Long, val campos: Map<String, String>, val consultaId: Long?) : SeccionDeOrtodoncia

    /** Ni una cosa ni la otra: no se guarda ni se toma por ausente (RF-57 de la 102). */
    data object NoSeEntiende : SeccionDeOrtodoncia
}

fun historiaMedicaDeLaWeb(json: JsonObject): SeccionDeOrtodoncia =
    seccionDeLaWeb(json, CASILLAS_HISTORIA_MEDICA, listOf(CAMPO_TRATAMIENTO_MEDICO, CAMPO_MEDICACION))

/** El examen clínico ([CASILLAS_EXAMEN_CLINICO]) o el intrabucal ([CASILLAS_EXAMEN_INTRABUCAL]). */
fun examenDeLaWeb(json: JsonObject, casillas: List<String>): SeccionDeOrtodoncia = seccionDeLaWeb(json, casillas, emptyList())

private fun seccionDeLaWeb(json: JsonObject, casillas: List<String>, textos: List<String>): SeccionDeOrtodoncia {
    val sinCargar = json.primitivo("sin_cargar")?.booleanOrNull ?: return SeccionDeOrtodoncia.NoSeEntiende
    if (sinCargar) return SeccionDeOrtodoncia.SinCargar
    val id = json.primitivo("id")?.longOrNull?.takeIf { it > 0 } ?: return SeccionDeOrtodoncia.NoSeEntiende
    val campos = buildMap {
        for (c in casillas) {
            val p = json.primitivo(c) ?: continue
            val marcada = p.booleanOrNull ?: p.intOrNull?.let { it != 0 } ?: continue
            put(c, if (marcada) "1" else "0")
        }
        // Spec 108 RF-16b: un texto vacío reemplaza lo ya traído; uno que no vino (o `null`, que la web no manda) no.
        for (t in textos) json.primitivo(t)?.contentOrNull?.let { put(t, it) }
    }
    return SeccionDeOrtodoncia.ConFila(id, campos, json.primitivo("consulta_id")?.longOrNull?.takeIf { it > 0 })
}

private fun JsonObject.primitivo(clave: String): JsonPrimitive? = this[clave] as? JsonPrimitive

// ---------- Plan de pagos ----------

const val CAMPO_CUOTA = "cuota"

/** El valor en centavos exactos (como los montos de la 102) y tal como lo mandó la web. */
const val CAMPO_VALOR_CENTAVOS = "valor_c"
const val CAMPO_VALOR_WEB = "valor_web"
const val CAMPO_DESCRIPCION_CUOTA = "descripcion"
const val CAMPO_EXTRA = "extra"

/** «1»/«0». */
const val CAMPO_PAGADO = "pagado"

/** El id de la web, para ordenar a igual fecha (DW-105-2). */
const val CAMPO_ALTA_CUOTA = "alta"

/** Una cuota como se guarda; [fecha] `null` si la web no la tiene o no se entiende (la cuota se guarda igual). */
data class CuotaLeida(val remotoId: Long, val fecha: LocalDate?, val campos: Map<String, String>) {
    val id: Id get() = IdsOdontologiaWeb.cuota(remotoId)
}

/**
 * Una cuota de la web; `null` si el valor no es un monto con hasta dos decimales (no se inventa un valor). [descripcion] o [extra]
 * `null` (la clave no vino) no se ponen en los campos: no vacían lo ya traído (spec 108 RF-16b).
 */
fun cuotaDeLaWeb(remotoId: Long, cuota: String, valor: String, descripcion: String?, extra: String?, fecha: String?, pagado: Boolean): CuotaLeida? {
    val centavos = centavosDeLaWeb(valor) ?: return null
    return CuotaLeida(
        remotoId, diaDeLaWeb(fecha),
        buildMap {
            put(CAMPO_CUOTA, cuota); put(CAMPO_VALOR_CENTAVOS, centavos.toString()); put(CAMPO_VALOR_WEB, valor)
            descripcion?.let { put(CAMPO_DESCRIPCION_CUOTA, it) }
            extra?.let { put(CAMPO_EXTRA, it) }
            put(CAMPO_PAGADO, if (pagado) "1" else "0"); put(CAMPO_ALTA_CUOTA, remotoId.toString())
        },
    )
}

// ---------- Marcas en paciente_extra (dirty = 0, como las de «Ya no figura en la web») ----------

/** El tipo de consulta de ortodoncia en la web. */
const val TIPO_CONSULTA_WEB_ORTODONCIA = 1

/** `odo_ortodoncia_<id odw-c…>`: la consulta de la web es de ortodoncia (D1: se guarda con el tipo `consulta` de la app). */
const val PREFIJO_CONSULTA_ORTODONCIA = "odo_ortodoncia_"

/** El último bloque `ortodoncia` que llegó, con la ficha de la web para la que llegó (RF-36 frente a RF-36b). */
const val EXTRA_BLOQUE_ORTODONCIA = "odo_bloque_ortodoncia"

fun claveDeConsultaDeOrtodoncia(consultaId: Id): String = PREFIJO_CONSULTA_ORTODONCIA + consultaId

/** `true`/`false` según el tipo que manda la web; `null` sin tipo (servidor anterior a la 105): la marca no se toca. */
fun esConsultaDeOrtodoncia(tipoWeb: Int?): Boolean? = tipoWeb?.let { it == TIPO_CONSULTA_WEB_ORTODONCIA }

/** Las consultas (id `odw-c…`) marcadas de ortodoncia entre los extras del paciente. */
fun consultasDeOrtodoncia(extras: List<PacienteExtra>): Set<Id> =
    extras.filter { it.especialidad == OdontologiaRepository.ESPECIALIDAD && it.clave.startsWith(PREFIJO_CONSULTA_ORTODONCIA) }
        .map { it.clave.removePrefix(PREFIJO_CONSULTA_ORTODONCIA) }.toSet()

/**
 * Si alguna vez llegó el bloque para la ficha vinculada: con el bloque, una sección sin fila es «Sin datos cargados en la web»
 * (RF-36); sin él (servidor viejo), «La web de odontología todavía no envía esta sección» (RF-36b).
 */
fun llegoElBloqueDeOrtodoncia(extras: List<PacienteExtra>): Boolean {
    val deOdontologia = extras.filter { it.especialidad == OdontologiaRepository.ESPECIALIDAD }
    val ficha = deOdontologia.firstOrNull { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID }?.valor?.takeIf { it.isNotBlank() } ?: return false
    return deOdontologia.any { it.clave == EXTRA_BLOQUE_ORTODONCIA && it.valor == ficha }
}
