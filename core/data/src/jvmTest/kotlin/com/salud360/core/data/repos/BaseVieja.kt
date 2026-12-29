package com.salud360.core.data.repos

import app.cash.sqldelight.db.SqlDriver

/** Las columnas que suma `13.sqm` (v13 → v14, spec 010; antes se llamaba `11.sqm`) al final de `consultorio`, en orden. */
val COLUMNAS_DE_LA_V14 = listOf(
    "color_terciario", "color_titulo", "color_subtitulo", "tipo_letra", "estilo_estado", "icono_version", "icono_estado", "icono_ruta",
)

/**
 * Para los tests que arman una base de una versión anterior con el esquema actual: le quita lo que agrega `13.sqm`, así la
 * migración lo vuelve a agregar (si no, el `ALTER TABLE ... ADD COLUMN` falla por columna repetida).
 */
fun quitarColumnasDeLaV14(driver: SqlDriver) {
    COLUMNAS_DE_LA_V14.forEach { driver.execute(null, "ALTER TABLE consultorio DROP COLUMN $it", 0) }
}
