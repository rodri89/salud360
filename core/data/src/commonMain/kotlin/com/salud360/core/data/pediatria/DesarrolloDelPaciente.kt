package com.salud360.core.data.pediatria

import com.salud360.core.model.Id
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/*
 * Spec 012, T5: lo que ve el médico en la tabla de desarrollo madurativo de pediatría. Sin red, base ni Compose: el
 * repositorio le pasa lo de la consulta que se mira, el bloque guardado (`DesarrolloGuardado`), lo pendiente de otras
 * consultas y, sin bloque, lo de otras consultas del dispositivo. El orden de «más reciente» es el mismo que usa la web
 * (`DesarrolloReglas.php` de la API): por día y, a igual día, el id de la web mayor; un «no logrado» cuenta igual.
 */

/** La consulta abierta en pantalla: su id local y, si ya está en la web, el remoto. */
data class ConsultaQueSeMira(val localId: Id, val remotoId: String?)

/** Un hito cargado en otra consulta del dispositivo que todavía no se envió (`seccion_valor` con `dirty`). */
data class ValorPendiente(val clave: String, val valor: String, val consultaLocal: Id, val consultaRemota: String?, val fecha: LocalDate)

/** Un hito de otra consulta del dispositivo, para cuando no hay bloque (como hoy, RF-21). */
data class ValorPrevio(val clave: String, val valor: String, val consultaLocal: Id, val fecha: LocalDate)

/**
 * El valor del paciente para un hito: `"1"` logrado o `"0"` no logrado. [heredadoDe] es la fecha de la consulta de la
 * que sale cuando no es la que se mira (null = propio). [sinFecha]: heredado de un bloque con una fecha que no se entiende
 * (se ve el valor, sin leyenda).
 */
data class ValorDeHito(val valor: String, val heredadoDe: LocalDate?, val sinFecha: Boolean = false) {
    val esPropio: Boolean get() = heredadoDe == null && !sinFecha
}

private const val PREFIJO_HITO = "dm_"

private fun esHito(clave: String) = clave.startsWith(PREFIJO_HITO)
private fun esValor(valor: String) = valor == "0" || valor == "1"

/** Para comparar «más reciente» (D8): el día y el id en la web; sin id, creada en el dispositivo y todavía no enviada. */
private data class Cuando(val fecha: LocalDate?, val remoto: Long?)

/** `true` si [a] es más reciente que [b]: por día; a igual día, sin id en la web gana a con id, y entre ids, el mayor. */
private fun masReciente(a: Cuando, b: Cuando): Boolean {
    val fa = a.fecha ?: return false
    val fb = b.fecha ?: return true
    if (fa != fb) return fa > fb
    return when {
        a.remoto == null && b.remoto == null -> false
        a.remoto == null -> true
        b.remoto == null -> false
        else -> a.remoto > b.remoto
    }
}

private fun remotoDe(texto: String?): Long? = texto?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()

private fun fechaDe(texto: String): LocalDate? = runCatching { LocalDate.parse(texto) }.getOrNull()

/**
 * El valor del paciente para cada hito (RF-2 a RF-6, RF-21, D1, D8, D12, D18):
 * - lo cargado en la consulta que se mira gana siempre (D1);
 * - **con bloque** (aunque esté vacío): compiten el bloque y lo pendiente de otras consultas, gana la más reciente (D8);
 *   de la misma consulta, el pendiente (RF-4). Un valor del bloque de la consulta que se mira cuenta como propio (RF-3).
 *   Lo leído y ya enviado de otras consultas del dispositivo no cuenta (D12);
 * - **sin bloque** (`null`): como hoy, lo más reciente de otras consultas del dispositivo, con su fecha para la marca.
 * Solo hitos (`dm_<id>`) con `"0"` o `"1"`; la observación nunca (RF-8).
 */
fun valoresDelPaciente(
    propios: Map<String, String>,
    bloque: Map<String, ValorGuardado>?,
    pendientesDeOtras: List<ValorPendiente>,
    previosSinBloque: List<ValorPrevio>,
    consulta: ConsultaQueSeMira,
): Map<String, ValorDeHito> {
    val out = mutableMapOf<String, ValorDeHito>()
    val remotoDeLaQueSeMira = remotoDe(consulta.remotoId)

    if (bloque == null) {
        // Como hoy: de cada hito, el de la consulta más reciente del dispositivo (a igual día, el primero de la lista).
        for (p in previosSinBloque) {
            if (!esHito(p.clave) || !esValor(p.valor) || p.consultaLocal == consulta.localId) continue
            val actual = out[p.clave]
            if (actual == null || p.fecha > actual.heredadoDe!!) out[p.clave] = ValorDeHito(p.valor, p.fecha)
        }
    } else {
        // Candidatos de otras consultas: el bloque y los pendientes. El del bloque de la consulta que se mira es propio.
        data class Candidato(val valor: String, val cuando: Cuando, val consultaRemota: Long?, val propio: Boolean)
        val ganadores = mutableMapOf<String, Candidato>()
        for ((clave, v) in bloque) {
            if (!esHito(clave) || !esValor(v.valor)) continue
            val remoto = remotoDe(v.consultaRemota)
            val propio = remoto != null && remoto == remotoDeLaQueSeMira
            ganadores[clave] = Candidato(v.valor, Cuando(fechaDe(v.fecha), remoto), remoto, propio)
        }
        for (p in pendientesDeOtras) {
            if (!esHito(p.clave) || !esValor(p.valor) || p.consultaLocal == consulta.localId) continue
            val remoto = remotoDe(p.consultaRemota)
            val nuevo = Candidato(p.valor, Cuando(p.fecha, remoto), remoto, propio = false)
            val actual = ganadores[p.clave]
            val gana = when {
                actual == null -> true
                actual.propio -> false
                remoto != null && remoto == actual.consultaRemota -> true // de la misma consulta: el pendiente (RF-4)
                else -> masReciente(nuevo.cuando, actual.cuando)
            }
            if (gana) ganadores[p.clave] = nuevo
        }
        for ((clave, c) in ganadores) {
            out[clave] = when {
                c.propio -> ValorDeHito(c.valor, heredadoDe = null)
                c.cuando.fecha == null -> ValorDeHito(c.valor, heredadoDe = null, sinFecha = true)
                else -> ValorDeHito(c.valor, c.cuando.fecha)
            }
        }
    }

    for ((clave, valor) in propios) {
        if (esHito(clave) && esValor(valor)) out[clave] = ValorDeHito(valor, heredadoDe = null)
    }
    return out
}

/**
 * El tilde atenuado de heredado, en todos los logrados heredados (RF-6, D7), también en uno con una fecha que no se entiende
 * ([ValorDeHito.sinFecha]): no es de la consulta y no se ve como propio. La leyenda es aparte ([leyendaDe]).
 */
fun marcaVisible(valor: ValorDeHito?): Boolean = valor != null && valor.valor == "1" && !valor.esPropio

/** La leyenda de un logrado heredado con fecha; null si es propio, «no logrado» o heredado sin fecha. */
fun leyendaDe(valor: ValorDeHito?): String? = valor?.heredadoDe?.takeIf { marcaVisible(valor) }?.let(::leyenda)

/** «de la consulta del dd/mm/aaaa» (D16). */
fun leyenda(fecha: LocalDate): String =
    "de la consulta del ${fecha.day.toString().padStart(2, '0')}/${fecha.month.number.toString().padStart(2, '0')}/${fecha.year}"

/**
 * Lo que se guarda en la consulta abierta al tocar un hito (RF-9, RF-10, D6): sobre lo propio alterna; sobre un heredado
 * (logrado o no), o sin valor, el primer toque guarda «logrado».
 */
fun alTocar(valor: ValorDeHito?): String = if (valor != null && valor.esPropio) (if (valor.valor == "1") "0" else "1") else "1"

/** La edad guardada en la consulta sirve si es un entero mayor que 0 (D9): `0`, `-2` y negativos no. */
fun edadGuardadaValida(edad: Int?): Boolean = edad != null && edad > 0

/** El tramo de una edad en meses: el mayor que no la supera; por debajo del primero, el primero. */
fun tramoDe(meses: Int, tramos: List<Int>): Int = tramos.lastOrNull { it <= meses } ?: tramos.first()

/**
 * El tramo en que abre la tabla (RF-11, RF-12, D5): con hitos, el del primero que informa la web y, si no lo informó, el del
 * primero guardado en el dispositivo; sin hitos, el de la edad guardada si es válida, si no el de la edad por fecha de
 * nacimiento y, si tampoco hay, «Menor de 1 mes» (el primero).
 */
fun tramoInicial(tramoWeb: Int?, tramoPrimerToque: Int?, edadGuardada: Int?, edadPorNacimiento: Int?, tramos: List<Int>): Int =
    tramoWeb ?: tramoPrimerToque
        ?: edadGuardada?.takeIf(::edadGuardadaValida)?.let { tramoDe(it, tramos) }
        ?: edadPorNacimiento?.let { tramoDe(it, tramos) }
        ?: tramos.first()

/** El tramo a la vista: si el médico ya eligió uno con los chips, ese; un tramo inicial que llega tarde no la mueve (RF-13). */
fun tramoVisible(elegido: Int?, inicial: Int): Int = elegido ?: inicial

/** Si hay algún hito cargado (logrado o no) para el paciente (D11). */
fun hayHitoCargado(valores: Map<String, ValorDeHito>): Boolean = valores.isNotEmpty()

/** En solo lectura la sección se omite solo sin ningún hito cargado del paciente y sin observación de la consulta (RF-15). */
fun omitirEnSoloLectura(hayHitoCargado: Boolean, observacion: String): Boolean = !hayHitoCargado && observacion.isBlank()
