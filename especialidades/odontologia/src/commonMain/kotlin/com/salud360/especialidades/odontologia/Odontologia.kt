package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.HcBackends
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.model.especialidad.SeccionesComunes
import com.salud360.core.model.especialidad.TipoConsultaDef
import com.salud360.core.model.especialidad.TipoSeccion
import com.salud360.features.hc.EspecialidadContribution
import com.salud360.features.hc.SeccionRenderer

// HC de odontología (spec 101): un solo tipo de consulta con la pestaña de datos del paciente y las cinco secciones de la web,
// todas a medida (`CUSTOM`). Lo cargado es del paciente y se guarda solo en el dispositivo con `OdontologiaRepository`; no hay
// API propia en esta entrega (`apiBaseUrl` nulo). Cada sección empieza cerrada (RF-5) y dibuja su propia tarjeta.

internal const val ALERTA_MEDICA = "odo_alerta_medica"
internal const val RADIOGRAFIAS = "odo_radiografias"
internal const val ODONTOGRAMA = "odo_odontograma"
internal const val PLAN_TRATAMIENTO = "odo_plan_tratamiento"
internal const val TRABAJO_REALIZADO = "odo_trabajo_realizado"

private fun seccion(id: String, titulo: String) =
    SeccionDef(id, titulo, TipoSeccion.CUSTOM, renderKey = id, inicialmenteExpandida = false)

val odontologia = EspecialidadDefinition(
    codigo = OdontologiaRepository.ESPECIALIDAD,
    nombre = "Odontología",
    nombreLegacy = "hc_odontologia",
    tiposConsulta = listOf(
        TipoConsultaDef(
            "consulta", "Consulta", "control",
            pestanias = listOf(SeccionesComunes.DATOS_PACIENTE),
            secciones = listOf(ALERTA_MEDICA, RADIOGRAFIAS, ODONTOGRAMA, PLAN_TRATAMIENTO, TRABAJO_REALIZADO),
        ),
    ),
    secciones = listOf(
        seccion(ALERTA_MEDICA, T.ALERTA_MEDICA),
        seccion(RADIOGRAFIAS, T.RADIOGRAFIAS),
        seccion(ODONTOGRAMA, T.ODONTOGRAMA),
        seccion(PLAN_TRATAMIENTO, T.PLAN_TRATAMIENTO),
        seccion(TRABAJO_REALIZADO, T.TRABAJO_REALIZADO),
    ),
    // RF-6b: las cinco secciones son del paciente y se editan también desde una consulta anterior o cerrada; la cabecera
    // muestra entonces «Guardado» / «Error al guardar» en lugar del candado (corrección C1).
    seccionesEditablesEnLectura = true,
    // Spec 102 (RF-50, RF-50b): con la lectura de la web (hay URL de odontología) todo pasa a solo lectura, con este aviso. Sin URL,
    // la 101 como hasta ahora (lo de arriba).
    avisoSoloLecturaConLaWeb = T.AVISO_SOLO_LECTURA,
)

private val renderers: Map<String, SeccionRenderer> = mapOf(
    ALERTA_MEDICA to { s, ctx -> AlertaMedicaSeccion(s, ctx) },
    RADIOGRAFIAS to { s, ctx -> RadiografiasSeccion(s, ctx) },
    ODONTOGRAMA to { s, ctx -> OdontogramaSeccion(s, ctx) },
    PLAN_TRATAMIENTO to { s, ctx -> PlanTratamientoSeccion(s, ctx) },
    TRABAJO_REALIZADO to { s, ctx -> TrabajoRealizadoSeccion(s, ctx) },
)

// Spec 102 (RF-54): con la lectura de la web, «Nueva consulta» abre la vista sin consulta (sin URL no se usa: la 101 como siempre).
val odontologiaContribution = EspecialidadContribution(
    odontologia, renderers,
    vistaSinConsulta = { pacienteId, alVolver -> VistaSoloLecturaOdontologia(pacienteId, alVolver) },
    // Spec 104: la cabecera (envíos que faltan) y «Nueva consulta» con las secciones que escriben.
    escritura = {
        EscrituraDeLaHcOdontologia(
            get<HcBackends>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend, get(), get(), get(), get(),
        )
    },
)
