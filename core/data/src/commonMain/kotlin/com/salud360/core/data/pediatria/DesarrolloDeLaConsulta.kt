package com.salud360.core.data.pediatria

/*
 * Spec 012, T7: lo que recibe la sección de desarrollo madurativo de una consulta de pediatría, armado con las reglas de
 * `DesarrolloDelPaciente.kt` (T5). El repositorio junta [EntradaDesarrollo]; lo propio de la consulta lo pone el
 * ViewModel desde lo que tiene en memoria (así un toque se ve en el acto, antes del autoguardado).
 */

/**
 * Lo que junta el repositorio para una consulta: el [registro] guardado de su ficha de pediatría (null sin ficha o si
 * nunca se leyó), lo [pendientes] de otras consultas (del más nuevo al más viejo) y los [previos] de otras consultas del
 * dispositivo con su fecha (solo se usan sin bloque).
 */
data class EntradaDesarrollo(
    val registro: RegistroDesarrollo?,
    val pendientes: List<ValorPendiente>,
    val previos: List<ValorPrevio>,
)

/** Lo que muestra la sección: el valor de cada hito, el tramo en que abre, la observación de la consulta y el error de lectura. */
data class DesarrolloDeLaConsulta(
    val valores: Map<String, ValorDeHito>,
    val tramoInicial: Int,
    val observacion: String,
    val hayHitoCargado: Boolean,
    val conBloque: Boolean,
    /** Por qué no se pudo leer el bloque en esta sesión (RF-22); se siguen mostrando los valores con lo último guardado. */
    val error: String?,
)

/**
 * Arma lo de la sección (RF-2 a RF-6, RF-11, RF-12, RF-21, RF-22): los valores con o sin bloque, el tramo inicial (el de la
 * web para esta consulta, el del primer toque, la edad guardada de esta consulta o la de nacimiento) y la observación, que
 * es solo de la consulta (RF-8).
 */
fun armarDesarrolloDeLaConsulta(
    entrada: EntradaDesarrollo,
    propios: Map<String, String>,
    consulta: ConsultaQueSeMira,
    edadPorNacimiento: Int?,
    tramos: List<Int>,
    error: String?,
): DesarrolloDeLaConsulta {
    val registro = entrada.registro
    val conBloque = registro?.conBloque == true
    val valores = valoresDelPaciente(
        propios = propios,
        bloque = if (conBloque) registro!!.valores else null,
        pendientesDeOtras = entrada.pendientes,
        previosSinBloque = entrada.previos,
        consulta = consulta,
    )
    val remoto = consulta.remotoId?.trim()?.takeIf { it.isNotEmpty() }
    val tramo = tramoInicial(
        tramoWeb = remoto?.let { r -> registro?.takeIf { conBloque }?.tramos?.get(r) },
        tramoPrimerToque = registro?.tramoPrimerToque?.get(consulta.localId),
        edadGuardada = remoto?.let { registro?.edades?.get(it) },
        edadPorNacimiento = edadPorNacimiento,
        tramos = tramos,
    )
    return DesarrolloDeLaConsulta(
        valores = valores,
        tramoInicial = tramo,
        observacion = propios[CLAVE_OBSERVACION].orEmpty(),
        hayHitoCargado = hayHitoCargado(valores),
        conBloque = conBloque,
        error = error,
    )
}

/** Si un toque es el primer hito de la consulta (todavía no tiene ninguno propio con valor): ahí se guarda el tramo (RF-11). */
fun esPrimerHito(propios: Map<String, String>): Boolean =
    propios.none { (clave, valor) -> clave.startsWith("dm_") && (valor == "0" || valor == "1") }

/** La observación de la consulta en la sección `desarrollo` (viaja como un hito más en la web). */
const val CLAVE_OBSERVACION = "observacion"
