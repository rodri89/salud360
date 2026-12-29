package com.salud360.core.data.pediatria

import com.salud360.core.model.Id
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.FichaAntecedente
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/*
 * Spec 011 (plan §2.2): reglas puras de los antecedentes de pediatría como en la web. Sin Compose ni red. Las claves, los
 * estados y los topes son los del contrato de la API de pediatría (`md/API_SALUD360_PEDIATRIA.md`, en producción):
 * - personales: una lista de ítems, uno por consulta, ordenados por número y, a igual número, por id de la web;
 * - familiares: la ficha vigente del paciente y la propia de la consulta;
 * - campos con el formato de la API: casilla `{estado, detalle}`, internaciones `{estado}`, textos `{texto}`.
 */

/** Estado de una casilla, con el código de la API. Una casilla nunca cargada está «sin cargar» (RF-1). */
enum class EstadoCasilla(val codigo: String) {
    SI("si"), NO("no"), SIN_CARGAR("sin_cargar");

    companion object {
        /** Lo que no sea `si` o `no` (incluido nada) se lee «sin cargar»: nunca se inventa un «no». */
        fun desde(codigo: String?): EstadoCasilla = entries.firstOrNull { it.codigo == codigo } ?: SIN_CARGAR
    }
}

/** Las claves del contrato de la API. */
object CamposPediatria {
    /** Casillas de personales con detalle. */
    val CASILLAS_PERSONALES = listOf("alergias", "qx", "traumatismos", "transfusiones", "otro")

    /** La casilla de internaciones: sin detalle (las internaciones son una lista dentro del ítem). */
    const val INTERNACIONES = "internaciones"

    /** La enfermedad actual de personales: un texto. */
    const val ENFERMEDAD_ACTUAL = "enfermedad_actual"

    /** Casillas de familiares, todas con detalle. */
    val CASILLAS_FAMILIARES = listOf(
        "hta", "dbt", "asma", "alergia", "enf_cv", "muerte_subita", "enf_celiaca", "enf_tiroideas", "enf_neurologicas",
        "convulsion_febril", "enf_psiquiatrica", "enf_oh", "tabaquismo", "otro",
    )

    /** La nota de familiares: un texto. */
    const val NOTA = "nota"

    /** Los campos de texto de una internación (los topes de `internacion.<campo>`). */
    val TEXTOS_INTERNACION = listOf("motivo", "lugar", "duracion", "indicacion_alta")

    /** Si la casilla lleva detalle (la de internaciones no). */
    fun conDetalle(clave: String) = clave != INTERNACIONES
}

// ---------------------------------------------------------------- tres estados (RF-1 a RF-4)

fun estadoDe(ficha: FichaAntecedente, clave: String): EstadoCasilla = EstadoCasilla.desde(ficha.campos[clave]?.estado)

/**
 * El médico elige un estado. Sí o No se guardan así; volver a «sin cargar» guarda «sin cargar», nunca «no» (RF-2). Pasar a
 * No o a «sin cargar» vacía el detalle, como la web (RF-3). La clave queda tocada (se manda con el envío diferido).
 */
fun aplicarEstado(ficha: FichaAntecedente, clave: String, nuevo: EstadoCasilla): FichaAntecedente {
    val actual = ficha.campos[clave]
    val detalle = when {
        !CamposPediatria.conDetalle(clave) -> null
        nuevo == EstadoCasilla.SI -> actual?.detalle.orEmpty()
        else -> ""
    }
    return tocar(ficha, clave, CampoFicha(estado = nuevo.codigo, detalle = detalle))
}

/**
 * El médico escribe (o vacía a propósito, RF-4) el detalle de una casilla. Solo en una casilla en Sí, que es la única que
 * muestra el detalle; en otra no hace nada.
 */
fun aplicarDetalle(ficha: FichaAntecedente, clave: String, detalle: String): FichaAntecedente {
    if (!CamposPediatria.conDetalle(clave) || estadoDe(ficha, clave) != EstadoCasilla.SI) return ficha
    return tocar(ficha, clave, CampoFicha(estado = EstadoCasilla.SI.codigo, detalle = detalle))
}

/** El médico escribe (o vacía a propósito, RF-4) la enfermedad actual o la nota de familiares. */
fun aplicarTexto(ficha: FichaAntecedente, clave: String, texto: String): FichaAntecedente = tocar(ficha, clave, CampoFicha(texto = texto))

private fun tocar(ficha: FichaAntecedente, clave: String, campo: CampoFicha) =
    ficha.copy(campos = ficha.campos + (clave to campo), tocados = ficha.tocados + clave)

// ---------------------------------------------------------------- lista de ítems (RF-18, RF-19, RF-21, D4, D14)

/** Id de la web como número, para ordenar como la web los creó («9» antes que «10»). */
private fun FichaAntecedente.idDeLaWeb(): Long = remotoId.toLongOrNull() ?: Long.MAX_VALUE

/**
 * Orden de la lista (RF-21, D4): por número y, a igual número (en 0 o repetidos), por el orden en que la web los creó (su
 * id); el ítem sin enviar va último.
 */
fun ordenar(items: List<FichaAntecedente>): List<FichaAntecedente> =
    items.sortedWith(compareBy<FichaAntecedente>({ it.remotoId.isEmpty() }, { it.numero }, { it.idDeLaWeb() }, { it.id }))

/** «Todos»: del más nuevo al más viejo (RF-18). */
fun ordenTodos(items: List<FichaAntecedente>): List<FichaAntecedente> = ordenar(items).reversed()

/** Si el ítem es de esta consulta: por la consulta del dispositivo o por su id en la web. */
fun esDeLaConsulta(item: FichaAntecedente, consultaId: Id?, consultaRemota: String): Boolean =
    (consultaId != null && item.consultaId == consultaId) || (consultaRemota.isNotEmpty() && item.consultaRemota == consultaRemota)

/** El ítem de esta consulta, si tiene (cada consulta tiene como máximo uno, RF-27). */
fun itemDeLaConsulta(items: List<FichaAntecedente>, consultaId: Id?, consultaRemota: String): FichaAntecedente? =
    items.firstOrNull { esDeLaConsulta(it, consultaId, consultaRemota) }

/**
 * El ítem que abre «Uno por vez» (RF-19): el de la consulta (también en una consulta pasada, como la web); si no tiene, el
 * último de la lista ordenada.
 */
fun itemInicial(ordenados: List<FichaAntecedente>, consultaId: Id?, consultaRemota: String): FichaAntecedente? =
    itemDeLaConsulta(ordenados, consultaId, consultaRemota) ?: ordenados.lastOrNull()

/** Dónde está el ítem a la vista sobre el total («3/8», D14) y si se puede ir al anterior o al siguiente (RF-18). */
data class Posicion(val numero: Int, val total: Int, val hayAnterior: Boolean, val haySiguiente: Boolean) {
    val texto: String get() = "$numero/$total"
}

fun posicion(ordenados: List<FichaAntecedente>, actual: FichaAntecedente): Posicion {
    val i = ordenados.indexOfFirst { it.id == actual.id }.coerceAtLeast(0)
    return Posicion(i + 1, ordenados.size, hayAnterior = i > 0, haySiguiente = i < ordenados.lastIndex)
}

/** «Ítem N», marcado si el número es provisorio (D3), y con la fecha de la consulta en «Todos» (RF-18). */
fun etiquetaDeItem(item: FichaAntecedente, conFecha: Boolean = false): String {
    val base = when {
        item.numero <= 0 -> "Ítem sin número"
        item.provisorio -> "Ítem ${item.numero} (provisorio)"
        else -> "Ítem ${item.numero}"
    }
    val fecha = item.fecha?.takeIf { conFecha }?.let { f ->
        "${f.day.toString().padStart(2, '0')}/${f.month.number.toString().padStart(2, '0')}/${f.year}"
    }
    return if (fecha == null) base else "$base · $fecha"
}

// ---------------------------------------------------------------- «Nuevo ítem» y edición (RF-23, RF-25 a RF-28, D3, D11)

/**
 * El número provisorio del ítem nuevo (D3): como el «Nuevo» de la web, los ítems de otras consultas que muestra la lectura
 * (los de consultas cerradas) más 1. La web devuelve el definitivo al recibir el primer dato (RF-29, RF-30).
 */
fun numeroProvisorio(items: List<FichaAntecedente>, consultaId: Id?, consultaRemota: String): Int =
    items.count { !esDeLaConsulta(it, consultaId, consultaRemota) } + 1

/** «Nuevo ítem» se ofrece solo en una consulta abierta que se envía y que todavía no tiene ítem, ni local ni de la web (RF-25, RF-27). */
fun muestraNuevoItem(items: List<FichaAntecedente>, consultaId: Id?, consultaRemota: String, abierta: Boolean, seEnvia: Boolean): Boolean =
    abierta && seEnvia && itemDeLaConsulta(items, consultaId, consultaRemota) == null

/** El ítem que crea «Nuevo ítem» (RF-26): vacío (todo «sin cargar», sin copiar ítems anteriores), de la app, con número provisorio. */
fun nuevoItem(
    id: Id, pacienteId: Id, especialidad: String, consultaId: Id, consultaRemota: String, numero: Int, fecha: LocalDate?,
) = FichaAntecedente(
    id = id, pacienteId = pacienteId, especialidad = especialidad, categoria = FichaAntecedente.PERSONALES, consultaId = consultaId,
    consultaRemota = consultaRemota, numero = numero, provisorio = true, fecha = fecha, origen = FichaAntecedente.ORIGEN_APP,
)

/**
 * Solo se edita el ítem creado en la app para esta consulta, mientras esté abierta y se envíe (RF-28, D11). Los de otras
 * consultas y el de la consulta abierta creado en la web, solo para leer (RF-23).
 */
fun puedeEditarItem(item: FichaAntecedente, consultaId: Id?, consultaRemota: String, abierta: Boolean, seEnvia: Boolean): Boolean =
    abierta && seEnvia && item.origen == FichaAntecedente.ORIGEN_APP && esDeLaConsulta(item, consultaId, consultaRemota)

// ---------------------------------------------------------------- ítem vacío (RF-33, RF-34, D2)

/** Sin ningún dato: ninguna casilla en Sí o No y ningún detalle ni texto escrito (aunque se haya tocado y vuelto atrás). */
fun estaVacio(ficha: FichaAntecedente): Boolean = ficha.campos.values.none { c ->
    EstadoCasilla.desde(c.estado) != EstadoCasilla.SIN_CARGAR || !c.detalle.isNullOrEmpty() || !c.texto.isNullOrEmpty()
}

/**
 * El ítem creado con «Nuevo ítem» que sigue vacío y nunca se envió se descarta cuando su consulta se cierra o deja de
 * enviarse; mientras siga abierta y se envíe, se conserva (RF-33, RF-34, D2).
 */
fun descartarItemVacio(item: FichaAntecedente, abierta: Boolean, seEnvia: Boolean): Boolean =
    item.origen == FichaAntecedente.ORIGEN_APP && item.remotoId.isEmpty() && estaVacio(item) && !(abierta && seEnvia)

// ---------------------------------------------------------------- familiares (RF-9, RF-12, RF-13, D12)

const val AVISO_FICHA_NO_VIGENTE =
    "Esta consulta tiene una ficha de antecedentes familiares más vieja que la que muestra la web: los cambios no se verían en la web"

/** La ficha de familiares que se muestra y si la propia de la consulta no es la vigente (RF-12). */
data class VistaFamiliares(val ficha: FichaAntecedente?, val propiaNoVigente: Boolean)

/**
 * Qué ficha de familiares se muestra (RF-9, RF-12, D12):
 * - la propia de la consulta si es la vigente (mismo id en la web) o si la creó la app (la copia de la vigente con lo que
 *   cambió el médico, enviada o no);
 * - la vigente si la propia es de la web y es otra ficha (más vieja): familiares queda solo para leer con el aviso;
 * - la vigente si no hay propia.
 * [laWebDijoNoVigente]: la web respondió `vigente: false` al guardar en la propia (RF-13).
 */
fun fichaFamiliaresAMostrar(vigente: FichaAntecedente?, propia: FichaAntecedente?, laWebDijoNoVigente: Boolean = false): VistaFamiliares {
    if (propia == null) return VistaFamiliares(vigente, propiaNoVigente = false)
    val esLaVigente = vigente == null || (propia.remotoId.isNotEmpty() && propia.remotoId == vigente.remotoId)
    val noVigente = vigente != null && (laWebDijoNoVigente || (!esLaVigente && propia.origen == FichaAntecedente.ORIGEN_WEB))
    return if (noVigente) VistaFamiliares(vigente, propiaNoVigente = true) else VistaFamiliares(propia, propiaNoVigente = false)
}

/** Familiares se edita solo en una consulta abierta que se envía y cuya propia no quedó atrás de la vigente (RF-12). */
fun familiaresSoloLectura(vista: VistaFamiliares, abierta: Boolean, seEnvia: Boolean): Boolean = !abierta || !seEnvia || vista.propiaNoVigente

// ---------------------------------------------------------------- topes (RF-8, D8)

/** Tope en caracteres de una columna `text` utf8mb4 (65535 bytes / 4): el que se usa si la web no informa otro. */
const val TOPE_POR_DEFECTO = 16383

/** Categoría de los topes de las internaciones (`internacion.<campo>`). */
const val CATEGORIA_INTERNACION = "internacion"

/** La clave con la que la lectura informa el tope de un texto (`personales.alergias.detalle`, `familiares.nota`, `internacion.motivo`). */
fun claveDeTope(categoria: String, campo: String): String = when {
    categoria == CATEGORIA_INTERNACION -> "$CATEGORIA_INTERNACION.$campo"
    campo == CamposPediatria.ENFERMEDAD_ACTUAL || campo == CamposPediatria.NOTA -> "$categoria.$campo"
    else -> "$categoria.$campo.detalle"
}

/** El tope informado por la web para esa clave; sin él (o si no es válido), [TOPE_POR_DEFECTO]. */
fun topeDe(clave: String, topes: Map<String, Int>): Int = topes[clave]?.takeIf { it > 0 } ?: TOPE_POR_DEFECTO

/** Caracteres Unicode (code points), como cuenta la API: un emoji fuera del plano básico es uno. */
fun caracteres(texto: String): Int {
    var n = 0
    var i = 0
    while (i < texto.length) {
        i += if (texto[i].isHighSurrogate() && i + 1 < texto.length && texto[i + 1].isLowSurrogate()) 2 else 1
        n++
    }
    return n
}

/** Cuántos caracteres quedan, desde el 80 % del tope (redondeado para arriba); null antes (RF-8). Nunca negativo. */
fun quedanCaracteres(texto: String, tope: Int): Int? {
    val usados = caracteres(texto)
    val desde = (tope * 4 + 4) / 5
    return if (usados < desde) null else (tope - usados).coerceAtLeast(0)
}

/**
 * Lo que queda en el campo después de escribir o pegar (RF-8): el texto nuevo si entra en el tope o si achica lo que había;
 * si no, el anterior. Nunca recorta: lo que no entra no se acepta.
 */
fun aceptarTexto(anterior: String, nuevo: String, tope: Int): String {
    val n = caracteres(nuevo)
    return if (n <= tope || n < caracteres(anterior)) nuevo else anterior
}

// ---------------------------------------------------------------- lectura de un servidor viejo y etiquetas (T12)

/**
 * Los campos de una consulta en el formato viejo de `secciones.antecedentes_*` ("<tilde>|<detalle>"), tal como vinieron, para
 * mostrarlos con un servidor viejo (RF-56): "1" Sí, "0" No, otra cosa «sin cargar»; la enfermedad actual y la nota, su texto.
 * Lo que no es del contrato se ignora.
 */
fun camposDesdeFormatoViejo(categoria: String, valores: Map<String, String>): Map<String, CampoFicha> = buildMap {
    val casillas = if (categoria == FichaAntecedente.PERSONALES) CamposPediatria.CASILLAS_PERSONALES else CamposPediatria.CASILLAS_FAMILIARES
    val texto = if (categoria == FichaAntecedente.PERSONALES) CamposPediatria.ENFERMEDAD_ACTUAL else CamposPediatria.NOTA
    for ((clave, valor) in valores) {
        val partes = valor.split("|", limit = 2)
        val detalle = partes.getOrElse(1) { "" }
        when (clave) {
            texto -> put(clave, CampoFicha(texto = detalle))
            in casillas -> put(clave, CampoFicha(
                estado = when (partes[0]) { "1" -> EstadoCasilla.SI; "0" -> EstadoCasilla.NO; else -> EstadoCasilla.SIN_CARGAR }.codigo,
                detalle = detalle,
            ))
        }
    }
}

private val ETIQUETAS_PERSONALES = mapOf(
    "enfermedad_actual" to "Enfermedad actual", "alergias" to "Alergias", "qx" to "Cirugías (Qx)", "traumatismos" to "Traumatismos",
    "transfusiones" to "Transfusiones", "internaciones" to "Internaciones", "otro" to "Otro",
)
private val ETIQUETAS_FAMILIARES = mapOf(
    "hta" to "HTA", "dbt" to "DBT", "asma" to "Asma", "alergia" to "Alergia", "enf_cv" to "Enf. cardiovascular",
    "muerte_subita" to "Muerte súbita", "enf_celiaca" to "Enf. celíaca", "enf_tiroideas" to "Enf. tiroideas",
    "enf_neurologicas" to "Enf. neurológicas", "convulsion_febril" to "Convulsión febril", "enf_psiquiatrica" to "Enf. psiquiátrica",
    "enf_oh" to "Enf. O-H", "tabaquismo" to "Tabaquismo", "otro" to "Otro", "nota" to "Nota",
)

/** El nombre visible de un campo (los de la definición de pediatría), para los avisos; si no se conoce, la clave. */
fun etiquetaDeCampo(categoria: String, clave: String): String =
    (if (categoria == FichaAntecedente.PERSONALES) ETIQUETAS_PERSONALES else ETIQUETAS_FAMILIARES)[clave] ?: clave
