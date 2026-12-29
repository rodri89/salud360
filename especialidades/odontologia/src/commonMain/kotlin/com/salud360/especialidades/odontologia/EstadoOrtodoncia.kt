package com.salud360.especialidades.odontologia

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.CuotaEnPantalla
import com.salud360.core.data.odontologia.CuotaParaMostrar
import com.salud360.core.data.odontologia.DatosDeCuota
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.GuardadoDeUnaFila
import com.salud360.core.data.odontologia.OrtodonciaDelPaciente
import com.salud360.core.data.odontologia.RespuestaTratamiento
import com.salud360.core.data.odontologia.ResultadoEdicion
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TextosEscrituraOrtodoncia
import com.salud360.core.data.odontologia.TextosOdontologia
import com.salud360.core.data.odontologia.TextosOrtodoncia
import com.salud360.core.data.odontologia.aceptarMontoConDecimales
import com.salud360.core.data.odontologia.cuotaAdicional
import com.salud360.core.data.odontologia.datosDeCuota
import com.salud360.core.data.odontologia.formularioDeCuota
import com.salud360.core.data.odontologia.formularioDeLaFila
import com.salud360.core.data.odontologia.formularioVacio
import com.salud360.core.data.odontologia.queGuardarDeUnaFila
import com.salud360.core.data.odontologia.tarjetaPlanDePagos
import com.salud360.core.data.odontologia.validarCuota
import com.salud360.core.data.odontologia.validarGenerar
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.Id
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

// Estado de pantalla de las secciones de una fila de ortodoncia (spec 108, A5): Historia médica, Examen clínico y Examen
// intrabucal; y del plan de pagos (A6). Como `EstadoAlerta`: recibe el ámbito, el reloj y qué hacer al guardar, así se prueba
// con tiempo virtual.

/** El código del servidor de la sección (el de `rememberEntorno` y de [SECCIONES_QUE_ESCRIBEN][com.salud360.core.data.odontologia.SECCIONES_QUE_ESCRIBEN]). */
internal fun codigoDeSeccion(s: SeccionDeUnaFila): String = accionDeSeccion(s).seccion!!

/** La acción de la sección en la cola de la 104, para mostrar su estado de envío (RF-3). */
internal fun accionDeSeccion(s: SeccionDeUnaFila): AccionOdontologia = when (s) {
    SeccionDeUnaFila.HISTORIA_MEDICA -> AccionOdontologia.HISTORIA_MEDICA
    SeccionDeUnaFila.EXAMEN_CLINICO -> AccionOdontologia.EXAMEN_CLINICO
    SeccionDeUnaFila.EXAMEN_INTRABUCAL -> AccionOdontologia.EXAMEN_INTRABUCAL
}

/**
 * RF-1, RF-2: «Solo lectura» junto al título de una sección de ortodoncia: siempre en la vista sin consulta; en una consulta, la
 * etiqueta de la 104 (ninguna si la sección escribe; si no escribe ninguna, lo dice la cabecera).
 */
internal fun etiquetaDeOrtodoncia(enLaVistaSinConsulta: Boolean, etiquetaDeLaConsulta: String?): String? =
    if (enLaVistaSinConsulta) TextosOdontologia.SOLO_LECTURA else etiquetaDeLaConsulta

/**
 * Una sección de una fila en pantalla. [mostrar] recibe lo de ortodoncia del paciente (la base, con lo traído de la web y el
 * borrador) y no pisa lo que todavía no se guardó. Cada cambio se autoguarda en el dispositivo a los 600 ms con [guardar]
 * (el repositorio, que encola el envío; nunca se envía desde acá, RF-3).
 *
 * - Con fila, se edita lo que figura (RF-1, RF-16); sin fila y con el bloque de la web, directamente el formulario vacío con
 *   «Sin datos cargados en la web» arriba (RF-17, A10). Solo un cambio del médico se guarda ([queGuardarDeUnaFila]): abrir o
 *   el «Guardar» de la consulta sin cambios no crea la fila, y volver a lo de antes corta lo que esperaba guardarse (RF-15,
 *   RF-17b); si ya se había guardado, se guarda la vuelta y el repositorio saca el envío que no salió. Sin el bloque (servidor viejo), solo el aviso (RF-17c): no se sabe qué hay en la web y el envío entero lo pisaría.
 * - Historia médica: el borrador sin SI ni NO se muestra con su aviso y [descartarBorrador] (RF-11, RF-11b).
 * - [soloLectura] (la vista sin consulta, RF-2, o sin escritura): lo de la web, sin borrador, y nada se cambia ni se guarda.
 */
class EstadoSeccionDeUnaFila(
    private val scope: CoroutineScope,
    ahora: () -> Long,
    val seccion: SeccionDeUnaFila,
    guardar: suspend (FormularioDeUnaFila) -> Unit,
    /** RF-11b: borra el borrador de la historia médica del dispositivo. */
    private val borrarBorrador: suspend () -> Unit,
    alGuardar: () -> Unit,
    /** RF-8c de la 101: «Error al guardar» en la cabecera. */
    alFallar: () -> Unit,
    val soloLectura: Boolean,
) {
    /** Lo último leído de la base; `null` hasta la primera lectura (entonces no se muestra nada). */
    private var lectura by mutableStateOf<OrtodonciaDelPaciente?>(null)

    /** Lo que se ve y se edita; `null` si no hay nada (sin fila o antes de leer). */
    var formulario by mutableStateOf<FormularioDeUnaFila?>(null)
        private set

    /**
     * A10: lo que hay en el dispositivo según la pantalla (lo último leído sin cambios pendientes, o lo último guardado aunque la
     * lectura nueva no haya llegado). Un cambio igual a esto no se guarda; uno distinto sí, aunque vuelva a lo de la web: el
     * repositorio deshace el envío que no salió (RF-15, RF-17b).
     */
    private var enElDispositivo: FormularioDeUnaFila? = null

    private val autoguardado = Autoguardado<FormularioDeUnaFila>(
        scope = scope,
        ahora = ahora,
        guardar = { f ->
            guardar(f)
            enElDispositivo = f
        },
        alGuardar = alGuardar,
        alFallar = { alFallar() },
        alAvisar = {},
    )

    val editable: Boolean get() = !soloLectura

    private val fila: RegistroClinico?
        get() = lectura?.let {
            when (seccion) {
                SeccionDeUnaFila.HISTORIA_MEDICA -> it.historiaMedica
                SeccionDeUnaFila.EXAMEN_CLINICO -> it.examenClinico
                SeccionDeUnaFila.EXAMEN_INTRABUCAL -> it.examenIntrabucal
            }
        }

    private val borrador: FormularioDeUnaFila?
        get() = lectura?.borradorHistoria?.takeIf { editable && seccion == SeccionDeUnaFila.HISTORIA_MEDICA }

    /** RF-11b: hay un borrador de la historia médica (con su aviso y «Descartar»). */
    val puedeDescartarBorrador: Boolean get() = borrador != null

    /** «Ya no figura en la web» sobre la fila (105 RF-38b). */
    val marca: String? get() = fila?.let { f -> YA_NO_FIGURA_EN_LA_WEB.takeIf { lectura?.ausencias?.fila(f.id) == true } }

    /**
     * El aviso de la tarjeta: el del borrador (RF-11) o, sin fila, por qué (105 RF-36, RF-36b); con el formulario vacío a la
     * vista, para que una casilla vacía no se lea como un «no» de la web (RF-17, constitución #3).
     */
    val aviso: String?
        get() {
            val l = lectura ?: return null
            return when {
                puedeDescartarBorrador -> TextosEscrituraOrtodoncia.FALTA_SI_NO
                fila != null -> null
                l.llegoElBloque -> TextosOrtodoncia.SIN_DATOS_EN_LA_WEB
                else -> TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA
            }
        }

    /** Lo que se ve sin cambios: el borrador, la fila o, sin cargar con el bloque y editable, el formulario vacío (RF-17, RF-17c). */
    private fun formularioDe(): FormularioDeUnaFila? =
        borrador ?: fila?.let { formularioDeLaFila(seccion, it.campos) } ?: formularioVacio(seccion).takeIf { editable && lectura?.llegoElBloque == true }

    /** Lo leído de la base (al abrir y con cada cambio); no pisa lo que todavía no se guardó. */
    fun mostrar(o: OrtodonciaDelPaciente) {
        lectura = o
        if (!autoguardado.hayCambiosSinGuardar) {
            formulario = formularioDe()
            enElDispositivo = formulario
        }
    }

    fun marcar(campo: String, marcada: Boolean) = cambiar { it.copy(marcadas = if (marcada) it.marcadas + campo else it.marcadas - campo) }

    /** Solo la historia médica. */
    fun elegir(respuesta: RespuestaTratamiento) = cambiar { it.copy(tratamiento = respuesta) }

    /** Solo la historia médica. */
    fun escribirMedicacion(texto: String) = cambiar { it.copy(medicacion = texto) }

    private fun cambiar(cambio: (FormularioDeUnaFila) -> FormularioDeUnaFila) {
        if (soloLectura) return
        val actual = formulario ?: return
        val nuevo = cambio(actual)
        if (nuevo == actual) return
        formulario = nuevo
        val base = enElDispositivo
        // RF-15, RF-17b: de vuelta a lo que está en el dispositivo, lo que esperaba guardarse ya no se guarda (sin fila, no se crea).
        if (base != null && queGuardarDeUnaFila(seccion, base, nuevo) == GuardadoDeUnaFila.Nada) autoguardado.descartarPendiente()
        else autoguardado.cambiar(nuevo)
    }

    /** El botón «Guardar» de la consulta: guarda ya lo pendiente; sin cambios, nada (tampoco crea la fila, RF-17b). */
    suspend fun volcarYa() {
        if (soloLectura) return
        autoguardado.volcarYa()
    }

    /** RF-11b: borra el borrador (y lo que esperaba guardarse) y vuelve a lo de la web; sin fila, otra vez el formulario vacío. */
    fun descartarBorrador() {
        if (!puedeDescartarBorrador) return
        autoguardado.descartarPendiente()
        formulario = fila?.let { formularioDeLaFila(seccion, it.campos) } ?: formularioVacio(seccion).takeIf { lectura?.llegoElBloque == true }
        enElDispositivo = formulario
        lectura = lectura?.copy(borradorHistoria = null)
        scope.launch { borrarBorrador() }
    }
}

// ---------- Plan de pagos (A6; RF-20 a RF-29) ----------

/** Textos del plan de pagos en pantalla que la spec no fija (los avisos de validación son los de la API, A1). */
object TextosPlanDePagos {
    const val AGREGAR_CUOTA = "Agregar cuota"
    const val GENERAR_CUOTAS = "Generar cuotas"
    const val EDITAR_CUOTA = "Editar cuota"
    const val CUOTAS_INICIALES = "Cuotas iniciales"
    const val VALOR_INICIALES = "Valor de cada inicial"
    const val CUOTAS_MENSUALES = "Cuotas mensuales"
    const val VALOR_MENSUALES = "Valor de cada mensual"
    const val GENERAR = "Generar"
    const val BORRAR_CUOTA = "Borrar cuota"
    const val BORRAR = "Borrar"
    const val CUOTA_AGREGADA = "Cuota agregada"
    const val CUOTAS_GENERADAS = "Cuotas generadas"
    const val CUOTA_ACTUALIZADA = "Cuota actualizada"
    const val CUOTA_BORRADA = "Cuota borrada"
    const val ERROR_GUARDAR = "No se pudo guardar en el dispositivo"

    /** RF-28. */
    const val CUOTA_YA_NO_EXISTE = "Esa cuota ya no existe en la web"
}

/** Lo que el plan de pagos escribe; en la app, [OdontologiaRepository] para un paciente desde una consulta (la referencia). */
interface DatosPlanDePagos {
    suspend fun agregar(cuota: CuotaEnPantalla): Id
    suspend fun generar(iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String, hoy: LocalDate): List<Id>
    suspend fun editar(id: Id, editada: CuotaEnPantalla): ResultadoEdicion
    suspend fun marcarPagada(id: Id, pagado: Boolean): ResultadoEdicion
    /** `false` si la cuota ya no existe. */
    suspend fun eliminar(id: Id): Boolean
}

/** [DatosPlanDePagos] del paciente; cada cambio lleva [consultaId] como consulta de referencia (RF-25, RF-26). */
class DatosPlanDePagosDelRepositorio(private val repo: OdontologiaRepository, private val pacienteId: Id, private val consultaId: Id) : DatosPlanDePagos {
    override suspend fun agregar(cuota: CuotaEnPantalla) = repo.agregarCuota(pacienteId, consultaId, cuota)
    override suspend fun generar(iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String, hoy: LocalDate) =
        repo.generarCuotas(pacienteId, consultaId, iniciales, valorIniciales, mensuales, valorMensuales, hoy)
    override suspend fun editar(id: Id, editada: CuotaEnPantalla) = repo.editarCuota(id, editada, consultaId)
    override suspend fun marcarPagada(id: Id, pagado: Boolean) = repo.marcarCuotaPagada(id, pagado, consultaId)
    override suspend fun eliminar(id: Id) = repo.eliminarCuota(id)
}

/** El diálogo de una cuota: [original] `null` es un alta («Cuota adicional»); si no, la cuota como estaba al abrirlo. */
data class EdicionCuota(val id: Id?, val original: DatosDeCuota?, val cuota: CuotaEnPantalla) {
    val esAlta: Boolean get() = original == null
}

/** El diálogo «Generar cuotas», como lo escribe el médico. */
data class GenerarCuotas(val iniciales: String = "", val valorIniciales: String = "", val mensuales: String = "", val valorMensuales: String = "")

/** RF-22b: una cantidad se escribe solo con dígitos (hasta 3: lo que pase de 120 lo avisa [validarGenerar]). */
private fun aceptarCantidad(nuevo: String, anterior: String): String = if (nuevo.length <= 3 && nuevo.all(Char::isDigit)) nuevo else anterior

/**
 * El plan de pagos en pantalla. Lo que se ve sale de la base ([mostrar], con lo traído de la web y lo cargado en el dispositivo,
 * en el orden de la 105, RF-29); cada acción la guarda [datos] al momento (el repositorio encola su envío, RF-20) y la lista se
 * actualiza sola con la próxima lectura de la base. Si una acción falla, sale el aviso y nada más cambia.
 *
 * - «Agregar cuota» abre el diálogo con una «Cuota adicional» de hoy (RF-21, DW-108-5); «Generar cuotas», el suyo (RF-22b).
 * - El lápiz abre la cuota tal cual (también pagada, RF-24); el valor que no se toca no se valida (RF-21b).
 * - «Pagado» se cambia desde la fila; borrar pide confirmación (RF-27).
 * - [soloLectura] (la vista sin consulta, RF-2, o sin escritura): solo se ve.
 */
class EstadoPlanDePagos(
    private val scope: CoroutineScope,
    private val datos: DatosPlanDePagos,
    private val hoy: () -> LocalDate,
    private val avisos: AvisosBreves,
    val soloLectura: Boolean,
) {
    private var lectura by mutableStateOf<OrtodonciaDelPaciente?>(null)

    private val tarjeta get() = lectura?.let(::tarjetaPlanDePagos)

    /** Las cuotas, o `null` si no hay ninguna (o antes de leer). */
    val cuotas: List<CuotaParaMostrar>? get() = tarjeta?.datos

    /** Sin cuotas, por qué (105 RF-36, RF-36b); con cuotas, ninguno (la marca va en cada una). */
    val aviso: String? get() = tarjeta?.aviso

    /** Agregar o generar: con el bloque de la web o con cuotas ya traídas (sin nada de eso, el servidor no tiene el plan). */
    val puedeAgregar: Boolean get() = !soloLectura && lectura.let { it != null && (it.llegoElBloque || it.cuotas.isNotEmpty()) }

    var edicion by mutableStateOf<EdicionCuota?>(null)
        private set
    var guardandoEdicion by mutableStateOf(false)
        private set
    var generar by mutableStateOf<GenerarCuotas?>(null)
        private set
    private var bajaPorConfirmar by mutableStateOf<CuotaParaMostrar?>(null)

    /** RF-27: «¿Borrar la cuota <texto> del <fecha>?» (sin fecha, sin «del»), o `null` sin baja pendiente. */
    val confirmacionDeBaja: String?
        get() = bajaPorConfirmar?.let { c -> "¿Borrar la cuota ${c.cuota}${if (c.fecha.isEmpty()) "" else " del ${c.fecha}"}?" }

    fun mostrar(o: OrtodonciaDelPaciente) {
        lectura = o
    }

    private fun datosDe(id: Id): DatosDeCuota? = lectura?.cuotas?.firstOrNull { it.id == id }?.let(::datosDeCuota)

    /** El lápiz: solo con escritura y una cuota con su valor entendido (sin él no se inventa uno). */
    fun sePuedeEditar(id: Id): Boolean = !soloLectura && datosDe(id) != null

    fun abrirAlta() {
        if (!puedeAgregar) return
        edicion = EdicionCuota(null, null, cuotaAdicional(hoy()))
    }

    fun abrirEdicion(id: Id) {
        if (soloLectura) return
        val original = datosDe(id) ?: return
        edicion = EdicionCuota(id, original, formularioDeCuota(original))
    }

    private fun cambiarEdicion(cambio: (CuotaEnPantalla) -> CuotaEnPantalla) {
        if (soloLectura) return
        edicion = edicion?.let { it.copy(cuota = cambio(it.cuota)) }
    }

    fun escribirCuota(texto: String) = cambiarEdicion { it.copy(cuota = texto) }

    /** RF-21: hasta 8 enteros y 2 decimales, coma o punto, sin negativos; si no, queda lo anterior. */
    fun escribirValor(texto: String) = cambiarEdicion { it.copy(valor = aceptarMontoConDecimales(texto, it.valor)) }
    fun escribirDescripcion(texto: String) = cambiarEdicion { it.copy(descripcion = texto) }
    fun escribirExtra(texto: String) = cambiarEdicion { it.copy(extra = texto) }
    fun cambiarFecha(fecha: LocalDate?) = cambiarEdicion { it.copy(fecha = fecha) }

    fun cancelarEdicion() {
        edicion = null
    }

    /** RF-20, RF-21, RF-21b, RF-25: valida (al editar, solo lo cambiado) y guarda; el diálogo se cierra si se guardó. */
    fun guardarEdicion() {
        if (soloLectura || guardandoEdicion) return
        val abierta = edicion ?: return
        validarCuota(abierta.cuota, abierta.original)?.let {
            avisos.mostrar(it, esError = true)
            return
        }
        guardandoEdicion = true
        lanzar(alTerminar = { guardandoEdicion = false }) {
            val id = abierta.id
            if (id == null) {
                datos.agregar(abierta.cuota)
                edicion = null
                avisos.mostrar(TextosPlanDePagos.CUOTA_AGREGADA)
            } else {
                val resultado = datos.editar(id, abierta.cuota)
                edicion = null
                when (resultado) {
                    ResultadoEdicion.ACTUALIZADO -> avisos.mostrar(TextosPlanDePagos.CUOTA_ACTUALIZADA)
                    ResultadoEdicion.SIN_CAMBIOS -> Unit
                    ResultadoEdicion.YA_NO_EXISTE -> avisos.mostrar(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true)
                }
            }
        }
    }

    /** RF-20, RF-25: «Pagado» es un cambio de la cuota (solo ese campo). */
    fun marcarPagada(id: Id, pagado: Boolean) {
        if (soloLectura) return
        lanzar {
            if (datos.marcarPagada(id, pagado) == ResultadoEdicion.YA_NO_EXISTE) avisos.mostrar(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true)
        }
    }

    fun pedirBaja(id: Id) {
        if (soloLectura) return
        bajaPorConfirmar = cuotas?.firstOrNull { it.id == id }
    }

    fun cancelarBaja() {
        bajaPorConfirmar = null
    }

    /** RF-27. */
    fun confirmarBaja() {
        if (soloLectura) return
        val c = bajaPorConfirmar ?: return
        bajaPorConfirmar = null
        lanzar {
            if (datos.eliminar(c.id)) avisos.mostrar(TextosPlanDePagos.CUOTA_BORRADA)
            else avisos.mostrar(TextosPlanDePagos.CUOTA_YA_NO_EXISTE, esError = true)
        }
    }

    // RF-22, RF-22b, RF-23: «Generar cuotas».

    fun abrirGenerar() {
        if (!puedeAgregar) return
        generar = GenerarCuotas()
    }

    private fun cambiarGenerar(cambio: (GenerarCuotas) -> GenerarCuotas) {
        if (soloLectura) return
        generar = generar?.let(cambio)
    }

    fun escribirIniciales(texto: String) = cambiarGenerar { it.copy(iniciales = aceptarCantidad(texto, it.iniciales)) }
    fun escribirValorIniciales(texto: String) = cambiarGenerar { it.copy(valorIniciales = aceptarMontoConDecimales(texto, it.valorIniciales)) }
    fun escribirMensuales(texto: String) = cambiarGenerar { it.copy(mensuales = aceptarCantidad(texto, it.mensuales)) }
    fun escribirValorMensuales(texto: String) = cambiarGenerar { it.copy(valorMensuales = aceptarMontoConDecimales(texto, it.valorMensuales)) }

    fun cancelarGenerar() {
        generar = null
    }

    /** RF-22b: si algo no vale, avisa y no genera ninguna; si vale, todas en un solo envío (D2). */
    fun guardarGenerar() {
        if (soloLectura || guardandoEdicion) return
        val g = generar ?: return
        validarGenerar(g.iniciales, g.valorIniciales, g.mensuales, g.valorMensuales)?.let {
            avisos.mostrar(it, esError = true)
            return
        }
        guardandoEdicion = true
        lanzar(alTerminar = { guardandoEdicion = false }) {
            datos.generar(g.iniciales, g.valorIniciales, g.mensuales, g.valorMensuales, hoy())
            generar = null
            avisos.mostrar(TextosPlanDePagos.CUOTAS_GENERADAS)
        }
    }

    /** Corre una acción; si falla, el aviso (el de validación del repositorio tal cual) y nada más cambia. */
    private fun lanzar(alTerminar: () -> Unit = {}, accion: suspend () -> Unit) {
        scope.launch {
            try {
                accion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                avisos.mostrar(e.message ?: TextosPlanDePagos.ERROR_GUARDAR, esError = true)
            } catch (e: Exception) {
                avisos.mostrar(TextosPlanDePagos.ERROR_GUARDAR, esError = true)
            } finally {
                alTerminar()
            }
        }
    }
}
