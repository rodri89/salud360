package com.salud360.core.data.repos

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

// La lectura de las historias clínicas con API al abrir la ficha del paciente. Antes se pedían todas las HC con API, una
// detrás de otra y sin mirar cuáles ve el médico, y cada error se perdía: la lista de consultas previas podía tardar mucho
// la primera vez (causa probable, no demostrada, de «la primera vez no aparecen las consultas previas»).

/** Cómo terminó la lectura de una HC: [motivo] es el texto para mostrar si falló (nombra la HC), o null si salió bien. */
data class LecturaDeLaFicha(val especialidad: String, val motivo: String?)

/**
 * Las HC que se leen al abrir la ficha: las que el médico ve ([visibles], lo que decide `historiasClinicasVisibles`: el
 * médico, las que le habilitó el administrador; la secretaria y el administrador, ninguna) y tienen API ([conApi]), en el
 * orden de la ficha. Lo que el rol no ve no se lee (las APIs de HC además se lo niegan con `403 sin_permiso`).
 */
fun historiasALeerEnLaFicha(visibles: List<String>, conApi: Set<String>): List<String> = visibles.filter { it in conApi }.distinct()

/** Los motivos de las HC que no se pudieron leer, en el orden de la ficha. */
fun motivosDeLaFicha(lecturas: List<LecturaDeLaFicha>): List<String> = lecturas.mapNotNull { it.motivo }

/**
 * El texto de la lista vacía en la ficha: con un motivo a la vista, ninguno (un error no se ve como «sin consultas»);
 * mientras se lee, que se está trayendo; si no, «Sin consultas registradas».
 */
fun textoSinConsultasEnLaFicha(motivos: List<String>, leyendo: Boolean): String? = when {
    motivos.isNotEmpty() -> null
    leyendo -> "Trayendo las consultas…"
    else -> "Sin consultas registradas"
}

/**
 * Lee en paralelo cada HC de [historias] (código y nombre visible) con [leer]: una que tarda o falla no demora ni frena a
 * las demás (cada una guarda en la base apenas llega, y la ficha la observa). Devuelve el resultado de cada una, con el
 * motivo de [motivo] si falló. La cancelación siempre se propaga.
 */
suspend fun leerHistoriasDeLaFicha(
    historias: List<Pair<String, String>>,
    leer: suspend (String) -> Unit,
    motivo: (especialidad: String, nombreHc: String, Throwable) -> String,
): List<LecturaDeLaFicha> = coroutineScope {
    historias.map { (codigo, nombre) ->
        async {
            try {
                leer(codigo)
                LecturaDeLaFicha(codigo, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                LecturaDeLaFicha(codigo, motivo(codigo, nombre, e))
            }
        }
    }.awaitAll()
}

/** Para `HcRepository`: los pares a leer, solo los que tienen API (lo que no tiene API no se lee ni se informa). */
internal fun paresALeer(historias: List<Pair<String, String>>, conApi: Set<String>): List<Pair<String, String>> {
    val codigos = historiasALeerEnLaFicha(historias.map { it.first }, conApi).toSet()
    return historias.filter { it.first in codigos }.distinctBy { it.first }
}

