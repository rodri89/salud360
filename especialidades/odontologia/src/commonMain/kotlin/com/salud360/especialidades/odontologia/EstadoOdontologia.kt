package com.salud360.especialidades.odontologia

import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import com.salud360.core.data.odontologia.fechaHoraParaMostrar
import com.salud360.core.data.odontologia.montoParaMostrar
import com.salud360.core.data.repos.ArchivoTraido
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.core.ui.components.StatusChip
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.odontologia.AusenciasOdontologia
import com.salud360.core.data.odontologia.AvisoDeGuardado
import com.salud360.core.data.odontologia.ESPERA_AVISO_GUARDADO_MS
import com.salud360.core.data.odontologia.OdontogramaPaciente
import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.data.odontologia.aceptarMonto
import com.salud360.core.data.odontologia.aceptarMontoDeEntrada
import com.salud360.core.data.odontologia.saldoDeEntrada
import com.salud360.core.data.odontologia.textoInicialDeMonto
import com.salud360.core.data.odontologia.valorDeEdicion
import com.salud360.core.data.odontologia.valorDeEntrada
import com.salud360.core.data.odontologia.validarRadiografiaParaEnviar
import com.salud360.core.data.odontologia.aplicarEdicionPlan
import com.salud360.core.data.odontologia.aplicarEdicionTrabajo
import com.salud360.core.data.odontologia.avisosAlAgregarTrabajo
import com.salud360.core.data.odontologia.avisosAlEditarPlan
import com.salud360.core.data.odontologia.avisosAlEditarTrabajo
import com.salud360.core.data.odontologia.conSaldos
import com.salud360.core.data.odontologia.fechaNuevaDeFila
import com.salud360.core.data.odontologia.ordenarPlan
import com.salud360.core.data.odontologia.saldoActual
import com.salud360.core.data.odontologia.saldoMientrasSeEscribe
import com.salud360.core.data.odontologia.textoObligatorioCargado
import com.salud360.core.data.odontologia.valorDeMonto
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.odontologia.recortarDescripcion
import com.salud360.core.data.odontologia.recortarTitulo
import com.salud360.core.data.odontologia.validarRadiografia
import com.salud360.core.data.repos.AlertaMedica
import com.salud360.core.data.repos.Radiografia
import com.salud360.features.hc.platform.ArchivoElegido
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.Id
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Estado de pantalla de odontología (spec 101). Sin Koin ni Compose de por medio en la lógica: reciben el ámbito, el reloj y
// qué hacer al guardar, así se prueban con tiempo virtual. La pantalla les pasa el `viewModelScope` de la consulta (el
// guardado sigue aunque se cierre la tarjeta), `ahoraMillis` y el repositorio.

/** Espera del autoguardado después del último cambio, como el de la app (RF-8). */
const val ESPERA_AUTOGUARDADO_MS = 600L

/** Cuánto se ve un aviso breve antes de desaparecer solo. */
const val DURACION_AVISO_MS = 3_000L

/**
 * Autoguardado de una sección (RF-8, RF-8b, RF-8c): guarda el último valor [ESPERA_AUTOGUARDADO_MS] después del último cambio.
 * Si se guarda, llama a [alGuardar] (el «Guardado» de la cabecera) y, con [AvisoDeGuardado], a [alAvisar] una sola vez por tanda;
 * si falla, llama a [alFallar] y esa tanda no avisa.
 *
 * Corrección C2 (2026-11-20): [hayCambiosSinGuardar] dice si lo que se ve todavía no está en la base (desde un cambio hasta que
 * se guarda ese último valor; tras una falla sigue en `true`), y [generacion] cambia con cada cambio y cada guardado, para que
 * una recarga que empezó antes no aplique una lectura vieja.
 */
class Autoguardado<T>(
    private val scope: CoroutineScope,
    private val ahora: () -> Long,
    private val guardar: suspend (T) -> Unit,
    private val alGuardar: () -> Unit,
    private val alFallar: (Throwable) -> Unit,
    private val alAvisar: () -> Unit,
) {
    private val aviso = AvisoDeGuardado()
    private var ultimoCambio = 0L
    private var jobGuardar: Job? = null
    private var jobAviso: Job? = null
    private var version = 0

    var hayCambiosSinGuardar = false
        private set
    var generacion = 0
        private set

    /** El último valor que todavía no se guardó (desde [cambiar] hasta que se guarda), para [volcarYa]. */
    private var pendiente: T? = null
    private var hayPendiente = false

    fun cambiar(valor: T) {
        val estaVersion = ++version
        generacion++
        hayCambiosSinGuardar = true
        ultimoCambio = ahora()
        aviso.alCambiar(ultimoCambio)
        pendiente = valor
        hayPendiente = true
        jobAviso?.cancel()
        jobGuardar?.cancel()
        jobGuardar = scope.launch {
            delay(ESPERA_AUTOGUARDADO_MS)
            guardarPendiente(valor, estaVersion)
        }
    }

    /**
     * El botón «Guardar» de la consulta (2026-12-05): guarda ya el último cambio, sin esperar los [ESPERA_AUTOGUARDADO_MS]. Sin nada
     * pendiente no hace nada.
     */
    suspend fun volcarYa() {
        if (!hayPendiente) return
        jobGuardar?.cancel()
        @Suppress("UNCHECKED_CAST")
        guardarPendiente(pendiente as T, version)
    }

    /** Spec 108 (RF-11b): lo que esperaba guardarse ya no se guarda (el borrador se descartó); lo que se ve vuelve a la base. */
    fun descartarPendiente() {
        jobGuardar?.cancel()
        jobAviso?.cancel()
        version++
        generacion++
        hayCambiosSinGuardar = false
        hayPendiente = false
        pendiente = null
    }

    private suspend fun guardarPendiente(valor: T, estaVersion: Int) {
        try {
            guardar(valor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            aviso.alFallar()
            alFallar(e)
            return
        }
        if (version == estaVersion) {
            hayCambiosSinGuardar = false
            hayPendiente = false
            pendiente = null
        }
        generacion++
        aviso.alConfirmarGuardado(ahora())
        alGuardar()
        jobAviso?.cancel()
        jobAviso = scope.launch {
            delay((ESPERA_AVISO_GUARDADO_MS - (ahora() - ultimoCambio)).coerceAtLeast(0))
            if (aviso.avisoEn(ahora())) alAvisar()
        }
    }
}

/**
 * Spec 102 (RF-58): las marcas «Ya no figura en la web» de lo traído que dejó de venir, por paciente. Se leen al abrir y al
 * desplegar cada tarjeta ([recargar]); sin la lectura de la web el repositorio no informa ninguna.
 */
class EstadoAusencias(private val scope: CoroutineScope, private val leer: suspend () -> AusenciasOdontologia) {
    var actuales by mutableStateOf(AusenciasOdontologia())
        private set

    fun recargar() {
        scope.launch { actuales = leer() }
    }

    val marcaDeAlerta: String? get() = YA_NO_FIGURA_EN_LA_WEB.takeIf { actuales.alerta }
    val marcaDeOdontograma: String? get() = YA_NO_FIGURA_EN_LA_WEB.takeIf { actuales.odontograma }
    fun marcaDeFila(id: Id): String? = YA_NO_FIGURA_EN_LA_WEB.takeIf { actuales.fila(id) }
}

/** Un aviso breve (el «snackbar» de la web). */
data class AvisoBreve(val texto: String, val esError: Boolean)

/**
 * El aviso breve que se ve ahora en una sección: cada uno dura [DURACION_AVISO_MS] y desaparece solo; uno nuevo reemplaza al
 * anterior (y corta los que esperaban en [mostrarEnOrden]).
 */
class AvisosBreves(private val scope: CoroutineScope) {
    var actual by mutableStateOf<AvisoBreve?>(null)
        private set
    private var job: Job? = null

    fun mostrar(texto: String, esError: Boolean = false) = mostrarEnOrden(listOf(texto), esError)

    /** Varios avisos, uno después del otro (RF-62c). */
    fun mostrarEnOrden(textos: List<String>, esError: Boolean = false) {
        job?.cancel()
        val avisos = textos.map { AvisoBreve(it, esError) }
        actual = avisos.firstOrNull() ?: return
        job = scope.launch {
            delay(DURACION_AVISO_MS)
            avisos.drop(1).forEach {
                actual = it
                delay(DURACION_AVISO_MS)
            }
            actual = null
        }
    }
}

/**
 * «Alerta Médica» en pantalla (RF-10 a RF-13): lo que se ve, con su autoguardado. Lo guardado se lee al abrir y al desplegar la
 * tarjeta ([recargar], corrección C2) sin contar como cambio (no guarda ni avisa) y sin pisar lo que todavía no se guardó.
 */
class EstadoAlerta(
    private val scope: CoroutineScope,
    ahora: () -> Long,
    guardar: suspend (AlertaMedica) -> Unit,
    /** Lee la alerta guardada del paciente. */
    private val leer: suspend () -> AlertaMedica,
    alGuardar: () -> Unit,
    /** RF-8c: «Error al guardar» en la cabecera (`ConsultaViewModel.avisarFalloLocal`). */
    alFallar: () -> Unit,
    private val avisos: AvisosBreves,
    /**
     * Spec 102 (RF-50): la HC se lee de la web y no se carga nada desde la app: ninguna acción cambia lo que se ve, guarda ni
     * autoguarda. Por defecto `false` (la 101, editable).
     */
    val soloLectura: Boolean = false,
) {
    var alerta by mutableStateOf(AlertaMedica())
        private set

    /** RF-11 y RF-12: el ícono del título y la descripción se ven solo con «SI». */
    val conAlerta: Boolean get() = alerta.alerta == true

    private val autoguardado = Autoguardado(
        scope = scope,
        ahora = ahora,
        guardar = guardar,
        alGuardar = alGuardar,
        alFallar = {
            alFallar()
            avisos.mostrar(TextosOdontologia.ALERTA_FALLO, esError = true)
        },
        alAvisar = { avisos.mostrar(TextosOdontologia.ALERTA_GUARDADA) },
    )

    /** Muestra [guardada] si no hay nada sin guardar: lo tocado y ya guardado sí se reemplaza (otra pestaña, C2). */
    /** El botón «Guardar» de la consulta: guarda ya lo que el autoguardado tenía pendiente. */
    suspend fun volcarYa() = autoguardado.volcarYa()

    fun cargar(guardada: AlertaMedica) {
        if (!autoguardado.hayCambiosSinGuardar) alerta = guardada
    }

    /** Vuelve a leer la base (al abrir y al desplegar la tarjeta); descarta la lectura si mientras tanto hubo un cambio o un guardado. */
    fun recargar() {
        val generacion = autoguardado.generacion
        scope.launch {
            val guardada = leer()
            if (autoguardado.generacion == generacion) cargar(guardada)
        }
    }

    /** RF-12: «NO» oculta la descripción sin borrarla. */
    fun elegir(si: Boolean) = cambiar(alerta.copy(alerta = si))

    fun escribirDescripcion(texto: String) = cambiar(alerta.copy(descripcion = texto))

    private fun cambiar(nueva: AlertaMedica) {
        if (soloLectura) return
        alerta = nueva
        autoguardado.cambiar(nueva)
    }
}

/**
 * «Odontograma» en pantalla (RF-30 a RF-38): el del paciente, con su autoguardado y el aviso «Odontograma guardado
 * correctamente» una vez por tanda. Un gesto que no cambia nada (el centro tapado por la cruz, un toque fuera) no guarda.
 * Ante una falla no hay aviso breve (la spec lo pide solo para la alerta): la cabecera dice «Error al guardar» (RF-8c).
 */
class EstadoOdontograma(
    private val scope: CoroutineScope,
    ahora: () -> Long,
    guardar: suspend (OdontogramaPaciente) -> Unit,
    /** Lee el odontograma guardado del paciente. */
    private val leer: suspend () -> OdontogramaPaciente,
    alGuardar: () -> Unit,
    /** RF-8c: «Error al guardar» en la cabecera (`ConsultaViewModel.avisarFalloLocal`); sin aviso breve. */
    alFallar: () -> Unit,
    avisos: AvisosBreves,
    /**
     * Spec 102 (RF-50): la HC se lee de la web y no se carga nada desde la app: ninguna acción cambia lo que se ve, guarda ni
     * autoguarda. Por defecto `false` (la 101, editable).
     */
    val soloLectura: Boolean = false,
) {
    var odontograma by mutableStateOf(OdontogramaPaciente())
        private set

    private val autoguardado = Autoguardado(
        scope = scope,
        ahora = ahora,
        guardar = guardar,
        alGuardar = alGuardar,
        alFallar = { alFallar() },
        alAvisar = { avisos.mostrar(TextosOdontologia.ODONTOGRAMA_GUARDADO) },
    )

    /** Muestra [guardado] si no hay nada sin guardar (corrección C2). */
    /** El botón «Guardar» de la consulta: guarda ya lo que el autoguardado tenía pendiente. */
    suspend fun volcarYa() = autoguardado.volcarYa()

    fun cargar(guardado: OdontogramaPaciente) {
        if (!autoguardado.hayCambiosSinGuardar) odontograma = guardado
    }

    /** Vuelve a leer la base (al desplegar la tarjeta); descarta la lectura si mientras tanto hubo un cambio o un guardado. */
    fun recargar() {
        val generacion = autoguardado.generacion
        scope.launch {
            val guardado = leer()
            if (autoguardado.generacion == generacion) cargar(guardado)
        }
    }

    fun tocar(pieza: Int, zona: ZonaDiagrama?) = cambiar(odontograma.cambiarPieza(pieza) { aplicarToque(it, zona) })

    fun pulsacionLarga(pieza: Int, zona: ZonaDiagrama?) = cambiar(odontograma.cambiarPieza(pieza) { aplicarPulsacionLarga(it, zona) })

    fun tocarNumero(pieza: Int) = cambiar(odontograma.cambiarPieza(pieza) { it.tocarNumero() })

    fun escribirCasillero(pieza: Int, texto: String) = cambiar(odontograma.cambiarPieza(pieza) { it.escribirCasillero(texto) })

    fun escribirTiempoEstimado(texto: String) = cambiar(odontograma.copy(tiempoEstimado = texto))

    fun escribirPlanTratamiento(texto: String) = cambiar(odontograma.copy(planTratamiento = texto))

    private fun cambiar(nuevo: OdontogramaPaciente) {
        if (soloLectura) return
        if (nuevo == odontograma) return
        odontograma = nuevo
        autoguardado.cambiar(nuevo)
    }
}

/** Lo que «Plan de Tratamiento» lee y escribe; en la app, [OdontologiaRepository] para un paciente y una consulta. */
interface DatosPlan {
    suspend fun leer(): List<TrabajoPlan>
    suspend fun agregar(fecha: LocalDate, texto: String): TrabajoPlan
    /** `false` si la fila ya no existe. */
    suspend fun cambiarFecha(id: Id, fecha: LocalDate): Boolean
    suspend fun marcarCompletado(id: Id, completado: Boolean): Boolean
    suspend fun eliminar(id: Id): Boolean
    /** RF-56c (D13): cambia solo el texto sobre lo que hay en la base; una falla de escritura llega como excepción. */
    suspend fun editarTexto(id: Id, texto: String): ResultadoEdicion
}

/** [DatosPlan] del paciente en el dispositivo; las altas quedan en [consultaId] (RF-6). */
class DatosPlanDelRepositorio(private val repo: OdontologiaRepository, private val pacienteId: Id, private val consultaId: Id) : DatosPlan {
    override suspend fun leer() = repo.plan(pacienteId)
    override suspend fun agregar(fecha: LocalDate, texto: String) = repo.agregarTrabajoPlan(pacienteId, consultaId, fecha, texto)
    override suspend fun cambiarFecha(id: Id, fecha: LocalDate) = repo.cambiarFechaPlan(id, fecha)
    override suspend fun marcarCompletado(id: Id, completado: Boolean) = repo.marcarCompletado(id, completado)
    override suspend fun eliminar(id: Id) = repo.eliminarTrabajoPlan(id)
    override suspend fun editarTexto(id: Id, texto: String) = repo.editarTextoPlan(id, texto)
}

/**
 * «Plan de Tratamiento» en pantalla (RF-50 a RF-58). La tabla siempre en el orden de la web ([ordenarPlan], DW-8). Cada acción
 * se guarda al momento; si falla (o la fila ya no existe), la tabla queda como estaba y sale el aviso de la web (RF-58).
 */
class EstadoPlan(
    private val scope: CoroutineScope,
    private val datos: DatosPlan,
    private val hoy: () -> LocalDate,
    private val avisos: AvisosBreves,
    /**
     * Spec 102 (RF-50): la HC se lee de la web y no se carga nada desde la app: ninguna acción cambia lo que se ve, guarda ni
     * autoguarda. Por defecto `false` (la 101, editable).
     */
    val soloLectura: Boolean = false,
) {
    var trabajos by mutableStateOf(emptyList<TrabajoPlan>())
        private set
    var texto by mutableStateOf("")
        private set
    /** La fila cuya baja espera confirmación (RF-57, DW-3). */
    var bajaPorConfirmar by mutableStateOf<TrabajoPlan?>(null)
        private set

    private val acciones = Acciones(scope, avisos)

    /** Lee la tabla al abrir y al desplegar la tarjeta (C2); no toca el texto a medio escribir ni pisa un alta o baja en curso. */
    fun recargar() = acciones.recargar(datos::leer, sePuede = { bajaPorConfirmar == null }) { trabajos = ordenarPlan(it) }

    fun escribir(nuevo: String) {
        if (soloLectura) return
        texto = nuevo
    }

    /** RF-51 y RF-52. */
    fun agregar() {
        if (soloLectura) return
        if (!textoObligatorioCargado(texto)) {
            avisos.mostrar(TextosOdontologia.INGRESE_TRABAJO_A_REALIZAR, esError = true)
            return
        }
        val aGuardar = texto
        intentar(TextosOdontologia.ERROR_AGREGAR_TRABAJO) {
            val nuevo = datos.agregar(hoy(), aGuardar)
            trabajos = ordenarPlan(trabajos + nuevo)
            if (texto == aGuardar) texto = ""
            avisos.mostrar(TextosOdontologia.TRABAJO_AGREGADO)
        }
    }

    /** RF-54 y RF-54b: vacía o la misma, no se guarda nada. */
    fun cambiarFecha(id: Id, nueva: LocalDate?) {
        if (soloLectura) return
        val actual = trabajos.firstOrNull { it.id == id } ?: return
        val fecha = fechaNuevaDeFila(nueva, actual.fecha) ?: return
        intentar(TextosOdontologia.ERROR_ACTUALIZAR_FECHA) {
            check(datos.cambiarFecha(id, fecha))
            trabajos = ordenarPlan(trabajos.map { if (it.id == id) it.copy(fecha = fecha) else it })
            avisos.mostrar(TextosOdontologia.FECHA_ACTUALIZADA)
        }
    }

    /** RF-55. */
    fun marcarCompletado(id: Id, completado: Boolean) {
        if (soloLectura) return
        intentar(TextosOdontologia.ERROR_ACTUALIZAR_ESTADO) {
            check(datos.marcarCompletado(id, completado))
            trabajos = trabajos.map { if (it.id == id) it.copy(completado = completado) else it }
            avisos.mostrar(if (completado) TextosOdontologia.MARCADO_COMPLETADO else TextosOdontologia.MARCADO_PENDIENTE)
        }
    }

    fun pedirBaja(trabajo: TrabajoPlan) {
        if (soloLectura) return
        bajaPorConfirmar = trabajo
    }

    fun cancelarBaja() {
        bajaPorConfirmar = null
    }

    /** RF-57. */
    fun confirmarBaja() {
        if (soloLectura) return
        val trabajo = bajaPorConfirmar ?: return
        bajaPorConfirmar = null
        intentar(TextosOdontologia.ERROR_ELIMINAR) {
            check(datos.eliminar(trabajo.id))
            trabajos = trabajos.filterNot { it.id == trabajo.id }
            avisos.mostrar(TextosOdontologia.TRABAJO_ELIMINADO)
        }
    }

    // ---------- Edición de una fila (T19; RF-56 a RF-56d, RF-76 a RF-78) ----------

    /** El diálogo «Editar trabajo a realizar» abierto, con lo que se está escribiendo; `null` si está cerrado. */
    var edicion by mutableStateOf<EdicionPlan?>(null)
        private set
    var guardandoEdicion by mutableStateOf(false)
        private set

    /** RF-56: abre el diálogo con el texto actual. Mientras está abierto, la relectura no se aplica (RF-78, C2). */
    fun abrirEdicion(trabajo: TrabajoPlan) {
        if (soloLectura) return
        if (edicion == null) acciones.empezarEdicion()
        edicion = EdicionPlan(trabajo, trabajo.texto)
    }

    fun escribirEdicion(texto: String) {
        if (soloLectura) return
        edicion = edicion?.copy(texto = texto)
    }

    /** RF-76: cerrar sin «Guardar» no cambia nada. */
    fun cancelarEdicion() = cerrarEdicion()

    /** RF-56b a RF-56d, RF-76, RF-77. */
    fun guardarEdicion() {
        if (soloLectura) return
        val abierta = edicion ?: return
        if (guardandoEdicion) return
        avisosAlEditarPlan(abierta.texto).firstOrNull()?.let {
            avisos.mostrar(it, esError = true)
            return
        }
        guardandoEdicion = true
        acciones.lanzar {
            try {
                when (datos.editarTexto(abierta.trabajo.id, abierta.texto)) {
                    ResultadoEdicion.ACTUALIZADO -> {
                        trabajos = ordenarPlan(trabajos.map { if (it.id == abierta.trabajo.id) aplicarEdicionPlan(it, abierta.texto) else it })
                        cerrarEdicion()
                        avisos.mostrar(TextosOdontologia.TRABAJO_ACTUALIZADO)
                    }
                    ResultadoEdicion.SIN_CAMBIOS -> cerrarEdicion()
                    ResultadoEdicion.YA_NO_EXISTE -> {
                        trabajos = trabajos.filterNot { it.id == abierta.trabajo.id }
                        cerrarEdicion()
                        avisos.mostrar(TextosOdontologia.TRABAJO_YA_NO_EXISTE, esError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                avisos.mostrar(TextosOdontologia.ERROR_ACTUALIZAR_TRABAJO, esError = true)
            } finally {
                guardandoEdicion = false
            }
        }
    }

    private fun cerrarEdicion() {
        if (edicion != null) acciones.terminarEdicion()
        edicion = null
    }

    private fun intentar(error: String, accion: suspend () -> Unit) = acciones.intentar(error, accion)
}

/** El diálogo de edición de una fila del plan: la fila como estaba al abrirlo y el texto que se está escribiendo (RF-56). */
data class EdicionPlan(val trabajo: TrabajoPlan, val texto: String)

/** Lo que «Trabajo Realizado» lee y escribe; en la app, [OdontologiaRepository] para un paciente y una consulta. */
interface DatosTrabajos {
    suspend fun leer(): List<TrabajoRealizado>
    suspend fun agregar(fecha: LocalDate, texto: String, debe: Long, haber: Long): TrabajoRealizado
    /** `false` si la fila ya no existe. */
    suspend fun eliminar(id: Id): Boolean
    /** RF-69e (D13, D14): fecha, texto, debe y haber; una falla de escritura llega como excepción. */
    suspend fun editar(id: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long): ResultadoEdicion
}

/** [DatosTrabajos] del paciente en el dispositivo; las altas quedan en [consultaId] (RF-6). */
class DatosTrabajosDelRepositorio(private val repo: OdontologiaRepository, private val pacienteId: Id, private val consultaId: Id) : DatosTrabajos {
    override suspend fun leer() = repo.trabajosRealizados(pacienteId).map { it.trabajo }
    override suspend fun agregar(fecha: LocalDate, texto: String, debe: Long, haber: Long) =
        repo.agregarTrabajoRealizado(pacienteId, consultaId, fecha, texto, debe, haber)
    override suspend fun eliminar(id: Id) = repo.eliminarTrabajoRealizado(id)
    // Spec 104 (RF-25): con la web, la consulta de referencia pasa a la consulta desde la que se edita.
    override suspend fun editar(id: Id, fecha: LocalDate, texto: String, debe: Long, haber: Long) =
        repo.editarTrabajoRealizado(id, fecha, texto, debe, haber, consultaId = consultaId)
}

/**
 * «Trabajo Realizado» en pantalla (RF-60 a RF-69b). La tabla va por fecha y orden de carga con los saldos calculados
 * ([conSaldos], RF-64). El campo «Saldo» muestra el saldo actual al abrir, agregar o eliminar (RF-66) y debe − haber mientras se
 * escriben los montos (RF-67). Si una acción falla, la tabla, el saldo y los campos quedan como estaban (RF-69b).
 */
class EstadoTrabajos(
    private val scope: CoroutineScope,
    private val datos: DatosTrabajos,
    hoy: () -> LocalDate,
    private val avisos: AvisosBreves,
    /**
     * Spec 102 (RF-50): la HC se lee de la web y no se carga nada desde la app: ninguna acción cambia lo que se ve, guarda ni
     * autoguarda. Por defecto `false` (la 101, editable).
     */
    val soloLectura: Boolean = false,
    /**
     * Spec 104 (RF-24, RF-52): la HC se lee de la web: los montos tienen hasta 2 decimales, se muestran con coma y viajan en
     * centavos, como las filas de la web. Sin la web (la 101), enteros.
     */
    val conDecimales: Boolean = false,
) {
    private var trabajos by mutableStateOf(emptyList<TrabajoRealizado>())

    /** Las filas de la tabla, en el orden de RF-64 y con su saldo. */
    val filas: List<TrabajoConSaldo> get() = conSaldos(trabajos)

    /** RF-60: hoy por defecto; `null` si el médico la borró (RF-62b). */
    var fecha by mutableStateOf<LocalDate?>(hoy())
        private set
    var texto by mutableStateOf("")
        private set
    var debe by mutableStateOf("")
        private set
    var haber by mutableStateOf("")
        private set
    var saldoMostrado by mutableStateOf(0L)
        private set
    /** La fila cuya baja espera confirmación (RF-68, DW-3). */
    var bajaPorConfirmar by mutableStateOf<TrabajoRealizado?>(null)
        private set

    private val acciones = Acciones(scope, avisos)

    /**
     * Lee la tabla al abrir y al desplegar la tarjeta (C2): no toca fecha, texto ni montos a medio escribir ni pisa un alta o baja
     * en curso. «Saldo» pasa al saldo actual (RF-66) salvo que se estén escribiendo montos (RF-67).
     */
    fun recargar() = acciones.recargar(datos::leer, sePuede = { bajaPorConfirmar == null }) {
        trabajos = it
        if (debe.isEmpty() && haber.isEmpty()) saldoMostrado = saldoActual(filas)
    }

    fun cambiarFecha(nueva: LocalDate?) {
        if (soloLectura) return
        fecha = nueva
    }

    fun escribir(nuevo: String) {
        if (soloLectura) return
        texto = nuevo
    }

    /** RF-61 y RF-67: si el monto no se acepta, queda el anterior y «Saldo» no cambia. */
    fun escribirDebe(nuevo: String) {
        if (soloLectura) return
        val aceptado = aceptarMontoDeEntrada(nuevo, debe, conDecimales)
        if (aceptado == debe) return
        debe = aceptado
        saldoMostrado = saldoDeEntrada(debe, haber, conDecimales)
    }

    fun escribirHaber(nuevo: String) {
        if (soloLectura) return
        val aceptado = aceptarMontoDeEntrada(nuevo, haber, conDecimales)
        if (aceptado == haber) return
        haber = aceptado
        saldoMostrado = saldoDeEntrada(debe, haber, conDecimales)
    }

    /** RF-62 a RF-63: valida en el orden de RF-62c; agrega también con debe y haber en 0; la fecha queda como estaba. */
    fun agregar() {
        if (soloLectura) return
        val errores = avisosAlAgregarTrabajo(texto, fecha)
        if (errores.isNotEmpty()) {
            avisos.mostrarEnOrden(errores, esError = true)
            return
        }
        val enFecha = fecha ?: return
        val conTexto = texto
        val conDebe = debe
        val conHaber = haber
        intentar(TextosOdontologia.ERROR_AGREGAR_TRABAJO) {
            val nuevo = datos.agregar(enFecha, conTexto, valorDeEntrada(conDebe, conDecimales), valorDeEntrada(conHaber, conDecimales))
            trabajos = trabajos + nuevo
            if (texto == conTexto) texto = ""
            if (debe == conDebe) debe = ""
            if (haber == conHaber) haber = ""
            saldoMostrado = saldoActual(filas)
            avisos.mostrar(TextosOdontologia.TRABAJO_AGREGADO)
        }
    }

    fun pedirBaja(trabajo: TrabajoRealizado) {
        if (soloLectura) return
        bajaPorConfirmar = trabajo
    }

    fun cancelarBaja() {
        bajaPorConfirmar = null
    }

    /** RF-68: los saldos de las filas siguientes se recalculan solos ([filas]). */
    fun confirmarBaja() {
        if (soloLectura) return
        val trabajo = bajaPorConfirmar ?: return
        bajaPorConfirmar = null
        intentar(TextosOdontologia.ERROR_ELIMINAR) {
            check(datos.eliminar(trabajo.id))
            trabajos = trabajos.filterNot { it.id == trabajo.id }
            saldoMostrado = saldoActual(filas)
            avisos.mostrar(TextosOdontologia.TRABAJO_ELIMINADO)
        }
    }

    // ---------- Edición de una fila (T19; RF-66, RF-69c a RF-69f, RF-76 a RF-78) ----------

    /** El diálogo «Editar trabajo realizado» abierto, con lo que se está escribiendo; `null` si está cerrado. */
    var edicion by mutableStateOf<EdicionTrabajo?>(null)
        private set
    var guardandoEdicion by mutableStateOf(false)
        private set

    /** RF-69c: abre el diálogo con los valores actuales. Mientras está abierto, la relectura no se aplica (RF-78, C2). */
    fun abrirEdicion(trabajo: TrabajoRealizado) {
        if (soloLectura) return
        if (edicion == null) acciones.empezarEdicion()
        edicion = EdicionTrabajo(
            trabajo, trabajo.fecha, trabajo.texto, textoInicialDeMonto(trabajo.debe, conDecimales), textoInicialDeMonto(trabajo.haber, conDecimales),
        )
    }

    fun cambiarFechaEdicion(fecha: LocalDate?) {
        if (soloLectura) return
        edicion = edicion?.copy(fecha = fecha)
    }

    fun escribirEdicion(texto: String) {
        if (soloLectura) return
        edicion = edicion?.copy(texto = texto)
    }

    /** RF-69d: las reglas de montos del alta (RF-61). */
    fun escribirDebeEdicion(nuevo: String) {
        if (soloLectura) return
        edicion = edicion?.let { it.copy(debe = aceptarMontoDeEntrada(nuevo, it.debe, conDecimales)) }
    }

    fun escribirHaberEdicion(nuevo: String) {
        if (soloLectura) return
        edicion = edicion?.let { it.copy(haber = aceptarMontoDeEntrada(nuevo, it.haber, conDecimales)) }
    }

    /** RF-76: cerrar sin «Guardar» no cambia nada. */
    fun cancelarEdicion() = cerrarEdicion()

    /** RF-69d a RF-69f, RF-76, RF-77; «Saldo» según RF-66. */
    fun guardarEdicion() {
        if (soloLectura) return
        val abierta = edicion ?: return
        if (guardandoEdicion) return
        val errores = avisosAlEditarTrabajo(abierta.texto, abierta.fecha)
        if (errores.isNotEmpty()) {
            avisos.mostrarEnOrden(errores, esError = true)
            return
        }
        val fecha = abierta.fecha ?: return
        // RF-24b: un monto sin tocar vuelve exacto (el repositorio lo manda como vino de la web).
        val debeNuevo = valorDeEdicion(abierta.debe, abierta.trabajo.debe, conDecimales)
        val haberNuevo = valorDeEdicion(abierta.haber, abierta.trabajo.haber, conDecimales)
        guardandoEdicion = true
        acciones.lanzar {
            try {
                when (datos.editar(abierta.trabajo.id, fecha, abierta.texto, debeNuevo, haberNuevo)) {
                    ResultadoEdicion.ACTUALIZADO -> {
                        trabajos = trabajos.map {
                            if (it.id == abierta.trabajo.id) aplicarEdicionTrabajo(it, fecha, abierta.texto, debeNuevo, haberNuevo) else it
                        }
                        alCambiarLaTabla()
                        cerrarEdicion()
                        avisos.mostrar(TextosOdontologia.TRABAJO_ACTUALIZADO)
                    }
                    ResultadoEdicion.SIN_CAMBIOS -> cerrarEdicion()
                    ResultadoEdicion.YA_NO_EXISTE -> {
                        trabajos = trabajos.filterNot { it.id == abierta.trabajo.id }
                        alCambiarLaTabla()
                        cerrarEdicion()
                        avisos.mostrar(TextosOdontologia.TRABAJO_YA_NO_EXISTE, esError = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                avisos.mostrar(TextosOdontologia.ERROR_ACTUALIZAR_TRABAJO, esError = true)
            } finally {
                guardandoEdicion = false
            }
        }
    }

    /** RF-66 y RF-69e: «Saldo» pasa al saldo actual, salvo que se estén escribiendo montos en el alta (RF-67). */
    private fun alCambiarLaTabla() {
        if (debe.isEmpty() && haber.isEmpty()) saldoMostrado = saldoActual(filas)
    }

    private fun cerrarEdicion() {
        if (edicion != null) acciones.terminarEdicion()
        edicion = null
    }

    private fun intentar(error: String, accion: suspend () -> Unit) = acciones.intentar(error, accion)
}

/**
 * El diálogo de edición de una fila del trabajo realizado: la fila como estaba al abrirlo y lo que se está escribiendo
 * (fecha `null` si se borró; montos como texto, con las reglas de [aceptarMonto]) (RF-69c).
 */
data class EdicionTrabajo(val trabajo: TrabajoRealizado, val fecha: LocalDate?, val texto: String, val debe: String, val haber: String)

/** Lo que «Radiografías» lee y escribe; en la app, [OdontologiaRepository] y el `ArchivoStore` para un paciente y una consulta. */
interface DatosRadiografias {
    suspend fun leer(): List<Radiografia>
    /** Falla (sin escribir nada) si la imagen no es válida o el dispositivo no la puede guardar (RF-23b). */
    suspend fun agregar(titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate): Result<Radiografia>
    /** `false` si ya no existe. */
    suspend fun eliminar(id: Id): Boolean
    /** Los bytes de la imagen guardada en el dispositivo, o `null` si no están. */
    suspend fun imagen(radiografia: Radiografia): ByteArray?

    /**
     * Spec 102 (RF-45 a RF-47b): el archivo para mostrarlo o abrirlo; el de una radiografía de la web se baja si no está. Por
     * defecto, el del dispositivo ([imagen]): si no está, [ArchivoTraido.NoEsta], sin aviso (la 101).
     */
    suspend fun traer(radiografia: Radiografia): ArchivoTraido =
        imagen(radiografia)?.let { ArchivoTraido.Listo(it, guardado = true) } ?: ArchivoTraido.NoEsta
}

/** [DatosRadiografias] del paciente en el dispositivo; las altas quedan en [consultaId] (RF-6). Nada pasa por el envío (RNF-2). */
class DatosRadiografiasDelRepositorio(
    private val repo: OdontologiaRepository,
    private val archivos: ArchivoStore,
    private val pacienteId: Id,
    private val consultaId: Id,
) : DatosRadiografias {
    override suspend fun leer() = repo.radiografias(pacienteId)
    override suspend fun agregar(titulo: String, descripcion: String, nombre: String, bytes: ByteArray, fecha: LocalDate) =
        repo.agregarRadiografia(pacienteId, consultaId, titulo, descripcion, nombre, bytes, fecha)
    override suspend fun eliminar(id: Id) = repo.eliminarRadiografia(id)
    override suspend fun imagen(radiografia: Radiografia) = radiografia.archivo.rutaLocal?.let { archivos.leer(it) }
    override suspend fun traer(radiografia: Radiografia) = repo.archivoDeRadiografia(radiografia)
}

/** Spec 102 (RF-46, RF-47c): qué pasó al pedirle al sistema que abra un archivo. En la web, abrir es descargar: siempre [ABIERTO]. */
enum class ResultadoDeAbrir { ABIERTO, SIN_APP }

/** RF-75 y RF-45: dd/mm/aaaa hh:mm; la de la web, la de carga en hora de Argentina; la del dispositivo, la del alta en su hora. */
fun fechaHoraDeRadiografia(radiografia: Radiografia): String =
    fechaHoraParaMostrar(
        radiografia.fechaHora ?: Instant.fromEpochMilliseconds(radiografia.alta).toLocalDateTime(TimeZone.currentSystemDefault()),
    )

/** RF-44b: los montos de la web con dos decimales, coma y signo («1500,50», «-250,50»); los del dispositivo, enteros (la 101). */
fun textoDeMonto(valor: Long, deLaWeb: Boolean): String = if (deLaWeb) montoParaMostrar(valor) else "$valor"

/** RF-26: el título de la imagen completa, o «Radiografía» si no tiene. */
fun tituloParaVer(radiografia: Radiografia): String = radiografia.titulo.ifBlank { TextosOdontologia.RADIOGRAFIA }

/**
 * «Radiografías» en pantalla (RF-20 a RF-27). Valida al tocar «Subir Radiografía» con [validarRadiografia] (el aviso de la
 * primera condición que falla); si el dispositivo no puede guardar, no agrega y conserva título, descripción e imagen (RF-23b).
 * La galería va de la más nueva a la más vieja (RF-24).
 */
class EstadoRadiografias(
    private val scope: CoroutineScope,
    private val datos: DatosRadiografias,
    private val hoy: () -> LocalDate,
    private val avisos: AvisosBreves,
    /**
     * Spec 102 (RF-50): la HC se lee de la web y no se carga nada desde la app: ninguna acción cambia lo que se ve, guarda ni
     * autoguarda. Por defecto `false` (la 101, editable).
     */
    val soloLectura: Boolean = false,
    /**
     * Spec 104 (RF-26): la sección escribe en la web: también ZIP/RAR hasta 50 MB, con el orden y los textos de la web. Sin la
     * web (la 101), solo imágenes con sus textos.
     */
    val conLaWeb: Boolean = false,
) {
    var radiografias by mutableStateOf(emptyList<Radiografia>())
        private set
    var titulo by mutableStateOf("")
        private set
    var descripcion by mutableStateOf("")
        private set
    var elegida by mutableStateOf<ArchivoElegido?>(null)
        private set
    var subiendo by mutableStateOf(false)
        private set
    /** La que se ve completa (RF-26). */
    var viendo by mutableStateOf<Radiografia?>(null)
        private set
    var bajaPorConfirmar by mutableStateOf<Radiografia?>(null)
        private set

    private val acciones = Acciones(scope, avisos)

    /** Lee la galería al abrir y al desplegar la tarjeta (C2): no toca lo elegido ni pisa una subida o baja en curso. */
    fun recargar() =
        acciones.recargar(datos::leer, sePuede = { bajaPorConfirmar == null }) { radiografias = it.sortedByDescending { r -> r.alta } }

    /** RF-20: no acepta más de 255 caracteres. */
    fun escribirTitulo(nuevo: String) {
        if (soloLectura) return
        titulo = recortarTitulo(nuevo)
    }

    /** RF-20: no acepta más de 1000 caracteres. */
    fun escribirDescripcion(nuevo: String) {
        if (soloLectura) return
        descripcion = recortarDescripcion(nuevo)
    }

    fun elegir(archivo: ArchivoElegido) {
        if (soloLectura) return
        elegida = archivo
    }

    /** RF-21 a RF-23b. */
    fun subir() {
        if (soloLectura) return
        if (subiendo) return
        val imagen = elegida
        val problema = if (conLaWeb) validarRadiografiaParaEnviar(imagen?.nombre, imagen?.bytes, titulo, descripcion) else validarRadiografia(imagen?.nombre, imagen?.bytes)
        problema?.let {
            avisos.mostrar(it, esError = true)
            return
        }
        imagen ?: return
        val conTitulo = titulo
        val conDescripcion = descripcion
        subiendo = true
        acciones.lanzar {
            try {
                datos.agregar(conTitulo, conDescripcion, imagen.nombre, imagen.bytes, hoy())
                    .onSuccess { nueva ->
                        radiografias = (radiografias + nueva).sortedByDescending { it.alta }
                        if (titulo == conTitulo) titulo = ""
                        if (descripcion == conDescripcion) descripcion = ""
                        if (elegida === imagen) elegida = null
                        avisos.mostrar(TextosOdontologia.RADIOGRAFIA_SUBIDA)
                    }
                    // Spec 104: el rechazo de la validación de la web llega con su texto; si no entra en el dispositivo, el de la 101 (RF-23b).
                    .onFailure { e ->
                        val texto = (e as? IllegalArgumentException)?.message?.takeIf { conLaWeb } ?: TextosOdontologia.ERROR_GUARDAR_RADIOGRAFIA
                        avisos.mostrar(texto, esError = true)
                    }
            } finally {
                subiendo = false
            }
        }
    }

    /** RF-47: las de la web que no se pudieron traer (en su lugar, «No se pudo traer el archivo» con «Reintentar»). */
    var fallidas by mutableStateOf(emptySet<Id>())
        private set

    /** Sube con cada «Reintentar»: la pantalla lo usa para volver a pedir las miniaturas. */
    var intentos by mutableStateOf(0)
        private set

    /** El ZIP/RAR que se está bajando para abrir (un toque a la vez). */
    var abriendo by mutableStateOf<Id?>(null)
        private set

    fun noSePudoTraer(radiografia: Radiografia): Boolean = radiografia.id in fallidas

    /**
     * Los bytes para mostrar (RF-45): los del dispositivo o, si es de la web y no están, los que se bajan. Si no se pudo guardar
     * (sin espacio, RF-47b) se ven igual y se avisa; si no llegaron, queda en [fallidas] (RF-47).
     */
    suspend fun imagen(radiografia: Radiografia): ByteArray? = when (val t = datos.traer(radiografia)) {
        is ArchivoTraido.Listo -> {
            if (!t.guardado) avisos.mostrar(TextosOdontologia.SIN_ESPACIO_PARA_EL_ARCHIVO, esError = true)
            fallidas = fallidas - radiografia.id
            t.bytes
        }
        ArchivoTraido.NoSePudo -> {
            fallidas = fallidas + radiografia.id
            null
        }
        ArchivoTraido.NoEsta -> null
    }

    /** RF-47: «Reintentar» vuelve a pedir el archivo; la radiografía nunca sale de la lista. */
    fun reintentar(radiografia: Radiografia) {
        fallidas = fallidas - radiografia.id
        intentos++
    }

    /**
     * RF-46, RF-47c: baja (si no está) un ZIP o RAR y lo abre con [abrirCon] (el visor del sistema; en la web, la descarga). Sin
     * app para abrirlo, avisa; el archivo queda guardado igual.
     */
    fun abrir(radiografia: Radiografia, abrirCon: suspend (nombre: String, mime: String, bytes: ByteArray) -> ResultadoDeAbrir) {
        if (abriendo != null) return
        abriendo = radiografia.id
        scope.launch {
            try {
                val bytes = imagen(radiografia) ?: return@launch
                if (abrirCon(radiografia.archivo.nombre, radiografia.archivo.mime, bytes) == ResultadoDeAbrir.SIN_APP) {
                    avisos.mostrar(TextosOdontologia.SIN_APP_PARA_ABRIR, esError = true)
                }
            } finally {
                abriendo = null
            }
        }
    }

    fun ver(radiografia: Radiografia) {
        viendo = radiografia
    }

    fun cerrarVista() {
        viendo = null
    }

    fun pedirBaja(radiografia: Radiografia) {
        if (soloLectura) return
        bajaPorConfirmar = radiografia
    }

    fun cancelarBaja() {
        bajaPorConfirmar = null
    }

    /** RF-27: si falla, la radiografía queda en la galería. */
    fun confirmarBaja() {
        if (soloLectura) return
        val radiografia = bajaPorConfirmar ?: return
        bajaPorConfirmar = null
        acciones.intentar(TextosOdontologia.ERROR_ELIMINAR_RADIOGRAFIA) {
            check(datos.eliminar(radiografia.id))
            radiografias = radiografias.filterNot { it.id == radiografia.id }
            if (viendo?.id == radiografia.id) viendo = null
            avisos.mostrar(TextosOdontologia.RADIOGRAFIA_ELIMINADA)
        }
    }
}

/**
 * Las acciones de una lista (alta, cambio, baja), con su recarga (corrección C2, 2026-11-20). [intentar] corre una acción y, si
 * falla (o la fila ya no existe), muestra el error sin cambiar nada más (RF-58, RF-69b). [recargar] lee la base y aplica lo leído
 * solo si al volver no hay acciones en curso ni hubo otra desde que empezó a leer (y si [sePuede]): así no pisa un alta o una
 * baja en curso ni trae una lectura vieja. Un diálogo de edición abierto también cuenta como en curso ([empezarEdicion]).
 */
private class Acciones(private val scope: CoroutineScope, private val avisos: AvisosBreves) {
    private var enCurso = 0
    private var generacion = 0

    /** Un diálogo de edición abierto (T19, RF-78): cuenta como acción en curso hasta [terminarEdicion]. */
    fun empezarEdicion() {
        enCurso++
        generacion++
    }

    fun terminarEdicion() {
        enCurso--
        generacion++
    }

    fun lanzar(accion: suspend () -> Unit) {
        enCurso++
        generacion++
        scope.launch {
            try {
                accion()
            } finally {
                enCurso--
                generacion++
            }
        }
    }

    fun intentar(error: String, accion: suspend () -> Unit) = lanzar {
        try {
            accion()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            avisos.mostrar(error, esError = true)
        }
    }

    fun <T> recargar(leer: suspend () -> T, sePuede: () -> Boolean, aplicar: (T) -> Unit) {
        val desde = generacion
        scope.launch {
            val leido = leer()
            if (enCurso == 0 && generacion == desde && sePuede()) aplicar(leido)
        }
    }
}

/** El aviso breve de una sección, debajo de su tarjeta (se ve aunque esté cerrada). */
@Composable
fun AvisoBreveVista(aviso: AvisoBreve?) {
    AnimatedVisibility(visible = aviso != null) {
        val actual = aviso ?: return@AnimatedVisibility
        Surface(
            color = if (actual.esError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.inverseSurface,
            contentColor = if (actual.esError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.inverseOnSurface,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(actual.texto, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Spec 102 (RF-58): la marca «Ya no figura en la web» junto a lo traído que dejó de venir; nada si [texto] es `null`. */
@Composable
fun MarcaDeLaWeb(texto: String?) {
    if (texto != null) StatusChip(texto, Salud360Colors.Danger, pequeno = true)
}

/** Las marcas del paciente para una sección: con la lectura de la web se leen al desplegar la tarjeta; sin ella, ninguna. */
@Composable
fun rememberAusencias(ctx: EntornoDeSeccion, repo: OdontologiaRepository): EstadoAusencias {
    val ambito = rememberCoroutineScope()
    return remember(ctx.pacienteId, ctx.soloLectura) {
        EstadoAusencias(ambito) { if (ctx.soloLectura) repo.ausencias(ctx.pacienteId) else AusenciasOdontologia() }
    }
}
