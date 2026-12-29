package com.salud360.core.data.repos

import com.salud360.core.data.pediatria.CuerpoAntecedentes
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.model.Id
import com.salud360.core.model.hc.RegistroClinico

/**
 * Spec 011: lo que necesita el envío diferido ([com.salud360.core.data.sync.HcApiSync]) de un backend que manda los antecedentes
 * con el formato nuevo (`PUT consultas/{id}/antecedentes`). Hoy solo pediatría. Un backend que no lo implementa sigue mandando
 * los antecedentes como siempre, en las secciones: las demás HC no cambian.
 */
interface EnvioDeFichasAntecedentes {
    /** La versión conocida del servidor (recordada o de esta sesión); desconocida si nunca respondió. */
    fun versionDelServidor(): VersionServidor

    /** Si una respuesta de esta sesión ya dijo la versión (RF-58). */
    fun versionVerificadaEnLaSesion(): Boolean

    /** Los topes de los textos que informó la última lectura con el servidor actualizado (RF-8); vacío si nunca hubo. */
    fun topesDeAntecedentes(): Map<String, Int>

    /** Por qué no se pudo leer el bloque de antecedentes de esa consulta en esta sesión (RF-43); null si se leyó bien. */
    fun errorDeAntecedentes(consultaLocalId: Id): String?

    /**
     * Con el servidor actualizado, pasa lo pendiente de la versión anterior de ese paciente a sus fichas o a los avisos (RF-51 a
     * RF-53), con la copia local; también lo hace cada lectura. Sin red.
     */
    suspend fun transicionarPendientesViejos(pacienteId: Id)

    /** Averigua la versión con una lectura de esa consulta (RF-57); falla como falla la lectura (sin red, se reintenta). */
    suspend fun averiguarVersion(consultaLocalId: Id, remotoId: String): VersionServidor

    /**
     * `PUT consultas/{id}/antecedentes`. Un 404 de ruta inexistente o un `503 antecedentes_no_disponibles` dejan al servidor como
     * viejo y fallan (se reintenta); un `503 antecedentes_ocupados` falla y se reintenta.
     */
    suspend fun enviarAntecedentes(remotoId: String, cuerpo: CuerpoAntecedentes): RespuestaAntecedentes

    /** Como [HcBackend.enviarRegistros], con `item_id` en las internaciones y las filas que la web no guardó (RF-37, RF-42). */
    suspend fun enviarRegistrosConRechazos(remotoId: String, registros: List<RegistroClinico>): ResultadoRegistros
}

/** Lo que confirma la web al guardar antecedentes (contrato de `md/API_SALUD360_PEDIATRIA.md`). */
data class RespuestaAntecedentes(
    val personalesId: String? = null,
    val numero: Int? = null,
    val familiaresId: String? = null,
    /** false: la ficha propia de esa consulta no es la vigente; se guardó igual ahí (RF-13). */
    val familiaresVigente: Boolean? = null,
    val noGuardados: List<String> = emptyList(),
)

/** Por id local, el id con el que quedó cada fila en la web; y las filas que la web no guardó (siguen pendientes). */
data class ResultadoRegistros(val ids: Map<Id, String>, val noGuardados: Set<Id>)
