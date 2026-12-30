package com.salud360.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salud360.core.ui.theme.LocalMarca
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.core.ui.theme.colorSobreMarca

data class TableColumn(val title: String, val width: Dp = 140.dp)

// ---------------------------------------------------------------------------------------------------------------------
// Spec 010, cambio del 2026-12-28 (T20; RF-54, RF-55, plan §14.7): cómo se dibuja la tabla según el ancho disponible. Sin
// `accionesFijas` ni `anchoCompacto` siempre es [DisposicionDeTabla.Tabla], la de siempre.
// ---------------------------------------------------------------------------------------------------------------------

/** Margen horizontal de cada fila (8 dp de cada lado), que se suma al ancho de las columnas. */
private val MARGEN_DE_FILA = 16.dp

sealed interface DisposicionDeTabla {
    /** La de siempre: cabecera y filas en una sola fila que se desplaza entera hacia los costados. */
    data object Tabla : DisposicionDeTabla

    /** Las acciones van pegadas a la derecha, siempre a la vista; si no entran, se desplazan solo las columnas. */
    data class TablaConAccionesFijas(val desplazaColumnas: Boolean) : DisposicionDeTabla

    /** Teléfono: arriba las columnas principales y las acciones; abajo, en una segunda línea, el resto. */
    data object Compacta : DisposicionDeTabla
}

/** El ancho que ocupa la tabla entera: columnas, márgenes de la fila y acciones. */
fun anchoDeLaTabla(columnas: List<TableColumn>, anchoAcciones: Dp): Dp =
    columnas.fold(MARGEN_DE_FILA + anchoAcciones) { total, c -> total + c.width }

/**
 * Con [anchoCompacto] y menos ancho que ese, [DisposicionDeTabla.Compacta]; con [accionesFijas], las acciones a la vista
 * (y si las columnas no entran, se desplazan solas); si no, la tabla de siempre, para cualquier ancho.
 */
fun disposicionDeTabla(
    anchoDisponible: Dp,
    columnas: List<TableColumn>,
    anchoAcciones: Dp,
    accionesFijas: Boolean = false,
    anchoCompacto: Dp? = null,
): DisposicionDeTabla = when {
    anchoCompacto != null && anchoDisponible < anchoCompacto -> DisposicionDeTabla.Compacta
    accionesFijas -> DisposicionDeTabla.TablaConAccionesFijas(desplazaColumnas = anchoDeLaTabla(columnas, anchoAcciones) > anchoDisponible)
    else -> DisposicionDeTabla.Tabla
}

/** En la compacta: las [principales] primeras columnas (arriba) y el resto (segunda línea). */
fun partirColumnas(columnas: List<TableColumn>, principales: Int): Pair<List<TableColumn>, List<TableColumn>> {
    val n = principales.coerceIn(0, columnas.size)
    return columnas.take(n) to columnas.drop(n)
}

/** La segunda línea de la compacta: «Título: valor» de cada celda con algo, separadas por « · ». */
fun segundaLinea(columnas: List<TableColumn>, valores: List<String>): String =
    columnas.mapIndexedNotNull { i, c -> valores.getOrElse(i) { "" }.takeIf { it.isNotBlank() }?.let { "${c.title}: $it" } }
        .joinToString(" · ")

/**
 * Tabla con cabecera degradada (equivalente a `.rodri_th` + DataTables).
 * Cada fila es una lista de celdas; se puede pasar `trailing` para botones de acción.
 *
 * Spec 010 (T20, RF-55): con [accionesFijas], la columna de [trailing] queda pegada a la derecha y siempre a la vista; con
 * [anchoCompacto], por debajo de ese ancho cada fila va en dos líneas (las [columnasPrincipales] y las acciones arriba, el
 * resto abajo). Sin ellos, la tabla de siempre. [celdasPropias] (por índice de columna) dibuja esa celda con un composable en
 * lugar del texto (spec 010, T21: la miniatura del ícono); solo en esos dos modos: en la compacta, si la columna va abajo,
 * se usa el texto de [cells].
 */
@Composable
fun <T> DataTable(
    columns: List<TableColumn>,
    rows: List<T>,
    cells: (T) -> List<String>,
    modifier: Modifier = Modifier,
    onRowClick: ((T) -> Unit)? = null,
    highlight: (T) -> Boolean = { false },
    trailing: (@Composable (T) -> Unit)? = null,
    emptyText: String = "No hay información",
    maxHeight: Dp = 600.dp,
    /** Ancho de la columna de [trailing] (spec 010: la de «Consultorios» lleva la miniatura del ícono y dos acciones). */
    trailingWidth: Dp = 120.dp,
    accionesFijas: Boolean = false,
    anchoCompacto: Dp? = null,
    columnasPrincipales: Int = 1,
    celdasPropias: Map<Int, @Composable (T) -> Unit> = emptyMap(),
) {
    if (!accionesFijas && anchoCompacto == null) {
        TablaDeSiempre(columns, rows, cells, modifier, onRowClick, highlight, trailing, emptyText, maxHeight, trailingWidth)
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val anchoAcciones = if (trailing != null) trailingWidth else 0.dp
        when (disposicionDeTabla(maxWidth, columns, anchoAcciones, accionesFijas, anchoCompacto)) {
            DisposicionDeTabla.Tabla ->
                TablaDeSiempre(columns, rows, cells, Modifier, onRowClick, highlight, trailing, emptyText, maxHeight, trailingWidth)
            is DisposicionDeTabla.TablaConAccionesFijas ->
                TablaConAccionesFijas(columns, rows, cells, onRowClick, highlight, trailing, emptyText, maxHeight, trailingWidth, celdasPropias)
            DisposicionDeTabla.Compacta ->
                TablaCompacta(columns, rows, cells, onRowClick, highlight, trailing, emptyText, maxHeight, trailingWidth, columnasPrincipales, celdasPropias)
        }
    }
}

@Composable
private fun <T> TablaDeSiempre(
    columns: List<TableColumn>,
    rows: List<T>,
    cells: (T) -> List<String>,
    modifier: Modifier,
    onRowClick: ((T) -> Unit)?,
    highlight: (T) -> Boolean,
    trailing: (@Composable (T) -> Unit)?,
    emptyText: String,
    maxHeight: Dp,
    trailingWidth: Dp,
) {
    val scroll = rememberScrollState()
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .horizontalScroll(scroll),
    ) {
        // Spec 010: el primario del consultorio en modo claro (si no, el degradado), con el texto en blanco o negro.
        val textoCabecera = colorSobreMarca()
        Row(Modifier.background(LocalMarca.current).padding(vertical = 10.dp, horizontal = 8.dp)) {
            columns.forEach { col ->
                Text(
                    col.title,
                    color = textoCabecera,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(col.width).padding(horizontal = 6.dp),
                )
            }
            if (trailing != null) Box(Modifier.width(trailingWidth))
        }
        if (rows.isEmpty()) {
            Text(
                emptyText,
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(Modifier.heightIn(max = maxHeight)) {
                itemsIndexed(rows) { index, row ->
                    val bg = when {
                        highlight(row) -> Salud360Colors.HighlightRow.copy(alpha = 0.55f)
                        index % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        else -> Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .background(bg)
                            .then(if (onRowClick != null) Modifier.clickable { onRowClick(row) } else Modifier)
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val values = cells(row)
                        columns.forEachIndexed { i, col ->
                            Text(
                                values.getOrElse(i) { "" },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.width(col.width).padding(horizontal = 6.dp),
                            )
                        }
                        if (trailing != null) Box(Modifier.width(trailingWidth)) { trailing(row) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }
    }
}

// ---------- Spec 010 (T20): acciones fijas y compacta ----------

@Composable
private fun FondoDeFila(index: Int, resaltada: Boolean): Color = when {
    resaltada -> Salud360Colors.HighlightRow.copy(alpha = 0.55f)
    index % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    else -> Color.Transparent
}

@Composable
private fun CeldasDeCabecera(columnas: List<TableColumn>, color: Color) {
    columnas.forEach { col ->
        Text(
            col.title,
            color = color,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(col.width).padding(horizontal = 6.dp),
        )
    }
}

@Composable
private fun <T> Celdas(columnas: List<TableColumn>, valores: List<String>, fila: T, propias: Map<Int, @Composable (T) -> Unit>) {
    columnas.forEachIndexed { i, col ->
        val propia = propias[i]
        if (propia != null) {
            Box(Modifier.width(col.width).padding(horizontal = 6.dp)) { propia(fila) }
        } else {
            Text(
                valores.getOrElse(i) { "" },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(col.width).padding(horizontal = 6.dp),
            )
        }
    }
}

/** Las columnas desplazables (todas con el mismo [scroll], así cabecera y filas se mueven juntas). */
@Composable
private fun RowScope.ColumnasDesplazables(scroll: ScrollState, contenido: @Composable () -> Unit) {
    Box(Modifier.weight(1f).horizontalScroll(scroll)) { Row(verticalAlignment = Alignment.CenterVertically) { contenido() } }
}

@Composable
private fun <T> TablaConAccionesFijas(
    columns: List<TableColumn>,
    rows: List<T>,
    cells: (T) -> List<String>,
    onRowClick: ((T) -> Unit)?,
    highlight: (T) -> Boolean,
    trailing: (@Composable (T) -> Unit)?,
    emptyText: String,
    maxHeight: Dp,
    trailingWidth: Dp,
    celdasPropias: Map<Int, @Composable (T) -> Unit>,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)) {
        val textoCabecera = colorSobreMarca()
        Row(Modifier.fillMaxWidth().background(LocalMarca.current).padding(vertical = 10.dp, horizontal = 8.dp)) {
            ColumnasDesplazables(scroll) { CeldasDeCabecera(columns, textoCabecera) }
            if (trailing != null) Box(Modifier.width(trailingWidth))
        }
        if (rows.isEmpty()) {
            Text(emptyText, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.heightIn(max = maxHeight)) {
                itemsIndexed(rows) { index, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FondoDeFila(index, highlight(row)))
                            .then(if (onRowClick != null) Modifier.clickable { onRowClick(row) } else Modifier)
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val values = cells(row)
                        ColumnasDesplazables(scroll) { Celdas(columns, values, row, celdasPropias) }
                        if (trailing != null) Box(Modifier.width(trailingWidth)) { trailing(row) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }
    }
}

@Composable
private fun <T> TablaCompacta(
    columns: List<TableColumn>,
    rows: List<T>,
    cells: (T) -> List<String>,
    onRowClick: ((T) -> Unit)?,
    highlight: (T) -> Boolean,
    trailing: (@Composable (T) -> Unit)?,
    emptyText: String,
    maxHeight: Dp,
    trailingWidth: Dp,
    columnasPrincipales: Int,
    celdasPropias: Map<Int, @Composable (T) -> Unit>,
) {
    val (principales, resto) = partirColumnas(columns, columnasPrincipales)
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)) {
        val textoCabecera = colorSobreMarca()
        Row(Modifier.fillMaxWidth().background(LocalMarca.current).padding(vertical = 10.dp, horizontal = 8.dp)) {
            Row(Modifier.weight(1f)) { CeldasDeCabecera(principales, textoCabecera) }
            if (trailing != null) Box(Modifier.width(trailingWidth))
        }
        if (rows.isEmpty()) {
            Text(emptyText, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.heightIn(max = maxHeight)) {
                itemsIndexed(rows) { index, row ->
                    val values = cells(row)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(FondoDeFila(index, highlight(row)))
                            .then(if (onRowClick != null) Modifier.clickable { onRowClick(row) } else Modifier)
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { Celdas(principales, values, row, celdasPropias) }
                            if (trailing != null) Box(Modifier.width(trailingWidth)) { trailing(row) }
                        }
                        val abajo = segundaLinea(resto, values.drop(principales.size))
                        if (abajo.isNotEmpty()) {
                            Text(
                                abajo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }
    }
}
