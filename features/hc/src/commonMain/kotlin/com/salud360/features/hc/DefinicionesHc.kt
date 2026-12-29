package com.salud360.features.hc

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.resolverDefinicion
import com.salud360.core.data.repos.ConfigsHc
import com.salud360.core.model.Id
import com.salud360.core.model.especialidad.CatalogoHc

/**
 * Definición con la que se muestra la historia clínica de un médico. Las especialidades de siempre usan la registrada
 * (RF-33); las de perfiles (la HC general y, spec 107, odontología) la arman con el perfil del médico de esa HC, que se pide
 * a su servidor esperando a lo sumo 5 s y, si no llega, con el guardado (RF-24 a RF-26, "Decidido" C9). Cada una con su
 * armador (el de clínica si la contribución no trae uno) y su configuración de [configs].
 *
 * Una HC con armador propio sin URL en el entorno (odontología sin `hc.odontologia`, la 101) no tiene de dónde sacar el perfil:
 * queda con la definición fija. Clínica sin URL sigue como hoy (sin conexión).
 */
class DefinicionesHc(private val registry: EspecialidadRegistry, private val configs: ConfigsHc) {

    /** Sin esperar: la de una especialidad sin perfiles; null para una HC con perfiles (hay que [resolver]) o si no existe. */
    fun estatica(codigo: String): DefinicionResuelta? =
        if (catalogo(codigo) != null) null else registry.definicion(codigo)?.let { DefinicionResuelta.estatica(it) }

    /** Catálogo de la HC con perfiles, o null si se muestra con la definición fija (RF-22, RF-34: lo de afuera, si lo muestra). */
    fun catalogo(codigo: String): CatalogoHc? =
        registry.catalogo(codigo)?.takeIf { registry.armador(codigo) == null || configs[codigo] != null }

    /** null si la especialidad no está en esta versión de la app. */
    suspend fun resolver(codigo: String, medicoId: Id): DefinicionResuelta? {
        val catalogo = catalogo(codigo) ?: return estatica(codigo)
        val armar = registry.armador(codigo) ?: ::resolverDefinicion
        return armar(catalogo, configs.deHc(codigo).estadoConEspera(medicoId))
    }
}

/** Recuerda en memoria si ya se avisó en esta sesión que el perfil tiene secciones que esta versión no sabe mostrar (RF-27). */
class AvisosHcGeneral {
    private var avisado = false

    /** true solo la primera vez en la sesión: la pantalla muestra el aviso y no se repite hasta volver a abrir la app. */
    fun avisarDesconocidas(): Boolean {
        if (avisado) return false
        avisado = true
        return true
    }
}
