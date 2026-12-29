package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.documentoParaHc
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate

// La ficha de odontología del paciente nuevo desde la app (spec 104, RF-70 a RF-79). Puro: lo usan el repositorio («Nueva
// consulta»), el motor de envío, la lectura (el aviso de la HC) y la lista de consultas.

/** Qué hace «Nueva consulta» en odontología con la web. */
enum class QueHaceNuevaConsulta {
    /** Vinculado: crea la consulta (RF-10). */
    CONSULTA,

    /** Sin ficha (o la ficha salió de la cartera): crea la ficha en la web, asignada al médico, y después la consulta (RF-70). */
    FICHA_Y_CONSULTA,

    /** DNI que no sirve, más de una ficha o sin secciones que escriban: la vista de la 102, sin crear nada (RF-72, RF-74, RF-12). */
    VISTA,
}

/**
 * RF-70, RF-72, RF-74, RF-77: según cómo quedó el vínculo del paciente. Sin poder preguntar (sin señal, sesión…), la ficha va
 * primera en la cola y la web decide al volver (si ya hay una en la cartera la usa, RF-75; si hay varias, la rechaza).
 */
fun queHaceNuevaConsulta(vinculo: VinculoPorDni, escribeAlguna: Boolean): QueHaceNuevaConsulta = when {
    !escribeAlguna -> QueHaceNuevaConsulta.VISTA
    vinculo is VinculoPorDni.Vinculado -> QueHaceNuevaConsulta.CONSULTA
    vinculo is VinculoPorDni.NoSePudo -> QueHaceNuevaConsulta.FICHA_Y_CONSULTA
    vinculo is VinculoPorDni.SinVincular -> when (vinculo.motivo) {
        MotivoSinVinculo.SIN_FICHA, MotivoSinVinculo.YA_NO_VINCULADO -> QueHaceNuevaConsulta.FICHA_Y_CONSULTA
        MotivoSinVinculo.DOCUMENTO_INVALIDO, MotivoSinVinculo.VARIAS_FICHAS -> QueHaceNuevaConsulta.VISTA
    }
    else -> QueHaceNuevaConsulta.VISTA
}

/** RF-71: lo que se manda para crear la ficha, con los datos del paciente en la app al enviarla (DNI como número). */
fun fichaParaEnviar(p: Paciente): Map<String, String> = mapOf(
    "dni" to (documentoParaHc(p.dni) ?: p.dni.trim()),
    "nombre" to p.nombre.trim(),
    "apellido" to p.apellido.trim(),
    "fecha_nacimiento" to (p.fechaNacimiento?.toString() ?: ""),
    "sexo" to when (p.sexo) {
        Sexo.M -> "M"
        Sexo.F -> "F"
        else -> ""
    },
    "telefono" to p.telefono.trim(),
    "mail" to p.mail.trim(),
    "domicilio" to p.domicilio.trim(),
    "localidad" to p.localidad.trim(),
    "obra_social" to p.obraSocial.trim(),
    "numero_afiliado" to p.numeroAfiliado.trim(),
    "obra_social_plan" to p.obraSocialPlan.trim(),
)

/**
 * Spec 104 (RF-75b, cambio del 2026-12-01): marca en `paciente_extra` (local, `dirty = 0`) de que la ficha del paciente ya se
 * completó, se descartó su completado o se creó desde este dispositivo: no se vuelve a mandar.
 */
const val EXTRA_FICHA_COMPLETADA = "odo_ficha_completada"

/**
 * RF-75b: con la primera «Nueva consulta» de un paciente [vinculado] desde este dispositivo va antes un envío para completar su
 * ficha (solo los vacíos, RF-75), salvo que ya esté [marcada] o haya uno en la cola. La consulta no espera a ese envío.
 */
fun completarFichaAntes(vinculado: Boolean, marcada: Boolean, envios: List<EnvioOdontologia>): Boolean =
    vinculado && !marcada && envios.none { it.accion == AccionOdontologia.COMPLETAR_FICHA && it.estado != EstadoEnvioOdontologia.Descartado }

/** En los datos del alta de una consulta: la clave del envío de la ficha de la que depende (RF-77). */
const val DATO_FICHA = "ficha_clave"

const val MOTIVO_FALTA_LA_FICHA = "falta crear la ficha en la web"
const val MOTIVO_FICHA_NO_CREADA = "la ficha no se creó en la web"

/** RF-79 (hasta el 2026-12-01): el aviso mientras la ficha no estaba confirmada. Con RF-79b ya no se muestra. */
const val TEXTO_FICHA_PENDIENTE = "La ficha de odontología se crea en la web al enviar la primera consulta"

/** El código con el que la lectura avisa que la ficha está en camino (`OdontologiaBackend.traerConsultas`). */
const val CODIGO_FICHA_PENDIENTE = "ficha_pendiente"

/**
 * Ids de la alerta y el odontograma (uno por paciente) mientras la ficha no está confirmada: no hay número de ficha para los de
 * la web. Al confirmarla pasan a `odw-alerta-<ficha>` y `odw-odontograma-<ficha>`.
 */
object IdsFichaPendiente {
    fun alerta(pacienteId: Id): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}alerta-$pacienteId"
    fun odontograma(pacienteId: Id): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}odontograma-$pacienteId"

    /** Spec 108: una sección de una fila de ortodoncia; al confirmarse su envío pasa al id de la ficha (`OdontologiaEnvio`). */
    fun seccion(seccion: SeccionDeUnaFila, pacienteId: Id): Id = "${PREFIJO_ODONTOLOGIA_PROPIO}${seccion.name.lowercase()}-$pacienteId"
}

/** RF-76: la ficha del paciente en la cola que todavía vale (una por paciente); la descartada no. */
fun fichaVigente(envios: List<EnvioOdontologia>): EnvioOdontologia? =
    envios.firstOrNull { it.accion == AccionOdontologia.FICHA && it.estado != EstadoEnvioOdontologia.Descartado }

/**
 * El aviso de la HC según cómo va la ficha: solo si la web la rechazó. Mientras se crea no se dice nada (RF-79b, cambio del
 * 2026-12-01: antes, [TEXTO_FICHA_PENDIENTE]).
 */
fun avisoDeLaFicha(ficha: EnvioOdontologia): String? = when (val s = ficha.estado) {
    is EstadoEnvioOdontologia.Rechazado -> "No se pudo crear la ficha de odontología en la web: ${s.motivo}"
    else -> null
}

/** La fecha de nacimiento de una ficha de la web; la vacía de la web (`1000-01-01`, `0000-00-00`) no es una fecha. */
fun fechaDeLaFicha(texto: String?): LocalDate? {
    val t = texto?.trim().orEmpty()
    if (t.isEmpty() || t.startsWith("1000-01-01") || t.startsWith("0000-00-00")) return null
    return runCatching { LocalDate.parse(t.take(10)) }.getOrNull()
}
