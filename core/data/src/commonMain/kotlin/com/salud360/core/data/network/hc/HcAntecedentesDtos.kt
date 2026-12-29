package com.salud360.core.data.network.hc

import com.salud360.core.model.hc.CampoFicha
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Spec 011: el bloque `antecedentes` de `GET consultas/{id}` de pediatría (contrato de `md/API_SALUD360_PEDIATRIA.md`, en
 * producción). Llega solo con la marca `version_antecedentes`. `personales` y `familiares` son obligatorios: si faltan o no se
 * entienden, el bloque está roto y la sección lo dice (RF-43).
 */

/** El bloque entero. */
@Serializable
data class HcBloqueAntecedentes(
    val version: Int = 0,
    val personales: List<HcItemRemoto>,
    val familiares: HcFamiliaresRemotos,
    val topes: Map<String, Int> = emptyMap(),
)

/** Un ítem de antecedentes personales, con todos sus campos en el formato de la escritura. */
@Serializable
data class HcItemRemoto(
    val id: String,
    val numero: Int = 0,
    @SerialName("consulta_id") val consultaId: String = "",
    val fecha: String? = null,
    @SerialName("de_esta_consulta") val deEstaConsulta: Boolean = false,
    val campos: Map<String, CampoFicha> = emptyMap(),
)

/** La ficha vigente de familiares (activa de mayor id) y la propia de la consulta; null si no hay. */
@Serializable
data class HcFamiliaresRemotos(
    val vigente: HcFichaFamiliaresRemota? = null,
    val propia: HcFichaFamiliaresRemota? = null,
)

@Serializable
data class HcFichaFamiliaresRemota(
    val id: String,
    @SerialName("consulta_id") val consultaId: String = "",
    val campos: Map<String, CampoFicha> = emptyMap(),
    val nota: CampoFicha? = null,
)
