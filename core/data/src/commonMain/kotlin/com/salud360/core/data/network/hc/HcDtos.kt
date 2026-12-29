package com.salud360.core.data.network.hc

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Cuerpos y respuestas de la API de una historia clínica. Mismo estilo que los DTO de turnosonlinebb:
 * nombres en snake_case del lado del servidor y valores tolerantes, porque el Laravel de cada
 * especialidad puede no informar todavía algún campo.
 */

/**
 * Cuerpo de `POST pacientes/resolver`: la ficha que la app ya tiene. Los nulos viajan como `null`, que las APIs toman
 * como "no vino". La ficha elegida no va acá: cada API la llama distinto y la agrega [PacientesHcApiRemota].
 * Padre, madre y hermanos son de pediatría; el familiar de contacto, de la HC general.
 */
@Serializable
data class HcPacienteRequest(
    val dni: String,
    val nombre: String,
    val apellido: String,
    @SerialName("paciente_id_tobb") val pacienteIdTobb: Long? = null,
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
    val sexo: String? = null,
    val telefono: String? = null,
    val mail: String? = null,
    val domicilio: String? = null,
    val localidad: String? = null,
    @SerialName("obra_social") val obraSocial: String? = null,
    @SerialName("numero_afiliado") val numeroAfiliado: String? = null,
    @SerialName("obra_social_plan") val obraSocialPlan: String? = null,
    @SerialName("nombre_padre") val nombrePadre: String? = null,
    @SerialName("nombre_madre") val nombreMadre: String? = null,
    @SerialName("cantidad_hermanos") val cantidadHermanos: Int? = null,
    @SerialName("nombre_familiar") val nombreFamiliar: String? = null,
    @SerialName("telefono_familiar") val telefonoFamiliar: String? = null,
)

/** Respuesta de `POST pacientes/resolver`; `vinculado_por` es `tobb_id`, `dni`, `elegido` o `nuevo`. */
@Serializable
data class HcResolverRespuesta(
    val paciente: HcPacienteFicha,
    val creado: Boolean = false,
    @SerialName("vinculado_por") val vinculadoPor: String = "",
)

/** Respuesta de `GET pacientes`, la cartera de a páginas. `hay_mas` llega como número: `1` o `0`. */
@Serializable
data class HcCarteraPagina(
    val pacientes: List<HcPacienteFicha> = emptyList(),
    val total: Int = 0,
    val desde: Int = 0,
    @SerialName("hay_mas") val hayMas: Int = 0,
)

@Serializable
data class HcPaciente(
    val id: Long,
    @SerialName("paciente_id_tobb") val pacienteIdTobb: Long = 0,
    val nombre: String = "",
    val apellido: String = "",
    val dni: String = "",
    /** Como lo guarda pediatría («M», «F»); tolerante a que un servidor viejo no lo informe (ver `sexoDesdeHc`). */
    val sexo: String? = null,
)

/** Candidato devuelto cuando hay varios pacientes con el mismo documento. */
@Serializable
data class HcPacienteCandidato(
    val id: Long,
    val nombre: String = "",
    val apellido: String = "",
    val dni: String = "",
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
    @SerialName("cantidad_consultas") val cantidadConsultas: Int = 0,
)

@Serializable
data class HcConsulta(
    val id: Long,
    @SerialName("paciente_id") val pacienteId: Long,
    @SerialName("medico_id") val medicoId: Long,
    @SerialName("medico_nombre") val medicoNombre: String? = null,
    val tipo: String = "control",
    val fecha: String? = null,
    val estado: String = "ABIERTA",
    @SerialName("edad_mostrar") val edadMostrar: String = "",
    val propia: Boolean = true,
    /** Spec 012: la edad guardada en la consulta (`consultas.edad_paciente`; `-2` o `0` = sin edad); null si no la informa. */
    @SerialName("edad_meses") val edadMeses: Int? = null,
)

/**
 * Spec 012: el bloque `desarrollo_paciente` de `GET consultas/{id}`: el desarrollo madurativo de todo el paciente como lo
 * junta la web. `valores`: por hito (`dm_<id>`), el valor de la consulta más reciente que lo tiene; `tramos`: por consulta
 * remota, el `mes` del catálogo de su primer hito. El mismo para cualquier consulta del paciente (incluye la pedida).
 */
@Serializable
data class HcDesarrolloPaciente(
    val version: Int = 0,
    val valores: Map<String, HcValorDesarrollo> = emptyMap(),
    val tramos: Map<String, Int> = emptyMap(),
)

/** Un hito del bloque: `"1"` logrado o `"0"` no logrado, de qué consulta remota viene y su fecha (`AAAA-MM-DD`). */
@Serializable
data class HcValorDesarrollo(
    val valor: String,
    @SerialName("consulta_id") val consultaId: String,
    val fecha: String,
)

/** Cuerpo de `POST consultas/abrir`. */
@Serializable
data class HcAbrirConsulta(
    @SerialName("paciente_id") val pacienteId: Long,
    val tipo: String,
    val fecha: String? = null,
    @SerialName("edad_mostrar") val edadMostrar: String = "",
)

/** Cuerpo de `PUT consultas/{id}/secciones`. */
@Serializable
data class HcSeccionesRequest(val secciones: Map<String, Map<String, String>>)

/**
 * Una fila de una lista (screening, internación, interconsulta, examen complementario).
 *
 * `ref` es el id que tiene en el dispositivo y vuelve en la respuesta emparejado con el de pediatría;
 * `id` es el de pediatría, y va solo si esta fila ya se envió alguna vez. Sin ese par, el segundo
 * envío la duplicaría del otro lado.
 */
@Serializable
data class HcRegistro(
    val ref: String,
    val tipo: String,
    val id: String? = null,
    val fecha: String? = null,
    val campos: Map<String, String> = emptyMap(),
    val borrado: Boolean = false,
    /** Spec 011 (RF-37): en una internación, el id en la web del ítem de antecedentes personales del que cuelga. */
    @SerialName("item_id") val itemId: String? = null,
)

/** Cuerpo de `PUT consultas/{id}/registros`. */
@Serializable
data class HcRegistrosRequest(val registros: List<HcRegistro>)

/** Una fila tal como la devuelve pediatría al leer la consulta. */
@Serializable
data class HcRegistroRemoto(
    val id: String,
    val tipo: String,
    val fecha: String? = null,
    val campos: Map<String, String> = emptyMap(),
    /**
     * Consulta donde se pidió, que no es necesariamente la que se está leyendo: los exámenes
     * complementarios y las interconsultas llegan acumulativos, con toda la historia del paciente.
     * Vacío en las listas que no llevan consulta (los screenings).
     */
    @SerialName("consulta_id") val consultaId: String = "",
    /** Spec 011 (RF-35): con el servidor actualizado, el id en la web del ítem de antecedentes personales del que cuelga una internación. */
    @SerialName("item_id") val itemId: String = "",
    /** Consulta donde se cargó el resultado, o "0" mientras no hay. */
    @SerialName("consulta_respuesta") val consultaRespuesta: String = "",
)

/**
 * Un adjunto tal como lo devuelve pediatría. Puede venir de la web o de otro dispositivo, así que el
 * archivo no está necesariamente en éste: se baja cuando hace falta mostrarlo.
 */
@Serializable
data class HcFotoRemota(
    val id: String,
    val tipo: String,
    val nombre: String = "",
    val url: String = "",
    /** Consulta donde se subió, que no es la del estudio si el resultado llegó después. */
    @SerialName("consulta_id") val consultaId: String = "",
    /** Fila de la lista de la que cuelga (el examen, la internación). */
    @SerialName("padre_id") val padreId: String = "",
)

/** Cuerpo de `PUT consultas/{id}/examen`. */
@Serializable
data class HcExamenRequest(@SerialName("examen_fisico") val examenFisico: Map<String, String>)

/** Cuerpo de `POST consultas/{id}/cerrar`. */
@Serializable
data class HcCerrarConsulta(val fecha: String? = null, @SerialName("edad_mostrar") val edadMostrar: String = "")

/**
 * Una licencia tal como la devuelve la historia clínica: el permiso del médico para entrar.
 *
 * Vive en la base de la especialidad, no en turnos, y se identifica con el **número de médico de
 * turnosonlinebb**, que es como la app conoce a los médicos.
 *
 * `vencida` y `por_vencer` los resuelve la API para que las dos puntas usen la misma regla y la misma
 * fecha de hoy; la app igual las recalcula al mostrar, porque la fecha se puede editar sin recargar.
 */
@Serializable
data class HcLicenciaRemota(
    @SerialName("medico_id_tobb") val medicoIdTobb: Long,
    val vence: String = "",
    @SerialName("aviso_desde") val avisoDesde: String = "",
    val importe: Double = 0.0,
    val activo: Int = 1,
    val vencida: Int = 0,
    @SerialName("por_vencer") val porVencer: Int = 0,
)

/** Cuerpo de `PUT licencias/{medicoIdTobb}`. */
@Serializable
data class HcLicenciaRequest(
    val vence: String,
    @SerialName("aviso_desde") val avisoDesde: String,
    val importe: Double,
    val activo: Int,
)

/**
 * El perfil que devuelve la historia clínica al validar la sesión. Se lee solo por la licencia: lo
 * demás ya lo sabe la app, que se identifica contra turnosonlinebb.
 */
@Serializable
data class HcPerfilRemoto(val licencia: HcLicenciaPropia? = null)

/**
 * Cómo está la licencia del médico que entró. Vencida no llega: el pedido habría sido rechazado
 * antes. Null para el administrador, que no tiene licencia.
 */
@Serializable
data class HcLicenciaPropia(
    val vence: String = "",
    @SerialName("aviso_desde") val avisoDesde: String = "",
    @SerialName("por_vencer") val porVencer: Boolean = false,
)

/**
 * La ficha de un paciente tal como la devuelve `GET pacientes`, la cartera del médico.
 *
 * Es la misma forma que usa el resto de la API de pediatría para un paciente. Hace falta completa
 * porque para el médico que solo usa historia clínica **este es el único lugar de donde salen sus
 * pacientes**: en turnos no tiene ninguno.
 *
 * Pediatría no manda el familiar de contacto y la HC general no manda padre, madre ni hermanos: quedan en su
 * valor por defecto. `fecha_nacimiento` es null si la web no la tiene.
 */
@Serializable
data class HcPacienteFicha(
    val id: Long,
    @SerialName("paciente_id_tobb") val pacienteIdTobb: Long = 0,
    val nombre: String = "",
    val apellido: String = "",
    val dni: String = "",
    val sexo: String? = null,
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
    val telefono: String = "",
    val mail: String = "",
    val domicilio: String = "",
    val localidad: String = "",
    @SerialName("obra_social") val obraSocial: String = "",
    @SerialName("numero_afiliado") val numeroAfiliado: String = "",
    @SerialName("obra_social_plan") val obraSocialPlan: String = "",
    @SerialName("nombre_padre") val nombrePadre: String = "",
    @SerialName("nombre_madre") val nombreMadre: String = "",
    @SerialName("cantidad_hermanos") val cantidadHermanos: Int = 0,
    @SerialName("nombre_familiar") val nombreFamiliar: String = "",
    @SerialName("telefono_familiar") val telefonoFamiliar: String = "",
)
