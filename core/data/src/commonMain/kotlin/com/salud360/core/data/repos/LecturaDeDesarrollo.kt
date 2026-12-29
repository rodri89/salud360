package com.salud360.core.data.repos

import com.salud360.core.model.Id

/**
 * Spec 012: lo que la lectura de una HC informa del desarrollo madurativo del paciente además de guardarlo (hoy, pediatría).
 * El repositorio lo consulta sin conocer el backend concreto.
 */
interface LecturaDeDesarrollo {
    /** Por qué no se pudo leer el bloque del desarrollo madurativo de esa consulta en esta sesión (RF-22); null si se leyó bien. */
    fun errorDeDesarrollo(consultaLocalId: Id): String?
}
