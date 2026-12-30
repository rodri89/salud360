package com.salud360.core.database

import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.async.coroutines.await
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Transacciones de la base de la web, una por vez y sin trabarse nunca (rehecho el 2026-12-30).
 *
 * El problema: el driver de la web (`WebWorkerDriver`) tiene una sola conexión, sentencias de verdad asíncronas y guarda
 * **una sola** transacción en curso. Dos corrutinas que abren una transacción a la vez (en la agenda: refrescar el día y la
 * semana después de asignar un turno) se anidaban por error, y la que terminaba última dejaba anotada una transacción
 * cerrada: los cambios se guardaban pero ya no avisaban a las listas (`asFlow`) hasta recargar la página. Y si una corrutina
 * se cancelaba con la transacción abierta, su cierre (`await` del mensaje al worker) tiraba la cancelación y quedaba todo
 * a medias.
 *
 * Cómo lo resuelve:
 * - **Maneja la transacción él mismo**, sin la de [driver]: manda `BEGIN TRANSACTION`, `END TRANSACTION` y `ROLLBACK
 *   TRANSACTION` como SQL y guarda su propia transacción en curso. El driver de adentro nunca queda con una anotada.
 * - **Una transacción de nivel superior por vez** ([fila]): la de otra corrutina espera a que termine la abierta. Las
 *   anidadas (pedidas desde la corrutina dueña o desde una hija suya) pasan sin esperar, como siempre.
 * - **Las sentencias sueltas de otras corrutinas también esperan** a que termine la transacción abierta: con una sola
 *   conexión, si no, se ejecutarían adentro de ella y un rollback ajeno las desharía. Las de la corrutina dueña pasan.
 * - **El cierre siempre ocurre y siempre suelta**: `END` o `ROLLBACK` van en `NonCancellable` y la transacción en curso y
 *   la fila se sueltan en un `finally`, también si la corrutina se cancela antes, durante o al cerrar. Si la cancelación
 *   llega mientras se manda el `BEGIN`, se deshace lo empezado y se suelta.
 * - Los avisos a las listas siguen siendo los de SQLDelight (que usa [currentTransaction] para juntarlos hasta el cierre).
 *
 * En la web, el worker (`sqljs-persistente.worker.js`) reconoce ese `BEGIN`/`END`/`ROLLBACK` para guardar en IndexedDB
 * recién al confirmar (y no en medio de una transacción). Solo lo usa la web (`DriverFactory.wasmJs.kt`): los demás drivers
 * guardan la transacción por hilo y no suspenden dentro de ella.
 *
 * Límites: una transacción que espera a otra corrutina que no es hija suya y que usa la base se bloquearía (hoy no hay
 * ninguna); y una sentencia suelta que termina justo cuando empieza una transacción ajena avisa su cambio recién cuando esa
 * transacción se confirma (si se deshace, ese aviso se pierde hasta la próxima escritura de la tabla).
 */
class TransaccionesEnFila(private val driver: SqlDriver) : SqlDriver {
    private val fila = Mutex()

    /** La transacción abierta (la más adentro si hay anidadas), o null. */
    private var actual: Transaccion? = null

    /** La corrutina dueña de la transacción de nivel superior abierta, o null. */
    private var duenio: Job? = null

    private inner class Transaccion(override val enclosingTransaction: Transaccion?) : Transacter.Transaction() {
        override fun endTransaction(successful: Boolean): QueryResult<Unit> = QueryResult.AsyncValue {
            val afuera = enclosingTransaction
            if (afuera != null) {
                actual = afuera
                return@AsyncValue
            }
            try {
                withContext(NonCancellable) {
                    driver.execute(null, if (successful) "END TRANSACTION" else "ROLLBACK TRANSACTION", 0).await()
                }
            } finally {
                soltar()
            }
        }
    }

    override fun newTransaction(): QueryResult<Transacter.Transaction> = QueryResult.AsyncValue {
        val job = currentCoroutineContext()[Job]
        val abierta = actual
        if (abierta != null && esDeLaDuenia(job)) {
            return@AsyncValue Transaccion(abierta).also { actual = it }
        }
        fila.lock()
        var empezada = false
        try {
            withContext(NonCancellable) {
                driver.execute(null, "BEGIN TRANSACTION", 0).await()
                empezada = true
            }
        } catch (e: Throwable) {
            // Cancelada (o falló) mientras se mandaba el BEGIN: se deshace lo que haya empezado y se suelta.
            if (empezada) withContext(NonCancellable) { runCatching { driver.execute(null, "ROLLBACK TRANSACTION", 0).await() } }
            fila.unlock()
            throw e
        }
        duenio = job
        Transaccion(null).also { actual = it }
    }

    private fun soltar() {
        actual = null
        duenio = null
        if (fila.isLocked) fila.unlock()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun esDeLaDuenia(job: Job?): Boolean {
        val d = duenio ?: return false
        var j = job
        while (j != null) {
            if (j === d) return true
            j = j.parent
        }
        return false
    }

    /** Una sentencia suelta: la de la corrutina dueña pasa; la de otra espera a que no haya transacción abierta. */
    private suspend fun <T> enSuTurno(sentencia: suspend () -> T): T {
        if (actual != null && esDeLaDuenia(currentCoroutineContext()[Job])) return sentencia()
        fila.lock()
        try {
            return sentencia()
        } finally {
            fila.unlock()
        }
    }

    override fun <R> executeQuery(
        identifier: Int?, sql: String, mapper: (SqlCursor) -> QueryResult<R>, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = QueryResult.AsyncValue { enSuTurno { driver.executeQuery(identifier, sql, mapper, parameters, binders).await() } }

    override fun execute(identifier: Int?, sql: String, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?): QueryResult<Long> =
        QueryResult.AsyncValue { enSuTurno { driver.execute(identifier, sql, parameters, binders).await() } }

    override fun currentTransaction(): Transacter.Transaction? = actual
    override fun addListener(vararg queryKeys: String, listener: Query.Listener) = driver.addListener(*queryKeys, listener = listener)
    override fun removeListener(vararg queryKeys: String, listener: Query.Listener) = driver.removeListener(*queryKeys, listener = listener)
    override fun notifyListeners(vararg queryKeys: String) = driver.notifyListeners(*queryKeys)
    override fun close() = driver.close()
}
