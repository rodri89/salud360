package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TextosOrtodoncia as TO
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.TIPO_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.TIPO_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.TIPO_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.resolverDefinicionOdontologia
import com.salud360.core.data.repos.HcBackends
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.SeccionCatalogo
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

// Spec 105: las cuatro secciones de la consulta de ortodoncia de la web, solo lectura. Sus ids son los del catálogo de la 106 y los
// tipos de fila con que se guarda lo traído (`LecturaOrtodoncia.kt`).
internal const val HISTORIA_MEDICA = TIPO_HISTORIA_MEDICA
internal const val EXAMEN_CLINICO = TIPO_EXAMEN_CLINICO
internal const val EXAMEN_INTRABUCAL = TIPO_EXAMEN_INTRABUCAL
internal const val PLAN_PAGOS = TIPO_CUOTA

/**
 * Spec 105 (T8): no van en la definición fija (sin URL de odontología, la 101 sigue con sus cinco): solo en el catálogo, así que
 * se ven únicamente cuando el perfil del médico las tiene.
 */
private val seccionesDeOrtodoncia = listOf(
    seccion(HISTORIA_MEDICA, TO.HISTORIA_MEDICA),
    seccion(EXAMEN_CLINICO, TO.EXAMEN_CLINICO),
    seccion(EXAMEN_INTRABUCAL, TO.EXAMEN_INTRABUCAL),
    seccion(PLAN_PAGOS, TO.PLAN_DE_PAGOS),
)

/**
 * Spec 106 (RF-3): lo que esta versión de la app sabe mostrar de odontología, para marcar el catálogo de la web en «Perfiles
 * HC»: las cinco secciones de arriba y, desde la 105, las cuatro de ortodoncia (ya ninguna «Requiere actualizar la app»).
 * Spec 107: con él se arma la consulta del médico según su perfil (`armarDefinicionOdontologia`), sin mostrar nada fuera del
 * perfil ni para leer (RF-11).
 */
val catalogoHcOdontologia = CatalogoHc(
    base = odontologia,
    secciones = (odontologia.secciones + seccionesDeOrtodoncia).map { SeccionCatalogo(it) },
    muestraFueraDelPerfil = false,
)

private val renderers: Map<String, SeccionRenderer> = mapOf(
    ALERTA_MEDICA to { s, ctx -> AlertaMedicaSeccion(s, ctx) },
    RADIOGRAFIAS to { s, ctx -> RadiografiasSeccion(s, ctx) },
    ODONTOGRAMA to { s, ctx -> OdontogramaSeccion(s, ctx) },
    PLAN_TRATAMIENTO to { s, ctx -> PlanTratamientoSeccion(s, ctx) },
    TRABAJO_REALIZADO to { s, ctx -> TrabajoRealizadoSeccion(s, ctx) },
    HISTORIA_MEDICA to { s, ctx -> HistoriaMedicaSeccion(s, ctx) },
    EXAMEN_CLINICO to { s, ctx -> ExamenClinicoSeccion(s, ctx) },
    EXAMEN_INTRABUCAL to { s, ctx -> ExamenIntrabucalSeccion(s, ctx) },
    PLAN_PAGOS to { s, ctx -> PlanPagosSeccion(s, ctx) },
)

// Spec 102 (RF-54): con la lectura de la web, «Nueva consulta» abre la vista sin consulta (sin URL no se usa: la 101 como siempre).
val odontologiaContribution = EspecialidadContribution(
    odontologia, renderers,
    vistaSinConsulta = { pacienteId, resuelta, ocultas, alVolver -> VistaSoloLecturaOdontologia(pacienteId, resuelta, ocultas, alVolver) },
    // Spec 104: la cabecera (envíos que faltan) y «Nueva consulta» con las secciones que escriben.
    escritura = {
        EscrituraDeLaHcOdontologia(
            get<HcBackends>().porEspecialidad[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend, get(), get(), get(), get(),
            hc = get(),
        )
    },
    // Spec 107 (RF-10, RF-11, RF-31): con la URL de odontología, la consulta se arma con el perfil del médico; sin URL, la de arriba.
    catalogo = catalogoHcOdontologia,
    armador = ::resolverDefinicionOdontologia,
)
