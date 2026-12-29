package com.salud360.core.data.repos

import app.cash.sqldelight.db.SqlDriver

/** Las columnas que sumó `11.sqm` (v11 → v12, spec 010) al final de `consultorio`, en orden. */
val COLUMNAS_DE_LA_V12 = listOf(
    "color_terciario", "color_titulo", "color_subtitulo", "tipo_letra", "estilo_estado", "icono_version", "icono_estado", "icono_ruta",
)

/**
 * Para los tests que arman una base de una versión anterior con el esquema actual: le quita lo que agregó `11.sqm`, así la
 * migración lo vuelve a agregar (si no, el `ALTER TABLE ... ADD COLUMN` falla por columna repetida).
 */
fun quitarColumnasDeLaV12(driver: SqlDriver) {
    COLUMNAS_DE_LA_V12.forEach { driver.execute(null, "ALTER TABLE consultorio DROP COLUMN $it", 0) }
}
