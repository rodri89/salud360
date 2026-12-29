package com.salud360.core.data.repos

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Spec 010 (T5, RF-32, RF-46, RF-52; plan §4): la migración `11.sqm` (v11 a v12) suma al final de `consultorio` los tres
 * colores que faltaban, el tipo de letra, el estado del estilo, la versión, el estado y la ruta del ícono. Lo que ya había
 * queda igual (ni `dirty` ni `updated_at`), con `estilo_estado = 0` e `icono_estado = 0`. Las consultas nuevas escriben solo
 * sus columnas y nunca marcan `dirty`.
 *
 * Una base v11 se arma con el esquema actual quitándole las columnas nuevas (`quitarColumnasDeLaV12`) y con
 * `user_version = 11`, como en `MigracionLaboratorioTest`. Base SQLite de verdad en un archivo temporal; datos inventados.
 */
class MigracionEstiloConsultorioTest {

    private fun archivoTemporal() = File.createTempFile("salud360-migracion-estilo", ".db").also { it.delete() }

    private fun ejecutar(driver: SqlDriver, sql: String) {
        driver.execute(null, sql, 0)
    }

    private fun columnas(driver: SqlDriver, tabla: String): List<String> =
        driver.executeQuery(null, "PRAGMA table_info($tabla)", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(c.getString(1)!!) })
        }, 0).value

    private fun definicion(driver: SqlDriver, tabla: String): List<String> =
        driver.executeQuery(null, "PRAGMA table_info($tabla)", { c ->
            QueryResult.Value(buildList {
                while (c.next().value) add("${c.getString(1)}|${c.getString(2)}|${c.getLong(3)}|${c.getString(4)}|${c.getLong(5)}")
            })
        }, 0).value

    private fun volcado(driver: SqlDriver, tabla: String, columnas: List<String> = columnas(driver, tabla)): List<List<String?>> =
        driver.executeQuery(null, "SELECT ${columnas.joinToString(", ")} FROM $tabla ORDER BY rowid", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(List(columnas.size) { i -> c.getString(i) }) })
        }, 0).value

    private fun numero(driver: SqlDriver, sql: String): Long =
        driver.executeQuery(null, sql, { c -> QueryResult.Value(if (c.next().value) c.getLong(0) ?: 0L else 0L) }, 0).value

    /** Una base como la dejó la v11: sin las columnas nuevas y con consultorios de cada tipo. */
    private suspend fun crearV11(archivo: File): SqlDriver {
        val driver = DriverFactory(archivo.absolutePath).createDriver()
        quitarColumnasDeLaV12(driver)
        // Ni las tablas de la `12.sqm` (spec 011), que corre después.
        ejecutar(driver, "DROP TABLE ficha_antecedente")
        ejecutar(driver, "DROP TABLE aviso_para_copiar")
        ejecutar(driver, "PRAGMA user_version = 11")
        val insertar = "INSERT INTO consultorio (id, nombre, direccion, telefono, foto, color_primario, color_secundario, activo, updated_at, deleted, dirty) VALUES "
        ejecutar(driver, insertar + "('tobb-c3', 'Dique Inventado 433', 'Bulevar Inventado 505', '0000001', 'f.png', '#123456', '#abcdef', 1, 1000, 0, 0)")
        ejecutar(driver, insertar + "('tobb-c4', 'Rincón Inventado 615', '', '', NULL, NULL, NULL, 0, 2000, 0, 0)")
        ejecutar(driver, insertar + "('c-local-1', 'Solo local', '', '', NULL, NULL, NULL, 1, 3000, 0, 1)")
        ejecutar(driver, insertar + "('tobb-c9', 'Borrado', '', '', NULL, NULL, NULL, 1, 4000, 1, 0)")
        ejecutar(driver, "INSERT INTO sync_estado(tabla, ultima_version, ultima_sync) VALUES ('paciente', 3, 0)")
        return driver
    }

    private class Antes(val consultorio: List<List<String?>>, val columnas: List<String>, val syncEstado: List<List<String?>>)

    private fun conBaseMigrada(bloque: suspend (SqlDriver, Antes) -> Unit) {
        val archivo = archivoTemporal()
        try {
            runBlocking {
                val antes = crearV11(archivo).let { v11 ->
                    try {
                        assertEquals(11L, numero(v11, "PRAGMA user_version"))
                        Antes(volcado(v11, "consultorio"), columnas(v11, "consultorio"), volcado(v11, "sync_estado"))
                    } finally {
                        v11.close()
                    }
                }
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    bloque(driver, antes)
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    @Test
    fun la_version_del_esquema_es_la_12() {
        assertEquals(13L, Salud360Db.Schema.version)
    }

    @Test
    fun las_columnas_van_al_final_y_quedan_igual_que_en_una_base_nueva() = conBaseMigrada { driver, antes ->
        assertEquals(13L, numero(driver, "PRAGMA user_version"))
        assertEquals(antes.columnas + COLUMNAS_DE_LA_V12, columnas(driver, "consultorio"))
        assertEquals(
            listOf(
                "color_terciario|TEXT|0|null|0", "color_titulo|TEXT|0|null|0", "color_subtitulo|TEXT|0|null|0",
                "tipo_letra|TEXT|0|null|0", "estilo_estado|INTEGER|1|0|0", "icono_version|TEXT|0|null|0",
                "icono_estado|INTEGER|1|0|0", "icono_ruta|TEXT|0|null|0",
            ),
            definicion(driver, "consultorio").takeLast(8),
        )
        val archivoNuevo = archivoTemporal()
        try {
            val nueva = DriverFactory(archivoNuevo.absolutePath).createDriver()
            try {
                assertEquals(definicion(nueva, "consultorio"), definicion(driver, "consultorio"))
            } finally {
                nueva.close()
            }
        } finally {
            archivoNuevo.delete()
        }
    }

    @Test
    fun lo_que_habia_queda_igual_sin_dato_de_estilo_ni_de_icono() = conBaseMigrada { driver, antes ->
        assertEquals(antes.consultorio, volcado(driver, "consultorio", antes.columnas), "incluidos dirty, deleted y updated_at")
        assertEquals(antes.syncEstado, volcado(driver, "sync_estado"))
        assertEquals(4L, numero(driver, "SELECT COUNT(*) FROM consultorio WHERE estilo_estado = 0 AND icono_estado = 0"))
        assertEquals(
            0L,
            numero(driver, "SELECT COUNT(*) FROM consultorio WHERE color_terciario IS NOT NULL OR color_titulo IS NOT NULL OR color_subtitulo IS NOT NULL OR tipo_letra IS NOT NULL OR icono_version IS NOT NULL OR icono_ruta IS NOT NULL"),
        )
        val q = Salud360Db(driver).turnosQueries
        assertEquals(
            Consultorio("tobb-c3", "Dique Inventado 433", "Bulevar Inventado 505", "0000001", foto = "f.png", colorPrimario = "#123456", colorSecundario = "#abcdef"),
            q.consultorioPorId("tobb-c3").uno { it.toModel() },
        )
    }

    @Test
    fun migrate_de_la_11_a_la_12_hace_lo_mismo_que_el_driver() {
        val archivo = archivoTemporal()
        try {
            runBlocking {
                val driver = crearV11(archivo)
                try {
                    val antes = volcado(driver, "consultorio")
                    val columnasAntes = columnas(driver, "consultorio")
                    Salud360Db.Schema.synchronous().migrate(driver, 11, 12)
                    assertEquals(columnasAntes + COLUMNAS_DE_LA_V12, columnas(driver, "consultorio"))
                    assertEquals(antes, volcado(driver, "consultorio", columnasAntes))
                    assertEquals(4L, numero(driver, "SELECT COUNT(*) FROM consultorio WHERE estilo_estado = 0 AND icono_estado = 0"))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    // ---------- Consultas nuevas ----------

    private val columnasDelEstilo = listOf("color_primario", "color_secundario") + COLUMNAS_DE_LA_V12.take(5)
    private val columnasDelIcono = COLUMNAS_DE_LA_V12.takeLast(3)

    @Test
    fun guardar_el_estilo_escribe_solo_sus_columnas() = conBaseMigrada { driver, _ ->
        val q = Salud360Db(driver).turnosQueries
        q.guardarIconoConsultorio("c3_1.png", Consultorio.ICONO_GUARDADO.toLong(), "consultorios/c3.png", "tobb-c3")
        val resto = (columnas(driver, "consultorio") - columnasDelEstilo.toSet())
        val antes = volcado(driver, "consultorio", resto)

        q.guardarEstiloConsultorio("#111111", "#222222", "#333333", "#444444", "#555555", "Georgia, serif", Consultorio.ESTILO_PROPIO.toLong(), "tobb-c3")

        val c = q.consultorioPorId("tobb-c3").uno { it.toModel() }!!
        assertEquals(
            listOf("#111111", "#222222", "#333333", "#444444", "#555555", "Georgia, serif", Consultorio.ESTILO_PROPIO),
            listOf(c.colorPrimario, c.colorSecundario, c.colorTerciario, c.colorTitulo, c.colorSubtitulo, c.tipoLetra, c.estiloEstado),
        )
        assertEquals(antes, volcado(driver, "consultorio", resto), "ni el ícono, ni dirty, ni updated_at, ni los demás consultorios")

        q.guardarEstiloConsultorio(null, null, null, null, null, null, Consultorio.ESTILO_SIN_ESTILO_PROPIO.toLong(), "tobb-c3")
        val sinEstilo = q.consultorioPorId("tobb-c3").uno { it.toModel() }!!
        assertEquals(Consultorio.ESTILO_SIN_ESTILO_PROPIO, sinEstilo.estiloEstado)
        assertEquals(null, sinEstilo.colorPrimario)
        assertEquals("c3_1.png", sinEstilo.iconoVersion)
    }

    @Test
    fun guardar_el_icono_escribe_solo_sus_columnas() = conBaseMigrada { driver, _ ->
        val q = Salud360Db(driver).turnosQueries
        val resto = (columnas(driver, "consultorio") - columnasDelIcono.toSet())
        val antes = volcado(driver, "consultorio", resto)

        q.guardarIconoConsultorio("c4_1.jpg", Consultorio.ICONO_NO_DIBUJABLE.toLong(), null, "tobb-c4")

        val c = q.consultorioPorId("tobb-c4").uno { it.toModel() }!!
        assertEquals(listOf("c4_1.jpg", Consultorio.ICONO_NO_DIBUJABLE, null), listOf(c.iconoVersion, c.iconoEstado, c.iconoRuta))
        assertEquals(antes, volcado(driver, "consultorio", resto), "ni el estilo, ni dirty, ni updated_at")
    }

    @Test
    fun rutas_de_iconos_y_borrar_estilos_e_iconos() = conBaseMigrada { driver, antes ->
        val q = Salud360Db(driver).turnosQueries
        q.guardarIconoConsultorio("c3_1.png", Consultorio.ICONO_GUARDADO.toLong(), "consultorios/c3.png", "tobb-c3")
        q.guardarIconoConsultorio("c9_1.png", Consultorio.ICONO_GUARDADO.toLong(), "consultorios/c9.png", "tobb-c9")
        q.guardarEstiloConsultorio("#111111", "#222222", "#333333", "#444444", "#555555", "Georgia, serif", Consultorio.ESTILO_PROPIO.toLong(), "tobb-c4")

        assertEquals(
            setOf("consultorios/c3.png", "consultorios/c9.png"),
            q.rutasDeIconos().lista { it }.toSet(),
            "también la del borrado: el archivo hay que borrarlo igual",
        )

        q.borrarEstilosEIconos()

        assertEquals(emptyList(), q.rutasDeIconos().lista { it })
        assertEquals(4L, numero(driver, "SELECT COUNT(*) FROM consultorio WHERE estilo_estado = 0 AND icono_estado = 0"))
        assertEquals(
            0L,
            numero(driver, "SELECT COUNT(*) FROM consultorio WHERE color_primario IS NOT NULL OR color_secundario IS NOT NULL OR color_terciario IS NOT NULL OR color_titulo IS NOT NULL OR color_subtitulo IS NOT NULL OR tipo_letra IS NOT NULL OR icono_version IS NOT NULL OR icono_ruta IS NOT NULL"),
        )
        // Nombre, foto, estado, updated_at, deleted y dirty quedan como estaban.
        val sinColores = antes.columnas - setOf("color_primario", "color_secundario")
        assertEquals(
            antes.consultorio.map { fila -> fila.filterIndexed { i, _ -> antes.columnas[i] in sinColores } },
            volcado(driver, "consultorio", sinColores),
        )
    }
}
