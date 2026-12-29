package com.salud360.core.data.network.hc

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Respuestas de la API de la HC de odontología (spec 102), con los nombres de la web. El contrato completo está en
 * `md/API_SALUD360_ODONTOLOGIA.md` del Laravel de odontología. La cartera reusa [HcCarteraPagina] y [HcPacienteFicha]; la
 * licencia del perfil, [HcLicenciaPropia]; el cuerpo para guardar una licencia, [HcLicenciaRequest].
 *
 * Las fechas de las filas llegan como las guarda la web (`created_at` en UTC); las de las consultas, ya en hora de
 * Argentina. La consulta de referencia puede venir `null` (la web la dejó vacía, RF-12).
 */

/** `perfil` de `GET auth/perfil`: el médico de odontología que quedó resuelto y su licencia (RF-8). */
@Serializable
data class PerfilOdontologiaDto(
    val usuario: UsuarioOdontologiaDto? = null,
    val rol: String = "",
    val hc: String = "",
    @SerialName("medico_id_tobb") val medicoIdTobb: Long = 0,
    val licencia: HcLicenciaPropia? = null,
    /** Spec 104 (RF-3): las secciones que escriben en la web; vacía (o un servidor viejo, sin el campo) = todo en solo lectura. */
    @SerialName("secciones_escritura") val seccionesEscritura: List<String> = emptyList(),
)

@Serializable
data class UsuarioOdontologiaDto(val id: Long, val nombre: String = "", val email: String = "")

/**
 * `GET pacientes/{id}/historia` (RF-10): lo de las cinco secciones del paciente y las consultas de la web listadas. Las
 * cuatro listas son obligatorias: una historia sin alguna no se toma por «la web no tiene nada» (RF-57).
 */
@Serializable
data class HistoriaOdontologiaDto(
    @SerialName("paciente_id") val pacienteId: Long,
    val alerta: AlertaWebDto? = null,
    val odontograma: OdontogramaWebDto? = null,
    @SerialName("plan_tratamiento") val planTratamiento: List<PlanWebDto>,
    @SerialName("trabajo_realizado") val trabajoRealizado: List<TrabajoWebDto>,
    val radiografias: List<RadiografiaWebDto>,
    val consultas: List<ConsultaOdontologiaWebDto>,
    /** Spec 105 (RF-2, RF-3): las secciones de ortodoncia; `null` = servidor anterior a la 105 («sin bloque»: no se marca ni borra nada). */
    val ortodoncia: OrtodonciaWebDto? = null,
)

/**
 * Spec 105: el bloque `ortodoncia` de la historia, por paciente. Las tres secciones de una fila llegan como objeto (`{"sin_cargar":
 * true}` si la web no tiene fila; con fila, `sin_cargar: false`, `id`, las columnas de la web tal cual —booleanas, más
 * `tratamiento_medico` y `comentario_historia_medica` en la historia médica—, `consulta_id` y las fechas): las lee
 * `LecturaOrtodoncia`. Las cuatro claves son obligatorias, como las listas de la historia.
 */
@Serializable
data class OrtodonciaWebDto(
    @SerialName("historia_medica") val historiaMedica: JsonObject,
    @SerialName("examen_clinico") val examenClinico: JsonObject,
    @SerialName("examen_intrabucal") val examenIntrabucal: JsonObject,
    /** Todas las cuotas del paciente (orden de la web: fecha e id); vacía = sin cuotas. */
    @SerialName("plan_pagos") val planPagos: List<CuotaWebDto>,
)

/**
 * Una cuota de `plan_pagos`: [valor] como texto con dos decimales y su signo (RF-4); la web manda los textos vacíos o `null` como
 * `""`. [descripcion] y [extra] `null` = la clave no vino (spec 108 RF-16b: no vacía lo ya traído).
 */
@Serializable
data class CuotaWebDto(
    val id: Long,
    val cuota: String = "",
    val valor: String = "0.00",
    val descripcion: String? = null,
    val extra: String? = null,
    val fecha: String? = null,
    val pagado: Boolean = false,
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

/** `alerta_medica`: una por paciente; [alerta] como la guarda la web («si» / «no»). */
@Serializable
data class AlertaWebDto(
    val id: Long,
    val alerta: String = "",
    @SerialName("alerta_descripcion") val alertaDescripcion: String = "",
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    /** Spec 104 (RF-40): la marca con la que la app escribe; si no coincide, la web tiene cambios más nuevos. */
    val version: String? = null,
)

/**
 * `odontogramas`: uno por paciente. [cuadrados] y [circulos] llegan **tal cual** los guarda la web, en el formato actual o en
 * los viejos (RF-43); `null` si la web no tiene un objeto JSON. Los traduce `OdontogramaWeb` (T9).
 */
@Serializable
data class OdontogramaWebDto(
    val id: Long,
    val cuadrados: JsonObject? = null,
    val circulos: JsonObject? = null,
    @SerialName("tiempo_estimado") val tiempoEstimado: String = "",
    @SerialName("plan_tratamiento") val planTratamiento: String = "",
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    /** Spec 104 (RF-40). */
    val version: String? = null,
)

/** Una fila de `plan_tratamiento` (orden de la web: fecha descendente). */
@Serializable
data class PlanWebDto(
    val id: Long,
    @SerialName("trabajo_realizar") val trabajoRealizar: String = "",
    val fecha: String? = null,
    val completado: Boolean = false,
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

/**
 * Una fila de `plan_tratamiento_pagos` (orden de la web: fecha y orden de carga). Los montos llegan como **texto** con dos
 * decimales y signo («1500.50», «-250.50») para no perder precisión: los convierte `MontosOdontologia` (T9). [saldo] es el
 * que guardó la web; la app no lo muestra (RF-44).
 */
@Serializable
data class TrabajoWebDto(
    val id: Long,
    val fecha: String? = null,
    @SerialName("trabajo_realizado") val trabajoRealizado: String = "",
    val debe: String = "0.00",
    val haber: String = "0.00",
    val saldo: String = "0.00",
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    /** Spec 103 (RF-36): la consulta de referencia de la fila es del médico que pidió; `null` = web sin el dato (vieja). */
    @SerialName("del_medico") val delMedico: Boolean? = null,
)

/**
 * Spec 103 (RF-2, RF-12, RF-15, RF-17): `GET deudores`, en una respuesta. [deudores], de mayor a menor deuda, son como mucho los
 * 1000 de mayor deuda; [cantidad] y [total] (exacto, texto con 2 decimales) son de todos; [incompleta] dice si se cortó.
 */
@Serializable
data class DeudoresDto(
    val deudores: List<DeudorDto> = emptyList(),
    val cantidad: Int = 0,
    val total: String = "0.00",
    val incompleta: Boolean = false,
)

/** Un deudor: la ficha de la web ([pacienteId]), sus datos y el saldo **solo con las filas del médico** (texto, 2 decimales). */
@Serializable
data class DeudorDto(
    @SerialName("paciente_id") val pacienteId: Long,
    val apellido: String = "",
    val nombre: String = "",
    val dni: String = "",
    val telefono: String = "",
    val saldo: String = "0.00",
    @SerialName("fecha_ultimo_trabajo") val fechaUltimoTrabajo: String? = null,
)

/** Una radiografía sin sus bytes (se piden aparte con `radiografias/{id}/archivo`); [esImagen] como la web (jpg/jpeg/png). */
@Serializable
data class RadiografiaWebDto(
    val id: Long,
    val titulo: String = "",
    val descripcion: String = "",
    @SerialName("nombre_original") val nombreOriginal: String = "",
    @SerialName("es_imagen") val esImagen: Boolean = false,
    @SerialName("consulta_id") val consultaId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

/**
 * Una consulta de la web listada (RF-41): [estado] `cerrada` o `en_curso` ([activo] 1 o 2); [fecha] (`aaaa-mm-dd`) y
 * [creada] (`aaaa-mm-dd hh:mm:ss`) en hora de Argentina, o `null` si la web no tiene la fecha.
 */
@Serializable
data class ConsultaOdontologiaWebDto(
    val id: Long,
    val estado: String = "cerrada",
    val activo: Int = 1,
    val fecha: String? = null,
    val creada: String? = null,
    /** Spec 105: el tipo de la web (5 odontología general, 1 ortodoncia); `null` = servidor anterior a la 105. */
    val tipo: Int? = null,
)

/**
 * Una licencia de odontología del panel del administrador: la forma de [HcLicenciaRemota] (pediatría) más [filas], cuántas
 * tiene el médico en la web (RF-35: con más de una, la app avisa que se usa la primera).
 */
@Serializable
data class LicenciaOdontologiaDto(
    @SerialName("medico_id_tobb") val medicoIdTobb: Long,
    val vence: String = "",
    @SerialName("aviso_desde") val avisoDesde: String = "",
    val importe: Double = 0.0,
    val activo: Int = 1,
    val vencida: Int = 0,
    @SerialName("por_vencer") val porVencer: Int = 0,
    val filas: Int = 1,
)

/**
 * `GET licencias`: una por médico vinculado, más los números de médico vinculados sin ninguna fila y los repetidos en más de
 * un usuario de la web (RF-37: se muestran sin licencia, con el motivo).
 */
@Serializable
data class LicenciasOdontologiaDto(
    val licencias: List<LicenciaOdontologiaDto>,
    @SerialName("medicos_sin_licencia") val medicosSinLicencia: List<Long> = emptyList(),
    @SerialName("medicos_duplicados") val medicosDuplicados: List<Long> = emptyList(),
)
