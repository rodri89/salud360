package com.salud360.core.data.repos

import com.salud360.core.data.medico.hayQuePedir
import com.salud360.core.data.medico.versionDeFoto
import com.salud360.core.data.admin.mismoTurnos
import com.salud360.core.data.admin.fusionarDelInicioDeSesion
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.hcgeneral.codigoHcPorNombre
import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Secretaria
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.tobb.TobbConsultorio
import com.salud360.core.model.tobb.TobbMedico
import com.salud360.core.model.tobb.TobbPerfil
import com.salud360.core.model.tobb.TobbSecretaria
import com.salud360.core.model.turnos.ConfigAgenda
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import com.salud360.core.model.turnos.MedicoModulo
import com.salud360.core.model.turnos.ModuloTurnos
import kotlinx.datetime.DayOfWeek

/**
 * Importa a la base local el perfil que devuelve turnosonlinebb al iniciar sesión: usuario, médico o
 * secretaria, sus consultorios, módulos y configuración de agenda. Los ids se derivan de los de
 * turnosonlinebb (`tobb-u12`, `tobb-m3`, ...) para que sean estables entre inicios de sesión.
 *
 * Los datos propios de Salud 360 que ya existieran (licencia, código de HC de una especialidad) se conservan; las
 * historias clínicas habilitadas las manda turnos y solo se conservan si el servidor no informa el campo. Réplica en el cliente de `TurnosBridge` (server),
 * sin el registro de cambios de sincronización entre dispositivos (eso requiere el servidor propio).
 */
class TurnosImportador(
    private val db: Salud360Db,
    /** Spec 007 (RF-5): la vigencia de los catálogos del administrador, para saber si lo que llega ya es vigente. */
    private val vigencia: VigenciaDelCatalogo? = null,
    /** El turnos actual (su URL): lo vigente de otro turnos no cuenta como vigente. */
    private val turnosActual: String? = null,
    /** Spec 013 (RF-13b): cada versión propia de la foto que informa el perfil, para reintentar la que había fallado. */
    private val alLeerFotoDeMedico: (String) -> Unit = {},
) {
    private fun vigente(catalogo: VigenciaDelCatalogo.Catalogo, id: String): Boolean {
        val v = vigencia?.vigencia(catalogo) ?: return false
        return mismoTurnos(v.origen, turnosActual) && id in v.ids
    }

    /** Importa el perfil que devolvió turnosonlinebb. Devuelve el usuario local. */
    suspend fun importar(p: TobbPerfil): Usuario {
        val rol = when (p.rol) { "admin" -> Rol.ADMIN; "medico" -> Rol.MEDICO; "secretaria" -> Rol.SECRETARIA; else -> throw IllegalStateException("Rol desconocido: ${p.rol}") }
        val email = p.usuario.email.trim().lowercase()
        val existente = db.authQueries.usuarioPorEmail(email).uno { it.toModel() }
        val medico = p.medico
        val secretaria = p.secretaria
        val (nombre, apellido) = when {
            medico != null -> medico.nombre to medico.apellido
            secretaria != null -> secretaria.nombre to secretaria.apellido
            else -> p.usuario.nombre to ""
        }
        val usuario = Usuario(
            id = existente?.id ?: "tobb-u${p.usuario.id}",
            email = email, nombre = nombre.ifBlank { existente?.nombre ?: p.usuario.nombre }, apellido = apellido.ifBlank { existente?.apellido ?: "" },
            rol = rol, foto = existente?.foto, activo = true,
        )
        db.authQueries.upsertUsuario(usuario.toRow(ahoraMillis(), dirty = false))

        when (rol) {
            Rol.MEDICO -> p.medico?.let { importarMedico(it, usuario.id) }
            Rol.SECRETARIA -> p.secretaria?.let { importarSecretaria(it, usuario.id) }
            Rol.ADMIN -> Unit
        }
        return usuario
    }

    private suspend fun importarMedico(m: TobbMedico, usuarioId: String?) {
        // turnosonlinebb manda `consultorio_id: 0` cuando el médico no tiene consultorio (no tiene agenda).
        val consultorioId = m.consultorio?.let { importarConsultorio(it) } ?: m.consultorioId?.takeIf { it > 0 }?.let { "tobb-c$it" }
        val especialidadId = m.especialidadId?.let { importarEspecialidad(it, m.especialidad) }
        val id = "tobb-m${m.id}"
        val previo = db.authQueries.medicoPorId(id).uno { it.toModel() }
        val medico = Medico(
            id = id,
            // Si el médico todavía no inició sesión (lo trajo una secretaria) queda un usuario provisorio.
            usuarioId = usuarioId ?: previo?.usuarioId ?: "tobb-mu${m.id}",
            nombre = m.nombre, apellido = m.apellido,
            telefono = m.telefono ?: "", mail = (m.mail ?: "").lowercase(), sexo = m.sexo ?: "",
            // Spec 013 (RF-17, RF-17b): la imagen por defecto y el vacío son «sin foto» (antes se conservaba la vieja). El
            // perfil no distingue «no vino» de `null`: `null` se toma como ausente y conserva.
            foto = versionDeFoto(m.foto, campoPresente = m.foto != null, guardada = previo?.foto),
            consultorioId = consultorioId, especialidadId = especialidadId,
            especialidadesHc = historiasClinicasDe(m, previo),
            // Tiene agenda y es visible lo que informa turnos (decisión del administrador); sin esos campos rige
            // `tiene_horarios` y el valor previo. El consultorio no entra: lo miran las pantallas (`puedeVerAgenda`).
            tieneTurnos = tieneAgendaDe(m.tieneAgenda, m.tieneHorarios), visibleEnTurnos = visibleDe(m.visibleEnTurnos, previo?.visibleEnTurnos), activo = m.activo == 1,
        )
        db.authQueries.upsertMedico(medico.toRow(ahoraMillis(), dirty = false))
        m.foto?.takeIf { hayQuePedir(it) }?.let(alLeerFotoDeMedico)

        // Módulos de agenda: se marcan activos los que vienen y se desactivan los demás.
        val activos = m.modulos.toSet()
        for (modulo in ModuloTurnos.entries) {
            val mm = MedicoModulo(id, modulo, activo = modulo.codigo in activos)
            db.turnosQueries.upsertMedicoModulo(mm.toRow(ahoraMillis(), dirty = false))
        }
        val cupo = m.cupoPrimerControl.filter { it.dia in 1..7 }.associate { DayOfWeek(it.dia) to it.cantidad }
        val previaConfig = db.turnosQueries.configDeMedico(id).uno { it.toModel() }
        val config = ConfigAgenda(id, ventanaDias = m.ventanaDias, valorConsulta = previaConfig?.valorConsulta ?: 0.0, cupoPrimerControl = cupo)
        db.turnosQueries.upsertConfigAgenda(config.toRow(ahoraMillis(), dirty = false))
    }

    private suspend fun importarSecretaria(s: TobbSecretaria, usuarioId: String) {
        val consultorios = s.consultorios.map { importarConsultorio(it) }
        val medicos = s.medicos.map { m -> importarMedico(m, null); "tobb-m${m.id}" }
        val id = "tobb-s${s.id}"
        val sec = Secretaria(id, usuarioId, s.nombre, s.apellido, consultorioIds = consultorios, medicoIds = medicos, activo = true)
        db.authQueries.upsertSecretaria(sec.toRow(ahoraMillis(), dirty = false))
    }

    private suspend fun importarConsultorio(c: TobbConsultorio): String {
        val id = "tobb-c${c.id}"
        val previo = db.turnosQueries.consultorioPorId(id).uno { it.toModel() }
        // Spec 010: con el estilo y el ícono guardados (el `upsert` posicional los borraría).
        val informado = Consultorio(id, c.nombre.ifBlank { previo?.nombre ?: "Consultorio ${c.id}" }, c.direccion ?: "", c.telefono ?: "", activo = true)
            .conEstiloEIconoDe(previo)
        // Spec 007 (RF-5): no cambia el estado de lo conocido (antes lo dejaba activo); si es vigente, tampoco sus datos.
        val consultorio = fusionarDelInicioDeSesion(previo, informado, vigente(VigenciaDelCatalogo.Catalogo.CONSULTORIOS, id))
        db.turnosQueries.upsertConsultorio(consultorio.toRow(ahoraMillis(), dirty = false))
        return id
    }

    private suspend fun importarEspecialidad(tobbId: Long, nombre: String?): String {
        val id = "tobb-e$tobbId"
        val previa = db.authQueries.especialidadPorId(id).uno { it.toModel() }
        val informada = EspecialidadTurnos(id, nombre?.ifBlank { null } ?: previa?.nombre ?: "Especialidad $tobbId", codigoHc = normalizarCodigoHc(previa?.codigoHc) ?: codigoHcPorNombre(nombre), color = previa?.color, activo = true)
        // Spec 007 (RF-5): no reactiva lo conocido (antes lo dejaba activo); si es vigente, tampoco cambia el nombre. El código
        // de HC se completa como siempre.
        val esp = fusionarDelInicioDeSesion(previa, informada, vigente(VigenciaDelCatalogo.Catalogo.ESPECIALIDADES, id))
            .copy(codigoHc = informada.codigoHc)
        db.authQueries.upsertEspecialidad(esp.toRow(ahoraMillis(), dirty = false))
        return id
    }

    /**
     * Historias clínicas habilitadas al médico. Manda lo que informa turnosonlinebb (`historias_clinicas`, gestionado
     * por el administrador de la web), también si viene vacío (una baja); solo si la web no manda el campo se conserva lo
     * que ya había en el dispositivo (ver [historiasClinicasDeTurnos]). Nunca se deduce de la especialidad: ningún médico
     * ve una historia clínica que el administrador no le habilitó.
     */
    private fun historiasClinicasDe(m: TobbMedico, previo: Medico?): List<String> =
        historiasClinicasDeTurnos(m.historiasClinicas, previo?.especialidadesHc.orEmpty())
}
