package com.salud360.core.data.odontologia

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

// El odontograma de la web al modelo de la 101 (spec 102, RF-43). La web guarda dos JSON por paciente:
// - `cuadrados`: {"11": {"check": bool, "letras": "aB"}} → tilde y casillero;
// - `circulos`: {"11": {"top": 0|1|2, "bottom", "left", "right", "center": {"color": 0|1|2, "cruz": 0|1|2}}} → caras y cruz.
// Las zonas son posiciones del mismo dibujo para todas las piezas, como `Cara`. Formatos viejos (antes de las migraciones de
// la web): cara `true` = azul y `false` = blanco; centro como número o booleano, sin cruz; cruz `"true"` = roja, `"negra"` =
// negra. Lo que no se entiende queda en blanco y sin cruz, sin inventar marcas.

private val ZONAS = mapOf(
    "top" to Cara.SUPERIOR,
    "bottom" to Cara.INFERIOR,
    "left" to Cara.IZQUIERDA,
    "right" to Cara.DERECHA,
    "center" to Cara.CENTRO,
)

fun odontogramaDeLaWeb(
    cuadrados: JsonObject?,
    circulos: JsonObject?,
    tiempoEstimado: String,
    planTratamiento: String,
): OdontogramaPaciente {
    val piezas = mutableMapOf<Int, EstadoPieza>()
    fun cambiar(clave: String, cambio: (EstadoPieza) -> EstadoPieza) {
        val numero = clave.toIntOrNull()?.takeIf { it in PIEZAS_ODONTOGRAMA } ?: return
        piezas[numero] = cambio(piezas[numero] ?: EstadoPieza())
    }
    // Como la web: un cuadrado que no es un objeto no se carga.
    cuadrados.orEmpty().forEach { (clave, valor) ->
        val cuadrado = valor as? JsonObject ?: return@forEach
        cambiar(clave) {
            it.copy(
                casillero = cuadrado["letras"].textoONull().orEmpty().take(LARGO_CASILLERO),
                tilde = cuadrado["check"].booleano() == true,
            )
        }
    }
    circulos.orEmpty().forEach { (clave, valor) ->
        val zonas = valor as? JsonObject ?: return@forEach
        cambiar(clave) { pieza ->
            var caras = pieza.caras
            var cruz = pieza.cruz
            zonas.forEach { (zona, dato) ->
                val cara = ZONAS[zona] ?: return@forEach
                val color = if (cara == Cara.CENTRO && dato is JsonObject) {
                    cruz = cruzDeLaWeb(dato["cruz"])
                    colorDeLaWeb(dato["color"])
                } else {
                    colorDeLaWeb(dato)
                }
                caras = if (color == ColorCara.BLANCO) caras - cara else caras + (cara to color)
            }
            pieza.copy(caras = caras, cruz = cruz)
        }
    }
    return OdontogramaPaciente(
        piezas = piezas.filterValues { !it.enBlanco },
        tiempoEstimado = tiempoEstimado,
        planTratamiento = planTratamiento,
    )
}

/** 0 blanco, 1 azul, 2 rojo (también como texto, como los lee la web); `true` azul y `false` blanco; lo demás, blanco. */
private fun colorDeLaWeb(valor: JsonElement?): ColorCara {
    val p = valor as? JsonPrimitive ?: return ColorCara.BLANCO
    if (!p.isString) p.booleanOrNull?.let { return if (it) ColorCara.AZUL else ColorCara.BLANCO }
    return when (p.content) {
        "1" -> ColorCara.AZUL
        "2" -> ColorCara.ROJO
        else -> ColorCara.BLANCO
    }
}

/** 0 sin, 1 roja, 2 negra (también como texto); viejos: `"true"` roja, `"negra"` negra; lo demás, sin cruz. */
private fun cruzDeLaWeb(valor: JsonElement?): Cruz {
    val p = valor as? JsonPrimitive ?: return Cruz.SIN
    if (!p.isString && p.booleanOrNull != null) return Cruz.SIN
    return when (p.content) {
        "1" -> Cruz.ROJA
        "2" -> Cruz.NEGRA
        "true" -> if (p.isString) Cruz.ROJA else Cruz.SIN
        "negra" -> Cruz.NEGRA
        else -> Cruz.SIN
    }
}

private fun JsonElement?.textoONull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement?.booleano(): Boolean? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
