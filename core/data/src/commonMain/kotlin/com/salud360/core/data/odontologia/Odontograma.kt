package com.salud360.core.data.odontologia

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Odontograma de la HC de odontología (spec 101, RF-31 a RF-39). Puro: piezas FDI, su disposición en pantalla y lo que hace
// cada gesto sobre una pieza. Qué zona se tocó (una cara o los trazos de la cruz) lo decide la pantalla según el dibujo; acá
// solo se aplica la regla. La lectura y escritura en el registro del paciente es aparte (RF-38).

/** Una mitad a cada lado del espacio central, de izquierda a derecha como se dibujan. */
data class FilaOdontograma(val izquierda: List<Int>, val derecha: List<Int>) {
    val piezas: List<Int> get() = izquierda + derecha
}

/** Un odontograma (adultos o niños): la fila de arriba y la de abajo (RF-31). */
data class DisposicionOdontograma(val arriba: FilaOdontograma, val abajo: FilaOdontograma) {
    val piezas: List<Int> get() = arriba.piezas + abajo.piezas
}

/** Piezas permanentes, con la disposición de la web. */
val ODONTOGRAMA_ADULTOS = DisposicionOdontograma(
    arriba = FilaOdontograma(izquierda = (18 downTo 11).toList(), derecha = (21..28).toList()),
    abajo = FilaOdontograma(izquierda = (48 downTo 41).toList(), derecha = (31..38).toList()),
)

/** Piezas temporales, con la disposición de la web. */
val ODONTOGRAMA_NINOS = DisposicionOdontograma(
    arriba = FilaOdontograma(izquierda = (55 downTo 51).toList(), derecha = (61..65).toList()),
    abajo = FilaOdontograma(izquierda = (85 downTo 81).toList(), derecha = (71..75).toList()),
)

/** Siempre los dos, en este orden, sea cual sea la edad del paciente. */
val ODONTOGRAMAS: List<DisposicionOdontograma> = listOf(ODONTOGRAMA_ADULTOS, ODONTOGRAMA_NINOS)

/** Las 52 piezas, en el orden en que se dibujan. */
val PIEZAS_ODONTOGRAMA: List<Int> = ODONTOGRAMAS.flatMap { it.piezas }

/** Pieza de la fila de arriba: casillero, número y diagrama; las de abajo van en espejo (RF-32). */
fun esPiezaDeArriba(pieza: Int): Boolean = ODONTOGRAMAS.any { pieza in it.arriba.piezas }

/** Las cinco zonas del diagrama: cuatro triángulos y el centro circular. Son posiciones del dibujo, no caras anatómicas. */
enum class Cara { SUPERIOR, INFERIOR, IZQUIERDA, DERECHA, CENTRO }

/** Ciclo de colores de una cara (RF-33): blanco → azul → rojo → blanco. */
enum class ColorCara {
    BLANCO, AZUL, ROJO;

    fun siguiente(): ColorCara = entries[(ordinal + 1) % entries.size]
}

/** Ciclo de la cruz (RF-35): sin → roja (con la pulsación larga) → negra → sin. */
enum class Cruz {
    SIN, ROJA, NEGRA;

    fun siguiente(): Cruz = entries[(ordinal + 1) % entries.size]
}

/** Largo máximo del casillero (RF-37). */
const val LARGO_CASILLERO = 2

/** Lo marcado en una pieza. Las caras sin entrada están en blanco; cara y cruz se guardan por separado. */
data class EstadoPieza(
    val caras: Map<Cara, ColorCara> = emptyMap(),
    val cruz: Cruz = Cruz.SIN,
    val casillero: String = "",
    val tilde: Boolean = false,
) {
    fun color(cara: Cara): ColorCara = caras[cara] ?: ColorCara.BLANCO

    /** Sin nada marcado: así se ve una pieza de un paciente sin odontograma (RF-39). */
    val enBlanco: Boolean
        get() = caras.values.all { it == ColorCara.BLANCO } && cruz == Cruz.SIN && casillero.isEmpty() && !tilde

    /** RF-33 y RF-35: avanza el color de [cara], salvo el centro cuando la cruz lo tapa. */
    fun tocarCara(cara: Cara): EstadoPieza {
        if (cara == Cara.CENTRO && cruz != Cruz.SIN) return this
        val nuevo = color(cara).siguiente()
        return copy(caras = if (nuevo == ColorCara.BLANCO) caras - cara else caras + (cara to nuevo))
    }

    /** RF-34 (DW-1): sin cruz, la pone roja; no cambia el color del centro. Con cruz, el centro está tapado. */
    fun pulsacionLargaCentro(): EstadoPieza = if (cruz == Cruz.SIN) copy(cruz = Cruz.ROJA) else this

    /** RF-35: un toque sobre los trazos avanza la cruz. Sin cruz no hay trazos. */
    fun tocarCruz(): EstadoPieza = if (cruz == Cruz.SIN) this else copy(cruz = cruz.siguiente())

    /** RF-36: el número prende o apaga el tilde. */
    fun tocarNumero(): EstadoPieza = copy(tilde = !tilde)

    /** RF-37: los dos primeros caracteres, tal cual (sin mayúsculas ni recortes), como la web. */
    fun escribirCasillero(texto: String): EstadoPieza = copy(casillero = texto.take(LARGO_CASILLERO))
}

/** El odontograma del paciente (uno solo, RF-38). [piezas] tiene solo las piezas con algo marcado. */
data class OdontogramaPaciente(
    val piezas: Map<Int, EstadoPieza> = emptyMap(),
    val tiempoEstimado: String = "",
    val planTratamiento: String = "",
) {
    fun pieza(numero: Int): EstadoPieza = piezas[numero] ?: EstadoPieza()

    /** Aplica [cambio] a la pieza [numero]; si queda en blanco, deja de figurar entre las marcadas. */
    fun cambiarPieza(numero: Int, cambio: (EstadoPieza) -> EstadoPieza): OdontogramaPaciente {
        require(numero in PIEZAS_ODONTOGRAMA) { "La pieza $numero no está en el odontograma" }
        val nueva = cambio(pieza(numero))
        return copy(piezas = if (nueva.enBlanco) piezas - numero else piezas + (numero to nueva))
    }
}

// ---------- Campos del registro (RF-30, RF-38, RF-39) ----------
// El odontograma es una sola fila de registro por paciente. `piezas` es un JSON compacto con solo las piezas marcadas y, en
// cada una, solo lo que no está en blanco: {"26":{"caras":{"centro":"azul"},"cruz":"negra","casillero":"aB","tilde":true}}.
// La lectura es tolerante: lo que falta o no se entiende se lee en blanco, sin perder lo demás.

const val CAMPO_TIEMPO_ESTIMADO = "tiempo_estimado"
const val CAMPO_PLAN_TRATAMIENTO = "plan_tratamiento"
const val CAMPO_PIEZAS = "piezas"

private const val CLAVE_CARAS = "caras"
private const val CLAVE_CRUZ = "cruz"
private const val CLAVE_CASILLERO = "casillero"
private const val CLAVE_TILDE = "tilde"

private fun Enum<*>.clave(): String = name.lowercase()

fun OdontogramaPaciente.aCampos(): Map<String, String> = mapOf(
    CAMPO_TIEMPO_ESTIMADO to tiempoEstimado,
    CAMPO_PLAN_TRATAMIENTO to planTratamiento,
    CAMPO_PIEZAS to buildJsonObject {
        piezas.filterValues { !it.enBlanco }.entries.sortedBy { it.key }
            .forEach { (numero, pieza) -> put(numero.toString(), pieza.aJson()) }
    }.toString(),
)

private fun EstadoPieza.aJson(): JsonObject = buildJsonObject {
    val marcadas = caras.filterValues { it != ColorCara.BLANCO }
    if (marcadas.isNotEmpty()) {
        put(CLAVE_CARAS, buildJsonObject { Cara.entries.forEach { cara -> marcadas[cara]?.let { put(cara.clave(), it.clave()) } } })
    }
    if (cruz != Cruz.SIN) put(CLAVE_CRUZ, cruz.clave())
    if (casillero.isNotEmpty()) put(CLAVE_CASILLERO, casillero)
    if (tilde) put(CLAVE_TILDE, true)
}

fun odontogramaDesdeCampos(campos: Map<String, String>): OdontogramaPaciente = OdontogramaPaciente(
    piezas = piezasDesdeJson(campos[CAMPO_PIEZAS].orEmpty()),
    tiempoEstimado = campos[CAMPO_TIEMPO_ESTIMADO].orEmpty(),
    planTratamiento = campos[CAMPO_PLAN_TRATAMIENTO].orEmpty(),
)

private fun piezasDesdeJson(texto: String): Map<Int, EstadoPieza> {
    val raiz = runCatching { Json.parseToJsonElement(texto) }.getOrNull() as? JsonObject ?: return emptyMap()
    return raiz.mapNotNull { (clave, valor) ->
        val numero = clave.toIntOrNull()?.takeIf { it in PIEZAS_ODONTOGRAMA } ?: return@mapNotNull null
        val pieza = (valor as? JsonObject)?.aPieza()?.takeIf { !it.enBlanco } ?: return@mapNotNull null
        numero to pieza
    }.toMap()
}

private fun JsonObject.aPieza(): EstadoPieza {
    val caras = (this[CLAVE_CARAS] as? JsonObject).orEmpty().mapNotNull { (clave, valor) ->
        val cara = Cara.entries.firstOrNull { it.clave() == clave } ?: return@mapNotNull null
        val color = ColorCara.entries.firstOrNull { it.clave() == valor.texto() }?.takeIf { it != ColorCara.BLANCO }
            ?: return@mapNotNull null
        cara to color
    }.toMap()
    return EstadoPieza(
        caras = caras,
        cruz = Cruz.entries.firstOrNull { it.clave() == this[CLAVE_CRUZ]?.texto() } ?: Cruz.SIN,
        casillero = this[CLAVE_CASILLERO]?.texto().orEmpty().take(LARGO_CASILLERO),
        tilde = (this[CLAVE_TILDE] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
    )
}

/** El texto de un valor JSON, solo si es un texto. */
private fun JsonElement.texto(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
