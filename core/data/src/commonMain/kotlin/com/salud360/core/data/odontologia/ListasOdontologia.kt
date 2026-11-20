package com.salud360.core.data.odontologia

import com.salud360.core.model.Id
import kotlinx.datetime.LocalDate

// Listas de la HC de odontología (spec 101): «Plan de Tratamiento» y «Trabajo Realizado». Puro: orden, saldos, montos y
// validaciones de las altas. Los avisos que acompañan a cada validación son de la pantalla.

/** Una fila del plan de tratamiento. [alta] (ms) es el orden de carga: desempata a igual fecha. */
data class TrabajoPlan(
    val id: Id,
    val fecha: LocalDate,
    val texto: String,
    val completado: Boolean,
    val alta: Long,
)

/** Una fila del trabajo realizado. El saldo no se guarda: se calcula siempre ([conSaldos]). */
data class TrabajoRealizado(
    val id: Id,
    val fecha: LocalDate,
    val texto: String,
    val debe: Long,
    val haber: Long,
    val alta: Long,
)

/** Una fila del trabajo realizado con el saldo acumulado hasta ella. */
data class TrabajoConSaldo(val trabajo: TrabajoRealizado, val saldo: Long)

/** RF-53 (DW-8): de la fecha más reciente a la más antigua; a igual fecha, del más viejo al más nuevo. */
fun ordenarPlan(trabajos: List<TrabajoPlan>): List<TrabajoPlan> =
    trabajos.sortedWith(compareByDescending<TrabajoPlan> { it.fecha }.thenBy { it.alta })

/**
 * RF-54 y RF-54b (DW-10): la fecha que hay que guardar al cambiar la de una fila del plan, o `null` si no hay nada que
 * guardar (se dejó vacía, y se conserva la anterior, o es la misma).
 */
fun fechaNuevaDeFila(nueva: LocalDate?, anterior: LocalDate): LocalDate? = nueva?.takeIf { it != anterior }

/** RF-51 y RF-62: el texto del trabajo es obligatorio; solo espacios es vacío. */
fun textoObligatorioCargado(texto: String): Boolean = texto.isNotBlank()

/** RF-62b (DW-10): sin fecha no se agrega un trabajo realizado. Las fechas futuras se aceptan. */
fun fechaCargadaParaAgregar(fecha: LocalDate?): Boolean = fecha != null

/**
 * RF-62, RF-62b y RF-62c: los avisos que impiden agregar un trabajo realizado, en el orden en que se muestran (primero el del
 * texto, después el de la fecha). Vacía = se puede agregar.
 */
fun avisosAlAgregarTrabajo(texto: String, fecha: LocalDate?): List<String> = buildList {
    if (!textoObligatorioCargado(texto)) add(TextosOdontologia.INGRESE_TRABAJO_REALIZADO)
    if (!fechaCargadaParaAgregar(fecha)) add(TextosOdontologia.INGRESE_FECHA)
}

/**
 * RF-64 (DW-2): por fecha ascendente y, a igual fecha, por orden de carga; cada saldo es el anterior + debe − haber, desde 0.
 * Recibe solo las filas activas: una baja recalcula sola las siguientes.
 */
fun conSaldos(trabajos: List<TrabajoRealizado>): List<TrabajoConSaldo> {
    var saldo = 0L
    return trabajos.sortedWith(compareBy<TrabajoRealizado> { it.fecha }.thenBy { it.alta }).map {
        saldo += it.debe - it.haber
        TrabajoConSaldo(it, saldo)
    }
}

/** RF-66: el saldo de la última fila de la tabla, o 0 si no hay filas. */
fun saldoActual(filas: List<TrabajoConSaldo>): Long = filas.lastOrNull()?.saldo ?: 0L

/** RF-67: mientras se escribe, «Saldo» muestra debe − haber de lo que hay en los campos (vacío = 0), no el saldo resultante. */
fun saldoMientrasSeEscribe(debe: String, haber: String): Long = valorDeMonto(debe) - valorDeMonto(haber)

/** Máximo de dígitos de «Debe» y «Haber» (RF-61; el tope de la columna de la web). */
const val DIGITOS_MONTO = 8

/**
 * RF-61 (DW-9): el texto que queda en «Debe» o «Haber» cuando se escribe o pega [nuevo]. Solo enteros de 0 en adelante, de
 * hasta [DIGITOS_MONTO] dígitos, o vacío; si no cumple, queda [anterior].
 */
fun aceptarMonto(nuevo: String, anterior: String): String =
    if (nuevo.length <= DIGITOS_MONTO && nuevo.all { it in '0'..'9' }) nuevo else anterior

/** El valor de un monto ya aceptado por [aceptarMonto]; vacío vale 0. */
fun valorDeMonto(texto: String): Long = texto.toLongOrNull() ?: 0L

// ---------- Edición de filas (cambio del 2026-11-20: RF-56 a RF-56d, RF-69c a RF-69f, RF-76 a RF-78) ----------

/** Qué pasó al guardar una edición (RF-56c, RF-69e, RF-76, RF-77). Una falla de escritura llega como excepción (RF-56d, RF-69f). */
enum class ResultadoEdicion { ACTUALIZADO, SIN_CAMBIOS, YA_NO_EXISTE }

/** RF-56b: el texto del plan editado es obligatorio; solo espacios es vacío. Vacía = se puede guardar. */
fun avisosAlEditarPlan(texto: String): List<String> =
    if (textoObligatorioCargado(texto)) emptyList() else listOf(TextosOdontologia.INGRESE_TRABAJO_A_REALIZAR)

/** RF-69d: las mismas reglas y el mismo orden que al agregar (RF-62, RF-62b, RF-62c). */
fun avisosAlEditarTrabajo(texto: String, fecha: LocalDate?): List<String> = avisosAlAgregarTrabajo(texto, fecha)

/** RF-76: «Guardar» sin cambios en el plan es el mismo texto, tal cual (un espacio de más es otro texto). */
fun planSinCambios(fila: TrabajoPlan, texto: String): Boolean = fila.texto == texto

/** RF-76: «Guardar» sin cambios en el trabajo realizado: misma fecha y texto, y los montos iguales como números (vacío = 0). */
fun trabajoSinCambios(fila: TrabajoRealizado, fecha: LocalDate, texto: String, debe: String, haber: String): Boolean =
    fila.fecha == fecha && fila.texto == texto && fila.debe == valorDeMonto(debe) && fila.haber == valorDeMonto(haber)

/** RF-56c: solo cambia el texto; fecha, completado y orden de carga quedan (la fila no cambia de lugar). */
fun aplicarEdicionPlan(fila: TrabajoPlan, texto: String): TrabajoPlan = fila.copy(texto = texto)

/** RF-69e (D14): los cuatro campos; el orden de carga no cambia, así que la fila se ubica por la fecha nueva con [conSaldos]. */
fun aplicarEdicionTrabajo(fila: TrabajoRealizado, fecha: LocalDate, texto: String, debe: Long, haber: Long): TrabajoRealizado =
    fila.copy(fecha = fecha, texto = texto, debe = debe, haber = haber)
