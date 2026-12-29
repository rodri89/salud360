package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.hcgeneral.motivoDeLaLectura
import com.salud360.core.data.hcgeneral.motivoHc
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.PacienteExtra

// Motivos y lista de consultas de la HC de odontología leída de la web (spec 102, RF-26, RF-28, RF-41, RF-41b, RF-60, RF-63).
// Puro: lo usan `OdontologiaBackend.motivoDeLaLectura`, la cartera (`PacientesHcRepository`) y la historia clínica.

/** Los códigos propios de la API de odontología y del vínculo del paciente (`OdontologiaBackend.traerConsultas`). */
private val CODIGOS_DEL_PACIENTE = setOf(
    "documento_invalido", "sin_ficha", "varias_fichas", "ya_no_vinculado", OdontologiaBackend.CODIGO_NO_CORRESPONDE, CODIGO_FICHA_PENDIENTE,
)

/**
 * RF-60: por qué no se pudo leer la HC de odontología, nombrándola. Los del paciente (RF-23 a RF-25, RF-29c) ya vienen con su
 * texto completo y salen tal cual; el médico no vinculado o vinculado más de una vez y turnos no disponible tienen texto propio;
 * el resto (sin conexión, sesión vencida, no habilitada, licencia vencida, demasiados pedidos, otro con el mensaje de la web),
 * el de siempre ([motivoDeLaLectura]).
 */
fun motivoDeOdontologia(nombreHc: String, e: Throwable): MotivoHc {
    if (e is TobbException) {
        val propio = when (e.codigo) {
            in CODIGOS_DEL_PACIENTE -> return MotivoHc(MotivoHc.Tipo.OTRO, e.message?.trim().orEmpty().ifEmpty { TextosVinculoOdontologia.YA_NO_VINCULADO })
            "medico_no_vinculado" -> MotivoHc.Tipo.MEDICO_NO_VINCULADO to
                "tu usuario no está vinculado en la web de odontología. Avisale al administrador de la web."
            "medico_duplicado" -> MotivoHc.Tipo.MEDICO_NO_VINCULADO to
                "tu usuario está vinculado más de una vez en la web de odontología. Avisale al administrador de la web."
            "tobb_caido" -> MotivoHc.Tipo.OTRO to "turnosonlinebb no está disponible. Intentá de nuevo en un momento."
            else -> null
        }
        if (propio != null) return MotivoHc(propio.first, "Historia clínica de $nombreHc: ${propio.second}")
    }
    return motivoDeLaLectura(nombreHc, e)
}

/** RF-28: el motivo de una cartera que no llegó; la de odontología con los suyos, las demás como siempre ([motivoHc]). */
fun motivoDeLaCartera(especialidad: String, nombreHc: String, e: TobbException): MotivoHc =
    if (especialidad == OdontologiaRepository.ESPECIALIDAD) motivoDeOdontologia(nombreHc, e) else motivoHc(nombreHc, e)

// ---------- La lista de consultas (RF-41) ----------

const val ETIQUETA_DE_LA_WEB = "De la web"
const val ETIQUETA_EN_CURSO = "En curso"

/** Spec 105 (RF-20, RF-21): la consulta de la web es de ortodoncia (tipo 1, marca `odo_ortodoncia_<id>`). */
const val ETIQUETA_ORTODONCIA = "Ortodoncia"

/** Spec 104 (RF-14): la consulta creada desde la app mientras su alta no esté confirmada. */
const val TEXTO_FALTA_ENVIAR_CONSULTA = "Falta enviar"

/** Debajo del motivo de RF-60: lo del dispositivo sigue oculto (RF-52), lo que se ve es lo traído de la web. */
const val TEXTO_BAJO_EL_MOTIVO = "Lo ya traído de la web se sigue viendo."

/** Una consulta de la lista: la fecha dd/mm/aaaa y sus etiquetas («Falta enviar», «Ortodoncia», «En curso», «Ya no figura en la web»). */
data class FilaDeConsultaWeb(val consulta: Consulta, val fecha: String, val etiquetas: List<String>)

/**
 * RF-41: las consultas de la web del médico de la sesión ([medicoSesionId]) con ese paciente, de la más nueva a la más vieja (a
 * igual fecha, la creada después: mayor id de la web), con «En curso» y la marca de RF-58. Las del dispositivo (RF-53), las de
 * otros médicos y las anuladas no se listan; sin vínculo con una ficha ([extras] de odontología), ninguna (RF-26, RF-29c).
 * Spec 105 (RF-20): de los dos tipos de la web, para todo médico; las de ortodoncia con «Ortodoncia».
 */
fun listaDeConsultasDeOdontologia(consultas: List<Consulta>, medicoSesionId: Id, extras: List<PacienteExtra>): List<FilaDeConsultaWeb> {
    val deOdontologia = extras.filter { it.especialidad == OdontologiaRepository.ESPECIALIDAD }
    // Spec 104 (RF-79): también mientras la ficha del paciente nuevo está en camino (sus consultas `odp-c…`).
    if (deOdontologia.none { it.clave == PacientesHcRepository.EXTRA_HC_PACIENTE_ID && it.valor.isNotBlank() } && fichaVigente(enviosDeExtras(deOdontologia)) == null) {
        return emptyList()
    }
    val ausentes = deOdontologia.filter { it.clave.startsWith(OdontologiaBackend.PREFIJO_MARCA) }
        .map { it.clave.removePrefix(OdontologiaBackend.PREFIJO_MARCA) }.toSet()
    val deOrtodoncia = consultasDeOrtodoncia(deOdontologia)
    // Spec 104 (RF-14): también la creada desde la app (`odp-c…`) mientras espera su alta, primero a igual fecha y con «Falta enviar».
    return consultas
        .filter { (esDeLaWebOdontologia(it.id) || esPropioOdontologia(it.id)) && it.medicoId == medicoSesionId && it.estado != EstadoConsulta.ANULADA }
        .sortedWith(
            compareByDescending<Consulta> { it.fecha }.thenByDescending { esPropioOdontologia(it.id) }.thenByDescending { remotoIdDeLaWeb(it.id) ?: 0L },
        )
        .map { c ->
            FilaDeConsultaWeb(
                c, fechaParaMostrar(c.fecha),
                listOfNotNull(
                    TEXTO_FALTA_ENVIAR_CONSULTA.takeIf { esPropioOdontologia(c.id) }, ETIQUETA_ORTODONCIA.takeIf { c.id in deOrtodoncia },
                    ETIQUETA_EN_CURSO.takeIf { c.estado == EstadoConsulta.ABIERTA }, YA_NO_FIGURA_EN_LA_WEB.takeIf { c.id in ausentes },
                ),
            )
        }
}

/**
 * RF-60: el texto de la lista vacía. Con un motivo a la vista, ninguno: el motivo dice por qué está vacía (un error nunca se ve
 * como «sin datos»); mientras se lee la primera vez, que se está trayendo.
 */
fun textoSinConsultas(leyendo: Boolean, conMotivo: Boolean): String? = when {
    conMotivo -> null
    leyendo -> "Trayendo las consultas de la web…"
    else -> "Todavía no hay consultas de odontología en la web"
}

/**
 * RF-41b: las marcas de una consulta de la web abierta, junto a «Solo lectura»: «De la web» y, si sigue en curso, «En curso».
 * Spec 105 (RF-21): entre las dos, «Ortodoncia» si es de ortodoncia ([deOrtodoncia], [esConsultaAbiertaDeOrtodoncia]).
 */
fun marcasDeConsultaDeOdontologia(consulta: Consulta, deOrtodoncia: Boolean = false): List<String> =
    listOfNotNull(ETIQUETA_DE_LA_WEB, ETIQUETA_ORTODONCIA.takeIf { deOrtodoncia }, ETIQUETA_EN_CURSO.takeIf { consulta.estado == EstadoConsulta.ABIERTA })

/** Spec 105 (RF-21): la consulta [consultaId] tiene la marca de ortodoncia entre los [extras] de odontología del paciente. */
fun esConsultaAbiertaDeOrtodoncia(consultaId: Id, extras: List<PacienteExtra>): Boolean = consultaId in consultasDeOrtodoncia(extras)
