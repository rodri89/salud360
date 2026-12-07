package com.salud360.core.data.admin

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.AltaDeConsultorio
import com.salud360.core.data.repos.AltaDeEspecialidad
import com.salud360.core.data.repos.CantidadesDeConsultorio
import com.salud360.core.model.Id
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Las pestañas «Especialidades» y «Consultorios» del panel del administrador (spec 007, T9 y T9b), sin Compose para poder
// probarlas: qué se pide a turnos, qué se avisa, la confirmación de «Desactivar» y qué queda en curso. La pantalla solo
// dibuja estos estados y llama a estas funciones.

/** La confirmación de «Desactivar» pendiente (RF-25, RF-40): de qué fila y el texto que se muestra. */
data class Confirmacion(val id: Id, val nombre: String, val texto: String)

/** El nombre que trae turnos en el cuerpo de un error (`{"<clave>": {"nombre": …}}`, p. ej. un `409 duplicado`), o null. */
fun nombreDelCuerpo(e: TobbException, clave: String): String? =
    ((e.cuerpo?.get(clave) as? JsonObject)?.get("nombre") as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

fun avisoEspecialidadAgregada(nombre: String) = "Especialidad «$nombre» agregada en turnos"
fun avisoEspecialidadReactivada(nombre: String) = "Se reactivó la especialidad «$nombre» en turnos"
fun avisoEstadoEspecialidad(nombre: String, activo: Boolean) = "Especialidad «$nombre» ${if (activo) "activada" else "desactivada"} en turnos"
fun avisoEstadoConsultorio(nombre: String, activo: Boolean) = "Consultorio «$nombre» ${if (activo) "activado" else "desactivado"} en turnos"

/**
 * Lo común de las dos pestañas: un alta a la vez ([agregando], RF-21), una fila a la vez ([enCurso], RF-29/RF-39) y la
 * confirmación de «Desactivar» ([confirmacion]). [avisar] recibe el texto y si es un error (el snackbar del panel).
 */
abstract class PanelDeCatalogo(
    protected val scope: CoroutineScope,
    protected val actualizar: suspend () -> Unit,
    protected val avisar: (texto: String, esError: Boolean) -> Unit,
) {
    private val _agregando = MutableStateFlow(false)
    val agregando: StateFlow<Boolean> = _agregando

    private val _enCurso = MutableStateFlow<Set<Id>>(emptySet())
    val enCurso: StateFlow<Set<Id>> = _enCurso

    private val _confirmacion = MutableStateFlow<Confirmacion?>(null)
    val confirmacion: StateFlow<Confirmacion?> = _confirmacion

    /** Corre [bloque] como el alta en curso; si ya hay una, nada. */
    protected fun alta(bloque: suspend () -> Unit) {
        if (_agregando.value) return
        _agregando.value = true
        scope.launch {
            try {
                bloque()
            } finally {
                _agregando.value = false
            }
        }
    }

    /** Corre [bloque] con la fila [id] en curso; si ya lo está, nada. */
    protected fun deFila(id: Id, bloque: suspend () -> Unit) {
        if (id in _enCurso.value) return
        _enCurso.update { it + id }
        scope.launch {
            try {
                bloque()
            } finally {
                _enCurso.update { it - id }
            }
        }
    }

    protected fun pedirConfirmacion(c: Confirmacion) {
        _confirmacion.value = c
    }

    /** «Cancelar» en la confirmación: no pasa nada. */
    fun cancelar() {
        _confirmacion.value = null
    }

    /** «Desactivar» en la confirmación: recién ahí se pide a turnos. */
    fun confirmar() {
        val c = _confirmacion.value ?: return
        _confirmacion.value = null
        cambiar(c.id, c.nombre, activo = false)
    }

    protected abstract fun cambiar(id: Id, nombre: String, activo: Boolean)

    /** Lo que pasó con un pedido: lo devuelto, o el error (con la cancelación siempre propagada). */
    protected suspend fun <T> intentar(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

/**
 * Spec 007 (T9, RF-13 a RF-30): la pestaña «Especialidades». [elegibles] son las vigentes y activas (para el duplicado de
 * RF-16); [medicosSegunTurnos] y [medicosLocales] dan la cantidad de la confirmación (RF-25).
 */
class PanelEspecialidades(
    scope: CoroutineScope,
    private val elegibles: suspend () -> List<EspecialidadTurnos>,
    private val crear: suspend (String) -> AltaDeEspecialidad,
    private val cambiarActivo: suspend (Id, Boolean) -> EspecialidadTurnos,
    private val medicosSegunTurnos: () -> Map<Id, Int>,
    private val medicosLocales: suspend (Id) -> Int,
    actualizar: suspend () -> Unit,
    avisar: (texto: String, esError: Boolean) -> Unit,
) : PanelDeCatalogo(scope, actualizar, avisar) {

    /** RF-15: «Agregar en turnos» solo con un nombre. */
    fun puedeAgregar(nombre: String): Boolean = nombre.isNotBlank() && !agregando.value

    /**
     * RF-14 a RF-21: con una activa vigente del mismo nombre, avisa sin pedir (RF-16); si no, pide a turnos y, con la
     * respuesta, avisa creada o reactivada y llama a [alAgregar] (que vacía el campo). Un duplicado de turnos avisa y
     * actualiza la lista (RF-18); un error avisa su motivo y deja el nombre (RF-19, RF-20).
     */
    fun agregar(nombre: String, alAgregar: () -> Unit) {
        if (nombre.isBlank()) return
        alta {
            duplicadoLocal(nombre, elegibles())?.let { avisar(avisoDuplicadoLocal(it.nombre), true); return@alta }
            intentar { crear(nombre) }.fold(
                { r ->
                    avisar(if (r.reactivada) avisoEspecialidadReactivada(r.especialidad.nombre) else avisoEspecialidadAgregada(r.especialidad.nombre), false)
                    alAgregar()
                },
                { e ->
                    val existente = (e as? TobbException)?.takeIf { it.codigo == "duplicado" }?.let { nombreDelCuerpo(it, "especialidad") }
                    avisar(motivoDeTurnos(e, AccionDeCatalogo.CREAR, existente ?: nombre.trim()), true)
                    if ((e as? TobbException)?.codigo == "duplicado") actualizar()
                },
            )
        }
    }

    /** RF-24, RF-25: «Desactivar» pide confirmación; «Activar» va directo. */
    fun pedirCambio(fila: FilaDelCatalogo) {
        if (fila.id in enCurso.value) return
        if (!fila.activo) return cambiar(fila.id, fila.nombre, activo = true)
        scope.launch {
            val texto = textoConfirmacionDesactivar(fila.nombre, medicosSegunTurnos()[fila.id], medicosLocales(fila.id))
            pedirConfirmacion(Confirmacion(fila.id, fila.nombre, texto))
        }
    }

    override fun cambiar(id: Id, nombre: String, activo: Boolean) = deFila(id) {
        intentar { cambiarActivo(id, activo) }.fold(
            { avisar(avisoEstadoEspecialidad(it.nombre, it.activo), false) },
            { e ->
                avisar(motivoDeTurnos(e, AccionDeCatalogo.CAMBIAR_ESTADO, nombre), true)
                if ((e as? TobbException)?.codigo == "especialidad_no_encontrada") actualizar()
            },
        )
    }
}

/**
 * Spec 007 (T9b, RF-34 a RF-44): la pestaña «Consultorios». [elegibles] son los vigentes y activos (duplicado de RF-37);
 * [cantidadesSegunTurnos] y [localesDe] (secretarias, médicos del dispositivo) dan las cantidades de la confirmación (RF-40).
 */
class PanelConsultorios(
    scope: CoroutineScope,
    private val elegibles: suspend () -> List<Consultorio>,
    private val crear: suspend (nombre: String, direccion: String, telefono: String) -> AltaDeConsultorio,
    private val cambiarActivo: suspend (Id, Boolean) -> Consultorio,
    private val cantidadesSegunTurnos: () -> Map<Id, CantidadesDeConsultorio>,
    private val localesDe: suspend (Id) -> Pair<Int, Int>,
    actualizar: suspend () -> Unit,
    avisar: (texto: String, esError: Boolean) -> Unit,
) : PanelDeCatalogo(scope, actualizar, avisar) {

    /** RF-35: «Agregar en turnos» solo con los tres campos válidos y sin otra alta en curso. */
    fun puedeAgregar(nombre: String, direccion: String, telefono: String): Boolean =
        datosDeConsultorio(nombre, direccion, telefono) != null && !agregando.value

    /** RF-35: «El teléfono tiene que tener solo números» si escribió otra cosa; vacío, ninguno. */
    fun avisoDelTelefono(telefono: String): String? = com.salud360.core.data.admin.avisoDelTelefono(telefono)

    /**
     * RF-36 a RF-38: con un activo vigente del mismo nombre avisa sin pedir; si no, pide a turnos y, con la respuesta, avisa
     * agregado o reactivado (con sus datos de antes) y llama a [alAgregar]. Un duplicado de turnos avisa y actualiza la
     * lista; otro error avisa su motivo y deja lo escrito.
     */
    fun agregar(nombre: String, direccion: String, telefono: String, alAgregar: () -> Unit) {
        if (datosDeConsultorio(nombre, direccion, telefono) == null) return
        alta {
            duplicadoLocal(nombre, elegibles())?.let { avisar(avisoConsultorioDuplicadoLocal(it.nombre), true); return@alta }
            intentar { crear(nombre, direccion, telefono) }.fold(
                { r ->
                    avisar(if (r.reactivado) avisoConsultorioReactivado(r.consultorio.nombre) else avisoConsultorioAgregado(r.consultorio.nombre), false)
                    alAgregar()
                },
                { e ->
                    val existente = (e as? TobbException)?.takeIf { it.codigo == "duplicado" }?.let { nombreDelCuerpo(it, "consultorio") }
                    avisar(motivoDeTurnosConsultorio(e, AccionDeCatalogo.CREAR, existente ?: nombre.trim()), true)
                    if ((e as? TobbException)?.codigo == "duplicado") actualizar()
                },
            )
        }
    }

    /** RF-39, RF-40: «Desactivar» pide confirmación; «Activar» va directo. */
    fun pedirCambio(c: Consultorio) {
        if (c.id in enCurso.value) return
        if (!c.activo) return cambiar(c.id, c.nombre, activo = true)
        scope.launch {
            val deTurnos = cantidadesSegunTurnos()[c.id]
            val (secretariasLocal, medicosLocal) = localesDe(c.id)
            val texto = textoConfirmacionDesactivarConsultorio(c.nombre, deTurnos?.secretariasActivas, deTurnos?.medicosActivos, secretariasLocal, medicosLocal)
            pedirConfirmacion(Confirmacion(c.id, c.nombre, texto))
        }
    }

    override fun cambiar(id: Id, nombre: String, activo: Boolean) = deFila(id) {
        intentar { cambiarActivo(id, activo) }.fold(
            { avisar(avisoEstadoConsultorio(it.nombre, it.activo), false) },
            { e ->
                avisar(motivoDeTurnosConsultorio(e, AccionDeCatalogo.CAMBIAR_ESTADO, nombre), true)
                if ((e as? TobbException)?.codigo == "consultorio_no_encontrado") actualizar()
            },
        )
    }
}

