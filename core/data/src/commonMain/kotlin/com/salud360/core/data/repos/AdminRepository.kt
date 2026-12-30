package com.salud360.core.data.repos

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.data.admin.filasDeLaPestania
import com.salud360.core.data.admin.elegibles
import com.salud360.core.data.admin.consultoriosDeLaPestania
import com.salud360.core.data.admin.avisoDeOtroTurnos
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.FilaDelCatalogo
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.flujoLista
import com.salud360.core.data.flujoUno
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.odontologia.LicenciaOdontologiaDelPanel
import com.salud360.core.data.odontologia.licenciaDelPanel
import com.salud360.core.data.odontologia.panelDeLicenciasOdontologia
import com.salud360.core.data.odontologia.pedidoDeLicencia
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Secretaria
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/**
 * Administración: usuarios, médicos, secretarias, especialidades y licencias.
 * El alta de usuario (con contraseña) requiere conexión porque la contraseña se guarda solo en el servidor.
 */
class AdminRepository(
    private val db: Salud360Db,
    private val api: ApiClient,
    /**
     * Historias clínicas con API propia (hoy pediatría). Son ellas las dueñas de las licencias: la
     * licencia es el permiso para entrar a *esa* historia clínica y se cobra ahí, así que el panel la
     * lee y la escribe contra la especialidad, no contra la base del dispositivo.
     */
    private val backends: Map<String, HcBackend> = emptyMap(),
    /** Spec 007: los pedidos de especialidades y consultorios a turnos (su dueño); sin él, las altas fallan sin tocar nada. */
    private val agenda: AgendaTurnosOnline? = null,
    /** Spec 007: la vigencia de los catálogos del administrador y el turnos actual; sin ellas, nada es elegible. */
    private val vigencia: VigenciaDelCatalogo? = null,
    private val turnosActual: String? = null,
) {
    private val q get() = db.authQueries

    /**
     * Las que cobran licencias de verdad. Un backend de solo lectura, o que no administra su licencia desde la app
     * ([HcBackend.administraLicencia], spec 005 RF-66: la HC general hasta E5), no es destino: registrarlo, o darle escritura, no
     * debe cambiar nada para un médico solo de esa HC (sin destino, `guardarLicencia` sigue devolviendo true) ni sumar un
     * `false` por defecto a uno que además usa pediatría (RF-61).
     */
    private val destinosDeLicencia get() = backends.filterValues { !it.soloLectura && it.administraLicencia }

    fun observarUsuarios(): Flow<List<Usuario>> = q.usuarios().flujoLista { it.toModel() }
    fun observarUsuariosPorRol(rol: Rol): Flow<List<Usuario>> = q.usuariosPorRol(rol.name).flujoLista { it.toModel() }
    suspend fun usuario(id: Id): Usuario? = q.usuarioPorId(id).uno { it.toModel() }
    suspend fun usuarioPorEmail(email: String): Usuario? = q.usuarioPorEmail(email).uno { it.toModel() }

    fun observarMedicos(): Flow<List<Medico>> = q.medicos().flujoLista { it.toModel() }
    fun observarMedico(id: Id): Flow<Medico?> = q.medicoPorId(id).flujoUno { it.toModel() }
    suspend fun medico(id: Id): Medico? = q.medicoPorId(id).uno { it.toModel() }
    suspend fun medicos(ids: List<Id>): List<Medico> = if (ids.isEmpty()) emptyList() else q.medicosPorIds(ids).lista { it.toModel() }
    suspend fun medicosDeConsultorio(consultorioId: Id): List<Medico> = q.medicosPorConsultorio(consultorioId).lista { it.toModel() }
    suspend fun medicoDeUsuario(usuarioId: Id): Medico? = q.medicoPorUsuario(usuarioId).uno { it.toModel() }

    fun observarSecretarias(): Flow<List<Secretaria>> = q.secretarias().flujoLista { it.toModel() }
    suspend fun secretaria(id: Id): Secretaria? = q.secretariaPorId(id).uno { it.toModel() }

    /**
     * Todas las especialidades del dispositivo, también las no vigentes (RF-7): solo para mostrar el nombre en la tarjeta de
     * un médico que ya la tenía. Los selectores y la pestaña usan [observarEspecialidadesElegibles] y
     * [observarEspecialidadesDeLaPestania].
     */
    fun observarEspecialidades(): Flow<List<EspecialidadTurnos>> = q.especialidades().flujoLista { it.toModel() }

    // ---------- Spec 007: especialidades y consultorios de turnos (RF-1, RF-2, RF-7, RF-9, RF-31, RF-34, RF-44) ----------
    // Turnos es el dueño: la app no crea, activa ni desactiva nada solo en el dispositivo (se quitaron `guardarEspecialidad` y
    // `TurnosRepository.guardarConsultorio`, que escribían con `dirty`). La copia cambia recién con la respuesta de turnos.

    private fun vigenciaDe(catalogo: VigenciaDelCatalogo.Catalogo): Flow<Vigencia?> = vigencia?.observar(catalogo) ?: flowOf(null)

    private val turnos get() = turnosActual.orEmpty()

    private fun observarConsultoriosDelDispositivo(): Flow<List<Consultorio>> = db.turnosQueries.consultorios().flujoLista { it.toModel() }

    /** RF-1, RF-9: las especialidades elegibles (vigentes y activas del turnos actual), por nombre. */
    fun observarEspecialidadesElegibles(): Flow<List<EspecialidadTurnos>> =
        combine(observarEspecialidades(), vigenciaDe(VigenciaDelCatalogo.Catalogo.ESPECIALIDADES)) { lista, v -> elegibles(lista, v, turnos) }

    /** RF-2: las filas de la pestaña «Especialidades» (vigentes, activas e inactivas). */
    fun observarEspecialidadesDeLaPestania(): Flow<List<FilaDelCatalogo>> =
        combine(observarEspecialidades(), vigenciaDe(VigenciaDelCatalogo.Catalogo.ESPECIALIDADES)) { lista, v -> filasDeLaPestania(lista, v, turnos) }

    /** RF-1, RF-9: los consultorios elegibles (vigentes y activos del turnos actual), por nombre. */
    fun observarConsultoriosElegibles(): Flow<List<Consultorio>> =
        combine(observarConsultoriosDelDispositivo(), vigenciaDe(VigenciaDelCatalogo.Catalogo.CONSULTORIOS)) { lista, v -> elegibles(lista, v, turnos) }

    /** RF-34: los consultorios de la pestaña (vigentes, activos e inactivos, con dirección y teléfono). */
    fun observarConsultoriosDeLaPestania(): Flow<List<Consultorio>> =
        combine(observarConsultoriosDelDispositivo(), vigenciaDe(VigenciaDelCatalogo.Catalogo.CONSULTORIOS)) { lista, v -> consultoriosDeLaPestania(lista, v, turnos) }

    /** RF-9: «La lista es de otro turnos…» si el último catálogo guardado es de otro turnos; si no, null. */
    fun observarAvisoDeOtroTurnos(catalogo: VigenciaDelCatalogo.Catalogo): Flow<String?> =
        vigenciaDe(catalogo).map { avisoDeOtroTurnos(it, turnos) }

    /** RF-25: médicos activos por especialidad según turnos (en memoria). */
    val medicosActivosPorEspecialidad: StateFlow<Map<Id, Int>> = agenda?.medicosActivosPorEspecialidad ?: MutableStateFlow(emptyMap())

    /** RF-40: médicos, secretarias y turnos por delante de cada consultorio según turnos (en memoria). */
    val cantidadesPorConsultorio: StateFlow<Map<Id, CantidadesDeConsultorio>> = agenda?.cantidadesPorConsultorio ?: MutableStateFlow(emptyMap())

    private fun conTurnos(): AgendaTurnosOnline =
        agenda ?: throw TobbException(0, "sin_turnos", "La app no tiene configurado el turnos para cambiar el catálogo")

    /** RF-3, RF-6, RF-8: el catálogo de especialidades del administrador; si falla, lanza y no cambia nada. */
    suspend fun traerEspecialidades(): List<EspecialidadDelAdmin> = conTurnos().traerEspecialidadesAdmin()

    /** RF-4, RF-8: el catálogo de consultorios del administrador; si falla, lanza y no cambia nada. */
    suspend fun traerConsultorios(): List<ConsultorioDelAdmin> = conTurnos().traerConsultoriosAdmin()

    /** RF-14, RF-17, RF-18: alta (o reactivación) en turnos; la copia cambia con la respuesta. */
    suspend fun crearEspecialidad(nombre: String): AltaDeEspecialidad = conTurnos().crearEspecialidad(nombre)

    /** RF-24, RF-27, RF-28: activar o desactivar en turnos; la copia toma el estado que devolvió turnos. */
    suspend fun cambiarActivoEspecialidad(id: Id, activo: Boolean): EspecialidadTurnos = conTurnos().cambiarActivoEspecialidad(id, activo)

    /** RF-36 a RF-38: alta (o reactivación con sus datos de antes) en turnos. */
    suspend fun crearConsultorio(nombre: String, direccion: String, telefono: String): AltaDeConsultorio =
        conTurnos().crearConsultorio(nombre, direccion, telefono)

    /** RF-39 a RF-43: activar o desactivar en turnos (`con_turnos` si tiene turnos por delante). */
    suspend fun cambiarActivoConsultorio(id: Id, activo: Boolean): Consultorio = conTurnos().cambiarActivoConsultorio(id, activo)

    fun observarLicencias(): Flow<List<Licencia>> = q.licencias().flujoLista { it.toModel() }
    suspend fun licencia(medicoId: Id): Licencia? = q.licenciaPorMedico(medicoId).uno { it.toModel() }

    /**
     * Trae las licencias de cada historia clínica y las deja en el dispositivo.
     *
     * Quedan limpias (`dirty = false`): el dueño del dato es la especialidad, no este dispositivo, así
     * que no hay nada que empujar después. Las escribe solamente el administrador; para un médico la
     * API no informa ninguna y la pestaña queda como estaba.
     */
    suspend fun sincronizarLicencias() {
        destinosDeLicencia.values.forEach { backend ->
            val ahora = ahoraMillis()
            backend.traerLicencias().forEach { q.upsertLicencia(it.toRow(ahora, dirty = false)) }
        }
    }

    /**
     * Guarda la licencia en el dispositivo y en la historia clínica que la cobra.
     *
     * Primero local, para que la pantalla no espere a la red, y después el envío. Devuelve false si la
     * especialidad no la aceptó: el médico seguiría entrando (o sin entrar) con lo que hay allá, que
     * es lo que manda, así que ese caso hay que mostrarlo y no dejarlo pasar en silencio.
     */
    suspend fun guardarLicencia(l: Licencia): Boolean {
        q.upsertLicencia(l.toRow(ahoraMillis()))
        val destinos = (medico(l.medicoId)?.especialidadesHc ?: emptyList()).mapNotNull { destinosDeLicencia[it] }
        if (destinos.isEmpty()) return true
        val guardada = destinos.map { it.guardarLicencia(l) }.any { it }
        if (guardada) q.upsertLicencia(l.toRow(ahoraMillis(), dirty = false))
        return guardada
    }

    // ---------- Licencias de odontología (spec 102, RF-35 a RF-37, D5) ----------
    // Aparte de las de siempre: se leen y se guardan contra el servidor de odontología y quedan en memoria de quien las pide
    // (el panel). Nunca tocan la tabla `licencia`, que tiene una fila por médico y es la copia de pediatría.

    private val odontologia get() = backends[OdontologiaRepository.ESPECIALIDAD] as? OdontologiaBackend

    /** T19: hay backend de odontología (URL en el entorno): el panel muestra su sección de licencias. Sin URL, como antes. */
    val conLicenciasDeOdontologia: Boolean get() = odontologia != null

    /**
     * RF-35, RF-37: una entrada por cada médico con odontología habilitada (con su licencia, sin fila o sin vínculo con el
     * motivo), leída de la web ahora. Sin backend de odontología (sin URL en el entorno), vacía. Si no se pudo leer, el error.
     */
    suspend fun licenciasDeOdontologia(): Result<List<LicenciaOdontologiaDelPanel>> {
        val backend = odontologia ?: return Result.success(emptyList())
        val medicos = q.medicos().lista { it.toModel() }
            .filter { OdontologiaRepository.ESPECIALIDAD in it.especialidadesHc }
            .map { it.id }
        return try {
            Result.success(panelDeLicenciasOdontologia(medicos, backend.licenciasDelPanel()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * RF-36: guarda [l] en la web de odontología y devuelve lo que quedó allá (para mostrarlo). Si no llega o la web no la
     * acepta, el error, y no queda nada guardado en el dispositivo.
     */
    suspend fun guardarLicenciaDeOdontologia(l: Licencia): Result<LicenciaOdontologiaDelPanel.ConLicencia> {
        val backend = odontologia
            ?: return Result.failure(TobbException(0, "sin_api", "La historia clínica de odontología no tiene API en este entorno"))
        val numero = TobbIds.numero(l.medicoId)
            ?: return Result.failure(TobbException(0, "medico_no_vinculado", "El médico no es de turnosonlinebb"))
        return try {
            Result.success(licenciaDelPanel(backend.guardarLicenciaDelPanel(numero, pedidoDeLicencia(l))))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // El alta de usuarios no está acá: va a turnosonlinebb, que es el dueño de la identidad, por
    // `TurnosRepository.crearUsuario`. La que había pegaba contra el servidor propio de Salud 360,
    // que no está desplegado, y el botón del panel respondía 404 sin explicación.

    /**
     * Los campos solo locales de la tarjeta del médico. Spec 013 (RF-20b): la foto es de turnos y se guarda con
     * `guardarFotoMedico`; acá se conserva la de la fila del dispositivo, así una tarjeta abierta antes de un cambio de foto
     * no vuelve a la versión anterior. Leer y reescribir van en una transacción (también la escritura de la versión en
     * `FotoDelMedico`): una respuesta de subida que llega en el medio espera y no se pierde.
     */
    suspend fun guardarMedico(m: Medico) {
        db.transaction {
            val previo = q.medicoPorId(m.id).uno { it.toModel() }
            q.upsertMedico(m.copy(foto = if (previo != null) previo.foto else m.foto).toRow(ahoraMillis()))
        }
    }
    suspend fun guardarSecretaria(s: Secretaria) = q.upsertSecretaria(s.toRow(ahoraMillis()))

    // Las historias clínicas habilitadas a un médico tampoco están acá: son de turnos y se cambian con
    // `TurnosRepository.guardarHistoriasClinicas`. La que había solo tocaba la base del dispositivo y dejaba al
    // médico `dirty`, sin que turnos se enterara.
    // Tampoco está el «activo» de un usuario: lo guarda turnos (el del usuario médico es el del médico) por
    // `TurnosRepository.guardarActivoMedico`. La que había solo escribía en el dispositivo y la próxima sincronización lo pisaba.

    suspend fun vincularSecretariaMedico(secretariaId: Id, medicoId: Id, vincular: Boolean = true) {
        val s = secretaria(secretariaId) ?: return
        guardarSecretaria(s.copy(medicoIds = if (vincular) (s.medicoIds + medicoId).distinct() else s.medicoIds - medicoId))
    }

    suspend fun vincularSecretariaConsultorio(secretariaId: Id, consultorioId: Id, vincular: Boolean = true) {
        val s = secretaria(secretariaId) ?: return
        guardarSecretaria(s.copy(consultorioIds = if (vincular) (s.consultorioIds + consultorioId).distinct() else s.consultorioIds - consultorioId))
    }
}
