package com.salud360.core.data.hcgeneral

import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.especialidad.AsignacionPerfil
import com.salud360.core.model.especialidad.CodigosHc

/**
 * Médico al que el administrador le puede asignar un perfil (RF-17). [vinculado] false = hclinica todavía no tiene un
 * usuario con ese número de turnos: la asignación se guarda igual y vale cuando se vincule (RF-18).
 */
data class MedicoAsignable(
    val medicoId: Id,
    val medicoIdTobb: Long,
    val nombre: String,
    val perfilId: Long?,
    val vinculado: Boolean,
    /** `users.perfil` de la web de esa HC, dato informativo (spec 106, RF-26; `textoPerfilWeb`). */
    val perfilWeb: Int? = null,
    /** Por qué no está vinculado, si la API lo dice (`medico_duplicado` en odontología; `textoNoVinculado`). */
    val motivo: String? = null,
)

/**
 * Médicos con la historia clínica [codigoHc] habilitada en turnos (por defecto la general; spec 106, RF-20: cada HC con
 * sus asignaciones) cruzados con [asignaciones] por número de turnos, como la solapa de licencias. En el orden
 * de [medicos]. Sin fila en `config/asignaciones` = sin perfil y no vinculado. Los que no vienen de turnos no tienen
 * número y no se listan. Turnos puede seguir informando "hepatologia" (es la HC general: [normalizarHistoriasClinicas]).
 */
fun medicosParaAsignar(
    medicos: List<Medico>,
    asignaciones: List<AsignacionPerfil>,
    codigoHc: String = CodigosHc.GENERAL,
): List<MedicoAsignable> {
    val porNumero = asignaciones.associateBy { it.medicoIdTobb }
    return medicos.mapNotNull { m ->
        if (codigoHc !in normalizarHistoriasClinicas(m.especialidadesHc)) return@mapNotNull null
        val numero = TobbIds.numero(m.id) ?: return@mapNotNull null
        val a = porNumero[numero]
        MedicoAsignable(m.id, numero, m.nombreCompleto, a?.perfilId, a?.vinculado ?: false, a?.perfilWeb, a?.motivo)
    }
}
