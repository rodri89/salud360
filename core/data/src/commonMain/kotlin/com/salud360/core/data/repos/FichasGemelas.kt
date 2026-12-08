package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.model.Id
import kotlinx.datetime.number

/**
 * Spec 009, RF-16, RF-18 y RF-18b: qué ficha de una HC se abre cuando el paciente tiene fichas gemelas (varias fichas de
 * la misma HC, cada una en su registro: el principal y sus satélites). Todo puro (constitución, principio 4): la pantalla
 * pregunta, abre y guarda la elección.
 */

/**
 * Una ficha para elegir: el registro dueño ([registroId]) y lo que muestra la tarjeta: [nombre] y apellido, [nacimiento]
 * como `dd/MM/aaaa` (o `null` si está vacía: no se inventa texto) y el número de [ficha] en la web.
 */
data class OpcionDeFicha(val registroId: Id, val ficha: String, val nombre: String, val nacimiento: String?)

/**
 * Las fichas de [especialidad] del [grupo] (principal + satélites), una por ficha, ordenadas por número de ficha (como
 * número). Hepatología cuenta como la HC general.
 */
fun opcionesDeFicha(grupo: List<RegistroParaUnir>, especialidad: String): List<OpcionDeFicha> {
    val esp = normalizarCodigoHc(especialidad) ?: return emptyList()
    return grupo.mapNotNull { r ->
        val ficha = r.fichas.entries.firstOrNull { normalizarCodigoHc(it.key) == esp }?.value ?: return@mapNotNull null
        val nacimiento = fechaParaUnir(r.fechaNacimiento)?.let { "${it.day.dos()}/${it.month.number.dos()}/${it.year.toString().padStart(4, '0')}" }
        OpcionDeFicha(r.id, ficha, "${r.nombre} ${r.apellido}".trim(), nacimiento)
    }.distinctBy { it.ficha }.sortedWith(compareBy<OpcionDeFicha> { it.ficha.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.ficha })
}

private fun Int.dos(): String = toString().padStart(2, '0')

/** Qué hacer al abrir la HC. [olvidarElegida]: la elección guardada ya no corresponde a ninguna ficha (RF-18b): borrarla. */
sealed interface FichaAAbrir {
    val olvidarElegida: Boolean

    /** Ninguna ficha vinculada todavía: se abre el registro principal, como hoy (la HC resuelve su ficha). */
    data class SinFicha(override val olvidarElegida: Boolean) : FichaAAbrir

    /** Se abre [opcion], la [numero] de [total]. Con más de una, con el cartel y «Cambiar» (RF-18). */
    data class Abrir(val opcion: OpcionDeFicha, val numero: Int, val total: Int, override val olvidarElegida: Boolean) : FichaAAbrir {
        val conCartel: Boolean get() = total > 1
    }

    /** Varias fichas y ninguna elegida: se pregunta, sin mostrar antes ningún dato clínico de esa HC (RF-16). */
    data class Preguntar(val opciones: List<OpcionDeFicha>, override val olvidarElegida: Boolean) : FichaAAbrir
}

/**
 * Qué ficha abrir entre las [opciones] (de [opcionesDeFicha]) con la [elegida] por el médico en este dispositivo (el id
 * del registro dueño, o null): una sola → esa, sin aviso; varias → la elegida o, si no hay o ya no está, preguntar.
 */
fun fichaAAbrir(opciones: List<OpcionDeFicha>, elegida: Id?): FichaAAbrir {
    val indice = opciones.indexOfFirst { it.registroId == elegida }
    val olvidar = elegida != null && indice < 0
    return when {
        opciones.isEmpty() -> FichaAAbrir.SinFicha(olvidar)
        opciones.size == 1 -> FichaAAbrir.Abrir(opciones.single(), 1, 1, olvidar)
        indice >= 0 -> FichaAAbrir.Abrir(opciones[indice], indice + 1, opciones.size, olvidarElegida = false)
        else -> FichaAAbrir.Preguntar(opciones, olvidar)
    }
}

/** El aviso antes de elegir (RF-16); [nombreHc] es el nombre visible de la HC. */
fun avisoDeFichasGemelas(cantidad: Int, nombreHc: String): String =
    "Este paciente tiene $cantidad fichas en la web de $nombreHc con el mismo DNI. Elegí cuál abrir."

/** El cartel mientras se muestra la ficha elegida (RF-18), junto al botón [TEXTO_CAMBIAR_FICHA]. */
fun cartelDeFichaElegida(nombreHc: String, numero: Int, total: Int): String =
    "Este paciente tiene otras fichas en la web de $nombreHc: estás viendo la ficha $numero de $total"

const val TEXTO_CAMBIAR_FICHA = "Cambiar"

/** Clave de `paciente_extra` (en la especialidad de la HC) con la ficha elegida por [medicoId] en este dispositivo (D7). */
fun claveDeFichaElegida(medicoId: Id): String = "ficha_elegida:$medicoId"
