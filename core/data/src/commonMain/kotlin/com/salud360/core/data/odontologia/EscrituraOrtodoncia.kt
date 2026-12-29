package com.salud360.core.data.odontologia

import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.Id
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// Escritura de las secciones de ortodoncia (spec 108, A1). Puro: qué se manda de la historia médica (o si queda como
// borrador), de los exámenes y de cada cuota del plan de pagos, con las reglas y los textos de la API
// (`OrtodonciaEscrituraReglas` de la copia A). Sin red, base ni reloj: «hoy» llega como parámetro (DW-108-5).

object TextosEscrituraOrtodoncia {
    /** RF-11. */
    const val FALTA_SI_NO = "Falta elegir SI o NO en tratamiento médico"

    /** RF-21: una cuota nueva sin texto propuesto, como la web. */
    const val CUOTA_ADICIONAL = "Cuota adicional"

    // RF-21: los textos de la API.
    const val CUOTA_VACIA = "Cuota: no puede estar vacía"
    const val CUOTA_LARGA = "Cuota: hasta 191 caracteres"
    const val DESCRIPCION_LARGA = "Descripción: es demasiado larga"
    const val EXTRA_LARGO = "Extra: es demasiado largo"
    const val VALOR_INVALIDO = "Valor: hasta 8 enteros y 2 decimales, sin negativos"

    // RF-22b.
    const val CANTIDAD_INVALIDA = "Cantidad: un número entero de 0 a 120"
    const val GENERAR_VACIO = "Generá al menos una cuota"
}

/** RF-21: largo de la columna `cuota` (`defaultStringLength(191)`), en caracteres como `mb_strlen`. */
const val LARGO_MAXIMO_CUOTA = 191

/** RF-21: tope de las columnas de texto (`descripcion`, `extra`), en bytes. */
const val BYTES_MAXIMOS_TEXTO = 65_535

/** RF-22b: cuotas iniciales o mensuales por vez (diez años de mensuales). */
const val CANTIDAD_MAXIMA_GENERAR = 120

// ---------- Secciones de una fila (RF-10 a RF-12, RF-17) ----------

enum class SeccionDeUnaFila(val tipo: String, val casillas: List<String>) {
    HISTORIA_MEDICA(TIPO_HISTORIA_MEDICA, CASILLAS_HISTORIA_MEDICA),
    EXAMEN_CLINICO(TIPO_EXAMEN_CLINICO, CASILLAS_EXAMEN_CLINICO),
    EXAMEN_INTRABUCAL(TIPO_EXAMEN_INTRABUCAL, CASILLAS_EXAMEN_INTRABUCAL),
}

/** Lo que se edita de una sección de una fila; [tratamiento] y [medicacion] son solo de la historia médica. */
data class FormularioDeUnaFila(
    val marcadas: Set<String> = emptySet(),
    val tratamiento: RespuestaTratamiento = RespuestaTratamiento.NINGUNA,
    val medicacion: String = "",
)

/** RF-17: el formulario de una sección sin cargar: nada marcado (y en la historia médica, sin SI ni NO). */
@Suppress("UNUSED_PARAMETER")
fun formularioVacio(seccion: SeccionDeUnaFila): FormularioDeUnaFila = FormularioDeUnaFila()

/** La fila traída, para editarla: un tratamiento distinto de `si`/`no` exactos se abre sin opción elegida (RF-11, 105 RF-32b). */
fun formularioDeLaFila(seccion: SeccionDeUnaFila, campos: Map<String, String>): FormularioDeUnaFila = FormularioDeUnaFila(
    marcadas = seccion.casillas.filter { campos[it] == "1" }.toSet(),
    tratamiento = respuestaTratamiento(campos[CAMPO_TRATAMIENTO_MEDICO]),
    medicacion = campos[CAMPO_MEDICACION].orEmpty(),
)

/** Las [casillas] enteras, en el orden de la web: las marcadas en «1» y las demás en «0» (RF-12, RF-17). */
private fun casillasParaEnviar(casillas: List<String>, marcadas: Set<String>): Map<String, String> =
    casillas.associateWith { if (it in marcadas) "1" else "0" }

sealed interface HistoriaParaEnviar {
    /** RF-10: la sección entera, con `si`/`no` en minúscula. */
    data class Envio(val datos: Map<String, String>) : HistoriaParaEnviar

    /** RF-11, RF-11b: sin SI ni NO no sale; queda en el dispositivo con el [aviso]. */
    data class Borrador(val aviso: String) : HistoriaParaEnviar
}

fun historiaParaEnviar(form: FormularioDeUnaFila): HistoriaParaEnviar {
    val tratamiento = when (form.tratamiento) {
        RespuestaTratamiento.SI -> "si"
        RespuestaTratamiento.NO -> "no"
        RespuestaTratamiento.NINGUNA -> return HistoriaParaEnviar.Borrador(TextosEscrituraOrtodoncia.FALTA_SI_NO)
    }
    return HistoriaParaEnviar.Envio(
        casillasParaEnviar(CASILLAS_HISTORIA_MEDICA, form.marcadas) +
            mapOf(CAMPO_TRATAMIENTO_MEDICO to tratamiento, CAMPO_MEDICACION to form.medicacion),
    )
}

// ---------- Borrador de la historia médica (RF-11b, D3) ----------

/** `odo_borrador_historia_<paciente>` en `paciente_extra` (`dirty = 0`): no es un envío ni tapa la lectura. */
const val PREFIJO_BORRADOR_HISTORIA = "odo_borrador_historia_"

fun claveDelBorradorDeHistoria(pacienteId: Id): String = PREFIJO_BORRADOR_HISTORIA + pacienteId

private val jsonDelBorrador = Json { ignoreUnknownKeys = true }

/** Lo cargado sin SI ni NO, como se guarda: las ocho casillas en «1»/«0» y la medicación. */
fun valorDelBorradorDeHistoria(form: FormularioDeUnaFila): String = jsonDelBorrador.encodeToString(
    MapSerializer(String.serializer(), String.serializer()),
    casillasParaEnviar(CASILLAS_HISTORIA_MEDICA, form.marcadas) + (CAMPO_MEDICACION to form.medicacion),
)

/** El borrador del paciente entre sus extras, o `null` si no hay (o no se entiende). Siempre sin SI ni NO. */
fun borradorDeHistoria(extras: List<PacienteExtra>, pacienteId: Id): FormularioDeUnaFila? {
    val clave = claveDelBorradorDeHistoria(pacienteId)
    val valor = extras.firstOrNull { it.pacienteId == pacienteId && it.especialidad == OdontologiaRepository.ESPECIALIDAD && it.clave == clave }?.valor ?: return null
    val campos = runCatching { jsonDelBorrador.decodeFromString(MapSerializer(String.serializer(), String.serializer()), valor) }.getOrNull() ?: return null
    return formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, campos - CAMPO_TRATAMIENTO_MEDICO)
}

/** RF-12: el examen clínico o el intrabucal, entero (casillas independientes, como la web). */
fun examenParaEnviar(seccion: SeccionDeUnaFila, form: FormularioDeUnaFila): Map<String, String> =
    casillasParaEnviar(seccion.casillas, form.marcadas)

/** Qué deja en el dispositivo un cambio de una sección de una fila (A10). */
sealed interface GuardadoDeUnaFila {
    /** RF-15, RF-17b: igual a lo que ya estaba (también el formulario vacío sin tocar): no se guarda ni se envía. */
    data object Nada : GuardadoDeUnaFila

    /** RF-10, RF-12, RF-17b: la sección entera, lo no marcado en «no». */
    data class Envio(val datos: Map<String, String>) : GuardadoDeUnaFila

    /** RF-11, RF-11b: la historia médica sin SI ni NO. */
    data class Borrador(val aviso: String) : GuardadoDeUnaFila
}

/**
 * A10 (RF-15, RF-17b): lo que hay que guardar de [form] frente a [base], lo que se ve sin cambios (la fila, el borrador o el
 * [formularioVacio] de una sección sin cargar). Solo un cambio del médico crea la fila: abrir o volver a lo de antes, nada.
 */
fun queGuardarDeUnaFila(seccion: SeccionDeUnaFila, base: FormularioDeUnaFila, form: FormularioDeUnaFila): GuardadoDeUnaFila = when {
    form == base -> GuardadoDeUnaFila.Nada
    seccion == SeccionDeUnaFila.HISTORIA_MEDICA -> when (val h = historiaParaEnviar(form)) {
        is HistoriaParaEnviar.Envio -> GuardadoDeUnaFila.Envio(h.datos)
        is HistoriaParaEnviar.Borrador -> GuardadoDeUnaFila.Borrador(h.aviso)
    }
    else -> GuardadoDeUnaFila.Envio(examenParaEnviar(seccion, form))
}

// ---------- Plan de pagos: cada cuota (RF-21, RF-21b, RF-25) ----------

/** Una cuota mientras se edita: [valor] como lo escribe el médico (coma o punto), [fecha] `null` si falta. */
data class CuotaEnPantalla(
    val cuota: String,
    val valor: String,
    val descripcion: String,
    val extra: String,
    val fecha: LocalDate?,
    val pagado: Boolean,
)

/** Una cuota guardada, con su [valor] en centavos exactos (puede ser un valor viejo de la web, negativo: RF-21b). */
data class DatosDeCuota(
    val cuota: String,
    val valor: Long,
    val descripcion: String,
    val extra: String,
    val fecha: LocalDate?,
    val pagado: Boolean,
)

/** Una fila `odo_plan_pagos`; `null` sin valor en centavos (no se inventa uno). */
fun datosDeCuota(fila: RegistroClinico): DatosDeCuota? {
    val valor = fila.campos[CAMPO_VALOR_CENTAVOS]?.toLongOrNull() ?: return null
    return DatosDeCuota(
        cuota = fila.campos[CAMPO_CUOTA].orEmpty(),
        valor = valor,
        descripcion = fila.campos[CAMPO_DESCRIPCION_CUOTA].orEmpty(),
        extra = fila.campos[CAMPO_EXTRA].orEmpty(),
        fecha = fila.fecha,
        pagado = fila.campos[CAMPO_PAGADO] == "1",
    )
}

/** La cuota guardada como se abre para editar: el valor con dos decimales y coma («-100,50»). */
fun formularioDeCuota(d: DatosDeCuota): CuotaEnPantalla =
    CuotaEnPantalla(d.cuota, montoParaMostrar(d.valor), d.descripcion, d.extra, d.fecha, d.pagado)

/** RF-21: «+» agrega una «Cuota adicional» de [hoy], sin valor y sin pagar, como la web. */
fun cuotaAdicional(hoy: LocalDate): CuotaEnPantalla = CuotaEnPantalla(TextosEscrituraOrtodoncia.CUOTA_ADICIONAL, "", "", "", hoy, false)

private val VALOR_DE_CUOTA = Regex("""(\d{0,$DIGITOS_MONTO})(?:[.,](\d{0,2}))?""")

/** RF-21: hasta 8 enteros y 2 decimales, coma o punto, sin negativos y con algún dígito (la web lo exige). */
private fun valorValido(texto: String): Boolean = texto.trim().let { VALOR_DE_CUOTA.matches(it) && it.any(Char::isDigit) }

/** Caracteres como los cuenta `mb_strlen` (un emoji es uno, aunque ocupe dos unidades UTF-16). */
private fun caracteres(texto: String): Int = texto.count { !it.isLowSurrogate() }

private fun bytes(texto: String): Int = texto.encodeToByteArray().size

/** RF-21b: el médico cambió el texto del valor con el que se abrió la cuota. */
private fun valorTocado(original: DatosDeCuota, editada: CuotaEnPantalla): Boolean = editada.valor != montoParaMostrar(original.valor)

/**
 * RF-21: el primer aviso de [editada], en el orden de los campos de la API, o `null` si vale. Al editar ([original]) solo se
 * validan los campos cambiados, que son los únicos que viajan (RF-25): un valor viejo que el médico no tocó, aunque sea
 * negativo, no se valida (RF-21b).
 */
fun validarCuota(editada: CuotaEnPantalla, original: DatosDeCuota? = null): String? {
    if (original == null || editada.cuota != original.cuota) {
        if (editada.cuota.isBlank()) return TextosEscrituraOrtodoncia.CUOTA_VACIA
        if (caracteres(editada.cuota) > LARGO_MAXIMO_CUOTA) return TextosEscrituraOrtodoncia.CUOTA_LARGA
    }
    if ((original == null || valorTocado(original, editada)) && !valorValido(editada.valor)) return TextosEscrituraOrtodoncia.VALOR_INVALIDO
    if ((original == null || editada.descripcion != original.descripcion) && bytes(editada.descripcion) > BYTES_MAXIMOS_TEXTO) {
        return TextosEscrituraOrtodoncia.DESCRIPCION_LARGA
    }
    if ((original == null || editada.extra != original.extra) && bytes(editada.extra) > BYTES_MAXIMOS_TEXTO) {
        return TextosEscrituraOrtodoncia.EXTRA_LARGO
    }
    if ((original == null || editada.fecha != original.fecha) && editada.fecha == null) return TextosOdontologia.INGRESE_FECHA
    return null
}

private fun valorParaLaWeb(texto: String): String = montoParaLaWeb(centavosDeEntrada(texto))

private fun pagadoParaLaWeb(pagado: Boolean): String = if (pagado) "1" else "0"

/** El alta de una cuota ya validada ([validarCuota]): valor con punto y fecha `aaaa-mm-dd`, como los recibe la API. */
fun camposDeCuotaNueva(c: CuotaEnPantalla): Map<String, String> {
    require(validarCuota(c) == null) { "cuota inválida: ${validarCuota(c)}" }
    return mapOf(
        "cuota" to c.cuota, "valor" to valorParaLaWeb(c.valor), "descripcion" to c.descripcion, "extra" to c.extra,
        "fecha" to c.fecha.toString(), "pagado" to pagadoParaLaWeb(c.pagado),
    )
}

/**
 * RF-25: solo los campos que cambiaron (vacío = nada que enviar), con los nombres y formatos de la API. El valor viaja solo si
 * el médico lo tocó (RF-21b) y queda en otro monto: «1500.5» sobre «1500,50» no es un cambio.
 */
fun camposCambiados(original: DatosDeCuota, editada: CuotaEnPantalla): Map<String, String> = buildMap {
    if (editada.cuota != original.cuota) put("cuota", editada.cuota)
    if (valorTocado(original, editada) && centavosDeEntrada(editada.valor) != original.valor) put("valor", valorParaLaWeb(editada.valor))
    if (editada.descripcion != original.descripcion) put("descripcion", editada.descripcion)
    if (editada.extra != original.extra) put("extra", editada.extra)
    if (editada.fecha != original.fecha) editada.fecha?.let { put("fecha", it.toString()) }
    if (editada.pagado != original.pagado) put("pagado", pagadoParaLaWeb(editada.pagado))
}

// ---------- Plan de pagos: generar cuotas (RF-22, RF-22b, RF-23) ----------

/** RF-22b: una cantidad entera de 0 a 120; vacía vale 0. `null` si no es eso. */
private fun cantidad(texto: String): Int? {
    val t = texto.trim()
    if (t.isEmpty()) return 0
    if (!t.all(Char::isDigit)) return null
    return t.toIntOrNull()?.takeIf { it <= CANTIDAD_MAXIMA_GENERAR }
}

/** RF-22b: el primer aviso de «Generar cuotas» (cantidades, al menos una, valores de las clases con cantidad), o `null`. */
fun validarGenerar(iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String): String? {
    val i = cantidad(iniciales) ?: return TextosEscrituraOrtodoncia.CANTIDAD_INVALIDA
    val m = cantidad(mensuales) ?: return TextosEscrituraOrtodoncia.CANTIDAD_INVALIDA
    if (i + m == 0) return TextosEscrituraOrtodoncia.GENERAR_VACIO
    if (i > 0 && !valorValido(valorIniciales)) return TextosEscrituraOrtodoncia.VALOR_INVALIDO
    if (m > 0 && !valorValido(valorMensuales)) return TextosEscrituraOrtodoncia.VALOR_INVALIDO
    return null
}

/**
 * RF-22: «Cuota inicial 1…N» y «Cuota mensual 1…M» (la numeración arranca en 1 en cada generación, como la web), con el valor
 * con hasta dos decimales sin redondear (DW-108-2), de [hoy] (DW-108-5) y sin pagar. Solo las nuevas: las que ya hay no se
 * tocan (RF-23). Pide [validarGenerar] antes: con algo inválido no genera ninguna.
 */
fun cuotasGeneradas(iniciales: String, valorIniciales: String, mensuales: String, valorMensuales: String, hoy: LocalDate): List<CuotaEnPantalla> {
    val error = validarGenerar(iniciales, valorIniciales, mensuales, valorMensuales)
    require(error == null) { "no se generan cuotas: $error" }
    fun clase(nombre: String, n: Int, valor: String) = (1..n).map {
        CuotaEnPantalla("$nombre $it", montoParaMostrar(centavosDeEntrada(valor)), "", "", hoy, false)
    }
    return clase("Cuota inicial", cantidad(iniciales)!!, valorIniciales) + clase("Cuota mensual", cantidad(mensuales)!!, valorMensuales)
}
