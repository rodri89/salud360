package com.salud360.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance

// Spec 010 (plan §7.1): la app con los colores del consultorio. `core/ui` no conoce las reglas de `core/data`: recibe los
// colores ya resueltos (`composeApp` los convierte desde `TemaDeLaApp`).

/** Los roles de Material del consultorio. Un color null = el de la app para ese rol (RF-26); un `sobre*` null se calcula. */
data class TemaDeColores(
    val primario: Color? = null,
    val sobrePrimario: Color? = null,
    val secundario: Color? = null,
    val sobreSecundario: Color? = null,
    val terciario: Color? = null,
    val sobreTerciario: Color? = null,
) {
    val tieneColores: Boolean get() = primario != null || secundario != null || terciario != null
}

/**
 * La cabecera de la barra lateral con el consultorio del tema (RF-24). [icono] null = el logo de la app; [titulo] null = el de
 * la app; [colorTitulo] y [colorSubtitulo] se usan solo en modo claro (en oscuro, los de siempre: RF-23).
 */
data class CabeceraDelConsultorio(
    val icono: ImageBitmap?,
    val titulo: String?,
    val subtitulo: String,
    val colorTitulo: Color?,
    val colorSubtitulo: Color?,
)

/** El pincel de las barras, los botones principales y las cabeceras de tarjetas y tablas: el degradado de marca o el primario. */
val LocalMarca = staticCompositionLocalOf<Brush> { Salud360Colors.BrandGradient }

/** Los colores del consultorio que están a la vista: null en modo oscuro o sin estilo propio (la barra inferior lo mira). */
val LocalTemaDeColores = staticCompositionLocalOf<TemaDeColores?> { null }

/** La cabecera del consultorio del tema, o null (sin tema: la barra lateral como hoy). La barra inferior no la usa. */
val LocalCabeceraDelConsultorio = staticCompositionLocalOf<CabeceraDelConsultorio?> { null }

private val FORMATO_HEX = Regex("^#?[0-9a-fA-F]{6}$")

/** `#rrggbb` (con o sin `#`) → [Color] opaco, o null si no tiene ese formato. */
fun colorDeHex(hex: String?): Color? {
    if (hex == null || !FORMATO_HEX.matches(hex)) return null
    return Color(0xFF000000 or hex.removePrefix("#").toLong(16))
}

/** Blanco o negro, el de más contraste con [fondo] (WCAG: blanco si `(1,05)/(L+0,05) >= (L+0,05)/0,05`). */
private fun textoSobre(fondo: Color): Color {
    val l = fondo.luminance()
    return if (1.05 / (l + 0.05) >= (l + 0.05) / 0.05) Color.White else Color.Black
}

/** RF-22, RF-23, RF-26: el esquema de Material. En oscuro, el de siempre; en claro, cada rol del consultorio o el de la app. */
fun esquemaDeColores(oscuro: Boolean, tema: TemaDeColores?): ColorScheme {
    if (oscuro) return DarkColors
    if (tema == null || !tema.tieneColores) return LightColors
    val base = LightColors
    return base.copy(
        primary = tema.primario ?: base.primary,
        onPrimary = tema.primario?.let { tema.sobrePrimario ?: textoSobre(it) } ?: base.onPrimary,
        secondary = tema.secundario ?: base.secondary,
        onSecondary = tema.secundario?.let { tema.sobreSecundario ?: textoSobre(it) } ?: base.onSecondary,
        tertiary = tema.terciario ?: base.tertiary,
        onTertiary = tema.terciario?.let { tema.sobreTerciario ?: textoSobre(it) } ?: base.onTertiary,
    )
}

/** El mínimo de WCAG para texto (el mismo de RF-10). */
private const val CONTRASTE_MINIMO_TEXTO = 4.5f

/**
 * Spec 010, cambio del 2026-12-30 (decisión del usuario tras probar contra producción; RF-22): el color con que la app escribe
 * «en secundario» sobre el fondo de la pantalla (links, flechas, «Guardando…»). En modo claro con tema: el secundario del
 * consultorio si llega a 4,5:1 contra el fondo y la superficie; si no, su primario si llega; si tampoco, el secundario de la
 * app. En modo oscuro o sin tema, el secundario del esquema, como siempre. Los botones con relleno no cambian (su texto ya va
 * en blanco o negro). Usa [contraste] (WCAG, `ColoresCelda.kt`).
 */
fun acentoDeTextoDe(oscuro: Boolean, tema: TemaDeColores?): Color {
    val esquema = esquemaDeColores(oscuro, tema)
    if (temaVisible(oscuro, tema) == null) return esquema.secondary
    val fondos = listOf(esquema.background, esquema.surface)
    fun seLee(color: Color) = fondos.all { contraste(color, it) >= CONTRASTE_MINIMO_TEXTO }
    return when {
        seLee(esquema.secondary) -> esquema.secondary
        tema?.primario != null && seLee(tema.primario) -> tema.primario
        else -> LightColors.secondary
    }
}

/** El color de [acentoDeTextoDe] que está a la vista; null fuera de `Salud360Theme` (va el secundario del esquema). */
val LocalAcentoDeTexto = staticCompositionLocalOf<Color?> { null }

/** El color de texto o ícono «en secundario» sobre el fondo de la pantalla, legible (ver [acentoDeTextoDe]). */
@Composable
@ReadOnlyComposable
fun colorDeTextoAcento(): Color = LocalAcentoDeTexto.current ?: MaterialTheme.colorScheme.secondary

/** El pincel de marca: el primario del consultorio en modo claro; si no, el degradado de siempre. */
fun marcaDe(oscuro: Boolean, tema: TemaDeColores?): Brush =
    tema?.primario?.takeIf { !oscuro }?.let { SolidColor(it) } ?: Salud360Colors.BrandGradient

/** El tema que se ve: null en modo oscuro o sin colores propios. */
fun temaVisible(oscuro: Boolean, tema: TemaDeColores?): TemaDeColores? = tema?.takeIf { !oscuro && it.tieneColores }

/** El texto sobre [LocalMarca]: blanco sobre el degradado; sobre el primario del consultorio, el `onPrimary` (blanco o negro, RF-22). */
@Composable
@ReadOnlyComposable
fun colorSobreMarca(): Color = if (LocalTemaDeColores.current?.primario != null) MaterialTheme.colorScheme.onPrimary else Color.White
