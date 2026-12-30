package com.salud360.core.data

import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.TransaccionesEnFila
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Arreglo «rehacerlo bien» (2026-12-30): las transacciones de la base de la web en fila, sin trabarse nunca. Se prueba con
 * [DriverComoElDeLaWeb], que imita al `WebWorkerDriver`: cada sentencia se manda y su respuesta se espera de verdad (se
 * puede cancelar durante la espera, y la sentencia igual se ejecutó, como en el worker), y su `newTransaction` guarda una
 * sola transacción en curso. Datos inventados.
 */
class TransaccionesEnFilaTest {
    private val fecha = LocalDate(2026, 12, 30)

    private fun turno(n: Int) = Turno("tobb-t$n", null, "tobb-m1", "tobb-c1", fecha, LocalTime(9, n))

    /** Como el `WebWorkerDriver`: manda la sentencia y espera la respuesta; con [pausas] la respuesta se frena a pedido. */
    private class DriverComoElDeLaWeb(val jdbc: JdbcSqliteDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)) : SqlDriver {
        /** Prefijo del SQL → la respuesta espera esto. [llegadas] avisa que la sentencia llegó. */
        val pausas = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
        val llegadas = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
        private var transaccion: Transacter.Transaction? = null

        private suspend fun respuesta(sql: String) {
            val s = sql.trimStart()
            llegadas.entries.firstOrNull { s.startsWith(it.key) }?.value?.complete(Unit)
            pausas.entries.firstOrNull { s.startsWith(it.key) }?.value?.await()
            yield()
        }

        override fun execute(identifier: Int?, sql: String, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?): QueryResult<Long> =
            QueryResult.AsyncValue {
                val r = jdbc.execute(identifier, sql, parameters, binders).value // el worker la ejecuta…
                respuesta(sql) // …y la respuesta se espera (cancelable)
                r
            }

        override fun <R> executeQuery(
            identifier: Int?, sql: String, mapper: (SqlCursor) -> QueryResult<R>, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<R> = QueryResult.AsyncValue {
            respuesta(sql)
            jdbc.executeQuery(identifier, sql, mapper, parameters, binders).await()
        }

        // Como el del `WebWorkerDriver`: una sola transacción anotada; el cierre manda el mensaje y espera (cancelable).
        private inner class Tx(override val enclosingTransaction: Transacter.Transaction?) : Transacter.Transaction() {
            override fun endTransaction(successful: Boolean): QueryResult<Unit> = QueryResult.AsyncValue {
                if (enclosingTransaction == null) execute(null, if (successful) "END TRANSACTION" else "ROLLBACK TRANSACTION", 0).await()
                transaccion = enclosingTransaction
            }
        }

        override fun newTransaction(): QueryResult<Transacter.Transaction> = QueryResult.AsyncValue {
            val enclosing = transaccion
            val t = Tx(enclosing)
            transaccion = t
            if (enclosing == null) execute(null, "BEGIN TRANSACTION", 0).await()
            t
        }

        override fun currentTransaction(): Transacter.Transaction? = transaccion
        override fun addListener(vararg queryKeys: String, listener: Query.Listener) = jdbc.addListener(*queryKeys, listener = listener)
        override fun removeListener(vararg queryKeys: String, listener: Query.Listener) = jdbc.removeListener(*queryKeys, listener = listener)
        override fun notifyListeners(vararg queryKeys: String) = jdbc.notifyListeners(*queryKeys)
        override fun close() = jdbc.close()
    }

    private class Base(val web: DriverComoElDeLaWeb, val driver: SqlDriver, val db: Salud360Db)

    private suspend fun base(enFila: Boolean = true): Base {
        val web = DriverComoElDeLaWeb()
        // El esquema, directo sobre la base de adentro (como `DriverFactory`, que crea o migra antes de envolver).
        Salud360Db.Schema.synchronous().create(web.jdbc)
        val driver = if (enFila) TransaccionesEnFila(web) else web
        return Base(web, driver, Salud360Db(driver))
    }

    private suspend fun Salud360Db.guardar(n: Int) = turnosQueries.upsertTurno(turno(n).toRow(1, dirty = false))
    private suspend fun Salud360Db.ids(): List<String> = turnosQueries.turnosDelDia("tobb-m1", "tobb-c1", fecha.toString()).lista { it.toModel().id }

    /** Otra transacción tiene que poder empezar y terminar enseguida: la fila no quedó tomada ni el driver con una vieja. */
    private suspend fun Base.siguienteAnda(n: Int) {
        assertNotNull(withTimeoutOrNull(2_000) { db.transaction { db.guardar(n) } }, "la transacción siguiente terminó en tiempo")
        assertNull(driver.currentTransaction(), "no queda una transacción anotada")
        assertTrue("tobb-t$n" in db.ids())
    }

    // ---------- (i) Dos transacciones a la vez: la lista ve el turno nuevo ----------

    private suspend fun laListaVeElTurnoNuevo(b: Base): Boolean = coroutineScope {
        val visto = MutableStateFlow<List<String>?>(null)
        val observador = launch { b.db.turnosQueries.turnosDelDia("tobb-m1", "tobb-c1", fecha.toString()).flujoLista { it.id }.collect { visto.value = it } }
        visto.first { it != null }
        val x = launch { b.db.transaction { b.db.guardar(1); yield(); yield() } }
        val y = launch { b.db.transaction { yield(); b.db.guardar(2); yield(); yield(); yield() } }
        joinAll(x, y)
        b.db.transaction { b.db.guardar(3) }
        val ve = withTimeoutOrNull(3_000) { visto.first { it?.contains("tobb-t3") == true } } != null
        observador.cancel()
        ve
    }

    @Test
    fun sin_la_fila_el_driver_de_la_web_deja_de_avisar_y_con_la_fila_la_lista_ve_el_turno_nuevo() = runBlocking {
        assertEquals(false, laListaVeElTurnoNuevo(base(enFila = false)), "el defecto del driver de la web, tal cual")
        assertEquals(true, laListaVeElTurnoNuevo(base()))
    }

    @Test
    fun dos_transacciones_a_la_vez_van_una_despues_de_la_otra() = runBlocking {
        val b = base()
        val orden = mutableListOf<String>()
        val x = launch { b.db.transaction { orden += "x empieza"; yield(); yield(); orden += "x termina" } }
        val y = launch { b.db.transaction { orden += "y empieza"; yield(); orden += "y termina" } }
        joinAll(x, y)
        assertEquals(listOf("x empieza", "x termina", "y empieza", "y termina"), orden)
    }

    // ---------- (ii) Cancelar en cada punto no traba la siguiente ----------

    @Test
    fun cancelar_mientras_espera_la_fila_no_la_traba() = runBlocking {
        val b = base()
        val seguir = CompletableDeferred<Unit>()
        val primera = launch { b.db.transaction { b.db.guardar(1); seguir.await() } }
        repeat(10) { yield() }
        val segunda = launch { b.db.transaction { b.db.guardar(2) } }
        repeat(10) { yield() }
        segunda.cancelAndJoin()
        seguir.complete(Unit)
        primera.join()
        b.siguienteAnda(3)
        assertEquals(listOf("tobb-t1", "tobb-t3"), b.db.ids())
    }

    @Test
    fun cancelar_durante_el_begin_no_traba_y_no_deja_datos() = runBlocking {
        val b = base()
        b.web.llegadas["BEGIN"] = CompletableDeferred()
        b.web.pausas["BEGIN"] = CompletableDeferred()
        val t = launch(start = CoroutineStart.UNDISPATCHED) { b.db.transaction { b.db.guardar(1) } }
        withTimeout(2_000) { b.web.llegadas.getValue("BEGIN").await() }
        t.cancel()
        b.web.pausas.getValue("BEGIN").complete(Unit)
        t.join()
        b.web.pausas.clear()
        b.siguienteAnda(2)
        assertEquals(listOf("tobb-t2"), b.db.ids())
    }

    @Test
    fun cancelar_durante_el_cuerpo_deshace_y_no_traba() = runBlocking {
        val b = base()
        b.web.llegadas["INSERT"] = CompletableDeferred()
        b.web.pausas["INSERT"] = CompletableDeferred()
        val t = launch { b.db.transaction { b.db.guardar(1) } }
        withTimeout(2_000) { b.web.llegadas.getValue("INSERT").await() }
        t.cancel()
        b.web.pausas.getValue("INSERT").complete(Unit)
        t.join()
        b.web.pausas.clear()
        b.siguienteAnda(2)
        assertEquals(listOf("tobb-t2"), b.db.ids(), "lo del cuerpo cancelado se deshizo")
    }

    @Test
    fun cancelar_durante_el_cierre_no_traba() = runBlocking {
        val b = base()
        b.web.llegadas["END"] = CompletableDeferred()
        b.web.pausas["END"] = CompletableDeferred()
        val t = launch { b.db.transaction { b.db.guardar(1) } }
        withTimeout(2_000) { b.web.llegadas.getValue("END").await() }
        t.cancel()
        b.web.pausas.getValue("END").complete(Unit)
        t.join()
        b.web.pausas.clear()
        b.siguienteAnda(2)
        // El END ya se había mandado (como en el worker): lo confirmado queda.
        assertEquals(listOf("tobb-t1", "tobb-t2"), b.db.ids())
    }

    // ---------- (iii) Después de una cancelación, las listas siguen recibiendo cambios ----------

    @Test
    fun despues_de_una_cancelacion_la_lista_sigue_recibiendo_cambios() = runBlocking {
        val b = base()
        val visto = MutableStateFlow<List<String>?>(null)
        val observador = launch { b.db.turnosQueries.turnosDelDia("tobb-m1", "tobb-c1", fecha.toString()).flujoLista { it.id }.collect { visto.value = it } }
        withTimeout(2_000) { visto.first { it != null } }
        for (punto in listOf("BEGIN", "INSERT", "END")) {
            b.web.llegadas[punto] = CompletableDeferred()
            b.web.pausas[punto] = CompletableDeferred()
            val t = launch { b.db.transaction { b.db.guardar(1) } }
            withTimeout(2_000) { b.web.llegadas.getValue(punto).await() }
            t.cancel()
            b.web.pausas.getValue(punto).complete(Unit)
            t.join()
            b.web.pausas.clear()
            b.web.llegadas.clear()
        }
        b.db.transaction { b.db.guardar(5) }
        assertNotNull(withTimeoutOrNull(3_000) { visto.first { it?.contains("tobb-t5") == true } }, "la lista recibió el cambio")
        b.db.guardar(6) // también una sentencia suelta
        assertNotNull(withTimeoutOrNull(3_000) { visto.first { it?.contains("tobb-t6") == true } })
        observador.cancel()
    }

    // ---------- (iv) Anidadas de la misma corrutina o de una hija no se bloquean ----------

    @Test
    fun las_anidadas_de_la_misma_corrutina_o_de_una_hija_no_se_bloquean() = runBlocking {
        val b = base()
        assertNotNull(withTimeoutOrNull(2_000) {
            b.db.transaction {
                b.db.guardar(1)
                b.db.transaction { b.db.guardar(2) }
                coroutineScope { launch { b.db.transaction { b.db.guardar(3) } } }
                b.db.guardar(4)
            }
        }, "sin bloqueo")
        assertEquals(listOf("tobb-t1", "tobb-t2", "tobb-t3", "tobb-t4"), b.db.ids())
        assertNull(b.driver.currentTransaction())
    }

    // ---------- (v) Un rollback no deja datos ----------

    @Test
    fun un_rollback_no_deja_datos_y_la_siguiente_anda() = runBlocking {
        val b = base()
        assertFailsWith<IllegalStateException> { b.db.transaction { b.db.guardar(1); b.db.transaction { b.db.guardar(2) }; error("algo falló") } }
        assertEquals(emptyList(), b.db.ids())
        b.siguienteAnda(3)
    }

    // ---------- Una sentencia suelta de otra corrutina espera: no entra en la transacción ajena ----------

    @Test
    fun una_sentencia_suelta_de_otra_corrutina_espera_y_no_se_deshace_con_la_transaccion_ajena() = runBlocking {
        val b = base()
        val seguir = CompletableDeferred<Unit>()
        val transaccion = launch { runCatching { b.db.transaction { b.db.guardar(1); seguir.await(); error("se deshace") } } }
        repeat(10) { yield() }
        val suelta: Job = launch { b.db.guardar(2) }
        repeat(10) { yield() }
        assertTrue(suelta.isActive, "espera a que termine la transacción abierta")
        seguir.complete(Unit)
        joinAll(transaccion, suelta)
        assertEquals(listOf("tobb-t2"), b.db.ids(), "la suelta no quedó adentro del rollback")
    }
}
