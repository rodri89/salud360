package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.EstadoPieza
import kotlin.math.abs
import kotlin.math.sqrt

// Geometría del diagrama de una pieza (spec 101, «Definiciones»): un cuadrado de lado 1 dividido por sus diagonales en cuatro
// triángulos, un centro circular de diámetro 3/10 y, si hay cruz, dos trazos de 1/5 a 4/5 en ambos ejes con 1/5 de grosor
// (sin puntas redondeadas). Coordenadas de 0 a 1, con (0, 0) arriba a la izquierda. La misma geometría dibuja y decide el toque.

/** Radio del centro: 3/10 del lado de diámetro. */
const val RADIO_CENTRO = 0.15f

/** Dónde empiezan y terminan los trazos de la cruz (1/5 y 4/5 del lado). */
const val INICIO_CRUZ = 0.2f
const val FIN_CRUZ = 0.8f

/** Grosor de cada trazo de la cruz: 1/5 del lado. */
const val GROSOR_CRUZ = 0.2f

/** Qué zona del diagrama se tocó. */
sealed interface ZonaDiagrama {
    data class EnCara(val cara: Cara) : ZonaDiagrama
    data object EnCruz : ZonaDiagrama
}

/**
 * La zona en ([x], [y]), o `null` fuera del diagrama. Con cruz, los trazos van encima de todo: un toque sobre ellos es la cruz
 * aunque debajo haya una cara (RF-35). Sin cruz, el centro va encima de los triángulos.
 */
fun zonaTocada(x: Float, y: Float, conCruz: Boolean): ZonaDiagrama? {
    if (x !in 0f..1f || y !in 0f..1f) return null
    if (conCruz && (sobreTrazo(x, y, INICIO_CRUZ, INICIO_CRUZ, FIN_CRUZ, FIN_CRUZ) || sobreTrazo(x, y, FIN_CRUZ, INICIO_CRUZ, INICIO_CRUZ, FIN_CRUZ))) {
        return ZonaDiagrama.EnCruz
    }
    val dx = x - 0.5f
    val dy = y - 0.5f
    if (dx * dx + dy * dy <= RADIO_CENTRO * RADIO_CENTRO) return ZonaDiagrama.EnCara(Cara.CENTRO)
    val cara = when {
        y <= x && y <= 1f - x -> Cara.SUPERIOR
        y >= x && y >= 1f - x -> Cara.INFERIOR
        x < y -> Cara.IZQUIERDA
        else -> Cara.DERECHA
    }
    return ZonaDiagrama.EnCara(cara)
}

/** El punto cae sobre el trazo de (x1, y1) a (x2, y2): dentro de su largo (sin puntas) y a no más de medio grosor de su eje. */
private fun sobreTrazo(x: Float, y: Float, x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
    val vx = x2 - x1
    val vy = y2 - y1
    val largo2 = vx * vx + vy * vy
    val t = ((x - x1) * vx + (y - y1) * vy) / largo2
    if (t < 0f || t > 1f) return false
    val distancia = abs((x - x1) * vy - (y - y1) * vx) / sqrt(largo2)
    return distancia <= GROSOR_CRUZ / 2
}

/** RF-33 y RF-35: un toque en [zona]. Sobre la cruz la avanza; sobre una cara cambia su color (el centro tapado no responde). */
fun aplicarToque(pieza: EstadoPieza, zona: ZonaDiagrama?): EstadoPieza = when (zona) {
    null -> pieza
    ZonaDiagrama.EnCruz -> pieza.tocarCruz()
    is ZonaDiagrama.EnCara -> pieza.tocarCara(zona.cara)
}

/** RF-34 (DW-1): mantener presionado el centro sin cruz pone la cruz roja; en cualquier otra zona no hace nada. */
fun aplicarPulsacionLarga(pieza: EstadoPieza, zona: ZonaDiagrama?): EstadoPieza =
    if (zona == ZonaDiagrama.EnCara(Cara.CENTRO)) pieza.pulsacionLargaCentro() else pieza
