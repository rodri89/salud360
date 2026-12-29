package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.model.Id
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.datetime.LocalDate

// Lo que muestran las secciones nuevas de ortodoncia (spec 105, T5). Puro: la pantalla (T8) recibe lo ya traído de la ficha
// vinculada (`LecturaOrtodoncia.kt`), si llegó alguna vez el bloque y las marcas «Ya no figura en la web», y no decide nada.

/** Los textos de las secciones nuevas, los de la spec (Contexto y objetivo), en el orden de la web. */
object TextosOrtodoncia {
    /** Los nombres por defecto de las secciones (los del catálogo de la 106); en la consulta mandan los del perfil. */
    const val HISTORIA_MEDICA = "Historia médica"
    const val EXAMEN_CLINICO = "Examen clínico"
    const val EXAMEN_INTRABUCAL = "Examen intrabucal"
    const val PLAN_DE_PAGOS = "Plan de pagos"

    const val HA_SUFRIDO = "El paciente ha sufrido alguna vez:"
    const val TRATAMIENTO_MEDICO = "El paciente ha estado en tratamiento médico durante los 2 últimos años:"
    const val MEDICACION_ACTUAL = "Medicación actual"
    const val SI = "SI"
    const val NO = "NO"

    /** El subtítulo del examen clínico en la web. */
    const val EXAMEN_EXTRABUCAL = "Examen extrabucal"

    val COLUMNAS_PLAN_DE_PAGOS = listOf("Cuota", "Valor", "Descripción", "Extra", "Fecha", "Pagado")

    /** RF-36. */
    const val SIN_DATOS_EN_LA_WEB = "Sin datos cargados en la web"

    /** RF-36b. */
    const val LA_WEB_TODAVIA_NO_LA_ENVIA = "La web de odontología todavía no envía esta sección"
}

// ---------- Historia médica (RF-32, RF-32b) ----------

enum class RespuestaTratamiento { SI, NO, NINGUNA }

/** RF-32b: «SI» solo con `si` exacto y «NO» solo con `no` exacto, como la web; cualquier otro valor no marca ninguna. */
fun respuestaTratamiento(valor: String?): RespuestaTratamiento = when (valor) {
    "si" -> RespuestaTratamiento.SI
    "no" -> RespuestaTratamiento.NO
    else -> RespuestaTratamiento.NINGUNA
}

data class OpcionDeCasilla(val campo: String, val texto: String)

/** Las ocho afecciones, en el orden de la web ([CASILLAS_HISTORIA_MEDICA]). */
val AFECCIONES_HISTORIA_MEDICA: List<OpcionDeCasilla> = CASILLAS_HISTORIA_MEDICA.zip(
    listOf(
        "Enfermedades sanguíneas", "Problemas endócrinos", "Accidentes faciales", "Trastornos óseos", "Herpes", "Hepatitis",
        "Fiebre reumática", "Traumatismos dentarios",
    ),
    ::OpcionDeCasilla,
)

data class CasillaParaMostrar(val texto: String, val marcada: Boolean)

data class HistoriaMedicaParaMostrar(val afecciones: List<CasillaParaMostrar>, val tratamiento: RespuestaTratamiento, val medicacion: String)

/** Una casilla que no vino se ve sin marcar, como en la web (no se guarda un «0» inventado: `LecturaOrtodoncia.kt`). */
private fun marcada(campos: Map<String, String>, campo: String): Boolean = campos[campo] == "1"

fun historiaMedicaParaMostrar(campos: Map<String, String>): HistoriaMedicaParaMostrar = HistoriaMedicaParaMostrar(
    afecciones = AFECCIONES_HISTORIA_MEDICA.map { CasillaParaMostrar(it.texto, marcada(campos, it.campo)) },
    tratamiento = respuestaTratamiento(campos[CAMPO_TRATAMIENTO_MEDICO]),
    medicacion = campos[CAMPO_MEDICACION].orEmpty(),
)

// ---------- Exámenes (RF-33) ----------

/** Un grupo de casillas; [subtitulo] para los laterales del examen intrabucal (Canina y Molar). */
data class GrupoDeCasillas(val titulo: String, val opciones: List<OpcionDeCasilla>, val subtitulo: String? = null)

private fun grupo(titulo: String, vararg opciones: Pair<String, String>, subtitulo: String? = null) =
    GrupoDeCasillas(titulo, opciones.map { (campo, texto) -> OpcionDeCasilla(campo, texto) }, subtitulo)

/** El examen clínico: las casillas de [CASILLAS_EXAMEN_CLINICO], en grupos y en el orden de la web. */
val GRUPOS_EXAMEN_CLINICO: List<GrupoDeCasillas> = listOf(
    grupo("Estructura facial", "estructura_simetrica" to "Simétrica", "estructura_asimetrica" to "Asimétrica"),
    grupo("Tercio inferior", "tercio_normal" to "Normal", "tercio_aumentado" to "Aumentado", "tercio_disminuido" to "Disminuido"),
    grupo("Competencia labial", "labial_normal" to "Normal", "labial_no_cierra" to "No cierra", "labial_tension" to "Con tensión"),
    grupo("Línea media facial", "linea_coincide" to "Coincide", "linea_no_coincide" to "No coincide"),
    grupo("Sonrisa gingival", "sonrisa_no" to "No", "sonrisa_si" to "Sí"),
    grupo("Perfil", "perfil_concavo" to "Cóncavo", "perfil_convexo" to "Convexo", "perfil_recto" to "Recto"),
    grupo("Surco mentolabial", "mentolabial_normal" to "Normal", "mentolabial_pronunciado" to "Pronunciado", "mentolabial_no_existe" to "No existe"),
    grupo("Surco nasolabial", "nasolabial_normal" to "Normal", "nasolabial_pronunciado" to "Pronunciado", "nasolabial_no_existe" to "No existe"),
    grupo("Nariz", "nariz_normal" to "Normal", "nariz_grande" to "Grande", "nariz_pequena" to "Pequeña"),
)

private fun clases(prefijo: String, titulo: String, subtitulo: String) =
    grupo(titulo, "${prefijo}_case1" to "Case I", "${prefijo}_case2" to "Case II", "${prefijo}_case3" to "Case III", subtitulo = subtitulo)

/** El examen intrabucal: las casillas de [CASILLAS_EXAMEN_INTRABUCAL], en grupos y en el orden de la web. */
val GRUPOS_EXAMEN_INTRABUCAL: List<GrupoDeCasillas> = listOf(
    grupo("Encías", "encias_normal" to "Normal", "encias_hipertrofica" to "Hipertrófica", "encias_edematosa" to "Edematosa"),
    grupo("Higiene oral", "higiene_buena" to "Buena", "higiene_regular" to "Regular", "higiene_deficiente" to "Deficiente"),
    grupo("Líneas medias dentarias", "lineas_medias_coinciden" to "Coinciden", "lineas_medias_no_coinciden" to "No coinciden"),
    grupo("Overjet", "overjet_normal" to "Normal", "overjet_aumentado" to "Aumentado", "overjet_disminuido" to "Disminuido"),
    grupo("Overbite", "overbite_normal" to "Normal", "overbite_aumentado" to "Aumentado", "overbite_disminuido" to "Disminuido"),
    clases("ld_canina", "Lateral derecho", "Canina"),
    clases("ld_molar", "Lateral derecho", "Molar"),
    clases("li_canina", "Lateral izquierdo", "Canina"),
    clases("li_molar", "Lateral izquierdo", "Molar"),
    grupo("Mordida", "mordida_abierta" to "Abierta", "mordida_cruzada_ant" to "Cruzada ant.", "mordida_cruzada_post" to "Cruzada post."),
)

data class GrupoParaMostrar(val titulo: String, val subtitulo: String?, val casillas: List<CasillaParaMostrar>)

/** Cada casilla tal como vino, también si son contradictorias o todas sin marcar (no se corrige nada). */
fun examenParaMostrar(campos: Map<String, String>, grupos: List<GrupoDeCasillas>): List<GrupoParaMostrar> =
    grupos.map { g -> GrupoParaMostrar(g.titulo, g.subtitulo, g.opciones.map { CasillaParaMostrar(it.texto, marcada(campos, it.campo)) }) }

// ---------- Plan de pagos (RF-34, RF-35) ----------

/**
 * RF-34 (DW-105-2): por fecha de la más vieja a la más nueva y, a igual fecha, por id de la web. Las que no tienen fecha van
 * primero, como las ordena la API (`HistoriaReglas::ortodoncia`).
 */
fun cuotasOrdenadas(cuotas: List<RegistroClinico>): List<RegistroClinico> =
    cuotas.sortedWith(compareBy<RegistroClinico, LocalDate?>(nullsFirst()) { it.fecha }.thenBy { it.campos[CAMPO_ALTA_CUOTA]?.toLongOrNull() ?: remotoIdDeLaWeb(it.id) })

/** RF-35: dos decimales, coma decimal y signo, como los montos de la 102; sin centavos (no debería pasar), lo de la web tal cual. */
fun valorDeCuota(campos: Map<String, String>): String =
    campos[CAMPO_VALOR_CENTAVOS]?.toLongOrNull()?.let(::montoParaMostrar) ?: campos[CAMPO_VALOR_WEB].orEmpty()

data class CuotaParaMostrar(
    val id: Id,
    val cuota: String,
    val valor: String,
    val descripcion: String,
    val extra: String,
    /** dd/mm/aaaa, o vacía si la web no la tiene. */
    val fecha: String,
    val pagado: Boolean,
    /** RF-38: la cuota dejó de venir en un bloque completo y correcto. */
    val yaNoFigura: Boolean,
)

fun planDePagosParaMostrar(cuotas: List<RegistroClinico>, ausencias: AusenciasOdontologia): List<CuotaParaMostrar> =
    cuotasOrdenadas(cuotas).map { c ->
        CuotaParaMostrar(
            id = c.id,
            cuota = c.campos[CAMPO_CUOTA].orEmpty(),
            valor = valorDeCuota(c.campos),
            descripcion = c.campos[CAMPO_DESCRIPCION_CUOTA].orEmpty(),
            extra = c.campos[CAMPO_EXTRA].orEmpty(),
            fecha = c.fecha?.let(::fechaParaMostrar).orEmpty(),
            pagado = c.campos[CAMPO_PAGADO] == "1",
            yaNoFigura = ausencias.fila(c.id),
        )
    }

// ---------- Qué muestra cada tarjeta (RF-36, RF-36b, RF-38b, RF-40) ----------

sealed interface EstadoDeTarjetaOrtodoncia {
    /** Lo último traído; [yaNoFigura] marca la tarjeta entera (RF-38b; en el plan de pagos la marca va por cuota). */
    data class ConDatos(val yaNoFigura: Boolean) : EstadoDeTarjetaOrtodoncia

    /** RF-36: el bloque llegó con la sección «sin cargar» y nunca hubo datos. */
    data object SinDatosEnLaWeb : EstadoDeTarjetaOrtodoncia

    /** RF-36b: el bloque nunca llegó (servidor viejo) y no hay nada traído. */
    data object LaWebTodaviaNoLaEnvia : EstadoDeTarjetaOrtodoncia
}

/**
 * Una sección de una sola fila (Historia médica, Examen clínico o Examen intrabucal): con [fila], lo último traído (aunque
 * el bloque no llegue o la lectura falle, RF-40); sin ella, el aviso según [llegoElBloque] para la ficha vinculada.
 */
fun estadoDeLaTarjeta(fila: RegistroClinico?, llegoElBloque: Boolean, ausencias: AusenciasOdontologia): EstadoDeTarjetaOrtodoncia =
    when {
        fila != null -> EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = ausencias.fila(fila.id))
        llegoElBloque -> EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb
        else -> EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia
    }

/** El plan de pagos: la misma regla, con las marcas «Ya no figura en la web» en cada cuota ([planDePagosParaMostrar]). */
fun estadoDelPlanDePagos(cuotas: List<RegistroClinico>, llegoElBloque: Boolean): EstadoDeTarjetaOrtodoncia = when {
    cuotas.isNotEmpty() -> EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false)
    llegoElBloque -> EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb
    else -> EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia
}

/** El aviso de la tarjeta, o `null` si se muestran los datos sin marca. */
fun avisoDeLaTarjeta(estado: EstadoDeTarjetaOrtodoncia): String? = when (estado) {
    is EstadoDeTarjetaOrtodoncia.ConDatos -> YA_NO_FIGURA_EN_LA_WEB.takeIf { estado.yaNoFigura }
    EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb -> TextosOrtodoncia.SIN_DATOS_EN_LA_WEB
    EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia -> TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA
}

// ---------- Lo que dibuja cada tarjeta (T8) ----------

/**
 * Lo de ortodoncia del paciente que leen las tarjetas (`OdontologiaRepository.observarOrtodoncia`): solo las filas de la ficha
 * vinculada, si llegó el bloque para esa ficha y las marcas «Ya no figura en la web». Es del paciente, no de la consulta (RF-31).
 */
data class OrtodonciaDelPaciente(
    val historiaMedica: RegistroClinico? = null,
    val examenClinico: RegistroClinico? = null,
    val examenIntrabucal: RegistroClinico? = null,
    val cuotas: List<RegistroClinico> = emptyList(),
    val llegoElBloque: Boolean = false,
    val ausencias: AusenciasOdontologia = AusenciasOdontologia(),
    /** Spec 108 (RF-11b): la historia médica cargada sin SI ni NO, que no se envía; `null` sin borrador. */
    val borradorHistoria: FormularioDeUnaFila? = null,
)

/** Una tarjeta: el aviso de arriba (o ninguno) y los datos, `null` si no hay nada traído (entonces no se dibuja ninguna casilla). */
data class TarjetaDeOrtodoncia<T>(val aviso: String?, val datos: T?)

private fun <T> tarjeta(fila: RegistroClinico?, o: OrtodonciaDelPaciente, datos: (Map<String, String>) -> T): TarjetaDeOrtodoncia<T> =
    TarjetaDeOrtodoncia(avisoDeLaTarjeta(estadoDeLaTarjeta(fila, o.llegoElBloque, o.ausencias)), fila?.let { datos(it.campos) })

fun tarjetaHistoriaMedica(o: OrtodonciaDelPaciente): TarjetaDeOrtodoncia<HistoriaMedicaParaMostrar> =
    tarjeta(o.historiaMedica, o, ::historiaMedicaParaMostrar)

fun tarjetaExamenClinico(o: OrtodonciaDelPaciente): TarjetaDeOrtodoncia<List<GrupoParaMostrar>> =
    tarjeta(o.examenClinico, o) { examenParaMostrar(it, GRUPOS_EXAMEN_CLINICO) }

fun tarjetaExamenIntrabucal(o: OrtodonciaDelPaciente): TarjetaDeOrtodoncia<List<GrupoParaMostrar>> =
    tarjeta(o.examenIntrabucal, o) { examenParaMostrar(it, GRUPOS_EXAMEN_INTRABUCAL) }

/** El plan de pagos: las marcas «Ya no figura en la web» van en cada cuota (RF-38), no en la tarjeta. */
fun tarjetaPlanDePagos(o: OrtodonciaDelPaciente): TarjetaDeOrtodoncia<List<CuotaParaMostrar>> = TarjetaDeOrtodoncia(
    avisoDeLaTarjeta(estadoDelPlanDePagos(o.cuotas, o.llegoElBloque)),
    o.cuotas.takeIf { it.isNotEmpty() }?.let { planDePagosParaMostrar(it, o.ausencias) },
)
