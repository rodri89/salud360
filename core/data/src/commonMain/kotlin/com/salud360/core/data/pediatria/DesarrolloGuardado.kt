package com.salud360.core.data.pediatria

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.network.hc.HcDesarrolloPaciente
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Un hito del bloque guardado: `"1"` o `"0"`, la consulta remota de la que viene y su fecha (`AAAA-MM-DD`). */
@Serializable
data class ValorGuardado(val valor: String, val consultaRemota: String, val fecha: String)

/**
 * Lo guardado de una ficha de pediatría (spec 012, plan §2.1):
 * - [valores] y [tramos]: el último bloque `desarrollo_paciente` leído, reemplazado entero (RF-17); [conBloque] dice si ya
 *   llegó alguno (sin bloque, la app completa como antes, RF-21), y [pedidoEn], el número de la lectura que lo trajo;
 * - [edades]: consulta remota → `edad_meses`, de cada lectura de la lista y de la consulta (RF-12);
 * - [tramoPrimerToque]: consulta local → tramo en que el médico guardó en el dispositivo el primer hito de esa consulta
 *   (RF-11 sin conexión).
 */
@Serializable
data class RegistroDesarrollo(
    val conBloque: Boolean = false,
    val pedidoEn: Long = 0,
    val valores: Map<String, ValorGuardado> = emptyMap(),
    val tramos: Map<String, Int> = emptyMap(),
    val edades: Map<String, Int> = emptyMap(),
    val tramoPrimerToque: Map<String, Int> = emptyMap(),
)

/**
 * Spec 012 (D17, RF-16, RF-17, RF-20): el último bloque del desarrollo madurativo de cada ficha de pediatría, guardado en
 * `Settings` (a través de [AlmacenDeTexto]), **sin migración** y fuera de `paciente_extra` y `seccion_valor`: nunca queda
 * pendiente de envío, no lo lee la ficha del paciente, no lo mueve la unión de la spec 009 y no lo ve `SyncEngine`.
 *
 * Clave por registro: `pediatria.desarrollo.<servidor>.<ficha de pediatría>`; un índice (`pediatria.desarrollo.indice`)
 * con las claves en orden de uso, con tope de [TOPE] fichas (se borra la menos usada). Al crearse borra lo de otro servidor
 * (cambio de entorno); [borrarTodo] se llama al cerrar sesión.
 *
 * Una lectura numera su pedido con [numeroDePedido] antes de salir y guarda el bloque solo si su número es mayor que el
 * del registro: si dos lecturas se cruzan, queda la que se pidió última (RF-17). El número crece con el reloj y se
 * recuerda entre sesiones.
 */
class DesarrolloGuardado(
    private val almacen: AlmacenDeTexto,
    servidor: String,
    private val ahora: () -> Long = ::ahoraMillis,
) {
    private val prefijo = "$PREFIJO${servidor.trimEnd('/')}."
    private val candado = Mutex()
    private val cambios = MutableStateFlow(0L)
    private var ultimoPedido = 0L

    init {
        borrarDeOtrosServidores()
    }

    /** El registro de esa ficha, o null si no hay (o está roto). */
    fun leer(ficha: Long): RegistroDesarrollo? = leerClave(clave(ficha))

    /**
     * El tramo del primer hito de esa consulta que informó la web (RF-11), del último bloque guardado, por el id remoto de la
     * consulta; null si la consulta no está en la web, no tiene hitos o todavía no llegó un bloque.
     */
    fun tramoWebDe(ficha: Long, consultaRemota: String?): Int? {
        val remoto = consultaRemota?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return leer(ficha)?.takeIf { it.conBloque }?.tramos?.get(remoto)
    }

    /** El registro de esa ficha cada vez que cambia lo guardado. */
    fun observar(ficha: Long): Flow<RegistroDesarrollo?> = cambios.map { leer(ficha) }

    /** El número de una lectura que va a salir: mayor que cualquiera anterior, también de otra sesión. */
    fun numeroDePedido(): Long {
        val recordado = almacen.leer(CLAVE_ULTIMO_PEDIDO)?.toLongOrNull() ?: 0L
        val n = maxOf(ahora(), recordado + 1, ultimoPedido + 1)
        ultimoPedido = n
        almacen.guardar(CLAVE_ULTIMO_PEDIDO, n.toString())
        return n
    }

    /**
     * Guarda el bloque de esa ficha si la lectura [pedido] es posterior a la del registro: reemplaza entero valores y
     * tramos y conserva las edades y el tramo del primer toque. `false` si no lo guardó (llegó una lectura más vieja).
     */
    suspend fun guardarBloque(ficha: Long, pedido: Long, bloque: HcDesarrolloPaciente): Boolean = candado.withLock {
        val actual = leer(ficha) ?: RegistroDesarrollo()
        if (actual.conBloque && pedido <= actual.pedidoEn) return@withLock false
        escribir(ficha, actual.copy(
            conBloque = true,
            pedidoEn = pedido,
            valores = bloque.valores.mapValues { (_, v) -> ValorGuardado(v.valor, v.consultaId, v.fecha) },
            tramos = bloque.tramos,
        ))
        true
    }

    /** Suma o actualiza la edad guardada de esas consultas remotas (RF-12). */
    suspend fun guardarEdades(ficha: Long, edades: Map<String, Int>) {
        if (edades.isEmpty()) return
        candado.withLock {
            val actual = leer(ficha) ?: RegistroDesarrollo()
            escribir(ficha, actual.copy(edades = actual.edades + edades))
        }
    }

    /** El tramo del primer hito guardado en el dispositivo para esa consulta local; `false` si ya tenía uno (manda el primero). */
    suspend fun guardarTramoPrimerToque(ficha: Long, consultaLocal: String, tramo: Int): Boolean = candado.withLock {
        val actual = leer(ficha) ?: RegistroDesarrollo()
        if (consultaLocal in actual.tramoPrimerToque) return@withLock false
        escribir(ficha, actual.copy(tramoPrimerToque = actual.tramoPrimerToque + (consultaLocal to tramo)))
        true
    }

    /** Al cerrar sesión: todos los registros (de cualquier servidor), el índice y el último número de pedido. */
    suspend fun borrarTodo() = candado.withLock {
        indice().forEach { almacen.borrar(it) }
        almacen.borrar(CLAVE_INDICE)
        almacen.borrar(CLAVE_ULTIMO_PEDIDO)
        cambios.value++
    }

    /** Al cambiar de entorno: lo guardado con otro servidor (la clave lo lleva, así que nunca se leería). */
    private fun borrarDeOtrosServidores() {
        val (deEste, ajenos) = indice().partition { it.startsWith(prefijo) }
        if (ajenos.isEmpty()) return
        ajenos.forEach { almacen.borrar(it) }
        guardarIndice(deEste)
    }

    private fun escribir(ficha: Long, registro: RegistroDesarrollo) {
        val clave = clave(ficha)
        almacen.guardar(clave, json.encodeToString(RegistroDesarrollo.serializer(), registro))
        val usadas = indice().filter { it != clave } + clave
        val sobran = usadas.size - TOPE
        if (sobran > 0) usadas.take(sobran).forEach { almacen.borrar(it) }
        guardarIndice(usadas.drop(maxOf(0, sobran)))
        cambios.value++
    }

    private fun leerClave(clave: String): RegistroDesarrollo? =
        almacen.leer(clave)?.let { runCatching { json.decodeFromString(RegistroDesarrollo.serializer(), it) }.getOrNull() }

    private fun clave(ficha: Long) = "$prefijo$ficha"

    private fun indice(): List<String> =
        almacen.leer(CLAVE_INDICE)?.let { runCatching { json.decodeFromString(SERIALIZER_INDICE, it) }.getOrNull() }.orEmpty()

    private fun guardarIndice(claves: List<String>) {
        if (claves.isEmpty()) almacen.borrar(CLAVE_INDICE) else almacen.guardar(CLAVE_INDICE, json.encodeToString(SERIALIZER_INDICE, claves))
    }

    companion object {
        /** Fichas guardadas como máximo (un bloque completo ronda 7 KB; `localStorage` de la web, ~5 MB). */
        const val TOPE = 200
        private const val PREFIJO = "pediatria.desarrollo."
        private const val CLAVE_INDICE = "pediatria.desarrollo.indice"
        private const val CLAVE_ULTIMO_PEDIDO = "pediatria.desarrollo.ultimo_pedido"
        private val SERIALIZER_INDICE = ListSerializer(String.serializer())
        private val json = Json { ignoreUnknownKeys = true }
    }
}
