package com.salud360.core.data.consultorio

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.pow

// Spec 010: el estilo del consultorio (cinco colores y el tipo de letra) que guarda turnos en `consultorios.config`. Reglas
// puras, iguales a las de turnos (`EstiloConsultorioReglas`): formato de color, los siete tipos de letra con su valor CSS,
// qué informó turnos (D8), el formulario del editor (RF-2, RF-3), el cuerpo de `PUT consultorios/{id}/estilo` y el
// contraste WCAG 2.x (RF-10, RF-22).

const val TEXTO_COLOR_INVALIDO = "Color inválido: usá seis dígitos hexadecimales, por ejemplo #1a5276"
/** RF-61c (cambio del 2026-12-28; reemplaza la leyenda de RF-2): un consultorio sin estilo propio arranca con los colores de la app. */
const val LEYENDA_SIN_ESTILO_PROPIO =
    "Sin estilo propio: la web de turnos usa los colores del sitio y la app, los suyos. Estos son los colores de la app como punto de partida."
const val BLANCO = "#ffffff"
const val NEGRO = "#000000"

/** Por debajo de esta relación un texto «se lee poco» (WCAG 2.x, RF-10). */
const val CONTRASTE_MINIMO = 4.5

private val FORMATO_DE_COLOR = Regex("^#?[0-9a-fA-F]{6}$")

/** El color como `#rrggbb` en minúsculas, o null si no son seis dígitos hexadecimales con o sin `#` (D17). No recorta espacios, como turnos. */
fun normalizarColor(color: String?): String? =
    if (color != null && FORMATO_DE_COLOR.matches(color)) "#" + color.removePrefix("#").lowercase() else null

/** El aviso de RF-8 para un color escrito, o null si el formato es válido. */
fun errorDelColor(color: String?): String? = if (normalizarColor(color) == null) TEXTO_COLOR_INVALIDO else null

/** Los siete tipos de letra del `<select>` de la web: [nombre] se muestra, [css] es lo que se guarda en turnos. */
enum class TipoDeLetra(val nombre: String, val css: String) {
    ARIAL("Arial", "Arial, sans-serif"),
    HELVETICA("Helvetica", "Helvetica, sans-serif"),
    TIMES_NEW_ROMAN("Times New Roman", "'Times New Roman', serif"),
    GEORGIA("Georgia", "Georgia, serif"),
    VERDANA("Verdana", "Verdana, sans-serif"),
    TREBUCHET_MS("Trebuchet MS", "'Trebuchet MS', sans-serif"),
    SEGOE_UI("Segoe UI", "'Segoe UI', sans-serif");

    companion object {
        /** Solo el valor CSS exacto, como valida turnos. */
        fun porCss(css: String?): TipoDeLetra? = entries.firstOrNull { it.css == css }
    }
}

/** Las seis claves de `config`, en el orden de la web, con el nombre que va en el aviso de RF-3. */
enum class CampoDelEstilo(val clave: String, val etiqueta: String) {
    COLOR_PRIMARIO("color_primario", "color primario"),
    COLOR_SECUNDARIO("color_secundario", "color secundario"),
    COLOR_TERCIARIO("color_terciario", "color terciario"),
    COLOR_TITULO("titulo_color", "color del título"),
    COLOR_SUBTITULO("subtitulo_color", "color del subtítulo"),
    TIPO_DE_LETRA("titulo_tipo_letra", "tipo de letra"),
}

/** El estilo tal como lo informó turnos: cada valor normalizado, o null si faltaba o no era válido. */
data class EstiloDelConsultorio(
    val primario: String?,
    val secundario: String?,
    val terciario: String?,
    val titulo: String?,
    val subtitulo: String?,
    val tipoDeLetra: TipoDeLetra?,
)

/** Qué informó turnos del estilo de un consultorio (D8). */
sealed interface EstiloInformado {
    /** No vino la clave: servidor viejo. Se conserva lo guardado (RF-50). */
    data object SinDato : EstiloInformado

    /** Vino nula: el consultorio usa el estilo por defecto. */
    data object SinEstiloPropio : EstiloInformado

    /** Vino un objeto; [camposInvalidos] son los que faltaban o no eran válidos, en el orden de [CampoDelEstilo]. */
    data class ConEstilo(val valores: EstiloDelConsultorio, val camposInvalidos: List<CampoDelEstilo>) : EstiloInformado
}

/**
 * Lee el estilo de un consultorio del JSON crudo de turnos (D8, decisión 4 del plan: un DTO no distingue «ausente» de
 * `null`). [clave] es `config` en los catálogos y `estilo` en la consulta pública del login. Un valor que no es objeto ni
 * null cuenta como estilo a medias (como el `{}` de turnos con el JSON roto): nunca como «sin estilo propio».
 */
fun estiloInformadoDe(obj: JsonObject, clave: String = "config"): EstiloInformado {
    if (clave !in obj) return EstiloInformado.SinDato
    val config = obj[clave]
    if (config == null || config is JsonNull) return EstiloInformado.SinEstiloPropio
    val campos = config as? JsonObject ?: JsonObject(emptyMap())
    fun texto(campo: CampoDelEstilo): String? = (campos[campo.clave] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val valores = EstiloDelConsultorio(
        primario = normalizarColor(texto(CampoDelEstilo.COLOR_PRIMARIO)),
        secundario = normalizarColor(texto(CampoDelEstilo.COLOR_SECUNDARIO)),
        terciario = normalizarColor(texto(CampoDelEstilo.COLOR_TERCIARIO)),
        titulo = normalizarColor(texto(CampoDelEstilo.COLOR_TITULO)),
        subtitulo = normalizarColor(texto(CampoDelEstilo.COLOR_SUBTITULO)),
        tipoDeLetra = TipoDeLetra.porCss(texto(CampoDelEstilo.TIPO_DE_LETRA)),
    )
    return EstiloInformado.ConEstilo(valores, camposInvalidosDe(valores))
}

/** Los campos que faltan o no son válidos en [valores], en el orden de [CampoDelEstilo]. */
fun camposInvalidosDe(valores: EstiloDelConsultorio): List<CampoDelEstilo> = CampoDelEstilo.entries.filter {
    when (it) {
        CampoDelEstilo.COLOR_PRIMARIO -> valores.primario == null
        CampoDelEstilo.COLOR_SECUNDARIO -> valores.secundario == null
        CampoDelEstilo.COLOR_TERCIARIO -> valores.terciario == null
        CampoDelEstilo.COLOR_TITULO -> valores.titulo == null
        CampoDelEstilo.COLOR_SUBTITULO -> valores.subtitulo == null
        CampoDelEstilo.TIPO_DE_LETRA -> valores.tipoDeLetra == null
    }
}

/** Los seis valores del editor. Los colores son lo escrito: pueden no ser válidos mientras se edita. */
data class ValoresDelEstilo(
    val primario: String,
    val secundario: String,
    val terciario: String,
    val titulo: String,
    val subtitulo: String,
    val tipoDeLetra: TipoDeLetra,
)

/**
 * Spec 010, cambio del 2026-12-28 («Colores iniciales de la app»; RF-61c, RF-61d, RF-63): el punto de partida del estilo
 * cuando no hay uno propio, en el alta y en el editor. Son los de la app en modo claro; con ellos ninguno de los cuatro pares
 * de RF-10 avisa (blanco sobre `#2c7b90` 4,8:1 y sobre `#303f9f` 9,0:1). Reemplazan a los valores por defecto del formulario
 * de la web (`#1a5276`, `#2e86c1`, `#85c1e9`, `#ffffff`, `#d4e6f1`).
 */
val COLORES_INICIALES_DE_LA_APP = ValoresDelEstilo(
    primario = "#2c7b90",
    secundario = "#303f9f",
    terciario = "#009688",
    titulo = "#ffffff",
    subtitulo = "#ffffff",
    tipoDeLetra = TipoDeLetra.ARIAL,
)

/**
 * «Estilo tocado en el alta»: al menos un valor distinto de su color inicial de la app, comparados normalizados (`#2C7B90` y
 * `2c7b90` son `#2c7b90`; el tipo de letra, por cuál de los siete es). Cambiar un valor y volverlo a dejar no cuenta; un color
 * que no tiene el formato válido es distinto.
 */
fun estiloTocado(valores: ValoresDelEstilo): Boolean {
    val i = COLORES_INICIALES_DE_LA_APP
    fun distinto(a: String, b: String) = normalizarColor(a) != normalizarColor(b)
    return valores.tipoDeLetra != i.tipoDeLetra ||
        distinto(valores.primario, i.primario) || distinto(valores.secundario, i.secundario) ||
        distinto(valores.terciario, i.terciario) || distinto(valores.titulo, i.titulo) || distinto(valores.subtitulo, i.subtitulo)
}

/** Lo que abre el editor: los valores, la leyenda de RF-2 y el aviso de RF-3 (null si no corresponden). */
data class FormularioDelEstilo(val valores: ValoresDelEstilo, val leyenda: String?, val aviso: String?)

/**
 * RF-61c y RF-61d (reemplazan el punto de partida de RF-2 y RF-3): sin estilo propio, los colores iniciales de la app con su
 * leyenda; a medias, cada campo faltante o inválido con su color inicial y el aviso que los nombra (RF-3).
 */
fun valoresDelFormulario(informado: EstiloInformado): FormularioDelEstilo {
    val d = COLORES_INICIALES_DE_LA_APP
    return when (informado) {
        EstiloInformado.SinDato -> FormularioDelEstilo(d, leyenda = null, aviso = null)
        EstiloInformado.SinEstiloPropio -> FormularioDelEstilo(d, leyenda = LEYENDA_SIN_ESTILO_PROPIO, aviso = null)
        is EstiloInformado.ConEstilo -> {
            val v = informado.valores
            FormularioDelEstilo(
                valores = ValoresDelEstilo(
                    primario = v.primario ?: d.primario,
                    secundario = v.secundario ?: d.secundario,
                    terciario = v.terciario ?: d.terciario,
                    titulo = v.titulo ?: d.titulo,
                    subtitulo = v.subtitulo ?: d.subtitulo,
                    tipoDeLetra = v.tipoDeLetra ?: d.tipoDeLetra,
                ),
                leyenda = null,
                aviso = informado.camposInvalidos.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ", prefix = "Turnos no tiene un valor válido para: ") { it.etiqueta },
            )
        }
    }
}

/**
 * El cuerpo de `PUT consultorios/{id}/estilo` (RF-11): los seis valores normalizados, en el orden de la web; con
 * [valores] null, `{estilo: null}` (volver al estilo por defecto, RF-13). Un color inválido no se manda (RF-8).
 */
fun cuerpoParaGuardar(valores: ValoresDelEstilo?): JsonObject = buildJsonObject {
    if (valores == null) {
        put("estilo", JsonNull)
        return@buildJsonObject
    }
    fun color(campo: CampoDelEstilo, texto: String): String =
        requireNotNull(normalizarColor(texto)) { "Color inválido en ${campo.clave}" }
    put("estilo", buildJsonObject {
        put(CampoDelEstilo.COLOR_PRIMARIO.clave, color(CampoDelEstilo.COLOR_PRIMARIO, valores.primario))
        put(CampoDelEstilo.COLOR_SECUNDARIO.clave, color(CampoDelEstilo.COLOR_SECUNDARIO, valores.secundario))
        put(CampoDelEstilo.COLOR_TERCIARIO.clave, color(CampoDelEstilo.COLOR_TERCIARIO, valores.terciario))
        put(CampoDelEstilo.COLOR_TITULO.clave, color(CampoDelEstilo.COLOR_TITULO, valores.titulo))
        put(CampoDelEstilo.COLOR_SUBTITULO.clave, color(CampoDelEstilo.COLOR_SUBTITULO, valores.subtitulo))
        put(CampoDelEstilo.TIPO_DE_LETRA.clave, valores.tipoDeLetra.css)
    })
}

/** Luminancia relativa de WCAG 2.x de un color ya normalizado. */
private fun luminancia(color: String): Double {
    fun canal(desde: Int): Double {
        val s = color.substring(desde, desde + 2).toInt(16) / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * canal(1) + 0.7152 * canal(3) + 0.0722 * canal(5)
}

/** Relación de contraste WCAG 2.x entre dos colores (de 1 a 21), o null si alguno no tiene el formato válido. */
fun contraste(a: String, b: String): Double? {
    val la = luminancia(normalizarColor(a) ?: return null)
    val lb = luminancia(normalizarColor(b) ?: return null)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

/**
 * RF-10: los pares que no llegan a 4,5:1, con su texto (barra lateral de la app sobre el primario y cabecera de la web
 * sobre el secundario). Un par con un color inválido no avisa: ese campo ya muestra su error (RF-8).
 */
fun avisosDeContraste(valores: ValoresDelEstilo): List<String> = listOfNotNull(
    avisoDelPar(valores.titulo, valores.primario, "El color del título se lee poco sobre el color primario"),
    avisoDelPar(valores.subtitulo, valores.primario, "El color del subtítulo se lee poco sobre el color primario"),
    avisoDelPar(valores.titulo, valores.secundario, "El color del título se lee poco sobre el color secundario"),
    avisoDelPar(valores.subtitulo, valores.secundario, "El color del subtítulo se lee poco sobre el color secundario"),
)

private fun avisoDelPar(texto: String, fondo: String, aviso: String): String? =
    contraste(texto, fondo)?.takeIf { it < CONTRASTE_MINIMO }?.let { aviso }

/**
 * RF-22, RF-24, RF-37 (cambio del 2026-12-30, decisión del usuario tras probar contra producción): el color con que la app
 * escribe sobre el primario. Si [color] llega a 4,5:1 contra [fondo] (la regla de RF-10), queda el del consultorio; si no, o
 * si no es válido, el de [textoSobre] (blanco o negro). null si no hay [color] (el de la app); sin [fondo] válido, [color] tal
 * cual (no hay contra qué medir). El aviso de RF-10 no cambia.
 */
fun colorLegibleSobre(color: String?, fondo: String?): String? {
    if (color == null) return null
    val sobreFondo = fondo?.let(::textoSobre) ?: return color
    val c = contraste(color, fondo) ?: return sobreFondo
    return if (c >= CONTRASTE_MINIMO) color else sobreFondo
}

/** RF-22: el texto sobre un relleno va en [BLANCO] o [NEGRO], el de más contraste (blanco si empatan); null si [fondo] no es válido. */
fun textoSobre(fondo: String): String? {
    val conBlanco = contraste(BLANCO, fondo) ?: return null
    val conNegro = contraste(NEGRO, fondo) ?: return null
    return if (conBlanco >= conNegro) BLANCO else NEGRO
}
