package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.model.Id
import com.salud360.core.model.especialidad.CatalogoHc
import kotlinx.datetime.LocalDate

// Los envíos de secciones que el médico no ve (spec 107, RF-20 a RF-25, RF-33): fuera de su perfil u ocultas para sí. Siguen
// saliendo como la 104 y se cuentan en la cabecera; los rechazados o en conflicto se listan al tocar el contador, sin mostrar la
// sección, para resolverlos con las acciones de la 104. Puro: lo usa la cabecera de la consulta de odontología.

/**
 * La sección del catálogo (ids `odo_*`, los de la preferencia de ocultas, RF-44) donde la 104 muestra el estado de un envío.
 * El completado de la ficha va con la alerta (104, RF-75b). El alta de la consulta y la de la ficha no son de ninguna: se
 * resuelven desde lo que cuelga de ellas (104, RF-16, RF-77).
 */
fun seccionDelEnvio(accion: AccionOdontologia): String? = when (accion) {
    AccionOdontologia.ALERTA, AccionOdontologia.COMPLETAR_FICHA -> "odo_alerta_medica"
    AccionOdontologia.ODONTOGRAMA -> "odo_odontograma"
    AccionOdontologia.PLAN_ALTA, AccionOdontologia.PLAN_FECHA, AccionOdontologia.PLAN_COMPLETADO, AccionOdontologia.PLAN_TEXTO,
    AccionOdontologia.PLAN_BAJA -> "odo_plan_tratamiento"
    AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA -> "odo_trabajo_realizado"
    AccionOdontologia.RADIOGRAFIA_ALTA, AccionOdontologia.RADIOGRAFIA_BAJA -> "odo_radiografias"
    AccionOdontologia.CONSULTA_ALTA, AccionOdontologia.FICHA -> null
    // Spec 108.
    AccionOdontologia.HISTORIA_MEDICA -> TIPO_HISTORIA_MEDICA
    AccionOdontologia.EXAMEN_CLINICO -> TIPO_EXAMEN_CLINICO
    AccionOdontologia.EXAMEN_INTRABUCAL -> TIPO_EXAMEN_INTRABUCAL
    AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTAS_GENERAR, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA -> TIPO_CUOTA
}

private fun EstadoEnvioOdontologia.peso(): Int = when (this) {
    is EstadoEnvioOdontologia.Conflicto -> 2
    is EstadoEnvioOdontologia.Rechazado -> 1
    else -> 0
}

/**
 * RF-20, RF-21, RF-24: los envíos rechazados o en conflicto que no se resuelven desde ninguna sección a la vista ([visibles]: ids
 * del catálogo). Lo pendiente, enviándose, en espera o descartado no entra (solo se cuenta). Uno por dato (las acciones de la 104
 * van por dato, [clavesDeLaAccion]): el de su estado más importante, en el orden de su primer envío. El alta de la consulta entra
 * si nada de lo que cuelga de ella se ve; la de la ficha, si nada de sus consultas se ve.
 */
fun enviosParaElContador(envios: List<EnvioOdontologia>, visibles: Set<String>): List<EnvioOdontologia> {
    val vigentes = envios.filter { it.estado != EstadoEnvioOdontologia.Descartado }
    fun seVeAlgoDe(consultas: Set<Id>): Boolean =
        vigentes.any { it.consultaId in consultas && seccionDelEnvio(it.accion)?.let { s -> s in visibles } == true }

    fun noSeVe(e: EnvioOdontologia): Boolean = when (e.accion) {
        AccionOdontologia.CONSULTA_ALTA -> !seVeAlgoDe(setOf(e.datoId))
        AccionOdontologia.FICHA -> !seVeAlgoDe(
            envios.filter { it.accion == AccionOdontologia.CONSULTA_ALTA && it.datos[DATO_FICHA] == e.clave }.map { it.datoId }.toSet(),
        )
        else -> seccionDelEnvio(e.accion) !in visibles
    }
    return envios.sortedBy { it.orden }
        .filter { it.estado.peso() > 0 && noSeVe(it) }
        .groupBy { it.datoId }.values
        .map { delDato -> delDato.maxBy { it.estado.peso() } to delDato.first().orden }
        .sortedBy { it.second }.map { it.first }
}

/** El dato de la pantalla al que se refiere un envío, para describirlo (RF-22); quien arma la lista lo busca en el dispositivo. */
sealed interface DatoDelEnvio {
    data class FilaDelPlan(val fecha: LocalDate, val texto: String) : DatoDelEnvio

    /** [debe] y [haber] en centavos, como las filas de la web. */
    data class FilaDelTrabajo(val fecha: LocalDate, val texto: String, val debe: Long, val haber: Long) : DatoDelEnvio

    data class Radiografia(val titulo: String, val nombreArchivo: String) : DatoDelEnvio

    data class Consulta(val fecha: LocalDate) : DatoDelEnvio

    /** Spec 108: una cuota del plan de pagos; [valor] en centavos, null si la fila no lo tiene (no se inventa uno). */
    data class Cuota(val fecha: LocalDate?, val texto: String, val valor: Long?) : DatoDelEnvio
}

private fun fechaDeLosDatos(texto: String?): String? =
    texto?.let { runCatching { fechaParaMostrar(LocalDate.parse(it.trim())) }.getOrNull() }

private fun montoDeLosDatos(texto: String?): String? = centavosDeLaWeb(texto)?.let(::montoParaMostrar)

private fun unir(vararg partes: String?): String = partes.filterNot { it.isNullOrBlank() }.joinToString(" · ")

/**
 * RF-22: el dato de un envío de la lista. Alerta y odontograma por su nombre; radiografía por su título o, sin título, el nombre
 * del archivo; fila del plan por su fecha (dd/mm/aaaa) y su texto; fila del trabajo, además, debe y haber; alta de consulta o de
 * ficha, «Consulta del <fecha>» o «Ficha del paciente». Spec 108 (RF-33): historia médica y exámenes por su nombre; cuota por su
 * fecha, su texto y su valor; «Generar cuotas», «N cuotas» y sus fechas. Con la [fila] del dispositivo; sin ella, con lo que lleva
 * el envío.
 */
fun descripcionDelEnvio(envio: EnvioOdontologia, fila: DatoDelEnvio?): String {
    val d = envio.datos
    return when (envio.accion) {
        AccionOdontologia.ALERTA -> "Alerta médica"
        AccionOdontologia.ODONTOGRAMA -> TextosOdontologia.ODONTOGRAMA
        AccionOdontologia.FICHA, AccionOdontologia.COMPLETAR_FICHA -> "Ficha del paciente"
        AccionOdontologia.CONSULTA_ALTA -> (fila as? DatoDelEnvio.Consulta)?.let { "Consulta del ${fechaParaMostrar(it.fecha)}" } ?: "Consulta"
        AccionOdontologia.RADIOGRAFIA_ALTA, AccionOdontologia.RADIOGRAFIA_BAJA -> {
            val r = fila as? DatoDelEnvio.Radiografia
            listOf(r?.titulo, d["titulo"], r?.nombreArchivo, d["nombre"]).firstOrNull { !it.isNullOrBlank() }?.trim()
                ?: TextosOdontologia.RADIOGRAFIA
        }
        AccionOdontologia.PLAN_ALTA, AccionOdontologia.PLAN_FECHA, AccionOdontologia.PLAN_COMPLETADO, AccionOdontologia.PLAN_TEXTO,
        AccionOdontologia.PLAN_BAJA -> {
            val p = fila as? DatoDelEnvio.FilaDelPlan
            unir(p?.fecha?.let(::fechaParaMostrar) ?: fechaDeLosDatos(d["fecha"]), p?.texto ?: d["trabajo_realizar"])
                .ifEmpty { TextosOdontologia.PLAN_TRATAMIENTO }
        }
        AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA -> {
            val t = fila as? DatoDelEnvio.FilaDelTrabajo
            unir(
                t?.fecha?.let(::fechaParaMostrar) ?: fechaDeLosDatos(d["fecha"]),
                t?.texto ?: d["trabajo_realizado"],
                (t?.debe?.let(::montoParaMostrar) ?: montoDeLosDatos(d["debe"]))?.let { "${TextosOdontologia.DEBE} $it" },
                (t?.haber?.let(::montoParaMostrar) ?: montoDeLosDatos(d["haber"]))?.let { "${TextosOdontologia.HABER} $it" },
            ).ifEmpty { TextosOdontologia.TRABAJO_REALIZADO }
        }
        // Spec 108 (RF-33): las secciones de una fila por su nombre; cada cuota por su fecha, su texto y su valor.
        AccionOdontologia.HISTORIA_MEDICA -> TextosOrtodoncia.HISTORIA_MEDICA
        AccionOdontologia.EXAMEN_CLINICO -> TextosOrtodoncia.EXAMEN_CLINICO
        AccionOdontologia.EXAMEN_INTRABUCAL -> TextosOrtodoncia.EXAMEN_INTRABUCAL
        AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA -> {
            val c = fila as? DatoDelEnvio.Cuota
            unir(
                c?.fecha?.let(::fechaParaMostrar) ?: fechaDeLosDatos(d["fecha"]),
                c?.texto ?: d["cuota"],
                (c?.valor?.let(::montoParaMostrar) ?: montoDeLosDatos(d["valor"]))?.let { "$VALOR_DE_LA_CUOTA $it" },
            ).ifEmpty { TextosOrtodoncia.PLAN_DE_PAGOS }
        }
        AccionOdontologia.CUOTAS_GENERAR -> descripcionDelGenerar(envio)
    }
}

private const val VALOR_DE_LA_CUOTA = "Valor"

/** Spec 108 (RF-33): un «Generar cuotas» es un solo envío: «N cuotas» y sus fechas (la primera y la última, si son distintas). */
private fun descripcionDelGenerar(envio: EnvioOdontologia): String {
    val cuotas = cuotasDelEnvio(envio)
    if (cuotas.isEmpty()) return TextosOrtodoncia.PLAN_DE_PAGOS
    val cantidad = if (cuotas.size == 1) "1 cuota" else "${cuotas.size} cuotas"
    val fechas = cuotas.mapNotNull { c -> c.campos["fecha"]?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() } }
    val desde = fechas.minOrNull()
    val hasta = fechas.maxOrNull()
    val cuando = when {
        desde == null || hasta == null -> null
        desde == hasta -> fechaParaMostrar(desde)
        else -> "del ${fechaParaMostrar(desde)} al ${fechaParaMostrar(hasta)}"
    }
    return unir(cantidad, cuando)
}

/**
 * Un elemento de la lista del contador (RF-21): [seccion] es el nombre por defecto de la sección en el catálogo (null en el alta
 * de una consulta o de la ficha), [dato] la descripción de RF-22, [motivo] el texto del estado de la 104 y [acciones] las de la
 * 104 para ese estado. Las acciones van al dato [datoId] con [clavesDeLaAccion], como desde su fila.
 */
data class EnvioQueNoSeVe(
    val datoId: Id,
    val seccion: String?,
    val dato: String,
    val estado: EstadoEnvioOdontologia,
    val motivo: String,
    val acciones: List<AccionDeEnvio>,
)

/**
 * La lista del contador de la consulta (RF-21, RF-33). Las secciones que se ven son las del perfil menos las [ocultas]
 * ([seccionesVisiblesDelPerfil]); sin perfil o sin la configuración, ninguna: todo entra. Vacía en la vista sin consulta (RF-25)
 * y con una definición que no se arma por perfil (sin URL de odontología, como hoy). [datoDe] busca el dato de cada envío.
 */
fun listaDelContador(
    envios: List<EnvioOdontologia>,
    resuelta: DefinicionResuelta?,
    ocultas: Set<String>,
    catalogo: CatalogoHc,
    enVistaSinConsulta: Boolean = false,
    datoDe: (EnvioOdontologia) -> DatoDelEnvio?,
): List<EnvioQueNoSeVe> {
    if (enVistaSinConsulta || resuelta == null || !resuelta.porPerfil) return emptyList()
    val visibles = seccionesVisiblesDelPerfil(resuelta, ocultas).map { it.id }.toSet()
    return enviosParaElContador(envios, visibles).map { e ->
        EnvioQueNoSeVe(
            datoId = e.datoId,
            seccion = seccionDelEnvio(e.accion)?.let { catalogo.seccion(it)?.def?.titulo },
            dato = descripcionDelEnvio(e, datoDe(e)),
            estado = e.estado,
            motivo = textoDelEstado(e.estado),
            acciones = accionesDeEnvio(e.estado),
        )
    }
}

/** RF-24: tocar el contador abre la lista solo si tiene algo (si no, como hoy); la lista que queda vacía se cierra. */
fun abreLaListaDelContador(lista: List<EnvioQueNoSeVe>): Boolean = lista.isNotEmpty()
