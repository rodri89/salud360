package com.salud360.especialidades.pediatria

import com.salud360.core.data.pediatria.ValorDeHito
import com.salud360.core.data.pediatria.leyendaDe
import com.salud360.core.data.pediatria.marcaVisible

/**
 * Spec 012, T8: cómo se dibuja un hito en la tabla de desarrollo madurativo. [valor] es el del paciente (para el toque);
 * [tildado] si es logrado (propio o heredado); [atenuado] en todo logrado heredado y [leyenda] («de la consulta del
 * dd/mm/aaaa») solo si además tiene fecha (RF-6, D7): un «no logrado» heredado se ve igual que un hito sin valor.
 */
data class CeldaHito(val hito: HitoDesarrollo, val valor: ValorDeHito?, val tildado: Boolean, val atenuado: Boolean, val leyenda: String?)

/**
 * Las cuatro columnas de un tramo, con **todos** sus hitos (también en solo lectura, RF-14) y el valor del paciente de
 * cada uno (RF-5, RF-7: cambiar de tramo usa los mismos valores, sin pedir nada a la web).
 */
fun celdasDelTramo(tramo: Int, valores: Map<String, ValorDeHito>): List<Pair<TipoHito, List<CeldaHito>>> =
    HitosDesarrollo.columnasDeTramo(tramo).map { (area, hitos) ->
        area to hitos.map { h ->
            val v = valores[h.clave]
            CeldaHito(h, v, tildado = v?.valor == "1", atenuado = marcaVisible(v), leyenda = leyendaDe(v))
        }
    }

/** Las filas de la tabla: las de la columna más larga. */
fun filasDeLaTabla(columnas: List<Pair<TipoHito, List<CeldaHito>>>): Int = columnas.maxOfOrNull { it.second.size } ?: 0
