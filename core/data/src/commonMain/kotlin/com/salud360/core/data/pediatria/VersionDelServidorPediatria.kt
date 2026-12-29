package com.salud360.core.data.pediatria

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/*
 * Spec 011 (plan §1.4 y §2.2; RF-55 a RF-58, D7, D17, D18): la versión del servidor de pediatría. La API informa
 * `version_antecedentes: 2` en `GET consultas/{id}`, `PUT consultas/{id}/secciones` y `PUT consultas/{id}/antecedentes`
 * solo cuando tiene subido todo lo de esta spec (la marca `VersionAntecedentes.php`, que se sube última).
 */

/** Versión del servidor de pediatría para los antecedentes. */
enum class VersionServidor { ACTUALIZADO, VIEJO, DESCONOCIDA }

/** La primera versión de la API con los antecedentes como en la web. */
const val VERSION_ANTECEDENTES_MINIMA = 2

const val AVISO_SERVIDOR_VIEJO = "Antecedentes solo para leer: el servidor de pediatría todavía no está actualizado"

/**
 * La versión según una respuesta de pediatría (RF-55): con la marca (2 o más), actualizado; sin ella, viejo (también si antes
 * estaba actualizado). Null si no es una respuesta de éxito (un error no dice nada de la versión).
 */
fun versionDesdeRespuesta(respuesta: JsonObject?): VersionServidor? {
    if (respuesta == null || (respuesta["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
    val version = (respuesta["version_antecedentes"] as? JsonPrimitive)?.intOrNull
    return if (version != null && version >= VERSION_ANTECEDENTES_MINIMA) VersionServidor.ACTUALIZADO else VersionServidor.VIEJO
}

/** Clave con la que se recuerda la versión en el dispositivo, una por servidor (RF-55). */
fun claveDeVersion(urlServidor: String): String = "pediatria.antecedentes.version.${urlServidor.trimEnd('/')}"

/** La versión recordada; sin dato (o con uno que no se entiende), desconocida (RF-57). */
fun versionDesdeTexto(texto: String?): VersionServidor = VersionServidor.entries.firstOrNull { it.name == texto } ?: VersionServidor.DESCONOCIDA

/**
 * Si hay que averiguar la versión (con una lectura de la consulta) antes de mandar antecedentes o internaciones: cuando es
 * desconocida (RF-57) o cuando no se verificó en esta sesión (RF-58; el servidor pudo actualizarse o volver atrás). Las
 * demás secciones se envían igual.
 */
fun hayQueAveriguar(version: VersionServidor, verificadaEnLaSesion: Boolean, hayAntecedentesParaMandar: Boolean): Boolean =
    hayAntecedentesParaMandar && (version == VersionServidor.DESCONOCIDA || !verificadaEnLaSesion)

/** Con desconocida se carga como con el actualizado (D17); con el viejo, solo para leer (RF-56). */
fun sePuedeCargar(version: VersionServidor): Boolean = version != VersionServidor.VIEJO

/** Qué hace el envío diferido de una consulta con sus antecedentes pendientes y con su cierre (RF-46, D18). */
data class DecisionDeEnvio(val mandarAntecedentes: Boolean, val cierreSale: Boolean, val aviso: String?)

/**
 * - Actualizado: se mandan los antecedentes antes que el cierre, y el cierre no sale mientras queden sin confirmar.
 * - Desconocida (no se pudo averiguar): no se manda nada de antecedentes y el cierre espera igual.
 * - Viejo: el cierre sale y los antecedentes quedan pendientes con el aviso de servidor viejo.
 * [hayPendientes]: antecedentes (o internaciones de ítems) de esa consulta sin confirmar, después de mandarlos si tocaba.
 */
fun decisionDeEnvio(version: VersionServidor, hayPendientes: Boolean): DecisionDeEnvio = when (version) {
    VersionServidor.ACTUALIZADO -> DecisionDeEnvio(mandarAntecedentes = hayPendientes, cierreSale = !hayPendientes, aviso = null)
    VersionServidor.DESCONOCIDA -> DecisionDeEnvio(mandarAntecedentes = false, cierreSale = !hayPendientes, aviso = null)
    VersionServidor.VIEJO -> DecisionDeEnvio(mandarAntecedentes = false, cierreSale = true, aviso = if (hayPendientes) AVISO_SERVIDOR_VIEJO else null)
}
