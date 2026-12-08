package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.documentoParaHc
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate

/**
 * Spec 009: cuándo dos registros de paciente del dispositivo son la misma persona y cómo se unen. Todo puro: ni red,
 * ni base (constitución, principio 4). El `UnificadorDePacientes` arma la entrada desde la base y aplica el plan.
 */

// ---------- Marcas de la unión en `paciente_extra` (siempre `dirty = 0`: nunca salen del dispositivo, RF-11) ----------

/** Especialidad de `paciente_extra` de las marcas de la unión. `Pacientes.sq` la repite en sus consultas. */
const val EXTRA_UNION = "salud360"

/** Registro absorbido: el valor es el id del registro que quedó (RF-9, RF-9b). */
const val EXTRA_UNIDO_A = "unido_a"

/** Registro satélite (ficha gemela, RF-15): el valor es el id del principal. Oculto en listas y búsquedas (RF-22). */
const val EXTRA_GEMELA_DE = "gemela_de"

// ---------- Comparar documentos, fechas y sexos ----------

/**
 * DNI normalizado (sin puntos, espacios ni ceros a la izquierda) si es válido, o null (RF-1, RF-2). Es la misma regla
 * de la spec 002 (`documentoParaHc`): solo dígitos, entre 1000 y 2147483647 y distinto de 99999.
 */
fun dniNormalizado(dni: String): String? = documentoParaHc(dni)

private val FECHAS_VACIAS_DE_LA_WEB = setOf("1000-01-01", "0000-00-00")

/**
 * Fecha de nacimiento para comparar, solo día, mes y año. Vacía (null): sin cargar, la fecha vacía de las webs
 * (`1000-01-01`, `0000-00-00`) o una que no se puede leer.
 */
fun fechaParaUnir(texto: String?): LocalDate? {
    val dia = texto?.trim()?.take(10) ?: return null
    if (dia.isEmpty() || dia in FECHAS_VACIAS_DE_LA_WEB) return null
    return runCatching { LocalDate.parse(dia) }.getOrNull()
}

/**
 * Sexo para comparar: masculino o femenino, sin distinguir mayúsculas ni tildes. Lo demás (sin cargar, «otro», un
 * código numérico sin traducción conocida) cuenta como vacío.
 */
fun sexoParaUnir(texto: String?): Sexo? = when (texto?.trim()?.lowercase()?.let(::sinTildes)) {
    "m", "masculino", "varon", "hombre" -> Sexo.M
    "f", "femenino", "mujer" -> Sexo.F
    else -> null
}

private fun sinTildes(texto: String): String = texto.map {
    when (it) {
        'á' -> 'a'; 'é' -> 'e'; 'í' -> 'i'; 'ó' -> 'o'; 'ú', 'ü' -> 'u'
        else -> it
    }
}.joinToString("")

/** Iguales o al menos una vacía. */
fun fechasCompatibles(a: String?, b: String?): Boolean {
    val fa = fechaParaUnir(a) ?: return true
    val fb = fechaParaUnir(b) ?: return true
    return fa == fb
}

/** Iguales o al menos uno vacío. */
fun sexosCompatibles(a: String?, b: String?): Boolean {
    val sa = sexoParaUnir(a) ?: return true
    val sb = sexoParaUnir(b) ?: return true
    return sa == sb
}

// ---------- Entrada y salida del plan ----------

/** Número de turnos contenido en el id de un paciente de turnos (`tobb-p12` → 12). */
internal fun numeroDeTurnosDelId(id: Id): Long? = if (id.startsWith(TobbIds.PREFIJO + "p")) TobbIds.numero(id) else null

/**
 * Un registro de paciente del dispositivo (no borrado), tal como está ahora (T2).
 *
 * @property nombre y [apellido] no se comparan (D1): están solo para que se lea qué registro es.
 * @property numeroTurnos el del id (`tobb-p<N>`) o el que la app o la web ya conocen (vínculo explícito).
 * @property fichas ficha de la web por historia clínica con API (`especialidad` → id de la ficha).
 * @property updatedAt para «el que está desde antes» (PD2): el de menor `updated_at`.
 * @property gemelaDe principal del que este registro es satélite (fichas gemelas), o null.
 * @property pendienteDeTurnos alta o edición de sus datos personales sin confirmar por turnos (RF-10b).
 * @property datosDeHcSinFicha datos de una HC cargados antes de resolver su ficha (RF-10b).
 */
data class RegistroParaUnir(
    val id: Id,
    val dni: String,
    val nombre: String = "",
    val apellido: String = "",
    val fechaNacimiento: String? = null,
    val sexo: String? = null,
    val numeroTurnos: Long? = numeroDeTurnosDelId(id),
    val fichas: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0,
    val gemelaDe: Id? = null,
    val pendienteDeTurnos: Boolean = false,
    val datosDeHcSinFicha: Boolean = false,
) {
    /** RF-10b: no entra en ninguna unión, por ningún camino. */
    val bloqueado: Boolean get() = pendienteDeTurnos || datosDeHcSinFicha
}

/** Qué hacer con un registro al unir. */
sealed interface AccionDeUnion {
    val origen: Id
}

/** Todo lo de [origen] pasa a [destino] y [origen] deja de existir (no tienen fichas distintas en una misma HC). */
data class Absorber(override val origen: Id, val destino: Id) : AccionDeUnion

/** [origen] tiene otra ficha de una HC que ya tiene [principal]: queda como satélite, oculto, con lo suyo (RF-15). */
data class Satelite(override val origen: Id, val principal: Id) : AccionDeUnion

/**
 * Prioridad para quedar como registro (RF-8), de mayor a menor: con número de turnos (y entre esos, el que es el propio
 * registro de turnos, `tobb-p<N>`), después el que está desde antes (menor `updated_at`, PD2) y, ante empate, el id menor.
 */
val prioridadDeUnion: Comparator<RegistroParaUnir> =
    compareByDescending<RegistroParaUnir> { it.numeroTurnos != null }
        .thenByDescending { numeroDeTurnosDelId(it.id) != null }
        .thenBy { it.updatedAt }
        .thenBy { it.id }

// ---------- Grupos ----------

/** Raíz del grupo ya unido al que pertenece [r]: su principal si es satélite (y el principal está), si no él mismo. */
private fun raizDe(r: RegistroParaUnir, porId: Map<Id, RegistroParaUnir>): Id {
    var actual = r
    repeat(porId.size) {
        val principal = actual.gemelaDe?.let { porId[it] } ?: return actual.id
        actual = principal
    }
    return r.id // ciclo: se lo trata como suelto
}

/**
 * Grupos por DNI (normalizado y válido) de los registros que no son satélites: un registro ya unido cuenta solo con el
 * DNI de su principal (T9). Ids ordenados.
 */
fun gruposPorDni(registros: List<RegistroParaUnir>): Map<String, List<Id>> {
    val porId = registros.associateBy { it.id }
    return registros.filter { raizDe(it, porId) == it.id }
        .mapNotNull { r -> dniNormalizado(r.dni)?.let { it to r.id } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, ids) -> ids.sorted() }
}

private class Conjuntos(ids: Collection<Id>) {
    private val padre = ids.associateWith { it }.toMutableMap()
    fun raiz(id: Id): Id {
        var r = id
        while (padre.getValue(r) != r) r = padre.getValue(r)
        return r
    }
    fun unir(a: Id, b: Id) {
        val ra = raiz(a)
        val rb = raiz(b)
        if (ra != rb) padre[maxOf(ra, rb)] = minOf(ra, rb)
    }
    fun grupos(): List<List<Id>> = padre.keys.groupBy { raiz(it) }.values.map { it.sorted() }.sortedBy { it.first() }
}

private fun compatibles(a: RegistroParaUnir, b: RegistroParaUnir): Boolean =
    fechasCompatibles(a.fechaNacimiento, b.fechaNacimiento) && sexosCompatibles(a.sexo, b.sexo)

/** Para cada HC que tienen los dos, la misma ficha. */
private fun fichasCompatibles(a: Map<String, String>, b: Map<String, String>): Boolean =
    a.all { (esp, ficha) -> b[esp] == null || b[esp] == ficha }

private fun compartenFicha(a: Map<String, String>, b: Map<String, String>): Boolean = a.any { (esp, ficha) -> b[esp] == ficha }

// ---------- Plan ----------

/**
 * Qué unir entre los registros del dispositivo (RF-3 a RF-7, RF-10b, RF-13, RF-15, RF-19, RF-30). No depende del orden
 * de [registros].
 *
 * 1. Los grupos ya unidos (principal + satélites) cuentan como uno y no se separan (RF-13).
 * 2. Mismo número de turnos → misma persona, sin más controles (RF-6, RF-7).
 * 3. Mismo DNI válido del principal (T9) → se unen solo si el grupo tiene como mucho un número de turnos (RF-4) y todos
 *    los pares de registros de grupos distintos tienen fecha y sexo compatibles (RF-5).
 * 4. Los grupos con algún registro bloqueado (RF-10b) u [ocupados] (RF-30) cuentan para decidir si el grupo es unible,
 *    pero no se tocan: se unen en una pasada posterior.
 * 5. Queda el registro de mayor prioridad ([prioridadDeUnion]); los demás, de mayor a menor prioridad, se absorben en el
 *    que ya tiene una de sus fichas o, si no, en el principal; si tienen otra ficha de una HC que ya está, quedan como
 *    satélites del principal (RF-15). Los satélites que ya eran del principal no cambian.
 */
fun planDeUnion(registros: List<RegistroParaUnir>, ocupados: Set<Id> = emptySet()): List<AccionDeUnion> {
    val porId = registros.associateBy { it.id }
    val unidades: Map<Id, List<RegistroParaUnir>> = registros.groupBy { raizDe(it, porId) }
    val conjuntos = Conjuntos(unidades.keys)

    // RF-6: mismo número de turnos.
    unidades.flatMap { (raiz, miembros) -> miembros.mapNotNull { m -> m.numeroTurnos?.let { it to raiz } } }
        .groupBy({ it.first }, { it.second })
        .values.forEach { raices -> raices.forEach { conjuntos.unir(raices.first(), it) } }

    // RF-3 a RF-5: por DNI del que quedaría (T9).
    fun principalDe(raices: List<Id>): RegistroParaUnir = raices.map { porId.getValue(it) }.sortedWith(prioridadDeUnion).first()
    conjuntos.grupos()
        .mapNotNull { raices -> dniNormalizado(principalDe(raices).dni)?.let { it to raices } }
        .groupBy({ it.first }, { it.second })
        .values.filter { it.size > 1 }
        .forEach { componentes ->
            val miembros = componentes.map { raices -> raices.flatMap { unidades.getValue(it) } }
            val numeros = miembros.flatten().mapNotNull { it.numeroTurnos }.toSet()
            val paresCompatibles = miembros.indices.all { i ->
                (i + 1 until miembros.size).all { j -> miembros[i].all { a -> miembros[j].all { b -> compatibles(a, b) } } }
            }
            if (numeros.size <= 1 && paresCompatibles) componentes.forEach { conjuntos.unir(componentes.first().first(), it.first()) }
        }

    val fuera = unidades.filterValues { miembros -> miembros.any { it.bloqueado || it.id in ocupados } }.keys
    return conjuntos.grupos()
        .map { raices -> raices.filterNot { it in fuera } }
        .filter { it.size > 1 }
        .flatMap { raices -> acomodar(raices.map { unidades.getValue(it) }, porId) }
}

/** Paso 5 de [planDeUnion] para los grupos ya unidos [unidades] (cada una: principal + satélites) que se juntan. */
private fun acomodar(unidades: List<List<RegistroParaUnir>>, porId: Map<Id, RegistroParaUnir>): List<AccionDeUnion> {
    val principal = unidades.map { u -> u.first { raizDe(it, porId) == it.id } }.sortedWith(prioridadDeUnion).first()
    val satelitesPrevios = unidades.flatten().filter { it.id != principal.id && raizDe(it, porId) == principal.id }
        .sortedWith(prioridadDeUnion)

    class Lugar(val id: Id, val fichas: MutableMap<String, String>)
    val lugares = (listOf(principal) + satelitesPrevios).map { Lugar(it.id, it.fichas.toMutableMap()) }.toMutableList()
    val acciones = mutableListOf<AccionDeUnion>()

    unidades.flatten().filter { r -> lugares.none { it.id == r.id } }.sortedWith(prioridadDeUnion).forEach { r ->
        val lugar = lugares.firstOrNull { compartenFicha(r.fichas, it.fichas) && fichasCompatibles(r.fichas, it.fichas) }
            ?: lugares.firstOrNull { fichasCompatibles(r.fichas, it.fichas) }
        if (lugar != null) {
            acciones += Absorber(r.id, lugar.id)
            lugar.fichas.putAll(r.fichas)
        } else {
            acciones += Satelite(r.id, principal.id)
            lugares += Lugar(r.id, r.fichas.toMutableMap())
        }
    }
    return acciones
}
