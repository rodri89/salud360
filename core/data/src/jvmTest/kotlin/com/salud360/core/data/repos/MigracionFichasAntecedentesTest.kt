package com.salud360.core.data.repos

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.FichaAntecedente
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Spec 011, T9 (RF-44, plan §2.1): la migración `12.sqm` (v12 a v13) crea `ficha_antecedente` (los ítems de personales y las
 * fichas de familiares de pediatría, como en la web) y `aviso_para_copiar`, y copia a los avisos las notas de familiares de
 * pediatría no vacías de `antecedente`: la API vieja nunca las guardó (no llegaron a la web), así que se muestran para copiar a
 * mano. No toca `antecedente` (la siguen usando las demás HC) ni ninguna otra tabla, y nada queda `dirty`. Sobre una base SQLite
 * de verdad en un archivo temporal, con datos inventados.
 *
 * Una base de la v12 se arma con el esquema actual quitándole las dos tablas nuevas y con `user_version = 12`, como en
 * `MigracionLaboratorioTest`, y sin las columnas de la `13.sqm` (spec 010, que corre después). No hay `11.sqm`: la 010 la
 * renumeró a 13 porque main publicó la 12; la versión es la del mayor número más uno, así que la 12 corre igual desde una v11 o v12.
 */
class MigracionFichasAntecedentesTest {

    private val paciente = "p-prueba-1"

    private fun archivoTemporal() = File.createTempFile("salud360-migracion-fichas", ".db").also { it.delete() }

    private fun ejecutar(driver: SqlDriver, sql: String) {
        driver.execute(null, sql, 0)
    }

    private fun numero(driver: SqlDriver, sql: String): Long =
        driver.executeQuery(null, sql, { c -> QueryResult.Value(if (c.next().value) c.getLong(0) ?: 0L else 0L) }, 0).value

    private fun texto(driver: SqlDriver, sql: String): String? =
        driver.executeQuery(null, sql, { c -> QueryResult.Value(if (c.next().value) c.getString(0) else null) }, 0).value

    /** Nombre, tipo, obligatoriedad, valor por omisión y clave primaria de cada columna, en orden. */
    private fun definicion(driver: SqlDriver, tabla: String): List<String> =
        driver.executeQuery(null, "PRAGMA table_info($tabla)", { c ->
            QueryResult.Value(buildList {
                while (c.next().value) add("${c.getString(1)}|${c.getString(2)}|${c.getLong(3)}|${c.getString(4)}|${c.getLong(5)}")
            })
        }, 0).value

    private fun volcado(driver: SqlDriver, tabla: String): List<List<String?>> {
        val columnas = driver.executeQuery(null, "PRAGMA table_info($tabla)", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(c.getString(1)!!) })
        }, 0).value
        return driver.executeQuery(null, "SELECT ${columnas.joinToString(", ")} FROM $tabla ORDER BY rowid", { c ->
            QueryResult.Value(buildList { while (c.next().value) add(List(columnas.size) { i -> c.getString(i) }) })
        }, 0).value
    }

    private fun antecedente(
        driver: SqlDriver, id: String, especialidad: String, categoria: String, clave: String, detalle: String,
        flag: Int = 1, actualizado: Long = 1000, deleted: Int = 0, dirty: Int = 0, pacienteId: String = paciente,
    ) = ejecutar(
        driver,
        "INSERT INTO antecedente (id, paciente_id, especialidad, categoria, clave, flag, detalle, consulta_id, activo, updated_at, deleted, dirty) " +
            "VALUES ('$id', '$pacienteId', '$especialidad', '$categoria', '$clave', $flag, '$detalle', NULL, 1, $actualizado, $deleted, $dirty)",
    )

    /** Una base como la deja la versión anterior: sin las dos tablas nuevas, con la versión pedida y con antecedentes de cada caso. */
    private suspend fun crearAnterior(archivo: File, version: Long): SqlDriver {
        val driver = DriverFactory(archivo.absolutePath).createDriver()
        ejecutar(driver, "DROP TABLE ficha_antecedente")
        ejecutar(driver, "DROP TABLE aviso_para_copiar")
        // Ninguna base anterior a la v14 tiene las columnas de la `13.sqm` (spec 010), que corre después de la 12.
        quitarColumnasDeLaV14(driver)
        ejecutar(driver, "PRAGMA user_version = $version")

        // Notas de familiares de pediatría: con texto (sin enviar y enviada), vacía, solo espacios y dada de baja.
        antecedente(driver, "a-nota-sucia", "pediatria", "familiares", "nota", "Abuela con HTA (prueba)", actualizado = 5005, dirty = 1)
        antecedente(driver, "a-nota-otro", "pediatria", "familiares", "nota", "Tío celíaco (prueba)", actualizado = 6006, pacienteId = "p-prueba-2")
        antecedente(driver, "a-nota-vacia", "pediatria", "familiares", "nota", "", flag = 0, actualizado = 2002)
        antecedente(driver, "a-nota-espacios", "pediatria", "familiares", "nota", "   ", actualizado = 2003)
        antecedente(driver, "a-nota-borrada", "pediatria", "familiares", "nota", "Borrada (prueba)", actualizado = 2004, deleted = 1)
        // Lo que no se copia: una casilla de familiares, la nota de personales de pediatría (RF-41) y notas de otras HC.
        antecedente(driver, "a-hta", "pediatria", "familiares", "hta", "Madre (prueba)", actualizado = 3003, dirty = 1)
        antecedente(driver, "a-nota-personales", "pediatria", "personales", "nota", "Nota de personales (prueba)", actualizado = 3004)
        antecedente(driver, "a-nota-clinica", "clinica", "familiares", "nota", "Nota de la HC general (prueba)", actualizado = 3005)
        antecedente(driver, "a-nota-odonto", "odontologia", "familiares", "nota", "Nota de odontología (prueba)", actualizado = 3006)

        ejecutar(driver, "INSERT INTO paciente_extra (paciente_id, especialidad, clave, valor, updated_at, deleted, dirty) VALUES ('$paciente', 'pediatria', 'k', 'v', 100, 0, 1)")
        return driver
    }

    /** La base anterior, cerrada y vuelta a abrir: el driver la migra solo, como al arrancar la app. */
    private fun conBaseMigrada(version: Long = 12, bloque: suspend (SqlDriver, Map<String, List<List<String?>>>) -> Unit) {
        val archivo = archivoTemporal()
        try {
            runBlocking {
                val antes = crearAnterior(archivo, version).let { vieja ->
                    try {
                        assertEquals(version, numero(vieja, "PRAGMA user_version"))
                        listOf("antecedente", "paciente_extra", "consulta").associateWith { volcado(vieja, it) }
                    } finally {
                        vieja.close()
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
    fun la_version_es_la_14_y_las_tablas_nuevas_quedan_como_en_el_esquema() = conBaseMigrada { driver, _ ->
        assertEquals(14L, Salud360Db.Schema.version)
        assertEquals(14L, numero(driver, "PRAGMA user_version"))
        assertEquals(
            listOf(
                "id|TEXT|1|null|1", "paciente_id|TEXT|1|null|0", "especialidad|TEXT|1|null|0", "categoria|TEXT|1|null|0",
                "consulta_id|TEXT|0|null|0", "consulta_remota|TEXT|1|''|0", "remoto_id|TEXT|1|''|0", "numero|INTEGER|1|0|0",
                "provisorio|INTEGER|1|0|0", "fecha|TEXT|0|null|0", "origen|TEXT|1|null|0", "rol|TEXT|1|''|0",
                "campos_json|TEXT|1|'{}'|0", "tocados_json|TEXT|1|'[]'|0", "updated_at|INTEGER|1|null|0",
                "deleted|INTEGER|1|0|0", "dirty|INTEGER|1|0|0",
            ),
            definicion(driver, "ficha_antecedente"),
        )
        assertEquals(
            listOf(
                "id|TEXT|1|null|1", "paciente_id|TEXT|1|null|0", "especialidad|TEXT|1|null|0", "origen|TEXT|1|null|0",
                "texto|TEXT|1|null|0", "comparar_con_vigente|INTEGER|1|0|0", "creado_en|INTEGER|1|null|0",
            ),
            definicion(driver, "aviso_para_copiar"),
        )
        // Una base creada de cero tiene exactamente las mismas columnas que una migrada (el `.sq` y la migración coinciden).
        val nueva = archivoTemporal()
        try {
            val cero = DriverFactory(nueva.absolutePath).createDriver()
            try {
                assertEquals(definicion(cero, "ficha_antecedente"), definicion(driver, "ficha_antecedente"))
                assertEquals(definicion(cero, "aviso_para_copiar"), definicion(driver, "aviso_para_copiar"))
            } finally {
                cero.close()
            }
        } finally {
            nueva.delete()
        }
    }

    @Test
    fun solo_las_notas_de_familiares_de_pediatria_con_texto_pasan_a_avisos_para_copiar() = conBaseMigrada { driver, _ ->
        assertEquals(0L, numero(driver, "SELECT COUNT(*) FROM ficha_antecedente"))
        val avisos = Salud360Db(driver).fichasAntecedentesQueries.avisosDePaciente(paciente, "pediatria").awaitAsList().map { it.toModel() }
        assertEquals(
            listOf(AvisoParaCopiar("nota-a-nota-sucia", paciente, "pediatria", AvisoParaCopiar.NOTA_NO_LLEGADA, "Abuela con HTA (prueba)", true, 5005)),
            avisos,
        )
        val delOtro = Salud360Db(driver).fichasAntecedentesQueries.avisosDePaciente("p-prueba-2", "pediatria").awaitAsList().map { it.toModel() }
        assertEquals(listOf("Tío celíaco (prueba)"), delOtro.map { it.texto })
        // Ni la vacía, ni la de espacios, ni la dada de baja, ni la casilla, ni la nota de personales, ni las de otras HC.
        assertEquals(2L, numero(driver, "SELECT COUNT(*) FROM aviso_para_copiar"))
        assertEquals(0L, numero(driver, "SELECT COUNT(*) FROM aviso_para_copiar WHERE especialidad <> 'pediatria'"))
    }

    @Test
    fun antecedente_y_las_demas_tablas_quedan_intactos_y_nada_queda_dirty() = conBaseMigrada { driver, antes ->
        for ((tabla, filas) in antes) assertEquals(filas, volcado(driver, tabla), "tabla $tabla")
        assertEquals(2L, numero(driver, "SELECT COUNT(*) FROM antecedente WHERE dirty = 1"))
        assertEquals(0L, numero(driver, "SELECT COUNT(*) FROM ficha_antecedente WHERE dirty = 1"))
    }

    @Test
    fun desde_una_base_v11_de_este_worktree_tambien_migra() = conBaseMigrada(version = 11) { driver, _ ->
        // Sin `11.sqm`, la base v11 pasa directo a la 14 corriendo la 12 (spec 011) y la 13 (spec 010).
        assertEquals(14L, numero(driver, "PRAGMA user_version"))
        assertEquals(2L, numero(driver, "SELECT COUNT(*) FROM aviso_para_copiar"))
    }

    @Test
    fun abrir_otra_vez_no_duplica_los_avisos() {
        val archivo = archivoTemporal()
        try {
            runBlocking {
                crearAnterior(archivo, 12).close()
                DriverFactory(archivo.absolutePath).createDriver().close()
                val driver = DriverFactory(archivo.absolutePath).createDriver()
                try {
                    assertEquals(2L, numero(driver, "SELECT COUNT(*) FROM aviso_para_copiar"))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    /** El camino de la web: `migrate(guardada, version)` sobre el mismo driver, sin reabrir (`DriverFactory.wasmJs`). */
    @Test
    fun migrate_de_la_12_a_la_14_hace_lo_mismo_que_el_driver() {
        val archivo = archivoTemporal()
        try {
            runBlocking {
                val driver = crearAnterior(archivo, 12)
                try {
                    Salud360Db.Schema.synchronous().migrate(driver, 12, 14)
                    assertEquals(2L, numero(driver, "SELECT COUNT(*) FROM aviso_para_copiar"))
                    assertEquals("Abuela con HTA (prueba)", texto(driver, "SELECT texto FROM aviso_para_copiar WHERE id = 'nota-a-nota-sucia'"))
                    assertEquals(0L, numero(driver, "SELECT COUNT(*) FROM ficha_antecedente"))
                } finally {
                    driver.close()
                }
            }
        } finally {
            archivo.delete()
        }
    }

    @Test
    fun una_ficha_y_un_aviso_van_y_vuelven_por_las_consultas_y_los_mapeos() = conBaseMigrada { driver, _ ->
        val q = Salud360Db(driver).fichasAntecedentesQueries
        val item = FichaAntecedente(
            id = "f-1", pacienteId = paciente, especialidad = "pediatria", categoria = FichaAntecedente.PERSONALES,
            consultaId = "c-1", consultaRemota = "88", remotoId = "123", numero = 3, provisorio = false,
            fecha = LocalDate(2026, 5, 2), origen = FichaAntecedente.ORIGEN_WEB,
            campos = mapOf(
                "alergias" to CampoFicha(estado = "si", detalle = "Polen \"fuerte\" | con barra\ny salto (prueba)"),
                "internaciones" to CampoFicha(estado = "sin_cargar"),
                "enfermedad_actual" to CampoFicha(texto = ""),
            ),
            tocados = setOf("alergias"),
        )
        q.upsertFichaAntecedente(item.toRow(updatedAt = 9009, dirty = false))
        assertEquals(item, q.fichaPorId("f-1").awaitAsOneOrNull()?.toModel())
        assertEquals(listOf(item), q.fichasDePaciente(paciente, "pediatria").awaitAsList().map { it.toModel() })
        // Lo leído de la web no queda `dirty` (su dueño es remoto).
        assertEquals(0L, numero(driver, "SELECT dirty FROM ficha_antecedente WHERE id = 'f-1'"))
        assertTrue(texto(driver, "SELECT campos_json FROM ficha_antecedente WHERE id = 'f-1'")!!.contains("\"estado\":\"si\""))

        val propia = item.copy(id = "f-2", categoria = FichaAntecedente.FAMILIARES, rol = FichaAntecedente.ROL_PROPIA, numero = 0,
            origen = FichaAntecedente.ORIGEN_APP, campos = mapOf("nota" to CampoFicha(texto = "Nota (prueba)")), tocados = setOf("nota"))
        q.upsertFichaAntecedente(propia.toRow(updatedAt = 9010, dirty = true))
        assertEquals(listOf("f-2"), q.fichasDirty().awaitAsList().map { it.id })
        q.limpiarFicha("f-2")
        assertEquals(emptyList(), q.fichasDirty().awaitAsList())
        assertEquals(emptySet(), q.fichaPorId("f-2").awaitAsOneOrNull()?.toModel()?.tocados)

        val aviso = AvisoParaCopiar("av-1", paciente, "pediatria", AvisoParaCopiar.DETALLE_DE_NO, "Detalle de un No (prueba)", false, 7007)
        q.insertarAviso(aviso.toRow())
        assertTrue(aviso in q.avisosDePaciente(paciente, "pediatria").awaitAsList().map { it.toModel() })
        q.borrarAviso("av-1")
        assertEquals(listOf("nota-a-nota-sucia"), q.avisosDePaciente(paciente, "pediatria").awaitAsList().map { it.id })
    }
}
