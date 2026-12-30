package com.salud360.core.data.network.tobb

import com.salud360.core.model.tobb.TobbCupoPrimerControl
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * Estructuras que devuelve la API `/api/salud360/...` de turnosonlinebb (ver `API_SALUD360.md` en ese repo).
 *
 * Varios campos llegan con tipos distintos según la columna MySQL de origen (el DNI es un entero,
 * los importes `decimal` vienen como texto, etc.), por eso algunos se leen como [JsonPrimitive] y se
 * normalizan en los mappers.
 */
val tobbJson: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; encodeDefaults = false }

@Serializable
data class TobbError(val ok: Boolean = false, val mensaje: String? = null, val codigo: String? = null, val message: String? = null)

@Serializable
data class TobbPacienteResumen(
    val id: Long,
    val nombre: String? = null,
    val apellido: String? = null,
    val dni: JsonPrimitive? = null,
    val telefono: JsonPrimitive? = null,
    val mail: String? = null,
    @SerialName("obra_social") val obraSocial: String? = null,
    @SerialName("numero_afiliado") val numeroAfiliado: JsonPrimitive? = null,
)

/** Turno tal como lo devuelve `AgendaService::formatearTurno`. */
@Serializable
data class TobbTurno(
    val id: Long,
    @SerialName("paciente_id") val pacienteId: Long = 0,
    @SerialName("medico_id") val medicoId: Long,
    @SerialName("consultorio_id") val consultorioId: Long,
    val dia: Int = 0,
    val horario: String,
    val fecha: String,
    val asistio: Int = 0,
    val sobreturno: Int = 0,
    @SerialName("primer_control") val primerControl: Boolean = false,
    val caja: Double = 0.0,
    val comentario: String? = "",
    @SerialName("tipo_turno") val tipoTurno: Int = 1,
    /** Nombre del tipo según el catálogo de turnos; un servidor viejo no lo manda. */
    @SerialName("tipo_turno_nombre") val tipoTurnoNombre: String? = null,
    val especialidad: String? = null,
    @SerialName("otorgado_por") val otorgadoPor: String? = null,
    @SerialName("cancelado_por") val canceladoPor: String? = null,
    /** 1 activo, 0 cancelado, 2 bloqueado por pago pendiente. */
    val activo: Int = 1,
    val pago: Int = 0,
    @SerialName("importe_reserva") val importeReserva: JsonPrimitive? = null,
    val paciente: TobbPacienteResumen? = null,
)

/**
 * `{horario, libre}`; con primer control doble también `horario2`. Con `todos_los_tipos=1` cada horario trae su `tipo_turno` y
 * `tipo_turno_nombre`; un servidor viejo (que ignora el parámetro) no los manda: el tipo queda en 1 y el nombre en `null`.
 */
@Serializable
data class TobbSlot(
    val horario: String,
    val horario2: String? = null,
    val libre: Int = 0,
    @SerialName("tipo_turno") val tipoTurno: Int = 1,
    @SerialName("tipo_turno_nombre") val tipoTurnoNombre: String? = null,
)

@Serializable
data class TobbAgendaDia(
    val fecha: String,
    val dia: Int = 0,
    @SerialName("es_feriado") val esFeriado: Boolean = false,
    val turnos: List<TobbTurno> = emptyList(),
    val slots: List<TobbSlot> = emptyList(),
    @SerialName("cantidad_sobreturnos") val cantidadSobreturnos: Int = 0,
    @SerialName("modulo_caja_comentario") val moduloCajaComentario: Int = 0,
)

@Serializable
data class TobbAgendaSemana(val desde: String = "", val dias: List<TobbAgendaDia> = emptyList())

@Serializable
data class TobbDisponibilidad(
    val fecha: String = "",
    @SerialName("es_feriado") val esFeriado: Boolean = false,
    @SerialName("primer_control_doble") val primerControlDoble: Boolean = false,
    @SerialName("cupo_primer_control_disponible") val cupoPrimerControlDisponible: Boolean? = null,
    val slots: List<TobbSlot> = emptyList(),
)

@Serializable
data class TobbFechas(val fechas: List<String> = emptyList())

@Serializable
data class TobbDiasAtencion(
    @SerialName("dias_semana") val diasSemana: List<Int> = emptyList(),
    @SerialName("fechas_especiales") val fechasEspeciales: List<String> = emptyList(),
)

/** Respuesta de `GET turnos`, `POST turnos` y `POST turnos/bloquear-dia`. */
@Serializable
data class TobbTurnosResponse(
    val turnos: List<TobbTurno> = emptyList(),
    val slots: List<TobbSlot> = emptyList(),
    val cantidad: Int = 0,
    val bloqueados: Int = 0,
)

/** Respuesta de sobreturno, cancelar, asistencia, caja y comentario. */
@Serializable
data class TobbTurnoResponse(
    val turno: TobbTurno? = null,
    @SerialName("cantidad_sobreturnos") val cantidadSobreturnos: Int = 0,
    @SerialName("ya_cancelado") val yaCancelado: Boolean = false,
)

/** Paciente tal como lo devuelve `Salud360Controller::formatearPaciente`. */
@Serializable
data class TobbPaciente(
    val id: Long,
    val nombre: String? = null,
    val apellido: String? = null,
    val dni: JsonPrimitive? = null,
    val telefono: JsonPrimitive? = null,
    val domicilio: String? = null,
    val localidad: String? = null,
    val mail: String? = null,
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
    @SerialName("obra_social") val obraSocial: String? = null,
    @SerialName("numero_afiliado") val numeroAfiliado: JsonPrimitive? = null,
    @SerialName("obra_social_plan") val obraSocialPlan: String? = null,
    @SerialName("afiliado_obligatorio") val afiliadoObligatorio: Int = 0,
    val activo: Int = 1,
    /** Nota interna del consultorio; llega vacía mientras la web no exponga la columna. */
    val nota: String? = null,
)

@Serializable
data class TobbPacientesResponse(val pacientes: List<TobbPaciente> = emptyList(), @SerialName("hay_mas") val hayMas: Boolean = false)

/** Respuesta de `pacientes/vinculados`: todos los pacientes ya vinculados a un médico (sin paginar). */
@Serializable
data class TobbPacientesVinculadosResponse(
    val ok: Boolean = false,
    @SerialName("medico_id") val medicoId: Long = 0,
    val total: Int = 0,
    val pacientes: List<TobbPaciente> = emptyList(),
)

@Serializable
data class TobbPacienteResponse(val paciente: TobbPaciente, val creado: Boolean = false)

/** Horario fijo semanal tal como lo devuelve `GET horarios` (`horario_medicos`). `quincenal` llega solo si la API lo expone. */
@Serializable
data class TobbHorarioFijo(
    val id: Long,
    val dia: Int,
    val horario: String,
    val doble: Int = 0,
    @SerialName("tipo_turno") val tipoTurno: Int = 1,
    /** Nombre del tipo según el catálogo de turnos; un servidor viejo no lo manda. */
    @SerialName("tipo_turno_nombre") val tipoTurnoNombre: String? = null,
    @SerialName("valido_desde") val validoDesde: String? = null,
    @SerialName("valido_hasta") val validoHasta: String? = null,
    val quincenal: Int = 0,
)

@Serializable
data class TobbHorarioEspecial(val id: Long, val horario: String, val doble: Int = 0)

/** Fecha agregada (`fechas_agregadas`) con sus horarios (`horarios_medicos_agregados`). */
@Serializable
data class TobbFechaEspecial(val id: Long, val fecha: String, val dia: Int = 0, val horarios: List<TobbHorarioEspecial> = emptyList())

/** Respuesta de `GET horarios`. */
@Serializable
data class TobbHorariosResponse(
    @SerialName("medico_id") val medicoId: Long = 0,
    @SerialName("consultorio_id") val consultorioId: Long? = null,
    @SerialName("horarios_fijos") val horariosFijos: List<TobbHorarioFijo> = emptyList(),
    @SerialName("fechas_especiales") val fechasEspeciales: List<TobbFechaEspecial> = emptyList(),
    @SerialName("cupo_primer_control") val cupoPrimerControl: List<TobbCupoPrimerControl> = emptyList(),
    @SerialName("ventana_dias") val ventanaDias: Int = 180,
    val modulos: List<Int> = emptyList(),
)

/** Mensaje especial tal como lo devuelve `GET mensajes?medico_id` (solo lectura: la web no expone alta ni edición). */
@Serializable
data class TobbMensaje(
    val id: Long,
    val titulo: String = "",
    val descripcion: String = "",
    @SerialName("valido_desde") val validoDesde: String? = null,
    @SerialName("valido_hasta") val validoHasta: String? = null,
    val activo: Int = 1,
)

@Serializable
data class TobbMensajesResponse(val mensajes: List<TobbMensaje> = emptyList())

/** Respuesta de `POST horarios` (`{id}`) y de `POST horarios/fecha-especial` (`{fecha_especial_id, creados}`). */
@Serializable
data class TobbAltaResponse(val id: Long = 0, @SerialName("fecha_especial_id") val fechaEspecialId: Long = 0)

@Serializable
data class TobbObraSocial(val id: Long, val nombre: String = "")

/** Parte de `GET catalogos` que usa la app (el resto se ignora). */
@Serializable
data class TobbCatalogosResponse(
    @SerialName("obras_sociales") val obrasSociales: List<TobbObraSocial> = emptyList(),
    val medicos: List<TobbMedicoCatalogo> = emptyList(),
    val consultorios: List<TobbConsultorio> = emptyList(),
    val especialidades: List<TobbEspecialidad> = emptyList(),
)

/**
 * Médico como lo lista `GET catalogos`: todos los activos, sin filtrar por quién pregunta. La agenda la deciden
 * [tieneAgenda] y [visibleEnTurnos] (los escribe el administrador con `PUT medicos/{id}/agenda`); [tieneHorarios] es
 * solo el respaldo si el servidor no los informa.
 */
@Serializable
data class TobbMedicoCatalogo(
    val id: Long,
    val nombre: String = "",
    val apellido: String = "",
    val mail: String = "",
    val telefono: String = "",
    val sexo: String? = null,
    val foto: String? = null,
    @SerialName("especialidad_id") val especialidadId: Long = 0,
    @SerialName("consultorio_id") val consultorioId: Long = 0,
    /**
     * Tiene horarios cargados. Es solo el respaldo: cuando el servidor todavía no informa [tieneAgenda] se
     * decide con esto (el consultorio no alcanza, turnos lo exige siempre y el médico que solo usa historia
     * clínica también tiene uno). Por omisión 1, para no esconderle la agenda a nadie.
     */
    @SerialName("tiene_horarios") val tieneHorarios: Int = 1,
    /** Si el administrador le dio agenda de turnos (`0`/`1`). `null` = el servidor no lo informa (no es `0`). */
    @SerialName("tiene_agenda") val tieneAgenda: Int? = null,
    /** Si figura para que el paciente pida turno (`0`/`1`). `null` = el servidor no lo informa. */
    @SerialName("visible_en_turnos") val visibleEnTurnos: Int? = null,
    /** Historias clínicas que el administrador le habilitó. `[]` = ninguna; `null` = el servidor no informa el campo. */
    @SerialName("historias_clinicas") val historiasClinicas: List<String>? = null,
    val activo: Int = 1,
)

/**
 * Spec 010: [foto] es el nombre del archivo del ícono (la versión; `consultorio_sin_foto.png` = sin ícono; null = turnos viejo).
 * `config` (el estilo) no va acá: se lee del JSON crudo con `estiloInformadoDe`, porque el DTO no distingue «ausente» de `null`.
 */
@Serializable
data class TobbConsultorio(val id: Long, val nombre: String = "", val direccion: String = "", val telefono: String = "", val foto: String? = null)

@Serializable
data class TobbEspecialidad(val id: Long, val nombre: String = "", val color: String? = null)

/** Fila de `GET usuarios`: quién puede entrar. En turnosonlinebb los pacientes no están acá. */
@Serializable
data class TobbUsuario(
    val id: Long,
    val nombre: String = "",
    val email: String = "",
    val rol: String = "",
    @SerialName("medico_id") val medicoId: Long? = null,
    @SerialName("secretaria_id") val secretariaId: Long? = null,
    val activo: Int = 1,
)

/** Fila de `GET secretarias`, con los consultorios que atiende. */
@Serializable
data class TobbSecretaria(
    val id: Long,
    val nombre: String = "",
    val apellido: String = "",
    @SerialName("user_id") val userId: Long = 0,
    val email: String = "",
    val consultorios: List<Long> = emptyList(),
)

@Serializable
data class TobbUsuariosResponse(val usuarios: List<TobbUsuario> = emptyList())

@Serializable
data class TobbSecretariasResponse(val secretarias: List<TobbSecretaria> = emptyList())

/**
 * Cuerpo de `POST usuarios`: el alta de un médico o una secretaria.
 *
 * La contraseña es la única que esa persona usa, porque la identidad de toda la app es de
 * turnosonlinebb. La especialidad y el consultorio son obligatorios para el médico: las dos columnas
 * lo son del otro lado, y el consultorio es dónde figura, no dónde atiende.
 */
@Serializable
data class TobbAltaUsuario(
    val nombre: String,
    val apellido: String,
    val email: String,
    val password: String,
    /** `medico`, `secretaria` o `admin`. */
    val rol: String,
    @SerialName("especialidad_id") val especialidadId: Long? = null,
    @SerialName("consultorio_id") val consultorioId: Long? = null,
    val telefono: String = "",
    val sexo: String = "",
    /** Si aparece en las listas donde el paciente elige a quién pedirle turno. */
    @SerialName("mostrar_en_turnos") val mostrarEnTurnos: Boolean = false,
    /**
     * Si el médico tiene agenda de turnos. El alta de médico lo manda siempre (`true` o `false`); secretaria y
     * administrador lo dejan en `null` y no viaja. Con `encodeDefaults = false` el `null` se omite y el `false` no.
     */
    @SerialName("tiene_agenda") val tieneAgenda: Boolean? = null,
    /** Historias clínicas que va a poder abrir desde la app. */
    @SerialName("historias_clinicas") val historiasClinicas: List<String> = emptyList(),
)

/**
 * Cuerpo de `PUT medicos/{id}/agenda` (solo administrador). Solo viaja lo que se tocó (`null` no viaja, `false` sí):
 * así un administrador no pisa con un valor viejo el campo que el otro cambió.
 */
@Serializable
data class TobbAgendaRequest(
    @SerialName("tiene_agenda") val tieneAgenda: Boolean? = null,
    @SerialName("visible_en_turnos") val visibleEnTurnos: Boolean? = null,
)

/**
 * Respuesta `200` de `PUT medicos/{id}/agenda`: el estado final de los dos datos, tal como quedó en turnos, y
 * los turnos vigentes de hoy en adelante (`turnos_futuros`, para avisar al apagar la agenda).
 *
 * Los dos booleanos no tienen valor por omisión: una respuesta que no los traiga no confirma nada y no se toma por buena.
 */
@Serializable
data class TobbAgendaResponse(
    @SerialName("medico_id") val medicoId: Long = 0,
    @SerialName("tiene_agenda") val tieneAgenda: Boolean,
    @SerialName("visible_en_turnos") val visibleEnTurnos: Boolean,
    @SerialName("turnos_futuros") val turnosFuturos: Int = 0,
)

/**
 * Cuerpo de `PUT medicos/{id}/historias-clinicas` (solo administrador): la lista EXACTA de historias clínicas que debe
 * quedar habilitada (`[]` = ninguna). La lista no tiene valor por omisión a propósito: con `encodeDefaults = false` un
 * `emptyList()` por omisión no viajaría, y «ninguna» es un pedido válido.
 */
@Serializable
data class TobbHistoriasClinicasRequest(
    @SerialName("historias_clinicas") val historiasClinicas: List<String>,
)

/**
 * Respuesta `200` de `PUT medicos/{id}/historias-clinicas`: la lista final tal como quedó en turnos (en el orden de su
 * catálogo, que puede diferir de lo pedido). Sin valor por omisión: una respuesta que no la traiga no confirma nada.
 */
@Serializable
data class TobbHistoriasClinicasResponse(
    @SerialName("medico_id") val medicoId: Long = 0,
    @SerialName("historias_clinicas") val historiasClinicas: List<String>,
)

/**
 * Cuerpo de `PUT medicos/{id}/activo` (solo administrador): activar (`true`) o desactivar (`false`) a un médico. Sin
 * valor por omisión a propósito: con `encodeDefaults = false` un `false` por omisión no viajaría.
 */
@Serializable
data class TobbMedicoActivoRequest(val activo: Boolean)

/**
 * Respuesta `200` de `PUT medicos/{id}/activo`: el estado final del médico tal como quedó en turnos. Sin valor por
 * omisión: una respuesta que no lo traiga no confirma nada y no se toma por buena.
 */
@Serializable
data class TobbMedicoActivoResponse(
    @SerialName("medico_id") val medicoId: Long = 0,
    val activo: Boolean,
)

/** Un tipo del catálogo global de tipos de turno (`GET`/`POST tipos-turno`); [activo] llega como `0`/`1`. */
@Serializable
data class TobbTipoTurno(val id: Int, val nombre: String = "", val activo: Int = 1)

/** Respuesta `200` de `GET tipos-turno`. Sin valor por omisión: una respuesta sin la lista no informa nada. */
@Serializable
data class TobbTiposTurnoResponse(val tipos: List<TobbTipoTurno>)

/** Cuerpo de `POST tipos-turno` (solo administrador). */
@Serializable
data class TobbCrearTipoTurnoRequest(val nombre: String)

/** Respuesta `201` de `POST tipos-turno`. Sin valor por omisión: sin el tipo no se sabe qué se creó. */
@Serializable
data class TobbCrearTipoTurnoResponse(val tipo: TobbTipoTurno)

/** Una opción (subtipo) de un tipo habilitado para un médico. */
@Serializable
data class TobbOpcionTipoTurno(val id: Int, val nombre: String = "")

/** Un tipo habilitado para un médico. [primerControl]: `null` = siempre, `1` = solo primera consulta, `0` = solo seguimiento. */
@Serializable
data class TobbTipoDelMedico(
    val id: Int,
    val nombre: String = "",
    @SerialName("primer_control") val primerControl: Int? = null,
    val opciones: List<TobbOpcionTipoTurno> = emptyList(),
)

/**
 * Respuesta `200` de `GET` y de `PUT medicos/{id}/tipos-turno`: los tipos habilitados tal como quedaron en turnos. Sin
 * valor por omisión en [tipos]: una respuesta que no los traiga no confirma nada. [avisos] solo viene en el `PUT`
 * (p. ej. un tipo deshabilitado que todavía tiene horarios).
 */
@Serializable
data class TobbMedicoTiposResponse(
    @SerialName("medico_id") val medicoId: Long = 0,
    val tipos: List<TobbTipoDelMedico>,
    val avisos: List<String> = emptyList(),
)

/**
 * Un tipo del `PUT medicos/{id}/tipos-turno`. [primerControl] no tiene valor por omisión a propósito: con
 * `encodeDefaults = false` un `null` por omisión no viajaría, y `null` es «Siempre». [opciones] sí: `null` = no se
 * tocan las que turnos ya tiene; `[]` = se dejan vacías (y viaja).
 */
@Serializable
data class TobbTipoConfig(
    val id: Int,
    @SerialName("primer_control") val primerControl: Int?,
    val opciones: List<Int>? = null,
)

/** Cuerpo de `PUT medicos/{id}/tipos-turno` (solo administrador): la lista EXACTA que queda habilitada (`[]` = ninguno). */
@Serializable
data class TobbMedicoTiposRequest(val tipos: List<TobbTipoConfig>)

/** El usuario recién creado, con los números que le asignó turnos. */
@Serializable
data class TobbUsuarioCreado(
    val id: Long,
    val nombre: String = "",
    val apellido: String = "",
    val email: String = "",
    val rol: String = "",
    @SerialName("medico_id") val medicoId: Long? = null,
    @SerialName("secretaria_id") val secretariaId: Long? = null,
)

@Serializable
data class TobbAltaUsuarioResponse(val usuario: TobbUsuarioCreado)

/**
 * Cuerpo de `PUT medicos/{id}/historias-clinicas`: todas las historias clínicas que le quedan al médico (turnos
 * deshabilita las que no vienen). Sin valor por omisión a propósito: la lista vacía tiene que viajar, porque del
 * otro lado que falte el campo es `422 datos`, no "ninguna".
 */
@Serializable
data class TobbHistoriasClinicas(@SerialName("historias_clinicas") val historiasClinicas: List<String>)

/** Respuesta del mismo `PUT`: las que quedaron habilitadas, que es lo que se guarda en el dispositivo. */
@Serializable
data class TobbHistoriasClinicasMedico(
    @SerialName("medico_id") val medicoId: Long,
    @SerialName("historias_clinicas") val historiasClinicas: List<String> = emptyList(),
)

/** Fila de `GET obras-sociales?medico_id` (`obra_social_medicos` + nombre). */
@Serializable
data class TobbObraSocialMedico(
    val id: Long,
    @SerialName("obra_social_id") val obraSocialId: Long,
    val nombre: String = "",
    val importe: Double = 0.0,
    @SerialName("importe_reserva") val importeReserva: Double? = null,
    val activo: Int = 1,
)

@Serializable
data class TobbObrasSocialesMedicoResponse(@SerialName("obras_sociales") val obrasSociales: List<TobbObraSocialMedico> = emptyList())

/** Cuerpo de `POST turnos` / `POST turnos/sobreturno`. */
@Serializable
data class TobbNuevoTurno(
    @SerialName("medico_id") val medicoId: Long,
    @SerialName("consultorio_id") val consultorioId: Long,
    @SerialName("paciente_id") val pacienteId: Long,
    val fecha: String,
    val horario: String,
    val horario2: String? = null,
    @SerialName("tipo_turno") val tipoTurno: Int = 1,
    @SerialName("primer_control") val primerControl: Int = 0,
    val comentario: String = "",
)

/** Cuerpo de `POST pacientes` (solo se mandan los campos con valor para no pisar datos de la web). */
@Serializable
data class TobbNuevoPaciente(
    @SerialName("medico_id") val medicoId: Long,
    @SerialName("consultorio_id") val consultorioId: Long? = null,
    val dni: String,
    val nombre: String,
    val apellido: String,
    val telefono: String? = null,
    val mail: String? = null,
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
    val domicilio: String? = null,
    val localidad: String? = null,
    @SerialName("obra_social") val obraSocial: String? = null,
    @SerialName("numero_afiliado") val numeroAfiliado: String? = null,
    @SerialName("obra_social_plan") val obraSocialPlan: String? = null,
    val nota: String? = null,
)

/**
 * Cuerpo de `PUT pacientes/{id}`. El endpoint solo pisa los campos que recibe, y acá se mandan todos los
 * que edita la ficha de la app (con cadena vacía incluida) para que borrar un dato también lo borre en la
 * web. `fechaNacimiento` va nullable: sin fecha cargada no se toca la que tenga turnosonlinebb.
 */
@Serializable
data class TobbPacienteEdicion(
    val dni: String,
    val nombre: String,
    val apellido: String,
    val telefono: String,
    val mail: String,
    val domicilio: String,
    val localidad: String,
    @SerialName("obra_social") val obraSocial: String,
    @SerialName("numero_afiliado") val numeroAfiliado: String,
    @SerialName("obra_social_plan") val obraSocialPlan: String,
    val nota: String,
    @SerialName("fecha_nacimiento") val fechaNacimiento: String? = null,
)

// ---------- Spec 007: especialidades del administrador (`GET`/`POST especialidades`, `PUT especialidades/{id}/activo`) ----------

/** Una especialidad del catálogo del administrador: activas e inactivas, con cuántos médicos activos la tienen (si se informa). */
@Serializable
data class TobbEspecialidadDelAdmin(
    val id: Long,
    val nombre: String,
    val activo: Int,
    @SerialName("medicos_activos") val medicosActivos: Int? = null,
)

/** `GET especialidades`. La lista es obligatoria: sin ella el catálogo no está completo y no cambia nada. */
@Serializable
data class TobbEspecialidadesDelAdminResponse(val especialidades: List<TobbEspecialidadDelAdmin>)

/** Cuerpo de `POST especialidades`. */
@Serializable
data class TobbNombreRequest(val nombre: String)

/** `POST especialidades`: `resultado` es `creada` o `reactivada`. */
@Serializable
data class TobbAltaEspecialidadResponse(val resultado: String, val especialidad: TobbEspecialidadDelAdmin)

/** Cuerpo de `PUT especialidades/{id}/activo` (y de consultorios): un booleano de verdad. */
@Serializable
data class TobbActivoRequest(val activo: Boolean)

/** `PUT especialidades/{id}/activo`: el estado que quedó en turnos. */
@Serializable
data class TobbEspecialidadActivoResponse(val especialidad: TobbEspecialidadDelAdmin, val mensaje: String? = null)

// ---------- Spec 007 (T6b): consultorios del administrador (`GET consultorios-admin`, `POST consultorios`, `PUT consultorios/{id}/activo`) ----------

/** Un consultorio del catálogo del administrador, con las cantidades que informa turnos (si las informa). */
@Serializable
data class TobbConsultorioDelAdmin(
    val id: Long,
    val nombre: String,
    val direccion: String,
    val telefono: String,
    val activo: Int,
    @SerialName("medicos_activos") val medicosActivos: Int? = null,
    @SerialName("secretarias_activas") val secretariasActivas: Int? = null,
    @SerialName("turnos_por_delante") val turnosPorDelante: Int? = null,
    /** Spec 010: como en [TobbConsultorio]; `config` se lee del JSON crudo. */
    val foto: String? = null,
)

/** `GET consultorios-admin`. La lista es obligatoria. */
@Serializable
data class TobbConsultoriosDelAdminResponse(val consultorios: List<TobbConsultorioDelAdmin>)

/** Cuerpo de `POST consultorios`. */
@Serializable
data class TobbConsultorioRequest(val nombre: String, val direccion: String, val telefono: String)

/** Spec 010 (cambio del 2026-12-28): cuerpo de `PUT consultorios/{id}`, con los datos normalizados (teléfono `0` = sin teléfono). */
@Serializable
data class TobbConsultorioDatosRequest(val nombre: String, val direccion: String, val telefono: String)

/** `POST consultorios`: `resultado` es `creado` o `reactivado`. */
@Serializable
data class TobbAltaConsultorioResponse(val resultado: String, val consultorio: TobbConsultorioDelAdmin)

/** `PUT consultorios/{id}/activo`: el estado que quedó en turnos. */
@Serializable
data class TobbConsultorioActivoResponse(val consultorio: TobbConsultorioDelAdmin, val mensaje: String? = null)

