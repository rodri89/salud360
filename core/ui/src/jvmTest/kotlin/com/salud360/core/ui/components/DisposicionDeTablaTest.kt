package com.salud360.core.ui.components

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Spec 010, cambio del 2026-12-28 (T20; RF-54, RF-55): cómo se dibuja `DataTable` según el ancho disponible. Las columnas son
 * las que planea la pestaña «Consultorios» (plan §14.7): Id 64, Consultorio, Dirección, Teléfono, Estado e Ícono.
 */
class DisposicionDeTablaTest {
    private val columnas = listOf(
        TableColumn("Id", 64.dp), TableColumn("Consultorio", 200.dp), TableColumn("Dirección", 200.dp),
        TableColumn("Teléfono", 110.dp), TableColumn("Estado", 80.dp), TableColumn("Ícono", 56.dp),
    )

    @Test
    fun sin_los_parametros_nuevos_es_la_tabla_de_siempre_para_cualquier_ancho() {
        for (ancho in listOf(0, 200, 360, 600, 800, 840, 1024, 4000)) {
            assertEquals(DisposicionDeTabla.Tabla, disposicionDeTabla(ancho.dp, columnas, 120.dp), "ancho $ancho")
            assertEquals(DisposicionDeTabla.Tabla, disposicionDeTabla(ancho.dp, columnas, 0.dp, accionesFijas = false, anchoCompacto = null))
        }
        assertEquals(DisposicionDeTabla.Tabla, disposicionDeTabla(100.dp, emptyList(), 0.dp))
    }

    @Test
    fun con_840_dp_y_acciones_fijas_se_ven_las_acciones_y_todas_las_columnas() {
        // 710 de columnas + 16 de márgenes + 110 de acciones = 836: entra en 840 (la web con 1024 px de ventana).
        assertEquals(
            DisposicionDeTabla.TablaConAccionesFijas(desplazaColumnas = false),
            disposicionDeTabla(840.dp, columnas, 110.dp, accionesFijas = true, anchoCompacto = 600.dp),
        )
        assertEquals(836.dp, anchoDeLaTabla(columnas, 110.dp))
    }

    @Test
    fun con_acciones_fijas_y_poco_ancho_las_columnas_se_desplazan_pero_las_acciones_no() {
        assertEquals(
            DisposicionDeTabla.TablaConAccionesFijas(desplazaColumnas = true),
            disposicionDeTabla(700.dp, columnas, 110.dp, accionesFijas = true, anchoCompacto = 600.dp),
        )
        assertEquals(
            DisposicionDeTabla.TablaConAccionesFijas(desplazaColumnas = true),
            disposicionDeTabla(360.dp, columnas, 110.dp, accionesFijas = true),
            "sin modo compacto, a 360 desplaza las columnas y deja las acciones a la vista",
        )
    }

    @Test
    fun con_360_dp_y_ancho_compacto_600_se_dibuja_compacta() {
        assertEquals(DisposicionDeTabla.Compacta, disposicionDeTabla(360.dp, columnas, 110.dp, accionesFijas = true, anchoCompacto = 600.dp))
        assertEquals(DisposicionDeTabla.Compacta, disposicionDeTabla(599.dp, columnas, 110.dp, anchoCompacto = 600.dp), "también sin acciones fijas")
        assertEquals(DisposicionDeTabla.Tabla, disposicionDeTabla(600.dp, columnas, 110.dp, anchoCompacto = 600.dp), "desde el ancho compacto, la normal")
    }

    @Test
    fun en_la_compacta_arriba_van_las_principales_y_abajo_el_resto() {
        assertEquals(columnas.take(2) to columnas.drop(2), partirColumnas(columnas, 2))
        assertEquals(columnas.take(1) to columnas.drop(1), partirColumnas(columnas, 1))
        assertEquals(columnas to emptyList(), partirColumnas(columnas, 10))
        assertEquals(emptyList<TableColumn>() to columnas, partirColumnas(columnas, 0))
        assertEquals("Dirección: Calle Inventada 1 · Teléfono: 2914550000", segundaLinea(listOf(columnas[2], columnas[3]), listOf("Calle Inventada 1", "2914550000")))
        assertEquals("Teléfono: 1", segundaLinea(listOf(columnas[2], columnas[3]), listOf("", "1")), "las celdas vacías no se muestran")
    }
}
